package dev.vibe.fabric.companion;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A local character controller: loaded block shapes only, no entity AI, inputs or world mutations. */
public final class CompanionFollower {
    public double x,y,z,previousX,previousY,previousZ;
    public float yaw,previousYaw,headYaw,previousHeadYaw,pitch,previousPitch,limbSwing,walkAmount,previousWalkAmount;
    public boolean active,onGround;
    private double vx,vy,vz;private float heading;private int ticks,stuck;
    private Level world;private PathTerrain terrain;private WalkPathfinder.Search search;
    private BlockPos searchGoal;private List<Vec3> route=Collections.emptyList();private int cursor;
    private double height=1.72;
    /** The block being walked to. Followers sharing an owner never pick the same one. */
    private BlockPos claimed;
    private Collection<CompanionFollower> others=List.of();
    private boolean knocked;private int impactTicks,recoveryTicks;
    public void clear(){world=null;claimed=null;terrain=null;active=false;knocked=false;impactTicks=recoveryTicks=0;vx=vy=vz=0;search=null;route=Collections.emptyList();cursor=stuck=ticks=0;limbSwing=walkAmount=previousWalkAmount=0;}
    public void impact(double motionX,double motionY,double motionZ){if(!active)return;vx=motionX;vy=motionY;vz=motionZ;knocked=true;impactTicks=10;search=null;route=Collections.emptyList();stuck=0;}
    public double motionX(){return vx;}public double motionY(){return vy;}public double motionZ(){return vz;}
    public AABB bounds(){return box(x,y,z);}
    public void tick(Level next,Player player,double distance,double radius,double speed,double scale){
        tick(next,player,distance,.4,radius,speed,scale,List.of());
    }
    /** @param side blocks to the player's right, seen in the direction of travel; negative is left */
    public void tick(Level next,Player player,double distance,double side,double radius,double speed,double scale,Collection<CompanionFollower> group){
        others=group;
        if(next==null||player==null){clear();return;}if(world!=next){clear();world=next;heading=player.getYRot();}
        height=1.8*scale;ticks++;
        if(recoveryTicks>0)recoveryTicks--;
        double pdx=player.getX()-player.xo,pdz=player.getZ()-player.zo;
        // Looking back must not move the follow anchor around the player. Only travel changes it.
        if(pdx*pdx+pdz*pdz>.0004)heading=angle(heading,(float)Math.toDegrees(Math.atan2(-pdx,pdz)),12);
        double a=Math.toRadians(heading);
        double idealX=player.getX()+Math.sin(a)*distance-Math.cos(a)*side,idealZ=player.getZ()-Math.cos(a)*distance-Math.sin(a)*side;
        if(active&&(!loaded(box(x,y,z))||!collisions(box(x,y,z)).isEmpty()))active=false;
        double separation=sq(x-player.getX())+sq(y-player.getY())+sq(z-player.getZ());
        if(!active||!knocked&&separation>(recoveryTicks>0?(radius+12)*(radius+12):radius*radius)||stuck>35){
            Vec3 safe=placement(player,idealX,idealZ);
            if(safe==null){active=false;return;}x=previousX=safe.x;y=previousY=safe.y;z=previousZ=safe.z;
            yaw=previousYaw=heading;headYaw=previousHeadYaw=heading;pitch=previousPitch=0;vx=vy=vz=0;knocked=false;impactTicks=recoveryTicks=0;active=true;stuck=0;search=null;route=Collections.emptyList();
        }
        previousX=x;previousY=y;previousZ=z;previousYaw=yaw;previousHeadYaw=headYaw;previousPitch=pitch;previousWalkAmount=walkAmount;
        if(knocked){
            boolean water=world.hasChunkAt(BlockPos.containing(x,y+.6,z))&&world.getBlockState(BlockPos.containing(x,y+.6,z)).getFluidState().is(FluidTags.WATER);
            float drag=onGround?world.getBlockState(BlockPos.containing(x,y-.01,z)).getBlock().getFriction()*.91F:.91F;
            // Native player order: move first, then gravity and drag. Navigation waits for landing.
            move(vx,vy,vz);if(water){vx*=.8;vz*=.8;vy=vy*.8-.02;}else{vx*=drag;vz*=drag;vy=(vy-.08)*.98;}
            impactTicks--;if(impactTicks<=0&&onGround){knocked=false;recoveryTicks=60;}
            double moved=Math.sqrt(sq(x-previousX)+sq(z-previousZ));walkAmount+=(Math.min(1,(float)moved*4)-walkAmount)*.4F;limbSwing+=walkAmount*.75F;return;
        }
        if(ticks%5==0||terrain==null){
            terrain=new PathTerrain(world,player);BlockPos start=terrain.grounded(BlockPos.containing(x,y+.05,z)),goal=claimed=goal(player,idealX,idealZ,terrain);
            if(start!=null&&goal!=null){
                if(terrain.canMove(start,goal)){route=Collections.singletonList(new Vec3(goal.getX()+.5,terrain.standingY(goal),goal.getZ()+.5));cursor=0;search=null;}
                else if(search==null||!goal.equals(searchGoal)){search=new WalkPathfinder.Search(terrain,start,goal,10,768,6,true,3,true);searchGoal=goal;}
            }
        }
        if(search!=null){search.advance(80,System.nanoTime()+900_000);if(search.isDone()){
            List<Vec3> points=new ArrayList<>();for(BlockPos p:search.path())points.add(new Vec3(p.getX()+.5,terrain.standingY(p),p.getZ()+.5));route=points;cursor=0;search=null;
        }}
        while(cursor<route.size()&&sq(route.get(cursor).x-x)+sq(route.get(cursor).z-z)<.12&&Math.abs(route.get(cursor).y-y)<.55)cursor++;
        Vec3 target=cursor<route.size()?route.get(cursor):new Vec3(x,y,z);
        double dx=target.x-x,dz=target.z-z,length=Math.sqrt(dx*dx+dz*dz),toPlayer=Math.sqrt(sq(x-player.getX())+sq(z-player.getZ()));
        double velocity=length<.1?0:Math.min(.43*speed,Math.max(.1,.205*speed+(toPlayer-distance)*.055));
        if(toPlayer<.75)velocity=0;
        vx+=(length<.001?0:dx/length*velocity-vx)*.42;vz+=(length<.001?0:dz/length*velocity-vz)*.42;
        if(length<.1){vx*=.5;vz*=.5;}
        for(CompanionFollower other:others){
            if(other==this||!other.active||Math.abs(other.y-y)>1.5)continue;
            double ox=x-other.x,oz=z-other.z,gap=Math.sqrt(ox*ox+oz*oz);if(gap>=.8)continue;
            // Two companions on the exact same point still need a direction to part in.
            if(gap<.001){ox=other.hashCode()<hashCode()?1:-1;oz=0;gap=1;}
            double push=.09*(1-Math.min(gap,.8)/.8)+.02;vx+=ox/gap*push;vz+=oz/gap*push;
        }
        boolean water=world.hasChunkAt(BlockPos.containing(x,y+.6,z))&&world.getBlockState(BlockPos.containing(x,y+.6,z)).getFluidState().is(FluidTags.WATER);
        boolean flying=player.getAbilities().flying;
        if(flying){if(loaded(box(x,y,z).expandTowards(idealX-x,player.getY()-y,idealZ-z))&&collisions(box(x,y,z).expandTowards(idealX-x,player.getY()-y,idealZ-z)).isEmpty()){vx+=(Math.clamp(idealX-x,-.35,.35)-vx)*.4;vz+=(Math.clamp(idealZ-z,-.35,.35)-vz)*.4;}vy=Math.clamp((player.getY()-y)*.25,-.3,.3);}
        else if(water)vy=Math.min(.16,(vy+.055)*.8);else if(onGround&&target.y-y>.45&&length<1.6)vy=.42;else vy=Math.max(-1.2,(vy-.08)*.98);
        move(vx,vy,vz);
        double moved=Math.sqrt(sq(x-previousX)+sq(z-previousZ));
        if(length>.7&&moved<.005)stuck++;else stuck=0;
        if(moved>.008)yaw=angle(yaw,(float)Math.toDegrees(Math.atan2(-(x-previousX),z-previousZ)),18);
        else yaw=angle(yaw,heading,5);
        float look=(float)Math.toDegrees(Math.atan2(-(player.getX()-x),player.getZ()-z));headYaw=angle(headYaw,yaw+Math.clamp(Mth.wrapDegrees(look-yaw),-65,65),10);
        pitch+=(Math.clamp((float)-Math.toDegrees(Math.atan2(player.getY()-y,Math.max(.2,toPlayer))),-30,30)-pitch)*.2F;
        walkAmount+=(Math.min(1,(float)moved*4)-walkAmount)*.4F;limbSwing+=walkAmount*.75F;
    }
    private BlockPos goal(Player player,double ix,double iz,PathTerrain t){
        BlockPos best=null;double score=Double.POSITIVE_INFINITY;BlockPos base=BlockPos.containing(ix,player.getY()+.05,iz);
        for(int r=0;r<=2;r++)for(int xx=-r;xx<=r;xx++)for(int zz=-r;zz<=r;zz++){
            if(r>0&&Math.abs(xx)!=r&&Math.abs(zz)!=r)continue;
            for(int yy=1;yy>=-2;yy--){BlockPos p=base.offset(xx,yy,zz);if(!t.canStand(p)||taken(p))continue;
                double distance=sq(p.getX()+.5-player.getX())+sq(p.getZ()+.5-player.getZ());if(distance<.64)continue;
                double value=sq(p.getX()+.5-ix)+sq(p.getZ()+.5-iz)+sq(t.standingY(p)-player.getY())*2;if(value<score){score=value;best=p;}
            }
            if(best!=null&&r==0)return best;
        }return best;
    }
    private boolean taken(BlockPos p){
        for(CompanionFollower other:others)if(other!=this&&other.active&&p.equals(other.claimed))return true;
        return false;
    }
    private Vec3 placement(Player player,double ix,double iz){
        PathTerrain t=new PathTerrain(world,player);BlockPos p=claimed=goal(player,ix,iz,t);
        if(p!=null)return new Vec3(p.getX()+.5,t.standingY(p),p.getZ()+.5);
        // Flight/teleports have no nearby ground. Keep the local companion close in clear loaded air.
        AABB b=box(ix,player.getY(),iz);return loaded(b)&&collisions(b).isEmpty()?new Vec3(ix,player.getY(),iz):null;
    }
    private AABB box(double x,double y,double z){return new AABB(x-.28,y+.00001,z-.28,x+.28,y+height,z+.28);}
    private boolean loaded(AABB box){for(double xx:new double[]{box.minX-1,box.maxX+1})for(double zz:new double[]{box.minZ-1,box.maxZ+1})if(!world.hasChunkAt(BlockPos.containing(xx,box.minY,zz)))return false;return true;}
    private List<AABB> collisions(AABB box){
        if(!loaded(box))return Collections.singletonList(box);List<AABB> result=new ArrayList<>();
        for(BlockPos p:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY-1,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))){var state=world.getBlockState(p);for (AABB shape : state.getCollisionShape(world,p).toAabbs()) {
                AABB block = shape.move(p);
                if (block.intersects(box)) result.add(block);
            }}return result;
    }
    private void move(double dx,double dy,double dz){
        AABB start=box(x,y,z);if(!loaded(start.expandTowards(dx,dy,dz))){vx=vy=vz=0;return;}
        List<AABB> blocks=collisions(start.expandTowards(dx,dy,dz));double yy=dy,xx=dx,zz=dz;
        for(AABB b:blocks)yy=clip(b,start,yy,net.minecraft.core.Direction.Axis.Y);AABB box=start.move(0,yy,0);
        for(AABB b:blocks)xx=clip(b,box,xx,net.minecraft.core.Direction.Axis.X);box=box.move(xx,0,0);for(AABB b:blocks)zz=clip(b,box,zz,net.minecraft.core.Direction.Axis.Z);
        if((xx!=dx||zz!=dz)&&(onGround||dy<0&&yy!=dy)){
            double up=.6;List<AABB> steps=collisions(start.expandTowards(dx,.6,dz));for(AABB b:steps)up=clip(b,start,up,net.minecraft.core.Direction.Axis.Y);
            AABB raised=start.move(0,up,0);double sx=dx,sz=dz;for(AABB b:steps)sx=clip(b,raised,sx,net.minecraft.core.Direction.Axis.X);raised=raised.move(sx,0,0);for(AABB b:steps)sz=clip(b,raised,sz,net.minecraft.core.Direction.Axis.Z);raised=raised.move(0,0,sz);
            double down=-up;for(AABB b:steps)down=clip(b,raised,down,net.minecraft.core.Direction.Axis.Y);
            if(sx*sx+sz*sz>xx*xx+zz*zz){xx=sx;zz=sz;yy=up+down;}
        }
        x+=xx;y+=yy;z+=zz;onGround=dy<0&&yy!=dy;if(yy!=dy)vy=0;if(xx!=dx)vx=0;if(zz!=dz)vz=0;
    }
    private static double clip(AABB block, AABB body, double delta, net.minecraft.core.Direction.Axis axis) {
        if (delta == 0) return 0;
        var a = axis == net.minecraft.core.Direction.Axis.X ? net.minecraft.core.Direction.Axis.Y : net.minecraft.core.Direction.Axis.X;
        var b = axis == net.minecraft.core.Direction.Axis.Z ? net.minecraft.core.Direction.Axis.Y : net.minecraft.core.Direction.Axis.Z;
        if (body.max(a) <= block.min(a) || body.min(a) >= block.max(a)
                || body.max(b) <= block.min(b) || body.min(b) >= block.max(b)) return delta;
        if (delta > 0 && body.max(axis) <= block.min(axis)) return Math.min(delta,block.min(axis)-body.max(axis));
        if (delta < 0 && body.min(axis) >= block.max(axis)) return Math.max(delta,block.max(axis)-body.min(axis));
        return delta;
    }
    private static double sq(double v){return v*v;}
    private static float angle(float a,float b,float speed){return a+Math.clamp(Mth.wrapDegrees(b-a),-speed,speed);}
}
