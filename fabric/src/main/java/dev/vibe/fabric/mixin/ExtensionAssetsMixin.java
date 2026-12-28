package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.world.flag.FeatureFlagSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Adds the assets of Vibe extensions right above the game's own, so every resource pack can still change them. */
@Mixin(ReloadableResourceManager.class)
abstract class ExtensionAssetsMixin {
    @Shadow @Final private PackType type;

    @ModifyVariable(method = "createReload", at = @At("HEAD"), argsOnly = true)
    private List<PackResources> vibe$extensionAssets(List<PackResources> packs) {
        if (type != PackType.CLIENT_RESOURCES) return packs;
        var jars = VibeFabric.EXTENSIONS.getAssetJars();
        if (jars.isEmpty()) return packs;
        var result = new ArrayList<>(packs);
        int at = Math.min(1, result.size());
        for (var jar : jars) {
            var title = Component.literal(jar.getFileName().toString());
            var location = new PackLocationInfo("vibe-extension/" + jar.getFileName(), title, PackSource.BUILT_IN, Optional.empty());
            var metadata = new Pack.Metadata(title, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of());
            try (var opened = new FilePackResources.FileResourcesSupplier(jar).openResources(location, metadata)) {
                for (var pack : opened.toList()) result.add(at++, pack);
            }
        }
        return result;
    }
}
