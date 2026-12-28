package com.sunclient.launcher;

import com.sunclient.net.SunNet;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.util.List;

/**
 * Friends (SunNet): sign in with your Microsoft account, pick your Sun Client username, set your status, see who's online (in the
 * launcher or in game), add friends by Sun Client username, and run your party: invites, promote (you become a
 * member), remove, view someone's profile.
 */
final class FriendsPage extends JPanel {
    private static final String[] STATUS_IDS = {"online", "idle", "dnd", "offline"};
    private static final String[] STATUS_NAMES = {"Online", "Idle", "Do not disturb", "Appear offline"};

    private final LauncherWindow app;
    private final Ui.ScrollCol content = new Ui.ScrollCol(0, 40, 64, 56, 64);
    private final JLabel note = Ui.label(" ", Ui.MEDIUM, 13f, Ui.MUTED);
    private final Timer throttle;
    private boolean busy;

    FriendsPage(LauncherWindow app) {
        super(new BorderLayout());
        this.app = app;
        setOpaque(false);
        add(Ui.scroll(content), BorderLayout.CENTER);
        throttle = new Timer(250, e -> rebuild());
        throttle.setRepeats(false);
        SunNet net = app.net;
        if (net != null) net.addListener(() -> SwingUtilities.invokeLater(() -> { if (isShowing() && !throttle.isRunning()) throttle.start(); }));
        rebuild();
    }

    static Color dot(String state) {
        return "online".equals(state) ? new Color(0x34C759) : "idle".equals(state) ? new Color(0xFFC83A) : "dnd".equals(state) ? new Color(0xFF453A) : new Color(0x8A8F9C);
    }

    /** Runs a SunNet action off the UI thread; shows what happened under the header. */
    private void run(String doing, final Action a) {
        if (busy) return;
        busy = true;
        note.setText(doing);
        note.setForeground(Ui.MUTED);
        new Thread(() -> {
            String msg;
            Color c = Ui.ACCENT;
            try { msg = a.run(); } catch (Exception e) { msg = e.getMessage() == null ? e.toString() : e.getMessage(); c = Ui.RED; }
            final String m = msg == null ? " " : msg;
            final Color col = c;
            SwingUtilities.invokeLater(() -> { busy = false; note.setText(m); note.setForeground(col); rebuild(); });
        }, "sunnet-action").start();
    }

    interface Action { String run() throws Exception; }

    void rebuild() {
        content.removeAll();
        content.add(Ui.natural(Ui.eyebrow("SunNet", Icons.USER.size(13).tint(Ui.TEXT_2))));
        content.add(Ui.gap(12));
        content.add(Ui.displayLabel("Friends", Ui.LIGHT_W, 44f, Ui.TEXT));
        content.add(Ui.gap(6));
        content.add(Ui.label("Your Sun Client account: friends, status and parties, in the launcher and in game.", Ui.REGULAR, 15f, Ui.MUTED));
        content.add(Ui.gap(8));
        content.add(note);
        content.add(Ui.gap(14));
        if (!SunNet.SOON) { minecraftAccount(); content.add(Ui.gap(12)); }
        SunNet net = app.net;
        if (SunNet.SOON) soon();
        else if (net == null || !net.configured()) setup();
        else if (!net.signedIn()) signIn(net);
        else if (net.sunName().isEmpty()) {
            if (!net.live()) content.add(Ui.label("Connecting…", Ui.MEDIUM, 14f, Ui.MUTED));
            else chooseName(net);
        } else signedIn(net);
        content.revalidate();
        content.repaint();
    }

    // ------------------------------------------------------------------ Minecraft account (Microsoft)

