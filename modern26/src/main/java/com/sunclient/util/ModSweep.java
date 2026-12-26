package com.sunclient.util;

import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.NativeImage;
import com.sunclient.SunClient;
import com.sunclient.module.Module;
import com.sunclient.module.Modules;
import com.sunclient.module.Setting;
import com.sunclient.ui.ModMenuScreen;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ChatScreen;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Test only (-Dsun.modsweep=true together with -Dsunclient.autotest=true, on a copy of an instance): every Solar mod
 * by itself in a frozen test scene. Each mod gets the situation it is for (rain, F5, the tab list, a hit…), then the
 * picture with the mod off is compared with the picture with it on, so a mod that runs but does nothing is found too.
 * Writes modsweep.txt and screenshots/sweep-*.png, then quits. -Dsun.modsweep.only=id,id limits it.
 */
public final class ModSweep {
    private ModSweep() {}

    public static final boolean ON = Boolean.getBoolean("sun.modsweep");
    private static int lookTicks;
    private static final Map<String, String> ERRORS = new LinkedHashMap<>();

    /** A mod threw: remembered for the report. */
    public static void error(Module m, Throwable t) { if (ON) ERRORS.putIfAbsent(m.id, t.toString()); }

    /** What a mod needs on screen, by id: the situation, then settings that make a visible difference. */
    private static final Map<String, String> SCENE = new HashMap<>();
    private static void scene(String scene, String... ids) { for (String id : ids) SCENE.put(id, scene); }
    private static final Map<String, String> TWEAK = new HashMap<>();
    static {
        scene("back", "own_nametag", "skin_layers_3d", "wavy_capes");
        scene("sprint", "sprint_status", "toggle_sprint");
        scene("tab", "tab_editor", "nick_hider");
        scene("chat", "emoji_picker", "chat_channels");
        scene("say", "chat_timestamps", "chat");
        scene("menu", "menu_blur");
        scene("hurt", "no_hurt_cam", "damage_tint");
        scene("hitmob", "hit_color");
        scene("fire", "low_fire");
        scene("shield", "low_shield", "shield_colors", "shield_status");
        scene("totem", "small_totem");
        scene("tnt", "tnt_countdown");
        scene("potion", "shiny_pots", "potion_counter");
        scene("boss", "boss_bar");
        scene("title", "titles");
        scene("rain", "clear_weather");
        scene("night", "fullbright");
        scene("zoom", "zoom");
        scene("strafe", "momentum");
        scene("spin", "motion_blur");
        scene("side", "scoreboard");
        scene("waypoint", "waypoints");
        scene("sort", "hotbar_sorter");
        scene("none", "music", "team_view", "tier_tagger", "sun_coach", "screenshot_uploader", "recorder", "better_sounds", "particles",
                "scroll_tooltips", "view_bobbing", "fps_boost", "auto_gg", "totem_tracker", "cooldowns");
        TWEAK.put("boss_bar", "size=150"); TWEAK.put("titles", "title_size=50"); TWEAK.put("fog", "fog_distance=25");
        TWEAK.put("fov_changer", "fov=110"); TWEAK.put("tab_editor", "ping=Coloured number"); TWEAK.put("chat_channels", "show_on_every_server=true");
        TWEAK.put("damage_tint", "start_below=10,critical_below=10"); TWEAK.put("momentum", "lean=10"); TWEAK.put("menu_blur", "strength=10");
        TWEAK.put("inventory_hud", "show=Always on");
    }

    private static List<Module> mods;
    private static int index, phase, wait, settling;
    private static NativeImage off;
    private static double noise, effect;
    private static final StringBuilder report = new StringBuilder();
    private static String note = "";

    private static void cmd(Minecraft mc, String... all) { for (String c : all) mc.player.connection.sendCommand(c); }

