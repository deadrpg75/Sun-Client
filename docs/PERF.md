# Sun Client 1.8.9 performance notes

Everything here was measured on the owner's MacBook Air M4 (10 cores, 16 GB, macOS 27, Apple GL 2.1 on Metal),
arm64 Zulu 8u514, in a **hidden** game window (`SUN_HIDDEN_WINDOW=1`, no Dock icon, never takes focus) at 854x480,
render distance 8, fast graphics, VBOs on, FBO off, vsync off, unlimited FPS. The Mac was in use at the same time,
so single runs swing a lot; every number below is the **median of 3 rounds** inside one game run unless it says
otherwise, and changes were only kept if they won on repeated runs.

## How to measure

```bash
# from a test home (a separate user.home with its own data folder); bench.txt lands in the instance folder
SUN_HIDDEN_WINDOW=1 JAVA_TOOL_OPTIONS="-Dapple.awt.UIElement=true -Duser.home=<fake home> -Dsun.devOffline=true \
  -Dsun.update.off=true -Dsun.noAutomation=true -Dsun.bench=true -Dsun.bench.rounds=3" \
  java -jar sun-client-launcher.jar --nogui --instance <id>
```

Bench options (all `-D`):

| flag | what it does |
|---|---|
| `sun.bench=true` | superflat creative world, 12 s warm-up, then forward / ground / sky |
| `sun.bench.rounds=N` | repeat the views N times; bench.txt ends with the per-column median of the rounds |
| `sun.bench.scene=true` | houses, trees, water, 8 armoured mobs in front |
| `sun.bench.crowd=true` | 30 armoured, enchanted, name-tagged zombies in three rings (view "crowd") |
| `sun.bench.players=true` | 30 client-side **players** (skins, name tags, enchanted diamond armour + sword, swinging every 250 ms), so Sun Client's own per-player work (cosmetics layers, name-tag icons) is included (view "players") |
| `sun.bench.viewMs` / `crowdMs` / `settleMs` | time per view (11 s / 30 s) and settle time before frames count (2.5 s) |
| `sun.bench.ab=id,id` | A/B inside one run: rounds alternate between the Solar mods as configured (A) and these module ids switched off (B), 6 rounds by default, a median per side. Both sides see the same machine load, which separate runs on a Mac in use do not |
| `sun.bench.dump=true` | also writes every frame time (and its kind) to `bench-frames-<view>-<round>.tsv` |

Per view the bench reports: **average FPS** (frames / seconds), **1% and 0.1% lows** (the FPS of the mean of the
slowest 1% / 0.1% of frames, the usual frame-time-tool definition), frame-time **p50 / p95 / p99 / p99.9 / max**,
**GC** collections, total GC time and the longest single collection (from the GC MXBeans and their notifications),
the **client thread's allocation rate** (HotSpot thread allocation counter) and heap used / committed. The header
line has the hardware (OS, CPU, threads, RAM, Java, GC, GL vendor / renderer / version, refresh rate, profile) and
the loader.

Launcher test hooks used for this work: `-Dsun.jvmArgs="…"` (extra JVM flags for the game only, e.g. JFR),
`-Dsun.gc=g1|parallel|cms`, `-Dsun.heap=<MB>`; `java -jar sun-client-launcher.jar --hardware` prints what the
hardware detection sees and picks.

## Forge vs Legacy Fabric (bare, same settings)

Both instances have only Sun Client (Solar Flare on, every other Solar mod off), identical options.txt (render
distance 8, fast, VBO on, FBO off) and the same seed; 3 rounds each, 2026-12-13 while the Mac was in light use.

