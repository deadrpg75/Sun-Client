import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;

/**
 * Draws Sol, the launcher tour's guide: a 64x64 slim-arm Minecraft skin made pixel by pixel, so it belongs to the
 * project (same license as the rest of the repo).
 *
 *   java tools/guide-skin/SolSkin.java launcher/src/main/resources/guide/skin.png [preview.png]
 *
 * Look: warm brown hair, a sunrise-gold hoodie (gold at the shoulders fading to orange) with a cream rising-sun
 * emblem and hood strings, navy trousers, cream trainers. The optional preview is the front and back at 8x.
 */
public class SolSkin {
    static final BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
    static final Random rnd = new Random(7);

    // palette
    static final int SKIN = 0xE9B68E, SKIN_SHADE = 0xD69E74, SKIN_LIGHT = 0xF3C9A4, BLUSH = 0xEC9F8C, MOUTH = 0xC9826F;
    static final int HAIR = 0x5B3A22, HAIR_DARK = 0x452A17, HAIR_LIGHT = 0x7A5033;
    static final int EYE_WHITE = 0xF7F3EE, EYE = 0x3B2A1E;
    static final int GOLD = 0xF8BC46, ORANGE = 0xEE7A2F, HOOD = 0xE48A2C, CUFF = 0xD9692A;
    static final int CREAM = 0xFFF2D4, STRING = 0xFFF7E6;
    static final int NAVY = 0x2E3657, NAVY_DARK = 0x232A46, SHOE = 0xEFE8DB, SOLE = 0xB7AE9F;

    interface Paint { int at(int x, int y, int w, int h); }   // RGB or -1 for transparent

    public static void main(String[] a) throws Exception {
        // head 8x8x8
        box(0, 0, 8, 8, 8, new Paint[]{
                (x, y, w, h) -> hair(x, y),                                   // top
                (x, y, w, h) -> SKIN_SHADE,                                   // bottom (chin)
                (x, y, w, h) -> headSide(x, y, false),                        // right
                (x, y, w, h) -> face(x, y),                                   // front
                (x, y, w, h) -> headSide(x, y, true),                         // left
                (x, y, w, h) -> y < 7 ? hair(x, y) : SKIN_SHADE});            // back
        // hat layer: a little extra hair volume on the sides and a tuft on top
        box(32, 0, 8, 8, 8, new Paint[]{
                (x, y, w, h) -> (x == 2 && y == 3) || (x == 3 && y == 2) || (x == 3 && y == 3) ? HAIR_LIGHT : -1,
                (x, y, w, h) -> -1,
                (x, y, w, h) -> y < 3 || (y == 3 && x > 3) ? hair(x, y) : -1,
                (x, y, w, h) -> y == 0 && (x == 1 || x == 2 || x == 5) ? HAIR_DARK : -1,
                (x, y, w, h) -> y < 3 || (y == 3 && x < 4) ? hair(x, y) : -1,
                (x, y, w, h) -> y < 5 ? hair(x, y) : -1});
        // body 8x12x4
        box(16, 16, 8, 12, 4, new Paint[]{
                (x, y, w, h) -> HOOD, (x, y, w, h) -> CUFF,
                (x, y, w, h) -> hoodie(y, 12),
                (x, y, w, h) -> chest(x, y),
                (x, y, w, h) -> hoodie(y, 12),
                (x, y, w, h) -> y < 3 && x > 0 && x < 7 ? shade(HOOD, -0.06) : y == 11 ? CUFF : hoodie(y, 12)});
        // arms (slim, 3 wide): right 40,16  left 32,48
        Paint[] arm = {
                (x, y, w, h) -> GOLD, (x, y, w, h) -> SKIN_SHADE,
                (x, y, w, h) -> sleeve(y), (x, y, w, h) -> sleeve(y), (x, y, w, h) -> sleeve(y), (x, y, w, h) -> sleeve(y)};
        box(40, 16, 3, 12, 4, arm);
        box(32, 48, 3, 12, 4, arm);
        // legs 4x12x4: right 0,16  left 16,48
        Paint[] leg = {
                (x, y, w, h) -> NAVY, (x, y, w, h) -> SOLE,
                (x, y, w, h) -> trousers(x, y), (x, y, w, h) -> trousers(x, y),
                (x, y, w, h) -> trousers(x, y), (x, y, w, h) -> trousers(x, y)};
        box(0, 16, 4, 12, 4, leg);
        box(16, 48, 4, 12, 4, leg);

        ImageIO.write(img, "png", new File(a[0]));
        if (a.length > 1) preview(new File(a[1]));
    }

    // ------------------------------------------------------------------ parts

    static int hair(int x, int y) { return (x * 3 + y * 5) % 11 == 0 ? HAIR_LIGHT : (x + y * 3) % 9 == 0 ? HAIR_DARK : HAIR; }

    /** 8x8 face: fringe, eyes, blush, small smile. */
    static int face(int x, int y) {
        if (y < 2) return hair(x, y);
        if (y == 2) return x == 0 || x == 7 || x == 2 || x == 5 ? hair(x, y) : SKIN_LIGHT;   // fringe tips
        if (y == 3) return x == 0 || x == 7 ? HAIR_DARK : SKIN;
        if (y == 4) return x == 1 || x == 6 ? EYE_WHITE : x == 2 || x == 5 ? EYE : SKIN;
        if (y == 5) return x == 1 || x == 6 ? BLUSH : SKIN;
        if (y == 6) return x == 3 || x == 4 ? MOUTH : x == 2 || x == 5 ? shade(SKIN, -0.03) : SKIN;
        return SKIN_SHADE;
    }

