package com.sunclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The sidebar: a vivid sunrise (or dusk) gradient with a soft light drifting through it, the brand, numbered
 * pages with a glass pill that slides to the active one, and your profile at the bottom.
 */
final class SidebarPanel extends JComponent {
    static final int W = 232;
    static final String[][] PAGES = {{"home", "Home"}, {"instances", "Instances"}, {"browse", "Browse"}, {"friends", "Friends"}, {"settings", "Settings"}, {"console", "Console"}};
    private static final int ROW_Y = 172, ROW_H = 40, ROW_GAP = 4;

    private final LauncherWindow app;
    final Map<String, Rectangle> regions = new HashMap<String, Rectangle>();
    private final Map<String, Anim.Value> hover = new LinkedHashMap<String, Anim.Value>();
    private final Anim.Value pill = new Anim.Value(0, this);
    private String over = "";

    SidebarPanel(LauncherWindow app) {
        this.app = app;
        setOpaque(true);
        for (String[] p : PAGES) hover.put(p[0], new Anim.Value(0, this));
        hover.put("profile", new Anim.Value(0, this));
        MouseAdapter m = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) { hoverAt(at(e.getPoint())); }
            @Override public void mouseExited(MouseEvent e) { hoverAt(""); }
            @Override public void mouseReleased(MouseEvent e) {
                String id = at(e.getPoint());
                if (id.equals("profile")) {
                    JPopupMenu menu = SidebarPanel.this.app.accountMenu();
                    Rectangle r = regions.get("profile");
                    menu.show(SidebarPanel.this, r.x, r.y - menu.getPreferredSize().height - 6);
                }
                else if (!id.isEmpty()) SidebarPanel.this.app.show(id);
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
        // the drifting light: on Anim's display-paced clock (a 16 ms Swing Timer ran at 30-60 fps on Windows);
        // repaints only when it moved a device pixel. A slow timer re-arms it when the window comes back.
        final Anim.Frame light = now -> {
            if (!isShowing() || app.frame == null || !app.frame.isActive()) return false;
            Point p = lightPos(getHeight());
            if (!p.equals(lastLight)) { lastLight = p; repaint(); }
            return true;
        };
        Timer t = new Timer(250, e -> { if (isShowing() && app.frame != null && app.frame.isActive()) Anim.run(light); });
        t.start();
    }

    void rebuild() { repaint(); }

    { }

    private static final int LIGHT_R = (int) (W * 0.9f);
    private java.awt.image.BufferedImage baseImg, lightImg;
    private String baseKey = "", lightKey = "";
    private final java.util.Map<String, java.awt.image.BufferedImage> kept = new java.util.HashMap<String, java.awt.image.BufferedImage>();
    private Point lastLight = new Point();

    /** The gradient, once per height and theme. */
    private java.awt.image.BufferedImage base(int h) {
        String key = h + Ui.theme + Ui.scale(this);
        if (key.equals(baseKey)) return baseImg;
        java.awt.image.BufferedImage k = kept.get("base:" + key);   // one per theme: switching back is instant
        if (k != null) { baseImg = k; baseKey = key; return k; }
        boolean sunrise = "Sunrise".equals(Ui.theme);
        Color c1 = sunrise ? new Color(0xFF9A4D) : new Color(0x1E1848), c2 = sunrise ? new Color(0xF0567A) : new Color(0x3B1E58),
                c3 = sunrise ? new Color(0x8A3FA6) : new Color(0x6E2A5A);
        baseImg = Ui.layer(this, W, h, false);
        Graphics2D g = Ui.layerGraphics(baseImg, this);
        g.setPaint(new LinearGradientPaint(0, 0, 0, h, new float[]{0f, 0.55f, 1f}, new Color[]{c1, c2, c3}));
        g.fillRect(0, 0, W, h);
        g.dispose();
        baseKey = key;
        if (kept.size() > 7) kept.clear();
        kept.put("base:" + key, baseImg);
        return baseImg;
    }

