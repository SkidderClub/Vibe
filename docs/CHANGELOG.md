# Vibe changelog

## Unreleased

### 2 January 2027

#### New

- Border in QOL marks the block where you came within one block of the world border, in a color you choose. Press Border Hotkey there to fly up until the server sets your position. Pressing it again also stops.

### 1 January 2027

#### New

- Low Fire in Visual lowers the flames on your screen while you burn. Height sets how much of them you see: 100 is the normal height and 0 hides them.

#### Improved

- After an update, Vibe Launcher 2.7.0 downloads only the extensions that changed. The others are kept from your last version and no longer take up space twice.

#### Fixed

- N an o Glow in Particle Modifier no longer crashes the game when a server's resource pack loads.

### 31 December 2026

#### New

- Several companions can follow you at once in Girlfriend, such as Cedric and Vibe. Model is a list now.
- Cedric talks in 15 more situations: when you die, get low, fall, respawn, eat, break blocks or a bed, fight, win, lose sight of someone and more. You can add your own lines for each of them.
- Cedric helps when you attack a player. He runs there and punches, only on your screen.
- Cedric can ride Carl or Anton.
- China Hat for Cedric, with the look you set in CustomCosmetics.
- Comic Sans for the text on Cedric's shirt. It is the new default, with N an o on the front and joxo.cc on the back.
- You can hit your pocket pets.

#### Improved

- Companions and pocket pets walk much better. They keep up on ice, cross soul sand, honey, deep snow, chests and beds, take the way around walls and rest where they are. They are only teleported if they are lost, so Stay Within is gone.
- The voice lines of Cedric are cleaned of the Minecraft sounds in the background.
- Slots has one Vibe Case with everything: 45% CounterStrike, 45% Valorant and 10% gloves. The separate cases and the case with tokens are gone. Everything you won stays.
- Reset Proportions, Open Model Folder and Open Voice Folder in Girlfriend are switches instead of keybinds.

#### Fixed

- Cedric no longer uses the voice of the other companion.
- Backtrack answered the server's pings before the packets it was still holding back, so anticheats could see knockback answered out of order. Pings and chat now keep their place.

### 30 December 2026

#### New

- Glove Case in Slots with six pairs of gloves and twelve skins each: Sport, Driver, Hand Wraps, Moto, Specialist and Bloodhound. You see them on your bare hand, with a knife or gun, and on your own body.
- Valorant Case in Slots with eleven weapons in the style of Valorant and eight skins each: Tactical Knife, Hatchet, Reaper Karambit, Kunai, Ghost, Sheriff, Spectre, Phantom, Vandal, Judge and Operator. The first skin you win for one unlocks it.
- An inventory for everything you won. Press I in Slots, or open it from CustomModelRenderer. It shows your loadout, sorts by rarity or weapon, and lets you turn an item in 3D before you equip it.
- You can jump in the casino with Space.
- Cedric is the new default in Girlfriend: a rigged and animated 3D model. The previous companion is still there as Vibe under Model.
- Cedric says one of 75 voice lines when you hit him. You can add your own, also for your own models. Put OGG or WAV files into the folder that Voice Folder opens.
- Girlfriend can use your own rigged 3D model. Put a GLB file into the folder that Model Folder opens and pick it under Model. It idles, walks, runs, falls, waves, talks and reacts to hits with the clips in the file, and it looks at you. Sliders change its neck, head, weight, belly, shoulders, arms and legs, and you can dye its shirt and print your own text on the front and back.

#### Improved

- The CounterStrike weapons, their skins and the inspect key moved from Animations to CustomModelRenderer. Weapon Skins there switches between Slots, for what you won, and Custom, for your own 3D models. Your settings move along.
- The casino has no key list at the bottom any more. A small E appears only while you look at something you can use.

### 29 December 2026

#### New

- Browser-Extension with the Browser module in Meme: a real Firefox inside Minecraft with tabs, uBlock Origin and saved logins. It opens on your chosen page and brings your tabs back after a restart. Firefox is downloaded from Mozilla when you first use it.
- The Browser HUD element plays the video or livestream of the open page while you play, or shows the whole page. You can give pause, mute and the element a key.
- Links from chat have an Open in Vibe Browser button.
- Vibe Launcher 2.7.0 downloads the Browser-Extension and has a switch for it.
- MCF in Client adds the player under your crosshair as a friend when you press the mouse wheel, or removes them again. It works at any distance. You can bind an extra key and switch the mouse wheel off.
- Particle Modifier in Visual slows particles down or speeds them up, from 0.05 to 1.5, and can give them the N an o glow.
- Every menu theme has its own animation while a world or server loads, and the background opens to show the finished world.
- It snows on the menu backgrounds from 1 December to 15 January.

#### Improved

- Direct Connect, Add Server, the questions before you delete something, and Minecraft's options use your menu theme instead of the standard look.
- The CounterStrike cases in Slots are one Weapon Case with every weapon and knife skin. It costs 15, and duplicates pay less to match.
- Jump League solves more modules, some of the Ultra ones among them. It practises a hard jump until it lands, such as a throw from slime or the longest jumps, and it slides along honey and uses the narrow edge around a cake or a cactus.
- When a module has a part that Jump League can't solve, it runs up to that part and waits for you there, where it sometimes stayed at the start before.

#### Fixed

- InventoryManager, Inventory Highlight and ChestStealer compare armour, swords, tools and bows by what they really do. A netherite helmet with Protection II now beats a diamond one with Protection I, and extra enchantments only decide between equal items.
- The block slot in the Inventory Editor takes only blocks that Scaffold would use.
- Freecam looks through the block when the camera is inside one.
- NameProtect also covers the scoreboard, titles, the action bar, boss bars, container titles, item tooltips, signs, floating text and the death screen.
- The radar shows your own head in the middle when it uses player heads.
- The Esc menu stays in the middle of the screen, also when another mod adds or hides buttons.
- The server browser shows your new account right after you change it.
- The game no longer crashes for players without a microphone or speaker, which Simple Voice Chat reports in the chat.
- Jump League no longer plans ways through glass panes, and it runs to the real end of a module when emerald blocks are also part of the decoration.

