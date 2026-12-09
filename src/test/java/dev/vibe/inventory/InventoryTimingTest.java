package dev.vibe.inventory;

import com.mojang.authlib.GameProfile;
import dev.vibe.module.Module;
import dev.vibe.module.impl.combat.KillAuraModule;
import dev.vibe.module.impl.movement.MoveFixModule;
import dev.vibe.module.impl.world.ChestStealerModule;
import dev.vibe.module.impl.world.InventoryManagerModule;
import dev.vibe.path.PathTestFixture;
import dev.vibe.setting.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.client.event.GuiOpenEvent;
import org.junit.Test;
import static org.junit.Assert.*;

public class InventoryTimingTest {
    @Test public void vanillaModeSortsAndEquipsArmorWithoutOpeningTheScreenOrWaitingAnExtra125ms()throws Exception{
        try(AutomationFixture f=new AutomationFixture()){
            InventoryManagerModule module=new InventoryManagerModule();f.base.modules.registerDynamic(module);
            dev.vibe.module.impl.client.InventoryEditorModule editor=new dev.vibe.module.impl.client.InventoryEditorModule();InventoryLayout layout=editor.getLayout();layout.set(0,InventoryLayout.Type.SWORD);editor.setLayout(layout);f.base.modules.registerDynamic(editor);
            for(Setting<?> s:module.getSettings()){if(s instanceof RangeSetting)((RangeSetting)s).setRange(0,0);if(s.getRawName().equals("Mode"))((ModeSetting)s).setValue("Vanilla");}
            f.player.inventory.setInventorySlotContents(9,new ItemStack(Items.diamond_sword));f.player.inventory.setInventorySlotContents(10,new ItemStack(Items.diamond_helmet));
            module.setEnabled(true);module.tick();assertNull(f.mc.currentScreen);
            assertEquals(Items.diamond_sword,f.player.inventory.getStackInSlot(0).getItem());
            assertFalse("A finished swap must release the background inventory", PlayerInventorySession.isBusy());
            f.player.ticksExisted++;module.tick();assertEquals(Items.diamond_helmet,f.player.inventory.armorInventory[3].getItem());assertNull(f.mc.currentScreen);
            assertEquals(2,f.queue.packets.stream().filter(p->p instanceof C0EPacketClickWindow).count());
            f.player.ticksExisted++;module.tick();assertFalse(PlayerInventorySession.isBusy());module.setEnabled(false);
        }
    }

    @Test public void backgroundSortingLeavesTheChestWindowAndManualClicksAlone() throws Exception {
        try (AutomationFixture f = new AutomationFixture()) {
            InventoryManagerModule manager = new InventoryManagerModule();
            f.base.modules.registerDynamic(manager);
            for (Setting<?> setting : manager.getSettings()) {
                if (setting instanceof RangeSetting) ((RangeSetting) setting).setRange(0, 0);
                if (setting.getRawName().equals("Mode")) ((ModeSetting) setting).setValue("Vanilla");
            }
            f.player.inventory.setInventorySlotContents(9, new ItemStack(Items.diamond_helmet));
            f.player.inventory.setInventorySlotContents(10, new ItemStack(Items.diamond_boots));
            manager.setEnabled(true);
            try {
                manager.tick();
                assertEquals(Items.diamond_helmet, f.player.inventory.armorInventory[3].getItem());
                assertEquals("Closing window 0 can close a chest that opened while this sort was in flight", 0, f.player.closes);
                assertEquals(1, f.queue.packets.size());
                assertEquals(0, ((C0EPacketClickWindow) f.queue.packets.get(0)).getWindowId());

                InventoryManagerModule.beforeUseInput();
                f.player.ticksExisted++;
                manager.tick();
                assertEquals("Do not sort window 0 while the server is opening the chest", 1, f.queue.packets.size());

                InventoryBasic contents = new InventoryBasic("Chest", true, 27);
                contents.setInventorySlotContents(0, new ItemStack(Items.apple, 4));
                GuiChest chest = new GuiChest(f.player.inventory, contents);
                chest.inventorySlots.windowId = 12;
                manager.onGuiOpening(chest);
                f.player.openContainer = chest.inventorySlots;
                f.mc.currentScreen = chest;

                f.player.ticksExisted++;
                manager.tick();
                assertEquals(1, f.queue.packets.size());
                f.mc.playerController.windowClick(12, 0, 0, 0, f.player);
                assertNull(contents.getStackInSlot(0));
                assertEquals(4, f.player.inventory.getItemStack().stackSize);

                f.player.ticksExisted++;
                manager.tick();
                assertEquals(2, f.queue.packets.size());
                assertSame(chest, f.mc.currentScreen);
                assertSame(chest.inventorySlots, f.player.openContainer);
                f.mc.playerController.windowClick(12, 1, 0, 0, f.player);
                assertEquals(4, contents.getStackInSlot(1).stackSize);
                assertNull(f.player.inventory.getItemStack());

                f.player.closeScreen();
                f.player.ticksExisted++;
                manager.tick();
                assertEquals(Items.diamond_boots, f.player.inventory.armorInventory[0].getItem());
                assertEquals(1, f.player.closes);
            } finally {
                manager.setEnabled(false);
            }
        }
    }

