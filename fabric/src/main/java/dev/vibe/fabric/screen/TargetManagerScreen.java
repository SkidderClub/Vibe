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

/** Picks the entity types that combat and ESP use, with a turnable model of each one. */
public final class TargetManagerScreen extends Screen {
    private static final int GAP = 8, ROW = 18, SWITCH = 20;
    /** A line of the list, which is a group title when it has no type. */
    private record Line(Group group, EntityType<?> type, String name) { }

    private final Screen parent;
    private final TargetsModule targets;
    private final Map<Group, List<Line>> groups = new EnumMap<>(Group.class);
    private final Map<EntityType<?>, Entity> samples = new IdentityHashMap<>();
    private final long opened = System.nanoTime();
    private List<Line> lines = List.of();
    private Level sampleLevel;
    private EntityType<?> shown = EntityTypes.PLAYER;
    private String search = "";
    private EditBox searchBox;
    private int x, y, w, h, listX, listY, listW, listH, wellX, wellW, firstRow, rows;
    private float yaw = -.45f, pitch = .12f;
    private boolean turning, scrolling;

    public TargetManagerScreen(Screen parent, TargetsModule targets) {
        super(Component.literal("Target Manager"));
        this.parent = parent;
        this.targets = targets;
        for (Group group : Group.values()) groups.put(group, TargetsModule.types(group).stream()
                .map(type -> new Line(group, type, type.getDescription().getString())).toList());
        filter("");
    }

    @Override protected void init() {
        w = Math.min(620, width - 12); h = Math.min(400, height - 12);
        x = (width - w) / 2; y = (height - h) / 2;
        int left = x + GAP, right = x + w - GAP, inner = w - 2 * GAP;
        control(right - 48, y + 6, 48, "Back", false, this::onClose);

        listX = left;
        listW = Math.clamp(inner * 45 / 100, 120, 260);
        int quickY = y + 28, quickW = (listW - 8) / 3, quickX = left;
        for (Group group : List.of(Group.PLAYER, Group.MOBS, Group.ANIMALS)) {
            boolean all = groups.get(group).stream().allMatch(line -> targets.selected(line.type));
            control(quickX, quickY, quickW, group.title, all, () -> {
                targets.select(group, !all);
                changed();
            });
            quickX += quickW + 4;
        }
        searchBox = new EditBox(font, left + 6, quickY + ROW + 4 + Glass.capTop(ROW), listW - 10, 12, Component.literal("Search entities"));
        searchBox.setMaxLength(64);
        searchBox.setBordered(false);
        searchBox.setValue(search);
        searchBox.setHint(Component.literal("Search entities").withColor(Glass.MUTED));
        searchBox.setResponder(this::filter);
        addRenderableWidget(searchBox);

        listY = quickY + 2 * (ROW + 4);
        listH = y + h - GAP - listY;
        rows = Math.max(1, (listH - 6) / ROW);
        firstRow = Math.clamp(firstRow, 0, maxRow());
        wellX = listX + listW + GAP;
        wellW = right - wellX;
        boolean on = targets.selected(shown);
        control(wellX, y + h - GAP - ROW, wellW, on ? "Deselect" : "Select", !on, () -> toggle(shown));
    }

    private void control(int x, int y, int width, String text, boolean primary, Runnable press) {
        addRenderableWidget(new Glass.Control(MenuBackdrops.screenTheme(), x, y, width, ROW, text, primary, press));
    }

    private void filter(String value) {
        search = value;
        String term = value.strip().toLowerCase(Locale.ROOT);
        var found = new ArrayList<Line>();
        groups.forEach((group, all) -> {
            var matching = all.stream().filter(line -> line.name.toLowerCase(Locale.ROOT).contains(term)).toList();
            if (matching.isEmpty()) return;
            found.add(new Line(group, null, group.title));
            found.addAll(matching);
        });
        lines = found;
        firstRow = 0;
    }

    private void toggle(EntityType<?> type) {
        targets.select(type, !targets.selected(type));
        changed();
    }

    private void changed() {
        VibeFabric.saveSettings();
        rebuildWidgets();
    }

    public void show(EntityType<?> type) {
        shown = type;
        rebuildWidgets();
    }

    public boolean hasModel() { return state(shown) != null; }

