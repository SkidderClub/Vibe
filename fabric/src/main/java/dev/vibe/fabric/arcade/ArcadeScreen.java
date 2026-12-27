package dev.vibe.fabric.arcade;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.arcade.Arcade.*;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.system.MemoryStack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.sdl.SDLVideo.*;

/** These games use matrix stacks, display lists and immediate mode. Give them
 * their own GL context and transfer the final frame through a Minecraft texture. */
public final class ArcadeScreen extends Screen {
    private static final Identifier FRAME=Identifier.fromNamespaceAndPath("vibe","arcade_frame");
    private static ArcadeScreen active;
    private static final ArcadeStats stats = new ArcadeStats();
    public static ArcadeStats statistics(){return stats;}

    public static final class ArcadeStats {
        private final Path file = VibeFabric.DIRECTORY.resolve("arcade-statistics.properties");
        private final Properties totals = new Properties();
        private boolean dirty;

        private ArcadeStats() {
            if (!Files.isRegularFile(file)) return;
            try (var input = Files.newInputStream(file)) {
                totals.load(input);
            } catch (IOException | IllegalArgumentException error) {
                VibeFabric.LOGGER.warn("Could not read arcade statistics", error);
            }
        }

        private long total(String key) {
            try { return Math.max(0, Long.parseLong(totals.getProperty(key, "0"))); }
            catch (NumberFormatException ignored) { return 0; }
        }

        private void add(String key, long count) {
            if (count <= 0) return;
            totals.setProperty(key, Long.toString(total(key) + count));
            dirty = true;
        }

        public long gtaKills() { return total("gtaKills"); }
        public long battlefrontKills() { return total("battlefrontKills"); }
        public void recordGtaKill() { add("gtaKills", 1); }
        public void recordBattlefrontKill() { add("battlefrontKills", 1); }

