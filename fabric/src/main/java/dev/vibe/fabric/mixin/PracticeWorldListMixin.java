package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.vibe.fabric.screen.VibeWorlds;
import dev.vibe.fabric.screen.PracticeLevelSummary;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.storage.LevelSummary;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WorldSelectionList.class)
abstract class PracticeWorldListMixin {
    @Shadow @Final private Screen screen;

    @ModifyVariable(method = "fillLevels", at = @At("HEAD"), argsOnly = true)
    private List<LevelSummary> vibe$practiceEntry(List<LevelSummary> worlds) {
        if (!(screen instanceof VibeWorlds)) return worlds;
        var entries = new ArrayList<LevelSummary>(worlds.size() + 1);
        entries.add(new PracticeLevelSummary());
        entries.addAll(worlds);
        return entries;
    }

    @ModifyExpressionValue(method = "handleNewLevels", at = @At(value = "INVOKE", target = "Ljava/util/List;isEmpty()Z"))
    private boolean vibe$keepPracticeWorldVisible(boolean empty) {
        // The native empty-list shortcut would open world creation before Practice World can be selected.
        return empty && !(screen instanceof VibeWorlds);
    }
    @Mixin(WorldSelectionList.WorldListEntry.class)
    abstract static class Entry {
        @Shadow @Final private Screen screen;
        @Shadow @Final private LevelSummary summary;

        @Inject(method = "joinWorld", at = @At("HEAD"), cancellable = true)
        private void vibe$joinPractice(CallbackInfo ci) {
            if (summary instanceof PracticeLevelSummary && screen instanceof VibeWorlds worlds) {
                worlds.openPractice();
                ci.cancel();
            }
        }

        @Inject(method = {"deleteWorld", "editWorld", "recreateWorld", "doDeleteWorld"}, at = @At("HEAD"), cancellable = true)
        private void vibe$protectPractice(CallbackInfo ci) {
            if (summary instanceof PracticeLevelSummary) ci.cancel();
        }
    }
}
