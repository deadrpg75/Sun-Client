package com.sunclient.util;

import com.sunclient.config.ClientSettings;
import com.sunclient.net.SunNet;
import net.minecraft.client.Minecraft;

/**
 * Sun Client cosmetics on 1.8.9: the sun next to every Sun Client player's name tag, the icon colours, the inventory
 * button spots, and other players' looks through SunNet (mc/{name}), so signed-in Sun Client players see each other.
 */
public final class Cosmetics {
    private Cosmetics() {}

    public static final String[] ICON_COLORS = {"Gold", "Coral", "White", "Sky", "Blossom", "Mint"};
    private static final int[] ICON_RGB = {0xFFFFC44D, 0xFFFF7A5A, 0xFFFFFFFF, 0xFF7FB8FF, 0xFFFF9EC8, 0xFF6FE3A8};
    public static final String[] INV_SPOTS = {"Above", "Below", "Left", "Right", "Off"};

    public static int iconColor(String name) {
        for (int i = 0; i < ICON_COLORS.length; i++) if (ICON_COLORS[i].equals(name)) return ICON_RGB[i];
        return ICON_RGB[0];
    }

    public static boolean isMe(String mcName) {
        Minecraft mc = Minecraft.getMinecraft();
        return mcName != null && mc.getSession() != null && mcName.equalsIgnoreCase(mc.getSession().getUsername());
    }

    /** The look a player shows: yours from your settings, anyone else's from SunNet; null if they aren't Sun Client. */
    public static SunNet.Look look(String mcName) {
        if (mcName == null) return null;
        if (isMe(mcName)) return mine();
        SunNet n = SunNet.current();
        return n == null ? null : n.look(mcName);
    }

    public static SunNet.Look mine() {
        ClientSettings s = ClientSettings.get();
        SunNet.Look l = new SunNet.Look();
        l.uid = "me";
        l.cape = com.sunclient.cosmetic.Catalog.cape();
        l.fit = com.sunclient.cosmetic.Catalog.SOON ? "" : s.outfit;
        l.icon = s.nametagIcon;
        l.color = iconColor(s.iconColor);
        return l;
    }

    /** The colour of the sun to draw by this player's name, or 0 for none. */
    public static int nameIcon(String mcName) {
        if (!isMe(mcName) && !ClientSettings.get().othersIcons) return 0;
        SunNet.Look l = look(mcName);
        return l == null || !l.icon ? 0 : l.color | 0xFF000000;
    }

    /** The tab list logo colour: their name icon colour, Sun gold for you, 0 = not a Sun Client player. */
    public static int tabIcon(String mcName) {
        if (mcName == null) return 0;
        if (isMe(mcName)) { int c = nameIcon(mcName); return c != 0 ? c : 0xFFFFC44D; }
        if (!ClientSettings.get().othersIcons) return 0;
        SunNet.Look l = look(mcName);
        return l == null ? 0 : (l.icon ? l.color | 0xFF000000 : 0xFFFFC44D);
    }

    /** Another player's Sun Client cape id, or null. */
    public static String capeOf(String mcName) {
        if (isMe(mcName) || !ClientSettings.get().othersCapes) return null;
        SunNet.Look l = look(mcName);
        return l == null || "none".equals(l.cape) ? null : l.cape;
    }

    public static String lookKey() {
        ClientSettings s = ClientSettings.get();
        return s.cape + "|" + s.nametagIcon + "|" + s.iconColor + "|" + s.outfit;
    }

    /** Everything a player wears (cape included): yours from your settings, others' from SunNet; null if unknown. */
    public static com.sunclient.cosmetic.Fit fitOf(String mcName) {
        if (isMe(mcName)) return com.sunclient.cosmetic.Catalog.mine();
        if (!ClientSettings.get().othersCapes) return null;
        SunNet.Look l = look(mcName);
        if (l == null) return null;
        com.sunclient.cosmetic.Fit f = com.sunclient.cosmetic.Fit.parse(l.fit);
        if (l.cape != null && !"none".equals(l.cape)) f.set(com.sunclient.cosmetic.Slot.CAPE, l.cape);
        return f;
    }
}
