package dev.vibe.gambling;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.vibe.gambling.CasinoFloor.Camera;
import static dev.vibe.gambling.CasinoFloor.*;

/** Ground floor, glass atrium and rooftop share a single skyline and exterior garden. */
final class LotusHotel extends CasinoRenderer.Room {
    private static final int ROSE=0xffff559c, BLUSH=0xffffaad1, IRIS=0xff794dd0, NIGHT=0xff14132b;
    private static final int AQUA=0xff62efe1, JADE=0xff146361, TEAL=0xff0a3b4e, STONE=0xff847392;
    // Keep the skyline behind even the far end of the hotel when viewed
    // from the park boundary, within the renderer's 145-block far plane.
    private static final float SKY_SCALE=1.34f;
    private final boolean roof;

    LotusHotel(VertexConsumer out,Camera eye,float time) {
        super(out,eye,time);
        roof=eye.y()>SKY_FLOOR;
    }

    void drawHotel() {
        sky();
        if (roof || camera.z()>9 || lookingOutside()) {
            park();
            if (!roof) facade();
        }
        if (roof) {
            penthouse();
            return;
        }
        gate(10,4,1,6);
        gate(-10,0,4,6);
        // The detailed casino is culled beyond the plaza. Keep its shell
        // visible through the front door all the way across the pond.
        if (camera.z()>21) {
            box(0,-.08f,0,20,.16f,20,0xff721b46);
            box(0,6.1f,0,20,.2f,20,NIGHT);
            for (int side : new int[]{-1,1}) {
                box(side*10,3,0,.2f,6,20,NIGHT);
                box(side*1.43f,.004f,0,.045f,.004f,20,GOLD);
            }
        }
        if (camera.z()<7 || lookingIn()) atrium();
    }

    // Both openings are on the centre aisle. Skip the other side of a doorway
    // only when it is entirely behind the view plane.
    private boolean lookingOutside() {
        return (10-camera.z())*Math.cos(camera.yaw()) < 4+(Math.abs(camera.x())+3)*Math.abs(Math.sin(camera.yaw()));
    }

    private boolean lookingIn() {
        return -(10+camera.z())*Math.cos(camera.yaw()) < 4+(Math.abs(camera.x())+3)*Math.abs(Math.sin(camera.yaw()));
    }

    private void sky() {
        m.pushMatrix().translate(camera.x(),0,camera.z()).scale(SKY_SCALE);
        for (int i=0;i<8;i++) {
            tile(0,6,-65,54,37,0,CasinoArt.SKY,512,256,-1);
            tile(0,49.5f,-65,54,50,256,128,256,256,-1);
            m.rotateY(PI/4);
        }
        box(0,74.55f,0,140,.19f,140,0xff111347);
        m.pushMatrix().translate(-25,22,-58).rotateX(PI/2);
        cylinder(0,0,0,3.54f,.25f,40,0xfff9e3cb);
        m.popMatrix();
        box(0,-2.5f,0,140,.1f,140,0xff171934);
        m.popMatrix();
    }

    private void label(float x,float y,float z,float w,int id) {
        tile(x,y,z,w,w*.25f,512+id%2*256,CasinoArt.SKY+id/2*64,256,64,-1);
    }

    private void gate(float z,int front,int back,float height) {
        m.pushMatrix().translate(0,0,z);
        for (int side : new int[]{-1,1}) {
            box(6.4f*side,height/2,0,7.2f,height,.5f,NIGHT);
            for (float j : new float[]{2.85f,3.46f,8.94f,9.43f}) {
                box(j*side,height/2,0,.19f,height,.68f,GOLD);
                box(j*side,height/2,0,.06f,height,.75f,ROSE);
            }
            box(6.2f*side,2.25f,0,4.92f,3.9f,.53f,0xff462046);
            for (float j : new float[]{.4f,4.1f,5.62f}) box(6.35f*side,j,0,7.1f,.073f,.61f,GOLD);
        }
        box(0,5,0,5.64f,2,.56f,0xff291c41);
        box(0,4,0,5.7f,.092f,.68f,GOLD);
        box(0,5.67f,0,5.7f,.08f,.68f,ROSE);
        for (int i=0;i<2;i++) {
            label(0,4.8f,.31f,4.7f,i==0?front:back);
            blossom(-6.2f,2.12f,.4f,1.35f,true);
            blossom(6.2f,2.12f,.4f,1.35f,true);
            m.rotateY(PI);
        }
        m.popMatrix();
    }

