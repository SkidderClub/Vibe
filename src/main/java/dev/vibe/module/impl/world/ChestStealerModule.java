package dev.vibe.module.impl.world;

import dev.vibe.features.FeatureModule;
import dev.vibe.inventory.ContainerClickDispatcher;
import dev.vibe.inventory.InventoryLayout;
import dev.vibe.module.Category;
import dev.vibe.module.Module;
import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.RangeSetting;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.GuiOpenEvent;
import org.lwjgl.input.Keyboard;

/** Delayed chest looter which retains only items Inventory Manager considers useful. */
public final class ChestStealerModule extends Module {

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Default", "Default", "Advanced"));
    private final BooleanSetting silent = addSetting(new BooleanSetting("Silent", false));
    private final BooleanSetting smart = addSetting(new BooleanSetting("Smart", true));
    private final RangeSetting startDelay = addSetting(new RangeSetting("Start Delay (ms)", 100.0D, 220.0D, 0.0D, 2500.0D, 10.0D));
    private final RangeSetting stealDelay = addSetting(new RangeSetting("Steal Delay (ms)", 70.0D, 125.0D, 0.0D, 1500.0D, 5.0D,
            () -> mode.is("Default")));
    private final BooleanSetting autoClose = addSetting(new BooleanSetting("Auto Close", true));
    private final BooleanSetting titleCheck = addSetting(new BooleanSetting("Title Check", true));
    private final RangeSetting closeDelay = addSetting(new RangeSetting("Close Delay (ms)", 120.0D, 260.0D, 0.0D, 2500.0D, 10.0D,
            () -> autoClose.isEnabled()));
    private final ModeSetting selection = addSetting(new ModeSetting("Selection", "Random", () -> mode.is("Default"), "Random", "Left To Right"));
    private final RangeSetting advancedSpeed = addSetting(new RangeSetting("Cursor Speed", 175.0D, 260.0D, 25.0D, 900.0D, 5.0D,
            () -> mode.is("Advanced")));
    private final ChestAura aura = new ChestAura(this);

    private final Minecraft minecraft = Minecraft.getMinecraft();
    private final Random random = new Random();
    private EntityPlayerSP silentPlayer;
    private WorldClient silentWorld;
    private GuiChest silentScreen;
    private ContainerChest window;
    private ItemStack[] lootBeforeClick;
    private float lootProgress = -1F;
    private long nextAction;
    private long emptySince;
    private long closeAt;
    private float cursorX;
    private float cursorY;
    private float lastCursorTravel;
    private boolean cursorReady;
    private final ContainerClickDispatcher clicks = new ContainerClickDispatcher(System::currentTimeMillis,
            container -> silentWindow() == container);

    public ChestStealerModule() {
        super("ChestStealer", "Loot useful items and optionally open nearby chests", Category.WORLD, Keyboard.KEY_NONE);
    }

    public void tick() {
        if (silentWindow() == null) releaseSilentScreen();
        if (!isEnabled() || dev.vibe.module.impl.meme.RewoundPitModule.reservesActions()) {
            revealSilentScreen();
            reset();
            return;
        }
        if (!silent.isEnabled()) revealSilentScreen();
        ContainerChest chest = activeChest();
        if (chest == null) {
            revealSilentScreen();
            reset();
            return;
        }
        long now = System.currentTimeMillis();
        if (window != chest) {
            reset();
            window = chest;
            lootBeforeClick = new ItemStack[chestSlotCount(chest)];
            nextAction = now + pick(startDelay);
        }
        List<Slot> candidates = wantedSlots(chest);
        updateProgress(chest, candidates);
        if (now < nextAction) return;
        ItemStack carried = minecraft.thePlayer.inventory.getItemStack();
        if (carried != null) {
            // The previous take left a stack on the cursor. Put it into the
            // player inventory before shift-clicking anything else.
            int place = placeCarried(chest, carried);
            if (place < 0) {
                revealSilentScreen();
                return;
            }
            long interval = mode.is("Advanced") ? advancedDelay(null) : pick(stealDelay);
            if (!clicks.click(chest, place, 0, 0, interval)) return;
            nextAction = now + interval;
            return;
        }
        candidates.removeIf(slot -> placeCarried(chest, slot.getStack()) < 0);
        if (candidates.isEmpty()) {
            if (emptySince == 0L) {emptySince = now;closeAt=now+pick(closeDelay);}
            if (autoClose.isEnabled() && now >= closeAt) {
                releaseSilentScreen();
                minecraft.thePlayer.closeScreen();
                reset();
            } else if (!autoClose.isEnabled()) {
                revealSilentScreen();
            }
            return;
        }
        emptySince = 0L;
        Slot selected = mode.is("Advanced") ? advanceCursor(candidates) : selectDefault(candidates);
        if (selected == null) return;
        long interval = mode.is("Advanced") ? advancedDelay(selected) : pick(stealDelay);
        ItemStack before = selected.getStack().copy();
        if (!clicks.click(chest, selected.slotNumber, 0, 1, interval)) return;
        ItemStack tracked = lootBeforeClick[selected.slotNumber];
        if (tracked == null || !sameItem(tracked, before) || tracked.stackSize < before.stackSize) {
            lootBeforeClick[selected.slotNumber] = before;
        }
        // One shift-click per dispatched vanilla input interval prevents a
        // chest transaction burst under strict click-window validation.
        nextAction = now + interval;
    }

