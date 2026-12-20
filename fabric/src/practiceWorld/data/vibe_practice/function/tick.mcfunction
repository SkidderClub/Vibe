execute as @a[name=!VibeDuel,name=!VibeGuard,name=!VibeRunner,name=!VibeScout,tag=!vibe_lab_seen] run function vibe_practice:welcome
scoreboard players enable @a[name=!VibeDuel,name=!VibeGuard,name=!VibeRunner,name=!VibeScout] vibe_lab
execute as @a[scores={vibe_lab=1..}] at @s in minecraft:overworld run function vibe_practice:select
execute if entity @a[name=VibeRunner,x=-23,y=64,z=-41,dx=5,dy=3,dz=2] run player VibeRunner look west
execute if entity @a[name=VibeRunner,x=-43,y=64,z=-41,dx=6,dy=3,dz=2] run player VibeRunner look east
