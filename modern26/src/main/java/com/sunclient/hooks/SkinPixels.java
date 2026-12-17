package com.sunclient.hooks;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 3D Skins: downloaded skins' pixels, copied as they're uploaded (26.4 doesn't keep them in memory). */
public final class SkinPixels {
    private SkinPixels() {}

    private static final Map<Identifier, int[][]> PIXELS = new ConcurrentHashMap<>();

    public static void put(Identifier id, NativeImage img) {
        if (id == null || img == null) return;
        int w = img.getWidth(), h = img.getHeight();
        if (w < 64 || w > 1024 || w % 64 != 0 || (h != w && h != w / 2)) return;
        int[][] px = new int[h][w];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y][x] = img.getPixel(x, y);
        if (PIXELS.size() > 256) PIXELS.clear();
        PIXELS.put(id, px);
    }

    public static int[][] get(Identifier id) { return id == null ? null : PIXELS.get(id); }
}
