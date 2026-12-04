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

    /** Capes: id, name, two colours (top, bottom) and an emblem (0 none, 1 sun, 2 moon, 3 horizon, 4 petals, 5 star). */
    public static final String[][] CAPES = {
            {"none", "No cape", "", "", "0"},
            {"dawn", "Dawn", "FFD27A", "FF7A5A", "1"},
            {"dusk", "Dusk", "2A2F6E", "8A3FA6", "2"},
            {"horizon", "Horizon", "6FA8E8", "FFB48A", "3"},
            {"blossom", "Blossom", "FFC0D8", "E86A9A", "4"},
            {"solstice", "Solstice", "1A1410", "C8963E", "5"},
            {"wings", "Elytra Wings", "", "", "0"},        // won in Flappy Blocks (Insane); worn instead of a cape
    };

    /** Sunmarket capes: not in your locker until unlocked (ClientSettings.unlocked holds "cape:<id>"). */
    public static final String[][] SHOP_CAPES = {
            {"eclipse", "Eclipse", "141220", "2A1E10", "6"},
            {"ember", "Ember", "FF9A3D", "7A1E10", "1"},
            {"tide", "Tide", "5FD0E8", "1E3A7A", "3"},
    };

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
