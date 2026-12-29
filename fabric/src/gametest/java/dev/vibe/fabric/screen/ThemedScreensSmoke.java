package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.ui.menu.MenuTheme;
import dev.vibe.ui.menu.FabricMenuThemes;
import java.time.LocalDate;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.User;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;

/** Minecraft's own menu screens, the loading animation, the snow and the Escape menu. */
public final class ThemedScreensSmoke {
    private ThemedScreensSmoke() { }

    public static void verify(ClientGameTestContext context) {
        check(MenuSnow.season(LocalDate.of(2026, 12, 1)) && MenuSnow.season(LocalDate.of(2026, 12, 31))
                && MenuSnow.season(LocalDate.of(2027, 1, 15)), "It does not snow in winter");
        check(!MenuSnow.season(LocalDate.of(2026, 11, 30)) && !MenuSnow.season(LocalDate.of(2027, 1, 16))
                && !MenuSnow.season(LocalDate.of(2027, 7, 1)), "It snows out of season");
        context.runOnClient(c -> c.getWindow().setWindowed(1280, 720));
        context.waitFor(c -> c.getWindow().getWidth() >= 1280, 100);
        scale(context, 2);
        account(context);
        for (String look : List.of("Lavalamp", "Windows 8", "Wii", "Windows XP", "Skeet", "Minimalistic")) {
            context.runOnClient(c -> use(look));
            String id = look.toLowerCase(java.util.Locale.ROOT).replace(' ', '-');
            context.runOnClient(c -> c.gui.setScreen(new VibeHome()));
            shot(context, id + "-home");
            var data = new ServerData("Example", "play.example.net", ServerData.Type.OTHER);
            show(context, () -> new DirectJoinServerScreen(new VibeHome(), ignored -> { }, data), id + "-direct", true);
            show(context, () -> new ManageServerScreen(new VibeHome(), Component.translatable("manageServer.add.title"), ignored -> { }, data), id + "-add", true);
            show(context, () -> new ConfirmScreen(ignored -> { }, Component.literal("Delete this server?"),
                    Component.literal("Example will be lost forever! (A long time!)")), id + "-confirm", false);
            show(context, () -> new GenericMessageScreen(Component.translatable("menu.savingLevel")), id + "-saving", false);
            show(context, () -> new LevelLoadingScreen(new LevelLoadTracker(), LevelLoadingScreen.Reason.OTHER), id + "-loading", false);
            show(context, () -> new Preview(), id + "-loading-half", false);
            if (look.equals("Lavalamp") || look.equals("Wii"))
                show(context, () -> new OptionsScreen(new VibeHome(), net.minecraft.client.Minecraft.getInstance().options), id + "-options", false);
        }
        context.runOnClient(c -> {
            use("Lavalamp");
            VibeFabric.MODULES.menuAppearance.set("Light");
        });
        show(context, () -> new DirectJoinServerScreen(new VibeHome(), ignored -> { }, new ServerData("", "", ServerData.Type.OTHER)), "light-direct", true);
        show(context, () -> new ConfirmScreen(ignored -> { }, Component.literal("Delete this server?"), Component.literal("Example will be lost forever!")), "light-confirm", false);
        show(context, () -> new Preview(), "light-loading-half", false);
        context.runOnClient(c -> VibeFabric.MODULES.menuAppearance.set("Dark"));
        scale(context, 4);
        show(context, () -> new ManageServerScreen(new VibeHome(), Component.translatable("manageServer.add.title"), ignored -> { },
                new ServerData("", "", ServerData.Type.OTHER)), "small-add", true);
        scale(context, 2);

        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 300);
            context.waitTicks(60);
            for (String look : List.of("Lavalamp", "Wii")) {
                context.runOnClient(c -> {
                    use(look);
                    c.gui.setScreen(new LevelLoadingScreen(new LevelLoadTracker(), LevelLoadingScreen.Reason.OTHER));
                });
                shot(context, look + "-in-world-loading");
                context.runOnClient(c -> c.gui.setScreen(null));
                context.waitTick();
                context.runOnClient(c -> opened(.42));
                context.takeScreenshot("screens-" + look + "-opening");
                context.waitTicks(25);
                context.takeScreenshot("screens-" + look + "-opened");
                context.runOnClient(c -> check(opened() == 0, "The opening did not end"));
            }
            context.runOnClient(c -> use("Lavalamp"));
            for (int scale : new int[] {1, 2, 3, 4}) {
                scale(context, scale);
                context.runOnClient(c -> c.gui.setScreen(new PauseScreen(true)));
                context.waitTicks(4);
                context.runOnClient(c -> {
                    var screen = c.gui.screen();
                    int[] bounds = {screen.height, 0};
                    screen.children().stream().filter(net.minecraft.client.gui.components.AbstractButton.class::isInstance)
                            .map(AbstractWidget.class::cast).filter(button -> !(button instanceof Glass.Control) && button.isVisible()
                                    && Math.abs(button.getX() + button.getWidth() / 2 - screen.width / 2) < 110)
                            .forEach(button -> {
                                bounds[0] = Math.min(bounds[0], button.getY() - 32);
                                bounds[1] = Math.max(bounds[1], button.getBottom() + 14);
                            });
                    int off = bounds[0] + bounds[1] - screen.height;
                    VibeFabric.LOGGER.info("Probe pause scale {} window {} card {}..{} off by {}", scale, screen.height, bounds[0], bounds[1], off);
                    check(Math.abs(off) <= 2, "The Escape menu is " + off / 2 + " above or below the middle at scale " + scale);
                });
                context.takeScreenshot("screens-pause-" + scale);
                context.runOnClient(c -> c.gui.setScreen(null));
            }
            scale(context, 2);
        }
        context.waitTicks(10);
        VibeFabric.LOGGER.info("Probe themed screens passed");
    }

    /** The name in the server browser follows a change in the Alt Manager without a visit to the main menu. */
    private static void account(ClientGameTestContext context) {
        User before = context.computeOnClient(c -> c.getUser());
        var browser = context.computeOnClient(c -> {
            var screen = new VibeMultiplayer(new VibeHome());
            c.gui.setScreen(screen);
            return screen;
        });
        context.waitTicks(3);
        context.runOnClient(c -> {
            check(names(c.gui.screen()).contains(before.getName()), "The account is missing from the server browser");
            c.gui.setScreen(new AccountsScreen(browser));
            user(new User("OtherAccount", java.util.UUID.randomUUID(), "", java.util.Optional.empty(), java.util.Optional.empty()));
            c.gui.setScreen(browser);
        });
        context.waitTicks(3);
        context.runOnClient(c -> check(names(c.gui.screen()).contains("OtherAccount"), "The server browser kept the old account"));
        context.takeScreenshot("screens-account-changed");
        context.runOnClient(c -> user(before));
    }

    private static List<String> names(Screen screen) {
        return screen.children().stream().filter(AbstractWidget.class::isInstance)
                .map(child -> child instanceof Glass.Control control ? title(control) : ((AbstractWidget)child).getMessage().getString()).toList();
    }

    private static String title(Glass.Control control) {
        try {
            var field = Glass.Control.class.getDeclaredField("title");
            field.setAccessible(true);
            var value = (String)field.get(control);
            return value == null ? control.getMessage().getString() : value;
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void user(User user) {
        try {
            for (var field : net.minecraft.client.Minecraft.class.getDeclaredFields()) if (field.getType() == User.class) {
                field.setAccessible(true);
                field.set(net.minecraft.client.Minecraft.getInstance(), user);
            }
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void show(ClientGameTestContext context, java.util.function.Supplier<Screen> create, String name, boolean form) {
        Screen screen = context.computeOnClient(c -> {
            var made = create.get();
            c.gui.setScreen(made);
            return made;
        });
        context.waitTicks(5);
        context.runOnClient(c -> {
            var shown = c.gui.screen();
            check(shown == screen, name + " did not stay open");
            for (var child : shown.children()) if (child instanceof AbstractWidget widget && widget.isVisible())
                check(widget.getX() >= 0 && widget.getY() >= 0 && widget.getRight() <= shown.width && widget.getBottom() <= shown.height,
                        name + " has a control outside the screen");
            if (form) {
                var fields = shown.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
                check(!fields.isEmpty() && fields.stream().allMatch(field -> Math.abs(field.getX() + field.getWidth() / 2 - shown.width / 2) <= 1),
                        name + " is not centred");
            }
        });
        shot(context, name);
    }

    private static void use(String look) {
        MenuTheme theme = look.equals("Lavalamp") ? null : MenuTheme.builtin(look);
        try {
            if (theme == null) FabricMenuThemes.activate(FabricMenuThemes.automatic("liquid-lava.frag"));
            else FabricMenuThemes.activate(theme);
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }

    private static void scale(ClientGameTestContext context, int scale) {
        context.runOnClient(c -> {
            c.options.guiScale().set(scale);
            c.resizeGui();
        });
        context.waitTicks(2);
    }

    private static long opened() {
        try {
            var field = LoadingView.class.getDeclaredField("opened");
            field.setAccessible(true);
            return field.getLong(null);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void opened(double seconds) {
        try {
            var field = LoadingView.class.getDeclaredField("opened");
            field.setAccessible(true);
            check(field.getLong(null) != 0, "The world opens without an animation");
            field.setLong(null, System.nanoTime() - (long)(seconds * 1e9));
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void shot(ClientGameTestContext context, String name) {
        context.waitTicks(20);
        context.takeScreenshot("screens-" + name);
    }

    private static void check(boolean passed, String message) { if (!passed) throw new AssertionError(message); }

    /** A half finished load, which passes too quickly in a real one. */
    private static final class Preview extends Screen {
        Preview() { super(Component.literal("Loading")); }
        @Override public void extractBackground(net.minecraft.client.gui.GuiGraphicsExtractor graphics) { MenuBackdrops.draw(graphics); }
        @Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor graphics) {
            LoadingView.draw(graphics, width, height, "Loading world", "Winter survival", .57f, false);
        }
    }
}
