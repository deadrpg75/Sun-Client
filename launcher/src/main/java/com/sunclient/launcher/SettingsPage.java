package com.sunclient.launcher;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.io.File;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Launcher-wide settings: account, Java, memory, behaviour, background. */
final class SettingsPage extends JPanel {
    private static final int[] MEMORY = {2048, 3072, 4096, 6144, 8192};
    private static final String[] MEMORY_LABELS = {"2 GB", "3 GB", "4 GB", "6 GB", "8 GB"};

    private final LauncherWindow app;
    private final Ui.Field java;
    private final JLabel javaInfo = Ui.label(" ", Ui.REGULAR, 12.5f, Ui.MUTED);
    private Ui.Button[] themeChips, iconChips;
    private final java.util.Map<String, JComponent> anchors = new java.util.HashMap<String, JComponent>();
    private Ui.ScrollCol col;

    SettingsPage(final LauncherWindow app) {
        super(new BorderLayout());
        this.app = app;
        setOpaque(false);
        Ui.ScrollCol c = new Ui.ScrollCol(0, 40, 64, 56, 64);
        col = c;
        c.add(Ui.natural(Ui.eyebrow("Launcher", Icons.SLIDERS.size(14).tint(Ui.TEXT_2))));
        c.add(Ui.gap(12));
        c.add(Ui.displayLabel("Settings", Ui.LIGHT_W, 44f, Ui.TEXT));
        c.add(Ui.gap(6));
        c.add(Ui.label("Apply to every instance unless an instance overrides them.", Ui.REGULAR, 15f, Ui.MUTED));
        c.add(Ui.gap(20));

        // Theme: Auto (follows macOS) / always Sunrise / always Sunset, applied right away
        final String[] themes = {"Auto", "Sunrise", "Sunset"};
        final String[] names = {"Auto (system)", "Always Sunrise", "Always Sunset"};
        themeChips = new Ui.Button[themes.length];
        Ui.Row themeRow = new Ui.Row(6);
        for (int i = 0; i < themes.length; i++) {
            final String t = themes[i];
            themeChips[i] = new Ui.Button(names[i], null, t.equals(app.settings.theme) ? Ui.Button.ACCENT_KIND : Ui.Button.SECONDARY, 34, new Runnable() {
                public void run() {
                    app.settings.theme = t;
                    app.settings.save();
                    syncTheme();
                    app.applyTheme();
                    if (app.tour != null) app.tour.event("themeMode");
                }
            });
            themeRow.add(themeChips[i]);
        }
        JComponent themeR = row("Theme", "Sunrise is light and energetic, Sunset calm and dark. Auto follows " + (Platform.isMac() ? "your Mac's" : "your system's") + " light or dark mode, even while the launcher is open.", themeRow);
        anchors.put("theme", themeR);
        c.add(themeR);
        JComponent pillR = row("Sunrise / Sunset switch", "The rounded switch in the bottom-right corner. Hide it if you'd rather pick here.",
                switchToggle = new Ui.Toggle(app.settings.themeSwitch, new Consumer<Boolean>() {
                    public void accept(Boolean on) {
                        app.settings.themeSwitch = on; app.settings.save(); app.updatePill();
                        if (on && app.tour != null) app.tour.event("switch:on");
                    }
                }));
        anchors.put("switch", pillR);
        c.add(pillR);
        // App icon: the Dock / taskbar icon, Auto (system light or dark) / always Sunrise / always Sunset
        final String[] icons = {"Theme", "Auto", "Sunrise", "Sunset"};
        final String[] iconNames = {"Sunrise / Sunset", "System", "Always Sunrise", "Always Sunset"};
        iconChips = new Ui.Button[icons.length];
        Ui.Row iconRow = new Ui.Row(6);
        for (int i = 0; i < icons.length; i++) {
            final String t = icons[i];
            iconChips[i] = new Ui.Button(iconNames[i], null, t.equals(app.settings.appIcon) ? Ui.Button.ACCENT_KIND : Ui.Button.SECONDARY, 34, new Runnable() {
                public void run() {
                    app.settings.appIcon = t;
                    app.settings.save();
                    for (int k = 0; k < icons.length; k++) { iconChips[k].kind = icons[k].equals(t) ? Ui.Button.ACCENT_KIND : Ui.Button.SECONDARY; iconChips[k].repaint(); }
                    app.updateIcon();
                }
            });
            iconRow.add(iconChips[i]);
        }
        JComponent iconR = row("App icon", "The Sun Client icon in " + (Platform.isMac() ? "the Dock" : "the taskbar") + " while it's open. By default it follows the Sunrise / Sunset switch; System follows " + (Platform.isMac() ? "your Mac's" : "your system's") + " light or dark mode.", iconRow);
        anchors.put("icon", iconR);
        c.add(iconR);
        Ui.Row pano = new Ui.Row(8);
        pano.add(new Ui.Button("Add panorama…", Icons.PLUS.size(13), Ui.Button.SECONDARY, 34, () -> app.addPanorama()));
        pano.add(new Ui.Button("Open folder", Icons.FOLDER.size(13), Ui.Button.GHOST, 34, () -> app.openFolder(app.panoramaDir())));
        c.add(row("Screensaver panoramas", "Press F on Home for the screensaver: it pans across Cherry Grove, then your own panoramas (wide JPG or PNG), one after another.", pano));
        c.add(row("Keep display awake", "While the screensaver runs, stop the display from sleeping.", new Ui.Toggle("yes".equals(app.settings.caffeinate),
                on -> { app.settings.caffeinate = on ? "yes" : "no"; app.settings.save(); })));
        c.add(row("Guided tour", "Walk through the launcher again with your guide.", new Ui.Button("Take the tour", null, Ui.Button.SECONDARY, 34,
                new Runnable() { public void run() { if (app.tour != null) app.tour.start(); } })));

        JComponent userR = row("Account", Microsoft.configured() && !Microsoft.APPROVED
                ? "Your name in game. Microsoft sign-in is waiting for Mojang's approval; until then, play with an offline name."
                : Microsoft.configured()
                ? "Sign in with the Microsoft account you play Minecraft with. You can add several, and up to three offline accounts."
                : "Your name in game. Microsoft sign-in arrives in a later update.", accountPanel = new AccountPanel(app));
        anchors.put("username", userR);
        c.add(userR);

        final Ui.Field skinFrom = new Ui.Field(app.settings.skinName, "Same as username", Icons.USER);
        skinFrom.setPreferredSize(new Dimension(260, 36));
        skinFrom.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            void typed() {
                String n = skinFrom.getText().trim();
                if (n.isEmpty() || GameLauncher.VALID_NAME.matcher(n).matches()) { app.settings.skinName = n; app.settings.save(); }
            }
            public void insertUpdate(javax.swing.event.DocumentEvent e) { typed(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { typed(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { typed(); }
        });
        JComponent skinR = row("Skin from", "Type any Minecraft account to wear its skin in Sun Client instead of your own (only you see it).", skinFrom);
        c.add(skinR);

        final Ui.Field cfKey = new Ui.Field(app.settings.curseforgeKey, "Paste your CurseForge API key", null);
        cfKey.setPreferredSize(new Dimension(360, 36));
        cfKey.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            void typed() {
                app.settings.curseforgeKey = cfKey.getText().trim();
                app.settings.save();
            }
            public void insertUpdate(javax.swing.event.DocumentEvent e) { typed(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { typed(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { typed(); }
        });
        c.add(row("CurseForge API key", "Needed to browse CurseForge (free at console.curseforge.com). Modrinth works without one.", cfKey));

        java = new Ui.Field(app.settings.javaPath, Platform.isWindows() ? "C:\\Program Files\\…\\bin\\javaw.exe" : "/Library/Java/…/bin/java", null);
        java.setPreferredSize(new Dimension(360, 36));
        java.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { setJava(java.getText().trim()); } });
        java.addFocusListener(new FocusAdapter() { @Override public void focusLost(FocusEvent e) { setJava(java.getText().trim()); } });
        Ui.Col javaCol = new Ui.Col(8);
        javaCol.add(java);
        Ui.Row javaButtons = new Ui.Row(8);
        javaButtons.add(new Ui.Button("Auto-detect", null, Ui.Button.SECONDARY, 32, new Runnable() {
            public void run() {
                String found = Platform.findJava8();
                if (found == null) javaInfo.setText("No Java 8 installed: Sun Client downloads its own when you play 1.8.9.");
                else setJava(found);
            }
        }));
        javaButtons.add(new Ui.Button("Choose…", null, Ui.Button.GHOST, 32, new Runnable() { public void run() { chooseJava(); } }));
        javaCol.add(Ui.natural(javaButtons));
        javaCol.add(javaInfo);
        javaCol.setPreferredSize(new Dimension(360, javaCol.getPreferredSize().height));
        c.add(row("Java 8", Platform.isMac() ? "Forge 1.8.9 only runs on Java 8. Native arm64 needs the arm64 LWJGL natives." : "Forge 1.8.9 only runs on a 64-bit Java 8. Leave it empty and Sun Client uses its own.", javaCol));
        describeJava();

        int sel = 1;
        for (int i = 0; i < MEMORY.length; i++) if (MEMORY[i] == app.settings.memoryMb) sel = i;
        Ui.Select mem = new Ui.Select(null, MEMORY_LABELS, sel, new IntConsumer() {
            public void accept(int i) { app.settings.memoryMb = MEMORY[i]; app.settings.save(); }
        });
        mem.setPreferredSize(new Dimension(200, 36));
        JComponent memR = row("Memory", "Default RAM for instances. 3–4 GB is plenty for PvP; more only helps big modpacks.", mem);
        anchors.put("memory", memR);
        c.add(memR);

        // what HardwareProfile detected (GPU from the game's last start, else from the system) and the 1.8.9 defaults it picks
        final JLabel hwInfo = Ui.label("Detecting…", Ui.REGULAR, 12.5f, Ui.MUTED);
        hwInfo.setPreferredSize(new Dimension(360, hwInfo.getPreferredSize().height * 3));
        c.add(row("This computer", "New 1.8.9 instances start with defaults for it: render distance, VBOs, OptiFine Render Regions, heap.", hwInfo));
        Thread hwThread = new Thread(new Runnable() {
            public void run() {
                final HardwareProfile hw = HardwareProfile.get(app.paths);
                javax.swing.SwingUtilities.invokeLater(new Runnable() {
                    public void run() {
                        hwInfo.setText("<html>" + hw.label + "<br>" + html(hw.cpu) + " · " + hw.threads + " threads · " + (hw.ramMb / 1024) + " GB"
                                + (hw.gpu.isEmpty() ? "" : "<br>" + html(hw.gpu)) + "</html>");
                    }
                });
            }
        }, "Hardware detection");
        hwThread.setDaemon(true);
        hwThread.start();

        if (Platform.isAppleSilicon()) {
            String arm = Platform.findJava8Arm64();
            c.add(row("Native Apple Silicon", arm != null
                    ? "Runs the game natively instead of through Rosetta (much faster). Uses " + arm.replace("/Contents/Home/bin/java", "").replaceAll(".*/", "") + "."
                    : "Needs an Apple Silicon (arm64) Java 8, e.g. Azul Zulu 8 for macOS ARM. Until then the game uses Rosetta.",
                    new Ui.Toggle(app.settings.nativeArm64, new Consumer<Boolean>() {
                        public void accept(Boolean on) { app.settings.nativeArm64 = on; app.settings.save(); }
                    })));
        }

        c.add(row("Sync settings between instances", "Video, OptiFine and Solar settings (HUD, mods, presets) stay the same in every instance. Off: each instance keeps its own.",
                new Ui.Toggle(app.settings.syncSettings, new Consumer<Boolean>() {
                    public void accept(Boolean on) { app.settings.syncSettings = on; app.settings.save(); }
                })));

        c.add(row("Separate settings for each account", "Each account you sign in with keeps its own settings, key binds, Solar setup, mod configs, worlds and servers, on this computer only. A new account starts with a copy of the settings.",
                new Ui.Toggle(app.settings.perAccount, new Consumer<Boolean>() {
                    public void accept(Boolean on) { app.settings.perAccount = on; app.settings.save(); }
                })));

        if (Platform.isWindows()) c.add(row("Use the dedicated graphics card", "Laptops with two GPUs run Java on the slower built-in one unless told otherwise. On: Sun Client sets Windows' graphics preference for the game to High performance (unless you picked one yourself in Windows Settings → Display → Graphics).",
                new Ui.Toggle(app.settings.dedicatedGpu, on -> { app.settings.dedicatedGpu = on; app.settings.save(); })));
        if (Platform.isWindows()) {
            startMenu = new Ui.Toggle(!app.settings.startMenu.isEmpty(), on -> app.setStartMenu(on));
            c.add(row("Show in the Start menu", "Press the Windows key, type \"Sun Client\" and open it from there.", startMenu));
        }
        final Ui.Button[] desk = new Ui.Button[1];
        desk[0] = new Ui.Button("Add an icon…", Icons.PLUS.size(13), Ui.Button.SECONDARY, 34, () -> Shortcuts.menu(app, desk[0], new Rectangle(0, 0, desk[0].getWidth(), desk[0].getHeight())));
        c.add(row("Desktop icons", "One double-click straight into an instance, a world or a server.", desk[0]));
        c.add(row("Bring over from other launchers", "Copies your resource packs, server list and worlds from other launchers on this computer, sorted by Minecraft version. Nothing changes there.",
                new Ui.Button("Look for them", null, Ui.Button.SECONDARY, 34, () -> Migrate.open(app))));
        c.add(row("Keep mods up to date", "Before Play, mods move to the newest version made for their Minecraft version. Versions you picked yourself and modpacks stay.",
                new Ui.Toggle(app.settings.updateMods, on -> { app.settings.updateMods = on; app.settings.save(); })));
        c.add(row("Minimise while playing", "The launcher waits in the " + (Platform.isMac() ? "Dock" : "taskbar") + " while the game runs. Closing it always quits it completely; the game goes on.",
                new Ui.Toggle(app.settings.hideWhilePlaying, on -> { app.settings.hideWhilePlaying = on; app.settings.save(); })));

        Ui.Row bg = new Ui.Row(8);
        bg.add(new Ui.Button("Choose image…", Icons.IMAGE.size(15), Ui.Button.SECONDARY, 34, new Runnable() {
            public void run() {
                FileDialog fd = new FileDialog(app.frame, "Background image", FileDialog.LOAD);
                fd.setVisible(true);
                if (fd.getFile() == null) return;
                app.settings.backgroundImage = new File(fd.getDirectory(), fd.getFile()).getAbsolutePath();
                app.settings.save();
                app.reloadArtwork();
            }
        }));
        bg.add(new Ui.Button("Reset", null, Ui.Button.GHOST, 34, new Runnable() {
            public void run() {
                app.settings.backgroundImage = "";
                app.settings.save();
                app.reloadArtwork();
            }
        }));
        c.add(row("Background", "Any screenshot works. A high-resolution one looks best.", bg));

        final JLabel updState = Ui.label("Version " + LauncherWindow.VERSION, Ui.REGULAR, 12.5f, Ui.MUTED);
        Ui.Row upd = new Ui.Row(8);
        upd.add(new Ui.Button("Check for updates", null, Ui.Button.SECONDARY, 34, new Runnable() {
            public void run() { app.checkForUpdates(true, t -> updState.setText(t)); }
        }));
        upd.add(updState);
        c.add(row("Updates", "Sun Client looks for a newer version on start and asks before installing it. Your instances, worlds and settings stay.", upd));
        c.add(row("Include pre-releases", "Also offer test builds published before a full release.", new Ui.Toggle(app.settings.betaUpdates,
                on -> { app.settings.betaUpdates = on; app.settings.skippedUpdate = ""; app.settings.save(); })));

        c.add(row("Data folder", app.paths.base.getAbsolutePath(), new Ui.Button("Open", Icons.FOLDER.size(15), Ui.Button.SECONDARY, 34,
                new Runnable() { public void run() { app.openFolder(app.paths.base); } })));

        c.add(Ui.gap(26));
        c.add(Ui.label("Sun Client " + LauncherWindow.VERSION + "  ·  Minecraft " + Installer.MC_VERSION + " Forge "
                + Installer.FORGE_VERSION.split("-")[1] + "  ·  Minecraft " + GameVersion.MODERN.id + " Fabric (Java " + GameVersion.MODERN.java
                + ", found or downloaded automatically)  ·  Inter and Sora typefaces (SIL OFL)", Ui.REGULAR, 12.5f, Ui.FAINT));
        add(Ui.scroll(c), BorderLayout.CENTER);
    }

    /** Highlights the chip of the current theme setting. */
    private Ui.Toggle switchToggle;

    /** The corner switch was shown or hidden from elsewhere (the tour breaks it). */
    private Ui.Toggle startMenu;

    /** The Start menu switch follows what really happened. */
    void rebuildStartMenu() {
        if (startMenu == null) return;
        startMenu.on = !app.settings.startMenu.isEmpty();
        startMenu.repaint();
    }

    void syncSwitch() {
        if (switchToggle == null) return;
        switchToggle.on = app.settings.themeSwitch;
        switchToggle.repaint();
    }

    void syncTheme() {
        String[] themes = {"Auto", "Sunrise", "Sunset"};
        for (int k = 0; k < themes.length; k++) { themeChips[k].kind = themes[k].equals(app.settings.theme) ? Ui.Button.ACCENT_KIND : Ui.Button.SECONDARY; themeChips[k].repaint(); }
    }

    /** A settings row by name (for the tour); scrolls it into view. */
    JComponent anchor(String id) {
        JComponent r = anchors.get(id);
        if (r != null && r.isShowing()) r.scrollRectToVisible(new Rectangle(0, -40, r.getWidth(), r.getHeight() + 80));
        return r;
    }

    /** Label + description on the left, a control on the right, hairline below. */
    static JComponent row(String title, String description, JComponent control) {
        JPanel row = new JPanel(new BorderLayout(32, 0)) {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(Ui.BORDER);
                g.fillRect(0, getHeight() - 1, getWidth(), 1);
            }
        };
        row.setOpaque(false);
        row.setBorder(new EmptyBorder(20, 0, 20, 0));
        Ui.Col left = new Ui.Col(4);
        left.add(Ui.label(title, Ui.SEMIBOLD, 14.5f, Ui.TEXT));
        left.add(new Ui.Para(description, Ui.font(Ui.REGULAR, 13f), Ui.MUTED, 2, 320));
        row.add(left, BorderLayout.CENTER);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.setOpaque(false);
        right.add(control);
        row.add(right, BorderLayout.EAST);
        return row;
    }

    private void setJava(String path) {
        if (path.equals(app.settings.javaPath) && !javaInfo.getText().trim().isEmpty()) return;
        java.setText(path);
        app.settings.javaPath = path;
        app.settings.save();
        describeJava();
    }

    private void chooseJava() {
        FileDialog fd = new FileDialog(app.frame, Platform.isWindows() ? "Choose …\\bin\\javaw.exe" : "Choose …/Contents/Home/bin/java", FileDialog.LOAD);
        fd.setDirectory(Platform.isWindows() ? (System.getenv("ProgramFiles") != null ? System.getenv("ProgramFiles") : "C:\\Program Files") : "/Library/Java/JavaVirtualMachines");
        fd.setVisible(true);
        if (fd.getFile() != null) setJava(new File(fd.getDirectory(), fd.getFile()).getAbsolutePath());
    }

    private void describeJava() {
        final String path = app.settings.javaPath;
        if (!Platform.runnable(path)) {
            javaInfo.setText("Sun Client's own Java 8 (downloaded on the first 1.8.9 launch).");
            javaInfo.setForeground(Ui.MUTED);
            return;
        }
        javaInfo.setText("Checking…");
        javaInfo.setForeground(Ui.MUTED);
        new Thread(new Runnable() {
            public void run() {
                String text;
                Color color;
                try {
                    Platform.JavaInfo info = Platform.inspect(path);
                    text = "Java " + info.version + "  ·  " + (!Platform.isMac() ? info.arch : info.isArm64() ? "Apple Silicon (native)" : info.arch + " (Rosetta)");
                    if (!info.isJava8()) { text += "  ·  needs Java 8"; color = Ui.RED; }
                    else color = Ui.ACCENT;
                } catch (Exception e) {
                    text = "Could not run this Java: " + e.getMessage();
                    color = Ui.RED;
                }
                final String t = text;
                final Color col = color;
                SwingUtilities.invokeLater(new Runnable() { public void run() { javaInfo.setText(t); javaInfo.setForeground(col); } });
            }
        }, "java-check").start();
    }

    private static String html(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
    private AccountPanel accountPanel;

    void accountsChanged() { if (accountPanel != null) accountPanel.changed(); }

}
