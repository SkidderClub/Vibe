package dev.vibe.gambling;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.vibe.gambling.CasinoFloor.Camera;
import dev.vibe.gambling.CasinoFloor.Game;
import dev.vibe.gambling.CasinoFloor.Station;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.joml.Matrix4fStack;

/** Independent perspective scene with its own colour and depth targets. No in-world entities. */
public final class CasinoRenderer extends PictureInPictureRenderer<CasinoRenderer.View> {
    private final Projection lens = new Projection();
    private final ProjectionMatrixBuffer buffer = new ProjectionMatrixBuffer("Vibe Royal");
    private View lastFrame;
    private CasinoRenderer() { }

    public static void register() { PictureInPictureRendererRegistry.register(context -> new CasinoRenderer()); }

    record View(Camera camera, float time, int x0, int y0, int x1, int y1,
                ScreenRectangle scissorArea, ScreenRectangle bounds) implements PictureInPictureRenderState {
        @Override public float scale() { return 1; }
    }

    static void draw(GuiGraphicsExtractor graphics, Camera camera, float time, int width, int height) {
        var clip = graphics.scissorStack.peek();
        CasinoArt.texture();
        graphics.guiRenderState.addPicturesInPictureState(new View(camera,time,0,0,width,height,clip,
                PictureInPictureRenderState.getBounds(0,0,width,height,clip)));
        graphics.nextStratum();
    }

    @Override public Class<View> getRenderStateClass() { return View.class; }
    @Override protected boolean textureIsReadyToBlit(View view) { return view.equals(lastFrame); }
    @Override protected String getTextureLabel() { return "Vibe Royal casino"; }

    @Override protected void renderToTexture(View view, PoseStack pose, SubmitNodeCollector out) {
        lastFrame = view;
        Camera c = view.camera;
        lens.setupPerspective(.045f, 145, c.fov(), view.x1, view.y1);
        RenderSystem.setProjectionMatrix(buffer.getBuffer(lens), ProjectionType.PERSPECTIVE);
        // The opaque beam pass gives emissive textured quads with depth writes, independent of world lighting.
        out.submitCustomGeometry(new PoseStack(), RenderTypes.beaconBeam(CasinoArt.texture(), false),
                (matrix, vertices) -> new Room(vertices, c, view.time).draw());
        out.submitCustomGeometry(new PoseStack(), RenderTypes.debugQuads(),
                (matrix, vertices) -> new Room(vertices, c, view.time).lighting());
    }

    @Override public void close() {
        buffer.close();
        super.close();
    }

    static class Room {
        static final int GOLD = 0xfff0b357, LIGHT = 0xffffe39b, WOOD = 0xff552338, DARK = 0xff201324;
        static final float PI = (float)Math.PI, TAU = 2*PI;
        final Matrix4fStack m = new Matrix4fStack(12);
        final VertexConsumer out;
        final Camera camera;
        final float time;

        Room(VertexConsumer out, Camera camera, float time) {
            this.out = out;
            this.time = time;
            this.camera = camera;
            m.rotateX(-camera.pitch()).rotateY(camera.yaw()).translate(-camera.x(), -camera.y(), -camera.z());
        }

