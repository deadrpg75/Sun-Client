package com.sunclient.lyrics;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The font for the lyrics that looks most like the album cover. The title and the artist's name are looked for on the
 * cover, and the letters found there are compared with fonts this computer has. A cover without readable words gets a
 * font that suits its colours. Runs once per cover on its own quiet thread; the picture never leaves the computer.
 */
public final class CoverFont {
    private CoverFont() {}

    /** Names the painter knows: its own fonts, or "sys:" and a font of this computer. */
    private static volatile String now = "Inter Bold";
    private static int version = Integer.MIN_VALUE;
    static volatile LyricsPainter.Files files;
    /** How sure the last answer is (0..1), and what it came from: for tests. */
    static volatile float sure;

    /** The font for this cover; the one before stays until the new one is known. */
    public static synchronized String of(final BufferedImage art, int artVersion, final String title, final String artist, final String album) {
        if (art == null || artVersion == version) return now;
        version = artVersion;
        Thread t = new Thread(new Runnable() {
            public void run() {
                try { now = pick(art, title, artist, album); } catch (Throwable e) { now = "Inter Bold"; }
            }
        }, "Cover font");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
        return now;
    }

    // ------------------------------------------------------------------ fonts

    /** Kinds of lettering; each line: the names it has on different systems, best first ("*" = bold). */
    private static final String[][] KINDS = {
            {"Inter"}, {"Inter Bold"}, {"Sora"},
            {"*Helvetica Neue", "*Helvetica", "*Arial"},
            {"HelveticaNeue-CondensedBlack", "Impact", "Haettenschweiler"},
            {"Futura", "Century Gothic", "Tw Cen MT"},
            {"*Futura", "*Century Gothic", "*Tw Cen MT"},
            {"Didot", "Bodoni 72", "Bodoni MT"},
            {"*Times New Roman"}, {"Times New Roman"},
            {"*Georgia"}, {"Baskerville", "Palatino Linotype", "Book Antiqua"},
            {"Copperplate", "Copperplate Gothic Light"},
            {"American Typewriter", "Rockwell"}, {"*Courier New"},
            {"Snell Roundhand", "Segoe Script", "Brush Script MT"},
            {"Bradley Hand", "Ink Free", "Segoe Print"},
            {"Marker Felt", "Comic Sans MS"},
            {"Arial Rounded MT Bold"}, {"Gill Sans", "Gill Sans MT"}, {"Optima", "Candara"}, {"Papyrus"},
    };

    private static List<String> names;

    private static synchronized List<String> fonts() {
        if (names != null) return names;
        List<String> out = new ArrayList<String>();
        for (String[] kind : KINDS) for (String n : kind) {
            boolean own = n.equals("Inter") || n.equals("Inter Bold") || n.equals("Sora");
            if (own || system(n) != null) { out.add(own ? n : "sys:" + n); break; }
        }
        return names = out;
    }

    /** A font of this computer ("*" in front: its bold), or null when it hasn't got it. */
    static Font system(String name) {
        boolean bold = name.startsWith("*");
        String n = bold ? name.substring(1) : name;
        Font f = new Font(n, bold ? Font.BOLD : Font.PLAIN, 12);
        String fam = f.getFamily(java.util.Locale.ENGLISH), full = f.getFontName(java.util.Locale.ENGLISH);
        return n.equalsIgnoreCase(fam) || n.equalsIgnoreCase(f.getPSName()) || n.equalsIgnoreCase(full) || full.replace("-", " ").toLowerCase(java.util.Locale.ROOT).startsWith(n.toLowerCase(java.util.Locale.ROOT)) ? f : null;
    }

    private static Font load(String name) throws Exception {
        if (name.startsWith("sys:")) return system(name.substring(4));
        java.io.InputStream in = files.font(name);
        try { return Font.createFont(Font.TRUETYPE_FONT, in); } finally { in.close(); }
    }

    // ------------------------------------------------------------------ choosing

