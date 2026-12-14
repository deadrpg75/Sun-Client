package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.ModeSetting;
import net.minecraft.client.Minecraft;

import java.util.Collections;
import java.util.List;

public class FpsHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("FPS: [fps]");
    private final ModeSetting format = add(new ModeSetting("Format", "144 FPS", "FPS: 144", "144"));

    public FpsHud() { super("FPS", "Frames per second", true, 0.005f, 0.01f); }

    @Override
    protected List<String> lines(boolean editing) {
        int fps = Minecraft.getDebugFPS();
        String s = format.is("FPS: 144") ? "FPS: " + fps : (format.is("144") ? String.valueOf(fps) : fps + " FPS");
        return Collections.singletonList(shaped(s, "fps", String.valueOf(fps)));
    }
}
