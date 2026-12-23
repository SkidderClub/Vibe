package dev.vibe.ambience;

import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Fixed-tick wandering with swept block collisions; rendering never queries the world. */
public final class FireflySwarm {
    public interface Space {
        boolean available(double x,double y,double z);
        List<VoxelShape> collisions(AABB bounds);
        default boolean loaded(AABB bounds){return true;}
        default boolean inView(double x, double y, double z) { return true; }
    }
    public static final int HISTORY=40;
    private final List<Fly> flies=new ArrayList<>();
    private final Random random=new Random(0x71F1E5);
    public List<Fly> flies(){return Collections.unmodifiableList(flies);}
    private double lastX, lastZ;
    private boolean centered;

    public void clear() {
        flies.clear();
        centered = false;
    }
    public void tick(double x,double y,double z,AmbienceSettings.Fireflies settings,Space space){
        int count = settings.count.getInt();
        double range = settings.radius.getDouble(), speed = .065 * settings.speed.getDouble();
        double dxCenter = centered ? x - lastX : 0, dzCenter = centered ? z - lastZ : 0;
        double travel = Math.hypot(dxCenter, dzCenter);
        if (travel > range * 2) flies.clear();
        double lead = travel == 0 || travel > range * 2 ? 0 : Math.min(range * .45, travel * 8) / travel;
        lastX = x;
        lastZ = z;
        centered = true;

        int residents = 0;
        Iterator<Fly> it = flies.iterator();
        while (it.hasNext()) {
            Fly fly = it.next();
            double dx = x - fly.x, dy = y + .8 - fly.y, dz = z - fly.z;
            double distance = Math.hypot(dx, dz);
            boolean inView = space.inView(fly.x, fly.y, fly.z);
            fly.unseen = inView ? 0 : fly.unseen + 1;
            if (distance > range * 2 || Math.abs(dy) > Math.max(12, range)
                    || fly.age >= fly.lifetime || fly.retiring > 12
                    || !space.available(fly.x, fly.y, fly.z) || !space.collisions(fly.box()).isEmpty()) {
                it.remove();
                continue;
            }
            if (fly.retiring == 0 && (distance > range * 1.12 || fly.unseen >= 30 && distance > range * .55
                    || residents >= count)) {
                if (!inView) {
                    it.remove();
                    continue;
                }
                fly.retiring = 1;
            } else if (fly.retiring > 0) fly.retiring++;
            else residents++;

            fly.previousX = fly.x;
            fly.previousY = fly.y;
            fly.previousZ = fly.z;
            double t = fly.age * .028 + fly.seed;
            fly.vx = fly.vx * .91 + (Math.sin(t * .91) + Math.cos(t * 1.57) * .45) * speed * .09;
            fly.vy = fly.vy * .91 + (Math.sin(t * 1.13) * .35 + (fly.homeY - fly.y) * .04) * speed * .09;
            fly.vz = fly.vz * .91 + (Math.cos(t * .83) + Math.sin(t * 1.41) * .45) * speed * .09;
            fly.move(space);
            fly.record();
            fly.age++;
        }
        // Replace flies around the current view as they fade, without dragging their trails across the terrain.
        double height = Math.min(7, Math.max(3, range * .35));
        for (int attempt = 0; attempt < 24 && residents < count && flies.size() < count + 24; attempt++) {
            double angle = random.nextDouble() * Math.TAU, r = Math.sqrt(random.nextDouble()) * range * .8;
            Fly fly = new Fly(x + dxCenter * lead + Math.cos(angle) * r, y - height * .35 + random.nextDouble() * height * 1.5,
                    z + dzCenter * lead + Math.sin(angle) * r, random.nextDouble() * 100, 800 + random.nextInt(800));
            if (attempt < 16 && !space.inView(fly.x, fly.y, fly.z)) continue;
            if (space.available(fly.x, fly.y, fly.z) && space.collisions(fly.box()).isEmpty()) {
                flies.add(fly);
                residents++;
            }
        }
    }
    public static final class Fly {
        private static final double RADIUS=.07;
        public double x,y,z,previousX,previousY,previousZ,vx,vy,vz;
        public final double seed;
        public final double homeY;
        public final int lifetime;
        public int age,head,samples;
        private int unseen, retiring;
        public final double[] trailX=new double[HISTORY],trailY=new double[HISTORY],trailZ=new double[HISTORY];
        public Fly(double x,double y,double z,double seed,int lifetime){this.x=previousX=x;this.y=previousY=homeY=y;this.z=previousZ=z;this.seed=seed;this.lifetime=lifetime;record();}
        public AABB box(){return new AABB(x-RADIUS,y-RADIUS,z-RADIUS,x+RADIUS,y+RADIUS,z+RADIUS);}
        public void move(Space space){
            AABB box=box();double dx=vx,dy=vy,dz=vz;
            AABB swept=box.expandTowards(dx,dy,dz);
            if(!space.loaded(swept)){vx=-vx*.65;vy=-vy*.65;vz=-vz*.65;return;}
            List<VoxelShape> solid = space.collisions(swept);
            dy = Shapes.collide(Direction.Axis.Y, box, solid, dy);
            box = box.move(0, dy, 0);
            dx = Shapes.collide(Direction.Axis.X, box, solid, dx);
            box = box.move(dx, 0, 0);
            dz = Shapes.collide(Direction.Axis.Z, box, solid, dz);
            if(dx!=vx)vx=-vx*.65;if(dy!=vy)vy=-vy*.65;if(dz!=vz)vz=-vz*.65;
            x+=dx;y+=dy;z+=dz;
        }
        private void record(){head=(head+1)%HISTORY;trailX[head]=x;trailY[head]=y;trailZ[head]=z;samples=Math.min(HISTORY,samples+1);}
        public int sample(int back){return Math.floorMod(head-back,HISTORY);}
        public float visibility(float partial) {
            float fade = retiring == 0 ? 1 : 1 - (retiring - 1 + partial) / 12f;
            return Math.max(0, Math.min(fade, Math.min((age + partial) / 16f, (lifetime - age - partial) / 30f)));
        }
    }
}
