package dev.vibe.chatter;

import dev.vibe.module.impl.client.ChatterModule;
import dev.vibe.module.impl.movement.PhaseModule;
import dev.vibe.network.PacketDelayService;
import dev.vibe.path.PathTestFixture;
import io.netty.channel.Channel;
import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.init.Blocks;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.*;
import net.minecraft.network.play.server.*;
import net.minecraft.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChatterBlinkPhaseTest {
    @Test public void hudProgressReflectsTheRemainingFractionOfTheActiveSession() throws Exception {
        try (Fixture f = new Fixture()) {
            long now = System.nanoTime() / 1000000L;
            assertEquals(-1F, f.phase.hudProgress(), 0F);
            assertTrue(f.phase.start(Collections.singletonList("minecraft:glass"), 60000, now - 15000));
            assertEquals(.75F, f.phase.hudProgress(), .01F);
            f.phase.tick(now + 45000);
            assertEquals(-1F, f.phase.hudProgress(), 0F);
        }
    }
    @Test public void filtersSelectedShapesOnlyAndRestoresCollisionOnTimeout()throws Exception{
        try(Fixture f=new Fixture()){
            f.world.block(0,64,0,Blocks.glass.getDefaultState());
            f.world.block(1,64,0,Blocks.glass_pane.getDefaultState());
            f.world.block(2,64,0,Blocks.oak_stairs.getDefaultState());
            List<AxisAlignedBB> glass=shapes(f,0,64,0),pane=shapes(f,1,64,0),stairs=shapes(f,2,64,0),floor=shapes(f,0,63,0);
            assertFalse(glass.isEmpty());assertFalse(pane.isEmpty());assertFalse(stairs.isEmpty());
            List<AxisAlignedBB> all=new ArrayList<>();all.addAll(glass);all.addAll(pane);all.addAll(stairs);all.addAll(floor);
            long now=System.nanoTime()/1000000L;
            assertTrue(f.phase.start(Arrays.asList("minecraft:glass","minecraft:glass_pane","minecraft:oak_stairs"),3000,now));
            assertEquals(floor,PhaseModule.collisions(all,f.world.player));
            assertSame(all,PhaseModule.collisions(all,new Object()));assertTrue(PhaseModule.cancelPush(f.world.player));
            assertFalse(PhaseModule.cancelPush(new Object()));assertFalse(f.world.player.noClip);
            assertEquals(glass.size()+pane.size()+stairs.size()+floor.size(),all.size());
            f.phase.tick(now+2999);assertTrue(f.phase.active());f.phase.tick(now+3000);
            assertFalse(f.phase.active());assertSame(all,PhaseModule.collisions(all,f.world.player));assertFalse(PhaseModule.cancelPush(f.world.player));
        }
    }
    @Test public void sharedInterceptorKeepsControlTrafficLiveAndReplaysOtherPacketsInOrder()throws Exception{
        try(Fixture f=new Fixture()){
            long now=System.nanoTime()/1000000L;assertTrue(f.phase.start(Collections.singletonList("minecraft:glass"),3000,now));
            dev.vibe.module.impl.movement.MoveFixModule fix=new dev.vibe.module.impl.movement.MoveFixModule();f.world.modules.registerDynamic(fix);fix.setFakeRotation("killaura",123,17);
            C03PacketPlayer first=new C03PacketPlayer.C06PacketPlayerPosLook(.5,64,.5,0,0,true);Packet<?> second=new C0APacketAnimation();
            io.netty.channel.ChannelFuture firstWrite=send(f,first),secondWrite=send(f,second);assertFalse(firstWrite.isDone());assertFalse(secondWrite.isDone());assertEquals(Arrays.asList(first,second),f.service.queuedOutbound(PacketDelayService.Owner.CHATTER_PHASE));
            assertEquals(123,first.getYaw(),0);assertEquals(17,first.getPitch(),0);assertTrue(fix.ownsRotation("killaura"));
            C00PacketKeepAlive keepalive=new C00PacketKeepAlive();C0FPacketConfirmTransaction confirm=new C0FPacketConfirmTransaction();C01PacketChatMessage chat=new C01PacketChatMessage("hello");
            f.channel.writeOutbound(keepalive,confirm,chat);assertSame(keepalive,f.channel.readOutbound());assertSame(confirm,f.channel.readOutbound());assertSame(chat,f.channel.readOutbound());
            f.phase.tick(now+3000);f.channel.runPendingTasks();assertSame(first,f.channel.readOutbound());assertSame(second,f.channel.readOutbound());assertNull(f.channel.readOutbound());
            assertTrue(firstWrite.isSuccess());assertTrue(secondWrite.isSuccess());
            assertTrue(f.service.queuedOutbound(PacketDelayService.Owner.CHATTER_PHASE).isEmpty());
        }
    }
    @Test public void correctionAndWorldChangeDiscardStalePacketsWhileDisableFlushes()throws Exception{
        try(Fixture f=new Fixture()){
            assertTrue(f.phase.start(Collections.singletonList("minecraft:glass"),3000,System.nanoTime()/1000000L));
            io.netty.channel.ChannelFuture discarded=send(f,new C03PacketPlayer());assertEquals(1,f.service.queuedOutbound(PacketDelayService.Owner.CHATTER_PHASE).size());
            S08PacketPlayerPosLook correction=new S08PacketPlayerPosLook();f.channel.writeInbound(correction);
            assertSame(correction,f.channel.readInbound());assertFalse(f.phase.active());assertTrue(f.service.queuedOutbound(PacketDelayService.Owner.CHATTER_PHASE).isEmpty());assertNull(f.channel.readOutbound());assertTrue(discarded.isDone());
            assertTrue(f.phase.start(Collections.singletonList("minecraft:glass"),3000,System.nanoTime()/1000000L));send(f,new C03PacketPlayer());
            f.world.mc.theWorld=null;f.phase.tick(System.nanoTime()/1000000L);f.channel.runPendingTasks();assertNull(f.channel.readOutbound());assertFalse(f.phase.active());
            f.world.mc.theWorld=f.world.world;assertTrue(f.phase.start(Collections.singletonList("minecraft:glass"),3000,System.nanoTime()/1000000L));
            C03PacketPlayer packet=new C03PacketPlayer();send(f,packet);f.module.setEnabled(false);f.channel.runPendingTasks();assertSame(packet,f.channel.readOutbound());assertFalse(f.phase.active());
        }
    }
    private static io.netty.channel.ChannelFuture send(Fixture f,Packet<?> packet){io.netty.channel.ChannelFuture future=f.channel.writeAndFlush(packet);f.channel.runPendingTasks();f.channel.checkException();return future;}
    @Test public void rejectsMissingBlocksAndDoesNotRestartAnActiveTimer()throws Exception{
        try(Fixture f=new Fixture()){
            long now=System.nanoTime()/1000000L;
            assertFalse(f.phase.start(Collections.singletonList("minecraft:missing"),3000,now));assertFalse(f.phase.active());
            assertFalse(f.phase.start(Collections.singletonList("minecraft:air"),3000,now));assertFalse(f.phase.start(Collections.emptyList(),3000,now));
            assertTrue(f.phase.start(Collections.singletonList("minecraft:glass"),3000,now));assertFalse(f.phase.start(Collections.singletonList("minecraft:stone"),6000,now));
            f.phase.tick(now+3000);assertFalse(f.phase.active());
        }
    }
    private static List<AxisAlignedBB> shapes(Fixture f,int x,int y,int z){
        BlockPos pos=new BlockPos(x,y,z);IBlockState state=f.world.world.getBlockState(pos);List<AxisAlignedBB> shapes=new ArrayList<>();
        state.getBlock().addCollisionBoxesToList(f.world.world,pos,state,new AxisAlignedBB(-10,60,-10,10,70,10),shapes,f.world.player);return shapes;
    }
    private static final class Fixture implements AutoCloseable {
        final PathTestFixture world=new PathTestFixture();final ChatterModule module;final ChatterBlinkPhase phase;
        final PacketDelayService service=PacketDelayService.getInstance();final EmbeddedChannel channel=new EmbeddedChannel(new io.netty.channel.ChannelDuplexHandler());final Object previousMinecraft;
        Fixture()throws Exception{
            Field minecraft=PacketDelayService.class.getDeclaredField("minecraft");minecraft.setAccessible(true);previousMinecraft=minecraft.get(service);minecraft.set(service,world.mc);
            PathTestFixture.set(EntityPlayerSP.class,world.player,"sendQueue",PathTestFixture.allocate(NetHandlerPlayClient.class));world.player.setPosition(.5,64,.5);
            module=new ChatterModule();world.modules.registerDynamic(module);module.setEnabled(true);phase=module.blinkPhase();
            channel.pipeline().addFirst("packet_handler",new io.netty.channel.ChannelDuplexHandler());
            Method install=PacketDelayService.class.getDeclaredMethod("install",Channel.class);install.setAccessible(true);install.invoke(service,channel);channel.runPendingTasks();
        }
        @Override public void close()throws Exception{
            phase.stop(false);channel.runPendingTasks();channel.finish();
            PathTestFixture.set(PacketDelayService.class,service,"installedChannel",null);PathTestFixture.set(PacketDelayService.class,service,"context",null);
            PathTestFixture.set(PacketDelayService.class,service,"minecraft",previousMinecraft);world.close();
        }
    }
}
