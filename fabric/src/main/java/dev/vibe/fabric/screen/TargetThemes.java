package dev.vibe.fabric.screen;

import com.mojang.authlib.GameProfile;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/** Layouts and equipment placements from the corresponding Legacy Target HUD cards. */
final class TargetThemes {
    private static final Identifier THUNDER_ART = Identifier.fromNamespaceAndPath("vibe", "targethud/thunderhack/thud.png");
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final class SampleEquipment {
        static final ItemStack[] ARMOR = {new ItemStack(Items.DIAMOND_HELMET), new ItemStack(Items.DIAMOND_CHESTPLATE),
                new ItemStack(Items.DIAMOND_LEGGINGS), new ItemStack(Items.DIAMOND_BOOTS)};
        static final ItemStack WEAPON = new ItemStack(Items.DIAMOND_SWORD);
    }

    static int baseWidth(String mode) {
        return switch (mode) {
            case "Adjust" -> 110;
            case "Zeroday" -> 184;
            case "NurikZapen" -> 137;
            case "NurikZapen Mini" -> 95;
            case "CelkaPasta" -> 160;
            case "LiquidBounce" -> 152;
            default -> 148;
        };
    }

    static int height(String mode, int width) {
        return mode.equals("NurikZapen Mini") ? Math.round(36 * width / 95f) : switch (mode) {
            case "Adjust" -> 24;
            case "Tenacity" -> 42;
            case "Rise", "Lavalamp", "LiquidGlass" -> 46;
            case "Zeroday" -> 76;
            case "Diablo" -> 45;
            case "ThunderHack" -> 50;
            case "NurikZapen" -> 48;
            case "CelkaPasta" -> 47;
            default -> 40;
        };
    }

    static boolean draw(GuiGraphicsExtractor graphics, Font font, String mode, Data data, int x, int top,
                        int width, float opacity, boolean original, boolean thunderImage, boolean percent, boolean tint) {
        if (mode.equals("Novoline") || mode.equals("Vibe") || mode.equals("Skeet") || mode.equals("LiquidGlass") || mode.equals("Lavalamp")) return false;
        int accent = original && mode.equals("Diablo") ? 0xff9000c4
                : original && mode.equals("LiquidBounce") ? 0xfffc4130 : Glass.activeAccent(Glass.Theme.LAVALAMP);
        graphics.pose().pushMatrix().translate(x, top);
        try {
            switch (mode) {
                case "Diablo" -> diablo(graphics, font, data, width, opacity, accent, tint);
                case "Adjust" -> adjust(graphics, font, data, width, opacity, accent, tint);
                case "Tenacity", "Rise" -> compact(graphics, font, mode, data, width, opacity, accent, tint);
                case "Zeroday" -> zeroday(graphics, font, data, width, opacity, accent, tint);
                case "ThunderHack" -> thunder(graphics, font, data, width, opacity, accent, thunderImage, percent, tint);
                case "NurikZapen", "NurikZapen Mini" -> nurik(graphics, font, mode.equals("NurikZapen Mini"), data, width, opacity, accent, percent, tint);
                case "CelkaPasta" -> celka(graphics, font, data, width, opacity, accent, percent, tint);
                case "LiquidBounce" -> liquidBounce(graphics, font, data, width, opacity, accent, tint);
                default -> throw new IllegalArgumentException(mode);
            }
        } finally { graphics.pose().popMatrix(); }
        return true;
    }

    private static void diablo(GuiGraphicsExtractor g, Font f, Data d, int w, float a, int c, boolean tint) {
        Glass.round(g, 0, 0, w, 45, 2, ink(0x901c1c1c, a));
        face(g, d, 5, 5, 35, a, false);
        name(g, f, d.name, 50, 8, w - 55, a);
        g.text(f, String.format(Locale.ROOT, "%.1f Blocks", d.distance), 50, 20, ink(0xffbababa, a), false);
        bar(g, 50, 31, w - 55, 9, d.ratio, c, a);
        g.centeredText(f, d.health(true), 50 + (w - 55) / 2, 31, ink(0xffffffff, a));
    }

