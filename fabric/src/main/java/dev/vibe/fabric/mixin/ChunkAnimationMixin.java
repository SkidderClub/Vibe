package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.render.ChunkMotion;
import net.minecraft.client.renderer.DynamicGpuData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(DynamicGpuData.ChunkSectionInfo.class)
abstract class ChunkAnimationMixin {
    @Shadow @Final private int x;
    @Shadow @Final private int y;
    @Shadow @Final private int z;
    @Unique private float vibe$fade;

    @ModifyArg(method = "write", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putIVec3(III)Lcom/mojang/blaze3d/buffers/Std140Builder;"), index = 1)
    private int vibe$rise(int nativeY) {
        vibe$fade = ChunkMotion.progress(x, y, z);
        var options = VibeFabric.MODULES.visuals;
        return options.chunkMode.value().equals("Rise") ? nativeY - Math.round((1 - vibe$fade) * options.chunkHeight.number()) : nativeY;
    }

    @ModifyArg(method = "write", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putFloat(F)Lcom/mojang/blaze3d/buffers/Std140Builder;"), index = 0)
    private float vibe$fade(float nativeVisibility) { return Math.min(nativeVisibility, vibe$fade); }
}
