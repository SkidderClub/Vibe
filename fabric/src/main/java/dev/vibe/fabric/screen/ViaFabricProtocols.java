package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ServerData;

/** Accesses the protocol API nested inside the bundled ViaFabricPlus JAR. */
public final class ViaFabricProtocols {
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

    private static Object translationApi() throws ReflectiveOperationException {
        Object api = Class.forName(VFP + "ViaFabricPlus").getMethod("api").invoke(null);
        return Class.forName(VFP + "api.ViaFabricPlusAPI").getMethod("protocolTranslation").invoke(api);
    }

    // Only the temporary loopback entry speaks 1.8.9 (protocol 47).
    static boolean configureMiniblox(ServerData server) {
        try {
            Class<?> protocol = Class.forName(PROTOCOL);
            Class.forName(VFP + "api.protocoltranslator.ProtocolTranslation")
                    .getMethod("setServerVersion", ServerData.class, protocol)
                    .invoke(translationApi(), server, protocol.getField("v1_8").get(null));
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            VibeFabric.LOGGER.warn("Could not select the Miniblox bridge protocol", error);
            return false;
        }
    }

    public static String selectedName() {
        var protocols = read();
        return protocols.current == null ? "" : protocols.current.name();
    }

    public static boolean restore(String name, boolean notify) {
        var protocols = read();
        if (protocols.current != null && protocols.current.name().equals(name)) return true;
        for (Choice choice : protocols.choices) {
            if (!choice.name().equals(name) && !choice.aliases().contains(name)) continue;
            if (!protocols.select(choice)) return false;
            var client = net.minecraft.client.Minecraft.getInstance();
            if (notify && client.getConnection() != null && !client.hasSingleplayerServer())
                dev.vibe.fabric.command.FabricCommands.say("Protocol set to " + choice.name() + ". Rejoin the server to apply it.");
            return true;
        }
        return false;
    }

    static ViaFabricProtocols read() {
        if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("viafabricplus"))
            return unavailable("ViaFabricPlus is unavailable.");
        try {
            Class<?> protocol = Class.forName(PROTOCOL);
            Class<?> translationApi = Class.forName(VFP + "api.protocoltranslator.ProtocolTranslation");
            Object translation = translationApi();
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
            VibeFabric.LOGGER.warn("Could not read the ViaFabricPlus protocol API", error);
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
