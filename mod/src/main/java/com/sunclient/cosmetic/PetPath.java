package com.sunclient.cosmetic;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a walking pet goes. It remembers the last blocks its owner stood on and only ever moves from one of those to
 * the next, staying one block behind, so it can't step off a bridge. When the owner's block touches no other block
 * (in the 8 directions around it) the pet comes to the owner's feet. The same file is used by every version.
 */
final class PetPath {
    /** What the path needs to know about the world. */
    interface World {
        /** Something solid right under the feet of a pet standing at (x, y, z). */
        boolean floor(double x, double y, double z);
        /** Room for the pet at (x, y, z). */
        boolean free(double x, double y, double z);
    }

    static final int BLOCKS = 5;            // blocks remembered besides the one the owner is on
    private static final double FAR = 14;

    static final class Node {
        final int bx, by, bz;
        double x, y, z;
        final boolean swim;
        Node(int bx, int by, int bz, double x, double y, double z, boolean swim) {
            this.bx = bx; this.by = by; this.bz = bz; this.x = x; this.y = y; this.z = z; this.swim = swim;
        }
    }

    final List<Node> trail = new ArrayList<Node>();
    double x, y, z;
    /** Heading of the last move (only meaningful while {@link #moving}). */
    double dirX, dirZ;
    boolean moving, hopping, snapped;
    float hopT;
    private Node at, to;
    private double fromX, fromY, fromZ, t, len, arc, groundY;
    private boolean hasGround;

    /** One tick. {@code hold} = stay where you are (an emote is playing). */
    void tick(World w, double ox, double oy, double oz, boolean onGround, boolean inWater, boolean hold) {
        snapped = moving = hopping = false;
        owner(w, ox, oy, oz, onGround, inWater);
        double far = Math.sqrt((ox - x) * (ox - x) + (oy - y) * (oy - y) + (oz - z) * (oz - z));
        if (at == null || far > FAR) {
            if (far > FAR && trail.size() > 1) { Node last = trail.get(trail.size() - 1); trail.clear(); if (near(last, ox, oy, oz)) trail.add(last); }
            Node n = trail.isEmpty() ? null : trail.get(trail.size() - 1);
            if (n != null && near(n, ox, oy, oz)) snap(n); else carry(ox, oy, oz);
            return;
        }
        if (to == null && !ok(w, at)) {     // the block under the pet was broken
            Node n = goal(w);
            if (n != null) snap(n); else carry(ox, oy, oz);
            return;
        }
        if (!hold) walk(w);
    }

    /** Remembers the block the owner is on (or passes over in a jump). */
    private void owner(World w, double ox, double oy, double oz, boolean onGround, boolean inWater) {
        if (inWater && !onGround) { add(floor(ox), floor(oy), floor(oz), ox, oy, oz, true); hasGround = false; return; }
        if (onGround) {
            groundY = oy; hasGround = true;
            // sneaking over an edge: the middle of the player is past the block, so look under the corners too
            double[][] feet = {{0, 0}, {0.29, 0}, {-0.29, 0}, {0, 0.29}, {0, -0.29}, {0.29, 0.29}, {0.29, -0.29}, {-0.29, 0.29}, {-0.29, -0.29}};
            for (double[] f : feet) {
                int bx = floor(ox + f[0]), bz = floor(oz + f[1]);
                if (!w.floor(bx + 0.5, oy, bz + 0.5)) continue;
                add(bx, floor(oy - 0.01), bz, inside(ox, bx), oy, inside(oz, bz), false);
                return;
            }
        } else if (hasGround && Math.abs(oy - groundY) < 1.6) {
            int bx = floor(ox), bz = floor(oz);
            if (w.floor(bx + 0.5, groundY, bz + 0.5) && w.free(bx + 0.5, groundY + 0.01, bz + 0.5))
                add(bx, floor(groundY - 0.01), bz, inside(ox, bx), groundY, inside(oz, bz), false);
        }
    }

    private void add(int bx, int by, int bz, double nx, double ny, double nz, boolean swim) {
        if (!trail.isEmpty()) {
            Node l = trail.get(trail.size() - 1);
            if (l.bx == bx && l.by == by && l.bz == bz && l.swim == swim) return;
        }
        trail.add(new Node(bx, by, bz, nx, ny, nz, swim));
        while (trail.size() > BLOCKS + 1) trail.remove(0);
    }

