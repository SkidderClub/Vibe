package dev.vibe.ui.adjust;
import dev.vibe.ui.NeverLoseFont;
import java.awt.Font;
/** Adjust uses Tahoma throughout its compact controls and target HUD. */
public final class AdjustFonts {
    private static final Font REGULAR_FACE=load(false);
    private static final Font BOLD_FACE=load(true);
    private static final Font ICON_FACE=load("icons.ttf", new Font("Tahoma",Font.PLAIN,12));
    public static final NeverLoseFont LABEL=font(false,20);
    public static final NeverLoseFont TITLE=font(true,24);
    public static final NeverLoseFont SMALL=font(false,16);
    public static final NeverLoseFont HUD=font(false,12);
    public static final NeverLoseFont HUD_SMALL=font(false,10);
    public static Font face(boolean bold){return bold?BOLD_FACE:REGULAR_FACE;}
    public static Font icons(){return ICON_FACE;}
    private static NeverLoseFont font(boolean bold,int size){return new NeverLoseFont(face(bold).deriveFont((float)size));}
    private static Font load(boolean bold){
        return load(bold?"tahoma-bold.otf":"tahoma.ttf", new Font("Tahoma",bold?Font.BOLD:Font.PLAIN,12));
    }
    private static Font load(String file, Font fallback){
        try(java.io.InputStream in=AdjustFonts.class.getResourceAsStream("/assets/vibe/adjust/"+file)){
            if(in!=null)return Font.createFont(Font.TRUETYPE_FONT,in);
        }catch(java.io.IOException|java.awt.FontFormatException ignored){}
        return fallback;
    }
    private AdjustFonts(){}
}
