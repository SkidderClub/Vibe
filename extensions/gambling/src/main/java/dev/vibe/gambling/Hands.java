package dev.vibe.gambling;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;

/** The player's own arms, placed by where the fist is instead of by the shoulder. */
final class Hands {
    /** While a weapon is held the forearm lies on its side, so gloves turn the back of the hand up to the viewer. */
    static boolean holding;
    private Hands() { }

    static void submit(PoseStack pose, SubmitNodeCollector submits, AvatarRenderState state, HumanoidArm arm,
                       int light, float size, float swing, float twist) {
        if (state.isInvisible) return;
        AvatarRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(state);
        var skin = state.skin.body().texturePath();
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        pose.pushPose();
        holding = true;
        try {
            place(pose, side, size, swing, twist);
            // Undo the model's shoulder pivot and default arm splay.
            pose.rotateDegrees(Axis.ZP, -side * 5.72958f);
            pose.translate(side * 5 / 16f, -2 / 16f, 0);
            if (arm == HumanoidArm.RIGHT) renderer.submitRightHand(pose, submits, light, skin, state.showRightSleeve);
            else renderer.submitLeftHand(pose, submits, light, skin, state.showLeftSleeve);
        } finally {
            holding = false;
            pose.popPose();
        }
    }

    /** Turns the forearm about the fist at the origin. */
    static void place(PoseStack pose, float side, float size, float swing, float twist) {
        pose.rotateDegrees(Axis.ZP, side * (41 + swing));
        pose.rotateDegrees(Axis.XP, -44);
        pose.rotateDegrees(Axis.YP, side * (12 + twist));
        pose.scale(.86f * size, 1.18f * size, .86f * size);
        pose.translate(side * .056f, -.526f, 0);
    }
}
