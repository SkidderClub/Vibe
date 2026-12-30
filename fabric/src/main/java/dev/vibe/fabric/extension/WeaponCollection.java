package dev.vibe.fabric.extension;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.module.Modules.Option;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/** Weapons and gloves won in Slots. CustomModelRenderer shows them while its Weapon Skins are set to Slots. */
public interface WeaponCollection {
    /** The module that shows the collection. */
    interface Host {
        /** Whether the settings of the collection are listed. */
        boolean selected();
        /** Whether the collection is on screen. */
        boolean active();
        /** Switches to the collection, for items put on from the inventory. */
        void show();
    }

    /** Hands the collection to its module and returns the settings to list there. */
    List<Option> connect(Host host);

    /** Whether this item is drawn by {@link #submit} instead of the game. */
    boolean replaces(ItemStack stack);

    /** Draws the first-person hand and its item. */
    void submit(ItemStack stack, AvatarRenderState avatar, FirstPersonHandsAndItemsRenderState hands, InteractionHand hand,
                PoseStack pose, SubmitNodeCollector submits, int light, float partial);

    /** Draws the glove over a first-person arm. The pose is that of the arm, with its hand ten pixels down the Y axis. */
    void submitGlove(HumanoidArm arm, boolean slim, PoseStack pose, SubmitNodeCollector submits, int light);

    /** Draws both gloves on the player's own body. */
    void submitGloves(PlayerModel body, AvatarRenderState avatar, PoseStack pose, SubmitNodeCollector submits, int light);

    Screen openInventory(Screen parent);
}
