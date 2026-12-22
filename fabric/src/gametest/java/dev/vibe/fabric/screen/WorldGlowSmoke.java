package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.render.MiningVisuals;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Properties;
import java.util.function.IntPredicate;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

final class WorldGlowSmoke {
    private WorldGlowSmoke() { }

    static void verify(ClientGameTestContext context, TestServerContext server) {
        var m = VibeFabric.MODULES.visuals;
        context.runOnClient(c -> {
            var hud = new Properties();
            for (String id : new String[]{"radar", "watermark", "coordinates", "array_list", "notifications"})
                hud.setProperty("hud." + id + ".shown", "Off");
            VibeFabric.HUD.load(hud);
            m.fakePlayer.enabled().set("Off");
            m.bedEsp.getBedOutline().setValue(0xffff2090);
            m.bedEsp.module.enabled().set("On");
        });
        server.runCommand("time set noon");
        server.runCommand("kill @e[type=item]");
        server.runCommand("tp @p 30.5 -60 30.5 0 15");
        server.runCommand("setblock 30 -60 33 minecraft:red_bed[facing=south,part=foot]");
        server.runCommand("setblock 30 -60 34 minecraft:red_bed[facing=south,part=head]");
        context.waitFor(c -> c.level.getBlockState(new BlockPos(30, -60, 33)).getBlock() instanceof BedBlock, 120);
        context.waitTicks(12);
        var bedPlain = context.takeScreenshot("bedesp-plain");
        context.runOnClient(c -> m.bedEsp.glow.setEnabled(true));
        context.waitTicks(3);
        var bedGlow = context.takeScreenshot("bedesp-glow");
        assertChanged(bedPlain, bedGlow, pixel -> (pixel >> 16 & 255) > 160 && (pixel >> 8 & 255) < 115 && (pixel & 255) > 90);

        var stairs = new BlockPos(30, -59, 33);
        server.runCommand("setblock 30 -59 33 minecraft:stone_brick_stairs[facing=north]");
        server.runCommand("tp @p 30.5 -60 31.5 0 18");
        context.waitFor(c -> c.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && hit.getBlockPos().equals(stairs), 120);
        context.runOnClient(c -> {
            m.bedEsp.module.enabled().set("Off");
            m.blockOverlay.module.enabled().set("On");
            m.blockOverlay.outline.setEnabled(false);
            m.blockOverlay.fill.setEnabled(false);
            m.blockOverlay.outlineMode.setValue("Static");
            m.blockOverlay.outlinePrimary.setValue(0xff00eaff);
        });
        context.waitTicks(8);
        var stairsPlain = context.takeScreenshot("blockoverlay-plain");
        context.runOnClient(c -> m.blockOverlay.glow.setEnabled(true));
        context.waitTicks(4);
        var stairsGlow = context.takeScreenshot("blockoverlay-glow");
        assertChanged(stairsPlain, stairsGlow, pixel -> (pixel >> 16 & 255) < 130 && (pixel >> 8 & 255) > 160 && (pixel & 255) > 190);

        server.runCommand("fill 28 -59 33 37 -59 33 minecraft:obsidian");
        server.runCommand("tp @p 30.5 -60 31.5 0 16");
        context.runOnClient(c -> {
            m.blockOverlay.module.enabled().set("Off");
            m.crosshair.enabled().set("On");
            m.hair.style.setValue("Dynamic");
            m.hair.breakCircleOutside.setEnabled(true);
            m.hair.breakCircleRadius.setValue(4d);
            m.hair.breakTrack.setValue(0xff49ff18);
            m.hair.breakCircleColor.setValue(0xff49ff18);
            m.hair.movementGapAmount.setValue(16d);
            c.options.keyAttack.setDown(true);
        });
        context.waitFor(c -> MiningVisuals.crosshair(c) >= 0, 100);
        context.waitTicks(3);
        var still = context.takeScreenshot("crosshair-break-outside-still");
        context.runOnClient(c -> c.options.keyRight.setDown(true));
        context.waitTicks(10);
        context.waitFor(c -> MiningVisuals.crosshair(c) >= 0 && c.player.getDeltaMovement().horizontalDistance() > .07, 30);
        var moving = context.takeScreenshot("crosshair-break-outside-moving");
        context.runOnClient(c -> {
            c.options.keyRight.setDown(false);
            c.options.keyAttack.setDown(false);
        });
        double stationaryRadius = ringRadius(read(still));
        double movingRadius = ringRadius(read(moving));
        if (stationaryRadius <= 0 || movingRadius <= stationaryRadius + 5)
            throw new AssertionError("Break circle did not grow with the dynamic crosshair: " + stationaryRadius + " -> " + movingRadius);
    }

    private static void assertChanged(Path before, Path after, IntPredicate glow) {
        BufferedImage previous = read(before), current = read(after);
        int changed = 0;
        for (int y = current.getHeight() / 4; y < current.getHeight() * 3 / 4; y++) {
            for (int x = current.getWidth() / 4; x < current.getWidth() * 3 / 4; x++) {
                if (glow.test(current.getRGB(x, y)) && !glow.test(previous.getRGB(x, y))) changed++;
            }
        }
        if (changed < 30) throw new AssertionError("Missing colored glow in " + after + ": " + changed + " pixels");
    }

    private static double ringRadius(BufferedImage image) {
        int x = image.getWidth() / 2, y = image.getHeight() / 2;
        double radius = 0;
        for (int dy = -100; dy <= 100; dy++) for (int dx = -100; dx <= 100; dx++) {
            int pixel = image.getRGB(x + dx, y + dy);
            if ((pixel >> 16 & 255) < 125 && (pixel >> 8 & 255) > 230 && (pixel & 255) < 55)
                radius = Math.max(radius, Math.hypot(dx, dy));
        }
        return radius;
    }

    private static BufferedImage read(Path path) {
        try { return ImageIO.read(path.toFile()); }
        catch (IOException error) { throw new UncheckedIOException(error); }
    }
}