    /** The block the pet wants to be on: one behind the owner, or the owner's own when that block stands alone. */
    Node goal(World w) {
        int n = trail.size();
        if (n == 0) return null;
        Node last = trail.get(n - 1);
        if (n == 1 || !last.swim && alone(w, last)) return last;
        Node prev = trail.get(n - 2);
        return ok(w, prev) ? prev : last;
    }

    /** True when no block touches this one in the 8 directions (a step up or down still counts as touching). */
    static boolean alone(World w, Node n) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            for (int dy = -1; dy <= 1; dy++) if (w.floor(n.bx + dx + 0.5, n.y + dy, n.bz + dz + 0.5)) return false;
        }
        return true;
    }

    private static boolean ok(World w, Node n) { return n.swim || w.floor(n.bx + 0.5, n.y, n.bz + 0.5); }

    private void walk(World w) {
        Node goal = goal(w);
        if (goal == null) return;
        double left = remaining(goal);
        double budget = Math.min(0.6, 0.1 + left * 0.11);
        for (int guard = 0; budget > 1e-6 && guard < 8; guard++) {
            if (to == null) {
                if (at == goal) return;
                Node n = next(w, goal);
                if (n == null) return;
                start(n);
                if (len > 9) { snap(n); return; }
            }
            double use = Math.min(budget, (1 - t) * len);
            t = len < 1e-6 ? 1 : t + use / len;
            budget -= use;
            if (t >= 1 - 1e-6) {
                x = to.x; y = to.y; z = to.z; at = to; to = null;
            } else {
                x = fromX + (to.x - fromX) * t;
                y = fromY + (to.y - fromY) * t + arc * 4 * t * (1 - t);
                z = fromZ + (to.z - fromZ) * t;
            }
            moving = true;
            hopping = to != null && arc > 0;
            hopT = (float) t;
        }
    }

    /** The next remembered block on the way to the goal. */
    private Node next(World w, Node goal) {
        int g = trail.indexOf(goal), i = trail.indexOf(at);
        if (i < 0) i = -1;                              // its block is no longer remembered: join at the oldest one
        int step = g > i ? 1 : -1;
        for (int k = i + step; k != g + step; k += step) if (ok(w, trail.get(k))) return trail.get(k);
        return goal;
    }

    private void start(Node n) {
        to = n; t = 0;
        fromX = x; fromY = y; fromZ = z;
        double dx = n.x - x, dy = n.y - y, dz = n.z - z, flat = Math.sqrt(dx * dx + dz * dz);
        len = Math.max(0.05, flat + Math.abs(dy) * 0.5);
        arc = n.swim ? 0 : flat > 2.1 ? 0.5 + flat * 0.12 : Math.abs(dy) > 0.6 ? 0.7 : 0;
        if (flat > 1e-3) { dirX = dx / flat; dirZ = dz / flat; }
    }

    private double remaining(Node goal) {
        double d = 0, cx = x, cz = z;
        int g = trail.indexOf(goal), i = trail.indexOf(to != null ? to : at);
        if (to != null) { d += Math.hypot(to.x - cx, to.z - cz); cx = to.x; cz = to.z; }
        if (i < 0) i = 0;
        for (int k = i, s = g > i ? 1 : -1; k != g; k += s) { Node n = trail.get(k + s); d += Math.hypot(n.x - cx, n.z - cz); cx = n.x; cz = n.z; }
        return d;
    }

    private void snap(Node n) { x = n.x; y = n.y; z = n.z; at = n; to = null; snapped = true; }

    /** Nothing to stand on (the owner flies or falls far away): stay at the owner's feet until they land. */
    private void carry(double ox, double oy, double oz) { x = ox; y = oy; z = oz; at = null; to = null; snapped = true; }

    private static boolean near(Node n, double ox, double oy, double oz) {
        return Math.abs(n.x - ox) < 2 && Math.abs(n.z - oz) < 2 && Math.abs(n.y - oy) < 2.5;
    }

    /** Keeps the pet's feet well inside the block, however far over the edge the owner leans. */
    private static double inside(double v, int b) { return Math.max(b + 0.32, Math.min(b + 0.68, v)); }

    private static int floor(double v) { return (int) Math.floor(v); }
}
