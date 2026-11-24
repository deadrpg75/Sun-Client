package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;

import java.util.Collections;
import java.util.List;

/** The server you're on. */
public class ServerHud extends TextHud {
    public ServerHud() { super("Server Address", "The server you're playing on", false, 0.995f, 0.80f); }

    @Override
    protected List<String> lines(boolean editing) {
        if (mc.getCurrentServerData() != null) return Collections.singletonList(mc.getCurrentServerData().serverIP);
        return Collections.singletonList(mc.isSingleplayer() || editing ? "Singleplayer" : "");
    }
}
