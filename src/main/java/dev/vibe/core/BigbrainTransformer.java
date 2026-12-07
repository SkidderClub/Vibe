package dev.vibe.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Scale native models after pose calculation, retaining armour and attachments. */
public final class BigbrainTransformer implements IClassTransformer,Opcodes {
    private static final String HOOK="dev/vibe/module/impl/meme/BigbrainModule";
    @Override public byte[] transform(String name,String transformedName,byte[] bytes){
        if(bytes==null)return null;
        String mapped=(transformedName==null?name:transformedName).replace('.','/');
        boolean model = mapped.startsWith("net/minecraft/client/model/Model");
        boolean player = mapped.equals("net/minecraft/client/model/ModelPlayer");
        boolean biped = mapped.equals("net/minecraft/client/model/ModelBiped");
        boolean livingRenderer = mapped.equals("net/minecraft/client/renderer/entity/RendererLivingEntity");
        boolean held = mapped.equals("net/minecraft/client/renderer/entity/layers/LayerHeldItem");
        boolean head = mapped.equals("net/minecraft/client/renderer/entity/layers/LayerCustomHead")
                || mapped.equals("net/minecraft/client/renderer/entity/layers/LayerSnowmanHead")
                || mapped.equals("net/minecraft/client/renderer/entity/layers/LayerMooshroomMushroom");
        boolean capeLayer = mapped.equals("net/minecraft/client/renderer/entity/layers/LayerCape");
        if (!model && !livingRenderer && !held && !head && !capeLayer) return bytes;
        ClassNode node=new ClassNode();new ClassReader(bytes).accept(node,0);boolean changed=false;
        for(Object entry:node.methods){MethodNode method=(MethodNode)entry;
            boolean render=model&&named(method.name,"render","func_78088_a","a")&&(method.desc.equals("(Lnet/minecraft/entity/Entity;FFFFFF)V")||method.desc.equals("(Lpk;FFFFFF)V"));
            boolean ears=player&&named(method.name,"renderDeadmau5Head","func_178727_b","b")&&method.desc.equals("(F)V"),capeInstalled=false;
            boolean renderMob = livingRenderer && named(method.name, "doRender", "func_76986_a", "a")
                    && livingArguments(method.desc, "DDDFF");
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (!(instruction instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode) instruction;
                if (call.owner.equals(HOOK) && call.name.equals("beginCape")) capeInstalled = true;
                if (call.owner.equals(HOOK) && call.name.equals("scaleMobBody")) renderMob = false;
            }
            for(AbstractInsnNode instruction:method.instructions.toArray()){
                if(!(instruction instanceof MethodInsnNode))continue;MethodInsnNode call=(MethodInsnNode)instruction;
                if (renderMob && named(call.name, "preRenderCallback", "func_77041_b", "a") && livingArguments(call.desc, "F")) {
                    InsnList body = new InsnList();
                    body.add(new VarInsnNode(ALOAD, 0));
                    body.add(new VarInsnNode(ALOAD, 1));
                    body.add(new MethodInsnNode(INVOKESTATIC, HOOK, "scaleMobBody", "(Ljava/lang/Object;Ljava/lang/Object;)V", false));
                    method.instructions.insert(call, body);
                    renderMob = false;
                    changed = true;
                }
                if(capeLayer&&!capeInstalled&&call.getOpcode()==INVOKESTATIC&&call.desc.equals("()V")&&named(call.name,"pushMatrix","func_179094_E","E")){
                    InsnList begin=new InsnList();begin.add(new VarInsnNode(ALOAD,1));begin.add(new MethodInsnNode(INVOKESTATIC,HOOK,"beginCape","(Ljava/lang/Object;)V",false));method.instructions.insert(call,begin);capeInstalled=true;changed=true;
                }
                if(call.getOpcode()!=INVOKEVIRTUAL||!call.desc.equals("(F)V"))continue;
                boolean part = call.owner.equals("net/minecraft/client/model/ModelRenderer") || call.owner.equals("bct");
                boolean rotated = named(call.name, "renderWithRotation", "func_78791_b", "b");
                if (part && render && !player && !biped && (rotated || named(call.name,"render","func_78785_a","a"))) {
                    InsnList args = new InsnList();
                    args.add(new VarInsnNode(ALOAD, 0));
                    args.add(new VarInsnNode(ALOAD, 1));
                    args.add(new InsnNode(rotated ? ICONST_1 : ICONST_0));
                    method.instructions.insertBefore(call, args);
                    method.instructions.set(call, new MethodInsnNode(INVOKESTATIC, HOOK, "renderMobPart",
                            "(Ljava/lang/Object;FLjava/lang/Object;Ljava/lang/Object;Z)V", false));
                    changed = true;
                } else if(part&&(render||ears)&&named(call.name,"render","func_78785_a","a")){
                    InsnList args=new InsnList();String hook,descriptor;
                    if(render){args.add(new VarInsnNode(ALOAD,0));args.add(new VarInsnNode(ALOAD,1));hook="renderPart";descriptor="(Ljava/lang/Object;FLjava/lang/Object;Ljava/lang/Object;)V";}
                    else{args.add(new InsnNode(ears?ICONST_1:ICONST_0));hook="renderAttachment";descriptor="(Ljava/lang/Object;FZ)V";}
                    method.instructions.insertBefore(call,args);method.instructions.set(call,new MethodInsnNode(INVOKESTATIC,HOOK,hook,descriptor,false));changed=true;
                }else if(held&&named(call.name,"postRenderArm","func_178718_a","a")||head&&part&&named(call.name,"postRender","func_78794_c","c")){
                    method.instructions.insertBefore(call,new VarInsnNode(ALOAD,1));method.instructions.set(call,new MethodInsnNode(INVOKESTATIC,HOOK,held?"postRenderArm":"postRenderHead","(Ljava/lang/Object;FLjava/lang/Object;)V",false));changed=true;
                }
            }
        }
        if(!changed)return bytes;ClassWriter writer=new ClassWriter(ClassWriter.COMPUTE_MAXS);node.accept(writer);return writer.toByteArray();
    }
    private static boolean livingArguments(String descriptor, String tail) {
        return descriptor.equals("(Lnet/minecraft/entity/EntityLivingBase;" + tail + ")V")
                || descriptor.equals("(Lpr;" + tail + ")V");
    }
    private static boolean named(String actual,String mcp,String srg,String obfuscated){return actual.equals(mcp)||actual.equals(srg)||actual.equals(obfuscated);}
}
