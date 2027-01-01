package dev.vibe.fabric.companion;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;

public class RiggedModelTest {
    @Test public void textureBytesKeepColorAlphaAndRowOrder() {
        var image = new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0x80112233);
        image.setRGB(1, 1, 0xffabcdef);
        var texture = RiggedModel.Texture.from(image);
        assertArrayEquals(new byte[]{17, 34, 51, -128, 0, 0, 0, 0, 0, 0, 0, 0,
                (byte)0xab, (byte)0xcd, (byte)0xef, -1}, texture.rgba());
    }

    @Test public void shirtTexturesIncludeOnlyTheRequestedSideAndSizes() {
        var merch = new Merch(-1, "Hello", " | ", 0xff123456, 1, "Bold");
        assertEquals(0, merch.textures(true, 4).length);
        var front = merch.textures(false, 4);
        assertEquals(4, front.length);
        for (int i = 0; i < front.length; i++) {
            int size = Merch.PIXELS >> i;
            assertEquals(size, front[i].width());
            assertEquals(size, front[i].height());
            assertEquals(size * size * 4, front[i].rgba().length);
        }
    }

    /** A triangle from the hips to the head, two joints, and a clip that turns the head joint by 90 degrees in a second. */
    private static byte[] file(String skins) { return file(skins, ""); }
    private static byte[] file(String skins, String material) {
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
                "meshes":[{"primitives":[{"attributes":{"POSITION":0,"JOINTS_0":1,"WEIGHTS_0":2}%s}]}],%s
                "animations":[{"name":"Hero_Walk","samplers":[{"input":4,"output":5}],"channels":[{"sampler":0,"target":{"node":1,"path":"rotation"}}]}],
                "accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},{"bufferView":1,"componentType":5121,"count":3,"type":"VEC4"},
                {"bufferView":2,"componentType":5126,"count":3,"type":"VEC4"},{"bufferView":3,"componentType":5126,"count":2,"type":"MAT4"},
                {"bufferView":4,"componentType":5126,"count":2,"type":"SCALAR"},{"bufferView":5,"componentType":5126,"count":2,"type":"VEC4"}],
                "bufferViews":[{"byteLength":36},{"byteOffset":36,"byteLength":12},{"byteOffset":48,"byteLength":48},{"byteOffset":96,"byteLength":128},
                {"byteOffset":224,"byteLength":8},{"byteOffset":232,"byteLength":32}]}""".formatted(material, skins);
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

    @Test public void onlyAMaterialNamedShirtTakesAPrint() throws IOException {
        var plain = RiggedModel.read(file(SKIN));
        assertFalse(plain.hasShirt());
        assertNull(plain.print(false));
        String text = SKIN + "\"materials\":[{\"name\":\"T-Shirt\"}],";
        // Normals point up without any in the file, so nothing faces the front either.
        var shirt = RiggedModel.read(file(text, ",\"material\":0"));
        assertTrue(shirt.hasShirt());
        assertNull(shirt.print(false));
    }

    @Test public void textIsWrappedFitsAndKeepsItsColor() {
        assertNull(Merch.NONE.picture(false));
        assertNull(new Merch(-1, " | ", "", 0, 1, "Bold").picture(false));
        for (String font : Merch.FONTS) for (String text : new String[]{"Hi", "VIBE|CLIENT", "A long text that needs quite a few lines on a shirt", "Donaudampfschifffahrtsgesellschaft"}) {
            var image = new Merch(-1, "", text, 0xffcc3311, 3, font).picture(true);
            int solid = 0;
            for (int y = 0; y < Merch.PIXELS; y++) for (int x = 0; x < Merch.PIXELS; x++) {
                int pixel = image.getRGB(x, y);
                if (pixel >>> 24 > 200) solid++;
                if (pixel >>> 24 > 0) assertEquals(0xcc3311, pixel & 0xffffff);
                if (x < 4 || x >= Merch.PIXELS - 4) assertEquals(text + " is cut off in " + font, 0, pixel >>> 24);
            }
            assertTrue(text, solid > 500);
        }
    }

    @Test public void theBundledModelIsComplete() throws IOException {
        var model = RiggedModel.bundled("cedric");
        for (String clip : new String[]{"idle", "walk", "run", "air", "hurt", "talk", "wave"}) assertNotNull(clip, model.clip(clip));
        assertTrue(model.hasShirt());
        assertNotNull(model.print(false));
        assertNotNull(model.print(true));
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
