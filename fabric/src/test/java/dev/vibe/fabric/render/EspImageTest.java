package dev.vibe.fabric.render;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import javax.imageio.ImageIO;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class EspImageTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    @Test public void acceptsLocalImagesWithinLegacyLimits() throws Exception {
        var root = temp.newFolder("esp-images").toPath();
        var image = new BufferedImage(32, 16, BufferedImage.TYPE_INT_RGB);
        for (String extension : new String[]{"png", "jpg"}) {
            var name = "picture." + extension;
            ImageIO.write(image, extension, root.resolve(name).toFile());
            assertEquals(32, EspImage.readLocal(root, name).getWidth());
        }
        ImageIO.write(image, "png", root.getParent().resolve("outside.png").toFile());
        assertNull(EspImage.readLocal(root, "../outside.png"));
        assertNull(EspImage.readLocal(root, "..\\outside.png"));
        ImageIO.write(new BufferedImage(1025, 2, BufferedImage.TYPE_INT_RGB), "png", root.resolve("wide.png").toFile());
        assertNull(EspImage.readLocal(root, "wide.png"));
        Files.writeString(root.resolve("bad.jpg"), "invalid");
        assertNull(EspImage.readLocal(root, "bad.jpg"));
    }
}
