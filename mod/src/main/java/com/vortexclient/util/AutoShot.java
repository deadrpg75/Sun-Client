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
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Design check, only active with -Dvortex.autoshot=true: opens each themed screen in turn, saves a
 * screenshot of it to screenshots/vortex-*.png, then quits.
 */
public final class AutoShot {
    public static boolean enabled() { return Boolean.getBoolean("vortex.autoshot"); }

    private final Minecraft mc = Minecraft.getMinecraft();
    private int step = -1, frames, fsPhase;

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
            case 7: return new com.vortexclient.gui.ForgeModsScreen(menu);
            case 8: return new GuiSelectWorld(menu);
            case 9: return new net.minecraft.client.gui.GuiCreateWorld(menu);
            case 10: return new GuiMultiplayer(menu);
            case 11: return new GuiOptions(menu, mc.gameSettings);
            case 12: return new GuiVideoSettings(new GuiOptions(menu, mc.gameSettings), mc.gameSettings);
            case 13: return new com.vortexclient.gui.HudEditorScreen(menu, com.vortexclient.VortexClient.modules.hud().get(0));
            case 14: com.vortexclient.config.ClientSettings.get().theme = "Midnight"; return new VortexMainMenu();
            case 15: return new GuiSelectWorld(menu);
            case 16: com.vortexclient.config.ClientSettings.get().theme = "Mist"; com.vortexclient.gui.Theme.apply("Mist");
                     return new com.vortexclient.gui.VortexSettingsScreen(menu); // it saves on close, so restore first
            case 17: com.vortexclient.config.ClientSettings.get().theme = "Mist"; com.vortexclient.config.ClientSettings.get().cherryView = 2; return new VortexMainMenu();
            case 18: return new com.vortexclient.gui.CrosshairBuilderScreen(menu, com.vortexclient.VortexClient.modules.crosshair);
            case 19: return new net.minecraft.client.gui.GuiScreenResourcePacks(menu);
            case 20: return new ModMenuScreen(menu, com.vortexclient.VortexClient.modules.crosshair);
            case 21: return new ModMenuScreen(menu);
            default: return null;
        }
    }

    private int worldPhase = -1, worldFrames;
    private boolean inWorldTest, savedPause = true;
    private final java.util.Map<com.vortexclient.module.Module, Boolean> savedStates = new java.util.LinkedHashMap<com.vortexclient.module.Module, Boolean>();

    /** Flat creative world: crosshair and music widget in game, then the pause menu. Test only. */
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
        if (worldFrames == 60) {   // a server-style sidebar scoreboard, like a duels lobby
            for (String c : new String[]{"/scoreboard objectives add duels dummy DUELS", "/scoreboard objectives setdisplay sidebar duels",
                    "/scoreboard players set Wins duels 12", "/scoreboard players set Losses duels 5", "/scoreboard players set Streak duels 6",
                    "/scoreboard players set www.example.org duels 0"}) mc.thePlayer.sendChatMessage(c);
        }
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
            com.vortexclient.VortexClient.config.save(mm);
            com.vortexclient.config.ClientSettings.get().theme = "Mist";
            com.vortexclient.config.ClientSettings.get().cherryView = 0;
            mc.shutdown();
        }
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (step < 0) {
            if (!(mc.currentScreen instanceof VortexMainMenu)) return; // wait for the title screen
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
        if (++frames < 90) return;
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
