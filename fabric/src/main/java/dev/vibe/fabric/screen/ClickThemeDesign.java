package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.LegacyMenuFont.BODY;
import static dev.vibe.fabric.screen.LegacyMenuFont.BOLD;
import static dev.vibe.fabric.screen.LegacyMenuFont.COMPACT;
import static dev.vibe.fabric.screen.LegacyMenuFont.SMALL;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.module.VisualModules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/** Paint rules from Legacy's DropdownStyle, NeverLoseStyle and the individual workspaces. */
public class ClickThemeDesign {
    private static final java.util.Map<Glass.Theme, java.util.function.Supplier<? extends ClickThemeDesign>> REGISTERED = new java.util.EnumMap<>(Glass.Theme.class);

    static final LegacyMenuFont AUGUSTUS = LegacyMenuFont.desktop("Consolas", java.awt.Font.PLAIN, 9);
    static final LegacyMenuFont AUGUSTUS_TITLE = LegacyMenuFont.desktop("Consolas", java.awt.Font.BOLD, 10);
    /** Heights of the title bars. */
    static final int AUGUSTUS_BAR = 17, LATEST_BAR = 26;
    static final LegacyMenuFont LATEST = LegacyMenuFont.asset("codex/Inter-Regular.ttf", 8), LATEST_SMALL = LegacyMenuFont.asset("codex/Inter-Regular.ttf", 7),
            LATEST_TITLE = LegacyMenuFont.asset("codex/Inter-SemiBold.ttf", 11), LATEST_BOLD = LegacyMenuFont.asset("codex/Inter-SemiBold.ttf", 8);
    static final int LATEST_GROUP = 0xffe0a12e;
    private static final LegacyMenuFont NOVO = LegacyMenuFont.asset("novoline/SF.ttf", 9);
    private static final LegacyMenuFont NOVO_HEADER = LegacyMenuFont.asset("novoline/SF.ttf", 10);
    private static final LegacyMenuFont NOVO_ICONS = LegacyMenuFont.asset("novoline/stylesicons.ttf", 12);
    private static final java.util.Map<Integer, LegacyMenuFont> ADJUST_FONTS = new java.util.HashMap<>();
    private static final java.util.Map<String, Identifier> SKEET_ICONS = java.util.Map.of(
            "Combat", skeetTexture("combat"), "Visual", skeetTexture("visuals"), "Movement", skeetTexture("movement"),
            "World", skeetTexture("world"), "Meme", skeetTexture("meme"), "Client", skeetTexture("utilities"));
    /** WINDOW is a window that its design fills itself. */
    public enum Layout { DROPDOWN, SKEET, BREEZE, AUGUSTUS, LATEST, LAVALAMP, EXPLORER, WINDOW }
    public enum Role { TOOL, HEADER, TAB, MODULE, VIBE_CARD, TOGGLE, CHOICE, VALUE, ICON, SWATCH, PICK, NAV, SELECT, ENABLE, LINK, ARROW, GROUP }

    public final Glass.Theme theme;
    public final Layout layout;
    public final int surface, raised, border, text, muted, accent;
    final dev.vibe.ui.clickgui.BreezePalette breeze;

    /** Adds a ClickGUI theme that comes with an extension. */
    public static void register(Glass.Theme theme, java.util.function.Supplier<? extends ClickThemeDesign> design) {
        if (REGISTERED.putIfAbsent(theme, design) != null) throw new IllegalStateException("ClickGUI theme already exists: " + theme);
    }
    public static void unregister(Glass.Theme theme) { REGISTERED.remove(theme); }
    static ClickThemeDesign of(Glass.Theme theme) {
        var design = REGISTERED.get(theme);
        return design == null ? new ClickThemeDesign(theme) : design.get();
    }

    protected ClickThemeDesign(Glass.Theme theme, Layout layout, int surface, int raised, int border, int text, int muted, int accent) {
        this.theme = theme;
        this.layout = layout;
        this.surface = surface;
        this.raised = raised;
        this.border = border;
        this.text = text;
        this.muted = muted;
        this.accent = accent;
        breeze = null;
    }