    /** Side of the head: hair on top and at the back, an ear, skin towards the face. */
    static int headSide(int x, int y, boolean left) {
        int toBack = left ? x : 7 - x;          // 0 = next to the face, 7 = at the back
        if (y < 3 || (toBack > 4 && y < 7)) return hair(x, y);
        if (y == 4 && toBack == 3) return SKIN_SHADE;   // ear
        return y == 7 ? SKIN_SHADE : SKIN;
    }

    /** Hoodie colour by row: gold at the shoulders to orange at the waist, darker band at the hem. */
    static int hoodie(int y, int h) {
        if (y == h - 1) return CUFF;
        return grain(mix(GOLD, ORANGE, y / (float) (h - 2)));
    }

    /** Hoodie front: collar, hood strings, the cream rising sun, pocket. */
    static int chest(int x, int y) {
        if (y == 0) return x == 0 || x == 7 ? HOOD : x == 3 || x == 4 ? SKIN_SHADE : shade(HOOD, 0.05);
        if ((x == 2 || x == 5) && (y == 1 || y == 2)) return STRING;
        if (y == 4 && (x == 3 || x == 4)) return CREAM;                       // top ray
        if (y == 5 && (x == 1 || x == 6)) return CREAM;                       // side rays
        if (y == 6 && (x == 3 || x == 4)) return CREAM;                       // sun
        if (y == 7 && x >= 2 && x <= 5) return CREAM;
        if (y == 8 && x >= 1 && x <= 6) return shade(CREAM, -0.08);           // horizon
        if ((y == 9 || y == 10) && x >= 2 && x <= 5) return shade(hoodie(y, 12), -0.07);   // pocket
        return hoodie(y, 12);
    }

    static int sleeve(int y) { return y >= 10 ? (y == 10 ? SKIN : SKIN_SHADE) : y == 9 ? CUFF : hoodie(y, 10); }

    static int trousers(int x, int y) {
        if (y == 11) return SOLE;
        if (y == 10) return SHOE;
        if (y == 9) return NAVY_DARK;
        return grain(x == 0 ? shade(NAVY, -0.05) : NAVY);
    }

    // ------------------------------------------------------------------ skin layout

    /** Paints a box's six faces (top, bottom, right, front, left, back) at the standard skin layout from (u, v). */
    static void box(int u, int v, int w, int h, int d, Paint[] p) {
        face(u + d, v, w, d, p[0]);
        face(u + d + w, v, w, d, p[1]);
        face(u, v + d, d, h, p[2]);
        face(u + d, v + d, w, h, p[3]);
        face(u + d + w, v + d, d, h, p[4]);
        face(u + 2 * d + w, v + d, w, h, p[5]);
    }

    static void face(int fx, int fy, int w, int h, Paint p) {
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = p.at(x, y, w, h);
                img.setRGB(fx + x, fy + y, c < 0 ? 0 : 0xFF000000 | c);
            }
    }

    // ------------------------------------------------------------------ colour

    static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    static int shade(int c, double f) {
        int r = clamp((int) (((c >> 16) & 255) * (1 + f))), g = clamp((int) (((c >> 8) & 255) * (1 + f))), b = clamp((int) ((c & 255) * (1 + f)));
        return (r << 16) | (g << 8) | b;
    }

    /** A little fabric texture: +-3% brightness. */
    static int grain(int c) { return shade(c, (rnd.nextFloat() - 0.5) * 0.06); }

    static int clamp(int v) { return Math.max(0, Math.min(255, v)); }

    // ------------------------------------------------------------------ preview

    /** Front and back views side by side at 8x, with the hat layer on top. */
    static void preview(File out) throws Exception {
        int s = 8;
        BufferedImage pv = new BufferedImage(2 * 16 * s + 3 * s * 2, 32 * s + 4 * s, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = pv.createGraphics();
        g.setColor(new java.awt.Color(0x2A2F45));
        g.fillRect(0, 0, pv.getWidth(), pv.getHeight());
        int[][] front = {{8, 8, 8, 8, 4, 0}, {40, 8, 8, 8, 4, 0}, {20, 20, 8, 12, 4, 8}, {44, 20, 3, 12, 1, 8}, {36, 52, 3, 12, 12, 8},
                {4, 20, 4, 12, 4, 20}, {20, 52, 4, 12, 8, 20}};
        int[][] back = {{24, 8, 8, 8, 4, 0}, {56, 8, 8, 8, 4, 0}, {32, 20, 8, 12, 4, 8}, {51, 20, 3, 12, 12, 8}, {43, 52, 3, 12, 1, 8},
                {12, 20, 4, 12, 8, 20}, {28, 52, 4, 12, 4, 20}};
        draw(g, front, 2 * s, 2 * s, s);
        draw(g, back, 2 * s + 16 * s + 3 * s * 2 - 2 * s, 2 * s, s);
        ImageIO.write(pv, "png", out);
    }

    static void draw(java.awt.Graphics2D g, int[][] parts, int ox, int oy, int s) {
        for (int[] p : parts)
            for (int y = 0; y < p[3]; y++)
                for (int x = 0; x < p[2]; x++) {
                    int c = img.getRGB(p[0] + x, p[1] + y);
                    if ((c >>> 24) == 0) continue;
                    g.setColor(new java.awt.Color(c, true));
                    g.fillRect(ox + (p[4] + x) * s, oy + (p[5] + y) * s, s, s);
                }
    }
}
