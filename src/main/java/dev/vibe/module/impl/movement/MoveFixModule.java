package dev.vibe.module.impl.movement;

import dev.vibe.Vibe;
import dev.vibe.aiaura.MouseMath;
import dev.vibe.module.impl.combat.SprintResetModule;
import dev.vibe.combat.RotationMath;
import dev.vibe.module.Category;
import dev.vibe.module.Module;
import dev.vibe.module.impl.combat.VelocityModule;
import dev.vibe.module.impl.world.ScaffoldModule;
import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.RangeSetting;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovementInput;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import org.lwjgl.input.Keyboard;

/**
 * Tarasande-style fake-rotation transport and movement correction.
 *
 * <p>The fake rotation is applied to the local player only while vanilla
 * builds its walking packet, then immediately restored.  Consequently vanilla
 * updates its last-reported yaw/pitch from the same values the server receives,
 * without changing the first-person camera.  Silent input correction is the
 * same nine-candidate selection used by Tarasande's {@code Silent} component.</p>
 */
public final class MoveFixModule extends Module {

    private final ModeSetting correctMovement = addSetting(new ModeSetting("Correct Movement", "Off",
            "Off", "Prevent Backwards Sprinting", "Direct", "Silent"));
    private final BooleanSetting adjustThirdPersonModel = addSetting(new BooleanSetting("Adjust Third Person Model", true));
    private final BooleanSetting raycast = addSetting(new BooleanSetting("Raycast", false));
    // Off returns to the camera in one tick once a producer such as Scaffold
    // or Killaura releases its rotation; on turns back at Rotate Back Speed.
    private final BooleanSetting smoothBackRotate = addSetting(new BooleanSetting("Smooth Back Rotate", true));
    private final RangeSetting rotateBackSpeed = addSetting(new RangeSetting("Rotate Back Speed", 8.0D, 14.0D,
            0.0D, 180.0D, 0.25D, smoothBackRotate::isEnabled));

    private volatile FakeRotation fakeRotation;
    private FakeRotation previousRenderRotation;
    private volatile String rotationOwner;
    // Retain the source through rotate-back without retaining its forced inputs.
    private volatile String rotationSource;
    // A producer may pin the movement policy for its own rotation. The pin
    // lasts through the rotate-back and ends with the fake rotation itself.
    private volatile String correctionOverride;
    // A pathing module can supply a movement vector in server-rotation space.
    // This is deliberately separate from the user's movement policy: a bot
    // must still walk toward its target when MoveFix is configured as Off.
    private volatile String forcedMovementOwner;
    private volatile float forcedForward, forcedStrafe;
    private volatile boolean forcedJump;
    private final Random rotationRandom = new Random();
    private EntityPlayerSP hookedPlayer;
    private EntityPlayerSP rotationPlayer;
    private EntityPlayerSP packetPlayer;
    private float packetYaw;
    private float packetPitch;
    private EntityPlayerSP renderedPlayer;
    private float renderedYaw;
    private float renderedPreviousYaw;
    private float renderedPitch;
    private float renderedPreviousPitch;
    private float renderedHeadYaw;
    private float renderedPreviousHeadYaw;
    private float renderedBodyYaw;
    private float renderedPreviousBodyYaw;

    private static Field packetYawField;
    private static Field packetPitchField;
    private static Field packetRotatingField;
    private static boolean packetFieldsResolved;

    public MoveFixModule() {
        super("MoveFix", "Corrects movement for fake server rotations", Category.MOVEMENT, Keyboard.KEY_NONE);
        // Tarasande's rotation service is a core feature, not an optional
        // toggle; the module exposes its movement policy while the service
        // remains available to every rotation producer.
        setEnabled(true);
    }

    @Override
    public boolean isToggleable() {
        return false;
    }

    /** Installs the input hook before vanilla consumes keyboard state. */
    public void installInputHook() {
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayerSP player = minecraft.thePlayer;
        if (player == null || player.movementInput == null || player == hookedPlayer) {
            return;
        }
        player.movementInput = new MoveFixInput(player.movementInput, this);
        hookedPlayer = player;
    }

    /** Supplies a fake rotation from one producer, such as the Test module. */
    public void setFakeRotation(String owner, float yaw, float pitch) {
        setFakeRotation(owner, yaw, pitch, null);
    }

    /**
     * Supplies a fake rotation whose movement is corrected with the given
     * Correct Movement mode instead of the configured one; null follows the
     * module setting.
     */
    public void setFakeRotation(String owner, float yaw, float pitch, String correction) {
        if (owner == null || !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            return;
        }
        float continuousYaw = RotationMath.nearest(yaw, getRotationYaw());
        fallbackRotation = false;
        rotationOwner = owner;
        rotationSource = owner;
        correctionOverride = correctionMode(correction);
        fakeRotation = new FakeRotation(continuousYaw, RotationMath.clamp(pitch, -90.0F, 90.0F));
    }

