package dev.vibe.fabric.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.CalcPanel;
import java.nio.file.Path;
import java.util.Properties;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.BedBlock;

public final class VisualInventorySmoke {
    private VisualInventorySmoke() { }

    public static void verify(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 300);
            server.runCommand("difficulty peaceful");
            server.runCommand("clear @p");
            server.runCommand("item replace entity @p hotbar.0 with minecraft:oak_log 16");
            context.waitFor(c -> c.player.getInventory().getItem(0).getCount() == 16, 80);
            var inventory = VibeFabric.MODULES.world.inventory;
            context.runOnClient(c -> {
                verifyScaffoldMaterials();
                var enchants = c.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
                var stone = new ItemStack(Items.STONE_SWORD);
                stone.enchant(enchants.getOrThrow(Enchantments.SHARPNESS), 1);
                var iron = new ItemStack(Items.IRON_SWORD);
                double modern = InventoryAutomationModules.swordDamage(stone, false);
                double legacy = InventoryAutomationModules.swordDamage(stone, true);
                if (modern != 6 || legacy != 7.25 || modern != InventoryAutomationModules.swordDamage(iron, false)
                        || legacy <= InventoryAutomationModules.swordDamage(iron, true)) {
                    throw new AssertionError("Wrong sword damage: " + modern + " modern, " + legacy + " legacy");
                }
                var props = new Properties();
                props.setProperty("hud.custom_guis.shown", "On");
                props.setProperty("hud.custom_hotbar.shown", "On");
                props.setProperty("hud.custom_hotbar.Hotbar Selection Style", "Glow");
                props.setProperty("hud.custom_hotbar.Hotbar Selected Slot", "#00EEFF");
                VibeFabric.HUD.load(props);
                c.getWindow().setWindowed(1280, 720);
                c.options.guiScale().set(2);
                c.resizeGui();
                inventory.crGear.set("Planks");
                inventory.crafter.enabled().set("On");
                c.gui.setScreen(new InventoryScreen(c.player));
            });
            server.waitFor(s -> s.getPlayerList().getPlayers().getFirst().getInventory().countItem(Items.OAK_PLANKS) == 64, 100);
            context.runOnClient(c -> inventory.crafter.enabled().set("Off"));
            context.waitTicks(4);
            context.runOnClient(c -> {
                CalcPanel calc = calculator(c.gui.screen());
                if (calc.getHeight() < 166) calc.mouseClicked(mouse(calc.getX() + 8, calc.getY() + 7), false);
            });
            context.waitTicks(3);
            int[] standard = context.computeOnClient(c -> {
                var calc = calculator(c.gui.screen());
                int x = calc.getX(), y = calc.getY();
                calc.mouseClicked(mouse(x + 24, y + 26), false);
                return new int[]{x, y, calc.getWidth(), calc.getHeight()};
            });
            context.waitTicks(2);
            context.runOnClient(c -> calculator(c.gui.screen()).mouseClicked(mouse(standard[0] + 24, standard[1] + 84), false));
            context.waitTicks(3);
            var originalCalc = context.computeOnClient(c -> {
                var calc = calculator(c.gui.screen());
                if (calc.getX() != standard[0] || calc.getY() != standard[1]
                        || calc.getHeight() != standard[3] || calc.getWidth() != standard[2])
                    throw new AssertionError("Graphing changed the calculator panel bounds");
                calc.mouseClicked(mouse(calc.getRight() - 14, calc.getY() + 44), false);
                calc.setFocused(true);
                for (int glyph : "+1".codePoints().toArray()) {
                    if (!calc.charTyped(new CharacterEvent(glyph))) throw new AssertionError("Calc did not accept graph input");
                }
                calc.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
                if (!calc.mouseScrolled(calc.getX() + 30, calc.getY() + 76, 0, 2))
                    throw new AssertionError("Calc did not zoom the graph before reopening");
                c.gui.screen().onClose();
                c.gui.setScreen(new InventoryScreen(c.player));
                return calc;
            });
            context.waitTicks(4);
            context.runOnClient(c -> {
                var reopened = calculator(c.gui.screen());
                if (reopened != originalCalc || reopened.isFocused()
                        || !reopened.mouseScrolled(reopened.getX() + 30, reopened.getY() + 76, 0, 1))
                    throw new AssertionError("Calc did not restore its graphing session without keyboard focus");
            });
            context.takeScreenshot("inventory-calc-reopened");
            context.runOnClient(c -> c.gui.screen().onClose());
            server.runCommand("item replace entity @p hotbar.0 with minecraft:iron_sword");
            context.waitFor(c -> c.player.getInventory().getItem(0).is(Items.IRON_SWORD), 80);
            context.waitTicks(5);
            Path item = context.takeScreenshot("hotbar-item-nano-glow");
            assertHotbarGlow(item);
            context.runOnClient(c -> c.player.getInventory().setSelectedSlot(1));
            context.waitTicks(4);
            assertHotbarGlow(context.takeScreenshot("hotbar-empty-nano-glow"));