    @Override
    protected void onDisable() {
        aura.clearPending();
        revealSilentScreen();
        reset();
    }

    public void applyRotation() { if (isEnabled()) aura.aim(); }
    public void afterWalking() { if (isEnabled()) aura.open(); }

    <T extends dev.vibe.setting.Setting<?>> T auraSetting(T setting) { return addSetting(setting); }

    public void onGuiOpening(GuiOpenEvent event) {
        GuiScreen requested = event.gui;
        if (requested == null) return;
        if (silentWindow() != null) {
            if (requested instanceof GuiInventory) {
                event.gui = releaseSilentScreen();
                return;
            }
            if (!(requested instanceof GuiChest) && minecraft.thePlayer.inventory.getItemStack() == null) {
                releaseSilentScreen();
                minecraft.thePlayer.closeScreen();
            }
        }
        if (!isEnabled() || !silent.isEnabled() || minecraft.currentScreen != null || minecraft.theWorld == null
                || minecraft.thePlayer == null || !minecraft.thePlayer.isEntityAlive() || minecraft.thePlayer.isSpectator()
                || minecraft.thePlayer.inventory.getItemStack() != null || !(requested instanceof GuiChest)
                || dev.vibe.module.impl.meme.RewoundPitModule.reservesActions()) return;
        GuiChest gui = (GuiChest) requested;
        if (!(gui.inventorySlots instanceof ContainerChest) || gui.inventorySlots == minecraft.thePlayer.openContainer
                || !eligibleTitle((ContainerChest) gui.inventorySlots)) return;
        // NetHandlerPlayClient assigns the server's window ID after displayGUIChest returns.
        silentScreen = gui;
        silentPlayer = minecraft.thePlayer;
        silentWorld = minecraft.theWorld;
        silentPlayer.openContainer = gui.inventorySlots;
        event.gui = null;
    }

    private ContainerChest silentWindow() {
        return silentScreen != null && silentPlayer == minecraft.thePlayer && silentWorld == minecraft.theWorld
                && silentPlayer.isEntityAlive() && silentPlayer.openContainer == silentScreen.inventorySlots
                ? (ContainerChest) silentScreen.inventorySlots : null;
    }

    private GuiChest releaseSilentScreen() {
        GuiChest screen = silentWindow() == null ? null : silentScreen;
        silentPlayer = null;
        silentWorld = null;
        silentScreen = null;
        return screen;
    }

    private void revealSilentScreen() {
        GuiChest screen = releaseSilentScreen();
        if (screen != null && minecraft.currentScreen == null) minecraft.displayGuiScreen(screen);
    }

    private ContainerChest activeChest() {
        if (minecraft.thePlayer == null || minecraft.theWorld == null) return null;
        if (minecraft.currentScreen == null) {
            ContainerChest chest = silentWindow();
            return chest != null && eligibleTitle(chest) ? chest : null;
        }
        if (!(minecraft.currentScreen instanceof GuiChest) || !(minecraft.thePlayer.openContainer instanceof ContainerChest)) return null;
        ContainerChest chest = (ContainerChest) minecraft.thePlayer.openContainer;
        return ((GuiChest) minecraft.currentScreen).inventorySlots == chest && eligibleTitle(chest) ? chest : null;
    }

    private boolean eligibleTitle(ContainerChest chest) {
        return !titleCheck.isEnabled() || hasVanillaChestTitle(chest);
    }

    /** Title check deliberately accepts any title containing "chest". */
    private boolean hasVanillaChestTitle(ContainerChest chest) {
        IInventory inventory = chest.getLowerChestInventory();
        return inventory != null && inventory.getDisplayName() != null && inventory.getDisplayName().getUnformattedText()
                .toLowerCase(java.util.Locale.ROOT).contains("chest");
    }

