package dev.vibe.fabric.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.AnimationSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;

/** Cosmetic only. Neither selecting the pose nor inspecting invokes an item action. */
public final class KnifeView {
    private static final float SCALE = .0108f, BLEND_TICKS = 3, COMBO_TICKS = 16;
    private static KnifeType type = KnifeType.BUTTERFLY;
    private static KnifeMotion.Clip clip;
    private static boolean inspecting, backhand;
    private static float time, previousTime, use, previousUse;
    /** The pose shown when the current clip took over, and how far it has faded. */
    private static float[] from;
    private static float fade = 1, previousFade = 1;
    private static LivingEntity.SwingDescription lastSwing;
    private static int sinceSlash, inspections;
    private static InteractionHand knifeHand;
    private static Item held;
    private static int slot;

    private KnifeView() { }

    public static boolean inspecting() { return inspecting; }

    public static void tick(Minecraft client) {
        var visual = VibeFabric.MODULES.visuals;
        var toggle = visual.knifeInspect.enabled();
        var player = client.player;
        var settings = visual.animation;
        InteractionHand hand = null;
        if (player != null && visual.animations.active() && client.options.getCameraType().isFirstPerson()) {
            if (AnimationSettings.COUNTER_STRIKE.equals(settings.styleFor(player.getMainHandItem()))) hand = InteractionHand.MAIN_HAND;
            else if (AnimationSettings.COUNTER_STRIKE.equals(settings.styleFor(player.getOffhandItem()))) hand = InteractionHand.OFF_HAND;
        }
        previousTime = time;
        previousUse = use;
        previousFade = fade;
        Item item = hand == null ? null : player.getItemInHand(hand).getItem();
        int selected = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : -1;
        var chosen = KnifeType.of(settings.knife.getValue());
        if (item != held || hand != knifeHand || selected != slot || chosen != type) {
            held = item;
            slot = selected;
            knifeHand = hand;
            type = chosen;
            use = previousUse = 0;
            from = null;
            fade = previousFade = 1;
            play(KnifeMotion.of(type).draw(), false);
            sinceSlash = 100;
        }
        if (hand == null) {
            inspecting = false;
            if (visual.knifeInspect.active()) toggle.set("Off");
            return;
        }
        if (client.isPaused()) return;
        var set = KnifeMotion.of(type);
        float rate = settings.animationSpeed.getFloat();
        boolean screen = client.gui.screen() != null;
        boolean using = !screen && client.options.keyUse.isDown() && player.getOffhandItem().isEmpty();
        use = Math.clamp(use + (using ? .4f : -.22f) * rate, 0, 1);
        fade = Math.min(1, fade + rate / BLEND_TICKS);
        if (clip != null) {
            time += rate;
            if (previousTime >= clip.length()) {
                if (inspecting) toggle.set("Off");
                inspecting = false;
                clip = null;
            }
        }
        sinceSlash++;
        var swing = player.getCurrentSwing();
        // Every swing gets its own description, also when it restarts one that is still running.
        boolean started = swing != null && swing != lastSwing && swing.hand() == hand;
        lastSwing = swing;
        if (started) {
            backhand = sinceSlash < COMBO_TICKS && !backhand;
            sinceSlash = 0;
            change(backhand ? set.backhand() : set.slash(), false);
        }
        boolean busy = started || using || screen || player.isUsingItem();
        if (inspecting && (busy || !visual.knifeInspect.active())) {
            toggle.set("Off");
            change(null, false);
        } else if (!inspecting && visual.knifeInspect.active() && !screen) {
            // A press during a slash or while using an item is dropped, not queued.
            if (busy || clip == set.slash() || clip == set.backhand()) toggle.set("Off");
            else change(inspection(set, settings), true);
        }
    }

    private static KnifeMotion.Clip inspection(KnifeMotion.Set set, AnimationSettings settings) {
        var clips = set.inspects();
        if (clips.length == 1) return clips[0];
        return switch (settings.butterflyInspect.getValue()) {
            case "Classic" -> clips[0];
            case "Flourish" -> clips[1];
            default -> clips[inspections++ % clips.length];
        };
    }

    /** Take over from whatever is on screen right now. */
    private static void change(KnifeMotion.Clip next, boolean inspect) {
        float[] target = next == null ? KnifeMotion.of(type).ready() : next.at(0);
        from = KnifeMotion.near(pose(1), target);
        fade = previousFade = 0;
        play(next, inspect);
    }

