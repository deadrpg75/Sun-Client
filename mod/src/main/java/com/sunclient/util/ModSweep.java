package com.sunclient.util;

import com.sunclient.SunClient;
import com.sunclient.event.EventBus;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.event.TickEvent;
import com.sunclient.gui.ModMenuScreen;
import com.sunclient.gui.SunMainMenu;
import com.sunclient.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ScreenShotHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Test only, active with -Dsun.modsweep=true (run on a copy of an instance): every Solar mod on its own in a
 * flat test world with mobs, armour, items and effects. For each mod: FPS with it on (vs. all mods off),
 * listener errors, a screenshot of the world and of its options page. Then all mods together. Writes
 * modsweep.txt and screenshots/sweep-*.png into the instance, then quits.
 * -Dsun.modsweep.pics=true gives every mod a scene that shows what it does and saves off/on pictures instead of FPS.
 * -Dsun.modsweep.only=id,id limits it to those mods; -Dsun.modsweep.ms=N sets the FPS window (default 2500).
 */
public final class ModSweep {
    public static boolean enabled() { return Boolean.getBoolean("sun.modsweep"); }

    private final Minecraft mc = Minecraft.getMinecraft();
    private final long window = Long.getLong("sun.modsweep.ms", 2500L);
    private final List<Module> mods = new ArrayList<Module>();
    private final Map<String, List<String>> errors = new LinkedHashMap<String, List<String>>();
    private final StringBuilder report = new StringBuilder();
    private volatile String current = "(none)";
    private int phase, index, frames, counted;
    private long t0, since;

    /** Milliseconds since the current step started (waits are by time: the frame rate is in the thousands). */
    private long ms() { return (System.nanoTime() - since) / 1000000L; }
    private void restart() { since = System.nanoTime(); frames = 0; }
    private double baseline;

    public ModSweep() {
        EventBus.testErrors = t -> {
            List<String> l = errors.get(current);
            if (l == null) errors.put(current, l = new ArrayList<String>());
            String s = t.toString();
            if (!l.contains(s)) {
                l.add(s);
                SunClient.LOG.error("ModSweep: error with " + current, t);
            }
        };
    }