    private List<Slot> wantedSlots(ContainerChest chest) {
        List<Slot> result = new ArrayList<Slot>();
        boolean check = smart.isEnabled();
        EnumMap<InventoryLayout.Type, Slot> equipment = new EnumMap<>(InventoryLayout.Type.class);
        InventoryManagerModule manager = check ? FeatureModule.module(InventoryManagerModule.class) : null;
        InventoryLayout layout = check ? InventoryManagerModule.layout() : null;
        int chestSlots = lootBeforeClick.length;
        for (int index = 0; index < chestSlots; index++) {
            Slot slot = chest.getSlot(index);
            ItemStack stack = slot.getStack();
            if (stack == null || check && !InventoryManagerModule.wantsChestLoot(
                    stack, minecraft.thePlayer.inventoryContainer, layout, manager)) continue;
            InventoryLayout.Type type = check ? InventoryManagerModule.lootEquipmentType(stack) : null;
            if (type == null) {
                result.add(slot);
            } else {
                Slot other = equipment.get(type);
                if (other == null || InventoryManagerModule.score(stack) > InventoryManagerModule.score(other.getStack())) {
                    equipment.put(type, slot);
                }
            }
        }
        result.addAll(equipment.values());
        return result;
    }

    private void updateProgress(ContainerChest chest, List<Slot> wanted) {
        int looted = 0;
        for (int index = 0; index < lootBeforeClick.length; index++) {
            ItemStack before = lootBeforeClick[index];
            if (before == null) continue;
            ItemStack current = chest.getSlot(index).getStack();
            looted += sameItem(before, current) ? Math.max(0, before.stackSize - current.stackSize) : before.stackSize;
        }
        int remaining = 0;
        for (Slot slot : wanted) remaining += slot.getStack().stackSize;
        int total = looted + remaining;
        lootProgress = total == 0 ? -1F : looted / (float) total;
    }

    private static boolean sameItem(ItemStack first, ItemStack second) {
        return ItemStack.areItemsEqual(first, second) && ItemStack.areItemStackTagsEqual(first, second);
    }

    /** Player-side slot that can take the carried stack without swapping another item onto the cursor. */
    private int placeCarried(ContainerChest chest, ItemStack carried) {
        int chestSlots = chestSlotCount(chest);
        int merge = -1;
        for (int index = chestSlots; index < chest.inventorySlots.size(); index++) {
            Slot slot = chest.getSlot(index);
            if (!dev.vibe.inventory.CursorClicks.canPlace(slot, carried)) continue;
            if (!slot.getHasStack()) return index;
            if (merge < 0) merge = index;
        }
        return merge;
    }

    private static int chestSlotCount(ContainerChest chest) {
        return chest.getLowerChestInventory().getSizeInventory() / 9 * 9;
    }

    private Slot selectDefault(List<Slot> candidates) {
        if (selection.is("Random")) return candidates.get(random.nextInt(candidates.size()));
        return java.util.Collections.min(candidates, java.util.Comparator.comparingInt(slot -> slot.slotNumber));
    }

    private Slot advanceCursor(List<Slot> candidates) {
        if (!cursorReady) {
            cursorX = 88.0F;
            cursorY = 88.0F;
            cursorReady = true;
        }
        Slot nearest = null;
        float closest = Float.MAX_VALUE;
        for (Slot slot : candidates) {
            float dx = slot.xDisplayPosition + 8 - cursorX;
            float dy = slot.yDisplayPosition + 8 - cursorY;
            float distance = dx * dx + dy * dy;
            if (distance < closest) { closest = distance; nearest = slot; }
        }
        if (nearest != null) {
            lastCursorTravel = (float) Math.sqrt(closest);
            cursorX = nearest.xDisplayPosition + 8;
            cursorY = nearest.yDisplayPosition + 8;
        }
        return nearest;
    }

    private long advancedDelay(Slot target) {
        double speed = (advancedSpeed.getMin() + advancedSpeed.getMax()) * 0.5D;
        return Math.max(18L, Math.round(1000.0D * Math.max(4.0F, lastCursorTravel) / speed));
    }

    public float getLootHudProgress() { return isEnabled() && window != null && window == activeChest() ? lootProgress : -1F; }
    public boolean shouldDrawCursor() { return isEnabled() && mode.is("Advanced") && window != null && cursorReady; }
    public float getCursorX() { return cursorX; }
    public float getCursorY() { return cursorY; }

    private long pick(RangeSetting setting) {
        int minimum = setting.getMinInt();
        int maximum = setting.getMaxInt();
        return minimum + (maximum <= minimum ? 0 : random.nextInt(maximum - minimum + 1));
    }

    private void reset() {
        window = null;
        lootBeforeClick = null;
        lootProgress = -1F;
        nextAction = 0L;
        emptySince = 0L;
        cursorReady = false;
        lastCursorTravel = 0.0F;
        clicks.reset();
    }
}
