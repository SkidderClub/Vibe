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
    enum Layout { DROPDOWN, SKEET, NEVERLOSE, BREEZE, AUGUSTUS, XANAX, LAVALAMP, EXPLORER }
    enum Role { TOOL, HEADER, TAB, MODULE, VIBE_CARD, TOGGLE, CHOICE, VALUE, ICON, SWATCH, PICK, NAV, SELECT, ENABLE }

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
            case XANAX -> Layout.XANAX;
            case SKEET, VIBE -> Layout.SKEET;
            default -> Layout.DROPDOWN;
        };
        surface = switch (theme) {
            case XP -> XpTheme.PAPER;
            case WII -> 0xffeff0f2;
            case WURST -> 0xff404040;
            case NOVOLINE -> 0xff1d1d1d;
            case DIABLO -> 0xff131313;
            case SUIZIDEX -> VibeFabric.MODULES.suizideDark.on() ? 0xf20c0c11 : 0xebedf5f0;
            case PACKETV3 -> 0xef1b1b1d;
            case FAN -> 0xf2202230;
            case ADJUST -> 0xed121419;
            case FUTURISTIC -> 0xe9182240;
            case NEVERLOSE -> 0xff0d1015;
            case AUGUSTUS -> alpha(0x181818, VibeFabric.MODULES.augustusAlpha.number());
            case XANAX -> 0xff141414;
            case BREEZE -> alpha(breeze.background, 229);
            case CODEX, NANO, PHANTOM, METRO -> theme.canvas;
            default -> 0xff161616;
        };
        raised = switch (theme) {
            case NEVERLOSE -> 0xff111318;
            case BREEZE -> breeze.row;
            case AUGUSTUS -> 0xff222222;
            case XANAX -> 0xff202020;
            case ADJUST -> 0xff18181c;
            case CODEX, NANO, PHANTOM, METRO -> theme.control;
            case WII -> 0xffffffff;
            default -> 0xff1b1b1e;
        };
        border = switch (theme) {
            case XP -> 0xff7f9db9;
            case WII -> 0xffc3c7cc;
            case NEVERLOSE -> 0xff1d2027;
            case ADJUST -> 0x66454a57;
            case BREEZE -> breeze.border;
            case FUTURISTIC -> 0xaa3e88b7;
            case CODEX -> 0xff37394f;
            default -> 0xff28272a;
        };
        text = theme == Glass.Theme.WII ? Wii.INK : theme == Glass.Theme.XP ? XpTheme.INK : theme == Glass.Theme.NEVERLOSE ? 0xffd3d7df : theme == Glass.Theme.BREEZE ? breeze.text : 0xfff0f1f5;
        muted = theme == Glass.Theme.WII ? Wii.SOFT : theme == Glass.Theme.XP ? 0xff405582 : theme == Glass.Theme.NEVERLOSE ? 0xff7b828e : theme == Glass.Theme.BREEZE ? breeze.muted : 0xffa4a4ab;
        accent = switch (theme) {
            case WURST -> 0xffff8800;
            case NEVERLOSE -> 0xff3984ff;
            case AUGUSTUS -> 0xff19ace7;
            case XANAX -> 0xffb7352b;
            case BREEZE -> Glass.activeAccent(theme);
            case NOVOLINE -> VisualModules.tint(VibeFabric.MODULES.novolineColor.value());
            case PACKETV3 -> VisualModules.tint(VibeFabric.MODULES.packetColor.value());
            case SUIZIDEX -> VisualModules.tint(VibeFabric.MODULES.suizideColor.value());
            case FAN -> 0xff5865f2;
            case FUTURISTIC, SKEET -> VibeFabric.MODULES.primaryColor.argb();
            case ADJUST -> VisualModules.tint(VibeFabric.MODULES.primaryColor.value());
            case LAVALAMP -> MenuBackdrops.accent();
            case CODEX, METRO, XP, WII -> theme.accent;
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
        case DIABLO, WURST, NOVOLINE -> 15;
            case ADJUST -> adjustSize(22);
            case FUTURISTIC -> 24;
        default -> 25;
    }; }

    int rowHeight() { return switch (theme) {
        case NOVOLINE -> 14;
        case WURST -> 16;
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
                Glass.round(g, x, y, w, h, layout == Layout.BREEZE ? 22 : 8, border);
                Glass.round(g, x + 1, y + 1, w - 2, h - 2, layout == Layout.BREEZE ? 21 : 7, surface);
                if (layout == Layout.NEVERLOSE) Glass.round(g, x + 2, y + 1, rail, h - 2, 7, 0xff101419);
                fill(g, x + rail, y + 1, 1, h - 2, border);
            }
            case XANAX -> {
                fill(g, x, y, w, h, 0xff080808);
                fill(g, x + 1, y + 1, w - 2, h - 2, 0xff343434);
                fill(g, x + 3, y + 3, w - 6, h - 6, 0xff202020);
                fill(g, x + 5, y + 30, w - 10, h - 35, surface);
                spectrum(g, x + 7, y + 28, right - 7, 1);
            }
            case AUGUSTUS -> {
                int radius = VibeFabric.MODULES.augustusRounded.on() ? 8 : 0;
                g.enableScissor(x, y, right, y + 27);
                Glass.round(g, x, y, w, h, radius, alpha(raised, VibeFabric.MODULES.augustusAlpha.number()));
                g.disableScissor();
                g.enableScissor(x, y + 27, right, bottom);
                Glass.round(g, x, y, w, h, radius, surface);
                g.disableScissor();
                fill(g, x + rail - 1, y + 27, 2, bottom - y - 27, border);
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
                    g.enableScissor(x, y, x + w, y + h - radius);
                    g.fillGradient(x + 1, y + headerHeight(), x + w - 1, y + h, surface, 0xe5c7ffe6);
                    g.disableScissor();
                }
            }
            case ADJUST -> {
                fill(g, x, y, w, h, border);
                fill(g, x + 1, y + 1, w - 2, h - 2, surface);
            }
            default -> Glass.round(g, x, y, w, h, radius, surface);
        }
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
                if (role == Role.TAB && symbol(group) != null) symbolLabel(g, face, group, label, x, y, w, h, color);
                else centered(g, face, label, x, y, w, h, text);
            }
            return;
        }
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
            if (size > 0) SvgIconTextures.centered(g, "breeze", group, x + w / 2f, y + h / 2f, size, color);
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
            COMPACT.scroll(g, label, x + 1, y, w - 11, h, hot ? text : muted, false);
            if (!detail.isEmpty()) chevron(g, x + w - 5, y + h / 2f, detail.equals("⌃"), muted);
        } else if (role == Role.TOGGLE) {
            if (layout == Layout.NEVERLOSE || layout == Layout.BREEZE || layout == Layout.DROPDOWN
                    && (theme == Glass.Theme.SUIZIDEX || theme == Glass.Theme.FAN || theme == Glass.Theme.PACKETV3 || theme == Glass.Theme.WURST)) {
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
        } else if (layout == Layout.AUGUSTUS && role == Role.TAB) {
            if (on) fill(g, x + 1, y + h - 4, w - 2, 2, text);
            if (symbol(group) != null) symbolLabel(g, SMALL, group, label, x + 1, y - 1, w - 2, h, text);
            else left(g, SMALL, label, x + 1, y - 1, w - 2, h, text);
        } else if (layout == Layout.AUGUSTUS && role == Role.MODULE) {
            if (hot) fill(g, x, y, w, h, 0xff222222);
            if (on) left(g, SMALL, ">", x + 1, y, 10, h, text);
            SMALL.scroll(g, label, x + 15, y, w - 18, h, animation > .5f ? accent : text, false);
        } else {
            int fill = switch (layout) {
                case BREEZE -> on ? tint : hot ? breeze.raised : raised;
                case NEVERLOSE -> on ? 0xff252a31 : hot ? 0xff191e25 : role == Role.TAB ? 0x00101419 : 0xff1b1e26;
                case AUGUSTUS -> role == Role.TAB ? on ? 0xff3d3d3d : 0xff222222 : on ? 0xff353535 : raised;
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
            if (on && (role == Role.TAB || role == Role.MODULE) && layout != Layout.BREEZE && layout != Layout.SKEET)
                fill(g, x, y + h - 1, w, 1, tint);
            if (layout == Layout.SKEET && role == Role.TAB) {
                skeetIcon(g, label, group, x, y, w, h, on);
            } else if (layout == Layout.NEVERLOSE && role == Role.TAB) {
                categoryGlyph(g, group, x + 14, y + h / 2, on ? tint : muted);
                SMALL.scroll(g, label, x + 28, y, w - 32, h, on ? 0xfff0f2f6 : muted, false);
            } else if (role == Role.TAB && symbol(group) != null) {
                symbolLabel(g, face, group, label, x, y, w, h, color);
            } else if (role == Role.MODULE) left(g, face, label, x + 6, y, w - 15, h, color);
            else centered(g, face, label, x, y, w, h, color);
        }
    }

    private void columnHeader(GuiGraphicsExtractor g, String title, String detail, int x, int y, int w, int h, int tint, String group) {
        int radius = detail.equals("+") ? 0 : columnRadius();
        g.enableScissor(x, y, x + w, y + h);
        switch (theme) {
            case DIABLO -> Glass.round(g, x, y, w, h + radius, 5, tint);
            case SUIZIDEX -> {
                Glass.round(g, x, y, w, h + radius, 4, tint);
                gradient(g, x + 3, y, w - 6, h, tint, VibeFabric.MODULES.suizideFade.argb());
            }
            case FAN -> {
                Glass.round(g, x, y, w, h + radius, 7, 0xff34385c);
                g.fillGradient(x + 6, y, x + w - 6, y + h, 0xff34385c, 0xff2d3150);
            }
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
        if (symbol(group) != null && theme != Glass.Theme.NOVOLINE && theme != Glass.Theme.DIABLO) {
            symbolLabel(g, theme == Glass.Theme.ADJUST ? adjustFont(true) : SMALL, group, title,
                    x + 4, y, w - (theme == Glass.Theme.FAN || theme == Glass.Theme.WURST ? 20 : 8), h, text);
            if (theme == Glass.Theme.WURST) nativeText(g, detail, x + w - 10, y, 10, h, text);
        } else if (theme == Glass.Theme.WURST) {
            nativeText(g, detail, x + w - 10, y, 10, h, text);
            nativeText(g, title, x + 4, y, w - 18, h, text);
        } else if (theme == Glass.Theme.NOVOLINE || theme == Glass.Theme.DIABLO || theme == Glass.Theme.FAN)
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
            case WURST -> {
                fill(g, x, y, w, h, mix(hot ? 0xb0606060 : 0x70404040, 0xb040aa40, enabled));
                fill(g, x, y, w, 1, 0x80101010);
            }
            case SUIZIDEX -> {
                boolean dark = VibeFabric.MODULES.suizideDark.on();
                int row = dark ? hot ? 0xef30303a : 0xef202027 : hot ? 0xfffaffff : 0xf4f0f3f3;
                Glass.round(g, x + 4, y + 1, w - 8, h - 3, 5, mix(row, tint, enabled));
                gradient(g, x + 9, y + 1, w - 18, h - 3, mix(row, tint, enabled),
                        mix(row, VibeFabric.MODULES.suizideFade.argb(), enabled));
                color = dark ? text : mix(0xff20272b, text, enabled);
            }
            case FAN -> {
                int tile = hot ? 0xff363d57 : 0xff292c3d;
                Glass.round(g, x + 4, y + 1, w - 8, h - 2, 4, mix(tile, tint, enabled * .72f));
                gradient(g, x + 8, y + 1, w - 16, h - 2, mix(tile, tint, enabled * .72f), mix(tile, 0xff383e7b, enabled));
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
            case WURST -> COMPACT;
            default -> SMALL;
        };
        if (theme == Glass.Theme.WURST) nativeText(g, label, x + 3, y, w - 7, h, color);
        else if (theme == Glass.Theme.FUTURISTIC) {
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
            default -> layout == Layout.DROPDOWN ? SMALL : COMPACT;
        };
    }

    void settingBlock(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        switch (theme) {
            case SUIZIDEX -> {
                boolean light = !VibeFabric.MODULES.suizideDark.on();
                int first = VibeFabric.MODULES.suizideColor.argb(), last = VibeFabric.MODULES.suizideFade.argb();
                int a = light ? first : mix(surface, first, .16f), b = light ? last : mix(surface, last, .16f);
                Glass.round(g, x, y, w, h, 6, a);
                gradient(g, x + 5, y, w - 10, h, a, b);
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
            Glass.round(g, x, y, w, h, h / 2, mix(0xff090c10, 0xff214478, progress));
        } else Glass.round(g, x, y, w, h, h / 2, mix(0xff22252f, tint, .65f * progress));
        int size = h - 4;
        Glass.round(g, x + 2 + Math.round((w - h) * progress), y + 2, size, size, size / 2,
                layout == Layout.NEVERLOSE ? mix(0xff7d8792, tint, progress) : mix(0xff8e99a7, 0xfff0f6ff, progress));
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

    static void categoryGlyph(GuiGraphicsExtractor g, String group, int cx, int cy, int color) {
        switch (group) {
            case "SMP", "Crystal PVP" -> drawSymbol(g, group, cx - 6, cy - 6, 12, color);
            case "Combat" -> {
                Glass.round(g, cx - 4, cy - 4, 8, 8, 4, color);
                Glass.round(g, cx - 3, cy - 3, 6, 6, 3, 0xff161616);
                fill(g, cx - 1, cy - 1, 2, 2, color);
            }
            case "Visual" -> {
                Glass.round(g, cx - 6, cy - 3, 12, 6, 3, color);
                Glass.round(g, cx - 4, cy - 2, 8, 4, 2, 0xff161616);
                Glass.round(g, cx - 1, cy - 1, 3, 3, 1, color);
            }
            case "Movement" -> {
                for (int i = 0; i < 5; i++) fill(g, cx + 1 - i, cy - 4 + i * 2, 2, 2, color);
                fill(g, cx - 3, cy, 7, 1, color);
            }
            case "World" -> {
                fill(g, cx - 4, cy - 4, 8, 8, color);
                fill(g, cx - 3, cy - 3, 6, 6, 0xff161616);
                fill(g, cx - 3, cy, 6, 1, color);
            }
            default -> centered(g, BOLD, group.isEmpty() ? "?" : group.substring(0, 1), cx - 9, cy - 9, 18, 18, color);
        }
    }

    /** Categories whose icon comes from the shared SVG sheet, or null for the ones drawn by each theme. */
    static String symbol(String category) {
        return switch (category) {
            case "SMP" -> "smp";
            case "Crystal PVP" -> "crystal";
            default -> null;
        };
    }

    /** Extra tab width for the icon and its gap. */
    static int symbolSpace(String category) { return symbol(category) == null ? 0 : 14; }

    /** The end crystal stays white in every theme and state. */
    static int symbolTint(String symbol, int color) { return "crystal".equals(symbol) ? 0xffffffff : color; }

    private static void drawSymbol(GuiGraphicsExtractor g, String category, int x, int y, int size, int color) {
        String symbol = symbol(category);
        if (size > 0) SvgIconTextures.draw(g, "codex", symbol, x, y, size, symbolTint(symbol, color));
    }

    private static void symbolLabel(GuiGraphicsExtractor g, LegacyMenuFont font, String category, String label,
                                   int x, int y, int w, int h, int color) {
        int size = Math.min(13, Math.min(h - 3, w - 4));
        if (size <= 0) return;
        int labelWidth = (int)Math.ceil(font.width(label));
        if (w < labelWidth + size + 6) {
            drawSymbol(g, category, x + (w - size) / 2, y + (h - size) / 2, size, color);
            return;
        }
        int start = x + (w - labelWidth - size - 4) / 2;
        drawSymbol(g, category, start, y + (h - size) / 2, size, color);
        left(g, font, label, start + size + 4, y, labelWidth + 2, h, color);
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
