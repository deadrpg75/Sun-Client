package com.vortexclient.launcher;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

/**
 * Home: one full-bleed scene and as little as possible on it. A greeting, a status pill and the focus button at
 * the top, the headline, a big PLAY and the instance chip in the middle, a quiet strip at the bottom. Focus
 * mode (F) fades everything but PLAY away. Everything is painted here so it can animate freely.
 */
final class HomePage extends JPanel {
    private final LauncherWindow app;
    final Hero hero;

    HomePage(LauncherWindow app) {
        super(new BorderLayout());
        this.app = app;
        setOpaque(false);
        hero = new Hero();
        add(hero, BorderLayout.CENTER);
    }

    void rebuild() { hero.repaint(); }
    void refreshPlay() { hero.repaint(); }
    void refreshActivity() {}
    void setStatus(String s, Color c) { hero.repaint(); }

    /** A tour target on Home, in this page's coordinates (null if unknown). */
    Rectangle target(String id) { return hero.regions.get(id); }

    final class Hero extends JComponent {
        private final Map<String, BufferedImage> scenes = new HashMap<String, BufferedImage>();
        final Map<String, Rectangle> regions = new HashMap<String, Rectangle>();
        /** In focus mode PLAY shows while the mouse moves and fades out 5 s after it stops. */
        private final Anim.Value peek = new Anim.Value(0, this);
        private long movedAt;
        private static final long PEEK_MS = 5000;

        private final Anim.Value playHover = new Anim.Value(0, this), chipHover = new Anim.Value(0, this),
                focusHover = new Anim.Value(0, this), press = new Anim.Value(0, this), intro = new Anim.Value(0, this);
        private String over = "";
        private final Timer drift;
        private static final int DRIFT = 14;
        private BufferedImage bgLayer;
        private final Map<String, BufferedImage> layers = new HashMap<String, BufferedImage>();
        private String bgKey = "";
        private float offset;
        private int lastDx = Integer.MIN_VALUE, lastDy;

        /** Photo, colour wash and the legibility gradients, rendered once per size and theme. */
        private BufferedImage glassImg;
        private String glassKey = "";

        /**
         * The photo behind the sidebar, frosted: the left {@code w} logical px of the scene, blurred, at device
         * resolution (for the liquid-glass sidebar). Null until Home has painted once.
         */
        BufferedImage glass(int w, int h) {
            if (bgLayer == null) return null;
            String key = bgKey + "|" + w + "x" + h;
            if (key.equals(glassKey)) return glassImg;
            double s = Ui.scale(this);
            int cw = Math.min(bgLayer.getWidth(), (int) Math.ceil(w * s)), ch = Math.min(bgLayer.getHeight(), (int) Math.ceil(h * s));
            BufferedImage crop = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = crop.createGraphics();
            g.drawImage(bgLayer, (int) Math.round(-DRIFT * s), 0, null);
            g.dispose();
            glassImg = Ui.Images.blur(crop, 5);
            glassKey = key;
            return glassImg;
        }

