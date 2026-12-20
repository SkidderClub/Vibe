package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.ViaFabricProtocols;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
abstract class LegacySwordUseMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void vibe$useLegacySword(Level level, Player player, InteractionHand hand,
                                    CallbackInfoReturnable<InteractionResult> callback) {
        if (hand == InteractionHand.MAIN_HAND && player instanceof LocalPlayer local
                && vibe$legacySword(local) && !local.isUsingItem()) {
            // The game mode sends and releases the normal use action. This supplies the client's held-use state.
            local.startUsingItem(hand);
            callback.setReturnValue(InteractionResult.CONSUME);
        }
    }

    @Inject(method = "getUseDuration", at = @At("HEAD"), cancellable = true)
    private void vibe$legacySwordDuration(LivingEntity entity, CallbackInfoReturnable<Integer> callback) {
        if (entity instanceof LocalPlayer local && vibe$legacySword(local)) callback.setReturnValue(72_000);
    }

    @Inject(method = "getUseAnimation", at = @At("HEAD"), cancellable = true)
    private void vibe$legacySwordAnimation(CallbackInfoReturnable<ItemUseAnimation> callback) {
        var client = Minecraft.getInstance();
        if (client != null && client.player != null && vibe$legacySword(client.player)) callback.setReturnValue(ItemUseAnimation.BLOCK);
    }

    @Unique private boolean vibe$legacySword(LocalPlayer player) {
        var stack = (ItemStack)(Object)this;
        return stack.is(ItemTags.SWORDS) && stack == player.getMainHandItem()
                && ViaFabricProtocols.isLegacyJavaConnection(player.connection.getConnection());
    }
}
