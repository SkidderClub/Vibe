package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.TargetsModule;
import dev.vibe.fabric.module.TargetsModule.Group;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.entity.EntityTypes;

public final class TargetManagerSmoke {
    private TargetManagerSmoke() { }

    public static void verify(ClientGameTestContext context) {
        context.runOnClient(c -> {
            c.getWindow().setWindowed(1600, 960);
            selection(VibeFabric.MODULES.targets);
        });
        context.waitFor(c -> c.getWindow().getWidth() >= 1500, 100);
        sizes(context, "home", VibeHome::new);
        context.runOnClient(c -> {
            c.gui.setScreen(new OptionsScreen(new VibeHome(), c.options));
            expect(c.getWindow().getGuiScale() == MenuScale.hud(), "Minecraft's own screens follow the GUI scale option");
            c.gui.setScreen(new TargetManagerScreen(new VibeHome(), VibeFabric.MODULES.targets));
        });
        context.waitTicks(4);
        context.takeScreenshot("target-manager-title-player");
        context.runOnClient(c -> ((TargetManagerScreen)c.gui.screen()).show(EntityTypes.CREEPER));
        context.waitTicks(4);
        context.takeScreenshot("target-manager-title-creeper");
        context.runOnClient(c -> c.gui.setScreen(new VibeHome()));

        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            session.getConnection().waitForChunksRender();
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 300);
            var modules = VibeFabric.MODULES;
            for (String theme : List.of("Lavalamp", "Codex", "Nano", "Dropdown")) {
                if (!modules.theme.choices().contains(theme)) continue;
                context.runOnClient(c -> modules.theme.set(theme));
                sizes(context, "clickgui-" + theme.toLowerCase(), () -> new ClickGui(null));
            }
            context.runOnClient(c -> modules.theme.set("Lavalamp"));
            sizes(context, "hud-editor", () -> HudEditor.create(null));
            context.runOnClient(c -> scale(c, 3));
            context.waitTicks(4);
            context.takeScreenshot("scale-hud-alone-3");