    private void atrium() {
        box(0,-.08f,-20,20,.16f,20,0xff23163c);
        box(0,9.11f,-20,20,.22f,20,0xff17172d);
        box(0,4.53f,-30,20,9.08f,.3f,0xff30204a);
        box(0,7.56f,-10,20,3.1f,.2f,0xff201932);
        for (int i=-4;i<=4;i++) {
            box(i*2,.002f,-20,.026f,.003f,20,0xff543e74);
            box(0,.002f,-20+i*2,20,.003f,.026f,0xff543e74);
        }
        box(0,.006f,-20,4,.008f,20,0xff771747);
        for (int side : new int[]{-1,1}) {
            box(side*1.86f,.014f,-20,.064f,.008f,20,GOLD);
            m.pushMatrix().translate(side*10,0,-20).rotateY(-side*PI/2);
            tile(0,4.5f,0,20,9,0,CasinoArt.SKY,512,256,-1);
            for (int j=-2;j<=2;j++) {
                box(j*4,4.5f,.14f,.62f,9,.55f,NIGHT);
                box(j*4,4.5f,.44f,.14f,9,.08f,IRIS);
                box(j*4,4.5f,.5f,.046f,9,.07f,BLUSH);
            }
            for (float y : new float[]{.4f,5.5f,8.6f}) box(0,y,.3f,20,.13f,.61f,GOLD);
            m.popMatrix();
            box(side*2.15f,8.94f,-20,.09f,.12f,20,ROSE);
            box(side*2.42f,8.94f,-20,.08f,.12f,20,GOLD);
            blossom(side*5.49f,4.65f,-29.65f,2.75f,true);
        }
        elevator(-29.73f,2);
        tile(0,6.35f,-29.65f,7,1.92f,640,CasinoArt.SIGN,380,104,-1);
        box(5.1f,.5f,-21.65f,5.1f,1,.97f,WOOD);
        for (float y:new float[]{.08f,.83f}) box(5.1f,y,-21.65f,5.19f,.065f,1.02f,GOLD);
        box(5.1f,1.04f,-21.65f,5.32f,.14f,1.13f,0xffb198b6);
        label(5.1f,.44f,-21.14f,2.36f,3);
        person(5.1f,-22.67f,0,0,IRIS,3,true);
        box(6.72f,1.42f,-21.62f,.98f,.54f,.12f,DARK);
        cylinder(3.54f,1.18f,-21.58f,.18f,.15f,12,GOLD);
        for (int j=0;j<2;j++) {
            float depth=-15.5f-9*j;
            m.pushMatrix().translate(0,3.12f,depth);
            chandelier(0);
            m.popMatrix();
            m.pushMatrix().translate(0,6.44f,depth).rotateY(time*.13f);
            blossom(0,0,0,2.4f,false);
            m.popMatrix();
        }
        for (int j=0;j<2;j++)
            person(j==0?7.7f:-7.7f,-18.95f+.75f*(float)Math.sin(time*.7f+j),j+1,.32f,j==0?ROSE:AQUA,j,false);
    }

    private void elevator(float z,int sign) {
        box(0,1.86f,z,3.72f,3.72f,.24f,GOLD);
        box(0,1.76f,z+.14f,3.42f,3.5f,.12f,DARK);
        for (int side : new int[]{-1,1}) {
            box(.81f*side,1.7f,z+.23f,1.56f,3.4f,.12f,0xff5d5478);
            box(1.46f*side,1.7f,z+.31f,.04f,3.4f,.04f,LIGHT);
        }
        label(0,3.16f,z+.34f,2.53f,sign);
        box(2.07f,1.44f,z,.27f,.52f,.27f,IRIS);
        box(2.07f,1.46f,z+.16f,.12f,.11f,.07f,AQUA);
    }

