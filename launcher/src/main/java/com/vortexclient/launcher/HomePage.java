package com.vortexclient.launcher;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Selected instance + Play, all instances, recommended mods, and a session panel on the right. */
final class HomePage extends JPanel {
    private final LauncherWindow app;
    private final Ui.ScrollCol content = new Ui.ScrollCol(0, 44, 64, 56, 64);
    private final Ui.Col activityList = new Ui.Col(14);
    private final JLabel status = Ui.label(" ", Ui.REGULAR, 13f, Ui.MUTED);
    private final List<Ui.Button> playButtons = new ArrayList<Ui.Button>();
    private final List<Modrinth.Project> recommended = new ArrayList<Modrinth.Project>();
    private boolean recommendedRequested;
    private Ui.Field username;

    HomePage(LauncherWindow app) {
        super(new BorderLayout());
        this.app = app;
        setOpaque(false);
        add(Ui.scroll(content), BorderLayout.CENTER);
        add(sessionPanel(), BorderLayout.EAST);
    }

    void rebuild() {
        Instance in = app.selected();
        content.removeAll();
        playButtons.clear();
        if (in == null) return;

        content.add(Ui.natural(Ui.displayLabel("The Sun always comes before the moon.", Ui.LIGHT_W, 15f, Ui.ACCENT_TEXT)));
        content.add(Ui.gap(22));
        content.add(Ui.natural(Ui.eyebrow("Selected instance", Icons.ARROW_RIGHT.size(13).tint(Ui.TEXT_2))));
        content.add(Ui.gap(12));
        JLabel title = Ui.displayLabel(in.name, Ui.LIGHT_W, 54f, Ui.TEXT);
        content.add(title);
        content.add(Ui.gap(6));
        Ui.Row sub = new Ui.Row(0);
        sub.add(Ui.label("For ", Ui.REGULAR, 15.5f, Ui.MUTED));
        sub.add(Ui.label("Minecraft " + Installer.MC_VERSION + " Forge", Ui.SEMIBOLD, 15.5f, Ui.TEXT));
        sub.add(Ui.label("   ·   " + in.modCount() + " mods   ·   " + Ui.relativeTime(in.lastPlayed), Ui.REGULAR, 15.5f, Ui.MUTED));
        content.add(Ui.natural(sub));
        if (in.recommended) {
            content.add(Ui.gap(10));
            content.add(Ui.natural(Ui.label("Recommended for max FPS · OptiFine, Entity Culling, Phosphor and competitive settings.",
                    Ui.REGULAR, 13.5f, Ui.ACCENT)));
        }
        content.add(Ui.gap(28));
        content.add(Ui.rule());
        content.add(Ui.gap(28));

        Ui.Row actions = new Ui.Row(10);
        Ui.Button play = new Ui.Button(app.playLabel(), Icons.PLAY.size(14), Ui.Button.PRIMARY, 46, new Runnable() { public void run() { app.play(); } });
        play.setPreferredSize(new Dimension(190, 46));
        playButtons.add(play);
        actions.add(play);
        final Instance sel = in;
        actions.add(new Ui.Button("Manage mods", Icons.BOX.size(16), Ui.Button.SECONDARY, 46, new Runnable() { public void run() { app.openInstance(sel); } }));
        if (Addons.optifine(sel.mods()) == null) {
            actions.add(new Ui.Button("Install OptiFine", Icons.PLUS.size(15), Ui.Button.SECONDARY, 46, new Runnable() { public void run() { app.installOptifine(sel); } }));
        } else {
            actions.add(new Ui.Button("Open folder", Icons.FOLDER.size(16), Ui.Button.GHOST, 46, new Runnable() { public void run() { app.openFolder(sel.dir); } }));
        }
        content.add(Ui.natural(actions));
        content.add(Ui.gap(14));
        content.add(status);
        refreshPlay();

        content.add(Ui.gap(44));
        content.add(Widgets.header("Your instances", new Ui.Link("New instance", Icons.PLUS.size(14), 13f, new Runnable() {
            public void run() { app.createInstance(); }
        })));
        content.add(Ui.gap(14));
        Ui.Grid grid = new Ui.Grid(210, 164, 16);
        for (Instance i : app.instances.all()) grid.add(new Widgets.InstanceCard(app, i));
        grid.add(new Widgets.NewCard(new Runnable() { public void run() { app.createInstance(); } }));
        content.add(grid);

        content.add(Ui.gap(44));
        content.add(Widgets.header("Recommended for PvP", new Ui.Link("Browse", Icons.ARROW_RIGHT.size(14), 13f, new Runnable() {
            public void run() { app.show("browse"); }
        })));
        content.add(Ui.gap(4));
        content.add(Ui.label("Performance mods that pair well with Sun Client. They install into " + in.name + ".", Ui.REGULAR, 13.5f, Ui.MUTED));
        content.add(Ui.gap(8));
        if (recommended.isEmpty()) {
            content.add(Widgets.empty("Loading from Modrinth…"));
            loadRecommended();
        } else {
            Supplier<Instance> target = new Supplier<Instance>() { public Instance get() { return app.selected(); } };
            for (Modrinth.Project p : recommended) content.add(new Widgets.ProjectRow(app, p, target));
        }
        if (username != null) username.setText(app.settings.username);
        content.revalidate();
        content.repaint();
    }

