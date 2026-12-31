package com.sunclient.cosmetic;

import com.sunclient.config.ClientSettings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Every Sun Client cosmetic, by slot, and what you own and wear. */
public final class Catalog {
    private Catalog() {}

    private static final Map<Slot, List<Cosmetic>> BY_SLOT = new EnumMap<Slot, List<Cosmetic>>(Slot.class);
    private static final String C = "Common", R = "Rare", E = "Epic", L = "Legendary", S = "Solar";

    // styles
    public static final int W_FEATHER = 0, W_MEMBRANE = 1, W_BUTTERFLY = 2, W_CRYSTAL = 3, W_BLADES = 4, W_MECH = 5;
    public static final int H_RING = 0, H_THORN = 1, H_LAUREL = 2, H_SHATTERED = 3, H_SERAPHIC = 4, H_ORBIT = 5, H_CORONA = 6, H_NEON = 7, H_STARLIT = 8;
    public static final int P_STUDIO = 0, P_KITTY = 1, P_GAMER = 2, P_RETRO = 3, P_BUNNY = 4, P_BASS = 5;
    public static final int E_AVIATOR = 0, E_ROUND = 1, E_WAYFARER = 2, E_HEART = 3, E_STAR = 4, E_VISOR = 5, E_GOGGLES = 6, E_MONOCLE = 7, E_ANAGLYPH = 8, E_SCHOLAR = 9;
    public static final int B_FOREHEAD = 0, B_FACE = 1, B_LONG = 2;
    public static final int G_FINGERLESS = 0, G_BOXING = 1, G_GAUNTLET = 2, G_MITTEN = 3, G_CYBER = 4;
    public static final int S_SNEAKER = 0, S_HIGHTOP = 1, S_BOOT = 2, S_COWBOY = 3, S_MOON = 4, S_SLIPON = 5;
    // aura / sprite cells (Art.sprites)
    public static final int SP_SUN = 0, SP_MOON = 1, SP_STAR = 2, SP_PETAL = 3, SP_SNOW = 4, SP_FLAME = 5, SP_LEAF = 6, SP_BUBBLE = 7,
            SP_HEART = 8, SP_RUNE = 9, SP_SPARK = 10, SP_GEM = 11, SP_NOTE = 12, SP_BUTTERFLY = 13, SP_ORB = 14, SP_PUFF = 15;
    public static final int PET_FOX = 0, PET_CAT = 1, PET_PENGUIN = 2, PET_DRAGON = 3, PET_BUNNY = 4;

