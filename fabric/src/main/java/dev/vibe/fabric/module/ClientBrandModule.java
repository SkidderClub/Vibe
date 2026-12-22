package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.Map;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.network.protocol.common.custom.ModListPayload;

public final class ClientBrandModule {
    public final Option brand = Option.choice("Brand", "Vanilla", "Vanilla", "Fabric", "Custom");
    public final Option customBrand = Option.edit("Custom Brand", "Vibe", 128)
            .when(() -> brand.value().equals("Custom"));
    public final Option hideModList = Option.toggle("Hide Mod List", true);
    public final Module module = Modules.toggle("ClientBrand", "Client",
            "Customize the reported client brand and mod list. Rejoin to apply changes.",
            false, brand, customBrand, hideModList);

    public ServerboundCustomPayloadPacket outgoing(ServerboundCustomPayloadPacket packet) {
        if (!module.active()) return packet;

        if (packet.payload() instanceof BrandPayload) {
            return new ServerboundCustomPayloadPacket(new BrandPayload(reportedBrand()));
        }
        if (hideModList.on() && packet.payload() instanceof ModListPayload list && !list.entries().isEmpty()) {
            return new ServerboundCustomPayloadPacket(new ModListPayload(Map.of()));
        }
        return packet;
    }

    private String reportedBrand() {
        return switch (brand.value()) {
            case "Fabric" -> "fabric";
            case "Custom" -> {
                String value = customBrand.value().replaceAll("\\p{Cntrl}", "").strip();
                yield value.isEmpty() ? "vanilla" : value;
            }
            default -> "vanilla";
        };
    }
}
