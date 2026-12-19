package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.List;
import java.util.IdentityHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;

/** Shared entity filter used by Fabric combat, movement and ESP modules. */
public final class TargetsModule {
    public final Option players = Option.toggle("Players", true);
    public final Option mobs = Option.toggle("Mobs", false);
    public final Option animals = Option.toggle("Animals", false);
    public final Option invisibles = Option.toggle("Invisibles", false);
    public final Option antiBot = Option.multi("AntiBot",
            List.of("No Movement", "Smaller Player Size", "Invalid Health", "Invalid Position", "Invalid Rotation"),
            List.of("Invalid Health", "Invalid Position", "Invalid Rotation"));
    private final IdentityHashMap<Player, Movement> movement = new IdentityHashMap<>();
    private net.minecraft.client.multiplayer.ClientLevel observedWorld;

    private static final class Movement {
        net.minecraft.world.phys.Vec3 lastPosition;
        boolean moved;

        Movement(Player player) { lastPosition = player.position(); }

        void observe(Player player) {
            var position = player.position();
            if (finite(position) && finite(lastPosition) && position.distanceToSqr(lastPosition) > 1e-8) moved = true;
            lastPosition = position;
        }
    }
    public final Option ignoreTeammates = Option.toggle("Ignore Teammates", false);
    public final Option teammateDetection = Option.choice("Teammate Detection", "Scoreboard",
            "Auto", "Name Color", "Chestplate", "Scoreboard").when(ignoreTeammates::on);
    public final Option simulateHealth = Option.toggle("Simulate Health", false);
    public final HealthSimulation simulation = new HealthSimulation(simulateHealth);

    public float health(LivingEntity entity) {
        return simulation.health(entity);
    }

    public float absorption(Player player) {
        return simulation.absorption(player);
    }

    public final Option shield = Option.toggle("Shield Blocking Support", false);
    public final Option targetArea = Option.toggle("Target Area", false);
    public final Option displayTargetArea = Option.toggle("Display Target Area", false).when(targetArea::on);
    public final Option invertArea = Option.toggle("Invert Target Area", false).when(targetArea::on);
    public final Option pos1X = Option.number("Pos1 X", 0, -30000000, 30000000, 1).when(targetArea::on);
    public final Option pos1Y = Option.number("Pos1 Y", 0, -64, 320, 1).when(targetArea::on);
    public final Option pos1Z = Option.number("Pos1 Z", 0, -30000000, 30000000, 1).when(targetArea::on);
    public final Option pos2X = Option.number("Pos2 X", 0, -30000000, 30000000, 1).when(targetArea::on);
    public final Option pos2Y = Option.number("Pos2 Y", 255, -64, 320, 1).when(targetArea::on);
    public final Option pos2Z = Option.number("Pos2 Z", 0, -30000000, 30000000, 1).when(targetArea::on);

    public final Module module = new Module("Targets", "Combat", "Choose which entities combat and ESP use", null,
            List.of(players, mobs, animals, invisibles, antiBot, ignoreTeammates, teammateDetection, shield, simulateHealth,
                    targetArea, displayTargetArea, invertArea, pos1X, pos1Y, pos1Z, pos2X, pos2Y, pos2Z));

    public void setCorner(int corner, BlockPos pos) {
        (corner == 1 ? pos1X : pos2X).set(Integer.toString(pos.getX()));
        (corner == 1 ? pos1Y : pos2Y).set(Integer.toString(pos.getY()));
        (corner == 1 ? pos1Z : pos2Z).set(Integer.toString(pos.getZ()));
    }

    public AABB targetAreaBounds() {
        return new AABB(
                Math.min(pos1X.number(), pos2X.number()),
                Math.min(pos1Y.number(), pos2Y.number()),
                Math.min(pos1Z.number(), pos2Z.number()),
                Math.max(pos1X.number(), pos2X.number()) + 1.0,
                Math.max(pos1Y.number(), pos2Y.number()) + 1.0,
                Math.max(pos1Z.number(), pos2Z.number()) + 1.0);
    }

    public boolean inTargetArea(double x, double y, double z) {
        if (!targetArea.on() && !RewoundPitModule.forcesTargetArea()) return true;
        return inConfiguredTargetArea(x,y,z);
    }

    public boolean inConfiguredTargetArea(double x, double y, double z) {
        AABB bounds = targetAreaBounds();
        boolean inside = x >= bounds.minX && x < bounds.maxX
                && y >= bounds.minY && y < bounds.maxY
                && z >= bounds.minZ && z < bounds.maxZ;
        return invertArea.on() ? !inside : inside;
    }

    static boolean facingShield(net.minecraft.world.entity.Entity entity) {
        var self = Minecraft.getInstance().player;
        if (self == null || !(entity instanceof Player other) || !other.isUsingItem()
                || !other.getUseItem().is(Items.SHIELD)) return false;
        var look = other.getLookAngle();
        return look.x * (self.getX() - other.getX()) + look.z * (self.getZ() - other.getZ()) > 0;
    }

    public boolean waitForShield(net.minecraft.world.entity.Entity entity) {
        return shield.on() && facingShield(entity);
    }

    public boolean canTarget(LivingEntity entity) {
        if (RewoundPitModule.reservesActions()) return false;
        if (entity == null || !entity.isAlive() || entity.isRemoved()) return false;
        var client = Minecraft.getInstance();
        if (entity == client.player) return false;
        if (!inTargetArea(entity.getX(), entity.getY(), entity.getZ())) return false;
        if (!invisibles.on() && entity.isInvisible()) return false;
        if (entity instanceof Player other) {
            if (!players.on()) return false;
            if (isBot(other)) return false;
            if (!VibeFabric.MODULES.friends.shouldAttack(other)) return false;
            return !ignoreTeammates.on() || !isTeammate(other);
        }
        if (entity instanceof Enemy) return mobs.on();
        return entity instanceof Animal && animals.on();
    }

