# Vibe 0.0.8 for Fabric

The Fabric port targets Minecraft 26.4 and Java 25. On the Fabric branch, double-click the repository's `run.bat` to launch it. The script starts the Fabric development instance in `fabric/run`. You can set `VIBE_FABRIC_JAVA_HOME` to the path to your Java 25 JDK.

## Controls

- **Right Shift** opens ClickGUI. Its theme selector shows the 1.8.9 theme names with Fabric layouts, palettes, search and settings.
- **H** opens the HUD editor. Drag a widget to move it, and drag its lower-right handle to resize it. The inspector controls visibility, scale and theme.
- **Custom Chat**, **Custom Hotbar**, **Custom Health**, and **Custom Tab** style Minecraft's own overlays. Custom Chat has separate width and height controls and preserves clickable text. Custom Tab can open while held or toggle on keypress.
- **Target HUD** shows recently attacked players. **Scoreboard** styles the active sidebar, and **Notifications** stacks module toggles.
- Inventory, Block Counter, Motion Graph, Network Graph, CPS, CPS Graph, and a numeric Health widget can be enabled in the HUD editor.
- **Themes** on the title screen previews the selected background and lets you change the menu style and accent. Lavalamp menus use the Legacy frost and refraction passes and resize the glass panel between screens.
- **Alt Manager** keeps offline and Microsoft profiles in the encrypted Vibe vault. Select **Use next launch** and restart to apply a saved profile.
- **ESP**, **Chest ESP** and **Item ESP** offer ShaderFire, ShaderGlow, ShaderWaves and ShaderGlass. You can combine them and choose a separate color for targets behind blocks.
- MoveFix provides shared rotation ownership, silent movement correction, direct movement and a smooth rotation return for Fabric modules.

## Build and verification

Run these commands from `fabric` with Java 25:

```powershell
.\gradlew.bat build
.\gradlew.bat runClientGameTest
```

The build produces `build/libs/Vibe-Fabric-26.4-0.0.8.jar`. For a normal Minecraft instance, install Fabric Loader 0.20.1 or later for Minecraft 26.4 and place the Vibe JAR and Fabric API for 26.4 in `mods`.

Fabric settings live in `fabric/run/config/vibe`. The Forge 1.8.9 version and launcher are on the [Legacy branch](https://github.com/SkidderClub/Vibe/tree/Legacy).
