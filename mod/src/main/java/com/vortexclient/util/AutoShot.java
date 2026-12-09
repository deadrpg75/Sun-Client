package com.vortexclient.util;

import com.vortexclient.gui.ModMenuScreen;
import com.vortexclient.gui.VortexMainMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.gui.GuiVideoSettings;
import net.minecraft.util.ScreenShotHelper;
import com.vortexclient.event.SubscribeEvent;
import com.vortexclient.event.TickEvent;

/**
 * Design check, only active with -Dvortex.autoshot=true: opens each themed screen in turn, saves a
 * screenshot of it to screenshots/vortex-*.png, then quits.
 */
public final class AutoShot {
    public static boolean enabled() { return Boolean.getBoolean("vortex.autoshot"); }

    private final Minecraft mc = Minecraft.getMinecraft();
    private int step = -1, frames, fsPhase;
    private long stepStart;

    private GuiScreen screen(int i) {
        if (i > Integer.getInteger("vortex.autoshot.to", 999)) return null;   // stop early (e.g. to skip the theme steps)
        GuiScreen menu = new VortexMainMenu();
        switch (i) {
            case 0: return menu;
            case 1: return com.vortexclient.gui.HubScreen.settings(menu);
            case 2: return new com.vortexclient.gui.VortexSettingsScreen(menu);
            case 3: return com.vortexclient.gui.HubScreen.mods(menu);
            case 4: return new ModMenuScreen(menu);
            case 5: return new ModMenuScreen(menu, com.vortexclient.VortexClient.modules.hud().get(2));
            case 6: return new com.vortexclient.gui.HudEditorScreen(menu);
            case 7: return new com.vortexclient.gui.ModsScreen(menu);
            case 8: return new GuiSelectWorld(menu);
            case 9: return new net.minecraft.client.gui.GuiCreateWorld(menu);
            case 10: return new GuiMultiplayer(menu);
            case 11: return new GuiOptions(menu, mc.gameSettings);
            case 12: return new GuiVideoSettings(new GuiOptions(menu, mc.gameSettings), mc.gameSettings);
            case 13: com.vortexclient.gui.HudEditorScreen.testRoll = 1; return new com.vortexclient.gui.HudEditorScreen(menu);
            case 14: com.vortexclient.config.ClientSettings.get().theme = "Midnight"; return new VortexMainMenu();
            case 15: return new GuiSelectWorld(menu);
            case 16: com.vortexclient.config.ClientSettings.get().theme = "Mist"; com.vortexclient.gui.Theme.apply("Mist");
                     return new com.vortexclient.gui.VortexSettingsScreen(menu); // it saves on close, so restore first
            case 17: com.vortexclient.config.ClientSettings.get().theme = "Mist"; com.vortexclient.config.ClientSettings.get().cherryView = 2; return new VortexMainMenu();
            case 18: return new com.vortexclient.gui.CrosshairBuilderScreen(menu, com.vortexclient.VortexClient.modules.crosshair);
            case 19: return new net.minecraft.client.gui.GuiScreenResourcePacks(menu);
            case 20: return new ModMenuScreen(menu, com.vortexclient.VortexClient.modules.crosshair);
            case 21: return new ModMenuScreen(menu);
            case 22: com.vortexclient.config.ClientSettings.get().theme = "Sunset"; com.vortexclient.gui.Theme.apply("Sunset"); return new VortexMainMenu();
            case 23: com.vortexclient.config.ClientSettings.get().cherryView = 1; return new VortexMainMenu();
            case 24: return new com.vortexclient.gui.EmoteWheel();
            case 25: return com.vortexclient.gui.HubScreen.settings(menu);
            case 26: com.vortexclient.config.ClientSettings.get().theme = "Sunrise"; com.vortexclient.gui.Theme.apply("Sunrise");
                com.vortexclient.config.ClientSettings.get().cherryView = 0; return new VortexMainMenu();
            case 27: com.vortexclient.config.ClientSettings.get().cherryView = 2; return new VortexMainMenu();
            case 28: return new com.vortexclient.gui.EmoteWheel();
            case 29: return com.vortexclient.gui.HubScreen.settings(menu);
            case 30: lobbySetup(); return new VortexMainMenu();
            case 31: cs().pose = "bed"; return new VortexMainMenu();
            case 32: cs().pose = "log"; cs().party.get(0).pose = "hello"; cs().party.get(1).pose = "sit"; return new VortexMainMenu();
            case 33: cs().pose = "think"; return new VortexMainMenu().show(1, 0, false);
            case 34: return new VortexMainMenu().show(1, 1, false);
            case 35: return new VortexMainMenu().show(2, 0, false);
            case 36: return new VortexMainMenu().show(3, 0, false);
            case 37: return new VortexMainMenu().show(4, 0, false);
            case 38: return new VortexMainMenu().show(0, 0, true);
            case 39: cs().pose = "stand"; cs().spawnStyle = "water"; VortexMainMenu.testSpawnT = 0.98f; return new VortexMainMenu();
            case 40: cs().spawnStyle = "respawn"; cs().pose = "stand"; VortexMainMenu.testSpawnT = 1.5f; return new VortexMainMenu();
            case 41: VortexMainMenu.testSpawnT = 3.2f; return new VortexMainMenu();
            case 42: cs().spawnStyle = "ufo"; VortexMainMenu.testSpawnT = 1.9f; return new VortexMainMenu();
            case 43: VortexMainMenu.testSpawnT = -1; cs().spawnStyle = "none"; cs().theme = "Sunrise"; com.vortexclient.gui.Theme.apply("Sunrise");
                cs().cherryView = 1; return new VortexMainMenu();
            case 46: return new VortexMainMenu().show(1, 2, false);
            case 47: return new VortexMainMenu().show(1, 4, false);
            case 48: return new VortexMainMenu().show(1, 5, false);
            case 49: cs().pose = "hello"; return new VortexMainMenu().show(1, 1, false);
            case 50: return new GuiSelectWorld(menu);
            case 51: return new GuiMultiplayer(menu);
            case 45: return new VortexMainMenu().show(2, 0, false).scrollPass(9999);
            case 52: return new ModMenuScreen(menu);
            case 53: return new com.vortexclient.gui.VortexSettingsScreen(menu, true);
            case 54: return new com.vortexclient.gui.CosmeticsScreen(menu);
            case 55: return new com.vortexclient.gui.WaypointsScreen(menu);
            case 56: return new ModMenuScreen(menu, com.vortexclient.VortexClient.modules.zoom);
            case 57: return new com.vortexclient.gui.VortexSettingsScreen(menu, true).scrollTo(9999);
            case 58: com.vortexclient.gui.KeyCapture.listen(com.vortexclient.VortexClient.modules.zoom.key);
                     return new ModMenuScreen(menu, com.vortexclient.VortexClient.modules.zoom);
            // Sunmarket and Solarium (one layout): both themes, a picked item, a category, search
            case 59: cs().theme = "Sunset"; com.vortexclient.gui.Theme.apply("Sunset"); cs().cherryView = 0;
                     return new VortexMainMenu().show(3, 0, false).select("shop:Eclipse Cape");
            case 60: return new VortexMainMenu().show(3, 16, false).select("shop:Groove");
            case 61: return new VortexMainMenu().show(3, 0, false).search("cape").select("shop:Solstice Bundle");
            case 62: return new VortexMainMenu().show(1, 3, false).select("cape:dusk");
            case 63: cs().theme = "Sunrise"; com.vortexclient.gui.Theme.apply("Sunrise");
                     return new VortexMainMenu().show(3, 0, false);
            case 64: return new VortexMainMenu().show(1, 1, false).select("pose:log");
            case 65: return new VortexMainMenu().show(1, 0, false);
            case 66: return new VortexMainMenu().show(1, 2, false).select("spawn:ufo");
            case 44: cs().cherryView = 2; cs().theme = "Sunset"; com.vortexclient.gui.Theme.apply("Sunset"); return new VortexMainMenu().show(1, 3, false);
            default: return null;
        }
    }

