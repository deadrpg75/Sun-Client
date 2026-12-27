package com.sunclient.server;

/** Settings, from environment variables (on the server: /etc/sunnet/env). */
public class Config {
    public String host = env("SUNNET_HOST", "127.0.0.1");
    public int port = Integer.parseInt(env("SUNNET_PORT", "8080"));
    public String dbUrl = env("SUNNET_DB_URL", "jdbc:postgresql://127.0.0.1:5432/sunnet");
    public String dbUser = env("SUNNET_DB_USER", "sunnet");
    public String dbPassword = env("SUNNET_DB_PASSWORD", "");
    public int dbPool = Integer.parseInt(env("SUNNET_DB_POOL", "10"));
    public String mojang = env("SUNNET_MOJANG", "https://sessionserver.mojang.com");

    /** Connections at once. At 80% no new party games, from 95% on new players queue. */
    public int maxOnline = Integer.parseInt(env("SUNNET_MAX_ONLINE", "1000"));
    public int maxQueue = Integer.parseInt(env("SUNNET_MAX_QUEUE", "5000"));
    /** One school or household shares an address, so this isn't tiny. */
    public int maxPerAddress = Integer.parseInt(env("SUNNET_MAX_PER_ADDRESS", "40"));
    public int maxPerPlayer = 3;

    public int partySize = 4, maxFriends = 200, chatLength = 256, chatHistory = 50;
    public long sessionDays = 30;
    public long inviteMs = 10 * 60_000, partyGraceMs = 2 * 60_000, snoozeMs = 5 * 60_000, authMs = 45_000;

    private static String env(String k, String def) {
        String v = System.getenv(k);
        return v == null || v.isBlank() ? def : v.trim();
    }
}
