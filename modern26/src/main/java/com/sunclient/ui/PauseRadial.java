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
 * The Esc menu as a ring. It is the vanilla pause menu underneath (every button, Forge's and other mods' included,
 * keeps its own action), only drawn round: each button sits in the direction it has in the vanilla layout, seen from
 * the middle of that layout, so Back to Game stays on top, Quit at the bottom, Options just above Quit, Statistics
 * up on the right. Point toward a button (or hover it) and click; the middle (or Esc) goes back to the game.
 */
public class PauseRadial extends PauseScreen {
    private static final class Node {
        AbstractButton b;
        float angle, hover, x, y, w, h;
    }

    private final List<Node> nodes = new ArrayList<Node>();
    private int builtFor = -1;
    private final long openedAt = System.currentTimeMillis();
    private long last;
    private float cx, cy, R, hub;
    private Node pick;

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

    /** Angles from the vanilla positions, then pushed apart so no two buttons overlap on the ring. */
    private void build() {
        List<AbstractButton> buttonList = buttons();
        int visible = 0;
        for (AbstractButton b : buttonList) if (b.visible) visible++;
        if (builtFor == visible * 1000 + buttonList.size() && !nodes.isEmpty()) return;
        builtFor = visible * 1000 + buttonList.size();
        nodes.clear();
        float minX = 1e9f, minY = 1e9f, maxX = -1e9f, maxY = -1e9f;
        for (AbstractButton b : buttonList) {
            if (!b.visible) continue;
            minX = Math.min(minX, b.getX()); maxX = Math.max(maxX, b.getX() + b.getWidth());
            minY = Math.min(minY, b.getY()); maxY = Math.max(maxY, b.getY() + b.getHeight());
        }
        float mx = (minX + maxX) / 2f, my = (minY + maxY) / 2f;
        for (AbstractButton b : buttonList) {
            if (!b.visible) continue;
            Node n = new Node();
            n.b = b;
            float dx = b.getX() + b.getWidth() / 2f - mx, dy = b.getY() + b.getHeight() / 2f - my;
            n.angle = Math.abs(dx) < 1 && Math.abs(dy) < 1 ? -90 : (float) Math.toDegrees(Math.atan2(dy, dx * 0.9f));
            nodes.add(n);
        }
        Collections.sort(nodes, new Comparator<Node>() { public int compare(Node a, Node b) { return Float.compare(a.angle, b.angle); } });
        int n = nodes.size();
        if (n < 2) return;
        float gap = Math.min(46, 360f / n * 0.86f);
        for (int pass = 0; pass < 60; pass++) {
            boolean moved = false;
            for (int i = 0; i < n; i++) {
                Node a = nodes.get(i), b = nodes.get((i + 1) % n);
                float d = b.angle - a.angle + (i == n - 1 ? 360 : 0);
                if (d < gap) {
                    float push = (gap - d) / 2f;
                    a.angle -= push; b.angle += push;
                    moved = true;
                }
            }
            if (!moved) break;
        }
    }

    private float open() {
        float t = Math.min(1f, (System.currentTimeMillis() - openedAt) / 220f), u = 1 - t;
        return 1 - u * u * u;
    }

