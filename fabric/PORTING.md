# Vibe 26.4 parity with Legacy

This comparison uses the 1.8.9 module registry at `edb39f8`. A registered counterpart means Fabric exposes the module under its Legacy name. Settings, modes, rendering and behavior need their own checks.

| Category | Legacy registrations | Fabric counterparts | Missing registrations |
| --- | ---: | ---: | ---: |
| Combat | 23 | 1 | 22 |
| Visual | 42 | 42 | 0 |
| Movement | 23 | 9 | 14 |
| World | 16 | 5 | 11 |
| Meme | 17 | 5 | 12 |
| Client | 27 | 11 | 16 |
| Scripts | 1 | 0 | 1 |
| **Total** | **149** | **73** | **76** |

## Missing registrations

### Combat

Projectile Dodge, Criticals, Pearl Catcher, Targets, AimAssist, Anti Fireball, Bow Aimbot, Projectile Aura, Backtrack, LagRange, TickBase, TimerRange, W-Tab, Sprint Reset, Reach, Velocity, LeftClicker, Killaura, AIAura, AIAura V2, AutoBuff, Picken Switch.

### Movement

Targetstrafe, Step, AntiVoid, Jesus, Phase, AutoWalk, Teleport, AntiAFK, NoSlow, Speed, Fly, LongJump, NoFall, AntiAim.

### World

Auto Water, AutoFish, Scaffold, Block In, Bed Defender, Inventory Manager, Crafter, ChestStealer, AutoTool, BedAura, NoteBot.

### Meme

Emote Wheel, Bigbrain, Pocket Pets, NES Emulator, GTA7, GTA8, Battlefront 3, Girlfriend, Slots, Phone, Hypixel, Rewound Pit.

### Client

Music, Disabler, Blur, Statistics, Flag Detector, Debug, DebugInfo, QOL, Shop Saver, Join Claim, RawMouseInput, Friends, HUD, NameProtect, Config Editor, Chatter.

### Scripts

Scripts.

The client can open the HUD editor, manage local profiles and friends, and play music in the HUD. Those paths cover some of the Client modules listed above. Legacy cloud configs, module settings and their full workspaces still need to be ported.

## Differences in existing features

- **Visual modules.** All 42 names are present. ESP still uses a shared settings model. ChunkAnimation still offers Rise and Fade in Fabric, while Legacy has Rise, Drop, Slide and Grow. Ambience and Hitmarker still have fewer effect settings than Legacy.
- **MoveFix.** Fabric exposes the four Legacy movement policies, the third-person model and raycast controls, and the original return-speed range. The modern client still uses its own rotation hook points. Independently generated rotations, forced pathing inputs and integrations with unported modules need further work.
- **GUI Move.** Supports physical movement keys in the selected screens and restores vanilla input when typing or binding keys. The chat option controls MoveFix there. The Killaura and AutoWalk controls need their respective modules.
- **ClickGUI.** The 14 theme names and the default Skeet theme match Legacy. Lavalamp now follows Legacy's header measurements and highlights mode choices. Several Fabric themes still share generic settings controls. Adjust, Augustus, Breeze and Wurst still differ from the Legacy workspaces in layout, controls or both.
- **HUD.** All 34 element names are available in Legacy order and use Legacy's default visibility. The analog Clock shares the Legacy face and color settings. Ghosts uses the original animated sprites and selective tint. Other widgets still need their complete settings and rendering, including the Watermark and Array List.
- **Menus.** The gamertag screen and language picker use Legacy identity and flag assets. The main menu, multiplayer and account screens still use Fabric layouts and rendering backends. Theme customization, transitions and per-screen visual parity still need work.
- **Profiles.** Fabric stores client options in its own properties format. Legacy profiles and HUD layouts are JSON.
- **Inventory Editor.** Layout rules and saved slot assignments share the Legacy codec. Draw Position depends on Inventory Manager and ChestStealer, which are still missing.
- **Friend Editor.** The Skeet roster and equipment preview are available. Cosmetic preset selection needs the Legacy extension service to be ported.
- **Skeet editors and board games.** These screens use Legacy placement, palette and optional particles. Blur is still missing. Chess, Tic Tac Toe and 4 Wins share Legacy's rule engines, move history, robot opponents and invitation text.
- **Particles.** Legacy's simulation, glyphs and settings are shared. Targets for the missing NES Emulator, Cosmetics Editor and GTA7 screens are retained so those screens can use the same setting when ported.
- **Waifu.** Uses the Legacy presets, file selection, scale and gravity. The GTA7 screen target awaits its game port.
