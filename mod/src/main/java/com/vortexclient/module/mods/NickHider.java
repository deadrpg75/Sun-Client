package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.TextSetting;
import net.minecraft.client.Minecraft;

/** Nick Hider: your name shows as a nickname you pick, everywhere text is drawn (only on your screen). */
public class NickHider extends Module {
    public static NickHider INSTANCE;
    public final TextSetting nick = add(new TextSetting("Nickname", "You"));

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
        return s.replace(me, n.nick.get());
    }
}
