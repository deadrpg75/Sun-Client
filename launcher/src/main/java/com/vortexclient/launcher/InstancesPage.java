package com.vortexclient.launcher;

import javax.swing.*;
import java.awt.*;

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

    void rebuild() {
        content.removeAll();
        content.add(Ui.natural(Ui.eyebrow("Your instances", Icons.BOX.size(13).tint(Ui.TEXT_2))));
        content.add(Ui.gap(12));
        content.add(Ui.displayLabel("Instances", Ui.LIGHT_W, 44f, Ui.TEXT));
        content.add(Ui.gap(6));
        content.add(Ui.label("Each one has its own mods, resource packs, shaders, maps and settings. Click to open, the dot shows the one Play starts.",
                Ui.REGULAR, 15f, Ui.MUTED));
        content.add(Ui.gap(26));
        Ui.Grid grid = new Ui.Grid(230, 170, 16);
        for (final Instance in : app.instances.all()) grid.add(new Widgets.InstanceCard(app, in));
        newCard = new Widgets.NewCard(new Runnable() { public void run() { app.createInstance(); } });
        grid.add(newCard);
        content.add(grid);
        content.revalidate();
        content.repaint();
    }
}
