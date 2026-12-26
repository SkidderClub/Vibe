package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.sound.SoundEchoes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Advancements as Vibe notifications, the vanilla effect lists and IQ zellen. */
public final class AdvancementsSmoke {
    private static final String[] EARNED = {"minecraft:story/mine_diamond", "minecraft:nether/create_full_beacon", "minecraft:adventure/kill_all_mobs"};

    private AdvancementsSmoke() { }

    public static void verify(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            server.runCommand("gamemode survival @p");
            server.runCommand("difficulty peaceful");
            context.runOnClient(c -> { c.getWindow().setWindowed(1280, 720); c.options.guiScale().set(2); });
            context.waitFor(c -> c.getWindow().getWidth() >= 1200, 100);
            context.waitTicks(20);
            advancements(context, server);
            effects(context, server);
            sounds(context);
        }
    }

    private static void hud(ClientGameTestContext context, String... values) {
        context.runOnClient(c -> {
            var hud = new Properties();
            for (int i = 0; i < values.length; i += 2) hud.setProperty(values[i], values[i + 1]);
            VibeFabric.HUD.load(hud);
        });
    }

    private static void earn(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("advancement revoke @p everything");
        context.waitTicks(3);
        for (String id : EARNED) server.runCommand("advancement grant @p only " + id);
        context.waitTicks(14);
    }

    private static void toast(ClientGameTestContext context, boolean expected) {
        context.runOnClient(c -> {
            if ((c.gui.toastManager().getToast(AdvancementToast.class, Toast.NO_TOKEN) != null) != expected)
                throw new AssertionError("Vanilla advancement toast expected: " + expected);
        });
    }

    private static void advancements(ClientGameTestContext context, TestServerContext server) {
        for (String theme : List.of("Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Novoline")) {
            context.runOnClient(c -> { c.gui.toastManager().clear(); VibeFabric.HUD.clearNotifications(); });
            hud(context, "hud.notifications.shown", "On", "hud.notifications.Use General Style", "Off", "hud.notifications.theme", theme,
                    "hud.notifications.scale", "125", "hud.notifications.Notifications Height", theme.equals("Skeet") ? "54" : "38");
            earn(context, server);
            toast(context, false);
            context.runOnClient(c -> VibeFabric.HUD.notifyToggle("Sprint", true));
            context.waitTicks(8);
            context.takeScreenshot("advancements-" + theme.toLowerCase(java.util.Locale.ROOT));
        }
        context.runOnClient(c -> { VibeFabric.HUD.clearNotifications(); c.gui.setScreen(HudEditor.create(null)); });
        context.waitTicks(6);
        context.takeScreenshot("advancements-editor");
        context.runOnClient(c -> c.gui.setScreen(new InventoryScreen(c.player)));
        earn(context, server);
        context.takeScreenshot("advancements-inventory");
        context.runOnClient(c -> { c.gui.setScreen(null); VibeFabric.HUD.clearNotifications(); });

        hud(context, "hud.notifications.shown", "Off", "hud.dynamic_island.shown", "On", "hud.dynamic_island.scale", "150");
        boolean island = context.computeOnClient(c -> VibeFabric.HUD.island.notifications());
        earn(context, server);
        toast(context, !island);
        context.waitTicks(6);
        context.takeScreenshot("advancements-island");

        // Entering a dimension replaces the client world in the same moment.
        hud(context, "hud.notifications.shown", "On", "hud.dynamic_island.shown", "Off");
        context.runOnClient(c -> { c.gui.toastManager().clear(); VibeFabric.HUD.clearNotifications(); });
        server.runCommand("advancement revoke @p everything");
        server.runCommand("execute in minecraft:the_nether run tp @p 0 100 0");
        context.waitFor(c -> c.level.dimension() == net.minecraft.world.level.Level.NETHER
                && !(c.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen), 600);
        context.waitTicks(15);
        context.takeScreenshot("advancements-dimension");
        toast(context, false);
        server.runCommand("execute in minecraft:overworld run tp @p 0 -60 0");
        context.waitFor(c -> c.level.dimension() == net.minecraft.world.level.Level.OVERWORLD
                && !(c.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen), 600);

        for (String[] off : new String[][]{{"hud.notifications.shown", "Off"}, {"hud.notifications.Notifications Advancements", "Off"}}) {
            hud(context, "hud.notifications.shown", "On", "hud.dynamic_island.shown", "Off", off[0], off[1]);
            earn(context, server);
            toast(context, true);
            context.runOnClient(c -> c.gui.toastManager().clear());
        }
        hud(context, "hud.notifications.shown", "Off", "hud.notifications.Notifications Advancements", "On");
    }

    private static void effects(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("effect give @p minecraft:speed 300 1");
        server.runCommand("effect give @p minecraft:strength 200");
        context.waitFor(c -> c.player.getActiveEffects().size() >= 2, 60);
        for (String shown : List.of("Off", "On")) {
            hud(context, "hud.effects.shown", shown, "hud.notifications.shown", "Off");
            context.waitTicks(4);
            context.takeScreenshot("effects-hud-" + shown.toLowerCase(java.util.Locale.ROOT));
            context.runOnClient(c -> c.gui.setScreen(new InventoryScreen(c.player)));
            context.waitTicks(4);
            context.takeScreenshot("effects-inventory-" + shown.toLowerCase(java.util.Locale.ROOT));
            context.runOnClient(c -> c.gui.setScreen(null));
        }
    }

    private static void sounds(ClientGameTestContext context) {
        var heard = new ArrayList<Long>();
        var module = VibeFabric.MODULES.iqZellen.module;
        SoundEventListener listener = (sound, event, range, loaded) -> {
            if (sound.getIdentifier().equals(SoundEvents.ANVIL_LAND.location())) heard.add(System.nanoTime());
        };
        context.runOnClient(c -> {
            c.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(.2);
            c.getSoundManager().addListener(listener);
            module.enabled().set("On");
            module.enabled().set("On");
        });
        context.waitTicks(3);
        context.takeScreenshot("iq-zellen-chat");
        float[] volumes = play(context, heard);
        VibeFabric.LOGGER.info("IQ zellen: {} plays, volumes {}, gaps {} ms", heard.size(), java.util.Arrays.toString(volumes),
                heard.stream().map(at -> (at - heard.getFirst()) / 1_000_000).toList());
        if (heard.size() != SoundEchoes.PLAYS) throw new AssertionError("Heard " + heard.size() + " plays");
        context.runOnClient(c -> module.enabled().set("Off"));
        // Let the first anvil ring out.
        context.waitTicks(80);
        heard.clear();
        float[] plain = play(context, heard);
        if (heard.size() != 1 || plain.length != 1) throw new AssertionError("Off: " + heard.size() + " plays");
        for (float volume : volumes) if (plain[0] <= 0 || Math.abs(volume * 2 - plain[0]) > .001f)
            throw new AssertionError("Volume " + volume + " instead of half of " + plain[0]);
        context.runOnClient(c -> c.getSoundManager().removeListener(listener));
    }

    private static float[] play(ClientGameTestContext context, List<Long> heard) {
        context.runOnClient(c -> c.getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(SoundEvents.ANVIL_LAND), 1, 1)));
        context.waitTicks(8);
        return context.computeOnClient(AdvancementsSmoke::volumes);
    }

    private static float[] volumes(Minecraft client) {
        try {
            var engineField = net.minecraft.client.sounds.SoundManager.class.getDeclaredField("soundEngine");
            engineField.setAccessible(true);
            var engine = engineField.get(client.getSoundManager());
            var playing = SoundEngine.class.getDeclaredField("instanceToChannel");
            playing.setAccessible(true);
            var volume = SoundEngine.class.getDeclaredMethod("calculateVolume", SoundInstance.class);
            volume.setAccessible(true);
            var values = new ArrayList<Float>();
            for (Object sound : ((Map<?, ?>)playing.get(engine)).keySet())
                if (((SoundInstance)sound).getIdentifier().equals(SoundEvents.ANVIL_LAND.location())) values.add((Float)volume.invoke(engine, sound));
            float[] result = new float[values.size()];
            for (int i = 0; i < result.length; i++) result[i] = values.get(i);
            return result;
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
