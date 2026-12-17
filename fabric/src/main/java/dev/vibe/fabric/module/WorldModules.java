package dev.vibe.fabric.module;

import dev.vibe.fabric.mixin.DeathScreenAccess;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;

public final class WorldModules {
    public final Option timerSpeed = Option.decimal("Timer Speed", 1.2, .1, 10, .1);
    public final Module timer = Modules.toggle("Timer", "World", "Set the client tick rate", false, timerSpeed);
    public final Option respawnDelay = Option.range("Delay (ms)", 500, 1000, 0, 10000, 50);
    public final Module autoRespawn = Modules.toggle("AutoRespawn", "World",
            "Respawn once after the configured death-screen delay", false, respawnDelay);

    public final Option startDelay = Option.number("Start Delay (ms)", 0, 0, 1000, 10);
    public final Option placeDelay = Option.number("Place Delay (ms)", 0, 0, 500, 5);
    public final Option randomize = Option.toggle("Randomize Delays", false);
    public final Option randomDelay = Option.range("Random Delay (ms)", 0, 100, 0, 500, 5).when(randomize::on);
    public final Option blocksOnly = Option.toggle("Blocks Only", true);
    public final Option blacklist = Option.multi("Blacklist", List.of("minecraft:chest", "minecraft:ender_chest",
            "minecraft:crafting_table", "minecraft:anvil", "minecraft:obsidian", "minecraft:tnt"), List.of("minecraft:obsidian"));
    public final Option blacklistIds = Option.edit("Blacklist IDs", "", 180);
    public final Module fastPlace = Modules.toggle("FastPlace", "World", "Tune local block placement delay", false,
            startDelay, placeDelay, randomize, randomDelay, blocksOnly, blacklist, blacklistIds);

    public final Option allowManual = Option.toggle("Allow manual", true);
    public final Module noEscMenu = Modules.toggle("No ESC Menu", "World",
            "Prevent the pause menu opening when leaving the game window", false, allowManual);

    public final AutoToolAndWater autoToolAndWater = new AutoToolAndWater();
    public final ScaffoldAndBlockIn scaffoldAndBlockIn = new ScaffoldAndBlockIn();
    public final BedModules bed = new BedModules();
    public final InventoryAutomationModules inventory = new InventoryAutomationModules();
    public final NoteBotModule noteBot = new NoteBotModule();
    public final InteractAura interactAura = new InteractAura();
    public final AutoTrap autoTrap = new AutoTrap();

    private LocalPlayer respawnPlayer;
    private ClientLevel respawnWorld;
    private long respawnAt = -1;
    private boolean respawnRequested;
    private LocalPlayer placingPlayer;
    private long heldSince;
    private String timerOwner;
    private double timerOverride = 1.0;

    public void setTimerOverride(String owner, double speed) {
        if (owner == null) return;
        timerOwner = owner;
        timerOverride = Math.max(0.05, Math.min(20.0, speed));
    }

    public void clearTimerOverride(String owner) {
        if (owner != null && owner.equals(timerOwner)) {
            timerOwner = null;
            timerOverride = 1.0;
        }
    }

    public double effectiveTimerSpeed() {
        if (timerOwner != null) return timerOverride;
        return timer.active() ? timerSpeed.decimal() : 1.0;
    }

    public void tick(Minecraft client) {
        autoToolAndWater.tick(client);
        inventory.tick(client);
        noteBot.tick(client);
        if (!fastPlace.active() || client.gui.screen() != null || !client.options.keyUse.isDown()) {
            placingPlayer = null;
        }
        LocalPlayer player = client.player;
        ClientLevel world = client.level;
        if (!autoRespawn.active() || player != respawnPlayer || world != respawnWorld || player == null || !player.isDeadOrDying()) {
            respawnAt = -1;
            respawnRequested = false;
        }
        respawnPlayer = player;
        respawnWorld = world;
        if (!autoRespawn.active() || player == null || world == null || !player.isDeadOrDying()) return;
        if (!(client.gui.screen() instanceof DeathScreen screen)) {
            respawnAt = -1;
            return;
        }
        if (respawnRequested || ((DeathScreenAccess)screen).vibe$isHardcore()) return;
        long now = System.nanoTime() / 1_000_000L;
        if (respawnAt < 0) respawnAt = now + randomMillis(respawnDelay);
        if (now < respawnAt) return;
        respawnRequested = true;
        player.respawn();
        client.gui.setScreen(null);
    }

    /** Run player interactions with native key actions, before movement synchronization. */
    public void inputActions(Minecraft client) {
        autoTrap.tick(client);
        scaffoldAndBlockIn.tick(client);
        bed.tick(client);
    }

    public int placeCooldown(Minecraft client, int vanilla) {
        if (!fastPlace.active() || client.player == null || client.level == null || client.gui.screen() != null
                || !client.options.keyUse.isDown()) {
            placingPlayer = null;
            return vanilla;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (placingPlayer != client.player) {
            placingPlayer = client.player;
            heldSince = now;
        }
        if (now - heldSince < startDelay.number() || !canPlace(placingPlayer)) return vanilla;
        int milliseconds = randomize.on() ? randomMillis(randomDelay) : placeDelay.number();
        return Math.min(vanilla, milliseconds / 50);
    }

    private boolean canPlace(LocalPlayer player) {
        if (!blocksOnly.on()) return true;
        if (!(player.getMainHandItem().getItem() instanceof BlockItem item)) return false;
        String id = BuiltInRegistries.BLOCK.getKey(item.getBlock()).toString();
        if (blacklist.selected(id)) return false;
        for (String entry : blacklistIds.value().split(",")) if (id.equalsIgnoreCase(entry.trim())) return false;
        return true;
    }

    private static int randomMillis(Option range) {
        return ThreadLocalRandom.current().nextInt((int)range.lower(), (int)range.upper() + 1);
    }

    public void render() {
        scaffoldAndBlockIn.render();
        bed.render();
    }

    public boolean blockPause(Minecraft client, boolean manual) {
        return noEscMenu.active() && client.player != null && client.level != null && (!manual || !allowManual.on());
    }
}
