package dev.vibe.core;

import dev.vibe.module.Category;
import dev.vibe.module.impl.client.DiscordRpcModule;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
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
        assertNull(DiscordPresence.visibleHost("Relay.LiquidProxy.Net.:25565"));
        assertNull(DiscordPresence.visibleHost("relay.fisx.uk."));
        assertNull(DiscordPresence.visibleHost("relay.fisx.uk\u3002"));
    }

    @Test
    public void hidesRawAndLocalAddresses() {
        assertNull(DiscordPresence.visibleHost("1.2.3.4"));
        assertNull(DiscordPresence.visibleHost("1.2.3.4:25565"));
        assertNull(DiscordPresence.visibleHost("[::1]:25565"));
        assertNull(DiscordPresence.visibleHost("localhost:25565"));
        assertNull(DiscordPresence.visibleHost("machine.local"));
        assertNull(DiscordPresence.visibleHost("localhost."));
        assertNull(DiscordPresence.visibleHost("workstation"));
        assertNull(DiscordPresence.visibleHost("not a host.example"));
        assertEquals("play.example.com", DiscordPresence.visibleHost("play.example.com.:25565"));
    }

    @Test
    public void moduleStartsEnabledAndKeepsServerSharingOff() {
        DiscordRpcModule module = new DiscordRpcModule();
        assertEquals(Category.CLIENT, module.getCategory());
        assertTrue(module.isEnabled());
        assertTrue(module.isToggleable());
        assertFalse(module.showServer());
        module.setEnabled(false);
        assertFalse(module.isEnabled());
        module.setEnabled(true);
        assertTrue(module.isEnabled());
    }

    @Test
    public void disablingPresenceSendsAnExplicitActivityClear() throws Exception {
        Constructor<DiscordPresence> constructor = DiscordPresence.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        DiscordPresence presence = constructor.newInstance();
        Class<?> activityType = Class.forName(DiscordPresence.class.getName() + "$Activity");
        Constructor<?> activityConstructor = activityType.getDeclaredConstructor(String.class, String.class, boolean.class);
        activityConstructor.setAccessible(true);
        Field activity = DiscordPresence.class.getDeclaredField("activity");
        activity.setAccessible(true);
        activity.set(presence, activityConstructor.newInstance("Playing Minecraft", "1/20 modules enabled", false));
        Method disable = DiscordPresence.class.getDeclaredMethod("updateActivity", activityType);
        disable.setAccessible(true);
        Class<?> transportType = Class.forName(DiscordPresence.class.getName() + "$Transport");
        List<String> sent = new ArrayList<String>();
        byte[] ready = rpcFrame("{\"evt\":\"READY\"}");
        Object transport = Proxy.newProxyInstance(transportType.getClassLoader(), new Class<?>[]{transportType}, (proxy, method, args) -> {
            if ("available".equals(method.getName())) return sent.size() == 1 ? ready.length : 0;
            if ("read".equals(method.getName())) {
                System.arraycopy(ready, 0, args[0], 0, ready.length);
                return ready.length;
            }
            if ("write".equals(method.getName())) {
                byte[] frame = (byte[]) args[0];
                sent.add(new String(frame, 8, frame.length - 8, StandardCharsets.UTF_8));
                if (sent.size() == 2) disable.invoke(presence, new Object[]{null});
            }
            return null;
        });
        Method runConnection = DiscordPresence.class.getDeclaredMethod("runConnection", transportType);
        runConnection.setAccessible(true);
        runConnection.invoke(presence, transport);
        assertEquals(4, sent.size());
        assertTrue(sent.get(0).contains("\"client_id\""));
        assertTrue(sent.get(1).contains("Playing Minecraft"));
        assertTrue(sent.get(2).contains("\"activity\":null"));
        assertTrue(sent.get(3).contains("\"code\":1000"));
    }

    private static byte[] rpcFrame(String payload) {
        byte[] body = payload.getBytes(StandardCharsets.UTF_8);
        return ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN).putInt(1).putInt(body.length).put(body).array();
    }
}
