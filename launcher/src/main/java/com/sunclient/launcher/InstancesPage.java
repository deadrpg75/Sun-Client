package com.sunclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;

/** 02 Instances: every instance as a card, and the way to make a new one. */
final class InstancesPage extends JPanel {
    private final LauncherWindow app;
    private final Ui.ScrollCol content = new Ui.ScrollCol(0, 56, 64, 56, 64);
    JComponent newCard;

    InstancesPage(LauncherWindow app) {
        super(new BorderLayout());
        this.app = app;
        setOpaque(false);
        add(Ui.scroll(content), BorderLayout.CENTER);
    }

    private java.util.Set<String> picked;          // null = normal mode
    private VersionCards versions;
    private final java.util.List<Widgets.InstanceCard> cards = new java.util.ArrayList<Widgets.InstanceCard>();
    private String dragId;
    private int dropIndex = -1;

    /** Which slot the mouse is over: before the card it's on (left half) or after it (right half). */
    private void dragOver(Point p) {
        int best = -1;
        for (int i = 0; i < cards.size(); i++) {
            Rectangle r = cards.get(i).getBounds();
            if (p.y >= r.y && p.y < r.y + r.height + 16) {
                if (p.x < r.x + r.width / 2) { best = i; break; }
                best = i + 1;
            }
        }
        if (best < 0) best = p.y < (cards.isEmpty() ? 0 : cards.get(0).getY()) ? 0 : cards.size();
        dropIndex = best;
        java.util.Set<String> moving = moving();
        for (int i = 0; i < cards.size(); i++) {
            Widgets.InstanceCard c = cards.get(i);
            c.ghost = moving.contains(c.in().id);
            c.dropBefore = i == best && best < cards.size();
            c.dropAfter = best == cards.size() && i == cards.size() - 1;
            c.repaint();
        }
    }

    /** Dragging a ticked card moves every ticked card; otherwise just that one. */
    private java.util.Set<String> moving() {
        java.util.Set<String> m = new java.util.LinkedHashSet<String>();
        if (picked != null && picked.contains(dragId)) m.addAll(picked); else m.add(dragId);
        return m;
    }

    private void drop() {
        java.util.Set<String> moving = moving();
        java.util.List<Instance> all = app.instances.of(app.version()), keep = new java.util.ArrayList<Instance>(), move = new java.util.ArrayList<Instance>();
        int at = dropIndex < 0 ? all.size() : dropIndex, insert = 0;
        for (int i = 0; i < all.size(); i++) {
            if (moving.contains(all.get(i).id)) move.add(all.get(i));
            else { if (i < at) insert++; keep.add(all.get(i)); }
        }
        keep.addAll(Math.min(insert, keep.size()), move);
        for (Instance other : app.instances.all()) if (!other.version.equals(app.version().id)) keep.add(other);   // other versions keep their order
        dragId = null;
        dropIndex = -1;
        app.instances.reorder(keep);
        rebuild();
        app.refresh();
    }

