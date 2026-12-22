package com.sunclient.launcher;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/** Modrinth browser: mods, modpacks and resource packs for 1.8.9, installed into any instance. */
final class BrowsePage extends JPanel {
    private static final int PAGE = 20;
    private final LauncherWindow app;
    private final Ui.ScrollCol content = new Ui.ScrollCol(0, 40, 64, 56, 64);
    private final Ui.Col results = new Ui.Col(0);
    /** The result cards (a grid inside results; messages go in results itself). */
    private Ui.Grid grid = new Ui.Grid(Widgets.ProjectRow.CARD_W - 40, Widgets.ProjectRow.CARD_H, 16);
    private final JLabel count = Ui.label(" ", Ui.REGULAR, 12.5f, Ui.MUTED);
    private final Ui.Field query;
    private final Ui.Select sort, target;
    private Ui.Select source;
    private final Ui.Button more;
    private final Ui.Tabs tabs;
    private final JScrollPane scroll;
    private final ExecutorService searches = Executors.newSingleThreadExecutor();
    private final Timer debounce;

    private Modrinth.Kind kind = Modrinth.Kind.MOD;
    private boolean curse;
    private int offset, total, generation;
    private boolean loaded, loading;
    private String targetId;
    private final List<Widgets.ProjectRow> rows = new ArrayList<Widgets.ProjectRow>();