    @Test public void backgroundSortingYieldsWhenKillAuraAcquiresATargetAndResumesAfterward() throws Exception {
        try (AutomationFixture f = new AutomationFixture()) {
            InventoryManagerModule manager = new InventoryManagerModule();
            KillAuraModule aura = new KillAuraModule();
            f.base.modules.registerDynamic(manager);
            f.base.modules.registerDynamic(new MoveFixModule());
            f.base.modules.registerDynamic(aura);
            f.base.filters.getIgnoreTeammates().setEnabled(false);
            for (Setting<?> setting : manager.getSettings()) {
                if (setting instanceof RangeSetting) ((RangeSetting) setting).setRange(0, 0);
                if (setting.getRawName().equals("Mode")) ((ModeSetting) setting).setValue("Vanilla");
            }
            f.base.world.loadedEntityList.remove(f.base.player);
            f.base.world.playerEntities.remove(f.base.player);
            PathTestFixture.Player opponent = f.base.addPlayer(2, "Opponent", .5, 64, 2.5);
            PathTestFixture.set(EntityPlayerSP.class, opponent, "mc", f.mc);
            PathTestFixture.set(EntityPlayer.class, opponent, "gameProfile", new GameProfile(UUID.randomUUID(), opponent.getName()));
            PathTestFixture.set(NetHandlerPlayClient.class, f.queue, "playerInfoMap", new HashMap<>());
            opponent.setEntityBoundingBox(new AxisAlignedBB(.2, 64, 2.2, .8, 65.8, 2.8));
            f.player.inventory.setInventorySlotContents(9, new ItemStack(Items.diamond_helmet));
            manager.setEnabled(true);
            aura.setEnabled(true);
            try {
                aura.tickStart();
                assertSame(opponent, aura.getTarget());
                manager.tick();
                assertFalse(PlayerInventorySession.isBusy());
                assertNull(f.player.inventory.armorInventory[3]);
                assertTrue(f.queue.packets.isEmpty());

                aura.tickEnd();
                opponent.isDead = true;
                f.player.ticksExisted++;
                aura.tickStart();
                manager.tick();
                assertEquals(Items.diamond_helmet, f.player.inventory.armorInventory[3].getItem());
                assertFalse(PlayerInventorySession.isBusy());
            } finally {
                aura.setEnabled(false);
                manager.setEnabled(false);
            }
        }
    }
    @Test public void heldStackIsPlacedAndNeverSwappedForAnotherItem() throws Exception {
        try(AutomationFixture f=new AutomationFixture()){
            f.mc.currentScreen=new GuiInventory(f.player);
            f.player.inventory.setItemStack(new ItemStack(Items.diamond_sword));
            f.player.inventory.setInventorySlotContents(10,new ItemStack(Blocks.dirt));
            ContainerClickDispatcher clicks=new ContainerClickDispatcher(()->5000L);
            assertFalse(clicks.click(f.player.inventoryContainer,10,0,0,0));
            assertFalse(clicks.click(f.player.inventoryContainer,10,0,1,0));
            assertEquals(Items.diamond_sword,f.player.inventory.getItemStack().getItem());
            assertEquals(Item.getItemFromBlock(Blocks.dirt),f.player.inventory.getStackInSlot(10).getItem());
            assertTrue(clicks.click(f.player.inventoryContainer,11,0,0,0));
            assertNull(f.player.inventory.getItemStack());
            assertEquals(Items.diamond_sword,f.player.inventory.getStackInSlot(11).getItem());
        }
    }
    @Test public void managerSwapsBackpackStacksAndRestoresTheHotbarWithNoFreeSlots() throws Exception {
        try(AutomationFixture f=new AutomationFixture()){
            RecordingController controller=new RecordingController(f);f.mc.playerController=controller;
            InventoryManagerModule module=new InventoryManagerModule();f.base.modules.registerDynamic(module);
            dev.vibe.module.impl.client.InventoryEditorModule editor=new dev.vibe.module.impl.client.InventoryEditorModule();
            InventoryLayout layout=editor.getLayout();layout.set(9,InventoryLayout.Type.SWORD);editor.setLayout(layout);f.base.modules.registerDynamic(editor);
            for(Setting<?> s:module.getSettings()){if(s instanceof RangeSetting)((RangeSetting)s).setRange(0,0);if(s.getRawName().equals("Mode"))((ModeSetting)s).setValue("OpenInv");}
            f.mc.currentScreen=new GuiInventory(f.player);
            for (int slot = 0; slot < 36; slot++) f.player.inventory.setInventorySlotContents(slot, new ItemStack(Items.paper, 64));
            f.player.inventory.setInventorySlotContents(1, new ItemStack(Items.apple));
            f.player.inventory.setInventorySlotContents(9,new ItemStack(Blocks.dirt));
            f.player.inventory.setInventorySlotContents(10,new ItemStack(Items.diamond_sword));
            module.setEnabled(true);
            for (int tick = 0; tick < 3; tick++) {
                module.tick();
                assertNull(f.player.inventory.getItemStack());
                f.player.ticksExisted++;
            }
            assertEquals(3, controller.clicks.size());
            assertEquals(Items.diamond_sword, f.player.inventory.getStackInSlot(9).getItem());
            assertEquals(Item.getItemFromBlock(Blocks.dirt), f.player.inventory.getStackInSlot(10).getItem());
            assertEquals(Items.apple, f.player.inventory.getStackInSlot(1).getItem());
            assertTrue(f.player.droppedStacks.isEmpty());
            module.setEnabled(false);
        }
    }
    @Test public void chestStealerPutsDownAHeldItemAndSkipsAFullInventory() throws Exception {
        try(AutomationFixture f=new AutomationFixture()){
            RecordingController controller=new RecordingController(f);f.mc.playerController=controller;
            InventoryBasic chestInv=new InventoryBasic("Chest",true,27);
            chestInv.setInventorySlotContents(0,new ItemStack(Items.diamond_sword));
            GuiChest gui=new GuiChest(f.player.inventory,chestInv);
            f.mc.currentScreen=gui;f.player.openContainer=gui.inventorySlots;gui.inventorySlots.windowId=2;
            f.player.inventory.setItemStack(new ItemStack(Items.diamond_helmet));
            ChestStealerModule module=new ChestStealerModule();
            for(Setting<?> s:module.getSettings()){if(s instanceof RangeSetting)((RangeSetting)s).setRange(0,0);if(s.getRawName().equals("Auto Close"))((BooleanSetting)s).setEnabled(false);}
            module.setEnabled(true);module.tick();
            assertEquals(1,controller.clicks.size());
            assertEquals(0,controller.clicks.get(0)[1]);assertEquals(0,controller.clicks.get(0)[2]);
            assertTrue(controller.clicks.get(0)[0]>=27);
            assertNull(f.player.inventory.getItemStack());
            f.player.ticksExisted++;module.tick();
            assertEquals(2,controller.clicks.size());
            assertArrayEquals(new int[]{0,0,1},controller.clicks.get(1));
            chestInv.setInventorySlotContents(1,new ItemStack(Items.diamond_pickaxe));
            for(int slot=0;slot<36;slot++)f.player.inventory.setInventorySlotContents(slot,new ItemStack(Blocks.cobblestone));
            controller.clicks.clear();f.player.ticksExisted++;module.tick();
            assertTrue(controller.clicks.isEmpty());
            assertEquals(.5F, module.getLootHudProgress(), 0F);
            module.setEnabled(false);
        }
    }

