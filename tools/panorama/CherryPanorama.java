import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Renders the title-screen photos: a cherry-blossom valley built from a seed and drawn the way Minecraft
 * draws blocks (its own 16x16 textures, smooth-lighting style ambient occlusion), plus sun shadows, a lake
 * with reflections, blocky clouds and distance haze.
 *
 *   java CherryPanorama.java <minecraft 1.8.9 jar> <output dir> [width height samples]
 *
 * Writes cherry_1.jpg ... cherry_4.jpg (one per preset below).
 */
public class CherryPanorama {
    // ------------------------------------------------------------------ presets

    record Preset(String file, long seed, double sunElev, double sunAz, int skyTop, int skyHorizon, int sunTint,
                  double fog, int fogColor, double camYaw, double exposure) {}

    static final Preset[] PRESETS = {
            new Preset("cherry_1", 1201, 22, -38, 0x6FA8E8, 0xF4DCD2, 0xFFE9D2, 0.000525, 0xEAD9DA, 4, 1.05),
            new Preset("cherry_2", 77, 52, -20, 0x4F93E6, 0xCFE3F5, 0xFFF8EC, 0.0004, 0xD4E3F1, -6, 1.0),
            new Preset("cherry_3", 4242, 7, 35, 0x6A79C9, 0xFFB48A, 0xFFC08A, 0.00065, 0xF0BFAE, 10, 1.08),
            new Preset("cherry_4", 9001, 13, -60, 0xA9C2E6, 0xF7E6EA, 0xFFEFE2, 0.0008, 0xEDE2E8, -2, 1.1),
            // Sunset theme: golden hour, dusk and blue hour (low or no sun, deep sky, darker exposure)
            new Preset("cherry_5", 4242, 3, 30, 0x3B3F8F, 0xFF8A55, 0xFF9A5A, 0.0006, 0xC97A6E, 10, 0.82),
            new Preset("cherry_6", 1201, 2, -35, 0x1E2A6E, 0xF08A5A, 0xFFB07A, 0.0006, 0x7A5A80, 4, 0.74),
            new Preset("cherry_7", 9001, 1, -60, 0x0E1438, 0x5A4A8E, 0x8A7AB8, 0.0007, 0x3A3A6A, -2, 0.58),
    };

    // ------------------------------------------------------------------ world

    static final int SX = 400, SZ = 420, SY = 120;
    static final int WATER = 32;                       // water fills y <= WATER
    static final double SURF = WATER + 0.875;          // water surface height
    static final byte AIR = 0, GRASS = 1, DIRT = 2, STONE = 3, LOG = 4, LEAVES = 5, SAND = 6, GRAVEL = 7;

    final byte[] world = new byte[SX * SY * SZ];
    final boolean[] petals = new boolean[SX * SZ];
    final int[] height = new int[SX * SZ];
    final Preset p;
    final Random rnd;

    // textures (16x16 ARGB)
    int[] grassTop, grassSide, grassOverlay, dirt, stone, log, logTop, leaves, sand, gravel, water;

    double[] sun;
    double camX, camY, camZ;
    double[] fwd, right, up;
    double fovScale;
    static final double PANO_HFOV = Double.parseDouble(System.getProperty("pano.hfov", "0"));

    CherryPanorama(Preset p, File jar) throws Exception {
        this.p = p;
        this.rnd = new Random(p.seed());
        loadTextures(jar);
        generate();
        double el = Math.toRadians(p.sunElev()), az = Math.toRadians(p.sunAz());
        sun = norm(new double[]{Math.sin(az) * Math.cos(el), Math.sin(el), -Math.cos(az) * Math.cos(el) * 0.6 + 0.4});
    }

    // ------------------------------------------------------------------ noise

