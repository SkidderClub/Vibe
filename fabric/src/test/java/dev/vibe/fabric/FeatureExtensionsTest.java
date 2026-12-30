package dev.vibe.fabric;

import dev.vibe.fabric.extension.AvatarLayer;
import dev.vibe.fabric.extension.CustomModelRenderer;
import dev.vibe.fabric.extension.ExtensionManager;
import dev.vibe.fabric.extension.FriendProfileProvider;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.screen.HudLayout;
import java.io.File;
import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.constantpool.ClassEntry;
import java.lang.classfile.constantpool.MemberRefEntry;
import java.lang.reflect.AccessFlag;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

/** The features that ship as extensions of their own. */
public final class FeatureExtensionsTest {
    private static final String BUNDLED = "vibe.bundledExtensions";
    private static final List<String> THEMES = List.of("Futuristic", "NeverLose", "Xanax", "PacketV3", "SuizideX", "Wurst", "Diablo", "Fan", "Codex");
    private static final List<String> MODULES = List.of("GTA7", "GTA8", "Battlefront 3", "Slots", "Browser", "Cosmetics", "Cosmetics Editor",
            "AI Aura", "AI Aura V2", "Custom Model Renderer");
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    private static List<String> jars() { return List.of(System.getProperty("vibe.extensionJars").split(File.pathSeparator)); }
    private static List<String> names(Modules modules) { return modules.all.stream().map(Modules.Module::name).toList(); }

    @Test public void everyFeatureLoadsAndLeavesNothingBehind() throws Exception {
        var modules = new Modules();
        var before = names(modules);
        var themes = modules.theme.choices();
        var options = List.copyOf(modules.clickGui.options());
        var animations = List.copyOf(modules.visuals.animations.options());
        assertTrue("Vibe still holds a moved module", before.stream().noneMatch(MODULES::contains));
        assertTrue("Vibe still holds a moved theme", themes.stream().noneMatch(THEMES::contains));
        try (var manager = load(modules)) {
            assertEquals(manager.getStatus().toString(), jars().size(), manager.getLoaded().size());
            var after = names(modules);
            assertTrue(after.toString(), after.containsAll(MODULES));
            assertTrue(modules.theme.choices().toString(), modules.theme.choices().containsAll(THEMES));
            assertEquals(animations, modules.visuals.animations.options());
            var models = module(modules, "Custom Model Renderer");
            assertEquals("Slots", option(models, "Weapon Skins").value());
            assertTrue(option(models, "Knife").choices().containsAll(List.of("Vanilla", "Butterfly")));
            assertTrue(option(models, "Inspect Key").action() && option(models, "Open Inventory").action());
            assertFalse(option(models, "Sword Model").visible());
            option(models, "Weapon Skins").set("Custom");
            assertTrue(option(models, "Sword Model").visible());
            assertFalse(option(models, "Knife").visible());
            for (String name : List.of("GTA7", "GTA8", "Battlefront 3", "Slots", "Browser", "Custom Model Renderer")) assertTrue(name, manager.hasScreen(module(modules, name)));
            assertEquals(java.util.Set.of("GTA7", "GTA8", "Battlefront 3", "Slots", "Browser"), java.util.Set.copyOf(after.subList(after.indexOf("Rewound Pit") + 1, after.indexOf("Rewound Pit") + 6)));
            assertEquals(1, manager.hudAddons().size());
            assertEquals(1, manager.linkOpeners().size());
            for (var service : List.of(AvatarLayer.class, FriendProfileProvider.class, CustomModelRenderer.class)) assertNotNull(manager.getService(service));
            assertTrue(manager.getCommands().stream().anyMatch(command -> command.names().contains(".models")));
        }
        assertEquals(before, names(modules));
        assertEquals(themes, modules.theme.choices());
        assertEquals(options, modules.clickGui.options());
        assertEquals(animations, modules.visuals.animations.options());
    }

    @Test public void settingsSurviveAStartWithoutTheExtension() throws Exception {
        var directory = temp.newFolder("config").toPath();
        var first = new Modules();
        try (var manager = load(first)) {
            first.theme.set("SuizideX");
            option(first.clickGui, "SuizideX Color").set("#112233");
            option(module(first, "GTA8"), "Graphics").set("Low");
            option(module(first, "Custom Model Renderer"), "Knife").set("Talon");
            new ClientSettings(directory, new HudLayout()).save(first);
        }
        var without = new Modules();
        var store = new ClientSettings(directory, new HudLayout());
        store.load(without);
        assertTrue(without.theme.choices().contains(without.theme.value()));
        without.sprint.enabled().set("On");
        store.save(without);
        var again = new Modules();
        try (var manager = load(again)) {
            new ClientSettings(directory, new HudLayout()).load(again);
            assertTrue(again.sprint.active());
            assertEquals("SuizideX", again.theme.value());
            assertEquals("#112233", option(again.clickGui, "SuizideX Color").value().toLowerCase(java.util.Locale.ROOT));
            assertEquals("Low", option(module(again, "GTA8"), "Graphics").value());
            assertEquals("Talon", option(module(again, "Custom Model Renderer"), "Knife").value());
        }
    }

