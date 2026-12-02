package dev.vibe.mixin.client.gui;

import com.google.common.collect.Ordering;
import dev.vibe.ui.render.RewoundPlayers;
import java.util.List;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Was: {@code TabListTransformer}.
 *
 * <p>Vanilla sorts the tab entries with a static {@code Ordering}; the hook filters that sorted
 * list before vanilla applies its 80-entry cap. The ordering itself is still performed by
 * Guava, so only the presentation list changes and {@code NetHandlerPlayClient} stays untouched.
 */
@Mixin(GuiPlayerTabOverlay.class)
public abstract class GuiPlayerTabOverlayMixin {

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Redirect(
            method = "renderPlayerlist",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/google/common/collect/Ordering;sortedCopy(Ljava/lang/Iterable;)Ljava/util/List;", remap = false))
    private List vibe$filterTabEntries(Ordering ordering, Iterable input) {
        return RewoundPlayers.tabEntries(ordering.sortedCopy(input));
    }
}
