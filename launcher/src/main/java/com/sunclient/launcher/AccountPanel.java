package com.sunclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Settings → Account: your Microsoft accounts and Sign in with Microsoft (device code: the code is copied and
 * microsoft.com/link opens), and up to three offline accounts while a Microsoft account is signed in.
 */
final class AccountPanel extends Ui.Col {
    private final LauncherWindow app;
    private AtomicBoolean cancel;
    private Microsoft.DeviceCode code;
    private boolean signing;
    private String status = "";
    private Color statusColor = Ui.MUTED;

    AccountPanel(LauncherWindow app) {
        super(10);
        this.app = app;
        build();
    }

    private void build() {
        removeAll();
        final Accounts acc = app.settings.accounts;
        final Accounts.Account sel = acc.selected();

        // Your accounts: click one to play with it.
        for (final Accounts.Account a : acc.list) {
            boolean on = a == sel;
            final boolean usable = acc.usable(a);
            Ui.Row row = new Ui.Row(6);
            row.add(new Ui.Button(a.name + (a.microsoft() ? "  ✓" : usable ? "  · offline" : "  · locked"), Icons.USER.size(13),
                    on ? Ui.Button.ACCENT_KIND : Ui.Button.SECONDARY, 34, () -> {
                if (!usable) { say("Sign in with a Microsoft account that owns Minecraft to use offline accounts.", Ui.RED); build(); return; }
                app.switchAccount(a);
            }));
            if (a.microsoft()) {
                row.add(new Ui.Button("Sign out", null, Ui.Button.GHOST, 34, () -> remove(acc, a, "Signed out of " + a.name + ".")));
            } else {
                if (usable) row.add(new Ui.Button("Rename", null, Ui.Button.GHOST, 34, () -> {
                    String n = Dialogs.prompt(app.frame, "Rename " + a.name, "In your worlds a new name counts as another player.", a.name, "Rename");
                    if (n == null || n.trim().equals(a.name)) return;
                    String problem = acc.renameOffline(a, n.trim(), app.settings);
                    say(problem != null ? problem : "Renamed to " + a.name + ".", problem != null ? Ui.RED : Ui.MUTED);
                    app.refresh();
                    build();
                }));
                row.add(new Ui.Button("Remove", null, Ui.Button.GHOST, 34, () -> remove(acc, a, "Removed " + a.name + ".")));
            }
            add(row);
        }

        Ui.Row actions = new Ui.Row(6);
        if (!signing) {
            actions.add(new Ui.Button(acc.microsoftAccounts().isEmpty() ? "Sign in with Microsoft" : "Add a Microsoft account", null, Ui.Button.PRIMARY, 34, this::startSignIn));
        } else {
            actions.add(new Ui.Button("Cancel", null, Ui.Button.SECONDARY, 34, () -> {
                if (cancel != null) cancel.set(true);
                signing = false;
                code = null;
                say("Sign-in cancelled.", Ui.MUTED);
                build();
            }));
        }
        add(actions);

        if (signing) {
            if (code == null) {
                add(Ui.label("Asking Microsoft for a sign-in code…", Ui.REGULAR, 13f, Ui.MUTED));
            } else {
                add(Ui.label("Go to " + shortUrl(code.verificationUri) + " and enter this code:", Ui.REGULAR, 13f, Ui.TEXT_2));
                add(Ui.label(code.userCode, Ui.BOLD, 26f, Ui.TEXT));
                Ui.Row r = new Ui.Row(6);
                final Ui.Button copyBtn = new Ui.Button("Copy code", null, Ui.Button.SECONDARY, 32, null);
                copyBtn.action = () -> {
                    copy(code.userCode);
                    copyBtn.setText("Copied!");
                    new javax.swing.Timer(2000, e -> { ((javax.swing.Timer) e.getSource()).stop(); copyBtn.setText("Copy code"); }).start();
                };
                r.add(copyBtn);
                r.add(new Ui.Button("Open page", null, Ui.Button.SECONDARY, 32, () -> browse(code.verificationUri)));
                add(r);
                add(Ui.label("Waiting for you to finish signing in…", Ui.REGULAR, 12.5f, Ui.MUTED));
            }
        }

        // Offline accounts
        int offline = acc.offlineAccounts().size();
        if (acc.offlineAllowed() && offline < Accounts.MAX_OFFLINE) {
            Ui.Row r = new Ui.Row(6);
            final Ui.Field name = new Ui.Field("", "Offline name", Icons.USER);
            name.setPreferredSize(new Dimension(190, 34));
            Runnable add = () -> {
                String n = name.getText().trim(), problem = acc.addOffline(n, app.settings);
                say(problem != null ? problem : "Playing offline as " + n + ".", problem != null ? Ui.RED : Ui.MUTED);
                app.refresh();
                build();
            };
            name.addActionListener(e -> add.run());
            r.add(name);
            r.add(new Ui.Button("Add offline", null, Ui.Button.SECONDARY, 34, add));
            add(r);
        }
        String about = !acc.offlineAllowed() ? "Sign in with a Microsoft account that owns Minecraft to play" + (offline > 0 ? " and unlock your offline accounts." : ". You can add offline accounts after that.")
                : offline + " of " + Accounts.MAX_OFFLINE + " offline accounts. They work in singleplayer and on servers that allow them, without friends or parties.";
        add(new Ui.Para(about, Ui.font(Ui.REGULAR, 12.5f), Ui.MUTED, 3, 300));

        if (!status.isEmpty()) add(new Ui.Para(status, Ui.font(Ui.REGULAR, 12.5f), statusColor, 4, 300));
        revalidate();
        repaint();
    }

