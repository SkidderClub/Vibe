package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.SettingWidget;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.entity.monster.zombie.Husk;

/** Killaura's Custom rotations and Advanced cooldown against a mob, and their graphs in every ClickGUI theme. */
public final class AuraRotationsSmoke {
    private AuraRotationsSmoke() { }

    public static void verify(ClientGameTestContext context, boolean menusOnly) {
        var modules = VibeFabric.MODULES;
        var aura = modules.combat.killAura;
        context.runOnClient(c -> c.getWindow().setWindowed(1760, 960));
        context.waitFor(c -> c.getWindow().getWidth() >= 1600, 100);
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 300);
            server.runCommand("time set day");
            server.runCommand("gamemode survival @a");
            server.runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
            server.runCommand("tp @a 30.5 -60 30.5 0 0");
            server.runCommand("summon husk 28.3 -60 30.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Health:1000f,attributes:[{id:\"max_health\",base:1000}]}");
            context.waitFor(c -> c.player.getX() > 30 && husk(c) != null, 200);
            context.runOnClient(c -> {
                modules.targets.mobs.set("On");
                aura.rotationMode.set("Custom");
            });
            if (!menusOnly) for (String clicking : List.of("Normal", "Cooldown")) for (String lock : List.of("Off", "On")) {
                server.runCommand("tp @a 30.5 -60 30.5 0 0");
                context.waitTicks(25);
                float before = health(server);
                context.runOnClient(c -> {
                    aura.clickingMode.set(clicking);
                    aura.cooldownStyle.set("Advanced");
                    aura.lockView.set(lock);
                    aura.module.enabled().set("On");
                });
                server.waitFor(s -> health(s) < before, 160);
                context.runOnClient(c -> {
                    boolean turned = Math.abs(c.player.getYRot()) > 10;
                    if (turned != lock.equals("On")) throw new AssertionError("Lockview did not control the camera");
                    float yaw = MoveFix.angles(c.player).yaw();
                    if (lock.equals("On")) {
                        // The camera covers the way of a tick in every frame instead of jumping.
                        float from = aura.viewYaw(yaw, 0), half = aura.viewYaw(yaw, .5f), to = aura.viewYaw(yaw, 1);
                        if (to != yaw || Math.abs(half - (from + to) / 2) > .01) throw new AssertionError("Lock View moved from " + from + " over " + half + " to " + to);
                        VibeFabric.LOGGER.info("Lock View camera {} to {}", from, to);
                    }
                    if (Math.abs(yaw - 90) > 25) throw new AssertionError("Custom rotations looked at " + yaw);
                    aura.module.enabled().set("Off");
                    aura.hand.returnSpeed.set("15");
                    aura.clear();
                });
                if (lock.equals("Off")) {
                    context.waitTicks(1);
                    context.runOnClient(c -> {
                        if (Math.abs(MoveFix.angles(c.player).yaw()) < 20) throw new AssertionError("Return Speed was ignored");
                    });
                    context.waitFor(c -> Math.abs(MoveFix.angles(c.player).yaw()) < 1, 80);
                }
                VibeFabric.LOGGER.info("Custom rotations hit with {}, Lock View {}", clicking, lock);
            }

