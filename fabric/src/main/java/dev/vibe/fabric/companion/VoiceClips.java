package dev.vibe.fabric.companion;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;

/** The lines a companion says when it is hit or something else happens: those that come with Cedric, and OGG and WAV files in a folder of the user. */
public final class VoiceClips {
    static final int MAX_BYTES = 20 << 20, MAX_SECONDS = 30;
    private final Random random = new Random();
    private Clip last;

    /** A file of the user, or a line in the client if there is no file. */
    public record Clip(String name, Path file) {
        public AudioStream open() throws IOException {
            if (file != null) return VoiceClips.open(file);
            try (var in = VoiceClips.class.getResourceAsStream(BUNDLED + name + ".ogg")) {
                if (in == null) throw new IOException("it is missing from this copy of Vibe");
                return ogg(in.readAllBytes());
            }
        }
    }
    private static final String BUNDLED = "/assets/vibe/companion/cedric/";
    /** What can happen, also the names of the folders for the user's own lines. A hit has the lines outside of them. */
    public static final String HIT = "hit";
    public static final List<String> SITUATIONS = List.of("join", "low", "fall", "death", "respawn", "eat", "break", "bed",
            "fight", "punch", "kill", "escape", "left", "ride", "pet");
    private static Map<String, List<Clip>> bundled;

    /** Cedric's lines for a situation. Each line of the list is a file and the situations it fits besides a hit. */
    static synchronized List<Clip> bundled(String situation) {
        if (bundled == null) {
            var read = new HashMap<String, List<Clip>>();
            try (var in = VoiceClips.class.getResourceAsStream(BUNDLED + "lines.txt")) {
                if (in != null) for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                    if (line.isBlank()) continue;
                    String[] words = line.strip().split(" +");
                    var clip = new Clip(words[0], null);
                    words[0] = HIT;
                    for (String word : words) read.computeIfAbsent(word, key -> new java.util.ArrayList<>()).add(clip);
                }
            } catch (IOException error) { read.clear(); }
            bundled = read;
        }
        return bundled.getOrDefault(situation, List.of());
    }

    static List<Path> list(Path folder) {
        try (var files = Files.list(folder)) {
            return files.filter(file -> {
                String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                return (name.endsWith(".ogg") || name.endsWith(".wav")) && Files.isRegularFile(file);
            }).sorted().toList();
        } catch (IOException | RuntimeException none) { return List.of(); }
    }

    /** Any line for this situation but the one before, null if there are none. */
    public Clip next(Path folder, boolean cedric, String situation) {
        var files = new java.util.ArrayList<Clip>(cedric ? bundled(situation) : List.of());
        for (var file : list(situation.equals(HIT) ? folder : folder.resolve(situation))) files.add(new Clip(file.getFileName().toString(), file));
        if (files.isEmpty()) return null;
        int before = files.indexOf(last);
        int pick = before < 0 || files.size() == 1 ? random.nextInt(files.size()) : (before + 1 + random.nextInt(files.size() - 1)) % files.size();
        return last = files.get(pick);
    }

    /** Reads the whole clip as one channel, because the game plays stereo without a direction. */
    public static AudioStream open(Path file) throws IOException {
        if (Files.size(file) > MAX_BYTES) throw new IOException("the file is larger than 20 MB");
        byte[] bytes = Files.readAllBytes(file);
        try { return file.toString().toLowerCase(Locale.ROOT).endsWith(".wav") ? wav(bytes) : ogg(bytes); }
        catch (IOException error) { throw error; }
        catch (Exception error) { throw new IOException("the file is damaged or not an OGG Vorbis or WAV file", error); }
    }

    /** Stands in for a clip that can't be read, so that the sound still ends. */
    public static AudioStream silence() { return new Memory(new byte[882], new AudioFormat(44100, 16, 1, true, false)); }

    private static AudioStream ogg(byte[] bytes) throws IOException {
        try (var in = new JOrbisAudioStream(new ByteArrayInputStream(bytes))) {
            var format = in.getFormat();
            var mix = new Mix(format.getChannels(), format.getSampleRate());
            while (!mix.full() && in.readChunk(mix::add)) { }
            return mix.stream();
        }
    }

    private static AudioStream wav(byte[] bytes) throws Exception {
        try (var source = AudioSystem.getAudioInputStream(new BufferedInputStream(new ByteArrayInputStream(bytes)))) {
            var format = source.getFormat();
            int channels = format.getChannels();
            try (var in = AudioSystem.getAudioInputStream(new AudioFormat(format.getSampleRate(), 16, channels, true, false), source)) {
                var mix = new Mix(channels, format.getSampleRate());
                var samples = ByteBuffer.wrap(in.readNBytes((int)(format.getSampleRate() * MAX_SECONDS) * channels * 2)).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                while (samples.hasRemaining()) mix.add(samples.get() / 32768f);
                return mix.stream();
            }
        }
    }

    private static final class Mix {
        final int channels, limit;
        final float rate;
        final java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        float sum;
        int channel;

        Mix(int channels, float rate) {
            this.channels = channels;
            this.rate = rate;
            limit = (int)(rate * MAX_SECONDS) * 2;
        }
        boolean full() { return out.size() >= limit; }
        void add(float sample) {
            sum += sample;
            if (++channel < channels) return;
            int value = Math.clamp(Math.round(sum / channels * 32767), -32768, 32767);
            channel = 0;
            sum = 0;
            if (full()) return;
            out.write(value);
            out.write(value >> 8);
        }
        AudioStream stream() throws IOException {
            if (out.size() == 0) throw new IOException("the file has no sound in it");
            return new Memory(out.toByteArray(), new AudioFormat(rate, 16, 1, true, false));
        }
    }

    private static final class Memory implements AudioStream {
        private final byte[] samples;
        private final AudioFormat format;
        private int at;
        Memory(byte[] samples, AudioFormat format) { this.samples = samples; this.format = format; }

        @Override public AudioFormat getFormat() { return format; }
        @Override public ByteBuffer read(int size) {
            int count = Math.min(size & ~1, samples.length - at);
            // OpenAL needs memory outside the heap.
            var buffer = ByteBuffer.allocateDirect(count).order(ByteOrder.nativeOrder()).put(samples, at, count).flip();
            at += count;
            return buffer;
        }
        @Override public void close() { }
    }
}
