package com.sunclient.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * "Separate settings for each account": every account keeps its own settings, key binds, Solar setup, mod configs,
 * worlds and server list in each instance. They live in the instance's .accounts/&lt;account&gt;/ folder; before Play the
 * files of whoever played last are put away there and the files of the account that plays now are put in place.
 * Nothing leaves this computer. An account that never played an instance starts with a copy of the last player's
 * settings (not their worlds or servers).
 */
final class AccountData {
    private AccountData() {}

    /** What moves with the account: settings and key binds, Solar and mod configs, worlds, the server list. */
    static final String[] ITEMS = {"options.txt", "optionsof.txt", "optionsshaders.txt", "config", "saves", "servers.dat"};
    /** What a new account starts with a copy of. */
    private static final String[] SETTINGS = {"options.txt", "optionsof.txt", "optionsshaders.txt", "config"};

    /** The account playing now, as a folder name (its UUID without dashes). */
    static String key(Settings s) {
        Accounts.Session ses = GameLauncher.session(s);
        String k = ses.uuid == null ? "" : ses.uuid.replace("-", "").toLowerCase();
        return k.matches("[0-9a-f]{32}") ? k : "offline-" + Math.abs(ses.name.hashCode());
    }

    /** Before Play: makes the instance hold this account's files. Off: nothing happens (whoever played last keeps theirs). */
    static void use(Settings s, Instance in, Installer.Log log) {
        SettingsSync.account = s.perAccount ? key(s) : null;
        if (!s.perAccount) return;
        String me = key(s);
        File store = new File(in.dir, ".accounts"), mark = new File(store, "live");
        String live = read(mark);
        if (me.equals(live)) return;
        try {
            if (!live.isEmpty()) {
                File away = new File(store, live);
                for (String it : ITEMS) move(new File(in.dir, it), new File(away, it));
                File mine = new File(store, me);
                if (mine.isDirectory()) {
                    for (String it : ITEMS) move(new File(mine, it), new File(in.dir, it));
                    log.line("Settings and worlds of " + GameLauncher.session(s).name + " put in place.");
                } else {
                    for (String it : SETTINGS) copy(new File(away, it), new File(in.dir, it));
                    log.line(GameLauncher.session(s).name + " plays " + in.name + " for the first time: starting from a copy of the last player's settings.");
                }
            }
            store.mkdirs();
            Files.write(mark.toPath(), me.getBytes(Charset.forName("UTF-8")));
        } catch (IOException e) {
            log.line("Couldn't swap the account's settings: " + e.getMessage());
        }
    }

    private static String read(File f) {
        try { return f.isFile() ? new String(Files.readAllBytes(f.toPath()), Charset.forName("UTF-8")).trim() : ""; } catch (IOException e) { return ""; }
    }

    private static void move(File from, File to) throws IOException {
        if (!from.exists()) return;
        if (to.exists()) Runtimes.deleteTree(to);
        to.getParentFile().mkdirs();
        try { Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE); }
        catch (IOException e) { Files.move(from.toPath(), to.toPath()); }
    }

    private static void copy(File from, File to) throws IOException {
        if (!from.exists()) return;
        if (from.isDirectory()) {
            to.mkdirs();
            File[] kids = from.listFiles();
            if (kids != null) for (File k : kids) copy(k, new File(to, k.getName()));
        } else {
            to.getParentFile().mkdirs();
            Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