### 28 December 2026

#### New

- Jump League in Movement runs the Jump League parkour for you. Stand on the gold start plate and it works out the jumps to the emerald block by itself, on any module, and starts again after a fall. It plans several routes at once and takes the fastest. In a round it runs one module after the other without stopping, because it plans the next ones while it is still running. Where it finds no way it goes as far as it can and leaves the jump to you, then goes on by itself. Rotation Speed limits how fast it turns, Ender Chests makes it click the ender chests on the way to loot them, and Rotate Camera, Show Path and Search Time are its other settings. It uses slime far below to get up high, wades and floats up through water, and always runs towards the next checkpoint, also when you switch it on halfway. While the server still holds everyone in place before a round, it keeps trying until you can move. It works with MoveFix and while Freecam is on.
- Extensions in the launcher for what used to be part of Vibe: Gambling-Extension (Slots and the CounterStrike animations), Gta-Extension (GTA7 and GTA8), Battlefront 3-Extension, Cosmetic-Extension (Cosmetics and Cosmetics Editor), ClickGUI-Extension (Futuristic, NeverLose, Xanax, PacketV3, SuizideX, Wurst, Diablo, Fan and Codex) and Custommodelrender-Extension. They are switched on, and your settings and saves are kept.
- LegacyAIAuraTesting-Extension with AIAura and AIAura V2. It is switched off.
- Every extension is published with each Vibe build, and the launcher downloads the ones you use.
- The Mods page in the launcher has a switch for every mod Vibe starts with, such as Sodium, Iris or Simple Voice Chat, and buttons to select or unselect all.
- World Downloader comes with Vibe. Download world in the Esc menu saves the world of a server as a single-player world, and Download settings is below it.
- Freecam has two modes. Drone is the FPV drone from before. Basic starts at your third person view and moves only the camera, with the movement keys, Space, Shift and the mouse. Camera Speed sets how fast it goes.

#### Improved

- Your hand is hidden while Freecam is on, in both modes.
- The Codex ClickGUI theme has new switches, sliders and menus right in the settings card, new icons, and a sidebar you can hide.
- Vibe remembers for each account whether you accepted or declined a server's resource pack, so a new account is asked again. You can change it for the current account when you edit the server.

#### Fixed

- Custom Model Renderer loads your own models like Vibe Legacy, also from the vibe/models folder, and custom swords are in your hand instead of outside the view.
- The launcher shows Minecraft 26.4 and Fabric for Vibe 26.4 instead of 1.8.9, Forge and OptiFine.
- Import from .minecraft, crash reports and the game folder button in the launcher use the selected edition.

### 27 December 2026

#### New

- Slots now opens the Lotus Hotel. Nine games have their own tables or machines, with dealers who explain the rules. Try Baccarat, Lucky Seven and Koi Derby in the new atrium. Press Tab for all games. Reels stop one at a time, cards turn over as they land, and the roulette wheel and cases are animated. Book of Vibe has a paytable, and leaving an unfinished hand asks first.
- Walk out the front of the hotel to explore Moonlight Park, cross the koi pond and find five floating lotuses in a single visit. Take the lift by reception up to the Sky Suite. Use WASD to walk, Shift to run, E or left click to interact, and M to travel between areas.
- Light mode for the main menu. The moon button turns smoothly into a sun, and every menu page fades with it, the Alt Manager included. It works with the shader backgrounds, Minimalistic and Skeet.
- Selecting a theme in Themes changes the background with a shader transition, for every menu look.
- Settings can have their own key, in every ClickGUI theme. Middle click a setting or one choice of a mode, then press the key. Escape removes it.
- Bows have a CounterStrike animation in Animations with six guns: Heavy Pistol, SMG, Rifle, Bullpup Rifle, Shotgun and Sniper Rifle. Each has its own model, aim, recoil and inspect animation.
- Gun Case in the casino, next to the Knife Case. It holds 18 skins for each of the six guns.
- Simple Voice Chat comes with Vibe, next to Sodium and Iris. Vibe Launcher 2.5.0 downloads it, and run.bat starts with it. You can talk on any server that has Simple Voice Chat installed. The voice chat menu opens with B, because V is the Inspect Key, and the key that hides its icons is unbound.
- Voice Chat element in the HUD Editor. It shows your microphone, who is talking and who is in your group, in the look of your HUD. ESP names show a speaker next to players who talk.
- The Simple Voice Chat menus use your Vibe menu theme. Themed Menus in the Voice Chat element turns this off.

- Small Totems in Visual makes the totem pop animation smaller, with sliders for its size and speed.
- Auto Breeder in SMP feeds animals in pairs. Pick the animals and set item switching, rotation, range and delay.
- Auto Animal Harvester in SMP shears sheep and takes honeycomb and honey from full hives. Milking cows is optional.
- Item Counter in the HUD counts your End Crystals, Totems, Respawn Anchors and Glowstone. Pick the items in the HUD editor.
- Changelog page in the launcher with every update and its date. Home shows the newest entries and links to it.
- Augustus Latest theme for the ClickGUI, next to Augustus. It has categories along the top, a module list on the left, a search that also finds settings, and groups that fold open. Right click a module to switch it on or off.
- The Breeze ClickGUI has its Themes page back, with previews, bookmarks and the pictures behind Fancy, Pink, Flarial, Leaf and Hello Kitty.

#### Improved

- You win skins one by one. Each one is for a single knife or gun, and every weapon keeps its own skin. Skins you won before stay unlocked on all seven knives.
- The Knife Case and the Gun Case come first at the case machine. Opening one runs a strip of weapons past a marker that slows down on your win.
- The seven knives have new models with ground edges, grooves and reflections, and new inspect animations.
- The inspect key is now Inspect Key in Animations, for knives and guns. The Knife Inspect module is gone, and your key is kept.
- The NeverLose ClickGUI is redrawn. Rows, switches, sliders and icons line up, and modes open as a list.
- The Augustus ClickGUI looks like Augustus b4, with its written settings, a reset link and a switch for the Array List on every module.
- The Wurst ClickGUI looks like Wurst. Settings open in their own window that you can move.
- PacketV3 panels glow again.
- The eye in the Adjust ClickGUI is sharp at every size and is crossed out for hidden modules.
- SMP and Crystal PVP only have an icon in ClickGUI themes where other categories have one too.

