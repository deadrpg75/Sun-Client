package com.vortexclient.cosmetic;

/** Where a cosmetic goes. One of each can be worn at a time; pet emotes are owned, not worn. */
public enum Slot {
    CAPE("cape", "Capes", "Cape"),
    WINGS("wings", "Wings", "Wings"),
    HALO("halo", "Halos", "Halo"),
    HEADPHONES("headphones", "Headphones", "Headphones"),
    EYEWEAR("eyewear", "Eyewear", "Eyewear"),
    BANDANA("bandana", "Bandanas", "Bandana"),
    SCARF("scarf", "Scarves", "Scarf"),
    GLOVES("gloves", "Gloves", "Gloves"),
    SHOES("shoes", "Shoes", "Shoes"),
    AURA("aura", "Auras", "Aura"),
    PET("pet", "Pets", "Pet"),
    PET_EMOTE("petemote", "Pet emotes", "Pet emote");

    /** Saved id and shop "kind". */
    public final String id, plural, single;

    Slot(String id, String plural, String single) { this.id = id; this.plural = plural; this.single = single; }

    public static Slot of(String id) {
        for (Slot s : values()) if (s.id.equals(id)) return s;
        return null;
    }

    /** Slots worn on the player (everything but capes, which keep their own setting, and pet emotes). */
    public static final Slot[] WORN = {WINGS, HALO, HEADPHONES, EYEWEAR, BANDANA, SCARF, GLOVES, SHOES, AURA, PET};
}