    /** The Microsoft account you play with: who's signed in, or a button to Settings → Account. */
    private void minecraftAccount() {
        Accounts.Account a = app.settings.accounts.selected();
        boolean ms = a != null && a.microsoft();
        Ui.Row r = new Ui.Row(12);
        Ui.Col who = new Ui.Col(2);
        who.add(Ui.label(ms ? "Minecraft account: " + a.name : "Sign in with Microsoft", Ui.SEMIBOLD, 16f, Ui.TEXT));
        who.add(Ui.label(ms ? "Signed in with Microsoft  ·  owns Minecraft: Java Edition"
                : a != null && app.settings.accounts.usable(a) ? "You're on an offline account. Friends and parties need a Microsoft account."
                : "Sun Client only works with a Microsoft account that owns Minecraft: Java Edition.", Ui.REGULAR, 13f, Ui.MUTED));
        r.add(Ui.flex(who));
        r.add(new Ui.Button(ms ? "Manage" : "Sign in with Microsoft", Icons.USER.size(14),
                ms ? Ui.Button.SECONDARY : Ui.Button.PRIMARY, 38, () -> app.showAccount()));
        content.add(card(r));
    }

    // ------------------------------------------------------------------ not set up / signed out / username

    private void soon() {
        Ui.Col c = new Ui.Col(10);
        c.add(Ui.label("Coming soon", Ui.SEMIBOLD, 20f, Ui.TEXT));
        c.add(new Ui.Para("Friends, status, parties and invites arrive in a later update, together with seeing each other's capes and "
                + "cosmetics in game. The launcher will update itself when they're ready.", Ui.font(Ui.REGULAR, 13.5f), Ui.MUTED, 3, 560));
        content.add(card(c));
    }

    private void setup() {
        Ui.Col c = new Ui.Col(10);
        c.add(Ui.label("SunNet isn't connected yet", Ui.SEMIBOLD, 16f, Ui.TEXT));
        c.add(new Ui.Para("Friends, status and parties run on a free Firebase project. Create one (about 5 minutes, free), "
                + "then put its details in sunnet.properties in the Sun Client data folder. The guide walks you through it.",
                Ui.font(Ui.REGULAR, 13.5f), Ui.MUTED, 3, 560));
        Ui.Row r = new Ui.Row(8);
        r.add(new Ui.Button("Open the setup guide", null, Ui.Button.PRIMARY, 36, () -> app.openUrl("https://github.com/deadrpg75/Sun/blob/main/docs/SUNNET.md")));
        r.add(new Ui.Button("Open data folder", Icons.FOLDER.size(14), Ui.Button.SECONDARY, 36, () -> app.openFolder(app.paths.base)));
        c.add(Ui.natural(r));
        content.add(card(c));
    }

    private void signIn(final SunNet net) {
        Ui.Col c = new Ui.Col(10);
        c.add(Ui.label("Sign in to Sun Client", Ui.SEMIBOLD, 16f, Ui.TEXT));
        c.add(new Ui.Para("Uses the Microsoft account you play Minecraft with. Friends can add you to their party by your Minecraft name, "
                + "your Sun Client username or your Sun ID.", Ui.font(Ui.REGULAR, 13.5f), Ui.MUTED, 3, 560));
        Accounts.Account acc = app.settings.accounts.selected();
        if (acc != null && acc.microsoft()) {
            c.add(Ui.natural(new Ui.Button("Continue as " + acc.name, Icons.USER.size(14), Ui.Button.PRIMARY, 38, () ->
                    run("Signing in with Microsoft…", () -> { app.settings.accounts.connectSunNet(); app.notificationsReady(); return "Signed in"; }))));
        } else {
            c.add(Ui.natural(new Ui.Button("Sign in with Microsoft", Icons.USER.size(14), Ui.Button.PRIMARY, 38, () -> app.showAccount())));
        }
        if (net.config.testServer()) {
            final Ui.Field email = new Ui.Field("", "Email (test server)", Icons.USER);
            email.setPreferredSize(new Dimension(280, 36));
            Ui.Row r = new Ui.Row(8);
            r.add(email);
            r.add(new Ui.Button("Developer sign-in", null, Ui.Button.SECONDARY, 36, () ->
                    run("Signing in…", () -> { net.signInDeveloper(email.getText().trim()); app.notificationsReady(); return "Signed in"; })));
            c.add(Ui.natural(r));
        }
        content.add(card(c));
    }

