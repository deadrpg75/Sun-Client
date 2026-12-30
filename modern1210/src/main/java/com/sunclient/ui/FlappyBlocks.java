package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Flappy Blocks, as on 1.8.9: glide with your elytra (or wings you own) between pillars of real blocks, side on.
 * Space / W / Up / click flaps, Q / E change your wings before you start. Four difficulties; 25 pillars on Insane
 * unlocks the Phoenix Wings.
 */
public class FlappyBlocks extends SunScreen {
    public static final String[] LEVELS = {"Easy", "Normal", "Hard", "Insane"};
    static final int WIN_SCORE = 25;
    private static final float[] SPEED = {4.2f, 5.2f, 6.3f, 7.4f}, GAP = {4.6f, 3.9f, 3.3f, 2.85f}, SPACING = {8.5f, 7.8f, 7.2f, 6.6f};
    private static final float CEIL = 12, FLAP = 8.4f, GRAVITY = 24f;
    /** Lying flat, the body's middle sits 0.9 above the feet; this brings it down onto the hitbox. */
    static final float LIE = -0.55f;
    /** Pillar block, cap block. */
    static final int[][] STYLES = {{Scene3D.STONE_BRICKS, Scene3D.STONE_BRICKS}, {Scene3D.QUARTZ, Scene3D.QUARTZ},
            {Scene3D.OBSIDIAN, Scene3D.END_STONE}, {Scene3D.WOOL + 6, Scene3D.PLANKS}};

    private final int level;
    private final Random rnd = new Random();
    private final List<float[]> pillars = new ArrayList<>();   // x, gapCentre, passed(0/1), style
    private final Scene3D scene = new Scene3D();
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
        if ((key == Keyboard.KEY_Q || key == Keyboard.KEY_E) && state == 0) GameKit.nextWings(key == Keyboard.KEY_Q ? -1 : 1);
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
        float want = state == 1 ? Math.max(-30, Math.min(35, -vy * 3.5f)) : state == 2 ? tilt : 0;
        tilt += (want - tilt) * Math.min(1, dt * 9);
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
        GameKit.sky(width, height, travelled * 0.05f);
        drawWorld(scene, width, height, travelled, pillars, GAP[level], CEIL);
        float t = now / 1000f;
        net.minecraft.world.entity.player.PlayerSkin me = com.sunclient.util.Skins.mine();
        scene.player(GameKit.skin(me), GameKit.slim(me), 0, y + LIE + (state == 0 ? (float) Math.sin(t * 3) * 0.2f : 0), 0, -90, 75 + tilt, -1, 0,
                GameKit.back(), state == 2 ? 0.2f : 0.85f, flapAnim, 1);
        scene.end();

        String sc = String.valueOf(score);
        Text.draw(sc, width / 2f - Text.width(sc, 26, Text.BOLD) / 2f, 18, 26, Text.BOLD, 0xFFFFFFFF);
        Text.draw("Flappy Blocks  ·  " + LEVELS[level] + (level == 3 ? "  ·  " + WIN_SCORE + " to win the Phoenix Wings" : ""), 14, 12, 8, Text.SEMIBOLD, 0xFFFFFFFF);
        int[] best = ClientSettings.get().bestFlappy;
        Text.draw("Best " + (best == null || best.length < 4 ? 0 : best[level]), 14, 26, 7, Text.REGULAR, 0xFFE4E8EE);
        if (state == 0) { GameKit.banner(this, "Press Space to fly", "Space, W or click flaps your wings. Esc to leave."); GameKit.wingPicker(this, height * 0.42f + 38); }
        if (state == 2) GameKit.banner(this, won ? "You won the Phoenix Wings!" : "Crashed!", "Score " + score + "   ·   Space to try again, Esc to leave");
        if (won && state == 1) Text.draw("Phoenix Wings unlocked! Keep going.", width / 2f - Text.width("Phoenix Wings unlocked! Keep going.", 8, Text.SEMIBOLD) / 2f, 54, 8, Text.SEMIBOLD, 0xFFFFD54A);
        GameSound.buttons(this);
    }

    /**
     * The course seen from the side, as on 1.8.9: grass scrolling under you and the pillars ({x, gap centre, -, style}),
     * camera a little to the right and back. The player still has to be added before {@link Scene3D#end()}.
     */
    static void drawWorld(Scene3D scene, float w, float h, float travelled, List<float[]> pillars, float gap, float ceil) {
        scene.begin(w, h, 48, 4.5f, 6.2f, 15.5f, 0, 0);
        float off = travelled % 1;
        for (int x = -16; x <= 26; x++) {
            scene.grass(x - off, 0, -0.5f, 1f);
            scene.grass(x - off, 0, -1.5f, 0.9f);
            scene.block(Scene3D.DIRT, x - off, -1, -0.5f, 0.85f);
        }
        float g = gap / 2;
        for (float[] p : pillars) {
            if (p[0] < -14 || p[0] > 26) continue;
            int[] st = STYLES[(int) p[3] % STYLES.length];
            for (int yy = 1; yy < ceil; yy++) {
                if (yy + 1 > p[1] - g && yy < p[1] + g) continue;
                boolean cap = yy + 1 <= p[1] - g && yy + 2 > p[1] - g || yy >= p[1] + g && yy - 1 < p[1] + g;
                int b = cap ? st[1] : st[0];
                scene.block(b == Scene3D.QUARTZ ? Scene3D.QUARTZ_TOP : b, b, b == Scene3D.QUARTZ ? Scene3D.QUARTZ_TOP : b, p[0], yy, -0.5f, 1f);
            }
        }
    }
}
