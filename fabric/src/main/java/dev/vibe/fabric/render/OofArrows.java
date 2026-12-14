package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.OofArrowsSettings;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.*;
import org.joml.Matrix4f;
import org.joml.Vector4f;

final class OofArrows {
    private static final OofArrowsSettings s = VibeFabric.MODULES.visuals.indicators;
    private record Arrow(String name, Item projectile, double distance, double angle, boolean visible, int tint) {}

    private static Item projectile(Entity e) {
        if (!s.entities.isSelected("Projectiles") || e.getDeltaMovement().lengthSqr() < 1e-6) return null;
        var type = e.getType();
        if ((type == EntityTypes.ARROW || type == EntityTypes.SPECTRAL_ARROW) && s.projectiles.isSelected("Arrows")) return Items.ARROW;
        if (type == EntityTypes.SNOWBALL && s.projectiles.isSelected("Snowballs")) return Items.SNOWBALL;
        if (type == EntityTypes.EGG && s.projectiles.isSelected("Eggs")) return Items.EGG;
        if (type == EntityTypes.ENDER_PEARL && s.projectiles.isSelected("Ender pearls")) return Items.ENDER_PEARL;
        if ((type == EntityTypes.FIREBALL || type == EntityTypes.SMALL_FIREBALL) && s.projectiles.isSelected("Fireballs")) return Items.FIRE_CHARGE;
        return null;
    }

    private static boolean inView(AABB b, Matrix4f view) {
        Vector4f p = new Vector4f();
        int outside = 31;
        for (int i = 0; i < 8; i++) {
            view.transform(p.set((float)((i & 1) == 0 ? b.minX : b.maxX), (float)((i & 2) == 0 ? b.minY : b.maxY),
                    (float)((i & 4) == 0 ? b.minZ : b.maxZ), 1));
            outside &= (p.w < .001 ? 1 : 0) | (p.x < -p.w ? 2 : 0) | (p.x > p.w ? 4 : 0)
                    | (p.y < -p.w ? 8 : 0) | (p.y > p.w ? 16 : 0);
        }
        return outside == 0;
    }

    static void draw(GuiGraphicsExtractor g, Minecraft client) {
        var camera = client.gameRenderer.mainCamera();
        var view = camera.getViewRotationProjectionMatrix(new Matrix4f());
        var rotation = new Matrix4f().rotation(new org.joml.Quaternionf(camera.rotation()).conjugate()).get(new float[16]);
        var origin = camera.position();
        var list = new ArrayList<Arrow>();
        for (var e : client.level.entitiesForRendering()) {
            if (e == client.player || e == client.getCameraEntity() || !e.isAlive() || e.isSpectator()) continue;
            var icon = projectile(e);
            if (icon == null && !(e instanceof Player && s.entities.isSelected("Players")
                    || e instanceof Enemy && s.entities.isSelected("Hostile mobs")
                    || e instanceof Animal && s.entities.isSelected("Animals"))) continue;
            if (s.ignoreFriends.isEnabled() && e instanceof Player p && VibeFabric.MODULES.friends.isFriend(p)) continue;
            if (s.invisibility.is("Only") && !e.isInvisible() || s.invisibility.is("Exclude") && e.isInvisible()) continue;
            var delta = e.getBoundingBox().getCenter().subtract(origin);
            if (delta.length() > s.range.getDouble()) continue;
            boolean inside = inView(e.getBoundingBox().move(origin.scale(-1)), view);
            if (inside && s.display.is("Out of FOV") || !inside && s.display.is("In FOV")) continue;
            boolean visible = s.visibility.is("All") && s.visibleOpacity.getDouble() == s.occludedOpacity.getDouble()
                    || client.player.hasLineOfSight(e);
            if (visible && s.visibility.is("Occluded only") || !visible && s.visibility.is("Visible only")) continue;
            int tint = e instanceof Player p ? VibeFabric.MODULES.hypixel.murdererColor(p) : 0;
            list.add(new Arrow(icon == null ? e.getName().getString() : new ItemStack(icon).getHoverName().getString(),
                    icon, delta.length(), bearing(rotation, delta.x, delta.y, delta.z), visible, tint));
        }
        list.sort(Comparator.comparingDouble(Arrow::distance));
        int w = g.guiWidth(), h = g.guiHeight();
        for (int i = 0; i < Math.min(list.size(), s.limit.getInt()); i++) {
            var a = list.get(i);
            float size = s.size.getFloat(), length = size * s.length.getFloat(), half = size * s.width.getFloat() * .5f;
            float extent = Math.max(length * .5f, half) + (s.glow.isEnabled() ? s.glowRadius.getFloat() : 0) + 1.5f;
            float[] point = position(w, h, s.radius.getFloat(), extent, s.placement.is("Oval"), a.angle);
            int c = color(s, System.currentTimeMillis(), i, a.distance, a.visible, a.tint);
            if ((c >>> 24) < 4) continue;
            if (a.projectile == null) {
                g.pose().pushMatrix().translate(point[0], point[1]).rotate((float)Math.toRadians(point[2]));
                if (s.glow.isEnabled()) for (int pass = 4; pass >= 1; pass--) {
                    float extra = s.glowRadius.getFloat() * pass / 4;
                    glyph(g, length + extra * 2, half + extra * .6f, VisualWorld.alpha(c, s.glowStrength.getFloat() * .035f * (5-pass)));
                }
                if (s.outline.isEnabled()) glyph(g, length + 2.2f, half + 1.1f, VisualWorld.alpha(s.outlineColor.getArgb(), (c >>> 24) / 255f));
                glyph(g, length, half, c);
                g.pose().popMatrix();
            } else g.item(new ItemStack(a.projectile), Math.round(point[0])-8, Math.round(point[1])-8);
            boolean name = a.projectile == null ? s.names.isEnabled() : s.projectileNames.isEnabled();
            boolean meters = a.projectile == null ? s.distances.isEnabled() : s.projectileDistances.isEnabled();
            String text = (name ? a.name : "") + (meters ? (name ? " · " : "") + Math.round(a.distance) + "m" : "");
            if (!text.isEmpty()) g.text(client.font, text, Math.max(2, Math.min(w-client.font.width(text)-2,
                    Math.round(point[0]-client.font.width(text)*.5f))), Math.max(2, Math.min(h-10, Math.round(point[1]+size+4))), c, true);
        }
    }

