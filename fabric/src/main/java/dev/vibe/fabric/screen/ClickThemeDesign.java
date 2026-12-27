package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.LegacyMenuFont.BODY;
import static dev.vibe.fabric.screen.LegacyMenuFont.BOLD;
import static dev.vibe.fabric.screen.LegacyMenuFont.COMPACT;
import static dev.vibe.fabric.screen.LegacyMenuFont.SMALL;

import java.awt.Color;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.VisualModules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/** Paint rules from Legacy's DropdownStyle, NeverLoseStyle and the individual workspaces. */
final class ClickThemeDesign {
    static final LegacyMenuFont AUGUSTUS = LegacyMenuFont.desktop("Consolas", java.awt.Font.PLAIN, 9);
    static final LegacyMenuFont AUGUSTUS_TITLE = LegacyMenuFont.desktop("Consolas", java.awt.Font.BOLD, 10);
    /** Heights of the title bars. */
    static final int AUGUSTUS_BAR = 17, NEVERLOSE_BAR = 44, LATEST_BAR = 26;
    static final LegacyMenuFont LATEST = LegacyMenuFont.asset("codex/Inter-Regular.ttf", 8), LATEST_SMALL = LegacyMenuFont.asset("codex/Inter-Regular.ttf", 7),
            LATEST_TITLE = LegacyMenuFont.asset("codex/Inter-SemiBold.ttf", 11), LATEST_BOLD = LegacyMenuFont.asset("codex/Inter-SemiBold.ttf", 8);
    static final int LATEST_GROUP = 0xffe0a12e;
    private static final LegacyMenuFont NOVO = LegacyMenuFont.asset("novoline/SF.ttf", 9);
    private static final LegacyMenuFont NOVO_HEADER = LegacyMenuFont.asset("novoline/SF.ttf", 10);
    private static final LegacyMenuFont NOVO_ICONS = LegacyMenuFont.asset("novoline/stylesicons.ttf", 12);
    private static final LegacyMenuFont DIABLO_LABEL = LegacyMenuFont.asset("diablo/sfregular.ttf", 9);
    private static final LegacyMenuFont DIABLO_ICONS = LegacyMenuFont.asset("diablo/guiicons.ttf", 12);
    private static final LegacyMenuFont DIABLO_CHECK = LegacyMenuFont.asset("diablo/checkmark.ttf", 10);
    private static final java.util.Map<Integer, LegacyMenuFont> ADJUST_FONTS = new java.util.HashMap<>();
    private static final java.util.Map<String, Identifier> SKEET_ICONS = java.util.Map.of(
            "Combat", skeetTexture("combat"), "Visual", skeetTexture("visuals"), "Movement", skeetTexture("movement"),
            "World", skeetTexture("world"), "Meme", skeetTexture("meme"), "Client", skeetTexture("utilities"));
    enum Layout { DROPDOWN, SKEET, NEVERLOSE, BREEZE, AUGUSTUS, LATEST, XANAX, LAVALAMP, EXPLORER }
    enum Role { TOOL, HEADER, TAB, MODULE, VIBE_CARD, TOGGLE, CHOICE, VALUE, ICON, SWATCH, PICK, NAV, SELECT, ENABLE, LINK, ARROW, GROUP }

    final Glass.Theme theme;
    final Layout layout;
    final int surface, raised, border, text, muted, accent;
    final dev.vibe.ui.clickgui.BreezePalette breeze;

    ClickThemeDesign(Glass.Theme theme) {
        this.theme = theme;
        breeze = dev.vibe.ui.clickgui.BreezePalette.from(dev.vibe.fabric.VibeFabric.MODULES.breezePalette.value());
        layout = switch (theme) {
            case XP -> Layout.EXPLORER;
            case LAVALAMP -> Layout.LAVALAMP;
            case NEVERLOSE -> Layout.NEVERLOSE;
            case BREEZE -> Layout.BREEZE;
            case AUGUSTUS -> Layout.AUGUSTUS;
            case LATEST -> Layout.LATEST;
            case XANAX -> Layout.XANAX;
            case SKEET, VIBE -> Layout.SKEET;
            default -> Layout.DROPDOWN;
        };
        surface = switch (theme) {
            case XP -> XpTheme.PAPER;
            case WII -> 0xffeff0f2;
            case WURST -> 0x80404040;
            case NOVOLINE -> 0xff1d1d1d;
            case DIABLO -> 0xff131313;
            case SUIZIDEX -> VibeFabric.MODULES.suizideDark.on() ? 0xf20c0c11 : 0xebedf5f0;
            case PACKETV3 -> 0xef1b1b1d;
            case FAN -> 0xf2202230;
            case ADJUST -> 0xed121419;
            case FUTURISTIC -> 0xe9182240;
            case NEVERLOSE -> 0xff0d1015;
            case AUGUSTUS -> alpha(0x282727, VibeFabric.MODULES.augustusAlpha.number());
            case XANAX -> 0xff141414;
            case BREEZE -> alpha(breeze.background, 229);
            case CODEX, NANO, PHANTOM, METRO, LATEST -> theme.canvas;
            default -> 0xff161616;
        };
        raised = switch (theme) {
            case NEVERLOSE -> 0xff111318;
            case BREEZE -> breeze.row;
            case AUGUSTUS, WURST -> 0xff222222;
            case XANAX -> 0xff202020;
            case ADJUST -> 0xff18181c;
            case CODEX, NANO, PHANTOM, METRO, LATEST -> theme.control;
            case WII -> 0xffffffff;
            default -> 0xff1b1b1e;
        };
        border = switch (theme) {
            case XP -> 0xff7f9db9;
            case WII -> 0xffc3c7cc;
            case NEVERLOSE -> 0xff1d2027;
            case AUGUSTUS -> 0xff222222;
            case WURST -> 0x80101010;
            case ADJUST -> 0x66454a57;
            case BREEZE -> breeze.border;
            case FUTURISTIC -> 0xaa3e88b7;
            case CODEX -> 0xff37394f;
            case LATEST -> 0xff3b3b3b;
            default -> 0xff28272a;
        };
        text = theme == Glass.Theme.WII ? Wii.INK : theme == Glass.Theme.XP ? XpTheme.INK : theme == Glass.Theme.NEVERLOSE ? 0xffd3d7df : theme == Glass.Theme.BREEZE ? breeze.text
                : theme == Glass.Theme.AUGUSTUS ? 0xffb9bbbe : theme == Glass.Theme.WURST ? 0xfff0f0f0 : 0xfff0f1f5;
        muted = theme == Glass.Theme.WII ? Wii.SOFT : theme == Glass.Theme.XP ? 0xff405582 : theme == Glass.Theme.NEVERLOSE ? 0xff7b828e : theme == Glass.Theme.BREEZE ? breeze.muted : 0xffa4a4ab;
        accent = switch (theme) {
            case WURST -> 0xff00d900;
            case NEVERLOSE -> 0xff3984ff;
            case AUGUSTUS -> 0xff2992de;
            case XANAX -> 0xffb7352b;
            case BREEZE -> Glass.activeAccent(theme);
            case NOVOLINE -> VisualModules.tint(VibeFabric.MODULES.novolineColor.value());
            case PACKETV3 -> VisualModules.tint(VibeFabric.MODULES.packetColor.value());
            case SUIZIDEX -> VisualModules.tint(VibeFabric.MODULES.suizideColor.value());
            case FAN -> 0xff5865f2;
            case FUTURISTIC, SKEET -> VibeFabric.MODULES.primaryColor.argb();
            case ADJUST -> VisualModules.tint(VibeFabric.MODULES.primaryColor.value());
            case LAVALAMP -> MenuBackdrops.accent();
            case CODEX, METRO, XP, WII, LATEST -> theme.accent;
            case NANO -> NanoStyle.primary();
            case PHANTOM -> VibeFabric.MODULES.phantomAccent.argb();
            default -> 0xffa2bd68;
        };
    }

