package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import java.net.URI;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Extensions can open web links too. */
@Mixin(ConfirmLinkScreen.class)
abstract class ConfirmLinkMixin extends ConfirmScreen {
    @Unique private URI vibe$link;

    private ConfirmLinkMixin() { super(null, null, null); }

    @Inject(method = "<init>(Lit/unimi/dsi/fastutil/booleans/BooleanConsumer;Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/Component;Ljava/net/URI;Lnet/minecraft/network/chat/Component;Z)V", at = @At("RETURN"))
    private void vibe$link(it.unimi.dsi.fastutil.booleans.BooleanConsumer callback, Component title, Component message, URI link,
                           Component no, boolean trusted, CallbackInfo ci) { vibe$link = link; }

    /** A row of its own, because Minecraft's three buttons already fill a small window. */
    @Inject(method = "addAdditionalText", at = @At("RETURN"))
    private void vibe$openers(CallbackInfo ci) {
        if (vibe$link == null || !"http".equalsIgnoreCase(vibe$link.getScheme()) && !"https".equalsIgnoreCase(vibe$link.getScheme())) return;
        for (var opener : VibeFabric.EXTENSIONS.linkOpeners())
            layout.addChild(Button.builder(Component.literal(opener.label()), button -> VibeFabric.EXTENSIONS.openLink(opener, vibe$link)).width(200).build());
    }
}
