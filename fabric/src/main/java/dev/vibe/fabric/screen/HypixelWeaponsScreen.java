package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.HypixelModule;
import dev.vibe.fabric.module.MurderWeapons;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import static dev.vibe.fabric.screen.SkeetToolPaint.*;

public final class HypixelWeaponsScreen extends Screen {
    private record Choice(String id,String label,ItemStack stack) {}
    private record Cell(Choice choice,int x,int y) {}
    private static final String[] FILTERS = {"Default skins", "Selected", "All items"};
    private final HypixelModule module;
    private final Screen parent;
    private final Set<String> selected = new LinkedHashSet<String>();
    private final Set<String> defaults = MurderWeapons.defaults();
    private final List<Choice> catalog = new ArrayList<Choice>();
    private final List<Cell> cells = new ArrayList<Cell>();
    private List<Choice> filtered;
    private String search="";
    private int left, top, right, bottom, searchY, tabsY, gridTop, gridBottom, footerY;
    private int columns, rows, cellWidth, scroll, filter;
    private boolean focused=true;


    public HypixelWeaponsScreen(HypixelModule module,Screen parent){
        super(Component.literal("Murder Mystery"));
        this.module=module;this.parent=parent;
        selected.addAll(MurderWeapons.parse(module.getMurderWeapons().getValue()));
    }

    @Override protected void init(){
        int windowWidth = Math.min(720, width - 24), windowHeight = Math.min(480, height - 24);
        left = (width - windowWidth) / 2; right = left + windowWidth;
        top = (height - windowHeight) / 2; bottom = top + windowHeight;
        searchY = top + (windowHeight < 320 ? 37 : 54);
        tabsY = searchY + 30; gridTop = tabsY + 30; footerY = bottom - 34; gridBottom = footerY - 23;
        columns = Math.max(3, (windowWidth - 40) / 62);
        cellWidth = (windowWidth - 36) / columns;
        rows = Math.max(1, (gridBottom - gridTop) / 52);
        catalog.clear();
        Map<String,Choice> byId=new TreeMap<>();
        for(var item:BuiltInRegistries.ITEM){
            var stack=item.getDefaultInstance();
            if(stack.isEmpty())continue;
            String id=MurderWeapons.itemId(stack);
            byId.put(id,new Choice(id,stack.getHoverName().getString(),stack));
        }
        for(String id:defaults)catalog.add(byId.getOrDefault(id,new Choice(id,id,null)));
        for(String id:selected)if(!byId.containsKey(id)&&!defaults.contains(id))catalog.add(new Choice(id,id,null));
        for(var choice:byId.values())if(!defaults.contains(choice.id))catalog.add(choice);
        filtered=null;
    }
    private List<Choice> matches(){
        if(filtered==null){
            String q=search.trim().toLowerCase(Locale.ROOT).replace('_',' ');
            filtered=catalog.stream().filter(c->filter==2||(filter==1?selected:defaults).contains(c.id))
                .filter(c->(c.label+" "+c.id).toLowerCase(Locale.ROOT).replace('_',' ').contains(q)).toList();
        }
        return filtered;
    }

    private void drawGrid(GuiGraphicsExtractor g,int mouseX,int mouseY){
        cells.clear(); List<Choice> matches = matches();
        int maxScroll = Math.max(0, (matches.size() + columns - 1) / columns - rows);
        scroll = Math.max(0, Math.min(maxScroll, scroll));
        if (matches.isEmpty()) { g.text(font,"No matching items", left + 21, gridTop + 17, MUTED); return; }
        for (int index = 0; index < columns * rows && scroll * columns + index < matches.size(); index++) {
            Choice choice = matches.get(scroll * columns + index);
            int x = left + 18 + index % columns * cellWidth, y = gridTop + index / columns * 52;
            boolean active = selected.contains(choice.id), hover = inside(mouseX, mouseY, x, y, x + cellWidth - 5, y + 47);
            SkeetToolPaint.row(g,x,y,cellWidth-5,47,active,hover);
            if (choice.stack != null) {
                g.item(choice.stack,x+(cellWidth-21)/2,y+7);
            } else g.text(font,"?", x + cellWidth / 2 - 4, y + 12, MUTED);
            String name = font.plainSubstrByWidth(choice.label, cellWidth - 13);
            g.text(font,name, x + (cellWidth - 5 - font.width(name)) / 2, y + 33, active ? TEXT : MUTED);
            if (active) g.fill(x + cellWidth - 13, y + 5, x + cellWidth - 9, y + 9, SkeetToolPaint.accent(.18F));
            cells.add(new Cell(choice, x, y));
        }
        if (maxScroll > 0) {
            int trackBottom = gridTop + rows * 52 - 5, trackHeight = trackBottom - gridTop;
            g.fill(right - 13, gridTop, right - 10, trackBottom, 0xff292a31);
            int thumb = Math.max(12, trackHeight * rows / (maxScroll + rows));
            int thumbY = gridTop + (trackHeight - thumb) * scroll / maxScroll;
            g.fill(right - 13, thumbY, right - 10, thumbY + thumb, SkeetToolPaint.accent(.18F));
        }
    }


