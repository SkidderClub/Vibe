package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.LegacyMenuFont.BODY;
import static dev.vibe.fabric.screen.LegacyMenuFont.BOLD;
import static dev.vibe.fabric.screen.LegacyMenuFont.COMPACT;
import static dev.vibe.fabric.screen.LegacyMenuFont.SMALL;

import java.awt.Color;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.VisualModules;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Paint rules from Legacy's DropdownStyle, NeverLoseStyle and the individual workspaces. */
final class ClickThemeDesign {
    private static final LegacyMenuFont NOVO = LegacyMenuFont.asset("novoline/SF.ttf", 9);
    private static final LegacyMenuFont NOVO_HEADER = LegacyMenuFont.asset("novoline/SF.ttf", 10);
    private static final LegacyMenuFont NOVO_ICONS = LegacyMenuFont.asset("novoline/stylesicons.ttf", 12);
    private static final LegacyMenuFont DIABLO_LABEL = LegacyMenuFont.asset("diablo/sfregular.ttf", 9);
    private static final LegacyMenuFont DIABLO_ICONS = LegacyMenuFont.asset("diablo/guiicons.ttf", 12);
    private static final LegacyMenuFont ADJUST_LABEL = LegacyMenuFont.asset("adjust/tahoma.ttf", 10);
    private static final LegacyMenuFont ADJUST_HEADER = LegacyMenuFont.asset("adjust/tahoma-bold.otf", 12);
    enum Layout { DROPDOWN, SKEET, NEVERLOSE, BREEZE, AUGUSTUS, XANAX, LAVALAMP }
    enum Role { TOOL, HEADER, TAB, MODULE, VIBE_CARD, TOGGLE, CHOICE, VALUE, ICON, SWATCH, PICK }

    final Glass.Theme theme;
    final Layout layout;
    final int surface, raised, border, text, muted, accent;
    final dev.vibe.ui.clickgui.BreezePalette breeze;