#### Fixed

- Battlefront 3 text and icons no longer have dark or see-through boxes around them, and thin letters are complete again.
- Overlapping ClickGUI panels no longer mix. The panel you touched last is on top, and clicks stay on it.
- The highlight in SuizideX, Fan and similar themes no longer breaks where its colour fades.
- Speed keeps working in the GUIs selected in GUI Move.
- Killaura attacks in GUIs when GUI Move allows it.
- Rewound Fly stays on and waits until it can fly.
- Rewound Fly glides from the ground again when it cannot take fall damage.
- Configs save your Vibe username instead of your Minecraft name.
- The Slots casino captures the mouse as soon as you enter.

### 26 December 2026

#### New

- Counter-Strike style knives for swords. Set Swords Animation in Animations to CounterStrike and pick a Knife: Butterfly, Karambit, M9 Bayonet, Flip Knife, Huntsman, Talon or Skeleton. Each has its own model, draw and inspect animation, and slashes alternate direction. Knife Inspect in Visual has its own key (V by default) that starts and stops the inspect. Knife Skin puts a finish you have won on any of them.
- Knife Case in the casino. It costs 100 tokens and always holds one of 18 knife skins in four rarities, from Rust and Carbon to Nebula and Aurora. A skin you already own pays tokens instead. Click a won skin under the case to put it on your knife, or pick it under Knife Skin in Animations.
- Slots is now a 3D casino you can walk through. Six games have their own tables or machines, with dealers who explain the rules and guests walking between them. Tab opens any game directly. Reels stop one at a time, cards are dealt and turned over, and the roulette wheel and cases are animated. Book of Vibe has a paytable, and leaving an unfinished hand asks first.
- Wii look for the whole client. The main menu is the channel screen with its silver bar, clock and round buttons. As a ClickGUI theme every module is a channel on pages that turn sideways, and enabled ones light up. As a HUD theme the elements become glossy channels, with white message cards, a silver hotbar and rounded bars. "Wii" is also a HUD preset.
- Windows 8 look for the whole client. As a ClickGUI theme it is a start screen: every module is a coloured tile, wide tiles flip to the description, a tick marks what is on, and settings slide in on the right. As a menu theme it turns the main menu into tiles. As a HUD theme every element, from the radar to the notifications, becomes a flat tile. "Windows 8" is also a HUD preset.
- Windows XP theme for the ClickGUI, the HUD, Target HUD and container screens.
- Windows XP main menu theme with a desktop, a taskbar and a start menu.
- Notifications in the Windows XP theme are separate message boxes that rise into view, each with its own title bar, icon and progress bar.
- HUD presets for Windows XP, Windows 8 and Wii, next to the five from 25 December.
- LocalGrim extension with a LocalGrim module in Client. It runs the Grim anticheat inside your game, checks everything you send and shows the flags in chat. It works on any server and never changes what the server gets. Switch it on under Extensions in Vibe Launcher 2.4.0.
- IQ zellen in Meme plays every Minecraft and Vibe sound five times in quick succession, each at half volume.
- Advancements appear as Vibe notifications with the item, a frame for the type and its own colour. They replace the vanilla toast while Notifications is on in the HUD Editor. "Notifications Advancements" turns this off.

#### Improved

- AutoSeller compares prices before it buys. It compares every selected wool color and wood type and uses the cheapest pair whose bed still sells with a profit. Choose By can go by the best profit instead.
- The HUD preset picker shows a picture of every HUD, with its real elements on your current game screen, and a live preview of the one you pick. Only Apply keeps it. Your own saved HUDs are in the same list, and online configs are no longer part of it.
- The vanilla effect icons and the inventory effect list are hidden while Effects is on in the HUD.
- The Sigma target ESP is a narrow ring with a smooth glow that trails behind its direction of travel.

#### Fixed

- Five matching symbols on a Book of Vibe line paid nothing. They now pay the four-match prize.
- Jesus Rewound and RewoundAdjust rise to the surface when they start inside the water.
- Inventory Manager makes room for a held stack and stops repeating moves the server undoes.
- Scaffold towers with Hypixel rotations keep the bridge while moving, and the Novoline tower climbs without a vanilla jump.
- HUD text sits on whole pixels.

### 25 December 2026

#### New

- Pocket Pets has Anton, a dog on a leash, and Carl, a baby pig. Several pets can follow you at once, and each one keeps its own spot.
- Surround Breaker mines the block at an enemy's feet that exposes them most to crystals.
- Hole ESP marks nearby holes that are safe from crystals, coloured by bedrock or obsidian.
- Area Miner digs out everything between two corners. Turn it on and click both corners, or use `.area pos1` and `.area pos2`.
- AutoSeller buys ingredients in the auction house, crafts them at a crafting table next to you and lists the result. Beds are the default, and other recipes can be chosen or typed in. It never lists below what the ingredients cost plus tax. Min Sell Price takes one amount such as `10K`, or one for each item such as `white bed: 10K, chest: 2K`.
- Money Graph HUD element with the balance from the server's scoreboard.
- Inventory Editor slots for end crystals, obsidian, respawn anchors, glowstone, ender chests and bottles o' enchanting.
- Five built-in HUD presets: Vibe, Minimal, Glass, PvP and Survival. The new picker has a live preview.

#### Improved

- Hovering a module in the ClickGUI shows a card in the colours of the theme with its name, key and description.
- Chunk Animation leaves out the chunk you spawn in and the four chunks next to it.
- Polar lights in Ambience are moving curtains with fine rays that cover the whole sky.
- Stars, balls, hearts, crosses and snowflakes in Particles are redrawn with smooth edges, shading and a soft glow.
- Searching the N an o ClickGUI also finds modules by their settings and modes.
- "Fade Alpha At Max" in ChestESP also fades the shader outlines.

#### Fixed

