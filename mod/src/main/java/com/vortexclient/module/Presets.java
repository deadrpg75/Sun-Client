package com.vortexclient.module;

import com.vortexclient.VortexClient;
import com.vortexclient.config.ClientSettings;
import com.vortexclient.module.mods.Performance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import org.lwjgl.opengl.Display;

/**
 * One-click setups for Vortex Mods: "Max FPS" (the owner's tuned Final instance: competitive video settings,
 * OptiFine Fast Render / Fast Math, no animations, Skybeat off), "Balanced" and "Max quality". Each one sets
 * Vortex mods, Minecraft's video options, OptiFine's options and the Retina mode. HUD layout and mods with no
 * FPS or quality effect are left alone.
 */
public final class Presets {
    public static final String MAX_FPS = "Max FPS", BALANCED = "Balanced", MAX_QUALITY = "Max quality";
    public static final String[] ALL = {MAX_FPS, BALANCED, MAX_QUALITY};

    private Presets() {}

    /** Applies a preset. Returns a note for the user (e.g. that Retina changes need a restart), or null. */
    public static String apply(String preset) {
        Minecraft mc = Minecraft.getMinecraft();
        GameSettings gs = mc.gameSettings;
        boolean fps = MAX_FPS.equals(preset), quality = MAX_QUALITY.equals(preset);

        // ---- Vortex mods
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

        // ---- Minecraft video settings
        gs.renderDistanceChunks = fps ? 8 : quality ? 16 : 12;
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

        // ---- OptiFine (ignored without it). Ints: 0 default, 1 fast, 2 fancy, 3 off.
        of(gs, "ofFastRender", true);              // no visual change, big FPS win
        of(gs, "ofFastMath", !quality);
        of(gs, "ofRenderRegions", false);          // ~70% slower on Apple's OpenGL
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
        gs.saveOptions();
        if (mc.renderGlobal != null) mc.renderGlobal.loadRenderers();

        // ---- Retina: Menus only is the recommended mode (sharp menus, in-game FPS the same as Off)
        ClientSettings cs = ClientSettings.get();
        boolean wasOn = cs.retina;
        cs.retina = true;
        cs.lowResWorld = !quality;
        cs.save();
        VortexClient.config.save(VortexClient.modules);
        return !wasOn ? "Retina turns on next time you start the game." : null;
    }

    private static void module(String id, boolean on) {
        for (Module m : VortexClient.modules.all()) if (m.getId().equals(id)) m.setEnabled(on);
    }

    private static void of(GameSettings gs, String field, Object value) {
        try {
            java.lang.reflect.Field f = GameSettings.class.getField(field);
            if (f.getType() == boolean.class) f.setBoolean(gs, (Boolean) value);
            else if (f.getType() == int.class) f.setInt(gs, (Integer) value);
        } catch (Throwable ignored) {
            // OptiFine isn't installed, or this OptiFine has no such option
        }
    }
}