    private java.awt.image.BufferedImage light() {
        String key = Ui.theme + Ui.scale(this);
        if (key.equals(lightKey)) return lightImg;
        java.awt.image.BufferedImage k = kept.get("light:" + key);
        if (k != null) { lightImg = k; lightKey = key; return k; }
        lightImg = Ui.layer(this, LIGHT_R * 2, LIGHT_R * 2, true);
        Graphics2D g = Ui.layerGraphics(lightImg, this);
        g.setPaint(new RadialGradientPaint(new Point2D.Float(LIGHT_R, LIGHT_R), LIGHT_R, new float[]{0f, 1f},
                new Color[]{new Color(255, 255, 255, "Sunrise".equals(Ui.theme) ? 60 : 34), new Color(255, 255, 255, 0)}));
        g.fillRect(0, 0, LIGHT_R * 2, LIGHT_R * 2);
        g.dispose();
        lightKey = key;
        kept.put("light:" + key, lightImg);
        return lightImg;
    }

    /** Where the light is now, in device pixels. */
    private Point lightPos(int h) {
        double t = System.currentTimeMillis() / 16000.0 * Math.PI * 2;
        double s = Ui.scale(this);
        return new Point((int) Math.round(W * (0.5 + 0.45 * Math.sin(t)) * s), (int) Math.round(h * (0.38 + 0.28 * Math.sin(t * 0.7 + 1)) * s));
    }

    @Override public boolean isOpaque() { return app.focus.get() < 0.001f; }

    @Override public boolean contains(int x, int y) { return app.focus.target() < 0.5f && super.contains(x, y); }

    @Override public Dimension getPreferredSize() { return new Dimension(W, 600); }

    /** The active page moved: slide the pill. */
    void highlight() {
        int i = index(app.page);
        if (i >= 0) pill.to(i, 380, true);
        repaint();
    }

    private int index(String page) {
        String p = page.equals("instance") ? "instances" : page;
        for (int i = 0; i < PAGES.length; i++) if (PAGES[i][0].equals(p)) return i;
        return -1;
    }

    private String at(Point p) {
        for (Map.Entry<String, Rectangle> e : regions.entrySet()) if (e.getValue().contains(p) && !e.getKey().equals("brand")) return e.getKey();
        return "";
    }