    private ClickThemeDesign(Glass.Theme theme) {
        this.theme = theme;
        breeze = dev.vibe.ui.clickgui.BreezePalette.from(dev.vibe.fabric.VibeFabric.MODULES.breezePalette.value());
        layout = switch (theme) {
            case XP -> Layout.EXPLORER;
            case LAVALAMP -> Layout.LAVALAMP;
            case BREEZE -> Layout.BREEZE;
            case AUGUSTUS -> Layout.AUGUSTUS;
            case LATEST -> Layout.LATEST;
            case SKEET, VIBE -> Layout.SKEET;
            default -> Layout.DROPDOWN;
        };
        surface = switch (theme) {
            case XP -> XpTheme.PAPER;
            case WII -> 0xffeff0f2;
            case NOVOLINE -> 0xff1d1d1d;
            case ADJUST -> 0xed121419;
            case AUGUSTUS -> alpha(0x282727, VibeFabric.MODULES.augustusAlpha.number());
            case BREEZE -> alpha(breeze.background, 229);
            case NANO, PHANTOM, METRO, LATEST -> theme.canvas;
            default -> 0xff161616;
        };
        raised = switch (theme) {
            case BREEZE -> breeze.row;
            case AUGUSTUS -> 0xff222222;
            case ADJUST -> 0xff18181c;
            case NANO, PHANTOM, METRO, LATEST -> theme.control;
            case WII -> 0xffffffff;
            default -> 0xff1b1b1e;
        };
        border = switch (theme) {
            case XP -> 0xff7f9db9;
            case WII -> 0xffc3c7cc;
            case AUGUSTUS -> 0xff222222;
            case ADJUST -> 0x66454a57;
            case BREEZE -> breeze.border;
            case LATEST -> 0xff3b3b3b;
            default -> 0xff28272a;
        };
        text = theme == Glass.Theme.WII ? Wii.INK : theme == Glass.Theme.XP ? XpTheme.INK : theme == Glass.Theme.BREEZE ? breeze.text
                : theme == Glass.Theme.AUGUSTUS ? 0xffb9bbbe : 0xfff0f1f5;
        muted = theme == Glass.Theme.WII ? Wii.SOFT : theme == Glass.Theme.XP ? 0xff405582 : theme == Glass.Theme.BREEZE ? breeze.muted : 0xffa4a4ab;
        accent = switch (theme) {
            case AUGUSTUS -> 0xff2992de;
            case BREEZE -> Glass.activeAccent(theme);
            case NOVOLINE -> VisualModules.tint(VibeFabric.MODULES.novolineColor.value());
            case SKEET -> VibeFabric.MODULES.primaryColor.argb();
            case ADJUST -> VisualModules.tint(VibeFabric.MODULES.primaryColor.value());
            case LAVALAMP -> MenuBackdrops.accent();
            case METRO, XP, WII, LATEST -> theme.accent;
            case NANO -> NanoStyle.primary();
            case PHANTOM -> VibeFabric.MODULES.phantomAccent.argb();
            default -> 0xffa2bd68;
        };
    }

    /** Look of the module descriptions. */
    public ModuleHint.Look hint() {
        return hint(theme == Glass.Theme.LAVALAMP ? 0xff101a26 : surface | 0xff000000, text, muted);
    }
    protected final ModuleHint.Look hint(int fill, int title, int body) {
        return new ModuleHint.Look(LegacyMenuFont.SMALL_BOLD, LegacyMenuFont.COMPACT, LegacyMenuFont.TINY, .6f, Math.min(theme.radius, 7),
                fill, accent, border, title, body);
    }

    // What a design can decide about its workspace. The defaults fit a row of panels.

