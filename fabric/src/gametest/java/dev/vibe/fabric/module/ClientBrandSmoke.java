package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.ModListPayload;
import net.minecraft.network.protocol.common.custom.PropertyMap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ClientDebugInfo;

public final class ClientBrandSmoke {
    private ClientBrandSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var settings = VibeFabric.MODULES.client.clientBrand;
        try {
            context.runOnClient(c -> {
                settings.brand.set("Vanilla");
                settings.hideModList.set("On");
                settings.module.enabled().set("On");
            });
            try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
                var server = session.getServer();
                context.waitFor(c -> c.player != null && c.gui.screen() == null, 120);
                var expected = new ClientDebugInfo();
                expected.setBrand("vanilla");
                server.waitFor(s -> s.getPlayerList().getPlayers().getFirst().connection.debugInfo().print()
                        .equals(expected.print()), 60);

                var modList = new ModListPayload(Map.of(Identifier.fromNamespaceAndPath("example", "test"),
                        new PropertyMap(Map.of(Identifier.withDefaultNamespace("version"), "1"))));
                context.runOnClient(c -> c.getConnection().send(new ServerboundCustomPayloadPacket(modList)));
                context.waitTicks(10);
                var received = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().connection.debugInfo().print());
                if (!expected.print().equals(received)) throw new AssertionError("Unexpected mod list: " + received);

                context.runOnClient(c -> {
                    settings.module.enabled().set("Off");
                    c.getConnection().send(new ServerboundCustomPayloadPacket(modList));
                });
                expected.appendModInfo(modList.entries());
                server.waitFor(s -> s.getPlayerList().getPlayers().getFirst().connection.debugInfo().print()
                        .equals(expected.print()), 60);
            }
            context.runOnClient(c -> {
                settings.brand.set("Custom");
                settings.customBrand.set("Example Client");
                settings.module.enabled().set("On");
            });
            try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
                context.waitFor(c -> c.player != null && c.gui.screen() == null, 120);
                var expected = new ClientDebugInfo();
                expected.setBrand("Example Client");
                session.getServer().waitFor(s -> s.getPlayerList().getPlayers().getFirst().connection.debugInfo().print()
                        .equals(expected.print()), 60);
            }
        } finally {
            context.runOnClient(c -> settings.module.enabled().set("Off"));
        }
    }
}
