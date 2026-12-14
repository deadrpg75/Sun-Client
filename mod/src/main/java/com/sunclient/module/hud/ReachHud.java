package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import java.util.Collections;
import java.util.List;

/** Distance of your last hit (display only). */
public class ReachHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("Reach: [reach]");
    public static ReachHud INSTANCE;
    private final NumberSetting decimals = add(new NumberSetting("Decimal places", 2, 0, 3, 1, ""));
    private final BoolSetting showUnit = add(new BoolSetting("Show unit", true));
    private final NumberSetting resetAfter = add(new NumberSetting("Reset after", 3, 1, 10, 0.5, "s"));
    private double reach = -1;
    private long when;

    public ReachHud() {
        super("Reach Display", "Distance of your last hit", false, 0.005f, 0.455f);
        INSTANCE = this;
    }

    public void onHit() {
        MovingObjectPosition hit = mc.objectMouseOver;
        if (hit == null || hit.hitVec == null || mc.thePlayer == null) return;
        Vec3 eyes = mc.thePlayer.getPositionEyes(1f);
        reach = eyes.distanceTo(hit.hitVec);
        when = System.currentTimeMillis();
    }

    @Override
    protected List<String> lines(boolean editing) {
        String fmt = "%." + decimals.getInt() + "f" + (showUnit.on() ? " blocks" : "");
        if (editing) return Collections.singletonList(String.format(fmt, 2.87));
        if (reach < 0 || System.currentTimeMillis() - when > resetAfter.get() * 1000) return Collections.singletonList("Hasn't attacked");
        return Collections.singletonList(shaped(String.format(fmt, reach), "reach", String.format(fmt, reach)));
    }
}