- Jesus works on ViaFabricPlus versions up to 1.15.2. Rewound and RewoundNovoline no longer sink into the water first, and RewoundAdjust stands on it.
- Items in the blocking animations have their 1.8 size and angle again.
- The China Hat follows the rotation the server sees with MoveFix.
- The Copy NBT and disable buttons keep their size at every GUI scale and inventory scale. The module list no longer shows through them in the inventory.

### 24 December 2026

#### New

- Crystal PVP category with Crystal Aura, Auto Totem, Anchor Aura and Surround. Anchor Aura places, charges and detonates respawn anchors, and Surround keeps a ring of obsidian around your feet.
- Auto Farm harvests ripe crops, replants them and walks between them.
- Bamboo Planter plants bamboo on suitable blocks within reach.
- Elytra Swap trades your chestplate and elytra from the hotbar or inventory.
- Target Manager picks single entities or whole groups as targets.
- Lava lamp loading screen with the animated ghost and a dripping progress bar. It uses the colours of the active menu theme.
- The ghost is the logo in the main menu and the window icon.
- Chest Aura options in ChestStealer, ported from 1.8.9.
- Copy Screen NBT button on custom screens opened by a server. The copied text works with `/dialog show`.
- Copy NBT and disable module buttons on container screens, brought back from 1.8.9.

#### Improved

- Build Manager is a large 3D view with the real block models, a searchable block picker, layers, panning and zoom.
- Target Manager shows every entity in its own square with a preview.
- Vibe menus keep their size at every GUI scale.

#### Fixed

- Opening dense builds in the Build Manager no longer freezes the game for minutes.
- Ambience's fog blur no longer blurs snow, rain, particles, water or glass in front of it.
- Opening the inventory keeps the view direction with MoveFix, Killaura and Free Look.
- The calculator uses the same background as the themed inventory, and its results use the menu font.

### 23 December 2026

#### New

- N an o Glow for Trajectories and Cute Visuals.
- Hotbar Selection Style for the Custom Hotbar, including a glow around the selected item.
- Own Bed protection in BedAura on 26.4.

#### Improved

- Scaffold, its path preview and the block counter agree on which blocks can be placed.
- Trajectories follow the rules of the server version chosen in ViaFabricPlus and show the straight path of fire charges.
- Text and icons are centred across the client.
- The Vibe theme has a darker surface with a violet to cyan rim. Accounts, multiplayer and language screens follow the theme in game.

#### Fixed

- The calculator keeps its state when the inventory is opened again.

### 22 December 2026

#### New

- A small HUD editor you can move and resize, with general settings that every element follows unless it has its own. The full editor is still there, with preview zoom.
- ClientBrand sets the brand and mod list the server sees.
- Skycron in the account manager.
- Scaffold Prediction shows the path of the next blocks.
- Glow for Block Overlay and Bed ESP, and Jump Glow for every Jump Circle mode.
- Wait For Critical in Killaura with Smart, None and Always.

#### Improved

- The Array List has one smooth background, and rounded corners are drawn by one shared shader.
- The break circle of the crosshair can be moved or kept outside it.
- Dragging in the Phantom ClickGUI is smoother.
- The pause menu and tool screens follow the chosen theme.

#### Fixed

- Blurry menu font and broken menu shaders.

### 21 December 2026

#### New

- Phantom and N an o ClickGUI themes.
- Chatter on 26.4, with its rule editor, password generator, hotkeys and BlinkPhase.
- Rewound flight on 26.4, and more Step modes.
- A blocking animation of its own for each item type.
- N an o torus for hitmarkers, and glow for the China Hat and Trail.
- QOL features on 26.4: AntiInvisibility, RealRewoundPlayers, Visible Barriers, AntiCrash, Portal Screens and Drop Confirm.
- Grow mode in Chunk Animation.

#### Improved

- Scaffold switches stacks at the chosen reserve and has start options.
- The config editor shows upload dates for online configs and has separate buttons to load with or without visuals and keybinds.

### 20 December 2026

#### New

- CrystalAura, AutoTotem and PearlBind.
- Builder with the Build Manager. It loads, edits and places Litematica schematics.
- BaseFinder marks possible bases and mature amethyst geodes in loaded chunks.
- Practice World, a local Grim server to test on.
- N an o glow shader for ESP, with core brightness, inner glow and fill.
- Sword blocking on servers that run old versions.

#### Improved

- Every account keeps its own cache of server resource packs.
- Online configs skip modes that are not available instead of failing.

### 19 December 2026

#### New

- Disabler with two CubeCraft modes.
- Creative mode in Fly.
- AntiBot options in Targets.
- Flag Detector reports setbacks, unusual damage and velocity, and changed reach.

#### Improved

- Attack cooldowns take the server tick rate into account.
- LeftClicker can time jumps for critical hits.
- Double click an account to use it.

### 18 December 2026

#### New

- Codex ClickGUI theme.
- Login with an access or refresh token, and automatic import from the cookie folder.
- A disconnect screen in the Vibe style.
- Offhand Totem Override in the Inventory Editor puts a totem in the offhand at low health.
- Fast Sneak snaps the camera to its new height.
- Glow for the crosshair cooldown indicator.

#### Improved

- Autotrap can predict movement and place without rotating.
- Trajectories match the real flight of arrows, snowballs, potions and bottles.

### 17 December 2026

#### New

- Autotrap places cobwebs or lava at the player you look at, and can pick the lava up again.
- Graphs in the calculator, with up to four functions, panning and zoom.
- Protocol dropdown on the multiplayer screen.

#### Improved

- Module search understands other names, typos and settings.

### 16 December 2026

#### Fixed

- Silent and Strict MoveFix on 26.4, checked against a local Grim server.

### 15 December 2026

#### New

- Calculator in the inventory with unit, date and currency conversion and a programmer mode.
- Interact Aura.
- HUD presets you can save and load.
- Drag Clicking, Butterfly and Cooldown clicking modes in Killaura.
- Search in the HUD editor.
- ChestESP for shulker boxes, Exposed Only for Block ESP and Lockview for Killaura.
- Separate scale for containers and the inventory.

#### Fixed

- Cooldown combat on multiplayer servers.
- Phone numpad keys and text entry in Slots.

