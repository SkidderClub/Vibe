package dev.vibe.gambling;

import static com.mojang.blaze3d.platform.InputConstants.*;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.HudPrimitives;
import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.LegacyMenuFont;
import dev.vibe.game.slots.WeaponCase;
import dev.vibe.game.slots.WeaponCase.Item;
import dev.vibe.gambling.Weapon.Kind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Everything won in Slots in a grid, with what is worn on the left and the chosen item in 3D on the right. */
final class InventoryScreen extends Screen {
    private enum Tab {
        ALL("Everything"), KNIVES("Knives"), GUNS("Guns"), GLOVES("Gloves"), VALORANT("Valorant");
        final String label;
        Tab(String label) { this.label = label; }
        boolean holds(Item item) {
            return switch (this) {
                case ALL -> true;
                case KNIVES -> item.weapon().kind() == Kind.KNIFE;
                case GUNS -> item.weapon().kind() == Kind.GUN;
                case GLOVES -> item.weapon().kind() == Kind.GLOVES;
                case VALORANT -> item.weapon().valorant();
            };
        }
    }

    private static final LegacyMenuFont UI = LegacyMenuFont.SERVER;
    private static final LegacyMenuFont TITLE = LegacyMenuFont.desktop("Arial", java.awt.Font.BOLD, 15);
    private static final int WHITE = 0xffe9edf2, DIM = 0xff97a1ae, LINE = 0xff3b434f, PANEL = 0xd91d2229, BLUE = 0xff5b9bd8, GREEN = 0xff7fb93c, STOCK = 0xffaeb8c4;
    private static final int CARD_W = 104, CARD_H = 88, LOADOUT = 142, DETAIL = 206, TOP = 44;

    private final Screen parent;
    private final WeaponSettings settings = WeaponSettings.INSTANCE;
    private GuiGraphicsExtractor g;
    private float scale = 1;
    private int viewW, viewH, pointerX, pointerY;
    private Tab tab = Tab.ALL;
    private boolean byWeapon, inspecting, dragging;
    private List<Item> items = List.of();
    private Item chosen;
    private int scroll;
    private float yaw = -18, pitch = 8;
    private long lastFrame;

    InventoryScreen(Screen parent) {
        super(Component.literal("Inventory"));
        this.parent = parent;
        chosen = settings.equipped(Kind.KNIFE);
        list();
    }

    /** Free weapons come plain. The others appear with the first finish won for them. */
    private void list() {
        var all = new ArrayList<Item>();
        for (var weapon : Weapon.all()) {
            if (!weapon.available(settings.won())) continue;
            for (var skin : KnifeSkin.values()) {
                var item = new Item(weapon, skin);
                if (skin == KnifeSkin.VANILLA || settings.won().contains(item.id())) if (tab.holds(item)) all.add(item);
            }
        }
        Comparator<Item> rarity = Comparator.comparingInt(item -> item.rarity() == null ? 0 : -1 - item.rarity().ordinal());
        if (!byWeapon) all.sort(rarity);
        items = all;
        scroll = 0;
    }

    private void layout() {
        scale = Math.min(1, Math.min(width / 640f, height / 330f));
        viewW = (int)(width / scale);
        viewH = (int)(height / scale);
    }

    private int gridLeft() { return LOADOUT + 24; }
    private int gridRight() { return viewW - DETAIL - 24; }
    private int columns() { return Math.max(1, (gridRight() - gridLeft() + 6) / (CARD_W + 6)); }
    /** Cards share the width that is left. */
    private int cardWidth() { return (gridRight() - gridLeft() + 6) / columns() - 6; }
    private int gridHeight() { return viewH - TOP - 12; }
    private int limit() { return Math.max(0, (items.size() + columns() - 1) / columns() * (CARD_H + 6) - 6 - gridHeight()); }
    private boolean over(int x, int y, int w, int h) { return pointerX >= x && pointerX < x + w && pointerY >= y && pointerY < y + h; }

