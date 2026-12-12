# Vibe 26.4 parity with Legacy

This comparison uses the 1.8.9 module registry at `1968377`. A registered counterpart means Fabric exposes the module under its Legacy name. Settings, modes, rendering and behavior need their own checks.

## What remains in the Fabric port

This audit includes the features from [PR #23](https://github.com/SkidderClub/Vibe/pull/23), the protocol picker from [PR #24](https://github.com/SkidderClub/Vibe/pull/24), and the follow-up Legacy compatibility work.

| Area | Fabric on main | Remaining work |
| --- | --- | --- |
| Chat commands | Dot commands use Minecraft's completion list, Tab cycling and sent history. The hidden Easter egg command suggests events after `.e `. | Compare command settings and feedback with Legacy as new modules are ported. |
| Easter eggs | Shared calendar and startup quiz, first-person Halloween, native Christmas snow and Santa skin, New Year and Lunar New Year fireworks, April effects, and Pirate Token in chest windows. The crash prank checks the actual fullscreen state. | Compare each effect with Legacy in game, including triggering conditions and rendering. |
| Configs | JSON profiles and sessions, older Fabric properties imports, Legacy numeric bindings and HUD anchors, and online profiles. Local Chatter rules are sealed with the vault key. Unported HUD and module settings survive round trips. | Add migration rules where setting names or types differ. |
| Extensions | Fabric extension JAR discovery, lifecycle hooks, skin and cape overrides, friend cosmetic presets, and the separately built MoveFix example. | Port Cosmetica and LEGO, custom model providers, resource packs, and Statistics listeners. |
| ViaFabricPlus | Optional Lavalamp protocol picker in Multiplayer. | Verify connection translation with a 26.4-compatible upstream build. |
| HUD, menus and ClickGUI | All 34 HUD element names and all 14 ClickGUI theme names are available. The Themes menu has shader thumbnails, imported shaders and live custom previews. HUD glass uses a shared scene capture for blur and refraction. | Verify each theme against Legacy at multiple GUI scales and finish the remaining screen-specific layouts. |

### ViaFabricPlus integration

The Lavalamp **Protocol version** picker is in Multiplayer. Install a 26.4-compatible ViaFabricPlus JAR in the Fabric instance's `mods` directory and restart to enable protocol search and selection. ViaFabricPlus controls the actual translation. The picker shows installation information when the mod is absent.

ViaFabricPlus lists 26.3 as its latest supported client release. The upstream 26.4 build failed to resolve its translation dependencies, so live protocol changes and connections are awaiting a compatible build. [ViaFabricPlus releases](https://github.com/ViaVersion/ViaFabricPlus/releases) · [26.4 build](https://github.com/ViaVersion/ViaFabricPlus/actions/runs/48617152898)

| Category | Legacy registrations | Fabric counterparts | Missing registrations |
| --- | ---: | ---: | ---: |
| Combat | 23 | 23 | 0 |
| Visual | 42 | 42 | 0 |
| Movement | 23 | 23 | 0 |
| World | 16 | 16 | 0 |
| Meme | 17 | 17 | 0 |
| Client | 27 | 27 | 0 |
| **Total** | **148** | **148** | **0** |

## Meme modules

The remaining ports cover Emote Wheel, Pocket Pets, NES Emulator, GTA7, GTA8, Battlefront 3, Girlfriend, Slots, Phone, Hypixel and Rewound Pit. GTA7, GTA8 and Battlefront 3 share the original game source and need an OpenGL 3.3 compatibility context. Phone uses the VibeOS layout and app logic with the Legacy arm and jointed thumb projected into the GUI. Rewound Pit identifies the mode from the sidebar. Hypixel and Rewound Pit need live-server checks.

## Differences in existing features

- **Visual modules.** All 42 names are present. Ambience uses Legacy's Effects multiselect, shared fog and celestial settings, depth-based Kawase and Gaussian blur, and the original sun and moon shader adapted to 26.4. The client samples environmental lighting at the selected time. Shine and the other atmospheric effects still need visual comparison. ChunkAnimation uses Legacy's Rise, Drop and Slide settings and easing. Grow requires a mesh-scale transform. Hitmarker's effect settings still differ.
- **ESP editor.** The Skeet editor uses Legacy's collapsible settings groups, player, friend and target profiles, chest types and item samples. It supports the four shader modes with separate controls and global gradients, Image ESP, Skeletal and Chams. Tags share the same draggable layout between the preview and gameplay. Shader ESP compares packed outline depth with scene depth per pixel. The outline mask lacks surface normals and hidden skin colors, so Chams shades the silhouette and samples scene color for visible skin. Image ESP uses a center ray for occlusion. Chest and item previews use fallback artwork before joining a world.
- **MoveFix.** Fabric exposes the four Legacy movement policies, the third-person model and raycast controls, and the original return-speed range. The modern client still uses its own rotation hook points. Independently generated rotations, forced pathing inputs and integrations with unported modules need further work.
- **GUI Move.** Supports physical movement keys in the selected screens and restores vanilla input when typing or binding keys. The chat option controls MoveFix there. The Killaura and AutoWalk controls need their respective modules.
- **ClickGUI.** Skeet uses the Legacy icon assets and compact cards. Futuristic wraps category panels and restores the information header. The dropdown themes use their own panel geometry and settings controls. Wurst opens separate settings panels and Adjust uses an inline color picker. NeverLose uses its two-column card layout when space allows. Breeze shares Legacy's SVGs. Augustus uses Minecraft's widget backend, while Breeze and Xanax still need the full in-window profile workflows from Legacy.
- **Lavalamp ClickGUI.** The resize grip follows the lower-right corner, with separate input handling for scroll tracks, inline colors and mode lists. The on/off controls and module indicators use animated rounded shapes.
- **HUD editor.** All 34 elements are in Legacy order. The preview uses a live backdrop and the inspector scrolls independently of its theme grid. The HUD uses shared settings for overlays, dashboards, notifications, music, progress and Target HUD. LiquidGlass and Lavalamp expose the shared glass controls in the inspector. Imported positions and anchors are migrated from Legacy profiles.
- **Music.** The HUD and ClickGUI edit the same media settings. Fabric uses Legacy's media service, artwork renderer, timeline layout and spectrum controls. The 26.4 renderer draws the waves with gradient columns. Live radio and Windows media playback still need a listening test.
- **HUD rendering.** Custom Health includes the three health styles and applies color grading only to that element. Custom GUIs keeps Fabric's native slots, recipe book and modern screens. Custom Hotbar keeps the offhand and attack meter. Fonts, transitions and per-theme geometry still need comparison at different resolutions.
- **HUD data.** Session Info tracks walking distance per account for this client run. The Bar can show timers and break progress exposed by Fabric modules. It still needs the exact Legacy flight state and the missing Blink and Chatter BlinkPhase timers.
- **NameProtect.** Uses display aliases in chat, the tab list, the Dynamic Island, the Watermark, Target HUD and player ESP labels. The Watermark animates the text color and glow. Chat colors are chosen when messages are wrapped. World nameplates and other HUD labels still need integration.
- **DebugInfo.** Uses the Legacy rows, value thresholds, defaults and panel layout. Packet counts use the modern connection's rolling averages.
- **Menus.** The gamertag screen and language picker use Legacy identity and flag assets. The title screen uses the Legacy language flag and expandable changelog. Theme customization, transitions and per-screen parity in multiplayer and account screens still need work.
- **Inventory Editor.** Layout rules and saved slot assignments share the Legacy codec. Draw Position depends on Inventory Manager and ChestStealer, which are still missing.
- **Skeet editors and board games.** These screens use Legacy placement, palette and optional particles. Blur is still missing. Chess, Tic Tac Toe and 4 Wins share Legacy's rule engines, move history, robot opponents and invitation text.
- **Particles.** Legacy's simulation, glyphs and settings are shared. The NES Emulator and GTA7 screens use their corresponding targets.
- **Waifu.** Uses the Legacy presets, file selection, scale and gravity, including the GTA7 screen target.
- **AutoFish.** Uses the synchronized bite state available in 26.4. The Legacy pause checks for unported combat and inventory modules await those modules. Only AutoFish uses the new hotbar controller so far.
