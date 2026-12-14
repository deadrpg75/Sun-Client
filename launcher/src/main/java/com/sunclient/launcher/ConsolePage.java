package com.sunclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.io.File;

/** Launcher and game output. */
final class ConsolePage extends JPanel {
    private final JTextArea text = Ui.console();

    ConsolePage(final LauncherWindow app) {
        super(new BorderLayout());
        setOpaque(false);
        Ui.Col head = new Ui.Col(0, 40, 64, 18, 64);
        head.add(Ui.natural(Ui.eyebrow("Logs", Icons.TERMINAL.size(14).tint(Ui.TEXT_2))));
        head.add(Ui.gap(12));
        Ui.Row title = new Ui.Row(8);
        title.add(Ui.flex(Ui.displayLabel("Console", Ui.LIGHT_W, 44f, Ui.TEXT)));
        final Ui.Button copyBtn = new Ui.Button("Copy", null, Ui.Button.SECONDARY, 32, null);
        copyBtn.action = () -> {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text.getText()), null);
            copyBtn.setText("Copied!");
            new javax.swing.Timer(2000, e -> { ((javax.swing.Timer) e.getSource()).stop(); copyBtn.setText("Copy"); }).start();
        };
        title.add(copyBtn);
        title.add(new Ui.Button("Clear", null, Ui.Button.GHOST, 32, new Runnable() { public void run() { text.setText(""); } }));
        title.add(new Ui.Button("Game logs", Icons.FOLDER.size(15), Ui.Button.GHOST, 32, new Runnable() {
            public void run() { app.openFolder(new File(app.selected().dir, "logs")); }
        }));
        head.add(title);
        add(head, BorderLayout.NORTH);

        Ui.Card card = new Ui.Card(new BorderLayout());
        card.fill = Ui.alpha(Ui.SURFACE, 230);
        card.add(Ui.scroll(text));
        JPanel pad = new JPanel(new BorderLayout());
        pad.setOpaque(false);
        pad.setBorder(BorderFactory.createEmptyBorder(0, 64, 40, 64));
        pad.add(card);
        add(pad, BorderLayout.CENTER);
    }

    void append(String s) {
        text.append(s + "\n");
        if (text.getLineCount() > 6000) {
            try { text.replaceRange("", 0, text.getLineEndOffset(1000)); } catch (Exception ignored) {}
        }
        text.setCaretPosition(text.getDocument().getLength());
    }
}
