package com.sunclient.cosmetic;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a walking pet goes. Its owner leaves crumbs on the ground they walk; the pet glides along them a little way
 * behind, speeding up and slowing down softly, so it never walks and stops from block to block and can't step off a
 * bridge. When the owner's block touches no other block (in the 8 directions around it) the pet comes to the owner's
 * feet. When the owner stops, a pet that would stand in their legs steps out beside them. The same file is used by
 * every version.
 */
final class PetPath {
    /** What the path needs to know about the world. */
    interface World {
        /** Something solid right under the feet of a pet standing at (x, y, z). */
        boolean floor(double x, double y, double z);
        /** Room for the pet at (x, y, z). */
        boolean free(double x, double y, double z);
    }

    private static final double FAR = 14, BEHIND = 1.2, BESIDE = 1.15, FEET = 0.95, SPACING = 0.3, AHEAD = 0.8;

    static final class Node {
        final int bx, by, bz;
        final double x, y, z;
        final boolean swim;
        Node(int bx, int by, int bz, double x, double y, double z, boolean swim) {
            this.bx = bx; this.by = by; this.bz = bz; this.x = x; this.y = y; this.z = z; this.swim = swim;
        }
    }

    /** Crumbs the pet still has to walk over, the next one first. */
    final List<Node> trail = new ArrayList<Node>();
    double x, y, z;
    /** Heading of the last move (only meaningful while {@link #moving}). */
    double dirX, dirZ;
    /** snapped = it was put somewhere else this tick, so don't draw the way there. */
    boolean moving, hopping, snapped;
    /** Where the owner's body faces (degrees). */
    float ownerYaw;
    float hopT;

    private double speed;
    private double ox, oy, oz, groundY, carryX, carryZ;
    private boolean hasGround, started, carried, swimming, lone;
    private int still, age;
    private Node last, side, loneAt;
    // the piece of the way it is on
    private Node to;
    private double fromX, fromY, fromZ, t, len, arc;
    private boolean commit, forced;

    /** One tick. {@code hold} = stay where you are (an emote is playing, or the owner has died). */
    void tick(World w, double ox, double oy, double oz, boolean onGround, boolean inWater, boolean hold) {
        snapped = moving = hopping = false;
        age++;
        still = sq(ox - this.ox) + sq(oz - this.oz) < 1e-4 && onGround ? still + 1 : 0;
        this.ox = ox; this.oy = oy; this.oz = oz;
        owner(w, onGround, inWater);
        double far = Math.sqrt(sq(ox - x) + sq(oy - y) + sq(oz - z));
        if (carried) { carry(w, onGround || inWater); return; }
        if (!started || far > FAR) {
            started = true;
            if (far > FAR) { startCarry(); carry(w, onGround || inWater); return; }
        }
        if (to == null && !swimming && !w.floor(x, y, z)) {       // nothing under it (any more): hop to where the owner stood
            Node n = null;
            for (Node c : trail) if (ok(w, c)) { n = c; break; }
            if (n == null && last != null && ok(w, last)) n = last;
            if (n == null) { startCarry(); carry(w, onGround || inWater); return; }
            while (!trail.isEmpty() && trail.get(0) != n) trail.remove(0);
            if (trail.isEmpty()) trail.add(n);
            side = null;
            start(w, n);
            commit = forced = true;
            if (arc == 0) arc = 0.4;
        }
        if (hold && !commit && !inFeet(x, z)) { speed = 0; return; }
        walk(w);
    }

    // ------------------------------------------------------------------ the owner's crumbs

    private void owner(World w, boolean onGround, boolean inWater) {
        if (inWater && !onGround) { add(floor(ox), floor(oy), floor(oz), ox, oy, oz, true); hasGround = false; return; }
        if (onGround) {
            groundY = oy; hasGround = true;
            crumb(w, oy);
        } else if (hasGround && Math.abs(oy - groundY) < 1.6) {
            crumb(w, groundY);                                      // jumping along: the pet stays on the ground
        }
    }

    /** A crumb where the owner is, moved in from the edge when they lean over it. */
    private void crumb(World w, double gy) {
        if (w.floor(ox, gy, oz) && w.floor(ox - 0.12, gy, oz - 0.12) && w.floor(ox + 0.12, gy, oz + 0.12)
                && w.floor(ox - 0.12, gy, oz + 0.12) && w.floor(ox + 0.12, gy, oz - 0.12)) {
            if (w.free(ox, gy + 0.01, oz)) { add(floor(ox), floor(gy - 0.01), floor(oz), ox, gy, oz, false); return; }
        }
        double[][] feet = {{0, 0}, {0.29, 0}, {-0.29, 0}, {0, 0.29}, {0, -0.29}, {0.29, 0.29}, {0.29, -0.29}, {-0.29, 0.29}, {-0.29, -0.29}};
        for (double[] f : feet) {
            int bx = floor(ox + f[0]), bz = floor(oz + f[1]);
            if (!w.floor(bx + 0.5, gy, bz + 0.5)) continue;
            double nx = inside(ox, bx), nz = inside(oz, bz);
            if (!w.free(nx, gy + 0.01, nz)) continue;
            add(bx, floor(gy - 0.01), bz, nx, gy, nz, false);
            return;
        }
    }

