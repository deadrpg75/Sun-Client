package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.NumberSetting;

import java.util.Collections;
import java.util.List;

/** Blocks left before the build limit (256, or a map's own limit); red when you're close. */
public class HeightLimitHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("Height limit: [blocks]");
    public final NumberSetting warn = add(new NumberSetting("Warn within", 5, 1, 30, 1, " blocks"));
    public final NumberSetting custom = add(new NumberSetting("Custom limit", 0, 0, 255, 1, ""));
    public final BoolSetting onlyNear = add(new BoolSetting("Only when close", false));

    public HeightLimitHud() { super("Height Limit", "Blocks left before build limit", false, 0.5f, 0.16f); }

    @Override
    protected List<String> lines(boolean editing) {
        if (mc.thePlayer == null) return Collections.singletonList("Height limit: 12 blocks");
        int top = custom.getInt() > 0 ? custom.getInt() : 256;
        int left = top - (int) Math.floor(mc.thePlayer.posY);
        boolean close = left <= warn.getInt();
        if (onlyNear.on() && !close) return editing ? Collections.singletonList("Height limit: " + left + " blocks") : Collections.<String>emptyList();
        String c = close ? "§c" : "";
        return Collections.singletonList(c + shaped(left <= 0 ? "At the height limit" : "Height limit: " + left + (left == 1 ? " block" : " blocks"), "blocks", String.valueOf(left)));
    }
}
