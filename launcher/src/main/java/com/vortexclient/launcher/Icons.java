package com.vortexclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.*;

/** Line icons drawn on a 24-unit grid (Lucide-style), so they are sharp at any scale. */
final class Icons {
    private Icons() {}

    interface Drawing { void draw(Graphics2D g); }

    static final class Glyph implements Icon {
        final Drawing drawing;
        final int size;
        final Color color;
        final boolean filled;

        Glyph(Drawing drawing, int size, Color color, boolean filled) {
            this.drawing = drawing;
            this.size = size;
            this.color = color;
            this.filled = filled;
        }

        Glyph tint(Color c) { return new Glyph(drawing, size, c, filled); }
        Glyph size(int s) { return new Glyph(drawing, s, color, filled); }

        public int getIconWidth() { return size; }
        public int getIconHeight() { return size; }

        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = Ui.smooth(g);
            g2.translate(x, y);
            g2.scale(size / 24.0, size / 24.0);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(size <= 14 ? 2.1f : 1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            drawing.draw(g2);
            g2.dispose();
        }
    }

    private static Glyph glyph(Drawing d) { return new Glyph(d, 16, Ui.MUTED, false); }

    private static void line(Graphics2D g, double x1, double y1, double x2, double y2) { g.draw(new Line2D.Double(x1, y1, x2, y2)); }

    private static void poly(Graphics2D g, boolean close, double... p) {
        Path2D path = new Path2D.Double();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        if (close) path.closePath();
        g.draw(path);
    }

