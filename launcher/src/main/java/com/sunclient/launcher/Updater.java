package com.sunclient.launcher;

import java.io.*;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Launcher updates from GitHub releases (deadrpg75/Sun-Client).
 *
 * A release counts when its tag starts with a version ("v0.6.0", "v0.6.0-windows"), that version is newer than this
 * build, and it has a file for this platform: SunClient-&lt;ver&gt;-windows-x64.zip (the "Sun Client" folder made by
 * :launcher:windows) or SunClient-&lt;ver&gt;-macos-arm64.zip (Sun Client.app, made by :launcher:macZip). Pre-releases
 * count when Settings.betaUpdates is on. Downloads are checked against the SHA-256 GitHub publishes for each file.
 *
 * Installing: the new build is unpacked next to the data folder, then a small script waits for the launcher to quit,
 * swaps the files (Windows: robocopy into the install folder, keeping Inno Setup's uninstaller; macOS: replaces the
 * .app) and starts the new launcher. Instances, settings and accounts live in the data folder and are not touched.
 *
 * Test hooks: -Dsun.update.api=&lt;url of a releases JSON, file: allowed&gt;, -Dsun.update.yes=true (no dialog).
 */
final class Updater {
    /** Test hook: -Dsun.update.slowKBs=N throttles the download to N KB/s (to watch the in-game progress). */
    private static final int SLOW_KBS = Integer.getInteger("sun.update.slowKBs", 0);
    static final String REPO = "deadrpg75/Sun-Client";
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private Updater() {}

    static final class Release {
        String version, tag, name, notes, page, assetName, assetUrl, sha256;
        long size;
        boolean prerelease;
    }

    interface Progress { void at(long done, long total); }

    // ------------------------------------------------------------------ checking

    /** This platform's release file ending, or null where updates aren't packaged. */
    static String assetSuffix() {
        if (Platform.isWindows()) return "-windows-x64.zip";
        if (Platform.isMac()) return "-macos-arm64.zip";
        return null;
    }

    /** The newest release newer than this build with a file for this platform, or null. */
    static Release check(boolean includePrereleases) throws IOException {
        String suffix = assetSuffix();
        if (suffix == null) return null;
        String api = System.getProperty("sun.update.api", "https://api.github.com/repos/" + REPO + "/releases?per_page=30");
        List<Object> list;
        try {
            list = Json.arr(Json.parse(read(api)));
        } catch (IOException e) {
            // GitHub's API allows 60 anonymous checks an hour per network address (a school shares one): use the
            // release feed and the .sha256 file published next to each zip instead, neither of which is limited
            if (System.getProperty("sun.update.api") != null) throw e;
            System.err.println("Update: GitHub API unavailable (" + e.getMessage() + "), using the release feed");
            return checkFeed(suffix);
        }
        Release best = null;
        for (Object o : list) {
            Map<String, Object> r = Json.obj(o);
            if (r == null || Boolean.TRUE.equals(r.get("draft"))) continue;
            boolean pre = Boolean.TRUE.equals(r.get("prerelease"));
            if (pre && !includePrereleases) continue;
            String tag = Json.str(r.get("tag_name"));
            String version = versionOf(tag);
            if (version == null || compare(version, LauncherWindow.VERSION) <= 0) continue;
            if (best != null && compare(version, best.version) <= 0) continue;
            List<Object> assets = Json.arr(r.get("assets"));
            Map<String, Object> file = null;
            String sha = null;
            if (assets != null) for (Object ao : assets) {
                Map<String, Object> a = Json.obj(ao);
                String n = Json.str(a.get("name"));
                if (n != null && n.startsWith("SunClient-") && n.endsWith(suffix)) file = a;
            }
            if (file == null) continue;
            String digest = file.get("digest") == null ? null : Json.str(file.get("digest"));
            if (digest != null && digest.startsWith("sha256:")) sha = digest.substring(7);
            if (sha == null && assets != null) {        // older releases: a "<file>.sha256" next to it
                for (Object ao : assets) {
                    Map<String, Object> a = Json.obj(ao);
                    if ((Json.str(file.get("name")) + ".sha256").equals(Json.str(a.get("name")))) {
                        String text = read(Json.str(a.get("browser_download_url"))).trim();
                        sha = text.split("\\s+")[0];
                    }
                }
            }
            if (sha == null || !sha.matches("(?i)[0-9a-f]{64}")) continue;   // never install what can't be checked
            Release rel = new Release();
            rel.version = version;
            rel.tag = tag;
            rel.name = r.get("name") == null ? "Sun Client " + version : Json.str(r.get("name"));
            rel.notes = r.get("body") == null ? "" : Json.str(r.get("body"));
            rel.page = r.get("html_url") == null ? "https://github.com/" + REPO + "/releases" : Json.str(r.get("html_url"));
            rel.prerelease = pre;
            rel.assetName = Json.str(file.get("name"));
            rel.assetUrl = Json.str(file.get("browser_download_url"));
            rel.size = file.get("size") instanceof Number ? ((Number) file.get("size")).longValue() : -1;
            rel.sha256 = sha.toLowerCase(Locale.ROOT);
            best = rel;
        }
        return best;
    }

