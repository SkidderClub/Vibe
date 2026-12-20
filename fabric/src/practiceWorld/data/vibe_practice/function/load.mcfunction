gamerule spawn_mobs false
gamerule spawn_monsters false
gamerule keep_inventory true
gamerule immediate_respawn true
gamerule advance_time false
gamerule advance_weather false
gamerule send_command_feedback false
gamerule show_advancement_messages false
time set 1000
weather clear
setworldspawn 0 65 0 180 0
gamerule respawn_radius 0
scoreboard objectives add vibe_lab trigger
execute in minecraft:overworld run forceload add -48 -48 47 47
schedule function vibe_practice:prepare 20t replace
