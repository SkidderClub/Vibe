package dev.vibe.launcher.ui;

import dev.vibe.launcher.Check;
import dev.vibe.launcher.app.LauncherController;
import dev.vibe.launcher.core.AppLog;
import dev.vibe.launcher.core.AppPaths;
import dev.vibe.launcher.core.I18n;
import dev.vibe.launcher.core.Settings;
import dev.vibe.launcher.game.BundledMods;
import dev.vibe.launcher.game.LaunchMode;
import dev.vibe.launcher.game.PublishedExtension;
import dev.vibe.launcher.game.Theme;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/** Headless page rendering plus a real switch -> controller -> persisted choice check. */
public final class ExtensionUiTests {
    private ExtensionUiTests() { }

    public static void run(Check check, Path temp) {
        check.test("extension page renders at both window sizes and persists its switch", () -> {
            String previousHome = System.getProperty("vibe.launcher.home");
            System.setProperty("vibe.launcher.home", temp.resolve("ui-profile").toString());
            AppPaths paths;
            try { paths = AppPaths.detect(); }
            finally {
                if (previousHome == null) System.clearProperty("vibe.launcher.home");
                else System.setProperty("vibe.launcher.home", previousHome);
            }
            AppLog log = new AppLog(paths.logs());
            LauncherController controller = new LauncherController(paths, new Settings(paths.settingsFile(), log), log);
            try {
                Path output = Paths.get(System.getProperty("vibe.launcher.renderDir", "build/launcher-extension-ui"));
                Files.createDirectories(output);
                final ExtensionsPage[] page = new ExtensionsPage[1];
                SwingUtilities.invokeAndWait(() -> {
                    I18n.init("en", ""); Anim.enabled = false; Style.setTheme(Theme.LAVENDER);
                    page[0] = new ExtensionsPage(controller);
                    List<Toggle> switches = new ArrayList<Toggle>();
                    collect(page[0], Toggle.class, switches);
                    Check.equal(PublishedExtension.values().length, switches.size());
                    for (PublishedExtension extension : PublishedExtension.values())
                        Check.equal(extension.standard, switches.get(extension.ordinal()).isOn());
                    List<FlatButton> buttons = new ArrayList<FlatButton>();
                    collect(page[0], FlatButton.class, buttons);
                    Check.isTrue(buttons.stream().anyMatch(button -> "Add JAR".equals(button.getText())), "generic Add JAR button is present");
                    Check.equal("gambling", controller.extensions().get(0).id);
                    render(controller, page[0], 1240, 780, output.resolve("extensions-wide.png"));
                    render(controller, page[0], 940, 600, output.resolve("extensions-compact.png"));
                });
                CountDownLatch changed = new CountDownLatch(1);
                controller.addListener(event -> { if (event == LauncherController.Event.MODS) changed.countDown(); });
                SwingUtilities.invokeAndWait(() -> {
                    List<Toggle> switches = new ArrayList<Toggle>(); collect(page[0], Toggle.class, switches);
                    Toggle grim = switches.get(PublishedExtension.LOCAL_GRIM.ordinal());
                    grim.dispatchEvent(new MouseEvent(grim, MouseEvent.MOUSE_CLICKED,
                            System.currentTimeMillis(), 0, 10, 10, 1, false));
                });
                Check.isTrue(changed.await(5, TimeUnit.SECONDS), "controller applied the switch");
                Check.isTrue(controller.extensions().get(PublishedExtension.LOCAL_GRIM.ordinal()).enabled, "LocalGrim starts with the next launch");
                SwingUtilities.invokeAndWait(() -> {
                    render(controller, page[0], 1240, 780, output.resolve("extensions-enabled.png"));
                    I18n.init("de", "");
                    render(controller, new ExtensionsPage(controller), 940, 600, output.resolve("extensions-german.png"));
                    I18n.init("en", "");
                    controller.setMode(LaunchMode.VIBE);
                    List<Toggle> switches = new ArrayList<Toggle>(); collect(new ExtensionsPage(controller), Toggle.class, switches);
                    Check.equal(2, switches.size());
                    Check.isTrue(switches.get(0).isOn() && !switches.get(1).isOn(), "Legacy keeps its own choices, Cosmetica on and example off");
                });
            } finally { controller.shutdown(); }
        });
    }