    /**
     * The newest release from github.com/REPO/releases.atom (not rate limited) whose zip has a "&lt;zip&gt;.sha256"
     * next to it. The feed doesn't say which releases are pre-releases, so every one counts here.
     */
    static Release checkFeed(String suffix) throws IOException {
        String feed = System.getProperty("sun.update.feed", "https://github.com/" + REPO + "/releases.atom");
        String xml = read(feed);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("/releases/tag/([^\"<>\\s]+)\"").matcher(xml);
        java.util.List<String> tags = new java.util.ArrayList<String>();
        while (m.find()) if (!tags.contains(m.group(1))) tags.add(m.group(1));
        Release best = null;
        for (String tag : tags) {
            String version = versionOf(tag);
            if (version == null || compare(version, LauncherWindow.VERSION) <= 0) continue;
            if (best != null && compare(version, best.version) <= 0) continue;
            String asset = "SunClient-" + version + suffix;
            String base = System.getProperty("sun.update.download", "https://github.com/" + REPO + "/releases/download/") + tag + "/";
            String sha;
            try {
                sha = read(base + asset + ".sha256").trim().split("\\s+")[0];
            } catch (IOException e) {
                continue;                               // no checksum, no file for this platform, or not reachable
            }
            if (!sha.matches("(?i)[0-9a-f]{64}")) continue;
            Release rel = new Release();
            rel.version = version;
            rel.tag = tag;
            rel.name = "Sun Client " + version;
            rel.notes = "";
            rel.page = "https://github.com/" + REPO + "/releases/tag/" + tag;
            rel.assetName = asset;
            rel.assetUrl = base + asset;
            rel.size = -1;
            rel.sha256 = sha.toLowerCase(Locale.ROOT);
            best = rel;
        }
        return best;
    }

    /** Versions started again at 0.1.0. Apps from before (up to 0.8.8) only take a higher number, so one release named
     *  "v0.9.0-bridge" holds the newest app for them; apps from 0.1.0 on never look at it. */
    static final String BRIDGE = "-bridge";

    /** "v0.6.0-windows" → "0.6.0"; null when the tag isn't a version (or is only for apps from before 0.1.0). */
    static String versionOf(String tag) {
        if (tag == null || tag.endsWith(BRIDGE)) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^v?(\\d+(?:\\.\\d+)*)").matcher(tag.trim());
        return m.find() ? m.group(1) : null;
    }

