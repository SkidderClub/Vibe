package dev.vibe.ui.clickgui;

import dev.vibe.Vibe;
import dev.vibe.module.Category;
import dev.vibe.module.Module;
import dev.vibe.module.impl.client.ClickGuiModule;
import dev.vibe.language.LanguageManager;
import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ColorSetting;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.MultiSelectSetting;
import dev.vibe.setting.NumberSetting;
import dev.vibe.setting.RangeSetting;
import dev.vibe.setting.Setting;
import dev.vibe.setting.StringSetting;
import dev.vibe.ui.GuiClip;
import dev.vibe.ui.KawaseBlur;
import dev.vibe.ui.RenderUtils;
import dev.vibe.ui.ScrollingText;
import dev.vibe.ui.render.ParticlesRenderer;
import dev.vibe.ui.render.WaifuRenderer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Date;
import java.text.SimpleDateFormat;
import java.awt.Color;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/** All layouts edit the same Module/Setting objects and share config persistence. */
public final class VibeClickGui extends GuiScreen {

    private static final int PANEL_WIDTH = 176;
    private static final int COLOR_POPUP_WIDTH = 116;
    private static final int COLOR_POPUP_HEIGHT = 145;
    private static final int SKEET_WIDTH = 380;
    private static final int SKEET_HEIGHT = 355;
    private static final int SKEET_MIN_WIDTH = 300;
    private static final int SKEET_MIN_HEIGHT = 220;
    private static final int SKEET_SIDEBAR_WIDTH = 50;
    private static final Map<Category, int[]> SAVED_PANELS = new EnumMap<Category, int[]>(Category.class);
    private static final Set<String> SAVED_EXPANDED = new HashSet<String>();
    private static final Set<String> SAVED_OPEN_SETTINGS = new HashSet<String>();
    private static int SAVED_SKEET_X = Integer.MIN_VALUE;
    private static int SAVED_SKEET_Y = Integer.MIN_VALUE;
    private static int SAVED_SKEET_SCROLL;
    private static int SAVED_SKEET_WIDTH = SKEET_WIDTH;
    private static int SAVED_SKEET_HEIGHT = SKEET_HEIGHT;
    private static Category SAVED_SKEET_CATEGORY = Category.COMBAT;
    private final Map<Category, Panel> panels = new EnumMap<Category, Panel>(Category.class);
    private final Set<Module> expandedModules = Collections.newSetFromMap(new IdentityHashMap<Module, Boolean>());
    private final Set<MultiSelectSetting> openSelections = Collections.newSetFromMap(new IdentityHashMap<MultiSelectSetting, Boolean>());
    private final List<Target> targets = new ArrayList<Target>();
    private final ParticlesRenderer clickGuiParticles = new ParticlesRenderer();
    private final NeverLoseWorkspace neverLose = new NeverLoseWorkspace();
    private final XanaxWorkspace xanax = new XanaxWorkspace();
    private final DropdownWorkspace dropdown = new DropdownWorkspace();
    private final BreezeWorkspace breeze = new BreezeWorkspace();
    private final AdjustWorkspace adjust=new AdjustWorkspace();
    private final LavalampWorkspace lavalamp = new LavalampWorkspace();
    private String dropdownPanel;
    private int dropdownTop, dropdownBottom;
    private Setting<?> editing;
    private String editBuffer = "";
    private GuiTextField textEditor;
    private Panel dragging;
    private Target draggingSlider;
    private RangeSetting.Drag rangeDrag;
    private ColorPopup colorPopup;
    private ColorPopupPart draggingColor;
    private Module bindingModule;
    private Category skeetCategory = Category.COMBAT;
    private int skeetX = Integer.MIN_VALUE;
    private int skeetY = Integer.MIN_VALUE;
    private int skeetScroll;
    private int skeetMaxScroll;
    private dev.vibe.ui.ScrollbarDrag skeetScrollbar;
    private int skeetWidth = SKEET_WIDTH;
    private int skeetHeight = SKEET_HEIGHT;
    private boolean draggingSkeet;
    private boolean resizingSkeet;
    private int skeetDragOffsetX;
    private int skeetDragOffsetY;
    private int dragOffsetX;
    private int dragOffsetY;

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        if(isDropdownTheme()){
            commitEditing();editing=null;textEditor=null;draggingSlider=null;rangeDrag=null;
            colorPopup=null;draggingColor=null;bindingModule=null;dropdown.release();
            dropdown.opened();
        }
        int columns = width >= 1000 ? Category.values().length : (width >= 650 ? 3 : 2);
        int index = 0;
        for (Category category : Category.values()) {
            Panel panel = panels.get(category);
            if (panel == null) {
                int[] saved = SAVED_PANELS.get(category);
                int x = saved == null ? 12 + (index % columns) * (PANEL_WIDTH + 10) : saved[0];
                int y = saved == null ? 42 + (index / columns) * 230 : saved[1];
                panels.put(category, new Panel(category, x, y));
            }
            index++;
        }
        for (Module module : Vibe.getInstance().getModuleManager().getModules()) {
            if (SAVED_EXPANDED.contains(module.getId())) {
                expandedModules.add(module);
            }
            for (Setting<?> setting : module.getSettings()) {
                if (setting instanceof MultiSelectSetting && SAVED_OPEN_SETTINGS.contains(settingKey(module, setting))) {
                    openSelections.add((MultiSelectSetting) setting);
                }
            }
        }
        if (skeetX == Integer.MIN_VALUE) {
            skeetWidth = SAVED_SKEET_WIDTH;
            skeetHeight = SAVED_SKEET_HEIGHT;
            skeetX = SAVED_SKEET_X == Integer.MIN_VALUE ? Math.max(8, (width - skeetWidth) / 2) : SAVED_SKEET_X;
            skeetY = SAVED_SKEET_Y == Integer.MIN_VALUE ? Math.max(40, (height - skeetHeight) / 2) : SAVED_SKEET_Y;
            skeetScroll = SAVED_SKEET_SCROLL;
            skeetCategory = SAVED_SKEET_CATEGORY == null ? Category.COMBAT : SAVED_SKEET_CATEGORY;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if(isAdjustTheme()){adjust.draw(width,height,mouseX,mouseY,partialTicks);
        } else if(isLavalampTheme()){
            lavalamp.draw(width,height,mouseX,mouseY,partialTicks);
        } else if(isBreezeTheme()){
            breeze.draw(width,height,mouseX,mouseY,partialTicks);
        } else if (isDropdownTheme()) {
            drawDropdown(mouseX, mouseY, partialTicks);
        } else if (isXanaxTheme()) {
            xanax.draw(width, height, mouseX, mouseY);
        } else if (isNeverLoseTheme()) {
            drawNeverLose(mouseX, mouseY, partialTicks);
        } else if (isAugustusTheme()) {
            drawAugustus(mouseX, mouseY, partialTicks);
        } else if (isFuturisticTheme()) {
            drawFuturistic(mouseX, mouseY, partialTicks);
        } else {
            drawSkeet(mouseX, mouseY, partialTicks);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
        WaifuRenderer.draw(this);
    }

    private void drawDropdown(int mx,int my,float partialTicks) {
        dev.vibe.ui.GuiRenderState.prepare(false);
        dev.vibe.module.impl.client.BlurModule blur=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.BlurModule.class);
        if(blur!=null&&blur.isEnabled()&&blur.getElements().isSelected(dev.vibe.module.impl.client.BlurModule.CLICK_GUI))
            KawaseBlur.drawBackdrop(width,height,blur.getStrength().getInt(),partialTicks);
        ClickGuiModule settings=Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);
        if(mc.theWorld==null)Gui.drawRect(0,0,width,height,0xFF171923);
        if(settings.getTheme().is("Diablo"))DropdownStyle.verticalGradient(0,0,width,height,0x990E0E0E,0x00000000);
        else Gui.drawRect(0,0,width,height,settings.getTheme().is("Novoline")?0x78000000:settings.getTheme().is("PacketV3")?0x36000000:settings.getTheme().is("Fan")?0x660F1121:0x16000000);
        clickGuiParticles.draw(this);targets.clear();
        if(draggingSlider!=null&&!draggingSlider.setting.isVisible()){draggingSlider=null;rangeDrag=null;}
        if(colorPopup!=null&&!colorPopup.setting.isVisible()){colorPopup=null;draggingColor=null;editing=null;}
        if(draggingSlider!=null)updateSlider(draggingSlider,mx);
        if(draggingColor!=null&&colorPopup!=null)updateColorPopup(mx,my);
        dropdown.draw(this,width,height,mx,my,settings);
        if(settings.getTheme().is("Diablo")){diabloConfigButton.xPosition=width-205;diabloConfigButton.yPosition=height-25;diabloConfigButton.drawButton(mc,mx,my);}
        if(colorPopup!=null)drawColorPopup(colorPopup);
    }

    boolean dropdownExpanded(Module module){return expandedModules.contains(module);}
    boolean dropdownHasSettings(Module module){return hasVisibleSettings(module);}
    boolean dropdownBinding(Module module){return bindingModule==module;}
    void dropdownClip(String panel,int top,int bottom){dropdownPanel=panel;dropdownTop=top;dropdownBottom=bottom;}
    void dropdownModuleTarget(Module module,int left,int top,int right,int bottom,String panel){dropdownTarget(TargetType.MODULE,left,top,right,bottom,module,null,-1,panel);}
    void dropdownModeOption(ModeSetting setting,int left,int top,int right,int bottom,int option,String panel){dropdownTarget(TargetType.MODE_OPTION,left,top,right,bottom,null,setting,option,panel);}
    boolean dropdownVisible(int y,int h){return y+h>=dropdownTop&&y<dropdownBottom;}
    private boolean dropdownInput=true;
    void dropdownInput(boolean enabled){dropdownInput=enabled;}
    private void dropdownTarget(TargetType type,int left,int top,int right,int bottom,Module module,Setting<?> setting,int channel,String panel){
        if(!dropdownInput)return;
        top=Math.max(top,dropdownTop);bottom=Math.min(bottom,dropdownBottom);
        if(bottom<=top)return;
        Target target=new Target(type,left,top,right,bottom,module,setting,channel);target.dropdownPanel=panel;targets.add(target);
    }
    private int dropdownSettingHeight(Setting<?> setting){
        if(Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class).getTheme().is("Diablo")){
            if(setting instanceof NumberSetting||setting instanceof RangeSetting)return 12;
            if(setting instanceof StringSetting)return 24;
            if(setting instanceof MultiSelectSetting&&openSelections.contains(setting))return 15+((MultiSelectSetting)setting).getOptions().size()*17;
            return 15;
        }
        if(Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class).getTheme().is("Novoline")){
            if(setting instanceof MultiSelectSetting&&openSelections.contains(setting))return 17+((MultiSelectSetting)setting).getOptions().size()*17;
            if(setting instanceof ModeSetting)return 15+dropdown.inlineHeight((ModeSetting)setting);
            return setting instanceof StringSetting?22:15;
        }
        if(setting instanceof ModeSetting)return 22+dropdown.inlineHeight((ModeSetting)setting);
        if(setting instanceof NumberSetting||setting instanceof RangeSetting||setting instanceof StringSetting)return 32;
        if(setting instanceof MultiSelectSetting&&openSelections.contains(setting))return 22+((MultiSelectSetting)setting).getOptions().size()*18;
        return 22;
    }
    int dropdownSettingsHeight(Module module){int h=0;for(Setting<?> setting:module.getSettings())if(setting.isVisible())h+=dropdownSettingHeight(setting);return h+3;}
    void drawDropdownSettings(Module module,int x,int y,int w,DropdownStyle style,String owner){
        int h=dropdownSettingsHeight(module);
        if(style.suizide)DropdownStyle.roundedGradient(x,y,w,h,6,
                style.light?style.accent(0,y):RenderUtils.blend(style.body,style.accent(0,y),.16F),
                style.light?style.accent(1,y):RenderUtils.blend(style.body,style.accent(1,y),.16F));
        else DropdownStyle.rect(x,y,w,h,style.packet||style.fan?5:0,style.fan?0xFF232637:style.diablo?0xFF252525:style.novo?0xFF282828:0xD5111114);
        for(Setting<?> setting:module.getSettings())if(setting.isVisible()){drawDropdownSetting(setting,x,y,w,style,owner);y+=dropdownSettingHeight(setting);}
    }
    private void drawDropdownSetting(Setting<?> setting,int x,int y,int w,DropdownStyle style,String owner){
        if(style.diablo){drawDiabloSetting(setting,x,y,w,style,owner);return;}
        if(style.novo){drawNovolineSetting(setting,x,y,w,style,owner);return;}
        int text=style.suizide&&style.light?0xFFFFFFFF:style.text;
        int muted=style.suizide&&style.light?0xFFEDE8E9:style.muted;
        int accent=style.suizide&&style.light?0xFFFFFFFF:style.accent(.4F,y);
        if(setting instanceof NumberSetting||setting instanceof RangeSetting){
            String value=setting instanceof NumberSetting?compact(((NumberSetting)setting).getDouble()):compact(((RangeSetting)setting).getMin())+" - "+compact(((RangeSetting)setting).getMax());
            float valueW=Math.min(w*.42F,DropdownStyle.LABEL.width(value));DropdownStyle.label(setting.getName(),x+4,y+2,w-valueW-13,muted);
            ScrollingText.draw(DropdownStyle.LABEL,value,x+w-valueW-5,y+2,valueW,text,ScrollingText.Alignment.RIGHT);
            int left=x+6,right=x+w-6,sy=y+23;double min,max,low,high;
            if(setting instanceof NumberSetting){NumberSetting n=(NumberSetting)setting;min=n.getMinimum();max=n.getMaximum();low=min;high=n.getDouble();}
            else {RangeSetting r=(RangeSetting)setting;min=r.getMinimum();max=r.getMaximum();low=r.getMin();high=r.getMax();}
            float a=max<=min?0:(float)((low-min)/(max-min)),b=max<=min?0:(float)((high-min)/(max-min));
            int lx=left+Math.round((right-left)*a),rx=left+Math.round((right-left)*b);
            DropdownStyle.rect(left,sy,right-left,3,1,style.suizide&&style.light?0x55FFFFFF:0xFF3A3A45);
            DropdownStyle.rect(lx,sy,Math.max(1,rx-lx),3,1,accent);
            DropdownStyle.rect(rx-3,sy-2,7,7,4,accent);
            if(setting instanceof RangeSetting)DropdownStyle.rect(lx-3,sy-2,7,7,4,accent);
            dropdownTarget(setting instanceof RangeSetting?TargetType.RANGE:TargetType.NUMBER,left,y+15,right,y+32,null,setting,-1,owner);return;
        }
        if(setting instanceof StringSetting){
            DropdownStyle.label(setting.getName(),x+4,y+1,w-8,muted);
            DropdownStyle.rect(x+4,y+16,w-8,14,3,style.light?0x33000000:0xFF262630);
            if(editing==setting&&textEditor!=null){textEditor.xPosition=x+7;textEditor.yPosition=y+19;textEditor.width=Math.max(1,w-14);textEditor.setTextColor(text);textEditor.drawTextBox();}
            else DropdownStyle.label(((StringSetting)setting).getValue(),x+7,y+16,w-14,text);
            dropdownTarget(TargetType.TEXT,x+4,y+16,x+w-4,y+31,null,setting,-1,owner);return;
        }
        int reserve=setting instanceof BooleanSetting?34:setting instanceof ColorSetting?32:Math.max(40,w/2);
        DropdownStyle.label(setting.getName(),x+4,y+3,w-reserve-8,muted);
        if(setting instanceof BooleanSetting){
            boolean on=((BooleanSetting)setting).isEnabled();int tx=x+w-29;
            DropdownStyle.rect(tx,y+5,25,12,6,style.light?0x4AFFFFFF:on?RenderUtils.blend(style.body,accent,.3F):0xFF35353E);
            DropdownStyle.rect(tx+(on?14:2),y+7,8,8,4,on?accent:style.light?0xFFF6C2CA:0xFF92939B);
            dropdownTarget(TargetType.BOOLEAN,x,y,x+w,y+22,null,setting,-1,owner);
        }else if(setting instanceof ColorSetting){
            int sx=x+w-27;DropdownStyle.rect(sx-1,y+4,24,14,3,style.light?0x55FFFFFF:0xFF484851);
            RenderUtils.transparencyGrid(sx,y+5,sx+22,y+17,3);DropdownStyle.rect(sx,y+5,22,12,2,((ColorSetting)setting).getArgb());
            dropdownTarget(TargetType.COLOR_TOGGLE,sx-1,y,x+w,y+22,null,setting,-1,owner);
        }else if(setting instanceof ModeSetting){
            String value=LanguageManager.translate(((ModeSetting)setting).getValue());
            ScrollingText.draw(DropdownStyle.LABEL,value,x+w-reserve,y+3,reserve-14,text,ScrollingText.Alignment.RIGHT);
            NeverLoseStyle.chevron(x+w-9,y+10,dropdown.modeOpen((ModeSetting)setting),text);
            dropdownTarget(TargetType.MODE,x,y,x+w,y+22,null,setting,-1,owner);
            dropdown.drawInlineMode(this,(ModeSetting)setting,x,y+22,w,owner);
        }else if(setting instanceof MultiSelectSetting){
            MultiSelectSetting multi=(MultiSelectSetting)setting;String count=multi.getValue().size()+" "+LanguageManager.translate("selected");
            DropdownStyle.label(count,x+w-reserve,y+3,reserve-13,text);NeverLoseStyle.chevron(x+w-9,y+10,openSelections.contains(multi),text);
            dropdownTarget(TargetType.MULTI_TOGGLE,x,y,x+w,y+22,null,setting,-1,owner);
            if(openSelections.contains(multi)){int rowY=y+22;for(int i=0;i<multi.getOptions().size();i++){
                String option=multi.getOptions().get(i);boolean selected=multi.isSelected(option);
                DropdownStyle.rect(x+7,rowY+6,5,5,2,selected?accent:style.light?0x55FFFFFF:0xFF4B4B55);
                DropdownStyle.label(LanguageManager.translate(option),x+19,rowY+1,w-26,selected?text:muted);
                dropdownTarget(TargetType.MULTI_OPTION,x+4,rowY,x+w-4,rowY+18,null,setting,i,owner);rowY+=18;
            }}
        }
    }
    private void drawDiabloSetting(Setting<?> setting,int x,int y,int w,DropdownStyle style,String owner){
        dev.vibe.ui.NeverLoseFont font=dev.vibe.ui.diablo.DiabloFonts.LABEL;int color=style.accent(0,y);
        float labelY=y+.5F+(dropdownSettingHeight(setting)-dev.vibe.ui.diablo.DiabloFonts.height(font))/2F;
        if(setting instanceof NumberSetting||setting instanceof RangeSetting){
            double min,max,lo,hi;String value;
            if(setting instanceof NumberSetting){NumberSetting n=(NumberSetting)setting;min=n.getMinimum();max=n.getMaximum();lo=min;hi=n.getDouble();value=compact(hi);}
            else{RangeSetting r=(RangeSetting)setting;min=r.getMinimum();max=r.getMaximum();lo=r.getMin();hi=r.getMax();value=compact(lo)+" - "+compact(hi);}
            Gui.drawRect(x,y,x+w,y+12,0xFF252525);double a=max<=min?0:(lo-min)/(max-min),b=max<=min?0:(hi-min)/(max-min);
            Gui.drawRect(x+(int)(w*a),y,x+(int)(w*b),y+12,new java.awt.Color(color).darker().getRGB());
            float vw=Math.min(w*.45F,font.width(value));dev.vibe.ui.diablo.DiabloFonts.text(font,setting.getName(),x+3,labelY,w-vw-8,0xFFFFFFFF);
            dev.vibe.ui.diablo.DiabloFonts.text(font,value,x+w-3-vw,labelY,vw,0xFFFFFFFF);
            dropdownTarget(setting instanceof RangeSetting?TargetType.RANGE:TargetType.NUMBER,x,y,x+w,y+12,null,setting,-1,owner);return;
        }
        Gui.drawRect(x,y,x+w,y+dropdownSettingHeight(setting),0xFF252525);
        int reserve=setting instanceof BooleanSetting||setting instanceof ColorSetting?20:setting instanceof ModeSetting?w/2:3;
        dev.vibe.ui.diablo.DiabloFonts.text(font,setting.getName(),x+3,y+.5F+(15-dev.vibe.ui.diablo.DiabloFonts.height(font))/2F,w-reserve-5,0xFFFFFFFF);
        if(setting instanceof BooleanSetting){
            Gui.drawRect(x+w-14,y+2,x+w-3,y+13,0xFF434343);Gui.drawRect(x+w-13,y+3,x+w-4,y+12,0xFF232323);
            if(((BooleanSetting)setting).isEnabled())dev.vibe.ui.diablo.DiabloFonts.text(dev.vibe.ui.diablo.DiabloFonts.CHECK,"a",x+w-14.5F,y+5,13,0xFFFFFFFF);
            dropdownTarget(TargetType.BOOLEAN,x,y,x+w,y+15,null,setting,-1,owner);
        }else if(setting instanceof ModeSetting){
            String value=((ModeSetting)setting).getValue();float vw=Math.min(w/2F,font.width(value));
            dev.vibe.ui.diablo.DiabloFonts.text(font,value,x+w-3-vw,labelY,vw,0xFFFFFFFF);
            dropdownTarget(TargetType.MODE,x,y,x+w,y+15,null,setting,-1,owner);
        }else if(setting instanceof ColorSetting){
            RenderUtils.transparencyGrid(x+w-18,y+3,x+w-3,y+12,2);Gui.drawRect(x+w-18,y+3,x+w-3,y+12,((ColorSetting)setting).getArgb());
            dropdownTarget(TargetType.COLOR_TOGGLE,x,y,x+w,y+15,null,setting,-1,owner);
        }else if(setting instanceof MultiSelectSetting){
            MultiSelectSetting multi=(MultiSelectSetting)setting;dropdownTarget(TargetType.MULTI_TOGGLE,x,y,x+w,y+15,null,setting,-1,owner);
            if(openSelections.contains(multi))for(int i=0;i<multi.getOptions().size();i++){
                String value=multi.getOptions().get(i);int oy=y+15+i*17;boolean selected=multi.isSelected(value);if(selected)Gui.drawRect(x+1,oy,x+w-1,oy+17,new java.awt.Color(color).darker().getRGB());
                dev.vibe.ui.diablo.DiabloFonts.text(font,value,x+6,oy+4,w-12,selected?0xFFFFFFFF:0x80FFFFFF);
                dropdownTarget(TargetType.MULTI_OPTION,x,oy,x+w,oy+17,null,setting,i,owner);
            }
        }else if(setting instanceof StringSetting){
            if(editing==setting&&textEditor!=null){textEditor.xPosition=x+4;textEditor.yPosition=y+14;textEditor.width=w-8;textEditor.drawTextBox();}
            else dev.vibe.ui.diablo.DiabloFonts.text(font,((StringSetting)setting).getValue(),x+4,y+14,w-8,0xFFBABABA);
            dropdownTarget(TargetType.TEXT,x,y+10,x+w,y+24,null,setting,-1,owner);
        }
    }
    private void drawNovolineSetting(Setting<?> setting,int x,int y,int w,DropdownStyle style,String owner){
        int accent=style.accent(0,y);dev.vibe.ui.NeverLoseFont font=dev.vibe.ui.novoline.NovolineFonts.LABEL;
        if(setting instanceof NumberSetting||setting instanceof RangeSetting){
            double min,max,lo,hi;String value;
            if(setting instanceof NumberSetting){NumberSetting n=(NumberSetting)setting;min=n.getMinimum();max=n.getMaximum();lo=min;hi=n.getDouble();value=compact(hi);}
            else{RangeSetting r=(RangeSetting)setting;min=r.getMinimum();max=r.getMaximum();lo=r.getMin();hi=r.getMax();value=compact(lo)+" - "+compact(hi);}
            Gui.drawRect(x+1,y+3,x+w-1,y+14,0x32000000);
            float a=max<=min?0:(float)((lo-min)/(max-min)),b=max<=min?0:(float)((hi-min)/(max-min));
            Gui.drawRect(x+1+Math.round((w-2)*a),y+3,x+1+Math.round((w-2)*b),y+14,accent);
            dev.vibe.ui.novoline.NovolineFonts.text(font,setting.getName()+" "+value,x+4,y+5.5F,w-7,0xFFFFFFFF);
            dropdownTarget(setting instanceof RangeSetting?TargetType.RANGE:TargetType.NUMBER,x+1,y,x+w-1,y+15,null,setting,-1,owner);return;
        }
        if(setting instanceof BooleanSetting){
            Gui.drawRect(x+w-11,y+4,x+w-1,y+14,0x32000000);
            if(((BooleanSetting)setting).isEnabled()){
                org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_TEXTURE_2D);org.lwjgl.opengl.GL11.glLineWidth(1.5F);
                org.lwjgl.opengl.GL11.glColor4f((accent>>16&255)/255F,(accent>>8&255)/255F,(accent&255)/255F,1);
                org.lwjgl.opengl.GL11.glBegin(org.lwjgl.opengl.GL11.GL_LINE_STRIP);org.lwjgl.opengl.GL11.glVertex2f(x+w-9,y+8.5F);org.lwjgl.opengl.GL11.glVertex2f(x+w-6.5F,y+11);org.lwjgl.opengl.GL11.glVertex2f(x+w-2,y+6);org.lwjgl.opengl.GL11.glEnd();
                org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_TEXTURE_2D);net.minecraft.client.renderer.GlStateManager.color(1,1,1,1);
            }
            dev.vibe.ui.novoline.NovolineFonts.text(font,setting.getName(),x+4,y+5.5F,w-18,0xFFE3E3E3);
            dropdownTarget(TargetType.BOOLEAN,x,y,x+w,y+15,null,setting,-1,owner);return;
        }
        if(setting instanceof ModeSetting){
            ModeSetting mode=(ModeSetting)setting;String value=mode.getValue();int valueWidth=Math.min(w/2,Math.round(font.width(value)));
            dev.vibe.ui.novoline.NovolineFonts.text(font,setting.getName(),x+3,y+6,w-valueWidth-8,0xFFFFFFFF);
            dev.vibe.ui.novoline.NovolineFonts.text(font,value,x+w-valueWidth-3,y+6,valueWidth,0xFFFFFFFF);
            dropdownTarget(TargetType.MODE,x,y,x+w,y+15,null,setting,-1,owner);dropdown.drawInlineMode(this,mode,x,y+15,w,owner);return;
        }
        if(setting instanceof MultiSelectSetting){
            MultiSelectSetting multi=(MultiSelectSetting)setting;boolean open=openSelections.contains(multi);
            Gui.drawRect(x+1,y+3,x+w-1,y+(open?17+multi.getOptions().size()*17:14),0x32000000);
            dev.vibe.ui.novoline.NovolineFonts.text(font,setting.getName(),x+4,y+5.5F,w-8,0xFFFFFFFF);
            dropdownTarget(TargetType.MULTI_TOGGLE,x,y,x+w,y+15,null,setting,-1,owner);
            if(open)for(int i=0;i<multi.getOptions().size();i++){
                String option=multi.getOptions().get(i);int oy=y+17+i*17;boolean selected=multi.isSelected(option);
                dev.vibe.ui.novoline.NovolineFonts.text(font,(selected?"• ":"  ")+LanguageManager.translate(option),x+9,oy+6,w-15,selected?0xFFFFFFFF:0x96AEAEAE);
                dropdownTarget(TargetType.MULTI_OPTION,x+1,oy,x+w-1,oy+17,null,setting,i,owner);
            }return;
        }
        if(setting instanceof ColorSetting){
            dev.vibe.ui.novoline.NovolineFonts.text(font,setting.getName(),x+4,y+5.5F,w-22,0xFFE3E3E3);
            Gui.drawRect(x+w-17,y+4,x+w-2,y+13,((ColorSetting)setting).getArgb());
            dropdownTarget(TargetType.COLOR_TOGGLE,x,y,x+w,y+15,null,setting,-1,owner);return;
        }
        if(setting instanceof StringSetting){
            dev.vibe.ui.novoline.NovolineFonts.text(font,setting.getName(),x+4,y+2,w-8,0xFFE3E3E3);
            Gui.drawRect(x+4,y+19,x+w-4,y+20,0xDCC3C3C3);
            if(editing==setting&&textEditor!=null){textEditor.xPosition=x+4;textEditor.yPosition=y+11;textEditor.width=w-8;textEditor.drawTextBox();}
            else dev.vibe.ui.novoline.NovolineFonts.text(font,((StringSetting)setting).getValue(),x+4,y+11,w-8,0xFFFFFFFF);
            dropdownTarget(TargetType.TEXT,x+2,y+9,x+w-2,y+22,null,setting,-1,owner);
        }
    }
    void dropdownTooltip(Module module,int mx,int my){
        java.util.List<String> lines=new ArrayList<String>();lines.add(module.getName());
        lines.addAll(fontRendererObj.listFormattedStringToWidth(module.getDescription(),210));
        lines.add("LMB: toggle  RMB: settings  MMB: bind");drawHoveringText(lines,mx,my);
    }

    private void drawFuturistic(int mouseX, int mouseY, float partialTicks) {
        dev.vibe.module.impl.client.BlurModule blur = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.BlurModule.class);
        if (blur != null && blur.isEnabled()
                && blur.getElements().isSelected(dev.vibe.module.impl.client.BlurModule.CLICK_GUI)) {
            KawaseBlur.drawBackdrop(width, height, blur.getStrength().getInt(), partialTicks);
        } else {
            Gui.drawRect(0, 0, width, height, 0xD00A1020);
        }
        drawFuturisticGrid();
        // Draw beneath panels and setting controls, never on top of them.
        clickGuiParticles.draw(this);

        targets.clear();
        int accent = guiAccent(0.0F);
        RenderUtils.roundedRect(10, 6, width - 10, 38, 10.0F, 0xFF0A1020);
        RenderUtils.roundedOutline(10, 6, width - 10, 38, 10.0F, 1.0F, 0xFF26334A);
        drawInformationHeader(accent);

        for (Category category : Category.values()) {
            Panel panel = panels.get(category);
            if (panel != null) {
                drawPanel(panel, mouseX, mouseY, true);
            }
        }
        if (draggingSlider != null) {
            updateSlider(draggingSlider, mouseX);
        }
        if (draggingColor != null && colorPopup != null) {
            updateColorPopup(mouseX, mouseY);
        }
        if (colorPopup != null) {
            drawColorPopup(colorPopup);
        }
    }

    private void drawInformationHeader(int accent) {
        String user = Vibe.getInstance().getIdentity() != null && Vibe.getInstance().getIdentity().isConfigured()
                ? Vibe.getInstance().getIdentity().getGamertag() : mc.getSession().getUsername();
        String packName = mc.gameSettings.resourcePacks.isEmpty() ? "Default" : mc.gameSettings.resourcePacks.get(0);
        String time = new SimpleDateFormat("dd MMM  HH:mm").format(new Date());
        String headline = Vibe.NAME + " v" + Vibe.VERSION + "  •  " + user + "  •  " + Minecraft.getDebugFPS() + " FPS";
        String detail = ellipsize(packName, 20) + "  •  " + time + "  •  LMB toggle  •  RMB settings  •  MMB bind";
        fontRendererObj.drawStringWithShadow(headline, (width - fontRendererObj.getStringWidth(headline)) / 2, 10, RenderUtils.TEXT);
        fontRendererObj.drawStringWithShadow(detail, (width - fontRendererObj.getStringWidth(detail)) / 2, 21, RenderUtils.MUTED);
    }

    private void drawFuturisticGrid() {
        int accent = guiAccent(0.55F);
        for (int x = 0; x < width; x += 36) {
            Gui.drawRect(x, 0, x + 1, height, 0x1100FFFF);
        }
        for (int y = 0; y < height; y += 36) {
            Gui.drawRect(0, y, width, y + 1, 0x1100FFFF);
        }
        int scanY = 42 + (int) ((System.currentTimeMillis() / 18L) % Math.max(1, height - 42));
        Gui.drawRect(0, scanY, width, scanY + 1, RenderUtils.alpha(accent, 42));
    }

    /**
     * Compact category workspace inspired by the provided Koks layout.  It is
     * intentionally rendered with Vibe's own Module/Setting model so every
     * existing control (colour popups, range sliders, bind capture and config
     * persistence) behaves exactly as it does in the other themes.
     */
    private void drawSkeet(int mouseX, int mouseY, float partialTicks) {
        drawSkeetBackdrop(partialTicks);
        // Draw particles beneath the workspace and setting controls.
        clickGuiParticles.draw(this);
        targets.clear();
        int boardWidth = boardWidth();
        int boardHeight = boardHeight();
        skeetX = Math.max(8, Math.min(width - boardWidth - 8, skeetX));
        skeetY = Math.max(32, Math.min(height - boardHeight - 8, skeetY));
        int right = skeetX + boardWidth;
        int bottom = skeetY + boardHeight;
        if(skeetScrollbar!=null)skeetScroll=skeetScrollbar.at(mouseY);

        // Koks' original compact 350x300 workspace: a 50px icon rail, a
        // flat charcoal work surface and a thin animated accent at the top.
        Gui.drawRect(skeetX, skeetY - 5, right, bottom, 0xFF161616);
        Gui.drawRect(skeetX, skeetY, skeetX + SKEET_SIDEBAR_WIDTH, bottom, 0xFF0C0C0C);
        Gui.drawRect(skeetX + SKEET_SIDEBAR_WIDTH, skeetY, skeetX + SKEET_SIDEBAR_WIDTH + 1, bottom, 0xFF28272A);
        drawSkeetAccentLine(skeetX + 1, skeetY - 3, right - 1, guiAccent(0.0F));
        drawSkeetBorder(skeetX, skeetY - 5, right, bottom, 0xFF28272A);
        // Small, dedicated resize grip.  The first module row remains free
        // for clicks, while the bottom-right corner is clearly available.
        for (int step = 0; step < 3; step++) {
            int shade = 0xFF59606B;
            Gui.drawRect(right - 5 - step * 3, bottom - 2, right - 3 - step * 3, bottom, shade);
            Gui.drawRect(right - 2, bottom - 5 - step * 3, right, bottom - 3 - step * 3, shade);
        }

        int sidebarRight = skeetX + SKEET_SIDEBAR_WIDTH;
        int categoryY = skeetY + 3;
        int categoryStep = Math.min(50, (boardHeight - 6) / Category.values().length);
        enableScissor(skeetX + 1, skeetY + 1, sidebarRight - 1, bottom - 1);
        try {
            for (Category category : Category.values()) {
                boolean selected = category == skeetCategory;
                boolean hovered = contains(mouseX, mouseY, skeetX + 3, categoryY, sidebarRight - 3, categoryY + categoryStep - 5);
                if (selected) {
                    Gui.drawRect(skeetX + 3, categoryY - 3, sidebarRight - 3, categoryY + categoryStep - 5, 0xFF161616);
                    Gui.drawRect(skeetX + 3, categoryY - 3, sidebarRight - 3, categoryY - 2, 0xFF28272A);
                    Gui.drawRect(skeetX + 3, categoryY + categoryStep - 6, sidebarRight - 3, categoryY + categoryStep - 5, 0xFF28272A);
                } else if (hovered) {
                    Gui.drawRect(skeetX + 3, categoryY, sidebarRight - 3, categoryY + categoryStep - 5, 0xFF131315);
                }
                GlStateManager.pushMatrix();
                GlStateManager.translate(skeetX + 9, categoryY + 2, 0);
                float iconScale = Math.min(1F, (categoryStep - 15) / 32F);
                GlStateManager.scale(iconScale, iconScale, 1);
                drawSkeetCategoryIcon(category, 0, 0, !selected);
                GlStateManager.popMatrix();
                if (selected) {
                    String label = category.getLabel();
                    fontRendererObj.drawStringWithShadow(label, skeetX + (SKEET_SIDEBAR_WIDTH - fontRendererObj.getStringWidth(label)) / 2,
                            categoryY + categoryStep - 14, RenderUtils.TEXT);
                }
                targets.add(new Target(TargetType.CATEGORY, skeetX + 3, categoryY, sidebarRight - 3, categoryY + categoryStep - 5,
                        null, null, category.ordinal()));
                categoryY += categoryStep;
            }
        } finally {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }

        int contentLeft = sidebarRight + 8;
        int contentRight = right - 6;
        int contentTop = skeetY + 5;
        int contentBottom = bottom - 5;
        int cardWidth = Math.max(100, (contentRight - contentLeft - 5) / 2);
        int firstX = contentLeft;
        int secondX = contentLeft + cardWidth + 5;
        int[] cardY = {contentTop - skeetScroll, contentTop - skeetScroll};
        int index = 0;
        enableScissor(contentLeft, contentTop, contentRight, contentBottom);
        try {
            for (Module module : ClickGuiModule.sortedModules(Vibe.getInstance().getModuleManager().getModules(skeetCategory))) {
                int column = index++ & 1;
                int cardLeft = column == 0 ? firstX : secondX;
                cardY[column] = drawSkeetModule(module, cardLeft, cardY[column], cardWidth, mouseX, mouseY,
                        guiAccent(skeetCategory.ordinal() * 0.20F + column * 0.13F));
            }
        } finally {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
        int contentHeight = Math.max(cardY[0], cardY[1]) - (contentTop - skeetScroll);
        int maxScroll = Math.max(0, contentHeight - (contentBottom - contentTop));
        skeetMaxScroll = maxScroll;
        skeetScroll = Math.max(0, Math.min(maxScroll, skeetScroll));
        if (maxScroll > 0) {
            int trackTop = contentTop;
            int trackBottom = contentBottom;
            int handle = Math.max(16, Math.round((contentBottom - contentTop) * (contentBottom - contentTop) / (float) Math.max(1, contentHeight)));
            int handleTop = trackTop + Math.round((trackBottom - trackTop - handle) * skeetScroll / (float) Math.max(1, maxScroll));
            Gui.drawRect(contentRight - 3, trackTop, contentRight - 1, trackBottom, 0xFF292A31);
            Gui.drawRect(contentRight - 3, handleTop, contentRight - 1, handleTop + handle, guiAccent(0.18F));
        }
        if (draggingSlider != null) {
            updateSlider(draggingSlider, mouseX);
        }
        if (draggingColor != null && colorPopup != null) {
            updateColorPopup(mouseX, mouseY);
        }
        if (colorPopup != null) {
            drawColorPopup(colorPopup);
        }
    }

    private void drawSkeetBackdrop(float partialTicks) {
        dev.vibe.module.impl.client.BlurModule blur = Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.BlurModule.class);
        if (blur != null && blur.isEnabled() && blur.getElements().isSelected(dev.vibe.module.impl.client.BlurModule.CLICK_GUI)) {
            KawaseBlur.drawBackdrop(width, height, blur.getStrength().getInt(), partialTicks);
        } else {
            Gui.drawRect(0, 0, width, height, 0xD90A0A0D);
        }
    }

    private void drawAugustus(int mouseX, int mouseY, float partialTicks) {
        ClickGuiModule clickGui = Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);
        int backgroundAlpha = clickGui == null ? 200 : clickGui.getAugustusBackgroundAlpha().getInt();
        Gui.drawRect(0, 0, width, height, RenderUtils.alpha(0xFF000000, Math.round(backgroundAlpha * 128 / 255F)));
        if (!AugustusImGui.draw()) {
            // Keep the click GUI usable even on a platform for which no ImGui
            // native can be loaded from the shared client JAR.
            if (clickGui != null) {
                clickGui.getTheme().setValue("NeverLose");
            }
            drawNeverLose(mouseX, mouseY, partialTicks);
        }
    }

    private void drawNeverLose(int mouseX, int mouseY, float partialTicks) {
        drawSkeetBackdrop(partialTicks);
        clickGuiParticles.draw(this);
        neverLose.draw(width, height, mouseX, mouseY);
    }

    private void drawSkeetAccentLine(int left, int top, int right, int base) {
        int length = Math.max(1, right - left);
        for (int x = left; x < right; x += 3) {
            float phase = (x - left) / (float) length;
            int color = RenderUtils.blend(base, guiAccent(phase + 0.55F), phase);
            Gui.drawRect(x, top, Math.min(right, x + 3), top + 2, color);
        }
    }

    private int drawSkeetModule(Module module, int left, int top, int width, int mouseX, int mouseY, int accent) {
        int settingsHeight = expandedModules.contains(module) ? visibleSettingsHeight(module) : 0;
        int height = 15 + settingsHeight;
        int right = left + width;
        boolean hovered = contains(mouseX, mouseY, left, top, right, top + 15);
        Gui.drawRect(left, top, right, top + height, 0xFF161616);
        drawSkeetBorder(left, top, right, top + height, module.isEnabled() ? RenderUtils.alpha(accent, 190) : 0xFF28272A);
        if (hovered) {
            Gui.drawRect(left + 1, top + 1, right - 1, top + 14, 0xFF1B1B1E);
        }
        fontRendererObj.drawStringWithShadow(module.getName(), left + 3, top + 3,
                module.isEnabled() ? RenderUtils.TEXT : 0xFFC1C3C9);
        boolean hasSettings = hasVisibleSettings(module);
        String key = module.getKey() == Keyboard.KEY_NONE ? "" : Keyboard.getKeyName(module.getKey());
        String suffix = (key.isEmpty() ? "" : "[" + key + "] ") + (hasSettings ? (expandedModules.contains(module) ? "-" : "+") : "");
        String hint = bindingModule == module ? "PRESS KEY" : suffix;
        fontRendererObj.drawStringWithShadow(hint, right - 3 - fontRendererObj.getStringWidth(hint), top + 3,
                bindingModule == module ? accent : RenderUtils.MUTED);
        targets.add(new Target(TargetType.MODULE, left, top, right, top + 15, module, null, -1));
        int y = top + 17;
        if (expandedModules.contains(module)) {
            for (Setting<?> setting : module.getSettings()) {
                if (setting.isVisible()) {
                    y = drawSettingAt(setting, left + 4, right - 4, y, accent, false, true);
                }
            }
        }
        return top + height + 5;
    }

    private int visibleSettingsHeight(Module module) {
        int result = 0;
        for (Setting<?> setting : module.getSettings()) {
            if (!setting.isVisible()) {
                continue;
            }
            result += 18;
            if (setting instanceof MultiSelectSetting && openSelections.contains(setting)) {
                result += ((MultiSelectSetting) setting).getOptions().size() * 13;
            }
        }
        return result;
    }

    private void drawSkeetBorder(int left, int top, int right, int bottom, int color) {
        Gui.drawRect(left, top, right, top + 1, color);
        Gui.drawRect(left, bottom - 1, right, bottom, color);
        Gui.drawRect(left, top, left + 1, bottom, color);
        Gui.drawRect(right - 1, top, right, bottom, color);
    }

    private void drawSkeetCategoryIcon(Category category, int x, int y, boolean grayed) {
        // Koks' original assets are 512px transparent PNGs.  The source GUI
        // sampled them as if they were 32px textures, leaving a solid tile or
        // a tiny top-left fragment.  Draw the full texture area explicitly.
        // Texture resource names are stable identifiers, not translated UI
        // labels.  Using getLabel() made Skeet try to load paths such as a
        // Chinese category name whenever Language was enabled.
        String icon = category == Category.VISUAL ? "visuals" : category == Category.CLIENT ? "utilities"
                : category == Category.SCRIPTS ? "scripts" : category == Category.MEME ? "meme"
                : category.name().toLowerCase(java.util.Locale.ROOT);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager.enableTexture2D();
            GlStateManager.color(grayed ? 0.55F : 1.0F, grayed ? 0.55F : 1.0F, grayed ? 0.60F : 1.0F, 1.0F);
            mc.getTextureManager().bindTexture(new ResourceLocation("minecraft", "client/icons/" + icon + ".png"));
            Gui.drawScaledCustomSizeModalRect(x, y, 0.0F, 0.0F, 512, 512, 32, 32, 512.0F, 512.0F);
        } finally {
            GL11.glPopAttrib();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private void line(int fromX, int fromY, int toX, int toY) {
        GL11.glBegin(GL11.GL_LINES);
        GL11.glVertex2i(fromX, fromY);
        GL11.glVertex2i(toX, toY);
        GL11.glEnd();
    }

    private void enableScissor(int left, int top, int right, int bottom) {
        ScaledResolution resolution = new ScaledResolution(mc);
        int factor = resolution.getScaleFactor();
        int x = Math.max(0, left * factor);
        int y = Math.max(0, mc.displayHeight - bottom * factor);
        int scissorWidth = Math.max(0, Math.min(mc.displayWidth - x, (right - left) * factor));
        int scissorHeight = Math.max(0, Math.min(mc.displayHeight - y, (bottom - top) * factor));
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x, y, scissorWidth, scissorHeight);
    }

    private void drawPanel(Panel panel, int mouseX, int mouseY, boolean futuristic) {
        int height = panelHeight(panel.category);
        panel.height = height;
        int accent = guiAccent(panel.category.ordinal() * 0.19F);
        if (futuristic) {
            // Solid, neutral layered surfaces stay readable over a strong
            // Kawase pass. Decorative coloured rails are intentionally absent
            // from the header and panel chrome.
            RenderUtils.roundedRect(panel.x - 2, panel.y - 2, panel.x + PANEL_WIDTH + 2, panel.y + height + 2, 11.0F, 0xD5060B14);
            Gui.drawRect(panel.x, panel.y + 9, panel.x + PANEL_WIDTH, panel.y + height - 9, 0xC80C172A);
            Gui.drawRect(panel.x + 9, panel.y, panel.x + PANEL_WIDTH - 9, panel.y + height, 0xC80C172A);
            RenderUtils.roundedRect(panel.x, panel.y, panel.x + PANEL_WIDTH, panel.y + height, 9.0F, 0xC80C172A);
            RenderUtils.roundedTopRect(panel.x, panel.y, panel.x + PANEL_WIDTH, panel.y + 24, 9.0F, 0xD5122845);
            RenderUtils.roundedOutline(panel.x, panel.y, panel.x + PANEL_WIDTH, panel.y + height, 9.0F, 1.0F, 0xFF283A58);
        } else {
            RenderUtils.roundedRect(panel.x, panel.y, panel.x + PANEL_WIDTH, panel.y + height, 8.0F, RenderUtils.INK);
            RenderUtils.roundedOutline(panel.x, panel.y, panel.x + PANEL_WIDTH, panel.y + height, 8.0F, 1.0F, accent);
            RenderUtils.roundedTopRect(panel.x, panel.y, panel.x + PANEL_WIDTH, panel.y + 23, 8.0F, RenderUtils.alpha(RenderUtils.SURFACE, 230));
        }
        fontRendererObj.drawStringWithShadow(panel.category.getLabel().toUpperCase(), panel.x + 10, panel.y + 9, RenderUtils.TEXT);
        int y = panel.y + 25;
        for (Module module : ClickGuiModule.sortedModules(Vibe.getInstance().getModuleManager().getModules(panel.category))) {
            y = drawModule(panel, module, y, mouseX, mouseY, accent, futuristic);
        }
    }

    private int drawModule(Panel panel, Module module, int y, int mouseX, int mouseY, int accent, boolean futuristic) {
        boolean hovered = contains(mouseX, mouseY, panel.x + 5, y, panel.x + PANEL_WIDTH - 5, y + 19);
        int fill = module.isEnabled() ? RenderUtils.alpha(accent, futuristic ? 105 : 48)
                : (hovered ? (futuristic ? 0xFF1B304D : RenderUtils.SURFACE_HOVER)
                : (futuristic ? 0xF9112036 : RenderUtils.alpha(RenderUtils.SURFACE, 160)));
        RenderUtils.roundedRect(panel.x + 5, y, panel.x + PANEL_WIDTH - 5, y + 19, 6.0F, fill);
        boolean hasSettings = hasVisibleSettings(module);
        String key = module.getKey() == Keyboard.KEY_NONE ? "" : Keyboard.getKeyName(module.getKey());
        String suffix = hasSettings ? (key.isEmpty() ? "" : "[" + key + "] ") + (expandedModules.contains(module) ? "-" : "+")
                : (key.isEmpty() ? "" : "[" + key + "]");
        fontRendererObj.drawStringWithShadow(module.getName(), panel.x + 12, y + 5, module.isEnabled() ? RenderUtils.TEXT : 0xFFD5E1F5);
        String bindHint = bindingModule == module ? "PRESS KEY" : suffix;
        fontRendererObj.drawStringWithShadow(bindHint, panel.x + PANEL_WIDTH - 10 - fontRendererObj.getStringWidth(bindHint), y + 5,
                bindingModule == module ? accent : RenderUtils.MUTED);
        targets.add(new Target(TargetType.MODULE, panel.x + 5, y, panel.x + PANEL_WIDTH - 5, y + 19, module, null, -1));
        y += 20;
        if (expandedModules.contains(module)) {
            for (Setting<?> setting : module.getSettings()) {
                if (setting.isVisible()) {
                    y = drawSetting(panel, setting, y, accent, futuristic);
                }
            }
        }
        return y;
    }

    private int drawSetting(Panel panel, Setting<?> setting, int y, int accent, boolean futuristic) {
        return drawSettingAt(setting, panel.x + 9, panel.x + PANEL_WIDTH - 9, y, accent, futuristic, false);
    }

    private int settingControlLeft(Setting<?> setting, int left, int right, boolean skeet) {
        if (setting instanceof StringSetting) return left + Math.round((right - left) * .45F);
        if (setting instanceof NumberSetting || setting instanceof RangeSetting) return left + Math.round((right - left) * .50F);
        if (setting instanceof ColorSetting) return right - (skeet ? 18 : 46);
        String value = "";
        if (setting instanceof BooleanSetting) value = LanguageManager.translate(((BooleanSetting) setting).isEnabled() ? "ON" : "OFF");
        else if (setting instanceof ModeSetting) value = LanguageManager.translate(((ModeSetting) setting).getValue());
        else if (setting instanceof StringSetting) value = ellipsize(editing == setting ? editBuffer : ((StringSetting) setting).getValue(), 15);
        else if (setting instanceof MultiSelectSetting) value = ((MultiSelectSetting) setting).getValue().size() + " " + LanguageManager.translate("selected");
        return Math.max(left + Math.round((right - left) * .4F), right - 5 - fontRendererObj.getStringWidth(value));
    }

    private void drawControlValue(String text, int left, int right, int y, int color) {
        int textWidth = fontRendererObj.getStringWidth(text);
        if (textWidth <= right - left) fontRendererObj.drawStringWithShadow(text, right - textWidth, y, color);
        else drawScrollingLabel(text, left, y, right, color);
    }

    private void drawScrollingLabel(String text, int left, int y, int right, int color) {
        int available = right - left;
        if (available <= 0) return;
        int overflow = fontRendererObj.getStringWidth(text) - available;
        if (overflow <= 0) { fontRendererObj.drawStringWithShadow(text, left, y, color); return; }
        double travel = overflow / 24.0;
        double phase = (System.currentTimeMillis() / 1000.0) % (travel * 2 + 2);
        double offset = phase < 1 ? 0 : phase < travel + 1 ? (phase - 1) * 24
                : phase < travel + 2 ? overflow : overflow - (phase - travel - 2) * 24;
        try (GuiClip clip = new GuiClip(left, y, available, 10)) {
            fontRendererObj.drawStringWithShadow(text, left - (float) offset, y, color);
        }
    }

    /** Shared setting renderer used by floating panels and the Skeet workspace. */
    private int drawSettingAt(Setting<?> setting, int left, int right, int y, int accent,
                              boolean futuristic, boolean skeet) {
        int base = futuristic ? 0xFA0A1628 : 0xA3111B2F;
        if (skeet) {
            base = 0xF5111114;
        }
        RenderUtils.roundedRect(left, y, right, y + 17, skeet ? 2.0F : 5.0F, base);
        int controlLeft = settingControlLeft(setting, left, right, skeet);
        drawScrollingLabel(setting.getName(), left + 4, y + 4, controlLeft - 4, RenderUtils.MUTED);
        if (setting instanceof BooleanSetting) {
            BooleanSetting value = (BooleanSetting) setting;
            String state = LanguageManager.translate(value.isEnabled() ? "ON" : "OFF");
            fontRendererObj.drawStringWithShadow(state, right - 5 - fontRendererObj.getStringWidth(state), y + 4,
                    value.isEnabled() ? accent : 0xFF667995);
            targets.add(new Target(TargetType.BOOLEAN, left, y, right, y + 17, null, setting, -1));
            return y + 18;
        }
        if (setting instanceof NumberSetting) {
            NumberSetting value = (NumberSetting) setting;
            int sliderLeft = controlLeft;
            int sliderRight = right - 5;
            float percent = (float) ((value.getDouble() - value.getMinimum()) / (value.getMaximum() - value.getMinimum()));
            RenderUtils.roundedRect(sliderLeft, y + 9, sliderRight, y + 13, 2.0F, 0xFF243550);
            RenderUtils.roundedRect(sliderLeft, y + 9, sliderLeft + Math.round((sliderRight - sliderLeft) * percent), y + 13, 2.0F, accent);
            String number = compact(value.getDouble());
            drawControlValue(number, sliderLeft, sliderRight, y + 1, RenderUtils.TEXT);
            targets.add(new Target(TargetType.NUMBER, sliderLeft, y, sliderRight, y + 17, null, setting, -1));
            return y + 18;
        }
        if (setting instanceof RangeSetting) {
            RangeSetting value = (RangeSetting) setting;
            int sliderLeft = controlLeft;
            int sliderRight = right - 5;
            float minimum = (float) ((value.getMin() - value.getMinimum()) / (value.getMaximum() - value.getMinimum()));
            float maximum = (float) ((value.getMax() - value.getMinimum()) / (value.getMaximum() - value.getMinimum()));
            int minX = sliderLeft + Math.round((sliderRight - sliderLeft) * minimum);
            int maxX = sliderLeft + Math.round((sliderRight - sliderLeft) * maximum);
            RenderUtils.roundedRect(sliderLeft, y + 9, sliderRight, y + 13, 2.0F, 0xFF243550);
            RenderUtils.roundedRect(minX, y + 9, maxX, y + 13, 2.0F, accent);
            Gui.drawRect(minX - 1, y + 8, minX + 1, y + 14, RenderUtils.TEXT);
            Gui.drawRect(maxX - 1, y + 8, maxX + 1, y + 14, RenderUtils.TEXT);
            String range = compact(value.getMin()) + " - " + compact(value.getMax());
            drawControlValue(range, sliderLeft, sliderRight, y + 1, RenderUtils.TEXT);
            targets.add(new Target(TargetType.RANGE, sliderLeft, y, sliderRight, y + 17, null, setting, -1));
            return y + 18;
        }
        if (setting instanceof ModeSetting) {
            ModeSetting value = (ModeSetting) setting;
            String mode = LanguageManager.translate(value.getValue());
            drawControlValue(mode, controlLeft, right - 5, y + 4, accent);
            targets.add(new Target(TargetType.MODE, left, y, right, y + 17, null, setting, -1));
            return y + 18;
        }
        if (setting instanceof ColorSetting) {
            ColorSetting value = (ColorSetting) setting;
            // Skeet uses the compact square source control from its original
            // layout. Futuristic retains its wide alpha-preview swatch.
            int swatchLeft = skeet ? right - 17 : right - 45;
            int swatchRight = skeet ? right - 4 : right - 4;
            RenderUtils.roundedRect(swatchLeft - 1, y + 2, right - 3, y + 15, 3.0F, 0xFF060B14);
            RenderUtils.transparencyGrid(swatchLeft, y + 3, swatchRight, y + 14, 3);
            RenderUtils.roundedRect(swatchLeft, y + 3, swatchRight, y + 14, 2.0F, value.getArgb());
            RenderUtils.roundedOutline(swatchLeft, y + 3, swatchRight, y + 14, 3.0F, 1.0F, 0x889AB6DA);
            targets.add(new Target(TargetType.COLOR_TOGGLE, swatchLeft, y, swatchRight, y + 17, null, setting, -1));
            y += 18;
            return y;
        }
        if (setting instanceof StringSetting) {
            Gui.drawRect(controlLeft, y + 2, right - 3, y + 15, editing == setting ? 0xFF303B50 : 0xFF202631);
            if (editing == setting && textEditor != null) {
                textEditor.xPosition = controlLeft + 3;
                textEditor.yPosition = y + 4;
                textEditor.width = Math.max(1, right - controlLeft - 9);
                textEditor.drawTextBox();
            } else {
                String value = ((StringSetting) setting).getValue();
                drawControlValue(value.isEmpty() ? "..." : value, controlLeft + 3, right - 6, y + 4, RenderUtils.TEXT);
            }
            targets.add(new Target(TargetType.TEXT, controlLeft, y, right - 3, y + 17, null, setting, -1));
            return y + 18;
        }
        if (setting instanceof MultiSelectSetting) {
            MultiSelectSetting value = (MultiSelectSetting) setting;
            String count = value.getValue().size() + " " + LanguageManager.translate("selected");
            fontRendererObj.drawStringWithShadow(count, right - 5 - fontRendererObj.getStringWidth(count), y + 4, RenderUtils.MUTED);
            targets.add(new Target(TargetType.MULTI_TOGGLE, left, y, right, y + 17, null, setting, -1));
            y += 18;
            if (openSelections.contains(value)) {
                for (String option : value.getOptions()) {
                    RenderUtils.roundedRect(left + 4, y, right - 4, y + 12, 2.0F, 0xA30A1020);
                    String marker = value.isSelected(option) ? "[x] " : "[ ] ";
                    fontRendererObj.drawStringWithShadow(marker + ellipsize(LanguageManager.translate(option), 18), left + 7, y + 2,
                            value.isSelected(option) ? accent : RenderUtils.MUTED);
                    targets.add(new Target(TargetType.MULTI_OPTION, left + 4, y, right - 4, y + 12, null, setting, value.getOptions().indexOf(option)));
                    y += 13;
                }
            }
            return y;
        }
        return y + 18;
    }

    private int panelHeight(Category category) {
        int height = 27;
        for (Module module : Vibe.getInstance().getModuleManager().getModules(category)) {
            height += 20;
            if (expandedModules.contains(module)) {
                for (Setting<?> setting : module.getSettings()) {
                    if (!setting.isVisible()) {
                        continue;
                    }
                    height += 18;
                    if (setting instanceof MultiSelectSetting && openSelections.contains(setting)) {
                        height += ((MultiSelectSetting) setting).getOptions().size() * 13;
                    }
                }
            }
        }
        return height + 4;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if(isAdjustTheme()){adjust.click(mouseX,mouseY,mouseButton);return;}
        if(isLavalampTheme()){lavalamp.click(mouseX,mouseY,mouseButton);return;}
        if(isBreezeTheme()){breeze.click(mouseX,mouseY,mouseButton);return;}
        if (isXanaxTheme()) { xanax.click(mouseX, mouseY, mouseButton); return; }
        if (isNeverLoseTheme()) { neverLose.click(mouseX, mouseY, mouseButton); return; }
        if (isAugustusTheme()) {
            return;
        }
        if (editing instanceof StringSetting && textEditor != null) {
            if (mouseX >= textEditor.xPosition - 3 && mouseX < textEditor.xPosition + textEditor.width + 3
                    && mouseY >= textEditor.yPosition - 4 && mouseY < textEditor.yPosition + 13) {
                textEditor.mouseClicked(mouseX, mouseY, mouseButton);
                return;
            }
            commitEditing();
            editing = null;
            textEditor = null;
        }
        if (colorPopup != null && colorPopup.contains(mouseX, mouseY)) {
            handleColorPopupClick(mouseX, mouseY, mouseButton);
            return;
        }
        if(isDropdownTheme()){
            if(colorPopup!=null){colorPopup=null;draggingColor=null;editing=null;return;}
            if(Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class).getTheme().is("Diablo")&&mouseButton==0&&diabloConfigButton.mousePressed(mc,mouseX,mouseY)){
                dev.vibe.module.impl.client.ConfigEditorModule editor=Vibe.getInstance().getModuleManager().getModule(dev.vibe.module.impl.client.ConfigEditorModule.class);if(editor!=null)editor.setEnabled(true);return;
            }
            if(dropdown.click(mouseX,mouseY,mouseButton))return;
        }
        if (isSkeetTheme()) {
            int boardWidth = boardWidth();
            int boardHeight = boardHeight();
            if(mouseButton==0&&skeetMaxScroll>0&&contains(mouseX,mouseY,skeetX+boardWidth-14,skeetY+5,skeetX+boardWidth-5,skeetY+boardHeight-5)) {
                skeetScrollbar=new dev.vibe.ui.ScrollbarDrag(skeetY+5,skeetY+boardHeight-5,skeetScroll,skeetMaxScroll,16,mouseY);
                skeetScroll=skeetScrollbar.at(mouseY);return;
            }
            // The first card begins at skeetY + 5.  The old 26px drag region
            // covered that whole row, stealing clicks from the first modules.
            // Only the thin title strip is draggable, and never by right-click.
            if (mouseButton == 0 && contains(mouseX, mouseY, skeetX, skeetY - 5, skeetX + boardWidth, skeetY + 4)) {
                draggingSkeet = true;
                skeetDragOffsetX = mouseX - skeetX;
                skeetDragOffsetY = mouseY - skeetY;
                return;
            }
            if (mouseButton == 0 && contains(mouseX, mouseY, skeetX + boardWidth - 14, skeetY + boardHeight - 14,
                    skeetX + boardWidth, skeetY + boardHeight)) {
                resizingSkeet = true;
                return;
            }
        } else if (isFuturisticTheme()) {
            for (Category category : Category.values()) {
                Panel panel = panels.get(category);
                if (mouseButton == 0 && panel != null && contains(mouseX, mouseY, panel.x, panel.y, panel.x + PANEL_WIDTH, panel.y + 24)) {
                    dragging = panel;
                    dragOffsetX = mouseX - panel.x;
                    dragOffsetY = mouseY - panel.y;
                    return;
                }
            }
        }
        for (int index = targets.size() - 1; index >= 0; index--) {
            Target target = targets.get(index);
            if(isDropdownTheme()&&!dropdown.accepts(target.dropdownPanel,mouseX,mouseY))continue;
            if (isSkeetTheme() && target.type != TargetType.CATEGORY && !insideSkeetContent(mouseX, mouseY)) {
                continue;
            }
            if (!target.contains(mouseX, mouseY)) {
                continue;
            }
            applyTarget(target, mouseX, mouseButton);
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private void applyTarget(Target target, int mouseX, int mouseButton) {
        if (target.type == TargetType.CATEGORY) {
            if (target.channel >= 0 && target.channel < Category.values().length) {
                skeetCategory = Category.values()[target.channel];
                skeetScroll = 0;
            }
            return;
        }
        if (target.type == TargetType.MODULE) {
            if(Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class).getTheme().is("Wurst")&&(mouseButton==1||mouseButton==0&&mouseX>=target.right-13)&&hasVisibleSettings(target.module)){dropdown.openWurstSettings(target.module);return;}
            if (mouseButton == 1) {
                if(isDropdownTheme())dropdown.closeMode();
                if (hasVisibleSettings(target.module)) {
                    if (!expandedModules.add(target.module)) {
                        expandedModules.remove(target.module);
                        if (colorPopup != null && target.module.getSettings().contains(colorPopup.setting)) {
                            colorPopup = null;
                            draggingColor = null;
                            editing = null;
                        }
                    }
                }
            } else if (mouseButton == 2) {
                bindingModule = target.module;
            } else {
                target.module.toggle();
            }
            return;
        }
        Setting<?> setting = target.setting;
        if(isDropdownTheme()&&mouseButton!=0&&(target.type==TargetType.NUMBER||target.type==TargetType.RANGE))return;
        if (target.type == TargetType.BOOLEAN) {
            ((BooleanSetting) setting).toggle();
        } else if (target.type == TargetType.NUMBER) {
            draggingSlider = target;
            updateSlider(target, mouseX);
        } else if (target.type == TargetType.RANGE) {
            draggingSlider = target;
            RangeSetting range=(RangeSetting)setting;
            rangeDrag=range.beginDrag(range.getMinimum()+(range.getMaximum()-range.getMinimum())*(mouseX-target.left)/(double)Math.max(1,target.right-target.left));
            updateSlider(target, mouseX);
        } else if (target.type == TargetType.MODE) {
            if(Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class).getTheme().is("Diablo"))((ModeSetting)setting).cycle(mouseButton==1);
            else if(isDropdownTheme())dropdown.openMode((ModeSetting)setting,target.left,target.bottom,Math.max(116,target.right-target.left));
            else ((ModeSetting) setting).cycle(mouseButton == 1);
        } else if(target.type==TargetType.MODE_OPTION){
            ModeSetting mode=(ModeSetting)setting;
            if(target.channel>=0&&target.channel<mode.getModes().size())mode.setValue(mode.getModes().get(target.channel));
            dropdown.closeMode();
        } else if (target.type == TargetType.COLOR_TOGGLE) {
            ColorSetting color = (ColorSetting) setting;
            if (colorPopup != null && colorPopup.setting == color) {
                colorPopup = null;
                draggingColor = null;
                editing = null;
                return;
            }
            colorPopup = new ColorPopup(color, Math.min(width - COLOR_POPUP_WIDTH - 4, target.right + 6),
                    Math.max(36, Math.min(height - COLOR_POPUP_HEIGHT - 4, target.top)));
        } else if (target.type == TargetType.TEXT) {
            commitEditing();
            editing = setting;
            editBuffer = setting instanceof ColorSetting ? ((ColorSetting) setting).getHex() : ((StringSetting) setting).getValue();
            if (setting instanceof StringSetting) {
                textEditor = new GuiTextField(0, fontRendererObj, target.left + 3, target.top + 4,
                        Math.max(1, target.right - target.left - 6), 9);
                textEditor.setMaxStringLength(((StringSetting) setting).getMaxLength());
                textEditor.setEnableBackgroundDrawing(false);
                textEditor.setText(editBuffer);
                textEditor.setFocused(true);
                textEditor.setCanLoseFocus(false);
            }
        } else if (target.type == TargetType.MULTI_TOGGLE) {
            MultiSelectSetting multi = (MultiSelectSetting) setting;
            if (!openSelections.add(multi)) {
                openSelections.remove(multi);
            }
        } else if (target.type == TargetType.MULTI_OPTION) {
            MultiSelectSetting multi = (MultiSelectSetting) setting;
            if (target.channel >= 0 && target.channel < multi.getOptions().size()) {
                multi.toggle(multi.getOptions().get(target.channel));
            }
        }
        Vibe.getInstance().getConfig().save(Vibe.getInstance().getModuleManager());
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if(isAdjustTheme()){adjust.release(state);return;}
        if(isLavalampTheme()){lavalamp.release(state);return;}
        if(isBreezeTheme()){breeze.release(state);return;}
        neverLose.release(state);
        xanax.release(state);
        if(state==0)dropdown.release();
        if (isAugustusTheme()) {
            super.mouseReleased(mouseX, mouseY, state);
            return;
        }
        if (state == 0) {
            dragging = null;
            draggingSkeet = false;
            resizingSkeet = false;
            skeetScrollbar=null;
            if (draggingSlider != null) {
                Vibe.getInstance().getConfig().save(Vibe.getInstance().getModuleManager());
                draggingSlider = null;
            }
            if (draggingColor != null) {
                Vibe.getInstance().getConfig().save(Vibe.getInstance().getModuleManager());
            }
            draggingColor = null;
        }
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void updateScreen() {
        if(isAdjustTheme()){adjust.tick();return;}
        if(isLavalampTheme()){lavalamp.tick();return;}
        if(isBreezeTheme()){breeze.tick();return;}
        if (textEditor != null) textEditor.updateCursorCounter();
        if (draggingSkeet) {
            int boardWidth = boardWidth();
            int boardHeight = boardHeight();
            skeetX = Math.max(8, Math.min(width - boardWidth - 8, mouseX() - skeetDragOffsetX));
            skeetY = Math.max(32, Math.min(height - boardHeight - 8, mouseY() - skeetDragOffsetY));
        }
        if (resizingSkeet) {
            skeetWidth = Math.max(SKEET_MIN_WIDTH, Math.min(width - skeetX - 8, mouseX() - skeetX));
            skeetHeight = Math.max(SKEET_MIN_HEIGHT, Math.min(height - skeetY - 8, mouseY() - skeetY));
        }
        if (dragging != null) {
            int desiredX = mouseX() - dragOffsetX;
            int desiredY = mouseY() - dragOffsetY;
            // Keep the exact user-selected position. Snapping made panels
            // jump away from a grid cell while the cursor was still dragging.
            dragging.x = Math.max(0, Math.min(width - PANEL_WIDTH, desiredX));
            dragging.y = Math.max(32, Math.min(height - 25, desiredY));
        }
        super.updateScreen();
    }

    private int mouseX() {
        return org.lwjgl.input.Mouse.getX() * width / mc.displayWidth;
    }

    private int mouseY() {
        return height - org.lwjgl.input.Mouse.getY() * height / mc.displayHeight - 1;
    }

    @Override
    public void handleMouseInput() throws IOException {
        if (isAugustusTheme()) {
            AugustusImGui.handleMouse();
            return;
        }
        super.handleMouseInput();
        int wheel = org.lwjgl.input.Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        wheel(org.lwjgl.input.Mouse.getEventX()*width/Math.max(1,mc.displayWidth),
                height-org.lwjgl.input.Mouse.getEventY()*height/Math.max(1,mc.displayHeight)-1,wheel);
    }

    void wheel(int mx,int my,int wheel) {
        if(isAdjustTheme()){adjust.wheel(mx,my,wheel);return;}
        if(isLavalampTheme()){lavalamp.wheel(mx,my,wheel);return;}
        if(isBreezeTheme()){breeze.wheel(mx,my,wheel);return;}
        if(wheel==0)return;
        if(skeetScrollbar!=null)return;
        if(isXanaxTheme()){xanax.wheel(mx,my,wheel);return;}
        if(isNeverLoseTheme()){neverLose.wheel(mx,my,wheel);return;}
        if(colorPopup!=null&&colorPopup.contains(mx,my))return;
        if(isDropdownTheme()&&dropdown.wheelPopup(mx,my,wheel))return;
        if(isDropdownTheme()&&dropdown.panWheel(mx,my,wheel))return;
        if(draggingSlider!=null)return;
        if(isDropdownTheme()){dropdown.wheel(mx,my,wheel);return;}
        if (isSkeetTheme()) {
            int boardWidth = boardWidth();
            int boardHeight = boardHeight();
            int contentLeft = skeetX + SKEET_SIDEBAR_WIDTH + 8;
            int contentTop = skeetY + 5;
            int contentRight = skeetX + boardWidth - 6;
            int contentBottom = skeetY + boardHeight - 5;
            if (skeetMaxScroll > 0 && contains(mx, my, contentLeft, contentTop, contentRight, contentBottom)) {
                int next = Math.max(0, Math.min(skeetMaxScroll, skeetScroll + (wheel > 0 ? -22 : 22)));
                if (next != skeetScroll) {
                    skeetScroll = next;
                }
            }
            return;
        }
        int pointerX = mx;
        int pointerY = my;
        if (!isOverFuturisticPanel(pointerX, pointerY)) return;
        // Futuristic panels are an unconstrained workspace.  Wheel input
        // scrolls the workspace directly, independently of card height.
        int delta = wheel > 0 ? 18 : -18;
        for (Panel panel : panels.values()) panel.y += delta;
    }

    @Override
    public void handleKeyboardInput() throws IOException {
        if (isAugustusTheme()) {
            // GuiScreen only forwards pressed keys to keyTyped(), whereas
            // ImGui also needs raw releases for text widgets and modifiers.
            if (AugustusImGui.handleKey()) return;
            if (Keyboard.getEventKeyState()) {
                int key = Keyboard.getEventKey();
                if (key == Keyboard.KEY_ESCAPE || key == Keyboard.KEY_RSHIFT) {
                    mc.displayGuiScreen(null);
                }
            }
            return;
        }
        super.handleKeyboardInput();
    }

    private boolean isOverFuturisticPanel(int mouseX, int mouseY) {
        for (Panel panel : panels.values()) {
            if (contains(mouseX, mouseY, panel.x, panel.y, panel.x + PANEL_WIDTH, panel.y + panelHeight(panel.category))) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if(isAdjustTheme()){if(!adjust.key(typedChar,keyCode)&&(keyCode==Keyboard.KEY_ESCAPE||keyCode==Keyboard.KEY_RSHIFT))mc.displayGuiScreen(null);return;}
        if(isLavalampTheme()){if(!lavalamp.key(typedChar,keyCode)&&(keyCode==Keyboard.KEY_ESCAPE||keyCode==Keyboard.KEY_RSHIFT))mc.displayGuiScreen(null);return;}
        if(isBreezeTheme()){if(!breeze.key(typedChar,keyCode)&&(keyCode==Keyboard.KEY_ESCAPE||keyCode==Keyboard.KEY_RSHIFT))mc.displayGuiScreen(null);return;}
        if (isXanaxTheme()) {
            if (!xanax.key(typedChar, keyCode) && (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RSHIFT)) mc.displayGuiScreen(null);
            return;
        }
        if (isNeverLoseTheme()) {
            if (!neverLose.key(typedChar, keyCode) && (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RSHIFT)) mc.displayGuiScreen(null);
            return;
        }
        if (isAugustusTheme()) {
            AugustusImGui.handleKey();
            if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RSHIFT) {
                mc.displayGuiScreen(null);
            }
            return;
        }
        if (bindingModule != null) {
            bindingModule.setKey(keyCode == Keyboard.KEY_ESCAPE ? Keyboard.KEY_NONE : keyCode);
            bindingModule = null;
            Vibe.getInstance().getConfig().save(Vibe.getInstance().getModuleManager());
            return;
        }
        if(isDropdownTheme()&&keyCode==Keyboard.KEY_ESCAPE){
            if(colorPopup!=null){commitEditing();editing=null;colorPopup=null;draggingColor=null;return;}
            if(dropdown.escape())return;
        }
        if (editing != null) {
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                commitEditing();
                editing = null;
                return;
            }
            if (keyCode == Keyboard.KEY_ESCAPE) {
                commitEditing();
                editing = null;
                return;
            }
            if (editing instanceof StringSetting && textEditor != null) {
                if (textEditor.textboxKeyTyped(typedChar, keyCode)) {
                    editBuffer = textEditor.getText();
                    commitEditing();
                }
                return;
            }
            if (keyCode == Keyboard.KEY_BACK && !editBuffer.isEmpty()) {
                editBuffer = editBuffer.substring(0, editBuffer.length() - 1);
                commitEditing();
                return;
            }
            if (typedChar >= 32 && typedChar <= 126 && editBuffer.length() < 96) {
                editBuffer += typedChar;
                commitEditing();
            }
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RSHIFT) {
            mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void onGuiClosed() {
        adjust.close();
        lavalamp.close();
        breeze.close();
        skeetScrollbar=null;
        Keyboard.enableRepeatEvents(false);
        neverLose.close();
        xanax.close();
        dropdown.close();
        AugustusImGui.closed();
        commitEditing();
        dragging=null;draggingSlider=null;rangeDrag=null;colorPopup=null;draggingColor=null;bindingModule=null;
        draggingSkeet=false;resizingSkeet=false;editing=null;textEditor=null;
        targets.clear();
        SAVED_PANELS.clear();
        for (Panel panel : panels.values()) {
            SAVED_PANELS.put(panel.category, new int[] {panel.x, panel.y});
        }
        SAVED_EXPANDED.clear();
        for (Module module : expandedModules) {
            SAVED_EXPANDED.add(module.getId());
        }
        SAVED_OPEN_SETTINGS.clear();
        for (Module module : Vibe.getInstance().getModuleManager().getModules()) {
            for (Setting<?> setting : module.getSettings()) {
                if (setting instanceof MultiSelectSetting && openSelections.contains(setting)) {
                    SAVED_OPEN_SETTINGS.add(settingKey(module, setting));
                }
            }
        }
        SAVED_SKEET_X = skeetX;
        SAVED_SKEET_Y = skeetY;
        SAVED_SKEET_SCROLL = skeetScroll;
        SAVED_SKEET_WIDTH = skeetWidth;
        SAVED_SKEET_HEIGHT = skeetHeight;
        SAVED_SKEET_CATEGORY = skeetCategory;
        Vibe.getInstance().getConfig().save(Vibe.getInstance().getModuleManager());
        ClickGuiModule clickGui = Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);
        if (clickGui != null) clickGui.setEnabled(false);
        super.onGuiClosed();
    }

    /** Text controls are live: every keystroke updates and persists the setting. */
    private void commitEditing() {
        if (editing instanceof ColorSetting) {
            ((ColorSetting) editing).setHex(editBuffer);
        } else if (editing instanceof StringSetting) {
            ((StringSetting) editing).setValue(editBuffer);
        }
        if (editing != null && Vibe.getInstance().getConfig() != null) {
            Vibe.getInstance().getConfig().save(Vibe.getInstance().getModuleManager());
        }
    }

    private boolean hasVisibleSettings(Module module) {
        for (Setting<?> setting : module.getSettings()) {
            if (setting.isVisible()) {
                return true;
            }
        }
        return false;
    }

    private String settingKey(Module module, Setting<?> setting) {
        return module.getId() + ":" + setting.getRawName();
    }

    private void drawDropdownColorPopup(ColorPopup popup){
        DropdownStyle style=new DropdownStyle(Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class),System.currentTimeMillis());
        int x=popup.left,y=popup.top,left=x+6,top=y+16;
        int fill=style.light?0xFFF5F7F6:0xFF18181E;
        DropdownStyle.rect(x-2,y+2,COLOR_POPUP_WIDTH+4,COLOR_POPUP_HEIGHT+3,8,0x55000000);
        DropdownStyle.rect(x,y,COLOR_POPUP_WIDTH,COLOR_POPUP_HEIGHT,6,style.light?0xFFB9C9C3:0xFF474750);
        DropdownStyle.rect(x+1,y+1,COLOR_POPUP_WIDTH-2,COLOR_POPUP_HEIGHT-2,5,fill);
        DropdownStyle.label("Color",x+6,y+1,COLOR_POPUP_WIDTH-12,style.text);
        DropdownStyle.gradient(left,top,76,76,0xFFFFFFFF,Color.HSBtoRGB(popup.hue,1,1));
        DropdownStyle.verticalGradient(left,top,76,76,0x00000000,0xFF000000);
        int sx=left+Math.round(popup.saturation*76),sy=top+Math.round((1-popup.brightness)*76);
        DropdownStyle.rect(sx-3,sy-3,7,7,4,0xFFFFFFFF);DropdownStyle.rect(sx-2,sy-2,5,5,3,Color.HSBtoRGB(popup.hue,popup.saturation,popup.brightness));
        RenderUtils.transparencyGrid(x+86,top,x+110,top+76,4);DropdownStyle.rect(x+86,top,24,76,3,popup.setting.getArgb());
        int hueY=top+81;
        for(int i=0;i<6;i++){int a=left+i*76/6,b=left+(i+1)*76/6;DropdownStyle.gradient(a,hueY,b-a,8,Color.HSBtoRGB(i/6F,1,1),Color.HSBtoRGB((i+1)/6F,1,1));}
        int hx=left+Math.round(popup.hue*76);DropdownStyle.rect(hx-1,hueY-2,2,12,1,style.text);
        int ay=hueY+14;RenderUtils.transparencyGrid(left,ay,left+76,ay+8,3);
        DropdownStyle.gradient(left,ay,76,8,popup.setting.getArgb()&0xFFFFFF,popup.setting.getArgb()|0xFF000000);
        int ax=left+Math.round(popup.setting.getAlpha()*76/255F);DropdownStyle.rect(ax-1,ay-2,2,12,1,style.text);
        DropdownStyle.rect(left,y+127,103,15,3,style.light?0xFFE1E8E5:0xFF2B2B35);
        DropdownStyle.label(editing==popup.setting?editBuffer+"|":popup.setting.getHex(),left+4,y+128,95,style.text);
    }
    private void drawColorPopup(ColorPopup popup) {
        if(isDropdownTheme()){drawDropdownColorPopup(popup);return;}
        int left = popup.left;
        int top = popup.top;
        int squareLeft = left + 6;
        int squareTop = top + 16;
        int squareSize = 76;
        RenderUtils.roundedRect(left - 2, top - 2, left + COLOR_POPUP_WIDTH + 2, top + COLOR_POPUP_HEIGHT + 2, 7.0F, 0xFF050912);
        RenderUtils.roundedRect(left, top, left + COLOR_POPUP_WIDTH, top + COLOR_POPUP_HEIGHT, 6.0F, 0xFF101C30);
        RenderUtils.roundedTopRect(left, top, left + COLOR_POPUP_WIDTH, top + 14, 6.0F, 0xFF172A46);
        RenderUtils.roundedOutline(left, top, left + COLOR_POPUP_WIDTH, top + COLOR_POPUP_HEIGHT, 6.0F, 1.0F, 0xFF354B6B);
        fontRendererObj.drawStringWithShadow(dev.vibe.language.LanguageManager.translate("COLOR"), left + 6, top + 4, RenderUtils.TEXT);
        for (int row = 0; row < 10; row++) {
            for (int column = 0; column < 10; column++) {
                float saturation = column / 9.0F;
                float brightness = 1.0F - row / 9.0F;
                int rgb = Color.HSBtoRGB(popup.hue, saturation, brightness) | 0xFF000000;
                int x = squareLeft + Math.round(column * squareSize / 10.0F);
                int y = squareTop + Math.round(row * squareSize / 10.0F);
                Gui.drawRect(x, y, squareLeft + Math.round((column + 1) * squareSize / 10.0F),
                        squareTop + Math.round((row + 1) * squareSize / 10.0F), rgb);
            }
        }
        int selectorX = squareLeft + Math.round(popup.saturation * squareSize);
        int selectorY = squareTop + Math.round((1.0F - popup.brightness) * squareSize);
        drawColorSelector(selectorX, selectorY);
        RenderUtils.roundedRect(left + 86, squareTop - 2, left + 111, squareTop + squareSize + 2, 4.0F, 0xFF060B14);
        RenderUtils.transparencyGrid(left + 88, squareTop, left + 109, squareTop + squareSize, 3);
        RenderUtils.roundedRect(left + 88, squareTop, left + 109, squareTop + squareSize, 2.0F, popup.setting.getArgb());
        int hueTop = squareTop + squareSize + 5;
        for (int segment = 0; segment < 12; segment++) {
            int color = Color.HSBtoRGB(segment / 12.0F, 0.90F, 1.0F) | 0xFF000000;
            int x = squareLeft + Math.round(segment * squareSize / 12.0F);
            Gui.drawRect(x, hueTop, squareLeft + Math.round((segment + 1) * squareSize / 12.0F), hueTop + 8, color);
        }
        int hueX = squareLeft + Math.round(popup.hue * squareSize);
        Gui.drawRect(hueX - 1, hueTop - 2, hueX + 2, hueTop + 10, 0xFFFFFFFF);
        int alphaTop = hueTop + 14;
        RenderUtils.roundedRect(squareLeft - 1, alphaTop - 1, squareLeft + squareSize + 1, alphaTop + 9, 3.0F, 0xFF060B14);
        RenderUtils.transparencyGrid(squareLeft, alphaTop, squareLeft + squareSize, alphaTop + 8, 3);
        int opaque = popup.setting.getArgb() | 0xFF000000;
        for (int segment = 0; segment < squareSize; segment += 2) {
            int alpha = Math.round((segment + 2) * 255.0F / squareSize);
            Gui.drawRect(squareLeft + segment, alphaTop, Math.min(squareLeft + squareSize, squareLeft + segment + 2), alphaTop + 8,
                    RenderUtils.alpha(opaque, alpha));
        }
        int alphaX = squareLeft + Math.round(popup.setting.getAlpha() * squareSize / 255.0F);
        Gui.drawRect(alphaX - 1, alphaTop - 2, alphaX + 2, alphaTop + 10, 0xFFFFFFFF);
        RenderUtils.roundedRect(squareLeft, top + 127, left + 109, top + 142, 3.0F, 0xFF0A1020);
        String hex = editing == popup.setting ? editBuffer : popup.setting.getHex();
        fontRendererObj.drawStringWithShadow(hex, squareLeft + 4, top + 131, editing == popup.setting ? RenderUtils.TEXT : RenderUtils.MUTED);
    }

    private void handleColorPopupClick(int mouseX, int mouseY, int mouseButton) {
        if(isDropdownTheme()&&mouseButton!=0)return;
        int squareLeft = colorPopup.left + 6;
        int squareTop = colorPopup.top + 16;
        if (contains(mouseX, mouseY, squareLeft, squareTop, squareLeft + 76, squareTop + 76)) {
            draggingColor = ColorPopupPart.SATURATION_BRIGHTNESS;
            updateColorPopup(mouseX, mouseY);
            return;
        }
        int hueTop = squareTop + 76 + 5;
        if (contains(mouseX, mouseY, squareLeft, hueTop - 2, squareLeft + 76, hueTop + 10)) {
            draggingColor = ColorPopupPart.HUE;
            updateColorPopup(mouseX, mouseY);
            return;
        }
        int alphaTop = hueTop + 14;
        if (contains(mouseX, mouseY, squareLeft, alphaTop - 2, squareLeft + 76, alphaTop + 10)) {
            draggingColor = ColorPopupPart.ALPHA;
            updateColorPopup(mouseX, mouseY);
            return;
        }
        if (contains(mouseX, mouseY, squareLeft, colorPopup.top + 126, colorPopup.left + 110, colorPopup.top + 143)) {
            editing = colorPopup.setting;
            editBuffer = colorPopup.setting.getHex();
        }
    }

    private void updateColorPopup(int mouseX, int mouseY) {
        if (draggingColor == ColorPopupPart.SATURATION_BRIGHTNESS) {
            colorPopup.saturation = Math.max(0.0F, Math.min(1.0F, (mouseX - colorPopup.left - 6) / 76.0F));
            colorPopup.brightness = Math.max(0.0F, Math.min(1.0F, 1.0F - (mouseY - colorPopup.top - 16) / 76.0F));
        } else if (draggingColor == ColorPopupPart.HUE) {
            colorPopup.hue = Math.max(0.0F, Math.min(1.0F, (mouseX - colorPopup.left - 6) / 76.0F));
        }
        int rgb = Color.HSBtoRGB(colorPopup.hue, colorPopup.saturation, colorPopup.brightness);
        int alpha = draggingColor == ColorPopupPart.ALPHA
                ? Math.max(0, Math.min(255, Math.round((mouseX - colorPopup.left - 6) * 255.0F / 76.0F)))
                : colorPopup.setting.getAlpha();
        colorPopup.setting.setRgba((rgb >>> 16) & 255, (rgb >>> 8) & 255, rgb & 255, alpha);
    }

    /** Pixel-circle marker: legible against any saturation/brightness value. */
    private void drawColorSelector(int x, int y) {
        Gui.drawRect(x - 2, y - 4, x + 3, y + 5, 0xFF101827);
        Gui.drawRect(x - 4, y - 2, x + 5, y + 3, 0xFF101827);
        Gui.drawRect(x - 1, y - 3, x + 2, y + 4, 0xFFFFFFFF);
        Gui.drawRect(x - 3, y - 1, x + 4, y + 2, 0xFFFFFFFF);
        Gui.drawRect(x - 1, y - 1, x + 2, y + 2, 0xFF101827);
    }

    private int guiAccent(float phase) {
        ClickGuiModule clickGui = Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);
        if (clickGui == null) {
            return RenderUtils.accent(phase);
        }
        float time = (System.currentTimeMillis() % 5500L) / 5500.0F;
        float blend = (float) ((Math.sin((time + phase) * Math.PI * 2.0D) + 1.0D) * 0.5D);
        return RenderUtils.blend(clickGui.getPrimaryColor().getArgb(), clickGui.getSecondaryColor().getArgb(), blend);
    }

    private void updateSlider(Target target, int mouseX) {
        double ratio = Math.max(0.0D, Math.min(1.0D,
                (mouseX - target.left) / (double) Math.max(1, target.right - target.left)));
        if (target.type == TargetType.NUMBER) {
            NumberSetting number = (NumberSetting) target.setting;
            number.setValue(number.getMinimum() + (number.getMaximum() - number.getMinimum()) * ratio);
        } else if (target.type == TargetType.RANGE) {
            RangeSetting range = (RangeSetting) target.setting;
            double value = range.getMinimum() + (range.getMaximum() - range.getMinimum()) * ratio;
            if(rangeDrag!=null)rangeDrag.move(value);
        }
    }

    private String compact(double value) {
        return Math.abs(value - Math.rint(value)) < 0.001D ? Integer.toString((int) Math.rint(value))
                : String.format(java.util.Locale.ROOT, "%.2f", value);
    }

    private String ellipsize(String value, int max) {
        return value.length() <= max ? value : value.substring(0, Math.max(0, max - 1)) + "…";
    }

    private boolean contains(int x, int y, int left, int top, int right, int bottom) {
        return x >= left && x < right && y >= top && y < bottom;
    }

    private boolean isFuturisticTheme() {
        ClickGuiModule clickGui = Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);
        return clickGui != null && clickGui.getTheme().is("Futuristic");
    }
    private boolean isDropdownTheme(){
        ClickGuiModule settings=Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);
        return settings!=null&&(settings.getTheme().is("Diablo")||settings.getTheme().is("PacketV3")||settings.getTheme().is("Novoline")||settings.getTheme().is("SuizideX")||settings.getTheme().is("Wurst")||settings.getTheme().is("Fan"));
    }

    private boolean isSkeetTheme() {
        ClickGuiModule clickGui = Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);
        return clickGui == null || clickGui.getTheme().is("Skeet");
    }

    private final net.minecraft.client.gui.GuiButton diabloConfigButton=new net.minecraft.client.gui.GuiButton(90417,0,0,"Config Menu");
    private boolean isBreezeTheme(){ClickGuiModule clickGui=Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);return clickGui!=null&&clickGui.getTheme().is("Breeze");}
    private boolean isAdjustTheme(){ClickGuiModule clickGui=Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);return clickGui!=null&&clickGui.getTheme().is("Adjust");}
    private boolean isLavalampTheme(){ClickGuiModule clickGui=Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);return clickGui!=null&&clickGui.getTheme().is("Lavalamp");}
    public boolean isTypingForMovement(){
        if(isAugustusTheme())return AugustusImGui.wantsTextInput();
        return dev.vibe.input.GuiInputFocus.typing(isAdjustTheme()?adjust:isLavalampTheme()?lavalamp:isBreezeTheme()?breeze:isNeverLoseTheme()?neverLose:isXanaxTheme()?xanax:this);
    }

    public boolean blocksCombatInput() {
        return isLavalampTheme() ? lavalamp.editingSettingOrBind() : isTypingForMovement();
    }

    private boolean isNeverLoseTheme() {
        ClickGuiModule clickGui = Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);
        return clickGui != null && clickGui.getTheme().is("NeverLose");
    }

    private boolean isAugustusTheme() {
        ClickGuiModule clickGui = Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);
        return clickGui != null && clickGui.getTheme().is("Augustus");
    }

    private boolean isXanaxTheme() {
        ClickGuiModule clickGui = Vibe.getInstance().getModuleManager().getModule(ClickGuiModule.class);
        return clickGui != null && clickGui.getTheme().is("Xanax");
    }

    private boolean insideSkeetContent(int mouseX, int mouseY) {
        int boardWidth = boardWidth();
        int boardHeight = boardHeight();
        return contains(mouseX, mouseY, skeetX + SKEET_SIDEBAR_WIDTH + 8, skeetY + 5,
                skeetX + boardWidth - 6, skeetY + boardHeight - 5);
    }

    private int boardWidth() {
        return Math.max(SKEET_MIN_WIDTH, Math.min(skeetWidth, Math.max(SKEET_MIN_WIDTH, width - 16)));
    }

    private int boardHeight() {
        return Math.max(120, Math.min(skeetHeight, Math.max(120, height - 40)));
    }

    private enum TargetType {
        CATEGORY, MODULE, BOOLEAN, NUMBER, RANGE, MODE, MODE_OPTION, COLOR_TOGGLE, TEXT, MULTI_TOGGLE, MULTI_OPTION
    }

    private enum ColorPopupPart {
        SATURATION_BRIGHTNESS, HUE, ALPHA
    }

    private static final class ColorPopup {
        private final ColorSetting setting;
        private final int left;
        private final int top;
        private float hue;
        private float saturation;
        private float brightness;

        private ColorPopup(ColorSetting setting, int left, int top) {
            this.setting = setting;
            this.left = left;
            this.top = top;
            float[] hsb = Color.RGBtoHSB(setting.getRed(), setting.getGreen(), setting.getBlue(), null);
            hue = hsb[0];
            saturation = hsb[1];
            brightness = hsb[2];
        }

        private boolean contains(int x, int y) {
            return x >= left && x < left + COLOR_POPUP_WIDTH && y >= top && y < top + COLOR_POPUP_HEIGHT;
        }
    }

    private static final class Target {
        private String dropdownPanel;
        private final TargetType type;
        private final int left;
        private final int top;
        private final int right;
        private final int bottom;
        private final Module module;
        private final Setting<?> setting;
        private final int channel;

        private Target(TargetType type, int left, int top, int right, int bottom, Module module, Setting<?> setting, int channel) {
            this.type = type;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.module = module;
            this.setting = setting;
            this.channel = channel;
        }

        private boolean contains(int x, int y) {
            return x >= left && x < right && y >= top && y < bottom;
        }
    }

    private static final class Panel {
        private final Category category;
        private int x;
        private int y;
        private int height;

        private Panel(Category category, int x, int y) {
            this.category = category;
            this.x = x;
            this.y = y;
        }
    }
}
