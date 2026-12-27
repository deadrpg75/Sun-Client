package com.sunclient.launcher;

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
        // each newer version (1.21.11 in 0.5, 26.3 later) gives everyone its Max FPS instance once (deleting it later is respected)
        for (GameVersion v : GameVersion.ALL) {
            if (!v.modern()) continue;
            File marker = new File(paths.instances, ".default-" + v.id);
            if (of(v).isEmpty() && !marker.exists()) {
                createDefault(v);
                try { marker.createNewFile(); } catch (IOException ignored) {}
            }
        }
    }

    /** Instances of one Minecraft version, in the Instances page's order. */
    synchronized List<Instance> of(GameVersion v) {
        List<Instance> out = new ArrayList<Instance>();
        for (Instance i : list) if (i.version.equals(v.id)) out.add(i);
        return out;
    }

    synchronized void reload() {
        list.clear();
        File[] dirs = paths.instances.listFiles();
        if (dirs != null) for (File d : dirs) {
            if (d.isDirectory() && !d.getName().startsWith(".")) list.add(Instance.load(d));
        }
        Collections.sort(list, new Comparator<Instance>() {
            public int compare(Instance a, Instance b) {
                if (a.order >= 0 && b.order >= 0) return Integer.compare(a.order, b.order);
                if (a.order >= 0 != b.order >= 0) return a.order >= 0 ? -1 : 1;     // arranged ones first
                return Long.compare(a.created, b.created);
            }
        });
    }

    /** Picks up what the game installed while it ran: new modpack instances and new mods. */
    synchronized void pickUp() {
        File[] dirs = paths.instances.listFiles();
        if (dirs == null) return;
        for (File d : dirs) {
            Instance have = null;
            for (Instance i : list) if (i.id.equals(d.getName())) have = i;
            if (have != null) have.syncContent();
            else if (new File(d, "instance.json").isFile()) list.add(Instance.load(d));
        }
    }

    synchronized List<Instance> all() { return new ArrayList<Instance>(list); }

    synchronized Instance get(String id) {
        for (Instance i : list) if (i.id.equals(id)) return i;
        return list.isEmpty() ? null : list.get(0);
    }

    synchronized Instance create(String name) { return create(name, GameVersion.LEGACY); }

    synchronized Instance create(String name, GameVersion v) {
        File dir = new File(paths.instances, uniqueId(name + (v.modern() ? " " + v.id : "")));
        dir.mkdirs();
        new File(dir, "mods").mkdirs();
        new File(dir, "resourcepacks").mkdirs();
        Instance in = Instance.load(dir);
        in.name = name.trim().isEmpty() ? "New instance" : name.trim();
        in.version = v.id;
        if (!v.modern()) in.loader = Instance.LOADER_LEGACY_FABRIC;   // Legacy Fabric on every computer: the best FPS for Sun Client
        if (v.plainFabric) in.loader = Instance.LOADER_FABRIC;
        // every new instance downloads right away (Solar mod, game files); "Empty" until a template says otherwise
        in.setupPending = true;
        if (in.preset == null || in.preset.isEmpty()) in.preset = "Empty";
        in.created = System.currentTimeMillis();
        in.save();
        list.add(in);
        return in;
    }

    /** Files of the default instance template (launcher resources /defaults/maxfps/: neutral, nobody's own settings). */
    private static final String[] TEMPLATE = {"options.txt", "optionsof.txt", "config/sun.json", "config/sun-client.json",
            "config/entityculling.json", "config/phosphor.json"};
    /** 1.21.11's Max FPS template (/defaults/maxfps-1.21.11/): vanilla options, Sun Client and the performance mods' configs. */
    private static final String[] MODERN_TEMPLATE = {"options.txt", "config/sunclient.json", "config/sodium-options.json",
            "config/sodium-extra-options.json", "config/dynamic_fps.json", "config/entityculling.json", "config/moreculling.toml",
            "config/iris.properties", "config/immediatelyfast.json", "config/badoptimizations.txt", "config/modmenu.json",
            "config/lithium.properties", "config/threadtweak.json"};

    static String[] template(GameVersion v) { return v.modern() ? MODERN_TEMPLATE : TEMPLATE; }

    /**
     * First start: one "Max FPS" instance with tuned settings (OptiFine, Entity Culling, Phosphor,
     * competitive video settings). Its mods are installed in the background by LauncherWindow.finishDefaultSetup.
     */
    synchronized Instance createDefault() { return createDefault(GameVersion.LEGACY); }

    synchronized Instance createDefault(GameVersion v) { return fromTemplate(v, null, null); }

    /** A new instance from the Max FPS template, optionally reshaped by a Solar preset. */
    synchronized Instance fromTemplate(SolarPresets.Preset preset, String customName) { return fromTemplate(GameVersion.LEGACY, preset, customName); }

    synchronized Instance fromTemplate(GameVersion v, SolarPresets.Preset preset, String customName) {
        String name = "Max FPS";
        try {
            Map<String, Object> meta = Json.obj(Json.parse(resource(v, "instance.json")));
            if (meta != null && meta.get("name") != null) name = Json.str(meta.get("name"));
        } catch (Exception ignored) {}
        Instance in = create(customName != null && !customName.trim().isEmpty() ? customName : name, v);
        in.preset = "";
        writeTemplate(paths, in);
        if (Platform.isMac() && (preset == null || preset.name.equals(MaxFps.NAME))) MaxFps.retina(in.dir, v.modern(), false);
        if (preset != null) {
            preset.apply(in.dir);
            in.preset = preset.name;
            in.ownSettings = true;
        } else in.recommended = true;
        in.setupPending = true;
        in.save();
        return in;
    }

    /** The neutral default settings of the instance's version, written into its folder. */
    static void writeTemplate(Paths paths, Instance in) {
        GameVersion v = in.game();
        for (String rel : template(v)) {
            try {
                String data = resource(v, rel);
                if (data == null) continue;
                File f = new File(in.dir, rel);
                f.getParentFile().mkdirs();
                java.io.Writer w = new java.io.OutputStreamWriter(new java.io.FileOutputStream(f), java.nio.charset.Charset.forName("UTF-8"));
                try { w.write(data); } finally { w.close(); }
            } catch (IOException ignored) {}
        }
        if (!v.modern()) {
            // Defaults for this computer (HardwareProfile): the template was tuned on Apple's OpenGL, where OptiFine's
            // Render Regions cost ~70%; NVIDIA, AMD and Intel drivers draw the terrain faster with them on.
            HardwareProfile hw = HardwareProfile.get(paths);
            SolarPresets.patchOptions(new File(in.dir, "options.txt"), hw.videoOptions());
            SolarPresets.patchOptions(new File(in.dir, "optionsof.txt"), hw.optifineOptions());
            in.hardwareProfile = hw.id;
        }
    }

    /** The default template's mods: [projectId, slug, title] ("optifine" = OptiFine's own installer). */
    static List<String[]> templateMods() { return templateMods(GameVersion.LEGACY); }

    /** [projectId, slug, title, flags] per mod; flags may contain "shaders" (only with a shader preset). */
    static List<String[]> templateMods(GameVersion v) {
        List<String[]> out = new ArrayList<String[]>();
        try {
            Map<String, Object> meta = Json.obj(Json.parse(resource(v, "instance.json")));
            List<Object> mods = Json.arr(meta.get("mods"));
            if (mods != null) for (Object o : mods) {
                Map<String, Object> m = Json.obj(o);
                out.add(new String[]{Json.str(m.get("projectId")), Json.str(m.get("slug")), Json.str(m.get("title")),
                        m.get("only") == null ? "" : Json.str(m.get("only"))});
            }
        } catch (Exception ignored) {}
        return out;
    }

    static String resource(GameVersion v, String rel) throws IOException {
        if (v.template == null) return null;                    // vanilla versions have no template
        java.io.InputStream in = Instances.class.getResourceAsStream("/defaults/" + v.template + "/" + rel);
        if (in == null) return null;
        try { return Modrinth.readAll(in); } finally { in.close(); }
    }

    /**
     * Installs a template instance's mods (first start, or a new preset instance): the version's Max FPS list from
     * Modrinth, plus Iris and a shader pack for shader presets, plus OptiFine from ~/Downloads on 1.8.9.
     */
    /**
     * A new instance's downloads, shown as progress in the launcher: the Solar mod for its version (GitHub release,
     * SHA-256 checked) and, for Fabric and vanilla versions, the game files and Java. Then the template's mods.
     */
    /** One at a time: instances share Java, libraries and assets. Does nothing when a setup that was running finished the job. */
    static synchronized void setup(Paths paths, Instance in, Installer.Log log) throws Exception {
        if (!in.setupPending) return;
        boolean mine = !Progress.active();                     // Play already shows its own progress
        if (mine) Progress.begin(in.id);
        try { download(paths, in, log); } finally { if (mine) Progress.end(); }
    }

    private static void download(Paths paths, Instance in, Installer.Log log) throws Exception {
        GameVersion v = in.game();
        if (v.solar() && in.includeSun) Addons.installBundledMod(paths, in, log);
        if (v.plain()) {
            GameLauncher.vanillaInstall(paths, v.id, log, v.plainFabric);
            if (v.plainFabric && !in.has("P7dR8mSH")) {
                try { log.line("Installing Fabric API into " + in.name + "…"); Modrinth.install(Modrinth.project("fabric-api"), in, log); }
                catch (Exception e) { log.line("Couldn't install Fabric API: " + e.getMessage()); }
            }
        } else if (v.fabric()) {
            String java = Runtimes.java(paths, v.java, log);
            new ModernInstaller(paths, v, log).install(Platform.inspect(java).isArm64());
        }
        setup(in, log);
    }

    static void setup(Instance in, Installer.Log log) throws IOException {
        boolean shaders = SolarPresets.wantsShaders(in);
        boolean empty = "Empty".equals(in.preset);            // an empty Fabric instance only gets Fabric API
        int done = 0, all = Math.max(1, templateMods(in.game()).size());
        for (String[] m : templateMods(in.game())) {
            if (in.legacyFabric()) break;                    // the 1.8.9 template's mods (OptiFine, Phosphor…) are Forge mods
            if (empty && !"fabric-api".equals(m[1])) continue;
            if (("shaders".equals(m[3]) || "shaderpack".equals(m[3])) && !shaders) continue;
            if ("optifine".equals(m[0])) {
                File jar = Addons.downloadedOptifine();      // otherwise "Install OptiFine" stays on the home page
                if (jar != null) Addons.installOptifine(in, jar);
                continue;
            }
            done++;
            if (in.has(m[0])) continue;
            log.line("Installing " + m[2] + " into " + in.name + "…");
            Progress.stage("Adding " + m[2], 0.86f + 0.12f * done / all, 0.86f + 0.12f * (done + 1) / all);
            try {
                Modrinth.install(Modrinth.project(m[1] != null ? m[1] : m[0]), in, log);
            } catch (IOException e) {
                // a mod without a build for this version yet must not stop the rest of the setup
                log.line("Skipped " + m[2] + ": " + e.getMessage());
            }
        }
        if (shaders && in.modern()) pickShaderPack(in);
        in.setupPending = false;
        in.save();
    }

    /** Iris: turn shaders on with the pack that was just installed (its file name changes with each release). */
    private static void pickShaderPack(Instance in) {
        List<File> packs = in.shaderFiles();
        if (packs.isEmpty()) return;
        File f = new File(in.dir, "config/iris.properties");
        try {
            Properties p = new Properties();
            if (f.isFile()) { java.io.InputStream s = new java.io.FileInputStream(f); try { p.load(s); } finally { s.close(); } }
            p.setProperty("enableShaders", "true");
            p.setProperty("shaderPack", packs.get(0).getName());
            f.getParentFile().mkdirs();
            java.io.OutputStream o = new java.io.FileOutputStream(f);
            try { p.store(o, "Iris (set up by Sun Client)"); } finally { o.close(); }
        } catch (IOException ignored) {}
    }

    /** Saves a new order (the Instances page's arrangement). */
    synchronized void reorder(List<Instance> order) {
        for (int i = 0; i < order.size(); i++) { order.get(i).order = i; order.get(i).save(); }
        reload();
    }

    /** Moves the instance folder to the Trash / Recycle Bin (so it can be recovered). */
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

    /** v0.2 kept a single game/ folder. Turn it into the "Sun PvP" instance. */
    private void migrateLegacy() {
        File game = paths.legacyGame();
        File[] existing = paths.instances.listFiles();
        if (!game.isDirectory() || (existing != null && existing.length > 0)) return;
        File target = new File(paths.instances, "vortex-pvp");
        if (!game.renameTo(target)) return;
        new File(target, "mods/vertex-mod.jar").delete();
        new File(target, "mods/.vertex-addons.properties").delete();
        File oldCfg = new File(target, "config/vertex.json"), newCfg = new File(target, "config/sun.json");
        if (oldCfg.isFile() && !newCfg.exists()) oldCfg.renameTo(newCfg);
        Instance in = Instance.load(target);
        in.name = "Sun PvP";
        in.created = System.currentTimeMillis();
        in.save();
    }
}
