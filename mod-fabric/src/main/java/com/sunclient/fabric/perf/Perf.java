package com.sunclient.fabric.perf;

import net.minecraft.util.IChatComponent;

/** Shared state for the Solar Core hooks (com.sunclient.fabric.mixin.perf). */
public final class Perf {
    private Perf() {}

    /** Client ticks since start; caches that may be one tick old are keyed by it. */
    public static int tick;

    /** Name tag cache slots added to every Entity by MixinPerfEntity. */
    public interface EntityCache {
        int sun$nameTick();
        IChatComponent sun$name();
        String sun$nameText();
        void sun$setName(int tick, IChatComponent name, String text);
    }

    /** One-entry cache for String.toLowerCase(Locale.ENGLISH) on the string being drawn. */
    private static String lowerIn, lowerOut;

    public static String lower(String s) {
        if (s == lowerIn) return lowerOut;
        String out = s.toLowerCase(java.util.Locale.ENGLISH);
        lowerIn = s; lowerOut = out;
        return out;
    }
}
