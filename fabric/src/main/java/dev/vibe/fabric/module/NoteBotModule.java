package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.notebot.NoteBlockPlan;
import dev.vibe.notebot.NoteSong;
import dev.vibe.notebot.NoteSong.Instrument;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's NoteBotModule using shared NoteSong and NoteBlockPlan. */
public final class NoteBotModule {
    private static final String OWNER = "notebot";

    public final Option filename = Option.edit("Song", "", 255);
    public final Option instrumentMode = Option.choice("Instruments", "Exact", "Exact", "Any");
    public final Option unsupported = Option.choice("New Instruments", "Use Harp", "Use Harp", "Skip");
    public final Option fitOctaves = Option.toggle("Fit Octaves", true);
    public final Option speed = Option.decimal("Playback Speed", 1.0, 0.25, 2.0, 0.05);
    public final Option loop = Option.toggle("Loop", false);
    public final Option polyphonic = Option.toggle("Polyphonic", true);
    public final Option range = Option.decimal("Range", 4.25, 1.0, 4.5, 0.05);
    public final Option autoTune = Option.toggle("Auto Tune", true);
    public final Option skipMissing = Option.toggle("Skip Missing Notes", true);
    public final Option tuneDelay = Option.number("Tune Delay (ticks)", 1, 1, 20, 1).when(autoTune::on);
    public final Option responseTimeout = Option.number("Response Timeout (ticks)", 30, 5, 100, 1);
    public final Option rotate = Option.toggle("Rotate", true);
    public final Option rotationSpeed = Option.number("Rotation Speed", 180, 5, 180, 1).when(rotate::on);
    public final Option chordSize = Option.number("Notes per Tick", 4, 1, 8, 1)
            .when(() -> polyphonic.on() && !rotate.on());
    public final Option swing = Option.toggle("Swing", true);
    public final Option previewVolume = Option.number("Preview Volume", 70, 0, 100, 1);

    public final Module module = Modules.toggle("NoteBot", "World",
            "Tunes and plays songs on nearby note blocks", false,
            filename, instrumentMode, unsupported, fitOctaves, speed, loop, polyphonic, range,
            autoTune, skipMissing, tuneDelay, responseTimeout, rotate, rotationSpeed, chordSize, swing, previewVolume);

    private NoteSong song;
    private String loadedName = "";
    private Map<Integer, BlockPos> assigned = Map.of();
    private int songTick;
    private double tickAccumulator;
    private int tuneCooldown;
    private boolean previewMode;

    public Path folder() { return VibeFabric.DIRECTORY.resolve("notebot"); }

    public List<String> songs() {
        Path dir = folder();
        if (!Files.isDirectory(dir)) return List.of();
        try (var stream = Files.list(dir)) {
            return stream.filter(Files::isRegularFile)
                    .map(p -> p.getFileName().toString())
                    .filter(n -> n.toLowerCase(java.util.Locale.ROOT).endsWith(".nbs"))
                    .map(n -> n.substring(0, n.length() - 4))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        } catch (IOException ignored) {
            return List.of();
        }
    }

    public boolean start(String name, boolean preview) {
        if (name == null || name.isBlank()) return false;
        previewMode = preview;
        filename.set(name.strip());
        song = null;
        loadedName = "";
        assigned = Map.of();
        songTick = 0;
        tickAccumulator = 0.0;
        if (!loadSong(filename.value())) return false;
        module.enabled().set("On");
        return true;
    }

    public void stop() {
        previewMode = false;
        song = null;
        loadedName = "";
        assigned = Map.of();
        songTick = 0;
        tickAccumulator = 0.0;
        MoveFix.release(OWNER);
        module.enabled().set("Off");
    }