    @Test public void silentChestStealerTracksLootUsingTheLiveWindowWithNoScreen() throws Exception {
        try (AutomationFixture f = new AutomationFixture()) {
            ChestStealerModule module = configureChestStealer(true, false);
            InventoryBasic chest = new InventoryBasic("Chest", true, 27);
            GuiChest screen = new GuiChest(f.player.inventory, chest);
            GuiOpenEvent opening = new GuiOpenEvent(screen);
            module.onGuiOpening(opening);
            assertNull(opening.gui);
            assertSame(screen.inventorySlots, f.player.openContainer);
            screen.inventorySlots.windowId = 12;
            chest.setInventorySlotContents(0, new ItemStack(Items.paper));
            chest.setInventorySlotContents(1, new ItemStack(Items.nether_star));

            module.tick();
            assertNull(f.mc.currentScreen);
            assertNull(chest.getStackInSlot(0));
            assertEquals(0F, module.getLootHudProgress(), 0F);

            f.player.ticksExisted++;
            module.tick();
            assertNull(f.mc.currentScreen);
            assertNull(chest.getStackInSlot(1));
            assertEquals(.5F, module.getLootHudProgress(), 0F);

            f.player.ticksExisted++;
            module.tick();
            assertEquals(1F, module.getLootHudProgress(), 0F);
            assertSame("Auto Close is off, so the chest is available after looting", screen, f.mc.currentScreen);
            assertEquals(0, f.player.closes);
            module.setEnabled(false);
        }
    }

