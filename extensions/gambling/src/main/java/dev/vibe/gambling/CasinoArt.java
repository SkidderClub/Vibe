package dev.vibe.gambling;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.game.slots.BookOfVibeSlots.Symbol;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** One atlas shared by the machines on the floor and the close-up reels. */
final class CasinoArt {
    static final int SIZE = 1024, TILE = 128;
    static final int CARPET = 128, SKY = 384, SIGN = 640, GAMES = 768;
    private static final Color GOLD = new Color(0xffd685);
    private static final Identifier ID = Identifier.fromNamespaceAndPath("vibe", "casino/atlas");
    private static boolean ready;

    static Identifier texture() {
        if (ready) return ID;
        BufferedImage atlas = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = atlas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (Symbol symbol : Symbol.values()) {
            Graphics2D cell = (Graphics2D)g.create(symbol.ordinal() * TILE, 0, TILE, TILE);
            emblem(cell, symbol);
            cell.dispose();
            int i = symbol.ordinal();
            int x = 512 + i%4*TILE, y = 128 + i/4*TILE;
            g.setColor(new Color(0x26133b));
            g.fillRect(x,y,TILE,TILE);
            g.drawImage(atlas.getSubimage(i*TILE,0,TILE,TILE),x,y,null);
        }
        g.setColor(Color.WHITE);
        g.fillRect(980, 980, 40, 40);
        g.setClip(0, CARPET, 256, 256);
        g.setColor(new Color(0x581531));
        g.fillRect(0, CARPET, 256, 256);
        for (int i = 0; i <= 256; i += 64) for (int j = CARPET; j <= CARPET + 256; j += 64) {
            g.setColor(new Color(0x882446));
            g.drawPolygon(new int[]{i-32,i,i+32,i}, new int[]{j,j-32,j,j+32}, 4);
            g.setColor(new Color(0xc15e45));
            g.fillPolygon(new int[]{i-4,i,i+4,i}, new int[]{j,j-9,j,j+9}, 4);
        }
        g.setClip(null);
        g.setPaint(new GradientPaint(0, SKY, new Color(0x0d1136), 0, SKY+220, new Color(0x935194)));
        g.fillRect(0, SKY, 512, 256);
        Random lights = new Random(231);
        for (int i = 0; i < 160; i++) {
            g.setColor(new Color(0xc2cef0));
            g.fillRect(lights.nextInt(512), SKY + lights.nextInt(122), 1, 1);
        }
        for (int layer = 0; layer < 2; layer++) for (int i = 0; i < 512; i += 26) {
            int y = SKY + 42 + lights.nextInt(110) + layer*60;
            g.setColor(new Color(layer == 0 ? 0x303056 : 0x10162e));
            g.fillRect(i, y, 26, SKY + 256 - y);
            for (int j = y + 4; j < SKY + 250; j += 8) for (int k = 3; k < 23; k += 6) {
                if (!lights.nextBoolean()) continue;
                g.setColor(lights.nextBoolean() ? GOLD : new Color(0x749be3));
                g.fillRect(i+k, j, 3, 4);
            }
        }
        g.setPaint(new GradientPaint(0,128,new Color(0x080922),0,384,new Color(0x0d1136)));
        g.fillRect(256,128,256,256);
        for (int i=0;i<91;i++) {
            g.setColor(new Color(0xb9c7ff));
            g.fillRect(256+lights.nextInt(255),153+lights.nextInt(229),1,1);
        }
        banner(g, 0, SIGN, 640, 104, "V I B E   R O Y A L", 53);
        banner(g, 640, SIGN, 380, 104, "L O T U S   H O T E L", 29);
        banner(g, 512, SKY, 256, 64, "Lotus Atrium", 26);
        banner(g, 768, SKY, 256, 64, "Moonlight Park", 25);
        banner(g, 512, SKY+64, 256, 64, "Sky Suite   [E]", 25);
        banner(g, 768, SKY+64, 256, 64, "Reception", 26);
        banner(g, 512, SKY+128, 256, 64, "Royal Casino", 25);
        banner(g, 768, SKY+128, 256, 64, "Lobby   [E]", 26);
        banner(g, 512, SKY+192, 256, 64, "Blossom Walk", 24);
        banner(g, 768, SKY+192, 256, 64, "Sky Terrace", 26);
        for (var game : CasinoFloor.Game.values())
            banner(g, game.ordinal()%3 * 320, GAMES + game.ordinal()/3 * 72, 320, 68, game.title, 30);
        g.dispose();
        upload(ID, atlas);
        ready = true;
        return ID;
    }

