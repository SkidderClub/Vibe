package dev.vibe.core;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import org.junit.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import static org.junit.Assert.*;

/** The ladder patch must widen the vanilla climb condition once, never twice. */
public class LadderClimbTransformerTest {
    @Test
    public void injectsOnceIntoTheVanillaLadderBranchAndIsIdempotent() throws Exception {
        byte[] original = bytes("/net/minecraft/entity/EntityLivingBase.class");
        LadderClimbTransformer transformer = new LadderClimbTransformer();
        byte[] patched = transformer.transform("pr", "net.minecraft.entity.EntityLivingBase", original);
        assertEquals(1, hooks(patched));
        byte[] twice = transformer.transform("pr", "net.minecraft.entity.EntityLivingBase", patched);
        assertEquals(1, hooks(twice));
    }

    @Test
    public void ignoresUnrelatedClasses() throws Exception {
        byte[] original = bytes("/net/minecraft/entity/EntityLivingBase.class");
        byte[] untouched = new LadderClimbTransformer().transform("abc", "com.example.Other", original);
        assertSame(original, untouched);
    }

    private static int hooks(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int hooks = 0;
        for (Object value : node.methods) {
            MethodNode method = (MethodNode) value;
            if (!method.desc.equals("(FF)V")) continue;
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (instruction instanceof MethodInsnNode
                        && ((MethodInsnNode) instruction).owner.equals("dev/vibe/movement/LadderClimb")
                        && ((MethodInsnNode) instruction).name.equals("climbing")) hooks++;
            }
        }
        assertTrue("the hook must stay inside a movement method", hooks <= 1);
        return hooks;
    }

    private static byte[] bytes(String resource) throws Exception {
        try (InputStream stream = LadderClimbTransformerTest.class.getResourceAsStream(resource)) {
            assertNotNull("missing " + resource, stream);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int read; (read = stream.read(buffer)) > 0; ) out.write(buffer, 0, read);
            return out.toByteArray();
        }
    }
}