    private void chooseName(final SunNet net) {
        Ui.Col c = new Ui.Col(10);
        c.add(Ui.label("Choose your Sun Client username", Ui.SEMIBOLD, 16f, Ui.TEXT));
        c.add(new Ui.Para("3-16 letters, numbers or _. It's how friends add you and how you show up in parties. You can change it later.",
                Ui.font(Ui.REGULAR, 13.5f), Ui.MUTED, 2, 560));
        final Ui.Field name = new Ui.Field(app.settings.username, "Sun Client username", Icons.USER);
        name.setPreferredSize(new Dimension(260, 36));
        Ui.Row r = new Ui.Row(8);
        r.add(name);
        r.add(new Ui.Button("Claim", null, Ui.Button.PRIMARY, 36, () -> run("Checking…", () -> { net.claimName(name.getText().trim()); publish(); return "You're " + name.getText().trim(); })));
        c.add(Ui.natural(r));
        content.add(card(c));
    }

    private void publish() {
        try { app.net.publish(app.settings.username, app.settings.skinName.isEmpty() ? app.settings.username : app.settings.skinName, "none", "stand"); }
        catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ signed in

    private boolean renaming;

    private void signedIn(final SunNet net) {
        // you: name, status, idle invites, sign out
        SunNet.Person me = net.me();
        Ui.Row you = new Ui.Row(14);
        you.add(new Badge(me.sunName, net.status()));
        Ui.Col who = new Ui.Col(2);
        who.add(Ui.label(me.sunName, Ui.SEMIBOLD, 16f, Ui.TEXT));
        who.add(Ui.label("ID  " + (me.sunId.isEmpty() ? "…" : me.sunId) + "  ·  " + net.email() + (me.mcName.isEmpty() ? "" : "  ·  Minecraft: " + me.mcName), Ui.REGULAR, 12.5f, Ui.MUTED));
        you.add(Ui.flex(who));
        int si = 0;
        for (int i = 0; i < STATUS_IDS.length; i++) if (STATUS_IDS[i].equals(net.status())) si = i;
        Ui.Select status = new Ui.Select("Status", STATUS_NAMES, si, i -> run("Updating status…", () -> { net.setStatus(STATUS_IDS[i]); return "You're " + STATUS_NAMES[i].toLowerCase(); }));
        status.setPreferredSize(new Dimension(220, 36));
        you.add(status);
        if (!me.sunId.isEmpty()) {
            final Ui.Button idBtn = new Ui.Button("Copy ID", null, Ui.Button.GHOST, 36, null);
            idBtn.action = () -> {
                java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(me.sunId), null);
                note.setText("Copied your Sun ID " + me.sunId + ". Friends can add you by it, or by your username.");
                note.setForeground(Ui.ACCENT);
                idBtn.setText("Copied!");
                new javax.swing.Timer(2000, e -> { ((javax.swing.Timer) e.getSource()).stop(); idBtn.setText("Copy ID"); }).start();
            };
            you.add(idBtn);
        }
        you.add(new Ui.Button(renaming ? "Cancel" : "Change username", null, Ui.Button.SECONDARY, 36, () -> { renaming = !renaming; rebuild(); }));
        you.add(new Ui.Button("Sign out", null, Ui.Button.GHOST, 36, () -> run("Signing out…", () -> { renaming = false; net.signOut(); return "Signed out"; })));
        content.add(card(you));
        if (renaming) {
            // a new Sun Client username: friends keep you (they're linked to your account, not the name), the old
            // name is freed for someone else
            content.add(Ui.gap(6));
            Ui.Col rc = new Ui.Col(8);
            rc.add(Ui.label("New Sun Client username", Ui.SEMIBOLD, 14f, Ui.TEXT));
            final long next = net.nextNameChange();
            rc.add(Ui.label(next > 0
                    ? "You changed it recently. You can change it again on " + new java.text.SimpleDateFormat("d MMMM").format(new java.util.Date(next)) + " (once every two weeks). Your ID never changes."
                    : "3-16 letters, numbers or _. Once every two weeks. Your ID, friends and party stay; your old name becomes free for others.", Ui.REGULAR, 12.5f, Ui.MUTED));
            final Ui.Field nn = new Ui.Field(me.sunName, "Sun Client username", Icons.USER);
            nn.setPreferredSize(new Dimension(260, 36));
            Ui.Row rr = new Ui.Row(8);
            rr.add(nn);
            Ui.Button save = new Ui.Button("Save", null, Ui.Button.PRIMARY, 36, () -> {
                final String want = nn.getText().trim();
                if (want.equals(me.sunName)) { renaming = false; rebuild(); return; }
                run("Checking…", () -> { net.claimName(want); renaming = false; return "You're now " + want; });
            });
            save.setEnabled(next == 0);
            rr.add(save);
            rc.add(Ui.natural(rr));
            content.add(card(rc));
        }
        content.add(Ui.gap(6));
        Ui.Row idle = new Ui.Row(10);
        idle.add(new Ui.Toggle(net.idleInvites(), on -> run("Saving…", () -> { net.setIdleInvites(on); return on ? "Party invites will notify you while idle" : "No party notifications while idle"; })));
        idle.add(Ui.label("Party invite notifications while Idle  ·  Do not disturb and Appear offline never notify", Ui.REGULAR, 12.5f, Ui.MUTED));
        content.add(Ui.natural(idle));
        content.add(Ui.gap(22));

        // invites
        List<SunNet.Invite> invites = net.invites();
        if (!invites.isEmpty()) {
            content.add(Widgets.header("Party invites", null));
            content.add(Ui.gap(8));
            for (final SunNet.Invite i : invites) {
                Ui.Row r = row();
                r.add(Ui.flex(Ui.label((i.fromName.isEmpty() ? "Someone" : i.fromName) + " invited you to their party", Ui.MEDIUM, 14f, Ui.TEXT)));
                r.add(new Ui.Button("Join", null, Ui.Button.PRIMARY, 32, () -> run("Joining…", () -> { net.acceptInvite(i.party); return "You joined " + i.fromName + "'s party"; })));
                r.add(new Ui.Button("Decline", null, Ui.Button.GHOST, 32, () -> run("…", () -> { net.declineInvite(i.party); return null; })));
                r.add(new Ui.Button(net.snoozedUntil(i.from) > 0 ? "Snoozed" : "Snooze 5 min", null, Ui.Button.GHOST, 32, () -> run("…", () -> {
                    net.snooze(i.from); return "Invites from " + (i.fromName.isEmpty() ? "them" : i.fromName) + " are quiet for 5 minutes"; })));
                content.add(wrap(r));
            }
            content.add(Ui.gap(18));
        }

        // party
        final SunNet.Party party = net.party();
        final Ui.Field inv = new Ui.Field("", "Invite by username or ID", Icons.USER);
        inv.setPreferredSize(new Dimension(260, 34));
        Ui.Row partyTools = new Ui.Row(8);
        partyTools.add(inv);
        Runnable doInvite = () -> { final String w = inv.getText().trim(); if (!w.isEmpty()) run("Inviting…", () -> "Invited " + net.inviteByName(w)); };
        partyTools.add(new Ui.Button("Invite", Icons.PLUS.size(13), Ui.Button.PRIMARY, 34, doInvite));
        inv.addActionListener(e -> doInvite.run());
        if (!party.id.isEmpty()) partyTools.add(new Ui.Button("Leave party", null, Ui.Button.GHOST, 34, () -> run("Leaving…", () -> { net.leaveParty(); return "You left the party"; })));
        content.add(Widgets.header("Party  " + party.members.size() + "/" + SunNet.PARTY_MAX, partyTools));
        content.add(Ui.gap(8));
        for (final SunNet.Person m : party.members) {
            final boolean leader = m.uid.equals(party.leader), mine = m.uid.equals(net.uid());
            PersonRow r = new PersonRow(m, leader, mine ? "You" : null);
            r.action = () -> memberMenu(r, net, party, m);
            content.add(r);
        }
        if (party.members.size() == 1) content.add(Ui.label("Invite anyone signed in to Sun Client by their username or ID, or a friend below; up to " + SunNet.PARTY_MAX + " players.", Ui.REGULAR, 13f, Ui.MUTED));
        content.add(Ui.gap(22));

        // friends
        final Ui.Field add = new Ui.Field("", "Add a friend by username or ID", Icons.USER);
        add.setPreferredSize(new Dimension(300, 34));
        Ui.Row addRow = new Ui.Row(8);
        addRow.add(add);
        addRow.add(new Ui.Button("Add", Icons.PLUS.size(13), Ui.Button.PRIMARY, 34, () -> run("Sending…", () -> net.addFriend(add.getText().trim()))));
        add.addActionListener(e -> run("Sending…", () -> net.addFriend(add.getText().trim())));
        List<SunNet.Person> friends = net.friends();
        int online = 0;
        for (SunNet.Person p : friends) if (!"offline".equals(p.state)) online++;
        content.add(Widgets.header("Friends  ·  " + online + " online", addRow));
        content.add(Ui.gap(8));
        for (final SunNet.Request q : net.requests()) {
            Ui.Row r = row();
            r.add(Ui.flex(Ui.label((q.name.isEmpty() ? "Someone" : q.name) + " wants to be friends", Ui.MEDIUM, 14f, Ui.TEXT)));
            r.add(new Ui.Button("Accept", null, Ui.Button.PRIMARY, 32, () -> run("…", () -> { net.acceptRequest(q.uid); return "You're now friends with " + q.name; })));
            r.add(new Ui.Button("Decline", null, Ui.Button.GHOST, 32, () -> run("…", () -> { net.declineRequest(q.uid); return null; })));
            content.add(wrap(r));
        }
        if (friends.isEmpty()) content.add(Ui.label("No friends yet. Add someone by their Sun Client username or ID.", Ui.REGULAR, 13.5f, Ui.MUTED));
        for (final SunNet.Person f : friends) {
            boolean inParty = false;
            for (SunNet.Person m : party.members) if (m.uid.equals(f.uid)) inParty = true;
            final PersonRow r = new PersonRow(f, false, inParty ? "In your party" : null);
            r.action = () -> friendMenu(r, net, f);
            content.add(r);
        }
    }

