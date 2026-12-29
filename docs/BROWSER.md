# Browser

The **Browser** module in **Meme** opens a web browser inside Minecraft. It comes with the Browser-Extension, which is switched on in the launcher.

Vibe Browser is Firefox ESR, running without its own window. The first time you open it, press **Download Firefox**: it loads about 100 MB from Mozilla, checks the file against Mozilla's checksum and unpacks it to `vibe/extensions/browser/`. A Firefox you installed yourself is not used or changed. New versions are installed when Minecraft starts the browser again. uBlock Origin is installed from Mozilla's add-on site.

## Use it

| Action | How |
| --- | --- |
| Open a page or search | Type in the address bar (`Ctrl+L`) and press Enter |
| Tabs | `+` or `Ctrl+T` for a new one, `Ctrl+Tab` to switch, middle click or `Ctrl+W` to close |
| Back, forward, reload | The buttons, `Alt+Left`, `Alt+Right`, the side buttons of the mouse, `Ctrl+R` or `F5` |
| Links in chat | Click the link, then **Open in Vibe Browser** |
| uBlock Origin | The shield. It opens uBlock Origin's own panel for the page |
| Leave | `Esc`. It leaves the full screen of a page first |

Logins, cookies, tabs and history are saved in `vibe/extensions/browser/profile` and are there after a restart. **They stay on your computer. Anyone with this folder can use your logins, so do not share it.**

## Videos in the HUD

Close the browser while a video or livestream plays, and the **Browser** HUD element shows it. Move and resize it in the HUD Editor. **Browser Content** switches between the video alone and the whole page. The monitor button in the browser hides the element.

| Setting | Effect |
| --- | --- |
| Home Page | The page for the first start, new tabs and the house button |
| Search Engine | Google, DuckDuckGo or Bing |
| Frame Rate | How often the picture is updated. Lower values need less of your processor |
| Open Links In New Tab | Off replaces the open tab |
| Play In Background | Off pauses the video when you close the browser and the HUD element is hidden |
| Play Or Pause Key, Mute Key, Show HUD Key | Keys to use while you play |

## Limits

- Netflix and other sites with copy protection use Widevine, which Firefox downloads itself. Such a site decides which quality it allows, and it can refuse to play.
- Uploading files, notifications and Firefox's own menus are not available.
- Without the launcher, put `Vibe-Browser-Fabric-26.4-<version>.jar` in `vibe/extensions-jar/`.

`gradlew runClientGameTest -PbrowserSmoke` downloads Firefox and tests the browser with local pages. `-PbrowserOnline` also opens real sites. Behind a proxy with its own certificate, add `-PbrowserCertificate=<file>`.
