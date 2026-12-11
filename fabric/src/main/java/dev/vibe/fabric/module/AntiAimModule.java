package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;

/** Port of Legacy's AntiAimModule: fallback yaw/pitch generators yielding to combat/world rotations. */
public final class AntiAimModule {
    private static final String OWNER = "antiaim";

    public final Option yaw = Option.choice("Yaw", "Backwards", "Disabled", "Backwards", "Spin", "Random");
    public final Option pitch = Option.choice("Pitch", "Down",
            "Disabled", "Down", "Up", "Down Headless", "Up Headless", "Spin", "Random");
    public final Option spinSpeed = Option.decimal("Spin Speed", 10.0, 1.0, 180.0, 0.5)
            .when(() -> yaw.value().equals("Spin") || pitch.value().equals("Spin"));
    public final Option pauseFor = Option.multi("Pause For",
            List.of("NotWhileBow", "NotWhilePot"), List.of("NotWhileBow", "NotWhilePot"));

    public final Module module = Modules.toggle("AntiAim", "Movement",
            "Adjust yaw and pitch; other rotation modules always take priority", false,
            yaw, pitch, spinSpeed, pauseFor);

    private boolean wasEnabled;
    private float spinYaw;
    private float spinPitch;

    public void tick(Minecraft client) {
        if (!module.active()) {
            if (wasEnabled) {
                wasEnabled = false;
                MoveFix.release(OWNER);
            }
            return;
        }
        if (!wasEnabled) {
            wasEnabled = true;
            spinYaw = random(4f, 150f);
            spinPitch = random(4f, 150f);
        }
        LocalPlayer p = client.player;
        if (!MovementSupport.playing(client) || p.isPassenger() || VibeFabric.CAMERA.flying()
                || MoveFix.hasOtherRotationOwner(OWNER)) {
            MoveFix.release(OWNER);
            return;
        }
        if (pauseForHeldItem(client, p)) {
            MoveFix.discardOwnedState(OWNER);
            return;
        }
        if (yaw.value().equals("Disabled") && pitch.value().equals("Disabled")) {
            MoveFix.release(OWNER);
            return;
        }
        float y = p.getYRot();
        float x = p.getXRot();
        switch (yaw.value()) {
            case "Backwards" -> y -= 180f;
            case "Spin" -> y = spinYaw = (spinYaw + (float) spinSpeed.decimal() + random(0f, 0.2f)) % 360f;
            case "Random" -> y = random(0f, 360f);
            default -> { }
        }
        switch (pitch.value()) {
            case "Down" -> x = 90f;
            case "Up" -> x = -90f;
            case "Down Headless" -> x = -90f;
            case "Up Headless" -> x = 90f;
            case "Spin" -> {
                spinPitch = (spinPitch + (float) spinSpeed.decimal() + random(0f, 0.2f)) % 179f;
                x = spinPitch - 90f;
            }
            case "Random" -> x = random(0f, 179.9f) - 90f;
            default -> { }
        }
        MoveFix.requestFallback(p, OWNER, y, x);
    }

    private boolean pauseForHeldItem(Minecraft client, LocalPlayer player) {
        ItemStack held = player.getMainHandItem();
        ItemStack using = player.getUseItem();
        Item item = held.getItem();
        return pauseFor.selected("NotWhilePot") && (item instanceof PotionItem || using.getItem() instanceof PotionItem)
                || pauseFor.selected("NotWhileBow") && item instanceof BowItem
                && (player.isUsingItem() || client.options.keyUse.isDown());
    }

    private static float random(float min, float max) {
        return min + ThreadLocalRandom.current().nextFloat() * (max - min);
    }
}
