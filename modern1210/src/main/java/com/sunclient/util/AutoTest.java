package com.sunclient.util;

import com.sunclient.SunClient;
import com.sunclient.ui.*;
import com.sunclient.mixin.CreateWorldScreenAccess;
import com.sunclient.module.Presets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Unattended test run, for checking a build without anyone at the keyboard:
 *   -Dsunclient.autotest=true      screenshots of the title screen, Solar Mods, kits, the HUD editor, a world with
 *                                  every kit's HUD, then an FPS bench (forward / ground / sky), results in
 *                                  sunclient-bench.txt, then quits.
 *   -Dsunclient.autotest.bench=N   seconds per bench view (default 10)
 *   -Dsunclient.autotest.kits=false skips the per-kit screenshots
 */
public final class AutoTest {
    private AutoTest() {}

    private static final boolean ON = Boolean.getBoolean("sunclient.autotest");
    private static int step, wait;
    private static com.sunclient.ui.SolarSprint sprintTest;
    private static com.sunclient.ui.FlappyBlocks flappyTest;
    private static com.sunclient.ui.PartyGame partyTest;
    private static final com.sunclient.module.Module[] TEST_MODS = {com.sunclient.module.Modules.WAYPOINTS, com.sunclient.module.Modules.BIOME,
            com.sunclient.module.Modules.HEIGHT_LIMIT, com.sunclient.module.Modules.POTION_COUNTER, com.sunclient.module.Modules.NAMETAG};
    private static boolean[] testWas;
    private static final java.util.List<WaypointStore.Waypoint> testWps = new java.util.ArrayList<>();
    private static long stepStart;
    private static final List<Integer> samples = new ArrayList<>();
    private static final StringBuilder report = new StringBuilder();
    private static final String WORLD = "Sun Client Bench";
    private static int kitIndex, screenIndex;
    private static final String[] SCREEN_NAMES = {"02_solarium", "03_pass", "04_market", "05_friends", "06_settings_hub",
            "07_solar_settings", "08_mods_hub", "09_solar_mods", "10_mod_settings", "11_hud_editor", "12_fabric_mods", "13_options",
            "14_market_pick", "15_solarium_themes", "17_keybinds", "18_worlds", "19_language", "16_market_other", "20_keybinds_other", "21_worlds_other", "22_lobby_other", "23_find_lyrics", "24_find_setting", "25_video_back", "26_end"};

    private static net.minecraft.client.gui.screens.Screen screen(int i) {
        SunLobby lobby = new SunLobby();
        switch (i) {
            case 0: return lobby.show(1);
            case 1: return lobby.show(2);
            case 2: return lobby.show(3);
            case 3: return lobby.show(4);
            case 4: return HubScreen.settings(lobby);
            case 5: if (Boolean.getBoolean("sunclient.autotest.video")) return new com.sunclient.ui.VideoScreen(lobby, null);
                return new SunSettingsScreen(lobby).scrollTo(Integer.getInteger("sunclient.autotest.settingsScroll", 9999));   // default: the Keybinds section at the end
            case 6: return HubScreen.mods(lobby);
            case 7: return new ModMenuScreen(lobby);
            case 8: com.sunclient.ui.KeyCapture.listen(com.sunclient.module.Modules.ZOOM.key);   // a key pill listening
                    return new ModMenuScreen(lobby, com.sunclient.module.Modules.ZOOM);
            case 9: return new HudEditorScreen(lobby);
            case 10: return new FabricModsScreen(lobby);
            case 11: return new net.minecraft.client.gui.screens.options.OptionsScreen(lobby, Minecraft.getInstance().options);
            case 12: return lobby.show(3).select("shop:Ember Cape");
            case 13: return lobby.show(1).category(1);
            case 14: SunClient.LOG.info("[autotest] chords: {}", com.sunclient.hooks.Chords.selfTest());
            case 18: return new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(lobby, Minecraft.getInstance().options);
            case 15: case 19: return new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(lobby);
            case 16: return new net.minecraft.client.gui.screens.options.LanguageSelectScreen(lobby, Minecraft.getInstance().options, Minecraft.getInstance().getLanguageManager());
            case 20: return lobby.show(0);
            case 21: return typed(new com.sunclient.ui.ModMenuScreen(null), "lyrics");
            case 22: return typed(new com.sunclient.ui.SunSettingsScreen(null), "retina");
            case 23: {              // "Quality presets" in Minecraft's video menu, then Back: it must end in that menu
                net.minecraft.client.Minecraft m = net.minecraft.client.Minecraft.getInstance();
                net.minecraft.client.gui.screens.Screen menu = new net.minecraft.client.gui.screens.options.VideoSettingsScreen(null, m, m.options);
                net.minecraft.client.gui.screens.Screen page = com.sunclient.ui.VideoScreen.presetsFrom(menu);
                net.minecraft.client.gui.screens.Screen back = com.sunclient.ui.VideoScreen.instead(menu, page);
                com.sunclient.SunClient.LOG.info("[autotest] video settings, Back leaves: {}", back == menu);
                return page;
            }
            default: com.sunclient.ui.Theme.apply(com.sunclient.ui.Theme.LIGHT ? "Sunset" : "Sunrise"); return lobby.show(3).category(4);
        }
    }