### 14 December 2026

#### New

- ShieldBreaker uses an axe from the hotbar against a raised shield.
- Transparent Lava.
- Cosmetics and the Cosmetics Editor on 26.4, with 1,318 accessories and 419 capes.
- Cooldown mode in LeftClicker.
- Block ESP Editor with outline, fill and tracer for each block.
- Chat translation and message buttons on 26.4.
- Out of FOV Arrows, Block Debris, trajectories and path lines from 1.8.9.

#### Improved

- Target ESP and hit effects from 1.8.9 are back.
- Your chosen ViaFabricPlus version is saved with the profile.

#### Fixed

- Resizing the window no longer crashes the client started with run.bat.

### 13 December 2026

#### New

- ViaFabricPlus is built in, so 26.4 can join servers on older versions.
- Shulker box preview in the inventory.
- Block Overlay, CustomCosmetics, the custom crosshair and Landing Dust with all their 1.8.9 settings.
- Attack cooldown indicator for the crosshair.

#### Improved

- Tutorial steps and their messages are skipped.

#### Fixed

- Miniblox connections and scoreboard team lookup.

### 12 December 2026

#### New

- The last meme modules came to 26.4: Emote Wheel, Pocket Pets, NES Emulator, GTA7, GTA8, Battlefront 3, Girlfriend, Slots, Phone, Hypixel and Rewound Pit.
- ESP editor with player, friend and target profiles, Image ESP, Skeletal and four shader modes.
- Theme editor with previews and imported shaders.
- Switching accounts without a restart.

## 1.0.0

11 December 2026

### Minecraft 26.4

- First full Vibe release for Fabric. Vibe Launcher 2.3.0 installs Minecraft 26.4, Java 25, Fabric API, Sodium and Iris automatically.
- Updated the ClickGUI layouts from the 1.8.9 source. Skeet uses its original icons and compact settings cards, Futuristic wraps category panels, and NeverLose uses two columns when space allows.
- Restored theme-specific dropdown controls and settings panels for Novoline, PacketV3, SuizideX, Wurst, Diablo, Adjust and Fan. Breeze uses the original SVG icons.
- The launcher keeps separate installations and version choices for Fabric 26.4 and Forge 1.8.9.

## Vibe Legacy 1.8.9

### 9 December 2026

#### New

- Bed Defender builds a chosen defense around a nearby bed. The Layout Manager has a 3D preview, presets and your own layouts.

#### Improved

- Chatter rules are saved with your config, while passwords stay with the account.

### 8 December 2026

#### New

- Chat translation for received and sent messages.
- April Fools quiz when Vibe starts on 1 April.

### 7 December 2026

#### New

- Liquid glass shader for ESP, and shader modes for ChestESP and ItemESP.
- Shine effect in Ambience.
- Bigbrain gives mobs big heads too.

#### Fixed

- Background sorting leaves open chests and manual clicks alone.

### 6 December 2026

#### New

- Silent and Smart options in ChestStealer.
- Limits for food and block slots in Inventory Manager.
- Santa skin for you during the Christmas event.

#### Improved

- Inventory Manager can sort a full inventory and waits while Killaura has a target.
- Crafter crafts whole stacks at once.
- ESP shaders have their own colour behind walls.

### 5 December 2026

#### New

- Glow and Waves shaders for ESP, with a global gradient.

### 4 December 2026

#### New

- Fire shader for ESP.

### 2 December 2026

#### New

- Bar HUD element with the progress of Rewound Fly, BedAura, Phase and BlinkPhase.

#### Improved

- ESP effect tags stay beside the box without overlapping.
- More of the client runs on Mixin.
- Removed the RewoundNovoline autoblock and the Rewound mode of NoSlow.

### 1 December 2026

#### New

- Block In builds walls and a roof around you.
- Fade and rainbow colours for the Target Strafe radius.

#### Improved

- Scaffold can choose stacks by size and keep some blocks.

### 30 November 2026

#### New

- Vibe Launcher 2.2.2 updates itself.

## 0.0.8

29 November 2026

### New

- Chatter's BlinkPhase action, with a searchable block picker, start delay and duration sliders. Defaults to an immediate start and three seconds of blinking; selected blocks regain collision when it ends.
- AIAura V2, RawMouseInput and DebugInfo modules.
- Discord Rich Presence as a toggleable Client module, enabled by default, with download and config links.
- Diablo, Adjust and Fan ClickGUI themes, additional TargetHUD and animation styles, and source-based combat and movement modes.
- Join Claim, Killsay, AntiAim, NoRotateSet, Fake Player, NoBob, Shop Saver and Timer modules.
- Chest Aura options in ChestStealer, chest NBT copying, chat copy/remove controls and infinite Custom Chat history.
- Hitmarker Sounds with eight selectable cues and a volume slider.
- Portal Screens in QOL. Drop Confirm now appears in QOL's multiselect and is disabled by default; existing enabled settings migrate.

### Improved

- ChestESP supports simultaneous 2D and 3D rendering, configurable 2D outlines and a global colour gradient.
- ESP's Effects text displays observed potion effects with effect colours, custom colours or gradients.
- Loading a config preserves current keybinds by default; startup still restores saved keybinds.
- AutoWalk supports coordinate destinations and patrols. GUI Move supports combat, chat rotations and AutoWalk options.
- Added RealRewoundPlayers display filtering, target-priority ESP controls, boat crafting and comic hit effects.
- Moved extension JARs to `vibe/extensions-jar/` and separated translations into language files.
- Phone's Chinese ringtone follows the selected client language without an IP lookup.

### Fixed

- Rewound flight can recover from unconfirmed self-damage instead of remaining stuck until the next round.
- Killaura's GUI input handling respects the same combat restrictions as normal gameplay and clears queued attack presses correctly.
- BlinkPhase preserves MoveFix rotations, releases buffered packets in order and discards obsolete movement on corrections or world changes.
- Fixed inventory cursor/drop handling, golden-apple protection, FastBreak and destroyed-bed statistics.
- Fixed SmoothF5 camera transitions, Block Debris and world-change performance issues.
- Kept the Mixin migration opt-in to preserve normal Forge and OptiFine compatibility.
- Corrected the hidden PirateToken command and reduced its random chest overlay chance to 1 in 1,000.