    /** A workspace that replaces the usual one, or null. */
    public ClickView view(ClickGui gui) { return null; }
    /** Fills the window of a design with its own layout. */
    public void build(ClickGui gui) { }
    public int frameWidth() { return 720; }
    public int frameHeight() { return 440; }
    public int frameX(int viewport, int width) { return (viewport - width) / 2; }
    /** Panels fill the screen in rows instead of moving sideways. */
    public boolean grid() { return false; }
    public int firstColumn(int viewport, int content) {
        return theme == Glass.Theme.NOVOLINE ? 75 : theme == Glass.Theme.ADJUST ? Math.max(10, (viewport - content) / 2) : 12;
    }
    public int columnTop(int height) {
        return theme == Glass.Theme.NOVOLINE ? 10 : theme == Glass.Theme.ADJUST ? Math.min(adjustSize(168), Math.max(adjustSize(24), height / 6)) : 8;
    }
    public int columnFooter() { return theme == Glass.Theme.NOVOLINE ? 1 : theme == Glass.Theme.ADJUST ? 3 : 5; }
    public int columnInset() { return 1; }
    public int columnMargin() { return theme == Glass.Theme.ADJUST ? 34 : 43; }
    /** Settings open in a window beside their panel instead of below their module. */
    public boolean settingsWindows() { return false; }
    /** Settings open below their module. */
    public boolean inlineSettings() { return layout == Layout.DROPDOWN || layout == Layout.SKEET; }
    public void addControls(ClickGui gui) { }
    public boolean keySuffix() { return layout == Layout.SKEET; }
    public boolean expandArrows() { return layout == Layout.DROPDOWN; }
    public int settingInset() { return theme == Glass.Theme.NOVOLINE || theme == Glass.Theme.ADJUST ? 0 : 3; }
    public int settingHeight(Option option, int fallback) {
        return theme == Glass.Theme.NOVOLINE ? option.editableText() ? 22 : 15
                : theme == Glass.Theme.ADJUST ? adjustSize(option.numeric() ? 24 : option.editableText() ? 34 : 18) : fallback;
    }
    public int choiceHeight(Option option, int fallback) {
        return switch (theme) {
            case NOVOLINE -> option.multi() ? 17 : 20;
            case SKEET -> 13;
            case ADJUST -> adjustSize(18);
            case LAVALAMP -> 29;
            default -> fallback;
        };
    }
    /** Builds the row of a setting. Returns false for the usual row. */
    public boolean setting(ClickGui gui, Option option, int x, int y, int w, int h, String group) { return false; }
    public boolean separators() { return false; }
    public boolean compactBars() { return theme == Glass.Theme.NOVOLINE; }
    public boolean stackedSettings() { return false; }
    public boolean textSwitches() { return layout == Layout.SKEET; }
    /** Small rounded controls with a separate value box. */
    public boolean pills() { return false; }
    public boolean popupChoices() { return false; }
    public boolean cyclesChoices() { return theme == Glass.Theme.ADJUST || layout == Layout.SKEET; }
    public boolean square() { return layout == Layout.AUGUSTUS; }
    /** Lists as wide as their control, in the game's font. */
    public boolean plainPopups() { return false; }
    public boolean lightPopups() { return false; }
    public int searchInset() { return switch (layout) {
        case LAVALAMP -> 28;
        case BREEZE -> 26;
        case LATEST -> 18;
        default -> 9;
    }; }
    /** Paints the search box. Returns false for the usual one. */
    public boolean searchBox(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) { return false; }
    public void background(GuiGraphicsExtractor g, int width, int height) {
        fill(g, 0, 0, width, height, switch (theme) {
            case NOVOLINE -> 0x78000000;
            case BREEZE -> 0x28000000;
            case LATEST -> 0x30000000;
            case AUGUSTUS -> (VibeFabric.MODULES.augustusAlpha.number() / 2) << 24;
            case SKEET -> 0xd90a0a0d;
            default -> 0x16000000;
        });
    }
    /** Drawn in every world and menu, right above the background. */
    public void backgroundDetail(GuiGraphicsExtractor g, int width, int height) { }
    /** Drawn between the frame and its contents. */
    public void header(GuiGraphicsExtractor g, ClickGui gui) { }
    /** Drawn above the search box and the cards. */
    public void details(GuiGraphicsExtractor g, ClickGui gui) { }
    public boolean card(GuiGraphicsExtractor g, int x, int y, int w, int h) { return false; }
    public boolean scrollThumb(GuiGraphicsExtractor g, int right, int y, int h) { return false; }
    public boolean gauge(GuiGraphicsExtractor g, ClickGui.Gauge gauge, int lower, int upper, int accent) { return false; }

    public int columnWidth(int viewport, int categories) {
        return switch (theme) {
            case NOVOLINE -> 100;
            case ADJUST -> adjustSize(132);
            default -> Math.clamp((viewport - 24 - 12 * (categories - 1)) / categories, 104, 148);
        };
    }

    public int columnGap() { return switch (theme) {
        case ADJUST -> adjustSize(4);
        case NOVOLINE -> 10;
        default -> 12;
    }; }

    public int headerHeight() { return switch (theme) {
        case NOVOLINE -> 15;
        case ADJUST -> adjustSize(22);
        default -> 25;
    }; }

    public int rowHeight() { return switch (theme) {
        case NOVOLINE -> 14;
        case ADJUST -> adjustSize(22);
        default -> 22;
    }; }

