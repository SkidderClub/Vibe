package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.vibe.fabric.screen.VibeWorlds;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WorldSelectionList.class)
abstract class PracticeWorldListMixin {
    @Shadow @Final private Screen screen;

    @ModifyExpressionValue(method = "handleNewLevels", at = @At(value = "INVOKE", target = "Ljava/util/List;isEmpty()Z"))
    private boolean vibe$keepPracticeWorldVisible(boolean empty) {
        // The native empty-list shortcut would open world creation before Practice World can be selected.
        return empty && !(screen instanceof VibeWorlds);
    }
}
