package com.vortexclient.gui.lobby;

import com.vortexclient.config.ClientSettings;

/** Everything you can wear or do in the lobby: poses, spawn-in styles and capes. Ids are what's saved. */
public final class Looks {
    private Looks() {}

    public enum Pose {
        STAND("stand", "Stand", "Relaxed, looking around.", false),
        THINK("think", "Thinker", "Hand on chin, plotting the next game.", false),
        HELLO("hello", "Hello there", "A slow, friendly wave now and then.", false),
        SIT("sit", "Sit", "Sitting in the grass.", false),
        LOG("log", "Campfire log", "Sitting on an oak log.", true),
        BED("bed", "Sleep in", "Asleep in a red bed under the sky.", true);

        public final String id, title, about;
        /** Needs a block in the lobby (a log, a bed). */
        public final boolean block;

        Pose(String id, String title, String about, boolean block) { this.id = id; this.title = title; this.about = about; this.block = block; }

        public static Pose of(String id) {
            for (Pose p : values()) if (p.id.equals(id)) return p;
            return STAND;
        }
    }

    public enum Spawn {
        NONE("none", "Just there", "No entrance. You're simply in the lobby.", false, 0),
        WATER("water", "Water bucket clutch", "Fall from the sky and land it in a bucket of water.", true, 2.6f),
        RESPAWN("respawn", "Fall and respawn", "Take the fall, then respawn next to your bed.", true, 3.6f),
        UFO("ufo", "UFO drop-in", "Beamed down from a flying saucer.", false, 3.4f);

        public final String id, title, about;
        /** Uses a block (water, a bed), so only player-only poses go with it. */
        public final boolean block;
        public final float length;

        Spawn(String id, String title, String about, boolean block, float length) {
            this.id = id; this.title = title; this.about = about; this.block = block; this.length = length;
        }

        public static Spawn of(String id) {
            for (Spawn s : values()) if (s.id.equals(id)) return s;
            return NONE;
        }
    }

    /**
     * Capes: id, name, two colours (top, bottom) and the design number. Built from the cosmetic catalog: the free ones
     * plus the Elytra Wings (won in Flappy Blocks, worn instead of a cape) are in everyone's locker.
     */
    public static final String[][] CAPES = capes(true);

    /** Sunmarket capes: not in your locker until unlocked (ClientSettings.unlocked holds "cape:<id>"). */
    public static final String[][] SHOP_CAPES = capes(false);

    private static String[][] capes(boolean free) {
        java.util.List<String[]> l = new java.util.ArrayList<String[]>();
        if (free) l.add(new String[]{"none", "No cape", "", "", "0"});
        for (com.vortexclient.cosmetic.Cosmetic c : com.vortexclient.cosmetic.Catalog.of(com.vortexclient.cosmetic.Slot.CAPE)) {
            if (c.free != free) continue;
            l.add(new String[]{c.id, c.name, String.format("%06X", c.c(0) & 0xFFFFFF), String.format("%06X", c.c(1) & 0xFFFFFF), String.valueOf(c.style)});
        }
        if (free) l.add(new String[]{"wings", "Elytra Wings", "", "", "0"});
        return l.toArray(new String[0][]);
    }

    public static String[] cape(String id) {
        for (String[] c : CAPES) if (c[0].equals(id)) return c;
        for (String[] c : SHOP_CAPES) if (c[0].equals(id)) return c;
        return null;
    }

    public static String capeName(String id) {
        String[] c = cape(id);
        return c == null ? "No cape" : c[1];
    }

    public static Pose pose() { return Pose.of(ClientSettings.get().pose); }

    public static Spawn spawn() { return Spawn.of(ClientSettings.get().spawnStyle); }
}
