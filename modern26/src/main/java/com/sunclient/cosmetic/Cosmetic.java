package com.sunclient.cosmetic;

/** One cosmetic: what it's called, how rare, its colours and which drawing style it uses. */
public final class Cosmetic {
    public final Slot slot;
    public final String id, name, rarity, about;
    /** Moves by itself (flaps, spins, flickers). */
    public final boolean animated;
    /** Which shape / pattern of its slot (see Wardrobe and Art). */
    public final int style;
    /** Its colours, ARGB. */
    public final int[] c;
    /** Everyone has it from the start. */
    public boolean free;
    /** Only in the Solstice Pass: never sold in the Sunmarket. */
    public boolean pass;

    Cosmetic(Slot slot, String id, String name, String rarity, boolean animated, int style, String about, int... colours) {
        this.slot = slot; this.id = id; this.name = name; this.rarity = rarity; this.animated = animated; this.style = style;
        this.about = about;
        this.c = new int[colours.length];
        for (int i = 0; i < colours.length; i++) this.c[i] = colours[i] | (colours[i] >>> 24 == 0 ? 0xFF000000 : 0);
    }

    /** The key saved in your unlocked list: "slot:id". */
    public String key() { return slot.id + ":" + id; }

    public int c(int i) { return c.length == 0 ? 0xFFFFFFFF : c[Math.min(i, c.length - 1)]; }

    /** Price in Sunstones when it's sold on its own. */
    public int price() {
        int base = "Solar".equals(rarity) ? 2000 : "Legendary".equals(rarity) ? 1500 : "Epic".equals(rarity) ? 950 : "Rare".equals(rarity) ? 600 : 300;
        if (slot == Slot.PET || slot == Slot.WINGS) base = base * 4 / 3;
        if (slot == Slot.PET_EMOTE || slot == Slot.GLOVES || slot == Slot.SHOES) base = base * 3 / 4;
        return Math.round(base / 10f) * 10;
    }
}
