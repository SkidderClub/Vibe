# Vibe 26.4 parity with Legacy

This comparison uses the 1.8.9 module registry at `1968377`. A registered counterpart means Fabric exposes the module under its Legacy name. Settings, modes, rendering and behavior need their own checks.

## What remains on main

This audit includes the features from [PR #23](https://github.com/SkidderClub/Vibe/pull/23), the protocol picker from [PR #24](https://github.com/SkidderClub/Vibe/pull/24), and the follow-up Legacy compatibility work.

| Area | Fabric on main | Remaining work |
| --- | --- | --- |
| Chat commands | Dot commands use Minecraft's completion list, Tab cycling and sent history. The hidden Easter egg command suggests events after `.e `. | Port the Janino runtime, event wrappers, and `.script` and `.scripts` commands. |
| Easter eggs | Shared calendar and startup quiz, first-person Halloween, native Christmas snow and Santa skin, New Year and Lunar New Year fireworks, April effects, and Pirate Token in chest windows. The crash prank checks the actual fullscreen state. | Compare each effect with Legacy in game, including triggering conditions and rendering. |
| Configs | JSON profiles and sessions, older Fabric properties imports, Legacy numeric bindings and HUD anchors, and online profiles. Local Chatter rules are sealed with the vault key. Unported HUD and module settings survive round trips. | Add migration rules where setting names or types differ. |
| Extensions | Fabric extension JAR discovery, lifecycle hooks, skin and cape overrides, friend cosmetic presets, and the separately built MoveFix example. | Port Cosmetica and LEGO, custom model providers, resource packs, and Statistics listeners. |
| ViaFabricPlus | Optional Lavalamp protocol picker in Multiplayer. | Verify connection translation with a 26.4-compatible upstream build. |
| HUD, menus and ClickGUI | All 34 HUD element names and all 14 ClickGUI theme names are available. | Compare actual settings, geometry and rendering. Priorities are refinements to Adjust, Augustus, Breeze and Wurst controls, HUD glass blur and refraction, full theme editing and previews, and Alt Manager/Multiplayer layout and transitions. |

### ViaFabricPlus integration

The Lavalamp **Protocol version** picker is in Multiplayer. Install a 26.4-compatible ViaFabricPlus JAR in the Fabric instance's `mods` directory and restart to enable protocol search and selection. ViaFabricPlus controls the actual translation. The picker shows installation information when the mod is absent.

ViaFabricPlus lists 26.3 as its latest supported client release. The upstream 26.4 build failed to resolve its translation dependencies, so live protocol changes and connections are awaiting a compatible build. [ViaFabricPlus releases](https://github.com/ViaVersion/ViaFabricPlus/releases) · [26.4 build](https://github.com/ViaVersion/ViaFabricPlus/actions/runs/48617152898)

| Category | Legacy registrations | Fabric counterparts | Missing registrations |
| --- | ---: | ---: | ---: |
| Combat | 23 | 23 | 0 |
| Visual | 42 | 42 | 0 |
| Movement | 23 | 23 | 0 |
| World | 16 | 16 | 0 |
| Meme | 17 | 6 | 11 |
| Client | 27 | 27 | 0 |
| Scripts | 1 | 0 | 1 |
| **Total** | **149** | **137** | **12** |

## Missing registrations

### Meme

Emote Wheel, Pocket Pets, NES Emulator, GTA7, GTA8, Battlefront 3, Girlfriend, Slots, Phone, Hypixel, Rewound Pit.

### Scripts

Scripts.

All Combat, Visual, Movement, World, and Client module registrations from Legacy are now present on Fabric 26.4. Legacy mini-games, dedicated standalone GUI workspaces (such as the AIAura Recorder GUI, Bed Defense Layout GUI, and Chatter Rule Editor GUI), and the Janino Scripts runtime remain to be ported.

## Differences in existing features

- **Visual modules.** All 42 names are present. ESP still uses a shared settings model. ChunkAnimation still offers Rise and Fade in Fabric, while Legacy has Rise, Drop, Slide and Grow. Ambience and Hitmarker still have fewer effect settings than Legacy.
- **MoveFix.** Fabric exposes the four Legacy movement policies, the third-person model and raycast controls, and the original return-speed range. The modern client still uses its own rotation hook points. Independently generated rotations, forced pathing inputs and integrations with unported modules need further work.
- **GUI Move.** Supports physical movement keys in the selected screens and restores vanilla input when typing or binding keys. The chat option controls MoveFix there. The Killaura and AutoWalk controls need their respective modules.
- **ClickGUI.** Skeet uses the Legacy icon assets and compact cards. Futuristic wraps category panels and restores the information header. The dropdown themes use their own panel geometry and settings controls. Wurst opens separate settings panels and Adjust uses an inline color picker. NeverLose uses its two-column card layout when space allows. Breeze shares Legacy's SVGs. Augustus uses Minecraft's widget backend, while Breeze and Xanax still need the full in-window profile workflows from Legacy.
- **HUD.** All 34 element names are available in Legacy order and use Legacy's default visibility. The analog Clock shares the Legacy face and color settings. Ghosts uses the original animated sprites and selective tint. The Watermark uses Legacy settings, tag wrapping, color effects and Novoline lettering. The Array List uses Legacy settings and presets, with native and Novoline fonts. Shared backdrop blur and some outline rendering still differ.
- **NameProtect.** Uses Legacy display aliases and text color settings in vanilla and custom chat, the tab list, the Dynamic Island, the Watermark and TargetHUD. The Watermark animates the text color and glow. Chat colors are chosen when messages are wrapped. ESP, world nameplates and the remaining HUD name labels still need integration.
- **DebugInfo.** Uses the Legacy rows, value thresholds, defaults and panel layout. Packet counts use the modern connection's rolling averages.
- **Menus.** The gamertag screen and language picker use Legacy identity and flag assets. The title screen uses the Legacy language flag and expandable changelog. Theme customization, transitions and per-screen parity in multiplayer and account screens still need work.
- **Inventory Editor.** Layout rules and saved slot assignments share the Legacy codec. Draw Position depends on Inventory Manager and ChestStealer, which are still missing.
- **Skeet editors and board games.** These screens use Legacy placement, palette and optional particles. Blur is still missing. Chess, Tic Tac Toe and 4 Wins share Legacy's rule engines, move history, robot opponents and invitation text.
- **Particles.** Legacy's simulation, glyphs and settings are shared. Targets for the missing NES Emulator, Cosmetics Editor and GTA7 screens are retained so those screens can use the same setting when ported.
- **Waifu.** Uses the Legacy presets, file selection, scale and gravity. The GTA7 screen target awaits its game port.
- **AutoFish.** Uses the synchronized bite state available in 26.4. The Legacy pause checks for unported combat and inventory modules await those modules. Only AutoFish uses the new hotbar controller so far.
