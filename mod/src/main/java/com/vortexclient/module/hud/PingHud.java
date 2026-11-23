package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;
import net.minecraft.client.network.NetworkPlayerInfo;

import java.util.Collections;
import java.util.List;

public class PingHud extends TextHud {
    public PingHud() { super("Ping", "Your latency to the server", true, 0.005f, 0.12f); }

    @Override
    protected List<String> lines(boolean editing) {
        if (mc.thePlayer == null || mc.getNetHandler() == null) {
            return editing ? Collections.singletonList("42 ms") : Collections.<String>emptyList();
        }
        if (mc.isSingleplayer()) return Collections.singletonList("0 ms");
        NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
        int ping = info == null ? 0 : info.getResponseTime();
        return Collections.singletonList(ping + " ms");
    }
}
