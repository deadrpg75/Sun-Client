package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Solar Sprint: run down three rail lanes through a blocky countryside. A / D (or arrows) switch lanes, Space / W
 * jumps oak fences, S slides under hanging beams, and TNT walls blow up when you run into them. Gold nuggets (Sun
 * coins) add to the score. It gets faster the longer you last. The same rules as the 1.8.9 minigame; the scene is
 * projected into the screen with plain quads, so it works on the 1.21.11 render pipeline.
 */
public class SolarSprint extends VortexScreen {
    private static final float LANE = 1.6f, START_SPEED = 9f, MAX_SPEED = 23f, JUMP = 8.5f, GRAVITY = 26f;
    private static final float CAM_Z = 5.6f, CAM_H = 3.1f, BOOM_TIME = 1.1f;
    private static final int FENCE = 0, BEAM = 1, TNT = 2, COIN = 3;

    private final Random rnd = new Random();
    private final List<float[]> things = new ArrayList<>();   // lane, z, kind, taken (0 = live, 1 = coin taken, 2 = blown up)
    private final List<float[]> trees = new ArrayList<>();    // x, z
    private final List<float[]> debris = new ArrayList<>();   // x, y, z, vx, vy, vz, spin, kind
    private int lane = 1, state, coins;                       // state: 0 ready, 1 running, 2 crashed
    private float laneX, y, vy, slide, speed = START_SPEED, run, distance, nextSpawn = 30, crashT;
    private boolean boom;                                     // a TNT blast is playing
    private float boomT, boomX, boomZ;
    private float camX, hy, focal;
    private long last = System.currentTimeMillis();

    public SolarSprint(Screen parent) {
        super(parent);
        reset();
    }

    private void reset() {
        things.clear(); trees.clear(); debris.clear();
        for (int i = 0; i < 26; i++) trees.add(new float[]{(rnd.nextBoolean() ? -1 : 1) * (5 + rnd.nextFloat() * 6), -i * 4.5f - rnd.nextFloat() * 3});
        lane = 1; laneX = 0; y = 0; vy = 0; slide = 0; speed = START_SPEED; distance = 0; coins = 0; state = 0;
        nextSpawn = 26; crashT = 0; boom = false; boomT = 0;
    }