    double hash(int x, int z, int salt) {
        long h = p.seed() * 6364136223846793005L + x * 374761393L + z * 668265263L + salt * 2246822519L;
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

    static double smooth(double a, double b, double t) {
        t = Math.max(0, Math.min(1, (t - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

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

    void generate() {
        double lakeX = SX / 2.0 + (hash(1, 2, 3) - 0.5) * 40, lakeZ = 118 + hash(4, 5, 6) * 20;
        for (int x = 0; x < SX; x++) {
            for (int z = 0; z < SZ; z++) {
                double hills = fbm(x / 64.0, z / 64.0, 5, 10) * 16;
                double side = Math.pow(Math.abs(x - SX / 2.0) / (SX / 2.0), 1.6) * 26;   // valley walls frame the view
                double far = smooth(190, 380, z) * (fbm(x / 46.0, z / 46.0, 5, 20) * 52 + 14); // mountains behind
                // irregular shoreline: warp the lake's oval with noise
                double wx = (fbm(x / 34.0, z / 34.0, 3, 70) - 0.5) * 0.9, wz = (fbm(x / 34.0 + 9, z / 34.0, 3, 71) - 0.5) * 0.9;
                double dx = (x - lakeX) / 78.0 + wx, dz = (z - lakeZ) / 52.0 + wz;
                double lake = Math.max(0, 1 - (dx * dx + dz * dz) * (0.85 + fbm(x / 20.0, z / 20.0, 2, 72) * 0.3));
                // flatten the land towards the lake so its shore is a gentle slope, not a crater wall
                double shore = smooth(0, 0.55, lake);
                double land = 30 + hills + side + far;
                double h = land + (WATER + 1.2 + (fbm(x / 11.0, z / 11.0, 2, 73) - 0.5) * 2.5 - land) * shore - lake * 4;
                int hi = (int) Math.max(4, Math.min(SY - 30, Math.round(h)));
                height[z * SX + x] = hi;
                for (int y = 0; y <= hi; y++) {
                    byte b = y < hi - 4 ? STONE : y < hi ? DIRT : GRASS;
                    if (hi <= WATER + 1 && y >= hi - 2) {
                        double beach = fbm(x / 7.0, z / 7.0, 2, 74);
                        if (hi <= WATER - 2) b = beach < 0.5 ? GRAVEL : DIRT;
                        else if (hi <= WATER) b = beach < 0.55 ? SAND : DIRT;
                        else if (beach < 0.38) b = y == hi ? SAND : b;         // patchy beach, mostly grass to the edge
                    }
                    world[idx(x, y, z)] = b;
                }
                petals[z * SX + x] = hash(x, z, 99) < 0.22 + fbm(x / 9.0, z / 9.0, 2, 50) * 0.25;
            }
        }
        // cherry trees on a jittered grid
        int spacing = 11;
        for (int gx = 0; gx < SX; gx += spacing) {
            for (int gz = 30; gz < SZ - 10; gz += spacing) {
                int x = gx + (int) (hash(gx, gz, 11) * (spacing - 2)), z = gz + (int) (hash(gx, gz, 12) * (spacing - 2));
                if (x < 6 || x >= SX - 6) continue;
                int h = height[z * SX + x];
                if (h <= WATER + 1 || get(x, h, z) != GRASS) continue;
                double density = fbm(x / 40.0, z / 40.0, 3, 60);
                if (hash(x, z, 13) > 0.12 + density * 0.55) continue;
                double ldx = (x - lakeX) / 70.0, ldz = (z - lakeZ) / 48.0;
                if (ldx * ldx + ldz * ldz < 1.25) continue;                          // open lakeshore
                if (z < 95 && Math.abs(x - SX / 2.0) < 16 + z * 0.22) continue;      // clear view from the camera
                if (ldx * ldx + ldz * ldz < 2.0 && hash(x, z, 14) < 0.5) continue;   // fewer trees near the water
                if (Math.abs(height[z * SX + Math.min(SX - 1, x + 2)] - h) > 2) continue;   // not on cliffs
                tree(x, h + 1, z);
            }
        }
    }

    /** A 1.20-style cherry tree: a short trunk splitting into angled branches, each with a wide flat canopy. */
    void tree(int x, int y, int z) {
        int trunk = 3 + rnd.nextInt(3);
        for (int i = 0; i < trunk; i++) set(x, y + i, z, LOG);
        int branches = 2 + rnd.nextInt(2);
        double start = rnd.nextDouble() * Math.PI * 2;
        for (int b = 0; b < branches; b++) {
            double a = start + b * Math.PI * 2 / branches + (rnd.nextDouble() - 0.5) * 0.7;
            int len = 3 + rnd.nextInt(3), rise = 2 + rnd.nextInt(3);
            double bx = x, by = y + trunk - 1, bz = z;
            for (int i = 0; i < len + rise; i++) {
                if (i < len) { bx += Math.cos(a); bz += Math.sin(a); }
                if (i >= len - 1 || i % 2 == 1) by += 1;
                set((int) Math.round(bx), (int) Math.round(by), (int) Math.round(bz), LOG);
            }
            canopy((int) Math.round(bx), (int) Math.round(by) + 1, (int) Math.round(bz));
        }
    }

    void canopy(int cx, int cy, int cz) {
        double rx = 3.6 + rnd.nextDouble() * 1.8, ry = 1.8 + rnd.nextDouble() * 0.8;
        int r = (int) Math.ceil(rx);
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++)
                for (int dy = -2; dy <= 2; dy++) {
                    double d = (dx * dx + dz * dz) / (rx * rx) + (dy * dy) / (ry * ry);
                    if (d > 1.0) continue;
                    if (d > 0.72 && rnd.nextDouble() < 0.45) continue;          // ragged edge
                    int bx = cx + dx, by = cy + dy, bz = cz + dz;
                    if (get(bx, by, bz) == AIR) set(bx, by, bz, LEAVES);
                }
        // hanging blossoms under the canopy
        for (int i = 0; i < 10; i++) {
            int dx = rnd.nextInt(2 * r + 1) - r, dz = rnd.nextInt(2 * r + 1) - r;
            if (dx * dx + dz * dz > rx * rx * 0.8) continue;
            int by = cy - 2;
            while (by > cy - 6 && get(cx + dx, by, cz + dz) != AIR) by--;
            int len = 1 + rnd.nextInt(2);
            for (int k = 0; k < len; k++) if (get(cx + dx, by - k, cz + dz) == AIR) set(cx + dx, by - k, cz + dz, LEAVES);
        }
    }

    // ------------------------------------------------------------------ textures

    int[] tex(ZipFile zip, String name) throws Exception {
        ZipEntry e = zip.getEntry("assets/minecraft/textures/blocks/" + name + ".png");
        try (InputStream in = zip.getInputStream(e)) {
            BufferedImage img = ImageIO.read(in);
            int[] px = new int[256];
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) px[y * 16 + x] = img.getRGB(x, y);
            return px;
        }
    }

    static int[] tint(int[] t, double r, double g, double b) {
        int[] o = new int[t.length];
        for (int i = 0; i < t.length; i++) {
            int c = t[i];
            o[i] = (c & 0xFF000000) | (clamp((c >> 16 & 0xFF) * r) << 16) | (clamp((c >> 8 & 0xFF) * g) << 8) | clamp((c & 0xFF) * b);
        }
        return o;
    }

    /** Maps the grey leaf texture onto a cherry-blossom palette (deep pink in the shade, pale pink in the light). */
    static int[] blossom(int[] t) {
        int[] o = new int[t.length];
        int[] dark = {0xD8, 0x5A, 0x8E}, mid = {0xF2, 0x8F, 0xB8}, light = {0xFF, 0xD4, 0xE5};
        for (int i = 0; i < t.length; i++) {
            int c = t[i];
            double g = ((c >> 16 & 0xFF) + (c >> 8 & 0xFF) + (c & 0xFF)) / 765.0;
            double k = Math.max(0, Math.min(1, (g - 0.25) / 0.5));
            int[] a = k < 0.5 ? dark : mid, b = k < 0.5 ? mid : light;
            double f = k < 0.5 ? k * 2 : (k - 0.5) * 2;
            o[i] = (c & 0xFF000000) | (clamp(a[0] + (b[0] - a[0]) * f) << 16) | (clamp(a[1] + (b[1] - a[1]) * f) << 8) | clamp(a[2] + (b[2] - a[2]) * f);
        }
        return o;
    }

    static int clamp(double v) { return (int) Math.max(0, Math.min(255, Math.round(v))); }

    void loadTextures(File jarFile) throws Exception {
        try (ZipFile zip = new ZipFile(jarFile)) {
            double[] green = {182 / 255.0, 219 / 255.0, 97 / 255.0};                 // cherry grove grass
            grassTop = tint(tex(zip, "grass_top"), green[0], green[1], green[2]);
            grassSide = tex(zip, "grass_side");
            grassOverlay = tint(tex(zip, "grass_side_overlay"), green[0], green[1], green[2]);
            dirt = tex(zip, "dirt");
            stone = tex(zip, "stone");
            log = tint(tex(zip, "log_big_oak"), 1.12, 0.82, 0.88);                   // dark plum bark
            logTop = tint(tex(zip, "log_big_oak_top"), 1.12, 0.86, 0.9);
            leaves = blossom(tex(zip, "leaves_oak"));
            sand = tex(zip, "sand");
            gravel = tex(zip, "gravel");
            water = tint(tex(zip, "water_still"), 0.35, 0.62, 0.95);
        }
    }

    // ------------------------------------------------------------------ tracing

    static final class Hit {
        double t; int x, y, z, axis, sign; byte block; double hx, hy, hz;
    }

    /** Voxel DDA; leaves are alpha tested. Returns null if nothing is hit before maxT. */
    Hit trace(double ox, double oy, double oz, double dx, double dy, double dz, double maxT) {
        int x = (int) Math.floor(ox), y = (int) Math.floor(oy), z = (int) Math.floor(oz);
        int stepX = dx > 0 ? 1 : -1, stepY = dy > 0 ? 1 : -1, stepZ = dz > 0 ? 1 : -1;
        double tdx = Math.abs(1 / dx), tdy = Math.abs(1 / dy), tdz = Math.abs(1 / dz);
        double tmx = dx > 0 ? (x + 1 - ox) * tdx : (ox - x) * tdx;
        double tmy = dy > 0 ? (y + 1 - oy) * tdy : (oy - y) * tdy;
        double tmz = dz > 0 ? (z + 1 - oz) * tdz : (oz - z) * tdz;
        double t = 0;
        int axis = -1;
        for (int i = 0; i < 1400; i++) {
            if (axis >= 0) {
                byte b = get(x, y, z);
                if (b != AIR) {
                    double hx = ox + dx * t, hy = oy + dy * t, hz = oz + dz * t;
                    if (b != LEAVES || opaqueLeaf(x, y, z, axis, hx, hy, hz)) {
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
            if (y >= SY && dy > 0) return null;
            if ((x < -1 && dx < 0) || (x > SX && dx > 0) || (z < -1 && dz < 0) || (z > SZ && dz > 0)) return null;
        }
        return null;
    }

    boolean opaqueLeaf(int x, int y, int z, int axis, double hx, double hy, double hz) {
        int[] uv = uv(axis, hx - x, hy - y, hz - z);
        return (leaves[uv[1] * 16 + uv[0]] >>> 24) > 100;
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
        double fx = h.hx - h.x, fy = h.hy - h.y, fz = h.hz - h.z;
        int[] uv = uv(h.axis, fx, fy, fz);
        int i = uv[1] * 16 + uv[0];
        int c;
        boolean top = h.axis == 1 && h.sign > 0, bottom = h.axis == 1 && h.sign < 0;
        switch (h.block) {
            case GRASS:
                if (top) {
                    c = grassTop[i];
                    if (petals[h.z * SX + h.x]) {
                        double r = hash(h.x * 16 + uv[0], h.z * 16 + uv[1], 5);
                        if (r < 0.28) c = r < 0.12 ? 0xFFFFC7DD : r < 0.2 ? 0xFFF59BC0 : 0xFFE97FAE;
                    }
                } else if (bottom) c = dirt[i];
                else c = (grassOverlay[i] >>> 24) > 10 ? grassOverlay[i] : grassSide[i];
                break;
            case DIRT: c = dirt[i]; break;
            case STONE: c = stone[i]; break;
            case LOG: c = h.axis == 1 ? logTop[i] : log[i]; break;
            case LEAVES: c = leaves[i]; break;
            case SAND: c = sand[i]; break;
            case GRAVEL: c = gravel[i]; break;
            default: c = 0xFFFF00FF;
        }
        return new double[]{srgb(c >> 16 & 0xFF), srgb(c >> 8 & 0xFF), srgb(c & 0xFF)};
    }

    static double srgb(int v) { double c = v / 255.0; return Math.pow(c, 2.2); }

    /** Minecraft-style smooth-lighting AO for the face, bilinearly interpolated. */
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

    int solid(int x, int y, int z) { byte b = get(x, y, z); return b != AIR ? 1 : 0; }

    double[] shade(Hit h, double[] dir) {
        double[] a = albedo(h);
        double[] n = {h.axis == 0 ? h.sign : 0, h.axis == 1 ? h.sign : 0, h.axis == 2 ? h.sign : 0};
        double ndl = Math.max(0, n[0] * sun[0] + n[1] * sun[1] + n[2] * sun[2]);
        if (h.block == LEAVES) ndl = Math.max(ndl, 0.35 * Math.max(0, sun[1]) + 0.25);   // light through petals
        double shadow = 1;
        if (ndl > 0) {
            double ox = h.hx + n[0] * 0.002, oy = h.hy + n[1] * 0.002, oz = h.hz + n[2] * 0.002;
            if (trace(ox, oy, oz, sun[0], sun[1], sun[2], 220) != null) shadow = 0.0;
        }
        double faceShade = h.axis == 1 ? (h.sign > 0 ? 1.0 : 0.5) : (h.axis == 0 ? 0.72 : 0.84);
        double ao = ao(h);
        double[] sky = rgb(p.skyTop()), sunC = rgb(p.sunTint());
        double amb = 0.42 * faceShade * ao;
        double sunAmt = 1.25 * ndl * shadow * (0.55 + 0.45 * ao);
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) c[i] = a[i] * (amb * (0.55 + 0.45 * sky[i]) + sunAmt * sunC[i]);
        return fog(c, h.t, dir);
    }

    double[] fog(double[] c, double dist, double[] dir) {
        double f = 1 - Math.exp(-dist * p.fog());
        double[] fc = horizon(dir);
        for (int i = 0; i < 3; i++) c[i] = c[i] * (1 - f) + fc[i] * f;
        return c;
    }

    static double[] rgb(int c) { return new double[]{srgb(c >> 16 & 0xFF), srgb(c >> 8 & 0xFF), srgb(c & 0xFF)}; }

    double[] horizon(double[] dir) {
        double[] fc = rgb(p.fogColor());
        double s = Math.max(0, dot(dir, sun));
        double glow = Math.pow(s, 8) * 0.35;
        double[] sc = rgb(p.sunTint());
        for (int i = 0; i < 3; i++) fc[i] += sc[i] * glow;
        return fc;
    }

    double[] sky(double[] d) {
        double t = Math.pow(Math.max(0, d[1]), 0.42);
        double[] top = rgb(p.skyTop()), hor = rgb(p.skyHorizon());
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) c[i] = hor[i] + (top[i] - hor[i]) * t;
        double s = Math.max(0, dot(d, sun));
        double[] sc = rgb(p.sunTint());
        double disc = s > 0.9993 ? 6 : 0;
        double glow = Math.pow(s, 12) * 0.6 + Math.pow(s, 120) * 1.5;
        for (int i = 0; i < 3; i++) c[i] += sc[i] * (glow + disc);
        // blocky clouds on a plane above the world
        if (d[1] > 0.015) {
            double ct = (150 - camY) / d[1];
            double cx = camX + d[0] * ct, cz = camZ + d[2] * ct;
            int gx = (int) Math.floor(cx / 12), gz = (int) Math.floor(cz / 12);
            double n = fbm(gx / 6.0, gz / 6.0, 3, 300);
            if (n > 0.56) {
                double a = Math.min(0.85, (n - 0.56) * 6) * Math.exp(-ct / 2600.0);
                double[] cloud = {1.0, 0.98, 0.98};
                double lit = 0.82 + 0.25 * Math.max(0, sun[1]);
                for (int i = 0; i < 3; i++) c[i] = c[i] * (1 - a) + cloud[i] * lit * (0.75 + 0.25 * sc[i]) * a;
            }
        }
        return c;
    }

    double[] radiance(double ox, double oy, double oz, double[] d) {
        double tw = d[1] < 0 ? (SURF - oy) / d[1] : Double.MAX_VALUE;
        Hit h = trace(ox, oy, oz, d[0], d[1], d[2], Math.min(1200, tw));
        if (h != null) return shade(h, d);
        if (tw < 1200) {
            double wx = ox + d[0] * tw, wz = oz + d[2] * tw;
            int ix = (int) Math.floor(wx), iz = (int) Math.floor(wz);
            if (ix >= 0 && iz >= 0 && ix < SX && iz < SZ && height[iz * SX + ix] <= WATER) return water(wx, SURF, wz, d, tw);
        }
        return sky(d);
    }

    double[] water(double wx, double wy, double wz, double[] d, double dist) {
        // gentle ripples on the normal
        double rx = (value(wx * 0.9, wz * 0.9, 900) - 0.5) * 0.06, rz = (value(wx * 0.9 + 40, wz * 0.9, 901) - 0.5) * 0.06;
        double[] n = norm(new double[]{rx, 1, rz});
        double cos = -dot(d, n);
        double fres = 0.02 + 0.98 * Math.pow(1 - Math.max(0, cos), 5);
        double[] r = {d[0] + 2 * cos * n[0], d[1] + 2 * cos * n[1], d[2] + 2 * cos * n[2]};
        Hit rh = trace(wx, wy + 0.01, wz, r[0], r[1], r[2], 600);
        double[] refl = rh != null ? shade(rh, r) : sky(r);
        // under the surface: bottom blocks fading into the water colour
        double[] down = norm(new double[]{d[0] * 0.75, d[1], d[2] * 0.75});
        Hit bh = trace(wx, wy - 0.01, wz, down[0], down[1], down[2], 40);
        double[] wc = rgb(0x2F6E9E);
        double[] under = wc.clone();
        if (bh != null) {
            double[] a = albedo(bh);
            double k = Math.exp(-bh.t * 0.22);
            for (int i = 0; i < 3; i++) under[i] = a[i] * 0.6 * k + wc[i] * (1 - k);
        }
        int ix = (int) Math.floor(wx * 16) & 15, iz = (int) Math.floor(wz * 16) & 15;
        double texv = ((water[iz * 16 + ix] >> 8 & 0xFF) / 255.0) * 0.15 + 0.92;
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) c[i] = (under[i] * (1 - fres) + refl[i] * Math.min(1, fres + 0.35)) * texv;
        return fog(c, dist, d);
    }

    // ------------------------------------------------------------------ camera + render

    void setupCamera() {
        int cx = SX / 2, cz = 6;
        int ground = 0;
        for (int dx = -3; dx <= 3; dx++) for (int dz = 0; dz <= 6; dz++) ground = Math.max(ground, height[(cz + dz) * SX + cx + dx]);
        camX = cx + 0.5; camZ = cz + 0.5; camY = Math.max(ground, WATER) + 24;
        double yaw = Math.toRadians(p.camYaw()), pitch = Math.toRadians(-11);
        fwd = norm(new double[]{Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch)});
        right = norm(cross(new double[]{0, 1, 0}, fwd));
        up = cross(fwd, right);
    }

    BufferedImage render(int w, int h, int ss) throws InterruptedException {
        setupCamera();
        fovScale = Math.tan(Math.toRadians(68) / 2);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        AtomicInteger next = new AtomicInteger();
        Thread[] threads = new Thread[Runtime.getRuntime().availableProcessors()];
        for (int t = 0; t < threads.length; t++) {
            threads[t] = new Thread(() -> {
                int row;
                while ((row = next.getAndIncrement()) < h) {
                    for (int x = 0; x < w; x++) {
                        double[] acc = new double[3];
                        for (int sy = 0; sy < ss; sy++)
                            for (int sx = 0; sx < ss; sx++) {
                                double px = (x + (sx + 0.5) / ss) / w * 2 - 1, py = 1 - (row + (sy + 0.5) / ss) / h * 2;
                                double[] d;
                                if (PANO_HFOV > 0) {
                                    // cylindrical panorama (-Dpano.hfov=degrees): same vertical view as the 16:9 shots
                                    // turn around the world's up axis (level horizon), tilt each ray by the camera's pitch
                                    double th = px * Math.toRadians(PANO_HFOV) / 2;
                                    double phi = Math.asin(fwd[1]) + Math.atan(py * fovScale * 0.5625);
                                    double fl = Math.hypot(fwd[0], fwd[2]), fx = fwd[0] / fl, fz = fwd[2] / fl;
                                    double hx = fx * Math.cos(th) - fz * Math.sin(th) * -1, hz = fz * Math.cos(th) + fx * Math.sin(th) * -1;
                                    if (right[0] * (hx - fx) + right[2] * (hz - fz) < 0 == th > 0) { hx = fx * Math.cos(th) - fz * Math.sin(th); hz = fz * Math.cos(th) + fx * Math.sin(th); }
                                    d = norm(new double[]{hx * Math.cos(phi), Math.sin(phi), hz * Math.cos(phi)});
                                } else {
                                    double u = px * fovScale, v = py * fovScale * h / w;
                                    d = norm(new double[]{fwd[0] + right[0] * u + up[0] * v, fwd[1] + right[1] * u + up[1] * v,
                                            fwd[2] + right[2] * u + up[2] * v});
                                }
                                double[] c = radiance(camX, camY, camZ, d);
                                for (int i = 0; i < 3; i++) acc[i] += c[i];
                            }
                        int[] out = new int[3];
                        double vig = 1 - 0.18 * Math.pow(Math.hypot(x / (double) w - 0.5, row / (double) h - 0.5) * 1.4, 2);
                        for (int i = 0; i < 3; i++) {
                            double c = acc[i] / (ss * ss) * p.exposure() * vig;
                            c = c / (1 + c * 0.18);                          // soft highlight roll-off
                            acc[i] = c;
                        }
                        double lum = acc[0] * 0.2126 + acc[1] * 0.7152 + acc[2] * 0.0722;
                        for (int i = 0; i < 3; i++) {
                            double c = lum + (acc[i] - lum) * 1.18;          // a little more colour
                            c = Math.pow(Math.max(0, c), 1 / 2.2);
                            c = c + (c - 0.5) * 0.08;                        // and contrast
                            out[i] = clamp(c * 255);
                        }
                        img.setRGB(x, row, out[0] << 16 | out[1] << 8 | out[2]);
                    }
                }
            });
            threads[t].start();
        }
        for (Thread t : threads) t.join();
        return img;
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
        String only = args.length > 5 ? args[5] : null;
        out.mkdirs();
        for (Preset p : PRESETS) {
            if (only != null && !p.file().equals(only)) continue;
            long t0 = System.currentTimeMillis();
            BufferedImage img = new CherryPanorama(p, jar).render(w, h, ss);
            File f = new File(out, p.file() + ".jpg");
            ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.93f);
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(f)) {
                writer.setOutput(ios);
                writer.write(null, new IIOImage(img, null, null), param);
            }
            writer.dispose();
            System.out.println(f + "  " + (System.currentTimeMillis() - t0) / 1000 + "s");
        }
    }
}
