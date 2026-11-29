package dev.vibe.core;

import java.util.Map;
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.Mixins;

/**
 * Bootstrap for builds made with the Mixin preview enabled.
 *
 * <p>Forge 1.8.9 does not ship Mixin, so the runtime is bundled with this mod. This core plugin
 * exists purely to start it: {@link MixinBootstrap#init()} installs the Mixin transformer into the
 * launch class loader, and the configuration below tells it where the mixins live.
 *
 * <p>Nothing here may reference Minecraft classes: the core plugin is constructed before the
 * game is on the class loader.
 */
@IFMLLoadingPlugin.Name("VibeMixinPreview")
@IFMLLoadingPlugin.MCVersion("1.8.9")
@IFMLLoadingPlugin.TransformerExclusions({"dev.vibe.core."})
public final class MixinLoadingPlugin implements IFMLLoadingPlugin {
    public MixinLoadingPlugin() {
        MixinBootstrap.init();
        Mixins.addConfiguration("mixins.vibe.json");
    }

    /** Mixin installs its own transformer; the core plugin contributes none. */
    @Override
    public String[] getASMTransformerClass() {
        return new String[0];
    }

    @Override public String getModContainerClass() { return null; }
    @Override public String getSetupClass() { return null; }
    @Override public void injectData(Map<String, Object> data) { }
    @Override public String getAccessTransformerClass() { return null; }
}
