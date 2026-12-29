package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.vibe.fabric.screen.LoadingView;
import dev.vibe.fabric.screen.MenuForms;
import dev.vibe.fabric.screen.Wii;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Minecraft's own menu screens in the look of the Vibe menus. */
final class MenuFormMixins {
    private static final String CENTERED = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V";
    private static final String SPRITE = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V";
    private static final String TINTED_SPRITE = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIII)V";

    private MenuFormMixins() { }

    /** Text widgets print white, which disappears on a light panel. */
    @Mixin(targets = "net.minecraft.client.gui.GuiGraphicsExtractor$RenderingTextCollector")
    abstract static class WidgetText {
        private static final String STATE = "Lnet/minecraft/client/renderer/state/gui/GuiTextRenderState;<init>(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;Lorg/joml/Matrix3x2fc;IIIIZZLnet/minecraft/client/gui/navigation/ScreenRectangle;)V";

        @ModifyArg(method = "accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/client/gui/ActiveTextCollector$Parameters;Lnet/minecraft/util/FormattedCharSequence;)V",
                at = @At(value = "INVOKE", target = STATE), index = 5)
        private int vibe$ink(int color) { return Wii.ink(color); }

        @ModifyArg(method = "accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/client/gui/ActiveTextCollector$Parameters;Lnet/minecraft/util/FormattedCharSequence;)V",
                at = @At(value = "INVOKE", target = STATE), index = 7)
        private boolean vibe$shadow(boolean shadow) { return shadow && !Wii.inked(); }
    }

    /** Direct connect, add server and edit server. */
    @Mixin({DirectJoinServerScreen.class, ManageServerScreen.class})
    abstract static class ServerForms {
        @Unique private int vibe$label;

        @Inject(method = "init", at = @At("RETURN"))
        private void vibe$layout(CallbackInfo ci) { MenuForms.layout((Screen)(Object)this); }

        @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = CENTERED))
        private void vibe$title(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int color, Operation<Void> original) {
            var screen = (Screen)(Object)this;
            vibe$label = 0;
            if (MenuForms.themed(screen)) MenuForms.title(graphics, screen, text.getString());
            else original.call(graphics, font, text, x, y, color);
        }

        @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
        private void vibe$label(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int color, Operation<Void> original) {
            var screen = (Screen)(Object)this;
            if (MenuForms.themed(screen)) MenuForms.label(graphics, screen, text.getString(), vibe$label++);
            else original.call(graphics, font, text, x, y, color);
        }
    }

    @Mixin(EditBox.class)
    abstract static class EntryFields {
        @WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = SPRITE))
        private void vibe$field(GuiGraphicsExtractor graphics, GuiPipeline pipeline, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
            if (MenuForms.active()) MenuForms.field(graphics, (AbstractWidget)(Object)this);
            else original.call(graphics, pipeline, sprite, x, y, w, h);
        }
    }

    @Mixin(AbstractSliderButton.class)
    abstract static class Sliders {
        @Shadow protected double value;

        @WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = TINTED_SPRITE))
        private void vibe$plain(GuiGraphicsExtractor graphics, GuiPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color, Operation<Void> original) {
            if (!MenuForms.active()) original.call(graphics, pipeline, sprite, x, y, w, h, color);
        }

        @WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/gui/components/AbstractSliderButton;extractScrollingStringOverContents(Lnet/minecraft/client/gui/ActiveTextCollector;Lnet/minecraft/network/chat/Component;I)V"))
        private void vibe$slider(AbstractSliderButton slider, ActiveTextCollector text, Component message, int margin, Operation<Void> original,
                                 @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
            if (MenuForms.active()) MenuForms.slider(graphics, slider, value);
            else original.call(slider, text, message, margin);
        }
    }

    @Mixin(CycleButton.class)
    abstract static class CycleButtons {
        @Unique private boolean vibe$themed;

        @WrapOperation(method = "extractContents", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/gui/components/CycleButton;extractDefaultSprite(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
        private void vibe$face(CycleButton<?> button, GuiGraphicsExtractor graphics, Operation<Void> original) {
            vibe$themed = MenuForms.active();
            if (vibe$themed) MenuForms.face(graphics, button);
            else original.call(button, graphics);
        }

        @WrapOperation(method = "extractContents", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/gui/components/CycleButton;extractDefaultLabel(Lnet/minecraft/client/gui/ActiveTextCollector;)V"))
        private void vibe$text(CycleButton<?> button, ActiveTextCollector text, Operation<Void> original) {
            // The face already carries the label.
            if (!vibe$themed) original.call(button, text);
            vibe$themed = false;
        }
    }

    @Mixin(LevelLoadingScreen.class)
    abstract static class LevelLoading extends Screen {
        @Shadow private LevelLoadTracker loadTracker;
        @Shadow private float smoothedProgress;

        protected LevelLoading(Component title) { super(title); }

        @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
        private void vibe$background(GuiGraphicsExtractor graphics, CallbackInfo ci) {
            extractPanorama(graphics);
            ci.cancel();
        }

        @Inject(method = "extractRenderState", cancellable = true, at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/multiplayer/LevelLoadTracker;statusView()Lnet/minecraft/server/level/progress/ChunkLoadStatusView;"))
        private void vibe$animation(GuiGraphicsExtractor graphics, CallbackInfo ci) {
            if (!MenuForms.themed(this)) return;
            boolean known = loadTracker.hasProgress();
            LoadingView.draw(graphics, width, height, known ? "Loading world" : Component.translatable("multiplayer.downloadingTerrain").getString(),
                    LoadingView.destination(), known ? smoothedProgress : -1, false);
            ci.cancel();
        }
    }

    @Mixin(ConnectScreen.class)
    abstract static class Connecting extends Screen {
        @Shadow private Component status;

        protected Connecting(Component title) { super(title); }

        @Inject(method = "init", at = @At("RETURN"))
        private void vibe$cancelButton(CallbackInfo ci) {
            if (!MenuForms.themed(this)) return;
            for (var child : children()) if (child instanceof AbstractWidget widget) {
                LoadingView.place(widget, width, height);
                break;
            }
        }

        @Inject(method = "extractRenderState", at = @At("HEAD"))
        private void vibe$animation(GuiGraphicsExtractor graphics, CallbackInfo ci) {
            if (MenuForms.themed(this)) LoadingView.draw(graphics, width, height, status.getString(), LoadingView.destination(), -1, true);
        }

        @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = CENTERED))
        private void vibe$status(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int color, Operation<Void> original) {
            if (!MenuForms.themed(this)) original.call(graphics, font, text, x, y, color);
        }
    }

    @Mixin(ProgressScreen.class)
    abstract static class Progress extends Screen {
        @Shadow private Component header;
        @Shadow private Component stage;
        @Shadow private int progress;

        protected Progress(Component title) { super(title); }

        @Inject(method = "extractRenderState", at = @At("HEAD"))
        private void vibe$animation(GuiGraphicsExtractor graphics, CallbackInfo ci) {
            if (!MenuForms.themed(this)) return;
            LoadingView.draw(graphics, width, height, header == null ? title.getString() : header.getString(), stage == null ? "" : stage.getString(),
                    progress > 0 ? progress / 100f : -1, false);
        }

        @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = CENTERED))
        private void vibe$text(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int color, Operation<Void> original) {
            if (!MenuForms.themed(this)) original.call(graphics, font, text, x, y, color);
        }
    }
}
