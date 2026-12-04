import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Launcher wallpaper: Steve and a sheep on a clifftop, watching the sun set behind a mountain range.
 * Blocks and both models use the game's own 16x16 block textures and entity skins.
 *
 *   java CliffSunset.java <minecraft 1.8.9 jar> <output.jpg> [width height samples]
 */
public class CliffSunset {
    // ------------------------------------------------------------------ world

    static final int SX = 800, SZ = 660, SY = 236;
    static final int CX = 400;                         // the view looks down +Z from x = CX
    static final int HT = 100;                         // clifftop height
    static final int WATER = 57;
    static final double SURF = WATER + 0.875;
    static final byte AIR = 0, GRASS = 1, DIRT = 2, STONE = 3, SNOW = 4, LOG = 5, LEAVES = 6, SLOG = 7, SLEAVES = 8,
            GRAVEL = 9, SAND = 10, ROCK = 11;

    final byte[] world = new byte[SX * SY * SZ];
    final int[] height = new int[SX * SZ];
    final boolean[] snowTop = new boolean[SX * SZ];
    final long seed = 2718;
    final Random rnd = new Random(seed);

    int[] grassTop, grassSide, grassOverlay, dirt, stone, rock, snow, snowSide, log, logTop, leaves, slog, slogTop, sleaves,
            gravel, sand, water;
    int[] steveTex, sheepTex, furTex;

    // light: what the scene is shaded with; sun: where the visible sun sits (just above a ridge)
    double[] light, sun, sunR, sunU;
    static final double SUN_R = 0.042;                 // half size of the square sun (gnomonic units)
    double camX, camY, camZ;
    double[] fwd, right, up;
    double fovScale;

    final List<Entity> entities = new ArrayList<>();

    // ------------------------------------------------------------------ noise

    double hash(int x, int z, int salt) {
        long h = seed * 6364136223846793005L + x * 374761393L + z * 668265263L + salt * 2246822519L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    double value(double x, double z, int salt) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        double fx = x - x0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = hash(x0, z0, salt), b = hash(x0 + 1, z0, salt), c = hash(x0, z0 + 1, salt), d = hash(x0 + 1, z0 + 1, salt);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fz;
    }

    double fbm(double x, double z, int oct, int salt) {
        double sum = 0, amp = 1, norm = 0;
        for (int i = 0; i < oct; i++) {
            sum += value(x, z, salt + i * 31) * amp;
            norm += amp;
            amp *= 0.5;
            x *= 2.03;
            z *= 2.03;
        }
        return sum / norm;
    }

    /** Ridged noise: sharp crests where the value noise crosses 0.5. */
    double ridged(double x, double z, int oct, int salt) {
        double sum = 0, amp = 1, norm = 0, w = 1;
        for (int i = 0; i < oct; i++) {
            double n = 1 - Math.abs(value(x, z, salt + i * 17) * 2 - 1);
            n = n * n * w;
            w = Math.min(1, n * 1.6);
            sum += n * amp;
            norm += amp;
            amp *= 0.5;
            x *= 2.07;
            z *= 2.07;
        }
        return sum / norm;
    }

    static double smooth(double a, double b, double t) {
        t = Math.max(0, Math.min(1, (t - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    static double lerp(double a, double b, double t) { return a + (b - a) * t; }

    // ------------------------------------------------------------------ generation

    int idx(int x, int y, int z) { return (y * SZ + z) * SX + x; }

    byte get(int x, int y, int z) {
        if (y < 0) return STONE;
        if (x < 0 || z < 0 || x >= SX || z >= SZ || y >= SY) return AIR;
        return world[idx(x, y, z)];
    }

    void set(int x, int y, int z, byte b) {
        if (x < 0 || z < 0 || x >= SX || z >= SZ || y < 0 || y >= SY) return;
        world[idx(x, y, z)] = b;
    }

    /** Where the clifftop ends (z) for a given x: a promontory whose edge falls away towards the camera on the left. */
    double edge(int x) {
        double e = 31 + (Math.abs(x - CX - 3) < 6 ? 0 : 1) * (value(x / 5.0, 0, 5) - 0.5) * 4 + (value(x / 17.0, 3, 6) - 0.5) * 5;
        if (x < CX) e -= (CX - x) * 1.5;
        if (x > CX + 12) e += (x - CX - 12) * 0.5;
        return e;
    }

    /** Mountain peaks: x, z, height above the valley, radius. */
    final List<double[]> peaks = new ArrayList<>();

    void placePeaks() {
        Random r = new Random(seed + 1);
        double notch = 284;                                  // the sun sets into the gap here (far range)
        peaks.add(new double[]{notch - 78, 470, 128, 125});
        peaks.add(new double[]{notch + 70, 492, 116, 118});
        for (double x = -120; x < SX + 120; x += 52 + r.nextDouble() * 26) {
            if (Math.abs(x - notch) < 70) continue;
            peaks.add(new double[]{x, 450 + r.nextDouble() * 110, 72 + r.nextDouble() * 50, 85 + r.nextDouble() * 45});
        }
        for (double x = -60; x < SX + 60; x += 40 + r.nextDouble() * 24) {
            peaks.add(new double[]{x, 255 + r.nextDouble() * 80, 30 + r.nextDouble() * 38, 50 + r.nextDouble() * 28});
        }
    }

    double mountains(int x, int z) {
        double best = 0;
        double wx = (fbm(x / 40.0, z / 40.0, 3, 90) - 0.5) * 50, wz = (fbm(x / 40.0 + 7, z / 40.0, 3, 91) - 0.5) * 50;
        for (double[] p : peaks) {
            double dx = x + wx - p[0], dz = (z + wz - p[1]) * 1.15;
            double d = Math.sqrt(dx * dx + dz * dz) / p[3];
            if (d >= 1) continue;
            double h = p[2] * Math.pow(1 - d, 1.55);
            best = Math.max(best, h);
        }
        // craggy detail: ridged noise scaled with the height, so summits are rough and valleys smooth
        double crag = (ridged(x / 14.0, z / 14.0, 3, 20) - 0.35) * 0.32 * best;
        return best + crag + smooth(400, 540, z) * 26;
    }

    double terrain(int x, int z) {
        // valley floor with a winding river
        double valley = 60 + (fbm(x / 42.0, z / 42.0, 4, 10) - 0.5) * 12;
        double rx = CX - 40 + Math.sin(z / 52.0 + 0.8) * 70 + (fbm(z / 30.0, 3, 3, 12) - 0.5) * 30;
        double riverW = 5 + fbm(z / 25.0, 7, 2, 13) * 7 + smooth(80, 220, z) * 6;
        double rd = Math.abs(x - rx);
        valley = lerp(valley, WATER - 3, smooth(riverW + 9, riverW, rd));
        double sides = Math.pow(Math.abs(x - CX) / 400.0, 2) * 50 * smooth(40, 200, z);
        double h = valley + mountains(x, z) + sides;
        // the clifftop and its rock face
        double dz = z - edge(x);
        if (dz < 0) {
            boolean calm = Math.abs(x - CX - 2) < 13;
            h = HT + (calm ? 0 : Math.round((fbm(x / 13.0, z / 13.0, 3, 60) - 0.5) * 3));
        } else {
            double drop = HT - Math.pow(dz, 1.2) * 4.2 + (fbm(x / 4.0, z / 4.0, 2, 61) - 0.5) * 8;
            h = Math.max(h, Math.min(HT, drop));
        }
        return h;
    }

    void generate() {
        placePeaks();
        for (int x = 0; x < SX; x++)
            for (int z = 0; z < SZ; z++)
                height[z * SX + x] = (int) Math.max(4, Math.min(SY - 8, Math.round(terrain(x, z))));
        for (int x = 0; x < SX; x++) {
            for (int z = 0; z < SZ; z++) {
                int hi = height[z * SX + x];
                int steep = 0;
                for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int nx = Math.max(0, Math.min(SX - 1, x + o[0])), nz = Math.max(0, Math.min(SZ - 1, z + o[1]));
                    steep = Math.max(steep, hi - height[nz * SX + nx]);
                }
                double snowLine = 152 + (fbm(x / 9.0, z / 9.0, 2, 80) - 0.5) * 22;
                boolean snowy = hi > snowLine && steep <= 3 + (hi - snowLine) / 6;
                boolean rocky = steep > 2 || (hi > 120 && fbm(x / 7.0, z / 7.0, 2, 81) < 0.55 + (hi - 120) / 80.0);
                if (hi < 110 && z > 50 && steep <= 3) rocky = false;
                for (int y = 0; y <= hi; y++) {
                    byte b;
                    if (y < hi - 3) b = hash(x * 3 + y, z, 82) < 0.12 && y > 70 ? ROCK : STONE;
                    else if (y < hi) b = rocky ? STONE : DIRT;
                    else b = rocky ? (hi > 115 ? ROCK : STONE) : GRASS;
                    if (hi <= WATER + 1 && y >= hi - 2) b = hi <= WATER - 1 ? GRAVEL : SAND;
                    // the cliff face: grass and dirt on top, then stone with streaks of andesite
                    if (z < 60 && y < hi - 3) b = fbm(x / 3.0, y / 2.0, 2, 83) < 0.38 ? ROCK : STONE;
                    world[idx(x, y, z)] = b;
                }
                snowTop[z * SX + x] = snowy;
                if (snowy) world[idx(x, hi, z)] = SNOW;
            }
        }
        // trees: oaks and spruces on the valley floor and the lower slopes
        int spacing = 7;
        for (int gx = 0; gx < SX; gx += spacing) {
            for (int gz = 50; gz < 330; gz += spacing) {
                int x = gx + (int) (hash(gx, gz, 11) * (spacing - 2)), z = gz + (int) (hash(gx, gz, 12) * (spacing - 2));
                if (x < 4 || x >= SX - 4) continue;
                int h = height[z * SX + x];
                if (h <= WATER + 1 || get(x, h, z) != GRASS || h > 135) continue;
                double forest = fbm(x / 36.0, z / 36.0, 3, 60);
                if (hash(x, z, 13) > forest * 0.9 - 0.12) continue;
                if (z < edge(x) + 6) continue;
                if (h > 72 || hash(x, z, 14) < 0.55) spruce(x, h + 1, z);
                else oak(x, h + 1, z);
            }
        }
    }

    void oak(int x, int y, int z) {
        int trunk = 4 + rnd.nextInt(2);
        for (int i = 0; i < trunk; i++) set(x, y + i, z, LOG);
        for (int dy = trunk - 2; dy <= trunk + 1; dy++) {
            int r = dy >= trunk ? 1 : 2;
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) == r && Math.abs(dz) == r && rnd.nextDouble() < 0.6) continue;
                    if (get(x + dx, y + dy, z + dz) == AIR) set(x + dx, y + dy, z + dz, LEAVES);
                }
        }
    }

