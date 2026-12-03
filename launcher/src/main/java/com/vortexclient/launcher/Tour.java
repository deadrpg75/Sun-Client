package com.vortexclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.util.ArrayList;
import java.util.List;

/**
 * The guided tour. A little guide (a Minecraft skin, see Sprite) walks to each feature, points at it and talks in a
 * speech bubble; a soft spotlight frames the feature and clicks inside it go through, so most steps are done by
 * trying the thing rather than reading about it. Runs on first start; Settings → Take the tour runs it again.
 */
final class Tour extends JComponent {
    private static final Integer LAYER = Integer.valueOf(JLayeredPane.MODAL_LAYER + 60);   // above dialogs, below popups
    private static final float PX = 4f;                                                     // screen px per skin px

    /** One stop. {@code waitFor} = event names (any) that complete it; null = "Next" button. */
    private static final class Step {
        final String target, title, text, waitFor, hint;
        String page;                 // show this page first
        boolean closeDialog, noDim, celebrate;
        String primary = "Next";

        Step(String target, String title, String text, String waitFor, String hint) {
            this.target = target; this.title = title; this.text = text; this.waitFor = waitFor; this.hint = hint;
        }
        Step page(String p) { page = p; return this; }
        Step primary(String p) { primary = p; return this; }
        Step closeDialog() { closeDialog = true; return this; }
        Step noDim() { noDim = true; return this; }
        Step celebrate() { celebrate = true; return this; }
    }

    private final LauncherWindow app;
    private final List<Step> steps = new ArrayList<Step>();
    private int index = -1;
    private boolean active;

    // spotlight (animated rectangle) and overall fade
    private final Anim.Value hx = new Anim.Value(0, null), hy = new Anim.Value(0, null), hw = new Anim.Value(0, null),
            hh = new Anim.Value(0, null), dim = new Anim.Value(0, null), fade = new Anim.Value(0, null);
    private boolean hasHole;

    // the guide
    private Sprite sprite;
    private float sx = -200, tx = -200;      // feet x, target x
    private float feetY;
    private long lastTick, jumpAt, waveUntil;
    private Point pointAt;

    private final Bubble bubble = new Bubble();
    private Anim.Frame loop;

    Tour(LauncherWindow app) {
        this.app = app;
        setOpaque(false);
        setLayout(null);
        add(bubble);
        build();
        MouseAdapter swallow = new MouseAdapter() {};
        addMouseListener(swallow);
        addMouseMotionListener(swallow);
        addMouseWheelListener(e -> {});
    }

    private void build() {
        String user = app.settings.username == null || app.settings.username.isEmpty() ? "there" : app.settings.username;
        steps.add(new Step(null, "Hey " + user + ", I'm Sol.",
                "Welcome to Sun Client! Give me a minute and I'll show you around. You'll try everything yourself as we go.",
                null, null).primary("Show me around").noDim());
        steps.add(new Step("play", "The only button you need",
                "PLAY starts your selected instance. Yours is Max FPS: OptiFine, Entity Culling and Phosphor, tuned for 1500+ FPS.",
                null, null).page("home"));
        steps.add(new Step("chip", "This is your instance",
                "Click it to switch instances or make a new one. Each instance has its own mods, packs, shaders and worlds.",
                "picker,picked", "Click the instance name").page("home"));
        steps.add(new Step("pill", "Sunrise or Sunset?",
                "Light and energetic, or calm and dark. Tap the other half and watch the launcher change.",
                "theme", "Tap the other half of the switch").page("home").celebrate());
        steps.add(new Step("focus", "Just the Play button",
                "Want a clean screen? Press F, or tap the eye. Everything else slides out of the way.",
                "focus:on", "Press F").page("home"));
        steps.add(new Step("play", "Nice and quiet",
                "Only PLAY is left. Press F again (or Esc) to bring everything back.",
                "focus:off", "Press F again").celebrate());
        steps.add(new Step("nav:instances", "Your instances",
                "All of them live here. Let's open it.",
                "page:instances", "Click Instances"));
        steps.add(new Step("newInstance", "Make your own",
                "Click New instance. You can start from a Solar preset, a modpack, or nothing at all.",
                "dialog:open", "Click New instance").page("instances"));
        steps.add(new Step("dialog:preset", "Solar presets",
                "The quickest start: Solar mods already set up for a style of play. Click it.",
                "dialog:step1", "Click Solar preset"));
        steps.add(new Step("dialog:card1", "Pick a vibe",
                "Bedwars sorts your hotbar, Duels colours your hits, Cinematic paints the sky. Click any card to see what it sets up.",
                "dialog:pick", "Click a preset"));
        steps.add(new Step("dialog:memory", "Memory",
                "The launcher default is plenty for PvP. Only big modpacks want more than 4 GB.",
                null, null));
        steps.add(new Step("dialog:name", "Name it",
                "Type a name and press Create instance, or carry on and make one later.",
                "created", null).primary("Later"));
        steps.add(new Step("settings:username", "Your account",
                Microsoft.configured() && !Microsoft.APPROVED ? "Your name in game. Microsoft sign-in opens soon; until then, pick an offline name here."
                        : Microsoft.configured() ? "Sign in with the Microsoft account you play Minecraft with. You need it to play."
                        : "Your name in game. Change it any time.",
                null, null).page("settings").closeDialog());
        steps.add(new Step("settings:memory", "Default memory",
                "Used by every instance unless it sets its own. 3 to 4 GB is the sweet spot.",
                null, null).page("settings"));
        steps.add(new Step("settings:theme", "Theme, your way",
                "Auto follows " + (Platform.isMac() ? "your Mac's" : "your system's") + " light or dark mode. Or keep it always Sunrise or always Sunset, and hide the corner switch just below.",
                null, null).page("settings"));
        steps.add(new Step("browseTabs", "Find more",
                "Mods, modpacks, resource packs, shaders and maps from Modrinth or CurseForge, already filtered to 1.8.9.",
                null, null).page("browse"));
        steps.add(new Step("play", "That's the tour!",
                "Ready when you are. You can take it again from Settings.",
                null, null).page("home").primary("Play now").celebrate());
    }

