package com.sunclient.minigame;

import com.sunclient.config.ClientSettings;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.block.BlockColored;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Flappy Blocks: glide on elytra between pillars of real blocks, side on. Space / click / W flaps. Four difficulties
 * (wider or narrower gaps, faster or slower); beat 25 pillars on Insane to unlock the Elytra Wings cosmetic.
 */
public class FlappyBlocks extends GuiScreen {
    public static final String[] LEVELS = {"Easy", "Normal", "Hard", "Insane"};
    static final int WIN_SCORE = 25;
    private static final float[] SPEED = {4.2f, 5.2f, 6.3f, 7.4f}, GAP = {4.6f, 3.9f, 3.3f, 2.85f}, SPACING = {8.5f, 7.8f, 7.2f, 6.6f};
    /** Lying flat, the body's middle sits 0.9 above the feet; this brings it down onto the hitbox. */
    static final float LIE = -0.55f;
    private static final float CEIL = 12, FLAP = 8.4f, GRAVITY = 24f;

    private final GuiScreen parent;
    private final int level;
    private final Random rnd = new Random();
    private final List<float[]> pillars = new ArrayList<float[]>();   // x, gapCentre, passed(0/1), style
    private float y = 6, vy, tilt, travelled, flapAnim;
    private long deadAt = -1;                 // not a float: those are off by up to a minute at clock times
    private int score, state;                  // 0 ready, 1 flying, 2 crashed
    private long last = System.currentTimeMillis();
    private boolean won;

    public FlappyBlocks(GuiScreen parent, int level) { this.parent = parent; this.level = Math.max(0, Math.min(3, level)); reset(); }

    private void reset() {
        pillars.clear();
        for (int i = 0; i < 6; i++) pillars.add(newPillar(10 + i * SPACING[level]));
        y = 6; vy = 0; tilt = 0; travelled = 0; score = 0; state = 0; deadAt = -1; won = false;
    }

    private float[] newPillar(float x) {
        float g = GAP[level];
        return new float[]{x, g / 2 + 1.6f + rnd.nextFloat() * (CEIL - g - 3.2f), 0, rnd.nextInt(4)};
    }

    @Override
    public boolean doesGuiPauseGame() { return true; }

    @Override
    public void onGuiClosed() { GameSound.close(); }

