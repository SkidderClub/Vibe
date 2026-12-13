package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.render.ShulkerPreview;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
abstract class ShulkerTooltipMixin {
    @Inject(method = "getTooltipImage", at = @At("RETURN"), cancellable = true)
    private void vibe$preview(CallbackInfoReturnable<Optional<TooltipComponent>> cir) {
        ItemStack stack = (ItemStack)(Object)this;
        if (cir.getReturnValue().isEmpty() && stack.getItem() instanceof BlockItem block
                && block.getBlock() instanceof ShulkerBoxBlock && VibeFabric.MODULES.visuals.shulkerPreview.active())
            cir.setReturnValue(Optional.of(new ShulkerPreview(stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY))));
    }
}
