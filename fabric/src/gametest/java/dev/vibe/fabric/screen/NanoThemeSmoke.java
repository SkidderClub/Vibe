package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

public final class NanoThemeSmoke {
    private NanoThemeSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var modules = VibeFabric.MODULES;
        context.runOnClient(c -> {
            modules.theme.set("Skeet");
            modules.nanoAccent.set("Cyan");
            c.gui.setScreen(new ClickGui(c.gui.screen()));
            click(c, "Skeet", 1);
            click(c, "N an o", 1);
            if (!modules.theme.value().equals("N an o")) throw new AssertionError("Theme selection failed");
            for (String category : Modules.CATEGORIES) button(c, category);
        });
        context.waitTicks(6);
        context.takeScreenshot("nano-compact");
        context.runOnClient(c -> {
            c.gui.screen().onClose();
            c.getWindow().setWindowed(1760, 960);
        });
        context.waitFor(c -> c.getWindow().getWidth() >= 1600, 100);
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 300);
            var server = session.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("tp @p 30.5 -60 30.5 0 0");
            server.runCommand("fill 10 -61 29 50 -61 50 minecraft:grass_block");
            server.runCommand("fill 10 -60 43 50 -53 44 minecraft:stone_bricks");
            server.runCommand("fill 26 -60 38 29 -55 40 minecraft:spruce_planks");
            server.runCommand("fill 34 -60 36 34 -54 36 minecraft:oak_log");
            server.runCommand("fill 32 -56 34 36 -53 38 minecraft:oak_leaves[persistent=true]");
            context.waitTicks(15);
            context.runOnClient(c -> {
                modules.sprint.enabled().set("On");
                modules.visuals.blockDebris.enabled().set("On");
                modules.visuals.arrows.enabled().set("On");
                modules.noBob.enabled().set("On");
                modules.keepSprint.enabled().set("On");
                modules.client.flagDetector.enabled().set("On");
                modules.baseFinder.module.enabled().set("On");
                c.gui.setScreen(new ClickGui(null));
                for (String category : Modules.CATEGORIES) button(c, category);
            });
            context.waitTicks(42);
            context.takeScreenshot("nano-cyan");
            context.runOnClient(c -> {
                click(c, "N an o Accent", 1);
                if (!modules.nanoAccent.value().equals("Violet")) throw new AssertionError("Accent switch failed");
                var visual = button(c, "Visual");
                var gui = c.gui.screen();
                if (!gui.mouseScrolled(visual.getX() + 4, visual.getY() + 4, 0, -1)) throw new AssertionError("Scroll ignored");
                if (hasButton(c, modules.visuals.aspectRatio.name())) throw new AssertionError("Visual panel did not scroll");
                gui.mouseScrolled(visual.getX() + 4, visual.getY() + 4, 0, 1);
                button(c, modules.visuals.aspectRatio.name());
            });
            context.waitTicks(6);
            context.takeScreenshot("nano-violet");
            context.runOnClient(c -> {
                modules.nanoAccent.set("Cyan");
                var gui = c.gui.screen();
                gui.keyPressed(new KeyEvent(InputConstants.KEY_TAB, 0, 0, false));
                if (!(gui.getFocused() instanceof EditBox search)) throw new AssertionError("Tab did not focus search");
                c.keyboardHandler.textInput(c.getWindow().handle(), "aura");
                if (!search.getValue().equals("aura") || gui.getFocused() != search || hasButton(c, "Sprint"))
                    throw new AssertionError("Live filtering or search focus failed");
                click(c, modules.combat.killAura.module.name(), 3);
                button(c, "Reach Extend");
            });
            context.waitTicks(5);
            context.takeScreenshot("nano-filter");
            context.runOnClient(c -> {
                var gui = c.gui.screen();
                gui.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
                click(c, modules.combat.killAura.module.name(), 3);
                click(c, modules.combat.killAura.module.name(), 3);
                var target = button(c, "Target Amount");
                double x = target.getX() + target.getWidth() * .3, y = target.getY() + target.getHeight() * .75;
                var start = mouse(x, y, 1);
                var end = mouse(x + target.getWidth() * .18, y, 1);
                gui.mouseClicked(start, false);
                gui.mouseDragged(end, end.x() - x, 0);
                gui.mouseReleased(end);
                if (modules.combat.killAura.targetAmount.number() <= 1) throw new AssertionError("Slider failed");
                boolean lock = modules.combat.killAura.lockView.on();
                click(c, "Lockview", 1);
                if (modules.combat.killAura.lockView.on() == lock) throw new AssertionError("Toggle failed");
                click(c, "Rotation Mode", 1);
                click(c, "Acceleration", 1);
                button(c, "Rotation Acceleration");
                var range = button(c, "Normal CPS");
                var point = mouse(range.getX() + range.getWidth() * .75, range.getY() + range.getHeight() * .78, 1);
                gui.mouseClicked(point, false);
                gui.mouseReleased(point);
                if (modules.combat.killAura.normalCps.upper() <= 12) throw new AssertionError("Range drag failed");
            });
            context.waitTicks(8);
            context.takeScreenshot("nano-inline");
            context.runOnClient(c -> {
                var gui = c.gui.screen();
                var movement = button(c, "Movement");
                int x = movement.getX() + 5, y = movement.getY() + 5;
                gui.mouseClicked(mouse(x, y, 1), false);
                gui.mouseDragged(mouse(x + 12, y + 10, 1), 12, 10);
                gui.mouseReleased(mouse(x + 12, y + 10, 1));
                if (button(c, "Movement").getX() != movement.getX() + 12) throw new AssertionError("Panel drag failed");
                click(c, "Movement", 1);
                if (hasButton(c, "Sprint")) throw new AssertionError("Panel did not collapse");
                click(c, "Movement", 3);
                movement = button(c, "Movement");
                var visual = button(c, "Visual");
                int dx = visual.getX() - movement.getX(), dy = visual.getY() - movement.getY();
                gui.mouseClicked(mouse(movement.getX() + 4, movement.getY() + 4, 1), false);
                var overlap = mouse(visual.getX() + 4, visual.getY() + 4, 1);
                gui.mouseDragged(overlap, dx, dy);
                gui.mouseReleased(overlap);
                click(c, "Sprint", 1);
                if (modules.sprint.active()) throw new AssertionError("Panel overlap intercepted the module toggle");
                gui.mouseClicked(overlap, false);
                gui.mouseDragged(mouse(x, y, 1), -dx, -dy);
                gui.mouseReleased(mouse(x, y, 1));
                click(c, "ESP", 3);
                click(c, "ESP Modes", 1);
                click(c, "2D", 1);
                if (!modules.players.modes.selected("2D") || !modules.players.modes.selected("3D"))
                    throw new AssertionError("Multi-select lost an existing selection");
                click(c, "2D", 1);
                click(c, "ESP", 3);
                click(c, "N an o Accent", 1);
                click(c, "N an o Accent", 1);
                click(c, modules.clickGui.name(), 3);
                click(c, "Primary Color", 1);
                gui.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
                if (c.gui.screen() != gui || !modules.nanoAccent.value().equals("Custom"))
                    throw new AssertionError("Closing the custom color picker closed the GUI");
                button(c, "Secondary Color");
            });
            context.waitTicks(7);
            context.takeScreenshot("nano-custom");
            context.runOnClient(c -> {
                var gui = c.gui.screen();
                click(c, "N an o", 1);
                click(c, "Skeet", 1);
                if (!modules.theme.value().equals("Skeet")) throw new AssertionError("Could not switch back");
                gui.onClose();
            });
        }
    }

    static MouseButtonEvent mouse(double x, double y, int button) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0));
    }

    private static boolean hasButton(Minecraft c, String name) {
        return c.gui.screen().children().stream().anyMatch(a -> a instanceof AbstractButton b && b.getMessage().getString().equals(name));
    }

    static AbstractButton button(Minecraft c, String name) {
        return c.gui.screen().children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(a -> a.getMessage().getString().equals(name)).findFirst().orElseThrow(() -> new AssertionError("Missing " + name));
    }

    static void click(Minecraft c, String name, int which) {
        c.setLastInputType(net.minecraft.client.InputType.MOUSE);
        var b = button(c, name);
        var event = mouse(b.getX() + b.getWidth() * .5, b.getY() + b.getHeight() * .5, which);
        var gui = c.gui.screen();
        if (!gui.mouseClicked(event, false)) throw new AssertionError("Could not click " + name);
        gui.mouseReleased(event);
    }
}
