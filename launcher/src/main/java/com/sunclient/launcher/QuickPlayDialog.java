package com.sunclient.launcher;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Adding or editing a Quick Play tile, in a frosted popup over the window. Step 1: what to pin (a server, an
 * instance or a version). Step 2: the details. For a server that is its address, the version to join with and the
 * tile's name, with the server's live status next to it (icon, MOTD, players, ping) while you type. For an instance
 * it is which instance and its icon: 100+ blocks and items from the game's own textures, or your own picture.
 */
final class QuickPlayDialog extends JComponent {
    private final LauncherWindow app;
    private final QuickPlay.Tile editing;
    private final Consumer<QuickPlay.Tile> done;
    private final Anim.Value open = new Anim.Value(0, this), stepIn = new Anim.Value(1, this);
    private BufferedImage frost;
    private boolean closing;
    /**
     * The window as it was when the popup opened, on the GPU. The popup paints it as its own (opaque) backdrop and
     * the page underneath is hidden meanwhile, so Swing doesn't repaint Home under every frame of the popup.
     */
    private BufferedImage backdrop;
    private Container hidden;

    private int step;                          // 0 type, 1 server, 2 instance, 3 version
    private final Map<String, Rectangle> hits = new HashMap<String, Rectangle>();
    private String over = "";

    // server
    private final Ui.Field address = new Ui.Field("", "mc.hypixel.net", null), name = new Ui.Field("", "Name", null);
    private boolean nameEdited, settingName;
    private GameVersion joinVersion;
    private String statusFor = "";
    private final Timer debounce;
    // instance
    private Instance instance;
    private String icon = "";
    private float gridScroll, listScroll;
    // repaints while a ping is on its way
    private final Timer pulse;
    /** Open popups of this kind: Home pauses its scene underneath (it's frosted over anyway). */
    static volatile int showing;

    /** Opens the popup. {@code editing} = the tile to edit (null adds one); {@code kind} jumps straight to a type (0 = ask). */
    static QuickPlayDialog show(LauncherWindow app, QuickPlay.Tile editing, char kind, Consumer<QuickPlay.Tile> done) {
        QuickPlayDialog d = new QuickPlayDialog(app, editing, done);
        d.open(editing != null ? editing.kind : kind);
        return d;
    }

    /** Only the icon part, for one instance ("Change icon"). */
    static QuickPlayDialog icon(LauncherWindow app, Instance in, Runnable done) {
        QuickPlayDialog d = new QuickPlayDialog(app, QuickPlay.Tile.instance(in), t -> done.run());
        d.iconOnly = true;
        d.open('i');
        return d;
    }

    private boolean iconOnly;

