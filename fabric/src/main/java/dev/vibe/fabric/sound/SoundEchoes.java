package dev.vibe.fabric.sound;

import dev.vibe.fabric.VibeFabric;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

/** IQ zellen: four quiet copies follow every sound, a few milliseconds apart. */
public final class SoundEchoes {
    public static final int PLAYS = 5;
    public static final float VOLUME = .5f;
    private static final long SPACING = 25_000_000L;
    /** Leaves channels for new sounds when a lot is going on. */
    private static final int LIMIT = 150;

    private final Map<SoundInstance, Group> groups = new IdentityHashMap<>();
    private final List<Pending> pending = new ArrayList<>();
    private boolean echoNext;

    private static boolean active() { return VibeFabric.MODULES != null && VibeFabric.MODULES.iqZellen.module.active(); }

    /** Volume factor for a sound that is about to start. */
    public float starting(SoundInstance sound) {
        echoNext = !(sound instanceof Echo) && active() && copies() + PLAYS <= LIMIT;
        return echoNext ? VOLUME : volume(sound);
    }

    /** Volume factor for a sound that is already playing. */
    public float volume(SoundInstance sound) { return sound instanceof Echo || groups.containsKey(sound) ? VOLUME : 1; }

    public void started(SoundInstance sound, SoundEngine.PlayResult result) {
        if (sound instanceof Echo) return;
        boolean echo = echoNext;
        echoNext = false;
        // A muted one-shot never becomes audible. Muted loops can fade in later.
        if (!echo || result == SoundEngine.PlayResult.NOT_STARTED
                || result == SoundEngine.PlayResult.STARTED_SILENTLY && !(sound instanceof TickableSoundInstance)) return;
        var group = groups.computeIfAbsent(sound, key -> new Group());
        long now = System.nanoTime();
        for (int i = 1; i < PLAYS; i++) {
            var copy = sound instanceof TickableSoundInstance moving ? new MovingEcho(moving) : new Echo(sound);
            pending.add(new Pending(copy, now + i * SPACING));
            group.waiting++;
        }
    }

    /** Runs every frame. Client ticks are too coarse for the spacing. */
    public void frame(SoundEngine engine) {
        if (!active()) {
            if (groups.isEmpty()) return;
            pending.clear();
            var copies = groups.values().stream().flatMap(group -> group.playing.stream()).toList();
            groups.clear();
            copies.forEach(engine::stop);
            engine.refreshCategoryVolume(SoundSource.MASTER);
            return;
        }
        if (pending.isEmpty()) return;
        long now = System.nanoTime();
        boolean paused = Minecraft.getInstance().isPaused();
        var due = new ArrayList<Echo>();
        pending.removeIf(next -> {
            var source = next.echo.getSource();
            if (next.due > now || paused && source != SoundSource.MUSIC && source != SoundSource.UI) return false;
            due.add(next.echo);
            return true;
        });
        for (Echo echo : due) {
            var group = groups.get(echo.original);
            if (group == null) continue;
            group.waiting--;
            if (engine.play(echo) != SoundEngine.PlayResult.NOT_STARTED) group.playing.add(echo);
        }
    }

    /** Forget sounds that have finished. */
    public void tick(SoundEngine engine) {
        groups.entrySet().removeIf(entry -> {
            var group = entry.getValue();
            group.playing.removeIf(echo -> !engine.isActive(echo));
            return group.waiting <= 0 && group.playing.isEmpty() && !engine.isActive(entry.getKey());
        });
    }

    public void stopped(SoundEngine engine, SoundInstance sound) {
        var group = groups.get(sound);
        if (group == null) return;
        pending.removeIf(next -> next.echo.original == sound);
        group.waiting = 0;
        group.playing.forEach(engine::stop);
    }

    /** Null matches everything, as in the vanilla stop packet. Copies that play already are stopped by the engine. */
    public void stopped(Identifier id, SoundSource source) {
        pending.removeIf(next -> {
            var echo = next.echo;
            if (id != null && !echo.getIdentifier().equals(id) || source != null && echo.getSource() != source) return false;
            var group = groups.get(echo.original);
            if (group != null) group.waiting--;
            return true;
        });
    }

    public void clear() {
        pending.clear();
        groups.clear();
    }

    private int copies() {
        int count = pending.size();
        for (var group : groups.values()) count += group.playing.size();
        return count;
    }

    private static final class Group {
        final List<Echo> playing = new ArrayList<>();
        int waiting;
    }

    private record Pending(Echo echo, long due) { }

    /** Repeats the variant, pitch and volume the original picked. */
    private static class Echo implements SoundInstance {
        final SoundInstance original;
        private final Sound sound;
        private final WeighedSoundEvents event;
        private final float volume, pitch;

        Echo(SoundInstance original) {
            this.original = original;
            sound = original.getSound();
            event = original.getSoundEvent();
            volume = original.getVolume();
            pitch = original.getPitch();
        }

        @Override public Identifier getIdentifier() { return original.getIdentifier(); }
        @Override public boolean resolveAndSelectSound(SoundManager manager) { return true; }
        @Override public Sound getSound() { return sound; }
        @Override public WeighedSoundEvents getSoundEvent() { return event; }
        @Override public SoundSource getSource() { return original.getSource(); }
        // The engine restarts delayed loops itself, and each restart brings its own copies.
        @Override public boolean isLooping() { return original.isLooping() && original.getDelay() <= 0; }
        @Override public boolean isRelative() { return original.isRelative(); }
        @Override public int getDelay() { return 0; }
        @Override public float getVolume() { return volume; }
        @Override public float getPitch() { return pitch; }
        @Override public double getX() { return original.getX(); }
        @Override public double getY() { return original.getY(); }
        @Override public double getZ() { return original.getZ(); }
        @Override public Attenuation getAttenuation() { return original.getAttenuation(); }
        @Override public boolean canStartSilent() { return original.canStartSilent(); }
        @Override public boolean canPlaySound() { return original.canPlaySound(); }
        @Override public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary buffers, Identifier id, boolean loop) {
            return original.getAudioStream(buffers, id, loop);
        }
    }

    /** Follows a moving or fading original. Only the original advances itself. */
    private static final class MovingEcho extends Echo implements TickableSoundInstance {
        private final TickableSoundInstance moving;

        MovingEcho(TickableSoundInstance moving) {
            super(moving);
            this.moving = moving;
        }

        @Override public float getVolume() { return original.getVolume(); }
        @Override public float getPitch() { return original.getPitch(); }
        @Override public boolean isStopped() { return moving.isStopped(); }
        @Override public void tick() { }
    }
}