| loader | view | avg FPS | 1% low | 0.1% low | p50 ms | p99 ms | p99.9 ms | max ms | GCs / 11 s | GC ms | longest GC | alloc MB/s | heap used / committed MB |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Legacy Fabric | forward | **1009** | 110 | 64 | 0.55 | 6.28 | 8.01 | 23.6 | 2 | 9 | 5 | 16 | 254 / 1024 |
| Forge | forward | 622 | 129 | 86 | 0.89 | 7.24 | 8.37 | 15.9 | 3 | 7 | 3 | 18 | 397 / 1136 |
| Legacy Fabric | ground | 1694 | 167 | 125 | 0.33 | 5.44 | 7.18 | 10.3 | 2 | 6 | 3 | 23 | 253 / 1024 |
| Forge | ground | 1631 | 133 | 100 | 0.33 | 6.15 | 8.87 | 15.2 | 3 | 6 | 3 | 26 | 394 / 1136 |
| Legacy Fabric | sky | 1525 | 166 | 107 | 0.35 | 5.20 | 6.61 | 25.5 | 2 | 6 | 3 | 21 | 254 / 1024 |
| Forge | sky | 1639 | 171 | 109 | 0.36 | 4.77 | 7.00 | 11.9 | 3 | 6 | 2 | 27 | 396 / 1136 |
| Legacy Fabric | zombie crowd | 1280 | 169 | 116 | 0.52 | 5.02 | 6.66 | 20.4 | 2 | 9 | 5 | 20 | 234 / 1024 |
| Forge | zombie crowd | 1455 | 145 | 111 | 0.52 | 5.93 | 7.99 | 10.8 | 3 | 7 | 2 | 25 | 416 / 1200 |
| Legacy Fabric | player crowd | 1039 | 143 | 104 | 0.52 | 6.16 | 8.57 | 18.1 | 2 | 10 | 6 | 20 | 229 / 1024 |
| Forge | player crowd | 1090 | 131 | 104 | 0.67 | 6.61 | 8.76 | 11.1 | 4 | 13 | 4 | 27 | 378 / 1152 |

- Looking **forward** (terrain to the horizon, the view you play in) Legacy Fabric is ~60% faster (1009 vs 622),
  the same direction as the earlier bare-loader bench (1319 vs 940). Ground and sky are equal within noise.
- With crowds the two are within run-to-run noise (±15% on this machine).
- Legacy Fabric uses ~40% less heap (230-250 MB vs 380-420 MB) and allocates a little less.
- On both loaders the **lows are far below the average**: half of all frames take ~0.5 ms, but p99 is 5-7 ms. The
  1% low (110-170 FPS) is set by a few periodic slow frames, not by the average. That is what the profile below
  went after.

## Profile: crowded PvP on Legacy Fabric

Setup: Legacy Fabric, the default Max FPS Solar config (30 mods on: HUDs, hitboxes, waypoints, crosshair…), the
**player crowd** (30 armoured players with name tags, swinging). Tools: JFR (JDK 8u514 backport, 1 ms execution
sampling, `-XX:+DebugNonSafepoints`) plus Bench's own split of frame times by what happened in the frame.

**Frames by kind** (one round; "tick" = a 20 Hz client tick ran in that frame, "hud" = the cached HUD was redrawn):

| frame kind | share of frames | average ms |
|---|---|---|
| plain | 94.0% | 0.72 |
| tick | 1.4% | **3.66** |
| hud (60 Hz HUD cache refresh) | 4.4% | 1.77 |
| tick + hud | 0.2% | 4.43 |

So the client tick costs ~3 ms with 30 players around, and the ~1.5% of frames that carry one are exactly the 1%
low. HUD refreshes add ~0.4-1 ms to 4% of frames.

**JFR, client thread, Java samples** (MCP names):

- `Minecraft.runTick` 13.6% of samples. Half of that is `WorldClient.updateBlocks` →
  `World.setActivePlayerChunksAndCheckLight`: vanilla adds a 17x17 square of `ChunkCoordIntPair`s around **every
  player** to a HashSet every tick (31 players x 289 = ~9,000 inserts, with `HashMap$TreeNode` collisions in the
  profile). On the client that set only chooses chunks for cave mood sounds and relight checks, and the server only
  sends chunks around you. Most of the rest is `World.updateEntities` (the players themselves).
- `RenderGlobal.renderEntities` 44%: almost none of it is drawing (that is native). It is the loop over **every
  visible render chunk** doing `getChunkFromBlockCoords` + entity-list checks, although only a few dozen sections
  hold entities, plus 5% of all Java samples allocating a `CallbackInfoReturnable` in Sun Client's own entity
  culling `@Inject` on `RenderManager.shouldRender` (one per entity per frame).
- `RenderGlobal.renderBlockLayer` 30% (per-layer loops over the visible chunks; the VBO draws are native).
- Native samples: `swapBuffers` ~50%, chunk `glDrawArrays` ~33%. Nothing from Sun Client's own GL calls shows up.
- GC is not a factor: 2-3 young collections per 12 s, 3-6 ms each, 230-280 MB of heap in use.
- Caveat: JFR's inlined-frame attribution on this JDK 8 backport is not exact (it reported `ChunkProviderServer`
  under the client's `renderEntities`), so every change below was judged by Bench A/B numbers, not the profile.