    private static com.vortexclient.config.ClientSettings cs() { return com.vortexclient.config.ClientSettings.get(); }

    /** Lobby design check: two friends in your party, a cape, no spawn-in. */
    private static void lobbySetup() {
        com.vortexclient.config.ClientSettings s = cs();
        s.party.clear();
        s.friends.clear();
        com.vortexclient.config.ClientSettings.Member a = new com.vortexclient.config.ClientSettings.Member("gay_af_");
        a.pose = "think"; a.cape = "blossom"; a.leader = true;
        com.vortexclient.config.ClientSettings.Member b = new com.vortexclient.config.ClientSettings.Member("Notch");
        b.pose = "stand"; b.cape = "dusk";
        s.party.add(a); s.party.add(b);
        s.friends.add(a); s.friends.add(b);
        s.cape = "dawn"; s.pose = "stand"; s.spawnStyle = "none";
        s.theme = "Sunset"; com.vortexclient.gui.Theme.apply("Sunset"); s.cherryView = 0;
    }

    private int worldPhase = -1, worldFrames;
    private long emoteAt;
    private int emoteStep;

    /** Emote wheel + each emote in front view, one screenshot each. True when done. */
    private boolean emoteTest() {
        long now = System.currentTimeMillis();
        if (emoteAt == 0) { emoteAt = now + 1500; mc.thePlayer.rotationPitch = 0; return false; }
        if (now < emoteAt) return false;
        com.vortexclient.emote.Emote[] all = com.vortexclient.emote.Emote.values();
        if (emoteStep == 0) {
            com.vortexclient.gui.EmoteWheel w = new com.vortexclient.gui.EmoteWheel();
            w.testHover = 4;
            mc.displayGuiScreen(w);
            emoteAt = now + 1600;
        } else if (emoteStep == 1) {
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-emote-wheel.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            mc.displayGuiScreen(null);
            mc.gameSettings.hideGUI = true;
            mc.ingameGUI.getChatGUI().clearChatMessages();
            com.vortexclient.emote.Emotes.play(all[0]);
            emoteAt = now + 900;
        } else if (emoteStep - 2 < all.length) {
            int i = emoteStep - 2;
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-emote-" + all[i].name().toLowerCase() + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (i + 1 < all.length) { com.vortexclient.emote.Emotes.play(all[i + 1]); emoteAt = now + 900; }
            else { com.vortexclient.emote.Emotes.stop(); mc.gameSettings.hideGUI = false; emoteStep++; return true; }
        } else return true;
        emoteStep++;
        return false;
    }
    private boolean inWorldTest, savedPause = true;
    private final java.util.Map<com.vortexclient.module.Module, Boolean> savedStates = new java.util.LinkedHashMap<com.vortexclient.module.Module, Boolean>();

