package dev.vibe.extension.browser;

import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public final class BrowserTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    @Test public void theAddressBarTellsAddressesFromWords() {
        var browser = new BrowserExtension();
        assertEquals("https://twitch.tv", browser.address(" twitch.tv "));
        assertEquals("https://www.youtube.com/watch?v=ab", browser.address("www.youtube.com/watch?v=ab"));
        assertEquals("http://localhost:8080/a", browser.address("localhost:8080/a"));
        assertEquals("http://192.168.0.1", browser.address("192.168.0.1"));
        assertEquals("https://serienstream.to/", browser.address("https://serienstream.to/"));
        assertEquals("https://www.google.com/search?q=what+is+1.5", browser.address("what is 1.5"));
        assertEquals("https://www.google.com/search?q=minecraft", browser.address("minecraft"));
        assertEquals("https://www.google.com/search?q=javascript%3Aalert%281%29", browser.address("javascript:alert(1)"));
        browser.search.set("DuckDuckGo");
        assertEquals("https://duckduckgo.com/?q=gr%C3%BCn", browser.address("grün"));
    }

    /** A small archive in the format of Firefox's installer for Windows, made with 7-Zip. */
    @Test public void unpacksTheWindowsInstaller() throws Exception {
        var installer = temp.newFile("installer.exe").toPath();
        try (var input = BrowserTest.class.getResourceAsStream("/installer.bin")) { Files.write(installer, input.readAllBytes()); }
        var target = temp.newFolder("firefox").toPath();
        var progress = new AtomicLong();
        SevenZip.unpack(installer, target, "core/", progress::set);
        assertEquals("111aac1e3dab7e8fa5c226a0ac68652cb22db2a4dd793db4d725edcaf1d657d9",
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(target.resolve("a.exe")))));
        assertEquals("Vibe Browser\n".repeat(300), Files.readString(target.resolve("sub/text.txt")));
        assertEquals(0, Files.size(target.resolve("empty")));
        assertTrue(progress.get() > 0);
    }
}