        void draw() {
            LotusHotel hotel = new LotusHotel(out,camera,time);
            hotel.drawHotel();
            if (camera.y()>CasinoFloor.SKY_FLOOR || camera.z()>21) return;
            for (int i = -5; i < 5; i++) for (int j = -5; j < 5; j++) {
                m.pushMatrix().translate(i*2+1, 0, j*2+1).rotateX(-PI/2);
                tile(0,0,0,2,2,0,CasinoArt.CARPET,256,256, -1);
                m.popMatrix();
            }
            box(0,6.1f,0,20,.2f,20,0xff191326);
            for (int i = 1; i < 4; i+=2) {
                m.pushMatrix().rotateY(i*PI/2);
                wall();
                m.popMatrix();
            }
            for (int i : new int[]{-1,1}) {
                box(i*1.43f,.004f,0,.045f,.004f,20,GOLD);
                box(i*1.29f,.004f,0,.018f,.004f,20,GOLD);
                box(i*5,5.94f,0,.22f,.13f,20,GOLD);
                for (int j = -1; j <= 1; j++) {
                    m.pushMatrix().translate(i*9.9f,0,j*5).rotateY(-i*PI/2);
                    for (int k = -1; k <= 1; k++) cabinet(k*.93f,0xffca4e73,j+k);
                    m.popMatrix();
                }
            }
            for (int i = -1; i <= 1; i++) {
                box(0,5.87f,5*i,20,.16f,.21f,WOOD);
                chandelier(5*i);
            }
            for (Station s : CasinoFloor.STATIONS) {
                if (Math.abs(s.z()-camera.z())>26) continue;
                m.pushMatrix().translate(s.x(),0,s.z()).rotateY(s.turn());
                if (s.cabinet()) {
                    for (int i = -1; i <= 1; i++) cabinet(i*.91f,s.accent(),s.game().ordinal()+i);
                    stool(0,1.14f);
                } else table(s);
                int n = s.game().ordinal();
                float signHeight = s.cabinet() ? 2.61f : 2.5f;
                box(0,signHeight,-.31f,2.52f,.56f,.15f,GOLD);
                float height = s.z()<-10?9:6;
                for (int side : new int[]{-1,1}) box(side*.95f,(height+2.7f)/2,-.31f,.022f,height-2.7f,.022f,GOLD);
                tile(0,signHeight,-.228f,2.46f,.515f,n%3*320,CasinoArt.GAMES+n/3*72,320,68,-1);
                m.popMatrix();
                float angle = (float)Math.atan2(camera.x()-s.dealerX(),camera.z()-s.dealerZ());
                person(s.dealerX(),s.dealerZ(),angle,0,s.accent(),n,true);
            }
            guests(false);
        }

        void guests(boolean shadows) {
            for (int i=0; i<6; i++) {
                int side = i%2==0 ? -1 : 1;
                float phase = time*.21f + (i/2)*TAU/3+i%2;
                float speed = (float)Math.cos(phase), turn=(float)Math.sin(phase);
                float x=side*(7.04f+.99f*speed), z=7.65f*turn;
                if (Math.hypot(x-camera.x(),z-camera.z())<.59) continue;
                if (shadows) falloff(x,.008f,z,.56f,.48f,0xae0b0417,false);
                else person(x,z,(float)Math.atan2(-side*.99f*turn,7.65f*speed),
                        Math.abs(speed),i%3==0 ? 0xffb84a97 : i%3==1 ? 0xff4664b2 : 0xffee945b,i,false);
            }
        }

        void lighting() {
            new LotusHotel(out,camera,time).glow();
            if (camera.y()>CasinoFloor.SKY_FLOOR || camera.z()>21) return;
            for (Station s : CasinoFloor.STATIONS) {
                falloff(s.dealerX(),.008f,s.dealerZ(),.59f,.5f,0xbd100717,false);
                m.pushMatrix().translate(s.x(),0,s.z()).rotateY(s.turn());
                falloff(0,.01f,0,2.25f,1.52f,0xf0080013,false);
                if (s.cabinet()) {
                    falloff(0,.01f,1.14f,.58f,.52f,0xcc09000c,false);
                    falloff(0,2.19f,.46f,1.9f,.6f,0x45000000 | (s.accent()&0xffffff),true);
                } else for (int i=-1;i<=1;i+=2) falloff(i*.66f,.01f,1.21f,.55f,.5f,0xcc09000c,false);
                m.popMatrix();
            }
            guests(true);
            for (int i=-1;i<=1;i++) {
                falloff(0,.012f,5*i,3.8f,3.6f,0x2bf7b452,false);
                m.pushMatrix().translate(0,4.7f,5*i).rotateY(-camera.yaw()).rotateX(camera.pitch());
                falloff(0,0,1.04f,1.87f,1.48f,0x79ffcc71,true);
                m.popMatrix();
            }
        }

        void falloff(float x,float y,float z,float w,float h,int color,boolean vertical) {
            float px=x+w,py=y,pz=z;
            for (int i=1;i<=24;i++) {
                float a=i*TAU/24, d=h*(float)Math.sin(a);
                float nx=x+w*(float)Math.cos(a),ny=vertical?y+d:y,nz=vertical?z:z+d;
                out.addVertex(m,x,y,z).setColor(color);
                out.addVertex(m,px,py,pz).setColor(color&0xffffff);
                out.addVertex(m,nx,ny,nz).setColor(color&0xffffff);
                out.addVertex(m,x,y,z).setColor(color);
                px=nx; py=ny; pz=nz;
            }
        }

