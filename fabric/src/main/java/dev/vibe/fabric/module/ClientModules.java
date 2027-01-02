package dev.vibe.fabric.module;

import dev.vibe.chatter.ChatterData;
import dev.vibe.chatter.ChatterEngine;
import dev.vibe.chatter.ChatterStore;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.inventory.ItemSwitching;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's remaining Client category modules: Music, Disabler, Blur, Statistics,
 * Flag Detector, Debug, QOL, Shop Saver, Join Claim, RawMouseInput, HUD, Config Editor, Chatter. */
public final class ClientModules {
    public final ClientBrandModule clientBrand = new ClientBrandModule();
    public final dev.vibe.media.MusicSettings musicSettings = new dev.vibe.media.MusicSettings();
    public final Module music = Modules.toggle("Music", "Client",
            "Media cover and title, internet radio and audio-reactive waves", false,
            musicSettings.all.stream().map(Option::legacy).toArray(Option[]::new));

    // Disabler
    public final Option disablerMode = Option.multi("Modes",
            List.of("Rewound", Disabler.CUBECRAFT, Disabler.CUBECRAFT_GUI), List.of("Rewound"));
    public final Module disabler = Modules.toggle("Disabler", "Client",
            "Select server-specific packet handling modes", false, disablerMode);
    public final Disabler disablerLogic = new Disabler(disabler, disablerMode);

    // Blur
    public final Option blurElements = Option.multi("Blur Elements",
            List.of("arraylist", "watermark", "coordinates", "scoreboard", "clock", "sessioninfo", "motiongraph",
                    "stalker", "armor", "inventory", "health", "cps", "cpsgraph", "clickgui", "inventoryeditor",
                    "friendeditor", "configeditor", "keybindeditor", "espeditor", "nesemulator", "cosmeticseditor",
                    "scriptseditor", "gta7", "memegames"),
            List.of("arraylist", "watermark", "coordinates", "scoreboard", "clock", "sessioninfo", "motiongraph",
                    "stalker", "armor", "inventory", "cpsgraph", "clickgui", "inventoryeditor", "friendeditor",
                    "configeditor", "keybindeditor", "espeditor", "nesemulator", "cosmeticseditor", "scriptseditor",
                    "gta7", "memegames"));
    public final Option blurStrength = Option.number("Strength", 4, 1, 8, 1);
    public final Module blur = Modules.toggle("Blur", "Client",
            "Globally control Vibe blur surfaces", false, blurElements, blurStrength);

    // Statistics (screen launcher)
    public final Module statistics = new Module("Statistics", "Client",
            "View encrypted client and account activity", null, List.of());

    // Flag Detector
    public final Option flagModes = Option.multi("Modes", List.of("Setback", "Damage", "Velocity", "Reach"), List.of("Setback"));
    public final Option flagStopMovement = Option.toggle("Stop Movement", false).when(() -> flagModes.selected("Setback"));
    public final Option flagTicks = Option.number("Ticks", 20, 1, 200, 1).when(() -> flagModes.selected("Setback") && flagStopMovement.on());
    public final Module flagDetector = Modules.toggle("Flag Detector", "Client",
            "Reports server corrections, excessive melee damage and velocity, and changed reach", false, flagModes, flagStopMovement, flagTicks);
    public final CombatFlagMonitor flagMonitor = new CombatFlagMonitor(this);

    // Debug
    public final Option debugModes = Option.multi("Modes",
            List.of("Wtap", "FirstHit", "Hit on Backtrack"), List.of("Wtap", "FirstHit"));
    public final Module debug = Modules.toggle("Debug", "Client",
            "Print selected module diagnostics in local chat", false, debugModes);

    // QOL
    public final Option qolFeatures = Option.multi("Features",
            List.of("Hide Black Background", "AntiInvisibility", "RealRewoundPlayers", "Visible Barriers",
                    "AntiCrash", "Portal Screens", "Drop Confirm", BorderClimb.FEATURE),
            List.of("Hide Black Background", "AntiCrash"));
    public final Option qolViews = Option.multi("RealRewoundPlayers Views", List.of("ESP", "Tab"), List.of("ESP", "Tab"))
            .when(() -> qolFeatures.selected("RealRewoundPlayers"));
    public final Option qolModes = Option.multi("RealRewoundPlayers Hide In",
            List.of("Skywars", "Bedwars", "Survivalgames", "Pit"), List.of("Pit")).when(qolViews::visible);
    public final Option qolGuiTargets = Option.multi("Hide In",
            List.of("Inventory", "ESC", "Other Vanilla GUIs"),
            List.of("Inventory", "ESC", "Other Vanilla GUIs")).when(() -> qolFeatures.selected("Hide Black Background"));
    public final Option qolInvisibleAlpha = Option.number("Invisible Alpha", 125, 0, 255, 1)
            .when(() -> qolFeatures.selected("AntiInvisibility"));
    public final BorderClimb border = new BorderClimb(this, qolFeatures);
    public final Module qol = Modules.toggle("QOL", "Client",
            "Client-side quality-of-life presentation", false, qolFeatures, qolViews, qolModes, qolGuiTargets, qolInvisibleAlpha,
            border.hotkey, border.color);
    public final DropConfirmation dropConfirmation = new DropConfirmation();

