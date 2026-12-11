# Vibe 26.4 parity with Legacy

This comparison uses the 1.8.9 module registry at `1968377`. A registered counterpart means Fabric exposes the module under its Legacy name. Settings, modes, rendering and behavior need their own checks.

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
- **ClickGUI.** The 14 theme names and the default Skeet theme match Legacy. Lavalamp follows Legacy's header measurements, numeric rows, mode highlights and resize grip. Several Fabric themes still share generic settings controls. Adjust, Augustus, Breeze and Wurst still differ from the Legacy workspaces in layout, controls or both.
- **HUD.** All 34 element names are available in Legacy order and use Legacy's default visibility. The analog Clock shares the Legacy face and color settings. Ghosts uses the original animated sprites and selective tint. The Watermark uses Legacy settings, tag wrapping, color effects and Novoline lettering. The Array List uses Legacy settings and presets, with native and Novoline fonts. Shared backdrop blur and some outline rendering still differ.
- **NameProtect.** Uses Legacy display aliases and text color settings in vanilla and custom chat, the tab list, the Dynamic Island, the Watermark and TargetHUD. The Watermark animates the text color and glow. Chat colors are chosen when messages are wrapped. ESP, world nameplates and the remaining HUD name labels still need integration.
- **DebugInfo.** Uses the Legacy rows, value thresholds, defaults and panel layout. Packet counts use the modern connection's rolling averages.
- **Menus.** The gamertag screen and language picker use Legacy identity and flag assets. The title screen uses the Legacy language flag and expandable changelog. Theme customization, transitions and per-screen parity in multiplayer and account screens still need work.
- **Chat commands.** Normal dot commands use Minecraft's completion list, Tab cycling and sent history. The hidden Easter egg command only suggests event names after `.e `. The Legacy `.script` and `.scripts` commands still depend on the Janino runtime and packet/event wrappers.
- **Easter eggs.** Fabric shares the calendar, event schedule and startup quiz plates. It uses first-person-only Halloween, Christmas snow and Santa skin, New Year fireworks, the April Fools effects and Pirate Token for chest windows. The fullscreen prank reads actual window state. Comparing the final effect rendering with Legacy still needs an in-game visual pass.
- **Profiles.** Fabric loads JSON profiles and sessions, including Legacy numeric bindings and HUD anchors. Local profiles can restore encrypted Chatter rules with the matching vault key. Unported HUD and module settings survive round trips. Settings whose port uses different names or types still need individual migration rules.
- **Inventory Editor.** Layout rules and saved slot assignments share the Legacy codec. Draw Position depends on Inventory Manager and ChestStealer, which are still missing.
- **Friend Editor and extensions.** The Skeet roster can use a Fabric add-on's cosmetic profile service. Fabric supports optional extension JARs, lifecycle hooks, the skin and cape services, and the separately built MoveFix example. The Cosmetica and LEGO JARs, custom model providers, extension resource packs and Statistics listeners still need porting.
- **ViaFabricPlus.** Multiplayer has an optional Lavalamp protocol picker using the add-on's public API. A compatible upstream Fabric 26.4 build is required to translate connections.
- **Skeet editors and board games.** These screens use Legacy placement, palette and optional particles. Blur is still missing. Chess, Tic Tac Toe and 4 Wins share Legacy's rule engines, move history, robot opponents and invitation text.
- **Particles.** Legacy's simulation, glyphs and settings are shared. Targets for the missing NES Emulator, Cosmetics Editor and GTA7 screens are retained so those screens can use the same setting when ported.
- **Waifu.** Uses the Legacy presets, file selection, scale and gravity. The GTA7 screen target awaits its game port.
- **AutoFish.** Uses the synchronized bite state available in 26.4. The Legacy pause checks for unported combat and inventory modules await those modules. Only AutoFish uses the new hotbar controller so far.