    BrowsePage(final LauncherWindow app) {
        super(new BorderLayout());
        this.app = app;
        setOpaque(false);

        content.add(Ui.natural(new Ui.Dynamic(() -> "MODRINTH + CURSEFORGE  ·  MINECRAFT " + version().id + "  ·  " + loaderName().toUpperCase(),
                Icons.COMPASS.size(14).tint(Ui.TEXT_2))));
        content.add(Ui.gap(12));
        content.add(Ui.displayLabel("Browse", Ui.LIGHT_W, 44f, Ui.TEXT));
        content.add(Ui.gap(6));
        blurb = Ui.label(blurbText(), Ui.REGULAR, 15f, Ui.MUTED);
        content.add(blurb);
        content.add(Ui.gap(26));

        String[] labels = new String[Modrinth.Kind.values().length];
        for (int i = 0; i < labels.length; i++) labels[i] = Modrinth.Kind.values()[i].label;
        tabs = new Ui.Tabs(labels, 0, new IntConsumer() {
            public void accept(int i) {
                kind = Modrinth.Kind.values()[i];
                target.setVisible(kind != Modrinth.Kind.MODPACK);
                showPackPick();
                query.placeholder = "Search " + kind.label.toLowerCase() + "…";
                query.repaint();
                search(true);
            }
        });
        content.add(tabs);
        content.add(Ui.gap(18));

        Ui.Row bar = new Ui.Row(10);
        query = new Ui.Field("", "Search mods…", Icons.SEARCH);
        query.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { debounce.restart(); }
            public void removeUpdate(DocumentEvent e) { debounce.restart(); }
            public void changedUpdate(DocumentEvent e) { debounce.restart(); }
        });
        bar.add(Ui.flex(query));
        source = new Ui.Select("Source", new String[]{"Modrinth", "CurseForge"}, 0, null);
        source.onSelect = new IntConsumer() {
            public void accept(int i) {
                curse = i == 1;
                search(true);
            }
        };
        source.setPreferredSize(new Dimension(170, 36));
        bar.add(source);
        sort = new Ui.Select("Sort", Modrinth.SORT_LABELS, 0, new IntConsumer() { public void accept(int i) { search(true); } });
        bar.add(sort);
        target = new Ui.Select("Install to", new String[]{""}, 0, new IntConsumer() {
            public void accept(int i) {
                List<Instance> all = app.instances.of(app.version());
                if (i < all.size()) targetId = all.get(i).id;
                for (Widgets.ProjectRow r : rows) r.update();
            }
        });
        target.setPreferredSize(new Dimension(240, 36));
        bar.add(target);
        // modpacks: which Minecraft version to look for (packs on versions without Solar run on plain Fabric)
        packVersions = new java.util.ArrayList<String>();
        packPick = new Ui.Select("Minecraft", new String[]{app.version().id}, 0, new IntConsumer() {
            public void accept(int i) {
                if (i >= packVersions.size()) return;
                GameVersion g = GameVersion.of(packVersions.get(i));
                packGame = g.plain() ? GameVersion.fabricOf(g.id) : g;
                search(true);
            }
        });
        packPick.setPreferredSize(new Dimension(200, 36));
        packPick.setVisible(false);
        bar.add(packPick);
        content.add(bar);
        content.add(Ui.gap(14));
        content.add(count);
        content.add(Ui.gap(6));
        content.add(results);
        content.add(Ui.gap(18));
        more = new Ui.Button("Load more", null, Ui.Button.SECONDARY, 36, new Runnable() { public void run() { search(false); } });
        Ui.Row moreRow = new Ui.Row(0);
        moreRow.add(Ui.flex(Ui.space(1, 1)));
        moreRow.add(more);
        moreRow.add(Ui.flex(Ui.space(1, 1)));
        content.add(moreRow);
        more.setVisible(false);

        debounce = new Timer(350, new ActionListener() { public void actionPerformed(ActionEvent e) { search(true); } });
        debounce.setRepeats(false);
        scroll = Ui.scroll(content);
        add(scroll, BorderLayout.CENTER);
    }

    private JLabel blurb;
    private Ui.Select packPick;
    private java.util.List<String> packVersions;
    /** The Minecraft version the Modpacks tab searches (null = the launcher's picked version). */
    private GameVersion packGame;

    /** Fills the Minecraft picker (Solar versions first, then every release Fabric runs on) when Modpacks shows. */
    private void showPackPick() {
        boolean on = kind == Modrinth.Kind.MODPACK;
        packPick.setVisible(on);
        if (!on) return;
        packVersions.clear();
        for (GameVersion g : GameVersion.everything()) {
            if (packVersions.contains(g.id)) continue;
            if (g.solar() || GameVersion.fabricSupported(g.id)) packVersions.add(g.id);
        }
        String cur = version().id;
        String[] names = new String[packVersions.size()];
        int sel = 0;
        for (int i = 0; i < names.length; i++) {
            GameVersion g = GameVersion.of(packVersions.get(i));
            names[i] = g.id + (g.solar() ? "  ·  Sun Client" : "");
            if (g.id.equals(cur)) sel = i;
        }
        packPick.setItems(names, sel);
    }

    private String blurbText() {
        GameVersion v = version();
        return v.modern()
                ? "Fabric mods, modpacks, resource packs, Iris shaders and data packs for " + v.id + ", installed into the instance you pick."
                : "Mods, modpacks, resource packs, shaders and maps from Modrinth and CurseForge that run on 1.8.9, installed into the instance you pick.";
    }

    /** The version being browsed: the target instance's (modpacks: the launcher's picked version). */
    GameVersion version() {
        if (app == null) return GameVersion.LEGACY;
        if (kind == Modrinth.Kind.MODPACK) return packGame != null ? packGame : app.version();
        Instance in = targetInstance();
        return in != null ? in.browse() : app.version();
    }

    /** The target instance's loader: 1.8.9 instances can be Forge or Legacy Fabric. */
    String loaderName() {
        Instance in = kind == Modrinth.Kind.MODPACK ? null : targetInstance();
        return in != null && in.legacyFabric() ? "Legacy Fabric" : version().loader;
    }

    Instance targetInstance() {
        Instance in = targetId == null ? null : app.instances.get(targetId);
        return in != null && in.id.equals(targetId) ? in : app.selected();
    }

    void refreshTargets() {
        GameVersion before = version();
        List<Instance> all = app.instances.of(app.version());
        if (targetId == null || app.instances.get(targetId) == null || !app.instances.get(targetId).id.equals(targetId)
                || !app.instances.get(targetId).version.equals(app.version().id)) {
            targetId = app.settings.selectedInstance;
        }
        String[] names = new String[all.size()];
        int sel = 0;
        for (int i = 0; i < all.size(); i++) {
            names[i] = all.get(i).name;
            if (all.get(i).id.equals(targetId)) sel = i;
        }
        target.setItems(names, sel);
        for (Widgets.ProjectRow r : rows) r.update();
        if (blurb != null) blurb.setText(blurbText());
        repaint();
        if (loaded && before != version()) search(true);          // another version: other results
    }

    /** "Add from Modrinth / CurseForge" on an instance page: that kind, from that source, into that instance. */
    JComponent tabsComponent() { return tabs; }

    void browseFor(Instance in, Modrinth.Kind k, boolean curseforge) {
        if (curse != curseforge) {
            curse = curseforge;
            source.selected = curseforge ? 1 : 0;
            source.repaint();
            loaded = false;
        }
        browseFor(in, k);
        if (!loaded) search(true);
    }

    /** Used by "Add from Modrinth" on an instance page. */
    void browseFor(Instance in, Modrinth.Kind k) {
        if (in != null) targetId = in.id;
        refreshTargets();
        if (k != kind) {
            kind = k;
            tabs.selected = k.ordinal();
            tabs.repaint();
            target.setVisible(k != Modrinth.Kind.MODPACK);
            showPackPick();
            search(true);
        }
    }

    void searchFor(String text) {
        query.setText(text);
        debounce.stop();
        search(true);
    }

    void ensureLoaded() { if (!loaded) search(true); }

    private void search(final boolean reset) {
        if (reset) {
            offset = 0;
            generation++;
        } else if (loading) {
            return;
        }
        loaded = true;
        loading = true;
        final int gen = generation;
        final String q = query.getText();
        final Modrinth.Kind k = kind;
        final GameVersion gv = version();
        final String s = Modrinth.SORTS[sort.selected];
        final int off = offset;
        if (reset) {
            results.removeAll();
            rows.clear();
            results.add(Widgets.empty("Searching Modrinth…"));
            more.setVisible(false);
            results.revalidate();
            results.repaint();
        } else {
            more.setText("Loading…");
            more.setEnabled(false);
        }
        searches.submit(new Runnable() {
            public void run() {
                Modrinth.Page page = null;
                Exception err = null;
                try {
                    page = curse ? CurseForge.search(q, k, CurseForge.SORTS[sort.selected], off, PAGE, gv) : Modrinth.search(q, k, s, off, PAGE, gv);
                } catch (Exception e) { err = e; }
                final Modrinth.Page fp = page;
                final Exception fe = err;
                SwingUtilities.invokeLater(new Runnable() {
                    public void run() {
                        if (gen != generation) return; // a newer search replaced this one
                        loading = false;
                        show(fp, fe, reset);
                    }
                });
            }
        });
    }

    private void show(Modrinth.Page page, Exception err, boolean reset) {
        if (reset) {
            results.removeAll();
            rows.clear();
            grid = new Ui.Grid(Widgets.ProjectRow.CARD_W - 40, Widgets.ProjectRow.CARD_H, 16);
        }
        more.setText("Load more");
        more.setEnabled(true);
        if (err != null) {
            results.add(Widgets.empty("Couldn't reach Modrinth: " + err.getMessage()));
            count.setText(" ");
            more.setVisible(false);
        } else {
            total = page.total;
            offset += page.hits.size();
            Supplier<Instance> t = new Supplier<Instance>() { public Instance get() { return targetInstance(); } };
            for (Modrinth.Project p : page.hits) {
                Widgets.ProjectRow row = new Widgets.ProjectRow(app, p, t);
                rows.add(row);
                grid.add(row);
            }
            if (grid.getParent() == null && !page.hits.isEmpty()) results.add(grid);
            grid.revalidate();
            if (total == 0) results.add(Widgets.empty("No " + kind.label.toLowerCase() + " match that search."));
            GameVersion v = version();
            count.setText(String.format("%,d %s for %s", total, kind.label.toLowerCase(),
                    kind == Modrinth.Kind.RESOURCEPACK || kind == Modrinth.Kind.DATAPACK ? "Minecraft " + v.id
                            : kind == Modrinth.Kind.SHADER ? (v.modern() ? "Iris " : "OptiFine ") + v.id : loaderName() + " " + v.id));
            more.setVisible(offset < total);
        }
        content.revalidate();
        content.repaint();
        if (reset) scroll.getVerticalScrollBar().setValue(0);
    }
}
