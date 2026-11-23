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
        if (list.isEmpty()) create("Vortex PvP");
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