    private boolean fallbackRotation;
    /** Lowest priority producer. Its ownership expires before next tick's producers run. */
    public void setFallbackRotation(String owner,float yaw,float pitch) {
        if(owner==null||!Float.isFinite(yaw)||!Float.isFinite(pitch)||hasOtherRotationOwner(owner))return;
        setFakeRotation(owner,yaw,pitch);
        // Adjust explicitly offers headless pitch. Ordinary producers retain the normal pitch clamp.
        fakeRotation=new FakeRotation(fakeRotation.yaw,pitch);
        fallbackRotation=true;
    }

    private String correctionMode(String mode) {
        if (mode == null) return null;
        for (String candidate : correctMovement.getModes()) {
            if (candidate.equalsIgnoreCase(mode)) return candidate;
        }
        return null;
    }

    /** The Correct Movement mode applied to the active fake rotation. */
    public String getEffectiveCorrection() {
        String override = correctionOverride;
        return override != null && activeRotation() != null ? override : correctMovement.getValue();
    }

    private boolean correctionIs(String mode) {
        return getEffectiveCorrection().equalsIgnoreCase(mode);
    }

    /** Snapshot once before any producer changes this tick's rotation. */
    public void beginRotationTick() {
        // A cancelled Forge render may have skipped its Post event.
        if (renderedPlayer != null) endPlayerRender(renderedPlayer);
        syncRotationPlayer();
        previousRenderRotation = activeRotation();
        if(fallbackRotation){rotationOwner=null;fallbackRotation=false;}
    }

    private void syncRotationPlayer() {
        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        if (rotationPlayer != player) {
            rotationPlayer = player;
            fakeRotation = null;
            previousRenderRotation = null;
            rotationOwner = null;
            rotationSource = null;
            correctionOverride = null;
            clearForcedMovement(null);
        }
    }

    /** Producers resume an in-progress return instead of snapping to the camera. */
    public float getRotationYaw() {
        syncRotationPlayer();
        FakeRotation current = activeRotation();
        float camera = rotationPlayer == null ? 0.0F : rotationPlayer.rotationYaw;
        return current != null ? current.yaw : camera;
    }

    public float getRotationPitch() {
        syncRotationPlayer();
        FakeRotation current = activeRotation();
        return current != null ? current.pitch : rotationPlayer == null ? 0.0F : rotationPlayer.rotationPitch;
    }

    /** Removes a fake rotation only when its producer owns the current value. */
    public void clearFakeRotation(String owner) {
        if (owner == null || owner.equals(rotationOwner)) {
            rotationOwner = null;
        }
    }

    public boolean ownsRotation(String owner) {
        return owner.equals(rotationOwner) && activeRotation() != null;
    }

    public boolean hasOtherRotationOwner(String owner) {
        return rotationOwner != null && !owner.equals(rotationOwner) && activeRotation() != null;
    }

    /** Explicit hard reset for teleports, recorder contexts and external API callers. */
    public void discardOwnedState(String owner) {
        if(owner!=null&&owner.equals(rotationSource)){
            fakeRotation=previousRenderRotation=null;rotationOwner=rotationSource=correctionOverride=null;
        }
        clearForcedMovement(owner);
    }
    /** Module release keeps the return animation while stopping its forced inputs immediately. */
    public void releaseOwnedState(String owner) {
        if (owner != null && owner.equals(rotationSource)) {
            rotationOwner=null;
            if(!smoothBackRotate.isEnabled()){
                fakeRotation=previousRenderRotation=null;rotationSource=correctionOverride=null;
            }
        }
        clearForcedMovement(owner);
    }

    public static void producerDisabled(Module producer) {
        MoveFixModule module = module();
        if (module != null && producer != null) module.releaseOwnedState(producer.getId());
    }

    /** Feed a controlled movement vector through the same silent rotation path as player input. */
    public void setForcedMovement(String owner, float forward, float strafe, boolean jump) {
        if (owner == null || !Float.isFinite(forward) || !Float.isFinite(strafe)) return;
        forcedMovementOwner = owner;
        forcedForward = Math.max(-1.0F, Math.min(1.0F, forward));
        forcedStrafe = Math.max(-1.0F, Math.min(1.0F, strafe));
        forcedJump = jump;
    }

