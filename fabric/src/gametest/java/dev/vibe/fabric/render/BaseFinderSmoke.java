package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.BaseFinderModule.Indicator;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.VibeHome;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

public final class BaseFinderSmoke {
    private BaseFinderSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var modules = VibeFabric.MODULES;
        var options = modules.baseFinder;
        if (!Modules.CATEGORIES.contains("SMP") || List.of(modules.combat.autoTotem.module, modules.combat.crystalAura.module,
                modules.visuals.blocks, options.module).stream().anyMatch(module -> !module.category().equals("SMP"))) {
            throw new AssertionError("SMP category registration is incomplete");
        }
        for (String theme : modules.theme.choices()) {
            context.runOnClient(c -> {
                modules.theme.set(theme);
                c.gui.setScreen(new ClickGui(new VibeHome()));
            });
            context.waitTicks(4);
        }
        context.runOnClient(c -> {
            modules.theme.set("Codex");
            c.gui.setScreen(new ClickGui(new VibeHome()));
            c.gui.screen().children().stream().filter(EditBox.class::isInstance)
                    .map(EditBox.class::cast).findFirst().orElseThrow().setValue("BaseFinder");
        });
        context.waitTicks(3);
        click(context, "Base Finder");
        context.waitTicks(3);
        context.takeScreenshot("smp-codex");
        click(context, "Open");
        context.runOnClient(c -> {
            if (!c.gui.screen().getTitle().getString().equals("BaseFinder Block Editor"))
                throw new AssertionError("BaseFinder's custom block editor was not opened");
            c.gui.screen().onClose();
            c.gui.screen().onClose();
        });
        context.waitForScreen(VibeHome.class);

        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            session.getConnection().waitForChunksRender();
            var server = session.getServer();
            server.runCommand("tp @a 31.5 -60 30.5 0 0");
            server.runCommand("fill 28 -59 31 36 -54 38 air");
            server.runCommand("setblock 30 -59 33 chest");
            server.runCommand("setblock 31 -59 33 crafting_table");
            server.runCommand("setblock 32 -59 33 observer");
            server.runCommand("setblock 33 -59 33 emerald_ore");
            server.runCommand("setblock 34 -59 33 redstone_lamp");
            server.runCommand("setblock 35 -59 33 stone");
            for (int i = 0; i < 5; i++) {
                int x = 30 + i;
                server.runCommand("setblock " + x + " -58 36 budding_amethyst");
                server.runCommand("setblock " + x + " -57 36 "
                        + (i < 3 ? "amethyst_cluster" : "small_amethyst_bud") + "[facing=up]");
            }
            context.waitFor(c -> c.player != null && c.player.blockPosition().getX() == 31
                    && c.level.getBlockState(new BlockPos(34, -57, 36)).is(Blocks.SMALL_AMETHYST_BUD), 120);
            var survey = VibeFabric.VISUAL_WORLD.baseFinder();
            context.runOnClient(c -> {
                options.range.set("16");
                options.height.set("16");
                options.modes.set("Storage,Workstations,Redstone,Custom blocks,Mature geodes");
                options.customBlocks.set("minecraft:emerald_ore");
                options.exclusions.set("minecraft:redstone_lamp");
                options.geodeMature.set("3");
                options.geodeRatio.set("60");
                options.module.enabled().set("On");
            });
            context.waitFor(c -> {
                var markers = survey.markers();
                return markers.stream().anyMatch(m -> m.block() == Blocks.CHEST && m.indicator() == Indicator.STORAGE)
                        && markers.stream().anyMatch(m -> m.block() == Blocks.CRAFTING_TABLE)
                        && markers.stream().anyMatch(m -> m.block() == Blocks.OBSERVER)
                        && markers.stream().anyMatch(m -> m.block() == Blocks.EMERALD_ORE && m.indicator() == Indicator.CUSTOM)
                        && survey.geodes().stream().anyMatch(g -> g.mature() == 3 && g.total() == 5);
            }, 120);
            context.runOnClient(c -> {
                if (survey.markers().stream().anyMatch(m -> m.block() == Blocks.REDSTONE_LAMP || m.block() == Blocks.STONE))
                    throw new AssertionError("BaseFinder ignored an exclusion or selected unrelated stone");
            });
            context.waitTicks(25);
            context.takeScreenshot("basefinder-world");
            context.runOnClient(c -> options.geodeRatio.set("80"));
            context.waitFor(c -> {
                return survey.geodes().isEmpty();
            }, 60);
            context.runOnClient(c -> options.modes.set("Custom blocks"));
            context.waitFor(c -> {
                return !survey.markers().isEmpty() && survey.markers().stream().allMatch(m -> m.block() == Blocks.EMERALD_ORE);
            }, 60);
            context.runOnClient(c -> options.modes.set("Utility entities,Recent block changes"));
            context.waitTicks(3);
            server.runCommand("summon armor_stand 31.5 -60 34.5");
            server.runCommand("setblock 30 -59 34 oak_planks");
            context.waitFor(c -> survey.observedChange(new BlockPos(30, -59, 34))
                    && java.util.stream.StreamSupport.stream(c.level.entitiesForRendering().spliterator(), false)
                        .anyMatch(survey::utilityEntity), 80);
            context.runOnClient(c -> options.module.enabled().set("Off"));
            context.waitTicks(2);
            context.runOnClient(c -> {
                if (!survey.markers().isEmpty() || !survey.geodes().isEmpty())
                    throw new AssertionError("BaseFinder retained disabled highlights");
            });
            VibeFabric.LOGGER.info("BaseFinder verified categories, custom blocks, exclusions, cross-chunk geode maturity and clearing");
        }
    }

    private static void click(ClientGameTestContext context, String label) {
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            var button = screen.children().stream().filter(AbstractButton.class::isInstance)
                    .map(AbstractButton.class::cast).filter(b -> b.getMessage().getString().equals(label))
                    .findFirst().orElseThrow();
            c.setLastInputType(net.minecraft.client.InputType.MOUSE);
            if (!button.mouseClicked(new MouseButtonEvent(button.getX() + button.getWidth() / 2.0,
                    button.getY() + button.getHeight() / 2.0, new MouseButtonInfo(1, 0)), false))
                throw new AssertionError("Click refused: " + label);
        });
    }
}