    static {
        // ---- capes (the design is on the outside; colours: top, bottom, ink, accent)
        cape("dawn", "Dawn", C, true, 1, "Gold into coral, the first light over the hills.", 0xFFD27A, 0xFF7A5A, 0xFFF3D6, 0xFFFFFF);
        cape("dusk", "Dusk", C, true, 2, "Deep indigo fading to violet, for late sessions.", 0x2A2F6E, 0x8A3FA6, 0xFFE6A8, 0xFFFFFF);
        cape("horizon", "Horizon", C, true, 3, "Sky blue meeting a peach sunset.", 0x6FA8E8, 0xFFB48A, 0xFFF0D8, 0xFFFFFF);
        cape("blossom", "Blossom", R, true, 4, "Cherry petals in soft pink, straight from the grove.", 0xFFC0D8, 0xE86A9A, 0xFFF4F8, 0xFFFFFF);
        cape("solstice", "Solstice", E, true, 5, "Black and burnished gold for the longest day.", 0x1A1410, 0x3A2A16, 0xE8B45A, 0xFFE6A0);
        cape("eclipse", "Eclipse", L, false, 6, "A black sun with a burning gold ring.", 0x141220, 0x2A1E10, 0xFFD27A, 0xFFF0B0);
        cape("ember", "Ember", E, false, 7, "Sunset orange fading into glowing coals.", 0xFF9A3D, 0x7A1E10, 0xFFE08A, 0xFF5A1E);
        cape("tide", "Tide", R, false, 8, "Sea blue with the sun sinking under the waves.", 0x5FD0E8, 0x1E3A7A, 0xFFE6B0, 0xFFFFFF);
        cape("aurora", "Aurora", L, false, 9, "Northern lights rippling over a frozen night.", 0x061226, 0x0E2A3A, 0x6FFFC8, 0xB27CFF);
        cape("nebula", "Nebula", E, false, 10, "A star nursery in violet and teal.", 0x120A2A, 0x2A0E3A, 0xFF7AD8, 0x6FE0FF);
        cape("phoenix", "Phoenix", L, false, 11, "A firebird rising from its own sparks.", 0x2A0A06, 0x7A1A08, 0xFFB43D, 0xFFF0A0);
        cape("glacier", "Glacier", R, false, 12, "Cracked blue ice, cold to the touch.", 0xDFF6FF, 0x5FA8E0, 0xFFFFFF, 0x2A6AB0);
        cape("verdant", "Verdant", R, false, 13, "Leaves layered like a forest floor.", 0x1E4A2A, 0x0E2A16, 0x9AE07A, 0xE8FFB0);
        cape("koi", "Koi Pond", E, false, 14, "Two koi circling under lily pads.", 0x0E3A4A, 0x06202E, 0xFF7A3D, 0xFFFFFF);
        cape("thunder", "Thunderhead", E, false, 15, "Storm clouds split by a bolt.", 0x2A3040, 0x10141E, 0xFFF06A, 0xBFD8FF);
        cape("royal", "Royal Crest", L, false, 16, "Purple velvet with a gold sun crest.", 0x4A1A6A, 0x24082E, 0xFFD27A, 0xFFF4C0);
        cape("prism", "Prism", S, false, 17, "White light split into every colour.", 0x101018, 0x1A1A26, 0xFFFFFF, 0xFF6AB0);
        cape("constellation", "Constellation", L, false, 19, "The summer sky, joined dot to dot.", 0x0A0E26, 0x141A3E, 0xFFFFFF, 0xFFD27A);
        cape("mirage", "Mirage", R, false, 20, "Dunes and a shimmering desert sun.", 0xFFD9A0, 0xD98A4A, 0xFFF6D8, 0x8A4A2A);
        cape("coral", "Coral Reef", R, false, 21, "Branching coral in a warm shallow sea.", 0x1EA0B8, 0x0A4A6A, 0xFF7A8A, 0xFFE0A0);
        cape("magma", "Magma", E, false, 22, "Black rock with molten seams.", 0x16100E, 0x2A120A, 0xFF5A1E, 0xFFD23D);
        cape("firstlight", "First Light", L, false, 23, "The first sunrise of the season, over folded hills.", 0x2B2A6B, 0xFF9A6A, 0xFFE3A0, 0xFFFFFF).pass = true;
        cape("goldensun", "Golden Sun", S, false, 24, "The grand prize: a gilded sun on midnight blue.", 0x0B1030, 0x1A1440, 0xFFD27A, 0xFFF3C4).pass = true;

        // ---- wings: all of them flap
        add(Slot.WINGS, "luna", "Luna Moth", R, true, W_BUTTERFLY, "Pale green moth wings with long tails.", 0xCFF5C8, 0x7ACB8A, 0xFFE8A0, 0x5A8A6A).free = true;
        add(Slot.WINGS, "seraph", "Seraph", L, true, W_FEATHER, "Layered white feathers tipped with gold.", 0xFFFFFF, 0xF2E6CC, 0xFFD27A, 0xE8D0A0);
        add(Slot.WINGS, "phoenix", "Phoenix", S, true, W_FEATHER, "Burning feathers that glow as they beat.", 0xFFE08A, 0xFF7A1E, 0xC8200A, 0xFFF4C0);
        add(Slot.WINGS, "wyvern", "Wyvern", L, true, W_MEMBRANE, "Crimson membrane stretched over dark bone.", 0x8A1414, 0x3A0A0A, 0x1A0E0E, 0xFF6A3D);
        add(Slot.WINGS, "monarch", "Monarch", E, true, W_BUTTERFLY, "Orange and black, dotted with white.", 0xFF9A1E, 0xE8641E, 0x140E0A, 0xFFFFFF);
        add(Slot.WINGS, "raven", "Raven", E, true, W_FEATHER, "Glossy black feathers with a blue sheen.", 0x1A1C26, 0x0A0A10, 0x3A4A7A, 0x5A6AA0);
        add(Slot.WINGS, "frostbite", "Frostbite", L, true, W_CRYSTAL, "Shards of blue ice that catch the light.", 0xDFF8FF, 0x6FC8FF, 0xFFFFFF, 0x2A7AD0);
        add(Slot.WINGS, "solar", "Solar Sails", S, true, W_BLADES, "Blades of sunlight fanning out from your back.", 0xFFE08A, 0xFF9A3D, 0xFFFFFF, 0xFFC94D);
        add(Slot.WINGS, "circuit", "Circuit", L, true, W_MECH, "Armoured panels with neon seams.", 0x2A2E3A, 0x14161E, 0x3DF0FF, 0xFF3DB0);
        add(Slot.WINGS, "daybreak", "Daybreak", S, true, W_FEATHER, "Night fading into gold, feather by feather.", 0xFFE0A0, 0xFF7A6A, 0x5A3AA8, 0xFFF4D8).pass = true;

        // ---- halos: five still, five that move
        add(Slot.HALO, "gilded", "Gilded", C, false, H_RING, "A simple ring of polished gold.", 0xFFD27A, 0xFFF0B0).free = true;
        add(Slot.HALO, "silver", "Silverlight", R, false, H_RING, "Bright silver, softly glowing.", 0xE8ECF4, 0xFFFFFF);
        add(Slot.HALO, "thorn", "Thorn Crown", E, false, H_THORN, "A dark ring of twisted thorns.", 0x3A2A26, 0x5A3A30);
        add(Slot.HALO, "laurel", "Laurel", R, false, H_LAUREL, "A ring of laurel leaves, for winners.", 0x5AA04A, 0x8AD06A);
        add(Slot.HALO, "shattered", "Shattered", E, false, H_SHATTERED, "A broken halo, pieces frozen in the air.", 0xFFE0A0, 0xFFFFFF);
        add(Slot.HALO, "seraphic", "Seraphic", L, true, H_SERAPHIC, "Gold studded with light, breathing slowly.", 0xFFD27A, 0xFFFFFF);
        add(Slot.HALO, "corona", "Corona", S, true, H_CORONA, "A sun's corona turning over your head.", 0xFFB43D, 0xFFF0A0);
        add(Slot.HALO, "neon", "Neon", E, true, H_NEON, "A tube of light cycling through every colour.", 0xFF3DB0, 0x3DF0FF);
        add(Slot.HALO, "starlit", "Starlit", L, true, H_STARLIT, "A ring of stars chasing each other.", 0xFFFFFF, 0xBFD8FF);
        add(Slot.HALO, "sunrise", "Sunrise", L, true, H_CORONA, "A coral dawn turning over your head.", 0xFF7A6A, 0xFFD0A0).pass = true;

        // ---- headphones
        add(Slot.HEADPHONES, "studio", "Studio", C, false, P_STUDIO, "Black cushions, brushed silver band.", 0x1E1E24, 0xC8CCD8, 0x3A3A44).free = true;
        add(Slot.HEADPHONES, "sunset", "Sunset", R, false, P_STUDIO, "Orange fading into pink.", 0xFF8A4A, 0xFF5A9A, 0xFFF0E0);
        add(Slot.HEADPHONES, "kitty", "Kitty", E, false, P_KITTY, "Pink cups with cat ears on top.", 0xFFB0D0, 0xFFFFFF, 0xFF6AA0);
        add(Slot.HEADPHONES, "gamer", "Pro Gamer", E, false, P_GAMER, "Closed-back with a boom mic.", 0x14161C, 0x3DFF8A, 0x2A2E38);
        add(Slot.HEADPHONES, "retro", "Retro", R, false, P_RETRO, "Walnut cups and a leather band.", 0x7A4A2A, 0x3A2416, 0xC8A070);
        add(Slot.HEADPHONES, "arctic", "Arctic", R, false, P_STUDIO, "Snow white with ice blue cushions.", 0xF4F8FF, 0x9AD8FF, 0xDCE6F0);
        add(Slot.HEADPHONES, "neon", "Neon Pulse", E, false, P_STUDIO, "Teal and violet like a night drive.", 0x1EE0D0, 0x8A3DFF, 0x14141E);
        add(Slot.HEADPHONES, "gilded", "Gilded", L, false, P_STUDIO, "Black leather and real gold.", 0x14100C, 0xFFD27A, 0x2A2016);
        add(Slot.HEADPHONES, "bunny", "Bunny", E, false, P_BUNNY, "Fluffy white with tall bunny ears.", 0xFFFFFF, 0xFFC0D8, 0xF0E8F0);
        add(Slot.HEADPHONES, "bass", "Bass Drop", L, false, P_BASS, "Huge red cups for huge sound.", 0xE8281E, 0x1A1A1E, 0xFFFFFF);
        add(Slot.HEADPHONES, "foxy", "Foxy", E, false, P_KITTY, "Orange cups with little fox ears.", 0xF0782A, 0xFFF4E8, 0x2A1A14).pass = true;

        // ---- eyewear
        add(Slot.EYEWEAR, "shades", "Shades", C, false, E_WAYFARER, "Classic black frames, dark lenses.", 0x141418, 0x1A1E2A, 0x3A3A44).free = true;
        add(Slot.EYEWEAR, "aviators", "Aviators", R, false, E_AVIATOR, "Thin gold frames, amber gradient lenses.", 0xE8C070, 0xFF9A3D, 0x5A2A10);
        add(Slot.EYEWEAR, "round", "Round Tortoise", R, false, E_ROUND, "Round tortoiseshell with clear lenses.", 0x6A3A1A, 0xE8F4FF, 0x3A1E0E);
        add(Slot.EYEWEAR, "hearts", "Heart Eyes", E, false, E_HEART, "Pink heart-shaped lenses.", 0xFF3D8A, 0xFF7AB0, 0xFFFFFF);
        add(Slot.EYEWEAR, "stars", "Star Power", E, false, E_STAR, "Gold star lenses for the main character.", 0xFFC94D, 0xFFE08A, 0x8A5A10);
        add(Slot.EYEWEAR, "visor", "Visor", L, false, E_VISOR, "One wrap-around cyan visor.", 0x3DE0FF, 0x8A3DFF, 0x1A1E2A);
        add(Slot.EYEWEAR, "goggles", "Snow Goggles", E, false, E_GOGGLES, "Mirrored ski goggles with a strap.", 0xFF8A3D, 0x3DA0FF, 0x1A1E2A);
        add(Slot.EYEWEAR, "monocle", "Monocle", L, false, E_MONOCLE, "Gold rim on a chain. Very proper.", 0xFFD27A, 0xE8F4FF, 0xFFF0B0);
        add(Slot.EYEWEAR, "anaglyph", "3D Specs", R, false, E_ANAGLYPH, "Red and blue, for the movies.", 0xFFFFFF, 0xFF2A2A, 0x2A6AFF);
        add(Slot.EYEWEAR, "scholar", "Scholar", C, false, E_SCHOLAR, "Thick black frames, clear lenses.", 0x0E0E12, 0xE8F4FF, 0x2A2A30);
        add(Slot.EYEWEAR, "horizon", "Horizon Visor", L, false, E_VISOR, "A whole sunset in one lens.", 0xFFB43D, 0xFF3D8A, 0x2A1430).pass = true;

        // ---- bandanas: ten still, five that move
        add(Slot.BANDANA, "paisley_red", "Red Paisley", C, false, B_FOREHEAD, "The classic, tied round your forehead.", 0xC8201E, 0xFFFFFF, 0x1A0A0A).free = true;
        add(Slot.BANDANA, "paisley_navy", "Navy Paisley", C, false, B_FOREHEAD, "Navy blue with white paisley.", 0x1E2E6A, 0xFFFFFF, 0x0A0E1E);
        add(Slot.BANDANA, "camo", "Camo Mask", R, false, B_FACE, "Forest camo over your face.", 0x4A5A2A, 0x2A3A1A, 0x7A6A3A);
        add(Slot.BANDANA, "checker", "Checker", R, false, B_FOREHEAD, "Black and white checks.", 0x101012, 0xF4F4F4, 0x808080);
        add(Slot.BANDANA, "sakura", "Sakura", E, false, B_FOREHEAD, "Cherry blossoms on soft pink.", 0xFFD0E0, 0xE86A9A, 0xFFFFFF);
        add(Slot.BANDANA, "sunprint", "Sun Print", R, false, B_FOREHEAD, "Little gold suns on coral.", 0xFF7A5A, 0xFFD27A, 0xFFF4E0);
        add(Slot.BANDANA, "tiger", "Tiger Mask", E, false, B_FACE, "Orange and black stripes.", 0xFF8A1E, 0x141010, 0xFFF0D8);
        add(Slot.BANDANA, "desert", "Desert Mask", R, false, B_FACE, "Sand coloured, for dusty days.", 0xD8B480, 0xA0784A, 0xFFF0D8);
        add(Slot.BANDANA, "mint", "Mint Wave", C, false, B_FOREHEAD, "Mint green with white waves.", 0x6FE0B8, 0xFFFFFF, 0x2A8A6A);
        add(Slot.BANDANA, "midnight", "Midnight Mask", E, false, B_FACE, "Night blue dotted with stars.", 0x0E1430, 0xFFFFFF, 0xFFD27A);
        add(Slot.BANDANA, "blaze", "Blaze", L, true, B_FOREHEAD, "Flames that run along it while the tails flutter.", 0x1A0A06, 0xFF6A1E, 0xFFD23D);
        add(Slot.BANDANA, "aurora", "Aurora", L, true, B_FOREHEAD, "Northern lights that never sit still.", 0x0A1430, 0x6FFFC8, 0xB27CFF);
        add(Slot.BANDANA, "storm", "Storm Mask", E, true, B_FACE, "Lightning flickering across grey cloth.", 0x3A4050, 0xFFF06A, 0xBFD8FF);
        add(Slot.BANDANA, "cipher", "Cipher Mask", E, true, B_FACE, "Green code raining down the cloth.", 0x061008, 0x3DFF6A, 0xB0FFC0);
        add(Slot.BANDANA, "gale", "Gale", L, true, B_LONG, "Extra long tails that ride the wind.", 0x3D8AFF, 0xFFFFFF, 0x1E3A8A);

        // ---- scarves
        add(Slot.SCARF, "candy", "Candy Stripe", C, false, 0, "Red and white stripes.", 0xE8281E, 0xFFFFFF, 0xB81A14).free = true;
        add(Slot.SCARF, "mustard", "Mustard Knit", C, false, 0, "Chunky knit in warm mustard.", 0xE0A82A, 0xB8821A, 0xFFE08A);
        add(Slot.SCARF, "tartan", "Tartan", R, false, 0, "Red and green plaid.", 0xB81E1E, 0x1E5A2A, 0xFFD27A);
        add(Slot.SCARF, "sunset", "Sunset Fade", R, false, 0, "Gold through coral to violet.", 0xFFC94D, 0xFF6A6A, 0x8A3FA6);
        add(Slot.SCARF, "snowflake", "Snowflake", R, false, 0, "Navy knit with white snowflakes.", 0x1E2A5A, 0xFFFFFF, 0x3A4A8A);
        add(Slot.SCARF, "mint", "Mint Chip", C, false, 0, "Mint green with dark flecks.", 0x8AE8C0, 0x2A3A30, 0xFFFFFF);
        add(Slot.SCARF, "navy", "Sailor", C, false, 0, "Navy and white stripes.", 0x1A2450, 0xF4F4F4, 0xC81E1E);
        add(Slot.SCARF, "charcoal", "Charcoal", C, false, 0, "Soft grey wool. Goes with anything.", 0x3A3C42, 0x2A2C30, 0x5A5C62);
        add(Slot.SCARF, "berry", "Berry", R, false, 0, "Deep berry with pink stitching.", 0x8A1E4A, 0xFF7AB0, 0x5A0E2E);
        add(Slot.SCARF, "cream", "Cable Knit", E, false, 0, "Cream wool with twisted cables.", 0xF4E8D0, 0xD8C8A8, 0xFFFFFF);
        add(Slot.SCARF, "autumn", "Autumn Leaves", E, false, 0, "Rust knit scattered with leaves.", 0x8A3A16, 0xFFB43D, 0xE8641E);
        add(Slot.SCARF, "ocean", "Ocean", R, false, 0, "Rolling waves in teal and white.", 0x1E8AA0, 0xFFFFFF, 0x0A4A6A);
        add(Slot.SCARF, "forest", "Pine Forest", R, false, 0, "Green with a row of little pines.", 0x1E4A2A, 0xE8F0E0, 0x0E2A16);
        add(Slot.SCARF, "royal", "Royal", L, false, 1, "Purple with a long gold fringe.", 0x4A1A6A, 0xFFD27A, 0x2A0A3A);

        // ---- gloves
        add(Slot.GLOVES, "leather", "Road Gloves", C, false, G_FINGERLESS, "Fingerless brown leather.", 0x5A3A22, 0x3A2416, 0xC8A070).free = true;
        add(Slot.GLOVES, "boxing", "Boxing", R, false, G_BOXING, "Big red gloves. Gentle, though.", 0xD81E1E, 0xFFFFFF, 0x8A0E0E);
        add(Slot.GLOVES, "gauntlet", "Solar Gauntlets", L, false, G_GAUNTLET, "Gold plated, with a sun on the back.", 0xFFD27A, 0x8A5A1E, 0xFFF0B0);
        add(Slot.GLOVES, "mittens", "Mittens", C, false, G_MITTEN, "Knitted red and white mittens.", 0xD8281E, 0xFFFFFF, 0x8A1410);
        add(Slot.GLOVES, "cyber", "Cyber", E, false, G_CYBER, "Black with glowing seams.", 0x16181E, 0x3DF0FF, 0x2A2E38);
        add(Slot.GLOVES, "ember", "Ember Gloves", E, false, G_CYBER, "Black with seams of hot ember.", 0x1A1210, 0xFF7A1E, 0x3A241A).pass = true;

        // ---- shoes
        add(Slot.SHOES, "runners", "Sunrise Runners", C, false, S_SNEAKER, "Orange and white, light on your feet.", 0xFF8A3D, 0xFFFFFF, 0xF4E8DC).free = true;
        add(Slot.SHOES, "hightops", "High-tops", R, false, S_HIGHTOP, "White canvas with red trim.", 0xF8F8F8, 0xD81E1E, 0xFFFFFF);
        add(Slot.SHOES, "hikers", "Trail Boots", R, false, S_BOOT, "Brown leather with red laces.", 0x7A4A26, 0x2A1E16, 0xD82A1E);
        add(Slot.SHOES, "neon", "Neon Kicks", E, false, S_SNEAKER, "Black with electric green.", 0x14141A, 0x5AFF3D, 0x2A2A30);
        add(Slot.SHOES, "gold", "Gold Trainers", L, false, S_SNEAKER, "Gold all over. Obviously.", 0xFFD27A, 0x2A2016, 0xFFF0B0);
        add(Slot.SHOES, "cowboy", "Ranch Boots", E, false, S_COWBOY, "Tan boots with stitched patterns.", 0xC8905A, 0x5A3A22, 0xFFE0B0);
        add(Slot.SHOES, "checker", "Skate Slip-ons", R, false, S_SLIPON, "Black and white checks.", 0x101012, 0xF4F4F4, 0xFFFFFF);
        add(Slot.SHOES, "lava", "Lava Steps", L, false, S_BOOT, "Black stone boots with molten cracks.", 0x1A1414, 0xFF5A1E, 0xFFD23D);
        add(Slot.SHOES, "cloud", "Cloud Walkers", E, false, S_SNEAKER, "Soft pastel, like walking on air.", 0xE8F0FF, 0xFFC0E0, 0xFFFFFF);
        add(Slot.SHOES, "sunstep", "Sunstep High-tops", E, false, S_HIGHTOP, "Gold canvas with coral trim.", 0xFFD27A, 0xFF6A5A, 0xFFF6E4).pass = true;

        // ---- auras: things circling you and a coloured cloud (sprite, object colour, cloud colour, accent)
        add(Slot.AURA, "sunlit", "Sunlit", R, true, SP_SUN, "Little suns circling in a golden haze.", 0xFFD27A, 0xFFB43D, 0xFFF0B0).free = true;
        add(Slot.AURA, "starfall", "Starfall", L, true, SP_STAR, "Stars spiralling through deep blue.", 0xFFFFFF, 0x2A4AC8, 0xFFD27A);
        add(Slot.AURA, "sakura", "Sakura Drift", E, true, SP_PETAL, "Cherry petals in a pink breeze.", 0xFFC0D8, 0xFF8AB0, 0xFFFFFF);
        add(Slot.AURA, "frost", "Frost", E, true, SP_SNOW, "Snowflakes in a cold blue fog.", 0xFFFFFF, 0x8AD0FF, 0xDFF8FF);
        add(Slot.AURA, "inferno", "Inferno", L, true, SP_FLAME, "Flames licking up through red smoke.", 0xFFB43D, 0xFF3D1E, 0xFFF06A);
        add(Slot.AURA, "verdant", "Verdant", R, true, SP_LEAF, "Leaves blowing in a green glow.", 0x8AE06A, 0x3DA05A, 0xE8FFB0);
        add(Slot.AURA, "tidal", "Tidal", R, true, SP_BUBBLE, "Bubbles rising through sea spray.", 0xBFF4FF, 0x1EA0D0, 0xFFFFFF);
        add(Slot.AURA, "lovestruck", "Lovestruck", E, true, SP_HEART, "Hearts floating in a rosy cloud.", 0xFF3D7A, 0xFF8AB0, 0xFFFFFF);
        add(Slot.AURA, "arcane", "Arcane", L, true, SP_RUNE, "Glowing runes in violet smoke.", 0xD8A0FF, 0x7A2AD8, 0xFFFFFF);
        add(Slot.AURA, "storm", "Stormcaller", L, true, SP_SPARK, "Crackling sparks in a thundercloud.", 0xFFF06A, 0x4A5A8A, 0xBFD8FF);
        add(Slot.AURA, "crystal", "Crystalline", E, true, SP_GEM, "Gems turning in a prism haze.", 0x9AF0FF, 0xD08AFF, 0xFFFFFF);
        add(Slot.AURA, "melody", "Melody", R, true, SP_NOTE, "Music notes in a teal shimmer.", 0x6FFFE0, 0x1EB0A0, 0xFFFFFF);
        add(Slot.AURA, "flutter", "Flutter", E, true, SP_BUTTERFLY, "Butterflies dancing in a lilac haze.", 0xFFB0F0, 0xA07AFF, 0xFFFFFF);
        add(Slot.AURA, "void", "Void", S, true, SP_ORB, "Dark orbs pulled through black-violet smoke.", 0x8A3DFF, 0x14081E, 0xFF3DD8);
        add(Slot.AURA, "moonlit", "Moonlit", E, true, SP_MOON, "Pale moons in a lilac night.", 0xE8E4FF, 0x5A4AC8, 0xFFFFFF).pass = true;
        add(Slot.AURA, "goldrush", "Golden Hour", S, true, SP_SUN, "Suns wheeling through amber light.", 0xFFF0B0, 0xFF6A2A, 0xFFFFFF).pass = true;

        // ---- pets
        add(Slot.PET, "fox", "Sunny the Fox", R, true, PET_FOX, "A fox kit who follows you everywhere.", 0xF0782A, 0xFFF4E8, 0x2A1A14).free = true;
        add(Slot.PET, "cat", "Mochi the Cat", E, true, PET_CAT, "A cream cat with a curious tail.", 0xF4E2C8, 0xD8A878, 0x6A4A3A);
        add(Slot.PET, "penguin", "Pip the Penguin", E, true, PET_PENGUIN, "Waddles behind you, flippers out.", 0x1E2430, 0xFFFFFF, 0xFFA83D);
        add(Slot.PET, "dragon", "Ember the Dragonling", L, true, PET_DRAGON, "A tiny dragon with flapping wings.", 0xE8462A, 0xFFC94D, 0x5A1410);
        add(Slot.PET, "bunny", "Clover the Bunny", R, true, PET_BUNNY, "Hops along with floppy ears.", 0xF4F0EC, 0xFFC0D0, 0x8A7A70);
        add(Slot.PET, "nyx", "Nyx the Midnight Cat", E, true, PET_CAT, "Black fur, golden stripes, zero fear.", 0x23243A, 0x8A7AD8, 0xFFD27A).pass = true;
        add(Slot.PET, "aurum", "Aurum the Golden Fox", L, true, PET_FOX, "A fox kit made of afternoon sun.", 0xFFC94D, 0xFFFFFF, 0x8A5A10).pass = true;
        add(Slot.PET, "helios", "Helios the Sun Dragon", S, true, PET_DRAGON, "The season's grand prize, gold to the wingtips.", 0xFFC23D, 0xFFF6DC, 0xC8541E).pass = true;

        // ---- pet emotes
        add(Slot.PET_EMOTE, "sit", "Sit", C, true, 0, "Your pet sits and looks up at you.", 0xFFD27A).free = true;
        add(Slot.PET_EMOTE, "spin", "Tail Chase", R, true, 1, "Round and round after its own tail.", 0xFF9A3D);
        add(Slot.PET_EMOTE, "flip", "Backflip", E, true, 2, "A big jump with a flip.", 0x6FA8FF);
        add(Slot.PET_EMOTE, "nap", "Nap", R, true, 3, "Curls up for a quick snooze.", 0xB0A0FF);
        add(Slot.PET_EMOTE, "love", "Love", E, true, 4, "Hops in a circle, hearts everywhere.", 0xFF6AA0);
    }

