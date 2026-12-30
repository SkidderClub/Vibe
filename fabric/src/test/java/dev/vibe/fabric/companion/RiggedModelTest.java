package dev.vibe.fabric.companion;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;

public class RiggedModelTest {
    /** A triangle from the hips to the head, two joints, and a clip that turns the head joint by 90 degrees in a second. */
    private static byte[] file(String skins) {
        var data = ByteBuffer.allocate(400).order(ByteOrder.LITTLE_ENDIAN);
        for (float v : new float[]{0, 0, 0, 1, 1, 0, 0, 2, 0}) data.putFloat(v);
        for (int v : new int[]{0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0}) data.put((byte)v);
        for (int i = 0; i < 3; i++) for (float v : new float[]{1, 0, 0, 0}) data.putFloat(v);
        for (float joint : new float[]{0, -1}) for (float v : new float[]{1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, joint, 0, 1}) data.putFloat(v);
        for (float v : new float[]{0, 1}) data.putFloat(v);
        float half = (float)Math.sqrt(.5);
        for (float v : new float[]{0, 0, 0, 1, 0, 0, half, half}) data.putFloat(v);
        String json = """
                {"asset":{"version":"2.0"},"nodes":[{"name":"Hips","children":[1]},{"name":"Head","translation":[0,1,0]},{"mesh":0,"skin":0}],
                "meshes":[{"primitives":[{"attributes":{"POSITION":0,"JOINTS_0":1,"WEIGHTS_0":2}}]}],%s
                "animations":[{"name":"Hero_Walk","samplers":[{"input":4,"output":5}],"channels":[{"sampler":0,"target":{"node":1,"path":"rotation"}}]}],
                "accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},{"bufferView":1,"componentType":5121,"count":3,"type":"VEC4"},
                {"bufferView":2,"componentType":5126,"count":3,"type":"VEC4"},{"bufferView":3,"componentType":5126,"count":2,"type":"MAT4"},
                {"bufferView":4,"componentType":5126,"count":2,"type":"SCALAR"},{"bufferView":5,"componentType":5126,"count":2,"type":"VEC4"}],
                "bufferViews":[{"byteLength":36},{"byteOffset":36,"byteLength":12},{"byteOffset":48,"byteLength":48},{"byteOffset":96,"byteLength":128},
                {"byteOffset":224,"byteLength":8},{"byteOffset":232,"byteLength":32}]}""".formatted(skins);
        byte[] text = json.getBytes(StandardCharsets.UTF_8);
        var out = ByteBuffer.allocate(28 + text.length + 400).order(ByteOrder.LITTLE_ENDIAN);
        out.putInt(0x46546C67).putInt(2).putInt(out.capacity()).putInt(text.length).putInt(0x4E4F534A).put(text).putInt(400).putInt(0x004E4942).put(data.array());
        return out.array();
    }
    private static final String SKIN = "\"skins\":[{\"joints\":[0,1],\"inverseBindMatrices\":3}],";

    @Test public void clipsMoveOnlyTheCornersOfTheirJoint() throws IOException {
        var model = RiggedModel.read(file(SKIN));
        assertEquals(2, model.height, 1e-5);
        assertEquals(2, model.skinned[13], 1e-5);
        var clip = model.clip("run", "walk");
        assertEquals("Hero_Walk", clip.name());
        assertNull(model.clip("wave"));
        model.apply(model.sample(clip, 1, false), 0, 0);
        // The tip lies one above the joint and falls to the side with it.
        assertArrayEquals(new float[]{-1, 1, 0}, new float[]{model.skinned[12], model.skinned[13], model.skinned[14]}, 1e-4f);
        assertArrayEquals(new float[]{1, 1, 0}, new float[]{model.skinned[6], model.skinned[7], model.skinned[8]}, 1e-4f);
        model.apply(model.sample(clip, 1.5f, true), 0, 0);
        assertEquals(1 + Math.cos(Math.PI / 4), model.skinned[13], 1e-3);
        var mixed = model.rest();
        model.blend(mixed, model.sample(clip, 1, false), .5f, false);
        model.apply(mixed, 0, 0);
        assertEquals(1 + Math.cos(Math.PI / 4), model.skinned[13], 1e-3);
        model.apply(model.rest(), 0, 90);
        assertEquals("Looking down leans the head forward", 1, model.skinned[14], 1e-4);
    }

    @Test public void proportionsLeaveTheRestAlone() throws IOException {
        var model = RiggedModel.read(file(SKIN));
        model.apply(model.rest(), 0, 0, new Proportions(1, 1.5f, 1, 1, 1, 1, 1));
        assertEquals("The head grows from its joint", 2.5f, model.skinned[13], 1e-4);
        assertEquals("The hips stay", 1, model.skinned[7], 1e-4);
        model.apply(model.rest(), 0, 0, new Proportions(1, 1, 2, 1, 1, 1, 1));
        assertEquals("Weight widens the hips", 1.7f, model.skinned[6], 1e-4);
        assertEquals(2, model.skinned[13], 1e-4);
        model.apply(model.rest(), 0, 0);
        assertEquals(1, model.skinned[6], 1e-5);
    }

    @Test public void commonBoneNamesAreKnown() {
        assertEquals(Proportions.Part.LEG, Proportions.Part.of("mixamorig:leftupleg"));
        assertEquals(Proportions.Part.FOREARM, Proportions.Part.of("mixamorig:leftforearm"));
        assertEquals(Proportions.Part.SHIN, Proportions.Part.of("shin.l"));
        assertEquals(Proportions.Part.HAND, Proportions.Part.of("lefthandindex1"));
        assertEquals(Proportions.Part.ARM, Proportions.Part.of("upper_arm.r"));
        assertEquals(Proportions.Part.OTHER, Proportions.Part.of("armature_root".replace("armature", "")));
    }

    @Test public void unusableFilesSayWhy() {
        assertTrue(assertThrows(IOException.class, () -> RiggedModel.read(file(""))).getMessage().contains("no skeleton"));
        assertTrue(assertThrows(IOException.class, () -> RiggedModel.read(new byte[64])).getMessage().contains("not a GLB"));
        byte[] whole = file(SKIN);
        for (int length = 0; length < whole.length - 200; length += 7) {
            byte[] cut = java.util.Arrays.copyOf(whole, length);
            assertThrows(IOException.class, () -> RiggedModel.read(cut));
        }
    }
}
