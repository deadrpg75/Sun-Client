package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;

/** Turns the walking head bob on or off, whatever the Video settings say (only while this module is on). */
public class ViewBobbing extends Module {
    private final BoolSetting headBob = add(new BoolSetting("Head bobbing", false));
    private boolean savedBob;

    public ViewBobbing() { super("View Bobbing", "Head bobbing while you walk, on or off", Category.MODS, false); withId("view_bobbing"); }

    @Override
    protected void onEnable() {
        savedBob = mc.gameSettings.viewBobbing;
        mc.gameSettings.viewBobbing = headBob.on();
    }

    @Override
    public void onTick() {
        if (mc.gameSettings != null) mc.gameSettings.viewBobbing = headBob.on();
    }

    @Override
    protected void onDisable() {
        if (mc.gameSettings != null) mc.gameSettings.viewBobbing = savedBob;
    }
}