    private void shot(String name) {
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sweep-" + name + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    /** Counts frames for the FPS window; true once it is over (fps in {@link #lastFps}). */
    private double lastFps;
    private boolean measure() {
        if (counted == 0) t0 = System.nanoTime();
        counted++;
        long dt = System.nanoTime() - t0;
        if (dt < window * 1000000L) return false;
        lastFps = (counted - 1) * 1e9 / dt;
        counted = 0;
        return true;
    }

    private static final boolean PICS = Boolean.getBoolean("sun.modsweep.pics");
    private boolean offShot;

    private void cmd(String... c) { for (String x : c) mc.thePlayer.sendChatMessage("/" + x); }
    private void key(net.minecraft.client.settings.KeyBinding k, boolean down) {
        net.minecraft.client.settings.KeyBinding.setKeyBindState(k.getKeyCode(), down);
    }
    private static boolean in(String id, String... list) { for (String x : list) if (x.equals(id)) return true; return false; }

    /** Sets up what a mod reacts to. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void scene(Module m) {
        String id = m.getId();
        for (com.sunclient.module.setting.Setting<?> x : m.getSettings()) {
            String k = id + "." + x.getId();
            if (k.equals("fog_customizer.fog_distance") || k.equals("fog_customizer.fog_end")) ((com.sunclient.module.setting.Setting) x).set(25.0);
            if (k.startsWith("chat_channels.") && x.get() instanceof Boolean) ((com.sunclient.module.setting.Setting) x).set(true);
        }
        mc.thePlayer.inventory.currentItem = id.equals("shiny_pots") ? 4 : 0;
        if (in(id, "fullbright")) cmd("time set 18000");
        if (in(id, "low_fire")) cmd("setblock ~ ~-1 ~ netherrack", "setblock ~ ~ ~ fire", "gamemode 0");
        if (in(id, "titles")) cmd("title @p times 0 200 0", "title @p subtitle {\"text\":\"Subtitle\"}", "title @p title {\"text\":\"Title\"}");
        if (in(id, "scoreboard")) cmd("scoreboard objectives add side dummy Side", "scoreboard objectives setdisplay sidebar side", "scoreboard players set Alpha side 3", "scoreboard players set Beta side 1");
        if (in(id, "tab_editor", "nick_hider", "tier_tagger")) cmd("scoreboard objectives add tab dummy", "scoreboard objectives setdisplay list tab");
        if (in(id, "glint_colorizer")) cmd("enchant @p 16 5");
        if (in(id, "tnt_countdown")) cmd("summon PrimedTnt ~ ~ ~5 {Fuse:200}");
        if (in(id, "target_crosshair", "waila", "pvp_info", "hitboxes")) cmd("summon Pig ~ ~ ~2 {NoAI:1,CustomName:\"near\"}");
        if (in(id, "chat_timestamps", "chat_tweaks", "nick_hider")) mc.thePlayer.sendChatMessage("hello from the sweep");
        if (in(id, "skin_layers_3d", "wavy_capes")) mc.gameSettings.thirdPersonView = 1;
        if (in(id, "menu_blur", "hotbar_sorter", "scrollable_tooltips")) mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(mc.thePlayer));
        if (in(id, "emoji_picker", "chat_channels")) mc.displayGuiScreen(new net.minecraft.client.gui.GuiChat());
        if (in(id, "pack_organizer")) mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreenResourcePacks(null));
    }

    /** What has to be held or repeated every frame for the scene. */
    private void hold() {
        String id = current;
        if (in(id, "damage_tint")) { mc.thePlayer.setHealth(2); mc.thePlayer.capabilities.isCreativeMode = false; }
        if (in(id, "hit_color")) for (Object o : mc.theWorld.loadedEntityList)
            if (o instanceof net.minecraft.entity.EntityLivingBase && o != mc.thePlayer) ((net.minecraft.entity.EntityLivingBase) o).hurtTime = 10;
        if (in(id, "no_hurt_cam")) { mc.thePlayer.hurtTime = 8; mc.thePlayer.maxHurtTime = 10; mc.thePlayer.attackedAtYaw = 0; }
        if (in(id, "boss_bar")) { net.minecraft.entity.boss.BossStatus.bossName = "Test Boss"; net.minecraft.entity.boss.BossStatus.healthScale = 0.6f; net.minecraft.entity.boss.BossStatus.statusBarTime = 100; }
        if (in(id, "momentum", "view_bobbing")) key(mc.gameSettings.keyBindLeft, true);
        if (in(id, "toggle_sprint")) mc.thePlayer.setSprinting(true);
        if (in(id, "tab_editor", "nick_hider", "tier_tagger")) key(mc.gameSettings.keyBindPlayerList, true);
        if (in(id, "zoom")) for (net.minecraft.client.settings.KeyBinding k : mc.gameSettings.keyBindings) {
            String d = k.getKeyDescription().toLowerCase(java.util.Locale.ROOT);
            if ((d.contains("zoom") || d.contains("telescope")) && !d.contains("of.key")) key(k, true);
        }
        if (in(id, "motion_blur")) { float y = (System.nanoTime() / 1000000L) % 3600 / 5f; mc.thePlayer.rotationYaw = y; mc.thePlayer.prevRotationYaw = y; }
        if (in(id, "block_outline")) { mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = -45; mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 25; }
        if (in(id, "target_crosshair", "waila", "pvp_info")) mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 32;
    }

    private void endScene(String id) {
        mc.displayGuiScreen(null);
        mc.gameSettings.thirdPersonView = 0;
        for (net.minecraft.client.settings.KeyBinding k : mc.gameSettings.keyBindings) key(k, false);
        if (in(id, "fullbright")) cmd("time set 6000");
        if (in(id, "low_fire")) cmd("setblock ~ ~ ~ air", "gamemode 1");
        if (in(id, "titles")) cmd("title @p clear");
        if (in(id, "scoreboard")) cmd("scoreboard objectives remove side");
        if (in(id, "tab_editor", "nick_hider", "tier_tagger")) cmd("scoreboard objectives remove tab");
        if (in(id, "tnt_countdown")) cmd("kill @e[type=PrimedTnt]");
        if (in(id, "target_crosshair", "waila", "pvp_info", "hitboxes")) cmd("kill @e[type=Pig,name=near]");
        if (in(id, "momentum", "view_bobbing")) cmd("tp @p " + homeX + " " + homeY + " " + homeZ);
        if (in(id, "damage_tint")) { mc.thePlayer.setHealth(20); mc.thePlayer.capabilities.isCreativeMode = true; }
        net.minecraft.entity.boss.BossStatus.statusBarTime = 0;
    }
    private double homeX, homeY, homeZ;

    private void look() {
        if (mc.thePlayer == null) return;
        boolean sky = current.equals("skybeat") || current.equals("time_changer") || current.equals("clear_weather");
        float pitch = sky ? -25 : 8;
        mc.thePlayer.rotationYaw = 0;
        mc.thePlayer.rotationPitch = pitch;
        mc.thePlayer.prevRotationYaw = 0;
        mc.thePlayer.prevRotationPitch = pitch;
        if (PICS && phase == 3) hold();
        // lyrics test: look elsewhere, the next line has to come along
        if (System.getProperty("sun.testtrack") != null && "skybeat".equals(current) && !optOpen && ms() > 3500) mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = 90;
    }

    private void addError(String e) {
        List<String> l = errors.get(current);
        if (l == null) errors.put(current, l = new ArrayList<String>());
        l.add(e);
    }

    private void line(String s) {
        report.append(s).append('\n');
        SunClient.LOG.info("ModSweep: {}", s);
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (inside) {                                   // a screen change or mod toggle drew a frame inside this step
            if (reentered++ < 5) SunClient.LOG.warn("ModSweep: render tick inside a step ({}, phase {}, frames {})", current, phase, frames);
            return;
        }
        inside = true;
        try { step(); } finally { inside = false; }
    }

    private boolean inside;
    private int rebased = -1;
    private boolean optOpen;
    private boolean sceneUp, said;
    private int reentered;

    private void step() {
        switch (phase) {
            case 0: {                                   // title screen → all mods off → flat creative world
                if (!(mc.currentScreen instanceof SunMainMenu)) { since = System.nanoTime(); return; }
                if (ms() < 3000) return;
                String only = System.getProperty("sun.modsweep.only", "");
                for (Module m : SunClient.modules.all()) {
                    m.setEnabled(false);
                    if (only.isEmpty() || ("," + only + ",").contains("," + m.getId() + ",")) mods.add(m);
                }
                mc.gameSettings.pauseOnLostFocus = false;   // the test window is never focused
                mc.displayGuiScreen(null);
                net.minecraft.world.WorldSettings ws = new net.minecraft.world.WorldSettings(1201L,
                        net.minecraft.world.WorldSettings.GameType.CREATIVE, false, false, net.minecraft.world.WorldType.FLAT);
                ws.enableCommands();
                mc.launchIntegratedServer("sun-modsweep", "Sun Mod Sweep", ws);
                phase = 1; restart();
                return;
            }
            case 1: {                                   // world loaded: build the scene
                if (mc.theWorld == null || mc.thePlayer == null) { since = System.nanoTime(); return; }
                if (ms() < 2000) return;
                String[] cmds = {
                        "/time set 6000", "/weather clear", "/gamerule doDaylightCycle false", "/gamerule doMobSpawning false",
                        "/replaceitem entity @p slot.armor.head diamond_helmet", "/replaceitem entity @p slot.armor.chest iron_chestplate",
                        "/replaceitem entity @p slot.armor.legs chainmail_leggings", "/replaceitem entity @p slot.armor.feet golden_boots",
                        "/replaceitem entity @p slot.hotbar.0 diamond_sword", "/replaceitem entity @p slot.hotbar.1 golden_apple 12",
                        "/replaceitem entity @p slot.hotbar.2 bow", "/replaceitem entity @p slot.hotbar.3 arrow 64",
                        "/replaceitem entity @p slot.hotbar.4 potion 3 16421", "/replaceitem entity @p slot.hotbar.5 ender_pearl 16",
                        "/replaceitem entity @p slot.hotbar.6 cobblestone 64", "/replaceitem entity @p slot.hotbar.7 water_bucket",
                        "/effect @p 1 99999 1 true", "/effect @p 5 99999 0 true", "/effect @p 12 99999 0 true",
                        "/summon Zombie ~1 ~ ~5 {NoAI:1,CustomName:\"Target\",CustomNameVisible:1,Equipment:[{id:iron_sword},{},{},{id:iron_chestplate},{id:iron_helmet}]}",
                        "/summon Skeleton ~-2 ~ ~6 {NoAI:1}", "/summon ArmorStand ~3 ~ ~4", "/summon Pig ~-3 ~ ~3 {NoAI:1}",
                        "/summon Item ~0 ~1 ~3 {Item:{id:diamond,Count:5}}", "/summon Item ~1 ~1 ~3 {Item:{id:golden_apple,Count:1}}",
                        "/setblock ~2 ~ ~2 chest", "/setblock ~-1 ~ ~2 enchanting_table", "/setblock ~0 ~ ~8 glass",
                };
                for (String c : cmds) mc.thePlayer.sendChatMessage(c);
                phase = 2; restart();
                return;
            }
            case 2: {                                   // settle (chunks, mobs), then the baseline (all mods off)
                look();
                if (ms() < (PICS ? 4000 : 8000)) return;
                homeX = mc.thePlayer.posX; homeY = mc.thePlayer.posY; homeZ = mc.thePlayer.posZ;
                if (frames++ == 0) { mc.ingameGUI.getChatGUI().clearChatMessages(); counted = 0; }
                if (!measure()) return;
                baseline = lastFps;
                shot("baseline");
                line(String.format("baseline (all Solar mods off): %.0f FPS", baseline));
                for (String bad : com.sunclient.module.Sections.mistakes(SunClient.modules.all())) line("SECTIONS " + bad);
                line("mod\tname\tFPS\tvs baseline\terrors");
                phase = 3; index = 0; restart();
                return;
            }
            case 3: {                                   // one mod at a time: on → warm up → FPS → screenshot → options page
                if (index >= mods.size()) { phase = 4; restart(); return; }
                Module m = mods.get(index);
                look();
                if (!PICS && index > 0 && index % 8 == 0 && rebased != index && !optOpen) {      // FPS drifts (heat, other apps): fresh baseline
                    current = "(baseline)";
                    if (frames++ == 0) counted = 0;
                    if (ms() < 3000 || !measure()) return;
                    baseline = lastFps;
                    line(String.format("baseline again: %.0f FPS", baseline));
                    rebased = index; restart();
                    return;
                }
                if (frames == 0) {
                    current = m.getId();
                    counted = 0;
                    if (PICS && !offShot) {                    // first the scene without the mod
                        if (!sceneUp) { sceneUp = true; scene(m); since = System.nanoTime(); }
                        if (ms() < 700) return;
                        shot("off-" + m.getId());
                        offShot = true; since = System.nanoTime();
                    }
                    if (m instanceof com.sunclient.module.mods.Performance)    // the test window is never focused
                        ((com.sunclient.module.mods.Performance) m).unfocusedFps.set(0.0);
                    if (m instanceof com.sunclient.module.mods.Skybeat) {      // no music in a test run: a fixed palette
                        ((com.sunclient.module.mods.Skybeat) m).theme.set("Sunset");
                        ((com.sunclient.module.mods.Skybeat) m).style.set("Aurora");
                        if (System.getProperty("sun.testtrack") != null) {
                            ((com.sunclient.module.mods.Skybeat) m).lyrics.set(true);
                            ((com.sunclient.module.mods.Skybeat) m).testSky();
                        }
                    }
                    try { m.setEnabled(true); }
                    catch (RuntimeException x) { addError("enable: " + x); SunClient.LOG.error("ModSweep: enabling " + current, x); }
                }
                frames++;
                if (!optOpen) {
                    if (ms() < (System.getProperty("sun.testtrack") != null && m.getId().equals("skybeat") ? 12000 : PICS ? 900 : 3000)) return;              // warm up (textures, caches; Forge renders a burst of empty frames after a menu closes)
                    if (!PICS && !measure()) return;
                    if (PICS && !said && in(m.getId(), "chat_timestamps", "chat_tweaks")) { said = true; mc.thePlayer.sendChatMessage("sent with the mod on"); since = System.nanoTime(); return; }
                    said = false;
                    shot("mod-" + m.getId());
                    if (PICS) endScene(m.getId());
                    double fps = lastFps;
                    List<String> errs = errors.get(m.getId());
                    line(String.format("%s\t%s\t%.0f\t%+.1f%%\t%s", m.getId(), m.getName(), fps, (fps / baseline - 1) * 100,
                            errs == null ? "" : String.join(" | ", errs)));
                    try { mc.displayGuiScreen(new ModMenuScreen(null, m)); }
                    catch (RuntimeException x) { addError("options: " + x); SunClient.LOG.error("ModSweep: options of " + current, x); }
                    optOpen = true; since = System.nanoTime();
                    return;
                }
                if (ms() < (PICS ? 700 : 1500)) return;                 // options page fades in
                shot("opt-" + m.getId());
                mc.displayGuiScreen(null);
                try { m.setEnabled(false); } catch (RuntimeException x) { SunClient.LOG.error("ModSweep: disabling " + current, x); }
                optOpen = offShot = sceneUp = false;
                index++; restart();
                return;
            }
            case 4: {                                   // everything together
                look();
                if (frames == 0) {
                    current = "(all mods)";
                    for (Module m : mods) try { m.setEnabled(true); } catch (RuntimeException ignored) {}
                    if (com.sunclient.module.mods.Performance.INSTANCE != null) com.sunclient.module.mods.Performance.INSTANCE.unfocusedFps.set(0.0);
                }
                frames++;
                if (ms() < 3000) return;
                if (!measure()) return;
                shot("all");
                List<String> errs = errors.get("(all mods)");
                line(String.format("all mods on: %.0f FPS (%+.1f%%)%s", lastFps, (lastFps / baseline - 1) * 100,
                        errs == null ? "" : "  errors: " + String.join(" | ", errs)));
                for (Module m : mods) try { m.setEnabled(false); } catch (RuntimeException ignored) {}
                try {
                    Writer w = new OutputStreamWriter(new FileOutputStream(new File(mc.mcDataDir, "modsweep.txt")), "UTF-8");
                    w.write(report.toString());
                    w.close();
                } catch (Exception x) { SunClient.LOG.error("ModSweep: report", x); }
                EventBus.testErrors = null;
                phase = 5;
                mc.shutdown();
                return;
            }
            default:
        }
    }
}
