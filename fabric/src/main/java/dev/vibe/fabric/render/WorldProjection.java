package dev.vibe.fabric.render;

import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** The scene projection, including the camera effects that are applied after camera extraction. */
public final class WorldProjection {
    private static final Matrix4f projection = new Matrix4f();
    private static CameraRenderState frame;

    private WorldProjection() { }

    public static void capture(CameraRenderState camera, Matrix4fc matrix) {
        projection.set(matrix);
        frame = camera;
    }

    public static Matrix4fc projection(CameraRenderState camera) {
        return frame == camera ? projection : camera.projectionMatrix;
    }

    public static Matrix4f view(CameraRenderState camera) {
        return new Matrix4f(projection(camera)).mul(camera.viewRotationMatrix);
    }
}
