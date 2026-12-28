package dev.vibe.gambling;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import org.joml.Vector3f;

/** A bow shown as a gun. Drawing the bow takes aim and letting go fires. Cosmetic only, the arrow stays the game's. */
public final class GunView {
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float BLEND_TICKS = 3, CASE_TICKS = 11;
    private static GunType type = GunType.RIFLE;
    private static KnifeMotion.Clip clip;
    private static boolean inspecting, request;
    private static float time, previousTime, aim, previousAim;
    private static float[] from;
    private static float fade = 1, previousFade = 1;
    /** Ticks since the last shot and since its case left the gun. */
    private static float shot = 100, brass = 100;
    private static float charge, spin;
    private static int shots;
    private static InteractionHand gunHand;
    private static Item held;
    private static int slot;

    private GunView() { }

    public static boolean inspecting() { return inspecting; }
    public static int shots() { return shots; }
    /** Starts the inspect, or stops it when it runs. */
    public static void inspect() { request = true; }

    public static void tick(Minecraft client) {
        var visual = VibeFabric.MODULES.visuals;
        var player = client.player;
        var settings = WeaponSettings.INSTANCE;
        boolean asked = request;
        request = false;
        InteractionHand hand = null;
        if (player != null && visual.animations.active() && client.options.getCameraType().isFirstPerson()) {
            if (settings.gunFor(player.getMainHandItem())) hand = InteractionHand.MAIN_HAND;
            else if (settings.gunFor(player.getOffhandItem())) hand = InteractionHand.OFF_HAND;
        }
        previousTime = time;
        previousAim = aim;
        previousFade = fade;
        Item item = hand == null ? null : player.getItemInHand(hand).getItem();
        int selected = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : -1;
        var chosen = GunType.of(settings.gun.getValue());
        if (item != held || hand != gunHand || selected != slot || chosen != type) {
            held = item;
            slot = selected;
            gunHand = hand;
            type = chosen;
            aim = previousAim = charge = 0;
            from = null;
            fade = previousFade = 1;
            shot = brass = 100;
            play(GunMotion.of(type).draw(), false);
        }
        if (hand == null) {
            inspecting = false;
            return;
        }
        if (client.isPaused()) return;
        var set = GunMotion.of(type);
        float rate = visual.animation.animationSpeed.getFloat();
        shot += 1;
        brass += 1;
        fade = Math.min(1, fade + rate / BLEND_TICKS);
        if (clip != null) {
            time += rate;
            // Pumps and bolts throw the case when they come back, everything else right away.
            float open = type.pump() ? 7 : type == GunType.SNIPER ? 10 : -1;
            if (clip == set.fire() && previousTime < open && time >= open) brass = 0;
            if (previousTime >= clip.length()) {
                inspecting = false;
                clip = null;
            }
        }
        boolean drawing = player.isUsingItem() && player.getUsedItemHand() == hand;
        if (drawing) charge = BowItem.getPowerForTime(player.getTicksUsingItem());
        else if (charge > 0) {
            // The game shoots from a tenth of the full draw.
            if (charge >= .1f) {
                shots++;
                shot = 0;
                spin = (float)Math.random() * 60;
                if (!type.pump() && type != GunType.SNIPER) brass = 0;
                change(set.fire(), false, false);
            }
            charge = 0;
        }
        aim = drawing ? Math.max(aim, Math.min(1, aim + .25f * rate) * .55f + .45f * charge) : Math.max(0, aim - .14f * rate);
        boolean busy = drawing || player.isUsingItem() || client.gui.screen() != null || clip == set.fire() || clip == set.draw();
        if (inspecting && (busy || asked)) change(null, false, true);
        else if (asked && !busy) change(set.inspect(), true, true);
    }