    private void hoverAt(String id) {
        if (id.equals(over)) return;
        if (hover.containsKey(over)) hover.get(over).to(0, 200);
        over = id;
        if (hover.containsKey(id)) hover.get(id).to(1, 160);
        setCursor(Cursor.getPredefinedCursor(id.isEmpty() ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
    }

    @Override protected void paintComponent(Graphics g) {
        Graphics2D g2 = Ui.smooth(g);
        int w = W, h = getHeight();
        float vis = 1 - app.focus.get();
        if (vis < 0.005f) { g2.dispose(); return; }
        g2.translate(-W * (1 - Anim.outCubic(vis)) * 0.6, 0);           // slides out to the left in focus mode
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Anim.clamp(vis * 1.2f - 0.1f)));
        boolean sunrise = "Sunrise".equals(Ui.theme);
        // liquid glass: the scene behind, frosted, tinted, with a bright rim and a soft sheen
        java.awt.image.BufferedImage glass = app.home != null && app.home.hero != null ? app.home.hero.glass(W, h) : null;
        if (glass != null) {
            Ui.blit(g2, glass, 0, 0);
            g2.setColor(sunrise ? new Color(255, 236, 225, 70) : new Color(18, 14, 40, 120));
            g2.fillRect(0, 0, w, h);
            g2.setPaint(new LinearGradientPaint(0, 0, w, h * 0.6f, new float[]{0f, 0.35f, 1f},
                    new Color[]{new Color(255, 255, 255, 46), new Color(255, 255, 255, 8), new Color(255, 255, 255, 0)}));
            g2.fillRect(0, 0, w, h);
            g2.setPaint(new GradientPaint(0, h * 0.7f, new Color(0, 0, 0, 0), 0, h, new Color(0, 0, 0, sunrise ? 30 : 60)));
            g2.fillRect(0, 0, w, h);
            g2.setColor(new Color(255, 255, 255, 70));      // rim light on the edge
            g2.fillRect(w - 1, 0, 1, h);
            g2.setColor(new Color(255, 255, 255, 25));
            g2.fillRect(w - 2, 0, 1, h);
        } else Ui.blit(g2, base(h), 0, 0);
        // a soft light drifting slowly through the gradient (a pre-rendered sprite, moved by whole pixels)
        Point lp = lightPos(h);
        if (glass == null) Ui.blit(g2, light(), lp.x / (double) Math.max(1, Ui.scale(this)) - LIGHT_R, lp.y / (double) Math.max(1, Ui.scale(this)) - LIGHT_R);
        g2.setColor(new Color(255, 255, 255, 34));
        g2.fillRect(w - 1, 0, 1, h);
        regions.clear();

        Color white = Color.WHITE, soft = new Color(255, 255, 255, 190), faint = new Color(255, 255, 255, 130);
        int x = 26;
        // brand
        int by = LauncherWindow.unifiedTitleBar() ? 64 : 38;
        markWhite(g2, x, by - 16, 24);
        g2.setFont(Ui.display(2, 15.5f));
        g2.setColor(white);
        HomePage.drawTracked(g2, "SUN CLIENT", x + 34, by, 0.08f);
        g2.setFont(Ui.font(Ui.REGULAR, 10.5f));
        g2.setColor(soft);
        g2.drawString("The Sun always comes", x + 34, by + 17);
        g2.drawString("before the moon.", x + 34, by + 31);
        regions.put("brand", new Rectangle(0, 0, w, by + 26));

        g2.setFont(Ui.font(Ui.SEMIBOLD, 10.5f));
        g2.setColor(faint);
        HomePage.drawTracked(g2, "YOUR LAUNCHER", x, ROW_Y - 18, 0.16f);

        // glass pill under the active page
        float pi = pill.get();
        int py = Math.round(ROW_Y + pi * (ROW_H + ROW_GAP));
        g2.setColor(new Color(255, 255, 255, sunrise ? 60 : 40));
        g2.fill(Ui.rr(14, py, w - 28, ROW_H, 12));
        g2.setColor(new Color(255, 255, 255, 70));
        g2.draw(Ui.rr(14.5, py + 0.5, w - 29, ROW_H - 1, 11.5));
        g2.setColor(white);
        g2.fill(Ui.rr(14, py + 11, 3, ROW_H - 22, 1.5));
        int active = index(app.page);
        for (int i = 0; i < PAGES.length; i++) {
            String id = PAGES[i][0];
            int ry = ROW_Y + i * (ROW_H + ROW_GAP);
            float hv = hover.get(id).get();
            boolean on = i == active;
            g2.setFont(Ui.mono(11f));
            g2.setColor(on ? soft : faint);
            g2.drawString(String.format("%02d", i + 1), x, ry + 25);
            g2.setFont(Ui.font(on ? Ui.SEMIBOLD : Ui.MEDIUM, 14.5f));
            g2.setColor(on ? white : Ui.mix(soft, white, hv));
            g2.drawString(PAGES[i][1], x + 26 + hv * 4, ry + 25.5f);
            if (com.sunclient.net.SunNet.SOON && id.equals("friends")) {      // a small tag at the right edge
                float tx = x + 34 + g2.getFontMetrics().stringWidth(PAGES[i][1]) + 4;
                g2.setFont(Ui.font(Ui.SEMIBOLD, 9.5f));
                int tw = g2.getFontMetrics().stringWidth("SOON");
                g2.setColor(new Color(255, 255, 255, 34));
                g2.fill(Ui.rr(tx, ry + 12, tw + 12, 16, 8));
                g2.setColor(soft);
                g2.drawString("SOON", tx + 6, ry + 23.5f);
            }
            regions.put(id, new Rectangle(14, ry, w - 28, ROW_H));
        }

        // profile
        int pyy = h - 108;
        g2.setColor(new Color(255, 255, 255, 40));
        g2.fillRect(x, pyy - 16, w - x * 2, 1);
        g2.setFont(Ui.font(Ui.SEMIBOLD, 10.5f));
        g2.setColor(faint);
        HomePage.drawTracked(g2, "PROFILE", x, pyy + 4, 0.16f);
        float ph = hover.get("profile").get();
        g2.setColor(new Color(255, 255, 255, (int) (30 * ph)));
        g2.fill(Ui.rr(14, pyy + 12, w - 28, 46, 12));
        face(g2, x, pyy + 19, 32);
        com.sunclient.net.SunNet net = app.net;
        boolean signed = net != null && net.signedIn() && !net.sunName().isEmpty();
        Accounts.Account acc = app.settings.accounts.selected();
        String shown = acc != null ? acc.name : app.settings.username;
        g2.setFont(Ui.font(Ui.SEMIBOLD, 14f));
        g2.setColor(white);
        g2.drawString(Ui.ellipsize(shown, g2.getFontMetrics(), w - x - 80), x + 44, pyy + 33);
        g2.setFont(Ui.font(Ui.REGULAR, 11.5f));
        g2.setColor(soft);
        if (signed && acc != null && acc.microsoft()) {
            String st = net.status();
            g2.setColor(FriendsPage.dot(st));
            g2.fill(new Ellipse2D.Float(x + 44, pyy + 42, 7, 7));
            g2.setColor(soft);
            g2.drawString(("dnd".equals(st) ? "Do not disturb" : "idle".equals(st) ? "Idle" : "offline".equals(st) ? "Appears offline" : "Online") + "  ·  Friends", x + 55, pyy + 50);
        } else g2.drawString(acc == null ? "Not signed in" : acc.microsoft() ? "Microsoft account"
                : app.settings.accounts.usable(acc) ? "Offline account" : "Offline  ·  locked", x + 44, pyy + 50);
        g2.setColor(soft);
        g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        float cx = w - 34, cy = pyy + 35;                       // up and down: opens the account switcher
        g2.draw(new Line2D.Float(cx - 4, cy - 4, cx, cy - 8));
        g2.draw(new Line2D.Float(cx, cy - 8, cx + 4, cy - 4));
        g2.draw(new Line2D.Float(cx - 4, cy + 4, cx, cy + 8));
        g2.draw(new Line2D.Float(cx, cy + 8, cx + 4, cy + 4));
        regions.put("profile", new Rectangle(14, pyy + 12, w - 28, 46));
        g2.setFont(Ui.font(Ui.SEMIBOLD, 9.5f));
        g2.setColor(faint);
        HomePage.drawTracked(g2, "SUN CLIENT " + LauncherWindow.VERSION, x, h - 22, 0.18f);
        g2.dispose();
    }

