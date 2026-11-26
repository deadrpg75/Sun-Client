package com.vortexclient.launcher;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** All instances under instances/. Also migrates the old single game/ folder into the first instance. */
final class Instances {
    private final Paths paths;
    private final List<Instance> list = new ArrayList<Instance>();

    Instances(Paths paths) {
        this.paths = paths;
        migrateLegacy();
        reload();
        if (list.isEmpty()) createDefault();
    }

    synchronized void reload() {
        list.clear();
        File[] dirs = paths.instances.listFiles();
        if (dirs != null) for (File d : dirs) {
            if (d.isDirectory() && !d.getName().startsWith(".")) list.add(Instance.load(d));
        }
        Collections.sort(list, new Comparator<Instance>() {
            public int compare(Instance a, Instance b) { return Long.compare(a.created, b.created); }
        });
    }

    synchronized List<Instance> all() { return new ArrayList<Instance>(list); }

    synchronized Instance get(String id) {
        for (Instance i : list) if (i.id.equals(id)) return i;
        return list.isEmpty() ? null : list.get(0);
    }

    synchronized Instance create(String name) {
        File dir = new File(paths.instances, uniqueId(name));
        dir.mkdirs();
        new File(dir, "mods").mkdirs();
        new File(dir, "resourcepacks").mkdirs();
        Instance in = Instance.load(dir);
        in.name = name.trim().isEmpty() ? "New instance" : name.trim();
        in.created = System.currentTimeMillis();
        in.save();
        list.add(in);
        return in;
    }

    /** Files of the default instance template (launcher resources /defaults/maxfps/, made by tools/default-instance/sync.py). */
    private static final String[] TEMPLATE = {"options.txt", "optionsof.txt", "config/vortex.json", "config/vortex-client.json",
            "config/entityculling.json", "config/phosphor.json"};

    /**
     * First start: one "Max FPS" instance with the owner's tuned settings (OptiFine, Entity Culling, Phosphor,
     * competitive video settings). Its mods are installed in the background by LauncherWindow.finishDefaultSetup.
     */
    synchronized Instance createDefault() {
        return fromTemplate(null, null);
    }

    /** A new instance from the Max FPS template, optionally reshaped by a Solar preset. */
    synchronized Instance fromTemplate(SolarPresets.Preset preset, String customName) {
        String name = "Max FPS";
        try {
            Map<String, Object> meta = Json.obj(Json.parse(resource("instance.json")));
            if (meta != null && meta.get("name") != null) name = Json.str(meta.get("name"));
        } catch (Exception ignored) {}
        Instance in = create(customName != null && !customName.trim().isEmpty() ? customName : name);
        for (String rel : TEMPLATE) {
            try {
                String data = resource(rel);
                if (data == null) continue;
                File f = new File(in.dir, rel);
                f.getParentFile().mkdirs();
                java.io.Writer w = new java.io.OutputStreamWriter(new java.io.FileOutputStream(f), java.nio.charset.Charset.forName("UTF-8"));
                try { w.write(data); } finally { w.close(); }
            } catch (IOException ignored) {}
        }
        if (preset != null) {
            preset.apply(in.dir);
            in.preset = preset.name;
            in.ownSettings = true;
        } else in.recommended = true;
        in.setupPending = true;
        in.save();
        return in;
    }

    /** The default template's mods: [projectId, slug, title] ("optifine" = OptiFine's own installer). */
    static List<String[]> templateMods() {
        List<String[]> out = new ArrayList<String[]>();
        try {
            Map<String, Object> meta = Json.obj(Json.parse(resource("instance.json")));
            List<Object> mods = Json.arr(meta.get("mods"));
            if (mods != null) for (Object o : mods) {
                Map<String, Object> m = Json.obj(o);
                out.add(new String[]{Json.str(m.get("projectId")), Json.str(m.get("slug")), Json.str(m.get("title"))});
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static String resource(String rel) throws IOException {
        java.io.InputStream in = Instances.class.getResourceAsStream("/defaults/maxfps/" + rel);
        if (in == null) return null;
        try { return Modrinth.readAll(in); } finally { in.close(); }
    }

    /** Moves the instance folder to the macOS Trash (so it can be recovered). */
    synchronized void delete(Instance in) throws IOException {
        Platform.moveToTrash(in.dir);
        list.remove(in);
    }

    private String uniqueId(String name) {
        String slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (slug.isEmpty()) slug = "instance";
        if (slug.length() > 40) slug = slug.substring(0, 40);
        String id = slug;
        for (int n = 2; new File(paths.instances, id).exists(); n++) id = slug + "-" + n;
        return id;
    }

    /** v0.2 kept a single game/ folder. Turn it into the "Vortex PvP" instance. */
    private void migrateLegacy() {
        File game = paths.legacyGame();
        File[] existing = paths.instances.listFiles();
        if (!game.isDirectory() || (existing != null && existing.length > 0)) return;
        File target = new File(paths.instances, "vortex-pvp");
        if (!game.renameTo(target)) return;
        new File(target, "mods/vertex-mod.jar").delete();
        new File(target, "mods/.vertex-addons.properties").delete();
        File oldCfg = new File(target, "config/vertex.json"), newCfg = new File(target, "config/vortex.json");
        if (oldCfg.isFile() && !newCfg.exists()) oldCfg.renameTo(newCfg);
        Instance in = Instance.load(target);
        in.name = "Vortex PvP";
        in.created = System.currentTimeMillis();
        in.save();
    }
}