    private static void adjust(GuiGraphicsExtractor g, Font f, Data d, int w, float a, int c, boolean tint) {
        Glass.round(g, 0, 0, w, 24, 0, ink(0xaa131313, a));
        face(g, d, 2, 2, 16, a, tint);
        name(g, f, d.name, 20, 2, w - 23, a);
        equipment(g, d, 20, 10, true, .5f, 8, a);
        float delta = d.ownHealth - d.hp - d.absorption;
        String t = String.format(Locale.ROOT, "%+.1f", delta);
        small(g, f, t, w - 3 - Math.round(f.width(t) * .75f), 12, a);
        bar(g, 2, 20, w - 4, 2, d.ratio, c, a);
    }

    private static void compact(GuiGraphicsExtractor g, Font f, String mode, Data d, int w, float a, int c, boolean tint) {
        boolean rise = mode.equals("Rise");
        Glass.round(g, 0, 0, w, rise ? 46 : 42, 8, ink(0xba1a1c23, a));
        face(g, d, 6, rise ? 8 : 5, rise ? 30 : 32, a, tint);
        String verdict = d.ownHealth >= d.hp + d.absorption ? "Winning" : "Losing";
        name(g, f, rise ? verdict + ": " + d.name : d.name, 44, rise ? 8 : 5, w - 51, a);
        String hp = d.health(!rise);
        int start = w - f.width(hp) - 8;
        g.text(f, hp, start, rise ? 25 : 17, ink(rise ? c : 0xfff4f5fa, a), false);
        bar(g, 44, 29, (rise ? start : w) - 51, rise ? 5 : 4, d.ratio, c, a);
    }

    private static void zeroday(GuiGraphicsExtractor g, Font f, Data d, int w, float a, int c, boolean tint) {
        g.fill(0, 0, w, 76, ink(0xcf1a1c23, a));
        if (d.player != null && a > .6f) {
            EntityPortraitWidget.extractEntityInInventoryFollowsMouse(g, 2, 4, 41, 69, 29, .0625f, d.player);
        } else face(g, d, 6, 21, 29, a, tint);
        name(g, f, d.name, 46, 7, w - 81, a);
        String ping = d.ping < 0 ? "— ms" : d.ping + " ms";
        small(g, f, ping, w - 6 - Math.round(f.width(ping) * .75f), 8, a);
        gauge(g, f, 57, 34, d.ratio, Math.round(d.hp + d.absorption) + "", c, a);
        gauge(g, f, 82, 34, d.hurt / 10f, Integer.toString(d.hurt), 0xffec777e, a);
        gauge(g, f, 107, 34, d.angle / 180f, Math.round(d.angle) + "°", 0xff9acfe5, a);
        g.text(f, d.ownHealth >= d.hp + d.absorption ? "Winning" : "Losing", 46, 54, ink(0xfff4f5fa, a), false);
        bar(g, 0, 74, w, 2, d.ratio, c, a);
    }

    private static void thunder(GuiGraphicsExtractor g, Font f, Data d, int w, float a, int c, boolean art, boolean percent, boolean tint) {
        Glass.round(g, 0, 0, 65, 50, 6, ink(0x8b000000, a));
        Glass.round(g, 50, 0, w - 50, 50, 6, ink(0xff000000, a));
        if (art) g.blit(GuiPipeline.TEXTURED, THUNDER_ART, 52, 2, 0, 0, w - 54, 46,
                100, 50, 100, 50, ink(0xff676767, a));
        face(g, d, 3, 3, 44, a, tint);
        name(g, f, d.name, 55, 5, w - 61, a);
        healthTrack(g, f, d, 55, 21, w - 60, 10, c, a, percent);
        equipment(g, d, 55, 34, false, .75f, 13, a);
    }

