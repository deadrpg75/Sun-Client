package com.vortexclient.launcher;

import java.io.File;

/**
 * Vortex launcher (offline accounts only).
 *   java -jar vortex-launcher.jar                       → window
 *   java -jar vortex-launcher.jar --nogui --username Steve [--instance id] [--java /path/to/java] [--memory 3072]
 *   java -jar vortex-launcher.jar --preview dir        → renders every page to PNG (2x) and exits
 *   java -jar vortex-launcher.jar --write-icon out.png → writes the 1024px app icon (used by :launcher:app)
 */
public final class Main {
    public static void main(String[] args) throws Exception {
        // Must be set before AWT starts: dark native chrome, crisp text, app name in the menu bar.
        System.setProperty("apple.awt.application.name", "Sun Client");
        System.setProperty("apple.awt.application.appearance", "NSAppearanceNameDarkAqua");
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        // Metal Java2D pipeline on macOS (Java 17+): measured ~20x fewer late animation frames than OpenGL
        if (System.getProperty("os.name", "").startsWith("Mac") && System.getProperty("sun.java2d.metal") == null
                && !System.getProperty("java.specification.version", "1.8").startsWith("1.")) System.setProperty("sun.java2d.metal", "true");
        for (String a : args) if (a.equals("--preview") || a.equals("--write-icon")) System.setProperty("java.awt.headless", "true");
        if (args.length == 2 && args[0].equals("--write-icon")) { // used when packaging the .app
            javax.imageio.ImageIO.write(LauncherWindow.renderIcon(1024), "png", new File(args[1]));
            return;
        }
        Paths paths = new Paths();
        paths.create();
        Settings settings = new Settings(paths).load();

        boolean gui = true;
        String[] newInstance = null;
        File previewDir = null;
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (a.equals("--nogui")) gui = false;
            else if (a.equals("--username") && i + 1 < args.length) settings.username = args[++i];
            else if (a.equals("--java") && i + 1 < args.length) settings.javaPath = args[++i];
            else if (a.equals("--memory") && i + 1 < args.length) settings.memoryMb = Integer.parseInt(args[++i]);
            else if (a.equals("--instance") && i + 1 < args.length) settings.selectedInstance = args[++i];
            else if (a.equals("--rosetta")) settings.nativeArm64 = false;
            else if (a.equals("--native")) settings.nativeArm64 = true;
            else if (a.equals("--preview") && i + 1 < args.length) previewDir = new File(args[++i]);
            else if (a.equals("--new-instance") && i + 3 < args.length) {      // --new-instance <version> <preset|Empty> <name>
                newInstance = new String[]{args[++i], args[++i], args[++i]};
            }
        }
        if (settings.javaPath == null || settings.javaPath.isEmpty() || !new File(settings.javaPath).canExecute()) {
            String found = Platform.findJava8();
            settings.javaPath = found != null ? found : "";
        }

        Instances instances = new Instances(paths);
        for (int i = 0; i < args.length; i++) if (args[i].equals("--install") && i + 1 < args.length) {   // --install slug,slug [--instance id]
            Instance target = instances.get(settings.selectedInstance);
            for (String slug : args[i + 1].split(",")) {
                try { Modrinth.install(Modrinth.project(slug.trim()), target, line -> System.out.println(line)); }
                catch (Exception e) { System.out.println("Couldn't install " + slug + ": " + e.getMessage()); }
            }
            System.exit(0);
        }
        if (newInstance != null) {
            GameVersion v = GameVersion.of(newInstance[0]);
            SolarPresets.Preset p = SolarPresets.byName(v.id, newInstance[1]);
            Instance in = "Empty".equals(newInstance[1]) ? instances.create(newInstance[2], v)
                    : instances.fromTemplate(v, p == null || "Max FPS".equals(p.name) ? null : p, newInstance[2]);
            if ("Empty".equals(newInstance[1]) && v.modern()) { in.preset = "Empty"; in.setupPending = true; in.save(); }
            System.out.println("Created instance " + in.id + " (" + v.id + ", " + newInstance[1] + ")");
            if (gui) { settings.selectedInstance = in.id; settings.gameVersion = v.id; }
            else { settings.selectedInstance = in.id; }
            for (String a : args) if (a.equals("--no-launch")) {
                if (in.setupPending) Instances.setup(in, line -> System.out.println(line));
                System.exit(0);
            }
        }
        if (previewDir != null) {
            LauncherWindow.renderPreview(paths, settings, instances, previewDir);
            System.exit(0);
        }
        if (gui) {
            LauncherWindow.open(paths, settings, instances);
            return;
        }
        System.exit(runCli(paths, settings, instances));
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
            if (instance.setupPending) Instances.setup(instance, log);
            return GameLauncher.launch(paths, settings, instance, log, null);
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
        if (s.javaPath == null || s.javaPath.isEmpty() || !new File(s.javaPath).canExecute())
            return "No Java 8 found. Install an arm64 Java 8 (e.g. Azul Zulu 8 for macOS ARM) or pass --java.";
        return null;
    }
}
