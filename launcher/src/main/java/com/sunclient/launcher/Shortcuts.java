package com.sunclient.launcher;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

/**
 * Icons outside the launcher. Desktop icons start Sun Client with {@code --open <target>}, which goes straight into an
 * instance, a singleplayer world or a server; on Windows Sun Client itself can also have a Start menu entry, so the
 * Windows key finds it. macOS gets a tiny .app on the desktop, Windows a .lnk.
 *
 * Targets: i:&lt;instance id&gt;, w:&lt;instance id&gt;|&lt;world folder&gt;, s:&lt;address&gt;|&lt;version&gt;|&lt;name&gt;, "" = just the launcher.
 */
final class Shortcuts {
    private Shortcuts() {}

    static final String BUNDLE = "com.sunclient.shortcut.";

    static String instance(Instance in) { return "i:" + in.id; }
    static String world(Instance in, File folder) { return "w:" + in.id + "|" + folder.getName(); }
    static String server(QuickPlay.Tile t) { return t.encode().replace("\"", ""); }

    /** What a shortcut starts, or false when it no longer exists. Sets what the next Play joins or opens. */
    static final class Target {
        Instance instance; String world; QuickPlay.Tile server;

        static Target of(String s, Instances all) {
            Target t = new Target();
            if (s == null || s.length() < 3 || s.charAt(1) != ':') return null;
            String[] f = s.substring(2).split("\\|", -1);
            if (s.charAt(0) == 's') {
                if (QuickPlay.address(f[0]) == null) return null;
                t.server = QuickPlay.Tile.server(f[0], GameVersion.of(f.length > 1 && !f[1].isEmpty() ? f[1] : GameVersion.LEGACY.id), f.length > 2 && !f[2].isEmpty() ? f[2] : QuickPlay.nameFor(f[0]));
                return t;
            }
            for (Instance in : all.all()) if (in.id.equals(f[0])) t.instance = in;       // Instances.get falls back to another one
            if (t.instance == null) return null;
            if (s.charAt(0) == 'w') {
                if (f.length < 2) return null;
                for (File w : t.instance.worlds()) if (w.getName().equals(f[1])) t.world = f[1];
                if (t.world == null) return null;
            }
            return t;
        }
    }

    // ------------------------------------------------------------------ the menu

    /** Everything that can have a desktop icon: instances, their worlds, servers. Opens above or below {@code r}. */
    static void menu(final LauncherWindow app, Component c, Rectangle r) {
        final JPopupMenu menu = Ui.popup();
        JPanel list = new JPanel();
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setOpaque(false);
        list.add(Ui.menuLabel("Put on the desktop"));
        int rows = 1;
        for (final Instance in : app.instances.all()) {
            list.add(row(menu, in.name, in.version, () -> add(app, instance(in), in.name, InstanceIcons.of(in, 384, null))));
            rows++;
        }
        int worlds = 0;
        for (final Instance in : app.instances.all()) for (final File w : in.worlds()) {
            if (worlds++ == 0) { list.add(Ui.menuLabel("Worlds")); rows++; }
            list.add(row(menu, w.getName(), in.name, () -> addWorld(app, in, w)));
            rows++;
        }
        List<QuickPlay.Tile> servers = QuickPlay.servers(app.settings, Stats.get(app.paths));
        if (!servers.isEmpty()) { list.add(Ui.menuLabel("Servers")); rows++; }
        for (final QuickPlay.Tile t : servers) { list.add(row(menu, t.name, t.ref, () -> addServer(app, t))); rows++; }
        list.add(Ui.menuLabel("Launcher"));
        list.add(row(menu, "Sun Client", "Opens the launcher", () -> add(app, "", "Sun Client", null)));
        rows += 2;
        JScrollPane sp = Ui.scroll(list);
        sp.setAlignmentX(0f);
        int w = Math.min(460, Math.max(300, list.getPreferredSize().width + 14)), h = Math.min(rows * 34, 34 * 12);
        sp.setPreferredSize(new Dimension(w, h));
        sp.setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
        menu.add(sp);
        menu.pack();
        Dimension d = menu.getPreferredSize();
        menu.setPopupSize(d.width, d.height);
        boolean up = r.y > c.getHeight() / 2;
        menu.show(c, Math.max(8, r.x + r.width - d.width), up ? r.y - d.height - 8 : r.y + r.height + 8);
    }

    private static Ui.MenuRow row(JPopupMenu menu, String text, String detail, Runnable go) {
        return new Ui.MenuRow(text, false, () -> { menu.setVisible(false); go.run(); }).extra(detail, null);
    }

    static void add(LauncherWindow app, Instance in) { add(app, instance(in), in.name, InstanceIcons.of(in, 384, null)); }

