package com.sunclient.util;

import com.sunclient.gui.ModMenuScreen;
import com.sunclient.gui.SunMainMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.gui.GuiVideoSettings;
import net.minecraft.util.ScreenShotHelper;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.event.TickEvent;

/**
 * Design check, only active with -Dsun.autoshot=true: opens each themed screen in turn, saves a
 * screenshot of it to screenshots/sun-*.png, then quits.
 */
public final class AutoShot {
    public static boolean enabled() { return Boolean.getBoolean("sun.autoshot"); }

    private final Minecraft mc = Minecraft.getMinecraft();
    private int step = -1, frames, fsPhase;
    private long stepStart;

    private GuiScreen screen(int i) {
        if (i > Integer.getInteger("sun.autoshot.to", 999)) return null;   // stop early (e.g. to skip the theme steps)
        GuiScreen menu = new SunMainMenu();
        switch (i) {
            case 0: return menu;
            case 90: com.sunclient.SunClient.LOG.info("AutoShot chords: {}", Chords.selfTest());
                Chords.set(com.sunclient.SunClient.ZOOM, 42, 30); return new net.minecraft.client.gui.GuiControls(menu, mc.gameSettings);
            case 91: Chords.single(com.sunclient.SunClient.ZOOM, 46); return new com.sunclient.minigame.MinigamesScreen(menu);
            case 92: case 93: {     // Sol AI with a real game: -Dsun.test.solreview=<match json>
                com.sunclient.gui.SolAIScreen.testReview(System.getProperty("sun.test.solreview"), i == 92 ? new int[]{0, 1} : new int[]{});
                com.sunclient.gui.SolAIScreen sol = new com.sunclient.gui.SolAIScreen(menu);
                return i == 93 ? sol.ask("why did i lose") : sol;
            }
            case 1: return com.sunclient.gui.HubScreen.settings(menu);
            case 2: return new com.sunclient.gui.SunSettingsScreen(menu);
            case 3: return com.sunclient.gui.HubScreen.mods(menu);
            case 4: return new ModMenuScreen(menu);
            case 5: return new ModMenuScreen(menu, com.sunclient.SunClient.modules.hud().get(2));
            case 6: return new com.sunclient.gui.HudEditorScreen(menu);
            case 7: return new com.sunclient.gui.ModsScreen(menu);
            case 8: return new GuiSelectWorld(menu);
            case 9: return new net.minecraft.client.gui.GuiCreateWorld(menu);
            case 10: return new GuiMultiplayer(menu);
            case 11: return new GuiOptions(menu, mc.gameSettings);
            case 12: return new GuiVideoSettings(new GuiOptions(menu, mc.gameSettings), mc.gameSettings);
            case 13: com.sunclient.gui.HudEditorScreen.testRoll = 1; return new com.sunclient.gui.HudEditorScreen(menu);
            case 14: com.sunclient.config.ClientSettings.get().theme = "Midnight"; return new SunMainMenu();
            case 15: return new GuiSelectWorld(menu);
            case 16: com.sunclient.config.ClientSettings.get().theme = "Mist"; com.sunclient.gui.Theme.apply("Mist");
                     return new com.sunclient.gui.SunSettingsScreen(menu); // it saves on close, so restore first
            case 17: com.sunclient.config.ClientSettings.get().theme = "Mist"; com.sunclient.config.ClientSettings.get().cherryView = 2; return new SunMainMenu();
            case 18: return new com.sunclient.gui.CrosshairBuilderScreen(menu, com.sunclient.SunClient.modules.crosshair);
            case 19: return new net.minecraft.client.gui.GuiScreenResourcePacks(menu);
            case 20: return new ModMenuScreen(menu, com.sunclient.SunClient.modules.crosshair);
            case 21: return new ModMenuScreen(menu);
            case 22: com.sunclient.config.ClientSettings.get().theme = "Sunset"; com.sunclient.gui.Theme.apply("Sunset"); return new SunMainMenu();
            case 23: com.sunclient.config.ClientSettings.get().cherryView = 1; return new SunMainMenu();
            case 24: return new com.sunclient.gui.EmoteWheel();
            case 25: return com.sunclient.gui.HubScreen.settings(menu);
            case 26: com.sunclient.config.ClientSettings.get().theme = "Sunrise"; com.sunclient.gui.Theme.apply("Sunrise");
                com.sunclient.config.ClientSettings.get().cherryView = 0; return new SunMainMenu();
            case 27: com.sunclient.config.ClientSettings.get().cherryView = 2; return new SunMainMenu();
            case 28: return new com.sunclient.gui.EmoteWheel();
            case 29: return com.sunclient.gui.HubScreen.settings(menu);
            case 30: lobbySetup(); return new SunMainMenu();
            case 31: cs().pose = "bed"; return new SunMainMenu();
            case 32: cs().pose = "log"; cs().party.get(0).pose = "hello"; cs().party.get(1).pose = "sit"; return new SunMainMenu();
            case 33: cs().pose = "think"; return new SunMainMenu().show(1, 0, false);
            case 34: return new SunMainMenu().show(1, 1, false);
            case 35: return new SunMainMenu().show(2, 0, false);
            case 36: return new SunMainMenu().show(3, 0, false);
            case 37: return new SunMainMenu().show(4, 0, false);
            case 38: return new SunMainMenu().show(0, 0, true);
            case 39: cs().pose = "stand"; cs().spawnStyle = "water"; SunMainMenu.testSpawnT = 0.98f; return new SunMainMenu();
            case 40: cs().spawnStyle = "respawn"; cs().pose = "stand"; SunMainMenu.testSpawnT = 1.5f; return new SunMainMenu();
            case 41: SunMainMenu.testSpawnT = 3.2f; return new SunMainMenu();
            case 42: cs().spawnStyle = "ufo"; SunMainMenu.testSpawnT = 1.9f; return new SunMainMenu();
            case 43: SunMainMenu.testSpawnT = -1; cs().spawnStyle = "none"; cs().theme = "Sunrise"; com.sunclient.gui.Theme.apply("Sunrise");
                cs().cherryView = 1; return new SunMainMenu();
            case 46: return new SunMainMenu().show(1, 2, false);
            case 47: return new SunMainMenu().show(1, 4, false);
            case 48: return new SunMainMenu().show(1, 5, false);
            case 49: cs().pose = "hello"; return new SunMainMenu().show(1, 1, false);
            case 50: return new GuiSelectWorld(menu);
            case 51: return new GuiMultiplayer(menu);
            case 45: return new SunMainMenu().show(2, 0, false).scrollPass(9999);
            case 52: return new ModMenuScreen(menu);
            case 53: return new com.sunclient.gui.SunSettingsScreen(menu, true);
            case 54: return new com.sunclient.gui.CosmeticsScreen(menu);
            case 55: return new com.sunclient.gui.WaypointsScreen(menu);
            case 56: return new ModMenuScreen(menu, com.sunclient.SunClient.modules.zoom);
            case 57: return new com.sunclient.gui.SunSettingsScreen(menu, true).scrollTo(9999);
            case 58: com.sunclient.gui.KeyCapture.listen(com.sunclient.SunClient.modules.zoom.key);
                     return new ModMenuScreen(menu, com.sunclient.SunClient.modules.zoom);
            // Sunmarket and Solarium (one layout): both themes, a picked item, a category, search
            case 59: cs().theme = "Sunset"; com.sunclient.gui.Theme.apply("Sunset"); cs().cherryView = 0;
                     return new SunMainMenu().show(3, 0, false).select("shop:Eclipse Cape");
            case 60: return new SunMainMenu().show(3, 14, false).select("shop:Ember the Dragonling");
            case 61: return new SunMainMenu().show(3, 0, false).search("cape").select("shop:Eclipse Cape");
            case 62: return new SunMainMenu().show(1, 3, false).select("cape:dusk");
            case 63: cs().theme = "Sunrise"; com.sunclient.gui.Theme.apply("Sunrise");
                     return new SunMainMenu().show(3, 0, false);
            case 64: return new SunMainMenu().show(1, 1, false).select("pose:log");
            case 65: return new SunMainMenu().show(1, 0, false);
            case 66: return new SunMainMenu().show(1, 2, false).select("spawn:ufo");
            case 44: cs().cherryView = 2; cs().theme = "Sunset"; com.sunclient.gui.Theme.apply("Sunset"); return new SunMainMenu().show(1, 3, false);
            default: return null;
        }
    }

