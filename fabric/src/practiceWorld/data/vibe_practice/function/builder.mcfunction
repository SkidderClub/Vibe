fill 18 64 -44 44 64 -18 minecraft:polished_andesite
fill 21 65 -41 41 73 -21 minecraft:air
fill 22 64 -40 40 64 -22 minecraft:smooth_stone
fill 23 64 -39 39 64 -23 minecraft:white_concrete
fill 31 64 -39 31 64 -23 minecraft:cyan_concrete
fill 23 64 -31 39 64 -31 minecraft:cyan_concrete
setblock 31 64 -31 minecraft:sea_lantern
fill 24 65 -36 24 66 -32 minecraft:cobblestone
fill 38 65 -30 38 67 -27 minecraft:dirt
setblock 31 65 -31 minecraft:cobblestone
setblock 31 65 -18 minecraft:barrel
item replace block 31 65 -18 container.0 with minecraft:oak_planks 64
item replace block 31 65 -18 container.1 with minecraft:stone_bricks 64
item replace block 31 65 -18 container.2 with minecraft:glass 64
item replace block 31 65 -18 container.3 with minecraft:diamond_pickaxe
item replace block 31 65 -18 container.4 with minecraft:iron_axe
item replace block 31 65 -18 container.5 with minecraft:iron_shovel
fill 20 65 -43 42 65 -43 minecraft:copper_grate
execute unless entity @e[type=minecraft:text_display,tag=vibe_builder_hint] run summon minecraft:text_display 31 67 -20 {Tags:["vibe_builder_hint"],billboard:"center",text:{text:"practice-pavilion.litematic\n.build pos 31 65 -31  ·  Materials in the barrel",color:"aqua"},shadow:1b}
