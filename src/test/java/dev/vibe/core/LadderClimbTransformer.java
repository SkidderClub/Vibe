package dev.vibe.core;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Lets the jump key climb ladders by widening vanilla's existing
 * {@code isCollidedHorizontally && isOnLadder} check in
 * EntityLivingBase.moveEntityWithHeading. Vanilla still sets motionY to 0.2
 * after the move, after the isOnLadder check, and W-climbing is untouched.
 */
public final class LadderClimbTransformer implements net.minecraft.launchwrapper.IClassTransformer, Opcodes {
    private static final String HOOK = "dev/vibe/movement/LadderClimb";

    @Override
    public byte[] transform(String name, String mapped, byte[] bytes) {
        if (bytes == null || !named(name, mapped, "net.minecraft.entity.EntityLivingBase", "pr")) return bytes;
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        if (hooked(node)) return bytes;
        boolean changed = false;
        for (Object value : node.methods) {
            MethodNode method = (MethodNode) value;
            if (!method.desc.equals("(FF)V")) continue;
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (!(instruction instanceof LdcInsnNode)) continue;
                Object constant = ((LdcInsnNode) instruction).cst;
                if (!(constant instanceof Double) || ((Double) constant).doubleValue() != 0.2D) continue;
                FieldInsnNode put = nextField(instruction);
                if (put == null || put.getOpcode() != PUTFIELD) continue;
                FieldInsnNode collided = previousField(instruction);
                if (collided == null || collided.getOpcode() != GETFIELD) continue;
                InsnList hook = new InsnList();
                hook.add(new VarInsnNode(ALOAD, 0));
                hook.add(new MethodInsnNode(INVOKESTATIC, HOOK, "climbing", "(ZLjava/lang/Object;)Z", false));
                method.instructions.insert(collided, hook);
                changed = true;
                break;
            }
            if (changed) break;
        }
        if (!changed) return bytes;
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** The 0.2 constant in the ladder branch is immediately stored into motionY. */
    private static FieldInsnNode nextField(AbstractInsnNode instruction) {
        AbstractInsnNode next = instruction.getNext();
        while (next != null && next.getOpcode() < 0) next = next.getNext();
        return next instanceof FieldInsnNode ? (FieldInsnNode) next : null;
    }

    /** The boolean load just above the branch is vanilla's isCollidedHorizontally. */
    private static FieldInsnNode previousField(AbstractInsnNode instruction) {
        AbstractInsnNode previous = instruction.getPrevious();
        for (int steps = 0; previous != null && steps < 12; steps++, previous = previous.getPrevious()) {
            if (previous instanceof FieldInsnNode && previous.getOpcode() == GETFIELD
                    && nextOpcode(previous) == IFEQ) return (FieldInsnNode) previous;
        }
        return null;
    }

    private static int nextOpcode(AbstractInsnNode instruction) {
        AbstractInsnNode next = instruction.getNext();
        while (next != null && next.getOpcode() < 0) next = next.getNext();
        return next == null ? -1 : next.getOpcode();
    }

    private static boolean hooked(ClassNode node) {
        for (Object value : node.methods) {
            for (AbstractInsnNode instruction : ((MethodNode) value).instructions.toArray()) {
                if (instruction instanceof MethodInsnNode && ((MethodInsnNode) instruction).owner.equals(HOOK)) return true;
            }
        }
        return false;
    }

    private static boolean named(String name, String mapped, String expected, String raw) {
        return expected.equals(name) || expected.equals(mapped) || raw.equals(name);
    }
}
