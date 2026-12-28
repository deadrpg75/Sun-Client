package com.sunclient.launcher;

import java.io.*;
import java.nio.charset.Charset;
import java.util.*;

/**
 * One self-contained game folder (mods, resource packs, worlds, options) under instances/&lt;id&gt;/.
 * Its settings and the Modrinth projects installed into it live in instance.json.
 */
final class Instance {
    /** A Modrinth project installed into this instance. {@code file} is relative to the instance folder. */
    static final class Content {
        String projectId, slug, title, type, file, versionId, versionName, iconUrl;
        /** Its version was picked by hand (Browse → Choose version…): automatic updates leave it alone. */
        boolean pinned;
    }

    final String id;
    final File dir;
    String name;
    /** Minecraft version (GameVersion id). Instances made before 0.5 are 1.8.9. */
    String version = GameVersion.LEGACY.id;
    /** 1.8.9 only: "forge" or "legacy-fabric" (instances saved without it are Forge). Modern versions always use Fabric. */
    String loader = LOADER_FORGE;
    static final String LOADER_FORGE = "forge", LOADER_LEGACY_FABRIC = "legacy-fabric", LOADER_FABRIC = "fabric";
    /** Loader new 1.8.9 instances used to take (the one last played); new instances are now always Legacy Fabric. */
    static volatile String preferredLoader = LOADER_LEGACY_FABRIC;
    long created, lastPlayed;
    /** Position on the Instances page (-1 = by creation time). */
    int order = -1;
    boolean includeSun = true;
    int memoryMb;              // 0 = use the launcher default
    String iconUrl = "";       // set for modpack instances
    /** Chosen icon: "block:<id>" / "item:<id>" (InstanceIcons) or "custom" (icon.png in the folder); "" = default. */
    String icon = "";
    String packProjectId = "", packVersion = "";
    /** The default "Max FPS" instance (see Instances.createDefault): shown with a "Recommended" badge and guide. */
    boolean recommended;
    /** Whether to say so: not for a Minecraft version Sun Client's own mod doesn't support (any more). */
    boolean showRecommended() { return recommended && game().solar(); }
    /** Its mods still have to be installed (done in the background once the launcher window is up). */
    boolean setupPending;
    /** Keeps its own video / Solar settings instead of the shared ones (Solar presets). */
    boolean ownSettings;
    /** The Solar preset it was made from ("" = none). */
    String preset = "";
    /** HardwareProfile id its defaults were picked for ("" = made before profiles). */
    String hardwareProfile = "";
    final Map<String, Content> content = new LinkedHashMap<String, Content>();

    private Instance(String id, File dir) {
        this.id = id;
        this.dir = dir;
    }

    GameVersion game() {
        GameVersion g = GameVersion.of(version);
        return LOADER_FABRIC.equals(loader) && g.plain() ? GameVersion.fabricOf(g.id) : g;
    }

    /** "Legacy Fabric", "Forge", "Fabric" or "Vanilla". */
    String loaderName() { return !game().modern() && legacyFabric() ? GameVersion.LEGACY_FABRIC.loader : game().loader; }

    /** "Legacy Fabric 1.8.9". */
    String label() { return loaderName() + " " + version; }
    /** game(), with 1.8.9's loader told apart: which files to look for on Modrinth and CurseForge. */
    GameVersion browse() { return legacyFabric() ? GameVersion.LEGACY_FABRIC : game(); }
    boolean modern() { return game().modern(); }
    /** A 1.8.9 instance that runs on Legacy Fabric instead of Forge. */
    boolean legacyFabric() { return !modern() && LOADER_LEGACY_FABRIC.equals(loader); }

    File mods() { return new File(dir, "mods"); }
    File resourcePacks() { return new File(dir, "resourcepacks"); }
    private File meta() { return new File(dir, "instance.json"); }

