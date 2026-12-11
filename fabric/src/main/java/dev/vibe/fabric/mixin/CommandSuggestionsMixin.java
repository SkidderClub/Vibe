package dev.vibe.fabric.mixin;

import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import dev.vibe.fabric.VibeFabric;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CommandSuggestions.class)
abstract class CommandSuggestionsMixin {
    @Shadow @Final private Screen screen;
    @Shadow @Final private EditBox input;
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private List<FormattedCharSequence> commandUsage;
    @Shadow private SuggestionBox.Result currentParse;
    @Shadow private boolean currentParseIsCommand, currentParseIsMessage;
    @Shadow private boolean allowSuggestions, keepSuggestions;
    @Shadow private CompletableFuture<Suggestions> pendingSuggestions;
    @Shadow public abstract void showSuggestions(boolean narrate);
    @Shadow public abstract void hide();

    @Inject(method = "updateCommandInfo", at = @At("HEAD"), cancellable = true)
    private void vibe$localSuggestions(CallbackInfo callback) {
        if (!(screen instanceof ChatScreen) || !input.getValue().startsWith(".")) return;
        callback.cancel();
        // Vanilla holds the original list while a completion edits the input.
        // This is what lets repeated Tab presses cycle through the same list.
        if (keepSuggestions) return;
        currentParse = null;
        currentParseIsCommand = currentParseIsMessage = false;
        commandUsage.clear();
        input.setSuggestion(null);
        hide();
        int cursor = input.getCursorPosition();
        String prefix = input.getValue().substring(0, cursor);
        List<String> choices = VibeFabric.COMMANDS.suggestions(prefix);
        int start = prefix.lastIndexOf(' ') + 1;
        String retained = prefix.substring(0, start);
        if (choices.stream().anyMatch(choice -> !choice.startsWith(retained))) start = 0;
        StringRange range = StringRange.between(start, cursor);
        int replaceFrom = start;
        var matches = choices.stream().distinct().filter(value -> !value.equals(prefix))
                .map(value -> new Suggestion(range, value.substring(replaceFrom))).toList();
        pendingSuggestions = CompletableFuture.completedFuture(new Suggestions(range, matches));
        if (allowSuggestions && minecraft.options.autoSuggestions().get()) showSuggestions(false);
    }
}
