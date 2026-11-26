package com.vortexclient.net;

import java.io.*;
import java.util.Properties;

/**
 * Where SunNet lives: a Firebase project (free Spark plan). Read from sunnet.properties in the Sun Client data
 * folder; see docs/SUNNET.md. Keys: apiKey, databaseUrl, googleClientId, googleClientSecret, and optionally
 * authUrl / tokenUrl (the local test server overrides those).
 */
public final class NetConfig {
    public String apiKey = "", databaseUrl = "", googleClientId = "", googleClientSecret = "";
    public String authUrl = "https://identitytoolkit.googleapis.com", tokenUrl = "https://securetoken.googleapis.com";

    public boolean configured() { return !apiKey.isEmpty() && !databaseUrl.isEmpty(); }

    /** The local test server (tools/sunnet-test) accepts a developer sign-in instead of Google. */
    public boolean testServer() { return databaseUrl.startsWith("http://127.0.0.1") || databaseUrl.startsWith("http://localhost"); }

    public boolean google() { return !googleClientId.isEmpty(); }

    public static NetConfig load(File dataDir) {
        NetConfig c = new NetConfig();
        File f = new File(dataDir, "sunnet.properties");
        if (!f.isFile()) return c;
        Properties p = new Properties();
        try {
            InputStream in = new FileInputStream(f);
            try { p.load(in); } finally { in.close(); }
        } catch (IOException e) { return c; }
        c.apiKey = p.getProperty("apiKey", "").trim();
        c.databaseUrl = p.getProperty("databaseUrl", "").trim().replaceAll("/+$", "");
        c.googleClientId = p.getProperty("googleClientId", "").trim();
        c.googleClientSecret = p.getProperty("googleClientSecret", "").trim();
        c.authUrl = p.getProperty("authUrl", c.authUrl).trim().replaceAll("/+$", "");
        c.tokenUrl = p.getProperty("tokenUrl", c.tokenUrl).trim().replaceAll("/+$", "");
        return c;
    }
}
