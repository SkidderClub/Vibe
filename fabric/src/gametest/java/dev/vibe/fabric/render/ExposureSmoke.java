package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;

public final class ExposureSmoke {
    private ExposureSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var options = VibeFabric.MODULES.visuals;
        var exposed = new BlockPos(33, -59, 32);
        var buried = new BlockPos(36, -59, 32);
        var scan = new NearbyShapes();
        context.runOnClient(c -> {
            options.blocks.enabled().set("On");
            options.blockRange.set("8");
        });
        context.waitFor(c -> {
            scan.tick(c.level, c.player.blockPosition(), options);
            return scan.blocks().stream().anyMatch(shape -> buried.equals(shape.pos()))
                    && scan.blocks().stream().anyMatch(shape -> exposed.equals(shape.pos()));
        }, 100);
        context.runOnClient(c -> options.blockExposed.set("On"));
        context.waitFor(c -> {
            scan.tick(c.level, c.player.blockPosition(), options);
            return scan.blocks().stream().anyMatch(shape -> exposed.equals(shape.pos()))
                    && scan.blocks().stream().noneMatch(shape -> buried.equals(shape.pos()));
        }, 100);
        context.runOnClient(c -> options.blocks.enabled().set("Off"));
    }
}