    @Test public void smartChestStealerKeepsUpgradesAndSkipsGearDuplicatesAndDropBinSupplies() throws Exception {
        try (AutomationFixture f = new AutomationFixture()) {
            ChestStealerModule module = configureChestStealer(false, true);
            InventoryManagerModule manager = new InventoryManagerModule();
            f.base.modules.registerDynamic(manager);
            for (Setting<?> setting : manager.getSettings()) {
                if (setting.getRawName().equals("Max Food Slots")) ((NumberSetting) setting).setValue(1D);
            }
            dev.vibe.module.impl.client.InventoryEditorModule editor = new dev.vibe.module.impl.client.InventoryEditorModule();
            InventoryLayout layout = editor.getLayout();
            layout.set(40, InventoryLayout.Type.ARROW);
            editor.setLayout(layout);
            f.base.modules.registerDynamic(editor);

            f.player.inventory.armorInventory[3] = new ItemStack(Items.iron_helmet);
            f.player.inventory.setInventorySlotContents(9, new ItemStack(Items.diamond_sword));
            f.player.inventory.setInventorySlotContents(10, new ItemStack(Items.apple, 64));
            InventoryBasic chest = new InventoryBasic("Chest", true, 27);
            GuiChest screen = new GuiChest(f.player.inventory, chest);
            f.mc.currentScreen = screen;
            f.player.openContainer = screen.inventorySlots;
            screen.inventorySlots.windowId = 5;
            chest.setInventorySlotContents(0, new ItemStack(Items.iron_helmet));
            chest.setInventorySlotContents(1, new ItemStack(Items.iron_sword));
            chest.setInventorySlotContents(2, new ItemStack(Items.arrow, 16));
            chest.setInventorySlotContents(3, new ItemStack(Items.diamond_helmet));
            chest.setInventorySlotContents(4, new ItemStack(Items.diamond_helmet));
            chest.setInventorySlotContents(5, new ItemStack(Items.carrot, 16));

            module.tick();
            assertNull(chest.getStackInSlot(3));
            f.player.ticksExisted++;
            module.tick();
            assertEquals(1F, module.getLootHudProgress(), 0F);
            assertEquals(Items.iron_helmet, chest.getStackInSlot(0).getItem());
            assertEquals(Items.iron_sword, chest.getStackInSlot(1).getItem());
            assertEquals(16, chest.getStackInSlot(2).stackSize);
            assertEquals(Items.diamond_helmet, chest.getStackInSlot(4).getItem());
            assertEquals(16, chest.getStackInSlot(5).stackSize);
            module.setEnabled(false);
        }
    }

