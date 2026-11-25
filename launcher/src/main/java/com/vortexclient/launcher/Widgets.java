package com.vortexclient.launcher;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Rows, cards and dialogs shared by the pages. */
final class Widgets {
    private Widgets() {}

    // ------------------------------------------------------------------ Modrinth project row

    static final class ProjectRow extends JPanel {
        private final LauncherWindow app;
        final Modrinth.Project p;
        private final Supplier<Instance> target;
        private final Ui.Button action;
        private boolean hover, working, failed;
        private static final java.util.Set<String> LOADERS = new java.util.HashSet<String>(java.util.Arrays.asList(
                "forge", "neoforge", "fabric", "quilt", "babric", "legacy-fabric", "liteloader", "rift", "minecraft", "modloader", "bukkit", "paper", "spigot"));

        ProjectRow(LauncherWindow app, Modrinth.Project p, Supplier<Instance> target) {
            super(null);
            this.app = app;
            this.p = p;
            this.target = target;
            setOpaque(false);
            setPreferredSize(new Dimension(600, 86));
            action = new Ui.Button("Install", Icons.DOWNLOAD.size(14), Ui.Button.SECONDARY, 32, null);
            action.action = new Runnable() { public void run() { onAction(); } };
            add(action);
            MouseAdapter m = new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
                @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) ProjectRow.this.app.browseUrl(ProjectRow.this.p.url()); }
            };
            addMouseListener(m);
            setToolTipText("Double-click to open on Modrinth");
            update();
        }

        boolean installed() {
            Instance in = target.get();
            return p.kind != Modrinth.Kind.MODPACK && in != null && in.has(p.id);
        }

        void update() {
            if (working) {
                action.setText(p.kind == Modrinth.Kind.MODPACK ? "Creating instance…" : "Installing…");
                action.kind = Ui.Button.SECONDARY;
                action.icon = null;
                action.setEnabled(false);
            } else if (installed()) {
                action.setText("Installed");
                action.kind = Ui.Button.GHOST;
                action.icon = Icons.CHECK.size(14);
                action.setEnabled(true);
            } else {
                action.setText(failed ? "Retry" : p.kind == Modrinth.Kind.MODPACK ? "Install pack" : "Install");
                action.kind = Ui.Button.SECONDARY;
                action.icon = Icons.DOWNLOAD.size(14);
                action.setEnabled(true);
            }
            doLayout();
            repaint();
        }

        private void onAction() {
            final Instance in = target.get();
            if (installed()) {
                final JPopupMenu menu = Ui.popup();
                menu.add(new Ui.MenuRow("Update to latest", false, new Runnable() { public void run() { menu.setVisible(false); install(in); } }));
                menu.add(new Ui.MenuRow("Remove from " + in.name, false, new Runnable() {
                    public void run() {
                        menu.setVisible(false);
                        Modrinth.uninstall(in, p.id);
                        app.log.line("Removed " + p.title + " from " + in.name + ".");
                        app.refresh();
                    }
                }));
                menu.show(action, 0, action.getHeight() + 4);
                return;
            }
            install(in);
        }

        private void install(final Instance in) {
            working = true;
            failed = false;
            update();
            final Instance[] created = new Instance[1];
            app.job(new LauncherWindow.Job() {
                public void run() throws Exception {
                    if (p.kind == Modrinth.Kind.MODPACK) created[0] = p.curseforge()
                            ? CurseForge.installModpack(p, app.instances, app.paths, app.log)
                            : Modrinth.installModpack(p, app.instances, app.paths, app.log);
                    else if (p.curseforge()) CurseForge.install(p, in, app.log);
                    else Modrinth.install(p, in, app.log);
                }
            }, new Consumer<Exception>() {
                public void accept(Exception err) {
                    working = false;
                    failed = err != null;
                    if (err != null) {
                        app.setStatus("Couldn't install " + p.title + ": " + err.getMessage(), Ui.RED);
                    } else if (created[0] != null) {
                        app.setStatus(p.title + " is ready as a new instance.", Ui.ACCENT);
                        app.openInstance(created[0]);
                    } else {
                        app.setStatus(p.title + " installed into " + in.name + ".", Ui.ACCENT);
                        app.refresh();
                    }
                    update();
                }
            });
        }

        @Override public void doLayout() {
            Dimension d = action.getPreferredSize();
            action.setBounds(getWidth() - d.width - 12, (getHeight() - d.height) / 2, d.width, d.height);
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int w = getWidth(), h = getHeight();
            if (hover) {
                g2.setColor(Ui.alpha(Color.WHITE, 6));
                g2.fill(Ui.rr(0, 4, w, h - 8, 8));
            }
            g2.setColor(Ui.BORDER);
            g2.fillRect(0, h - 1, w, 1);
            int icon = 52, ix = 12, iy = (h - icon) / 2;
            BufferedImage img = Ui.Images.get(p.iconUrl, icon * Ui.scale(this), this);
            if (img != null) Ui.drawRounded(g2, img, ix, iy, icon, icon, 10);
            else Ui.paintInitial(g2, p.title, ix, iy, icon, 10);
            Ui.hairline(g2, ix, iy, icon, icon, 10, Ui.alpha(Color.WHITE, 18));

            int x = ix + icon + 16, right = action.getX() - 24;
            g2.setFont(Ui.font(Ui.SEMIBOLD, 15f));
            g2.setColor(Ui.TEXT);
            FontMetrics fm = g2.getFontMetrics();
            String title = Ui.ellipsize(p.title, fm, right - x - 80);
            g2.drawString(title, x, 30);
            int tx = x + fm.stringWidth(title) + 8;
            if (p.author != null) {
                g2.setFont(Ui.font(Ui.REGULAR, 13f));
                g2.setColor(Ui.MUTED);
                g2.drawString(Ui.ellipsize("by " + p.author, g2.getFontMetrics(), Math.max(0, right - tx)), tx, 30);
            }
            g2.setFont(Ui.font(Ui.REGULAR, 13.5f));
            g2.setColor(Ui.TEXT_2);
            g2.drawString(Ui.ellipsize(p.description, g2.getFontMetrics(), right - x), x, 51);

            g2.setFont(Ui.font(Ui.REGULAR, 12f));
            g2.setColor(Ui.MUTED);
            int mx = x;
            Icons.DOWNLOAD.size(12).tint(Ui.MUTED).paintIcon(this, g2, mx, 61);
            mx += 17;
            String dl = Modrinth.compact(p.downloads);
            g2.drawString(dl, mx, 71);
            mx += g2.getFontMetrics().stringWidth(dl) + 14;
            Icons.HEART.size(12).tint(Ui.MUTED).paintIcon(this, g2, mx, 61);
            mx += 17;
            String fl = Modrinth.compact(p.follows);
            g2.drawString(fl, mx, 71);
            mx += g2.getFontMetrics().stringWidth(fl) + 14;
            StringBuilder cats = new StringBuilder();
            for (String c : p.categories) {
                if (LOADERS.contains(c)) continue;
                if (cats.length() > 0) cats.append("  ·  ");
                cats.append(Character.toUpperCase(c.charAt(0))).append(c.substring(1));
            }
            g2.setColor(Ui.FAINT);
            g2.drawString(Ui.ellipsize(cats.toString(), g2.getFontMetrics(), Math.max(0, right - mx)), mx, 71);
            g2.dispose();
        }
    }

    // ------------------------------------------------------------------ installed file row

    static final class FileRow extends JPanel {
        private final String title, subtitle, iconUrl;
        private final boolean vortexMark;
        private final Ui.Toggle toggle;
        private final Ui.Button remove;
        private boolean hover;

        FileRow(String title, String subtitle, String iconUrl, boolean vortexMark, boolean enabled,
                Consumer<Boolean> onToggle, Runnable onRemove) {
            super(null);
            this.title = title;
            this.subtitle = subtitle;
            this.iconUrl = iconUrl;
            this.vortexMark = vortexMark;
            setOpaque(false);
            setPreferredSize(new Dimension(600, 64));
            toggle = new Ui.Toggle(enabled, onToggle);
            toggle.setToolTipText(enabled ? "Enabled" : "Disabled");
            add(toggle);
            remove = new Ui.Button("", Icons.TRASH.size(15), Ui.Button.GHOST, 30, onRemove);
            remove.setToolTipText("Move to Trash");
            remove.setVisible(onRemove != null);
            add(remove);
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
            });
        }

        @Override public void doLayout() {
            int h = getHeight(), x = getWidth() - 12;
            x -= 30;
            remove.setBounds(x, (h - 30) / 2, 30, 30);
            x -= 46;
            toggle.setBounds(x, (h - 20) / 2, 34, 20);
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int w = getWidth(), h = getHeight();
            if (hover) {
                g2.setColor(Ui.alpha(Color.WHITE, 6));
                g2.fill(Ui.rr(0, 3, w, h - 6, 8));
            }
            g2.setColor(Ui.BORDER);
            g2.fillRect(0, h - 1, w, 1);
            int s = 38, ix = 12, iy = (h - s) / 2;
            if (vortexMark) {
                g2.setColor(Ui.LIGHT ? Ui.PRIMARY_BG : new Color(0x18181B));
                g2.fill(Ui.rr(ix, iy, s, s, 8));
                Ui.paintLogo(g2, ix + 9, iy + 9, 20, Ui.TEXT);
            } else {
                BufferedImage img = Ui.Images.get(iconUrl, s * Ui.scale(this), this);
                if (img != null) Ui.drawRounded(g2, img, ix, iy, s, s, 8);
                else Ui.paintInitial(g2, title, ix, iy, s, 8);
            }
            Ui.hairline(g2, ix, iy, s, s, 8, Ui.alpha(Color.WHITE, 18));
            int x = ix + s + 14, right = toggle.getX() - 20;
            boolean on = toggle.on;
            g2.setFont(Ui.font(Ui.MEDIUM, 14f));
            g2.setColor(on ? Ui.TEXT : Ui.MUTED);
            g2.drawString(Ui.ellipsize(title, g2.getFontMetrics(), right - x), x, h / 2 - 3);
            g2.setFont(Ui.font(Ui.REGULAR, 12.5f));
            g2.setColor(Ui.MUTED);
            g2.drawString(Ui.ellipsize(subtitle, g2.getFontMetrics(), right - x), x, h / 2 + 15);
            g2.dispose();
        }
    }

    // ------------------------------------------------------------------ instance cards

    static final class InstanceCard extends Ui.Hover {
        private final LauncherWindow app;
        private final Instance in;

        InstanceCard(LauncherWindow app, Instance in) {
            this.app = app;
            this.in = in;
            setToolTipText(in.recommended
                    ? "Recommended for max FPS: OptiFine, Entity Culling, Phosphor and competitive video settings. Click to select · double-click to manage"
                    : "Click to select · double-click to manage");
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    if (e.getClickCount() == 2) InstanceCard.this.app.openInstance(InstanceCard.this.in);
                }
            });
            action = new Runnable() { public void run() { InstanceCard.this.app.select(InstanceCard.this.in); } };
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int w = getWidth(), h = getHeight(), coverH = h - 62;
            boolean sel = in.id.equals(app.settings.selectedInstance);
            g2.setColor(Ui.SURFACE);
            g2.fill(Ui.rr(0, 0, w, h, 10));
            Shape clip = g2.getClip();
            g2.clip(Ui.rr(0, 0, w, h, 10));
            BufferedImage cover = app.coverFor(in.id);
            if (cover != null) {
                double s = Math.max(w / (double) cover.getWidth(), coverH / (double) cover.getHeight());
                int iw = (int) (cover.getWidth() * s), ih = (int) (cover.getHeight() * s);
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, hover ? 0.85f : 0.7f));
                g2.drawImage(cover, (w - iw) / 2, (coverH - ih) / 2, iw, ih, null);
                g2.setComposite(AlphaComposite.SrcOver);
                g2.setPaint(new GradientPaint(0, coverH * 0.3f, Ui.alpha(Ui.SURFACE, 0), 0, coverH, Ui.SURFACE));
                g2.fillRect(0, 0, w, coverH + 1);
            }
            g2.setClip(clip);
            int s = 40, ix = 16, iy = coverH - s / 2 - 6;
            if (!in.iconUrl.isEmpty()) {
                BufferedImage img = Ui.Images.get(in.iconUrl, s * Ui.scale(this), this);
                if (img != null) Ui.drawRounded(g2, img, ix, iy, s, s, 9);
                else Ui.paintInitial(g2, in.name, ix, iy, s, 9);
            } else {
                g2.setColor(Ui.LIGHT ? Ui.PRIMARY_BG : new Color(0x18181B));
                g2.fill(Ui.rr(ix, iy, s, s, 9));
                Ui.paintLogo(g2, ix + 10, iy + 10, 20, Ui.TEXT);
            }
            Ui.hairline(g2, ix, iy, s, s, 9, Ui.alpha(Color.WHITE, 30));
            g2.setFont(Ui.font(Ui.SEMIBOLD, 14.5f));
            g2.setColor(Ui.TEXT);
            g2.drawString(Ui.ellipsize(in.name, g2.getFontMetrics(), w - 32), 16, h - 30);
            g2.setFont(Ui.font(Ui.REGULAR, 12.5f));
            g2.setColor(Ui.MUTED);
            g2.drawString(Ui.ellipsize(in.modCount() + " mods  ·  " + Ui.relativeTime(in.lastPlayed), g2.getFontMetrics(), w - 32), 16, h - 12);
            if (in.recommended) {                       // "MAX FPS · RECOMMENDED" badge, top left
                g2.setFont(Ui.font(Ui.BOLD, 10f));
                String badge = "MAX FPS · RECOMMENDED";
                int bw = g2.getFontMetrics().stringWidth(badge) + 16;
                g2.setColor(Ui.alpha(Ui.ACCENT, 46));
                g2.fill(Ui.rr(12, 12, bw, 20, 10));
                g2.setColor(Ui.ACCENT);
                g2.drawString(badge, 20, 26);
            }
            if (sel) {
                g2.setColor(Ui.ACCENT);
                g2.setStroke(new BasicStroke(1.6f));
                g2.draw(Ui.rr(0.8, 0.8, w - 1.6, h - 1.6, 9.5));
                g2.fill(new Ellipse2D.Float(w - 22, 14, 8, 8));
            } else {
                Ui.hairline(g2, 0, 0, w, h, 10, hover ? Ui.BORDER_STRONG : Ui.BORDER);
            }
            g2.dispose();
        }
    }

    /** Dashed "+" tile for creating an instance. */
    static final class NewCard extends Ui.Hover {
        NewCard(Runnable action) {
            this.action = action;
            setToolTipText("New instance");
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int w = getWidth(), h = getHeight();
            if (hover) {
                g2.setColor(Ui.alpha(Color.WHITE, 5));
                g2.fill(Ui.rr(0, 0, w, h, 10));
            }
            g2.setColor(hover ? Ui.MUTED : Ui.BORDER_STRONG);
            g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f, new float[]{6f, 5f}, 0f));
            g2.draw(Ui.rr(0.6, 0.6, w - 1.2, h - 1.2, 10));
            Icons.PLUS.size(22).tint(hover ? Ui.TEXT : Ui.MUTED).paintIcon(this, g2, w / 2 - 11, h / 2 - 22);
            g2.setFont(Ui.font(Ui.MEDIUM, 13f));
            g2.setColor(hover ? Ui.TEXT : Ui.MUTED);
            Ui.textCentered(g2, "New instance", w / 2f, h / 2f + 16);
            g2.dispose();
        }
    }

    // ------------------------------------------------------------------ section header

    static JComponent header(String title, JComponent right) {
        Ui.Row r = new Ui.Row(12);
        r.add(Ui.flex(Ui.label(title, Ui.SEMIBOLD, 16f, Ui.TEXT)));
        if (right != null) r.add(right);
        return r;
    }

    static JComponent empty(String text) {
        JLabel l = Ui.label(text, Ui.REGULAR, 13.5f, Ui.MUTED);
        l.setBorder(new EmptyBorder(18, 12, 18, 12));
        return l;
    }
}