    void spruce(int x, int y, int z) {
        int trunk = 7 + rnd.nextInt(5);
        for (int i = 0; i < trunk; i++) set(x, y + i, z, SLOG);
        set(x, y + trunk, z, SLEAVES);
        set(x, y + trunk + 1, z, SLEAVES);
        int r = 0;
        for (int dy = trunk; dy >= 2; dy--) {
            r = (trunk - dy) % 3 == 2 ? Math.max(1, r - 1) : Math.min(3, (trunk - dy + 2) / 3 + (dy == 2 ? 0 : 0));
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) > r + (r > 1 ? 1 : 0)) continue;
                    if (get(x + dx, y + dy, z + dz) == AIR) set(x + dx, y + dy, z + dz, SLEAVES);
                }
        }
    }

    // ------------------------------------------------------------------ textures

    static int[] read(ZipFile zip, String path, int w, int h) throws Exception {
        ZipEntry e = zip.getEntry("assets/minecraft/textures/" + path + ".png");
        try (InputStream in = zip.getInputStream(e)) {
            BufferedImage img = ImageIO.read(in);
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = img.getRGB(x, y);
            return px;
        }
    }

    static int[] tint(int[] t, int rgb) {
        double r = (rgb >> 16 & 0xFF) / 255.0, g = (rgb >> 8 & 0xFF) / 255.0, b = (rgb & 0xFF) / 255.0;
        int[] o = new int[t.length];
        for (int i = 0; i < t.length; i++) {
            int c = t[i];
            o[i] = (c & 0xFF000000) | (clamp((c >> 16 & 0xFF) * r) << 16) | (clamp((c >> 8 & 0xFF) * g) << 8) | clamp((c & 0xFF) * b);
        }
        return o;
    }

    static int clamp(double v) { return (int) Math.max(0, Math.min(255, Math.round(v))); }

    /** Warm-white colour the light shafts are stored in; alpha says how much of it to lay over the base. */
    static final int RAY_R = 255, RAY_G = 236, RAY_B = 196;

    /**
     * The sun and its brightest halo, for the launcher to lay over its darkening washes so the sun stays the brightest
     * thing on screen: the base's own colour, alpha rising from luminance 200 to 248 and fading out 90-150 px from
     * the sun's centre (sx, sy), so drifting clouds never end up in it. Returns {image, x, y} (cropped).
     */
    static Object[] glowLayer(BufferedImage base, double sx, double sy) {
        int w = base.getWidth(), h = base.getHeight(), x0 = w, y0 = h, x1 = -1, y1 = -1;
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = base.getRGB(x, y);
                double lum = 0.3 * (c >> 16 & 255) + 0.59 * (c >> 8 & 255) + 0.11 * (c & 255);
                double k = Math.max(0, Math.min(1, (lum - 200) / 48.0));
                double r = Math.max(0, Math.min(1, (150 - Math.hypot(x - sx, y - sy)) / 60.0));
                int al = clamp(k * k * (3 - 2 * k) * r * r * (3 - 2 * r) * 255);
                if (al < 2) continue;
                px[y * w + x] = al << 24 | (c & 0xFFFFFF);
                x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y);
            }
        if (x1 < 0) return null;
        BufferedImage out = new BufferedImage(x1 - x0 + 1, y1 - y0 + 1, BufferedImage.TYPE_INT_ARGB);
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) out.setRGB(x - x0, y - y0, px[y * w + x]);
        return new Object[]{out, x0, y0};
    }

    /**
     * The light shafts as an overlay: drawn SRC_OVER on {@code base} it gives {@code withRays}. One colour for every
     * pixel (an earlier per-pixel colour turned cyan next to the sun, where red was already at 255), so alpha per pixel
     * is what it takes to reach the brighter image, measured on the channel that leaves the most room.
     */
    static BufferedImage raysLayer(BufferedImage base, BufferedImage withRays) {
        int w = base.getWidth(), h = base.getHeight();
        int[] c = {RAY_R, RAY_G, RAY_B};
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int a = base.getRGB(x, y), b = withRays.getRGB(x, y);
                double alpha = 0, room = 0;
                for (int i = 0; i < 3; i++) {
                    int sh = 16 - 8 * i, ai = a >> sh & 255, bi = b >> sh & 255;
                    double r = c[i] - ai;                    // headroom towards the shaft colour
                    if (r > room) { room = r; alpha = Math.max(0, bi - ai) / r; }
                }
                int al = clamp(Math.min(1, alpha) * 255);
                if (al >= 2) out.setRGB(x, y, al << 24 | RAY_R << 16 | RAY_G << 8 | RAY_B);
            }
        return out;
    }

    void loadTextures(File jar) throws Exception {
        try (ZipFile zip = new ZipFile(jar)) {
            int grass = 0x8DB360, foliage = 0x6FA03A, spruceC = 0x5E8F5A;
            grassTop = tint(read(zip, "blocks/grass_top", 16, 16), grass);
            grassSide = read(zip, "blocks/grass_side", 16, 16);
            grassOverlay = tint(read(zip, "blocks/grass_side_overlay", 16, 16), grass);
            dirt = read(zip, "blocks/dirt", 16, 16);
            stone = read(zip, "blocks/stone", 16, 16);
            rock = read(zip, "blocks/stone_andesite", 16, 16);
            snow = read(zip, "blocks/snow", 16, 16);
            snowSide = read(zip, "blocks/grass_side_snowed", 16, 16);
            log = read(zip, "blocks/log_oak", 16, 16);
            logTop = read(zip, "blocks/log_oak_top", 16, 16);
            leaves = tint(read(zip, "blocks/leaves_oak", 16, 16), foliage);
            slog = read(zip, "blocks/log_spruce", 16, 16);
            slogTop = read(zip, "blocks/log_spruce_top", 16, 16);
            sleaves = tint(read(zip, "blocks/leaves_spruce", 16, 16), spruceC);
            gravel = read(zip, "blocks/gravel", 16, 16);
            sand = read(zip, "blocks/sand", 16, 16);
            water = read(zip, "blocks/water_still", 16, 16);
            steveTex = read(zip, "entity/steve", 64, 64);
            sheepTex = read(zip, "entity/sheep/sheep", 64, 32);
            furTex = read(zip, "entity/sheep/sheep_fur", 64, 32);
        }
    }

    // ------------------------------------------------------------------ entities (box models, Minecraft UV layout)

    /** One box of a model. Local frame: +X = the model's right, +Y up, +Z = facing direction; units = texels. */
    static final class Part {
        int[] tex; int texW;
        int u, v, w, h, d;
        double x0, y0, z0, inf, ext;                 // ext: extra height on top (texture stretches with it)
        double[] R = rotY(0), pivot = {0, 0, 0};
    }

    static final class Entity {
        double x, y, z, yaw, scale;
        double[] M = rotY(0);                          // whole-body tilt about the feet (entity frame)
        final List<Part> parts = new ArrayList<>();
        Part add(int[] tex, int texW, int u, int v, double x0, double y0, double z0, int w, int h, int d, double inf) {
            Part p = new Part();
            p.tex = tex; p.texW = texW; p.u = u; p.v = v; p.w = w; p.h = h; p.d = d;
            p.x0 = x0; p.y0 = y0; p.z0 = z0; p.inf = inf;
            parts.add(p);
            return p;
        }
        Part add(int[] tex, int texW, int u, int v, double x0, double y0, double z0, int w, int h, int d, double inf, double[] pivot, double[] R) {
            Part p = add(tex, texW, u, v, x0, y0, z0, w, h, d, inf);
            p.pivot = pivot; p.R = R;
            return p;
        }
    }

    static double[] rotX(double a) { double c = Math.cos(a), s = Math.sin(a); return new double[]{1, 0, 0, 0, c, -s, 0, s, c}; }
    static double[] rotY(double a) { double c = Math.cos(a), s = Math.sin(a); return new double[]{c, 0, s, 0, 1, 0, -s, 0, c}; }
    static double[] rotZ(double a) { double c = Math.cos(a), s = Math.sin(a); return new double[]{c, -s, 0, s, c, 0, 0, 0, 1}; }
    static double[] mul(double[] a, double[] b) {
        double[] o = new double[9];
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++) o[r * 3 + c] = a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c];
        return o;
    }

    void buildEntities() {
        // Steve, looking out towards the sun with his head turned a little left and up
        Entity s = new Entity();
        s.x = CX + 4.15; s.z = 28.3; s.y = height[28 * SX + CX + 4] + 1; s.yaw = -0.12; s.scale = 0.9375;
        int[] t = steveTex;
        double[] head = mul(rotY(-0.42), rotX(-0.12));
        sHead[0] = s.add(t, 64, 0, 0, -4, 0, -4, 8, 8, 8, 0, new double[]{0, 24, 0}, head);
        sHead[1] = s.add(t, 64, 32, 0, -4, 0, -4, 8, 8, 8, 0.5, new double[]{0, 24, 0}, head);
        sBody[0] = s.add(t, 64, 16, 16, -4, 12, -2, 8, 12, 4, 0);
        sBody[1] = s.add(t, 64, 16, 32, -4, 12, -2, 8, 12, 4, 0.25);
        double[] rArm = mul(rotZ(0.06), rotX(0.05)), lArm = mul(rotZ(-0.1), rotX(-0.12));
        sRArm[0] = s.add(t, 64, 40, 16, -2, -10, -2, 4, 12, 4, 0, new double[]{6, 22, 0}, rArm);
        sRArm[1] = s.add(t, 64, 40, 32, -2, -10, -2, 4, 12, 4, 0.25, new double[]{6, 22, 0}, rArm);
        sLArm[0] = s.add(t, 64, 32, 48, -2, -10, -2, 4, 12, 4, 0, new double[]{-6, 22, 0}, lArm);
        sLArm[1] = s.add(t, 64, 48, 48, -2, -10, -2, 4, 12, 4, 0.25, new double[]{-6, 22, 0}, lArm);
        s.add(t, 64, 0, 16, 0, 0, -2, 4, 12, 4, 0);
        s.add(t, 64, 0, 32, 0, 0, -2, 4, 12, 4, 0.25);
        s.add(t, 64, 16, 48, -4, 0, -2, 4, 12, 4, 0);
        s.add(t, 64, 0, 48, -4, 0, -2, 4, 12, 4, 0.25);
        entities.add(s);
        steve = s;

        // the sheep beside him on his left, facing the sunset too
        Entity sh = new Entity();
        sh.x = CX + 2.95; sh.z = 28.2; sh.y = height[28 * SX + CX + 2] + 1; sh.yaw = -0.12; sh.scale = 1;
        double[] sheepHead = mul(rotY(-0.38), rotX(-0.1));
        shHead[0] = sh.add(sheepTex, 64, 0, 0, -3, -2, -2, 6, 6, 8, 0, new double[]{0, 18, 6}, sheepHead);
        shHead[1] = sh.add(furTex, 64, 0, 0, -3, -2, -2, 6, 6, 6, 0.6, new double[]{0, 18, 6}, sheepHead);
        // body: the 8x16x6 box lies along the sheep (its 16 runs front to back), as in the game
        double[] body = {1, 0, 0, 0, 0, 1, 0, -1, 0};
        shBody = sh.add(furTex, 64, 28, 8, -4, -8, -3, 8, 16, 6, 1.75, new double[]{0, 15, 0}, body);
        double[][] legs = {{3, 5}, {-3, 5}, {3, -7}, {-3, -7}};
        for (double[] l : legs) {
            double[] piv = {l[0], 12, l[1]};
            sh.add(sheepTex, 64, 0, 16, -2, -12, -2, 4, 12, 4, 0, piv, rotY(0));
            sh.add(furTex, 64, 0, 16, -2, -6, -2, 4, 6, 4, 0.5, piv, rotY(0));
        }
        entities.add(sh);
        sheep = sh;
    }

    // ------------------------------------------------------------------ animation

    /** Seconds; -Dloop=24 makes a short loop. The lean-and-shake happens once per loop, at EVENT (a multiple of IDLE). */
    static final double LOOP = Double.parseDouble(System.getProperty("loop", "60")),
            EVENT = Double.parseDouble(System.getProperty("event", LOOP >= 36 ? "24" : "12"));

    /** The period nearest p that divides the loop, so every motion repeats exactly (unchanged for the 60 s loop). */
    static double per(double p) { return LOOP / Math.max(1, Math.round(LOOP / p)); }
    final Part[] sBody = new Part[2], sHead = new Part[2], sRArm = new Part[2], sLArm = new Part[2], shHead = new Part[2];
    Part shBody;
    Entity steve, sheep;
    static final double[] BODY = {1, 0, 0, 0, 0, 1, 0, -1, 0};
    volatile double time = 0, glowMul = 1;
    boolean freezeSky;                                   // layers: model frames keep the sky of t = 0
    // idle motions (breath 4 s, arm sway 6 s, sheep 6 s) repeat every IDLE seconds; EVENT is a multiple of it

    /** Smooth keyframes: keys(u, t0, v0, t1, v1, ...), smoothstep between neighbours, held outside. */
    static double keys(double u, double... kv) {
        if (u <= kv[0]) return kv[1];
        for (int i = 0; i + 2 < kv.length; i += 2)
            if (u <= kv[i + 2]) {
                double f = (u - kv[i]) / (kv[i + 2] - kv[i]);
                f = f * f * (3 - 2 * f);
                return kv[i + 1] + (kv[i + 3] - kv[i + 1]) * f;
            }
        return kv[kv.length - 1];
    }

    /** Poses both models at time t (seconds into the loop). Every motion repeats exactly every LOOP seconds. */
    void pose(double t) {
        double tau = Math.PI * 2;
        if (!freezeSky) {
            time = t;
            glowMul = 1 + 0.3 * Math.sin(tau * t / per(10));
        }
        double breath = 0.5 - 0.5 * Math.cos(tau * t / 3);     // 0..1, a deep breath every 3 s
        double sway = Math.sin(tau * t / 6);
        double u = t - EVENT;

        // Steve leans on the sheep, rests, gets shaken off, stares at it, turns back to the sunset
        double lean = keys(u, 0.0, 0, 1.2, 0.17, 3.1, 0.17, 3.3, -0.07, 3.7, 0.03, 4.1, 0);
        double armZ = keys(u, 0.1, 0, 1.2, -1.02, 3.1, -1.02, 3.3, -1.65, 3.75, 0.06, 4.1, 0);
        double armX = keys(u, 0.1, 0, 1.2, -0.18, 3.1, -0.18, 3.4, 0.1, 4.1, 0);
        double headYaw = keys(u, 4.3, 0, 4.75, -0.9, 6.0, -0.9, 6.7, 0);
        double headPitch = keys(u, 4.3, 0, 4.75, 0.3, 6.0, 0.3, 6.7, 0) + keys(u, 0.6, 0, 1.4, -0.05, 2.8, -0.05, 3.1, 0);
        steve.M = rotZ(lean);
        double[] head = mul(rotY(-0.42 + headYaw), rotX(-0.12 + headPitch - 0.07 * breath));
        for (Part p : sHead) { p.R = head; p.pivot = new double[]{0, 24 + 1.1 * breath, 0}; }
        for (Part p : sBody) p.ext = 1.1 * breath;
        double[] rArm = mul(rotZ(0.06 + 0.09 * breath), rotX(0.05 + 0.08 * sway));
        double[] lArm = mul(rotZ(-0.1 - 0.09 * breath + armZ), rotX(-0.12 - 0.08 * sway + armX));
        for (Part p : sRArm) { p.R = rArm; p.pivot = new double[]{6, 22 + 1.1 * breath, 0}; }
        for (Part p : sLArm) { p.R = lArm; p.pivot = new double[]{-6, 22 + 1.1 * breath, 0}; }

        // the sheep shakes him off like a wet dog
        double shake = keys(u, 2.95, 0, 3.1, 1, 3.8, 1, 4.15, 0);
        double roll = 0.2 * shake * Math.sin(tau * 6.5 * (u - 2.95));
        double sag = keys(u, 1.0, 0, 1.3, 0.04, 3.0, 0.04, 3.1, 0);  // it braces under his weight
        double sheepBreath = 0.5 - 0.5 * Math.cos(tau * (t + 1.1) / 3);
        shBody.R = mul(rotZ(roll), BODY);
        shBody.pivot = new double[]{0, 15 + 0.6 * sheepBreath, 0};
        for (Part p : shHead) p.pivot = new double[]{0, 18 + 0.5 * sheepBreath, 6};
        double[] sheepHead = mul(rotZ(roll * 0.7), mul(rotY(-0.38 + 0.35 * shake * Math.sin(tau * 6.5 * (u - 2.95) + 1.2)),
                rotX(-0.1 + 0.09 * Math.sin(tau * t / 6) + sag * 3)));
        for (Part p : shHead) p.R = sheepHead;
        sheep.M = rotZ(-sag);
    }

    static final class EHit {
        double t; double[] n; int argb;
    }

    /** Nearest model surface along the ray before tmax (alpha tested, so transparent overlay texels let it through). */
    EHit traceEntities(double ox, double oy, double oz, double[] d, double tmax) {
        EHit best = null;
        for (Entity e : entities) {
            // bounding sphere
            double cx = e.x - ox, cy = e.y + 1 - oy, cz = e.z - oz;
            double b = cx * d[0] + cy * d[1] + cz * d[2], c = cx * cx + cy * cy + cz * cz - 2.6;
            if (c > 0 && (b < 0 || b * b < c)) continue;
            double k = 16 / e.scale, cs = Math.cos(e.yaw), sn = Math.sin(e.yaw);
            double wx = ox - e.x, wy = oy - e.y, wz = oz - e.z;
            double[] lo = {(wx * cs - wz * sn) * k, wy * k, (wx * sn + wz * cs) * k};
            double[] ld = {(d[0] * cs - d[2] * sn) * k, d[1] * k, (d[0] * sn + d[2] * cs) * k};
            double[] M = e.M;
            lo = new double[]{M[0] * lo[0] + M[3] * lo[1] + M[6] * lo[2], M[1] * lo[0] + M[4] * lo[1] + M[7] * lo[2], M[2] * lo[0] + M[5] * lo[1] + M[8] * lo[2]};
            ld = new double[]{M[0] * ld[0] + M[3] * ld[1] + M[6] * ld[2], M[1] * ld[0] + M[4] * ld[1] + M[7] * ld[2], M[2] * ld[0] + M[5] * ld[1] + M[8] * ld[2]};
            for (Part p : e.parts) {
                double[] R = p.R;
                double qx = lo[0] - p.pivot[0], qy = lo[1] - p.pivot[1], qz = lo[2] - p.pivot[2];
                double[] po = {R[0] * qx + R[3] * qy + R[6] * qz, R[1] * qx + R[4] * qy + R[7] * qz, R[2] * qx + R[5] * qy + R[8] * qz};
                double[] pd = {R[0] * ld[0] + R[3] * ld[1] + R[6] * ld[2], R[1] * ld[0] + R[4] * ld[1] + R[7] * ld[2], R[2] * ld[0] + R[5] * ld[1] + R[8] * ld[2]};
                double[] mn = {p.x0 - p.inf, p.y0 - p.inf, p.z0 - p.inf}, mx = {p.x0 + p.w + p.inf, p.y0 + p.h + p.inf + p.ext, p.z0 + p.d + p.inf};
                double tn = -1e30, tf = 1e30;
                int axis = -1;
                boolean miss = false;
                for (int a = 0; a < 3; a++) {
                    if (Math.abs(pd[a]) < 1e-12) {
                        if (po[a] < mn[a] || po[a] > mx[a]) { miss = true; break; }
                        continue;
                    }
                    double t1 = (mn[a] - po[a]) / pd[a], t2 = (mx[a] - po[a]) / pd[a];
                    if (t1 > t2) { double x = t1; t1 = t2; t2 = x; }
                    if (t1 > tn) { tn = t1; axis = a; }
                    tf = Math.min(tf, t2);
                }
                if (miss || tn > tf || tn < 1e-6 || axis < 0) continue;
                if (tn >= tmax || (best != null && tn >= best.t)) continue;
                double hx = po[0] + pd[0] * tn, hy = po[1] + pd[1] * tn, hz = po[2] + pd[2] * tn;
                boolean pos = pd[axis] < 0;                  // entered through the max side
                double Lx = mx[0] - mn[0], Ly = mx[1] - mn[1], Lz = mx[2] - mn[2];
                double s, tt;
                int ru, rv, rw, rh;
                if (axis == 2) {
                    tt = (mx[1] - hy) / Ly;
                    if (pos) { s = (mx[0] - hx) / Lx; ru = p.u + p.d; }
                    else { s = (hx - mn[0]) / Lx; ru = p.u + 2 * p.d + p.w; }
                    rv = p.v + p.d; rw = p.w; rh = p.h;
                } else if (axis == 0) {
                    tt = (mx[1] - hy) / Ly;
                    if (pos) { s = (hz - mn[2]) / Lz; ru = p.u; }
                    else { s = (mx[2] - hz) / Lz; ru = p.u + p.d + p.w; }
                    rv = p.v + p.d; rw = p.d; rh = p.h;
                } else {
                    s = (mx[0] - hx) / Lx;
                    if (pos) { tt = (hz - mn[2]) / Lz; ru = p.u + p.d; }
                    else { tt = (mx[2] - hz) / Lz; ru = p.u + p.d + p.w; }
                    rv = p.v; rw = p.w; rh = p.d;
                }
                int tx = ru + Math.min(rw - 1, Math.max(0, (int) (s * rw)));
                int ty = rv + Math.min(rh - 1, Math.max(0, (int) (tt * rh)));
                int argb = p.tex[ty * p.texW + tx];
                if ((argb >>> 24) < 128) continue;
                double[] n = {0, 0, 0};
                n[axis] = pos ? 1 : -1;
                // part -> entity -> world
                double ex = R[0] * n[0] + R[1] * n[1] + R[2] * n[2], ey = R[3] * n[0] + R[4] * n[1] + R[5] * n[2], ez = R[6] * n[0] + R[7] * n[1] + R[8] * n[2];
                EHit h = new EHit();
                h.t = tn;
                double mx2 = M[0] * ex + M[1] * ey + M[2] * ez, my2 = M[3] * ex + M[4] * ey + M[5] * ez, mz2 = M[6] * ex + M[7] * ey + M[8] * ez;
                h.n = new double[]{mx2 * cs + mz2 * sn, my2, -mx2 * sn + mz2 * cs};
                h.argb = argb;
                best = h;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ tracing

    static final class Hit {
        double t; int x, y, z, axis, sign; byte block; double hx, hy, hz;
    }

    Hit trace(double ox, double oy, double oz, double dx, double dy, double dz, double maxT) {
        int x = (int) Math.floor(ox), y = (int) Math.floor(oy), z = (int) Math.floor(oz);
        int stepX = dx > 0 ? 1 : -1, stepY = dy > 0 ? 1 : -1, stepZ = dz > 0 ? 1 : -1;
        double tdx = Math.abs(1 / dx), tdy = Math.abs(1 / dy), tdz = Math.abs(1 / dz);
        double tmx = dx > 0 ? (x + 1 - ox) * tdx : (ox - x) * tdx;
        double tmy = dy > 0 ? (y + 1 - oy) * tdy : (oy - y) * tdy;
        double tmz = dz > 0 ? (z + 1 - oz) * tdz : (oz - z) * tdz;
        double t = 0;
        int axis = -1;
        for (int i = 0; i < 3000; i++) {
            if (axis >= 0) {
                byte b = get(x, y, z);
                if (b != AIR) {
                    double hx = ox + dx * t, hy = oy + dy * t, hz = oz + dz * t;
                    if ((b != LEAVES && b != SLEAVES) || opaqueLeaf(b, x, y, z, axis, hx, hy, hz)) {
                        Hit h = new Hit();
                        h.t = t; h.x = x; h.y = y; h.z = z; h.axis = axis; h.block = b; h.hx = hx; h.hy = hy; h.hz = hz;
                        h.sign = axis == 0 ? -stepX : axis == 1 ? -stepY : -stepZ;
                        return h;
                    }
                }
            }
            if (tmx < tmy && tmx < tmz) { t = tmx; tmx += tdx; x += stepX; axis = 0; }
            else if (tmy < tmz) { t = tmy; tmy += tdy; y += stepY; axis = 1; }
            else { t = tmz; tmz += tdz; z += stepZ; axis = 2; }
            if (t > maxT) return null;
            if (y >= SY && dy >= 0) return null;
            if ((x < -1 && dx < 0) || (x > SX && dx > 0) || (z < -1 && dz < 0) || (z > SZ && dz > 0)) return null;
        }
        return null;
    }

    boolean opaqueLeaf(byte b, int x, int y, int z, int axis, double hx, double hy, double hz) {
        int[] uv = uv(axis, hx - x, hy - y, hz - z);
        int[] t = b == LEAVES ? leaves : sleaves;
        return (t[uv[1] * 16 + uv[0]] >>> 24) > 100;
    }

    static int[] uv(int axis, double fx, double fy, double fz) {
        double u, v;
        if (axis == 0) { u = fz; v = 1 - fy; }
        else if (axis == 1) { u = fx; v = fz; }
        else { u = fx; v = 1 - fy; }
        return new int[]{Math.min(15, Math.max(0, (int) (u * 16))), Math.min(15, Math.max(0, (int) (v * 16)))};
    }

    // ------------------------------------------------------------------ shading

    double[] albedo(Hit h) {
        int[] uv = uv(h.axis, h.hx - h.x, h.hy - h.y, h.hz - h.z);
        int i = uv[1] * 16 + uv[0];
        int c;
        boolean top = h.axis == 1 && h.sign > 0, bottom = h.axis == 1 && h.sign < 0;
        switch (h.block) {
            case GRASS:
                if (top) {
                    c = grassTop[i];
                    // a scatter of dandelions and poppies on the clifftop
                    if (h.y >= HT - 2 && h.z < 60) {
                        double r = hash(h.x * 16 + uv[0], h.z * 16 + uv[1], 5);
                        double patch = hash(h.x, h.z, 6);
                        if (patch < 0.18 && r < 0.05) c = patch < 0.09 ? 0xFFF5D53A : 0xFFD8312A;
                    }
                } else if (bottom) c = dirt[i];
                else c = (grassOverlay[i] >>> 24) > 10 ? grassOverlay[i] : grassSide[i];
                break;
            case SNOW: c = top ? snow[i] : (bottom ? stone[i] : snowSide[i]); break;
            case DIRT: c = dirt[i]; break;
            case STONE: c = stone[i]; break;
            case ROCK: c = rock[i]; break;
            case LOG: c = h.axis == 1 ? logTop[i] : log[i]; break;
            case LEAVES: c = leaves[i]; break;
            case SLOG: c = h.axis == 1 ? slogTop[i] : slog[i]; break;
            case SLEAVES: c = sleaves[i]; break;
            case SAND: c = sand[i]; break;
            case GRAVEL: c = gravel[i]; break;
            default: c = 0xFFFF00FF;
        }
        return lin(c);
    }

    static double[] lin(int c) { return new double[]{srgb(c >> 16 & 0xFF), srgb(c >> 8 & 0xFF), srgb(c & 0xFF)}; }
    static double srgb(int v) { return Math.pow(v / 255.0, 2.2); }
    static double[] rgb(int c) { return lin(c); }

    double ao(Hit h) {
        int nx = h.axis == 0 ? h.sign : 0, ny = h.axis == 1 ? h.sign : 0, nz = h.axis == 2 ? h.sign : 0;
        int ax = h.x + nx, ay = h.y + ny, az = h.z + nz;
        int[] t1 = h.axis == 0 ? new int[]{0, 1, 0} : new int[]{1, 0, 0};
        int[] t2 = h.axis == 2 ? new int[]{0, 1, 0} : new int[]{0, 0, 1};
        double u = h.axis == 0 ? h.hy - h.y : h.hx - h.x;
        double v = h.axis == 2 ? h.hy - h.y : h.hz - h.z;
        double[] corner = new double[4];
        int k = 0;
        for (int sv = -1; sv <= 1; sv += 2)
            for (int su = -1; su <= 1; su += 2) {
                int s1 = solid(ax + t1[0] * su, ay + t1[1] * su, az + t1[2] * su);
                int s2 = solid(ax + t2[0] * sv, ay + t2[1] * sv, az + t2[2] * sv);
                int cc = solid(ax + t1[0] * su + t2[0] * sv, ay + t1[1] * su + t2[1] * sv, az + t1[2] * su + t2[2] * sv);
                int occ = (s1 == 1 && s2 == 1) ? 3 : s1 + s2 + cc;
                corner[k++] = 1 - occ * 0.2;
            }
        double top = corner[0] + (corner[1] - corner[0]) * u, bottom = corner[2] + (corner[3] - corner[2]) * u;
        return top + (bottom - top) * v;
    }

    int solid(int x, int y, int z) { return get(x, y, z) != AIR ? 1 : 0; }

    static final int SKY_TOP = 0x1F2560, SKY_MID = 0xA0558A, HOR_FAR = 0xE0707A, HOR_SUN = 0xFFA650, SUN_TINT = 0xFFB46A;

    boolean shadowed(double ox, double oy, double oz) {
        if (trace(ox, oy, oz, light[0], light[1], light[2], 150) != null) return true;
        return traceEntities(ox, oy, oz, light, 40) != null;
    }

    double[] lightUp(double[] a, double[] n, double occl, double ox, double oy, double oz, double faceShade, boolean leaf) {
        double ndl = Math.max(0, dot(n, light));
        if (leaf) ndl = Math.max(ndl, 0.18);
        double shadow = ndl > 0 && shadowed(ox, oy, oz) ? 0 : 1;
        double[] skyC = rgb(0x8A7CB4), sunC = rgb(SUN_TINT), bounce = rgb(0xD08068);
        double amb = 0.36 * faceShade * occl;
        double sunAmt = 2.9 * ndl * shadow * (0.6 + 0.4 * occl);
        // warm light from the glowing horizon on faces that look towards it
        double toward = Math.max(0, n[0] * sun[0] + n[2] * sun[2]) * 0.22 * occl;
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) c[i] = a[i] * (amb * skyC[i] + sunAmt * sunC[i] + toward * bounce[i] + 0.05 * bounce[i] * occl);
        return c;
    }

    double[] shade(Hit h, double[] dir) {
        double[] a = albedo(h);
        double[] n = {h.axis == 0 ? h.sign : 0, h.axis == 1 ? h.sign : 0, h.axis == 2 ? h.sign : 0};
        double faceShade = h.axis == 1 ? (h.sign > 0 ? 1.0 : 0.5) : (h.axis == 0 ? 0.8 : 0.72);
        double[] c = lightUp(a, n, ao(h), h.hx + n[0] * 0.002, h.hy + n[1] * 0.002, h.hz + n[2] * 0.002, faceShade,
                h.block == LEAVES || h.block == SLEAVES);
        return fog(c, h.t, h.hy, dir);
    }

    double[] shadeEntity(EHit e, double ox, double oy, double oz, double[] d) {
        double[] a = lin(e.argb);
        double px = ox + d[0] * e.t + e.n[0] * 0.003, py = oy + d[1] * e.t + e.n[1] * 0.003, pz = oz + d[2] * e.t + e.n[2] * 0.003;
        double faceShade = e.n[1] > 0.5 ? 1.0 : e.n[1] < -0.5 ? 0.5 : 0.8;
        double[] c = lightUp(a, e.n, 1, px, py, pz, faceShade, false);
        // thin rim of sunlight on edges turned towards the sun
        double rim = Math.pow(Math.max(0, dot(e.n, light)), 0.5) * 0.25;
        double[] sc = rgb(SUN_TINT);
        // soft warm fill from the camera side so the two of them don't sink into the dusk
        double fill = Math.max(0, -dot(e.n, d)) * 0.2;
        double[] fc = rgb(0xE8A890);
        for (int i = 0; i < 3; i++) c[i] += a[i] * (rim * sc[i] + fill * fc[i]);
        return fog(c, e.t, py, d);
    }

    double[] fog(double[] c, double dist, double y, double[] dir) {
        double dens = 0.00095 * (1 + 1.3 * Math.exp(-Math.max(0, y - WATER) / 22.0));
        double f = 1 - Math.exp(-dist * dens);
        f = Math.min(0.9, f);
        double[] fc = haze(dir);
        for (int i = 0; i < 3; i++) c[i] = c[i] * (1 - f) + fc[i] * f;
        return c;
    }

    double[] haze(double[] dir) {
        double[] far = rgb(0x8A5E8E), near = rgb(0xF09A6A);
        double s = Math.max(0, dot(norm(new double[]{dir[0], 0, dir[2]}), norm(new double[]{sun[0], 0, sun[2]})));
        double k = Math.pow(s, 6);
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) c[i] = far[i] + (near[i] - far[i]) * k;
        double g = Math.pow(Math.max(0, dot(dir, sun)), 40) * 0.8;
        double[] sc = rgb(SUN_TINT);
        for (int i = 0; i < 3; i++) c[i] += sc[i] * g;
        return c;
    }

    double[] sky(double[] d, boolean withSun) {
        double el = Math.max(0, d[1]);
        double s = Math.max(0, dot(d, sun));
        double sh = Math.max(0, dot(norm(new double[]{d[0], 0, d[2]}), norm(new double[]{sun[0], 0, sun[2]})));
        double[] hor = mix(rgb(HOR_FAR), rgb(HOR_SUN), Math.pow(sh, 3));
        double[] mid = rgb(SKY_MID), top = rgb(SKY_TOP);
        double t = Math.pow(el, 0.55);
        double[] c = t < 0.35 ? mix(hor, mid, t / 0.35) : mix(mid, top, Math.min(1, (t - 0.35) / 0.5));
        double[] sc = rgb(SUN_TINT);
        double glow = (Math.pow(s, 10) * 0.4 + Math.pow(s, 90) * 0.8 + Math.pow(s, 900) * 1.4) * glowMul;
        for (int i = 0; i < 3; i++) c[i] += sc[i] * glow;
        // blocky clouds on a plane above everything, lit pink and gold from below
        if (d[1] > 0.012) {
            double ct = (330 - camY) / d[1];
            double cx = camX + d[0] * ct - time * (CLOUD_LAPS * CLOUD_PERIOD * 7 * 12 / LOOP), cz = camZ + d[2] * ct;
            int gx = (int) Math.floor(cx / 12), gz = (int) Math.floor(cz / 12);
            double n = cloudNoise(gx / 7.0, gz / 4.0);
            double band = smooth(0.52, 0.6, n) * (0.6 + 0.4 * smooth(0, 0.25, d[1]));
            if (band > 0) {
                double a = Math.min(0.92, band) * Math.exp(-ct / 5200.0);
                double lit = Math.pow(s, 4);
                double[] under = mix(rgb(0x6C4A86), rgb(0xFF9466), Math.min(1, lit * 1.3 + 0.12));
                double edgeGlow = Math.pow(s, 30) * 1.4;
                for (int i = 0; i < 3; i++) c[i] = c[i] * (1 - a) + (under[i] + sc[i] * edgeGlow) * a;
            }
        }
        // the square sun
        if (withSun) {
            double ds = dot(d, sun);
            if (ds > 0) {
                double a = dot(d, sunR) / ds, b = dot(d, sunU) / ds;
                double m = Math.max(Math.abs(a), Math.abs(b));
                if (m < SUN_R) {
                    double[] core = rgb(0xFFF3C8);
                    double k = m < SUN_R * 0.72 ? 5.5 : 4;
                    for (int i = 0; i < 3; i++) c[i] = core[i] * k;
                }
            }
        }
        return c;
    }

    static final int CLOUD_PERIOD = 6, CLOUD_LAPS = (int) Math.max(1, Math.round(LOOP / 30));  // noise units along x (42 cloud cells, 504 blocks); laps per loop

    double periodicValue(double x, double z, int salt, int period) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        double fx = x - x0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        int xa = Math.floorMod(x0, period), xb = Math.floorMod(x0 + 1, period);
        double a = hash(xa, z0, salt), b = hash(xb, z0, salt), c = hash(xa, z0 + 1, salt), d = hash(xb, z0 + 1, salt);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fz;
    }

    double cloudNoise(double x, double z) {
        double sum = 0, amp = 1, norm = 0;
        for (int i = 0; i < 3; i++) {
            int f = 1 << i;
            sum += periodicValue(x * f, z * f, 300 + i * 31, CLOUD_PERIOD * f) * amp;
            norm += amp;
            amp *= 0.5;
        }
        return sum / norm;
    }

    static double[] mix(double[] a, double[] b, double t) {
        return new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    double[] radiance(double ox, double oy, double oz, double[] d) {
        double tw = d[1] < 0 ? (SURF - oy) / d[1] : Double.MAX_VALUE;
        double lim = Math.min(2400, tw);
        Hit h = trace(ox, oy, oz, d[0], d[1], d[2], lim);
        EHit e = traceEntities(ox, oy, oz, d, h != null ? h.t : lim);
        if (e != null) return shadeEntity(e, ox, oy, oz, d);
        if (h != null) return shade(h, d);
        if (tw < 2400) {
            double wx = ox + d[0] * tw, wz = oz + d[2] * tw;
            int ix = (int) Math.floor(wx), iz = (int) Math.floor(wz);
            if (ix >= 0 && iz >= 0 && ix < SX && iz < SZ && height[iz * SX + ix] <= WATER) return water(wx, SURF, wz, d, tw);
        }
        return sky(d, true);
    }

    double[] water(double wx, double wy, double wz, double[] d, double dist) {
        double rx = (value(wx * 0.8, wz * 0.8, 900) - 0.5) * 0.05, rz = (value(wx * 0.8 + 40, wz * 0.8, 901) - 0.5) * 0.05;
        double[] n = norm(new double[]{rx, 1, rz});
        double cos = -dot(d, n);
        double fres = 0.04 + 0.96 * Math.pow(1 - Math.max(0, cos), 5);
        double[] r = {d[0] + 2 * cos * n[0], d[1] + 2 * cos * n[1], d[2] + 2 * cos * n[2]};
        Hit rh = trace(wx, wy + 0.01, wz, r[0], r[1], r[2], 900);
        double[] refl = rh != null ? shade(rh, r) : sky(r, true);
        double[] under = rgb(0x22325A);
        int ix = (int) Math.floor(wx * 16) & 15, iz = (int) Math.floor(wz * 16) & 15;
        double texv = ((water[iz * 16 + ix] >> 8 & 0xFF) / 255.0) * 0.15 + 0.9;
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) c[i] = (under[i] * 0.2 * (1 - fres) + refl[i] * Math.min(1, fres + 0.55)) * texv;
        return fog(c, dist, wy, d);
    }

    // ------------------------------------------------------------------ camera, sun placement, render

    static final double YAW = Math.toRadians(-4), PITCH = Math.toRadians(-6), HFOV = Math.toRadians(62);

    void setupCamera() {
        camX = CX + 2.0; camZ = 20.3;
        camY = height[20 * SX + CX] + 1 + 2.3;
        fwd = norm(new double[]{Math.sin(YAW) * Math.cos(PITCH), Math.sin(PITCH), Math.cos(YAW) * Math.cos(PITCH)});
        right = norm(cross(new double[]{0, 1, 0}, fwd));
        up = cross(fwd, right);
    }

    /** Lowest elevation (radians) at which a ray from the camera clears the terrain at this azimuth. */
    double skyline(double az) {
        for (double el = Math.toRadians(-2); el < Math.toRadians(30); el += Math.toRadians(0.04)) {
            double[] d = {Math.sin(az) * Math.cos(el), Math.sin(el), Math.cos(az) * Math.cos(el)};
            if (trace(camX, camY, camZ, d[0], d[1], d[2], 2400) == null) return el;
        }
        return Math.toRadians(30);
    }

    void placeSun() {
        // set the sun into the deepest notch of the ridge left of centre, partly hidden behind it
        double bestAz = 0, bestEl = 1e9;
        for (double az = Math.toRadians(-24); az <= Math.toRadians(-9); az += Math.toRadians(0.2)) {
            double el = skyline(az);
            // the notch has to be wide enough for the sun: use the highest point across the disc
            double w = 0;
            for (double o = -SUN_R * 0.8; o <= SUN_R * 0.8; o += SUN_R * 0.4) w = Math.max(w, skyline(az + o));
            if (w < bestEl) { bestEl = w; bestAz = az; }
        }
        double el = bestEl + SUN_R * 0.15;
        System.out.printf("sun: azimuth %.1f deg, elevation %.2f deg%n", Math.toDegrees(bestAz), Math.toDegrees(el));
        sun = norm(new double[]{Math.sin(bestAz) * Math.cos(el), Math.sin(el), Math.cos(bestAz) * Math.cos(el)});
        sunR = norm(cross(new double[]{0, 1, 0}, sun));
        sunU = cross(sun, sunR);
        // shading light: same direction, raised so the clifftop and the two of them catch the last gold
        double le = Math.toRadians(13);
        light = norm(new double[]{Math.sin(bestAz) * Math.cos(le), Math.sin(le), Math.cos(bestAz) * Math.cos(le)});
    }

    double[][] render(int w, int h, int ss) throws InterruptedException {
        fovScale = Math.tan(HFOV / 2);
        double[][] buf = new double[3][w * h];
        AtomicInteger next = new AtomicInteger();
        Thread[] threads = new Thread[THREADS];
        for (int ti = 0; ti < threads.length; ti++) {
            threads[ti] = new Thread(() -> {
                int row;
                while ((row = next.getAndIncrement()) < h) {
                    for (int x = 0; x < w; x++) {
                        double[] acc = new double[3];
                        for (int sy = 0; sy < ss; sy++)
                            for (int sx = 0; sx < ss; sx++) {
                                double px = (x + (sx + 0.5) / ss) / w * 2 - 1, py = 1 - (row + (sy + 0.5) / ss) / h * 2;
                                double u = px * fovScale, v = py * fovScale * h / w;
                                double[] d = norm(new double[]{fwd[0] + right[0] * u + up[0] * v, fwd[1] + right[1] * u + up[1] * v,
                                        fwd[2] + right[2] * u + up[2] * v});
                                double[] c = radiance(camX, camY, camZ, d);
                                for (int i = 0; i < 3; i++) acc[i] += Math.min(c[i], 16);
                            }
                        for (int i = 0; i < 3; i++) buf[i][row * w + x] = acc[i] / (ss * ss);
                    }
                    if (row % 100 == 0) System.out.print(".");
                }
            });
            threads[ti].start();
        }
        for (Thread t : threads) t.join();
        System.out.println();
        return buf;
    }

    // ------------------------------------------------------------------ animation renderer
    // The landscape never moves, so it is traced once. Per frame only the sky (drifting clouds, glow) and the
    // samples that can see the two models or their shadows are traced again.

    static final byte S_STATIC = 0, S_SKY = 1, S_DYN = 2;
    byte[] kind;
    float[] cache;

    interface Rows { void row(int y); }

    static void parallel(int h, Rows r) throws InterruptedException {
        AtomicInteger next = new AtomicInteger();
        Thread[] threads = new Thread[THREADS];
        for (int i = 0; i < threads.length; i++) {
            threads[i] = new Thread(() -> { int y; while ((y = next.getAndIncrement()) < h) r.row(y); });
            threads[i].start();
        }
        for (Thread t : threads) t.join();
    }

    double[] dirFor(int x, int row, int sx, int sy, int w, int h, int ss) {
        double px = (x + (sx + 0.5) / ss) / w * 2 - 1, py = 1 - (row + (sy + 0.5) / ss) / h * 2;
        double u = px * fovScale, v = py * fovScale * h / w;
        return norm(new double[]{fwd[0] + right[0] * u + up[0] * v, fwd[1] + right[1] * u + up[1] * v, fwd[2] + right[2] * u + up[2] * v});
    }

    /** Whether a ray passes through the space the two models can ever occupy (any pose), before maxT. */
    boolean nearModels(double ox, double oy, double oz, double[] d, double maxT) {
        double cx = (steve.x + sheep.x) / 2 - ox, cy = steve.y + 1.0 - oy, cz = (steve.z + sheep.z) / 2 - oz, r = 2.5;
        double b = cx * d[0] + cy * d[1] + cz * d[2], c = cx * cx + cy * cy + cz * cz - r * r;
        if (c < 0) return true;
        if (b < 0) return false;
        double disc = b * b - c;
        return disc >= 0 && b - Math.sqrt(disc) < maxT;
    }

    void prepare(int w, int h, int ss) throws InterruptedException {
        fovScale = Math.tan(HFOV / 2);
        int n = w * h * ss * ss;
        kind = new byte[n];
        cache = new float[n * 3];
        parallel(h, row -> {
            for (int x = 0; x < w; x++)
                for (int sy = 0; sy < ss; sy++)
                    for (int sx = 0; sx < ss; sx++) {
                        int i = ((row * w + x) * ss + sy) * ss + sx;
                        double[] d = dirFor(x, row, sx, sy, w, h, ss);
                        double tw = d[1] < 0 ? (SURF - camY) / d[1] : Double.MAX_VALUE, lim = Math.min(2400, tw);
                        Hit hit = trace(camX, camY, camZ, d[0], d[1], d[2], lim);
                        if (nearModels(camX, camY, camZ, d, hit != null ? hit.t : lim)) { kind[i] = S_DYN; continue; }
                        if (hit == null) { kind[i] = tw < 2400 ? S_DYN : S_SKY; continue; }   // water reflects the clouds
                        double[] nn = {hit.axis == 0 ? hit.sign : 0, hit.axis == 1 ? hit.sign : 0, hit.axis == 2 ? hit.sign : 0};
                        if (nearModels(hit.hx + nn[0] * 0.002, hit.hy + nn[1] * 0.002, hit.hz + nn[2] * 0.002, light, 60)) { kind[i] = S_DYN; continue; }
                        double[] c = shade(hit, d);
                        kind[i] = S_STATIC;
                        for (int k = 0; k < 3; k++) cache[i * 3 + k] = (float) Math.min(c[k], 16);
                    }
        });
        int dyn = 0, sky = 0;
        for (byte b : kind) { if (b == S_DYN) dyn++; else if (b == S_SKY) sky++; }
        System.out.printf("cached: %d%% static, %d%% sky, %d%% traced per frame%n", 100 * (n - dyn - sky) / n, 100 * sky / n, 100 * dyn / n);
    }

    double[][] frame(double t, int w, int h, int ss) throws InterruptedException {
        pose(t);
        double[][] buf = new double[3][w * h];
        parallel(h, row -> {
            for (int x = 0; x < w; x++) {
                double r = 0, g = 0, b = 0;
                for (int sy = 0; sy < ss; sy++)
                    for (int sx = 0; sx < ss; sx++) {
                        int i = ((row * w + x) * ss + sy) * ss + sx;
                        if (kind[i] == S_STATIC) { r += cache[i * 3]; g += cache[i * 3 + 1]; b += cache[i * 3 + 2]; continue; }
                        double[] d = dirFor(x, row, sx, sy, w, h, ss);
                        double[] c = kind[i] == S_SKY ? sky(d, true) : radiance(camX, camY, camZ, d);
                        r += Math.min(c[0], 16); g += Math.min(c[1], 16); b += Math.min(c[2], 16);
                    }
                int k = row * w + x, q = ss * ss;
                buf[0][k] = r / q; buf[1][k] = g / q; buf[2][k] = b / q;
            }
        });
        return buf;
    }

    static final double IDLE = 12, EVENT_LEN = 8;
    /** Render threads: half the cores unless -Dthreads=N, so the machine stays usable. */
    static final int THREADS = Integer.getInteger("threads", Math.max(2, Runtime.getRuntime().availableProcessors() / 2));

    /**
     * The launcher's animated background, as layers: base.jpg (t = 0), the sky band once per second (sky/sNN.jpg,
     * crossfaded by the launcher), the models' corner as an idle loop and the once-a-loop gag (actors/), and the
     * light shafts (rays.png, pulsed by the launcher). meta.properties says where each goes.
     */
    void layers(File out, int w, int h, int ss, long t0) throws Exception {
        File sky = new File(out, "sky"), act = new File(out, "actors"), tmp = new File(out, ".tmp");
        sky.mkdirs(); act.mkdirs(); tmp.mkdirs();
        pose(0);
        prepare(w, h, ss);
        double[] sunXY = sunOnScreen(w, h);
        BufferedImage base = finish(frame(0, w, h, ss), w, h, 1.0);
        writeJpg(base, new File(out, "base.jpg"), 0.92f);

        // light shafts: what the rays add on top of the base, as one warm-white colour + alpha
        BufferedImage withRays = finish(frame(0, w, h, ss), w, h, 1.0, sunXY[0], sunXY[1], 0.9);
        BufferedImage rays = raysLayer(base, withRays);
        ImageIO.write(rays, "png", new File(out, "rays.png"));
        Object[] glow = glowLayer(base, sunXY[0], sunXY[1]);
        if (glow != null) ImageIO.write((BufferedImage) glow[0], "png", new File(out, "glow.png"));

        // the sky band: every row that shows sky anywhere, plus a margin for the sun's bloom
        int skyH = 0;
        for (int i = 0; i < kind.length; i++) if (kind[i] == S_SKY) skyH = Math.max(skyH, i / (w * ss * ss));
        skyH = Math.min(h, skyH + 24);
        int skyFps = 2, nSky = (int) LOOP * skyFps;           // clouds move ~30 px a second: two keyframes a second
        for (int k = 0; k < nSky; k++) {
            BufferedImage f = finish(frame(k / (double) skyFps, w, h, ss), w, h, 1.0);
            writeJpg(f.getSubimage(0, 0, w, skyH), new File(sky, String.format("s%03d.jpg", k)), 0.88f);
        }
        System.out.println("sky done  " + (System.currentTimeMillis() - t0) / 1000 + "s");

        // the models: render with the sky frozen, find what ever changes, then crop that corner
        freezeSky = true;
        time = 0;
        glowMul = 1;
        int idleFps = 10, eventFps = 24, nIdle = (int) (IDLE * idleFps), nEvent = (int) (EVENT_LEN * eventFps);
        int ax0 = w, ay0 = h, ax1 = 0, ay1 = 0;
        int[] basePx = base.getRGB(0, 0, w, h, null, 0, w);
        for (int i = 0; i < nIdle + nEvent; i++) {
            double t = i < nIdle ? i / (double) idleFps : EVENT + (i - nIdle) / (double) eventFps;
            BufferedImage f = finish(frame(t, w, h, ss), w, h, 1.0);
            int[] px = f.getRGB(0, 0, w, h, null, 0, w);
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    int a = basePx[y * w + x], b = px[y * w + x];
                    if (Math.abs((a >> 16 & 255) - (b >> 16 & 255)) > 2 || Math.abs((a >> 8 & 255) - (b >> 8 & 255)) > 2 || Math.abs((a & 255) - (b & 255)) > 2) {
                        ax0 = Math.min(ax0, x); ay0 = Math.min(ay0, y); ax1 = Math.max(ax1, x); ay1 = Math.max(ay1, y);
                    }
                }
            ImageIO.write(f, "png", new File(tmp, String.format("f%03d.png", i)));
            if (i % 4 == 0) System.out.println("actors " + i + "/" + (nIdle + nEvent) + "  " + (System.currentTimeMillis() - t0) / 1000 + "s");
        }
        ax0 = Math.max(0, ax0 - 6); ay0 = Math.max(0, ay0 - 6); ax1 = Math.min(w - 1, ax1 + 6); ay1 = Math.min(h - 1, ay1 + 6);
        for (int i = 0; i < nIdle + nEvent; i++) {
            File f = new File(tmp, String.format("f%03d.png", i));
            BufferedImage img = ImageIO.read(f);
            String name = i < nIdle ? String.format("i%03d.jpg", i) : String.format("e%03d.jpg", i - nIdle);
            writeJpg(img.getSubimage(ax0, ay0, ax1 - ax0 + 1, ay1 - ay0 + 1), new File(act, name), 0.9f);
            f.delete();
        }
        tmp.delete();
        String meta = "# Sun Client animated Home background (tools/panorama/CliffSunset.java -Dlayers)\n"
                + "width=" + w + "\nheight=" + h + "\nloop=" + (int) LOOP + "\n"
                + "sky.height=" + skyH + "\nsky.frames=" + nSky + "\nsky.fps=" + skyFps + "\n"
                + "rays.x=0\nrays.y=0" + "\nrays.period=" + (int) Math.round(per(10)) + "\n"
                + (glow == null ? "" : "glow.x=" + glow[1] + "\nglow.y=" + glow[2] + "\n")
                + "sun.x=" + Math.round(sunXY[0]) + "\nsun.y=" + Math.round(sunXY[1]) + "\n"
                + "actors.x=" + ax0 + "\nactors.y=" + ay0 + "\nactors.w=" + (ax1 - ax0 + 1) + "\nactors.h=" + (ay1 - ay0 + 1) + "\n"
                + "idle.frames=" + nIdle + "\nidle.fps=" + idleFps + "\n"
                + "event.start=" + (int) EVENT + "\nevent.frames=" + nEvent + "\nevent.fps=" + eventFps + "\n";
        java.nio.file.Files.write(new File(out, "meta.properties").toPath(), meta.getBytes("UTF-8"));
        System.out.println("layers done: actors " + (ax1 - ax0 + 1) + "x" + (ay1 - ay0 + 1) + " at " + ax0 + "," + ay0
                + ", sky band " + skyH + " rows, rays " + rays.getWidth() + "x" + rays.getHeight() + "  " + (System.currentTimeMillis() - t0) / 1000 + "s");
    }

    /** Where the sun is on screen, in pixels. */
    double[] sunOnScreen(int w, int h) {
        double f = dot(sun, fwd);
        return new double[]{(dot(sun, right) / f / fovScale + 1) / 2 * w, (1 - dot(sun, up) / f / (fovScale * h / w)) / 2 * h};
    }

    static BufferedImage finish(double[][] buf, int w, int h, double exposure) {
        return finish(buf, w, h, exposure, 0, 0, 0);
    }

    /** Bloom around the sun and bright cloud edges, optional light shafts from the sun, then tone mapping. */
    static BufferedImage finish(double[][] buf, int w, int h, double exposure, double sunX, double sunY, double rays) {
        return finish(buf, w, h, exposure, sunX, sunY, rays, 0);
    }

    static BufferedImage finish(double[][] buf, int w, int h, double exposure, double sunX, double sunY, double rays, double time) {
        if (rays > 0) {
            // light shafts: a radial blur of the bright sky towards the sun, at quarter resolution
            int qw = w / 4, qh = h / 4;
            double[] mask = new double[qw * qh], shaft = new double[qw * qh];
            for (int y = 0; y < qh; y++)
                for (int x = 0; x < qw; x++) {
                    double s = 0;
                    for (int yy = 0; yy < 4; yy++) for (int xx = 0; xx < 4; xx++) {
                        int k = (y * 4 + yy) * w + x * 4 + xx;
                        s += Math.max(0, buf[0][k] * 0.2126 + buf[1][k] * 0.7152 + buf[2][k] * 0.0722 - 0.4);
                    }
                    mask[y * qw + x] = Math.min(4, s / 16);
                }
            double qx = sunX / 4, qy = sunY / 4;
            int steps = 56;
            for (int y = 0; y < qh; y++)
                for (int x = 0; x < qw; x++) {
                    double s = 0, wsum = 0, wgt = 1;
                    for (int i = 0; i < steps; i++) {
                        double f = i / (double) steps * 0.92;
                        int sx = (int) (x + (qx - x) * f), sy = (int) (y + (qy - y) * f);
                        if (sx >= 0 && sy >= 0 && sx < qw && sy < qh) s += mask[sy * qw + sx] * wgt;
                        wsum += wgt;
                        wgt *= 0.97;
                    }
                    double dist = Math.hypot(x - qx, y - qy) / qw;
                    // separate beams: streaks around the sun that turn and shimmer (periods divide the loop)
                    double th = Math.atan2(y - qy, x - qx), tau = Math.PI * 2;
                    double beams = 0.35 + 0.4 * Math.max(0, Math.sin(9 * th + tau * time / per(20))) + 0.35 * Math.max(0, Math.sin(14 * th - tau * time / per(15)))
                            + 0.2 * Math.max(0, Math.sin(23 * th + tau * time / per(12)));
                    shaft[y * qw + x] = s / wsum * Math.exp(-dist * 1.25) * beams * Math.min(1, dist * 30);
                }
            shaft = blur(blur(shaft, qw, qh, 1, true), qw, qh, 1, false);
            double[] tint = rgb(0xFFC27A);
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    int sx = Math.min(qw - 1, x / 4), sy = Math.min(qh - 1, y / 4);
                    double v = shaft[sy * qw + sx] * rays;
                    for (int c = 0; c < 3; c++) buf[c][y * w + x] += v * tint[c];
                }
        }
        int bw = w / 4, bh = h / 4;
        double[][] bloom = new double[3][bw * bh];
        for (int c = 0; c < 3; c++) {
            for (int y = 0; y < bh; y++)
                for (int x = 0; x < bw; x++) {
                    double s = 0;
                    for (int yy = 0; yy < 4; yy++) for (int xx = 0; xx < 4; xx++) s += Math.max(0, buf[c][(y * 4 + yy) * w + x * 4 + xx] - 1.4);
                    bloom[c][y * bw + x] = s / 16;
                }
            for (int pass = 0; pass < 3; pass++) {
                bloom[c] = blur(bloom[c], bw, bh, Math.max(2, bw / 90), true);
                bloom[c] = blur(bloom[c], bw, bh, Math.max(2, bw / 90), false);
            }
        }
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                double[] acc = new double[3];
                double fx = x / 4.0 - 0.5, fy = y / 4.0 - 0.5;
                int bx = Math.max(0, Math.min(bw - 2, (int) Math.floor(fx))), by = Math.max(0, Math.min(bh - 2, (int) Math.floor(fy)));
                double ax = Math.max(0, Math.min(1, fx - bx)), ay = Math.max(0, Math.min(1, fy - by));
                double vig = 1 - 0.28 * Math.pow(Math.hypot(x / (double) w - 0.5, (y / (double) h - 0.5) * 1.1) * 1.4, 2.2);
                for (int c = 0; c < 3; c++) {
                    double b = lerp(lerp(bloom[c][by * bw + bx], bloom[c][by * bw + bx + 1], ax),
                            lerp(bloom[c][(by + 1) * bw + bx], bloom[c][(by + 1) * bw + bx + 1], ax), ay);
                    double v = (buf[c][y * w + x] + b * 0.5) * exposure * vig;
                    acc[c] = v / (1 + v * 0.32);
                }
                double lum = acc[0] * 0.2126 + acc[1] * 0.7152 + acc[2] * 0.0722;
                int[] out = new int[3];
                for (int c = 0; c < 3; c++) {
                    double v = lum + (acc[c] - lum) * 1.12;
                    v = Math.pow(Math.max(0, v), 1 / 2.2);
                    v = v + (v - 0.5) * 0.06;
                    out[c] = clamp(v * 255);
                }
                img.setRGB(x, y, out[0] << 16 | out[1] << 8 | out[2]);
            }
        return img;
    }

    static double[] blur(double[] src, int w, int h, int r, boolean horiz) {
        double[] dst = new double[src.length];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                double s = 0;
                int n = 0;
                for (int k = -r; k <= r; k++) {
                    int xx = horiz ? x + k : x, yy = horiz ? y : y + k;
                    if (xx < 0 || yy < 0 || xx >= w || yy >= h) continue;
                    s += src[yy * w + xx];
                    n++;
                }
                dst[y * w + x] = s / n;
            }
        return dst;
    }

    // ------------------------------------------------------------------ math

    static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    static double[] cross(double[] a, double[] b) { return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    static double[] norm(double[] a) { double l = Math.sqrt(dot(a, a)); return new double[]{a[0] / l, a[1] / l, a[2] / l}; }

    // ------------------------------------------------------------------ main

    public static void main(String[] args) throws Exception {
        File jar = new File(args[0]), out = new File(args[1]);
        int w = args.length > 2 ? Integer.parseInt(args[2]) : 2560, h = args.length > 3 ? Integer.parseInt(args[3]) : 1440;
        int ss = args.length > 4 ? Integer.parseInt(args[4]) : 2;
        long t0 = System.currentTimeMillis();
        CliffSunset s = new CliffSunset();
        s.loadTextures(jar);
        s.generate();
        if (Boolean.getBoolean("hmap")) {
            BufferedImage hm = new BufferedImage(SX, SZ, BufferedImage.TYPE_INT_RGB);
            for (int z = 0; z < SZ; z++) for (int x = 0; x < SX; x++) {
                int v = clamp((s.height[z * SX + x] - 40) * 1.3);
                hm.setRGB(x, SZ - 1 - z, s.height[z * SX + x] <= WATER ? 0x3050C0 : v << 16 | v << 8 | v);
            }
            ImageIO.write(hm, "png", new File(out.getParentFile(), "hmap.png"));
        }
        s.setupCamera();
        s.buildEntities();
        s.placeSun();
        if (System.getProperty("anim") != null) {
            // animation: frames into the output folder, a seamless LOOP-second loop
            int fps = Integer.getInteger("anim.fps", 30), total = (int) Math.round(LOOP * fps);
            int from = Integer.getInteger("anim.from", 0), to = Integer.getInteger("anim.to", total - 1), step = Integer.getInteger("anim.step", 1);
            out.mkdirs();
            s.pose(0);
            s.prepare(w, h, ss);
            double[] sunXY = s.sunOnScreen(w, h);
            for (int f = from; f <= to; f += step) {
                double t = f / (double) fps;
                if (new File(out, String.format("f%04d.jpg", f)).length() > 0 && !Boolean.getBoolean("anim.redo")) continue;   // resume
                BufferedImage img = finish(s.frame(t, w, h, ss), w, h, 1.0, sunXY[0], sunXY[1], 0.9 * s.glowMul, t);
                writeJpg(img, new File(out, String.format("f%04d.jpg", f)), 0.95f);
                if (f % 30 == 0) System.out.println("frame " + f + "/" + total + "  " + (System.currentTimeMillis() - t0) / 1000 + "s");
            }
            return;
        }
        if (System.getProperty("layers") != null) { s.layers(out, w, h, ss, t0); return; }
        if (System.getProperty("pose") != null) s.pose(Double.parseDouble(System.getProperty("pose")));
        BufferedImage img = finish(s.render(w, h, ss), w, h, 1.0);
        if (out.getParentFile() != null) out.getParentFile().mkdirs();
        if (out.getName().endsWith(".png")) ImageIO.write(img, "png", out);
        else writeJpg(img, out, 0.93f);
        System.out.println(out + "  " + (System.currentTimeMillis() - t0) / 1000 + "s");
    }

    static void writeJpg(BufferedImage img, File out, float quality) throws Exception {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(quality);
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(img, null, null), param);
        }
        writer.dispose();
    }
}
