package dev.vibe.core;

import java.util.Map;
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.Mixins;

/**
 * Bootstrap for Vibe's release and development hooks.
 *
 * <p>Forge 1.8.9 does not ship Mixin, so the runtime is bundled with this mod. This core plugin
 * exists purely to start it: {@link MixinBootstrap#init()} installs the Mixin transformer into the
 * launch class loader, and the configuration below tells it where the mixins live.
 *
 * <p>Nothing here may reference Minecraft classes: the core plugin is constructed before the
 * game is on the class loader.
 */
@IFMLLoadingPlugin.Name("VibeMixin")
@IFMLLoadingPlugin.MCVersion("1.8.9")
@IFMLLoadingPlugin.TransformerExclusions({"dev.vibe.core."})
public final class MixinLoadingPlugin implements IFMLLoadingPlugin {
    public MixinLoadingPlugin() {
        MixinBootstrap.init();
        Mixins.addConfiguration("mixins.vibe.json");
    }

    /** Features that still use Forge transformers share the same launch path. */
    @Override
    public String[] getASMTransformerClass() {
        return new String[] {
                "dev.vibe.core.MoveFixTransformer",
                "dev.vibe.core.NoEscMenuTransformer",
                "dev.vibe.core.RewoundTransformer",
                "dev.vibe.core.KeepSprintTransformer",
                "dev.vibe.core.PhaseTransformer",
                "dev.vibe.core.ChamsTransformer",
                "dev.vibe.core.MemeAnimationTransformer",
                "dev.vibe.core.BigbrainTransformer",
                "dev.vibe.core.AspectRatioTransformer",
                "dev.vibe.core.FontLocalizationTransformer",
                "dev.vibe.core.CustomModelTransformer",
                "dev.vibe.core.HudItemsTransformer",
                "dev.vibe.core.GlintTransformer",
                "dev.vibe.core.RavenFeatureTransformer",
                "dev.vibe.core.FreecamTransformer",
                "dev.vibe.core.AmbienceSkyTransformer",
                "dev.vibe.core.ChunkAnimationTransformer",
                "dev.vibe.core.HudChatTransformer",
                "dev.vibe.core.WorldLoadTransformer",
                "dev.vibe.core.WorldClientEntityTransformer",
                "dev.vibe.core.ShopSaverTransformer",
                "dev.vibe.core.BlockBreakingTransformer",
                "dev.vibe.core.AdjustTransformer",
                "dev.vibe.core.LadderClimbTransformer",
                "dev.vibe.core.RecorderRenderTransformer",
                "dev.vibe.core.ContainerThemeTransformer",
                "dev.vibe.core.HolidayTransformer",
                "dev.vibe.core.BrandingTransformer"
        };
    }

    @Override public String getModContainerClass() { return null; }
    @Override public String getSetupClass() { return null; }
    @Override public void injectData(Map<String, Object> data) { }
    @Override public String getAccessTransformerClass() { return null; }
}
