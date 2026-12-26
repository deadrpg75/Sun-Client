package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.ModeSetting;

/** Shows a fixed time of day on your screen only (the server's time is unchanged). */
public class TimeChanger extends Module {
    public static TimeChanger INSTANCE;
    public final ModeSetting time = add(new ModeSetting("Time", "Day", "Sunrise", "Noon", "Sunset", "Night", "Midnight", "Exact", "Cycle"));
    /** "Exact": hour of the day on a 24-hour clock (6 = sunrise, 12 = noon, 18 = sunset, 0 = midnight). */
    public final com.sunclient.module.setting.NumberSetting exact = add(slider("Exact", "Exact time (hour, with Time: Exact)", 12, 0, 24, 0.25, " h"));
    public final com.sunclient.module.setting.NumberSetting cycleMinutes = add(slider("Cycle", "Day length (with Time: Cycle)", 2, 0.5, 20, 0.5, " min"));
    private long saved = -1;

    public TimeChanger() {
        super("Golden Hour", "Your own time of day", Category.MODS, false);
        withId("time_changer");
        INSTANCE = this;
    }

    /** A slider that also picks the kind of time it belongs to when you move it. */
    private com.sunclient.module.setting.NumberSetting slider(final String kind, String name, double def, double min, double max, double step, String suffix) {
        return new com.sunclient.module.setting.NumberSetting(name, def, min, max, step, suffix) {
            @Override public void setFraction(double f) {
                super.setFraction(f);
                if (!time.is(kind)) time.set(kind);
            }
        };
    }

    private long target() {
        if (time.is("Cycle")) return (long) (System.currentTimeMillis() % (long) (cycleMinutes.get().doubleValue() * 60000) * 24000 / (cycleMinutes.get().doubleValue() * 60000));
        if (time.is("Exact")) return ((long) (exact.get().doubleValue() * 1000) + 18000) % 24000;   // tick 0 = 6:00
        if (time.is("Sunrise")) return 23000;
        if (time.is("Noon")) return 6000;
        if (time.is("Sunset")) return 12500;
        if (time.is("Night")) return 14000;
        if (time.is("Midnight")) return 18000;
        return 1000;
    }

    /** Before each frame: show our time. */
    public void beforeFrame() {
        if (!isEnabled() || mc.theWorld == null) return;
        saved = mc.theWorld.getWorldTime();
        long day = saved - (saved % 24000);
        mc.theWorld.setWorldTime(day + target());
    }

    /** After each frame: put the real time back for the game logic. */
    public void afterFrame() {
        if (saved >= 0 && mc.theWorld != null) mc.theWorld.setWorldTime(saved);
        saved = -1;
    }
}