    private void loadRecommended() {
        if (recommendedRequested) return;
        recommendedRequested = true;
        final List<Modrinth.Project> found = new ArrayList<Modrinth.Project>();
        app.job(new LauncherWindow.Job() {
            public void run() throws Exception {
                for (String slug : Addons.RECOMMENDED) {
                    try { found.add(Modrinth.project(slug)); } catch (Exception ignored) {}
                }
            }
        }, new java.util.function.Consumer<Exception>() {
            public void accept(Exception e) {
                recommended.addAll(found);
                if (found.isEmpty()) recommendedRequested = false; // offline: try again next time
                rebuild();
            }
        });
    }

    void setStatus(String s, Color c) {
        status.setText(s);
        status.setForeground(c);
    }

    void refreshPlay() {
        for (Ui.Button b : playButtons) {
            b.setText(app.playLabel());
            b.setEnabled(!app.launching && !app.running);
        }
    }

    // ------------------------------------------------------------------ right panel

    private JComponent sessionPanel() {
        JPanel panel = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(Ui.SIDEBAR);                         // glass: the sun shows through
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(Ui.BORDER);
                g.fillRect(0, 0, 1, getHeight());
            }
        };
        panel.setOpaque(false);
        panel.setPreferredSize(new Dimension(312, 400));

        Ui.ScrollCol col = new Ui.ScrollCol(0, 30, 24, 24, 24);
        Ui.Row head = new Ui.Row(12);
        head.add(new JLabel(Icons.USER.size(18).tint(Ui.TEXT)));
        head.add(Ui.label("Session", Ui.BOLD, 22f, Ui.TEXT));
        col.add(Ui.natural(head));
        col.add(Ui.gap(20));
        col.add(Ui.rule());
        col.add(Ui.gap(22));

        col.add(Ui.label("Account", Ui.SEMIBOLD, 16f, Ui.TEXT));
        col.add(Ui.gap(4));
        col.add(new Ui.Para("Offline mode. This name is shown in game.", Ui.font(Ui.REGULAR, 13f), Ui.MUTED, 0, 260));
        col.add(Ui.gap(14));
        Ui.Card card = new Ui.Card(new BorderLayout());
        card.fill = Ui.alpha(Ui.SURFACE, 200);
        Ui.Col inner = new Ui.Col(10, 14, 14, 14, 14);
        final Ui.Avatar avatar = new Ui.Avatar(app.settings.username, 38);
        username = new Ui.Field(app.settings.username, "Username", null);
        username.setPreferredSize(new Dimension(180, 36));
        final JLabel hint = Ui.label("3–16 letters, numbers or _", Ui.REGULAR, 12f, Ui.FAINT);
        Runnable commit = new Runnable() {
            public void run() {
                String name = username.getText().trim();
                if (GameLauncher.VALID_NAME.matcher(name).matches()) {
                    if (!name.equals(app.settings.username)) {
                        app.settings.username = name;
                        app.settings.save();
                    }
                    hint.setForeground(Ui.FAINT);
                } else {
                    hint.setForeground(Ui.RED);
                }
                avatar.name = name;
                avatar.repaint();
            }
        };
        final Runnable fc = commit;
        // Save while typing: clicking Play doesn't take focus, so waiting for focus-lost lost the new name.
        username.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            void typed() {
                String name = username.getText().trim();
                boolean ok = GameLauncher.VALID_NAME.matcher(name).matches();
                hint.setForeground(ok ? Ui.FAINT : Ui.RED);
                avatar.name = name;
                avatar.repaint();
                if (ok && !name.equals(app.settings.username)) {
                    app.settings.username = name;
                    app.settings.save();
                }
            }
            public void insertUpdate(javax.swing.event.DocumentEvent e) { typed(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { typed(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { typed(); }
        });
        username.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { fc.run(); app.refresh(); } });
        username.addFocusListener(new FocusAdapter() { @Override public void focusLost(FocusEvent e) { fc.run(); } });
        Ui.Row r = new Ui.Row(12);
        r.add(avatar);
        r.add(Ui.flex(username));
        inner.add(r);
        inner.add(hint);
        card.add(inner);
        col.add(card);

        col.add(Ui.gap(26));
        col.add(Ui.rule());
        col.add(Ui.gap(22));
        col.add(Ui.label("Activity", Ui.SEMIBOLD, 16f, Ui.TEXT));
        col.add(Ui.gap(14));
        col.add(activityList);
        refreshActivity();

        col.add(Ui.gap(26));
        col.add(Ui.rule());
        col.add(Ui.gap(22));
        col.add(Ui.label("What's new in " + LauncherWindow.VERSION, Ui.SEMIBOLD, 16f, Ui.TEXT));
        col.add(Ui.gap(12));
        String[][] news = {
                {"Sun Client", "New name and the Horizon look, in Sunrise and Sunset."},
                {"Solar Mods", "Afterglow clips, Halo hitboxes, Sundial, Gravity, Sunburn and Focal Point."},
                {"Max FPS", "A tuned instance for the highest frame rate, set up for you."},
        };
        for (String[] n : news) {
            col.add(Ui.label(n[0], Ui.MEDIUM, 13.5f, Ui.TEXT));
            col.add(new Ui.Para(n[1], Ui.font(Ui.REGULAR, 13f), Ui.MUTED, 0, 260));
            col.add(Ui.gap(10));
        }
        panel.add(Ui.scroll(col), BorderLayout.CENTER);
        return panel;
    }

    void refreshActivity() {
        activityList.removeAll();
        List<String[]> items = app.activity;
        if (items.isEmpty()) {
            activityList.add(Ui.label("Nothing yet.", Ui.REGULAR, 13f, Ui.FAINT));
        }
        for (int i = 0; i < Math.min(6, items.size()); i++) {
            String[] a = items.get(i);
            Ui.Col item = new Ui.Col(2);
            Ui.Row top = new Ui.Row(8);
            top.add(new Dot(a[1].startsWith("ERROR") ? Ui.RED : i == 0 ? Ui.ACCENT : Ui.FAINT));
            top.add(Ui.label(a[0], Ui.MEDIUM, 12f, Ui.MUTED));
            item.add(Ui.natural(top));
            JPanel wrap = new JPanel(new BorderLayout());
            wrap.setOpaque(false);
            wrap.setBorder(new EmptyBorder(0, 14, 0, 0));
            wrap.add(new Ui.Para(a[1], Ui.font(Ui.REGULAR, 13f), Ui.TEXT_2, 3, 246));
            item.add(wrap);
            activityList.add(item);
        }
        activityList.revalidate();
        activityList.repaint();
    }

    private static final class Dot extends JComponent {
        final Color c;
        Dot(Color c) { this.c = c; setPreferredSize(new Dimension(6, 6)); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            g2.setColor(c);
            g2.fillOval(0, 0, 6, 6);
            g2.dispose();
        }
    }
}