    private static void circle(Graphics2D g, double cx, double cy, double r) { g.draw(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2)); }

    static final Glyph HOME = glyph(g -> {
        poly(g, false, 3, 10.5, 12, 3, 21, 10.5);
        poly(g, false, 5, 9, 5, 20, 10, 20, 10, 14, 14, 14, 14, 20, 19, 20, 19, 9);
    });
    static final Glyph SEARCH = glyph(g -> { circle(g, 11, 11, 7); line(g, 16.2, 16.2, 21, 21); });
    static final Glyph COMPASS = glyph(g -> {
        circle(g, 12, 12, 9);
        poly(g, true, 15.8, 8.2, 13.6, 13.6, 8.2, 15.8, 10.4, 10.4);
    });
    static final Glyph LAYERS = glyph(g -> {
        poly(g, true, 12, 3, 21, 8, 12, 13, 3, 8);
        poly(g, false, 3, 12.5, 12, 17.5, 21, 12.5);
        poly(g, false, 3, 16.8, 12, 21.8, 21, 16.8);
    });
    static final Glyph SLIDERS = glyph(g -> {
        line(g, 4, 6, 12, 6); line(g, 18, 6, 20, 6); circle(g, 15, 6, 2.6);
        line(g, 4, 12, 6, 12); line(g, 12, 12, 20, 12); circle(g, 9, 12, 2.6);
        line(g, 4, 18, 14, 18); line(g, 20, 18, 20, 18); circle(g, 17, 18, 2.6);
    });
    static final Glyph TERMINAL = glyph(g -> {
        g.draw(Ui.rr(2.5, 4, 19, 16, 2.5));
        poly(g, false, 7, 9.5, 10, 12, 7, 14.5);
        line(g, 12.5, 15, 17, 15);
    });
    static final Glyph PLUS = glyph(g -> { line(g, 12, 5, 12, 19); line(g, 5, 12, 19, 12); });
    static final Glyph FOLDER = glyph(g -> poly(g, true, 3, 6, 3, 19, 21, 19, 21, 8, 11.5, 8, 9.5, 5, 4, 5));
    static final Glyph TRASH = glyph(g -> {
        line(g, 3.5, 6.5, 20.5, 6.5);
        poly(g, false, 18.5, 6.5, 17.5, 20.5, 6.5, 20.5, 5.5, 6.5);
        poly(g, false, 9, 6.5, 9, 3.5, 15, 3.5, 15, 6.5);
        line(g, 10, 11, 10, 16.5); line(g, 14, 11, 14, 16.5);
    });
    static final Glyph DOWNLOAD = glyph(g -> {
        line(g, 12, 3.5, 12, 15);
        poly(g, false, 7, 10, 12, 15, 17, 10);
        poly(g, false, 4, 15.5, 4, 20, 20, 20, 20, 15.5);
    });
    static final Glyph CHECK = glyph(g -> poly(g, false, 5, 12.5, 10, 17.5, 19.5, 7));
    static final Glyph ARROW_LEFT = glyph(g -> { line(g, 19, 12, 5, 12); poly(g, false, 11, 6, 5, 12, 11, 18); });
    static final Glyph ARROW_RIGHT = glyph(g -> { line(g, 5, 12, 19, 12); poly(g, false, 13, 6, 19, 12, 13, 18); });
    static final Glyph CHEVRON_DOWN = new Glyph(g -> poly(g, false, 6, 9.5, 12, 15.5, 18, 9.5), 14, Ui.MUTED, false);
    static final Glyph EXTERNAL = glyph(g -> {
        poly(g, false, 14, 4, 20, 4, 20, 10);
        line(g, 20, 4, 11, 13);
        poly(g, false, 18, 14, 18, 20, 4, 20, 4, 6, 10, 6);
    });
    static final Glyph X = glyph(g -> { line(g, 6, 6, 18, 18); line(g, 18, 6, 6, 18); });
    static final Glyph USER = glyph(g -> {
        circle(g, 12, 8, 4);
        Path2D p = new Path2D.Double();
        p.moveTo(4.5, 20.5);
        p.curveTo(4.5, 16.5, 8, 14, 12, 14);
        p.curveTo(16, 14, 19.5, 16.5, 19.5, 20.5);
        g.draw(p);
    });
    static final Glyph BOX = glyph(g -> {
        poly(g, true, 12, 2.5, 20.5, 7, 20.5, 17, 12, 21.5, 3.5, 17, 3.5, 7);
        poly(g, false, 3.5, 7, 12, 11.5, 20.5, 7);
        line(g, 12, 11.5, 12, 21.5);
    });
    static final Glyph IMAGE = glyph(g -> {
        g.draw(Ui.rr(3, 3, 18, 18, 2.5));
        circle(g, 9, 9, 2);
        poly(g, false, 21, 15, 16, 10, 5, 21);
    });
    static final Glyph HEART = glyph(g -> {
        Path2D p = new Path2D.Double();
        p.moveTo(12, 20);
        p.curveTo(12, 20, 3, 14.5, 3, 8.6);
        p.curveTo(3, 5.6, 5.4, 3.6, 8, 3.6);
        p.curveTo(9.9, 3.6, 11.2, 4.7, 12, 6.1);
        p.curveTo(12.8, 4.7, 14.1, 3.6, 16, 3.6);
        p.curveTo(18.6, 3.6, 21, 5.6, 21, 8.6);
        p.curveTo(21, 14.5, 12, 20, 12, 20);
        p.closePath();
        g.draw(p);
    });
    static final Glyph PLAY = glyph(g -> {
        Path2D p = new Path2D.Double();
        p.moveTo(7, 4.5);
        p.lineTo(19.5, 12);
        p.lineTo(7, 19.5);
        p.closePath();
        g.fill(p);
        g.draw(p);
    });
    static final Glyph SPARK = glyph(g -> {
        poly(g, false, 12, 3, 12, 7); poly(g, false, 12, 17, 12, 21);
        poly(g, false, 3, 12, 7, 12); poly(g, false, 17, 12, 21, 12);
        poly(g, false, 5.6, 5.6, 8.4, 8.4); poly(g, false, 15.6, 15.6, 18.4, 18.4);
        poly(g, false, 5.6, 18.4, 8.4, 15.6); poly(g, false, 15.6, 8.4, 18.4, 5.6);
    });
    static final Glyph GIFT = glyph(g -> {
        g.draw(Ui.rr(3.5, 8, 17, 4, 1));
        poly(g, false, 5, 12, 5, 20.5, 19, 20.5, 19, 12);
        line(g, 12, 8, 12, 20.5);
        Path2D p = new Path2D.Double();
        p.moveTo(12, 8);
        p.curveTo(10, 3, 5.5, 4.5, 7.5, 8);
        p.moveTo(12, 8);
        p.curveTo(14, 3, 18.5, 4.5, 16.5, 8);
        g.draw(p);
    });
    static final Glyph CLOCK = glyph(g -> { circle(g, 12, 12, 9); poly(g, false, 12, 7, 12, 12, 15.5, 14); });
    static final Glyph CPU = glyph(g -> {
        g.draw(Ui.rr(5.5, 5.5, 13, 13, 2));
        g.draw(Ui.rr(9.5, 9.5, 5, 5, 1));
        for (double v : new double[]{9.5, 14.5}) {
            line(g, v, 2.5, v, 5.5); line(g, v, 18.5, v, 21.5);
            line(g, 2.5, v, 5.5, v); line(g, 18.5, v, 21.5, v);
        }
    });
}