    private static float q(float v) { return Math.round(v * 2f) / 2f; }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float pt) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float pt) {
        RenderUtil.G = g;
        Theme.pollAuto();
        build();
        long now = System.nanoTime();
        float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        float e = open();
        cx = width / 2f;
        cy = height / 2f;
        float S = Math.min(height, width * 0.7f);
        R = S * 0.34f * (0.8f + 0.2f * e);
        hub = S * 0.11f;
        float ls = q(Math.max(6, S * 0.028f));

        pick = pointed(mouseX, mouseY, ls);

        RenderUtil.rect(0, 0, width, height, Theme.alpha(0x0A0612, Math.round(0x90 * e)));
        Shape.glow(cx, cy, S * 0.4f, S * 0.5f, Theme.alpha(0x0A0612, Math.round(0x40 * e)));
        Glass.capture();
        Shape.outline(cx - R, cy - R, R * 2, R * 2, R, 0.6f, Theme.alpha(Look.hi(), Math.round(0x38 * e)));
        if (pick != null) {
            RenderUtil.ringSegment(cx, cy, R - 0.9f, R + 0.9f, pick.angle - 12, pick.angle + 12,
                    Theme.alpha(Look.lo(), Math.round(0xB0 * e)), Theme.alpha(Look.lo(), Math.round(0xB0 * e)));
        }

        // the middle: back to the game
        boolean overHub = dist(mouseX, mouseY) < hub;
        float hs = hub * (overHub ? 1.06f : 1f) * (0.6f + 0.4f * e);
        Shape.glow(cx, cy, hs * 1.05f, hs * 1.2f, Theme.alpha(Look.lo(), Math.round((overHub ? 0x90 : 0x50) * e)));
        Shape.circle(cx, cy, hs, Theme.alpha(RenderUtil.lerpColor(Look.hi(), 0xFFFFFFFF, 0.4f), Math.round(255 * e)), Theme.alpha(Look.lo(), Math.round(255 * e)), 0, 0);
        Text.centered("Paused", cx, cy - ls * 0.9f, ls * 1.15f, Text.DISPLAY, Theme.alpha(Look.ink(), Math.round(255 * e)));
        Text.centered(overHub ? "Back to game" : "Esc to resume", cx, cy + ls * 0.55f, q(ls * 0.75f), Text.SEMIBOLD, Theme.alpha(Look.ink(), Math.round(0xB0 * e)));

        for (Node n : nodes) {
            n.hover += ((n == pick ? 1 : 0) - n.hover) * Math.min(1, dt * 14);
            boolean on = n.b.active;
            String label = n.b.getMessage().getString();
            n.h = ls * 2.6f;
            n.w = Math.max(n.h * 2.6f, Text.width(label, ls, Text.SEMIBOLD) + n.h * 1.1f);
            float px = cx + (float) Math.cos(Math.toRadians(n.angle)) * R, py = cy + (float) Math.sin(Math.toRadians(n.angle)) * R;
            float grow = 1 + 0.08f * n.hover, w = n.w * grow, h = n.h * grow;
            n.x = px - w / 2f; n.y = py - h / 2f;
            float rad = h / 2f;
            Shape.shadow(n.x, n.y + h * 0.15f, w, h, rad, h * 0.5f, Theme.alpha(0x000000, Math.round(0x60 * e)));
            if (n.hover > 0.02f) Shape.glow(px, py, w * 0.45f, h, Theme.alpha(Look.lo(), Math.round(0x80 * n.hover * e)));
            if (!Glass.draw(n.x, n.y, w, h, rad, Theme.alpha(0x181222, 0x90)))
                Shape.box(n.x, n.y, w, h, rad, Theme.alpha(0x221A30, Math.round(0xD8 * e)), Theme.alpha(0x140E1E, Math.round(0xD8 * e)), 0, 0);
            if (n.hover > 0.02f)
                Shape.box(n.x, n.y, w, h, rad, Theme.alpha(Look.hi(), Math.round(255 * n.hover * e)), Theme.alpha(Look.lo(), Math.round(255 * n.hover * e)), 0, 0);
            Shape.outline(n.x, n.y, w, h, rad, 0.6f, Theme.alpha(RenderUtil.lerpColor(0xFFFFFFFF, Look.soft(), n.hover), Math.round((0x30 + 0x90 * n.hover) * e)));
            int col = on ? RenderUtil.lerpColor(0xFFFFF3EA, Look.ink(), n.hover) : 0xFF8A7F8C;
            Text.centered(label, px, py - Text.height(ls) / 2f, ls, Text.SEMIBOLD, Theme.alpha(col, Math.round(255 * e)));
            n.w = w; n.h = h;
        }
    }

    private float dist(int mx, int my) { float dx = mx - cx, dy = my - cy; return (float) Math.sqrt(dx * dx + dy * dy); }

    /** The button under the mouse, else the one in the mouse's direction from the middle. */
    private Node pointed(int mx, int my, float ls) {
        for (Node n : nodes) if (n.b.active && mx >= n.x && mx <= n.x + n.w && my >= n.y && my <= n.y + n.h) return n;
        if (dist(mx, my) < hub * 1.1f) return null;
        double ang = Math.toDegrees(Math.atan2(my - cy, mx - cx));
        Node best = null;
        double bestD = 999;
        for (Node n : nodes) {
            if (!n.b.active) continue;
            double d = Math.abs(((ang - n.angle) % 360 + 540) % 360 - 180);
            if (d < bestD) { bestD = d; best = n; }
        }
        return bestD < 40 ? best : null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        int mouseX = (int) e.x(), mouseY = (int) e.y();
        if (e.button() != 0) return true;
        if (dist(mouseX, mouseY) < hub) {
            UiSound.click();
            onClose();
            return true;
        }
        Node n = pointed(mouseX, mouseY, 8);
        if (n == null) return true;
        List<AbstractButton> buttonList = buttons();
        // let the vanilla click path run (sound, Forge events, the button's own action) on just this button
        int[][] saved = new int[buttonList.size()][];
        for (int i = 0; i < buttonList.size(); i++) {
            AbstractButton b = buttonList.get(i);
            saved[i] = new int[]{b.getX(), b.getY()};
            if (b == n.b) { b.setX(mouseX - 1); b.setY(mouseY - 1); }
            else { b.setX(-10000); b.setY(-10000); }
        }
        try {
            return super.mouseClicked(new MouseButtonEvent(mouseX, mouseY, e.buttonInfo()), doubleClick);
        } finally {
            for (int i = 0; i < saved.length && i < buttonList.size(); i++) {
                buttonList.get(i).setX(saved[i][0]);
                buttonList.get(i).setY(saved[i][1]);
            }
        }
    }
}
