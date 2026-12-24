package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.BuildManagerScreen;
import dev.vibe.fabric.screen.VibeHome;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class BuilderSmoke {
    private BuilderSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var builder = VibeFabric.MODULES.builder;
        context.runOnClient(c -> {
            try {
                var blocks = new LinkedHashMap<BlockPos, BlockState>();
                BlockState[] palette = {Blocks.STONE.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState(),
                        Blocks.GLASS.defaultBlockState(), Blocks.OBSIDIAN.defaultBlockState(), Blocks.GOLD_BLOCK.defaultBlockState(),
                        BuilderSchematic.parseState("minecraft:oak_stairs[facing=north,half=top]")};
                for (int i = 0; i < 30; i++) blocks.put(new BlockPos(i - 15, 0, 0), palette[i % palette.length]);
                var path = Files.createTempFile("vibe-builder-", ".litematic");
                try {
                    signedRegionFixture(path);
                    BuilderSchematic.save(path, blocks, "Round trip", "Test");
                    if (!BuilderSchematic.load(path).blocks().equals(blocks))
                        throw new AssertionError("Litematica block-state round trip failed");
                    builder.load(path.toString());
                    var rotated = BuilderSchematic.transform(blocks, "right");
                    VibeFabric.COMMANDS.execute(".build rotate right");
                    if (!builder.design().equals(rotated)) throw new AssertionError("Builder rotation command failed");
                    for (int i = 0; i < 3; i++) builder.transform("right");
                    if (!builder.design().equals(blocks)) throw new AssertionError("Four rotations did not restore the layout");
                    for (String mirror : new String[]{"mirrorx", "mirrory", "mirrorz", "flip"}) {
                        builder.transform(mirror); builder.transform(mirror);
                        if (!builder.design().equals(blocks)) throw new AssertionError(mirror + " round trip failed");
                    }
                } finally { Files.deleteIfExists(path); }
            } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
            c.gui.setScreen(new BuildManagerScreen(new VibeHome(), builder));
        });
        context.waitTicks(4);
        context.runOnClient(c -> {
            var screen = (BuildManagerScreen)c.gui.screen();
            var cell = screen.screenPosition(new net.minecraft.world.phys.Vec3(-.5, 0, 1.5));
            var click = new net.minecraft.client.input.MouseButtonEvent(cell.x, cell.y,
                    new net.minecraft.client.input.MouseButtonInfo(3, 0));
            screen.mouseClicked(click, false);
            screen.mouseReleased(click);
            var button = screen.children().stream().filter(net.minecraft.client.gui.components.AbstractButton.class::isInstance)
                    .map(net.minecraft.client.gui.components.AbstractButton.class::cast)
                    .filter(b -> b.getMessage().getString().equals("Apply")).findFirst().orElseThrow();
            button.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(button.getX() + button.getWidth() / 2d,
                    button.getY() + button.getHeight() / 2d, new net.minecraft.client.input.MouseButtonInfo(1, 0)), false);
            if (builder.design().get(new BlockPos(-1, 0, 1)) != Blocks.STONE.defaultBlockState())
                throw new AssertionError("The Build Manager did not add and apply a block");
            var top = screen.screenPosition(new net.minecraft.world.phys.Vec3(-.5, 1, 1.5));
            var remove = new net.minecraft.client.input.MouseButtonEvent(top.x, top.y,
                    new net.minecraft.client.input.MouseButtonInfo(1, 0));
            screen.mouseClicked(remove, false);
            screen.mouseReleased(remove);
            button.onPress(null);
            if (builder.design().containsKey(new BlockPos(-1, 0, 1)) || builder.design().size() != 30)
                throw new AssertionError("The Build Manager did not remove the clicked block");
        });
        context.takeScreenshot("builder-manager");
        context.runOnClient(c -> c.gui.screen().resize(320, 240));
        context.waitTicks(2);
        context.takeScreenshot("builder-manager-small");
        int scale = context.computeOnClient(c -> c.options.guiScale().get());
        context.runOnClient(c -> { c.options.guiScale().set(1); c.resizeGui(); });
        context.waitTicks(4);
        context.takeScreenshot("builder-manager-large");
        context.runOnClient(c -> { c.options.guiScale().set(scale); c.resizeGui(); });
        context.waitTicks(2);
        context.runOnClient(c -> c.gui.screen().onClose());
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            session.getConnection().waitForChunksRender();
            var server = session.getServer();
            server.runCommand("gamemode survival @a");
            server.runCommand("tp @a 28.5 -60 30.5 -90 0");
            server.runCommand("clear @a");
            server.runCommand("item replace entity @a hotbar.0 with stick");
            server.runCommand("item replace entity @a hotbar.2 with diamond_pickaxe");
            server.runCommand("item replace entity @a hotbar.5 with stone 16");
            server.runCommand("item replace entity @a inventory.0 with oak_planks 16");
            server.runCommand("setblock 35 -60 30 cobblestone");
            context.waitFor(c -> c.player != null && c.player.blockPosition().getX() == 28
                    && c.player.getInventory().getItem(5).is(Items.STONE)
                    && c.level.getBlockState(new BlockPos(35, -60, 30)).is(Blocks.COBBLESTONE), 120);
            context.runOnClient(c -> {
                var modules = VibeFabric.MODULES;
                modules.correction.set("Silent");
                modules.world.autoToolAndWater.autoTool.enabled().set("On");
                modules.world.autoToolAndWater.toolSwitching.mode.setValue("Silent");
                builder.switching.mode.setValue("Silent");
                builder.edit(Map.of(BlockPos.ZERO, Blocks.OAK_PLANKS.defaultBlockState(),
                        new BlockPos(0, 0, 1), Blocks.STONE.defaultBlockState(),
                        new BlockPos(0, 1, 1), Blocks.STONE.defaultBlockState()), "Test build");
                VibeFabric.COMMANDS.execute(".build pos 35 -60 30");
                c.player.getInventory().setSelectedSlot(0);
            });
            context.waitTicks(40);
            context.takeScreenshot("builder-preview");
            context.runOnClient(c -> c.gui.setScreen(new BuildManagerScreen(null, builder)));
            context.waitTicks(4);
            context.takeScreenshot("builder-manager-world");
            context.runOnClient(c -> c.gui.screen().onClose());
            context.runOnClient(c -> VibeFabric.COMMANDS.execute(".build start"));
            context.waitFor(c -> c.level.getBlockState(new BlockPos(35, -60, 30)).is(Blocks.OAK_PLANKS)
                    && c.level.getBlockState(new BlockPos(35, -60, 31)).is(Blocks.STONE)
                    && c.level.getBlockState(new BlockPos(35, -59, 31)).is(Blocks.STONE), 420);
            context.waitTicks(8);
            context.runOnClient(c -> {
                if (builder.running() || c.player.getX() < 29.5 || c.player.getInventory().getSelectedSlot() != 0
                        || Math.abs(c.player.getYRot() + 90) > .01)
                    throw new AssertionError("Builder did not finish, walk, restore its slot or preserve the camera: " + builder.status());
            });
            context.takeScreenshot("builder-complete");
            server.runCommand("tp @a 40.5 -60 30.5 -90 0");
            server.runCommand("item replace entity @a hotbar.5 with stone_slab 4");
            server.runCommand("item replace entity @a hotbar.6 with water_bucket");
            server.runCommand("item replace entity @a hotbar.7 with oak_stairs 4");
            context.waitFor(c -> c.player.blockPosition().getX() == 40
                    && c.player.getInventory().getItem(5).is(Items.STONE_SLAB), 120);
            context.runOnClient(c -> {
                builder.switching.mode.setValue("Basic");
                builder.lockView.set("On");
                builder.edit(Map.of(BlockPos.ZERO, BuilderSchematic.parseState("minecraft:stone_slab[type=double]"),
                        new BlockPos(0, 0, 2), Blocks.WATER.defaultBlockState(),
                        new BlockPos(1, 0, 0), BuilderSchematic.parseState("minecraft:oak_stairs[facing=east]")), "Special blocks");
                builder.position(new BlockPos(44, -60, 30));
                builder.start(c);
            });
            try {
                var doubleSlab = BuilderSchematic.parseState("minecraft:stone_slab[type=double]");
                context.waitFor(c -> !builder.running() && BuilderModule.matches(c.level.getBlockState(new BlockPos(44, -60, 30)), doubleSlab)
                        && c.level.getBlockState(new BlockPos(44, -60, 32)).getFluidState().isSource()
                        && c.level.getBlockState(new BlockPos(45, -60, 30)).is(Blocks.OAK_STAIRS), 420);
            } catch (AssertionError error) {
                context.runOnClient(c -> VibeFabric.LOGGER.error("Special blocks: {} | {} | {} | {} | position {}",
                        builder.status(), c.level.getBlockState(new BlockPos(44, -60, 30)),
                        c.level.getBlockState(new BlockPos(44, -60, 32)), c.level.getBlockState(new BlockPos(45, -60, 30)), c.player.position()));
                throw error;
            }
            context.runOnClient(c -> {
                if (c.player.getInventory().getSelectedSlot() != 0) throw new AssertionError("Basic switching left the held slot changed");
                VibeFabric.COMMANDS.execute(".build stop");
            });
            VibeFabric.LOGGER.info("Builder verified Litematica save/load, transforms, pathfinding, mining, refill and placement");
        }
    }

    private static void signedRegionFixture(java.nio.file.Path path) throws java.io.IOException {
        var root = new net.minecraft.nbt.CompoundTag();
        root.putInt("Version", 6);
        var regions = new net.minecraft.nbt.CompoundTag();
        var first = new net.minecraft.nbt.CompoundTag();
        var position = new net.minecraft.nbt.CompoundTag();
        position.putInt("x", 10); position.putInt("y", 1); position.putInt("z", 10);
        var size = new net.minecraft.nbt.CompoundTag();
        size.putInt("x", -2); size.putInt("y", 1); size.putInt("z", -1);
        var palette = new net.minecraft.nbt.ListTag();
        for (String id : new String[]{"minecraft:air", "minecraft:stone", "minecraft:oak_planks"}) {
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putString("Name", id);
            palette.add(tag);
        }
        first.put("Position", position); first.put("Size", size); first.put("BlockStatePalette", palette);
        first.putLongArray("BlockStates", new long[]{9});
        regions.put("Negative", first);
        var second = first.copy();
        var position2 = new net.minecraft.nbt.CompoundTag();
        position2.putInt("x", -3); position2.putInt("y", 2); position2.putInt("z", 5);
        second.put("Position", position2);
        var size2 = new net.minecraft.nbt.CompoundTag();
        size2.putInt("x", 1); size2.putInt("y", 1); size2.putInt("z", 1);
        second.put("Size", size2);
        second.putLongArray("BlockStates", new long[]{2});
        regions.put("Positive", second);
        root.put("Regions", regions);
        net.minecraft.nbt.NbtIo.writeCompressed(root, path);
        var blocks = BuilderSchematic.load(path).blocks();
        if (!blocks.equals(Map.of(new BlockPos(9, 1, 10), Blocks.STONE.defaultBlockState(),
                new BlockPos(10, 1, 10), Blocks.OAK_PLANKS.defaultBlockState(),
                new BlockPos(-3, 2, 5), Blocks.OAK_PLANKS.defaultBlockState())))
            throw new AssertionError("Signed multi-region schematic did not load correctly");
    }
}
