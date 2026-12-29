# Vibe 1.0.0 for Fabric

The Fabric port targets Minecraft 26.4 and Java 25. For the released build, download [Vibe Launcher](https://github.com/SkidderClub/Vibe/releases/tag/launcher-v2.6.0) and choose **Vibe 26.4**. To run from source on Windows, double-click the repository's `run.bat`. Gradle loads Sodium 0.9.4, Iris 1.12.4, Simple Voice Chat 2.6.28 and World Downloader 1.6.2 in the Fabric development instance in `fabric/run`. You can set `VIBE_FABRIC_JAVA_HOME` to the path to your Java 25 JDK.

The startup console exits once a menu is visible. Logs continue in the repository's `logs` directory. Pass `--keep-console` to keep the console for the whole session.

## Controls

- **Multiplayer → Protocol version** lets you select a server version or use **Auto detect**. Vibe includes ViaFabricPlus 5.2.0, so no separate installation is needed.

- **Right Shift** opens ClickGUI. The theme selector switches between Legacy's category panels, card layouts, and dedicated workspaces. In Lavalamp, left-click a module to toggle it or right-click to open its settings. Middle-click a module to set its keybind.
- **H** opens the HUD editor. Drag a widget to move it, and drag its lower-right handle to resize it. The inspector controls visibility, scale and theme.
- **Custom Chat**, **Custom Hotbar**, **Custom Health**, and **Custom Tab** style Minecraft's own overlays. Custom Chat has separate width and height controls and preserves clickable text. Custom Tab can open while held or toggle on keypress.
- **Target HUD** shows recently attacked players and offers the Legacy theme list. **Scoreboard** styles the active sidebar, and **Notifications** stacks module and gameplay notices.
- **Radar** can show nearby player markers or a map of terrain already loaded by the client. **Kill Feed** and **Session Timeline** use observed events and server-provided death messages.
- **Custom GUIs** styles inventories, chests and other containers with native slots, item tooltips and controls. Select it in the HUD editor to preview the theme.
- **Tools** in ClickGUI and the pause menu opens the ESP, Block ESP, Friends, Keybinds, Config Profiles, Statistics, Session Timeline, Custom Models and Camera Rig screens. The death screen's **Explore** button opens a local camera view.
- **Custom Models** reads OBJ, glTF and GLB from `fabric/run/config/vibe/models/players` and `fabric/run/config/vibe/models/swords`. **Camera Rig** saves positions and plays nearby poses in order.
- **Themes** on the title screen has Legacy's preview cards and custom theme editor. Import a fragment shader or choose a built-in shader, then preview solid, fade and rainbow colours before saving. Lavalamp menus use Legacy's frost, refraction and panel transitions.
- **Alt Manager** keeps offline and Microsoft profiles in the encrypted Vibe vault. **Use account** switches the running session from the menu. **Auto login** selects the account for future launches.
- **ESP**, **Chest ESP** and **Item ESP** offer ShaderFire, ShaderGlow, ShaderWaves and ShaderGlass. You can combine them and choose a separate color for targets behind blocks.
- **ESP Editor** lets you drag 2D labels around the preview, resize them with the handle or mouse wheel, and edit color stops on the gradient strip. For **Image**, leave the filename empty to use the ghost or put a PNG or JPEG in `config/vibe/esp-images` and enter its filename. Images can be up to 1024 × 1024 pixels and 8 MiB.
- MoveFix provides shared rotation ownership, silent movement correction, direct movement and a smooth rotation return for Fabric modules.
- **Stats Checker** displays GommeHD SkyWars K/D, rank, and win rate above players in the **Stats** ESP element. Its settings control request delay, chat visibility, qualifying values, and temporary targets in ESP and Stalker.

- **Visual → Transparent Lava** controls the opacity of still and flowing lava. Alpha runs from 0 (invisible) to 255 (opaque).
- **Block ESP Editor** lets you search by block ID or name. Track a block, then switch Outline, Fill and Tracer independently. Click Color to edit hue, saturation, brightness and opacity. Click outside the picker or press Escape to apply. Reset restores the block defaults.
- **Client → Cosmetics Editor** manages local outfits. Use **Visual → Cosmetics** to show them. The Friend Editor assigns outfits to friends. Both come from the Cosmetic-Extension.

## Build and verification

Run these commands from `fabric` with Java 25:

```powershell
.\gradlew.bat build
.\gradlew.bat runClientGameTest
```

The build produces `build/libs/Vibe-Fabric-26.4-1.0.0.jar`. For a normal Minecraft instance, install Fabric Loader 0.20.1 or later for Minecraft 26.4 and place the Vibe JAR and Fabric API for 26.4 in `mods`.

Fabric settings live in `fabric/run/config/vibe`. The Forge 1.8.9 version and launcher are on the [Legacy branch](https://github.com/SkidderClub/Vibe/tree/Legacy).

Legacy-only gameplay features still have screens to port, including Chatter, Animus, and the Bed Defense Layout Manager. Some visual modules offer a smaller option set on Fabric. The Bar widget currently tracks block breaking, and Match Countdowns reads the active scoreboard.
