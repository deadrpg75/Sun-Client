package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Flappy Blocks, side on: fly a little sun between pillars of real block textures. Space / W / Up / click flaps.
 * Four difficulties (wider or narrower gaps, faster or slower); 25 pillars on Insane unlocks the Phoenix Wings (cosmetic).
 */
public class FlappyBlocks extends SunScreen {
    public static final String[] LEVELS = {"Easy", "Normal", "Hard", "Insane"};
    static final int WIN_SCORE = 25;
    private static final float[] SPEED = {4.2f, 5.2f, 6.3f, 7.4f}, GAP = {4.6f, 3.9f, 3.3f, 2.85f}, SPACING = {8.5f, 7.8f, 7.2f, 6.6f};
    private static final float CEIL = 12, FLAP = 8.4f, GRAVITY = 24f;
    private static final int[][] STYLES = {{SprintArt.PLANKS, SprintArt.LOG}, {SprintArt.GRAVEL, SprintArt.PLANKS}, {SprintArt.LOG, SprintArt.LEAVES}, {SprintArt.TNT, SprintArt.TNT_TOP}};

    private final int level;
    private final Random rnd = new Random();
    private final List<float[]> pillars = new ArrayList<>();   // x, gapCentre, passed(0/1), style
    private final SprintArt art = new SprintArt();
    private float y = 6, vy, tilt, travelled, flapAnim;
    private long deadAt = -1, last = System.currentTimeMillis();
    private int score, state;                                  // 0 ready, 1 flying, 2 crashed
    private boolean won;

    public FlappyBlocks(Screen parent, int level) { super(parent); this.level = Math.max(0, Math.min(3, level)); reset(); }

    private void reset() {
        pillars.clear();
        for (int i = 0; i < 6; i++) pillars.add(newPillar(10 + i * SPACING[level]));
        y = 6; vy = 0; tilt = 0; travelled = 0; score = 0; state = 0; deadAt = -1; won = false;
    }

    private float[] newPillar(float x) {
        float g = GAP[level];
        return new float[]{x, g / 2 + 1.6f + rnd.nextFloat() * (CEIL - g - 3.2f), 0, rnd.nextInt(STYLES.length)};
    }

    @Override protected void drawBackdrop() {}

    @Override
    public void removed() { GameSound.close(); super.removed(); }

    @Override
    protected void keyTyped(char c, int key) {
        if (GameSound.key(key)) return;
        if (key == Keyboard.KEY_ESCAPE) { back(); return; }
        if (key == Keyboard.KEY_SPACE || key == Keyboard.KEY_W || key == Keyboard.KEY_UP) flap();
        if (key == Keyboard.KEY_R && state == 2) reset();
    }

    @Override
    protected void onEmptyClick(int mouseX, int mouseY, int button) { if (button == 0) flap(); }

    /** Test hook (AutoTest). */
    public void testFlap() { flap(); }

    private void flap() {
        if (state == 2) { if (System.currentTimeMillis() - deadAt > 600) reset(); return; }
        if (state == 0) GameSound.play("start", 0.5f, 1f);
        state = 1;
        GameSound.play("flap", 0.35f, 1.7f + rnd.nextFloat() * 0.2f);
        vy = FLAP;
        flapAnim = 1;
    }

    private void step(float dt) {
        flapAnim = Math.max(0, flapAnim - dt * 4);
        float want = state == 1 ? Math.max(-30, Math.min(35, -vy * 3.5f)) : state == 2 ? 70 : 0;
        tilt += (want - tilt) * Math.min(1, dt * 9);
        if (state == 2) { if (y > 1.4f) { vy -= GRAVITY * dt; y = Math.max(1.4f, y + vy * dt); } return; }
        if (state != 1) return;
        vy -= GRAVITY * dt;
        y += vy * dt;
        float sp = SPEED[level] + score * 0.04f;
        travelled += sp * dt;
        for (float[] p : pillars) p[0] -= sp * dt;
        if (pillars.get(0)[0] < -12) { pillars.remove(0); pillars.add(newPillar(pillars.get(pillars.size() - 1)[0] + SPACING[level])); }
        float py = y + 0.35f, r = 0.32f;
        if (py - r < 1 || py + r > CEIL) crash();
        for (float[] p : pillars) {
            if (Math.abs(p[0] + 0.5f) < 0.5f + r) {
                float g = GAP[level] / 2;
                if (py - r < p[1] - g || py + r > p[1] + g) crash();
            }
            if (p[2] == 0 && p[0] + 1 < -r) {
                p[2] = 1;
                score++;
                GameSound.play("pass", 0.45f, score % 5 == 0 ? 1.8f : 1.35f);
                if (level == 3 && score >= WIN_SCORE && !won) win();
            }
        }
    }

    private void crash() {
        if (state != 1) return;
        state = 2;
        deadAt = System.currentTimeMillis();
        GameSound.play("hit", 0.8f, 1f);
        GameSound.play("fall", 0.6f, 1f);
        ClientSettings s = ClientSettings.get();
        if (s.bestFlappy == null || s.bestFlappy.length < 4) s.bestFlappy = new int[4];
        if (score > s.bestFlappy[level]) { s.bestFlappy[level] = score; s.persist(); }
    }

    private void win() {
        won = true;
        GameSound.play("win", 0.8f, 1f);
        ClientSettings.get().unlock("wings:phoenix");
    }

