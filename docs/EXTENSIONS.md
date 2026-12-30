# Vibe extensions

## Extensions for Fabric 26.4

Every Vibe build is published with its extensions as separate JARs. The launcher downloads the switched-on ones that belong to the selected version.

| Extension | JAR | Contents | At first |
| --- | --- | --- | --- |
| Gambling-Extension | `Vibe-Gambling-Fabric-26.4-<version>.jar` | Slots casino, and knives, guns, gloves and skins for CustomModelRenderer | on |
| Gta-Extension | `Vibe-Gta-Fabric-26.4-<version>.jar` | GTA7 and GTA8: Los Vibes | on |
| Battlefront 3-Extension | `Vibe-Battlefront3-Fabric-26.4-<version>.jar` | Battlefront 3 | on |
| Browser-Extension | `Vibe-Browser-Fabric-26.4-<version>.jar` | [A web browser](BROWSER.md) with uBlock Origin and videos in the HUD | on |
| Cosmetic-Extension | `Vibe-Cosmetic-Fabric-26.4-<version>.jar` | Cosmetics and Cosmetics Editor with all accessories. CustomCosmetics stays in Vibe | on |
| ClickGUI-Extension | `Vibe-ClickGUI-Fabric-26.4-<version>.jar` | The ClickGUI themes Futuristic, NeverLose, Xanax, PacketV3, SuizideX, Wurst, Diablo, Fan and Codex | on |
| Custommodelrender-Extension | `Vibe-Custommodelrender-Fabric-26.4-<version>.jar` | [Custom Model Renderer](CUSTOM_MODELS.md) and the `.models` command | on |
| LegacyAIAuraTesting-Extension | `Vibe-LegacyAIAuraTesting-Fabric-26.4-<version>.jar` | AIAura and AIAura V2 | off |
| LocalGrim | `Vibe-LocalGrim-Fabric-26.4-<version>.jar` | [Flags of the Grim anticheat](#localgrim-fabric-264) | off |
| Example extension | `Vibe-Example-Fabric-26.4-<version>.jar` | The Test module for extension developers | off |

Switch them on the launcher's **Extensions** page. Without the launcher, put the JARs from the same release as your Vibe JAR in `vibe/extensions-jar/`. `run.bat` loads all of them.

Settings, keys, saves and won skins stay in place while an extension is missing and are back once it is installed again.

### Write a Fabric extension

`extensions/example` is the smallest one. The entry class implements `dev.vibe.fabric.extension.VibeExtension`, and `META-INF/vibe-extension.json` names it. Every extension has its own class loader. It can use the public classes of Vibe and Minecraft, but it cannot contain mixins or classes in a package that Vibe already has.

`ExtensionContext` offers modules (`registerModule`), screens behind a module (`registerScreen`), extra settings and choices for existing modules (`registerOptions`, `registerChoice`), auras (`registerAura`), chat commands (`registerCommand`), ClickGUI themes (`registerClickTheme`), HUD elements (`registerHud`), buttons for links from chat (`registerLinkOpener`), changes to old configs (`registerMigration`) and connections (`onConnection`). Files under `assets/` are loaded as a resource pack.

## LocalGrim (Fabric 26.4)

LocalGrim runs the core of the [Grim anticheat](https://github.com/GrimAnticheat/Grim) inside the client, as if it were installed on the server you play on. It reads the packets you send and receive, and the **LocalGrim** module in **Client** prints Grim's flags in chat. The server does not need Grim.

Turn it on in the launcher under **Extensions**, or put `Vibe-LocalGrim-Fabric-26.4-<version>.jar` from the same release as your Vibe JAR in `vibe/extensions-jar/`. `run.bat` always loads it. The module starts switched off.

| Setting | Effect |
| --- | --- |
| Output: Every flag | Shows each flag as it happens. Grim calls this verbose. |
| Output: Alerts | Shows only what Grim would alert staff about, with the thresholds from its `punishments.yml`. |
| Experimental checks | Also runs the checks Grim marks as experimental. |

- Nothing LocalGrim does reaches the server. It adds pings to the packets your own client receives, as Grim does on a server, and keeps the answers to itself. It does not cancel packets or set you back.
- Grim's own configuration is in `vibe/extensions/localgrim/`. Changes apply after a restart.
- A server with Grim can still decide differently. It has another version or configuration, and it sees your real connection delay.
- Servers for older versions work through ViaFabricPlus. Grim then checks you as a player of that version.
- While the extension is installed, connections are followed from the login on, so the module can be turned on at any time.

`gradlew runClientGameTest -PlocalGrimSmoke` plays normally and then cheats in a singleplayer world. Add `-PlocalGrimServer=<folder>` for a running server on this computer with RCON, and `-PlocalGrimLegacy` when it is a 1.8.9 server.

Fabric extensions can follow a connection with `ExtensionContext.onConnection`, which is called with the connection and its Netty channel before the first packet.

## Legacy extensions (Forge 1.8.9)

Extensions are optional Java 8 JARs for Forge 1.8.9. Put core Vibe in the game directory's `mods/` folder and extension JARs in `vibe/extensions-jar/`, then restart Minecraft. Vibe also checks `mods/1.8.9/` for core itself. Extensions need Vibe; they are not standalone Forge mods.

| JAR | Contents |
| --- | --- |
| `Vibe-1.8.9-0.0.8.jar` | Core client and extension API; no LEGO code/assets or Test module. |
| `Vibe-Lego-0.0.8.jar` | All three LEGO modules, 989 characters/costumes, portraits, HUD, sounds, studs and progression. |
| `Vibe-Example-0.0.8.jar` | The existing Test movement module, with yaw/pitch settings and a MoveFix rotation producer. |
| `Vibe-Cosmetica-0.0.8.jar` | Cosmetics, Cosmetics Editor, 1,318 accessories, 419 capes, previews and friend presets. CustomCosmetics stays in core. |

Install any combination of extensions. Remove the LEGO JAR to remove all three LEGO modules. LEGO progress remains in `vibe/lego/progress.json`; model caches remain in `vibe/lego/models`. Cosmetica presets remain in `config/vibe/cosmetics.json`, friend assignments in `config/vibe/friends.json`, and its caches under `vibe/cosmetica`. Removing Cosmetica hides its editor, modules and friend preset controls; CustomCosmetics and NameProtect still work in core. Extension settings and keybinds use normal Vibe profiles. Saving a profile while an extension is absent preserves its previous entries for reinstallation. No extension files are downloaded automatically.

Use `.extensions` to see loaded extensions and errors; full diagnostics are also in the client log. Keep one copy of each extension in `vibe/extensions-jar`. Duplicate IDs/entrypoints, incompatible API/client versions, missing entry classes and conflicting module IDs are rejected. Failed initialization removes its modules, listeners, model providers and resource pack, then loading continues. Managed tick callbacks that throw are disabled; direct Forge listeners follow Forge's exception handling.

Extensions run Java code with the client's permissions. Install JARs from authors you trust. Add/remove JARs while Minecraft is closed; extensions load once per launch. Launcher switches can be changed while Minecraft runs; the choice is saved and the JAR is enabled or disabled before the next launch.

## Build the supplied extensions

From the repository root, with JDK 21:

```powershell
.\gradlew.bat build
```

Core, Cosmetica and example JARs are in `build/libs/`, beside the matching public source archive. `exampleExtensionJar` and `cosmeticaExtensionJar` build individual release extensions. LEGO is private: `extensions/lego/` is ignored by Git and excluded from the public source archive. If that folder is present locally, `legoExtensionJar` also builds the separately supplied LEGO JAR; public clones work without it. `-PvibePublicBuild` checks the public build on a developer checkout. Development JARs are in `build/extensions/dev/`; their MCP names are for development launches only. Release JARs are remapped to SRG names for normal Forge installations.

The launcher's **Extensions** page enables Cosmetica by default on a fresh profile; the example Test module starts disabled. Explicit choices and disabled JARs are preserved. Selected public release JARs are built and placed in the profile before the next launch. Use **Add JAR** or drag-and-drop to install a custom extension. Imported JARs appear under their descriptor's name; there are no placeholder cards for private extensions, and they are never provisioned automatically. Toggle an installed extension to rename its JAR with a `.disabled` suffix, then restart the game. Choices and imported JARs live in `run/client` and survive launcher source updates.

The extensions are separate source sets. Core's compile/runtime/test classpaths exclude them. `verifyExtensionPackaging` checks release JAR boundaries and that CustomCosmetics stays in core. With private LEGO sources it also checks the 989 LEGO bundles. `verifyExtensionLoading` checks four public installations, or six installations when LEGO is available, through Forge's classloader and checks event subscriptions, model loading, friend assignments, standing and sneaking accessory layers, capes and texture access after resource reloads. It uses offscreen OpenGL. `testCosmeticaExtension` validates the bundled catalog and existing friend saves. The optional `verifyLegoRendering` retains the full roster, collection/pass and HUD render checks.

For a persistent development launch, copy the selected development extensions to `run/client/vibe/extensions-jar/`, then run `gradlew runClient -PvibePersistentRun`. The normal `run.bat` OptiFine launch uses release JARs, so use release extensions there. Never install development and release copies of the same extension together.

## Make your own extension

Copy `extensions/example` into a separate project. It includes a standalone Gradle build with Vibe's Forge/MCP mappings. Change the Java package, extension ID, entrypoint and module name to unique values. Set your extension's own `version` in `build.gradle`.

To build the example independently inside this repository:

```powershell
.\gradlew.bat jar
.\gradlew.bat -p extensions/example build
```

For a copied project, use Gradle 8.8 and the absolute path to Vibe's **development** JAR:

```powershell
gradle build -PvibeJar=C:/path/to/Vibe-1.8.9-0.0.8-dev.jar -PvibeVersion=0.0.8
```

Install the remapped JAR from that project's `build/libs/` beside core Vibe. Keep Vibe/Minecraft/Forge as compile-only dependencies; do not shade them or another copy of the extension API. Bytecode must target Java 8 even when building on JDK 21.

Include `META-INF/vibe-extension.json`:

```json
{
  "apiVersion": 1,
  "id": "my_extension",
  "name": "My extension",
  "version": "1.0.0",
  "vibeVersion": "0.0.8",
  "entrypoint": "example.MyExtension"
}
```

All fields except `vibeVersion` are required. IDs start with a lowercase letter and use lowercase letters, digits, underscores or hyphens. The public entry class implements `VibeExtension` and has a public no-argument constructor. Optional `vibeVersion` pins an exact Vibe build; use it when calling other core APIs. Extensions share Forge's classloader, so use unique package names for your classes and libraries.

```java
package example;

import dev.vibe.extension.ExtensionContext;
import dev.vibe.extension.VibeExtension;
import dev.vibe.module.Category;
import dev.vibe.module.Module;

public final class MyExtension implements VibeExtension {
    @Override public void initialize(ExtensionContext context) {
        Module module = context.registerModule(new Module(
                "My module", "Example extension module", Category.MEME, 0) {});
        context.onTickStart(() -> {
            if (!module.isEnabled()) return;
            // Client tick work goes here.
        });
    }
}
```

Registration runs on the client thread before the active profile loads. Register modules/settings first and let the profile restore their enabled state. Modules automatically appear in ClickGUI, commands, keybinds, ArrayList selection and configuration. `registerEvents(listener)` subscribes to Forge and FML; handlers check the module's enabled state. `onActivity(listener)` receives confirmed Statistics actions for jumps, placements, breaks, beds and kills. `onTickStart(callback)` runs after MoveFix starts its tick and before built-in combat/scaffold rotation producers.

`registerPlayerModel(provider)` supplies a fitted `CompiledModel` to the existing character renderer. Return `null` while loading. The first applicable provider wins, can hide vanilla armor, and uses Minecraft limb animation. Load assets asynchronously, as LEGO does.

`registerService(type, instance)` publishes an optional typed service; `whenService(type, consumer)` hands it over as soon as another extension has published it, in whatever order they load; `Vibe.getInstance().getExtensions().getService(type)` returns it or `null` when absent. Duplicate service types are rejected, and registrations are removed on initialization failure or cleanup. Core uses `PlayerSkinProvider` for optional skins (NameProtect takes priority), `FriendProfileProvider` for friend appearance controls, `AvatarLayer` for drawing on top of a player, `CustomModelRenderer` for the Custom Models extension, and `PlayerModelOverride` for an extension that draws a whole player itself, ahead of custom models. A Fabric mod's mixins can't target classes inside another extension, so use these services instead. Extension GUI screens can implement `ParticleTargetScreen` to select an existing GUI particle target.

Resources under `assets/<your-domain>/` mount as a resource pack and survive F3+T. Include `pack.mcmeta` for textures. Read other data with your extension class's `getResourceAsStream`. `getDataDirectory()` returns `vibe/extensions/<id>/`; create it when needed. `onShutdown(callback)` saves data or closes audio on exit or initialization failure. Shutdown callbacks may run off the client thread, so do not use OpenGL there.
