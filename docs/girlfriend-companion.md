# Girlfriend companion

**Model** chooses who follows you, and any number can be selected at once. Each one keeps its own spot and only one speaks at a time. Cedric is the default: a rigged and animated 3D model that comes with Vibe, with the shirt and proportion settings below. Vibe is the drawn companion, the only one with Outfit, Hair, Outfit, Accent and Eye Color. Your own files follow after them.

## Vibe

Girlfriend remains in Meme. The adult companion has a smaller head, shaped hairline, an opaque outer scalp, a detailed 128-pixel skin, layered hair and a hair clip. A modest clothed bust is part of each outfit. Outfit defaults to Goth: a dark fitted corset-style top, cropped jacket, choker, chain-trimmed pleated skirt, fingerless gloves and laced tall boots. Chic offers the colored cropped jacket/top and skirt. Casual keeps the hoodie, jeans and sneakers. Hair, outfit, accent and eye colors are independent settings. The native walk cycle also animates the hair; idle blinking and a speaking animation add small facial movements.

## Own models

**Open Model Folder** opens `config/vibe/girlfriend`; every `.glb` in it appears under Model within two seconds, with no restart. The names Cedric and Vibe are taken. The files stay on your computer and are never uploaded.

A file needs a skeleton and skinned meshes, at most 64 MB, 120,000 triangles and 4096-pixel PNG or JPEG textures, without Draco or Meshopt compression. The model looks along +Z and is scaled to the height set by Model Scale. Vibe finds clips by a word in their name:

| Clip | When |
| --- | --- |
| Idle | Standing |
| Walk, Run | Following, in step with the distance covered |
| Air (or Jump, Fall) | In the air for more than two ticks |
| Hurt (or Hit) | You hit the companion |
| Talk | A voice line plays, only above the hips |
| Wave | Now and then while standing, only above the hips |
| Punch (or Attack) | Hits at your opponent, only above the hips. Models without it stay out of fights |
| Ride (or Sit) | Cedric on a pet |

**Neck Length**, **Head Size**, **Body Weight**, **Belly Size**, **Shoulder Width**, **Arm Length** and **Leg Length** change Cedric or an own model while it moves; 1 is the size in the file and **Reset Proportions** returns to it. They find the bones by their names, such as Mixamo's or Blender's. The file itself is not changed.

**Shirt Color** dyes the shirt. **Front Text** and **Back Text** print up to 80 characters on it, by default `N an o` and `joxo.cc`, with **Text Color**, **Text Size** and **Text Font**. Comic Sans is the font of your computer; where it is missing, the bundled Comic Relief with the same letter widths takes its place. Long text wraps and shrinks until it fits, and `|` starts a new line. Shirts are the materials with `shirt`, `hoodie` or `jersey` in their name; a light texture takes colors best. The print moves with the body.

Missing clips are skipped. Joints with `head` and `neck` in their name turn towards you, and everything from the first `spine` or `chest` joint counts as above the hips. If a file can't be used, Vibe says why in chat.

## Voice lines

Cedric only uses his own voice. All 75 of his lines can come when you hit him, and each also fits some other situations:

| Folder | When |
| --- | --- |
| `join` | You enter a world |
| `low` | You take damage below half of your health |
| `fall` | A fall hurts you |
| `death`, `respawn` | You die, you are back |
| `eat`, `break`, `bed` | You eat, break a block, break a bed |
| `fight`, `punch` | Cedric joins a fight, Cedric hits |
| `kill`, `escape` | Your opponent dies or gets away |
| `left` | He had to be brought back to you |
| `ride` | He gets on a pet |
| `pet` | You hit a pocket pet |

**Open Voice Folder** opens `config/vibe/girlfriend/<model>`. OGG (Vorbis) or WAV files in it are lines for hits, and those in one of the folders above are for that situation. They come in addition to Cedric's lines. Lines come at random, never the same twice in a row and never two at once, with a pause of some seconds between two situations. The line comes from the model's direction and plays the Talk clip. A file can have at most 20 MB; Vibe plays up to 30 seconds of it. Own models without files stay silent. The files stay on your computer.

The background of Cedric's recordings was removed with Demucs, which separates a voice from everything else. In three lines that took some of the voice too, so there it is only turned down.

## Riding and fighting

**Ride** puts Cedric on Carl or Anton: always, never, or sometimes. Sometimes also puts him on Carl for every third fight or so. If Pocket Pets shows that pet, he borrows yours and gives it back.

**Help In Fights** sends Cedric to a player you attack, by hand, with Kill Aura or with Left Clicker. He runs there, punches and talks until you stop for six seconds or your opponent is out of reach. It is only drawn on your screen: no packet, no damage, and he never catches a hit that is meant for a real entity.

**China Hat** gives him the hat of CustomCosmetics with your settings, also while your own is off.

## Behaviour

Follow Distance defaults to two blocks. Follow Speed and Model Scale are configurable. The controller follows behind the player's direction of travel and rests wherever it is close enough; turning the camera while standing still leaves its position unchanged. It runs as fast as it has to to keep up, also with a player on ice. It routes around loaded block shapes, walks past corners, steps or jumps over obstacles and swims at the surface. Blocks that are a little lower than a whole one, such as soul sand, honey, chests, beds and deep snow, count as ground, and pets use gaps of their own size. It keeps away from fire, magma, cactus, cobweb and powder snow. It is only brought back if it finds no way for two seconds, is more than 32 blocks away or its chunk is gone. Flight keeps it nearby in clear air. Pocket Pets use the same controller.

The companion is render-only and is absent from Minecraft's world entity lists. It sends no movement packets and cannot become a combat target, push players, trigger blocks or change the world.

All 19 existing reactions are available as mono Vorbis clips in seven native sound events. Minecraft owns positional playback, distance attenuation, stereo direction, game volume categories and pausing. Each voice follows the companion's mouth; clips do not overlap and stop on disable, disconnect or world change. The old JavaSound MP3 playback is no longer used.

Original MP3s are retained. `tools/convert-girlfriend-audio.ps1` reproduces the mono Ogg derivatives using a local libsndfile library; this library is not needed to run Vibe.

Validation: `RiggedModelTest`, `-PgirlfriendSmoke=<file.glb>` (also ground, walls, riding, fights and hits on pets), `VoiceClipsTest`, `CompanionFollowerTest`, `GirlfriendVoiceTest`, `verifyCompanion`, `verifyFreecamProduction`.