## Hardware detection and profiles

The game (`util/Hardware`, on every start) logs and writes `<data folder>/hardware.properties`: OS + version, arch,
CPU model (macOS `sysctl machdep.cpu.brand_string`, Windows the processor name read from the registry, Linux
`/proc/cpuinfo`), threads, RAM, `GL_VENDOR` / `GL_RENDERER` / `GL_VERSION`, refresh rate (LWJGL desktop mode) and the
profile. The launcher (`HardwareProfile`) uses that file for the GPU once the game has run; before that it asks the
system (macOS: the chip; Windows: `Get-CimInstance Win32_VideoController` names, the dedicated one wins on laptops;
Linux: `lspci`). Everything is read-only: no registry writes, power plans, drivers or other OS settings.
`java -jar sun-client-launcher.jar --hardware` prints what it sees; launcher Settings shows it under "This computer".

| profile | how it is recognised | 1.8.9 defaults for new instances |
|---|---|---|
| `mac-apple-silicon` | macOS on arm64 (Apple GL renderer "Apple M…") | render distance 8, VBO on, FBO off, OptiFine Render Regions **off**, Fast Render on, Smooth FPS off |
| `mac-intel` | macOS on x86_64 | render distance **6**, rest as above |
| `nvidia` | GeForce / Quadro / RTX / NVIDIA | render distance 8, VBO on, FBO off, Render Regions **on**, Fast Render on, Smooth FPS off |
| `amd` | Radeon RX / Pro / Vega 56/64 (discrete) | as NVIDIA |
| `intel-arc` | Intel Arc A/B-series | as NVIDIA |
| `integrated` | Intel UHD / Iris / Meteor Lake "Arc Graphics", AMD APUs ("Radeon(TM) Graphics", Vega 3-11, 6x0M/7x0M) | render distance **6**, Render Regions on |
| `unknown` | anything else (e.g. llvmpipe) | as NVIDIA |

Heap for 1.8.9 when an instance is on "Default": the launcher's Memory setting, capped by RAM (≤ 4 GB → 1.5 GB,
≤ 8 GB → 2 GB, more → 3 GB). An instance's own memory choice always wins. GC flags: see "JVM flags: GC and heap" below.

Only the Apple Silicon row is measured (this Mac). The Windows / Linux rows follow what those drivers are known to
do with OptiFine's options (Render Regions batches terrain draws, which helps NVIDIA / AMD / Intel and hurts Apple GL
by ~65-70%); they were not benchmarked on that hardware.

## Optimisations tried and dropped

The profile pointed at two client-side costs in crowds. Both were built as Solar Flare settings, then judged with
the in-run A/B mode (rounds alternate on / off inside one game, Max FPS Solar config, 8 rounds, medians):

1. **Light crowd ticking**: build the client's active-chunk set around your own player only, instead of a 17x17
   square around each of the 30 players (same cave-sound and relight behaviour for you).
2. **Fast entity lookup**: in `RenderGlobal.renderEntities`, skip render chunks that hold no entities (a hash set
   of the sections that do, built once per frame).

| test | A (on) avg / 1% / 0.1% | B (off) avg / 1% / 0.1% |
|---|---|---|
| player crowd, both | 1234 / 141 / 101 | 1257 / 150 / 99 |
| player crowd, crowd ticking only | 1271 / 150 / 97 | 1322 / 149 / 102 |
| zombie crowd, both | 1240 / 145 / 108 | 1157 / 144 / 95 |
| forward, entity lookup only | 1229 / 141 / 115 | 1299 / 151 / 118 |
| ground, entity lookup only | 3271 / 249 / 153 | 2956 / 243 / 192 |
| sky, entity lookup only | 2411 / 209 / 124 | 2182 / 229 / 183 |
| Forge + OptiFine, player crowd, both (4 rounds) | 1529 / 153 / 98 | 1491 / 179 / 120 |

No consistent win: the averages go both ways within the ±10% noise and the lows are not better. A tick frame
costs ~2.2 ms with or without (1.5% of frames), so the 3.7 ms in the profiled run was mostly the profiler's own
overhead. Both were **removed**. Crowd ticking cut the client thread's allocation from 34 to 30 MB/s, which does
not matter at 1-2 young collections per 10 s. The same goes for replacing the entity-culling `@Inject` (one
`CallbackInfoReturnable` per entity per frame) with a `@Redirect`: it removes the allocation but showed no FPS change
worth the compatibility risk of a redirect, so the inject stays. (Both mixins loaded fine next to OptiFine on
Forge.)