    private static void grab(Minecraft mc, String name, java.util.function.Consumer<NativeImage> then) {
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), img -> {
            try {
                File dir = new File(mc.gameDirectory, "screenshots");
                dir.mkdirs();
                if (name != null) img.writeToFile(new File(dir, "sweep-" + name + ".png"));
            } catch (Exception e) { SunClient.LOG.error("[modsweep] screenshot", e); }
            then.accept(img);
        });
    }

    /** Share of pixels that differ clearly, in percent. */
    private static double diff(NativeImage a, NativeImage b) {
        if (a == null || a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) return -1;
        long n = 0, all = 0;
        for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) {
            int p = a.getPixel(x, y), q = b.getPixel(x, y);
            int d = Math.abs((p >> 16 & 255) - (q >> 16 & 255)) + Math.abs((p >> 8 & 255) - (q >> 8 & 255)) + Math.abs((p & 255) - (q & 255));
            if (d > 24) n++;
            all++;
        }
        return n * 100.0 / all;
    }

    private static boolean after(int ticks) {
        if (wait < ticks) { wait++; return false; }
        wait = 0;
        return true;
    }

    private static void tweak(Module m) {
        String t = TWEAK.get(m.id);
        if (t != null) for (String kv : t.split(",")) {
            String[] p = kv.split("=");
            Setting<?> s = m.setting(p[0]);
            if (s == null) { note += " no setting " + p[0]; continue; }
            s.load(p[1].matches("true|false") ? new JsonPrimitive(Boolean.valueOf(p[1])) : p[1].matches("-?[0-9.]+") ? new JsonPrimitive(Double.valueOf(p[1])) : new JsonPrimitive(p[1]));
        }
    }

    private static String sceneOf(Module m) { return SCENE.getOrDefault(m.id, "world"); }

    /** Longest wait a scene needs before its picture (rain fades in over 5 s). */
    private static int settle(String s) { return s.equals("rain") ? 110 : s.equals("back") ? 40 : s.equals("fire") ? 25 : s.equals("night") ? 20 : s.equals("title") || s.equals("boss") ? 12 : 10; }

    private static void enter(Minecraft mc, String s) {
        switch (s) {
            case "back" -> { cmd(mc, "tick unfreeze", "effect clear @s"); mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
            case "tab" -> { cmd(mc, "scoreboard objectives add sweep dummy", "scoreboard objectives setdisplay list sweep", "scoreboard players set @s sweep 5"); mc.options.keyPlayerList.setDown(true); }
            case "chat" -> mc.gui.setScreen(new ChatScreen("", false));
            case "menu" -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            case "shield" -> cmd(mc, "item replace entity @s weapon.offhand with shield");
            case "potion" -> cmd(mc, "item replace entity @s weapon.mainhand with splash_potion[potion_contents=\"strong_healing\"]");
            case "tnt" -> cmd(mc, "summon tnt ~ ~ ~4 {fuse:75}");
            case "boss" -> cmd(mc, "bossbar add sun:t \"Sweep\"", "bossbar set sun:t players @s", "bossbar set sun:t value 60");
            case "title" -> cmd(mc, "title @s times 0 2000 0", "title @s subtitle \"Subtitle\"", "title @s title \"Title\"");
            case "rain" -> cmd(mc, "tick unfreeze", "weather rain");
            case "night" -> cmd(mc, "tick unfreeze", "time set midnight");
            case "sprint" -> mc.options.keySprint.setDown(true);
            case "fire" -> cmd(mc, "tick unfreeze", "effect give @s fire_resistance infinite 0 true", "setblock ~ ~ ~ fire");
            case "strafe" -> mc.options.keyLeft.setDown(true);
            case "side" -> cmd(mc, "scoreboard objectives add side dummy", "scoreboard objectives setdisplay sidebar side", "scoreboard players set Alpha side 3", "scoreboard players set Beta side 2");
            case "waypoint" -> { var b = mc.player.blockPosition(); WaypointStore.add("Sweep", b.getX(), b.getY(), b.getZ() + 30, false); }
            case "sort" -> cmd(mc, "clear @s", "item replace entity @s hotbar.0 with stone 32", "item replace entity @s hotbar.1 with bread 3", "item replace entity @s hotbar.4 with diamond_sword", "item replace entity @s hotbar.6 with ender_pearl 4");
            default -> {}
        }
    }

    /** Things that must happen right before each picture (they fade within a second). */
    private static void moment(Minecraft mc, String s) {
        switch (s) {
            case "say" -> cmd(mc, "say sweep message", "say sweep message");
            case "hurt" -> cmd(mc, "tick unfreeze", "effect give @s instant_health 1 5 true", "damage @s 3");
            case "hitmob" -> cmd(mc, "tick unfreeze", "damage @e[type=husk,limit=1] 1");
            case "totem" -> cmd(mc, "tick unfreeze", "item replace entity @s weapon.offhand with totem_of_undying", "damage @s 1000 generic");
            case "zoom" -> com.sunclient.SunClient.ZOOM.setDown(true);
            default -> {}
        }
    }

    private static int momentTicks(String s) { return s.equals("hurt") ? 4 : s.equals("hitmob") ? 4 : s.equals("totem") ? 14 : s.equals("say") ? 6 : s.equals("zoom") ? 14 : 8; }

    private static void leave(Minecraft mc, String s) {
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.keyPlayerList.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keySprint.setDown(false);
        com.sunclient.SunClient.ZOOM.setDown(false);
        mc.gui.setScreen(null);
        switch (s) {
            case "tab" -> cmd(mc, "scoreboard objectives remove sweep");
            case "side" -> cmd(mc, "scoreboard objectives remove side");
            case "boss" -> cmd(mc, "bossbar remove sun:t");
            case "title" -> cmd(mc, "title @s clear", "title @s reset");
            case "rain" -> cmd(mc, "weather clear");
            case "night" -> cmd(mc, "time set noon");
            case "tnt" -> cmd(mc, "kill @e[type=tnt]");
            case "fire" -> cmd(mc, "setblock ~ ~ ~ water", "setblock ~ ~ ~ air");
            case "shield" -> cmd(mc, "item replace entity @s weapon.offhand with air");
            case "waypoint" -> new ArrayList<>(WaypointStore.here()).stream().filter(w -> w.name.equals("Sweep")).forEach(WaypointStore::remove);
            case "potion" -> cmd(mc, "item replace entity @s weapon.mainhand with diamond_sword[enchantments={sharpness:5}]");
            case "sort" -> gear(mc);
            case "totem", "hurt" -> cmd(mc, "effect clear @s", "effect give @s instant_health 1 5 true", "effect give @s speed infinite 0 true");
            default -> {}
        }
        if (!s.equals("totem") && !s.equals("hurt")) cmd(mc, "tick freeze");      // those need their animation to run out first
        cmd(mc, "tp @s 0.5 200 0.5 0 12");
    }

    private static void gear(Minecraft mc) {
        cmd(mc, "clear @s", "item replace entity @s hotbar.0 with diamond_sword[enchantments={sharpness:5}]", "item replace entity @s hotbar.1 with golden_apple 12",
                "item replace entity @s hotbar.2 with bow", "item replace entity @s hotbar.3 with arrow 64", "item replace entity @s hotbar.5 with ender_pearl 16",
                "item replace entity @s inventory.3 with cobblestone 64", "item replace entity @s armor.head with diamond_helmet",
                "item replace entity @s armor.chest with iron_chestplate", "item replace entity @s armor.legs with iron_leggings", "item replace entity @s armor.feet with golden_boots");
    }

    /** One client tick in the world; called by AutoTest once it is loaded. */
    public static void tick(Minecraft mc) {
        if (mc.player == null) return;
        switch (phase) {
            case 0 -> {
                String only = System.getProperty("sun.modsweep.only", "");
                mods = new ArrayList<>();
                for (Module m : Modules.all()) {
                    m.setEnabled(false);
                    if (only.isEmpty() || ("," + only + ",").contains("," + m.id + ",")) mods.add(m);
                }
                mc.options.damageTiltStrength().set(1.0);
                for (com.sunclient.module.HudModule h : Modules.huds()) { h.hidden = false; h.locked = false; }
                com.sunclient.config.ClientSettings.get().cape = "dawn";
                mc.player.getInventory().setSelectedSlot(0);
                cmd(mc, "gamemode survival", "difficulty easy", "time set noon", "weather clear",
                        "gamerule spawn_mobs false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule send_command_feedback false",
                        "kill @e[type=!player]", "fill -8 199 -8 8 199 90 grass_block", "fill -8 200 -8 8 210 24 air", "tp @s 0.5 200 0.5 0 12",
                        "setblock 0 200 3 crafting_table", "setblock 3 200 6 enchanting_table", "effect give @s speed infinite 0 true",
                        "summon husk 2.5 200 5.5 {NoAI:1b,Silent:1b,equipment:{head:{id:iron_helmet,count:1},mainhand:{id:shield,count:1}}}",
                        "summon item -1.5 200 3.5 {Item:{id:diamond,count:5},PickupDelay:32767,Age:-32768,NoGravity:1b}");
                gear(mc);
                phase = 1;
            }
            case 1 -> {
                if (!after(60)) return;
                cmd(mc, "tick freeze");
                for (String bad : com.sunclient.module.Sections.mistakes(Modules.all())) report.append("SECTIONS ").append(bad).append('\n');
                report.append("mod\tname\tscene\tnoise %\tchanged %\tresult\n");
                phase = 2;
            }
            case 2 -> {
                if (index >= mods.size()) { phase = 9; return; }
                if (!after(12)) return;
                if (index > 0 && (sceneOf(mods.get(index - 1)).equals("totem") || sceneOf(mods.get(index - 1)).equals("hurt")) && settling++ < 5) return;
                settling = 0;
                if (!sceneOf(mods.get(index)).equals("fire")) cmd(mc, "tick freeze");
                note = "";
                mc.gui.hud.getChat().clearMessages(false);
                Module m = mods.get(index);
                enter(mc, sceneOf(m));
                phase = 3;
            }
            case 3 -> { // the scene with the mod off, twice (the difference between the two is noise)
                Module m = mods.get(index);
                String s = sceneOf(m);
                if (s.equals("spin")) mc.player.setYRot(mc.player.getYRot() + 6);
                if (!after(settle(s))) return;
                moment(mc, s);
                phase = 4;
            }
            case 4 -> {
                String s = sceneOf(mods.get(index));
                if (s.equals("spin")) mc.player.setYRot(mc.player.getYRot() + 6);
                if (!after(momentTicks(s))) return;
                grab(mc, "off-" + mods.get(index).id, img -> { if (off != null) off.close(); off = img; });
                phase = 5;
            }
            case 5 -> {
                Module m = mods.get(index);
                String s = sceneOf(m);
                if (s.equals("spin")) mc.player.setYRot(mc.player.getYRot() + 6);
                if (!after(s.equals("hurt") || s.equals("hitmob") || s.equals("totem") ? 45 : 4)) return;
                if (s.equals("zoom")) com.sunclient.SunClient.ZOOM.setDown(false);
                grab(mc, null, img -> { noise = diff(off, img); img.close(); });
                if (m instanceof com.sunclient.module.mods.Skybeat k && System.getProperty("sun.testtrack") != null) { k.lyrics.set(true); k.testSky(); }
                try { tweak(m); m.setEnabled(true); } catch (RuntimeException x) { error(m, x); SunClient.LOG.error("[modsweep] enabling {}", m.id, x); }
                if (s.equals("chat")) mc.gui.setScreen(new ChatScreen("", false));
                moment(mc, s);
                if (s.equals("sort")) Modules.SUNDIAL.sort();
                phase = 6;
            }
            case 6 -> {
                Module m = mods.get(index);
                String s = sceneOf(m);
                if (s.equals("spin")) mc.player.setYRot(mc.player.getYRot() + 6);
                if (System.getProperty("sun.testtrack") != null && m.id.equals("skybeat") && lookTicks % 40 == 30) {
                    SunClient.LOG.info("[lyrics] picture {} at {}s", lookTicks, (float) com.sunclient.util.NowPlaying.position());
                    grab(mc, "lyrics-" + lookTicks, NativeImage::close);
                }
                if (System.getProperty("sun.testtrack") != null && m.id.equals("skybeat") && ++lookTicks == 70) mc.player.setYRot(90);      // lyrics test: the next line has to come along
                if (!after(System.getProperty("sun.testtrack") != null && m.id.equals("skybeat") ? 240 : momentTicks(s) + (s.equals("world") || s.equals("back") ? 14 : 0))) return;
                if (s.equals("sort")) {
                    var inv = mc.player.getInventory();
                    boolean ok = inv.getItem(0).is(net.minecraft.world.item.Items.DIAMOND_SWORD) && inv.getItem(1).is(net.minecraft.world.item.Items.ENDER_PEARL)
                            && inv.getItem(2).is(net.minecraft.world.item.Items.BREAD) && inv.getItem(3).is(net.minecraft.world.item.Items.STONE);
                    note += ok ? " sorted correctly" : " NOT SORTED: " + inv.getItem(0) + "," + inv.getItem(1) + "," + inv.getItem(2) + "," + inv.getItem(3);
                }
                grab(mc, "mod-" + m.id, img -> { effect = diff(off, img); img.close(); });
                phase = 7;
            }
            case 7 -> {
                if (!after(4)) return;
                Module m = mods.get(index);
                leave(mc, sceneOf(m));
                mc.gui.setScreen(new ModMenuScreen(null, m));
                phase = 8;
            }
            case 8 -> {
                if (!after(14)) return;
                Module m = mods.get(index);
                grab(mc, "opt-" + m.id, NativeImage::close);
                mc.gui.setScreen(null);
                try { m.setEnabled(false); m.resetSettings(); } catch (RuntimeException x) { error(m, x); }
                String err = ERRORS.get(m.id), s = sceneOf(m);
                String result = err != null ? "ERROR " + err : s.equals("none") ? "runs (nothing to see in this scene)"
                        : effect > noise * 1.5 + 0.02 ? "works" : "NO VISIBLE CHANGE";
                String line = String.format(java.util.Locale.ROOT, "%s\t%s\t%s\t%.2f\t%.2f\t%s%s", m.id, m.name, s, noise, effect, result, note);
                report.append(line).append('\n');
                SunClient.LOG.info("[modsweep] {}", line);
                index++;
                phase = 2;
            }
            default -> {
                try (FileWriter w = new FileWriter(new File(mc.gameDirectory, "modsweep.txt"))) { w.write(report.toString()); }
                catch (Exception e) { SunClient.LOG.error("[modsweep] report", e); }
                phase = 10;
                mc.stop();
            }
        }
    }
}