    public int columnRadius() { return switch (theme) {
        case NOVOLINE, ADJUST -> 0;
        default -> 4;
    }; }

    public int groupAccent(String group) { return accent; }

    public static int adjustSize(int legacySize) {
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

    public void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int rail) {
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
            case BREEZE -> {
                for (int i = 8; i > 0; i--)
                    Glass.round(g, x - i, y - i, w + 2 * i, h + 2 * i, 22 + i,
                            breeze == dev.vibe.ui.clickgui.BreezePalette.DEFAULT ? 0x06000000 : alpha(breeze.accent, 5));
                Glass.round(g, x, y, w, h, 22, border);
                Glass.round(g, x + 1, y + 1, w - 2, h - 2, 21, surface);
                BreezeArtwork.draw(g, breeze, x + 1, y + 1, w - 2, h - 2, 21, true);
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

    public void column(GuiGraphicsExtractor g, int x, int y, int w, int h, String category) {
        int radius = columnRadius(), tint = groupAccent(category);
        switch (theme) {
            case NOVOLINE -> {
                if (VibeFabric.MODULES.novolineGlow.on()) {
                    for (int i = 5; i >= 1; i--) Glass.round(g, x - i, y - i, w + i * 2, h + i * 2, i, alpha(tint, 13));
                }
                fill(g, x - 1, y, w + 2, h, surface);
            }
            case ADJUST -> {
                fill(g, x, y, w, h, border);
                fill(g, x + 1, y + 1, w - 2, h - 2, surface);
            }
            case LATEST -> {
                for (int i = 4; i > 0; i--) Glass.round(g, x - i, y - i + 1, w + 2 * i, h + 2 * i, 5 + i, 0x12000000);
                Glass.round(g, x, y, w, h, 5, 0xff404040);
                Glass.round(g, x + 1, y + 1, w - 2, h - 2, 4, 0xff292929);
            }
            default -> Glass.round(g, x, y, w, h, radius, surface);
        }
    }

    public static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        fill(g, x, y, w, 1, color);
        fill(g, x, y + h - 1, w, 1, color);
        fill(g, x, y + 1, 1, h - 2, color);
        fill(g, x + w - 1, y + 1, 1, h - 2, color);
    }

    public void button(GuiGraphicsExtractor g, Role role, String label, String detail, int x, int y, int w, int h,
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
        } else if (role == Role.TOGGLE) {
            paintToggle(g, label, x, y, w, h, on, animation, tint, group);
        } else if (role == Role.VALUE && layout == Layout.DROPDOWN) {
            if (theme == Glass.Theme.ADJUST && (on || hot)) fill(g, x, y, w, h, 0x20ffffff);
            settingFont().scroll(g, label, x + 3, y, w - 7, h, text, false);
        } else if (layout == Layout.SKEET && role == Role.TAB) {
            fill(g, x, y, w, h, on ? 0xff161616 : hot ? 0xff131315 : 0);
            skeetIcon(g, label, group, x, y, w, h, on);
        } else {
            int fill = switch (layout) {
                case BREEZE -> on ? tint : hot ? breeze.raised : raised;
                case AUGUSTUS -> on ? 0xff353535 : hot ? 0xff2d2d2d : raised;
                case SKEET -> on ? 0xff262626 : hot ? 0xff202020 : 0xff161616;
                default -> on ? mix(surface, tint, .5f) : hot ? 0xff303039 : raised;
            };
            Glass.round(g, x, y, w, h, layout == Layout.BREEZE ? 7 : layout == Layout.AUGUSTUS ? 3 : 0, fill);
            if (on && (role == Role.TAB || role == Role.MODULE) && layout != Layout.BREEZE && layout != Layout.SKEET) fill(g, x, y + h - 1, w, 1, tint);
            if (role == Role.MODULE) left(g, face, label, x + 6, y, w - 15, h, color);
            else centered(g, face, label, x, y, w, h, color);
        }
    }

    protected void paintToggle(GuiGraphicsExtractor g, String label, int x, int y, int w, int h, boolean on, float animation, int tint, String group) {
        if (layout == Layout.BREEZE) toggle(g, x, y, w, h, animation, tint);
        else if (theme == Glass.Theme.NOVOLINE) checkbox(g, x, y, Math.min(h, w), on, group);
        else if (layout == Layout.SKEET) nativeText(g, label, x, y, w, h, on ? legacyAccent(0) : 0xff667995);
        else if (theme == Glass.Theme.ADJUST) left(g, adjustFont(false), on ? "Yes" : "No", x, y, w, h, on ? text : muted);
        else {
            fill(g, x, y, w, h, border);
            fill(g, x + 1, y + 1, w - 2, h - 2, on ? tint : raised);
        }
    }