        void wall() {
            box(0,3,-10.1f,20,6,.2f,0xff392039);
            for (int j=-2; j<=2; j++) {
                float x = 4*j;
                tile(x,2.64f,-9.98f,3.88f,3.45f,0,CasinoArt.SKY,512,256,-1);
                box(x,2.64f,-9.95f,.055f,3.48f,.05f,GOLD);
                box(x,3.6f,-9.94f,3.92f,.045f,.05f,GOLD);
                x -= 2;
                box(x,3,-9.84f,.47f,6,.34f,WOOD);
                box(x,3,-9.64f,.19f,6,.08f,GOLD);
                box(x,3,-9.58f,.065f,5,.05f,LIGHT);
                for (int k=0;k<3;k++) {
                    box(x,.15f+.22f*k,-9.77f,.87f-.14f*k,.2f,.45f,GOLD);
                    box(x,5.84f-.22f*k,-9.77f,.87f-.14f*k,.2f,.45f,GOLD);
                }
            }
            for (float y : new float[]{.18f,.89f,4.4f,5.48f,5.76f})
                box(0,y,-9.7f,20,.082f,.4f,GOLD);
            tile(0,4.94f,-9.41f,6.25f,1,0,CasinoArt.SIGN,640,104,-1);
        }

        void chandelier(float z) {
            m.pushMatrix().translate(0,5.15f,z).rotateY(time*.08f);
            box(0,.27f,0,.09f,1, .09f,GOLD);
            for (int tier=0;tier<3;tier++) {
                float r=1.04f-tier*.305f;
                cylinder(0,-tier*.27f,0,r,.12f,24,GOLD);
                for (int j=0;j<20;j++) {
                    m.rotateY(TAU/20);
                    box(r,-tier*.27f-.124f,0,.088f,.32f+(j%2)*.11f,.088f,j%2==0 ? LIGHT : 0xfffffaf1);
                }
            }
            m.popMatrix();
        }

        void cabinet(float x, int accent, int seed) {
            m.pushMatrix().translate(x,0,0);
            box(0,.58f,0,.86f,1.16f,.93f,DARK);
            box(0,.57f,.476f,.71f,.7f,.04f,WOOD);
            box(0,.56f,.505f,.49f,.42f,.04f,DARK);
            box(0,.91f,.49f,.81f,.035f,.09f,GOLD);
            box(0,1.08f,.1f,.88f,.18f,1.06f,accent);
            box(0,1.62f,-.08f,.84f,1.03f,.64f,DARK);
            box(0,1.64f,.245f,.76f,.79f,.06f,GOLD);
            box(0,1.64f,.29f,.7f,.73f,.05f,0xff26133b);
            for (int i=0;i<3;i++) for (int j=0;j<3;j++) {
                int icon = Math.floorMod(seed+i*3+j+(int)(time*.65f+i*.21f),8);
                tile((i-1)*.224f,1.64f+(j-1)*.222f,.323f,.22f,.22f,512+icon%4*128,128+icon/4*128,128,128,-1);
            }
            box(0,2.23f,-.02f,.88f,.28f,.86f,accent);
            for (int i=-2;i<=2;i++) {
                box(i*.152f,2.23f,.426f,.07f,.07f,.045f,(i+(int)(time*3))%2==0 ? -1 : GOLD);
                box(i*.148f,1.194f,.46f,.101f,.045f,.125f,i==2 ? accent : LIGHT);
            }
            m.popMatrix();
        }

        void stool(float x, float z) {
            cylinder(x,.03f,z,.3f,.06f,12,DARK);
            cylinder(x,.34f,z,.06f,.62f,10,GOLD);
            cylinder(x,.62f,z,.32f,.09f,16,GOLD);
            cylinder(x,.72f,z,.33f,.14f,16,0xffa31b43);
        }