    private static com.sunclient.config.ClientSettings cs() { return com.sunclient.config.ClientSettings.get(); }

    /** Lobby design check: two friends in your party, a cape, no spawn-in. */
    private static void lobbySetup() {
        com.sunclient.config.ClientSettings s = cs();
        s.party.clear();
        s.friends.clear();
        com.sunclient.config.ClientSettings.Member a = new com.sunclient.config.ClientSettings.Member("gay_af_");
        a.pose = "think"; a.cape = "blossom"; a.leader = true;
        com.sunclient.config.ClientSettings.Member b = new com.sunclient.config.ClientSettings.Member("Notch");
        b.pose = "stand"; b.cape = "dusk";
        s.party.add(a); s.party.add(b);
        s.friends.add(a); s.friends.add(b);
        s.cape = "dawn"; s.pose = "stand"; s.spawnStyle = "none";
        s.theme = "Sunset"; com.sunclient.gui.Theme.apply("Sunset"); s.cherryView = 0;
    }

    private int worldPhase = -1, worldFrames;
    private long emoteAt;
    private int emoteStep;

    /** Emote wheel + each emote in front view, one screenshot each. True when done. */
    private boolean emoteTest() {
        long now = System.currentTimeMillis();
        if (emoteAt == 0) { emoteAt = now + 1500; mc.thePlayer.rotationPitch = 0; return false; }
        if (now < emoteAt) return false;
        com.sunclient.emote.Emote[] all = com.sunclient.emote.Emote.values();
        if (emoteStep == 0) {
            com.sunclient.gui.EmoteWheel w = new com.sunclient.gui.EmoteWheel();
            w.testHover = 4;
            mc.displayGuiScreen(w);
            emoteAt = now + 1600;
        } else if (emoteStep == 1) {
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-emote-wheel.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            mc.displayGuiScreen(null);
            mc.gameSettings.hideGUI = true;
            mc.ingameGUI.getChatGUI().clearChatMessages();
            com.sunclient.emote.Emotes.play(all[0]);
            emoteAt = now + 900;
        } else if (emoteStep - 2 < all.length) {
            int i = emoteStep - 2;
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-emote-" + all[i].name().toLowerCase() + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (i + 1 < all.length) { com.sunclient.emote.Emotes.play(all[i + 1]); emoteAt = now + 900; }
            else { com.sunclient.emote.Emotes.stop(); mc.gameSettings.hideGUI = false; emoteStep++; return true; }
        } else return true;
        emoteStep++;
        return false;
    }
    private boolean inWorldTest, savedPause = true;
    private final java.util.Map<com.sunclient.module.Module, Boolean> savedStates = new java.util.LinkedHashMap<com.sunclient.module.Module, Boolean>();