    /** Stops a producer without clearing input owned by another producer. */
    public void clearForcedMovement(String owner) {
        if (owner == null || owner.equals(forcedMovementOwner)) {
            forcedMovementOwner = null;
            forcedForward = forcedStrafe = 0.0F;
            forcedJump = false;
        }
    }
    public boolean hasForcedMovement() { return forcedMovementOwner != null; }
    public boolean ownsForcedMovement(String owner) { return owner != null && owner.equals(forcedMovementOwner); }

    /** A native use-item action may ray trace the player's fields (for example
     * buckets). Use the already-sent rotation and restore the camera in finally. */
    public boolean withActionRotation(String owner,java.util.function.BooleanSupplier action){
        if(!ownsRotation(owner)||packetPlayer!=null)return false;
        EntityPlayerSP player=Minecraft.getMinecraft().thePlayer;if(player==null)return false;
        beginPacketRotation(player);
        try{return action.getAsBoolean();}finally{endPacketRotation(player);}
    }

    /** Advances an unowned fake rotation toward the local camera. */
    public void tick() {
        syncRotationPlayer();
        if (rotationOwner != null || fakeRotation == null) {
            backTicks = 0;
            return;
        }
        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        if (player == null) {
            fakeRotation = null;
            correctionOverride = null;
            return;
        }
        float speed = rotateBackSpeed();
        if (speed <= 0.0F) {
            fakeRotation = null;
            correctionOverride = null;
            return;
        }
        // Nyx 26.2's Smooth back: it gathers pace over its first three ticks, then covers three tenths of what is
        // left - quick while far, gentle at the end - never under a degree and a half nor over the speed, and every
        // step whole mouse counts. An even 8 to 14 degrees a tick, off the mouse's grid, was no hand's
        FakeRotation current = fakeRotation;
        float top = speed * Math.min(1.0F, ++backTicks / 3.0F), sensitivity = Minecraft.getMinecraft().gameSettings.mouseSensitivity;
        float gcd = MouseMath.step(sensitivity);
        float yaw = MouseMath.angle(current.yaw, backCounts(RotationMath.difference(player.rotationYaw, current.yaw), top, gcd), sensitivity);
        float pitch = MouseMath.pitch(current.pitch, backCounts(player.rotationPitch - current.pitch, top, gcd), sensitivity);
        if (Math.abs(RotationMath.difference(player.rotationYaw, yaw)) + Math.abs(player.rotationPitch - pitch) < 1.0F) {
            // the camera takes over: put on the same turn first. Followed round past your back the aim gets there a whole
            // turn off in count, and the yaw sent jumped 360 degrees, which a mouse - whose yaw only adds up - never does
            float turns = Math.round((yaw - player.rotationYaw) / 360.0F) * 360.0F;
            if (turns != 0.0F) {
                player.rotationYaw += turns;
                player.prevRotationYaw += turns;
                player.rotationYawHead += turns;
                player.prevRotationYawHead += turns;
                player.renderYawOffset += turns;
                player.prevRenderYawOffset += turns;
                player.renderArmYaw += turns;
                player.prevRenderArmYaw += turns;
            }
            fakeRotation = null;
            correctionOverride = null;
        } else {
            fakeRotation = new FakeRotation(yaw, pitch);
        }
    }

    private int backTicks;
    /** Silent's keys last tick, forward and sideways, -1 to 1; nothing held is 0 and 0. */
    private int keptForward, keptStrafe;

    /** One tick of the way back along one axis, in mouse counts. */
    private static int backCounts(float left, float top, float gcd) {
        float move = left * 0.3F, least = Math.min(Math.abs(left), 1.5F);
        if (Math.abs(move) < least) move = Math.signum(left) * least;
        return Math.round(RotationMath.clamp(move, -top, top) / gcd);
    }

    public ModeSetting getCorrectMovement() {
        return correctMovement;
    }

    /** Alias for Vibe UIs which display the setting as the module mode. */
    public ModeSetting getMode() {
        return correctMovement;
    }

    public BooleanSetting getAdjustThirdPersonModel() {
        return adjustThirdPersonModel;
    }

    public BooleanSetting getRaycast() {
        return raycast;
    }

    public BooleanSetting getSmoothBackRotate() {
        return smoothBackRotate;
    }

    public RangeSetting getRotateBackSpeed() {
        return rotateBackSpeed;
    }

    private FakeRotation activeRotation() {
        return isEnabled() ? fakeRotation : null;
    }

    private float rotateBackSpeed() {
        if (!smoothBackRotate.isEnabled()) return 0.0F;
        double min = rotateBackSpeed.getMin();
        double max = rotateBackSpeed.getMax();
        return (float) (min + (max <= min ? 0.0D : rotationRandom.nextDouble() * (max - min)));
    }

    private boolean usesDirectYaw() {
        return forcedMovementOwner != null || correctionIs("Direct") || correctionIs("Silent");
    }