    private int menuStep;
    private long menuAt;

    /** HUD editor and Solar Mods over a world, one screenshot each, then quits (run on a copy of the instance). */
    private void menuTest() {
        long now = System.currentTimeMillis();
        if (now < menuAt) return;
        if (menuStep > 0) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "menu-" + menuStep + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        com.vortexclient.gui.HudEditorScreen hud = new com.vortexclient.gui.HudEditorScreen(null);
        com.vortexclient.module.HudModule ks = com.vortexclient.VortexClient.modules.hud().get(2);
        switch (++menuStep) {
            case 1: com.vortexclient.gui.HudEditorScreen.testIntro = 0.5f; mc.displayGuiScreen(hud); break;
            case 2: com.vortexclient.gui.HudEditorScreen.testIntro = 1.2f; mc.displayGuiScreen(hud); break;
            case 3: com.vortexclient.gui.HudEditorScreen.testIntro = 5; com.vortexclient.gui.HudEditorScreen.testRoll = 0; mc.displayGuiScreen(hud); break;
            case 4: com.vortexclient.gui.HudEditorScreen.testRoll = 1; mc.displayGuiScreen(hud); break;
            case 5: mc.displayGuiScreen(new ModMenuScreen(hud)); break;
            case 6: mc.displayGuiScreen(new ModMenuScreen(hud).show(1)); break;
            case 7: ks.x = 0.01f; ks.y = 0.9f; mc.displayGuiScreen(new com.vortexclient.gui.HudEditorScreen(null, ks).closePopup()); break;
            case 8: ks.x = 1f; ks.y = 0f; ks.hidden = true; ks.locked = true; mc.displayGuiScreen(new com.vortexclient.gui.HudEditorScreen(null, ks).closePopup()); break;
            case 9: ks.hidden = false; ks.locked = false; ks.opacity.set(40.0); for (com.vortexclient.module.HudModule x : com.vortexclient.VortexClient.modules.hud()) if (x.getId().equals("inventory_hud")) x.opacity.set(40.0);
                com.vortexclient.module.hud.ScoreboardHud.INSTANCE.border.set(true); com.vortexclient.module.hud.ScoreboardHud.INSTANCE.radius.set(5.0); com.vortexclient.module.hud.ScoreboardHud.INSTANCE.padding.set(5.0);
                com.vortexclient.module.hud.ScoreboardHud.INSTANCE.scale.set(1.5); mc.displayGuiScreen(hud); break;
            case 10: mc.displayGuiScreen(new ModMenuScreen(hud, com.vortexclient.module.hud.ScoreboardHud.INSTANCE)); break;
            case 11: mc.displayGuiScreen(com.vortexclient.gui.SolarMenu.screen("Settings", hud)); break;
            case 12: mc.displayGuiScreen(com.vortexclient.gui.SolarMenu.screen("Cosmetics", hud)); break;
            case 13: mc.displayGuiScreen(com.vortexclient.gui.SolarMenu.screen("Waypoints", hud)); break;
            case 14: com.vortexclient.VortexClient.LOG.info("MENU TEST reopen: {}", com.vortexclient.gui.SolarMenu.start().getClass().getSimpleName()); mc.displayGuiScreen(null); break;
            default: mc.shutdown();
        }
        menuAt = now + 2500;
    }

