# Vibe 26.4 parity with Legacy

This comparison uses the 1.8.9 module registry at `1968377`. A registered counterpart means Fabric exposes the module under its Legacy name. Settings, modes, rendering and behavior need their own checks.

## What remains on main

This audit compares GitHub main at `62b4e89` with Legacy. PR #23 was reviewed separately at `108ef8d`. Its files do not count as shipped parity.

| Area | Fabric on main | Remaining work |
| --- | --- | --- |
| Chat commands | Vanilla slash commands. Menus provide some of the underlying local actions. | Port the dot-command dispatcher, aliases, module settings and Vibe chat feedback. Preserve local history and repeated Tab cycling. Cover profiles, friends, targets, waypoints, inventory dropping, models, NoteBot, scripts, extension status and source links. Keep `.e` hidden at the command root and in help. |
| Easter eggs | The April 1 startup color quiz is ported. | Port the date scheduler and hidden test commands, first-person Halloween pumpkin using the bundled vanilla texture, Christmas snow and Santa skin override, New Year and Lunar New Year fireworks with the midnight burst, April ambient creeper and game-window overlays, and the 1-in-1,000 chest Pirate Token effect with sound. Check that the effects stop on disconnect. |
| Configs | Atomic local properties profiles and HUD options. | Restore Legacy JSON import, save and preview, active profile and session recovery, local rename and folder access, selective visual/keybind loading, online profiles, and per-feature data such as Chatter rules and inventory layouts. Test a real Legacy profile and preservation of settings with no Fabric counterpart. |
| Extensions | Fabric mods load through Fabric Loader. There is no Fabric build of the Vibe extension API on main. | Restore Vibe descriptor discovery and validation, extension cleanup, module registration, activity/render callbacks, resources and player skin/model/cape and friend services. Port and test the actual example and Cosmetica extensions against Fabric. Forge binaries need a Fabric build. |
| ViaFabricPlus | No integration on main. | Add an optional integration and a Lavalamp protocol picker in Multiplayer. Verify connection translation after a 26.4-compatible upstream build is available. |
| HUD, menus and ClickGUI | All 34 HUD element names and all 14 ClickGUI theme names are available. | Compare actual settings, geometry and rendering. Priorities are refinements to Adjust, Augustus, Breeze and Wurst controls, HUD glass blur and refraction, full theme editing and previews, and Alt Manager/Multiplayer layout and transitions. |

