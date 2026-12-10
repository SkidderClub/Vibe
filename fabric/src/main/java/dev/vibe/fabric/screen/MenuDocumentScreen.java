package dev.vibe.fabric.screen;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.ArrayList;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

final class MenuDocumentScreen extends Screen {
    private final Screen parent;
    private final List<String> document;
    private final List<FormattedCharSequence> lines = new ArrayList<>();
    private int x, y, w, h, scroll;

    MenuDocumentScreen(Screen parent, String title, String asset) {
        super(Component.literal(title));
        this.parent = parent;
        document = load(asset);
    }

    private static List<String> load(String asset) {
        if (asset == null) return net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods().stream()
                .map(mod -> mod.getMetadata().getName() + "  " + mod.getMetadata().getVersion().getFriendlyString())
                .sorted(String.CASE_INSENSITIVE_ORDER).toList();
        try (var stream = MenuDocumentScreen.class.getResourceAsStream("/assets/vibe/docs/" + asset)) {
            if (stream == null) return List.of("This document is unavailable.");
            return Arrays.asList(new String(stream.readAllBytes(), StandardCharsets.UTF_8).split("\\R"));
        } catch (IOException error) { return List.of("This document is unavailable."); }
    }

    @Override protected void init() {
        w = Math.min(529, width - 18);
        h = Math.min(341, height - 18);
        x = (width - w) / 2;
        y = (height - h) / 2;
        lines.clear();
        for (String line : document) {
            if (line.isBlank()) lines.add(FormattedCharSequence.EMPTY);
            else lines.addAll(font.split(Glass.label(line.replaceFirst("^#{1,6} ", "").replace("**", "")), w - 28));
        }
        addRenderableWidget(new Glass.Control(MenuBackdrops.theme(), x + w - 68, y + 7, 57, 19, "Back", false, this::onClose));
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) { MenuBackdrops.draw(g); }
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        Glass.panel(g, MenuBackdrops.theme(), x, y, w, h);
        Glass.text(g, font, getTitle().getString(), x + 12, y + 13, Glass.TEXT);
        g.enableScissor(x + 8, y + 33, x + w - 8, y + h - 9);
        for (int i = scroll; i < Math.min(lines.size(), scroll + visible() + 1); i++) {
            g.text(font, lines.get(i), x + 12, y + 36 + (i - scroll) * 13, Glass.TEXT, false);
        }
        g.disableScissor();
        super.extractRenderState(g);
    }

    private int visible() { return Math.max(1, (h - 45) / 13); }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        scroll = Math.clamp(scroll - (int)Math.signum(vertical) * 3, 0, Math.max(0, lines.size() - visible()));
        return true;
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
}
