package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.MovementModules;
import dev.vibe.fabric.rotation.MoveFix;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @Shadow protected int sprintTriggerTime;

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void vibe$creativeFlight(CallbackInfo ci) {
        VibeFabric.MODULES.movement.fly.beforeInput((LocalPlayer)(Object)this);
    }

    @Inject(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/ClientInput;tick()V",
            shift = At.Shift.AFTER))
    private void vibe$movementModules(CallbackInfo ci) {
        var player = (LocalPlayer)(Object)this;
        Input sampledKeys = player.input.keyPresses;
        VibeFabric.MODULES.movement.input(player);
        VibeFabric.MODULES.combat.input(player);
        VibeFabric.MODULES.world.scaffoldAndBlockIn.input(player);
        VibeFabric.MODULES.world.bed.input(player);
        MoveFix.applyMovement(player, sampledKeys);
        // Jump League wades through water, sprinting there would make the player swim.
        boolean wades = player.isInWater() && VibeFabric.MODULES.movement.jumpLeague.running();
        if (wades) sprintTriggerTime = 0;
        if (!wades && VibeFabric.MODULES.sprint.active() && MoveFix.forwardImpulse(player, player.input.hasForwardImpulse())
                && !player.isShiftKeyDown() && !player.horizontalCollision && MoveFix.permitsSprint(player)) player.setSprinting(true);
        if (VibeFabric.MODULES.fastLadder.active()) vibe$fastLadder(player);
    }

    @Inject(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;aiStep()V"))
    private void vibe$scaffoldSprint(CallbackInfo ci) {
        VibeFabric.MODULES.world.scaffoldAndBlockIn.beforeTravel((LocalPlayer)(Object)this);
    }

    @Unique
    private void vibe$fastLadder(LocalPlayer player) {
        var client = Minecraft.getInstance();
        var modules = VibeFabric.MODULES;
        if (client.gui.screen() != null || !client.mouseHandler.isMouseGrabbed() || player.isPassenger()
                || !player.isAlive() || VibeFabric.CAMERA.flying() || !player.onClimbable()) return;
        int interval = modules.ladderMode.value().equals("Pulse") ? modules.ladderInterval.number() : 1;
        if (player.tickCount % interval != 0) return;
        Input keys = player.input.keyPresses;
        float forward = MoveFix.resolvedVector(player, player.input.getMoveVector()).y;
        boolean descending = keys.shift() || forward < 0;
        boolean ascending = !descending && (forward > 0 || keys.jump());
        if (!descending && !ascending) return;
        double extra = descending ? -Math.max(0, modules.ladderDown.decimal() - (keys.shift() ? 0 : .15))
                : Math.max(0, modules.ladderUp.decimal() - .2);
        if (extra == 0) return;
        if (MovementModules.loaded(player, player.getBoundingBox())) {
            player.move(MoverType.SELF, new Vec3(0, extra * interval, 0));
        }
    }

    @Inject(method = "sendIsSprintingIfNeeded", at = @At("HEAD"))
    private void vibe$leftClickSprint(CallbackInfo ci) {
        VibeFabric.MODULES.combat.leftClicker.beforeSendSprint((LocalPlayer)(Object)this);
    }

    @Inject(method = "sendPosition", at = @At("HEAD"))
    private void vibe$beforeSendPosition(CallbackInfo ci) {
        VibeFabric.MODULES.combat.critAndReset.beforeWalking((LocalPlayer)(Object)this);
        VibeFabric.MODULES.movement.fly.beforeWalking();
        VibeFabric.MODULES.movement.noFall.beforeSendPosition((LocalPlayer) (Object) this);
    }

    @ModifyExpressionValue(method = "sendPosition", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;onGround()Z"))
    private boolean vibe$sendOnGround(boolean original) {
        boolean ground = VibeFabric.MODULES.combat.critAndReset.overridePacketOnGround(original);
        return VibeFabric.MODULES.movement.noFall.packetOnGround((LocalPlayer) (Object) this, ground);
    }

    @Inject(method = "sendPosition", at = @At("TAIL"))
    private void vibe$afterSendPosition(CallbackInfo ci) {
        VibeFabric.MODULES.combat.critAndReset.afterWalking();
        VibeFabric.MODULES.movement.fly.afterWalking();
        VibeFabric.MODULES.movement.noFall.afterSendPosition();
    }

    @ModifyExpressionValue(method = "sendPosition", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getY()D"))
    private double vibe$rewoundCriticalY(double original) {
        return VibeFabric.MODULES.combat.critAndReset.packetY(original);
    }

    @ModifyExpressionValue(method = "sendPosition", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;position()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 vibe$rewoundCriticalPosition(Vec3 original) {
        return new Vec3(original.x, VibeFabric.MODULES.combat.critAndReset.packetY(original.y), original.z);
    }

    @WrapMethod(method = "move")
    private void vibe$movementMove(MoverType type, Vec3 movement, Operation<Void> vanilla) {
        var player = (LocalPlayer) (Object) this;
        var move = VibeFabric.MODULES.movement;
        Vec3 adjusted = type == MoverType.SELF ? move.fly.move(player,
                move.speed.move(player, move.jesus.move(player, movement))) : movement;
        double beforeY = player.getBoundingBox().minY;
        if (type == MoverType.SELF) move.step.beforeMove(player, adjusted);
        try {
            vanilla.call(type, adjusted);
        } finally {
            if (type == MoverType.SELF) {
                move.speed.afterMove(player, adjusted, beforeY);
                move.step.afterMove(player);
            }
        }
    }

    @Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
    private void vibe$cancelPhasePush(double x, double z, CallbackInfo ci) {
        if (VibeFabric.MODULES.movement.phase.cancelPush((LocalPlayer) (Object) this)
                || VibeFabric.MODULES.client.chatterPhase.cancelPush(this)) ci.cancel();
    }

    @ModifyExpressionValue(method = "sendPosition", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getYRot()F"))
    private float vibe$sendYaw(float original) {
        return MoveFix.angles((LocalPlayer) (Object) this).yaw();
    }

    @ModifyExpressionValue(method = "sendPosition", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getXRot()F"))
    private float vibe$sendPitch(float original) {
        return MoveFix.angles((LocalPlayer) (Object) this).pitch();
    }

    @ModifyExpressionValue(method = "applyInput", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/ClientInput;getMoveVector()Lnet/minecraft/world/phys/Vec2;"))
    private Vec2 vibe$moveInRequestedDirection(Vec2 original) {
        return MoveFix.resolvedVector((LocalPlayer) (Object) this, original);
    }

    @ModifyExpressionValue(method = "modifyInput", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;itemUseSpeedMultiplier()F"))
    private float vibe$itemUseMovement(float original) {
        return VibeFabric.MODULES.noSlow.multiplier((LocalPlayer)(Object)this, original);
    }
    @ModifyExpressionValue(method = {"canStartSprinting", "shouldStopRunSprinting", "shouldStopSwimSprinting"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/ClientInput;hasForwardImpulse()Z"))
    private boolean vibe$sprintDirection(boolean forward) {
        var player = (LocalPlayer)(Object)this;
        return MoveFix.forwardImpulse(player, forward) && MoveFix.permitsSprint(player);
    }

    /** Sprinting along a wall depends on the direction the player really moves in. */
    @ModifyExpressionValue(method = "isHorizontalCollisionMinor", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getYRot()F"))
    private float vibe$collisionYaw(float original) {
        return MoveFix.movementYaw((LocalPlayer) (Object) this, original);
    }

    @WrapOperation(method = "pick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;pick(DFZ)Lnet/minecraft/world/phys/HitResult;"))
    private static HitResult vibe$blockRaycast(Entity view, double distance, float partial, boolean fluids, Operation<HitResult> vanilla) {
        if (view instanceof LocalPlayer player) {
            var rotation = MoveFix.raycast(player);
            if (rotation != null) {
                Vec3 eyes = view.getEyePosition(partial);
                Vec3 end = eyes.add(Vec3.directionFromRotation(rotation.pitch(), rotation.yaw()).scale(distance));
                return view.level().clip(new ClipContext(eyes, end, ClipContext.Block.OUTLINE,
                        fluids ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE, view));
            }
        }
        return vanilla.call(view, distance, partial, fluids);
    }

    @WrapOperation(method = "pick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getViewVector(F)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 vibe$entityRaycast(Entity view, float partial, Operation<Vec3> vanilla) {
        var rotation = view instanceof LocalPlayer player ? MoveFix.raycast(player) : null;
        return rotation == null ? vanilla.call(view, partial) : Vec3.directionFromRotation(rotation.pitch(), rotation.yaw());
    }
}
