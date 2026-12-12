package dev.vibe.fabric.module;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.companion.CompanionFollower;
import dev.vibe.setting.*;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class PocketPetsModule {
    private final java.util.List<Modules.Option> options = new java.util.ArrayList<>();
    private <T extends Setting<?>> T addSetting(T setting) {
        options.add(Modules.Option.legacy(setting));
        return setting;
    }
    public final ModeSetting pet=addSetting(new ModeSetting("Pet","Ghost","Ghost","Rubber Duck"));
    public final NumberSetting distance=addSetting(new NumberSetting("Follow Distance",1.4,.7,3,.1));
    public final NumberSetting radius=addSetting(new NumberSetting("Stay Within",6,3,12,.5));
    public final NumberSetting speed=addSetting(new NumberSetting("Follow Speed",1,.5,1.5,.05));
    public final NumberSetting size=addSetting(new NumberSetting("Size",.65,.35,1.2,.05));
    public final BooleanSetting perch=addSetting(new BooleanSetting("Perch While Idle",false));
    public final ColorSetting ghostColor=addSetting(new ColorSetting("Ghost Color",0xFFDFE9F7,()->pet.is("Ghost")));
    public final ColorSetting duckColor=addSetting(new ColorSetting("Duck Color",0xFFFFD254,()->pet.is("Rubber Duck")));
    public final CompanionFollower follower=new CompanionFollower();

    public final Modules.Module module = Modules.toggle("Pocket Pets", "Meme",
            "Small collision-aware companions with their own idle behaviour", false, options.toArray(Modules.Option[]::new));
    private Vec3 perched;

    public void tick(Minecraft client) {
        var p = client.player;
        var level = client.level;
        perched = null;
        if (!module.active() || p == null || level == null) {
            if (follower.active) follower.clear();
            return;
        }
        double s = size.getDouble();
        follower.tick(level,p,distance.getDouble(),radius.getDouble(),speed.getDouble(),.24*s);
        if (!perch.isEnabled() || VibeFabric.MODULES.meme.idleSeconds() <= 5 || !p.onGround() || p.isShiftKeyDown()) return;
        double a = Math.toRadians(p.yBodyRot);
        Vec3 at = p.position().add(Math.cos(a)*.38,1.38,Math.sin(a)*.38);
        AABB box = new AABB(at,at.add(0,.5*s,0)).inflate(.18*s,0,.18*s);
        if (level.hasChunkAt(BlockPos.containing(at)) && !level.getBlockCollisions(p,box).iterator().hasNext()) perched = at;
    }

    public void submit(LevelSubmitContext context) {
        var mc = Minecraft.getInstance();
        if (!module.active() || !follower.active || mc.player == null) return;
        float partial = context.levelState().cameraRenderState.cameraEntityPartialTicks;
        Vec3 point = perched == null ? new Vec3(follower.previousX,follower.previousY,follower.previousZ)
                .lerp(new Vec3(follower.x,follower.y,follower.z),partial) : perched;
        Vec3 pos = point.subtract(mc.gameRenderer.mainCamera().position());
        double age = mc.player.tickCount + partial;
        var pose = context.poseStack();
        pose.pushPose();
        try {
            pose.translate(pos.x,pos.y,pos.z);
            float scale = size.getFloat();
            pose.scale(scale,scale,scale);
            pose.rotate(Axis.YP.rotationDegrees(-follower.yaw));
            boolean ghost = pet.is("Ghost");
            if (ghost) pose.translate(0,.12+Math.sin(age*.075)*.035,0);
            else pose.rotate(Axis.ZP.rotationDegrees(follower.walkAmount*8*(float)Math.sin(age*.8)));
            int color = (ghost ? ghostColor : duckColor).getArgb();
            context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.debugQuads(),
                    (matrix,vertices) -> new Mesh(matrix,vertices).draw(age,ghost,color));
        } finally { pose.popPose(); }
    }

    private record Mesh(PoseStack.Pose matrix, VertexConsumer vertices) {
        private void draw(double age, boolean ghost, int color) {
            if(ghost){ghost(color,age);
                oval(-.075,.29,.173,.033,.052,.015,0xFF17233A);
                oval(.075,.29,.173,.033,.052,.015,0xFF17233A);
                oval(-.084,.31,.185,.009,.014,.005,0xFFF9FDFF);
                oval(.066,.31,.185,.009,.014,.005,0xFFF9FDFF);
                oval(0,.20,.184,.018,.023,.009,0xFF31445E);
            }else{
                oval(0,.15,0,.22,.15,.28,color);
                oval(0,.33,.17,.145,.15,.14,color);
                oval(0,.285,.315,.12,.035,.085,0xFFE78E32);
                oval(-.09,.36,.272,.02,.025,.013,0xFF242536);
                oval(.09,.36,.272,.02,.025,.013,0xFF242536);
                oval(-.197,.18,-.025,.04,.075,.16,0xFFE9B43C);
                oval(.197,.18,-.025,.04,.075,.16,0xFFE9B43C);
                oval(0,.21,-.235,.10,.09,.13,0xFFF4C247);
            }

        }
        private void vertex(double x,double y,double z,int color,double light) {
            int rgb = color & 0xff000000 | (int)((color>>16&255)*light)<<16
                    | (int)((color>>8&255)*light)<<8 | (int)((color&255)*light);
            vertices.addVertex(matrix,(float)x,(float)y,(float)z).setColor(rgb);
        }
        // Convert the Legacy quad strips to independent quads in the same angular order.
        private void ghost(int color,double age) {
            for(int band=0;band<10;band++) for(int i=0;i<24;i++) for(int corner=0;corner<4;corner++){
                double a=(i+(corner>1?1:0))*Math.PI*2/24;
                int row=band+(corner==1||corner==2?1:0);
                double t=row/10.,r=.19*Math.sqrt(Math.max(0,1-Math.pow(Math.max(0,(t-.45)/.55),2))),y=.07+t*.4;
                if(row==0)y+=Math.sin(a*5+age*.06)*.022;
                vertex(Math.sin(a)*r,y,Math.cos(a)*r,color,.76+.24*Math.max(0,Math.sin(a)*.6+Math.cos(a)*.4));
            }
        }
        private void oval(double x,double y,double z,double rx,double ry,double rz,int color) {
            for(int j=0;j<8;j++) for(int i=0;i<16;i++) for(int corner=0;corner<4;corner++){
                double a=(i+(corner>1?1:0))*Math.PI*2/16;
                double b=-Math.PI/2+(j+(corner==1||corner==2?1:0))*Math.PI/8;
                vertex(x+Math.sin(a)*Math.cos(b)*rx,y+Math.sin(b)*ry,z+Math.cos(a)*Math.cos(b)*rz,
                        color,.68+.32*Math.max(0,Math.sin(b)*.5+Math.cos(a)*Math.cos(b)*.5));
            }
        }
    }
}
