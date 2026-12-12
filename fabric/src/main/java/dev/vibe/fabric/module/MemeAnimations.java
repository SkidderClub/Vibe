package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.features.BobbleheadSpring;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

public final class MemeAnimations {
    public static final String[] EMOTES = {"Dab", "Sit", "Wave", "Cheer", "Dance", "Bow", "Facepalm", "Stop"};
    private final Option idleSit = Option.toggle("Sit While AFK", true);
    private final Option open = Option.toggle("Open Wheel", false);
    public final Module wheel = Modules.toggle("Emote Wheel", "Meme", "Local third-person emotes and an optional idle sit", false, idleSit, open);
    private final java.util.Map<String, Float> weights = new java.util.HashMap<>();
    private String selected = "Stop";
    private long began, lastInput;
    private float sit, dabAmount, lastPitch, lastYaw;
    private LocalPlayer actor;

    public String selected() { return selected; }
    public void select(String name) {
        if (!java.util.Arrays.asList(EMOTES).contains(name)) return;
        selected = name;
        began = lastInput = System.nanoTime();
    }
    private double elapsed() { return (System.nanoTime() - began) / 1e9; }
    public double idleSeconds() { return (System.nanoTime() - lastInput) / 1e9; }
    public void openWheel(Minecraft client) {
        open.set("Off");
        if (client.player == null) return;
        wheel.enabled().set("On");
        client.gui.setScreen(new dev.vibe.fabric.screen.EmoteWheel(this));
    }
    private void updateWheel(Minecraft client, LocalPlayer p) {
        if (open.on()) openWheel(client);
        if (actor != p || !wheel.active() && !weights.isEmpty()) {
            actor = p;
            select("Stop");
            sit = dabAmount = 0;
            weights.clear();
        }
        if (p == null) return;
        var keys = client.options;
        boolean moving = keys.keyUp.isDown() || keys.keyDown.isDown() || keys.keyLeft.isDown()
                || keys.keyRight.isDown() || keys.keyJump.isDown();
        if (moving || keys.keyAttack.isDown() || keys.keyUse.isDown() || keys.keyShift.isDown()
                || p.getXRot() != lastPitch || p.getYRot() != lastYaw) lastInput = System.nanoTime();
        lastPitch = p.getXRot();
        lastYaw = p.getYRot();
        if (!wheel.active()) return;
        if ("Sit".equals(selected)) {
            if (moving) selected = "Stop";
        } else if (!"Stop".equals(selected) && elapsed() >= switch (selected) {
            case "Dance" -> 5;
            case "Wave", "Cheer" -> 3;
            default -> 2;
        }) selected = "Stop";
        if ("Stop".equals(selected) && !moving && Math.hypot(p.getX()-p.xo, p.getZ()-p.zo) <= .015
                && p.onGround() && idleSit.on() && idleSeconds() >= 120) select("Sit");
        sit += (("Sit".equals(selected) && !p.isPassenger() ? 1 : 0) - sit) * .3f;
        dabAmount += (("Dab".equals(selected) ? 1 : 0) - dabAmount) * .4f;
        for (String name : EMOTES) {
            float weight = weight(null, name);
            weights.put(name, weight + ((selected.equals(name) ? 1 : 0) - weight) * .3f);
        }
    }

    private float weight(String preview, String name) {
        return preview == null ? weights.getOrDefault(name, 0f) : preview.equals(name) ? 1f : 0f;
    }

    private static float blend(float a, float b, float t) { return a + (b - a) * t; }