    /**
     * Exact port of Tarasande's Silent input handler.  It compares the desired
     * real-camera movement vector with every legal keyboard input at fake yaw
     * and writes the closest forward/sideways pair.
     */
    /** Freecam inserts only AntiAFK's body input after diverting camera controls. */
    public void correctInjectedInput(MovementInput input) {
        if (!hasForcedMovement()) correctKeyboardInput(input);
    }

    /** Preserves path-following's analog direction when physics uses a different yaw. */
    private void correctPathInput(MovementInput input) {
        keptForward = keptStrafe = 0;
        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        if (player == null) return;
        double difference = Math.toRadians(movementYaw(player, player.rotationYaw) - player.rotationYaw);
        double cos = Math.cos(difference), sin = Math.sin(difference);
        float forward = input.moveForward, strafe = input.moveStrafe;
        input.moveForward = (float) (forward * cos - strafe * sin);
        input.moveStrafe = (float) (strafe * cos + forward * sin);
    }

    private void correctKeyboardInput(MovementInput input) {
        FakeRotation rotation = activeRotation();
        Minecraft minecraft = Minecraft.getMinecraft();
        // This wrapper is the player's keyboard input even when another Vibe
        // wrapper (for example NoSlow) sits outside it.  No other input can
        // call this private wrapper method.
        if (rotation == null || !correctionIs("Silent") || input.moveForward == 0.0F && input.moveStrafe == 0.0F) {
            keptForward = keptStrafe = 0;
            return;
        }

        // MovementInputFromOptions applies the sneak slowdown before this
        // handler sees the values.  Comparing that 0.3-sized vector with
        // full-strength keyboard candidates made the idle (0, 0) candidate
        // the nearest one, so Silent MoveFix could completely eat movement
        // while sneaking.  Keep the input magnitude in every candidate.
        float inputScale = Math.max(Math.abs(input.moveForward), Math.abs(input.moveStrafe));
        if (inputScale < 0.0001F) {
            return;
        }

        float realYaw = minecraft.thePlayer.rotationYaw;
        float fakeYaw = rotation.yaw;
        double moveX = input.moveStrafe * Math.cos(Math.toRadians(realYaw))
                - input.moveForward * Math.sin(Math.toRadians(realYaw));
        double moveZ = input.moveForward * Math.cos(Math.toRadians(realYaw))
                + input.moveStrafe * Math.sin(Math.toRadians(realYaw));

        double[] bestMovement = null;
        double keptOff = Double.MAX_VALUE;
        for (int forward = -1; forward <= 1; forward++) {
            for (int strafe = -1; strafe <= 1; strafe++) {
                double newMoveX = strafe * inputScale * Math.cos(Math.toRadians(fakeYaw))
                        - forward * inputScale * Math.sin(Math.toRadians(fakeYaw));
                double newMoveZ = forward * inputScale * Math.cos(Math.toRadians(fakeYaw))
                        + strafe * inputScale * Math.sin(Math.toRadians(fakeYaw));
                double deltaX = newMoveX - moveX;
                double deltaZ = newMoveZ - moveZ;
                double distance = Math.sqrt(deltaX * deltaX + deltaZ * deltaZ);
                if (bestMovement == null || bestMovement[0] > distance) {
                    bestMovement = new double[] {distance, forward, strafe};
                }
                if (forward == keptForward && strafe == keptStrafe && (forward != 0 || strafe != 0)) {
                    keptOff = Math.toDegrees(Math.abs(Math.atan2(newMoveX * moveZ - newMoveZ * moveX, newMoveX * moveX + newMoveZ * moveZ)));
                }
            }
        }
        // Nyx 26.2: the keys stay as they are until the way you steer is 30 degrees off them. Changed at 22.5, an aim
        // that hung about there had them flicker tick by tick, which no hand does
        if (keptOff <= 30.0D) bestMovement = new double[] {0.0D, keptForward, keptStrafe};
        if (bestMovement != null) {
            keptForward = (int) bestMovement[1];
            keptStrafe = (int) bestMovement[2];
            input.moveForward = (float) bestMovement[1] * inputScale;
            input.moveStrafe = (float) bestMovement[2] * inputScale;
        }
    }

