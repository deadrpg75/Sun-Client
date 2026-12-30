package com.sunclient.ui;

import com.sunclient.net.GameRoom;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Ghost Glide: Flappy Blocks with your party. Everyone flies the same pillars at the same time and sees the others
 * as ghosts; whoever is left flying last wins. The course speeds up the further you get.
 */
public class GhostGlide extends PartyGame {
    private static final float CEIL = 12, FLAP = 8.4f, GRAVITY = 24f, SPACING = 7.6f, GAP = 3.7f, START = 12;

    private long seed;
    private float y = 6, vy, dist, flapAnim, viewDist, tilt;
    private boolean crashed;
    private final HashMap<String, float[]> shown = new HashMap<>();

    public GhostGlide(Screen parent) { super(parent); }

    @Override String gameId() { return "glide"; }
    @Override String title() { return "Ghost Glide"; }
    @Override String track() { return "glide"; }
    @Override String rules() { return "Space / click flaps. Last one flying wins."; }

    @Override
    void newRound(long seed) {
        this.seed = seed;
        y = 6; vy = 0; dist = 0; flapAnim = 0; viewDist = 0; crashed = false;
    }

    private float gap(int i) {
        Random r = new Random(seed * 31 + i * 7919L);
        return GAP / 2 + 1.6f + r.nextFloat() * (CEIL - GAP - 3.2f);
    }

    private static float speed(float d) { return Math.min(9.5f, 5.0f + d * 0.006f); }

    @Override
    void gameKey(char c, int key) {
        if (key == Keyboard.KEY_SPACE || key == Keyboard.KEY_W || key == Keyboard.KEY_UP) flap();
        if ((key == Keyboard.KEY_Q || key == Keyboard.KEY_E) && phase == LOBBY) GameKit.nextWings(key == Keyboard.KEY_Q ? -1 : 1);
    }

    @Override
    void gameClick(int button) { if (button == 0) flap(); }

    private void flap() {
        if (phase != PLAYING) return;
        vy = FLAP;
        GameSound.play("flap", 0.35f, 1.7f);
        flapAnim = 1;
    }

    @Override
    void step(float dt) {
        flapAnim = Math.max(0, flapAnim - dt * 4);
        if (phase != PLAYING) return;
        vy -= GRAVITY * dt;
        y += vy * dt;
        int before = (int) score();
        dist += speed(dist) * dt;
        if ((int) score() > before) GameSound.play("pass", 0.45f, 1.35f);
        float py = y + 0.35f, r = 0.32f;
        if (py - r < 1 || py + r > CEIL) { crashed = true; out(); return; }
        int i = (int) Math.floor((dist - START) / SPACING);
        for (int k = Math.max(0, i - 1); k <= i + 1; k++) {
            float px = START + k * SPACING - dist;
            if (Math.abs(px + 0.5f) < 0.5f + r) {
                float g = gap(k), h = GAP / 2;
                if (py - r < g - h || py + r > g + h) { crashed = true; out(); return; }
            }
        }
    }

    @Override
    float score() { return Math.max(0, (float) Math.floor((dist - START - 1) / SPACING) + 1); }

    @Override
    void writeState(Map<String, Object> st) {
        st.put("d", dist);
        st.put("y", y);
        st.put("vy", vy);
    }

    @Override
    void drawScene(float dt) {
        float target = dist;
        if (phase == OUT || phase == FINISHED) {
            float best = -1;
            for (Ghost g : inRound()) if (g.alive) { float d = shownDist(g); if (d > best) best = d; }
            if (best >= 0) target = best;
        }
        viewDist = phase == PLAYING || phase == COUNTDOWN ? dist : ease(viewDist, target, dt, 4);
        GameKit.sky(width, height, viewDist * 0.05f);
        List<float[]> pillars = new ArrayList<>();
        if (round > 0) {
            int first = (int) Math.floor((viewDist - START - 14) / SPACING), last = (int) Math.ceil((viewDist - START + 26) / SPACING);
            for (int k = Math.max(0, first); k <= last; k++)
                pillars.add(new float[]{START + k * SPACING - viewDist, gap(k), 0, (int) ((seed >>> (k % 16 * 2)) & 3)});
        }
        FlappyBlocks.drawWorld(scene, width, height, viewDist, pillars, GAP, CEIL);
        float t = System.currentTimeMillis() / 1000f;
        PlayerSkin me = com.sunclient.util.Skins.mine();
        if (!crashed) {
            float want = phase == PLAYING ? Math.max(-30, Math.min(35, -vy * 3.5f)) : 0;
            tilt += (want - tilt) * Math.min(1, dt * 9);
            float bob = phase == LOBBY || phase == COUNTDOWN ? (float) Math.sin(t * 3) * 0.2f : 0;
            scene.player(GameKit.skin(me), GameKit.slim(me), dist - viewDist, y + FlappyBlocks.LIE + bob, 0, -90, 75 + tilt, -1, 0, GameKit.back(), 0.85f, flapAnim, 1);
        }
        for (Ghost g : ghosts.values()) {
            float gx, gy;
            if (g.round == round && round > 0) {
                if (!g.alive) continue;
                gx = shownDist(g) - viewDist;
                gy = shownY(g, dt);
            } else { gx = -1.5f - ghosts.size(); gy = 6 + (float) Math.sin(t * 3 + g.uid.hashCode()) * 0.2f; }
            if (gx < -14 || gx > 26) continue;
            float lean = Math.max(-30, Math.min(35, -GameRoom.f(g.st, "vy") * 3.5f));
            PlayerSkin s = skin(g.name);
            scene.player(GameKit.skin(s), GameKit.slim(s), gx, gy + FlappyBlocks.LIE, -0.6f, -90, 75 + lean, -1, 0, null, 0, 0, 0.45f);
        }
        scene.end();
        if (phase != LOBBY) {
            String sc = String.valueOf((int) score());
            Text.draw(sc, width / 2f - Text.width(sc, 26, Text.BOLD) / 2f, 18, 26, Text.BOLD, 0xFFFFFFFF);
        } else GameKit.wingPicker(this, height * 0.42f + 38);
    }

    private float shownDist(Ghost g) {
        float[] s = shown.get(g.uid);
        float d = GameRoom.f(g.st, "d");
        if (s == null) { s = new float[]{d, GameRoom.f(g.st, "y"), d, System.currentTimeMillis()}; shown.put(g.uid, s); }
        if (s[2] != d) { s[2] = d; s[3] = System.currentTimeMillis(); }
        float since = Math.min(0.4f, (System.currentTimeMillis() - s[3]) / 1000f);
        float want = d + (g.alive ? speed(d) * since : 0);
        s[0] = Math.abs(want - s[0]) > 6 ? want : s[0] + (want - s[0]) * 0.35f;
        return s[0];
    }

    private float shownY(Ghost g, float dt) {
        float[] s = shown.get(g.uid);
        float want = GameRoom.f(g.st, "y");
        if (s == null) return want;
        s[1] = ease(s[1], want, dt, 14);
        return s[1];
    }
}