    private void facade() {
        for (int side : new int[]{-1,1}) {
            box(side*14.1f,8.15f,-8,8.2f,16.3f,36,0xff302044);
            box(side*10.08f,9.1f,10.22f,.45f,18.3f,.54f,0xff612c58);
            box(side*9.96f,9,10.52f,.12f,18,.09f,ROSE);
            box(side*17.73f,8.24f,10.18f,.16f,16.48f,.44f,GOLD);
            for (int j=0;j<2;j++) {
                float x=side*(11.92f+3.32f*j);
                for (int i=0;i<5;i++) window(x,1.77f+i*3.1f,10.05f,j+5*i+side);
            }
        }
        box(0,12,0,20,12,20,0xff221b39);
        for (int i=-3;i<=3;i++) {
            for (int j=0;j<4;j++) window(i*2.69f,7.64f+2.9f*j,10.05f,i+j*5);
        }
        for (int j=0;j<5;j++) box(0,6.06f+2.91f*j,10.1f,19.81f,.11f,.32f,j%2==0?ROSE:GOLD);
        for (int i=0;i<3;i++) box(0,5.72f+i*.41f,11.38f,13.4f-i*.47f,.34f,3.94f-i*.36f,i==1?ROSE:WOOD);
        for (int i=-13;i<=13;i++) box(i*.49f,5.69f,13.39f,.136f,.138f,.12f,LIGHT);
        box(0,8.4f,11.53f,11.72f,3.36f,.59f,GOLD);
        tile(0,8.4f,11.88f,11.45f,3.12f,640,CasinoArt.SIGN,380,104,-1);
        box(0,13.56f,10.36f,8.3f,7.43f,.58f,NIGHT);
        blossom(0,13.26f,10.97f,3.62f,true);
        for(int i=0;i<3;i++) box(0,18.05f+i*.21f,10.04f,20.78f-.31f*i,.18f,.86f,i==1?BLUSH:GOLD);
    }

    private void window(float x,float y,float z,int seed) {
        box(x,y,z,2.1f,1.92f,.1f,0xff663764);
        box(x,y,z+.065f,1.94f,1.74f,.06f,switch(Math.floorMod(seed*17,5)) {
            case 0 -> 0xffffce82; case 1 -> 0xffc072a1; case 2 -> 0xff9365bc; default -> 0xff2e315c;
        });
        box(x,y,z+.115f,.093f,1.79f,.06f,NIGHT);
        box(x,y-.8f,z+.21f,2.23f,.16f,.41f,GOLD);
    }

