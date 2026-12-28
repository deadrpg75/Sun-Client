package com.sunclient.launcher;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.util.List;

final class Http {
    private static final String UA = "SunClientLauncher/0.1.5 (Minecraft launcher)";

    private Http() {}

    static String getString(String url) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        InputStream in = open(url);
        try { copy(in, out); } finally { in.close(); }
        return new String(out.toByteArray(), Charset.forName("UTF-8"));
    }

    /** Sends JSON and returns the answer. */
    static String post(String url, String json) throws IOException {
        for (int attempt = 0; ; attempt++) {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Content-Type", "application/json");
            c.setConnectTimeout(6000);
            c.setReadTimeout(15000);
            if (c instanceof javax.net.ssl.HttpsURLConnection) ((javax.net.ssl.HttpsURLConnection) c).setSSLSocketFactory(AnyAddress.FACTORY);
            try {
                try (OutputStream out = c.getOutputStream()) { out.write(json.getBytes("UTF-8")); }
                int code = c.getResponseCode();
                if (code != 200) throw new IOException("HTTP " + code + " for " + url);
                return Modrinth.readAll(c.getInputStream());
            } catch (java.net.ConnectException e) {
                if (attempt < 3 && AnyAddress.another(c.getURL().getHost())) continue;
                throw e;
            } finally { c.disconnect(); }
        }
    }

    /** Downloads unless {@code dest} already exists with a matching SHA-1 (or exists and sha1 is null). */
    static void download(String url, File dest, String sha1) throws IOException {
        // several setups run at once and share libraries and assets: one download per file, the others wait for it
        synchronized (LOCKS[(dest.getPath().hashCode() & 0x7FFFFFFF) % LOCKS.length]) { fetch(url, dest, sha1); }
    }

    /** Size of what {@link #open} last answered on this thread, -1 if unknown. */
    private static final ThreadLocal<Long> length = ThreadLocal.withInitial(() -> -1L);

    private static final Object[] LOCKS = new Object[1024];
    static { for (int i = 0; i < LOCKS.length; i++) LOCKS[i] = new Object(); }

    private static void fetch(String url, File dest, String sha1) throws IOException {
        if (dest.isFile() && (sha1 == null || sha1.equalsIgnoreCase(sha1(dest)))) return;
        dest.getParentFile().mkdirs();
        File tmp = new File(dest.getPath() + "." + Thread.currentThread().getId() + ".part");
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                InputStream in = open(url);
                OutputStream out = new FileOutputStream(tmp);
                long size = length.get(), read = 0;
                byte[] buf = new byte[65536];
                try { for (int n; (n = in.read(buf)) > 0; ) { out.write(buf, 0, n); Progress.fetched(n, read += n, size); } } finally { in.close(); out.close(); }
                if (sha1 != null && !sha1.equalsIgnoreCase(sha1(tmp))) throw new IOException("SHA-1 mismatch for " + url);
                if (dest.exists() && !dest.delete()) throw new IOException("Cannot replace " + dest);
                if (!tmp.renameTo(dest)) throw new IOException("Cannot move " + tmp + " to " + dest);
                return;
            } catch (IOException e) {
                last = e;
                tmp.delete();
                if (attempt < 2) try { Thread.sleep(1000 + attempt * 2000); } catch (InterruptedException stop) { throw e; }   // a dropped connection
            }
        }
        throw last;
    }

    /** Tries each URL in turn; used for Forge libraries that live on different Maven repos. */
    static void downloadFirst(List<String> urls, File dest) throws IOException {
        if (dest.isFile() && dest.length() > 0) return;
        IOException last = null;
        for (String u : urls) {
            try { download(u, dest, null); return; } catch (IOException e) { last = e; }
        }
        throw new IOException("Could not download " + dest.getName() + " from any repository", last);
    }

    static InputStream open(String url) throws IOException {
        String current = url;
        for (int redirects = 0; redirects < 8; redirects++) {
            HttpURLConnection c = (HttpURLConnection) new URL(current).openConnection();
            c.setRequestProperty("User-Agent", UA);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setInstanceFollowRedirects(false);
            if (c instanceof javax.net.ssl.HttpsURLConnection) ((javax.net.ssl.HttpsURLConnection) c).setSSLSocketFactory(AnyAddress.FACTORY);
            int code;
            try { code = c.getResponseCode(); }
            catch (java.net.ConnectException e) {
                c.disconnect();
                if (redirects < 7 && AnyAddress.another(c.getURL().getHost())) continue;      // the server's next address
                throw e;
            }
            if (c instanceof javax.net.ssl.HttpsURLConnection) Opening.serverTime(c.getHeaderFieldDate("Date", 0));
            if (code >= 300 && code < 400 && c.getHeaderField("Location") != null) {
                current = new URL(new URL(current), c.getHeaderField("Location")).toString();
                c.disconnect();
                continue;
            }
            if (code != 200) {
                c.disconnect();
                throw new IOException("HTTP " + code + " for " + current);
            }
            long n = -1;
            try { n = Long.parseLong(c.getHeaderField("Content-Length")); } catch (NumberFormatException ignored) {}      // null when the server doesn't say
            length.set(n);
            return new BufferedInputStream(c.getInputStream());
        }
        throw new IOException("Too many redirects for " + url);
    }

    static String sha1(File f) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            InputStream in = new FileInputStream(f);
            try {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            } finally { in.close(); }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
    }
}
