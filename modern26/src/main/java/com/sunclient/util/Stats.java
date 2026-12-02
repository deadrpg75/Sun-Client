package com.sunclient.util;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Combat numbers read from what the server already tells the client: clicks (CPS), hits you land (combo, reach),
 * totem pops. Nothing here changes what the client sends.
 */
public final class Stats {
    private Stats() {}

    private static final ArrayDeque<Long> LEFT = new ArrayDeque<>(), RIGHT = new ArrayDeque<>();

    public static void click(int button) {
        long now = System.currentTimeMillis();
        ArrayDeque<Long> q = button == 0 ? LEFT : button == 1 ? RIGHT : null;
        if (q == null) return;
        synchronized (q) { q.addLast(now); trim(q, now); }
    }

    public static int cps(int button) {
        ArrayDeque<Long> q = button == 0 ? LEFT : RIGHT;
        synchronized (q) { trim(q, System.currentTimeMillis()); return q.size(); }
    }

    private static void trim(ArrayDeque<Long> q, long now) {
        while (!q.isEmpty() && now - q.peekFirst() > 1000) q.pollFirst();
    }

    // ------------------------------------------------------------------ combo + reach

    public static int combo;
    public static long lastHit, lastHurt;
    public static double reach = -1;
    public static long reachAt;

    /** A damage event: {@code target} was hurt, caused by entity id {@code cause} (-1 = none). */
    public static void damage(int target, int cause) {
        Minecraft mc = Minecraft.getInstance();
        Player me = mc.player;
        if (me == null || mc.level == null) return;
        long now = System.currentTimeMillis();
        if (target == me.getId()) {
            if (cause != -1 && cause != me.getId()) { combo = 0; lastHurt = now; }
            return;
        }
        if (cause != me.getId()) return;
        Entity e = mc.level.getEntity(target);
        if (now - lastHit > 3000) combo = 0;
        combo++;
        lastHit = now;
        if (e != null) {
            reach = distance(me.getEyePosition(), e.getBoundingBox());
            reachAt = now;
        }
    }

    /** Combo resets after 3 seconds without a hit. */
    public static int combo() {
        if (System.currentTimeMillis() - lastHit > 3000) combo = 0;
        return combo;
    }

    private static double distance(Vec3 eye, AABB box) {
        double x = Math.max(box.minX, Math.min(eye.x, box.maxX)), y = Math.max(box.minY, Math.min(eye.y, box.maxY)),
                z = Math.max(box.minZ, Math.min(eye.z, box.maxZ));
        return eye.distanceTo(new Vec3(x, y, z));
    }

    // ------------------------------------------------------------------ totem pops

    public static final class Pop {
        public final String name;
        public int count;
        public long at;
        Pop(String name) { this.name = name; }
    }

    /** Pops this session by player name (most recent last). */
    public static final Map<String, Pop> POPS = new LinkedHashMap<>();

    /** Returns the new count for this entity. */
    public static int totemPop(Entity e) {
        String name = e.getName().getString();
        Pop p = POPS.remove(name);
        if (p == null) p = new Pop(name);
        p.count++;
        p.at = System.currentTimeMillis();
        POPS.put(name, p);
        while (POPS.size() > 12) POPS.remove(POPS.keySet().iterator().next());
        return p.count;
    }

    public static void died(Entity e) {
        // a death ends that player's pop streak (the tracker shows it once more, then forgets it)
        Pop p = POPS.get(e.getName().getString());
        if (p != null) p.at = Math.min(p.at, System.currentTimeMillis() - 25000);
    }

    public static List<Pop> recentPops(long withinMs) {
        long now = System.currentTimeMillis();
        List<Pop> out = new ArrayList<>();
        for (Pop p : POPS.values()) if (now - p.at < withinMs) out.add(p);
        return out;
    }

    public static void reset() {
        combo = 0;
        reach = -1;
        POPS.clear();
    }

    /** When the world was joined (session timer). */
    public static long joinedAt = System.currentTimeMillis();
}
