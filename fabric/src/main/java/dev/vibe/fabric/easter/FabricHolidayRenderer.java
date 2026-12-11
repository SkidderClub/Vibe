package dev.vibe.fabric.easter;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.VibeFabric;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;

/** Renders seasonal overlays (Halloween pumpkin, April 1 fake console & crash screen) via RenderPearl. */
public final class FabricHolidayRenderer {
    private static final Identifier PUMPKIN_ID = Identifier.fromNamespaceAndPath("vibe", "easter/pumpkin");
    private static final Identifier CONSOLE_ID = Identifier.fromNamespaceAndPath("vibe", "easter/console");
    private static final Identifier CRASH_ID = Identifier.fromNamespaceAndPath("vibe", "easter/crash");
    private static final Identifier PROGRESS_ID = Identifier.fromNamespaceAndPath("vibe", "easter/progress");
    private static final int BLUE = 0x0078D7;

    private boolean pumpkinReady, pumpkinUnavailable;
    private int pumpkinW, pumpkinH;
    private boolean consoleReady;
    private boolean crashReady;

    public void pumpkin(Minecraft client, GuiGraphicsExtractor graphics) {
        if (pumpkinUnavailable) return;
        if (!pumpkinReady) {
            try {
                BufferedImage img = vanillaPumpkin(client);
                pumpkinW = img.getWidth();
                pumpkinH = img.getHeight();
                upload(client, PUMPKIN_ID, img);
                pumpkinReady = true;
            } catch (IOException | RuntimeException error) {
                VibeFabric.LOGGER.debug("Could not load vanilla pumpkin mask", error);
                pumpkinUnavailable = true;
                return;
            }
        }
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        graphics.blit(GuiPipeline.TEXTURED, PUMPKIN_ID, 0, 0, 0, 0, w, h, pumpkinW, pumpkinH, pumpkinW, pumpkinH);
    }

    public void console(Minecraft client, GuiGraphicsExtractor graphics, double age) {
        if (!consoleReady) {
            upload(client, CONSOLE_ID, consoleImage());
            consoleReady = true;
        }
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        float w = Math.min(width * 0.78f, height * 1.55f);
        float h = w * 480f / 900f;
        int x = Math.round((width - w) * 0.5f);
        int y = Math.round((height - h) * 0.42f);
        int iw = Math.max(1, Math.round(w));
        int ih = Math.max(1, Math.round(h));
        float opacity = (float) Math.clamp(age > 0.86 ? (1.0 - age) / 0.14 : 1.0, 0.0, 1.0);
        int alpha = Math.round(opacity * 255f);
        int shadowAlpha = Math.round(0.45f * opacity * 255f);
        int titleH = Math.max(1, Math.round(ih * 30f / 480f));
        int tint = (alpha << 24) | 0xFFFFFF;

        graphics.fill(x + 4, y + 5, x + 4 + iw, y + 5 + ih, shadowAlpha << 24);
        graphics.fill(x, y, x + iw, y + ih, alpha << 24);
        graphics.blit(GuiPipeline.TEXTURED, CONSOLE_ID, x, y, 0f, 0f, iw, titleH, 900, 30, 900, 480, tint);

        float reveal = (float) Math.min(1.0, age / 0.78);
        int bodyH = Math.max(0, Math.round((ih - titleH) * reveal));
        int srcBodyH = Math.max(1, Math.round(450f * reveal));
        if (bodyH > 0) {
            graphics.blit(GuiPipeline.TEXTURED, CONSOLE_ID, x, y + titleH, 0f, 30f, iw, bodyH, 900, srcBodyH, 900, 480, tint);
        }
    }

    public void crash(Minecraft client, GuiGraphicsExtractor graphics, double age) {
        if (!crashReady) {
            upload(client, CRASH_ID, crashImage());
            upload(client, PROGRESS_ID, progressImage());
            crashReady = true;
        }
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        graphics.blit(GuiPipeline.TEXTURED, CRASH_ID, 0, 0, 0, 0, w, h, 1280, 720, 1280, 720);
        int row = Math.min(5, Math.max(0, (int) (age * 6.0)));
        int px = Math.round(w * 132f / 1280f);
        int py = Math.round(h * 366f / 720f);
        int pw = Math.max(1, Math.round(w * 512f / 1280f));
        int ph = Math.max(1, Math.round(h * 60f / 720f));
        graphics.blit(GuiPipeline.TEXTURED, PROGRESS_ID, px, py, 0f, row * 60f, pw, ph, 512, 60, 512, 360);
    }

