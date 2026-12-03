package com.sunclient.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Waypoints, per world (server address, or the singleplayer world's folder) and dimension, in
 * config/sunclient/waypoints.json. Read on first use, written right after every change.
 */
public final class WaypointStore {
    private WaypointStore() {}

    public static final class Waypoint {
        public String name = "Waypoint", dim = "minecraft:overworld";
        public int x, y, z;
        public int color = 0xFFFFB347;
        public boolean visible = true, death;
        public long created = System.currentTimeMillis();
    }

    /** The Sun Client waypoint colours: sunrise to dusk. */
    public static final int[] COLORS = {0xFFFFB347, 0xFFFF7A5A, 0xFFFF9EC8, 0xFFB78CFF, 0xFF7FB8FF, 0xFF6FE3A8, 0xFFFFF27A, 0xFFFFFFFF};

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Map<String, List<Waypoint>> worlds;

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("sunclient").resolve("waypoints.json"); }

    /** Which world you're in: "server:host" or "world:<folder>", or "" outside a world. */
    public static String worldKey() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return "";
        if (mc.getCurrentServer() != null) return "server:" + mc.getCurrentServer().ip.toLowerCase(java.util.Locale.ROOT);
        if (mc.getSingleplayerServer() != null)
            return "world:" + mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).normalize().getFileName();
        return "other";
    }

    public static String dimension() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? "" : mc.level.dimension().identifier().toString();
    }

    /** This world's waypoints (all dimensions); edit through the methods below so they are saved. */
    public static List<Waypoint> here() {
        load();
        String k = worldKey();
        if (k.isEmpty()) return new ArrayList<>();
        return worlds.computeIfAbsent(k, x -> new ArrayList<>());
    }

    public static Waypoint add(String name, int x, int y, int z, boolean death) {
        List<Waypoint> list = here();
        Waypoint w = new Waypoint();
        w.name = name;
        w.x = x; w.y = y; w.z = z;
        w.dim = dimension();
        w.death = death;
        w.color = death ? 0xFFFF5A5A : COLORS[list.size() % COLORS.length];
        list.add(w);
        save();
        return w;
    }

    public static void remove(Waypoint w) { here().remove(w); save(); }

    /** Keeps the newest n death waypoints of this world. */
    public static void trimDeaths(int keep) {
        List<Waypoint> list = here();
        int deaths = 0;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (!list.get(i).death) continue;
            if (++deaths > keep) list.remove(i);
        }
        save();
    }

    private static void load() {
        if (worlds != null) return;
        worlds = new LinkedHashMap<>();
        try {
            if (!Files.isRegularFile(file())) return;
            JsonObject root = JsonParser.parseString(Files.readString(file())).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                List<Waypoint> list = new ArrayList<>();
                for (JsonElement el : e.getValue().getAsJsonArray()) list.add(GSON.fromJson(el, Waypoint.class));
                worlds.put(e.getKey(), list);
            }
        } catch (Exception ignored) {}
    }

    public static void save() {
        load();
        try {
            JsonObject root = new JsonObject();
            for (Map.Entry<String, List<Waypoint>> e : worlds.entrySet()) {
                if (e.getValue().isEmpty()) continue;
                JsonArray a = new JsonArray();
                for (Waypoint w : e.getValue()) a.add(GSON.toJsonTree(w));
                root.add(e.getKey(), a);
            }
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(root));
        } catch (Exception ignored) {}
    }
}
