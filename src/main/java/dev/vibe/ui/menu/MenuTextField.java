package dev.vibe.ui.menu;

import net.minecraft.client.gui.*;

/** Keeps Minecraft's editing/clipboard/key handling, with the same measured type as the menus. */
public final class MenuTextField extends GuiTextField {
    private final int height;
    private final MenuFont font;
    private final boolean sharedBaseline;
    private int first,blink;
    private Integer paletteText,paletteAccent;
    private String placeholder = "";
    private int placeholderColor;
    public void palette(int text,int accent){paletteText=text;paletteAccent=accent;}
    public void placeholder(String text, int color){placeholder=text;placeholderColor=color;}
    public MenuTextField(int id,FontRenderer font,int x,int y,int width,int height){
        this(id,font,x,y,width,height,AccountScreenStyle.BODY_FONT,false);
    }
    public MenuTextField(int id,FontRenderer font,int x,int y,int width,int height,MenuFont face){
        this(id,font,x,y,width,height,face,true);
    }
    private MenuTextField(int id,FontRenderer nativeFont,int x,int y,int width,int height,MenuFont font,boolean sharedBaseline){
        super(id,nativeFont,x,y,width,height);this.height=height;this.font=font;this.sharedBaseline=sharedBaseline;
    }
    @Override public void updateCursorCounter(){super.updateCursorCounter();blink++;}
    @Override public void drawTextBox(){
        if(!getVisible())return;
        String text=getText();int cursor=getCursorPosition();first=Math.min(first,cursor);
        while(first<cursor&&font.width(text.substring(first,cursor))>getWidth()-3)first++;
        String visible=font.fit(text.substring(first),getWidth());if(visible.endsWith("…"))visible=visible.substring(0,visible.length()-1);
        int end=Math.min(text.length(),first+visible.length());
        int a=Math.max(first,Math.min(cursor,getSelectionEnd())),b=Math.min(end,Math.max(cursor,getSelectionEnd()));
        if(a<b){int left=xPosition+(int)font.width(text.substring(first,a)),right=xPosition+(int)Math.ceil(font.width(text.substring(first,b)));dev.vibe.ui.MenuRoundedRenderer.rect(left,yPosition,right-left,height,0,0x554D92DD);}
        boolean showPlaceholder=text.isEmpty()&&!isFocused();
        String content=showPlaceholder?placeholder:visible;
        int color=showPlaceholder?placeholderColor:paletteText==null?AccountScreenStyle.TEXT:paletteText;
        if(sharedBaseline)font.drawLine(content,xPosition,yPosition+height*.5F,color);
        else font.drawOnLine(content,xPosition,yPosition,height,color);
        if(isFocused()&&(blink/6)%2==0){int caret=xPosition+Math.round(font.width(text.substring(first,cursor)));Gui.drawRect(caret,yPosition+1,caret+1,yPosition+height-1,paletteAccent==null?AccountScreenStyle.ACCENT:paletteAccent);}
    }
    @Override public void mouseClicked(int x,int y,int button){
        boolean inside=x>=xPosition&&x<xPosition+getWidth()&&y>=yPosition&&y<yPosition+height;setFocused(inside);
        if(!inside||button!=0)return;
        String text=getText();int position=Math.min(first,text.length());
        while(position<text.length()){
            float before=font.width(text.substring(first,position)),after=font.width(text.substring(first,position+1));
            if(x-xPosition<(before+after)*.5F)break;position++;
        }
        setCursorPosition(position);blink=0;
    }
}