    static void addWorld(LauncherWindow app, Instance in, File world) {
        BufferedImage icon = null;
        try { File f = new File(world, "icon.png"); if (f.isFile()) icon = framed(ImageIO.read(f)); } catch (Exception ignored) {}
        add(app, world(in, world), world.getName(), icon != null ? icon : InstanceIcons.render("block:grass", 384));
    }

    static void addServer(LauncherWindow app, QuickPlay.Tile t) {
        BufferedImage icon = ServerStatus.icon(t.ref);
        add(app, server(t), t.name, icon != null ? framed(icon) : InstanceIcons.render("item:ender_pearl", 384));
    }

    /** Makes the icon in the background and says so in the status line. */
    private static void add(final LauncherWindow app, final String target, final String name, final BufferedImage icon) {
        if (appPath() == null) { app.setStatus("Desktop icons need the installed Sun Client, not the .jar.", Ui.RED); return; }
        app.setStatus("Adding " + name + " to the desktop…", Ui.MUTED);
        app.job(() -> desktop(app.paths, target, name, icon), e -> {
            if (e == null) app.setStatus(name + " is on your desktop. Double-click it to go straight in.", Ui.ACCENT);
            else app.setStatus("Couldn't add " + name + " to the desktop: " + e.getMessage(), Ui.RED);
        });
    }

    // ------------------------------------------------------------------ pictures