    // ------------------------------------------------------------------ control

    void start() {
        if (active) return;
        active = true;
        sprite = app.guideSprite();
        JLayeredPane lp = app.frame.getLayeredPane();
        setBounds(0, 0, lp.getWidth(), lp.getHeight());
        lp.add(this, LAYER);
        if (app.focus.target() > 0.5f) app.toggleFocus();
        feetY = getHeight() - 26;
        sx = tx = getWidth() + 80;
        fade.to(1, 400);
        lastTick = System.currentTimeMillis();
        loop = now -> {
            if (!active && fade.get() < 0.01f) { finishRemove(); return false; }
            tick(now);
            return true;
        };
        Anim.run(loop);
        go(0);
    }

    void stop() {
        if (!active) return;
        active = false;
        app.settings.tourDone = true;
        app.settings.save();
        fade.to(0, 320);
        bubble.setVisible(false);
    }

    private void finishRemove() {
        Container p = getParent();
        if (p != null) { p.remove(this); p.repaint(); }
    }

    /** Something happened in the launcher (see LauncherWindow / dialogs). */
    void event(String name) {
        if (!active || index < 0 || index >= steps.size()) return;
        Step s = steps.get(index);
        // keep up when the user skips ahead by themselves
        if (name.equals("dialog:close") && steps.get(index).target != null && steps.get(index).target.startsWith("dialog:")) {
            int k = indexOf("settings:username");
            go(k);
            return;
        }
        if (s.waitFor == null) return;
        for (String w : s.waitFor.split(",")) {
            if (w.equals(name)) {
                if (s.celebrate) { jumpAt = System.currentTimeMillis(); }
                bubble.done();
                final int at = index;
                Timer t = new Timer(name.equals("picker") ? 700 : 450, e -> { if (index == at) go(index + 1); });
                t.setRepeats(false);
                t.start();
                return;
            }
        }
    }

    /** Goes straight to a step (design checks). */
    void jump(int i) { if (active) go(i); }

    private int indexOf(String target) {
        for (int i = 0; i < steps.size(); i++) if (target.equals(steps.get(i).target)) return i;
        return steps.size() - 1;
    }

    void relayout() {
        if (!active) return;
        JLayeredPane lp = app.frame.getLayeredPane();
        setBounds(0, 0, lp.getWidth(), lp.getHeight());
        feetY = getHeight() - 26;
        aim(false);
    }

    private void go(int i) {
        if (i >= steps.size()) { stop(); return; }
        index = i;
        Step s = steps.get(i);
        if (app.dialog != null && (s.closeDialog || s.target == null || !s.target.startsWith("dialog:"))
                && !"newInstance".equals(s.target)) app.dialog.close();
        if (s.page != null && !s.page.equals(app.page)) app.show(s.page);
        bubble.show(s, i);
        // targets can move while pages animate in, so aim now and again shortly after
        aim(true);
        Timer again = new Timer(360, e -> { if (index == i) aim(false); });
        again.setRepeats(false);
        again.start();
    }