    /** Called by the walking-packet transformer at its PRE_PACKET boundary. */
    public void beginPacketRotation(Object entity) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (entity != minecraft.thePlayer || minecraft.thePlayer == null || packetPlayer != null) {
            return;
        }
        syncRotationPlayer();
        FakeRotation rotation = activeRotation();
        // Equivalent yaw angles can take different float/trig paths in 1.8.9.
        // Without a rotation request, vanilla must send its original fields bit for bit.
        if (rotation == null) return;
        EntityPlayerSP player = minecraft.thePlayer;
        packetPlayer = player;
        packetYaw = player.rotationYaw;
        packetPitch = player.rotationPitch;
        player.rotationYaw = rotation.yaw;
        player.rotationPitch = rotation.pitch;
    }

    /** Called by the walking-packet transformer at its POST boundary. */
    public void endPacketRotation(Object entity) {
        if (packetPlayer == null || packetPlayer != entity) {
            return;
        }
        packetPlayer.rotationYaw = packetYaw;
        packetPlayer.rotationPitch = packetPitch;
        packetPlayer = null;
    }

    /**
     * Tarasande's default third-person-model adjustment, scoped to rendering
     * so it never changes the local first-person camera or packet state.
     */
    public void beginPlayerRender(EntityPlayerSP player) {
        FakeRotation rotation = activeRotation();
        FakeRotation previous = previousRenderRotation;
        Minecraft minecraft = Minecraft.getMinecraft();
        // GuiInventory has its own deliberate, mirrored model transform.  It
        // is not a third-person world render, so applying the silent server
        // rotation here makes the inventory preview appear inverted whenever
        // F5 was enabled before opening the inventory.
        if ((rotation == null && previous == null) || !adjustThirdPersonModel.isEnabled() || player != minecraft.thePlayer
                || minecraft.gameSettings.thirdPersonView == 0 || minecraft.currentScreen instanceof GuiInventory
                || renderedPlayer != null) {
            return;
        }
        renderedPlayer = player;
        renderedYaw = player.rotationYaw;
        renderedPreviousYaw = player.prevRotationYaw;
        renderedPitch = player.rotationPitch;
        renderedPreviousPitch = player.prevRotationPitch;
        renderedHeadYaw = player.rotationYawHead;
        renderedPreviousHeadYaw = player.prevRotationYawHead;
        renderedBodyYaw = player.renderYawOffset;
        renderedPreviousBodyYaw = player.prevRenderYawOffset;
        // Vanilla interpolates prev/current fields using the render partial
        // tick. Keeping distinct endpoints also smooths acquisition and the
        // final tick of the return to the camera after ownership is released.
        player.prevRotationYaw = previous == null ? renderedPreviousYaw : previous.yaw;
        player.rotationYaw = RotationMath.nearest(rotation == null ? renderedYaw : rotation.yaw, player.prevRotationYaw);
        player.prevRotationPitch = previous == null ? renderedPreviousPitch : previous.pitch;
        player.rotationPitch = rotation == null ? renderedPitch : rotation.pitch;
        player.prevRotationYawHead = previous == null ? renderedPreviousHeadYaw : previous.yaw;
        player.rotationYawHead = RotationMath.nearest(rotation == null ? renderedHeadYaw : rotation.yaw, player.prevRotationYawHead);
        player.prevRenderYawOffset = previous == null ? renderedPreviousBodyYaw : previous.yaw;
        player.renderYawOffset = RotationMath.nearest(rotation == null ? renderedBodyYaw : rotation.yaw, player.prevRenderYawOffset);
    }

    public void endPlayerRender(EntityPlayerSP player) {
        if (renderedPlayer != player) {
            return;
        }
        player.rotationYaw = renderedYaw;
        player.prevRotationYaw = renderedPreviousYaw;
        player.rotationPitch = renderedPitch;
        player.prevRotationPitch = renderedPreviousPitch;
        player.rotationYawHead = renderedHeadYaw;
        player.prevRotationYawHead = renderedPreviousHeadYaw;
        player.renderYawOffset = renderedBodyYaw;
        player.prevRenderYawOffset = renderedPreviousBodyYaw;
        renderedPlayer = null;
    }

    private float movementYaw(Object entity, float vanillaYaw) {
        FakeRotation rotation = activeRotation();
        return rotation != null && usesDirectYaw() && entity == Minecraft.getMinecraft().thePlayer
                ? rotation.yaw : vanillaYaw;
    }

    /** Tarasande's PreventBackwardsSprinting test, adapted to 1.8.9's flag. */
    private float sprintForward(float vanillaForward, Object entity) {
        FakeRotation rotation = activeRotation();
        // Forced vectors already use the server yaw. Comparing them to the
        // camera yaw incorrectly prevents a bot from sprinting sideways/backwards.
        if (forcedMovementOwner != null && entity == Minecraft.getMinecraft().thePlayer) return vanillaForward;
        if (rotation == null || !correctionIs("Prevent Backwards Sprinting")
                || entity != Minecraft.getMinecraft().thePlayer) {
            return vanillaForward;
        }
        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        if (player.movementInput.moveForward == 0.0F && player.movementInput.moveStrafe == 0.0F) {
            return vanillaForward;
        }
        // RotationUtil.getYaw(Vec2f(sideways, forward)) + player.yaw from
        // Tarasande's PlayerUtil.getMoveDirection().
        float movementDirection = (float) Math.toDegrees(Math.atan2(player.movementInput.moveForward,
                player.movementInput.moveStrafe)) - 90.0F + player.rotationYaw;
        float difference = net.minecraft.util.MathHelper.wrapAngleTo180_float(rotation.yaw - movementDirection);
        return Math.abs(difference) <= 45.0F ? vanillaForward : 0.0F;
    }

    /** Tarasande's PreventRotationLeak equivalent for any independently-sent C03. */
    public void applyToOutgoing(Packet<?> packet) {
        FakeRotation rotation = activeRotation();
        if (rotation == null || !(packet instanceof C03PacketPlayer) || !((C03PacketPlayer) packet).getRotating()) {
            return;
        }
        resolvePacketFields();
        if (packetYawField == null || packetPitchField == null || packetRotatingField == null) {
            return;
        }
        try {
            packetYawField.setFloat(packet, rotation.yaw);
            packetPitchField.setFloat(packet, rotation.pitch);
            packetRotatingField.setBoolean(packet, true);
        } catch (IllegalAccessException ignored) {
            // The normal walking-packet scope still handles vanilla C03s.
        }
    }

    private static void resolvePacketFields() {
        if (packetFieldsResolved) {
            return;
        }
        packetFieldsResolved = true;
        packetYawField = findField(C03PacketPlayer.class, Float.TYPE, "yaw", "field_149476_e");
        packetPitchField = findField(C03PacketPlayer.class, Float.TYPE, "pitch", "field_149473_f");
        packetRotatingField = findField(C03PacketPlayer.class, Boolean.TYPE, "rotating", "field_149481_i");
    }

    private static Field findField(Class<?> type, Class<?> fieldType, String... names) {
        for (String name : names) {
            try {
                Field field = type.getDeclaredField(name);
                if (field.getType() == fieldType) {
                    field.setAccessible(true);
                    return field;
                }
            } catch (ReflectiveOperationException ignored) {
                // Try the next mapped name, then the type-only fallback.
            }
        }
        int wanted = fieldType == Float.TYPE && names.length > 0 && names[0].equals("pitch") ? 1 : 0;
        int seen = 0;
        for (Field field : type.getDeclaredFields()) {
            if (field.getType() == fieldType && seen++ == wanted) {
                field.setAccessible(true);
                return field;
            }
        }
        return null;
    }

    @Override
    protected void onDisable() {
        fakeRotation = null;
        previousRenderRotation = null;
        rotationOwner = null;
        rotationSource = null;
        correctionOverride = null;
        clearForcedMovement(null);
        if (packetPlayer != null) {
            packetPlayer.rotationYaw = packetYaw;
            packetPlayer.rotationPitch = packetPitch;
            packetPlayer = null;
        }
        if (renderedPlayer != null) {
            endPlayerRender(renderedPlayer);
        }
    }

    public static void beginPacketRotationHook(Object entity) {
        MoveFixModule module = module();
        if (module != null) {
            ScaffoldModule scaffold = Vibe.getInstance().getModuleManager().getModule(ScaffoldModule.class);
            if (scaffold != null) scaffold.beforeWalkingUpdate(entity);
            module.beginPacketRotation(entity);
            VelocityModule velocity = Vibe.getInstance().getModuleManager().getModule(VelocityModule.class);
            if (velocity != null) velocity.beforeWalkingUpdate(entity);
        }
    }

    public static void endPacketRotationHook(Object entity) {
        MoveFixModule module = module();
        if (module != null) {
            VelocityModule velocity = Vibe.getInstance().getModuleManager().getModule(VelocityModule.class);
            if (velocity != null) velocity.afterWalkingUpdate(entity);
            module.endPacketRotation(entity);
            dev.vibe.features.FeatureHooks.afterWalking(entity);
            dev.vibe.module.impl.combat.ProjectileAuraModule projectile =
                    Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.combat.ProjectileAuraModule.class);
            if (projectile != null) projectile.afterWalking(entity, module);
            dev.vibe.module.impl.world.NoteBotModule noteBot =
                    Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.world.NoteBotModule.class);
            if (noteBot != null) noteBot.afterWalking(entity, module);
            if (entity == Minecraft.getMinecraft().thePlayer) {
                dev.vibe.module.impl.world.ChestStealerModule stealer =
                        Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.world.ChestStealerModule.class);
                if (stealer != null) stealer.afterWalking();
            }
        }
    }

    public static float movementYawHook(Object entity, float vanillaYaw) {
        MoveFixModule module = module();
        return module == null ? vanillaYaw : module.movementYaw(entity, vanillaYaw);
    }

    public static float sprintForwardHook(float vanillaForward, Object entity) {
        final Vibe vibe = Vibe.getInstance();
        final SprintResetModule sprintReset = vibe == null || vibe.getModuleManager() == null ? null
                : vibe.getModuleManager().getModule(SprintResetModule.class);
        if (sprintReset != null && sprintReset.isStopping() && entity == Minecraft.getMinecraft().thePlayer) return 0.0F;

        MoveFixModule module = module();
        return module == null ? vanillaForward : module.sprintForward(vanillaForward, entity);
    }

    /** Equivalent to Tarasande's local-player fake rotation-vector override. */
    public static float lookYawHook(Object entity, float vanillaYaw) {
        MoveFixModule module = module();
        FakeRotation rotation = module == null ? null : module.activeRotation();
        return rotation != null && entity == Minecraft.getMinecraft().thePlayer ? rotation.yaw : vanillaYaw;
    }

    /** Equivalent to Tarasande's local-player fake rotation-vector override. */
    public static float lookPitchHook(Object entity, float vanillaPitch) {
        MoveFixModule module = module();
        FakeRotation rotation = module == null ? null : module.activeRotation();
        return rotation != null && entity == Minecraft.getMinecraft().thePlayer ? rotation.pitch : vanillaPitch;
    }

    /** Re-evaluates vanilla mouse-over using the active fake rotation. */
    public static void raycastHook(float partialTicks) {
        MoveFixModule module = module();
        if (module != null) {
            module.recalculateRaycast(partialTicks);
        }
    }

    private void recalculateRaycast(float partialTicks) {
        FakeRotation rotation = activeRotation();
        Minecraft minecraft = Minecraft.getMinecraft();
        Entity view = minecraft.getRenderViewEntity();
        if (!raycast.isEnabled() || rotation == null || minecraft.theWorld == null || minecraft.playerController == null
                || view == null || view != minecraft.thePlayer) {
            return;
        }
        double reach = minecraft.playerController.getBlockReachDistance();
        boolean longReach = minecraft.playerController.extendedReach();
        boolean survivalLimit = !longReach && reach > 3.0D;
        double entityReach = longReach ? 6.0D : reach;
        Vec3 eyes = view.getPositionEyes(partialTicks);
        Vec3 look = lookVector(rotation.yaw, rotation.pitch);
        Vec3 end = eyes.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
        MovingObjectPosition block = minecraft.theWorld.rayTraceBlocks(eyes, end, false, false, true);
        double blockDistance = block == null ? reach : eyes.distanceTo(block.hitVec);
        Entity pointed = null;
        Vec3 pointedHit = null;
        double closest = entityReach;
        AxisAlignedBB search = view.getEntityBoundingBox().addCoord(look.xCoord * reach,
                look.yCoord * reach, look.zCoord * reach).expand(1.0D, 1.0D, 1.0D);
        List<?> candidates = minecraft.theWorld.getEntitiesWithinAABBExcludingEntity(view, search);
        for (Object value : candidates) {
            if (!(value instanceof Entity)) continue;
            Entity entity = (Entity) value;
            if (!entity.canBeCollidedWith()) continue;
            float border = entity.getCollisionBorderSize();
            AxisAlignedBB bounds = entity.getEntityBoundingBox().expand(border, border, border);
            MovingObjectPosition intercept = bounds.calculateIntercept(eyes, end);
            if (bounds.isVecInside(eyes)) {
                pointed = entity;
                pointedHit = intercept == null ? eyes : intercept.hitVec;
                closest = 0.0D;
            } else if (intercept != null) {
                double distance = eyes.distanceTo(intercept.hitVec);
                if (distance < closest || closest == 0.0D) {
                    if (entity != view.ridingEntity || view.canRiderInteract()) {
                        pointed = entity;
                        pointedHit = intercept.hitVec;
                        closest = distance;
                    }
                }
            }
        }
        if (pointed != null && survivalLimit && eyes.distanceTo(pointedHit) > 3.0D) {
            pointed = null;
        }
        minecraft.pointedEntity = null;
        if (pointed != null && (block == null || closest < blockDistance)) {
            minecraft.objectMouseOver = new MovingObjectPosition(pointed, pointedHit);
            minecraft.pointedEntity = pointed;
        } else {
            minecraft.objectMouseOver = block;
        }
    }

    private static Vec3 lookVector(float yaw, float pitch) {
        float yawRadians = -yaw * 0.017453292F - (float) Math.PI;
        float pitchRadians = -pitch * 0.017453292F;
        float cosineYaw = net.minecraft.util.MathHelper.cos(yawRadians);
        float sineYaw = net.minecraft.util.MathHelper.sin(yawRadians);
        float cosinePitch = -net.minecraft.util.MathHelper.cos(pitchRadians);
        float sinePitch = net.minecraft.util.MathHelper.sin(pitchRadians);
        return new Vec3(sineYaw * cosinePitch, sinePitch, cosineYaw * cosinePitch);
    }

    /** Vanilla right-click may still have a block hit from an earlier rendered frame. */
    public static boolean cancelStaleBlockClick() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.theWorld == null || minecraft.playerController == null) return false;
        EntityPlayerSP player = minecraft.thePlayer;
        MovingObjectPosition clicked = minecraft.objectMouseOver;
        if (player == null || minecraft.getRenderViewEntity() != player || clicked == null
                || clicked.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) return false;
        ItemStack held = player.getHeldItem();
        if (held == null || !(held.getItem() instanceof ItemBlock)) return false;

        // Do not turn a user's block click into a placement under a different view.
        MoveFixModule fix = module();
        if (fix != null && fix.rotationPlayer == player) {
            FakeRotation rotation = fix.activeRotation();
            if (rotation != null && (Math.abs(RotationMath.difference(player.rotationYaw, rotation.yaw)) > 1.0E-4F
                    || Math.abs(player.rotationPitch - rotation.pitch) > 1.0E-4F)) return true;
        }
        Vec3 eyes = player.getPositionEyes(1.0F);
        Vec3 look = lookVector(player.rotationYaw, player.rotationPitch);
        double reach = minecraft.playerController.getBlockReachDistance();
        Vec3 end = eyes.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
        MovingObjectPosition current = minecraft.theWorld.rayTraceBlocks(eyes, end, false, false, true);
        return current == null || current.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK
                || !current.getBlockPos().equals(clicked.getBlockPos()) || current.sideHit != clicked.sideHit;
    }

    private static MoveFixModule module() {
        Vibe vibe = Vibe.getInstance();
        return vibe == null || vibe.getModuleManager() == null ? null
                : vibe.getModuleManager().getModule(MoveFixModule.class);
    }

    private static final class MoveFixInput extends MovementInput {
        private final MovementInput vanillaInput;
        private final MoveFixModule module;

        private MoveFixInput(MovementInput vanillaInput, MoveFixModule module) {
            this.vanillaInput = vanillaInput;
            this.module = module;
            moveStrafe = vanillaInput.moveStrafe;
            moveForward = vanillaInput.moveForward;
            jump = vanillaInput.jump;
            sneak = vanillaInput.sneak;
        }

        @Override
        public void updatePlayerMoveState() {
            SprintResetModule.prepareInputHook();
            vanillaInput.updatePlayerMoveState();
            moveStrafe = vanillaInput.moveStrafe;
            moveForward = vanillaInput.moveForward;
            jump = vanillaInput.jump;
            sneak = vanillaInput.sneak;
            boolean fixedCameraPath = AutoWalkModule.inputHook(this);
            AntiAFKModule.inputHook(this);
            ScaffoldModule scaffold = Vibe.getInstance() == null || Vibe.getInstance().getModuleManager() == null ? null
                    : Vibe.getInstance().getModuleManager().getModule(ScaffoldModule.class);
            if (scaffold != null) scaffold.beforeMoveInput(this);
            dev.vibe.module.impl.combat.AutoBuffModule.inputHook(this);
            dev.vibe.features.FeatureHooks.input(this);
            if (module.forcedMovementOwner != null) {
                moveForward = module.forcedForward;
                moveStrafe = module.forcedStrafe;
                jump = jump || module.forcedJump;
            } else if (fixedCameraPath) {
                module.correctPathInput(this);
            } else {
                module.correctKeyboardInput(this);
            }
            if (Vibe.getInstance() == null) return;
            // Scaffold edits the corrected keys (sneak, jump, god-bridge strafe).
            if (scaffold != null) scaffold.applyMoveInput(this);
            // Gothaj's Jump velocity mode listens to the finalized movement
            // input, after physical keys and MoveFix correction are known.
            VelocityModule velocity = Vibe.getInstance().getModuleManager().getModule(VelocityModule.class);
            if (velocity != null) velocity.applyJumpInput(this);
            dev.vibe.module.impl.visual.MovementPredictorModule predictor=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.visual.MovementPredictorModule.class);
            if(predictor!=null&&predictor.isEnabled())predictor.capture(this);
        }
    }

    private static final class FakeRotation {
        private final float yaw;
        private final float pitch;

        private FakeRotation(float yaw, float pitch) {
            this.yaw = yaw;
            this.pitch = pitch;
        }
    }
}
