package dev.vibe.core;

import org.junit.Test;

import static org.junit.Assert.*;

/** Server names are shared, proxy relays and raw addresses are not. */
public class DiscordPresenceServerTest {
    @Test
    public void sharesOrdinaryServerHostsWithoutThePort() {
        assertEquals("mc.hypixel.net", DiscordPresence.visibleHost("mc.hypixel.net"));
        assertEquals("play.example.com", DiscordPresence.visibleHost("play.example.com:25565"));
        assertEquals("mc.hypixel.net", DiscordPresence.visibleHost(" MC.HYPIXEL.NET "));
    }

    @Test
    public void hidesLiquidProxyAndFisProxyRelays() {
        assertNull(DiscordPresence.visibleHost("abc.liquidproxy.net"));
        assertNull(DiscordPresence.visibleHost("abc.liquidproxy.net:25565"));
        assertNull(DiscordPresence.visibleHost("liquidproxy.net"));
        assertNull(DiscordPresence.visibleHost("abc.fisx.uk"));
        assertNull(DiscordPresence.visibleHost("abc.fisx.uk:25565"));
        assertNull(DiscordPresence.visibleHost("FISX.UK"));
        assertNull(DiscordPresence.visibleHost("xxxx.eu-fra.liquidproxy.net"));
        assertNull(DiscordPresence.visibleHost("xxxx.us-nyc.liquidproxy.net:25565"));
        assertNull(DiscordPresence.visibleHost("xxxx.as-sin.liquidproxy.net"));
    }

    @Test
    public void hidesRawAndLocalAddresses() {
        assertNull(DiscordPresence.visibleHost("1.2.3.4"));
        assertNull(DiscordPresence.visibleHost("1.2.3.4:25565"));
        assertNull(DiscordPresence.visibleHost("[::1]:25565"));
        assertNull(DiscordPresence.visibleHost("localhost:25565"));
        assertNull(DiscordPresence.visibleHost("machine.local"));
    }
}
