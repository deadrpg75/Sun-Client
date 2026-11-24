package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;
import com.vortexclient.module.setting.NumberSetting;

import java.util.Collections;
import java.util.List;

/** Hits landed in a row without getting hit back (resets when you take damage or stop hitting). */
public class ComboHud extends TextHud {
    public static ComboHud INSTANCE;
    private final NumberSetting timeout = add(new NumberSetting("Reset after", 2.5, 1, 6, 0.5, "s"));
    private int combo;
    private long lastHit;
    private int lastHurt;

    public ComboHud() {
        super("Combo Counter", "Hits in a row without being hit back", false, 0.005f, 0.39f);
        INSTANCE = this;
    }

    /** Called when the player hits another living entity. */
    public void onHit() {
        combo++;
        lastHit = System.currentTimeMillis();
    }

    @Override
    public void onTick() {
        if (mc.thePlayer == null) return;
        int hurt = mc.thePlayer.hurtTime;
        if (hurt > lastHurt) combo = 0;                 // we got hit
        lastHurt = hurt;
        if (combo > 0 && System.currentTimeMillis() - lastHit > timeout.get() * 1000) combo = 0;
    }

    @Override
    protected List<String> lines(boolean editing) {
        if (!editing && combo == 0) return Collections.singletonList("0 Combo");
        return Collections.singletonList((editing ? 3 : combo) + " Combo");
    }
}
