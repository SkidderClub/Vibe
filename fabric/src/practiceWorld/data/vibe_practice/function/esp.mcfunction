fill 18 64 18 44 64 44 minecraft:polished_deepslate
fill 20 65 21 42 73 42 minecraft:air
kill @e[tag=vibe_esp_sample]
fill 20 64 21 42 64 42 minecraft:gray_concrete
fill 20 65 30 34 68 30 minecraft:deepslate_bricks
fill 36 65 30 42 68 30 minecraft:purple_stained_glass
fill 31 65 32 31 68 41 minecraft:bricks
fill 34 64 35 40 66 40 minecraft:smooth_quartz
setblock 22 65 23 minecraft:chest[facing=south]
setblock 24 65 23 minecraft:ender_chest[facing=south]
setblock 22 65 35 minecraft:chest[facing=north]
setblock 24 65 35 minecraft:purple_shulker_box
setblock 26 65 35 minecraft:barrel
setblock 26 65 37 minecraft:diamond_ore
setblock 26 65 38 minecraft:deepslate_emerald_ore
fill 25 65 36 25 67 39 minecraft:stone
fill 27 65 36 27 67 39 minecraft:stone
setblock 26 66 38 minecraft:stone
setblock 26 65 39 minecraft:stone
setblock 22 65 39 minecraft:ancient_debris
summon minecraft:armor_stand 27.5 65 34.5 {Tags:["vibe_esp_sample"],ShowArms:1b,NoGravity:1b,Invulnerable:1b,CustomName:{text:"Armor silhouette"},CustomNameVisible:1b}
item replace entity @e[type=minecraft:armor_stand,tag=vibe_esp_sample,limit=1] armor.head with minecraft:golden_helmet
item replace entity @e[type=minecraft:armor_stand,tag=vibe_esp_sample,limit=1] armor.chest with minecraft:iron_chestplate
summon minecraft:villager 37.5 67 37.5 {Tags:["vibe_esp_sample"],NoAI:1b,PersistenceRequired:1b,Invulnerable:1b,CustomName:{text:"Elevated target"},CustomNameVisible:1b}
summon minecraft:cow 27.5 65 25.5 {Tags:["vibe_esp_sample"],NoAI:1b,PersistenceRequired:1b,Invulnerable:1b,CustomName:{text:"Visible target"},CustomNameVisible:1b}
summon minecraft:item 38.5 65 25.5 {Tags:["vibe_esp_sample"],Age:-32768s,PickupDelay:32767s,Invulnerable:1b,Item:{id:"minecraft:diamond",count:1}}
execute unless entity @e[type=minecraft:text_display,tag=vibe_esp_hint] run summon minecraft:text_display 32 67 20 {Tags:["vibe_esp_hint"],billboard:"center",text:{text:"Opaque & glass walls  ·  Exposed & hidden ores  ·  Containers",color:"light_purple"},shadow:1b}
