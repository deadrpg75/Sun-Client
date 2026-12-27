import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * White line icons for every Solar mod, drawn with Java2D (no outside assets).
 * Run: java tools/icons/ModIcons.java <outdir> [size]
 * Each icon is named after the mod's display name in snake case (e.g. "armor_hud.png"), the same key on 1.8.9,
 * 1.21.11 and 26.3. The game tints them, so they are pure white on transparent.
 */
public class ModIcons {
    static final int S = 64;                 // design grid; rendered at size and scaled
    static Graphics2D g;
    static float W = 5.2f;                   // stroke width on the 64 grid

    static void stroke() { g.setStroke(new BasicStroke(W, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); }
    static void thin(float w) { g.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); }
    static void line(double x1, double y1, double x2, double y2) { g.draw(new Line2D.Double(x1, y1, x2, y2)); }
    static void circle(double cx, double cy, double r) { g.draw(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2)); }
    static void dot(double cx, double cy, double r) { g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2)); }
    static void rr(double x, double y, double w, double h, double r) { g.draw(new RoundRectangle2D.Double(x, y, w, h, r * 2, r * 2)); }
    static void frr(double x, double y, double w, double h, double r) { g.fill(new RoundRectangle2D.Double(x, y, w, h, r * 2, r * 2)); }
    static void arc(double cx, double cy, double r, double start, double extent) { g.draw(new Arc2D.Double(cx - r, cy - r, r * 2, r * 2, start, extent, Arc2D.OPEN)); }
    static void poly(boolean close, double... p) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        if (close) path.closePath();
        g.draw(path);
    }
    static void fpoly(double... p) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        path.closePath();
        g.fill(path);
    }
    static void text(String s, float size, double cx, double cy) {
        g.setFont(new Font("SansSerif", Font.BOLD, Math.round(size)));
        FontMetrics fm = g.getFontMetrics();
        g.drawString(s, (float) (cx - fm.stringWidth(s) / 2.0), (float) (cy + (fm.getAscent() - fm.getDescent()) / 2.0));
    }

    // shared shapes
    static void sunMark() {
        Path2D.Double half = new Path2D.Double();
        half.append(new Arc2D.Double(16, 18, 32, 32, 0, 180, Arc2D.CHORD), false);
        g.fill(half);
        line(8, 38, 56, 38);
        line(18, 46, 46, 46);
        line(26, 54, 38, 54);
    }
    static void shield() { poly(true, 32, 8, 52, 15, 50, 34, 32, 56, 14, 34, 12, 15); }
    static void bottle() {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(26, 8); p.lineTo(38, 8); p.moveTo(28, 8); p.lineTo(28, 22);
        p.curveTo(16, 26, 12, 34, 12, 40); p.curveTo(12, 50, 20, 56, 32, 56); p.curveTo(44, 56, 52, 50, 52, 40);
        p.curveTo(52, 34, 48, 26, 36, 22); p.lineTo(36, 8);
        g.draw(p);
    }
    static void bubble() {
        Path2D.Double p = new Path2D.Double();
        p.append(new RoundRectangle2D.Double(8, 10, 48, 34, 16, 16), false);
        g.draw(p);
        poly(false, 18, 44, 14, 55, 28, 44);
    }
    static void runner() {
        dot(38, 12, 5);
        poly(false, 22, 26, 32, 21, 40, 26, 44, 34, 52, 34);
        poly(false, 32, 21, 28, 38, 38, 44, 36, 56);
        poly(false, 28, 38, 22, 46, 12, 46);
    }
    static void sword() {
        poly(false, 50, 10, 54, 10, 54, 14, 26, 42);
        poly(false, 50, 10, 22, 38);
        line(16, 34, 30, 48);
        line(22, 42, 12, 52);
    }
    static void cube() {
        poly(true, 32, 8, 54, 19, 54, 45, 32, 56, 10, 45, 10, 19);
        poly(false, 10, 19, 32, 30, 54, 19);
        line(32, 30, 32, 56);
    }
    static void flame() {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(32, 56); p.curveTo(18, 56, 12, 46, 14, 36); p.curveTo(16, 26, 26, 22, 26, 8);
        p.curveTo(38, 16, 52, 28, 50, 42); p.curveTo(49, 51, 42, 56, 32, 56); p.closePath();
        g.draw(p);
        Path2D.Double q = new Path2D.Double();
        q.moveTo(32, 50); q.curveTo(26, 50, 24, 45, 26, 40); q.curveTo(28, 36, 32, 34, 32, 28); q.curveTo(38, 34, 40, 40, 39, 44);
        q.curveTo(38, 48, 36, 50, 32, 50);
        g.draw(q);
    }
    static void sparkle(double cx, double cy, double r) {
        fpoly(cx, cy - r, cx + r * 0.22, cy - r * 0.22, cx + r, cy, cx + r * 0.22, cy + r * 0.22, cx, cy + r, cx - r * 0.22, cy + r * 0.22, cx - r, cy, cx - r * 0.22, cy - r * 0.22);
    }
    static void pin() {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(32, 56); p.curveTo(22, 44, 14, 36, 14, 26); p.curveTo(14, 15, 22, 8, 32, 8); p.curveTo(42, 8, 50, 15, 50, 26);
        p.curveTo(50, 36, 42, 44, 32, 56); p.closePath();
        g.draw(p);
        circle(32, 26, 6);
    }
    static void totem() {
        rr(22, 8, 20, 18, 4);
        dot(28, 16, 2.4); dot(36, 16, 2.4);
        poly(false, 22, 30, 42, 30, 42, 50, 22, 50, 22, 30);
        line(22, 34, 12, 40); line(42, 34, 52, 40);
        line(28, 50, 28, 56); line(36, 50, 36, 56);
    }

    static final Map<String, Runnable> ICONS = new LinkedHashMap<>();
    static void icon(String name, Runnable r) { ICONS.put(name, r); }

    static {
        icon("solar", ModIcons::sunMark);
        icon("fps", () -> { arc(32, 38, 22, -20, 220); line(32, 38, 44, 24); dot(32, 38, 4.5); line(14, 52, 50, 52); });
        icon("cps", () -> { rr(18, 8, 28, 48, 14); line(32, 8, 32, 26); line(18, 26, 46, 26); line(32, 14, 32, 18); });
        icon("keystrokes", () -> { rr(24, 8, 16, 16, 4); rr(6, 28, 16, 16, 4); rr(24, 28, 16, 16, 4); rr(42, 28, 16, 16, 4); line(12, 54, 52, 54); });
        icon("armor_hud", () -> { poly(true, 20, 8, 26, 12, 32, 14, 38, 12, 44, 8, 56, 16, 50, 28, 46, 26, 46, 56, 18, 56, 18, 26, 14, 28, 8, 16); });
        icon("potion_effects", () -> { bottle(); dot(26, 42, 3); dot(37, 36, 2.4); dot(36, 47, 2); });
        icon("inventory_hud", () -> { for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) rr(9 + i * 16, 9 + j * 16, 13, 13, 3); });
        icon("ping", () -> { for (int i = 0; i < 4; i++) { double h = 10 + i * 10; frr(10 + i * 12, 54 - h, 8, h, 2.5); } });
        icon("coordinates", ModIcons::pin);
        icon("clock", () -> { circle(32, 32, 23); line(32, 32, 32, 18); line(32, 32, 42, 38); });
        icon("music", () -> { poly(false, 26, 46, 26, 12, 50, 8, 50, 40); dot(20, 47, 7); dot(44, 41, 7); line(26, 20, 50, 16); });
        icon("combo_counter", () -> { fpoly(36, 6, 14, 36, 30, 36, 26, 58, 50, 26, 34, 26); });
        icon("reach_display", () -> { line(10, 32, 54, 32); poly(false, 18, 24, 10, 32, 18, 40); poly(false, 46, 24, 54, 32, 46, 40); line(10, 16, 10, 48); line(54, 16, 54, 48); });
        icon("direction", () -> { circle(32, 32, 24); fpoly(32, 12, 38, 32, 32, 30, 26, 32); poly(true, 32, 52, 38, 32, 26, 32); });
        icon("speed", () -> { poly(false, 14, 16, 30, 32, 14, 48); poly(false, 32, 16, 48, 32, 32, 48); line(50, 22, 56, 22); line(52, 42, 58, 42); });
        icon("memory", () -> { rr(16, 16, 32, 32, 5); rr(25, 25, 14, 14, 2); for (int i = 0; i < 3; i++) { double p = 22 + i * 10; line(p, 8, p, 14); line(p, 50, p, 56); line(8, p, 14, p); line(50, p, 56, p); } });
        icon("server_address", () -> { rr(10, 10, 44, 18, 5); rr(10, 36, 44, 18, 5); dot(19, 19, 3); dot(19, 45, 3); line(30, 19, 44, 19); line(30, 45, 44, 45); });
        icon("day_counter", () -> { rr(10, 14, 44, 40, 6); line(10, 26, 54, 26); line(22, 8, 22, 18); line(42, 8, 42, 18); dot(24, 38, 3); dot(32, 38, 3); dot(40, 38, 3); dot(24, 46, 3); });
        icon("pack_display", () -> { poly(true, 32, 8, 56, 20, 32, 32, 8, 20); poly(false, 8, 32, 32, 44, 56, 32); poly(false, 8, 44, 32, 56, 56, 44); });
        icon("scoreboard", () -> { rr(12, 8, 40, 48, 6); line(20, 20, 44, 20); line(20, 30, 38, 30); line(20, 40, 41, 40); line(20, 48, 34, 48); });
        icon("toggle_sprint", ModIcons::runner);
        icon("sprint_status", () -> { runner(); });
        icon("telescope", () -> { circle(27, 27, 16); line(39, 39, 54, 54); line(21, 27, 33, 27); line(27, 21, 27, 33); });
        icon("daylight", () -> { Path2D.Double p = new Path2D.Double(); p.moveTo(24, 42); p.curveTo(14, 34, 14, 10, 32, 8); p.curveTo(50, 10, 50, 34, 40, 42); p.lineTo(40, 48); p.lineTo(24, 48); p.closePath(); g.draw(p); line(26, 55, 38, 55); });
        icon("crosshair", () -> { line(32, 8, 32, 24); line(32, 40, 32, 56); line(8, 32, 24, 32); line(40, 32, 56, 32); dot(32, 32, 3); });
        icon("focal_point", () -> { circle(32, 32, 23); circle(32, 32, 12); dot(32, 32, 4); });
        icon("sunburn", () -> { sword(); sparkle(46, 46, 10); });
        icon("halo", () -> { float[] dash = {6, 7}; g.setStroke(new BasicStroke(W, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, dash, 0)); rr(12, 8, 40, 48, 4); stroke(); dot(32, 24, 5); line(32, 30, 32, 44); });
        icon("gravity", () -> { java.awt.geom.AffineTransform t = g.getTransform(); g.translate(16, 4); g.scale(0.5, 0.5); g.setStroke(new BasicStroke(W * 2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); cube(); g.setTransform(t); stroke(); line(10, 56, 54, 56); line(22, 42, 22, 48); line(32, 40, 32, 50); line(42, 42, 42, 48); });
        icon("sundial", () -> { for (int i = 0; i < 4; i++) rr(6 + i * 13.5, 34, 11, 14, 2.5); poly(false, 14, 22, 14, 14, 48, 14, 48, 26); poly(false, 42, 21, 48, 27, 54, 21); });
        icon("afterglow", () -> { rr(6, 16, 38, 32, 7); poly(true, 44, 28, 58, 18, 58, 46, 44, 36); dot(18, 26, 3.5); });
        icon("solar_font", () -> { text("Aa", 34, 32, 32); });
        icon("highlight", () -> { cube(); thin(3.5f); });
        icon("no_hurt_cam", () -> { Path2D.Double p = new Path2D.Double(); p.moveTo(32, 54); p.curveTo(10, 40, 6, 28, 10, 20); p.curveTo(14, 11, 26, 10, 32, 20); p.curveTo(38, 10, 50, 11, 54, 20); p.curveTo(58, 28, 54, 40, 32, 54); p.closePath(); g.draw(p); });
        icon("low_fire", () -> { flame(); });
        icon("golden_hour", () -> { arc(32, 40, 15, 0, 180); line(8, 40, 56, 40); line(32, 12, 32, 18); line(13, 22, 17, 26); line(51, 22, 47, 26); line(18, 50, 46, 50); });
        icon("clear_skies", () -> { circle(24, 24, 10); for (int i = 0; i < 8; i++) { double a = Math.PI * 2 * i / 8; line(24 + Math.cos(a) * 15, 24 + Math.sin(a) * 15, 24 + Math.cos(a) * 18, 24 + Math.sin(a) * 18); }
            Path2D.Double p = new Path2D.Double(); p.moveTo(26, 54); p.curveTo(18, 54, 18, 42, 26, 42); p.curveTo(28, 34, 42, 32, 46, 40); p.curveTo(56, 40, 56, 54, 48, 54); p.closePath(); g.draw(p); });
        icon("skybeat", () -> { sparkle(28, 30, 20); sparkle(48, 14, 8); sparkle(50, 48, 7); });
        icon("chat_timestamps", () -> { bubble(); line(32, 20, 32, 27); line(32, 27, 38, 31); });
        icon("chat_tweaks", () -> { bubble(); line(20, 24, 44, 24); line(20, 32, 36, 32); });
        icon("auto_gg", () -> { text("GG", 30, 32, 32); });
        icon("tnt_countdown", () -> { rr(10, 18, 44, 38, 4); line(10, 30, 54, 30); line(10, 44, 54, 44); poly(false, 32, 18, 34, 12, 42, 10); sparkle(46, 8, 6); });
        icon("solar_flare", () -> { Path2D.Double p = new Path2D.Double(); p.moveTo(32, 6); p.curveTo(44, 16, 46, 32, 40, 44); p.lineTo(24, 44); p.curveTo(18, 32, 20, 16, 32, 6); p.closePath(); g.draw(p); circle(32, 24, 4); poly(false, 24, 36, 16, 46, 22, 50); poly(false, 40, 36, 48, 46, 42, 50); line(32, 48, 32, 58); });
        icon("fps_boost", ICONS.get("solar_flare"));
        icon("low_shield", () -> { shield(); line(32, 20, 32, 42); poly(false, 24, 34, 32, 42, 40, 34); });
        icon("shield_status", () -> { shield(); poly(false, 23, 32, 30, 39, 42, 26); });
        icon("small_totem", ModIcons::totem);
        icon("totem_tracker", () -> { totem(); });
        icon("particles", () -> { sparkle(24, 26, 16); sparkle(46, 42, 10); sparkle(46, 14, 6); dot(16, 50, 3); });
        icon("particle_changer", ICONS.get("particles"));
        icon("item_counter", () -> { rr(8, 8, 22, 22, 4); rr(34, 8, 22, 22, 4); rr(8, 34, 22, 22, 4); text("#", 22, 45, 45); });
        icon("cooldowns", () -> { line(16, 8, 48, 8); line(16, 56, 48, 56); poly(false, 20, 8, 20, 18, 32, 32, 20, 46, 20, 56); poly(false, 44, 8, 44, 18, 32, 32, 44, 46, 44, 56); fpoly(25, 52, 39, 52, 32, 44); });
        icon("session_time", () -> { circle(32, 36, 20); line(32, 36, 32, 24); line(26, 8, 38, 8); line(32, 8, 32, 16); line(48, 18, 52, 14); });
        icon("own_name_tag", () -> { poly(true, 8, 20, 42, 20, 56, 32, 42, 44, 8, 44); dot(44, 32, 3.5); line(16, 32, 32, 32); });
        icon("hand_view", ModIcons::sword);
        icon("height_limit", () -> { line(8, 12, 56, 12); line(32, 54, 32, 22); poly(false, 22, 32, 32, 22, 42, 32); line(14, 54, 50, 54); });
        icon("biome", () -> { Path2D.Double p = new Path2D.Double(); p.moveTo(32, 8); p.lineTo(48, 32); p.lineTo(40, 32); p.lineTo(52, 46); p.lineTo(12, 46); p.lineTo(24, 32); p.lineTo(16, 32); p.closePath(); g.draw(p); line(32, 46, 32, 56); });
        icon("potion_counter", () -> { bottle(); text("#", 18, 32, 42); });
        icon("motion_blur", () -> { circle(40, 32, 14); line(8, 24, 20, 24); line(4, 32, 20, 32); line(10, 40, 20, 40); });
        icon("nick_hider", () -> { Path2D.Double p = new Path2D.Double(); p.moveTo(6, 32); p.curveTo(16, 16, 48, 16, 58, 32); p.curveTo(48, 48, 16, 48, 6, 32); g.draw(p); circle(32, 32, 7); line(12, 54, 52, 10); });
        icon("waypoints", () -> { pin(); g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); line(8, 58, 56, 58); });
        icon("cosmetics", () -> { poly(true, 22, 8, 32, 14, 42, 8, 56, 18, 48, 28, 44, 26, 44, 56, 20, 56, 20, 26, 16, 28, 8, 18); });
        icon("settings", () -> { circle(32, 32, 9); for (int i = 0; i < 8; i++) { double a = Math.PI * 2 * i / 8; line(32 + Math.cos(a) * 16, 32 + Math.sin(a) * 16, 32 + Math.cos(a) * 23, 32 + Math.sin(a) * 23); } circle(32, 32, 16); });
        icon("mods", () -> { rr(8, 8, 20, 20, 5); rr(36, 8, 20, 20, 5); rr(8, 36, 20, 20, 5); rr(36, 36, 20, 20, 5); });
        icon("import", () -> { line(32, 8, 32, 38); poly(false, 22, 28, 32, 38, 42, 28); poly(false, 10, 40, 10, 54, 54, 54, 54, 40); });
        icon("export", () -> { line(32, 38, 32, 8); poly(false, 22, 18, 32, 8, 42, 18); poly(false, 10, 40, 10, 54, 54, 54, 54, 40); });
        icon("save", () -> { poly(true, 10, 10, 46, 10, 54, 18, 54, 54, 10, 54); rr(20, 34, 24, 20, 2); line(20, 10, 20, 22); line(20, 22, 40, 22); line(40, 22, 40, 10); });
        icon("edit_hud", () -> { rr(8, 12, 48, 34, 6); line(24, 54, 40, 54); line(32, 46, 32, 54); rr(16, 20, 12, 8, 2); rr(36, 34, 12, 6, 2); });
        icon("cape", () -> { poly(true, 18, 8, 46, 8, 52, 56, 32, 50, 12, 56); line(18, 8, 24, 18); line(46, 8, 40, 18); });
        icon("scoreboard_hud", ICONS.get("scoreboard"));
        icon("damage_tint", () -> { rr(8, 8, 48, 48, 8); thin(3.2f); frr(8, 8, 48, 7, 3); frr(8, 49, 48, 7, 3); frr(8, 8, 7, 48, 3); frr(49, 8, 7, 48, 3); stroke(); poly(true, 32, 44, 22, 34, 22, 27, 27, 23, 32, 27, 37, 23, 42, 27, 42, 34); });
        icon("tier_tagger", () -> { poly(true, 10, 20, 34, 20, 46, 32, 34, 44, 10, 44); dot(18, 32, 3); text("T1", 15, 50, 16); });
        icon("titles", () -> { line(14, 14, 50, 14); line(32, 14, 32, 40); line(22, 50, 42, 50); });
        icon("screenshot_uploader", () -> { rr(8, 16, 48, 36, 6); circle(32, 34, 9); line(22, 16, 26, 10); line(26, 10, 38, 10); line(38, 10, 42, 16); });
        icon("menu_pause", () -> { circle(32, 32, 24); frr(22, 20, 7, 24, 2.5); frr(35, 20, 7, 24, 2.5); });
        icon("3d_skins", () -> { rr(14, 18, 36, 36, 4); frr(10, 12, 10, 10, 2); frr(30, 10, 10, 10, 2); frr(44, 20, 10, 10, 2); frr(8, 36, 8, 8, 2); dot(26, 36, 3); dot(38, 36, 3); });
    }

    public static void main(String[] a) throws Exception {
        File out = new File(a.length > 0 ? a[0] : "icons");
        int size = a.length > 1 ? Integer.parseInt(a[1]) : 64;
        out.mkdirs();
        for (Map.Entry<String, Runnable> e : ICONS.entrySet()) {
            BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.scale(size / (double) S, size / (double) S);
            g.setColor(Color.WHITE);
            stroke();
            e.getValue().run();
            g.dispose();
            ImageIO.write(img, "png", new File(out, e.getKey() + ".png"));
        }
        System.out.println("wrote " + ICONS.size() + " icons to " + out);
    }
}