    private void applyWheel(HumanoidModel<?> b, String preview) {
        float sit = preview == null ? this.sit : weight(preview, "Sit");
        float dab = preview == null ? dabAmount : weight(preview, "Dab");
        var bones = new net.minecraft.client.model.geom.ModelPart[]{b.head, b.body, b.rightArm, b.leftArm, b.rightLeg, b.leftLeg};
        if(sit>.001F){for(var bone:bones)bone.y+=10.5F*sit;
            b.rightLeg.xRot=blend(b.rightLeg.xRot,-1.55F,sit);
        b.leftLeg.xRot=blend(b.leftLeg.xRot,-1.55F,sit);
        b.rightLeg.yRot=-.2F*sit;
        b.leftLeg.yRot=.2F*sit;
            b.rightArm.xRot=blend(b.rightArm.xRot,-.55F,sit);
        b.leftArm.xRot=blend(b.leftArm.xRot,-.55F,sit);
        b.body.xRot=.05F*sit;
        }
        if(dab>.001F)applyDab(b, dab);
        double time=preview==null?elapsed():System.nanoTime()/1E9;
        float wave=weight(preview, "Wave"),cheer=weight(preview, "Cheer"),dance=weight(preview, "Dance"),bow=weight(preview, "Bow"),palm=weight(preview, "Facepalm");
        b.rightArm.xRot=blend(b.rightArm.xRot,-2.8F,wave);
        b.rightArm.zRot=blend(b.rightArm.zRot,-.4F+(float)Math.sin(time*11)*.35F,wave);
        b.rightArm.xRot=blend(b.rightArm.xRot,-2.8F,cheer);
        b.leftArm.xRot=blend(b.leftArm.xRot,-2.8F,cheer);
        b.rightArm.zRot-=cheer*.55F;
        b.leftArm.zRot+=cheer*.55F;
        float sway=(float)Math.sin(time*7);
        b.body.zRot+=sway*.16F*dance;
        b.head.zRot-=sway*.12F*dance;
        b.rightArm.zRot-=dance*(.65F+sway*.5F);
        b.leftArm.zRot+=dance*(.65F-sway*.5F);
        b.rightLeg.xRot+=sway*.45F*dance;
        b.leftLeg.xRot-=sway*.45F*dance;
        b.body.xRot=blend(b.body.xRot,.65F,bow);
        b.head.xRot=blend(b.head.xRot,.45F,bow);
        b.head.xRot=blend(b.head.xRot,.35F,palm);
        b.rightArm.xRot=blend(b.rightArm.xRot,-2.45F,palm);
        b.rightArm.yRot=blend(b.rightArm.yRot,-.5F,palm);
        b.rightArm.zRot=blend(b.rightArm.zRot,-.25F,palm);
    }

    private final Option strength = Option.decimal("Strength", .65, 0, 2, .05);
    private final Option damping = Option.decimal("Damping", .75, .45, .95, .01);
    public final Module bobblehead = Modules.toggle("Bobblehead", "Meme", "A spring-driven cosmetic head wobble", false, strength, damping);
    final Module dab = Modules.toggle("Dab", "Meme", "Celebrate your kills with a third-person dab", false);
    private final BobbleheadSpring spring = new BobbleheadSpring();
    private LocalPlayer bobblePlayer, dabPlayer;
    private int dabStart;

    public void tick(Minecraft client) {
        LocalPlayer player = client.player;
        updateWheel(client, player);
        if (!dab.active() || dabPlayer != player || player == null || !player.isAlive()) dabPlayer = null;
        if (!bobblehead.active() || player == null || !player.isAlive()) {
            bobblePlayer = null;
            return;
        }
        float verticalSpeed = (float)player.getDeltaMovement().y;
        if (bobblePlayer != player) {
            bobblePlayer = player;
            spring.start(player.getYRot(), verticalSpeed);
        } else spring.tick(player.getYRot(), verticalSpeed, (float)damping.decimal());
    }

    public void confirmedKill(LocalPlayer player) {
        if (!dab.active() || !player.isAlive()) return;
        dabPlayer = player;
        dabStart = player.tickCount;
    }

    public void pose(HumanoidModel<?> model, AvatarRenderState state) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || client.level == null) return;
        if (client.gui.screen() instanceof dev.vibe.fabric.screen.EmoteWheel screen && state == screen.portrait) {
            applyWheel(model, screen.preview);
            return;
        }
        if (state.id != player.getId() || client.options.getCameraType().isFirstPerson()) return;
        if (wheel.active()) applyWheel(model, null);
        if (bobblehead.active() && player == bobblePlayer) {
            model.head.zRot += spring.roll((float)strength.decimal());
            model.head.xRot += spring.pitch((float)strength.decimal());
        }
        if (!dab.active() || dabPlayer != player) return;
        float ticks = state.ageInTicks - dabStart;
        if (ticks < 0 || ticks >= 40) return;
        float amount = smooth(ticks / 7) * (1 - smooth((ticks - 28) / 12));
        applyDab(model, amount);
    }

    private static void applyDab(HumanoidModel<?> model, float amount) {
        model.head.xRot = Mth.lerp(amount, model.head.xRot, .58F);
        model.head.yRot = Mth.lerp(amount, model.head.yRot, .45F);
        model.rightArm.xRot = Mth.lerp(amount, model.rightArm.xRot, -.35F);
        model.rightArm.yRot = Mth.lerp(amount, model.rightArm.yRot, -.65F);
        model.rightArm.zRot = Mth.lerp(amount, model.rightArm.zRot, -2F);
        model.leftArm.xRot = Mth.lerp(amount, model.leftArm.xRot, -.12F);
        model.leftArm.yRot = Mth.lerp(amount, model.leftArm.yRot, .1F);
        model.leftArm.zRot = Mth.lerp(amount, model.leftArm.zRot, -2.25F);
        model.body.xRot += .08F * amount;
    }

    private static float smooth(float value) {
        float t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
