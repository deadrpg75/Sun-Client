package com.vortexclient.launcher;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * Ready-made 1.21.11 instances. Each starts from the 1.21.11 Max FPS template (Sodium, Lithium, culling mods,
 * competitive video) and names a Sun Client kit: the mod sets that kit's Solar mods and HUD layout up on first
 * start ("pendingPreset" in config/sunclient.json, see com.sunclient.module.Presets). The launcher only adds video
 * options and, for Shaders, Iris with a shader pack.
 */
final class ModernPresets {
    private ModernPresets() {}

    static final List<SolarPresets.Preset> ALL = new ArrayList<SolarPresets.Preset>();

    private static SolarPresets.Preset kit(String name, String tagline, String about, int a, int b, String... chips) {
        SolarPresets.Preset p = new SolarPresets.Preset(name, tagline, about, new Color(a), new Color(b), chips).modern();
        ALL.add(p);
        return p;
    }

    static {
        kit("Max FPS", "Every frame counts.",
                "The tuned default: Sodium, Lithium, culling, ImmediatelyFast and competitive video. FPS, ping, keystrokes, armour.",
                0xFFB347, 0xFF6A3D, "Sodium", "1000+ FPS", "Keystrokes", "Armour").rating(3, 1);
        kit("Sword", "First hit wins.",
                "Keystrokes with CPS, combo and reach, Sunburn hit colour, crit particles x2, low shield and low fire.",
                0xFF453A, 0xFF9F0A, "Combo + reach", "Sunburn", "Crits x2", "Low shield").rating(3, 1)
                .opt("particles", "0");
        kit("Axe", "Break the shield.",
                "Shield and item cooldowns front and centre, low shield, totem and gapple counter, combo and Sunburn.",
                0xC8A165, 0x8C5A2B, "Shield cooldown", "Low shield", "Totems", "Combo").rating(3, 1);
        kit("Mace", "What goes up…",
                "Wind charge and pearl cooldowns, fall speed and height, small totem pop, low fire and a wind charge counter.",
                0x7A8BA8, 0x3A4A6B, "Wind charges", "Fall speed", "Small totem", "Cooldowns").rating(3, 1);
        kit("Crystal", "Pop, pop, pop.",
                "Crystal, obsidian, anchor and totem counters, a totem pop tracker, small totem and low fire.",
                0xD96CFF, 0x6A3DE8, "Totem tracker", "Crystal count", "Small totem", "Low fire").rating(3, 1);
        kit("Pot", "Drink up.",
                "Big potion timers, splash potion and pearl counters, pearl cooldown and armour durability.",
                0xFF5E7E, 0xB43CFF, "Potion timers", "Pot counter", "Pearl cooldown", "Armour").rating(3, 1);
        kit("UHC", "Last one standing.",
                "Gapples, arrows and water buckets, coordinates and a compass, armour, combo and reach.",
                0xFFD60A, 0xFF7A3D, "Gapples", "Compass", "Coordinates", "Reach").rating(3, 1);
        kit("SMP", "Build, explore, survive.",
                "Coordinates with biome, compass, clock and day, speed, armour and potions, a longer view.",
                0x34C759, 0x1BA48A, "Coordinates", "Compass", "Day + clock", "Speed").rating(3, 2)
                .opt("renderDistance", "12").opt("simulationDistance", "8");
        kit("Shaders", "Golden hour, always.",
                "Iris with Complementary Reimagined, fancy graphics and a longer view. For screenshots and slow evenings.",
                0x7A5CFF, 0xFF7AB6, "Iris", "Complementary", "Fancy", "Golden Hour").rating(1, 3).shaders()
                .opt("renderDistance", "16").opt("ao", "true").opt("renderClouds", "\"true\"").opt("entityShadows", "true")
                .opt("cutoutLeaves", "true").opt("mipmapLevels", "4").opt("biomeBlendRadius", "2")
                .file("config/iris.properties", "enableShaders", "true", "shaderPack", "ComplementaryReimagined_r5.10.zip");
        kit("Clean", "Just the game.",
                "Just an FPS counter and a crisp crosshair. Every other HUD stays out of your way.",
                0x5AC8FA, 0x34C759, "FPS only", "Crosshair", "No clutter").rating(3, 2);
    }
}
