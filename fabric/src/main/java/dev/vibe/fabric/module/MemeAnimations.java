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
    private final Option strength = Option.decimal("Strength", .65, 0, 2, .05);
    private final Option damping = Option.decimal("Damping", .75, .45, .95, .01);
    public final Module bobblehead = Modules.toggle("Bobblehead", "Meme", "A spring-driven cosmetic head wobble", false, strength, damping);
    final Module dab = Modules.toggle("Dab", "Meme", "Celebrate your kills with a third-person dab", false);
    private final BobbleheadSpring spring = new BobbleheadSpring();
    private LocalPlayer bobblePlayer, dabPlayer;
    private int dabStart;

    public void tick(Minecraft client) {
        LocalPlayer player = client.player;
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
        if (player == null || client.level == null || state.id != player.getId() || client.options.getCameraType().isFirstPerson()) return;
        if (bobblehead.active() && player == bobblePlayer) {
            model.head.zRot += spring.roll((float)strength.decimal());
            model.head.xRot += spring.pitch((float)strength.decimal());
        }
        if (!dab.active() || dabPlayer != player) return;
        float ticks = state.ageInTicks - dabStart;
        if (ticks < 0 || ticks >= 40) return;
        float amount = smooth(ticks / 7) * (1 - smooth((ticks - 28) / 12));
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