    public void tick(Minecraft client) {
        LocalPlayer p = client.player;
        ClientLevel level = client.level;
        if (!module.active() || !MovementSupport.controlling(client) || client.gameMode == null) {
            MoveFix.release(OWNER);
            return;
        }
        String songName = filename.value().trim();
        if (songName.isEmpty()) {
            MoveFix.release(OWNER);
            return;
        }
        if (song == null || !songName.equals(loadedName)) {
            if (!loadSong(songName)) return;
            assigned = previewMode ? Map.of() : scanAndAssign(level, p);
            songTick = 0;
            tickAccumulator = 0.0;
        }
        if (previewMode) {
            tickAccumulator += speed.decimal();
            int step = (int) tickAccumulator;
            tickAccumulator -= step;
            if (step <= 0) return;
            float vol = previewVolume.number() / 100f;
            for (int s = 0; s < step; s++) {
                for (NoteSong.Note note : song.beats().getOrDefault(songTick, List.of())) {
                    float pitch = (float) Math.pow(2.0, (note.pitch - 12) / 12.0);
                    client.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                            previewSound(note.instrument), pitch, vol));
                }
                songTick++;
                if (songTick > song.lastTick) {
                    if (loop.on()) songTick = 0;
                    else { stop(); return; }
                }
            }
            return;
        }
        if (assigned.isEmpty()) {
            assigned = scanAndAssign(level, p);
            if (assigned.isEmpty()) return;
        }

        // Auto-tune any assigned block whose current pitch does not match
        if (autoTune.on()) {
            if (tuneCooldown > 0) {
                tuneCooldown--;
                return;
            }
            for (var entry : assigned.entrySet()) {
                BlockPos pos = entry.getValue();
                BlockState state = level.getBlockState(pos);
                if (!(state.getBlock() instanceof NoteBlock)) continue;
                int targetNote = entry.getKey() % 25;
                int currentNote = state.getValue(NoteBlock.NOTE);
                if (currentNote != targetNote) {
                    aimAndInteract(client, p, pos, true);
                    tuneCooldown = tuneDelay.number();
                    return;
                }
            }
        }

        // Playback
        tickAccumulator += speed.decimal();
        int step = (int) tickAccumulator;
        tickAccumulator -= step;
        if (step <= 0) return;

        boolean any = instrumentMode.value().equals("Any");
        int maxPerTick = polyphonic.on() ? (rotate.on() ? 1 : chordSize.number()) : 1;
        int played = 0;
        for (int s = 0; s < step; s++) {
            List<NoteSong.Note> notes = song.beats().getOrDefault(songTick, List.of());
            for (NoteSong.Note note : notes) {
                if (played >= maxPerTick) break;
                BlockPos pos = assigned.get(note.key(any));
                if (pos == null) continue;
                aimAndInteract(client, p, pos, false);
                played++;
            }
            songTick++;
            if (songTick > song.lastTick) {
                if (loop.on()) songTick = 0;
                else {
                    module.enabled().set("Off");
                    MoveFix.release(OWNER);
                    return;
                }
            }
        }
    }

    private void aimAndInteract(Minecraft client, LocalPlayer p, BlockPos pos, boolean tune) {
        Vec3 center = Vec3.atCenterOf(pos);
        if (rotate.on()) {
            float[] rot = CombatSupport.rotationsTo(p.getEyePosition(), center);
            MoveFix.Angles cur = MoveFix.angles(p);
            float max = rotationSpeed.number();
            MoveFix.request(p, OWNER, 21,
                    cur.yaw() + RotationMath.clamp(RotationMath.difference(rot[0], cur.yaw()), -max, max),
                    cur.pitch() + RotationMath.clamp(rot[1] - cur.pitch(), -max, max));
        }
        Direction face = Direction.getApproximateNearest(p.getEyePosition().subtract(center));
        if (tune) {
            client.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(center, face, pos, false));
        } else {
            client.gameMode.startDestroyBlock(pos, face);
        }
        if (swing.on()) p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
    }

    private boolean loadSong(String songName) {
        Path folder = VibeFabric.DIRECTORY.resolve("notebot");
        Path file = folder.resolve(songName.endsWith(".nbs") ? songName : songName + ".nbs");
        if (!Files.isRegularFile(file)) return false;
        try {
            song = NoteSong.read(file, speed.decimal(), fitOctaves.on(), unsupported.value().equals("Use Harp"));
            loadedName = songName;
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    private Map<Integer, BlockPos> scanAndAssign(ClientLevel level, LocalPlayer p) {
        boolean any = instrumentMode.value().equals("Any");
        Set<Integer> required = new LinkedHashSet<>();
        for (List<NoteSong.Note> notes : song.beats().values()) {
            for (NoteSong.Note note : notes) required.add(note.key(any));
        }
        List<NoteBlockPlan.Block<BlockPos>> found = new ArrayList<>();
        int r = (int) Math.ceil(range.decimal());
        double maxSq = range.decimal() * range.decimal();
        BlockPos origin = p.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-r, -r, -r), origin.offset(r, r, r))) {
            if (p.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > maxSq) continue;
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof NoteBlock)) continue;
            if (!level.getBlockState(pos.above()).isAir()) continue;
            found.add(new NoteBlockPlan.Block<>(pos.immutable(), mapInstrument(state.getValue(NoteBlock.INSTRUMENT)),
                    state.getValue(NoteBlock.NOTE)));
        }
        return NoteBlockPlan.assign(required, found, any, autoTune.on());
    }

    private static net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> previewSound(Instrument inst) {
        return switch (inst) {
            case BASS_DRUM -> net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BASEDRUM;
            case SNARE -> net.minecraft.sounds.SoundEvents.NOTE_BLOCK_SNARE;
            case HAT -> net.minecraft.sounds.SoundEvents.NOTE_BLOCK_HAT;
            case BASS -> net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BASS;
            default -> net.minecraft.sounds.SoundEvents.NOTE_BLOCK_HARP;
        };
    }

    private static Instrument mapInstrument(NoteBlockInstrument inst) {
        return switch (inst) {
            case BASEDRUM -> Instrument.BASS_DRUM;
            case SNARE -> Instrument.SNARE;
            case HAT -> Instrument.HAT;
            case BASS -> Instrument.BASS;
            default -> Instrument.HARP;
        };
    }
}