    protected void columnHeader(GuiGraphicsExtractor g, String title, String detail, int x, int y, int w, int h, int tint, String group) {
        if (theme == Glass.Theme.ADJUST) {
            gradient(g, x, y, w, h, mix(tint, -1, .22f), mix(VibeFabric.MODULES.secondaryColor.argb(), 0xff000000, .23f));
            centered(g, adjustFont(true), title, x, y, w, h, text);
            return;
        }
        int radius = detail.equals("+") ? 0 : columnRadius();
        g.enableScissor(x, y, x + w, y + h);
        Glass.round(g, x, y, w, h + radius, columnRadius(), theme == Glass.Theme.NOVOLINE ? 0xff1d1d1d : 0xf7111113);
        g.disableScissor();
        if (theme != Glass.Theme.NOVOLINE) {
            centered(g, BOLD, title, x, y, w, h, text);
            return;
        }
        if (symbol(group) != null) drawSymbol(g, group, x + w - 15, y + (h - 12) / 2, 12, text);
        else {
            String icon = switch (group) {
                case "Combat" -> "D";
                case "Movement" -> "A";
                case "Visual" -> "C";
                case "World" -> "B";
                case "Meme" -> "F";
                default -> "G";
            };
            centered(g, NOVO_ICONS, icon, x + w - 16, y, 14, h, text);
        }
        left(g, NOVO_HEADER, title, x + 4, y, w - 21, h, text);
    }

    protected void columnRow(GuiGraphicsExtractor g, String label, String detail, int x, int y, int w, int h,
                             float enabled, boolean hot, int tint) {
        if (theme == Glass.Theme.NOVOLINE) {
            fill(g, x, y, w, h, mix(hot ? 0xff1d1d1d : 0xff282828, tint, enabled));
            int side = detail.isEmpty() ? 6 : 16;
            NOVO.scroll(g, label, x + side, y, w - side * 2, h, text, true);
            rowArrow(g, detail, x, y, w, h);
            return;
        }
        if (hot) fill(g, x, y, w, h, 0x20ffffff);
        boolean adjust = theme == Glass.Theme.ADJUST;
        int right = adjust && hot ? adjustSize(42) : detail.isEmpty() ? 5 : 17;
        (adjust ? adjustFont(false) : SMALL).scroll(g, label, x + 5, y, w - 5 - right, h, mix(muted, text, enabled), false);
        if (!adjust || hot || detail.equals("⌃")) rowArrow(g, detail, x, y, w, h);
    }

    /** The arrow of a module whose settings can open below it. */
    protected final void rowArrow(GuiGraphicsExtractor g, String detail, int x, int y, int w, int h) {
        if (detail.equals("⌄") || detail.equals("⌃")) chevron(g, x + w - 12, y + h / 2f, detail.equals("⌃"), muted);
    }

    public LegacyMenuFont settingFont() {
        return switch (theme) {
            case XP -> XpTheme.TEXT;
            case NOVOLINE -> NOVO;
            case ADJUST -> adjustFont(false);
            case AUGUSTUS -> AUGUSTUS;
            case LATEST -> LATEST;
            default -> layout == Layout.DROPDOWN ? SMALL : COMPACT;
        };
    }

    public void settingBlock(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        fill(g, x, y, w, h, theme == Glass.Theme.NOVOLINE ? 0xff282828 : 0xe918181c);
    }

    public void checkbox(GuiGraphicsExtractor g, int x, int y, int size, boolean on, String group) {
        fill(g, x, y, size, size, theme == Glass.Theme.NOVOLINE ? 0x32000000 : 0xff434343);
        if (theme != Glass.Theme.NOVOLINE) fill(g, x + 1, y + 1, size - 2, size - 2, 0xff232323);
        if (on) check(g, x + 2, y + 2, size - 4, groupAccent(group));
    }