/** Small modal dialogs in the launcher's style. */
final class Dialogs {
    private Dialogs() {}

    static String prompt(Frame owner, String title, String message, String initial, String ok) {
        Object r = show(owner, title, message, initial, ok, false);
        return r instanceof String ? (String) r : null;
    }

    static boolean confirm(Frame owner, String title, String message, String ok) {
        return Boolean.TRUE.equals(show(owner, title, message, null, ok, true));
    }

    private static Object show(Frame owner, String title, String message, String initial, String ok, boolean danger) {
        final JDialog d = new JDialog(owner, true);
        d.setUndecorated(true);
        d.setBackground(new Color(0, 0, 0, 0));
        final Object[] result = new Object[1];

        Ui.Card card = new Ui.Card(new BorderLayout());
        card.fill = Ui.SURFACE;
        card.stroke = Ui.BORDER_STRONG;
        card.radius = 12;
        Ui.Col col = new Ui.Col(0, 22, 24, 20, 24);
        col.add(Ui.label(title, Ui.BOLD, 18f, Ui.TEXT));
        col.add(Ui.gap(8));
        col.add(new Ui.Para(message, Ui.font(Ui.REGULAR, 13.5f), Ui.MUTED, 0, 372));
        final Ui.Field field = initial != null ? new Ui.Field(initial, "", null) : null;
        if (field != null) {
            col.add(Ui.gap(16));
            col.add(field);
            field.selectAll();
        }
        col.add(Ui.gap(20));
        final Runnable accept = new Runnable() {
            public void run() {
                if (field != null) {
                    if (field.getText().trim().isEmpty()) return;
                    result[0] = field.getText().trim();
                } else {
                    result[0] = Boolean.TRUE;
                }
                d.dispose();
            }
        };
        Ui.Row buttons = new Ui.Row(8);
        buttons.add(Ui.flex(Ui.space(1, 1)));
        buttons.add(new Ui.Button("Cancel", null, Ui.Button.GHOST, 34, new Runnable() { public void run() { d.dispose(); } }));
        buttons.add(new Ui.Button(ok, null, danger ? Ui.Button.DANGER : Ui.Button.PRIMARY, 34, accept));
        col.add(buttons);
        card.add(col);
        d.setContentPane(card);
        if (field != null) field.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { accept.run(); } });
        card.registerKeyboardAction(new ActionListener() { public void actionPerformed(ActionEvent e) { d.dispose(); } },
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        if (field == null) {
            card.registerKeyboardAction(new ActionListener() { public void actionPerformed(ActionEvent e) { accept.run(); } },
                    KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        }
        d.setSize(420, 10);
        col.setSize(420, 10);
        d.setSize(420, col.getPreferredSize().height);
        d.setLocationRelativeTo(owner);
        d.setVisible(true);
        return result[0];
    }
}