        void table(Station s) {
            m.pushMatrix().scale(1.48f,1,.91f);
            cylinder(0,.1f,0,.8f,.17f,16,WOOD);
            cylinder(0,.46f,0,.64f,.76f,16,DARK);
            cylinder(0,.77f,0,.94f,.065f,24,GOLD);
            cylinder(0,.89f,0,1,.2f,24,WOOD);
            cylinder(0,1,0,.924f,.04f,24,GOLD);
            cylinder(0,1.025f,0,.89f,.024f,24,0xff117464);
            m.popMatrix();
            for (int i=0;i<5;i++) {
                float x=(i-2)*.265f;
                box(x,1.05f,.26f,.173f,.017f,.255f,0xfff7f0dc);
                box(x,1.062f,.26f,.061f,.01f,.077f,i%2==0 ? 0xffd32254 : DARK);
                for (int k=0;k<=i%3+1;k++) cylinder(.8f+(i%2)*.132f,1.057f+.042f*k,.3f-i*.13f,
                        .061f,.04f,8,k%2==0 ? s.accent() : LIGHT);
            }
            if (s.game()==Game.DICE) {
                for (int i=-1;i<=1;i+=2) {
                    m.pushMatrix().translate(i*.23f,1.18f,-.21f).rotateY(time*.78f*i);
                    box(0,0,0,.26f,.26f,.26f,0xfffb526b);
                    for (int j=-1;j<=1;j++) box(j*.072f,.135f,j*.072f,.038f,.01f,.038f,-1);
                    m.popMatrix();
                }
            }
            if (s.game()==Game.RACE) {
                box(0,1.07f,-.08f,1.4f,.04f,.78f,0xff215c9b);
                for (int i=0;i<4;i++) box(.55f*(float)Math.sin(time+i),1.108f,-.36f+i*.17f,.17f,.04f,.08f,i%2==0?GOLD:-1);
            }
            if (s.game()==Game.ROULETTE) {
                m.pushMatrix().translate(-.46f,1.04f,-.16f).rotateY(time*.7f);
                cylinder(0,.052f,0,.425f,.1f,36,GOLD);
                cylinder(0,.11f,0,.39f,.04f,36,DARK);
                for(int i=0;i<18;i++) {
                    m.rotateY(TAU/18);
                    box(0,.14f,.326f,.053f,.02f,.11f,0xffec2642);
                }
                cylinder(0,.16f,0,.12f,.14f,12,GOLD);
                box(.325f,.166f,0,.063f,.063f,.063f,-1);
                m.popMatrix();
            }
            stool(-.66f,1.21f); stool(.66f,1.21f);
        }

        void person(float x, float z, float facing, float walk, int vest, int id, boolean dealer) {
            int skin = switch (id%3) { case 0 -> 0xffffc5a2; case 1 -> 0xffb8714d; default -> 0xffd79164; };
            int hair = switch (id%4) { case 0 -> 0xff922a38; case 1 -> 0xff25182b; case 2 -> 0xff512032; default -> 0xffe6aa50; };
            float step = walk*.53f*(float)Math.sin(time*5.7f+id);
            float idle = (float)Math.sin(time*2.35f+id);
            m.pushMatrix().translate(x,.01f+Math.abs(step)*.07f,z).rotateY(facing);
            for (int side : new int[]{-1,1}) {
                m.pushMatrix().translate(.125f*side,.765f,0).rotateX(step*side);
                box(0,-.35f,0,.224f,.7f,.255f,0xff292239);
                box(0,-.699f,.03f,.23f,.128f,.34f,DARK);
                m.popMatrix();
            }
            m.translate(0,.012f*idle,0);
            box(0,1.055f,0,.5f,.66f,.31f,vest);
            box(0,.76f,0,.515f,.072f,.32f,DARK);
            if (dealer) {
                box(0,1.3f,.164f,.21f,.164f,.015f,-1);
                box(0,1.32f,.187f,.149f,.066f,.034f,DARK);
                for (int j=0;j<3;j++) box(0,1.14f-j*.116f,.179f,.032f,.037f,.024f,GOLD);
            }
            for (int side : new int[]{-1,1}) {
                boolean gesture = dealer && side==1 && Math.hypot(camera.x()-x,camera.z()-z)<3.6;
                m.pushMatrix().translate(.337f*side,1.345f,0).rotateZ(side*(gesture ? 2.26f+.21f*idle : .083f))
                        .rotateX(-step*side-(dealer ? .34f+.12f*idle : .02f));
                box(0,-.209f,0,.18f,.46f,.235f,dealer ? 0xfffceadc : vest);
                box(0,-.527f,0,.173f,.18f,.23f,skin);
                box(0,-.412f,0,.185f,.048f,.245f,side==1 ? GOLD : DARK);
                m.popMatrix();
            }
            m.translate(0,1.66f,0).rotateY(.12f*idle).rotateX(.048f*idle);
            box(0,0,0,.532f,.536f,.492f,skin);
            box(0,.215f,0,.57f,.155f,.55f,hair);
            box(-.12f,.138f,.25f,.289f,.09f,.04f,hair);
            box(0,.018f,-.21f,.55f,.39f,.128f,hair);
            boolean blink = (time+id*.43f)%4.7f<.11f;
            for (int side : new int[]{-1,1}) {
                box(.255f*side,.06f,0,.06f,.247f,.458f,hair);
                box(.134f*side,.01f,.25f,.116f,blink?.015f:.075f,.013f,blink?hair:-1);
                if (!blink) box(.115f*side,.01f,.265f,.055f,.077f,.018f,DARK);
                box(.134f*side,.078f,.255f,.124f,.023f,.019f,hair);
            }
            box(0,-.137f,.25f,.119f,.032f,.018f,0xff873f44);
            m.popMatrix();
        }

