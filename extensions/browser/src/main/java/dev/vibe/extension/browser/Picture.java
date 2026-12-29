package dev.vibe.extension.browser;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** The newest picture of the page. It arrives on Firefox's thread and is drawn on the render thread. */
final class Picture {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("vibe", "browser_page");
    private static final int HEAD = 17, LARGEST = 4096;
    private byte[] incoming = new byte[0];
    private ByteBuffer pixels;
    private int width, height, dirtyFrom, dirtyTo;
    private boolean video;
    private int received;
    private TextureResources texture;
    private int textureWidth, textureHeight;

    synchronized int width() { return width; }
    synchronized int height() { return height; }
    synchronized boolean video() { return video; }
    synchronized int received() { return received; }
    synchronized int color(int x, int y) { return pixels.getInt((y * width + x) * 4); }

    void receive(DataInputStream input, int length) throws IOException {
        if (length < HEAD) throw new IOException("Broken picture");
        int newWidth = input.readInt(), newHeight = input.readInt(), top = input.readInt(), rows = input.readInt();
        boolean ofVideo = input.readByte() != 0;
        if (newWidth < 1 || newHeight < 1 || newWidth > LARGEST || newHeight > LARGEST || top < 0 || rows < 1 || top + rows > newHeight
                || length != HEAD + newWidth * rows * 4) throw new IOException("Broken picture");
        int size = newWidth * rows * 4;
        if (incoming.length < size) incoming = new byte[size];
        input.readFully(incoming, 0, size);
        synchronized (this) {
            if (pixels == null || newWidth != width || newHeight != height) {
                // Firefox sends every row after a change of size.
                pixels = ByteBuffer.allocateDirect(newWidth * newHeight * 4);
                width = newWidth;
                height = newHeight;
                dirtyFrom = 0;
                dirtyTo = height;
            }
            pixels.put(top * width * 4, incoming, 0, size);
            dirtyFrom = dirtyTo == 0 ? top : Math.min(dirtyFrom, top);
            dirtyTo = Math.max(dirtyTo, top + rows);
            video = ofVideo;
            received++;
        }
    }

    /** Fills the given area. False as long as there is no picture. */
    synchronized boolean draw(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        if (pixels == null) return false;
        upload();
        graphics.blit(GuiPipeline.TEXTURED, TEXTURE, x, y, 0f, 0f, w, h, textureWidth, textureHeight, textureWidth, textureHeight);
        return true;
    }

    private void upload() {
        var textures = Minecraft.getInstance().getTextureManager();
        var device = RenderSystem.getDevice();
        if (texture == null || textureWidth != width || textureHeight != height) {
            if (texture != null) textures.release(TEXTURE);
            var image = device.createTexture("Vibe browser", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, width, height, 1, 1);
            texture = new TextureResources(image, device.createTextureView(image), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            textures.registerProvider(TEXTURE, new ExternalTextureProvider(texture));
            textureWidth = width;
            textureHeight = height;
            dirtyFrom = 0;
            dirtyTo = height;
        }
        if (dirtyTo <= dirtyFrom) return;
        var rows = pixels.slice(dirtyFrom * width * 4, (dirtyTo - dirtyFrom) * width * 4);
        device.createCommandEncoder().writeToTexture(texture.texture(), rows, 0, 0, 0, dirtyFrom, width, dirtyTo - dirtyFrom);
        dirtyFrom = dirtyTo = 0;
    }

    synchronized void clear() {
        pixels = null;
        width = height = dirtyFrom = dirtyTo = 0;
        video = false;
        if (texture != null) Minecraft.getInstance().getTextureManager().release(TEXTURE);
        texture = null;
    }
}
