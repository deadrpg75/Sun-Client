package com.sunclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Instances → Free up space: a version's downloaded game files and the folders inside instances, with their sizes.
 * What is ticked goes to the Trash / Recycle Bin. Game files come back by themselves the next time you play.
 */
final class FreeSpace {
    private FreeSpace() {}

    private static final class Item {
        final String group, label;
        final List<File> files = new ArrayList<File>();
        long size;
        boolean on;
        Item(String group, String label) { this.group = group; this.label = label; }
    }

    private static final String[][] PARTS = {
            {"mods", "Mods"}, {"resourcepacks", "Resource packs"}, {"shaderpacks", "Shader packs"}, {"saves", "Worlds"},
            {"screenshots", "Screenshots"}, {"logs", "Logs"}, {"crash-reports", "Crash reports"}, {"recordings", "Recordings"},
    };

    static void open(final LauncherWindow app, final GameVersion v, final List<Instance> only) {
        if (app.running || app.launching) { app.setStatus("Close Minecraft first, then free up space.", Ui.GOLD); return; }
        app.setStatus("Measuring files…", Ui.MUTED);
        new Thread(() -> {
            final List<Item> items = collect(app, v, only);
            SwingUtilities.invokeLater(() -> { app.setStatus("", Ui.MUTED); show(app, v, items); });
        }, "free-space").start();
    }

    private static List<Item> collect(LauncherWindow app, GameVersion v, List<Instance> only) {
        List<Item> out = new ArrayList<Item>();
        Item game = new Item("Minecraft " + v.id, "Game files (downloaded again when you play)");
        File[] vs = app.paths.versions.listFiles();
        if (vs != null) for (File f : vs)
            if (f.getName().equals(v.id) || f.getName().startsWith(v.id + "-") || f.getName().endsWith("-" + v.id)) game.files.add(f);
        add(out, game);
        for (Instance in : only != null ? only : app.instances.of(v))
            for (String[] p : PARTS) {
                Item it = new Item(in.name, p[1]);
                it.files.add(new File(in.dir, p[0]));
                add(out, it);
            }
        return out;
    }

    private static void add(List<Item> out, Item it) {
        for (File f : it.files) it.size += size(f);
        if (it.size > 0) out.add(it);
    }

    private static long size(File f) {
        if (!f.exists()) return 0;
        if (f.isFile()) return f.length();
        long s = 0;
        File[] k = f.listFiles();
        if (k != null) for (File c : k) if (!java.nio.file.Files.isSymbolicLink(c.toPath())) s += size(c);
        return s;
    }

    static String mb(long b) {
        if (b >= 1L << 30) return String.format("%.1f GB", b / (double) (1L << 30));
        if (b >= 1L << 20) return String.format("%.0f MB", b / (double) (1L << 20));
        return Math.max(1, b >> 10) + " KB";
    }

    private static void show(final LauncherWindow app, GameVersion v, final List<Item> items) {
        final JDialog d = new JDialog(app.frame, true);
        d.setUndecorated(true);
        d.setBackground(new Color(0, 0, 0, 0));
        Ui.Card card = new Ui.Card(new BorderLayout());
        card.fill = Ui.SURFACE_SOLID;
        card.stroke = Ui.BORDER_STRONG;
        card.radius = 12;
        Ui.Col col = new Ui.Col(0, 22, 24, 20, 24);
        col.add(Ui.label("Free up space · " + v.id, Ui.BOLD, 18f, Ui.TEXT));
        col.add(Ui.gap(6));
        col.add(new Ui.Para(items.isEmpty() ? "Nothing to remove here." : "Tick what to remove. It moves to the " + Platform.trashName() + ", so you can still get it back.",
                Ui.font(Ui.REGULAR, 13.5f), Ui.MUTED, 0, 452));
        col.add(Ui.gap(12));
        Ui.Col list = new Ui.Col(6, 0, 0, 0, 0);
        String group = null;
        final JLabel total = Ui.label("", Ui.BOLD, 13f, Ui.TEXT);
        final Runnable sum = () -> { long t = 0; for (Item i : items) if (i.on) t += i.size; total.setText(t == 0 ? "" : mb(t) + " to free"); };
        for (final Item it : items) {
            if (!it.group.equals(group)) {
                group = it.group;
                list.add(Ui.gap(6));
                list.add(Ui.label(group, Ui.BOLD, 13f, Ui.TEXT_2));
            }
            Ui.Row r = new Ui.Row(10);
            r.add(new Ui.Toggle(false, on -> { it.on = on; sum.run(); }));
            r.add(Ui.label(it.label, Ui.REGULAR, 13.5f, Ui.TEXT));
            r.add(Ui.flex(Ui.space(1, 1)));
            r.add(Ui.label(mb(it.size), Ui.REGULAR, 13f, Ui.MUTED));
            list.add(r);
        }
        JScrollPane sp = Ui.scroll(list);
        sp.setAlignmentX(0);
        sp.setPreferredSize(new Dimension(452, Math.min(380, list.getPreferredSize().height + 8)));
        col.add(sp);
        col.add(Ui.gap(16));
        Ui.Row buttons = new Ui.Row(8);
        buttons.add(total);
        buttons.add(Ui.flex(Ui.space(1, 1)));
        buttons.add(new Ui.Button("Cancel", null, Ui.Button.GHOST, 34, d::dispose));
        buttons.add(new Ui.Button("Move to the " + Platform.trashName(), Icons.TRASH.size(13), Ui.Button.DANGER, 34, () -> {
            long freed = 0;
            for (Item i : items) {
                if (!i.on) continue;
                for (File f : i.files) {
                    if (!f.exists()) continue;
                    try { Platform.moveToTrash(f); }
                    catch (Exception e) { app.setStatus("Couldn't remove " + f.getName() + ": " + e.getMessage(), Ui.RED); }
                }
                freed += i.size;
                app.log.line("Freed " + mb(i.size) + ": " + i.group + " · " + i.label);
            }
            d.dispose();
            if (freed > 0) app.setStatus("Moved " + mb(freed) + " to the " + Platform.trashName() + ".", Ui.ACCENT);
            app.refresh();
        }));
        col.add(buttons);
        card.add(col);
        d.setContentPane(card);
        card.registerKeyboardAction(new ActionListener() { public void actionPerformed(ActionEvent e) { d.dispose(); } },
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        col.setSize(500, 10);
        d.setSize(500, col.getPreferredSize().height);
        d.setLocationRelativeTo(app.frame);
        d.setVisible(true);
    }
}
