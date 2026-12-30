package dev.vibe.gambling;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.extension.WeaponCollection;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.game.slots.WeaponCase;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.NumberSetting;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What was won in Slots, as shown by CustomModelRenderer: swords become knives, the bow a gun, and the hands wear gloves. */
final class WeaponSettings implements WeaponCollection {
    static final String VANILLA = "Vanilla", NONE = "None";
    static final WeaponSettings INSTANCE = new WeaponSettings();

    /** CustomModelRenderer, or null while its extension is missing. */
    private Host host;
    private Set<String> won = Set.of();

    final List<Option> options = new ArrayList<>();
    final ModeSetting knife = addSetting(new ModeSetting("Knife", "Butterfly", this::selected, choices(VANILLA, Weapon.Kind.KNIFE)));
    private final Map<Weapon, ModeSetting> skins = new LinkedHashMap<>();
    { addSkins(KnifeType.values()); }
    final ModeSetting butterflyInspect = addSetting(new ModeSetting("Butterfly Inspect", "Both",
            () -> uses(KnifeType.BUTTERFLY), "Both", "Classic", "Flourish"));
    final ModeSetting gun = addSetting(new ModeSetting("Bow Weapon", VANILLA, this::selected, choices(VANILLA, Weapon.Kind.GUN)));
    { addSkins(GunType.values()); }
    final ModeSetting gloves = addSetting(new ModeSetting("Gloves", NONE, this::selected, choices(NONE, Weapon.Kind.GLOVES)));
    { addSkins(GloveType.values()); }
    private final BooleanSupplier held = () -> selected() && (!knife.is(VANILLA) || !gun.is(VANILLA));
    final NumberSetting speed = addSetting(new NumberSetting("Weapon Speed", 1, .1, 4, .1, held::getAsBoolean));
    final NumberSetting offsetX = addSetting(new NumberSetting("Weapon X Offset", 0, -1, 1, .01, held::getAsBoolean));
    final NumberSetting offsetY = addSetting(new NumberSetting("Weapon Y Offset", 0, -1, 1, .01, held::getAsBoolean));
    final NumberSetting offsetZ = addSetting(new NumberSetting("Weapon Z Offset", 0, -1, 1, .01, held::getAsBoolean));
    final Option inspect = Option.action("Inspect Key", InputConstants.KEY_V, () -> {
        KnifeView.inspect();
        GunView.inspect();
    }).when(held);
    final Option inventory = Option.action("Open Inventory", InputConstants.UNKNOWN.getValue(), () -> {
        var client = Minecraft.getInstance();
        client.gui.setScreen(openInventory(client.gui.screen()));
    }).when(this::selected);
    { options.add(inspect); options.add(inventory); }

    private ModeSetting addSetting(ModeSetting setting) {
        options.add(Option.legacy(setting));
        return setting;
    }
    private NumberSetting addSetting(NumberSetting setting) {
        options.add(Option.legacy(setting));
        return setting;
    }

    @Override public List<Option> connect(Host module) {
        host = module;
        return options;
    }
    /** Whether a module is there to show the collection. */
    boolean connected() { return host != null; }
    private boolean selected() { return host != null && host.selected(); }
    boolean active() { return host != null && host.active(); }

    private String[] choices(String none, Weapon.Kind kind) {
        var names = new ArrayList<>(List.of(none));
        // The field is still empty while the settings are created.
        Set<String> owned = won == null ? Set.of() : won;
        for (var weapon : Weapon.all()) if (weapon.kind() == kind && weapon.available(owned)) names.add(weapon.label());
        return names.toArray(String[]::new);
    }

    /** Offers what was won in the casino. Call before a config loads, or it cannot restore the chosen ones. */
    void offerSkins(Collection<String> owned) {
        won = Set.copyOf(owned);
        knife.replaceModes(List.of(choices(VANILLA, Weapon.Kind.KNIFE)));
        gun.replaceModes(List.of(choices(VANILLA, Weapon.Kind.GUN)));
        gloves.replaceModes(List.of(choices(NONE, Weapon.Kind.GLOVES)));
        skins.forEach((weapon, setting) -> setting.replaceModes(weapon.skins(won)));
    }
    Set<String> won() { return won; }

