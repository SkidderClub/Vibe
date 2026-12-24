package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.TargetsModule;
import dev.vibe.fabric.module.TargetsModule.Group;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Picks the entity types that combat and ESP use, from a grid with a model of each one. */
public final class TargetManagerScreen extends Screen {
    private static final int GAP = 8, ROW = 18, TILE = 76, SPACE = 5, HEADING = 18, LABEL = 15;
    private record Entry(EntityType<?> type, String name) { }
    /** One row of the grid, which is a group title when it has no entries. */
    private record Row(Group group, List<Entry> entries, int top) { }

    private final Screen parent;
    private final TargetsModule targets;
    private final Map<Group, List<Entry>> groups = new EnumMap<>(Group.class);
    private final Map<EntityType<?>, Entity> samples = new IdentityHashMap<>();
    private final long opened = System.nanoTime();
    private final List<Row> grid = new ArrayList<>();
    private Level sampleLevel;
    private String search = "";
    private EditBox searchBox;
    private int x, y, w, h, gridX, gridY, gridW, gridH, columns, tile, content;
    private double scroll, shownScroll;
    private long lastFrame;
    private boolean scrolling;

    public TargetManagerScreen(Screen parent, TargetsModule targets) {
        super(Component.literal("Target Manager"));
        this.parent = parent;
        this.targets = targets;
        for (Group group : Group.values()) groups.put(group, TargetsModule.types(group).stream()
                .map(type -> new Entry(type, type.getDescription().getString())).toList());
    }

    @Override protected void init() {
        w = Math.min(620, width - 12); h = Math.min(400, height - 12);
        x = (width - w) / 2; y = (height - h) / 2;
        int left = x + GAP, inner = w - 2 * GAP, row = y + 28;
        control(x + w - GAP - 48, y + 6, 48, "Back", false, this::onClose);

        int button = Math.clamp((inner * 55 / 100 - 8) / 3, 56, 84), buttons = 3 * button + 8, buttonX = left + inner - buttons;
        for (Group group : List.of(Group.PLAYER, Group.MOBS, Group.ANIMALS)) {
            boolean all = groups.get(group).stream().allMatch(entry -> targets.selected(entry.type));
            control(buttonX, row, button, group.title, all, () -> {
                targets.select(group, !all);
                changed();
            });
            buttonX += button + 4;
        }
        searchBox = new EditBox(font, left + 6, row + Glass.capTop(ROW), inner - buttons - 4 - 10, 12, Component.literal("Search entities"));
        searchBox.setMaxLength(64);
        searchBox.setBordered(false);
        searchBox.setValue(search);
        searchBox.setHint(Component.literal("Search entities").withColor(Glass.MUTED));
        searchBox.setResponder(value -> {
            search = value;
            scroll = shownScroll = 0;
            arrange();
        });
        addRenderableWidget(searchBox);

        gridX = left;
        gridY = row + ROW + 6;
        gridW = inner - 7;
        gridH = y + h - GAP - gridY;
        columns = Math.max(2, Math.round((gridW + SPACE) / (float)(TILE + SPACE)));
        tile = (gridW - SPACE * (columns - 1)) / columns;
        arrange();
    }

    private void control(int x, int y, int width, String text, boolean primary, Runnable press) {
        addRenderableWidget(new Glass.Control(MenuBackdrops.screenTheme(), x, y, width, ROW, text, primary, press));
    }

    private void arrange() {
        String term = search.strip().toLowerCase(Locale.ROOT);
        grid.clear();
        int top = 0;
        for (Group group : Group.values()) {
            var matching = groups.get(group).stream().filter(entry -> entry.name.toLowerCase(Locale.ROOT).contains(term)).toList();
            if (matching.isEmpty()) continue;
            grid.add(new Row(group, List.of(), top));
            top += HEADING;
            for (int i = 0; i < matching.size(); i += columns) {
                grid.add(new Row(group, matching.subList(i, Math.min(matching.size(), i + columns)), top));
                top += tile + SPACE;
            }
            top += 3;
        }
        content = top;
        scroll = Math.clamp(scroll, 0, maxScroll());
        shownScroll = Math.clamp(shownScroll, 0, maxScroll());
    }

    private void toggle(EntityType<?> type) {
        targets.select(type, !targets.selected(type));
        changed();
    }

    private void changed() {
        VibeFabric.saveSettings();
        rebuildWidgets();
    }

    /** Scrolls until the square of this entity is visible. */
    public void show(EntityType<?> type) {
        for (Row row : grid) if (row.entries.stream().anyMatch(entry -> entry.type == type))
            scroll = shownScroll = Math.clamp(row.top - (gridH - tile) / 2.0, 0, maxScroll());
    }

    public boolean hasModel(EntityType<?> type) { return state(type) != null; }

