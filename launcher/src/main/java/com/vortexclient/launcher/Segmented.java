package com.vortexclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.function.IntConsumer;

/** A rounded two-or-more way switch with a knob that slides to the picked side. */
final class Segmented extends JComponent {
    private final String[] items;
    private int selected, hover = -1;
    private final IntConsumer onSelect;
    private final Anim.Value knob;
    private final Font f = Ui.font(Ui.SEMIBOLD, 13f);

    Segmented(String[] items, int selected, IntConsumer onSelect) {
        this.items = items;
        this.selected = selected;
        this.onSelect = onSelect;
        knob = new Anim.Value(selected, this);
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        MouseAdapter m = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) { int h = at(e.getX()); if (h != hover) { hover = h; repaint(); } }
            @Override public void mouseExited(MouseEvent e) { hover = -1; repaint(); }
            @Override public void mouseReleased(MouseEvent e) {
                int i = at(e.getX());
                if (i < 0 || i == Segmented.this.selected || !contains(e.getPoint())) return;
                Segmented.this.selected = i;
                knob.to(i, 320, true);
                if (Segmented.this.onSelect != null) Segmented.this.onSelect.accept(i);
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
    }

    private int cell() {
        FontMetrics fm = getFontMetrics(f);
        int w = 0;
        for (String s : items) w = Math.max(w, fm.stringWidth(s));
        return w + 32;
    }

    private int at(int x) { int i = (x - 4) / cell(); return i >= 0 && i < items.length ? i : -1; }

    @Override public Dimension getPreferredSize() { return new Dimension(cell() * items.length + 8, 38); }

    @Override protected void paintComponent(Graphics g) {
        Graphics2D g2 = Ui.smooth(g);
        int h = getHeight(), c = cell();
        g2.setColor(Ui.SURFACE);
        g2.fill(Ui.rr(0, 0, getWidth(), h, h / 2f));
        Ui.hairline(g2, 0.5, 0.5, getWidth() - 1, h - 1, h / 2f, Ui.BORDER);
        float kx = 4 + knob.get() * c;
        g2.setPaint(new GradientPaint(kx, 0, Ui.SUN_A, kx + c, h, Ui.SUN_B));
        g2.fill(Ui.rr(kx, 4, c, h - 8, (h - 8) / 2f));
        g2.setFont(f);
        for (int i = 0; i < items.length; i++) {
            float near = 1 - Math.min(1, Math.abs(knob.get() - i));
            g2.setColor(Ui.mix(i == hover ? Ui.TEXT : Ui.MUTED, new Color(0x1A1208), near));
            Ui.textCentered(g2, items[i], 4 + i * c + c / 2f, h / 2f);
        }
        g2.dispose();
    }
}
