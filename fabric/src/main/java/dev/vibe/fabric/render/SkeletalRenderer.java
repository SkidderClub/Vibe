package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.QualityOfLife;
import dev.vibe.fabric.module.EspEffects.SkeletalSettings;
import java.awt.Color;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.mixin.AvatarPoseAccess;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Pose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.lwjgl.system.MemoryStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Capture animated joint positions while the native player model is posed. */
public final class SkeletalRenderer {
    private static final int[][] BONES = {{0,1},{2,3},{4,5},{5,6},{0,7},{1,8},{2,9},{3,10},{6,11}};
    private SkeletalRenderer() {}

    public static boolean drawWireframe(AbstractClientPlayer player, float partial, Vec3 offset, int color) {
        AvatarPose posed = pose(player, partial);
        if (posed == null) return false;
        Vec3[] joints = posed.joints();
        for (int[] bone : BONES)
            net.minecraft.gizmos.Gizmos.line(joints[bone[0]].add(offset), joints[bone[1]].add(offset), color, 1.5f);
        return true;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static AvatarPose pose(AbstractClientPlayer player, float partial) {
        var client = Minecraft.getInstance();
        if (!(client.getEntityRenderDispatcher().getRenderer(player) instanceof AvatarRenderer renderer)) return null;
        AvatarRenderState state = renderer.createRenderState();
        renderer.extractRenderState(player, state, partial);
        var model = (net.minecraft.client.model.player.PlayerModel) renderer.getModel();

        var avatar = (AvatarPoseAccess)renderer;
        var pose = new PoseStack();
        Direction bed = state.bedOrientation;
        if (state.hasPose(Pose.SLEEPING) && bed != null) {
            float shift = state.eyeHeight - .1f;
            pose.translate(-bed.getStepX() * shift, 0, -bed.getStepZ() * shift);
        }
        pose.scale(state.scale, state.scale, state.scale);
        avatar.vibe$setupRotations(state, pose, state.bodyRot, state.scale);
        pose.scale(-1, -1, 1);
        avatar.vibe$scale(state, pose);
        pose.translate(0, -1.501f, 0);
        Vec3 origin = new Vec3(state.x, state.y, state.z).add(renderer.getRenderOffset(state));
        return new AvatarPose(state, model, pose, origin);
    }

    record AvatarPose(AvatarRenderState state, net.minecraft.client.model.player.PlayerModel model, PoseStack transform, Vec3 origin) {
        Vec3[] joints() {
            model.setupAnim(state);
            return points(state, model, transform, origin);
        }
    }

    private static Vec3[] points(AvatarRenderState state, net.minecraft.client.model.player.PlayerModel model,
                                 PoseStack pose, Vec3 origin) {
        float arm = state.skin.model().name().equals("SLIM") ? .5f : 1f;
        Vec3[] p = new Vec3[12];
        p[0] = joint(pose, origin, model.rightLeg, 0, 0);
        p[1] = joint(pose, origin, model.leftLeg, 0, 0);
        p[2] = joint(pose, origin, model.rightArm, -arm, 0);
        p[3] = joint(pose, origin, model.leftArm, arm, 0);
        p[4] = p[0].lerp(p[1], .5);
        p[5] = p[2].lerp(p[3], .5);
        p[6] = joint(pose, origin, model.head, 0, 0);
        p[7] = joint(pose, origin, model.rightLeg, 0, 12);
        p[8] = joint(pose, origin, model.leftLeg, 0, 12);
        p[9] = joint(pose, origin, model.rightArm, -arm, 10);
        p[10] = joint(pose, origin, model.leftArm, arm, 10);
        p[11] = joint(pose, origin, model.head, 0, -6);
        return p;
    }

    private static Vec3 joint(PoseStack pose, Vec3 origin, ModelPart part, float offset, float length) {
        pose.pushPose();
        part.translateAndRotate(pose);
        var point = pose.last().pose().transformPosition(offset / 16, length / 16, 0, new org.joml.Vector3f());
        pose.popPose();
        return origin.add(point.x, point.y, point.z);
    }

    public static Vec3[] preview(AvatarRenderState state) {
        var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(state);
        var model = (net.minecraft.client.model.player.PlayerModel)renderer.getModel();
        var pose = new PoseStack();
        var access = (AvatarPoseAccess)renderer;
        access.vibe$setupRotations(state, pose, state.bodyRot, state.scale);
        pose.scale(-1, -1, 1);
        access.vibe$scale(state, pose);
        pose.translate(0, -1.501f, 0);
        model.setupAnim(state);
        return points(state, model, pose, Vec3.ZERO);
    }

    public static void segments(java.util.function.BiConsumer<Integer, Integer> consumer) {
        for (var pair : BONES) consumer.accept(pair[0], pair[1]);
    }

    private record Figure(Vec3[] joints, int color, float width, boolean border, boolean walls) {}
    private static final java.util.List<Figure> figures = new java.util.ArrayList<>();

    public static void begin() { figures.clear(); }

    public static void render(RenderTarget main, CameraRenderState camera) {
        if (figures.isEmpty() || !main.hasDepth()) return;
        for (var figure : figures) try (var stack = MemoryStack.stackPush()) {
            int c = figure.color;
            var data = Std140Builder.onStack(stack, 64 + 32 + BONES.length * 32)
                    .putMat4f(WorldProjection.view(camera))
                    .putVec4(main.width, main.height, figure.width, figure.border ? 1 : 0)
                    .putVec4((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, (c >>> 24) / 255f);
            for (var pair : BONES) for (int i : pair) {
                var point = figure.joints[i].subtract(camera.pos);
                data.putVec4((float)point.x, (float)point.y, (float)point.z, figure.walls ? 1 : 0);
            }
            ImpactRenderer.skeleton(main, data, BONES.length * 6 * (figure.border ? 2 : 1));
        }
        figures.clear();
    }

    public static int color(SkeletalSettings style, int override, int id, int team, boolean hurt) {
        float hue = (System.currentTimeMillis() % 8000L) / 8000f + id * .11f;
        int base = style.getRainbow().isEnabled() ? Color.HSBtoRGB(hue, .75f, 1) : style.getColor().getArgb();
        int rgb = style.getColor().resolve(base,team,hurt);
        return override == 0 ? rgb : rgb & 0xff000000 | override & 0xffffff;
    }

    public static void draw(Player player, float partial) {
        var modules = VibeFabric.MODULES;
        var esp = modules.players;
        String kind = esp.profiles.kind(player);
        var style = esp.effects.skeletal(kind);
        if (style.getOnlyTargets().isEnabled() && !modules.targets.canTarget(player)) return;
        int color = color(style,esp.profiles.override(kind),player.getId(),modules.targets.teamColor(player),player.hurtTime > 0);
        color = QualityOfLife.tint(color, QualityOfLife.opacity(player));
        if (!(player instanceof AbstractClientPlayer avatar)) return;
        AvatarPose pose = pose(avatar, partial);
        if (pose == null) return;
        figures.add(new Figure(pose.joints(), color, style.getLineWidth().getFloat(),
                style.getDepthBackplate().isEnabled(), style.getThroughWalls().isEnabled()));
    }
}