    /** A page with this typed into its search. */
    private static net.minecraft.client.gui.screens.Screen typed(net.minecraft.client.gui.screens.Screen page, String text) {
        try {
            java.lang.reflect.Field f = page.getClass().getDeclaredField("query");
            f.setAccessible(true);
            f.set(page, text);
            if (page instanceof com.sunclient.ui.ModMenuScreen) {          // the list, not the mod that was open last
                f = page.getClass().getDeclaredField("open");
                f.setAccessible(true);
                f.set(page, null);
            }
        } catch (ReflectiveOperationException e) { com.sunclient.SunClient.LOG.warn("[autotest] {}", e.toString()); }
        return page;
    }

    public static void started(Minecraft mc) {
        HiddenWindow.stayInBackground();
        if (!ON) return;
        mc.options.pauseOnLostFocus = false;
        mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);   // no AFK frame cap while nobody touches it
        SunClient.LOG.info("[autotest] starting: framebuffer {}x{}, window {}x{}, GUI scale {}", mc.getWindow().getWidth(), mc.getWindow().getHeight(),
                mc.getWindow().getScreenWidth(), mc.getWindow().getScreenHeight(), mc.getWindow().getGuiScale());
    }

    private static int savedFov = 70;

    private static void NowPlaying_test() {
        com.sunclient.util.NowPlaying.Track t = new com.sunclient.util.NowPlaying.Track();
        t.app = "Spotify"; t.state = "playing"; t.title = "Golden Hour Drive"; t.artist = "Sun Client"; t.album = "Skybeat Sessions";
        t.id = "test"; t.duration = 214; t.position = 63;
        com.sunclient.util.NowPlaying.testTrack(t);
    }

    private static String late;

    /** VulkanMod clears the picture before the ticks: with it the screenshot waits for the end of the frame. */
    public static void frameDone() {
        if (late == null) return;
        String name = late;
        late = null;
        grab(Minecraft.getInstance(), name);
    }

    static void shot(Minecraft mc, String name) {
        if (com.sunclient.hooks.RetinaSwitch.VULKAN) late = name; else grab(mc, name);
    }

    private static void grab(Minecraft mc, String name) {
        File dir = new File(mc.gameDirectory, "screenshots");
        dir.mkdirs();
        Screenshot.grab(mc.gameDirectory, "sunclient-" + name + ".png", mc.getMainRenderTarget(), 1, c -> {});
        SunClient.LOG.info("[autotest] screenshot {}", name);
    }

    private static String[] lookWas;

    private static boolean after(int ticks) {
        if (wait < ticks) { wait++; return false; }
        wait = 0;
        return true;
    }

    public static void tick(Minecraft mc) {
        if (!ON) return;
        if (ModSweep.ON && step == 9) { ModSweep.tick(mc); return; }
        if (LiveTest.ON && mc.level != null) { LiveTest.tick(mc); return; }
        if (LiveTest.ON && step == 1) step = 5;
        if (BrowseTest.ON && (step == 1 || com.sunclient.net.BrowseFlow.on())) { BrowseTest.tick(mc); return; }
        if (ModSweep.ON && step == 1) step = 5;
        if (ShaderBench.ON && step == 1) step = 5;
        if (ShaderBench.ON && step == 9) { ShaderBench.tick(mc); return; }
        switch (step) {
            case 0: { // the lobby (first starts show the accessibility screen before it)
                boolean lobby = mc.screen instanceof SunLobby || mc.screen instanceof TitleScreen;
                if (!lobby && mc.getOverlay() == null && mc.screen != null && wait > 40) {
                    mc.options.onboardAccessibility = false;
                    mc.options.save();
                    mc.setScreen(new TitleScreen());
                }
                if (lobby) { if (after(60)) { shot(mc, "01_lobby"); step++; } }
                else if (mc.getOverlay() == null) wait++;
                break;
            }
            case 1: { // every menu, one screenshot each
                if (!after(screenIndex == 0 ? 2 : 25)) break;
                if (screenIndex > 0) shot(mc, SCREEN_NAMES[screenIndex - 1]);
                if (screenIndex >= SCREEN_NAMES.length) {
                    if (Boolean.getBoolean("sunclient.autotest.sprint")) { step = 80; break; }
                    if (Boolean.getBoolean("sunclient.autotest.menusOnly")) { mc.stop(); break; }
                    step = 5;
                    break;
                }
                mc.setScreen(screen(screenIndex++));
                break;
            }
            case 5: // into a world: the bench world if it exists, else a new one
                if (!after(5)) break;
                if (mc.getLevelSource().levelExists(WORLD)) {
                    mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
                    step = 8;
                } else {
                    CreateWorldScreen.openFresh(mc, () -> mc.setScreen(new TitleScreen()));
                    step = 6;
                }
                break;
            case 6:
                if (mc.screen instanceof CreateWorldScreen && after(10)) {
                    CreateWorldScreen cws = (CreateWorldScreen) mc.screen;
                    WorldCreationUiState ui = cws.getUiState();
                    ui.setName(WORLD);
                    ui.setSeed("8675309");
                    ui.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
                    ((CreateWorldScreenAccess) cws).sun$create();
                    step = 8;
                }
                break;
            case 8: // wait for the world and its chunks (an unfocused test window would pause itself)
                if (mc.level != null && mc.player != null && mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen) mc.setScreen(null);
                if (mc.level != null && mc.player != null && mc.screen == null) {
                    if (after(ShaderBench.ON ? 40 : 20 * 12)) { step = 9; }
                } else wait = 0;
                break;
            case 9:
                if (MenuTest.ON) { if (MenuTest.tick(mc)) { step = 99999; mc.stop(); } break; }
                if (Boolean.getBoolean("sunclient.autotest.skybeat")) { step = 75; break; }
                if (Boolean.getBoolean("sunclient.autotest.emotes")) { step = 160; break; }
                if (Boolean.getBoolean("sunclient.autotest.skins3d")) { step = 70; break; }
                if (Boolean.getBoolean("sunclient.autotest.orbit")) { step = 190; break; }
                mc.player.setYRot(135);
                mc.player.setXRot(5);
                if (after(20)) { shot(mc, "04_world_hud"); step++; }
                break;
            case 10:
                if (after(2)) { mc.setScreen(new ModMenuScreen(new HudEditorScreen(null))); step++; }
                break;
            case 11:
                if (after(60)) { shot(mc, "05_mods_world"); mc.setScreen(new HudEditorScreen(null)); step++; }
                break;
            case 12:
                if (after(20)) { shot(mc, "06_hud_editor"); HudEditorScreen.testRoll = 1; HudEditorScreen.testIntro = 5; step = 31; }
                break;
            case 31:
                if (after(40)) { shot(mc, "07_sun_hover"); HudEditorScreen.testIntro = 1.2f; mc.setScreen(new HudEditorScreen(null)); step = 60; }
                break;
            case 60:
                if (after(30)) {
                    shot(mc, "07b_clouds");
                    HudEditorScreen.testRoll = -1; HudEditorScreen.testIntro = -1;
                    com.sunclient.module.Modules.SCOREBOARD.setEnabled(true);
                    com.sunclient.module.Modules.KEYSTROKES.hidden = true;
                    com.sunclient.module.Modules.KEYSTROKES.locked = true;
                    for (com.sunclient.module.HudModule h : com.sunclient.module.Modules.huds()) if (h.getId().equals("armor") || h.getId().equals("inventory_hud")) { h.setEnabled(true); h.opacity.set(40.0); }
                    mc.setScreen(new HudEditorScreen(null, com.sunclient.module.Modules.KEYSTROKES).closePopup()); step = 61;
                }
                break;
            case 61:
                if (after(30)) { shot(mc, "07c_selected"); mc.setScreen(new ModMenuScreen(new HudEditorScreen(null)).show(1)); step = 62; }
                break;
            case 62:
                if (after(30)) { shot(mc, "07d_appearance"); mc.setScreen(com.sunclient.ui.SolarMenu.screen("Settings", new HudEditorScreen(null))); step = 63; }
                break;
            case 63:
                if (after(30)) { shot(mc, "07e_settings"); mc.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true)); step = 30; }
                break;
            case 30:
                if (after(20)) { shot(mc, "08_pause"); mc.setScreen(null); step = 40; }
                break;
            // ---- the Right Shift orbit, Mods, Locker, Sunmarket, Look options; then a different look (-Dsunclient.autotest.orbit=true)
            case 90:
                if (wait == 0) { com.sunclient.ui.OrbitScreen.testOpen = 1; com.sunclient.ui.OrbitScreen.testPick = 0; mc.setScreen(new com.sunclient.ui.OrbitScreen()); }
                if (after(25)) { shot(mc, "40_orbit_mods"); com.sunclient.ui.OrbitScreen.testPick = 1; mc.setScreen(new com.sunclient.ui.OrbitScreen()); step++; }
                break;
            case 91:
                if (after(25)) { shot(mc, "41_orbit_sol"); com.sunclient.config.ClientSettings.get().menuMod = ""; com.sunclient.config.ClientSettings.get().menuQuery = "";
                    mc.setScreen(new ModMenuScreen(new com.sunclient.ui.OrbitScreen())); step++; }
                break;
            case 92:
                if (after(25)) { shot(mc, "42_mods"); mc.setScreen(new com.sunclient.ui.CosmeticsScreen(new com.sunclient.ui.OrbitScreen())); step++; }
                break;
            case 93:
                if (after(25)) { shot(mc, "43_locker"); mc.setScreen(new com.sunclient.ui.SunmarketScreen(new com.sunclient.ui.OrbitScreen())); step++; }
                break;
            case 94:
                if (after(25)) { shot(mc, "44_market"); mc.setScreen(new ModMenuScreen(new com.sunclient.ui.OrbitScreen()).show(1)); step++; }
                break;
            case 95:
                if (after(25)) {
                    shot(mc, "45_look");
                    com.sunclient.config.ClientSettings cs = com.sunclient.config.ClientSettings.get();
                    lookWas = new String[]{cs.lookScheme, cs.lookCorners, cs.lookButtons, cs.lookToggles, cs.lookCards, cs.lookEdges};
                    cs.lookScheme = "Aurora"; cs.lookCorners = "Square"; cs.lookButtons = "Notch"; cs.lookToggles = "Dot"; cs.lookCards = "Outline"; cs.lookEdges = "Glow";
                    mc.setScreen(new ModMenuScreen(new com.sunclient.ui.OrbitScreen()).show(1)); step++;
                }
                break;
            case 96:
                if (after(25)) { shot(mc, "46_look_aurora"); mc.setScreen(new com.sunclient.ui.SunmarketScreen(new com.sunclient.ui.OrbitScreen())); step++; }
                break;
            case 97:
                if (after(25)) {
                    shot(mc, "47_market_aurora");
                    com.sunclient.config.ClientSettings cs = com.sunclient.config.ClientSettings.get();
                    cs.lookScheme = lookWas[0]; cs.lookCorners = lookWas[1]; cs.lookButtons = lookWas[2]; cs.lookToggles = lookWas[3]; cs.lookCards = lookWas[4]; cs.lookEdges = lookWas[5];
                    mc.setScreen(new com.sunclient.ui.SolAIScreen(new com.sunclient.ui.OrbitScreen()).ask("how do i do a mace combo"));
                    step++;
                }
                break;
            case 98:
                if (after(25)) {
                    shot(mc, "48_sol");
                    com.sunclient.config.ClientSettings cs = com.sunclient.config.ClientSettings.get();
                    lookWas = new String[]{cs.lookSize, cs.lookHeadings, cs.glassBlur};
                    cs.lookSize = "Large"; cs.lookHeadings = "Inter"; cs.glassBlur = "Strong";
                    mc.setScreen(new ModMenuScreen(new com.sunclient.ui.OrbitScreen()).show(1)); step++;
                }
                break;
            case 99:
                if (after(25)) {
                    shot(mc, "49_look_large");
                    com.sunclient.config.ClientSettings cs = com.sunclient.config.ClientSettings.get();
                    cs.lookSize = lookWas[0]; cs.lookHeadings = lookWas[1]; cs.glassBlur = lookWas[2];
                    cs.persist();
                    com.sunclient.ui.OrbitScreen.testOpen = -1; com.sunclient.ui.OrbitScreen.testPick = -1;
                    mc.stop();
                }
                break;
            case 40: { // waypoints in the world and the newer HUDs
                if (wait == 0) {
                    testWas = new boolean[TEST_MODS.length];
                    for (int i = 0; i < TEST_MODS.length; i++) { testWas[i] = TEST_MODS[i].on(); TEST_MODS[i].setEnabled(true); }
                    net.minecraft.core.BlockPos b = mc.player.blockPosition();
                    // facing yaw 135 looks towards -x, -z
                    testWps.add(WaypointStore.add("Base", b.getX() - 16, b.getY(), b.getZ() - 12, false));
                    testWps.add(WaypointStore.add("Cherry Grove", b.getX() - 70, b.getY() + 4, b.getZ() - 40, false));
                    testWps.add(WaypointStore.add("Death", b.getX() - 30, b.getY(), b.getZ() - 110, true));
                    testWps.add(WaypointStore.add("Village", b.getX() + 300, b.getY(), b.getZ() + 200, false));
                }
                mc.player.setYRot(135);
                mc.player.setXRot(5);
                if (after(30)) { shot(mc, "09_waypoints_world"); mc.setScreen(com.sunclient.ui.SolarMenu.screen("Mods", null)); step++; }
                break;
            }
            case 41:
                if (after(20)) { shot(mc, "10_menu_mods"); mc.setScreen(com.sunclient.ui.SolarMenu.screen("Settings", null)); step++; }
                break;
            case 42:
                if (after(20)) { shot(mc, "11_menu_settings"); mc.setScreen(com.sunclient.ui.SolarMenu.screen("Cosmetics", null)); step++; }
                break;
            case 43:
                if (after(20)) { shot(mc, "12_menu_cosmetics"); mc.setScreen(com.sunclient.ui.SolarMenu.screen("Waypoints", null)); step++; }
                break;
            case 44:
                if (after(20)) { shot(mc, "13_menu_waypoints"); mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)); step++; }
                break;
            case 45:
                if (after(20)) {
                    shot(mc, "14_inventory");
                    mc.setScreen(null);
                    mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                    step++;
                }
                break;
            case 46:
                mc.player.setYRot(135);
                mc.player.setXRot(10);
                if (after(30)) {
                    shot(mc, "15_nametag");
                    mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                    for (int i = 0; i < TEST_MODS.length; i++) TEST_MODS[i].setEnabled(testWas[i]);
                    for (WaypointStore.Waypoint w : testWps) WaypointStore.remove(w);
                    testWps.clear();
                    com.sunclient.config.Config.save();
                    step = 13; kitIndex = 0;
                }
                break;
            case 80: // Solar Sprint: the Minigames tab, a run, a TNT blast
                mc.setScreen(new com.sunclient.ui.MinigamesScreen(null));
                step = 81;
                break;
            case 81:
                if (after(25)) {
                    shot(mc, "30_minigames_tab");
                    if (Boolean.getBoolean("sunclient.autotest.flappy")) { flappyTest = new com.sunclient.ui.FlappyBlocks(null, 1); mc.setScreen(flappyTest); step = 290; break; }
                    sprintTest = new com.sunclient.ui.SolarSprint(null); mc.setScreen(sprintTest); step = 82;
                }
                break;
            case 290: // Flappy Blocks: ready, then flying (-Dsunclient.autotest.flappy=true with .sprint=true)
                if (after(25)) { shot(mc, "34_flappy_ready"); step = 291; }
                break;
            case 291:
                if (wait % 9 == 0) flappyTest.testFlap();
                if (after(60)) { shot(mc, "35_flappy_flying"); partyTest = new com.sunclient.ui.GhostGlide(null); mc.setScreen(partyTest); step = 292; }
                break;
            case 292: // Ghost Glide: lobby, then a round; Prism Party the same
                if (after(25)) { shot(mc, "36_glide_lobby"); partyTest.testStart(); step = 293; }
                break;
            case 293:
                if (wait % 9 == 0) partyTest.testKey(com.sunclient.ui.Keyboard.KEY_SPACE);
                if (after(110)) { shot(mc, "37_glide_flying"); partyTest = new com.sunclient.ui.PrismParty(null); mc.setScreen(partyTest); step = 294; }
                break;
            case 294:
                if (after(25)) { shot(mc, "38_prism_lobby"); partyTest.testStart(); step = 295; }
                break;
            case 295:
                if (after(110)) { shot(mc, "39_prism_playing"); step = 296; }
                break;
            case 296:
                if (after(20)) mc.stop();
                break;
            case 82:
                if (after(25)) { shot(mc, "31_sprint_ready"); sprintTest.testStart(); step = 83; }
                break;
            case 83:
                if (after(90)) { shot(mc, "32_sprint_running"); sprintTest.testBlast(); step = 84; }
                break;
            case 84:
                if (wait == 3 || wait == 7 || wait == 12) shot(mc, "33_sprint_blast_" + wait);
                if (after(18)) { shot(mc, "33_sprint_blast_18"); step = 85; }
                break;
            case 85:
                if (after(90)) { shot(mc, "34_sprint_after"); mc.stop(); }
                break;
            case 75: // Skybeat: the dome and the player in the sky, looking up
                if (wait == 0) {
                    NowPlaying_test();
                    com.sunclient.module.Modules.SKYBEAT.theme.set("Sunset");
                    com.sunclient.module.Modules.SKYBEAT.setEnabled(true);
                }
                mc.player.setYRot(180); mc.player.setXRot(-60);
                if (after(80)) { shot(mc, "17_skybeat_up"); step = 76; }
                break;
            case 76:
                mc.player.setYRot(180); mc.player.setXRot(-90);
                if (after(40)) { shot(mc, "17_skybeat_card"); com.sunclient.module.Modules.SKYBEAT.style.set("Nebula"); step = 77; }
                break;
            case 77:
                mc.player.setYRot(90); mc.player.setXRot(-25);
                if (after(60)) { shot(mc, "17_skybeat_nebula"); mc.stop(); }
                break;
            case 160: // emotes: the wheel, then each one from first person, then the end of the camera's way back
                if (wait == 0) { com.sunclient.ui.EmoteWheel w = new com.sunclient.ui.EmoteWheel(); w.testHover = 0; w.pets(false); mc.setScreen(w); }
                if (after(30)) { shot(mc, "30_emote_wheel"); step = 161; }
                break;
            case 161:
                if (wait == 0) { com.sunclient.ui.EmoteWheel w = new com.sunclient.ui.EmoteWheel(); w.testHover = 0; w.pets(true); mc.setScreen(w); }
                if (after(30)) { shot(mc, "31_emote_wheel_pets"); mc.setScreen(null); step = 162; kitIndex = 0; }
                break;
            case 162: {
                com.sunclient.emote.Emote e = com.sunclient.emote.Emote.values()[kitIndex];
                if (wait == 0) com.sunclient.emote.Emotes.play(e);
                if (e == com.sunclient.emote.Emote.CLAP && wait < 14) SunClient.LOG.info("[autotest] layers the server shows: {}", Integer.toHexString(com.sunclient.emote.EmoteSync.shown(mc.player)));
                if (e == com.sunclient.emote.Emote.GROOVE && wait == 12) mc.player.turn(400, 100);       // the mouse: 60 degrees to the side
                if (after(24)) { shot(mc, "32_emote_" + e.title.toLowerCase(java.util.Locale.ROOT)); com.sunclient.emote.Emotes.stop(); step = ++kitIndex < com.sunclient.emote.Emote.values().length ? 163 : 164; }
                break;
            }
            case 163: if (after(12)) step = 162; break;
            case 164:
                if (after(20)) {
                    SunClient.LOG.info("[autotest] emotes over: active {}, camera {}", com.sunclient.emote.Emotes.active(), mc.options.getCameraType());
                    shot(mc, "33_emote_after"); step = 165;
                }
                break;
            case 165:
                if (wait == 0) net.minecraft.client.KeyMapping.click(((com.sunclient.mixin.KeyMappingAccess) SunClient.EMOTES).sun$key());
                if (after(5)) { SunClient.LOG.info("[autotest] the {} key opened {}", SunClient.EMOTES.getTranslatedKeyMessage().getString(), mc.screen); mc.stop(); }
                break;
            case 70: // 3D Skins: you from the front with the voxel layer, the same without, then first person
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                mc.options.hideGui = true;
                if (wait == 0) { savedFov = mc.options.fov().get(); mc.options.fov().set(40); com.sunclient.module.Modules.SKIN_LAYERS_3D.setEnabled(true); }
                mc.player.setYRot(200); mc.player.setYHeadRot(235); mc.player.setYBodyRot(235); mc.player.setXRot(10);
                if (after(40)) { shot(mc, "16_skins3d_on"); com.sunclient.module.Modules.SKIN_LAYERS_3D.setEnabled(false); step = 71; }
                break;
            case 71:
                mc.player.setYRot(200); mc.player.setYHeadRot(235); mc.player.setYBodyRot(235); mc.player.setXRot(10);
                if (after(20)) { shot(mc, "16_skins3d_off"); com.sunclient.module.Modules.SKIN_LAYERS_3D.setEnabled(true); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); step = 72; }
                break;
            case 72:
                if (after(20)) { shot(mc, "16_skins3d_back"); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); mc.options.hideGui = false; mc.options.fov().set(savedFov); step = 73; }
                break;
            case 73:
                if (after(20)) { shot(mc, "16_skins3d_hand"); com.sunclient.module.Modules.SKIN_LAYERS_3D.setEnabled(false); com.sunclient.config.Config.save(); mc.stop(); }
                break;
            case 13: // every kit's HUD (-Dsunclient.autotest.myhud=true: only your own HUD as it is, then quit)
                if (Boolean.getBoolean("sunclient.autotest.myhud")) {
                    if (after(80)) {
                        shot(mc, "07_my_hud");
                        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
                        for (com.sunclient.module.HudModule h : com.sunclient.module.Modules.huds()) if (h.isEnabled())
                            SunClient.LOG.info("[autotest] hud {} on={} hidden={} empty={} rect={}", h.getId(), h.on(), h.hidden, h.empty(), java.util.Arrays.toString(h.rect(sw, sh)));
                        mc.stop();
                    }
                    break;
                }
                if (!"false".equals(System.getProperty("sunclient.autotest.kits")) && kitIndex < Presets.ALL.size()) {
                    if (wait == 0) Presets.apply(Presets.ALL.get(kitIndex).name);
                    if (after(30)) {
                        shot(mc, "07_kit_" + Presets.ALL.get(kitIndex).name.toLowerCase(Locale.ROOT).replace(' ', '_'));
                        kitIndex++;
                    }
                } else {
                    Presets.apply("Max FPS");
                    mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);   // no 30 FPS AFK cap mid-bench
                    org.lwjgl.glfw.GLFW.glfwFocusWindow(mc.getWindow().handle());   // Dynamic FPS slows unfocused windows
                    step = 20;
                    stepStart = System.currentTimeMillis();
                }
                break;
            case 20: case 21: case 22: { // bench: forward, ground, sky
                float[][] views = {{135, 5}, {135, 90}, {135, -90}};
                String[] names = {"forward", "ground", "sky"};
                int v = step - 20;
                mc.player.setYRot(views[v][0]);
                mc.player.setXRot(views[v][1]);
                long ms = System.currentTimeMillis() - stepStart;
                long len = Long.getLong("sunclient.autotest.bench", 10) * 1000;
                if (ms > 2000 && mc.level.getGameTime() % 20 == 0) samples.add(mc.getFps());
                if (ms > len + 2000) {
                    report.append(names[v]).append(": ").append(median()).append(" FPS (median of ").append(samples.size()).append(")\n");
                    samples.clear();
                    step++;
                    stepStart = System.currentTimeMillis();
                    if (step == 23) finish(mc);
                }
                break;
            }
            default:
                break;
        }
    }

    private static int median() {
        if (samples.isEmpty()) return 0;
        List<Integer> s = new ArrayList<>(samples);
        Collections.sort(s);
        return s.get(s.size() / 2);
    }

    private static void finish(Minecraft mc) {
        String head = "Sun Client " + SunClient.VERSION + " bench, " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight()
                + ", render distance " + mc.options.renderDistance().get() + "\n";
        try (FileWriter w = new FileWriter(new File(mc.gameDirectory, "sunclient-bench.txt"))) {
            w.write(head + report);
        } catch (IOException ignored) {}
        SunClient.LOG.info("[autotest] bench\n{}{}", head, report);
        if (!Boolean.getBoolean("sunclient.autotest.stay")) mc.stop();
    }
}