    /** Numeric version comparison: 0.10.0 > 0.9.2, 1.0 == 1.0.0. */
    static int compare(String a, String b) {
        String[] x = a.split("\\D+"), y = b.split("\\D+");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            long p = i < x.length && !x[i].isEmpty() ? Long.parseLong(x[i]) : 0;
            long q = i < y.length && !y[i].isEmpty() ? Long.parseLong(y[i]) : 0;
            if (p != q) return p < q ? -1 : 1;
        }
        return 0;
    }

    // ------------------------------------------------------------------ where this launcher is installed

    /**
     * The folder (Windows: the one holding Sun Client.exe, app\ and runtime\) or .app (macOS) this launcher runs
     * from, or null when it isn't an installed build (e.g. java -jar from build/libs).
     */
    static File installRoot() {
        if (Platform.isWindows()) {
            String exe = System.getProperty("sun.launcher.exe");
            if (exe == null) return null;
            File dir = new File(exe).getParentFile();
            return dir != null && new File(dir, "app").isDirectory() && new File(dir, "runtime").isDirectory() ? dir : null;
        }
        if (Platform.isMac()) {
            try {
                File f = new File(Updater.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                for (File d = f; d != null; d = d.getParentFile()) if (d.getName().endsWith(".app")) return d;
            } catch (Exception ignored) {}
        }
        return null;
    }

    /**
     * Where the update goes. Windows: the install folder. macOS: the .app itself, unless macOS runs it from a
     * read-only copy (App Translocation: an app opened straight from Downloads) or its folder can't be written;
     * then the update is installed into Applications (/Applications, else ~/Applications).
     */
    static File installTarget() { return installTarget(installRoot()); }

    static File installTarget(File root) {
        if (root == null || !Platform.isMac()) return root;
        File parent = root.getParentFile();
        boolean translocated = root.getPath().contains("/AppTranslocation/");
        if (!translocated && parent != null && writable(parent)) return root;
        File apps = new File("/Applications");
        if (writable(apps)) return new File(apps, "Sun Client.app");
        File mine = new File(System.getProperty("user.home"), "Applications");
        mine.mkdirs();
        return writable(mine) ? new File(mine, "Sun Client.app") : null;
    }

    /** True when an update can be installed (otherwise the release page is opened instead). */
    static boolean canInstall() {
        File target = installTarget();
        if (target == null) return false;
        return Platform.isMac() ? writable(target.getParentFile()) : writable(target);
    }

    private static boolean writable(File dir) {
        File probe = new File(dir, ".sun-update-probe-" + System.nanoTime());
        try {
            if (!probe.createNewFile()) return false;
            return probe.delete();
        } catch (IOException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ download

    /** Downloads the release file into cache/update/ and checks its SHA-256. */
    static File download(Paths paths, Release r, Progress progress) throws IOException {
        File dir = new File(paths.cache, "update");
        dir.mkdirs();
        File dest = new File(dir, r.assetName);
        if (dest.isFile() && r.sha256.equals(sha256(dest))) return dest;
        File tmp = new File(dir, r.assetName + ".part");
        InputStream in = openStream(r.assetUrl);
        OutputStream out = new FileOutputStream(tmp);
        try {
            byte[] buf = new byte[65536];
            long done = 0, lastReport = 0;
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                done += n;
                if (SLOW_KBS > 0) try { Thread.sleep(n * 1000L / (SLOW_KBS * 1024L)); } catch (InterruptedException e) { throw new IOException("Interrupted"); }
                if (progress != null && (done - lastReport > 512 * 1024 || done == r.size)) { progress.at(done, r.size); lastReport = done; }
            }
        } finally {
            in.close();
            out.close();
        }
        String got = sha256(tmp);
        if (!r.sha256.equals(got)) {
            tmp.delete();
            throw new IOException("The update download was damaged (checksum mismatch). Try again.");
        }
        if (dest.exists() && !dest.delete()) throw new IOException("Couldn't replace " + dest);
        if (!tmp.renameTo(dest)) throw new IOException("Couldn't save the update to " + dest);
        return dest;
    }

    // ------------------------------------------------------------------ install

    /**
     * Unpacks the update and starts the script that swaps it in once this launcher has quit. The caller then
     * exits the launcher (System.exit), and the new one opens by itself.
     */
    static void installAndRestart(Paths paths, File zip) throws IOException {
        File root = installTarget();
        if (root == null) throw new IOException("This copy of Sun Client wasn't installed from a release, so it can't update itself.");
        File stage = new File(paths.cache, "update/stage");
        Runtimes.deleteTree(stage);
        stage.mkdirs();
        long pid = pid();
        System.err.println("Update: installing " + zip.getName() + " into " + root + " once process " + pid + " quits");
        if (Platform.isWindows()) {
            Runtimes.unzip(zip, stage);
            File src = new File(stage, "Sun Client");
            if (!new File(src, "Sun Client.exe").isFile() || !new File(src, "app/sun-client-launcher.jar").isFile())
                throw new IOException("The update doesn't contain Sun Client.exe; it wasn't installed.");
            File script = new File(paths.cache, "update/install.cmd");
            File log = new File(paths.cache, "update/install.log");
            String s = "@echo off\r\n"
                    + "chcp 65001 >nul\r\n"
                    + "set \"SRC=" + src.getAbsolutePath() + "\"\r\n"
                    + "set \"DST=" + root.getAbsolutePath() + "\"\r\n"
                    + "set \"STAGE=" + stage.getAbsolutePath() + "\"\r\n"
                    + ":wait\r\n"
                    // CSV quotes the PID, so only that exact process matches (Wine's tasklist ignores /FI)
                    + "tasklist /NH /FO CSV /FI \"PID eq " + pid + "\" 2>nul | find \"\"\"" + pid + "\"\"\" >nul && (ping -n 2 127.0.0.1 >nul & goto wait)\r\n"
                    + "echo launcher " + pid + " has quit\r\n"
                    // a moment more for Windows to release the exe and jvm.dll
                    + "ping -n 2 127.0.0.1 >nul\r\n"
                    + "robocopy \"%SRC%\" \"%DST%\" /MIR /XF unins*.* /R:30 /W:1 /NP /NFL /NDL /NJH /NJS\r\n"
                    + "if %ERRORLEVEL% LSS 8 goto copied\r\n"
                    // robocopy missing or limited (Wine): plain copy, retried while files are still locked
                    + "set TRIES=0\r\n"
                    + ":xcopy\r\n"
                    + "xcopy \"%SRC%\" \"%DST%\\\" /E /I /Y /Q /R /H\r\n"
                    + "if %ERRORLEVEL% EQU 0 goto copied\r\n"
                    + "set /a TRIES+=1\r\n"
                    + "if %TRIES% GEQ 30 goto done\r\n"
                    + "ping -n 2 127.0.0.1 >nul\r\n"
                    + "goto xcopy\r\n"
                    + ":copied\r\n"
                    + "echo updated\r\n"
                    + "rmdir /s /q \"%STAGE%\"\r\n"
                    + ":done\r\n"
                    + "start \"\" \"%DST%\\Sun Client.exe\"\r\n";
            write(script, s);
            new ProcessBuilder("cmd.exe", "/d", "/c", script.getAbsolutePath())
                    .redirectErrorStream(true).redirectOutput(log).start();
            return;
        }
        if (Platform.isMac()) {
            run("/usr/bin/ditto", "-x", "-k", zip.getAbsolutePath(), stage.getAbsolutePath());
            File app = new File(stage, "Sun Client.app");
            if (!new File(app, "Contents/MacOS").isDirectory()) throw new IOException("The update doesn't contain Sun Client.app; it wasn't installed.");
            File script = new File(paths.cache, "update/install.sh");
            File log = new File(paths.cache, "update/install.log");
            String s = "#!/bin/sh\n"
                    + "NEW=" + sh(app.getAbsolutePath()) + "\nDST=" + sh(root.getAbsolutePath()) + "\nSTAGE=" + sh(stage.getAbsolutePath()) + "\n"
                    + "while kill -0 " + pid + " 2>/dev/null; do sleep 0.3; done\n"
                    + "echo \"launcher " + pid + " has quit, installing into $DST\"\n"
                    + "if [ -e \"$DST\" ]; then\n"
                    + "  rm -rf \"$DST.old\"\n"
                    + "  if mv \"$DST\" \"$DST.old\"; then\n"
                    + "    if mv \"$NEW\" \"$DST\"; then rm -rf \"$DST.old\"; echo updated; else mv \"$DST.old\" \"$DST\"; echo \"couldn't move the new app in\"; fi\n"
                    + "  else echo \"couldn't move the old app aside\"; fi\n"
                    + "else\n"                                  // first install into Applications (was opened from Downloads)
                    + "  mkdir -p \"$(dirname \"$DST\")\" && mv \"$NEW\" \"$DST\" && echo installed\n"
                    + "fi\n"
                    + "xattr -dr com.apple.quarantine \"$DST\" 2>/dev/null\n"
                    + "rm -rf \"$STAGE\"\n"
                    + "open \"$DST\"\n";
            write(script, s);
            new ProcessBuilder("/usr/bin/nohup", "/bin/sh", script.getAbsolutePath())
                    .redirectErrorStream(true).redirectOutput(log).start();
            return;
        }
        throw new IOException("Updates aren't supported on this system.");
    }

    // ------------------------------------------------------------------ helpers

    private static long pid() {
        try {   // Java 9+ (the bundled runtime is 21); reflection keeps the launcher Java 8 compatible
            Class<?> ph = Class.forName("java.lang.ProcessHandle");
            Object cur = ph.getMethod("current").invoke(null);
            return (Long) ph.getMethod("pid").invoke(cur);
        } catch (Throwable t) {
            String n = java.lang.management.ManagementFactory.getRuntimeMXBean().getName();
            return Long.parseLong(n.substring(0, n.indexOf('@')));
        }
    }

    static String read(String url) throws IOException {
        InputStream in = openStream(url);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Http.copy(in, out);
            return new String(out.toByteArray(), UTF8);
        } finally {
            in.close();
        }
    }

    static InputStream openStream(String url) throws IOException {
        if (url.startsWith("file:")) return new BufferedInputStream(new java.net.URL(url).openStream());   // tests
        return Http.open(url);
    }

    static String sha256(File f) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            InputStream in = new FileInputStream(f);
            try {
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) > 0; ) md.update(buf, 0, n);
            } finally {
                in.close();
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    private static void write(File f, String s) throws IOException {
        f.getParentFile().mkdirs();
        OutputStream out = new FileOutputStream(f);
        try { out.write(s.getBytes(UTF8)); } finally { out.close(); }
    }

    private static void run(String... cmd) throws IOException {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String out = Modrinth.readAll(p.getInputStream());
        try {
            if (p.waitFor() != 0) throw new IOException(cmd[0] + " failed: " + out.trim());
        } catch (InterruptedException e) {
            throw new IOException(e);
        }
    }

    private static String sh(String s) { return "'" + s.replace("'", "'\\''") + "'"; }
}
