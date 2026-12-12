package dev.vibe.phone;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Projects the Legacy 64x64 skin cuboids into the same GUI plane as the phone. */
final class PhoneHand {
    private static final float UNIT = 1f / 16f;

    private PhoneHand() {}

    static void arm(GuiGraphicsExtractor graphics, Identifier skin, boolean slim, float x, float y) {
        int width = slim ? 3 : 4;
        var transform = new Matrix4f().translation(x + 47, y + 161, 35)
                .rotateZ(radians(-19)).rotateY(radians(-12)).scale(235 * UNIT, -235 * UNIT, 235 * UNIT);
        List<Face> faces = new ArrayList<>(12);
        cuboid(faces, transform, -width / 2f, 0, -2, width, 12, 4, 0, 32, 48);
        cuboid(faces, transform, -width / 2f, 0, -2, width, 12, 4, .25f, 48, 48);
        draw(graphics, skin, faces);
    }

    static void thumb(GuiGraphicsExtractor graphics, Identifier skin, float x, float y, float angle, float curl) {
        var transform = new Matrix4f().translation(x, y, 75)
                .rotateZ(radians(angle)).rotateY(radians(24)).scale(175 * UNIT);
        List<Face> faces = new ArrayList<>(12);
        cuboid(faces, transform, -1, -2, -1, 2, 2, 2, 0, 34, 56);
        transform.translate(0, -2, 0).rotateX(curl);
        cuboid(faces, transform, -1, -2, -1, 2, 2, 2, 0, 34, 58);
        draw(graphics, skin, faces);
    }

    private static void cuboid(List<Face> faces, Matrix4f matrix, float x, float y, float z,
                               int w, int h, int d, float grow, int u, int v) {
        float left = x - grow, top = y - grow, front = z - grow;
        float right = x + w + grow, bottom = y + h + grow, back = z + d + grow;
        var ltf = matrix.transformPosition(new Vector3f(left, top, front));
        var rtf = matrix.transformPosition(new Vector3f(right, top, front));
        var lbf = matrix.transformPosition(new Vector3f(left, bottom, front));
        var rbf = matrix.transformPosition(new Vector3f(right, bottom, front));
        var ltb = matrix.transformPosition(new Vector3f(left, top, back));
        var rtb = matrix.transformPosition(new Vector3f(right, top, back));
        var lbb = matrix.transformPosition(new Vector3f(left, bottom, back));
        var rbb = matrix.transformPosition(new Vector3f(right, bottom, back));

        faces.add(new Face(ltb, ltf, lbb, u, v + d, d, h, 0xffc7c7c7));
        faces.add(new Face(ltf, rtf, lbf, u + d, v + d, w, h, 0xffeeeeee));
        faces.add(new Face(rtf, rtb, rbf, u + d + w, v + d, d, h, 0xffbbbbbb));
        faces.add(new Face(rtb, ltb, rbb, u + 2 * d + w, v + d, w, h, 0xffeeeeee));
        faces.add(new Face(ltb, rtb, ltf, u + d, v, w, d, 0xffffffff));
        faces.add(new Face(lbf, rbf, lbb, u + d + w, v, w, d, 0xffaaaaaa));
    }

    private static void draw(GuiGraphicsExtractor graphics, Identifier skin, List<Face> faces) {
        faces.sort(Comparator.comparingDouble(Face::depth));
        Matrix3x2f affine = new Matrix3x2f();
        for (Face face : faces) {
            var origin = face.origin;
            var right = face.right;
            var bottom = face.bottom;
            affine.set((right.x - origin.x) / face.width, (right.y - origin.y) / face.width,
                    (bottom.x - origin.x) / face.height, (bottom.y - origin.y) / face.height,
                    origin.x, origin.y);
            if (Math.abs(affine.determinant()) < .0001f) continue;
            graphics.pose().pushMatrix().mul(affine);
            graphics.blit(GuiPipeline.TEXTURED, skin, 0, 0, face.u, face.v, face.width, face.height,
                    face.width, face.height, 64, 64, face.tint);
            graphics.pose().popMatrix();
        }
    }

    private static float radians(float value) { return (float)Math.toRadians(value); }

    private record Face(Vector3f origin, Vector3f right, Vector3f bottom, int u, int v, int width, int height, int tint) {
        double depth() { return (right.z + bottom.z) * .5; }
    }
}
