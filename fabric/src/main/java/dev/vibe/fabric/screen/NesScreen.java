package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.module.NesEmulatorModule;
import dev.vibe.fabric.module.NesRuntime;
import java.io.File;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;

public final class NesScreen extends Screen {
    private static final Identifier FRAME = Identifier.fromNamespaceAndPath("vibe","nes_frame");
    private final Screen parent;
    private final NesEmulatorModule module;
    private final NesRuntime runtime = new NesRuntime();
    private NativeImage pixels;
    private TextureResources texture;
    private final int[] frame = new int[NesRuntime.WIDTH * NesRuntime.HEIGHT];
    private float scale;
    private int left, top, panelWidth, panelHeight, romScroll;
    private boolean selectingRom;
    private List<File> files = List.of();

    public NesScreen(Screen parent, NesEmulatorModule module) {
        super(Component.literal("Retro emulator"));
        this.module = module;
        this.parent = parent;
    }

    @Override public void init() {
        scale = Math.min(1f, Math.min(width/638f,height/406f));
        panelWidth = Math.clamp((int)(width/scale)-18,620,820);
        panelHeight = Math.clamp((int)(height/scale)-26,380,620);
        left = ((int)(width/scale)-panelWidth)/2;
        top = ((int)(height/scale)-panelHeight)/2;
        if (pixels != null) return;
        module.refreshRoms();
        pixels = new NativeImage(256,240,true);
        texture = TextureResources.from2dImage(FRAME::toString,pixels,RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        minecraft.getTextureManager().registerProvider(FRAME,new ExternalTextureProvider(texture));
        startSelectedRom(false);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        g.pose().pushMatrix().scale(scale);
        SkeetToolPaint.window(g,font,left,top,panelWidth,panelHeight,"Retro emulator","local ROMs | built-in NES or installed RetroArch");
        int w = displayScale()*256, h = displayScale()*240;
        int x = left+18, y = top+54, side = x+w+25, right = left+panelWidth-17;
        SkeetToolPaint.panel(g,font,x-5,y-5,w+10,h+10,null);
        if (runtime.copyFrame(frame)) {
            for (int i=0;i<frame.length;i++) pixels.setPixel(i%256,i/256,0xff000000|frame[i]);
            pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(),texture.texture());
        }
        g.fill(x,y,x+w,y+h,0xff000000);
        g.blit(GuiPipeline.TEXTURED,FRAME,x,y,0f,0f,w,h,256,240,256,240);
        SkeetToolPaint.panel(g,font,side-5,top+52,right-side+10,panelHeight-72,"Cartridge");
        String[] labels = {"Game","System","Backend"};
        String[] values = {module.getRom().getValue(),systemName(),module.getBackend().getValue()};
        for (int i=0;i<3;i++) {
            int row = top+75+i*37;
            g.text(font,labels[i],side,row,0xffa4a4b0,true);
            SkeetToolPaint.row(g,side,row+11,right-side,20,false,false);
            g.text(font,font.plainSubstrByWidth(values[i],right-side-32),side+7,row+17,-1,true);
            g.text(font,"‹ ›",right-21,row+17,SkeetToolPaint.accent(.1f),true);
        }
        button(g,side,top+188,right,module.getBackend().is("RetroArch") ? "Open with RetroArch" : "Start / restart");
        button(g,side,top+214,right,"Open ROM folder");
        int sy = top+248;
        for (var line : font.split(Component.literal(runtime.getStatus()),right-side)) {
            if (sy >= top+panelHeight-100) break;
            g.text(font,line,side,sy,-1,true);
            sy += 11;
        }
        if (module.getRom().is("None") && panelHeight >= 400) {
            g.text(font,"Add owned ROM files to the ROM folder,",side,top+280,0xffa4a4b0,true);
            g.text(font,"then click the ROM row to select one.",side,top+292,0xffa4a4b0,true);
        }
        int bottom = top+panelHeight;
        g.text(font,"Controls",side,bottom-91,0xffa4a4b0,true);
        g.text(font,"A  Z       B  X",side,bottom-76,-1,true);
        g.text(font,"SELECT  Shift     START  Enter",side,bottom-62,-1,true);
        g.text(font,"D-Pad  Arrow keys",side,bottom-48,-1,true);
        if (selectingRom) {
            g.nextStratum();
            int a = left+28, b = top+34;
            SkeetToolPaint.panel(g,font,a,b,panelWidth-56,panelHeight-54,"Select local game");
            if (files.isEmpty()) g.text(font,"Put legally owned ROMs in vibe/roms, then reopen this list.",a+12,b+32,0xffa4a4b0,true);
            for (int i=0;i<visibleRows() && i+romScroll<files.size();i++) {
                String name = module.displayName(files.get(i+romScroll));
                int yy = b+22+20*i;
                SkeetToolPaint.row(g,a+5,yy,panelWidth-66,19,module.getRom().is(name),
                        hit(a,yy,a+panelWidth-56,yy+19,(int)(g.mouseX()/scale),(int)(g.mouseY()/scale)));
                g.text(font,font.plainSubstrByWidth(name,panelWidth-82),a+12,yy+5,-1,true);
            }
        }
        g.pose().popMatrix();
    }
    private void button(GuiGraphicsExtractor g,int x,int y,int right,String label) {
        SkeetToolPaint.row(g,x,y,right-x,20,false,false);
        g.fill(x+1,y+1,right-1,y+2,SkeetToolPaint.accent(.15f));
        g.text(font,label,x+(right-x-font.width(label))/2,y+6,-1,true);
    }
    private int visibleRows() { return Math.max(1,(panelHeight-84)/20); }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (!event.buttonInfo().isLeftMouse()) return false;
        int mouseX = (int)(event.x()/scale), mouseY = (int)(event.y()/scale);
        if (selectingRom) { clickRomSelector(mouseX, mouseY); return true; }
        // Use the exact same constrained scale as drawScreen.  Without
        // this, small display sizes could put the clickable controls to
        // the right of their visible location.
        int side = left + 18 + displayScale() * NesRuntime.WIDTH + 25;
        int right = left + panelWidth - 17;
        if (hit(side, top + 72, right, top + 108, mouseX, mouseY)) { module.refreshRoms(); files = module.getRoms(); selectingRom = true; romScroll = 0; return true; }
        if (hit(side, top + 109, right, top + 145, mouseX, mouseY)) { module.cycle("System"); module.saveSettings(); startSelectedRom(false); return true; }
        if (hit(side, top + 146, right, top + 182, mouseX, mouseY)) { module.cycle("Backend"); module.saveSettings(); startSelectedRom(false); return true; }
        if (hit(side, top + 188, right, top + 208, mouseX, mouseY)) { startSelectedRom(true); return true; }
        if (hit(side, top + 214, right, top + 234, mouseX, mouseY)) { module.openFolder(); return true; }

