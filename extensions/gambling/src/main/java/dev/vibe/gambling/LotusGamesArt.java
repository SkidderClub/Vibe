package dev.vibe.gambling;

import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.HudPrimitives;
import dev.vibe.fabric.screen.LegacyMenuFont;
import dev.vibe.game.slots.LotusTables;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class LotusGamesArt {
    private static final int PAPER=0xfffff1de, GOLD=0xffffce7b;
    private static final int[] FISH={0xffff785e,0xff51e8bb,0xffeeeaff,0xffffc34f};
    private LotusGamesArt() { }

    static void dice(GuiGraphicsExtractor g,int x,int y,int right,LotusTables.Result roll,long elapsed) {
        Glass.round(g,x,y,right-x,157,24,0xff411a39);
        Glass.roundOutline(g,x+5,y+5,right-x-10,147,20,1,GOLD);
        int cx=(x+right)/2;
        double t=roll==null ? 1 : CasinoMotion.easeOut(elapsed,1550);
        for (int i=0;i<2;i++) {
            int side=i==0?-1:1;
            int value=roll==null ? i+3 : i==0?roll.first():roll.second();
            int lift=(int)(Math.abs(Math.sin(t*4*Math.PI))*(1-t)*48);
            g.pose().pushMatrix().translate(cx+side*(float)(44+(1-t)*95),y+68);
            Glass.round(g,-27,22,56,13,6,0x69000000);
            g.pose().translate(0,-lift).rotate((float)(side*4*Math.PI*(1-t)));
            Glass.round(g,-26,-21,52,52,8,0xffc99780);
            Glass.round(g,-26,-26,52,52,8,PAPER);
            int face=t<.997 ? 1+(int)((t*32+i*3)%6) : value;
            for (int dot=0;dot<9;dot++) {
                boolean pip=switch (dot) {
                    case 4 -> face%2==1;
                    case 0,8 -> face>=2;
                    case 2,6 -> face>=4;
                    case 3,5 -> face==6;
                    default -> false;
                };
                if (pip) Glass.round(g,(dot%3-1)*15-4,(dot/3-1)*15-4,9,9,4,face==1?0xffbe2156:0xff29162c);
            }
            g.pose().popMatrix();
        }
        String text=roll==null?"Lucky Seven":t<1?"Rolling...":"Total   "+(roll.first()+roll.second());
        LegacyMenuFont.TITLE.centered(g,text,x,y+111,right-x,26,GOLD);
    }

    static void derby(GuiGraphicsExtractor g,int x,int y,int right,LotusTables.Result roll,long elapsed) {
        Glass.round(g,x,y,right-x,157,11,0xff092437);
        double t=roll==null?0:Math.clamp((double)elapsed/3700,0,1);
        for(int i=0;i<4;i++) {
            int cy=y+23+i*37;
            if (i>0) g.fill(x+8,cy-19,right-8,cy-18,0xff2e5360);
            LegacyMenuFont.SERVER.aligned(g,LotusTables.Table.RACE.options.get(i),x+10,cy,FISH[i]);
            double finish=roll==null?0:1-.065*Math.floorMod(i-roll.winner(),4);
            // The finish order never changes after crossing the line.
            double progress=t*finish + .039*Math.sin(10*t+2*i)*Math.sin(t*Math.PI);
            float px=x+85+(float)(progress*(right-x-134));
            for (int j=0;j<6;j++) {
                int ripple=(int)(x+64+(right-x-108)*((j*.174+.27*i+2-t*1.14)%1));
                g.fill(ripple,cy-11+j%2*21,ripple+9,cy-10+j%2*21,0xff296279);
            }
            g.pose().pushMatrix().translate(px,cy).rotate((float)(.11*Math.sin(t*43+i)));
            int color=FISH[i];
            Glass.round(g,-14,-7,30,14,7,color);
            Glass.round(g,-7,-7,7,14,3,0xffffedd5);
            Glass.round(g,2,-6,5,12,2,0xffea6555);
            Glass.round(g,9,-4,3,3,1,0xff161735);
            g.pose().translate(-12,0).rotate((float)(.43*Math.sin(t*61+i)));
            HudPrimitives.line(g,0,0,-10,-6,5,color);
            HudPrimitives.line(g,0,0,-10,6,5,color);
            g.pose().popMatrix();
        }
        for (int i=0;i<26;i++) {
            int l=right-35+(i%2)*5;
            g.fill(l,y+13+5*i,l+5,y+18+5*i,PAPER);
        }
    }
}