    private void penthouse() {
        m.pushMatrix().translate(0,SKY_FLOOR,0);
        box(0,-.11f,-3,20,.22f,26,0xff443250);
        box(0,2.66f,-16,20,5.32f,.3f,0xff362346);
        box(0,5.34f,-8,20,.22f,16,0xff372350);
        box(0,.009f,-8,3.52f,.018f,16,0xff7c2554);
        box(5,.009f,-9.6f,6.6f,.018f,7,0xff493270);
        for(int i=0;i<5;i++) {
            box(0,5.18f,-1-i*3.5f,19.5f,.09f,.14f,0xffd68584);
            box(0,5.12f,-1-i*3.5f,19.5f,.04f,.04f,BLUSH);
        }
        tile(5.58f,2.77f,-15.71f,6.4f,3.68f,0,CasinoArt.SKY,512,256,-1);
        for (int side:new int[]{-1,1}) {
            box(1.59f*side,.02f,-8,.042f,.01f,16,GOLD);
            box(2.28f*side,2.62f,-15.54f,.15f,5.22f,.13f,GOLD);
            box(9.14f*side,2.62f,-15.54f,.15f,5.22f,.13f,GOLD);
            box(2.76f*side,2.59f,-15.49f,.31f,1.08f,.36f,LIGHT);
            box(2.75f*side,2.59f,-15.5f,.4f,.12f,.4f,GOLD);
            for(int j=0;j<3;j++) {
                m.pushMatrix().translate(9.47f*side,2.9f,-3.22f-4.9f*j).rotateY(-side*PI/2);
                tile(0,0,0,4.2f,3.7f,0,CasinoArt.SKY,512,256,-1);
                box(0,0,.03f,.06f,3.74f,.06f,GOLD);
                box(0,-1.89f,.02f,4.38f,.085f,.14f,GOLD);
                m.popMatrix();
            }
            box(6*side,2.67f,0,7.9f,5.34f,.3f,NIGHT);
            box(6*side,2.65f,.2f,7.5f,4.82f,.19f,0xff493562);
            box(6*side,2.65f,-.2f,7.5f,4.82f,.19f,0xff493562);
            box(9.71f*side,2.64f,-8,.42f,5.28f,16,NIGHT);
            tile(6*side,2.65f,.31f,6.9f,4.22f,0,CasinoArt.SKY,512,256,-1);
            m.pushMatrix().translate(6*side,2.65f,-.31f).rotateY(PI);
            tile(0,0,0,6.9f,4.22f,0,CasinoArt.SKY,512,256,-1);
            m.popMatrix();
            box(9.63f*side,.61f,5,.22f,1.22f,10,GOLD);
            for(int j=0;j<9;j++) box(side*(.4f+j*1.14f),.65f,9.59f,.085f,1.3f,.085f,IRIS);
            sofa(side*5,3.23f);
        }
        box(0,1.32f,9.59f,19.5f,.105f,.15f,LIGHT);
        box(0,4.52f,0,4.25f,1.7f,.44f,NIGHT);
        m.pushMatrix().rotateY(PI);
        label(0,4.3f,.28f,3.5f,7);
        m.popMatrix();
        elevator(-15.76f,5);
        box(-5,1.24f,-14.5f,4.84f,2.48f,.22f,WOOD);
        box(-5,.39f,-12.1f,4.55f,.78f,4.82f,GOLD);
        box(-5,.87f,-12.1f,4.6f,.29f,4.81f,0xffffefdc);
        box(-5,1.08f,-11.41f,4.68f,.18f,3.32f,IRIS);
        for (int i=-1;i<=1;i+=2) box(-5+i,1.16f,-13.74f,1.72f,.29f,.95f,0xfffff8e6);
        blossom(-5,3.75f,-15.58f,1.32f,true);
        sofa(5,-11.3f);
        cylinder(5,.41f,-8.5f,1.07f,.82f,24,GOLD);
        cylinder(5,.86f,-8.5f,1.11f,.1f,24,NIGHT);
        blossom(5,.99f,-8.5f,.52f,false);
        m.pushMatrix().translate(0,-.8f,0);
        chandelier(-10);
        m.popMatrix();
        m.popMatrix();
    }

    private void sofa(float x,float z) {
        box(x,.39f,z,4.25f,.76f,1.34f,0xff923567);
        box(x,1,z-.53f,4.26f,.96f,.32f,0xffac477e);
        for(int i=-1;i<=1;i+=2) {
            box(x+i*1.98f,.85f,z,.34f,.64f,1.39f,GOLD);
            box(x+i*1.17f,1.08f,z-.19f,.79f,.62f,.36f,BLUSH);
        }
    }