    private static void nurik(GuiGraphicsExtractor g, Font f, boolean mini, Data d, int w, float a, int c, boolean percent, boolean tint) {
        int h = height(mini ? "NurikZapen Mini" : "NurikZapen", w);
        Glass.round(g, 0, 0, w, h, mini ? 7 : 9, ink(0x658fabff, a));
        Glass.round(g, 1, 1, w - 2, h - 2, mini ? 6 : 8, ink(0xe9000000, a));
        face(g, d, 3, 3, mini ? 28 : 40, a, tint);
        int start = mini ? 37 : 48;
        name(g, f, d.name, start, 5, w - start - 4, a);
        equipment(g, d, start, mini ? 15 : 17, true, mini ? .48f : .75f, mini ? 9 : 13, a);
        healthTrack(g, f, d, start, h - 15, w - start - 5, 10, c, a, percent);
    }

    private static void celka(GuiGraphicsExtractor g, Font f, Data d, int w, float a, int c, boolean percent, boolean tint) {
        g.fillGradient(0, 0, w, 47, ink((c & 0x00ffffff) | 0xb4000000, a), ink(0xba201e38, a));
        face(g, d, 3, 3, 40, a, tint);
        name(g, f, d.name, 49, 5, w - 97, a);
        item(g, d.held(), 49, 14, .75f, a);
        for (int i = 0; i < ARMOR.length; i++) {
            int x = w - 41 + i / 2 * 20, y = 4 + i % 2 * 21;
            g.fill(x, y, x + 17, y + 17, ink(0x55000000, a));
            item(g, d.armor(i), x, y, 1, a);
        }
        healthTrack(g, f, d, 49, 30, w - 96, 10, c, a, percent);
    }

    private static void liquidBounce(GuiGraphicsExtractor g, Font f, Data d, int w, float a, int c, boolean tint) {
        Glass.round(g, 0, 0, w, 40, 4, ink(0xad000000, a));
        face(g, d, 7, 5, 25, a, tint);
        int equipped = 0;
        for (int i = 0; i < 4; i++) if (!d.armor(i).isEmpty()) equipped++;
        name(g, f, d.name, 39, 8, w - 44 - equipped * 13, a);
        int cursor = stat(g, f, 39, 22, "♥", (int)d.hp, 0xfffc4130, a);
        if (d.absorption > 0) cursor = stat(g, f, cursor, 22, "◆", (int)d.absorption, 0xffffcc69, a);
        stat(g, f, cursor, 22, "♦", d.player == null ? 20 : d.player.getArmorValue(), 0xff4677ff, a);
        int at = w - 3 - equipped * 13;
        for (int i = 0; i < 4; i++) {
            ItemStack stack = d.armor(i);
            if (stack.isEmpty()) continue;
            item(g, stack, at, 10, .72f, a);
            float durability = stack.isDamageableItem() ? 1f - stack.getDamageValue() / (float)stack.getMaxDamage() : 1f;
            int fill = Math.round(durability * 8);
            for (int step = 0; step < 8; step++)
                g.fill(at + 11, 25 - step * 2, at + 12, 26 - step * 2, ink(step < fill ? 0xff4677ff : 0x4d000000, a));
            at += 13;
        }
        bar(g, 0, 36, w, 4, d.ratio, c, a);
    }

    private static int stat(GuiGraphicsExtractor g, Font f, int x, int y, String icon, int number, int color, float a) {
        var label = Integer.toString(number);
        small(g, f, label, x, y, a);
        int next = x + Math.round(f.width(label) * .75f) + 2;
        g.text(f, icon, next, y - 1, ink(color, a), false);
        return next + 11;
    }

    private static void small(GuiGraphicsExtractor g, Font f, String label, int x, int y, float a) {
        g.pose().pushMatrix().translate(x, y).scale(.75f);
        g.text(f, label, 0, 0, ink(0xffd0d5df, a), false);
        g.pose().popMatrix();
    }

    private static void healthTrack(GuiGraphicsExtractor g, Font f, Data d, int x, int y, int w, int h,
                                    int c, float a, boolean percent) {
        bar(g, x, y, w, h, d.ratio, c, a);
        g.centeredText(f, d.health(percent), x + w / 2, y + 1, ink(0xffffffff, a));
    }

