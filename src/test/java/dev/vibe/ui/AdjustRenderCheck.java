package dev.vibe.ui;
import dev.vibe.Vibe;
import dev.vibe.hud.*;
import dev.vibe.identity.ClientIdentity;
import dev.vibe.module.Module;
import dev.vibe.module.ModuleManager;
import dev.vibe.module.Category;
import dev.vibe.module.impl.client.*;
import dev.vibe.module.impl.movement.*;
import dev.vibe.module.impl.visual.AnimationsModule;
import dev.vibe.path.PathTestFixture;
import dev.vibe.setting.*;
import dev.vibe.ui.clickgui.VibeClickGui;
import dev.vibe.ui.render.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import org.lwjgl.BufferUtils;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/** Real fonts, item geometry, clipping, input targets and native block poses. */
public final class AdjustRenderCheck {
    public static void verify(Minecraft mc,ModuleManager modules,Path out)throws Exception{
        mc.displayWidth=1280;mc.displayHeight=720;mc.gameSettings.guiScale=1;
        PathTestFixture.set(Vibe.class,Vibe.getInstance(),"config",new dev.vibe.config.VibeConfig(out.resolve("adjust-config").toFile()));
        dev.vibe.camera.DroneCollisionsTest.registerBlocks();dev.vibe.ui.render.esp.EspRenderCheck.installItemRenderer(mc);
        ClickGuiModule click=register(modules,new ClickGuiModule());click.getTheme().setValue(ClickGuiModule.ADJUST_SEPARATED);
        HudModule hud=register(modules,new HudModule());Controls controls=register(modules,new Controls());register(modules,new StepModule());register(modules,new JesusModule());register(modules,new NoFallModule());register(modules,new AntiAimModule());register(modules,new QolModule());register(modules,new JoinClaimModule());AnimationsModule animations=register(modules,new AnimationsModule());hud.synchronizeArrayListModules();
        VibeClickGui gui=new VibeClickGui();gui.setWorldAndResolution(mc,1280,720);draw(gui,-1,-1);save(out.resolve("adjust-columns.png"));
        Object workspace=read(gui,"adjust"),row=find(workspace,"MODULE",controls,null,-1);
        List<String> tabs=new ArrayList<>();
        for(Object panel:(List<?>)read(workspace,"panels")) tabs.add((String)read(read(panel,"tab"),"label"));
        if(!tabs.equals(Arrays.asList("Combat","Exploits","Movement","Player","Render","Configuration"))) throw new AssertionError("Adjust tab order changed");
        Object firstHeader=find(workspace,"HEADER",null,null,-1);
        if(Math.abs(guiCoordinate(workspace,(Integer)read(firstHeader,"y"))-160)>1
                || Math.abs(guiCoordinate(workspace,(Integer)read(firstHeader,"x"))-181)>1) {
            throw new AssertionError("Adjust tabs are misplaced at native scale");
        }
        find(workspace,"NEW_CONFIG",null,null,-1);
        find(workspace,"ONLINE",null,null,-1);
        GuiInput.keyTyped(gui,'\r',Keyboard.KEY_RETURN);
        GuiInput.keyTyped(gui,'J',Keyboard.KEY_J);
        GuiInput.keyTyped(gui,'e',Keyboard.KEY_E);
        GuiInput.keyTyped(gui,'s',Keyboard.KEY_S);
        GuiInput.keyTyped(gui,'u',Keyboard.KEY_U);
        GuiInput.keyTyped(gui,'s',Keyboard.KEY_S);
        draw(gui,-1,-1);
        for(Object hit:(List<?>)read(workspace,"hits")) {
            if(read(hit,"kind").toString().equals("MODULE") && !((Module)read(hit,"module")).getRawName().equals("Jesus")) {
                throw new AssertionError("Adjust search showed an unrelated module");
            }
        }
        GuiInput.keyTyped(gui,'\u001b',Keyboard.KEY_ESCAPE);
        draw(gui,-1,-1);
        assertNoEye(workspace);
        click(gui,row,1);draw(gui,guiCoordinate(workspace,center(row,"x","w")),guiCoordinate(workspace,center(row,"y","h")));
        boolean before=hud.getArrayListModules().isSelected(controls.getRawName());click(gui,find(workspace,"EYE",controls,null,-1),0);if(hud.getArrayListModules().isSelected(controls.getRawName())==before)throw new AssertionError("Eye did not update Vibe's arraylist selector");
        draw(gui,-1,-1);assertNoEye(workspace);
        click(gui,find(workspace,"SETTING",null,controls.toggle,-1),0);
        if(!controls.toggle.isEnabled())throw new AssertionError("Adjust switch did not change its setting");
        click(gui,find(workspace,"SETTING",null,controls.mode,-1),0);draw(gui,-1,-1);
        if(!controls.mode.is("Second"))throw new AssertionError("Adjust mode did not cycle forward");
        click(gui,find(workspace,"SETTING",null,controls.mode,-1),1);draw(gui,-1,-1);
        if(!controls.mode.is("First"))throw new AssertionError("Adjust mode did not cycle backwards");
        click(gui,find(workspace,"SETTING",null,controls.multi,-1),0);draw(gui,-1,-1);
        click(gui,findOption(workspace,controls.multi,"Two"),0);
        if(!controls.multi.isSelected("Two"))throw new AssertionError("Adjust group did not apply its option");
        int separatedColorY=(Integer)read(find(workspace,"SETTING",null,controls.color,-1),"y");
        click(gui,find(workspace,"SETTING",null,controls.color,-1),0);draw(gui,-1,-1);
        click(gui,find(workspace,"COLOR",null,controls.color,1),0);click(gui,find(workspace,"COLOR",null,controls.color,0),0);click(gui,find(workspace,"COLOR",null,controls.color,2),0);if(Math.abs(controls.color.getAlpha()-128)>4)throw new AssertionError("Inline alpha picker ignored its hit rectangle");
        double old=controls.number.getDouble();Object slider=find(workspace,"SLIDER",null,controls.number,-1);Method wheel=workspace.getClass().getDeclaredMethod("wheel",int.class,int.class,int.class);wheel.setAccessible(true);wheel.invoke(workspace,guiCoordinate(workspace,center(slider,"x","w")),guiCoordinate(workspace,center(slider,"y","h")),-120);if(controls.number.getDouble()!=old)throw new AssertionError("Scrolling changed a slider");
        click(gui,slider,0);if(Math.abs(controls.number.getDouble()-5)>.2)throw new AssertionError("Slider click not mapped to its track");draw(gui,-1,-1);save(out.resolve("adjust-picker.png"));
        float physicalWidth = (Integer)read(row,"w") * (Float)read(workspace,"scale");
        if(physicalWidth<148||physicalWidth>153)throw new AssertionError("Adjust columns exceed the intended physical density");
        gui.onGuiClosed();VibeClickGui reopened=new VibeClickGui();
        mc.gameSettings.guiScale=3;ScaledResolution resolution=new ScaledResolution(mc);
        reopened.setWorldAndResolution(mc,resolution.getScaledWidth(),resolution.getScaledHeight());
        ClientChangesRenderCheck.frame(1280,720);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(0,resolution.getScaledWidth_double(),resolution.getScaledHeight_double(),0,-1000,1000);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        reopened.drawScreen(-1,-1,1);
        Object scaled=read(reopened,"adjust"),scaledRow=find(scaled,"MODULE",controls,null,-1);
        if(Math.abs((Integer)read(scaledRow,"w")*(Float)read(scaled,"scale")*3-physicalWidth)>.01F)throw new AssertionError("Adjust density changed with Minecraft GUI scale");
        if(hud.getArrayListModules().isSelected(controls.getRawName())==before)throw new AssertionError("Eye selection lost on reopen");
        save(out.resolve("adjust-gui-scale-3.png"));
        reopened.drawScreen(guiCoordinate(scaled,center(scaledRow,"x","w")),guiCoordinate(scaled,center(scaledRow,"y","h")),1);
        find(scaled,"EYE",controls,null,-1);
        if(GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)||GL11.glGetError()!=0)throw new AssertionError("Scaled Adjust leaked GL state");
        reopened.onGuiClosed();mc.gameSettings.guiScale=1;
        click.getTheme().setValue(ClickGuiModule.ADJUST_COMPACT);
        VibeClickGui compact=new VibeClickGui();
        compact.setWorldAndResolution(mc,1280,720);
        draw(compact,-1,-1);
        Object compactWorkspace=read(compact,"adjust"),compactRow=find(compactWorkspace,"MODULE",controls,null,-1);
        if(!read(compactRow,"h").equals(read(row,"h")))throw new AssertionError("Adjust separator preference changed the shared module row height");
        assertNoEye(compactWorkspace);
        click(compact,find(compactWorkspace,"SETTING",null,controls.multi,-1),0);draw(compact,-1,-1);
        int compactColorY=(Integer)read(find(compactWorkspace,"SETTING",null,controls.color,-1),"y");
        if(separatedColorY-compactColorY!=1)throw new AssertionError("Adjust separator was not half an OpenAdjust unit");
        save(out.resolve("adjust-compact.png"));
        Object compactToggle=find(compactWorkspace,"SETTING",null,controls.toggle,-1);
        click(compact,compactToggle,0);
        if(controls.toggle.isEnabled())throw new AssertionError("Compact Adjust did not share the module settings");
        click.getAdjustScale().setValue(120.0);
        draw(compact,-1,-1);
        if((Float)read(compactWorkspace,"scale")<=1.125F)throw new AssertionError("Adjust Scale setting did not affect the workspace");
        click.getAdjustScale().resetToDefault();
        compact.onGuiClosed();
        hud.targetHud.mode.setValue("Adjust");ClientChangesRenderCheck.frame(1280,720);TargetHudRenderer renderer=new TargetHudRenderer();TargetHudData sample=TargetHudData.sample();int width=renderer.width(hud.targetHud,sample,mc.fontRendererObj);if(renderer.height(hud.targetHud)!=24||width!=80)throw new AssertionError("Adjust target card is not source-sized");
        GL11.glPushMatrix();GL11.glTranslatef(80,80,0);GL11.glScalef(5,5,1);renderer.draw(hud.targetHud,sample,mc.fontRendererObj,0,0,width,()->{},true,System.currentTimeMillis());GL11.glPopMatrix();save(out.resolve("adjust-target-hud.png"));renderer.close();
        chatActions(mc,hud,out);
        mc.thePlayer=PathTestFixture.allocate(NovolineRenderCheck.PosePlayer.class);
        try{int count=0;for(String mode:animations.getBlockingStyle().getModes())if(mode.startsWith("Adjust ")){animations.getBlockingStyle().setValue(mode);GL11.glPushMatrix();GL11.glLoadIdentity();try{NovolineAnimations.begin(animations,.5F);if(!NovolineAnimations.transform(.3F,0))throw new AssertionError("Missing "+mode);FloatBuffer matrix=BufferUtils.createFloatBuffer(16);GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX,matrix);for(int n=0;n<16;n++)if(!Float.isFinite(matrix.get(n)))throw new AssertionError("Nonfinite "+mode);}finally{NovolineAnimations.end();GL11.glPopMatrix();}count++;}if(count!=13)throw new AssertionError("Expected 13 sword styles, got "+count);}finally{mc.thePlayer=null;}
        for(String theme:new String[]{ClickGuiModule.ADJUST_SEPARATED,ClickGuiModule.ADJUST_COMPACT}){
            click.getTheme().setValue(theme);
            for(int[] size:new int[][]{{854,480},{480,300}}){mc.displayWidth=size[0];mc.displayHeight=size[1];VibeClickGui small=new VibeClickGui();small.setWorldAndResolution(mc,size[0],size[1]);ClientChangesRenderCheck.frame(size[0],size[1]);small.drawScreen(50,50,1);if(GL11.glGetError()!=0)throw new AssertionError(theme+" GL error at "+size[0]);small.onGuiClosed();}
        }
        System.out.println("Both Adjust themes, source tab geometry, search, eye/slider/HSBA controls, scroll input, compact TargetHUD and all 13 source poses passed.");
    }
    private static void chatActions(Minecraft mc,HudModule hud,Path out)throws Exception{
        HudManager manager=new HudManager(out.resolve("adjust-chat-layout").toFile());PathTestFixture.set(Vibe.class,Vibe.getInstance(),"hudManager",manager);
        ClientIdentity previousIdentity=Vibe.getInstance().getIdentity();
        ClientIdentity identity=new ClientIdentity(out.resolve("adjust-chat-profile").toFile());
        PathTestFixture.set(Vibe.class,Vibe.getInstance(),"identity",identity);
        mc.thePlayer=PathTestFixture.allocate(NovolineRenderCheck.PosePlayer.class);mc.theWorld=PathTestFixture.allocate(net.minecraft.client.multiplayer.WorldClient.class);mc.ingameGUI=PathTestFixture.allocate(GuiIngame.class);
        GuiNewChat chat=new GuiNewChat(mc);PathTestFixture.set(GuiIngame.class,mc.ingameGUI,"persistantChatGUI",chat);hud.setEnabled(true);
        dev.vibe.command.VibeChatGui screen=new dev.vibe.command.VibeChatGui();
        for(int scale:new int[]{1,2})for(boolean custom:new boolean[]{false,true}){
            mc.gameSettings.guiScale=scale;ScaledResolution res=new ScaledResolution(mc);screen.setWorldAndResolution(mc,res.getScaledWidth(),res.getScaledHeight());mc.currentScreen=screen;
            if(hud.getHudElements().isSelected(HudManager.CHAT)!=custom)hud.getHudElements().toggle(HudManager.CHAT);
            net.minecraft.util.IChatComponent root=new net.minecraft.util.ChatComponentText("A message with clickable metadata");ChatLine line=new ChatLine(0,root,0);ChatActions.track(line,root);
            List<ChatLine> drawn=new ArrayList<>(Collections.singletonList(line));PathTestFixture.set(GuiNewChat.class,chat,"drawnChatLines",drawn);PathTestFixture.set(GuiNewChat.class,chat,"chatLines",new ArrayList<>(drawn));
            ClientChangesRenderCheck.frame(1280,720);GL11.glMatrixMode(GL11.GL_PROJECTION);GL11.glLoadIdentity();GL11.glOrtho(0,res.getScaledWidth(),res.getScaledHeight(),0,-1000,1000);GL11.glMatrixMode(GL11.GL_MODELVIEW);GL11.glLoadIdentity();
            float x,y,s=chat.getChatScale();
            if(custom){HudManager.HudElement element=manager.getElement(HudManager.CHAT);element.setTheme("Skeet");element.setScale(1.35F);element.moveTo(30,80,res);PathTestFixture.set(HudChat.class,null,"wrappedChat",chat);PathTestFixture.set(HudChat.class,null,"wrappedWidth",hud.chat.width.getInt()-12);manager.drawChat();Thread.sleep(210);manager.drawChat();
                Field rows=ChatActions.class.getDeclaredField("CUSTOM");rows.setAccessible(true);List<?> values=(List<?>)rows.get(null);if(values.isEmpty())throw new AssertionError("Scaled custom chat did not publish action geometry");Object row=values.get(0);Method action=row.getClass().getDeclaredMethod("actionsX");action.setAccessible(true);x=(Float)action.invoke(row);y=((Float)read(row,"top")+(Float)read(row,"bottom"))/2;s=(Float)read(row,"scale");
            }else{x=chat.getChatWidth()+5*s+2;y=res.getScaledHeight()-28-9*s/2;}
            if(ChatActions.draw((int)(x+s),(int)y).isEmpty())throw new AssertionError("Copy button not reachable: custom="+custom+", GUI scale="+scale);
            if(!ChatActions.draw((int)(x+24*s),(int)y).contains("Translate message"))throw new AssertionError("Translate button not reachable: custom="+custom+", GUI scale="+scale);
            assertImeInput(screen);
            int right=res.getScaledWidth();
            int controlY=res.getScaledHeight()-42;
            int firstLanguageY=res.getScaledHeight()-191;
            boolean previous=identity.isOutgoingChatTranslated();
            mousePress(mc,screen,right-200,controlY);
            if(previous==identity.isOutgoingChatTranslated())throw new AssertionError("Outgoing translation toggle did not respond");
            String language=identity.getOutgoingChatLanguage().equals("Japanese")?"Spanish":"Japanese";
            mousePress(mc,screen,right-30,controlY);
            for(char letter:language.toCharArray())GuiInput.keyTyped(screen,letter,Keyboard.KEY_NONE);
            screen.drawScreen(right-30,firstLanguageY,0);
            if(GL11.glGetError()!=0)throw new AssertionError("Translation controls leaked GL state");
            mousePress(mc,screen,right-30,firstLanguageY);
            if(!language.equals(identity.getOutgoingChatLanguage()))throw new AssertionError("Outgoing language selection did not respond");
            GuiInput.mouseClicked(screen,(int)(x+11*s),(int)y,0);if(!drawn.isEmpty())throw new AssertionError("Remove click did not consume native/custom chat action");
        }
        PathTestFixture.set(Vibe.class,Vibe.getInstance(),"identity",previousIdentity);
        mc.gameSettings.guiScale=1;mc.currentScreen=null;mc.theWorld=null;mc.thePlayer=null;
    }

    private static void mousePress(Minecraft mc, GuiChat screen, int x, int y) throws Exception {
        PathTestFixture.set(Mouse.class, null, "event_x", x * mc.displayWidth / screen.width);
        PathTestFixture.set(Mouse.class, null, "event_y", mc.displayHeight - 1 - y * mc.displayHeight / screen.height);
        PathTestFixture.set(Mouse.class, null, "eventButton", 0);
        try {
            PathTestFixture.set(Mouse.class, null, "eventState", true);
            screen.handleMouseInput();
            PathTestFixture.set(Mouse.class, null, "eventState", false);
            screen.handleMouseInput();
        } finally {
            PathTestFixture.set(Mouse.class, null, "eventButton", -1);
            PathTestFixture.set(Mouse.class, null, "eventState", false);
        }
    }

    private static void assertImeInput(GuiChat screen) throws Exception {
        Field inputField = GuiChat.class.getDeclaredField("inputField");
        inputField.setAccessible(true);
        GuiTextField input = (GuiTextField) inputField.get(screen);
        input.setText(" /msg Alex ");
        input.setCursorPositionEnd();
        Field currentEvent = Keyboard.class.getDeclaredField("current_event");
        currentEvent.setAccessible(true);
        Object event = currentEvent.get(null);
        Class<?> eventType = event.getClass();
        try {
            // WindowsKeyboard queues committed IME characters with KEY_NONE and state=false.
            PathTestFixture.set(eventType, event, "key", Keyboard.KEY_NONE);
            PathTestFixture.set(eventType, event, "state", false);
            for (char character : "\u4f60\u597d".toCharArray()) {
                PathTestFixture.set(eventType, event, "character", (int)character);
                screen.handleKeyboardInput();
            }
            if (!input.getText().equals(" /msg Alex \u4f60\u597d")) {
                throw new AssertionError("Chat lost committed IME text");
            }
        } finally {
            PathTestFixture.set(eventType, event, "character", 0);
            input.setText("");
        }
    }
    private static void draw(GuiScreen gui,int x,int y)throws Exception{ClientChangesRenderCheck.frame(1280,720);gui.drawScreen(x,y,1);if(GL11.glGetError()!=0)throw new AssertionError("Adjust GL state error");}
    private static Object find(Object workspace,String kind,Module module,Setting<?> setting,int part)throws Exception{for(Object hit:(List<?>)read(workspace,"hits"))if(read(hit,"kind").toString().equals(kind)&&(module==null||read(hit,"module")==module)&&(setting==null||read(hit,"setting")==setting)&&(part<0||(Integer)read(hit,"part")==part))return hit;throw new AssertionError("Missing Adjust "+kind+" control");}
    private static Object findOption(Object workspace,Setting<?> setting,String option)throws Exception{
        for(Object hit:(List<?>)read(workspace,"hits"))if(read(hit,"kind").toString().equals("OPTION")&&read(hit,"setting")==setting&&option.equals(read(hit,"option")))return hit;
        throw new AssertionError("Missing Adjust option "+option);
    }
    private static int center(Object h,String a,String b)throws Exception{return (Integer)read(h,a)+(Integer)read(h,b)/2;}
    private static void click(GuiScreen gui,Object h,int button)throws Exception{Object workspace=read(gui,"adjust");int x=guiCoordinate(workspace,center(h,"x","w")),y=guiCoordinate(workspace,center(h,"y","h"));GuiInput.mouseClicked(gui,x,y,button);GuiInput.mouseReleased(gui,x,y,button);}
    private static int guiCoordinate(Object workspace,int value)throws Exception{return Math.round(value*(Float)read(workspace,"scale"));}
    private static void assertNoEye(Object workspace)throws Exception{for(Object hit:(List<?>)read(workspace,"hits"))if(read(hit,"kind").toString().equals("EYE"))throw new AssertionError("Eye visible away from a module row");}
    private static Object read(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private static <T extends Module>T register(ModuleManager modules,T module){modules.registerDynamic(module);return module;}
    private static void save(Path path)throws Exception{ByteBuffer b=BufferUtils.createByteBuffer(1280*720*4);GL11.glReadPixels(0,0,1280,720,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,b);BufferedImage image=new BufferedImage(1280,720,BufferedImage.TYPE_INT_ARGB);for(int y=0;y<720;y++)for(int x=0;x<1280;x++){int i=(y*1280+x)*4;image.setRGB(x,719-y,0xFF000000|(b.get(i)&255)<<16|(b.get(i+1)&255)<<8|(b.get(i+2)&255));}ImageIO.write(image,"PNG",path.toFile());}
    private static final class Controls extends Module{
        final BooleanSetting toggle=addSetting(new BooleanSetting("Show labels",false));
        final NumberSetting number=addSetting(new NumberSetting("Speed",2,0,10,.1));final RangeSetting range=addSetting(new RangeSetting("Delay",2,6,0,10,.1));final ModeSetting mode=addSetting(new ModeSetting("Mode","First","First","Second"));final MultiSelectSetting multi=addSetting(new MultiSelectSetting("Options",Arrays.asList("One","Two"),Collections.singletonList("One")));final ColorSetting color=addSetting(new ColorSetting("Color",0xFF2DE2C2));final StringSetting text=addSetting(new StringSetting("Text","Vibe",100,null));Controls(){super("Control preview","Rendering fixture",Category.COMBAT,0);}
    }
}
