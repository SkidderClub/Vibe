package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.render.ChunkMotion;
import net.minecraft.client.renderer.DynamicGpuData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(DynamicGpuData.ChunkSectionInfo.class)
abstract class ChunkAnimationMixin {
    @Shadow @Final private int x;
    @Shadow @Final private int y;
    @Shadow @Final private int z;
    @ModifyArgs(method = "write", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putIVec3(III)Lcom/mojang/blaze3d/buffers/Std140Builder;"))
    private void vibe$translate(Args args) {
        float remaining = 1 - ChunkMotion.progress(x, y, z);
        if (remaining <= 0) return;
        var options = VibeFabric.MODULES.visuals;
        int offset = Math.round(remaining * options.chunkDistance.number());
        switch (options.chunkMode.value()) {
            case "Slide" -> args.set(0, x + offset);
            case "Drop" -> args.set(1, y + offset);
            default -> args.set(1, y - offset);
        }
    }
}
