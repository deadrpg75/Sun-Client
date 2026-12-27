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
    public static final Keystrokes KEYSTROKES = add(new Keystrokes().named("Keystrokes", "Shows your key presses"));
    public static final ItemHuds.Armor ARMOR = add(new ItemHuds.Armor().named("Armor HUD", "Armour and durability by hotbar"));
    public static final ItemHuds.Potions POTIONS = add(new ItemHuds.Potions().named("Potion Effects", "Active effects with time left"));
    public static final InventoryHud INVENTORY = add(new InventoryHud());
    public static final BasicHuds.Ping PING = add(new BasicHuds.Ping().named("Ping", "Your latency to the server"));
    public static final BasicHuds.Coords COORDS = add(new BasicHuds.Coords().named("Coordinates", "XYZ position and direction"));
    public static final BasicHuds.Clock CLOCK = add(new BasicHuds.Clock().named("Clock", "Real-world time"));
    public static final MusicHud MUSIC = add(new MusicHud());
    public static final BasicHuds.Combo COMBO = add(new BasicHuds.Combo().named("Combo Counter", "Hits in a row"));
    public static final BasicHuds.Reach REACH = add(new BasicHuds.Reach().named("Reach Display", "Distance of your last hit"));
    public static final Compass DIRECTION = add(new Compass().named("Direction", "Compass direction you're facing"));
    public static final BasicHuds.Speed SPEED = add(new BasicHuds.Speed().named("Speed", "How fast you're moving (blocks/s)"));
    public static final BasicHuds.Memory MEMORY = add(new BasicHuds.Memory().named("Memory", "Memory used by the game"));
    public static final BasicHuds.Server SERVER = add(new BasicHuds.Server().named("Server Address", "The server you're playing on"));
    public static final BasicHuds.Day DAY = add(new BasicHuds.Day().named("Day Counter", "Days passed in this world"));
    public static final BasicHuds.PackDisplay PACK = add(new BasicHuds.PackDisplay().named("Pack Display", "Name of your resource pack"));
    public static final Mods.ToggleSprint TOGGLE_SPRINT = add(new Mods.ToggleSprint());
    public static final Mods.MenuPause MENU_PAUSE = add(new Mods.MenuPause());
    public static final Mods.Telescope ZOOM = add(new Mods.Telescope().named("Telescope", "Hold a key to zoom"));
    public static final Mods.Daylight FULLBRIGHT = add(new Mods.Daylight().named("Daylight", "See clearly in the dark"));
    public static final Crosshair CROSSHAIR = add(new Crosshair().named("Crosshair", "Custom crosshair styles and colours"));
    public static final Mods.HitColor HIT_COLOR = add(new Mods.HitColor().named("Sunburn", "Custom hit colour"));
    public static final Mods.Highlight OUTLINE = add(new Mods.Highlight().named("Highlight", "Custom block outline"));
    public static final Mods.NoHurtCam NO_HURT_CAM = add(new Mods.NoHurtCam());
    public static final Mods.LowFire LOW_FIRE = add(new Mods.LowFire().named("Low Fire", "Lower fire overlay"));
    public static final Mods.GoldenHour TIME = add(new Mods.GoldenHour().named("Golden Hour", "Your own time of day"));
    public static final Mods.ClearSkies WEATHER = add(new Mods.ClearSkies().named("Clear Skies", "Hides rain and snow"));
    public static final Mods.ChatTimestamps TIMESTAMPS = add(new Mods.ChatTimestamps());
    public static final Mods.ChatTweaks CHAT = add(new Mods.ChatTweaks().named("Chat Tweaks", "Stacked repeats, longer history"));
    public static final Mods.AutoGG AUTO_GG = add(new Mods.AutoGG().named("Auto GG", "Says gg after games"));
    public static final Mods.TntCountdown TNT = add(new Mods.TntCountdown());
    public static final Mods.SolarFlare FPS_BOOST = add(new Mods.SolarFlare());

    // ---- 1.21.11 PvP
    public static final Mods.ShieldColors SHIELD_COLORS = add(new Mods.ShieldColors().named("Shield Colours", "Green ready, red disabled shields"));
    public static final Mods.LowShield LOW_SHIELD = add(new Mods.LowShield().named("Low Shield", "Lowers your shield"));
    public static final Mods.SmallTotem SMALL_TOTEM = add(new Mods.SmallTotem().named("Small Totem", "Smaller totem pop animation"));
    public static final Mods.Particles PARTICLES = add(new Mods.Particles().named("Particles", "More hit particles"));
    public static final ItemHuds.ItemCounter ITEM_COUNTER = add(new ItemHuds.ItemCounter().named("Item Counter", "Counts your key items"));
    public static final ItemHuds.Cooldowns COOLDOWNS = add(new ItemHuds.Cooldowns().named("Cooldowns", "Item cooldowns with time left"));
    public static final ItemHuds.ShieldStatus SHIELD = add(new ItemHuds.ShieldStatus().named("Shield Status", "Shows if your shield works"));
    public static final ItemHuds.TotemTracker TOTEMS = add(new ItemHuds.TotemTracker().named("Totem Tracker", "Counts totem pops per player"));
    public static final BasicHuds.Session SESSION = add(new BasicHuds.Session().named("Session Time", "Time spent in this world"));
    public static final BasicHuds.SprintStatus SPRINT = add(new BasicHuds.SprintStatus().named("Sprint Status", "Shows sprint and sneak state"));
    public static final Mods.OwnNametag NAMETAG = add(new Mods.OwnNametag().named("Own Name Tag", "Your name tag in F5"));
    public static final Mods.HandView HAND = add(new Mods.HandView().named("Hand View", "Held item size and position"));

    // ---- more HUDs and mods
    public static final BasicHuds.BiomeHud BIOME = add(new BasicHuds.BiomeHud().named("Biome", "The biome you're standing in"));
    public static final BasicHuds.HeightLimit HEIGHT_LIMIT = add(new BasicHuds.HeightLimit().named("Height Limit", "Blocks left to build limit"));
    public static final BasicHuds.PotionCounter POTION_COUNTER = add(new BasicHuds.PotionCounter().named("Potion Counter", "Healing potions left"));
    public static final ScoreboardHud SCOREBOARD = add(new ScoreboardHud().named("Scoreboard", "Move, resize and restyle scoreboard"));
    public static final com.sunclient.module.mods.Waypoints WAYPOINTS = add(new com.sunclient.module.mods.Waypoints());
    public static final com.sunclient.module.mods.SunCoach SOL_AI = add(new com.sunclient.module.mods.SunCoach());
    public static final com.sunclient.module.mods.MotionBlur MOTION_BLUR = add(new com.sunclient.module.mods.MotionBlur());
    public static final com.sunclient.module.mods.NickHider NICK_HIDER = add(new com.sunclient.module.mods.NickHider());
    public static final com.sunclient.module.mods.SkinLayers3D SKIN_LAYERS_3D = add(new com.sunclient.module.mods.SkinLayers3D());

    // ---- from 1.8.9
    public static final com.sunclient.module.mods.Extras.DamageTint DAMAGE_TINT = add(new com.sunclient.module.mods.Extras.DamageTint());
    public static final com.sunclient.module.mods.Extras.TierTagger TIER_TAGGER = add(new com.sunclient.module.mods.Extras.TierTagger());
    public static final com.sunclient.module.mods.Extras.ChatChannels CHAT_CHANNELS = add(new com.sunclient.module.mods.Extras.ChatChannels());
    public static final com.sunclient.module.mods.Extras.EmojiPicker EMOJI_PICKER = add(new com.sunclient.module.mods.Extras.EmojiPicker());
    public static final com.sunclient.module.mods.Extras.MenuBlur MENU_BLUR = add(new com.sunclient.module.mods.Extras.MenuBlur());
    public static final com.sunclient.module.mods.Extras.Titles TITLES = add(new com.sunclient.module.mods.Extras.Titles());
    public static final com.sunclient.module.mods.Extras.ChunkBorders CHUNK_BORDERS = add(new com.sunclient.module.mods.Extras.ChunkBorders());
    public static final com.sunclient.module.mods.Extras.Hitboxes HITBOXES = add(new com.sunclient.module.mods.Extras.Hitboxes());
    public static final com.sunclient.module.mods.Extras.ViewBobbing VIEW_BOBBING = add(new com.sunclient.module.mods.Extras.ViewBobbing());
    public static final com.sunclient.module.mods.Extras.ShinyPots SHINY_POTS = add(new com.sunclient.module.mods.Extras.ShinyPots());
    public static final com.sunclient.module.mods.Extras.BossBar BOSS_BAR = add(new com.sunclient.module.mods.Extras.BossBar());
    public static final com.sunclient.module.mods.Extras.Gravity GRAVITY = add(new com.sunclient.module.mods.Extras.Gravity());
    public static final com.sunclient.module.mods.Extras.GlintColorizer GLINT = add(new com.sunclient.module.mods.Extras.GlintColorizer());
    public static final com.sunclient.module.mods.Extras.BetterSounds BETTER_SOUNDS = add(new com.sunclient.module.mods.Extras.BetterSounds());
    public static final com.sunclient.module.mods.Extras.Momentum MOMENTUM = add(new com.sunclient.module.mods.Extras.Momentum());
    public static final com.sunclient.module.mods.Extras.TabEditor TAB_EDITOR = add(new com.sunclient.module.mods.Extras.TabEditor());
    public static final com.sunclient.module.mods.Extras.TeamView TEAM_VIEW = add(new com.sunclient.module.mods.Extras.TeamView());
    public static final com.sunclient.module.mods.Extras.ScreenshotUploader SCREENSHOTS = add(new com.sunclient.module.mods.Extras.ScreenshotUploader());
    public static final com.sunclient.module.mods.Extras.Sundial SUNDIAL = add(new com.sunclient.module.mods.Extras.Sundial());
    public static final com.sunclient.module.mods.Extras.Fog FOG = add(new com.sunclient.module.mods.Extras.Fog());
    public static final com.sunclient.module.mods.Extras.Items2D ITEMS_2D = add(new com.sunclient.module.mods.Extras.Items2D());
    public static final com.sunclient.module.mods.Extras.ScrollTooltips SCROLL_TOOLTIPS = add(new com.sunclient.module.mods.Extras.ScrollTooltips());
    public static final com.sunclient.module.mods.Extras.WavyCapes WAVY_CAPES = add(new com.sunclient.module.mods.Extras.WavyCapes());
    public static final com.sunclient.module.mods.Extras.Afterglow AFTERGLOW = add(new com.sunclient.module.mods.Extras.Afterglow());
    public static final com.sunclient.module.mods.Skybeat SKYBEAT = add(new com.sunclient.module.mods.Skybeat());
    public static final com.sunclient.module.mods.Rewind REWIND = add(new com.sunclient.module.mods.Rewind());
    public static final com.sunclient.module.mods.Extras.FovChanger FOV_CHANGER = add(new com.sunclient.module.mods.Extras.FovChanger());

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

    /**
     * A mod threw while ticking or drawing: switch it off until the next start instead of letting it crash the game
     * (the saved setting stays on).
     */
    public static void failed(Module m, Throwable t) {
        com.sunclient.SunClient.LOG.error("Solar mod " + m.id + " failed and is off until you restart", t);
        com.sunclient.util.ModSweep.error(m, t);
        m.broken = true;
    }

    public static void init() {}
}
