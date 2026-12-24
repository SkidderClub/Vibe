package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.Dialog;

/** Copies a server's custom screen in the form that /dialog show accepts. */
public final class DialogCopy {
    private static final int WIDTH = 120, HEIGHT = 20, MARGIN = 8;

    private DialogCopy() { }

    public static AbstractWidget button(Dialog dialog) {
        var button = new Glass.Control[1];
        button[0] = new Glass.Control(MenuBackdrops.screenTheme(), 0, MARGIN, WIDTH, HEIGHT, "Copy Screen NBT", false, () -> {
            boolean copied = false;
            try {
                Minecraft.getInstance().keyboardHandler.setClipboard(encode(dialog).toString());
                copied = true;
            } catch (RuntimeException error) { VibeFabric.LOGGER.warn("Could not copy the custom screen", error); }
            button[0].setMessage(Component.literal(copied ? "Copied" : "Could Not Copy"));
        });
        return button[0];
    }

    public static void place(AbstractWidget button, int screenWidth) {
        button.setPosition(Math.max(0, screenWidth - WIDTH - MARGIN), MARGIN);
    }

    static Tag encode(Dialog dialog) {
        var client = Minecraft.getInstance();
        // A server can open a screen before the player joins the world. The game's own registries are enough then.
        RegistryAccess registries = client.player != null ? client.player.registryAccess()
                : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        return Dialog.DIRECT_CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), dialog).getOrThrow();
    }
}
