package com.vortexclient.module.mods;

/** An N x N on/off pixel drawing for the crosshair, stored as "N:hex". */
public final class CrosshairArt {
    public static final String[] PRESETS = {"Classic cross", "Dot", "Small plus", "Circle", "Ring + dot", "Square", "X", "Chevron", "Diamond", "Empty"};
    public final int size;
    private final boolean[] px;

    public CrosshairArt(int size) {
        this.size = size;
        this.px = new boolean[size * size];
    }

    public boolean get(int x, int y) { return x >= 0 && y >= 0 && x < size && y < size && px[y * size + x]; }

    public void set(int x, int y, boolean on) { if (x >= 0 && y >= 0 && x < size && y < size) px[y * size + x] = on; }

    public void clear() { java.util.Arrays.fill(px, false); }

    /** The same drawing at another grid size (nearest neighbour). */
    public CrosshairArt resized(int n) {
        CrosshairArt out = new CrosshairArt(n);
        for (int y = 0; y < n; y++)
            for (int x = 0; x < n; x++)
                out.set(x, y, get(x * size / n, y * size / n));
        return out;
    }

    public String encode() {
        StringBuilder b = new StringBuilder().append(size).append(':');
        for (int i = 0; i < px.length; i += 4) {
            int v = 0;
            for (int k = 0; k < 4; k++) if (i + k < px.length && px[i + k]) v |= 8 >> k;
            b.append(Integer.toHexString(v));
        }
        return b.toString();
    }

    public static CrosshairArt decode(String s) {
        try {
            int colon = s.indexOf(':');
            int n = Integer.parseInt(s.substring(0, colon));
            CrosshairArt a = new CrosshairArt(n);
            String hex = s.substring(colon + 1);
            for (int i = 0; i < hex.length(); i++) {
                int v = Character.digit(hex.charAt(i), 16);
                for (int k = 0; k < 4; k++) if ((v & (8 >> k)) != 0 && i * 4 + k < a.px.length) a.px[i * 4 + k] = true;
            }
            return a;
        } catch (Exception e) {
            return preset("Classic cross", 16);
        }
    }

    /** Built-in designs, drawn for any grid size. */
    public static CrosshairArt preset(String name, int n) {
        CrosshairArt a = new CrosshairArt(n);
        double c = (n - 1) / 2.0, s = n / 16.0;   // centre, and 1 "unit" at 16x16
        int t = Math.max(1, (int) Math.round(s));  // line thickness
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                double dx = x - c, dy = y - c, ax = Math.abs(dx), ay = Math.abs(dy), r = Math.sqrt(dx * dx + dy * dy);
                boolean on;
                if ("Classic cross".equals(name)) on = (ax < t && ay > 1.5 * s && ay < 7.5 * s) || (ay < t && ax > 1.5 * s && ax < 7.5 * s);
                else if ("Dot".equals(name)) on = r < 1.6 * s;
                else if ("Small plus".equals(name)) on = (ax < t && ay < 3.5 * s) || (ay < t && ax < 3.5 * s);
                else if ("Circle".equals(name)) on = Math.abs(r - 5 * s) < 0.75 * s + 0.25;
                else if ("Ring + dot".equals(name)) on = Math.abs(r - 5.5 * s) < 0.7 * s + 0.25 || r < 1.2 * s;
                else if ("Square".equals(name)) on = Math.max(ax, ay) > 4.5 * s && Math.max(ax, ay) < 4.5 * s + t + 0.01;
                else if ("X".equals(name)) on = Math.abs(ax - ay) < t * 0.8 && r > 2 * s && r < 9 * s;
                else if ("Chevron".equals(name)) on = dy > 0 && dy < 6 * s && Math.abs(ax - dy) < t * 0.8;
                else if ("Diamond".equals(name)) on = Math.abs(ax + ay - 5 * s) < t * 0.8;
                else on = false;
                a.set(x, y, on);
            }
        }
        return a;
    }
}
