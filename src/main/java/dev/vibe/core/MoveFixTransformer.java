package dev.vibe.core;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Ports the three injection points used by Tarasande to Forge 1.8.9:
 * velocity yaw, jump yaw, and the walking packet's fake-rotation scope.
 */
public final class MoveFixTransformer implements net.minecraft.launchwrapper.IClassTransformer {
    private static final String ENTITY = "net/minecraft/entity/Entity";
    private static final String LIVING = "net/minecraft/entity/EntityLivingBase";
    private static final String PLAYER = "net/minecraft/client/entity/EntityPlayerSP";
    private static final String ENTITY_RENDERER = "net/minecraft/client/renderer/EntityRenderer";
    private static final String MINECRAFT = "net/minecraft/client/Minecraft";
    private static final String PLAYER_RENDERER = "net/minecraft/client/renderer/entity/RenderPlayer";
    private static final String AURA_HOOK = "dev/vibe/module/impl/combat/KillAuraModule";
    private static final String BED_AURA_HOOK = "dev/vibe/module/impl/world/BedAuraModule";
    private static final String INPUT = "net/minecraft/util/MovementInput";
    private static final String HOOK = "dev/vibe/module/impl/movement/MoveFixModule";
    private static final String SCAFFOLD_HOOK = "dev/vibe/module/impl/world/ScaffoldModule";
    private static final String VELOCITY_HOOK = "dev/vibe/module/impl/combat/VelocityModule";

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        String raw = name == null ? "" : name.replace('.', '/');
        String mapped = transformedName == null ? "" : transformedName.replace('.', '/');
        int target = ENTITY.equals(raw) || ENTITY.equals(mapped) || "pk".equals(raw) ? 1
                : LIVING.equals(raw) || LIVING.equals(mapped) || "pr".equals(raw) ? 2
                : PLAYER.equals(raw) || PLAYER.equals(mapped) || "bew".equals(raw) ? 3
                : ENTITY_RENDERER.equals(raw) || ENTITY_RENDERER.equals(mapped) || "bfk".equals(raw) ? 4
                : MINECRAFT.equals(raw) || MINECRAFT.equals(mapped) || "ave".equals(raw) ? 5
                : PLAYER_RENDERER.equals(raw) || PLAYER_RENDERER.equals(mapped) || "bln".equals(raw) ? 6
                : "net/minecraft/client/renderer/entity/RendererLivingEntity".equals(mapped) || "bjl".equals(raw) ? 7
                : "net/minecraft/client/multiplayer/PlayerControllerMP".equals(mapped) || "bda".equals(raw) ? 8 : 0;
        if (target == 0) {
            return bytes;
        }
        try {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
                @Override
                public MethodVisitor visitMethod(int access, String method, String descriptor,
                        String signature, String[] exceptions) {
                    MethodVisitor delegate = super.visitMethod(access, method, descriptor, signature, exceptions);
                    if (target == 7 && ("renderModel".equals(method) || "func_77036_a".equals(method) || "a".equals(method))
                            && ("(Lnet/minecraft/entity/EntityLivingBase;FFFFFF)V".equals(descriptor) || "(Lpr;FFFFFF)V".equals(descriptor))) {
                        return new InvisibleModelVisitor(delegate);
                    }
                    if (target == 8 && "()V".equals(descriptor)
                            && ("syncCurrentPlayItem".equals(method) || "func_78750_j".equals(method) || "n".equals(method)))
                        return new ToolSyncVisitor(delegate);
                    if (target == 5 && "()V".equals(descriptor)
                            && ("clickMouse".equals(method) || "func_147116_af".equals(method) || "aw".equals(method))) {
                        return new ClickCooldownVisitor(delegate);
                    }
                    if (target == 6 && ("setModelVisibilities".equals(method) || "func_177137_d".equals(method) || "d".equals(method))
                            && ("(Lnet/minecraft/client/entity/AbstractClientPlayer;)V".equals(descriptor) || "(Lbet;)V".equals(descriptor))) {
                        return new BlockModelVisitor(delegate);
                    }
                    if (target == 5 && "()V".equals(descriptor)
                            && ("runTick".equals(method) || "func_71407_l".equals(method) || "s".equals(method))) {
                        return new InputVisitor(delegate);
                    }
                    if (target == 1 && isLook(method, descriptor)) {
                        return new LookVisitor(delegate);
                    }
                    if (target == 1 && isMoveFlying(method, descriptor)) {
                        return new YawVisitor(delegate);
                    }
                    if (target == 2 && isJump(method, descriptor)) {
                        return new JumpMotionVisitor(new YawVisitor(delegate));
                    }
                    if (target == 3 && isWalkingPacket(method, descriptor)) {
                        return new PacketVisitor(delegate);
                    }
                    if (target == 3 && isLivingUpdate(method, descriptor)) {
                        return new SprintVisitor(delegate,method);
                    }
                    if (target == 3 && isUpdate(method, descriptor)) {
                        return new UpdateVisitor(delegate, reader.getClassName());
                    }
                    if (target == 4 && isMouseOver(method, descriptor)) {
                        return new RaycastVisitor(delegate);
                    }
                    return delegate;
                }
            }, 0);
            byte[] result = writer.toByteArray();
            return target == 8 ? dev.vibe.core.ToolActionTransformer.transform(result)
                    : target == 5 ? HotbarLogicTransformer.transform(dev.vibe.core.SilentMurderClickTransformer.transform(result),false)
                    : target == 3 ? HotbarLogicTransformer.transform(result,true) : result;
        } catch (Throwable ignored) {
            // A failed optional hook must never stop Forge from loading Vibe.
            return bytes;
        }
    }

    private static boolean isMoveFlying(String method, String descriptor) {
        return "(FFF)V".equals(descriptor)
                && ("moveFlying".equals(method) || "func_70060_a".equals(method) || "a".equals(method));
    }

    private static boolean isLook(String method, String descriptor) {
        return ("(F)Lnet/minecraft/util/Vec3;".equals(descriptor) || "(F)Laui;".equals(descriptor))
                && ("getLook".equals(method) || "func_70676_i".equals(method) || "d".equals(method));
    }

    private static boolean isJump(String method, String descriptor) {
        return "()V".equals(descriptor)
                && ("jump".equals(method) || "func_70664_aZ".equals(method) || "bF".equals(method));
    }

    private static boolean isWalkingPacket(String method, String descriptor) {
        return "()V".equals(descriptor) && ("onUpdateWalkingPlayer".equals(method)
                || "func_175161_p".equals(method) || "p".equals(method));
    }

    private static boolean isLivingUpdate(String method, String descriptor) {
        return "()V".equals(descriptor) && ("onLivingUpdate".equals(method)
                || "func_70636_d".equals(method) || "m".equals(method));
    }

    private static boolean isUpdate(String method, String descriptor) {
        return "()V".equals(descriptor) && ("onUpdate".equals(method)
                || "func_70071_h_".equals(method) || "t_".equals(method));
    }

    private static boolean isMouseOver(String method, String descriptor) {
        return "(F)V".equals(descriptor) && ("getMouseOver".equals(method)
                || "func_78473_a".equals(method) || "a".equals(method));
    }

    private static boolean isYaw(String owner, String field, String descriptor) {
        return "F".equals(descriptor) && ("rotationYaw".equals(field) || "field_70177_z".equals(field)
                || ((ENTITY.equals(owner) || LIVING.equals(owner) || "pk".equals(owner) || "pr".equals(owner))
                && "y".equals(field)));
    }

    private static boolean isForward(String owner, String field, String descriptor) {
        return (INPUT.equals(owner) || "beu".equals(owner)) && "F".equals(descriptor)
                && ("moveForward".equals(field) || "field_78900_b".equals(field) || "b".equals(field));
    }

    private static boolean isLookYaw(String owner, String field, String descriptor) {
        return "F".equals(descriptor) && ("rotationYaw".equals(field) || "prevRotationYaw".equals(field)
                || "field_70177_z".equals(field) || "field_70126_B".equals(field)
                || ((ENTITY.equals(owner) || "pk".equals(owner)) && ("y".equals(field) || "B".equals(field))));
    }

    private static boolean isLookPitch(String owner, String field, String descriptor) {
        return "F".equals(descriptor) && ("rotationPitch".equals(field) || "prevRotationPitch".equals(field)
                || "field_70125_A".equals(field) || "field_70127_C".equals(field)
                || ((ENTITY.equals(owner) || "pk".equals(owner)) && ("z".equals(field) || "C".equals(field))));
    }

    /** Runs after getMouseOver and physical input, before attack/use dispatch. */
    private static final class InputVisitor extends MethodVisitor {
        private boolean prepared;
        private boolean finished;

        private InputVisitor(MethodVisitor delegate) { super(Opcodes.ASM5, delegate); }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean itf) {
            if (!prepared && opcode == Opcodes.INVOKEVIRTUAL && "()Z".equals(descriptor)
                    && (PLAYER.equals(owner) || "bew".equals(owner))
                    && ("isUsingItem".equals(name) || "func_71039_bw".equals(name) || "bS".equals(name))) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/vibe/inventory/HotbarSwitches", "beginInputHook", "()V", false);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, AURA_HOOK, "prepareInputHook", "()V", false);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, BED_AURA_HOOK, "prepareInputHook", "()V", false);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/vibe/module/impl/world/BedDefenderModule", "prepareInputHook", "()V", false);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/vibe/module/impl/movement/AntiAFKModule", "prepareClickHook", "()V", false);
                prepared = true;
            }
            // The click/use section is over before the renderer samples the
            // held item for this tick's first-person equip animation.
            if (prepared && !finished && opcode == Opcodes.INVOKEVIRTUAL && "()V".equals(descriptor)
                    && (ENTITY_RENDERER.equals(owner) || "bfk".equals(owner))
                    && ("updateRenderer".equals(name) || "func_78464_a".equals(name) || "e".equals(name))) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, SCAFFOLD_HOOK, "finishInputHook", "()V", false);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, BED_AURA_HOOK, "finishInputHook", "()V", false);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/vibe/module/impl/combat/AutoBuffModule", "finishInputHook", "()V", false);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/vibe/inventory/HotbarSwitches", "finishInputHook", "()V", false);
                finished = true;
            }
            super.visitMethodInsn(opcode, owner, name, descriptor, itf);
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
            if (opcode == Opcodes.PUTFIELD && "I".equals(descriptor) && (MINECRAFT.equals(owner) || "ave".equals(owner))
                    && ("leftClickCounter".equals(name) || "field_71429_W".equals(name) || "ag".equals(name))) {
                super.visitInsn(Opcodes.DUP2);
                super.visitInsn(Opcodes.POP);
                super.visitFieldInsn(Opcodes.GETFIELD, owner, name, descriptor);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, AURA_HOOK, "guiClickCounterHook", "(II)I", false);
            }
            super.visitFieldInsn(opcode, owner, name, descriptor);
            if (opcode == Opcodes.GETFIELD && "Z".equals(descriptor)
                    && ("net/minecraft/client/gui/GuiScreen".equals(owner) || "axu".equals(owner))
                    && ("allowUserInput".equals(name) || "field_146291_p".equals(name) || "p".equals(name))) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, AURA_HOOK, "allowInputHook", "(Z)Z", false);
            }
        }
    }

    private static final class InvisibleModelVisitor extends MethodVisitor {
        InvisibleModelVisitor(MethodVisitor delegate) { super(Opcodes.ASM5, delegate); }
        @Override public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
            if (("isInvisibleToPlayer".equals(name) || "func_98034_c".equals(name) || "f".equals(name))
                    && ("(Lnet/minecraft/entity/player/EntityPlayer;)Z".equals(desc) || "(Lwn;)Z".equals(desc))) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/vibe/ui/render/esp/InvisibleModelHooks", "isInvisibleToPlayer",
                        "(Ljava/lang/Object;Ljava/lang/Object;)Z", false);
            } else super.visitMethodInsn(opcode, owner, name, desc, itf);
        }
        @Override public void visitLdcInsn(Object value) {
            super.visitLdcInsn(value);
            if (Float.valueOf(.15F).equals(value)) {
                super.visitVarInsn(Opcodes.ALOAD, 1);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/vibe/ui/render/esp/InvisibleModelHooks", "alpha", "(FLjava/lang/Object;)F", false);
            }
        }
    }

    private static final class ToolSyncVisitor extends MethodVisitor {
        ToolSyncVisitor(MethodVisitor delegate) { super(Opcodes.ASM5, delegate); }
        @Override public void visitFieldInsn(int opcode, String owner, String name, String desc) {
            super.visitFieldInsn(opcode, owner, name, desc);
            if (opcode == Opcodes.GETFIELD && "I".equals(desc)
                    && ("currentItem".equals(name) || "field_70461_c".equals(name) || ("wm".equals(owner) && "c".equals(name)))) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/vibe/inventory/HotbarSwitches", "serverSlotHook", "(I)I", false);
            }
        }
    }

    private static final class ClickCooldownVisitor extends MethodVisitor {
        ClickCooldownVisitor(MethodVisitor delegate) { super(Opcodes.ASM5, delegate); }
        @Override public void visitFieldInsn(int opcode, String owner, String name, String desc) {
            if (opcode == Opcodes.PUTFIELD && "I".equals(desc)
                    && ("leftClickCounter".equals(name) || "field_71429_W".equals(name) || "ag".equals(name))) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/vibe/module/impl/combat/AutoClickerModule", "missCooldownHook", "(I)I", false);
            }
            super.visitFieldInsn(opcode, owner, name, desc);
            if (opcode == Opcodes.GETFIELD && "I".equals(desc)
                    && ("leftClickCounter".equals(name) || "field_71429_W".equals(name) || "ag".equals(name))) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/vibe/module/impl/combat/AutoClickerModule", "missCooldownHook", "(I)I", false);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, AURA_HOOK, "guiAttackCooldownHook", "(I)I", false);
            }
        }
    }

    private static final class BlockModelVisitor extends MethodVisitor {
        private BlockModelVisitor(MethodVisitor delegate) { super(Opcodes.ASM5, delegate); }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.RETURN) {
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitVarInsn(Opcodes.ALOAD, 1);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/vibe/ui/render/AuraBlockVisual", "applyThirdPerson",
                        "(Ljava/lang/Object;Ljava/lang/Object;)V", false);
            }
            super.visitInsn(opcode);
        }
    }

    private static final class YawVisitor extends MethodVisitor {
        private YawVisitor(MethodVisitor delegate) {
            super(Opcodes.ASM5, delegate);
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String field, String descriptor) {
            if (opcode == Opcodes.GETFIELD && isYaw(owner, field, descriptor)) {
                // Preserve one receiver for the hook: [Entity] becomes
                // [Entity, float] after GETFIELD, matching (Object, float).
                visitInsn(Opcodes.DUP);
                super.visitFieldInsn(opcode, owner, field, descriptor);
                visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "movementYawHook", "(Ljava/lang/Object;F)F", false);
                return;
            }
            super.visitFieldInsn(opcode, owner, field, descriptor);
        }
    }

    /** Lets a tower mode replace the jump's upward motion before it is applied. */
    private static final class JumpMotionVisitor extends MethodVisitor {
        private JumpMotionVisitor(MethodVisitor delegate) {
            super(Opcodes.ASM5, delegate);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean itf) {
            super.visitMethodInsn(opcode, owner, name, descriptor, itf);
            if ("()F".equals(descriptor) && (LIVING.equals(owner) || "pr".equals(owner))
                    && ("getJumpUpwardsMotion".equals(name) || "func_175134_bD".equals(name) || "bE".equals(name))) {
                // [float] -> [float, entity] -> [float]
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, SCAFFOLD_HOOK, "jumpMotionHook", "(FLjava/lang/Object;)F", false);
            }
        }
    }

    private static final class PacketVisitor extends MethodVisitor {
        private PacketVisitor(MethodVisitor delegate) {
            super(Opcodes.ASM5, delegate);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            visitVarInsn(Opcodes.ALOAD, 0);
            visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "beginPacketRotationHook", "(Ljava/lang/Object;)V", false);
            visitVarInsn(Opcodes.ALOAD, 0);
            visitMethodInsn(Opcodes.INVOKESTATIC, "dev/vibe/miniblox/MinibloxProtocol", "captureHook", "(Ljava/lang/Object;)V", false);
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.RETURN) {
                visitVarInsn(Opcodes.ALOAD, 0);
                visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "endPacketRotationHook", "(Ljava/lang/Object;)V", false);
            }
            super.visitInsn(opcode);
        }
    }

    private static final class UpdateVisitor extends MethodVisitor {
        private final String player;
        private boolean hooked;

        private UpdateVisitor(MethodVisitor delegate, String player) {
            super(Opcodes.ASM5, delegate);
            this.player = player;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            super.visitMethodInsn(Opcodes.INVOKESTATIC, SCAFFOLD_HOOK, "hypixelUpdateHook", "()V", false);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean itf) {
            if (hooked || opcode != Opcodes.INVOKESPECIAL || !isUpdate(name, descriptor)) {
                super.visitMethodInsn(opcode, owner, name, descriptor, itf);
                return;
            }
            hooked = true;
            Label skip = new Label();
            Label resume = new Label();
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, VELOCITY_HOOK, "freezeUpdateHook", "(Ljava/lang/Object;)Z", false);
            super.visitJumpInsn(Opcodes.IFNE, skip);
            super.visitMethodInsn(opcode, owner, name, descriptor, itf);
            super.visitJumpInsn(Opcodes.GOTO, resume);
            super.visitLabel(skip);
            super.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[] {player});
            super.visitInsn(Opcodes.POP);
            super.visitLabel(resume);
            super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        }
    }

    private static final class LookVisitor extends MethodVisitor {
        private LookVisitor(MethodVisitor delegate) {
            super(Opcodes.ASM5, delegate);
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String field, String descriptor) {
            if (opcode == Opcodes.GETFIELD && isLookYaw(owner, field, descriptor)) {
                visitInsn(Opcodes.DUP);
                super.visitFieldInsn(opcode, owner, field, descriptor);
                visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "lookYawHook", "(Ljava/lang/Object;F)F", false);
                return;
            }
            if (opcode == Opcodes.GETFIELD && isLookPitch(owner, field, descriptor)) {
                visitInsn(Opcodes.DUP);
                super.visitFieldInsn(opcode, owner, field, descriptor);
                visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "lookPitchHook", "(Ljava/lang/Object;F)F", false);
                return;
            }
            super.visitFieldInsn(opcode, owner, field, descriptor);
        }
    }

    private static final class SprintVisitor extends MethodVisitor {
        private boolean firstForward = true;
        private final String method;

        private SprintVisitor(MethodVisitor delegate,String method) {
            super(Opcodes.ASM5, delegate);
            this.method=method;
        }

        @Override public void visitMethodInsn(int opcode,String owner,String name,String descriptor,boolean itf){
            if(opcode==Opcodes.INVOKESPECIAL&&name.equals(method)&&descriptor.equals("()V")){
                super.visitVarInsn(Opcodes.ALOAD,0);
                super.visitMethodInsn(Opcodes.INVOKESTATIC,SCAFFOLD_HOOK,"nativeSprintHook","(Ljava/lang/Object;)V",false);
            }
            super.visitMethodInsn(opcode,owner,name,descriptor,itf);
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String field, String descriptor) {
            super.visitFieldInsn(opcode, owner, field, descriptor);
            if (firstForward && opcode == Opcodes.GETFIELD && isForward(owner, field, descriptor)) {
                firstForward = false;
                visitVarInsn(Opcodes.ALOAD, 0);
                visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "sprintForwardHook", "(FLjava/lang/Object;)F", false);
            }
        }
    }

    private static final class RaycastVisitor extends MethodVisitor {
        private RaycastVisitor(MethodVisitor delegate) {
            super(Opcodes.ASM5, delegate);
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.RETURN) {
                visitVarInsn(Opcodes.FLOAD, 1);
                visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "raycastHook", "(F)V", false);
            }
            super.visitInsn(opcode);
        }
    }
}
