package com.vortexclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.util.function.Consumer;

/**
 * The Sunrise | Sunset switch, bottom right on every page: a rounded pill split in two halves (sun icon +
 * "Sunrise", moon icon + "Sunset"); a knob slides under the active half with a little spring.
 */
final class ThemePill extends JComponent {
    static final int W = 196, H = 42;
    private final Anim.Value knob, hoverAnim;
    private final Consumer<String> onPick;
    private int hoverHalf = -1;
    /** 0..1 opacity (focus mode fades the switch away). */
    java.util.function.Supplier<Float> fade = () -> 1f;

    ThemePill(Consumer<String> onPick) {
        this.onPick = onPick;
        knob = new Anim.Value("Sunset".equals(Ui.theme) ? 1 : 0, this);
        hoverAnim = new Anim.Value(0, this);
        setOpaque(false);
        setSize(W, H);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setToolTipText("Sunrise (light) or Sunset (dark)");
        MouseAdapter m = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) { hoverHalf = e.getX() < getWidth() / 2 ? 0 : 1; hoverAnim.to(1, 160); }
            @Override public void mouseExited(MouseEvent e) { hoverHalf = -1; hoverAnim.to(0, 220); }
            @Override public void mouseReleased(MouseEvent e) {
                if (!contains(e.getPoint())) return;
                String t = e.getX() < getWidth() / 2 ? "Sunrise" : "Sunset";
                ThemePill.this.onPick.accept(t);
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
    }

    /** Slide the knob to the current theme. */
    void sync() { knob.to("Sunset".equals(Ui.theme) ? 1 : 0, 420, true); }

    @Override protected void paintComponent(Graphics g) {
        Graphics2D g2 = Ui.smooth(g);
        float op = Anim.clamp(fade.get());
        if (op < 0.01f) { g2.dispose(); return; }
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, op));
        int w = getWidth(), h = getHeight();
        float k = knob.get(), hv = hoverAnim.get();
        // pill: dark glass in both themes (it is the switch, it should stand out)
        g2.setColor(new Color(0, 0, 0, 40));
        g2.fill(Ui.rr(0, 2, w, h - 2, (h - 2) / 2f));
        g2.setColor(Ui.mix(new Color(0x1E2230), new Color(0x2A2F40), hv * 0.6f));
        g2.fill(Ui.rr(0, 0, w, h - 2, (h - 2) / 2f));
        g2.setColor(new Color(255, 255, 255, 22));
        g2.draw(Ui.rr(0.5, 0.5, w - 1, h - 3, (h - 3) / 2f));
        // knob
        float pad = 4, kw = w / 2f - pad, kx = pad + k * (w / 2f - pad), kh = h - 2 - pad * 2;
        Color a = Ui.mix(new Color(0xFFD27A), new Color(0xFF8E6B), k), b = Ui.mix(new Color(0xFFB347), new Color(0x8A6BFF), k);
        g2.setPaint(new GradientPaint(kx, 0, a, kx + kw, kh, b));
        g2.fill(Ui.rr(kx, pad, kw, kh, kh / 2f));
        // halves
        for (int i = 0; i < 2; i++) {
            float cx = i == 0 ? w / 4f : w * 3 / 4f, cy = (h - 2) / 2f;
            float on = i == 0 ? 1 - k : k;
            Color fg = Ui.mix(new Color(0xC9CBD6), new Color(0x1A1206), on);
            if (hoverHalf == i && on < 0.5f) fg = Ui.mix(fg, Color.WHITE, 0.5f * hv);
            g2.setFont(Ui.font(Ui.SEMIBOLD, 12.5f));
            FontMetrics fm = g2.getFontMetrics();
            String label = i == 0 ? "Sunrise" : "Sunset";
            float tw = fm.stringWidth(label), iw = 14, gap = 6, x0 = cx - (iw + gap + tw) / 2f;
            if (i == 0) sun(g2, x0 + iw / 2f, cy, fg); else moon(g2, x0 + iw / 2f, cy, fg);
            g2.setColor(fg);
            Ui.textMid(g2, label, x0 + iw + gap, cy);
        }
        g2.dispose();
    }

    static void sun(Graphics2D g2, float cx, float cy, Color c) {
        g2.setColor(c);
        g2.fill(new Ellipse2D.Float(cx - 3.6f, cy - 3.6f, 7.2f, 7.2f));
        g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4;
            g2.draw(new Line2D.Double(cx + Math.cos(a) * 5.4, cy + Math.sin(a) * 5.4, cx + Math.cos(a) * 7.2, cy + Math.sin(a) * 7.2));
        }
    }

    static void moon(Graphics2D g2, float cx, float cy, Color c) {
        Area a = new Area(new Ellipse2D.Float(cx - 6, cy - 6, 12, 12));
        a.subtract(new Area(new Ellipse2D.Float(cx - 2.2f, cy - 8.2f, 12, 12)));
        g2.setColor(c);
        g2.fill(a);
    }
}