    // Shop Saver
    public final Module shopSaver = Modules.toggle("Shop Saver", "Client",
            "Hide chest shops and reopen them with your inventory key", false);

    // Join Claim
    public final Module joinClaim = Modules.toggle("Join Claim", "Client",
            "Periodically refreshes your session's join claim while in multiplayer", false);

    // RawMouseInput
    public final Option rawSelection = Option.choice("Mouse Selection", "All Mice", "All Mice", "Lock Active");
    public final Option rawBackend = Option.choice("Backend", "Auto", "Auto", "Windows Raw", "Default");
    public final Option rawPollDelay = Option.number("Poll Delay", 1, 0, 5, 1);
    public final Option rawFallback = Option.toggle("Vanilla Fallback", true);
    public final Module rawMouseInput = Modules.toggle("RawMouseInput", "Client",
            "Bypass OS mouse acceleration with direct hardware input", false,
            rawSelection, rawBackend, rawPollDelay, rawFallback);

    // HUD settings module
    public final Option glassBlur = Option.toggle("Glass Blur", true);
    public final Option glassBlurStrength = Option.decimal("Glass Blur Strength", 2.0, 0.0, 8.0, 0.25).when(glassBlur::on);
    public final Option glassRefraction = Option.decimal("Glass Refraction", 4.0, 0.0, 10.0, 0.25);
    public final Option glassOpacity = Option.decimal("Glass Opacity", 0.72, 0.15, 1.0, 0.05);
    public final Option glassTint = Option.legacy(new dev.vibe.setting.ColorSetting("Glass Tint", 0xFFFFFFFF));
    public final Option replaceScoreboardServer = Option.toggle("Replace Scoreboard Server", false);
    public final Module hud = Modules.toggle("HUD", "Client",
            "Configure shared HUD backdrop and overlay options", true,
            glassBlur, glassBlurStrength, glassRefraction, glassOpacity, glassTint, replaceScoreboardServer);

    // Config Editor (screen launcher)
    public final Module configEditor = new Module("Config Editor", "Client",
            "Create, load and manage Vibe profiles", null, List.of());

    // Chatter
    public final ItemSwitching chatterSwitching;
    public final Module chatter;
    public final Option chatterMenu = Option.toggle("Open Message Menu", false);
    public final ChatterBlinkPhase chatterPhase = new ChatterBlinkPhase();
    private LocalPlayer chatterPlayer;
    private ClientLevel chatterWorld;

