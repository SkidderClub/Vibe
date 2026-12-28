# Vibe Launcher

`VibeLauncher.jar` runs on Java 8 or newer. For **Vibe 26.4**, it installs Minecraft,
Fabric Loader, Fabric API, Sodium, Iris, Simple Voice Chat, World Downloader and a private Java 25 runtime. **Vibe Legacy**
uses Forge 1.8.9, OptiFine and a private Java 8 runtime. The launcher downloads
both editions as ready-made JARs from GitHub Releases.

## Features

- **Play bar on every page** with the selected account, the game mode, live
  progress (version download, Minecraft setup, game start) and a Stop button.
- **Versions page**: installed builds, every release on GitHub, switching,
  removing, release notes and one **Update to latest** action. The chosen JAR is
  the only Vibe build in `mods/`, so version changes are instant.
- **Game modes** include Vibe 26.4, Vibe Legacy, GTA7 and GTA8: Los Vibes.
  New launcher profiles default to Vibe 26.4.
- **Accounts** from Vibe's encrypted vault, with skin heads. The launcher only
  reads names and UUIDs; refresh tokens are skipped while parsing and the
  decrypted buffer is wiped. *Add account* starts Vibe directly in its Alt
  Manager for Microsoft or offline sign-in. *Automatic* leaves the choice to
  Vibe's Auto Login.
- **Home** with the account's real skin and cape as a rotating 3D model, framed
  by Vibe's default 2D ESP, plus the newest changelog entries.
- **Mods** has a switch for every mod Vibe 26.4 starts with, such as Sodium, Iris or
  World Downloader, and buttons to select or unselect all of them. Your own JARs for the
  selected edition can be added, switched off or removed.
- **Appearance**: the six menu themes are shared with Vibe in both directions.
- **Changelog** with every update by date, read from `docs/CHANGELOG.md` on GitHub. The
  launcher JAR contains a copy for use without a connection.
- **Extensions** for the selected edition. Vibe 26.4 offers every
  [extension of its release](../docs/EXTENSIONS.md) and downloads the switched-on ones
  with the matching Vibe version. In Vibe Legacy, Cosmetica is
  enabled by default and the example Test module is optional.
  Use **Add JAR** or drag a custom extension JAR onto the window to install it.
  Installed extensions have enable/disable switches and can be removed. Their
  settings and progress remain in the persistent profile when disabled.
- **Settings**: memory, what happens to the window when Minecraft starts,
  automatic version updates, Java 8, folders, import of `options.txt` and
  resource packs from `.minecraft`, repair of the game files and the active
  version.