    private static Cosmetic cape(String id, String name, String rarity, boolean free, int design, String about, int... colours) {
        Cosmetic c = add(Slot.CAPE, id, name, rarity, false, design, about, colours);
        c.free = free;
        return c;
    }

    private static Cosmetic add(Slot slot, String id, String name, String rarity, boolean animated, int style, String about, int... colours) {
        Cosmetic c = new Cosmetic(slot, id, name, rarity, animated, style, about, colours);
        List<Cosmetic> l = BY_SLOT.get(slot);
        if (l == null) { l = new ArrayList<Cosmetic>(); BY_SLOT.put(slot, l); }
        l.add(c);
        return c;
    }

    public static List<Cosmetic> of(Slot slot) {
        List<Cosmetic> l = BY_SLOT.get(slot);
        return l == null ? Collections.<Cosmetic>emptyList() : l;
    }

    public static Cosmetic get(Slot slot, String id) {
        if (slot == null || id == null) return null;
        for (Cosmetic c : of(slot)) if (c.id.equals(id)) return c;
        return null;
    }

    /** By key "slot:id". */
    public static Cosmetic get(String key) {
        int i = key == null ? -1 : key.indexOf(':');
        return i < 0 ? null : get(Slot.of(key.substring(0, i)), key.substring(i + 1));
    }

