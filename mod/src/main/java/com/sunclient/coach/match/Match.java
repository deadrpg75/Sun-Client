package com.sunclient.coach.match;

import java.util.ArrayList;
import java.util.List;

/**
 * One recorded match: what happened (events) and how you were moving (samples, one per tick while an opponent is
 * near). Times are ticks since the match started (20 per second). Saved as JSON in config/sun/matches.
 */
public final class Match {
    public String game = "1.8.9";
    public long startedAt;
    public String server = "", you = "", endReason = "";
    /** The game, from the scoreboard: "Bed Wars", "Sky Wars", "Duels"… ("" = not known). */
    public String mode = "";
    /** How it ended for you: "lost" (your last life), "won", or "" when nobody said. */
    public String result = "";
    public int ticks, ping;
    public final List<Event> events = new ArrayList<Event>();
    public final List<Sample> samples = new ArrayList<Sample>();

    /** Something that happened. */
    public static final class Event {
        /**
         * Every event kind (see Recorder): swing, attack, hit_dealt, hit_taken, jump, block, block_end, heal, death,
         * respawn, place, break_start, break, drop, use, release, slot, sprint_start, sprint_stop, sneak_start,
         * sneak_stop, inventory_open, inventory_close, effect, effect_end, land, water_in, water_out,
         * kill (you killed who; cause "final" for a final kill), bed_lost.
         */
        public String type;
        public int t;
        /** The other player. */
        public String who = "";
        /** hit_taken: melee, rod, bow or other. heal: gapple, pot or soup. death: killed or void. effect: the potion. */
        public String cause = "";
        /** attack / hit_dealt: the hit had sprint knockback. */
        public boolean sprint;
        /** attack / hit_dealt: how far you turned your camera that tick (degrees). */
        public float flick;
        /** Distance to the other player, and their height minus yours. */
        public double dist, dy;
        /** Your health after it (hit_taken). */
        public float health;
        /** You were near a drop (an edge or the void). */
        public boolean edge;
        /** What the other player was holding (or, for place / break / use / slot, the item involved). */
        public String item = "";
        /** place / break: the block's position. */
        public int x, y, z;
        /** place / break: the block's name. */
        public String block = "";
        /** effect: the potion's level (1 = I). */
        public int level;
        /** hit_taken: how fast the hit pushed you (blocks per tick, horizontal). */
        public float kb;

        public Event() {}

        public Event(String type, int t) { this.type = type; this.t = t; }
    }

    /** How you were moving on one tick, relative to the nearest opponent. */
    public static final class Sample {
        public int t;
        public String who = "";
        public double dist;
        /** Blocks this tick sideways to the opponent, and towards them (negative = away). */
        public double side, toward;
        public boolean sprint, ground, edge;
        public float health;
        /** Healing items you had: golden apples, healing potions, soup. */
        public int gapples, pots, soups;
    }

    public Event add(Event e) { events.add(e); return e; }
}
