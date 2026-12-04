package com.vortexclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * The guided tour, given by two guides who can't agree: Sol (Team Sunrise) and Dusk (Team Sunset). The one speaking
 * walks to each feature, points at it and talks in a speech bubble; the other tags along. A soft spotlight frames the
 * feature and clicks inside it go through, so most steps are done by trying the thing rather than reading about it.
 * Halfway through they fight over the Sunrise | Sunset switch, it snaps, and you fix it in Settings.
 * Runs on first start; Settings → Take the tour runs it again.
 */
final class Tour extends JComponent {
    private static final Integer LAYER = Integer.valueOf(JLayeredPane.MODAL_LAYER + 60);   // above dialogs, below popups
    private static final float PX = 4f;                                                     // screen px per skin px
    private static final int SOL = 0, DUSK = 1;

    /** One stop. {@code waitFor} = event names (any) that complete it; null = "Next" button. */
    private static final class Step {
        final String target, waitFor, hint;
        String title, text;
        int who = SOL;
        String page;                 // show this page first
        boolean closeDialog, noDim, celebrate, tug, verdict;
        String primary = "Next";

        Step(String target, String title, String text, String waitFor, String hint) {
            this.target = target; this.title = title; this.text = text; this.waitFor = waitFor; this.hint = hint;
        }
        Step page(String p) { page = p; return this; }
        Step primary(String p) { primary = p; return this; }
        Step closeDialog() { closeDialog = true; return this; }
        Step noDim() { noDim = true; return this; }
        Step celebrate() { celebrate = true; return this; }
        Step dusk() { who = DUSK; return this; }
        Step tug() { tug = true; return this; }
        Step verdict() { verdict = true; return this; }
    }

    /** One guide on screen. */
    private static final class Guide {
        final String name;
        final Sprite sprite;
        final Color color;
        float sx = -200, tx = -200;          // feet x, target x
        long jumpAt, waveUntil;
        Point pointAt;
        Guide(String name, Sprite sprite, Color color) { this.name = name; this.sprite = sprite; this.color = color; }
    }

    private final LauncherWindow app;
    private final List<Step> steps = new ArrayList<Step>();
    private int index = -1;
    private boolean active;

    // spotlight (animated rectangle) and overall fade
    private final Anim.Value hx = new Anim.Value(0, null), hy = new Anim.Value(0, null), hw = new Anim.Value(0, null),
            hh = new Anim.Value(0, null), dim = new Anim.Value(0, null), fade = new Anim.Value(0, null);
    private boolean hasHole;

    private Guide sol, dusk;
    private float feetY;
    private long lastTick;

