package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** Uses the documented ViaFabricPlus API only when the optional Fabric mod is loaded. */
final class ViaFabricProtocols {
    static final String DOWNLOADS = "https://modrinth.com/mod/viafabricplus/versions";
    private static final String VFP = "com.viaversion.viafabricplus.";
    private static final String PROTOCOL = "com.viaversion.viaversion.api.protocol.version.ProtocolVersion";

    record Choice(Object version, String name, List<String> aliases) { }

    final List<Choice> choices;
    final Choice current;
    final String unavailable;
    private final Object translation;
    private final Method setTargetVersion;

    private ViaFabricProtocols(List<Choice> choices, Choice current, String unavailable, Object translation, Method setter) {
        this.choices = choices;
        this.current = current;
        this.unavailable = unavailable;
        this.translation = translation;
        this.setTargetVersion = setter;
    }

    static ViaFabricProtocols read() {
        if (!FabricLoader.getInstance().isModLoaded("viafabricplus"))
            return unavailable("Install a Minecraft 26.4 build of ViaFabricPlus in your mods folder, then restart Vibe.");
        try {
            Class<?> protocol = Class.forName(PROTOCOL);
            Class<?> translationApi = Class.forName(VFP + "api.protocoltranslator.ProtocolTranslation");
            Object api = Class.forName(VFP + "ViaFabricPlus").getMethod("api").invoke(null);
            Object translation = Class.forName(VFP + "api.ViaFabricPlusAPI").getMethod("protocolTranslation").invoke(api);
            Object active = translationApi.getMethod("targetVersion").invoke(translation);
            Object automatic = translationApi.getField("AUTO_DETECT_VERSION").get(null);
            Method name = protocol.getMethod("getName");
            Method included = protocol.getMethod("getIncludedVersions");
            var result = new ArrayList<Choice>();
            result.add(new Choice(automatic, "Auto detect", List.of()));
            for (Object version : (List<?>)protocol.getMethod("getReversedProtocols").invoke(null)) {
                if (version.equals(automatic)) continue;
                var aliases = new ArrayList<String>();
                for (Object alias : (Iterable<?>)included.invoke(version)) aliases.add((String)alias);
                result.add(new Choice(version, (String)name.invoke(version), List.copyOf(aliases)));
            }
            Choice current = result.stream().filter(choice -> choice.version().equals(active)).findFirst().orElse(null);
            return new ViaFabricProtocols(List.copyOf(result), current, "", translation,
                    translationApi.getMethod("setTargetVersion", protocol));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            VibeFabric.LOGGER.debug("Could not read the optional ViaFabricPlus protocol API", error);
            return unavailable("This ViaFabricPlus build does not expose a compatible protocol API.");
        }
    }

    boolean select(Choice choice) {
        try {
            setTargetVersion.invoke(translation, choice.version());
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            VibeFabric.LOGGER.warn("Could not set the ViaFabricPlus protocol", error);
            return false;
        }
    }

    private static ViaFabricProtocols unavailable(String reason) {
        return new ViaFabricProtocols(List.of(), null, reason, null, null);
    }
}
