package dev.vibe.ambience;

import dev.vibe.ui.effect.EffectProgram;
import dev.vibe.ui.effect.EffectState;
import dev.vibe.ui.effect.FogRenderer;
import dev.vibe.ui.effect.SceneTexture;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.util.Vec3;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.util.vector.Matrix4f;
import org.lwjgl.util.vector.Vector4f;

/** Local coloured lighting reconstructed from the visible world depth. */
final class ShineRenderer implements AutoCloseable {
    private final IntBuffer viewport = BufferUtils.createIntBuffer(16);
    private final FloatBuffer matrix = BufferUtils.createFloatBuffer(16);
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f inverse = new Matrix4f();
    private final Matrix4f view = new Matrix4f();
    private final Vector4f position = new Vector4f();
    private EffectProgram program;
    private int depth, width, height;
    private boolean failed;

    void draw(Vec3 origin, AmbienceSettings.Shine settings) {
        int color = settings.color.getArgb();
        float power = settings.brightness.getFloat() * (color >>> 24) / 255F;
        if (failed || power <= 0 || !OpenGlHelper.shadersSupported || !OpenGlHelper.framebufferSupported) return;
        viewport.clear();
        GL11.glGetInteger(GL11.GL_VIEWPORT, viewport);
        int w = viewport.get(2), h = viewport.get(3);
        if (w <= 0 || h <= 0) return;

        matrix.clear();
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, matrix);
        projection.load(matrix);
        if (Matrix4f.invert(projection, inverse) == null) return;
        matrix.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, matrix);
        view.load(matrix);
        position.set((float) origin.xCoord, (float) origin.yCoord, (float) origin.zCoord, 1);
        Matrix4f.transform(view, position, position);

        try (EffectState state = new EffectState()) {
            if (program == null) program = new EffectProgram("fullscreen.vert", "ShineLight.frag");
            if (depth == 0 || w != width || h != height) {
                if (depth != 0) GL11.glDeleteTextures(depth);
                depth = SceneTexture.allocate(w, h, true);
                width = w;
                height = h;
            }
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, depth);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, viewport.get(0), viewport.get(1), w, h);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL14.glBlendEquation(GL14.GL_FUNC_ADD);
            GL14.glBlendFuncSeparate(GL11.GL_ONE_MINUS_DST_COLOR, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            program.bind();
            program.integer("Depth", 0);
            matrix.clear();
            inverse.store(matrix);
            matrix.flip();
            program.matrix4("InverseProjection", matrix);
            program.vec3("LightPosition", position.x, position.y, position.z);
            program.vec3("LightColor", (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F);
            program.scalar("Radius", settings.radius.getFloat());
            program.scalar("Power", power);
            FogRenderer.quad();
        } catch (IOException error) {
            failed = true;
            close();
            LogManager.getLogger("Vibe").warn("Ambience Shine lighting unavailable", error);
        }
    }

    @Override public void close() {
        if (depth != 0) GL11.glDeleteTextures(depth);
        if (program != null) program.close();
        depth = 0;
        program = null;
    }
}
