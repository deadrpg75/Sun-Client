# Sun Client — Minecraft 1.8.9 for macOS on Apple Silicon

*The Sun always comes before the moon.* (Formerly Sun Client; renamed in 0.4.)

> **Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.**

[Download](https://github.com/deadrpg75/Sun-Client/releases/latest) · [Privacy policy](docs/PRIVACY.md) · [Code signing policy](docs/CODE_SIGNING.md)

There are two parts:

| Part | What it is |
|---|---|
| `mod/` | A Forge 1.8.9 + Mixin mod: HUD elements, PvP quality-of-life mods, FPS tweaks, and a Right Shift HUD editor. |
| `launcher/` | A zero-dependency Java launcher. It downloads 1.8.9, Forge and the assets, signs you in with **Microsoft**, and runs the game on native arm64 Java. |

Playing will need a Microsoft account that owns Minecraft: Java Edition (Settings → Account → Sign in with Microsoft). Until Mojang approves the sign-in, offline names work.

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
cd sun-client
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
./gradlew :launcher:jar
```
This builds the mod **and packs it inside the launcher**, so `:mod:installMod` is no longer needed. The launcher copies the right mod version into `mods/` every time you press Play.

## 3. Run

**As a Mac app (recommended):**
```bash
./gradlew :launcher:app
```
This builds `Sun Client.app` (with its own Java 17 runtime) and installs it straight into Applications, replacing the old one (an old `Sun Client.app` goes to the Trash). No second copy is left in the project, so you only ever see one Sun Client. The game itself still runs on the Java 8 chosen in the launcher's Settings.

**From the jar:**
```bash
$(/usr/libexec/java_home -v 17)/bin/java -jar launcher/build/libs/sun-client-launcher-0.4.0.jar
```
Add `--nogui` to skip the window.

---

## Launcher
- **Home:** just a photo, a greeting and a big **PLAY** pill, with your instance under it (click to switch or make one). **F** (or the eye, top right) hides everything except PLAY; F or Esc brings it back.
- **Sidebar:** numbered pages (Home, Instances, Browse, Settings, Console) on a warm gradient, with your profile at the bottom.
- **Sunrise | Sunset switch:** bottom right on every page. The new theme spreads out in a circle from the switch. Settings → Theme picks Auto (follows macOS live), Always Sunrise or Always Sunset, and can hide the switch.
- **Guided tour:** on first start a little guide (a Minecraft skin) walks to each feature, points at it and lets you try it: switch instance, flip the theme, focus mode, make an instance, presets, memory, username, theme mode, Browse. Settings → Take the tour runs it again.
- **New instance:** pick a **Solar preset** (Max FPS, Bedwars, Duels, Cinematic, Clean, each with Solar mods already set up and its own settings), a **Modrinth** or **CurseForge modpack**, or an empty instance; then name and memory.
- **Instances:** cards for every instance. Each instance page has tabs for Mods, Resource Packs, Shaders, Maps and Data Packs, with a Modrinth | CurseForge switch for "Add from".
  - **Install OptiFine**: opens OptiFine's official download page for 1.8.9 HD U M5, and as soon as the browser saves the jar to Downloads, the launcher puts it in the instance.
  - Shaders go to `shaderpacks/` (they need OptiFine). Maps come from CurseForge (Modrinth has none) and are unpacked into `saves/`. Data packs only exist from Minecraft 1.13, so that tab explains why it is empty.
- **Browse:** mods, modpacks, resource packs, shaders, maps and data packs from Modrinth or CurseForge (API key in Settings), filtered to 1.8.9.
- **Settings:** theme, username, CurseForge key, Java 8 with auto-detect, memory, native Apple Silicon, settings sync, minimise while playing.
- **Console:** full launcher and game log, with a Copy button.

## Nothing runs in the background
- Closing the launcher quits it completely, also while you play; the game goes on by itself. While you play, an open launcher is minimised in the Dock or taskbar, never hidden (Settings, Minimise while playing).
- Sun Client installs no service and no login or startup item. It only runs when you open it.
- Some features use a small helper program while they are on: reading the current song, keeping the display awake, file pickers. They end together with the launcher or the game (`net/src/com/sunclient/net/NoLeftovers.java`).
- If closing ever hangs, the launcher ends itself after 10 seconds and the game after 60.
- The one exception is an update: a short script waits for the launcher to close, swaps the app, opens the new version and ends.
- Check it yourself: close everything and look in Activity Monitor (macOS) or Task Manager (Windows).

## In game
- **Lobby:** you stand in a little 3D world in front of the Cherry Grove scene of your theme, with your party beside you and blossoms falling. Tabs: Horizon (play), Solarium (skin, poses like sitting on a log or sleeping in a bed, spawn-in styles, capes, emotes), Solstice Pass, Sunmarket, Constellations (friends) and Solar Settings.
- **Party up (prototype):** the + next to you adds a friend by Sun code or Minecraft name (up to 4 players); promote others to leader. Sun codes also let friends see each other's Sun Client skin and cape in game.
- **Emote wheel:** hold **B**, point at Wave, Clap, Bow, Cheer or Groove and let go (or press 1-5). From first person the camera glides out and round to your front (third-person views stay as they are); move the mouse to watch from any side. Moving stops it. Only you see it.
- **Your skin in game:** offline accounts normally show as Steve; Sun Client shows your skin on your own player. Launcher Settings → Skin from picks whose skin to wear.
- **Title screen** (from the reference design): the SUN wordmark, a cherry-grove photo (four views; the ↻ button on the photo switches between them; or the lakeside photo, your own `config/sun/title.png`, or the game panorama) with your skin as a 3D model beside it, and four tabs:
  - **LONER**: singleplayer worlds
  - **ARENA**: servers and multiplayer
  - **SETTINGS**: pick **Minecraft Settings** (the normal options, themed) or **Solar Settings**
  - **MODS**: pick **Forge Mods** (every installed mod with details and its config screen) or **Solar Mods**
- **Solar Settings:** theme (Auto, Sunrise, Sunset; Auto follows macOS light / dark), title photo, show/turn your skin, skin source (Online lookup of your name, a custom `config/sun/skin.png`, or the default), click sound (Classic, Soft, Pop, Chime, Off) and volume, title music, sharp text.
- **Solar Mods** (also **Right Shift**): the Max FPS / Balanced / Max quality presets at the top, category tabs and search; click a card to switch a mod on or off, click **≡** (or right-click) for its settings. **Solar HUD** opens the editor. Every mod and setting shows its FPS or quality impact in green / yellow / red.
- **Solar HUD (HUD editor):** drag elements to move them (they snap to edges, the centre and each other; hold Ctrl or turn Snapping off for free placement), drag the corner handle to resize, click **≡** for that element's settings. The toolbar has Elements (turn HUD items on/off), Snapping, Reset all, Solar Mods and Done. Delete hides the selected element, R resets it.
- **HUD editor:** every corner of a selected element has a resize handle, so elements at screen edges can be resized too.
- **Every other menu** (world list, create world, servers, options, other mods' config screens) uses the same theme. The pause menu gets a **Solar Mods** button (and Afterglow recording buttons when that mod is on).
- **Fullscreen on macOS** (F11 or Video Settings) uses the system's fullscreen, like the green window button. LWJGL's own fullscreen froze on current macOS.
- **Native Apple Silicon** (launcher Settings, on by default): the game runs natively with an arm64 Java 8 and an arm64 LWJGL built from source (`tools/lwjgl-arm64`), instead of through Rosetta. About 1.5–2.7× the FPS. Needs an arm64 Java 8 such as Azul Zulu 8 for macOS ARM.
- **Retina resolution** (Solar Settings): Off, **Menus only** (default and recommended: sharp menus, HUD and lyrics, the world at 1x; costs FPS, most on 1.21.11 and newer) or Full (the game at full pixel count, costs FPS). Turning it on or off needs a restart.
- **Cherry photos** are rendered by `tools/panorama/CherryPanorama.java` from a seed with the game's block textures. Run it with the 1.8.9 client jar to make new ones.
- **HUD elements:** FPS, CPS, Keystrokes, Armor, Potion Effects, Ping, Coordinates, Clock, Toggle Sprint status.
- **Mods:** Toggle Sprint (+ optional toggle sneak), Zoom (hold C, scroll to adjust), Fullbright.
- **Crosshair:** styles (cross, cross + dot, dot, circle, T, X, square) with length, gap, thickness, colour, outline and vanilla-style invert, or your own pixel-art crosshair from the **builder** (8×8, 16×16, 32×32 or 64×64 grid, mirror drawing, presets, live in-game preview).
- **Music:** now playing from Spotify or Apple Music: album art, song, artist, album, progress with time left. Open chat or the pause menu to click previous / play-pause / next or drag the bar to seek. Optional keys under Controls. The first time, macOS asks to let the game control the app (System Settings → Privacy & Security → Automation).
- **Skybeat, Move to the beat:** off until you turn it on. Measures how strong the bass of your music is (macOS: only the sound of Spotify or Apple Music, after macOS asked you; Windows: what the PC plays, without the game). Never the microphone. The sound is not recorded, saved or sent, and listening stops when the option or the music is off.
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
mod/src/main/java/com/sunclient/
  SunClient.java          @Mod entry, keybinds
  ClientEvents.java          HUD render, CPS, Right Shift, title-screen swap, zoom
  module/                    Module, HudModule, TextHud, Category, ModuleManager
  module/setting/            Bool / Number / Color / Mode / Action settings (auto-saved)
  module/hud/                FPS, CPS, Keystrokes, Armor, Potions, Ping, Coords, Clock
  module/mods/               ToggleSprint, Zoom, Fullbright, Performance (FPS Boost)
  mixin/                     Minecraft (FPS cap, glGetError), RenderManager + TileEntity culling
  gui/                       ModMenuScreen, HudEditorScreen, SunMainMenu, FlatButton, RenderUtil
  config/Config              config/sun.json
launcher/src/main/java/com/sunclient/launcher/
  LauncherWindow, Ui         custom-painted launcher UI (Anim: 60 fps animation clock)
  HomePage, SidebarPanel     minimal home with focus mode, gradient sidebar
  ThemePill, Segmented       Sunrise | Sunset switch, sliding segmented switch
  Tour, Sprite               guided tour with the walking skin guide
  NewInstanceDialog, SolarPresets   new-instance flow and Solar presets
  Addons                     bundled mod, OptiFine detection, Modrinth installs
  Installer, GameLauncher    downloads, natives, launch
  Platform, Http, Json       Java detection, Mach-O check, downloads, JSON
```

## Roadmap
- Microsoft login: waiting for Mojang to approve the app ID; then SunNet (friends, parties) moves from Google to Microsoft
- More mods: hit colour, block overlay, item physics, scoreboard and chat tweaks, nick hider
- Deeper FPS work: font-render caching, batched entity rendering
- Package as a `.app` with a bundled Java 8 arm64 runtime and natives

## Playing on servers
Sun Client has no features that give an unfair advantage: freelook, reach displays and similar features are banned on many servers, so they're left out on purpose. Every server still sets its own rules, and some ban mods that are allowed elsewhere (for example hitboxes or certain HUDs). Check the rules of the server you play on and turn off anything it doesn't allow. You're responsible for following them.

---

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft. Minecraft is a trademark of Mojang AB.
