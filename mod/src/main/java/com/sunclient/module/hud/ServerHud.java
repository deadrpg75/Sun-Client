package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;

import java.util.Collections;
import java.util.List;

/** The server you're on. */
public class ServerHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("Server: [server]");
    private final BoolSetting hideAddress = add(new BoolSetting("Hide address", false));
    private final BoolSetting label = add(new BoolSetting("Show label", false));
    private final BoolSetting players = add(new BoolSetting("Show players online", false));
    private final BoolSetting ping = add(new BoolSetting("Show ping", false));

    public ServerHud() { super("Server Address", "The server you're playing on", false, 0.995f, 0.80f); }

    @Override
    protected List<String> lines(boolean editing) {
        String s;
        if (mc.getCurrentServerData() != null) s = hideAddress.on() ? "Multiplayer" : mc.getCurrentServerData().serverIP;
        else if (mc.isSingleplayer() || editing) s = "Singleplayer";
        else return Collections.singletonList("");
        if (label.on()) s = "Server: " + s;
        if (players.on() && mc.getNetHandler() != null) s += "  " + mc.getNetHandler().getPlayerInfoMap().size() + " online";
        if (ping.on() && mc.getNetHandler() != null && mc.thePlayer != null && mc.getCurrentServerData() != null) {
            net.minecraft.client.network.NetworkPlayerInfo me = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
            if (me != null) s += "  " + me.getResponseTime() + " ms";
        }
        return Collections.singletonList(shaped(s, "server", s));
    }
}