        private void save() {
            if (!dirty) return;
            try {
                Files.createDirectories(file.getParent());
                Path temp = Files.createTempFile(file.getParent(), "vibe-arcade", ".tmp");
                try {
                    try (var output = Files.newOutputStream(temp)) {
                        totals.store(output, "Vibe arcade statistics");
                    }
                    try {
                        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                    } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                    }
                    dirty = false;
                } finally {
                    Files.deleteIfExists(temp);
                }
            } catch (IOException error) {
                VibeFabric.LOGGER.warn("Could not save arcade statistics", error);
            }
        }
    }
    private final Modules.Module module;
    private final Modules registry;
    private GuiScreen game;
    private long window,context;
    private GLCapabilities capabilities;
    private NativeImage pixels;
    private TextureResources texture;
    private boolean leaving, editing;
    private String error;
    private Screen next;
    public ArcadeScreen(Modules registry, Modules.Module module) {
        super(Component.literal(module.name()));
        this.registry=registry;this.module=module;
    }
    public boolean gta7(){return module==registry.gta7;}
    public boolean deployed(){
        return game instanceof dev.vibe.ui.game.Battlefront3Gui battle && battle.deployed();
    }

    public boolean ready(){
        return game!=null&&error==null&&(!(game instanceof dev.vibe.ui.game.Gta8Gui city)||city.rendererReady());
    }
    public static Screen current(){return active;}
    public static void exit(Screen next){active.next=next;active.leaving=true;}

    private void runGame(Runnable render) {
        long prior=SDL_GL_GetCurrentContext(),owner=SDL_GL_GetCurrentWindow();
        var previous=prior==0?null:GL.getCapabilities();
        try {
            if(context==0) createContext();
            if(!SDL_GL_MakeCurrent(window,context)) throw new IllegalStateException("Cannot activate arcade context");
            GL.setCapabilities(capabilities);
            render.run();
        } finally {
            if(!SDL_GL_MakeCurrent(owner,prior)) throw new IllegalStateException("Cannot restore game context");
            GL.setCapabilities(previous);
        }
    }

    private void createContext() {
        int[] attrs={SDL_GL_CONTEXT_MAJOR_VERSION,SDL_GL_CONTEXT_MINOR_VERSION,SDL_GL_CONTEXT_PROFILE_MASK,
                SDL_GL_CONTEXT_FLAGS, SDL_GL_SHARE_WITH_CURRENT_CONTEXT,SDL_GL_DEPTH_SIZE};
        int[] values={3,3,SDL_GL_CONTEXT_PROFILE_COMPATIBILITY,0,0,24};
        int[] saved={3,3,SDL_GL_CONTEXT_PROFILE_CORE,0,0,24};
        try(var stack=MemoryStack.stackPush()) {
            var temp=stack.mallocInt(1);
            for(int i=0;i<attrs.length;i++) if(SDL_GL_GetAttribute(attrs[i],temp)) saved[i]=temp.get(0);
            for(int i=0;i<attrs.length;i++) SDL_GL_SetAttribute(attrs[i],values[i]);
            window=SDL_CreateWindow("Vibe Arcade",pixels.getWidth(),pixels.getHeight(),SDL_WINDOW_OPENGL|SDL_WINDOW_HIDDEN);
            if(window==0||(context=SDL_GL_CreateContext(window))==0)
                throw new IllegalStateException("OpenGL 3.3 compatibility context unavailable");
            capabilities=GL.createCapabilities();
            if(capabilities.glBegin==0) throw new IllegalStateException("OpenGL compatibility functions unavailable");
        } finally {
            for(int i=0;i<attrs.length;i++) SDL_GL_SetAttribute(attrs[i],saved[i]);
        }
    }

    @Override public void init() {
        active=this;
        editing=false;
        leaving=false;next=null;
        if(error!=null)return;
        var view=minecraft.getWindow();
        int w=view.getWidth(),h=view.getHeight();
        if(pixels==null||pixels.getWidth()!=w||pixels.getHeight()!=h) {
            releaseFrame();
            pixels=new NativeImage(w,h,true);
            texture=TextureResources.from2dImage(FRAME::toString,pixels,RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            minecraft.getTextureManager().registerProvider(FRAME,new ExternalTextureProvider(texture));
            if(window!=0)SDL_SetWindowSize(window,w,h);
        }
        try {
            runGame(()->{
                if(game==null) game=module==registry.gta7?new dev.vibe.ui.game.Gta7Gui():
                    module==registry.gta8.module?new dev.vibe.ui.game.Gta8Gui(registry.gta8):new dev.vibe.ui.game.Battlefront3Gui();
                game.width=width;game.height=height;
                game.mc.displayWidth=w;game.mc.displayHeight=h;
                game.initGui();
            });
        } catch(RuntimeException|LinkageError failure) { fail(failure); }
    }

    private void fail(Throwable failure) {
        error=module.name()+" could not start. See latest.log.";
        org.slf4j.LoggerFactory.getLogger("Vibe Arcade").error(error,failure);
        Mouse.setGrabbed(false);
    }

    private void draw(int x,int y) {
        int w=pixels.getWidth(),h=pixels.getHeight();
        if(Mouse.grabbed)try(var stack=MemoryStack.stackPush()){
            var dx=stack.mallocFloat(1);var dy=stack.mallocFloat(1);
            SDLMouse.SDL_GetRelativeMouseState(dx,dy);
            Mouse.dx=Math.round(dx.get(0));Mouse.dy=-Math.round(dy.get(0));
        }
        glViewport(0,0,w,h);
        glClearColor(0,0,0,1);glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
        glMatrixMode(GL_PROJECTION);glLoadIdentity();glOrtho(0,width,height,0,-1000,1000);
        glMatrixMode(GL_MODELVIEW);glLoadIdentity();
        glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);glDisable(GL_LIGHTING);
        glEnable(GL_BLEND);glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
        glColor4f(1,1,1,1);
        game.drawScreen(x,y,0);
        if(game instanceof dev.vibe.ui.game.Gta8Gui city && city.rendererFailure()!=null)
            throw new IllegalStateException(city.rendererFailure());
        // Text and icons write their own alpha. Make the frame opaque, or Minecraft shows through around them.
        glDisable(GL_SCISSOR_TEST);glColorMask(false,false,false,true);
        glClearColor(0,0,0,1);glClear(GL_COLOR_BUFFER_BIT);glColorMask(true,true,true,true);
        // The GL back buffer starts at the lower left. Flip the blit below.
        glReadPixels(0,0,w,h,GL_RGBA,GL_UNSIGNED_BYTE,pixels.getPixelBytes());
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        if(leaving){editing=next!=null;minecraft.gui.setScreen(next);return;}
        if(error==null)try {
            runGame(()->draw(g.mouseX(),g.mouseY()));
            pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(),texture.texture());
            int w=pixels.getWidth(),h=pixels.getHeight();
            g.blit(GuiPipeline.TEXTURED,FRAME,0,0,0f,h,width,height,w,-h,w,h);
        } catch(RuntimeException|LinkageError failure) {fail(failure);}
        if(error!=null)g.centeredText(font,error,width/2,height/2,0xffff8888);
    }

    private interface Input {void run() throws IOException;}
    private boolean input(Input action) {
        if(error!=null||leaving||game==null)return false;
        try {runGame(()->{try{action.run();}catch(IOException ex){throw new java.io.UncheckedIOException(ex);}});}
        catch(RuntimeException ex){fail(ex);}
        return true;
    }
    @Override public boolean keyPressed(KeyEvent event){
        return input(()->game.keyTyped((char)0,event.key()))||super.keyPressed(event);
    }
    private boolean mouse(double x,double y,int button,boolean down,int wheel) {
        return input(()->{game.mx=(int)x;game.my=(int)y;Mouse.button=button;Mouse.pressed=down;Mouse.wheel=wheel;game.handleMouseInput();});
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice){return mouse(e.x(),e.y(),Arcade.mouseIndex(e.button()),true,0);}
    @Override public boolean mouseReleased(MouseButtonEvent e){return mouse(e.x(),e.y(),Arcade.mouseIndex(e.button()),false,0);}
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){
        return input(()->game.mouseClickMove((int)e.x(),(int)e.y(),Arcade.mouseIndex(e.button()),0));
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return mouse(x,y,-1,false,(int)(dy*120));}
    private void releaseFrame(){
        if(pixels!=null){minecraft.getTextureManager().release(FRAME);pixels.close();pixels=null;}
    }
    @Override public void removed() {
        if(editing)return;
        try {
            if(game!=null&&capabilities!=null)runGame(()->{
                try { game.onGuiClosed(); }
                finally {
                    dev.vibe.ui.NeverLoseFont.BOLD.close();
                    dev.vibe.ui.NeverLoseFont.REGULAR.close();
                }
            });
        }
        finally {
            Mouse.setGrabbed(false);
            if(context!=0)SDL_GL_DestroyContext(context);
            if(window!=0)SDL_DestroyWindow(window);
            context=window=0;game=null;active=null;
            releaseFrame();
            stats.save();
        }
    }
}
