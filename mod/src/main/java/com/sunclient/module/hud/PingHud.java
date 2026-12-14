package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import net.minecraft.client.network.NetworkPlayerInfo;

import java.util.Collections;
import java.util.List;

public class PingHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("Ping: [ping] ms");
    private final BoolSetting showLabel = add(new BoolSetting("Show label", false));

    public PingHud() { super("Ping", "Your latency to the server", true, 0.005f, 0.12f); }

    @Override
    protected List<String> lines(boolean editing) {
        String label = showLabel.on() ? "Ping " : "";
        if (mc.thePlayer == null || mc.getNetHandler() == null) {
            return editing ? Collections.singletonList(label + "42 ms") : Collections.<String>emptyList();
        }
        if (mc.isSingleplayer()) return Collections.singletonList(label + "0 ms");
        NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
        int ping = info == null ? 0 : info.getResponseTime();
        return Collections.singletonList(shaped(label + ping + " ms", "ping", String.valueOf(ping)));
    }
}