    private int maxRow() { return Math.max(0, lines.size() - rows); }
    private int wellY() { return y + 28; }
    private int wellH() { return h - 28 - GAP - ROW - 4; }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        if (minecraft.level == null) MenuBackdrops.draw(g);
        else g.fill(0, 0, width, height, 0x7d0a111b);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        var theme = MenuBackdrops.screenTheme();
        Glass.panel(g, theme, x, y, w, h);
        LegacyMenuFont.TITLE.draw(g, "Target Manager", x + GAP, y + 8, Glass.TEXT);
        Glass.field(g, theme, listX, listY - ROW - 4, listW, ROW, searchBox.isFocused());
        drawList(g, theme, g.mouseX(), g.mouseY());
        drawModel(g, theme);
        super.extractRenderState(g);
    }

    private void drawList(GuiGraphicsExtractor g, Glass.Theme theme, int mx, int my) {
        int accent = Glass.activeAccent(theme);
        Glass.field(g, theme, listX, listY, listW, listH, false);
        Line hovered = lineAt(mx, my);
        for (int i = firstRow; i < Math.min(lines.size(), firstRow + rows); i++) {
            Line line = lines.get(i);
            int top = listY + 3 + (i - firstRow) * ROW, right = listX + listW - 10;
            float middle = top + ROW / 2f;
            if (line.type == null) {
                var all = groups.get(line.group);
                String count = all.stream().filter(entry -> targets.selected(entry.type)).count() + "/" + all.size();
                LegacyMenuFont.SMALL.aligned(g, line.name, listX + 7, middle, accent);
                LegacyMenuFont.SMALL.aligned(g, count, right - LegacyMenuFont.SMALL.width(count), middle, Glass.MUTED);
                continue;
            }
            boolean on = targets.selected(line.type);
            if (line.type == shown || line == hovered)
                Glass.round(g, listX + 3, top, listW - 12, ROW - 1, 4, Glass.alpha(accent, line.type == shown ? 90 : 45));
            LegacyMenuFont.SMALL.aligned(g, LegacyMenuFont.SMALL.fit(line.name, listW - 50), listX + 12, middle, on ? Glass.TEXT : Glass.MUTED);
            int track = right - SWITCH;
            Glass.round(g, track, top + 4, SWITCH, 10, 5, on ? accent : 0x50ffffff);
            Glass.round(g, on ? track + SWITCH - 9 : track + 1, top + 5, 8, 8, 4, 0xffffffff);
        }
        if (lines.isEmpty()) LegacyMenuFont.SMALL.centered(g, "No matching entities", listX, listY, listW, listH, Glass.MUTED);
        if (maxRow() > 0) {
            int track = listH - 10, thumb = Math.max(10, track * rows / lines.size());
            Glass.round(g, listX + listW - 6, listY + 5 + (track - thumb) * firstRow / maxRow(), 2, thumb, 1, accent);
        }
    }

    private void drawModel(GuiGraphicsExtractor g, Glass.Theme theme) {
        int top = wellY(), height = wellH();
        Glass.field(g, theme, wellX, top, wellW, height, false);
        LegacyMenuFont.BODY.centered(g, LegacyMenuFont.BODY.fit(shown.getDescription().getString(), wellW - 12),
                wellX, top + 4, wellW, 16, Glass.TEXT);
        int x0 = wellX + 3, y0 = top + 22, x1 = wellX + wellW - 3, y1 = top + height - 3;
        if (x1 - x0 < 8 || y1 - y0 < 8) return;
        EntityRenderState state = state(shown);
        if (state == null) {
            drawEgg(g, x0, y0, x1, y1);
            return;
        }
        float tall = Math.max(.2f, state.boundingBoxHeight),
                wide = Math.max(.2f, state.boundingBoxWidth);
        // Tentacles hang far below the bounding box.
        boolean tentacles = shown == EntityTypes.SQUID || shown == EntityTypes.GLOW_SQUID || shown == EntityTypes.GHAST || shown == EntityTypes.HAPPY_GHAST;
        float size = Math.min(160, Math.min((y1 - y0) / (tentacles ? tall * (wide < 2 ? 5 : 3.4f) : tall * 1.2f + wide * .95f), (x1 - x0) / (wide * (wide > 8 ? 1.1f : 1.9f))));
        g.entity(state, size, new Vector3f(0, tall / 2, 0),
                new Quaternionf().rotateZ((float)Math.PI).rotateX(pitch).rotateY(yaw), null, x0, y0, x1, y1);
    }

    /** Entities can only be created inside a world, so the title screen shows the spawn egg. */
    private void drawEgg(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
        var egg = BuiltInRegistries.ENTITY_TYPE.getKey(shown).withPath(path -> "textures/item/" + path + "_spawn_egg.png");
        boolean exists = minecraft.getResourceManager().getResource(egg).isPresent();
        int size = Math.min(64, Math.min(x1 - x0, y1 - y0 - 24)), middle = (y0 + y1) / 2;
        if (exists && size >= 16) g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, egg,
                (x0 + x1 - size) / 2, middle - size / 2 - 8, 0, 0, size, size, size, size);
        String text = minecraft.level == null ? "Join a world to see the model" : "No model available";
        LegacyMenuFont.SMALL.centered(g, LegacyMenuFont.SMALL.fit(text, x1 - x0), x0,
                exists ? middle + size / 2 : middle - 8, x1 - x0, 16, Glass.MUTED);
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

    private boolean overList(double mx, double my) { return mx >= listX && mx < listX + listW && my >= listY && my < listY + listH; }
    private boolean overModel(double mx, double my) {
        return mx >= wellX && mx < wellX + wellW && my >= wellY() && my < wellY() + wellH();
    }

    private Line lineAt(double mx, double my) {
        int row = (int)Math.floor((my - listY - 3) / ROW);
        if (!overList(mx, my) || row < 0 || row >= rows || firstRow + row >= lines.size()) return null;
        return lines.get(firstRow + row);
    }

    private void scrollTo(double my) {
        firstRow = (int)Math.round(Math.clamp((my - listY - 5) / Math.max(1, listH - 10), 0, 1) * maxRow());
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        double mx = event.x(), my = event.y();
        if (overModel(mx, my)) {
            setFocused(null);
            turning = true;
            return true;
        }
        if (overList(mx, my)) {
            if (!event.isLeftMouse()) return true;
            Line line = lineAt(mx, my);
            if (maxRow() > 0 && mx >= listX + listW - 9) {
                scrolling = true;
                scrollTo(my);
            } else if (line != null && line.type != null) {
                shown = line.type;
                if (mx >= listX + listW - 14 - SWITCH) toggle(line.type);
                else rebuildWidgets();
            }
            return true;
        }
        return super.mouseClicked(event, twice);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (scrolling) {
            scrollTo(event.y());
            return true;
        }
        if (turning) {
            yaw += (float)dx * .015f;
            pitch = (float)Math.clamp(pitch - dy * .01, -1.4, 1.4);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (scrolling || turning) {
            scrolling = turning = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (!overList(mx, my)) return super.mouseScrolled(mx, my, dx, dy);
        firstRow = Math.clamp(firstRow - 3 * (int)Math.signum(dy), 0, maxRow());
        return true;
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
