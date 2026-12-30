# Girlfriend companion

**Model** chooses who follows you. Cedric is the default: a rigged and animated 3D model that comes with Vibe, with the shirt and proportion settings below. Vibe is the drawn companion, the only one with Outfit, Hair, Outfit, Accent and Eye Color. Your own files follow after them.

## Vibe

Girlfriend remains in Meme. The adult companion has a smaller head, shaped hairline, an opaque outer scalp, a detailed 128-pixel skin, layered hair and a hair clip. A modest clothed bust is part of each outfit. Outfit defaults to Goth: a dark fitted corset-style top, cropped jacket, choker, chain-trimmed pleated skirt, fingerless gloves and laced tall boots. Chic offers the colored cropped jacket/top and skirt. Casual keeps the hoodie, jeans and sneakers. Hair, outfit, accent and eye colors are independent settings. The native walk cycle also animates the hair; idle blinking and a speaking animation add small facial movements.

## Own models

**Model Folder** opens `config/vibe/girlfriend`; every `.glb` in it appears under Model within two seconds, with no restart. The names Cedric and Vibe are taken. The files stay on your computer and are never uploaded.

A file needs a skeleton and skinned meshes, at most 64 MB, 120,000 triangles and 4096-pixel PNG or JPEG textures, without Draco or Meshopt compression. The model looks along +Z and is scaled to the height set by Model Scale. Vibe finds clips by a word in their name:

| Clip | When |
| --- | --- |
| Idle | Standing |
| Walk, Run | Following, in step with the distance covered |
| Air (or Jump, Fall) | In the air for more than two ticks |
| Hurt (or Hit) | You hit the companion |
| Talk | A voice line plays, only above the hips |
| Wave | Now and then while standing, only above the hips |

**Neck Length**, **Head Size**, **Body Weight**, **Belly Size**, **Shoulder Width**, **Arm Length** and **Leg Length** change Cedric or an own model while it moves; 1 is the size in the file and **Reset Proportions** returns to it. They find the bones by their names, such as Mixamo's or Blender's. The file itself is not changed.

**Shirt Color** dyes the shirt. **Front Text** and **Back Text** print up to 80 characters on it, with **Text Color**, **Text Size** and **Text Font**. Long text wraps and shrinks until it fits, and `|` starts a new line. Shirts are the materials with `shirt`, `hoodie` or `jersey` in their name; a light texture takes colors best. The print moves with the body.

Missing clips are skipped. Joints with `head` and `neck` in their name turn towards you, and everything from the first `spine` or `chest` joint counts as above the hips. If a file can't be used, Vibe says why in chat.

## Voice lines for hits

Cedric says one of 75 short lines when you hit him.

**Voice Folder** opens `config/vibe/girlfriend/<model>`. Put OGG (Vorbis) or WAV files into it to give your own model lines or Cedric more of them. The lines come at random, never the same twice in a row and never two at once. The line comes from the model's direction and plays the Talk clip. A file can have at most 20 MB; Vibe plays up to 30 seconds of it. Own models without files stay silent. The files stay on your computer.

## Behaviour

Follow Distance defaults to two blocks. Stay Within defaults to six blocks. Follow Speed and Model Scale are configurable. The controller follows behind the player's direction of travel; turning the camera while standing still leaves her position unchanged. It routes around loaded block shapes, steps or jumps over obstacles and floats in water. It repositions in nearby safe terrain after a teleport or if it cannot get unstuck. Creative flight keeps her nearby in clear air.

The companion is render-only and is absent from Minecraft's world entity lists. It sends no movement packets and cannot become a combat target, push players, trigger blocks or change the world.

All 19 existing reactions are available as mono Vorbis clips in seven native sound events. Minecraft owns positional playback, distance attenuation, stereo direction, game volume categories and pausing. Each voice follows the companion's mouth; clips do not overlap and stop on disable, disconnect or world change. The old JavaSound MP3 playback is no longer used.

Original MP3s are retained. `tools/convert-girlfriend-audio.ps1` reproduces the mono Ogg derivatives using a local libsndfile library; this library is not needed to run Vibe.

Validation: `RiggedModelTest`, `-PgirlfriendSmoke=<file.glb>`, `VoiceClipsTest`, `CompanionFollowerTest`, `GirlfriendVoiceTest`, `verifyCompanion`, `verifyFreecamProduction`.
