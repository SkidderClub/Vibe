package dev.vibe.extension.legacyaiaura;

import dev.vibe.fabric.extension.ExtensionContext;
import dev.vibe.fabric.extension.VibeExtension;

/** AIAura and AIAura V2, kept for testing. */
public final class LegacyAIAuraExtension implements VibeExtension {
    @Override public void initialize(ExtensionContext context) {
        var auras = new AIAuraModules();
        context.registerModule(auras.aiAura, "killaura");
        context.registerModule(auras.aiAuraV2, auras.aiAura.key());
        context.registerAura(auras);
        context.onTickEnd(auras::tick);
    }
}
