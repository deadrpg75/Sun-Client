package com.sunclient.launcher;

import java.io.*;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Accounts (accounts.json, readable only by you): any number of Microsoft accounts that own Minecraft, plus up to
 * three offline accounts. Offline accounts can play while at least one Microsoft account is signed in here; without
 * one they stay in the list, locked. (-Dsun.devOffline=true, for test scripts, and builds without an app ID need none.)
 */
final class Accounts {
    static final String MICROSOFT = "microsoft", OFFLINE = "offline";
    /** Refresh the Minecraft token when it has less than this left. */
    static final long REFRESH_MARGIN = 60 * 60 * 1000L;
    static final int MAX_OFFLINE = 3;

    static final class Account {
        String type = OFFLINE, name = "", uuid = "", refreshToken = "", mcToken = "";
        long mcExpires;

        boolean microsoft() { return MICROSOFT.equals(type); }
    }

    /** What the game is launched with. */
    static final class Session {
        final String name, uuid, token, userType;

        Session(String name, String uuid, String token, String userType) {
            this.name = name;
            this.uuid = uuid;
            this.token = token;
            this.userType = userType;
        }

        boolean online() { return "msa".equals(userType); }

        static Session offline(String name) {
            return new Session(name, GameLauncher.offlineUuid(name), "0", "legacy");
        }
    }

    private final File file;
    final List<Account> list = new ArrayList<Account>();
    String selected = "";
    /** A Microsoft account that owns Minecraft has signed in here, which also proves the app ID is approved. */
    boolean verified;

    Accounts(Paths paths) {
        file = new File(paths.base, "accounts.json");
    }

    // ------------------------------------------------------------------ queries

    /** Offline accounts can play: a Microsoft account that owns Minecraft is signed in (others never get into the list). */
    boolean offlineAllowed() {
        return withoutMicrosoft() || !microsoftAccounts().isEmpty();
    }

    /** Test scripts, and builds that can't sign in with Microsoft at all. */
    private boolean withoutMicrosoft() {
        return !Microsoft.configured() || Boolean.getBoolean("sun.devOffline") || (!Microsoft.APPROVED && !verified);
    }

    boolean usable(Account a) { return a != null && (a.microsoft() || offlineAllowed()); }

    Account selected() {
        for (Account a : list) if (a.uuid.equals(selected)) return a;
        return list.isEmpty() ? null : list.get(0);
    }

    List<Account> offlineAccounts() {
        List<Account> out = new ArrayList<Account>();
        for (Account a : list) if (!a.microsoft()) out.add(a);
        return out;
    }

    List<Account> microsoftAccounts() {
        List<Account> out = new ArrayList<Account>();
        for (Account a : list) if (a.microsoft()) out.add(a);
        return out;
    }

    // ------------------------------------------------------------------ changes

    /**
     * Signs in to SunNet with this Microsoft sign-in (its ID token) when SunNet is set up and you're not signed in
     * yet, so friends and parties just work with the account you play on. Quiet on failure (shown on Friends).
     */
    static void connectSunNet(Microsoft.Profile p) {
        com.sunclient.net.SunNet n = com.sunclient.net.SunNet.current();
        if (n == null || !n.configured() || p == null || p.idToken == null || p.idToken.isEmpty()) return;
        try {
            if (!n.signedIn()) n.signInMicrosoft(p.idToken, p.name);
            else n.linkMinecraft(p.name);
        } catch (Exception e) {
            System.err.println("SunNet sign-in with Microsoft failed: " + e.getMessage());
        }
    }

    /** Signs in to SunNet with the selected Microsoft account (fresh tokens). Throws with a message for the player. */
    void connectSunNet() throws Exception {
        Account a = selected();
        if (a == null || !a.microsoft()) throw new Microsoft.AuthException("Sign in with Microsoft first (Settings → Account).");
        Microsoft.Tokens t = Microsoft.refresh(a.refreshToken);
        if (t.idToken.isEmpty()) throw new Microsoft.AuthException("Microsoft didn't send an ID token. Sign out and sign in with Microsoft again.");
        com.sunclient.net.SunNet n = com.sunclient.net.SunNet.current();
        if (n == null || !n.configured()) throw new Exception("SunNet isn't set up in this build.");
        n.signInMicrosoft(t.idToken, a.name);
    }

    /** Adds or updates a Microsoft account after sign-in and selects it. */
    void addMicrosoft(Microsoft.Profile p, Settings s) {
        Account a = null;
        for (Account x : list) if (x.microsoft() && x.uuid.equals(p.uuid)) a = x;
        if (a == null) {
            a = new Account();
            a.type = MICROSOFT;
            list.add(0, a);
        }
        a.name = p.name;
        a.uuid = p.uuid;
        a.mcToken = p.mcToken;
        a.mcExpires = p.mcExpires;
        if (p.refreshToken != null && !p.refreshToken.isEmpty()) a.refreshToken = p.refreshToken;
        if (p.owns) verified = true;
        select(a, s);
    }

    /** Adds an offline account and selects it. Returns what's wrong, or null when it worked. */
    String addOffline(String name, Settings s) {
        String problem = offlineProblem(name, null);
        if (problem != null) return problem;
        if (offlineAccounts().size() >= MAX_OFFLINE) return "You can have up to " + MAX_OFFLINE + " offline accounts. Remove one first.";
        Account a = new Account();
        a.name = name;
        a.uuid = GameLauncher.offlineUuid(name);
        list.add(a);
        select(a, s);
        return null;
    }

