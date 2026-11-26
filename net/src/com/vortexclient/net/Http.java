package com.vortexclient.net;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.Map;

/** Minimal HTTP for SunNet (JSON in, JSON out). */
final class Http {
    private Http() {}

    static final Charset UTF8 = Charset.forName("UTF-8");

    static final class Response {
        int code;
        String body, etag;
    }

    static Response send(String method, String url, String body, String contentType, Map<String, String> headers) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(15000);
        boolean override = method.equals("PATCH");
        c.setRequestMethod(override ? "POST" : method);
        if (override) c.setRequestProperty("X-HTTP-Method-Override", "PATCH");
        c.setRequestProperty("User-Agent", "SunClient");
        if (headers != null) for (Map.Entry<String, String> h : headers.entrySet()) c.setRequestProperty(h.getKey(), h.getValue());
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", contentType == null ? "application/json" : contentType);
            OutputStream o = c.getOutputStream();
            try { o.write(body.getBytes(UTF8)); } finally { o.close(); }
        }
        Response r = new Response();
        r.code = c.getResponseCode();
        r.etag = c.getHeaderField("ETag");
        InputStream in = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
        r.body = in == null ? "" : read(in);
        return r;
    }

    static String read(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return new String(b.toByteArray(), UTF8);
        } finally { in.close(); }
    }

    static String enc(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8"); } catch (UnsupportedEncodingException e) { return s; }
    }
}