    private static void glyph(GuiGraphicsExtractor g, float length, float half, int color) {
        float notch = s.style.is("Triangle") ? -.5f : s.style.is("Chevron") ? .2f : -.18f;
        int n = Math.max(2, Math.round(half * 2));
        g.pose().pushMatrix().scale(length / 128, half / n);
        for (int i = -n; i < n; i++) {
            float t = Math.abs(i + .5f) / n;
            g.fill(Math.round(128 * (notch - (.5f + notch) * t)), i, Math.round(128 * (.5f - t)), i+1, color);
        }
        g.pose().popMatrix();
    }

    public static float[] position(int width,int height,float radius,float size,boolean oval,double bearing) {
        float margin=size+6,ry=Math.max(0,Math.min(radius,Math.min(width,height)/2F-margin));
        float rx=oval?Math.min(width/2F-margin,ry*width/(float)Math.max(1,height)):ry;
        float dx=(float)Math.sin(bearing)*rx,dy=-(float)Math.cos(bearing)*ry;
        return new float[]{width/2F+dx,height/2F+dy,(float)Math.toDegrees(Math.atan2(dy,dx))};
    }
    /** Clockwise from camera-forward; OpenGL camera-right is +X and forward is -Z. */
    public static double bearing(float[] view,double x,double y,double z) {
        double right=view[0]*x+view[4]*y+view[8]*z+view[12];
        double forward=-(view[2]*x+view[6]*y+view[10]*z+view[14]);
        return Math.atan2(right,forward);
    }
    public static int color(OofArrowsSettings s,long now,int index,double distance) {
        return color(s,now,index,distance,true);
    }
    public static int color(OofArrowsSettings s,long now,int index,double distance,boolean lineOfSight) {
        return color(s,now,index,distance,lineOfSight,0);
    }
    public static int color(OofArrowsSettings s,long now,int index,double distance,boolean lineOfSight,int override) {
        double phase=Math.floorMod(now,600000L)*s.speed.getDouble()/6000+index*.085;
        int color=s.color.getArgb();
        if(override!=0)color=override;
        else if(s.colorMode.is("Fade"))color=VisualWorld.blend(color,s.secondary.getArgb(),(float)(.5+.5*Math.sin(phase*Math.PI*2)));
        else if(s.colorMode.is("Rainbow"))color=color&0xFF000000|Color.HSBtoRGB((float)(phase%1),s.saturation.getFloat(),1)&0xFFFFFF;
        float fade=s.distanceFade.isEnabled()?Math.max(s.minimumOpacity.getFloat(),1-(float)(distance/s.range.getDouble())):1;
        fade*=lineOfSight?s.visibleOpacity.getFloat():s.occludedOpacity.getFloat();
        return Math.round((color>>>24)*fade)<<24|color&0xFFFFFF;
    }
}