What is left in crowds is the GPU / driver side: buffer swaps and chunk draw calls are ~80% of the client thread's
native time, and the 1% low comes from "plain" frames with no tick or HUD work in them (p99 5-6 ms vs p50 0.5 ms).
The levers there are the ones the Max FPS preset already pulls (render distance, VBOs, no FBO, no smooth FPS).

## JVM flags: GC and heap

Player crowd, Max FPS Solar config, 3 rounds x 15 s, one run per row:

| GC | heap (-Xmx) | avg | 1% | 0.1% | p99.9 ms | GCs / 15 s | GC ms / 15 s | longest GC | heap committed |
|---|---|---|---|---|---|---|---|---|---|
| G1 (current) | 3072 | **1302** | 139 | **112** | 8.4 | 2 | 7 | 4 ms | 1024 MB |
| Parallel | 3072 | 1085 | 126 | 92 | 9.4 | 1 | 9 | 9 ms | 1716 MB |
| CMS | 3072 | 1108 | 139 | 105 | 8.5 | 1 | 2 | 3 ms | 949 MB |
| Parallel | 2048 | 1114 | 140 | 106 | 8.5 | 2 | 10 | 6 ms | 1347 MB |
| G1 | 1536 | (see below) | | | | 3 | 12 | 5 ms | 1088 MB |
| G1 | 2048 | (see below) | | | | 2 | 8-10 | 5 ms | 1104 MB |

- Garbage collection is not what limits 1.8.9: the client thread allocates ~30 MB/s, and every collector does 1-3
  young collections per 15 s of 2-13 ms in total. None of them shows in the lows.
- **G1 stays the default** (nothing beat it; Parallel had the longest pauses and grows the heap to 1.7 GB). The
  launcher can now build Parallel or CMS flags (`-Dsun.gc=parallel|cms`, for testing), but no profile uses them.
- Heap size makes no measurable difference between 1.5 and 3 GB (GC count and pauses barely change; 230-250 MB is in
  use). So the heap default is about RAM, not speed: 1.5 GB on 4 GB machines, 2 GB up to 8 GB, 3 GB above.
- The G1 1536 / 2048 rows ran during a "slow mode" (below), so only their GC columns count. Repeats are in the
  same state, so their FPS is not reported.

## Legacy Fabric 1.8.9 performance mods (Modrinth)

Every Legacy Fabric 1.8.9 mod on Modrinth that claims a performance gain was checked (download hashes verified):

| mod | result |
|---|---|
| Phosphor (phosphor-legacy 0.1.5, lighting engine) | forward 1339 vs 1134, ground / sky equal, player crowd 1410 vs 1369 avg but 1% low 166 vs 246 (one run each, separate runs). No consistent gain in these scenes; its strength is light updates while chunks load, which the bench does not stress. Not added. |
| OptiFabric 2.3.6 + OptiFine HD U M5 | **works since the fix of 2026-12-13.** Two Sun Client problems made it crash at start: a required Legacy Fabric mixin into `EntityRenderer` (OptiFine rewrites that class; the hooks are optional now, only the fog colour hook misses with OptiFine) and the macOS window crash that `MixinOptiFineConfig` prevents on Forge (OptiFabric defines `Config` past Mixin, so `fabric/OptiFineGuard` keeps OptiFine's window checks marked done instead). One quick run with the bench players crowd: 1697 avg / 177 1%. Not added to Max FPS by default (OptiFine can't be redistributed); the launcher installs OptiFabric when an instance with OptiFine switches to Legacy Fabric. |
| Ksyxis | speeds up world loading only, no FPS effect. Not added. |
| WindowsPriorityBoost | Windows only (MMCSS thread priority), cannot be measured here. Not added. |
| McMouser | input handling, not FPS. Not added. |
| fpspluslf | replaces sin/cos with lower-precision tables, which changes movement maths: an anticheat risk on servers. Rejected. |
| pylon | replaces LWJGL 2 with SDL3; conflicts with our arm64 LWJGL, Retina and fullscreen code. Rejected. |
| netfix, G1ax crystal optimizer, menufpsunlocker | networking / gameplay / menus only. Rejected. |

