execute if score @s vibe_lab matches 1 run function vibe_practice:menu
execute if score @s vibe_lab matches 2 run teleport @s 0.5 65 0.5 180 0
execute if score @s vibe_lab matches 3 run teleport @s -31.5 65 -14.5 180 0
execute if score @s vibe_lab matches 4 run teleport @s 31.5 65 -14.5 180 0
execute if score @s vibe_lab matches 5 run teleport @s -31.5 65 14.5 0 0
execute if score @s vibe_lab matches 6 run teleport @s 31.5 65 14.5 0 0
execute if score @s vibe_lab matches 7 run teleport @s 0.5 65 -10.5 180 0
execute if score @s vibe_lab matches 8 run teleport @s 0.5 65 14.5 0 0
execute if score @s vibe_lab matches 9 run function vibe_practice:reset_menu
execute if score @s vibe_lab matches 13 run function vibe_practice:reset_bots
execute if score @s vibe_lab matches 14 run function vibe_practice:builder
execute if score @s vibe_lab matches 15 run function vibe_practice:beds
execute if score @s vibe_lab matches 16 run function vibe_practice:esp
execute if score @s vibe_lab matches 17 run function vibe_practice:movement
execute if score @s vibe_lab matches 18 run function vibe_practice:supplies
execute if score @s vibe_lab matches 13..18 run tellraw @s {text:"Practice station restored.",color:"green"}
scoreboard players set @s vibe_lab 0
