package dev.vibe.fabric.module;

import com.mojang.authlib.GameProfile;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.InventorySlots;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.gamerules.GameRules;

public final class SmpModulesSmoke {
    private static java.util.function.Consumer<net.minecraft.client.Minecraft> counter = client -> { };

    private SmpModulesSmoke() { }

    public static void verify(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            session.getConnection().waitForChunksRender();
            var server = session.getServer();
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 120);
            server.runCommand("gamemode survival @a");
            server.runCommand("difficulty normal");
            server.runCommand("effect give @a resistance infinite 4 true");
            context.runOnClient(c -> VibeFabric.MODULES.correction.set("Silent"));
            net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> counter.accept(client));
            chestOptions(context, server);
            elytra(context, server, "Hotbar", "Silent", "Spoof");
            elytra(context, server, "Hotbar", "Basic", "Spoof");
            elytra(context, server, "Inventory", "Silent", "Open Inventory");
            elytra(context, server, "Inventory", "Silent", "Spoof");
            farm(context, server, "Silent", 100);
            farm(context, server, "Basic", 140);
            otherCrops(context, server);
            anchor(context, server, "Silent", 200, 2);
            anchor(context, server, "Basic", 230, 1);
            areaMiner(context, server, "Silent", 300);
            areaMiner(context, server, "Basic", 330);
        }
    }

    private static ServerPlayer self(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

    private static void elytra(ClientGameTestContext context, TestServerContext server, String method, String switching, String inventory) {
        server.runCommand("clear @a");
        server.runCommand("item replace entity @a armor.chest with minecraft:diamond_chestplate");
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:stick");
        boolean hotbar = method.equals("Hotbar");
        int slot = hotbar ? 4 : 13;
        server.runCommand("item replace entity @a " + (hotbar ? "hotbar.4" : "inventory.4") + " with minecraft:elytra");
        context.waitFor(c -> c.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE)
                && c.player.getInventory().getItem(slot).is(Items.ELYTRA), 100);
        int chest = InventorySlots.fromContainerSlot(6);
        var swap = VibeFabric.MODULES.movement.elytraSwap;
        context.runOnClient(c -> {
            var layout = VibeFabric.MODULES.inventoryEditor.layout();
            layout.set(chest, InventoryEditor.Type.CHESTPLATE);
            layout.set(8, InventoryEditor.Type.ELYTRA);
            VibeFabric.MODULES.inventoryEditor.save(layout);
            swap.method.set(method);
            swap.switching.mode.setValue(switching);
            swap.inventoryMode.set(inventory);
        });
        for (Item[] pair : new Item[][]{{Items.ELYTRA, Items.DIAMOND_CHESTPLATE}, {Items.DIAMOND_CHESTPLATE, Items.ELYTRA}}) {
            context.runOnClient(c -> swap.module.enabled().set("On"));
            if (inventory.equals("Open Inventory") && !hotbar) context.waitFor(c -> c.gui.screen() instanceof InventoryScreen, 40);
            context.waitFor(c -> !swap.module.active(), 120);
            context.waitTicks(5);
            server.runOnServer(s -> {
                var player = self(s);
                if (!player.getItemBySlot(EquipmentSlot.CHEST).is(pair[0]) || !player.getInventory().getItem(slot).is(pair[1])
                        || !player.getMainHandItem().is(Items.STICK) || !player.containerMenu.getCarried().isEmpty())
                    throw new AssertionError("Elytra Swap " + method + "/" + switching + "/" + inventory + " left "
                            + player.getItemBySlot(EquipmentSlot.CHEST) + " worn and " + player.getInventory().getItem(slot) + " stored");
            });
            context.runOnClient(c -> {
                var rule = VibeFabric.MODULES.inventoryEditor.layout().get(chest);
                var expected = pair[0] == Items.ELYTRA ? InventoryEditor.Type.ELYTRA : InventoryEditor.Type.CHESTPLATE;
                var stored = VibeFabric.MODULES.inventoryEditor.layout().get(8);
                if (stored != (expected == InventoryEditor.Type.ELYTRA ? InventoryEditor.Type.CHESTPLATE : InventoryEditor.Type.ELYTRA))
                    throw new AssertionError("Elytra Swap left " + stored + " as the stored rule");
                if (rule != expected || c.gui.screen() != null || c.player.getInventory().getSelectedSlot() != 0)
                    throw new AssertionError("Elytra Swap left rule " + rule + " and screen " + c.gui.screen());
            });
        }
        VibeFabric.LOGGER.info("Elytra Swap {}/{}/{} swapped both ways, updated the editor and turned off", method, switching, inventory);
    }

    /** A buried pit with a cave below, a chest and a lava pocket, then a block on a pillar that is out of reach. */
    private static void areaMiner(ClientGameTestContext context, TestServerContext server, String mode, int x) {
        server.runCommand("clear @a");
        server.runCommand("tp @a " + (x - 6.5) + " -60 38.5 180 0");
        context.waitFor(c -> Math.abs(c.player.getX() - x + 6.5) < .1 && c.player.onGround(), 200);
        server.waitFor(s -> s.overworld().isLoaded(new BlockPos(x - 4, -61, 36)) && s.overworld().isLoaded(new BlockPos(x + 12, -61, 52))
                && s.overworld().isLoaded(new BlockPos(x + 12, -61, 36)) && s.overworld().isLoaded(new BlockPos(x - 4, -61, 52)), 200);
        server.runCommand("fill " + (x - 4) + " -61 36 " + (x + 12) + " -53 52 minecraft:stone");
        server.runCommand("fill " + (x + 1) + " -53 42 " + (x + 3) + " -53 44 minecraft:dirt");
        server.runCommand("setblock " + (x + 6) + " -55 46 minecraft:chest");
        server.runCommand("setblock " + (x + 8) + " -54 40 minecraft:lava");
        server.runCommand("setblock " + (x + 3) + " -44 43 minecraft:stone");
        server.runCommand("tp @a " + (x - 1.5) + " -52 38.5 180 0");
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:stick");
        server.runCommand("item replace entity @a hotbar.2 with minecraft:netherite_pickaxe[enchantments={efficiency:5}]");
        server.runCommand("item replace entity @a hotbar.3 with minecraft:netherite_shovel[enchantments={efficiency:5}]");
        context.waitFor(c -> Math.abs(c.player.getX() - x + 1.5) < .1 && c.player.onGround()
                && c.player.getInventory().getItem(3).is(Items.NETHERITE_SHOVEL)
                && c.level.getBlockState(new BlockPos(x + 3, -44, 43)).is(Blocks.STONE), 200);
        var miner = VibeFabric.MODULES.areaMiner;
        // Two real clicks mark the corners. They must not break anything.
        context.runOnClient(c -> {
            miner.switching.mode.setValue(mode);
            miner.pauseFull.set("Off");
            miner.module.enabled().set("On");
            c.player.setYRot(180);
            c.player.setXRot(90);
        });
        context.waitTicks(3);
        context.getInput().holdKeyFor(options -> options.keyAttack, 5);
        context.waitTicks(3);
        BlockPos clicked = new BlockPos(x - 2, -53, 38);
        server.runOnServer(s -> {
            if (!s.overworld().getBlockState(clicked).is(Blocks.STONE)) throw new AssertionError("Marking a corner broke the block");
        });
        context.runOnClient(c -> {
            if (!miner.module.active() || !miner.blocksAttack(c)) throw new AssertionError("Area Miner isn't waiting for the second corner");
            miner.clear();
            miner.setCorner(c, true, new BlockPos(x, -53, 40));
            miner.setCorner(c, false, new BlockPos(x + 8, -56, 46));
            c.player.setYRot(-60);
            c.player.setXRot(35);
        });
        int ticks = 0;
        boolean pictured = false;
        while (context.computeOnClient(c -> miner.module.active())) {
            context.waitTicks(5);
            ticks += 5;
            if (!pictured && ticks > 60) {
                pictured = true;
                context.takeScreenshot("area-miner-" + mode.toLowerCase());
            }
            if (ticks > 6000) {
                context.takeScreenshot("area-miner-stuck");
                throw new AssertionError("Area Miner " + mode + " did not finish. " + areaLeft(server, x));
            }
        }
        context.waitTicks(5);
        String left = areaLeft(server, x);
        server.runOnServer(s -> {
            var level = s.overworld();
            var lava = new BlockPos(x + 8, -54, 40);
            for (BlockPos pos : BlockPos.betweenClosed(x, -56, 40, x + 8, -53, 46)) {
                boolean kept = pos.equals(new BlockPos(x + 6, -55, 46)) || pos.distManhattan(lava) <= 1 && !pos.equals(lava.above());
                if (!kept && !level.getBlockState(pos).isAir()) throw new AssertionError("Area Miner " + mode + " left " + left);
            }
            if (!level.getBlockState(lava).is(Blocks.LAVA)) throw new AssertionError("Area Miner released the lava");
            if (!level.getBlockState(new BlockPos(x + 6, -55, 46)).is(Blocks.CHEST)) throw new AssertionError("Area Miner broke the chest");
            for (BlockPos pos : BlockPos.betweenClosed(x - 1, -57, 39, x + 9, -53, 47))
                if ((pos.getX() < x || pos.getX() > x + 8 || pos.getZ() < 40 || pos.getZ() > 46 || pos.getY() < -56)
                        && level.getBlockState(pos).isAir()) throw new AssertionError("Area Miner dug outside at " + pos);
            if (self(s).getInventory().getSelectedSlot() != 0) throw new AssertionError("Area Miner kept another slot");
        });
        VibeFabric.LOGGER.info("Area Miner {} cleared the pit in {} ticks and left {}", mode, ticks, left);
        // Unreachable blocks end the run instead of stalling it.
        context.runOnClient(c -> {
            miner.setCorner(c, true, new BlockPos(x + 3, -44, 43));
            miner.setCorner(c, false, new BlockPos(x + 3, -44, 43));
            miner.module.enabled().set("On");
        });
        context.waitFor(c -> !miner.module.active(), 400);
    }

    private static String areaLeft(TestServerContext server, int x) {
        return server.computeOnServer(s -> {
            var out = new StringBuilder("player " + self(s).position() + ": ");
            for (BlockPos pos : BlockPos.betweenClosed(x, -56, 40, x + 8, -53, 46))
                if (!s.overworld().getBlockState(pos).isAir())
                    out.append(pos.toShortString()).append('=').append(s.overworld().getBlockState(pos).getBlock()).append(' ');
            return out.toString();
        });
    }

    private static void farm(ClientGameTestContext context, TestServerContext server, String mode, int x) {
        server.runCommand("clear @a");
        server.runCommand("kill @e[type=item]");
        // Two beds with a path between them. The player starts twelve blocks away.
        server.runCommand("fill " + x + " -61 40 " + (x + 8) + " -61 44 minecraft:farmland[moisture=7]");
        server.runCommand("fill " + x + " -61 42 " + (x + 8) + " -61 42 minecraft:water");
        server.runCommand("fill " + x + " -60 40 " + (x + 8) + " -60 41 minecraft:wheat[age=7]");
        server.runCommand("fill " + x + " -60 43 " + (x + 8) + " -60 44 minecraft:carrots[age=7]");
        server.runCommand("setblock " + (x + 2) + " -60 40 minecraft:wheat[age=3]");
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:stick");
        server.runCommand("item replace entity @a hotbar.3 with minecraft:wheat_seeds 32");
        server.runCommand("item replace entity @a hotbar.4 with minecraft:carrot 32");
        server.runCommand("tp @a " + (x + .5) + " -60 28.5 180 0");
        context.waitFor(c -> Math.abs(c.player.getX() - x - .5) < .1 && c.player.getInventory().getItem(4).is(Items.CARROT)
                && c.level.getBlockState(new BlockPos(x, -60, 44)).is(Blocks.CARROTS), 120);
        var farm = VibeFabric.MODULES.autoFarm;
        context.runOnClient(c -> {
            farm.switching.mode.setValue(mode);
            farm.module.enabled().set("On");
        });
        int[] ticks = {0}, switches = {0}, last = {0};
        counter = client -> {
            int slot = client.player == null ? last[0] : HotbarSwitches.selectedSlot(client);
            if (slot != last[0]) switches[0]++;
            last[0] = slot;
        };
        boolean[] pictured = {false};
        while (server.computeOnServer(s -> {
            for (BlockPos pos : BlockPos.betweenClosed(x, -60, 40, x + 8, -60, 44)) {
                if (pos.getZ() == 42) continue;
                var state = s.overworld().getBlockState(pos);
                if (!(state.getBlock() instanceof CropBlock crop) || crop.isMaxAge(state)) return true;
            }
            return false;
        })) {
            context.waitTicks(5);
            ticks[0] += 5;
            if (!pictured[0] && context.computeOnClient(c -> MoveFix.ownsForcedMovement("auto_farm"))) {
                pictured[0] = true;
                context.takeScreenshot("auto-farm-path-" + mode.toLowerCase());
            }
            if (ticks[0] > 2400) {
                context.takeScreenshot("auto-farm-stuck");
                String left = server.computeOnServer(s -> {
                    var out = new StringBuilder("player " + self(s).position() + ": ");
                    for (BlockPos pos : BlockPos.betweenClosed(x, -60, 40, x + 8, -60, 44))
                        out.append(pos.toShortString()).append('=').append(s.overworld().getBlockState(pos)).append(' ');
                    return out.toString();
                });
                throw new AssertionError("Auto Farm " + mode + " did not finish. " + left);
            }
        }
        server.runOnServer(s -> {
            for (int cx = x; cx <= x + 8; cx++) for (int z : new int[]{40, 41, 43, 44}) {
                var soil = s.overworld().getBlockState(new BlockPos(cx, -61, z));
                var crop = s.overworld().getBlockState(new BlockPos(cx, -60, z));
                if (!(soil.getBlock() instanceof FarmlandBlock)) throw new AssertionError("Auto Farm trampled farmland");
                if (!crop.is(z < 42 ? Blocks.WHEAT : Blocks.CARROTS)) throw new AssertionError("Wrong crop replanted: " + crop);
            }
        });
        if (!pictured[0]) throw new AssertionError("Auto Farm never walked");
        context.waitTicks(120);
        int wheat = server.computeOnServer(s -> self(s).getInventory().countItem(Items.WHEAT));
        context.runOnClient(c -> {
            farm.module.enabled().set("Off");
            if (Math.abs(net.minecraft.util.Mth.wrapDegrees(c.player.getYRot() - 180)) > .01 || c.player.getInventory().getSelectedSlot() != 0)
                throw new AssertionError("Auto Farm moved the camera or kept another slot: " + c.player.getYRot());
        });
        counter = client -> { };
        if (last[0] != 0) throw new AssertionError("Auto Farm still holds slot " + last[0] + " after finishing, " + switches[0] + " switches");
        if (switches[0] > 16) throw new AssertionError("Auto Farm switched items " + switches[0] + " times for 35 crops");
        if (wheat < 9) throw new AssertionError("Auto Farm collected only " + wheat + " wheat");
        VibeFabric.LOGGER.info("Auto Farm {} harvested and replanted 35 crops in {} ticks with {} item switches and collected {} wheat",
                mode, ticks[0], switches[0], wheat);
    }

    private static void otherCrops(ClientGameTestContext context, TestServerContext server) {
        int x = 170;
        server.runCommand("clear @a");
        server.runCommand("tp @a " + (x + .5) + " -60 40.5 0 0");
        server.runCommand("setblock " + (x + 2) + " -61 40 minecraft:soul_sand");
        server.runCommand("setblock " + (x + 2) + " -60 40 minecraft:nether_wart[age=3]");
        server.runCommand("setblock " + (x - 3) + " -60 40 minecraft:jungle_log");
        server.runCommand("setblock " + (x - 2) + " -60 40 minecraft:cocoa[age=2,facing=west]");
        server.runCommand("setblock " + x + " -60 43 minecraft:sweet_berry_bush[age=3]");
        server.runCommand("setblock " + (x + 2) + " -61 43 minecraft:water");
        server.runCommand("setblock " + (x + 2) + " -60 42 minecraft:sugar_cane");
        server.runCommand("setblock " + (x + 2) + " -59 42 minecraft:sugar_cane");
        server.runCommand("setblock " + (x + 2) + " -58 42 minecraft:sugar_cane");
        server.runCommand("setblock " + (x - 2) + " -61 38 minecraft:farmland[moisture=7]");
        server.runCommand("setblock " + (x - 1) + " -60 38 minecraft:pumpkin");
        server.runCommand("setblock " + (x - 2) + " -60 38 minecraft:attached_pumpkin_stem[facing=east]");
        // No stem faces this one, so it belongs to a build.
        server.runCommand("setblock " + (x + 1) + " -60 37 minecraft:pumpkin");
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:bone_meal 8");
        server.runCommand("item replace entity @a hotbar.1 with minecraft:nether_wart 4");
        server.runCommand("item replace entity @a hotbar.2 with minecraft:cocoa_beans 4");
        context.waitFor(c -> c.player.getInventory().getItem(2).is(Items.COCOA_BEANS)
                && c.level.getBlockState(new BlockPos(x + 1, -60, 37)).is(Blocks.PUMPKIN), 120);
        var farm = VibeFabric.MODULES.autoFarm;
        context.runOnClient(c -> {
            farm.crops.set("Nether Wart,Cocoa Beans,Sweet Berries,Sugar Cane,Pumpkins");
            farm.pathfinding.set("Off");
            farm.switching.mode.setValue("Silent");
            farm.module.enabled().set("On");
        });
        context.waitTicks(200);
        context.takeScreenshot("auto-farm-other-crops");
        context.runOnClient(c -> {
            farm.module.enabled().set("Off");
            farm.pathfinding.set("On");
        });
        server.runOnServer(s -> {
            var level = s.overworld();
            var wart = level.getBlockState(new BlockPos(x + 2, -60, 40));
            var cocoa = level.getBlockState(new BlockPos(x - 2, -60, 40));
            var berries = level.getBlockState(new BlockPos(x, -60, 43));
            String state = wart + " " + cocoa + " " + berries;
            if (!wart.is(Blocks.NETHER_WART) || FarmCrop.ripe(level, new BlockPos(x + 2, -60, 40), wart) != null
                    || !cocoa.is(Blocks.COCOA) || FarmCrop.ripe(level, new BlockPos(x - 2, -60, 40), cocoa) != null
                    || !berries.is(Blocks.SWEET_BERRY_BUSH) || FarmCrop.ripe(level, new BlockPos(x, -60, 43), berries) != null)
                throw new AssertionError("Auto Farm left " + state);
            if (!level.getBlockState(new BlockPos(x + 2, -60, 42)).is(Blocks.SUGAR_CANE)
                    || !level.getBlockState(new BlockPos(x + 2, -59, 42)).isAir()) throw new AssertionError("Sugar cane cut wrongly");
            if (!level.getBlockState(new BlockPos(x - 1, -60, 38)).isAir()
                    || !level.getBlockState(new BlockPos(x + 1, -60, 37)).is(Blocks.PUMPKIN)) throw new AssertionError("Wrong pumpkin broken");
            if (self(s).getInventory().countItem(Items.BONE_MEAL) != 8) throw new AssertionError("Bone meal was used on the bush");
        });
        VibeFabric.LOGGER.info("Auto Farm handled wart, cocoa, berries, cane and pumpkins");
    }

    private static void anchor(ClientGameTestContext context, TestServerContext server, String mode, int x, int amount) {
        server.runCommand("clear @a");
        server.runCommand("gamerule minecraft:block_drops false");
        server.runCommand("tp @a " + (x + .5) + " -60 30.5 -90 0");
        server.runCommand("attribute @a minecraft:explosion_knockback_resistance base set 1");
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:stick");
        server.runCommand("item replace entity @a hotbar.5 with minecraft:respawn_anchor");
        server.runCommand("item replace entity @a hotbar.6 with minecraft:glowstone 8");
        context.waitFor(c -> Math.abs(c.player.getX() - (x + .5)) < .01 && c.player.getYRot() == -90f
                && c.player.hasEffect(MobEffects.RESISTANCE) && c.player.getInventory().getItem(6).is(Items.GLOWSTONE), 120);
        var target = server.computeOnServer(s -> {
            var profile = new GameProfile(UUID.randomUUID(), "Anchor" + mode);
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
        var aura = modules.combat.anchorAura;
        context.waitFor(c -> c.level.getPlayerByUUID(target.getUUID()) != null, 100);
        context.runOnClient(c -> {
            modules.targets.players.set("On");
            aura.glowstone.set(amount + ";" + amount);
            aura.switching.mode.setValue(mode);
            aura.module.enabled().set("On");
        });
        try {
            server.waitFor(s -> target.getHealth() < 1000, 180);
            context.waitTicks(5);
            server.runOnServer(s -> {
                var player = self(s);
                int left = player.getInventory().countItem(Items.GLOWSTONE);
                if (left != 8 - amount || !player.getInventory().getItem(5).isEmpty())
                    throw new AssertionError("Anchor Aura used " + (8 - left) + " glowstone instead of " + amount);
                if (player.getInventory().getSelectedSlot() != 0 || !player.getMainHandItem().is(Items.STICK))
                    throw new AssertionError("Anchor Aura did not restore the server slot");
            });
            context.runOnClient(c -> {
                if (c.player.getYRot() != -90f || c.player.getInventory().getSelectedSlot() != 0)
                    throw new AssertionError("Anchor Aura moved the camera or slot");
            });
            VibeFabric.LOGGER.info("Anchor Aura {} used {} glowstone and detonated (target {})", mode, amount, target.getHealth());
        } finally {
            context.runOnClient(c -> aura.module.enabled().set("Off"));
            server.runOnServer(s -> target.discard());
        }
    }

    private static void chestOptions(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("clear @a");
        server.runCommand("tp @a 0.5 -60 0.5 0 0");
        server.runCommand("setblock 0 -60 2 minecraft:chest");
        server.runCommand("item replace block 0 -60 2 container.4 with minecraft:diamond_sword[custom_name='Smoke Blade',damage=7]");
        var modules = VibeFabric.MODULES;
        context.runOnClient(c -> modules.combat.killAura.module.enabled().set("On"));
        server.runOnServer(s -> self(s).openMenu((MenuProvider)s.overworld().getBlockEntity(new BlockPos(0, -60, 2))));
        context.waitFor(c -> c.gui.screen() instanceof ContainerScreen && c.player.containerMenu.getSlot(4).hasItem(), 100);
        context.waitTicks(5);
        context.takeScreenshot("chest-options");
        press(context, "Copy Chest NBT");
        context.runOnClient(c -> {
            String text = c.keyboardHandler.getClipboard();
            VibeFabric.LOGGER.info("Chest NBT: {}", text);
            for (String part : List.of("Smoke Blade", "minecraft:damage", "minecraft:diamond_sword", "Slot:4b", "WindowId", "Size:27"))
                if (!text.contains(part)) throw new AssertionError("Chest NBT is missing " + part + ": " + text);
        });
        press(context, "Disable Killaura");
        context.runOnClient(c -> {
            if (modules.combat.killauraActive()) throw new AssertionError("Killaura stayed on");
            if (button(c.gui.screen(), "Disable Killaura") != null) throw new AssertionError("Unused button stayed visible");
        });
        context.waitTicks(3);
        context.takeScreenshot("chest-options-killaura-off");
        context.runOnClient(c -> c.player.closeContainer());
        context.waitTicks(3);
        context.runOnClient(c -> c.gui.setScreen(new InventoryScreen(c.player)));
        context.waitTicks(5);
        context.takeScreenshot("inventory-options");
        press(context, "Copy Inventory NBT");
        context.runOnClient(c -> {
            if (!c.keyboardHandler.getClipboard().contains("SelectedItemSlot")) throw new AssertionError("Inventory NBT wasn't copied");
            c.player.closeContainer();
        });
        context.waitTicks(3);
    }

    private static AbstractWidget button(net.minecraft.client.gui.screens.Screen screen, String label) {
        return screen.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                .filter(widget -> widget.isVisible() && widget.getMessage().getString().equals(label)).findFirst().orElse(null);
    }

    private static void press(ClientGameTestContext context, String label) {
        context.runOnClient(c -> {
            var widget = button(c.gui.screen(), label);
            if (widget == null) throw new AssertionError("Missing button: " + label);
            var event = new MouseButtonEvent(widget.getX() + 10, widget.getY() + 10, new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0));
            if (!c.gui.screen().mouseClicked(event, false)) throw new AssertionError("Button ignored the click: " + label);
        });
        context.waitTicks(2);
    }
}
