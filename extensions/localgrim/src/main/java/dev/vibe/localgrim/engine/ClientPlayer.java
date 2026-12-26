package dev.vibe.localgrim.engine;

import ac.grim.grimac.platform.api.entity.GrimEntity;
import ac.grim.grimac.platform.api.player.BlockTranslator;
import ac.grim.grimac.platform.api.player.PlatformInventory;
import ac.grim.grimac.platform.api.player.PlatformPlayer;
import ac.grim.grimac.platform.api.sender.Sender;
import ac.grim.grimac.platform.api.world.PlatformChunk;
import ac.grim.grimac.platform.api.world.PlatformWorld;
import ac.grim.grimac.utils.math.Location;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;

/** The local player behind Grim's platform interface. State is copied on the client thread for Grim's threads. */
final class ClientPlayer implements PlatformPlayer, PlatformInventory {
    /** Grim may look and alert, but never move the player or hold back a packet. */
    private static final Set<String> PERMISSIONS = Set.of("grim.alerts", "grim.verbose", "grim.nosetback", "grim.nomodifypacket");
    private static final int INVENTORY = 36, OFFHAND = 40;

    private record State(RegistryAccess registries, net.minecraft.world.item.ItemStack[] items, int selected, String menu,
                         String world, Vector3d position, float yaw, float pitch, GameMode gameMode, boolean dead) { }

    final GrimSession session;
    private final User user;
    private final PlatformWorld world = new World();
    private volatile State state;

    ClientPlayer(GrimSession session, User user) {
        this.session = session;
        this.user = user;
    }

    void update(Minecraft client) {
        LocalPlayer player = client.player;
        var inventory = player.getInventory();
        var items = new net.minecraft.world.item.ItemStack[OFFHAND + 1];
        for (int slot = 0; slot < items.length; slot++) items[slot] = inventory.getItem(slot).copy();
        state = new State(player.registryAccess(), items, inventory.getSelectedSlot(), menu(player),
                player.level().dimension().identifier().toString(), new Vector3d(player.getX(), player.getY(), player.getZ()),
                player.getYRot(), player.getXRot(),
                client.gameMode == null ? GameMode.SURVIVAL : GameMode.getById(client.gameMode.getPlayerMode().getId()),
                player.isDeadOrDying());
    }

    /** False until the world is loaded. Grim leaves the inventory alone while it has no platform player. */
    boolean ready() { return state != null; }

    int ping() { return session.transactionPing(); }

    // Container names follow Bukkit, which is what Grim compares them with.
    private static String menu(LocalPlayer player) {
        AbstractContainerMenu menu = player.containerMenu;
        if (menu instanceof InventoryMenu) return "CRAFTING";
        try {
            String name = BuiltInRegistries.MENU.getKey(menu.getType()).getPath();
            return switch (name) {
                case "generic_9x3" -> "CHEST";
                case "generic_9x4" -> "PLAYER";
                case "generic_3x3" -> "DISPENSER";
                default -> name;
            };
        } catch (UnsupportedOperationException creative) {
            return player.isCreative() ? "CREATIVE" : menu.getClass().getSimpleName();
        }
    }

    private ItemStack item(int slot) {
        State now = state;
        if (now == null || slot < 0 || slot >= now.items.length || now.items[slot].isEmpty()) return ItemStack.EMPTY;
        ByteBuf buffer = Unpooled.buffer();
        try {
            net.minecraft.world.item.ItemStack.STREAM_CODEC.encode(new RegistryFriendlyByteBuf(buffer, now.registries), now.items[slot]);
            return PacketWrapper.createUniversalPacketWrapper(buffer).readItemStack();
        } finally { buffer.release(); }
    }

    @Override public ItemStack getItemInHand() { return state == null ? ItemStack.EMPTY : item(state.selected); }
    @Override public ItemStack getItemInOffHand() { return item(OFFHAND); }
    @Override public ItemStack getStack(int bukkitSlot, int vanillaSlot) { return item(bukkitSlot); }
    @Override public ItemStack getHelmet() { return item(INVENTORY + 3); }
    @Override public ItemStack getChestplate() { return item(INVENTORY + 2); }
    @Override public ItemStack getLeggings() { return item(INVENTORY + 1); }
    @Override public ItemStack getBoots() { return item(INVENTORY); }

    @Override public ItemStack[] getContents() {
        var contents = new ItemStack[OFFHAND + 1];
        for (int slot = 0; slot < contents.length; slot++) contents[slot] = item(slot);
        return contents;
    }

    @Override public String getOpenInventoryKey() { return state == null ? "CRAFTING" : state.menu; }

    @Override public void sendMessage(Component message) {
        State now = state;
        if (now == null) return;
        ByteBuf buffer = Unpooled.buffer();
        try {
            PacketWrapper.createUniversalPacketWrapper(buffer).writeComponent(message);
            session.output().alert(ComponentSerialization.TRUSTED_STREAM_CODEC.decode(new RegistryFriendlyByteBuf(buffer, now.registries)));
        } finally { buffer.release(); }
    }

    @Override public void sendMessage(String message) { session.output().note(message); }
    @Override public void kickPlayer(String reason) { session.output().note("Grim would have kicked you: " + reason); }

    @Override public boolean hasPermission(String permission) { return PERMISSIONS.contains(permission); }
    @Override public boolean hasPermission(String permission, boolean fallback) { return hasPermission(permission); }
    @Override public UUID getUniqueId() { return user.getUUID(); }
    @Override public String getName() { return user.getName(); }
    @Override public boolean isOnline() { return session.channel.isOpen(); }
    @Override public boolean isExternalPlayer() { return false; }
    @Override public PlatformInventory getInventory() { return this; }
    @Override public Vector3d getPosition() { return state == null ? Vector3d.zero() : state.position; }
    @Override public GameMode getGameMode() { return state == null ? GameMode.SURVIVAL : state.gameMode; }
    @Override public boolean isDead() { return state != null && state.dead; }
    @Override public Object getNative() { return this; }
    @Override public PlatformWorld getWorld() { return world; }
    @Override public BlockTranslator getBlockTranslator() { return BlockTranslator.IDENTITY; }
    @Override public Sender getSender() { return ClientPlatform.SENDERS.wrap(this); }

    @Override public Location getLocation() {
        Vector3d at = getPosition();
        return new Location(world, at.getX(), at.getY(), at.getZ(), state == null ? 0 : state.yaw, state == null ? 0 : state.pitch);
    }

    @Override public double distanceSquared(double x, double y, double z) { return getPosition().distanceSquared(new Vector3d(x, y, z)); }

    // Grim changes nothing about the player.
    @Override public GrimEntity getVehicle() { return null; }
    @Override public void setGameMode(GameMode gameMode) { }
    @Override public void resyncSharedFlags() { }
    @Override public void updateInventory() { }
    @Override public void sendPluginMessage(String channel, byte[] message) { }
    @Override public boolean eject() { return false; }
    @Override public CompletableFuture<Boolean> teleportAsync(Location location) { return CompletableFuture.completedFuture(false); }

    /** Grim tracks blocks from packets. The platform world is only asked for its name. */
    private final class World implements PlatformWorld {
        @Override public String getName() { return state == null ? "world" : state.world; }
        @Override public UUID getUID() { return null; }
        @Override public boolean isLoaded() { return ready(); }
        @Override public boolean isChunkLoaded(int x, int z) { return false; }
        @Override public WrappedBlockState getBlockAt(int x, int y, int z) { throw new UnsupportedOperationException(); }
        @Override public PlatformChunk getChunkAt(int x, int z) { throw new UnsupportedOperationException(); }
    }
}
