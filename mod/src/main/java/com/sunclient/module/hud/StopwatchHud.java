package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.ActionSetting;
import com.sunclient.module.setting.BoolSetting;

import java.util.Collections;
import java.util.List;

/** A stopwatch: start / stop and reset from the mod's settings. */
public class StopwatchHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("Stopwatch: [time]");
    private final BoolSetting hundredths = add(new BoolSetting("Show hundredths", true));
    private final BoolSetting label = add(new BoolSetting("Show label", false));
    private final BoolSetting startOnJoin = add(new BoolSetting("Start when you join a world", false));
    private final BoolSetting hideStopped = add(new BoolSetting("Hide while stopped at zero", false));
    private boolean wasInWorld;
    private final ActionSetting startStop = add(new ActionSetting("Start / stop", "Start", new Runnable() {
        public void run() { toggleRun(); }
    }));
    private final ActionSetting reset = add(new ActionSetting("Reset", "Reset", new Runnable() {
        public void run() { resetTime(); }
    }));

    private long accumulated;
    private long startedAt;
    private boolean running;

    public StopwatchHud() { super("Stopwatch", "Counts up from zero", false, 0.005f, 0.13f); }

    private void toggleRun() {
        if (running) {
            accumulated += System.currentTimeMillis() - startedAt;
            running = false;
        } else {
            startedAt = System.currentTimeMillis();
            running = true;
        }
    }

    private void resetTime() {
        accumulated = 0;
        startedAt = System.currentTimeMillis();
        running = false;
    }

    private long elapsedMillis() {
        return running ? accumulated + (System.currentTimeMillis() - startedAt) : accumulated;
    }

    @Override
    protected List<String> lines(boolean editing) {
        boolean inWorld = mc.theWorld != null;
        if (inWorld && !wasInWorld && startOnJoin.on()) { resetTime(); toggleRun(); }
        wasInWorld = inWorld;
        if (!editing && hideStopped.on() && !running && accumulated == 0) return Collections.emptyList();
        long ms = editing && accumulated == 0 && !running ? 83450 : elapsedMillis();
        long totalSeconds = ms / 1000;
        long h = totalSeconds / 3600, m = (totalSeconds / 60) % 60, s = totalSeconds % 60;
        long cs = (ms % 1000) / 10;
        String clock = h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
        if (hundredths.on()) clock += String.format(".%02d", cs);
        return Collections.singletonList(shaped(label.on() ? "Stopwatch: " + clock : clock, "time", clock));
    }
}