            if (!menusOnly) critical(context, server);
            context.runOnClient(c -> {
                aura.critical.reset();
                for (var option : aura.hand.options)
                    if (option.widget() instanceof dev.vibe.fabric.screen.SettingHeading heading && !heading.open()) heading.press(null, 0, 0);
            });
            for (String theme : modules.theme.choices()) menu(context, theme);
        }
    }

    private static void critical(ClientGameTestContext context, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server) {
        var aura = VibeFabric.MODULES.combat.killAura;
        // A sword critical is 1.5 times the full damage, and sprinting would prevent it.
        context.waitTicks(25);
        float before = health(server);
        context.runOnClient(c -> {
            aura.lockView.set("Off");
            aura.critical.set("Always");
            aura.module.enabled().set("On");
        });
        context.waitTicks(40);
        if (health(server) < before) throw new AssertionError("Wait For Critical attacked from the ground");
        context.getInput().holdKey(o -> o.keyJump);
        context.runOnClient(c -> c.player.setSprinting(true));
        try { server.waitFor(s -> health(s) < before, 160); }
        finally { context.getInput().releaseKey(o -> o.keyJump); }
        float damage = before - health(server);
        context.runOnClient(c -> { aura.module.enabled().set("Off"); aura.clear(); });
        if (damage < 8) throw new AssertionError("Expected a critical, got " + damage);
        VibeFabric.LOGGER.info("Killaura waited for a critical of {}", damage);
    }

    private static void menu(ClientGameTestContext context, String theme) {
        var aura = VibeFabric.MODULES.combat.killAura;
        String file = "aura-" + theme.toLowerCase(Locale.ROOT).replace(' ', '-');
        context.runOnClient(c -> {
            VibeFabric.MODULES.theme.set(theme);
            c.gui.setScreen(new ClickGui(null));
        });
        context.waitTicks(2);
        context.runOnClient(c -> c.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                .findFirst().ifPresent(search -> search.setValue("Kill Aura")));
        context.waitTicks(2);
        boolean left = List.of("Codex", "Augustus Latest", "Lavalamp", "Windows XP").contains(theme);
        boolean opened = false;
        for (int attempt = 0; attempt < 30 && !opened; attempt++) {
            opened = context.computeOnClient(c -> {
                if (press(c, aura.module.name(), left ? 1 : 3) || press(c, aura.module.legacyName(), left ? 1 : 3)) return true;
                // Without a search the list is scrolled until the module is there.
                for (var child : List.copyOf(c.gui.screen().children()))
                    if (child instanceof AbstractButton item && item.getMessage().getString().equalsIgnoreCase("Combat")) {
                        SPOT[0] = item.getX() + 20;
                        SPOT[1] = item.getY() + item.getHeight() + 30;
                    }
                for (var child : List.copyOf(c.gui.screen().children()))
                    if (child instanceof AbstractButton item && item.getMessage().getString().equals("Keep Sprint")) {
                        SPOT[0] = item.getX() + 20;
                        SPOT[1] = item.getY() + 5;
                    }
                c.gui.screen().mouseScrolled(SPOT[0], SPOT[1], 0, -1);
                return false;
            });
            if (!opened) context.waitTicks(1);
        }
        if (!opened) {
            VibeFabric.LOGGER.warn("Killaura was not found in {}", theme);
            context.takeScreenshot(file + "-0");
            return;
        }
        boolean used = false;
        for (int page = 0; page < 6; page++) {
            context.waitTicks(2);
            context.takeScreenshot(file + "-" + page);
            if (!used && List.of("Wurst", "Skeet", "Windows 8", "N an o", "Codex").contains(theme)) used = use(context, file);
            context.runOnClient(c -> {
                var spot = spot(c, "Return Speed", true);
                for (int i = 0; i < 4; i++) c.gui.screen().mouseScrolled(spot[0], spot[1], 0, -1);
            });
        }
    }

    /** Drags a point of the radar and rests on a setting that explains itself. */
    private static boolean use(ClientGameTestContext context, String file) {
        var hand = VibeFabric.MODULES.combat.killAura.hand;
        if (context.computeOnClient(c -> frame(c) == null)) return false;
        context.runOnClient(c -> {
            var f = frame(c);
            double before = hand.best.decimal(), r = Math.max(12, Math.min(f.h() / 2f - 16, f.w() / 2f - 24));
            double x = f.x() + f.w() / 2f, y = f.y() + f.h() / 2f - .5f;
            var gui = c.gui.screen();
            gui.mouseClicked(mouse(x, y - r * before / 100), false);
            gui.mouseDragged(mouse(x, y - r * .3), 0, 1);
            gui.mouseReleased(mouse(x, y - r * .3));
            if (Math.abs(hand.best.decimal() - 30) > 1) throw new AssertionError("The radar did not follow the mouse: " + hand.best.value());
            hand.best.reset();
            VibeFabric.LOGGER.info("Dragged the radar in {}", file);
        });
        var spot = context.computeOnClient(c -> {
            var at = spot(c, "Nearest Vec", false);
            double scale = c.getWindow().getGuiScale();
            return at == null ? null : new double[]{at[0] * scale, at[1] * scale};
        });
        if (spot == null) return true;
        context.getInput().setCursorPos(spot[0], spot[1]);
        context.waitTicks(12);
        context.takeScreenshot(file + "-hint");
        context.getInput().setCursorPos(1, 1);
        return true;
    }

    private static MouseButtonEvent mouse(double x, double y) { return new MouseButtonEvent(x, y, new MouseButtonInfo(1, 0)); }

    private static Object read(Object from, String name) {
        try {
            for (Class<?> type = from.getClass(); type != null; type = type.getSuperclass()) for (var field : type.getDeclaredFields())
                if (field.getName().equals(name)) {
                    field.setAccessible(true);
                    return field.get(from);
                }
            return null;
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static List<Object> layers(Minecraft c) {
        var layers = new ArrayList<Object>((List<?>)read(c.gui.screen(), "layers"));
        layers.add(read(c.gui.screen(), "base"));
        return layers;
    }

    /** Where the graph of Aim Point lies, or null when it is not on screen. */
    private static SettingWidget.Frame frame(Minecraft c) {
        var widget = VibeFabric.MODULES.combat.killAura.hand.options.stream().filter(o -> o.label().equals("Aim Point Graph")).findFirst().orElseThrow().widget();
        for (var child : c.gui.screen().children()) if (read(child, "graph") == widget) return whole(c, (SettingWidget.Frame)read(child, "frame"));
        Object view = read(c.gui.screen(), "view");
        if (VibeFabric.MODULES.theme.value().equals("Codex") && view != null) for (Object block : (List<?>)read(view, "blocks")) {
            Object row = read(block, "row");
            if (row == null || ((Modules.Option)read(row, "option")).widget() != widget) continue;
            try {
                var method = view.getClass().getDeclaredMethod("graphFrame", block.getClass());
                method.setAccessible(true);
                return whole(c, (SettingWidget.Frame)method.invoke(view, block));
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        }
        for (Object layer : layers(c)) for (Object graph : (List<?>)read(layer, "graphs"))
            if (read(graph, "widget") == widget) return whole(c, (SettingWidget.Frame)read(graph, "frame"));
        return null;
    }
    private static SettingWidget.Frame whole(Minecraft c, SettingWidget.Frame f) { return f.y() > 30 && f.y() + f.h() < c.gui.screen().height - 60 ? f : null; }

    private static double[] spot(Minecraft c, String label, boolean any) {
        for (var child : c.gui.screen().children())
            if (child instanceof AbstractButton item && item.getMessage().getString().equals(label)) return new double[]{item.getX() + 20, item.getY() + 4};
        for (Object layer : layers(c)) for (Object hint : (List<?>)read(layer, "hints")) {
            if (!any && !((Modules.Option)read(hint, "option")).label().equals(label)) continue;
            var clip = (ClickGui.Area)read(hint, "clip");
            var row = (ClickGui.Area)read(hint, "row");
            return any ? new double[]{clip.x() + 15, clip.y() + clip.h() / 2.0} : new double[]{row.x() + 15, row.y() + 5};
        }
        if (any && read(c.gui.screen(), "scrollLimits") instanceof java.util.Map<?, ?> areas) {
            for (var key : areas.keySet()) if (((ClickGui.Area)key).name().startsWith("Settings"))
                return new double[]{((ClickGui.Area)key).x() + 15, ((ClickGui.Area)key).y() + ((ClickGui.Area)key).h() / 2.0};
            if (!List.of("N an o", "Phantom", "Codex", "Windows 8", "Wii").contains(VibeFabric.MODULES.theme.value())) return SPOT.clone();
        }
        // Panels at the side.
        return any ? new double[]{c.gui.screen().width * (read(c.gui.screen(), "panelView") != null && SPOT[0] < c.gui.screen().width / 3.0
                && !List.of("Codex", "Windows 8", "Wii").contains(VibeFabric.MODULES.theme.value()) ? SPOT[0] / c.gui.screen().width : .8), c.gui.screen().height * .5} : null;
    }

    private static final double[] SPOT = new double[2];

    private static boolean press(Minecraft c, String name, int button) {
        for (var child : c.gui.screen().children()) {
            if (child instanceof EditBox || !(child instanceof AbstractButton item) || !item.getMessage().getString().equalsIgnoreCase(name)) continue;
            double x = item.getX() + Math.min(8, item.getWidth() / 2.0), y = item.getY() + item.getHeight() / 2.0;
            SPOT[0] = x;
            SPOT[1] = y;
            var at = new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0));
            c.gui.screen().mouseClicked(at, false);
            c.gui.screen().mouseReleased(at);
            return true;
        }
        return false;
    }

    private static Husk husk(Minecraft c) {
        for (var entity : c.level.entitiesForRendering()) if (entity instanceof Husk husk) return husk;
        return null;
    }
    private static float health(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server) { return server.computeOnServer(AuraRotationsSmoke::health); }
    private static float health(net.minecraft.server.MinecraftServer server) {
        for (var entity : server.overworld().getAllEntities()) if (entity instanceof Husk husk) return husk.getHealth();
        throw new AssertionError("The target is gone");
    }
}
