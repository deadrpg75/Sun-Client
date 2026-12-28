package com.sunclient.util;

import com.sunclient.SunClient;
import com.sunclient.config.ClientSettings;
import com.sunclient.module.mods.Crosshair;
import com.sunclient.module.mods.CrosshairArt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.util.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Map;

/**
 * Finds every loaded resource pack that replaces the crosshair (the top-left 16x16 tile of
 * textures/gui/icons.png) and turns each one into a Sun library entry, so CrosshairPackPrompt can offer them. Packs that
 * only change hearts, hunger etc. are ignored: the tile is compared with the vanilla one from the game jar.
 * Each pack's crosshair is offered once (remembered in ClientSettings.crosshairPacksAsked).
 */
public final class PackCrosshair implements IResourceManagerReloadListener {
    /** A crosshair waiting to be offered: pack name, library entry, and the key that marks it as asked. */
    public static final class Found {
        public final String pack, key;
        public final Map<String, Object> entry;
        /** From the pack that actually supplies icons.png, i.e. the crosshair on screen right now. */
        public boolean inUse;
        Found(String pack, String key, Map<String, Object> entry) { this.pack = pack; this.key = key; this.entry = entry; }
    }

    private static volatile java.util.List<Found> pending;
    /** Every loaded pack's crosshair, answered or not (for the "+ Crosshair" buttons on the resource pack screen). */
    private static volatile java.util.List<Found> everything = new java.util.ArrayList<Found>();

    public static Found forPack(String packName) {
        String c = clean(packName);
        for (Found f : everything) if (f.pack.equals(c)) return f;
        return null;
    }

    /** True if this crosshair (same art and colour) is already in the Sun library. */
    public static boolean inLibrary(Found f) {
        for (Map<String, Object> e : SunClient.modules.crosshair.libraryEntries())
            if (String.valueOf(e.get("art")).equals(String.valueOf(f.entry.get("art")))
                    && String.valueOf(e.get("color")).equals(String.valueOf(f.entry.get("color")))) return true;
        return false;
    }

    /** Adds a pack's crosshair to the library and uses it. */
    public static void add(Found f) {
        if (inLibrary(f)) return;
        Crosshair ch = SunClient.modules.crosshair;
        ch.useFromLibrary(ch.addToLibrary(f.entry));
        ch.setEnabled(true);
        SunClient.config.save(SunClient.modules);
    }

    /** Crosshairs waiting to be offered, lowest pack first (the last one is what's on screen), or null. */
    public static java.util.List<Found> pending() { return pending; }

    /** The prompt was answered (either way): don't offer these crosshairs again. */
    public static void answered(java.util.List<Found> list) {
        if (list == null) return;
        if (pending == list) pending = null;
        ClientSettings s = ClientSettings.get();
        if (s.crosshairPacksAsked == null) s.crosshairPacksAsked = new java.util.ArrayList<String>();
        for (Found f : list) if (!s.crosshairPacksAsked.contains(f.key)) s.crosshairPacksAsked.add(f.key);
        s.save();
    }

    @Override
    public void onResourceManagerReload(IResourceManager rm) {
        try {
            everything = findAll(rm, false);
            java.util.List<Found> all = findAll(rm, true);
            pending = all.isEmpty() ? null : all;
        } catch (Throwable t) {
            pending = null;
            SunClient.LOG.debug("Crosshair pack check failed", t);
        }
    }

    /**
     * Every loaded pack whose icons.png has a non-vanilla crosshair, lowest pack first. The same crosshair in
     * two packs is offered once, and crosshairs already answered are skipped.
     */
    @SuppressWarnings("unchecked")
    private static java.util.List<Found> findAll(IResourceManager rm, boolean skipAsked) throws Exception {
        java.util.List<Found> out = new java.util.ArrayList<Found>();
        if (SunClient.modules == null || SunClient.modules.crosshair == null) return out;
        java.util.List<IResource> all;
        try {
            all = rm.getAllResources(new ResourceLocation("textures/gui/icons.png"));
        } catch (java.io.IOException none) {
            return out;
        }
        // which pack actually supplies icons.png (its crosshair is the one on screen), and from that which end of
        // getAllResources is the highest pack, so the list can be ordered lowest -> highest whatever the order
        String top = rm.getResource(new ResourceLocation("textures/gui/icons.png")).getResourcePackName();
        if (all.size() > 1 && top != null && top.equals(all.get(0).getResourcePackName())
                && !top.equals(all.get(all.size() - 1).getResourcePackName())) {
            all = new java.util.ArrayList<IResource>(all);
            java.util.Collections.reverse(all);
        }
        // highest first, so when two packs have the same crosshair the higher one is kept
        java.util.Set<String> seen = new java.util.HashSet<String>();
        for (int i = all.size() - 1; i >= 0; i--) {
            Found f = find(all.get(i), skipAsked);
            if (f == null || !seen.add(f.entry.get("art") + "|" + f.entry.get("color"))) continue;
            f.inUse = top != null && top.equals(all.get(i).getResourcePackName());
            out.add(0, f);                                    // keep the list lowest -> highest
        }
        return out;
    }