    @Override
    protected void render(float pt) {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.05f, (now - last) / 1000f);
        last = now;
        GameSound.music("flap");
        step(dt);
        float w = width, h = height;
        boolean day = Theme.LIGHT;
        int haze = day ? 0xFFCFE2FF : 0xFFEFA184;
        art.begin(w, h, 0, haze);
        // sky, square sun, drifting clouds
        RenderUtil.gradient(0, 0, w, h, day ? 0xFF6E9BFF : 0xFF27306B, haze);
        float s = h * 0.09f;
        art.flat(w * 0.78f - s / 2, h * 0.18f - s / 2, s, s, day ? 0xFFFFF6C8 : 0xFFFFE9C4);
        float cell = Math.max(5, h / 44);
        for (int i = 0; i < 8; i++) {
            float cx = ((i * 233 - travelled * 6 * (1 + i % 3)) % (w + 200) + w + 200) % (w + 200) - 120, cy = h * (0.08f + (i % 4) * 0.12f);
            for (int k = 0, len = 4 + i * 7 % 6; k < len; k++) {
                int up = (k * 3 + i) % 3 == 0 ? 1 : 0;
                art.flat(cx + k * cell, cy - up * cell, cell, cell * (1 + up), day ? 0xD8FFFFFF : 0x70E8C8D8);
            }
        }
        // world units → screen: CEIL + 1 blocks fill the height, you sit at a quarter of the width
        float u = h / (CEIL + 1.5f), ox = w * 0.28f, ground = h - u * 1.2f;
        float off = travelled % 1;
        for (int x = -1; x * u < w + u; x++) {
            float sx = x * u - off * u;
            art.icon(SprintArt.GRASS, sx, ground - u * 0.1f, u);
            art.flat(sx, ground + u * 0.9f, u, h, day ? 0xFF7A5634 : 0xFF4A3320);
        }
        float g = GAP[level] / 2;
        for (float[] p : pillars) {
            float sx = ox + p[0] * u;
            if (sx < -u || sx > w + u) continue;
            int[] st = STYLES[(int) p[3]];
            for (int yy = 1; yy < CEIL; yy++) {
                if (yy + 1 > p[1] - g && yy < p[1] + g) continue;
                boolean cap = yy + 1 <= p[1] - g && yy + 2 > p[1] - g || yy >= p[1] + g && yy - 1 < p[1] + g;
                art.icon(cap ? st[1] : st[0], sx, ground - yy * u + u * 0.9f - u, u);
            }
        }
        art.flush();
        // you: a little sun with wings
        float bob = state == 0 ? (float) Math.sin(now / 330.0) * 0.2f : 0;
        float px = ox - u * 0.35f, py = ground - (y + 0.35f + bob) * u + u * 0.9f - u * 0.35f, ps = u * 0.7f;
        RenderUtil.push();
        RenderUtil.translate(px + ps / 2, py + ps / 2);
        RenderUtil.rotate(tilt);
        float wing = (float) Math.sin(flapAnim * Math.PI) * ps * 0.35f;
        RenderUtil.roundedRect(-ps * 0.95f, -ps * 0.2f - wing, ps * 0.5f, ps * 0.32f, ps * 0.12f, 0xFFF4F0E6);
        RenderUtil.roundedRect(ps * 0.45f, -ps * 0.2f - wing, ps * 0.5f, ps * 0.32f, ps * 0.12f, 0xFFF4F0E6);
        RenderUtil.rect(-ps / 2, -ps / 2, ps, ps, state == 2 ? 0xFFB0603A : 0xFFFFC23A);
        RenderUtil.rect(-ps / 2, ps * 0.2f, ps, ps * 0.3f, state == 2 ? 0xFF8A4A2C : 0xFFF09A2E);
        RenderUtil.rect(ps * 0.12f, -ps * 0.22f, ps * 0.14f, ps * 0.14f, 0xFF2A2A2A);
        RenderUtil.pop();

        // HUD
        String sc = String.valueOf(score);
        Text.draw(sc, w / 2f - Text.width(sc, 26, Text.BOLD) / 2f, 18, 26, Text.BOLD, 0xFFFFFFFF);
        Text.draw("Flappy Blocks  ·  " + LEVELS[level] + (level == 3 ? "  ·  " + WIN_SCORE + " to win the Phoenix Wings" : ""), 14, 12, 8, Text.SEMIBOLD, 0xFFFFFFFF);
        int[] best = ClientSettings.get().bestFlappy;
        Text.draw("Best " + (best == null || best.length < 4 ? 0 : best[level]), 14, 26, 7, Text.REGULAR, 0xFFE4E8EE);
        if (state == 0) banner("Press Space to fly", "Space, W or click flaps. Esc to leave.");
        if (state == 2) banner(won ? "You won the Phoenix Wings!" : "Crashed!", "Score " + score + "   ·   Space to try again, Esc to leave");
        if (won && state == 1) Text.draw("Phoenix Wings unlocked! Keep going.", w / 2f - Text.width("Phoenix Wings unlocked! Keep going.", 8, Text.SEMIBOLD) / 2f, 54, 8, Text.SEMIBOLD, 0xFFFFD54A);
    }

    private void banner(String title, String sub) {
        float bw = Math.max(Text.width(title, 14, Text.BOLD), Text.width(sub, 8, Text.REGULAR)) + 40, bh = 56;
        float bx = (width - bw) / 2f, by = height * 0.42f - bh / 2f;
        RenderUtil.roundedRect(bx, by, bw, bh, 12, 0xC0101418);
        Text.draw(title, width / 2f - Text.width(title, 14, Text.BOLD) / 2f, by + 12, 14, Text.BOLD, 0xFFFFFFFF);
        Text.draw(sub, width / 2f - Text.width(sub, 8, Text.REGULAR) / 2f, by + 34, 8, Text.REGULAR, 0xFFD4DAE0);
    }
}
