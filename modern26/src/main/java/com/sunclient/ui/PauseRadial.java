package com.sunclient.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * The Esc menu, laid out from the owner's sketch: Solar Mods and Options on top, the "Paused" hub in the middle
 * (click it or press Esc to go back), the other buttons in a column on each side and Quit as a wide bar at the
 * bottom. It is the vanilla pause menu underneath, so every button (other mods' included) keeps its own action;
 * a clicked button glides to the middle first.
 */
public class PauseRadial extends PauseScreen {
    private static final class Node {
        AbstractButton b;
        String label;
        float vx, vy, hover, x, y, w, h, tx, ty, tw;
    }

    private final List<Node> nodes = new ArrayList<Node>();
    private final List<Node> left = new ArrayList<Node>(), right = new ArrayList<Node>(), top = new ArrayList<Node>();
    private Node back, quit;
    private int builtFor = -1;
    private final long openedAt = System.currentTimeMillis();
    private long last;
    private float cx, cy, hubW, hubH;
    private Node pick;
    /** The clicked button glides to the middle before its action runs. */
    private Node fly;
    private long flyAt;
    private static final float FLY_MS = 260f;

    /**
     * Layout (the owner's sketch): Solar Mods and Options on top, a gap, then the hub (Back to Game) with the other
     * buttons in a column on each side, and Quit as a wide bar along the bottom. Sides follow the vanilla positions.
     */
    private void build() {
        List<AbstractButton> buttonList = buttons();
        int visible = 0;
        for (AbstractButton b : buttonList) if (b.isVisible()) visible++;
        if (builtFor == visible * 1000 + buttonList.size() && !nodes.isEmpty()) return;
        builtFor = visible * 1000 + buttonList.size();
        nodes.clear(); left.clear(); right.clear(); top.clear();
        back = quit = null;
        float minX = 1e9f, maxX = -1e9f;
        for (AbstractButton b : buttonList) {
            if (!b.isVisible()) continue;
            Node n = new Node();
            n.b = b;
            n.label = b.getMessage().getString();
            n.vx = b.getX() + b.getWidth() / 2f; n.vy = b.getY();
            minX = Math.min(minX, b.getX()); maxX = Math.max(maxX, b.getX() + b.getWidth());
            nodes.add(n);
        }
        if (nodes.isEmpty()) return;
        Node topmost = nodes.get(0), lowest = nodes.get(0);
        for (Node n : nodes) { if (n.vy < topmost.vy) topmost = n; if (n.vy > lowest.vy) lowest = n; }
        back = topmost; quit = lowest == topmost ? null : lowest;
        float mid = (minX + maxX) / 2f;
        List<Node> rest = new ArrayList<Node>();
        for (Node n : nodes) {
            if (n == back || n == quit) continue;
            String l = n.label.toLowerCase();
            if (top.size() < 2 && (l.contains("solar mods") || l.startsWith("options"))) top.add(n);
            else rest.add(n);
        }
        Collections.sort(top, new Comparator<Node>() { public int compare(Node a, Node b) { return a.label.toLowerCase().contains("solar") ? -1 : b.label.toLowerCase().contains("solar") ? 1 : 0; } });
        Collections.sort(rest, new Comparator<Node>() { public int compare(Node a, Node b) { return a.vy != b.vy ? Float.compare(a.vy, b.vy) : Float.compare(a.vx, b.vx); } });
        // each button stays on the side it has in vanilla; full-width ones go to the shorter column
        for (Node n : rest) {
            boolean l = n.vx < mid - 4 || (Math.abs(n.vx - mid) <= 4 && left.size() <= right.size());
            (l ? left : right).add(n);
        }
    }

    private float open() {
        float t = Math.min(1f, (System.currentTimeMillis() - openedAt) / 220f), u = 1 - t;
        return 1 - u * u * u;
    }

    private static float q(float v) { return Math.round(v * 2f) / 2f; }

    private static float ease(float t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }

    /** Target spots for every button (smaller than before: about 60% of the screen height at most). */
    private float place(float e) {
        float S = Math.min(height, width * 0.62f);
        float ls = q(Math.max(6, S * 0.024f));
        float bh = ls * 2.4f, bw = ls * 10.5f, gap = ls * 0.7f;
        hubW = ls * 8.4f; hubH = ls * 6.4f;                   // a soft rounded square, not a circle
        int rows = Math.max(Math.max(left.size(), right.size()), 1);
        float colH = rows * bh + (rows - 1) * gap;
        float colX = Math.max(hubW / 2f + gap * 2.2f + bw / 2f, bw * 1.5f + gap * 3f)  /* clear of the top row */;
        float slide = (1 - e) * ls * 2;
        for (int i = 0; i < left.size(); i++) set(left.get(i), cx - colX - slide, cy - colH / 2f + i * (bh + gap) + bh / 2f, bw);
        for (int i = 0; i < right.size(); i++) set(right.get(i), cx + colX + slide, cy - colH / 2f + i * (bh + gap) + bh / 2f, bw);
        float topY = cy - hubH / 2f - gap * 2.2f - bh / 2f - slide;
        for (int i = 0; i < top.size(); i++)
            set(top.get(i), top.size() == 1 ? cx : cx + (i == 0 ? -1 : 1) * (bw / 2f + gap * 1.5f), topY, bw);
        if (quit != null) set(quit, cx, cy + Math.max(colH, hubH) / 2f + gap * 2.4f + bh / 2f + slide, colX * 2 + bw);
        for (Node n : nodes) n.h = bh;
        return ls;
    }

    private static void set(Node n, float x, float y, float w) { n.tx = x; n.ty = y; n.tw = w; }

    private void drawButton(Node n, float px, float py, float w, float h, float ls, float e, float hover) {
        float rad = h * 0.42f;
        float x = px - w / 2f, y = py - h / 2f;
        Shape.shadow(x, y + h * 0.15f, w, h, rad, h * 0.5f, Theme.alpha(0x000000, Math.round(0x60 * e)));
        if (hover > 0.02f) Shape.glow(px, py, w * 0.45f, h, Theme.alpha(Look.lo(), Math.round(0x80 * hover * e)));
        if (!Glass.draw(x, y, w, h, rad, Theme.alpha(0x181222, 0x90)))
            Shape.box(x, y, w, h, rad, Theme.alpha(0x221A30, Math.round(0xD8 * e)), Theme.alpha(0x140E1E, Math.round(0xD8 * e)), 0, 0);
        if (hover > 0.02f)
            Shape.box(x, y, w, h, rad, Theme.alpha(Look.hi(), Math.round(255 * hover * e)), Theme.alpha(Look.lo(), Math.round(255 * hover * e)), 0, 0);
        Shape.outline(x, y, w, h, rad, 0.6f, Theme.alpha(RenderUtil.lerpColor(0xFFFFFFFF, Look.soft(), hover), Math.round((0x30 + 0x90 * hover) * e)));
        int col = n.b.active ? RenderUtil.lerpColor(0xFFFFF3EA, Look.ink(), hover) : 0xFF8A7F8C;
        String label = n.label;
        float fs = ls * Math.min(1f, (w - h * 0.8f) / Math.max(1, Text.width(label, ls, Text.SEMIBOLD)));
        Text.centered(label, px, py - Text.height(fs) / 2f, fs, Text.SEMIBOLD, Theme.alpha(col, Math.round(255 * e)));
    }

    /** A faint link from the hub to a top button, as in the sketch. */
    private void link(Node n, float e) {
        float x0 = cx, y0 = cy - hubH / 2f, x1 = n.tx, y1 = n.ty + n.h / 2f;
        int steps = 14;
        for (int i = 1; i < steps; i++) {
            float t = i / (float) steps;
            RenderUtil.rect(x0 + (x1 - x0) * t - 0.5f, y0 + (y1 - y0) * t - 0.5f, 1, 1, Theme.alpha(Look.hi(), Math.round(0x70 * e)));
        }
    }

    private void drawAll(int mouseX, int mouseY) {
        build();
        long now = System.nanoTime();
        float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        float e = open();
        cx = width / 2f;
        cy = height / 2f;
        float ls = place(e);
        float ft = fly == null ? 0 : ease((System.currentTimeMillis() - flyAt) / FLY_MS);
        float others = 1 - ft;

        pick = fly != null ? null : pointed(mouseX, mouseY);

        RenderUtil.rect(0, 0, width, height, Theme.alpha(0x0A0612, Math.round(0x90 * e)));
        Shape.glow(cx, cy, height * 0.4f, height * 0.5f, Theme.alpha(0x0A0612, Math.round(0x40 * e)));
        Glass.capture();
        for (Node n : top) link(n, e * others);

        // the hub: back to the game
        boolean overHub = fly == null && overHub(mouseX, mouseY);
        float grow = (overHub ? 1.05f : 1f) * (0.7f + 0.3f * e);
        float hw = hubW * grow, hh = hubH * grow, ea = e * (back == fly || fly == null ? 1 : others);
        Shape.glow(cx, cy, hw * 0.6f, hh * 0.9f, Theme.alpha(Look.lo(), Math.round((overHub ? 0x90 : 0x50) * ea)));
        Shape.box(cx - hw / 2f, cy - hh / 2f, hw, hh, hh * 0.38f, Theme.alpha(RenderUtil.lerpColor(Look.hi(), 0xFFFFFFFF, 0.4f), Math.round(255 * ea)), Theme.alpha(Look.lo(), Math.round(255 * ea)), 0, 0);
        Text.centered("Paused", cx, cy - ls * 0.95f, ls * 1.15f, Text.DISPLAY, Theme.alpha(Look.ink(), Math.round(255 * ea)));
        Text.centered(overHub ? "Back to game" : "Esc to resume", cx, cy + ls * 0.55f, q(ls * 0.75f), Text.SEMIBOLD, Theme.alpha(Look.ink(), Math.round(0xB0 * ea)));

        for (Node n : nodes) {
            if (n == back || n == fly) continue;
            n.hover += ((n == pick ? 1 : 0) - n.hover) * Math.min(1, dt * 14);
            float g = 1 + 0.06f * n.hover, w = n.tw * g, h = n.h * g;
            n.x = n.tx - w / 2f; n.y = n.ty - h / 2f; n.w = w;
            if (others > 0.01f) drawButton(n, n.tx, n.ty, w, h, ls, e * others, n.hover);
        }
        if (fly != null && fly != back) {           // the clicked one glides into the middle and grows a little
            float px = fly.tx + (cx - fly.tx) * ft, py = fly.ty + (cy - fly.ty) * ft;
            float g = 1.06f + 0.24f * ft;
            drawButton(fly, px, py, fly.tw * g, fly.h * g, ls * (1 + 0.15f * ft), e, 1);
        }
        if (fly != null && System.currentTimeMillis() - flyAt >= FLY_MS + 40) {
            pending = fly;                              // runs in tick(): Save and Quit mid-frame unloaded the world under the renderer
            fly = null;
        }
    }

    private Node pending;

    @Override
    public void tick() {
        super.tick();
        if (pending != null) { Node n = pending; pending = null; run(n); }
    }

    private boolean overHub(int mx, int my) { return Math.abs(mx - cx) < hubW / 2f && Math.abs(my - cy) < hubH / 2f; }

    private Node pointed(int mx, int my) {
        for (Node n : nodes) if (n != back && n.b.active && mx >= n.x && mx <= n.x + n.w && my >= n.y && my <= n.y + n.h) return n;
        return null;
    }

    private MouseButtonEvent lastEvent;

    public PauseRadial() { super(true); }

    @Override
    protected void init() {
        super.init();
        builtFor = -1;
    }

    /** The pause menu's buttons (Fabric API keeps other mods' and ours in the same list). */
    private List<AbstractButton> buttons() {
        List<AbstractButton> l = new ArrayList<AbstractButton>();
        for (AbstractWidget w : net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(this))
            if (w instanceof AbstractButton b && !b.getMessage().getString().isEmpty()) l.add(b);
        return l;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY(); float pt = g.deltaTracker().getGameTimeDeltaPartialTick(true);}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(), mouseY = g.mouseY(); float pt = g.deltaTracker().getGameTimeDeltaPartialTick(true);
        RenderUtil.G = g;
        Theme.pollAuto();
        drawAll(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        int mouseX = (int) e.x(), mouseY = (int) e.y();
        if (Mouse.button(e.button()) != 0 || fly != null) return true;
        if (overHub(mouseX, mouseY)) {
            UiSound.click();
            onClose();
            return true;
        }
        Node n = pointed(mouseX, mouseY);
        if (n == null) return true;
        UiSound.click();
        lastEvent = e;
        fly = n;
        flyAt = System.currentTimeMillis();
        return true;
    }

    /** Runs the vanilla click path (the button's own action) on just this button. */
    private void run(Node n) {
        if (lastEvent == null) return;
        List<AbstractButton> buttonList = buttons();
        int mx = (int) n.tx, my = (int) n.ty;
        int[][] saved = new int[buttonList.size()][];
        for (int i = 0; i < buttonList.size(); i++) {
            AbstractButton b = buttonList.get(i);
            saved[i] = new int[]{b.getX(), b.getY()};
            if (b == n.b) { b.setX(mx - 1); b.setY(my - 1); }
            else { b.setX(-10000); b.setY(-10000); }
        }
        try {
            super.mouseClicked(new MouseButtonEvent(mx, my, lastEvent.buttonInfo()), false);
        } finally {
            for (int i = 0; i < saved.length && i < buttonList.size(); i++) {
                buttonList.get(i).setX(saved[i][0]);
                buttonList.get(i).setY(saved[i][1]);
            }
        }
    }
}