    private void park() {
        box(0,-.17f,30,50,.29f,40,0xff154451);
        box(0,-.042f,30,8,.077f,40,STONE);
        box(0,-.026f,18,42,.066f,4,0xff635e87);
        box(0,-.026f,40,42,.066f,4,0xff635e87);
        for (int i=0;i<20;i++) box(0,.01f,10.5f+i*2,8,.008f,.053f,0xffc7a6bb);
        box(0,.51f,49.94f,50,1,1,JADE);
        for (int side : new int[]{-1,1}) {
            box(side*24.16f,.56f,30,1,1.14f,40,JADE);
            box(side*16,-.024f,30,3.8f,.05f,24,0xff71658b);
            box(side*3.86f,.017f,30,.09f,.012f,40,GOLD);
            for (Point t:TREES) tree(t.x()*side,t.z());
            for (int i=0;i<5;i++) lantern(side*6,14+i*8);
            for (int i=0;i<2;i++) {
                float z=24+i*16;
                box(side*14,.58f,z,3.53f,.18f,1,WOOD);
                box(side*14,1,z-.44f,3.58f,.78f,.15f,WOOD);
                for (int j=-1;j<=1;j+=2) box(side*14+j*1.35f,.26f,z,.18f,.54f,.69f,GOLD);
            }
            box(13*side,1.12f,12,.16f,2.24f,.16f,GOLD);
            label(13*side,2.13f,12.1f,3.21f,6);
        }
        cylinder(0,.035f,29,8.43f,.16f,64,0xff5e5479);
        cylinder(0,.118f,29,8.02f,.04f,64,0xff11758b);
        for (int j=0;j<20;j++) {
            float a=j*2.39f, r=4.4f+j%4;
            float x=r*(float)Math.sin(a), z=29+r*(float)Math.cos(a);
            if (Math.abs(x)<2.57f) continue;
            cylinder(x,.159f,z,.51f,.034f,10,JADE);
            blossom(x,.231f,z,.38f,false);
        }
        for (int j=0;j<13;j++) {
            float a=time*(.24f+j%3*.086f)+j*2.42f, r=2.35f+j%6*.89f;
            m.pushMatrix().translate(r*(float)Math.sin(a),.158f,29+r*(float)Math.cos(a)).rotateY(a);
            box(0,0,0,.57f,.033f,.18f,j%2==0?0xffffa258:-1);
            box(.12f,.021f,0,.12f,.022f,.183f,0xffff5c40);
            box(-.32f,0,.044f*(float)Math.sin(time*8+j),.136f,.022f,.28f,LIGHT);
            m.popMatrix();
        }
        for (int i=0;i<40;i++) {
            float z=19.25f+i*.5f, h=bridge(z);
            box(0,h-.065f,z,3.91f,.156f,.49f,i%2==0?0xff963958:0xffae455a);
            for (int side:new int[]{-1,1}) {
                box(side*1.89f,h+.95f,z,.16f,.128f,.55f,ROSE);
                if (i%2==0) box(side*1.89f,h+.52f,z,.12f,1.13f,.12f,WOOD);
                if (i%6==0) box(side*1.89f,h+1.15f,z,.25f,.31f,.25f,LIGHT);
            }
        }
        for (int i=0;i<3;i++) {
            float angle=time*.31f+i*2.1f;
            person(i==1?16:-16,34+5*(float)Math.sin(angle),Math.cos(angle)>0?0:PI,
                    .64f,i==0?IRIS:ROSE,i,false);
        }
        for (int i=0;i<BLOSSOMS.size();i++) {
            Point p=BLOSSOMS.get(i);
            if ((camera.petals() & 1<<i)==0) {
                m.pushMatrix().translate(p.x(),1.24f+.14f*(float)Math.sin(time*2+i),p.z()).rotateY(time);
                blossom(0,0,0,.69f,false);
                m.popMatrix();
            }
        }
        if (Integer.bitCount(camera.petals())==BLOSSOMS.size()) {
            for (int i=0;i<26;i++) {
                float a=i*TAU/26;
                blossom(9.4f*(float)Math.sin(a),4.6f+.56f*(float)Math.sin(time*2+a*3),29+9.4f*(float)Math.cos(a),.72f,false);
            }
        }
        for (int i=0;i<62;i++) {
            float x=20*(float)Math.cos(i*13.53f)+.6f*(float)Math.sin(time+i);
            float y=9.7f-(time*.64f+i*3.756f)%9.5f;
            float z=29+17*(float)Math.sin(i*3.831f)+.5f*(float)Math.cos(i+time);
            box(x,y,z,.092f,.043f,.088f,i%2==0?BLUSH:LIGHT);
        }
    }

    private void lantern(float x,float z) {
        box(x,1.52f,z,.14f,3.04f,.14f,WOOD);
        box(x,2.93f,z,.58f,.77f,.58f,0xffffd09e);
        for (int i=0;i<3;i++) box(x,3.35f+i*.13f,z,.9f-.26f*i,.14f,.9f-.26f*i,NIGHT);
        box(x,2.56f,z,.7f,.13f,.7f,GOLD);
    }