    /** Take over from whatever is on screen right now. A shot starts at full speed instead. */
    private static void change(KnifeMotion.Clip next, boolean inspect, boolean smooth) {
        var set = GunMotion.of(type);
        float[] target = next == null ? set.ready() : next.at(0);
        from = smooth || clip != null ? KnifeMotion.near(clipPose(1), target) : null;
        fade = previousFade = smooth ? 0 : from == null ? 1 : .5f;
        play(next, inspect);
    }

    private static void play(KnifeMotion.Clip next, boolean inspect) {
        clip = next;
        time = previousTime = 0;
        inspecting = inspect;
    }

    private static float[] clipPose(float partial) {
        float[] pose = clip == null ? GunMotion.of(type).ready() : clip.at(previousTime + partial * (time - previousTime));
        float weight = previousFade + partial * (fade - previousFade);
        return from != null && weight < 1 ? KnifeMotion.blend(from, pose, weight) : pose;
    }

    private static float[] pose(float partial) {
        return aimed(type, clipPose(partial), previousAim + partial * (aim - previousAim));
    }

    /** Aiming is added on top, so a bolt can still cycle while the next shot is drawn. */
    static float[] aimed(GunType type, float[] pose, float aim) {
        if (aim <= 0) return pose;
        var set = GunMotion.of(type);
        float weight = KnifeMotion.smooth(aim);
        pose = pose.clone();
        for (int i = 0; i <= KnifeMotion.ROLL; i++) pose[i] += (set.aim()[i] - set.ready()[i]) * weight;
        return pose;
    }

    public static void submit(AvatarRenderState avatar, FirstPersonHandsAndItemsRenderState hands, InteractionHand hand,
                              PoseStack pose, SubmitNodeCollector submits, int light, float partial) {
        var settings = WeaponSettings.INSTANCE;
        var offsets = WeaponSettings.INSTANCE.animation();
        boolean main = hand == InteractionHand.MAIN_HAND;
        HumanoidArm arm = main ? avatar.mainArm : avatar.mainArm.getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        var shown = GunType.of(settings.gun.getValue());
        boolean current = hand == gunHand && shown == type;
        float[] grip = current ? pose(partial) : GunMotion.of(shown).ready();
        float calm = current ? 1 - .75f * (previousAim + partial * (aim - previousAim)) : 1;
        float breathe = .005f * calm * (float)Math.sin(avatar.ageInTicks * .1f), drift = .003f * calm * (float)Math.sin(avatar.ageInTicks * .063f);
        pose.pushPose();
        try {
            pose.translate(side * (offsets.offsetX.getFloat() + drift), offsets.offsetY.getFloat() + breathe, offsets.offsetZ.getFloat());
            Vector3f right = new Vector3f(), left = new Vector3f();
            hands(shown, side, grip, right, left);
            float seen = grip[KnifeMotion.LEFT];
            if (seen > .01f && (!main || hands.offHandItem.isEmpty()) && (main || hands.mainHandItem.isEmpty())) {
                pose.pushPose();
                pose.translate(left.x - side * .16f * (1 - seen), left.y - .5f * (1 - seen), left.z);
                Hands.submit(pose, submits, avatar, arm.getOpposite(), light, .68f, frontSwing(shown), 0);
                pose.popPose();
            }
            pose.pushPose();
            pose.translate(right.x, right.y, right.z);
            Hands.submit(pose, submits, avatar, arm, light, .68f, grip[KnifeMotion.ARM], grip[KnifeMotion.FOREARM]);
            pose.popPose();
            hold(pose, side, grip, shown);
            var skin = settings.skin(shown);
            shown.model().draw(pose, shown, grip[GunMotion.SLIDE], grip[GunMotion.DROP], (mesh, at) -> mesh.submit(at, submits, light, skin));
            if (!current) return;
            float fired = shot + partial;
            if (fired < 1.9f) flash(pose, shown, fired, spin, mesh -> mesh.submit(pose, submits, FULL_BRIGHT, KnifeSkin.VANILLA));
            float flown = brass + partial;
            if (flown < CASE_TICKS) brass(pose, shown, flown, mesh -> mesh.submit(pose, submits, light, KnifeSkin.VANILLA));
        } finally { pose.popPose(); }
    }

