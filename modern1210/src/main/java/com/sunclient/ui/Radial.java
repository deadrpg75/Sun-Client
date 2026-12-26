package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import com.sunclient.hooks.MenuTheme;
import com.sunclient.mixin.gui.SliderAccess;
import com.sunclient.mixin.gui.WidgetAccess;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.LockIconButton;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.ChatOptionsScreen;
import net.minecraft.client.gui.screens.options.MouseSettingsScreen;
import net.minecraft.client.gui.screens.options.OnlineOptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The option menus inside the Esc menu, drawn as one branching menu (as on 1.8.9). (The Esc menu itself is a grid like Minecraft's.) A hub in the middle names the
 * menu; its buttons branch off to the sides they have in Minecraft, in the same order, and Done / Quit is the bar below.
 * Clicking a button that opens another menu turns that button into the next hub and its own buttons grow out of it;
 * going back folds the hub into the button again.
 *
 * The screens underneath stay Minecraft's: their real buttons are moved to the branch layout and get every click and
 * drag themselves. Only drawing and layout happen here.
 */
public final class Radial {
    private Radial() {}

    private static final class Node {
        AbstractWidget b;
        /** A small icon button (the difficulty lock) sitting at the end of this node's bar. */
        Node side;
        float vx, vy, vw, hover, x, y, w, h;
    }

    /** What was on screen when a menu was left, fading out behind the next one. */
    private static final class Ghost { String label; float x, y, w, h, slider; boolean enabled; }

    private static final float MOVE_MS = 240f, PAUSE_MS = 150f, FADE_MS = 80f;
    /** Frames until the clock of the entry starts. */
    private static int fresh;

    private static Screen screen;
    private static final List<Node> nodes = new ArrayList<Node>(), left = new ArrayList<Node>(), right = new ArrayList<Node>(),
            top = new ArrayList<Node>(), bottom = new ArrayList<Node>();
    /** The Esc menu's rows between Back to Game and Quit: two buttons, or one across. */
    private static final List<Node[]> grid = new ArrayList<Node[]>();
    private static final List<AbstractWidget> built = new ArrayList<AbstractWidget>();
    private static final Map<AbstractWidget, float[]> vanilla = new WeakHashMap<AbstractWidget, float[]>();
    private static Node back;
    private static String title = "", hint = "";
    private static float cx, cy, hubW, hubH, ls, scroll, scrollTo, scrollMax;
    private static long since, lastFrame, pressedAt;
    private static AbstractWidget held;
    private static MouseButtonEvent info;
    private static boolean down;

    private static final List<Ghost> ghosts = new ArrayList<Ghost>();
    /** The button that was clicked: the next menu's hub starts as this. */
    private static float[] origin;
    private static String pressedLabel = "";
    /** Labels of the buttons that led here, one per open menu, with the menu they belong to. */
    private static final List<Object[]> trail = new ArrayList<Object[]>();
    /** Going back: the button the hub folds into. */
    private static String folding;

    // ------------------------------------------------------------------ which screens

    public static boolean applies(Screen s) {
        if (s == null || !ClientSettings.get().radialPause) return false;
        if (s instanceof PauseRadial) return true;
        Class<?> c = s.getClass();
        return c == OptionsScreen.class || c == VideoSettingsScreen.class || c == SkinCustomizationScreen.class || c == ChatOptionsScreen.class
                || c == SoundOptionsScreen.class || c == OnlineOptionsScreen.class || c == MouseSettingsScreen.class
                || c == AccessibilityOptionsScreen.class || c == ControlsScreen.class;
    }

    private static String titleOf(Screen s) {
        return s instanceof PauseScreen ? net.minecraft.network.chat.Component.translatable("menu.returnToGame").getString() : s.getTitle().getString();
    }

    // ------------------------------------------------------------------ layout

    /** The screen's own buttons, then the ones in its option list, which gives them no place until it draws them. */
    private static List<AbstractWidget> buttons(Screen s, List<AbstractWidget> rows) {
        List<AbstractWidget> all = new ArrayList<AbstractWidget>();
        for (GuiEventListener c : s.children()) {
            if (c instanceof OptionsList list) {
                int row = 0;
                for (GuiEventListener entry : list.children()) {
                    int col = 0;
                    if (entry instanceof ContainerEventHandler e) for (GuiEventListener w : e.children()) if (usable(w)) {
                        AbstractWidget b = (AbstractWidget) w;
                        if (!vanilla.containsKey(b)) vanilla.put(b, new float[]{-155 + 160 * col, 40 + row * 25, b.getWidth()});
                        rows.add(b);
                        col++;
                    }
                    row++;
                }
            } else if (usable(c)) all.add((AbstractWidget) c);
        }
        all.addAll(rows);
        return all;
    }

    private static boolean usable(GuiEventListener w) {
        return (w instanceof AbstractButton || w instanceof AbstractSliderButton) && !label((AbstractWidget) w).isEmpty();
    }

    private static String label(AbstractWidget b) { return b.getMessage().getString(); }

    private static void build(Screen s) {
        List<AbstractWidget> rows = new ArrayList<AbstractWidget>(), all = buttons(s, rows);
        if (s == screen && !built.isEmpty() && same(all)) return;
        Map<AbstractWidget, Node> old = new IdentityHashMap<AbstractWidget, Node>();
        if (s == screen) for (Node n : nodes) old.put(n.b, n);
        built.clear();
        built.addAll(all);
        java.util.Set<String> seen = new java.util.HashSet<String>();
        for (AbstractWidget b : rows) if (!seen.add(label(b))) all.remove(b);       // a mod that adds the same option to every section
        nodes.clear(); left.clear(); right.clear(); top.clear(); bottom.clear(); grid.clear();
        back = null;
        List<Node> small = new ArrayList<Node>();
        float minX = 1e9f, maxX = -1e9f, maxY = -1e9f, minY = 1e9f;
        for (AbstractWidget b : all) {
            float[] v = vanilla.get(b);
            if (v == null) vanilla.put(b, v = new float[]{b.getX() - s.width / 2f, b.getY(), b.getWidth()});
            if (!b.visible) continue;
            float y = !rows.isEmpty() && !rows.contains(b) ? v[1] + (v[1] > s.height / 2f ? 10000 : 0) : v[1];     // the footer is below every row
            Node n = old.containsKey(b) ? old.get(b) : new Node();
            n.b = b; n.side = null;
            n.vw = v[2]; n.vx = v[0] + v[2] / 2f; n.vy = y;
            minX = Math.min(minX, v[0]); maxX = Math.max(maxX, v[0] + v[2]);
            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            if (b instanceof LockIconButton) small.add(n); else nodes.add(n);
        }
        if (nodes.isEmpty()) return;
        for (Node n : small) {                       // the difficulty lock goes with the bar left of it
            Node to = null;
            for (Node o : nodes) if (Math.abs(o.vy - n.vy) < 6 && o.vx < n.vx && (to == null || o.vx > to.vx)) to = o;
            if (to != null && to.side == null) to.side = n; else nodes.add(n);
        }
        if (s instanceof PauseScreen) for (Node n : nodes) if (back == null || n.vy < back.vy) back = n;     // Back to Game: the hub does this one
        boolean pause = s instanceof PauseScreen;
        float mid = pause ? (minX + maxX) / 2f : 0;
        List<Node> rest = new ArrayList<Node>();
        for (Node n : nodes) {
            String l = label(n.b).toLowerCase();
            if (n == back) continue;
            if (n.vy > maxY - 4 && maxY > minY) bottom.add(n);
            else if (!pause && n.vw > 220 && n.vy < minY + 4) top.add(n);                          // the master volume slider
            else rest.add(n);
        }
        if (back != null) nodes.remove(back);
        Comparator<Node> across = new Comparator<Node>() { public int compare(Node a, Node b) { return Float.compare(a.vx, b.vx); } };
        Collections.sort(bottom, across);
        Collections.sort(top, across);
        Collections.sort(rest, new Comparator<Node>() { public int compare(Node a, Node b) { return a.vy != b.vy ? Float.compare(a.vy, b.vy) : Float.compare(a.vx, b.vx); } });
        if (pause) {                                 // Minecraft's order, with Options and the button beside it last
            Node options = null;
            for (Node n : rest) if (options(n)) options = n;
            if (options != null) {
                List<Node> last = new ArrayList<Node>();
                last.add(options);
                for (Node n : rest) if (n != options && last.size() < 2 && Math.abs(n.vy - options.vy) < 4) last.add(n);
                rest.removeAll(last);
                rest.addAll(last);
            }
            Node wide = null;                        // an odd one out goes across, Solar Mods if it's there
            if (rest.size() % 2 == 1) for (Node n : rest) if (wide == null || label(n.b).toLowerCase().contains("solar mods")) wide = n;
            for (int i = 0; i < rest.size(); i++) {
                Node n = rest.get(i);
                if (n == wide) { grid.add(new Node[]{n}); continue; }
                Node m = null;
                while (++i < rest.size()) { if (rest.get(i) == wide) { grid.add(new Node[]{wide}); continue; } m = rest.get(i); break; }
                grid.add(m == null ? new Node[]{n} : new Node[]{n, m});
            }
            return;
        }
        for (Node n : rest) {                        // each button keeps its side; full-width ones go to the shorter column
            boolean l = n.vx < mid - 4 || (Math.abs(n.vx - mid) <= 4 && left.size() <= right.size());
            (l ? left : right).add(n);
        }
    }

    private static boolean options(Node n) { return label(n.b).equals(net.minecraft.network.chat.Component.translatable("menu.options").getString()); }

    private static boolean same(List<?> now) {
        if (now.size() != built.size()) return false;
        for (int i = 0; i < built.size(); i++) if (now.get(i) != built.get(i)) return false;
        for (Node n : nodes) if (!n.b.visible) return false;
        return true;
    }

    /** Text size unit at which a button is as tall as Minecraft's (20 units), so these menus follow the GUI scale. */
    private static final float UNIT = 20f / 2.4f;

    /** Moves the real buttons to their branches. */
    private static void place(Screen s) {
        if (s instanceof PauseScreen) { placeGrid(s); return; }
        int bar = 26;                                        // the search bar's room at the top
        int w = s.width, h = s.height - bar, rows = Math.max(1, Math.max(left.size(), right.size()));
        float bwf = 13.5f, extra = (top.isEmpty() ? 0 : 1.4f) + (bottom.isEmpty() ? 0 : 1.6f);
        ls = Math.min(UNIT, w * 0.94f / (bwf * 2 + 19f));
        float fit = h * 0.93f / ((Math.max(rows, 2.4f) + extra) * 3.1f);
        ls = Math.max(Math.max(5.5f, ls * 0.76f), Math.min(ls, fit));      // long menus scroll before they get hard to read
        float bh = ls * 2.4f, bw = ls * bwf, gap = ls * 0.7f, step = bh + gap;
        hubW = Math.max(ls * 9.4f, Math.min(ls * 13f, width(title, ls * 1.15f, Text.DISPLAY) + ls * 2.2f)); hubH = ls * 6.2f;
        // rows that don't fit (small windows): the wheel moves them
        int fitRows = Math.max(3, (int) Math.floor((h * 0.95f / (ls * 3.1f)) - extra)), shown = Math.min(rows, fitRows);
        scrollMax = Math.max(0, rows - shown);
        scrollTo = Math.max(0, Math.min(scrollMax, scrollTo));
        cx = w / 2f;
        float colH = Math.max(shown * step - gap, hubH);
        float total = colH + (top.isEmpty() ? 0 : bh + gap * 2.2f) + (bottom.isEmpty() ? 0 : bh + gap * 2.2f);
        cy = bar + h / 2f + ((top.isEmpty() ? 0 : 1) - (bottom.isEmpty() ? 0 : 1)) * (bh + gap * 2.2f) / 2f;
        float colX = hubW / 2f + ls * 3f + bw / 2f;
        float bend = ls * 2.4f * Math.max(0, Math.min(1, (shown - 3) / 3f));
        column(left, -1, colX, bw, bh, step, bend, shown);
        column(right, 1, colX, bw, bh, step, bend, shown);
        float edge = Math.max(colH, hubH) / 2f + gap * 2.2f + bh / 2f;
        float topY = cy - edge;
        for (int i = 0; i < top.size(); i++) {
            float tw = colX * 2 + bw - bend * 2;
            spot(top.get(i), cx + (i - (top.size() - 1) / 2f) * (tw + gap * 2), topY, top.size() == 1 ? tw : Math.min(tw, bw), bh);
        }
        float barW = Math.min(bw * 1.5f, (colX * 2 + bw - bend * 2 - gap * (bottom.size() - 1)) / Math.max(1, bottom.size()));
        for (int i = 0; i < bottom.size(); i++) spot(bottom.get(i), cx + (i - (bottom.size() - 1) / 2f) * (barW + gap), cy + edge, barW, bh);
    }

    /** The Esc menu, laid out like Minecraft's: Back to Game across the top, pairs of buttons under it, Quit across the bottom. */
    private static void placeGrid(Screen s) {
        int w = s.width, h = s.height, rows = grid.size() + (bottom.isEmpty() ? 1 : 2);
        ls = Math.min(Math.min(UNIT, w * 0.94f / 26f), h * 0.94f / (rows * 3.1f));
        float bh = ls * 2.4f, gap = ls * 0.7f, step = bh + gap, full = ls * 26f, half = (full - gap) / 2f;
        scrollMax = 0;
        cx = w / 2f;
        cy = h / 2f - (rows * step - gap) / 2f + bh / 2f;
        hubW = full; hubH = bh;
        float y = cy;
        for (Node[] r : grid) {
            y += step;
            if (r.length == 1) spot(r[0], cx, y, full, bh);
            else for (int i = 0; i < 2; i++) spot(r[i], cx + (i * 2 - 1) * (half + gap) / 2f, y, half, bh);
        }
        float bar = (full - gap * (bottom.size() - 1)) / Math.max(1, bottom.size());
        for (int i = 0; i < bottom.size(); i++) spot(bottom.get(i), cx + (i - (bottom.size() - 1) / 2f) * (bar + gap), y + step, bar, bh);
    }

    private static void column(List<Node> col, int side, float colX, float bw, float bh, float step, float bend, int shown) {
        for (int i = 0; i < col.size(); i++) {
            float row = i - (Math.min(shown, col.size()) - 1) / 2f - scroll * (col.size() > shown ? 1 : 0), d = Math.max(-1, Math.min(1, row / Math.max(1, (shown - 1) / 2f)));
            Node n = col.get(i);
            spot(n, cx + side * (colX - bend * d * d), cy + row * step, bw, bh);
            if (col.size() > shown && Math.abs(row) > (shown - 1) / 2f + 0.55f) n.w = 0;       // scrolled out
        }
    }

    /** n's bar centred on (x, y); its real button follows, so clicks and drags land where it is drawn. */
    private static void spot(Node n, float x, float y, float w, float h) {
        n.x = x - w / 2f; n.y = y - h / 2f; n.w = w; n.h = h;
        if (n.side != null) {
            n.w = w - h - ls * 0.4f;
            n.side.x = x + w / 2f - h; n.side.y = n.y; n.side.w = n.side.h = h;
            real(n.side);
        }
        real(n);
    }

    private static void real(Node n) {
        n.b.setX(Math.round(n.x)); n.b.setY(Math.round(n.y));
        n.b.setWidth(Math.max(0, Math.round(n.w))); n.b.setHeight(Math.round(n.h));
    }

    // ------------------------------------------------------------------ moving between menus

    private static void enter(Screen s, long now) {
        boolean chained = screen != null && now - lastFrame < 400;
        folding = null;
        if (!chained) { trail.clear(); ghosts.clear(); origin = null; }
        else {
            int known = -1;
            for (int i = 0; i < trail.size(); i++) if (trail.get(i)[0] == s) known = i;
            if (known >= 0) {                                              // back to a menu that is still open
                folding = (String) trail.get(known)[1];
                while (trail.size() > known) trail.remove(trail.size() - 1);
                origin = null;
            } else if (now - pressedAt < 1500 && origin != null) trail.add(new Object[]{screen, pressedLabel});
            else origin = null;
        }
        title = clean(titleOf(s));
        since = now; fresh = 2;
        scroll = scrollTo = 0;
        held = null;
        built.clear();
        nodes.clear();
    }

    private static float cubic(float t) { t = Math.max(0, Math.min(1, t)); float u = 1 - t; return 1 - u * u * u; }

    private static float mix(float a, float b, float t) { return a + (b - a) * t; }

    static String clean(String s) {
        if (s == null) return "";
        s = s.replaceAll("§.", "").trim();
        if (s.endsWith(":")) s = s.substring(0, s.length() - 1);
        return s.endsWith("...") ? s.substring(0, s.length() - 3) : s.endsWith("…") ? s.substring(0, s.length() - 1) : s;
    }

    private static boolean opens(AbstractWidget b) { String s = label(b).replaceAll("§.|:$", ""); return s.endsWith("...") || s.endsWith("…"); }

    // ------------------------------------------------------------------ drawing

    public static void draw(Screen s, GuiGraphics g, int mouseX, int mouseY) {
        com.sunclient.util.MenuTest.frame();
        RenderUtil.G = g;
        Theme.pollAuto();
        MenuTheme.keep++;                            // light text on glass, on the light theme too
        try { draw(s, mouseX, mouseY); } finally { MenuTheme.keep--; }
    }

    private static void draw(Screen s, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (now - lastFrame > 400) { query = ""; everywhere = false; }     // came from outside the option menus: a new search
        if (s != screen || now - lastFrame > 400) enter(s, now);
        build(s);
        screen = s;
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        if (fresh > 0) { fresh--; since = now; }             // the first frame can be slow (fonts, glass): the motion starts after it
        lastFrame = now;
        scroll += (scrollTo - scroll) * Math.min(1, dt * 16);
        if (nodes.isEmpty()) return;
        place(s);
        boolean linked = origin != null || folding != null;
        boolean pause = s instanceof PauseScreen;
        float t = (now - since) / (pause ? PAUSE_MS : MOVE_MS), e = cubic(t);
        float shade = linked ? 1 : e;

        if (mc.level == null) Theme.backdrop(s.width, s.height);
        RenderUtil.rect(0, 0, s.width, s.height, Theme.alpha(0x0A0612, Math.round((mc.level == null ? 0x30 : 0x78) * shade)));

        // the menu that was left
        float gone = 1 - (now - since) / FADE_MS;
        if (gone > 0) for (Ghost g : ghosts) {
            float out = (1 - gone) * ls * 1.5f * Math.signum(g.x + g.w / 2f - cx);
            bar(g.x + out, g.y, g.w, g.h, g.label, g.slider, g.enabled, false, 0, gone);
        } else ghosts.clear();

        // the hub: starts as the clicked button, or as the menu it was before folding back
        boolean overHub = overHub(mouseX, mouseY);
        float hw = hubW, hh = hubH, hx = cx, hy = cy, ha = 1;
        if (origin != null && t < 1) {
            hx = mix(origin[0], cx, e); hy = mix(origin[1], cy, e); hw = mix(origin[2], hubW, e); hh = mix(origin[3], hubH, e);
        } else if (pause) {                                    // the Esc menu grows out of the middle of the screen as one
            float k = mix(0.55f, 1, e);
            hx = mix(s.width / 2f, cx, k); hy = mix(s.height / 2f, cy, k); hw *= k; hh *= k; ha = e;
        } else if (origin == null) { ha = e; hw *= mix(0.8f, 1, e); hh *= mix(0.8f, 1, e); }

        if (!(s instanceof PauseScreen)) for (Node n : nodes) if (n.w > 0) branch(n, hx, hy, hw, hh, cubic(t * 1.25f - 0.15f) * ha);
        hub(hx, hy, hw, hh, overHub, ha, mix(origin == null ? 1 : 0.35f, 1, e));

        drag(mouseX, mouseY);
        Node pointed = held != null ? null : pointed(mouseX, mouseY);
        for (Node n : nodes) {
            n.hover += ((n == pointed || n.b == held ? 1 : 0) - n.hover) * Math.min(1, dt * 16);
            if (n.w <= 0) continue;
            // further rows leave the hub a touch later
            float far = Math.abs(n.y + n.h / 2f - cy) / Math.max(1, s.height / 2f), p = cubic(t * 1.4f - 0.12f - far * 0.28f), a = Math.min(1, p * 1.3f);
            float tx = n.x + n.w / 2f, ty = n.y + n.h / 2f, x, y, w = n.w, h = n.h;
            if (folding != null && t < 1 && clean(n.b.getMessage().getString()).equals(folding)) {      // the old hub becomes this button again
                x = mix(cx, tx, e); y = mix(cy, ty, e); w = mix(hubW, w, e); h = mix(hubH, h, e); a = 1;
            } else if (pause) {
                float k = mix(0.55f, 1, e);
                x = mix(s.width / 2f, tx, k); y = mix(s.height / 2f, ty, k); w *= k; h *= k; a = e;
            } else {
                float sx = cx + Math.signum(tx - cx) * Math.min(Math.abs(tx - cx), hubW * 0.35f), sy = mix(cy, ty, 0.55f);
                x = mix(sx, tx, p); y = mix(sy, ty, p); w *= mix(0.6f, 1, p); h *= mix(0.6f, 1, p);
            }
            if (!matches(n.b)) a *= 0.18f;
            if (a <= 0.01f) continue;
            float value = slider(n.b);
            bar(x - w / 2f, y - h / 2f, w, h, n.b.getMessage().getString(), value, n.b.active, opens(n.b), n.hover, a);
            if (n.side != null) lock(n.side, mouseX, mouseY, a);
        }
        if (scrollMax > 0) scrollHint(s);
        if (searchable(s)) searchBar(s, mouseX, mouseY);
        tooltips(mouseX, mouseY);
    }

    private static float slider(AbstractWidget b) { return b instanceof AbstractSliderButton ? (float) ((SliderAccess) b).sun$value() : -1; }

    private static float width(String s, float size, String weight) { return Text.width(s, size, weight); }

    private static float height(float size) { return Text.height(size); }

    /** align 0 = left, 0.5 = centred, 1 = right. */
    private static void text(String s, float x, float y, float size, String weight, float align, int color) {
        if ((color >>> 24) >= 6) Text.draw(s, x - align * Text.width(s, size, weight), y, size, weight, color);
    }

    private static void hub(float x, float y, float w, float h, boolean over, float a, float text) {
        boolean bar = screen instanceof PauseScreen;        // the Esc menu's Back to Game is a plain wide button
        float r = h * (bar ? 0.42f : 0.36f), l = x - w / 2f, t = y - h / 2f;
        Shape.shadow(l, t + ls * 0.3f, w, h, r, ls * 1.1f, Theme.alpha(0x000000, Math.round(0x60 * a)));
        if (over) Shape.shadow(l, t, w, h, r, ls * 0.8f, Theme.alpha(Look.hi(), Math.round(0x60 * a)));
        Shape.box(l, t, w, h, r, Theme.alpha(RenderUtil.lerpColor(Look.hi(), 0xFFFFFFFF, over ? 0.5f : 0.35f), Math.round(255 * a)),
                Theme.alpha(Look.lo(), Math.round(255 * a)), 0.6f, Theme.alpha(0xFFFFFF, Math.round(0x70 * a)));
        float fs = ls * 1.15f, max = w - ls * 1.2f;
        fs *= Math.min(1f, max / Math.max(1, width(title, fs, Text.DISPLAY)));
        int ink = Look.ink();
        if (bar) {
            fs = ls * 0.96f;
            text(title, x, y - height(fs) / 2f, fs, Text.SEMIBOLD, 0.5f, Theme.alpha(ink, Math.round(255 * a * text)));
            return;
        }
        String sub = trail.isEmpty() ? "Done" : "Back";
        text(title, x, y - height(fs) * 0.95f, fs, Text.DISPLAY, 0.5f, Theme.alpha(ink, Math.round(255 * a * text)));
        text(sub, x, y + ls * 0.55f, ls * 0.78f, Text.SEMIBOLD, 0.5f, Theme.alpha(ink, Math.round((over ? 0xF0 : 0xA0) * a * text)));
    }

    /** The branch from the hub to a button. */
    private static void branch(Node n, float hx, float hy, float hw, float hh, float grow) {
        if (grow <= 0.02f) return;
        float tx = n.x + n.w / 2f, ty = n.y + n.h / 2f, x0, y0, x1, y1;
        boolean vertical = top.contains(n) || bottom.contains(n);
        if (vertical) {
            float up = top.contains(n) ? -1 : 1;
            x0 = hx + Math.max(-hw * 0.3f, Math.min(hw * 0.3f, tx - hx)); y0 = hy + up * hh / 2f; x1 = tx; y1 = ty - up * n.h / 2f;
        } else {
            float side = Math.signum(tx - cx);
            x0 = hx + side * hw / 2f; y0 = hy + Math.max(-hh * 0.3f, Math.min(hh * 0.3f, (ty - cy) * 0.22f)); x1 = tx - side * n.w / 2f; y1 = ty;
        }
        int steps = 18, count = Math.max(2, Math.round(steps * grow) + 1);
        float[] v = new float[count * 2];
        for (int i = 0; i < count; i++) {
            float t = i / (float) steps, u = 1 - t, mx = (x0 + x1) / 2f, my = (y0 + y1) / 2f;
            float ax = vertical ? x0 : mx, ay = vertical ? my : y0, bx = vertical ? x1 : mx, by = vertical ? my : y1;
            v[i * 2] = u * u * u * x0 + 3 * u * u * t * ax + 3 * u * t * t * bx + t * t * t * x1;
            v[i * 2 + 1] = u * u * u * y0 + 3 * u * u * t * ay + 3 * u * t * t * by + t * t * t * y1;
        }
        RenderUtil.poly(v, false, 0.7f + 0.5f * n.hover, Theme.alpha(RenderUtil.lerpColor(0xFFFFFFFF, Look.hi(), 0.35f + 0.65f * n.hover), Math.round((0x48 + 0x90 * n.hover) * Math.min(1, grow))));
    }

    /** One glass button: a slider fills up, "Name: value" shows its value at the right, a menu gets an arrow. */
    static void bar(float x, float y, float w, float h, String text, float slider, boolean enabled, boolean opens, float hover, float a) {
        float r = h * 0.42f, full = h;
        glass(x, y, w, h, r, hover, a);
        if (slider >= 0) {
            float k = Math.max(0, Math.min(1, slider)), kx = x + r * 0.8f + k * (w - r * 1.6f);
            Shape.box(x, y, Math.max(h * 0.84f, k >= 0.995f ? w : kx - x + r * 0.5f), h, r, Theme.alpha(Look.hi(), Math.round(0x58 * a)), Theme.alpha(Look.lo(), Math.round(0x58 * a)), 0, 0);
            Shape.box(kx - h * 0.07f, y + h * 0.2f, h * 0.14f, h * 0.6f, h * 0.07f, Theme.alpha(0xFFFFFF, Math.round((0xC0 + 0x3F * hover) * a)));
        }
        String s = clean(text), value = "";
        int colon = s.indexOf(": ");
        if (colon > 0 && colon < s.length() - 2) { value = s.substring(colon + 2); s = s.substring(0, colon); }
        h = Math.min(h, ls * 2.6f);                  // while the hub folds back into its button it is taller than its text
        y += (full - h) / 2f;
        float fs = h / 2.4f * 0.96f, pad = h * (slider >= 0 ? 0.62f : 0.42f), room = w - pad * 2, gap = value.isEmpty() ? 0 : h * 0.35f;
        float tw = width(s, fs, Text.SEMIBOLD), vw = value.isEmpty() ? 0 : width(value, fs, Text.SEMIBOLD);
        fs *= Math.min(1, room / Math.max(1, tw + vw + gap));
        int ink = Theme.alpha(enabled ? 0xFFF6EE : 0x9A909C, Math.round((enabled ? 255 : 0xB0) * a));
        float ty = y + h / 2f - height(fs) / 2f;
        if (value.isEmpty() && !opens) text(s, x + w / 2f, ty, fs, Text.SEMIBOLD, 0.5f, ink);
        else {
            text(s, x + pad, ty, fs, Text.SEMIBOLD, 0, ink);
            if (!value.isEmpty()) text(value, x + w - pad, ty, fs, Text.SEMIBOLD, 1, Theme.alpha(enabled ? RenderUtil.lerpColor(Look.kicker(), 0xFFFFFFFF, slider >= 0 ? 0.55f : 0.15f) : 0x9A909C, Math.round(255 * a)));
            else {
                float ax = x + w - pad - h * 0.08f + hover * h * 0.08f, ay = y + h / 2f, k = h * 0.13f;
                RenderUtil.poly(new float[]{ax - k, ay - k * 1.3f, ax + k * 0.3f, ay, ax - k, ay + k * 1.3f}, false, h * 0.06f, Theme.alpha(RenderUtil.lerpColor(0xFFFFFFFF, Look.hi(), hover), Math.round((0x80 + 0x7F * hover) * a)));
            }
        }
    }

    /** A see-through glass bar; pointed at, its own shape lights up, whatever its size. */
    static void glass(float x, float y, float w, float h, float r, float hover, float a) {
        Shape.shadow(x, y + h * 0.1f, w, h, r, h * 0.3f, Theme.alpha(0x000000, Math.round(0x40 * a)));
        if (hover > 0.02f) Shape.shadow(x, y, w, h, r, h * 0.22f, Theme.alpha(Look.hi(), Math.round(0x58 * hover * a)));
        Glass.fade = a;
        boolean drawn = Glass.draw(x, y, w, h, r, Theme.alpha(RenderUtil.lerpColor(0xFF1A1526, 0xFF000000 | Look.lo(), hover * 0.35f), 0x50));
        Glass.fade = 1;
        if (!drawn) Shape.box(x, y, w, h, r, Theme.alpha(0x2A2238, Math.round(0xA8 * a)), Theme.alpha(0x16101F, Math.round(0xB0 * a)), 0, 0);
        Shape.box(x, y, w, h, r, Theme.alpha(RenderUtil.lerpColor(0xFFFFFFFF, Look.hi(), hover), Math.round((0x10 + 0x28 * hover) * a)), Theme.alpha(RenderUtil.lerpColor(0xFFFFFFFF, Look.lo(), hover), Math.round((0x04 + 0x28 * hover) * a)),
                0.6f, Theme.alpha(RenderUtil.lerpColor(0xFFFFFFFF, Look.hi(), hover), Math.round((0x30 + 0x90 * hover) * a)));
    }

    /** The difficulty lock: a padlock, shut once locked. */
    private static void lock(Node n, int mx, int my, float a) {
        n.hover += ((n.b.active && RenderUtil.inside(mx, my, n.x, n.y, n.w, n.h) ? 1 : 0) - n.hover) * 0.3f;
        glass(n.x, n.y, n.w, n.h, n.h * 0.42f, n.hover, a);
        float x = n.x + n.w / 2f, y = n.y + n.h * 0.56f, s = n.h * 0.17f;
        int c = Theme.alpha(n.b.active ? 0xFFF6EE : RenderUtil.lerpColor(Look.hi(), 0xFFFFFFFF, 0.2f), Math.round(255 * a));
        Shape.box(x - s, y - s * 0.6f, s * 2, s * 1.6f, s * 0.35f, c);
        float lift = n.b.active ? s * 1.1f : 0, r = s * 0.62f;
        RenderUtil.poly(new float[]{x - r + lift, y - s * 0.6f, x - r + lift, y - s * 1.2f, x - r * 0.6f + lift, y - s * 1.7f, x + r * 0.6f + lift, y - s * 1.7f, x + r + lift, y - s * 1.2f, x + r + lift, y - s * (n.b.active ? 1f : 0.6f)}, false, s * 0.32f, c);
    }

    private static void scrollHint(Screen s) {
        float h = hubH * 1.4f, k = h * Math.max(0.2f, 1f - scrollMax / (scrollMax + 8f)), x = cx + hubW / 2f + ls * 0.7f;
        Shape.box(x, cy - h / 2f, 1.4f, h, 0.7f, 0x30FFFFFF);
        Shape.box(x, cy - h / 2f + (h - k) * scroll / scrollMax, 1.4f, k, 0.7f, Theme.alpha(Look.hi(), 0xD0));
    }

    /** Minecraft's own explanations of its options. */
    private static void tooltips(int mx, int my) {
        for (Node n : nodes) if (n.w > 0) {
            boolean over = RenderUtil.inside(mx, my, n.x, n.y, n.w, n.h);
            if (over) ((WidgetAccess) n.b).sun$tooltip().refreshTooltipForNextRenderPass(RenderUtil.G, mx, my, true, false, n.b.getRectangle());
        }
    }

    // ------------------------------------------------------------------ input

    private static boolean overHub(int mx, int my) { return Math.abs(mx - cx) < hubW / 2f && Math.abs(my - cy) < hubH / 2f; }

    private static Node pointed(int mx, int my) {
        for (Node n : nodes) if (n.w > 0 && n.b.active && matches(n.b) && RenderUtil.inside(mx, my, n.x, n.y, n.w, n.h)) return n;
        return null;
    }

    /** A click with the left button; the real button under it does the rest. */
    public static void press(Screen s, MouseButtonEvent e) {
        if (s != screen || nodes.isEmpty() || System.currentTimeMillis() - since < 60) return;
        int mx = (int) e.x(), my = (int) e.y();
        if (searchClick(s, mx, my)) return;
        if (overHub(mx, my)) {
            remember(null);
            UiSound.click();
            s.onClose();
            return;
        }
        Node n = pointed(mx, my);
        if (n == null) {
            for (Node o : nodes) if (o.side != null && o.w > 0 && RenderUtil.inside(mx, my, o.side.x, o.side.y, o.side.w, o.side.h)) o.side.b.mouseClicked(e, false);
            return;
        }
        remember(n);
        if (n.b.mouseClicked(e, false) && n.b instanceof AbstractSliderButton) { held = n.b; info = e; down = true; }
        n.b.setFocused(false);
    }

    public static void letGo() { down = false; }

    /** A slider follows the mouse until the button is let go. */
    private static void drag(int mx, int my) {
        if (held == null) return;
        MouseButtonEvent at = new MouseButtonEvent(mx, my, info.buttonInfo());
        if (down) held.mouseDragged(at, 1, 0);
        else { held.mouseReleased(at); held = null; }
    }

    /** Keeps the picture of this menu for the way out, and where the next hub starts. */
    private static void remember(Node n) {
        ghosts.clear();
        for (Node o : nodes) if (o != n && o.w > 0) {
            Ghost g = new Ghost();
            g.label = o.b.getMessage().getString(); g.x = o.x; g.y = o.y; g.w = o.w; g.h = o.h; g.enabled = o.b.active;
            g.slider = slider(o.b);
            ghosts.add(g);
        }
        origin = n == null ? null : new float[]{n.x + n.w / 2f, n.y + n.h / 2f, n.w, n.h};
        pressedLabel = n == null ? "" : clean(n.b.getMessage().getString());
        pressedAt = System.currentTimeMillis();
    }

    public static boolean wheel(Screen s, double by) {
        if (s != screen || scrollMax <= 0) return false;
        scrollTo = Math.max(0, Math.min(scrollMax, scrollTo + (by < 0 ? 1 : -1)));
        return true;
    }

    // ------------------------------------------------------------------ search

    /** What you look for in the option menus; "All settings" looks in every one of them. */
    private static String query = "";
    private static boolean everywhere;
    private static float sx, sy, sw, sh, tx, tw;
    /** label, menu title, which menu: every option of every menu, read once. */
    private static List<Object[]> index;
    private static final List<Object[]> found = new ArrayList<Object[]>();
    private static final List<float[]> foundAt = new ArrayList<float[]>();
    private static final int[] LETTERS = {InputConstants.KEY_A, InputConstants.KEY_B, InputConstants.KEY_C, InputConstants.KEY_D, InputConstants.KEY_E, InputConstants.KEY_F, InputConstants.KEY_G, InputConstants.KEY_H, InputConstants.KEY_I, InputConstants.KEY_J, InputConstants.KEY_K, InputConstants.KEY_L, InputConstants.KEY_M, InputConstants.KEY_N, InputConstants.KEY_O, InputConstants.KEY_P, InputConstants.KEY_Q, InputConstants.KEY_R, InputConstants.KEY_S, InputConstants.KEY_T, InputConstants.KEY_U, InputConstants.KEY_V, InputConstants.KEY_W, InputConstants.KEY_X, InputConstants.KEY_Y, InputConstants.KEY_Z};
    private static final int[] DIGITS = {InputConstants.KEY_0, InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3, InputConstants.KEY_4, InputConstants.KEY_5, InputConstants.KEY_6, InputConstants.KEY_7, InputConstants.KEY_8, InputConstants.KEY_9};

    private static boolean searchable(Screen s) { return !(s instanceof PauseScreen); }
    private static boolean matches(AbstractWidget b) {
        return query.isEmpty() || !everywhere && clean(label(b)).toLowerCase().contains(query.toLowerCase());
    }

    /** Typing in an option menu goes to the search. False = the key was used. */
    public static boolean key(Screen s, int key) {
        if (!searchable(s)) return true;
        if (key == InputConstants.KEY_ESCAPE) { if (query.isEmpty()) return true; query = ""; return false; }
        if (key == InputConstants.KEY_BACKSPACE) { if (!query.isEmpty()) query = query.substring(0, query.length() - 1); return false; }
        if (query.length() >= 32) return true;
        if (key == InputConstants.KEY_SPACE) { if (!query.isEmpty()) query += " "; return false; }
        for (int i = 0; i < LETTERS.length; i++) if (key == LETTERS[i]) { query += (char) ('a' + i); scrollTo = 0; return false; }
        for (int i = 0; i < DIGITS.length; i++) if (key == DIGITS[i]) { query += (char) ('0' + i); return false; }
        return true;
    }

    private static void searchBar(Screen s, int mx, int my) {
        sh = 18;
        tw = width("All settings", 7, Text.SEMIBOLD) + 22;
        sw = Math.min(220, s.width - tw - 40);
        sx = (s.width - sw - tw - 6) / 2f; sy = 6; tx = sx + sw + 6;
        glass(sx, sy, sw, sh, sh / 2f, RenderUtil.inside(mx, my, sx, sy, sw, sh) ? 0.5f : 0, 1);
        Icons.search(sx + 11, sy + sh / 2f, Theme.INK_SOFT);
        float ty = sy + (sh - height(7.5f)) / 2f;
        String place = "Search " + (everywhere ? "all settings" : title);
        float qw = query.isEmpty() ? 0 : width(query, 7.5f, Text.MEDIUM);
        if (query.isEmpty()) text(Text.trim(place, sw - 30, 7.5f, Text.REGULAR), sx + 22, ty, 7.5f, Text.REGULAR, 0, 0x99FFFFFF);
        else text(query, sx + 22, ty, 7.5f, Text.MEDIUM, 0, 0xFFFFFFFF);
        if ((System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(sx + 23 + qw, sy + 4, 0.8f, sh - 8, 0xFFFFFFFF);
        boolean over = RenderUtil.inside(mx, my, tx, sy, tw, sh);
        RenderUtil.roundedRect(tx, sy, tw, sh, sh / 2f, everywhere ? Theme.ACCENT : over ? 0x40FFFFFF : 0x26FFFFFF);
        text("All settings", tx + tw / 2f, ty, 7, Text.SEMIBOLD, 0.5f, 0xFFFFFFFF);
        if (!everywhere || query.isEmpty()) return;

        // every menu's options that match, under the bar
        if (index == null) index = readAll(s);
        found.clear(); foundAt.clear();
        String q = query.toLowerCase();
        for (Object[] o : index) if (((String) o[0]).toLowerCase().contains(q) || ((String) o[1]).toLowerCase().contains(q)) found.add(o);
        float ly = sy + sh + 6, lw = sw + tw + 6, rh = 18;
        int shown = Math.min(found.size(), Math.max(1, (int) ((s.height - ly - 10) / rh)));
        glass(sx, ly, lw, Math.max(1, shown) * rh + 6, 8, 0, 1);
        if (found.isEmpty()) { text("Nothing called \"" + query + "\"", sx + lw / 2f, ly + (rh + 6 - height(7.5f)) / 2f, 7.5f, Text.REGULAR, 0.5f, 0xCCFFFFFF); return; }
        for (int i = 0; i < shown; i++) {
            Object[] o = found.get(i);
            float ry = ly + 3 + i * rh;
            if (RenderUtil.inside(mx, my, sx, ry, lw, rh)) RenderUtil.roundedRect(sx + 3, ry, lw - 6, rh, 6, 0x30FFFFFF);
            text(Text.trim((String) o[0], lw * 0.62f, 7.5f, Text.SEMIBOLD), sx + 12, ry + (rh - height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, 0, 0xFFFFFFFF);
            text((String) o[1], sx + lw - 12, ry + (rh - height(7)) / 2f, 7, Text.REGULAR, 1, 0xAAFFFFFF);
            foundAt.add(new float[]{sx, ry, lw, rh});
        }
    }

    /** Clicks on the bar, the toggle or a result. True = used. */
    private static boolean searchClick(Screen s, int mx, int my) {
        if (!searchable(s)) return false;
        if (RenderUtil.inside(mx, my, tx, sy, tw, sh)) { everywhere = !everywhere; UiSound.click(); return true; }
        if (RenderUtil.inside(mx, my, sx, sy, sw, sh)) return true;
        if (!everywhere || query.isEmpty()) return false;
        for (int i = 0; i < foundAt.size(); i++) {
            float[] a = foundAt.get(i);
            if (!RenderUtil.inside(mx, my, a[0], a[1], a[2], a[3])) continue;
            Object[] o = found.get(i);
            Screen next = open((Class<?>) o[2], s);
            if (next == null) return true;
            query = clean((String) o[0]).replaceAll(":.*$", "").toLowerCase().trim();
            everywhere = false;
            UiSound.click();
            Minecraft.getInstance().setScreen(next);
            return true;
        }
        return foundAt.isEmpty() ? false : RenderUtil.inside(mx, my, sx, foundAt.get(0)[1], foundAt.get(0)[2], foundAt.size() * foundAt.get(0)[3]);
    }

    private static final Class<?>[] MENUS = {VideoSettingsScreen.class, SoundOptionsScreen.class, ControlsScreen.class, MouseSettingsScreen.class,
            ChatOptionsScreen.class, SkinCustomizationScreen.class, AccessibilityOptionsScreen.class, OptionsScreen.class};

    private static Screen open(Class<?> c, Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        try {
            for (java.lang.reflect.Constructor<?> k : c.getConstructors()) {
                Class<?>[] t = k.getParameterTypes();
                Object[] a = new Object[t.length];
                for (int i = 0; i < t.length; i++)
                    a[i] = t[i] == Screen.class ? parent : t[i] == Minecraft.class ? mc : t[i] == net.minecraft.client.Options.class ? mc.options : t[i] == boolean.class ? (Object) (mc.level != null) : null;
                if (java.util.Arrays.asList(a).contains(null)) continue;
                return (Screen) k.newInstance(a);
            }
        } catch (Throwable e) { com.sunclient.SunClient.LOG.warn("Couldn't open {} for the search: {}", c.getSimpleName(), e.toString()); }
        return null;
    }

    /** Builds every option menu once, out of sight, and notes its buttons. */
    private static List<Object[]> readAll(Screen at) {
        List<Object[]> all = new ArrayList<Object[]>();
        for (Class<?> c : MENUS) {
            Screen m = open(c, at);
            if (m == null) continue;
            try {
                m.init(net.minecraft.client.Minecraft.getInstance(), at.width, at.height);
                String t = clean(m.getTitle().getString());
                for (AbstractWidget b : buttons(m, new ArrayList<AbstractWidget>())) {
                    String l = clean(label(b));
                    if (!l.isEmpty() && !l.equals(net.minecraft.network.chat.CommonComponents.GUI_DONE.getString())) all.add(new Object[]{l, t, c});
                }
                m.removed();
            } catch (Throwable e) { com.sunclient.SunClient.LOG.warn("Couldn't read {} for the search: {}", c.getSimpleName(), e.toString()); }
        }
        return all;
    }

    // ------------------------------------------------------------------ tests

    /** Centre of the button with this label (or the hub for "hub"), for the hidden test; null = not there. */
    public static int[] find(String label) {
        if ("hub".equals(label)) return new int[]{Math.round(cx), Math.round(cy)};
        if ("all settings".equals(label)) return new int[]{Math.round(tx + tw / 2f), Math.round(sy + sh / 2f)};
        if ("result".equals(label)) return foundAt.isEmpty() ? null : new int[]{Math.round(foundAt.get(0)[0] + 20), Math.round(foundAt.get(0)[1] + foundAt.get(0)[3] / 2f)};
        for (Node n : nodes) if (n.w > 0 && clean(n.b.getMessage().getString()).toLowerCase().startsWith(label.toLowerCase())) return new int[]{Math.round(n.x + n.w / 2f), Math.round(n.y + n.h / 2f)};
        return null;
    }

    /** Test: types this into the search. */
    public static void type(String text) { query = text; }

    public static String describe() {
        StringBuilder b = new StringBuilder(title + " | ");
        for (Node n : nodes) b.append(clean(n.b.getMessage().getString())).append(n.w <= 0 ? "(out)" : "").append(left.contains(n) ? " L" : right.contains(n) ? " R" : top.contains(n) ? " T" : " B").append("; ");
        return b.toString();
    }
}