    private void add(int bx, int by, int bz, double nx, double ny, double nz, boolean swim) {
        if (last != null && last.swim == swim && Math.abs(last.y - ny) < (swim ? SPACING : 0.01) && sq(last.x - nx) + sq(last.z - nz) < SPACING * SPACING) return;
        last = new Node(bx, by, bz, nx, ny, nz, swim);
        trail.add(last);
        if (trail.size() > 160) trail.remove(0);
    }

    // ------------------------------------------------------------------ walking

    private void walk(World w) {
        if (still == 0) side = null;
        else if (still >= 3 && !commit && !lone(w)) {
            if (side != null && (inFeet(side.x, side.z) || !ok(w, side))) side = null;
            if (side == null && inFeet(x, z) && Math.abs(y - oy) < 1.2 && speed < 0.05 && (still < 6 || age % 10 == 0)) side = beside(w);
        }
        if (side != null) { trail.clear(); trail.add(side); if (to != side) to = null; }
        else if (!commit) shortcut(w);

        double left = remaining() - (side != null || lone(w) ? 0 : BEHIND);
        double want = Math.max(0, Math.min(0.8, left * 0.22));
        if (speed < 0.004 && left < (side != null || lone(w) ? 0.04 : 0.25)) want = 0;      // no shuffling on the spot
        speed += (want - speed) * 0.35;
        if (commit) speed = Math.max(speed, Math.max(0.11, len / (6 + 2 * Math.sqrt(Math.abs(to.y - fromY)))));
        else if (speed < 0.006 && want < 0.006) speed = 0;

        double budget = speed, sx = x, sz = z;
        for (int guard = 0; budget > 1e-6 && guard < 12 && !trail.isEmpty(); guard++) {
            if (to == null && side == null) longStep(w);
            Node n = trail.get(0);
            if (to != n) {
                start(w, n);
                // don't jump on top of the owner: wait on this side until they have moved on
                if (arc > 0 && !forced && side == null && !lone(w) && remaining() - len < BEHIND * 0.6) { to = null; commit = false; speed *= 0.5; break; }
            }
            double use = Math.min(budget, (1 - t) * len);
            t = len < 1e-6 ? 1 : t + use / len;
            budget -= use;
            if (t >= 1 - 1e-6) {
                x = n.x; y = n.y; z = n.z; swimming = n.swim;
                trail.remove(0); to = null; commit = forced = false;
                if (n == side) { budget = 0; trail.clear(); }
            } else {
                double dy = n.y - fromY;
                x = fromX + (n.x - fromX) * t;
                y = fromY + dy * (dy < -1.5 ? t * t : t) + arc * 4 * t * (1 - t);
                z = fromZ + (n.z - fromZ) * t;
            }
        }
        double mx = x - sx, mz = z - sz, m = Math.sqrt(mx * mx + mz * mz);
        moving = m > 0.004;
        if (moving) { dirX = mx / m; dirZ = mz / m; }
        hopping = to != null && arc > 0;
        hopT = (float) t;
    }

    /** Aims at the furthest crumb close by that it can walk to in a straight line: rounds corners, skips loops. */
    private void shortcut(World w) {
        for (int j = trail.size() - 1; j > 0; j--) {
            Node n = trail.get(j);
            double d = sq(n.x - x) + sq(n.z - z);
            if (d > AHEAD * AHEAD || Math.abs(n.y - y) > (n.swim ? 0.8 : 0.05) || n.swim != swimming) continue;
            if (!n.swim) {
                double mx = (n.x + x) / 2, mz = (n.z + z) / 2;
                if (!w.floor(mx, y, mz) || !w.free(mx, y + 0.01, mz) || !ok(w, n)) continue;
            }
            for (int k = 0; k < j; k++) trail.remove(0);
            to = null;
            return;
        }
        if (to != null) to = null;          // same crumb, measured again from here
    }

    /** Up or down a block: land a little way in, so the hop keeps the pace of the walk. */
    private void longStep(World w) {
        Node a = trail.get(0);
        if (a.swim || swimming || Math.abs(a.y - y) < 0.6) return;
        while (trail.size() > 1) {
            Node b = trail.get(1);
            if (b.swim || Math.abs(b.y - a.y) > 0.01 || sq(b.x - x) + sq(b.z - z) > 0.95 * 0.95 || !ok(w, b)) return;
            trail.remove(0);
        }
    }