So the Legacy Fabric Max FPS setup stays Sun Client alone. Legacy Fabric without extra mods is already the fastest
1.8.9 setup measured (see the loader table).

## Test environment caveat: "slow mode"

Some runs fell to 150-210 FPS in every view at once (p50 ~5 ms instead of 0.5 ms), with the game using *less*
CPU (~90% of one core instead of 100-130%) and less GPU (60% instead of 85-90%), while the Mac was being used with a
browser page, video calls or other GPU apps in front, and after long benchmark series on this fanless Mac. The
client thread's allocation per second doubles at the same time (~70 MB/s instead of ~30). The cause was not found
(the hidden test window getting a small share of the GPU, or the Mac's own throttling, are the likely candidates);
it hits every view, configuration and loader alike. Such runs are discarded above, and A/B results were only taken
from runs where both sides were in the same state (in-run A/B). Before trusting a bench run, check that the
ground / sky views are above ~1500 FPS on this Mac.

## Solar Core (Legacy Fabric engine work savers, 2026-12-13)

Our own implementations of the allocation and work-saving techniques found in other 1.8.9 performance mods (ideas
only, no code taken). Module `solar_core`, registered on Legacy Fabric only; hooks in
`mod-fabric/.../fabric/mixin/perf` (all `require = 0`, so a hook that OptiFine's rewrite moves just switches off).
Measured with the in-run A/B on the "Fabric Max FPS" setup (Legacy Fabric + OptiFabric + OptiFine, owner's options),
30 chat lines a second (`-Dsun.bench.chat=30`, new) and the 30 armoured players:

| switch (`solar_core.<id>`) | what it does | result | kept |
|---|---|---|---|
| whole module, views | | alloc 70-123 → 29-52 MB/s, FPS same (sky +23%, noise) | yes |
| whole module, players | | alloc 89 → 39 MB/s, FPS same | yes |
| `name_tag_cache` | display name + formatted text built once per tick per entity | +6% avg, alloc same | yes |
| `armour_texture_cache` | armour texture locations from an array instead of 2x String.format + map per piece per frame | alloc 48 → 21 MB/s | yes |
| `colour_code_lookups` | font lowercases the whole string once per drawn string, not once per colour code | alloc 74 → 37 MB/s, +7% | yes |
| `background_logging` | log4j appenders wrapped: INFO/DEBUG written by a daemon thread, WARN+ at once after the queue, full queue = direct | 1% low 52 vs 43 (busy-Mac run) | yes |
| `no_pause_on_world_change` | drops the forced System.gc() at the end of Minecraft.loadWorld (joins, server switches, dimension changes) | removes a full-GC pause; not an FPS number | yes |
| chunk lookup cache | one-entry cache in front of ChunkProviderClient.provideChunk (game thread only) | 690 vs 801 FPS, worse | **dropped** |
| entity light cache | Entity.getBrightnessForRender once per tick | alloc same, FPS +3% (noise) | **dropped** |

On the M4 the frame time is Apple's GL driver (buffer swap, chunk draws), so cutting Java work and garbage barely
moves FPS here; it shows as fewer allocations (fewer GC pauses) and matters more on weaker CPUs.

**Forge vs Legacy Fabric with the owner's own instance** (OptiFine on both, 854x480, 2 rounds): Legacy Fabric
1453 / 3883 / 3564 forward / ground / sky, 1371 player crowd; Forge 507 / 1837 / 1198, 674. A new instance
"Fabric Max FPS" (Legacy Fabric + OptiFabric + OptiFine) was made for the owner from Max FPS.

Not copied: a full terrain/entity renderer replacement with instancing (a multi-week project that replaces what
OptiFine does, and Apple GL caps it), an SDL3 window layer (rejected earlier: conflicts with our arm64 LWJGL work).

## Shaders on 1.21.11 and 26.4 (2026-12-23, MacBook Air M4 on battery, fullscreen, render distance 8, Bliss at its defaults, a forest while turning)

| | before | swapchain fix | + Shader resolution: Auto |
|---|---|---|---|
| 26.4 (Vulkan, 1470x956), flat field | 50 avg / 43 low | 57-61 / 50-54 | |
| 26.4, forest | not measured | 49 / 41 | 71-75 / 59-60 |
| 1.21.11 (OpenGL, 1920x1200), forest | 45 / 40 | not needed | 85 / 66 |

"low" is the 1% low. Auto settles at 65-75% of the window's size here.

- 26.4 rebuilt its Vulkan swapchain every frame: at 1x in a Retina window macOS reports each image as suboptimal, and the rebuild waits for the GPU to go idle (mixin/SurfaceMixin).
- Solar Flare → Shader resolution (hooks/WorldScale decides, hooks/WorldTarget draws): the world is drawn smaller and scaled up with sharpening; HUD and menus stay at full size. Auto keeps the slowest 5% of frames above "Auto holds" (60 FPS).
- Every size change makes the pack rebuild its buffers and lighting (looks like a reload), so Auto changes rarely: it goes down only after four slow seconds in a row, with room to spare, goes up only on entering a world or opening a menu, and remembers the width per pack and FPS (ClientSettings.shaderWidth). Bliss, 1470x956, 50 s: 100% → 65% → 50%, then steady.
- Pack options tried one at a time (flat field) gave little: volumetric clouds off +28%, shadows 1024 / 80 blocks +7%, everything else within noise. The packs are left as they are.
- Measure: `-Dsunclient.autotest=true -Dsun.shaderbench=true` with shaderbench.txt in the instance (util/ShaderBench).

## Bedwars and normal-world FPS push (2026-12-27, MacBook Air M4, owner's settings, hidden window)

How: `-Dsun.bench=true -Dsun.bench.bedwars=true` builds a Bedwars map (8 islands, mid, diamond/emerald holograms,
wool bridges, a 12-line sidebar, chat at 3 lines/s, no wild mobs) with `-Dsun.bench.bwPlayers=N` armoured players
that strafe and bridge (16 by default). `-Dsun.bench.ab=fps_boost.<setting id>` alternates rounds with that
setting on/off; only in-run A/B results are used to decide (separate runs swing ±15-20% on the fanless Air).
Modern versions: `tools/test-modern/run.sh <instance>` with `-Dsun.shaderbench=true -Dsun.hidden=true`
(world "Sun Client Bench", normal terrain, forest), JFR through `-Dsun.jvmArgs=...` (both 1.8.9 and modern now).

### 1.8.9 Forge + OptiFine, 1470x923, render distance 8 (owner's settings)

| Players in view | Before tonight | Now |
|---|---|---|
| 0 (empty map, islands, holograms) | 1442 | 2895 |
| 4 | – | 1444 |
| 8 | 961 (with 8, old) | 1205 |
| 16 | 374-378 | 980-1040 |

Legacy Fabric, same instance and settings, 16 players: 1123.

What did it (in-run A/B, each change on top of the earlier ones):
- Cache item models (held items and armour icons drawn from a GPU buffer, util/ItemModelCache + GpuMesh): 392 → 646.
- Batch player models (every model part transformed on the CPU, one draw per model, util/ModelBatch): 402 → 604.
- Batch text (one draw per string, util/FontBatch): 657 → 832.
- Cosmetic meshes from GPU buffers (cosmetic/Mesh): empty map 1442 → 1787 (separate runs).
- Reuse scoreboard and chat (recorded at the HUD refresh rate, replayed as one draw per state, util/HudReplay):
  empty map 2299 → 3053.
- Draw chunks as triangles (one shared quad index buffer for chunk / sky VBOs and batched models,
  util/QuadIndex): empty map 2747 → 2895, 16 players 959 → 982. Routing text, HUD replay and cached items through
  it as well gave nothing and was left out.
- Halo hitbox lines from one float buffer per kind; armour textures from an array on Forge.
Tried and dropped: caching the scoreboard / chat in an FBO (switching framebuffers mid-frame costs more than it
saves on Apple GPUs), a streaming VBO for the model batch (no consistent difference).
What's left with 16 players: the batched model and armour draws (~half the frame: the driver copies each
client-array draw), buffer swap (~a third). The per-player cost is ~40 µs, mostly driver work per draw.

### Group armour of all players (1.8.9, Solar Flare, on by default)

Every leather chestplate in a match uses the same texture, yet each armour piece (and overlay, and glint pass) of
each player was its own draw call. Inside RenderGlobal.renderEntities (between the "entities" and "blockentities"
profiler sections) ModelBatch now queues armour instead of drawing it: one group per texture with colour and the
entity's light per vertex (lightmap texture coordinates on unit 1), the glint's per-entity texture matrix baked
into its texture coordinates. At the end of the loop: bases, overlays (insertion order keeps overlays after
their base), then every glint with depth EQUAL. Hurt / dying entities (red tint is texture state), OptiFine
custom enchantment textures (their own glint path) and everything outside the entity loop draw as before.
A/B in one run, 16 players, 1470x923, owner's settings:

| | Forge + OptiFine | Legacy Fabric |
|---|---|---|
| plain armour | 1056 → 1257 (+19%) | |
| half the teams with enchanted armour (-Dsun.bench.bwEnchanted=true) | 843 → 1061 (+26%) | 895 → 1171 (+31%) |

Screenshots compared: colours, overlays, shading and glints match.

### Group name tags (1.8.9, Solar Flare, on by default)

Render.renderLivingLabel inside the entity loop (player names, the health line under them, holograms such as
generator timers): the billboard matrix is read from GL, background corners and the font's character quads
(FontBatch, captured instead of drawn) go to eye space with the entity's light, and at the end of the loop all
backgrounds, all see-through text and all normal text are drawn: three draws instead of ~4 per tag. Underlined /
struck-through tags and text batching off draw the usual way. A/B, 16 players, half enchanted:
Forge 1062 → 1214 (+14%), Legacy Fabric 1147 → 1334 (+16%). Screenshots match.

### Bedwars table at the end of the night (owner's settings, 1470x923, 2-round medians, Mac warm)

| Players | Forge + OptiFine | Legacy Fabric |
|---|---|---|
| 0 | 1721 | 1621 |
| 4 | 1427 | 1627 |
| 8 | 1266 | 1616 |
| 16 | 1118 | 1293 |

Start of the night with 16 players: 374-378 (Forge). The 0-player figures are below the 2895 measured earlier in
an A/B (the fanless M4 throttles after hours of load: the same 1.21.11 copy fell from 582 to 310-356).
Also tried late: GpuMesh (held items, cosmetics) as indexed triangles (1005 vs 1045, dropped); ImmediatelyFast
fix_slow_buffer_upload_on_apple_gpu off (325/328 vs 311/356 on, no clear difference, left on).

### World resolution (1.8.9, Solar Flare, 100% = off)

The world is drawn into a smaller buffer (util/WorldResolution: a window-sized viewport and binding the main
framebuffer are redirected while EntityRenderer.renderWorld runs, so it also works with OptiFine's own frame code)
and stretched before the HUD, which stays sharp; name tags are part of the world and get softer too. For built-in
graphics on big screens (the Windows Intel UHD report). On the M4 it changes nothing (1012 at 50%: CPU/driver
bound, not pixels). Works with framebuffers on and off, Forge and Legacy Fabric. Test: -Dsun.worldres=N.

Also tried and dropped: leaving out model faces whose texture area is fully transparent (most hat / overlay
faces; alpha map read back per texture): 16 players 1021 → 1032, noise. Vertex count isn't the cost, draws are.

### 1.21.11, 854x480, render distance 8, owner's mods (Xaero's Minimap, Iris installed, shaders off)

| | FPS |
|---|---|
| Before (minimap redrawn every frame) | 216-314 |
| Now (Solar Flare → Minimap refresh rate 60) | 631-845 |

Xaero's Minimap rendered its whole map into its HUD texture on every frame (37% of the render thread). The
refresh limit (mixin/render/PipRateMixin on PictureInPictureRenderer.textureIsReadyToBlit) keeps the last
texture between refreshes; inventories and other screens still redraw every frame. Afterglow (recorder) now only
copies the mapped frame on the render thread; the RGBA → BGRA swap and 2x halving run on its worker (was ~9%).
Left: buffer swap / GPU wait (~28%), the owner's always-on F3 hitboxes (~6%), Sodium terrain (~8%).
At the real window size (`-Dsun.gameArgs=--width|1470|--height|923`, works for modern versions now): owner's
copy 582; a fresh copy of the Max FPS 1.21.11 instance (same mods incl. Xaero) 240-366, 812 at 854x480. At
1470x923 each minimap refresh costs ~2.4 ms (14% of the frame at 60 refreshes/s); 60 stays the default because a
turning minimap visibly stutters below that.
Careful: a copied instance without "ownSettings": true syncs its settings back into shared-settings-<version>
on exit (a test once reset Sodium's has_seen_donation_prompt there; restored). Set ownSettings on test copies.

### 26.4.1 (owner's instance copy, Vulkan through MoltenVK)

Vulkan in a window: exactly 120 FPS at 2940x1846, 1708x960 and 854x480, with render distance 18 and 8. The
render thread waits in vkQueueSubmit for a drawable: the 60 Hz screen hands back at most two per refresh. Not a
GPU limit (OpenGL isn't capped). OpenGL on 26.4: 85-96 at 2x, 141-167 at 854x480 rd 8; its GL path emulates
direct state access, which Apple's GL 4.1 lacks, so it's ~5x slower than 1.21.11's GL in the same scene.
Removing Iris, Shield Fixes and WalksyLib made no difference. Not measured: true fullscreen (would take over the
screen); macOS may let a fullscreen Metal layer present faster.
Test fixes: hidden 26.4 test windows are now shown see-through behind every window and never fullscreen (a never
shown window got frames taken at a fixed rate), Solar Flare's tabbed-out limit is skipped in hidden tests.

## Max quality at full Retina, 1.21.11 (2026-12-30)

2940x1846, render distance 16, fancy, shaders off, owner's mods, forest. The fanless M4 swings a lot with heat and
other programs, so only rounds next to each other in one run count.

- Afterglow copied the full 2x picture back: now the GPU shrinks it to the recording's size (WorldTarget.film).
- Xaero's Minimap made the CPU wait for the GPU at every buffer write, ~42% of a frame: hooks/FreshBuffer.
- About ten full-screen passes a frame, several for nothing: hooks/FramePasses keeps world, hand and HUD on one
  framebuffer. Off / on, recorder off: 160 / 249, 135 / 150, 97 / 109 FPS.
- Low Power Mode alone: 22-25 FPS with the same settings.
- With VulkanMod (hooks/RetinaSwitch.VULKAN) no OpenGL call may be made; 113-120 FPS there.

### What limits it (2026-12-31, battery at 8-11% on a 30 W charger, recorder off, forest, average / 1% low)

| 1.21.11, shaders off | FPS |
|---|---|
| Retina off, render distance 8 (first and last line of one run) | 369 / 162, 373 / 151 |
| Retina off, render distance 16 | 154 / 46 |
| full Retina, render distance 16 | 103 / 45 |
| full Retina, render distance 8 | 112 / 52 |
| full Retina, render distance 2 | 132 / 84 |

Full Retina is limited by its pixels: with almost no world left it is still far below 300. Clouds and anisotropic
filtering made no clear difference (97 / 97).

Bliss, 1470x956, render distance 8: 100% 51 / 30 (40 / 19 in a later, warmer run), 75% 53 / 26, 50% 64 / 30. The 85 of
2026-12-23 was Auto at 65% or less; Auto stays at 75% or more since then because less looked blurry. ShaderBench's Auto line never
gets to change the size (it waits 20 s in a new world): use fixed sizes, and give a line one pack option
(`SUN_NONE=1`), otherwise shaders are off.

### Frames the screen can't show are no longer handed to it (2026-12-31, hooks/FreeFrames, macOS, V-Sync off)

26.4 waited for a picture of the screen's in every frame, and macOS gives back two per refresh: 120 FPS at 60 Hz. Now at
most 1.8 pictures per refresh are handed over; the frames between are drawn and replaced. Only in a world. Hidden
windows, fanless M4, forest, recorder off unless noted:

| | every frame shown | FreeFrames |
|---|---|---|
| 26.4, rd 6, 1x (1470x830) | 120 / 120 | 879 |
| 26.4, rd 6, full Retina (2940x1660) | 120 | 393 (235 once the Mac was hot) |
| 26.4, rd 6, "Menus only" | 120 | 428 |
| 1.21.11, rd 16, full Retina (2940x1846) | 168, 201, 178 | 240, 210*, 266* |
| same, recorder on | 234, 153, 167 | 271, 201, 162 |

\* at 1.0 pictures per refresh; 1.8 was kept because a picture is at most 9 ms old then.
1.21.11 with full Retina and with "Menus only" are equally fast (195 / 193) and render distance hardly matters: the cost
is the 2x picture's way to the screen. Tried without a gain and removed: a cheaper upscale filter in the HUD's pass.
Test mistake to avoid: one glowing entity in the test world brings back the outline passes (numbers of 13:10-13:23).
ShaderBench tokens: free=on|off; `cmd:` may contain @ now. Not measured: a visible, fullscreen window.
