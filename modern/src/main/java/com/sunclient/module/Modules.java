package com.sunclient.module;

import com.sunclient.module.hud.BasicHuds;
import com.sunclient.module.hud.ItemHuds;
import com.sunclient.module.hud.Keystrokes;
import com.sunclient.module.mods.Crosshair;
import com.sunclient.module.mods.Mods;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Every Solar mod, in the order the mods screen lists them. */
public final class Modules {
    private Modules() {}

    private static final List<Module> ALL = new ArrayList<>();

    // HUD
    public static final BasicHuds.Fps FPS = add(new BasicHuds.Fps());
    public static final BasicHuds.Ping PING = add(new BasicHuds.Ping());
    public static final BasicHuds.Cps CPS = add(new BasicHuds.Cps());
    public static final Keystrokes KEYSTROKES = add(new Keystrokes());
    public static final ItemHuds.Armor ARMOR = add(new ItemHuds.Armor());
    public static final ItemHuds.Potions POTIONS = add(new ItemHuds.Potions());
    public static final ItemHuds.ItemCounter ITEM_COUNTER = add(new ItemHuds.ItemCounter());
    public static final ItemHuds.Cooldowns COOLDOWNS = add(new ItemHuds.Cooldowns());
    public static final ItemHuds.TotemTracker TOTEMS = add(new ItemHuds.TotemTracker());
    public static final BasicHuds.Combo COMBO = add(new BasicHuds.Combo());
    public static final BasicHuds.Reach REACH = add(new BasicHuds.Reach());
    public static final BasicHuds.Coords COORDS = add(new BasicHuds.Coords());
    public static final BasicHuds.Speed SPEED = add(new BasicHuds.Speed());
    public static final BasicHuds.Clock CLOCK = add(new BasicHuds.Clock());
    public static final BasicHuds.Day DAY = add(new BasicHuds.Day());
    public static final BasicHuds.Server SERVER = add(new BasicHuds.Server());
    public static final BasicHuds.Memory MEMORY = add(new BasicHuds.Memory());
    public static final BasicHuds.PackDisplay PACK = add(new BasicHuds.PackDisplay());
    public static final BasicHuds.Session SESSION = add(new BasicHuds.Session());
    public static final BasicHuds.SprintStatus SPRINT = add(new BasicHuds.SprintStatus());
    public static final com.sunclient.module.hud.Compass DIRECTION = add(new com.sunclient.module.hud.Compass());

    // PvP
    public static final Mods.LowShield LOW_SHIELD = add(new Mods.LowShield());
    public static final Mods.LowFire LOW_FIRE = add(new Mods.LowFire());
    public static final Mods.SmallTotem SMALL_TOTEM = add(new Mods.SmallTotem());
    public static final Mods.HitColor HIT_COLOR = add(new Mods.HitColor());
    public static final Mods.Particles PARTICLES = add(new Mods.Particles());

    // Visual
    public static final Crosshair CROSSHAIR = add(new Crosshair());
    public static final Mods.Highlight OUTLINE = add(new Mods.Highlight());
    public static final Mods.Daylight FULLBRIGHT = add(new Mods.Daylight());
    public static final Mods.GoldenHour TIME = add(new Mods.GoldenHour());
    public static final Mods.ClearSkies WEATHER = add(new Mods.ClearSkies());
    public static final Mods.OwnNametag NAMETAG = add(new Mods.OwnNametag());
    public static final Mods.HandView HAND = add(new Mods.HandView());

    // Utility
    public static final Mods.Telescope ZOOM = add(new Mods.Telescope());
    public static final Mods.ChatTweaks CHAT = add(new Mods.ChatTweaks());
    public static final Mods.AutoGG AUTO_GG = add(new Mods.AutoGG());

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

    /** Called once at start so the static fields above are created before the config loads. */
    public static void init() {}
}