        private BufferedImage backdrop(int w, int h) {
            String key = w + "x" + h + ":" + Ui.theme + ":" + Ui.scale(this) + ":" + app.settings.backgroundImage;
            if (key.equals(bgKey) && bgLayer != null) return bgLayer;
            BufferedImage kept = layers.get(key);              // one per theme, so switching back is instant
            if (kept != null) { bgLayer = kept; bgKey = key; return kept; }
            int lw = w + DRIFT * 2, lh = h + DRIFT;
            BufferedImage layer = Ui.layer(this, lw, lh, false);
            Graphics2D g = Ui.layerGraphics(layer, this);
            g.setColor(Ui.SKY_TOP);
            g.fillRect(0, 0, lw, lh);
            BufferedImage img = scene();
            if (img != null) {
                double s = Math.max(lw / (double) img.getWidth(), lh / (double) img.getHeight());
                int iw = (int) Math.ceil(img.getWidth() * s), ih = (int) Math.ceil(img.getHeight() * s);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(img, (lw - iw) / 2, (lh - ih) / 2, iw, ih, null);
            }
            // light: a warm wash; dark: deeper dusk. Then fades for legible text, top and bottom.
            if (Ui.LIGHT) { g.setColor(new Color(255, 236, 214, 46)); g.fillRect(0, 0, lw, lh); }
            else { g.setColor(new Color(16, 10, 36, 70)); g.fillRect(0, 0, lw, lh); }
            g.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 120), 0, lh * 0.32f, new Color(0, 0, 0, 0)));
            g.fillRect(0, 0, lw, (int) (lh * 0.32f) + 1);
            g.setPaint(new GradientPaint(0, lh * 0.5f, new Color(0, 0, 0, 0), 0, lh, new Color(0, 0, 0, 165)));
            g.fillRect(0, (int) (lh * 0.5f), lw, lh - (int) (lh * 0.5f));
            float cx = SidebarPanel.W + (w - SidebarPanel.W) / 2f + DRIFT;
            g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, lh * 0.55f), Math.max(lw, lh) * 0.45f,
                    new float[]{0f, 1f}, new Color[]{new Color(0, 0, 0, 70), new Color(0, 0, 0, 0)}));
            g.fillRect(0, 0, lw, lh);
            g.dispose();
            bgLayer = layer;
            bgKey = key;
            if (layers.size() > 3) layers.clear();
            layers.put(key, layer);
            return layer;
        }

        /** Repaints only when the drift moved a whole device pixel (or something pulses). */
        private void ambient() {
            if (!isShowing() || app.frame == null || !app.frame.isActive()) return;
            long now = System.currentTimeMillis();
            double t = (now % 90000L) / 90000.0;
            double s = Ui.scale(this);
            int dx = (int) Math.round(Math.sin(t * Math.PI * 2) * DRIFT * s), dy = (int) Math.round(Math.cos(t * Math.PI * 2) * DRIFT * 0.5 * s);
            if (dx != lastDx || dy != lastDy) { lastDx = dx; lastDy = dy; repaint(); return; }
            if (app.focus.get() > 0.01f) {                         // the screensaver pans
                if (peek.target() > 0.5f && now - movedAt > PEEK_MS && !"play".equals(over)) peek.to(0, 700);
                repaint();
                return;
            }
            Rectangle p = regions.get("play");                 // PLAY's glow breathes
            if (p != null) repaint(p.x - 70, p.y - 60, p.width + 140, p.height + 130);
            Rectangle st = regions.get("status");
            if (st != null && app.launching) repaint(st);
        }

        Hero() {
            setOpaque(true);
            MouseAdapter m = new MouseAdapter() {
                @Override public void mouseMoved(MouseEvent e) {
                    if (app.focus.target() > 0.5f) {
                        movedAt = System.currentTimeMillis();
                        if (peek.target() < 0.5f) peek.to(1, 260);
                    }
                    hover(e.getPoint());
                }
                @Override public void mouseExited(MouseEvent e) { hover(new Point(-1, -1)); }
                @Override public void mousePressed(MouseEvent e) { if ("play".equals(over)) press.to(1, 90); }
                @Override public void mouseReleased(MouseEvent e) {
                    press.to(0, 260, true);
                    String id = at(e.getPoint());
                    if ("play".equals(id)) app.play();
                    else if ("chip".equals(id)) app.showInstancePicker(Hero.this, regions.get("chip"));
                    else if ("focus".equals(id)) app.toggleFocus();
                    else if (id != null && id.startsWith("ver:")) app.selectVersion(GameVersion.of(id.substring(4)));
                    else if (id == null && app.focus.target() > 0.5f) app.toggleFocus();   // click the empty scene to come back
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
            // the scene drifts slowly; ambient() repaints only what actually changed
            drift = new Timer(16, e -> ambient());
            drift.setCoalesce(true);
            drift.start();
            addHierarchyListener(e -> { if (isShowing() && intro.target() == 0) intro.to(1, 1100); });
        }

        private String at(Point p) {
            for (GameVersion v : GameVersion.ALL) {
                Rectangle r = regions.get("ver:" + v.id);
                if (r != null && r.contains(p) && app.focus.get() < 0.5f) return "ver:" + v.id;
            }
            for (String id : new String[]{"play", "chip", "focus"}) {
                Rectangle r = regions.get(id);
                if (r != null && r.contains(p)) {
                    if (app.focus.get() > 0.5f && (!"play".equals(id) || peek.get() < 0.3f)) continue;   // hidden in focus mode, PLAY until the mouse moves
                    return id;
                }
            }
            return null;
        }

        private void hover(Point p) {
            String id = at(p);
            if (id == null) id = "";
            if (id.equals(over)) return;
            over = id;
            playHover.to("play".equals(id) ? 1 : 0, 220);
            chipHover.to("chip".equals(id) ? 1 : 0, 180);
            focusHover.to("focus".equals(id) ? 1 : 0, 180);
            repaint();
            setCursor(Cursor.getPredefinedCursor(id.isEmpty() ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
        }

        private BufferedImage scene() {
            String key = Ui.theme;
            BufferedImage img = scenes.get(key);
            if (img == null && !scenes.containsKey(key)) {
                try (InputStream in = HomePage.class.getResourceAsStream("Sunrise".equals(key) ? "/art/hero_sunrise.jpg" : "/art/hero_sunset.jpg")) {
                    img = in == null ? null : ImageIO.read(in);
                } catch (Exception ignored) {}
                if (app.backdrop != null && !app.settings.backgroundImage.isEmpty()) img = app.backdrop;
                scenes.put(key, img);
            }
            return img;
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int w = getWidth(), h = getHeight();
            long now = System.currentTimeMillis();
            float focus = app.focus.get(), show = 1 - focus, in = intro.get();

            // ---- the scene: a cached layer (photo + washes, slightly oversized) that drifts by whole device pixels
            BufferedImage bg = backdrop(w, h);
            double t = (now % 90000L) / 90000.0;
            g2.setColor(Ui.SKY_TOP);
            g2.fillRect(0, 0, w, h);
            if (bg != null) Ui.blit(g2, bg, -DRIFT + Math.sin(t * Math.PI * 2) * DRIFT, -DRIFT * 0.5 + Math.cos(t * Math.PI * 2) * DRIFT * 0.5);
            if (focus > 0) screensaver(g2, w, h, focus, now);
            // everything else is laid out in the part right of the sidebar (all of it in focus mode)
            float ox = SidebarPanel.W * (1 - focus);
            g2.translate(ox, 0);
            w = Math.round(w - ox);
            offset = ox;

            Color white = Color.WHITE, soft = new Color(255, 255, 255, 190), gold = new Color(0xFFD58A);
            int m = 48;
            regions.clear();

            // ---- top: greeting (left), status + focus (right)
            Composite base = g2.getComposite();
            alpha(g2, show * in);
            float slide = (1 - in) * 14 + focus * -18;
            g2.setFont(Ui.display(1, 16f));
            g2.setColor(white);
            g2.drawString(greeting() + ", " + app.settings.username + ".", m, 58 + slide);
            g2.setFont(Ui.font(Ui.REGULAR, 12.5f));
            g2.setColor(soft);
            g2.drawString(app.selected() == null ? "" : "Ready when you are.", m, 80 + slide);

            String st = app.running ? "PLAYING" : app.launching ? "LAUNCHING" : "READY TO PLAY";
            Color dot = app.running ? new Color(0x7CE3A6) : app.launching ? gold : new Color(0x7CE3A6);
            g2.setFont(Ui.font(Ui.SEMIBOLD, 11f));
            FontMetrics fm = g2.getFontMetrics();
            int sw = trackedWidth(g2, st, 0.12f) + 34, sx = w - m - sw - 46, sy = 38 + (int) slide;
            g2.setColor(new Color(0, 0, 0, 90));
            g2.fill(Ui.rr(sx, sy, sw, 28, 14));
            g2.setColor(new Color(255, 255, 255, 30));
            g2.draw(Ui.rr(sx + 0.5, sy + 0.5, sw - 1, 27, 13.5));
            float pulse = 0.6f + 0.4f * (float) Math.sin(now / 420.0);
            g2.setColor(Ui.alpha(dot, (int) (255 * (app.launching ? pulse : 1))));
            g2.fill(new Ellipse2D.Float(sx + 13, sy + 11, 6, 6));
            g2.setColor(white);
            drawTracked(g2, st, sx + 25, sy + 18.5f, 0.12f);
            put("status", new Rectangle(sx, sy, sw, 28));

            // focus button: an eye; in focus mode it stays as the way back
            int fx = w - m - 36, fy = sy - 4;
            float fh = focusHover.get();
            g2.setComposite(base);
            alpha(g2, in * (0.55f + 0.45f * show));
            g2.setColor(new Color(0, 0, 0, 90 + (int) (50 * fh)));
            g2.fill(new Ellipse2D.Float(fx, fy, 36, 36));
            g2.setColor(new Color(255, 255, 255, 40 + (int) (60 * fh)));
            g2.draw(new Ellipse2D.Float(fx + 0.5f, fy + 0.5f, 35, 35));
            eye(g2, fx + 18, fy + 18, focus > 0.5f, white);
            put("focus", new Rectangle(fx, fy, 36, 36));

            // ---- centre: eyebrow, headline, sub
            g2.setComposite(base);
            float cy = h * 0.5f;
            alpha(g2, show * Anim.outCubic(in * 1.3f - 0.1f));
            float up = (1 - Anim.outCubic(in)) * 24;

            // ---- the game version, first and big: each has its own instances
            {
                GameVersion cur = app.version();
                int n = GameVersion.ALL.length, segW = 188, segH = 48, gap = 6;
                int total = n * segW + (n - 1) * gap + 12;
                float vx = w / 2f - total / 2f, vy = cy - 214 + up;
                g2.setColor(new Color(0, 0, 0, 78));
                g2.fill(Ui.rr(vx, vy, total, segH + 12, (segH + 12) / 2f));
                g2.setColor(new Color(255, 255, 255, 40));
                g2.draw(Ui.rr(vx + 0.5, vy + 0.5, total - 1, segH + 11, (segH + 11) / 2f));
                for (int i = 0; i < n; i++) {
                    GameVersion v = GameVersion.ALL[i];
                    boolean on = v == cur, hov = ("ver:" + v.id).equals(over);
                    float qx = vx + 6 + i * (segW + gap), sy2 = vy + 6;
                    if (on) {
                        g2.setPaint(new GradientPaint(qx, sy2, new Color(0xFFE29E), qx, sy2 + segH, new Color(0xFFB54D)));
                        g2.fill(Ui.rr(qx, sy2, segW, segH, segH / 2f));
                    } else if (hov) {
                        g2.setColor(new Color(255, 255, 255, 34));
                        g2.fill(Ui.rr(qx, sy2, segW, segH, segH / 2f));
                    }
                    Color ink = on ? new Color(0x241708) : white;
                    g2.setFont(Ui.display(1, 19f));
                    FontMetrics vf = g2.getFontMetrics();
                    String sub2 = v.title + "  ·  " + v.loader;
                    Font sf = Ui.font(Ui.MEDIUM, 11f);
                    int sw2 = g2.getFontMetrics(sf).stringWidth(sub2);
                    int idw = vf.stringWidth(v.id);
                    float tx = qx + segW / 2f - Math.max(idw, sw2) / 2f;
                    g2.setColor(ink);
                    g2.drawString(v.id, tx, sy2 + 23);
                    g2.setFont(sf);
                    g2.setColor(on ? new Color(0x6B4A1E) : soft);
                    g2.drawString(sub2, tx, sy2 + 39);
                    put("ver:" + v.id, new Rectangle((int) qx, (int) sy2, segW, segH));
                }
            }
            g2.setFont(Ui.font(Ui.SEMIBOLD, 11f));
            g2.setColor(gold);
            String eb = "WELCOME TO SUN CLIENT";
            drawTracked(g2, eb, w / 2f - trackedWidth(g2, eb, 0.22f) / 2f, cy - 118 + up, 0.22f);
            String head = "Sunrise".equals(Ui.theme) ? "First light." : "Golden hour.";
            g2.setFont(Ui.display(0, Math.min(72f, Math.max(44f, w * 0.055f))));
            fm = g2.getFontMetrics();
            g2.setColor(new Color(0, 0, 0, 60));
            g2.drawString(head, w / 2f - fm.stringWidth(head) / 2f + 1, cy - 50 + up + 2);
            g2.setColor(white);
            g2.drawString(head, w / 2f - fm.stringWidth(head) / 2f, cy - 50 + up);
            g2.setFont(Ui.font(Ui.REGULAR, 15f));
            fm = g2.getFontMetrics();
            String sub = "The Sun always comes before the moon.";
            g2.setColor(soft);
            g2.drawString(sub, w / 2f - fm.stringWidth(sub) / 2f, cy - 18 + up);

            // ---- PLAY (in focus mode it moves to the exact centre and shows while the mouse moves)
            g2.setComposite(base);
            alpha(g2, Anim.clamp(in * 1.6f - 0.3f) * Math.max(1 - focus, focus * peek.get()));   // the screensaver shows PLAY while the mouse moves
            float ph = 58, pw = 236, hv = playHover.get(), pr = press.get();
            float py = (cy + 8) * (1 - focus) + (h / 2f - ph / 2f) * focus - hv * 2 + pr * 1.5f + up * 0.6f;
            float px = w / 2f - pw / 2f;
            float scale = 1 + hv * 0.02f - pr * 0.03f;
            AffineTransform keep = g2.getTransform();
            g2.translate(w / 2f, py + ph / 2f);
            g2.scale(scale, scale);
            g2.translate(-w / 2f, -(py + ph / 2f));
            float glow = 0.5f + 0.5f * (float) Math.sin(now / 900.0);
            for (int i = 5; i >= 1; i--) {
                g2.setColor(new Color(255, 190, 90, (int) ((10 + 8 * glow + 14 * hv) / i)));
                g2.fill(Ui.rr(px - i * 6, py - i * 5 + 6, pw + i * 12, ph + i * 10, ph / 2f + i * 6));
            }
            boolean busy = app.launching || app.running;
            Color ta = busy ? new Color(0xE9DCC4) : Ui.mix(new Color(0xFFE29E), new Color(0xFFF0C8), hv),
                    tb = busy ? new Color(0xC9B89A) : Ui.mix(new Color(0xFFB54D), new Color(0xFFC766), hv);
            g2.setPaint(new GradientPaint(px, py, ta, px, py + ph, tb));
            g2.fill(Ui.rr(px, py, pw, ph, ph / 2f));
            g2.setColor(new Color(255, 255, 255, 120));
            g2.draw(Ui.rr(px + 0.5, py + 0.5, pw - 1, ph - 1, ph / 2f));
            if (app.launching) {                 // a shimmer runs across while the game starts
                float sxm = px + ((now % 1400L) / 1400f) * (pw + 120) - 60;
                Shape clip = g2.getClip();
                g2.clip(Ui.rr(px, py, pw, ph, ph / 2f));
                g2.setPaint(new GradientPaint(sxm - 50, 0, new Color(255, 255, 255, 0), sxm, 0, new Color(255, 255, 255, 140), true));
                g2.fillRect((int) sxm - 50, (int) py, 100, (int) ph);
                g2.setClip(clip);
            }
            String label = app.running ? "PLAYING" : app.launching ? "LAUNCHING" : "PLAY";
            g2.setFont(Ui.display(2, 17f));
            int lw = trackedWidth(g2, label, 0.2f);
            float lx = w / 2f - (lw + (busy ? 0 : 22)) / 2f;
            Color ink = new Color(0x241708);
            if (!busy) {
                Path2D tri = new Path2D.Float();
                tri.moveTo(lx, py + ph / 2f - 7); tri.lineTo(lx + 11, py + ph / 2f); tri.lineTo(lx, py + ph / 2f + 7); tri.closePath();
                g2.setColor(ink);
                g2.fill(tri);
                lx += 22;
            }
            g2.setColor(ink);
            drawTracked(g2, label, lx, py + ph / 2f + 6, 0.2f);
            g2.setTransform(keep);
            put("play", new Rectangle((int) px, (int) py, (int) pw, (int) ph));

            // ---- instance chip under PLAY
            g2.setComposite(base);
            alpha(g2, show * Anim.clamp(in * 1.6f - 0.45f));
            Instance sel = app.selected();
            if (sel != null) {
                String chip = sel.name + "   ·   " + sel.game().label();
                g2.setFont(Ui.font(Ui.MEDIUM, 13f));
                fm = g2.getFontMetrics();
                float ch = chipHover.get();
                int cw = fm.stringWidth(chip) + 46, cx = (int) (w / 2f - cw / 2f), cyy = (int) (py + ph + 18);
                g2.setColor(new Color(0, 0, 0, 70 + (int) (50 * ch)));
                g2.fill(Ui.rr(cx, cyy, cw, 30, 15));
                g2.setColor(new Color(255, 255, 255, 34 + (int) (50 * ch)));
                g2.draw(Ui.rr(cx + 0.5, cyy + 0.5, cw - 1, 29, 14.5));
                g2.setColor(white);
                g2.drawString(chip, cx + 16, cyy + 19.5f);
                chevron(g2, cx + cw - 20, cyy + 15, soft);
                put("chip", new Rectangle(cx, cyy, cw, 30));
                if (sel.recommended) {
                    g2.setFont(Ui.font(Ui.MEDIUM, 11.5f));
                    fm = g2.getFontMetrics();
                    String rec = "Recommended for max FPS";
                    g2.setColor(gold);
                    g2.drawString(rec, w / 2f - fm.stringWidth(rec) / 2f, cyy + 52);
                }
                if (!sel.modern() && Addons.optifine(sel.mods()) == null) {
                    g2.setFont(Ui.font(Ui.MEDIUM, 11.5f));
                    fm = g2.getFontMetrics();
                    String of = "Tip: add OptiFine for the biggest FPS boost (Instances → Mods)";
                    g2.setColor(soft);
                    g2.drawString(of, w / 2f - fm.stringWidth(of) / 2f, cyy + (sel.recommended ? 72 : 52));
                }
            }

            // ---- bottom strip
            g2.setComposite(base);
            alpha(g2, show * in);
            float by = h - 64 + focus * 20;
            g2.setColor(new Color(255, 255, 255, 34));
            g2.fillRect(m, (int) by - 22, w - m * 2, 1);
            g2.setFont(Ui.font(Ui.SEMIBOLD, 10.5f));
            g2.setColor(gold);
            drawTracked(g2, "SOLAR MODS  ·  BUILT IN", m, by, 0.18f);
            g2.setFont(Ui.font(Ui.REGULAR, 13.5f));
            g2.setColor(white);
            g2.drawString(app.version().modern()
                    ? "Low Shield, Low Fire, Small Totem, Sunburn, kits for sword, axe, mace and crystal. Right Shift in game."
                    : "Afterglow, Halo, Sundial, Gravity and 30 more. Right Shift in game.", m, by + 20);
            g2.setFont(Ui.font(Ui.MEDIUM, 11.5f));
            fm = g2.getFontMetrics();
            String hint = "F  ·  focus";
            g2.setColor(soft);
            g2.drawString(hint, w - m - ThemePill.W - 24 - fm.stringWidth(hint), by + 20);

            // focus mode: a whisper of how to get back, fading out
            g2.setComposite(base);
            float back = focus * Anim.clamp(1 - (now - app.focusAt) / 2600f);
            if (back > 0.01f) {
                alpha(g2, back);
                g2.setFont(Ui.font(Ui.MEDIUM, 12.5f));
                fm = g2.getFontMetrics();
                String s = "Press F, Esc or click anywhere to wake";
                g2.setColor(soft);
                g2.drawString(s, w / 2f - fm.stringWidth(s) / 2f, h - 46);
                repaint();
            }
            g2.dispose();
        }

        // ------------------------------------------------------------------ screensaver (F)

        private final java.util.List<String> panoKeys = new java.util.ArrayList<String>();
        private final Map<String, BufferedImage> panoLayers = new HashMap<String, BufferedImage>();
        private final Map<String, BufferedImage> panoSources = new HashMap<String, BufferedImage>();
        private long panoListAt;

        /** Built-in panorama of the theme, then every image in the panoramas folder. */
        private java.util.List<String> panoramas() {
            long now = System.currentTimeMillis();
            if (now - panoListAt > 5000 || panoKeys.isEmpty()) {
                panoListAt = now;
                panoKeys.clear();
                panoKeys.add("Sunrise".equals(Ui.theme) ? "res:/art/pano_sunrise.jpg" : "res:/art/pano_sunset.jpg");
                java.io.File[] fs = app.panoramaDir().listFiles();
                if (fs != null) {
                    java.util.Arrays.sort(fs);
                    for (java.io.File f : fs) {
                        String n = f.getName().toLowerCase(java.util.Locale.ROOT);
                        if (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png")) panoKeys.add("file:" + f.getAbsolutePath());
                    }
                }
            }
            return panoKeys;
        }

        private BufferedImage source(String key) {
            if (panoSources.containsKey(key)) return panoSources.get(key);
            BufferedImage img = null;
            try {
                if (key.startsWith("res:")) { try (InputStream in = HomePage.class.getResourceAsStream(key.substring(4))) { img = in == null ? null : ImageIO.read(in); } }
                else img = ImageIO.read(new java.io.File(key.substring(5)));
            } catch (Exception ignored) {}
            panoSources.put(key, img);
            return img;
        }

        /** The panorama scaled to fill the height (device resolution), at least 30% wider than the window so it can pan. */
        private BufferedImage panoLayer(String key, int w, int h) {
            String k = key + "|" + w + "x" + h + "|" + Ui.scale(this);
            BufferedImage l = panoLayers.get(k);
            if (l != null) return l;
            BufferedImage src = source(key);
            if (src == null) return null;
            double sc = Math.max(h / (double) src.getHeight(), w * 1.3 / src.getWidth());
            int lw = (int) Math.ceil(src.getWidth() * sc), lh = (int) Math.ceil(src.getHeight() * sc);
            l = Ui.layer(this, lw, lh, false);
            Graphics2D g = Ui.layerGraphics(l, this);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(src, 0, 0, lw, lh, null);
            g.dispose();
            if (panoLayers.size() > 6) panoLayers.clear();
            panoLayers.put(k, l);
            return l;
        }

        /** Slowly pans across the panorama, back and forth; every 45 s it crossfades to the next one. */
        private void screensaver(Graphics2D g2, int w, int h, float focus, long now) {
            java.util.List<String> list = panoramas();
            long t = now - app.focusAt;
            int idx = (int) ((t / 45000) % list.size()), next = (idx + 1) % list.size();
            float fadeNext = list.size() > 1 ? Anim.clamp(((t % 45000) - 43000) / 2000f) : 0;
            Composite keep = g2.getComposite();
            drawPano(g2, list.get(idx), w, h, t, focus);
            if (fadeNext > 0) drawPano(g2, list.get(next), w, h, t, focus * fadeNext);
            g2.setComposite(keep);
            // a quiet clock, bottom left
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Anim.clamp(focus * 1.2f - 0.2f) * 0.9f));
            String time = new java.text.SimpleDateFormat("h:mm").format(new java.util.Date(now));
            String date = new java.text.SimpleDateFormat("EEEE, d MMMM").format(new java.util.Date(now));
            g2.setFont(Ui.display(0, 64f));
            g2.setColor(new Color(255, 255, 255, 230));
            g2.drawString(time, 56, h - 84);
            g2.setFont(Ui.font(Ui.MEDIUM, 15f));
            g2.drawString(date, 60, h - 54);
            g2.setComposite(keep);
        }

        private void drawPano(Graphics2D g2, String key, int w, int h, long t, float alpha) {
            BufferedImage l = panoLayer(key, w, h);
            if (l == null) return;
            double s = Ui.scale(this);
            double lw = l.getWidth() / (double) s, range = Math.max(0, lw - w);
            double period = Math.max(60000, range * 120);           // about 8 px per second
            double ph = (t % (long) period) / period, k = ph < 0.5 ? ph * 2 : 2 - ph * 2;
            k = k * k * (3 - 2 * k);                                 // ease at the ends
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Anim.clamp(alpha)));
            Ui.blit(g2, l, -range * k, (h - l.getHeight() / (double) s) / 2);
        }

        /** Records a clickable area (painting is shifted right of the sidebar by {@code offset}). */
        private void put(String id, Rectangle r) { r.x += Math.round(offset); regions.put(id, r); }

        private void alpha(Graphics2D g2, float a) {
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Anim.clamp(a)));
        }

        private String greeting() {
            int hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            return hr < 5 ? "Up late" : hr < 12 ? "Good morning" : hr < 17 ? "Good afternoon" : hr < 22 ? "Good evening" : "Good night";
        }
    }

    // ------------------------------------------------------------------ painting bits

    static int trackedWidth(Graphics2D g2, String s, float em) {
        FontMetrics fm = g2.getFontMetrics();
        float sp = g2.getFont().getSize2D() * em, w = 0;
        for (int i = 0; i < s.length(); i++) w += fm.charWidth(s.charAt(i)) + (i < s.length() - 1 ? sp : 0);
        return (int) w;
    }

    static void drawTracked(Graphics2D g2, String s, float x, float y, float em) {
        FontMetrics fm = g2.getFontMetrics();
        float sp = g2.getFont().getSize2D() * em;
        for (int i = 0; i < s.length(); i++) {
            String c = String.valueOf(s.charAt(i));
            g2.drawString(c, x, y);
            x += fm.stringWidth(c) + sp;
        }
    }

    static void chevron(Graphics2D g2, float cx, float cy, Color c) {
        g2.setColor(c);
        g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D p = new Path2D.Float();
        p.moveTo(cx - 4, cy - 2); p.lineTo(cx, cy + 2); p.lineTo(cx + 4, cy - 2);
        g2.draw(p);
    }

    static void eye(Graphics2D g2, float cx, float cy, boolean closed, Color c) {
        g2.setColor(c);
        g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D lid = new Path2D.Float();
        lid.moveTo(cx - 8, cy);
        lid.quadTo(cx, cy - (closed ? 1 : 7), cx + 8, cy);
        if (!closed) lid.quadTo(cx, cy + 7, cx - 8, cy);
        g2.draw(lid);
        if (closed) {
            for (int i = -1; i <= 1; i++) g2.draw(new Line2D.Float(cx + i * 4, cy + 1, cx + i * 5, cy + 4));
        } else {
            g2.fill(new Ellipse2D.Float(cx - 2.6f, cy - 2.6f, 5.2f, 5.2f));
        }
    }
}
