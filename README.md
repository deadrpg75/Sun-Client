# Sun Client — Minecraft 1.8.9 for macOS on Apple Silicon

*The Sun always comes before the moon.* (Formerly Vortex Client; renamed in 0.4.)

There are two parts:

| Part | What it is |
|---|---|
| `mod/` | A Forge 1.8.9 + Mixin mod: HUD elements, PvP quality-of-life mods, FPS tweaks, and a Right Shift HUD editor. |
| `launcher/` | A zero-dependency Java launcher. It downloads 1.8.9, Forge and the assets, uses **offline accounts**, and runs the game on native arm64 Java. |

Offline accounts work in singleplayer, on LAN, and on servers running in `online-mode=false`. Premium servers like Hypixel reject them. Microsoft login is on the roadmap.

---

## 1. One-time setup (macOS 27, Apple Silicon)

```bash
# Java 17 runs Gradle, Java 8 runs the game (Forge 1.8.9 only works on Java 8)
brew install --cask zulu@17 zulu@8
```

`zulu@8` is the arm64 build. Check it with:
```bash
/usr/libexec/java_home -v 1.8 -a arm64
```

### arm64 LWJGL natives (required for native ARM)
Minecraft 1.8.9 uses LWJGL 2. Mojang only publishes Intel (`x86_64`) macOS natives for it. To run natively you need arm64 builds of:

- `liblwjgl.dylib` (required)
- `openal.dylib` (sound)

Put them (loose files, or a natives `.jar`) in:
```
~/Library/Application Support/SunClient/natives-arm64/
```
You can build them from the LWJGL 2 source (github.com/LWJGL/lwjgl) or copy them from a launcher that already runs 1.8.9 natively on Apple Silicon. The launcher reads the Mach-O header and tells you if the architecture is wrong.

**Fallback:** pick an Intel (x86_64) Java 8 in the launcher and it uses Mojang's stock natives under Rosetta. macOS 27 is the last release with full Rosetta, so treat this as temporary.

## 2. Build

```bash
cd vortex-client
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
./gradlew :launcher:jar
```
This builds the mod **and packs it inside the launcher**, so `:mod:installMod` is no longer needed. The launcher copies the right mod version into `mods/` every time you press Play.

## 3. Run

**As a Mac app (recommended):**
```bash
./gradlew :launcher:app
```
This builds `Sun Client.app` (with its own Java 17 runtime) and installs it straight into Applications, replacing the old one (an old `Vortex Client.app` goes to the Trash). No second copy is left in the project, so you only ever see one Sun Client. The game itself still runs on the Java 8 chosen in the launcher's Settings.

**From the jar:**
```bash
$(/usr/libexec/java_home -v 17)/bin/java -jar launcher/build/libs/sun-client-launcher-0.4.0.jar
```
Add `--nogui` to skip the window.

---

## Launcher
- **Home:** offline username, big Play button. The launcher hides while you play, and if the game crashes it comes back on the Console page.
- **Mods:**
  - **Install OptiFine** (on Home and each instance): opens OptiFine's official download page for 1.8.9 HD U M5, and as soon as the browser saves the jar to Downloads, the launcher puts it in the instance. If it's already in Downloads, it's installed straight away.
  - One-click install/remove of **Entity Culling** and **Phosphor** (from Modrinth). PolyPatcher is left out on purpose: it pulls in OneConfig, which takes over Right Shift.
  - "Open mods folder"
- **Settings:** memory slider, Java 8 path with auto-detect and an architecture check, hide-while-playing, and buttons to open the game and arm64-natives folders.
- **Console:** full launcher and game log, with a Copy button.

## In game
- **Title screen** (from the reference design): the VORTEX wordmark, a cherry-grove photo (four views; the ↻ button on the photo switches between them; or the lakeside photo, your own `config/vortex/title.png`, or the game panorama) with your skin as a 3D model beside it, and four tabs:
  - **LONER**: singleplayer worlds
  - **ARENA**: servers and multiplayer
  - **SETTINGS**: pick **Minecraft Settings** (the normal options, themed) or **Solar Settings**
  - **MODS**: pick **Forge Mods** (every installed mod with details and its config screen) or **Solar Mods**
