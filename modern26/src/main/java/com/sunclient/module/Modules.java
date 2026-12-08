package com.sunclient.module;

import com.sunclient.module.hud.BasicHuds;
import com.sunclient.module.hud.Compass;
import com.sunclient.module.hud.InventoryHud;
import com.sunclient.module.hud.ItemHuds;
import com.sunclient.module.hud.Keystrokes;
import com.sunclient.module.hud.MusicHud;
import com.sunclient.module.hud.ScoreboardHud;
import com.sunclient.module.mods.Crosshair;
import com.sunclient.module.mods.Mods;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Every Solar mod, in 1.8.9's order and with 1.8.9's names and descriptions, then the ones only 1.21.11 has
 * (Low Shield, Small Totem, cooldowns, totem tracker…).
 */
public final class Modules {
    private Modules() {}

    private static final List<Module> ALL = new ArrayList<>();

    // ---- as on 1.8.9
    public static final BasicHuds.Fps FPS = add(new BasicHuds.Fps().named("FPS", "Frames per second"));
    public static final BasicHuds.Cps CPS = add(new BasicHuds.Cps().named("CPS", "Clicks per second"));
    public static final Keystrokes KEYSTROKES = add(new Keystrokes().named("Keystrokes", "Shows WASD, mouse and space presses"));
    public static final ItemHuds.Armor ARMOR = add(new ItemHuds.Armor().named("Armor HUD", "Your armor by the hotbar with durability bars (or the classic list)"));
    public static final ItemHuds.Potions POTIONS = add(new ItemHuds.Potions().named("Potion Effects", "Every active effect with its icon and time left"));
    public static final InventoryHud INVENTORY = add(new InventoryHud());
    public static final BasicHuds.Ping PING = add(new BasicHuds.Ping().named("Ping", "Your latency to the server"));
    public static final BasicHuds.Coords COORDS = add(new BasicHuds.Coords().named("Coordinates", "XYZ position and direction"));
    public static final BasicHuds.Clock CLOCK = add(new BasicHuds.Clock().named("Clock", "Real-world time"));
    public static final MusicHud MUSIC = add(new MusicHud());
    public static final BasicHuds.Combo COMBO = add(new BasicHuds.Combo().named("Combo Counter", "Hits in a row without being hit back"));
    public static final BasicHuds.Reach REACH = add(new BasicHuds.Reach().named("Reach Display", "Distance of your last hit"));
    public static final Compass DIRECTION = add(new Compass().named("Direction", "Compass direction you're facing"));
    public static final BasicHuds.Speed SPEED = add(new BasicHuds.Speed().named("Speed", "How fast you're moving (blocks/s)"));
    public static final BasicHuds.Memory MEMORY = add(new BasicHuds.Memory().named("Memory", "Memory used by the game"));
    public static final BasicHuds.Server SERVER = add(new BasicHuds.Server().named("Server Address", "The server you're playing on"));
    public static final BasicHuds.Day DAY = add(new BasicHuds.Day().named("Day Counter", "Days passed in this world"));
    public static final BasicHuds.PackDisplay PACK = add(new BasicHuds.PackDisplay().named("Pack Display", "Name of your resource pack"));
    public static final Mods.ToggleSprint TOGGLE_SPRINT = add(new Mods.ToggleSprint());
    public static final Mods.Telescope ZOOM = add(new Mods.Telescope().named("Telescope", "Zoom: hold the zoom key to zoom in, scroll to adjust"));
    public static final Mods.Daylight FULLBRIGHT = add(new Mods.Daylight().named("Daylight", "Fullbright: see clearly in the dark"));
    public static final Crosshair CROSSHAIR = add(new Crosshair().named("Crosshair", "Custom crosshair: styles, colour, gap, outline and Focal Point"));
    public static final Mods.HitColor HIT_COLOR = add(new Mods.HitColor().named("Sunburn", "Hit colour: the tint enemies flash when you hit them, with your colour and opacity"));
    public static final Mods.Highlight OUTLINE = add(new Mods.Highlight().named("Highlight", "Block outline: custom colour and thickness for the block you're looking at"));
    public static final Mods.NoHurtCam NO_HURT_CAM = add(new Mods.NoHurtCam());
    public static final Mods.LowFire LOW_FIRE = add(new Mods.LowFire().named("Low Fire", "Lower fire overlay so you can see when burning"));
    public static final Mods.GoldenHour TIME = add(new Mods.GoldenHour().named("Golden Hour", "Time changer: your own time of day, client side only"));
    public static final Mods.ClearSkies WEATHER = add(new Mods.ClearSkies().named("Clear Skies", "Clear weather: hides rain, snow and thunder"));
    public static final Mods.ChatTimestamps TIMESTAMPS = add(new Mods.ChatTimestamps());
    public static final Mods.ChatTweaks CHAT = add(new Mods.ChatTweaks().named("Chat Tweaks", "Stack repeats and a longer history"));
    public static final Mods.AutoGG AUTO_GG = add(new Mods.AutoGG().named("Auto GG", "Says gg in chat when a game ends"));
    public static final Mods.TntCountdown TNT = add(new Mods.TntCountdown());
    public static final Mods.SolarFlare FPS_BOOST = add(new Mods.SolarFlare());

