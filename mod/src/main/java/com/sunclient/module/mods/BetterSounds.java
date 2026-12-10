package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.NumberSetting;

/** Volume per kind of sound (hits, footsteps, explosions...): 0 mutes, up to 200%. Hook: MixinBetterSounds. */
public class BetterSounds extends Module {
    public static BetterSounds INSTANCE;
    public final NumberSetting hits = add(new NumberSetting("Hits and hurt", 100, 0, 200, 5, "%"));
    public final NumberSetting bow = add(new NumberSetting("Bow and arrows", 100, 0, 200, 5, "%"));
    public final NumberSetting steps = add(new NumberSetting("Footsteps", 100, 0, 200, 5, "%"));
    public final NumberSetting blocks = add(new NumberSetting("Breaking and placing", 100, 0, 200, 5, "%"));
    public final NumberSetting explosions = add(new NumberSetting("Explosions", 100, 0, 200, 5, "%"));
    public final NumberSetting pickup = add(new NumberSetting("Item pickup and XP", 100, 0, 200, 5, "%"));
    public final NumberSetting eating = add(new NumberSetting("Eating and drinking", 100, 0, 200, 5, "%"));
    public final NumberSetting weather = add(new NumberSetting("Rain and thunder", 100, 0, 200, 5, "%"));
    public final NumberSetting mobs = add(new NumberSetting("Mobs", 100, 0, 200, 5, "%"));
    public final NumberSetting other = add(new NumberSetting("Everything else", 100, 0, 200, 5, "%"));

    public BetterSounds() {
        super("Better Sounds", "Set the volume of hits, footsteps, explosions, rain and more", Category.MODS, false);
        withId("better_sounds");
        INSTANCE = this;
    }

    /** Volume factor for a sound path (1.8.9 names like "game.player.hurt", "step.stone"). */
    public static float factor(String path) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || path == null) return 1;
        BetterSounds b = INSTANCE;
        NumberSetting s;
        if (path.startsWith("game.player.hurt") || path.startsWith("game.player.die") || path.equals("random.successful_hit") || path.startsWith("damage.")) s = b.hits;
        else if (path.startsWith("random.bow") || path.startsWith("random.bowhit")) s = b.bow;
        else if (path.startsWith("step.") || path.startsWith("game.player.swim") || path.startsWith("game.neutral.swim")) s = b.steps;
        else if (path.startsWith("dig.")) s = b.blocks;
        else if (path.startsWith("random.explode") || path.startsWith("game.tnt")) s = b.explosions;
        else if (path.startsWith("random.pop") || path.startsWith("random.orb") || path.startsWith("random.levelup")) s = b.pickup;
        else if (path.startsWith("random.eat") || path.startsWith("random.drink") || path.startsWith("random.burp")) s = b.eating;
        else if (path.startsWith("ambient.weather")) s = b.weather;
        else if (path.startsWith("mob.")) s = b.mobs;
        else s = b.other;
        return s.getFloat() / 100f;
    }
}