    /** The account changed somewhere else (the sidebar's switcher). */
    void changed() { build(); }

    private void remove(Accounts acc, Accounts.Account a, String done) {
        acc.remove(a, app.settings);
        say(done, Ui.MUTED);
        app.refresh();
        build();
    }

    private void startSignIn() {
        if (!Microsoft.configured()) {
            say("Microsoft sign-in isn't switched on in this build yet: it needs an app ID that Mojang has approved.", Ui.RED);
            build();
            return;
        }
        final AtomicBoolean c = new AtomicBoolean();
        cancel = c;
        signing = true;
        code = null;
        status = "";
        build();
        Thread t = new Thread(() -> {
            try {
                final Microsoft.DeviceCode d = Microsoft.startDeviceCode();
                SwingUtilities.invokeLater(() -> {
                    if (c.get()) return;
                    code = d;
                    copy(d.userCode);
                    browse(d.verificationUri);
                    say("The code is copied: paste it on the Microsoft page.", Ui.MUTED);
                    build();
                });
                Microsoft.Tokens tokens = Microsoft.pollDeviceCode(d, c);
                SwingUtilities.invokeLater(() -> { if (!c.get()) { say("Signing in to Minecraft…", Ui.MUTED); build(); } });
                final Microsoft.Profile p = Microsoft.minecraft(tokens);
                Accounts.connectSunNet(p);
                SwingUtilities.invokeLater(() -> {
                    if (c.get()) return;
                    app.settings.accounts.addMicrosoft(p, app.settings);
                    signing = false;
                    code = null;
                    say("Signed in as " + p.name + ". You're ready to play.", Ui.ACCENT);
                    app.refresh();
                    build();
                });
            } catch (final Exception e) {
                SwingUtilities.invokeLater(() -> {
                    if (c.get()) return;
                    signing = false;
                    code = null;
                    say(e instanceof Microsoft.AuthException ? e.getMessage() : "Sign-in failed: " + e.getMessage(), Ui.RED);
                    build();
                });
            }
        }, "microsoft-sign-in");
        t.setDaemon(true);
        t.start();
    }

    private void say(String s, Color c) {
        status = s;
        statusColor = c;
        if (c == Ui.RED) app.setStatus(s, Ui.RED);
    }

    private static String shortUrl(String url) {
        return url == null ? "microsoft.com/link" : url.replaceFirst("^https?://(www\\.)?", "");
    }

    private static void copy(String s) {
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(s), null);
        } catch (Exception ignored) {
        }
    }

    private void browse(String url) {
        try {
            Platform.browse(url);
        } catch (Exception e) {
            say("Open " + url + " in your browser.", Ui.MUTED);
        }
    }
}