    private static Found find(IResource res, boolean skipAsked) throws Exception {
        Crosshair ch = SunClient.modules.crosshair;
        String pack = res.getResourcePackName();
        if (pack == null || pack.equalsIgnoreCase("default")) return null;            // vanilla
        BufferedImage img;
        InputStream in = res.getInputStream();
        try { img = ImageIO.read(in); } finally { in.close(); }
        BufferedImage vanilla;
        InputStream vin = Minecraft.class.getResourceAsStream("/assets/minecraft/textures/gui/icons.png");
        if (img == null || vin == null) return null;
        try { vanilla = ImageIO.read(vin); } finally { vin.close(); }

        int n = Math.max(1, img.getWidth() * 16 / 256);           // the tile scales with the sheet (HD packs)
        boolean[] mask = new boolean[n * n];
        boolean same = true;
        long r = 0, g = 0, b = 0, a = 0;
        int on = 0, minChannel = 255;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int p = img.getRGB(x, y);
                boolean px = (p >>> 24) > 100;
                mask[y * n + x] = px;
                int v = vanilla.getRGB(x * 16 / n, y * 16 / n);
                if (px != ((v >>> 24) > 100)) same = false;
                if (px) {
                    on++;
                    int pr = p >> 16 & 0xFF, pg = p >> 8 & 0xFF, pb = p & 0xFF;
                    r += pr; g += pg; b += pb; a += p >>> 24;
                    minChannel = Math.min(minChannel, Math.min(pr, Math.min(pg, pb)));
                }
            }
        }
        if (same || on == 0) return null;                              // crosshair unchanged (or removed)

        int grid = n <= 8 ? 8 : n <= 16 ? 16 : n <= 32 ? 32 : 64;
        CrosshairArt art = new CrosshairArt(n);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) art.set(x, y, mask[y * n + x]);
        if (grid != n) art = art.resized(grid);
        String key = clean(pack) + "#" + Integer.toHexString(art.encode().hashCode());
        java.util.List<String> asked = ClientSettings.get().crosshairPacksAsked;
        if (skipAsked && asked != null && asked.contains(key)) return null;

        // look: white crosshairs were drawn inverted by vanilla, coloured ones in their own colour
        boolean white = minChannel > 200;
        int color = 0xFF000000 | (int) (r / on) << 16 | (int) (g / on) << 8 | (int) (b / on);
        int sf = gameGuiScale();
        Map<String, Object> e = ch.snapshot();
        e.put("name", clean(pack));
        e.put("style", "Pixel art");
        e.put("art", art.encode());
        e.put("color", white ? 0xFFFFFFFF : color);
        e.put("opacity", (double) Math.max(10, Math.min(100, Math.round(a / (double) on / 2.55))));
        e.put("invert", white);
        e.put("outline", false);
        e.put("pixelSize", (double) Math.max(1, Math.min(6, Math.round(sf * 16f / grid))));
        return new Found(clean(pack), key, e);
    }

    /**
     * The GUI scale the pack's crosshair is drawn at in a world (its size is 16 GUI units), which can differ from
     * the menu we're on: with Retina "Menus only" the title screen is 2x but the game is 1x, and under Retina
     * Small/Normal/Large are one step bigger (MixinRetinaScaledResolution).
     */
    private static int gameGuiScale() {
        Minecraft mc = Minecraft.getMinecraft();
        int set = mc.gameSettings.guiScale;
        int now = new ScaledResolution(mc).getScaleFactor();
        if (Retina.halfWorld()) return now / 2;                     // the crosshair is counted in 1x pixels there
        if (set == 0) return now;                                   // Auto: as now
        boolean retinaInGame = Retina.enabled() && !ClientSettings.get().lowResWorld;
        return retinaInGame ? set + 1 : set;
    }

    /** "file/My Pack v2.zip" -> "My Pack v2", without colour codes. */
    static String clean(String pack) {
        String s = pack.replaceAll("§.", "");
        int slash = s.lastIndexOf('/');
        if (slash >= 0) s = s.substring(slash + 1);
        if (s.toLowerCase().endsWith(".zip")) s = s.substring(0, s.length() - 4);
        return s.trim().isEmpty() ? "Pack crosshair" : s.trim();
    }
}