        return false;
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (!selectingRom) return false;
        romScroll = Math.clamp(romScroll+(vertical<0?1:-1),0,Math.max(0,files.size()-visibleRows()));
        return true;
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE && selectingRom) { selectingRom=false; return true; }
        int button=nesButton(event.key());
        if (button<0) return super.keyPressed(event);
        runtime.setButton(button,true);
        return true;
    }
    @Override public boolean keyReleased(KeyEvent event) {
        int button=nesButton(event.key());
        if (button<0) return super.keyReleased(event);
        runtime.setButton(button,false);
        return true;
    }
    private int nesButton(int key) {
        if (key == InputConstants.KEY_Z) return 0;
        if (key == InputConstants.KEY_X) return 1;
        if (key == InputConstants.KEY_LSHIFT || key == InputConstants.KEY_RSHIFT) return 2;
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) return 3;
        if (key == InputConstants.KEY_UP) return 4;
        if (key == InputConstants.KEY_DOWN) return 5;
        if (key == InputConstants.KEY_LEFT) return 6;
        if (key == InputConstants.KEY_RIGHT) return 7;
        return -1;
    }

    private void startSelectedRom(boolean explicitLaunch) {
        if (module.getRom().is("None")) {
            runtime.stop();
            runtime.showStatus("Select a local game to begin.");
        } else if (module.getBackend().is("RetroArch")) {
            runtime.stop();
            runtime.showStatus(explicitLaunch ? module.launchRetroArch() : "Select Open with RetroArch to launch.");
        } else if (!module.canUseBuiltIn()) {
            runtime.stop();
            runtime.showStatus("Built-in playback supports NES/FDS. Choose RetroArch for " + module.selectedSystem() + ".");
        } else runtime.start(module.getSelectedRom(), module.getRegion().is("PAL"), module.getPresentationFps().getInt());
    }

    private String systemName() {
        return module.getSystem().is("Auto") ? "Auto \u2192 " + module.selectedSystem() : module.getSystem().getValue();
    }


    private void clickRomSelector(int mouseX, int mouseY) {
        int selectorLeft = left + 28, selectorRight = left + panelWidth - 28;
        int selectorTop = top + 34, selectorBottom = top + panelHeight - 20;
        if (!hit(selectorLeft, selectorTop, selectorRight, selectorBottom, mouseX, mouseY)) { selectingRom = false; return; }
        int firstY = selectorTop + 22, row = (mouseY - firstY) / 20;
        if (mouseY < firstY || row < 0 || mouseY >= firstY + Math.max(1, (selectorBottom - firstY - 8) / 20) * 20) return;
        List<File> roms = files; int index = romScroll + row;
        if (index >= 0 && index < roms.size()) {
            module.selectRom(roms.get(index)); module.saveSettings(); selectingRom = false; startSelectedRom(false);
        }
    }

    private int displayScale() {
        int requested = Math.max(1, Math.min(module.getScale().getInt(), panelWidth >= 768 ? 2 : 1));
        // There must be room for the framebuffer, its border and the title
        // strip. Scale two is deliberately downgraded on compact GUIs.
        return NesRuntime.HEIGHT * requested <= panelHeight - 72 ? requested : 1;
    }
    private boolean hit(int left, int top, int right, int bottom, int mouseX, int mouseY) { return mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom; }

    @Override public void removed() {
        runtime.stop();
        if (pixels != null) {
            minecraft.getTextureManager().release(FRAME);
            pixels.close();
            pixels = null;
            texture = null;
        }
    }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
