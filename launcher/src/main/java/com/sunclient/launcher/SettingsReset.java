package com.sunclient.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.*;

/**
 * Once, on the first start of 0.1.0: video, control, Sun Client and HUD settings go back to neutral defaults in every
 * instance, because early versions handed out one person's own. Everything is copied to
 * settings-before-0.1.0/ first and can be brought back from the question the launcher then asks.
 * Never touched: accounts, worlds, mods, packs, waypoints, saved presets, your skin, cosmetics and friends.
 */
final class SettingsReset {
    private SettingsReset() {}

    /** Kept from Minecraft's options.txt: what isn't a preference about video, controls or sound. */
    private static final List<String> KEEP_OPTIONS = Arrays.asList("version", "lang", "resourcePacks", "incompatibleResourcePacks", "mainHand",
            "tutorialStep", "joinedFirstServer", "skipMultiplayerWarning", "onboardAccessibility", "soundDevice", "forceUnicodeFont");
    /** Kept from Sun Client's own file: who you are, what you own, who you play with. */
    private static final List<String> KEEP_CLIENT = Arrays.asList("skinName", "skinSource", "showSkin", "pose", "spawnStyle", "cape", "outfit", "unlocked",
            "party", "friends", "best", "bestSprint", "nametagIcon", "othersIcons", "othersCapes", "iconColor", "invIcon", "tabLogos", "welcomed",
            "crosshairPacksAsked", "minigamesOnM");

    private static File marker(Paths p) { return new File(p.base, "settings-reset-0.1.0"); }
    static File backup(Paths p) { return new File(p.base, "settings-before-0.1.0"); }

    /** True if the settings were reset and nobody has been told yet. */
    static boolean untold(Paths p) {
        try { return marker(p).isFile() && read(marker(p)).trim().equals("reset"); } catch (IOException e) { return false; }
    }

    static void told(Paths p) { try { write(marker(p), "done"); } catch (IOException ignored) {} }

    /** Resets once. Returns true if it did. While a game is open it waits for the next start (the game would save over it). */
    static synchronized boolean run(Paths paths, Settings settings, Instances instances) {
        if (marker(paths).exists() || GameSession.open(paths)) return false;
        if (!settings.tourDone) {                                 // new here: nothing to reset
            try { write(marker(paths), "done"); } catch (IOException ignored) {}
            return false;
        }
        List<Instance> all = new ArrayList<Instance>();
        for (Instance in : instances.all()) if (in.dir.isDirectory()) all.add(in);
        boolean any = false;
        try {
            // copy everything first: if that fails, nothing is changed
            Set<File> shared = new LinkedHashSet<File>();
            for (Instance in : all) {
                SettingsSync.migrateOldNames(in.dir);
                for (String rel : files(in)) any |= copy(new File(in.dir, rel), new File(backup(paths), "instances/" + in.id + "/" + rel));
                File s = SettingsSync.dir(paths, in);
                if (!shared.add(s)) continue;
                if (!in.modern()) SettingsSync.migrateOldNames(s);
                for (String rel : files(in)) any |= copy(new File(s, rel), new File(backup(paths), s.getName() + "/" + rel));
            }
            for (Instance in : all) {
                File s = SettingsSync.dir(paths, in), from = in.ownSettings ? in.dir : s;           // what the game used last
                reset(paths, in, from);
            }
            for (Instance in : all) for (String rel : files(in)) new File(SettingsSync.dir(paths, in), rel).delete();
            write(marker(paths), any ? "reset" : "done");
        } catch (IOException e) {
            System.err.println("Settings reset: " + e.getMessage() + " (tries again at the next start)");
            return false;
        }
        return any;
    }

    private static String[] files(Instance in) {
        List<String> l = new ArrayList<String>(Arrays.asList(SettingsSync.files(in)));
        l.remove("config/iris.properties");                       // which shader pack is on: yours
        return l.toArray(new String[0]);
    }

    private static void reset(Paths paths, Instance in, File used) throws IOException {
        List<String> options = new ArrayList<String>();
        File o = new File(used, "options.txt");
        if (!o.isFile()) o = new File(in.dir, "options.txt");
        if (o.isFile()) for (String line : read(o).split("\\r?\\n")) {
            String key = line.contains(":") ? line.substring(0, line.indexOf(':')) : "";
            if (KEEP_OPTIONS.contains(key) || key.startsWith("modelPart_")) options.add(line);
        }
        String client = in.modern() ? "config/sunclient.json" : "config/sun-client.json";
        File c = new File(used, client);
        if (!c.isFile()) c = new File(in.dir, client);
        Map<String, Object> keep = new LinkedHashMap<String, Object>();
        if (c.isFile()) {
            Map<String, Object> root = null;
            try { root = Json.obj(Json.parse(read(c))); } catch (RuntimeException ignored) {} catch (IOException ignored) {}
            Map<String, Object> cl = root == null || !in.modern() ? root : Json.obj(root.get("client"));
            if (cl != null) for (String k : KEEP_CLIENT) if (cl.containsKey(k)) keep.put(k, cl.get(k));
        }

        for (String rel : files(in)) new File(in.dir, rel).delete();
        SolarPresets.Preset preset = null;
        for (SolarPresets.Preset p : SolarPresets.list(in.game())) if (p.name.equals(in.preset)) preset = p;
        if (in.recommended || preset != null) {
            Instances.writeTemplate(paths, in);
            if (Platform.isMac() && (preset == null || preset.name.equals(MaxFps.NAME))) MaxFps.retina(in.dir, in.modern(), false);
            if (preset != null) preset.apply(in.dir);
        }

        if (!options.isEmpty()) {
            File f = new File(in.dir, "options.txt");
            StringBuilder sb = new StringBuilder();
            Set<String> has = new HashSet<String>();
            for (String l : options) { sb.append(l).append('\n'); has.add(l.substring(0, l.indexOf(':'))); }
            if (f.isFile()) for (String l : read(f).split("\\r?\\n"))
                if (!l.isEmpty() && !has.contains(l.contains(":") ? l.substring(0, l.indexOf(':')) : l)) sb.append(l).append('\n');
            write(f, sb.toString());
        }
        if (!keep.isEmpty()) {
            Map<String, Map<String, Object>> change = new LinkedHashMap<String, Map<String, Object>>();
            change.put(in.modern() ? "client" : "", keep);
            SolarPresets.patchJson(new File(in.dir, client), change);
        }
        in.save();
    }

    /** Puts the settings from before back. */
    static void undo(Paths paths) throws IOException {
        File b = backup(paths);
        File[] fs = b.listFiles();
        if (fs != null) for (File f : fs) if (f.isDirectory()) tree(f, new File(paths.base, f.getName()));
        told(paths);
    }

    private static void tree(File from, File to) throws IOException {
        File[] fs = from.listFiles();
        if (fs != null) for (File f : fs) if (f.isDirectory()) tree(f, new File(to, f.getName())); else copy(f, new File(to, f.getName()));
    }

    private static boolean copy(File from, File to) throws IOException {
        if (!from.isFile()) return false;
        if (to.getParentFile() != null) to.getParentFile().mkdirs();
        Files.copy(from.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return true;
    }

    private static String read(File f) throws IOException { return new String(Files.readAllBytes(f.toPath()), Charset.forName("UTF-8")); }

    private static void write(File f, String s) throws IOException {
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        Files.write(f.toPath(), s.getBytes(Charset.forName("UTF-8")));
    }
}