    /** Renames an offline account. The name decides its ID, so in worlds it counts as another player. */
    String renameOffline(Account a, String name, Settings s) {
        String problem = offlineProblem(name, a);
        if (problem != null) return problem;
        boolean on = a.uuid.equals(selected);
        a.name = name;
        a.uuid = GameLauncher.offlineUuid(name);
        if (on) select(a, s);
        else save();
        return null;
    }

    private String offlineProblem(String name, Account self) {
        if (!offlineAllowed()) return "Sign in with a Microsoft account that owns Minecraft first.";
        if (name == null || !GameLauncher.VALID_NAME.matcher(name).matches()) return "Names are 3–16 letters, numbers or _.";
        for (Account a : list) if (a != self && a.name.equalsIgnoreCase(name)) return "You already have an account called " + a.name + ".";
        return null;
    }

    /** --username on the command line: that offline account, added if needed. */
    String useOffline(String name, Settings s) {
        for (Account a : offlineAccounts()) if (a.name.equals(name) && offlineAllowed()) { select(a, s); return null; }
        return addOffline(name, s);
    }

    void select(Account a, Settings s) {
        selected = a.uuid;
        s.username = a.name;
        save();
        s.save();
    }

    void remove(Account a, Settings s) {
        list.remove(a);
        if (a.uuid.equals(selected)) {
            Account next = list.isEmpty() ? null : list.get(0);
            selected = next == null ? "" : next.uuid;
            if (next != null) s.username = next.name;
            s.save();
        }
        save();
    }

    /**
     * The session to launch with: refreshes a Microsoft account's Minecraft token when needed (network),
     * and refuses offline names while they are locked.
     */
    Session session(Settings s, Installer.Log log) throws IOException {
        Account a = selected();
        if (a == null || !a.microsoft()) {
            if (!usable(a) && !withoutMicrosoft())
                throw new Microsoft.AuthException("Sign in with a Microsoft account that owns Minecraft: Java Edition (Settings → Account) to play.");
            return Session.offline(a != null ? a.name : s.username);
        }
        if (a.mcToken.isEmpty() || a.mcExpires - System.currentTimeMillis() < REFRESH_MARGIN) {
            if (a.refreshToken.isEmpty()) throw new Microsoft.AuthException("Your Microsoft sign-in expired. Sign in again in Settings → Account.");
            if (log != null) log.line("Refreshing Microsoft sign-in for " + a.name + "…");
            Microsoft.Profile p = Microsoft.minecraft(Microsoft.refresh(a.refreshToken));
            addMicrosoft(p, s);
            connectSunNet(p);
            a = selected();
        }
        return new Session(a.name, a.uuid, a.mcToken, "msa");
    }

    // ------------------------------------------------------------------ file

    Accounts load(Settings s) {
        list.clear();
        if (file.isFile()) {
            try {
                Map<String, Object> j = Json.obj(Json.parse(read(file)));
                selected = str(j.get("selected"));
                verified = Boolean.TRUE.equals(j.get("verified")) || "true".equals(str(j.get("verified")));
                for (Object o : Json.arr(j.get("accounts"))) {
                    Map<String, Object> m = Json.obj(o);
                    Account a = new Account();
                    a.type = MICROSOFT.equals(str(m.get("type"))) ? MICROSOFT : OFFLINE;
                    a.name = str(m.get("name"));
                    a.uuid = str(m.get("uuid"));
                    a.refreshToken = str(m.get("refreshToken"));
                    a.mcToken = str(m.get("mcToken"));
                    a.mcExpires = Json.num(m.get("mcExpires"));
                    if (!a.name.isEmpty() && !a.uuid.isEmpty()) list.add(a);
                }
            } catch (Exception ignored) {
            }
        }
        if (withoutMicrosoft() && list.isEmpty() && s.username != null && GameLauncher.VALID_NAME.matcher(s.username).matches()) {
            // first start with accounts: keep the old offline name
            Account a = new Account();
            a.name = s.username;
            a.uuid = GameLauncher.offlineUuid(s.username);
            list.add(a);
            selected = a.uuid;
        }
        Account sel = selected();
        if (sel != null) {
            selected = sel.uuid;
            s.username = sel.name;
        }
        return this;
    }

    void save() {
        Map<String, Object> j = new LinkedHashMap<String, Object>();
        j.put("selected", selected);
        j.put("verified", verified);
        List<Object> arr = new ArrayList<Object>();
        for (Account a : list) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("type", a.type);
            m.put("name", a.name);
            m.put("uuid", a.uuid);
            if (a.microsoft()) {
                m.put("refreshToken", a.refreshToken);
                m.put("mcToken", a.mcToken);
                m.put("mcExpires", a.mcExpires);
            }
            arr.add(m);
        }
        j.put("accounts", arr);
        try {
            file.getParentFile().mkdirs();
            File tmp = new File(file.getPath() + ".tmp");
            restrict(tmp);
            Writer w = new OutputStreamWriter(new FileOutputStream(tmp), Charset.forName("UTF-8"));
            try { w.write(Json.write(j)); } finally { w.close(); }
            restrict(tmp);
            if (file.exists() && !file.delete()) return;
            if (!tmp.renameTo(file)) return;
            restrict(file);
        } catch (IOException ignored) {
        }
    }

    /** Only you can read the file (it holds sign-in tokens). */
    private static void restrict(File f) {
        try {
            if (!f.exists()) f.createNewFile();
            f.setReadable(false, false);
            f.setWritable(false, false);
            f.setReadable(true, true);
            f.setWritable(true, true);
        } catch (IOException ignored) {
        }
    }

    private static String read(File f) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        InputStream in = new FileInputStream(f);
        try { Http.copy(in, out); } finally { in.close(); }
        return new String(out.toByteArray(), Charset.forName("UTF-8"));
    }

    private static String str(Object o) {
        return o == null ? "" : o.toString();
    }
}
