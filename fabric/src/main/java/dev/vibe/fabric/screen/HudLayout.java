package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;

public final class HudLayout {
    private static final Identifier GHOST = Identifier.fromNamespaceAndPath("vibe", "branding/ghost-static.png");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    public final List<Element> elements = List.of(
            new Element("Watermark", 9, 9, 115, 18, true),
            new Element("Array List", 205, 9, 94, 92, false),
            new Element("Coordinates", 9, 35, 128, 18, false),
            new Element("Clock", 9, 60, 53, 18, false),
            new Element("Ghosts", 9, 88, 42, 42, false),
            new Element("Keystrokes", 9, 144, 82, 61, false),
            new Element("Effects", 205, 114, 110, 53, false),
            new Element("Armor", 105, 174, 84, 22, false)
    );

    public void render(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.screen() instanceof HudEditor) return;
        for (Element element : elements) {
            if (element.shown.on()) element.draw(graphics, element.x(graphics.guiWidth()), element.y(graphics.guiHeight()), false, 1);
        }
    }

    public void load(Properties data) {
        for (Element element : elements) {
            String key = element.key();
            element.shown.set(data.getProperty(key + ".shown", element.shown.value()));
            element.style.set(data.getProperty(key + ".theme", element.style.value()));
            element.scale.set(data.getProperty(key + ".scale", element.scale.value()));
            element.x = integer(data.getProperty(key + ".x"), element.x);
            element.y = integer(data.getProperty(key + ".y"), element.y);
        }
    }

    public void save(Properties data) {
        for (Element element : elements) {
            String key = element.key();
            data.setProperty(key + ".shown", element.shown.value());
            data.setProperty(key + ".theme", element.style.value());
            data.setProperty(key + ".scale", element.scale.value());
            data.setProperty(key + ".x", Integer.toString(element.x));
            data.setProperty(key + ".y", Integer.toString(element.y));
        }
    }

    private static int integer(String value, int fallback) {
        if (value == null) return fallback;
        try { return Math.clamp(Integer.parseInt(value), 0, 16384); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    public static final class Element {
        final String name;
        final Option shown, style, scale;
        private final int width, height;
        private int x, y;

        Element(String name, int x, int y, int width, int height, boolean shown) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.shown = Option.toggle("Visible", shown);
            style = Option.choice("Theme", "Lavalamp", "Lavalamp", "Vibe", "LiquidGlass", "Skeet", "None");
            scale = Option.number("Scale", 100, 50, 250, 5);
        }

        String key() { return "hud." + name.toLowerCase(Locale.ROOT).replace(' ', '_'); }
        float scale() { return scale.number() / 100f; }
        int baseWidth() { return width; }
        int baseHeight() { return height; }
        int width() { return Math.round(width * scale()); }
        int height() { return Math.round(height * scale()); }
        int x(int viewport) { return Math.clamp(x, 0, Math.max(0, viewport - width())); }
        int y(int viewport) { return Math.clamp(y, 0, Math.max(0, viewport - height())); }

        void moveTo(int x, int y, int width, int height) {
            this.x = Math.clamp(x, 0, Math.max(0, width - width()));
            this.y = Math.clamp(y, 0, Math.max(0, height - height()));
        }

        void draw(GuiGraphicsExtractor graphics, int left, int top, boolean preview, float viewportScale) {
            Minecraft client = Minecraft.getInstance();
            var pose = graphics.pose().pushMatrix();
            pose.translate(left, top).scale(scale() * viewportScale);
            try {
                switch (name) {
                    case "Watermark" -> single(graphics, client, "Vibe 0.0.8   ·   " + client.getFps() + " FPS");
                    case "Coordinates" -> {
                        var pos = client.player == null ? null : client.player.blockPosition();
                        single(graphics, client, pos == null ? "X 124   Y 70   Z −32"
                                : "X " + pos.getX() + "   Y " + pos.getY() + "   Z " + pos.getZ());
                    }
                    case "Clock" -> single(graphics, client, LocalTime.now().format(CLOCK));
                    case "Ghosts" -> graphics.blit(GuiPipeline.TEXTURED, GHOST, 0, 0, 0, 0, 42, 42, 42, 42);
                    case "Array List" -> arrayList(graphics, client, preview);
                    case "Keystrokes" -> keys(graphics, client);
                    case "Effects" -> effects(graphics, client, preview);
                    case "Armor" -> armor(graphics, client, preview);
                    default -> { }
                }
            } finally { graphics.pose().popMatrix(); }
        }

        private void panel(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
            if (style.value().equals("None")) return;
            Glass.Theme background = Glass.Theme.from(style.value());
            // Only the larger editor windows animate whole lava pools. Small HUD cards use the
            // same glow and palette with a lower-cost background.
            Glass.field(graphics, background, x, y, width, height, false);
        }

        private void single(GuiGraphicsExtractor graphics, Minecraft client, String message) {
            panel(graphics, 0, 0, width, height);
            graphics.text(client.font, Glass.fit(client.font, message, width - 10), 5, 5, Glass.TEXT, false);
        }

        private void arrayList(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
            var names = VibeFabric.MODULES.all.stream().filter(module -> module.active()).map(module -> module.name()).toList();
            if (names.isEmpty() && preview) names = List.of("MoveFix", "ESP", "FullBright");
            for (int i = 0; i < Math.min(7, names.size()); i++) {
                String name = names.get(i);
                int rowWidth = Math.min(width, client.font.width(Glass.label(name)) + 15);
                int x = width - rowWidth, y = 13 * i;
                panel(graphics, x, y, rowWidth, 13);
                Glass.text(graphics, client.font, name, x + 5, y + 2, Glass.TEXT);
            }
        }

        private void keys(GuiGraphicsExtractor graphics, Minecraft client) {
            var options = client.options;
            key(graphics, client, 28, 0, 26, options.keyUp);
            key(graphics, client, 0, 19, 26, options.keyLeft);
            key(graphics, client, 28, 19, 26, options.keyDown);
            key(graphics, client, 56, 19, 26, options.keyRight);
            key(graphics, client, 0, 39, 39, options.keyAttack, "LMB");
            key(graphics, client, 42, 39, 40, options.keyUse, "RMB");
            if (options.keyJump.isDown()) graphics.fill(0, 58, width, 61, Glass.activeAccent(Glass.Theme.LAVALAMP));
        }

        private void key(GuiGraphicsExtractor g, Minecraft client, int x, int y, int w, net.minecraft.client.KeyMapping key) {
            key(g, client, x, y, w, key, key.getTranslatedKeyMessage().getString());
        }

        private void key(GuiGraphicsExtractor g, Minecraft client, int x, int y, int w, net.minecraft.client.KeyMapping key, String label) {
            panel(g, x, y, w, 17);
            if (key.isDown()) g.fill(x + 2, y + 1, x + w - 2, y + 16, 0x8570baff);
            var text = Glass.fit(client.font, label, w - 5);
            g.text(client.font, text, x + (w - client.font.width(text)) / 2, y + 4, Glass.TEXT, false);
        }

        private void effects(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
            List<MobEffectInstance> effects = client.player == null ? List.of() : new ArrayList<>(client.player.getActiveEffects());
            if (effects.isEmpty() && preview) {
                effect(graphics, client, 0, "Speed", 48, 0x61b8f5);
                effect(graphics, client, 18, "Absorption", 27, 0xe9b057);
            }
            for (int i = 0; i < Math.min(3, effects.size()); i++) {
                MobEffectInstance effect = effects.get(i);
                var type = effect.getEffect().value();
                int seconds = effect.isInfiniteDuration() ? -1 : Math.max(0, effect.getDuration() / 20);
                effect(graphics, client, i * 18, type.getDisplayName().getString(), seconds, type.getColor());
            }
        }

        private void effect(GuiGraphicsExtractor graphics, Minecraft client, int y, String name, int seconds, int color) {
            panel(graphics, 0, y, width, 16);
            String duration = seconds < 0 ? "∞" : String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
            int timer = client.font.width(Glass.label(duration));
            graphics.text(client.font, Glass.fit(client.font, name, width - timer - 14), 5, y + 4, 0xff000000 | color, false);
            Glass.text(graphics, client.font, duration, width - timer - 5, y + 4, Glass.TEXT);
        }

        private void armor(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
            if (client.player == null && !preview) return;
            panel(graphics, 0, 0, width, height);
            var slots = List.of(net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                    net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET);
            var samples = List.of(net.minecraft.world.item.Items.DIAMOND_HELMET, net.minecraft.world.item.Items.DIAMOND_CHESTPLATE,
                    net.minecraft.world.item.Items.DIAMOND_LEGGINGS, net.minecraft.world.item.Items.DIAMOND_BOOTS);
            for (int i = 0; i < slots.size(); i++) {
                var stack = client.player == null ? new net.minecraft.world.item.ItemStack(samples.get(i))
                        : client.player.getItemBySlot(slots.get(i));
                if (stack.isEmpty() && preview) stack = new net.minecraft.world.item.ItemStack(samples.get(i));
                if (!stack.isEmpty()) graphics.item(stack, 4 + 20 * i, 3);
            }
        }
    }
}
