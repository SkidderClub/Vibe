package dev.vibe.inventory;

import dev.vibe.Vibe;
import dev.vibe.module.impl.world.InventoryManagerModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.network.play.client.C16PacketClientStatus;

/** A bounded player-inventory session shared by automated container actions. */
public final class PlayerInventorySession implements AutoCloseable {
    private static PlayerInventorySession active;
    private final Minecraft mc = Minecraft.getMinecraft();
    private final ContainerClickDispatcher owner;
    private EntityPlayerSP player;
    private Object world;
    private GuiScreen openedScreen;
    private boolean background;
    private boolean closeOnRelease;
    public PlayerInventorySession(ContainerClickDispatcher owner) { this.owner = owner; }
    public boolean open(String mode) { return open(mode, false); }
    public boolean open(String mode, boolean allowCarried) {
        return open(mode, allowCarried, true);
    }

    /**
     * Reserve the existing player inventory for background sorting. The
     * 1.8.9 server applies a close-window packet to its current container,
     * which can already be a chest before the client receives its open packet.
     */
    public boolean openBackground(boolean allowCarried) {
        return open("Silent", allowCarried, false);
    }

    private boolean open(String mode, boolean allowCarried, boolean notifyServer) {
        if (active == this) return valid();
        if (active != null) { if (!active.valid()) active.close(); else return false; }
        if (mc.thePlayer == null || mc.theWorld == null || mc.thePlayer.openContainer != mc.thePlayer.inventoryContainer
                || (!allowCarried && mc.thePlayer.inventory.getItemStack() != null)
                || (mc.currentScreen != null && !(mc.currentScreen instanceof GuiInventory))) return false;
        InventoryManagerModule manager = Vibe.getInstance() == null ? null : Vibe.getInstance().getModuleManager().getModule(InventoryManagerModule.class);
        if (manager != null && manager.isEnabled() && manager.hasPendingInteraction()&&!manager.ownsDispatcher(owner)) return false;
        if (mode.equals("Inventory Only") && !(mc.currentScreen instanceof GuiInventory)) return false;
        player = mc.thePlayer; world = mc.theWorld;
        if (!(mc.currentScreen instanceof GuiInventory)) {
            if (notifyServer) {
                player.sendQueue.addToSendQueue(new C16PacketClientStatus(C16PacketClientStatus.EnumState.OPEN_INVENTORY_ACHIEVEMENT));
                closeOnRelease = true;
            }
            if (mode.equals("Open Inventory")) {
                openedScreen = new GuiInventory(player); mc.displayGuiScreen(openedScreen);
            } else background = true;
        }
        active = this; return true;
    }
    public boolean valid() {
        return active == this && mc == Minecraft.getMinecraft() && player == mc.thePlayer && world == mc.theWorld
                && player.openContainer == player.inventoryContainer
                && (background ? mc.currentScreen == null : mc.currentScreen instanceof GuiInventory)
                && (openedScreen == null || mc.currentScreen == openedScreen);
    }
    public static boolean isBusy() {
        if (active != null && !active.valid()) active.close();
        return active != null;
    }
    static boolean owns(ContainerClickDispatcher dispatcher) {
        return isBusy() && active.owner == dispatcher;
    }
    @Override public void close() {
        if (active != this) return;
        boolean closeWindow = closeOnRelease && valid() && player.inventory.getItemStack() == null;
        active = null;
        if (closeWindow) player.closeScreen();
        player = null; world = null; openedScreen = null; background = false; closeOnRelease = false;
    }
}
