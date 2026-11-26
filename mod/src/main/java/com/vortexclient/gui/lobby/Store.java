package com.vortexclient.gui.lobby;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * The Sunmarket (shop) and Solstice Pass contents, read from assets/vortex/store/shop.json and pass.json, so
 * adding an item or changing a price is one line in a JSON file. A resource pack can override them too.
 */
public final class Store {
    private Store() {}

    public static final class Item {
        public String name = "", kind = "", rarity = "Common", about = "", emote = "";
        public int price, tier;
    }

    public static final class Section {
        public String title = "";
        public final List<Item> items = new ArrayList<Item>();
    }

    public static String currency = "Sunstones", season = "Season 1", passPrice = "950";
    private static List<Section> shop;
    private static List<Item> free, premium;

    public static List<Section> shop() { load(); return shop; }

    public static List<Item> free() { load(); return free; }

    public static List<Item> premium() { load(); return premium; }

    private static void load() {
        if (shop != null) return;
        shop = new ArrayList<Section>();
        free = new ArrayList<Item>();
        premium = new ArrayList<Item>();
        JsonObject s = read("shop.json");
        if (s != null) {
            if (s.has("currency")) currency = s.get("currency").getAsString();
            for (JsonElement e : arr(s, "sections")) {
                JsonObject o = e.getAsJsonObject();
                Section sec = new Section();
                sec.title = str(o, "title");
                for (JsonElement i : arr(o, "items")) sec.items.add(item(i.getAsJsonObject()));
                shop.add(sec);
            }
        }
        JsonObject p = read("pass.json");
        if (p != null) {
            season = str(p, "season");
            if (p.has("price")) passPrice = p.get("price").getAsString();
            for (JsonElement e : arr(p, "free")) free.add(item(e.getAsJsonObject()));
            for (JsonElement e : arr(p, "premium")) premium.add(item(e.getAsJsonObject()));
        }
    }

    private static Item item(JsonObject o) {
        Item it = new Item();
        it.name = str(o, "name");
        it.kind = str(o, "kind");
        it.rarity = o.has("rarity") ? str(o, "rarity") : "Common";
        it.about = str(o, "about");
        it.emote = str(o, "emote");
        it.price = o.has("price") ? o.get("price").getAsInt() : 0;
        it.tier = o.has("tier") ? o.get("tier").getAsInt() : 0;
        return it;
    }

    private static String str(JsonObject o, String k) { return o.has(k) ? o.get(k).getAsString() : ""; }

    private static JsonArray arr(JsonObject o, String k) { return o.has(k) ? o.getAsJsonArray(k) : new JsonArray(); }

    private static JsonObject read(String file) {
        try {
            InputStream in = Minecraft.getMinecraft().getResourceManager().getResource(new ResourceLocation("vortex", "store/" + file)).getInputStream();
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