    /** A square picture (server icon, world screenshot) with round corners, crisp when it is enlarged. */
    private static BufferedImage framed(BufferedImage src) {
        if (src == null) return null;
        BufferedImage b = new BufferedImage(384, 384, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = Ui.smooth(b.getGraphics());
        g.fill(new RoundRectangle2D.Float(12, 12, 360, 360, 80, 80));
        g.setComposite(AlphaComposite.SrcIn);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, src.getWidth() <= 128 ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(src, 12, 12, 360, 360, null);
        g.dispose();
        return b;
    }

    /** The icon with a small sun in its corner, so it's clear what opens; without a picture, the app's own icon. */
    static BufferedImage badge(BufferedImage icon) {
        if (icon == null) return LauncherWindow.renderIcon(1024);
        BufferedImage b = new BufferedImage(1024, 1024, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = Ui.smooth(b.getGraphics());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(icon, 32, 24, 960, 960, null);
        g.drawImage(LauncherWindow.renderIcon(512), 640, 640, 380, 380, null);
        g.dispose();
        return b;
    }

    /** An .icns with the sizes Finder asks for (PNG inside, like iconutil writes). */
    private static void icns(BufferedImage big, File out) throws IOException {
        String[] types = {"ic11", "ic12", "ic07", "ic13", "ic08", "ic14", "ic09", "ic10"};
        int[] sizes = {32, 64, 128, 256, 256, 512, 512, 1024};
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(body);
        for (int i = 0; i < types.length; i++) {
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(Main.scaled(big, sizes[i]), "png", png);
            d.write(types[i].getBytes(StandardCharsets.US_ASCII));
            d.writeInt(png.size() + 8);
            d.write(png.toByteArray());
        }
        try (DataOutputStream o = new DataOutputStream(new FileOutputStream(out))) {
            o.write("icns".getBytes(StandardCharsets.US_ASCII));
            o.writeInt(body.size() + 8);
            o.write(body.toByteArray());
        }
    }

    // ------------------------------------------------------------------ files

    /** The installed Sun Client (.app or .exe); null when it runs from a plain jar. */
    static String appPath() {
        String test = System.getProperty("sun.shortcut.app");
        if (test != null) return test;
        if (Platform.isWindows()) return Updater.installRoot() == null ? null : System.getProperty("sun.launcher.exe");
        File root = Updater.installRoot();
        if (root == null) return null;
        return root.getPath().contains("/AppTranslocation/") ? "/Applications/Sun Client.app" : root.getPath();
    }

    /** Creates the desktop icon; a Sun Client icon for the same thing is replaced, anything else is left alone. */
    static File desktop(Paths paths, String target, String name, BufferedImage icon) throws IOException {
        String clean = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").trim().replaceAll("^\\.+", "");
        if (clean.isEmpty()) clean = "Minecraft";
        if (clean.length() > 60) clean = clean.substring(0, 60).trim();
        return Platform.isWindows() ? windows(paths, "Desktop", target, clean, icon) : mac(target, clean, icon);
    }

    private static File mac(String target, String name, BufferedImage icon) throws IOException {
        File dir = new File(System.getProperty("sun.shortcut.dir", new File(System.getProperty("user.home"), "Desktop").getPath()));
        String id = BUNDLE + Integer.toHexString(target.hashCode());
        File app = new File(dir, name + ".app");
        for (int n = 2; app.exists() && !ours(app, id); n++) app = new File(dir, name + " " + n + ".app");
        File contents = new File(app, "Contents"), macos = new File(contents, "MacOS"), res = new File(contents, "Resources");
        if (!macos.isDirectory() && !macos.mkdirs() || !res.isDirectory() && !res.mkdirs())
            throw new IOException("macOS didn't allow writing to the desktop (System Settings, Privacy & Security, Files and Folders)");
        icns(badge(icon), new File(res, "icon.icns"));
        String script = "#!/bin/sh\n# Made by Sun Client: opens it straight into " + name.replaceAll("[\\r\\n]", " ") + "\n"
                + "APP=" + quote(appPath()) + "\n"
                + "[ -d \"$APP\" ] || APP=\"/Applications/Sun Client.app\"\n"
                + (target.isEmpty() ? "exec /usr/bin/open \"$APP\"\n" : "exec /usr/bin/open -n \"$APP\" --args --open " + quote(target) + "\n");
        File run = new File(macos, "open");
        Files.write(run.toPath(), script.getBytes(StandardCharsets.UTF_8));
        if (!run.setExecutable(true, false)) throw new IOException("the icon couldn't be made startable");
        String plist = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<!DOCTYPE plist PUBLIC \"-//Apple//DTD PLIST 1.0//EN\" \"http://www.apple.com/DTDs/PropertyList-1.0.dtd\">\n"
                + "<plist version=\"1.0\"><dict>\n<key>CFBundleIdentifier</key><string>" + id + "</string>\n<key>CFBundleName</key><string>" + xml(name) + "</string>\n"
                + "<key>CFBundleExecutable</key><string>open</string>\n<key>CFBundleIconFile</key><string>icon</string>\n<key>CFBundlePackageType</key><string>APPL</string>\n"
                + "<key>CFBundleShortVersionString</key><string>1.0</string>\n<key>LSUIElement</key><true/>\n</dict></plist>\n";
        Files.write(new File(contents, "Info.plist").toPath(), plist.getBytes(StandardCharsets.UTF_8));
        app.setLastModified(System.currentTimeMillis());                 // Finder reads the icon again
        return app;
    }

    private static boolean ours(File app, String id) {
        try { return Installer.readFile(new File(app, "Contents/Info.plist")).contains("<string>" + id + "</string>"); }
        catch (Exception e) { return false; }
    }

    private static String quote(String s) { return "'" + s.replace("'", "'\\''") + "'"; }
    private static String xml(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

    // ------------------------------------------------------------------ Windows

    /**
     * Sun Client.exe makes the .lnk itself ("--link", launcher.c): no PowerShell, which schools and companies often
     * switch off. Values travel in environment variables, so names need no quoting.
     */
    private static void link(String exe, boolean add, String... env) throws IOException {
        ProcessBuilder b = new ProcessBuilder(exe, add ? "--link" : "--unlink").redirectErrorStream(true);
        b.environment().remove("JAVA_TOOL_OPTIONS");
        for (int i = 0; i < env.length; i += 2) b.environment().put(env[i], env[i + 1]);
        Process p = b.start();
        p.getOutputStream().close();
        try {
            if (!p.waitFor(20, java.util.concurrent.TimeUnit.SECONDS)) { p.destroy(); throw new IOException("Windows took too long"); }
        } catch (InterruptedException x) { throw new IOException(x); }
        if (p.exitValue() != 0) throw new IOException("Windows refused it (error 0x" + Integer.toHexString(p.exitValue()) + ")");
    }

    private static File windows(Paths paths, String where, String target, String name, BufferedImage icon) throws IOException {
        String exe = appPath(), pic = exe;
        if (icon != null) {
            File ico = new File(paths.base, "shortcuts/" + Integer.toHexString(target.hashCode()) + ".ico");
            ico.getParentFile().mkdirs();
            Main.writeIco(ico, badge(icon));
            pic = ico.getPath();
        }
        link(exe, true, "SUN_WHERE", where, "SUN_NAME", name, "SUN_ARGS", target.isEmpty() ? "" : "--open \"" + target + "\"", "SUN_ICON", pic);
        return null;
    }

    /** Whether the user's Start menu has a Sun Client entry (ours or the installer's). */
    static boolean inStartMenu() {
        String appdata = System.getenv("APPDATA");
        return appdata != null && new File(appdata, "Microsoft\\Windows\\Start Menu\\Programs\\Sun Client.lnk").isFile();
    }

    /** Windows: adds Sun Client to the Start menu (so the Windows key finds it) or takes it out again. */
    static void startMenu(Paths paths, boolean on) throws IOException {
        if (on) windows(paths, "Programs", "", "Sun Client", null); else link(appPath(), false, "SUN_WHERE", "Programs", "SUN_NAME", "Sun Client", "SUN_ARGS", "", "SUN_ICON", "");
    }
}
