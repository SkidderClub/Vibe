package dev.vibe.fabric.screen;

import com.mojang.authlib.GameProfile;
import dev.vibe.fabric.VibeFabric;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntPredicate;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.phys.EntityHitResult;

public final class ForegroundEffectsSmoke {
    private ForegroundEffectsSmoke() {}

    public static void verify(ClientGameTestContext context) {
        var modules = VibeFabric.MODULES;
        var visuals = modules.visuals;
        var strafe = modules.movement.targetStrafe;
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("fill 20 -59 26 42 -59 42 minecraft:polished_deepslate");
            server.runCommand("fill 20 -58 39 42 -51 39 minecraft:deepslate_bricks");
            server.runCommand("tp @p 31.5 -58 30.5 0 7");
            server.runCommand("give @p minecraft:stone 64");
            context.waitFor(c -> c.player.onGround() && c.player.getBlockX() == 31, 120);
            context.runOnClient(c -> {
                var hud = new Properties();
                hud.setProperty("hud.block_counter.shown", "On");
                hud.setProperty("hud.block_counter.theme", "Lavalamp");
                hud.setProperty("hud.block_counter.Block Counter While Scaffold", "Off");
                hud.setProperty("hud.block_counter.Block Counter Bar Style", "Circle");
                hud.setProperty("hud.block_counter.Block Counter Circle Size", "38");
                hud.setProperty("hud.block_counter.Block Counter Show Percentage", "On");
                hud.setProperty("hud.block_counter.Block Counter Bar Glow Strength", "1.5");
                hud.setProperty("hud.notifications.shown", "Off");
                VibeFabric.HUD.load(hud);
                var fog = visuals.atmosphere.fog;
                fog.tint.setValue("Custom");
                fog.color.setValue(0xff191930);
                fog.tintOpacity.setValue(75d);
                fog.start.setValue(0d);
                fog.end.setValue(1d);
                fog.strength.setValue(20d);
                fog.blur.setEnabled(true);
                var fireflies = visuals.atmosphere.fireflies;
                fireflies.nightOnly.setEnabled(false);
                fireflies.radius.setValue(6d);
                fireflies.size.setValue(.12);
                fireflies.color.setValue(0xffa4ff48);
                fireflies.trailColor.setValue(0xffa4ff48);
                visuals.atmosphere.effects.set("Fog,Fireflies");
                visuals.ambience.enabled().set("On");
                visuals.hitmarker.enabled().set("On");
                visuals.hit.modes.setValue(Set.of("3D (World)", "Torus"));
                visuals.hit.color.setValue(0xffff2380);
                visuals.hit.throughWalls.setEnabled(true);
                visuals.hit.torusMode.setValue("N an o");
                visuals.hit.torusDepth.setEnabled(false);
                visuals.hit.torusColor.setValue(0xffffb000);
                visuals.hit.fade.setEnabled(false);
                visuals.hit.duration.setValue(2000d);
                visuals.hit.torusLifetime.setValue(2000d);
                var dummy = new RemotePlayer(c.level, new GameProfile(UUID.randomUUID(), "Preview"));
                dummy.setId(264000);
                dummy.setPos(31.5, -58, 34.0);
                c.level.addEntity(dummy);
            });
            context.waitTicks(25);
            context.runOnClient(c -> {
                var dummy = (RemotePlayer)c.level.getEntity(264000);
                c.hitResult = new EntityHitResult(dummy, dummy.getBoundingBox().getCenter());
                VibeFabric.VISUAL_FEEDBACK.attack(dummy);
                dummy.hurtTime = 10;
                VibeFabric.VISUAL_FEEDBACK.tick(c);
            });
            context.waitTicks(5);
            Path foreground = context.takeScreenshot("foreground-effects-fog-on");
            assertColor(foreground, rgb -> (rgb >> 16 & 255) > 225 && (rgb >> 8 & 255) < 70 && (rgb & 255) > 85, "hitmarker");
            assertColor(foreground, rgb -> (rgb >> 16 & 255) > 115 && (rgb >> 8 & 255) > 160 && (rgb & 255) < 115, "fireflies");
            context.runOnClient(c -> {
                visuals.ambience.enabled().set("Off");
                visuals.hitmarker.enabled().set("Off");
                strafe.targetMode.set("Nearest Target");
                strafe.radius.set("3.8");
                strafe.glow.set("On");
                strafe.color.set("#17E3FF");
                strafe.lineStyle.set("Dotted Line");
                strafe.module.enabled().set("On");
            });
            context.waitFor(c -> strafe.hasRadiusGlow(), 100);
            Path orbit = context.takeScreenshot("target-strafe-glow");
            assertColor(orbit, rgb -> (rgb >> 16 & 255) < 155 && (rgb >> 8 & 255) > 165 && (rgb & 255) > 210, "target strafe glow");
            server.runCommand("item replace entity @p hotbar.0 with minecraft:stone 32");
            context.runOnClient(c -> {
                strafe.module.enabled().set("Off");
                c.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                c.player.setXRot(17);
                var hat = visuals.effects;
                hat.effects.setValue(Set.of("China Hat"));
                hat.primaryColor.setValue(0xffff3030);
                hat.secondaryColor.setValue(0xff3048ff);
                hat.hatGlow.setEnabled(true);
                hat.hatHeight.setValue(.65);
                hat.followHeadPitch.setEnabled(false);
                visuals.cosmetics.enabled().set("On");
            });
            context.waitTicks(12);
            context.takeScreenshot("china-hat-and-block-counter");
            verifyJumpGlow(context);
        }
    }

    private static void verifyJumpGlow(ClientGameTestContext context) {
        var effects = VibeFabric.MODULES.visuals.effects;
        context.runOnClient(c -> {
            var hud = new Properties();
            hud.setProperty("hud.block_counter.shown", "Off");
            VibeFabric.HUD.load(hud);
            c.level.getEntity(264000).discard();
            c.player.setXRot(47);
            effects.effects.setValue(Set.of("Jump Circle"));
            effects.jumpMode.setValue("Ring");
            effects.jumpDuration.setValue(4000d);
            effects.jumpDetail.setValue(192d);
            effects.jumpRadius.setValue(1.7);
            effects.jumpFade.setEnabled(false);
            effects.primaryColor.setValue(0xff00f6ff);
            effects.secondaryColor.setValue(0xff3865ff);
            c.options.keyJump.setDown(true);
        });
        context.waitFor(c -> !c.player.onGround(), 30);
        context.runOnClient(c -> c.options.keyJump.setDown(false));
        context.waitFor(c -> c.player.onGround(), 40);
        context.waitTicks(4);
        var plain = context.takeScreenshot("jump-circle-plain");
        context.runOnClient(c -> {
            if (VibeFabric.DECORATIONS.hasGlow()) throw new AssertionError("Jump glow enabled by another effect");
            effects.jumpGlow.setEnabled(true);
        });
        for (String mode : effects.jumpMode.getModes()) {
            context.runOnClient(c -> effects.jumpMode.setValue(mode));
            context.waitTicks(3);
            var frame = context.takeScreenshot("jump-circle-nano-" + mode);
            assertColor(frame, rgb -> (rgb >> 16 & 255) > 95 && (rgb >> 16 & 255) < 190
                    && (rgb >> 8 & 255) > 190 && (rgb & 255) > 215, "jump glow " + mode);
            if (mode.equals("Ring")) WorldGlowSmoke.assertChanged(plain, frame,
                    rgb -> (rgb >> 16 & 255) < 100 && (rgb >> 8 & 255) > 130 && (rgb & 255) > 170);
        }
        context.runOnClient(c -> {
            c.options.setCameraType(CameraType.FIRST_PERSON);
            if (VibeFabric.DECORATIONS.hasGlow()) throw new AssertionError("Third-person jump glow leaked");
            effects.jumpOnlyThirdPerson.setEnabled(false);
            if (!VibeFabric.DECORATIONS.hasGlow()) throw new AssertionError("First-person jump glow missing");
            effects.jumpDuration.setValue(250d);
        });
        context.waitFor(c -> !VibeFabric.DECORATIONS.hasGlow(), 20);
    }

    private static void assertColor(Path path, IntPredicate matches, String label) {
        try {
            BufferedImage image = ImageIO.read(path.toFile());
            int count = 0;
            for (int y = image.getHeight() / 4; y < image.getHeight() * 4 / 5; y++) {
                for (int x = image.getWidth() / 5; x < image.getWidth() * 4 / 5; x++) {
                    if (matches.test(image.getRGB(x, y)) && ++count >= 8) return;
                }
            }
            throw new AssertionError("Missing sharp " + label + " in " + path);
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }
}