    @Override protected void drawBackdrop() {}   // the sky is part of the scene

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) { back(); return; }
        if (state == 2) {
            if (boom && boomT < BOOM_TIME) return;     // let the blast play out first
            if (key == Keyboard.KEY_SPACE || key == Keyboard.KEY_R) reset();
            return;
        }
        if (state == 0 && (key == Keyboard.KEY_SPACE || key == Keyboard.KEY_W || key == Keyboard.KEY_UP)) { state = 1; return; }
        if (key == Keyboard.KEY_A || key == Keyboard.KEY_LEFT) lane = Math.max(0, lane - 1);
        if (key == Keyboard.KEY_D || key == Keyboard.KEY_RIGHT) lane = Math.min(2, lane + 1);
        if ((key == Keyboard.KEY_SPACE || key == Keyboard.KEY_W || key == Keyboard.KEY_UP) && y <= 0.001f) { vy = JUMP; slide = 0; }
        if (key == Keyboard.KEY_S || key == Keyboard.KEY_DOWN) { slide = 0.75f; if (y > 0) vy = -14; }
    }

    private void spawnRow(float z) {
        int kinds = rnd.nextInt(10);
        int free = rnd.nextInt(3);                     // always leave one lane passable
        for (int l = 0; l < 3; l++) {
            if (l == free && kinds < 8) {
                if (rnd.nextFloat() < 0.6f) for (int k = 0; k < 4; k++) things.add(new float[]{l, z - k * 1.4f, COIN, 0});
                continue;
            }
            float r = rnd.nextFloat();
            int kind = r < 0.4f ? FENCE : r < 0.7f ? BEAM : r < 0.92f ? TNT : COIN;
            things.add(new float[]{l, z, kind, 0});
        }
    }

    private void step(float dt) {
        if (state == 2) {
            crashT += dt;
            if (boom) {
                boomT += dt;
                for (float[] d : debris) {
                    d[0] += d[3] * dt; d[1] += d[4] * dt; d[2] += d[5] * dt;
                    d[4] -= 14 * dt;
                    if (d[1] < 0) { d[1] = 0; d[4] = -d[4] * 0.35f; d[3] *= 0.6f; d[5] *= 0.6f; }
                }
            }
            return;
        }
        laneX += ((lane - 1) * LANE - laneX) * Math.min(1, dt * 14);
        if (state != 1) { run += dt * 6; return; }
        speed = Math.min(MAX_SPEED, speed + dt * 0.18f);
        float dz = speed * dt;
        distance += dz;
        run += dt * speed * 1.3f;
        vy -= GRAVITY * dt;
        y = Math.max(0, y + vy * dt);
        if (y == 0 && vy < 0) vy = 0;
        slide = Math.max(0, slide - dt);
        for (float[] t : things) t[1] += dz;
        for (float[] t : trees) {
            t[1] += dz;
            if (t[1] > 8) { t[1] -= 26 * 4.5f; t[0] = (rnd.nextBoolean() ? -1 : 1) * (5 + rnd.nextFloat() * 6); }
        }
        nextSpawn -= dz;
        if (nextSpawn <= 0) { spawnRow(-60); nextSpawn = Math.max(9, 17 - speed * 0.35f) + rnd.nextFloat() * 6; }
        for (int i = things.size() - 1; i >= 0; i--) {
            float[] t = things.get(i);
            if (t[1] > 6) { things.remove(i); continue; }
            if ((int) t[0] != lane || Math.abs(t[1]) > 0.45f || t[3] != 0) continue;
            int kind = (int) t[2];
            if (kind == COIN) { t[3] = 1; coins++; continue; }
            if (kind == TNT) { t[3] = 2; explode(t[0], t[1]); return; }
            boolean hit = kind == FENCE && y < 0.95f || kind == BEAM && slide <= 0 && y < 1.6f;
            if (hit) crash();
        }
    }

    private void explode(float lane0, float z) {
        boomX = (lane0 - 1) * LANE;
        boomZ = z;
        boom = true;
        boomT = 0;
        debris.clear();
        for (int i = 0; i < 14; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, up = 0.4 + rnd.nextDouble() * 0.9;
            float sp = 5 + rnd.nextFloat() * 6;
            debris.add(new float[]{boomX, 0.5f, boomZ, (float) (Math.cos(a) * sp * 0.6), (float) (up * sp), (float) (Math.sin(a) * sp), rnd.nextFloat() * 10, i % 3});
        }
        crash();
    }

    private void crash() {
        state = 2;
        ClientSettings s = ClientSettings.get();
        if (score() > s.bestSprint) { s.bestSprint = score(); s.persist(); }
    }

    /** Test hooks (AutoTest): start running, and blow up a TNT block in the middle lane. */
    public void testStart() { state = 1; }
    public void testBlast() { explode(1, 0f); }

    private int score() { return (int) distance + coins * 10; }

    // ------------------------------------------------------------------ projection

    private float depth(float z) { return CAM_Z - Math.min(z, CAM_Z - 0.15f); }
    private float sx(float x, float z) { return width / 2f + (x - camX) * focal / depth(z); }
    private float sy(float yy, float z) { return hy + (CAM_H - yy) * focal / depth(z); }

    /** A flat quad given in world points (projected). */
    private void world(int color, float[]... p) {
        float[] q = new float[p.length * 2];
        for (int i = 0; i < p.length; i++) { q[i * 2] = sx(p[i][0], p[i][2]); q[i * 2 + 1] = sy(p[i][1], p[i][2]); }
        RenderUtil.quad(q[0], q[1], q[2], q[3], q[4], q[5], q[6], q[7], color);
    }

    /** An axis-aligned box: front (near) face, top and the side facing the camera. */
    private void box(float x0, float x1, float y0, float y1, float z0, float z1, int front, int top) {
        float zn = Math.min(z1, CAM_Z - 0.15f);
        world(top, p(x0, y1, z0), p(x1, y1, z0), p(x1, y1, zn), p(x0, y1, zn));
        if (camX < x0) world(shade(front, 0.72f), p(x0, y0, z0), p(x0, y0, zn), p(x0, y1, zn), p(x0, y1, z0));
        else if (camX > x1) world(shade(front, 0.72f), p(x1, y0, z0), p(x1, y0, zn), p(x1, y1, zn), p(x1, y1, z0));
        world(front, p(x0, y0, zn), p(x1, y0, zn), p(x1, y1, zn), p(x0, y1, zn));
    }

    private static float[] p(float x, float y, float z) { return new float[]{x, y, z}; }

    private static int shade(int c, float k) {
        int r = (int) (((c >> 16) & 255) * k), g = (int) (((c >> 8) & 255) * k), b = (int) ((c & 255) * k);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------------ drawing

    private void drawScene(float w, float h, float dt) {
        hy = h * 0.34f;
        focal = h * 0.9f;
        float shake = boom && boomT < 0.8f ? (float) Math.sin(boomT * 90) * 0.35f * (1 - boomT / 0.8f) : 0;
        camX = laneX * 0.55f + shake;

        RenderUtil.gradient(0, 0, w, hy + 1, 0xFF7FA8FF, 0xFFC6DCFF);
        RenderUtil.rect(0, hy, w, h - hy, 0xFF5E9C3A);   // grass fills the bottom

        float zn = CAM_Z - 0.15f, zf = -60;
        float off = distance % 1;
        // the track: gravel with dashed sleepers, plank edges and grass beyond
        world(0xFF9A8F7C, p(-2.6f, 0, zf), p(2.6f, 0, zf), p(2.6f, 0, zn), p(-2.6f, 0, zn));
        world(0xFF9C6B3A, p(-3.6f, 0, zf), p(-2.6f, 0, zf), p(-2.6f, 0, zn), p(-3.6f, 0, zn));
        world(0xFF9C6B3A, p(2.6f, 0, zf), p(3.6f, 0, zf), p(3.6f, 0, zn), p(2.6f, 0, zn));
        for (float z = zf + off; z < zn; z += 1f) {
            float za = Math.max(z, zf), zb = Math.min(z + 0.5f, zn);
            if (zb > za) world(0xFF857A69, p(-2.6f, 0.005f, za), p(2.6f, 0.005f, za), p(2.6f, 0.005f, zb), p(-2.6f, 0.005f, zb));
        }
        for (int l = 0; l < 3; l++) {
            float cx = (l - 1) * LANE;
            world(0xFF7A7A7A, p(cx - 0.06f, 0.01f, zf), p(cx + 0.06f, 0.01f, zf), p(cx + 0.06f, 0.01f, zn), p(cx - 0.06f, 0.01f, zn));
        }

        // everything standing up, drawn far to near
        List<float[]> order = new ArrayList<>();
        List<Runnable> draws = new ArrayList<>();
        for (float[] t : trees) {
            if (t[1] < zf || t[1] > zn - 1.6f) continue;
            final float tx = t[0], tz = t[1];
            draws.add(() -> {
                box(tx - 0.45f, tx + 0.45f, 0, 4, tz - 0.45f, tz + 0.45f, 0xFF6B4A2B, 0xFF8A6238);
                box(tx - 1.5f, tx + 1.5f, 3.2f, 5.2f, tz - 1.5f, tz + 1.5f, 0xFF4E9A3A, 0xFF6DBA50);
            });
            order.add(new float[]{tz + 1.5f, draws.size() - 1});
        }
        for (float[] t : things) {
            if (t[1] < zf + 2 || t[3] != 0 || t[1] > zn - 0.6f) continue;
            final float cx = (t[0] - 1) * LANE, z = t[1];
            final int kind = (int) t[2];
            draws.add(() -> drawThing(kind, cx, z));
            order.add(new float[]{z + 0.5f, draws.size() - 1});
        }
        draws.add(this::drawPlayer);
        order.add(new float[]{0.5f, draws.size() - 1});
        order.sort(Comparator.comparingDouble(a -> a[0]));
        for (float[] o : order) draws.get((int) o[1]).run();

        if (boom) drawBlast(w, h);
        if (boom && boomT < 0.35f) RenderUtil.rect(0, 0, w, h, ((int) (Math.max(0, 1 - boomT / 0.35f) * 200) << 24) | 0xFFF2B0);
    }

    private void drawThing(int kind, float cx, float z) {
        switch (kind) {
            case FENCE:
                box(cx - 0.5f, cx + 0.5f, 0.66f, 0.84f, z - 0.05f, z + 0.05f, 0xFFB88A4E, 0xFFD9A96A);
                box(cx - 0.5f, cx + 0.5f, 0.3f, 0.45f, z - 0.05f, z + 0.05f, 0xFFB88A4E, 0xFFD9A96A);
                box(cx - 0.45f, cx - 0.31f, 0, 1f, z - 0.5f, z + 0.5f, 0xFF8E6A3C, 0xFFD9A96A);
                box(cx + 0.31f, cx + 0.45f, 0, 1f, z - 0.5f, z + 0.5f, 0xFF8E6A3C, 0xFFD9A96A);
                break;
            case BEAM:
                box(cx - 0.6f, cx - 0.5f, 0, 1.6f, z - 0.5f, z + 0.5f, 0xFF8E6A3C, 0xFFD9A96A);
                box(cx + 0.5f, cx + 0.6f, 0, 1.6f, z - 0.5f, z + 0.5f, 0xFF8E6A3C, 0xFFD9A96A);
                box(cx - 0.6f, cx + 0.6f, 1.15f, 1.5f, z - 0.4f, z + 0.4f, 0xFF6B4E2E, 0xFF8E6A3C);
                break;
            case TNT:
                for (int k = 0; k < 2; k++) {
                    float b = k;
                    box(cx - 0.5f, cx + 0.5f, b, b + 1, z - 0.5f, z + 0.5f, 0xFFC8372D, 0xFFE9E2D0);
                    box(cx - 0.5f, cx + 0.5f, b + 0.4f, b + 0.6f, z + 0.49f, z + 0.5f, 0xFFF2EFE6, 0xFFF2EFE6);
                }
                break;
            default: {
                float c = (float) Math.cos(System.currentTimeMillis() / 300.0 + z), wdt = 0.22f * Math.abs(c) + 0.02f;
                int col = c > 0 ? 0xFFFFD54A : 0xFFE0B838;
                world(col, p(cx - wdt, 0.5f, z), p(cx + wdt, 0.5f, z), p(cx + wdt, 0.85f, z), p(cx - wdt, 0.85f, z));
                break;
            }
        }
    }

    /** You, running away from the camera. */
    private void drawPlayer() {
        if (boom && boomT >= 0.12f) return;               // the blast throws you out of sight
        float lx = laneX, hh = 1 - 0.4f * slide, bob = state == 1 ? (float) Math.abs(Math.sin(run)) * 0.05f : 0;
        float yy = y + bob;
        float swing = state == 2 ? 0 : (float) Math.sin(run) * 0.25f;
        float legTop = yy + 0.85f * hh;
        if (state == 2 && !boom) {                        // wiped out: arms up, tumbling aside
            lx += Math.min(1, crashT * 3) * 0.6f;
            yy = 0;
        }
        // legs, body, arms, head (feet at yy)
        box(lx - 0.28f, lx - 0.02f, yy, legTop, -0.12f + swing * 0.1f, 0.12f + swing * 0.1f, 0xFF2F3C8F, 0xFF3F4FA8);
        box(lx + 0.02f, lx + 0.28f, yy, legTop, -0.12f - swing * 0.1f, 0.12f - swing * 0.1f, 0xFF2F3C8F, 0xFF3F4FA8);
        float bodyTop = yy + 1.45f * hh;
        box(lx - 0.3f, lx + 0.3f, legTop, bodyTop, -0.2f, 0.2f, 0xFF34B5C6, 0xFF5CD0DE);
        float armTop = state == 2 && !boom ? bodyTop + 0.5f : bodyTop - 0.05f;
        box(lx - 0.44f, lx - 0.32f, legTop + 0.05f, armTop - 0.1f + swing * 0.1f, -0.1f, 0.1f, 0xFFE0B48A, 0xFFF0C8A0);
        box(lx + 0.32f, lx + 0.44f, legTop + 0.05f, armTop - 0.1f - swing * 0.1f, -0.1f, 0.1f, 0xFFE0B48A, 0xFFF0C8A0);
        float headTop = yy + 1.95f * hh;
        box(lx - 0.25f, lx + 0.25f, bodyTop, headTop, -0.25f, 0.25f, 0xFFE0B48A, 0xFF3B2A1A);
    }

    /** Fireball (lava and TNT cubes growing and fading), TNT debris and dust, drawn over the scene. */
    private void drawBlast(float w, float h) {
        float t = Math.min(1, boomT / BOOM_TIME);
        float grow = 0.6f + Math.min(boomT, 0.6f) * 4.5f;
        float cxp = sx(boomX, boomZ), cyp = sy(0.5f + grow * 0.25f, boomZ), r0 = grow * focal / depth(boomZ) * 0.5f;
        int[] cols = {0xFFFFD04A, 0xFFFF8A1F, 0xFFD8362B, 0xFFFF8A1F, 0xFFFFD04A, 0xFFC8372D};
        for (int i = 0; i < 6; i++) {
            float a = i * 1.05f + boomT * 1.5f;
            float rr = r0 * (0.5f + 0.4f * (1 - t)) * Math.max(0.15f, 1 - t * 0.6f);
            int c = cols[i];
            RenderUtil.circle(cxp + (float) Math.cos(a) * r0 * 0.5f, cyp + (float) Math.sin(a) * r0 * 0.3f, Math.max(2, rr), c);
        }
        RenderUtil.circle(cxp, cyp, Math.max(2, r0 * 0.55f * (1 - t * 0.5f)), 0xFFFFF2B0);
        for (float[] d : debris) {
            float ds = Math.max(3, 0.3f * focal / depth(d[2]));
            float px = sx(d[0], d[2]) - ds / 2, py = sy(d[1] + 0.2f, d[2]) - ds / 2;
            RenderUtil.rect(px, py, ds, ds, d[7] == 0 ? 0xFFC8372D : 0xFFE9E2D0);
        }
    }

    private void drawHud(float w, float h) {
        Text.draw(String.valueOf(score()), 14, 12, 16, Text.BOLD, Theme.INK_STRONG);
        Text.draw("☀ " + coins + "   " + (int) distance + " m   " + String.format("%.0f", speed * 3.6f) + " km/h",
                14, 36, 8, Text.SEMIBOLD, Theme.INK);
        Text.draw("Best " + ClientSettings.get().bestSprint, 14, 50, 8, Text.REGULAR, Theme.INK_SOFT);
        if (state == 0) {
            panel(w, h, "Solar Sprint", "A / D switch lanes, Space jumps fences, S slides under beams, dodge the TNT. Space to run!");
        } else if (state == 2 && (!boom || boomT >= BOOM_TIME)) {
            panel(w, h, "Wiped out!", "Score " + score() + "  (" + coins + " sun coins)   Space to run again, Esc to leave");
        }
    }

    private void panel(float w, float h, String title, String line) {
        float pw = Math.min(w - 40, Math.max(Text.width(title, 18, Text.BOLD), Text.width(line, 9, Text.REGULAR)) + 60), ph = 80;
        float x = w / 2f - pw / 2f, y0 = h * 0.22f;
        RenderUtil.roundedRect(x, y0, pw, ph, 12, 0xB8101418);
        RenderUtil.roundedOutline(x, y0, pw, ph, 12, 1, 0x40FFFFFF);
        Text.centered(title, w / 2f, y0 + 14, 18, Text.BOLD, Theme.INK_STRONG);
        Text.centered(line, w / 2f, y0 + 50, 9, Text.REGULAR, Theme.INK);
    }

    @Override
    protected void render(float pt) {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.05f, (now - last) / 1000f);
        last = now;
        step(dt);
        drawScene(width, height, dt);
        drawHud(width, height);
    }
}
