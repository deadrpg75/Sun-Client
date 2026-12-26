package com.sunclient.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * The Sunmarket (shop) and Solstice Pass contents, read from assets/sun/store/shop.json and pass.json, so
 * adding an item or changing a price is one line in a JSON file. A resource pack can override them too.
 */
public final class Store {
    private Store() {}

    public static final class Item {
        public String name = "", kind = "", rarity = "Common", about = "", emote = "", look = "";
        public int price, tier, was;
        public boolean featured;

        /** One part of the look ("cape", "emote", "pose", "spawn"), or "" when the item doesn't set it. */
        public String part(String key) {
            if (key.equals("emote") && !emote.isEmpty()) return emote;
            for (String p : look.split(",")) {
                int c = p.indexOf(':');
                if (c > 0 && p.substring(0, c).trim().equals(key)) return p.substring(c + 1).trim();
            }
            return "";
        }

        /** How many things the item holds (a bundle counts the parts of its look). */
        public int parts() {
            if (!"bundle".equals(kind)) return 1;
            int n = 0;
            for (String p : look.split(",")) if (p.indexOf(':') > 0) n++;
            return Math.max(1, n);
        }
    }

    public static final class Section {
        public String title = "";
        public final List<Item> items = new ArrayList<Item>();
    }

    public static String currency = "Sunstones", season = "Season 1", passPrice = "950";
    private static List<Section> shop;
    private static List<Item> items;
    private static List<Item> free, premium;

    public static List<Section> shop() { load(); return shop; }

    /** Every Sunmarket item, in file order. */
    public static List<Item> items() { load(); return items; }

    public static List<Item> free() { load(); return free; }

    public static List<Item> premium() { load(); return premium; }

    private static void load() {
        if (shop != null) return;
        shop = new ArrayList<Section>();
        items = new ArrayList<Item>();
        free = new ArrayList<Item>();
        premium = new ArrayList<Item>();
        JsonObject s = read("shop.json");
        if (s != null) {
            if (s.has("currency")) currency = s.get("currency").getAsString();
            for (JsonElement e : arr(s, "items")) sell(item(e.getAsJsonObject()));
            for (JsonElement e : arr(s, "sections")) {
                JsonObject o = e.getAsJsonObject();
                Section sec = new Section();
                sec.title = str(o, "title");
                for (JsonElement i : arr(o, "items")) { Item it = item(i.getAsJsonObject()); if (sellable(it)) sec.items.add(it); }
                shop.add(sec);
                items.addAll(sec.items);
            }
        }
        addCatalog();
        JsonObject p = read("pass.json");
        if (p != null) {
            season = str(p, "season");
            if (p.has("price")) passPrice = p.get("price").getAsString();
            for (JsonElement e : arr(p, "free")) free.add(item(e.getAsJsonObject()));
            for (JsonElement e : arr(p, "premium")) premium.add(item(e.getAsJsonObject()));
        }
    }

    private static void sell(Item it) { if (sellable(it)) items.add(it); }

    /**
     * Only things that go on your body, pets and pet emotes are for sale. Crosshairs, skies, emotes, poses and
     * spawn-ins are free features, and so is anything the Catalog marks free or keeps for the pass.
     */
    static boolean sellable(Item it) {
        if (!"bundle".equals(it.kind) && com.sunclient.cosmetic.Slot.of(it.kind) == null) return false;
        int n = 0;
        for (String p : it.look.split(",")) {
            com.sunclient.cosmetic.Cosmetic c = com.sunclient.cosmetic.Catalog.get(p.trim());
            if (c == null || c.free || c.pass) return false;
            n++;
        }
        return n > 0;
    }