[PR #23](https://github.com/SkidderClub/Vibe/pull/23) proposes major portions of the first four ports and additional modules. Its extension services and chat command coverage are partial. Its release packaging and launcher installation need correction before relying on the branch for distribution.

### ViaFabricPlus integration

The local Fabric work adds a Lavalamp **Protocol version** picker to Multiplayer. Install a 26.4-compatible ViaFabricPlus JAR in the Fabric instance's `mods` directory and restart to enable protocol search and selection. ViaFabricPlus controls the actual translation. The picker shows installation information when the mod is absent.

ViaFabricPlus lists 26.3 as its latest supported client release. The upstream 26.4 build failed to resolve its translation dependencies, so live protocol changes and connections are awaiting a compatible build. [ViaFabricPlus releases](https://github.com/ViaVersion/ViaFabricPlus/releases) · [26.4 build](https://github.com/ViaVersion/ViaFabricPlus/actions/runs/48617152898)

| Category | Legacy registrations | Fabric counterparts | Missing registrations |
| --- | ---: | ---: | ---: |
| Combat | 23 | 1 | 22 |
| Visual | 42 | 42 | 0 |
| Movement | 23 | 10 | 13 |
| World | 16 | 6 | 10 |
| Meme | 17 | 6 | 11 |
| Client | 27 | 13 | 14 |
| Scripts | 1 | 0 | 1 |
| **Total** | **149** | **78** | **71** |

## Missing registrations

### Combat

Projectile Dodge, Criticals, Pearl Catcher, Targets, AimAssist, Anti Fireball, Bow Aimbot, Projectile Aura, Backtrack, LagRange, TickBase, TimerRange, W-Tab, Sprint Reset, Reach, Velocity, LeftClicker, Killaura, AIAura, AIAura V2, AutoBuff, Picken Switch.

### Movement

Targetstrafe, Step, AntiVoid, Jesus, Phase, AutoWalk, Teleport, AntiAFK, Speed, Fly, LongJump, NoFall, AntiAim.

### World

Auto Water, Scaffold, Block In, Bed Defender, Inventory Manager, Crafter, ChestStealer, AutoTool, BedAura, NoteBot.

### Meme

Emote Wheel, Pocket Pets, NES Emulator, GTA7, GTA8, Battlefront 3, Girlfriend, Slots, Phone, Hypixel, Rewound Pit.

### Client

Music, Disabler, Blur, Statistics, Flag Detector, Debug, QOL, Shop Saver, Join Claim, RawMouseInput, Friends, HUD, Config Editor, Chatter.

### Scripts

Scripts.

The client can open the HUD editor, manage local profiles and friends, and play music in the HUD. Those paths cover some of the Client modules listed above. Legacy cloud configs, module settings and their full workspaces still need to be ported.

## Differences in existing features

- **Visual modules.** All 42 names are present. ESP still uses a shared settings model. ChunkAnimation still offers Rise and Fade in Fabric, while Legacy has Rise, Drop, Slide and Grow. Ambience and Hitmarker still have fewer effect settings than Legacy.
- **MoveFix.** Fabric exposes the four Legacy movement policies, the third-person model and raycast controls, and the original return-speed range. The modern client still uses its own rotation hook points. Independently generated rotations, forced pathing inputs and integrations with unported modules need further work.
- **GUI Move.** Supports physical movement keys in the selected screens and restores vanilla input when typing or binding keys. The chat option controls MoveFix there. The Killaura and AutoWalk controls need their respective modules.
- **ClickGUI.** The 14 theme names and the default Skeet theme match Legacy. Lavalamp follows Legacy's header measurements, numeric rows, mode highlights and resize grip. Several Fabric themes still share generic settings controls. Adjust, Augustus, Breeze and Wurst still differ from the Legacy workspaces in layout, controls or both.
- **HUD.** All 34 element names are available in Legacy order and use Legacy's default visibility. The analog Clock shares the Legacy face and color settings. Ghosts uses the original animated sprites and selective tint. The Watermark uses Legacy settings, tag wrapping, color effects and Novoline lettering. The Array List uses Legacy settings and presets, with native and Novoline fonts. Shared backdrop blur and some outline rendering still differ.
- **NameProtect.** Uses Legacy display aliases and text color settings in vanilla and custom chat, the tab list, the Dynamic Island, the Watermark and TargetHUD. The Watermark animates the text color and glow. Chat colors are chosen when messages are wrapped. ESP, world nameplates and the remaining HUD name labels still need integration.
- **DebugInfo.** Uses the Legacy rows, value thresholds, defaults and panel layout. Packet counts use the modern connection's rolling averages.
- **Menus.** The gamertag screen and language picker use Legacy identity and flag assets. The title screen uses the Legacy language flag and expandable changelog. Theme customization, transitions and per-screen parity in multiplayer and account screens still need work.
- **Profiles.** Fabric stores client options in its own properties format. Legacy profiles and HUD layouts are JSON.
- **Inventory Editor.** Layout rules and saved slot assignments share the Legacy codec. Draw Position depends on Inventory Manager and ChestStealer, which are still missing.
- **Friend Editor.** The Skeet roster and equipment preview are available. Cosmetic preset selection needs the Legacy extension service to be ported.
- **Skeet editors and board games.** These screens use Legacy placement, palette and optional particles. Blur is still missing. Chess, Tic Tac Toe and 4 Wins share Legacy's rule engines, move history, robot opponents and invitation text.
- **Particles.** Legacy's simulation, glyphs and settings are shared. Targets for the missing NES Emulator, Cosmetics Editor and GTA7 screens are retained so those screens can use the same setting when ported.
- **Waifu.** Uses the Legacy presets, file selection, scale and gravity. The GTA7 screen target awaits its game port.
- **AutoFish.** Uses the synchronized bite state available in 26.4. The Legacy pause checks for unported combat and inventory modules await those modules. Only AutoFish uses the new hotbar controller so far.