- **Console** with Minecraft output, highlighted errors and the log files.
- English and German interface (follows Vibe's language, then the system).

## Build

Run `launcher\buildLauncher.bat` on Windows or `launcher/buildLauncher.sh` on
Linux and macOS with JDK 11 or newer (JDK 21 recommended). Both compile the
sources for Java 8, run the tests in `test/` and write:

- `launcher/VibeLauncher.jar`
- `launcher/build/VibeLauncher.jar.sha256`

Pass `--skip-tests` to package without testing. There are no external dependencies.

## How it works

Everything lives in the launcher's data folder: `%APPDATA%\VibeLauncher` on
Windows, `~/Library/Application Support/VibeLauncher` on macOS and
`~/.local/share/VibeLauncher` on Linux.

| Path | Contents |
| --- | --- |
| `versions/<tag>/` | Downloaded JARs and release notes for the tag. |
| `minecraft/` | Minecraft 1.8.9, Forge, OptiFine, libraries, natives and assets, prepared once. |
| `minecraft-26.4/` | Minecraft 26.4, Fabric Loader, libraries and assets. |
| `minecraft/.stamp` | Marks the prepared game files and their platform/asset index. |
| `source/run/client/` | Vibe's persistent game profile: worlds, options, accounts, mods, crash reports. |
| `source/run/client-26.4/` | Fabric's separate game profile, with Vibe settings under `config/vibe/`. |
| `source/run/client/mods/` | Your custom mods plus the selected Vibe JAR. |
| `source/run/client/vibe/accounts/` | Account vault (`accounts.vault`) and key (`accounts.key`). |
| `runtime/temurin-8` | Private Java 8 runtime, SHA-256 verified, started with Minecraft. |
| `runtime/temurin-25` | Private Java 25 runtime for Minecraft 26.4. |
| `cache/releases.json` | The last GitHub release list, so versions stay visible offline. |
| `cache/changelog.md` | The last changelog read from GitHub. |
| `cache/skins/` | Cached skins and capes. |
| `logs/launcher.log`, `logs/game/` | Launcher log and one log per game session. |
| `launcher.properties` | Launcher settings, including the selected version. |

The old `source/` checkout is no longer downloaded or updated; only its
`run/client` folder is reused so worlds, settings and mods stay where they are.
A leftover checkout can be deleted without losing the game profile.

**Versions** shows releases with a JAR for the selected edition. The launcher follows
the newest build, including pre-releases. Choosing an older build pins it for that
edition. Select *Follow latest* to clear the pin. The launcher checks the JAR
against GitHub's SHA-256 digest or the matching `.sha256` file before installing it.

**Legacy launch.** The launcher prepares Minecraft once: the Mojang version manifest
and 1.8.9 metadata, the client JAR, vanilla libraries, natives and assets, the
Forge installer profile and universal JAR, and OptiFine. It then starts
`net.minecraft.launchwrapper.Launch` directly with Java 8, using Forge's
argument template and `optifine.OptiFineForgeTweaker`. Vibe JARs never enter the
classpath; the selected one is loaded from `mods/` like any Forge mod. Vibe
writes `VIBE_LAUNCH_READY_FILE` when its first screen is drawn, which marks the
game as running. On Java 9+ a restarted launcher reconnects to a running game;
Stop ends Minecraft on every Java version.

**Fabric launch.** Fabric Loader starts the game using the isolated 26.4 profile.
The launcher marks it ready once Vibe draws its first interactive screen.

**Bridge.** Before each launch the launcher writes
`run/client/vibe/launcher.properties` (`mode` = `vibe`, `gta7`, `gta8` or
`accounts`, plus `selectedUuid`/`selectedName`) and the theme in
`run/client/vibe/menu.properties`. No credentials are ever written.

## Publishing

`.github/workflows/release.yml` publishes everything as releases of `SkidderClub/Vibe`:

| Trigger | Release |
| --- | --- |
| Every push to `main` | Fabric pre-release `v<version>-dev.<run>` with a JAR and SHA-256 checksum. Only the newest 15 development releases are kept. |
| Tag `v<version>` matching `version` in `fabric/build.gradle` | Full Fabric release with notes from `docs/CHANGELOG.md`. |
| Tag `launcher-v<version>` matching `VibeLauncher.VERSION` | Launcher release with `VibeLauncher.jar` and `VibeLauncher.jar.sha256`. |

To release Vibe, set `version` in `fabric/build.gradle`, merge to `main`, then push the
matching tag. To release the launcher, raise
`VERSION` in `VibeLauncher.java`, merge, then push `launcher-v<version>`. The newest
launcher release also updates the fixed download link used by the website.

## Launcher releases

At startup, the launcher checks the GitHub releases of `SkidderClub/Vibe` for
a newer launcher JAR. When one is available, a notification shows its version
and links directly to the JAR. Automatic launcher updates are enabled by default
and can be turned off under **Settings → Updates**.

For an automatic install, the launcher downloads and verifies the JAR using
GitHub's SHA-256 digest or the matching `.sha256` asset. A helper replaces the
current JAR and restarts the launcher. **Download JAR** stays available under
**Settings → Updates** if you need to replace it manually.

## Troubleshooting

Every error has a code such as `VL-101` (no internet connection) or `VL-610`
(Forge could not be downloaded). It appears in the toast, in the play bar and in
the console, together with a one-line fix; *How to fix* opens its section in
[docs/LAUNCHER_ERRORS.md](../docs/LAUNCHER_ERRORS.md), the full guide to every
code. The hundreds group the cause: 1xx internet, 2xx files, 3xx Java, 4xx Vibe
download, 5xx the older Gradle build, 6xx Minecraft, 7xx launcher, 8xx mods,
900 unexpected.

Crashes are diagnosed from Minecraft's output and the crash report, so they name
the actual cause (out of memory, graphics driver, missing natives, mod conflict,
...). Downloads check the free disk space first, and read timeouts are retried
instead of being treated as a cancel.

- **Crashes or broken game files:** Settings → Troubleshooting → *Repair game files*
  downloads Minecraft, Forge and OptiFine again and keeps versions and the profile.
- **Broken version JAR:** *Reinstall Vibe* downloads the active version again.
- **Java problems:** Settings → Java → *Reinstall*.
- The console's *Launcher log* and *Game log* buttons open the files to attach to a bug report.

New codes are added to `ErrorCode` with an English title and fix, their German translation in `I18n`
and a `### VL-xxx` section in the guide; the launcher tests check all three.
