fill -13 65 -44 13 74 -14 minecraft:air
fill -13 64 -44 13 64 -14 minecraft:polished_deepslate
fill -12 64 -44 -8 64 -14 minecraft:packed_ice
fill -6 64 -44 -2 64 -14 minecraft:smooth_stone
fill 2 64 -44 6 64 -14 minecraft:smooth_stone
fill 8 64 -44 12 64 -14 minecraft:dark_prismarine
fill -6 65 -23 -2 65 -23 minecraft:stone_slab[type=bottom]
fill -6 65 -28 -2 65 -28 minecraft:stone_brick_stairs[facing=north]
fill -6 65 -29 -2 65 -30 minecraft:stone_bricks
fill -6 66 -31 -2 66 -31 minecraft:stone_brick_stairs[facing=north]
fill -6 65 -32 -2 66 -34 minecraft:stone_bricks
fill -6 67 -34 -2 67 -34 minecraft:stone_brick_stairs[facing=north]
fill -6 65 -35 -2 66 -42 minecraft:stone_bricks
fill 2 64 -31 6 64 -23 minecraft:air
fill 2 63 -31 6 63 -23 minecraft:slime_block
fill 2 65 -36 2 70 -36 minecraft:scaffolding
fill 6 65 -37 6 70 -37 minecraft:oak_planks
fill 6 65 -36 6 70 -36 minecraft:ladder[facing=south]
fill 8 64 -37 12 64 -23 minecraft:water
fill 8 65 -43 12 67 -43 minecraft:redstone_lamp
setblock 8 66 -42 minecraft:target
setblock 10 67 -42 minecraft:target
setblock 12 65 -42 minecraft:target
setblock 10 65 -16 minecraft:barrel
item replace block 10 65 -16 container.0 with minecraft:bow
item replace block 10 65 -16 container.1 with minecraft:crossbow
item replace block 10 65 -16 container.2 with minecraft:arrow 64
item replace block 10 65 -16 container.3 with minecraft:ender_pearl 16
item replace block 10 65 -16 container.4 with minecraft:snowball 16
item replace block 10 65 -16 container.5 with minecraft:oak_planks 64
execute unless entity @e[type=minecraft:text_display,tag=vibe_movement_hint] run summon minecraft:text_display 0.5 67 -19 {Tags:["vibe_movement_hint"],billboard:"center",text:{text:"Ice  /  Steps  /  Bridge gap & ladder  /  Water & range",color:"green"},shadow:1b}