    void rebuild() {
        content.removeAll();
        content.add(Ui.natural(Ui.eyebrow("Pick a game version, then an instance", Icons.BOX.size(13).tint(Ui.TEXT_2))));
        content.add(Ui.gap(12));
        content.add(Ui.displayLabel("Instances", Ui.LIGHT_W, 44f, Ui.TEXT));
        content.add(Ui.gap(6));
        content.add(Ui.label(picked == null ? "Click to choose the one Play starts, double-click to open. Select to rename, reorder or delete several."
                : picked.size() + " selected  ·  click cards to select them", Ui.REGULAR, 15f, Ui.MUTED));
        content.add(Ui.gap(20));
        if (versions == null) versions = new VersionCards(app);
        versions.setToolTipText("Right click a version to replace it with another one");
        versions.sync();
        content.add(versions);
        content.add(Ui.gap(22));
        content.add(Ui.natural(toolbar()));
        content.add(Ui.gap(16));
        Ui.Grid grid = new Ui.Grid(230, 170, 16);
        cards.clear();
        for (final Instance in : app.instances.of(app.version())) {
            final Widgets.InstanceCard c = new Widgets.InstanceCard(app, in);
            if (picked != null) { c.picked = picked; c.onPick = this::rebuild; }
            MouseAdapter drag = new MouseAdapter() {
                Point start;
                @Override public void mousePressed(MouseEvent e) { start = e.getPoint(); }
                @Override public void mouseDragged(MouseEvent e) {
                    if (start == null) return;
                    if (dragId == null && start.distance(e.getPoint()) < 6) return;
                    if (dragId == null) { dragId = in.id; c.pressed = false; c.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR)); }
                    dragOver(SwingUtilities.convertPoint(c, e.getPoint(), c.getParent()));
                }
                @Override public void mouseReleased(MouseEvent e) {
                    start = null;
                    if (dragId != null) { c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); drop(); }
                }
            };
            c.addMouseListener(drag);
            c.addMouseMotionListener(drag);
            cards.add(c);
            grid.add(c);
        }
        newCard = new Widgets.NewCard(new Runnable() { public void run() { app.createInstance(); } });
        if (picked == null) grid.add(newCard);
        content.add(grid);
        content.revalidate();
        content.repaint();
    }

    /** Design check: drags card a onto the right half of card b with real mouse events. */
    void testDrag(int a, int b) {
        Widgets.InstanceCard from = cards.get(a), to = cards.get(b);
        Point target = SwingUtilities.convertPoint(to, to.getWidth() - 10, 30, from);
        long t = System.currentTimeMillis();
        from.dispatchEvent(new MouseEvent(from, MouseEvent.MOUSE_PRESSED, t, InputEvent.BUTTON1_DOWN_MASK, 20, 30, 1, false, MouseEvent.BUTTON1));
        from.dispatchEvent(new MouseEvent(from, MouseEvent.MOUSE_DRAGGED, t + 50, InputEvent.BUTTON1_DOWN_MASK, 40, 30, 0, false, 0));
        from.dispatchEvent(new MouseEvent(from, MouseEvent.MOUSE_DRAGGED, t + 100, InputEvent.BUTTON1_DOWN_MASK, target.x, target.y, 0, false, 0));
        from.dispatchEvent(new MouseEvent(from, MouseEvent.MOUSE_RELEASED, t + 150, 0, target.x, target.y, 1, false, MouseEvent.BUTTON1));
    }

    /** Design check: selection mode with the n-th instance ticked. */
    void testSelect(int n) {
        picked = new java.util.LinkedHashSet<String>();
        java.util.List<Instance> all = app.instances.of(app.version());
        if (n < all.size()) picked.add(all.get(n).id);
        rebuild();
    }

    private Ui.Row toolbar() {
        Ui.Row r = new Ui.Row(8);
        if (picked == null) {
            r.add(new Ui.Button("Select", Icons.CHECK.size(13), Ui.Button.SECONDARY, 34, () -> { picked = new java.util.LinkedHashSet<String>(); rebuild(); }));
            r.add(new Ui.Button("Free up space", Icons.TRASH.size(13), Ui.Button.SECONDARY, 34, () -> FreeSpace.open(app, app.version(), null)));
            return r;
        }
        final java.util.List<Instance> all = app.instances.of(app.version());
        final java.util.List<Instance> sel = new java.util.ArrayList<Instance>();
        for (Instance in : all) if (picked.contains(in.id)) sel.add(in);
        r.add(new Ui.Button(sel.size() == all.size() ? "Select none" : "Select all", null, Ui.Button.GHOST, 34, () -> {
            if (picked.size() == all.size()) picked.clear(); else for (Instance in : all) picked.add(in.id);
            rebuild();
        }));
        Ui.Button left = new Ui.Button("Move left", Icons.ARROW_LEFT.size(13), Ui.Button.SECONDARY, 34, () -> move(-1));
        Ui.Button right = new Ui.Button("Move right", Icons.ARROW_RIGHT.size(13), Ui.Button.SECONDARY, 34, () -> move(1));
        Ui.Button rename = new Ui.Button("Rename", null, Ui.Button.SECONDARY, 34, () -> rename(sel));
        Ui.Button delete = new Ui.Button("Delete" + (sel.isEmpty() ? "" : " " + sel.size()), Icons.TRASH.size(13), Ui.Button.DANGER, 34, () -> delete(sel));
        left.setEnabled(!sel.isEmpty()); right.setEnabled(!sel.isEmpty()); rename.setEnabled(!sel.isEmpty()); delete.setEnabled(!sel.isEmpty());
        r.add(left); r.add(right); r.add(rename); r.add(delete);
        Ui.Button free = new Ui.Button("Free up space", null, Ui.Button.SECONDARY, 34, () -> FreeSpace.open(app, app.version(), sel));
        free.setEnabled(!sel.isEmpty());
        r.add(free);
        r.add(new Ui.Button("Done", null, Ui.Button.PRIMARY, 34, () -> { picked = null; rebuild(); app.refresh(); }));
        return r;
    }

    /** Shifts the selected instances one place left or right, keeping their order. */
    private void move(int dir) {
        java.util.List<Instance> list = app.instances.of(app.version());
        if (dir < 0) {
            for (int i = 1; i < list.size(); i++)
                if (picked.contains(list.get(i).id) && !picked.contains(list.get(i - 1).id)) java.util.Collections.swap(list, i, i - 1);
        } else {
            for (int i = list.size() - 2; i >= 0; i--)
                if (picked.contains(list.get(i).id) && !picked.contains(list.get(i + 1).id)) java.util.Collections.swap(list, i, i + 1);
        }
        for (Instance other : app.instances.all()) if (!other.version.equals(app.version().id)) list.add(other);
        app.instances.reorder(list);
        rebuild();
    }

    /** One name for one instance; several get the name with a number each. */
    private void rename(java.util.List<Instance> sel) {
        if (sel.isEmpty()) return;
        String name = Dialogs.prompt(app.frame, sel.size() == 1 ? "Rename instance" : "Rename " + sel.size() + " instances",
                sel.size() == 1 ? "A new name for " + sel.get(0).name + "." : "They'll be numbered: Name 1, Name 2…", sel.get(0).name, "Rename");
        if (name == null || name.trim().isEmpty()) return;
        for (int i = 0; i < sel.size(); i++) { sel.get(i).name = sel.size() == 1 ? name.trim() : name.trim() + " " + (i + 1); sel.get(i).save(); }
        rebuild();
        app.refresh();
    }

    private void delete(java.util.List<Instance> sel) {
        if (sel.isEmpty()) return;
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < sel.size() && i < 5; i++) names.append(i == 0 ? "" : ", ").append(sel.get(i).name);
        if (sel.size() > 5) names.append(" and ").append(sel.size() - 5).append(" more");
        if (!Dialogs.confirm(app.frame, "Delete " + (sel.size() == 1 ? "instance" : sel.size() + " instances") + "?",
                names + " will move to the " + Platform.trashName() + " with their mods, worlds and settings. You can restore them from there.", "Move to the " + Platform.trashName() + "")) return;
        for (Instance in : sel) {
            try { app.instances.delete(in); picked.remove(in.id); app.log.line("Moved " + in.name + " to the " + Platform.trashName() + "."); }
            catch (Exception e) { app.setStatus("Couldn't delete " + in.name + ": " + e.getMessage(), Ui.RED); }
        }
        java.util.List<Instance> left = app.instances.of(app.version());
        if (!left.isEmpty() && app.instances.get(app.settings.selectedInstance) != null && !app.settings.selectedInstance.equals(app.instances.get(app.settings.selectedInstance).id))
            app.select(left.get(0));
        else if (!left.isEmpty() && !contains(left, app.settings.selectedInstance)) app.select(left.get(0));
        rebuild();
        app.refresh();
    }

    private static boolean contains(java.util.List<Instance> l, String id) { for (Instance i : l) if (i.id.equals(id)) return true; return false; }

    /** The main versions changed (right click → Replace): redraw the cards. */
    void versionsChanged() { if (versions != null) { versions.sync(); versions.repaint(); } }
}