    private double maxScroll() { return Math.max(0, content - SPACE - 3 - gridH); }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        if (minecraft.level == null) MenuBackdrops.draw(g);
        else g.fill(0, 0, width, height, 0x7d0a111b);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        var theme = MenuBackdrops.screenTheme();
        long now = System.nanoTime();
        shownScroll += (scroll - shownScroll) * (1 - Math.exp(-Math.clamp((now - lastFrame) / 1e9, 0, .1) * 18));
        if (Math.abs(scroll - shownScroll) < .3) shownScroll = scroll;
        lastFrame = now;

        Glass.panel(g, theme, x, y, w, h);
        LegacyMenuFont.TITLE.draw(g, "Target Manager", x + GAP, y + 8, Glass.TEXT);
        Glass.field(g, theme, gridX, searchBox.getY() - Glass.capTop(ROW), searchBox.getWidth() + 10, ROW, searchBox.isFocused());
        drawGrid(g, theme, entryAt(g.mouseX(), g.mouseY()));
        super.extractRenderState(g);
    }

    private void drawGrid(GuiGraphicsExtractor g, Glass.Theme theme, Entry hovered) {
        int accent = Glass.activeAccent(theme), offset = (int)Math.round(shownScroll);
        g.enableScissor(gridX, gridY, gridX + gridW, gridY + gridH);
        try {
            for (Row row : grid) {
                int top = gridY + row.top - offset, size = row.entries.isEmpty() ? HEADING : tile;
                if (top + size <= gridY || top >= gridY + gridH) continue;
                if (row.entries.isEmpty()) {
                    var all = groups.get(row.group);
                    String count = all.stream().filter(entry -> targets.selected(entry.type)).count() + "/" + all.size();
                    LegacyMenuFont.BODY.aligned(g, row.group.title, gridX + 2, top + 7, accent);
                    LegacyMenuFont.SMALL.aligned(g, count, gridX + gridW - 2 - LegacyMenuFont.SMALL.width(count), top + 7, Glass.MUTED);
                    continue;
                }
                for (int i = 0; i < row.entries.size(); i++)
                    drawTile(g, row.entries.get(i), gridX + i * (tile + SPACE), top, row.entries.get(i) == hovered, accent);
            }
        } finally { g.disableScissor(); }
        if (grid.isEmpty()) LegacyMenuFont.SMALL.centered(g, "No matching entities", gridX, gridY, gridW, gridH, Glass.MUTED);
        if (maxScroll() > 0) {
            int thumb = Math.max(14, gridH * gridH / content);
            Glass.round(g, gridX + gridW + 4, gridY + (int)Math.round((gridH - thumb) * shownScroll / maxScroll()), 3, thumb, 1, accent);
        }
    }

    private void drawTile(GuiGraphicsExtractor g, Entry entry, int left, int top, boolean hovered, int accent) {
        boolean on = targets.selected(entry.type);
        Glass.round(g, left, top, tile, tile, 7, 0x8a0b121d);
        if (on || hovered) Glass.round(g, left, top, tile, tile, 7, on ? Glass.alpha(accent, hovered ? 115 : 85) : 0x24ffffff);
        Glass.roundOutline(g, left, top, tile, tile, 7, 1, on ? accent : hovered ? 0x70ffffff : 0x30ffffff);
        drawModel(g, entry.type, left + 3, top + 4, left + tile - 3, top + tile - LABEL, hovered);
        LegacyMenuFont.COMPACT.scroll(g, entry.name, left + 4, top + tile - LABEL, tile - 8, LABEL - 1, on ? Glass.TEXT : 0xffb9c4d2, true);
    }

    private void drawModel(GuiGraphicsExtractor g, EntityType<?> type, int x0, int y0, int x1, int y1, boolean hovered) {
        EntityRenderState state = state(type);
        if (state == null) {
            drawEgg(g, type, x0, y0, x1, y1);
            return;
        }
        float tall = Math.max(.2f, state.boundingBoxHeight), wide = Math.max(.2f, state.boundingBoxWidth);
        // Tentacles hang far below the bounding box.
        boolean tentacles = type == EntityTypes.SQUID || type == EntityTypes.GLOW_SQUID || type == EntityTypes.GHAST || type == EntityTypes.HAPPY_GHAST;
        float size = Math.min(70, Math.min((y1 - y0) / (tentacles ? tall * (wide < 2 ? 5 : 3.4f) : tall * 1.2f + wide * .95f),
                (x1 - x0) / (wide * (wide > 8 ? 1.1f : 1.9f))));
        float yaw = -.45f + (hovered ? (System.nanoTime() - opened) / 1e9f % 1000 * 1.6f : 0);
        g.entity(state, size, new Vector3f(0, tall / 2, 0),
                new Quaternionf().rotateZ((float)Math.PI).rotateX(.12f).rotateY(yaw), null, x0, y0, x1, y1);
    }

    /** Entities can only be created inside a world, so the title screen shows the spawn egg. */
    private void drawEgg(GuiGraphicsExtractor g, EntityType<?> type, int x0, int y0, int x1, int y1) {
        var egg = BuiltInRegistries.ENTITY_TYPE.getKey(type).withPath(path -> "textures/item/" + path + "_spawn_egg.png");
        if (minecraft.getResourceManager().getResource(egg).isEmpty()) {
            LegacyMenuFont.LARGE_BOLD.centered(g, "?", x0, y0, x1 - x0, y1 - y0, Glass.MUTED);
            return;
        }
        int size = Math.min(32, Math.min(x1 - x0, y1 - y0));
        g.blit(GuiPipeline.TEXTURED, egg, (x0 + x1 - size) / 2, (y0 + y1 - size) / 2, 0, 0, size, size, size, size);
    }

    private EntityRenderState state(EntityType<?> type) {
        float age = (System.nanoTime() - opened) / 50_000_000f;
        EntityRenderState state;
        if (type == EntityTypes.PLAYER) state = player();
        else {
            Entity sample = sample(type);
            if (sample == null) return null;
            try {
                state = minecraft.getEntityRenderDispatcher().extractEntity(sample, 1);
            } catch (RuntimeException error) {
                VibeFabric.LOGGER.warn("Could not show {}", type, error);
                samples.put(type, null);
                return null;
            }
            state.shadowPieces.clear();
            state.nameTag = null;
            state.outlineColor = 0;
        }
        state.ageInTicks = age;
        state.lightCoords = LightCoordsUtil.pack(15, 15);
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180;
            living.yRot = living.xRot = 0;
        }
        return state;
    }

    private Entity sample(EntityType<?> type) {
        if (sampleLevel != minecraft.level) {
            samples.clear();
            sampleLevel = minecraft.level;
        }
        if (sampleLevel == null) return null;
        if (!samples.containsKey(type)) {
            Entity created = null;
            try {
                created = type.create(sampleLevel, EntitySpawnReason.LOAD);
                if (created != null) {
                    // Renderers read the ID, which only a server assigns. A negative one cannot match a real entity.
                    created.setId(-1000 - samples.size());
                    if (minecraft.player != null) created.setPos(minecraft.player.position());
                }
            } catch (RuntimeException error) { VibeFabric.LOGGER.warn("Could not create {}", type, error); }
            samples.put(type, created);
        }
        return samples.get(type);
    }

    private AvatarRenderState player() {
        var state = new AvatarRenderState();
        state.entityType = EntityTypes.PLAYER;
        state.skin = minecraft.player != null ? minecraft.player.getSkin() : DefaultPlayerSkin.getDefaultSkin();
        state.boundingBoxHeight = 1.8f;
        state.boundingBoxWidth = .6f;
        state.eyeHeight = 1.62f;
        state.scale = state.ageScale = 1;
        state.showHat = state.showJacket = state.showLeftSleeve = state.showRightSleeve = true;
        state.showLeftPants = state.showRightPants = true;
        return state;
    }

    private Entry entryAt(double mx, double my) {
        if (mx < gridX || mx >= gridX + gridW || my < gridY || my >= gridY + gridH) return null;
        double top = my - gridY + Math.round(shownScroll);
        int column = (int)((mx - gridX) / (tile + SPACE));
        if (mx - gridX - column * (tile + SPACE) >= tile) return null;
        for (Row row : grid) if (top >= row.top && top < row.top + tile && column < row.entries.size()) return row.entries.get(column);
        return null;
    }

    private void scrollTo(double my) {
        scroll = shownScroll = Math.clamp((my - gridY - 7) / Math.max(1, gridH - 14), 0, 1) * maxScroll();
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        double mx = event.x(), my = event.y();
        if (event.isLeftMouse() && maxScroll() > 0 && mx >= gridX + gridW && mx < x + w && my >= gridY && my < gridY + gridH) {
            scrolling = true;
            scrollTo(my);
            return true;
        }
        Entry entry = event.isLeftMouse() ? entryAt(mx, my) : null;
        if (entry != null) {
            toggle(entry.type);
            return true;
        }
        return super.mouseClicked(event, twice);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!scrolling) return super.mouseDragged(event, dx, dy);
        scrollTo(event.y());
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (!scrolling) return super.mouseReleased(event);
        scrolling = false;
        return true;
    }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (my < gridY || my >= gridY + gridH) return super.mouseScrolled(mx, my, dx, dy);
        scroll = Math.clamp(scroll - dy * (tile + SPACE) * .6, 0, maxScroll());
        return true;
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
