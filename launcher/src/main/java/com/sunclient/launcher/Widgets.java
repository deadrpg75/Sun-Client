package com.sunclient.launcher;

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

    // ------------------------------------------------------------------ version picker

    /**
     * A scrolling menu of the versions that run on {@code v}, newest first: the newest release is marked Latest,
     * the installed one Installed, betas and alphas say so. Picking one calls {@code pick}.
     */
    static void versionMenu(Component anchor, Modrinth.Project p, GameVersion v, java.util.List<Modrinth.Version> versions,
                            String installedId, final Consumer<Modrinth.Version> pick) {
        final JPopupMenu menu = Ui.popup();
        String loader = p.kind == Modrinth.Kind.MOD || p.kind == Modrinth.Kind.MODPACK ? "  ·  " + v.loader : "";
        menu.add(Ui.menuLabel(p.title + " for " + v.id + loader));
        if (versions.isEmpty()) {
            menu.add(new Ui.MenuRow("No versions for " + v.id + loader, false, null));
        } else {
            JPanel list = new JPanel();
            list.setOpaque(false);
            list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
            boolean latestMarked = false;
            int width = 300;
            for (final Modrinth.Version ver : versions) {
                boolean installed = ver.id.equals(installedId);
                String badge = installed ? "Installed" : null;
                if (!latestMarked && "release".equals(ver.type)) { latestMarked = true; if (badge == null) badge = "Latest"; }
                String detail = (ver.typeLabel().isEmpty() ? "" : ver.typeLabel() + "  ·  ") + ver.date;
                Ui.MenuRow row = new Ui.MenuRow(ver.name == null ? ver.id : ver.name, installed, new Runnable() {
                    public void run() { menu.setVisible(false); pick.accept(ver); }
                }).extra(detail, badge);
                width = Math.max(width, row.getPreferredSize().width);
                list.add(row);
            }
            width = Math.min(520, width + 14);
            JScrollPane sp = Ui.scroll(list);
            sp.setAlignmentX(0f);
            int h = Math.min(versions.size() * 34, 34 * 9);
            sp.setPreferredSize(new Dimension(width, h));
            sp.setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
            menu.add(sp);
        }
        menu.pack();
        Dimension d = menu.getPreferredSize();
        menu.setPopupSize(d.width, d.height);
        menu.show(anchor, anchor.getWidth() - d.width, anchor.getHeight() + 4);
    }

    /** Every Minecraft release from Mojang's manifest (like the vanilla launcher); Solar versions are marked. */
    static void minecraftVersionMenu(Component anchor, java.util.List<VersionManifest.Entry> releases, String current,
                                     final Consumer<String> pick) {
        final JPopupMenu menu = Ui.popup();
        menu.add(Ui.menuLabel("Minecraft versions"));
        JPanel list = new JPanel();
        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        int width = 280;
        for (final VersionManifest.Entry e : releases) {
            boolean solar = GameVersion.of(e.id).solar();
            String date = e.released != null && e.released.length() >= 10 ? e.released.substring(0, 10) : "";
            Ui.MenuRow row = new Ui.MenuRow(e.id, e.id.equals(current), new Runnable() {
                public void run() { menu.setVisible(false); pick.accept(e.id); }
            }).extra(solar ? "Solar mods  ·  " + date : "Vanilla  ·  " + date, solar ? "Solar" : null);
            width = Math.max(width, row.getPreferredSize().width);
            list.add(row);
        }
        JScrollPane sp = Ui.scroll(list);
        sp.setAlignmentX(0f);
        int h = Math.min(releases.size() * 34, 34 * 10);
        sp.setPreferredSize(new Dimension(Math.min(480, width + 14), h));
        sp.setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
        menu.add(sp);
        menu.pack();
        Dimension d = menu.getPreferredSize();
        menu.setPopupSize(d.width, d.height);
        menu.show(anchor, anchor.getWidth() - d.width, anchor.getHeight() + 4);
    }

    // ------------------------------------------------------------------ Modrinth project row

    static final class ProjectRow extends JPanel {
        private final LauncherWindow app;
        final Modrinth.Project p;
        private final Supplier<Instance> target;
        private final Ui.Button action, pick;
        private boolean hover, working, failed, loadingVersions;
        private static final java.util.Set<String> LOADERS = new java.util.HashSet<String>(java.util.Arrays.asList(
                "forge", "neoforge", "fabric", "quilt", "babric", "legacy-fabric", "liteloader", "rift", "minecraft", "modloader", "bukkit", "paper", "spigot"));

        ProjectRow(LauncherWindow app, Modrinth.Project p, Supplier<Instance> target) {
            super(null);
            this.app = app;
            this.p = p;
            this.target = target;
            setOpaque(false);
            setPreferredSize(new Dimension(CARD_W, CARD_H));
            action = new Ui.Button("Install", Icons.DOWNLOAD.size(14), Ui.Button.SECONDARY, 32, null);
            action.action = new Runnable() { public void run() { onAction(); } };
            add(action);
            // ▾: pick a version instead of the newest (when two mods need matching versions)
            pick = new Ui.Button("", Icons.CHEVRON_DOWN.size(14), Ui.Button.SECONDARY, 32, null);
            pick.action = new Runnable() { public void run() { chooseVersion(); } };
            pick.setToolTipText("Choose a version");
            add(pick);
            MouseAdapter m = new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
                @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) ProjectRow.this.app.browseUrl(ProjectRow.this.p.url()); }
            };
            addMouseListener(m);
            setToolTipText(p.curseforge() ? "Double-click to open on CurseForge" : "Double-click to open on Modrinth");
            update();
        }

        boolean installed() {
            Instance in = target.get();
            return p.kind != Modrinth.Kind.MODPACK && in != null && in.has(p.id);
        }

        void update() {
            pick.setEnabled(!working && !loadingVersions);
            pick.setVisible(!installed());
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
                Instance.Content have = in.content.get(p.id);
                if (have != null && have.versionName != null) menu.add(Ui.menuLabel("Installed: " + have.versionName));
                menu.add(new Ui.MenuRow("Update to latest", false, new Runnable() { public void run() { menu.setVisible(false); install(in, null); } }));
                menu.add(new Ui.MenuRow("Choose version…", false, new Runnable() { public void run() { menu.setVisible(false); chooseVersion(); } }));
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
            install(in, null);
        }

        /** Lists the versions that fit the instance and installs the one picked. */
        private void chooseVersion() {
            final Instance in = target.get();
            final GameVersion v = p.kind == Modrinth.Kind.MODPACK ? app.browse.version() : in == null ? app.version() : in.game();
            if (p.kind != Modrinth.Kind.MODPACK && in == null) return;
            loadingVersions = true;
            update();
            final Component anchor = installed() ? action : pick;
            Thread t = new Thread(new Runnable() {
                public void run() {
                    java.util.List<Modrinth.Version> list = null;
                    String error = null;
                    try { list = Modrinth.versions(p, v); } catch (Exception e) { error = e.getMessage(); }
                    final java.util.List<Modrinth.Version> found = list;
                    final String err = error;
                    SwingUtilities.invokeLater(new Runnable() {
                        public void run() {
                            loadingVersions = false;
                            update();
                            if (err != null) { app.setStatus("Couldn't list versions of " + p.title + ": " + err, Ui.RED); return; }
                            Instance.Content have = in == null ? null : in.content.get(p.id);
                            versionMenu(anchor, p, v, found, have == null ? null : have.versionId, new Consumer<Modrinth.Version>() {
                                public void accept(Modrinth.Version ver) { install(in, ver); }
                            });
                        }
                    });
                }
            }, "Versions " + p.title);
            t.setDaemon(true);
            t.start();
        }

        private void install(final Instance in, final Modrinth.Version ver) {
            final String vid = ver == null ? null : ver.id;
            working = true;
            failed = false;
            update();
            final Instance[] created = new Instance[1];
            app.job(new LauncherWindow.Job() {
                public void run() throws Exception {
                    if (p.kind == Modrinth.Kind.MODPACK) created[0] = p.curseforge()
                            ? CurseForge.installModpack(p, app.instances, app.paths, app.log, app.browse.version(), vid)
                            : Modrinth.installModpack(p, app.instances, app.paths, app.log, app.browse.version(), vid);
                    else if (p.curseforge()) CurseForge.install(p, in, app.log, vid);
                    else Modrinth.install(p, in, app.log, vid);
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

        /** A card in Browse's grid: banner, icon, name, two lines of description, stats and the install buttons. */
        static final int CARD_W = 300, CARD_H = 300, BANNER = 104;

        @Override public void doLayout() {
            Dimension d = action.getPreferredSize(), pd = pick.getPreferredSize();
            int pad = 16, by = getHeight() - pad - d.height;
            int right = getWidth() - pad;
            if (pick.isVisible()) {
                pick.setBounds(right - pd.width, by, pd.width, pd.height);
                right -= pd.width + 6;
            }
            action.setBounds(pad, by, right - pad, d.height);       // the install button fills the card's width
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int w = getWidth(), h = getHeight(), r = 16, pad = 16;
            java.awt.Shape card = Ui.rr(0, 0, w, h, r);
            // a solid glass body, so the scenery behind never shows through the text
            g2.setColor(Ui.mix(Ui.SURFACE, Ui.SURFACE_2, hover ? 0.6f : 0f));
            g2.fill(card);
            g2.setColor(Ui.alpha(Ui.LIGHT ? Color.WHITE : new Color(12, 14, 26), Ui.LIGHT ? 225 : 215));
            g2.fill(card);

            // banner: the project's picture, or its colour
            java.awt.Shape oldClip = g2.getClip();
            g2.clip(Ui.rr(0, 0, w, BANNER + r, r));
            g2.clipRect(0, 0, w, BANNER);
            BufferedImage banner = Ui.Images.get(p.bannerUrl, Ui.px(this, w), Ui.px(this, BANNER), this);
            if (banner != null) g2.drawImage(banner, 0, 0, w, BANNER, null);
            else {
                Color base = p.color != 0 ? new Color(p.color) : Ui.mix(new Color(0xFFB54D), new Color(0x7A4BD0), (Math.abs(p.title.hashCode()) % 100) / 100f);
                g2.setPaint(new GradientPaint(0, 0, base, w, BANNER, Ui.mix(base, Color.BLACK, 0.55f)));
                g2.fillRect(0, 0, w, BANNER);
                BufferedImage big = Ui.Images.get(p.iconUrl, Ui.px(this, 140), this);      // the icon, large and faint
                if (big != null) {
                    java.awt.Composite c0 = g2.getComposite();
                    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.22f));
                    g2.drawImage(big, w - 130, -18, 140, 140, null);
                    g2.setComposite(c0);
                }
            }
            g2.setPaint(new GradientPaint(0, BANNER - 40, Ui.alpha(Color.BLACK, 0), 0, BANNER, Ui.alpha(Color.BLACK, 90)));
            g2.fillRect(0, BANNER - 40, w, 40);
            g2.setClip(oldClip);

            // the icon, overlapping the banner's edge
            int icon = 56, ix = pad, iy = BANNER - icon / 2 - 6;
            g2.setColor(Ui.alpha(Color.BLACK, 70));
            g2.fill(Ui.rr(ix - 1, iy + 2, icon + 2, icon + 2, 13));
            BufferedImage img = Ui.Images.get(p.iconUrl, Ui.px(this, icon), this);
            if (img != null) Ui.drawRounded(g2, img, ix, iy, icon, icon, 12);
            else Ui.paintInitial(g2, p.title, ix, iy, icon, 12);
            g2.setStroke(new BasicStroke(2f));
            g2.setColor(Ui.mix(Ui.SURFACE, Color.WHITE, Ui.LIGHT ? 1f : 0.12f));
            g2.draw(Ui.rr(ix - 1, iy - 1, icon + 2, icon + 2, 13));
            g2.setStroke(new BasicStroke(1f));

            // downloads, top right under the banner
            g2.setFont(Ui.font(Ui.MEDIUM, 12f));
            FontMetrics sm = g2.getFontMetrics();
            String dl = Modrinth.compact(p.downloads);
            int dlw = sm.stringWidth(dl);
            g2.setColor(Ui.MUTED);
            g2.drawString(dl, w - pad - dlw, BANNER + 22);
            Icons.DOWNLOAD.size(12).tint(Ui.MUTED).paintIcon(this, g2, w - pad - dlw - 17, BANNER + 12);
            if (p.follows > 0) {
                String fl = Modrinth.compact(p.follows);
                int flw = sm.stringWidth(fl), fx = w - pad - dlw - 17 - 12 - flw;
                g2.drawString(fl, fx, BANNER + 22);
                Icons.HEART.size(12).tint(Ui.MUTED).paintIcon(this, g2, fx - 17, BANNER + 12);
            }

            int y = iy + icon + 22;
            g2.setFont(Ui.font(Ui.SEMIBOLD, 16f));
            g2.setColor(Ui.TEXT);
            g2.drawString(Ui.ellipsize(p.title, g2.getFontMetrics(), w - pad * 2), pad, y);
            if (p.author != null && !p.author.isEmpty()) {
                g2.setFont(Ui.font(Ui.REGULAR, 12.5f));
                g2.setColor(Ui.MUTED);
                g2.drawString(Ui.ellipsize("by " + p.author, g2.getFontMetrics(), w - pad * 2), pad, y + 18);
            }
            // two lines of description
            g2.setFont(Ui.font(Ui.REGULAR, 13f));
            g2.setColor(Ui.TEXT_2);
            FontMetrics fm = g2.getFontMetrics();
            String[] lines = wrap(p.description == null ? "" : p.description, fm, w - pad * 2, 2);
            for (int i = 0; i < lines.length; i++) g2.drawString(lines[i], pad, y + 42 + i * 18);

            // category chips
            int cx = pad, cy = action.getY() - 32;
            g2.setFont(Ui.font(Ui.MEDIUM, 11f));
            FontMetrics cf = g2.getFontMetrics();
            for (String c : p.categories) {
                if (LOADERS.contains(c) || c.isEmpty()) continue;
                String t = Character.toUpperCase(c.charAt(0)) + c.substring(1).replace('-', ' ');
                int tw = cf.stringWidth(t) + 16;
                if (cx + tw > w - pad) break;
                g2.setColor(Ui.alpha(Ui.TEXT, 18));
                g2.fill(Ui.rr(cx, cy, tw, 20, 10));
                g2.setColor(Ui.TEXT_2);
                g2.drawString(t, cx + 8, cy + 14);
                cx += tw + 6;
            }

            g2.setColor(hover ? Ui.alpha(new Color(0xF2A23A), 170) : Ui.BORDER);
            g2.draw(Ui.rr(0.5, 0.5, w - 1, h - 1, r));
            g2.dispose();
        }

        /** Greedy word wrap into at most max lines; the last one gets an ellipsis if text is left over. */
        private static String[] wrap(String text, FontMetrics fm, int width, int max) {
            java.util.List<String> out = new java.util.ArrayList<String>();
            String[] words = text.trim().split("\\s+");
            StringBuilder line = new StringBuilder();
            int i = 0;
            for (; i < words.length && out.size() < max; i++) {
                String tryLine = line.length() == 0 ? words[i] : line + " " + words[i];
                if (fm.stringWidth(tryLine) <= width) { line.setLength(0); line.append(tryLine); continue; }
                if (line.length() == 0) { out.add(Ui.ellipsize(words[i], fm, width)); continue; }
                out.add(line.toString());
                line.setLength(0);
                line.append(words[i]);
            }
            if (out.size() < max && line.length() > 0) out.add(line.toString());
            else if (out.size() == max && (i < words.length || line.length() > 0)) out.set(max - 1, Ui.ellipsize(out.get(max - 1) + " " + line + " …", fm, width));
            return out.toArray(new String[0]);
        }
    }

    // ------------------------------------------------------------------ installed file row

    static final class FileRow extends JPanel {
        private final String title, subtitle, iconUrl;
        private final boolean sunMark;
        private final Ui.Toggle toggle;
        private final Ui.Button remove;
        private Ui.Button extra;
        private boolean hover;

        FileRow(String title, String subtitle, String iconUrl, boolean sunMark, boolean enabled,
                Consumer<Boolean> onToggle, Runnable onRemove) {
            super(null);
            this.title = title;
            this.subtitle = subtitle;
            this.iconUrl = iconUrl;
            this.sunMark = sunMark;
            setOpaque(false);
            setPreferredSize(new Dimension(600, 64));
            toggle = new Ui.Toggle(enabled, onToggle);
            toggle.setToolTipText(enabled ? "Enabled" : "Disabled");
            add(toggle);
            remove = new Ui.Button("", Icons.TRASH.size(15), Ui.Button.GHOST, 30, onRemove);
            remove.setToolTipText("Move to the " + Platform.trashName() + "");
            remove.setVisible(onRemove != null);
            add(remove);
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
            });
        }

        /** One more button, left of the switch. */
        FileRow with(Ui.Button b) { extra = b; add(b); return this; }

        @Override public void doLayout() {
            int h = getHeight(), x = getWidth() - 12;
            x -= 30;
            remove.setBounds(x, (h - 30) / 2, 30, 30);
            x -= 46;
            toggle.setBounds(x, (h - 20) / 2, 34, 20);
            if (extra != null) { int w = extra.getPreferredSize().width; extra.setBounds(x - w - 14, (h - 30) / 2, w, 30); }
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
            if (sunMark) {
                g2.setColor(Ui.LIGHT ? Ui.PRIMARY_BG : new Color(0x18181B));
                g2.fill(Ui.rr(ix, iy, s, s, 8));
                Ui.paintLogo(g2, ix + 9, iy + 9, 20, Ui.TEXT);
            } else {
                BufferedImage img = Ui.Images.get(iconUrl, Ui.px(this, s), this);
                if (img != null) Ui.drawRounded(g2, img, ix, iy, s, s, 8);
                else Ui.paintInitial(g2, title, ix, iy, s, 8);
            }
            Ui.hairline(g2, ix, iy, s, s, 8, Ui.alpha(Color.WHITE, 18));
            int x = ix + s + 14, right = (extra != null ? extra.getX() : toggle.getX()) - 20;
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
        /** Selection mode (Instances page → Select): click ticks the card instead of choosing it. */
        java.util.Set<String> picked;
        Runnable onPick;
        /** Drag and drop (Instances page): faded while being dragged, a bar where it would land. */
        boolean ghost, dropBefore, dropAfter;

        Instance in() { return in; }

        /** The round Play button shown on hover (normal mode), in card coordinates. */
        private Rectangle playButton() { return new Rectangle(getWidth() - 58, getHeight() - 62 - 24, 44, 44); }

        /** The gear next to it: opens the instance's page (mods, resource packs, shaders, maps, settings). */
        private Rectangle gearButton() { Rectangle p = playButton(); return new Rectangle(p.x - 40, p.y + 6, 32, 32); }

        @Override void click(MouseEvent e) {
            if (picked == null && playButton().contains(e.getPoint())) { app.select(in); app.play(); return; }
            if (picked == null && gearButton().contains(e.getPoint())) { app.openInstance(in); return; }
            super.click(e);
        }

        InstanceCard(LauncherWindow app, Instance in) {
            this.app = app;
            this.in = in;
            setToolTipText(in.showRecommended()
                    ? "Recommended for max FPS: OptiFine, Entity Culling, Phosphor and competitive video settings. Click to select · double-click to manage"
                    : "Click to select · hover for Play and the gear (mods, packs, settings)");
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    if (e.getClickCount() == 2 && picked == null) InstanceCard.this.app.openInstance(InstanceCard.this.in);
                }
            });
            action = new Runnable() { public void run() {
                if (picked != null) {
                    String id = InstanceCard.this.in.id;
                    if (!picked.remove(id)) picked.add(id);
                    if (onPick != null) onPick.run();
                    repaint();
                } else InstanceCard.this.app.select(InstanceCard.this.in);
            } };
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g0 = Ui.smooth(g);
            if (dropBefore || dropAfter) {
                g0.setColor(Ui.ACCENT);
                g0.fill(Ui.rr(dropBefore ? 0 : getWidth() - 4, 4, 4, getHeight() - 8, 2));
            }
            g0.dispose();
            Graphics2D g2 = Ui.smooth(g);
            if (ghost) g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
            if (dropBefore) g2.translate(8, 0);
            int w = getWidth() - (dropBefore || dropAfter ? 8 : 0), h = getHeight(), coverH = h - 62;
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
            boolean pack = (in.icon == null || in.icon.isEmpty()) && !in.iconUrl.isEmpty(), own = "custom".equals(in.icon);
            BufferedImage icon = InstanceIcons.of(in, Ui.px(this, s), this);
            if (pack || own) {
                Ui.drawRounded(g2, icon, ix, iy, s, s, 9);
                Ui.hairline(g2, ix, iy, s, s, 9, Ui.alpha(Color.WHITE, 30));
            } else QuickPlayDialog.drawImg(g2, icon, ix, iy, s);
            g2.setFont(Ui.font(Ui.SEMIBOLD, 14.5f));
            g2.setColor(Ui.TEXT);
            g2.drawString(Ui.ellipsize(in.name, g2.getFontMetrics(), w - 32), 16, h - 30);
            g2.setFont(Ui.font(Ui.REGULAR, 12.5f));
            g2.setColor(Ui.MUTED);
            g2.drawString(Ui.ellipsize(in.modCount() + " mods  ·  " + Ui.relativeTime(in.lastPlayed), g2.getFontMetrics(), w - 32), 16, h - 12);
            if (in.showRecommended()) {                       // "MAX FPS · RECOMMENDED" badge, top left
                g2.setFont(Ui.font(Ui.BOLD, 10f));
                String badge = "MAX FPS · RECOMMENDED";
                int bw = g2.getFontMetrics().stringWidth(badge) + 16;
                g2.setColor(Ui.alpha(Ui.ACCENT, 46));
                g2.fill(Ui.rr(12, 12, bw, 20, 10));
                g2.setColor(Ui.ACCENT);
                g2.drawString(badge, 20, 26);
            }
            if (hover && picked == null && !ghost) {   // hover: a gold Play button, launches this instance
                Rectangle b = playButton();
                g2.setColor(new Color(0, 0, 0, 60));
                g2.fill(new Ellipse2D.Float(b.x, b.y + 2, b.width, b.height));
                g2.setPaint(new GradientPaint(b.x, b.y, new Color(0xFFE29E), b.x, b.y + b.height, new Color(0xFFB54D)));
                g2.fill(new Ellipse2D.Float(b.x, b.y, b.width, b.height));
                java.awt.geom.Path2D tri = new java.awt.geom.Path2D.Float();
                float cx = b.x + b.width / 2f + 2, cy = b.y + b.height / 2f;
                tri.moveTo(cx - 6, cy - 8); tri.lineTo(cx + 8, cy); tri.lineTo(cx - 6, cy + 8); tri.closePath();
                g2.setColor(new Color(0x241708));
                g2.fill(tri);
                Rectangle gb = gearButton();
                g2.setColor(new Color(0, 0, 0, 120));
                g2.fill(new Ellipse2D.Float(gb.x, gb.y, gb.width, gb.height));
                g2.setColor(new Color(255, 255, 255, 60));
                g2.draw(new Ellipse2D.Float(gb.x + 0.5f, gb.y + 0.5f, gb.width - 1, gb.height - 1));
                gear(g2, gb.x + gb.width / 2f, gb.y + gb.height / 2f, Color.WHITE);
            }
            if (picked != null) {                     // selection mode: a checkbox, top right
                boolean on = picked.contains(in.id);
                g2.setColor(on ? Ui.ACCENT : new Color(0, 0, 0, 110));
                g2.fill(Ui.rr(w - 34, 12, 22, 22, 7));
                g2.setColor(on ? Ui.ACCENT : Ui.alpha(Color.WHITE, 120));
                g2.setStroke(new BasicStroke(1.4f));
                g2.draw(Ui.rr(w - 34, 12, 22, 22, 7));
                if (on) Icons.CHECK.size(14).tint(Color.WHITE).paintIcon(this, g2, w - 30, 16);
                if (on) { g2.setStroke(new BasicStroke(1.8f)); g2.draw(Ui.rr(0.9, 0.9, w - 1.8, h - 1.8, 9.5)); }
                else Ui.hairline(g2, 0, 0, w, h, 10, hover ? Ui.BORDER_STRONG : Ui.BORDER);
            } else if (sel) {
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

    /** A small cog: eight teeth round a ring. */
    static void gear(Graphics2D g2, float cx, float cy, Color c) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setColor(c);
        g.translate(cx, cy);
        for (int i = 0; i < 8; i++) { g.fill(new java.awt.geom.RoundRectangle2D.Float(-2f, -9f, 4f, 5f, 1.5f, 1.5f)); g.rotate(Math.PI / 4); }
        g.setStroke(new BasicStroke(2.6f));
        g.draw(new Ellipse2D.Float(-5.5f, -5.5f, 11, 11));
        g.dispose();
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

    /**
     * Two choices (the update popup): 0 = primary, 1 = secondary, -1 = closed (Esc). The text wraps inside a fixed
     * width, so the dialog fits small screens whatever the message is.
     */
    static int choose(Frame owner, String title, String message, String primary, String secondary) {
        final JDialog d = new JDialog(owner, true);
        d.setUndecorated(true);
        d.setBackground(new Color(0, 0, 0, 0));
        final int[] result = {-1};
        Ui.Card card = new Ui.Card(new BorderLayout());
        card.fill = Ui.SURFACE_SOLID;
        card.stroke = Ui.BORDER_STRONG;
        card.radius = 12;
        Ui.Col col = new Ui.Col(0, 22, 24, 20, 24);
        col.add(new Ui.Para(title, Ui.font(Ui.BOLD, 18f), Ui.TEXT, 0, 372));
        col.add(Ui.gap(8));
        col.add(new Ui.Para(message, Ui.font(Ui.REGULAR, 13.5f), Ui.MUTED, 0, 372));
        col.add(Ui.gap(20));
        Ui.Row buttons = new Ui.Row(8);
        buttons.add(Ui.flex(Ui.space(1, 1)));
        if (secondary != null) buttons.add(new Ui.Button(secondary, null, Ui.Button.GHOST, 34, new Runnable() { public void run() { result[0] = 1; d.dispose(); } }));
        buttons.add(new Ui.Button(primary, null, Ui.Button.PRIMARY, 34, new Runnable() { public void run() { result[0] = 0; d.dispose(); } }));
        col.add(buttons);
        card.add(col);
        d.setContentPane(card);
        card.registerKeyboardAction(new ActionListener() { public void actionPerformed(ActionEvent e) { d.dispose(); } },
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        card.registerKeyboardAction(new ActionListener() { public void actionPerformed(ActionEvent e) { result[0] = 0; d.dispose(); } },
                KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        col.setSize(420, 10);
        d.setSize(420, col.getPreferredSize().height);
        d.setLocationRelativeTo(owner);
        d.setVisible(true);
        return result[0];
    }

    private static Object show(Frame owner, String title, String message, String initial, String ok, boolean danger) {
        final JDialog d = new JDialog(owner, true);
        d.setUndecorated(true);
        d.setBackground(new Color(0, 0, 0, 0));
        final Object[] result = new Object[1];

        Ui.Card card = new Ui.Card(new BorderLayout());
        card.fill = Ui.SURFACE_SOLID;          // solid: the page behind must not show through a dialog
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