    private static ChestStealerModule configureChestStealer(boolean silent, boolean smart) {
        ChestStealerModule module = new ChestStealerModule();
        for (Setting<?> setting : module.getSettings()) {
            if (setting instanceof RangeSetting) ((RangeSetting) setting).setRange(0, 0);
            switch (setting.getRawName()) {
                case "Silent": ((BooleanSetting) setting).setEnabled(silent); break;
                case "Smart": ((BooleanSetting) setting).setEnabled(smart); break;
                case "Auto Close": ((BooleanSetting) setting).setEnabled(false); break;
                case "Selection": ((ModeSetting) setting).setValue("Left To Right"); break;
                default: break;
            }
        }
        module.setEnabled(true);
        return module;
    }

    private static final class RecordingController extends PlayerControllerMP {
        final List<int[]> clicks=new ArrayList<int[]>();
        RecordingController(AutomationFixture f){super(f.mc,f.queue);}
        @Override public ItemStack windowClick(int window,int slot,int button,int mode,EntityPlayer player){
            clicks.add(new int[]{slot,button,mode});return super.windowClick(window,slot,button,mode,player);
        }
    }

    @Test public void pickupsFillingTheInventoryReplanTheSwapWithTheCursorStillEmpty() throws Exception {
        try (AutomationFixture f = new AutomationFixture()) {
            RecordingController controller = new RecordingController(f);
            f.mc.playerController = controller;
            InventoryManagerModule manager = new InventoryManagerModule();
            f.base.modules.registerDynamic(manager);
            dev.vibe.module.impl.client.InventoryEditorModule editor = new dev.vibe.module.impl.client.InventoryEditorModule();
            InventoryLayout layout = editor.getLayout();
            layout.set(9, InventoryLayout.Type.SWORD);
            editor.setLayout(layout);
            f.base.modules.registerDynamic(editor);
            for (Setting<?> setting : manager.getSettings()) {
                if (setting instanceof RangeSetting) ((RangeSetting) setting).setRange(0, 0);
                if (setting.getRawName().equals("Mode")) ((ModeSetting) setting).setValue("Vanilla");
            }
            for (int slot = 0; slot < 36; slot++) {
                f.player.inventory.setInventorySlotContents(slot, new ItemStack(Items.paper, 64));
            }
            f.player.inventory.setInventorySlotContents(1, new ItemStack(Items.apple));
            f.player.inventory.setInventorySlotContents(9, null);
            f.player.inventory.setInventorySlotContents(10, new ItemStack(Items.diamond_sword));
            manager.setEnabled(true);
            try {
                manager.tick();
                assertArrayEquals(new int[]{10, 1, 2}, controller.clicks.get(0));
                assertNull(f.player.inventory.getItemStack());
                assertFalse(PlayerInventorySession.isBusy());
                assertNull(f.mc.currentScreen);

                assertTrue(f.player.inventory.addItemStackToInventory(new ItemStack(Items.nether_star)));
                assertEquals(Items.nether_star, f.player.inventory.getStackInSlot(9).getItem());
                assertEquals(-1, f.player.inventory.getFirstEmptyStack());
                for (int tick = 0; tick < 6; tick++) {
                    f.player.ticksExisted++;
                    manager.tick();
                    assertNull(f.player.inventory.getItemStack());
                    assertNull(f.mc.currentScreen);
                    assertFalse(PlayerInventorySession.isBusy());
                }
                assertEquals(Items.diamond_sword, f.player.inventory.getStackInSlot(9).getItem());
                assertEquals(Items.nether_star, f.player.inventory.getStackInSlot(10).getItem());
                assertEquals(Items.apple, f.player.inventory.getStackInSlot(1).getItem());
                assertTrue(f.player.droppedStacks.isEmpty());
            } finally {
                manager.setEnabled(false);
            }
        }
    }