    private QuickPlayDialog(LauncherWindow app, QuickPlay.Tile editing, Consumer<QuickPlay.Tile> done) {
        this.app = app;
        this.editing = editing;
        this.done = done;
        setLayout(null);
        setOpaque(false);
        joinVersion = app.version();
        instance = app.selected();
        if (editing != null && editing.kind == 's') {
            address.setText(editing.ref);
            joinVersion = GameVersion.of(editing.version);
            settingName = true; name.setText(editing.name); settingName = false;
            nameEdited = !editing.name.equals(QuickPlay.nameFor(editing.ref));
            statusFor = editing.ref;
        }
        if (editing != null && editing.kind == 'i') { Instance in = app.instances.get(editing.ref); if (in != null) instance = in; }
        if (instance != null) icon = InstanceIcons.keyOf(instance);
        add(address);
        add(name);
        address.setFont(Ui.font(Ui.MEDIUM, 15f));
        name.setFont(Ui.font(Ui.MEDIUM, 14f));
        debounce = new Timer(450, e -> { String a = QuickPlay.address(address.getText()); statusFor = a == null ? "" : a; if (a != null) ServerStatus.refresh(a, this::repaint); repaint(); });
        debounce.setRepeats(false);
        address.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { typed(); }
            public void removeUpdate(DocumentEvent e) { typed(); }
            public void changedUpdate(DocumentEvent e) { typed(); }
        });
        name.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { if (!settingName) nameEdited = true; }
            public void removeUpdate(DocumentEvent e) { if (!settingName) nameEdited = !name.getText().trim().isEmpty(); }
            public void changedUpdate(DocumentEvent e) {}
        });
        address.addActionListener(e -> confirm());
        name.addActionListener(e -> confirm());
        // the "pinging" light and the turning refresh arrow, at the display rate (Anim's clock)
        final Anim.Frame pinging = now -> {
            if (step != 1 || !isShowing() || statusFor.isEmpty()) return false;
            ServerStatus.Info i = ServerStatus.get(statusFor, null);
            if (i != null && i.address.equalsIgnoreCase(statusFor)) return false;
            repaint(card());
            return true;
        };
        pulse = new Timer(100, e -> { if (step == 1 && isShowing() && !statusFor.isEmpty()) Anim.run(pinging); });
        MouseAdapter m = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) { hover(e.getPoint()); }
            @Override public void mouseExited(MouseEvent e) { hover(new Point(-1, -1)); }
            @Override public void mousePressed(MouseEvent e) { if (!card().contains(e.getPoint())) close(); }
            @Override public void mouseReleased(MouseEvent e) { String id = at(e.getPoint()); if (id != null) click(id); }
            @Override public void mouseWheelMoved(MouseWheelEvent e) {
                float d = (float) e.getPreciseWheelRotation() * 26;
                Rectangle g = hits.get("area:grid"), l = hits.get("area:list");
                if (g != null && g.contains(e.getPoint())) gridScroll += d;
                else if (l != null && l.contains(e.getPoint())) listScroll += d;
                else return;
                repaint();
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
        addMouseWheelListener(m);
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close");
        getActionMap().put("close", new AbstractAction() { public void actionPerformed(ActionEvent e) { close(); } });
    }

    private void typed() {
        if (!nameEdited) {
            String a = QuickPlay.address(address.getText());
            settingName = true;
            name.setText(a == null ? "" : QuickPlay.nameFor(a));
            settingName = false;
        }
        debounce.restart();
        repaint();
    }

    private void open(char kind) {
        JLayeredPane lp = app.frame.getLayeredPane();
        setBounds(0, 0, lp.getWidth(), lp.getHeight());
        long q0 = System.nanoTime();
        frost = frosted(app.frame.getRootPane());
        long q1 = System.nanoTime();
        lp.add(this, JLayeredPane.MODAL_LAYER);
        captureBackdrop(lp);
        prepareLayers();                            // needs the window's scale, so after it's added
        long q2 = System.nanoTime();
        showing++;
        go(kind == 's' ? 1 : kind == 'i' ? 2 : kind == 'v' ? 3 : 0);
        stepIn.set(1);                              // the card scales in as one piece; steps slide in after that
        stepPrimed = true;
        warmIcons();
        long q3 = System.nanoTime();
        upload(frost);                              // onto the GPU now, not in the first frames of the animation
        snapshot(card());                           // the card the animation scales in, ready before it starts
        long q4 = System.nanoTime();
        if (Anim.PERF_LOG) System.out.println(String.format("  popup open: frost=%.1f layers=%.1f step=%.1f upload=%.1f ms", (q1 - q0) / 1e6, (q2 - q1) / 1e6, (q3 - q2) / 1e6, (q4 - q3) / 1e6));
        primed = false;                             // the first paint (one-time costs) happens before the clock starts
        pulse.start();
        lp.revalidate();
        repaint();
    }

    private void captureBackdrop(JLayeredPane lp) {
        Container content = app.frame.getContentPane();
        if (getGraphicsConfiguration() == null || content == null) return;
        backdrop = Ui.layer(this, getWidth(), getHeight(), false);
        Graphics2D g = Ui.layerGraphics(backdrop, this);
        setVisible(false);                          // the window without this popup
        lp.paint(g);
        setVisible(true);
        g.dispose();
        upload(backdrop);
        setOpaque(true);
        content.setVisible(false);
        hidden = content;
    }

    /** Draws the instance step's icons in the background right away, at the size that step will show them. */
    private void warmIcons() {
        int cw = Math.min(900, getWidth() - 80), gw = cw - PAD * 2 - 270 - 28, cols = Math.max(1, (gw + 6) / 56), ts = (gw - 6 * (cols - 1)) / cols;
        int px = Ui.px(this, ts - 12);
        InstanceIcons.atlasAsync(px, () -> { InstanceIcons.Atlas a = InstanceIcons.atlasAsync(px, null); if (a != null) upload(a.img); });
        final int lp = Ui.px(this, 32);
        new Thread(() -> {                            // the instance list's icons
            for (Instance in : app.instances.all()) InstanceIcons.of(in, lp, null);
        }, "popup-icons").start();
    }

    /**
     * Gets images onto the GPU ahead of time: Java2D uploads an image the first time it's drawn to the screen, and
     * a big one (the frosted window is ~17 MB on Retina) would otherwise stall the first frames of the animation.
     */
    private void upload(BufferedImage... imgs) {
        GraphicsConfiguration gc = getGraphicsConfiguration();
        if (gc == null) return;
        java.awt.image.VolatileImage v = gc.createCompatibleVolatileImage(8, 8, Transparency.TRANSLUCENT);
        Graphics2D g = v.createGraphics();
        for (int k = 0; k < 2; k++) for (BufferedImage b : imgs) if (b != null) g.drawImage(b, 0, 0, 8, 8, null);
        g.dispose();
        v.flush();
    }

    void close() {
        if (closing) return;
        closing = true;
        pulse.stop();
        debounce.stop();
        address.setVisible(false);
        name.setVisible(false);
        snapshot(card());                           // what fades out, ready before the clock starts
        open.to(0, 220);
        final long end = System.currentTimeMillis() + 240;
        Anim.run(now -> {
            repaint();
            if (now < end) return true;
            Container p = getParent();
            if (hidden != null) { hidden.setVisible(true); hidden = null; }
            if (p != null) { p.remove(this); p.repaint(); }
            if (backdrop != null) { backdrop.flush(); backdrop = null; }
            showing = Math.max(0, showing - 1);
            return false;
        });
    }

    private void go(int s) {
        step = s;
        stepIn.to(0, 0);
        stepPrimed = false;                         // slides in once the new step has been painted (first-paint costs)
        gridScroll = listScroll = 0;
        boolean server = s == 1;
        address.setVisible(server);
        name.setVisible(server);
        doLayout();
        if (server) SwingUtilities.invokeLater(() -> { address.requestFocusInWindow(); address.selectAll(); });
        else requestFocusInWindow();
        repaint();
    }

    /** Design checks: jump to a step (0 type, 1 server, 2 instance, 3 version) / type an address. */
    void testStep(int s) { go(s); }
    void testAddress(String a) { address.setText(a); debounce.stop(); statusFor = QuickPlay.address(a) == null ? "" : QuickPlay.address(a); if (!statusFor.isEmpty()) ServerStatus.refresh(statusFor, this::repaint); }
    void testHover(String id) { over = id; repaint(); }

    // ------------------------------------------------------------------ actions

    private void click(String id) {
        if (id.equals("close")) { close(); return; }
        if (id.equals("back")) { go(0); return; }
        if (id.equals("type:s")) { go(1); return; }
        if (id.equals("type:i")) { go(2); return; }
        if (id.equals("type:v")) { go(3); return; }
        if (id.startsWith("jv:")) { joinVersion = GameVersion.of(id.substring(3)); repaint(); return; }
        if (id.equals("refresh") && !statusFor.isEmpty()) { ServerStatus.refresh(statusFor, this::repaint); repaint(); return; }
        if (id.startsWith("inst:")) {
            Instance in = app.instances.get(id.substring(5));
            if (in != null) { instance = in; icon = InstanceIcons.keyOf(in); }
            repaint();
            return;
        }
        if (id.startsWith("icon:")) { icon = id.substring(5); repaint(); return; }
        if (id.equals("custom")) { pickCustom(); return; }
        if (id.startsWith("ver:")) { finish(QuickPlay.Tile.version(GameVersion.of(id.substring(4)))); return; }
        if (id.equals("ok")) confirm();
    }

    private void confirm() {
        if (step == 1) {
            String a = QuickPlay.address(address.getText());
            if (a == null) { address.requestFocusInWindow(); return; }
            String n = name.getText().trim();
            finish(QuickPlay.Tile.server(a, joinVersion, n.isEmpty() ? QuickPlay.nameFor(a) : n));
        } else if (step == 2 && instance != null) {
            if (!icon.equals(instance.icon)) {
                instance.icon = "custom".equals(icon) || InstanceIcons.option(icon) != null ? icon : "";
                instance.save();
            }
            finish(QuickPlay.Tile.instance(instance));
        }
    }

    private void finish(QuickPlay.Tile t) {
        close();
        if (done != null) done.accept(t);
    }

    private void pickCustom() {
        if (instance == null) return;
        FileDialog fd = new FileDialog(app.frame, "Choose an icon (PNG or JPG)", FileDialog.LOAD);
        fd.setFilenameFilter((dir, n) -> { String l = n.toLowerCase(); return l.endsWith(".png") || l.endsWith(".jpg") || l.endsWith(".jpeg"); });
        fd.setVisible(true);
        if (fd.getFile() == null) return;
        try {
            BufferedImage src = ImageIO.read(new File(fd.getDirectory(), fd.getFile()));
            if (src == null) { app.setStatus("That file isn't a picture.", Ui.RED); return; }
            BufferedImage sq = Ui.Images.cover(src, 256, 256);
            ImageIO.write(sq, "png", InstanceIcons.custom(instance));
            icon = "custom";
            repaint();
        } catch (Exception e) {
            app.setStatus("Couldn't use that picture: " + e.getMessage(), Ui.RED);
        }
    }

    // ------------------------------------------------------------------ layout

    private Rectangle card() {
        int cw = Math.min(step == 2 ? 900 : 860, getWidth() - 80), ch = Math.min(step == 0 || step == 3 ? 470 : 580, getHeight() - 60);
        return new Rectangle((getWidth() - cw) / 2, (getHeight() - ch) / 2, cw, ch);
    }

    private static final int PAD = 40;

    @Override public void doLayout() {
        Container p = getParent();
        if (p != null && (getWidth() != p.getWidth() || getHeight() != p.getHeight())) setBounds(0, 0, p.getWidth(), p.getHeight());
        if (step != 1) return;
        Rectangle c = card();
        int x = c.x + PAD, top = c.y + PAD + 22 + 104, colW = (c.width - PAD * 2) / 2 - 18;
        address.setBounds(x, top + 20, colW, 44);
        name.setBounds(x, top + 20 + 44 + 46, colW, 40);
    }

    // ------------------------------------------------------------------ paint

    @Override protected void paintComponent(Graphics g) {
        long t0 = System.nanoTime();
        paintDialog(g);
        Anim.otherPainted(t0);
    }

    /**
     * The card's surface with its soft shadow, drawn once per size, theme and scale (big antialiased shapes and the
     * glow cost ~25 ms each); shared by every popup and built ahead of time from Home ({@link #prewarm}).
     */
    private static final java.util.Map<String, BufferedImage> LAYERS = new java.util.concurrent.ConcurrentHashMap<String, BufferedImage>();
    private static final int M = 28;            // room around the card for its shadow

    private static String layerKey(int w, int h, double sc) { return w + "x" + h + ":" + Ui.theme + ":" + sc; }

    private static BufferedImage buildLayer(int w, int h, double sc) {
        String key = layerKey(w, h, sc);
        BufferedImage l = LAYERS.get(key);
        if (l != null) return l;
        l = new BufferedImage((int) Math.ceil((w + M * 2) * sc), (int) Math.ceil((h + M * 2) * sc), BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = Ui.smooth(l.getGraphics());
        g.scale(sc, sc);
        Rectangle r = new Rectangle(M, M, w, h);
        for (int i = 1; i <= 8; i++) {
            g.setColor(new Color(0, 0, 0, 9));
            g.fill(Ui.rr(r.x - i * 2, r.y - i + 14, r.width + i * 4, r.height + i * 2, 26 + i * 2));
        }
        cardSurface(g, r);
        g.dispose();
        if (LAYERS.size() > 12) LAYERS.clear();
        LAYERS.put(key, l);
        return l;
    }

    private BufferedImage cardLayer(Rectangle c) { return buildLayer(c.width, c.height, Ui.scale(this)); }

    /** The card sizes for a window of {@code W} x {@code H}: types / versions, server, instance. */
    private static Dimension[] sizes(int W, int H) {
        return new Dimension[]{new Dimension(Math.min(860, W - 80), Math.min(470, H - 60)), new Dimension(Math.min(860, W - 80), Math.min(580, H - 60)),
                new Dimension(Math.min(900, W - 80), Math.min(580, H - 60))};
    }

    private static volatile String warmed = "";

    /** Builds this window's card images in the background (Home calls it), so opening the popup doesn't wait for them. */
    static void prewarm(LauncherWindow app, Component c) {
        if (app.frame == null) return;
        final int W = app.frame.getLayeredPane().getWidth(), H = app.frame.getLayeredPane().getHeight();
        final double sc = Ui.scale(c);
        final String k = W + "x" + H + ":" + Ui.theme + ":" + sc;
        if (W <= 0 || k.equals(warmed)) return;
        warmed = k;
        Thread t = new Thread(() -> { for (Dimension d : sizes(W, H)) buildLayer(d.width, d.height, sc); }, "popup-warm");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private void prepareLayers() {
        for (Dimension d : sizes(getWidth(), getHeight())) buildLayer(d.width, d.height, Ui.scale(this));
    }

    /**
     * The finished card (surface and contents) as one GPU image, scaled and faded while the popup opens or closes:
     * drawn on the graphics card (no upload), and text isn't re-rasterised at every scale of the animation.
     */
    private BufferedImage snap;
    private String snapKey = "";

    private BufferedImage snapshot(Rectangle c) {
        String key = c + ":" + step + ":" + Ui.theme;
        if (snap != null && key.equals(snapKey)) return snap;
        double sc = Ui.scale(this);
        int iw = (int) Math.ceil((c.width + M * 2) * sc), ih = (int) Math.ceil((c.height + M * 2) * sc);
        BufferedImage img = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = Ui.smooth(img.createGraphics());
        g.scale(sc, sc);
        g.translate(M - c.x, M - c.y);
        g.drawImage(cardLayer(c), c.x - M, c.y - M, c.width + M * 2, c.height + M * 2, null);
        Map<String, Rectangle> keep = new HashMap<String, Rectangle>(hits);
        paintContent(g, c, 1f, 1f);
        hits.clear();
        hits.putAll(keep);
        g.dispose();
        snap = img;
        snapKey = key;
        upload(img);                                // onto the GPU now, not in the first animated frame
        return img;
    }

    /** Set once the popup has been painted at t=0; the open animation starts on the next frame. */
    private boolean primed = true, stepPrimed = true;

    private void paintDialog(Graphics g) {
        if (!primed) {
            primed = true;
            SwingUtilities.invokeLater(() -> { if (!closing) open.to(1, 380); });
        }
        if (!stepPrimed) {
            stepPrimed = true;
            SwingUtilities.invokeLater(() -> stepIn.to(1, 380));
        }
        Graphics2D g2 = Ui.smooth(g);
        float t = open.get(), a = Math.max(Anim.clamp(t), closing ? 0f : 0.004f);
        Rectangle c = card();
        long p0 = System.nanoTime();
        if (isOpaque()) {
            if (backdrop != null) Ui.blit(g2, backdrop, 0, 0);
            else { g2.setColor(Ui.BG); g2.fillRect(0, 0, getWidth(), getHeight()); }
        }
        if (frost != null) {
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
            Object k = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(frost, 0, 0, getWidth(), getHeight(), null);
            if (k != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, k);
        }
        long p1 = System.nanoTime();
        g2.setComposite(AlphaComposite.SrcOver);
        g2.setColor(new Color(0, 0, 0, (int) ((Ui.LIGHT ? 60 : 110) * a)));
        g2.fillRect(0, 0, getWidth(), getHeight());
        hits.clear();
        float s = 0.94f + 0.06f * Anim.outBack(t);
        boolean still = Math.abs(s - 1) < 0.0005f && t >= 0.999f;
        if (!still) {
            g2.translate(c.getCenterX(), c.getCenterY() + (1 - t) * 24);
            g2.scale(s, s);
            g2.translate(-c.getCenterX(), -c.getCenterY());
        }
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
        long p2, p3;
        if (still) {
            Ui.blit(g2, cardLayer(c), c.x - M, c.y - M);
            p2 = System.nanoTime();
            paintContent(g2, c, a, t);
        } else {                                    // opening / closing: one image, scaled (text isn't re-drawn per scale)
            BufferedImage img = snapshot(c);
            p2 = System.nanoTime();
            Object k = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(img, c.x - M, c.y - M, c.width + M * 2, c.height + M * 2, null);
            if (k != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, k);
        }
        p3 = System.nanoTime();
        if (Anim.PERF_LOG && p3 - p0 > 12_000_000L)
            System.out.println(String.format("  popup paint t=%.2f frost=%.1f card=%.1f content=%.1f ms clip=%s", t, (p1 - p0) / 1e6, (p2 - p1) / 1e6, (p3 - p2) / 1e6, g.getClipBounds()));
        g2.dispose();
    }

    private static void cardSurface(Graphics2D g2, Rectangle c) {
        g2.setColor(Ui.SURFACE_SOLID);
        g2.fill(Ui.rr(c.x, c.y, c.width, c.height, 26));
        g2.setPaint(new RadialGradientPaint(new Point2D.Float((float) c.getCenterX(), c.y - 40), c.width * 0.6f, new float[]{0f, 1f},
                new Color[]{Ui.alpha(Ui.SUN_B, Ui.LIGHT ? 60 : 70), Ui.alpha(Ui.SUN_B, 0)}));
        g2.fill(Ui.rr(c.x, c.y, c.width, c.height, 26));
        Ui.hairline(g2, c.x + 0.5, c.y + 0.5, c.width - 1, c.height - 1, 26, Ui.BORDER_STRONG);
    }

    private void paintContent(Graphics2D g2, Rectangle c, float a, float t) {
        // close
        int cx = c.x + c.width - 52, cy = c.y + 18;
        g2.setColor(Ui.alpha(Ui.TEXT, "close".equals(over) ? 30 : 0));
        g2.fill(new Ellipse2D.Float(cx, cy, 34, 34));
        Icons.X.size(16).tint(Ui.MUTED).paintIcon(this, g2, cx + 9, cy + 9);
        hits.put("close", new Rectangle(cx, cy, 34, 34));

        float si = Anim.outCubic(stepIn.get());
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a * Math.max(0.004f, Anim.clamp(si))));
        g2.translate(0, (1 - si) * 14);
        int x = c.x + PAD, w = c.width - PAD * 2, y = c.y + PAD;
        if (step != 0 && !iconOnly) {
            boolean hb = "back".equals(over);
            g2.setFont(Ui.font(Ui.MEDIUM, 13f));
            g2.setColor(hb ? Ui.TEXT : Ui.MUTED);
            Icons.ARROW_LEFT.size(13).tint(hb ? Ui.TEXT : Ui.MUTED).paintIcon(this, g2, x - 2, c.y + 22);
            g2.drawString("Back", x + 16, c.y + 33);
            hits.put("back", new Rectangle(x - 8, c.y + 14, 70, 30));
            y += 22;
        }
        String[] head = header();
        g2.setFont(Ui.font(Ui.SEMIBOLD, 10.5f));
        g2.setColor(Ui.LIGHT ? Ui.ACCENT_TEXT : Ui.GOLD);
        HomePage.drawTracked(g2, head[0], x, y + 4, 0.2f);
        g2.setFont(Ui.display(Ui.SEMIBOLD, 28f));
        g2.setColor(Ui.TEXT);
        g2.drawString(head[1], x, y + 42);
        g2.setFont(Ui.font(Ui.REGULAR, 14f));
        g2.setColor(Ui.MUTED);
        g2.drawString(head[2], x, y + 66);
        // step dots
        for (int i = 0; i < 2 && !iconOnly; i++) {
            boolean on = (step == 0) == (i == 0);
            g2.setColor(on ? (Ui.LIGHT ? Ui.ACCENT_TEXT : Ui.GOLD) : Ui.BORDER_STRONG);
            g2.fill(Ui.rr(x + w - 62 + i * 26 - 20, y - 2, on ? 32 : 14, 6, 3));
        }
        y += 104;
        if (step == 0) paintTypes(g2, x, y, w, c.y + c.height - PAD - y);
        else if (step == 1) paintServer(g2, x, y, w, c);
        else if (step == 2) paintInstance(g2, x, y, w, c);
        else paintVersions(g2, x, y, w, c.y + c.height - PAD - y);
    }

    private String[] header() {
        boolean edit = editing != null;
        switch (step) {
            case 1: return new String[]{"STEP 2 OF 2  ·  SERVER", edit ? "Edit server" : "Add a server", "Type its address. You'll see if it's online before you pin it."};
            case 2: if (iconOnly) return new String[]{"INSTANCE ICON", "Choose an icon", "It shows on Home, in Instances, in Quick Play and on desktop icons."};
                return new String[]{"STEP 2 OF 2  ·  INSTANCE", edit ? "Edit instance tile" : "Pin an instance", "Pick the instance and give it an icon. The icon shows everywhere."};
            case 3: return new String[]{"STEP 2 OF 2  ·  VERSION", "Pin a version", "Plays that version's current instance."};
            default: return new String[]{"STEP 1 OF 2  ·  TYPE", edit ? "Change this tile" : "Add to Quick Play", "One click on the tile starts the game. What should it start?"};
        }
    }

    private void paintTypes(Graphics2D g2, int x, int y, int w, int h) {
        String[][] t = {
                {"s", "Server", "Starts the game and joins it straight away."},
                {"i", "Instance", "One of your instances, with its own icon."},
                {"v", "Version", "1.8.9, 1.21.11 or 26.4: whatever you play there."}};
        int gap = 16, tw = (w - gap * 2) / 3;
        for (int i = 0; i < 3; i++) {
            int tx = x + i * (tw + gap);
            String id = "type:" + t[i][0];
            boolean hov = id.equals(over);
            int ly = hov ? -3 : 0;
            Color a = i == 0 ? new Color(0x2FC2A8) : i == 1 ? new Color(0x7CC46A) : new Color(0xFFB347);
            Color b = i == 0 ? new Color(0x2A6FDB) : i == 1 ? new Color(0x3C8D50) : new Color(0xFF5E7E);
            g2.setColor(hov ? Ui.mix(Ui.SURFACE_2, Ui.alpha(a, 60), 0.4f) : Ui.SURFACE_2);
            g2.fill(Ui.rr(tx, y + ly, tw, h, 20));
            g2.setPaint(new RadialGradientPaint(new Point2D.Float(tx + tw, y + h + ly), Math.max(tw, h) * 0.9f, new float[]{0f, 1f},
                    new Color[]{Ui.alpha(b, hov ? 70 : 34), Ui.alpha(b, 0)}));
            g2.fill(Ui.rr(tx, y + ly, tw, h, 20));
            Ui.hairline(g2, tx + 0.5, y + ly + 0.5, tw - 1, h - 1, 20, hov ? Ui.alpha(a, 170) : Ui.BORDER);
            int s = 76, ix = tx + 24, iy = y + ly + 24;
            g2.setPaint(new GradientPaint(ix, iy, a, ix + s, iy + s, b));
            g2.fill(Ui.rr(ix, iy, s, s, 20));
            if (i == 0) serverGlyph(g2, ix + s / 2f, iy + s / 2f, 30, Color.WHITE);
            else if (i == 1) drawImg(g2, InstanceIcons.render("block:grass", Ui.px(this, 52)), ix + 12, iy + 12, 52);
            else { g2.setFont(Ui.display(Ui.SEMIBOLD, 22f)); g2.setColor(Color.WHITE); Ui.textCentered(g2, "1.21", ix + s / 2f, iy + s / 2f); }
            g2.setFont(Ui.display(Ui.SEMIBOLD, 21f));
            g2.setColor(Ui.TEXT);
            g2.drawString(t[i][1], tx + 24, iy + s + 42);
            g2.setFont(Ui.font(Ui.REGULAR, 13f));
            g2.setColor(Ui.MUTED);
            int ty = iy + s + 66;
            for (String line : NewInstanceDialog.wrapText(t[i][2], g2.getFontMetrics(), tw - 48)) { g2.drawString(line, tx + 24, ty); ty += 19; }
            Icons.ARROW_RIGHT.size(18).tint(Ui.alpha(Ui.TEXT, hov ? 255 : 90)).paintIcon(this, g2, tx + tw - 44 + (hov ? 6 : 0), y + ly + h - 44);
            hits.put(id, new Rectangle(tx, y, tw, h));
        }
    }

    private void paintVersions(Graphics2D g2, int x, int y, int w, int h) {
        int gap = 16, tw = (w - gap * 2) / 3;
        for (int i = 0; i < GameVersion.main().length && i < 3; i++) {
            GameVersion v = GameVersion.main()[i];
            int tx = x + i * (tw + gap);
            String id = "ver:" + v.id;
            boolean hov = id.equals(over);
            g2.setColor(hov ? Ui.mix(Ui.SURFACE_2, Ui.alpha(Ui.SUN_B, 60), 0.5f) : Ui.SURFACE_2);
            g2.fill(Ui.rr(tx, y - (hov ? 3 : 0), tw, h, 20));
            Ui.hairline(g2, tx + 0.5, y - (hov ? 3 : 0) + 0.5, tw - 1, h - 1, 20, hov ? Ui.alpha(Ui.SUN_B, 200) : Ui.BORDER);
            Instance in = app.instanceFor(v);
            g2.setFont(Ui.display(Ui.SEMIBOLD, 38f));
            g2.setColor(Ui.TEXT);
            g2.drawString(v.id, tx + 26, y + 70);
            g2.setFont(Ui.font(Ui.MEDIUM, 14f));
            g2.setColor(Ui.MUTED);
            g2.drawString(v.title + "  ·  " + app.loaderFor(v), tx + 26, y + 98);
            if (in != null) {
                drawImg(g2, InstanceIcons.of(in, Ui.px(this, 30), this), tx + 26, y + h - 62, 30);
                g2.setFont(Ui.font(Ui.MEDIUM, 13f));
                g2.setColor(Ui.TEXT_2);
                g2.drawString(Ui.ellipsize(in.name, g2.getFontMetrics(), tw - 100), tx + 66, y + h - 42);
            }
            hits.put(id, new Rectangle(tx, y, tw, h));
        }
    }

    private void paintServer(Graphics2D g2, int x, int y, int w, Rectangle c) {
        int colW = w / 2 - 18;
        label(g2, "ADDRESS", x, y + 8);
        label(g2, "NAME ON THE TILE", x, y + 20 + 44 + 34);
        label(g2, "JOIN WITH", x, y + 20 + 44 + 46 + 40 + 30);
        int vy = y + 20 + 44 + 46 + 40 + 42, vw = (colW - 12) / 3;
        for (int i = 0; i < GameVersion.main().length && i < 3; i++) {
            GameVersion v = GameVersion.main()[i];
            boolean on = v == joinVersion, hov = ("jv:" + v.id).equals(over);
            int vx = x + i * (vw + 6);
            if (on) {
                g2.setPaint(new GradientPaint(vx, vy, new Color(0xFFE29E), vx, vy + 52, new Color(0xFFB54D)));
                g2.fill(Ui.rr(vx, vy, vw, 52, 14));
            } else {
                g2.setColor(hov ? Ui.alpha(Ui.TEXT, 22) : Ui.SURFACE_2);
                g2.fill(Ui.rr(vx, vy, vw, 52, 14));
                Ui.hairline(g2, vx + 0.5, vy + 0.5, vw - 1, 51, 14, Ui.BORDER);
            }
            g2.setFont(Ui.display(Ui.SEMIBOLD, 16f));
            g2.setColor(on ? new Color(0x241708) : Ui.TEXT);
            g2.drawString(v.id, vx + 14, vy + 24);
            g2.setFont(Ui.font(Ui.MEDIUM, 11f));
            g2.setColor(on ? new Color(0x6B4A1E) : Ui.MUTED);
            g2.drawString(app.loaderFor(v), vx + 14, vy + 40);
            hits.put("jv:" + v.id, new Rectangle(vx, vy, vw, 52));
        }
        // the live status card
        int sx = x + w / 2 + 18, sw = w / 2 - 18, sy = y + 4, sh = 300;
        paintStatus(g2, sx, sy, sw, sh);
        // confirm
        boolean valid = QuickPlay.address(address.getText()) != null;
        button(g2, editing != null && editing.kind == 's' ? "Save changes" : "Add to Quick Play", c, valid);
    }

    private void paintStatus(Graphics2D g2, int x, int y, int w, int h) {
        g2.setColor(Ui.SURFACE_2);
        g2.fill(Ui.rr(x, y, w, h, 20));
        Ui.hairline(g2, x + 0.5, y + 0.5, w - 1, h - 1, 20, Ui.BORDER);
        String a = statusFor;
        ServerStatus.Info info = a.isEmpty() ? null : ServerStatus.get(a, this::repaint);
        boolean loading = !a.isEmpty() && (info == null || !info.address.equalsIgnoreCase(a));
        BufferedImage ic = a.isEmpty() ? null : info != null && info.icon != null ? info.icon : ServerStatus.icon(a);
        int is = 72;
        serverIcon(g2, ic, x + 22, y + 22, is, this);
        String nm = name.getText().trim().isEmpty() ? (a.isEmpty() ? "Your server" : QuickPlay.nameFor(a)) : name.getText().trim();
        g2.setFont(Ui.display(Ui.SEMIBOLD, 20f));
        g2.setColor(Ui.TEXT);
        g2.drawString(Ui.ellipsize(nm, g2.getFontMetrics(), w - is - 70), x + 22 + is + 16, y + 48);
        g2.setFont(Ui.font(Ui.MEDIUM, 12.5f));
        g2.setColor(Ui.MUTED);
        g2.drawString(Ui.ellipsize(a.isEmpty() ? "Waiting for an address" : a, g2.getFontMetrics(), w - is - 70), x + 22 + is + 16, y + 70);
        // state pill
        String st; Color dot;
        long now = System.currentTimeMillis();
        if (a.isEmpty()) { st = "NO ADDRESS"; dot = Ui.FAINT; }
        else if (loading) { st = "PINGING"; dot = Ui.alpha(Ui.GOLD, (int) (140 + 115 * Math.sin(now / 160.0))); }
        else if (info.ok()) { st = "ONLINE"; dot = new Color(0x34C77B); }
        else { st = info.error.toUpperCase(); dot = Ui.RED; }
        g2.setFont(Ui.font(Ui.SEMIBOLD, 10.5f));
        int pw = HomePage.trackedWidth(g2, st, 0.14f) + 30;
        g2.setColor(Ui.alpha(dot, 36));
        g2.fill(Ui.rr(x + 22 + is + 16, y + 80, pw, 22, 11));
        g2.setColor(dot);
        g2.fill(new Ellipse2D.Float(x + 22 + is + 26, y + 88, 6, 6));
        g2.setColor(Ui.TEXT_2);
        HomePage.drawTracked(g2, st, x + 22 + is + 38, y + 95, 0.14f);
        // refresh
        if (!a.isEmpty()) {
            int rx = x + w - 46, ry = y + 18;
            boolean hv = "refresh".equals(over);
            g2.setColor(Ui.alpha(Ui.TEXT, hv ? 26 : 0));
            g2.fill(new Ellipse2D.Float(rx, ry, 30, 30));
            refreshGlyph(g2, rx + 15, ry + 15, loading ? now / 300.0 : 0, Ui.MUTED);
            hits.put("refresh", new Rectangle(rx, ry, 30, 30));
        }
        // MOTD
        int my = y + 22 + is + 22;
        g2.setColor(Ui.BORDER);
        g2.fillRect(x + 22, my - 10, w - 44, 1);
        g2.setFont(Ui.font(Ui.REGULAR, 13f));
        g2.setColor(Ui.TEXT_2);
        String motd = info != null && info.ok() && !loading ? info.motd : loading ? "Asking the server…" : a.isEmpty() ? "Its message of the day shows here." : "No answer from the server.";
        int ly = my + 14;
        for (String line : motd.split("\n")) {
            if (ly > my + 14 + 19) break;
            g2.drawString(Ui.ellipsize(line.trim(), g2.getFontMetrics(), w - 44), x + 22, ly);
            ly += 19;
        }
        // stats
        int ry = y + h - 82, cw = (w - 44) / 3;
        String[][] cells = {
                {"PING", info != null && info.ok() && !loading ? info.ping + " ms" : "—"},
                {"PLAYERS", info != null && info.ok() && !loading && info.online >= 0 ? compact(info.online) + (info.max > 0 ? " / " + compact(info.max) : "") : "—"},
                {"VERSION", info != null && info.ok() && !loading && !info.version.isEmpty() ? info.version : "—"}};
        for (int i = 0; i < 3; i++) {
            int cx = x + 22 + i * cw;
            g2.setFont(Ui.font(Ui.SEMIBOLD, 10f));
            g2.setColor(Ui.MUTED);
            HomePage.drawTracked(g2, cells[i][0], cx, ry + 14, 0.16f);
            g2.setFont(Ui.display(Ui.SEMIBOLD, i == 2 ? 14f : 18f));
            g2.setColor(Ui.TEXT);
            String v = Ui.ellipsize(cells[i][1], g2.getFontMetrics(), cw - (i == 0 ? 34 : 8));
            g2.drawString(v, cx, ry + 44);
            if (i == 0 && info != null && info.ok() && !loading) pingBars(g2, cx + g2.getFontMetrics().stringWidth(v) + 8, ry + 44, info.ping);
        }
    }

    private void paintInstance(Graphics2D g2, int x, int y, int w, Rectangle c) {
        int listW = 270, bottom = c.y + c.height - PAD - 60;
        label(g2, "INSTANCE", x, y + 8);
        Rectangle area = new Rectangle(x, y + 20, listW, bottom - y - 20);
        hits.put("area:list", area);
        List<Instance> all = app.instances.all();
        int rowH = 50, content = all.size() * (rowH + 4);
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, content - area.height)));
        Shape clip = g2.getClip();
        g2.clip(area);
        int ry = area.y - Math.round(listScroll);
        for (Instance in : all) {
            boolean on = instance != null && in.id.equals(instance.id), hov = ("inst:" + in.id).equals(over);
            if (ry + rowH >= area.y && ry <= area.y + area.height) {
                g2.setColor(on ? Ui.alpha(Ui.SUN_B, Ui.LIGHT ? 50 : 46) : hov ? Ui.alpha(Ui.TEXT, 16) : Ui.SURFACE_2);
                g2.fill(Ui.rr(x, ry, listW, rowH, 14));
                if (on) Ui.hairline(g2, x + 0.5, ry + 0.5, listW - 1, rowH - 1, 14, Ui.alpha(Ui.SUN_B, 200));
                BufferedImage img = on ? InstanceIcons.preview(in, icon, Ui.px(this, 32)) : InstanceIcons.of(in, Ui.px(this, 32), this);
                drawImg(g2, img, x + 10, ry + 9, 32);
                g2.setFont(Ui.font(Ui.SEMIBOLD, 13.5f));
                g2.setColor(Ui.TEXT);
                g2.drawString(Ui.ellipsize(in.name, g2.getFontMetrics(), listW - 64), x + 52, ry + 22);
                g2.setFont(Ui.font(Ui.REGULAR, 11.5f));
                g2.setColor(Ui.MUTED);
                g2.drawString(in.label(), x + 52, ry + 39);
                Rectangle r = new Rectangle(x, ry, listW, rowH).intersection(area);
                if (!r.isEmpty()) hits.put("inst:" + in.id, r);
            }
            ry += rowH + 4;
        }
        g2.setClip(clip);

        // icon grid
        int gx = x + listW + 28, gw = w - listW - 28;
        label(g2, "ICON", gx, y + 8);
        if (instance != null) {
            InstanceIcons.Option o = InstanceIcons.option(icon);
            g2.setFont(Ui.font(Ui.MEDIUM, 12f));
            g2.setColor(Ui.MUTED);
            String nm = "custom".equals(icon) ? "Your picture" : o != null ? o.label : "";
            g2.drawString(nm, gx + gw - g2.getFontMetrics().stringWidth(nm), y + 8);
        }
        Rectangle garea = new Rectangle(gx, y + 20, gw, bottom - y - 20);
        hits.put("area:grid", garea);
        int ts = 50, gap = 6, cols = Math.max(1, (gw + gap) / (ts + gap));
        ts = (gw - gap * (cols - 1)) / cols;
        int n = InstanceIcons.ALL.size() + 1, rows = (n + cols - 1) / cols, content2 = rows * (ts + gap) - gap;
        gridScroll = Math.max(0, Math.min(gridScroll, Math.max(0, content2 - garea.height)));
        g2.clip(garea);
        for (int i = 0; i < n; i++) {
            int tx = gx + (i % cols) * (ts + gap), ty = garea.y + (i / cols) * (ts + gap) - Math.round(gridScroll);
            if (ty + ts < garea.y || ty > garea.y + garea.height) continue;
            String id = i == 0 ? "custom" : "icon:" + InstanceIcons.ALL.get(i - 1).key();
            boolean on = i == 0 ? "custom".equals(icon) : InstanceIcons.ALL.get(i - 1).key().equals(icon), hov = id.equals(over);
            g2.setColor(on ? Ui.alpha(Ui.SUN_B, Ui.LIGHT ? 56 : 50) : hov ? Ui.alpha(Ui.TEXT, 20) : Ui.SURFACE_2);
            g2.fill(Ui.rr(tx, ty, ts, ts, 12));
            if (on) {
                g2.setStroke(new BasicStroke(2f));
                g2.setColor(Ui.SUN_B);
                g2.draw(Ui.rr(tx + 1, ty + 1, ts - 2, ts - 2, 11));
                g2.setStroke(new BasicStroke(1f));
            }
            if (i == 0) {
                if (instance != null && InstanceIcons.custom(instance).isFile()) {
                    BufferedImage cimg = InstanceIcons.preview(instance, "custom", Ui.px(this, ts - 14));
                    Shape k = g2.getClip();
                    g2.clip(Ui.rr(tx + 7, ty + 7, ts - 14, ts - 14, 8));
                    drawImg(g2, cimg, tx + 7, ty + 7, ts - 14);
                    g2.setClip(k);
                } else {
                    Icons.IMAGE.size(20).tint(Ui.MUTED).paintIcon(this, g2, tx + ts / 2 - 10, ty + ts / 2 - 14);
                    g2.setFont(Ui.font(Ui.SEMIBOLD, 9f));
                    g2.setColor(Ui.MUTED);
                    Ui.textCentered(g2, "Custom", tx + ts / 2f, ty + ts - 11);
                }
            } else {
                int pad = 6;
                InstanceIcons.Atlas at = InstanceIcons.atlasAsync(Ui.px(this, ts - pad * 2), this::repaint);
                if (at != null) at.draw(g2, i - 1, tx + pad, ty + pad, ts - pad * 2);
            }
            Rectangle r = new Rectangle(tx, ty, ts, ts).intersection(garea);
            if (!r.isEmpty()) hits.put(id, r);
        }
        g2.setClip(clip);
        // fades at the edges of the scrolling grid
        Color bg = Ui.SURFACE_SOLID;
        if (gridScroll > 1) { g2.setPaint(new GradientPaint(0, garea.y, bg, 0, garea.y + 18, Ui.alpha(bg, 0))); g2.fillRect(gx, garea.y, gw, 18); }
        if (gridScroll < content2 - garea.height - 1) { g2.setPaint(new GradientPaint(0, garea.y + garea.height - 22, Ui.alpha(bg, 0), 0, garea.y + garea.height, bg)); g2.fillRect(gx, garea.y + garea.height - 22, gw, 22); }
        if (InstanceIcons.clientJar == null || !InstanceIcons.clientJar.isFile()) {
            g2.setFont(Ui.font(Ui.REGULAR, 11.5f));
            g2.setColor(Ui.MUTED);
            g2.drawString("Block pictures are still downloading; they appear here in a moment.", gx, bottom + 30);
        }
        button(g2, iconOnly ? "Save icon" : editing != null && editing.kind == 'i' ? "Save changes" : "Add to Quick Play", c, instance != null);
    }

    private void label(Graphics2D g2, String s, int x, int y) {
        g2.setFont(Ui.font(Ui.SEMIBOLD, 10.5f));
        g2.setColor(Ui.MUTED);
        HomePage.drawTracked(g2, s, x, y, 0.18f);
    }

    private void button(Graphics2D g2, String text, Rectangle c, boolean enabled) {
        g2.setFont(Ui.display(Ui.SEMIBOLD, 15f));
        int bw = g2.getFontMetrics().stringWidth(text) + 70, bh = 46;
        int bx = c.x + c.width - PAD - bw, by = c.y + c.height - PAD - bh;
        boolean hov = "ok".equals(over) && enabled;
        if (enabled) {
            g2.setPaint(new GradientPaint(bx, by, hov ? new Color(0xFFF0C8) : new Color(0xFFE29E), bx, by + bh, hov ? new Color(0xFFC766) : new Color(0xFFB54D)));
        } else g2.setColor(Ui.alpha(Ui.TEXT, 30));
        g2.fill(Ui.rr(bx, by - (hov ? 1 : 0), bw, bh, bh / 2f));
        g2.setColor(enabled ? new Color(0x241708) : Ui.MUTED);
        g2.drawString(text, bx + 26, by + 29 - (hov ? 1 : 0));
        Icons.ARROW_RIGHT.size(14).tint(enabled ? new Color(0x241708) : Ui.MUTED).paintIcon(this, g2, bx + bw - 34 + (hov ? 3 : 0), by + 16);
        if (enabled) hits.put("ok", new Rectangle(bx, by, bw, bh));
    }

    // ------------------------------------------------------------------ input

    private String at(Point p) {
        // scrolling areas only count inside their bounds; the more specific ids win
        for (Map.Entry<String, Rectangle> e : hits.entrySet())
            if (!e.getKey().startsWith("area:") && e.getValue().contains(p)) return e.getKey();
        return null;
    }

    private void hover(Point p) {
        String id = at(p);
        if (id == null) id = "";
        if (id.equals(over)) return;
        over = id;
        setCursor(Cursor.getPredefinedCursor(id.isEmpty() ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
        repaint();
    }

    // ------------------------------------------------------------------ shared drawing (also used on Home)

    static String compact(int n) {
        return n >= 1000000 ? String.format("%.1fM", n / 1e6) : n >= 10000 ? (n / 1000) + "k" : n >= 1000 ? String.format("%.1fk", n / 1e3) : String.valueOf(n);
    }

    static void drawImg(Graphics2D g2, BufferedImage img, float x, float y, float s) {
        if (img == null) return;
        Object k = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        AffineTransform t = g2.getTransform();
        g2.translate(x, y);
        g2.scale(s / img.getWidth(), s / img.getHeight());
        g2.drawImage(img, 0, 0, null);
        g2.setTransform(t);
        if (k != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, k);
    }

    /** A server's 64x64 icon (crisp pixels, rounded corners), or a placeholder glyph if it has none. */
    static void serverIcon(Graphics2D g2, BufferedImage icon, float x, float y, float s, Component c) {
        Shape clip = g2.getClip();
        RoundRectangle2D box = Ui.rr(x, y, s, s, s * 0.22);
        if (icon != null) {
            g2.clip(box);
            Object k = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            AffineTransform t = g2.getTransform();
            g2.translate(x, y);
            g2.scale(s / icon.getWidth(), s / icon.getHeight());
            g2.drawImage(icon, 0, 0, null);
            g2.setTransform(t);
            if (k != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, k);
            g2.setClip(clip);
        } else {
            g2.setPaint(new GradientPaint(x, y, new Color(0x2FC2A8), x + s, y + s, new Color(0x2A6FDB)));
            g2.fill(box);
            serverGlyph(g2, x + s / 2f, y + s / 2f, s * 0.42f, Color.WHITE);
        }
    }

    /** Two stacked server units with status lights. */
    static void serverGlyph(Graphics2D g2, float cx, float cy, float s, Color c) {
        float w = s, h = s * 0.36f, gap = s * 0.12f;
        Stroke keep = g2.getStroke();
        g2.setStroke(new BasicStroke(Math.max(1.4f, s / 16f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(c);
        for (int i = 0; i < 2; i++) {
            float y = cy - h - gap / 2 + i * (h + gap);
            g2.draw(Ui.rr(cx - w / 2, y, w, h, h * 0.35));
            g2.fill(new Ellipse2D.Float(cx - w / 2 + h * 0.35f, y + h / 2 - s * 0.05f, s * 0.1f, s * 0.1f));
            g2.draw(new Line2D.Float(cx, y + h / 2, cx + w / 2 - h * 0.4f, y + h / 2));
        }
        g2.setStroke(keep);
    }

    /** Four bars like the game's server list: green when the ping is low, red when it's high. */
    static void pingBars(Graphics2D g2, float x, float baseline, long ping) {
        int n = ping < 0 ? 0 : ping < 80 ? 4 : ping < 150 ? 3 : ping < 300 ? 2 : 1;
        Color on = n >= 4 ? new Color(0x34C77B) : n == 3 ? new Color(0x9BD85A) : n == 2 ? new Color(0xF2C14E) : new Color(0xE8584F);
        for (int i = 0; i < 4; i++) {
            float bh = 4 + i * 3;
            g2.setColor(i < n ? on : new Color(128, 128, 128, 90));
            g2.fill(Ui.rr(x + i * 5, baseline - bh, 3.4, bh, 1.4));
        }
    }

    static void refreshGlyph(Graphics2D g2, float cx, float cy, double turn, Color c) {
        Stroke keep = g2.getStroke();
        AffineTransform t = g2.getTransform();
        g2.rotate(turn, cx, cy);
        g2.setColor(c);
        g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.draw(new Arc2D.Float(cx - 6, cy - 6, 12, 12, 40, 280, Arc2D.OPEN));
        Path2D head = new Path2D.Float();
        double a = Math.toRadians(40);
        float hx = cx + (float) (6 * Math.cos(a)), hy = cy - (float) (6 * Math.sin(a));
        head.moveTo(hx - 4, hy - 1); head.lineTo(hx + 0.5, hy + 0.5); head.lineTo(hx + 1, hy - 4.5);
        g2.draw(head);
        g2.setTransform(t);
        g2.setStroke(keep);
    }

    /** The window, blurred, small: the GPU stretches it (a full-size copy took ~17 MB of upload on Retina). */
    private BufferedImage frosted(JComponent c) {
        int w = Math.max(1, c.getWidth() / 6), h = Math.max(1, c.getHeight() / 6);
        BufferedImage small = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = small.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.scale(1 / 6.0, 1 / 6.0);
        c.paint(g);
        g.dispose();
        return Ui.Images.blur(small, 3);
    }
}
