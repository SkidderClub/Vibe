package dev.vibe.hud;

import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ColorSetting;
import java.util.Locale;

/** Legacy Array List presets and row colors shared by both renderers. */
public final class ArrayListStyle {
    private ArrayListStyle() { }

    /** Compiled once; String.replaceAll compiled it again for every module in every frame. */
    private static final java.util.regex.Pattern CAMEL_CASE=java.util.regex.Pattern.compile("([a-z])([A-Z])");
    public static String name(String name,ArrayListSettings s){
        String result=s.spaces.isEnabled()?CAMEL_CASE.matcher(name).replaceAll("$1 $2"):name.replace(" ","");
        return s.casing.is("Lowercase")?result.toLowerCase(Locale.ROOT):s.casing.is("Uppercase")?result.toUpperCase(Locale.ROOT):result;
    }
    public static String decorate(String value,ArrayListSettings s){
        if(s.suffix.is("None"))return "";
        if(s.casing.is("Lowercase"))value=value.toLowerCase(Locale.ROOT);
        if(s.casing.is("Uppercase"))value=value.toUpperCase(Locale.ROOT);
        return s.separator.is("Dash")?" - "+value:s.separator.is("Brackets")?" ["+value+"]":s.separator.is("Parentheses")?" ("+value+")":" "+value;
    }
    public static float fade(ArrayListSettings s,int row,int count){return s.opacity.getFloat()*(1-s.fade.getFloat()*row/Math.max(1f,count-1));}
    public static int color(ArrayListSettings s, int first, int second, int row, int count, float x, long time){
        float phase=row/Math.max(1f,count-1)*s.spread.getFloat()+x;
        float clock=(time%1000000L)/4000f*s.speed.getFloat(),t=0;
        int c;
        if(s.color.is("Rainbow"))c=java.awt.Color.HSBtoRGB((phase*.2f+clock)%1,s.saturation.getFloat(),s.brightness.getFloat());
        else {if(s.color.is("Gradient"))t=Math.min(1,phase);else if(s.color.is("Wave")||s.color.is("Fade"))t=(float)(Math.sin((phase-clock)*Math.PI*2)*.5+.5);
            if(s.color.is("Fade"))second=(first&0xFF000000)|((first&0xFCFCFC)>>2);
            c=blend(first,second,t);}
        return alpha(c,fade(s,row,count));
    }
    public static int alpha(int color,float opacity){return (Math.max(0,Math.min(255,Math.round((color>>>24)*opacity)))<<24)|(color&0xFFFFFF);}
    private static int blend(int first, int second, float amount) {
        amount = Math.max(0.0F, Math.min(1.0F, amount));
        int alpha = (int) (((first >>> 24) & 255) + (((second >>> 24) & 255) - ((first >>> 24) & 255)) * amount);
        int red = (int) (((first >>> 16) & 255) + (((second >>> 16) & 255) - ((first >>> 16) & 255)) * amount);
        int green = (int) (((first >>> 8) & 255) + (((second >>> 8) & 255) - ((first >>> 8) & 255)) * amount);
        int blue = (int) ((first & 255) + ((second & 255) - (first & 255)) * amount);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    public static boolean applyPreset(ArrayListSettings s, BooleanSetting outline, ColorSetting base, ColorSetting primary, ColorSetting secondary) {
        if (s.preset.is("Custom")) return false;
        String preset = s.preset.getValue();
        s.font.setValue("Smooth");s.scale.setValue(1d);s.casing.setValue("Original");s.spaces.setEnabled(true);s.bold.setEnabled(false);
        s.shadow.setEnabled(true);s.suffix.setValue("Mode");s.separator.setValue("Space");s.suffixAccent.setEnabled(false);s.suffixColor.setValue(0xFFCCCCCC);
        s.sorting.setValue("Width");s.alignment.setValue("Auto");s.rowHeight.setValue(12d);s.padding.setValue(4d);s.gap.setValue(0d);
        s.radius.setValue(0d);s.backgroundTint.setValue(0d);s.background.setValue("Steps");s.rail.setValue("None");s.railWidth.setValue(1d);s.outline.setValue("Steps");
        outline.setEnabled(false);s.outlineAccent.setEnabled(true);s.outlineWidth.setValue(1d);
        s.color.setValue("Wave");s.horizontal.setEnabled(false);s.fade.setValue(0d);s.opacity.setValue(1d);s.glow.setEnabled(false);s.textGlow.setEnabled(false);
        s.speed.setValue(1d);s.spread.setValue(1d);base.setValue(0xC0101117);
        if(preset.equals("Rose Cards")){s.casing.setValue("Lowercase");primary.setValue(0xFFFF969D);secondary.setValue(0xFFA54E60);}
        else if(preset.equals("Purple Rail")){s.background.setValue("None");s.rail.setValue("Outer");s.separator.setValue("Dash");s.horizontal.setEnabled(true);s.suffixAccent.setEnabled(true);s.textGlow.setEnabled(true);primary.setValue(0xFF6730FF);secondary.setValue(0xFFCDC0ED);}
        else if(preset.equals("Rounded White")){s.suffix.setValue("None");s.radius.setValue(3d);s.color.setValue("Static");primary.setValue(0xFFFFFFFF);base.setValue(0xEE16171C);}
        else if(preset.equals("Green Fade")){s.font.setValue("Smooth Bold");s.spaces.setEnabled(false);s.background.setValue("None");s.rail.setValue("Outer");s.railWidth.setValue(2d);s.fade.setValue(.75);s.color.setValue("Gradient");primary.setValue(0xFF26FF69);secondary.setValue(0xFF006B3E);}
        else if(preset.equals("Pixel Outline")){s.font.setValue("Minecraft");s.spaces.setEnabled(false);s.rowHeight.setValue(10d);outline.setEnabled(true);s.rail.setValue("Outer");s.glow.setEnabled(true);primary.setValue(0xFFFF85D5);secondary.setValue(0xFF67D8F2);}
        else if(preset.equals("Dark Teal")){s.scale.setValue(.8);s.fade.setValue(.7);primary.setValue(0xFF008A96);secondary.setValue(0xFF00404C);base.setValue(0x8C121B20);}
        s.preset.setValue("Custom");
        return true;
    }
}