    /** Every cosmetic that isn't free goes on sale by itself, unless shop.json already sells it alone. */
    private static void addCatalog() {
        java.util.Set<String> sold = new java.util.HashSet<String>();
        for (Item it : items) if (!"bundle".equals(it.kind)) sold.add(it.look.trim());
        for (com.sunclient.cosmetic.Cosmetic c : com.sunclient.cosmetic.Catalog.all()) {
            if (c.free || c.pass || sold.contains(c.key())) continue;
            Item it = new Item();
            it.name = title(c);
            it.kind = c.slot.id;
            it.rarity = c.rarity;
            it.about = c.about;
            it.look = c.key();
            it.price = c.price();
            if ((c.key().hashCode() & 0x7FFFFFFF) % 7 == 3) { it.was = it.price; it.price = Math.round(it.price * 0.8f / 10f) * 10; }
            it.featured = "Solar".equals(c.rarity);
            items.add(it);
        }
    }

    /** A cosmetic's Sunmarket name: "Seraph Wings", "Gilded Halo", "Tartan Scarf"... */
    public static String title(com.sunclient.cosmetic.Cosmetic c) {
        String n = c.name, low = n.toLowerCase();
        switch (c.slot) {
            case CAPE: return n + " Cape";
            case WINGS: return low.endsWith("wings") || low.endsWith("sails") ? n : n + " Wings";
            case HALO: return low.contains("crown") || low.contains("halo") ? n : n + " Halo";
            case HEADPHONES: return n + " Headphones";
            case BANDANA: return low.endsWith("mask") ? n : n + " Bandana";
            case SCARF: return n + " Scarf";
            case GLOVES: return low.endsWith("gloves") || low.endsWith("gauntlets") || low.endsWith("mittens") ? n : n + " Gloves";
            case AURA: return n + " Aura";
            default: return n;
        }
    }

    /** The cosmetics an item holds (catalog parts of its look; emotes, poses and spawn-ins aren't catalog items). */
    public static List<com.sunclient.cosmetic.Cosmetic> cosmetics(Item it) {
        List<com.sunclient.cosmetic.Cosmetic> out = new ArrayList<>();
        for (String p : it.look.split(",")) {
            com.sunclient.cosmetic.Cosmetic c = com.sunclient.cosmetic.Catalog.get(p.trim());
            if (c != null) out.add(c);
        }
        return out;
    }

    private static Item item(JsonObject o) {
        Item it = new Item();
        it.name = str(o, "name");
        it.kind = str(o, "kind");
        it.rarity = o.has("rarity") ? str(o, "rarity") : "Common";
        it.about = str(o, "about");
        it.emote = str(o, "emote");
        it.look = str(o, "look");
        it.was = o.has("was") ? o.get("was").getAsInt() : 0;
        it.featured = o.has("featured") && o.get("featured").getAsBoolean();
        it.price = o.has("price") ? o.get("price").getAsInt() : 0;
        if (it.about.isEmpty()) {        // pass rewards: the cosmetic's own line
            com.sunclient.cosmetic.Cosmetic c = com.sunclient.cosmetic.Catalog.get(it.look.split(",")[0].trim());
            if (c != null) { it.about = c.about; if (!o.has("rarity")) it.rarity = c.rarity; }
        }
        it.tier = o.has("tier") ? o.get("tier").getAsInt() : 0;
        return it;
    }

    private static String str(JsonObject o, String k) { return o.has(k) ? o.get(k).getAsString() : ""; }

    private static JsonArray arr(JsonObject o, String k) { return o.has(k) ? o.getAsJsonArray(k) : new JsonArray(); }

    private static JsonObject read(String file) {
        try {
            InputStream in = Store.class.getResourceAsStream("/assets/sunclient/store/" + file);
            try { return new JsonParser().parse(new InputStreamReader(in, "UTF-8")).getAsJsonObject(); }
            finally { in.close(); }
        } catch (Exception e) {
            return null;
        }
    }

    /** Colour of a rarity. */
    public static int rarityColor(String r) {
        if ("Rare".equals(r)) return 0xFF4FA3FF;
        if ("Epic".equals(r)) return 0xFFB06BFF;
        if ("Legendary".equals(r)) return 0xFFFFA43D;
        if ("Solar".equals(r)) return 0xFFFFD25A;
        return 0xFF9AA7B4;
    }
}
