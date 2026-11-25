package com.vortexclient.launcher;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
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
    static final String VERSION = "0.4.0";
    static final int SIDEBAR_W = 248, TOPBAR_H = 52;

    final Paths paths;
    final Settings settings;
    final Instances instances;
    JFrame frame;

    final JPanel root;
    private final Sidebar sidebar;
    private final Topbar topbar;
    private final CardLayout cards = new CardLayout();
    private final JPanel pages = new JPanel(cards);
    final HomePage home;
    final BrowsePage browse;
    final InstancePage instancePage;
    final SettingsPage settingsPage;
    final ConsolePage consolePage;
    String page = "home";

    volatile boolean launching, running;
    private String status = "Ready";
    private Color statusColor = Ui.MUTED;
    final List<String[]> activity = new ArrayList<String[]>(); // {time, text}
    BufferedImage backdrop;
    final List<BufferedImage> covers = new ArrayList<BufferedImage>();

    final ExecutorService jobs = Executors.newFixedThreadPool(3, new ThreadFactory() {
        public Thread newThread(Runnable r) { Thread t = new Thread(r, "vortex-job"); t.setDaemon(true); return t; }
    });

    final Installer.Log log = new Installer.Log() {
        public void line(final String s) {
            SwingUtilities.invokeLater(new Runnable() {
                public void run() { onLog(s); }
            });
        }
    };

    static void open(final Paths paths, final Settings settings, final Instances instances) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() { new LauncherWindow(paths, settings, instances).showFrame(); }
        });
    }

    LauncherWindow(Paths paths, Settings settings, Instances instances) {
        this.paths = paths;
        this.settings = settings;
        this.instances = instances;
        Ui.applyTheme(Ui.resolveTheme(settings.theme));
        Ui.Images.cacheDir = paths.cache;
        loadArtwork();

        root = new Sky();
        sidebar = new Sidebar();
        topbar = new Topbar();
        home = new HomePage(this);
        browse = new BrowsePage(this);
        instancePage = new InstancePage(this);
        settingsPage = new SettingsPage(this);
        consolePage = new ConsolePage(this);

        pages.setOpaque(false);
        pages.add(home, "home");
        pages.add(browse, "browse");
        pages.add(instancePage, "instance");
        pages.add(settingsPage, "settings");
        pages.add(consolePage, "console");

        JPanel main = new Backdrop();
        main.add(topbar, BorderLayout.NORTH);
        main.add(pages, BorderLayout.CENTER);
        root.add(sidebar, BorderLayout.WEST);
        root.add(main, BorderLayout.CENTER);

        if (instances.get(settings.selectedInstance) != null) settings.selectedInstance = selected().id;
        refresh();
        show("home");
        log.line("Sun Client " + VERSION + " — data folder: " + paths.base);
        if (settings.javaPath.isEmpty()) log.line("No Java 8 found yet. Install Azul Zulu 8 or pick one in Settings.");
    }

    private void showFrame() {
        frame = new JFrame("Sun Client");
        JRootPane rp = frame.getRootPane();
        rp.putClientProperty("apple.awt.fullWindowContent", Boolean.TRUE);
        rp.putClientProperty("apple.awt.transparentTitleBar", Boolean.TRUE);
        rp.putClientProperty("apple.awt.windowTitleVisible", Boolean.FALSE);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.getContentPane().setBackground(Ui.BG);
        frame.setContentPane(root);
        frame.setMinimumSize(new Dimension(1080, 680));
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setSize(Math.min(1320, screen.width - 80), Math.min(840, screen.height - 60));
        frame.setLocationRelativeTo(null);
        setDockIcon();
        frame.addWindowFocusListener(new java.awt.event.WindowAdapter() {
            @Override public void windowGainedFocus(java.awt.event.WindowEvent e) {
                if ("Auto".equals(settings.theme) && !Ui.resolveTheme("Auto").equals(Ui.theme)) applyTheme();
            }
        });
        frame.setVisible(true);
        finishDefaultSetup();
    }

    /** Installs the mods of the default "Max FPS" instance (first start), in the background. */
    private void finishDefaultSetup() {
        for (final Instance in : instances.all()) {
            if (!in.setupPending) continue;
            setStatus("Setting up " + in.name + " for max FPS…", Ui.MUTED);
            job(new Job() {
                public void run() throws Exception {
                    for (String[] m : Instances.templateMods()) {
                        if ("optifine".equals(m[0])) {
                            java.io.File jar = Addons.downloadedOptifine();      // otherwise "Install OptiFine" stays on the home page
                            if (jar != null) Addons.installOptifine(in, jar);
                            continue;
                        }
                        if (in.has(m[0])) continue;
                        log.line("Installing " + m[2] + " into " + in.name + "…");
                        Modrinth.install(Modrinth.project(m[1] != null ? m[1] : m[0]), in, log);
                    }
                    in.setupPending = false;
                    in.save();
                }
            }, new java.util.function.Consumer<Exception>() {
                public void accept(Exception e) {
                    // offline: try again next start
                    setStatus(e == null ? in.name + " is ready" : "Couldn't download " + in.name + "'s mods. Will retry next start.", e == null ? Ui.ACCENT : Ui.RED);
                    refresh();
                }
            });
        }
    }

    /** True where the window content runs under a transparent title bar (macOS, Java 12+). */
    static boolean unifiedTitleBar() {
        if (!Platform.isMac()) return false;
        String v = System.getProperty("java.specification.version", "1.8");
        try { return !v.startsWith("1.") && Integer.parseInt(v.split("\\.")[0]) >= 12; } catch (Exception e) { return false; }
    }

    /** The app icon (also written to the .app bundle by {@code --write-icon}). */
    static BufferedImage renderIcon(int size) {
        BufferedImage icon = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = Ui.smooth(icon.getGraphics());
        g.scale(size / 512.0, size / 512.0);
        Shape tile = Ui.rr(50, 50, 412, 412, 92);
        // a dusk sky: navy to coral, the sun half risen on a glowing horizon (fixed colours, whatever the theme)
        g.setPaint(new LinearGradientPaint(0, 50, 0, 462, new float[]{0f, 0.5f, 0.7f, 1f},
                new Color[]{new Color(0x0C1630), new Color(0x2B2A55), new Color(0x8C4366), new Color(0xE9805E)}));
        g.fill(tile);
        g.setClip(tile);
        g.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Float(256, 300), 230, new float[]{0f, 1f},
                new Color[]{new Color(255, 190, 120, 120), new Color(255, 120, 90, 0)}));
        g.fillRect(0, 0, 512, 512);
        g.setColor(new Color(0x120E22));
        g.fillRect(50, 300, 412, 162);
        g.setClip(Ui.rr(50, 50, 412, 250, 0));
        g.setPaint(new GradientPaint(0, 190, new Color(0xFFD27A), 0, 300, new Color(0xFF7A5A)));
        g.fill(new java.awt.geom.Ellipse2D.Float(146, 190, 220, 220));
        g.setClip(tile);
        g.setColor(new Color(255, 190, 150, 70));
        g.fillRect(50, 292, 412, 16);
        g.setColor(new Color(0xFFB48A));
        g.fillRect(50, 298, 412, 5);
        int[][] refl = {{176, 330, 160}, {206, 356, 100}, {231, 380, 50}};
        for (int i = 0; i < refl.length; i++) {
            g.setColor(new Color(255, 150, 110, 150 - i * 40));
            g.fill(Ui.rr(refl[i][0], refl[i][1], refl[i][2], 7, 3.5));
        }
        g.setClip(null);
        g.setColor(new Color(255, 255, 255, 30));
        g.setStroke(new BasicStroke(4));
        g.draw(Ui.rr(52, 52, 408, 408, 90));
        g.dispose();
        return icon;
    }

    private void setDockIcon() {
        BufferedImage icon = renderIcon(512);
        frame.setIconImage(icon);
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

    void select(Instance in) {
        if (in == null) return;
        settings.selectedInstance = in.id;
        settings.save();
        refresh();
    }

    /** Rebuilds everything that shows instance data. */
    void refresh() {
        sidebar.rebuild();
        topbar.refresh();
        home.rebuild();
        instancePage.rebuild();
        browse.refreshTargets();
    }

    /** Re-reads the theme setting and repaints everything in the new colours. */
    void applyTheme() {
        Ui.applyTheme(Ui.resolveTheme(settings.theme));
        refresh();
        if (frame != null) {
            frame.getContentPane().setBackground(Ui.BG);
            frame.repaint();
        }
    }

    void show(String name) {
        page = name;
        cards.show(pages, name);
        sidebar.highlight();
        if (name.equals("instance")) instancePage.rebuild();
        if (name.equals("browse")) browse.ensureLoaded();
    }

    void openInstance(Instance in) {
        select(in);
        show("instance");
    }

    void setStatus(String s, Color c) {
        status = s;
        statusColor = c;
        topbar.refresh();
        home.setStatus(s, c);
    }

    private void onLog(String s) {
        consolePage.append(s);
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

    void play() {
        if (launching || running) return;
        final Instance instance = selected();
        if (instance == null) return;
        String problem = Main.validate(settings);
        if (problem != null) {
            setStatus(problem, Ui.RED);
            if (problem.contains("Java")) show("settings");
            return;
        }
        settings.save();
        launching = true;
        setStatus("Preparing " + instance.name + "…", Ui.MUTED);
        refreshPlayButtons();
        Thread t = new Thread(new Runnable() {
            public void run() {
                int code = -1;
                try {
                    Platform.JavaInfo info = Platform.inspect(settings.runtimeJava());
                    log.line("Using " + info);
                    if (!info.isJava8()) throw new IllegalStateException("Forge 1.8.9 needs Java 8, this is Java " + info.version);
                    Addons.installBundledMod(instance, log);
                    Installer.Result result = new Installer(paths, log).install(info);
                    code = GameLauncher.run(paths, result, settings, instance, log, new Runnable() {
                        public void run() {
                            SwingUtilities.invokeLater(new Runnable() {
                                public void run() {
                                    launching = false;
                                    running = true;
                                    setStatus("Playing " + instance.name, Ui.ACCENT);
                                    refreshPlayButtons();
                                    if (settings.hideWhilePlaying && frame != null) frame.setVisible(false);
                                }
                            });
                        }
                    });
                } catch (Exception ex) {
                    log.line("ERROR: " + ex.getMessage());
                }
                final int exit = code;
                SwingUtilities.invokeLater(new Runnable() {
                    public void run() {
                        launching = false;
                        running = false;
                        refreshPlayButtons();
                        if (frame != null) { frame.setVisible(true); frame.toFront(); }
                        if (exit == 0) setStatus("Thanks for playing.", Ui.MUTED);
                        else {
                            setStatus(exit == -1 ? "Couldn't start the game. See Console." : "Game crashed (exit " + exit + "). See Console.", Ui.RED);
                            show("console");
                        }
                        refresh();
                    }
                });
            }
        }, "vortex-launch");
        t.start();
    }

    String playLabel() { return launching ? "Launching…" : running ? "Playing" : "Play"; }

    void refreshPlayButtons() {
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

    void createInstance() {
        String name = Dialogs.prompt(frame, "New instance", "Each instance has its own mods, resource packs, worlds and settings.",
                "Instance " + (instances.all().size() + 1), "Create");
        if (name == null) return;
        Instance in = instances.create(name);
        openInstance(in);
        log.line("Created instance " + in.name + ".");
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
        covers.clear();
        File jar = paths.clientJar();
        if (jar.isFile()) {
            try (ZipFile z = new ZipFile(jar)) {
                for (int i : new int[]{0, 1, 2, 3, 5}) {
                    ZipEntry e = z.getEntry("assets/minecraft/textures/gui/title/background/panorama_" + i + ".png");
                    if (e == null) continue;
                    try (InputStream in = z.getInputStream(e)) {
                        BufferedImage img = ImageIO.read(in);
                        if (img != null) covers.add(Ui.Images.blur(Ui.Images.resize(img, 512, 512), 2));
                    }
                }
            } catch (Exception ignored) {}
        }
        backdrop = null;
        if (settings.backgroundImage != null && !settings.backgroundImage.isEmpty()) {
            try { backdrop = ImageIO.read(new File(settings.backgroundImage)); } catch (Exception ignored) {}
        }
        if (backdrop == null && covers.size() > 1) backdrop = covers.get(1);
    }

    void reloadArtwork() {
        loadArtwork();
        root.repaint();
    }

    BufferedImage coverFor(String key) {
        if (covers.isEmpty()) return null;
        return covers.get(Math.abs(key.hashCode()) % covers.size());
    }

    /**
     * The whole window's background, Sun Client's "Horizon": a sky gradient, one glowing horizon line across the
     * main area with the sun half-risen behind it, and a calmer band below. Sunrise / Sunset colours from Ui.
     */
    private final class Sky extends JPanel {
        Sky() { super(new BorderLayout()); setOpaque(true); }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int w = getWidth(), h = getHeight();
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

    private final class Sidebar extends JPanel {
        private final Ui.ScrollCol top = new Ui.ScrollCol(0, unifiedTitleBar() ? 46 : 20, 14, 12, 14);
        private final Map<String, Ui.NavItem> nav = new LinkedHashMap<String, Ui.NavItem>();
        private final Map<String, Ui.NavItem> instanceItems = new LinkedHashMap<String, Ui.NavItem>();
        private final Ui.Col instanceList = new Ui.Col(2);
        private final JLabel name = Ui.label("", Ui.MEDIUM, 14f, Ui.TEXT);
        private final Ui.Avatar avatar = new Ui.Avatar("", 34);
        private final Ui.Field search;

        Sidebar() {
            super(new BorderLayout());
            setOpaque(false);
            setPreferredSize(new Dimension(SIDEBAR_W, 600));

            JComponent logo = new JComponent() {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D g2 = Ui.smooth(g);
                    Ui.paintLogo(g2, 2, 3, 22, Ui.TEXT);
                    g2.setFont(Ui.display(2, 15.5f));
                    g2.setColor(Ui.TEXT);
                    Ui.textMid(g2, "Sun Client", 34, 14);
                    g2.setFont(Ui.font(Ui.REGULAR, 12f));
                    g2.setColor(Ui.FAINT);
                    String v = "v" + VERSION;
                    Ui.textMid(g2, v, getWidth() - 4 - g2.getFontMetrics().stringWidth(v), 14.5f);
                    g2.dispose();
                }
            };
            logo.setPreferredSize(new Dimension(200, 28));
            makeDraggable(logo);
            top.add(logo);
            top.add(Ui.gap(18));

            search = new Ui.Field("", "Search mods…", Icons.SEARCH);
            search.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    browse.searchFor(search.getText());
                    search.setText("");
                    LauncherWindow.this.show("browse");
                }
            });
            top.add(search);
            top.add(Ui.gap(22));
            top.add(Ui.caption("Navigate"));
            top.add(Ui.gap(6));
            navItem("home", "Home", Icons.HOME);
            navItem("browse", "Browse", Icons.COMPASS);
            navItem("settings", "Settings", Icons.SLIDERS);
            navItem("console", "Console", Icons.TERMINAL);
            top.add(Ui.gap(22));
            top.add(Ui.caption("Instances"));
            top.add(Ui.gap(6));
            top.add(instanceList);
            top.add(Ui.gap(4));
            Ui.Row add = new Ui.Row(0);
            add.add(Ui.flex(new Ui.Link("New instance", Icons.PLUS.size(15), 13.5f, new Runnable() {
                public void run() { createInstance(); }
            })));
            add.setBorder(new EmptyBorder(0, 10, 0, 6));
            JLabel arrow = new JLabel(Icons.ARROW_RIGHT.size(15).tint(Ui.FAINT));
            add.add(arrow);
            top.add(add);

            JScrollPane sc = Ui.scroll(top);
            add(sc, BorderLayout.CENTER);

            Ui.Col bottom = new Ui.Col(2, 8, 18, 0, 14);
            bottom.add(Ui.natural(new Ui.Link("Open instance folder", Icons.FOLDER.size(14), 12.5f, new Runnable() {
                public void run() { openFolder(selected().dir); }
            })));
            bottom.add(Ui.natural(new Ui.Link("Install OptiFine", Icons.EXTERNAL.size(14), 12.5f, new Runnable() {
                public void run() { installOptifine(selected()); }
            })));
            bottom.add(Ui.natural(new Ui.Link("Modrinth.com", Icons.EXTERNAL.size(14), 12.5f, new Runnable() {
                public void run() { browseUrl("https://modrinth.com/mods?v=1.8.9&g=categories:forge"); }
            })));
            bottom.add(Ui.gap(10));

            JComponent profile = new Ui.Hover() {
                {
                    setLayout(new BorderLayout());
                    action = new Runnable() { public void run() { LauncherWindow.this.show("settings"); } };
                }
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D g2 = Ui.smooth(g);
                    g2.setColor(Ui.BORDER);
                    g2.fillRect(0, 0, getWidth(), 1);
                    if (hover) { g2.setColor(Ui.alpha(Color.WHITE, 5)); g2.fillRect(0, 1, getWidth(), getHeight()); }
                    g2.dispose();
                }
            };
            Ui.Row pr = new Ui.Row(12);
            pr.setBorder(new EmptyBorder(14, 18, 14, 14));
            pr.add(avatar);
            Ui.Col who = new Ui.Col(1);
            who.add(name);
            who.add(Ui.label("Offline account", Ui.MEDIUM, 12f, Ui.GOLD));
            pr.add(Ui.flex(who));
            profile.add(pr);
            JPanel south = new JPanel(new BorderLayout());
            south.setOpaque(false);
            south.add(bottom, BorderLayout.NORTH);
            south.add(profile, BorderLayout.SOUTH);
            add(south, BorderLayout.SOUTH);
        }

        private void navItem(final String key, String text, Icons.Glyph icon) {
            Ui.NavItem item = new Ui.NavItem(text, icon, new Runnable() { public void run() { LauncherWindow.this.show(key); } });
            nav.put(key, item);
            top.add(item);
            top.add(Ui.gap(2));
        }

        void rebuild() {
            instanceList.removeAll();
            instanceItems.clear();
            for (final Instance in : instances.all()) {
                Ui.NavItem item = new Ui.NavItem(in.name, Icons.BOX, new Runnable() { public void run() { openInstance(in); } });
                item.trailing = String.valueOf(in.modCount());
                if (in.id.equals(settings.selectedInstance)) item.dot = Ui.ACCENT;
                instanceItems.put(in.id, item);
                instanceList.add(item);
            }
            name.setText(settings.username);
            avatar.name = settings.username;
            avatar.repaint();
            highlight();
            revalidate();
            repaint();
        }

        void highlight() {
            for (Map.Entry<String, Ui.NavItem> e : nav.entrySet()) e.getValue().setSelected(e.getKey().equals(page));
            for (Map.Entry<String, Ui.NavItem> e : instanceItems.entrySet()) {
                e.getValue().setSelected(page.equals("instance") && e.getKey().equals(settings.selectedInstance));
            }
        }

        @Override protected void paintComponent(Graphics g) {
            g.setColor(Ui.SIDEBAR);
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setColor(Ui.BORDER);
            g.fillRect(getWidth() - 1, 0, 1, getHeight());
        }
    }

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
            detail.setText(in == null ? "" : "  ·  Forge " + Installer.MC_VERSION + "  ·  " + in.modCount() + " mods");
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
        final String[] names = {"home", "browse", "instance", "settings", "console"};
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
