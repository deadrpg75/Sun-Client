package com.sunclient.launcher;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The launcher window: a sidebar (navigation + instances), a slim top bar with the Play button,
 * and the Home / Browse / Instance / Settings / Console pages.
 */
final class LauncherWindow {
    static final String VERSION = "0.1.7";
    static final int SIDEBAR_W = 248, TOPBAR_H = 52;

    final Paths paths;
    /** SunNet: Sun Client account, status, friends and parties (null-safe: works signed out or unconfigured). */
    com.sunclient.net.SunNet net;
    FriendsPage friendsPage;
    final Settings settings;
    final Instances instances;
    JFrame frame;

    final JPanel root;
    final SidebarPanel sidebar;
    final InstancesPage instancesPage;
    /** Focus mode: 0 = everything shown, 1 = only PLAY (F toggles). */
    Anim.Value focus;
    long focusAt;
    ThemePill pill;
    Tour tour;
    NewInstanceDialog dialog;
    private final Topbar topbar;
    private final CardLayout cards = new CardLayout();
    private final JPanel pages = new JPanel(cards);
    final HomePage home;
    final BrowsePage browse;
    final InstancePage instancePage;
    private SettingsPage settingsPage;
    private final JPanel settingsSlot = new JPanel(new BorderLayout());

    /** The Settings page, made right after the window is up (or when something needs it sooner). */
    SettingsPage settingsPage() {
        if (settingsPage == null) {
            settingsPage = new SettingsPage(this);
            settingsSlot.add(settingsPage, BorderLayout.CENTER);
            settingsSlot.revalidate();
        }
        return settingsPage;
    }
    final ConsolePage consolePage;
    String page = "home";

    volatile boolean launching, running;
    private String status = "Ready";
    private Color statusColor = Ui.MUTED;
    final List<String[]> activity = new ArrayList<String[]>(); // {time, text}
    BufferedImage backdrop;
    private volatile List<BufferedImage> covers = new ArrayList<BufferedImage>();

    final ExecutorService jobs = Executors.newFixedThreadPool(3, new ThreadFactory() {
        public Thread newThread(Runnable r) { Thread t = new Thread(r, "sun-job"); t.setDaemon(true); return t; }
    });

    final Installer.Log log = new Installer.Log() {
        public void line(final String s) {
            SwingUtilities.invokeLater(new Runnable() {
                public void run() { onLog(s); }
            });
        }
    };