    private static final int N = 256, BIG = 640;

    static String pick(BufferedImage art, String title, String artist, String album) throws Exception {
        float[] big = grey(art, BIG), small = grey(art, N);
        Spot best = null;
        Search search = new Search(small);
        List<Font> guides = new ArrayList<Font>();
        for (String g : new String[]{"Inter Bold", "sys:Times New Roman", "sys:Snell Roundhand", "sys:HelveticaNeue-CondensedBlack", "sys:Impact"}) {
            Font f = g.startsWith("sys:") && !fonts().contains(g) ? null : load(g);
            if (f != null && guides.size() < 4) guides.add(f);
        }
        List<Spot> spots = new ArrayList<Spot>();
        for (String w : words(title, artist, album)) for (Font g : guides) {
            Spot s = search.find(w, g);
            if (s != null) spots.add(s);
        }
        java.util.Collections.sort(spots, new java.util.Comparator<Spot>() { public int compare(Spot a, Spot b) { return Float.compare(b.fit, a.fit); } });
        String font = null;
        float top = 0;
        List<Font> all = new ArrayList<Font>();
        for (String f : fonts()) all.add(load(f));
        for (int i = 0; i < Math.min(6, spots.size()); i++) for (int k = 0; k < all.size(); k++) {
            if (all.get(k) == null || all.get(k).canDisplayUpTo(spots.get(i).text) >= 0) continue;
            float fit = compare(big, spots.get(i), all.get(k));
            if (fit > top) { top = fit; font = fonts().get(k); best = spots.get(i); }
        }
        sure = top;
        if (font != null && top > 0.62f) return font;
        return mood(art);
    }

    /** What may be written on the cover: whole names and their longer words, as they are and in capitals. */
    private static Set<String> words(String title, String artist, String album) {
        Set<String> out = new LinkedHashSet<String>();
        for (String s : new String[]{album, artist, title}) {
            if (s == null) continue;
            s = s.replaceAll("\\s*[\\(\\[].*$", "").replaceAll("\\s+-\\s+.*$", "").replaceAll("(?i)\\s+feat\\.?\\s.*$", "").trim();       // "(Deluxe)", "- Single", "feat. …"
            if (s.length() < 3) continue;
            if (s.length() <= 18) { out.add(s); out.add(s.toUpperCase(java.util.Locale.ROOT)); }
            String longest = "";
            for (String w : s.split("[\\s,&]+")) if (w.length() > longest.length()) longest = w;
            if (longest.length() >= 4 && longest.length() <= 18) { out.add(longest); out.add(longest.toUpperCase(java.util.Locale.ROOT)); }
            if (out.size() >= 10) break;
        }
        return out;
    }

    private static final class Spot { String text; float x, y, w, h, fit; }        // 0..1 of the cover

    /** Looks for a word at many sizes: correlation of its shape with the whole cover at once. */
    private static final class Search {
        private final float[] re = new float[N * N], im = new float[N * N];
        private final double[] sum = new double[(N + 1) * (N + 1)], sq = new double[(N + 1) * (N + 1)];

        Search(float[] cover) {
            System.arraycopy(cover, 0, re, 0, N * N);
            for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) {
                double v = cover[y * N + x];
                int i = (y + 1) * (N + 1) + x + 1;
                sum[i] = v + sum[i - 1] + sum[i - N - 1] - sum[i - N - 2];
                sq[i] = v * v + sq[i - 1] + sq[i - N - 1] - sq[i - N - 2];
            }
            fft2(re, im, false);
        }

        private static double box(double[] s, int x, int y, int w, int h) {
            int a = y * (N + 1) + x, b = (y + h) * (N + 1) + x;
            return s[b + w] - s[b] - s[a + w] + s[a];
        }