    @Override
    protected void keyTyped(char c, int key) {
        if (GameSound.key(key)) return;
        if (key == Keyboard.KEY_ESCAPE) { mc.displayGuiScreen(parent); return; }
        if (key == Keyboard.KEY_SPACE || key == Keyboard.KEY_W || key == Keyboard.KEY_UP) flap();
        if (key == Keyboard.KEY_R && state == 2) reset();
        if ((key == Keyboard.KEY_Q || key == Keyboard.KEY_E) && state == 0) Wingset.next(key == Keyboard.KEY_Q ? -1 : 1);
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) { if (!GameSound.click(this, mx, my)) flap(); }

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
        // the nose follows your speed smoothly instead of snapping up on every flap
        float want = state == 1 ? Math.max(-30, Math.min(35, -vy * 3.5f)) : state == 2 ? tilt : 0;
        tilt += (want - tilt) * Math.min(1, dt * 9);
        if (state != 1) return;
        vy -= GRAVITY * dt;
        y += vy * dt;
        float sp = SPEED[level] + score * 0.04f;
        travelled += sp * dt;
        for (float[] p : pillars) p[0] -= sp * dt;
        if (pillars.get(0)[0] < -12) { pillars.remove(0); pillars.add(newPillar(pillars.get(pillars.size() - 1)[0] + SPACING[level])); }
        // collisions: the player is about a 0.7-block box around (0, y + 0.35)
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
        String key = "flappy_" + level;
        Integer best = s.best.get(key);
        if (best == null || score > best) { s.best.put(key, score); s.save(); }
    }

    private void win() {
        won = true;
        GameSound.play("win", 0.8f, 1f);
        ClientSettings s = ClientSettings.get();
        if (!s.unlocked.contains("wings")) { s.unlocked.add("wings"); s.save(); }
    }

    private static final IBlockState[][] STYLES = {
            {Blocks.stonebrick.getDefaultState(), Blocks.stonebrick.getDefaultState()},
            {Blocks.quartz_block.getDefaultState(), Blocks.quartz_block.getDefaultState()},
            {Blocks.obsidian.getDefaultState(), Blocks.end_stone.getDefaultState()},
            {Blocks.wool.getDefaultState().withProperty(BlockColored.COLOR, EnumDyeColor.PINK), Blocks.planks.getDefaultState()},
    };

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.05f, (now - last) / 1000f);
        last = now;
        GameSound.music("flap");
        step(dt);
        Sky.draw(width, height, travelled * 0.05f);

        Render3D.begin(48, 4.5f, 6.2f, 15.5f, 0, 0);
        // the ground: grass blocks scrolling under you, dirt below
        float off = travelled % 1;
        for (int x = -16; x <= 26; x++) {
            Render3D.block(Blocks.grass.getDefaultState(), x - off, -1 + 1, -0.5f, 1f);
            Render3D.block(Blocks.grass.getDefaultState(), x - off, 0, -1.5f, 0.9f);
            Render3D.block(Blocks.dirt.getDefaultState(), x - off, -1, -0.5f, 0.85f);
        }
        // pillars
        for (float[] p : pillars) {
            if (p[0] < -14 || p[0] > 26) continue;
            IBlockState[] st = STYLES[(int) p[3]];
            float g = GAP[level] / 2;
            for (int yy = 1; yy < CEIL; yy++) {
                if (yy + 1 > p[1] - g && yy < p[1] + g) continue;
                boolean cap = yy + 1 <= p[1] - g && yy + 2 > p[1] - g || yy >= p[1] + g && yy - 1 < p[1] + g;
                Render3D.block(cap ? st[1] : st[0], p[0], yy, -0.5f, 1f);
            }
        }
        // you, gliding on elytra wings: tilted with your speed
        float t = now / 1000f;
        Render3D.player(0, y + LIE + (state == 0 ? (float) Math.sin(t * 3) * 0.2f : 0), 0, -90, 75 + tilt, -1, 0, state == 2 ? 0.2f : 0.85f, flapAnim);
        Render3D.end();

        // HUD in Minecraft's own font
        FontRenderer fr = fontRendererObj;
        GlStateManager.pushMatrix();
        GlStateManager.scale(3, 3, 1);
        String sc = String.valueOf(score);
        fr.drawStringWithShadow(sc, width / 6f - fr.getStringWidth(sc) / 2f, 8, 0xFFFFFF);
        GlStateManager.popMatrix();
        fr.drawStringWithShadow("Flappy Blocks  §7" + LEVELS[level] + (level == 3 ? "  §e" + WIN_SCORE + " to win the Elytra Wings" : ""), 8, 8, 0xFFFFFF);
        Integer best = ClientSettings.get().best.get("flappy_" + level);
        fr.drawStringWithShadow("§7Best §f" + (best == null ? 0 : best), 8, 20, 0xFFFFFF);
        if (state == 0) { Panel.center(this, "Press Space to fly", "Space, W or click flaps your wings. Esc to leave."); Wingset.draw(this, height / 2 + 34); }
        if (state == 2) Panel.center(this, won ? "§6You won the Elytra Wings!" : "Crashed!", "Score " + score + (won ? com.sunclient.cosmetic.Catalog.SOON ? "  §a✔ saved for when cosmetics open" : "  §a✔ wings unlocked in the Solarium" : "") + "   §7Space to try again, Esc to leave");
        if (won && state == 1) fr.drawStringWithShadow("§6✦ Elytra Wings unlocked! Keep going.", width / 2f - fr.getStringWidth("✦ Elytra Wings unlocked! Keep going.") / 2f, 48, 0xFFFFFF);
        GameSound.draw(this, mouseX, mouseY);
    }
}
