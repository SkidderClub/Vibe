package dev.vibe.ui.menu;

/** Static release notes used by the expandable main-menu changelog. */
public final class VibeChangelog {
    private static final Entry[] ENTRIES = {
            new Entry("02.01.2027", new String[] {
                    "+ Border in QOL marks where you walked up to the world border and flies you up with a hotkey"
            }),
            new Entry("01.01.2027", new String[] {
                    "+ Custom rotations in Killaura: aim point, curves, mouse, tracking, overshoot and hand",
                    "+ Graphs in the settings that you can drag, with a live preview of the rotation",
                    "+ Advanced cooldown with Wait For Critical in Killaura",
                    "+ Low Fire in Visual lowers the flames on your screen while you burn",
                    "~ Killaura stops sprinting for a critical",
                    "~ Custom rotations turn, follow and correct more calmly",
                    "~ Killaura's Lockview moves the camera smoothly in every frame",
                    "~ N an o Glow no longer crashes the game when a server's resource pack loads"
            }),
            new Entry("31.12.2026", new String[] {
                    "+ Several companions at once in Girlfriend",
                    "+ Cedric talks when you die, get low, eat, fight and more",
                    "+ Cedric helps in fights and rides Carl or Anton",
                    "+ China Hat and Comic Sans for Cedric",
                    "+ You can hit your pocket pets",
                    "~ Companions keep up on ice and difficult ground, and only teleport when they are lost",
                    "~ One Vibe Case in Slots: 45% CounterStrike, 45% Valorant, 10% gloves",
                    "~ Cedric's voice lines are cleaned of Minecraft sounds",
                    "~ Backtrack keeps pings in order with the packets it holds back"
            }),
            new Entry("30.12.2026", new String[] {
                    "+ Glove Case and Valorant Case in Slots",
                    "+ Inventory for your skins with a 3D view, in Slots with I or from CustomModelRenderer",
                    "+ Jump in the casino with Space",
                    "+ Cedric is the new default in Girlfriend, rigged and animated",
                    "+ Girlfriend can use your own rigged and animated 3D model, with sliders for its proportions",
                    "+ Cedric says one of 75 voice lines when you hit him",
                    "+ Dye its shirt and print your own text on it",
                    "~ The CounterStrike weapons and the inspect key moved from Animations to CustomModelRenderer",
                    "~ Weapon Skins in CustomModelRenderer switches between Slots and your own models",
                    "~ The casino shows a key only when you look at something you can use"
            }),
            new Entry("29.12.2026", new String[] {
                    "+ Browser in Meme: Firefox with uBlock Origin inside Minecraft, with saved logins and tabs",
                    "+ Browser HUD element for videos and livestreams while you play",
                    "+ Open links from chat in Vibe Browser",
                    "+ MCF adds or removes a friend with the mouse wheel or your own key, at any distance",
                    "+ Particle Modifier changes the speed of particles and lets them glow",
                    "+ Every menu theme has its own loading animation for worlds and servers",
                    "+ Snow in the menus from 1 December to 15 January",
                    "~ Direct Connect, Add Server and other Minecraft screens use your menu theme",
                    "~ One Weapon Case for all weapon and knife skins, for 15",
                    "~ InventoryManager, Inventory Highlight and ChestStealer judge enchantments correctly",
                    "~ NameProtect covers the scoreboard, titles, boss bars and more",
                    "~ Freecam can see from inside blocks",
                    "~ The Esc menu is centred again",
                    "~ No more crash without a microphone"
            }),
            new Entry("28.12.2026", new String[] {
                    "+ Jump League in Movement runs one parkour module after the other, loots ender chests if you want, and leaves jumps it can't do to you",
                    "+ Slots, GTA, Battlefront 3, Cosmetics, custom models and nine ClickGUI themes are extensions in the launcher",
                    "+ LegacyAIAuraTesting extension with AIAura and AIAura V2, switched off at first",
                    "+ World Downloader with a Download world button in the Esc menu",
                    "+ The launcher has a switch for every mod Vibe starts with",
                    "~ Custom models load like in Vibe Legacy",
                    "~ The launcher shows Minecraft 26.4 and Fabric instead of 1.8.9 and Forge",
                    "+ Freecam has two modes: Drone, and Basic for moving the third person camera freely",
                    "~ Your hand is hidden while Freecam is on",
                    "~ New setting controls, icons and a sidebar you can hide in the Codex ClickGUI",
                    "~ Server resource pack choices are saved for each account"
            }),
            new Entry("27.12.2026", new String[] {
                    "+ Slots opens the Lotus Hotel with a park, a sky suite, Baccarat, Lucky Seven and Koi Derby",
                    "+ Light mode for the main menu, with a moon that turns into a sun",
                    "+ Selecting a menu theme changes the background with a transition",
                    "~ Battlefront 3 text and icons no longer have boxes around them",
                    "+ Simple Voice Chat comes with Vibe; its menu opens with B",
                    "+ Voice Chat HUD element, and a speaker next to ESP names of players who talk",
                    "+ Voice chat menus use your Vibe menu theme",
                    "+ Middle click any setting or mode choice in the ClickGUI to give it a key",
                    "+ Six Counter-Strike style guns for bows in Animations, with aim, recoil and inspect",
                    "+ Gun Case in the casino, and case openings with a scrolling strip",
                    "~ Skins are won one by one, each for a single knife or gun",
                    "~ New models and inspect animations for the seven knives",
                    "~ The inspect key moved to Animations",
                    "+ Small Totems in Visual with sliders for size and speed",
                    "+ Auto Breeder in SMP feeds the animals you pick",
                    "+ Auto Animal Harvester in SMP for wool, honeycomb, honey and milk",
                    "+ Item Counter in the HUD for crystals, totems, anchors and glowstone",
                    "+ Augustus Latest theme for the ClickGUI",
                    "+ Breeze has its Themes page and background pictures back",
                    "~ NeverLose, Augustus and Wurst ClickGUIs look like the originals",
                    "~ PacketV3 panels glow again, and the Adjust eye is sharp",
                    "~ Overlapping ClickGUI panels no longer mix",
                    "~ SuizideX highlights fade without a break",
                    "~ Configs save your Vibe username instead of your Minecraft name",
                    "~ Speed keeps working in the GUIs selected in GUI Move",
                    "~ Killaura attacks in GUIs when GUI Move allows it",
                    "~ Rewound Fly stays on and waits until it can fly",
                    "~ Rewound Fly glides from the ground again when it cannot take fall damage",
                    "~ The Slots casino captures the mouse as soon as you enter",
                    "+ Vibe Launcher has a Changelog page with every update"
            }),
            new Entry("26.12.2026", new String[] {
                    "+ Added seven Counter-Strike style knives for swords in Animations, with a Knife Inspect key",
                    "+ Knife Case in the Slots casino with 18 knife skins to win and use",
                    "+ Slots is a 3D casino with dealers, guests, new animations and a paytable",
                    "~ Five matching symbols in Book of Vibe now pay out",
                    "+ Wii look for the main menu, the ClickGUI and the HUD",
                    "+ Windows 8 look for the main menu, the ClickGUI and the HUD",
                    "+ Windows XP theme for the ClickGUI, HUD, Target HUD and containers, with its own HUD preset",
                    "+ Windows XP main menu with a desktop and start menu, found in Themes",
                    "~ Every Windows XP notification is its own window",
                    "~ HUD presets show a picture of the game with their real elements",
                    "+ IQ zellen plays every sound five times at half volume",
                    "+ Advancements appear as Vibe notifications in five designs",
                    "~ Vanilla effects are hidden while Effects is on in the HUD",
                    "+ LocalGrim extension shows what the Grim anticheat would flag",
                    "~ AutoSeller compares wool colors and wood types and buys the cheapest",
                    "~ Sigma target ESP is a narrow ring with a smooth trail",
                    "~ Jesus rises to the surface when it starts inside the water",
                    "~ Inventory Manager no longer repeats moves the server undoes",
                    "~ Scaffold towers keep the bridge with Hypixel rotations"
            }),
            new Entry("25.12.2026", new String[] {
                    "+ Five HUD presets and a new picker with a live preview",
                    "~ Hovering a module shows a card with its name, key and description",
                    "~ Chunk Animation leaves out the chunk you spawn in and the four next to it",
                    "+ Pocket Pets: Anton the dog on a leash, Carl the baby pig, and several pets at once",
                    "~ Polar lights cover the whole sky with moving curtains and fine rays",
                    "~ Redrawn star, ball, heart, cross and snowflake particles",
                    "~ N an o ClickGUI search also finds settings and modes",
                    "~ ChestESP shaders fade with distance",
                    "~ Jesus works on ViaFabricPlus versions up to 1.15.2",
                    "~ Blocking animations show items at their 1.8 size again",
                    "~ China Hat follows the serverside rotation, Copy NBT buttons keep their size",
                    "+ Surround Breaker mines the block at an enemy's feet that exposes them most to crystals",
                    "+ Hole ESP marks holes that are safe from crystals, coloured by bedrock or obsidian",
                    "+ Area Miner digs out everything between two corners you click",
                    "+ AutoSeller buys ingredients in the auction house, crafts them and sells the result",
                    "+ Money Graph HUD element with your balance from the scoreboard",
                    "+ Inventory Editor slots for end crystals, obsidian, respawn anchors, glowstone, ender chests and XP bottles"
            }),
            new Entry("24.12.2026", new String[] {
                    "+ Crystal PVP category with Crystal Aura, Auto Totem, Anchor Aura and the new Surround module",
                    "+ Lava lamp loading screen with the ghost and a dripping progress bar",
                    "+ The ghost is now the logo in the main menu and the window icon",
                    "+ Chest Aura options in ChestStealer",
                    "+ Copy Screen NBT button on custom screens opened by a server",
                    "~ Target Manager shows every entity in its own square with a preview",
                    "~ Ambience's fog blur no longer blurs snow, rain, particles, water or glass in front of it",
                    "~ Opening the inventory keeps the view direction with MoveFix, Killaura and Free Look",
                    "~ Calculator uses the inventory's background and the menu font for results",
                    "+ Auto Farm harvests, replants and walks between crops",
                    "+ Bamboo Planter and Elytra Swap",
                    "+ Copy NBT and disable module buttons on container screens",
                    "~ Build Manager is a 3D view and opens dense builds without freezing",
                    "~ Vibe menus keep their size at every GUI scale"
            }),
            new Entry("23.12.2026", new String[] {
                    "+ N an o Glow for Trajectories and Cute Visuals",
                    "+ Hotbar Selection Style for the Custom Hotbar, including a glow around the selected item",
                    "+ Own Bed protection in BedAura on 26.4",
                    "~ Scaffold, its path preview and the block counter agree on which blocks can be placed",
                    "~ Trajectories follow the rules of the server version chosen in ViaFabricPlus and show the straight path of fire charges",
                    "~ Text and icons are centred across the client",
                    "~ The Vibe theme has a darker surface with a violet to cyan rim",
                    "~ The calculator keeps its state when the inventory is opened again"
            }),
            new Entry("22.12.2026", new String[] {
                    "+ A small HUD editor you can move and resize, with general settings that every element follows unless it has its own",
                    "+ ClientBrand sets the brand and mod list the server sees",
                    "+ Skycron in the account manager",
                    "+ Scaffold Prediction shows the path of the next blocks",
                    "+ Glow for Block Overlay and Bed ESP, and Jump Glow for every Jump Circle mode",
                    "+ Wait For Critical in Killaura with Smart, None and Always",
                    "~ The Array List has one smooth background, and rounded corners are drawn by one shared shader",
                    "~ The break circle of the crosshair can be moved or kept outside it",
                    "~ Dragging in the Phantom ClickGUI is smoother",
                    "~ The pause menu and tool screens follow the chosen theme",
                    "~ Fixed: Blurry menu font and broken menu shaders"
            }),
            new Entry("21.12.2026", new String[] {
                    "+ Phantom and N an o ClickGUI themes",
                    "+ Chatter on 26.4, with its rule editor, password generator, hotkeys and BlinkPhase",
                    "+ Rewound flight on 26.4, and more Step modes",
                    "+ A blocking animation of its own for each item type",
                    "+ N an o torus for hitmarkers, and glow for the China Hat and Trail",
                    "+ QOL features on 26.4: AntiInvisibility, RealRewoundPlayers, Visible Barriers, AntiCrash, Portal Screens and Drop Confirm",
                    "+ Grow mode in Chunk Animation",
                    "~ Scaffold switches stacks at the chosen reserve and has start options",
                    "~ The config editor shows upload dates for online configs and has separate buttons to load with or without visuals and keybinds"
            }),
            new Entry("20.12.2026", new String[] {
                    "+ CrystalAura, AutoTotem and PearlBind",
                    "+ Builder with the Build Manager",
                    "+ BaseFinder marks possible bases and mature amethyst geodes in loaded chunks",
                    "+ Practice World, a local Grim server to test on",
                    "+ N an o glow shader for ESP, with core brightness, inner glow and fill",
                    "+ Sword blocking on servers that run old versions",
                    "~ Every account keeps its own cache of server resource packs",
                    "~ Online configs skip modes that are not available instead of failing"
            }),
            new Entry("19.12.2026", new String[] {
                    "+ Disabler with two CubeCraft modes",
                    "+ Creative mode in Fly",
                    "+ AntiBot options in Targets",
                    "+ Flag Detector reports setbacks, unusual damage and velocity, and changed reach",
                    "~ Attack cooldowns take the server tick rate into account",
                    "~ LeftClicker can time jumps for critical hits",
                    "~ Double click an account to use it"
            }),
            new Entry("18.12.2026", new String[] {
                    "+ Codex ClickGUI theme",
                    "+ Login with an access or refresh token, and automatic import from the cookie folder",
                    "+ A disconnect screen in the Vibe style",
                    "+ Offhand Totem Override in the Inventory Editor puts a totem in the offhand at low health",
                    "+ Fast Sneak snaps the camera to its new height",
                    "+ Glow for the crosshair cooldown indicator",
                    "~ Autotrap can predict movement and place without rotating",
                    "~ Trajectories match the real flight of arrows, snowballs, potions and bottles"
            }),
            new Entry("17.12.2026", new String[] {
                    "+ Autotrap places cobwebs or lava at the player you look at, and can pick the lava up again",
                    "+ Graphs in the calculator, with up to four functions, panning and zoom",
                    "+ Protocol dropdown on the multiplayer screen",
                    "~ Module search understands other names, typos and settings"
            }),
            new Entry("16.12.2026", new String[] {
                    "~ Fixed: Silent and Strict MoveFix on 26.4, checked against a local Grim server"
            }),
            new Entry("15.12.2026", new String[] {
                    "+ Calculator in the inventory with unit, date and currency conversion and a programmer mode",
                    "+ Interact Aura",
                    "+ HUD presets you can save and load",
                    "+ Drag Clicking, Butterfly and Cooldown clicking modes in Killaura",
                    "+ Search in the HUD editor",
                    "+ ChestESP for shulker boxes, Exposed Only for Block ESP and Lockview for Killaura",
                    "+ Separate scale for containers and the inventory",
                    "~ Fixed: Cooldown combat on multiplayer servers",
                    "~ Fixed: Phone numpad keys and text entry in Slots"
            }),
            new Entry("14.12.2026", new String[] {
                    "+ ShieldBreaker uses an axe from the hotbar against a raised shield",
                    "+ Transparent Lava",
                    "+ Cosmetics and the Cosmetics Editor on 26.4, with 1,318 accessories and 419 capes",
                    "+ Cooldown mode in LeftClicker",
                    "+ Block ESP Editor with outline, fill and tracer for each block",
                    "+ Chat translation and message buttons on 26.4",
                    "+ Out of FOV Arrows, Block Debris, trajectories and path lines from 1.8.9",
                    "~ Target ESP and hit effects from 1.8.9 are back",
                    "~ Your chosen ViaFabricPlus version is saved with the profile",
                    "~ Resizing the window no longer crashes the client started with run.bat"
            }),
            new Entry("13.12.2026", new String[] {
                    "+ ViaFabricPlus is built in, so 26.4 can join servers on older versions",
                    "+ Shulker box preview in the inventory",
                    "+ Block Overlay, CustomCosmetics, the custom crosshair and Landing Dust with all their 1.8.9 settings",
                    "+ Attack cooldown indicator for the crosshair",
                    "~ Tutorial steps and their messages are skipped",
                    "~ Fixed: Miniblox connections and scoreboard team lookup"
            }),
            new Entry("12.12.2026", new String[] {
                    "+ The last meme modules came to 26.4: Emote Wheel, Pocket Pets, NES Emulator, GTA7, GTA8, Battlefront 3, Girlfriend, Slots, Phone, Hypixel and Rewound Pit",
                    "+ ESP editor with player, friend and target profiles, Image ESP, Skeletal and four shader modes",
                    "+ Theme editor with previews and imported shaders",
                    "+ Switching accounts without a restart"
            }),
            new Entry("v1.0.0 - 11.12.2026", new String[] {
                    "+ First full release for Minecraft 26.4 on Fabric",
                    "+ Vibe Launcher 2.3.0 installs Minecraft, Java, Fabric API, Sodium and Iris for you",
                    "~ ClickGUI themes rebuilt from the 1.8.9 version, with their own controls and settings panels"
            }),
            new Entry("9.12.2026 (1.8.9)", new String[] {
                    "+ Bed Defender builds a chosen defense around a nearby bed",
                    "~ Chatter rules are saved with your config, while passwords stay with the account"
            }),
            new Entry("8.12.2026 (1.8.9)", new String[] {
                    "+ Chat translation for received and sent messages",
                    "+ April Fools quiz when Vibe starts on 1 April"
            }),
            new Entry("7.12.2026 (1.8.9)", new String[] {
                    "+ Liquid glass shader for ESP, and shader modes for ChestESP and ItemESP",
                    "+ Shine effect in Ambience",
                    "+ Bigbrain gives mobs big heads too",
                    "~ Background sorting leaves open chests and manual clicks alone"
            }),
            new Entry("6.12.2026 (1.8.9)", new String[] {
                    "+ Silent and Smart options in ChestStealer",
                    "+ Limits for food and block slots in Inventory Manager",
                    "+ Santa skin for you during the Christmas event",
                    "~ Inventory Manager can sort a full inventory and waits while Killaura has a target",
                    "~ Crafter crafts whole stacks at once",
                    "~ ESP shaders have their own colour behind walls"
            }),
            new Entry("5.12.2026 (1.8.9)", new String[] {
                    "+ Glow and Waves shaders for ESP, with a global gradient"
            }),
            new Entry("4.12.2026 (1.8.9)", new String[] {
                    "+ Fire shader for ESP"
            }),
            new Entry("2.12.2026 (1.8.9)", new String[] {
                    "+ Bar HUD element with the progress of Rewound Fly, BedAura, Phase and BlinkPhase",
                    "~ ESP effect tags stay beside the box without overlapping",
                    "~ More of the client runs on Mixin",
                    "~ Removed the RewoundNovoline autoblock and the Rewound mode of NoSlow"
            }),
            new Entry("1.12.2026 (1.8.9)", new String[] {
                    "+ Block In builds walls and a roof around you",
                    "+ Fade and rainbow colours for the Target Strafe radius",
                    "~ Scaffold can choose stacks by size and keep some blocks"
            }),
            new Entry("30.11.2026", new String[] {
                    "+ Vibe Launcher 2.2.2 updates itself"
            }),
            new Entry("v0.0.8 - 29.11.2026", new String[] {
                    "+ Chatter BlinkPhase with a block picker, instant start and three-second duration defaults",
                    "+ AIAura V2, RawMouseInput, DebugInfo and toggleable Discord Rich Presence",
                    "+ Diablo, Adjust and Fan ClickGUI themes, TargetHUD styles and source-based modes",
                    "+ Join Claim, Killsay, AntiAim, NoRotateSet, Fake Player, NoBob, Shop Saver and Timer",
                    "+ Chest Aura, chest NBT copying, chat controls and infinite Custom Chat history",
                    "+ Hitmarker Sounds with eight cues and adjustable volume",
                    "+ QOL Portal Screens and optional Drop Confirm in the feature selection",
                    "~ ChestESP combines 2D and 3D, with outlines and a global gradient",
                    "+ ESP effect tags with potion colours and custom colour modes",
                    "~ Config loading preserves keybinds by default; startup restores saved bindings",
                    "~ AutoWalk coordinate paths and patrols; GUI Move combat and chat options",
                    "~ Rewound flight self-damage recovery and consistent Killaura GUI input handling",
                    "~ Inventory safety, FastBreak, bed statistics, SmoothF5 and Block Debris fixes",
                    "~ Chinese phone ringtone follows client language without an IP lookup",
                    "~ OptiFine compatibility preserved; Mixin preview remains opt-in"
            }),
            new Entry("15.11.2026", new String[] {
                    "~ Inventory and chest delays honor low values; faster empty-slot armor equips",
                    "~ Vanilla Inventory Manager works with the inventory closed; duplicate bows and rods are cleaned",
                    "~ Rewound Pit reads more sidebar formats and walks to reachable NPC interaction spots",
                    "+ Own Bed protection in BedAura using name and nearest wool colors",
                    "~ Speed works with Scaffold's corrected direction; fireflies are more numerous and spread farther",
                    "+ Keybind List HUD with four themes and enabled-only filtering",
                    "+ Radar Map Corner Radius from square to circular; refreshed notification icons and status tags",
                    "+ Phase in Movement with Exire Watchdog and NCP modes"
            }),
            new Entry("14.11.2026", new String[] {
                    "+ Rewound Jesus and Disabler modes, plus KeepSprint from Exire",
                    "+ Killaura Target Amount for up to 20 simultaneous targets",
                    "+ Flag Detector can temporarily pause movement modules",
                    "~ Speed waits four ticks after leaving water; radar terrain is opaque with transparent void",
                    "+ Rewound Pit with spawn-only perks, prestige, chat filtering and automatic unstuck",
                    "~ AutoWalk lines up with narrow raised passages before jumping",
                    "~ Speed leaves swimming input and movement alone in every mode",
                    "+ Aggressive Targetstrafe approaches targets before starting its orbit"
            }),
            new Entry("11.11.2026", new String[] {
                    "+ Projectile Dodge and Pearl Catcher (Combat)",
                    "+ Beverage Notification for observed potion drinking and golden apples (Visual)",
                    "+ Footprints and bouncing Landing Dust in CustomCosmetics",
                    "+ Movement Predictor, Collision Preview, Enchantment Glint and Block Debris (Visual)",
                    "+ Colour grading controls for the Custom Healthbar (HUD)",
                    "+ Radar with map mode, Network Graph, Kill Feed, Session Timeline and Candle HUD elements",
                    "+ Wurst ClickGUI theme",
                    "+ Step, Reverse Step, Parkour and Fast Ladder (Movement)",
                    "+ AutoFish with delay and rod durability protection (World)",
                    "+ Emote Wheel, Bobblehead and Pocket Pets (Meme)",
                    "+ Minesweeper and Sudoku in VibeOS",
                    "+ Local exploration from the death screen",
                    "~ AIAura recording has spacing, height, target-switch and projectile practice challenges",
                    "~ Freecam has saved camera paths and poses, playback and an F5 drone view",
                    "~ Teleport has blue and orange portal effects fitted to terrain",
                    "~ Chatter supports Hotkey detection rules",
                    "~ Reworked Projectile Dodge using LiquidBounce's trajectory and perpendicular escape planner; movement input, MoveFix and void checks now cooperate"
            }),
            new Entry("3.11.2026", new String[] {
                    "+ Item Physics adds tumbling and settling animations to dropped items",
                    "+ FreeLook with Hold and Toggle modes, independent of KillAura's silent rotations",
                    "+ BlockESP with a searchable editor, texture-matched default colours, and per-block fill, outline and line width",
                    "+ GUI Move lets you use movement keys in selected menus",
                    "+ Anti Fireball deflects incoming fireballs with MoveFix support",
                    "+ Bow Aimbot predicts arrow drop and target movement, aims at exposed body parts and has adjustable rotation speeds",
                    "+ AutoTool durability reserve, set to 0 by default",
                    "+ Chatter rules can react to titles and subtitles and right-click from a chosen hotbar slot",
                    "+ Four ThunderHack TargetHUD styles and a compact LiquidBounce Nextgen style",
                    "~ Merged Themes and Shaders with automatic colour matching, custom themes, shader imports, and solid, rainbow and fade colours",
                    "~ Cleaner server and account status tags, centred Cookie folder text, and no Add account heading",
                    "~ Fixed doubled Custom Chat borders and black rendering on enchanted HUD items",
                    "~ Cleaned up the bottom edges of SuizideX and PacketV3 panels",
                    "~ Added more grid lines to TNT ESP for a clearer view of the blast zone",
                    "~ Tightened the LiquidGlass pause menu around its buttons"
            }),
            new Entry("2 November 2026", new String[] {
                    "+ TNT ESP with predicted explosion positions, fuse timers and customisable outlines and glow",
                    "+ Crab Sprint Reset with WTap, Sneak and NoStop modes",
                    "+ Custom Chat, Hotbar, Health and Tab HUD elements with independent styling",
                    "~ Minecraft-style health and hunger, Fortnite health bars, cleaner hotbars and compact Tab layouts",
                    "~ Chat fits its messages, with a matching input field and smooth chat and Tab animations",
                    "~ Fixed black enchanted items and improved Minecraft font readability on resized HUD elements",
                    "~ All HUD theme choices are directly visible; chat width and height resize independently",
                    "~ Expanded analogue clock colours, optional digital text and transparent backgrounds",
                    "~ Lava-lamp styling for startup, the HUD designer, shader selection and Miniblox loading",
                    "+ Lightweight cached shader previews",
                    "~ Refined menu buttons, status tags, scrollbars, rounded skin faces and title readability",
                    "+ Loaded-extension count in the main menu",
                    "~ Cleaner account manager with Random offline and Cookie folder under Add account",
                    "~ Improved Animus performance, movement, sensitivity and hit registration; starts in first person",
                    "~ Fixed Augustus ClickGUI opening stalls"
            }),
            new Entry("1 November 2026", new String[] {
                    "+ Breeze ClickGUI theme",
                    "~ Redesigned main menu, multiplayer menu and account manager"
            }),
            new Entry("31 October 2026", new String[] {
                    "+ Target Area bounds in Targets, positioned with .pos1 and .pos2",
                    "+ AutoRespawn with a configurable delay",
                    "+ AutoBuff with AutoPot, AutoSoup, AutoHead, AutoGapple and automatic refilling",
                    "+ Crafter module for automatic crafting",
                    "+ .vomit and .clear commands to drop your inventory",
                    "+ New Vibe logo, Ghosts HUD element and animated startup screen",
                    "~ Fixed AIAura LockFOV",
                    "+ Experimental AIAura with trainable combat profiles"
            }),
            new Entry("30 October 2026", new String[] {
                    "+ SmoothF5 for animated perspective changes",
                    "+ Reconnect and random-account reconnect buttons in the pause menu",
                    "+ Chest-screen buttons to disable active KillAura and ChestStealer modules",
                    "+ Counter-Strike-style hitmarker holograms"
            }),
            new Entry("28 October 2026", new String[] {
                    "+ Chatter for chat-triggered messages, automatic registration, login and server actions",
                    "+ Seasonal easter eggs",
                    "~ Improved AutoWalk navigation in water"
            }),
            new Entry("27 October 2026", new String[] {
                    "~ Miniblox support expanded to more game modes",
                    "+ AntiAFK with Freecam support",
                    "+ AutoWalk with pathfinding and improved combat navigation",
                    "+ Tetris in the Phone module",
                    "+ DamageESP for floating health-change indicators",
                    "~ Chat-command completion now cycles through suggestions with repeated Tab presses"
            }),
            new Entry("26 October 2026", new String[] {
                    "+ Animated chunk loading",
                    "+ Fog colour modes",
                    "+ Miniblox.io support",
                    "+ Inner-glow modes for ItemGlow",
                    "~ Mouse-wheel scrolling no longer changes setting sliders",
                    "~ Refined PacketV3, SuizideX and Novoline ClickGUI panels"
            }),
            new Entry("25 October 2026", new String[] {
                    "+ PacketV3, SuizideX and Novoline ClickGUI themes",
                    "+ Custom server browser with ban markers",
                    "~ Updated launcher to reduce build failures and startup issues",
                    "+ More Phone contacts and interactions",
                    "+ Multiple TargetHUDs with smooth entry and exit animations",
                    "~ Sliders now support dragging with laptop touchpads",
                    "~ Fixed Out of FOV Arrows and Hypixel Murder Mystery's Silent Murder mode",
                    "~ Fixed ArrayList text glow and Chams occluded colours on armour",
                    "~ Fixed backgrounds in Direct Connect and Edit Server"
            }),
            new Entry("24 October 2026", new String[] {
                    "+ TargetHUD styles including Novoline, Rise, ZeroDay and LiquidGlass",
                    "+ Analogue HUD clock",
                    "+ Full-border outlines for the HUD ArrayList",
                    "+ Static, rainbow and fade colours for CustomScoreboard domains",
                    "+ Out of FOV Arrows in Visuals",
                    "~ Improved HUD previews and item-rendering performance",
                    "~ Fixed a Freecam crash"
            }),
            new Entry("23 October 2026", new String[] {
                    "~ Improved Hypixel Murder Mystery path lines and knife detection",
                    "~ Fixed BedAura and improved movement compatibility on Hypixel",
                    "~ Cleaner ESP text backgrounds and inventory item previews",
                    "~ Consistent client chat formatting with an animated chat tag",
                    "~ Improved CustomModels and removed broken models",
                    "~ Improved ChestStealer title filtering, Scaffold and TickBase",
                    "+ Online configs through the config editor or .onlineconfig list and .onlineconfig load",
                    "+ Initial online configs for Hypixel and GrimAC"
            }),
            new Entry("21 October 2026", new String[] {
                    "+ ItemGlow",
                    "~ Improved Phone and notification visuals",
                    "~ Fixed module category issues",
                    "+ HUD notifications for module toggles",
                    "+ Toggle sounds",
                    "+ NoHurtCam"
            }),
            new Entry("Phone update", new String[] {
                    "+ Phone module"
            }),
            new Entry("v0.0.6", new String[] {
                    "+ ClickGUI now opens from the main menu; games and editors remain usable outside a world",
                    "+ Reconnect and generated cracked-account actions on disconnect screens, with local encrypted statistics",
                    "+ Rebuilt HUD ArrayList, efficient masked blur, stable outline/text glow and LiquidGlass controls",
                    "+ Custom cosmetics: smooth China Hat, trail, jump circle and KillAura circle with per-effect options",
                    "+ Music media panel, system-video thumbnail artwork and visualizer improvements",
                    "+ Faster NES runtime, ROM library selection and RetroArch launch support",
                    "+ Picken Switch timing, 3D hitmarker, Chams depth handling and block/stat tracking fixes",
                    "+ Statistics dashboard with account/global views, graphs and encrypted local records",
                    "+ Name Protect, Flag Detector, ChestStealer title filtering and AimAssist Boost Aim controls",
                    "+ New Hypixel helpers: Murder Mystery detection, BlockParty movement and PitBot pathing",
                    "+ Gothaj-style LagRange, TickBase and TimerRange combat modules; FakeLag removed",
                    "~ Startup logging, first-run profile migration, themes, scoreboard and blur rendering refined"
            }),
            new Entry("Earlier menu and account updates", new String[] {
                    "+ Licenses & credits in the main and pause menus, with offline texts and Schizoid attribution",
                    "+ run-fresh.bat starts with a separate empty profile every time",
                    "+ Expandable, scrollable changelog opened by a small menu button",
                    "+ Six saved colour themes for menus and account screens",
                    "+ Minecraft skin faces in the active profile and account list",
                    "+ Vibe Accounts: Microsoft login, account switching and offline profiles",
                    "+ Encrypted account storage and Vibe backup file/folder import",
                    "+ Direct cookie login with Microsoft Netscape cookie exports",
                    "+ Automatic cookie folder import with valid/invalid/error results",
                    "~ Correct profile skins after account switching, with square skin heads",
                    "~ No vanilla-menu flash when returning from another screen",
                    "~ Centred main menu with smooth rounded corners and subtle buttons",
                    "~ Alt Manager replaces Realms; Discord and shaders now sit inside the menu",
                    "~ Prestige shader enabled by default on the first launch",
                    "~ Cleaner account screens, active-profile badges and a separate More menu"
            }),
            new Entry("v0.0.5", new String[] {
                    "+ Cosmetica cosmetics, preset editor and friend-specific looks",
                    "+ 629 locally bundled accessory models, textures and catalogue previews",
                    "~ Cosmetic rendering, skin previews and catalogue scrolling rebuilt for 1.8.9"
            }),
            new Entry("v0.0.4", new String[] {
                    "+ BlockOverlay with animated fill and per-edge colour paths",
                    "+ Language selector and localized Vibe UI labels",
                    "~ W-Tab timing recode",
                    "~ Main-menu shader performance and kick-screen backdrop fixes"
            }),
            new Entry("v0.0.3", new String[] {
                    "+ W-Tab, Debug, CPS, CPS Graph, BedESP and BlockChangeESP",
                    "+ FakeLag and Backtrack modules",
                    "~ NES runtime, HUD defaults and packet-order handling"
            })
    };

    private VibeChangelog() { }
    public static Entry[] entries() { return ENTRIES.clone(); }

    public static final class Entry {
        public final String version;
        public final String[] lines;
        private Entry(String version, String[] lines) { this.version = version; this.lines = lines; }
    }
}
