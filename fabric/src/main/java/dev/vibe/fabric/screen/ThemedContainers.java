package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.OverlaySettings;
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
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii");
    private final OverlaySettings.Containers settings = new OverlaySettings.Containers(setting -> setting);
    private static final String TEXTURES = "textures/gui/container/";

    private final List<Option> options = settings.all.stream().map(Option::legacy).toList();

    List<Option> options() { return options; }

    public static boolean active(Screen screen) {
        return VibeFabric.HUD.containers.eligible(screen);
    }

    static boolean inventoryHighlight(Screen screen) {
        return VibeFabric.HUD.containers.settings.inventoryHighlight.isEnabled() && active(screen);
    }

    public static float requestedScale(Screen screen) {
        return active(screen) ? VibeFabric.HUD.containers.settings.inventoryScale.getFloat() / 100 : 1;
    }

    private boolean eligible(Screen screen) {
        if (!element.enabled() || !(screen instanceof AbstractContainerScreen<?>) || screen instanceof CreativeModeInventoryScreen) return false;
        String kind = switch (screen.getClass().getSimpleName()) {
            case "InventoryScreen" -> "Inventory";
            case "ContainerScreen", "ShulkerBoxScreen" -> "Chests";
            case "CraftingScreen", "CrafterScreen" -> "Crafting";
            case "FurnaceScreen", "BlastFurnaceScreen", "SmokerScreen" -> "Furnaces";
            case "DispenserScreen" -> "Dispensers";
            case "HopperScreen" -> "Hoppers";
            case "BrewingStandScreen" -> "Brewing";
            case "AnvilScreen" -> "Anvils";
            case "EnchantmentScreen" -> "Enchanting";
            case "MerchantScreen" -> "Trading";
            case "BeaconScreen" -> "Beacons";
            default -> null;
        };
        return kind != null && settings.screens.isSelected(kind);
    }

    public static boolean reserveEffectSpace(Screen screen) {
        var client = Minecraft.getInstance();
        return screen instanceof InventoryScreen && active(screen) && !VibeFabric.HUD.containers.settings.centerInventory.isEnabled()
                && client.player != null && client.player.getActiveEffects().stream().anyMatch(effect -> effect.showIcon());
    }

    public static boolean backdrop(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height) {
        var settings = VibeFabric.HUD.containers;
        var screen = Minecraft.getInstance().gui.screen();
        if (!texture.getNamespace().equals("minecraft") || !texture.getPath().startsWith(TEXTURES)
                || width < 138 || height < 30 || !active(screen)) return false;
        settings.surface(graphics, x, y, width, height, screen instanceof InventoryScreen ? "Inventory"
                : dev.vibe.fabric.module.NameProtect.shown(screen.getTitle()).getString());
        return true;
    }

    public static boolean effectBackdrop(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int width, int height) {
        var containers = VibeFabric.HUD.containers;
        if (!sprite.getNamespace().equals("minecraft") || !sprite.getPath().startsWith("container/inventory/effect_background")
                || !active(Minecraft.getInstance().gui.screen())) return false;
        if (containers.element.xp()) {
            graphics.fill(x, y, x + width, y + height, 0xff17386d);
            XpTheme.bevel(graphics, x, y, width, height, false);
        } else if (Wii.on(containers.element)) {
            Wii.channel(graphics, x, y, width, height, Wii.SLATE, 1);
        } else HudOverlays.panel(graphics, containers.element, containers.settings, x, y, width, height, 1);
        return true;
    }

    public static int textColor(int color) {
        int rgb = color & 0x00ffffff;
        if (!active(Minecraft.getInstance().gui.screen())) return color;
        if (VibeFabric.HUD.containers.element.xp() || Wii.on(VibeFabric.HUD.containers.element)) return color;
        var settings = VibeFabric.HUD.containers.settings;
        return switch (rgb) {
            case 0x404040 -> settings.text.getArgb();
            case 0x808080 -> ClickThemeDesign.mix(settings.background.getArgb() | 0xff000000, settings.text.getArgb(), .55f);
            default -> color;
        };
    }

    public static void slot(GuiGraphicsExtractor graphics, int x, int y) {
        if (active(Minecraft.getInstance().gui.screen())) VibeFabric.HUD.containers.drawSlot(graphics, x + 1, y + 1);
    }

    private void drawSlot(GuiGraphicsExtractor graphics, int x, int y) {
        if (element.xp()) {
            XpTheme.slot(graphics, x, y);
            return;
        }
        if (Wii.on(element)) {
            Wii.slot(graphics, x - 1, y - 1, 18);
            return;
        }
        Glass.round(graphics, x - 1, y - 1, 18, 18, 2, settings.slots.getArgb());
        if (settings.slotOutline.isEnabled()) graphics.outline(x - 1, y - 1, 18, 18, settings.slotBorder.getArgb());
    }

    private void surface(GuiGraphicsExtractor graphics, int x, int y, int width, int height, String title) {
        if (element.xp()) {
            XpTheme.window(graphics, title, x - XpTheme.BORDER, y - XpTheme.TITLE, width, height, true);
            return;
        }
        if (Wii.on(element)) {
            Wii.panel(graphics, x, y, width, height);
            return;
        }
        HudOverlays.panel(graphics, element, settings, x, y, width, height, 1);
    }

    void calculator(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        if (element.xp())
            XpTheme.window(graphics, "Calculator", x - XpTheme.BORDER, y - XpTheme.TITLE, width, height, true);
        else surface(graphics, x, y, width, height, "");
    }

    void preview(GuiGraphicsExtractor graphics, Minecraft client) {
        surface(graphics, 0, 0, 176, 166, "Inventory");
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) drawSlot(graphics, 8 + col * 18, 84 + row * 18);
        for (int col = 0; col < 9; col++) drawSlot(graphics, 8 + col * 18, 142);
        for (int row = 0; row < 4; row++) drawSlot(graphics, 8, 8 + row * 18);
        for (int row = 0; row < 2; row++) for (int col = 0; col < 2; col++) drawSlot(graphics, 88 + col * 18, 26 + row * 18);
        drawSlot(graphics, 144, 36);
        graphics.text(client.font, "Crafting", 86, 10, element.xp() ? XpTheme.INK : Wii.on(element) ? Wii.INK : settings.text.getArgb(), !element.xp() && !Wii.on(element) && settings.shadow.isEnabled());
        int color = settings.accent.getArgb();
        HudPrimitives.line(graphics, 131, 42, 140, 42, 1.5f, color);
        if (client.level != null) {
            graphics.item(new ItemStack(Items.DIAMOND_CHESTPLATE), 8, 26);
            var samples = List.of(Items.DIAMOND_SWORD, Items.BOW, Items.GOLDEN_APPLE, Items.BREAD, Items.ENDER_PEARL);
            for (int i = 0; i < samples.size(); i++) graphics.item(new ItemStack(samples.get(i)), 8 + i * 18, 142);
        }
    }

}
