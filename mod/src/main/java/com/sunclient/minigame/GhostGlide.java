package com.sunclient.minigame;

import net.minecraft.block.BlockColored;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumDyeColor;
import org.lwjgl.input.Keyboard;

import java.util.Map;
import java.util.Random;

/**
 * Ghost Glide: Flappy Blocks with your party. Everyone flies the same pillars at the same time and sees the others
 * as ghosts; whoever is left flying last wins. The course speeds up the further you get.
 */
public class GhostGlide extends PartyGame {
    private static final float CEIL = 12, FLAP = 8.4f, GRAVITY = 24f, SPACING = 7.6f, GAP = 3.7f, START = 12;

    private long seed;
    private float y = 6, vy, dist, flapAnim, viewDist;
    private boolean crashed;

    public GhostGlide(GuiScreen parent) { super(parent); }

    @Override String gameId() { return "glide"; }

    @Override String title() { return "Ghost Glide"; }

    @Override String track() { return "glide"; }

    @Override String rules() { return "Space / click flaps. Last one flying wins."; }

    @Override
    void newRound(long seed) {
        this.seed = seed;
        y = 6; vy = 0; dist = 0; flapAnim = 0; viewDist = 0; crashed = false;
    }

    /** Pillar i's gap centre: the same for everyone with this seed. */
    private float gap(int i) {
        Random r = new Random(seed * 31 + i * 7919L);
        return GAP / 2 + 1.6f + r.nextFloat() * (CEIL - GAP - 3.2f);
    }

    private static float speed(float d) { return Math.min(9.5f, 5.0f + d * 0.006f); }

    @Override
    void gameKey(char c, int key) {
        if (key == Keyboard.KEY_SPACE || key == Keyboard.KEY_W || key == Keyboard.KEY_UP) flap();
        if ((key == Keyboard.KEY_Q || key == Keyboard.KEY_E) && phase == LOBBY) Wingset.next(key == Keyboard.KEY_Q ? -1 : 1);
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
            float px = START + k * SPACING - dist;            // the pillar's left edge, relative to you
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

    private static final IBlockState[][] STYLES = {
            {Blocks.stonebrick.getDefaultState(), Blocks.stonebrick.getDefaultState()},
            {Blocks.quartz_block.getDefaultState(), Blocks.quartz_block.getDefaultState()},
            {Blocks.obsidian.getDefaultState(), Blocks.end_stone.getDefaultState()},
            {Blocks.wool.getDefaultState().withProperty(BlockColored.COLOR, EnumDyeColor.LIGHT_BLUE), Blocks.planks.getDefaultState()},
    };

    private float tilt;

    /** Where a ghost is drawn: their last distance, carried on at course speed while we wait for the next update. */
    private final java.util.HashMap<String, float[]> shown = new java.util.HashMap<String, float[]>();

    @Override
    void drawScene(float dt) {
        // out: the camera follows the leader of the ones still flying
        float target = dist;
        if (phase == OUT || phase == FINISHED) {
            float best = -1;
            for (Ghost g : inRound()) if (g.alive) { float d = shownDist(g); if (d > best) best = d; }
            if (best >= 0) target = best;
        }
        viewDist = phase == PLAYING || phase == COUNTDOWN ? dist : ease(viewDist, target, dt, 4);
        Sky.draw(width, height, viewDist * 0.05f);

        Render3D.begin(48, 4.5f, 6.2f, 15.5f, 0, 0);
        float off = viewDist % 1;
        for (int x = -16; x <= 26; x++) {
            Render3D.block(Blocks.grass.getDefaultState(), x - off, 0, -0.5f, 1f);
            Render3D.block(Blocks.grass.getDefaultState(), x - off, 0, -1.5f, 0.9f);
            Render3D.block(Blocks.dirt.getDefaultState(), x - off, -1, -0.5f, 0.85f);
        }
        if (round > 0) {
            int first = (int) Math.floor((viewDist - START - 14) / SPACING), last = (int) Math.ceil((viewDist - START + 26) / SPACING);
            for (int k = Math.max(0, first); k <= last; k++) {
                float px = START + k * SPACING - viewDist;
                IBlockState[] st = STYLES[(int) ((seed >>> (k % 16 * 2)) & 3)];
                float g = gap(k), h = GAP / 2;
                for (int yy = 1; yy < CEIL; yy++) {
                    if (yy + 1 > g - h && yy < g + h) continue;
                    boolean cap = yy + 1 <= g - h && yy + 2 > g - h || yy >= g + h && yy - 1 < g + h;
                    Render3D.block(cap ? st[1] : st[0], px, yy, -0.5f, 1f);
                }
            }
        }
        float t = System.currentTimeMillis() / 1000f;
        // you (solid) and the ghosts (see-through, a little behind you in depth so they never hide you)
        if (!crashed) {
            float want = phase == PLAYING ? Math.max(-30, Math.min(35, -vy * 3.5f)) : 0;
            tilt += (want - tilt) * Math.min(1, dt * 9);      // smooth, so a flap doesn't snap the body up
            float bob = phase == LOBBY || phase == COUNTDOWN ? (float) Math.sin(t * 3) * 0.2f : 0;
            Render3D.player(dist - viewDist, y + FlappyBlocks.LIE + bob, 0, -90, 75 + tilt, -1, 0, 0.85f, flapAnim);
        }
        for (Ghost g : ghosts.values()) {
            float gx, gy;
            if (g.round == round && round > 0) {
                if (!g.alive) continue;
                gx = shownDist(g) - viewDist;
                gy = shownY(g, dt);
            } else { gx = -1.5f - ghosts.size(); gy = 6 + (float) Math.sin(t * 3 + g.uid.hashCode()) * 0.2f; }
            if (gx < -14 || gx > 26) continue;
            float lean = Math.max(-30, Math.min(35, -vy(g) * 3.5f));
            Render3D.player(gx, gy + FlappyBlocks.LIE, -0.6f, -90, 75 + lean, -1, 0, -1, 0, skin(g.name).texture, skin(g.name).slim, 0.45f);
        }
        Render3D.end();

        FontRenderer fr = fontRendererObj;
        if (phase != LOBBY) {
            GlStateManager.pushMatrix();
            GlStateManager.scale(3, 3, 1);
            String sc = String.valueOf((int) score());
            fr.drawStringWithShadow(sc, width / 6f - fr.getStringWidth(sc) / 2f, 8, 0xFFFFFF);
            GlStateManager.popMatrix();
        } else Wingset.draw(this, height / 2 + 34);
    }

    private static float vy(Ghost g) { return com.sunclient.net.GameRoom.f(g.st, "vy"); }

    private float shownDist(Ghost g) {
        float[] s = shown.get(g.uid);
        float d = com.sunclient.net.GameRoom.f(g.st, "d");
        if (s == null) { s = new float[]{d, com.sunclient.net.GameRoom.f(g.st, "y"), d, System.currentTimeMillis()}; shown.put(g.uid, s); }
        if (s[2] != d) { s[2] = d; s[3] = System.currentTimeMillis(); }
        float since = Math.min(0.4f, (System.currentTimeMillis() - s[3]) / 1000f);
        float want = d + (g.alive ? speed(d) * since : 0);
        s[0] = Math.abs(want - s[0]) > 6 ? want : s[0] + (want - s[0]) * 0.35f;
        return s[0];
    }

    private float shownY(Ghost g, float dt) {
        float[] s = shown.get(g.uid);
        float want = com.sunclient.net.GameRoom.f(g.st, "y");
        if (s == null) return want;
        s[1] = ease(s[1], want, dt, 14);
        return s[1];
    }
}
