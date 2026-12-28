package com.sunclient.launcher;

import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Sun Client opens on 1 January 2027, 12:00 am India time. Until then everyone can install it, sign in and set it up,
 * but games don't start, except for a few Minecraft accounts (kept as SHA-256 of the lower-case name).
 */
final class Opening {
    static final long AT = 1798741800000L;                           // 2027-01-01T00:00+05:30
    static final String WHEN = "1 January, 12:00 am IST";

    private static final Set<String> EARLY = new HashSet<String>(Arrays.asList(
            "36affec2c6afd727292965a7c4a3550acadf91087327a77ab3a3ede59be3774f",
            "3ecc3d2d47ffb910ad1f17aec41509c27c8ffa1aac686fb39df0d91e40edc838",
            "cda98092db6a5891c844a932841b9620f2247107f0ea4aeaf05229d2834550c2"));

    /** A server's time minus this computer's: a wrong clock opens nothing early and keeps nobody out late. */
    private static volatile long offset;
    /** launcher.properties earlyAccess=false: this computer waits like everyone else, whoever is signed in. */
    static volatile boolean earlyAccess = true;
    private static String name = "";
    private static boolean early;

    private Opening() {}

    /** The Date header of an answer from the internet (0 = it had none). */
    static void serverTime(long date) { if (date > 0) offset = date - System.currentTimeMillis(); }

    static long left() { return AT - System.currentTimeMillis() - offset; }

    /** Games can't start yet for this account. */
    static boolean locked(Accounts.Account a) { return !Boolean.getBoolean("sun.devOffline") && locked(left(), a); }

    static boolean locked(long left, Accounts.Account a) { return left > 0 && !early(a); }

    /** Only a Microsoft account proves the name is yours. */
    private static synchronized boolean early(Accounts.Account a) {
        if (!earlyAccess || a == null || !a.microsoft() || a.name.isEmpty()) return false;
        if (!a.name.equals(name)) { early = EARLY.contains(sha256(a.name.toLowerCase(Locale.ROOT))); name = a.name; }
        return early;
    }

    /** "2D 4H", and "03:12:45" on the last day. */
    static String countdown() { return countdown(left()); }

    static String countdown(long left) {
        long s = Math.max(0, (left + 999) / 1000);
        if (s >= 86400) return s / 86400 + "D " + s % 86400 / 3600 + "H";
        return String.format(Locale.ROOT, "%02d:%02d:%02d", s / 3600, s % 3600 / 60, s % 60);
    }

    private static String sha256(String s) {
        try {
            StringBuilder b = new StringBuilder();
            for (byte x : MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"))) b.append(String.format("%02x", x));
            return b.toString();
        } catch (Exception e) { return ""; }
    }
}