            server.runCommand("item replace entity @p hotbar.1 with minecraft:snowball");
            context.waitFor(c -> c.player.getMainHandItem().is(Items.SNOWBALL), 80);
            var visuals = VibeFabric.MODULES.visuals;
            context.runOnClient(c -> {
                var fog = visuals.atmosphere.fog;
                fog.start.setValue(0d);
                fog.end.setValue(1d);
                fog.strength.setValue(20d);
                fog.blur.setEnabled(true);
                visuals.atmosphere.fireflies.nightOnly.setEnabled(false);
                visuals.atmosphere.effects.set("Fog,Fireflies");
                visuals.ambience.enabled().set("On");
                visuals.trajectories.enabled().set("On");
                visuals.trajectory.glow.setEnabled(true);
                visuals.cute.enabled().set("On");
                visuals.particles.onlyMoving.setEnabled(false);
                visuals.particles.glow.setEnabled(true);
                c.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                c.player.setXRot(17);
            });
            context.waitFor(c -> VibeFabric.DECORATIONS.hasCuteVisuals() && VibeFabric.DECORATIONS.hasFireflies(), 100);
            context.waitTicks(15);
            context.takeScreenshot("cute-and-fireflies-over-fog");
            context.runOnClient(c -> {
                visuals.ambience.enabled().set("Off");
                visuals.cute.enabled().set("Off");
                visuals.trajectory.defaultColor.setHex("#00EEFF");
                visuals.trajectory.impactMode.setValue("Cube");
                c.options.setCameraType(CameraType.FIRST_PERSON);
            });
            server.runCommand("tp @p ~ ~ ~ 0 20");
            context.waitTicks(8);
            context.takeScreenshot("trajectories-nano-glow");
            server.runCommand("item replace entity @p hotbar.1 with minecraft:fire_charge");
            server.runCommand("execute at @p run fill ~-1 ~ ~12 ~1 ~3 ~12 minecraft:stone");
            server.runCommand("tp @p ~ ~ ~ 0 0");
            context.waitFor(c -> c.player.getMainHandItem().is(Items.FIRE_CHARGE), 80);
            context.waitTicks(8);
            context.takeScreenshot("bedwars-fireball-preview");
            context.runOnClient(c -> visuals.trajectories.enabled().set("Off"));

            BlockPos origin = context.computeOnClient(c -> c.player.blockPosition());
            BlockPos own = origin.offset(-1, 0, 0);
            BlockPos enemy = origin.offset(2, 0, 0);
            server.runCommand("execute at @p run setblock ~-1 ~ ~ minecraft:red_bed[facing=north,part=foot]");
            server.runCommand("execute at @p run setblock ~-1 ~ ~-1 minecraft:red_bed[facing=north,part=head]");
            server.runCommand("execute at @p run setblock ~2 ~ ~ minecraft:blue_bed[facing=north,part=foot]");
            server.runCommand("execute at @p run setblock ~2 ~ ~-1 minecraft:blue_bed[facing=north,part=head]");
            server.runCommand("execute at @p run spawnpoint @p ~-1 ~ ~-1");
            context.waitFor(c -> c.level.getBlockState(own).getBlock() instanceof BedBlock
                    && c.level.getBlockState(enemy).getBlock() instanceof BedBlock, 80);
            var beds = VibeFabric.MODULES.world.bed;
            context.runOnClient(c -> {
                beds.baOwnBed.set("On");
                beds.baMode.set("Vanilla");
                beds.baFov.set("360");
                beds.bedAura.enabled().set("On");
            });
            context.waitFor(c -> c.level.getBlockState(enemy).isAir(), 140);
            context.runOnClient(c -> {
                beds.bedAura.enabled().set("Off");
                if (!(c.level.getBlockState(own).getBlock() instanceof BedBlock))
                    throw new AssertionError("BedAura broke the player's respawn bed");
            });