    private void tree(float x,float z) {
        m.pushMatrix().translate(x,0,z).rotateY(z*1.4f);
        box(0,1.93f,0,.69f,3.86f,.69f,0xff48243f);
        for (int i=0;i<5;i++) {
            m.rotateY(TAU/5);
            m.pushMatrix().translate(.75f,3.66f,0).rotateZ(.69f);
            box(0,0,0,2.48f,.33f,.38f,0xff542442);
            m.popMatrix();
            box(1.62f,4.76f+(i%2)*.57f,0,2.72f,1.41f,2.46f,i%2==0?0xffba447d:0xffec6c9d);
            box(2.42f,4.12f+(i%2)*.48f,.26f,.89f,1.1f,.77f,0xffff95b8);
            box(1.67f,3.77f,0,.06f,1.11f,.06f,GOLD);
            box(1.67f,3.01f,0,.27f,.45f,.27f,LIGHT);
        }
        box(0,5.68f,0,3.8f,1.62f,3.74f,0xfff387bd);
        box(-.4f,6.6f,.2f,2.3f,.62f,2.41f,BLUSH);
        m.popMatrix();
    }

    private void blossom(float x,float y,float z,float r,boolean upright) {
        m.pushMatrix().translate(x,y,z).scale(r);
        if (upright) m.rotateX(PI/2);
        // Two tiers of faceted petals with a lit gold heart.
        for (int tier=0;tier<2;tier++) {
            for (int j=0;j<9;j++) {
                m.rotateY(TAU/9);
                float mid=tier==0?.58f:.79f, tip=tier==0?.39f:.68f;
                int edge=tier==0?ROSE:BLUSH;
                // Emit each folded half in both directions. Flowers are visible
                // from above on the pond and below the hanging chandeliers.
                for(int sign=-1;sign<=1;sign+=2) {
                    float a=sign*.29f;
                    point(a,.19f,.56f,edge); point(0,tip,1,0xffffeef7);
                    point(0,mid,.51f,BLUSH); point(0,0,0,IRIS);
                    point(a,.19f,.56f,edge); point(0,0,0,IRIS);
                    point(0,mid,.51f,BLUSH); point(0,tip,1,0xffffeef7);
                }
            }
            m.rotateY(PI/9).scale(.63f,1,.63f);
        }
        cylinder(0,.57f,0,.55f,.29f,9,LIGHT);
        m.popMatrix();
    }

    void glow() {
        if (camera.z()<-7 && !roof) {
            falloff(0,.024f,-15,6,6,0x55ff4ca4,false);
            falloff(0,.024f,-24,5,5,0x5531e5db,false);
        }
        if (!roof && camera.z()<=9 && !lookingOutside()) return;
        m.pushMatrix().translate(camera.x(),0,camera.z()).scale(SKY_SCALE).translate(-25,22,-57.4f);
        falloff(0,0,0,9,9,0x88ffc778,true);
        m.popMatrix();
        if (roof) {
            m.pushMatrix().translate(0,SKY_FLOOR,0);
            for (int side:new int[]{-1,1}) falloff(2.78f*side,2.6f,-15.17f,1.89f,1.89f,0x88ffb874,true);
            falloff(0,.034f,-10,5.33f,5.33f,0x55ffb562,false);
            m.popMatrix();
        }
        if (!roof) falloff(0,13.4f,13.2f,6.36f,6.36f,0x8bff3a8b,true);
        for(int side:new int[]{-1,1}) {
            for(int i=0;i<5;i++) {
                float z=14+8*i;
                falloff(side*6,.024f,z,3.82f,3.82f,0x78ffbc78,false);
                m.pushMatrix().translate(side*6,2.93f,z).rotateY(-camera.yaw());
                falloff(0,0,.39f,1.46f,1.46f,0x89ffab4a,true);
                m.popMatrix();
            }
            for (Point tree:TREES) falloff(side*tree.x(),.027f,tree.z(),4,3.2f,0xaf1c032b,false);
        }
        for (int i=0;i<BLOSSOMS.size();i++) {
            Point p=BLOSSOMS.get(i);
            if ((camera.petals() & 1<<i)==0) {
                falloff(p.x(),.025f,p.z(),1.87f,1.87f,0xeeff66bf,false);
                m.pushMatrix().translate(p.x(),1.5f,p.z()).rotateY(-camera.yaw());
                falloff(0,0,.41f,1.18f,1.3f,0xb4fd5faa,true);
                m.popMatrix();
            }
        }
    }
}