    ClickThemeDesign(Glass.Theme theme) {
        this.theme = theme;
        breeze = dev.vibe.ui.clickgui.BreezePalette.from(dev.vibe.fabric.VibeFabric.MODULES.breezePalette.value());
        layout = switch (theme) {
            case LAVALAMP -> Layout.LAVALAMP;
            case NEVERLOSE -> Layout.NEVERLOSE;
            case BREEZE -> Layout.BREEZE;
            case AUGUSTUS -> Layout.AUGUSTUS;
            case XANAX -> Layout.XANAX;
            case SKEET, VIBE -> Layout.SKEET;
            default -> Layout.DROPDOWN;
        };
        surface = switch (theme) {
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
            default -> 0xff161616;
        };
        raised = switch (theme) {
            case NEVERLOSE -> 0xff111318;
            case BREEZE -> breeze.row;
            case AUGUSTUS -> 0xff222222;
            case XANAX -> 0xff202020;
            case ADJUST -> 0xff18181c;
            default -> 0xff1b1b1e;
        };
        border = switch (theme) {
            case NEVERLOSE -> 0xff1d2027;
            case ADJUST -> 0x66454a57;
            case BREEZE -> breeze.border;
            case FUTURISTIC -> 0xaa3e88b7;
            default -> 0xff28272a;
        };
        text = theme == Glass.Theme.NEVERLOSE ? 0xffd3d7df : theme == Glass.Theme.BREEZE ? breeze.text : 0xfff0f1f5;
        muted = theme == Glass.Theme.NEVERLOSE ? 0xff7b828e : theme == Glass.Theme.BREEZE ? breeze.muted : 0xffa4a4ab;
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
            case FUTURISTIC -> 0xff44c7ec;
            case ADJUST -> VisualModules.tint(VibeFabric.MODULES.primaryColor.value());
            case LAVALAMP -> MenuBackdrops.accent();
            default -> 0xffa2bd68;
        };
    }

    int columnWidth() {
        return switch (theme) {
            case DIABLO, NOVOLINE -> 100;
            case WURST -> 126;
            case ADJUST -> 132;
            case FUTURISTIC -> 143;
            default -> 148;
        };
    }

    int columnGap() { return switch (theme) {
        case DIABLO -> 5;
        case ADJUST -> 4;
        case NOVOLINE -> 10;
        default -> 12;
    }; }

    int headerHeight() { return switch (theme) {
        case DIABLO, WURST, NOVOLINE -> 15;
        case ADJUST -> 22;
        default -> 25;
    }; }

    int rowHeight() { return switch (theme) {
        case NOVOLINE -> 14;
        case WURST -> 16;
        case DIABLO -> 17;
        default -> 22;
    }; }

    int columnRadius() { return switch (theme) {
        case FAN -> 7;
        case DIABLO -> 5;
        case WURST, NOVOLINE, ADJUST -> 0;
        default -> 4;
    }; }

    int groupAccent(String group) {
        if (theme != Glass.Theme.DIABLO) return accent;
        return switch (group) {
            case "Combat" -> 0xff8059b2;
            case "Movement" -> 0xff5977b2;
            case "World" -> 0xff59a4b2;
            case "Visual" -> 0xff595eb2;
            default -> 0xff9a59b2;
        };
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
                spectrum(g, x + 2, y - 3, right - 2, 2);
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
                Glass.round(g, x, y, w, h, radius, surface);
                Glass.round(g, x, y, w, 20, radius, raised);
                fill(g, x, y + 20 - radius, w, radius, raised);
                fill(g, x + rail, y + 20, 1, bottom - y - 20, border);
            }
            default -> { }
        }
    }

    void column(GuiGraphicsExtractor g, int x, int y, int w, int h, String category) {
        int radius = columnRadius(), tint = groupAccent(category);
        Glass.round(g, x, y, w, h, radius, theme == Glass.Theme.DIABLO ? tint : border);
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, radius - 1), surface);
        if (theme == Glass.Theme.FUTURISTIC) fill(g, x, y + headerHeight(), w, 1, tint);
    }

    void button(GuiGraphicsExtractor g, Role role, String label, String detail, int x, int y, int w, int h,
                boolean on, boolean hot, float animation, String group) {
        int tint = groupAccent(group);
        var face = theme == Glass.Theme.LAVALAMP || theme == Glass.Theme.BREEZE ? SMALL : COMPACT;
        int color = on || hot ? text : muted;
        if (layout == Layout.LAVALAMP) {
            if (role == Role.MODULE) {
                if (on || hot) LegacyMenuPaint.glass(g, x, y, w, h, tint, false, on ? .53f : .22f);
                left(g, BODY, label, x + 9, y, w - 23, h, animation > .5f || on ? text : muted);
                Glass.round(g, x + w - 14, y + h / 2 - 4, 8, 8, 4, alpha(tint, Math.round(78 * animation)));
                Glass.round(g, x + w - 12, y + h / 2 - 2, 4, 4, 2, mix(0xff566575, tint, animation));
            } else if (role == Role.PICK) {
                if (on || hot) Glass.round(g, x, y, w, h, 5, alpha(tint, on ? 115 : 30));
                if (on) {
                    Glass.round(g, x + 7, y + h / 2 - 5, 10, 10, 5, alpha(tint, 78));
                    Glass.round(g, x + 9, y + h / 2 - 3, 6, 6, 3, tint);
                    centered(g, SMALL, "✓", x + w - 24, y, 20, h, text);
                }
                left(g, on ? BOLD : face, label, x + 23, y, w - 53, h, on ? text : muted);
            } else if (role == Role.TOGGLE) toggle(g, x, y, w, h, animation, tint);
            else {
                LegacyMenuPaint.glass(g, x, y, w, h, tint, false, on ? .6f : hot ? .27f : 0);
                centered(g, face, label, x, y, w, h, text);
            }
            return;
        }
        if (role == Role.HEADER && layout == Layout.DROPDOWN) {
            columnHeader(g, label, x, y, w, h, tint, group);
        } else if (role == Role.MODULE && layout == Layout.DROPDOWN) {
            columnRow(g, label, detail, x, y, w, h, animation, hot, tint);
        } else if (layout == Layout.BREEZE && role == Role.VIBE_CARD) {
            Glass.round(g, x, y, w, h, 12, hot ? breeze.raised : raised);
            g.enableScissor(x, y, x + 33, y + h);
            Glass.round(g, x, y, w, h, 12, on ? tint : breeze.raised);
            g.disableScissor();
            Glass.round(g, x + 13, y + h / 2 - 3, 6, 6, 3, text);
            if (on) centered(g, BOLD, "✓", x, y, 33, h, text);
            left(g, BOLD, label, x + 40, y + 3, w - 66, h / 2, text);
            left(g, SMALL, detail, x + 40, y + h / 2, w - 66, h / 2 - 2, muted);
        } else if (layout == Layout.SKEET && role == Role.MODULE) {
            fill(g, x, y, w, h, on ? tint : border);
            fill(g, x + 1, y + 1, w - 2, h - 2, hot ? 0xff242424 : 0xff161616);
            fill(g, x + 4, y + h / 2 - 2, 4, 4, on ? tint : 0xff5b5b63);
            left(g, COMPACT, label, x + 12, y, w - 24, h, text);
        } else if (layout == Layout.NEVERLOSE && role == Role.MODULE) {
            Glass.round(g, x, y, w, h, 5, hot ? 0xff1a1d23 : raised);
            left(g, SMALL, label, x + 9, y, w - 44, h, text);
            toggle(g, x + w - 30, y + (h - 13) / 2, 24, 13, animation, tint);
        } else if (role == Role.TOGGLE) {
            if (layout == Layout.NEVERLOSE || layout == Layout.BREEZE) toggle(g, x, y, w, h, animation, tint);
            else {
                fill(g, x, y, w, h, border);
                fill(g, x + 1, y + 1, w - 2, h - 2, on ? tint : raised);
            }
        } else {
            int fill = switch (layout) {
                case BREEZE -> on ? tint : hot ? breeze.raised : raised;
                case NEVERLOSE -> on ? 0xff252a31 : hot ? 0xff191e25 : role == Role.TAB ? 0x00101419 : 0xff1b1e26;
                case AUGUSTUS -> role == Role.TAB ? on ? 0xff3d3d3d : 0xff222222 : on ? 0xff353535 : raised;
                case XANAX -> on ? 0xff2e2020 : hot ? 0xff252525 : 0xff171717;
                case SKEET -> on ? 0xff262626 : hot ? 0xff202020 : 0xff161616;
                default -> on ? mix(surface, tint, .5f) : hot ? 0xff303039 : raised;
            };
            int radius = switch (layout) {
                case BREEZE -> 7;
                case NEVERLOSE -> 5;
                case AUGUSTUS -> 3;
                default -> 0;
            };
            Glass.round(g, x, y, w, h, radius, fill);
            if (on && (role == Role.TAB || role == Role.MODULE) && layout != Layout.BREEZE) fill(g, x, y + h - 1, w, 1, tint);
            if (layout == Layout.SKEET && role == Role.TAB) {
                categoryGlyph(g, group, x + w / 2, y + h / 2 - (h >= 21 ? 4 : 0), on ? tint : muted);
                if (h >= 21 && on) centered(g, COMPACT, label, x, y + h - 11, w, 10, text);
            } else if (role == Role.MODULE) left(g, face, label, x + 6, y, w - 15, h, color);
            else centered(g, face, label, x, y, w, h, color);
        }
    }

    private void columnHeader(GuiGraphicsExtractor g, String title, int x, int y, int w, int h, int tint, String group) {
        switch (theme) {
            case DIABLO -> Glass.round(g, x, y, w, h + 4, 5, tint);
            case SUIZIDEX -> {
                Glass.round(g, x, y, w, h + 2, 4, tint);
                gradient(g, x + 3, y + 1, w - 6, h - 1, tint, VisualModules.tint(VibeFabric.MODULES.suizideFade.value()));
            }
            case FAN -> Glass.round(g, x, y, w, h + 3, 7, 0xff34385c);
            case ADJUST -> gradient(g, x, y, w, h, mix(tint, -1, .22f),
                    mix(VisualModules.tint(VibeFabric.MODULES.secondaryColor.value()), 0xff000000, .23f));
            case FUTURISTIC -> fill(g, x, y, w, h, 0xea142745);
            default -> fill(g, x, y, w, h, theme == Glass.Theme.NOVOLINE ? 0xff1d1d1d : 0xf7111113);
        }
        if (theme == Glass.Theme.FAN) Glass.round(g, x + 8, y + 6, 3, 13, 2, tint);
        if (theme == Glass.Theme.NOVOLINE) {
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
        if (theme == Glass.Theme.WURST) {
            centered(g, COMPACT, "−", x + w - 13, y, 12, h, text);
            left(g, COMPACT, title, x + 4, y, w - 18, h, text);
        } else if (theme == Glass.Theme.NOVOLINE || theme == Glass.Theme.DIABLO || theme == Glass.Theme.FAN)
            left(g, theme == Glass.Theme.NOVOLINE ? NOVO_HEADER : theme == Glass.Theme.DIABLO ? DIABLO_LABEL : SMALL,
                    title, x + (theme == Glass.Theme.NOVOLINE ? 4 : 16), y, w - 21, h, text);
        else if (theme == Glass.Theme.ADJUST) centered(g, ADJUST_HEADER, title, x, y, w, h, text);
        else centered(g, BOLD, title, x, y, w, h, text);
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
                color = dark ? text : mix(0xff20272b, text, enabled);
            }
            case FAN -> {
                Glass.round(g, x + 4, y + 1, w - 8, h - 2, 4, mix(hot ? 0xff363d57 : 0xff292c3d, tint, enabled * .72f));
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
                fill(g, x + 1, y + 1, w - 2, h - 2, mix(0xff1b2b48, tint, enabled * .45f));
                if (enabled > .02f) fill(g, x + 2, y + 3, 2, h - 6, tint);
            }
            default -> {
                if (hot) fill(g, x, y, w, h, 0x20ffffff);
                color = mix(muted, text, enabled);
            }
        }
        var face = switch (theme) {
            case NOVOLINE -> NOVO;
            case DIABLO -> DIABLO_LABEL;
            case ADJUST -> ADJUST_LABEL;
            case WURST -> COMPACT;
            default -> SMALL;
        };
        if (theme == Glass.Theme.WURST) {
            var font = net.minecraft.client.Minecraft.getInstance().font;
            g.text(font, font.plainSubstrByWidth(label, w - 16), x + 3, y + (h - 8) / 2, color, false);
        } else if (theme == Glass.Theme.PACKETV3 || theme == Glass.Theme.SUIZIDEX || theme == Glass.Theme.NOVOLINE)
            face.scroll(g, label, x + 6, y, w - 12, h, color, true);
        else face.scroll(g, label, x + (theme == Glass.Theme.FAN ? 12 : 5), y, w - 20, h, color, false);
        if (!detail.isEmpty()) centered(g, COMPACT, detail, x + w - 15, y, 12, h, muted);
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
            Glass.round(g, x - 2, y - 2, w + 4, h + 4, h / 2 + 2, alpha(tint, Math.round(75 * progress)));
            LegacyMenuPaint.glass(g, x, y, w, h, tint, false, progress);
        } else Glass.round(g, x, y, w, h, h / 2, mix(0xff22252f, tint, .65f * progress));
        int size = h - 4;
        Glass.round(g, x + 2 + Math.round((w - h) * progress), y + 2, size, size, size / 2,
                mix(0xff8e99a7, 0xfff0f6ff, progress));
    }

    static void categoryGlyph(GuiGraphicsExtractor g, String group, int cx, int cy, int color) {
        switch (group) {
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
            default -> centered(g, BOLD, group.isEmpty() ? "•" : group.substring(0, 1), cx - 6, cy - 6, 12, 12, color);
        }
    }

    static void spectrum(GuiGraphicsExtractor g, int left, int y, int right, int h) {
        gradient(g, left, y, right - left, h, 0xff62bdd3, 0xffbf79ac);
        gradient(g, (left + right) / 2, y, right - (left + right) / 2, h, 0xffbf79ac, 0xffb6cf6d);
    }

    private static void gradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int first, int last) {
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
        String display = font.fit(label, w);
        font.draw(g, display, x, y + Math.max(0, (h - font.height(display)) / 2), color);
    }

    static int alpha(int c, int a) { return c & 0x00ffffff | a << 24; }

    static int mix(int a, int b, float t) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8)
            result |= Math.round((a >>> shift & 255) * (1 - t) + (b >>> shift & 255) * t) << shift;
        return result;
    }
}