    public static int legacyAccent(float offset) {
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

    public static void chevron(GuiGraphicsExtractor g, int x, float y, boolean up, int color) {
        int offset = up ? -2 : 2;
        y -= offset / 2f;
        HudPrimitives.line(g, x, y, x + 3, y + offset, 1, color);
        HudPrimitives.line(g, x + 3, y + offset, x + 6, y, 1, color);
    }

    private static void check(GuiGraphicsExtractor g, int x, int y, int size, int color) {
        HudPrimitives.line(g, x, y + size * .5f, x + size * .33f, y + size * .8f, 1.2f, color);
        HudPrimitives.line(g, x + size * .33f, y + size * .8f, x + size, y + size * .12f, 1.2f, color);
    }

    public static void nativeText(GuiGraphicsExtractor g, String value, int x, int y, int w, int h, int color) {
        if (w <= 1 || value.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        g.text(font, font.plainSubstrByWidth(value, w), x, y + Glass.capTop(h), color, true);
    }

    public void toggle(GuiGraphicsExtractor g, int x, int y, int w, int h, float progress, int tint) {
        if (w < h + 2) w = h + 2;
        if (layout == Layout.LAVALAMP) {
            lavaCapsule(g, x, y, w, h, progress, tint);
            int diameter = Math.min(14, h - 6), end = Math.min(10, h / 2);
            int center = x + end + Math.round((w - end * 2) * progress);
            lavaHalo(g, center - diameter / 2, y + (h - diameter) / 2, diameter, diameter, diameter / 2, tint, progress);
            Glass.round(g, center - diameter / 2, y + (h - diameter) / 2, diameter, diameter, diameter / 2, text);
            return;
        }
        Glass.round(g, x, y, w, h, h / 2, mix(0xff22252f, tint, .65f * progress));
        int size = h - 4;
        Glass.round(g, x + 2 + Math.round((w - h) * progress), y + 2, size, size, size / 2,
                mix(0xff8e99a7, 0xfff0f6ff, progress));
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

    public static void lavaHalo(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color, float amount) {
        if (amount <= .005f) return;
        for (int i = 6; i > 0; i--)
            Glass.round(g, x - i, y - i, w + i * 2, h + i * 2, radius + i,
                    alpha(color, Math.round(amount * (7 - i) * 4)));
    }

    public static void neverIcon(GuiGraphicsExtractor g, String name, float cx, float cy, int size, int color) {
        SharpIcons.centered(g, "neverlose", name, cx, cy, size, color);
    }

    public static void plainText(GuiGraphicsExtractor g, String value, int x, int y, int w, int h, int color) {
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
    public static String symbol(String category) {
        return switch (category) {
            case "SMP" -> "smp";
            case "Crystal PVP" -> "crystal";
            default -> null;
        };
    }

    /** The end crystal stays white in every theme and state. */
    public static int symbolTint(String symbol, int color) { return "crystal".equals(symbol) ? 0xffffffff : color; }

    public static void drawSymbol(GuiGraphicsExtractor g, String category, int x, int y, int size, int color) {
        String symbol = symbol(category);
        if (size > 0) SvgIconTextures.draw(g, "codex", symbol, x, y, size, symbolTint(symbol, color));
    }

    public static void spectrum(GuiGraphicsExtractor g, int left, int y, int right, int h) {
        gradient(g, left, y, right - left, h, 0xff62bdd3, 0xffbf79ac);
        gradient(g, (left + right) / 2, y, right - (left + right) / 2, h, 0xffbf79ac, 0xffb6cf6d);
    }

    public static void gradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int first, int last) {
        if (w <= 0 || h <= 0) return;
        var pose = g.pose();
        pose.pushMatrix().translate(x + w, y).rotate((float)(Math.PI / 2));
        g.fillGradient(0, 0, h, w, last, first);
        pose.popMatrix();
    }

    public static void fill(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (w > 0 && h > 0 && color >>> 24 != 0) g.fill(x, y, x + w, y + h, color);
    }

    public static void centered(GuiGraphicsExtractor g, LegacyMenuFont font, String label, int x, int y, int w, int h, int color) {
        if (w > 3 && !label.isEmpty()) font.centered(g, font.fit(label, w - 3), x, y, w, h, color);
    }

    public static void left(GuiGraphicsExtractor g, LegacyMenuFont font, String label, int x, int y, int w, int h, int color) {
        if (w <= 1 || label.isEmpty()) return;
        font.aligned(g, font.fit(label, w), x, y + h / 2f, color);
    }

    public static int alpha(int c, int a) { return c & 0x00ffffff | a << 24; }

    public static int mix(int a, int b, float t) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8)
            result |= Math.round((a >>> shift & 255) * (1 - t) + (b >>> shift & 255) * t) << shift;
        return result;
    }
}
