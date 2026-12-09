package com.vortexclient.cosmetic;

import java.util.EnumMap;
import java.util.Map;

/** A whole outfit: one cosmetic id per slot, saved and shared as "wings:luna,halo:gilded,pet:fox". */
public final class Fit {
    private final Map<Slot, String> ids = new EnumMap<Slot, String>(Slot.class);

    public static Fit parse(String s) {
        Fit f = new Fit();
        if (s == null || s.isEmpty()) return f;
        for (String part : s.split(",")) {
            int c = part.indexOf(':');
            if (c <= 0) continue;
            Slot slot = Slot.of(part.substring(0, c).trim());
            String id = part.substring(c + 1).trim();
            if (slot != null && slot != Slot.PET_EMOTE && Catalog.get(slot, id) != null) f.ids.put(slot, id);
        }
        return f;
    }

    public String id(Slot slot) { return ids.get(slot); }

    public Cosmetic get(Slot slot) { return Catalog.get(slot, ids.get(slot)); }

    public Fit set(Slot slot, String id) {
        if (id == null || id.isEmpty() || "none".equals(id)) ids.remove(slot); else ids.put(slot, id);
        return this;
    }

    public Fit copy() { Fit f = new Fit(); f.ids.putAll(ids); return f; }

    /** This outfit with everything {@code other} sets put on top. */
    public Fit with(Fit other) { Fit f = copy(); if (other != null) f.ids.putAll(other.ids); return f; }

    public boolean isEmpty() { return ids.isEmpty(); }

    @Override
    public String toString() {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Slot, String> e : ids.entrySet()) {
            if (b.length() > 0) b.append(',');
            b.append(e.getKey().id).append(':').append(e.getValue());
        }
        return b.toString();
    }
}
