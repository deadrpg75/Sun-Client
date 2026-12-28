package com.sunclient.launcher;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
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

    /** Design checks: pretend the mouse is over a region (e.g. "qp:1"). */
    void testHover(String id) { hero.hoverId(id); }

    /** Design checks: the Play card's mode ("instance" / "server"). */
    void testMode(String mode) { hero.setMode(mode); }

    /** A tour target on Home, in this page's coordinates (null if unknown). */
    Rectangle target(String id) { return hero.regions.get(id); }

    /** Light: a warm wash; dark: deeper dusk. Then fades for legible text, top and bottom. In layer logical px. */
    static void washes(Graphics2D g, int lw, int lh, int w, boolean light) {
        if (light) { g.setColor(new Color(255, 236, 214, 46)); g.fillRect(0, 0, lw, lh); }
        else { g.setColor(new Color(16, 10, 36, 70)); g.fillRect(0, 0, lw, lh); }
        g.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 120), 0, lh * 0.32f, new Color(0, 0, 0, 0)));
        g.fillRect(0, 0, lw, (int) (lh * 0.32f) + 1);
        g.setPaint(new GradientPaint(0, lh * 0.5f, new Color(0, 0, 0, 0), 0, lh, new Color(0, 0, 0, 165)));
        g.fillRect(0, (int) (lh * 0.5f), lw, lh - (int) (lh * 0.5f));
        float cx = SidebarPanel.W + (w - SidebarPanel.W) / 2f + Hero.DRIFT;
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, lh * 0.55f), Math.max(lw, lh) * 0.45f,
                new float[]{0f, 1f}, new Color[]{new Color(0, 0, 0, 70), new Color(0, 0, 0, 0)}));
        g.fillRect(0, 0, lw, lh);
    }

    final class Hero extends JComponent {
        private final Map<String, BufferedImage> scenes = new HashMap<String, BufferedImage>();
        final Map<String, Rectangle> regions = new HashMap<String, Rectangle>();
        /** In focus mode PLAY shows while the mouse moves and fades out 5 s after it stops. */
        private final Anim.Value peek = new Anim.Value(0, this);
        private long movedAt;
        private static final long PEEK_MS = 5000;

        private final Anim.Value playHover = new Anim.Value(0, this), chipHover = new Anim.Value(0, this),
                focusHover = new Anim.Value(0, this), folderHover = new Anim.Value(0, this), deskHover = new Anim.Value(0, this), press = new Anim.Value(0, this), intro = new Anim.Value(0, this);
        private String over = "";
        /** The Play card's Instances | Servers slider (0 = instances, 1 = servers). */
        private final Anim.Value modeKnob = new Anim.Value("server".equals(app.settings.playMode) ? 1 : 0, this);
        private final Timer drift;
        private static final int DRIFT = 14;
        private BufferedImage bgLayer;
        private final Map<String, BufferedImage> layers = new HashMap<String, BufferedImage>();
        private String bgKey = "";
        private float offset;
        private int lastDx = Integer.MIN_VALUE, lastDy;

        /** The animated background (null if it isn't bundled); used unless a custom background image is set. */
        private final HeroMotion motion = HeroMotion.load(HomePage::washes, () -> SwingUtilities.invokeLater(this::motionReady));
        /** The background is the rendered video itself (art/home-loop.mp4); if it can't play here, the still frame shows. */
        private volatile HomeVideo video;           // opened beside the window: until then the still frame shows

        /**
         * What the decoding thread needs to put a video frame on screen: the backdrop layer's size and scale, where
         * the photo sits in it, the washes and the sun's glow. Set while painting; the key says which layer it fits.
         */
        private final class Spec {
            final String key; final int dw, dh; final double s, px, py, ps; final BufferedImage wash; final HeroMotion.Patch glow;
            Spec(String key, int dw, int dh, double s, double px, double py, double ps, BufferedImage wash, HeroMotion.Patch glow) {
                this.key = key; this.dw = dw; this.dh = dh; this.s = s; this.px = px; this.py = py; this.ps = ps; this.wash = wash; this.glow = glow;
            }
        }
        private volatile Spec spec;
        /** Two finished scenes (video frame + washes + glow at device resolution); {@link #ready} is the newest. */
        private final BufferedImage[] composed = new BufferedImage[2];
        private volatile int ready = -1;
        private volatile String readyKey = "";

        // Sunrise <-> Sunset: the video plays on and only its colour wash fades over (see LauncherWindow.switchTheme)
        private static final long FADE = 450;
        private volatile BufferedImage oldWash;
        private volatile long fadeAt;
        private HeroMotion.Patch lastGlow;
        private String lastGlowSize = "";

        /** Before the theme changes: keep the present look to fade from. False when no video is on screen. */
        /** The video is playing on screen: a theme switch can show it live through the growing circle. */
        private String headOf(String theme) { return "Sunrise".equals(theme) ? "First light." : "Golden hour."; }

        private void headline(Graphics2D g2, FontMetrics fm, String head, int w, float y, Color white) {
            g2.setColor(new Color(0, 0, 0, 60));
            g2.drawString(head, w / 2f - fm.stringWidth(head) / 2f + 1, y + 2);
            g2.setColor(white);
            g2.drawString(head, w / 2f - fm.stringWidth(head) / 2f, y);
        }

        boolean liveVideo() {
            return playingVideo() && isShowing() && ready >= 0 && washLayer != null && app.frame != null
                    && (app.frame.isActive() || System.getProperty("sun.shots") != null || Boolean.getBoolean("sun.perf"));
        }

        boolean fadeTheme() {
            if (!playingVideo() || !isShowing() || ready < 0 || washLayer == null || app.frame == null || !app.frame.isActive() && System.getProperty("sun.shots") == null && !Boolean.getBoolean("sun.perf")) return false;
            long now = System.currentTimeMillis(), gone = now - fadeAt;
            oldWash = washLayer;
            fadeAt = gone < FADE ? now - (FADE - gone) : now;      // switched back half way: turn round from here
            return true;
        }

        /** Same window size and scale, whatever the theme. */
        private String sizeOf(String key) { return key.replace(":Sunrise:", ":").replace(":Sunset:", ":"); }

        /**
         * On the video thread, once per new frame: draws it scaled, with the washes and the glow, into the back
         * buffer. Painting then only copies that one image (scaling the frame on every repaint cost 15-20 ms).
         */
        private void compose() {
            Spec sp = spec;
            BufferedImage frame = video == null ? null : video.frame();
            if (sp == null || frame == null || motion == null || motion.base == null) return;
            int i = ready == 0 ? 1 : 0;
            BufferedImage out = composed[i];
            if (out == null || out.getWidth() != sp.dw || out.getHeight() != sp.dh)
                composed[i] = out = new BufferedImage(sp.dw, sp.dh, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.scale(sp.s, sp.s);
            g.translate(sp.px, sp.py);
            g.scale(sp.ps * motion.base.getWidth() / video.width, sp.ps * motion.base.getHeight() / video.height);
            g.drawImage(frame, 0, 0, null);
            g.setTransform(new AffineTransform());
            BufferedImage old = oldWash;
            float t = (System.currentTimeMillis() - fadeAt) / (float) FADE;
            if (old != null && t < 1 && old.getWidth() == sp.wash.getWidth() && old.getHeight() == sp.wash.getHeight()) {
                t = Anim.inOutCubic(Math.max(0, t));
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 1 - t));
                g.drawImage(old, 0, 0, null);
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, t));
                g.drawImage(sp.wash, 0, 0, null);
                g.setComposite(AlphaComposite.SrcOver);
            } else {
                if (old != null && t >= 1) oldWash = null;
                g.drawImage(sp.wash, 0, 0, null);
            }
            if (sp.glow != null) g.drawImage(sp.glow.img, sp.glow.dx, sp.glow.dy, null);
            g.dispose();
            readyKey = sp.key;
            ready = i;
        }
        /** Where the photo sits in the backdrop layer (logical px), for drawing video frames the same way. */
        private double photoX, photoY, photoS;
        private BufferedImage washLayer;
        private String washKey = "";
        private HeroMotion.Patch shownGlow;            // re-made when the size or theme changes
        private String shownActor = "", shownSky = "";
        private String shownRays = "";
        /** Where the backdrop layer was last blitted (logical px), so motion repaints only its pieces. */
        private double bgX, bgY;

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
            BufferedImage kept = layers.get("glass:" + key);   // per theme, like the backdrop
            if (kept != null) { glassImg = kept; glassKey = key; return kept; }
            double s = Ui.scale(this);
            int cw = Math.min(bgLayer.getWidth(), (int) Math.ceil(w * s)), ch = Math.min(bgLayer.getHeight(), (int) Math.ceil(h * s));
            BufferedImage crop = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = crop.createGraphics();
            g.drawImage(bgLayer, (int) Math.round(-DRIFT * s), 0, null);
            g.dispose();
            glassImg = Ui.Images.blur(crop, 5);
            glassKey = key;
            layers.put("glass:" + key, glassImg);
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
                double ix = (lw - img.getWidth() * s) / 2, iy = (lh - img.getHeight() * s) / 2;
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                // drawn with an exact transform: the moving pieces (HeroMotion) are drawn the same way and must line up
                AffineTransform keep = g.getTransform();
                g.translate(ix, iy);
                g.scale(s, s);
                g.drawImage(img, 0, 0, null);
                g.setTransform(keep);
                photoX = ix; photoY = iy; photoS = s;
                if (animated() && img == motion.base)
                    motion.geometry(new HeroMotion.Geometry(ix, iy, s, Ui.scale(this), lw, lh, w, Ui.LIGHT, key));
            }
            washes(g, lw, lh, w, Ui.LIGHT);
            g.dispose();
            bgLayer = layer;
            bgKey = key;
            if (layers.size() > 9) layers.clear();
            layers.put(key, layer);
            return layer;
        }

        /** The bundled animated scene is in use (no custom background image). */
        private boolean animated() { return motion != null && (app.backdrop == null || app.settings.backgroundImage.isEmpty()); }

        /** The video plays instead of the drawn pieces (only the sun's glow is still laid on top). */
        private boolean playingVideo() { return video != null && animated(); }

        /** A new video frame: repaint the scene (not under the opaque sidebar). */
        /** A new video frame is composed; the next tick of the display clock repaints it (one paint per frame). */
        private volatile boolean videoDirty;

        /** The backdrop's washes alone, as a transparent device-resolution layer laid over each video frame. */
        private BufferedImage washLayer(int w, int h) {
            String key = w + "x" + h + ":" + Ui.theme + ":" + Ui.scale(this);
            if (key.equals(washKey) && washLayer != null) return washLayer;
            BufferedImage kept = layers.get("wash:" + key);
            if (kept != null) { washLayer = kept; washKey = key; return kept; }
            int lw = w + DRIFT * 2, lh = h + DRIFT;
            BufferedImage layer = Ui.layer(this, lw, lh, true);
            Graphics2D g = Ui.layerGraphics(layer, this);
            washes(g, lw, lh, w, Ui.LIGHT);
            g.dispose();
            washLayer = layer;
            washKey = key;
            layers.put("wash:" + key, layer);
            return layer;
        }

        /** A piece the worker just finished: repaint it if it is what should show now. */
        private void motionReady() { motionTick(System.currentTimeMillis()); }

        /** Repaints the moving pieces of the background when what should show changed. */
        private void motionTick(long now) {
            boolean on = animated() && isShowing() && QuickPlayDialog.showing == 0 && (app.dialog == null || !app.dialog.isShowing()) && app.frame != null && (app.frame.isActive() || System.getProperty("sun.shots") != null || Boolean.getBoolean("sun.perf"));
            if (motion == null) return;
            if (video != null) video.active(playingVideo() && on);
            motion.overlayOnly(true);                  // only the still frame and the sun's glow ship besides the video
            motion.active(on);
            if (!on) return;
            HeroMotion.Patch glow = motion.glow();
            if (glow != null && glow != shownGlow) { shownGlow = glow; motionRepaint(0, 0, getWidth(), getHeight()); }
            if (playingVideo()) return;
            double ds = Ui.scale(this);
            String a = motion.actorId(now);
            if (!a.equals(shownActor)) {
                HeroMotion.Patch p = motion.actor(now);
                if (p != null) { shownActor = a; repaintPiece(p, ds); }
            }
            int k = motion.skyIndex(now);
            String sk = k + ":" + motion.skyMix(now);
            if (!sk.equals(shownSky)) {
                HeroMotion.Patch p = motion.sky(k);
                if (p != null && motion.sky(k + 1) != null) { shownSky = sk; repaintPiece(p, ds); }
            }
            String r = motion.raysAlpha(now) + ":" + motion.raysAngle(now);
            if (!r.equals(shownRays)) {
                HeroMotion.Patch p = motion.rays();
                if (p != null) {
                    shownRays = r;
                    Rectangle lr = p.logical(ds);                          // turning: allow for the corners swinging out
                    int grow = (int) Math.ceil(Math.max(lr.width, lr.height) * 0.07);
                    motionRepaint((int) Math.floor(bgX + lr.x) - grow, (int) Math.floor(bgY + lr.y) - grow, lr.width + 2 * grow + 2, lr.height + 2 * grow + 2);
                }
            }
        }

        private void repaintPiece(HeroMotion.Patch p, double ds) {
            Rectangle r = p.logical(ds);
            motionRepaint((int) Math.floor(bgX + r.x), (int) Math.floor(bgY + r.y), r.width + 2, r.height + 2);
        }

        /** Repaints part of the scene, leaving out what the (opaque) sidebar covers: nothing of the scene shows there. */
        private void motionRepaint(int x, int y, int w, int h) {
            int left = app.focus.get() < 0.001f ? SidebarPanel.W : 0;
            if (x < left) { w -= left - x; x = left; }
            if (w > 0 && h > 0) repaint(x, y, w, h);
        }

        /** Draws a piece 1:1 on the device pixel grid of the backdrop layer blitted at logical (x, y). */
        private void drawPiece(Graphics2D g2, HeroMotion.Patch p, double x, double y, float alpha) {
            if (p == null || alpha <= 0) return;
            AffineTransform t = g2.getTransform();
            Composite c = g2.getComposite();
            double dx = Math.round(t.getTranslateX() + x * t.getScaleX()), dy = Math.round(t.getTranslateY() + y * t.getScaleY());
            g2.setTransform(AffineTransform.getTranslateInstance(dx + p.dx, dy + p.dy));
            if (alpha < 1) g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            g2.drawImage(p.img, 0, 0, null);
            g2.setComposite(c);
            g2.setTransform(t);
        }

        /** The light shafts, turned a little around the sun. */
        private void drawRays(Graphics2D g2, HeroMotion.Patch p, double x, double y, float alpha, double angle) {
            double[] sun = motion.sunDevice();
            if (p == null || alpha <= 0 || sun == null) return;
            AffineTransform t = g2.getTransform();
            Composite c = g2.getComposite();
            Object interp = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            double dx = Math.round(t.getTranslateX() + x * t.getScaleX()), dy = Math.round(t.getTranslateY() + y * t.getScaleY());
            AffineTransform r = AffineTransform.getTranslateInstance(dx, dy);
            r.rotate(angle, sun[0], sun[1]);
            r.translate(p.dx, p.dy);
            g2.setTransform(r);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1, alpha)));
            g2.drawImage(p.img, 0, 0, null);
            if (interp != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interp);
            g2.setComposite(c);
            g2.setTransform(t);
        }

        /** Repaints only when the drift moved a whole device pixel (or something pulses). */
        private void ambient() {
            motionTick(System.currentTimeMillis());
            if (QuickPlayDialog.showing > 0 || (app.dialog != null && app.dialog.isShowing())) return;   // covered by a popup
            if (!isShowing() || app.frame == null || (!app.frame.isActive() && !Boolean.getBoolean("sun.perf"))) return;
            if (videoDirty) { videoDirty = false; if (playingVideo()) motionRepaint(0, 0, getWidth(), getHeight()); }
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
            Thread opens = new Thread(() -> {
                video = HomeVideo.load(app.paths.cache, () -> { compose(); videoDirty = true; });
                if (video != null) SwingUtilities.invokeLater(this::motionReady);
            }, "Home video opens");
            opens.setDaemon(true);
            opens.start();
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
                    if (id != null && id.startsWith("ldr:")) switchLoader(id.substring(4));
                    else if ("play".equals(id)) app.playCard();
                    else if ("chip".equals(id)) { if (serverMode()) serverPicker(regions.get("chip")); else app.showInstancePicker(Hero.this, regions.get("chip")); }
                    else if ("mode:instance".equals(id) || "mode:server".equals(id)) setMode(id.substring(5));
                    else if ("focus".equals(id)) app.toggleFocus();
                    else if ("folder".equals(id) && app.selected() != null) app.openFolder(app.selected().dir);
                    else if ("desk".equals(id)) Shortcuts.menu(app, Hero.this, regions.get("desk"));
                    else if ("icon".equals(id) && app.selected() != null) QuickPlayDialog.icon(app, app.selected(), app::refresh);
                    else if ("ver:more".equals(id)) app.showVersionPicker(Hero.this, regions.get("ver:more"));
                    else if (id != null && id.startsWith("ver:") && SwingUtilities.isRightMouseButton(e)) {
                        GameVersion[] mv = GameVersion.main();
                        for (int k = 0; k < mv.length; k++) if (mv[k].id.equals(id.substring(4))) app.replaceSlot(Hero.this, regions.get(id), k);
                    }
                    else if (id != null && id.startsWith("ver:")) app.selectVersion(GameVersion.of(id.substring(4)));
                    else if (id != null && (id.startsWith("qp:") || id.startsWith("qpx:") || id.startsWith("qpe:"))) quickPlayClick(id, e);
                    else if (id == null && app.focus.target() > 0.5f) app.toggleFocus();   // click the empty scene to come back
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
            // the scene drifts slowly; ambient() repaints only what actually changed. It runs on Anim's clock (paced to
            // the display, like every other animation) while Home is on screen; a slow timer re-arms it.
            final Anim.Frame tick = now -> { if (!isShowing()) return false; ambient(); return true; };
            drift = new Timer(250, e -> { if (isShowing()) Anim.run(tick); else motionTick(System.currentTimeMillis()); });
            drift.start();
            addHierarchyListener(e -> { if (isShowing() && intro.target() == 0) intro.to(1, 1100); });
        }

        private String at(Point p) {
            for (String l : new String[]{"ldr:forge", "ldr:fabric"}) {           // the loader pill sits on the target chip
                Rectangle r = regions.get(l);
                if (r != null && r.contains(p) && app.focus.get() < 0.5f) return l;
            }
            for (GameVersion v : GameVersion.main()) {
                Rectangle r = regions.get("ver:" + v.id);
                if (r != null && r.contains(p) && app.focus.get() < 0.5f) return "ver:" + v.id;
            }
            Rectangle more = regions.get("ver:more");
            if (more != null && more.contains(p) && app.focus.get() < 0.5f) return "ver:more";
            if (app.focus.get() < 0.5f) {
                for (String pre : new String[]{"qpx:", "qpe:", "qp:"})       // the tile's own buttons first
                    for (Map.Entry<String, Rectangle> q : regions.entrySet())
                        if (q.getKey().startsWith(pre) && q.getValue().contains(p)) return q.getKey();
                for (String id : new String[]{"mode:instance", "mode:server"}) { Rectangle r = regions.get(id); if (r != null && r.contains(p)) return id; }
            }
            for (String id : new String[]{"play", "icon", "chip", "focus", "folder", "desk"}) {
                Rectangle r = regions.get(id);
                if (r != null && r.contains(p)) {
                    if (app.focus.get() > 0.5f && (!"play".equals(id) || peek.get() < 0.3f)) continue;   // hidden in focus mode, PLAY until the mouse moves
                    return id;
                }
            }
            return null;
        }

        /** Hover amount per hoverable thing (Quick Play tiles by "qp:<i>", their buttons, the slider halves), 0..1, animated. */
        private final Map<String, Anim.Value> hovers = new HashMap<String, Anim.Value>();

        private float hv(String id) { Anim.Value v = hovers.get(id); return v == null ? 0 : v.get(); }

        private void hoverTo(String id, float t) {
            Anim.Value v = hovers.get(id);
            if (v == null) { if (t == 0) return; hovers.put(id, v = new Anim.Value(0, this)); }
            v.to(t, t > 0 ? 160 : 240);
        }

        /** "qpx:2" / "qpe:2" are parts of tile "qp:2". */
        private String tileOf(String id) { return id.startsWith("qpx:") || id.startsWith("qpe:") ? "qp:" + id.substring(4) : id; }

        private void hover(Point p) { hoverId(at(p)); }

        private void hoverId(String id) {
            if (id == null) id = "";
            if (id.equals(over)) return;
            String was = over;
            over = id;
            if (!tileOf(was).equals(tileOf(id))) { hoverTo(tileOf(was), 0); hoverTo(tileOf(id), 1); }
            if (!was.equals(tileOf(was))) hoverTo(was, 0);
            if (!id.equals(tileOf(id))) hoverTo(id, 1);
            if (was.startsWith("mode:")) hoverTo(was, 0);
            if (id.startsWith("mode:")) hoverTo(id, 1);
            playHover.to("play".equals(id) ? 1 : 0, 220);
            chipHover.to("chip".equals(id) ? 1 : 0, 180);
            focusHover.to("focus".equals(id) ? 1 : 0, 180);
            folderHover.to("folder".equals(id) ? 1 : 0, 180);
            deskHover.to("desk".equals(id) ? 1 : 0, 180);
            if (was.equals("icon")) hoverTo(was, 0);
            if (id.equals("icon")) hoverTo(id, 1);
            setToolTipText("desk".equals(id) ? "Add a desktop icon" : "icon".equals(id) ? "Change the icon" : "folder".equals(id) && app.selected() != null ? "Open " + app.selected().name + "'s game folder" : null);
            repaint();
            setCursor(Cursor.getPredefinedCursor(id.isEmpty() ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
        }

        private BufferedImage scene() {
            String key = Ui.theme;
            BufferedImage img = scenes.get(key);
            if (img == null && !scenes.containsKey(key)) {
                if (motion != null) img = motion.base;          // the animated clifftop scene, in both themes
                else try (InputStream in = HomePage.class.getResourceAsStream("Sunrise".equals(key) ? "/art/hero_sunrise.jpg" : "/art/hero_sunset.jpg")) {
                    img = in == null ? null : ImageIO.read(in);
                } catch (Exception ignored) {}
                if (app.backdrop != null && !app.settings.backgroundImage.isEmpty()) img = app.backdrop;
                scenes.put(key, img);
            }
            return img;
        }

        @Override protected void paintComponent(Graphics g) {
            long t0 = System.nanoTime();
            Anim.secStart(t0);
            paintHome(g);
            Anim.homePainted(t0);
            QuickPlayDialog.prewarm(app, this);         // the add / edit popup's card images, built in the background
        }

        private void paintHome(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int w = getWidth(), h = getHeight();
            long now = System.currentTimeMillis();
            float focus = app.focus.get(), show = 1 - focus, in = intro.get();

            // ---- the scene: a cached layer (photo + washes, slightly oversized) that drifts by whole device pixels
            BufferedImage bg = backdrop(w, h);
            double t = (now % 90000L) / 90000.0;
            g2.setColor(Ui.SKY_TOP);
            g2.fillRect(0, 0, w, h);
            bgX = -DRIFT + Math.sin(t * Math.PI * 2) * DRIFT;
            bgY = -DRIFT * 0.5 + Math.cos(t * Math.PI * 2) * DRIFT * 0.5;
            if (bg != null) Ui.blit(g2, bg, bgX, bgY);
            BufferedImage frame = playingVideo() ? video.frame() : null;
            if (bg != null && frame != null) {
                BufferedImage wash = washLayer(w, h);
                HeroMotion.Patch glow = motion.glow();                 // made again per theme: until then the one before
                if (glow != null) { lastGlow = glow; lastGlowSize = sizeOf(bgKey); }
                else if (lastGlowSize.equals(sizeOf(bgKey))) glow = lastGlow;
                spec = new Spec(bgKey, bg.getWidth(), bg.getHeight(), Ui.scale(this), photoX, photoY, photoS, wash, glow);
            }
            int r = ready;
            if (bg != null && frame != null && r >= 0 && (bgKey.equals(readyKey) || now - fadeAt < FADE + 400 && sizeOf(bgKey).equals(sizeOf(readyKey))) && composed[r] != null) {
                Ui.blit(g2, composed[r], bgX, bgY);   // the newest frame, already composed by the video thread
            } else if (bg != null && frame != null) {       // the video, drawn exactly where the photo is, then the washes and the sun's glow
                AffineTransform keep = g2.getTransform();
                Object interp = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.translate(bgX + photoX, bgY + photoY);
                g2.scale(photoS * motion.base.getWidth() / video.width, photoS * motion.base.getHeight() / video.height);
                g2.drawImage(frame, 0, 0, null);
                g2.setTransform(keep);
                if (interp != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interp);
                Ui.blit(g2, washLayer(w, h), bgX, bgY);
                drawPiece(g2, motion.glow(), bgX, bgY, 1);
            } else if (bg != null && animated()) {   // in focus mode too: the scene keeps playing
                // the moving pieces: sky crossfading to the next second's, Steve and the sheep, the sun's light shafts
                int k = motion.skyIndex(now);
                HeroMotion.Patch s0 = motion.sky(k), s1 = motion.sky(k + 1);
                if (s0 != null && s1 != null) {
                    drawPiece(g2, s0, bgX, bgY, 1);
                    drawPiece(g2, s1, bgX, bgY, motion.skyMix(now));
                }
                drawPiece(g2, motion.glow(), bgX, bgY, 1);
                drawPiece(g2, motion.actor(now), bgX, bgY, 1);
                drawRays(g2, motion.rays(), bgX, bgY, motion.raysAlpha(now), motion.raysAngle(now));
            }
            Anim.sec(0);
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
            g2.drawString(app.selected() == null ? "" : app.locked() ? "Set everything up now, play from 1 January." : "Ready when you are.", m, 80 + slide);

            String st = app.updateText != null ? "UPDATING" : Progress.downloading ? "DOWNLOADING " + Math.round(Progress.frac * 100) + "%" : app.opening || app.launching ? "STARTING" : app.running ? "PLAYING" : app.locked() ? "OPENS 1 JAN, 12:00 AM IST" : "READY TO PLAY";
            Color dot = app.running ? new Color(0x7CE3A6) : app.launching || app.updateText != null || Progress.downloading ? gold : new Color(0x7CE3A6);
            g2.setFont(Ui.font(Ui.SEMIBOLD, 11f));
            FontMetrics fm = g2.getFontMetrics();
            int sw = trackedWidth(g2, st, 0.12f) + 34, sx = w - m - sw - 138, sy = 38 + (int) slide;
            g2.setColor(new Color(0, 0, 0, 90));
            g2.fill(Ui.rr(sx, sy, sw, 28, 14));
            g2.setColor(new Color(255, 255, 255, 30));
            g2.draw(Ui.rr(sx + 0.5, sy + 0.5, sw - 1, 27, 13.5));
            float pulse = 0.6f + 0.4f * (float) Math.sin(now / 420.0);
            g2.setColor(Ui.alpha(dot, (int) (255 * (app.launching || app.updateText != null ? pulse : 1))));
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

            // game folder: opens the selected instance's folder, to drop in your own files
            if (app.selected() != null) {
                int gx = fx - 46;
                float gh = folderHover.get();
                g2.setComposite(base);
                alpha(g2, show * in);
                g2.setColor(new Color(0, 0, 0, 90 + (int) (50 * gh)));
                g2.fill(new Ellipse2D.Float(gx, fy, 36, 36));
                g2.setColor(new Color(255, 255, 255, 40 + (int) (60 * gh)));
                g2.draw(new Ellipse2D.Float(gx + 0.5f, fy + 0.5f, 35, 35));
                Icons.FOLDER.size(16).tint(white).paintIcon(this, g2, gx + 10, fy + 10);
                put("folder", new Rectangle(gx, fy, 36, 36));
                int ex = gx - 46;                                         // desktop icons: a screen with a plus
                float eh = deskHover.get();
                g2.setColor(new Color(0, 0, 0, 90 + (int) (50 * eh)));
                g2.fill(new Ellipse2D.Float(ex, fy, 36, 36));
                g2.setColor(new Color(255, 255, 255, 40 + (int) (60 * eh)));
                g2.draw(new Ellipse2D.Float(ex + 0.5f, fy + 0.5f, 35, 35));
                g2.setColor(white);
                g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(Ui.rr(ex + 10, fy + 11, 16, 11, 2));
                g2.draw(new Line2D.Float(ex + 15, fy + 25.5f, ex + 21, fy + 25.5f));
                g2.draw(new Line2D.Float(ex + 18, fy + 14, ex + 18, fy + 19));
                g2.draw(new Line2D.Float(ex + 15.5f, fy + 16.5f, ex + 20.5f, fy + 16.5f));
                g2.setStroke(new BasicStroke(1f));
                put("desk", new Rectangle(ex, fy, 36, 36));
            }

            Anim.sec(1);
            // ---- centre: eyebrow, headline, sub
            g2.setComposite(base);
            float cy = h * 0.5f;
            alpha(g2, show * Anim.outCubic(in * 1.3f - 0.1f));
            float up = (1 - Anim.outCubic(in)) * 24;

            // ---- the game version, first and big: each has its own instances
            {
                GameVersion cur = app.version();
                int n = GameVersion.main().length, segW = 188, segH = 48, gap = 6, chevW = 56;
                int total = n * segW + (n - 1) * gap + 12 + gap + chevW;
                float vx = w / 2f - total / 2f, vy = cy - 214 + up;
                g2.setColor(new Color(0, 0, 0, 78));
                g2.fill(Ui.rr(vx, vy, total, segH + 12, (segH + 12) / 2f));
                g2.setColor(new Color(255, 255, 255, 40));
                g2.draw(Ui.rr(vx + 0.5, vy + 0.5, total - 1, segH + 11, (segH + 11) / 2f));
                for (int i = 0; i < n; i++) {
                    GameVersion v = GameVersion.main()[i];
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
                    String sub2 = v.title + "  ·  " + app.loaderFor(v);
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
                // the dropdown: every other version (Mojang's releases too)
                float dx = vx + 6 + n * (segW + gap) - gap + gap, dy = vy + 6;
                boolean chevOn = !java.util.Arrays.asList(GameVersion.main()).contains(cur), chevHov = "ver:more".equals(over);
                if (chevOn) {
                    g2.setPaint(new GradientPaint(dx, dy, new Color(0xFFE29E), dx, dy + segH, new Color(0xFFB54D)));
                    g2.fill(Ui.rr(dx, dy, chevW, segH, segH / 2f));
                } else if (chevHov) {
                    g2.setColor(new Color(255, 255, 255, 34));
                    g2.fill(Ui.rr(dx, dy, chevW, segH, segH / 2f));
                }
                g2.setColor(chevOn ? new Color(0x241708) : white);
                float tcx = dx + chevW / 2f, tcy = dy + segH / 2f + 2;
                java.awt.Polygon tri = new java.awt.Polygon(new int[]{(int) (tcx - 7), (int) (tcx + 7), (int) tcx},
                        new int[]{(int) (tcy - 4), (int) (tcy - 4), (int) (tcy + 4)}, 3);
                g2.fill(tri);
                put("ver:more", new Rectangle((int) dx, (int) dy, chevW, segH));
            }
            g2.setFont(Ui.font(Ui.SEMIBOLD, 11f));
            g2.setColor(gold);
            String eb = "WELCOME TO SUN CLIENT";
            drawTracked(g2, eb, w / 2f - trackedWidth(g2, eb, 0.22f) / 2f, cy - 118 + up, 0.22f);
            g2.setFont(Ui.display(0, Math.min(72f, Math.max(44f, w * 0.055f))));
            fm = g2.getFontMetrics();
            double rr = app.revealR;
            Point ro = app.revealAt;
            if (rr >= 0 && ro != null && app.root != null) {
                // mid theme switch: the old words outside the growing circle, the new ones inside, cut at its edge
                Point c = SwingUtilities.convertPoint(app.root, ro, this);
                java.awt.geom.Ellipse2D circle = new java.awt.geom.Ellipse2D.Double(c.x - rr, c.y - rr, rr * 2, rr * 2);
                java.awt.geom.Area outside = new java.awt.geom.Area(new Rectangle(0, 0, w, getHeight()));
                outside.subtract(new java.awt.geom.Area(circle));
                Shape keepClip = g2.getClip();
                g2.clip(outside);
                headline(g2, fm, headOf(app.revealFrom), w, cy - 50 + up, white);
                g2.setClip(keepClip);
                g2.clip(circle);
                headline(g2, fm, headOf(Ui.theme), w, cy - 50 + up, white);
                g2.setClip(keepClip);
            } else headline(g2, fm, headOf(Ui.theme), w, cy - 50 + up, white);
            g2.setFont(Ui.font(Ui.REGULAR, 15f));
            fm = g2.getFontMetrics();
            String sub = "The Sun always comes before the moon.";
            g2.setColor(soft);
            g2.drawString(sub, w / 2f - fm.stringWidth(sub) / 2f, cy - 18 + up);

            // ---- under the headline: a word about the selected instance
            Instance sel = app.selected();
            if (sel != null && !serverMode()) {
                g2.setFont(Ui.font(Ui.MEDIUM, 11.5f));
                fm = g2.getFontMetrics();
                String tip = sel.showRecommended() ? "Recommended for max FPS"
                        : !sel.modern() && Addons.optifine(sel.mods()) == null ? "Tip: add OptiFine for the biggest FPS boost (Instances → Mods)" : null;
                if (tip != null) {
                    g2.setColor(sel.showRecommended() ? gold : soft);
                    g2.drawString(tip, w / 2f - fm.stringWidth(tip) / 2f, cy + 14 + up);
                }
            }

            // ---- focus mode: PLAY in the exact centre, showing while the mouse moves
            g2.setComposite(base);
            float playA = Anim.clamp(in * 1.6f - 0.3f) * focus * peek.get();
            if (playA > 0.01f) {
                alpha(g2, playA);
                float ph = 58, pw = 236, hv = playHover.get(), pr = press.get();
                float py = h / 2f - ph / 2f - hv * 2 + pr * 1.5f, px = w / 2f - pw / 2f;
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
                playButton(g2, px, py, pw, ph, ph / 2f, hv, now, 17f);
                g2.setTransform(keep);
                if (focus > 0.5f) put("play", new Rectangle((int) px, (int) py, (int) pw, (int) ph));
            }

            Anim.sec(2);
            // ---- bottom left: the Play card; Quick Play to its right, bottom-aligned with it
            g2.setComposite(base);
            float cardA = show * Anim.clamp(in * 1.5f - 0.25f);
            int cardW = 360, cardH = 292, cardX = m, cardY = (int) (h - 40 - cardH + focus * 30 + (1 - Anim.outCubic(in)) * 30);
            if (cardA > 0.01f) {
                alpha(g2, cardA);
                playCard(g2, cardX, cardY, cardW, cardH, now, focus < 0.5f);
            }
            Anim.sec(3);
            g2.setComposite(base);
            alpha(g2, show * in);
            g2.setFont(Ui.font(Ui.MEDIUM, 11.5f));
            fm = g2.getFontMetrics();
            String hint = "F  ·  focus";                       // above the Sunrise | Sunset switch
            g2.setColor(soft);
            g2.drawString(hint, w - m - fm.stringWidth(hint) - 6, h - 82 + focus * 20);
            alpha(g2, show * Anim.clamp(in * 1.5f - 0.35f));
            quickPlayBar(g2, cardX + cardW + 24, cardY + cardH, w - m - ThemePill.W - 20, focus < 0.5f);

            Anim.sec(4);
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

        /** Focus mode: the animated scene keeps playing (or, without it, the panoramas pan) under a quiet clock. */
        private void screensaver(Graphics2D g2, int w, int h, float focus, long now) {
            Composite keep = g2.getComposite();
            if (!animated()) drawPanoramas(g2, w, h, focus, now);
            clock(g2, h, focus, now, keep);
        }

        /** Without the animated scene, focus mode slowly pans across the Cherry Grove panoramas. */
        private void drawPanoramas(Graphics2D g2, int w, int h, float focus, long now) {
            java.util.List<String> list = panoramas();
            long t = now - app.focusAt;
            int idx = (int) ((t / 45000) % list.size()), next = (idx + 1) % list.size();
            float fadeNext = list.size() > 1 ? Anim.clamp(((t % 45000) - 43000) / 2000f) : 0;
            Composite keep = g2.getComposite();
            drawPano(g2, list.get(idx), w, h, t, focus);
            if (fadeNext > 0) drawPano(g2, list.get(next), w, h, t, focus * fadeNext);
            g2.setComposite(keep);
        }

        /** A quiet clock, bottom left. */
        private void clock(Graphics2D g2, int h, float focus, long now, Composite keep) {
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

        // ------------------------------------------------------------------ the Play card

        private boolean serverMode() { return "server".equals(app.settings.playMode); }

        private void setMode(String mode) {
            if (mode.equals(app.settings.playMode)) return;
            app.settings.playMode = mode;
            app.settings.save();
            modeKnob.to("server".equals(mode) ? 1 : 0, 380, true);
            if ("server".equals(mode) && QuickPlay.playServer(app.settings) == null) {     // pick one straight away
                List<QuickPlay.Tile> list = QuickPlay.servers(app.settings, Stats.get(app.paths));
                if (!list.isEmpty()) QuickPlay.setPlayServer(app.settings, list.get(0));
            }
            repaint();
        }

        /** The gold PLAY / JOIN button (also the big one in focus mode). */
        private void playButton(Graphics2D g2, float px, float py, float pw, float ph, float r, float hv, long now, float size) {
            boolean locked = app.locked(), busy = app.launching || app.running || app.updateText != null || locked;
            Color ta = busy ? new Color(0xE9DCC4) : Ui.mix(new Color(0xFFE29E), new Color(0xFFF0C8), hv),
                    tb = busy ? new Color(0xC9B89A) : Ui.mix(new Color(0xFFB54D), new Color(0xFFC766), hv);
            g2.setPaint(new GradientPaint(px, py, ta, px, py + ph, tb));
            g2.fill(Ui.rr(px, py, pw, ph, r));
            g2.setColor(new Color(255, 255, 255, 120));
            g2.draw(Ui.rr(px + 0.5, py + 0.5, pw - 1, ph - 1, r));
            boolean loading = app.launching && Progress.downloading;
            float fill = app.updateText != null ? app.updateFrac : loading ? Progress.frac : -1;
            if (fill >= 0) {                                          // a download: the button fills up
                Shape clip = g2.getClip();
                g2.clip(Ui.rr(px, py, pw, ph, r));
                g2.setPaint(new GradientPaint(px, py, new Color(0xFFE29E), px, py + ph, new Color(0xFFB54D)));
                g2.fill(new java.awt.geom.Rectangle2D.Float(px, py, pw * fill, ph));
                g2.setClip(clip);
            }
            if (app.launching || app.opening || app.updateText != null) {                 // a shimmer runs across while the game starts / updates
                float sxm = px + ((now % 1400L) / 1400f) * (pw + 120) - 60;
                Shape clip = g2.getClip();
                g2.clip(Ui.rr(px, py, pw, ph, r));
                g2.setPaint(new GradientPaint(sxm - 50, 0, new Color(255, 255, 255, 0), sxm, 0, new Color(255, 255, 255, 140), true));
                g2.fillRect((int) sxm - 50, (int) py, 100, (int) ph);
                g2.setClip(clip);
            }
            boolean join = serverMode() && QuickPlay.playServer(app.settings) != null;
            String label = app.updateText != null ? app.updateText : loading ? "DOWNLOADING " + Math.round(Progress.frac * 100) + "%" : app.launching || app.opening ? "STARTING" : app.running ? "PLAYING" : locked ? "OPENS IN " + Opening.countdown() : join ? "JOIN" : "PLAY";
            g2.setFont(Ui.display(2, size));
            int lw = trackedWidth(g2, label, 0.2f);
            float lx = px + pw / 2f - (lw + (busy ? 0 : 22)) / 2f;
            Color ink = new Color(0x241708);
            if (!busy) {
                Path2D tri = new Path2D.Float();
                tri.moveTo(lx, py + ph / 2f - 7); tri.lineTo(lx + 11, py + ph / 2f); tri.lineTo(lx, py + ph / 2f + 7); tri.closePath();
                g2.setColor(ink);
                g2.fill(tri);
                lx += 22;
            }
            g2.setColor(ink);
            drawTracked(g2, label, lx, py + ph / 2f + size * 0.35f, 0.2f);
        }

        private void playCard(Graphics2D g2, int x, int y, int w, int h, long now, boolean clickable) {
            Color white = Color.WHITE, soft = new Color(255, 255, 255, 178), faint = new Color(255, 255, 255, 120), gold = new Color(0xFFD58A);
            // glass: dark, a light edge on top, warm light pooling behind PLAY
            for (int i = 1; i <= 6; i++) {
                g2.setColor(new Color(0, 0, 0, 10));
                g2.fill(Ui.rr(x - i * 2, y - i + 10, w + i * 4, h + i * 2, 30 + i * 2));
            }
            g2.setColor(new Color(10, 8, 18, 150));
            g2.fill(Ui.rr(x, y, w, h, 30));
            g2.setPaint(new GradientPaint(0, y, new Color(255, 255, 255, 22), 0, y + 90, new Color(255, 255, 255, 0)));
            g2.fill(Ui.rr(x, y, w, h, 30));
            float glow = 0.5f + 0.5f * (float) Math.sin(now / 900.0);
            g2.setPaint(new RadialGradientPaint(new Point2D.Float(x + w / 2f, y + h), w * 0.75f, new float[]{0f, 1f},
                    new Color[]{new Color(255, 170, 70, (int) (46 + 22 * glow + 30 * playHover.get())), new Color(255, 170, 70, 0)}));
            g2.fill(Ui.rr(x, y, w, h, 30));
            g2.setColor(new Color(255, 255, 255, 46));
            g2.draw(Ui.rr(x + 0.5, y + 0.5, w - 1, h - 1, 29.5));

            // the slider: Instances | Servers, like the Sunrise | Sunset switch
            int sx = x + 14, sy = y + 14, sw = w - 28, sh = 36;
            g2.setColor(new Color(255, 255, 255, 16));
            g2.fill(Ui.rr(sx, sy, sw, sh, sh / 2f));
            float k = modeKnob.get(), kw = sw / 2f - 4, kx = sx + 4 + k * (sw / 2f - 4);
            Color ka = Ui.mix(new Color(0xFFE29E), new Color(0x8FE3D0), k), kb = Ui.mix(new Color(0xFFB54D), new Color(0x4C9BE8), k);
            g2.setPaint(new GradientPaint(kx, sy, ka, kx + kw, sy + sh, kb));
            g2.fill(Ui.rr(kx, sy + 4, kw, sh - 8, (sh - 8) / 2f));
            for (int i = 0; i < 2; i++) {
                float on = i == 0 ? 1 - k : k;
                String id = i == 0 ? "mode:instance" : "mode:server";
                Color fg = Ui.mix(Ui.mix(soft, white, hv(id)), new Color(0x1A1206), on);
                float hx = sx + sw / 4f + i * sw / 2f, hy = sy + sh / 2f;
                g2.setFont(Ui.font(Ui.SEMIBOLD, 12.5f));
                String label = i == 0 ? "Instances" : "Servers";
                float tw = g2.getFontMetrics().stringWidth(label), x0 = hx - (16 + 7 + tw) / 2f;
                if (i == 0) cube(g2, x0 + 8, hy, 7, fg);
                else QuickPlayDialog.serverGlyph(g2, x0 + 8, hy, 14, fg);
                g2.setColor(fg);
                Ui.textMid(g2, label, x0 + 23, hy);
                if (clickable) put(id, new Rectangle((int) (sx + i * sw / 2f), sy, sw / 2, sh));
            }

            // the target: what PLAY starts
            int ty = y + 64, is = 58;
            float chipHov = chipHover.get();
            if (chipHov > 0.01f) { g2.setColor(new Color(255, 255, 255, (int) (20 * chipHov))); g2.fill(Ui.rr(x + 10, ty - 6, w - 20, is + 12, 18)); }
            String[][] cells;
            if (!serverMode()) {
                Instance in = app.selected();
                QuickPlayDialog.drawImg(g2, InstanceIcons.of(in, Ui.px(this, is), this), x + 18, ty, is);
                if (in != null) {                                        // the pencil says the icon can be changed
                    cornerButton(g2, x + 18 + is - 18, ty + is - 18, hv("icon"), false);
                    if (clickable) put("icon", new Rectangle(x + 18, ty, is + 4, is + 4));
                }
                g2.setFont(Ui.display(1, 19f));
                g2.setColor(white);
                g2.drawString(Ui.ellipsize(in == null ? "No instance" : in.name, g2.getFontMetrics(), w - is - 70), x + 18 + is + 14, ty + 25);
                g2.setFont(Ui.font(Ui.MEDIUM, 12f));
                g2.setColor(soft);
                if (in != null && !in.modern()) loaderPill(g2, in, x + 18 + is + 14, ty + 31, clickable);
                else g2.drawString(in == null ? "Make one in Instances" : in.label() + (in.showRecommended() ? "  ·  Recommended" : ""), x + 18 + is + 14, ty + 45);
                Stats st = Stats.get(app.paths);
                Stats.Inst si = in == null ? new Stats.Inst() : st.inst(in.id);
                String top = si.topServer();
                cells = new String[][]{
                        {"PLAYTIME", in == null ? "—" : Stats.duration(st.playMs(in.id))},
                        {"LAST PLAYED", in == null || in.lastPlayed <= 0 ? "Never" : Ui.relativeTime(in.lastPlayed)},
                        {"LAST SERVER", si.lastServer.isEmpty() ? "—" : si.lastServer},
                        {"MOST PLAYED", top.isEmpty() ? "—" : top}};
            } else {
                QuickPlay.Tile t = QuickPlay.playServer(app.settings);
                ServerStatus.Info info = t == null ? null : ServerStatus.get(t.ref, this::repaint);
                BufferedImage icon = t == null ? null : info != null && info.icon != null ? info.icon : ServerStatus.icon(t.ref);
                QuickPlayDialog.serverIcon(g2, icon, x + 18, ty, is, this);
                g2.setFont(Ui.display(1, 19f));
                g2.setColor(white);
                g2.drawString(Ui.ellipsize(t == null ? "Pick a server" : t.name, g2.getFontMetrics(), w - is - 70), x + 18 + is + 14, ty + 25);
                g2.setFont(Ui.font(Ui.MEDIUM, 12f));
                g2.setColor(soft);
                String sub = t == null ? "Or add one: click here" : t.ref + "  ·  " + t.version;
                g2.drawString(Ui.ellipsize(sub, g2.getFontMetrics(), w - is - 70), x + 18 + is + 14, ty + 43);
                if (info != null && info.ok() && !info.motd.isEmpty()) {
                    g2.setFont(Ui.font(Ui.REGULAR, 11f));
                    g2.setColor(faint);
                    g2.drawString(Ui.ellipsize(info.motd.split("\n")[0], g2.getFontMetrics(), w - is - 70), x + 18 + is + 14, ty + 58);
                }
                Stats st = Stats.get(app.paths);
                Stats.Server ss = t == null ? new Stats.Server() : st.server(t.ref);
                boolean ok = info != null && info.ok();
                cells = new String[][]{
                        {"PING", t == null ? "—" : info == null ? "…" : ok ? info.ping + " ms" : info.error},
                        {"ONLINE", ok && info.online >= 0 ? String.format("%,d", info.online) + (info.max > 0 ? " / " + String.format("%,d", info.max) : "") : "—"},
                        {"PLAYTIME", t == null ? "—" : Stats.duration(st.serverMs(t.ref))},
                        {"LAST PLAYED", ss.last <= 0 ? "Never" : Ui.relativeTime(ss.last)}};
            }
            chevron(g2, x + w - 26, ty + is / 2f, soft);
            if (clickable) put("chip", new Rectangle(x + 10, ty - 6, w - 20, is + 12));

            // stats, two by two
            int gy = ty + is + 18, cw = (w - 36) / 2;
            g2.setColor(new Color(255, 255, 255, 26));
            g2.fillRect(x + 18, gy - 6, w - 36, 1);
            if (Progress.downloading) downloading(g2, x + 18, gy, w - 36);
            else for (int i = 0; i < 4; i++) {
                int cx = x + 18 + (i % 2) * cw, cy2 = gy + 8 + (i / 2) * 38;
                g2.setFont(Ui.font(Ui.SEMIBOLD, 9.5f));
                g2.setColor(faint);
                drawTracked(g2, cells[i][0], cx, cy2 + 6, 0.16f);
                g2.setFont(Ui.font(Ui.SEMIBOLD, 13.5f));
                g2.setColor(white);
                String v = Ui.ellipsize(cells[i][1], g2.getFontMetrics(), cw - 30);
                g2.drawString(v, cx, cy2 + 24);
                if (serverMode() && i == 0) {
                    QuickPlay.Tile t = QuickPlay.playServer(app.settings);
                    ServerStatus.Info info = t == null ? null : ServerStatus.get(t.ref, null);
                    if (info != null && info.ok()) QuickPlayDialog.pingBars(g2, cx + g2.getFontMetrics().stringWidth(v) + 8, cy2 + 23, info.ping);
                }
            }

            // PLAY
            float ph = 52, pw = w - 28, px = x + 14, py = y + h - 14 - ph;
            float hv = playHover.get(), pr = press.get();
            AffineTransform keep = g2.getTransform();
            float scale = 1 + hv * 0.015f - pr * 0.02f;
            g2.translate(px + pw / 2f, py + ph / 2f);
            g2.scale(scale, scale);
            g2.translate(-(px + pw / 2f), -(py + ph / 2f));
            playButton(g2, px, py, pw, ph, 18, hv, now, 16f);
            g2.setTransform(keep);
            if (clickable) put("play", new Rectangle((int) px, (int) py, (int) pw, (int) ph));
        }

        /** In place of the stats while the game is being downloaded: how long the first start takes, and how far it is. */
        private void downloading(Graphics2D g2, int x, int y, int w) {
            Instance in = app.instances.get(Progress.instance);
            boolean first = in == null || in.setupPending || in.lastPlayed <= 0;
            boolean slow = System.currentTimeMillis() - Progress.since > 150_000;
            g2.setFont(Ui.font(Ui.SEMIBOLD, 13.5f));
            g2.setColor(Color.WHITE);
            g2.drawString(first ? "First start: this takes 1–2 minutes" : "Getting new files", x, y + 18);
            g2.setFont(Ui.font(Ui.REGULAR, 11.5f));
            g2.setColor(new Color(255, 255, 255, 170));
            g2.drawString(slow ? "Slow connection, but it's still going." : first ? "Minecraft is downloading. Later it opens in seconds." : "Then the game starts.", x, y + 36);
            float f = Progress.frac;
            g2.setColor(new Color(255, 255, 255, 34));
            g2.fill(Ui.rr(x, y + 48, w, 7, 3.5));
            g2.setPaint(new GradientPaint(x, 0, new Color(0xFFE29E), x + w, 0, new Color(0xFFB54D)));
            g2.fill(Ui.rr(x, y + 48, Math.max(7, w * f), 7, 3.5));
            g2.setFont(Ui.font(Ui.MEDIUM, 11.5f));
            String pct = Math.round(f * 100) + "%", what = Progress.label == null ? "" : Progress.label;
            int pw = g2.getFontMetrics().stringWidth(pct);
            g2.setColor(new Color(0xFFD58A));
            g2.drawString(pct, x + w - pw, y + 72);
            g2.setColor(new Color(255, 255, 255, 170));
            g2.drawString(Ui.ellipsize(what, g2.getFontMetrics(), w - pw - 12), x, y + 72);
        }

        /** 1.8.9: "1.8.9" and a small Forge | Fabric switch for the selected instance's mod loader. */
        private void loaderPill(Graphics2D g2, Instance in, float x, float y, boolean clickable) {
            Color soft = new Color(255, 255, 255, 178);
            g2.setFont(Ui.font(Ui.MEDIUM, 12f));
            g2.setColor(soft);
            g2.drawString(in.game().id, x, y + 14);
            float px = x + g2.getFontMetrics().stringWidth(in.game().id) + 10, ph = 20;
            g2.setFont(Ui.font(Ui.SEMIBOLD, 10.5f));
            String[] names = {"Forge", "Fabric"}, ids = {"ldr:forge", "ldr:fabric"};
            float[] ws = new float[2];
            for (int i = 0; i < 2; i++) ws[i] = g2.getFontMetrics().stringWidth(names[i]) + 18;
            g2.setColor(new Color(255, 255, 255, 22));
            g2.fill(Ui.rr(px, y, ws[0] + ws[1] + 4, ph, ph / 2f));
            float sx = px + 2;
            for (int i = 0; i < 2; i++) {
                boolean on = (i == 1) == in.legacyFabric();
                if (on) {
                    g2.setPaint(new GradientPaint(sx, y, new Color(0xFFE29E), sx + ws[i], y + ph, new Color(0xFFB54D)));
                    g2.fill(Ui.rr(sx, y + 2, ws[i], ph - 4, (ph - 4) / 2f));
                } else if (hv(ids[i]) > 0.01f) {
                    g2.setColor(new Color(255, 255, 255, (int) (30 * hv(ids[i]))));
                    g2.fill(Ui.rr(sx, y + 2, ws[i], ph - 4, (ph - 4) / 2f));
                }
                g2.setColor(on ? new Color(0x1A1206) : soft);
                Ui.textMid(g2, names[i], sx + 9, y + ph / 2f);
                if (clickable) put(ids[i], new Rectangle((int) sx, (int) y, (int) ws[i], (int) ph));
                sx += ws[i];
            }
        }

        /** The play card's loader pill: the same switch as the instance's Settings → Mod loader. */
        private void switchLoader(String which) {
            final Instance in = app.selected();
            if (in == null || in.modern()) return;
            final boolean fabric = "fabric".equals(which);
            if (fabric == in.legacyFabric()) return;
            in.loader = fabric ? Instance.LOADER_LEGACY_FABRIC : Instance.LOADER_FORGE;
            in.save();
            new Thread(new Runnable() { public void run() {   // mods for the other loader step aside right away
                LoaderMods.sort(in, new Installer.Log() { public void line(String l) {} });
            } }, "Loader switch").start();
            app.setStatus(in.name + " now plays on " + (fabric ? "Legacy Fabric, the best for FPS" : "Forge") + ".", Ui.ACCENT);
            repaint();
        }

        /** A tiny isometric cube outline (the Instances half of the slider). */
        private void cube(Graphics2D g2, float cx, float cy, float r, Color c) {
            g2.setColor(c);
            g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            float hx = r * 0.87f, hy = r * 0.5f;
            Path2D p = new Path2D.Float();
            p.moveTo(cx, cy - r); p.lineTo(cx + hx, cy - hy); p.lineTo(cx + hx, cy + hy); p.lineTo(cx, cy + r);
            p.lineTo(cx - hx, cy + hy); p.lineTo(cx - hx, cy - hy); p.closePath();
            p.moveTo(cx - hx, cy - hy); p.lineTo(cx, cy); p.lineTo(cx + hx, cy - hy);
            p.moveTo(cx, cy); p.lineTo(cx, cy + r);
            g2.draw(p);
        }

        /** Servers to play on the card: the ones you have, then "Add a server…". */
        private void serverPicker(Rectangle r) {
            final JPopupMenu menu = Ui.popup();
            QuickPlay.Tile cur = QuickPlay.playServer(app.settings);
            List<QuickPlay.Tile> list = QuickPlay.servers(app.settings, Stats.get(app.paths));
            if (!list.isEmpty()) menu.add(Ui.menuLabel("Servers"));
            for (final QuickPlay.Tile t : list) {
                ServerStatus.Info info = ServerStatus.get(t.ref, null);
                String extra = info != null && info.ok() ? info.ping + " ms" + (info.online >= 0 ? "  ·  " + String.format("%,d", info.online) + " on" : "") : t.ref;
                menu.add(new Ui.MenuRow(t.name, cur != null && Stats.key(cur.ref).equals(Stats.key(t.ref)), () -> {
                    menu.setVisible(false);
                    QuickPlay.setPlayServer(app.settings, t);
                    repaint();
                }).extra(extra, null));
            }
            if (!list.isEmpty()) menu.add(Ui.menuDivider());
            menu.add(new Ui.MenuRow("Add a server…", false, () -> {
                menu.setVisible(false);
                QuickPlayDialog.show(app, null, 's', t -> { QuickPlay.setPlayServer(app.settings, t); repaint(); });
            }));
            if (cur != null) menu.add(new Ui.MenuRow("Edit " + cur.name + "…", false, () -> {
                menu.setVisible(false);
                QuickPlayDialog.show(app, cur, 's', t -> { QuickPlay.setPlayServer(app.settings, t); repaint(); });
            }));
            menu.pack();
            int mw = Math.max(menu.getPreferredSize().width, r.width), mh = menu.getPreferredSize().height;
            menu.setPopupSize(mw, mh);
            menu.show(this, r.x, r.y - mh - 8);
        }

        // ------------------------------------------------------------------ Quick Play

        private static final int TILE = 96;

        /** Square Quick Play tiles from x to at most maxX, their bottom at {@code bottom}; "qp:<i>", "qpx:<i>" (remove), "qpe:<i>" (edit), "qp:add". */
        private void quickPlayBar(Graphics2D g2, int x, int bottom, int maxX, boolean clickable) {
            List<QuickPlay.Tile> tiles = QuickPlay.load(app.settings);
            int gap = 10, n = tiles.size() + 1;                     // tiles shrink a little before any are left out
            int s = Math.max(76, Math.min(TILE, (maxX - x - gap * (n - 1)) / n)), y = bottom - s;
            Color gold = new Color(0xFFD58A);
            g2.setFont(Ui.font(Ui.SEMIBOLD, 10.5f));
            g2.setColor(gold);
            drawTracked(g2, "QUICK PLAY", x + 2, y - 12, 0.18f);
            Instance sel = app.selected();
            Composite base = g2.getComposite();
            for (int i = 0; i < tiles.size(); i++) {
                QuickPlay.Tile t = tiles.get(i);
                if (x + s > maxX - s - gap) break;                      // keep room for the + tile
                Instance in = t.kind == 'i' ? app.instances.get(t.ref) : t.kind == 'v' ? app.instanceFor(GameVersion.of(t.ref)) : null;
                if (t.kind == 'i' && in == null) continue;
                float hl = hv("qp:" + i);
                boolean hov = hl > 0.01f;
                boolean current = !serverMode() && t.kind == 'i' && sel != null && sel.id.equals(t.ref);
                int ty = Math.round(y - 3 * hl);
                g2.setColor(new Color(10, 8, 18, (int) (130 + 35 * hl)));
                g2.fill(Ui.rr(x, ty, s, s, 22));
                g2.setPaint(new GradientPaint(0, ty, new Color(255, 255, 255, 18), 0, ty + s / 2f, new Color(255, 255, 255, 0)));
                g2.fill(Ui.rr(x, ty, s, s, 22));
                g2.setColor(current ? gold : new Color(255, 255, 255, (int) (40 + 56 * hl)));
                g2.setStroke(new BasicStroke(current ? 1.6f : 1f));
                g2.draw(Ui.rr(x + 0.5, ty + 0.5, s - 1, s - 1, 21.5));
                g2.setStroke(new BasicStroke(1f));
                String title, sub;
                int ic = Math.round(s * 0.47f);
                float icx = x + (s - ic) / 2f, icy = ty + Math.round(s * 0.12f);
                if (t.kind == 's') {
                    ServerStatus.Info info = ServerStatus.get(t.ref, this::repaint);
                    BufferedImage img = info != null && info.icon != null ? info.icon : ServerStatus.icon(t.ref);
                    QuickPlayDialog.serverIcon(g2, img, icx, icy, ic, this);
                    title = t.name;
                    sub = info == null ? t.version : info.ok() ? (info.online >= 0 ? compact(info.online) + " online" : info.ping + " ms") : "Offline";
                    if (info != null) {                                  // a status light on the icon's corner
                        g2.setColor(new Color(10, 8, 18));
                        g2.fill(new Ellipse2D.Float(icx + ic - 11, icy + ic - 11, 14, 14));
                        g2.setColor(info.ok() ? new Color(0x34C77B) : new Color(0xE8584F));
                        g2.fill(new Ellipse2D.Float(icx + ic - 8, icy + ic - 8, 8, 8));
                    }
                } else if (t.kind == 'i') {
                    QuickPlayDialog.drawImg(g2, InstanceIcons.of(in, Ui.px(this, ic), this), icx, icy, ic);
                    title = in.name;
                    sub = in.version;
                } else {
                    GameVersion v = GameVersion.of(t.ref);
                    g2.setFont(Ui.display(2, v.id.length() > 4 ? 17f : 20f));
                    g2.setColor(Color.WHITE);
                    Ui.textCentered(g2, v.id, x + s / 2f, icy + ic / 2f);
                    title = v.title;
                    sub = in != null ? in.name : app.loaderFor(v);
                }
                g2.setFont(Ui.font(Ui.SEMIBOLD, 11.5f));
                g2.setColor(Color.WHITE);
                FontMetrics fm = g2.getFontMetrics();
                String tt = Ui.ellipsize(title, fm, s - 14);
                g2.drawString(tt, x + s / 2f - fm.stringWidth(tt) / 2f, ty + s - 22);
                g2.setFont(Ui.font(Ui.REGULAR, 10f));
                fm = g2.getFontMetrics();
                g2.setColor(new Color(255, 255, 255, 150));
                String ss = Ui.ellipsize(sub, fm, s - 14);
                g2.drawString(ss, x + s / 2f - fm.stringWidth(ss) / 2f, ty + s - 9);
                if (clickable) put("qp:" + i, new Rectangle(x, y - 3, s, s + 3));
                if (hov) {                                                // edit (top left) and remove (top right) fade in
                    Composite cc = g2.getComposite();
                    float a0 = cc instanceof AlphaComposite ? ((AlphaComposite) cc).getAlpha() : 1f;
                    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Anim.clamp(a0 * hl)));
                    cornerButton(g2, x + 6, ty + 6, hv("qpe:" + i), false);
                    cornerButton(g2, x + s - 28, ty + 6, hv("qpx:" + i), true);
                    g2.setComposite(cc);
                }
                if (clickable) {
                    put("qpe:" + i, new Rectangle(x + 4, y + 2, 24, 24));
                    put("qpx:" + i, new Rectangle(x + s - 30, y + 2, 24, 24));
                }
                g2.setComposite(base);
                x += s + gap;
            }
            // + adds a tile
            float ha = hv("qp:add");
            int ay = Math.round(y - 3 * ha);
            g2.setColor(new Color(10, 8, 18, (int) (90 + 50 * ha)));
            g2.fill(Ui.rr(x, ay, s, s, 22));
            g2.setColor(new Color(255, 255, 255, (int) (70 + 70 * ha)));
            g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{5f, 5f}, 0f));
            g2.draw(Ui.rr(x + 0.5, ay + 0.5, s - 1, s - 1, 21.5));
            g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(new Color(255, 255, 255, (int) (200 + 55 * ha)));
            float cx = x + s / 2f, cy = ay + s * 0.4f;
            g2.draw(new Line2D.Float(cx - 9, cy, cx + 9, cy));
            g2.draw(new Line2D.Float(cx, cy - 9, cx, cy + 9));
            g2.setFont(Ui.font(Ui.SEMIBOLD, 11.5f));
            Ui.textCentered(g2, "Add", cx, ay + s * 0.75f);
            if (clickable) put("qp:add", new Rectangle(x, y - 3, s, s + 3));
        }

        private String compact(int n) {
            return n >= 1000000 ? String.format("%.1fM", n / 1e6) : n >= 10000 ? (n / 1000) + "k" : n >= 1000 ? String.format("%.1fk", n / 1e3) : String.valueOf(n);
        }

        /** The little round button in a tile's corner: a pencil (edit) or a cross (remove). */
        private void cornerButton(Graphics2D g2, float x, float y, float hot, boolean remove) {
            g2.setColor(Ui.mix(new Color(0, 0, 0, 150), remove ? new Color(0xE8584F) : new Color(255, 255, 255, 235), hot));
            g2.fill(new Ellipse2D.Float(x, y, 22, 22));
            g2.setColor(new Color(255, 255, 255, (int) (60 * (1 - hot))));
            g2.draw(new Ellipse2D.Float(x + 0.5f, y + 0.5f, 21, 21));
            Color ink = remove ? Color.WHITE : Ui.mix(Color.WHITE, new Color(0x1A1206), hot);
            g2.setColor(ink);
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            float cx = x + 11, cy = y + 11;
            if (remove) {
                g2.draw(new Line2D.Float(cx - 4, cy - 4, cx + 4, cy + 4));
                g2.draw(new Line2D.Float(cx + 4, cy - 4, cx - 4, cy + 4));
            } else {
                Path2D p = new Path2D.Float();                        // a pencil, tip at the bottom left
                p.moveTo(cx - 4.5, cy + 4.5); p.lineTo(cx - 3.8, cy + 1.6); p.lineTo(cx + 2.4, cy - 4.6); p.lineTo(cx + 4.6, cy - 2.4);
                p.lineTo(cx - 1.6, cy + 3.8); p.closePath();
                g2.draw(p);
            }
            g2.setStroke(new BasicStroke(1f));
        }

        private void quickPlayClick(String id, MouseEvent e) {
            final List<QuickPlay.Tile> tiles = QuickPlay.load(app.settings);
            final Rectangle r = regions.get(id);
            if ("qp:add".equals(id)) {
                QuickPlayDialog.show(app, null, (char) 0, t -> {
                    for (QuickPlay.Tile o : tiles) if (o.same(t)) return;
                    tiles.add(t);
                    QuickPlay.save(app.settings, tiles);
                    repaint();
                });
                return;
            }
            final int i = Integer.parseInt(id.substring(id.indexOf(':') + 1));
            if (i >= tiles.size()) return;
            final QuickPlay.Tile t = tiles.get(i);
            if (id.startsWith("qpx:")) {
                tiles.remove(i);
                QuickPlay.save(app.settings, tiles);
                hover(e.getPoint());
                repaint();
                return;
            }
            if (id.startsWith("qpe:")) { edit(tiles, i); return; }
            if (!SwingUtilities.isRightMouseButton(e) && !e.isPopupTrigger() && !e.isControlDown()) { app.quickPlay(t); return; }
            final JPopupMenu menu = Ui.popup();
            menu.add(new Ui.MenuRow(t.kind == 's' ? "Join " + t.name : "Play", false, () -> { menu.setVisible(false); app.quickPlay(t); }));
            menu.add(new Ui.MenuRow("Edit…", false, () -> { menu.setVisible(false); edit(tiles, i); }));
            final Instance ti = t.kind == 'i' ? app.instances.get(t.ref) : t.kind == 'v' ? app.instanceFor(GameVersion.of(t.ref)) : null;
            if (ti != null || t.kind == 's') menu.add(new Ui.MenuRow("Add to desktop", false, () -> {
                menu.setVisible(false);
                if (t.kind == 's') Shortcuts.addServer(app, t); else Shortcuts.add(app, ti);
            }));
            if (i > 0) menu.add(new Ui.MenuRow("Move left", false, () -> {
                menu.setVisible(false);
                tiles.add(i - 1, tiles.remove(i));
                QuickPlay.save(app.settings, tiles);
                repaint();
            }));
            if (i < tiles.size() - 1) menu.add(new Ui.MenuRow("Move right", false, () -> {
                menu.setVisible(false);
                tiles.add(i + 1, tiles.remove(i));
                QuickPlay.save(app.settings, tiles);
                repaint();
            }));
            menu.add(Ui.menuDivider());
            menu.add(new Ui.MenuRow("Remove from Quick Play", false, () -> {
                menu.setVisible(false);
                tiles.remove(i);
                QuickPlay.save(app.settings, tiles);
                repaint();
            }));
            showAbove(menu, r);
        }

        /** Opens the tile in the popup; what it returns takes the tile's place. */
        private void edit(final List<QuickPlay.Tile> tiles, final int i) {
            QuickPlayDialog.show(app, tiles.get(i), tiles.get(i).kind, nt -> {
                if (i < tiles.size()) tiles.set(i, nt); else tiles.add(nt);
                QuickPlay.save(app.settings, tiles);
                repaint();
            });
        }

        private void showAbove(JPopupMenu menu, Rectangle r) {
            menu.pack();
            Dimension d = menu.getPreferredSize();
            menu.show(this, r.x, r.y - d.height - 8);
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
