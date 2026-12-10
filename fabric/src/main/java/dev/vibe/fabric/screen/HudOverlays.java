package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.HudLayout.Element;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2f;

/** Styling and positioning for native overlays. Inventory items and chat input remain native. */
public final class HudOverlays {
    private static GuiGraphicsExtractor chatGraphics;
    private static int chatLeft, chatTop, chatRight, chatBottom, chatOpacity;

    private HudOverlays() { }

    public static boolean active(Element element) {
        Minecraft client = Minecraft.getInstance();
        return element.enabled() && client.player != null && !(client.gui.screen() instanceof HudEditor);
    }

    public static int chatWidth() { return VibeFabric.HUD.chatWidth.number(); }
    public static int chatHeight() { return VibeFabric.HUD.chatHeight.number(); }
    public static boolean longerHistory() { return VibeFabric.HUD.chat.enabled() && VibeFabric.HUD.chatHistory.on(); }
    public static boolean toggleTab() { return VibeFabric.HUD.tabToggle.on(); }
    public static boolean animateTab() { return VibeFabric.HUD.smoothTab.on(); }

    public static void pushPosition(GuiGraphicsExtractor graphics, Element element, int baselineX, int baselineY) {
        graphics.pose().pushMatrix().translate(element.x(graphics.guiWidth()), element.y(graphics.guiHeight()))
                .scale(element.scale()).translate(-baselineX, -baselineY);
    }

    public static void chatPosition(Matrix3x2f pose, int height) {
        Element chat = VibeFabric.HUD.chat;
        int width = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        float y = chat.bottomAnchored() ? -8 : chat.y(height) + chatHeight() * chat.scale() - (height - 40);
        pose.translate(chat.x(width), y);
    }

    public static void beginChat(GuiGraphicsExtractor graphics) {
        chatGraphics = graphics;
        chatTop = Integer.MAX_VALUE;
        chatBottom = Integer.MIN_VALUE;
        chatOpacity = 0;
    }

    public static boolean collectChatRow(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color) {
        if (graphics != chatGraphics || left != -4) return false;
        chatLeft = left;
        chatRight = right;
        chatTop = Math.min(chatTop, top);
        chatBottom = Math.max(chatBottom, bottom);
        chatOpacity = Math.max(chatOpacity, color >>> 24);
        return true;
    }

    public static void endChatRows() {
        var graphics = chatGraphics;
        chatGraphics = null;
        if (graphics == null || chatBottom <= chatTop || chatOpacity == 0) return;
        int opacity = VibeFabric.HUD.smoothChat.on() ? Math.min(205, 2 * chatOpacity) : 180;
        fill(graphics, VibeFabric.HUD.chat, chatLeft, chatTop - 2, chatRight - chatLeft, chatBottom - chatTop + 4, opacity);
    }

    public static void chatInput(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        fill(graphics, VibeFabric.HUD.chat, x, y, width, height, 220);
    }

    public static void tabBackground(GuiGraphicsExtractor graphics, int x, int y, int w, int h, boolean row) {
        if (row) {
            graphics.fill(x, y, x + w, y + h, 0x25101927);
            return;
        }
        fill(graphics, VibeFabric.HUD.tab, x - 4, y - 3, w + 8, h + 6, 235);
    }

    public static void hotbarLayer(GuiGraphicsExtractor graphics, int x, int y, int w, int h, boolean selected) {
        Element element = VibeFabric.HUD.hotbar;
        if (selected) {
            int color = element.theme().equals("Fortnite") ? 0xff70bcff : Glass.activeAccent(theme(element));
            graphics.fill(x + 2, y + h - 4, x + w - 3, y + h - 2, color);
            graphics.fill(x + 2, y + 3, x + w - 3, y + h - 4, 0x331b7cb8);
        } else {
            fill(graphics, element, x, y, w, h, 221);
            if (w == 182) for (int i = 1; i < 9; i++) {
                graphics.fill(x + 1 + i * 20, y + 4, x + 2 + i * 20, y + h - 4, 0x32ffffff);
            }
        }
    }

    public static void fancyHealth(GuiGraphicsExtractor graphics, int x, int y, int width, int rows) {
        Glass.field(graphics, Glass.Theme.LIQUIDGLASS, x - 3, y - 2 - (rows - 1) * 9, width + 6, 13 + (rows - 1) * 9, false);
    }

