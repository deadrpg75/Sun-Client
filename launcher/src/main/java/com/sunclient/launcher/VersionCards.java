package com.sunclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.*;

/**
 * The game version picker on the Instances page: one big card per Minecraft version (1.21.11 Modern, 1.8.9
 * Legacy). Picking one shows that version's instances everywhere in the launcher.
 */
final class VersionCards extends JComponent {
    private final LauncherWindow app;
    private int hover = -1;
    private final Anim.Value[] sel = new Anim.Value[GameVersion.main().length], hov = new Anim.Value[GameVersion.main().length];
    static final int H = 104;

    VersionCards(LauncherWindow app) {
        this.app = app;
        for (int i = 0; i < sel.length; i++) {
            sel[i] = new Anim.Value(GameVersion.main()[i] == app.version() ? 1 : 0, this);
            hov[i] = new Anim.Value(0, this);
        }
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        MouseAdapter m = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) { setHover(at(e.getPoint())); }
            @Override public void mouseExited(MouseEvent e) { setHover(-1); }
            @Override public void mouseReleased(MouseEvent e) {
                int i = at(e.getPoint());
                if (i >= 0 && SwingUtilities.isLeftMouseButton(e)) app.selectVersion(GameVersion.main()[i]);
                else if (i >= 0 && SwingUtilities.isRightMouseButton(e)) app.replaceSlot(VersionCards.this, card(i), i);
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
    }

    private void setHover(int i) {
        if (i == hover) return;
        hover = i;
        for (int k = 0; k < hov.length; k++) hov[k].to(k == i ? 1 : 0, 160);
    }

    void sync() {
        for (int i = 0; i < sel.length; i++) sel[i].to(GameVersion.main()[i] == app.version() ? 1 : 0, 260);
    }

    private Rectangle card(int i) {
        int n = GameVersion.main().length, gap = 16;
        int w = Math.min(380, (getWidth() - gap * (n - 1)) / n);
        return new Rectangle(i * (w + gap), 0, w, H);
    }

    private int at(Point p) {
        for (int i = 0; i < GameVersion.main().length; i++) if (card(i).contains(p)) return i;
        return -1;
    }

    @Override public Dimension getPreferredSize() { return new Dimension(776, H + 4); }
    @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, H + 4); }

    @Override protected void paintComponent(Graphics g) {
        Graphics2D g2 = Ui.smooth(g);
        for (int i = 0; i < GameVersion.main().length; i++) {
            GameVersion v = GameVersion.main()[i];
            Rectangle r = card(i);
            float s = sel[i].get(), h = hov[i].get();
            // body: glass, warming to gold when picked
            Color body = Ui.mix(Ui.SURFACE, Ui.LIGHT ? new Color(255, 246, 228, 235) : new Color(70, 48, 40, 200), s);
            g2.setColor(Ui.mix(body, Ui.SURFACE_2, h * 0.5f));
            g2.fill(Ui.rr(r.x, r.y, r.width, r.height, 18));
            if (s > 0.01f) {
                g2.setPaint(new GradientPaint(r.x, r.y, Ui.alpha(new Color(0xFFB54D), (int) (60 * s)), r.x + r.width, r.y + r.height,
                        Ui.alpha(new Color(0xFF6A3D), (int) (24 * s))));
                g2.fill(Ui.rr(r.x, r.y, r.width, r.height, 18));
            }
            g2.setStroke(new BasicStroke(1f + s));
            g2.setColor(Ui.mix(Ui.BORDER_STRONG, new Color(0xF2A23A), s));
            g2.draw(Ui.rr(r.x + 0.5, r.y + 0.5, r.width - 1, r.height - 1, 18));
            g2.setStroke(new BasicStroke(1f));

            int x = r.x + 22;
            g2.setFont(Ui.font(Ui.SEMIBOLD, 11f));
            g2.setColor(Ui.mix(Ui.MUTED, Ui.ACCENT_TEXT, s));
            String eyebrow = (v.title + "  ·  " + app.loaderFor(v)).toUpperCase(java.util.Locale.ROOT);
            g2.drawString(eyebrow, x, r.y + 28);
            g2.setFont(Ui.display(1, 30f));
            g2.setColor(Ui.TEXT);
            g2.drawString(v.id, x, r.y + 62);
            FontMetrics fm = g2.getFontMetrics();
            int vw = fm.stringWidth(v.id);
            int count = app.instances.of(v).size();
            g2.setFont(Ui.font(Ui.MEDIUM, 12.5f));
            g2.setColor(Ui.MUTED);
            g2.drawString(count + (count == 1 ? " instance" : " instances"), x + vw + 14, r.y + 60);
            g2.setFont(Ui.font(Ui.REGULAR, 12.5f));
            g2.setColor(Ui.TEXT_2);
            g2.drawString(Ui.ellipsize(v.blurb, g2.getFontMetrics(), r.width - 44), x, r.y + 86);
            // the tick
            float cx = r.x + r.width - 30, cy = r.y + 28;
            // picked: a gold disc with a tick; otherwise just a thin ring (a filled grey disc looked like a broken icon)
            if (s > 0.01f) {
                g2.setColor(Ui.alpha(new Color(0xF2A23A), (int) (255 * s)));
                g2.fill(new Ellipse2D.Float(cx - 10, cy - 10, 20, 20));
            }
            g2.setColor(Ui.alpha(Ui.TEXT, (int) (70 * (1 - s) + 30 * h)));
            g2.setStroke(new BasicStroke(1.5f));
            g2.draw(new Ellipse2D.Float(cx - 9.25f, cy - 9.25f, 18.5f, 18.5f));
            g2.setStroke(new BasicStroke(1f));
            if (s > 0.3f) {
                g2.setColor(Ui.alpha(Color.WHITE, (int) (255 * s)));
                g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                Path2D tick = new Path2D.Float();
                tick.moveTo(cx - 4.5, cy); tick.lineTo(cx - 1, cy + 3.5); tick.lineTo(cx + 5, cy - 3.5);
                g2.draw(tick);
                g2.setStroke(new BasicStroke(1f));
            }
        }
        g2.dispose();
    }
}
