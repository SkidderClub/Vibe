package dev.vibe.gambling;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.extension.HeldStyle;
import dev.vibe.fabric.module.AnimationSettings;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.setting.ModeSetting;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The CounterStrike style of the Animations module: swords become knives and the bow a gun. */
final class WeaponSettings implements HeldStyle {
    static final String COUNTER_STRIKE = "CounterStrike";
    static final WeaponSettings INSTANCE = new WeaponSettings(() -> VibeFabric.MODULES.visuals.animation);

    private final Supplier<AnimationSettings> animation;

    final List<Option> options = new ArrayList<>();
    final ModeSetting knife = addSetting(new ModeSetting("Knife", "Butterfly", this::knifeStyle, KnifeType.labels()));
    private final Map<Weapon, ModeSetting> skins = new LinkedHashMap<>();
    { addSkins(KnifeType.values()); }
    final ModeSetting butterflyInspect = addSetting(new ModeSetting("Butterfly Inspect", "Both",
            () -> knifeStyle() && knife.is("Butterfly"), "Both", "Classic", "Flourish"));
    final ModeSetting gun = addSetting(new ModeSetting("Bow Weapon", "Rifle", this::gunStyle, GunType.labels()));
    { addSkins(GunType.values()); }
    final Option inspect = Option.action("Inspect Key", InputConstants.KEY_V, () -> {
        KnifeView.inspect();
        GunView.inspect();
    }).when(() -> knifeStyle() || gunStyle());
    { options.add(inspect); }

    WeaponSettings(Supplier<AnimationSettings> animation) { this.animation = animation; }

    private ModeSetting addSetting(ModeSetting setting) {
        options.add(Option.legacy(setting));
        return setting;
    }

    AnimationSettings animation() { return animation.get(); }

    /** Offers the skins won in the casino. Call before a config loads, or it cannot restore the chosen one. */
    void offerSkins(Collection<String> won) {
        skins.forEach((weapon, setting) -> setting.replaceModes(weapon.skins(won)));
    }

    /** Every weapon wears its own skin. Only the one in use is shown. */
    private void addSkins(Weapon... weapons) {
        for (var weapon : weapons) skins.put(weapon, addSetting(new ModeSetting(weapon.label() + " Skin", "Vanilla", () -> uses(weapon), "Vanilla")));
    }

    ModeSetting skinSetting(Weapon weapon) { return skins.get(weapon); }
    KnifeSkin skin(Weapon weapon) { return KnifeSkin.of(skins.get(weapon).getValue()); }

    /** Whether this weapon is the one shown for its item. */
    boolean uses(Weapon weapon) {
        return weapon instanceof KnifeType ? knifeStyle() && knife.is(weapon.label()) : gunStyle() && gun.is(weapon.label());
    }

    void use(Weapon weapon) { (weapon instanceof KnifeType ? knife : gun).setValue(weapon.label()); }

    boolean knifeStyle() { return animation.get().uses("Swords", COUNTER_STRIKE); }
    boolean gunStyle() { return animation.get().uses("Bow", COUNTER_STRIKE); }
    boolean knifeFor(ItemStack stack) { return stack.is(ItemTags.SWORDS) && knifeStyle(); }
    boolean gunFor(ItemStack stack) { return stack.is(Items.BOW) && gunStyle(); }

    @Override public String name() { return COUNTER_STRIKE; }
    @Override public List<String> items() { return List.of("Swords", "Bow"); }

    @Override public void submit(ItemStack stack, AvatarRenderState avatar, FirstPersonHandsAndItemsRenderState hands, InteractionHand hand,
                                 PoseStack pose, SubmitNodeCollector submits, int light, float partial) {
        if (gunFor(stack)) GunView.submit(avatar, hands, hand, pose, submits, light, partial);
        else KnifeView.submit(avatar, hands, hand, pose, submits, light, partial);
    }
}
