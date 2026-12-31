package dev.vibe.fabric.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** -PgirlfriendSmoke=<rigged GLB file> puts that model into the folder and looks at its clips. */
public final class GirlfriendSmoke {
    private GirlfriendSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var girlfriend = VibeFabric.MODULES.girlfriend;
        try {
            Files.createDirectories(GirlfriendModule.folder());
            Files.copy(Path.of(System.getProperty("vibe.girlfriendModel")), GirlfriendModule.folder().resolve("Test Model.glb"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.write(GirlfriendModule.folder().resolve("Broken.glb"), new byte[64]);
        } catch (java.io.IOException error) { throw new AssertionError(error); }
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            server.runCommand("gamemode creative @p");
            server.runCommand("time set noon");
            session.getConnection().waitForChunksRender();
            context.runOnClient(c -> {
                VibeFabric.HUD.elements.forEach(element -> element.shown.set("Off"));
                girlfriend.refresh();
                if (!girlfriend.look.getValue().equals(java.util.Set.of("Cedric"))) throw new AssertionError("Cedric is not the default but " + girlfriend.look.getValue());
                girlfriend.mount.setValue("Never");
                girlfriend.module.enabled().set("On");
            });
            context.waitTicks(60);
            context.runOnClient(c -> { if (!girlfriend.shown()) throw new AssertionError("Cedric did not load"); });
            look(context, girlfriend, 0);
            context.takeScreenshot("girlfriend-default");
            // He may still say hello.
            context.waitFor(c -> !girlfriend.speaking(), 400);
            context.runOnClient(c -> { if (girlfriend.line() == null) throw new AssertionError("Cedric says nothing"); });
            if (System.getenv("ALSOFT_DRIVERS") != null) {
                context.waitTicks(11);
                context.runOnClient(c -> { if (!girlfriend.speaking()) throw new AssertionError("Cedric's line does not play"); });
                context.takeScreenshot("girlfriend-talk");
            }
            context.waitTicks(180);
            CompanionSmoke.verify(context, server);
            context.runOnClient(c -> girlfriend.look.setValue(java.util.Set.of("Broken")));
            context.waitTicks(30);
            context.takeScreenshot("girlfriend-broken");
            context.runOnClient(c -> {
                if (girlfriend.shown()) throw new AssertionError("A damaged file was shown");
                girlfriend.look.setValue(java.util.Set.of("Test Model"));
                c.gui.hud.getChat().clearMessages(false);
                c.gui.toastManager().clear();
            });
            context.waitTicks(60);
            context.runOnClient(c -> { if (!girlfriend.shown()) throw new AssertionError("The model did not load"); });
            look(context, girlfriend, 0);
            context.takeScreenshot("girlfriend-idle");
            var sizes = java.util.List.of(girlfriend.neckLength, girlfriend.headSize, girlfriend.bodyWeight, girlfriend.bellySize,
                    girlfriend.shoulderWidth, girlfriend.armLength, girlfriend.legLength);
            for (var size : sizes) for (boolean high : new boolean[]{false, true}) {
                context.runOnClient(c -> {
                    for (var other : sizes) other.setValue(1.0);
                    size.setValue(high ? size.getMaximum() : size.getMinimum());
                });
                context.waitTicks(3);
                context.takeScreenshot("girlfriend-size-" + size.getName().toLowerCase(java.util.Locale.ROOT).replace(' ', '-') + (high ? "-high" : "-low"));
            }
            context.runOnClient(c -> { for (var other : sizes) other.setValue(1.0); });
            int[][] looks = {{0xff202227, 0xffffffff}, {0xffc62f3b, 0xfff4e3b2}, {0xff2f6fd0, 0xffffe14a}, {0xffffffff, 0xff101010}};
            for (int i = 0; i < looks.length; i++) {
                int look = i;
                context.runOnClient(c -> {
                    girlfriend.shirtColor.setValue(looks[look][0]);
                    girlfriend.textColor.setValue(looks[look][1]);
                    girlfriend.shirtFront.setValue(look == 0 ? "VIBE" : look == 1 ? "I LOVE|MINECRAFT" : look == 2 ? "Official merch 2026, one size fits all" : "gg");
                    girlfriend.shirtBack.setValue("CREW 26");
                    girlfriend.textFont.setValue(dev.vibe.fabric.companion.Merch.FONTS[look + 1]);
                    girlfriend.textSize.setValue(look == 3 ? 3.0 : 1.4);
                    girlfriend.bodyWeight.setValue(look == 2 ? 1.6 : 1.0);
                });
                context.waitTicks(4);
                context.takeScreenshot("girlfriend-merch-" + i);
            }
            context.runOnClient(c -> { girlfriend.bodyWeight.setValue(1.0); girlfriend.turned = true; });
            context.waitTicks(3);
            context.takeScreenshot("girlfriend-merch-back");
            context.runOnClient(c -> { girlfriend.turned = false; girlfriend.shirtColor.setValue(-1); girlfriend.shirtFront.setValue(""); girlfriend.shirtBack.setValue(""); });
            context.runOnClient(c -> girlfriend.greet());
            for (int i = 0; i < 4; i++) { context.waitTicks(8); context.takeScreenshot("girlfriend-wave-" + i); }
            context.waitTicks(30);
            context.runOnClient(c -> {
                try {
                    Files.createDirectories(girlfriend.voiceFolder());
                    for (String name : new String[]{"one", "two"}) try (var in = GirlfriendSmoke.class.getResourceAsStream("/assets/vibe/sounds/girlfriend/gettingdamaged/gettingdamaged1.ogg")) {
                        Files.copy(in, girlfriend.voiceFolder().resolve(name + ".ogg"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                } catch (java.io.IOException error) { throw new AssertionError(error); }
                if (girlfriend.line() == null) throw new AssertionError("No line was picked for a hit");
                if (girlfriend.line() != null) throw new AssertionError("Two lines at once");
            });
            context.runOnClient(c -> girlfriend.push());
            // ALSOFT_DRIVERS=null gives a machine without a sound card a silent one, so that the line really plays.
            if (System.getenv("ALSOFT_DRIVERS") != null) {
                context.waitTicks(13);
                context.runOnClient(c -> { if (!girlfriend.speaking()) throw new AssertionError("The line does not play"); });
                context.waitTicks(200);
                context.runOnClient(c -> { if (girlfriend.speaking()) throw new AssertionError("The line does not end"); });
                context.runOnClient(c -> girlfriend.push());
            }
            for (int i = 0; i < 4; i++) { context.waitTicks(2); context.takeScreenshot("girlfriend-hurt-" + i); }
            context.waitTicks(80);
            // Walking backwards keeps the companion, who follows behind the way of travel, in view.
            for (var speed : new String[]{"walk", "run"}) {
                if (speed.equals("run")) server.runCommand("effect give @p minecraft:speed 60 3 true");
                context.runOnClient(c -> { c.player.setXRot(18); c.player.setYRot(speed.equals("run") ? 35 : 0); });
                context.getInput().holdKey(speed.equals("run") ? InputConstants.KEY_A : InputConstants.KEY_S);
                context.getInput().holdKey(InputConstants.KEY_S);
                context.waitTicks(50);
                for (int i = 0; i < 6; i++) { context.waitTicks(2); context.takeScreenshot("girlfriend-" + speed + "-" + i); }
                context.getInput().releaseKey(InputConstants.KEY_S);
                context.getInput().releaseKey(InputConstants.KEY_A);
                context.waitTicks(30);
            }
            context.runOnClient(c -> {
                girlfriend.look.setValue(java.util.Set.of("Vibe"));
            });
            context.waitTicks(10);
            look(context, girlfriend, 0);
            context.takeScreenshot("girlfriend-built-in");
            context.runOnClient(c -> girlfriend.module.enabled().set("Off"));
        }
    }

    private static void look(ClientGameTestContext context, GirlfriendModule girlfriend, float up) {
        context.runOnClient(c -> {
            c.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, girlfriend.position().add(0, 1.2 + up, 0));
        });
        context.waitTicks(20);
    }
}