    /** Flat creative world: crosshair and music widget in game, then the pause menu. Test only. */
    private float savedFov = 70;

    private void worldTest() {
        com.vortexclient.module.ModuleManager mm = com.vortexclient.VortexClient.modules;
        if (worldPhase < 0) {
            worldPhase = 0;
            if (Boolean.getBoolean("vortex.autoshot.allMods")) {
                for (com.vortexclient.module.Module m : mm.all()) { savedStates.put(m, m.isEnabled()); m.setEnabled(true); }
            }
            mm.crosshair.setEnabled(true);
            mm.crosshair.style.set("Pixel art");
            mm.crosshair.art.set(com.vortexclient.module.mods.CrosshairArt.preset("Ring + dot", 32).encode());
            for (com.vortexclient.module.HudModule h : mm.hud()) if (h.getName().equals("Music")) { h.setEnabled(true); h.getSettings(); ((com.vortexclient.module.hud.MusicHud) h).showIdle.set(true); }
            mc.displayGuiScreen(null);
            savedPause = mc.gameSettings.pauseOnLostFocus;
            mc.gameSettings.pauseOnLostFocus = false;      // the test window isn't focused
            net.minecraft.world.WorldSettings ws = new net.minecraft.world.WorldSettings(1201L,
                    net.minecraft.world.WorldSettings.GameType.CREATIVE, false, false, net.minecraft.world.WorldType.FLAT);
            ws.enableCommands();
            mc.launchIntegratedServer("vortex-autoshot", "Vortex Test", ws);
            return;
        }
        if (mc.theWorld == null || mc.thePlayer == null) return;
        if (worldFrames == 60 && Boolean.getBoolean("vortex.autoshot.newMods")) {
            // Halo + Gravity + Afterglow test: a mob, an armour stand and dropped items in front, record a few seconds
            for (com.vortexclient.module.Module m : mm.all()) {
                String id = m.getId();
                if (id.equals("hitboxes") || id.equals("item_physics") || id.equals("recorder")) { savedStates.put(m, m.isEnabled()); m.setEnabled(true); }
            }
            for (String c : new String[]{"/summon Zombie ~2 ~ ~5 {NoAI:1,CustomName:\"Target\",CustomNameVisible:1}", "/summon ArmorStand ~-2 ~ ~5",
                    "/summon Item ~0.5 ~1 ~2.5 {Item:{id:diamond_sword,Count:1}}", "/summon Item ~-0.6 ~1 ~2.8 {Item:{id:ender_pearl,Count:3}}",
                    "/summon Item ~1.2 ~1 ~3.2 {Item:{id:wool,Count:16,Damage:14}}", "/summon Item ~-1.4 ~2 ~3 {Item:{id:golden_apple,Count:2}}"})
                mc.thePlayer.sendChatMessage(c);
            mc.thePlayer.rotationPitch = 30;
        }
        if (worldFrames == 120 && Boolean.getBoolean("vortex.autoshot.newMods") && worldPhase == 0) Afterglow.toggleRecording();
        if (Boolean.getBoolean("vortex.autoshot.hitTest") && worldPhase == 0) {
            // Sunburn + Focal Point: a zombie right under the crosshair, hurt just before the screenshot
            if (worldFrames == 60) {
                for (com.vortexclient.module.Module m : mm.all()) {
                    String id = m.getId();
                    if (id.equals("hit_color") || id.equals("target_crosshair") || id.equals("crosshair")) { savedStates.put(m, m.isEnabled()); m.setEnabled(true); }
                }
                com.vortexclient.module.mods.HitColor.INSTANCE.color.set(0xFF2E7BFF);
                com.vortexclient.module.mods.HitColor.INSTANCE.opacity.set(60.0);
                com.vortexclient.module.mods.FocalPoint.INSTANCE.color.set(0xFF34C759);
                com.vortexclient.module.mods.FocalPoint.INSTANCE.size.set(200.0);
                com.vortexclient.module.mods.FocalPoint.INSTANCE.targets.set("Players + mobs");
                mc.thePlayer.sendChatMessage("/summon Zombie ~ ~ ~2.2 {NoAI:1}");
                mc.thePlayer.rotationYaw = 0; mc.thePlayer.rotationPitch = 15;
            }
            if (worldFrames > 60) { mc.thePlayer.rotationYaw = 0; mc.thePlayer.rotationPitch = 15; }
            if (worldFrames >= 150 && worldFrames % 6 == 0) mc.thePlayer.sendChatMessage("/effect @e[type=Zombie] 6 1 0");   // instant health hurts undead
        }
        if (Boolean.getBoolean("vortex.autoshot.items") && worldPhase == 0) {
            // Gravity close-up: blocks and flat items resting on the ground right in front, seen from above
            if (worldFrames == 40) {
                for (com.vortexclient.module.Module m : mm.all()) if (m.getId().equals("item_physics")) { savedStates.put(m, m.isEnabled()); m.setEnabled(true); }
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
        if (Boolean.getBoolean("vortex.autoshot.waypoints") && worldPhase == 0) {
            // Waypoints in front, to the side and behind; then the Waypoints tab and the inventory's Sun Client button
            if (worldFrames == 60) {
                for (com.vortexclient.module.Module m : mm.all()) if (m.getId().equals("waypoints")) { savedStates.put(m, m.isEnabled()); m.setEnabled(true); }
                int px = (int) Math.floor(mc.thePlayer.posX), py = (int) Math.floor(mc.thePlayer.posY), pz = (int) Math.floor(mc.thePlayer.posZ);
                WaypointStore.add("Base", px + 4, py, pz + 30, false);
                WaypointStore.add("Cherry Grove", px - 25, py, pz + 90, false);
                WaypointStore.add("Death", px + 10, py, pz - 40, true);
            }
            if (worldFrames > 60) { mc.thePlayer.rotationYaw = 0; mc.thePlayer.rotationPitch = 0; }
            if (worldFrames == 140) mc.displayGuiScreen(new com.vortexclient.gui.WaypointsScreen(null));
            if (worldFrames == 158) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-wp-tab.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (worldFrames == 160) mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(mc.thePlayer));
            if (worldFrames == 178) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-inventory.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (worldFrames == 180) mc.displayGuiScreen(null);
        }
        if (Boolean.getBoolean("vortex.autoshot.skins3d") && worldPhase == 0) {
            // 3D Skins: your player from the front with the voxel layer, the same without it, then first person
            com.vortexclient.module.mods.SkinLayers3D sk = com.vortexclient.module.mods.SkinLayers3D.INSTANCE;
            if (worldFrames == 40) { savedStates.put(sk, sk.isEnabled()); sk.setEnabled(true); mc.gameSettings.hideGUI = true; }
            if (worldFrames > 40) {   // camera from the front, body turned a little so the depth shows; narrow FOV = close-up
                net.minecraft.client.entity.EntityPlayerSP p = mc.thePlayer;
                p.rotationYaw = p.prevRotationYaw = 200; p.rotationPitch = p.prevRotationPitch = 10;
                p.rotationYawHead = p.prevRotationYawHead = p.renderYawOffset = p.prevRenderYawOffset = 235;
                if (worldFrames == 41) savedFov = mc.gameSettings.fovSetting;
                mc.gameSettings.fovSetting = worldFrames < 150 ? 40 : savedFov;
            }
            if (worldFrames > 40 && worldFrames < 121) mc.gameSettings.thirdPersonView = 2;
            if (worldFrames == 100) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-skins3d-on.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (worldFrames == 101) sk.setEnabled(false);
            if (worldFrames == 120) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-skins3d-off.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (worldFrames == 121) { sk.setEnabled(true); mc.gameSettings.thirdPersonView = 1; }
            if (worldFrames == 140) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-skins3d-back.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (worldFrames == 150) { mc.gameSettings.thirdPersonView = 0; mc.gameSettings.hideGUI = false; }
            if (worldFrames == 170) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-skins3d-hand.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        }
        if (Boolean.getBoolean("vortex.autoshot.orbit") && worldPhase == 0) {
            // the Right Shift orbit: opening, resting, pointing at Mods, pointing at Locker; then Mods from it
            int[] at = {60, 90, 120, 150, 180, 210, 240, 270, 300, 330, 360};
            // .orbitSlow=N spaces the shots N times wider (Retina Menus only pauses ~250 ms after each 1x/2x switch)
            int slow = Integer.getInteger("vortex.autoshot.orbitSlow", 1);
            for (int i = 0; i < at.length; i++) at[i] *= slow;
            for (int i = 0; i < at.length; i++) {
                if (worldFrames == at[i] - 18 * slow) {
                    com.vortexclient.gui.OrbitScreen.testOpen = i == 0 ? 0.45f : 1f;
                    com.vortexclient.gui.OrbitScreen.testPick = i == 2 ? 0 : i == 3 ? 2 : -1;
                    if (i == 4) com.vortexclient.config.ClientSettings.get().menuMod = "";
                    com.vortexclient.config.ClientSettings cs = com.vortexclient.config.ClientSettings.get();
                    if (i == 8) {   // a different look: Aurora, square corners, notched buttons, dot switches, outline cards with glow
                        lookSaved = new String[]{cs.lookScheme, cs.lookCorners, cs.lookButtons, cs.lookToggles, cs.lookCards, cs.lookEdges};
                        cs.lookScheme = "Aurora"; cs.lookCorners = "Square"; cs.lookButtons = "Notch"; cs.lookToggles = "Dot"; cs.lookCards = "Outline"; cs.lookEdges = "Glow";
                    }
                    if (i >= 7) { com.vortexclient.gui.OrbitScreen.testOpen = 1f; }
                    if (i == 7 || i == 8) { mc.displayGuiScreen(new com.vortexclient.gui.ModMenuScreen(new com.vortexclient.gui.OrbitScreen()).show(1)); continue; }
                    if (i == 9) { mc.displayGuiScreen(new com.vortexclient.gui.CosmeticsScreen(new com.vortexclient.gui.OrbitScreen())); continue; }
                    if (i == 10) { cs.lookCards = "Raised"; cs.lookEdges = "Hairline"; cs.lookToggles = "Pill"; cs.lookCorners = "Extra round"; cs.lookScheme = "Tide";
                        mc.displayGuiScreen(new com.vortexclient.gui.ModMenuScreen(new com.vortexclient.gui.OrbitScreen())); continue; }
                    mc.displayGuiScreen(i == 4 ? new com.vortexclient.gui.ModMenuScreen(new com.vortexclient.gui.OrbitScreen())
                            : i == 5 ? new com.vortexclient.gui.CosmeticsScreen(new com.vortexclient.gui.OrbitScreen())
                            : i == 6 ? new com.vortexclient.gui.SunmarketScreen(new com.vortexclient.gui.OrbitScreen()) : new com.vortexclient.gui.OrbitScreen());
                }
                if (worldFrames == at[i]) ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-orbit-" + i + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            }
            if (worldFrames == 361) { if (lookSaved != null) { com.vortexclient.config.ClientSettings cs = com.vortexclient.config.ClientSettings.get(); cs.lookScheme = lookSaved[0]; cs.lookCorners = lookSaved[1]; cs.lookButtons = lookSaved[2]; cs.lookToggles = lookSaved[3]; cs.lookCards = lookSaved[4]; cs.lookEdges = lookSaved[5]; cs.save(); } mc.displayGuiScreen(null); com.vortexclient.gui.OrbitScreen.testOpen = -1; com.vortexclient.gui.OrbitScreen.testPick = -1; }
        }
        if (Boolean.getBoolean("vortex.autoshot.emotes") && worldPhase == 0 && worldFrames >= 60 && !emoteTest()) return;
        if (Boolean.getBoolean("vortex.autoshot.menu") && worldFrames >= 120 && (menuAt > 0 || (menuAt = System.currentTimeMillis() + 6000) > 0)) { menuTest(); return; }
        if (++worldFrames < 200 + Integer.getInteger("vortex.autoshot.holdFrames", 0)) return;
        if (worldPhase == 0) {
            if (Boolean.getBoolean("vortex.autoshot.newMods") && Afterglow.recording()) { Afterglow.toggleRecording(); Afterglow.saveShadow(); }
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-world.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            saveAlpha(new java.io.File(mc.mcDataDir, "screenshots/vortex-world-alpha.png"));
            mc.displayGuiScreen(new net.minecraft.client.gui.GuiIngameMenu());
            worldPhase = 1;
            worldFrames = 120;
        } else {
            if (Afterglow.saving()) { worldFrames--; return; }           // let a shadow-rewind save finish
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-pause.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            mc.gameSettings.pauseOnLostFocus = savedPause;
            mm.crosshair.setEnabled(false);
            for (java.util.Map.Entry<com.vortexclient.module.Module, Boolean> e : savedStates.entrySet()) e.getKey().setEnabled(e.getValue());
            for (com.vortexclient.module.HudModule h : mm.hud()) if (h.getName().equals("Music")) { h.setEnabled(false); ((com.vortexclient.module.hud.MusicHud) h).showIdle.set(false); }
            if (Boolean.getBoolean("vortex.autoshot.waypoints"))
                for (WaypointStore.Waypoint w : new java.util.ArrayList<WaypointStore.Waypoint>(WaypointStore.here())) WaypointStore.remove(w);
            com.vortexclient.VortexClient.config.save(mm);
            com.vortexclient.config.ClientSettings.get().cherryView = 0;
            mc.shutdown();
        }
    }

    private String[] lookSaved;
    private int waitFrames;

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (step < 0) {
            if (!(mc.currentScreen instanceof VortexMainMenu)) {          // wait for the title screen
                if (++waitFrames % 600 == 0) com.vortexclient.VortexClient.LOG.info("AutoShot waiting for the title screen, showing {}",
                        mc.currentScreen == null ? "no screen" : mc.currentScreen.getClass().getName());
                return;
            }
            step = Integer.getInteger("vortex.autoshot.from", 0);
            String preset = System.getProperty("vortex.autoshot.preset");      // test a preset (e.g. "Max quality")
            if (preset != null) com.vortexclient.VortexClient.LOG.info("Preset {}: {}", preset,
                    com.vortexclient.module.Presets.apply(preset.replace('_', ' ')));
            if (Boolean.getBoolean("vortex.autoshot.worldOnly")) { inWorldTest = true; return; }
            frames = 0;
            mc.displayGuiScreen(screen(step));
            return;
        }
        if (inWorldTest) { worldTest(); return; }
        if (frames == 0) stepStart = System.currentTimeMillis();
        if (++frames < 90 || System.currentTimeMillis() - stepStart < 3000) return;   // 90 frames and 3 s, whatever the FPS
        if (step == 0 && Boolean.getBoolean("vortex.autoshot.fullscreen") && fsPhase < 2) {
            // fullscreen check: toggle, keep rendering, log the size the game sees
            com.vortexclient.VortexClient.LOG.info("AutoShot fullscreen phase {}: display {}x{}, mac fullscreen={}",
                    fsPhase, mc.displayWidth, mc.displayHeight, MacFullscreen.available() && MacFullscreen.isFullscreen());
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-fs" + fsPhase + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            mc.toggleFullscreen();
            fsPhase++;
            frames = -60;
            return;
        }
        com.vortexclient.VortexClient.LOG.info("AutoShot display: game {}x{}, window {}x{} points, scale {}, retina {}, gui scale {}",
                mc.displayWidth, mc.displayHeight, org.lwjgl.opengl.Display.getWidth(), org.lwjgl.opengl.Display.getHeight(),
                org.lwjgl.opengl.Display.getPixelScaleFactor(), Retina.enabled(), new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor());
        com.vortexclient.VortexClient.LOG.info("AutoShot {}: {}", step, mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getName());
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-" + step + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        step++;
        frames = 0;
        GuiScreen next = screen(step);
        if (next == null && Boolean.getBoolean("vortex.autoshot.world")) { inWorldTest = true; worldTest(); return; }
        if (next == null) {
            com.vortexclient.config.ClientSettings.get().theme = "Mist"; // test only; nothing saved
            com.vortexclient.config.ClientSettings.get().cherryView = 0;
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
