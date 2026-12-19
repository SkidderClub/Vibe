# LiquidBounce CubeCraft and Creative flight ports

Copyright (c) 2015–2026 CCBlueX and contributors. Licensed under GPL-3.0-or-later.
The complete license is included in [GPL-3.0.txt](GPL-3.0.txt).

The upstream revision is `9ccc025e4c2c152788641ed8c4dfa037340c42f4`.

- [DisablerCubeCraft20260613.kt](https://github.com/CCBlueX/LiquidBounce/blob/9ccc025e4c2c152788641ed8c4dfa037340c42f4/src/main/kotlin/net/ccbluex/liquidbounce/features/module/modules/exploit/disabler/disablers/DisablerCubeCraft20260613.kt)
- [DisablerCubeCraft20260618GuiMove.kt](https://github.com/CCBlueX/LiquidBounce/blob/9ccc025e4c2c152788641ed8c4dfa037340c42f4/src/main/kotlin/net/ccbluex/liquidbounce/features/module/modules/exploit/disabler/disablers/DisablerCubeCraft20260618GuiMove.kt)
- [FlyGeneric.kt](https://github.com/CCBlueX/LiquidBounce/blob/9ccc025e4c2c152788641ed8c4dfa037340c42f4/src/main/kotlin/net/ccbluex/liquidbounce/features/module/modules/movement/fly/modes/FlyGeneric.kt)

The Java adaptations are `dev.vibe.fabric.module.Disabler` and the Creative mode of
`dev.vibe.fabric.module.FlyModule`. They retain CubeCraft's age-dependent incoming
packet delays, correction flush, GUI input filtering and pre-click movement packet.
Creative mode retains flight speed, sprint speed, velocity limit and the periodic
vanilla flight-check adjustment. Native double-jump flight activation replaces
upstream's automatic ForceFlight behavior.
