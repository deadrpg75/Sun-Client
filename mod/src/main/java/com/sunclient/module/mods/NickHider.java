package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.TextSetting;
import net.minecraft.client.Minecraft;

/** Nick Hider: your name shows as a nickname you pick, everywhere text is drawn (only on your screen). */
public class NickHider extends Module {
    public static NickHider INSTANCE;
    public final TextSetting nick = add(new TextSetting("Nickname", "You"));
    public final com.sunclient.module.setting.BoolSetting colorCodes = add(new com.sunclient.module.setting.BoolSetting("Allow & color codes", true));
    private String cachedIn, cachedOut;

    public NickHider() {
        super("Nick Hider", "Shows a nickname instead of your name (chat, tab list, name tags, scoreboard)", Category.MODS, false);
        INSTANCE = this;
    }

    /** The text with your name replaced, or the same string. Called for every string drawn, so it stays cheap. */
    public static String apply(String s) {
        NickHider n = INSTANCE;
        if (n == null || !n.isEnabled() || s == null || s.length() < 2) return s;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.getSession() == null) return s;
        String me = mc.getSession().getUsername();
        if (me == null || me.length() < 2 || s.indexOf(me) < 0) return s;
        String nick = n.nick.get();
        String key = n.colorCodes.on() + nick;
        if (!key.equals(n.cachedIn)) {
            n.cachedIn = key;
            n.cachedOut = n.colorCodes.on() ? nick.replaceAll("&([0-9a-fk-orA-FK-OR])", "\u00a7$1") + "\u00a7r" : nick;
        }
        return s.replace(me, n.cachedOut);
    }
}