    ModuleHint.Look hint() {
        boolean light = theme == Glass.Theme.SUIZIDEX && !VibeFabric.MODULES.suizideDark.on();
        int fill = light ? 0xfff4f7f6 : theme == Glass.Theme.LAVALAMP ? 0xff101a26 : surface | 0xff000000;
        return new ModuleHint.Look(LegacyMenuFont.SMALL_BOLD, LegacyMenuFont.COMPACT, LegacyMenuFont.TINY, .6f, Math.min(theme.radius, 7),
                fill, accent, border, light ? 0xff20272b : text, light ? 0xff5c686c : muted);
    }

    int columnWidth(int viewport, int categories) {
        return switch (theme) {
            case DIABLO, NOVOLINE -> 100;
            case ADJUST -> adjustSize(132);
            case FUTURISTIC -> Math.min(176, viewport - 24);
            default -> Math.clamp((viewport - 24 - 12 * (categories - 1)) / categories, 104,
                    theme == Glass.Theme.WURST ? 126 : 148);
        };
    }

    int columnGap() { return switch (theme) {
        case DIABLO -> 5;
        case ADJUST -> adjustSize(4);
        case NOVOLINE -> 10;
        default -> 12;
    }; }

    int headerHeight() { return switch (theme) {
        case DIABLO, NOVOLINE -> 15;
        case WURST -> 13;
            case ADJUST -> adjustSize(22);
            case FUTURISTIC -> 24;
        default -> 25;
    }; }

    int rowHeight() { return switch (theme) {
        case NOVOLINE -> 14;
        case WURST -> 13;
        case DIABLO -> 17;
            case FUTURISTIC -> 20;
            case ADJUST -> adjustSize(22);
        default -> 22;
    }; }

    int columnRadius() { return switch (theme) {
        case FAN -> 7;
            case DIABLO -> 5;
            case FUTURISTIC -> 9;
        case WURST, NOVOLINE, ADJUST -> 0;
        default -> 4;
    }; }

    int groupAccent(String group) {
        if (theme != Glass.Theme.DIABLO) return accent;
        return switch (group) {
            case "Combat" -> 0xff8059b2;
            case "Movement" -> 0xff5977b2;
            case "World" -> 0xff59a4b2;
            case "SMP" -> 0xffb27859;
            case "Crystal PVP" -> 0xff6b6b78;
            case "Visual" -> 0xff595eb2;
            default -> 0xff9a59b2;
        };
    }

    static int adjustSize(int legacySize) {
        var window = Minecraft.getInstance().getWindow();
        float physical = Math.max(1, Math.min(2.25f, Math.min(window.getWidth() / 320f, window.getHeight() / 240f)));
        float scale = (float)Math.max(.55, physical / (2 * window.getGuiScale()));
        return Math.max(1, Math.round(legacySize * scale));
    }

    private static LegacyMenuFont adjustFont(boolean bold) {
        int size = Math.max(6, adjustSize(bold ? 12 : 10));
        return ADJUST_FONTS.computeIfAbsent(bold ? -size : size,
                key -> LegacyMenuFont.asset(bold ? "adjust/tahoma-bold.otf" : "adjust/tahoma.ttf", size));
    }