    private int menuStep;
    private long menuAt;

    /** HUD editor and Solar Mods over a world, one screenshot each, then quits (run on a copy of the instance). */
    private void menuTest() {
        long now = System.currentTimeMillis();
        if (now < menuAt) return;
        if (menuStep > 0) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "menu-" + menuStep + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        com.sunclient.gui.HudEditorScreen hud = new com.sunclient.gui.HudEditorScreen(null);
        com.sunclient.module.HudModule ks = com.sunclient.SunClient.modules.hud().get(2);
        switch (++menuStep) {
            case 1: com.sunclient.gui.HudEditorScreen.testIntro = 0.5f; mc.displayGuiScreen(hud); break;
            case 2: com.sunclient.gui.HudEditorScreen.testIntro = 1.2f; mc.displayGuiScreen(hud); break;
            case 3: com.sunclient.gui.HudEditorScreen.testIntro = 5; com.sunclient.gui.HudEditorScreen.testRoll = 0; mc.displayGuiScreen(hud); break;
            case 4: com.sunclient.gui.HudEditorScreen.testRoll = 1; mc.displayGuiScreen(hud); break;
            case 5: mc.displayGuiScreen(new ModMenuScreen(hud)); break;
            case 6: mc.displayGuiScreen(new ModMenuScreen(hud).show(1)); break;
            case 7: ks.x = 0.01f; ks.y = 0.9f; mc.displayGuiScreen(new com.sunclient.gui.HudEditorScreen(null, ks).closePopup()); break;
            case 8: ks.x = 1f; ks.y = 0f; ks.hidden = true; ks.locked = true; mc.displayGuiScreen(new com.sunclient.gui.HudEditorScreen(null, ks).closePopup()); break;
            case 9: ks.hidden = false; ks.locked = false; ks.opacity.set(40.0); for (com.sunclient.module.HudModule x : com.sunclient.SunClient.modules.hud()) if (x.getId().equals("inventory_hud")) x.opacity.set(40.0);
                com.sunclient.module.hud.ScoreboardHud.INSTANCE.border.set(true); com.sunclient.module.hud.ScoreboardHud.INSTANCE.radius.set(5.0); com.sunclient.module.hud.ScoreboardHud.INSTANCE.padding.set(5.0);
                com.sunclient.module.hud.ScoreboardHud.INSTANCE.scale.set(1.5); mc.displayGuiScreen(hud); break;
            case 10: mc.displayGuiScreen(new ModMenuScreen(hud, com.sunclient.module.hud.ScoreboardHud.INSTANCE)); break;
            case 11: mc.displayGuiScreen(com.sunclient.gui.SolarMenu.screen("Settings", hud)); break;
            case 12: mc.displayGuiScreen(com.sunclient.gui.SolarMenu.screen("Cosmetics", hud)); break;
            case 13: mc.displayGuiScreen(com.sunclient.gui.SolarMenu.screen("Waypoints", hud)); break;
            case 14: com.sunclient.SunClient.LOG.info("MENU TEST reopen: {}", com.sunclient.gui.SolarMenu.start().getClass().getSimpleName()); mc.displayGuiScreen(null); break;
            default: mc.shutdown();
        }
        menuAt = now + 2500;
    }

