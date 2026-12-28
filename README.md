# Vibe

<img align="right" src="src/main/resources/assets/vibe/branding/ghost-static.png" alt="Vibe ghost mascot" width="120" height="120">

A client-side mod for **Minecraft 26.4 on Fabric**, with customizable ClickGUI themes,
HUD elements, ESP and an account manager. The Forge 1.8.9 edition is available as
**Vibe Legacy**.

[Download launcher](https://github.com/SkidderClub/Vibe/releases) · [Discord](https://dsc.gg/vibe-skidder-club) · [Changelog](docs/CHANGELOG.md)

## Minecraft 26.4 on Fabric

Vibe 1.0.0 targets Fabric. See the [Fabric guide](fabric/README.md) for controls, development and manual installation.

## Launch with Vibe Launcher (recommended)

1. Open [Releases](https://github.com/SkidderClub/Vibe/releases) and download **`VibeLauncher.jar`** from the launcher release's **Assets**.
2. Open it with **Java 8 or newer**. You can double-click the JAR or run `java -jar VibeLauncher.jar` from its download folder.
3. Select **Vibe 26.4** and press **Play**. The launcher installs the selected Vibe build, Minecraft 26.4, Java 25, Fabric Loader, Fabric API, Sodium, Iris, Simple Voice Chat, World Downloader and the extensions. The **Mods** and **Extensions** pages switch each of them on or off. Use **Vibe Legacy** for Forge 1.8.9.

Use the launcher's **Versions** page to switch builds for the selected game mode and read their release notes. The [extensions guide](docs/EXTENSIONS.md) lists all of them.

### Manual Forge installation

1. Install **Java 8** and **Forge 1.8.9-11.15.1.2318**.
2. Download `Vibe-1.8.9-<version>.jar` from [Releases](https://github.com/SkidderClub/Vibe/releases), or build it from source, and place it in your game directory's `mods/` folder.
3. Launch the Forge profile. Optional extension JARs go in `vibe/extensions-jar/` in the same game directory.

Use modules only where permitted by the server's rules. Vibe is client-only.

## Quick start

- **Right Shift** opens ClickGUI. Change its theme in **Client → ClickGUI → Theme**;
  choices include Skeet, Breeze, Lavalamp, Novoline, Diablo and Wurst.
- **H** opens the HUD editor. Both default keybinds can be changed.
- **Targets → Target Area**, **AutoRespawn**, **AutoBuff** and **Crafter** are covered in [Target areas and inventory automation](docs/AUTOMATION.md).
- **HUD Editor → Ghosts** adds the mascot. Choose **Static** for the single image or **Animated** for the sprite animation; flipping, size, opacity and body color are adjustable.
- **`.help`** lists chat commands; **Tab** completes them.
- **Alt Manager** in the main menu or server list manages accounts.
- **Meme → Phone** raises a phone running VibeOS. See [Phone controls and apps](docs/PHONE.md).
- **Visual → NoHurtCam**, **Client → ToggleSound**, and movable **HUD notifications**
  provide camera and toggle feedback. See [Controls and settings](docs/TOGGLE_FEEDBACK.md).

The following guides cover Vibe Legacy.

See the [GTA7 guide](docs/GTA7.md) for the expanded map, controls, upgrades, skins and save backups.
See the [GTA8 guide](docs/GTA8.md) for Los Vibes, an open city game with driving physics, traffic, police, weather and its own shader renderer.
See the [Battlefront 3 guide](docs/BATTLEFRONT3.md) for Star Wars battles, faction armies, credits and upgrades in the Meme category.
See [Custom models](docs/CUSTOM_MODELS.md) for CustomModelRenderer: knives in place of swords, characters
in place of the player model, Sketchfab downloads and your own glTF/GLB/OBJ files.
See [Music and visual effects](docs/MUSIC_AND_EFFECTS.md) for fog, Torus, radio,
the media HUD and audio-reactive waves. Fog is configured under **Visual → Ambience →
Effects → Fog**. Fog and CustomCrosshair also work in GTA7.

## Launcher details

The launcher downloads ready-made Vibe JARs from this repository's
[Releases](https://github.com/SkidderClub/Vibe/releases) and keeps downloaded builds in
`versions/`. Fabric and Forge use separate game directories, Java runtimes and mod sets.
The **Versions** page lists stable releases and development pre-releases.
With automatic updates enabled, the launcher follows the newest client build,
including pre-releases, unless you select an older build. **Update to latest**
clears that selection and returns to the newest available version.

It reads accounts from Vibe's encrypted vault, opens the Alt Manager for new
sign-ins, manages custom mods and extensions, shares menu themes with the client,
can start straight into GTA7 or GTA8, and shows game output in its console.
On Windows, launcher data is stored under `%APPDATA%\VibeLauncher`. Fabric worlds, settings
and mods are in `source\run\client-26.4\`, and the Legacy profile is in `source\run\client\`.

See [launcher/README.md](launcher/README.md) for features, data locations on other
platforms and release details. [Launcher error codes](docs/LAUNCHER_ERRORS.md)
explain errors such as `VL-101` and their fixes.
Developers can rebuild the launcher with `launcher\buildLauncher.bat` on Windows
or `sh launcher/buildLauncher.sh` on Linux/macOS.

## Build and run from source

Double-click `run.bat` on Windows to start the Fabric development client with Sodium, Iris and Simple Voice Chat.
See the [Fabric build instructions](fabric/README.md#build-and-verification) for Java 25 and Gradle setup.

For Forge development, use the [Legacy branch and its build guide](https://github.com/SkidderClub/Vibe/tree/Legacy#build-and-run-from-source).

## Checks

Run `build.bat` on Windows or `./gradlew build` on Linux and macOS with Java 25.
The build runs the tests of the client and its extensions and writes one JAR for each to `fabric/build/libs`.
The development client loads the extensions from those files. In an installed client,
put the core JAR in `mods` and the extension JARs you want in `vibe/extensions-jar`.

## Project layout

| Path | Contents |
| --- | --- |
| `fabric/src/main/java/dev/vibe/` | Fabric entry point, modules, screens, renderers and shared libraries |
| `fabric/src/main/resources/` | Fabric metadata, mixins, shaders and textures |
| `src/main/resources/` | Media, game assets, translations and other resources used by Fabric |
| `extensions/` | Sources and assets of the [extensions](docs/EXTENSIONS.md) |
| `fabric/src/test/` | Core tests and extension loading checks |
| `launcher/` | Standalone launcher |
| `tools/` | Launch workers and asset generators |
| `LICENSES/` | License texts and attribution |

## License and credits

Vibe combines code under [GPLv3](LICENSES/GPL-3.0.txt) with Schizoid-derived Fog, Torus and
media HUD components under AGPLv3. The [license and attribution guide](LICENSES/THIRD_PARTY_NOTICES.md)
explains the component terms, source-distribution duties and open release issues.
License texts and provenance are collected in `LICENSES/`; known gaps are listed
directly in the guide. `build` checks local license-document links and preserves
bundled libraries' embedded notices separately, with an inventory of the resolved
JARs under `META-INF/vibe/dependencies/INDEX.md`.

Open **Licenses & credits** in the main menu or pause menu to read the credits
and license texts offline. `.source` identifies the matching source archive;
distribute the build's `-sources.zip` alongside the JAR.