    void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int rail) {
        int right = x + w, bottom = y + h;
        switch (layout) {
            case LAVALAMP -> Glass.panel(g, theme, x, y, w, h);
            case SKEET -> {
                fill(g, x, y - 5, w, h + 5, border);
                fill(g, x + 1, y - 4, w - 2, h + 3, 0xff161616);
                fill(g, x + 1, y, rail - 1, h - 1, 0xff0c0c0c);
                fill(g, x + rail, y, 1, h - 1, border);
                for (int p = x + 1; p < right - 1; p += 3) {
                    float phase = (p - x - 1) / (float)(w - 2);
                    fill(g, p, y - 3, Math.min(3, right - 1 - p), 2, mix(legacyAccent(0), legacyAccent(phase + .55f), phase));
                }
            }
            case NEVERLOSE, BREEZE -> {
                if (layout == Layout.BREEZE) for (int i = 8; i > 0; i--)
                    Glass.round(g, x - i, y - i, w + 2 * i, h + 2 * i, 22 + i,
                            breeze == dev.vibe.ui.clickgui.BreezePalette.DEFAULT ? 0x06000000 : alpha(breeze.accent, 5));
                Glass.round(g, x, y, w, h, layout == Layout.BREEZE ? 22 : 8, border);
                Glass.round(g, x + 1, y + 1, w - 2, h - 2, layout == Layout.BREEZE ? 21 : 7, surface);
                if (layout == Layout.NEVERLOSE) {
                    // The sidebar and the bar share the outline of the window, so its corners stay round.
                    g.enableScissor(x, y, x + rail, bottom);
                    Glass.round(g, x + 1, y + 1, w - 2, h - 2, 7, 0xff101419);
                    g.disableScissor();
                    g.enableScissor(x + rail, y, right, y + NEVERLOSE_BAR);
                    Glass.round(g, x + 1, y + 1, w - 2, h - 2, 7, 0xff0a0c11);
                    g.disableScissor();
                } else BreezeArtwork.draw(g, breeze, x + 1, y + 1, w - 2, h - 2, 21, true);
                fill(g, x + rail, y + 1, 1, h - 2, border);
            }
            case LATEST -> {
                boolean open = h > LATEST_BAR;
                for (int i = 6; i > 0; i--) Glass.round(g, x - i, y - i + 2, w + 2 * i, h + 2 * i, 7 + i, 0x09000000);
                g.enableScissor(x, y, right, y + LATEST_BAR);
                Glass.round(g, x, y, w, open ? h : LATEST_BAR, 7, 0xfa1f1f1f);
                g.disableScissor();
                if (open) {
                    g.enableScissor(x, y + LATEST_BAR, right, bottom);
                    Glass.round(g, x, y, w, h, 7, surface);
                    g.disableScissor();
                    fill(g, x, y + LATEST_BAR, w, 1, 0xff333333);
                    fill(g, x + rail, y + LATEST_BAR + 1, 1, h - LATEST_BAR - 2, 0xff333333);
                }
                LegacyMenuPaint.espBox(g, x + .5f, y + .5f, w - 1, h - 1, 6.5f, 1, 0, 0xff303030);
            }
            case XANAX -> {
                fill(g, x, y, w, h, 0xff080808);
                fill(g, x + 1, y + 1, w - 2, h - 2, 0xff343434);
                fill(g, x + 3, y + 3, w - 6, h - 6, 0xff202020);
                fill(g, x + 5, y + 30, w - 10, h - 35, surface);
                spectrum(g, x + 7, y + 28, right - 7, 1);
            }
            case AUGUSTUS -> {
                int radius = VibeFabric.MODULES.augustusRounded.on() ? 6 : 0, bar = y + AUGUSTUS_BAR;
                g.enableScissor(x, bar, right, bottom);
                Glass.round(g, x, y, w, h, radius, surface);
                g.disableScissor();
                g.enableScissor(x, y, right, bar);
                Glass.round(g, x, y, w, h, radius, raised);
                g.disableScissor();
                fill(g, x + rail - 1, bar, 2, bottom - bar, border);
                LegacyMenuPaint.espBox(g, x + .5f, y + .5f, w - 1, h - 1, Math.max(0, radius - .5f), 1, 0, 0xff282727);
            }
            default -> { }
        }
    }

    void column(GuiGraphicsExtractor g, int x, int y, int w, int h, String category) {
        int radius = columnRadius(), tint = groupAccent(category);
        switch (theme) {
            case NOVOLINE -> {
                if (VibeFabric.MODULES.novolineGlow.on()) {
                    for (int i = 5; i >= 1; i--) Glass.round(g, x - i, y - i, w + i * 2, h + i * 2, i, alpha(tint, 13));
                }
                fill(g, x - 1, y, w + 2, h, surface);
            }
            case FUTURISTIC -> {
                Glass.round(g, x - 2, y - 2, w + 4, h + 4, 11, 0xd5060b14);
                Glass.round(g, x, y, w, h, 9, 0xff283a58);
                Glass.round(g, x + 1, y + 1, w - 2, h - 2, 8, 0xc80c172a);
            }
            case DIABLO -> {
                Glass.round(g, x, y, w, h, radius, tint);
                Glass.round(g, x + 1, y + 1, w - 2, h - 2, radius - 1, surface);
            }
            case SUIZIDEX -> {
                Glass.round(g, x, y, w, h, radius, surface);
                if (!VibeFabric.MODULES.suizideDark.on() && h > headerHeight()) {
                    g.enableScissor(x, y + headerHeight(), x + w, y + h);
                    roundedDown(g, x, y, w, h, radius, surface, 0xe5c7ffe6);
                    g.disableScissor();
                }
            }
            case ADJUST -> {
                fill(g, x, y, w, h, border);
                fill(g, x + 1, y + 1, w - 2, h - 2, surface);
            }
            case WURST -> {
                // A settings window can lie over other panels, so it hides what is below it.
                if (category.startsWith("Settings:")) fill(g, x, y, w, h, 0xf4353535);
                else fill(g, x, y + headerHeight(), w, h - headerHeight(), surface);
                outline(g, x - 1, y - 1, w + 2, h + 2, border);
            }
            case LATEST -> {
                for (int i = 4; i > 0; i--) Glass.round(g, x - i, y - i + 1, w + 2 * i, h + 2 * i, 5 + i, 0x12000000);
                Glass.round(g, x, y, w, h, 5, 0xff404040);
                Glass.round(g, x + 1, y + 1, w - 2, h - 2, 4, 0xff292929);
            }
            case PACKETV3 -> {
                softGlow(g, x, y, w, h, radius, 12, packetAccent(.5f, y, System.currentTimeMillis()), 53);
                Glass.round(g, x, y, w, h, radius, surface);
            }
            default -> Glass.round(g, x, y, w, h, radius, surface);
        }
    }

    /** Light around a panel, strongest at its edge. */
    private static void softGlow(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int spread, int color, int strength) {
        float outer = 0;
        for (int i = spread; i > 0; i--) {
            float edge = 1 - (i - 1f) / spread, level = strength * edge * edge;
            Glass.round(g, x - i, y - i, w + 2 * i, h + 2 * i, radius + i, alpha(color, Math.round(level) - Math.round(outer)));
            outer = level;
        }
    }

    private static void roundedDown(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int top, int bottom) {
        g.pose().pushMatrix().translate(x + w, y).rotate((float)(Math.PI / 2));
        HudPrimitives.roundedGradient(g, 0, 0, h, w, radius, top, bottom);
        g.pose().popMatrix();
    }

    static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        fill(g, x, y, w, 1, color);
        fill(g, x, y + h - 1, w, 1, color);
        fill(g, x, y + 1, 1, h - 2, color);
        fill(g, x + w - 1, y + 1, 1, h - 2, color);
    }

    void button(GuiGraphicsExtractor g, Role role, String label, String detail, int x, int y, int w, int h,
                boolean on, boolean hot, float animation, String group) {
        int tint = groupAccent(group);
        var face = theme == Glass.Theme.LAVALAMP || theme == Glass.Theme.BREEZE ? SMALL : COMPACT;
        int color = on || hot ? text : muted;
        if (layout == Layout.LAVALAMP) {
            if (role == Role.MODULE) {
                if (on || hot) LegacyMenuPaint.glass(g, x, y, w, h, tint, false, on ? .53f : .22f);
                left(g, BODY, label, x + 9, y, w - 23, detail.isEmpty() ? h : h - 10, animation > .5f || on ? text : muted);
                if (!detail.isEmpty()) left(g, COMPACT, detail, x + 9, y + h - 12, w - 23, 11, muted);
                lavaDot(g, x + w - 11, y + h / 2, 5, animation, tint);
            } else if (role == Role.PICK) {
                if (on || hot) Glass.round(g, x, y, w, h, 5, alpha(tint, on ? 115 : 30));
                if (on) {
                    lavaDot(g, x + 11, y + h / 2, 6, 1, tint);
                    int mark = y + h / 2;
                    HudPrimitives.line(g, x + w - 20, mark, x + w - 16, mark + 4, 1, text);
                    HudPrimitives.line(g, x + w - 16, mark + 4, x + w - 9, mark - 4, 1, text);
                }
                left(g, on ? BOLD : face, label, x + 23, y, w - 53, h, on ? text : muted);
            } else if (role == Role.TOGGLE) toggle(g, x, y, w, h, animation, tint);
            else if (role == Role.ENABLE) {
                lavaCapsule(g, x, y, w, h, animation, tint);
                lavaDot(g, x + 14, y + h / 2, 6, animation, tint);
                centered(g, face, label, x + 24, y, w - 28, h, text);
            } else if (role == Role.SELECT) {
                LegacyMenuPaint.glass(g, x, y, w, h, tint, false, on ? .52f : hot ? .27f : 0);
                centered(g, face, label, x + 5, y, w - 26, h, text);
                lavaChevrons(g, x + w - 13, y + h / 2, text);
            }
            else {
                LegacyMenuPaint.glass(g, x, y, w, h, tint, false, on ? .6f : hot ? .27f : 0);
                centered(g, face, label, x, y, w, h, text);
            }
            return;
        }
        if (theme == Glass.Theme.WURST && wurstControl(g, role, label, detail, x, y, w, h, on, hot)) return;
        if (layout == Layout.LATEST && latestControl(g, role, label, detail, x, y, w, h, on, hot, animation)) return;
        if (layout == Layout.AUGUSTUS && role == Role.MODULE) {
            AUGUSTUS.scroll(g, on ? "> " + label : label, x + 2, y, w - 4, h, light(mix(text, accent, animation), hot), false);
            return;
        }
        if (layout == Layout.AUGUSTUS && augustusControl(g, role, label, x, y, w, h, on, hot)) return;
        if (role == Role.HEADER && layout == Layout.DROPDOWN) {
            columnHeader(g, label, detail, x, y, w, h, tint, group);
        } else if (role == Role.MODULE && layout == Layout.DROPDOWN) {
            columnRow(g, label, detail, x, y, w, h, animation, hot, tint);
        } else if (layout == Layout.BREEZE && role == Role.NAV) {
            if (on || hot) Glass.round(g, x, y, w, h, 8, on ? tint : alpha(breeze.raised, 180));
            SvgIconTextures.centered(g, "breeze", group, x + 15.5f, y + h / 2f, 17, on ? 0xffffffff : color);
            left(g, h <= 22 ? SMALL : BODY, label, x + 26, y, w - 30, h, on ? 0xffffffff : color);
        } else if (layout == Layout.BREEZE && role == Role.ICON && !group.isEmpty()) {
            if (hot) Glass.round(g, x, y, w, h, 5, breeze.raised);
            int size = Math.min(20, Math.min(h, w) - 2);
            if (size > 0) SvgIconTextures.centered(g, "breeze", group, x + w / 2f, y + h / 2f, size,
                    on && group.equals("bookmark") ? tint : color);
        } else if (layout == Layout.BREEZE && role == Role.VIBE_CARD) {
            Glass.round(g, x, y, w, h, 12, hot ? breeze.raised : raised);
            g.enableScissor(x, y, x + 33, y + h);
            Glass.round(g, x, y, w, h, 12, on ? tint : breeze.raised);
            g.disableScissor();
            if (on) {
                SvgIconTextures.centered(g, "breeze", "check-circle", x + 16.5f, y + h / 2f, 25, text);
            } else LegacyMenuPaint.espBox(g, x + 14.5f, y + h / 2f - 2, 4, 4, 2, 0, 0, muted);
            left(g, BOLD, label, x + 40, y + 3, w - 66, h / 2, text);
            left(g, SMALL, detail, x + 40, y + h / 2, w - 66, h / 2 - 2, muted);
        } else if (layout == Layout.SKEET && role == Role.MODULE) {
            if (hot) fill(g, x + 1, y + 1, w - 2, h - 2, 0xff1b1b1e);
            var font = Minecraft.getInstance().font;
            int detailWidth = Math.min(w / 2, font.width(detail));
            nativeText(g, label, x + 3, y, w - detailWidth - 8, h, on ? text : 0xffc1c3c9);
            nativeText(g, detail, x + w - detailWidth - 3, y, detailWidth, h, muted);
        } else if (layout == Layout.NEVERLOSE && role == Role.MODULE) {
            Glass.round(g, x, y, w, h, 5, hot ? 0xff1a1d23 : raised);
            left(g, SMALL, label, x + 9, y, w - 44, h, text);
            toggle(g, x + w - 30, y + (h - 13) / 2, 24, 13, animation, tint);
        } else if (layout == Layout.NEVERLOSE && role == Role.HEADER) {
            COMPACT.scroll(g, label, x, y, w - 14, h, hot ? text : muted, false);
            if (!detail.isEmpty()) neverIcon(g, detail.equals("⌃") ? "up" : "down", x + w - 5, y + h / 2f, 10, hot ? text : muted);
        } else if (layout == Layout.NEVERLOSE && role == Role.VALUE) {
            Glass.round(g, x, y, w, h, 4, border);
            Glass.round(g, x + 1, y + 1, w - 2, h - 2, 3, on ? 0xff252a31 : hot ? 0xff1f232b : 0xff171a21);
            if (detail.isEmpty()) centered(g, COMPACT, label, x, y, w, h, hot || on ? text : muted);
            else {
                COMPACT.scroll(g, label, x + 7, y, w - 23, h, hot || on ? text : 0xffa9afba, false);
                neverIcon(g, on ? "up" : "down", x + w - 9, y + h / 2f, 10, muted);
            }
        } else if (role == Role.TOGGLE) {
            if (layout == Layout.NEVERLOSE || layout == Layout.BREEZE || layout == Layout.DROPDOWN
                    && (theme == Glass.Theme.SUIZIDEX || theme == Glass.Theme.FAN || theme == Glass.Theme.PACKETV3)) {
                toggle(g, x, y, w, h, animation, tint);
            } else if (theme == Glass.Theme.NOVOLINE || theme == Glass.Theme.DIABLO || layout == Layout.XANAX) {
                checkbox(g, x, y, Math.min(h, w), on, group);
            } else if (layout == Layout.SKEET || theme == Glass.Theme.FUTURISTIC) {
                nativeText(g, label, x, y, w, h, on ? legacyAccent(0) : 0xff667995);
            } else if (theme == Glass.Theme.ADJUST) {
                left(g, adjustFont(false), on ? "Yes" : "No", x, y, w, h, on ? text : muted);
            }
            else {
                fill(g, x, y, w, h, border);
                fill(g, x + 1, y + 1, w - 2, h - 2, on ? tint : raised);
            }
        } else if (role == Role.VALUE && layout == Layout.DROPDOWN) {
            if (theme == Glass.Theme.ADJUST && (on || hot)) fill(g, x, y, w, h, 0x20ffffff);
            settingFont().scroll(g, label, x + 3, y, w - 7, h, text, false);
        } else if (layout == Layout.XANAX && role == Role.MODULE) {
            if (on || hot) fill(g, x, y, w, h, on ? 0xff1d1a19 : 0xff1a1a1a);
            checkbox(g, x + 7, y + (h - 8) / 2, 8, animation > .5f, group);
            left(g, SMALL, label, x + 24, y, w - 28, h, text);
        } else {
            int fill = switch (layout) {
                case BREEZE -> on ? tint : hot ? breeze.raised : raised;
                case NEVERLOSE -> on ? 0xff252a31 : hot ? 0xff191e25 : role == Role.TAB ? 0x00101419 : 0xff1b1e26;
                case AUGUSTUS -> on ? 0xff353535 : hot ? 0xff2d2d2d : raised;
                case XANAX -> on ? 0xff2e2020 : hot ? 0xff252525 : 0xff171717;
                case SKEET -> role == Role.TAB ? on ? 0xff161616 : hot ? 0xff131315 : 0 : on ? 0xff262626 : hot ? 0xff202020 : 0xff161616;
                default -> on ? mix(surface, tint, .5f) : hot ? 0xff303039 : raised;
            };
            int radius = switch (layout) {
                case BREEZE -> 7;
                case NEVERLOSE -> 5;
                case AUGUSTUS -> 3;
                default -> 0;
            };
            Glass.round(g, x, y, w, h, radius, fill);
            if (on && (role == Role.TAB || role == Role.MODULE) && layout != Layout.BREEZE && layout != Layout.SKEET
                    && layout != Layout.NEVERLOSE)
                fill(g, x, y + h - 1, w, 1, tint);
            if (layout == Layout.SKEET && role == Role.TAB) {
                skeetIcon(g, label, group, x, y, w, h, on);
            } else if (layout == Layout.NEVERLOSE && role == Role.TAB) {
                if (symbol(group) == null) neverIcon(g, group.toLowerCase(java.util.Locale.ROOT), x + 14, y + h / 2f, 13, on ? tint : muted);
                else drawSymbol(g, group, x + 8, y + (h - 12) / 2, 12, on ? tint : muted);
                SMALL.scroll(g, label, x + 27, y, w - 32, h, on ? 0xfff0f2f6 : hot ? text : muted, false);
            } else if (layout == Layout.NEVERLOSE && role == Role.TOOL && !detail.isEmpty()) {
                neverIcon(g, detail, x + 13, y + h / 2f, 13, color);
                SMALL.scroll(g, label, x + 25, y, w - 43, h, color, false);
                neverIcon(g, "right", x + w - 11, y + h / 2f, 11, muted);
            } else if (role == Role.MODULE) left(g, face, label, x + 6, y, w - 15, h, color);
            else centered(g, face, label, x, y, w, h, color);
        }
    }

    private void columnHeader(GuiGraphicsExtractor g, String title, String detail, int x, int y, int w, int h, int tint, String group) {
        int radius = detail.equals("+") ? 0 : columnRadius();
        g.enableScissor(x, y, x + w, y + h);
        switch (theme) {
            case DIABLO -> Glass.round(g, x, y, w, h + radius, 5, tint);
            case SUIZIDEX -> HudPrimitives.roundedGradient(g, x, y, w, h + radius, 4, tint, VibeFabric.MODULES.suizideFade.argb());
            case FAN -> roundedDown(g, x, y, w, h + radius, 7, 0xff34385c, 0xff2d3150);
            case ADJUST -> gradient(g, x, y, w, h, mix(tint, -1, .22f),
                    mix(VibeFabric.MODULES.secondaryColor.argb(), 0xff000000, .23f));
            case FUTURISTIC -> Glass.round(g, x + 1, y + 1, w - 2, h + radius, 8, 0xd5122845);
            default -> Glass.round(g, x, y, w, h + radius, columnRadius(), theme == Glass.Theme.NOVOLINE ? 0xff1d1d1d : 0xf7111113);
        }
        g.disableScissor();
        if (theme == Glass.Theme.FAN) Glass.round(g, x + 8, y + 6, 3, 13, 2, tint);
        if (symbol(group) != null && theme == Glass.Theme.NOVOLINE) {
            drawSymbol(g, group, x + w - 15, y + (h - 12) / 2, 12, text);
        } else if (symbol(group) != null && theme == Glass.Theme.DIABLO) {
            drawSymbol(g, group, x + 2, y + (h - 12) / 2, 12, text);
        } else if (theme == Glass.Theme.NOVOLINE) {
            String icon = switch (group) {
                case "Combat" -> "D";
                case "Movement" -> "A";
                case "Visual" -> "C";
                case "World" -> "B";
                case "Meme" -> "F";
                default -> "G";
            };
            centered(g, NOVO_ICONS, icon, x + w - 16, y, 14, h, text);
        } else if (theme == Glass.Theme.DIABLO) {
            String icon = switch (group) {
                case "Combat" -> "c";
                case "Movement" -> "n";
                case "Visual" -> "i";
                case "World" -> "p";
                default -> "e";
            };
            centered(g, DIABLO_ICONS, icon, x + 1, y, 15, h, text);
        }
        if (theme == Glass.Theme.NOVOLINE || theme == Glass.Theme.DIABLO || theme == Glass.Theme.FAN)
            left(g, theme == Glass.Theme.NOVOLINE ? NOVO_HEADER : theme == Glass.Theme.DIABLO ? DIABLO_LABEL : SMALL,
                    title, x + (theme == Glass.Theme.NOVOLINE ? 4 : 16), y, w - 21, h, text);
        else if (theme == Glass.Theme.ADJUST) centered(g, adjustFont(true), title, x, y, w, h, text);
        else if (theme == Glass.Theme.FUTURISTIC) nativeText(g, title.toUpperCase(java.util.Locale.ROOT), x + 10, y, w - 17, h, text);
        else centered(g, BOLD, title, x, y, w, h, text);
        if (theme == Glass.Theme.FAN) chevron(g, x + w - 13, y + h / 2f, !detail.equals("+"), muted);
    }

    private void columnRow(GuiGraphicsExtractor g, String label, String detail, int x, int y, int w, int h,
                           float enabled, boolean hot, int tint) {
        int color = text;
        switch (theme) {
            case NOVOLINE -> fill(g, x, y, w, h, mix(hot ? 0xff1d1d1d : 0xff282828, tint, enabled));
            case DIABLO -> {
                fill(g, x, y, w, h, mix(hot ? 0xff1c1c1c : 0xff1a1a1a, tint, enabled));
                color = mix(0xffaaaab0, text, enabled);
            }
            case SUIZIDEX -> {
                boolean dark = VibeFabric.MODULES.suizideDark.on();
                int row = dark ? hot ? 0xef30303a : 0xef202027 : hot ? 0xfffaffff : 0xf4f0f3f3;
                HudPrimitives.roundedGradient(g, x + 4, y + 1, w - 8, h - 3, 5, mix(row, tint, enabled),
                        mix(row, VibeFabric.MODULES.suizideFade.argb(), enabled));
                color = dark ? text : mix(0xff20272b, text, enabled);
            }
            case FAN -> {
                int tile = hot ? 0xff363d57 : 0xff292c3d;
                HudPrimitives.roundedGradient(g, x + 4, y + 1, w - 8, h - 2, 4, mix(tile, tint, enabled * .72f), mix(tile, 0xff383e7b, enabled));
                if (enabled > .02f) fill(g, x + 6, y + 5, 2, h - 10, alpha(tint, Math.round(255 * enabled)));
            }
            case PACKETV3 -> {
                if (enabled > .01f) {
                    long now = System.currentTimeMillis();
                    gradient(g, x, y, w, h, mix(surface, packetAccent(0, y, now), enabled),
                            mix(surface, packetAccent(1, y, now), enabled));
                } else if (hot) fill(g, x, y, w, h, 0x0cffffff);
            }
            case FUTURISTIC -> {
                Glass.round(g, x, y, w, h - 1, 6, enabled > .5f ? alpha(tint, 105) : hot ? 0xff1b304d : 0xf9112036);
            }
            default -> {
                if (hot) fill(g, x, y, w, h, 0x20ffffff);
                color = mix(muted, text, enabled);
            }
        }
        var face = switch (theme) {
            case NOVOLINE -> NOVO;
            case DIABLO -> DIABLO_LABEL;
            case ADJUST -> adjustFont(false);
            default -> SMALL;
        };
        if (theme == Glass.Theme.FUTURISTIC) {
            int suffix = Minecraft.getInstance().font.width(detail);
            nativeText(g, label, x + 7, y, w - 14 - suffix, h, color);
            nativeText(g, detail, x + w - suffix - 5, y, suffix, h, muted);
        } else if (theme == Glass.Theme.PACKETV3 || theme == Glass.Theme.SUIZIDEX || theme == Glass.Theme.NOVOLINE) {
            int right = detail.isEmpty() ? 6 : 16;
            int left = theme == Glass.Theme.NOVOLINE ? right : 6;
            face.scroll(g, label, x + left, y, w - right - left, h, color, true);
        } else {
            int left = theme == Glass.Theme.FAN ? 12 : theme == Glass.Theme.DIABLO ? 3 : 5;
            int right = theme == Glass.Theme.ADJUST && hot ? adjustSize(42) : detail.isEmpty() ? 5 : 17;
            face.scroll(g, label, x + left, y, w - left - right, h, color, false);
        }
        if (detail.equals("⌄") || detail.equals("⌃")) {
            if (theme != Glass.Theme.ADJUST || hot || detail.equals("⌃")) chevron(g, x + w - 12, y + h / 2f, detail.equals("⌃"), muted);
        }
    }

    LegacyMenuFont settingFont() {
        return switch (theme) {
            case XP -> XpTheme.TEXT;
            case NOVOLINE -> NOVO;
            case DIABLO -> DIABLO_LABEL;
            case ADJUST -> adjustFont(false);
            case AUGUSTUS -> AUGUSTUS;
            case LATEST -> LATEST;
            default -> layout == Layout.DROPDOWN ? SMALL : COMPACT;
        };
    }

    void settingBlock(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        switch (theme) {
            case SUIZIDEX -> {
                boolean light = !VibeFabric.MODULES.suizideDark.on();
                int first = VibeFabric.MODULES.suizideColor.argb(), last = VibeFabric.MODULES.suizideFade.argb();
                int a = light ? first : mix(surface, first, .16f), b = light ? last : mix(surface, last, .16f);
                HudPrimitives.roundedGradient(g, x, y, w, h, 6, a, b);
            }
            case PACKETV3 -> Glass.round(g, x, y, w, h, 5, 0xd5111114);
            case FAN -> Glass.round(g, x, y, w, h, 5, 0xff232637);
            case FUTURISTIC -> Glass.round(g, x, y, w, h, 5, 0xfa0a1628);
            default -> fill(g, x, y, w, h, theme == Glass.Theme.NOVOLINE ? 0xff282828
                    : theme == Glass.Theme.DIABLO ? 0xff252525 : 0xe918181c);
        }
    }

    void checkbox(GuiGraphicsExtractor g, int x, int y, int size, boolean on, String group) {
        fill(g, x, y, size, size, theme == Glass.Theme.NOVOLINE ? 0x32000000 : 0xff434343);
        if (theme != Glass.Theme.NOVOLINE) fill(g, x + 1, y + 1, size - 2, size - 2, 0xff232323);
        if (!on) return;
        if (theme == Glass.Theme.DIABLO) centered(g, DIABLO_CHECK, "a", x - 1, y, size + 2, size, text);
        else check(g, x + 2, y + 2, size - 4, groupAccent(group));
    }

    static int legacyAccent(float offset) {
        float time = (System.currentTimeMillis() % 5500L) / 5500f;
        float blend = (float)((Math.sin((time + offset) * Math.PI * 2) + 1) * .5);
        return mix(VibeFabric.MODULES.primaryColor.argb(), VibeFabric.MODULES.secondaryColor.argb(), blend);
    }

    private static Identifier skeetTexture(String name) {
        return Identifier.fromNamespaceAndPath("vibe", "clickgui/skeet/" + name + ".png");
    }

    private void skeetIcon(GuiGraphicsExtractor g, String name, String category, int x, int y, int w, int h, boolean on) {
        Identifier icon = SKEET_ICONS.get(category);
        if (icon == null && symbol(category) == null) return;
        if (on) {
            fill(g, x, y, w, 1, border);
            fill(g, x, y + h - 1, w, 1, border);
        }
        int size = Math.min(32, Math.max(9, h - (on ? 13 : 10)));
        if (icon == null) drawSymbol(g, category, x + (w - size) / 2, on ? y + 2 : y + (h - size) / 2, size, on ? 0xffffffff : 0xff8c8c99);
        else g.blit(GuiPipeline.TEXTURED, icon, x + (w - size) / 2, on ? y + 2 : y + (h - size) / 2, 0, 0, size, size, 512, 512, 512, 512,
                on ? 0xffffffff : 0xff8c8c99);
        if (on && h >= 19) {
            // Longer names shrink to the rail instead of losing their last word.
            int width = Minecraft.getInstance().font.width(name);
            float scale = Math.min(1, (w - 2) / (float)width);
            g.pose().pushMatrix().translate(x + (w - width * scale) / 2, y + h - 11 + 11 * (1 - scale) / 2).scale(scale);
            nativeText(g, name, 0, 0, width + 1, 11, text);
            g.pose().popMatrix();
        }
    }

    static void chevron(GuiGraphicsExtractor g, int x, float y, boolean up, int color) {
        int offset = up ? -2 : 2;
        y -= offset / 2f;
        HudPrimitives.line(g, x, y, x + 3, y + offset, 1, color);
        HudPrimitives.line(g, x + 3, y + offset, x + 6, y, 1, color);
    }

    private static void check(GuiGraphicsExtractor g, int x, int y, int size, int color) {
        HudPrimitives.line(g, x, y + size * .5f, x + size * .33f, y + size * .8f, 1.2f, color);
        HudPrimitives.line(g, x + size * .33f, y + size * .8f, x + size, y + size * .12f, 1.2f, color);
    }

    static void nativeText(GuiGraphicsExtractor g, String value, int x, int y, int w, int h, int color) {
        if (w <= 1 || value.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        g.text(font, font.plainSubstrByWidth(value, w), x, y + Glass.capTop(h), color, true);
    }

    private static int packetAccent(float x, int y, long now) {
        var modules = VibeFabric.MODULES;
        int first = VisualModules.tint(modules.packetColor.value());
        double phase = now / 10000.0 * modules.packetSpeed.decimal();
        return switch (modules.packetMode.value()) {
            case "Static" -> first;
            case "Rainbow" -> Color.HSBtoRGB((float)((phase + x * .12 + y * .0004) % 1), .72f, 1);
            default -> mix(first, VisualModules.tint(modules.packetFade.value()),
                    (float)(.5 - .5 * Math.cos(phase * 2 * Math.PI + x * Math.PI + y * .002)));
        };
    }

    void toggle(GuiGraphicsExtractor g, int x, int y, int w, int h, float progress, int tint) {
        if (w < h + 2) w = h + 2;
        if (layout == Layout.LAVALAMP) {
            lavaCapsule(g, x, y, w, h, progress, tint);
            int diameter = Math.min(14, h - 6), end = Math.min(10, h / 2);
            int center = x + end + Math.round((w - end * 2) * progress);
            lavaHalo(g, center - diameter / 2, y + (h - diameter) / 2, diameter, diameter, diameter / 2, tint, progress);
            Glass.round(g, center - diameter / 2, y + (h - diameter) / 2, diameter, diameter, diameter / 2, text);
            return;
        } else if (layout == Layout.NEVERLOSE) {
            Glass.round(g, x, y, w, h, h / 2, mix(0xff1c2028, tint, progress));
        } else Glass.round(g, x, y, w, h, h / 2, mix(0xff22252f, tint, .65f * progress));
        int size = h - 4;
        Glass.round(g, x + 2 + Math.round((w - h) * progress), y + 2, size, size, size / 2,
                layout == Layout.NEVERLOSE ? mix(0xff7d8792, 0xffffffff, progress) : mix(0xff8e99a7, 0xfff0f6ff, progress));
    }

    private void lavaCapsule(GuiGraphicsExtractor g, int x, int y, int w, int h, float progress, int tint) {
        lavaHalo(g, x, y, w, h, h / 2, tint, progress * .72f);
        Glass.round(g, x, y, w, h, h / 2, mix(0x80506a83, alpha(tint, 170), progress));
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, h / 2 - 1, 0x98304459);
        if (progress > .005f)
            Glass.round(g, x + 2, y + 2, w - 4, h - 4, h / 2 - 2,
                    alpha(mix(tint, 0xffc7e9ff, .18f), Math.round(progress * 130)));
    }

    private static void lavaChevrons(GuiGraphicsExtractor g, int x, int y, int color) {
        HudPrimitives.line(g, x - 3, y - 1, x, y - 4, 1, color);
        HudPrimitives.line(g, x, y - 4, x + 3, y - 1, 1, color);
        HudPrimitives.line(g, x - 3, y + 1, x, y + 4, 1, color);
        HudPrimitives.line(g, x, y + 4, x + 3, y + 1, 1, color);
    }

    void lavaSwatch(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, boolean open, boolean hot) {
        LegacyMenuPaint.glass(g, x, y, w, h, accent, false, open ? .52f : hot ? .27f : 0);
        int sw = Math.min(43, w - 26), sh = Math.min(19, h - 6);
        if (sw <= 0 || sh <= 0) return;
        int sx = x + 5, sy = y + (h - sh) / 2, radius = Math.min(5, sh / 2);
        Glass.round(g, sx, sy, sw, sh, radius, 0xffaeb9c4);
        if ((color >>> 24) != 255) {
            for (int dy = 0; dy < sh; dy++) {
                int cap = Math.max(0, Math.max(radius - dy - 1, dy - (sh - radius)));
                int clip = radius - (int)Math.sqrt(radius * radius - cap * cap);
                for (int dx = (dy / 5 % 2) * 5; dx < sw; dx += 10) {
                    int a = Math.max(clip, dx), b = Math.min(sw - clip, dx + 5);
                    if (a < b) fill(g, sx + a, sy + dy, b - a, 1, 0xff657382);
                }
            }
        }
        Glass.round(g, sx, sy, sw, sh, radius, color);
        lavaChevrons(g, x + w - 13, y + h / 2, text);
    }

    static void lavaDot(GuiGraphicsExtractor g, int centerX, int centerY, int size, float amount, int color) {
        int x = centerX - size / 2, y = centerY - size / 2;
        lavaHalo(g, x, y, size, size, size / 2, color, amount);
        Glass.round(g, x, y, size, size, size / 2, mix(0xff5d788b, color, amount));
    }

    static void lavaHalo(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color, float amount) {
        if (amount <= .005f) return;
        for (int i = 6; i > 0; i--)
            Glass.round(g, x - i, y - i, w + i * 2, h + i * 2, radius + i,
                    alpha(color, Math.round(amount * (7 - i) * 4)));
    }

    static void neverIcon(GuiGraphicsExtractor g, String name, float cx, float cy, int size, int color) {
        SharpIcons.centered(g, "neverlose", name, cx, cy, size, color);
    }

    /** The clear, half see-through boxes of Wurst's own ClickGUI. */
    private boolean wurstControl(GuiGraphicsExtractor g, Role role, String label, String detail, int x, int y, int w, int h, boolean on, boolean hot) {
        switch (role) {
            case HEADER -> {
                fill(g, x, y, w, h, 0x80101010);
                plainText(g, label, x + 2, y, w - 16, h, text);
                int size = 9, bx = x + w - size - 2, by = y + 2;
                hot = hot && g.mouseX() >= bx - 2;
                wurstBox(g, bx, by, size, size, hot);
                if (detail.equals("x")) {
                    int red = hot ? 0xffff0000 : 0xffd90000;
                    HudPrimitives.line(g, bx + 2, by + 2, bx + size - 2, by + size - 2, 1.4f, red);
                    HudPrimitives.line(g, bx + 2, by + size - 2, bx + size - 2, by + 2, 1.4f, red);
                } else triangle(g, bx + size / 2f, by + size / 2f, !detail.equals("+"), hot);
            }
            case MODULE -> {
                int top = y + 2, size = h - 2;
                fill(g, x + 1, top, w - 2, size, on ? hot ? 0xc000ff00 : 0x8000ff00 : hot ? 0xc0404040 : 0x80404040);
                outline(g, x + 1, top, w - 2, size, border);
                var font = Minecraft.getInstance().font;
                int room = w - 4 - (detail.isEmpty() ? 0 : 11), textW = Math.min(room, font.width(label));
                plainText(g, label, x + 2 + (room - textW) / 2, top, room, size, text);
            }
            case ARROW -> {
                if (hot) fill(g, x, y + 2, w - 1, h - 2, 0x60404040);
                fill(g, x, y + 2, 1, h - 2, border);
                triangle(g, x + w / 2f, y + 2 + (h - 2) / 2f, on, hot);
            }
            case TOGGLE, CHOICE -> {
                int size = Math.min(h, 11);
                wurstBox(g, x, y, size, size, hot);
                if (on) {
                    int green = hot ? 0xff00ff00 : 0xff00d900;
                    HudPrimitives.line(g, x + 2.5f, y + 5.5f, x + 4.7f, y + 8, 1.6f, green);
                    HudPrimitives.line(g, x + 4.7f, y + 8, x + 8.7f, y + 2.5f, 1.6f, green);
                }
                if (role == Role.CHOICE) plainText(g, label, x + size + 2, y, w - size - 2, size, text);
            }
            case VALUE -> {
                wurstBox(g, x, y, w, h, hot);
                int arrow = detail.isEmpty() ? 0 : 11;
                plainText(g, label, x + 3, y, w - 5 - arrow, h, text);
                if (arrow > 0) {
                    fill(g, x + w - arrow, y, 1, h, border);
                    triangle(g, x + w - arrow / 2f, y + h / 2f, on, hot);
                }
            }
            default -> {
                wurstBox(g, x, y, w, h, hot || on);
                var font = Minecraft.getInstance().font;
                int textW = Math.min(w - 4, font.width(label));
                plainText(g, label, x + (w - textW) / 2, y, w - 4, h, text);
            }
        }
        return true;
    }

    static void wurstBox(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hot) {
        fill(g, x, y, w, h, hot ? 0xc0404040 : 0x80404040);
        outline(g, x, y, w, h, 0x80101010);
    }

    /** Green and down opens, red and up closes. */
    private static void triangle(GuiGraphicsExtractor g, float cx, float cy, boolean up, boolean hot) {
        int color = up ? hot ? 0xffff0000 : 0xffd90000 : hot ? 0xff00ff00 : 0xff00d900;
        g.pose().pushMatrix().translate(cx, cy).scale(.5f);
        for (int row = 0; row < 6; row++) {
            int inset = up ? 5 - row : row;
            g.fill(-6 + inset, -3 + row, 6 - inset, -2 + row, color);
        }
        g.pose().popMatrix();
    }

    static void plainText(GuiGraphicsExtractor g, String value, int x, int y, int w, int h, int color) {
        if (w <= 1 || value.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        g.text(font, font.plainSubstrByWidth(value, w), x, y + Glass.capTop(h), color, false);
    }

    private boolean latestControl(GuiGraphicsExtractor g, Role role, String label, String detail, int x, int y, int w, int h,
                                  boolean on, boolean hot, float animation) {
        float middle = y + h / 2f;
        switch (role) {
            case TAB -> {
                if (on || hot) Glass.round(g, x, y, w, h, 3, on ? 0xff18354a : 0xff2c2c2c);
                LATEST.centered(g, label, x, y, w, h, on ? accent : text);
            }
            case MODULE -> {
                if (on || hot) Glass.round(g, x, y, w, h, 3, on ? 0xff383838 : 0xff2d2d2d);
                if (on) Glass.round(g, x, y + 3, 2, h - 6, 1, accent);
                LATEST.scroll(g, label, x + 6, y, w - 20, h, mix(text, accent, animation), false);
                if (animation > .02f) LegacyMenuPaint.espBox(g, x + w - 8, middle - 1.5f, 3, 3, 1.5f, 0, 0, alpha(accent, Math.round(255 * animation)));
            }
            case TOGGLE -> {
                LegacyMenuPaint.espBox(g, x, y, w, h, h / 2f, 0, 0, mix(hot ? 0xff505050 : 0xff444444, accent, animation));
                float knob = h - 2;
                LegacyMenuPaint.espBox(g, x + 1 + (w - h) * animation, y + 1, knob, knob, knob / 2, 0, 0, mix(0xffd6d6d6, 0xffffffff, animation));
            }
            case GROUP -> {
                int color = hot ? mix(LATEST_GROUP, 0xffffffff, .25f) : LATEST_GROUP;
                SharpIcons.centered(g, "neverlose", on ? "down" : "right", x + 4, middle, 7, color);
                LATEST_BOLD.aligned(g, label, x + 11, middle, color);
                int start = x + 17 + (int)Math.ceil(LATEST_BOLD.width(label));
                fill(g, start, Math.round(middle), x + w - start, 1, alpha(LATEST_GROUP, 90));
            }
            case VALUE -> {
                Glass.round(g, x, y, w, h, 3, on ? accent : hot ? 0xff505050 : 0xff424242);
                Glass.round(g, x + 1, y + 1, w - 2, h - 2, 2, 0xff303030);
                if (detail.isEmpty()) centered(g, LATEST_SMALL, label, x, y, w, h, text);
                else {
                    LATEST.scroll(g, label, x + 6, y, w - 19, h, text, false);
                    SharpIcons.centered(g, "neverlose", on ? "up" : "down", x + w - 8, middle, 7, muted);
                }
            }
            case LINK -> {
                if (hot) Glass.round(g, x, y, w, h, 3, 0xff383838);
                LATEST.scroll(g, label, x + 6, y, w - 12, h, text, false);
            }
            case ICON -> {
                if (hot) Glass.round(g, x, y, w, h, 3, label.equals("Close") ? 0xffc93b3b : 0xff343434);
                float cx = x + w / 2f;
                switch (label) {
                    case "Close" -> {
                        HudPrimitives.line(g, cx - 2.5f, middle - 2.5f, cx + 2.5f, middle + 2.5f, .6f, text);
                        HudPrimitives.line(g, cx - 2.5f, middle + 2.5f, cx + 2.5f, middle - 2.5f, .6f, text);
                    }
                    case "Maximize" -> LegacyMenuPaint.espBox(g, cx - 2.5f, middle - 2.5f, 5, 5, 1, .8f, 0, text);
                    case "Minimize" -> HudPrimitives.line(g, cx - 2.5f, middle, cx + 2.5f, middle, .8f, text);
                    default -> { for (int i = -1; i < 2; i++) LegacyMenuPaint.espBox(g, cx - .75f + i * 3, middle - .75f, 1.5f, 1.5f, .75f, 0, 0, text); }
                }
            }
            default -> { return false; }
        }
        return true;
    }

    /** Augustus b4 has no buttons: every control is a word that lights up under the mouse. */
    private boolean augustusControl(GuiGraphicsExtractor g, Role role, String label, int x, int y, int w, int h, boolean on, boolean hot) {
        switch (role) {
            case TAB -> {
                AUGUSTUS.aligned(g, label, x, y + h / 2f, text);
                if (on || hot) fill(g, x, y + h - 2, w, 1, on ? text : muted);
            }
            case TOGGLE -> AUGUSTUS.aligned(g, label, x, y + h / 2f, light(on ? 0xff00d600 : 0xffd60000, hot));
            case LINK -> AUGUSTUS.scroll(g, label, x, y, w, h, light(on ? accent : text, hot), false);
            case ICON -> {
                if (hot) {
                    boolean close = label.equals("×");
                    int radius = close && VibeFabric.MODULES.augustusRounded.on() ? 6 : 0;
                    g.enableScissor(x, y, x + w, y + h);
                    Glass.round(g, x - radius, y, w + radius, h + radius, radius, close ? 0xffed4245 : 0xff303030);
                    g.disableScissor();
                }
                float cx = x + w / 2f, cy = y + h / 2f;
                if (label.equals("×")) {
                    HudPrimitives.line(g, cx - 3, cy - 3, cx + 3, cy + 3, 1, text);
                    HudPrimitives.line(g, cx - 3, cy + 3, cx + 3, cy - 3, 1, text);
                } else outline(g, Math.round(cx) - 3, Math.round(cy) - 3, 6, 6, text);
            }
            default -> { return false; }
        }
        return true;
    }

    private static int light(int color, boolean hot) { return hot ? mix(color, 0xffffffff, .35f) : color; }

    /** Categories whose icon comes from the shared SVG sheet, or null for the ones drawn by each theme. */
    static String symbol(String category) {
        return switch (category) {
            case "SMP" -> "smp";
            case "Crystal PVP" -> "crystal";
            default -> null;
        };
    }

    /** The end crystal stays white in every theme and state. */
    static int symbolTint(String symbol, int color) { return "crystal".equals(symbol) ? 0xffffffff : color; }

    private static void drawSymbol(GuiGraphicsExtractor g, String category, int x, int y, int size, int color) {
        String symbol = symbol(category);
        if (size > 0) SvgIconTextures.draw(g, "codex", symbol, x, y, size, symbolTint(symbol, color));
    }

    static void spectrum(GuiGraphicsExtractor g, int left, int y, int right, int h) {
        gradient(g, left, y, right - left, h, 0xff62bdd3, 0xffbf79ac);
        gradient(g, (left + right) / 2, y, right - (left + right) / 2, h, 0xffbf79ac, 0xffb6cf6d);
    }

    static void gradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int first, int last) {
        if (w <= 0 || h <= 0) return;
        var pose = g.pose();
        pose.pushMatrix().translate(x + w, y).rotate((float)(Math.PI / 2));
        g.fillGradient(0, 0, h, w, last, first);
        pose.popMatrix();
    }

    static void fill(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (w > 0 && h > 0 && color >>> 24 != 0) g.fill(x, y, x + w, y + h, color);
    }

    static void centered(GuiGraphicsExtractor g, LegacyMenuFont font, String label, int x, int y, int w, int h, int color) {
        if (w > 3 && !label.isEmpty()) font.centered(g, font.fit(label, w - 3), x, y, w, h, color);
    }

    static void left(GuiGraphicsExtractor g, LegacyMenuFont font, String label, int x, int y, int w, int h, int color) {
        if (w <= 1 || label.isEmpty()) return;
        font.aligned(g, font.fit(label, w), x, y + h / 2f, color);
    }

    static int alpha(int c, int a) { return c & 0x00ffffff | a << 24; }

    static int mix(int a, int b, float t) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8)
            result |= Math.round((a >>> shift & 255) * (1 - t) + (b >>> shift & 255) * t) << shift;
        return result;
    }
}