    public static List<Cosmetic> all() {
        List<Cosmetic> out = new ArrayList<Cosmetic>();
        for (Slot s : Slot.values()) out.addAll(of(s));
        return out;
    }

    /**
     * Cosmetics (capes, outfits, pets, the Solstice Pass and the Sunmarket) aren't open yet: the menus say "Coming soon"
     * and nobody wears any. What you picked and own stays saved. -Dsun.cosmetics.on=true opens them for development.
     */
    public static final boolean SOON = !Boolean.getBoolean("sun.cosmetics.on");

    /** The Sun Client cape you wear, "none" while cosmetics are closed. */
    public static String cape() { return SOON ? "none" : ClientSettings.get().cape; }

    /** Test builds can wear everything: -Dsun.cosmetics.all=true. */
    private static final boolean ALL = Boolean.getBoolean("sun.cosmetics.all");

    /** "*" in your unlocked list = everything, including items added later. */
    public static boolean owned(Cosmetic c) {
        if (c == null || SOON) return false;
        return c.free || ALL || ClientSettings.get().unlocked.contains(c.key()) || ClientSettings.get().unlocked.contains("*");
    }

    /** What you wear in a slot (null = nothing). */
    public static Cosmetic worn(Slot slot) {
        if (SOON) return null;
        ClientSettings s = ClientSettings.get();
        if (slot == Slot.CAPE) return get(Slot.CAPE, s.cape);
        return get(slot, Fit.parse(s.outfit).id(slot));
    }

    public static void wear(Slot slot, String id) {
        ClientSettings s = ClientSettings.get();
        if (slot == Slot.CAPE) { s.cape = id == null ? "none" : id; s.save(); return; }
        Fit f = Fit.parse(s.outfit);
        f.set(slot, id);
        s.outfit = f.toString();
        s.save();
    }

    /** Your whole look (with your cape). */
    public static Fit mine() {
        if (SOON) return new Fit();
        ClientSettings s = ClientSettings.get();
        Fit f = Fit.parse(s.outfit);
        f.set(Slot.CAPE, s.cape);
        return f;
    }

    /** Pet emotes you own, in order. */
    public static List<Cosmetic> petEmotes() {
        List<Cosmetic> out = new ArrayList<Cosmetic>();
        for (Cosmetic c : of(Slot.PET_EMOTE)) out.add(c);
        return out;
    }
}
