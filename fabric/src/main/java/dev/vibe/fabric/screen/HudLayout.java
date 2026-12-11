package dev.vibe.fabric.screen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.vibe.fabric.ClientSettings;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.Properties;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffectInstance;

public final class HudLayout {
    public final Element chat = new Element("Custom Chat", 4, -1, 244, 90, false);
    public final Element hotbar = new Element("Custom Hotbar", -1, -1, 182, 22, false,
            "Lavalamp", "Minecraft", "Fortnite", "Skeet", "Vibe", "LiquidGlass", "Lavalamp");
    public final Element health = new Element("Custom Health", -1, -1, 182, 20, false,
            "Fancy", "Fancy", "Recolor", "Fortnite");
    public final Element tab = new Element("Custom Tab", -1, 12, 168, 64, false);
    final Option chatWidth = Option.number("Width", 244, 100, 520, 20);
    final Option chatHeight = Option.number("Height", 90, 36, 240, 9);
    final Option chatHistory = Option.toggle("Extended history", true);
    final Option tabToggle = Option.toggle("Toggle with Tab", false);
    final Option smoothChat = Option.toggle("Animate chat", true);
    final Option smoothTab = Option.toggle("Animate tab", true);
    private final HudExtras extras = new HudExtras();
    final HudRadar radar = new HudRadar();
    final HudSession dashboard = new HudSession();
    final HudInstruments instruments = new HudInstruments();
    final HudMusic music = new HudMusic();
    final HudClock clock = new HudClock();
    final HudWatermark watermark = new HudWatermark();
    final HudArrayList array = new HudArrayList();
    final HudGhosts ghosts = new HudGhosts();
    final HudIsland island = new HudIsland();
    final ThemedContainers containers = new ThemedContainers();
    // Same picker order as the 1.8.9 HudManager.
    public final List<Element> elements = List.of(
            watermark.element,
            array.element,
            new Element("Coordinates", 9, 42, 128, 18, true),
            extras.scoreboard,
            clock.element,
            dashboard.session,
            new Element("Motion Graph", 9, 120, 112, 43, false),
            dashboard.stalker,
            new Element("Armor", -2, -1, 84, 22, false),
            new Element("Inventory", 9, -1, 182, 63, false),
            extras.health, extras.cps, extras.cpsGraph, extras.target, extras.notifications, music.element,
            ghosts.element,
            chat, hotbar, health, tab,
            new Element("Block Counter", 9, 145, 78, 22, false),
            instruments.bar, island.element,
            new Element("Effects", -2, 60, 110, 53, false),
            containers.element, new Element("Keystrokes", 9, 200, 82, 61, false),
            radar.element, extras.network, dashboard.killFeed, dashboard.timeline,
            instruments.candle, instruments.bindList, instruments.countdown
    );

    public HudLayout() { updateBounds(); }

