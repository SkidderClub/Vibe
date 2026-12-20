execute in minecraft:overworld unless loaded -47 65 -47 run return run schedule function vibe_practice:prepare 10t replace
execute in minecraft:overworld unless loaded 47 65 -47 run return run schedule function vibe_practice:prepare 10t replace
execute in minecraft:overworld unless loaded -47 65 47 run return run schedule function vibe_practice:prepare 10t replace
execute in minecraft:overworld unless loaded 47 65 47 run return run schedule function vibe_practice:prepare 10t replace
execute in minecraft:overworld unless data storage vibe_practice:world version run function vibe_practice:build_map
execute in minecraft:overworld run function vibe_practice:bots
say Vibe practice stations ready.