    private static final String[] SHOP_TITLES = {"Quick Buy", "Blocks", "Melee", "Armor", "Tools", "Ranged", "Potions", "Utility"};
    private static final String SERVER_ID = randomServerId();
    private static final ExecutorService CLAIMS = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Vibe join claim");
        t.setDaemon(true);
        return t;
    });

    private ClientLevel flagWorld;
    private int stableTicks;
    private int flags;
    private final java.util.Map<String, Integer> flagCounts = new java.util.HashMap<>();
    private int pauseUntilTick;
    private final AtomicBoolean claimRunning = new AtomicBoolean();
    private long nextClaimMs;
    private ChatterEngine chatterEngine;
    private ContainerScreen savedShop;

    public ClientModules() {
        List<Option> chatterOpts = new ArrayList<>();
        chatterOpts.add(chatterMenu);
        chatterSwitching = new ItemSwitching(s -> chatterOpts.add(Option.legacy(s)), "Basic");
        chatter = Modules.toggle("Chatter", "Client",
                "React to messages with chat, interactions, BlinkPhase or leaving the server", false,
                chatterOpts.toArray(Option[]::new));
        chatter.enabled().onChange(value -> {
            if ("Off".equals(value)) {
                chatterPhase.stop(true);
                if (chatterEngine != null) chatterEngine.cancel();
            }
        });
    }

    public boolean blurEnabled(String surface) {
        return blur.active() && blurElements.selected(surface);
    }

    public boolean qolActive(String feature) {
        return qol.active() && qolFeatures.selected(feature);
    }

    public float movementPauseProgress(LocalPlayer player) {
        return movementPausedByFlag(player) ? (pauseUntilTick - player.tickCount) / (float) flagTicks.number() : -1;
    }

    public boolean movementPausedByFlag(LocalPlayer player) {
        return flagMode("Setback") && flagStopMovement.on() && player != null && player.tickCount < pauseUntilTick;
    }

    public void debugLog(String mode, String message) {
        var client = Minecraft.getInstance();
        if (!debug.active() || !debugModes.selected(mode) || client.player == null) return;
        client.execute(() -> {
            if (client.player != null) {
                client.player.sendSystemMessage(Component.literal("§7Debug " + mode + " §f" + message));
            }
        });
    }

    public void tick(Minecraft client) {
        dropConfirmation.tick(client);
        border.tick(client);
        chatterPhase.tick(System.nanoTime() / 1_000_000);
        if (chatterWorld != client.level || chatterPlayer != client.player) {
            chatterWorld = client.level;
            chatterPlayer = client.player;
            chatterPhase.stop(false);
            if (chatterEngine != null) chatterEngine.cancel();
        }
        if (chatterMenu.on()) {
            chatterMenu.set("Off");
            client.gui.setScreen(new dev.vibe.fabric.screen.ChatterScreen(
                    client.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen ? null : client.gui.screen()));
        }
        disablerLogic.tick(client);
        // Flag Detector world settle tracking
        if (flagWorld != client.level) {
            flagWorld = client.level;
            stableTicks = 0;
            pauseUntilTick = 0;
        } else if (flagWorld != null) {
            stableTicks++;
        }
        flagMonitor.tick(client);

        // Join Claim
        if (joinClaim.active() && client.player != null && client.level != null && !client.hasSingleplayerServer()) {
            long now = System.nanoTime() / 1_000_000L;
            if (now >= nextClaimMs) {
                nextClaimMs = now + 250L;
                var user = client.getUser();
                String token = user.getAccessToken();
                if (token != null && !token.isEmpty() && !"0".equals(token) && claimRunning.compareAndSet(false, true)) {
                    CLAIMS.execute(() -> {
                        try {
                            if (joinClaim.active()) {
                                client.services().sessionService().joinServer(user.getProfileId(), token, SERVER_ID);
                            }
                        } catch (Exception ignored) {
                        } finally {
                            claimRunning.set(false);
                        }
                    });
                }
            }
        }

        // Chatter engine tick
        if (chatter.active() && client.player != null && client.level != null && client.getConnection() != null) {
            chatterEngine().tick(chatterConnection(client), System.nanoTime() / 1_000_000L);
        } else if (chatterEngine != null) {
            chatterEngine.cancel();
        }

        // Shop Saver cleanup
        if (!shopSaver.active() || client.player == null || client.level == null) {
            savedShop = null;
        } else if (savedShop != null && savedShop.getMenu() != client.player.containerMenu) {
            savedShop = null;
        }
    }

    public void observePositionCorrection(Minecraft client, ClientboundPlayerPositionPacket packet) {
        if (!flagMode("Setback") || client.player == null || client.level == null
                || client.level != flagWorld || stableTicks < 20) return;
        Vec3 pos = packet.change().position();
        Set<Relative> rel = packet.relatives();
        double dx = rel.contains(Relative.X) ? pos.x : pos.x - client.player.getX();
        double dy = rel.contains(Relative.Y) ? pos.y : pos.y - client.player.getY();
        double dz = rel.contains(Relative.Z) ? pos.z : pos.z - client.player.getZ();
        if (dx * dx + dy * dy + dz * dz > 9.0) return;
        if (flagStopMovement.on()) pauseUntilTick = client.player.tickCount + flagTicks.number();
        reportFlag(client, "Setback", String.format(Locale.ROOT, "%.2f block correction", Math.sqrt(dx * dx + dy * dy + dz * dz)));
    }

    boolean flagMode(String mode) { return flagDetector.active() && flagModes.selected(mode); }

    public int flagCount(String mode) { return flagCounts.getOrDefault(mode, 0); }

    void reportFlag(Minecraft client, String mode, String detail) {
        if (!flagMode(mode) || client.player == null) return;
        int count = flagCounts.merge(mode, 1, Integer::sum);
        flags++;
        client.player.sendSystemMessage(Component.literal("§7[§bFlag Detector§7] §f" + mode + " §b#" + count
                + " §7(total " + flags + ") §f" + detail));
    }

    public void onChatMessage(Minecraft client, String text) {
        if (!chatter.active() || text == null || client.player == null || client.getConnection() == null) return;
        chatterEngine().receive(text, ChatterData.Source.CHAT, chatterConnection(client), System.nanoTime() / 1_000_000L);
    }

    public void onTitleMessage(Minecraft client, String text) {
        if (!chatter.active() || text == null || client.player == null || client.getConnection() == null) return;
        chatterEngine().receive(text, ChatterData.Source.TITLE, chatterConnection(client), System.nanoTime() / 1_000_000L);
    }

    public void onSubtitleMessage(Minecraft client, String text) {
        if (chatter.active() && text != null && client.player != null && client.getConnection() != null)
            chatterEngine().receive(text, ChatterData.Source.SUBTITLE, chatterConnection(client), System.nanoTime() / 1_000_000);
    }

    public void chatterHotkey(Minecraft client, int key) {
        if (chatter.active() && client.gui.screen() == null && client.isWindowActive() && client.player != null)
            chatterEngine().key(key, chatterConnection(client), System.nanoTime() / 1_000_000);
    }

    public boolean tryHideShop(Minecraft client, Screen screen) {
        if (!shopSaver.active() || client.player == null || !(screen instanceof ContainerScreen cs)) return false;
        if (!(cs.getMenu() instanceof ChestMenu chest) || chest.getRowCount() != 6) return false;
        String title = cs.getTitle().getString();
        boolean isShop = false;
        for (String known : SHOP_TITLES) {
            if (title.toLowerCase(Locale.ROOT).contains(known.toLowerCase(Locale.ROOT))) {
                isShop = true;
                break;
            }
        }
        if (!isShop) return false;
        savedShop = cs;
        client.gui.setScreen(null);
        return true;
    }

    public boolean tryReopenShop(Minecraft client) {
        if (!shopSaver.active() || savedShop == null || client.player == null) return false;
        if (savedShop.getMenu() != client.player.containerMenu) {
            savedShop = null;
            return false;
        }
        client.gui.setScreen(savedShop);
        return true;
    }

    public ChatterEngine chatterEngine() {
        if (chatterEngine == null) {
            var legacy = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("vibe/chatter");
            var previous = VibeFabric.DIRECTORY.resolve("chatter");
            boolean hasLegacy = java.nio.file.Files.exists(legacy.resolve("chatter.key"))
                    || java.nio.file.Files.exists(legacy.resolve("chatter.vault"));
            boolean hasPrevious = java.nio.file.Files.exists(previous.resolve("chatter.key"))
                    || java.nio.file.Files.exists(previous.resolve("chatter.vault"));
            chatterEngine = new ChatterEngine(new ChatterStore(hasLegacy || !hasPrevious ? legacy : previous));
        }
        return chatterEngine;
    }

    private ChatterEngine.Connection chatterConnection(Minecraft client) {
        return new ChatterEngine.Connection() {
            @Override public Object identity() { return client.getConnection(); }
            @Override public void matched(ChatterData.Source source, ChatterData.Action action) {
                dev.vibe.fabric.command.FabricCommands.say("Chatter: " + source.name().toLowerCase(Locale.ROOT)
                        + " matched, " + action.name().toLowerCase(Locale.ROOT).replace('_', ' ') + " queued.");
            }
            @Override public String name() { return client.player == null ? "" : client.player.getGameProfile().name(); }
            @Override public String server() {
                var data = client.getCurrentServer();
                return data == null ? "" : data.ip;
            }
            @Override public void message(String value) {
                var conn = client.getConnection();
                if (conn == null || value == null || value.isEmpty()) return;
                if (value.startsWith("/")) conn.sendCommand(value.substring(1));
                else conn.sendChat(value);
            }
            @Override public void leave() {
                if (client.level != null) client.disconnect(new dev.vibe.fabric.screen.VibeMultiplayer(
                        new dev.vibe.fabric.screen.VibeHome()), false);
            }
            @Override public boolean blinkPhase(List<String> blocks, int duration) {
                return chatter.active() && chatterPhase.start(blocks, duration, System.nanoTime() / 1_000_000);
            }
            @Override public boolean interact(int hotbarSlot) {
                if (client.player == null || client.gameMode == null || hotbarSlot < 0 || hotbarSlot > 8
                        || client.gui.screen() != null || !client.isWindowActive() || client.player.isUsingItem()
                        || VibeFabric.CAMERA.flying() || VibeFabric.MODULES.world.scaffoldAndBlockIn.scaffold.active()
                        || VibeFabric.MODULES.combat.shieldBreaker.busy()) return false;
                try (var lease = HotbarSwitches.acquire(client, chatterSwitching, hotbarSlot)) {
                    if (lease == null || !lease.valid()) return false;
                    lease.perform(() -> {
                        ((dev.vibe.fabric.mixin.AttackInputAccess)client).vibe$startUseItem();
                        return true;
                    });
                    return true;
                }
            }
        };
    }

    private static String randomServerId() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        StringBuilder sb = new StringBuilder(32);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >>> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        }
        return sb.toString();
    }
}
