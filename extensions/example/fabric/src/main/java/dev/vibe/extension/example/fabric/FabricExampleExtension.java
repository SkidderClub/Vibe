package dev.vibe.extension.example.fabric;

import dev.vibe.fabric.extension.ExtensionContext;
import dev.vibe.fabric.extension.VibeExtension;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import java.util.List;
import net.minecraft.client.Minecraft;

/** The optional Legacy Test module using Fabric's MoveFix API. */
public final class FabricExampleExtension implements VibeExtension {
    @Override public void initialize(ExtensionContext context) {
        var yaw = Option.number("Yaw", 0, -180, 180, 1);
        var pitch = Option.number("Pitch", 0, -90, 90, 1);
        var test = context.registerModule(new Module("Test", "Movement",
                "Tests MoveFix with a fixed rotation", Option.toggle("Enabled", false), List.of(yaw, pitch)));
        String owner = context.getId() + ":test";
        context.onTickStart(() -> {
            if (test.active()) {
                MoveFix.requestFallback(Minecraft.getInstance().player, owner, yaw.number(), pitch.number());
            } else {
                MoveFix.release(owner);
            }
        });
    }
}
