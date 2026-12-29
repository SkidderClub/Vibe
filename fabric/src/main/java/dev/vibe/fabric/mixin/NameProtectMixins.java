package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.vibe.fabric.module.NameProtect;
import java.util.List;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.renderer.blockentity.AbstractSignRenderer;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Names are replaced where they are drawn. Modules keep reading what the server sent.

@Mixin(Hud.class)
abstract class NameProtectHudMixin {
    @ModifyExpressionValue(method = "extractTitle", at = {
            @At(value = "FIELD", target = "Lnet/minecraft/client/gui/Hud;title:Lnet/minecraft/network/chat/Component;"),
            @At(value = "FIELD", target = "Lnet/minecraft/client/gui/Hud;subtitle:Lnet/minecraft/network/chat/Component;")
    })
    private Component vibe$protectTitle(Component text) { return NameProtect.shown(text); }

    @ModifyExpressionValue(method = "extractOverlayMessage", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/Hud;overlayMessageString:Lnet/minecraft/network/chat/Component;"))
    private Component vibe$protectActionBar(Component text) { return NameProtect.shown(text); }

    @ModifyExpressionValue(method = "extractSelectedItemName", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;getHoverName()Lnet/minecraft/network/chat/Component;"))
    private Component vibe$protectItemName(Component text) { return NameProtect.shown(text); }

    @ModifyExpressionValue(method = "displayScoreboardSidebar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/scores/Objective;getDisplayName()Lnet/minecraft/network/chat/Component;"))
    private Component vibe$protectSidebarTitle(Component text) { return NameProtect.shown(text); }

    @ModifyExpressionValue(method = "lambda$displayScoreboardSidebar$1", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/scores/PlayerTeam;formatNameForTeam(Lnet/minecraft/world/scores/Team;Lnet/minecraft/network/chat/Component;)Lnet/minecraft/network/chat/MutableComponent;"))
    private net.minecraft.network.chat.MutableComponent vibe$protectSidebarRow(net.minecraft.network.chat.MutableComponent text) {
        return NameProtect.shown(text) instanceof net.minecraft.network.chat.MutableComponent name ? name : text;
    }
}

@Mixin(BossHealthOverlay.class)
abstract class NameProtectBossBarMixin {
    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/LerpingBossEvent;getName()Lnet/minecraft/network/chat/Component;"))
    private Component vibe$protectBossBar(Component text) { return NameProtect.shown(text); }
}

@Mixin(AbstractContainerScreen.class)
abstract class NameProtectContainerMixin {
    @ModifyExpressionValue(method = "extractLabels", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;title:Lnet/minecraft/network/chat/Component;"))
    private Component vibe$protectContainerTitle(Component text) { return NameProtect.shown(text); }
}

@Mixin(InventoryScreen.class)
abstract class NameProtectInventoryMixin {
    @ModifyExpressionValue(method = "extractLabels", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/screens/inventory/InventoryScreen;title:Lnet/minecraft/network/chat/Component;"))
    private Component vibe$protectContainerTitle(Component text) { return NameProtect.shown(text); }
}

@Mixin(MerchantScreen.class)
abstract class NameProtectMerchantMixin {
    @ModifyExpressionValue(method = "extractLabels", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/screens/inventory/MerchantScreen;title:Lnet/minecraft/network/chat/Component;"))
    private Component vibe$protectContainerTitle(Component text) { return NameProtect.shown(text); }
}

@Mixin(Screen.class)
abstract class NameProtectTooltipMixin {
    @ModifyReturnValue(method = "getTooltipFromItem", at = @At("RETURN"))
    private static List<Component> vibe$protectTooltip(List<Component> lines) { return NameProtect.shown(lines); }
}

@Mixin(DeathScreen.class)
abstract class NameProtectDeathMixin {
    @ModifyVariable(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;<init>(Lnet/minecraft/network/chat/Component;)V", shift = At.Shift.AFTER),
            argsOnly = true)
    private Component vibe$protectCause(Component text) { return NameProtect.shown(text); }
}

@Mixin(value = EntityRenderer.class, priority = 1100)
abstract class NameProtectNameTagMixin {
    @Inject(method = "extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V",
            at = @At("RETURN"))
    private void vibe$protectNameTag(Entity entity, EntityRenderState state, float partialTick,
                                     double nameDistance, double scoreDistance, CallbackInfo ci) {
        if (state.nameTag != null) state.nameTag = NameProtect.shown(state.nameTag);
    }
}

@Mixin(DisplayRenderer.TextDisplayRenderer.class)
abstract class NameProtectTextDisplayMixin {
    @ModifyVariable(method = "splitLines", at = @At("HEAD"), argsOnly = true)
    private Component vibe$protectHologram(Component text) { return NameProtect.shown(text); }
}

@Mixin(AbstractSignRenderer.class)
abstract class NameProtectSignMixin {
    @ModifyArg(method = "lambda$submitSignText$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Font;split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;"))
    private FormattedText vibe$protectSign(FormattedText text) {
        return text instanceof Component component ? NameProtect.shown(component) : text;
    }
}