    static float frontSwing(GunType shown) { return shown == GunType.HEAVY_PISTOL ? 4 : 16; }

    static void flash(PoseStack pose, GunType shown, float age, float turn, java.util.function.Consumer<KnifeMesh> out) {
        pose.pushPose();
        pose.translate(shown.muzzle[0] - 1, shown.muzzle[1], 0);
        pose.rotateDegrees(Axis.XP, turn);
        float size = (age < .9f ? .8f + .5f * age : 1.25f - .6f * (age - .9f)) * (shown == GunType.SHOTGUN || shown == GunType.SNIPER ? 1.35f : 1);
        pose.scale(size, size, size);
        out.accept(GunModel.FLASH);
        pose.translate(-1.5f, 0, 0);
        pose.rotateDegrees(Axis.YP, 90);
        out.accept(GunModel.STAR);
        pose.popPose();
    }

    /** Out to the right, up and then down, tumbling. */
    static void brass(PoseStack pose, GunType shown, float age, java.util.function.Consumer<KnifeMesh> out) {
        pose.pushPose();
        float x = shown == GunType.BULLPUP ? 17 : shown == GunType.HEAVY_PISTOL ? -6 : -4;
        pose.translate(x + age * 1.1f, 5.4f + age * 3.1f - age * age * .52f, -2.6f - age * 3.6f);
        pose.rotateDegrees(Axis.YP, 20 + age * 38);
        pose.rotateDegrees(Axis.ZP, age * 61);
        float size = shown == GunType.SHOTGUN ? .8f : shown == GunType.HEAVY_PISTOL || shown == GunType.SMG ? .42f : .6f;
        pose.scale(size, size, size);
        out.accept(GunModel.CASE);
        pose.popPose();
    }

    /** From the camera to the space of the model. */
    static void hold(PoseStack pose, float side, float[] grip, GunType shown) {
        pose.translate(side * grip[KnifeMotion.X], grip[KnifeMotion.Y], grip[KnifeMotion.Z]);
        pose.rotateDegrees(Axis.YP, side * grip[KnifeMotion.TURN]);
        pose.rotateDegrees(Axis.ZP, side * grip[KnifeMotion.TILT]);
        pose.rotateDegrees(Axis.XP, grip[KnifeMotion.ROLL]);
        pose.scale(side * shown.scale, shown.scale, shown.scale);
        pose.translate(-shown.grip[0], -shown.grip[1], 0);
    }

    /** Where both fists are for a pose. They hold on to the gun, so they follow every turn of it. */
    static void hands(GunType shown, float side, float[] grip, Vector3f right, Vector3f left) {
        var pose = new PoseStack();
        hold(pose, side, grip, shown);
        float slide = grip[GunMotion.SLIDE] * shown.travel, drop = grip[GunMotion.DROP], hand = Math.clamp(grip[GunMotion.HAND], 0, 2);
        float[] handle = {shown.handle[0] + slide, shown.handle[1]};
        // The knob of a bolt sits on the right, a charging handle on the left.
        float reach = grip[GunMotion.RIGHT];
        at(pose, shown.grip, handle, reach, -7 * reach, right);
        float[] fore = shown.pump() ? new float[]{shown.fore[0] + slide, shown.fore[1]} : shown.fore;
        float[] magazine = {shown.magazine[0] - 3 * drop, shown.magazine[1] - 26 * drop};
        if (hand <= 1) at(pose, fore, magazine, hand, 1.5f * hand, left);
        else at(pose, magazine, handle, hand - 1, 1.5f + 4 * (hand - 1), left);
    }

    private static void at(PoseStack pose, float[] a, float[] b, float t, float z, Vector3f out) {
        pose.last().pose().transformPosition(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t - 1.5f, z, out);
    }
}
