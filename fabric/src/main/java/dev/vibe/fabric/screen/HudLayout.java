package dev.vibe.fabric.screen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.vibe.fabric.ClientSettings;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.OverlaySettings;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.Properties;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class HudLayout {
    final OverlaySettings.Chat chatStyle = new OverlaySettings.Chat(setting -> setting);
    private final List<Option> chatOptions = chatStyle.all.stream().map(Option::legacy).toList();
    final Option chatWidth = chatOptions.stream().filter(option -> option.label().equals("Chat Width")).findFirst().orElseThrow();
    final Option chatHeight = chatOptions.stream().filter(option -> option.label().equals("Chat Height")).findFirst().orElseThrow();
    public final Element chat = new Element("Custom Chat", 4, -1, 320, 150, false,
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii", "Transparent");
    final HudHotbar customHotbar = new HudHotbar();
    public final Element hotbar = customHotbar.element;
    final HudHealth customHealth = new HudHealth();
    public final Element health = customHealth.element;
    final HudTab customTab = new HudTab();
    public final Element tab = customTab.element;
    private final HudExtras extras = new HudExtras();
    final HudRadar radar = new HudRadar();
    final HudSession dashboard = new HudSession();
    final HudInstruments instruments = new HudInstruments();
    final HudMusic music;
    final HudClock clock = new HudClock();
    final HudWatermark watermark = new HudWatermark();
    final HudArrayList array = new HudArrayList();
    final HudVoice voice = new HudVoice();
    final HudGhosts ghosts = new HudGhosts();
    final HudIsland island = new HudIsland();
    final HudEffects effects = new HudEffects();
    final HudKeystrokes keystrokes = new HudKeystrokes();
    final HudBlockCounter blockCounter = new HudBlockCounter();
    final HudItemCounter itemCounter = new HudItemCounter();
    private final Element coordinates = new Element("Coordinates", 9, 42, 128, 24, true);
    private final Element armor = new Element("Armor", -2, -1, 82, 28, false);
    private final Option coordinatesOutline = Option.toggle("Coordinates Outline", true);
    private final Option armorDisplay = Option.choice("Armor Display", "Horizontal", "Horizontal", "Vertical");
    final ThemedContainers containers = new ThemedContainers();
    // Same picker order as the 1.8.9 HudManager.
    public final List<Element> elements;
    final HudGeneral general;

    public HudLayout() { this(null); }

    public HudLayout(dev.vibe.fabric.module.ClientModules modules) {
        music = new HudMusic(modules);
        elements = new java.util.concurrent.CopyOnWriteArrayList<>(List.of(
            watermark.element,
            array.element,
            coordinates,
            extras.scoreboard,
            clock.element,
            dashboard.session,
            new Element("Motion Graph", 9, 120, 196, 64, false),
            dashboard.stalker,
            armor,
            new Element("Inventory", 9, -1, 172, 64, false),
            extras.health, extras.cps, extras.cpsGraph, extras.target, extras.notifications, music.element,
            ghosts.element,
            chat, hotbar, health, tab,
            blockCounter.element, itemCounter.element,
            instruments.bar, island.element,
            effects.element,
            containers.element, keystrokes.element,
            radar.element, extras.network, extras.moneyGraph, dashboard.killFeed, dashboard.timeline,
            instruments.candle, instruments.bindList, instruments.countdown, voice.element
        ));
        array.element.position(9, 9, Horizontal.RIGHT, Vertical.TOP);
        music.element.position(12, 88, Horizontal.RIGHT, Vertical.BOTTOM);
        ghosts.element.position(12, 142, Horizontal.LEFT, Vertical.BOTTOM);
        chat.position(4, 48, Horizontal.LEFT, Vertical.BOTTOM);
        voice.element.position(9, 100, Horizontal.LEFT, Vertical.TOP);
        tab.position(0, 12, Horizontal.CENTER, Vertical.TOP);
        island.element.position(0, 8, Horizontal.CENTER, Vertical.TOP);
        extras.scoreboard.position(9, 0, Horizontal.RIGHT, Vertical.CENTER);
        extras.target.position(30, 68, Horizontal.CENTER, Vertical.CENTER_TOP);
        extras.notifications.position(12, 48, Horizontal.RIGHT, Vertical.BOTTOM);
        extras.health.position(0, 18, Horizontal.CENTER, Vertical.CENTER_TOP);
        extras.cps.position(0, 36, Horizontal.CENTER, Vertical.CENTER_TOP);
        extras.cpsGraph.position(9, 190, Horizontal.RIGHT, Vertical.TOP);
        instruments.bar.position(0, 20, Horizontal.CENTER, Vertical.CENTER_TOP);
        instruments.candle.position(12, 190, Horizontal.RIGHT, Vertical.TOP);
        instruments.countdown.position(12, 110, Horizontal.RIGHT, Vertical.TOP);
        dashboard.killFeed.position(12, 65, Horizontal.RIGHT, Vertical.TOP);
        dashboard.timeline.position(12, 60, Horizontal.LEFT, Vertical.BOTTOM);
        hotbar.position(0, 5, Horizontal.CENTER, Vertical.BOTTOM);
        health.position(0, 55, Horizontal.CENTER, Vertical.BOTTOM);
        effects.element.position(9, 60, Horizontal.RIGHT, Vertical.EFFECTS);
        armor.position(9, 9, Horizontal.RIGHT, Vertical.BOTTOM);
        general = new HudGeneral(elements, this::options);
        updateBounds();
    }

    /** Adds the element of an extension. Its saved place is kept while the extension is missing. */
    public void register(HudAddon addon) {
        if (elements.stream().anyMatch(element -> element.key().equals(addon.element.key())))
            throw new IllegalArgumentException("HUD element already registered: " + addon.element.name);
        addon.element.addon = addon;
        elements.add(addon.element);
        general.add(addon.element, this::options);
    }

    public void unregister(HudAddon addon) { elements.remove(addon.element); }

    public void render(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.screen() instanceof HudEditor) return;
        music.drawSpectrum(graphics);
        if (watermark.element.enabled()) watermark.measure(client, graphics.guiWidth(), false);
        if (array.element.enabled()) array.measure(client.font, graphics.guiWidth(), graphics.guiHeight(), false);
        if (effects.element.enabled()) effects.measure(client, graphics.guiHeight(), false);
        if (keystrokes.element.enabled()) keystrokes.measure();
        if (blockCounter.element.enabled()) blockCounter.measure(client, false);
        if (island.element.enabled()) measureIsland(client, graphics.guiWidth(), graphics.guiHeight(), false);
        measureBasics(client, graphics.guiWidth(), graphics.guiHeight(), false);
        for (Element element : elements) {
            if (!element.enabled() || element == chat || element == hotbar || element == health || element == tab
                    || element == extras.scoreboard || element == containers.element) continue;
            if (element == extras.target && island.target() || element == extras.notifications && island.notifications()) continue;
            if (element == instruments.bar && instruments.progressOnChest(client)) continue;
            if (element.addon != null && !element.addon.hasContent(client)) continue;
            if (client.gui.screen() != null && element.addon != null && element.addon.drawsOverScreens()) continue;
            element.draw(graphics, element.x(graphics.guiWidth()), element.y(graphics.guiHeight()), false, 1);
        }
    }

    public void drawOverScreen(GuiGraphicsExtractor graphics, Minecraft client) {
        if (client.player == null || client.gameRenderer.gameRenderState().guiRenderState.isHudHidden
                || client.gui.screen() instanceof HudEditor) return;
        for (Element element : elements) {
            if (element.addon == null || !element.addon.drawsOverScreens() || !element.enabled()
                    || !element.addon.hasContent(client)) continue;
            element.addon.measure(client, false);
            graphics.nextStratum();
            element.draw(graphics, element.x(graphics.guiWidth()), element.y(graphics.guiHeight()), false, 1);
        }
    }

    /** The chest UI is above the world HUD. Render its active progress stack at the configured HUD position. */
    public void drawChestProgress(GuiGraphicsExtractor graphics, Minecraft client) {
        if (!instruments.progressOnChest(client)) return;
        instruments.measureProgress(client);
        var bar = instruments.bar;
        graphics.nextStratum();
        bar.draw(graphics, bar.x(graphics.guiWidth()), bar.y(graphics.guiHeight()), false, 1);
    }

    /** Legacy's separate crosshair counter is replaced by the configurable HUD counter when enabled. */
    public void drawScaffoldCount(GuiGraphicsExtractor graphics, net.minecraft.world.item.ItemStack stack, int count, int filled) {
        if (blockCounter.element.enabled() || Minecraft.getInstance().gui.screen() instanceof HudEditor) return;
        var client = Minecraft.getInstance();
        int x = graphics.guiWidth() / 2 - 77, y = graphics.guiHeight() / 2 + 13;
        Glass.round(graphics, x, y, 154, 30, 8, 0xb4141414);
        int base = -1;
        if (stack.getItem() instanceof net.minecraft.world.item.BlockItem item) {
            graphics.item(stack, x + 8, y + 7);
            int color = item.getBlock().defaultBlockState().getMapColor(client.level, client.player.blockPosition()).col;
            base = new java.awt.Color(color).brighter().getRGB();
        }
        HudPrimitives.roundedGradient(graphics, x + 35, y + 14, 85, 3, 1, 0x961e1e1e, 0x961e1e1e);
        if (filled > 0) {
            int half = Math.max(1, filled / 2);
            graphics.fill(x + 35, y + 14, x + 35 + half, y + 17, ClickThemeDesign.mix(0xff000000, base, .573f));
            graphics.fill(x + 35 + half, y + 14, x + 35 + filled, y + 17, base);
        }
        String amount = Integer.toString(count);
        String label = dev.vibe.language.LanguageManager.translate(count == 1 ? "Block" : "Blocks");
        graphics.text(client.font, amount, x + 146 - client.font.width(amount), y + 6, -1, true);
        graphics.pose().pushMatrix().translate(x + 146, y + 19).scale(.75f);
        try { graphics.text(client.font, label, -client.font.width(label), 0, 0xff9a9a9a, true); }
        finally { graphics.pose().popMatrix(); }
    }

    public void load(Properties data) {
        general.reset();
        for (Option option : general.options)
            option.set(data.getProperty(HudGeneral.KEY + "." + option.label(), option.value()));
        for (Element element : elements) {
            String key = element.key();
            for (Option follow : List.of(element.generalSize, element.generalStyle))
                follow.set(data.getProperty(key + "." + follow.label(), "On"));
            if (data.containsKey(key + ".x") || data.containsKey(key + ".horizontalAnchor"))
                element.horizontal = propertyAnchor(Horizontal.class, data.getProperty(key + ".horizontalAnchor"));
            if (data.containsKey(key + ".y") || data.containsKey(key + ".verticalAnchor"))
                element.vertical = propertyAnchor(Vertical.class, data.getProperty(key + ".verticalAnchor"));
            element.shown.set(data.getProperty(key + ".shown", element.shown.value()));
            readTheme(element, data.getProperty(key + ".theme", element.style.value()));
            element.scale.set(data.getProperty(key + ".scale", element.scale.value()));
            element.x = offset(data.getProperty(key + ".x"), element.x, element.horizontal != null);
            element.y = offset(data.getProperty(key + ".y"), element.y, element.vertical != null);
            JsonObject saved = new JsonObject();
            for (String name : data.stringPropertyNames()) {
                if (name.startsWith(key + ".")) saved.addProperty(name.substring(key.length() + 1), data.getProperty(name));
            }
            readOptions(element, saved, saved.has("theme"));
        }
        general.loaded();
        updateBounds();
    }

    public void save(Properties data) {
        for (Option option : general.options) data.setProperty(HudGeneral.KEY + "." + option.label(), option.value());
        for (Element element : elements) {
            String key = element.key();
            for (Option follow : List.of(element.generalSize, element.generalStyle)) data.setProperty(key + "." + follow.label(), follow.value());
            data.setProperty(key + ".shown", element.enabled() ? "On" : "Off");
            data.setProperty(key + ".theme", element.style.value());
            data.setProperty(key + ".scale", element.scale.value());
            data.setProperty(key + ".x", Integer.toString(element.x));
            data.setProperty(key + ".y", Integer.toString(element.y));
            data.setProperty(key + ".horizontalAnchor", element.horizontal == null ? "" : element.horizontal.name());
            data.setProperty(key + ".verticalAnchor", element.vertical == null ? "" : element.vertical.name());
            for (Option option : options(element)) {
                if (option == element.style || timelineAction(option)) data.remove(key + "." + option.label());
                else data.setProperty(key + "." + option.label(), option.value());
            }
        }
    }

    public JsonObject toJson() {
        return toJson(null);
    }

    public List<Option> musicOverlayOptions() { return music.overlayOptions(); }

    /** Changes with everything that toJson writes. */
    public long stamp() {
        long stamp = 1;
        for (Option option : general.options) stamp = stamp * 31 + option.stamp();
        for (Element element : elements) {
            stamp = stamp * 31 + (element.enabled() ? 1 : 0);
            for (Option option : List.of(element.generalSize, element.generalStyle, element.style, element.scale))
                stamp = stamp * 31 + option.stamp();
            stamp = (stamp * 31 + element.x) * 31 + element.y;
            stamp = (stamp * 31 + (element.horizontal == null ? 0 : element.horizontal.ordinal() + 1)) * 31
                    + (element.vertical == null ? 0 : element.vertical.ordinal() + 1);
            for (Option option : options(element)) stamp = stamp * 31 + option.stamp();
        }
        return stamp;
    }

    public JsonObject toJson(JsonObject previous) {
        var root = previous == null ? new JsonObject() : previous.deepCopy();
        var shared = new JsonObject();
        for (Option option : general.options) shared.addProperty(option.label(), option.value());
        root.add(HudGeneral.KEY, shared);
        for (Element element : elements) {
            var item = root.get(element.key()) instanceof JsonObject existing ? existing : new JsonObject();
            item.addProperty("shown", element.enabled());
            for (Option follow : List.of(element.generalSize, element.generalStyle)) item.addProperty(follow.label(), follow.value());
            item.addProperty("theme", element.style.value());
            item.addProperty("scale", element.scale.value());
            item.addProperty("x", element.x);
            item.addProperty("y", element.y);
            item.remove("horizontalAnchor");
            item.remove("verticalAnchor");
            if (element.horizontal != null) item.addProperty("horizontalAnchor", element.horizontal.name());
            if (element.vertical != null) item.addProperty("verticalAnchor", element.vertical.name());
            var opts = item.get("options") instanceof JsonObject existing ? existing : new JsonObject();
            for (Option option : options(element)) {
                if (option == element.style || timelineAction(option)) opts.remove(option.label());
                else opts.addProperty(option.label(), option.value());
            }
            if (opts.isEmpty()) item.remove("options");
            else item.add("options", opts);
            root.add(element.key(), item);
        }
        return root;
    }

    public void fromJson(JsonObject root) {
        if (root == null) return;
        general.reset();
        if (root.get(HudGeneral.KEY) instanceof JsonObject shared)
            for (Option option : general.options) ClientSettings.readOption(option, shared.get(option.label()));
        for (Element element : elements) {
            var entry = root.get(element.key());
            if (!(entry instanceof JsonObject item)) {
                var legacy = root.get(element.legacyId());
                if (element == music.element && legacy == null) legacy = root.get("Music");
                if (legacy instanceof JsonObject layout) element.loadLegacyLayout(layout);
                continue;
            }
            for (Option follow : List.of(element.generalSize, element.generalStyle)) {
                follow.set("On");
                ClientSettings.readOption(follow, item.get(follow.label()));
            }
            if (element == radar.element && !item.has("horizontalAnchor") && !item.has("verticalAnchor")
                    && item.get("x") instanceof JsonPrimitive x && "-2".equals(x.getAsString())
                    && item.get("y") instanceof JsonPrimitive y && "72".equals(y.getAsString())) {
                // This was an automatic right-edge sentinel. Dragged positions have non-negative coordinates.
                item = item.deepCopy();
                item.addProperty("x", 12);
                item.addProperty("y", 60);
            }
            if (item.has("x") || item.has("horizontalAnchor")) element.horizontal = anchor(Horizontal.class, item, "horizontalAnchor");
            if (item.has("y") || item.has("verticalAnchor")) element.vertical = anchor(Vertical.class, item, "verticalAnchor");
            if (item.has("shown") && item.get("shown").isJsonPrimitive()) {
                var prim = item.getAsJsonPrimitive("shown");
                element.shown.set(prim.isBoolean() ? (prim.getAsBoolean() ? "On" : "Off") : prim.getAsString());
            }
            if (item.has("theme") && item.get("theme").isJsonPrimitive()) {
                readTheme(element, item.get("theme").getAsString());
            }
            if (item.has("scale") && item.get("scale").isJsonPrimitive()) element.scale.set(item.get("scale").getAsString());
            if (item.has("x") && item.get("x").isJsonPrimitive()) element.x = offset(item.get("x").getAsString(), element.x, element.horizontal != null);
            if (item.has("y") && item.get("y").isJsonPrimitive()) element.y = offset(item.get("y").getAsString(), element.y, element.vertical != null);
            if (item.has("options") && item.get("options").isJsonObject()) {
                readOptions(element, item.getAsJsonObject("options"), item.has("theme"));
            }
        }
        general.loaded();
        updateBounds();
    }

    private void readTheme(Element element, String theme) {
        element.style.set((element == chat || element == tab || element == radar.element || element == instruments.candle)
                && theme.equals("None") ? "Transparent" : theme);
    }

    private void readOptions(Element element, JsonObject settings, boolean explicitTheme) {
        if (element == containers.element && !settings.has("Custom GUIs Screens")) settings = migrateContainerOptions(settings);
        if (element == island.element && !settings.has("Dynamic Island Views") && settings.has("Tab")) {
            var old = settings;
            settings = old.deepCopy();
            var views = new com.google.gson.JsonArray();
            if (wasEnabled(old, "Tab")) views.add("Tab");
            if (wasEnabled(old, "Notifications")) views.add("Notification");
            if (wasEnabled(old, "Target HUD")) views.add("TargetHud");
            settings.add("Dynamic Island Views", views);
            settings.add("Dynamic Island Logo", old.get("Show logo"));
            settings.add("Dynamic Island Animation", old.get("Animate"));
            if (old.get("Preview") instanceof JsonPrimitive preview)
                settings.addProperty("Dynamic Island Editor Preview", preview.getAsString().equals("Target HUD") ? "TargetHud" : preview.getAsString());
        }
        for (Option option : options(element)) {
            if (timelineAction(option) || explicitTheme && option == element.style) continue;
            var value = settings.get(option.label());
            if (value == null && (element == extras.target || element == extras.notifications))
                value = previousCardValue(settings, option.label());
            if (value == null && element == chat) value = settings.get(oldChatKey(option));
            if (value == null && element == tab && option.label().equals("Tab Toggle With Key")) value = settings.get("Toggle with Tab");
            if (value == null) value = previousDashboardValue(settings, option.label());
            ClientSettings.readOption(option, value);
        }
    }

    private static JsonElement previousDashboardValue(JsonObject settings, String label) {
        return switch (label) {
            case "Radar View" -> settings.get("Mode");
            case "Radar Range" -> settings.get("Range");
            case "Radar Rotate" -> settings.get("Rotate with camera");
            case "Radar Sweep" -> settings.get("Search sweep");
            case "Radar Markers" -> settings.get("Markers");
            case "Kill Feed Rows", "Session Timeline Rows" -> settings.get("Rows");
            case "Kill Feed Lifetime" -> settings.get("Lifetime seconds");
            case "Kill Feed Avatars" -> settings.get("Player faces");
            case "Kill Feed Weapon Icons" -> settings.get("Weapon icon");
            case "Match Countdowns Rows" -> settings.get("Maximum timers");
            case "Candle Flame Motion" -> {
                if (!(settings.get("Camera response") instanceof JsonPrimitive amount)) yield null;
                try { yield new JsonPrimitive(amount.getAsDouble() / 100); }
                catch (NumberFormatException ignored) { yield null; }
            }
            case "Candle Flame Color" -> {
                if (!(settings.get("Flame") instanceof JsonPrimitive color)) yield null;
                yield new JsonPrimitive(switch (color.getAsString()) {
                    case "Mint" -> 0xff69eeab;
                    case "Lavender" -> 0xffba95fe;
                    case "Ember" -> 0xffff754d;
                    default -> 0xffffad49;
                });
            }
            case "Bar Width" -> settings.get("Width");
            case "Bar Height" -> settings.get("Height");
            case "Bar Corner Rounding" -> settings.get("Rounding");
            case "Bar Color Mode" -> settings.get("Color");
            case "Bar BedAura Percentage", "Bar ChestStealer Percentage" -> settings.get("Show percentage");
            case "Bar Outline" -> settings.get("Outline");
            case "Bar Glow" -> settings.get("Glow");
            default -> null;
        };
    }

    private static boolean timelineAction(Option option) {
        return option.label().equals("Session Timeline Add Bookmark") || option.label().equals("Session Timeline Open History");
    }

    private static JsonElement previousCardValue(JsonObject settings, String label) {
        return switch (label) {
            case "Target HUD Keep Visible" -> settings.get("Linger seconds");
            case "Target HUD Max Targets" -> settings.get("Target count");
            case "Target HUD Width", "Notifications Width" -> settings.get("Card width");
            case "Target HUD Smooth Health" -> settings.get("Smooth health");
            case "Target HUD Ping" -> settings.get("Show ping");
            case "Target HUD Absorption" -> settings.get("Show absorption");
            case "Target HUD Original Theme Colours" -> settings.get("Original theme colors");
            case "Target HUD ThunderHack Image" -> settings.get("ThunderHack image");
            case "Target HUD Health Display" -> settings.has("Health percent")
                    ? new JsonPrimitive(wasEnabled(settings, "Health percent") ? "Percent" : "HP") : null;
            case "Target HUD Damage Tint" -> settings.get("Damage tint");
            case "Notifications Duration" -> {
                if (!(settings.get("Duration ms") instanceof JsonPrimitive ms)) yield null;
                try { yield new JsonPrimitive(ms.getAsDouble() / 1000); }
                catch (NumberFormatException ignored) { yield null; }
            }
            case "Notifications Maximum" -> settings.get("Maximum cards");
            case "Notifications Height" -> settings.get("Card height");
            case "Notifications Gap" -> settings.get("Gap");
            case "Notifications Animation" -> settings.get("Animate cards");
            case "Notifications Icons" -> settings.get("Show icons");
            case "Notifications Status" -> settings.get("Show status");
            case "Notifications Progress" -> settings.get("Progress bar");
            default -> null;
        };
    }

    private static JsonObject migrateContainerOptions(JsonObject old) {
        var adapted = old.deepCopy();
        if (old.has("Slot outline")) adapted.add("Custom GUIs Slot Outlines", old.get("Slot outline"));
        if (old.get("Slot opacity") instanceof JsonPrimitive opacity) {
            try { adapted.addProperty("Custom GUIs Slot Background", Math.round(Math.clamp(opacity.getAsInt(), 0, 100) * 2.55f) << 24 | 0x0a131a); }
            catch (NumberFormatException ignored) { }
        }
        if (!old.has("Inventory")) return adapted;
        var screens = new com.google.gson.JsonArray();
        if (wasEnabled(old, "Inventory")) screens.add("Inventory");
        if (wasEnabled(old, "Chests and shulkers")) screens.add("Chests");
        if (wasEnabled(old, "Hoppers and dispensers")) for (String name : List.of("Hoppers", "Dispensers")) screens.add(name);
        if (wasEnabled(old, "Workstations"))
            for (String name : List.of("Crafting", "Furnaces", "Brewing", "Anvils", "Enchanting")) screens.add(name);
        if (wasEnabled(old, "Other containers")) for (String name : List.of("Trading", "Beacons")) screens.add(name);
        adapted.add("Custom GUIs Screens", screens);
        return adapted;
    }

    private static boolean wasEnabled(JsonObject settings, String key) {
        if (!(settings.get(key) instanceof JsonPrimitive value)) return true;
        return value.isBoolean() ? value.getAsBoolean() : value.getAsString().equalsIgnoreCase("On");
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
            if (element == ghosts.element) ClientSettings.readOption(element.style, settings.get("Ghosts Mode"));
            if (element.style.label().equals("Theme") && settings.get("Mode") instanceof JsonPrimitive mode
                    && element.style.choices().contains(mode.getAsString())
                    && !(savedLayout instanceof JsonObject legacy && legacy.get(element.legacyId()) instanceof JsonObject entry && entry.has("theme")))
                element.style.set(mode.getAsString());
            if (visible != null && visible.isJsonArray() && !element.legacyId().equals("music")) {
                element.shown.set(selected.contains(element.legacyId()) ? "On" : "Off");
            }
            for (Option option : options(element)) if (!timelineAction(option)) ClientSettings.readOption(option, settings.get(option.label()));
        }
        general.loaded();
        updateBounds();
    }

    private static <T extends Enum<T>> T anchor(Class<T> type, JsonObject data, String key) {
        return data.get(key) instanceof JsonPrimitive value ? propertyAnchor(type, value.getAsString()) : null;
    }

    private static <T extends Enum<T>> T propertyAnchor(Class<T> type, String value) {
        if (value == null || value.isEmpty()) return null;
        try { return Enum.valueOf(type, value); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    private enum Horizontal { LEFT, CENTER, RIGHT }
    private enum Vertical { TOP, CENTER, CENTER_TOP, BOTTOM, EFFECTS }

    // Shared controls belong to their module. The inspector only borrows them for editing.
    /** Shared by every element, so the glass controls live here instead of in each element. */
    List<Option> generalOptions(dev.vibe.fabric.module.ClientModules client) {
        var choices = new ArrayList<>(general.options);
        choices.addAll(List.of(client.glassBlur, client.glassBlurStrength, client.glassRefraction, client.glassOpacity, client.glassTint));
        return choices.stream().filter(Option::visible).toList();
    }

    // The live preview has dedicated cards for scale and theme and edits individual values directly.
    List<Option> previewOptions(Element element, dev.vibe.fabric.module.ClientModules client) {
        var choices = new ArrayList<>(element == music.element ? music.options() : options(element));
        if (element != instruments.bar && ("LiquidGlass".equals(element.theme()) || "Lavalamp".equals(element.theme()))) {
            choices.addAll(List.of(client.glassBlur, client.glassBlurStrength, client.glassRefraction,
                    client.glassOpacity, client.glassTint));
        }
        return choices.stream().filter(option -> option != element.style && option.visible()).toList();
    }

    /** General switches first, each followed by the element's own values while it is off. */
    List<Option> inspectorOptions(Element element) {
        var choices = new ArrayList<Option>();
        var own = new ArrayList<>(element == music.element ? music.options() : options(element));
        own.remove(element.style);
        if (element != containers.element) {
            choices.add(element.generalSize);
            if (!element.generalSize.on()) choices.add(element.scale);
        }
        if (general.styles(element)) {
            choices.add(element.generalStyle);
            if (!element.generalStyle.on()) {
                if (general.styles(element, element.style)) choices.add(element.style);
                for (Option option : own) if (general.styles(element, option)) choices.add(option);
            }
        }
        if (!general.styles(element, element.style) && element.style.choices().size() > 1) choices.add(element.style);
        for (Option option : own) if (!general.styles(element, option)) choices.add(option);
        return choices.stream().filter(Option::visible).toList();
    }

    void toggle(Element element) {
        if (element == music.element) music.toggle();
        else element.shown.adjust(1);
    }

    List<Option> options(Element element) {
        if (element.addon != null) return element.addon.options();
        if (element == clock.element) return clock.options;
        if (element == watermark.element) return watermark.options;
        if (element == array.element) return array.options;
        if (element == ghosts.element) return ghosts.options;
        if (element == chat) return chatOptions;
        if (element == hotbar) return customHotbar.options;
        if (element == health) return customHealth.options;
        if (element == effects.element) return effects.options;
        if (element == keystrokes.element) return keystrokes.options;
        if (element == blockCounter.element) return blockCounter.options;
        if (element == itemCounter.element) return itemCounter.options;
        if (element == coordinates) return List.of(coordinatesOutline);
        if (element == armor) return List.of(armorDisplay);
        if (element == tab) return customTab.options;
        if (element == voice.element) return voice.options;
        if (element == containers.element) return containers.options();
        if (element == radar.element) return radar.options();
        if (element == island.element) return island.options();
        if (element == music.element) return List.of();
        var choices = extras.options(element);
        if (!choices.isEmpty()) return choices;
        choices = dashboard.options(element);
        return choices.isEmpty() ? instruments.options(element) : choices;
    }

    private static String oldChatKey(Option option) {
        return switch (option.label()) {
            case "Chat Width" -> "Width";
            case "Chat Height" -> "Height";
            case "Chat Infinite Scrolling" -> "Extended history";
            default -> option.label();
        };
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
    /** False when vanilla should show its own toast. */
    public boolean advancement(net.minecraft.advancements.AdvancementHolder earned) { return extras.advancement(earned, island.notifications()); }
    void clearNotifications() { extras.clearNotifications(); }
    public boolean showsEffects() { return effects.element.enabled(); }
    public boolean islandTab() { return island.tab(); }
    void measureIsland(Minecraft client, int width, int height, boolean preview) {
        island.measure(client, extras, customTab, width, height, preview);
    }
    public void stopMedia(Minecraft client) { music.stop(client); }

    private final float[] speedHistory = new float[96];
    private int speedCursor;
    private net.minecraft.client.multiplayer.ClientLevel world;

    public void tick(Minecraft client) {
        effects.tick(client.player);
        dashboard.tick(client);
        extras.tick(client, dashboard, island.notifications());
        radar.tick(client);
        instruments.tick(client);
        music.tick(client);
        if (client.level != world) {
            world = client.level;
            java.util.Arrays.fill(speedHistory, 0);
        }
        if (client.player == null) return;
        if (client.player.tickCount % 20 == 0) clock.updateBounds();
        speedHistory[speedCursor] = (float)client.player.getDeltaMovement().horizontalDistance() * 20;
        speedCursor = (speedCursor + 1) % speedHistory.length;
    }

    void updateBounds() {
        keystrokes.measure();
        sizeArmor();
        chat.width = chatStyle.width.getInt();
        chat.height = chatStyle.height.getInt();
        extras.updateBounds();
        radar.measure();
        dashboard.updateBounds();
        clock.updateBounds();
        ghosts.updateBounds();
    }

    void measureBasics(Minecraft client, int width, int height, boolean preview) {
        music.measure(width, height);
        if (preview || itemCounter.element.enabled()) itemCounter.measure(client, preview);
        String location = coordinateText(client);
        coordinates.setSize((coordinates.xp() ? (int)Math.ceil(XpTheme.BOLD.width(location)) : client.font.width(location)) + 20, 24);
        // Make room for title bars in the stock top-left stack without moving saved positions.
        int next = belowDefaultWindow(watermark.element, 9, 0);
        next = belowDefaultWindow(coordinates, 42, next);
        belowDefaultWindow(clock.element, 70, next);
        sizeArmor();
        extras.measureHealth(client);
        extras.measure(client, width, height, preview);
        dashboard.measure(preview);
        dashboard.measureSession(client);
        instruments.measure(client, preview);
        voice.measure(client, preview);
        for (Element element : elements) if (element.addon != null) element.addon.measure(client, preview);
    }

    private static int belowDefaultWindow(Element element, int top, int next) {
        element.stackOffset = 0;
        if (!element.enabled() || element.horizontal != null || element.vertical != null || element.x != 9 || element.y != top)
            return next;
        if (element.framed()) element.stackOffset = Math.max(0, next - top);
        return top + element.stackOffset + element.height() + 5;
    }

    private void sizeArmor() {
        boolean vertical = armorDisplay.value().equals("Vertical");
        armor.setSize(vertical ? 28 : 82, vertical ? 82 : 28);
    }

    private static String coordinateText(Minecraft client) {
        var pos = client.player == null ? new net.minecraft.core.BlockPos(0, 64, 0) : client.player.blockPosition();
        return "XYZ " + pos.getX() + " / " + pos.getY() + " / " + pos.getZ();
    }

    private boolean hasWindowContent(Element element, Minecraft client) {
        if (element.addon != null) return element.addon.hasContent(client);
        if (element == blockCounter.element) return blockCounter.hasContent();
        if (element == itemCounter.element) return itemCounter.hasContent();
        if (element == music.element) return music.hasContent();
        if (element == dashboard.killFeed || element == dashboard.timeline) return element.baseHeight() > 8;
        if (element == instruments.bar || element == instruments.countdown) return instruments.hasContent(element);
        return element.baseHeight() > 1 && extras.hasContent(element, client);
    }

    private void drawCoordinates(GuiGraphicsExtractor graphics, Minecraft client) {
        if (coordinates.xp()) {
            XpTheme.BOLD.centered(graphics, coordinateText(client), 0, 0, coordinates.baseWidth(), coordinates.baseHeight(), XpTheme.INK);
            return;
        }
        int w = coordinates.baseWidth(), h = coordinates.baseHeight();
        HudPrimitives.surface(graphics, coordinates, 0, 0, w, h);
        if (coordinatesOutline.on() && !coordinates.theme().equals("None")) {
            var theme = Glass.Theme.from(coordinates.theme());
            if (theme != Glass.Theme.VIBE && !Metro.on(coordinates)) Glass.roundOutline(graphics, 0, 0, w, h, theme.radius, 1, HudPrimitives.alpha(VibeFabric.HUD.general.accent(coordinates, Glass.activeAccent(theme)), .5f));
        }
        String text = coordinateText(client);
        HudPrimitives.centered(graphics, client.font, text, w / 2f, h / 2f, general.text(coordinates, Glass.TEXT), general.shadow.on() && !Metro.flat(coordinates));
    }

    private static int integer(String value, int fallback) { return offset(value, fallback, false); }

    /** An anchored element can sit left of or above its anchor. Without an anchor, negative values are markers. */
    private static int offset(String value, int fallback, boolean anchored) {
        if (value == null) return fallback;
        try { return Math.clamp(Integer.parseInt(value), anchored ? -16384 : -2, 16384); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    public static final class Element {
        final String name;
        public final Option shown, style, scale;
        final Option generalSize = Option.toggle("General Size", true), generalStyle = Option.toggle("General Style", true);
        private java.util.function.BooleanSupplier visibility;
        Option frameTheme;
        HudAddon addon;
        private int stackOffset;
        private float taskbarScaleLimit = Float.POSITIVE_INFINITY;
        private int width, height;
        private int x, y;
        private Horizontal horizontal;
        private Vertical vertical;

        Element(String name, int x, int y, int width, int height, boolean shown) {
            this(name, x, y, width, height, shown, "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii");
        }

        Element(String name, int x, int y, int width, int height, boolean shown, String initial, String... themes) {
            this(name, x, y, width, height, shown, Option.choice("Theme", initial, withDesktopTheme(themes)));
        }

        private static String[] withDesktopTheme(String[] themes) {
            if (!List.of(themes).contains("Lavalamp")) return themes;
            String[] choices = java.util.Arrays.copyOf(themes, themes.length + 1);
            choices[themes.length] = XpTheme.NAME;
            return choices;
        }

        Element(String name, int x, int y, int width, int height, boolean shown, Option style) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.shown = Option.toggle("Visible", shown);
            this.style = style;
            if (style.choices().contains("Lavalamp")) style.set("Lavalamp");
            scale = Option.number("Scale", 100, 50, 200, 1);
        }

        public Option generalStyle() { return generalStyle; }
        public String key() { return "hud." + name.toLowerCase(Locale.ROOT).replace(' ', '_'); }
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
                case "customchat", "customhotbar", "customhealth", "ghosts", "armor", "inventory", "notifications", "music", "sessiontimeline" ->
                        centeredY ? Vertical.CENTER : centered ? Vertical.CENTER_TOP : Vertical.BOTTOM;
                default -> centeredY ? Vertical.CENTER : centered ? Vertical.CENTER_TOP : Vertical.TOP;
            };
        }

        private static boolean flag(JsonObject data, String key) {
            return data.get(key) instanceof JsonPrimitive value && value.getAsBoolean();
        }

        void visibleWhen(java.util.function.BooleanSupplier condition) { visibility = condition; }
        public boolean enabled() { return visibility == null ? shown.on() : visibility.getAsBoolean(); }
        public String theme() { return style.value(); }
        boolean xp() {
            return frameTheme == null ? theme().equals(XpTheme.NAME)
                    : generalStyle.on() && frameTheme.value().equals(XpTheme.NAME);
        }
        private boolean framed() { return xp() && !name.equals("Custom Hotbar") && !name.equals("Notifications"); }
        private int outerWidth(int inner) { return framed() ? Math.max(62, inner + 2 * inset()) + 2 * XpTheme.BORDER : inner; }
        private int outerHeight(int inner) { return framed() ? inner + 2 * inset() + XpTheme.TITLE + XpTheme.BORDER : inner; }
        /** The hearts have no margin of their own. */
        private int inset() { return name.equals("Custom Health") ? 3 : 0; }

        /** Use content coordinates for the existing renderers and outer bounds for dragging and anchoring. */
        void beginWindow(GuiGraphicsExtractor graphics) {
            if (!framed()) return;
            int panel = Math.max(62, width + 2 * inset());
            if (!name.equals("Custom GUIs")) {
                boolean paper = switch (name) {
                    case "Coordinates", "Armor", "Inventory", "Custom Health", "CPS", "Clock", "Keystrokes", "Watermark", "Array List", "Target HUD" -> true;
                    default -> false;
                };
                XpTheme.window(graphics, name, 0, 0, panel, height + 2 * inset(), paper);
            }
            graphics.pose().translate(XpTheme.BORDER + (panel - width) / 2f, XpTheme.TITLE + inset());
        }
        void fitTaskbar(int viewport, int minWidth) { taskbarScaleLimit = viewport / (float)minWidth; }
        public float scale() {
            float requested = scale.number() / 100f;
            return name.equals("Custom Hotbar") && xp() ? Math.min(requested, taskbarScaleLimit) : requested;
        }
        boolean rightAnchored(int viewport) {
            if (horizontal != null) return horizontal == Horizontal.RIGHT;
            return x == -2 || x >= 0 && x > Math.max(0, viewport - width()) / 2;
        }
        public int baseWidth() { return width; }
        public int baseHeight() { return height; }
        int width() { return Math.round(outerWidth(width) * scale()); }
        int height() { return Math.round(outerHeight(height) * scale()); }
        public void setSize(int width, int height) { this.width = width; this.height = height; }
        private void position(int x, int y, Horizontal horizontal, Vertical vertical) {
            this.x = x;
            this.y = y;
            this.horizontal = horizontal;
            this.vertical = vertical;
        }
        public int x(int viewport) { return x(viewport, width); }
        int x(int viewport, int baseWidth) {
            int limit = Math.max(0, viewport - Math.round(outerWidth(baseWidth) * scale()));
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
            int limit = Math.max(0, viewport - Math.round(outerHeight(baseHeight) * scale()));
            if (vertical != null) return Math.clamp(switch (vertical) {
                case TOP -> y;
                case CENTER -> limit / 2 + y;
                case CENTER_TOP -> viewport / 2 + y;
                case BOTTOM -> name.equals("Custom Hotbar") && xp() && y == 5 ? limit : limit - y;
                case EFFECTS -> y > viewport / 2 ? y - Math.round(outerHeight(baseHeight) * scale()) : y;
            }, 0, limit);
            return Math.clamp(y == -2 ? limit / 2 : y < 0 ? limit - margin : y + stackOffset, 0, limit);
        }
        public boolean bottomAnchored() { return vertical == null ? y < 0 : vertical == Vertical.BOTTOM; }

        boolean effectsOpenUp(int viewport) { return y > viewport / 2; }

        void moveTo(int x, int y, int width, int height) {
            this.x = Math.clamp(x, 0, Math.max(0, width - width()));
            this.y = Math.clamp(y, 0, Math.max(0, height - height()));
            horizontal = null;
            // Keep the dragged Array List's outside edge fixed as modules toggle.
            if (name.equals("Array List")) {
                int limit = Math.max(0, width - width());
                horizontal = this.x > limit / 2 ? Horizontal.RIGHT : Horizontal.LEFT;
                if (horizontal == Horizontal.RIGHT) this.x = limit - this.x;
            }
            vertical = name.equals("Effects") ? Vertical.EFFECTS : null;
            if (vertical == Vertical.EFFECTS && this.y + height() / 2 > height / 2)
                this.y = Math.min(height, this.y + height());
        }

        void draw(GuiGraphicsExtractor graphics, int left, int top, boolean preview, float viewportScale) {
            Minecraft client = Minecraft.getInstance();
            var pose = graphics.pose().pushMatrix();
            pose.translate(left, top).scale(scale() * viewportScale);
            try {
                if (framed()) {
                    if (!preview && !VibeFabric.HUD.hasWindowContent(this, client)) return;
                    beginWindow(graphics);
                }
                if (addon != null) addon.draw(graphics, client, preview);
                else switch (name) {
                    case "Watermark" -> VibeFabric.HUD.watermark.draw(graphics, client.font);
                    case "Coordinates" -> VibeFabric.HUD.drawCoordinates(graphics, client);
                    case "Clock" -> VibeFabric.HUD.clock.draw(graphics, client.font);
                    case "Ghosts" -> VibeFabric.HUD.ghosts.draw(graphics);
                    case "Array List" -> VibeFabric.HUD.array.draw(graphics);
                    case "Keystrokes" -> VibeFabric.HUD.keystrokes.draw(graphics, client, preview);
                    case "Effects" -> VibeFabric.HUD.effects.draw(graphics, client, preview);
                    case "Armor" -> armor(graphics, client, preview);
                    case "Inventory" -> inventory(graphics, client, preview);
                    case "Block Counter" -> VibeFabric.HUD.blockCounter.draw(graphics, client);
                    case "Item Counter" -> VibeFabric.HUD.itemCounter.draw(graphics, client);
                    case "Motion Graph" -> speed(graphics, client, preview);
                    case "Dynamic Island" -> VibeFabric.HUD.island.draw(graphics, client, VibeFabric.HUD.customTab);
                    case "Music" -> VibeFabric.HUD.music.draw(graphics, client, preview);
                    case "Voice Chat" -> VibeFabric.HUD.voice.draw(graphics, client);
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
            HudPrimitives.surface(graphics, this, x, y, width, height);
        }

        private void single(GuiGraphicsExtractor graphics, Minecraft client, String message) {
            panel(graphics, 0, 0, width, height);
            HudTypography.fit(graphics, message, 5, 5, width - 10, Glass.TEXT);
        }

        private void inventory(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
            panel(graphics, 0, 0, width, height);
            if (client.player == null) return;
            var inventory = client.player.getInventory();
            for (int i = 9; i < 36; i++) {
                int x = 6 + (i - 9) % 9 * 18, y = 6 + (i - 9) / 9 * 18;
                if (xp()) XpTheme.slot(graphics, x, y);
                var stack = inventory.getItem(i);
                if (stack.isEmpty()) continue;
                graphics.item(stack, x, y);
                graphics.itemDecorations(client.font, stack, x, y);
            }
        }

        private void speed(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
            panel(graphics, 0, 0, width, height);
            HudLayout layout = VibeFabric.HUD;
            float latest = layout.speedHistory[Math.floorMod(layout.speedCursor - 1, layout.speedHistory.length)];
            String speed = String.format(Locale.ROOT, "%.2f b/s", latest);
            graphics.text(client.font, dev.vibe.language.LanguageManager.translate("MOTION GRAPH"), 7, 7, layout.general.text(this, Glass.TEXT), true);
            graphics.text(client.font, speed, width - 7 - client.font.width(speed), 7, Metro.soft(this, 0xff8fe8ff), true);
            graphics.fill(7, 56, width - 7, 57, Metro.soft(this, 0x557fa1bd));
            float stride = (width - 14f) / (layout.speedHistory.length - 1), prev = 0;
            for (int i = 0; i < layout.speedHistory.length; i++) {
                float value = layout.speedHistory[(layout.speedCursor + i) % layout.speedHistory.length];
                float y = 57 - Math.clamp(value, 0f, 12f) / 12 * 34;
                if (i > 0) HudPrimitives.line(graphics, 7 + (i - 1) * stride, prev, 7 + i * stride, y, 1.5f, Metro.accent(this, 0xf22ee3c7));
                prev = y;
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
            boolean vertical = VibeFabric.HUD.armorDisplay.value().equals("Vertical");
            for (int i = 0; i < slots.size(); i++) {
                var stack = client.player == null ? new net.minecraft.world.item.ItemStack(samples.get(i))
                        : client.player.getItemBySlot(slots.get(i));
                if (stack.isEmpty() && preview) stack = new net.minecraft.world.item.ItemStack(samples.get(i));
                if (!stack.isEmpty()) {
                    int x = 6 + (vertical ? 0 : i * 18), y = 6 + (vertical ? i * 18 : 0);
                    graphics.item(stack, x, y);
                    graphics.itemDecorations(client.font, stack, x, y);
                }
            }
        }
    }
}
