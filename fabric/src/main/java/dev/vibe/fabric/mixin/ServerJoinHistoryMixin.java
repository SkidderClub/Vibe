package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.ServerListHistory;
import dev.vibe.fabric.screen.AccountsScreen;
import dev.vibe.fabric.screen.DisconnectView;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

final class ServerJoinHistoryMixin {
    @Mixin(ConnectScreen.class)
    abstract static class Connecting {
        @Inject(method = "startConnecting", at = @At("HEAD"), cancellable = true)
        private static void vibe$interceptMiniblox(net.minecraft.client.gui.screens.Screen parent, Minecraft client,
                                                   ServerAddress address, ServerData data, boolean quickPlay,
                                                   TransferState transfer, CallbackInfo callback) {
            if (dev.vibe.fabric.miniblox.FabricMiniblox.isMiniblox(data, address)) {
                client.gui.setScreen(new dev.vibe.fabric.screen.MinibloxConnectScreen(parent));
                callback.cancel();
            }
        }

        @Inject(method = "connect", at = @At("HEAD"))
        private void vibe$recordAttempt(Minecraft client, ServerAddress address, ServerData data,
                                        TransferState transfer, CallbackInfo callback) {
            VibeFabric.SERVER_HISTORY.begin(client, address, data);
        }
    }

    @Mixin(DisconnectedScreen.class)
    abstract static class Disconnected extends Screen {
        @Shadow @Final private DisconnectionDetails details;
        @Shadow @Final private Screen parent;
        @Unique private ServerListHistory.Destination vibe$destination;
        @Unique private DisconnectView vibe$view;

        protected Disconnected(Component title) { super(title); }

        @Inject(method = "init", at = @At("HEAD"))
        private void vibe$recordFailure(CallbackInfo callback) {
            var destination = VibeFabric.SERVER_HISTORY.disconnected(details.reason().getString());
            if (vibe$view == null) vibe$destination = destination;
        }

        @Inject(method = "init", at = @At("RETURN"))
        private void vibe$createPanel(CallbackInfo callback) {
            for (var child : List.copyOf(children())) {
                if (child instanceof AbstractStringWidget) removeWidget(child);
            }
            var buttons = children().stream().filter(Button.class::isInstance).map(AbstractWidget.class::cast).toList();
            vibe$view = new DisconnectView(parent, title, details.reason(), buttons, vibe$destination,
                    () -> minecraft.gui.setScreen(new AccountsScreen(this)));
            vibe$view.actions().forEach(this::addRenderableWidget);
            vibe$view.layout(width, height);
        }

        @Inject(method = "repositionElements", at = @At("RETURN"))
        private void vibe$layoutPanel(CallbackInfo callback) {
            if (vibe$view != null) vibe$view.layout(width, height);
        }

        @Inject(method = "shouldCloseOnEsc", at = @At("HEAD"), cancellable = true)
        private void vibe$allowEscape(CallbackInfoReturnable<Boolean> callback) { callback.setReturnValue(true); }

        @Override public void onClose() {
            minecraft.gui.setScreen(minecraft.allowsMultiplayer() ? parent : new TitleScreen());
        }

        @Override public void extractBackground(GuiGraphicsExtractor graphics) {
            if (vibe$view == null) super.extractBackground(graphics);
            else if (!vibe$view.drawBackground(graphics)) extractPanorama(graphics);
        }

        @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
            if (vibe$view == null) super.extractRenderState(graphics);
            else vibe$view.draw(graphics);
        }

        @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
            return (vibe$view != null && vibe$view.scroll(x, y, vertical)) || super.mouseScrolled(x, y, horizontal, vertical);
        }
    }
}