            var planter = VibeFabric.MODULES.bambooPlanter;
            server.runCommand("fill 14 -61 14 26 -61 26 minecraft:stone");
            server.runCommand("setblock 22 -61 20 minecraft:dirt");
            server.runCommand("setblock 22 -60 20 minecraft:short_grass");
            server.runCommand("setblock 20 -61 22 minecraft:sand");
            server.runCommand("setblock 20 -61 24 minecraft:moss_block");
            server.runCommand("fill 20 -60 23 20 -59 23 minecraft:stone");
            server.runCommand("gamemode survival @p");
            server.runCommand("tp @p 20.5 -60 20.5 0 0");
            server.runCommand("item replace entity @p hotbar.5 with minecraft:bamboo 16");
            var dirt = new BlockPos(22, -60, 20);
            var sand = new BlockPos(20, -60, 22);
            var hidden = new BlockPos(20, -60, 24);
            var stone = new BlockPos(19, -60, 20);
            int[] placementTicks = {-1, -1};
            boolean[] rotationObserved = {false};
            boolean[] cameraMoved = {false};
            context.waitFor(c -> c.player.getBlockX() == 20 && c.player.getInventory().getItem(5).is(Items.BAMBOO), 80);
            int selected = context.computeOnClient(c -> {
                var testLevel = c.level;
                float yaw = c.player.getYRot(), pitch = c.player.getXRot();
                ClientTickEvents.END_CLIENT_TICK.register(client -> {
                    if (client.level != testLevel || client.player == null || !planter.module.active()) return;
                    var player = client.player;
                    if (Math.abs(Mth.wrapDegrees(player.getYRot() - yaw)) > .01f || Math.abs(player.getXRot() - pitch) > .01f)
                        cameraMoved[0] = true;
                    var aim = MoveFix.angles(player);
                    if (Math.abs(Mth.wrapDegrees(aim.yaw() - yaw)) > 1 || Math.abs(aim.pitch() - pitch) > 1)
                        rotationObserved[0] = true;
                    if (placementTicks[0] < 0 && planted(testLevel.getBlockState(dirt))) placementTicks[0] = player.tickCount;
                    if (placementTicks[1] < 0 && planted(testLevel.getBlockState(sand))) placementTicks[1] = player.tickCount;
                });
                VibeFabric.MODULES.correction.set("Silent");
                planter.rotationSpeed.set("180");
                planter.delay.set("0");
                planter.raycast.set("On");
                planter.module.enabled().set("On");
                return c.player.getInventory().getSelectedSlot();
            });
            server.waitFor(s -> planted(s.overworld().getBlockState(dirt)) && planted(s.overworld().getBlockState(sand)), 120);
            context.waitTicks(4);
            context.runOnClient(c -> {
                if (!c.level.getBlockState(hidden).isAir() || !c.level.getBlockState(stone).isAir()
                        || c.player.getInventory().getSelectedSlot() != selected)
                    throw new AssertionError("Bamboo Planter ignored soil, raycast or hotbar constraints");
                if (!rotationObserved[0] || cameraMoved[0])
                    throw new AssertionError("Bamboo Planter did not aim silently through MoveFix");
                if (placementTicks[0] < 0 || placementTicks[1] < 0 || Math.abs(placementTicks[0] - placementTicks[1]) != 1)
                    throw new AssertionError("Zero-delay bamboo placements were not on consecutive ticks: "
                            + java.util.Arrays.toString(placementTicks));
                planter.raycast.set("Off");
            });
            server.waitFor(s -> planted(s.overworld().getBlockState(hidden)), 100);
            context.runOnClient(c -> {
                if (cameraMoved[0]) throw new AssertionError("Bamboo Planter moved the camera with raycast off");
                planter.module.enabled().set("Off");
            });
        }
    }

    private static boolean planted(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(net.minecraft.world.level.block.Blocks.BAMBOO_SAPLING)
                || state.is(net.minecraft.world.level.block.Blocks.BAMBOO);
    }

    private static void verifyScaffoldMaterials() {
        int blocks = 0, usable = 0;
        for (var item : BuiltInRegistries.ITEM) {
            if (!(item instanceof BlockItem)) continue;
            blocks++;
            if (ScaffoldBlocks.count(new ItemStack(item)) > 0) usable++;
        }
        for (String id : new String[]{"stone", "oak_planks", "lime_wool", "white_terracotta", "glass", "red_concrete", "gold_block"}) {
            if (ScaffoldBlocks.count(scaffoldTestStack(id)) != 7)
                throw new AssertionError("Scaffold rejected a full block: " + id);
        }
        for (String id : new String[]{"sand", "gravel", "red_concrete_powder", "player_head", "torch", "ladder",
                "oak_slab", "oak_stairs", "oak_fence", "scaffolding", "chest", "crafting_table", "shulker_box",
                "note_block", "tnt", "magma_block", "packed_ice", "slime_block", "piston"}) {
            if (ScaffoldBlocks.count(scaffoldTestStack(id)) != 0)
                throw new AssertionError("Scaffold accepted an unsuitable block: " + id);
        }
        VibeFabric.LOGGER.info("Scaffold classified all {} registered block items, with {} usable for bridging", blocks, usable);
    }

    private static ItemStack scaffoldTestStack(String id) {
        var item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
        if (!(item instanceof BlockItem)) throw new AssertionError("Missing test block item: " + id);
        return new ItemStack(item, 7);
    }

    private static CalcPanel calculator(net.minecraft.client.gui.screens.Screen screen) {
        return screen.children().stream().filter(CalcPanel.class::isInstance)
                .map(CalcPanel.class::cast).findFirst().orElseThrow();
    }

    private static MouseButtonEvent mouse(int x, int y) { return new MouseButtonEvent(x, y, new MouseButtonInfo(1, 0)); }

    private static void assertHotbarGlow(Path path) {
        try {
            var frame = ImageIO.read(path.toFile());
            int colored = 0;
            for (int y = frame.getHeight() * 9 / 10; y < frame.getHeight(); y++) {
                for (int x = frame.getWidth() / 4; x < frame.getWidth() / 2; x++) {
                    int rgb = frame.getRGB(x, y);
                    int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
                    if (g > 150 && b > 175 && Math.min(g, b) - r > 55) colored++;
                }
            }
            if (colored < 10) throw new AssertionError("The selected hotbar glow was not rendered: " + path);
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }
}
