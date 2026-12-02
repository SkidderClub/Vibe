package dev.vibe.chatter;

import dev.vibe.network.PacketDelayService;
import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.init.Blocks;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.*;
import net.minecraft.network.play.server.*;
import net.minecraft.util.*;

/** Timed, local collision filtering using Phase's world hook and the shared blink queue. */
public final class ChatterBlinkPhase {
    private static final PacketDelayService.Owner OWNER=PacketDelayService.Owner.CHATTER_PHASE;
    private final Minecraft mc=Minecraft.getMinecraft();
    private volatile Session session;

    public synchronized boolean start(List<String> ids,int duration,long now){
        tick(now);
        if(session!=null||mc.thePlayer==null||mc.theWorld==null||mc.getNetHandler()==null||!mc.thePlayer.isEntityAlive()
                ||duration<100||duration>60000||ids==null||ids.isEmpty())return false;
        Set<Block> blocks=new HashSet<>();
        for(String id:ids){
            if(id==null)return false;
            ResourceLocation key=new ResourceLocation(id);
            if(!Block.blockRegistry.containsKey(key))return false;
            Block block=Block.blockRegistry.getObject(key);
            if(block==null||block==Blocks.air)return false;
            blocks.add(block);
        }
        session=new Session(mc.thePlayer,mc.theWorld,mc.getNetHandler(),Collections.unmodifiableSet(blocks),now+duration,duration);
        return true;
    }

    public synchronized void tick(long now){
        Session current=session;
        if(current!=null&&(!valid(current)||now>=current.until))stop(valid(current));
    }

    /** A normal timeout/disable replays in order; obsolete worlds and corrections discard old movement. */
    public synchronized void stop(boolean send){
        Session current=session;session=null;
        if(current==null)return;
        if(send&&valid(current))PacketDelayService.getInstance().flush(OWNER);
        else PacketDelayService.getInstance().discard(OWNER);
    }

    public void receive(Packet<?> packet){
        if(packet instanceof S08PacketPlayerPosLook||packet instanceof S07PacketRespawn
                ||packet instanceof S01PacketJoinGame||packet instanceof S40PacketDisconnect)stop(false);
    }

    public synchronized boolean hold(Packet<?> packet){
        tick(System.nanoTime()/1000000L);
        // Match the existing glass blink's live chat, keepalive and transaction acknowledgements.
        return session!=null&&!(packet instanceof C00PacketKeepAlive)&&!(packet instanceof C0FPacketConfirmTransaction)
                &&!(packet instanceof C01PacketChatMessage);
    }

    private boolean valid(Session value){return mc.thePlayer==value.player&&mc.theWorld==value.world
            &&mc.getNetHandler()==value.connection&&value.player.isEntityAlive();}

    public boolean active(){Session current=session;return current!=null&&valid(current)&&System.nanoTime()/1000000L<current.until;}

    public float hudProgress() {
        Session current = session;
        if (current == null || !valid(current)) return -1;
        long remaining = current.until - System.nanoTime() / 1000000L;
        return remaining > 0 ? Math.min(1, remaining / (float) current.duration) : -1;
    }

    public List<AxisAlignedBB> collisions(List<AxisAlignedBB> boxes,Object entity){
        if(!active()||entity!=mc.thePlayer)return boxes;
        Session current=session;if(current==null)return boxes;
        List<AxisAlignedBB> result=null;
        for(AxisAlignedBB box:boxes)if(selectedShape(current,box)){
            if(result==null)result=new ArrayList<>(boxes);
            result.remove(box);
        }
        return result==null?boxes:result;
    }

    private boolean selectedShape(Session current,AxisAlignedBB box){
        // Use actual component shapes so stairs, panes and fences work as well as full glass cubes.
        // Entity collision boxes and unselected support blocks remain untouched.
        if(box.maxX-box.minX>4||box.maxY-box.minY>4||box.maxZ-box.minZ>4)return false;
        List<AxisAlignedBB> shapes=new ArrayList<>();
        for(BlockPos pos:BlockPos.getAllInBox(new BlockPos(box.minX+1E-6,box.minY+1E-6,box.minZ+1E-6),
                new BlockPos(box.maxX-1E-6,box.maxY-1E-6,box.maxZ-1E-6))){
            if(!current.world.isBlockLoaded(pos))continue;
            IBlockState state=current.world.getBlockState(pos);Block block=state.getBlock();
            if(!current.blocks.contains(block))continue;
            shapes.clear();block.addCollisionBoxesToList(current.world,pos,state,box,shapes,current.player);
            for(AxisAlignedBB shape:shapes)if(same(box,shape))return true;
        }
        return false;
    }

    public boolean cancelPush(Object entity){
        if(!active()||entity!=mc.thePlayer)return false;
        Session current=session;if(current==null)return false;
        AxisAlignedBB body=current.player.getEntityBoundingBox().expand(.1,0,.1);
        for(BlockPos pos:BlockPos.getAllInBox(new BlockPos(body.minX,body.minY,body.minZ),new BlockPos(body.maxX,body.maxY,body.maxZ))){
            if(!current.world.isBlockLoaded(pos))continue;
            IBlockState state=current.world.getBlockState(pos);
            if(!current.blocks.contains(state.getBlock()))continue;
            List<AxisAlignedBB> shapes=new ArrayList<>();
            state.getBlock().addCollisionBoxesToList(current.world,pos,state,body,shapes,current.player);
            if(!shapes.isEmpty())return true;
        }
        return false;
    }

    private static boolean same(AxisAlignedBB a,AxisAlignedBB b){return Math.abs(a.minX-b.minX)<1E-7&&Math.abs(a.minY-b.minY)<1E-7
            &&Math.abs(a.minZ-b.minZ)<1E-7&&Math.abs(a.maxX-b.maxX)<1E-7&&Math.abs(a.maxY-b.maxY)<1E-7&&Math.abs(a.maxZ-b.maxZ)<1E-7;}

    private static final class Session {
        final EntityPlayerSP player;final WorldClient world;final NetHandlerPlayClient connection;final Set<Block> blocks;final long until;
        final int duration;
        Session(EntityPlayerSP player,WorldClient world,NetHandlerPlayClient connection,Set<Block> blocks,long until,int duration){
            this.player=player;this.world=world;this.connection=connection;this.blocks=blocks;this.until=until;this.duration=duration;
        }
    }
}