    private void memberMenu(Component at, final SunNet net, SunNet.Party party, final SunNet.Person m) {
        JPopupMenu menu = Ui.popup();
        menu.add(new Ui.MenuRow("View profile", false, () -> { menu.setVisible(false); profile(m); }));
        boolean iLead = net.uid().equals(party.leader), mine = m.uid.equals(net.uid());
        if (iLead && !mine) {
            menu.add(new Ui.MenuRow("Promote to leader (you become a member)", false, () -> { menu.setVisible(false);
                run("Promoting…", () -> { net.promote(m.uid); return m.sunName + " leads the party now"; }); }));
            menu.add(new Ui.MenuRow("Remove from party", false, () -> { menu.setVisible(false);
                run("Removing…", () -> { net.kick(m.uid); return m.sunName + " was removed"; }); }));
        }
        if (mine && !party.id.isEmpty()) menu.add(new Ui.MenuRow("Leave party", false, () -> { menu.setVisible(false); run("Leaving…", () -> { net.leaveParty(); return "You left the party"; }); }));
        menu.show(at, 40, at.getHeight());
    }

    private void friendMenu(Component at, final SunNet net, final SunNet.Person f) {
        JPopupMenu menu = Ui.popup();
        menu.add(new Ui.MenuRow("View profile", false, () -> { menu.setVisible(false); profile(f); }));
        menu.add(new Ui.MenuRow("Invite to party", false, () -> { menu.setVisible(false); run("Inviting…", () -> { net.invite(f.uid); return "Invited " + f.sunName; }); }));
        menu.add(new Ui.MenuRow("Remove friend", false, () -> { menu.setVisible(false); run("Removing…", () -> { net.removeFriend(f.uid); return f.sunName + " removed"; }); }));
        menu.show(at, 40, at.getHeight());
    }

