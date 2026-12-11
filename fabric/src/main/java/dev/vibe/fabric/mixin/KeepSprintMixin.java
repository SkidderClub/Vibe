package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class KeepSprintMixin {
    @WrapOperation(method = "causeExtraKnockback", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/Vec3;multiply(DDD)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 vibe$keepSpeed(Vec3 motion, double x, double y, double z, Operation<Vec3> multiply) {
        return vibe$active() && VibeFabric.MODULES.keepSprintSpeed.on() ? motion : multiply.call(motion, x, y, z);
    }

    @WrapOperation(method = "causeExtraKnockback", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;setSprinting(Z)V"))
    private void vibe$keepSprint(Player player, boolean sprint, Operation<Void> setSprinting) {
        if (sprint || !vibe$active() || !VibeFabric.MODULES.keepSprintReset.on()) setSprinting.call(player, sprint);
    }

    @Unique
    private boolean vibe$active() {
        var client = Minecraft.getInstance();
        var modules = VibeFabric.MODULES;
        return (Object)this == client.player && modules.keepSprint.active()
                && (!modules.keepSprintGround.on() || client.player.onGround());
    }
}
