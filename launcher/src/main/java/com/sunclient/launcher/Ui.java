package com.sunclient.launcher;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicPopupMenuUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicTextAreaUI;
import javax.swing.plaf.basic.BasicTextFieldUI;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * The launcher's design kit: a near-black, flat palette with hairline borders, Inter type,
 * vector icons and a few hand-painted components. Everything is drawn with shapes and text
 * (no bitmaps scaled up), so it stays sharp on Retina displays.
 */
final class Ui {
    // ---- palette: Sun Client "Horizon" in two themes, set by applyTheme (read at paint time, so not final)
    static Color BG, SIDEBAR, SURFACE, SURFACE_SOLID, SURFACE_2, BORDER, BORDER_STRONG;
    static Color TEXT, TEXT_2, MUTED, FAINT, ACCENT, ACCENT_TEXT, GOLD, RED;
    static Color PRIMARY_BG, PRIMARY_FG, SKY_TOP, SKY_MID, SKY_LOW, SKY_BOTTOM, SUN_A, SUN_B, HORIZON, GROUND;
    static boolean LIGHT;
    /** "Sunrise" or "Sunset" (the resolved one when the setting is Auto). */
    static String theme = "";

    private static final Map<JLabel, Integer> LABELS = new WeakHashMap<JLabel, Integer>();   // before the static block below

    static { applyTheme("Sunset"); }

    /** Sunrise: light and energetic (dawn blue to warm gold). Sunset: calm (dusk navy to coral). */
    static void applyTheme(String name) {
        if ("Sunrise".equals(name)) {
            theme = "Sunrise"; LIGHT = true;
            BG = new Color(0xF6F1EC); SIDEBAR = new Color(255, 255, 255, 120); SURFACE = new Color(255, 255, 255, 178);
            SURFACE_SOLID = new Color(0xFBF8F4); SURFACE_2 = new Color(255, 255, 255, 230);
            BORDER = new Color(24, 33, 46, 26); BORDER_STRONG = new Color(24, 33, 46, 60);
            TEXT = new Color(0x18212E); TEXT_2 = new Color(0x3A4656); MUTED = new Color(0x66758A); FAINT = new Color(0x9AA4B2);
            ACCENT = new Color(0xF08A24); ACCENT_TEXT = new Color(0xC2620C); GOLD = new Color(0xE8A33D); RED = new Color(0xE5484D);
            PRIMARY_BG = new Color(0x18212E); PRIMARY_FG = Color.WHITE;
            SKY_TOP = new Color(0xE9F2FF); SKY_MID = new Color(0xF7EFE9); SKY_LOW = new Color(0xFFE9D6); SKY_BOTTOM = new Color(0xFFE2C8);
            SUN_A = new Color(0xFFCF6B); SUN_B = new Color(0xFF9A4D); HORIZON = new Color(240, 138, 36, 180); GROUND = new Color(255, 236, 220, 150);
        } else {
            theme = "Sunset"; LIGHT = false;
            BG = new Color(0x0C1630); SIDEBAR = new Color(8, 14, 34, 125); SURFACE = new Color(14, 22, 50, 150);
            SURFACE_SOLID = new Color(0x141D3D); SURFACE_2 = new Color(32, 42, 84, 190);
            BORDER = new Color(241, 236, 246, 26); BORDER_STRONG = new Color(241, 236, 246, 56);
            TEXT = new Color(0xF1ECF6); TEXT_2 = new Color(0xCFC8DC); MUTED = new Color(0x9AA0C2); FAINT = new Color(0x6C7198);
            ACCENT = new Color(0xFF9E6B); ACCENT_TEXT = new Color(0xFFB48A); GOLD = new Color(0xFFC58A); RED = new Color(0xFF7A7A);
            PRIMARY_BG = new Color(0xF1ECF6); PRIMARY_FG = new Color(0x0C1630);
            SKY_TOP = new Color(0x0C1630); SKY_MID = new Color(0x1F2550); SKY_LOW = new Color(0x6B3A63); SKY_BOTTOM = new Color(0xE07558);
            SUN_A = new Color(0xFFC58A); SUN_B = new Color(0xFF7A5A); HORIZON = new Color(255, 170, 130, 190); GROUND = new Color(10, 12, 30, 150);
        }
        // labels made with a palette colour follow the theme
        Color[] now = palette();
        synchronized (LABELS) {
            for (Map.Entry<JLabel, Integer> e : LABELS.entrySet()) e.getKey().setForeground(now[e.getValue()]);
        }
    }

    private static Color[] palette() {
        return new Color[]{TEXT, TEXT_2, MUTED, FAINT, ACCENT, ACCENT_TEXT, GOLD, RED, PRIMARY_FG};
    }

    /** "Auto" follows the system (macOS Dark mode / Windows "app mode" Dark = Sunset). */
    static String resolveTheme(String setting) {
        if ("Sunrise".equals(setting) || "Sunset".equals(setting)) return setting;
        if (Platform.isWindows()) {
            Boolean light = Platform.windowsLightTheme();
            return light == null || !light ? "Sunset" : "Sunrise";
        }
        if (!Platform.isMac()) return "Sunset";
        try {
            Process p = new ProcessBuilder("/usr/bin/defaults", "read", "-g", "AppleInterfaceStyle").redirectErrorStream(true).start();
            byte[] b = new byte[64];
            int n = p.getInputStream().read(b);
            p.waitFor();
            return n > 0 && new String(b, 0, n).trim().equalsIgnoreCase("Dark") ? "Sunset" : "Sunrise";
        } catch (Exception e) {
            return "Sunset";
        }
    }

    static final int REGULAR = 0, MEDIUM = 1, SEMIBOLD = 2, BOLD = 3;

    private Ui() {}

    // ------------------------------------------------------------------ fonts

    private static volatile Font[] fonts;

    static Font font(int weight, float size) {
        if (fonts == null) loadFonts();
        return fonts[weight].deriveFont(size);
    }

    /** Sora, the Horizon display face (titles, brand). Weights: LIGHT, REGULAR, SEMIBOLD, BOLD. */
    static final int LIGHT_W = 0;
    private static volatile Font[] display;

    static Font display(int weight, float size) {
        if (display == null) loadDisplay();
        return display[weight].deriveFont(size);
    }

    private static final Object DISPLAY = new Object();

    private static void loadDisplay() {
        synchronized (DISPLAY) {
            if (display != null) return;
            String[] files = {"Sora-Light", "Sora-Regular", "Sora-SemiBold", "Sora-Bold"};
            Font[] f = read(files);
            for (int i = 0; i < 4; i++) if (f[i] == null) f[i] = font(i >= 2 ? SEMIBOLD : REGULAR, 12);
            display = f;
        }
    }

    static JLabel displayLabel(String text, int weight, float size, Color color) {
        JLabel l = label(text, REGULAR, size, color);
        l.setFont(display(weight, size));
        return l;
    }

    static Font mono(float size) {
        for (String f : new String[]{"SF Mono", "Menlo", "Monaco"}) {
            Font font = new Font(f, Font.PLAIN, 12);
            if (font.getFamily().equals(f)) return font.deriveFont(size);
        }
        return new Font(Font.MONOSPACED, Font.PLAIN, 12).deriveFont(size);
    }

