package dev.vibe.fabric.companion;

import static org.junit.Assert.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public final class VoiceClipsTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    @Test public void neverTheSameLineTwiceInARow() throws IOException {
        var clips = new VoiceClips();
        assertNull(clips.next(folder.getRoot().toPath(), false));
        assertNull(clips.next(folder.getRoot().toPath().resolve("missing"), false));
        for (String name : new String[]{"a.ogg", "b.WAV", "c.ogg", "notes.txt", "song.mp3"}) folder.newFile(name);
        var seen = new java.util.HashSet<String>();
        VoiceClips.Clip before = null;
        for (int i = 0; i < 300; i++) {
            var next = clips.next(folder.getRoot().toPath(), false);
            assertNotEquals(before, next);
            seen.add((before = next).name());
        }
        assertEquals(java.util.Set.of("a.ogg", "b.WAV", "c.ogg"), seen);
    }

    @Test public void cedricsLinesAreAllThere() throws IOException {
        assertEquals(75, VoiceClips.bundled().size());
        for (var line : VoiceClips.bundled()) try (var clip = line.open()) {
            assertEquals(line.name(), 44100, clip.getFormat().getSampleRate(), 0);
            float seconds = clip.read(1 << 24).remaining() / 88200f;
            assertTrue(line.name() + " takes " + seconds, seconds > .5f && seconds < 8);
        }
        folder.newFile("own.ogg");
        var seen = new java.util.HashSet<String>();
        var clips = new VoiceClips();
        for (int i = 0; i < 3000; i++) seen.add(clips.next(folder.getRoot().toPath(), true).name());
        assertEquals(76, seen.size());
    }

    @Test public void stereoBecomesOneChannel() throws IOException {
        byte[] samples = new byte[4410 * 4];
        for (int i = 0; i < samples.length; i += 4) { samples[i + 1] = 0x40; samples[i + 3] = 0x20; }
        var file = folder.newFile("stereo.wav");
        AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(samples), new AudioFormat(44100, 16, 2, true, false), 4410), AudioFileFormat.Type.WAVE, file);
        try (var clip = VoiceClips.open(file.toPath())) {
            assertEquals(1, clip.getFormat().getChannels());
            assertEquals(44100, clip.getFormat().getSampleRate(), 0);
            var first = clip.read(1000);
            assertEquals(1000, first.remaining());
            assertEquals(0x3000, first.getShort(0), 2);
            int rest = 0;
            for (var next = clip.read(1000); next.hasRemaining(); next = clip.read(1000)) rest += next.remaining();
            assertEquals(4410 * 2 - 1000, rest);
        }
    }

    @Test public void oggIsRead() throws IOException {
        var file = folder.getRoot().toPath().resolve("line.ogg");
        try (var in = getClass().getResourceAsStream("/assets/vibe/sounds/girlfriend/gettingdamaged/gettingdamaged1.ogg")) { Files.copy(in, file); }
        try (var clip = VoiceClips.open(file)) { assertTrue(clip.read(1 << 20).remaining() > 10000); }
    }

    @Test public void brokenFilesAreRefused() throws IOException {
        for (String name : new String[]{"x.ogg", "x.wav"}) {
            var file = folder.newFile(name).toPath();
            Files.write(file, new byte[500]);
            assertThrows(IOException.class, () -> VoiceClips.open(file));
        }
    }
}
