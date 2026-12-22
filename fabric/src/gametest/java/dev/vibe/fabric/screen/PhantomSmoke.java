package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.NanoThemeSmoke.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.QualityOfLife;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.InputType;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Items;

public final class PhantomSmoke {
    private PhantomSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var m = VibeFabric.MODULES;
        context.runOnClient(c -> {
            m.theme.set("Skeet");
            c.gui.setScreen(new ClickGui(c.gui.screen()));
            click(c, "Skeet", 1);
            click(c, "Phantom", 1);
            for (String category : Modules.CATEGORIES) button(c, category);
        });
        context.waitTicks(4);
        context.takeScreenshot("phantom-compact");
        context.runOnClient(c -> {
            c.gui.screen().onClose();
            c.getWindow().setWindowed(1760, 960);
        });
        context.waitFor(c -> c.getWindow().getWidth() >= 1600, 100);
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("time set 12950");
            server.runCommand("fill 10 -61 29 50 -61 50 minecraft:grass_block");
            server.runCommand("tp @p 30.5 -60 30.5 0 2");
            server.runCommand("gamemode survival @p");
            server.runCommand("scoreboard objectives add Pit dummy");
            server.runCommand("scoreboard objectives setdisplay sidebar Pit");
            server.runCommand("item replace entity @p hotbar.0 with minecraft:stone 10");
            context.waitFor(c -> c.player != null && c.player.onGround() && c.player.getMainHandItem().is(Items.STONE), 150);
            context.runOnClient(c -> {
                var options = m.client;
                options.qol.enabled().set("On");
                options.qolFeatures.set("Hide Black Background,Drop Confirm,Visible Barriers,Portal Screens,AntiInvisibility,RealRewoundPlayers,AntiCrash");
                if (!options.qolModes.visible() || !options.qolViews.visible()) throw new AssertionError("Missing Legacy modes");
                var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Example");
                var plain = new net.minecraft.client.multiplayer.PlayerInfo(profile, false);
                var starred = new net.minecraft.client.multiplayer.PlayerInfo(profile, false);
                starred.setTabListDisplayName(Component.literal("§6 * Example"));
                var entries = java.util.List.of(plain, starred);
                if (!QualityOfLife.tab(entries).equals(java.util.List.of(starred))) throw new AssertionError("Tab filtering");
                options.qolViews.set("ESP");
                if (!QualityOfLife.tab(entries).equals(entries)) throw new AssertionError("Tab filtering leaked across views");
                var example = new net.minecraft.client.player.RemotePlayer(c.level, profile);
                example.setId(273443);
                if (QualityOfLife.showEsp(example)) throw new AssertionError("ESP filtering");
                example.setInvisible(true);
                var state = c.getEntityRenderDispatcher().getRenderer(example).createRenderState(example, 1f);
                if (!(state instanceof net.minecraft.client.renderer.entity.state.LivingEntityRenderState living)
                        || living.isInvisibleToPlayer || !example.isInvisible() || QualityOfLife.opacity(example) != 125 / 255f)
                    throw new AssertionError("Incorrect translucent model state");
                if (QualityOfLife.valid(new net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket(
                        net.minecraft.core.particles.ParticleTypes.FLAME, false, false, 1, 2, 3, 0, 0, 0, 0, 10001)))
                    throw new AssertionError("Particle count was not limited");
                c.gameMode.dropItem(c.player, false);
                if (c.player.getMainHandItem().getCount() != 10) throw new AssertionError("Unconfirmed drop");
                c.gameMode.dropItem(c.player, false);
                m.guiMove.screens.set("Chests,Inventory");
                m.guiMove.module.enabled().set("On");
                var inv = c.player.getInventory();
                for (var screen : java.util.List.of(new InventoryScreen(c.player),
                        new ContainerScreen(ChestMenu.threeRows(1, inv), inv, Component.literal("Chest")))) {
                    c.gui.setScreen(screen);
                    c.setLastInputType(InputType.MOUSE);
                    var jump = new KeyEvent(InputConstants.KEY_SPACE, 0, 0, false);
                    if (!QualityOfLife.hideBackground(screen)) throw new AssertionError("QoL background " + screen);
                    c.keyboardHandler.keyPress(c.getWindow().handle(), InputConstants.PRESS, jump);
                    c.keyboardHandler.keyPress(c.getWindow().handle(), InputConstants.RELEASE, jump);
                    if (c.getLastInputType() != InputType.MOUSE) throw new AssertionError("Space hid the cursor " + screen);
                }
                try {
                    var target = net.minecraft.client.multiplayer.ClientLevel.class.getDeclaredMethod("getMarkerParticleTarget");
                    target.setAccessible(true);
                    if (target.invoke(c.level) != net.minecraft.world.level.block.Blocks.BARRIER)
                        throw new AssertionError("Visible Barriers did not enable the marker in survival");
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
                c.player.setAsInsidePortal((net.minecraft.world.level.block.Portal)net.minecraft.world.level.block.Blocks.NETHER_PORTAL,
                        c.player.blockPosition());
            });
            context.waitTicks(1);
            context.runOnClient(c -> {
                if (!(c.gui.screen() instanceof ContainerScreen) || c.player.portalEffectIntensity <= 0)
                    throw new AssertionError("Portal tick did not retain the chest screen");
                c.player.portalProcess = null;
            });
            context.waitTicks(4);
            context.takeScreenshot("qol-chest");
            server.runCommand("scoreboard objectives remove Pit");
            context.runOnClient(c -> {
                c.gui.setScreen(null);
                if (c.player.getMainHandItem().getCount() != 9) throw new AssertionError("Confirmed drop failed");
                m.sprint.enabled().set("On");
                m.visuals.blockDebris.enabled().set("On");
                m.visuals.arrows.enabled().set("On");
                m.keepSprint.enabled().set("On");
                m.client.flagDetector.enabled().set("On");
                m.baseFinder.module.enabled().set("On");
                m.noBob.enabled().set("On");
                m.world.noEscMenu.enabled().set("On");
                c.gui.setScreen(new ClickGui(null));
            });
            context.waitTicks(65);
            context.runOnClient(c -> c.gui.toastManager().clear());
            context.waitTicks(3);
            context.takeScreenshot("phantom-dark");
            context.runOnClient(c -> {
                var gui = c.gui.screen();
                var visual = button(c, "Visual");
                gui.mouseScrolled(visual.getX() + 2, visual.getY() + 2, 0, -1);
                gui.mouseScrolled(visual.getX() + 2, visual.getY() + 2, 0, 1);
                c.keyboardHandler.textInput(c.getWindow().handle(), "auto");
                if (!(gui.getFocused() instanceof EditBox search) || !search.getValue().equals("auto"))
                    throw new AssertionError("Direct search lost input");
            });
            context.waitTicks(6);
            context.takeScreenshot("phantom-search");
            context.runOnClient(c -> {
                var gui = c.gui.screen();
                gui.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
                click(c, m.clickGui.name(), 3);
                click(c, "Bend Effect", 1);
                if (m.phantomBend.on()) throw new AssertionError("Checkbox did not toggle");
                click(c, "Bend Effect", 1);
                click(c, "Phantom Secondary Color", 1);
            });
            context.waitTicks(4);
            context.takeScreenshot("phantom-wheel");
            context.runOnClient(c -> {
                var gui = c.gui.screen();
                var swatch = button(c, "Phantom Secondary Color");
                int side = swatch.getWidth() - 3 * Math.round(swatch.getWidth() / 52f);
                var change = mouse(swatch.getX() + swatch.getWidth() - side * .15, gui.height - side * .5, 1);
                String original = m.phantomAccent.value();
                gui.mouseClicked(change, false);
                gui.mouseReleased(change);
                if (original.equals(m.phantomAccent.value())) throw new AssertionError("Color wheel did not change accent");
                m.phantomAccent.set(original);
                gui.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
                var movement = button(c, "Movement");
                int x = movement.getX() + 5, y = movement.getY() + 5;
                gui.mouseClicked(mouse(x, y, 1), false);
                gui.mouseDragged(mouse(x - 70, y + 100, 1), -70, 100);
            });
            context.waitTicks(3);
            context.takeScreenshot("phantom-drag");
            context.runOnClient(c -> {
                var movement = button(c, "Movement");
                int x = movement.getX() + 5, y = movement.getY() + 5;
                c.gui.screen().mouseReleased(mouse(x - 70, y + 100, 1));
                if (button(c, "Movement").getX() >= movement.getX()) throw new AssertionError("Panel did not commit its drag");
                m.phantomPanel.set("#E8E8E8");
                ((ClickGui)c.gui.screen()).refreshWorkspace();
            });
            context.waitTicks(4);
            context.takeScreenshot("phantom-light");
            context.runOnClient(c -> {
                click(c, "Phantom", 1);
                click(c, "Skeet", 1);
                c.gui.screen().onClose();
                var layout = VibeFabric.HUD.toJson();
                var radar = layout.getAsJsonObject("hud.radar");
                radar.addProperty("shown", true);
                radar.getAsJsonObject("options").addProperty("Radar View", "Map");
                radar.getAsJsonObject("options").addProperty("Radar Markers", "Head");
                VibeFabric.HUD.fromJson(layout);
                m.visuals.fakePlayer.enabled().set("On");
            });
            context.waitTicks(42);
            context.runOnClient(c -> c.options.keyRight.setDown(true));
            context.waitTicks(14);
            context.takeScreenshot("qol-radar-map");
            context.runOnClient(c -> {
                c.options.keyRight.setDown(false);
                if (Math.abs(c.player.getX() - 30.5) < 1) throw new AssertionError("Radar test player did not move");
            });
            WorldGlowSmoke.verify(context, server);
        }
    }
}