    /** The bundled font files, read side by side; null where one can't be read. */
    private static Font[] read(final String[] files) {
        final Font[] f = new Font[files.length];
        Thread[] t = new Thread[files.length];
        for (int i = 0; i < files.length; i++) {
            final int k = i;
            t[i] = new Thread(() -> {
                try (InputStream in = Ui.class.getResourceAsStream("/fonts/" + files[k] + ".ttf")) {
                    f[k] = Font.createFont(Font.TRUETYPE_FONT, in);
                } catch (Exception ignored) {}
            }, "Font " + files[i]);
            t[i].start();
        }
        for (Thread x : t) try { x.join(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        return f;
    }

    private static synchronized void loadFonts() {
        if (fonts != null) return;
        String[] files = {"Inter-Regular", "Inter-Medium", "Inter-SemiBold", "Inter-Bold"};
        final Font[] f = read(files);
        for (int i = 0; i < 4; i++) if (f[i] == null) f[i] = new Font("Helvetica Neue", i >= SEMIBOLD ? Font.BOLD : Font.PLAIN, 12);
        fonts = f;
    }

    // ------------------------------------------------------------------ painting helpers

    static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
        return g2;
    }

    static Color alpha(Color c, int a) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a))); }

    static Color mix(Color a, Color b, float t) {
        t = Math.max(0, Math.min(1, t));
        return new Color(
                Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t),
                Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    static RoundRectangle2D rr(double x, double y, double w, double h, double r) {
        return new RoundRectangle2D.Double(x, y, w, h, r * 2, r * 2);
    }

    /** A hairline (1 logical px) rounded border drawn inside the bounds. */
    static void hairline(Graphics2D g2, double x, double y, double w, double h, double r, Color c) {
        g2.setColor(c);
        g2.setStroke(new BasicStroke(1f));
        g2.draw(rr(x + 0.5, y + 0.5, w - 1, h - 1, r));
    }

    static String ellipsize(String s, FontMetrics fm, int width) {
        if (s == null) return "";
        if (fm.stringWidth(s) <= width) return s;
        String dots = "…";
        int end = s.length();
        while (end > 0 && fm.stringWidth(s.substring(0, end) + dots) > width) end--;
        return s.substring(0, end).trim() + dots;
    }

    /** Draws text vertically centred on {@code cy}. */
    static void textMid(Graphics2D g2, String s, float x, float cy) {
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(s, x, cy + (fm.getAscent() - fm.getDescent()) / 2f);
    }

    static void textCentered(Graphics2D g2, String s, float cx, float cy) {
        FontMetrics fm = g2.getFontMetrics();
        textMid(g2, s, cx - fm.stringWidth(s) / 2f, cy);
    }

    static String relativeTime(long millis) {
        if (millis <= 0) return "Never played";
        long s = (System.currentTimeMillis() - millis) / 1000;
        if (s < 60) return "Just now";
        if (s < 3600) return (s / 60) + " min ago";
        if (s < 86400) return (s / 3600) + " h ago";
        if (s < 86400 * 30) return (s / 86400) + " d ago";
        return new java.text.SimpleDateFormat("MMM d, yyyy").format(new Date(millis));
    }

    // ------------------------------------------------------------------ layout

    /** Vertical stack. Children take the full width unless marked with {@link #natural}. */
    static class Col extends JPanel {
        final int gap;

        Col(int gap) { this(gap, 0, 0, 0, 0); }

        Col(int gap, int top, int left, int bottom, int right) {
            super(null);
            this.gap = gap;
            setOpaque(false);
            setBorder(new EmptyBorder(top, left, bottom, right));
        }

        @Override public void doLayout() {
            Insets in = getInsets();
            int w = getWidth() - in.left - in.right, y = in.top;
            for (Component c : getComponents()) {
                if (!c.isVisible()) continue;
                Dimension d = c.getPreferredSize();
                int cw = isNatural(c) ? Math.min(w, d.width) : w;
                c.setBounds(in.left, y, cw, d.height);
                y += d.height + gap;
            }
        }

        @Override public Dimension getPreferredSize() {
            if (isPreferredSizeSet()) return super.getPreferredSize();
            Insets in = getInsets();
            int w = 0, h = 0, n = 0;
            for (Component c : getComponents()) {
                if (!c.isVisible()) continue;
                Dimension d = c.getPreferredSize();
                w = Math.max(w, d.width);
                h += d.height;
                n++;
            }
            return new Dimension(w + in.left + in.right, h + Math.max(0, n - 1) * gap + in.top + in.bottom);
        }
    }

    /** A Col that tracks the width of the scroll pane it sits in. */
    static class ScrollCol extends Col implements Scrollable {
        ScrollCol(int gap, int top, int left, int bottom, int right) { super(gap, top, left, bottom, right); }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 24; }
        public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return r.height - 48; }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport && getParent().getHeight() > getPreferredSize().height;
        }
    }

    /** Horizontal row, children vertically centred. One child may be marked {@link #flex} to take the spare width. */
    static class Row extends JPanel {
        final int gap;

        Row(int gap) {
            super(null);
            this.gap = gap;
            setOpaque(false);
        }

        @Override public void doLayout() {
            Insets in = getInsets();
            int h = getHeight() - in.top - in.bottom;
            Component[] cs = getComponents();
            int fixed = 0, n = 0;
            Component flexChild = null;
            for (Component c : cs) {
                if (!c.isVisible()) continue;
                n++;
                if (flexChild == null && isFlex(c)) flexChild = c;
                else fixed += c.getPreferredSize().width;
            }
            int spare = Math.max(0, getWidth() - in.left - in.right - fixed - Math.max(0, n - 1) * gap);
            int x = in.left;
            for (Component c : cs) {
                if (!c.isVisible()) continue;
                Dimension d = c.getPreferredSize();
                int cw = c == flexChild ? spare : d.width;
                int ch = isStretch(c) ? h : Math.min(h, d.height);
                c.setBounds(x, in.top + (h - ch) / 2, cw, ch);
                x += cw + gap;
            }
        }

        @Override public Dimension getPreferredSize() {
            if (isPreferredSizeSet()) return super.getPreferredSize();
            Insets in = getInsets();
            int w = 0, h = 0, n = 0;
            for (Component c : getComponents()) {
                if (!c.isVisible()) continue;
                Dimension d = c.getPreferredSize();
                w += d.width;
                h = Math.max(h, d.height);
                n++;
            }
            return new Dimension(w + Math.max(0, n - 1) * gap + in.left + in.right, h + in.top + in.bottom);
        }
    }

    /** Wrap-around grid of equally sized cells. */
    static class Grid extends JPanel {
        final int minCell, cellH, gap;

        Grid(int minCell, int cellH, int gap) {
            super(null);
            this.minCell = minCell;
            this.cellH = cellH;
            this.gap = gap;
            setOpaque(false);
        }

        private int columns(int w) { return Math.max(1, (w + gap) / (minCell + gap)); }

        @Override public void doLayout() {
            int w = getWidth(), cols = columns(w);
            int cw = (w - (cols - 1) * gap) / cols;
            Component[] cs = getComponents();
            for (int i = 0; i < cs.length; i++) {
                cs[i].setBounds((i % cols) * (cw + gap), (i / cols) * (cellH + gap), cw, cellH);
            }
        }

        @Override public Dimension getPreferredSize() {
            int w = getWidth() > 0 ? getWidth() : minCell * 3 + gap * 2;
            int cols = columns(w), rows = (getComponentCount() + cols - 1) / cols;
            return new Dimension(minCell, rows == 0 ? 0 : rows * cellH + (rows - 1) * gap);
        }

        @Override public void setBounds(int x, int y, int w, int h) {
            boolean changed = w != getWidth();
            super.setBounds(x, y, w, h);
            if (changed) SwingUtilities.invokeLater(new Runnable() { public void run() { revalidate(); } });
        }
    }

    static <T extends JComponent> T flex(T c) { c.putClientProperty("ui.flex", Boolean.TRUE); return c; }
    static <T extends JComponent> T stretch(T c) { c.putClientProperty("ui.stretch", Boolean.TRUE); return c; }
    static <T extends JComponent> T natural(T c) { c.putClientProperty("ui.natural", Boolean.TRUE); return c; }
    private static boolean isFlex(Component c) { return c instanceof JComponent && ((JComponent) c).getClientProperty("ui.flex") != null; }
    private static boolean isStretch(Component c) { return c instanceof JComponent && ((JComponent) c).getClientProperty("ui.stretch") != null; }
    private static boolean isNatural(Component c) { return c instanceof JComponent && ((JComponent) c).getClientProperty("ui.natural") != null; }

    static JComponent space(int w, int h) {
        JPanel p = new JPanel(null);
        p.setOpaque(false);
        p.setPreferredSize(new Dimension(w, h));
        return p;
    }

    static JComponent gap(int h) { return space(1, h); }

    static JComponent fixed(JComponent c, int w, int h) {
        c.setPreferredSize(new Dimension(w, h));
        return c;
    }

    /** A 1px horizontal rule. */
    static JComponent rule() {
        JComponent c = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(BORDER);
                g.fillRect(0, getHeight() / 2, getWidth(), 1);
            }
        };
        c.setPreferredSize(new Dimension(10, 1));
        return c;
    }

    // ------------------------------------------------------------------ text

    static JLabel label(String text, int weight, float size, Color color) {
        JLabel l = new JLabel(text) {
            @Override public Dimension getPreferredSize() {
                Dimension d = super.getPreferredSize();
                return isPreferredSizeSet() ? d : new Dimension(d.width + Math.max(6, d.width / 25), d.height);
            }
        };
        l.setFont(font(weight, size));
        l.setForeground(color);
        Color[] pal = palette();
        for (int i = 0; i < pal.length; i++) if (pal[i] == color) { synchronized (LABELS) { LABELS.put(l, i); } break; }
        return l;
    }

    /** Small grey section heading, like "Navigate". */
    static JLabel caption(String text) { return label(text, MEDIUM, 12f, MUTED); }

    /** An eyebrow whose text is asked for on every paint (for text that follows state, like the picked version). */
    static final class Dynamic extends JComponent {
        private final java.util.function.Supplier<String> text;
        private final Icon icon;

        Dynamic(java.util.function.Supplier<String> text, Icon icon) {
            this.text = text;
            this.icon = icon;
            setPreferredSize(new Dimension(520, 18));
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int x = 0;
            if (icon != null) { icon.paintIcon(this, g2, 0, (getHeight() - icon.getIconHeight()) / 2); x = icon.getIconWidth() + 8; }
            Map<java.awt.font.TextAttribute, Object> attrs = new HashMap<java.awt.font.TextAttribute, Object>();
            attrs.put(java.awt.font.TextAttribute.TRACKING, 0.08f);
            g2.setFont(font(SEMIBOLD, 11.5f).deriveFont(attrs));
            g2.setColor(TEXT_2);
            textMid(g2, text.get().toUpperCase(Locale.ROOT), x, getHeight() / 2f);
            g2.dispose();
        }
    }

    /** Tiny upper-case, letter-spaced label, like "← BACK TO COMPETITION". */
    static JComponent eyebrow(final String text, final Icon icon) {
        JComponent c = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = smooth(g);
                int x = 0;
                if (icon != null) { icon.paintIcon(this, g2, 0, (getHeight() - icon.getIconHeight()) / 2); x = icon.getIconWidth() + 8; }
                Map<java.awt.font.TextAttribute, Object> attrs = new HashMap<java.awt.font.TextAttribute, Object>();
                attrs.put(java.awt.font.TextAttribute.TRACKING, 0.08f);
                g2.setFont(font(SEMIBOLD, 11.5f).deriveFont(attrs));
                g2.setColor(TEXT_2);
                textMid(g2, text.toUpperCase(Locale.ROOT), x, getHeight() / 2f);
                g2.dispose();
            }
        };
        FontMetrics fm = c.getFontMetrics(font(SEMIBOLD, 11.5f));
        c.setPreferredSize(new Dimension(fm.stringWidth(text.toUpperCase(Locale.ROOT)) + text.length() + (icon != null ? 24 : 0) + 4, 18));
        return c;
    }

    /** Multi-line text that wraps to its width. */
    static class Para extends JComponent {
        private String text;
        private final Font font;
        private final Color color;
        private final int maxLines;
        private int layoutWidth;

        Para(String text, Font font, Color color, int maxLines, int initialWidth) {
            this.text = text == null ? "" : text;
            this.font = font;
            this.color = color;
            this.maxLines = maxLines;
            this.layoutWidth = initialWidth;
        }

        void setText(String t) { text = t == null ? "" : t; revalidate(); repaint(); }

        private float lineHeight() { return font.getSize2D() * 1.5f; }

        private List<String> lines(int width) {
            FontMetrics fm = getFontMetrics(font);
            List<String> out = new ArrayList<String>();
            for (String para : text.split("\n")) {
                StringBuilder line = new StringBuilder();
                for (String word : para.split(" ")) {
                    String trial = line.length() == 0 ? word : line + " " + word;
                    if (fm.stringWidth(trial) > width && line.length() > 0) {
                        out.add(line.toString());
                        line = new StringBuilder(word);
                    } else {
                        line = new StringBuilder(trial);
                    }
                }
                out.add(line.toString());
            }
            if (maxLines > 0 && out.size() > maxLines) {
                List<String> cut = new ArrayList<String>(out.subList(0, maxLines));
                String last = cut.get(maxLines - 1) + " " + out.get(maxLines);
                cut.set(maxLines - 1, ellipsize(last + "…", fm, width));
                return cut;
            }
            return out;
        }

        @Override public Dimension getPreferredSize() {
            int n = lines(Math.max(40, layoutWidth)).size();
            int natural = getFontMetrics(font).stringWidth(text) + 2;
            return new Dimension(Math.min(natural, layoutWidth), Math.round(n * lineHeight()));
        }

        @Override public void setBounds(int x, int y, int w, int h) {
            super.setBounds(x, y, w, h);
            if (w > 0 && w != layoutWidth) {
                layoutWidth = w;
                SwingUtilities.invokeLater(new Runnable() { public void run() { revalidate(); } });
            }
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            g2.setFont(font);
            g2.setColor(color);
            FontMetrics fm = g2.getFontMetrics();
            float lh = lineHeight(), y = (lh - fm.getHeight()) / 2f + fm.getAscent();
            for (String line : lines(getWidth())) {
                g2.drawString(line, 0, y);
                y += lh;
            }
            g2.dispose();
        }
    }

    // ------------------------------------------------------------------ buttons

    static class Hover extends JComponent {
        boolean hover, pressed;
        Runnable action;

        Hover() {
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; pressed = false; repaint(); }
                @Override public void mousePressed(MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e) && isEnabled()) { pressed = true; repaint(); }
                }
                @Override public void mouseReleased(MouseEvent e) {
                    boolean fire = pressed && contains(e.getPoint()) && isEnabled();
                    pressed = false;
                    repaint();
                    if (fire) click(e);
                }
            });
        }

        void click(MouseEvent e) { if (action != null) action.run(); }

        @Override public void setEnabled(boolean b) {
            super.setEnabled(b);
            setCursor(Cursor.getPredefinedCursor(b ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            repaint();
        }
    }

    static class Button extends Hover {
        static final int PRIMARY = 0, SECONDARY = 1, GHOST = 2, DANGER = 3, ACCENT_KIND = 4;
        String text;
        Icon icon;
        int kind;
        final int height;
        final Font btnFont;

        Button(String text, Icon icon, int kind, int height, Runnable action) {
            this.text = text;
            this.icon = icon;
            this.kind = kind;
            this.height = height;
            this.action = action;
            this.btnFont = font(SEMIBOLD, height >= 40 ? 14f : 13f);
            setOpaque(false);
        }

        Button(String text, Icon icon, int kind, Runnable action) { this(text, icon, kind, 32, action); }

        void setText(String t) { text = t; revalidate(); repaint(); }

        @Override public Dimension getPreferredSize() {
            if (isPreferredSizeSet()) return super.getPreferredSize();
            int pad = height >= 40 ? 22 : 14;
            int w = pad * 2 + (text == null || text.isEmpty() ? 0 : getFontMetrics(btnFont).stringWidth(text));
            if (icon != null) w += icon.getIconWidth() + (text == null || text.isEmpty() ? 0 : 8);
            if (text == null || text.isEmpty()) w = height;
            return new Dimension(w, height);
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth(), h = getHeight();
            if (!isEnabled()) g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.4f));
            boolean hv = hover && isEnabled();
            Color bg, fg;
            Color border = null;
            boolean beam = false;          // Horizon: a glowing sun-beam line under the button
            int bh = h;
            switch (kind) {
                case PRIMARY:
                    bh = h - 5;
                    bg = pressed ? mix(PRIMARY_BG, ACCENT, 0.25f) : hv ? mix(PRIMARY_BG, ACCENT, 0.12f) : PRIMARY_BG;
                    fg = PRIMARY_FG; beam = true; break;
                case ACCENT_KIND: bg = pressed ? mix(ACCENT, Color.BLACK, 0.15f) : hv ? mix(ACCENT, Color.WHITE, 0.12f) : ACCENT; fg = new Color(0x1A1206); break;
                case SECONDARY:
                    bh = h - 3;
                    bg = hv ? SURFACE_2 : SURFACE; fg = TEXT; border = hv ? BORDER_STRONG : BORDER; beam = hv; break;
                case DANGER: bg = hv ? alpha(RED, 28) : new Color(0, 0, 0, 0); fg = RED; border = alpha(RED, hv ? 120 : 70); break;
                default:
                    bh = h - 3;
                    bg = new Color(0, 0, 0, 0); fg = hv ? TEXT : TEXT_2; beam = hv; break;
            }
            float r = 8;
            g2.setColor(bg);
            g2.fill(rr(0, 0, w, bh, r));
            if (border != null) hairline(g2, 0, 0, w, bh, r, border);
            if (beam) paintBeam(g2, w, h, kind == PRIMARY ? (hv ? 0.06f : 0.14f) : 0.18f, kind == PRIMARY ? 1f : 0.8f);
            g2.setFont(btnFont);
            FontMetrics fm = g2.getFontMetrics();
            int tw = text == null || text.isEmpty() ? 0 : fm.stringWidth(text);
            int iw = icon == null ? 0 : icon.getIconWidth() + (tw > 0 ? 8 : 0);
            int x = (w - tw - iw) / 2;
            if (icon != null) {
                Icon ic = icon instanceof Icons.Glyph ? ((Icons.Glyph) icon).tint(fg) : icon;
                ic.paintIcon(this, g2, x, (bh - ic.getIconHeight()) / 2);
            }
            g2.setColor(fg);
            if (tw > 0) textMid(g2, text, x + iw, bh / 2f);
            g2.dispose();
        }
    }

    /** The Horizon beam: a thin accent line along the bottom edge with a soft glow above it. */
    static void paintBeam(Graphics2D g2, int w, int h, float inset, float strength) {
        float x0 = w * inset, x1 = w * (1 - inset), y = h - 2.5f;
        Graphics2D g = (Graphics2D) g2.create();
        for (int i = 4; i >= 1; i--) {
            g.setColor(alpha(ACCENT, Math.round(26 * strength / i)));
            g.fill(rr(x0 - i * 2, y - i * 1.4f, (x1 - x0) + i * 4, 2 + i * 2.8f, 1 + i * 1.4f));
        }
        g.setPaint(new LinearGradientPaint(x0, 0, x1, 0, new float[]{0f, 0.5f, 1f},
                new Color[]{alpha(ACCENT, 0), alpha(ACCENT, Math.round(255 * strength)), alpha(ACCENT, 0)}));
        g.fill(rr(x0, y, x1 - x0, 2, 1));
        g.dispose();
    }

    /** Text link with an optional leading icon ("Open folder", "Changelog"). */
    static class Link extends Hover {
        final String text;
        final Icon icon;
        final Font linkFont;

        Link(String text, Icon icon, float size, Runnable action) {
            this.text = text;
            this.icon = icon;
            this.action = action;
            this.linkFont = font(REGULAR, size);
        }

        @Override public Dimension getPreferredSize() {
            return new Dimension(getFontMetrics(linkFont).stringWidth(text) + (icon != null ? icon.getIconWidth() + 9 : 0) + 2, 26);
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            Color c = hover ? TEXT : MUTED;
            int x = 0;
            if (icon != null) {
                Icon ic = icon instanceof Icons.Glyph ? ((Icons.Glyph) icon).tint(c) : icon;
                ic.paintIcon(this, g2, 0, (getHeight() - ic.getIconHeight()) / 2);
                x = ic.getIconWidth() + 9;
            }
            g2.setFont(linkFont);
            g2.setColor(c);
            textMid(g2, text, x, getHeight() / 2f);
            g2.dispose();
        }
    }

    /** Sidebar navigation row. */
    static class NavItem extends Hover {
        String text, trailing;
        Icon icon;
        boolean selected;
        Color dot;

        NavItem(String text, Icon icon, Runnable action) {
            this.text = text;
            this.icon = icon;
            this.action = action;
            setPreferredSize(new Dimension(180, 32));
        }

        void setSelected(boolean s) { selected = s; repaint(); }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth(), h = getHeight();
            if (selected || hover) {
                g2.setColor(selected ? (LIGHT ? PRIMARY_BG : alpha(ACCENT, 38)) : alpha(TEXT, 14));
                g2.fill(rr(0, 0, w, h, 8));
            }
            Color c = selected ? (LIGHT ? PRIMARY_FG : ACCENT_TEXT) : hover ? TEXT : TEXT_2;
            int x = 10;
            if (icon != null) {
                Icon ic = icon instanceof Icons.Glyph ? ((Icons.Glyph) icon).tint(selected ? c : MUTED) : icon;
                ic.paintIcon(this, g2, x, (h - ic.getIconHeight()) / 2);
                x += ic.getIconWidth() + 12;
            }
            g2.setFont(font(selected ? MEDIUM : REGULAR, 13.5f));
            g2.setColor(c);
            int right = w - 10;
            if (trailing != null) {
                g2.setFont(font(REGULAR, 12f));
                FontMetrics fm = g2.getFontMetrics();
                g2.setColor(FAINT);
                textMid(g2, trailing, right - fm.stringWidth(trailing), h / 2f);
                right -= fm.stringWidth(trailing) + 8;
                g2.setFont(font(selected ? MEDIUM : REGULAR, 13.5f));
                g2.setColor(c);
            }
            if (dot != null) {
                g2.setColor(dot);
                g2.fill(new Ellipse2D.Float(right - 6, h / 2f - 3, 6, 6));
                right -= 14;
            }
            textMid(g2, ellipsize(text, g2.getFontMetrics(), right - x), x, h / 2f);
            g2.dispose();
        }
    }

    /** Underlined tabs on a hairline, e.g. Mods | Modpacks | Resource Packs. */
    static class Tabs extends JComponent {
        final String[] items;
        int selected;
        IntConsumer onSelect;
        private int hover = -1;
        private final Font tabFont = font(MEDIUM, 13.5f);

        Tabs(String[] items, int selected, IntConsumer onSelect) {
            this.items = items;
            this.selected = selected;
            this.onSelect = onSelect;
            setPreferredSize(new Dimension(400, 38));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter m = new MouseAdapter() {
                @Override public void mouseMoved(MouseEvent e) { int h = at(e.getX()); if (h != hover) { hover = h; repaint(); } }
                @Override public void mouseExited(MouseEvent e) { hover = -1; repaint(); }
                @Override public void mouseClicked(MouseEvent e) {
                    int i = at(e.getX());
                    if (i >= 0 && i != Tabs.this.selected) {
                        Tabs.this.selected = i;
                        repaint();
                        if (Tabs.this.onSelect != null) Tabs.this.onSelect.accept(i);
                    }
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
        }

        private int at(int x) {
            FontMetrics fm = getFontMetrics(tabFont);
            int cx = 0;
            for (int i = 0; i < items.length; i++) {
                int w = fm.stringWidth(items[i]);
                if (x >= cx - 8 && x < cx + w + 12) return i;
                cx += w + 28;
            }
            return -1;
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int h = getHeight();
            g2.setColor(BORDER);
            g2.fillRect(0, h - 1, getWidth(), 1);
            g2.setFont(tabFont);
            FontMetrics fm = g2.getFontMetrics();
            int x = 0;
            for (int i = 0; i < items.length; i++) {
                int w = fm.stringWidth(items[i]);
                g2.setColor(i == selected ? TEXT : i == hover ? TEXT_2 : MUTED);
                textMid(g2, items[i], x, (h - 2) / 2f);
                if (i == selected) {
                    g2.setColor(TEXT);
                    g2.fillRect(x, h - 2, w, 2);
                }
                x += w + 28;
            }
            g2.dispose();
        }
    }

    /** iOS-style switch. */
    static class Toggle extends Hover {
        boolean on;
        Consumer<Boolean> onChange;

        Toggle(boolean on, Consumer<Boolean> onChange) {
            this.on = on;
            this.onChange = onChange;
            setPreferredSize(new Dimension(34, 20));
        }

        @Override void click(MouseEvent e) {
            on = !on;
            repaint();
            if (onChange != null) onChange.accept(on);
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = 34, h = 20, y = (getHeight() - h) / 2;
            g2.setColor(on ? ACCENT : hover ? BORDER_STRONG : BORDER);
            g2.fill(rr(0, y, w, h, h / 2.0));
            g2.setColor(on ? Color.WHITE : TEXT_2);
            float k = h - 6;
            g2.fill(new Ellipse2D.Float(on ? w - k - 3 : 3, y + 3, k, k));
            g2.dispose();
        }
    }

    // ------------------------------------------------------------------ inputs

    static class Field extends JTextField {
        String placeholder;
        Icon lead;

        Field(String text, String placeholder, Icon lead) {
            super(text);
            setUI(new BasicTextFieldUI());
            this.placeholder = placeholder;
            this.lead = lead;
            setOpaque(false);
            setFont(font(REGULAR, 13.5f));
            setForeground(TEXT);
            setCaretColor(TEXT);
            setSelectionColor(alpha(ACCENT, 80));
            setSelectedTextColor(TEXT);
            setBorder(new EmptyBorder(0, lead != null ? 34 : 12, 0, 12));
            setPreferredSize(new Dimension(240, 36));
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) { repaint(); }
                @Override public void focusLost(FocusEvent e) { repaint(); }
            });
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth(), h = getHeight();
            g2.setColor(SURFACE);
            g2.fill(rr(0, 0, w, h, 6));
            hairline(g2, 0, 0, w, h, 6, hasFocus() ? MUTED : BORDER);
            if (lead != null) {
                Icon ic = lead instanceof Icons.Glyph ? ((Icons.Glyph) lead).tint(MUTED) : lead;
                ic.paintIcon(this, g2, 12, (h - ic.getIconHeight()) / 2);
            }
            if (getText().isEmpty() && placeholder != null) {
                g2.setFont(getFont());
                g2.setColor(FAINT);
                textMid(g2, placeholder, getInsets().left, h / 2f);
            }
            g2.dispose();
            Graphics2D t = smooth(g);
            super.paintComponent(t);
            t.dispose();
        }
    }

    /** A dropdown that looks like a Field and opens a dark popup. */
    static class Select extends Hover {
        String[] items;
        int selected;
        IntConsumer onSelect;
        String prefix;

        Select(String prefix, String[] items, int selected, IntConsumer onSelect) {
            this.prefix = prefix;
            this.items = items;
            this.selected = selected;
            this.onSelect = onSelect;
        }

        void setItems(String[] items, int selected) { this.items = items; this.selected = selected; revalidate(); repaint(); }

        private String shown() { return items.length == 0 ? "" : items[Math.max(0, Math.min(selected, items.length - 1))]; }

        @Override public Dimension getPreferredSize() {
            if (isPreferredSizeSet()) return super.getPreferredSize();
            FontMetrics fm = getFontMetrics(font(REGULAR, 13.5f));
            int w = 12 + (prefix == null ? 0 : fm.stringWidth(prefix) + 6) + fm.stringWidth(shown()) + 34;
            return new Dimension(Math.max(120, w), 36);
        }

        @Override void click(MouseEvent e) {
            final JPopupMenu menu = popup();
            for (int i = 0; i < items.length; i++) {
                final int idx = i;
                MenuRow row = new MenuRow(items[i], i == selected, new Runnable() {
                    public void run() {
                        menu.setVisible(false);
                        selected = idx;
                        revalidate();
                        repaint();
                        if (onSelect != null) onSelect.accept(idx);
                    }
                });
                row.setPreferredSize(new Dimension(Math.max(getWidth() - 10, row.getPreferredSize().width), 30));
                menu.add(row);
            }
            menu.show(this, 0, getHeight() + 4);
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth(), h = getHeight();
            g2.setColor(hover ? SURFACE_2 : SURFACE);
            g2.fill(rr(0, 0, w, h, 6));
            hairline(g2, 0, 0, w, h, 6, hover ? BORDER_STRONG : BORDER);
            g2.setFont(font(REGULAR, 13.5f));
            int x = 12;
            if (prefix != null) {
                g2.setColor(MUTED);
                textMid(g2, prefix, x, h / 2f);
                x += g2.getFontMetrics().stringWidth(prefix) + 6;
            }
            g2.setColor(TEXT);
            textMid(g2, ellipsize(shown(), g2.getFontMetrics(), w - x - 30), x, h / 2f);
            Icons.CHEVRON_DOWN.tint(MUTED).paintIcon(this, g2, w - 26, (h - 14) / 2);
            g2.dispose();
        }
    }

    /** A rounded, padded menu in the launcher's palette (drawn inside the window, so the corners can be round). */
    static JPopupMenu popup() {
        final JPopupMenu menu = new JPopupMenu() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = smooth(g);
                int w = getWidth(), h = getHeight();
                g2.setColor(SURFACE_SOLID);
                g2.fill(rr(0, 0, w, h, 12));
                g2.setColor(BORDER_STRONG);
                g2.draw(rr(0.5f, 0.5f, w - 1, h - 1, 12));
                g2.dispose();
            }
        };
        menu.setUI(new BasicPopupMenuUI());
        menu.setOpaque(false);
        menu.setBackground(new Color(0, 0, 0, 0));
        menu.setLightWeightPopupEnabled(true);
        menu.setBorder(new EmptyBorder(6, 6, 6, 6));
        menu.setLayout(new BoxLayout(menu, BoxLayout.Y_AXIS));
        // Swing puts the menu in an opaque panel (inside the window) or an opaque window (when it pokes out),
        // which paints square corners behind the rounded card; make everything up to that window see-through
        menu.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {
            public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e) {
                SwingUtilities.invokeLater(new Runnable() { public void run() { clearPopupBackground(menu); } });
            }
            public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) {}
            public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) {}
        });
        return menu;
    }

    private static void clearPopupBackground(JComponent menu) {
        java.awt.Container c = menu.getParent();
        while (c != null && !(c instanceof java.awt.Window)) {
            if (c instanceof JComponent && !(c instanceof JRootPane) && !(c instanceof JLayeredPane)) {
                ((JComponent) c).setOpaque(false);
                c.setBackground(new Color(0, 0, 0, 0));
            }
            if (c instanceof JRootPane) break;
            c = c.getParent();
        }
        java.awt.Window w = SwingUtilities.getWindowAncestor(menu);
        // a heavyweight popup gets its own window: only that one is cleared, never the launcher window
        if (w != null && w.getType() == java.awt.Window.Type.POPUP && w instanceof RootPaneContainer) {
            try { w.setBackground(new Color(0, 0, 0, 0)); } catch (Exception ignored) {}   // needs per-pixel translucency
            JRootPane rp = ((RootPaneContainer) w).getRootPane();
            rp.setOpaque(false);
            ((JComponent) rp.getContentPane()).setOpaque(false);
        }
        menu.repaint();
    }

    /** A small caps heading inside a menu. */
    static JComponent menuLabel(final String text) {
        JComponent c = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = smooth(g);
                g2.setFont(font(SEMIBOLD, 10.5f));
                g2.setColor(MUTED);
                textMid(g2, text.toUpperCase(), 10, getHeight() / 2f + 1);
                g2.dispose();
            }
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, 26); }
        };
        c.setPreferredSize(new Dimension(getFontMetricsFor(font(SEMIBOLD, 10.5f)).stringWidth(text.toUpperCase()) + 40, 26));
        c.setAlignmentX(0f);
        return c;
    }

    /** A hairline between menu sections. */
    static JComponent menuDivider() {
        JComponent c = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(BORDER);
                g.fillRect(6, getHeight() / 2, getWidth() - 12, 1);
            }
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, 11); }
        };
        c.setPreferredSize(new Dimension(10, 11));
        c.setAlignmentX(0f);
        return c;
    }

    private static FontMetrics getFontMetricsFor(Font f) {
        return new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB).getGraphics().getFontMetrics(f);
    }

    static class MenuRow extends Hover {
        final String text;
        final boolean checked;
        String detail, badge;

        MenuRow(String text, boolean checked, Runnable action) {
            this.text = text;
            this.checked = checked;
            this.action = action;
            setAlignmentX(0f);
            measure();
        }

        /** Grey text after the name, and a small gold pill (e.g. "Recommended"). */
        MenuRow extra(String detail, String badge) { this.detail = detail; this.badge = badge; measure(); return this; }

        private void measure() {
            FontMetrics fm = getFontMetrics(font(MEDIUM, 13.5f));
            int w = fm.stringWidth(text) + 60;
            if (detail != null) w += getFontMetrics(font(REGULAR, 12.5f)).stringWidth(detail) + 12;
            if (badge != null) w += getFontMetrics(font(SEMIBOLD, 10.5f)).stringWidth(badge.toUpperCase()) + 26;
            setPreferredSize(new Dimension(Math.max(220, w), 34));
        }

        @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, 34); }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int h = getHeight();
            if (hover || checked) {
                g2.setColor(hover ? SURFACE_2 : new Color(SURFACE_2.getRed(), SURFACE_2.getGreen(), SURFACE_2.getBlue(), SURFACE_2.getAlpha() / 2));
                g2.fill(rr(0, 0, getWidth(), h, 8));
            }
            if (checked) {
                g2.setColor(GOLD);
                g2.fill(rr(4, 9, 3, h - 18, 2));
            }
            g2.setFont(font(MEDIUM, 13.5f));
            g2.setColor(hover || checked ? TEXT : TEXT_2);
            float x = 14;
            textMid(g2, text, x, h / 2f);
            x += g2.getFontMetrics().stringWidth(text) + 10;
            if (detail != null) {
                g2.setFont(font(REGULAR, 12.5f));
                g2.setColor(MUTED);
                textMid(g2, detail, x, h / 2f);
                x += g2.getFontMetrics().stringWidth(detail) + 10;
            }
            if (badge != null) {
                g2.setFont(font(SEMIBOLD, 10.5f));
                String b = badge.toUpperCase();
                int bw = g2.getFontMetrics().stringWidth(b) + 14;
                g2.setColor(new Color(GOLD.getRed(), GOLD.getGreen(), GOLD.getBlue(), 46));
                g2.fill(rr(x, h / 2f - 9, bw, 18, 9));
                g2.setColor(GOLD);
                textMid(g2, b, x + 7, h / 2f + 0.5f);
            }
            if (checked) Icons.CHECK.tint(GOLD).paintIcon(this, g2, getWidth() - 28, (h - 14) / 2);
            g2.dispose();
        }
    }

    // ------------------------------------------------------------------ containers

    /** Rounded surface with a hairline border. */
    static class Card extends JPanel {
        Color fill = SURFACE, stroke = BORDER;
        int radius = 8;

        Card(LayoutManager lm) {
            super(lm);
            setOpaque(false);
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            if (fill != null) {
                g2.setColor(fill);
                g2.fill(rr(0, 0, getWidth(), getHeight(), radius));
            }
            if (stroke != null) hairline(g2, 0, 0, getWidth(), getHeight(), radius, stroke);
            g2.dispose();
        }
    }

    static JScrollPane scroll(JComponent view) {
        JScrollPane sp = new JScrollPane(view, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(null);
        sp.setViewportBorder(null);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        JScrollBar bar = sp.getVerticalScrollBar();
        bar.setUI(new ThinScrollBar());
        bar.setOpaque(false);
        bar.setPreferredSize(new Dimension(10, 0));
        bar.setUnitIncrement(24);
        sp.setAlignmentX(0f);                              // in a menu, like its rows: another alignment pushes them all to the right
        return sp;
    }

    static final class ThinScrollBar extends BasicScrollBarUI {
        @Override protected void paintTrack(Graphics g, JComponent c, Rectangle r) {}

        @Override protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
            if (r.isEmpty()) return;
            Graphics2D g2 = smooth(g);
            g2.setColor(alpha(Color.WHITE, isDragging || isThumbRollover() ? 70 : 36));
            g2.fill(rr(r.x + 3, r.y + 2, 4, r.height - 4, 2));
            g2.dispose();
        }

        @Override protected JButton createDecreaseButton(int o) { return zero(); }
        @Override protected JButton createIncreaseButton(int o) { return zero(); }

        private static JButton zero() {
            JButton b = new JButton();
            b.setPreferredSize(new Dimension(0, 0));
            b.setMinimumSize(new Dimension(0, 0));
            b.setMaximumSize(new Dimension(0, 0));
            return b;
        }
    }

    static JTextArea console() {
        JTextArea a = new JTextArea();
        a.setUI(new BasicTextAreaUI());
        a.setEditable(false);
        a.setOpaque(false);
        a.setFont(mono(12f));
        a.setForeground(TEXT_2);
        a.setCaretColor(TEXT);
        a.setSelectionColor(alpha(ACCENT, 80));
        a.setSelectedTextColor(TEXT);
        a.setLineWrap(true);
        a.setWrapStyleWord(false);
        a.setBorder(new EmptyBorder(14, 16, 14, 16));
        return a;
    }

    // ------------------------------------------------------------------ avatars and artwork

    /** A deterministic pixel-art face generated from the player name (no network request). */
    static class Avatar extends JComponent {
        String name;

        Avatar(String name, int size) {
            this.name = name;
            setPreferredSize(new Dimension(size, size));
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int s = Math.min(getWidth(), getHeight());
            g2.clip(new Ellipse2D.Float(0, 0, s, s));
            Random r = new Random((name == null ? "" : name.toLowerCase(Locale.ROOT)).hashCode() * 31L + 7);
            Color[] skins = {new Color(0xF2C9A0), new Color(0xD9A47A), new Color(0xB97E55), new Color(0x8D5A3B), new Color(0x5E3B26)};
            Color[] hairs = {new Color(0x2B1D14), new Color(0x4A2F1C), new Color(0xD9B26F), new Color(0x8C3B23), new Color(0x1E1E22), new Color(0xA8A8B0)};
            Color[] eyes = {new Color(0x3C6EE0), new Color(0x2E8B57), new Color(0x5B3A1E), new Color(0x6B5BD6)};
            Color skin = skins[r.nextInt(skins.length)], hair = hairs[r.nextInt(hairs.length)], eye = eyes[r.nextInt(eyes.length)];
            Color bg = Color.getHSBColor(r.nextFloat(), 0.35f, 0.32f);
            float px = s / 8f;
            g2.setColor(bg);
            g2.fillRect(0, 0, s, s);
            // face 8x8 grid with a 1px margin of background around the head
            for (int y = 1; y < 8; y++) for (int x = 1; x < 7; x++) {
                Color c = skin;
                if (y <= 2) c = hair;
                if (y == 3 && (x == 1 || x == 6)) c = hair;
                if (y == 4 && (x == 2 || x == 5)) c = Color.WHITE;
                if (y == 4 && (x == 3 || x == 4)) c = skin;
                if (y == 4 && x == 2) c = eye;
                if (y == 4 && x == 5) c = eye;
                if (y == 6 && (x == 3 || x == 4)) c = mix(skin, Color.BLACK, 0.35f);
                if ((x + y) % 3 == 0 && c == skin) c = mix(skin, Color.BLACK, 0.06f);
                g2.setColor(c);
                g2.fill(new Rectangle2D.Float(x * px, y * px, px + 0.5f, px + 0.5f));
            }
            g2.dispose();
        }
    }

    /** The Sun Client mark: the sun half risen over the horizon, with its reflection. {@code c} colours the lines. */
    static void paintLogo(Graphics2D g2, float x, float y, float size, Color c) {
        Graphics2D g = (Graphics2D) g2.create();
        g.translate(x, y);
        g.scale(size / 24f, size / 24f);
        Shape clip = g.getClip();
        g.clip(new Rectangle2D.Float(0, 0, 24, 14.2f));
        g.setPaint(new GradientPaint(0, 6, SUN_A, 0, 14, SUN_B));
        g.fill(new Ellipse2D.Float(5, 7, 14, 14));
        g.setClip(clip);
        g.setColor(c);
        g.fill(rr(1.5, 14.6, 21, 1.9, 0.95));
        g.setColor(alpha(c, 150));
        g.fill(rr(6, 18.2, 12, 1.5, 0.75));
        g.setColor(alpha(c, 80));
        g.fill(rr(9, 21.2, 6, 1.4, 0.7));
        g.dispose();
    }

    // ------------------------------------------------------------------ images

    /** Async, disk-cached image loader for Modrinth icons. Converts WebP with sips (macOS) or the WPF decoder (Windows). */
    static final class Images {
        private static final ExecutorService POOL = Executors.newFixedThreadPool(4, new ThreadFactory() {
            public Thread newThread(Runnable r) { Thread t = new Thread(r, "sun-images"); t.setDaemon(true); return t; }
        });
        private static final Map<String, BufferedImage> MEM = new ConcurrentHashMap<String, BufferedImage>();
        private static final Set<String> PENDING = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
        static File cacheDir;

        private Images() {}

        /** Returns the image scaled to {@code px} device pixels, or null while it loads (then repaints {@code c}). */
        static BufferedImage get(final String url, final int px, final Component c) {
            if (url == null || url.isEmpty()) return null;
            final String key = url + "@" + px;
            BufferedImage img = MEM.get(key);
            if (img != null || !PENDING.add(key)) return img;
            POOL.submit(new Runnable() {
                public void run() {
                    try {
                        BufferedImage src = load(url);
                        if (src != null) MEM.put(key, cover(src, px, px));
                    } catch (Exception ignored) {
                    } finally {
                        SwingUtilities.invokeLater(new Runnable() { public void run() { if (c != null) c.repaint(); } });
                    }
                }
            });
            return null;
        }

        /** Like get, but cropped to fill a w×h box (project banners). */
        static BufferedImage get(final String url, final int w, final int h, final Component c) {
            if (url == null || url.isEmpty() || w <= 0 || h <= 0) return null;
            final String key = url + "@" + w + "x" + h;
            BufferedImage img = MEM.get(key);
            if (img != null || !PENDING.add(key)) return img;
            POOL.submit(new Runnable() {
                public void run() {
                    try {
                        BufferedImage src = load(url);
                        if (src != null) MEM.put(key, cover(src, w, h));
                    } catch (Exception ignored) {
                    } finally {
                        SwingUtilities.invokeLater(new Runnable() { public void run() { if (c != null) c.repaint(); } });
                    }
                }
            });
            return null;
        }

        static BufferedImage load(String url) throws Exception {
            File dir = new File(cacheDir, "icons");
            dir.mkdirs();
            String name = Integer.toHexString(url.hashCode()) + "-" + Integer.toHexString(url.length());
            File png = new File(dir, name + ".png");
            if (png.isFile()) return ImageIO.read(png);
            File raw = new File(dir, name + ".src");
            Http.download(url, raw, null);
            BufferedImage img = ImageIO.read(raw);
            if (img == null && Platform.isMac()) {
                Process p = new ProcessBuilder("/usr/bin/sips", "-s", "format", "png", raw.getAbsolutePath(), "--out", png.getAbsolutePath())
                        .redirectErrorStream(true).start();
                Http.copy(p.getInputStream(), new java.io.ByteArrayOutputStream());
                p.waitFor();
                raw.delete();
                return png.isFile() ? ImageIO.read(png) : null;
            }
            if (img == null && Platform.isWindows() && webpToPng(raw, png)) {
                raw.delete();
                return ImageIO.read(png);
            }
            if (img != null) { ImageIO.write(img, "png", png); raw.delete(); }
            return img;
        }

        /** Windows: WebP through WPF's decoder (the system WebP codec, built into Windows 10 1809+ / 11). */
        private static final java.util.concurrent.Semaphore PS = new java.util.concurrent.Semaphore(2);

        static boolean webpToPng(File in, File out) {
            String script = "Add-Type -AssemblyName PresentationCore;"
                    + "$f=[IO.File]::OpenRead($env:SUN_IN);"
                    + "try{$d=[Windows.Media.Imaging.BitmapDecoder]::Create($f,'None','OnLoad')}finally{$f.Close()};"
                    + "$e=New-Object Windows.Media.Imaging.PngBitmapEncoder;$e.Frames.Add($d.Frames[0]);"
                    + "$o=[IO.File]::Create($env:SUN_OUT);try{$e.Save($o)}finally{$o.Close()}";
            try {
                PS.acquire();
                try {
                    ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command", script)
                            .redirectErrorStream(true);
                    pb.environment().put("SUN_IN", in.getAbsolutePath());
                    pb.environment().put("SUN_OUT", out.getAbsolutePath());
                    Process p = pb.start();
                    Http.copy(p.getInputStream(), new java.io.ByteArrayOutputStream());
                    return p.waitFor() == 0 && out.isFile() && out.length() > 0;
                } finally {
                    PS.release();
                }
            } catch (Exception e) {
                return false;
            }
        }

        /** Crops to fill w×h and scales with repeated halving for a clean downscale. */
        static BufferedImage cover(BufferedImage src, int w, int h) {
            double scale = Math.max(w / (double) src.getWidth(), h / (double) src.getHeight());
            int cw = (int) Math.round(w / scale), ch = (int) Math.round(h / scale);
            BufferedImage img = src.getSubimage((src.getWidth() - cw) / 2, (src.getHeight() - ch) / 2, cw, ch);
            int curW = cw, curH = ch;
            while (curW / 2 >= w && curH / 2 >= h) {
                curW /= 2;
                curH /= 2;
                img = resize(img, curW, curH);
            }
            return resize(img, w, h);
        }

        static BufferedImage resize(BufferedImage src, int w, int h) {
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, w, h, null);
            g.dispose();
            return out;
        }

        /** Soft blur by scaling down and back up with bilinear filtering. */
        static BufferedImage blur(BufferedImage src, int passes) {
            BufferedImage img = src;
            int w = src.getWidth(), h = src.getHeight();
            for (int i = 0; i < passes; i++) img = resize(img, Math.max(4, w >> (i + 1)), Math.max(4, h >> (i + 1)));
            for (int i = passes - 1; i >= 0; i--) img = resize(img, Math.max(4, w >> i), Math.max(4, h >> i));
            return img;
        }
    }

    /** Draws an image into a rounded rect at device resolution. */
    static void drawRounded(Graphics2D g2, Image img, float x, float y, float w, float h, float r) {
        Shape old = g2.getClip();
        g2.clip(rr(x, y, w, h, r));
        g2.drawImage(img, Math.round(x), Math.round(y), Math.round(w), Math.round(h), null);
        g2.setClip(old);
    }

    /** An off-screen image for {@code c} at device resolution (w x h logical px), cheap to blit. */
    static BufferedImage layer(Component c, int w, int h, boolean alpha) {
        double s = scale(c);
        GraphicsConfiguration gc = c.getGraphicsConfiguration();
        int iw = Math.max(1, (int) Math.ceil(w * s)), ih = Math.max(1, (int) Math.ceil(h * s));
        BufferedImage img = gc != null ? gc.createCompatibleImage(iw, ih, alpha ? Transparency.TRANSLUCENT : Transparency.OPAQUE)
                : new BufferedImage(iw, ih, alpha ? BufferedImage.TYPE_INT_ARGB_PRE : BufferedImage.TYPE_INT_RGB);
        return img;
    }

    /** Graphics for a {@link #layer}, scaled so you draw in logical px. */
    static Graphics2D layerGraphics(BufferedImage img, Component c) {
        Graphics2D g = smooth(img.getGraphics());
        double s = scale(c);
        g.scale(s, s);
        return g;
    }

    /** Draws a layer 1:1 onto device pixels at logical (x, y), snapped to whole device pixels. */
    static void blit(Graphics2D g2, BufferedImage img, double x, double y) {
        AffineTransform t = g2.getTransform();
        double sx = t.getScaleX(), sy = t.getScaleY();
        double dx = Math.round(t.getTranslateX() + x * sx), dy = Math.round(t.getTranslateY() + y * sy);
        g2.setTransform(AffineTransform.getTranslateInstance(dx, dy));
        g2.drawImage(img, 0, 0, null);
        g2.setTransform(t);
    }

    /** Device pixels per logical px: 2 on Retina, 1.25 / 1.5 / 1.75 with Windows display scaling, 1 on a plain screen. */
    /** Screenshot mode (Shots) paints at 2x whatever the screen is: layers must match. 0 = the screen's own scale. */
    static volatile double forcedScale = 0;

    static double scale(Component c) {
        if (forcedScale > 0) return forcedScale;
        try {
            GraphicsConfiguration gc = c.getGraphicsConfiguration();
            if (gc != null) return Math.max(1, gc.getDefaultTransform().getScaleX());
        } catch (Throwable ignored) {}
        return 2; // not on screen yet: assume Retina; downscaled icons still look sharp on 1x
    }

    /** {@code n} logical px in whole device pixels (icon sizes). */
    static int px(Component c, int n) { return (int) Math.ceil(n * scale(c)); }

    /** Placeholder tile with the first letter, for projects without an icon. */
    static void paintInitial(Graphics2D g2, String title, float x, float y, float size, float r) {
        String t = title == null || title.isEmpty() ? "?" : title.substring(0, 1).toUpperCase(Locale.ROOT);
        Random rnd = new Random(title == null ? 0 : title.hashCode());
        g2.setColor(Color.getHSBColor(rnd.nextFloat(), 0.25f, 0.22f));
        g2.fill(rr(x, y, size, size, r));
        g2.setColor(TEXT_2);
        g2.setFont(font(SEMIBOLD, size * 0.42f));
        textCentered(g2, t, x + size / 2f, y + size / 2f);
    }
}
