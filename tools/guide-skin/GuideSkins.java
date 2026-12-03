import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;

/**
 * Draws the launcher tour's two guides as 64x64 classic-arm Minecraft skins, pixel by pixel, so they belong to the
 * project (same license as the rest of the repo).
 *
 *   java tools/guide-skin/GuideSkins.java launcher/src/main/resources/guide steve.png alex.png [preview.png]
 *
 * steve.png / alex.png are the default wide skins from the Minecraft client jar
 * (assets/minecraft/textures/entity/player/wide/). Their heads (rows 0-15: head and hat layer) are copied unchanged;
 * only the clothes below are drawn here.
 *
 * Sol (sol.png), Team Sunrise: dark brown hair, golden brown eyes, an orange hoodie with white drawstrings and a
 * muted yellow sun rising over the horizon. Steve-style face: eye whites outside, nose shading, mouth and stubble.
 * Dusk (dusk.png), Team Sunset: near-black hair with a side-swept fringe, an Alex-style face, a navy-black hoodie
 * with an orange sun sinking below the horizon under a few stars. The optional preview shows both, front and back.
 */
public class GuideSkins {
    static BufferedImage img;
    static Random rnd;

    // shared skin tones: light, with a top-to-bottom gradient on the face
    static final int SKIN_LIGHT = 0xF2CDB0, SKIN = 0xEABD9C, SKIN_SHADE = 0xD9A786, SKIN_DEEP = 0xC9947A;
    static final int EYE_WHITE = 0xF6F2EC;

    interface Paint { int at(int x, int y); }   // RGB, or -1 for transparent

    public static void main(String[] a) throws Exception {
        File dir = new File(a[0]);
        BufferedImage sol = sol(), dusk = dusk();
        copyHead(ImageIO.read(new File(a[1])), sol);
        copyHead(ImageIO.read(new File(a[2])), dusk);
        ImageIO.write(sol, "png", new File(dir, "sol.png"));
        ImageIO.write(dusk, "png", new File(dir, "dusk.png"));
        if (a.length > 3) preview(new File(a[3]), sol, dusk);
    }

