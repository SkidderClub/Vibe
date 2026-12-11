package dev.vibe.hud;

import dev.vibe.Vibe;
import dev.vibe.hud.HudManager.HudElement;
import dev.vibe.module.Module;
import dev.vibe.module.impl.client.HudModule;
import dev.vibe.module.impl.client.BlurModule;
import dev.vibe.setting.*;
import dev.vibe.ui.DebugOverlay;
import dev.vibe.ui.KawaseBlur;
import dev.vibe.ui.NeverLoseFont;
import dev.vibe.ui.RenderUtils;
import dev.vibe.ui.novoline.NovolineFonts;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/** Independent measured rows: HUD anchoring, blur silhouette, typography and paint share one layout. */
public final class ArrayListRenderer {
    private final Minecraft mc = Minecraft.getMinecraft();
    private final NeverLoseFont smooth = new NeverLoseFont(java.awt.Font.PLAIN, 18);
    private final NeverLoseFont bold = new NeverLoseFont(java.awt.Font.BOLD, 18);

    public void draw(HudModule hud, HudElement element, ScaledResolution screen, boolean preview) {
        applyPreset(hud);
        ArrayListSettings s = hud.array;
        boolean novoline = s.font.is("Novoline Client");
        FontRenderer bitmapFont = novoline ? NovolineFonts.pixel()
                : s.font.is("Minecraft") || s.font.is("Novoline Vanilla") ? mc.fontRendererObj : null;
        NeverLoseFont smoothFont = s.font.is("Smooth Bold") ? bold : smooth;
        String format = !novoline && s.bold.isEnabled() ? "§l" : "";
        hud.synchronizeArrayListModules();
        List<Row> rows = new ArrayList<>();
        for (Module module : Vibe.getInstance().getModuleManager().getModules()) {
            if (module.isEnabled() && hud.getArrayListModules().isSelected(module.getRawName())) {
                rows.add(new Row(name(module.getName(), s), suffix(module,s), module.getCategory().ordinal()));
            }
        }
        if (preview && rows.isEmpty()) {
            rows.add(new Row(name("Inventory Manager",s), ArrayListStyle.decorate("Normal",s),0));
            rows.add(new Row(name("Custom Cosmetics",s), "",0));
            rows.add(new Row(name("Sprint",s), ArrayListStyle.decorate("Legit",s),0));
        }
        final float scale = s.scale.getFloat() * element.getScale();
        float inset = Math.max(s.padding.getFloat(), Math.max(hud.getArrayOutline().isEnabled() ? s.outlineWidth.getFloat() + 1 : 1,
                s.rail.is("None") ? 0 : s.railWidth.getFloat() + 1));
        float maximum = 12;
        for (Row row : rows) {
            row.width = textWidth(row.name + row.suffix, bitmapFont, smoothFont, format)*scale + 2*inset*scale;
            maximum = Math.max(maximum,row.width);
        }
        Comparator<Row> width = Comparator.comparingDouble((Row r) -> -r.width).thenComparing(r -> r.name);
        Collections.sort(rows,s.sorting.is("Width") ? width : s.sorting.is("Category")
                ? Comparator.comparingInt((Row r) -> r.category).thenComparing(width) : Comparator.comparing(r -> r.name));
        float textHeight = bitmapFont != null ? bitmapFont.FONT_HEIGHT : smoothFont.inkHeight("Agjpqy");
        float rh = Math.max(textHeight + 2 * (hud.getArrayOutline().isEnabled() ? s.outlineWidth.getFloat() + 1 : 1),s.rowHeight.getFloat())*scale;
        float gap = s.gap.getFloat()*scale;
        int maxRows = Math.max(1,(int)(screen.getScaledHeight()/(rh+gap)));
        if(rows.size()>maxRows)rows=new ArrayList<>(rows.subList(0,maxRows));
        int w = (int)Math.ceil(maximum), h = (int)Math.ceil(Math.max(1,rows.size()*(rh+gap)-gap));

        int left = element.left(screen,w);
        boolean right = s.alignment.is("Right") || s.alignment.is("Auto") && element.isRightAnchored();
        int top = element.top(screen,h);
        element.setBounds(left,top,w,rows.isEmpty()?0:h);
        if(rows.isEmpty() || !preview && DebugOverlay.overlaps(left-12,top-12,left+w+12,top+h+12))return;
        BlurModule blur = Vibe.getInstance().getModuleManager().getModule(BlurModule.class);
        // The blur samples the screen at HUD coordinates; the editor's scaled preview would show the wrong region.
        HudManager manager = Vibe.getInstance().getHudManager();
        boolean lava = manager != null && "Lavalamp".equalsIgnoreCase(manager.theme(element, hud));
        boolean blurred = !lava && (!preview || manager!=null && manager.isFramebufferPreview()) && blur!=null && blur.isEnabled() && blur.getElements().isSelected(BlurModule.ARRAY_LIST);
        long now=System.currentTimeMillis();
        for(int i=0;i<rows.size();i++){
            Row row=rows.get(i); row.x=right?left+w-row.width:left; row.y=top+i*(rh+gap);
            if(s.background.is("Rectangle")){row.x=left;row.width=w;}
            row.color=color(hud,i,rows.size(),0,now);
        }
        boolean blend=GL11.glIsEnabled(GL11.GL_BLEND), texture=GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST), alphaTest=GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        boolean lighting=GL11.glIsEnabled(GL11.GL_LIGHTING),fog=GL11.glIsEnabled(GL11.GL_FOG);
        int alphaFunction=GL11.glGetInteger(GL11.GL_ALPHA_TEST_FUNC);
        float alphaReference=GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF);
        int src=GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),dst=GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcAlpha=GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),dstAlpha=GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT|GL11.GL_COLOR_BUFFER_BIT|GL11.GL_CURRENT_BIT|GL11.GL_LINE_BIT);
        try {
            GlStateManager.enableDepth();GlStateManager.disableDepth();
            GlStateManager.enableLighting();GlStateManager.disableLighting();
            GlStateManager.enableFog();GlStateManager.disableFog();
            GlStateManager.resetColor();
            GlStateManager.alphaFunc(GL11.GL_GREATER,0.001f);
            // KawaseBlur captures and filters the complete framebuffer. Doing
            // that once per entry turned a twenty-row list into twenty full
            // screen blur passes. Blur the list silhouette as one region,
            // then paint the individual cards over it below.
            if(blurred){
                // Capture and filter once, then clip the shared blurred frame
                // to every visible card. This keeps blur inside each real
                // ArrayList background instead of filling the stair-step gap.
                KawaseBlur.prepareRoundedFrame(blur.getStrength().getInt(),0);
                for(Row row:rows)KawaseBlur.drawRoundedRegion((int)Math.floor(row.x),(int)Math.floor(row.y),
                        (int)Math.ceil(row.x+row.width),(int)Math.ceil(row.y+rh),s.radius.getFloat()*scale,blur.getStrength().getInt(),0);
            }
            // The blur compositor restores raw GL attributes without restoring Minecraft's
            // cache. Synchronize AFTER blur, immediately before painting the first fill.
            GlStateManager.disableBlend();GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(1,0,1,0);GlStateManager.tryBlendFuncSeparate(770,771,1,0);
            GlStateManager.resetColor();
            int background = alpha(hud.getBackground().getArgb(), s.opacity.getFloat());
            if (s.background.is("Rectangle")) {
                if (lava) manager.drawLavaLamp(hud, left, top, w, h, s.radius.getFloat()*scale, s.opacity.getFloat(),"arraylist".hashCode());
                else RenderUtils.roundedRect(left, top, left+w, top+h, s.radius.getFloat()*scale, background);
            } else if (s.background.is("Steps")) for (int index=0;index<rows.size();index++) {
                Row row=rows.get(index);
                // Shared rounded boundaries prevent one-pixel double alpha at fractional row scales.
                int rowTop=Math.round(row.y),rowBottom=Math.round(row.y+rh);
                if (lava) manager.drawLavaLamp(hud, row.x, rowTop, row.width, rowBottom-rowTop, s.radius.getFloat()*scale, s.opacity.getFloat(),"arraylist".hashCode()*31L+row.name.hashCode());
                else RenderUtils.roundedRect(Math.round(row.x),rowTop,Math.round(row.x+row.width),rowBottom,
                            s.radius.getFloat()*scale,background);
            }
            final List<Row> paintedRows=rows;
            List<ArrayListOutline.Box> boxes=new ArrayList<ArrayListOutline.Box>();
            for(Row row:rows)boxes.add(new ArrayListOutline.Box(row.x,row.y,row.x+row.width,row.y+rh));
            if(hud.getArrayOutline().isEnabled()) drawPerimeter(boxes,s.outline.getValue(),s.outlineWidth.getFloat()*scale,
                    s.radius.getFloat()*scale,s.glow.isEnabled()?s:null,index->border(paintedRows.get(index),s));
            if(s.rail.is("Full")) drawPerimeter(boxes,s.background.is("Rectangle")?"Rectangle":"Steps",s.railWidth.getFloat()*scale,
                    s.radius.getFloat()*scale,s.glow.isEnabled()?s:null,index->paintedRows.get(index).color);
            // Full outlines restore the background pass's disabled blend state.
            // Text/glow must blend regardless of which rail shape was selected.
            GlStateManager.disableBlend();GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770,771,1,0);
            for(int i=0;i<rows.size();i++){
                Row r=rows.get(i);
                float rail=s.railWidth.getFloat()*scale;
                if(s.rail.is("Both")||s.rail.is("Outer"))rect(right?r.x+r.width-rail:r.x,r.y,right?r.x+r.width:r.x+rail,r.y+rh,r.color);
                if(s.rail.is("Both")||s.rail.is("Inner"))rect(right?r.x:r.x+r.width-rail,r.y,right?r.x+rail:r.x+r.width,r.y+rh,r.color);
                float textWidth = textWidth(r.name + r.suffix, bitmapFont, smoothFont, format)*scale;
                float x=right?r.x+r.width-inset*scale-textWidth:r.x+inset*scale;
                float y=r.y+(rh-textHeight*scale)/2;
                if (bitmapFont == null) y -= (smoothFont.inkTop("Agjpqy") - 1)*scale;
                drawText(r.name,x,y,s,hud,i,rows.size(),now,false,element.getScale(),bitmapFont,smoothFont,format);
                drawText(r.suffix,x+textWidth(r.name,bitmapFont,smoothFont,format)*scale,y,s,hud,i,rows.size(),now,true,
                        element.getScale(),bitmapFont,smoothFont,format);
            }
        } finally {
            // Restore Minecraft's cache too; glPopAttrib alone only restores
            // driver state and leaves subsequent HUD elements out of sync.
            if(blend)GlStateManager.enableBlend();else GlStateManager.disableBlend();
            if(texture)GlStateManager.enableTexture2D();else GlStateManager.disableTexture2D();
            if(depth)GlStateManager.enableDepth();else GlStateManager.disableDepth();
            if(lighting)GlStateManager.enableLighting();else GlStateManager.disableLighting();
            if(fog)GlStateManager.enableFog();else GlStateManager.disableFog();
            if(alphaTest)GlStateManager.enableAlpha();else GlStateManager.disableAlpha();
            GlStateManager.alphaFunc(alphaFunction,alphaReference);
            GlStateManager.tryBlendFuncSeparate(src,dst,srcAlpha,dstAlpha);
            GL11.glPopAttrib();GlStateManager.resetColor();GlStateManager.color(1,1,1,1);
        }
    }

    public static String name(String name,ArrayListSettings s){return ArrayListStyle.name(name,s);}
    public static String suffix(Module module,ArrayListSettings s){
        if(s.suffix.is("None"))return "";
        if(module instanceof dev.vibe.module.impl.world.AutoFishModule)return ArrayListStyle.decorate(((dev.vibe.module.impl.world.AutoFishModule)module).getStatus(),s);
        List<String> values=new ArrayList<>();
        for(Setting<?> setting:module.getSettings())if(setting instanceof ModeSetting && setting.isVisible()){
            if(s.suffix.is("All Modes"))values.add(((ModeSetting)setting).getValue());
            else if(setting.getRawName().equalsIgnoreCase("Mode")){values.clear();values.add(((ModeSetting)setting).getValue());break;}
        }
        if(values.isEmpty()&&s.suffix.is("Mode"))for(Setting<?> setting:module.getSettings())if(setting instanceof ModeSetting&&setting.isVisible()){
            values.add(((ModeSetting)setting).getValue());break;
        }
        return values.isEmpty()?"":ArrayListStyle.decorate(String.join(" / ",values),s);
    }
    private static float textWidth(String text, FontRenderer bitmapFont, NeverLoseFont smoothFont, String format) {
        return bitmapFont != null ? bitmapFont.getStringWidth(format + text) : smoothFont.width(text);
    }

    private static void text(String text, float x, float y, int color, FontRenderer bitmapFont,
                             NeverLoseFont smoothFont, String format) {
        // Vanilla treats alpha 0..3 as an unspecified alpha and makes it fully
        // opaque. A faint glow/faded row must never turn into solid copies.
        if ((color >>> 24) < (bitmapFont != null ? 4 : 1)) return;
        if (bitmapFont != null) bitmapFont.drawString(format + text, x, y, color, false);
        else smoothFont.draw(text, x, y-1, color);
    }
    private void drawText(String text,float x,float y,ArrayListSettings s,HudModule hud,int index,int count,long now,boolean suffix,
                          float elementScale, FontRenderer bitmapFont, NeverLoseFont smoothFont, String format){
        if(text.isEmpty())return;
        // Only glyph draws happen until the end of this label, so one alpha-test query serves them all.
        if (bitmapFont == null) smoothFont.beginRun();
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(x,y,0);GlStateManager.scale(s.scale.getFloat()*elementScale,s.scale.getFloat()*elementScale,1);
            boolean gradient = s.horizontal.isEnabled() && (!suffix || s.suffixAccent.isEnabled());
            float total=Math.max(1,textWidth(text,bitmapFont,smoothFont,format));
            // Finish each effect for the whole label before painting glyphs.
            // Otherwise the next glyph's glow/shadow overwrites the previous one.
            for (int pass=0;pass<3;pass++) {
                if(pass==0&&!s.textGlow.isEnabled() || pass==1&&!s.shadow.isEnabled())continue;
                float cursor=0;
                for(int i=0;i<(gradient?text.length():1);i++){
                    String part=gradient?text.substring(i,i+1):text;
                    int c=suffix&&!s.suffixAccent.isEnabled()?alpha(s.suffixColor.getArgb(),fade(s,index,count))
                            :color(hud,index,count,gradient?cursor/total:0,now);
                    if(pass==0){
                        float r=Math.min(1.25f,s.textGlowRadius.getFloat()*.35f);int glow=alpha(c,s.textGlowStrength.getFloat()*.18f);
                        for(int j=0;j<4;j++){double a=j*Math.PI/2;text(part,cursor+(float)Math.cos(a)*r,(float)Math.sin(a)*r,glow,bitmapFont,smoothFont,format);}
                    } else if(pass==1)text(part,cursor+1,1,(c&0xFF000000)|((c&0xFCFCFC)>>2),bitmapFont,smoothFont,format);
                    else text(part,cursor,0,c,bitmapFont,smoothFont,format);
                    cursor+=textWidth(part,bitmapFont,smoothFont,format);
                }
            }
        }finally{GlStateManager.popMatrix();if(bitmapFont==null)smoothFont.endRun();}
    }
    private static void drawPerimeter(List<ArrayListOutline.Box> boxes,String shape,float thickness,
                                      float radius,ArrayListSettings glow,java.util.function.IntUnaryOperator colors) {
        if (shape.equals("Rows")) {
            for (int i=0;i<boxes.size();i++) {
                final int row=i;
                paintPath(ArrayListOutline.path(Collections.singletonList(boxes.get(i)),true),thickness,radius,glow,unused->colors.applyAsInt(row));
            }
        } else paintPath(ArrayListOutline.path(boxes,shape.equals("Rectangle")),thickness,radius,glow,colors);
    }
    private static void paintPath(List<ArrayListOutline.Point> path,float thickness,float radius,ArrayListSettings glow,
                                  java.util.function.IntUnaryOperator colors) {
        if(glow!=null) for(int pass=4;pass>=1;pass--) {
            float progress=pass/4F;
            ArrayListOutline.draw(path,thickness+glow.glowRadius.getFloat()*progress,radius,colors,
                    glow.glowStrength.getFloat()*.055F*(1-progress*.7F));
        }
        ArrayListOutline.draw(path,thickness,radius,colors,1);
    }
    private static int border(Row row,ArrayListSettings s){return s.outlineAccent.isEnabled()?row.color:alpha(s.outlineColor.getArgb(),(row.color>>>24)/255f);}
    private static float fade(ArrayListSettings s,int row,int count){return ArrayListStyle.fade(s,row,count);}
    public static int color(HudModule hud,int row,int count,float x,long time){
        return ArrayListStyle.color(hud.array,hud.getArrayPrimaryColor().getArgb(),hud.getArraySecondaryColor().getArgb(),row,count,x,time);
    }
    private static int alpha(int color,float opacity){return (Math.max(0,Math.min(255,Math.round((color>>>24)*opacity)))<<24)|(color&0xFFFFFF);}
    private static void rect(float l,float t,float r,float b,int color){
        if(r<=l||b<=t||(color>>>24)==0)return;
        GlStateManager.disableTexture2D();GlStateManager.enableBlend();GlStateManager.tryBlendFuncSeparate(770,771,1,0);
        GlStateManager.color((color>>16&255)/255f,(color>>8&255)/255f,(color&255)/255f,(color>>>24)/255f);
        GL11.glBegin(GL11.GL_QUADS);GL11.glVertex2f(l,b);GL11.glVertex2f(r,b);GL11.glVertex2f(r,t);GL11.glVertex2f(l,t);GL11.glEnd();
        GlStateManager.enableTexture2D();GlStateManager.color(1,1,1,1);
    }
    public static void applyPreset(HudModule hud){
        if(ArrayListStyle.applyPreset(hud.array,hud.getArrayOutline(),hud.getBackground(),
                hud.getArrayPrimaryColor(),hud.getArraySecondaryColor()) && Vibe.getInstance().getConfig()!=null)
            Vibe.getInstance().getConfig().save(Vibe.getInstance().getModuleManager());
    }
    private static final class Row {
        final String name,suffix;final int category;float width,x,y;int color;
        Row(String name,String suffix,int category){this.name=name;this.suffix=suffix;this.category=category;}
    }
}
