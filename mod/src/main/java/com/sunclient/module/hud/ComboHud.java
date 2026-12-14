package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.module.setting.NumberSetting;

import java.util.Collections;
import java.util.List;

/** Hits landed in a row without getting hit back (resets when you take damage or stop hitting). */
public class ComboHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("[combo] Combo");
    public static ComboHud INSTANCE;
    private final NumberSetting timeout = add(new NumberSetting("Reset after", 2.5, 1, 6, 0.5, "s"));
    private final ModeSetting label = add(new ModeSetting("Label", "Combo", "Streak", "Hits"));
    private final BoolSetting hideAtZero = add(new BoolSetting("Hide at zero", false));
    private int combo;
    private long lastHit;
    private int lastHurt;

    public ComboHud() {
        super("Combo Counter", "Hits in a row, unanswered", false, 0.005f, 0.39f);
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
        String word = label.is("Streak") ? "Streak" : label.is("Hits") ? "Hits" : "Combo";
        if (!editing && combo == 0) {
            return hideAtZero.on() ? Collections.<String>emptyList() : Collections.singletonList("0 " + word);
        }
        return Collections.singletonList(shaped((editing ? 3 : combo) + " " + word, "combo", String.valueOf(editing ? 3 : combo)));
    }
}
