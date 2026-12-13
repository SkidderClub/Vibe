package dev.vibe.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Lets the JVM schedule collection normally during Minecraft's world switch. */
public final class WorldLoadGcTransformer implements IClassTransformer {
    private static final String MINECRAFT = "net.minecraft.client.Minecraft";
    private static final String WORLD_LOAD = "(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V";
    private static final String WORLD_LOAD_OBFUSCATED = "(Lbdb;Ljava/lang/String;)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null || !("ave".equals(name) || MINECRAFT.equals(name) || MINECRAFT.equals(transformedName))) {
            return bytes;
        }
        ClassReader reader = new ClassReader(bytes);
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        boolean changed = false;
        for (Object value : node.methods) {
            MethodNode method = (MethodNode) value;
            boolean loadWorld = WORLD_LOAD.equals(method.desc)
                    && ("loadWorld".equals(method.name) || "func_71353_a".equals(method.name) || "a".equals(method.name))
                    || WORLD_LOAD_OBFUSCATED.equals(method.desc) && "a".equals(method.name);
            if (!loadWorld) continue;
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (isExplicitCollection(instruction)) {
                    method.instructions.remove(instruction);
                    changed = true;
                }
            }
        }
        if (!changed) return bytes;
        ClassWriter writer = new ClassWriter(reader, 0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static boolean isExplicitCollection(AbstractInsnNode instruction) {
        if (!(instruction instanceof MethodInsnNode) || instruction.getOpcode() != Opcodes.INVOKESTATIC) return false;
        MethodInsnNode call = (MethodInsnNode) instruction;
        return "java/lang/System".equals(call.owner) && "gc".equals(call.name) && "()V".equals(call.desc);
    }
}
