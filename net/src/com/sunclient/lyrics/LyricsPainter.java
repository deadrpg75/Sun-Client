package com.sunclient.lyrics;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Paints the line being sung into a picture about 30 times a second, on its own thread. Letters fill up as they are sung,
 * and a held word swells and shines letter by letter. {@link #pixels} is the picture, {@link #inverse} the same one with
 * its colours turned round, for where the text goes into blocks; both have colours multiplied by their opacity.
 */
public final class LyricsPainter {
    public static final int W = 1024, H = 512;
    private static final float SIZE = 62;
    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);

    /** The picture is this many times {@link #W} x {@link #H}: 2 when the text is so big on screen that it would look soft. */
    public int detail = 1;
    public int[] pixels = new int[W * H], inverse = new int[W * H];
    /** Held while the picture changes: lock it to read {@link #pixels}, {@link #detail}, {@link #top} and {@link #bottom}. */
    public final Object lock = new Object();
    /** The rows that changed since you last took the picture (set {@link #top} = {@link #bottom} = 0 after that). */
    public int top, bottom;
    /** New pixels are ready; hold {@link #lock} while reading them. */
    public volatile boolean fresh;
    /** Changes with every line (and song): what the picture in {@link #pixels} is about. Read it with the lock held. */
    public long line;
    /** Something is visible in the picture. */
    public volatile boolean anything;
    /** The part of the picture that holds text: left, top, right, bottom, each -1..1 from its middle (down is positive). */
    public volatile float[] box = {0, 0, 0, 0};

    /** Where fonts and Minecraft's letter sheet come from (each version keeps them elsewhere). */
    public interface Files { java.io.InputStream font(String name) throws Exception; BufferedImage letters() throws Exception; }

    private final Files files;
    private BufferedImage canvas = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB_PRE);
    private int inkTop, inkBottom;                                   // the rows of the canvas that hold something
    private volatile int wantedDetail = 1;
    private final BufferedImage soft = new BufferedImage(W / 4, H / 4, BufferedImage.TYPE_INT_ARGB_PRE);
    private final Map<String, Font> fonts = new HashMap<String, Font>();
    private final Map<String, Glyph> glyphs = new HashMap<String, Glyph>();
    private BufferedImage sheet;
    private boolean sheetTried;

    private volatile Lyrics.Song song;
    private volatile LyricsStyle style = new LyricsStyle();
    private volatile double heard;
    private volatile long heardAt, wantedAt;
    private volatile boolean playing;
    private Thread worker;

    private static final class Glyph { Shape shape; float width; }
    private static final class Letter { Glyph g; float x; Lyrics.Word word; int i, n; Lyrics.Word whole; }
    private static final class Block { List<List<Letter>> rows = new ArrayList<List<Letter>>(); List<Float> widths = new ArrayList<Float>(); float height; }
    private static final class Ink { Shape shape; int top, bottom; float alpha, glow, y0, y1; }

    private final Map<Lyrics.Line, Block> blocks = new java.util.IdentityHashMap<Lyrics.Line, Block>();
    private String laidOut = "";

    private final int red, blue;                                     // where those colours go in an int

    /** @param rgba bytes in the order red, green, blue, alpha (what the newer versions upload); otherwise ARGB ints. */
    public LyricsPainter(Files files, boolean rgba) { CoverFont.files = files; this.files = files; red = rgba ? 0 : 16; blue = rgba ? 16 : 0; }

    /** Every frame while lyrics are wanted: what is playing and where it is ({@code seconds}, with your timing correction). */
    public void show(Lyrics.Song song, double seconds, boolean playing, LyricsStyle style) {
        this.song = song;
        this.style = style;
        // the player is asked once a second: small differences are eased away instead of making words jump
        double guess = now(), off = seconds - guess;
        heard = Math.abs(off) > 0.5 || !playing ? seconds : guess + off * 0.05;
        heardAt = System.nanoTime();
        this.playing = playing;
        wantedAt = System.currentTimeMillis();
        if (worker == null || !worker.isAlive()) {
            worker = new Thread(new Runnable() { public void run() { work(); } }, "Sun lyrics painter");
            worker.setDaemon(true);
            worker.setPriority(Thread.MIN_PRIORITY);
            worker.start();
        }
    }

    /** How wide the whole picture is on screen, in pixels: decides how finely it is painted. */
    public void wide(float px) { wantedDetail = px > (wantedDetail == 2 ? 1000 : 1200) ? 2 : 1; }

    private double now() { return heard + (playing ? (System.nanoTime() - heardAt) / 1e9 : 0); }

    private void work() {
        while (System.currentTimeMillis() - wantedAt < 2000) {
            long t = System.nanoTime();
            try { paint(song, now(), style); } catch (RuntimeException e) { anything = false; }
            long left = (playing ? 33 : 120) - (System.nanoTime() - t) / 1_000_000;
            try { Thread.sleep(Math.max(4, left)); } catch (InterruptedException e) { return; }
        }
        anything = false;
    }

    // ------------------------------------------------------------------ one picture

    private void paint(Lyrics.Song song, double pos, LyricsStyle st) {
        if (song == null) { anything = false; return; }
        String key = st.font + st.uppercase + st.clean + st.spacing + st.lineSpacing + st.width + System.identityHashCode(song);
        if (!key.equals(laidOut)) { blocks.clear(); laidOut = key; }
        List<Lyrics.Line> lines = song.lines;
        int cur = -1;
        double lead = 0.18;
        for (int i = 0; i < lines.size() && lines.get(i).start - lead <= pos; i++) cur = i;

        // how far the change to this line has got; the text moves on by that much
        float move = cur < 0 ? 0 : (float) Math.min(1, (pos - lines.get(cur).start + lead) / 0.42);
        if (st.entrance.equals("None")) move = cur < 0 ? 0 : 1;
        float eased = 1 - (1 - move) * (1 - move) * (1 - move), focus = cur < 0 ? -1 : cur - 1 + eased;

        // a long break: the line leaves, three dots count down to the next one
        double from = cur < 0 ? 0 : lines.get(cur).end, to = cur + 1 < lines.size() ? lines.get(cur + 1).start : -1;
        boolean pause = to < 0 ? pos > from + 3 : to - from > 5;
        float gone = pause ? clamp((float) (pos - from - 1.2) / 0.6f) : 0, dots = 0;
        if (pause && to > 0 && st.dots) dots = gone * clamp((float) (to - lead - pos) / 0.4f);

        List<Ink> ink = new ArrayList<Ink>();
        float mid = H / 2f, gap = SIZE * (0.35f + st.lineSpacing);
        int first = Math.max(0, cur - 1 - st.before), last = Math.min(lines.size() - 1, cur + 1 + st.after);
        float[] centre = new float[Math.max(1, last - first + 2)];
        for (int i = first; i <= last; i++) {
            float h = block(lines.get(i), st).height;
            centre[i - first] = i == first ? h / 2 : centre[i - first - 1] + block(lines.get(i - 1), st).height / 2 + gap + h / 2;
        }
        int lo = Math.max(first, Math.min(last, (int) Math.floor(focus))), hi = Math.min(last, lo + 1);
        float at = centre[lo - first] + (centre[hi - first] - centre[lo - first]) * clamp(focus - lo);
        // looking just past the end of the list keeps moving at the same pace
        if (focus < first) at = centre[0] - SIZE * 1.6f * (first - focus);
        float zoom = 1 / (1 + 0.4f * Math.max(st.before, st.after));      // room for the lines around it
        float left = W, right = 0, top = H, bottom = 0;
        for (int i = first; i <= last; i++) {
            float d = i - focus, a;
            boolean shown = d < 0 ? -d <= st.before + 0.001f : d <= st.after + 0.001f;
            float far = shown ? 0.42f : 0;
            a = Math.abs(d) >= 1 ? far * (Math.abs(d) > (d < 0 ? st.before : st.after) + 0.001f ? 0 : 1)
                    : 1 + ((d < 0 ? st.before : st.after) > 0 ? 0.42f - 1 : -1) * Math.abs(d);
            a *= 1 - gone;
            if (st.apart && i < cur && st.before == 0) a = 0;          // it fades out where it stood (LyricsPlace)
            if (i < cur && lines.get(i + 1).start - lines.get(i).end > 5) a = 0;      // it already left during the break
            if (a < 0.01f) continue;
            float y = mid + (centre[i - first] - at) * zoom, scale = zoom;
            if (!st.entrance.equals("Rise") && st.before + st.after == 0) y = mid;       // it appears in place
            if (st.entrance.equals("Pop")) scale *= 1 - 0.22f * Math.min(1, Math.abs(d));
            Block b = block(lines.get(i), st);
            float fit = Math.min(1, H * 0.92f / b.height);
            line(ink, b, lines.get(i), W / 2f, y, a, scale * fit, pos, st, i == cur);
        }
        if (dots > 0.01f) {
            float p = (float) ((pos - from) / Math.max(0.1, to - from));
            for (int i = 0; i < 3; i++) {
                float full = clamp(p * 3 - i), r = SIZE * (0.13f + 0.03f * (float) Math.sin(pos * 3 + i * 0.9f)) * (0.85f + 0.3f * full), x = W / 2f + (i - 1) * SIZE * 0.62f;
                Ink k = new Ink();
                k.shape = new Ellipse2D.Float(x - r, mid - r, r * 2, r * 2);
                colour(k, st, full, x, mid - r, mid + r, pos);
                k.alpha *= dots; k.glow = full * dots;
                ink.add(k);
            }
        }
        for (Ink k : ink) {
            Rectangle2D r = k.shape.getBounds2D();
            if (r.isEmpty()) continue;
            left = Math.min(left, (float) r.getMinX()); right = Math.max(right, (float) r.getMaxX());
            top = Math.min(top, (float) r.getMinY()); bottom = Math.max(bottom, (float) r.getMaxY());
        }

        int k0 = wantedDetail, w = W * k0, h = H * k0;
        if (canvas.getWidth() != w) { canvas = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE); inkTop = 0; inkBottom = h; }
        // only the rows with text in them (and those of the picture before) are worked on
        float room = SIZE * 1.6f + st.shadowDistance * SIZE * 0.22f;
        int y0 = right > left ? Math.max(0, (int) ((top - room) * k0)) : 0, y1 = right > left ? Math.min(h, (int) ((bottom + room) * k0) + 1) : 0;
        int from0 = y1 > y0 ? Math.min(y0, inkBottom > inkTop ? inkTop : y0) : inkTop, to0 = Math.max(y1, inkBottom);
        inkTop = y0; inkBottom = y1;
        Graphics2D g = canvas.createGraphics();
        try {
            g.setComposite(AlphaComposite.Clear);
            g.fillRect(0, from0, w, to0 - from0);
            g.setComposite(AlphaComposite.SrcOver);
            g.clipRect(0, y0, w, y1 - y0);
            g.scale(k0, k0);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            if (st.panel > 0 && right > left) {
                float most = 0;
                for (Ink k : ink) most = Math.max(most, k.alpha);
                float pad = SIZE * 0.5f;
                g.setColor(argb(st.panelColour, st.panel * Math.min(1, most * 1.5f)));
                g.fill(new RoundRectangle2D.Float(left - pad, top - pad, right - left + pad * 2, bottom - top + pad * 2, pad, pad));
            }
            if (st.shadow > 0.01f) {
                float o = st.shadowDistance * SIZE * 0.22f;
                blurred(g, ink, st.shadowColour, false, 1 + st.shadowBlur * 7, o, Math.min(1, st.shadow * 1.4f), 1);
            }
            if (st.glow > 0.01f) blurred(g, ink, st.ownGlow ? st.glowColour : 0, true, 2 + st.glowSize * 16, 0, Math.min(1, st.glow * 1.3f), st.glow > 0.6f ? 3 : 2);
            if (st.outline > 0.01f) {
                g.setStroke(new BasicStroke(st.outline * SIZE * 0.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (Ink k : ink) { g.setColor(argb(st.outlineColour, k.alpha)); g.draw(k.shape); }
            }
            for (Ink k : ink) {
                g.setPaint(k.top == k.bottom ? argb(k.top, k.alpha) : new GradientPaint(0, k.y0, argb(k.top, k.alpha), 0, k.y1, argb(k.bottom, k.alpha)));
                g.fill(k.shape);
            }
        } finally { g.dispose(); }

        int[] px = ((DataBufferInt) canvas.getRaster().getDataBuffer()).getData();
        int o = Math.round(clamp(st.opacity) * 256);
        synchronized (lock) {
            if (detail != k0) { detail = k0; pixels = new int[w * h]; inverse = new int[w * h]; this.top = 0; this.bottom = h; }
            else if (this.bottom > this.top) { this.top = Math.min(this.top, from0); this.bottom = Math.max(this.bottom, to0); }
            else { this.top = from0; this.bottom = to0; }
            for (int i = from0 * w; i < to0 * w; i++) {
                int p = px[i];
                if (p == 0) { pixels[i] = inverse[i] = 0; continue; }
                int a = (p >>> 24) * o >> 8, r = (p >> 16 & 255) * o >> 8, gr = (p >> 8 & 255) * o >> 8, b = (p & 255) * o >> 8;
                pixels[i] = a << 24 | r << red | gr << 8 | b << blue;
                inverse[i] = a << 24 | Math.max(0, a - r) << red | Math.max(0, a - gr) << 8 | Math.max(0, a - b) << blue;
            }
            line = ((long) System.identityHashCode(song) << 32) + cur;
            fresh = true;
        }
        if (right > left) box = new float[]{left * 2 / W - 1, top * 2 / H - 1, right * 2 / W - 1, bottom * 2 / H - 1};
        anything = !ink.isEmpty();
    }

    /** One line of the song: every letter where it belongs, in its colour. */
    private void line(List<Ink> out, Block b, Lyrics.Line l, float cx, float cy, float alpha, float scale, double pos, LyricsStyle st, boolean current) {
        float wide = 0, row = SIZE * (1.2f + st.lineSpacing);
        for (float w : b.widths) wide = Math.max(wide, w);
        for (int r = 0; r < b.rows.size(); r++) {
            float w = b.widths.get(r), x0 = st.align.equals("Left") ? -wide / 2 : st.align.equals("Right") ? wide / 2 - w : -w / 2;
            float base = -b.height / 2 + r * row + SIZE * 0.92f;
            for (Letter c : b.rows.get(r)) {
                double span = Math.max(0.05, c.word.end - c.word.start), t = (pos - c.word.start) / span;
                float done;
                if (st.highlight.equals("Letter by letter")) done = clamp((float) (t * (c.n + 0.6) - c.i));
                else if (st.highlight.equals("Word by word")) done = clamp((float) ((pos - c.word.start + 0.03) / 0.12));
                else done = current || pos > l.end ? 1 : 0;
                if (st.highlight.equals("Off")) done = 1;

                // a held word: a swell runs through its letters, as long as the singer holds it
                double held = c.whole.end - c.whole.start;
                float swell = 0;
                if (st.emphasis > 0 && held > 0.75 && c.n <= 14) {
                    double tt = (pos - c.word.start) / span, u = (tt * 1.35 - (c.i + 0.5) / c.n - 0.12) / 0.3;
                    swell = (float) (Math.exp(-u * u) * Math.min(1, (held - 0.75) / 0.9 + 0.35)) * st.emphasis * clamp((float) tt * 5);
                    if (tt < 0 || tt > 1.6) swell = 0;
                }
                float x = x0 + c.x, y = base - SIZE * (0.07f * st.lift * smooth(done) + 0.08f * swell);
                if (st.wave > 0) y += (float) Math.sin(pos * 3.2 + x * 0.018) * SIZE * 0.12f * st.wave;
                float a = alpha;
                if (st.entrance.equals("Typewriter")) a *= clamp((float) ((pos - c.word.start) / span * c.n - c.i + 1));
                if (c.g.shape == null || a < 0.01f) continue;
                float s = scale * (1 + 0.2f * swell), gx = cx + (x + c.g.width / 2) * scale, gy = cy + (y - SIZE * 0.3f) * scale;
                AffineTransform at = new AffineTransform();
                at.translate(gx, gy);
                at.scale(s, s);
                at.translate(-c.g.width / 2, SIZE * 0.3f);
                Ink k = new Ink();
                k.shape = at.createTransformedShape(c.g.shape);
                colour(k, st, done, gx, gy - SIZE * 0.45f * s, gy + SIZE * 0.4f * s, pos);
                k.alpha *= a;
                k.glow = a * Math.min(1.4f, (0.25f + 0.75f * done) + swell);
                out.add(k);
            }
        }
    }

    /** The colour of something at x that is sung this far. */
    private static void colour(Ink k, LyricsStyle st, float done, float x, float y0, float y1, double time) {
        int a = st.sung, b = st.second;
        if (st.colours.equals("Album cover")) { a = st.album; b = st.album2; }
        else if (st.colours.equals("Rainbow")) { a = Color.HSBtoRGB((float) (x / W * 0.8 - time * 0.12), 0.55f, 1); b = Color.HSBtoRGB((float) (x / W * 0.8 - time * 0.12) + 0.12f, 0.6f, 1); }
        int top = a, low = a;
        if (st.gradient.equals("Down")) low = b;
        else if (st.gradient.equals("Across")) top = low = mix(a, b, clamp((x / W - 0.2f) / 0.6f));
        else if (st.gradient.equals("Moving")) top = low = mix(a, b, 0.5f + 0.5f * (float) Math.sin(x / W * 7 - time * 2.2));
        k.top = mix(st.colours.equals("Custom") ? st.unsung : top, top, done);
        k.bottom = mix(st.colours.equals("Custom") ? st.unsung : low, low, done);
        k.alpha = st.waiting + (1 - st.waiting) * done;
        k.y0 = y0; k.y1 = y1;
    }

    /** Everything again, blurred, under the text: the shadow ({@code glow} false) or the glow, in each letter's own colour if none is given. */
    private void blurred(Graphics2D g, List<Ink> ink, int colour, boolean glow, float radius, float shift, float alpha, int times) {
        Graphics2D s = soft.createGraphics();
        s.setComposite(AlphaComposite.Clear);
        s.fillRect(0, 0, W / 4, H / 4);
        s.setComposite(AlphaComposite.SrcOver);
        s.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        s.scale(0.25, 0.25);
        s.translate(shift, shift);
        for (Ink k : ink) {
            s.setColor(argb(colour != 0 ? colour : mix(k.top, k.bottom, 0.5f), Math.min(1, glow ? k.glow : k.alpha)));
            s.fill(k.shape);
        }
        s.dispose();
        int r = Math.max(1, Math.round(radius / 4 * 1.2f));
        int[] px = ((DataBufferInt) soft.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < 2; i++) { box(px, W / 4, H / 4, r, true); box(px, W / 4, H / 4, r, false); }
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, clamp(alpha)));
        for (int i = 0; i < times; i++) g.drawImage(soft, 0, 0, W, H, null);
        g.setComposite(AlphaComposite.SrcOver);
    }

    private static void box(int[] px, int w, int h, int r, boolean across) {
        int len = across ? w : h, lines = across ? h : w, step = across ? 1 : w, n = r * 2 + 1;
        int[] row = new int[len];
        for (int l = 0; l < lines; l++) {
            int o = across ? l * w : l, a = 0, re = 0, g = 0, b = 0;
            for (int i = 0; i < len; i++) row[i] = px[o + i * step];
            for (int i = -r; i < len; i++) {
                if (i + r < len) { int p = row[i + r]; a += p >>> 24; re += p >> 16 & 255; g += p >> 8 & 255; b += p & 255; }
                if (i - r - 1 >= 0) { int p = row[i - r - 1]; a -= p >>> 24; re -= p >> 16 & 255; g -= p >> 8 & 255; b -= p & 255; }
                if (i >= 0) px[o + i * step] = a / n << 24 | re / n << 16 | g / n << 8 | b / n;
            }
        }
    }

    // ------------------------------------------------------------------ letters

    private Block block(Lyrics.Line l, LyricsStyle st) {
        Block b = blocks.get(l);
        if (b != null) return b;
        b = new Block();
        float max = W * 0.92f * Math.max(0.2f, st.width), space = SIZE * 0.3f + st.spacing * SIZE * 0.3f, x = 0;
        List<Letter> row = new ArrayList<Letter>();
        for (int i = 0; i < l.words.size(); ) {
            int end = i + 1;                                         // a word with all its syllables stays on one row
            while (end < l.words.size() && l.words.get(end).joined) end++;
            Lyrics.Word whole = new Lyrics.Word("", l.words.get(i).start, l.words.get(end - 1).end, false);
            List<Letter> word = new ArrayList<Letter>();
            float w = 0;
            StringBuilder full = new StringBuilder();
            for (int k = i; k < end; k++) full.append(l.words.get(k).text);
            String text = st.clean ? CleanWords.clean(full.toString()) : full.toString();
            for (int k = i, at = 0; k < end; k++) {
                Lyrics.Word part = l.words.get(k);
                String t = text.substring(at, at += part.text.length());
                if (st.uppercase) t = t.toUpperCase(java.util.Locale.ROOT);
                List<String> cut = letters(t);
                for (int c = 0; c < cut.size(); c++) {
                    Letter e = new Letter();
                    e.g = glyph(cut.get(c), st.font);
                    e.x = w; e.word = part; e.i = c; e.n = cut.size();
                    e.whole = end - i > 1 ? part : whole;            // held syllables swell by themselves
                    w += e.g.width + st.spacing * SIZE * 0.3f;
                    word.add(e);
                }
            }
            if (x > 0 && x + space + w > max) { b.rows.add(row); b.widths.add(x); row = new ArrayList<Letter>(); x = 0; }
            if (x > 0) x += space;
            for (Letter e : word) { e.x += x; row.add(e); }
            x += w;
            i = end;
        }
        if (!row.isEmpty()) { b.rows.add(row); b.widths.add(x); }
        b.height = Math.max(1, b.rows.size()) * SIZE * (1.2f + st.lineSpacing);
        blocks.put(l, b);
        return b;
    }

    /** The word's letters; scripts whose letters join up stay in one piece. */
    private static List<String> letters(String s) {
        List<String> out = new ArrayList<String>();
        for (int i = 0; i < s.length(); i++) {
            Character.UnicodeBlock u = Character.UnicodeBlock.of(s.charAt(i));
            char c = s.charAt(i);
            if (c >= 0x0590 && c <= 0x0DFF || c >= 0x0E00 && c <= 0x109F || Character.getType(c) == Character.NON_SPACING_MARK || u == null) { out.clear(); out.add(s); return out; }
        }
        for (int i = 0; i < s.length(); ) { int n = Character.charCount(s.codePointAt(i)); out.add(s.substring(i, i + n)); i += n; }
        return out;
    }

    private Glyph glyph(String s, String font) {
        String key = font + "|" + s;
        Glyph g = glyphs.get(key);
        if (g != null) return g;
        g = font.equals("Minecraft") ? pixel(s) : null;
        if (g == null) {
            g = new Glyph();
            Font f = font(font.equals("Minecraft") ? "Inter Bold" : font);
            if (f.canDisplayUpTo(s) >= 0) f = new Font(Font.SANS_SERIF, Font.BOLD, 12).deriveFont(SIZE);
            char[] c = s.toCharArray();
            boolean rtl = c.length > 0 && c[0] >= 0x0590 && c[0] <= 0x08FF;
            GlyphVector v = f.layoutGlyphVector(FRC, c, 0, c.length, rtl ? Font.LAYOUT_RIGHT_TO_LEFT : Font.LAYOUT_LEFT_TO_RIGHT);
            g.shape = v.getOutline();
            g.width = (float) v.getGlyphPosition(v.getNumGlyphs()).getX();
        }
        glyphs.put(key, g);
        return g;
    }

    /** A letter from Minecraft's own sheet (your resource pack's), as squares. */
    private Glyph pixel(String s) {
        if (!sheetTried) {
            sheetTried = true;
            try { sheet = files.letters(); } catch (Exception e) { sheet = null; }
        }
        char c = s.charAt(0);
        if (c == '\u2019' || c == '\u2018') c = '\'';
        if (c == '\u201C' || c == '\u201D') c = '"';
        if (sheet == null || s.length() != 1 || c < 33 || c > 126) return null;
        int cell = sheet.getWidth() / 16, ox = c % 16 * cell, oy = c / 16 * cell, right = -1;
        float u = SIZE * 1.02f / cell;
        Path2D.Float p = new Path2D.Float(Path2D.WIND_NON_ZERO);
        for (int y = 0; y < cell; y++) for (int x = 0; x < cell; x++) {
            if (sheet.getRGB(ox + x, oy + y) >>> 24 < 128) continue;
            int to = x;                                              // whole runs, so no seams show between pixels
            while (to + 1 < cell && sheet.getRGB(ox + to + 1, oy + y) >>> 24 >= 128) to++;
            p.append(new Rectangle2D.Float(x * u, (y - cell * 7 / 8f) * u, (to - x + 1) * u, u * 1.02f), false);
            right = Math.max(right, to);
            x = to;
        }
        if (right < 0) return null;
        Glyph g = new Glyph();
        g.shape = p;
        g.width = (right + 1 + cell / 8f) * u;
        return g;
    }

    private Font font(String name) {
        Font f = fonts.get(name);
        if (f == null) {
            if (name.startsWith("sys:") && (f = CoverFont.system(name.substring(4))) != null) {
                fonts.put(name, f = f.deriveFont(SIZE));
                return f;
            }
            try {
                java.io.InputStream in = files.font(name);
                try { f = Font.createFont(Font.TRUETYPE_FONT, in); } finally { in.close(); }
            } catch (Exception e) { f = new Font(Font.SANS_SERIF, Font.BOLD, 12); }
            fonts.put(name, f = f.deriveFont(SIZE));
        }
        return f;
    }

    // ------------------------------------------------------------------ helpers

    private static float clamp(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
    private static float smooth(float t) { return t * t * (3 - 2 * t); }

    private static Color argb(int rgb, float a) { return new Color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Math.round(clamp(a) * 255)); }

    private static int mix(int a, int b, float t) {
        if (t <= 0) return a & 0xFFFFFF;
        if (t >= 1) return b & 0xFFFFFF;
        int r = 0;
        for (int s = 16; s >= 0; s -= 8) r |= Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t) << s;
        return r;
    }
}