    // tug of war over the switch
    private long tugStart;
    private BufferedImage pillImg;
    private Rectangle pillHome;
    private float pillX, pillY, pillStretch = 1;
    private boolean snapped, brokeSwitch;
    private final List<float[]> pieces = new ArrayList<float[]>();   // x, y, vx, vy, angle, spin, kind (0 left, 1 right, 2 shard)
    private long snapAt;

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
                "Welcome to Sun Client! I'll show you around, and you'll try everything yourself as we go.",
                null, null).primary("Show me around").noDim());
        steps.add(new Step(null, "And I'm Dusk.",
                "I'm here to make sure Sol doesn't tell you Sunrise is the better theme. It isn't.",
                null, null).primary("Hi, both").noDim().dusk());
        steps.add(new Step("play", "The only button you need",
                "PLAY starts your selected instance. Yours is Max FPS: OptiFine, Entity Culling and Phosphor, tuned for 1500+ FPS.",
                null, null).page("home"));
        steps.add(new Step("chip", "This is your instance",
                "Click it to switch instances or make a new one. Each instance has its own mods, packs, shaders and worlds.",
                "picker,picked", "Click the instance name").page("home").dusk());
        steps.add(new Step("pill", "Sunrise or Sunset?",
                "This switch picks the look. Sunrise: bright, warm, full of energy. Easy choice, really.",
                null, null).page("home"));
        steps.add(new Step("pill", "Easy choice: Sunset.",
                "Calm, dark and easy on the eyes. Hand it over, Sol.",
                null, null).page("home").dusk().primary("Uh oh"));
        steps.add(new Step(null, "Tug of war!",
                "Let go! · You let go! · It's MY switch! · It's EVERYONE'S switch!",
                null, null).page("home").tug());
        steps.add(new Step(null, "...Oops.",
                "We broke the switch. For the record, it was like that when we got here.",
                null, null));
        steps.add(new Step("nav:settings", "Quick, fix it",
                "Open Settings before anyone notices. Sol will pretend this never happened.",
                "page:settings", "Click Settings").dusk());
        steps.add(new Step("settings:switch", "Turn it back on",
                "Flip the Sunrise / Sunset switch on and it's as good as new.",
                "switch:on", "Turn the switch on").page("settings").celebrate());
        steps.add(new Step("pill", "Good as new",
                "Fine, you settle it. Tap the side you like.",
                "theme", "Pick Sunrise or Sunset").dusk().celebrate());
        steps.add(new Step(null, "", "", null, null).verdict());
        steps.add(new Step("focus", "Just the Play button",
                "Want a clean screen? Press F, or tap the eye. Everything else slides out of the way.",
                "focus:on", "Press F").page("home"));
        steps.add(new Step("play", "Nice and quiet",
                "Only PLAY is left. Peaceful, like a sunset. Press F again (or Esc) to bring everything back.",
                "focus:off", "Press F again").dusk().celebrate());
        steps.add(new Step("nav:instances", "Your instances",
                "All of them live here. Let's open it.",
                "page:instances", "Click Instances"));
        steps.add(new Step("newInstance", "Make your own",
                "Click New instance. You can start from a Solar preset, a modpack, or nothing at all.",
                "dialog:open", "Click New instance").page("instances").dusk());
        steps.add(new Step("dialog:preset", "Solar presets",
                "The quickest start: Solar mods already set up for a style of play. Click it.",
                "dialog:step1", "Click Solar preset"));
        steps.add(new Step("dialog:card1", "Pick a vibe",
                "Bedwars sorts your hotbar, Duels colours your hits, Cinematic paints the sky. Click any card to see what it sets up.",
                "dialog:pick", "Click a preset").dusk());
        steps.add(new Step("dialog:memory", "Memory",
                "The launcher default is plenty for PvP. Only big modpacks want more than 4 GB.",
                null, null));
        steps.add(new Step("dialog:name", "Name it",
                "Type a name and press Create instance, or carry on and make one later.",
                "created", null).primary("Later").dusk());
        steps.add(new Step("settings:username", "Your account",
                Microsoft.configured() && !Microsoft.APPROVED ? "Your name in game. Microsoft sign-in opens soon; until then, pick an offline name here."
                        : Microsoft.configured() ? "Sign in with the Microsoft account you play Minecraft with. You need it to play."
                        : "Your name in game. Change it any time.",
                null, null).page("settings").closeDialog());
        steps.add(new Step("settings:memory", "Default memory",
                "Used by every instance unless it sets its own. 3 to 4 GB is the sweet spot.",
                null, null).page("settings").dusk());
        steps.add(new Step("settings:theme", "Theme, your way",
                "Auto follows " + (Platform.isMac() ? "your Mac's" : "your system's") + " light or dark mode: Sunrise by day, Sunset by night. Dusk and I finally agree on something.",
                null, null).page("settings"));
        steps.add(new Step("browseTabs", "Find more",
                "Mods, modpacks, resource packs, shaders and maps from Modrinth or CurseForge, already filtered to your version.",
                null, null).page("browse").dusk());
        steps.add(new Step("play", "That's the tour!",
                "Ready when you are. Take it again from Settings any time, and we'll argue some more.",
                null, null).page("home").primary("Play now").celebrate());
    }

    // ------------------------------------------------------------------ control

    void start() {
        if (active) return;
        active = true;
        sol = new Guide("SOL", Sprite.load("sol"), new Color(0xE8862E));
        dusk = new Guide("DUSK", Sprite.load("dusk"), new Color(0x7B6CF0));
        // older launchers cached a borrowed skin for the guide here
        new java.io.File(app.paths.cache, "guide-gay_af_.png").delete();
        new java.io.File(app.paths.cache, "guide-gay_af_.slim").delete();
        JLayeredPane lp = app.frame.getLayeredPane();
        setBounds(0, 0, lp.getWidth(), lp.getHeight());
        lp.add(this, LAYER);
        if (app.focus.target() > 0.5f) app.toggleFocus();
        feetY = getHeight() - 26;
        sol.sx = sol.tx = getWidth() + 80;
        dusk.sx = dusk.tx = getWidth() + 190;
        snapped = brokeSwitch = false;
        pieces.clear();
        pillImg = null;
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
        // never leave the switch broken because the tour was skipped halfway
        if (brokeSwitch && !app.settings.themeSwitch) {
            app.settings.themeSwitch = true;
            app.settingsPage.syncSwitch();
        }
        app.settings.save();
        app.updatePill();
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
        if (name.equals("dialog:close") && s.target != null && s.target.startsWith("dialog:")) {
            go(indexOf("settings:username"));
            return;
        }
        if (s.waitFor == null) return;
        for (String w : s.waitFor.split(",")) {
            if (w.equals(name)) {
                if (s.celebrate) { long now = System.currentTimeMillis(); sol.jumpAt = now; dusk.jumpAt = now + 120; }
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

    private Guide speaker() { return index >= 0 && index < steps.size() && steps.get(index).who == DUSK ? dusk : sol; }
    private Guide other() { return speaker() == sol ? dusk : sol; }

    private void go(int i) {
        if (i >= steps.size()) { stop(); return; }
        index = i;
        Step s = steps.get(i);
        if (app.dialog != null && (s.closeDialog || s.target == null || !s.target.startsWith("dialog:"))
                && !"newInstance".equals(s.target)) app.dialog.close();
        if (s.page != null && !s.page.equals(app.page)) app.show(s.page);
        if ("pill".equals(s.target) && !app.settings.themeSwitch) {
            app.settings.themeSwitch = true;       // the tour needs the switch to be there
            app.settings.save();
            app.settingsPage.syncSwitch();
            app.updatePill();
        }
        if (s.verdict) verdict(s);
        if (s.tug) startTug();
        bubble.show(s, i);
        // targets can move while pages animate in, so aim now and again shortly after
        aim(true);
        Timer again = new Timer(360, e -> { if (index == i) aim(false); });
        again.setRepeats(false);
        again.start();
    }

    /** Whoever's side you picked gloats; the other one sulks. */
    private void verdict(Step s) {
        boolean sunset = "Sunset".equals(app.settings.theme);
        s.who = sunset ? DUSK : SOL;
        s.title = sunset ? "Sunset wins." : "Sunrise wins!";
        s.text = sunset ? "Good taste. Sol, don't sulk: Auto in Settings gives you the mornings."
                : "Told you so. Dusk, cheer up: Auto in Settings gives you the evenings.";
        s.noDim = true;
        Guide winner = sunset ? dusk : sol;
        winner.jumpAt = System.currentTimeMillis() + 250;
        winner.waveUntil = System.currentTimeMillis() + 2600;
    }

    private void next() {
        Step s = steps.get(index);
        if (index == steps.size() - 1) { stop(); if (s.primary.equals("Play now")) app.play(); return; }
        if (s.target != null && s.target.equals("dialog:name")) {     // "Later": close the dialog and move on
            if (app.dialog != null) app.dialog.close();
        }
        go(index + 1);
    }

    /** Moves the spotlight and the guides to the current step's target. */
    private void aim(boolean animate) {
        Step s = steps.get(index);
        Guide g = speaker(), o = other();
        if (s.tug) { hasHole = false; dim.to(0.35f, 400); g.pointAt = o.pointAt = null; bubble.place(); return; }
        Rectangle r = s.target == null ? null : app.target(s.target);
        if (r != null) r = SwingUtilities.convertRectangle(app.frame.getLayeredPane(), r, this);
        int ms = animate ? 520 : 260;
        float side;
        if (r != null) {
            int pad = 10;
            if (!hasHole) { hx.set(r.x - pad); hy.set(r.y - pad); hw.set(r.width + pad * 2); hh.set(r.height + pad * 2); }
            hx.to(r.x - pad, ms); hy.to(r.y - pad, ms); hw.to(r.width + pad * 2, ms); hh.to(r.height + pad * 2, ms);
            hasHole = true;
            dim.to(app.dialog != null ? 0.35f : 0.55f, 400);
            g.pointAt = new Point(r.x + r.width / 2, r.y + r.height / 2);
            // stand beside the target, on the side with more room, at least 60 px from the edges
            float cx = r.x + r.width / 2f;
            side = cx > getWidth() * 0.55f ? -1 : 1;
            float want = cx + side * (Math.max(70, Math.min(r.width / 2f + 60, 260)));
            if (r.y + r.height > feetY - 140 && Math.abs(want - cx) < r.width / 2f + 50) want = cx + side * (r.width / 2f + 60);
            g.tx = Math.max(60, Math.min(getWidth() - 60, want));
        } else {
            hasHole = false;
            dim.to(s.noDim ? 0.25f : 0.45f, 400);
            g.pointAt = null;
            g.tx = getWidth() * 0.62f;
            side = 1;
        }
        o.pointAt = null;
        // the other guide stands next to the speaker, away from the target
        float ox = g.tx + side * 95;
        if (ox < 60 || ox > getWidth() - 60) ox = g.tx - side * 95;
        o.tx = Math.max(60, Math.min(getWidth() - 60, ox));
        bubble.place();
    }

    // ------------------------------------------------------------------ tug of war

    private static final int TUG_WALK = 1100, TUG_PULL = 3300, TUG_FALL = 1500;

    private void startTug() {
        tugStart = System.currentTimeMillis();
        snapped = false;
        pieces.clear();
        if (app.pill != null && app.pill.isShowing()) {
            int w = app.pill.getWidth(), h = app.pill.getHeight();
            pillImg = new BufferedImage(w * 2, h * 2, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = pillImg.createGraphics();
            g.scale(2, 2);
            app.pill.paint(g);
            g.dispose();
            pillHome = SwingUtilities.convertRectangle(app.pill.getParent(), app.pill.getBounds(), this);
            app.pill.setVisible(false);       // the tour carries a copy of it from here
        } else {
            pillImg = null;
            pillHome = new Rectangle(getWidth() - ThemePill.W - 22, getHeight() - ThemePill.H - 20, ThemePill.W, ThemePill.H);
        }
        float cx = tugCenter();
        sol.tx = cx - tugReach();
        dusk.tx = cx + tugReach();
    }

    private float tugCenter() { return getWidth() * 0.56f; }
    private float tugReach() { return ThemePill.W / 2f + 15 * PX; }
    private float handY() { return feetY - 22 * PX; }

    private void tickTug(long now, float dt) {
        long t = now - tugStart;
        float cx = tugCenter(), cy = handY() - ThemePill.H / 2f;
        if (t < TUG_WALK) {
            // they drag the switch out of its corner into the middle
            float e = ease(t / (float) TUG_WALK);
            pillX = pillHome.x + (cx - ThemePill.W / 2f - pillHome.x) * e;
            pillY = pillHome.y + (cy - pillHome.y) * e;
            pillStretch = 1;
            sol.sprite.grabDeg = dusk.sprite.grabDeg = -999;
        } else if (t < TUG_WALK + TUG_PULL) {
            float p = (t - TUG_WALK) / (float) TUG_PULL;
            float amp = 6 + 22 * p;
            float wob = (float) Math.sin(p * Math.PI * 2 * 3.2) * amp;
            pillX = cx - ThemePill.W / 2f + wob;
            pillY = cy;
            pillStretch = 1 + 0.10f * p + 0.03f * (float) Math.abs(Math.sin(p * 40));
            float reach = tugReach() + ThemePill.W * (pillStretch - 1) / 2f;
            sol.sx = sol.tx = cx - reach + wob;
            dusk.sx = dusk.tx = cx + reach + wob;
            sol.sprite.walking = dusk.sprite.walking = false;
            sol.sprite.grabDeg = 0;
            dusk.sprite.grabDeg = 180;
            sol.sprite.tilt = -(6 + 6 * p) + wob * 0.15f;
            dusk.sprite.tilt = (6 + 6 * p) + wob * 0.15f;
        } else if (!snapped) {
            snap(now, cx, cy);
        } else if (t > TUG_WALK + TUG_PULL + TUG_FALL) {
            if (index >= 0 && steps.get(index).tug) go(index + 1);
        }
        // the pieces fly apart and fall
        for (float[] p : pieces) {
            p[3] += 1400 * dt;
            p[0] += p[2] * dt;
            p[1] += p[3] * dt;
            p[4] += p[5] * dt;
        }
        // after the snap both land on their backsides and get up again
        if (snapped) {
            float k = Math.min(1, (now - snapAt) / 900f);
            sol.sprite.tilt = -22 * (1 - k);
            dusk.sprite.tilt = 22 * (1 - k);
        }
    }

    private void snap(long now, float cx, float cy) {
        snapped = true;
        snapAt = now;
        float half = ThemePill.W * pillStretch / 2f;
        pieces.add(new float[]{cx - half, cy, -380, -520, 0, -5.5f, 0});
        pieces.add(new float[]{cx, cy, 380, -520, 0, 5.5f, 1});
        java.util.Random r = new java.util.Random(now);
        for (int i = 0; i < 8; i++)
            pieces.add(new float[]{cx - 4, cy + ThemePill.H / 2f, (r.nextFloat() - 0.5f) * 700, -250 - r.nextFloat() * 450, 0, (r.nextFloat() - 0.5f) * 14, 2});
        sol.sprite.grabDeg = dusk.sprite.grabDeg = -999;
        sol.jumpAt = dusk.jumpAt = now;
        sol.tx = sol.sx - 70;
        dusk.tx = dusk.sx + 70;
        sol.sx = sol.tx;     // knocked back, no walking
        dusk.sx = dusk.tx;
        // the switch is gone for real until it's turned back on in Settings
        app.settings.themeSwitch = false;
        app.settings.save();
        app.settingsPage.syncSwitch();
        app.updatePill();
        brokeSwitch = true;
    }

    private static float ease(float t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }

    private void paintTug(Graphics2D g2) {
        Step s = index >= 0 && index < steps.size() ? steps.get(index) : null;
        boolean inTug = s != null && s.tug;
        if (!inTug && pieces.isEmpty()) return;
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        int w = ThemePill.W, h = ThemePill.H;
        if (inTug && !snapped) {
            float sw = w * pillStretch;
            if (pillImg != null) g.drawImage(pillImg, Math.round(pillX - (sw - w) / 2f), Math.round(pillY), Math.round(sw), h, null);
            else { g.setColor(new Color(0x1E2230)); g.fill(Ui.rr(pillX, pillY, sw, h - 2, (h - 2) / 2f)); }
            // stress cracks in the middle as it stretches
            float p = (System.currentTimeMillis() - tugStart - TUG_WALK) / (float) TUG_PULL;
            if (p > 0.55f) {
                float mx = pillX + w / 2f, a = Math.min(1, (p - 0.55f) / 0.4f);
                g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(new Color(255, 255, 255, (int) (220 * a)));
                Path2D c = new Path2D.Float();
                c.moveTo(mx, pillY + 2);
                c.lineTo(mx - 4, pillY + h * 0.3f);
                c.lineTo(mx + 3, pillY + h * 0.55f);
                c.lineTo(mx - 3, pillY + h * 0.8f * a);
                g.draw(c);
            }
        }
        long since = System.currentTimeMillis() - snapAt;
        float alpha = snapped ? Math.max(0, 1 - Math.max(0, since - 700) / 700f) : 1;
        if (snapped && since < 160) {        // the snap: a quick flash
            g.setColor(new Color(255, 240, 200, (int) (180 * (1 - since / 160f))));
            g.fill(new Ellipse2D.Float(tugCenter() - 46, handY() - 46, 92, 92));
        }
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        for (float[] p : pieces) {
            AffineTransform t = g.getTransform();
            if (p[6] == 2) {
                g.translate(p[0], p[1]);
                g.rotate(p[4]);
                g.setColor(new Color(0xFFD27A));
                g.fill(new Rectangle2D.Float(-2.5f, -2.5f, 5, 5));
            } else {
                float half = w / 2f;
                g.translate(p[0] + half / 2f, p[1] + h / 2f);
                g.rotate(p[4]);
                g.translate(-half / 2f, -h / 2f);
                if (pillImg != null) {
                    int sx0 = p[6] == 0 ? 0 : pillImg.getWidth() / 2;
                    g.drawImage(pillImg, 0, 0, Math.round(half), h, sx0, 0, sx0 + pillImg.getWidth() / 2, pillImg.getHeight(), null);
                } else {
                    g.setColor(new Color(0x1E2230));
                    g.fill(new Rectangle2D.Float(0, 0, half, h - 2));
                }
            }
            g.setTransform(t);
        }
        if (snapped && since > 1400) pieces.clear();
        g.dispose();
    }

    // ------------------------------------------------------------------ frame

    private void tick(long now) {
        float dt = Math.min(0.05f, (now - lastTick) / 1000f);
        lastTick = now;
        Step s = index >= 0 && index < steps.size() ? steps.get(index) : null;
        boolean inTug = s != null && s.tug;
        Rectangle before = spriteBounds();
        for (Guide g : new Guide[]{sol, dusk}) walk(g, now, dt, g == speaker() && index <= 1 && g.sx > 0);
        if (inTug || !pieces.isEmpty()) tickTug(now, dt);
        else { sol.sprite.tilt = 0; dusk.sprite.tilt = 0; }
        bubble.tick(now);
        boolean moving = hx.isMoving() || hy.isMoving() || hw.isMoving() || hh.isMoving() || dim.isMoving() || fade.isMoving()
                || inTug || !pieces.isEmpty();
        if (moving) repaint();
        else { Rectangle a = spriteBounds(); a.add(before); repaint(a); }
        if (bubble.isVisible() && !moving) bubble.place();
    }

    /** Walks a guide towards its target, then idles: breathing, jumping, waving and pointing. */
    private void walk(Guide g, long now, float dt, boolean waveOnArrival) {
        Sprite sp = g.sprite;
        float dx = g.tx - g.sx;
        if (Math.abs(dx) > 1.5f) {
            float step = Math.min(Math.abs(dx), 330f * dt);
            g.sx += Math.signum(dx) * step;
            sp.walking = true;
            sp.facing = dx > 0 ? 1 : -1;
            sp.walk += step * 0.075f;
        } else {
            if (sp.walking && waveOnArrival) g.waveUntil = now + 2400;      // say hi on arrival
            g.sx = g.tx;
            sp.walking = false;
        }
        sp.breathe += dt * 2.4f;
        float jt = (now - g.jumpAt) / 520f;
        sp.lift = jt >= 0 && jt < 1 ? (float) Math.sin(jt * Math.PI) * 9f : 0;
        sp.wave = now < g.waveUntil && !sp.walking ? 1 : Math.max(0, sp.wave - dt * 4);
        if (g.pointAt != null && !sp.walking) {
            float shx = g.sx, shy = feetY - 24 * PX;
            sp.pointDeg = (float) Math.toDegrees(Math.atan2(g.pointAt.y - shy, g.pointAt.x - shx));
        } else sp.pointDeg = -999;
    }

    private Rectangle spriteBounds() {
        int w = (int) (30 * PX), h = (int) (48 * PX);
        Rectangle r = new Rectangle((int) sol.sx - w / 2, (int) feetY - h, w, h + 14);
        r.add(new Rectangle((int) dusk.sx - w / 2, (int) feetY - h, w, h + 14));
        return r;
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
        RoundRectangle2D hole = hasHole ? new RoundRectangle2D.Float(hx.get(), hy.get(), hw.get(), hh.get(), 18, 18) : null;
        g2.setColor(new Color(6, 8, 20, (int) (255 * dim.get())));
        // the shade: plain rectangles (no antialiasing mask over the whole window), antialiased only around the hole
        int W = getWidth(), H = getHeight();
        Object aa = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        if (hole == null) g2.fillRect(0, 0, W, H);
        else {
            int x0 = (int) Math.floor(hole.getX()), y0 = (int) Math.floor(hole.getY());
            int x1 = (int) Math.ceil(hole.getX() + hole.getWidth()), y1 = (int) Math.ceil(hole.getY() + hole.getHeight());
            g2.fillRect(0, 0, W, Math.max(0, y0));
            g2.fillRect(0, y1, W, Math.max(0, H - y1));
            g2.fillRect(0, y0, Math.max(0, x0), y1 - y0);
            g2.fillRect(x1, y0, Math.max(0, W - x1), y1 - y0);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Area rim = new Area(new Rectangle(x0, y0, x1 - x0, y1 - y0));
            rim.subtract(new Area(hole));
            g2.fill(rim);
        }
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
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
        if (sol != null) {
            Guide back = speaker() == sol ? dusk : sol;      // the speaker in front
            back.sprite.paint(g2, back.sx, feetY, PX);
            speaker().sprite.paint(g2, speaker().sx, feetY, PX);
        }
        paintTug(g2);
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
            primary.setVisible(!s.tug);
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

        /** Above the speaker's head, kept inside the window and out of the spotlight when possible. */
        void place() {
            if (step == null) return;
            int h = height();
            float tx = step.tug ? tugCenter() : speaker().tx;
            float headY = feetY - 36 * PX;
            int x = (int) Math.max(16, Math.min(getParentW() - W - 16, tx - W / 2f));
            int y = (int) (headY - h - (step.tug ? 40 : 10));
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
                int sx = primary.isVisible() ? W - 20 - bw - 8 - sw : W - 20 - sw;
                skip.setBounds(sx, h - 48, sw, 32);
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
            float ox = speaker().tx - getX();          // grow from the guide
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
            Guide who = speaker();
            // card
            g2.setColor(new Color(0, 0, 0, 50));
            g2.fill(Ui.rr(0, 4, w, h - 4, 20));
            g2.setColor(Ui.SURFACE_SOLID);
            g2.fill(Ui.rr(0, 0, w, h - 4, 20));
            float gx = (step.tug ? tugCenter() : who.sx) - getX(), headY = feetY - 34 * PX - getY();
            if (gx > 24 && gx < w - 24 && headY > h) {          // a little tail down to the speaker's head
                Path2D tail = new Path2D.Float();
                tail.moveTo(gx - 12, h - 6);
                tail.lineTo(gx + 12, h - 6);
                tail.lineTo(gx + 2, h + 6);
                tail.closePath();
                g2.fill(tail);
            }
            g2.setPaint(new GradientPaint(0, 0, Ui.alpha(who.color, 70), w, 0, Ui.alpha(who.color, 0)));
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
            // who's talking
            g2.setFont(Ui.font(Ui.SEMIBOLD, 10.5f));
            String name = step.tug ? "SOL + DUSK" : who.name;
            int nw = g2.getFontMetrics().stringWidth(name);
            g2.setColor(step.tug ? Ui.TEXT_2 : who.color);
            g2.drawString(name, w - 22 - nw, 26);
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