    static int color(Item item) { return item.rarity() == null ? STOCK : SlotsScreen.caseRarityColor(item.rarity()); }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        layout();
        g = graphics;
        pointerX = (int)(g.mouseX() / scale);
        pointerY = (int)(g.mouseY() / scale);
        long now = System.nanoTime();
        float elapsed = Math.clamp((now - lastFrame) * 1e-9f, 0, .1f);
        lastFrame = now;
        if (!dragging) yaw += elapsed * (inspecting ? 14 : 22);
        g.fillGradient(0, 0, width, height, 0xf5262c35, 0xf50f1216);
        g.pose().pushMatrix().scale(scale);
        try {
            if (inspecting && chosen != null) { drawInspect(); return; }
            drawTop();
            drawLoadout();
            drawGrid();
            drawDetail();
        } finally {
            g.pose().popMatrix();
            g = null;
        }
    }

    private int tabLeft(Tab wanted) {
        int x = 24 + (int)TITLE.width("INVENTORY");
        for (var other : Tab.values()) {
            if (other == wanted) return x;
            x += (int)UI.width(other.label) + 22;
        }
        return x;
    }

    private void drawTop() {
        g.fill(0, 0, viewW + 1, TOP - 10, 0xb3101318);
        g.fill(0, TOP - 10, viewW + 1, TOP - 9, LINE);
        TITLE.aligned(g, "INVENTORY", 12, 18, WHITE);
        for (var each : Tab.values()) {
            int x = tabLeft(each), w = (int)UI.width(each.label) + 22;
            boolean on = tab == each;
            UI.centered(g, each.label, x, 0, w, TOP - 10, on ? WHITE : over(x, 0, w, TOP - 10) ? 0xffc6ced8 : DIM);
            if (on) g.fill(x + 8, TOP - 12, x + w - 8, TOP - 10, BLUE);
        }
        button(viewW - 72, 8, 60, 18, "Close", false);
        button(viewW - 170, 8, 92, 18, byWeapon ? "Sort: Weapon" : "Sort: Rarity", false);
    }

    private void button(int x, int y, int w, int h, String title, boolean primary) {
        boolean hover = over(x, y, w, h);
        Glass.round(g, x, y, w, h, 3, primary ? hover ? 0xff8fca49 : 0xff6d9f34 : hover ? 0xff46505e : 0xff313945);
        UI.centered(g, UI.fit(title, w - 6), x, y, w, h, primary || hover ? 0xffffffff : 0xffcfd6de);
    }

    private static final Kind[] SLOTS = {Kind.KNIFE, Kind.GUN, Kind.GLOVES};
    private static String slot(Kind kind) { return switch (kind) { case KNIFE -> "Sword"; case GUN -> "Bow"; case GLOVES -> "Hands"; }; }
    private int slotHeight() { return Math.min(96, (viewH - TOP - 48) / 3); }
    private int slotTop(int index) { return TOP + 22 + index * (slotHeight() + 6); }

    private void drawLoadout() {
        UI.aligned(g, "Loadout", 14, TOP + 10, DIM);
        for (int i = 0; i < SLOTS.length; i++) {
            var item = settings.equipped(SLOTS[i]);
            int y = slotTop(i), h = slotHeight();
            card(12, y, LOADOUT, h, item, item != null && item.equals(chosen), over(12, y, LOADOUT, h));
            UI.aligned(g, slot(SLOTS[i]), 20, y + 10, DIM);
            if (item == null) UI.centered(g, "Minecraft", 12, y, LOADOUT, h, DIM);
            else if (over(12, y, LOADOUT, h)) button(12 + LOADOUT - 46, y + 4, 42, 14, "Take off", false);
        }
    }

    /** Dark glass with the color of the rarity rising from the lower edge. */
    private void card(int x, int y, int w, int h, Item item, boolean selected, boolean hover) {
        int color = item == null ? LINE : color(item);
        g.fill(x, y, x + w, y + h, hover ? 0xff39424e : 0xe6282e37);
        if (item != null) {
            g.fillGradient(x, y + h / 4, x + w, y + h, HudPrimitives.alpha(color, 0), HudPrimitives.alpha(color, item.rarity() == null ? .12f : .34f));
            int pw = Math.min(w - 10, (h - 30) * 2);
            WeaponArt.icon(g, item, false, x + (w - pw) / 2, y + 5 + (h - 34 - pw / 2) / 2, pw, -1);
            g.fill(x, y + h - 26, x + w, y + h, 0x8c12161b);
            UI.aligned(g, UI.fit(item.weapon().label(), w - 12), x + 6, y + h - 18, WHITE);
            UI.aligned(g, UI.fit(item.skin().label(), w - 12), x + 6, y + h - 8, item.rarity() == null ? DIM : color);
        }
        g.fill(x, y + h, x + w, y + h + 2, color);
        if (selected) Glass.roundOutline(g, x - 1, y - 1, w + 2, h + 4, 1, 1, WHITE);
    }

    private void drawGrid() {
        int left = gridLeft(), columns = columns(), wide = cardWidth();
        scroll = Math.clamp(scroll, 0, limit());
        if (items.isEmpty()) {
            UI.centered(g, switch (tab) {
                case GLOVES -> "Win gloves in the Glove Case in Slots";
                case VALORANT -> "Win these in the Valorant Case in Slots";
                default -> "Nothing here yet";
            }, left, TOP, gridRight() - left, gridHeight(), DIM);
            return;
        }
        g.enableScissor(left - 2, TOP - 2, gridRight() + 2, viewH - 8);
        boolean inside = pointerY >= TOP && pointerY < viewH - 8;
        for (int i = 0; i < items.size(); i++) {
            int x = left + i % columns * (wide + 6), y = TOP + i / columns * (CARD_H + 6) - scroll;
            if (y > viewH || y + CARD_H < TOP) continue;
            var item = items.get(i);
            card(x, y, wide, CARD_H, item, item.equals(chosen), inside && over(x, y, wide, CARD_H));
            if (settings.equipped(item)) {
                Glass.round(g, x + wide - 13, y + 5, 8, 8, 4, GREEN);
                Glass.round(g, x + wide - 11, y + 7, 4, 4, 2, 0xffe9ffd0);
            }
        }
        g.disableScissor();
        if (limit() > 0) {
            int track = gridHeight(), bar = Math.max(20, track * track / (track + limit()));
            Glass.round(g, gridRight() + 4, TOP + (track - bar) * scroll / limit(), 3, bar, 1, 0xff5a6572);
        }
    }

    private int detailLeft() { return viewW - DETAIL - 12; }

    private void drawDetail() {
        int x = detailLeft(), h = gridHeight();
        g.fill(x, TOP, x + DETAIL, TOP + h, PANEL);
        if (chosen == null) {
            UI.centered(g, "Choose an item", x, TOP, DETAIL, h, DIM);
            return;
        }
        int color = color(chosen), picture = Math.min(150, h - 136);
        g.fillGradient(x, TOP, x + DETAIL, TOP + picture, 0x00000000, HudPrimitives.alpha(color, .28f));
        view(x, TOP, x + DETAIL, TOP + picture, 1);
        g.fill(x, TOP + picture, x + DETAIL, TOP + picture + 2, color);
        int y = TOP + picture + 16;
        TITLE.aligned(g, chosen.weapon().label(), x + 12, y, WHITE);
        UI.aligned(g, chosen.skin() == KnifeSkin.VANILLA ? "Plain" : chosen.skin().label(), x + 12, y + 16, color);
        UI.aligned(g, chosen.rarity() == null ? "Stock" : chosen.rarity().title + ", " + WeaponCase.of(chosen.weapon()).title, x + 12, y + 31, DIM);
        String note = !settings.connected() ? "Install Custommodelrender to wear it" : "Shown in place of: " + slot(chosen.weapon().kind()).toLowerCase(java.util.Locale.ROOT);
        UI.aligned(g, UI.fit(note, DETAIL - 20), x + 12, y + 46, DIM);
        int bottom = TOP + h;
        boolean worn = settings.equipped(chosen);
        button(x + 12, bottom - 52, DETAIL - 24, 20, worn ? "Take off" : "Equip", !worn);
        button(x + 12, bottom - 28, DETAIL - 24, 20, "Inspect", false);
    }

    /** The viewer works in pixels of the GUI, everything else here is scaled. */
    private void view(int x0, int y0, int x1, int y1, float zoom) {
        g.nextStratum();
        WeaponViewer.draw(g, chosen, yaw, pitch, zoom, Math.round(x0 * scale), Math.round(y0 * scale), Math.round(x1 * scale), Math.round(y1 * scale));
        g.nextStratum();
    }

    private void drawInspect() {
        int color = color(chosen);
        g.fillGradient(0, viewH / 3, viewW + 1, viewH + 1, HudPrimitives.alpha(color, 0), HudPrimitives.alpha(color, .3f));
        view(0, 20, viewW, viewH - 60, 1);
        TITLE.centered(g, chosen.label(), 0, viewH - 62, viewW, 20, WHITE);
        UI.centered(g, chosen.rarity() == null ? "Stock" : chosen.rarity().title, 0, viewH - 44, viewW, 14, color);
        boolean worn = settings.equipped(chosen);
        button(viewW / 2 - 104, viewH - 26, 100, 18, worn ? "Take off" : "Equip", !worn);
        button(viewW / 2 + 4, viewH - 26, 100, 18, "Back", false);
    }

    private void toggle() {
        if (settings.equipped(chosen)) settings.remove(chosen.weapon().kind());
        else settings.equip(chosen);
        VibeFabric.saveSettings();
        sound(1.2f);
    }

    private void sound(float pitch) {
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, pitch, .24f));
    }

    private void choose(Item item) {
        if (!item.equals(chosen)) { yaw = -18; pitch = 8; }
        chosen = item;
        sound(1);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (!event.buttonInfo().isLeftMouse()) return false;
        layout();
        pointerX = (int)(event.x() / scale);
        pointerY = (int)(event.y() / scale);
        if (inspecting) {
            if (over(viewW / 2 - 104, viewH - 26, 100, 18)) toggle();
            else if (over(viewW / 2 + 4, viewH - 26, 100, 18)) inspecting = false;
            else dragging = true;
            return true;
        }
        if (over(viewW - 72, 8, 60, 18)) { onClose(); return true; }
        if (over(viewW - 170, 8, 92, 18)) { byWeapon = !byWeapon; list(); sound(1); return true; }
        for (var each : Tab.values()) if (over(tabLeft(each), 0, (int)UI.width(each.label) + 22, TOP - 10)) {
            tab = each;
            list();
            sound(1);
            return true;
        }
        for (int i = 0; i < SLOTS.length; i++) {
            var item = settings.equipped(SLOTS[i]);
            if (item == null || !over(12, slotTop(i), LOADOUT, slotHeight())) continue;
            if (over(12 + LOADOUT - 46, slotTop(i) + 4, 42, 14)) {
                settings.remove(SLOTS[i]);
                VibeFabric.saveSettings();
                sound(.9f);
            } else choose(item);
            return true;
        }
        if (chosen != null && pointerX >= detailLeft()) {
            int bottom = TOP + gridHeight();
            if (over(detailLeft() + 12, bottom - 52, DETAIL - 24, 20)) toggle();
            else if (over(detailLeft() + 12, bottom - 28, DETAIL - 24, 20)) { inspecting = true; sound(1); }
            else dragging = true;
            return true;
        }
        if (pointerY >= TOP && pointerY < viewH - 8) for (int i = 0; i < items.size(); i++) {
            if (!over(gridLeft() + i % columns() * (cardWidth() + 6), TOP + i / columns() * (CARD_H + 6) - scroll, cardWidth(), CARD_H)) continue;
            boolean again = twice && items.get(i).equals(chosen);
            choose(items.get(i));
            if (again) toggle();
            return true;
        }
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!dragging) return false;
        yaw += (float)(dx / scale) * .8f;
        pitch = Math.clamp(pitch + (float)(dy / scale) * .8f, -80, 80);
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        dragging = false;
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll = Math.clamp(scroll - (int)(dy * 32), 0, limit());
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == KEY_ESCAPE && inspecting) { inspecting = false; return true; }
        if (event.key() == KEY_ESCAPE || event.key() == KEY_I) { onClose(); return true; }
        if (event.key() == KEY_E && chosen != null) { toggle(); return true; }
        return super.keyPressed(event);
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
