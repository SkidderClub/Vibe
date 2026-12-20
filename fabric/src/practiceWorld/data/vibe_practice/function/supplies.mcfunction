fill -13 65 17 13 74 44 minecraft:air
fill -13 64 17 13 64 44 minecraft:polished_deepslate
fill -11 64 19 11 64 41 minecraft:stripped_spruce_wood
fill -11 65 20 -11 69 41 minecraft:spruce_log
fill 11 65 20 11 69 41 minecraft:spruce_log
fill -11 66 25 -11 68 35 minecraft:yellow_stained_glass_pane
fill 11 66 25 11 68 35 minecraft:orange_stained_glass_pane
fill -11 70 20 11 70 41 minecraft:dark_oak_slab[type=bottom]
fill -10 69 21 10 69 21 minecraft:ochre_froglight
fill -10 69 40 10 69 40 minecraft:ochre_froglight
setblock -7 65 23 minecraft:chest[facing=north]
item replace block -7 65 23 container.0 with minecraft:stone_sword
item replace block -7 65 23 container.3 with minecraft:diamond_sword
item replace block -7 65 23 container.8 with minecraft:golden_apple 8
item replace block -7 65 23 container.11 with minecraft:wooden_pickaxe
item replace block -7 65 23 container.13 with minecraft:iron_pickaxe
item replace block -7 65 23 container.20 with minecraft:chainmail_chestplate
item replace block -7 65 23 container.25 with minecraft:diamond_chestplate
setblock 7 65 23 minecraft:lime_shulker_box
item replace block 7 65 23 container.2 with minecraft:totem_of_undying
item replace block 7 65 23 container.6 with minecraft:cobweb 16
item replace block 7 65 23 container.12 with minecraft:shield
item replace block 7 65 23 container.21 with minecraft:crossbow
setblock -2 65 23 minecraft:crafting_table
setblock 2 65 23 minecraft:furnace[facing=north]
setblock -7 65 28 minecraft:barrel
item replace block -7 65 28 container.0 with minecraft:oak_log 64
item replace block -7 65 28 container.1 with minecraft:iron_ingot 32
item replace block -7 65 28 container.2 with minecraft:raw_iron 16
item replace block -7 65 28 container.3 with minecraft:coal 32
item replace block -7 65 28 container.4 with minecraft:stick 32
item replace block -7 65 28 container.5 with minecraft:bread 32
fill -9 65 37 -2 68 40 minecraft:stone
setblock -8 66 37 minecraft:oak_log
setblock -7 66 37 minecraft:gravel
setblock -6 66 37 minecraft:iron_ore
setblock -5 66 37 minecraft:diamond_ore
setblock -4 66 37 minecraft:deepslate_diamond_ore
setblock -3 66 37 minecraft:obsidian
fill 3 65 36 9 69 41 minecraft:smooth_basalt
fill 4 65 36 8 68 40 minecraft:calcite
fill 5 65 36 7 67 39 minecraft:amethyst_block
fill 4 65 35 8 68 38 minecraft:air
setblock 5 65 37 minecraft:budding_amethyst
setblock 6 65 37 minecraft:budding_amethyst
setblock 7 65 37 minecraft:budding_amethyst
setblock 5 66 37 minecraft:small_amethyst_bud[facing=up]
setblock 6 66 37 minecraft:large_amethyst_bud[facing=up]
setblock 7 66 37 minecraft:amethyst_cluster[facing=up]
setblock 5 67 39 minecraft:budding_amethyst
setblock 6 67 39 minecraft:budding_amethyst
setblock 5 67 38 minecraft:amethyst_cluster[facing=north]
setblock 6 67 38 minecraft:amethyst_cluster[facing=north]
execute unless entity @e[type=minecraft:text_display,tag=vibe_supply_hint] run summon minecraft:text_display 0.5 67 19 {Tags:["vibe_supply_hint"],billboard:"center",text:{text:"Loot & crafting  ·  Mixed blocks  ·  Amethyst growth samples",color:"gold"},shadow:1b}