            context.runOnClient(c -> c.gui.setScreen(new TargetManagerScreen(null, modules.targets)));
            for (Group group : Group.values()) {
                for (var type : TargetsModule.types(group)) {
                    context.runOnClient(c -> ((TargetManagerScreen)c.gui.screen()).show(type));
                    context.waitTicks(1);
                    context.runOnClient(c -> expect(((TargetManagerScreen)c.gui.screen()).hasModel(type), type + " has no model"));
                    if (List.of(EntityTypes.PLAYER, EntityTypes.CREEPER, EntityTypes.ENDER_DRAGON, EntityTypes.HAPPY_GHAST, EntityTypes.COD,
                            EntityTypes.HORSE, EntityTypes.VILLAGER, EntityTypes.SPIDER, EntityTypes.ARMOR_STAND, EntityTypes.GHAST, EntityTypes.IRON_GOLEM, EntityTypes.SQUID).contains(type)) {
                        context.waitTicks(3);
                        context.takeScreenshot("target-manager-" + net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath());
                    }
                }
            }
            // Real mouse input has to land on the control that is drawn there.
            context.runOnClient(c -> {
                expect(!modules.targets.mobs.on(), "Mobs start off");
                press(c, "Mobs");
                expect(modules.targets.mobs.on(), "The Mobs button selects the group");
                press(c, "Mobs");
                expect(!modules.targets.mobs.on(), "The Mobs button clears the group");
            });
            context.runOnClient(c -> {
                var box = c.gui.screen().children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                        .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
                box.setValue("Creeper");
                // The first tile sits under the group title.
                var click = new net.minecraft.client.input.MouseButtonEvent(box.getX() + 20, box.getY() + 70, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
                c.gui.screen().mouseClicked(click, false);
                expect(modules.targets.selected(EntityTypes.CREEPER) && !modules.targets.selected(EntityTypes.ZOMBIE), "Clicking a square selects it");
                c.gui.screen().mouseClicked(click, false);
                expect(!modules.targets.selected(EntityTypes.CREEPER), "Clicking a square again clears it");
                box.setValue("");
            });
            for (int[] size : new int[][]{{320, 240}, {480, 270}}) {
                context.runOnClient(c -> c.gui.screen().resize(size[0], size[1]));
                context.waitTicks(2);
                context.takeScreenshot("target-manager-" + size[0]);
            }
            context.runOnClient(c -> {
                c.gui.setScreen(null);
                expect(c.getWindow().getGuiScale() == 3, "Closing a menu restores the GUI scale");
            });
        }
    }

    private static void selection(TargetsModule targets) {
        expect(targets.selected(EntityTypes.PLAYER) && TargetsModule.types(Group.PLAYER).equals(List.of(EntityTypes.PLAYER)), "Player is its own group");
        for (Group group : List.of(Group.MOBS, Group.ANIMALS, Group.OTHER))
            for (var type : TargetsModule.types(group)) expect(!targets.selected(type), type + " is off by default");
        targets.select(EntityTypes.CREEPER, true);
        expect(targets.selected(EntityTypes.CREEPER) && !targets.selected(EntityTypes.ZOMBIE) && !targets.mobs.on(), "One mob");
        targets.select(Group.MOBS, true);
        expect(targets.mobs.on() && targets.selected(EntityTypes.ZOMBIE) && !targets.selected(EntityTypes.COW), "Whole group");
        targets.select(EntityTypes.CREEPER, false);
        expect(!targets.mobs.on() && !targets.selected(EntityTypes.CREEPER) && targets.selected(EntityTypes.ZOMBIE), "Group without one mob");
        targets.select(EntityTypes.CREEPER, true);
        expect(targets.mobs.on(), "Completed group");
        targets.select(Group.MOBS, false);
        targets.select(EntityTypes.VILLAGER, true);
        expect(targets.selected(EntityTypes.VILLAGER) && !targets.selected(EntityTypes.CREEPER), "Other entity");
        try {
            VibeFabric.saveProfile("target-manager-test");
            targets.select(EntityTypes.VILLAGER, false);
            VibeFabric.loadProfile("target-manager-test");
        } catch (java.io.IOException error) { throw new AssertionError(error); }
        expect(targets.selected(EntityTypes.VILLAGER) && !targets.selected(EntityTypes.COW), "Selection survives a config");
        targets.select(EntityTypes.VILLAGER, false);
    }

    /** Every button must cover the same number of real pixels whatever the GUI scale option says. */
    private static void sizes(ClientGameTestContext context, String name, Supplier<Screen> screen) {
        List<Integer> expected = null;
        for (int scale = 1; scale <= 4; scale++) {
            int current = scale;
            context.runOnClient(c -> { scale(c, current); c.gui.setScreen(screen.get()); });
            context.waitTicks(12);
            if (scale > 1) context.takeScreenshot("scale-" + name + "-" + scale);
            var found = context.computeOnClient(c -> c.gui.screen().children().stream().filter(AbstractWidget.class::isInstance)
                    .map(AbstractWidget.class::cast).map(widget -> widget.getWidth() * c.getWindow().getGuiScale()).toList());
            if (expected == null) expected = found;
            else expect(expected.equals(found) && !found.isEmpty(), name + " changed size at GUI scale " + scale);
            context.runOnClient(c -> c.gui.setScreen(null));
        }
    }

    private static void scale(Minecraft client, int scale) {
        client.options.guiScale().set(scale);
        client.resizeGui();
    }

    private static void press(Minecraft client, String label) {
        var widget = client.gui.screen().children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                .filter(entry -> entry.getMessage().getString().equals(label)).findFirst().orElseThrow();
        var window = client.getWindow();
        client.mouseHandler.onMove(window.handle(), (widget.getX() + widget.getWidth() / 2.0) * window.getScreenWidth() / window.getGuiScaledWidth(),
                (widget.getY() + widget.getHeight() / 2.0) * window.getScreenHeight() / window.getGuiScaledHeight(), 0, 0);
        var button = new MouseButtonInfo(1, 0);
        client.mouseHandler.onButton(window.handle(), button, InputConstants.PRESS);
        client.mouseHandler.onButton(window.handle(), button, InputConstants.RELEASE);
    }

    private static void expect(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
