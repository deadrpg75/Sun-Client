package com.vortexclient.module.mods;

import com.vortexclient.VortexClient;
import com.vortexclient.module.setting.KeySetting;
import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.ActionSetting;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ModeSetting;
import com.vortexclient.module.setting.NumberSetting;

/**
 * Afterglow: records the game window to .mp4 (hardware H.264, no screen-recording permission needed: it reads
 * Minecraft's own frames). Shadow rewind keeps the last N seconds so you can save a clip after it happened.
 * Keys: F9 start / stop, F10 save the last N seconds (Controls). Also in the pause menu. Files: recordings/.
 * No sound yet.
 */
public class AfterglowMod extends Module {
    public static AfterglowMod INSTANCE;

    public final KeySetting key = add(new KeySetting("Record key", VortexClient.AFTERGLOW_RECORD));
    public final KeySetting key1 = add(new KeySetting("Save last seconds key", VortexClient.AFTERGLOW_SAVE));
    public final BoolSetting shadow = add(new BoolSetting("Shadow rewind (keep the last seconds)", true));
    public final NumberSetting length = add(new NumberSetting("Rewind length", 30, 10, 300, 10, " s"));
    public final ModeSetting fps = add(new ModeSetting("Frame rate", "60 fps", "30 fps"));
    public final ModeSetting quality = add(new ModeSetting("Quality", "High", "Medium", "Low"));
    public final ModeSetting resolution = add(new ModeSetting("Resolution", "Native", "1080p", "720p"));
    public final ActionSetting folder = add(new ActionSetting("Recordings", "Open folder", new Runnable() {
        public void run() { com.vortexclient.util.Afterglow.openFolder(); }
    }));

    public AfterglowMod() {
        super("Afterglow", "Record clips (F9), or save the last 30 seconds after it happened (F10)", Category.MODS, false);
        withId("recorder");
        INSTANCE = this;
    }

    public int fpsValue() { return fps.is("30 fps") ? 30 : 60; }

    public int kbps() { return quality.is("Low") ? 12000 : quality.is("Medium") ? 25000 : 50000; }

    @Override
    protected void onDisable() { com.vortexclient.util.Afterglow.stopAll(); }
}
