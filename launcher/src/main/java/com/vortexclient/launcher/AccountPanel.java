package com.vortexclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Settings → Account: your Microsoft accounts and Sign in with Microsoft (device code: the code is copied and
 * microsoft.com/link opens). The offline name field shows while offline play is allowed (Accounts.offlineAllowed:
 * until Mojang approves the app ID, in development, or in a build without an app ID).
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
        if (!acc.list.isEmpty()) {
            Ui.Row chips = new Ui.Row(6);
            for (final Accounts.Account a : acc.list) {
                String label = a.name + (a.microsoft() ? "  ✓" : "  · offline");
                boolean on = sel != null && a.uuid.equals(sel.uuid);
                boolean usable = a.microsoft() || acc.offlineAllowed();
                chips.add(new Ui.Button(label, Icons.USER.size(13), on ? Ui.Button.ACCENT_KIND : Ui.Button.SECONDARY, 34, () -> {
                    if (!usable) { say("Only Microsoft accounts that own Minecraft can play.", Ui.RED); return; }
                    acc.select(a, app.settings);
                    app.refresh();
                    build();
                }));
            }
            add(chips);
        }

        Ui.Row actions = new Ui.Row(6);
        if (!signing) {
            actions.add(new Ui.Button("Sign in with Microsoft", null, Ui.Button.PRIMARY, 34, this::startSignIn));
            if (sel != null && sel.microsoft()) {
                actions.add(new Ui.Button("Sign out", null, Ui.Button.GHOST, 34, () -> {
                    acc.remove(sel, app.settings);
                    say("Signed out of " + sel.name + ".", Ui.MUTED);
                    app.refresh();
                    build();
                }));
            }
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

        // Offline name
        Accounts.Account off = acc.offlineAccount();
        if (acc.offlineAllowed()) {
            Ui.Row r = new Ui.Row(6);
            final Ui.Field name = new Ui.Field(off != null ? off.name : "", "Offline name", Icons.USER);
            name.setPreferredSize(new Dimension(190, 34));
            Runnable use = () -> {
                String n = name.getText().trim();
                if (!GameLauncher.VALID_NAME.matcher(n).matches()) { say("Names are 3–16 letters, numbers or _.", Ui.RED); return; }
                acc.setOffline(n, true, app.settings);
                say("Playing offline as " + n + ".", Ui.MUTED);
                app.refresh();
                build();
            };
            name.addActionListener(e -> use.run());
            r.add(name);
            r.add(new Ui.Button("Use offline", null, Ui.Button.SECONDARY, 34, use));
            add(r);
            if (!Microsoft.APPROVED && Microsoft.configured())
                add(new Ui.Para("Offline names work until Microsoft sign-in opens for Sun Client. After that, you'll need a Microsoft account that owns Minecraft.",
                        Ui.font(Ui.REGULAR, 12.5f), Ui.MUTED, 3, 300));
        }

        if (!status.isEmpty()) add(new Ui.Para(status, Ui.font(Ui.REGULAR, 12.5f), statusColor, 4, 300));
        revalidate();
        repaint();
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
