package dev.vibe.fabric.easter;

import dev.vibe.easter.HolidayCalendar;
import dev.vibe.easter.HolidayCalendar.Holiday;
import dev.vibe.easter.HolidayTimeline;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.FullscreenState;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Random;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/** Cosmetic, client-owned seasonal events ported from Legacy EasterEggs. */
public final class FabricEasterEggs {
    public static final FabricEasterEggs INSTANCE = new FabricEasterEggs();
    private static final ClientAsset.ResourceTexture CHRISTMAS_SKIN = new ClientAsset.ResourceTexture(
            Identifier.fromNamespaceAndPath("vibe", "entity/santaclaus"),
            Identifier.fromNamespaceAndPath("vibe", "textures/entity/santaclaus.png"));

    private final HolidayTimeline timeline = new HolidayTimeline(new HolidayCalendar(), new Random());
    private final FabricFireworks fireworks = new FabricFireworks();
    private final FabricHolidayRenderer renderer = new FabricHolidayRenderer();
    private final FabricPirateTokenOverlay pirateToken = new FabricPirateTokenOverlay();
    private final Random random = new Random();
    private ClientLevel world;

    private FabricEasterEggs() { }

    private static long mono() { return System.nanoTime() / 1_000_000L; }

    public Holiday activeHoliday() { return timeline.active(); }
    public boolean halloween() { return timeline.active() == Holiday.HALLOWEEN; }
    public boolean christmas() { return timeline.active() == Holiday.CHRISTMAS; }
    public boolean pirateTokenActive() { return pirateToken.active(); }
    public int activeFireworks() { return fireworks.count(); }

    public boolean shouldRenderPumpkin(Minecraft mc) {
        return halloween() && mc.level != null && mc.player != null
                && mc.options.getCameraType() == CameraType.FIRST_PERSON;
    }

    public PlayerSkin overrideSkin(AbstractClientPlayer player, PlayerSkin original) {
        if (!christmas() || player == null || original == null) return original;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || player != mc.player) return original;
        return new PlayerSkin(CHRISTMAS_SKIN, original.cape(), original.elytra(), PlayerModelType.WIDE, original.secure());
    }

    public boolean replacesPlayerModel(Minecraft client, int entityId) {
        return christmas() && client.player != null && client.player.getId() == entityId;
    }

    public void tick(Minecraft mc) {
        if (mc == null) return;
        long now = mono();
        if (world != mc.level) {
            fireworks.clear();
            timeline.clear();
            pirateToken.worldChanged(mc);
            world = mc.level;
        }
        boolean fullscreen = isFullscreen(mc);
        timeline.tick(LocalDateTime.now(), now, world != null && mc.player != null, mc.isPaused(), fullscreen);
        if (world == null || mc.player == null || mc.isPaused()) return;
        fireworks.tick(world);
        drain(mc);
    }

    private void drain(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) return;
        HolidayTimeline.Cue cue;
        while ((cue = timeline.poll()) != null) {
            if (cue == HolidayTimeline.Cue.CREEPER) {
                double yaw = Math.toRadians(mc.player.getYRot());
                double sx = mc.player.getX() + Math.sin(yaw) * 3.0;
                double sy = mc.player.getEyeY();
                double sz = mc.player.getZ() - Math.cos(yaw) * 3.0;
                mc.getSoundManager().play(new SimpleSoundInstance(
                        SoundEvents.CREEPER_PRIMED, SoundSource.HOSTILE, 1.0f, 1.0f, RandomSource.create(), sx, sy, sz));
            } else {
                var base = VibeFabric.CAMERA.flying() ? VibeFabric.CAMERA.position() : mc.player.position();
                float baseYaw = VibeFabric.CAMERA.flying() ? VibeFabric.CAMERA.yaw() : mc.player.getYRot();
                double yaw = Math.toRadians(baseYaw + (random.nextDouble() - 0.5) * 100.0);
                double distance = 10.0 + random.nextDouble() * 16.0;
                double x = base.x - Math.sin(yaw) * distance;
                double z = base.z + Math.cos(yaw) * distance;
                double y = base.y;
                if (mc.level.isLoaded(BlockPos.containing(x, y, z))) {
                    fireworks.spawn(mc.level, x, y + 0.2, z);
                }
            }
        }
    }

    public void chestOpened(Minecraft mc) {
        if (random.nextInt(1000) == 0) pirateToken.play(mc, false);
    }

    public boolean command(Minecraft mc, String name) {
        if (name == null) return false;
        if ("PirateToken".equalsIgnoreCase(name)) {
            pirateToken.play(mc, true);
            return true;
        }
        if ("off".equalsIgnoreCase(name)) pirateToken.stop(mc);
        boolean ok = timeline.command(name, LocalDate.now(), mono(), isFullscreen(mc));
        drain(mc);
        return ok;
    }

    public void renderTop(Minecraft mc, GuiGraphicsExtractor graphics) {
        if (mc == null || mc.level == null || mc.player == null) return;
        timeline.refresh(LocalDate.now());
        long now = mono();
        boolean crash = timeline.crash(now, isFullscreen(mc));
        boolean console = timeline.console(now);
        boolean pumpkin = shouldRenderPumpkin(mc);
        if (!crash && !console && !pumpkin && !pirateToken.active()) return;
        graphics.nextStratum();
        if (pumpkin) renderer.pumpkin(mc, graphics);
        if (crash) renderer.crash(mc, graphics, timeline.crashProgress(now));
        else if (console) renderer.console(mc, graphics, timeline.consoleProgress(now));
        pirateToken.render(mc, graphics, now);
    }

    public void close(Minecraft mc) {
        fireworks.clear();
        timeline.clear();
        world = null;
        renderer.close(mc);
        pirateToken.stop(mc);
    }

    private static boolean isFullscreen(Minecraft mc) {
        return mc != null && (Object) mc.getWindow() instanceof FullscreenState window && window.vibe$isFullscreen();
    }
}
