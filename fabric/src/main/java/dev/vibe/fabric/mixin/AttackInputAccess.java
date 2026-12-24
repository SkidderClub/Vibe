package dev.vibe.fabric.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface AttackInputAccess {
    @Invoker("startAttack")
    boolean vibe$startAttack();

    @Invoker("continueAttack")
    void vibe$continueAttack(boolean held);

    @Invoker("startUseItem")
    void vibe$startUseItem();

    @Invoker("pick")
    void vibe$pick(float partialTick);
}
