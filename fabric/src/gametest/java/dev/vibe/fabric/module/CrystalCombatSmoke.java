package dev.vibe.fabric.module;

import com.mojang.authlib.GameProfile;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.VibeHome;
import dev.vibe.inventory.InventorySlots;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;

public final class CrystalCombatSmoke {
    private CrystalCombatSmoke() { }

    public static void verify(ClientGameTestContext context) {
        verifyCategory(context);
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            session.getConnection().waitForChunksRender();
            var server = session.getServer();
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 120);
            server.runCommand("gamemode survival @a");
            verifyPearlBind(context, server);
            context.runOnClient(c -> {
                var editor = VibeFabric.MODULES.inventoryEditor;
                var layout = editor.layout();
                layout.set(InventorySlots.OFFHAND, InventoryEditor.Type.SHIELD);
                editor.save(layout);
            });
            for (String mode : List.of("Silent", "Basic", "Inventory")) {
                String source = mode.equals("Inventory") ? "inventory.2" : "hotbar.5";
                server.runCommand("clear @a");
                server.runCommand("item replace entity @a weapon.mainhand with minecraft:stick");
                server.runCommand("item replace entity @a weapon.offhand with minecraft:shield");
                server.runCommand("item replace entity @a " + source + " with minecraft:totem_of_undying");
                int slot = mode.equals("Inventory") ? 11 : 5;
                context.waitFor(c -> c.player.getInventory().getItem(slot).is(Items.TOTEM_OF_UNDYING)
                        && c.player.getOffhandItem().is(Items.SHIELD), 100);
                int selected = context.computeOnClient(c -> c.player.getInventory().getSelectedSlot());
                context.runOnClient(c -> {
                    var modules = VibeFabric.MODULES;
                    modules.combat.autoTotem.switching.mode.setValue(mode.equals("Basic") ? "Basic" : "Silent");
                    modules.combat.autoTotem.module.enabled().set("On");
                    if (modules.inventoryEditor.effectiveLayout(c.player).get(InventorySlots.OFFHAND)
                            != InventoryEditor.Type.TOTEM) throw new AssertionError("Offhand wasn't locked in Inventory Editor");
                });
                server.waitFor(s -> {
                    var player = s.getPlayerList().getPlayers().getFirst();
                    return player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) && player.getMainHandItem().is(Items.STICK);
                }, 100);
                context.waitFor(c -> c.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
                        && c.player.getInventory().getItem(slot).is(Items.SHIELD), 100);
                context.runOnClient(c -> {
                    if (c.player.getInventory().getSelectedSlot() != selected || !c.player.getMainHandItem().is(Items.STICK))
                        throw new AssertionError("AutoTotem left the original player slot selected incorrectly");
                    var modules = VibeFabric.MODULES;
                    modules.combat.autoTotem.module.enabled().set("Off");
                    if (modules.inventoryEditor.effectiveLayout(c.player).get(InventorySlots.OFFHAND)
                            != InventoryEditor.Type.SHIELD) throw new AssertionError("Original offhand rule wasn't restored");
                });
                VibeFabric.LOGGER.info("AutoTotem {} swapped the totem and restored the hand", mode);
            }

            server.runCommand("difficulty normal");
            verifyCrystalAura(context, server, "Basic", 30);
            verifyCrystalAura(context, server, "Silent", 46);
            verifySurround(context, server);
            verifySurroundBreaker(context, server, "Silent", 200, "west");
            verifySurroundBreaker(context, server, "Basic", 230, "north");
            verifyHoles(context, server);
            verifyEditorItems(context, server);
        }
    }

    private static void verifyCrystalAura(ClientGameTestContext context, TestServerContext server, String mode, int x) {
        server.runCommand("clear @a");
        server.runCommand("tp @a " + (x + .5) + " -60 30.5 -90 0");
        server.runCommand("setblock " + x + " -60 32 minecraft:obsidian");
        server.runCommand("effect give @a resistance 30 4 true");
        server.runCommand("attribute @a minecraft:explosion_knockback_resistance base set 1");
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:stick");
        server.runCommand("item replace entity @a hotbar.5 with minecraft:end_crystal");
        context.waitFor(c -> Math.abs(c.player.getX() - (x + .5)) < .01 && c.player.getYRot() == -90f
                && c.player.hasEffect(MobEffects.RESISTANCE)
                && c.player.getInventory().getItem(5).is(Items.END_CRYSTAL), 120);
        int selected = context.computeOnClient(c -> c.player.getInventory().getSelectedSlot());
        var target = server.computeOnServer(s -> {
            var profile = new GameProfile(UUID.randomUUID(), "Crystal" + mode);
            var player = new ServerPlayer(s, s.overworld(), profile, ClientInformation.createDefault());
            var connection = new ServerGamePacketListenerImpl(s, new Connection(PacketFlow.SERVERBOUND), player,
                    CommonListenerCookie.createInitial(profile, false));
            new ServerboundPlayerLoadedPacket().handle(connection);
            s.overworld().getGameRules().set(GameRules.PVP, true, s);
            player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            player.setPos(x + .5, -60, 34.5);
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            player.setHealth(1000);
            s.getPlayerList().broadcastAll(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(player)));
            s.overworld().addNewPlayer(player);
            return player;
        });
        var modules = VibeFabric.MODULES;
        var aura = modules.combat.crystalAura;
        context.waitFor(c -> c.level.getPlayerByUUID(target.getUUID()) != null, 100);
        context.runOnClient(c -> {
            modules.correction.set("Silent");
            modules.targets.players.set("On");
            aura.silentAim.set("On");
            aura.switching.mode.setValue(mode);
            aura.module.enabled().set("On");
        });
        try {
            server.waitFor(s -> target.getHealth() < 1000, 180);
            float health = server.computeOnServer(s -> {
                var player = s.getPlayerList().getPlayers().getFirst();
                if (!player.getInventory().getItem(5).isEmpty()
                        || !s.overworld().getEntitiesOfClass(EndCrystal.class, new AABB(player.blockPosition()).inflate(6)).isEmpty()) {
                    throw new AssertionError("CrystalAura " + mode + " did not use and detonate its crystal");
                }
                if (player.getInventory().getSelectedSlot() != selected || !player.getMainHandItem().is(Items.STICK)) {
                    throw new AssertionError("CrystalAura " + mode + " did not restore the server's selected slot");
                }
                return target.getHealth();
            });
            context.runOnClient(c -> {
                if (c.player.getYRot() != -90f || c.player.getXRot() != 0f
                        || c.player.getInventory().getSelectedSlot() != selected) {
                    throw new AssertionError("CrystalAura " + mode + " moved the camera or did not restore the local slot");
                }
            });
            VibeFabric.LOGGER.info("CrystalAura {} with MoveFix Silent detonated its crystal and restored the slot (target health 1000 -> {})",
                    mode, health);
        } finally {
            context.runOnClient(c -> aura.module.enabled().set("Off"));
            server.runOnServer(s -> target.discard());
        }
    }

    /** Every theme has to show the category, its icon and its modules. */
    private static void verifyCategory(ClientGameTestContext context) {
        var modules = VibeFabric.MODULES;
        String theme = context.computeOnClient(c -> modules.theme.value());
        for (String name : modules.theme.choices()) {
            context.runOnClient(c -> {
                modules.theme.set(name);
                c.gui.setScreen(new ClickGui(new VibeHome()));
            });
            context.waitTicks(4);
            // Narrow windows scroll their tabs, so move along until the category can be opened.
            for (int step = 0; step < 12 && !context.computeOnClient(c -> press(c, "Auto Totem", false)); step++) {
                if (!context.computeOnClient(c -> press(c, "Crystal PVP", true)) || step % 2 == 1)
                    context.runOnClient(c -> press(c, "\u203a", true));
                context.waitTicks(3);
            }
            context.runOnClient(c -> {
                if (!press(c, "Auto Totem", false)) throw new AssertionError(name + " doesn't show the Crystal PVP modules");
            });
            context.takeScreenshot("crystal-category-" + name.toLowerCase(java.util.Locale.ROOT).replace(" ", ""));
        }
        context.runOnClient(c -> {
            modules.theme.set(theme);
            c.gui.setScreen(new VibeHome());
        });
        context.waitTicks(2);
    }

    /** Finds a button by its label and optionally clicks it. */
    private static boolean press(net.minecraft.client.Minecraft client, String label, boolean click) {
        var button = client.gui.screen().children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(b -> b.getMessage().getString().equalsIgnoreCase(label)).findFirst().orElse(null);
        if (button == null || !click) return button != null;
        var event = new MouseButtonEvent(button.getX() + button.getWidth() / 2.0, button.getY() + button.getHeight() / 2.0,
                new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0));
        client.gui.screen().mouseClicked(event, false);
        client.gui.screen().mouseReleased(event);
        return true;
    }

    private static void verifySurround(ClientGameTestContext context, TestServerContext server) {
        var surround = VibeFabric.MODULES.combat.surround;
        // Centred on one block, across four blocks with and without centring, and without turning the player.
        ring(context, server, "Silent", 70.5, 30.5, true, true, 4);
        ring(context, server, "Basic", 80.02, 30.02, true, true, 4);
        ring(context, server, "Silent", 90.0, 30.0, false, true, 8);
        ring(context, server, "Silent", 100.5, 30.5, true, false, 4);
        // A broken block is replaced while the module stays on.
        context.runOnClient(c -> surround.module.enabled().set("On"));
        server.runCommand("setblock 101 -60 30 minecraft:air");
        server.waitFor(s -> s.overworld().getBlockState(new BlockPos(101, -60, 30)).is(Blocks.OBSIDIAN), 60);
        // A crystal standing in the ring is broken before its cell is filled.
        // The blast would otherwise take the grass floor and the player with it.
        server.runCommand("fill 96 -61 26 105 -61 35 minecraft:bedrock");
        server.runCommand("setblock 101 -60 30 minecraft:air");
        context.runOnClient(c -> surround.module.enabled().set("Off"));
        server.waitFor(s -> s.overworld().getBlockState(new BlockPos(101, -60, 30)).isAir(), 60);
        server.runCommand("effect give @a resistance 60 4 true");
        server.runCommand("summon minecraft:end_crystal 101.5 -60 30.5 {ShowBottom:0b}");
        context.waitFor(c -> !c.level.getEntitiesOfClass(EndCrystal.class, c.player.getBoundingBox().inflate(3)).isEmpty(), 60);
        context.runOnClient(c -> surround.module.enabled().set("On"));
        server.waitFor(s -> s.overworld().getEntitiesOfClass(EndCrystal.class, new AABB(new BlockPos(101, -60, 30)).inflate(2)).isEmpty()
                && s.overworld().getBlockState(new BlockPos(101, -60, 30)).is(Blocks.OBSIDIAN), 100);
        context.getInput().holdKeyFor(options -> options.keyJump, 3);
        context.waitTicks(2);
        context.runOnClient(c -> {
            if (surround.module.active()) throw new AssertionError("Surround stayed on after a jump");
        });
        VibeFabric.LOGGER.info("Surround refilled its ring, cleared a crystal and turned off on jump");
    }

    /** Every wall is obsidian, but a crystal only fits outside the one with an obsidian floor. */
    private static void verifySurroundBreaker(ClientGameTestContext context, TestServerContext server, String mode, int x, String weak) {
        server.runCommand("clear @a");
        server.runCommand("fill " + (x - 4) + " -61 26 " + (x + 4) + " -61 34 minecraft:stone");
        server.runCommand("fill " + (x - 1) + " -60 29 " + (x + 1) + " -60 31 minecraft:obsidian");
        server.runCommand("setblock " + x + " -60 30 minecraft:air");
        var expected = weak.equals("west") ? new BlockPos(x - 1, -60, 30) : new BlockPos(x, -60, 29);
        server.runCommand("setblock " + expected.getX() + " -61 " + expected.getZ() + " minecraft:obsidian");
        server.runCommand("tp @a " + (x - 1.5) + " -60 27.5 -90 0");
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:stick");
        server.runCommand("item replace entity @a hotbar.4 with minecraft:netherite_pickaxe[enchantments={efficiency:5}]");
        var target = server.computeOnServer(s -> {
            var profile = new GameProfile(UUID.randomUUID(), "Hole" + mode);
            var player = new ServerPlayer(s, s.overworld(), profile, ClientInformation.createDefault());
            var connection = new ServerGamePacketListenerImpl(s, new Connection(PacketFlow.SERVERBOUND), player,
                    CommonListenerCookie.createInitial(profile, false));
            new ServerboundPlayerLoadedPacket().handle(connection);
            player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            player.setPos(x + .5, -60, 30.5);
            s.getPlayerList().broadcastAll(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(player)));
            s.overworld().addNewPlayer(player);
            return player;
        });
        var modules = VibeFabric.MODULES;
        var breaker = modules.combat.surroundBreaker;
        try {
            context.waitFor(c -> c.level.getPlayerByUUID(target.getUUID()) != null && Math.abs(c.player.getX() - x + 1.5) < .01
                    && c.player.getInventory().getItem(4).is(Items.NETHERITE_PICKAXE), 120);
            context.waitTicks(10);
            context.runOnClient(c -> {
                modules.targets.players.set("On");
                breaker.switching.mode.setValue(mode);
                breaker.disableAfter.set("On");
                breaker.module.enabled().set("On");
            });
            context.waitTicks(15);
            context.takeScreenshot("surround-breaker-" + mode.toLowerCase(java.util.Locale.ROOT));
            context.waitFor(c -> !breaker.module.active(), 200);
            context.waitTicks(5);
            server.runOnServer(s -> {
                for (BlockPos wall : List.of(new BlockPos(x - 1, -60, 30), new BlockPos(x + 1, -60, 30),
                        new BlockPos(x, -60, 29), new BlockPos(x, -60, 31)))
                    if (s.overworld().getBlockState(wall).isAir() != wall.equals(expected))
                        throw new AssertionError("Surround Breaker " + mode + " should only have opened " + expected + ", but " + wall
                                + " is " + s.overworld().getBlockState(wall));
                if (s.getPlayerList().getPlayers().getFirst().getInventory().getSelectedSlot() != 0)
                    throw new AssertionError("Surround Breaker did not restore the server slot");
            });
            context.runOnClient(c -> {
                if (Math.abs(net.minecraft.util.Mth.wrapDegrees(c.player.getYRot()) + 90) > .001f || c.player.getXRot() != 0)
                    throw new AssertionError("Surround Breaker moved the camera");
            });
            VibeFabric.LOGGER.info("Surround Breaker {} opened the weak side", mode);
        } finally {
            context.runOnClient(c -> breaker.module.enabled().set("Off"));
            server.runOnServer(s -> target.discard());
        }
    }

    private static void verifyHoles(ClientGameTestContext context, TestServerContext server) {
        int x = 260;
        server.runCommand("tp @a " + (x + .5) + " -58 24.5 0 35");
        server.runCommand("fill " + (x - 6) + " -61 24 " + (x + 6) + " -59 36 minecraft:stone");
        // Bedrock, obsidian, mixed, a double hole, one with a stone wall and one that is covered.
        String[] walls = {"bedrock", "obsidian", "bedrock", "obsidian", "obsidian", "obsidian"};
        int[][] cells = {{x - 4, 28}, {x, 28}, {x + 4, 28}, {x - 4, 33}, {x + 1, 33}, {x + 4, 33}};
        for (int i = 0; i < cells.length; i++) {
            int cx = cells[i][0], cz = cells[i][1], end = i == 3 ? cx + 1 : cx;
            server.runCommand("fill " + (cx - 1) + " -60 " + (cz - 1) + " " + (end + 1) + " -59 " + (cz + 1) + " minecraft:" + walls[i]);
            server.runCommand("fill " + cx + " -59 " + cz + " " + end + " -59 " + cz + " minecraft:air");
        }
        server.runCommand("setblock " + (x + 4) + " -59 27 minecraft:obsidian");
        server.runCommand("setblock " + x + " -59 33 minecraft:stone");
        server.runCommand("setblock " + (x + 4) + " -57 33 minecraft:stone");
        var esp = VibeFabric.MODULES.combat.holeEsp;
        context.runOnClient(c -> {
            esp.range.set("16");
            esp.module.enabled().set("On");
        });
        context.waitFor(c -> Math.abs(c.player.getX() - x - .5) < .01
                && c.level.getBlockState(new BlockPos(x + 4, -57, 33)).is(Blocks.STONE), 100);
        context.waitTicks(20);
        context.takeScreenshot("hole-esp");
        context.runOnClient(c -> {
            var found = esp.holes();
            var bedrock = found.stream().filter(HoleEspModule.Hole::bedrock).toList();
            if (found.size() != 4 || bedrock.size() != 1 || !bedrock.getFirst().cells().equals(new AABB(new BlockPos(x - 4, -59, 28)))
                    || found.stream().noneMatch(hole -> hole.cells().getXsize() == 2 && hole.cells().minX == x - 4))
                throw new AssertionError("Hole ESP found " + found);
            esp.module.enabled().set("Off");
        });
        VibeFabric.LOGGER.info("Hole ESP separated bedrock, obsidian, double, breakable and covered holes");
    }

    private static void verifyEditorItems(ClientGameTestContext context, TestServerContext server) {
        var items = java.util.Map.of(InventoryEditor.Type.END_CRYSTAL, "end_crystal", InventoryEditor.Type.OBSIDIAN, "obsidian",
                InventoryEditor.Type.RESPAWN_ANCHOR, "respawn_anchor", InventoryEditor.Type.GLOWSTONE, "glowstone",
                InventoryEditor.Type.ENDER_CHEST, "ender_chest", InventoryEditor.Type.EXPERIENCE_BOTTLE, "experience_bottle");
        var types = List.copyOf(items.keySet());
        server.runCommand("clear @a");
        for (int i = 0; i < types.size(); i++)
            server.runCommand("item replace entity @a inventory." + i + " with minecraft:" + items.get(types.get(i)) + " 4");
        context.waitFor(c -> c.player.getInventory().getItem(9 + types.size() - 1).getCount() == 4, 100);
        context.runOnClient(c -> {
            var editor = VibeFabric.MODULES.inventoryEditor;
            String saved = editor.layout().encode();
            var layout = new InventorySlots<InventoryEditor.Type>(InventoryEditor.Type::repeatable);
            // A general block slot must leave the crystal blocks to their own slots.
            layout.set(8, InventoryEditor.Type.BLOCK);
            for (int i = 0; i < types.size(); i++) layout.set(i, types.get(i));
            var plan = InventoryAutomationModules.inventoryPlan(c.player, layout, false);
            for (int i = 0; i < types.size(); i++) {
                int from = 9 + i, to = 36 + i;
                if (plan.moves().stream().noneMatch(move -> move.source() == from && move.destination() == to))
                    throw new AssertionError(types.get(i) + " wasn't moved to its slot: " + plan);
            }
            if (plan.moves().size() != types.size()) throw new AssertionError("Unexpected moves: " + plan);
            var general = new InventorySlots<InventoryEditor.Type>(InventoryEditor.Type::repeatable);
            general.set(8, InventoryEditor.Type.BLOCK);
            if (InventoryAutomationModules.inventoryPlan(c.player, general, false).moves().size() != 1)
                throw new AssertionError("A general block slot no longer takes obsidian");
            editor.save(layout);
            c.gui.setScreen(new dev.vibe.fabric.screen.InventoryEditorScreen(null));
            VibeFabric.LOGGER.info("Inventory Editor sorted the crystal items, previous layout {}", saved);
        });
        context.waitTicks(5);
        context.takeScreenshot("inventory-editor-crystal-items");
        context.runOnClient(c -> c.gui.screen().onClose());
    }

    private static void ring(ClientGameTestContext context, TestServerContext server, String mode, double x, double z,
                             boolean center, boolean rotate, int blocks) {
        var surround = VibeFabric.MODULES.combat.surround;
        server.runCommand("clear @a");
        server.runCommand("tp @a " + x + " -60 " + z + " -90 0");
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:stick");
        server.runCommand("item replace entity @a hotbar.5 with minecraft:obsidian 16");
        context.waitFor(c -> Math.abs(c.player.getX() - x) < .01 && c.player.getYRot() == -90f && c.player.onGround()
                && c.player.getInventory().getItem(5).getCount() == 16, 120);
        context.waitTicks(10);
        context.runOnClient(c -> {
            VibeFabric.MODULES.correction.set("Silent");
            surround.center.set(center ? "On" : "Off");
            surround.rotate.set(rotate ? "On" : "Off");
            surround.switching.mode.setValue(mode);
            surround.disableWhenDone.set("On");
            surround.module.enabled().set("On");
        });
        context.waitFor(c -> !surround.module.active(), 160);
        context.waitTicks(5);
        server.runOnServer(s -> {
            var player = s.getPlayerList().getPlayers().getFirst();
            var box = player.getBoundingBox();
            int placed = 0;
            for (BlockPos pos : BlockPos.betweenClosed(player.blockPosition().offset(-3, -1, -3), player.blockPosition().offset(3, 2, 3)))
                if (s.overworld().getBlockState(pos).is(Blocks.OBSIDIAN)) {
                    if (pos.getY() != -60) throw new AssertionError("Surround placed a block at " + pos);
                    placed++;
                }
            int left = player.getInventory().countItem(Items.OBSIDIAN);
            if (placed != blocks || left != 16 - blocks)
                throw new AssertionError("Surround " + mode + " placed " + placed + " blocks and kept " + left + " at " + box);
            if (player.getInventory().getSelectedSlot() != 0 || !player.getMainHandItem().is(Items.STICK))
                throw new AssertionError("Surround did not restore the server slot");
        });
        context.runOnClient(c -> {
            surround.disableWhenDone.set("Off");
            // MoveFix may add whole turns while it returns to the camera.
            float yaw = net.minecraft.util.Mth.wrapDegrees(c.player.getYRot());
            if (Math.abs(yaw + 90) > .001f || c.player.getXRot() != 0f || c.player.getInventory().getSelectedSlot() != 0)
                throw new AssertionError("Surround moved the camera to " + yaw + "/" + c.player.getXRot()
                        + " or the slot to " + c.player.getInventory().getSelectedSlot());
        });
        context.takeScreenshot("surround-" + blocks + "-" + (int)x);
        VibeFabric.LOGGER.info("Surround {} placed {} blocks (center {}, rotate {})", mode, blocks, center, rotate);
    }

    private static void verifyPearlBind(ClientGameTestContext context, TestServerContext server) {
        var pearlBind = VibeFabric.MODULES.combat.pearlBind;
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:stick");
        context.runOnClient(c -> {
            pearlBind.module.enabled().set("On");
            if (pearlBind.module.active()) throw new AssertionError("PearlBind stayed enabled without a pearl");
        });
        for (String mode : List.of("Silent", "Basic")) {
            server.runCommand("item replace entity @a hotbar.5 with minecraft:ender_pearl 2");
            context.waitFor(c -> c.player.getInventory().getItem(5).getCount() == 2, 100);
            int selected = context.computeOnClient(c -> c.player.getInventory().getSelectedSlot());
            context.runOnClient(c -> {
                pearlBind.switching.mode.setValue(mode);
                pearlBind.module.enabled().set("On");
                if (pearlBind.module.active() || c.player.getInventory().getSelectedSlot() != selected) {
                    throw new AssertionError("PearlBind did not turn off and restore the slot in " + mode);
                }
            });
            server.waitFor(s -> {
                var player = s.getPlayerList().getPlayers().getFirst();
                return player.getInventory().getItem(5).getCount() == 1 && player.getMainHandItem().is(Items.STICK)
                        && !s.overworld().getEntitiesOfClass(ThrownEnderpearl.class,
                            new AABB(player.blockPosition()).inflate(20)).isEmpty();
            }, 100);
            server.runOnServer(s -> {
                var player = s.getPlayerList().getPlayers().getFirst();
                for (var pearl : s.overworld().getEntitiesOfClass(ThrownEnderpearl.class,
                        new AABB(player.blockPosition()).inflate(20))) pearl.discard();
            });
            server.waitFor(s -> {
                var player = s.getPlayerList().getPlayers().getFirst();
                return !player.getCooldowns().isOnCooldown(player.getInventory().getItem(5));
            }, 100);
            context.waitFor(c -> !c.player.getCooldowns().isOnCooldown(c.player.getInventory().getItem(5)), 100);
            if (server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getInventory().getItem(5).getCount()) != 1) {
                throw new AssertionError("PearlBind threw more than one pearl in " + mode);
            }
            VibeFabric.LOGGER.info("PearlBind {} threw one pearl, restored the hotbar and turned off", mode);
        }
    }
}