## 0.0.7

16 November 2026

### New

- Added source-based Novoline watermark and notification themes, plus Client and Vanilla arraylist font choices.
- Added RewoundNovoline modes to Killaura autoblock, Scaffold tower, Step and Jesus.
- Added all 16 blocking animation styles from the supplied Novoline source.
- Added Scaffold's Line and Line Color settings to display the path of placed blocks.
- Projectile Dodge (Combat).
- Pearl Catcher (Combat).
- Beverage Notification (Visual).
- Footprints and Landing Dust modes in CustomCosmetics (Visual).
- Movement Predictor, Collision Preview, Enchantment Glint and Block Debris (Visual).
- Colour grading controls in the Custom Healthbar (HUD).
- Radar with Radar/Map modes, Network Graph, Kill Feed, Session Timeline and Candle HUD elements.
- Wurst ClickGUI theme.
- Step, Reverse Step, Parkour and Fast Ladder (Movement).
- AutoFish with configurable delays and rod durability protection (World).
- Emote Wheel, Bobblehead and Pocket Pets (Meme).
- Minesweeper and Sudoku apps in the Phone module (Meme).
- Local post-death exploration from the death screen.

### Improved

- Reworked the Novoline dropdown ClickGUI and TargetHUD using the supplied client's designs, while retaining Vibe's categories and shared movement, rotation and item-switching services. Added Novoline to the credits.
- AIAura recording has spacing, height-change, target-switch and projectile practice challenges.
- Freecam supports saved routes and camera poses, playback and an F5 drone view.
- Teleport uses blue and orange portal effects fitted to the terrain.
- Chatter supports Hotkey detection rules.

### Fixed

- Fixed release builds failing on clean GitHub runners: the Rewound config tests now create their temporary parent directory before creating test folders.
- Kept Novoline animation timing consistent when ItemGlow renders an item in multiple passes.
- Replaced Projectile Dodge's all-or-nothing direction search with LiquidBounce's trajectory danger zones, perpendicular escape planning, momentum adjustment and obstacle rays, adapted to 1.8.9. It can act while movement keys are held, excludes embedded arrows, and validates both escape sides against voids and loaded terrain. MoveFix correction is included in the prediction.

## 0.0.6

- Moved Cosmetica Cosmetics, Cosmetics Editor, friend presets and the 629-entry offline catalog into the optional `Vibe-Cosmetica` extension. CustomCosmetics stays in core. Existing presets, assignments and caches retain their paths; NameProtect's skin masking remains available without Cosmetica.

- Added optional JAR extensions discovered in `mods/` and `mods/1.8.9/`, with a versioned API for modules, Forge events, tick hooks, Statistics actions, resources and player models. Moved all LEGO code/assets into `Vibe-Lego`, and the Test movement module into `Vibe-Example`. Core contains neither. Profiles retain settings for temporarily removed extensions. Added load diagnostics via `.extensions`, packaging/loading tests and a standalone example project.