        void vertex(float x, float y, float z, int color, float u, float v) {
            out.addVertex(m,x,y,z).setColor(color).setUv(u/CasinoArt.SIZE,v/CasinoArt.SIZE)
                    .setLight(0xf000f0).setNormal(0,1,0);
        }

        void point(float x, float y, float z, int color) { vertex(x,y,z,color,1000,1000); }

        void tile(float x, float y, float z, float w, float h, int u, int v, int width, int height, int color) {
            vertex(x-w/2,y-h/2,z,color,u+1,v+height-1);
            vertex(x+w/2,y-h/2,z,color,u+width-1,v+height-1);
            vertex(x+w/2,y+h/2,z,color,u+width-1,v+1);
            vertex(x-w/2,y+h/2,z,color,u+1,v+1);
        }

        static int shade(int c, float f) {
            return 0xff000000 | (int)((c>>16&255)*f)<<16 | (int)((c>>8&255)*f)<<8 | (int)((c&255)*f);
        }

        void box(float x, float y, float z, float w, float h, float d, int color) {
            float l=x-w/2, r=x+w/2, a=y-h/2, b=y+h/2, n=z+d/2, f=z-d/2;
            int side=shade(color,.74f), bottom=shade(color,.48f), front=shade(color,.9f);
            point(l,a,n,front); point(r,a,n,front); point(r,b,n,color); point(l,b,n,color);
            point(r,a,f,front); point(l,a,f,front); point(l,b,f,color); point(r,b,f,color);
            point(l,a,f,side); point(l,a,n,side); point(l,b,n,side); point(l,b,f,side);
            point(r,a,n,side); point(r,a,f,side); point(r,b,f,side); point(r,b,n,side);
            point(l,b,n,color); point(r,b,n,color); point(r,b,f,color); point(l,b,f,color);
            point(l,a,f,bottom); point(r,a,f,bottom); point(r,a,n,bottom); point(l,a,n,bottom);
        }

        void cylinder(float x, float y, float z, float radius, float height, int count, int color) {
            float a=y-height/2, b=y+height/2, px=x, pz=z+radius;
            int bottom=shade(color,.58f);
            for (int i=1;i<=count;i++) {
                float angle = TAU*i/count;
                float nx=x+radius*(float)Math.sin(angle), nz=z+radius*(float)Math.cos(angle);
                int side=shade(color,.79f+.19f*(float)Math.cos(angle+.62f));
                point(px,a,pz,side); point(nx,a,nz,side); point(nx,b,nz,side); point(px,b,pz,side);
                point(px,b,pz,color); point(nx,b,nz,color); point(x,b,z,color); point(x,b,z,color);
                point(nx,a,nz,bottom); point(px,a,pz,bottom); point(x,a,z,bottom); point(x,a,z,bottom);
                px=nx; pz=nz;
            }
        }
    }
}
