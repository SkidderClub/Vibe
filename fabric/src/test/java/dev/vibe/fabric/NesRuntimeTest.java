package dev.vibe.fabric;

import dev.vibe.fabric.module.NesRuntime;
import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertTrue;

public class NesRuntimeTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test public void bundledEngineRunsAnOriginalTestRom() throws Exception {
        var file = temporary.newFile("blank-frame.nes");
        byte[] image = new byte[16 + 16384 + 8192];
        image[0] = 'N';
        image[1] = 'E';
        image[2] = 'S';
        image[3] = 26;
        image[4] = 1;
        image[5] = 1;
        // JMP $8000 and point all three vectors at the loop.
        image[16] = 0x4c;
        image[18] = (byte)0x80;
        for (int vector = 0x3ffb; vector <= 0x3fff; vector += 2)
            image[16 + vector] = (byte)0x80;
        Files.write(file.toPath(), image);

        var runtime = new NesRuntime();
        try {
            assertTrue(runtime.getStatus(), runtime.start(file, false));
            int[] frame = new int[NesRuntime.WIDTH * NesRuntime.HEIGHT];
            long deadline = System.nanoTime() + 8_000_000_000L;
            boolean presented = false;
            while (runtime.isRunning() && System.nanoTime() < deadline) {
                if (runtime.copyFrame(frame)) {
                    presented = true;
                    break;
                }
                Thread.sleep(25L);
            }
            assertTrue(runtime.getStatus(), presented);
        } finally {
            runtime.stop();
        }
    }
}
