package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Option;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.EntityHitResult;

/** Performs a normal entity interaction when the selected entity is under the crosshair. */
public final class InteractAura {
    public final Option targets = Option.multi("Targets", List.of("Villagers", "Animals", "Vehicles", "Armor Stands"), List.of("Villagers"));
    public final Option range = Option.decimal("Range", 3, .5, 6, .05);
    public final Option delay = Option.number("Delay (ms)", 350, 200, 2000, 50);
    public final Option emptyHand = Option.toggle("Empty Hand Only", true);
    public final Option once = Option.toggle("Once Per Target", true);
    public final Modules.Module module = Modules.toggle("Interact Aura", "World",
            "Interact with selected entities under the crosshair within normal reach", false, targets, range, delay, emptyHand, once);

    private LocalPlayer owner;
    private Entity lastTarget;
    private long nextAttempt;

    public void tick(Minecraft client, boolean vanillaUseBusy) {
        var player = client.player;
        if (owner != player || !module.active()) {
            owner = player;
            lastTarget = null;
            nextAttempt = 0;
        }
        if (!module.active() || player == null || client.level == null || client.gameMode == null || client.gui.screen() != null
                || !player.isAlive() || player.isSpectator() || client.getCameraEntity() != player
                || !client.isWindowActive() || !client.mouseHandler.isMouseGrabbed()) return;

        if (!(client.hitResult instanceof EntityHitResult cached) || !matches(cached.getEntity())) {
            lastTarget = null;
            return;
        }
        var entity = cached.getEntity();
        if (once.on() && entity == lastTarget || vanillaUseBusy || player.isUsingItem() || player.isHandsBusy()
                || client.options.keyUse.isDown() || client.options.keyAttack.isDown()
                || emptyHand.on() && !player.getMainHandItem().isEmpty()) return;

        long now = System.nanoTime();
        if (now < nextAttempt) return;
        double allowedReach = Math.min(range.decimal(), player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE));
        if (!(player.raycastHitResult(1, player) instanceof EntityHitResult hit) || hit.getEntity() != entity
                || player.getEyePosition().distanceToSqr(hit.getLocation()) > allowedReach * allowedReach) return;

        lastTarget = entity;
        nextAttempt = now + delay.number() * 1_000_000L;
        var result = client.gameMode.interact(player, entity, hit, InteractionHand.MAIN_HAND);
        if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.PREDICTED)
            player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
    }

    private boolean matches(Entity entity) {
        if (!entity.isAlive() || !entity.isPickable()) return false;
        return switch (entity) {
            case AbstractVillager ignored -> targets.selected("Villagers");
            case Animal ignored -> targets.selected("Animals");
            case AbstractBoat ignored -> targets.selected("Vehicles");
            case AbstractMinecart ignored -> targets.selected("Vehicles");
            case ArmorStand ignored -> targets.selected("Armor Stands");
            default -> false;
        };
    }
}
