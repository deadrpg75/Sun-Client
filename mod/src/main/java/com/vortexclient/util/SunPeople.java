package com.vortexclient.util;

import com.vortexclient.config.ClientSettings;
import com.vortexclient.net.SunNet;

import java.util.HashMap;
import java.util.Map;

/**
 * Your SunNet party and friends as the game sees them: by Minecraft name, with the skin and cape they wear in Sun
 * Client. Only signed-in Sun Client accounts count (the old offline Sun codes are gone). Rebuilt at most once a second.
 */
public final class SunPeople {
    private SunPeople() {}

    private static Map<String, ClientSettings.Member> byMc = new HashMap<String, ClientSettings.Member>();
    private static long built;

    public static ClientSettings.Member find(String mcName) {
        if (mcName == null) return null;
        long now = System.currentTimeMillis();
        if (now - built > 1000) { built = now; rebuild(); }
        return byMc.get(mcName.toLowerCase());
    }

    private static void rebuild() {
        Map<String, ClientSettings.Member> m = new HashMap<String, ClientSettings.Member>();
        SunNet n = SunNet.current();
        if (n != null && n.signedIn() && n.live()) {
            try {
                for (SunNet.Person p : n.friends()) add(m, p);
                for (SunNet.Person p : n.party().members) if (!p.uid.equals(n.uid())) add(m, p);
            } catch (Exception ignored) {}
        }
        byMc = m;
    }

    private static void add(Map<String, ClientSettings.Member> m, SunNet.Person p) {
        if (p.mcName.isEmpty()) return;
        ClientSettings.Member x = new ClientSettings.Member(p.mcName);
        x.skin = p.skin.isEmpty() ? p.mcName : p.skin;
        x.cape = p.cape;
        x.pose = p.pose;
        m.put(p.mcName.toLowerCase(), x);
    }
}