    private static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, float value, int c, float a) {
        if (w <= 0) return;
        g.fill(x, y, x + w, y + h, ink(0xa0111921, a));
        int end = x + Math.round(Math.clamp(value, 0f, 1f) * w);
        if (end > x) g.fillGradient(x, y, end, y + h, ink(c, a), ink(c, .83f * a));
    }

    private static void gauge(GuiGraphicsExtractor g, Font f, int x, int y, float value, String text, int color, float a) {
        for (int i = 0; i < 26; i++) {
            double theta = 2 * Math.PI * i / 26 - Math.PI / 2;
            int px = x + (int)Math.round(9 * Math.cos(theta)), py = y + (int)Math.round(9 * Math.sin(theta));
            g.fill(px, py, px + 1, py + 1, ink(i / 26f < value ? color : 0x90384656, a));
        }
        small(g, f, text, x - Math.round(f.width(text) * .375f), y - 3, a);
    }

    private static void equipment(GuiGraphicsExtractor g, Data d, int x, int y, boolean hand, float scale, int stride, float a) {
        if (hand) {
            item(g, d.held(), x, y, scale, a);
            x += stride;
        }
        for (int i = 0; i < ARMOR.length; i++) item(g, d.armor(i), x + stride * i, y, scale, a);
    }

    private static void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y, float scale, float a) {
        if (a <= .35f || stack.isEmpty()) return;
        g.pose().pushMatrix().translate(x, y).scale(scale);
        g.item(stack, 0, 0);
        g.pose().popMatrix();
    }

    private static void face(GuiGraphicsExtractor g, Data d, int x, int y, int size, float a, boolean tint) {
        if (a > .28f) PlayerFaceExtractor.extractRenderState(g, ResolvableProfile.createResolved(d.profile), x, y, size);
        if (tint && d.hurt > 0) g.fill(x, y, x + size, y + size, ink(0xaaff3c51, Math.min(1, d.hurt / 10f) * a));
    }

    private static void name(GuiGraphicsExtractor g, Font f, String t, int x, int y, int w, float a) {
        if (w > 4) g.text(f, Glass.fit(f, t, w), x, y, ink(0xfff4f5fa, a), false);
    }

    private static int ink(int color, float a) {
        return Math.round((color >>> 24) * Math.clamp(a, 0f, 1f)) << 24 | color & 0x00ffffff;
    }

    record Data(Player player, GameProfile profile, String name, float hp, float max, float absorption, int hurt,
                int ping, float ratio, float ownHealth, float angle, double distance) {
        ItemStack armor(int i) { return player == null ? Minecraft.getInstance().level == null ? ItemStack.EMPTY : SampleEquipment.ARMOR[i] : player.getItemBySlot(ARMOR[i]); }
        ItemStack held() { return player == null ? Minecraft.getInstance().level == null ? ItemStack.EMPTY : SampleEquipment.WEAPON : player.getMainHandItem(); }
        String health(boolean percent) {
            return percent ? Math.round(hp * 100 / Math.max(1f, max)) + "%" : String.format(Locale.ROOT, "%.1f", hp + absorption);
        }

        static Data of(Minecraft client, Player player, float ratio, int ping, boolean absorption) {
            if (player == null) return new Data(null, client.getGameProfile(), "VibePreview", 16, 20,
                    absorption ? 3 : 0, 0, 42, .8f, 20, 25, 3.4);
            var toward = player.position().subtract(client.player.position());
            float yaw = (float)Math.toDegrees(Math.atan2(toward.z, toward.x)) - 90;
            float angle = Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - client.player.getYRot()));
            var name = dev.vibe.fabric.VibeFabric.MODULES.nameProtect.displayName(client, player.getGameProfile().name());
            return new Data(player, player.getGameProfile(), name, player.getHealth(),
                    player.getMaxHealth(), absorption ? player.getAbsorptionAmount() : 0, player.hurtTime, ping, ratio,
                    client.player.getHealth() + client.player.getAbsorptionAmount(), angle, toward.length());
        }
    }
}