    /** The mark in white (for the coloured sidebar). */
    static void markWhite(Graphics2D g2, float x, float y, float s) {
        Graphics2D g = (Graphics2D) g2.create();
        g.translate(x, y);
        g.scale(s / 24f, s / 24f);
        g.clip(new Rectangle2D.Float(0, 0, 24, 14.2f));
        g.setColor(new Color(0xFFE6A8));
        g.fill(new Ellipse2D.Float(5, 7, 14, 14));
        g.setClip(null);
        g.setColor(Color.WHITE);
        g.fill(Ui.rr(1.5, 14.6, 21, 1.9, 0.95));
        g.setColor(new Color(255, 255, 255, 150));
        g.fill(Ui.rr(6, 18.2, 12, 1.5, 0.75));
        g.setColor(new Color(255, 255, 255, 80));
        g.fill(Ui.rr(9, 21.2, 6, 1.4, 0.7));
        g.dispose();
    }

    private java.awt.image.BufferedImage head;
    private Skins.Skin headOf;

    /** Your skin's head, front on, with its hat layer standing out a little. */
    private void face(Graphics2D g2, float x, float y, float s) {
        Skins.Skin skin = Skins.get(Skins.nameFor(app.settings), this::repaint);
        if (skin.img == null) return;
        int n = 8 * Math.max(1, (int) Math.round(s * Ui.scale(this) / 9)), edge = n / 16;      // whole device pixels per skin pixel
        if (skin != headOf || head == null || head.getWidth() != n + edge * 2) {
            head = new java.awt.image.BufferedImage(n + edge * 2, n + edge * 2, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = head.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(skin.img, edge, edge, edge + n, edge + n, 8, 8, 16, 16, null);
            g.drawImage(skin.img, 0, 0, n + edge * 2, n + edge * 2, 40, 8, 48, 16, null);
            g.dispose();
            headOf = skin;
        }
        double w = head.getWidth() / Ui.scale(this);
        Ui.blit(g2, head, x + (s - w) / 2, y + (s - w) / 2);
    }
}
