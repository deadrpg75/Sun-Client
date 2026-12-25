package com.sunclient.launcher;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Skins by account name for the launcher (your head in the sidebar): Mojang's public profiles, kept in cache/skins. */
final class Skins {
    private Skins() {}

    static final class Skin {
        final BufferedImage img;
        final boolean slim;
        Skin(BufferedImage img, boolean slim) { this.img = img; this.slim = slim; }
    }

    static File dir;
    private static final long FRESH = 30 * 60 * 1000L;
    private static final Map<String, Skin> HAVE = new ConcurrentHashMap<String, Skin>();
    private static final Map<String, Long> ASKED = new ConcurrentHashMap<String, Long>();
    private static final Set<String> BUSY = java.util.Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static Skin fallback;

    /** The account whose skin you wear: "Skin from" in Settings, else your own name. */
    static String nameFor(Settings s) {
        return s.skinName != null && GameLauncher.VALID_NAME.matcher(s.skinName).matches() ? s.skinName : s.username;
    }

    /** The skin as far as it's known (a stand-in at first); {@code done} runs on the Swing thread when a better one arrives. */
    static Skin get(final String name, final Runnable done) {
        if (name == null || !GameLauncher.VALID_NAME.matcher(name).matches()) return standIn();
        final String key = name.toLowerCase(java.util.Locale.ROOT);
        Long asked = ASKED.get(key);
        if ((asked == null || System.currentTimeMillis() - asked > FRESH) && BUSY.add(key)) {
            ASKED.put(key, System.currentTimeMillis());
            Thread t = new Thread(() -> {
                try {
                    if (!HAVE.containsKey(key) && cached(key) && done != null) javax.swing.SwingUtilities.invokeLater(done);
                    if (download(name, key) && done != null) javax.swing.SwingUtilities.invokeLater(done);
                } catch (Exception e) {                     // offline: the cached one stays, ask again in a minute
                    ASKED.put(key, System.currentTimeMillis() - FRESH + 60_000);
                } finally { BUSY.remove(key); }
            }, "skin");
            t.setDaemon(true);
            t.start();
        }
        Skin s = HAVE.get(key);
        return s != null ? s : standIn();
    }

    private static File file(String key, boolean slim) { return new File(dir, key + (slim ? ".slim.png" : ".png")); }

    private static boolean cached(String key) {
        for (boolean slim : new boolean[]{false, true}) {
            File f = file(key, slim);
            if (!f.isFile()) continue;
            try { BufferedImage b = modern(ImageIO.read(f)); if (b != null) { HAVE.put(key, new Skin(b, slim)); return true; } }
            catch (Exception ignored) {}
        }
        return false;
    }

    private static boolean download(String name, String key) throws Exception {
        Map<String, Object> who = Json.obj(Json.parse(Http.getString("https://api.minecraftservices.com/minecraft/profile/lookup/name/" + name)));
        String id = Json.str(who.get("id"));
        if (id == null || !id.matches("[0-9a-fA-F]{32}")) return false;
        Map<String, Object> prof = Json.obj(Json.parse(Http.getString("https://sessionserver.mojang.com/session/minecraft/profile/" + id)));
        for (Object o : Json.arr(prof.get("properties"))) {
            Map<String, Object> p = Json.obj(o);
            if (!"textures".equals(Json.str(p.get("name")))) continue;
            Map<String, Object> tex = Json.obj(Json.obj(Json.parse(new String(Base64.getDecoder().decode(Json.str(p.get("value"))), "UTF-8"))).get("textures"));
            Map<String, Object> skin = tex == null ? null : Json.obj(tex.get("SKIN"));
            if (skin == null) return false;
            String url = Json.str(skin.get("url")).replace("http://", "https://");
            if (!url.startsWith("https://textures.minecraft.net/")) return false;
            Map<String, Object> meta = Json.obj(skin.get("metadata"));
            boolean slim = meta != null && "slim".equals(Json.str(meta.get("model")));
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            try (InputStream in = Http.open(url)) { Http.copy(in, buf); }
            BufferedImage b = modern(ImageIO.read(new ByteArrayInputStream(buf.toByteArray())));
            if (b == null) return false;
            HAVE.put(key, new Skin(b, slim));
            dir.mkdirs();
            file(key, !slim).delete();
            java.nio.file.Files.write(file(key, slim).toPath(), buf.toByteArray());
            return true;
        }
        return false;
    }

    /** Old 64x32 skins get the 64x64 layout: the left arm and leg are the right ones mirrored. */
    static BufferedImage modern(BufferedImage src) {
        if (src == null || src.getWidth() != 64 || src.getHeight() != 64 && src.getHeight() != 32) return null;
        BufferedImage b = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = b.createGraphics();
        g.drawImage(src, 0, 0, null);
        if (src.getHeight() == 32) {
            int[][] m = {{0, 16, 16, 48}, {40, 16, 32, 48}};
            for (int[] r : m) {                                 // each face mirrored; the outer and inner sides trade places
                int[][] f = {{4, 0, 4, 4, 4, 0}, {8, 0, 4, 4, 8, 0}, {0, 4, 4, 12, 8, 4}, {4, 4, 4, 12, 4, 4}, {8, 4, 4, 12, 0, 4}, {12, 4, 4, 12, 12, 4}};
                for (int[] q : f) for (int y = 0; y < q[3]; y++) for (int x = 0; x < q[2]; x++)
                    b.setRGB(r[2] + q[4] + q[2] - 1 - x, r[3] + q[5] + y, src.getRGB(r[0] + q[0] + x, r[1] + q[1] + y));
            }
            boolean solid = true;                               // some old skins fill the unused hat area with one colour
            for (int y = 0; y < 16 && solid; y++) for (int x = 32; x < 64; x++) if ((src.getRGB(x, y) >>> 24) < 128) { solid = false; break; }
            if (solid) for (int y = 0; y < 16; y++) for (int x = 32; x < 64; x++) b.setRGB(x, y, 0);
        }
        g.dispose();
        int[][] base = {{0, 0, 32, 16}, {0, 16, 56, 32}, {16, 48, 48, 64}};     // the inner layer is never see-through in game
        for (int[] r : base) for (int y = r[1]; y < r[3]; y++) for (int x = r[0]; x < r[2]; x++) b.setRGB(x, y, b.getRGB(x, y) | 0xFF000000);
        return b;
    }

    private static synchronized Skin standIn() {
        if (fallback == null) {
            BufferedImage b = null;
            try (InputStream in = Skins.class.getResourceAsStream("/guide/sol.png")) { if (in != null) b = modern(ImageIO.read(in)); } catch (Exception ignored) {}
            fallback = new Skin(b, false);
        }
        return fallback;
    }
}