    private void next() {
        Step s = steps.get(index);
        if (index == steps.size() - 1) { stop(); if (s.primary.equals("Play now")) app.play(); return; }
        if (s.target != null && s.target.equals("dialog:name")) {     // "Later": close the dialog and move on
            if (app.dialog != null) app.dialog.close();
        }
        // steps that wait for an action can be passed with Next only when the action's thing is gone
        go(index + 1);
    }

    /** Moves the spotlight and the guide to the current step's target. */
    private void aim(boolean animate) {
        Step s = steps.get(index);
        Rectangle r = s.target == null ? null : app.target(s.target);
        if (r != null) r = SwingUtilities.convertRectangle(app.frame.getLayeredPane(), r, this);
        int ms = animate ? 520 : 260;
        if (r != null) {
            int pad = 10;
            if (!hasHole) { hx.set(r.x - pad); hy.set(r.y - pad); hw.set(r.width + pad * 2); hh.set(r.height + pad * 2); }
            hx.to(r.x - pad, ms); hy.to(r.y - pad, ms); hw.to(r.width + pad * 2, ms); hh.to(r.height + pad * 2, ms);
            hasHole = true;
            dim.to(app.dialog != null ? 0.35f : 0.55f, 400);
            pointAt = new Point(r.x + r.width / 2, r.y + r.height / 2);
            // stand beside the target, on the side with more room, at least 60 px from the edges
            float cx = r.x + r.width / 2f;
            float side = cx > getWidth() * 0.55f ? -1 : 1;
            float want = cx + side * (Math.max(70, Math.min(r.width / 2f + 60, 260)));
            if (r.y + r.height > feetY - 140 && Math.abs(want - cx) < r.width / 2f + 50) want = cx + side * (r.width / 2f + 60);
            tx = Math.max(60, Math.min(getWidth() - 60, want));
        } else {
            hasHole = false;
            dim.to(s.noDim ? 0.25f : 0.45f, 400);
            pointAt = null;
            tx = getWidth() * 0.62f;
        }
        bubble.place();
    }

    // ------------------------------------------------------------------ frame

    private void tick(long now) {
        float dt = Math.min(0.05f, (now - lastTick) / 1000f);
        lastTick = now;
        Rectangle before = spriteBounds();
        float dx = tx - sx;
        float speed = 330f;
        if (Math.abs(dx) > 1.5f) {
            float step = Math.min(Math.abs(dx), speed * dt);
            sx += Math.signum(dx) * step;
            sprite.walking = true;
            sprite.facing = dx > 0 ? 1 : -1;
            sprite.walk += step * 0.075f;
        } else {
            if (sprite.walking && index == 0) waveUntil = now + 2400;      // say hi on arrival
            sx = tx;
            sprite.walking = false;
        }
        sprite.breathe += dt * 2.4f;
        float jt = (now - jumpAt) / 520f;
        sprite.lift = jt >= 0 && jt < 1 ? (float) Math.sin(jt * Math.PI) * 9f : 0;
        sprite.wave = now < waveUntil && !sprite.walking ? 1 : Math.max(0, sprite.wave - dt * 4);
        if (pointAt != null && !sprite.walking) {
            float shx = sx, shy = feetY - 24 * PX;
            sprite.pointDeg = (float) Math.toDegrees(Math.atan2(pointAt.y - shy, pointAt.x - shx));
        } else sprite.pointDeg = -999;
        bubble.tick(now);
        boolean moving = hx.isMoving() || hy.isMoving() || hw.isMoving() || hh.isMoving() || dim.isMoving() || fade.isMoving();
        if (moving) repaint();
        else { Rectangle a = spriteBounds(); a.add(before); repaint(a); }
        if (bubble.isVisible() && !moving) bubble.place();
    }

    private Rectangle spriteBounds() {
        int w = (int) (22 * PX), h = (int) (46 * PX);
        return new Rectangle((int) sx - w / 2 - 4, (int) feetY - h, w + 8, h + 12);
    }

    @Override public boolean contains(int x, int y) {
        if (!active) return false;
        if (bubble.isVisible() && bubble.getBounds().contains(x, y)) return true;
        if (hasHole && new Rectangle2D.Float(hx.get(), hy.get(), hw.get(), hh.get()).contains(x, y)) return false;   // try it
        return true;
    }

