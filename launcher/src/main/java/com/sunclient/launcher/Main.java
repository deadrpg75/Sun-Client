package com.sunclient.launcher;

import java.io.File;
import java.io.IOException;

/**
 * Sun Client launcher (Microsoft accounts that own Minecraft).
 *   java -jar sun-launcher.jar                       → window
 *   java -jar sun-launcher.jar --nogui --username Steve [--instance id] [--java /path/to/java] [--memory 3072]
 *   java -jar sun-launcher.jar --preview dir        → renders every page to PNG (2x) and exits
 *   java -jar sun-launcher.jar --write-icon out.png → writes the 1024px app icon (used by :launcher:app)
 *   java -jar sun-launcher.jar --write-ico out.ico  → the Windows icon (used by packaging/windows/build.sh)
 */
public final class Main {
    public static void main(String[] args) throws Exception {
        Startup.mark("main");
        Preload.start("network", () -> { AnyAddress.install(); return null; });     // reads the certificates
        // Must be set before AWT starts: dark native chrome, crisp text, app name in the menu bar.
        System.setProperty("apple.awt.application.name", "Sun Client");
        System.setProperty("apple.awt.application.appearance", "NSAppearanceNameDarkAqua");
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        // Metal Java2D pipeline on macOS (Java 17+): measured ~20x fewer late animation frames than OpenGL
        if (System.getProperty("os.name", "").startsWith("Mac") && System.getProperty("sun.java2d.metal") == null
                && !System.getProperty("java.specification.version", "1.8").startsWith("1.")) System.setProperty("sun.java2d.metal", "true");
        for (String a : args) if (a.equals("--preview") || a.equals("--write-icon") || a.equals("--write-ico")) System.setProperty("java.awt.headless", "true");
        if (args.length == 2 && args[0].equals("--write-ico")) {   // Windows icon (packaging/windows), 16-256 px
            writeIco(new File(args[1]));
            return;
        }
        if (args.length == 1 && args[0].equals("--hardware")) {   // prints what HardwareProfile detects and picks
            Paths hp = new Paths();
            HardwareProfile h = HardwareProfile.get(hp);
            System.out.println(h.summary());
            System.out.println("profile " + h.id + " | video " + h.videoOptions() + " | OptiFine " + h.optifineOptions()
                    + " | heap " + h.legacyHeapMb() + " MB | GC " + h.legacyGcFlags());
            return;
        }
        if (args.length == 2 && args[0].equals("--write-icon")) { // used when packaging the .app
            javax.imageio.ImageIO.write(LauncherWindow.renderIcon(1024), "png", new File(args[1]));
            return;
        }
        Paths paths = new Paths();
        paths.create();
        final Settings settings = new Settings(paths).load();
        final Paths hwPaths = paths;
        boolean window = true;
        String opens = null;
        for (int i = 0; i + 1 < args.length; i++) if (args[i].equals("--open")) opens = args[i + 1];
        final String wanted = opens;
        for (String a : args) if (a.equals("--nogui") || a.equals("--preview") || a.equals("--install") || a.equals("--no-launch")) window = false;
        if (window) {
            Preload.start("already open", () -> SingleInstance.handOff(hwPaths, wanted));
            Preload.window(settings);
        } else {
            Preload.take("network");
            Anim.hiResTimer();
        }
        Thread hw = new Thread(new Runnable() { public void run() { HardwareProfile.get(hwPaths); } }, "Hardware detection");
        hw.setDaemon(true);
        hw.start();

        boolean gui = true;
        String open = null;
        String[] newInstance = null;
        File previewDir = null;
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (a.equals("--nogui")) gui = false;
            else if (a.equals("--username") && i + 1 < args.length) { settings.username = args[++i];
                String problem = settings.accounts.useOffline(settings.username, settings);
                if (problem != null) System.err.println(problem); }
            else if (a.equals("--java") && i + 1 < args.length) settings.javaPath = args[++i];
            else if (a.equals("--memory") && i + 1 < args.length) settings.memoryMb = Integer.parseInt(args[++i]);
            else if (a.equals("--instance") && i + 1 < args.length) {
                if (settings.savedInstance == null) settings.savedInstance = settings.selectedInstance;
                settings.selectedInstance = args[++i];
            }
            else if (a.equals("--world") && i + 1 < args.length) settings.openWorld = args[++i];      // a world folder to open
            else if (a.equals("--open") && i + 1 < args.length) open = args[++i];                     // a desktop icon (Shortcuts)
            else if (a.equals("--rosetta")) settings.nativeArm64 = false;
            else if (a.equals("--native")) settings.nativeArm64 = true;
            else if (a.equals("--preview") && i + 1 < args.length) previewDir = new File(args[++i]);
            else if (a.equals("--new-instance") && i + 3 < args.length) {      // --new-instance <version> <preset|Empty> <name>
                newInstance = new String[]{args[++i], args[++i], args[++i]};
            }
        }
        if (window) {                                            // looking for a Java 8 starts programs: not before the window
            Thread java = new Thread(new Runnable() { public void run() { findJava(settings); } }, "Finding Java");
            java.setDaemon(true);
            java.start();
        } else findJava(settings);