    /** Flat creative world: crosshair and music widget in game, then the pause menu. Test only. */
    private float savedFov = 70;

    private void worldTest() {
        com.sunclient.module.ModuleManager mm = com.sunclient.SunClient.modules;
        if (worldPhase < 0) {
            worldPhase = 0;
            if (Boolean.getBoolean("sun.autoshot.allMods")) {
                for (com.sunclient.module.Module m : mm.all()) { savedStates.put(m, m.isEnabled()); m.setEnabled(true); }
            }
            mm.crosshair.setEnabled(true);
            mm.crosshair.style.set("Pixel art");
            mm.crosshair.art.set(com.sunclient.module.mods.CrosshairArt.preset("Ring + dot", 32).encode());
            for (com.sunclient.module.HudModule h : mm.hud()) if (h.getName().equals("Music")) { h.setEnabled(true); h.getSettings(); ((com.sunclient.module.hud.MusicHud) h).showIdle.set(true); }
            mc.displayGuiScreen(null);
            savedPause = mc.gameSettings.pauseOnLostFocus;
            mc.gameSettings.pauseOnLostFocus = false;      // the test window isn't focused
            net.minecraft.world.WorldSettings ws = new net.minecraft.world.WorldSettings(1201L,
                    net.minecraft.world.WorldSettings.GameType.CREATIVE, false, false, net.minecraft.world.WorldType.FLAT);
            ws.enableCommands();
            mc.launchIntegratedServer("sun-autoshot", "Sun Test", ws);
            return;
        }
        if (mc.theWorld == null || mc.thePlayer == null) return;
        if (worldFrames == 60 && Boolean.getBoolean("sun.autoshot.newMods")) {
            // Halo + Gravity + Afterglow test: a mob, an armour stand and dropped items in front, record a few seconds
            for (com.sunclient.module.Module m : mm.all()) {
                String id = m.getId();
                if (id.equals("hitboxes") || id.equals("item_physics") || id.equals("recorder")) { savedStates.put(m, m.isEnabled()); m.setEnabled(true); }
            }
            for (String c : new String[]{"/summon Zombie ~2 ~ ~5 {NoAI:1,CustomName:\"Target\",CustomNameVisible:1}", "/summon ArmorStand ~-2 ~ ~5",
                    "/summon Item ~0.5 ~1 ~2.5 {Item:{id:diamond_sword,Count:1}}", "/summon Item ~-0.6 ~1 ~2.8 {Item:{id:ender_pearl,Count:3}}",
                    "/summon Item ~1.2 ~1 ~3.2 {Item:{id:wool,Count:16,Damage:14}}", "/summon Item ~-1.4 ~2 ~3 {Item:{id:golden_apple,Count:2}}"})
                mc.thePlayer.sendChatMessage(c);
            mc.thePlayer.rotationPitch = 30;
        }
        if (worldFrames == 120 && Boolean.getBoolean("sun.autoshot.newMods") && worldPhase == 0) Afterglow.toggleRecording();
        if (Boolean.getBoolean("sun.autoshot.hitTest") && worldPhase == 0) {
            // Sunburn + Focal Point: a zombie right under the crosshair, hurt just before the screenshot
            if (worldFrames == 60) {
                for (com.sunclient.module.Module m : mm.all()) {
                    String id = m.getId();
                    if (id.equals("hit_color") || id.equals("target_crosshair") || id.equals("crosshair")) { savedStates.put(m, m.isEnabled()); m.setEnabled(true); }
                }
                com.sunclient.module.mods.HitColor.INSTANCE.color.set(0xFF2E7BFF);
                com.sunclient.module.mods.HitColor.INSTANCE.opacity.set(60.0);
                com.sunclient.module.mods.FocalPoint.INSTANCE.color.set(0xFF34C759);
                com.sunclient.module.mods.FocalPoint.INSTANCE.size.set(200.0);
                com.sunclient.module.mods.FocalPoint.INSTANCE.targets.set("Players + mobs");
                mc.thePlayer.sendChatMessage("/summon Zombie ~ ~ ~2.2 {NoAI:1}");
                mc.thePlayer.rotationYaw = 0; mc.thePlayer.rotationPitch = 15;
            }
            if (worldFrames > 60) { mc.thePlayer.rotationYaw = 0; mc.thePlayer.rotationPitch = 15; }
            if (worldFrames >= 150 && worldFrames % 6 == 0) mc.thePlayer.sendChatMessage("/effect @e[type=Zombie] 6 1 0");   // instant health hurts undead
        }
        if (Boolean.getBoolean("sun.autoshot.items") && worldPhase == 0) {
            // Gravity close-up: blocks and flat items resting on the ground right in front, seen from above
            if (worldFrames == 40) {
                for (com.sunclient.module.Module m : mm.all()) if (m.getId().equals("item_physics")) { savedStates.put(m, m.isEnabled()); m.setEnabled(true); }
                for (String c : new String[]{"/summon Item ~0.3 ~0.5 ~1.6 {Item:{id:wool,Count:1,Damage:14}}", "/summon Item ~-0.5 ~0.5 ~1.8 {Item:{id:diamond_sword,Count:1}}",
                        "/summon Item ~0.9 ~0.5 ~2.2 {Item:{id:stone,Count:20}}", "/summon Item ~-1 ~0.5 ~2.4 {Item:{id:apple,Count:5}}", "/summon Item ~0 ~0.5 ~2.6 {Item:{id:chest,Count:1}}"})
                    mc.thePlayer.sendChatMessage(c);
            }
            if (worldFrames > 40) { mc.thePlayer.rotationYaw = 0; mc.thePlayer.rotationPitch = 58; mc.gameSettings.hideGUI = true; mc.ingameGUI.getChatGUI().clearChatMessages(); }
        }
        if (worldFrames == 60) {   // a server-style sidebar scoreboard, like a duels lobby
            for (String c : new String[]{"/scoreboard objectives add duels dummy DUELS", "/scoreboard objectives setdisplay sidebar duels",
                    "/scoreboard players set Wins duels 12", "/scoreboard players set Losses duels 5", "/scoreboard players set Streak duels 6",
                    "/scoreboard players set www.example.org duels 0"}) mc.thePlayer.sendChatMessage(c);
        }
        if (Boolean.getBoolean("sun.autoshot.rewind") && worldPhase == 0) {
            // Rewind: a zombie and an armour stand in front, you turn around for 4 s, then the replay in each camera
            com.sunclient.module.mods.Rewind rw = com.sunclient.module.mods.Rewind.INSTANCE;
            if (worldFrames == 40) {
                savedStates.put(rw, rw.isEnabled()); rw.setEnabled(true);
                mc.thePlayer.sendChatMessage("/summon Zombie ~ ~ ~3 {NoAI:1}");
                mc.thePlayer.sendChatMessage("/summon ArmorStand ~2 ~ ~3");
            }
            if (worldFrames > 40 && worldFrames < 100) {
                mc.thePlayer.rotationYaw = rw.tape.size() * 4.5f; mc.thePlayer.rotationPitch = 10;
                mc.thePlayer.swingItem();
                if (worldFrames == 99 && rw.tape.size() < 80) worldFrames--;          // wait for 4 s of tape
            }
            if (worldFrames == 100) { rw.openReplay(); com.sunclient.SunClient.LOG.info("Rewind test: tape {} frames, screen {}", rw.tape.size(), mc.currentScreen); }
            net.minecraft.client.gui.GuiScreen rs = mc.currentScreen;
            if (rs instanceof com.sunclient.rewind.ReplayScreen) {
                if (worldFrames == 130) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-rewind-follow.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
                if (worldFrames == 131) ((com.sunclient.rewind.ReplayScreen) rs).keyTyped(' ', org.lwjgl.input.Keyboard.KEY_F);
                if (worldFrames == 150) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-rewind-eyes.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
                if (worldFrames == 151) ((com.sunclient.rewind.ReplayScreen) rs).keyTyped(' ', org.lwjgl.input.Keyboard.KEY_F);
                if (worldFrames == 170) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-rewind-free.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
                if (worldFrames == 180) mc.displayGuiScreen(null);
            }
        }
        if (Boolean.getBoolean("sun.autoshot.waypoints") && worldPhase == 0) {
            // Waypoints in front, to the side and behind; then the Waypoints tab and the inventory's Sun Client button
            if (worldFrames == 60) {
                for (com.sunclient.module.Module m : mm.all()) if (m.getId().equals("waypoints")) { savedStates.put(m, m.isEnabled()); m.setEnabled(true); }
                int px = (int) Math.floor(mc.thePlayer.posX), py = (int) Math.floor(mc.thePlayer.posY), pz = (int) Math.floor(mc.thePlayer.posZ);
                WaypointStore.add("Base", px + 4, py, pz + 30, false);
                WaypointStore.add("Cherry Grove", px - 25, py, pz + 90, false);
                WaypointStore.add("Death", px + 10, py, pz - 40, true);
            }
            if (worldFrames > 60) { mc.thePlayer.rotationYaw = 0; mc.thePlayer.rotationPitch = 0; }
            if (worldFrames == 140) mc.displayGuiScreen(new com.sunclient.gui.WaypointsScreen(null));
            if (worldFrames == 158) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-wp-tab.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (worldFrames == 160) mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(mc.thePlayer));
            if (worldFrames == 178) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-inventory.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (worldFrames == 180) mc.displayGuiScreen(null);
        }
        if (Boolean.getBoolean("sun.autoshot.skins3d") && worldPhase == 0) {
            // 3D Skins: your player from the front with the voxel layer, the same without it, then first person
            com.sunclient.module.mods.SkinLayers3D sk = com.sunclient.module.mods.SkinLayers3D.INSTANCE;
            if (worldFrames == 40) { savedStates.put(sk, sk.isEnabled()); sk.setEnabled(true); mc.gameSettings.hideGUI = true; }
            if (worldFrames > 40) {   // camera from the front, body turned a little so the depth shows; narrow FOV = close-up
                net.minecraft.client.entity.EntityPlayerSP p = mc.thePlayer;
                p.rotationYaw = p.prevRotationYaw = 200; p.rotationPitch = p.prevRotationPitch = 10;
                p.rotationYawHead = p.prevRotationYawHead = p.renderYawOffset = p.prevRenderYawOffset = 235;
                if (worldFrames == 41) savedFov = mc.gameSettings.fovSetting;
                mc.gameSettings.fovSetting = worldFrames < 150 ? 40 : savedFov;
            }
            if (worldFrames > 40 && worldFrames < 121) mc.gameSettings.thirdPersonView = 2;
            if (worldFrames == 100) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-skins3d-on.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (worldFrames == 101) sk.setEnabled(false);
            if (worldFrames == 120) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-skins3d-off.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (worldFrames == 121) { sk.setEnabled(true); mc.gameSettings.thirdPersonView = 1; }
            if (worldFrames == 140) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-skins3d-back.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (worldFrames == 150) { mc.gameSettings.thirdPersonView = 0; mc.gameSettings.hideGUI = false; }
            if (worldFrames == 170) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-skins3d-hand.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        }
        if (Boolean.getBoolean("sun.autoshot.orbit") && worldPhase == 0) {
            // the Right Shift orbit: opening, resting, pointing at Mods, pointing at Locker; then Mods from it
            int[] at = {60, 90, 120, 150, 180, 210, 240, 270, 300, 330, 360};
            // .orbitSlow=N spaces the shots N times wider (Retina Menus only pauses ~250 ms after each 1x/2x switch)
            int slow = Integer.getInteger("sun.autoshot.orbitSlow", 1);
            for (int i = 0; i < at.length; i++) at[i] *= slow;
            for (int i = 0; i < at.length; i++) {
                if (worldFrames == at[i] - 18 * slow) {
                    com.sunclient.gui.OrbitScreen.testOpen = i == 0 ? 0.45f : 1f;
                    com.sunclient.gui.OrbitScreen.testPick = i == 2 ? 0 : i == 3 ? 2 : -1;
                    if (i == 4) com.sunclient.config.ClientSettings.get().menuMod = "";
                    com.sunclient.config.ClientSettings cs = com.sunclient.config.ClientSettings.get();
                    if (i == 8) {   // a different look: Aurora, square corners, notched buttons, dot switches, outline cards with glow
                        lookSaved = new String[]{cs.lookScheme, cs.lookCorners, cs.lookButtons, cs.lookToggles, cs.lookCards, cs.lookEdges};
                        cs.lookScheme = "Aurora"; cs.lookCorners = "Square"; cs.lookButtons = "Notch"; cs.lookToggles = "Dot"; cs.lookCards = "Outline"; cs.lookEdges = "Glow";
                    }
                    if (i >= 7) { com.sunclient.gui.OrbitScreen.testOpen = 1f; }
                    if (i == 7 || i == 8) { mc.displayGuiScreen(new com.sunclient.gui.ModMenuScreen(new com.sunclient.gui.OrbitScreen()).show(1)); continue; }
                    if (i == 9) { mc.displayGuiScreen(new com.sunclient.gui.CosmeticsScreen(new com.sunclient.gui.OrbitScreen())); continue; }
                    if (i == 10) { cs.lookCards = "Raised"; cs.lookEdges = "Hairline"; cs.lookToggles = "Pill"; cs.lookCorners = "Extra round"; cs.lookScheme = "Tide";
                        mc.displayGuiScreen(new com.sunclient.gui.ModMenuScreen(new com.sunclient.gui.OrbitScreen())); continue; }
                    mc.displayGuiScreen(i == 4 ? new com.sunclient.gui.ModMenuScreen(new com.sunclient.gui.OrbitScreen())
                            : i == 5 ? new com.sunclient.gui.CosmeticsScreen(new com.sunclient.gui.OrbitScreen())
                            : i == 6 ? new com.sunclient.gui.SunmarketScreen(new com.sunclient.gui.OrbitScreen()) : new com.sunclient.gui.OrbitScreen());
                }
                if (worldFrames == at[i]) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-orbit-" + i + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            }
            if (worldFrames == 361) { if (lookSaved != null) { com.sunclient.config.ClientSettings cs = com.sunclient.config.ClientSettings.get(); cs.lookScheme = lookSaved[0]; cs.lookCorners = lookSaved[1]; cs.lookButtons = lookSaved[2]; cs.lookToggles = lookSaved[3]; cs.lookCards = lookSaved[4]; cs.lookEdges = lookSaved[5]; cs.save(); } mc.displayGuiScreen(null); com.sunclient.gui.OrbitScreen.testOpen = -1; com.sunclient.gui.OrbitScreen.testPick = -1; }
        }
        if (Boolean.getBoolean("sun.autoshot.emotes") && worldPhase == 0 && worldFrames >= 60 && !emoteTest()) return;
        if (Boolean.getBoolean("sun.autoshot.menu") && worldFrames >= 120 && (menuAt > 0 || (menuAt = System.currentTimeMillis() + 6000) > 0)) { menuTest(); return; }
        if (++worldFrames < 200 + Integer.getInteger("sun.autoshot.holdFrames", 0)) return;
        if (worldPhase == 0) {
            if (Boolean.getBoolean("sun.autoshot.newMods") && Afterglow.recording()) { Afterglow.toggleRecording(); Afterglow.saveShadow(); }
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-world.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            saveAlpha(new java.io.File(mc.mcDataDir, "screenshots/sun-world-alpha.png"));
            mc.displayGuiScreen(new net.minecraft.client.gui.GuiIngameMenu());
            worldPhase = 1;
            worldFrames = 120;
        } else {
            if (Afterglow.saving()) { worldFrames--; return; }           // let a shadow-rewind save finish
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-pause.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            mc.gameSettings.pauseOnLostFocus = savedPause;
            mm.crosshair.setEnabled(false);
            for (java.util.Map.Entry<com.sunclient.module.Module, Boolean> e : savedStates.entrySet()) e.getKey().setEnabled(e.getValue());
            for (com.sunclient.module.HudModule h : mm.hud()) if (h.getName().equals("Music")) { h.setEnabled(false); ((com.sunclient.module.hud.MusicHud) h).showIdle.set(false); }
            if (Boolean.getBoolean("sun.autoshot.waypoints"))
                for (WaypointStore.Waypoint w : new java.util.ArrayList<WaypointStore.Waypoint>(WaypointStore.here())) WaypointStore.remove(w);
            com.sunclient.SunClient.config.save(mm);
            com.sunclient.config.ClientSettings.get().cherryView = 0;
            mc.shutdown();
        }
    }

