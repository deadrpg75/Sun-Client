package com.vortexclient.net;

import java.io.*;
import java.util.Map;

/**
 * Your signed-in Firebase session, shared by the launcher and the game (sunnet-session.json in the data folder,
 * readable only by you). The ID token lasts an hour and is refreshed with the refresh token.
 */
public final class Session {
    public String uid = "", email = "", idToken = "", refreshToken = "";
    public long expiresAt;

    private final File file;

    Session(File dataDir) { this.file = new File(dataDir, "sunnet-session.json"); }

    boolean signedIn() { return !uid.isEmpty() && !refreshToken.isEmpty(); }

    void load() {
        if (!file.isFile()) return;
        try {
            InputStream in = new FileInputStream(file);
            Map<String, Object> m = NetJson.obj(NetJson.parse(Http.read(in)));
            if (m == null) return;
            uid = s(m.get("uid")); email = s(m.get("email")); idToken = s(m.get("idToken")); refreshToken = s(m.get("refreshToken"));
            expiresAt = NetJson.num(m.get("expiresAt"));
        } catch (Exception ignored) {}
    }

    void save() {
        try {
            Writer w = new OutputStreamWriter(new FileOutputStream(file), Http.UTF8);
            try { w.write(NetJson.write(NetJson.map("uid", uid, "email", email, "idToken", idToken, "refreshToken", refreshToken, "expiresAt", expiresAt))); }
            finally { w.close(); }
            file.setReadable(false, false); file.setReadable(true, true);
            file.setWritable(false, false); file.setWritable(true, true);
        } catch (IOException ignored) {}
    }

    void clear() { uid = email = idToken = refreshToken = ""; expiresAt = 0; file.delete(); }

    private static String s(Object o) { return o == null ? "" : o.toString(); }
}