    public void close(Minecraft client) {
        if (client == null || client.getTextureManager() == null) return;
        if (pumpkinReady) client.getTextureManager().release(PUMPKIN_ID);
        if (consoleReady) client.getTextureManager().release(CONSOLE_ID);
        if (crashReady) {
            client.getTextureManager().release(CRASH_ID);
            client.getTextureManager().release(PROGRESS_ID);
        }
        pumpkinReady = pumpkinUnavailable = consoleReady = crashReady = false;
    }

    private static BufferedImage vanillaPumpkin(Minecraft client) throws IOException {
        var supplier = client.getVanillaPackResources().fullResources()
                .getResource(PackType.CLIENT_RESOURCES, Identifier.withDefaultNamespace("textures/misc/pumpkinblur.png"));
        if (supplier == null) throw new IOException("Missing vanilla pumpkinblur.png");
        try (InputStream stream = supplier.get()) {
            BufferedImage image = ImageIO.read(stream);
            if (image == null) throw new IOException("Could not decode vanilla pumpkinblur.png");
            return image;
        }
    }

    private static void upload(Minecraft client, Identifier id, BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight();
        try (var pixels = new NativeImage(w, h, false)) {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) pixels.setPixel(x, y, image.getRGB(x, y));
            }
            var texture = TextureResources.from2dImage(id::toString, pixels,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            client.getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
        }
    }

    private static BufferedImage consoleImage() {
        BufferedImage image = new BufferedImage(900, 480, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        quality(g);
        g.setColor(Color.BLACK); g.fillRect(0, 0, 900, 480);
        g.setColor(new Color(0xEEEEEE)); g.fillRect(0, 0, 900, 30);
        g.setFont(new Font("Segoe UI", Font.PLAIN, 14)); g.setColor(new Color(0x222222));
        g.drawString("C:\\Windows\\system32\\cmd.exe", 32, 20);
        g.setColor(new Color(0x111111)); g.fillRect(8, 8, 16, 13);
        g.setColor(Color.WHITE); g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 9)); g.drawString(">_", 9, 18);
        g.setColor(new Color(0x444444)); g.setFont(new Font("Segoe UI", Font.PLAIN, 17));
        g.drawString("\u2212", 791, 21); g.drawRect(831, 10, 10, 9); g.drawString("\u00d7", 875, 21);
        g.setColor(new Color(0xD5D5D5)); g.setFont(new Font("Consolas", Font.PLAIN, 16));
        String[] lines = {
                "Microsoft Windows [Version 10.0.19045.4046]", "(c) Microsoft Corporation. All rights reserved.", "",
                "C:\\Users\\Player> whoami /priv", "[+] SeDebugPrivilege ........ enabled",
                "C:\\Users\\Player> net stop WinDefend", "The service was stopped successfully.",
                "C:\\Users\\Player> vssadmin delete shadows /all /quiet", "[+] Shadow copies removed.",
                "C:\\Users\\Player> cipher /w:C:\\", "[+] Overwriting free space...",
                "C:\\Users\\Player> taskkill /f /im explorer.exe",
                "SUCCESS: The process explorer.exe has been terminated.", "C:\\Users\\Player> exit"
        };
        int y = 56;
        for (String line : lines) { g.drawString(line, 12, y); y += 27; }
        g.dispose();
        return image;
    }

    private static BufferedImage crashImage() {
        BufferedImage image = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        quality(g);
        g.setColor(new Color(BLUE)); g.fillRect(0, 0, 1280, 720);
        g.setColor(Color.WHITE); g.setFont(new Font("Segoe UI", Font.PLAIN, 132)); g.drawString(":(", 123, 185);
        g.setFont(new Font("Segoe UI", Font.PLAIN, 27));
        g.drawString("Your device ran into a problem and needs to restart.", 132, 269);
        g.drawString("We're just collecting some error info, and then we'll", 132, 310);
        g.drawString("restart for you.", 132, 351);
        g.setFont(new Font("Segoe UI", Font.PLAIN, 18));
        g.drawString("If you call a support person, give them this info:", 132, 487);
        g.drawString("Stop code: CRITICAL_PROCESS_DIED", 132, 522);
        g.dispose();
        return image;
    }

    private static BufferedImage progressImage() {
        BufferedImage image = new BufferedImage(512, 360, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        quality(g);
        g.setColor(new Color(BLUE)); g.fillRect(0, 0, 512, 360);
        g.setColor(Color.WHITE); g.setFont(new Font("Segoe UI", Font.PLAIN, 27));
        int row = 0;
        for (String percent : new String[] { "0", "18", "36", "57", "83", "100" }) {
            g.drawString(percent + "% complete", 0, row++ * 60 + 35);
        }
        g.dispose();
        return image;
    }

    private static void quality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }
}