    /** The pages that show the changelog, with the copy packed into the launcher. */
    public static void changelog(Check check, Path temp) {
        check.test("changelog page shows every change and home links to it", () -> {
            String previousHome = System.getProperty("vibe.launcher.home");
            System.setProperty("vibe.launcher.home", temp.resolve("changelog-profile").toString());
            AppPaths paths;
            try { paths = AppPaths.detect(); }
            finally {
                if (previousHome == null) System.clearProperty("vibe.launcher.home");
                else System.setProperty("vibe.launcher.home", previousHome);
            }
            AppLog log = new AppLog(paths.logs());
            LauncherController controller = new LauncherController(paths, new Settings(paths.settingsFile(), log), log);
            try {
                Path output = Paths.get(System.getProperty("vibe.launcher.renderDir", "build/launcher-extension-ui"));
                Files.createDirectories(output);
                SwingUtilities.invokeAndWait(() -> {
                    I18n.init("en", ""); Anim.enabled = false; Style.setTheme(Theme.LAVENDER);
                    int expected = 0;
                    for (dev.vibe.launcher.versions.Changelog.Entry entry : controller.history())
                        for (dev.vibe.launcher.install.ChangelogSection group : entry.groups) expected += group.entries.size();
                    ChangelogPage page = new ChangelogPage(controller);
                    List<Bullet> bullets = new ArrayList<Bullet>();
                    collect(page, Bullet.class, bullets);
                    Check.equal(expected, bullets.size());
                    render(controller, page, Page.CHANGELOG, 1240, 780, output.resolve("changelog-wide.png"));
                    List<javax.swing.JScrollPane> panes = new ArrayList<javax.swing.JScrollPane>();
                    collect(page, javax.swing.JScrollPane.class, panes);
                    panes.get(0).getViewport().setViewPosition(new java.awt.Point(0, 5200));
                    render(controller, page, Page.CHANGELOG, 1240, 780, output.resolve("changelog-scrolled.png"));
                    render(controller, new ChangelogPage(controller), Page.CHANGELOG, 940, 600, output.resolve("changelog-compact.png"));
                    boolean[] opened = {false};
                    HomePage home = new HomePage(controller, () -> opened[0] = true);
                    render(controller, home, Page.HOME, 1240, 780, output.resolve("home-wide.png"));
                    List<FlatButton> buttons = new ArrayList<FlatButton>();
                    collect(home, FlatButton.class, buttons);
                    for (FlatButton button : buttons) if ("Full changelog".equals(button.getText())) button.click();
                    Check.isTrue(opened[0], "the button opens the changelog page");
                    I18n.init("de", "");
                    home = new HomePage(controller, () -> { });
                    home.setCompact(true);
                    Check.equal(LaunchMode.VIBE_26_4, controller.mode());
                    render(controller, home, Page.HOME, 940, 600, output.resolve("home-german.png"));
                    render(controller, new ModsPage(controller), Page.MODS, 940, 600, output.resolve("mods-german.png"));
                    I18n.init("en", "");
                    ModsPage mods = new ModsPage(controller);
                    List<Toggle> switches = new ArrayList<Toggle>();
                    collect(mods, Toggle.class, switches);
                    Check.equal(BundledMods.Mod.values().length, switches.size());
                    for (Toggle mod : switches) Check.isTrue(mod.isOn(), "every included mod starts switched on");
                    render(controller, mods, Page.MODS, 1240, 780, output.resolve("mods-wide.png"));
                    render(controller, new SettingsPage(controller), Page.SETTINGS, 1240, 780, output.resolve("settings-wide.png"));
                    controller.setMode(LaunchMode.VIBE);
                    render(controller, new HomePage(controller, () -> { }), Page.HOME, 1240, 780, output.resolve("home-legacy.png"));
                    render(controller, new ModsPage(controller), Page.MODS, 1240, 780, output.resolve("mods-legacy.png"));
                });
            } finally { controller.shutdown(); }
        });
    }

    private static <T> void collect(Container root, Class<T> type, List<T> result) {
        for (Component child : root.getComponents()) {
            if (type.isInstance(child)) result.add(type.cast(child));
            if (child instanceof Container) collect((Container) child, type, result);
        }
    }

    private static void layout(Container root) {
        root.doLayout();
        for (Component child : root.getComponents()) if (child instanceof Container) layout((Container) child);
    }

    private static void render(LauncherController controller, ExtensionsPage page, int width, int height, Path file) {
        render(controller, page, Page.EXTENSIONS, width, height, file);
    }

    private static void render(LauncherController controller, JPanel page, Page selected, int width, int height, Path file) {
        JPanel shell = new JPanel(new BorderLayout()); shell.setBackground(Style.background());
        Sidebar sidebar = new Sidebar(controller, ignored -> { }); sidebar.setCompact(width < 1100); sidebar.select(selected);
        shell.add(sidebar, BorderLayout.WEST); shell.add(page, BorderLayout.CENTER);
        shell.setSize(width, height); layout(shell); layout(shell);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try { shell.printAll(graphics); }
        finally { graphics.dispose(); }
        try { ImageIO.write(image, "png", file.toFile()); }
        catch (java.io.IOException error) { throw new RuntimeException(error); }
    }
}