    /**
     * Players load each JAR through a class loader of its own, where nothing package-private of Vibe is in reach.
     * The other tests share one loader and would miss that.
     */
    @Test public void extensionsUseOnlyWhatVibeShares() throws Exception {
        Map<String, ClassModel> extension = new HashMap<>(), core = new HashMap<>();
        Set<String> packages = new HashSet<>(), problems = new java.util.TreeSet<>();
        for (String file : jars()) try (var jar = new JarFile(file)) {
            for (var entry : jar.stream().filter(e -> e.getName().endsWith(".class")).toList()) {
                String name = entry.getName().substring(0, entry.getName().length() - 6);
                var model = ClassFile.of().parse(jar.getInputStream(entry).readAllBytes());
                assertNull(name + " is in two extensions", extension.put(name, model));
                if (name.contains("/")) packages.add(name.substring(0, name.lastIndexOf('/')));
            }
        }
        Path classes = Path.of(Modules.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        for (String name : packages) {
            var folder = classes.resolve(name);
            if (Files.isDirectory(folder)) try (var files = Files.list(folder)) {
                if (files.anyMatch(file -> file.toString().endsWith(".class"))) problems.add("Package in Vibe and in an extension: " + name);
            }
        }
        for (var user : extension.entrySet()) for (var entry : user.getValue().constantPool()) {
            if (entry instanceof ClassEntry type) {
                var used = vibe(classes, core, extension, type.asInternalName());
                if (used != null && !used.flags().has(AccessFlag.PUBLIC)) problems.add(user.getKey() + " uses " + type.asInternalName());
            } else if (entry instanceof MemberRefEntry member) {
                String owner = member.owner().asInternalName(), name = member.name().stringValue(), type = member.type().stringValue();
                for (var at = vibe(classes, core, extension, owner); at != null; at = at.superclass().isEmpty() ? null
                        : vibe(classes, core, extension, at.superclass().get().asInternalName())) {
                    var flags = new ArrayList<Set<AccessFlag>>();
                    at.methods().stream().filter(m -> m.methodName().equalsString(name) && m.methodType().equalsString(type)).forEach(m -> flags.add(m.flags().flags()));
                    at.fields().stream().filter(f -> f.fieldName().equalsString(name) && f.fieldType().equalsString(type)).forEach(f -> flags.add(f.flags().flags()));
                    if (flags.isEmpty()) continue;
                    if (flags.stream().noneMatch(set -> set.contains(AccessFlag.PUBLIC) || set.contains(AccessFlag.PROTECTED)))
                        problems.add(user.getKey() + " uses " + owner + "." + name);
                    break;
                }
            }
        }
        assertEquals(String.join("\n", problems), 0, problems.size());
    }

    /** A class of Vibe itself, or null for the game's, a library's or an extension's. */
    private static ClassModel vibe(Path classes, Map<String, ClassModel> known, Map<String, ClassModel> extension, String name) throws IOException {
        while (name.startsWith("[")) name = name.substring(1);
        if (name.startsWith("L") && name.endsWith(";")) name = name.substring(1, name.length() - 1);
        if (!name.startsWith("dev/vibe/") || extension.containsKey(name)) return null;
        var file = classes.resolve(name + ".class");
        if (!known.containsKey(name)) known.put(name, Files.exists(file) ? ClassFile.of().parse(file) : null);
        if (known.get(name) == null) throw new AssertionError("Missing class " + name);
        return known.get(name);
    }

    private ExtensionManager load(Modules modules) throws IOException {
        System.setProperty(BUNDLED, System.getProperty("vibe.extensionJars"));
        try {
            var manager = new ExtensionManager(temp.newFolder().toPath(), modules, System.getProperty("vibe.testVersion"));
            manager.load();
            return manager;
        } finally { System.clearProperty(BUNDLED); }
    }

    private static Modules.Module module(Modules modules, String name) {
        return modules.all.stream().filter(module -> module.name().equals(name)).findFirst().orElseThrow(() -> new AssertionError("Missing " + name));
    }

    private static Modules.Option option(Modules.Module module, String label) {
        return module.options().stream().filter(option -> option.label().equals(label)).findFirst().orElseThrow(() -> new AssertionError("Missing " + label));
    }
}
