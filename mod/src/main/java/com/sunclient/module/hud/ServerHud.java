package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;

import java.util.Collections;
import java.util.List;

/** The server you're on. */
public class ServerHud extends TextHud {
    private final BoolSetting hideAddress = add(new BoolSetting("Hide address", false));

    public ServerHud() { super("Server Address", "The server you're playing on", false, 0.995f, 0.80f); }

    @Override
    protected List<String> lines(boolean editing) {
        if (mc.getCurrentServerData() != null) {
            return Collections.singletonList(hideAddress.on() ? "Multiplayer" : mc.getCurrentServerData().serverIP);
        }
        return Collections.singletonList(mc.isSingleplayer() || editing ? "Singleplayer" : "");
    }
}
