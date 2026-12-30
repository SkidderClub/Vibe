package dev.vibe.gambling;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.vibe.game.slots.WeaponCase.Item;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

/** The real model of an item in the inventory, turned by the mouse. */
public final class WeaponViewer extends PictureInPictureRenderer<WeaponViewer.View> {
    private static final float DISTANCE = 8, FOCAL = 6;
    private final Projection lens = new Projection();
    private final ProjectionMatrixBuffer buffer = new ProjectionMatrixBuffer("Vibe weapon viewer");
    private WeaponViewer() { }

    static void register() { PictureInPictureRendererRegistry.register(context -> new WeaponViewer()); }

    record View(Item item, float yaw, float pitch, float zoom, int x0, int y0, int x1, int y1,
                ScreenRectangle scissorArea, ScreenRectangle bounds) implements PictureInPictureRenderState {
        @Override public float scale() { return 1; }
    }

    /** The rectangle is in pixels of the GUI, without the scale of the calling screen. */
    static void draw(GuiGraphicsExtractor graphics, Item item, float yaw, float pitch, float zoom, int x0, int y0, int x1, int y1) {
        var clip = graphics.scissorStack.peek();
        graphics.guiRenderState.addPicturesInPictureState(new View(item, yaw, pitch, zoom, x0, y0, x1, y1, clip,
                PictureInPictureRenderState.getBounds(x0, y0, x1, y1, clip)));
    }

    @Override public Class<View> getRenderStateClass() { return View.class; }
    @Override protected String getTextureLabel() { return "Vibe weapon viewer"; }

    @Override protected void renderToTexture(View view, PoseStack ignored, SubmitNodeCollector out) {
        int width = view.x1 - view.x0, height = view.y1 - view.y0;
        lens.setupPerspective(.5f, 30, (float)Math.toDegrees(2 * Math.atan(.5 / FOCAL)), width, height);
        RenderSystem.setProjectionMatrix(buffer.getBuffer(lens), ProjectionType.PERSPECTIVE);
        Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        var weapon = view.item.weapon();
        var skin = view.item.skin();
        float[] frame = WeaponImage.frame(weapon);
        // The visible height at the model is distance over focal length.
        float seen = DISTANCE / FOCAL, scale = view.zoom * Math.min(.86f * seen * width / height / (frame[1] - frame[0]), .82f * seen / frame[3]);
        var pose = new PoseStack();
        pose.translate(0, 0, -DISTANCE);
        pose.rotateDegrees(Axis.XP, view.pitch);
        pose.rotateDegrees(Axis.YP, view.yaw);
        pose.scale(scale, scale, scale);
        pose.translate(-(frame[0] + frame[1]) / 2, -frame[2], 0);
        WeaponImage.model(weapon, pose, (mesh, at) -> mesh.submit(at, out, 0xF000F0, skin));
    }

    @Override public void close() {
        buffer.close();
        super.close();
    }
}
