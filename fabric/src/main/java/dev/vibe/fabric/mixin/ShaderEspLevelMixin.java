package dev.vibe.fabric.mixin;

import dev.vibe.fabric.render.ShaderEsp;
import java.util.Set;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class ShaderEspLevelMixin {
    @Inject(method = "submitFeatures", at = @At("HEAD"))
    private void vibe$allowOutline(LevelRenderState level, SubmitNodeCollector submits, boolean blockOutline, CallbackInfo callback) {
        if (ShaderEsp.active()) level.shouldShowEntityOutlines = true;
    }

    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ShaderManager;getPostChain(Lnet/minecraft/resources/Identifier;Ljava/util/Set;)Lnet/minecraft/client/renderer/PostChain;"))
    private PostChain vibe$shaderOutline(ShaderManager shaders, Identifier vanilla, Set<Identifier> targets) {
        if (ShaderEsp.active()) {
            dev.vibe.fabric.render.EspMaterials.update();
            PostChain effect = shaders.getPostChain(ShaderEsp.CHAIN,
                    Set.of(LevelTargetBundle.ENTITY_OUTLINE_TARGET_ID, LevelTargetBundle.MAIN_TARGET_ID));
            if (effect != null) return effect;
        }
        return shaders.getPostChain(vanilla, targets);
    }
}
