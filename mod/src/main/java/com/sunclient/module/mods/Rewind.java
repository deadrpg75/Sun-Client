package com.sunclient.module.mods;

import com.sunclient.SunClient;
import com.sunclient.event.EventBus;
import com.sunclient.event.RenderWorldLastEvent;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.event.TickEvent;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.ActionSetting;
import com.sunclient.module.setting.KeySetting;
import com.sunclient.module.setting.NumberSetting;
import com.sunclient.rewind.ReplayScreen;
import com.sunclient.rewind.Tape;

/**
 * Rewind: keeps the last seconds of everyone around you and replays them in 3D: free camera, follow or through
 * someone's eyes, scrub, slow motion, and export to video through Afterglow.
 */
public class Rewind extends Module {
    public static Rewind INSTANCE;

    public final KeySetting key = add(new KeySetting("Open replay key", SunClient.REWIND));
    public final NumberSetting length = add(new NumberSetting("Rewind length", 30, 10, 60, 5, " s"));
    public final NumberSetting range = add(new NumberSetting("Record range", 64, 16, 128, 8, " blocks"));
    public final ActionSetting open = add(new ActionSetting("Replay", "Open now", new Runnable() {
        public void run() { openReplay(); }
    }));

    public final Tape tape = new Tape();

    public Rewind() {
        super("Rewind", "Replay the last moments", Category.MODS, false);
        withId("rewind");
        INSTANCE = this;
        EventBus.register(this);
    }

    @Override
    protected void onDisable() { tape.clear(); }

    public void openReplay() {
        if (!isEnabled()) { say("Turn on Rewind in Solar Mods first"); return; }
        if (mc.theWorld == null || tape.size() < 10) { say("Nothing recorded yet"); return; }
        mc.displayGuiScreen(new ReplayScreen(tape.freeze()));
    }

    private void say(String s) { if (mc.ingameGUI != null) mc.ingameGUI.setRecordPlaying(s, false); }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (!isEnabled() || mc.theWorld == null || mc.thePlayer == null) { if (tape.size() > 0 && mc.theWorld == null) tape.clear(); return; }
        if (mc.currentScreen instanceof ReplayScreen) return;
        if (mc.isGamePaused()) return;
        tape.record(length.getInt() * 20, range.get());
    }

    @SubscribeEvent
    public void onWorld(RenderWorldLastEvent e) {
        if (mc.currentScreen instanceof ReplayScreen) ((ReplayScreen) mc.currentScreen).renderWorld(e.partialTicks);
    }
}
