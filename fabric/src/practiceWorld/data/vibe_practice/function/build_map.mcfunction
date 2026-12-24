fill -47 63 -47 47 63 47 minecraft:deepslate_tiles
fill -47 64 -47 47 64 47 minecraft:stone_bricks
fill -47 65 -47 47 65 -47 minecraft:polished_blackstone_wall
fill -47 65 47 47 65 47 minecraft:polished_blackstone_wall
fill -47 65 -46 -47 65 46 minecraft:polished_blackstone_wall
fill 47 65 -46 47 65 46 minecraft:polished_blackstone_wall
fill -5 64 -46 5 64 46 minecraft:smooth_stone
fill -46 64 -5 46 64 5 minecraft:smooth_stone
fill -1 64 -46 1 64 46 minecraft:polished_andesite
fill -46 64 -1 46 64 1 minecraft:polished_andesite
fill -7 64 -7 7 64 7 minecraft:polished_deepslate
fill -5 64 -5 5 64 5 minecraft:smooth_quartz
fill -3 64 -3 3 64 3 minecraft:cyan_terracotta
fill -1 64 -1 1 64 1 minecraft:sea_lantern
fill -6 65 -6 -6 68 -6 minecraft:polished_basalt
fill 6 65 -6 6 68 -6 minecraft:polished_basalt
fill -6 65 6 -6 68 6 minecraft:polished_basalt
fill 6 65 6 6 68 6 minecraft:polished_basalt
setblock -6 69 -6 minecraft:sea_lantern
setblock 6 69 -6 minecraft:sea_lantern
setblock -6 69 6 minecraft:sea_lantern
setblock 6 69 6 minecraft:sea_lantern
fill -6 70 -6 6 70 -6 minecraft:polished_blackstone_slab[type=top]
fill -6 70 6 6 70 6 minecraft:polished_blackstone_slab[type=top]
fill -6 70 -5 -6 70 5 minecraft:polished_blackstone_slab[type=top]
fill 6 70 -5 6 70 5 minecraft:polished_blackstone_slab[type=top]
fill -46 65 -9 -9 65 -8 minecraft:polished_blackstone_slab[type=bottom]
fill 9 65 -9 46 65 -8 minecraft:polished_blackstone_slab[type=bottom]
fill -46 65 8 -9 65 9 minecraft:polished_blackstone_slab[type=bottom]
fill 9 65 8 46 65 9 minecraft:polished_blackstone_slab[type=bottom]
fill -46 65 -9 -37 65 -9 minecraft:flowering_azalea_leaves
fill -25 65 -9 -9 65 -9 minecraft:azalea_leaves
fill 9 65 -9 25 65 -9 minecraft:azalea_leaves
fill 37 65 -9 46 65 -9 minecraft:flowering_azalea_leaves
fill -46 65 9 -37 65 9 minecraft:flowering_azalea_leaves
fill -25 65 9 -9 65 9 minecraft:azalea_leaves
fill 9 65 9 25 65 9 minecraft:azalea_leaves
fill 37 65 9 46 65 9 minecraft:flowering_azalea_leaves
fill -14 65 -9 -14 68 -9 minecraft:polished_basalt
fill 14 65 -9 14 68 -9 minecraft:polished_basalt
fill -14 65 9 -14 68 9 minecraft:polished_basalt
fill 14 65 9 14 68 9 minecraft:polished_basalt
setblock -14 69 -9 minecraft:sea_lantern
setblock 14 69 -9 minecraft:sea_lantern
setblock -14 69 9 minecraft:sea_lantern
setblock 14 69 9 minecraft:sea_lantern
fill -46 64 -13 -14 64 -11 minecraft:red_terracotta
fill 14 64 -13 46 64 -11 minecraft:cyan_terracotta
fill -46 64 11 -14 64 13 minecraft:yellow_terracotta
fill 14 64 11 46 64 13 minecraft:purple_terracotta
summon minecraft:text_display 0.5 68 -3 {billboard:"center",text:{text:"VIBE PRACTICE WORLD",color:"aqua",bold:true},background:0,shadow:1b,transformation:{translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],scale:[2f,2f,2f]}}
summon minecraft:text_display 0.5 67 3 {billboard:"center",text:{text:"/trigger vibe_lab for station controls",color:"white"},background:0,shadow:1b}
summon minecraft:text_display -31 67 -12 {billboard:"center",text:{text:"COMBAT ARENA",color:"red",bold:true},background:0,shadow:1b}
summon minecraft:text_display 31 67 -12 {billboard:"center",text:{text:"BUILDER YARD",color:"aqua",bold:true},background:0,shadow:1b}
summon minecraft:text_display -31 67 12 {billboard:"center",text:{text:"BED DEFENSE",color:"gold",bold:true},background:0,shadow:1b}
summon minecraft:text_display 31 67 12 {billboard:"center",text:{text:"ESP GALLERY",color:"light_purple",bold:true},background:0,shadow:1b}
summon minecraft:text_display 0.5 67 -13 {billboard:"center",text:{text:"MOVEMENT & PROJECTILES",color:"green",bold:true},background:0,shadow:1b}
summon minecraft:text_display 0.5 67 13 {billboard:"center",text:{text:"SUPPLIES & MINING",color:"yellow",bold:true},background:0,shadow:1b}
function vibe_practice:combat
function vibe_practice:builder
function vibe_practice:beds
function vibe_practice:esp
function vibe_practice:movement
function vibe_practice:supplies
data modify storage vibe_practice:world version set value 1
