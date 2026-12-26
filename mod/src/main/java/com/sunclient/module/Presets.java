package com.sunclient.module;

import com.sunclient.SunClient;
import com.sunclient.config.ClientSettings;
import com.sunclient.module.mods.Performance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import org.lwjgl.opengl.Display;

/**
 * One-click setups for Sun Mods: "Max FPS" (competitive video settings,
 * OptiFine Fast Render / Fast Math, no animations, Skybeat off), "Balanced" and "Max quality". Each one sets
 * Sun mods, Minecraft's video options, OptiFine's options and the Retina mode. HUD layout and mods with no
 * FPS or quality effect are left alone.
 */
public final class Presets {
    public static final String MAX_FPS = "Max FPS", BALANCED = "Balanced", MAX_QUALITY = "Max quality";
    public static final String[] ALL = {MAX_FPS, BALANCED, MAX_QUALITY};

    private Presets() {}

    /** Applies a preset. Returns a note for the user (e.g. that Retina changes need a restart), or null. */
    public static String apply(String preset) {
        ProfileTracker.begin();
        try { return applyQuiet(preset); } finally { ProfileTracker.end(); ProfileTracker.select(""); }
    }

    private static String applyQuiet(String preset) {
        Minecraft mc = Minecraft.getMinecraft();
        GameSettings gs = mc.gameSettings;
        boolean fps = MAX_FPS.equals(preset), quality = MAX_QUALITY.equals(preset);

        StringBuilder failed = new StringBuilder();
        // ---- Sun mods
        try {
        module("skybeat", !fps);
        module("fullbright", false);
        module("low_fire", !quality);
        module("clear_weather", fps);
        module("fps_boost", true);
        Performance perf = Performance.INSTANCE;
        if (perf != null) {
            perf.hudCache.set(true);
            perf.hudRefresh.set(quality ? 120.0 : 60.0);
            perf.entityCull.set(fps ? 48.0 : quality ? 0.0 : 64.0);
            perf.tileCull.set(fps ? 32.0 : quality ? 0.0 : 48.0);
            perf.skipGlErrorChecks.set(true);
        }
        } catch (Throwable t) { failed.append(" Sun mods"); SunClient.LOG.warn("Preset: Sun mods failed", t); }

        // ---- Minecraft video settings
        try {
        int distance = fps ? com.sunclient.util.Hardware.fastRenderDistance() : quality ? 16 : 12;
        gs.setOptionFloatValue(GameSettings.Options.RENDER_DISTANCE, distance);
        gs.renderDistanceChunks = distance;
        gs.fancyGraphics = quality;
        gs.ambientOcclusion = fps ? 0 : quality ? 2 : 1;
        gs.clouds = fps ? 0 : quality ? 2 : 1;
        gs.particleSetting = fps ? 2 : quality ? 0 : 1;
        gs.entityShadows = quality;
        gs.useVbo = true;
        gs.enableVsync = false;
        gs.limitFramerate = (int) GameSettings.Options.FRAMERATE_LIMIT.getValueMax();   // unlimited
        Display.setVSyncEnabled(false);
        gs.fboEnable = false;                      // the framebuffer blit is the big Retina cost on Apple GL
        int mip = fps ? 0 : quality ? 4 : 2;
        if (gs.mipmapLevels != mip) gs.setOptionFloatValue(GameSettings.Options.MIPMAP_LEVELS, mip);
        } catch (Throwable t) { failed.append(" video"); SunClient.LOG.warn("Preset: video settings failed", t); }

        // ---- OptiFine (ignored without it). Ints: 0 default, 1 fast, 2 fancy, 3 off.
        // Fog off except Max quality: it faded the last chunks into the sky (looked like they were whitening out).
        of(gs, "ofFogType", quality ? 2 : 3);
        of(gs, "ofAoLevel", fps ? 0f : quality ? 1f : 0.5f);      // OptiFine's smooth lighting level
        of(gs, "ofFastRender", true);              // no visual change, big FPS win
        of(gs, "ofFastMath", !quality);
        of(gs, "ofRenderRegions", !com.sunclient.util.OS.isMac());   // ~70% slower on Apple's OpenGL, faster on NVIDIA / AMD / Intel
        of(gs, "ofSmoothFps", false);
        of(gs, "ofSmartAnimations", true);
        of(gs, "ofLazyChunkLoading", fps);
        for (String a : new String[]{"ofAnimatedFire", "ofAnimatedPortal", "ofAnimatedRedstone", "ofAnimatedExplosion",
                "ofAnimatedFlame", "ofAnimatedSmoke", "ofAnimatedTerrain", "ofAnimatedTextures", "ofWaterParticles",
                "ofPortalParticles", "ofPotionParticles", "ofFireworkParticles", "ofDrippingWaterLava", "ofRainSplash", "ofVoidParticles"}) {
            of(gs, a, !fps);
        }
        of(gs, "ofClouds", fps ? 3 : quality ? 2 : 1);
        of(gs, "ofBetterGrass", fps ? 3 : quality ? 2 : 1);
        of(gs, "ofConnectedTextures", fps ? 3 : quality ? 2 : 1);
        of(gs, "ofDynamicLights", fps ? 3 : quality ? 2 : 3);
        of(gs, "ofTrees", fps ? 1 : quality ? 2 : 0);
        of(gs, "ofDroppedItems", fps ? 1 : quality ? 2 : 0);
        of(gs, "ofCustomSky", !fps);
        of(gs, "ofSwampColors", !fps);
        of(gs, "ofSmoothBiomes", !fps);
        of(gs, "ofRandomEntities", !fps);
        of(gs, "ofEmissiveTextures", !fps);
        of(gs, "ofCustomEntityModels", !fps);
        of(gs, "ofShowGlErrors", false);
        try {
            gs.saveOptions();
            if (mc.renderGlobal != null) mc.renderGlobal.loadRenderers();
        } catch (Throwable t) { failed.append(" saving"); SunClient.LOG.warn("Preset: saving failed", t); }

        // ---- Retina: off for Max FPS, else Menus only (on Windows this is "High resolution", which stays on)
        ClientSettings cs = ClientSettings.get();
        boolean wasOn = cs.retina;
        cs.retina = !(fps && com.sunclient.util.OS.isMac());
        cs.lowResWorld = !quality;
        cs.save();
        cs.preset = preset;
        cs.impactView = quality ? "quality" : fps ? "fps" : "balanced";
        cs.save();
        SunClient.config.save(SunClient.modules);
        SunClient.LOG.info("Preset {}: render distance {}, fancy {}, mipmaps {}", preset, gs.renderDistanceChunks, gs.fancyGraphics, gs.mipmapLevels);
        if (failed.length() > 0) return "Some settings couldn't change:" + failed + ".";
        return cs.retina == wasOn ? null : cs.retina ? "Retina turns on next time you start the game." : "Retina turns off next time you start the game.";
    }

    private static void module(String id, boolean on) {
        for (Module m : SunClient.modules.all()) if (m.getId().equals(id)) m.setEnabled(on);
    }

    private static void of(GameSettings gs, String field, Object value) {
        try {
            java.lang.reflect.Field f = GameSettings.class.getField(field);
            if (f.getType() == boolean.class) f.setBoolean(gs, (Boolean) value);
            else if (f.getType() == int.class) f.setInt(gs, (Integer) value);
            else if (f.getType() == float.class) f.setFloat(gs, (Float) value);
            else if (f.getType() == double.class) f.setDouble(gs, ((Float) value).doubleValue());
        } catch (Throwable ignored) {
            // OptiFine isn't installed, or this OptiFine has no such option
        }
    }
}