    /** {@code target} = what a desktop icon wants to start (Shortcuts), null to just open. */
    static void open(final Paths paths, final Settings settings, final Instances instances, final String target) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() { Startup.mark("UI thread"); LauncherWindow w = new LauncherWindow(paths, settings, instances); Startup.mark("window made"); w.showFrame(); Startup.mark("window shown"); if (target != null) w.openTarget(target); }
        });
    }

    LauncherWindow(Paths paths, Settings settings, Instances instances) {
        this.paths = paths;
        this.settings = settings;
        this.instances = instances;
        String theme = Preload.take("theme");
        Ui.applyTheme(theme != null ? theme : Ui.resolveTheme(settings.theme));
        Ui.Images.cacheDir = paths.cache;
        InstanceIcons.clientJar = paths.clientJar();
        Skins.dir = new File(paths.cache, "skins");
        ServerStatus.iconDir = new File(paths.cache, "servers");
        loadArtwork();
        final boolean sunny = "Sunrise".equals(wantedIcon());
        Preload.start("icon", () -> iconSizes(renderIcon(512, sunny)));
        Startup.mark("theme, artwork");

        root = new Sky();
        loadCovers();
        focus = new Anim.Value(0, root);
        sidebar = new SidebarPanel(this);
        instancesPage = new InstancesPage(this);
        topbar = new Topbar();
        home = new HomePage(this);
        browse = new BrowsePage(this);
        instancePage = new InstancePage(this);
        settingsSlot.setOpaque(false);
        consolePage = new ConsolePage(this);
        net = com.sunclient.net.SunNet.get(paths.base);
        net.setNotifier(new com.sunclient.net.SunNet.Notifier() {
            public void notify(String title, String body) { notifyMac(title, body); }

            // While you play, the game shows invites in a corner; the launcher only posts a macOS notification when
            // the game isn't running or you're away from its window (shown as Idle).
            public void invite(com.sunclient.net.SunNet.Invite i) {
                if (running && !net.gameIdle()) return;
                String who = i.fromName.isEmpty() ? "Someone" : i.fromName;
                if (MacNotify.available()) MacNotify.post("invite|" + i.party + "|" + i.from, "Party invite", who + " invited you to their party", true);
                else notifyMac("Party invite", who + " invited you to their party");
            }
        });
        MacNotify.handler = (id, action) -> notificationAction(id, action);
        new Thread(MacNotify::available, "notifications").start();     // registers the Accept / Reject / Snooze actions
        friendsPage = new FriendsPage(this);
        Startup.mark("pages");
        net.addListener(() -> SwingUtilities.invokeLater(() -> { if (sidebar != null) sidebar.repaint(); }));

        pages.setOpaque(false);
        pages.add(home, "home");
        pages.add(inset(instancesPage), "instances");
        pages.add(inset(browse), "browse");
        pages.add(inset(instancePage), "instance");
        pages.add(inset(settingsSlot), "settings");
        pages.add(inset(consolePage), "console");
        pages.add(inset(friendsPage), "friends");

        // the sidebar floats over the content (Home's scene runs under it), so focus mode only repaints, never re-lays out
        JPanel main = new Backdrop();
        main.add(pages, BorderLayout.CENTER);
        root.setLayout(new LayoutManager() {
            public void addLayoutComponent(String n, Component c) {}
            public void removeLayoutComponent(Component c) {}
            public Dimension preferredLayoutSize(Container p) { return new Dimension(1320, 840); }
            public Dimension minimumLayoutSize(Container p) { return new Dimension(800, 500); }
            public void layoutContainer(Container p) {
                sidebar.setBounds(0, 0, SidebarPanel.W, p.getHeight());
                p.getComponent(1).setBounds(0, 0, p.getWidth(), p.getHeight());
            }
        });
        root.add(sidebar);                   // index 0 paints on top
        root.add(main);

        if (instances.get(settings.selectedInstance) != null) settings.selectedInstance = selected().id;
        settings.savedInstance = null;      // the window is the user's own choice from here on
        matchVersion();
        GameVersion.loadReleases();
        refresh();
        show("home");
        log.line("Sun Client " + VERSION + " — data folder: " + paths.base);
    }

    private Rectangle windowedBounds;

    /** Windows / Linux full screen: the window becomes borderless and covers the whole screen; F11 again restores it. */
    void toggleFullScreen() {
        if (Platform.isMac() || frame == null) return;
        GraphicsDevice dev = frame.getGraphicsConfiguration().getDevice();
        boolean on = windowedBounds == null;
        if (on) windowedBounds = frame.getBounds();
        else dev.setFullScreenWindow(null);
        frame.dispose();                                   // decoration can only change while the window isn't shown
        frame.setUndecorated(on);
        if (on) {
            frame.setBounds(dev.getDefaultConfiguration().getBounds());
            frame.setVisible(true);
            // real full screen: the window owns the display, so the taskbar and title bar are gone
            if (dev.isFullScreenSupported()) dev.setFullScreenWindow(frame);
            else { frame.setAlwaysOnTop(true); frame.setExtendedState(Frame.MAXIMIZED_BOTH); }
        } else {
            frame.setAlwaysOnTop(false);
            frame.setExtendedState(Frame.NORMAL);
            frame.setBounds(windowedBounds);
            windowedBounds = null;
            frame.setVisible(true);
        }
        frame.toFront();
        frame.requestFocus();
        setStatus(on ? "Full screen. Press F11 or Esc to leave." : "Left full screen.", Ui.MUTED);
    }

    private void showFrame() {
        frame = new JFrame("Sun Client");
        JRootPane rp = frame.getRootPane();
        rp.putClientProperty("apple.awt.fullWindowContent", Boolean.TRUE);
        rp.putClientProperty("apple.awt.transparentTitleBar", Boolean.TRUE);
        rp.putClientProperty("apple.awt.windowTitleVisible", Boolean.FALSE);
        rp.putClientProperty("apple.awt.fullscreenable", Boolean.TRUE);      // the green button / ⌃⌘F make it full screen
        // closing always quits, also while you play: Sun Client never stays behind without a window. The game goes on by
        // itself, and the next start does what's left (GameSession).
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) {
                Process test = GameLauncher.game;
                if (running && test != null && (settings.modSweep || settings.findFps)) {      // a test run: end it and put your settings back first
                    closing = true;
                    setStatus("Ending the test…", Ui.MUTED);
                    test.destroy();
                } else System.exit(0);
            }
        });
        SingleInstance.listen(paths, t -> SwingUtilities.invokeLater(() -> { reopen(); if (t != null) openTarget(t); }));
        onDockReopen(() -> SwingUtilities.invokeLater(this::reopen));
        com.sunclient.net.NoLeftovers.patienceMs = 10_000;
        com.sunclient.net.NoLeftovers.guard();
        GameSession.finish(paths, settings, instances, log);
        if (SettingsReset.run(paths, settings, instances)) log.line("Settings are back to neutral defaults; the old ones are in " + SettingsReset.backup(paths));
        frame.getContentPane().setBackground(Ui.BG);
        frame.setContentPane(root);
        frame.setMinimumSize(new Dimension(1080, 680));
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setSize(Math.min(1320, screen.width - 80), Math.min(840, screen.height - 60));
        frame.setLocationRelativeTo(null);
        updateIcon();
        // the Sunrise | Sunset switch, bottom right on every page
        pill = new ThemePill(t -> {
            settings.theme = t;
            settings.save();
            settingsPage().syncTheme();
            switchTheme(t);
            if (tour != null) tour.event("theme");
        });
        pill.fade = () -> 1 - focus.get();
        final JLayeredPane lp = frame.getLayeredPane();
        lp.add(pill, Integer.valueOf(JLayeredPane.PALETTE_LAYER));
        Runnable place = () -> {
            pill.setLocation(lp.getWidth() - ThemePill.W - 22, lp.getHeight() - ThemePill.H - 20);
            pill.setVisible(settings.themeSwitch);
            if (tour != null) tour.relayout();
        };
        frame.addComponentListener(new ComponentAdapter() { @Override public void componentResized(ComponentEvent e) { place.run(); } });
        placePill = place;
        // F: focus mode (not while typing), Esc: leave it
        JRootPane keys = frame.getRootPane();
        keys.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_F, 0), "sun-focus");
        keys.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "sun-unfocus");
        keys.getActionMap().put("sun-focus", new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                if (KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() instanceof javax.swing.text.JTextComponent) return;
                toggleFocus();
            }
        });
        // F11: full screen on Windows / Linux (macOS uses the green button or the system shortcut)
        keys.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_F11, 0), "sun-fullscreen");
        keys.getActionMap().put("sun-fullscreen", new AbstractAction() {
            public void actionPerformed(ActionEvent e) { toggleFullScreen(); }
        });
        keys.getActionMap().put("sun-unfocus", new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                if (windowedBounds != null) { toggleFullScreen(); return; }
                if (focus.target() > 0.5f) toggleFocus();
            }
        });
        // Auto theme: follow macOS light / dark while the launcher is open
        Thread watch = new Thread(() -> {
            while (true) {
                try { Thread.sleep(2500); } catch (InterruptedException ex) { return; }
                boolean autoTheme = "Auto".equals(settings.theme), autoIcon = "Auto".equals(settings.appIcon);
                if (!autoTheme && !autoIcon) continue;
                final String want = Ui.resolveTheme("Auto");
                SwingUtilities.invokeLater(() -> {
                    if ("Auto".equals(settings.theme) && !want.equals(Ui.theme)) switchTheme(want);
                    if ("Auto".equals(settings.appIcon)) updateIcon(want);
                });
            }
        }, "sun-theme-watch");
        watch.setDaemon(true);
        watch.start();
        if (Boolean.getBoolean("sun.hidden")) {                 // picture tests: never over what you are doing
            frame.setAutoRequestFocus(false);
            frame.setFocusableWindowState(false);
            frame.setLocation(20000, 100);
        }
        Startup.mark("before show");
        frame.setVisible(true);
        place.run();
        Progress.changed = () -> SwingUtilities.invokeLater(() -> { home.repaint(); instancePage.refreshPlay(); });
        finishDefaultSetup();
        InstanceIcons.fetchTextures(paths, () -> { if (frame != null) frame.repaint(); });
        tour = new Tour(this);
        javax.swing.Timer rest = new javax.swing.Timer(400, e -> {
            MacMenu.install(new Runnable() { public void run() { checkFromMenu(); } });
            settingsPage();                                         // ready before you go there
        });
        rest.setRepeats(false);
        rest.start();
        String shots = System.getProperty("sun.shots");
        if (shots != null) { Shots.run(this, new File(shots)); return; }
        if (Boolean.getBoolean("sun.perf")) { Shots.perf(this); return; }
        final String autoPlay = System.getProperty("sun.play");          // test hook: play this instance id now
        if (autoPlay != null && instances.get(autoPlay) != null) {
            select(instances.get(autoPlay));
            new javax.swing.Timer(1000, e -> { ((javax.swing.Timer) e.getSource()).stop(); play(); }).start();
        }
        if (settings.playAfterUpdate) {                                 // Play was pressed during the update: go on
            settings.playAfterUpdate = false;
            final String after = settings.openAfterUpdate;
            settings.openAfterUpdate = "";
            settings.save();
            new javax.swing.Timer(700, e -> { ((javax.swing.Timer) e.getSource()).stop(); if (after.isEmpty()) play(); else openTarget(after); }).start();
        }
        if (!Boolean.getBoolean("sun.update.off")) new javax.swing.Timer(updatesRequired() || dryRun() ? 600 : 4000, e -> { ((javax.swing.Timer) e.getSource()).stop(); checkForUpdates(false, null); }).start();
        if (Platform.isWindows() && Shortcuts.appPath() != null) startMenu();
        if (SettingsReset.untold(paths)) new javax.swing.Timer(1200, e -> { ((javax.swing.Timer) e.getSource()).stop(); tellReset(); }).start();
        else if (settings.tourDone && !settings.keysAsked) new javax.swing.Timer(1500, e -> { ((javax.swing.Timer) e.getSource()).stop(); askKeys(); }).start();
        final boolean tourNext = !settings.tourDone;
        if (!settings.migrateAsked && !SettingsReset.untold(paths) && (tourNext || settings.keysAsked) && autoPlay == null)
            new javax.swing.Timer(900, e -> { ((javax.swing.Timer) e.getSource()).stop(); Migrate.offer(this, tourNext ? () -> tour.start() : null); }).start();
        else if (tourNext) new javax.swing.Timer(900, e -> { ((javax.swing.Timer) e.getSource()).stop(); tour.start(); }).start();
    }

    /** Windows: the Start menu entry follows the .exe when its folder moves; people without one are asked once. */
    private void startMenu() {
        final String exe = Shortcuts.appPath();
        if (Shortcuts.inStartMenu() && settings.startMenu.isEmpty()) { settings.startMenu = exe; settings.startMenuAsked = true; settings.save(); return; }
        if (!settings.startMenu.isEmpty()) {
            if (!settings.startMenu.equals(exe)) setStartMenu(true);
            return;
        }
        if (settings.startMenuAsked) return;
        final javax.swing.Timer ask = new javax.swing.Timer(3000, null);
        ask.addActionListener(e -> {
            if (!settings.tourDone || launching || running || updating || updateText != null || !frame.isActive() || QuickPlayDialog.showing > 0 || dialog != null) return;   // later
            ask.stop();
            settings.startMenuAsked = true;
            settings.save();
            if (Dialogs.choose(frame, "Add Sun Client to the Start menu?", "Then you can press the Windows key, type \"Sun Client\" and open it from there. You can change this in Settings.",
                    "Add it", "Not now") == 0) setStartMenu(true);
        });
        ask.start();
    }

    void setStartMenu(final boolean on) {
        job(() -> Shortcuts.startMenu(paths, on), e -> {
            if (e != null) { setStatus("Couldn't change the Start menu: " + e.getMessage(), Ui.RED); settingsPage().rebuildStartMenu(); return; }
            settings.startMenu = on ? Shortcuts.appPath() : "";
            settings.startMenuAsked = true;
            settings.save();
            settingsPage().rebuildStartMenu();
            setStatus(on ? "Sun Client is in the Start menu: press the Windows key and type its name." : "Sun Client is no longer in the Start menu.", Ui.ACCENT);
        });
    }

    /** A desktop icon was opened: straight into its instance, world or server. */
    void openTarget(String s) {
        Shortcuts.Target t = Shortcuts.Target.of(s, instances);
        if (t == null) { setStatus("What that desktop icon opens no longer exists.", Ui.RED); return; }
        if (gameOpen()) { setStatus("Close the game that's open first, then use the icon again.", Ui.RED); return; }
        openedTarget = s;
        if (t.server != null) { quickPlay(t.server); return; }
        if (!t.instance.id.equals(settings.selectedInstance)) {
            if (!t.instance.version.equals(version().id)) selectVersion(GameVersion.of(t.instance.version));
            select(t.instance);
        }
        pendingWorld = t.world;
        play();
    }

    private String openedTarget;

    /** Once, after the settings were reset: say so, and offer the old ones. */
    private void tellReset() {
        if (running || launching || updating) return;               // next start then
        int pick = Dialogs.choose(frame, "Fresh settings",
                "Early versions of Sun Client came with someone else's personal settings. With 0.1.0 everyone starts clean: video, controls and "
                + "mod options are back to neutral defaults.\n\nYour account, worlds, mods, packs, skin and friends are as they were. "
                + "If you liked your old settings, bring them back now.",
                "Keep the fresh ones", "Bring mine back");
        if (pick < 0) return;
        if (pick == 1) {
            try { SettingsReset.undo(paths); setStatus("Your old settings are back.", Ui.ACCENT); }
            catch (java.io.IOException ex) { setStatus("Couldn't bring the old settings back: " + ex.getMessage(), Ui.RED); return; }
        } else SettingsReset.told(paths);
    }

    /** Once: keys that came with an early version instead of being chosen here. */
    private void askKeys() {
        if (running || launching || updating) return;               // next start then
        java.util.List<File> files = KeyReset.affected(paths, instances);
        if (!files.isEmpty()) {
            int pick = Dialogs.choose(frame, "Did you pick these 1.8.9 keys?",
                    "Earlier versions of Sun Client came with someone else's controls: hotbar slots 5 to 9 on F, G, Z, X and Mouse 4, "
                    + "drop on 5 and perspective on R.\n\nIf you didn't choose them, reset your 1.8.9 keys to Minecraft's defaults. A copy of your old settings is kept.",
                    "Reset to defaults", "Keep my keys");
            if (pick < 0) return;                                    // closed: ask again next time
            if (pick == 0) {
                try { KeyReset.reset(files); setStatus("1.8.9 keys are back to Minecraft's defaults.", Ui.ACCENT); }
                catch (java.io.IOException ex) { setStatus("Couldn't reset the keys: " + ex.getMessage(), Ui.RED); return; }
            }
        }
        settings.keysAsked = true;
        settings.save();
    }

    private volatile boolean updating;
    /** A newer release that must be installed before Play works (installed builds only), or null. */
    private Updater.Release required;
    /** True once an update check finished (or failed, e.g. offline: then Play isn't held back). */
    private boolean updateChecked, playAfterCheck;

    /**
     * Updates are mandatory in installed builds (the .app or Sun Client.exe): Play waits for the update check and
     * won't start the game while a newer release is out. Plain {@code java -jar} development runs aren't held back.
     */
    /** macOS: this copy runs from Downloads (or another read-only place), so the update goes into Applications. */
    private static boolean movesToApplications() {
        java.io.File root = Updater.installRoot(), target = Updater.installTarget();
        return Platform.isMac() && root != null && target != null && !root.equals(target);
    }

    static boolean updatesRequired() { return !Boolean.getBoolean("sun.update.off") && Updater.installRoot() != null; }

    /**
     * Looks for a newer launcher on GitHub. manual = from Settings (always asks, reports "up to date"); otherwise a
     * quiet check on start that skips the version the user said to skip. status gets short texts for Settings.
     */
    /** Sun Client menu → Check for Updates…: says how it went when there is nothing to install. */
    void checkFromMenu() {
        if (updating) { setStatus("Already checking for updates…", Ui.GOLD); return; }
        checkForUpdates(true, t -> {
            if (t.startsWith("You're on the latest") || t.startsWith("Couldn't"))
                javax.swing.SwingUtilities.invokeLater(() -> Dialogs.confirm(frame, t.startsWith("Couldn't") ? "Couldn't check for updates" : "No update", t, "OK"));
        });
    }

    void checkForUpdates(final boolean manual, final java.util.function.Consumer<String> status) {
        if (updating) return;
        updating = true;
        final Updater.Release[] found = new Updater.Release[1];
        if (status != null) status.accept("Checking…");
        job(new Job() {
            public void run() throws Exception { found[0] = Updater.check(settings.betaUpdates); }
        }, err -> {
            updating = false;
            updateChecked = true;
            boolean wantedPlay = playAfterCheck;
            playAfterCheck = false;
            if (err != null) {
                if (status != null) status.accept("Couldn't check for updates: " + err.getMessage());
                log.line("Update check failed: " + err);
                if (wantedPlay) play();          // offline: don't hold the game back
                return;
            }
            Updater.Release r = found[0];
            if (r == null) {
                if (status != null) status.accept("You're on the latest version (" + VERSION + ").");
                if (wantedPlay) play();
                return;
            }
            if (status != null) status.accept("Sun Client " + r.version + " is available.");
            if ((Updater.canInstall() || dryRun()) && !gameOpen()) {   // installed builds update themselves, no questions
                autoUpdate(r, wantedPlay, status);
                return;
            }
            if (updatesRequired()) required = r;
            else if (!manual && r.version.equals(settings.skippedUpdate)) return;
            offerUpdate(r, status);
        });
    }

    private void offerUpdate(final Updater.Release r, final java.util.function.Consumer<String> status) {
        boolean inPlace = Updater.canInstall();
        boolean mandatory = required != null;
        String notes = r.notes == null ? "" : r.notes.replace("**", "").replace("`", "").replace("\r", "").trim();
        int cut = notes.indexOf("\n**Install**") >= 0 ? notes.indexOf("\n**Install**") : notes.indexOf("\nInstall");
        if (cut > 0) notes = notes.substring(0, cut).trim();          // the install steps are for new downloads
        if (notes.length() > 420) notes = notes.substring(0, 420).trim() + "…";
        String msg = "You have " + VERSION + ". " + (r.prerelease ? "This is a pre-release. " : "")
                + (mandatory ? "Update to keep playing: the game won't start on an old version. " : "")
                + (inPlace ? "Sun Client downloads it (" + (r.size > 0 ? (r.size >> 20) + " MB" : "about 110 MB")
                        + "), restarts and keeps your instances, worlds and settings."
                        + (movesToApplications() ? " It's installed in " + Updater.installTarget().getParent() + ", so open Sun Client from there from now on." : "")
                        : "This copy can't update itself, so the release page opens to download it.")
                + (notes.isEmpty() ? "" : "\n\n" + notes);
        int pick = Boolean.getBoolean("sun.update.yes") ? 0 : Dialogs.choose(frame, "Sun Client " + r.version + " is available", msg,
                inPlace ? "Update now" : "Open release page", mandatory ? "Later" : "Skip this version");
        if (!mandatory && pick == 1) { settings.skippedUpdate = r.version; settings.save(); return; }
        if (pick != 0) {
            if (mandatory) setStatus("Update to Sun Client " + r.version + " to play.", Ui.GOLD);
            return;
        }
        if (!inPlace) { openUrl(r.page); return; }
        if (gameOpen()) {
            JOptionPane.showMessageDialog(frame, "Minecraft is running from this launcher. Quit the game, then update from Settings → Updates.", "Close the game first", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        updating = true;
        setStatus("Downloading Sun Client " + r.version + "…", Ui.MUTED);
        job(new Job() {
            public void run() throws Exception {
                File zip = Updater.download(paths, r, (done, total) -> SwingUtilities.invokeLater(() -> {
                    String t = "Downloading Sun Client " + r.version + "… " + (total > 0 ? (done * 100 / total) + "%" : (done >> 20) + " MB");
                    setStatus(t, Ui.MUTED);
                    if (status != null) status.accept(t);
                }));
                log.line("Update " + r.version + " downloaded and verified (SHA-256 " + r.sha256 + ")");
                Updater.installAndRestart(paths, zip);
            }
        }, err -> {
            updating = false;
            if (err != null) {
                setStatus("Update failed: " + err.getMessage(), Ui.RED);
                if (status != null) status.accept("Update failed: " + err.getMessage());
                log.line("Update failed: " + err);
                return;
            }
            setStatus("Restarting into Sun Client " + r.version + "…", Ui.MUTED);
            settings.save();
            System.exit(0);
        });
    }

    /** "UPDATING 42%" while the launcher downloads an update (Play shows it and waits), else null. */
    volatile String updateText;
    /** 0..1 while downloading, -1 when unknown. */
    volatile float updateFrac = -1;
    private boolean playAfterUpdate;

    /**
     * Downloads the update right away with its progress on PLAY, then installs it and restarts the launcher. Play
     * can't start the game meanwhile; if it was pressed, the new launcher starts the game by itself
     * (Settings.playAfterUpdate).
     */
    private void autoUpdate(final Updater.Release r, boolean wantedPlay, final java.util.function.Consumer<String> status) {
        updating = true;
        playAfterUpdate = wantedPlay;
        updateText = "UPDATING";
        updateFrac = 0;
        refreshPlayButtons();
        setStatus("Updating to Sun Client " + r.version + "…", Ui.MUTED);
        log.line("Updating to Sun Client " + r.version + "…");
        final File[] zip = new File[1];
        job(new Job() {
            public void run() throws Exception {
                zip[0] = Updater.download(paths, r, (done, total) -> SwingUtilities.invokeLater(() -> {
                    updateFrac = total > 0 ? Math.min(1f, done / (float) total) : -1;
                    updateText = updateFrac >= 0 ? "UPDATING " + Math.round(updateFrac * 100) + "%" : "UPDATING";
                    String t = "Updating to Sun Client " + r.version + "… " + (total > 0 ? Math.round(updateFrac * 100) + "% · " + (done >> 20) + " of " + Math.max(1, total >> 20) + " MB" : (done >> 20) + " MB");
                    setStatus(t, Ui.MUTED);
                    if (status != null) status.accept(t);
                    refreshPlayButtons();
                    home.repaint();
                }));
                log.line("Update " + r.version + " downloaded and verified (SHA-256 " + r.sha256 + ")");
                if (!dryRun()) Updater.installAndRestart(paths, zip[0]);
            }
        }, err -> {
            updating = false;
            if (err != null) {
                updateText = null;
                updateFrac = -1;
                refreshPlayButtons();
                home.repaint();
                required = updatesRequired() ? r : null;          // Play offers it again
                setStatus("Update failed: " + err.getMessage(), Ui.RED);
                if (status != null) status.accept("Update failed: " + err.getMessage());
                log.line("Update failed: " + err);
                return;
            }
            if (dryRun()) {
                log.line("Dry run: Sun Client " + r.version + " would be installed now" + (playAfterUpdate ? ", then the game starts." : "."));
                updateText = "RESTARTING";
                updateFrac = 1;
                refreshPlayButtons();
                home.repaint();
                return;
            }
            updateText = "RESTARTING";
            refreshPlayButtons();
            setStatus("Restarting into Sun Client " + r.version + "…", Ui.MUTED);
            settings.playAfterUpdate = playAfterUpdate;
            settings.openAfterUpdate = playAfterUpdate && openedTarget != null ? openedTarget : "";
            settings.save();
            System.exit(0);
        });
    }

    /** Test runs (-Dsun.update.dryrun=true): no installed build needed, downloads but doesn't install. */
    private static boolean dryRun() { return Boolean.getBoolean("sun.update.dryrun"); }

    /** Installs the mods of the default "Max FPS" instance (first start), in the background. */
    void finishDefaultSetup() {
        for (final Instance in : instances.all()) if (in.setupPending && settingUp.add(in.id)) finishSetup(in, 0);
    }

    /** Instances being set up or waiting for another try. */
    private final java.util.Set<String> settingUp = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    /** Downloads what the instance needs; after a failure (usually the connection) it tries again by itself, less and less often. */
    private void finishSetup(final Instance in, final int tries) {
        setStatus(in.game().vanilla() ? "Downloading Minecraft " + in.version + " for " + in.name + "…"
                : "Setting up " + in.name + "…", Ui.MUTED);
        job(() -> Instances.setup(paths, in, log), e -> {
            if (e == null) {
                settingUp.remove(in.id);
                setStatus(in.name + " is ready", Ui.ACCENT);
            } else {
                int wait = Math.min(300, 15 << Math.min(tries, 5));
                log.line("Setting up " + in.name + " failed: " + e + ". Trying again in " + wait + " s.");
                System.err.println("Setting up " + in.id + " failed (try " + (tries + 1) + ")");
                e.printStackTrace();
                setStatus("Couldn't finish " + in.name + " (" + e.getMessage() + "). Trying again soon.", Ui.RED);
                javax.swing.Timer again = new javax.swing.Timer(wait * 1000, x -> {
                    if (in.setupPending && in.dir.isDirectory()) finishSetup(in, tries + 1); else settingUp.remove(in.id);
                });
                again.setRepeats(false);
                again.start();
            }
            refresh();
        });
    }

    /** "Update mods now" on an instance's Settings tab. */
    void updateMods(final Instance in) {
        if (gameOpen()) { setStatus("Close the game first.", Ui.RED); return; }
        launching = true;                                      // no Play while files are being swapped
        refreshPlayButtons();
        setStatus("Checking " + in.name + "'s mods…", Ui.MUTED);
        ModUpdates.status = m -> SwingUtilities.invokeLater(() -> setStatus(m, Ui.MUTED));
        final int[] n = {0};
        job(() -> n[0] = ModUpdates.update(in, log, true), e -> {
            launching = false;
            if (e != null) setStatus(e.getMessage(), Ui.RED);
            else setStatus(!in.packProjectId.isEmpty() ? in.name + " is a modpack, so its mods keep the versions its author picked."
                    : n[0] == 0 ? in.name + "'s mods are up to date." : "Updated " + n[0] + (n[0] == 1 ? " mod in " : " mods in ") + in.name + ".", Ui.ACCENT);
            refresh();
            refreshPlayButtons();
        });
    }

    /** "Move to another version": a new instance on that version with the same mods, each in its file for it. */
    void moveMods(final Instance from, final String versionId) {
        GameVersion g = GameVersion.of(versionId);
        final GameVersion v = g.plain() && GameVersion.fabricSupported(versionId) ? GameVersion.fabricOf(versionId) : g;
        if (v.vanilla()) { setStatus("Minecraft " + versionId + " has no mod loader here.", Ui.RED); return; }
        if (!Dialogs.confirm(frame, "Take " + from.name + "'s mods to " + versionId + "?", "Sun Client makes a new instance on Minecraft " + versionId
                + " and downloads the right version of every mod. " + from.name + " stays as it is. Worlds aren't copied.", "Make it")) return;
        String name = from.name.contains(from.version) ? from.name.replace(from.version, versionId) : from.name + " " + versionId;
        final Instance to = instances.create(name, v);
        settingUp.add(to.id);
        if (from.modern() && to.modern()) SettingsSync.carry(from, to);
        refresh();
        setStatus("Setting up " + to.name + "…", Ui.MUTED);
        ModUpdates.status = m -> SwingUtilities.invokeLater(() -> setStatus(m, Ui.MUTED));
        final ModUpdates.Moved[] r = {null};
        job(() -> { Instances.setup(paths, to, log); r[0] = ModUpdates.move(from, to, log); }, e -> {
            settingUp.remove(to.id);
            refresh();
            if (e != null) { setStatus("Couldn't finish " + to.name + ": " + e.getMessage(), Ui.RED); return; }
            setStatus(to.name + " is ready.", Ui.ACCENT);
            java.util.List<String> gone = r[0].missing;
            String list = String.join(", ", gone.subList(0, Math.min(12, gone.size()))) + (gone.size() > 12 ? " and " + (gone.size() - 12) + " more" : "");
            Dialogs.choose(frame, to.name + " is ready", r[0].installed + " mods installed for Minecraft " + versionId + "."
                    + (gone.isEmpty() ? "" : "\n\nNo version for " + versionId + " yet: " + list + "."), "Done", null);
        });
    }

    /** True where the window content runs under a transparent title bar (macOS, Java 12+). */
    static boolean unifiedTitleBar() {
        if (!Platform.isMac()) return false;
        String v = System.getProperty("java.specification.version", "1.8");
        try { return !v.startsWith("1.") && Integer.parseInt(v.split("\\.")[0]) >= 12; } catch (Exception e) { return false; }
    }

    /** The app icon written to the .app bundle by {@code --write-icon}: the Sunset one. */
    static BufferedImage renderIcon(int size) { return renderIcon(size, false); }

    /**
     * The app icon. Sunset: a dusk sky, navy to coral, the sun half set on a glowing horizon. Sunrise: a pale
     * morning sky, warm peach at the horizon, a golden sun half risen over calm blue water. Fixed colours, whatever
     * the theme.
     */
    static BufferedImage renderIcon(int size, boolean sunrise) {
        BufferedImage icon = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = Ui.smooth(icon.getGraphics());
        g.scale(size / 512.0, size / 512.0);
        Shape tile = Ui.rr(50, 50, 412, 412, 92);
        g.setPaint(sunrise
                ? new LinearGradientPaint(0, 50, 0, 300, new float[]{0f, 0.55f, 0.85f, 1f},
                        new Color[]{new Color(0x8DBDF0), new Color(0xC9DDF2), new Color(0xFFD9B0), new Color(0xFFC089)})
                : new LinearGradientPaint(0, 50, 0, 462, new float[]{0f, 0.5f, 0.7f, 1f},
                        new Color[]{new Color(0x0C1630), new Color(0x2B2A55), new Color(0x8C4366), new Color(0xE9805E)}));
        g.fill(tile);
        g.setClip(tile);
        g.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Float(256, 300), 230, new float[]{0f, 1f}, sunrise
                ? new Color[]{new Color(255, 236, 170, 170), new Color(255, 220, 160, 0)}
                : new Color[]{new Color(255, 190, 120, 120), new Color(255, 120, 90, 0)}));
        g.fillRect(0, 0, 512, 512);
        if (sunrise) g.setPaint(new GradientPaint(0, 300, new Color(0x7FA8D8), 0, 462, new Color(0x4F7FBF)));
        else g.setColor(new Color(0x120E22));
        g.fillRect(50, 300, 412, 162);
        g.setClip(Ui.rr(50, 50, 412, 250, 0));
        g.setPaint(sunrise
                ? new GradientPaint(0, 190, new Color(0xFFE79A), 0, 300, new Color(0xFFB24A))
                : new GradientPaint(0, 190, new Color(0xFFD27A), 0, 300, new Color(0xFF7A5A)));
        g.fill(new java.awt.geom.Ellipse2D.Float(146, 190, 220, 220));
        g.setClip(tile);
        g.setColor(sunrise ? new Color(255, 240, 200, 110) : new Color(255, 190, 150, 70));
        g.fillRect(50, 292, 412, 16);
        g.setColor(sunrise ? new Color(0xFFF1C8) : new Color(0xFFB48A));
        g.fillRect(50, 298, 412, 5);
        int[][] refl = {{176, 330, 160}, {206, 356, 100}, {231, 380, 50}};
        for (int i = 0; i < refl.length; i++) {
            g.setColor(sunrise ? new Color(255, 214, 140, 190 - i * 50) : new Color(255, 150, 110, 150 - i * 40));
            g.fill(Ui.rr(refl[i][0], refl[i][1], refl[i][2], 7, 3.5));
        }
        g.setClip(null);
        g.setColor(sunrise ? new Color(255, 255, 255, 70) : new Color(255, 255, 255, 30));
        g.setStroke(new BasicStroke(4));
        g.draw(Ui.rr(52, 52, 408, 408, 90));
        g.dispose();
        return icon;
    }

    private String iconShown;

    /** Which icon Settings → App icon asks for right now: "Sunrise" or "Sunset" (by default the launcher's theme). */
    String wantedIcon() {
        if ("Sunrise".equals(settings.appIcon) || "Sunset".equals(settings.appIcon)) return settings.appIcon;
        if ("Auto".equals(settings.appIcon)) return Ui.resolveTheme("Auto");
        return "Sunrise".equals(Ui.theme) ? "Sunrise" : "Sunset";           // "Theme": the launcher's own look
    }

    /** Puts the wanted icon on the Dock / taskbar and the window if it changed. */
    void updateIcon() { updateIcon(wantedIcon()); }

    private void updateIcon(String want) {
        if (want.equals(iconShown) || frame == null) return;
        iconShown = want;
        if (!frame.isShowing()) {
            java.util.List<Image> made = Preload.take("icon");
            setDockIcon(made != null ? made : iconSizes(renderIcon(512, "Sunrise".equals(want))));
            return;
        }
        // drawn in the background and set after the theme reveal, so neither stalls the animation
        new Thread(() -> {
            final java.util.List<Image> icon = iconSizes(renderIcon(512, "Sunrise".equals(want)));
            javax.swing.Timer t = new javax.swing.Timer(720, e -> { if (want.equals(iconShown)) setDockIcon(icon); });
            t.setRepeats(false);
            t.start();
        }, "app-icon").start();
    }

    private static java.util.List<Image> iconSizes(BufferedImage icon) {
        // Windows picks 16/32 px for the title bar and 32/48/256 for the taskbar and Alt-Tab: give it real sizes
        java.util.List<Image> sizes = new java.util.ArrayList<Image>();
        for (int n : new int[]{16, 20, 24, 32, 40, 48, 64, 128, 256}) {
            BufferedImage small = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = small.createGraphics();
            g.drawImage(icon.getScaledInstance(n, n, Image.SCALE_SMOOTH), 0, 0, null);      // scaled here, not when the window asks
            g.dispose();
            sizes.add(small);
        }
        sizes.add(icon);
        return sizes;
    }

    private void setDockIcon(java.util.List<Image> sizes) {
        final Image icon = sizes.get(sizes.size() - 1);
        frame.setIconImages(sizes);
        if (!Platform.isMac()) return;
        try { // java.awt.Taskbar is Java 9+; call it reflectively to stay Java 8 compatible
            Class<?> tb = Class.forName("java.awt.Taskbar");
            Object bar = tb.getMethod("getTaskbar").invoke(null);
            tb.getMethod("setIconImage", Image.class).invoke(bar, icon);
        } catch (Throwable t) {
            try {
                Class<?> app = Class.forName("com.apple.eawt.Application");
                Object a = app.getMethod("getApplication").invoke(null);
                app.getMethod("setDockIconImage", Image.class).invoke(a, icon);
            } catch (Throwable ignored) {}
        }
    }

    // ------------------------------------------------------------------ state

    Instance selected() { return instances.get(settings.selectedInstance); }

    /**
     * The version switch and the selected instance must always agree (Home's Play card used to say a 1.8.9 instance
     * while the top switch said 1.21.11): the selected instance follows the chosen version, its last used one.
     */
    void matchVersion() {
        Instance s = selected();
        GameVersion v = settings.gameVersion == null || settings.gameVersion.isEmpty() ? null : GameVersion.of(settings.gameVersion);
        if (v == null) { if (s != null) settings.gameVersion = s.version; return; }
        if (s != null && s.version.equals(v.id)) { settings.selectedFor.put(v.id, s.id); return; }
        Instance pick = instanceFor(v);
        if (pick != null) settings.selectedInstance = pick.id;
        else if (s != null) settings.gameVersion = s.version;
        settings.save();
    }

    /** The Minecraft version picked in the launcher; Home, Instances and Browse show this version's instances. */
    GameVersion version() {
        if (settings.gameVersion != null && !settings.gameVersion.isEmpty()) return GameVersion.of(settings.gameVersion);
        Instance s = selected();
        return s != null ? s.game() : GameVersion.LEGACY;
    }

    void select(Instance in) {
        if (in == null) return;
        settings.selectedInstance = in.id;
        settings.gameVersion = in.version;
        settings.selectedFor.put(in.version, in.id);
        settings.save();
        refresh();
    }

    /**
     * Switches the launcher to another Minecraft version: its last used instance (or its recommended / first one)
     * becomes the selected one. A version without instances gets its Max FPS instance.
     */
    /** The instance that version would play: its last used one, else the recommended or first one; null if none. */
    /** The loader this version plays on here: its instance's, or what a new one would get. */
    String loaderFor(GameVersion v) {
        Instance in = instanceFor(v);
        return in != null ? in.loaderName() : v.defaultLoader();
    }

    Instance instanceFor(GameVersion v) {
        List<Instance> list = instances.of(v);
        Instance pick = null;
        String last = settings.selectedFor.get(v.id);
        for (Instance i : list) if (i.id.equals(last)) pick = i;
        if (pick == null) for (Instance i : list) if (i.recommended) { pick = i; break; }
        if (pick == null && !list.isEmpty()) pick = list.get(0);
        return pick;
    }

    void selectVersion(GameVersion v) {
        if (v == version() && selected() != null && selected().version.equals(v.id)) return;
        Instance pick = instanceFor(v);
        if (pick == null) {
            pick = v.solar() ? instances.createDefault(v) : instances.create("Minecraft " + v.id, v.byDefault());
            log.line("Created " + pick.name + " for Minecraft " + v.id + ".");
        }
        final BufferedImage before = frame != null && frame.isShowing() && root.getWidth() > 0
                ? snapshotArea(new Rectangle(0, 0, root.getWidth(), root.getHeight())) : null;
        select(pick);
        finishDefaultSetup();
        setStatus("Minecraft " + v.id + "  ·  " + pick.loaderName(), Ui.ACCENT);
        if (before != null) crossFade(before);
        if (tour != null) tour.event("version");
    }

    /** Rebuilds everything that shows instance data. */
    void refresh() {
        matchVersion();
        sidebar.repaint();
        topbar.refresh();
        home.rebuild();
        instancesPage.rebuild();
        instancePage.rebuild();
        browse.refreshTargets();
    }

    /** Re-reads the theme setting (Settings → Theme) and switches with the reveal animation. */
    void applyTheme() { switchTheme(Ui.resolveTheme(settings.theme)); }

    /** Switches to Sunrise or Sunset: the new look spreads out in a circle from the switch. */
    void switchTheme(String theme) {
        if (theme.equals(Ui.theme)) { if (pill != null) pill.sync(); return; }
        // on Home the video keeps playing: the new theme shows live through the growing circle, the old picture stays outside it
        final boolean live = frame != null && frame.isShowing() && page.equals("home") && home.hero.liveVideo();
        final Rectangle all = new Rectangle(0, 0, root.getWidth(), root.getHeight());
        long q0 = System.nanoTime();
        final BufferedImage before = frame != null && frame.isShowing() && all.width > 0 ? snapshotArea(all) : null;
        long q1 = System.nanoTime();
        Ui.applyTheme(theme);
        refresh();
        long q2 = System.nanoTime();
        updateIcon();                                   // the icon follows Sunrise / Sunset unless Settings says otherwise
        long q3 = System.nanoTime();
        if (pill != null) pill.sync();
        if (frame != null) frame.getContentPane().setBackground(Ui.BG);
        root.repaint();
        if (before == null) return;
        root.validate();
        // the new look, rendered once; each frame fills a growing circle with it (one textured fill, no clip masks)
        final BufferedImage after = live ? null : snapshotArea(all);
        if (Anim.PERF_LOG) System.out.println(String.format("  theme switch: before=%.1f refresh=%.1f icon=%.1f after=%.1f ms", (q1 - q0) / 1e6, (q2 - q1) / 1e6, (q3 - q2) / 1e6, (System.nanoTime() - q3) / 1e6));
        Point o = pill != null && pill.isVisible()
                ? SwingUtilities.convertPoint(pill, pill.getWidth() / 2, pill.getHeight() / 2, root)
                : new Point(root.getWidth() / 2, root.getHeight() / 2);
        final Overlay ov = new Overlay(root, all);
        final long[] start = {0};
        final double maxR = Math.hypot(Math.max(o.x, root.getWidth() - o.x), Math.max(o.y, root.getHeight() - o.y));
        final Point origin = o;
        revealFrom = "Sunrise".equals(theme) ? "Sunset" : "Sunrise";
        revealAt = origin;
        revealR = 0;
        ov.painter = g2 -> {
            long now = System.currentTimeMillis();
            if (start[0] == 0) start[0] = now;
            float t = Anim.inOutCubic((now - start[0]) / 650f);
            double r = maxR * t;
            revealR = t >= 1 ? -1 : r;
            if (live) home.repaint();
            AffineTransform keep = g2.getTransform();
            double sc = keep.getScaleX();
            if (live) {                                  // the old look everywhere but the circle; the live page shows through it
                g2.setTransform(AffineTransform.getTranslateInstance(Math.round(keep.getTranslateX()), Math.round(keep.getTranslateY())));
                java.awt.geom.Area outside = new java.awt.geom.Area(new Rectangle2D.Double(0, 0, before.getWidth(), before.getHeight()));
                outside.subtract(new java.awt.geom.Area(new Ellipse2D.Double((origin.x - r) * sc, (origin.y - r) * sc, r * 2 * sc, r * 2 * sc)));
                g2.setPaint(new TexturePaint(before, new Rectangle2D.Double(0, 0, before.getWidth(), before.getHeight())));
                g2.fill(outside);
                g2.setTransform(keep);
            } else {
                Ui.blit(g2, before, 0, 0);
                g2.setTransform(AffineTransform.getTranslateInstance(Math.round(keep.getTranslateX()), Math.round(keep.getTranslateY())));
                g2.setPaint(new TexturePaint(after, new Rectangle2D.Double(0, 0, after.getWidth(), after.getHeight())));
                g2.fill(new Ellipse2D.Double((origin.x - r) * sc, (origin.y - r) * sc, r * 2 * sc, r * 2 * sc));
                g2.setTransform(keep);
            }
            g2.setColor(Ui.alpha(Ui.ACCENT, (int) (120 * (1 - t))));
            g2.setStroke(new BasicStroke(2f));
            g2.draw(new Ellipse2D.Double(origin.x - r, origin.y - r, r * 2, r * 2));
        };
        ov.run(680);
        new javax.swing.Timer(760, e -> { ((javax.swing.Timer) e.getSource()).stop(); revealR = -1; home.repaint(); }).start();
    }

    /** While the theme circle grows (root coordinates): Home draws text of both themes, each on its side of the edge. */
    volatile Point revealAt;
    volatile double revealR = -1;
    volatile String revealFrom = "";

    /** Settings, scrolled to Account (Sign in with Microsoft). */
    void showAccount() {
        show("settings");
        SwingUtilities.invokeLater(new Runnable() { public void run() { settingsPage().anchor("username"); } });
    }

    void show(String name) {
        final String prev = page;
        boolean animate = frame != null && frame.isShowing() && !prev.equals(name);
        final Rectangle area = new Rectangle(SidebarPanel.W, 0, Math.max(1, root.getWidth() - SidebarPanel.W), root.getHeight());
        final BufferedImage before = animate ? snapshotArea(area) : null;
        page = name;
        if (name.equals("settings")) settingsPage();
        cards.show(pages, name);
        sidebar.highlight();
        if (name.equals("instances")) instancesPage.rebuild();
        if (name.equals("friends") && friendsPage != null) friendsPage.rebuild();
        if (tour != null) tour.event("page:" + name);
        if (before != null) {
            root.validate();
            final BufferedImage after = snapshotArea(area);
            final Overlay ov = new Overlay(root, area);
            final long[] start = {0};
            ov.painter = g2 -> {
                long now = System.currentTimeMillis();
                if (start[0] == 0) start[0] = now;                 // the clock starts on the first frame shown
                float t = Anim.outCubic((now - start[0]) / 280f);
                Ui.blit(g2, before, 0, 0);
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, t));
                Ui.blit(g2, after, 0, (1 - t) * 16);
            };
            ov.run(300);
        }
        if (name.equals("instance")) instancePage.rebuild();
        if (name.equals("browse")) browse.ensureLoaded();
    }

    void openInstance(Instance in) {
        select(in);
        show("instance");
    }

    /** Installs Iris (and its dependencies) from Modrinth into a 1.21.11 instance. */
    void installIris(final Instance in) {
        setStatus("Installing Iris into " + in.name + "…", Ui.MUTED);
        job(new Job() {
            public void run() throws Exception { Modrinth.install(Modrinth.project("iris"), in, log); }
        }, new java.util.function.Consumer<Exception>() {
            public void accept(Exception e) {
                setStatus(e == null ? "Iris is in " + in.name + ". Pick a shader pack in game." : "Couldn't install Iris: " + e.getMessage(), e == null ? Ui.ACCENT : Ui.RED);
                refresh();
            }
        });
    }

    /** Fades the whole window from a snapshot taken before a change (version switch) to what it shows now. */
    void crossFade(final BufferedImage before) {
        final Rectangle all = new Rectangle(0, 0, root.getWidth(), root.getHeight());
        root.validate();
        final BufferedImage after = snapshotArea(all);
        final Overlay ov = new Overlay(root, all);
        final long[] start = {0};
        ov.painter = g2 -> {
            long now = System.currentTimeMillis();
            if (start[0] == 0) start[0] = now;
            float t = Anim.outCubic((now - start[0]) / 360f);
            Ui.blit(g2, before, 0, 0);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, t));
            Ui.blit(g2, after, 0, 0);
        };
        ov.run(380);
    }

    void setStatus(String s, Color c) {
        status = s;
        statusColor = c;
        topbar.refresh();
        home.setStatus(s, c);
    }

    /** The game's process runs but its window isn't there yet. */
    boolean opening;
    private javax.swing.Timer openingGiveUp;

    private void gameOpened() {
        if (!opening || !running) return;
        opening = false;
        if (openingGiveUp != null) openingGiveUp.stop();
        refreshPlayButtons();
        if (settings.hideWhilePlaying && frame != null) frame.setExtendedState(frame.getExtendedState() | Frame.ICONIFIED);     // in the Dock / taskbar, never hidden
    }

    private void onLog(String s) {
        consolePage.append(s);
        // both lines are written right before Minecraft makes its window; a moment more and it's on the screen
        if (opening && (s.contains("LWJGL Version") || s.contains("Backend library: "))) {
            javax.swing.Timer t = new javax.swing.Timer(1500, e -> gameOpened());
            t.setRepeats(false);
            t.start();
        }
        boolean noisy = s.startsWith("[") || s.startsWith("\t") || s.startsWith("  ") || s.length() > 140;
        if ((launching || !running) && !noisy) {
            if (launching || s.contains("install") || s.contains("Download") || s.contains("Looking up")) setStatus(s, Ui.MUTED);
        }
        if (!noisy && !running) {
            activity.add(0, new String[]{new SimpleDateFormat("HH:mm").format(new Date()), s});
            while (activity.size() > 40) activity.remove(activity.size() - 1);
            home.refreshActivity();
        }
    }

    // ------------------------------------------------------------------ actions

    /** A game is open or starting, also one started before the launcher was closed and opened again. */
    boolean gameOpen() { return running || launching || GameSession.open(paths); }

    /** The window was closed during a test run: quit as soon as your settings are back. */
    private volatile boolean closing;

    void play() {
        if (launching || running) return;
        if (gameOpen()) { setStatus("Close the game that's open first.", Ui.RED); return; }
        if (updateText != null) { playAfterUpdate = true; setStatus("Sun Client is updating; the game starts right after.", Ui.MUTED); return; }
        if (required != null) { offerUpdate(required, null); return; }          // updates are mandatory
        if ((updatesRequired() || dryRun()) && !updateChecked) {                           // wait for the check, then play
            playAfterCheck = true;
            setStatus("Checking for updates…", Ui.MUTED);
            if (!updating) checkForUpdates(false, null);
            return;
        }
        if (locked()) {
            pendingJoin = pendingWorld = null;
            pendingFindFps = pendingSweep = false;
            openedTarget = null;
            setStatus("Sun Client opens on " + Opening.WHEN + ". You can set everything up until then.", Ui.MUTED);
            waitForOpening();
            return;
        }
        final Instance instance = selected();
        final String join = pendingJoin;
        pendingJoin = null;
        final String world = pendingWorld;
        pendingWorld = null;
        final boolean find = pendingFindFps;
        pendingFindFps = false;
        final boolean sweep = pendingSweep;
        pendingSweep = false;
        openedTarget = null;
        if (instance == null) return;
        String problem = Main.validate(settings, instance);
        if (problem != null) {
            setStatus(problem, Ui.RED);
            if (problem.contains("Java")) show("settings");
            return;
        }
        Accounts.Account acc = settings.accounts.selected();
        if (acc == null ? !settings.accounts.offlineAllowed() : !settings.accounts.usable(acc)) {
            setStatus("Sign in with a Microsoft account that owns Minecraft to play.", Ui.RED);
            showAccount();
            return;
        }
        settings.save();
        launching = true;
        setStatus(join != null ? "Preparing " + instance.name + " for " + join + "…" : "Preparing " + instance.name + "…", Ui.MUTED);
        refreshPlayButtons();
        Thread t = new Thread(new Runnable() {
            public void run() {
                int code = -1;
                boolean progress = false;
                settings.joinServer = join;
                settings.openWorld = world;
                settings.findFps = find;
                settings.modSweep = sweep;
                ModUpdates.status = m -> SwingUtilities.invokeLater(() -> { if (launching) setStatus(m, Ui.MUTED); });
                try {
                    if (instance.setupPending) {                      // still downloading, or it failed earlier (offline): finish it first
                        SwingUtilities.invokeLater(() -> setStatus("Setting up " + instance.name + "…", Ui.MUTED));
                        Instances.setup(paths, instance, log);
                    }
                    if (!Progress.active()) { Progress.begin(instance.id); progress = true; }
                    code = GameLauncher.launch(paths, settings, instance, log, new Runnable() {
                        public void run() {
                            SwingUtilities.invokeLater(new Runnable() {
                                public void run() {
                                    launching = false;
                                    running = true;
                                    opening = true;
                                    Progress.end();
                                    if (net != null) net.quietHeartbeat(true);          // the game keeps your status now
                                    setStatus("Playing " + instance.name, Ui.ACCENT);
                                    refreshPlayButtons();
                                    // the launcher stays until the game's own window is there (its log says so)
                                    openingGiveUp = new javax.swing.Timer(60_000, e -> gameOpened());
                                    openingGiveUp.setRepeats(false);
                                    openingGiveUp.start();
                                }
                            });
                        }
                    });
                } catch (Exception ex) {
                    log.line("ERROR: " + ex.getMessage());
                } finally {
                    if (progress) Progress.end();
                    settings.joinServer = null;
                    settings.openWorld = null;
                    settings.findFps = false;
                    settings.modSweep = false;
                }
                if (closing) System.exit(0);
                instances.pickUp();
                final int exit = code;
                final Restart again = Restart.take(paths);
                final String findReport = find ? readFindReport(instance) : sweep ? readReport(instance, "modsweep.txt") : null;
                SwingUtilities.invokeLater(new Runnable() {
                    public void run() {
                        launching = false;
                        running = false;
                        opening = false;
                        if (openingGiveUp != null) openingGiveUp.stop();
                        if (net != null) { net.quietHeartbeat(false); net.setInGame(false, ""); net.beatNow(); }
                        refreshPlayButtons();
                        if (again != null && !find && !sweep && instances.get(again.instance) != null) {      // "Restart" in the game
                            if (!again.instance.equals(settings.selectedInstance)) select(instances.get(again.instance)); else refresh();
                            pendingJoin = again.server;
                            pendingWorld = again.world;
                            play();
                            if (launching) return;                        // the window stays as it was
                        }
                        if (frame != null) { frame.setVisible(true); frame.setExtendedState(frame.getExtendedState() & ~Frame.ICONIFIED); frame.toFront(); }
                                        if (sweep) {
                            if (findReport != null) {
                                log.line("Mod test results for " + instance.name + ":");
                                for (String l : findReport.split("\n")) log.line(l);
                                setStatus("Mod test finished for " + instance.name + ".", Ui.ACCENT);
                                Dialogs.choose(frame, "Mod test finished", sweepSummary(findReport)
                                        + "\n\nThe FPS of every mod is in Console and in modsweep.txt in the instance folder. Your settings were put back.", "Done", null);
                            } else setStatus("The mod test didn't finish. See Console.", Ui.RED);
                        } else if (find) {
                            if (findReport != null) {
                                log.line("FPS finder results for " + instance.name + ":");
                                for (String l : findReport.split("\n")) log.line(l);
                                setStatus("Best settings found and saved for " + instance.name + ".", Ui.ACCENT);
                                Dialogs.choose(frame, "Your best settings are saved", findSummary(findReport)
                                        + "\n\nThe full report is in Console and in fpsfind.txt in the instance folder.", "Done", null);
                            } else setStatus("The FPS finder didn't finish. See Console.", Ui.RED);
                        } else if (exit == 0) setStatus("Thanks for playing.", Ui.MUTED);
                        else {
                            setStatus(exit == -1 ? "Couldn't start the game. See Console." : "Game crashed (exit " + exit + ")." + (GameLauncher.crashCopied ? " Crash log copied!" : " See Console."), Ui.RED);
                            if (exit != -1 && ModUpdates.undone) setStatus("The game crashed after a mod update, so your old mods are back. Press Play again.", Ui.RED);
                            show("console");
                        }
                        refresh();
                    }
                });
            }
        }, "sun-launch");
        t.start();
    }

    /** "Find my best settings": the next Play runs the in-game FPS finder (1.8.9 instances). */
    private boolean pendingFindFps;

    void findBestSettings(Instance in) {
        if (launching || running || in == null || in.modern()) return;
        if (!Dialogs.confirm(frame, "Find my best settings?",
                "Sun Client opens " + in.name + " in a test world and tries your settings one change at a time for about four minutes, "
                + "keeping only what makes it faster. Leave the game window in front and don't touch it; it closes by itself and "
                + "shows you the FPS of every stage. Plug in your laptop first.", "Start")) return;
        select(in);
        File old = new File(in.dir, "fpsfind.txt");
        if (old.exists()) old.delete();
        pendingFindFps = true;
        play();
    }

    /** "Test all mods": the next Play runs every Solar mod on its own in a test world and reports its FPS (1.8.9). */
    private boolean pendingSweep;

    void testAllMods(Instance in) {
        if (launching || running || in == null || in.modern()) return;
        if (!Dialogs.confirm(frame, "Test all mods?",
                "Sun Client opens " + in.name + " in a test world and turns every Solar mod on by itself, measuring the FPS each time. "
                + "It takes about ten minutes. Leave the game window in front and don't touch it; it closes by itself and shows "
                + "which mods cost FPS or hit an error. Your mod settings are put back afterwards.", "Start")) return;
        select(in);
        File old = new File(in.dir, "modsweep.txt");
        if (old.exists()) old.delete();
        pendingSweep = true;
        play();
    }

    /** "Baseline 1400 FPS, all mods 1310 (-6%). Costliest: …; errors: …" */
    private static String sweepSummary(String report) {
        String base = null, all = null;
        java.util.List<String[]> rows = new java.util.ArrayList<String[]>();
        java.util.List<String> errs = new java.util.ArrayList<String>();
        for (String l : report.split("\n")) {
            if (l.startsWith("baseline")) base = l.replaceAll(".*:\\s*", "");
            else if (l.startsWith("all mods on")) all = l.replaceAll("^all mods on:\\s*", "").replaceAll("\\s+errors:.*", "");
            else {
                String[] c = l.split("\t");
                if (c.length >= 4 && c[3].endsWith("%")) {
                    rows.add(c);
                    if (c.length >= 5 && !c[4].trim().isEmpty()) errs.add(c[1]);
                }
            }
        }
        rows.sort((a, b) -> Double.compare(pct(a[3]), pct(b[3])));
        StringBuilder sb = new StringBuilder();
        sb.append(rows.size()).append(" mods tested. ");
        if (base != null) sb.append("Without mods: ").append(base).append(". ");
        if (all != null) sb.append("All mods on: ").append(all).append(". ");
        StringBuilder cost = new StringBuilder();
        for (int i = 0; i < rows.size() && i < 5; i++) if (pct(rows.get(i)[3]) < -10) cost.append(cost.length() == 0 ? "" : ", ").append(rows.get(i)[1]).append(" ").append(rows.get(i)[3]);
        sb.append(cost.length() > 0 ? "Costliest: " + cost + "." : "No mod cost more than 10%.");
        sb.append(errs.isEmpty() ? " No errors." : " Errors in: " + String.join(", ", errs) + ".");
        return sb.toString();
    }

    private static double pct(String s) {
        try { return Double.parseDouble(s.replace("%", "").replace("+", "")); } catch (Exception e) { return 0; }
    }

    private static String readReport(Instance in, String name) {
        File f = new File(in.dir, name);
        if (!f.isFile()) return null;
        try { return new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8"); }
        catch (Exception e) { return null; }
    }

    private static String readFindReport(Instance in) {
        File f = new File(in.dir, "fpsfind.txt");
        if (!f.isFile()) return null;
        try { return new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8"); }
        catch (Exception e) { return null; }
    }

    /** "Your settings 412 → best 655 FPS (+59%)" plus the kept changes. */
    private static String findSummary(String report) {
        double first = -1, last = -1;
        StringBuilder kept = new StringBuilder();
        for (String l : report.split("\n")) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("score\\s+(\\d+)").matcher(l);
            if (!m.find()) continue;
            double v = Double.parseDouble(m.group(1));
            if (l.contains("Your settings")) first = v;
            if (l.contains("Best settings")) last = v;
            if (l.contains("KEPT")) kept.append(kept.length() == 0 ? "" : ", ").append(l.replaceAll("^\\s*\\d+\\.\\s*", "").replaceAll("\\s+forward.*", ""));
        }
        String head = first > 0 && last > 0 ? String.format("Your settings: %.0f FPS. Best: %.0f FPS (%+.0f%%).", first, last, (last / first - 1) * 100)
                : "The finder saved the fastest settings it found.";
        return head + (kept.length() > 0 ? " On top of the Max FPS preset it kept: " + kept + "." : " The Max FPS preset was already the fastest.");
    }

    /** Quick Play: a server to join on the next Play (kept while Play waits for the update check). */
    private String pendingJoin;
    /** The singleplayer world (folder) the next Play opens. */
    private String pendingWorld;

    /** Runs a Quick Play tile: picks its version / instance and plays, joining the tile's server if it has one. */
    void quickPlay(QuickPlay.Tile t) {
        if (launching || running) return;
        if (t.kind == 'i') {
            Instance in = instances.get(t.ref);
            if (in == null) { setStatus("That instance no longer exists.", Ui.RED); return; }
            if (!in.id.equals(settings.selectedInstance)) select(in);
        } else {
            GameVersion v = GameVersion.of(t.version);
            Instance cur = selected();
            if (cur == null || !cur.version.equals(v.id)) selectVersion(v);
            if (t.kind == 's') pendingJoin = t.ref;
        }
        play();
    }

    /** Home's Play card: plays the selected instance, or in server mode joins the card's server. */
    void playCard() {
        if ("server".equals(settings.playMode)) {
            QuickPlay.Tile t = QuickPlay.playServer(settings);
            if (t != null) { quickPlay(t); return; }
        }
        play();
    }

    /** Before the opening day, for everyone without early access. */
    boolean locked() { return Opening.locked(settings.accounts.selected()); }

    private javax.swing.Timer openingDay;

    /** The Play buttons change by themselves when the time comes. */
    void waitForOpening() {
        if (openingDay != null || !locked()) return;
        openingDay = new javax.swing.Timer(1000, e -> {
            if (locked()) return;
            openingDay.stop();
            openingDay = null;
            setStatus("", Ui.MUTED);
            refreshPlayButtons();
        });
        openingDay.start();
    }

    String playLabel() { if (locked() && updateText == null) return "Opens 1 Jan"; return updateText != null ? (updateFrac >= 0 ? "Updating " + Math.round(updateFrac * 100) + "%" : "Updating…") : launching ? (Progress.downloading ? Math.round(Progress.frac * 100) + "%" : "Starting…") : opening ? "Starting…" : running ? "Playing" : "Play"; }

    void refreshPlayButtons() {
        waitForOpening();
        topbar.refresh();
        home.refreshPlay();
        instancePage.refreshPlay();
    }

    interface Job { void run() throws Exception; }

    /** Runs background work; {@code done} runs on the UI thread with the error (or null). */
    void job(final Job job, final java.util.function.Consumer<Exception> done) {
        jobs.submit(new Runnable() {
            public void run() {
                Exception err = null;
                try { job.run(); } catch (Exception e) { err = e; log.line("ERROR: " + e.getMessage()); }
                final Exception fe = err;
                SwingUtilities.invokeLater(new Runnable() { public void run() { if (done != null) done.accept(fe); } });
            }
        });
    }

    /** Design checks: an empty instance without the dialog. */
    void createInstanceQuiet(String name) { instances.create(name, version()); }

    void createInstance() {
        if (frame == null) return;
        new NewInstanceDialog(this).open();
    }

    // ------------------------------------------------------------------ focus mode, instance picker, overlays

    void toggleFocus() {
        boolean on = focus.target() < 0.5f;
        if (on && !page.equals("home")) show("home");
        focus.to(on ? 1 : 0, 620);
        focusAt = System.currentTimeMillis();
        if (on) keepAwake(); else stopKeepAwake();
        final long until = focusAt + 680;
        Anim.run(now -> { if (pill != null) pill.repaint(); return now < until; });     // focus (a Value on root) repaints the rest
        if (tour != null) tour.event(on ? "focus:on" : "focus:off");
    }

    // ------------------------------------------------------------------ screensaver: panoramas + keep awake

    File panoramaDir() { File d = new File(paths.base, "panoramas"); d.mkdirs(); return d; }

    private Process caffeinate;

    /** While the screensaver runs, keep the display awake (macOS caffeinate, Windows SetThreadExecutionState), if you said yes once. */
    private void keepAwake() {
        if ("ask".equals(settings.caffeinate)) {
            boolean yes = Dialogs.confirm(frame, Platform.isMac() ? "Keep your Mac awake?" : "Keep your PC awake?",
                    "While the screensaver is on, Sun Client can stop the display from going to sleep. "
                            + "It stops as soon as you leave the screensaver. You can change this in Settings.", "Keep awake");
            settings.caffeinate = yes ? "yes" : "no";
            settings.save();
        }
        if (!"yes".equals(settings.caffeinate) || caffeinate != null) return;
        try {
            if (Platform.isMac()) caffeinate = com.sunclient.net.NoLeftovers.helper(new ProcessBuilder("/usr/bin/caffeinate", "-d", "-i", "-w", String.valueOf(com.sunclient.net.NoLeftovers.pid())).start());     // -w: ends with the launcher, even after a crash
            else if (Platform.isWindows()) {
                // ES_CONTINUOUS | ES_SYSTEM_REQUIRED | ES_DISPLAY_REQUIRED, held by this helper until it is stopped
                String ps = "Add-Type -Name P -Namespace W -MemberDefinition '[DllImport(\"kernel32.dll\")] public static extern uint SetThreadExecutionState(uint f);';"
                        + "[void][W.P]::SetThreadExecutionState(0x80000003); while (Get-Process -Id " + com.sunclient.net.NoLeftovers.pid() + " -ErrorAction SilentlyContinue) { Start-Sleep -Seconds 5 }";
                caffeinate = com.sunclient.net.NoLeftovers.helper(new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", ps).start());
            }
        }
        catch (Exception e) { log.line("Couldn't keep the display awake: " + e.getMessage()); }
    }

    void stopKeepAwake() {
        if (caffeinate != null) { caffeinate.destroy(); caffeinate = null; }
    }

    /** Copies an image into the panoramas folder (Settings → Add panorama). */
    void addPanorama() {
        FileDialog fd = new FileDialog(frame, "Choose a panorama (a wide JPG or PNG)", FileDialog.LOAD);
        fd.setFilenameFilter((dir, n) -> n.toLowerCase().matches(".*\\.(jpe?g|png)$"));
        fd.setVisible(true);
        if (fd.getFile() == null) return;
        File src = new File(fd.getDirectory(), fd.getFile());
        try {
            java.nio.file.Files.copy(src.toPath(), new File(panoramaDir(), src.getName()).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            setStatus("Added " + src.getName() + " to the screensaver", Ui.ACCENT);
        } catch (Exception e) { setStatus("Couldn't add " + src.getName() + ": " + e.getMessage(), Ui.RED); }
    }

    /** Right click on a main version (Home's switch, Instances' cards): put another Minecraft version in its place. */
    void replaceSlot(Component c, Rectangle r, final int slot) {
        JPopupMenu menu = replaceMenu(r, slot);
        int mh = menu.getPreferredSize().height;
        boolean below = r.y + r.height + 8 + mh <= c.getHeight();
        menu.show(c, r.x, below ? r.y + r.height + 8 : r.y - mh - 8);
    }

    JPopupMenu replaceMenu(Rectangle r, final int slot) {
        final JPopupMenu menu = Ui.popup();
        final GameVersion[] mainNow = GameVersion.main();
        menu.add(Ui.menuLabel("Replace " + mainNow[slot].id + " with"));
        JPanel list = new JPanel();
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setOpaque(false);
        for (final GameVersion v : GameVersion.everything()) {
            if (java.util.Arrays.asList(mainNow).contains(v)) continue;
            String tag = v == GameVersion.LATEST ? "Newest Sun Client" : v.solar() ? "Sun Client" : "Vanilla";
            list.add(new Ui.MenuRow(v.id, false, () -> {
                menu.setVisible(false);
                GameVersion.setSlot(slot, v);
                settings.save();
                versionsChanged();
            }).extra(tag, null));
        }
        JScrollPane sp = Ui.scroll(list);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.setBorder(null);
        sp.setPreferredSize(new Dimension(230, Math.min(9, Math.max(1, list.getComponentCount())) * 40));
        menu.add(sp);
        menu.add(Ui.menuDivider());
        menu.add(new Ui.MenuRow("Reset to " + GameVersion.LATEST.id + " · 1.21.11 · 1.8.9", false, () -> {
            menu.setVisible(false);
            GameVersion.setMain("");
            settings.save();
            versionsChanged();
        }));
        menu.pack();
        int w = Math.max(menu.getPreferredSize().width, Math.min(r.width, 320));
        int mh = menu.getPreferredSize().height;
        menu.setPopupSize(w, mh);
        return menu;
    }

    /** The main versions changed: redraw everything that lists them. */
    void versionsChanged() {
        if (instancesPage != null) instancesPage.versionsChanged();
        if (home != null) home.repaint();
        frame.repaint();
    }

    /** Home's version dropdown: every Minecraft version (Solar ones first, then Mojang's releases), scrollable. */
    void showVersionPicker(Component c, Rectangle r) {
        final JPopupMenu menu = Ui.popup();
        final GameVersion cur = version();
        menu.add(Ui.menuLabel("Minecraft version"));
        JPanel list = new JPanel();
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setOpaque(false);
        for (final GameVersion v : GameVersion.everything()) {
            Ui.MenuRow row = new Ui.MenuRow(v.id, v == cur, () -> { menu.setVisible(false); selectVersion(v); });
            list.add(row.extra(v.solar() ? v.title : "Vanilla", null));
        }
        JScrollPane sp = Ui.scroll(list);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.setBorder(null);
        int rows = Math.min(GameVersion.everything().size(), 9);
        sp.setPreferredSize(new Dimension(230, Math.max(44, rows * 40)));
        menu.add(sp);
        menu.pack();
        int w = Math.max(menu.getPreferredSize().width, r.width);
        int mh = menu.getPreferredSize().height;
        menu.setPopupSize(w, mh);
        boolean below = r.y + r.height + 8 + mh <= c.getHeight();
        menu.show(c, r.x + r.width - w, below ? r.y + r.height + 8 : r.y - mh - 8);
    }

    /** The list under Home's instance chip: switch instance, make one, or manage them. */
    void showInstancePicker(Component c, Rectangle r) {
        JPopupMenu menu = instanceMenu(c, r);
        if (tour != null) tour.event("picker");
        Dimension d = menu.getPreferredSize();
        boolean below = r.y + r.height + 8 + d.height <= c.getHeight();     // Home's Play card sits at the bottom: open upwards
        menu.show(c, r.x + (r.width - d.width) / 2, below ? r.y + r.height + 8 : r.y - d.height - 8);
    }

    /** The sidebar's account switcher: every account, then adding one. */
    JPopupMenu accountMenu() {
        final JPopupMenu menu = Ui.popup();
        final Accounts acc = settings.accounts;
        final Accounts.Account sel = acc.selected();
        menu.add(Ui.menuLabel("Play as"));
        for (final Accounts.Account a : acc.list) {
            menu.add(new Ui.MenuRow(a.name, a == sel, () -> {
                menu.setVisible(false);
                if (!acc.usable(a)) { setStatus("Offline accounts need a Microsoft account that owns Minecraft signed in.", Ui.RED); showAccount(); return; }
                switchAccount(a);
            }).extra(a.microsoft() ? "Microsoft" : acc.usable(a) ? "Offline" : "Offline  ·  locked", null));
        }
        if (acc.list.isEmpty()) menu.add(new Ui.MenuRow("Sign in with Microsoft…", false, () -> { menu.setVisible(false); showAccount(); }));
        menu.add(Ui.menuDivider());
        menu.add(new Ui.MenuRow("Manage accounts…", false, () -> { menu.setVisible(false); showAccount(); }));
        menu.add(new Ui.MenuRow("Friends", false, () -> { menu.setVisible(false); show("friends"); })
                .extra(com.sunclient.net.SunNet.SOON ? "Coming soon" : null, null));
        return menu;
    }

    void switchAccount(Accounts.Account a) {
        settings.accounts.select(a, settings);
        setStatus("Playing as " + a.name + (running ? " from the next start." : "."), Ui.ACCENT);
        if (settingsPage != null) settingsPage.accountsChanged();
        refresh();
        if (friendsPage != null) friendsPage.rebuild();
    }

    JPopupMenu instanceMenu(Component c, Rectangle r) {
        final JPopupMenu menu = Ui.popup();
        final GameVersion cur = version();
        // the selected instance's loader, as one clean switch: Vanilla | Fabric (Forge | Legacy Fabric on 1.8.9)
        final Instance sel = selected();
        if (sel != null) {
            GameVersion g = sel.game();
            String[] opts = null;
            int on = 0;
            if (!g.modern()) { opts = new String[]{"Forge", "Legacy Fabric · Best FPS"}; on = sel.legacyFabric() ? 1 : 0; }
            else if (g.plain() && GameVersion.fabricSupported(g.id)) { opts = new String[]{"Vanilla", "Fabric"}; on = g.plainFabric ? 1 : 0; }
            if (opts != null) {
                menu.add(Ui.menuLabel(sel.name + "  ·  Mod loader"));
                Segmented seg = new Segmented(opts, on, i -> { menu.setVisible(false); setLoader(sel, i == 1); });
                JPanel wrap = new JPanel(new BorderLayout());
                wrap.setOpaque(false);
                wrap.setAlignmentX(0f);                          // like the rows: another alignment pushes them all to the right
                wrap.setBorder(new EmptyBorder(2, 8, 8, 8));
                seg.setPreferredSize(new Dimension(384, 34));
                wrap.add(seg, BorderLayout.CENTER);
                menu.add(wrap);
                menu.add(Ui.menuDivider());
            }
        }
        // only the chosen Minecraft version's instances, the last played first
        java.util.List<Instance> recent = new java.util.ArrayList<Instance>();
        for (Instance in : instances.all()) if (in.version.equals(cur.id)) recent.add(in);
        java.util.Collections.sort(recent, (x, y) -> Long.compare(Math.max(y.lastPlayed, y.created), Math.max(x.lastPlayed, x.created)));
        if (sel != null && sel.version.equals(cur.id)) { recent.remove(sel); recent.add(0, sel); }
        boolean more = recent.size() > 6;
        if (more) recent = recent.subList(0, 6);
        menu.add(Ui.menuLabel(cur.id + " instances"));
        for (final Instance in : recent) {
            GameVersion g = in.game();
            String kind = g.plainFabric ? "Fabric" : !g.modern() ? (in.legacyFabric() ? "Legacy Fabric" : "Forge") : g.loader;
            menu.add(new Ui.MenuRow(in.name, sel != null && in.id.equals(sel.id), () -> {
                menu.setVisible(false);
                select(in);
                if (tour != null) tour.event("picked");
            }).extra(kind, null));
        }
        if (more) menu.add(new Ui.MenuRow("All " + cur.id + " instances…", false, () -> { menu.setVisible(false); show("instances"); }));
        menu.add(Ui.menuDivider());
        menu.add(new Ui.MenuRow("Other Minecraft versions…", false, () -> { menu.setVisible(false); showVersionPicker(c, r); }));
        menu.add(new Ui.MenuRow("New instance…", false, () -> { menu.setVisible(false); createInstance(); }));
        Dimension d = menu.getPreferredSize();
        menu.setPopupSize(Math.max(d.width, r.width), d.height);
        return menu;
    }

    /** Switches an instance's loader: Legacy Fabric / Forge on 1.8.9, Fabric / vanilla elsewhere. */
    void setLoader(final Instance in, boolean fabric) {
        {
            if (!GameVersion.of(in.version).modern()) {
                in.loader = fabric ? Instance.LOADER_LEGACY_FABRIC : Instance.LOADER_FORGE;
                in.save();
                new Thread(() -> LoaderMods.sort(in, l -> {}), "Loader switch").start();
                setStatus("Next Play starts " + in.name + " on " + (fabric ? "Legacy Fabric, the best for FPS" : "Forge") + ".", Ui.ACCENT);
                refresh();
                return;
            }
        }
        in.loader = fabric ? Instance.LOADER_FABRIC : Instance.LOADER_FORGE;
        if (fabric) in.setupPending = true;                  // Fabric Loader + Fabric API download now
        in.save();
        setStatus("Next Play starts " + in.name + (fabric ? " with Fabric." : " as plain Minecraft."), Ui.ACCENT);
        if (fabric) finishDefaultSetup();
        refresh();
    }

    Runnable placePill;

    /** Shows or hides the switch (Settings → Sunrise / Sunset switch). */
    void updatePill() { if (placePill != null) placePill.run(); }

    /** Where something is, for the tour (in root coordinates), or null. */
    Rectangle target(String id) {
        Rectangle r = null;
        Component from = null;
        if (id.startsWith("dialog:")) {
            if (dialog == null || !dialog.isShowing()) return null;
            r = dialog.part(id.substring(7)); from = dialog;
            if (r == null) return null;
            return SwingUtilities.convertRectangle(from, r, frame.getLayeredPane());
        }
        if (id.startsWith("nav:")) { r = sidebar.regions.get(id.substring(4)); from = sidebar; }
        else if (id.equals("pill") && pill != null && pill.isVisible()) { r = new Rectangle(0, 0, pill.getWidth(), pill.getHeight()); from = pill; }
        else if (id.equals("newInstance") && instancesPage.newCard != null && instancesPage.newCard.isShowing()) {
            r = new Rectangle(0, 0, instancesPage.newCard.getWidth(), instancesPage.newCard.getHeight()); from = instancesPage.newCard;
        } else if (id.startsWith("settings:")) {
            JComponent row = settingsPage().anchor(id.substring(9));
            if (row != null && row.isShowing()) { r = new Rectangle(0, 0, row.getWidth(), row.getHeight()); from = row; }
        } else if (id.equals("browseTabs")) {
            JComponent t = browse.tabsComponent();
            if (t != null && t.isShowing()) { r = new Rectangle(0, 0, t.getWidth(), t.getHeight()); from = t; }
        } else { r = home.target(id); from = home.hero; }
        if (r == null || from == null || !from.isShowing()) return null;
        return SwingUtilities.convertRectangle(from, r, frame.getLayeredPane());
    }

    /** A page right of the sidebar. */
    private static JComponent inset(JComponent page) {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.setBorder(new EmptyBorder(0, SidebarPanel.W, 0, 0));
        p.add(page, BorderLayout.CENTER);
        return p;
    }

    /** What the window shows in {@code area} (root coordinates), background included. */
    private BufferedImage snapshotArea(Rectangle area) {
        double s = Ui.scale(root);
        BufferedImage img = Ui.layer(root, area.width, area.height, false);
        Graphics2D g = img.createGraphics();
        g.scale(s, s);
        g.translate(-area.x, -area.y);
        g.setClip(area);
        root.paint(g);
        g.dispose();
        return img;
    }

    static BufferedImage snapshot(JComponent c) {
        double s = Ui.scale(c);
        BufferedImage img = new BufferedImage(Math.max(1, (int) Math.ceil(c.getWidth() * s)), Math.max(1, (int) Math.ceil(c.getHeight() * s)), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.scale(s, s);
        c.paint(g);
        g.dispose();
        return img;
    }

    /** A short-lived layer over one component, for transitions. */
    final class Overlay extends JComponent {
        java.util.function.Consumer<Graphics2D> painter;
        private final JComponent over;

        private final Rectangle area;

        Overlay(JComponent over) { this(over, null); }

        Overlay(JComponent over, Rectangle area) { this.over = over; this.area = area; }

        void run(final int ms) {
            JLayeredPane lp = frame.getLayeredPane();
            setBounds(area != null ? SwingUtilities.convertRectangle(over, area, lp)
                    : SwingUtilities.convertRectangle(over.getParent(), over.getBounds(), lp));
            lp.add(this, Integer.valueOf(JLayeredPane.PALETTE_LAYER - 1));
            final long[] end = {0};
            Anim.run(now -> {
                repaint();
                if (end[0] == 0) { end[0] = now + ms; return true; }
                if (now < end[0]) return true;
                Container p = getParent();
                if (p != null) { p.remove(this); p.repaint(); }
                return false;
            });
        }

        @Override public boolean contains(int x, int y) { return false; }     // never blocks the mouse

        @Override protected void paintComponent(Graphics g) {
            if (painter == null) return;
            Graphics2D g2 = Ui.smooth(g);
            painter.accept(g2);
            g2.dispose();
        }
    }

    void openUrl(String url) {
        try { Desktop.getDesktop().browse(new URI(url)); }
        catch (Exception e) { try { Platform.browse(url); } catch (Exception ignored) { log.line("Could not open " + url); } }
    }

    /** A system notification: Notification Center on macOS, a tray balloon / toast on Windows. */
    void notifyMac(String title, String body) {
        if (!Platform.isMac()) { trayNotify(title, body); return; }
        String esc = body.replace("\\", "").replace("\"", "'"), t = title.replace("\"", "'");
        try { new ProcessBuilder("/usr/bin/osascript", "-e", "display notification \"" + esc + "\" with title \"Sun Client\" subtitle \"" + t + "\" sound name \"Glass\"").start(); }
        catch (Exception ignored) {}
    }

    /**
     * Shows the launcher when asked from outside (Dock click, a second launch).
     */
    void reopen() {
        if (frame == null) return;
        frame.setVisible(true);
        frame.setState(Frame.NORMAL);
        frame.toFront();
        frame.requestFocus();
    }

    /** macOS: clicking the Dock icon of a running app with no window shown (java.awt.desktop, Java 9+; by reflection). */
    private static void onDockReopen(final Runnable r) {
        try {
            Class<?> l = Class.forName("java.awt.desktop.AppReopenedListener");
            Object proxy = java.lang.reflect.Proxy.newProxyInstance(l.getClassLoader(), new Class<?>[]{l}, (p, m, a) -> {
                if ("appReopened".equals(m.getName())) r.run();
                return null;
            });
            Class<?> sys = Class.forName("java.awt.desktop.SystemEventListener");
            Desktop.class.getMethod("addAppEventListener", sys).invoke(Desktop.getDesktop(), proxy);
        } catch (Throwable ignored) {}              // Java 8: no Dock events (the bundled app runs on 17)
    }

    private java.awt.TrayIcon tray;
    private volatile String trayTitle = "";

    /** Windows / Linux: a notification through the system tray (Windows shows it as a toast). Clicking it opens Sun Client. */
    private synchronized void trayNotify(String title, String body) {
        try {
            if (!java.awt.SystemTray.isSupported()) return;
            if (tray == null) {
                tray = new java.awt.TrayIcon(renderIcon(64, "Sunrise".equals(wantedIcon())), "Sun Client");
                tray.setImageAutoSize(true);
                tray.addActionListener(e -> SwingUtilities.invokeLater(() -> {
                    if (frame != null) { frame.setVisible(true); frame.setState(Frame.NORMAL); frame.toFront(); }
                    if (trayTitle.toLowerCase(java.util.Locale.ROOT).contains("invite")) show("friends");
                }));
                java.awt.SystemTray.getSystemTray().add(tray);
            }
            trayTitle = title;
            tray.displayMessage(title, body, java.awt.TrayIcon.MessageType.NONE);
        } catch (Exception ignored) {}
    }

    /** Accept / Reject / Snooze from a party invite notification (or a click on it: show the Friends page). */
    private void notificationAction(String id, String action) {
        if (!id.startsWith("invite|")) return;
        String[] p = id.split("\\|");
        if (p.length < 3) return;
        final String party = p[1], from = p[2];
        if ("open".equals(action)) {
            SwingUtilities.invokeLater(() -> { if (frame != null) { frame.setVisible(true); frame.toFront(); } show("friends"); });
            return;
        }
        if (!"accept".equals(action) && !"reject".equals(action) && !"snooze".equals(action)) return;
        new Thread(() -> {
            try {
                com.sunclient.net.SunNet.Invite inv = net.inviteFor(party);
                String who = inv == null || inv.fromName.isEmpty() ? "them" : inv.fromName;
                if ("accept".equals(action)) { net.acceptInvite(party); notifyQuiet("You joined " + who + "'s party"); }
                else if ("reject".equals(action)) net.declineInvite(party);
                else { net.snooze(from); notifyQuiet("Invites from " + who + " are snoozed for 5 minutes"); }
            } catch (Exception e) { notifyQuiet(e.getMessage() == null ? "That didn't work" : e.getMessage()); }
        }, "sunnet-notification").start();
    }

    /** A plain follow-up notification (no actions). */
    private void notifyQuiet(String body) {
        if (MacNotify.available()) MacNotify.post("info|" + System.nanoTime(), "Sun Client", body, false);
        else notifyMac("Sun Client", body);
    }

    /** After the first sign-in: a hello notification, so macOS asks for permission right away. */
    void notificationsReady() {
        if (settings.notificationsAsked) return;
        settings.notificationsAsked = true;
        settings.save();
        if (MacNotify.available()) MacNotify.post("info|hello", "Notifications are on", "You'll be told here when someone invites you to their party.", false);
        else notifyMac("Notifications are on", "You'll be told here when someone invites you to their party.");
    }

    void openFolder(File f) {
        try { f.mkdirs(); Desktop.getDesktop().open(f); } catch (Exception e) { log.line("Could not open " + f + ": " + e.getMessage()); }
    }

    private volatile boolean waitingForOptifine;

    /**
     * One-click OptiFine: uses a copy already in Downloads, otherwise opens optifine.net's download page for
     * the right build and installs the jar into the instance as soon as the browser finishes saving it.
     */
    void installOptifine(final Instance in) {
        File ready = Addons.downloadedOptifine();
        if (ready == null) {
            if (waitingForOptifine) { browseUrl(Addons.OPTIFINE_PAGE); return; }
            browseUrl(Addons.OPTIFINE_PAGE);
            log.line("Waiting for " + Addons.OPTIFINE_FILE + " in Downloads. Click Download on the OptiFine page.");
            setStatus("Waiting for the OptiFine download...", Ui.MUTED);
        }
        final long since = System.currentTimeMillis();
        waitingForOptifine = true;
        job(new Job() {
            public void run() throws Exception {
                File jar = Addons.downloadedOptifine();
                long lastSize = -1;
                // wait up to 15 minutes for a finished download (same size on two checks in a row)
                while (System.currentTimeMillis() - since < 15 * 60_000) {
                    if (jar != null && jar.length() == lastSize) break;
                    lastSize = jar != null ? jar.length() : -1;
                    Thread.sleep(1500);
                    jar = Addons.downloadedOptifine();
                }
                if (jar == null) throw new Exception("No OptiFine download showed up in Downloads. Try Install OptiFine again.");
                File done = Addons.installOptifine(in, jar);
                log.line("Installed OptiFine into " + in.name + " (" + done.getName() + ").");
            }
        }, new java.util.function.Consumer<Exception>() {
            public void accept(Exception e) {
                waitingForOptifine = false;
                if (e == null) {
                    setStatus("OptiFine installed", Ui.ACCENT);
                    requestFocusToFront();
                }
                refresh();
            }
        });
    }

    private void requestFocusToFront() {
        frame.toFront();
        frame.requestFocus();
    }

    void browseUrl(String url) {
        try { Desktop.getDesktop().browse(new URI(url)); } catch (Exception e) { log.line("Open " + url + " in your browser."); }
    }

    // ------------------------------------------------------------------ artwork

    /** Uses Minecraft's own title-screen panorama (from the downloaded client jar) as soft background art. */
    private void loadArtwork() {
        backdrop = null;
        if (settings.backgroundImage != null && !settings.backgroundImage.isEmpty()) {
            backdrop = Preload.take("background");
            if (backdrop == null) try { backdrop = ImageIO.read(new File(settings.backgroundImage)); } catch (Exception ignored) {}
        }
    }

    /** Minecraft's own panorama pictures, for instances without a picture: read beside the window, they fill in when ready. */
    private void loadCovers() {
        Thread t = new Thread(() -> {
            List<BufferedImage> out = new ArrayList<BufferedImage>();
            File jar = paths.clientJar();
            if (!jar.isFile()) return;
            try (ZipFile z = new ZipFile(jar)) {
                for (int i : new int[]{0, 1, 2, 3, 5}) {
                    ZipEntry e = z.getEntry("assets/minecraft/textures/gui/title/background/panorama_" + i + ".png");
                    if (e == null) continue;
                    try (InputStream in = z.getInputStream(e)) {
                        BufferedImage img = ImageIO.read(in);
                        if (img != null) out.add(Ui.Images.blur(Ui.Images.resize(img, 512, 512), 2));
                    }
                }
            } catch (Exception ignored) {}
            covers = out;
            SwingUtilities.invokeLater(root::repaint);
        }, "Covers");
        t.setDaemon(true);
        t.start();
    }

    BufferedImage coverFor(String key) {
        List<BufferedImage> c = covers;
        return c.isEmpty() ? null : c.get(Math.abs(key.hashCode()) % c.size());
    }

    void reloadArtwork() {
        loadArtwork();
        root.repaint();
    }

    /**
     * The whole window's background, Sun Client's "Horizon": a sky gradient, one glowing horizon line across the
     * main area with the sun half-risen behind it, and a calmer band below. Sunrise / Sunset colours from Ui.
     */
    private final class Sky extends JPanel {
        private BufferedImage cache;
        private String cacheKey = "";

        private final java.util.Map<String, BufferedImage> kept = new java.util.HashMap<String, BufferedImage>();

        Sky() { super(new BorderLayout()); setOpaque(true); }

        /** The sidebar floats over the pages: tell Swing its children overlap, so a repaint under the sidebar repaints it too. */
        @Override public boolean isOptimizedDrawingEnabled() { return false; }

        @Override public void paint(Graphics g) { super.paint(g); Startup.painted(); }

        /** The sky only changes with size and theme, so it is painted once into a layer and blitted. */
        @Override protected void paintComponent(Graphics g) {
            int w = getWidth(), h = getHeight();
            String key = w + "x" + h + Ui.theme + Ui.scale(this);
            if (!key.equals(cacheKey) || cache == null) {
                cache = kept.get(key);                              // one per theme: switching back is instant
                if (cache == null) {
                    cache = Ui.layer(this, w, h, false);
                    Graphics2D cg = Ui.layerGraphics(cache, this);
                    paintSky(cg, w, h);
                    cg.dispose();
                    if (kept.size() > 3) kept.clear();
                    kept.put(key, cache);
                }
                cacheKey = key;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            Ui.blit(g2, cache, 0, 0);
            g2.dispose();
        }

        private void paintSky(Graphics2D g2, int w, int h) {
            float hy = h * 0.66f;                                     // the horizon
            g2.setPaint(new LinearGradientPaint(0, 0, 0, hy, new float[]{0f, 0.55f, 0.85f, 1f},
                    new Color[]{Ui.SKY_TOP, Ui.SKY_MID, Ui.SKY_LOW, Ui.SKY_BOTTOM}));
            g2.fillRect(0, 0, w, (int) Math.ceil(hy) + 1);
            // below the horizon: the sky's colour, fading into a calm ground
            g2.setPaint(new LinearGradientPaint(0, hy, 0, h, new float[]{0f, 1f}, new Color[]{Ui.SKY_BOTTOM, Ui.mix(Ui.SKY_TOP, Ui.SKY_BOTTOM, 0.25f)}));
            g2.fillRect(0, (int) hy, w, h - (int) hy);
            g2.setColor(Ui.GROUND);
            g2.fillRect(0, (int) hy, w, h - (int) hy);
            // the sun: half risen behind the line, with a soft glow
            int left = SIDEBAR_W, mw = w - left;
            float r = Math.max(70, Math.min(mw, h) * 0.20f), cx = left + mw * 0.78f;
            g2.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Float(cx, hy), r * 2.6f, new float[]{0f, 0.4f, 1f},
                    new Color[]{Ui.alpha(Ui.SUN_A, 110), Ui.alpha(Ui.SUN_B, 40), Ui.alpha(Ui.SUN_B, 0)}));
            g2.fill(new java.awt.geom.Ellipse2D.Float(cx - r * 2.6f, hy - r * 2.6f, r * 5.2f, r * 5.2f));
            Shape clip = g2.getClip();
            g2.clipRect(0, 0, w, (int) hy);
            g2.setPaint(new GradientPaint(0, hy - r, Ui.SUN_A, 0, hy, Ui.SUN_B));
            g2.fill(new java.awt.geom.Ellipse2D.Float(cx - r, hy - r, r * 2, r * 2));
            g2.setClip(clip);
            // its reflection, a few fading lines under the horizon
            for (int i = 1; i <= 4; i++) {
                float lw = r * 2 * (1 - i * 0.18f), ly = hy + i * 9;
                g2.setColor(Ui.alpha(Ui.SUN_B, 70 - i * 14));
                g2.fill(Ui.rr(cx - lw / 2, ly, lw, 2, 1));
            }
            // the horizon line across the main area, glowing
            for (int i = 4; i >= 1; i--) {
                g2.setColor(Ui.alpha(Ui.HORIZON, 22 / i));
                g2.fillRect(left, Math.round(hy) - i * 2, mw, i * 4);
            }
            g2.setColor(Ui.HORIZON);
            g2.fillRect(left, Math.round(hy), mw, 1);
            g2.dispose();
        }
    }

    /** Main area: the Horizon sky shows through (see Sky); an optional custom background image fades over it. */
    private final class Backdrop extends JPanel {
        Backdrop() { super(new BorderLayout()); setOpaque(false); }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int w = getWidth(), h = getHeight();
            if (backdrop != null && !settings.backgroundImage.isEmpty()) {
                double s = Math.max(w / (double) backdrop.getWidth(), h / (double) backdrop.getHeight());
                int iw = (int) (backdrop.getWidth() * s), ih = (int) (backdrop.getHeight() * s);
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.22f));   // a hint of the picture over the sky
                g2.drawImage(backdrop, (w - iw) / 2, (h - ih) / 2, iw, ih, null);
                g2.setComposite(AlphaComposite.SrcOver);
            }
            g2.dispose();
        }
    }

    // ------------------------------------------------------------------ sidebar

    // ------------------------------------------------------------------ top bar

    private final class Topbar extends JPanel {
        private final JLabel where = Ui.label("", Ui.MEDIUM, 13.5f, Ui.TEXT);
        private final JLabel detail = Ui.label("", Ui.REGULAR, 13.5f, Ui.MUTED);
        private final JLabel state = Ui.label("", Ui.REGULAR, 12.5f, Ui.MUTED);
        private final Ui.Button play;

        Topbar() {
            super(new BorderLayout());
            setOpaque(false);
            setPreferredSize(new Dimension(600, TOPBAR_H));
            Ui.Row left = new Ui.Row(0);
            left.setBorder(new EmptyBorder(0, 28, 0, 0));
            left.add(where);
            left.add(detail);
            Ui.Row right = new Ui.Row(16);
            right.setBorder(new EmptyBorder(0, 0, 0, 20));
            right.add(state);
            play = new Ui.Button("Play", Icons.PLAY.size(12), Ui.Button.PRIMARY, 30, new Runnable() { public void run() { play(); } });
            right.add(play);
            add(left, BorderLayout.WEST);
            add(right, BorderLayout.EAST);
            makeDraggable(this);
        }

        void refresh() {
            Instance in = selected();
            where.setText(in == null ? "" : in.name);
            detail.setText(in == null ? "" : "  ·  " + in.label() + "  ·  " + in.modCount() + " mods");
            String s = status;
            state.setText(s.length() > 70 ? s.substring(0, 69) + "…" : s);
            state.setForeground(statusColor);
            play.setText(playLabel());
            play.setEnabled(!launching && !running);
            revalidate();
            repaint();
        }

        @Override protected void paintComponent(Graphics g) {
            g.setColor(Ui.SIDEBAR);                     // glass, like the sidebar
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setColor(Ui.BORDER);
            g.fillRect(0, getHeight() - 1, getWidth(), 1);
        }
    }

    private void makeDraggable(final JComponent c) {
        MouseAdapter drag = new MouseAdapter() {
            Point start;
            @Override public void mousePressed(MouseEvent e) { start = e.getPoint(); }
            @Override public void mouseDragged(MouseEvent e) {
                if (start == null || frame == null || (frame.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0) return;
                Point p = e.getLocationOnScreen();
                Point offset = SwingUtilities.convertPoint(c, start, frame.getRootPane());
                frame.setLocation(p.x - offset.x, p.y - offset.y);
            }
        };
        c.addMouseListener(drag);
        c.addMouseMotionListener(drag);
    }

    // ------------------------------------------------------------------ headless preview

    /** Renders every page at 2x to PNG files, to check the design without a display. */
    static void renderPreview(final Paths paths, final Settings settings, final Instances instances, final File dir) throws Exception {
        dir.mkdirs();
        final LauncherWindow[] w = new LauncherWindow[1];
        SwingUtilities.invokeAndWait(new Runnable() { public void run() { w[0] = new LauncherWindow(paths, settings, instances); } });
        final String[] names = {"home", "instances", "browse", "instance", "settings", "console"};
        for (final String n : names) {
            SwingUtilities.invokeAndWait(new Runnable() { public void run() { w[0].show(n); layout(w[0].root, 1320, 840); } });
            Thread.sleep(n.equals("browse") || n.equals("home") ? 4000 : 600);
            SwingUtilities.invokeAndWait(new Runnable() {
                public void run() {
                    try {
                        layout(w[0].root, 1320, 840);
                        BufferedImage img = new BufferedImage(1320 * 2, 840 * 2, BufferedImage.TYPE_INT_ARGB);
                        Graphics2D g = img.createGraphics();
                        g.scale(2, 2);
                        w[0].root.printAll(g);
                        g.dispose();
                        ImageIO.write(img, "png", new File(dir, "launcher-" + n + ".png"));
                    } catch (Exception e) { throw new RuntimeException(e); }
                }
            });
        }
    }

    private static void layout(Container c, int width, int height) {
        c.setSize(width, height);
        for (int i = 0; i < 4; i++) layoutAll(c); // Para / Grid settle their heights over a few passes
    }

    private static void layoutAll(Container c) {
        c.doLayout();
        for (Component child : c.getComponents()) if (child instanceof Container) layoutAll((Container) child);
    }
}