    public boolean canVisualize(LivingEntity entity) {
        if (entity == null || !entity.isAlive() || entity.isRemoved()) return false;
        if (!invisibles.on() && entity.isInvisible()) return false;
        if (entity instanceof Player player) return players.on() && (player == Minecraft.getInstance().player || !isBot(player));
        if (entity instanceof Enemy) return mobs.on();
        return entity instanceof Animal && animals.on();
    }

    public void tick(Minecraft client) {
        if (observedWorld != client.level) {
            movement.clear();
            observedWorld = client.level;
        }
        if (client.level == null || !antiBot.selected("No Movement")) {
            movement.clear();
            return;
        }
        movement.keySet().removeIf(player -> player.isRemoved() || client.level.getEntity(player.getId()) != player);
        for (Player player : client.level.players()) if (player != client.player)
            movement.computeIfAbsent(player, Movement::new).observe(player);
    }

    public boolean isBot(Player player) {
        if (player == null || player == Minecraft.getInstance().player) return false;
        if (antiBot.selected("Invalid Health") && (!Float.isFinite(player.getHealth()) || !Float.isFinite(player.getMaxHealth())
                || !Float.isFinite(player.getAbsorptionAmount()) || player.getMaxHealth() <= 0 || player.getHealth() < 0
                || player.getHealth() > player.getMaxHealth() + .001f || player.getAbsorptionAmount() < 0)) return true;
        var box = player.getBoundingBox();
        if (antiBot.selected("Invalid Position") && (!finite(player.position()) || !finite(player.getDeltaMovement())
                || !Double.isFinite(box.minX) || !Double.isFinite(box.maxX) || !Double.isFinite(box.minY) || !Double.isFinite(box.maxY)
                || !Double.isFinite(box.minZ) || !Double.isFinite(box.maxZ) || box.getXsize() <= 0 || box.getYsize() <= 0 || box.getZsize() <= 0
                || !Float.isFinite(player.getScale()) || player.getScale() <= 0)) return true;
        if (antiBot.selected("Invalid Rotation") && (!Float.isFinite(player.getYRot()) || !Float.isFinite(player.getXRot())
                || Math.abs(player.getXRot()) > 90.001f)) return true;
        // Scale is independent of crouching, swimming, and other legitimate pose changes.
        if (antiBot.selected("Smaller Player Size") && player.getScale() < 1 - 1e-5f) return true;
        if (antiBot.selected("No Movement")) {
            if (observedWorld != Minecraft.getInstance().level) tick(Minecraft.getInstance());
            Movement state = movement.computeIfAbsent(player, Movement::new);
            state.observe(player);
            return !state.moved;
        }
        return false;
    }

    private static boolean finite(net.minecraft.world.phys.Vec3 position) {
        return Double.isFinite(position.x) && Double.isFinite(position.y) && Double.isFinite(position.z);
    }

    public boolean isTeammate(Player other) {
        var client = Minecraft.getInstance();
        var self = client.player;
        if (self == null || other == null) return false;
        String mode = teammateDetection.value();
        if ("Scoreboard".equals(mode)) {
            Team mine = self.getTeam();
            return mine != null && mine.isAlliedTo(other.getTeam());
        }
        if ("Chestplate".equals(mode)) {
            int color = chestplateColor(self, false);
            return color != 0 && color == chestplateColor(other, false);
        }
        if ("Auto".equals(mode)) {
            int dyed = chestplateColor(self, true);
            if (dyed != 0 && dyed == chestplateColor(other, true)) return true;
            Team mine = self.getTeam();
            if (mine != null && mine.isAlliedTo(other.getTeam())) return true;
        }
        int mine = nameColor(self.getDisplayName());
        return mine != 0 && mine == nameColor(other.getDisplayName());
    }

    public int teamColor(Player player) {
        if (player == null) return 0;
        String mode = teammateDetection.value();
        if ("Chestplate".equals(mode)) return chestplateColor(player, false);
        if ("Auto".equals(mode)) {
            int dyed = chestplateColor(player, true);
            if (dyed != 0) return dyed;
        }
        if ("Scoreboard".equals(mode) || "Auto".equals(mode)) {
            if (player.getTeam() instanceof PlayerTeam team) {
                var color = team.getColor();
                if (color.isPresent()) return 0xFF000000 | (color.get().rgb() & 0xFFFFFF);
            }
        }
        return nameColor(player.getDisplayName());
    }

    public void render() {
        if (!targetArea.on() || !displayTargetArea.on()) return;
        int outline = invertArea.on() ? 0xD8FF6B6B : 0xD84CC9F0;
        int fill = invertArea.on() ? 0x26FF6B6B : 0x264CC9F0;
        Gizmos.cuboid(targetAreaBounds(), GizmoStyle.strokeAndFill(outline, 2.0f, fill));
    }

    private static int chestplateColor(Player player, boolean dyedOnly) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.isEmpty() || !chest.is(Items.LEATHER_CHESTPLATE)) return 0;
        var dyed = chest.get(DataComponents.DYED_COLOR);
        if (dyed == null) return dyedOnly ? 0 : 0xFFA06540;
        return 0xFF000000 | (dyed.rgb() & 0xFFFFFF);
    }

    private static int nameColor(Component component) {
        if (component == null) return 0;
        var styleColor = component.getStyle().getColor();
        if (styleColor != null) return 0xFF000000 | (styleColor.getValue() & 0xFFFFFF);
        for (Component sibling : component.getSiblings()) {
            int found = nameColor(sibling);
            if (found != 0) return found;
        }
        return 0;
    }
}
