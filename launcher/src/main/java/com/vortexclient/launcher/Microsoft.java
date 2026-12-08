package com.vortexclient.launcher;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Microsoft account sign-in for Minecraft: Java Edition, with the device code flow (the launcher shows a short code,
 * you enter it at microsoft.com/link), then Xbox Live -> XSTS -> Minecraft services, and an ownership check.
 *
 * Needs an Azure app ("Mobile and desktop", public client flows on, personal Microsoft accounts) whose client ID
 * Mojang has approved for the Minecraft API. Set it as msClientId in launcher.properties, the sun.msClientId system
 * property, or the resource /microsoft-client-id.txt (bundled). Until Mojang approves the app ID, offline names stay
 * available ({@link #APPROVED}); after that, playing needs a signed-in account that owns Minecraft.
 */
final class Microsoft {
    private Microsoft() {}

    /**
     * Mojang has approved the bundled app ID for Minecraft sign-in, so offline names are gone (except with
     * -Dsun.devOffline=true or without an app ID). While false, offline names worked for everyone.
     */
    static final boolean APPROVED = true;

    static final String DEVICE_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode";
    static final String TOKEN_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
    /** openid / profile also give an ID token, which signs you in to SunNet (friends and parties). */
    static final String SCOPE = "XboxLive.signin offline_access openid profile";
    private static final Charset UTF8 = Charset.forName("UTF-8");

    /** Set from Settings.msClientId on load. */
    static String settingsClientId = "";

    static String clientId() {
        String id = System.getProperty("sun.msClientId", "").trim();
        if (id.isEmpty()) id = settingsClientId == null ? "" : settingsClientId.trim();
        if (id.isEmpty()) {
            InputStream in = Microsoft.class.getResourceAsStream("/microsoft-client-id.txt");
            if (in != null) {
                try {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    Http.copy(in, out);
                    id = new String(out.toByteArray(), UTF8).trim();
                } catch (IOException ignored) {
                } finally {
                    try { in.close(); } catch (IOException ignored) {}
                }
            }
        }
        return id;
    }

    static boolean configured() {
        return !clientId().isEmpty();
    }

    /** A sign-in problem with a message meant for the player. */
    static final class AuthException extends IOException {
        AuthException(String message) { super(message); }
    }

    // ------------------------------------------------------------------ results

    static final class DeviceCode {
        String userCode, deviceCode, verificationUri;
        int interval, expiresIn;
    }

    static final class Tokens {
        String accessToken, refreshToken, idToken = "";
    }

    /** A signed-in Minecraft profile. */
    static final class Profile {
        String name, uuid, mcToken, refreshToken, idToken = "";
        long mcExpires;
        boolean owns;
    }

    // ------------------------------------------------------------------ Microsoft OAuth

    static DeviceCode startDeviceCode() throws IOException {
        String id = clientId();
        if (id.isEmpty()) throw new AuthException("Microsoft sign-in isn't set up in this build yet.");
        Resp r = post(DEVICE_URL, form("client_id", id, "scope", SCOPE), null, true);
        Map<String, Object> j = r.json();
        if (r.code != 200 || j == null || j.get("user_code") == null) throw new AuthException("Microsoft didn't give a sign-in code" + oauthError(j));
        DeviceCode d = new DeviceCode();
        d.userCode = Json.str(j.get("user_code"));
        d.deviceCode = Json.str(j.get("device_code"));
        d.verificationUri = Json.str(j.get("verification_uri"));
        d.interval = (int) Math.max(2, Json.num(j.get("interval")));
        d.expiresIn = (int) Math.max(60, Json.num(j.get("expires_in")));
        return d;
    }

    /** Waits until the player finishes signing in on the website. */
    static Tokens pollDeviceCode(DeviceCode d, AtomicBoolean cancelled) throws IOException {
        long end = System.currentTimeMillis() + d.expiresIn * 1000L;
        int interval = d.interval;
        while (System.currentTimeMillis() < end) {
            sleep(interval * 1000L, cancelled);
            if (cancelled.get()) throw new AuthException("Sign-in cancelled.");
            Resp r = post(TOKEN_URL, form("grant_type", "urn:ietf:params:oauth:grant-type:device_code",
                    "client_id", clientId(), "device_code", d.deviceCode), null, true);
            Map<String, Object> j = r.json();
            if (r.code == 200 && j != null && j.get("access_token") != null) return tokens(j);
            String err = j == null ? "" : Json.str(j.get("error"));
            if ("authorization_pending".equals(err)) continue;
            if ("slow_down".equals(err)) { interval += 5; continue; }
            if ("authorization_declined".equals(err) || "access_denied".equals(err)) throw new AuthException("Sign-in was declined.");
            if ("expired_token".equals(err)) break;
            throw new AuthException("Microsoft sign-in failed" + oauthError(j));
        }
        throw new AuthException("The sign-in code expired. Try again.");
    }

    static Tokens refresh(String refreshToken) throws IOException {
        Resp r = post(TOKEN_URL, form("grant_type", "refresh_token", "client_id", clientId(),
                "refresh_token", refreshToken, "scope", SCOPE), null, true);
        Map<String, Object> j = r.json();
        if (r.code != 200 || j == null || j.get("access_token") == null)
            throw new AuthException("Your Microsoft sign-in expired. Sign in again.");
        return tokens(j);
    }

    private static Tokens tokens(Map<String, Object> j) {
        Tokens t = new Tokens();
        t.accessToken = Json.str(j.get("access_token"));
        t.refreshToken = Json.str(j.get("refresh_token"));
        if (j.get("id_token") != null) t.idToken = Json.str(j.get("id_token"));
        return t;
    }

    // ------------------------------------------------------------------ Xbox -> Minecraft

    /** Exchanges a Microsoft access token for a Minecraft session and checks that the account owns the game. */
    static Profile minecraft(Tokens ms) throws IOException {
        // 1. Xbox Live user token
        Map<String, Object> props = new LinkedHashMap<String, Object>();
        props.put("AuthMethod", "RPS");
        props.put("SiteName", "user.auth.xboxlive.com");
        props.put("RpsTicket", "d=" + ms.accessToken);
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("Properties", props);
        body.put("RelyingParty", "http://auth.xboxlive.com");
        body.put("TokenType", "JWT");
        Resp xbl = post("https://user.auth.xboxlive.com/user/authenticate", Json.write(body), null, false);
        Map<String, Object> xj = xbl.json();
        if (xbl.code != 200 || xj == null) throw new AuthException("Xbox Live sign-in failed (HTTP " + xbl.code + ").");
        String xblToken = Json.str(xj.get("Token"));
        String uhs = userHash(xj);

        // 2. XSTS token for Minecraft services
        Map<String, Object> xprops = new LinkedHashMap<String, Object>();
        xprops.put("SandboxId", "RETAIL");
        List<Object> userTokens = new java.util.ArrayList<Object>();
        userTokens.add(xblToken);
        xprops.put("UserTokens", userTokens);
        Map<String, Object> xbody = new LinkedHashMap<String, Object>();
        xbody.put("Properties", xprops);
        xbody.put("RelyingParty", "rp://api.minecraftservices.com/");
        xbody.put("TokenType", "JWT");
        Resp xsts = post("https://xsts.auth.xboxlive.com/xsts/authorize", Json.write(xbody), null, false);
        Map<String, Object> sj = xsts.json();
        if (xsts.code == 401 && sj != null) throw new AuthException(xstsError(Json.num(sj.get("XErr"))));
        if (xsts.code != 200 || sj == null) throw new AuthException("Xbox sign-in failed (HTTP " + xsts.code + ").");
        String xstsToken = Json.str(sj.get("Token"));

        // 3. Minecraft access token
        Map<String, Object> mbody = new LinkedHashMap<String, Object>();
        mbody.put("identityToken", "XBL3.0 x=" + uhs + ";" + xstsToken);
        Resp mc = post("https://api.minecraftservices.com/authentication/login_with_xbox", Json.write(mbody), null, false);
        Map<String, Object> mj = mc.json();
        if (mc.code == 403 || (mc.body != null && mc.body.contains("Invalid app registration")))
            throw new AuthException("Microsoft sign-in isn't open for Sun Client yet (waiting for Mojang's approval). Play with an offline name until then.");
        if (mc.code != 200 || mj == null || mj.get("access_token") == null)
            throw new AuthException("Minecraft sign-in failed (HTTP " + mc.code + "). Try again in a minute.");
        Profile p = new Profile();
        p.mcToken = Json.str(mj.get("access_token"));
        p.mcExpires = System.currentTimeMillis() + Math.max(600, Json.num(mj.get("expires_in"))) * 1000L;
        p.refreshToken = ms.refreshToken;
        p.idToken = ms.idToken;

        // 4. Ownership: the Java profile only exists for accounts that own the game (or have it through Game Pass).
        Resp prof = get("https://api.minecraftservices.com/minecraft/profile", p.mcToken);
        Map<String, Object> pj = prof.json();
        if (prof.code == 404) throw new AuthException("This Microsoft account doesn't own Minecraft: Java Edition, or hasn't picked a Minecraft name yet at minecraft.net.");
        if (prof.code != 200 || pj == null || pj.get("id") == null) throw new AuthException("Couldn't load your Minecraft profile (HTTP " + prof.code + ").");
        p.uuid = Json.str(pj.get("id")).replace("-", "");
        p.name = Json.str(pj.get("name"));
        p.owns = true;
        return p;
    }

    private static String userHash(Map<String, Object> xj) throws AuthException {
        Map<String, Object> claims = Json.obj(xj.get("DisplayClaims"));
        List<Object> xui = claims == null ? null : Json.arr(claims.get("xui"));
        if (xui == null || xui.isEmpty()) throw new AuthException("Xbox Live didn't return a user hash.");
        return Json.str(Json.obj(xui.get(0)).get("uhs"));
    }

    static String xstsError(long code) {
        if (code == 2148916233L) return "This Microsoft account has no Xbox profile yet. Sign in once at xbox.com, then try again.";
        if (code == 2148916235L) return "Xbox Live isn't available in your country.";
        if (code == 2148916236L || code == 2148916237L) return "This account needs adult verification on xbox.com first.";
        if (code == 2148916238L) return "This is a child account. An adult must add it to a Microsoft family at account.microsoft.com/family first.";
        return "Xbox sign-in was refused (error " + code + ").";
    }

    private static String oauthError(Map<String, Object> j) {
        if (j == null) return ".";
        String d = Json.str(j.get("error_description"));
        if (d == null) d = Json.str(j.get("error"));
        if (d == null) return ".";
        int nl = d.indexOf('\n');
        if (nl > 0) d = d.substring(0, nl);
        if (d.contains("AADSTS700016") || d.contains("unauthorized_client")) return ": the app ID isn't set up for personal Microsoft accounts.";
        return ": " + d.trim();
    }

    // ------------------------------------------------------------------ HTTP

    static final class Resp {
        int code;
        String body;

        Map<String, Object> json() {
            try {
                Object o = Json.parse(body);
                return o instanceof Map ? Json.obj(o) : null;
            } catch (RuntimeException e) {
                return null;
            }
        }
    }

    private static String form(String... kv) throws UnsupportedEncodingException {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (sb.length() > 0) sb.append('&');
            sb.append(URLEncoder.encode(kv[i], "UTF-8")).append('=').append(URLEncoder.encode(kv[i + 1], "UTF-8"));
        }
        return sb.toString();
    }

    static Resp post(String url, String body, String bearer, boolean formBody) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("Content-Type", formBody ? "application/x-www-form-urlencoded" : "application/json");
        c.setRequestProperty("Accept", "application/json");
        if (bearer != null) c.setRequestProperty("Authorization", "Bearer " + bearer);
        byte[] b = body.getBytes(UTF8);
        c.setFixedLengthStreamingMode(b.length);
        try {
            OutputStream out = c.getOutputStream();
            try { out.write(b); } finally { out.close(); }
            return read(c);
        } catch (javax.net.ssl.SSLException e) {
            throw blocked(url, e);
        } catch (java.net.SocketException e) {
            throw blocked(url, e);
        } catch (java.net.SocketTimeoutException e) {
            String host = url.replaceFirst("^https?://", "").replaceFirst("/.*$", "");
            throw new AuthException(host + " didn't answer. Try again, or sign in on another network (your network may be blocking it).");
        }
    }

    static Resp get(String url, String bearer) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("Accept", "application/json");
        if (bearer != null) c.setRequestProperty("Authorization", "Bearer " + bearer);
        try {
            return read(c);
        } catch (javax.net.ssl.SSLException e) {
            throw blocked(url, e);
        } catch (java.net.SocketException e) {
            throw blocked(url, e);
        } catch (java.net.SocketTimeoutException e) {
            String host = url.replaceFirst("^https?://", "").replaceFirst("/.*$", "");
            throw new AuthException(host + " didn't answer. Try again, or sign in on another network (your network may be blocking it).");
        }
    }

    /**
     * A secure connection that fails its certificate check almost always means the network (a school or work
     * firewall such as Sophos or Fortinet, or antivirus web protection) is opening HTTPS traffic to inspect it.
     * Some cut the connection instead (broken pipe / reset during the handshake). The launcher never trusts
     * such certificates: sign-in tokens would be readable by the firewall.
     */
    private static AuthException blocked(String url, IOException e) {
        String host;
        try { host = new URL(url).getHost(); } catch (IOException x) { host = url; }
        String m = String.valueOf(e.getMessage());
        if (m.contains("PKIX") || m.contains("certificate") || m.contains("Broken pipe") || m.contains("Connection reset"))
            return new AuthException("Your network is intercepting the secure connection to " + host + " (a school or work firewall, "
                    + "or antivirus web protection, e.g. Sophos). Sign in on another network, such as a phone hotspot.");
        return new AuthException("Couldn't connect securely to " + host + ": " + m);
    }

    private static Resp read(HttpURLConnection c) throws IOException {
        Resp r = new Resp();
        r.code = c.getResponseCode();
        InputStream in = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (in != null) {
            try { Http.copy(in, out); } finally { in.close(); }
        }
        r.body = new String(out.toByteArray(), UTF8);
        c.disconnect();
        return r;
    }

    private static void sleep(long ms, AtomicBoolean cancelled) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end && !cancelled.get()) {
            try { Thread.sleep(200); } catch (InterruptedException e) { return; }
        }
    }
}
