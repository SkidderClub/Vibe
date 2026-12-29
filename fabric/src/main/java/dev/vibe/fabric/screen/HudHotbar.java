package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.HotbarSwitches;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.render.HotbarItemGlow;
import dev.vibe.hud.OverlaySettings;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class HudHotbar {
    private final OverlaySettings.Hotbar settings = new OverlaySettings.Hotbar(setting -> setting);
    final List<Option> options = settings.all.stream().map(Option::legacy).toList();
    final HudLayout.Element element = new HudLayout.Element("Custom Hotbar", -1, -1, 182, 22, false,
            "Vibe", "Minecraft", "Fortnite", "Skeet", "Vibe", "LiquidGlass", "Lavalamp", "Windows 8", "Wii");
    private final HudTween selectionTween = new HudTween();
    private Player owner;
    private float selection;
    private long selectionAt;

    public static boolean active() { return HudOverlays.active(VibeFabric.HUD.hotbar); }

    public static void render(GuiGraphicsExtractor graphics, Player player, int nameTicks) {
        var client = Minecraft.getInstance();
        HudHotbar hotbar = VibeFabric.HUD.customHotbar;
        var layout = hotbar.measure(client, false);
        var element = hotbar.element;
        graphics.pose().pushMatrix().translate(element.x(graphics.guiWidth()), element.y(graphics.guiHeight())).scale(element.scale());
        try { hotbar.draw(graphics, client, player, layout, nameTicks, false); }
        finally { graphics.pose().popMatrix(); }
    }

    void measurePreview(Minecraft client) { measure(client, true); }
    void preview(GuiGraphicsExtractor g, Minecraft client) { draw(g, client, client.player, measure(client, true), 40, true); }

    private Layout measure(Minecraft client, boolean preview) {
        boolean vanilla = element.theme().equals("Minecraft");
        boolean xp = settings.experience.isEnabled() && (preview || client.gameMode != null
                && (client.gameMode.hasExperience() || client.player != null && client.player.jumpableVehicle() != null));
        int size = vanilla ? 20 : settings.slotSize.getInt(), gap = vanilla ? 0 : settings.gap.getInt(), pad = vanilla ? 1 : 5;
        int caption = !vanilla && settings.numbers.isEnabled() ? 10 : 0;
        int width = vanilla ? 182 : 2 * pad + 9 * size + 8 * gap;
        int first = pad, stride = size + gap;
        if (element.xp()) {
            pad = 3;
            int viewport = MenuScale.hudWidth();
            int minimum = XpTheme.START + XpTheme.TRAY + 31 + 9 * 18;
            element.fitTaskbar(viewport, minimum);
            width = Math.max(minimum, Math.round(viewport / element.scale()));
            int space = width - XpTheme.START - XpTheme.TRAY - 31;
            stride = space / 9;
            gap = Math.min(gap, stride - 18);
            first = XpTheme.START + 4 + (space - stride * 9) / 2;
        }
        int height = (vanilla ? 22 : size + 2 * pad + caption) + (xp ? 14 : 0);
        element.setSize(width, height);
        return new Layout(vanilla, size, gap, pad, xp ? 14 : 0, width, height, first, stride);
    }

    private void draw(GuiGraphicsExtractor g, Minecraft client, Player player, Layout layout, int nameTicks, boolean preview) {
        int selected = player == null ? 0 : player.getInventory().getSelectedSlot();
        int y = layout.extra, pad = layout.pad, stride = layout.stride;
        boolean desktop = element.xp();
        int buttonWidth = stride - layout.gap;
        boolean labels = desktop && buttonWidth >= 48;
        int first = desktop ? layout.first + (labels ? 3 - (layout.size - 16) / 2 : (buttonWidth - layout.size) / 2) : pad;
        ItemStack[] stacks = new ItemStack[9];
        List<net.minecraft.world.item.Item> samples = preview && client.level != null
                ? List.of(Items.DIAMOND_SWORD, Items.BOW, Items.GOLDEN_APPLE, Items.ENDER_PEARL, Items.DIAMOND_PICKAXE) : List.of();
        for (int i = 0; i < stacks.length; i++) {
            var actual = player == null ? ItemStack.EMPTY : player.getInventory().getItem(i);
            stacks[i] = actual.isEmpty() && i < samples.size() ? new ItemStack(samples.get(i), i == 2 ? 8 : i == 3 ? 16 : 1) : actual;
        }
        boolean fortnite = element.theme().equals("Fortnite");
        float selectedIndex = preview ? selected : selectedPosition(player, selected);
        if (layout.vanilla) g.blitSprite(GuiPipeline.TEXTURED, sprite("hotbar"), 0, y, 182, 22);
        else if (desktop) {
            XpTheme.taskbar(g, 0, y, layout.width, layout.height - y, false);
            for (int i = 0; i < 9; i++) {
                int x = layout.first + i * stride;
                XpTheme.task(g, x, y + pad, buttonWidth, layout.size, Math.round(selectedIndex) == i);
                if (settings.numbers.isEnabled()) {
                    String label = client.options.keyHotbarSlots[i].getTranslatedKeyMessage().getString();
                    XpTheme.SMALL.centered(g, label, x, y + pad + layout.size, buttonWidth, 10, -1);
                }
            }
        }
        else {
            boolean wii = Wii.on(element);
            if (wii) Wii.hotbar(g, y, layout.width, layout.height - y);
            else if (fortnite) Glass.round(g, 0, y, layout.width, layout.height - y, settings.radius.getInt(), settings.background.getArgb());
            else HudOverlays.panel(g, element, settings, 0, y, layout.width, layout.height - y, 1);
            for (int i = 0; i < 9; i++) {
                int x = pad + i * stride, slotY = y + pad;
                int color = fortnite ? rarity(stacks[i]) : settings.empty.getArgb();
                if (wii) Wii.slot(g, x, slotY, layout.size);
                else Glass.round(g, x, slotY, layout.size, layout.size, fortnite ? 1 : 3,
                        fortnite ? ClickThemeDesign.alpha(color, 145) : color);
                if (fortnite) g.fill(x, slotY + layout.size - 3, x + layout.size, slotY + layout.size, color);
                if (settings.numbers.isEnabled()) {
                    var label = client.options.keyHotbarSlots[i].getTranslatedKeyMessage();
                    g.text(client.font, label, x + (layout.size - client.font.width(label)) / 2, slotY + layout.size + 2, wii ? Wii.INK : settings.text.getArgb(), !wii && settings.shadow.isEnabled());
                }
            }
        }
        float selectionX = first + selectedIndex * stride;
        boolean glow = settings.selectionStyle.is("Glow");
        int selectedColor = settings.selected.getArgb();
        if (!glow && !desktop) select(g, selectionX, y + pad, layout, selectedColor, false);
        else if (glow && stacks[selected].isEmpty()) {
            int blank = desktop ? layout.first + (buttonWidth - layout.size) / 2 : first;
            emptyGlow(g, blank + selected * stride, y + pad, layout.size, selectedColor);
        }
        for (int i = 0; i < stacks.length; i++) {
            var stack = stacks[i];
            if (stack.isEmpty()) continue;
            int sx = first + i * stride, ix = sx + (layout.size - 16) / 2, iy = y + pad + (layout.size - 16) / 2;
            if (labels) {
                String label = dev.vibe.fabric.module.NameProtect.shown(stack.getHoverName()).getString();
                int room = buttonWidth - 24;
                if (XpTheme.SMALL.width(label) > room && label.contains(" "))
                    label = label.substring(label.lastIndexOf(' ') + 1);
                ClickThemeDesign.left(g, XpTheme.SMALL, label, ix + 19, y + pad, room, layout.size, -1);
            }
            if (glow && i == selected) HotbarItemGlow.item(g, stack, ix, iy, selectedColor);
            else g.item(stack, ix, iy);
            drawCooldown(g, client, player, stack, ix, iy);
            if (settings.counts.isEnabled() && stack.getCount() != 1) {
                String count = Integer.toString(stack.getCount());
                g.text(client.font, count, ix + 17 - client.font.width(count), iy + 9, 0xffffffff, true);
            }
            if (settings.durability.isEnabled() && stack.isDamaged()) {
                int start = desktop ? ix : sx + 2, bw = desktop ? 16 : layout.size - 4, barY = y + pad + layout.size - 2;
                g.fill(start, barY, start + bw, barY + 1, 0xb0000000);
                int filled = Math.round(bw * (1 - stack.getDamageValue() / (float)stack.getMaxDamage()));
                if (filled > 0) g.fill(start, barY, start + filled, barY + 1, settings.accent.getArgb());
            }
        }
        if (!preview) {
            VibeFabric.MODULES.client.dropConfirmation.drawHotbar(g, first, y + pad, layout.size, stride);
            var highlight = HotbarSwitches.highlight(client);
            if (highlight != null) select(g, first + highlight.slot() * stride, y + pad, layout, highlight.color(), true);
            drawOffhand(g, player, layout);
            drawAttackIndicator(g, client, player, layout);
        }
        if (layout.extra > 0) experience(g, client, player, layout, preview);
        if (settings.itemName.isEnabled() && nameTicks > 0 && !stacks[selected].isEmpty()) {
            var title = dev.vibe.fabric.module.NameProtect.shown(stacks[selected].getHoverName());
            int alpha = Math.min(settings.text.getAlpha(), nameTicks * 256 / 10);
            g.text(client.font, title, (layout.width - client.font.width(title)) / 2, -12,
                    ClickThemeDesign.alpha(settings.text.getArgb(), alpha), settings.shadow.isEnabled());
        }
    }

    private float selectedPosition(Player player, int slot) {
        long now = System.nanoTime();
        if (selectionAt == 0 || player != owner || !settings.animate.isEnabled()) {
            selection = slot;
            selectionTween.snap(slot);
        } else if (settings.selectionEase.is("Exponential")) {
            double elapsed = Math.clamp((now - selectionAt) / 1e9, 0, .1);
            selection += (slot - selection) * (float)(1 - Math.exp(-elapsed * settings.selectionSpeed.getDouble()));
            selectionTween.snap(selection);
        } else selection = selectionTween.update(slot, now / 1_000_000, 4000 / settings.selectionSpeed.getFloat(), settings.selectionEase.getValue());
        selectionAt = now;
        owner = player;
        return selection;
    }

    private void emptyGlow(GuiGraphicsExtractor g, int x, int y, int size, int color) {
        int radius = settings.selectionRadius.getInt();
        ClickThemeDesign.lavaHalo(g, x, y, size, size, radius, color, 1);
        Glass.roundOutline(g, x, y, size, size, radius, 2, color);
        Glass.roundOutline(g, x, y, size, size, radius, 1, ClickThemeDesign.mix(color, 0xffffffff, .55f));
    }

    private void select(GuiGraphicsExtractor g, float x, int y, Layout layout, int color, boolean highlighting) {
        String style = highlighting ? "Outline" : settings.selectionStyle.getValue();
        if (style.equals("None")) return;
        if (style.equals("Native") && layout.vanilla) {
            g.blitSprite(GuiPipeline.TEXTURED, sprite("hotbar_selection"), Math.round(x) - 2, y - 2, 24, 23);
            return;
        }
        float padding = settings.selectionPadding.getFloat();
        int left = Math.round(x - padding), top = Math.round(y - padding), size = Math.round(layout.size + padding * 2);
        int radius = settings.selectionRadius.getInt();
        float thickness = settings.selectionWidth.getFloat();
        if (settings.selectionGlow.isEnabled())
            ClickThemeDesign.lavaHalo(g, left, top, size, size, radius, color, settings.selectionGlowStrength.getFloat());
        if (style.equals("Fill") || style.equals("Fill and Outline"))
            Glass.round(g, left, top, size, size, radius, settings.selectionFill.getArgb());
        if (style.equals("Underline"))
            Glass.round(g, left, top + size - Math.round(thickness), size, Math.round(thickness), 1, color);
        else if (!style.equals("Fill"))
            Glass.roundOutline(g, left, top, size, size, radius, thickness, color);
    }

    private static void drawAttackIndicator(GuiGraphicsExtractor g, Minecraft client, Player player, Layout layout) {
        if (client.options.attackIndicator().get() != net.minecraft.client.AttackIndicatorStatus.HOTBAR
                || player == null || client.player == null) return;
        float strength = client.player.getAttackStrengthScale(0);
        if (strength >= 1) return;
        int x = player.getMainArm() == HumanoidArm.RIGHT ? layout.width + 6 : -22;
        int y = layout.extra + layout.pad + (layout.size - 18) / 2;
        if (layout.first != layout.pad) {
            x = layout.width - XpTheme.TRAY - 22;
            if (!player.getOffhandItem().isEmpty()) y = layout.extra - 19;
        }
        int fill = Math.clamp((int)(19 * strength), 0, 18);
        g.blitSprite(GuiPipeline.TEXTURED, sprite("hotbar_attack_indicator_background"), x, y, 18, 18);
        if (fill > 0) g.blitSprite(GuiPipeline.TEXTURED, sprite("hotbar_attack_indicator_progress"),
                18, 18, 0, 18 - fill, x, y + 18 - fill, 18, fill);
    }

    private void drawOffhand(GuiGraphicsExtractor g, Player player, Layout layout) {
        if (player == null || player.getOffhandItem().isEmpty()) return;
        if (element.xp()) {
            int x = layout.width - XpTheme.TRAY - 22, y = layout.extra + layout.pad + (layout.size - 16) / 2;
            XpTheme.task(g, x - 2, y - 2, 20, 20, false);
            g.item(player.getOffhandItem(), x, y);
            if (settings.counts.isEnabled() || settings.durability.isEnabled())
                g.itemDecorations(Minecraft.getInstance().font, player.getOffhandItem(), x, y);
            else drawCooldown(g, Minecraft.getInstance(), player, player.getOffhandItem(), x, y);
            return;
        }
        boolean left = player.getMainArm() == HumanoidArm.RIGHT;
        // Vanilla's offhand sprites include the gap to the hotbar: 29 px wide, item at 3 (left) or 10 (right).
        int x = layout.vanilla ? left ? -28 : layout.width + 8
                : left ? -layout.size - layout.pad - 6 : layout.width + layout.pad + 6, y = layout.extra;
        if (layout.vanilla) g.blitSprite(GuiPipeline.TEXTURED, sprite(left ? "hotbar_offhand_left" : "hotbar_offhand_right"), left ? -29 : layout.width, y - 1, 29, 24);
        else {
            // Match the hotbar's outer padding and the slot's item area exactly.
            HudOverlays.panel(g, element, settings, x - layout.pad, y,
                    layout.size + 2 * layout.pad, layout.size + 2 * layout.pad, 1);
            int background = element.theme().equals("Fortnite") ? rarity(player.getOffhandItem()) : settings.empty.getArgb();
            if (Wii.on(element)) Wii.slot(g, x, y + layout.pad, layout.size);
            else Glass.round(g, x, y + layout.pad, layout.size, layout.size, 3, background);
        }
        int ix = x + (layout.size - 16) / 2, iy = y + layout.pad + (layout.size - 16) / 2;
        g.item(player.getOffhandItem(), ix, iy);
        if (settings.counts.isEnabled() || settings.durability.isEnabled())
            g.itemDecorations(Minecraft.getInstance().font, player.getOffhandItem(), ix, iy);
        else drawCooldown(g, Minecraft.getInstance(), player, player.getOffhandItem(), ix, iy);
    }

    private static void drawCooldown(GuiGraphicsExtractor g, Minecraft client, Player player, ItemStack stack, int x, int y) {
        if (player == null) return;
        float progress = player.getCooldowns().getCooldownPercent(stack, client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
        if (progress <= 0) return;
        int top = y + (int)Math.floor(16 * (1 - progress));
        g.fill(x, top, x + 16, y + 16, 0x7fffffff);
    }

    private void experience(GuiGraphicsExtractor g, Minecraft client, Player player, Layout layout, boolean preview) {
        boolean riding = client.player != null && client.player.jumpableVehicle() != null && !preview;
        float progress = riding ? client.player.getJumpRidingScale() : player == null ? .6f : player.experienceProgress;
        int level = player == null ? 17 : player.experienceLevel;
        int color = riding ? settings.selected.getArgb() : settings.experienceColor.getArgb();
        int width = layout.width - 2 * layout.pad;
        g.fill(layout.pad, 10, layout.pad + width, 13, settings.empty.getArgb());
        g.fill(layout.pad, 10, layout.pad + Math.round(width * Math.clamp(progress, 0, 1)), 13, color);
        if (!riding && level > 0) g.centeredText(client.font, Integer.toString(level), layout.width / 2, 0, color);
    }

    private int rarity(ItemStack stack) {
        if (stack.isEmpty()) return settings.empty.getArgb();
        return switch (stack.getRarity()) {
            case EPIC -> settings.epic.getArgb();
            case RARE -> settings.rare.getArgb();
            case UNCOMMON -> settings.uncommon.getArgb();
            default -> settings.common.getArgb();
        };
    }

    private static Identifier sprite(String name) { return Identifier.withDefaultNamespace("hud/" + name); }
    private record Layout(boolean vanilla, int size, int gap, int pad, int extra, int width, int height, int first, int stride) { }
}