- **Solar Settings:** theme (Auto, Sunrise, Sunset; Auto follows macOS light / dark), title photo, show/turn your skin, skin source (Online lookup of your name, a custom `config/vortex/skin.png`, or the default), click sound (Classic, Soft, Pop, Chime, Off) and volume, title music, sharp text.
- **Solar Mods** (also **Right Shift**): the Max FPS / Balanced / Max quality presets at the top, category tabs and search; click a card to switch a mod on or off, click **≡** (or right-click) for its settings. **Solar HUD** opens the editor. Every mod and setting shows its FPS or quality impact in green / yellow / red.
- **Solar HUD (HUD editor):** drag elements to move them (they snap to edges, the centre and each other; hold Ctrl or turn Snapping off for free placement), drag the corner handle to resize, click **≡** for that element's settings. The toolbar has Elements (turn HUD items on/off), Snapping, Reset all, Solar Mods and Done. Delete hides the selected element, R resets it.
- **HUD editor:** every corner of a selected element has a resize handle, so elements at screen edges can be resized too.
- **Every other menu** (world list, create world, servers, options, other mods' config screens) uses the same theme. The pause menu gets a **Solar Mods** button (and Afterglow recording buttons when that mod is on).
- **Fullscreen on macOS** (F11 or Video Settings) uses the system's fullscreen, like the green window button. LWJGL's own fullscreen froze on current macOS.
- **Native Apple Silicon** (launcher Settings, on by default): the game runs natively with an arm64 Java 8 and an arm64 LWJGL built from source (`tools/lwjgl-arm64`), instead of through Rosetta. About 1.5–2.7× the FPS. Needs an arm64 Java 8 such as Azul Zulu 8 for macOS ARM.
- **Retina resolution** (Solar Settings): Off, **Menus only** (default and recommended: sharp menus, the game at 1x, same FPS as Off) or Full (the game at full pixel count, costs FPS). Turning it on or off needs a restart.
- **Cherry photos** are rendered by `tools/panorama/CherryPanorama.java` from a seed with the game's block textures. Run it with the 1.8.9 client jar to make new ones.
- **HUD elements:** FPS, CPS, Keystrokes, Armor, Potion Effects, Ping, Coordinates, Clock, Toggle Sprint status.
- **Mods:** Toggle Sprint (+ optional toggle sneak), Zoom (hold C, scroll to adjust), Fullbright.
- **Crosshair:** styles (cross, cross + dot, dot, circle, T, X, square) with length, gap, thickness, colour, outline and vanilla-style invert, or your own pixel-art crosshair from the **builder** (8×8, 16×16, 32×32 or 64×64 grid, mirror drawing, presets, live in-game preview).
- **Music:** now playing from Spotify or Apple Music: album art, song, artist, album, progress with time left. Open chat or the pause menu to click previous / play-pause / next or drag the bar to seek. Optional keys under Controls. The first time, macOS asks to let the game control the app (System Settings → Privacy & Security → Automation).
- **More mods:** Block Outline, No Hurt Cam, Low Fire, Time Changer, Clear Weather, Chat Timestamps, and HUDs for Combo, Reach, Direction, Speed, Memory, Server, Day and Pack.
- **Solar Font** (Solar Mods, off by default): the sharp font for Minecraft's menus and/or the HUD, with opacity and colour. When it's off, text uses your resource pack's font.
- **New in 0.4 (Solar Mods):** Afterglow (record clips with F9, or save the last 30 s with F10, as .mp4 in the instance's `recordings` folder; no sound yet), Sunburn (hit colour), Focal Point (crosshair changes on a target in range), Halo (hitboxes per entity kind), Gravity (item physics), Sundial (hotbar sorter, only when you press Sort with your inventory open). Renamed: Solar Flare (FPS Boost), Golden Hour (Time Changer), Daylight (Fullbright), Clear Skies, Telescope (Zoom), Highlight (Block Outline).
- **Launcher:** the "Horizon" look in Sunrise, Sunset or Auto (Settings → Theme). On first start it creates a recommended **Max FPS** instance (OptiFine, Entity Culling, Phosphor and tuned settings). Settings can sync between instances (Settings → Sync settings between instances).
- **FPS Boost:**
  - Entity and tile-entity (chest, sign, skull) render distance limits
  - Background FPS cap
  - Skips per-frame `glGetError` calls
  - **Competitive video settings** button: VBOs on, VSync off, unlimited FPS, fast graphics, no clouds/AO/shadows/mipmaps, minimal particles, render distance ≤ 8

## Getting more FPS
1. In game: **Right Shift → Performance → FPS Boost → "Competitive video settings: Apply"**.
2. Launcher **Mods** page → **Install all performance mods**.
3. **OptiFine 1.8.9 HD U M5:** OptiFine can't be redistributed, so download it yourself from optifine.net and drop the jar into the mods folder (the Mods page has a button). It binds Zoom to C as well, so rebind one of them in Controls.
4. Keep memory at **2–4 GB**.
5. Play in fullscreen (F11).

## Project layout
```
mod/src/main/java/com/vortexclient/
  VortexClient.java          @Mod entry, keybinds
  ClientEvents.java          HUD render, CPS, Right Shift, title-screen swap, zoom
  module/                    Module, HudModule, TextHud, Category, ModuleManager
  module/setting/            Bool / Number / Color / Mode / Action settings (auto-saved)
  module/hud/                FPS, CPS, Keystrokes, Armor, Potions, Ping, Coords, Clock
  module/mods/               ToggleSprint, Zoom, Fullbright, Performance (FPS Boost)
  mixin/                     Minecraft (FPS cap, glGetError), RenderManager + TileEntity culling
  gui/                       ModMenuScreen, HudEditorScreen, VortexMainMenu, FlatButton, RenderUtil
  config/Config              config/vortex.json
launcher/src/main/java/com/vortexclient/launcher/
  LauncherWindow, Ui         custom-painted launcher UI
  Addons                     bundled mod, OptiFine detection, Modrinth installs
  Installer, GameLauncher    downloads, natives, offline launch
  Platform, Http, Json       Java detection, Mach-O check, downloads, JSON
```

## Roadmap
- Microsoft (premium) login
- More mods: hit colour, block overlay, item physics, scoreboard and chat tweaks, nick hider
- Deeper FPS work: font-render caching, batched entity rendering
- Package as a `.app` with a bundled Java 8 arm64 runtime and natives

Freelook, reach displays and similar features are banned on many servers. They're left out on purpose.
