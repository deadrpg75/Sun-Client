package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.ActionSetting;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.settings.GameSettings;
import org.lwjgl.opengl.Display;

/**
 * FPS options. Hooks live in MixinMinecraft, MixinRenderManager and MixinTileEntityRendererDispatcher.
 */
public class Performance extends Module {
    public static Performance INSTANCE;

    public final NumberSetting entityCull = add(new NumberSetting("Entity render distance", 48, 0, 128, 8, " blocks").zeroLabel("Vanilla"));
    public final BoolSetting cullPlayers = add(new BoolSetting("Apply to players", false));
    public final BoolSetting behindWalls = add(new BoolSetting("Skip entities behind walls", true));
    public final BoolSetting hologramText = add(new BoolSetting("Skip floating text behind walls", true));
    public final NumberSetting tileCull = add(new NumberSetting("Chest/sign/skull distance", 32, 0, 64, 4, " blocks").zeroLabel("Vanilla"));
    public final NumberSetting unfocusedFps = add(new NumberSetting("FPS when tabbed out", 15, 0, 60, 5, "").zeroLabel("Unlimited"));
    public final BoolSetting skipGlErrorChecks = add(new BoolSetting("Skip GL error checks", true));
    public final BoolSetting hudCache = add(new BoolSetting("HUD caching", true));
    public final BoolSetting itemCache = add(new BoolSetting("Cache item models", true));
    public final BoolSetting batchModels = add(new BoolSetting("Batch player models", true));
    public final BoolSetting batchText = add(new BoolSetting("Batch text", true));
    public final BoolSetting quadTriangles = add(new BoolSetting("Draw chunks as triangles", true));
    public final BoolSetting groupArmour = add(new BoolSetting("Group armour of all players", true));
    public final BoolSetting groupNameTags = add(new BoolSetting("Group name tags", true));
    /** Below 100% the world is drawn smaller and stretched; the HUD stays sharp (util/WorldResolution). */
    public final NumberSetting worldResolution = add(new NumberSetting("World resolution", 100, 50, 100, 5, "%"));
    public final BoolSetting replayHud = add(new BoolSetting("Reuse scoreboard and chat", true));
    public final NumberSetting hudRefresh = add(new NumberSetting("HUD refresh rate", 60, 20, 240, 10, " fps"));
    public final ActionSetting competitive = add(new ActionSetting("Competitive video settings", "Apply", new Runnable() {
        public void run() { applyCompetitiveSettings(); }
    }));

    public Performance() {
        super("Solar Flare", "FPS boost with competitive presets", Category.PERFORMANCE, true);
        withId("fps_boost");
        INSTANCE = this;
    }

    @Override
    public void onTick() {
        if (behindWalls.on()) com.sunclient.util.EntityOcclusion.tick();
        else com.sunclient.util.EntityOcclusion.clear();
    }

    @Override
    protected void onDisable() { com.sunclient.util.EntityOcclusion.clear(); }

    /** Hypixel-style FPS preset: everything that costs frames without helping you fight. */
    public void applyCompetitiveSettings() {
        GameSettings gs = mc.gameSettings;
        gs.fancyGraphics = false;
        gs.ambientOcclusion = 0;
        gs.clouds = 0;
        gs.particleSetting = 2;
        gs.entityShadows = false;
        gs.useVbo = true;
        gs.enableVsync = false;
        gs.renderDistanceChunks = Math.min(gs.renderDistanceChunks, com.sunclient.util.Hardware.fastRenderDistance());
        gs.limitFramerate = (int) GameSettings.Options.FRAMERATE_LIMIT.getValueMax(); // "Unlimited"
        Display.setVSyncEnabled(false);
        if (gs.mipmapLevels != 0) gs.setOptionFloatValue(GameSettings.Options.MIPMAP_LEVELS, 0f);
        // Measured on an M4 Mac (Retina, superflat): drawing straight to the window instead of through
        // Minecraft's off-screen framebuffer took looking-forward FPS from ~550 to ~850.
        gs.fboEnable = false;
        // OptiFine: Render Regions cost ~70% of the FPS on Apple's OpenGL but help on Windows drivers; Fast Render helps.
        setOptiFine(gs, "ofRenderRegions", !com.sunclient.util.OS.isMac());
        setOptiFine(gs, "ofFastRender", true);
        setOptiFine(gs, "ofSmoothFps", false);
        gs.saveOptions();
        if (mc.renderGlobal != null) mc.renderGlobal.loadRenderers();
    }

    private static void setOptiFine(GameSettings gs, String field, boolean value) {
        try {
            java.lang.reflect.Field f = GameSettings.class.getField(field);
            f.setBoolean(gs, value);
        } catch (Throwable ignored) {
            // OptiFine isn't installed
        }
    }
}