    public void render(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.screen() instanceof HudEditor) return;
        if (watermark.element.enabled()) watermark.measure(client, graphics.guiWidth(), false);
        if (array.element.enabled()) array.measure(client.font, graphics.guiHeight(), false);
        for (Element element : elements) {
            if (!element.enabled() || element == chat || element == hotbar || element == health || element == tab
                    || element == extras.scoreboard || element == containers.element) continue;
            if (element == extras.target && island.target() || element == extras.notifications && island.notifications()) continue;
            element.draw(graphics, element.x(graphics.guiWidth()), element.y(graphics.guiHeight()), false, 1);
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
            for (Option option : options(element)) {
                option.set(data.getProperty(key + "." + option.label(), option.value()));
            }
        }
        updateBounds();
    }

    public void save(Properties data) {
        for (Element element : elements) {
            String key = element.key();
            data.setProperty(key + ".shown", element.shown.value());
            data.setProperty(key + ".theme", element.style.value());
            data.setProperty(key + ".scale", element.scale.value());
            data.setProperty(key + ".x", Integer.toString(element.x));
            data.setProperty(key + ".y", Integer.toString(element.y));
            for (Option option : options(element)) data.setProperty(key + "." + option.label(), option.value());
        }
    }

    public JsonObject toJson() {
        return toJson(null);
    }

    public JsonObject toJson(JsonObject previous) {
        var root = previous == null ? new JsonObject() : previous.deepCopy();
        for (Element element : elements) {
            var item = root.get(element.key()) instanceof JsonObject existing ? existing : new JsonObject();
            item.addProperty("shown", element.shown.on());
            item.addProperty("theme", element.style.value());
            item.addProperty("scale", element.scale.value());
            item.addProperty("x", element.x);
            item.addProperty("y", element.y);
            item.remove("horizontalAnchor");
            item.remove("verticalAnchor");
            if (element.horizontal != null) item.addProperty("horizontalAnchor", element.horizontal.name());
            if (element.vertical != null) item.addProperty("verticalAnchor", element.vertical.name());
            var opts = item.get("options") instanceof JsonObject existing ? existing : new JsonObject();
            for (Option option : options(element)) opts.addProperty(option.label(), option.value());
            if (!opts.isEmpty()) item.add("options", opts);
            root.add(element.key(), item);
        }
        return root;
    }

    public void fromJson(JsonObject root) {
        if (root == null) return;
        for (Element element : elements) {
            var entry = root.get(element.key());
            if (!(entry instanceof JsonObject item)) {
                var legacy = root.get(element.legacyId());
                if (element == music.element && legacy == null) legacy = root.get("Music");
                if (legacy instanceof JsonObject layout) element.loadLegacyLayout(layout);
                continue;
            }
            element.horizontal = anchor(Horizontal.class, item, "horizontalAnchor");
            element.vertical = anchor(Vertical.class, item, "verticalAnchor");
            if (item.has("shown") && item.get("shown").isJsonPrimitive()) {
                var prim = item.getAsJsonPrimitive("shown");
                element.shown.set(prim.isBoolean() ? (prim.getAsBoolean() ? "On" : "Off") : prim.getAsString());
            }
            if (item.has("theme") && item.get("theme").isJsonPrimitive()) element.style.set(item.get("theme").getAsString());
            if (item.has("scale") && item.get("scale").isJsonPrimitive()) element.scale.set(item.get("scale").getAsString());
            if (item.has("x") && item.get("x").isJsonPrimitive()) element.x = integer(item.get("x").getAsString(), element.x);
            if (item.has("y") && item.get("y").isJsonPrimitive()) element.y = integer(item.get("y").getAsString(), element.y);
            if (item.has("options") && item.get("options").isJsonObject()) {
                var opts = item.getAsJsonObject("options");
                for (Option option : options(element)) {
                    if (opts.has(option.label()) && opts.get(option.label()).isJsonPrimitive()) {
                        option.set(opts.get(option.label()).getAsString());
                    }
                }
            }
        }
        updateBounds();
    }

    public void applyLegacySettings(JsonElement savedLayout, JsonObject settings) {
        var visible = settings.get("HUD Elements");
        Set<String> selected = new java.util.HashSet<>();
        if (visible != null && visible.isJsonArray()) {
            for (var entry : visible.getAsJsonArray()) {
                if (entry.isJsonPrimitive()) selected.add(entry.getAsString().toLowerCase(Locale.ROOT));
            }
        }
        for (Element element : elements) {
            if (savedLayout instanceof JsonObject layout && layout.has(element.key())) continue;
            if (visible != null && visible.isJsonArray() && !element.legacyId().equals("music")) {
                element.shown.set(selected.contains(element.legacyId()) ? "On" : "Off");
            }
            for (Option option : options(element)) ClientSettings.readOption(option, settings.get(option.label()));
        }
        updateBounds();
    }

    private static <T extends Enum<T>> T anchor(Class<T> type, JsonObject data, String key) {
        if (data.get(key) instanceof JsonPrimitive value) {
            try { return Enum.valueOf(type, value.getAsString()); }
            catch (IllegalArgumentException ignored) { }
        }
        return null;
    }

    private enum Horizontal { LEFT, CENTER, RIGHT }
    private enum Vertical { TOP, CENTER, CENTER_TOP, BOTTOM, EFFECTS }

    List<Option> options(Element element) {
        if (element == clock.element) return clock.options;
        if (element == watermark.element) return watermark.options;
        if (element == array.element) return array.options;
        if (element == ghosts.element) return ghosts.options;
        if (element == chat) return List.of(chatWidth, chatHeight, chatHistory, smoothChat);
        if (element == tab) return List.of(tabToggle, smoothTab);
        if (element == containers.element) return containers.options();
        if (element == radar.element) return radar.options();
        if (element == island.element) return island.options();
        if (element == music.element) return music.options();
        var choices = extras.options(element);
        if (!choices.isEmpty()) return choices;
        choices = dashboard.options(element);
        return choices.isEmpty() ? instruments.options(element) : choices;
    }

    public Element scoreboard() { return extras.scoreboard; }
    public void drawScoreboard(GuiGraphicsExtractor graphics, Minecraft client, net.minecraft.world.scores.Objective objective) {
        extras.drawScoreboard(graphics, client, objective);
    }
    public void recordAttack(Minecraft client, net.minecraft.world.entity.player.Player target) { extras.attack(client, target); }
    public void gameMessage(Minecraft client, net.minecraft.network.chat.Component text) { dashboard.message(client, text); }
    public void bookmark() { dashboard.bookmark(); }
    public void profile(String name) { dashboard.profile(name); }
    public boolean recentTarget(net.minecraft.world.entity.player.Player player) { return extras.recent(player); }
    public void notifyToggle(String module, boolean enabled) { extras.toggled(module, enabled, island.notifications()); }
    public void notice(String id, String title, String detail) { extras.notice(id, title, detail, island.notifications()); }
    public boolean islandTab() { return island.tab(); }
    public void stopMedia(Minecraft client) { music.stop(client); }

    private final float[] speedHistory = new float[50];
    private int speedCursor;
    private net.minecraft.client.multiplayer.ClientLevel world;
    private net.minecraft.world.phys.Vec3 lastPosition;

    public void tick(Minecraft client) {
        dashboard.tick(client);
        extras.tick(client, dashboard);
        radar.tick(client);
        instruments.tick(client);
        music.tick(client);
        if (client.level != world) {
            world = client.level;
            lastPosition = null;
            java.util.Arrays.fill(speedHistory, 0);
        }
        if (client.player == null) return;
        if (client.player.tickCount % 20 == 0) clock.updateBounds();
        var position = client.player.position();
        float speed = lastPosition == null ? 0
                : (float)Math.min(40, position.subtract(lastPosition).horizontalDistance() * 20);
        speedHistory[speedCursor] = speed;
        speedCursor = (speedCursor + 1) % speedHistory.length;
        lastPosition = position;
    }

    void updateBounds() {
        chat.width = chatWidth.number();
        chat.height = chatHeight.number();
        extras.updateBounds();
        dashboard.updateBounds();
        instruments.updateBounds();
        clock.updateBounds();
        ghosts.updateBounds();
    }

    private static int integer(String value, int fallback) {
        if (value == null) return fallback;
        try { return Math.clamp(Integer.parseInt(value), -2, 16384); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    public static final class Element {
        final String name;
        final Option shown, style, scale;
        private int width, height;
        private int x, y;
        private Horizontal horizontal;
        private Vertical vertical;

        Element(String name, int x, int y, int width, int height, boolean shown) {
            this(name, x, y, width, height, shown, "Lavalamp", "Lavalamp", "Vibe", "LiquidGlass", "Skeet", "None");
        }

        Element(String name, int x, int y, int width, int height, boolean shown, String initial, String... themes) {
            this(name, x, y, width, height, shown, Option.choice("Theme", initial, themes));
        }

        Element(String name, int x, int y, int width, int height, boolean shown, Option style) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.shown = Option.toggle("Visible", shown);
            this.style = style;
            scale = Option.number("Scale", 100, 50, 250, 5);
        }

        String key() { return "hud." + name.toLowerCase(Locale.ROOT).replace(' ', '_'); }
        String legacyId() { return name.toLowerCase(Locale.ROOT).replace(" ", ""); }

        private void loadLegacyLayout(JsonObject data) {
            if (data.get("x") instanceof JsonPrimitive pos) x = integer(pos.getAsString(), x);
            if (data.get("y") instanceof JsonPrimitive pos) y = integer(pos.getAsString(), y);
            if (data.get("theme") instanceof JsonPrimitive theme) style.set(theme.getAsString());
            if (data.get("scale") instanceof JsonPrimitive value) {
                try { scale.set(Integer.toString(Math.round(value.getAsFloat() * 100))); }
                catch (NumberFormatException ignored) { }
            }
            boolean centered = flag(data, "centred");
            boolean centeredY = flag(data, "verticallyCentred");
            boolean right = flag(data, "rightAnchored");
            String id = legacyId();
            horizontal = centered || id.equals("customhotbar") || id.equals("customhealth")
                    || id.equals("customtab") || id.equals("dynamicisland") ? Horizontal.CENTER
                    : right ? Horizontal.RIGHT : Horizontal.LEFT;
            vertical = switch (id) {
                case "effects" -> Vertical.EFFECTS;
                case "customchat", "customhotbar", "customhealth", "ghosts", "armor", "inventory", "notifications", "music" ->
                        centeredY ? Vertical.CENTER : centered ? Vertical.CENTER_TOP : Vertical.BOTTOM;
                default -> centeredY ? Vertical.CENTER : centered ? Vertical.CENTER_TOP : Vertical.TOP;
            };
        }

        private static boolean flag(JsonObject data, String key) {
            return data.get(key) instanceof JsonPrimitive value && value.getAsBoolean();
        }

        public boolean enabled() { return shown.on(); }
        public String theme() { return style.value(); }
        public float scale() { return scale.number() / 100f; }
        boolean rightAnchored() { return horizontal == null ? x == -2 : horizontal == Horizontal.RIGHT; }
        int baseWidth() { return width; }
        int baseHeight() { return height; }
        int width() { return Math.round(width * scale()); }
        int height() { return Math.round(height * scale()); }
        void setSize(int width, int height) { this.width = width; this.height = height; }
        public int x(int viewport) { return x(viewport, width); }
        int x(int viewport, int baseWidth) {
            int limit = Math.max(0, viewport - Math.round(baseWidth * scale()));
            if (horizontal != null) return Math.clamp(switch (horizontal) {
                case LEFT -> x;
                case CENTER -> limit / 2 + x;
                case RIGHT -> limit - x;
            }, 0, limit);
            return Math.clamp(x == -2 ? limit - 8 : x < 0 ? limit / 2 : x, 0, limit);
        }
        public int y(int viewport) { return y(viewport, height); }
        int y(int viewport, int baseHeight) {
            int margin = switch (name) {
                case "Custom Chat" -> 48;
                case "Custom Health" -> 29;
                case "Notifications" -> 46;
                case "Armor" -> 9;
                case "Inventory" -> 46;
                case "Ghosts" -> 142;
                default -> 0;
            };
            int limit = Math.max(0, viewport - Math.round(baseHeight * scale()));
            if (vertical != null) return Math.clamp(switch (vertical) {
                case TOP -> y;
                case CENTER -> limit / 2 + y;
                case CENTER_TOP -> viewport / 2 + y;
                case BOTTOM -> limit - y;
                case EFFECTS -> y > viewport / 2 ? y - Math.round(baseHeight * scale()) : y;
            }, 0, limit);
            return Math.clamp(y == -2 ? limit / 2 : y < 0 ? limit - margin : y, 0, limit);
        }
        public boolean bottomAnchored() { return vertical == null ? y < 0 : vertical == Vertical.BOTTOM; }

        void moveTo(int x, int y, int width, int height) {
            this.x = Math.clamp(x, 0, Math.max(0, width - width()));
            this.y = Math.clamp(y, 0, Math.max(0, height - height()));
            horizontal = null;
            vertical = null;
        }

        void draw(GuiGraphicsExtractor graphics, int left, int top, boolean preview, float viewportScale) {
            Minecraft client = Minecraft.getInstance();
            var pose = graphics.pose().pushMatrix();
            pose.translate(left, top).scale(scale() * viewportScale);
            try {
                switch (name) {
                    case "Watermark" -> VibeFabric.HUD.watermark.draw(graphics, client.font);
                    case "Coordinates" -> {
                        var pos = client.player == null ? null : client.player.blockPosition();
                        single(graphics, client, pos == null ? "X 124   Y 70   Z −32"
                                : "X " + pos.getX() + "   Y " + pos.getY() + "   Z " + pos.getZ());
                    }
                    case "Clock" -> VibeFabric.HUD.clock.draw(graphics, client.font);
                    case "Ghosts" -> VibeFabric.HUD.ghosts.draw(graphics);
                    case "Array List" -> VibeFabric.HUD.array.draw(graphics);
                    case "Keystrokes" -> keys(graphics, client);
                    case "Effects" -> effects(graphics, client, preview);
                    case "Armor" -> armor(graphics, client, preview);
                    case "Inventory" -> inventory(graphics, client, preview);
                    case "Block Counter" -> blocks(graphics, client, preview);
                    case "Motion Graph" -> speed(graphics, client, preview);
                    case "Dynamic Island" -> VibeFabric.HUD.island.draw(graphics, client, VibeFabric.HUD.extras, VibeFabric.HUD, preview);
                    case "Music" -> VibeFabric.HUD.music.draw(graphics, client, preview);
                    case "Radar" -> VibeFabric.HUD.radar.draw(graphics, client, preview);
                    case "Kill Feed", "Session Timeline", "Session Info", "Stalker" -> VibeFabric.HUD.dashboard.draw(graphics, client, this, preview);
                    case "Custom GUIs" -> VibeFabric.HUD.containers.preview(graphics, client);
                    case "Custom Chat", "Custom Hotbar", "Custom Health", "Custom Tab" -> HudOverlays.preview(graphics, client, this);
                    default -> {
                        if (!VibeFabric.HUD.instruments.draw(graphics, client, this, preview))
                            VibeFabric.HUD.extras.render(graphics, client, this, preview);
                    }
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
            HudTypography.fit(graphics, message, 5, 5, width - 10, Glass.TEXT);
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
            HudTypography.center(g, label, x, y, w, 17, Glass.TEXT);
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
            int timer = HudTypography.width(duration);
            HudTypography.fit(graphics, name, 5, y + 4, width - timer - 14, 0xff000000 | color);
            HudTypography.draw(graphics, duration, width - timer - 5, y + 4, Glass.TEXT);
        }

        private void inventory(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
            panel(graphics, 0, 0, width, height);
            if (client.player == null) return;
            var inventory = client.player.getInventory();
            for (int i = 9; i < 36; i++) {
                int x = 3 + (i - 9) % 9 * 20, y = 3 + (i - 9) / 9 * 20;
                var stack = inventory.getItem(i);
                if (stack.isEmpty()) continue;
                graphics.item(stack, x, y);
                graphics.itemDecorations(client.font, stack, x, y);
            }
        }

        private void blocks(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
            int count = 0;
            net.minecraft.world.item.ItemStack sample = net.minecraft.world.item.ItemStack.EMPTY;
            if (client.player != null) {
                var inventory = client.player.getInventory();
                for (int i = 0; i < 9; i++) {
                    var stack = inventory.getItem(i);
                    if (stack.getItem() instanceof net.minecraft.world.item.BlockItem) {
                        if (sample.isEmpty() || i == inventory.getSelectedSlot()) sample = stack;
                        count += stack.getCount();
                    }
                }
            }
            if (preview && count == 0) count = 64;
            panel(graphics, 0, 0, width, height);
            if (!sample.isEmpty()) graphics.item(sample, 5, 3);
            int color = count < 10 ? 0xffff7e84 : count < 24 ? 0xffffd681 : Glass.TEXT;
            HudTypography.draw(graphics, count + " blocks", sample.isEmpty() ? 6 : 25, 7, color);
        }

        private void speed(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
            panel(graphics, 0, 0, width, height);
            HudLayout layout = VibeFabric.HUD;
            float latest = layout.speedHistory[Math.floorMod(layout.speedCursor - 1, layout.speedHistory.length)];
            HudTypography.draw(graphics, String.format(Locale.ROOT, "%.1f blocks/s", preview && latest == 0 ? 5.6 : latest),
                    5, 4, Glass.TEXT);
            int accent = style.value().equals("None") ? Glass.TEXT : Glass.activeAccent(Glass.Theme.from(style.value()));
            for (int i = 0; i < layout.speedHistory.length; i++) {
                float value = layout.speedHistory[(layout.speedCursor + i) % layout.speedHistory.length];
                if (preview && value == 0) value = 2 + (float)(5 * Math.abs(Math.sin(i * .11)));
                int bar = Math.round(Math.min(12f, value) / 12 * 23);
                if (bar > 0) graphics.fill(6 + i * 2, 38 - bar, 7 + i * 2, 38, accent);
            }
        }

        private void armor(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
            if (client.player == null && !preview) return;
            panel(graphics, 0, 0, width, height);
            if (client.level == null) return;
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
