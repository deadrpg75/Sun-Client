package com.vortexclient.gui.lobby;

import com.vortexclient.config.ClientSettings;
import com.vortexclient.util.SkinManager;
import net.minecraft.client.Minecraft;

import java.nio.charset.Charset;

/**
 * Share codes: "SUN-" + your name, the skin you wear, pose and cape, packed into a short base-36 code. Give it to
 * a friend: their Sun Client then knows your look (party, friends, and your skin + cape on you in game). There is no
 * server yet, so this is how two Sun Client players find each other for now.
 */
public final class SunCode {
    private SunCode() {}

    private static final Charset UTF8 = Charset.forName("UTF-8");

    public static String mine() {
        ClientSettings s = ClientSettings.get();
        String skin = SkinManager.wearing();
        return encode(Minecraft.getMinecraft().getSession().getUsername(), skin, s.pose, s.cape);
    }

    static String encode(String name, String skin, String pose, String cape) {
        String raw = "1|" + name + "|" + (skin == null ? "" : skin) + "|" + pose + "|" + cape;
        String n = new java.math.BigInteger(1, raw.getBytes(UTF8)).toString(36).toUpperCase();
        StringBuilder sb = new StringBuilder("SUN");
        for (int i = 0; i < n.length(); i += 5) sb.append('-').append(n, i, Math.min(n.length(), i + 5));
        return sb.toString();
    }

    /** A member from a share code, or from a plain username (then: their own skin, standing). Null if neither. */
    public static ClientSettings.Member parse(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (t.matches("[A-Za-z0-9_]{3,16}")) return new ClientSettings.Member(t);
        String up = t.toUpperCase().replace(" ", "");
        if (!up.startsWith("SUN-")) return null;
        try {
            String digits = up.substring(4).replace("-", "");
            byte[] b = new java.math.BigInteger(digits, 36).toByteArray();
            if (b.length > 0 && b[0] == 0) b = java.util.Arrays.copyOfRange(b, 1, b.length);
            String[] f = new String(b, UTF8).split("\\|", -1);
            if (f.length < 5 || !f[0].equals("1") || !f[1].matches("[A-Za-z0-9_]{3,16}")) return null;
            ClientSettings.Member m = new ClientSettings.Member(f[1]);
            m.skin = f[2].matches("[A-Za-z0-9_]{3,16}") ? f[2] : f[1];
            m.pose = Looks.Pose.of(f[3]).id;
            m.cape = f[4];
            return m;
        } catch (Exception e) {
            return null;
        }
    }
}