    // ---- 1.21.11 PvP
    public static final Mods.LowShield LOW_SHIELD = add(new Mods.LowShield().named("Low Shield", "Holds your shield lower so you can see past it"));
    public static final Mods.SmallTotem SMALL_TOTEM = add(new Mods.SmallTotem().named("Small Totem", "A smaller totem pop animation, so you keep seeing the fight"));
    public static final Mods.Particles PARTICLES = add(new Mods.Particles().named("Particles", "Multiplies crit particles and can show them on every hit you land"));
    public static final ItemHuds.ItemCounter ITEM_COUNTER = add(new ItemHuds.ItemCounter().named("Item Counter", "How many totems, pearls, gapples, crystals and wind charges you carry"));
    public static final ItemHuds.Cooldowns COOLDOWNS = add(new ItemHuds.Cooldowns().named("Cooldowns", "Ender pearl, wind charge, shield and chorus fruit cooldowns with time left"));
    public static final ItemHuds.ShieldStatus SHIELD = add(new ItemHuds.ShieldStatus().named("Shield Status", "Your shield turns red while an axe has disabled it, green when it's ready"));
    public static final ItemHuds.TotemTracker TOTEMS = add(new ItemHuds.TotemTracker().named("Totem Tracker", "Counts totem pops per player and says so in chat"));
    public static final BasicHuds.Session SESSION = add(new BasicHuds.Session().named("Session Time", "How long you've been in this world or server"));
    public static final BasicHuds.SprintStatus SPRINT = add(new BasicHuds.SprintStatus().named("Sprint Status", "Shows when you sprint or sneak, and if it's toggled"));
    public static final Mods.OwnNametag NAMETAG = add(new Mods.OwnNametag().named("Own Name Tag", "Shows your name tag in third person (F5)"));
    public static final Mods.HandView HAND = add(new Mods.HandView().named("Hand View", "Size and position of the item in your hand"));

    // ---- more HUDs and mods
    public static final BasicHuds.BiomeHud BIOME = add(new BasicHuds.BiomeHud().named("Biome", "The biome you're standing in"));
    public static final BasicHuds.HeightLimit HEIGHT_LIMIT = add(new BasicHuds.HeightLimit().named("Height Limit", "Blocks left before the build limit, red when you're close"));
    public static final BasicHuds.PotionCounter POTION_COUNTER = add(new BasicHuds.PotionCounter().named("Potion Counter", "How many healing potions you have left"));
    public static final ScoreboardHud SCOREBOARD = add(new ScoreboardHud().named("Scoreboard", "Resize and move the scoreboard, hide the score numbers, and restyle it"));
    public static final com.sunclient.module.mods.Waypoints WAYPOINTS = add(new com.sunclient.module.mods.Waypoints());
    public static final com.sunclient.module.mods.SunCoach SOL_AI = add(new com.sunclient.module.mods.SunCoach());
    public static final com.sunclient.module.mods.MotionBlur MOTION_BLUR = add(new com.sunclient.module.mods.MotionBlur());
    public static final com.sunclient.module.mods.NickHider NICK_HIDER = add(new com.sunclient.module.mods.NickHider());
    public static final com.sunclient.module.mods.SkinLayers3D SKIN_LAYERS_3D = add(new com.sunclient.module.mods.SkinLayers3D());

    private static <M extends Module> M add(M m) { ALL.add(m); return m; }

    public static List<Module> all() { return Collections.unmodifiableList(ALL); }

    public static List<HudModule> huds() {
        List<HudModule> out = new ArrayList<>();
        for (Module m : ALL) if (m instanceof HudModule) out.add((HudModule) m);
        return out;
    }

    public static Module byId(String id) {
        for (Module m : ALL) if (m.id.equals(id)) return m;
        return null;
    }

    public static void init() {}
}
