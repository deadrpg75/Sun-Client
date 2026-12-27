package com.sunclient.server;

import java.security.*;
import java.util.*;

final class Ids {
    private Ids() {}

    private static final SecureRandom RND = new SecureRandom();
    /** Sun IDs have no look-alikes (0/O, 1/I/L). */
    private static final String SUN = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    static String sunId() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 10; i++) b.append(SUN.charAt(RND.nextInt(SUN.length())));
        return b.toString();
    }

    static String token(int bytes) {
        byte[] b = new byte[bytes];
        RND.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    static byte[] sha256(String s) {
        try { return MessageDigest.getInstance("SHA-256").digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    static String hex(UUID id) { return id.toString().replace("-", ""); }

    static UUID uuid(String s) {
        String h = s == null ? "" : s.replace("-", "");
        if (!h.matches("[0-9a-fA-F]{32}")) throw new Refused("That isn't a player ID.");
        return new UUID(Long.parseUnsignedLong(h.substring(0, 16), 16), Long.parseUnsignedLong(h.substring(16), 16));
    }
}