    /** Every weapon wears its own skin. Only the one in use is shown. */
    private void addSkins(Weapon... weapons) {
        for (var weapon : weapons) skins.put(weapon, addSetting(new ModeSetting(weapon.label() + " Skin", VANILLA, () -> uses(weapon), VANILLA)));
    }

    ModeSetting skinSetting(Weapon weapon) { return skins.get(weapon); }
    KnifeSkin skin(Weapon weapon) { return KnifeSkin.of(skins.get(weapon).getValue()); }
    private ModeSetting choice(Weapon.Kind kind) {
        return switch (kind) { case KNIFE -> knife; case GUN -> gun; case GLOVES -> gloves; };
    }

    /** Whether this weapon is the one chosen for its item. */
    boolean uses(Weapon weapon) { return selected() && choice(weapon.kind()).is(weapon.label()); }

    /** Whether exactly this finish is worn, also while the module is off. */
    boolean equipped(WeaponCase.Item item) {
        return choice(item.weapon().kind()).is(item.weapon().label()) && skinSetting(item.weapon()).is(item.skin().label());
    }
    /** What is worn in this slot, or null for the game's own look. */
    WeaponCase.Item equipped(Weapon.Kind kind) {
        for (var weapon : Weapon.all()) if (weapon.kind() == kind && choice(kind).is(weapon.label())) return new WeaponCase.Item(weapon, skin(weapon));
        return null;
    }

    /** Puts the finish on its weapon, takes that weapon and shows the collection. */
    void equip(WeaponCase.Item item) {
        skinSetting(item.weapon()).setValue(item.skin().label());
        choice(item.weapon().kind()).setValue(item.weapon().label());
        if (host != null) host.show();
    }
    void remove(Weapon.Kind kind) { choice(kind).setValue(kind == Weapon.Kind.GLOVES ? NONE : VANILLA); }

    boolean knifeFor(ItemStack stack) { return stack.is(ItemTags.SWORDS) && active() && !knife.is(VANILLA); }
    boolean gunFor(ItemStack stack) { return stack.is(Items.BOW) && active() && !gun.is(VANILLA); }

    @Override public boolean replaces(ItemStack stack) { return knifeFor(stack) || gunFor(stack); }

    @Override public void submit(ItemStack stack, AvatarRenderState avatar, FirstPersonHandsAndItemsRenderState hands, InteractionHand hand,
                                 PoseStack pose, SubmitNodeCollector submits, int light, float partial) {
        if (gunFor(stack)) GunView.submit(avatar, hands, hand, pose, submits, light, partial);
        else KnifeView.submit(avatar, hands, hand, pose, submits, light, partial);
    }

    private GloveType glove() {
        return active() && !gloves.is(NONE) ? GloveType.of(gloves.getValue()) : null;
    }

    @Override public void submitGlove(HumanoidArm arm, boolean slim, PoseStack pose, SubmitNodeCollector submits, int light) {
        var glove = glove();
        if (glove == null) return;
        var skin = skin(glove);
        GloveModel.draw(glove, arm == HumanoidArm.RIGHT, slim, pose, (mesh, at) -> mesh.submit(at, submits, light, skin));
    }

    @Override public void submitGloves(PlayerModel body, AvatarRenderState avatar, PoseStack pose, SubmitNodeCollector submits, int light) {
        if (glove() == null) return;
        body.setupAnim(avatar);
        boolean slim = avatar.skin.model() == net.minecraft.world.entity.player.PlayerModelType.SLIM;
        for (var arm : HumanoidArm.values()) {
            var part = arm == HumanoidArm.RIGHT ? body.rightArm : body.leftArm;
            pose.pushPose();
            try {
                part.translateAndRotate(pose);
                submitGlove(arm, slim, pose, submits, light);
            } finally { pose.popPose(); }
        }
    }

    @Override public Screen openInventory(Screen parent) { return new InventoryScreen(parent); }
}