    public static void fortniteHealth(GuiGraphicsExtractor graphics, int x, int y,
                                      float health, float maxHealth, float absorption, int hunger) {
        float hp = Math.clamp(health / Math.max(1, maxHealth), 0, 1);
        graphics.fill(x, y, x + 85, y + 7, 0xcf294236);
        graphics.fill(x, y, x + Math.round(85 * hp), y + 7, 0xff5cca63);
        if (absorption > 0) {
            graphics.fill(x, y - 5, x + 85, y - 1, 0xb72d4768);
            graphics.fill(x, y - 5, x + Math.round(85 * Math.clamp(absorption / maxHealth, 0, 1)), y - 1, 0xff68b0ff);
        }
        graphics.fill(x + 97, y, x + 182, y + 7, 0xcf5d4336);
        graphics.fill(x + 182 - Math.round(85 * hunger / 20f), y, x + 182, y + 7, 0xffefa053);
    }

    public static int healthTint(Identifier sprite) {
        String path = sprite.getPath();
        if (path.contains("container") || path.contains("poison") || path.contains("wither")
                || path.contains("absorbing") || path.contains("frozen")) return 0xffffffff;
        return path.startsWith("hud/heart/") ? 0xffff99ad : 0xffffcb91;
    }

    static void preview(GuiGraphicsExtractor graphics, Minecraft client, Element element) {
        switch (element.name) {
            case "Custom Chat" -> {
                fill(graphics, element, 0, element.baseHeight() - 34, element.baseWidth(), 34, 190);
                graphics.text(client.font, "Alex: Anyone up for a game?", 5, element.baseHeight() - 29, 0xffdeeaff, true);
                graphics.text(client.font, "Steve: Ready when you are.", 5, element.baseHeight() - 16, 0xffdeeaff, true);
            }
            case "Custom Hotbar" -> {
                if (element.theme().equals("Minecraft")) graphics.blitSprite(GuiPipeline.TEXTURED, sprite("hotbar"), 0, 0, 182, 22);
                else hotbarLayer(graphics, 0, 0, 182, 22, false);
                hotbarLayer(graphics, 0, 0, 23, 22, true);
                if (client.level == null) break;
                var items = new net.minecraft.world.item.Item[] {
                        Items.DIAMOND_SWORD, Items.BOW, Items.OAK_PLANKS, Items.GOLDEN_APPLE, Items.WATER_BUCKET
                };
                for (int i = 0; i < items.length; i++) graphics.fakeItem(new ItemStack(items[i]), 3 + i * 20, 3);
            }
            case "Custom Health" -> {
                if (element.theme().equals("Fortnite")) fortniteHealth(graphics, 0, 9, 16, 20, 4, 16);
                else {
                    if (element.theme().equals("Fancy")) {
                        Glass.field(graphics, Glass.Theme.LIQUIDGLASS, 0, 6, 81, 13, false);
                        Glass.field(graphics, Glass.Theme.LIQUIDGLASS, 101, 6, 81, 13, false);
                    }
                    for (int i = 0; i < 10; i++) {
                        graphics.blitSprite(GuiPipeline.TEXTURED, sprite("heart/" + (i < 8 ? "full" : "container")), i * 8, 8, 9, 9);
                        graphics.blitSprite(GuiPipeline.TEXTURED, sprite(i < 8 ? "food_full" : "food_empty"), 173 - i * 8, 8, 9, 9);
                    }
                }
            }
            case "Custom Tab" -> {
                fill(graphics, element, 0, 0, element.baseWidth(), 44, 205);
                graphics.text(client.font, "Alex", 8, 7, 0xffffffff, true);
                graphics.text(client.font, "Steve", 8, 18, 0xffffffff, true);
                graphics.text(client.font, "34 ms", element.baseWidth() - 40, 7, 0xff8be1a2, true);
                graphics.text(client.font, "48 ms", element.baseWidth() - 40, 18, 0xff8be1a2, true);
            }
            default -> { }
        }
    }

    private static Identifier sprite(String path) { return Identifier.withDefaultNamespace("hud/" + path); }

    private static Glass.Theme theme(Element element) {
        return switch (element.theme()) {
            case "Fortnite" -> Glass.Theme.VIBE;
            case "None", "Minecraft" -> Glass.Theme.MINIMALISTIC;
            default -> Glass.Theme.from(element.theme());
        };
    }

    private static void fill(GuiGraphicsExtractor graphics, Element element, int x, int y, int w, int h, int opacity) {
        if (w <= 1 || h <= 1 || element.theme().equals("None")) return;
        var theme = theme(element);
        if (theme == Glass.Theme.LAVALAMP && opacity >= 140) {
            LegacyMenuPaint.glass(graphics, x, y, w, h, Glass.activeAccent(theme), false, .18f);
        } else {
            int tint = opacity << 24 | (theme.canvas & 0x00ffffff);
            graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, tint);
            graphics.fill(x + 3, y + h - 2, x + w - 3, y + h - 1, (opacity / 2 << 24) | (theme.accent & 0x00ffffff));
        }
    }
}
