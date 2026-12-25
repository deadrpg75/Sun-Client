package com.sunclient.launcher;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Instance icons: blocks drawn as little isometric cubes and items drawn flat, both from the game's own textures
 * (read from the downloaded 1.8.9 client jar at runtime, nothing is shipped), or the user's own picture. Stored in
 * Instance.icon as "block:grass", "item:diamond_sword" or "custom" (the picture is the instance's icon.png). Before
 * the game has been downloaded once the blocks show as plain coloured cubes.
 */
final class InstanceIcons {
    private InstanceIcons() {}

    /** One choice in the picker. Textures are names under textures/blocks (or items). */
    static final class Option {
        final String id, label, top, left, right;
        final boolean item;
        final int tintTop, tintSide, color;
        Option(String id, String label, boolean item, String top, String left, String right, int tintTop, int tintSide, int color) {
            this.id = id; this.label = label; this.item = item; this.top = top; this.left = left; this.right = right;
            this.tintTop = tintTop; this.tintSide = tintSide; this.color = color;
        }
        String key() { return (item ? "item:" : "block:") + id; }
    }

    private static final int GRASS = 0x8DBF5A, FOLIAGE = 0x5DA03A;
    static final List<Option> ALL = new ArrayList<Option>();

    private static void block(String id, String label, int color, String all) { ALL.add(new Option(id, label, false, all, all, all, 0, 0, color)); }
    private static void block(String id, String label, int color, String top, String side) { ALL.add(new Option(id, label, false, top, side, side, 0, 0, color)); }
    private static void block(String id, String label, int color, String top, String front, String side) { ALL.add(new Option(id, label, false, top, front, side, 0, 0, color)); }
    private static void item(String id, String label, int color) { ALL.add(new Option(id, label, true, id, id, id, 0, 0, color)); }

    static {
        ALL.add(new Option("grass", "Grass", false, "grass_top", "grass_side", "grass_side", GRASS, GRASS, 0x6FA24A));
        block("dirt", "Dirt", 0x86603F, "dirt");
        block("podzol", "Podzol", 0x5E4021, "dirt_podzol_top", "dirt_podzol_side");
        block("mycelium", "Mycelium", 0x7A6670, "mycelium_top", "mycelium_side");
        block("snow_grass", "Snowy grass", 0xEEF6F8, "snow", "grass_side_snowed");
        block("stone", "Stone", 0x7D7D7D, "stone");
        block("cobblestone", "Cobblestone", 0x7A7A7A, "cobblestone");
        block("mossy", "Mossy cobblestone", 0x667A5A, "cobblestone_mossy");
        block("stonebrick", "Stone bricks", 0x787878, "stonebrick");
        block("granite", "Granite", 0x9A6B57, "stone_granite");
        block("andesite", "Andesite", 0x888888, "stone_andesite");
        block("sand", "Sand", 0xDBCFA0, "sand");
        block("red_sand", "Red sand", 0xA9561F, "red_sand");
        block("gravel", "Gravel", 0x847F7E, "gravel");
        block("sandstone", "Sandstone", 0xD8CB9B, "sandstone_top", "sandstone_normal");
        block("clay", "Clay", 0xA0A6B3, "clay");
        block("ice", "Packed ice", 0x8DB4FA, "ice_packed");
        ALL.add(new Option("oak_log", "Oak log", false, "log_oak_top", "log_oak", "log_oak", 0, 0, 0x6B5434));
        block("birch_log", "Birch log", 0xD7D3C8, "log_birch_top", "log_birch");
        block("spruce_log", "Spruce log", 0x3D2B17, "log_spruce_top", "log_spruce");
        block("jungle_log", "Jungle log", 0x564419, "log_jungle_top", "log_jungle");
        block("oak_planks", "Oak planks", 0xA2834F, "planks_oak");
        block("spruce_planks", "Spruce planks", 0x735531, "planks_spruce");
        block("dark_planks", "Dark oak planks", 0x432B14, "planks_big_oak");
        ALL.add(new Option("leaves", "Leaves", false, "leaves_oak", "leaves_oak", "leaves_oak", FOLIAGE, FOLIAGE, 0x4C8A2C));
        block("bookshelf", "Bookshelf", 0x6C5536, "planks_oak", "bookshelf");
        block("crafting", "Crafting table", 0x8F6A3E, "crafting_table_top", "crafting_table_front", "crafting_table_side");
        block("furnace", "Furnace", 0x696969, "furnace_top", "furnace_front_off", "furnace_side");
        block("furnace_lit", "Lit furnace", 0x8A6F4B, "furnace_top", "furnace_front_on", "furnace_side");
        block("pumpkin", "Pumpkin", 0xC87717, "pumpkin_top", "pumpkin_face_off", "pumpkin_side");
        block("jack", "Jack o'Lantern", 0xE39B23, "pumpkin_top", "pumpkin_face_on", "pumpkin_side");
        block("melon", "Melon", 0x8BA524, "melon_top", "melon_side");
        block("tnt", "TNT", 0xC8352A, "tnt_top", "tnt_side");
        block("hay", "Hay bale", 0xB59C21, "hay_block_top", "hay_block_side");
        block("jukebox", "Jukebox", 0x6A4330, "jukebox_top", "jukebox_side");
        block("note", "Note block", 0x6A4330, "noteblock");
        block("enchanting", "Enchanting table", 0x3A2A4C, "enchanting_table_top", "enchanting_table_side");
        block("spawner", "Spawner", 0x1E2D3C, "mob_spawner");
        block("command", "Command block", 0xB2896F, "command_block");
        block("diamond_ore", "Diamond ore", 0x7DB7B4, "diamond_ore");
        block("emerald_ore", "Emerald ore", 0x6CA477, "emerald_ore");
        block("gold_ore", "Gold ore", 0x8E8B72, "gold_ore");
        block("iron_ore", "Iron ore", 0x887F78, "iron_ore");
        block("redstone_ore", "Redstone ore", 0x8E6060, "redstone_ore");
        block("lapis_ore", "Lapis ore", 0x667090, "lapis_ore");
        block("diamond_block", "Diamond block", 0x61DBD5, "diamond_block");
        block("emerald_block", "Emerald block", 0x2ACB57, "emerald_block");
        block("gold_block", "Gold block", 0xF9D849, "gold_block");
        block("iron_block", "Iron block", 0xDCDCDC, "iron_block");
        block("redstone_block", "Redstone block", 0xAB1C09, "redstone_block");
        block("lapis_block", "Lapis block", 0x1E43A8, "lapis_block");
        block("obsidian", "Obsidian", 0x15121E, "obsidian");
        block("bedrock", "Bedrock", 0x545454, "bedrock");
        block("netherrack", "Netherrack", 0x6F3534, "netherrack");
        block("soul_sand", "Soul sand", 0x544033, "soul_sand");
        block("glowstone", "Glowstone", 0xC9A15F, "glowstone");
        block("nether_brick", "Nether brick", 0x2C1519, "nether_brick");
        block("quartz", "Quartz", 0xECE6DF, "quartz_block_top", "quartz_block_side");
        block("end_stone", "End stone", 0xDDE0A5, "end_stone");
        block("sea_lantern", "Sea lantern", 0xACC8BE, "sea_lantern");
        block("prismarine", "Prismarine", 0x63A397, "prismarine_bricks");
        block("slime", "Slime block", 0x6FC05B, "slime");
        block("sponge", "Sponge", 0xC3C04B, "sponge");
        block("lamp", "Redstone lamp", 0xB07946, "redstone_lamp_on");
        block("bricks", "Bricks", 0x976253, "brick");
        block("terracotta", "Terracotta", 0x985E44, "hardened_clay");
        block("wool_white", "White wool", 0xEAEDED, "wool_colored_white");
        block("wool_red", "Red wool", 0xA12722, "wool_colored_red");
        block("wool_orange", "Orange wool", 0xF07613, "wool_colored_orange");
        block("wool_yellow", "Yellow wool", 0xF8C527, "wool_colored_yellow");
        block("wool_lime", "Lime wool", 0x70B919, "wool_colored_lime");
        block("wool_cyan", "Cyan wool", 0x158991, "wool_colored_cyan");
        block("wool_blue", "Blue wool", 0x35399D, "wool_colored_blue");
        block("wool_purple", "Purple wool", 0x792AAC, "wool_colored_purple");
        block("wool_pink", "Pink wool", 0xED8DAC, "wool_colored_pink");
        block("wool_black", "Black wool", 0x141519, "wool_colored_black");
        item("diamond_sword", "Diamond sword", 0x4AEDD9);
        item("iron_sword", "Iron sword", 0xD8D8D8);
        item("gold_sword", "Gold sword", 0xF5D84A);
        item("bow_standby", "Bow", 0x8B6B3D);
        item("fishing_rod_uncast", "Fishing rod", 0x8B6B3D);
        item("diamond_pickaxe", "Diamond pickaxe", 0x4AEDD9);
        item("diamond_axe", "Diamond axe", 0x4AEDD9);
        item("diamond_chestplate", "Diamond chestplate", 0x4AEDD9);
        item("ender_pearl", "Ender pearl", 0x258474);
        item("ender_eye", "Eye of ender", 0x5E9A44);
        item("apple_golden", "Golden apple", 0xF5D84A);
        item("apple", "Apple", 0xD3242C);
        item("diamond", "Diamond", 0x4AEDD9);
        item("emerald", "Emerald", 0x17DD62);
        item("gold_ingot", "Gold ingot", 0xF5D84A);
        item("nether_star", "Nether star", 0xF2F2D8);
        item("book_enchanted", "Enchanted book", 0x8B3B9A);
        item("experience_bottle", "Bottle o' enchanting", 0x9FD76F);
        item("bucket_water", "Water bucket", 0x3F76E4);
        item("bucket_lava", "Lava bucket", 0xE05A14);
        item("flint_and_steel", "Flint and steel", 0x8F8F8F);
        item("blaze_rod", "Blaze rod", 0xF7C22F);
        item("slimeball", "Slimeball", 0x76C055);
        item("snowball", "Snowball", 0xF2F7F7);
        item("cake", "Cake", 0xF0E1D2);
        item("cookie", "Cookie", 0xC57B3B);
        item("carrot_golden", "Golden carrot", 0xF5C94A);
        item("map_filled", "Map", 0xD9CBA2);
        item("name_tag", "Name tag", 0xCFC5B0);
        item("saddle", "Saddle", 0x7E4A2A);
    }

    static Option option(String key) {
        if (key == null) return null;
        for (Option o : ALL) if (o.key().equals(key)) return o;
        return null;
    }

    /** What an instance without a chosen icon shows: grass for 1.8.9, the newer versions their own block. */
    static String fallback(Instance in) {
        if (in == null) return "block:grass";
        if (in.version.startsWith("26")) return "block:sea_lantern";
        if (in.modern()) return "block:crafting";
        return "block:grass";
    }

    /** The icon key for an instance ("custom" only while its picture exists). */
    static String keyOf(Instance in) {
        if (in == null) return "block:grass";
        if ("custom".equals(in.icon) && custom(in).isFile()) return "custom";
        if (option(in.icon) != null) return in.icon;
        return fallback(in);
    }

    static File custom(Instance in) { return new File(in.dir, "icon.png"); }

    // ------------------------------------------------------------------ images

    static File clientJar;
    private static final Map<String, BufferedImage> TEX = new ConcurrentHashMap<String, BufferedImage>();
    private static final Map<String, BufferedImage> CACHE = new ConcurrentHashMap<String, BufferedImage>();
    private static volatile ZipFile zip;
    private static volatile boolean zipTried;

    /** The instance's icon, {@code px} device pixels square. Modpack instances without a chosen icon use the pack's. */
    static BufferedImage of(Instance in, int px, Component c) {
        if (in != null && (in.icon == null || in.icon.isEmpty()) && in.iconUrl != null && !in.iconUrl.isEmpty()) {
            BufferedImage b = Ui.Images.get(in.iconUrl, px, c);
            if (b != null) return b;
        }
        return preview(in, keyOf(in), px);
    }

    /** How {@code key} would look on this instance ("custom" = its picture, even before it is saved as the icon). */
    static BufferedImage preview(Instance in, String key, int px) {
        if ("custom".equals(key) && in != null) {
            File f = custom(in);
            String ck = "custom:" + f.getAbsolutePath() + ":" + f.lastModified() + ":" + px;
            BufferedImage b = CACHE.get(ck);
            if (b == null && f.isFile()) {
                try { BufferedImage src = ImageIO.read(f); if (src != null) { b = Ui.Images.cover(src, px, px); CACHE.put(ck, b); } } catch (Exception ignored) {}
            }
            return b != null ? b : render(fallback(in), px);
        }
        return render(key, px);
    }

    private static final java.util.concurrent.ExecutorService WORK = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "instance-icons");
        t.setDaemon(true);
        return t;
    });
    private static final Set<String> PENDING = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    /** Like {@link #render} but never on the caller's thread: null until it's ready, then {@code done} runs (Swing thread). */
    static BufferedImage renderAsync(final String key, final int px, final Runnable done) {
        BufferedImage b = CACHE.get(key + ":" + Math.max(8, px) + ":" + (zip != null));
        if (b != null) return b;
        final String pk = key + ":" + px;
        if (PENDING.add(pk)) WORK.execute(() -> {
            try { render(key, px); } finally { PENDING.remove(pk); }
            if (done != null) javax.swing.SwingUtilities.invokeLater(done);
        });
        return null;
    }

    /** Every option's icon in one image (one texture for the picker grid instead of 100+ separate uploads). */
    static final class Atlas {
        final BufferedImage img;
        final int px, cols;
        Atlas(BufferedImage img, int px, int cols) { this.img = img; this.px = px; this.cols = cols; }

        /** Draws option {@code i} at logical (x, y), {@code s} logical px square. */
        void draw(Graphics2D g2, int i, float x, float y, float s) {
            int sx = (i % cols) * px, sy = (i / cols) * px;
            AffineTransform t = g2.getTransform();
            Object k = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.translate(x, y);
            g2.scale(s / px, s / px);
            g2.drawImage(img, 0, 0, px, px, sx, sy, sx + px, sy + px, null);
            g2.setTransform(t);
            if (k != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, k);
        }
    }

    private static final Map<String, Atlas> ATLASES = new ConcurrentHashMap<String, Atlas>();

    /** The atlas at {@code px} device pixels per icon; null until the worker has drawn it, then {@code done} runs. */
    static Atlas atlasAsync(final int px, final Runnable done) {
        final String k = px + ":" + (zip() != null);
        Atlas a = ATLASES.get(k);
        if (a != null) return a;
        if (PENDING.add("atlas:" + k)) WORK.execute(() -> {
            try {
                int cols = 16, rows = (ALL.size() + cols - 1) / cols;
                BufferedImage img = new BufferedImage(cols * px, rows * px, BufferedImage.TYPE_INT_ARGB_PRE);
                Graphics2D g = img.createGraphics();
                for (int i = 0; i < ALL.size(); i++) g.drawImage(render(ALL.get(i).key(), px), (i % cols) * px, (i / cols) * px, null);
                g.dispose();
                ATLASES.put(k, new Atlas(img, px, cols));
            } finally { PENDING.remove("atlas:" + k); }
            if (done != null) javax.swing.SwingUtilities.invokeLater(done);
        });
        return null;
    }

    /** A block or item icon at {@code px} device pixels. */
    static BufferedImage render(String key, int px) {
        px = Math.max(8, px);
        zip();                                   // the textures may have arrived since the last call
        String ck = key + ":" + px + ":" + (zip != null);
        BufferedImage b = CACHE.get(ck);
        if (b != null) return b;
        Option o = option(key);
        if (o == null) o = ALL.get(0);
        b = o.item ? item(o, px) : cube(o, px);
        if (CACHE.size() > 400) CACHE.clear();
        CACHE.put(ck, b);
        return b;
    }

    private static BufferedImage item(Option o, int px) {
        BufferedImage out = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        BufferedImage t = texture("items/" + o.top, 0);
        if (t != null) {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            int pad = Math.round(px * 0.08f);
            g.drawImage(t, pad, pad, px - 2 * pad, px - 2 * pad, null);
        } else {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(o.color));
            g.fillOval(px / 4, px / 4, px / 2, px / 2);
        }
        g.dispose();
        return out;
    }

    /** An isometric cube: top, left (the block's front) and right faces, shaded like the game's inventory. */
    private static BufferedImage cube(Option o, int px) {
        int ss = 3, s = px * ss;                 // drawn 3x larger, then scaled down for smooth edges
        BufferedImage big = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = big.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        double w = s * 0.9, x0 = (s - w) / 2, hTop = w / 2, hSide = w * 0.56;
        double y0 = (s - hTop - hSide) / 2;
        double lx = x0, ly = y0 + hTop / 2, cx = x0 + w / 2, cy = y0 + hTop, rx = x0 + w, tyTop = y0;
        BufferedImage top = texture("blocks/" + o.top, o.tintTop), left = side(o, o.left), right = side(o, o.right);
        Color base = new Color(o.color);
        // top: u toward the far corner (top point), v toward the near corner (centre)
        face(g, top, base, new AffineTransform((cx - lx) / 16, (tyTop - ly) / 16, (cx - lx) / 16, (cy - ly) / 16, lx, ly), 0f);
        face(g, left, base, new AffineTransform((cx - lx) / 16, (cy - ly) / 16, 0, hSide / 16, lx, ly), 0.22f);
        face(g, right, base, new AffineTransform((rx - cx) / 16, (ly - cy) / 16, 0, hSide / 16, cx, cy), 0.40f);
        g.dispose();
        BufferedImage out = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D d = out.createGraphics();
        d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        BufferedImage mid = new BufferedImage(px * 2, px * 2, BufferedImage.TYPE_INT_ARGB);   // two steps down keeps it crisp
        Graphics2D m = mid.createGraphics();
        m.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        m.drawImage(big, 0, 0, px * 2, px * 2, null);
        m.dispose();
        d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        d.drawImage(mid, 0, 0, px, px, null);
        d.dispose();
        return out;
    }

    /** Grass sides get their tinted overlay on top of the dirt-and-grass texture. */
    private static BufferedImage side(Option o, String name) {
        BufferedImage t = texture("blocks/" + name, 0);
        if (t == null || o.tintSide == 0 || !"grass_side".equals(name)) return o.tintSide != 0 && t != null ? texture("blocks/" + name, o.tintSide) : t;
        BufferedImage over = texture("blocks/grass_side_overlay", o.tintSide);
        if (over == null) return t;
        BufferedImage c = new BufferedImage(t.getWidth(), t.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = c.createGraphics();
        g.drawImage(t, 0, 0, null);
        g.drawImage(over, 0, 0, t.getWidth(), t.getHeight(), null);
        g.dispose();
        return c;
    }

    private static void face(Graphics2D g, BufferedImage tex, Color base, AffineTransform at, float shade) {
        Path2D unit = new Path2D.Double();
        unit.moveTo(0, 0); unit.lineTo(16, 0); unit.lineTo(16, 16); unit.lineTo(0, 16); unit.closePath();
        Shape shape = at.createTransformedShape(unit);
        if (tex != null) {
            AffineTransform keep = g.getTransform();
            Shape clip = g.getClip();
            g.clip(shape);
            g.transform(at);
            g.drawImage(tex, 0, 0, 16, 16, null);
            g.setTransform(keep);
            g.setClip(clip);
        } else {
            g.setColor(base);
            g.fill(shape);
        }
        if (shade > 0) {
            g.setComposite(AlphaComposite.SrcAtop);
            g.setColor(new Color(0, 0, 0, Math.round(255 * shade)));
            g.fill(shape);
            g.setComposite(AlphaComposite.SrcOver);
        }
    }

    /** A texture from the client jar (first square frame of animated ones), optionally multiplied by a tint. */
    private static BufferedImage texture(String path, int tint) {
        String k = path + "#" + tint;
        BufferedImage t = TEX.get(k);
        if (t != null) return t;
        ZipFile z = zip();
        if (z == null) return null;
        try {
            ZipEntry e = z.getEntry("assets/minecraft/textures/" + path + ".png");
            if (e == null) return null;
            BufferedImage src;
            try (InputStream in = z.getInputStream(e)) { src = ImageIO.read(in); }
            if (src == null) return null;
            int n = src.getWidth();
            BufferedImage sq = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < n && y < src.getHeight(); y++)
                for (int x = 0; x < n; x++) {
                    int p = src.getRGB(x, y);
                    if (tint != 0) {
                        int r = ((p >> 16) & 255) * ((tint >> 16) & 255) / 255, gg = ((p >> 8) & 255) * ((tint >> 8) & 255) / 255, b = (p & 255) * (tint & 255) / 255;
                        p = (p & 0xFF000000) | (r << 16) | (gg << 8) | b;
                    }
                    sq.setRGB(x, y, p);
                }
            TEX.put(k, sq);
            return sq;
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * The icons are drawn from 1.8.9's own textures. Someone who only plays newer versions never downloads that jar, so
     * it is fetched here (Mojang's servers, 8 MB, checked), in the background; {@code done} runs when icons can be drawn.
     */
    static void fetchTextures(final Paths paths, final Runnable done) {
        if (zip() != null) return;
        Thread t = new Thread(() -> {
            for (int i = 0; i < 6 && zip() == null; i++) {
                try {
                    if (!clientJar.isFile()) {
                        VersionManifest.Entry e = VersionManifest.find(paths, Installer.MC_VERSION);
                        if (e == null) return;
                        Map<String, Object> client = Json.obj(Json.obj(Json.obj(Json.parse(Http.getString(e.url))).get("downloads")).get("client"));
                        Http.download(Json.str(client.get("url")), clientJar, Json.str(client.get("sha1")));
                    }
                } catch (Exception offline) {
                    try { Thread.sleep(20_000L << Math.min(i, 3)); } catch (InterruptedException stop) { return; }
                }
            }
            if (zip() != null) javax.swing.SwingUtilities.invokeLater(done);
        }, "icon-textures");
        t.setDaemon(true);
        t.start();
    }

    private static ZipFile zip() {
        if (zip != null) return zip;
        if (clientJar == null || !clientJar.isFile()) return null;
        synchronized (InstanceIcons.class) {
            if (zip == null && (!zipTried || clientJar.isFile())) {
                zipTried = true;
                try { zip = new ZipFile(clientJar); } catch (Exception ignored) {}
            }
        }
        return zip;
    }
}