    @Override protected void paintComponent(Graphics g) {
        Graphics2D g2 = Ui.smooth(g);
        float f = fade.get();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Anim.clamp(f)));
        Area shade = new Area(new Rectangle(0, 0, getWidth(), getHeight()));
        RoundRectangle2D hole = null;
        if (hasHole) {
            hole = new RoundRectangle2D.Float(hx.get(), hy.get(), hw.get(), hh.get(), 18, 18);
            shade.subtract(new Area(hole));
        }
        g2.setColor(new Color(6, 8, 20, (int) (255 * dim.get())));
        g2.fill(shade);
        if (hole != null) {
            // a breathing glow ring around the spotlight
            float pulse = 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 380.0);
            for (int i = 1; i <= 3; i++) {
                g2.setStroke(new BasicStroke(i * 2.4f));
                g2.setColor(Ui.alpha(Ui.SUN_A, (int) ((50 + 50 * pulse) / i)));
                g2.draw(hole);
            }
            g2.setStroke(new BasicStroke(1.6f));
            g2.setColor(Ui.alpha(Color.WHITE, 200));
            g2.draw(hole);
        }
        if (sprite != null) sprite.paint(g2, sx, feetY, PX);
        g2.dispose();
    }

    // ------------------------------------------------------------------ speech bubble

    private final class Bubble extends JComponent {
        private static final int W = 360;
        private Step step;
        private int stepIndex;
        private long shownAt;
        private int chars;
        private boolean complete, success;
        private final Ui.Button primary, skip;
        private final Anim.Value pop = new Anim.Value(0, this);
        private List<String> lines = new ArrayList<String>();

        Bubble() {
            setLayout(null);
            setOpaque(false);
            primary = new Ui.Button("Next", Icons.ARROW_RIGHT.size(12), Ui.Button.PRIMARY, 32, () -> next());
            skip = new Ui.Button("Skip tour", null, Ui.Button.GHOST, 32, () -> stop());
            add(primary);
            add(skip);
            addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { chars = Integer.MAX_VALUE; repaint(); }
            });
        }

        void show(Step s, int i) {
            step = s;
            stepIndex = i;
            shownAt = System.currentTimeMillis();
            chars = 0;
            complete = false;
            success = false;
            primary.setText(s.waitFor == null || "Later".equals(s.primary) ? s.primary : "Skip step");
            primary.kind = s.waitFor == null || "Later".equals(s.primary) ? Ui.Button.PRIMARY : Ui.Button.SECONDARY;
            skip.setText(i == steps.size() - 1 ? "Done" : "Skip tour");
            setVisible(true);
            pop.set(0);
            pop.to(1, 380, true);
            wrap();
            place();
        }

        void done() { success = true; repaint(); }

        private void wrap() {
            lines = new ArrayList<String>();
            FontMetrics fm = getFontMetrics(Ui.font(Ui.REGULAR, 13.5f));
            String[] words = step.text.split(" ");
            StringBuilder line = new StringBuilder();
            for (String w : words) {
                String t = line.length() == 0 ? w : line + " " + w;
                if (fm.stringWidth(t) > W - 44 && line.length() > 0) { lines.add(line.toString()); line = new StringBuilder(w); }
                else line = new StringBuilder(t);
            }
            if (line.length() > 0) lines.add(line.toString());
        }

        int height() { return 68 + lines.size() * 20 + (step.hint != null ? 26 : 0) + 50; }

        /** Above the guide's head, kept inside the window and out of the spotlight when possible. */
        void place() {
            if (step == null) return;
            int h = height();
            float headY = feetY - 36 * PX;
            int x = (int) Math.max(16, Math.min(getParentW() - W - 16, tx - W / 2f));
            int y = (int) (headY - h - 10);
            Rectangle me = new Rectangle(x, y, W, h);
            if (hasHole) {
                Rectangle hole = new Rectangle((int) hx.target(), (int) hy.target(), (int) hw.target(), (int) hh.target());
                if (me.intersects(hole)) {
                    // beside the guide instead, on the side away from the target
                    boolean left = hole.x + hole.width / 2 > tx;
                    x = (int) (left ? tx - 40 - W : tx + 40);
                    x = Math.max(16, Math.min(getParentW() - W - 16, x));
                    y = (int) Math.max(16, feetY - 30 * PX - h);
                    me = new Rectangle(x, y, W, h);
                    if (me.intersects(hole)) y = Math.max(16, hole.y - h - 20) ;
                    if (new Rectangle(x, y, W, h).intersects(hole)) y = Math.min(getParentH() - h - 16, hole.y + hole.height + 20);
                }
            }
            y = Math.max(16, y);
            if (getX() != x || getY() != y || getHeight() != h) {
                setBounds(x, y, W, h);
                int bw = primary.getPreferredSize().width;
                primary.setBounds(W - 20 - bw, h - 48, bw, 32);
                int sw = skip.getPreferredSize().width;
                skip.setBounds(W - 20 - bw - 8 - sw, h - 48, sw, 32);
                Tour.this.repaint();
            }
        }

        private int getParentW() { return Tour.this.getWidth(); }
        private int getParentH() { return Tour.this.getHeight(); }

        void tick(long now) {
            int total = step == null ? 0 : step.text.length();
            int want = (int) ((now - shownAt - 180) * 0.075f);
            if (chars < total && want > chars) { chars = Math.min(total, want); repaint(); }
            if (!complete && chars >= total) complete = true;
            if (step != null && step.hint != null && !success) repaint(0, getHeight() - 80, getWidth(), 34);
        }

        @Override public void paint(Graphics g) {
            float p = pop.get();
            if (p < 0.01f) return;
            Graphics2D g2 = (Graphics2D) g.create();
            float s = 0.85f + 0.15f * p;
            float ox = (float) tx - getX();          // grow from the guide
            g2.translate(Math.max(20, Math.min(W - 20, ox)), getHeight());
            g2.scale(s, s);
            g2.translate(-Math.max(20, Math.min(W - 20, ox)), -getHeight());
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Anim.clamp(p) * Anim.clamp(fade.get())));
            super.paint(g2);
            g2.dispose();
        }

        @Override protected void paintComponent(Graphics g) {
            if (step == null) return;
            Graphics2D g2 = Ui.smooth(g);
            int w = getWidth(), h = getHeight();
            // card
            g2.setColor(new Color(0, 0, 0, 50));
            g2.fill(Ui.rr(0, 4, w, h - 4, 20));
            g2.setColor(Ui.SURFACE_SOLID);
            g2.fill(Ui.rr(0, 0, w, h - 4, 20));
            float gx = (float) sx - getX(), headY = feetY - 34 * PX - getY();
            if (gx > 24 && gx < w - 24 && headY > h) {          // a little tail down to the guide's head
                Path2D tail = new Path2D.Float();
                tail.moveTo(gx - 12, h - 6);
                tail.lineTo(gx + 12, h - 6);
                tail.lineTo(gx + 2, h + 6);
                tail.closePath();
                g2.fill(tail);
            }
            g2.setPaint(new GradientPaint(0, 0, Ui.alpha(Ui.SUN_A, 60), w, 0, Ui.alpha(Ui.SUN_B, 0)));
            g2.fill(Ui.rr(0, 0, w, 6, 3));
            Ui.hairline(g2, 0.5, 0.5, w - 1, h - 5, 20, Ui.BORDER_STRONG);
            // progress dots
            int n = steps.size();
            for (int i = 0; i < n; i++) {
                g2.setColor(i < stepIndex ? Ui.ACCENT : i == stepIndex ? Ui.TEXT : Ui.BORDER_STRONG);
                float dw = i == stepIndex ? 14 : 5;
                float x = 22 + i * 9 + (i > stepIndex ? 9 : 0);
                g2.fill(new RoundRectangle2D.Float(x, 20, dw, 5, 5, 5));
            }
            g2.setFont(Ui.display(Ui.SEMIBOLD, 17f));
            g2.setColor(Ui.TEXT);
            g2.drawString(step.title, 22, 52);
            if (success) {
                g2.setColor(new Color(0x34C759));
                g2.fill(new Ellipse2D.Float(w - 42, 34, 22, 22));
                Icons.CHECK.size(14).tint(Color.WHITE).paintIcon(this, g2, w - 38, 38);
            }
            // typewriter text
            g2.setFont(Ui.font(Ui.REGULAR, 13.5f));
            g2.setColor(Ui.TEXT_2);
            int left = chars, y = 78;
            for (String line : lines) {
                if (left <= 0) break;
                String part = line.length() <= left ? line : line.substring(0, left);
                g2.drawString(part, 22, y);
                left -= line.length() + 1;
                y += 20;
            }
            if (step.hint != null) {
                int hy = 68 + lines.size() * 20 + 4;
                float pulse = success ? 1 : 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 300.0);
                g2.setFont(Ui.font(Ui.SEMIBOLD, 12f));
                String hint = success ? "Nice!" : "Try it: " + step.hint;
                int hw = g2.getFontMetrics().stringWidth(hint) + 30;
                g2.setColor(Ui.alpha(success ? new Color(0x34C759) : Ui.ACCENT, (int) (36 + 30 * pulse)));
                g2.fill(Ui.rr(22, hy, hw, 24, 12));
                g2.setColor(success ? new Color(0x34C759) : Ui.ACCENT);
                g2.fill(new Ellipse2D.Float(32, hy + 9, 6, 6));
                g2.setColor(Ui.LIGHT ? Ui.TEXT : Color.WHITE);
                g2.drawString(hint, 44, hy + 16);
            }
            g2.dispose();
        }
    }
}