- Expanded Lego (Meme) to 989 characters and costumes from the supplied Complete Saga, Clone Wars, both Harry Potter games, The Hobbit and DC Super-Villains, including DLC and linked transformations. Added game filters, paged selection, saved stud purchases and continued quest rewards after the original Saga Pass. Models install on demand through CustomModelRenderer; a generated coverage report verifies every selectable source entry and records missing source cosmetics.
- Balanced Path's route reuse with periodic bounded shortcut searches: valid old routes are replaced for worthwhile cost savings, not tiny differences or equal-cost alternatives. Path Stability defaults to 8% with a half-block minimum improvement; Optimize Interval defaults to 750 ms. New passages and moving endpoints no longer leave the line locked onto old detours. Optimization shares the existing budgets and preserves the validated complete route if it cannot finish.
- Improved Path with optional diagonal steps (on by default), octile search costs and body/side-cell checks that prevent corner cutting. Reuse Path (also on by default) freshly validates and trims the previous route, keeps usable sections, repairs blocked gaps and connects moving endpoints within shared tick/time/search budgets; unreachable retained sections fall back to fresh A*.
- Added Path (Visual), a configurable green world-space walking route to the nearest player, shared-filter target, active combat target or priority-roster player. Supports alpha/team/hurt colors, gradients, solid/dashed lines, floor offset, through-wall visibility, endpoint markers, jump/drop limits and distinct partial-route colors. Incremental A*, per-tick time/node caps, cached geometry/routes and bounded drawing keep pathfinding out of the render loop; unloaded terrain is never requested and no movement or packets are changed. See [Path settings and limits](PATH.md).
- Freecam collisions now produce speed-dependent rebound, scraping and impact torque/tumble with a brief motor cut after hard crashes. Ground contact settles onto the small drone frame, slows sliding with friction and idles the motors until Space is pressed, including after a bouncy touchdown. Fixed 2D ESP being hidden by Hide HUD and local-player ESP/Chams being skipped in the detached camera; the hotbar and ordinary HUD remain hidden.
- Freecam now has Hide HUD enabled by default, suppressing the hotbar, vanilla overlays, Vibe widgets/ArrayList/watermark, graphs and music visualizer without changing their saved settings. Its FPV OSD now includes a compass tape, home arrow/distance, speed/relative-altitude tapes, labelled horizon and bank scale, flight-path marker, throttle, climb rate, coordinates, absolute altitude and trip/max-speed telemetry, with responsive layouts and no fabricated battery or radio data.
- Added Freecam (Visual) as an FPV drone driven by a render-only third-person camera offset. Acro permits flips and inverted flight; Angle self-levels. W/S pitch, A/D roll, mouse steers and Space/Shift vary thrust, with momentum, gravity, drag, fixed camera tilt and an FPV telemetry OSD. Optional Collisions (off by default) stops the camera against block collision shapes and allows sliding along surfaces. It keeps the real player as the view entity and preserves normal player movement packets, physics and knockback.
- Reworked the Vibe Launcher's error handling: every failure now has a stable error code (`VL-101` no internet connection, `VL-305` wrong Java version, `VL-504` OptiFine could not be downloaded, ...) shown in the toast, the play bar and the console with a one-line fix and a *How to fix* link to [docs/LAUNCHER_ERRORS.md](LAUNCHER_ERRORS.md), which explains all 62 codes. Failed builds and crashes are diagnosed from Gradle's output, the last game lines and the crash report (out of memory, graphics driver, mod conflict, Gradle cache or lock, missing Rosetta, ...). Downloads and builds check the free disk space first, read timeouts are retried and reported instead of being treated as a cancel, a Java runtime of the wrong version is replaced, Wi-Fi login pages and GitHub's request limit are recognised, and an unwritable data folder or a crash while opening the window is explained instead of failing silently.
- Improved frame rates of several visuals without changing how they look. BedESP's Wool colour stops at the nearest wool block instead of reading 1183 blocks per bed every frame, and its bed scan resolves each block id once. ESP, ChestESP, ItemESP and BedESP boxes draw their outline in one call instead of three. 2D ESP saves and restores the OpenGL state once per frame instead of once per player and prepares its gradient shader without per-element lookups. LiquidGlass copies only the part of the screen a pane can sample instead of the whole screen for every pane. Cute Visuals reuses precomputed heart, dot and star shapes, rounded HUD backgrounds and blurred ArrayList rows are drawn in one call, and module, language and font-width lookups are cached.
- Added CustomModelRenderer (Visual) with two modes. **Swords** replaces swords in hand with a 3D model held exactly like the sword in first and third person, including blocking and Animations. **Player Model** replaces the player body with a character whose head, arms and legs follow vanilla's walking, sneaking, swinging and bow poses. Defaults are the Sketchfab CS knife and Star Wars character collections, downloaded on selection with your Sketchfab API token (`.models token`); own `.glb`, `.gltf`, `.obj` and `.zip` models go into `.minecraft/vibe/models/swords` or `players`, and `.models import` adds any Sketchfab model or collection. Knives are oriented automatically, rigged characters use their skeleton and static ones are split by their proportions, with T-poses lowered. Sword Scale and Player Scale resize the models. Loading runs in the background; display lists, a triangle Detail Limit, a distance LOD and a Texture Size cap keep large models fast. See [docs/CUSTOM_MODELS.md](CUSTOM_MODELS.md).
- Improved Scaffold. The rotations are now called Normal (formerly Intave) and GodBridge (formerly Polar and God Bridge); saved profiles keep their choice. Normal rotations turn at a Rotation Speed min/max range with Normal and Acceleration modes like Killaura (replacing Smooth Speed) and never turn more than 90 degrees away from the bridging direction, so jumping no longer makes them look ahead. Sideways looks back-left or back-right depending on which half of the block the player stands on, and straight back on diagonal bridges.
- Scaffold's Sneak now sneaks only at the end of a block, with Block End Distance and a fixed or randomized unsneak delay like Eagle (replacing the timed Sneak Delay). Prevent Double Sneaking keeps sneaking on a diagonal bridge from the first edge until the player has crossed into the block at the corner, instead of sneaking at each edge.
- Fixed Scaffold's GodBridge staring at the block without placing: it no longer holds sneak before building or skips placements while sneaking, looks past whichever side of the block reaches the face, and keeps the Keep Y height instead of jumping every seven blocks.
- Scaffold's Telly mode now telly-bridges: it runs and jumps facing forward, turns around only after Telly Ticks of a jump that would land in a gap, places several blocks in the air and faces forward again for the next run-up. Jumps over existing blocks no longer turn around.
- Added Smooth Back Rotate to MoveFix: when on, the server rotation turns back to the camera at Rotate Back Speed after Scaffold, Killaura or another module releases it; when off, it returns at once.
- Fixed 2D ESP health and armor bars starting above the box and ending short of its bottom: bars now span exactly the drawn box, outlines included, and every element keeps its gap from the box's visible edge.
- Improved the HUD editor preview: it renders the HUD at the game's own resolution and shows it scaled down, so outlines and text no longer break up, and every element uses its in-game renderer, size and anchor, also in the main menu. Elements without live data show sample content instead of disappearing or being drawn as differently sized placeholder cards (Stalker with nobody tracked, Health hidden at full health, an empty sidebar, no armour). Long music titles no longer vanish in the preview, and ArrayList blur no longer samples the wrong screen region there.
- Fixed the HUD scoreboard being drawn upside down with its title below the scores; it now matches vanilla's order. Stalker skin faces are no longer tinted by the row outline colour.
- Fixed the Vibe Launcher's memory setting having no effect: Unimined's default `-Xmx2G` replaced `vibeMaxMemory` when the game started.
- Reorganized the source: modules live in one package per ClickGUI category, the UI is split into ClickGUI, screens, menus, accounts, games and renderers, and the build logic moved into `gradle/`. The mod JAR no longer bundles Nashorn 15 and ASM 7, which cannot run on Minecraft's Java 8 and made Forge log class-scan errors at startup; the NES emulator keeps using Rhino. `run-fresh.bat` now uses the `vibeFreshRun` Gradle property.
- Added Scaffold (World): Normal and Telly modes, Intave, Polar and God Bridge rotations, Sideways, Keep Y, NCP/Timer/Intave tower, Always/Off/Legit sprint, timed Sneak, Safe Walk, Jump, Drag Click, Swing, Smooth Speed and a Render Count panel. Rotations go through MoveFix, whose Correct Movement mode applies to them (Scaffold's Move Fix option uses Silent when MoveFix is set to Off, and Off when the option is disabled); blocks are only placed when the ray of the rotation actually sent hits the chosen face. Spoof Slot keeps the visible hotbar slot while the server holds the blocks. KillAura, LagRange, TimerRange and Sprint pause while Scaffold is enabled.
- Redesigned the HUD editor in the main-menu and Account Manager style, following the selected menu theme: an element list with visibility switches, a live preview with snap guides, scale and theme controls, and compact setting cards with sliders, dropdowns and a draggable colour picker. Changes still save automatically, now confirmed in the status bar.
- Added Token login to the Account Manager: paste a Minecraft access token (`eyJra...`, usable until it expires, with the remaining time shown in the list) or a Microsoft refresh token (`M.C...`, stays signed in and renews itself). Tokens are stored encrypted in the account vault and only shown as a short preview.
- Rebuilt the Vibe Launcher: a play bar with live download/build progress and Stop, Vibe/GTA7/GTA8 modes, account choice with skin heads, a rotating 3D skin preview with Vibe's ESP, mod management from `mcmod.info`, shared themes, settings for memory and updates, a console, delta source updates and German/English text. The client adds the `gta8` launcher route and the `vibeMaxMemory` Gradle property for `runClient`.
- Added GTA8: Los Vibes in the Meme category, a standalone 1.6 km open city with an HDR shader renderer (cascaded shadows, physical sky, weather, wet roads, bloom), Pacejka tyre driving physics, lane and traffic-light traffic, pedestrians, a witness-based police search, six weapons, jobs, shops and encrypted saves. See [docs/GTA8.md](GTA8.md); `./gradlew verifyGta8Rendering` renders offscreen checks.
- Moved the changelog into `docs/` and documented the project layout; Windows build/run launchers remain in the project root.
- Added Licenses & credits in the main and pause menus, with Schizoid attribution, offline license texts, scrolling and source links. Consolidated license texts, THIRD_PARTY_NOTICES.md and review evidence in LICENSES/.
- Added Schizoid-derived Fog with depth-based Kawase/Gaussian blur, custom colors, animated rainbow and sky controls; Fog and CustomCrosshair also render in GTA7.
- Added the expanding reflective Torus option to Hitmarker, with the complete ported mesh, normals and noise/reflection shaders.
- Added Music with a draggable cover-art HUD, Windows media titles/timeline, MP3 internet radio and configurable audio-reactive waves, bars and lines from radio PCM or Windows output loopback.
- Added run-fresh.bat for a separate empty first-start profile on every launch; run.bat continues to use its existing settings and accounts.
- Added a small Changelog toggle that expands the scrollable release history alongside the menu, or over it on small windows, with Escape/outside-click dismissal.
- Added six persistent menu/account colour presets: Lavender, Ocean, Mint, Rose, Amber and Graphite.
- Added automatic Netscape cookie folder import at `vibe/cookies`, with saved-account deduplication, valid/invalid/error folders, per-file result notes and folder/pause controls under More.
- Added Vibe Accounts in the main menu and multiplayer server list, with Microsoft browser sign-in, saved account switching, offline profiles and launcher-session restoration.
- Added encrypted account storage, automatic Microsoft token refresh, cancellation and readable authentication errors.
- Added encrypted Vibe backup file/folder import with duplicate handling and backup export.
- Added Cookie login for exported Microsoft session cookies in Netscape .txt format, with expiry/domain/path validation, OAuth PKCE, encrypted refresh-token storage and browser-login guidance when confirmation is required.
- Documented the pinned Schizoid sources and AGPLv3/MIT terms, bundled their license texts, and added matching source archives plus the `.source` command.
- Fixed skin heads using stale launcher properties after account switching; public profiles now resolve independently, with name lookup for offline profiles and retries after temporary failures. Skin faces render square without a rounded frame.
- Removed the vanilla first frame when returning to the main menu and forced newly resized shader buffers to render immediately.
- Centred the main-menu controls and matched the account manager with smooth, antialiased rounded panels, subtle buttons and an active-profile card that also fits small windows.
- Replaced Realms with Alt Manager, removed the language globe and grouped Discord/shader controls inside the menu.
- Replaced profile initials with asynchronously loaded Minecraft skin faces, including the hat layer and standard-skin fallback.
- Enabled the bundled prestige.frag shader by default on first launch; saved shader choices remain respected.
- Redesigned account screens with rounded panels, profile initials, active-account badges, responsive layouts and clearer status messages. Moved offline, launcher and backup tools into More, and matched the Microsoft code, offline-profile and removal screens to the new style.
- Fixed cookie login rejecting Microsoft's normal redirects with a trailing empty `#`, which incorrectly reported that browser confirmation was required.
- Cookie login now uses Minecraft Java authentication directly, removing the extra IAS consent step for valid Microsoft sessions.
- Saved accounts retain their issuing OAuth application for correct token refresh; existing version 1 vaults and backups remain readable.
- Cookie login now distinguishes missing application consent, interactive sign-in requirements and declined access.

## v0.0.5

- Added catalogue paging and search for an offline snapshot of every published catalogue accessory, including 1.8.9-safe local PNG previews; the per-installation asset cache remains a fallback for future entries.
- Added a 1.8.9 JSON model renderer for authored element rotation and rotated face UVs, attached to the matching head, body, arm or leg pose.
- Reworked Cosmetics around editable, persistent presets for the local player and individual friends.
- Replaced all generated stand-in cosmetics with the public Cosmetica catalogue: presets now equip the original authored model JSON and texture from the catalogue.

## v0.0.4

- Added BlockOverlay with independent outline/fill colour modes, directional fades/rainbows and three block-break animations.
- Added the Language module and first-run flag selection for English, Chinese, Russian, Japanese and Bavarian interface labels.
- Reworked Silent and Strict MoveFix around shared effective rotation plus walking-packet transport; the camera is no longer reassigned while silent correction is active.
- Reworked W-Tab timing around chance, release delay, re-press delay and vulnerable-hit selection; added Debug messages for backtracked hits and active FakeLag queueing.
- Reworked the main menu into a Skeet surface with an in-menu changelog, capped-resolution/throttled shader rendering, and a safe vanilla kick/disconnect backdrop.

## v0.0.3

- Added W-Tab, optional local debug messages, CPS and CPS Graph HUD elements.
- Added BedESP, BlockChangeESP, FakeLag and Backtrack modules.
- Added a Skeet-style main menu while retaining third-party menu buttons.
- Improved particle glyphs, FastPlace CPS accounting, HUD defaults and Inventory Editor copy.
- Optimized the NES frame/input path and bundled runtime loading.
- Tightened delayed-packet ordering: inventory, interaction, transaction, correction and keep-alive traffic now bypass delay queues safely.