    /** Their card: Sun Client name, Minecraft name, status and what they're wearing. */
    private void profile(SunNet.Person p) {
        JPopupMenu menu = Ui.popup();
        Ui.Col c = new Ui.Col(6);
        c.setBorder(new EmptyBorder(12, 14, 12, 14));
        Ui.Row top = new Ui.Row(12);
        top.add(new Badge(p.sunName, p.state));
        Ui.Col n = new Ui.Col(2);
        n.add(Ui.label(p.sunName, Ui.SEMIBOLD, 16f, Ui.TEXT));
        n.add(Ui.label(p.statusText(), Ui.REGULAR, 12.5f, Ui.MUTED));
        top.add(n);
        c.add(Ui.natural(top));
        c.add(Ui.gap(6));
        c.add(Ui.label("Sun Client username:  " + p.sunName, Ui.REGULAR, 13f, Ui.TEXT_2));
        if (!p.sunId.isEmpty()) c.add(Ui.label("Sun ID:  " + p.sunId, Ui.REGULAR, 13f, Ui.TEXT_2));
        c.add(Ui.label("Minecraft username:  " + (p.mcName.isEmpty() ? "not set yet" : p.mcName), Ui.REGULAR, 13f, Ui.TEXT_2));
        c.add(Ui.gap(4));
        c.add(Ui.label("EQUIPPED", Ui.SEMIBOLD, 11f, Ui.ACCENT_TEXT));
        c.add(Ui.label("Skin:  " + (p.skin.isEmpty() ? "their own" : p.skin + "'s skin"), Ui.REGULAR, 13f, Ui.TEXT_2));
        c.add(Ui.label("Cape:  " + cape(p.cape), Ui.REGULAR, 13f, Ui.TEXT_2));
        c.add(Ui.label("Pose:  " + p.pose.substring(0, 1).toUpperCase() + p.pose.substring(1), Ui.REGULAR, 13f, Ui.TEXT_2));
        menu.add(c);
        menu.show(this, getWidth() / 2 - 150, 140);
    }