    private void start(World w, Node n) {
        to = n; t = 0;
        fromX = x; fromY = y; fromZ = z;
        double dy = n.y - y, flat = Math.sqrt(sq(n.x - x) + sq(n.z - z));
        len = Math.max(0.02, flat + Math.abs(dy) * (Math.abs(dy) < 1.3 ? 0.12 : 0.5));
        boolean wet = n.swim || swimming;
        boolean gap = flat > 0.5 && !w.floor((n.x + x) / 2, Math.min(y, n.y), (n.z + z) / 2) && !w.floor((n.x + x) / 2, Math.max(y, n.y), (n.z + z) / 2);
        arc = wet ? 0 : dy > 0.6 ? 0.7 : dy < -0.6 ? 0.25 : gap ? 0.3 + flat * 0.15 : 0;
        commit = !wet && (arc > 0 || Math.abs(dy) > 0.05);
        forced = false;
    }

    /** How far it is along the crumbs to the owner. */
    private double remaining() {
        double d = 0, cx = x, cz = z, cy = y;
        for (Node n : trail) {
            d += Math.sqrt(sq(n.x - cx) + sq(n.z - cz)) + Math.abs(n.y - cy) * (Math.abs(n.y - cy) < 1.3 ? 0.12 : 0.5);
            cx = n.x; cz = n.z; cy = n.y;
        }
        // the last bit has no crumb yet (it makes the distance grow evenly instead of in steps)
        if (side == null && !lone && !trail.isEmpty()) d += Math.min(1, Math.sqrt(sq(ox - cx) + sq(oz - cz)));
        return d;
    }

    private boolean inFeet(double px, double pz) { return sq(px - ox) + sq(pz - oz) < FEET * FEET; }

    /** A free spot next to the owner with ground under it: near the pet, rather at their side than in front. */
    private Node beside(World w) {
        Node best = null;
        double least = Double.MAX_VALUE, r = Math.toRadians(ownerYaw), fx = -Math.sin(r), fz = Math.cos(r);
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16, dx = Math.cos(a), dz = Math.sin(a), nx = ox + dx * BESIDE, nz = oz + dz * BESIDE;
            if (!w.free(nx, oy + 0.01, nz) || !w.free(ox + dx * 0.55, oy + 0.01, oz + dz * 0.55)) continue;
            boolean ground = w.floor(floor(nx) + 0.5, oy, floor(nz) + 0.5);
            for (int c = 0; c < 4 && ground; c++) ground = w.floor(nx + (c & 1) * 0.4 - 0.2, oy, nz + (c >> 1) * 0.4 - 0.2);
            if (!ground) continue;
            double front = dx * fx + dz * fz, cost = Math.sqrt(sq(nx - x) + sq(nz - z)) + sq(front + 0.25) * 1.5;
            if (cost < least) { least = cost; best = new Node(floor(nx), floor(oy - 0.01), floor(nz), nx, oy, nz, false); }
        }
        return best;
    }

    /** Is the block the owner stands on on its own? Looked up again now and then, blocks get placed. */
    private boolean lone(World w) {
        if (last == null || last.swim) return lone = false;
        if (loneAt == null || loneAt.bx != last.bx || loneAt.by != last.by || loneAt.bz != last.bz || age % 10 == 0 && loneAge != age) {
            loneAt = last; loneAge = age;
            lone = alone(w, last);
        }
        return lone;
    }
    private int loneAge = -1;

    /** True when no block touches this one in the 8 directions (a step up or down still counts as touching). */
    static boolean alone(World w, Node n) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            for (int dy = -1; dy <= 1; dy++) if (w.floor(n.bx + dx + 0.5, n.y + dy, n.bz + dz + 0.5)) return false;
        }
        return true;
    }

    private static boolean ok(World w, Node n) { return n.swim || w.floor(n.x, n.y, n.z); }

    // ------------------------------------------------------------------ left behind, or the owner is in the air

    private void startCarry() {
        double r = Math.toRadians(ownerYaw);
        carryX = -Math.cos(r) * 0.95; carryZ = -Math.sin(r) * 0.95;
        carried = snapped = true;
    }

    /** Nothing to stand on (the owner flies or falls far away): float along beside them until they land. */
    private void carry(World w, boolean landed) {
        double r = Math.toRadians(ownerYaw);
        carryX += (-Math.cos(r) * 0.95 - carryX) * 0.15; carryZ += (-Math.sin(r) * 0.95 - carryZ) * 0.15;
        x = ox + carryX; y = oy; z = oz + carryZ;
        trail.clear(); to = null; side = null; commit = forced = false; speed = 0; swimming = false;
        if (landed && last != null && sq(last.x - ox) + sq(last.y - oy) + sq(last.z - oz) < 4) { carried = false; swimming = last.swim; }
    }

    private static double sq(double v) { return v * v; }

    /** Keeps the pet's feet well inside the block, however far over the edge the owner leans. */
    private static double inside(double v, int b) { return Math.max(b + 0.32, Math.min(b + 0.68, v)); }

    private static int floor(double v) { return (int) Math.floor(v); }
}