    static Instance load(File dir) {
        Instance in = new Instance(dir.getName(), dir);
        in.name = dir.getName();
        in.created = dir.lastModified();
        File meta = in.meta();
        if (meta.isFile()) {
            try {
                Map<String, Object> m = Json.obj(Json.parse(Installer.readFile(meta)));
                in.seen = meta.lastModified();
                if (m.get("name") != null) in.name = Json.str(m.get("name"));
                if (m.get("version") != null) in.version = Json.str(m.get("version"));
                if (LOADER_LEGACY_FABRIC.equals(m.get("loader"))) in.loader = LOADER_LEGACY_FABRIC;
                if (LOADER_FABRIC.equals(m.get("loader"))) in.loader = LOADER_FABRIC;
                in.created = Json.num(m.get("created"));
                if (m.get("order") != null) in.order = (int) Json.num(m.get("order"));
                in.lastPlayed = Json.num(m.get("lastPlayed"));
                in.includeSun = !Boolean.FALSE.equals(m.get("includeSun")) && !Boolean.FALSE.equals(m.get("includeVortex"));   // includeVortex before v0.6
                in.memoryMb = (int) Json.num(m.get("memoryMb"));
                in.ownSettings = Boolean.TRUE.equals(m.get("ownSettings"));
                if (m.get("preset") != null) in.preset = Json.str(m.get("preset"));
                if (m.get("hardwareProfile") != null) in.hardwareProfile = Json.str(m.get("hardwareProfile"));
                if (m.get("iconUrl") != null) in.iconUrl = Json.str(m.get("iconUrl"));
                if (m.get("icon") != null) in.icon = Json.str(m.get("icon"));
                if (m.get("packProjectId") != null) in.packProjectId = Json.str(m.get("packProjectId"));
                if (m.get("packVersion") != null) in.packVersion = Json.str(m.get("packVersion"));
                in.recommended = Boolean.TRUE.equals(m.get("recommended"));
                in.setupPending = Boolean.TRUE.equals(m.get("setupPending"));
                Map<String, Object> c = Json.obj(m.get("content"));
                if (c != null) for (Map.Entry<String, Object> e : c.entrySet()) {
                    Map<String, Object> o = Json.obj(e.getValue());
                    Content x = new Content();
                    x.projectId = e.getKey();
                    x.slug = Json.str(o.get("slug"));
                    x.title = Json.str(o.get("title"));
                    x.type = Json.str(o.get("type"));
                    x.file = Json.str(o.get("file"));
                    x.versionId = Json.str(o.get("versionId"));
                    x.versionName = Json.str(o.get("versionName"));
                    x.iconUrl = Json.str(o.get("iconUrl"));
                    x.pinned = Boolean.TRUE.equals(o.get("pinned"));
                    if (x.file != null) in.content.put(x.projectId, x);
                }
            } catch (Exception ignored) {}
        }
        return in;
    }

    /** instance.json as this process last read or wrote it: the game installs mods too (GameBrowser). */
    private long seen;

    /** Takes over what another process installed since then. Returns true if there was anything. */
    synchronized boolean syncContent() {
        long now = meta().lastModified();
        if (now == 0 || now == seen) return false;
        seen = now;
        boolean changed = false;
        Map<String, Content> theirs = load(dir).content;
        for (Iterator<Content> it = content.values().iterator(); it.hasNext(); ) {          // removed there
            Content c = it.next();
            if (theirs.containsKey(c.projectId) || new File(dir, c.file).exists() || new File(dir, c.file + ".disabled").exists()) continue;
            it.remove();
            changed = true;
        }
        for (Content c : theirs.values()) {
            Content have = content.get(c.projectId);
            if (have != null && have.file.equals(c.file)) continue;
            if (!new File(dir, c.file).exists() && !new File(dir, c.file + ".disabled").exists()) continue;
            content.put(c.projectId, c);
            changed = true;
        }
        return changed;
    }

    synchronized void save() {
        syncContent();
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("name", name);
        m.put("version", version);
        m.put("loader", loader);
        m.put("created", created);
        m.put("order", order);
        m.put("lastPlayed", lastPlayed);
        m.put("includeSun", includeSun);
        m.put("memoryMb", memoryMb);
        m.put("ownSettings", ownSettings);
        m.put("preset", preset);
        if (!hardwareProfile.isEmpty()) m.put("hardwareProfile", hardwareProfile);
        m.put("iconUrl", iconUrl);
        m.put("icon", icon);
        m.put("packProjectId", packProjectId);
        m.put("packVersion", packVersion);
        m.put("recommended", recommended);
        m.put("setupPending", setupPending);
        Map<String, Object> c = new LinkedHashMap<String, Object>();
        for (Content x : content.values()) {
            Map<String, Object> o = new LinkedHashMap<String, Object>();
            o.put("slug", x.slug);
            o.put("title", x.title);
            o.put("type", x.type);
            o.put("file", x.file);
            o.put("versionId", x.versionId);
            o.put("versionName", x.versionName);
            o.put("iconUrl", x.iconUrl);
            if (x.pinned) o.put("pinned", true);
            c.put(x.projectId, o);
        }
        m.put("content", c);
        try {
            dir.mkdirs();
            Writer w = new OutputStreamWriter(new FileOutputStream(meta()), Charset.forName("UTF-8"));
            try { w.write(Json.write(m)); } finally { w.close(); }
            seen = meta().lastModified();
        } catch (IOException ignored) {}
    }