        Startup.mark("settings");
        Instances instances = new Instances(paths);
        Startup.mark("instances");
        for (int i = 0; i < args.length; i++) if (args[i].equals("--install") && i + 1 < args.length) {   // --install slug,slug [--instance id]
            Instance target = instances.get(settings.selectedInstance);
            for (String slug : args[i + 1].split(",")) {
                try { Modrinth.install(Modrinth.project(slug.trim()), target, line -> System.out.println(line)); }
                catch (Exception e) { System.out.println("Couldn't install " + slug + ": " + e.getMessage()); }
            }
            System.exit(0);
        }
        if (newInstance != null) {
            GameVersion v = GameVersion.of(newInstance[0]).byDefault();
            SolarPresets.Preset p = SolarPresets.byName(v.id, newInstance[1]);
            Instance in = "Empty".equals(newInstance[1]) ? instances.create(newInstance[2], v)
                    : instances.fromTemplate(v, p == null || "Max FPS".equals(p.name) ? null : p, newInstance[2]);
            if ("Empty".equals(newInstance[1]) && v.modern()) { in.preset = "Empty"; in.setupPending = true; in.save(); }
            System.out.println("Created instance " + in.id + " (" + v.id + ", " + newInstance[1] + ")");
            if (gui) { settings.selectedInstance = in.id; settings.gameVersion = v.id; }
            else { settings.selectedInstance = in.id; }
            for (String a : args) if (a.equals("--no-launch")) {
                if (in.setupPending) Instances.setup(paths, in, line -> System.out.println(line));
                System.exit(0);
            }
        }
        if (previewDir != null) {
            LauncherWindow.renderPreview(paths, settings, instances, previewDir);
            System.exit(0);
        }
        if (gui) {
            Boolean already = Preload.take("already open");
            if (already != null ? already : SingleInstance.handOff(paths, open)) {                 // already open (maybe hidden while you play): show that one
                System.out.println("Sun Client is already running; showing its window.");
                System.exit(0);
            }
            Startup.mark("single instance");
            LauncherWindow.open(paths, settings, instances, open);
            return;
        }
        System.exit(runCli(paths, settings, instances));
    }

    private static final Object FINDING = new Object();
    private static boolean looked;

    /** Makes sure settings.javaPath is a Java 8 that exists, or empty. Waits while another thread is still looking. */
    static void findJava(Settings settings) {
        synchronized (FINDING) {
            if (looked || Platform.runnable(settings.javaPath)) return;
            looked = true;
            String found = Platform.findJava8();
            settings.javaPath = found != null ? found : "";
        }
    }

    private static int runCli(Paths paths, Settings settings, Instances instances) {
        Instance instance = instances.get(settings.selectedInstance);
        Installer.Log log = new Installer.Log() {
            public void line(String s) { System.out.println(s); }
        };
        try {
            String problem = validate(settings, instance);
            if (problem != null) { log.line(problem); return 1; }
            settings.save();
            if (instance.setupPending) Instances.setup(paths, instance, log);
            int code = GameLauncher.launch(paths, settings, instance, log, null);
            instances.pickUp();
            for (Restart r; (r = Restart.take(paths)) != null && instances.get(r.instance) != null; instances.pickUp()) {     // "Restart" in the game
                instance = instances.get(r.instance);
                if (instance.setupPending) Instances.setup(paths, instance, log);
                settings.joinServer = r.server;
                settings.openWorld = r.world;
                code = GameLauncher.launch(paths, settings, instance, log, null);
            }
            return code;
        } catch (Exception e) {
            log.line("Error: " + e.getMessage());
            e.printStackTrace();
            return 1;
        }
    }

    static String validate(Settings s) { return validate(s, null); }

    static String validate(Settings s, Instance in) {
        if (!GameLauncher.VALID_NAME.matcher(s.username).matches())
            return "Username must be 3-16 characters: letters, numbers and _";
        if (in != null && in.modern()) return null;          // modern versions find or download their own Java
        findJava(s);
        if (!Platform.isMac()) return null;                  // Windows / Linux: downloads Temurin 8 when none fits
        if (s.javaPath == null || s.javaPath.isEmpty() || !new File(s.javaPath).canExecute())
            return null;   // no Java 8 installed: GameLauncher downloads one
        return null;
    }

    /** A Windows .ico with PNG-compressed 16-256 px images (Vista and later read PNG entries). */
    private static void writeIco(File out) throws IOException { writeIco(out, LauncherWindow.renderIcon(1024)); }

    /** {@code big} at n x n; halving first keeps small sizes crisp. */
    static java.awt.image.BufferedImage scaled(java.awt.image.BufferedImage big, int n) {
        java.awt.image.BufferedImage img = big;
        int cur = big.getWidth();
        while (cur / 2 >= n) {
            cur /= 2;
            java.awt.image.BufferedImage half = new java.awt.image.BufferedImage(cur, cur, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g = half.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(img, 0, 0, cur, cur, null);
            g.dispose();
            img = half;
        }
        if (cur == n) return img;
        java.awt.image.BufferedImage fit = new java.awt.image.BufferedImage(n, n, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = fit.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(img, 0, 0, n, n, null);
        g.dispose();
        return fit;
    }

    static void writeIco(File out, java.awt.image.BufferedImage big) throws IOException {
        int[] sizes = {16, 20, 24, 32, 40, 48, 64, 128, 256};
        java.util.List<byte[]> pngs = new java.util.ArrayList<byte[]>();
        for (int n : sizes) {
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(scaled(big, n), "png", buf);
            pngs.add(buf.toByteArray());
        }
        java.io.DataOutputStream o = new java.io.DataOutputStream(new java.io.FileOutputStream(out));
        try {
            o.write(le16(0)); o.write(le16(1)); o.write(le16(sizes.length));
            int offset = 6 + 16 * sizes.length;
            for (int i = 0; i < sizes.length; i++) {
                int n = sizes[i];
                o.write(n >= 256 ? 0 : n); o.write(n >= 256 ? 0 : n); o.write(0); o.write(0);
                o.write(le16(1)); o.write(le16(32));
                o.write(le32(pngs.get(i).length)); o.write(le32(offset));
                offset += pngs.get(i).length;
            }
            for (byte[] b : pngs) o.write(b);
        } finally {
            o.close();
        }
    }

    private static byte[] le16(int v) { return new byte[]{(byte) v, (byte) (v >> 8)}; }

    private static byte[] le32(int v) { return new byte[]{(byte) v, (byte) (v >> 8), (byte) (v >> 16), (byte) (v >> 24)}; }
}
