# Vibe 0.0.8 for Fabric

This is the first Minecraft 26.4 port. The repository root still contains the original Forge build. The Fabric build keeps its development instance in `fabric/run` and stores client settings in the instance's `config/vibe` directory.

## Build and launch

Use Java 25. From this directory on Windows:

```powershell
.\gradlew.bat build
.\gradlew.bat runClient
```

Run `.\gradlew.bat runClientGameTest` to verify the menus, rotation hooks and ESP in a disposable single-player world.

The build produces `build/libs/Vibe-Fabric-26.4-0.0.8.jar`. For a normal Minecraft instance, install Fabric Loader 0.20.1 or later for Minecraft 26.4 and put the Vibe JAR and Fabric API for 26.4 in `mods`.

## Included in this version

- The Vibe title screen opens Minecraft's world, multiplayer, Realms, language and options screens. It also opens Alt Manager and ClickGUI.
- Alt Manager saves offline and Microsoft profiles in the existing encrypted Vibe vault format. **Add Microsoft account** opens the device-code flow. Use **Use next launch** and restart Minecraft to select a saved profile. **Use launcher** restores the identity supplied by your launcher.
- Right Shift opens ClickGUI in-game. The port includes Lavalamp, Vibe, Skeet and Wurst styling for the shared settings window.
- MoveFix provides rotation ownership, silent movement correction, direct movement and a smooth rotation return for Fabric modules that request a rotation.
- Player and Chest ESP support outlines, fill, range, color and optional depth bypass through Minecraft's renderer. NoBob, NoHurtCam and FullBright are available under Visual.

Legacy ClickGUI layouts, shader ESP effects, live account switching and the remaining modules are outside this first milestone. Use a separate Minecraft game directory for the Fabric instance if you also run Vibe 1.8.9.