    /** Rows 0-15 hold the head and the hat layer. Hands and neck take the same skin as that head. */
    static void copyHead(BufferedImage from, BufferedImage to) {
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            if (y < 16) { to.setRGB(x, y, from.getRGB(x, y)); continue; }
            int ours = to.getRGB(x, y) & 0xFFFFFF, theirs = from.getRGB(x, y);
            boolean ourSkin = ours == SKIN_LIGHT || ours == SKIN || ours == SKIN_SHADE || ours == SKIN_DEEP;
            int r = theirs >> 16 & 255, g = theirs >> 8 & 255, b = theirs & 255;
            if (ourSkin && (theirs >>> 24) == 255 && r > 110 && r > g && g > b) to.setRGB(x, y, theirs);
        }
    }

    // ================================================================== Sol (Sunrise)

    static final int S_HAIR = 0x3B2517, S_HAIR_DARK = 0x2B1A10, S_HAIR_LIGHT = 0x4F3220, S_STUBBLE = 0x9A6E52;
    static final int S_IRIS = 0x9C6A22, S_IRIS_DARK = 0x6E4A16, S_MOUTH = 0x7A4A38;
    static final int ORANGE_TOP = 0xF2873A, ORANGE_BOTTOM = 0xD8622A, ORANGE_HEM = 0xC4541F, ORANGE_HOOD = 0xDF6F2C;
    static final int STRING = 0xFAF7F2, SUN = 0xE4BC46, SUN_EDGE = 0xD4A43A, HORIZON_A = 0xF4E0A4, GLOW = 0xE79A3E;
    static final int JEANS = 0x3B4C6E, JEANS_DARK = 0x2F3E5C, SNEAKER = 0xF1EEE8, SNEAKER_SOLE = 0xB9B4AA;

    static BufferedImage sol() {
        start(11);
        head(new Paint[]{
                (x, y) -> sHair(x, y),
                (x, y) -> SKIN_SHADE,
                (x, y) -> side(x, y, false, S_HAIR, 3),
                GuideSkins::solFace,
                (x, y) -> side(x, y, true, S_HAIR, 3),
                (x, y) -> y < 6 ? sHair(x, y) : y == 6 ? (x % 3 == 0 ? S_HAIR_DARK : S_HAIR) : SKIN_SHADE});
        // hat layer: a few strands sticking up on top
        box(32, 0, 8, 8, 8, new Paint[]{
                (x, y) -> (y == 2 && (x == 2 || x == 5)) || (y == 3 && x == 3) ? S_HAIR_LIGHT : -1,
                (x, y) -> -1, (x, y) -> -1,
                (x, y) -> y == 0 && (x == 1 || x == 6) ? S_HAIR_DARK : -1,
                (x, y) -> -1, (x, y) -> -1});
        hoodieBody(GuideSkins::solChest, ORANGE_TOP, ORANGE_BOTTOM, ORANGE_HEM, ORANGE_HOOD);
        arms(ORANGE_TOP, ORANGE_BOTTOM, ORANGE_HEM);
        legs(JEANS, JEANS_DARK, SNEAKER, SNEAKER_SOLE);
        return img;
    }

    static int sHair(int x, int y) { return (x * 3 + y * 5) % 11 == 0 ? S_HAIR_LIGHT : (x + y * 3) % 9 == 0 ? S_HAIR_DARK : S_HAIR; }

    /** Steve-style face: hairline, eye whites outside, golden brown irises, nose shade, mouth with stubble. */
    static int solFace(int x, int y) {
        if (y < 2) return sHair(x, y);
        if (y == 2) return x == 0 || x == 7 ? S_HAIR : SKIN_LIGHT;
        if (y == 3) return x == 0 || x == 7 ? SKIN_SHADE : SKIN_LIGHT;
        if (y == 4) return x == 1 ? EYE_WHITE : x == 2 ? S_IRIS : x == 5 ? S_IRIS : x == 6 ? EYE_WHITE : SKIN;
        if (y == 5) return x == 3 || x == 4 ? SKIN_DEEP : x == 2 || x == 5 ? SKIN : SKIN;
        if (y == 6) return x == 2 || x == 5 ? S_STUBBLE : x == 3 || x == 4 ? S_MOUTH : SKIN_SHADE;
        return x >= 2 && x <= 5 ? S_STUBBLE : SKIN_SHADE;
    }

    /** Hoodie front: collar, white drawstrings, a sun rising over the horizon, its reflection. */
    static int solChest(int x, int y) {
        int base = gradient(ORANGE_TOP, ORANGE_BOTTOM, y);
        if (y == 0) return x == 3 || x == 4 ? SKIN_SHADE : ORANGE_HOOD;
        if ((x == 2 || x == 5) && (y == 1 || y == 2)) return STRING;
        if (y == 3 && (x == 3 || x == 4)) return SUN_EDGE;                    // top ray
        if (y == 4 && (x == 1 || x == 6)) return SUN_EDGE;                    // side rays
        if (y == 5 && x >= 2 && x <= 5) return SUN;                           // the sun, a half disc
        if ((y == 6 || y == 7) && x >= 1 && x <= 6) return y == 7 && (x == 1 || x == 6) ? SUN_EDGE : SUN;
        if (y == 8) return HORIZON_A;                                         // horizon
        if (y == 9 && x >= 2 && x <= 5) return mix(GLOW, base, 0.35f);        // reflection
        if (y == 10 && (x == 3 || x == 4)) return mix(GLOW, base, 0.55f);
        if (y == 11) return ORANGE_HEM;
        return grain(base);
    }

    // ================================================================== Dusk (Sunset)

    static final int D_HAIR = 0x1E1A20, D_HAIR_DARK = 0x141116, D_HAIR_LIGHT = 0x2E2832;
    static final int D_IRIS = 0x4B8A47, D_MOUTH = 0xC98676;
    static final int NAVY_TOP = 0x232A40, NAVY_BOTTOM = 0x151929, NAVY_HEM = 0x10131F, NAVY_HOOD = 0x1B2033;
    static final int SUN_TOP = 0xF2A44A, SUN_BOTTOM = 0xDE6630, HORIZON_D = 0xB8492A, STAR = 0xE9DFC8, DSTRING = 0x6E7590;
    static final int TROUSERS = 0x2B2B33, TROUSERS_DARK = 0x222228, BOOT = 0x2A2522, BOOT_SOLE = 0xD8743A;

    static BufferedImage dusk() {
        start(23);
        head(new Paint[]{
                (x, y) -> dHair(x, y),
                (x, y) -> SKIN_SHADE,
                (x, y) -> side(x, y, false, D_HAIR, 5),
                GuideSkins::duskFace,
                (x, y) -> side(x, y, true, D_HAIR, 5),
                (x, y) -> dHair(x, y)});
        // hat layer: the fringe swept over to one side, hair falling past the back
        box(32, 0, 8, 8, 8, new Paint[]{
                (x, y) -> -1, (x, y) -> -1,
                (x, y) -> y < 6 && x > 3 ? dHair(x, y) : -1,
                (x, y) -> y == 2 && x <= 2 ? D_HAIR_LIGHT : -1,
                (x, y) -> y < 6 && x < 4 ? dHair(x, y) : -1,
                (x, y) -> y >= 5 && x > 0 && x < 7 ? dHair(x, y) : -1});
        hoodieBody(GuideSkins::duskChest, NAVY_TOP, NAVY_BOTTOM, NAVY_HEM, NAVY_HOOD);
        arms(NAVY_TOP, NAVY_BOTTOM, NAVY_HEM);
        legs(TROUSERS, TROUSERS_DARK, BOOT, BOOT_SOLE);
        return img;
    }

    static int dHair(int x, int y) { return (x * 5 + y * 3) % 13 == 0 ? D_HAIR_LIGHT : (x * 2 + y) % 7 == 0 ? D_HAIR_DARK : D_HAIR; }

    /** Alex-style face: side-swept fringe over one eye's brow, eye whites outside, small mouth. */
    static int duskFace(int x, int y) {
        if (y < 2) return dHair(x, y);
        if (y == 2) return x <= 4 || x == 7 ? dHair(x, y) : SKIN_LIGHT;            // fringe sweeps across
        if (y == 3) return x == 0 || x == 7 ? D_HAIR : x == 1 ? D_HAIR_DARK : SKIN_LIGHT;
        if (y == 4) return x == 1 ? EYE_WHITE : x == 2 ? D_IRIS : x == 5 ? D_IRIS : x == 6 ? EYE_WHITE : x == 0 || x == 7 ? D_HAIR : SKIN;
        if (y == 5) return x == 0 || x == 7 ? D_HAIR_DARK : SKIN;
        if (y == 6) return x == 3 || x == 4 ? D_MOUTH : SKIN_SHADE;
        return SKIN_SHADE;
    }

    /** Hoodie front: collar, grey drawstrings, a few stars, an orange sun half sunk below the horizon. */
    static int duskChest(int x, int y) {
        int base = gradient(NAVY_TOP, NAVY_BOTTOM, y);
        if (y == 0) return x == 3 || x == 4 ? SKIN_SHADE : NAVY_HOOD;
        if ((x == 2 || x == 5) && (y == 1 || y == 2)) return DSTRING;
        if ((y == 1 && x == 7) || (y == 3 && x == 0) || (y == 4 && x == 6)) return STAR;    // stars
        if (y == 6 && x >= 2 && x <= 5) return SUN_TOP;                      // the sun, low and big
        if (y == 7 && x >= 1 && x <= 6) return mix(SUN_TOP, SUN_BOTTOM, 0.4f);
        if (y == 8 && x >= 1 && x <= 6) return mix(SUN_TOP, SUN_BOTTOM, 0.8f);
        if (y == 9) return HORIZON_D;                                        // horizon cuts it off
        if (y == 10 && x >= 2 && x <= 5) return mix(SUN_BOTTOM, base, 0.45f);  // reflection
        if (y == 11) return x == 3 || x == 4 ? mix(SUN_BOTTOM, NAVY_HEM, 0.7f) : NAVY_HEM;
        return grain(base);
    }

    // ================================================================== shared parts

    /** Head side: hair on top and towards the back ({@code back} columns), an ear, skin towards the face. */
    static int side(int x, int y, boolean left, int hair, int back) {
        int toBack = left ? x : 7 - x;
        if (y < 2 || (toBack >= 8 - back && y < 7)) return shade(hair, ((x + y) % 4 == 0) ? 0.12 : 0);
        if (y == 4 && toBack == 3) return SKIN_DEEP;      // ear
        return y >= 6 ? SKIN_SHADE : SKIN;
    }

    static void head(Paint[] faces) { box(0, 0, 8, 8, 8, faces); }

    static void hoodieBody(Paint chest, int top, int bottom, int hem, int hood) {
        box(16, 16, 8, 12, 4, new Paint[]{
                (x, y) -> hood, (x, y) -> hem,
                (x, y) -> y == 11 ? hem : grain(gradient(top, bottom, y)),
                chest,
                (x, y) -> y == 11 ? hem : grain(gradient(top, bottom, y)),
                (x, y) -> y < 3 && x > 0 && x < 7 ? shade(hood, -0.08) : y == 11 ? hem : grain(gradient(top, bottom, y))});
    }

    /** Classic 4-pixel arms: sleeve, cuff, hand. Right arm at 40,16, left arm at 32,48. */
    static void arms(int top, int bottom, int hem) {
        Paint sleeve = (x, y) -> y >= 10 ? (y == 10 ? SKIN : SKIN_SHADE) : y == 9 ? hem : grain(gradient(top, bottom, y * 12 / 10));
        Paint[] arm = {(x, y) -> top, (x, y) -> SKIN_SHADE, sleeve, sleeve, sleeve, sleeve};
        box(40, 16, 4, 12, 4, arm);
        box(32, 48, 4, 12, 4, arm);
    }

    static void legs(int cloth, int clothDark, int shoe, int sole) {
        Paint leg = (x, y) -> y == 11 ? sole : y == 10 ? shoe : y == 9 ? clothDark : grain(x == 0 ? shade(cloth, -0.06) : cloth);
        Paint[] p = {(x, y) -> cloth, (x, y) -> sole, leg, leg, leg, leg};
        box(0, 16, 4, 12, 4, p);
        box(16, 48, 4, 12, 4, p);
    }

    // ================================================================== layout + colour

    static void start(long seed) {
        img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        rnd = new Random(seed);
    }

    /** A box's six faces (top, bottom, right, front, left, back) at the standard skin layout from (u, v). */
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
                int c = p.at(x, y);
                img.setRGB(fx + x, fy + y, c < 0 ? 0 : 0xFF000000 | c);
            }
    }

    static int gradient(int top, int bottom, int y) { return mix(top, bottom, y / 10f); }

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

    // ================================================================== preview

    static void preview(File out, BufferedImage... skins) throws Exception {
        int s = 8, figW = 16 * s, gap = 4 * s;
        BufferedImage pv = new BufferedImage(skins.length * (2 * figW + gap) + gap, 32 * s + 2 * gap, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = pv.createGraphics();
        g.setColor(new java.awt.Color(0x8A93A8));
        g.fillRect(0, 0, pv.getWidth(), pv.getHeight());
        int[][] front = {{8, 8, 8, 8, 4, 0}, {40, 8, 8, 8, 4, 0}, {20, 20, 8, 12, 4, 8}, {44, 20, 4, 12, 0, 8}, {36, 52, 4, 12, 12, 8},
                {4, 20, 4, 12, 4, 20}, {20, 52, 4, 12, 8, 20}};
        int[][] back = {{24, 8, 8, 8, 4, 0}, {56, 8, 8, 8, 4, 0}, {32, 20, 8, 12, 4, 8}, {52, 20, 4, 12, 12, 8}, {44, 52, 4, 12, 0, 8},
                {12, 20, 4, 12, 8, 20}, {28, 52, 4, 12, 4, 20}};
        int x = gap;
        for (BufferedImage skin : skins) {
            draw(g, skin, front, x, gap, s);
            draw(g, skin, back, x + figW, gap, s);
            x += 2 * figW + gap;
        }
        ImageIO.write(pv, "png", out);
    }

    static void draw(java.awt.Graphics2D g, BufferedImage skin, int[][] parts, int ox, int oy, int s) {
        for (int[] p : parts)
            for (int y = 0; y < p[3]; y++)
                for (int x = 0; x < p[2]; x++) {
                    int c = skin.getRGB(p[0] + x, p[1] + y);
                    if ((c >>> 24) == 0) continue;
                    g.setColor(new java.awt.Color(c, true));
                    g.fillRect(ox + (p[4] + x) * s, oy + (p[5] + y) * s, s, s);
                }
    }
}
