package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.EspEffects.SkeletalSettings;
import java.awt.Color;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Capture animated joint positions while the native player model is posed. */
public final class SkeletalRenderer {
    private static final Map<Player, Vec3[]> POSES = new WeakHashMap<>();
    private static final int[][] BONES = {{0,1},{2,3},{4,5},{5,6},{0,7},{1,8},{2,9},{3,10},{6,11}};
    private SkeletalRenderer() {}

    public static void capture(HumanoidModel<?> model, AvatarRenderState state) {
        var client = Minecraft.getInstance();
        var esp = VibeFabric.MODULES.players;
        if (client.level == null || !esp.module.active() || !esp.modes.selected("Skeletal")
                || !(client.level.getEntity(state.id) instanceof Player player) || player == client.player) return;
        var points = points(model, state.skin.model().name().equals("SLIM") ? .5f : 1f);
        POSES.put(player, points);
    }

    private static Vec3[] points(HumanoidModel<?> m, float offset) {
        Vec3[] p = new Vec3[12];
        p[0] = joint(m.rightLeg,0,0);
        p[1] = joint(m.leftLeg,0,0);
        p[2] = joint(m.rightArm,-offset,0);
        p[3] = joint(m.leftArm,offset,0);
        p[4] = p[0].lerp(p[1],.5);
        p[5] = p[2].lerp(p[3],.5);
        p[6] = joint(m.head,0,0);
        p[7] = joint(m.rightLeg,0,12);
        p[8] = joint(m.leftLeg,0,12);
        p[9] = joint(m.rightArm,-offset,10);
        p[10] = joint(m.leftArm,offset,10);
        p[11] = joint(m.head,0,-6);
        return p;
    }

    private static Vec3 joint(ModelPart part, float offset, float length) {
        Vector3f v = new Vector3f(offset,length,0).rotateX(part.xRot).rotateY(part.yRot).rotateZ(part.zRot);
        return new Vec3((v.x+part.x)/16, 1.501-(v.y+part.y)/16, -(v.z+part.z)/16);
    }

    public static int color(SkeletalSettings style, int override, int id, int team, boolean hurt) {
        float hue = (System.currentTimeMillis() % 8000L) / 8000f + id * .11f;
        int base = style.getRainbow().isEnabled() ? Color.HSBtoRGB(hue, .75f, 1) : style.getColor().getArgb();
        int rgb = style.getColor().resolve(base,team,hurt);
        return override == 0 ? rgb : rgb & 0xff000000 | override & 0xffffff;
    }

    public static void draw(Player player, float partial) {
        Vec3[] pose = POSES.get(player);
        if (pose == null) return;
        var modules = VibeFabric.MODULES;
        var esp = modules.players;
        String kind = esp.profiles.kind(player);
        var style = esp.effects.skeletal(kind);
        if (style.getOnlyTargets().isEnabled() && !modules.targets.canTarget(player)) return;
        int color = color(style,esp.profiles.override(kind),player.getId(),modules.targets.teamColor(player),player.hurtTime > 0);
        float angle = -net.minecraft.util.Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot) * (float)Math.PI / 180;
        Vec3 origin = player.getPosition(partial);
        if (player.isShiftKeyDown()) origin = origin.add(0,-.125,0);
        Vec3[] world = new Vec3[pose.length];
        for (int i = 0; i < pose.length; i++) world[i] = origin.add(pose[i].scale(.9375 * player.getScale()).yRot(angle));
        for (int layer = style.getDepthBackplate().isEnabled() ? 1 : 0; layer >= 0; layer--) {
            for (int[] pair : BONES) {
                var line = Gizmos.line(world[pair[0]], world[pair[1]], layer == 0 ? color : 0xb8000000,
                        style.getLineWidth().getFloat() + 2 * layer);
                if (style.getThroughWalls().isEnabled()) line.setAlwaysOnTop();
            }
        }
    }
}
