package com.vortexclient.net;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Map;

/**
 * Sign-in. Google: the desktop "loopback" OAuth flow with PKCE (your browser opens Google's page, Google sends the
 * code back to a one-time local address), then Firebase exchanges Google's ID token for a Firebase session.
 * The local test server also accepts a developer sign-in with just an email.
 */
final class Auth {
    private Auth() {}

    interface Browser { void open(String url) throws Exception; }

    static void google(NetConfig cfg, Session s, Browser browser) throws Exception {
        if (!cfg.google()) throw new IOException("Google sign-in isn't set up yet: add googleClientId to sunnet.properties");
        ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        try {
            server.setSoTimeout(180000);
            String redirect = "http://127.0.0.1:" + server.getLocalPort();
            String verifier = random(48), challenge = b64(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes("US-ASCII")));
            String state = random(16);
            browser.open("https://accounts.google.com/o/oauth2/v2/auth?client_id=" + Http.enc(cfg.googleClientId) + "&redirect_uri=" + Http.enc(redirect)
                    + "&response_type=code&scope=" + Http.enc("openid email profile") + "&code_challenge=" + challenge
                    + "&code_challenge_method=S256&state=" + state + "&prompt=select_account");
            String code = null;
            while (code == null) {
                Socket c = server.accept();
                try {
                    BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), Http.UTF8));
                    String line = r.readLine();
                    String q = line == null ? "" : line.replaceFirst("^GET [^?]*\\??", "").replaceFirst(" HTTP/.*$", "");
                    String got = param(q, "code"), st = param(q, "state"), err = param(q, "error");
                    boolean ok = got != null && state.equals(st);
                    String html = "<html><body style='font-family:-apple-system;background:#0C1630;color:#F1ECF6;text-align:center;padding-top:80px'>"
                            + (ok ? "<h2>Signed in to Sun Client</h2><p>You can close this tab and go back to the launcher.</p>"
                                  : "<h2>Sign-in didn't finish</h2><p>" + (err == null ? "Try again from the launcher." : err) + "</p>") + "</body></html>";
                    OutputStream o = c.getOutputStream();
                    o.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nConnection: close\r\n\r\n" + html).getBytes(Http.UTF8));
                    o.flush();
                    if (ok) code = got;
                    else if (err != null) throw new IOException("Google sign-in: " + err);
                } finally { c.close(); }
            }
            Http.Response tok = Http.send("POST", "https://oauth2.googleapis.com/token",
                    "code=" + Http.enc(code) + "&client_id=" + Http.enc(cfg.googleClientId) + "&client_secret=" + Http.enc(cfg.googleClientSecret)
                            + "&redirect_uri=" + Http.enc(redirect) + "&grant_type=authorization_code&code_verifier=" + verifier,
                    "application/x-www-form-urlencoded", null);
            Map<String, Object> t = NetJson.obj(NetJson.parse(tok.body));
            if (tok.code != 200 || t == null || t.get("id_token") == null) throw new IOException("Google didn't accept the sign-in (" + tok.code + ")");
            firebase(cfg, s, "id_token=" + t.get("id_token") + "&providerId=google.com");
        } finally {
            server.close();
        }
    }

    /** Local test server only: sign in as any email. */
    static void developer(NetConfig cfg, Session s, String email) throws Exception {
        if (!cfg.testServer()) throw new IOException("Developer sign-in only works with the local test server");
        firebase(cfg, s, "dev_email=" + Http.enc(email) + "&providerId=google.com");
    }

    private static void firebase(NetConfig cfg, Session s, String postBody) throws Exception {
        Http.Response r = Http.send("POST", cfg.authUrl + "/v1/accounts:signInWithIdp?key=" + Http.enc(cfg.apiKey),
                NetJson.write(NetJson.map("postBody", postBody, "requestUri", "http://localhost", "returnSecureToken", true, "returnIdpCredential", true)), null, null);
        Map<String, Object> m = NetJson.obj(NetJson.parse(r.body));
        if (r.code != 200 || m == null || m.get("idToken") == null) throw new IOException("Firebase sign-in failed (" + r.code + "): " + r.body);
        s.uid = NetJson.str(m.get("localId"));
        s.email = m.get("email") == null ? "" : NetJson.str(m.get("email"));
        s.idToken = NetJson.str(m.get("idToken"));
        s.refreshToken = NetJson.str(m.get("refreshToken"));
        s.expiresAt = System.currentTimeMillis() + Long.parseLong(String.valueOf(m.get("expiresIn") == null ? "3600" : m.get("expiresIn"))) * 1000 - 60000;
        s.save();
    }

    /** A fresh ID token when the old one is about to expire. */
    static synchronized void refresh(NetConfig cfg, Session s) throws Exception {
        if (System.currentTimeMillis() < s.expiresAt) return;
        Http.Response r = Http.send("POST", cfg.tokenUrl + "/v1/token?key=" + Http.enc(cfg.apiKey),
                "grant_type=refresh_token&refresh_token=" + Http.enc(s.refreshToken), "application/x-www-form-urlencoded", null);
        Map<String, Object> m = NetJson.obj(NetJson.parse(r.body));
        if (r.code != 200 || m == null || m.get("id_token") == null) throw new IOException("Session expired, sign in again (" + r.code + ")");
        s.idToken = NetJson.str(m.get("id_token"));
        if (m.get("refresh_token") != null) s.refreshToken = NetJson.str(m.get("refresh_token"));
        s.expiresAt = System.currentTimeMillis() + Long.parseLong(String.valueOf(m.get("expires_in") == null ? "3600" : m.get("expires_in"))) * 1000 - 60000;
        s.save();
    }

    private static String param(String q, String k) {
        for (String p : q.split("&")) {
            int e = p.indexOf('=');
            if (e > 0 && p.substring(0, e).equals(k)) {
                try { return URLDecoder.decode(p.substring(e + 1), "UTF-8"); } catch (Exception x) { return p.substring(e + 1); }
            }
        }
        return null;
    }

    private static String random(int bytes) {
        byte[] b = new byte[bytes];
        new SecureRandom().nextBytes(b);
        return b64(b);
    }

    private static String b64(byte[] b) {
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
