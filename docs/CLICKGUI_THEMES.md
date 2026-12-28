# ClickGUI themes

In Vibe 26.4, Futuristic, NeverLose, Xanax, PacketV3, SuizideX, Wurst, Diablo, Fan and Codex come from the **ClickGUI-Extension**. Without it, Vibe opens another theme and keeps your choice for later.

Choose **PacketV3**, **Novoline**, or **SuizideX** in ClickGUI → Theme. Existing themes and module settings are retained.

- **PacketV3:** rounded charcoal category panels, centered labels, and continuous cyan-to-blue enabled rows. Packet Color Mode offers Fade, Static and Rainbow. Packet Color, Packet Fade Color and Packet Fade Speed customize the highlights; color pickers include opacity and hexadecimal input.
- **Novoline:** compact dark panels, category icons, crisp purple enabled text, soft panel shadows and an optional accent glow, plus a purple bottom rail. Novoline Color changes the accent.
- **SuizideX:** content-sized light/mint panels, smooth rounded red-to-pink highlights and soft panel glows. Settings expand inside the panel. SuizideX Dark Mode switches the body and inactive rows to black. The two SuizideX colors control its gradient.

Left-click a module to toggle it, right-click to expand its settings, and middle-click to bind a key. Middle-click a setting or one choice of a mode to give it a key of its own; Escape removes it. This works in every theme, and `.bind <module> [setting] [choice] <key|none>` does the same. Right-click a category header to collapse it; drag its header to move it. Each panel has its own scrolling and draggable scrollbar. The mouse wheel scrolls the panel even over a slider; sliders change only through clicking or dragging. PacketV3 and Novoline mode choices expand inline, using their theme colors. SuizideX modes open a selection menu. Multi-selects expand inline, and colors open an HSV/opacity/hex picker. Escape dismisses a picker before closing the GUI.

**Windows 8** fills the screen with one row of tile groups, one group per category. The mouse wheel, dragging an empty spot or the bar at the bottom moves it sideways. Left-click a tile to toggle the module, right-click for its settings and middle-click to bind a key. The settings slide in on the right; the arrow, Escape or a click on an empty spot closes them. Typing starts the search. "Start Screen Color" changes the background, and "Live Tiles" stops the wide tiles from flipping. The same look is a style under Main Menu → Themes and a theme in the HUD Editor. A changed HUD accent recolours the tiles, and their text stays white.

**Wii** shows the modules as channels, one or more pages per category. The mouse wheel, the blue arrows, Page Up and Page Down or dragging an empty spot turn the page, and the names at the top jump to a category. The mouse buttons, the settings on the right and typing to search work as in Windows 8. The round buttons in the silver bar open the HUD Editor, the tools and the theme list. The same look is a style under Main Menu → Themes and a theme in the HUD Editor.

Long module names, setting labels, and values scroll inside their own clipped text areas, with a pause at either end. Panel footers reserve space for rounded corners, including while content scrolls and when headers are collapsed.

Every theme uses Vibe's categories in their normal order: Combat, Visual, Movement, World, Meme, Client and Scripts. On smaller screens a category strip appears at the bottom to reach panels outside the viewport. Shift+wheel also pans horizontally. Panels keep their positions when the GUI is reopened during the client session.

These controls use Vibe's existing settings and config system: edits are restored through session recovery; named config files change only when explicitly saved.

Verification: `gradlew.bat test verifyDropdownThemes verifyServerMenuRendering -PvibePublicBuild`. Native screenshots are written to `build/client-changes-check/packetv3-*.png`, `novoline-*.png`, and `suizidex-*.png`.
