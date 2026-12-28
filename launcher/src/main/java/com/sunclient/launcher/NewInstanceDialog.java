package com.sunclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.function.IntConsumer;

/**
 * "New instance": a frosted overlay with a card that walks through two quick choices. First how to start
 * (Solar preset, Modrinth modpack, CurseForge modpack, empty), then the details (preset, name, memory).
 * Every step slides in with a short stagger.
 */
final class NewInstanceDialog extends JComponent {
    private static final int[] MEMORY = {0, 2048, 3072, 4096, 6144, 8192};
    private static final String[] MEMORY_LABELS = {"Launcher default", "2 GB", "3 GB", "4 GB", "6 GB", "8 GB"};

    private final LauncherWindow app;
    private final Anim.Value open;
    private final Card card = new Card();
    private final Stagger content = new Stagger();
    private BufferedImage frost;
    private boolean closing;

    private int step;                 // 0 = how, 1 = preset, 2 = empty
    private int presetIndex = 0;
    /** The Minecraft version the new instance is for (starts as the launcher's picked version). */
    private GameVersion version;

    private java.util.List<SolarPresets.Preset> presets() { return SolarPresets.list(version == null ? GameVersion.LEGACY : version); }
    private int memory = 0;
    private Ui.Field name;

    NewInstanceDialog(LauncherWindow app) {
        this.app = app;
        open = new Anim.Value(0, this);
        setLayout(null);
        setOpaque(false);
        add(card);
        card.setLayout(null);
        card.add(content);
        addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { if (!card.getBounds().contains(e.getPoint())) close(); }
        });
        addMouseMotionListener(new MouseMotionAdapter() {});            // swallow hover for what's underneath
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close");
        getActionMap().put("close", new AbstractAction() { public void actionPerformed(ActionEvent e) { close(); } });
    }

    void open() {
        version = app.version();
        JLayeredPane lp = app.frame.getLayeredPane();
        setBounds(0, 0, lp.getWidth(), lp.getHeight());
        frost = frosted(app.frame.getRootPane());
        lp.add(this, JLayeredPane.MODAL_LAYER);
        app.dialog = this;
        showStep(0);
        open.to(1, 380);
        Anim.run(now -> { card.repaint(); return open.get() < 0.999f; });
        if (app.tour != null) app.tour.event("dialog:open");
        lp.revalidate();
    }

    void close() {
        if (closing) return;
        closing = true;
        open.to(0, 240);
        final long end = System.currentTimeMillis() + 260;
        Anim.run(now -> {
            repaint();
            if (now < end) return true;
            Container p = getParent();
            if (p != null) { p.remove(this); p.repaint(); }
            if (app.dialog == this) app.dialog = null;
            if (app.tour != null) app.tour.event("dialog:close");
            return false;
        });
    }

    /** Where a step's control is (for the tour), in this component's coordinates. */
    Rectangle part(String id) {
        for (Component c : content.getComponents()) {
            if (id.equals(((JComponent) c).getClientProperty("part")))
                return SwingUtilities.convertRectangle(content, c.getBounds(), this);
        }
        return null;
    }

    int step() { return step; }

    /** Picks the Minecraft version (picture test). */
    void pickVersion(String id) { version = GameVersion.of(id); presetIndex = 0; showStep(0); }

    /** Jumps to a step (0 how, 1 presets, 2 empty). */
    void choose(int s) { showStep(s); }

    // ------------------------------------------------------------------ steps

    private void showStep(int s) {
        step = s;
        content.removeAll();
        if (s == 0) buildHow();
        else buildDetails(s == 1);
        doLayout();
        content.restart();
        if (app.tour != null) app.tour.event("dialog:step" + s);
    }

    private void buildHow() {
        content.add(tag(new Title("New instance", "For Minecraft " + version.id + " (" + version.defaultLoader() + "). You can change everything later."), "title"));
        int vsel = GameVersion.main().length;
        String[] names = new String[GameVersion.main().length + 1];
        for (int i = 0; i < GameVersion.main().length; i++) { names[i] = GameVersion.main()[i].id; if (GameVersion.main()[i] == version) vsel = i; }
        // the last segment: any other release from Mojang's list (vanilla), like the vanilla launcher's version picker
        names[GameVersion.main().length] = version.plain() ? version.id + Segmented.MORE : "More" + Segmented.MORE;
        final Segmented[] seg = new Segmented[1];
        seg[0] = new Segmented(names, vsel, i -> {
            if (i < GameVersion.main().length) { version = GameVersion.main()[i]; presetIndex = 0; showStep(0); return; }
            pickOtherVersion(seg[0]);
        });
        content.add(tag(seg[0], "version"));
        if (version.plain()) {
            final String vid = version.id;
            if (GameVersion.fabricSupported(vid))
                content.add(tag(new Choice(Icons.LAYERS, "Fabric " + vid, "Minecraft " + vid
                        + " with Fabric Loader and Fabric API. Add Fabric mods from Browse.",
                        "Recommended", new Color(0xDBB98A), new Color(0x9A7B55), () -> { version = GameVersion.fabricOf(vid); showStep(2); }), "fabric"));
            content.add(tag(new Choice(Icons.BOX, "Vanilla " + vid, "Plain Minecraft " + vid
                    + ". Sun Client has no Solar build for this version, so it plays as Mojang ships it.",
                    null, new Color(0x7A8BA8), new Color(0x4A5670), () -> { version = GameVersion.vanilla(vid); showStep(2); }), "empty"));
            return;
        }
        content.add(tag(new Choice(Icons.SPARK, "Solar preset", "Ready in seconds. Solar mods already set up for how you play.",
                "Recommended", new Color(0xFFB347), new Color(0xFF5E7E), () -> showStep(1)), "preset"));
        content.add(tag(new Choice(Icons.COMPASS, "Modrinth modpack", "Pick a " + version.defaultLoader() + " " + version.id + " modpack. It becomes its own instance.",
                null, new Color(0x34C759), new Color(0x1BA48A), () -> modpack(false)), "modrinth"));
        content.add(tag(new Choice(Icons.LAYERS, "CurseForge modpack", "The CurseForge catalogue (needs your free API key in Settings).",
                null, new Color(0xFF7A3D), new Color(0xE0433A), () -> modpack(true)), "curseforge"));
        content.add(tag(new Choice(Icons.BOX, "Empty instance", "Just " + version.defaultLoader() + " and Solar. Add mods, packs and shaders yourself.",
                null, new Color(0x7A8BA8), new Color(0x4A5670), () -> showStep(2)), "empty"));
    }

    /** Loads Mojang's release list off the UI thread, then shows it under the version switch. */
    private void pickOtherVersion(final Segmented anchor) {
        new Thread(() -> {
            try {
                final java.util.List<VersionManifest.Entry> releases = VersionManifest.releases(app.paths);
                SwingUtilities.invokeLater(() -> Widgets.minecraftVersionMenu(anchor, releases, version.id, id -> {
                    version = GameVersion.of(id);
                    presetIndex = 0;
                    showStep(0);
                }));
            } catch (Exception e) {
                SwingUtilities.invokeLater(() -> app.setStatus(e.getMessage(), Ui.RED));
            }
        }, "versions").start();
    }

    private void buildDetails(boolean preset) {
        content.add(tag(new Ui.Button("Back", Icons.ARROW_LEFT.size(13), Ui.Button.GHOST, 30, () -> showStep(0)), "back"));
        content.add(tag(new Title(preset ? "Pick a preset" : "Empty instance",
                preset ? (version.modern() ? "Each one starts from Max FPS (Sodium and friends) and sets up Solar mods and a HUD for a kit."
                        : "Each one starts from Max FPS and sets up Solar mods for a style of play.")
                        : version.plainFabric ? "Minecraft " + version.id + " with Fabric Loader and Fabric API. Everything downloads as soon as you create it."
                        : version.vanilla() ? "Plain Minecraft " + version.id + ". The game downloads as soon as you create it."
                        : version.defaultLoader() + " " + version.id + " with Solar mods built in" + (version.modern() ? " and Fabric API." : ".") + " Nothing else, until you add it."), "title"));
        if (preset) {
            for (int i = 0; i < presets().size(); i++) content.add(tag(new PresetCard(i), "card" + i));
            content.add(tag(new About(), "about"));
        }
        name = new Ui.Field(defaultName(), "Name", null);
        name.addActionListener(e -> create());
        content.add(tag(name, "name"));
        int sel = 0;
        for (int i = 0; i < MEMORY.length; i++) if (MEMORY[i] == memory) sel = i;
        content.add(tag(new Ui.Select("Memory", MEMORY_LABELS, sel, new IntConsumer() {
            public void accept(int i) { memory = MEMORY[i]; if (app.tour != null) app.tour.event("dialog:memory"); }
        }), "memory"));
        content.add(tag(new Ui.Button("Create instance", Icons.ARROW_RIGHT.size(13), Ui.Button.PRIMARY, 40, this::create), "create"));
        SwingUtilities.invokeLater(() -> { if (name != null) name.requestFocusInWindow(); name.selectAll(); });
    }

    private String defaultName() {
        String base = step == 1 ? presets().get(presetIndex).name : "My instance";
        String n = base;
        for (int k = 2; taken(n); k++) n = base + " " + k;
        return n;
    }

    private boolean taken(String n) {
        for (Instance in : app.instances.all()) if (in.name.equalsIgnoreCase(n)) return true;
        return false;
    }

    private void modpack(boolean curseforge) {
        close();
        if (version != app.version()) app.selectVersion(version);
        app.browse.browseFor(null, Modrinth.Kind.MODPACK, curseforge);
        app.show("browse");
        app.setStatus("Pick a modpack. Installing one makes a new instance.", Ui.MUTED);
    }

    private void create() {
        String n = name.getText().trim();
        if (n.isEmpty()) n = defaultName();
        Instance in;
        if (step == 1) {
            SolarPresets.Preset p = presets().get(presetIndex);
            in = "Max FPS".equals(p.name) ? app.instances.fromTemplate(version, null, n) : app.instances.fromTemplate(version, p, n);
            in.recommended = false;
            if ("Max FPS".equals(p.name)) in.preset = p.name;
        } else {
            in = app.instances.create(n, version);
            if (version.fabric()) {                              // empty modern instances still need Fabric API
                in.setupPending = true;
                in.preset = "Empty";
            }
        }
        in.memoryMb = memory;
        in.save();
        app.log.line("Created instance " + in.name + (in.preset.isEmpty() ? "" : " from the " + in.preset + " preset") + ".");
        close();
        app.select(in);
        app.finishDefaultSetup();
        app.openInstance(in);
        if (app.tour != null) app.tour.event("created");
    }

    private static JComponent tag(JComponent c, String part) { c.putClientProperty("part", part); return c; }

    // ------------------------------------------------------------------ layout + paint

    @Override public void doLayout() {
        Container p = getParent();
        if (p != null && (getWidth() != p.getWidth() || getHeight() != p.getHeight())) setBounds(0, 0, p.getWidth(), p.getHeight());
        int cw = Math.min(step == 1 && presets().size() > 5 ? 940 : 860, getWidth() - 80);
        int ch = Math.min(step == 1 ? (presets().size() > 5 ? 640 : 560) : step == 2 ? 400 : version.plain() ? 380 : 530, getHeight() - 60);
        card.setBounds((getWidth() - cw) / 2, (getHeight() - ch) / 2, cw, ch);
        content.setBounds(0, 0, cw, ch);
        int pad = 40, x = pad, w = cw - pad * 2, y = pad;
        for (Component c : content.getComponents()) {
            String part = (String) ((JComponent) c).getClientProperty("part");
            if (part.equals("back")) { c.setBounds(pad - 12, 18, c.getPreferredSize().width, 30); }
        }
        if (step != 0) y += 22;
        Component title = find("title");
        title.setBounds(x, y, w, 64);
        Component vs = find("version");
        if (step == 0 && vs instanceof Segmented) {
            Dimension d = vs.getPreferredSize();
            vs.setBounds(x + w - d.width, y + 4, d.width, d.height);
        }
        y += 84;
        if (step == 0) {
            java.util.List<Component> tiles = new java.util.ArrayList<Component>();
            for (Component c : content.getComponents()) if (c instanceof Choice) tiles.add(c);
            if (tiles.isEmpty()) return;
            int cols = Math.min(2, tiles.size()), rows = (tiles.size() + 1) / 2;
            int tw = (w - 16 * (cols - 1)) / cols, th = (ch - y - pad - 16 * (rows - 1)) / rows;
            for (int i = 0; i < tiles.size(); i++) tiles.get(i).setBounds(x + (i % cols) * (tw + 16), y + (i / cols) * (th + 16), tw, th);
            return;
        }
        if (step == 1) {
            int n = presets().size(), gap = 12, cols = n <= 5 ? n : (n + 1) / 2, rows = (n + cols - 1) / cols;
            int pw = (w - gap * (cols - 1)) / cols, ph = rows == 1 ? 196 : 132;
            for (int i = 0; i < n; i++) find("card" + i).setBounds(x + (i % cols) * (pw + gap), y + (i / cols) * (ph + gap), pw, ph);
            y += rows * ph + (rows - 1) * gap + 16;
            find("about").setBounds(x, y, w, 58);
            y += 74;
        }
        int bottom = ch - pad - 40;
        Component create = find("create");
        int bw = create.getPreferredSize().width;
        create.setBounds(x + w - bw, bottom, bw, 40);
        find("memory").setBounds(x + w - bw - 16 - 250, bottom + 2, 250, 36);
        find("name").setBounds(x, bottom + 2, w - bw - 16 - 250 - 16, 36);
    }

    private Component find(String part) {
        for (Component c : content.getComponents()) if (part.equals(((JComponent) c).getClientProperty("part"))) return c;
        return new JPanel();
    }

    @Override protected void paintComponent(Graphics g) {
        Graphics2D g2 = Ui.smooth(g);
        float t = open.get();
        if (frost != null) {
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Anim.clamp(t)));
            Ui.blit(g2, frost, 0, 0);
        }
        g2.setComposite(AlphaComposite.SrcOver);
        g2.setColor(new Color(0, 0, 0, (int) ((Ui.LIGHT ? 60 : 110) * Anim.clamp(t))));
        g2.fillRect(0, 0, getWidth(), getHeight());
        Rectangle c = card.getBounds();
        for (int i = 1; i <= 8; i++) {                         // soft shadow under the card
            g2.setColor(new Color(0, 0, 0, (int) (9 * Anim.clamp(t))));
            g2.fill(Ui.rr(c.x - i * 2, c.y - i + 14 + (1 - t) * 24, c.width + i * 4, c.height + i * 2, 24 + i * 2));
        }
        g2.dispose();
    }

    /** The window, blurred and scaled back up to device size once, so each frame is a plain blit. */
    private BufferedImage frosted(JComponent c) {
        BufferedImage small = blurred(c);
        BufferedImage full = Ui.layer(this, Math.max(1, c.getWidth()), Math.max(1, c.getHeight()), false);
        Graphics2D g = Ui.layerGraphics(full, this);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(small, 0, 0, c.getWidth(), c.getHeight(), null);
        g.dispose();
        return full;
    }

    private static BufferedImage blurred(JComponent c) {
        int w = Math.max(1, c.getWidth() / 6), h = Math.max(1, c.getHeight() / 6);
        BufferedImage small = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = small.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.scale(1 / 6.0, 1 / 6.0);
        c.paint(g);
        g.dispose();
        return Ui.Images.blur(small, 3);
    }

    /** The card: glass surface; its contents fade and rise with the dialog. */
    private final class Card extends JComponent {
        @Override public void paint(Graphics g) {
            float t = open.get();
            if (t < 0.01f) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Anim.clamp(t)));
            float s = 0.94f + 0.06f * Anim.outBack(t);
            g2.translate(getWidth() / 2.0, getHeight() / 2.0 + (1 - t) * 24);
            g2.scale(s, s);
            g2.translate(-getWidth() / 2.0, -getHeight() / 2.0);
            super.paint(g2);
            g2.dispose();
        }

        private BufferedImage bg;
        private String bgKey = "";

        @Override protected void paintComponent(Graphics g) {
            int w = getWidth(), h = getHeight();
            String key = w + "x" + h + Ui.theme;
            if (!key.equals(bgKey)) {
                bg = Ui.layer(this, w, h, true);
                Graphics2D cg = Ui.layerGraphics(bg, this);
                paintCard(cg, w, h);
                cg.dispose();
                bgKey = key;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            if (Math.abs(((Graphics2D) g).getTransform().getScaleX() - Ui.scale(this)) < 0.001) Ui.blit(g2, bg, 0, 0);
            else g2.drawImage(bg, 0, 0, w, h, null);           // while it scales in
            g2.dispose();
        }

        private void paintCard(Graphics2D g2, int w, int h) {
            g2.setColor(Ui.SURFACE_SOLID);
            g2.fill(Ui.rr(0, 0, w, h, 24));
            // a warm glow along the top edge, like the horizon
            g2.setPaint(new RadialGradientPaint(new Point(w / 2, -40), w * 0.6f, new float[]{0f, 1f},
                    new Color[]{Ui.alpha(Ui.SUN_B, Ui.LIGHT ? 60 : 70), Ui.alpha(Ui.SUN_B, 0)}));
            g2.fill(Ui.rr(0, 0, w, h, 24));
            Ui.hairline(g2, 0.5, 0.5, w - 1, h - 1, 24, Ui.BORDER_STRONG);
            g2.dispose();
        }
    }

    /** Children fade and rise one after another when a step appears. */
    private static final class Stagger extends JComponent {
        private long shownAt;

        void restart() {
            shownAt = System.currentTimeMillis();
            final long end = shownAt + 420 + getComponentCount() * 45L;
            Anim.run(now -> { repaint(); return now < end; });
        }

        @Override protected void paintChildren(Graphics g) {
            long now = System.currentTimeMillis();
            Rectangle clip = g.getClipBounds();
            Component[] cs = getComponents();
            for (int i = cs.length - 1; i >= 0; i--) {
                Component c = cs[i];
                if (!c.isVisible()) continue;
                Rectangle b = c.getBounds();
                if (clip != null && !clip.intersects(new Rectangle(b.x, b.y - 20, b.width, b.height + 40))) continue;
                float a = Anim.outCubic((now - shownAt - i * 45) / 360f);
                Graphics2D cg = (Graphics2D) g.create(b.x, b.y + Math.round((1 - a) * 16), b.width, b.height);
                cg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Anim.clamp(a)));
                c.paint(cg);
                cg.dispose();
            }
        }
    }

    // ------------------------------------------------------------------ pieces

    private static final class Title extends JComponent {
        final String title, sub;
        Title(String title, String sub) { this.title = title; this.sub = sub; }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            g2.setFont(Ui.display(Ui.SEMIBOLD, 30f));
            g2.setColor(Ui.TEXT);
            g2.drawString(title, 0, 30);
            g2.setFont(Ui.font(Ui.REGULAR, 14.5f));
            g2.setColor(Ui.MUTED);
            g2.drawString(sub, 0, 56);
            g2.dispose();
        }
    }

    /** A big option tile on the first step. */
    private static final class Choice extends Ui.Hover {
        final Icon icon;
        final String title, text, badge;
        final Color a, b;
        final Anim.Value lift = new Anim.Value(0, this);

        Choice(Icons.Glyph icon, String title, String text, String badge, Color a, Color b, Runnable action) {
            this.icon = icon.size(22).tint(Color.WHITE);
            this.title = title; this.text = text; this.badge = badge; this.a = a; this.b = b;
            this.action = action;
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { lift.to(1, 220); }
                @Override public void mouseExited(MouseEvent e) { lift.to(0, 260); }
            });
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int w = getWidth(), h = getHeight();
            float l = lift.get();
            g2.translate(0, -2 * l + (pressed ? 1 : 0));
            g2.setColor(Ui.mix(Ui.SURFACE_2, Ui.alpha(a, Ui.LIGHT ? 40 : 50), l * 0.5f));
            g2.fill(Ui.rr(0, 0, w, h, 18));
            g2.setPaint(new RadialGradientPaint(new Point(w, h), Math.max(w, h) * 0.9f, new float[]{0f, 1f},
                    new Color[]{Ui.alpha(b, (int) (30 + 50 * l)), Ui.alpha(b, 0)}));
            g2.fill(Ui.rr(0, 0, w, h, 18));
            Ui.hairline(g2, 0.5, 0.5, w - 1, h - 1, 18, Ui.mix(Ui.BORDER, Ui.alpha(a, 160), l));
            // icon badge
            int s = 46;
            g2.setPaint(new GradientPaint(22, 22, a, 22 + s, 22 + s, b));
            g2.fill(Ui.rr(22, 22, s, s, 14));
            icon.paintIcon(this, g2, 22 + (s - 22) / 2, 22 + (s - 22) / 2);
            if (badge != null) {
                g2.setFont(Ui.font(Ui.SEMIBOLD, 11f));
                int bw = g2.getFontMetrics().stringWidth(badge) + 18;
                g2.setColor(Ui.alpha(a, 50));
                g2.fill(Ui.rr(w - bw - 18, 24, bw, 22, 11));
                g2.setColor(Ui.LIGHT ? Ui.ACCENT_TEXT : a);
                Ui.textCentered(g2, badge, w - bw / 2f - 18, 35);
            }
            g2.setFont(Ui.display(Ui.SEMIBOLD, 18f));
            g2.setColor(Ui.TEXT);
            g2.drawString(title, 22, 22 + s + 36);
            g2.setFont(Ui.font(Ui.REGULAR, 13f));
            g2.setColor(Ui.MUTED);
            int ly = 22 + s + 60;
            for (String line : wrapText(text, g2.getFontMetrics(), w - 84)) { g2.drawString(line, 22, ly); ly += 19; }
            // arrow slides in on hover
            Icons.ARROW_RIGHT.size(16).tint(Ui.alpha(Ui.TEXT, (int) (80 + 175 * l))).paintIcon(this, g2, (int) (w - 38 + 6 * l), 22 + s + 22);
            g2.dispose();
        }
    }

    static java.util.List<String> wrapText(String text, FontMetrics fm, int width) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        StringBuilder line = new StringBuilder();
        for (String w : text.split(" ")) {
            String t = line.length() == 0 ? w : line + " " + w;
            if (fm.stringWidth(t) > width && line.length() > 0) { out.add(line.toString()); line = new StringBuilder(w); }
            else line = new StringBuilder(t);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    /** One Solar preset; click to pick it. */
    private final class PresetCard extends Ui.Hover {
        final int index;
        final Anim.Value sel, lift = new Anim.Value(0, this);

        PresetCard(int index) {
            this.index = index;
            sel = new Anim.Value(index == presetIndex ? 1 : 0, this);
            action = () -> pick(index);
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { lift.to(1, 200); }
                @Override public void mouseExited(MouseEvent e) { lift.to(0, 240); }
            });
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            SolarPresets.Preset p = presets().get(index);
            int w = getWidth(), h = getHeight();
            float s = sel.get(), l = lift.get();
            g2.translate(0, 6 - 6 * Math.max(s, l * 0.6f));
            int top = (int) (h * 0.56);
            g2.setColor(Ui.SURFACE_2);
            g2.fill(Ui.rr(0, 0, w, h - 6, 16));
            Shape clip = g2.getClip();
            g2.clip(Ui.rr(0, 0, w, h - 6, 16));
            g2.setPaint(new GradientPaint(0, 0, p.a, w, top, p.b));
            g2.fillRect(0, 0, w, top);
            // a little sun on the horizon of each card
            g2.setColor(new Color(255, 255, 255, 70));
            g2.fill(new java.awt.geom.Ellipse2D.Float(w - 46, top - 22, 44, 44));
            g2.setColor(new Color(255, 255, 255, 120));
            g2.fillRect(0, top - 1, w, 1);
            g2.setClip(clip);
            g2.setFont(Ui.display(Ui.SEMIBOLD, 17f));
            g2.setColor(Color.WHITE);
            g2.drawString(p.name, 14, 30);
            g2.setFont(Ui.font(Ui.MEDIUM, 11.5f));
            g2.setColor(new Color(255, 255, 255, 215));
            g2.drawString(Ui.ellipsize(p.tagline, g2.getFontMetrics(), w - 24), 14, 48);
            // ratings
            g2.setFont(Ui.font(Ui.MEDIUM, 11f));
            boolean compact = h < 160;
            dots(g2, "FPS", p.fps, top + (compact ? 17 : 22), w);
            dots(g2, "Looks", p.looks, top + (compact ? 33 : 42), w);
            if (!compact) {
                g2.setFont(Ui.font(Ui.REGULAR, 11f));
                g2.setColor(Ui.MUTED);
                g2.drawString(Ui.ellipsize(p.highlights[0] + " · " + p.highlights[1], g2.getFontMetrics(), w - 24), 14, h - 20);
            }
            // selection ring
            if (s > 0.01f) {
                g2.setStroke(new BasicStroke(2.2f));
                g2.setColor(Ui.alpha(Ui.ACCENT, (int) (255 * s)));
                g2.draw(Ui.rr(1, 1, w - 2, h - 8, 15));
                g2.setColor(Ui.alpha(Color.WHITE, (int) (255 * s)));
                g2.fill(new java.awt.geom.Ellipse2D.Float(w - 30, 10, 20, 20));
                Icons.CHECK.size(14).tint(Ui.alpha(p.b, (int) (255 * s))).paintIcon(this, g2, w - 27, 13);
            } else Ui.hairline(g2, 0.5, 0.5, w - 1, h - 7, 16, Ui.mix(Ui.BORDER, Ui.BORDER_STRONG, l));
            g2.dispose();
        }

        private void dots(Graphics2D g2, String label, int n, int y, int w) {
            g2.setColor(Ui.MUTED);
            g2.drawString(label, 14, y);
            for (int i = 0; i < 3; i++) {
                g2.setColor(i < n ? Ui.ACCENT : Ui.BORDER_STRONG);
                g2.fill(new java.awt.geom.Ellipse2D.Float(w - 14 - (3 - i) * 12, y - 8, 8, 8));
            }
        }
    }

    private void pick(int i) {
        String oldDefault = defaultName();
        presetIndex = i;
        for (Component c : content.getComponents()) if (c instanceof PresetCard) ((PresetCard) c).sel.to(((PresetCard) c).index == i ? 1 : 0, 260);
        if (name != null && (name.getText().trim().isEmpty() || name.getText().equals(oldDefault))) name.setText(defaultName());
        content.repaint();
        if (app.tour != null) app.tour.event("dialog:pick");
    }

    /** The picked preset: what it does, and its highlights as chips. */
    private final class About extends JComponent {
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            SolarPresets.Preset p = presets().get(presetIndex);
            g2.setFont(Ui.font(Ui.REGULAR, 13.5f));
            g2.setColor(Ui.TEXT_2);
            g2.drawString(Ui.ellipsize(p.about, g2.getFontMetrics(), getWidth()), 0, 16);
            g2.setFont(Ui.font(Ui.MEDIUM, 12f));
            FontMetrics fm = g2.getFontMetrics();
            int x = 0;
            for (String hl : p.highlights) {
                int cw = fm.stringWidth(hl) + 22;
                g2.setColor(Ui.alpha(p.a, Ui.LIGHT ? 34 : 40));
                g2.fill(Ui.rr(x, 30, cw, 26, 13));
                g2.setColor(Ui.alpha(p.a, 140));
                g2.draw(Ui.rr(x + 0.5, 30.5, cw - 1, 25, 12.5));
                g2.setColor(Ui.TEXT);
                Ui.textCentered(g2, hl, x + cw / 2f, 43);
                x += cw + 8;
            }
            g2.dispose();
        }
    }
}
