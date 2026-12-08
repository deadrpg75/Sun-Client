package com.vortexclient.net;

import java.io.IOException;
import java.util.Map;

/**
 * Sign-in. Microsoft only: the launcher's Microsoft sign-in (the same one you play Minecraft with) also asks for an
 * OpenID ID token, and Firebase exchanges that for a SunNet session (Authentication → Microsoft, or an OpenID
 * Connect provider set as msProvider in sunnet.properties). The local test server also accepts a developer
 * sign-in with just an email.
 */
final class Auth {
    private Auth() {}

    /** Signs in with a Microsoft ID token (audience = the Sun Client Azure app). */
    static void microsoft(NetConfig cfg, Session s, String idToken) throws Exception {
        if (idToken == null || idToken.isEmpty()) throw new IOException("Microsoft didn't give an ID token: sign in with Microsoft again in Settings → Account");
        firebase(cfg, s, "id_token=" + Http.enc(idToken) + "&providerId=" + Http.enc(cfg.msProvider));
    }

    /** Local test server only: sign in as any email. */
    static void developer(NetConfig cfg, Session s, String email) throws Exception {
        if (!cfg.testServer()) throw new IOException("Developer sign-in only works with the local test server");
        firebase(cfg, s, "dev_email=" + Http.enc(email) + "&providerId=" + Http.enc(cfg.msProvider));
    }

    private static void firebase(NetConfig cfg, Session s, String postBody) throws Exception {
        Http.Response r = Http.send("POST", cfg.authUrl + "/v1/accounts:signInWithIdp?key=" + Http.enc(cfg.apiKey),
                NetJson.write(NetJson.map("postBody", postBody, "requestUri", "http://localhost", "returnSecureToken", true, "returnIdpCredential", true)), null, null);
        Map<String, Object> m = NetJson.obj(NetJson.parse(r.body));
        if (r.code != 200 || m == null || m.get("idToken") == null) {
            String b = r.body == null ? "" : r.body;
            if (b.contains("INVALID_CREDENTIAL_OR_PROVIDER_ID") || b.contains("OPERATION_NOT_ALLOWED") || b.contains("CONFIGURATION_NOT_FOUND"))
                throw new IOException("SunNet isn't set up for Microsoft sign-in yet: turn on the Microsoft provider in Firebase (docs/SUNNET.md)");
            if (b.contains("INVALID_IDP_RESPONSE")) throw new IOException("Firebase didn't accept your Microsoft sign-in. Sign out and in again in Settings → Account");
            throw new IOException("SunNet sign-in failed (" + r.code + ")");
        }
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
}