    /** True if the project's file (enabled or disabled) is still on disk. */
    synchronized boolean has(String projectId) {
        Content c = content.get(projectId);
        if (c == null) return false;
        File f = new File(dir, c.file);
        return f.isFile() || new File(dir, c.file + ".disabled").isFile();
    }

    synchronized void pin(String projectId, boolean on) {
        Content c = content.get(projectId);
        if (c == null || c.pinned == on) return;
        c.pinned = on;
        save();
    }

    /** The Modrinth record for a file such as "mods/foo.jar" (also matches "mods/foo.jar.disabled"). */
    synchronized Content byFile(String relPath) {
        String p = relPath.endsWith(".disabled") ? relPath.substring(0, relPath.length() - 9) : relPath;
        for (Content c : content.values()) if (p.equals(c.file)) return c;
        return null;
    }

    /** Jar files in mods/, enabled ones and ones renamed to *.jar.disabled, minus the bundled Sun mod. */
    List<File> modFiles() { return list(mods(), new String[]{".jar", ".jar.disabled"}); }

    File shaderPacks() { return new File(dir, "shaderpacks"); }
    File saves() { return new File(dir, "saves"); }

    /** OptiFine shader packs: .zip files and folders in shaderpacks/. */
    List<File> shaderFiles() {
        List<File> out = list(shaderPacks(), new String[]{".zip", ".zip.disabled"});
        File[] dirs = shaderPacks().listFiles();
        if (dirs != null) for (File d : dirs) if (d.isDirectory() && !d.getName().startsWith(".")) out.add(d);
        Collections.sort(out, BY_NAME);
        return out;
    }

    /** Worlds / maps: folders in saves/ with a level.dat. */
    List<File> worlds() {
        List<File> out = new ArrayList<File>();
        File[] dirs = saves().listFiles();
        if (dirs != null) for (File d : dirs) if (d.isDirectory() && new File(d, "level.dat").isFile()) out.add(d);
        Collections.sort(out, BY_NAME);
        return out;
    }

    List<File> resourcePackFiles() {
        List<File> out = list(resourcePacks(), new String[]{".zip", ".zip.disabled"});
        File[] dirs = resourcePacks().listFiles();
        if (dirs != null) for (File d : dirs) if (d.isDirectory() && !d.getName().startsWith(".")) out.add(d);
        Collections.sort(out, BY_NAME);
        return out;
    }

    private static List<File> list(File dir, String[] suffixes) {
        List<File> out = new ArrayList<File>();
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (!f.isFile() || n.equals(Addons.MOD_FILE) || n.equals("vortex-mod.jar")) continue;
            for (String s : suffixes) if (n.endsWith(s)) { out.add(f); break; }
        }
        Collections.sort(out, BY_NAME);
        return out;
    }

    private static final Comparator<File> BY_NAME = new Comparator<File>() {
        public int compare(File a, File b) { return a.getName().compareToIgnoreCase(b.getName()); }
    };

    static boolean isDisabled(File f) { return f.getName().endsWith(".disabled"); }

    /** Enables or disables a mod or pack by renaming it to/from *.disabled. Returns the new file. */
    File setEnabled(File f, boolean enabled) throws IOException {
        if (isDisabled(f) != enabled) return f;
        File target = enabled
                ? new File(f.getParentFile(), f.getName().substring(0, f.getName().length() - 9))
                : new File(f.getParentFile(), f.getName() + ".disabled");
        if (!f.renameTo(target)) throw new IOException("Could not rename " + f.getName());
        return target;
    }

    String relative(File f) {
        String base = dir.getAbsolutePath() + File.separator;
        String p = f.getAbsolutePath();
        return p.startsWith(base) ? p.substring(base.length()).replace(File.separatorChar, '/') : f.getName();
    }

    int modCount() { return modFiles().size() + (includeSun ? 1 : 0); }

    @Override public String toString() { return name; }
}
