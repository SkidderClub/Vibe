fill -44 64 18 -18 64 44 minecraft:polished_blackstone_bricks
fill -42 65 21 -20 74 42 minecraft:air
fill -42 64 21 -20 64 42 minecraft:smooth_sandstone
fill -40 64 29 -33 64 37 minecraft:red_terracotta
fill -30 64 29 -22 64 38 minecraft:blue_terracotta
setblock -36 65 33 minecraft:red_bed[part=foot,facing=south]
setblock -36 65 34 minecraft:red_bed[part=head,facing=south]
setblock -26 65 33 minecraft:blue_bed[part=foot,facing=south]
setblock -26 65 34 minecraft:blue_bed[part=head,facing=south]
fill -28 65 32 -24 65 32 minecraft:oak_planks
fill -28 65 35 -24 65 35 minecraft:end_stone
fill -28 65 33 -28 65 34 minecraft:white_wool
fill -24 65 33 -24 65 34 minecraft:white_wool
fill -27 66 33 -25 66 34 minecraft:end_stone
setblock -31 65 20 minecraft:barrel
item replace block -31 65 20 container.0 with minecraft:white_wool 64
item replace block -31 65 20 container.1 with minecraft:oak_planks 64
item replace block -31 65 20 container.2 with minecraft:end_stone 64
item replace block -31 65 20 container.3 with minecraft:shears
item replace block -31 65 20 container.4 with minecraft:diamond_pickaxe
item replace block -31 65 20 container.5 with minecraft:iron_axe
execute unless entity @e[type=minecraft:text_display,tag=vibe_beds_hint] run summon minecraft:text_display -31 68 25 {Tags:["vibe_beds_hint"],billboard:"center",text:{text:"Red: open defense plot  ·  Blue: mixed-material shell",color:"gold"},shadow:1b}
