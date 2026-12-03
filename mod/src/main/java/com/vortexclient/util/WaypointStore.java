package com.vortexclient.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Waypoints, per world (server address, or the singleplayer world's folder) and dimension, in
 * config/vortex/waypoints.json. Same format and dimension names as the 1.21.x Sun Client.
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

    private static File file() { return new File(Minecraft.getMinecraft().mcDataDir, "config/vortex/waypoints.json"); }

    /** "server:host", "world:<folder>", "other", or "" outside a world. */
    public static String worldKey() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null) return "";
        if (mc.getCurrentServerData() != null) return "server:" + mc.getCurrentServerData().serverIP.toLowerCase(Locale.ROOT);
        if (mc.getIntegratedServer() != null) return "world:" + mc.getIntegratedServer().getFolderName();
        return "other";
    }

    public static String dimension() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null) return "";
        int d = mc.theWorld.provider.getDimensionId();
        return d == 0 ? "minecraft:overworld" : d == -1 ? "minecraft:the_nether" : d == 1 ? "minecraft:the_end" : "dim:" + d;
    }

    public static List<Waypoint> here() {
        load();
        String k = worldKey();
        if (k.isEmpty()) return new ArrayList<Waypoint>();
        List<Waypoint> l = worlds.get(k);
        if (l == null) worlds.put(k, l = new ArrayList<Waypoint>());
        return l;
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
        worlds = new LinkedHashMap<String, List<Waypoint>>();
        try {
            File f = file();
            if (!f.isFile()) return;
            JsonObject root = new JsonParser().parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                List<Waypoint> list = new ArrayList<Waypoint>();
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
            File f = file();
            f.getParentFile().mkdirs();
            Files.write(f.toPath(), GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }
}
