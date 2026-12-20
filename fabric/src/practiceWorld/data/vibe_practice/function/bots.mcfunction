execute unless entity @a[name=VibeDuel] run player VibeDuel spawn at -33.5 65 -26.5 facing 0 0 in minecraft:overworld in survival
execute unless entity @a[name=VibeGuard] run player VibeGuard spawn at -27.5 65 -26.5 facing 0 0 in minecraft:overworld in survival
execute unless entity @a[name=VibeRunner] run player VibeRunner spawn at -36.5 65 -39.5 facing -90 0 in minecraft:overworld in survival
execute unless entity @a[name=VibeScout] run player VibeScout spawn at 25.5 65 37.5 facing 180 0 in minecraft:overworld in survival
schedule function vibe_practice:wait_for_bots 10t replace