        Spot find(String text, Font f) {
            if (f.canDisplayUpTo(text) >= 0) return null;
            Spot best = null;
            for (float w = N * 0.94f; w > 42; w *= 0.89f) {
                float[][] t = shape(text, f, w, 0, 2);
                int tw = (int) t[1][0], th = (int) t[1][1];
                if (th < 9 || th > N * 0.6f || tw > N) continue;
                float norm = zeroMean(t[0]);
                if (norm < 1e-3f) continue;
                float[] tr = new float[N * N], ti = new float[N * N];
                for (int y = 0; y < th; y++) System.arraycopy(t[0], y * tw, tr, y * N, tw);
                fft2(tr, ti, false);
                for (int i = 0; i < tr.length; i++) {                 // cover x conjugate of the word
                    float a = re[i] * tr[i] + im[i] * ti[i], b = im[i] * tr[i] - re[i] * ti[i];
                    tr[i] = a; ti[i] = b;
                }
                fft2(tr, ti, true);
                for (int y = 0; y + th <= N; y++) for (int x = 0; x + tw <= N; x++) {
                    double m = box(sum, x, y, tw, th), v = box(sq, x, y, tw, th) - m * m / (tw * th);
                    if (v < tw * th * 0.0012) continue;              // flat: nothing written there
                    float fit = (float) (Math.abs(tr[y * N + x]) / (norm * Math.sqrt(v)));
                    if (best != null && fit <= best.fit) continue;
                    if (best == null) best = new Spot();
                    best.text = text; best.fit = fit;
                    best.x = (x + 2f) / N; best.y = (y + 2f) / N; best.w = (tw - 4f) / N; best.h = (th - 4f) / N;
                }
            }
            return best;
        }
    }

    /** How well this font's letters lie on the word that was found (nudged and stretched a little to fit). */
    private static float compare(float[] cover, Spot s, Font f) {
        float w0 = s.w * BIG, best = 0;
        int step = Math.max(1, Math.round(w0 / 90));
        float natural = aspect(s.text, f), seen = w0 / (s.h * BIG);
        for (float sw : new float[]{0.92f, 0.96f, 1f, 1.04f, 1.08f}) for (int look = 0; look < 3; look++) {
            // its own proportions first, then the found ones, then between: spaced or narrowed lettering
            float w = w0 * sw, h = look == 0 ? w / natural : look == 1 ? w / seen : w / (float) Math.sqrt(natural * seen);
            float off = (float) Math.abs(Math.log(w / h / natural));
            if (h < 6 || h > BIG * 0.7f || off > 0.7f) continue;
            int pad = Math.max(2, Math.round(h * 0.08f));
            float[][] t = shape(s.text, f, w + pad * 2, h + pad * 2, pad);
            int tw = (int) t[1][0], th = (int) t[1][1];
            float norm = zeroMean(t[0]);
            int cx = Math.round((s.x + s.w / 2) * BIG - tw / 2f), cy = Math.round((s.y + s.h / 2) * BIG - th / 2f);
            int thin = Math.max(1, tw * th / 6000), reach = 5;
            for (int dy = -reach; dy <= reach; dy++) for (int dx = -reach; dx <= reach; dx++) {
                int ox = cx + dx * step, oy = cy + dy * step;
                if (ox < 0 || oy < 0 || ox + tw > BIG || oy + th > BIG) continue;
                double a = 0, m = 0, q = 0, tq = 0, tm = 0;
                int n = 0;
                for (int i = (dx + dy & 1); i < t[0].length; i += thin) {
                    float c = cover[(oy + i / tw) * BIG + ox + i % tw], v = t[0][i];
                    a += c * v; m += c; q += c * c; tq += v * v; tm += v; n++;
                }
                double var = q - m * m / n, tv = tq - tm * tm / n;
                if (var < n * 0.001 || tv <= 0) continue;
                float fit = (float) (Math.abs(a - m * tm / n) / Math.sqrt(var * tv)) * (1 - 0.35f * off);
                if (fit > best) best = fit;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ pictures of words

    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);

    private static float aspect(String s, Font f) {
        Rectangle2D b = f.deriveFont(100f).createGlyphVector(FRC, s).getOutline().getBounds2D();
        return (float) (b.getWidth() / Math.max(1, b.getHeight()));
    }

    /** The word's letters filling w x h (h 0 = as high as it gets) with an empty edge: {pixels, {width, height}}. */
    private static float[][] shape(String s, Font f, float w, float h, int pad) {
        GlyphVector v = f.deriveFont(100f).createGlyphVector(FRC, s);
        java.awt.Shape o = v.getOutline();
        Rectangle2D b = o.getBounds2D();
        double sx = (w - pad * 2) / b.getWidth(), sy = h <= 0 ? sx : (h - pad * 2) / b.getHeight();
        int tw = Math.max(1, Math.round(w)), th = Math.max(1, (int) Math.round(b.getHeight() * sy) + pad * 2);
        BufferedImage img = new BufferedImage(tw, th, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        AffineTransform at = new AffineTransform(sx, 0, 0, sy, pad - b.getX() * sx, pad - b.getY() * sy);
        g.fill(at.createTransformedShape(o));
        g.dispose();
        byte[] px = ((java.awt.image.DataBufferByte) img.getRaster().getDataBuffer()).getData();
        float[] out = new float[tw * th];
        for (int i = 0; i < out.length; i++) out[i] = (px[i] & 255) / 255f;
        return new float[][]{out, {tw, th}};
    }

    private static float zeroMean(float[] t) {
        double m = 0, q = 0;
        for (float v : t) m += v;
        m /= t.length;
        for (int i = 0; i < t.length; i++) { t[i] -= m; q += t[i] * t[i]; }
        return (float) Math.sqrt(q);
    }

    private static BufferedImage square(BufferedImage art, int n) {
        BufferedImage img = art;                                    // halved step by step, so letters stay clean
        while (img.getWidth() > n * 2 && img.getHeight() > n * 2) img = scaled(img, img.getWidth() / 2, img.getHeight() / 2);
        return scaled(img, n, n);
    }

    private static BufferedImage scaled(BufferedImage in, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(in, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    private static float[] grey(BufferedImage art, int n) {
        int[] p = square(art, n).getRGB(0, 0, n, n, null, 0, n);
        float[] out = new float[p.length];
        for (int i = 0; i < p.length; i++) out[i] = ((p[i] >> 16 & 255) * 0.35f + (p[i] >> 8 & 255) * 0.45f + (p[i] & 255) * 0.2f) / 255f;
        return out;
    }

    // ------------------------------------------------------------------ covers without words

    /** Kind of lettering for a look: brightness, colourfulness, contrast, fine detail and warmth, all 0..1. */
    private static final Object[][] MOODS = {
            {"Didot", 0.80f, 0.10f, 0.35f, 0.2f, 0.5f}, {"Futura", 0.70f, 0.45f, 0.45f, 0.2f, 0.4f},
            {"Arial Rounded MT Bold", 0.75f, 0.75f, 0.45f, 0.35f, 0.6f}, {"Marker Felt", 0.55f, 0.80f, 0.70f, 0.7f, 0.6f},
            {"HelveticaNeue-CondensedBlack", 0.25f, 0.15f, 0.70f, 0.6f, 0.5f}, {"*Helvetica Neue", 0.45f, 0.10f, 0.55f, 0.4f, 0.5f},
            {"Snell Roundhand", 0.60f, 0.35f, 0.25f, 0.15f, 0.9f}, {"Baskerville", 0.40f, 0.40f, 0.40f, 0.4f, 0.9f},
            {"American Typewriter", 0.60f, 0.25f, 0.40f, 0.7f, 0.8f}, {"Copperplate", 0.20f, 0.35f, 0.40f, 0.3f, 0.8f},
            {"Sora", 0.30f, 0.70f, 0.60f, 0.3f, 0.2f}, {"Inter Bold", 0.40f, 0.55f, 0.55f, 0.5f, 0.3f},
            {"Times New Roman", 0.15f, 0.08f, 0.25f, 0.15f, 0.5f},
    };

    private static String mood(BufferedImage art) {
        int n = 96;
        int[] p = square(art, n).getRGB(0, 0, n, n, null, 0, n);
        float bright = 0, colour = 0, q = 0, detail = 0, warm = 0, weight = 0;
        float[] hsb = new float[3];
        float[] grey = new float[p.length];
        for (int i = 0; i < p.length; i++) {
            Color.RGBtoHSB(p[i] >> 16 & 255, p[i] >> 8 & 255, p[i] & 255, hsb);
            grey[i] = ((p[i] >> 16 & 255) + (p[i] >> 8 & 255) + (p[i] & 255)) / 765f;
            float c = hsb[1] * hsb[2];
            bright += grey[i]; q += grey[i] * grey[i]; colour += c;
            warm += c * (0.5f + 0.5f * (float) Math.cos(Math.PI * 2 * (hsb[0] - 0.06f)));
            weight += c;
            if (i % n > 0 && i >= n) detail += Math.abs(grey[i] - grey[i - 1]) + Math.abs(grey[i] - grey[i - n]);
        }
        float m = p.length;
        bright /= m;
        float[] look = {bright, Math.min(1, colour / m * 1.6f), Math.min(1, (float) Math.sqrt(Math.max(0, q / m - bright * bright)) * 2.8f),
                Math.min(1, detail / m * 6), weight / m < 0.03f ? 0.5f : warm / weight};
        String best = "Inter Bold";
        float near = 1e9f;
        for (Object[] mood : MOODS) {
            String name = available((String) mood[0]);
            if (name == null) continue;
            float d = 0;
            for (int i = 0; i < 5; i++) { float e = look[i] - (Float) mood[i + 1]; d += e * e; }
            if (d < near) { near = d; best = name; }
        }
        return best;
    }

    /** The font of that kind this computer has. */
    private static String available(String name) {
        for (String[] kind : KINDS) if (kind[0].equals(name)) for (String f : fonts()) for (String k : kind) if (f.equals(k) || f.equals("sys:" + k)) return f;
        return null;
    }

    // ------------------------------------------------------------------ Fourier transform, N x N

    private static final float[] COS = new float[N / 2], SIN = new float[N / 2];
    static { for (int i = 0; i < N / 2; i++) { COS[i] = (float) Math.cos(2 * Math.PI * i / N); SIN[i] = (float) Math.sin(2 * Math.PI * i / N); } }

    private static void fft2(float[] re, float[] im, boolean back) {
        float[] a = new float[N], b = new float[N];
        for (int y = 0; y < N; y++) {
            System.arraycopy(re, y * N, a, 0, N); System.arraycopy(im, y * N, b, 0, N);
            fft(a, b, back);
            System.arraycopy(a, 0, re, y * N, N); System.arraycopy(b, 0, im, y * N, N);
        }
        for (int x = 0; x < N; x++) {
            for (int y = 0; y < N; y++) { a[y] = re[y * N + x]; b[y] = im[y * N + x]; }
            fft(a, b, back);
            for (int y = 0; y < N; y++) { re[y * N + x] = a[y]; im[y * N + x] = b[y]; }
        }
    }

    private static void fft(float[] re, float[] im, boolean back) {
        for (int i = 1, j = 0; i < N; i++) {
            int bit = N >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { float t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int len = 2; len <= N; len <<= 1) for (int i = 0, s = N / len; i < N; i += len) for (int k = 0; k < len / 2; k++) {
            float c = COS[k * s], d = back ? SIN[k * s] : -SIN[k * s];
            int u = i + k, v = u + len / 2;
            float x = re[v] * c - im[v] * d, y = re[v] * d + im[v] * c;
            re[v] = re[u] - x; im[v] = im[u] - y; re[u] += x; im[u] += y;
        }
        if (back) for (int i = 0; i < N; i++) { re[i] /= N; im[i] /= N; }
    }
}
