package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Styles only native drawing operations. Slot widgets, menus, tooltips and clicks stay vanilla. */
public final class ThemedContainers {
    final HudLayout.Element element = new HudLayout.Element("Custom GUIs", -1, -2, 176, 166, false,
            "Lavalamp", "Lavalamp", "LiquidGlass", "Vibe", "Skeet");
    private final Option slotOpacity = Option.number("Slot opacity", 16, 0, 100, 4);
    private final Option outline = Option.toggle("Slot outline", true);
    private final Option effects = Option.toggle("Theme potion effects", true);
    private final Option details = Option.number("Vanilla details", 12, 0, 60, 4);
    private static final String TEXTURES = "textures/gui/container/";

    private final Option inventory = Option.toggle("Inventory", true);
    private final Option chest = Option.toggle("Chests and shulkers", true);
    private final Option workstations = Option.toggle("Workstations", true);
    private final Option storage = Option.toggle("Hoppers and dispensers", true);
    private final Option other = Option.toggle("Other containers", true);
    private final List<Option> options = List.of(inventory, chest, workstations, storage, other, slotOpacity, outline, effects, details);

    List<Option> options() { return options; }

    public static boolean active(Screen screen) {
        return VibeFabric.HUD.containers.eligible(screen);
    }

    private boolean eligible(Screen screen) {
        if (!element.enabled() || !(screen instanceof AbstractContainerScreen<?>) || screen instanceof CreativeModeInventoryScreen) return false;
        if (screen instanceof InventoryScreen) return inventory.on();
        return switch (screen.getClass().getSimpleName()) {
            case "ContainerScreen", "ShulkerBoxScreen" -> chest.on();
            case "HopperScreen", "DispenserScreen" -> storage.on();
            case "CraftingScreen", "FurnaceScreen", "BlastFurnaceScreen", "SmokerScreen", "BrewingStandScreen",
                    "AnvilScreen", "GrindstoneScreen", "SmithingScreen", "EnchantmentScreen", "CrafterScreen",
                    "LoomScreen", "StonecutterScreen", "CartographyTableScreen" -> workstations.on();
            default -> other.on();
        };
    }

    public static boolean backdrop(GuiGraphicsExtractor graphics, GuiPipeline pipeline, Identifier texture,
                                   int x, int y, float u, float v, int width, int height, int sw, int sh) {
        var settings = VibeFabric.HUD.containers;
        if (!texture.getNamespace().equals("minecraft") || !texture.getPath().startsWith(TEXTURES)
                || width < 138 || height < 30 || !active(Minecraft.getInstance().gui.screen())) return false;
        settings.surface(graphics, x, y, width, height);
        if (settings.details.number() > 0) graphics.blit(pipeline, texture, x, y, u, v, width, height, sw, sh,
                whiteAlpha(settings.details.number()));
        return true;
    }

    public static boolean effectBackdrop(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int width, int height) {
        var settings = VibeFabric.HUD.containers;
        if (!sprite.getNamespace().equals("minecraft") || !sprite.getPath().startsWith("container/inventory/effect_background")
                || !settings.effects.on() || !active(Minecraft.getInstance().gui.screen())) return false;
        settings.surface(graphics, x, y, width, height);
        return true;
    }

    public static int textColor(int color) {
        int rgb = color & 0x00ffffff;
        if (rgb == 0x404040 && active(Minecraft.getInstance().gui.screen())) return Glass.TEXT;
        return color;
    }

    public static void slot(GuiGraphicsExtractor graphics, int x, int y) {
        if (active(Minecraft.getInstance().gui.screen())) VibeFabric.HUD.containers.drawSlot(graphics, x, y);
    }

    private void drawSlot(GuiGraphicsExtractor graphics, int x, int y) {
        if (outline.on()) Glass.round(graphics, x - 1, y - 1, 18, 18, 2, 0x3662849a);
        if (slotOpacity.number() > 0) Glass.round(graphics, x, y, 16, 16, 2, whiteAlpha(slotOpacity.number()) & 0xff0a131a);
    }

    private void surface(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        var theme = Glass.Theme.from(element.theme());
        if (theme == Glass.Theme.LAVALAMP) Glass.panel(graphics, theme, x, y, width, height);
        else Glass.field(graphics, theme, x, y, width, height, false);
    }

    void preview(GuiGraphicsExtractor graphics, Minecraft client) {
        surface(graphics, 0, 0, 176, 166);
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) drawSlot(graphics, 8 + col * 18, 84 + row * 18);
        for (int col = 0; col < 9; col++) drawSlot(graphics, 8 + col * 18, 142);
        for (int row = 0; row < 4; row++) drawSlot(graphics, 8, 8 + row * 18);
        for (int row = 0; row < 2; row++) for (int col = 0; col < 2; col++) drawSlot(graphics, 88 + col * 18, 26 + row * 18);
        drawSlot(graphics, 144, 36);
        graphics.text(client.font, "Crafting", 88, 10, Glass.TEXT, false);
        graphics.text(client.font, "→", 127, 39, Glass.MUTED, false);
        if (client.level != null) {
            graphics.item(new ItemStack(Items.DIAMOND_CHESTPLATE), 8, 26);
            var samples = List.of(Items.DIAMOND_SWORD, Items.BOW, Items.GOLDEN_APPLE, Items.BREAD, Items.ENDER_PEARL);
            for (int i = 0; i < samples.size(); i++) graphics.item(new ItemStack(samples.get(i)), 8 + i * 18, 142);
        }
    }

    private static int whiteAlpha(int percent) { return Math.round(255 * percent / 100f) << 24 | 0x00ffffff; }
}