    private static void play(KnifeMotion.Clip next, boolean inspect) {
        clip = next;
        time = previousTime = 0;
        inspecting = inspect;
    }

    private static float[] pose(float partial) {
        var set = KnifeMotion.of(type);
        float[] pose = clip == null ? set.ready() : clip.at(previousTime + partial * (time - previousTime));
        float weight = previousFade + partial * (fade - previousFade);
        if (from != null && weight < 1) pose = KnifeMotion.blend(from, pose, weight);
        float push = previousUse + partial * (use - previousUse);
        if (push > 0) pose = KnifeMotion.blend(KnifeMotion.near(pose, set.stab()), set.stab(), push);
        return pose;
    }

    public static void submit(AvatarRenderState avatar, FirstPersonHandsAndItemsRenderState hands,
                              InteractionHand hand, PoseStack pose, SubmitNodeCollector submits, int light,
                              float partial, AnimationSettings settings) {
        boolean main = hand == InteractionHand.MAIN_HAND;
        HumanoidArm arm = main ? avatar.mainArm : avatar.mainArm.getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        var shown = KnifeType.of(settings.knife.getValue());
        float[] grip = hand == knifeHand && shown == type ? pose(partial) : KnifeMotion.of(shown).ready();
        float breathe = .006f * (float)Math.sin(avatar.ageInTicks * .1f), drift = .004f * (float)Math.sin(avatar.ageInTicks * .063f);
        pose.pushPose();
        try {
            pose.translate(side * settings.offsetX.getFloat(), settings.offsetY.getFloat() + breathe, settings.offsetZ.getFloat());
            float left = grip[KnifeMotion.LEFT];
            if (left > .01f && main && hands.offHandItem.isEmpty() && !avatar.isInvisible) {
                pose.pushPose();
                pose.translate(-side * (.30f + .22f * (1 - left)), -.30f - .55f * (1 - left) - breathe * 1.5f, -.80f);
                forearm(pose, submits, avatar, arm.getOpposite(), -side, light, 10, -6);
                pose.popPose();
            }
            pose.translate(side * (grip[KnifeMotion.X] + drift), grip[KnifeMotion.Y], grip[KnifeMotion.Z]);
            if (!avatar.isInvisible) forearm(pose, submits, avatar, arm, side, light, grip[KnifeMotion.ARM], grip[KnifeMotion.FOREARM]);
            // The handle crosses the fist just in front of the knuckles.
            float front = grip[KnifeMotion.FRONT];
            pose.translate(-side * .07f * front, .026f + .035f * front, .022f + .10f * front);
            pose.rotateDegrees(Axis.YP, side * grip[KnifeMotion.TURN]);
            pose.rotateDegrees(Axis.ZP, side * grip[KnifeMotion.TILT]);
            pose.rotateDegrees(Axis.XP, grip[KnifeMotion.ROLL]);
            pose.scale(side * SCALE, SCALE, SCALE);
            float spin = grip[KnifeMotion.SPIN];
            pose.translate(-(shown.gripX + (shown.spinX - shown.gripX) * spin), -(shown.gripY + (shown.spinY - shown.gripY) * spin), 0);
            shown.model().submit(pose, submits, light, KnifeSkin.of(settings.knifeSkin.getValue()), grip[KnifeMotion.BLADE], grip[KnifeMotion.BITE]);
        } finally { pose.popPose(); }
    }

    private static void forearm(PoseStack pose, SubmitNodeCollector submits, AvatarRenderState state, HumanoidArm arm,
                                float side, int light, float swing, float twist) {
        AvatarRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(state);
        var skin = state.skin.body().texturePath();
        pose.pushPose();
        try {
            // Rotate the forearm about the grip. Undo the model's shoulder pivot and default arm splay.
            pose.rotateDegrees(Axis.ZP, side * (41 + swing));
            pose.rotateDegrees(Axis.XP, -44);
            pose.rotateDegrees(Axis.YP, side * (12 + twist));
            pose.scale(.86f, 1.18f, .86f);
            pose.translate(side * .056f, -.526f, 0);
            pose.rotateDegrees(Axis.ZP, -side * 5.72958f);
            pose.translate(side * 5 / 16f, -2 / 16f, 0);
            if (arm == HumanoidArm.RIGHT) renderer.submitRightHand(pose, submits, light, skin, state.showRightSleeve);
            else renderer.submitLeftHand(pose, submits, light, skin, state.showLeftSleeve);
        } finally { pose.popPose(); }
    }
}