    private String[] lookSaved;
    private int waitFrames;

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (step < 0) {
            if (!(mc.currentScreen instanceof SunMainMenu)) {          // wait for the title screen
                if (++waitFrames % 600 == 0) com.sunclient.SunClient.LOG.info("AutoShot waiting for the title screen, showing {}",
                        mc.currentScreen == null ? "no screen" : mc.currentScreen.getClass().getName());
                return;
            }
            step = Integer.getInteger("sun.autoshot.from", 0);
            String preset = System.getProperty("sun.autoshot.preset");      // test a preset (e.g. "Max quality")
            if (preset != null) com.sunclient.SunClient.LOG.info("Preset {}: {}", preset,
                    com.sunclient.module.Presets.apply(preset.replace('_', ' ')));
            if (Boolean.getBoolean("sun.autoshot.worldOnly")) { inWorldTest = true; return; }
            frames = 0;
            mc.displayGuiScreen(screen(step));
            return;
        }
        if (inWorldTest) { worldTest(); return; }
        if (frames == 0) stepStart = System.currentTimeMillis();
        if (++frames < 90 || System.currentTimeMillis() - stepStart < 3000) return;   // 90 frames and 3 s, whatever the FPS
        if (step == 0 && Boolean.getBoolean("sun.autoshot.fullscreen") && fsPhase < 2) {
            // fullscreen check: toggle, keep rendering, log the size the game sees
            com.sunclient.SunClient.LOG.info("AutoShot fullscreen phase {}: display {}x{}, mac fullscreen={}",
                    fsPhase, mc.displayWidth, mc.displayHeight, MacFullscreen.available() && MacFullscreen.isFullscreen());
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-fs" + fsPhase + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            mc.toggleFullscreen();
            fsPhase++;
            frames = -60;
            return;
        }
        com.sunclient.SunClient.LOG.info("AutoShot display: game {}x{}, window {}x{} points, scale {}, retina {}, gui scale {}",
                mc.displayWidth, mc.displayHeight, org.lwjgl.opengl.Display.getWidth(), org.lwjgl.opengl.Display.getHeight(),
                org.lwjgl.opengl.Display.getPixelScaleFactor(), Retina.enabled(), new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor());
        com.sunclient.SunClient.LOG.info("AutoShot {}: {}", step, mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getName());
        if (mc.currentScreen instanceof SunMainMenu) com.sunclient.SunClient.LOG.info("AutoShot lobby {}: {}", step, ((SunMainMenu) mc.currentScreen).unreachable());
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sun-" + step + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        step++;
        frames = 0;
        GuiScreen next = screen(step);
        if (next == null && Boolean.getBoolean("sun.autoshot.world")) { inWorldTest = true; worldTest(); return; }
        if (next == null) {
            com.sunclient.config.ClientSettings.get().theme = "Mist"; // test only; nothing saved
            com.sunclient.config.ClientSettings.get().cherryView = 0;
            mc.shutdown();
        }
        else mc.displayGuiScreen(next);
    }

    /** The frame's alpha channel as greyscale: macOS blends the window with the desktop where it isn't 255. */
    private static void saveAlpha(java.io.File out) {
        Minecraft mc = Minecraft.getMinecraft();
        int w = mc.displayWidth, h = mc.displayHeight;
        java.nio.ByteBuffer buf = org.lwjgl.BufferUtils.createByteBuffer(w * h);
        org.lwjgl.opengl.GL11.glPixelStorei(org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT, 1);
        org.lwjgl.opengl.GL11.glReadPixels(0, 0, w, h, org.lwjgl.opengl.GL11.GL_ALPHA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, buf);
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_BYTE_GRAY);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int a = buf.get((h - 1 - y) * w + x) & 0xFF;
            img.getRaster().setSample(x, y, 0, a);
        }
        try { javax.imageio.ImageIO.write(img, "png", out); } catch (Exception ignored) {}
    }
}