    static void upload(Identifier id, BufferedImage image) {
        int width = image.getWidth(), height = image.getHeight();
        try (NativeImage pixels = new NativeImage(width, height, false)) {
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) pixels.setPixel(x,y,image.getRGB(x,y));
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            var texture = TextureResources.from2dImage(id::toString, pixels, sampler);
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
        }
    }

    static void icon(GuiGraphicsExtractor g, Symbol symbol, int x, int y, int size) {
        g.blit(GuiPipeline.TEXTURED, texture(), x, y, symbol.ordinal()*TILE+1, 1, size, size, TILE-2, TILE-2, SIZE, SIZE, -1);
    }

    private static void banner(Graphics2D g, int x, int y, int w, int h, String text, int size) {
        g.setPaint(new GradientPaint(x, y, new Color(0x451c36), x, y+h, new Color(0x150f21)));
        g.fillRect(x,y,w,h);
        g.setColor(GOLD);
        g.drawRect(x+5,y+5,w-10,h-10);
        g.setFont(new Font("Serif", Font.BOLD, size));
        var m = g.getFontMetrics();
        g.drawString(text, x+(w-m.stringWidth(text))/2, y+(h+m.getAscent()-m.getDescent())/2);
    }

    private static void emblem(Graphics2D g, Symbol s) {
        Color color = new Color(switch (s) {
            case SOL -> 0xff9a22;
            case LUNA -> 0x83b4ff;
            case LEAF -> 0x35d5a5;
            case COMET -> 0xff527e;
            case CROWN -> 0xf29623;
            case VIBE_BOOK -> 0xe3495b;
            case WILD -> 0x9861eb;
            case RIFT -> 0x13d5fc;
        });
        g.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setPaint(new GradientPaint(38,16,Color.WHITE,80,100,color));
        Shape shape;
        switch (s) {
            case SOL, COMET, WILD -> {
                int n = s == Symbol.SOL ? 12 : s == Symbol.WILD ? 8 : 5;
                Path2D star = new Path2D.Float();
                star.moveTo(64,7);
                for (int i = 1; i < n*2; i++) {
                    int r = i%2 == 0 ? 57 : 31;
                    star.lineTo(64+Math.sin(i*Math.PI/n)*r,64-Math.cos(i*Math.PI/n)*r);
                }
                star.closePath();
                shape = star;
            }
            case LUNA -> {
                var moon = new java.awt.geom.Area(new java.awt.geom.Ellipse2D.Float(15,13,99,99));
                moon.subtract(new java.awt.geom.Area(new java.awt.geom.Ellipse2D.Float(51,0,81,82)));
                shape = moon;
            }
            case LEAF -> {
                Path2D leaf = new Path2D.Float();
                leaf.moveTo(22,99); leaf.curveTo(8,29,75,38,103,10);
                leaf.curveTo(119,82,80,122,22,99);
                shape = leaf;
            }
            case CROWN -> shape = new Polygon(new int[]{12,43,64,85,116,100,28},new int[]{34,56,15,56,34,101,101},7);
            case VIBE_BOOK -> shape = new Polygon(new int[]{23,97,106,106,30,23},new int[]{20,11,22,101,115,105},6);
            case RIFT -> shape = new Polygon(new int[]{64,108,87,64,29,17},new int[]{7,46,87,119,89,51},6);
            default -> throw new AssertionError(s);
        }
        g.fill(shape);
        g.setColor(color.brighter());
        g.draw(shape);
        g.setColor(color.darker());
        switch (s) {
            case CROWN -> {
                g.fillRoundRect(26,87,77,11,4,4);
                g.setColor(new Color(0xc6224b)); g.fillOval(54,52,20,24);
            }
            case LEAF -> { g.drawLine(13,111,85,46); g.drawLine(50,78,50,53); g.drawLine(50,78,78,78); }
            case VIBE_BOOK -> {
                g.drawLine(35,21,35,111); g.setColor(GOLD); g.drawLine(35,104,104,93);
                g.setFont(new Font("Serif",Font.BOLD,43)); g.drawString("V",48,80);
            }
            case WILD -> {
                g.fillOval(32,32,64,64); g.setColor(GOLD);
                g.setFont(new Font("Serif",Font.BOLD,41)); g.drawString("W",41,78);
            }
            case SOL -> g.drawOval(38,38,52,52);
            case RIFT -> {
                g.drawLine(64,12,43,53); g.drawLine(43,53,64,113);
                g.drawLine(43,53,104,46); g.drawLine(104,46,64,113);
            }
            default -> { g.setColor(Color.WHITE); g.fillOval(40,47,10,10); }
        }
    }
}