    private boolean inside(int x,int y,int a,int b,int r,int d){return x>=a&&x<r&&y>=b&&y<d;}
    private void button(GuiGraphicsExtractor g,int x,int y,int w,int h,String s,boolean active){
        row(g,x,y,w,h,active,inside(g.mouseX(),g.mouseY(),x,y,x+w,y+h));
        g.centeredText(font,s,x+w/2,y+Glass.capTop(h),active?TEXT:MUTED);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        window(g,font,left,top,right-left,bottom-top,"Murder Mystery",selected.size()+" selected");
        if(searchY-top>40)g.text(font,"Choose the items that reveal a murderer",left+18,top+31,MUTED);
        row(g,left+17,searchY,right-left-34,24,focused,false);
        g.text(font,font.plainSubstrByWidth(search.isEmpty()&&!focused?"Search item names or IDs...":search+(focused?"_":""),right-left-69),left+25,searchY+8,TEXT);
        g.text(font,"x",right-31,searchY+8,MUTED);
        int x=left+18;
        for(int i=0;i<FILTERS.length;i++){
            int w=font.width(FILTERS[i])+18;
            button(g,x,tabsY,w,21,FILTERS[i],i==filter);
            x+=w+6;
        }
        drawGrid(g,g.mouseX(),g.mouseY());
        g.text(font,"Click to toggle  /  "+selected.size()+" selected",left+18,footerY-15,MUTED);
        button(g,left+18,footerY,110,22,"Restore defaults",false);
        button(g,right-150,footerY,62,22,"Cancel",false);
        button(g,right-80,footerY,62,22,"Apply",true);
        for(var cell:cells)if(inside(g.mouseX(),g.mouseY(),cell.x,cell.y,cell.x+cellWidth-5,cell.y+47)){
            g.setTooltipForNextFrame(font,Component.literal(cell.choice.label+" ("+cell.choice.id+")"),g.mouseX(),g.mouseY());
            break;
        }
    }
    @Override public void onClose(){minecraft.gui.setScreen(parent);}
    private void changed(){scroll=0;filtered=null;}
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice){
        if(!e.buttonInfo().isLeftMouse())return false;
        int x=(int)e.x(),y=(int)e.y();
        focused=inside(x,y,left+17,searchY,right-17,searchY+24);
        if(inside(x,y,right-42,searchY,right-17,searchY+24)){search="";changed();}
        if(inside(x,y,left+18,footerY,left+128,footerY+22)){selected.clear();selected.addAll(defaults);changed();}
        if(inside(x,y,right-150,footerY,right-88,footerY+22))onClose();
        if(inside(x,y,right-80,footerY,right-18,footerY+22)){
            module.getMurderWeapons().setValue(String.join(",",selected));VibeFabric.saveSettings();onClose();
        }
        int cx=left+18;
        for(int i=0;i<FILTERS.length;i++){
            int w=font.width(FILTERS[i])+18;
            if(inside(x,y,cx,tabsY,cx+w,tabsY+21)){filter=i;changed();return true;}
            cx+=w+6;
        }
        for(var cell:cells)if(inside(x,y,cell.x,cell.y,cell.x+cellWidth-5,cell.y+47)){
            if(!selected.remove(cell.choice.id))selected.add(cell.choice.id);
            filtered=null;break;
        }
        return true;
    }
    @Override public boolean charTyped(CharacterEvent e) {
        if(!focused||search.length()>=80||Character.isISOControl(e.codepoint()))return false;
        search+=Character.toString(e.codepoint());changed();return true;
    }
    @Override public boolean keyPressed(KeyEvent e){
        if(focused&&e.key()==InputConstants.KEY_BACKSPACE&&!search.isEmpty()){
            search=search.substring(0,search.offsetByCodePoints(search.length(),-1));changed();return true;
        }
        return super.keyPressed(e);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
        scroll-=Math.signum(dy);return true;
    }
}
