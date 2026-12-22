package dev.vibe.fabric.module;

import java.util.Map;
import java.util.Properties;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.network.protocol.common.custom.ModListPayload;
import net.minecraft.network.protocol.common.custom.PropertyMap;
import net.minecraft.resources.Identifier;
import org.junit.Test;
import static org.junit.Assert.*;

public class ClientBrandTest {
    @Test public void brandPresetsAndCustomValue() {
        var client = new ClientBrandModule();
        var packet = new ServerboundCustomPayloadPacket(new BrandPayload("original"));
        assertSame(packet, client.outgoing(packet));
        client.module.enabled().set("On");
        assertEquals(new BrandPayload("vanilla"), client.outgoing(packet).payload());
        client.brand.set("Fabric");
        assertEquals(new BrandPayload("fabric"), client.outgoing(packet).payload());
        assertFalse(client.customBrand.visible());
        client.brand.set("Custom");
        assertTrue(client.customBrand.visible());
        client.customBrand.set("My Client");
        assertEquals(new BrandPayload("My Client"), client.outgoing(packet).payload());
        client.customBrand.set("   ");
        assertEquals(new BrandPayload("vanilla"), client.outgoing(packet).payload());
    }

    @Test public void modListFilterIsOptionalAndOtherPayloadsArePreserved() {
        var client = new ClientBrandModule();
        var mods = new ModListPayload(Map.of(Identifier.fromNamespaceAndPath("example", "mod"),
                new PropertyMap(Map.of(Identifier.withDefaultNamespace("version"), "1"))));
        var packet = new ServerboundCustomPayloadPacket(mods);
        assertSame(packet, client.outgoing(packet));
        client.module.enabled().set("On");
        assertEquals(new ModListPayload(Map.of()), client.outgoing(packet).payload());
        var other = new ServerboundCustomPayloadPacket(new DiscardedPayload(Identifier.fromNamespaceAndPath("example", "data")));
        assertSame(other, client.outgoing(other));
        client.hideModList.set("Off");
        assertSame(packet, client.outgoing(packet));
    }

    @Test public void clientRegistrationAndSettingsRoundTrip() {
        var modules = new Modules();
        var client = modules.client.clientBrand;
        assertTrue(modules.all.contains(client.module));
        assertEquals("Client", client.module.category());
        client.module.enabled().set("On");
        client.brand.set("Custom");
        client.customBrand.set("Example");
        client.hideModList.set("Off");
        var settings = new Properties();
        modules.visitSettings(ref -> ref.write(settings));
        var restored = new Modules();
        restored.visitSettings(ref -> ref.read(settings));
        var result = restored.client.clientBrand;
        assertTrue(result.module.active());
        assertEquals("Custom", result.brand.value());
        assertEquals("Example", result.customBrand.value());
        assertFalse(result.hideModList.on());
    }
}