    @Test public void fullInventoryKeepsTheCarriedStackInsteadOfThrowingIt() throws Exception {
        try(AutomationFixture f=new AutomationFixture()){
            RecordingController controller=new RecordingController(f);f.mc.playerController=controller;
            InventoryManagerModule module=new InventoryManagerModule();f.base.modules.registerDynamic(module);
            for(Setting<?> s:module.getSettings()){if(s instanceof RangeSetting)((RangeSetting)s).setRange(0,0);if(s.getRawName().equals("Mode"))((ModeSetting)s).setValue("OpenInv");}
            f.mc.currentScreen=new GuiInventory(f.player);
            for(int slot=0;slot<36;slot++)f.player.inventory.setInventorySlotContents(slot,new ItemStack(Blocks.cobblestone,64));
            f.player.inventory.setItemStack(new ItemStack(Items.diamond_sword));
            module.setEnabled(true);module.tick();
            assertTrue(controller.clicks.isEmpty());
            assertEquals(Items.diamond_sword,f.player.inventory.getItemStack().getItem());
            assertTrue(f.player.droppedStacks.isEmpty());
            f.player.inventory.setInventorySlotContents(9,new ItemStack(Blocks.cobblestone,32));
            f.player.inventory.setItemStack(new ItemStack(Blocks.cobblestone,10));
            controller.clicks.clear();f.player.droppedStacks.clear();f.player.ticksExisted++;module.tick();
            assertEquals(1,controller.clicks.size());
            assertArrayEquals(new int[]{9,0,0},controller.clicks.get(0));
            assertNull(f.player.inventory.getItemStack());
            assertTrue(f.player.droppedStacks.isEmpty());
            assertEquals(42,f.player.inventory.getStackInSlot(9).stackSize);
            module.setEnabled(false);
        }
    }
    @Test public void aClickThatDoesNotMoveTheStackIsNotRepeatedImmediately() throws Exception {
        try(AutomationFixture f=new AutomationFixture()){
            SwallowController controller=new SwallowController(f);f.mc.playerController=controller;
            InventoryManagerModule module=new InventoryManagerModule();f.base.modules.registerDynamic(module);
            dev.vibe.module.impl.client.InventoryEditorModule editor=new dev.vibe.module.impl.client.InventoryEditorModule();
            InventoryLayout layout=editor.getLayout();layout.set(0,InventoryLayout.Type.SWORD);editor.setLayout(layout);f.base.modules.registerDynamic(editor);
            for(Setting<?> s:module.getSettings()){if(s instanceof RangeSetting)((RangeSetting)s).setRange(0,0);if(s.getRawName().equals("Mode"))((ModeSetting)s).setValue("Vanilla");}
            f.player.inventory.setInventorySlotContents(9,new ItemStack(Items.diamond_sword));
            module.setEnabled(true);module.tick();module.tick();
            assertEquals(1,controller.clicks.size());
            assertArrayEquals(new int[]{9,0,2},controller.clicks.get(0));
            assertEquals(Items.diamond_sword,f.player.inventory.getStackInSlot(9).getItem());
            assertFalse("The retry delay must not hold the background inventory", PlayerInventorySession.isBusy());
            module.setEnabled(false);
        }
    }
    @Test public void vanillaModePutsDownAHeldStackBeforeSortingAnythingElse() throws Exception {
        try(AutomationFixture f=new AutomationFixture()){
            RecordingController controller=new RecordingController(f);f.mc.playerController=controller;
            InventoryManagerModule module=new InventoryManagerModule();f.base.modules.registerDynamic(module);
            for(Setting<?> s:module.getSettings()){if(s instanceof RangeSetting)((RangeSetting)s).setRange(0,0);if(s.getRawName().equals("Mode"))((ModeSetting)s).setValue("Vanilla");}
            f.player.inventory.setItemStack(new ItemStack(Items.diamond_sword));
            module.setEnabled(true);module.tick();
            assertEquals(1,controller.clicks.size());
            assertEquals(0,controller.clicks.get(0)[2]);
            assertNull(f.player.inventory.getItemStack());
            assertEquals(Items.diamond_sword,f.player.inventory.getStackInSlot(9).getItem());
            assertNull(f.mc.currentScreen);
            f.player.inventory.setItemStack(new ItemStack(Items.diamond_helmet));
            controller.clicks.clear();f.player.ticksExisted++;module.tick();
            assertEquals(1,controller.clicks.size());
            assertArrayEquals(new int[]{5,0,0},controller.clicks.get(0));
            assertNull(f.player.inventory.getItemStack());
            assertEquals(Items.diamond_helmet,f.player.inventory.armorInventory[3].getItem());
            module.setEnabled(false);
        }
    }
    @Test public void aRefusedDropIsNotRetriedEveryInterval() throws Exception {
        try(AutomationFixture f=new AutomationFixture()){
            SwallowController controller=new SwallowController(f);f.mc.playerController=controller;
            InventoryManagerModule module=new InventoryManagerModule();f.base.modules.registerDynamic(module);
            dev.vibe.module.impl.client.InventoryEditorModule editor=new dev.vibe.module.impl.client.InventoryEditorModule();
            InventoryLayout layout=editor.getLayout();layout.set(40,InventoryLayout.Type.DISK);editor.setLayout(layout);f.base.modules.registerDynamic(editor);
            for(Setting<?> s:module.getSettings()){if(s instanceof RangeSetting)((RangeSetting)s).setRange(0,0);if(s.getRawName().equals("Mode"))((ModeSetting)s).setValue("OpenInv");}
            f.mc.currentScreen=new GuiInventory(f.player);
            f.player.inventory.setInventorySlotContents(9,new ItemStack(Items.record_13));
            module.setEnabled(true);module.tick();
            assertEquals(1,controller.clicks.size());
            assertArrayEquals(new int[]{9,1,4},controller.clicks.get(0));
            f.player.ticksExisted++;module.tick();
            assertEquals(1,controller.clicks.size());
            assertEquals(Items.record_13,f.player.inventory.getStackInSlot(9).getItem());
            module.setEnabled(false);
        }
    }
    private static final class SwallowController extends PlayerControllerMP {
        final List<int[]> clicks=new ArrayList<int[]>();
        SwallowController(AutomationFixture f){super(f.mc,f.queue);}
        @Override public ItemStack windowClick(int window,int slot,int button,int mode,EntityPlayer player){
            clicks.add(new int[]{slot,button,mode});return null;
        }
    }
    @Test public void zeroDelayStillSerializesClicksPerTickButHonorsConfiguredLongDelays()throws Exception{
        try(AutomationFixture f=new AutomationFixture()){
            f.mc.currentScreen=new GuiInventory(f.player);long[] now={1000};ContainerClickDispatcher clicks=new ContainerClickDispatcher(()->now[0]);
            assertTrue(clicks.click(f.player.inventoryContainer,9,0,0,0));assertFalse(clicks.click(f.player.inventoryContainer,10,0,0,0));
            f.player.ticksExisted++;assertTrue(clicks.click(f.player.inventoryContainer,10,0,0,300));
            f.player.ticksExisted++;now[0]+=299;assertFalse(clicks.click(f.player.inventoryContainer,11,0,0,0));
            now[0]++;assertTrue(clicks.click(f.player.inventoryContainer,11,0,0,0));
        }
    }
}