    private static String cape(String id) {
        if (id == null || id.isEmpty() || id.equals("none")) return "none";
        return "wings".equals(id) ? "Elytra Wings" : id.substring(0, 1).toUpperCase() + id.substring(1);
    }

    // ------------------------------------------------------------------ pieces

    private static Ui.Row row() { Ui.Row r = new Ui.Row(8); r.setBorder(new EmptyBorder(8, 14, 8, 10)); return r; }

    private static JComponent wrap(JComponent c) {
        Ui.Card card = new Ui.Card(new BorderLayout());
        card.add(c, BorderLayout.CENTER);
        card.setBorder(new EmptyBorder(0, 0, 0, 0));
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.setBorder(new EmptyBorder(0, 0, 6, 0));
        p.add(card, BorderLayout.CENTER);
        return p;
    }

    private static JComponent card(JComponent c) {
        Ui.Card card = new Ui.Card(new BorderLayout());
        card.setBorder(new EmptyBorder(16, 18, 16, 18));
        card.add(c, BorderLayout.CENTER);
        return card;
    }

    /** A round initial with a status dot. */
    static final class Badge extends JComponent {
        final String name, state;

        Badge(String name, String state) { this.name = name == null ? "?" : name; this.state = state; setPreferredSize(new Dimension(42, 42)); }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            g2.setPaint(new GradientPaint(0, 0, Ui.SUN_A, 40, 40, Ui.SUN_B));
            g2.fillOval(1, 1, 38, 38);
            g2.setFont(Ui.display(2, 17f));
            g2.setColor(new Color(0x22150A));
            String n = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(n, 20 - fm.stringWidth(n) / 2f, 20 + (fm.getAscent() - fm.getDescent()) / 2f);
            g2.setColor(Ui.SURFACE_SOLID);
            g2.fillOval(27, 27, 14, 14);
            g2.setColor(dot(state));
            g2.fillOval(29.5f > 0 ? 29 : 29, 29, 10, 10);
            g2.dispose();
        }
    }

    /** One person: badge, Sun Client name, Minecraft name and status, a crown for the party leader. Click for options. */
    final class PersonRow extends Ui.Hover {
        final SunNet.Person p;
        final boolean leader;
        final String tag;

        PersonRow(SunNet.Person p, boolean leader, String tag) {
            this.p = p; this.leader = leader; this.tag = tag;
            setPreferredSize(new Dimension(600, 58));
        }

        @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, 58); }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int w = getWidth(), h = getHeight() - 6;
            g2.setColor(hover ? Ui.SURFACE_2 : Ui.SURFACE);
            g2.fill(Ui.rr(0, 0, w, h, 10));
            Ui.hairline(g2, 0.5, 0.5, w - 1, h - 1, 10, Ui.BORDER);
            g2.setPaint(new GradientPaint(12, 9, Ui.SUN_A, 46, 43, Ui.SUN_B));
            g2.fillOval(12, 9, 34, 34);
            g2.setFont(Ui.display(2, 15f));
            g2.setColor(new Color(0x22150A));
            String n = p.sunName.isEmpty() ? "?" : p.sunName.substring(0, 1).toUpperCase();
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(n, 29 - fm.stringWidth(n) / 2f, 26 + (fm.getAscent() - fm.getDescent()) / 2f);
            g2.setColor(Ui.SURFACE_SOLID);
            g2.fillOval(34, 31, 13, 13);
            g2.setColor(dot(p.state));
            g2.fillOval(36, 33, 9, 9);
            float x = 60;
            if (leader) { crown(g2, x + 6, 16); x += 18; }
            g2.setFont(Ui.font(Ui.SEMIBOLD, 14.5f));
            g2.setColor(Ui.TEXT);
            g2.drawString(p.sunName.isEmpty() ? "(no username yet)" : p.sunName, x, 23);
            g2.setFont(Ui.font(Ui.REGULAR, 12.5f));
            g2.setColor(Ui.MUTED);
            g2.drawString(p.statusText() + (p.mcName.isEmpty() ? "" : "  ·  Minecraft: " + p.mcName), 60, 41);
            if (tag != null) {
                g2.setFont(Ui.font(Ui.SEMIBOLD, 11.5f));
                int tw = g2.getFontMetrics().stringWidth(tag) + 18;
                g2.setColor(Ui.alpha(Ui.ACCENT, 40));
                g2.fill(Ui.rr(w - tw - 40, h / 2f - 11, tw, 22, 11));
                g2.setColor(Ui.ACCENT_TEXT);
                Ui.textCentered(g2, tag, w - tw / 2f - 40, h / 2f);
            }
            Icons.CHEVRON_DOWN.paintIcon(this, g2, w - 28, h / 2 - 7);
            g2.dispose();
        }
    }

    static void crown(Graphics2D g2, float cx, float cy) {
        g2.setColor(new Color(0xFFC83A));
        g2.fillRect((int) (cx - 7), (int) cy, 14, 4);
        g2.fillRect((int) (cx - 7), (int) cy - 5, 3, 5);
        g2.fillRect((int) (cx - 1), (int) cy - 7, 3, 7);
        g2.fillRect((int) (cx + 4), (int) cy - 5, 3, 5);
    }
}
