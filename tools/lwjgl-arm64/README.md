# LWJGL 2 for Apple Silicon

Mojang only ships Intel builds of LWJGL 2 (the graphics/input library Minecraft 1.8.9 uses) for macOS, so on
Apple Silicon the game normally runs under Rosetta. Vortex's **Native Apple Silicon** mode (launcher Settings,
on by default) runs it with an arm64 Java 8 instead, using an arm64 LWJGL built from
[LWJGL's own source](https://github.com/LWJGL/lwjgl) by `build.sh`.

The result lives in `launcher/src/main/resources/arm64/` and the launcher puts it on the game's classpath and
natives path whenever it starts the game with an arm64 Java. Sound uses macOS's built-in OpenAL.

Measured on an M4 (Optimised instance, superflat, 854x480): forward 530 → 787 FPS, ground/sky ~1150 → ~2000,
server-like crowd 594 (min 125) → 1611 (min 1369).
