package com.vortexclient.minigame;

import com.vortexclient.config.ClientSettings;
import net.minecraft.block.BlockLog;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.init.Blocks;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Solar Sprint: run down three rail lanes through a blocky countryside. A / D (or arrows) switch lanes, Space / W
 * jumps oak fences, S slides under hanging beams, TNT walls must be dodged. Gold nuggets (Sun coins) add to the
 * score. It gets faster the longer you last.
 */
public class SolarSprint extends GuiScreen {
    private static final float LANE = 1.6f, START_SPEED = 9f, MAX_SPEED = 23f, JUMP = 8.5f, GRAVITY = 26f;
    private static final int FENCE = 0, BEAM = 1, TNT = 2, COIN = 3;

    private final GuiScreen parent;
    private final Random rnd = new Random();
    private final List<float[]> things = new ArrayList<float[]>();   // lane, z, kind, taken
    private final List<float[]> trees = new ArrayList<float[]>();    // x, z
    private int lane = 1, state, coins;                               // 0 ready, 1 running, 2 crashed
    private float laneX = 0, y, vy, slide, speed = START_SPEED, run, distance, nextSpawn = 30, crashT;
    // TNT blast: set when you run into a TNT block. boomT counts up from the hit; boomX / boomZ = centre of the blast.
    private boolean boom;
    private float boomT, boomX, boomZ;
    private final List<float[]> debris = new ArrayList<float[]>();   // x, y, z, vx, vy, vz, spin, block index
    private static final float BOOM_TIME = 1.1f;
    private long last = System.currentTimeMillis();

    public SolarSprint(GuiScreen parent) { this.parent = parent; reset(); }

    private void reset() {
        things.clear(); trees.clear();
        for (int i = 0; i < 26; i++) trees.add(new float[]{(rnd.nextBoolean() ? -1 : 1) * (5 + rnd.nextFloat() * 6), -i * 4.5f - rnd.nextFloat() * 3});
        lane = 1; laneX = 0; y = 0; vy = 0; slide = 0; speed = START_SPEED; distance = 0; coins = 0; state = 0; nextSpawn = 26; crashT = 0;
        boom = false; boomT = 0; debris.clear();
    }

    @Override
    public boolean doesGuiPauseGame() { return true; }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) { mc.displayGuiScreen(parent); return; }
        if (state == 2) { if (boom && boomT < BOOM_TIME) return; if (key == Keyboard.KEY_SPACE || key == Keyboard.KEY_R) reset(); return; }
        if (state == 0 && (key == Keyboard.KEY_SPACE || key == Keyboard.KEY_W || key == Keyboard.KEY_UP)) { state = 1; return; }
        if (key == Keyboard.KEY_A || key == Keyboard.KEY_LEFT) lane = Math.max(0, lane - 1);
        if (key == Keyboard.KEY_D || key == Keyboard.KEY_RIGHT) lane = Math.min(2, lane + 1);
        if ((key == Keyboard.KEY_SPACE || key == Keyboard.KEY_W || key == Keyboard.KEY_UP) && y <= 0.001f) { vy = JUMP; slide = 0; }
        if (key == Keyboard.KEY_S || key == Keyboard.KEY_DOWN) { slide = 0.75f; if (y > 0) vy = -14; }
    }

    private void spawnRow(float z) {
        int kinds = rnd.nextInt(10);
        int free = rnd.nextInt(3);                // always leave one lane passable
        for (int l = 0; l < 3; l++) {
            if (l == free && kinds < 8) { if (rnd.nextFloat() < 0.6f) for (int k = 0; k < 4; k++) things.add(new float[]{l, z - k * 1.4f, COIN, 0}); continue; }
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
                for (float[] d : debris) {                 // debris flies out and falls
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
        for (float[] t : trees) { t[1] += dz; if (t[1] > 8) { t[1] -= 26 * 4.5f; t[0] = (rnd.nextBoolean() ? -1 : 1) * (5 + rnd.nextFloat() * 6); } }
        nextSpawn -= dz;
        if (nextSpawn <= 0) { spawnRow(-60); nextSpawn = Math.max(9, 17 - speed * 0.35f) + rnd.nextFloat() * 6; }
        for (int i = things.size() - 1; i >= 0; i--) {
            float[] t = things.get(i);
            if (t[1] > 6) { things.remove(i); continue; }
            if ((int) t[0] != lane || Math.abs(t[1]) > 0.45f || t[3] != 0) continue;
            int kind = (int) t[2];
            if (kind == COIN) { t[3] = 1; coins++; continue; }
            if (kind == TNT) { t[3] = 2; explode(t[0], t[1]); return; }   // the TNT is used up by the blast
            boolean hit = kind == FENCE && y < 0.95f || kind == BEAM && slide <= 0 && y < 1.6f;
            if (hit) crash();
        }
    }

    private void explode(float lane0, float z) {
        boomX = (lane0 - 1) * LANE;
        boomZ = z;
        boom = true; boomT = 0;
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
        int score = score();
        Integer best = s.best.get("sprint");
        if (best == null || score > best) { s.best.put("sprint", score); s.save(); }
    }

    /** Fireball (lava cubes growing and fading), TNT debris and dust, drawn inside the same 3D pass. */
    private void drawBlast() {
        float t = Math.min(1, boomT / BOOM_TIME);
        GlStateManager.pushMatrix();
        float grow = 0.6f + Math.min(boomT, 0.6f) * 4.5f;
        // fireball: a few cubes of lava / TNT around the centre, spreading and fading out
        IBlockState lava = Blocks.lava.getDefaultState(), tnt = Blocks.tnt.getDefaultState();
        for (int i = 0; i < 6; i++) {
            float a = i * 1.05f + boomT * 1.5f;
            float dx = (float) Math.cos(a) * grow * 0.35f, dz = (float) Math.sin(a) * grow * 0.35f;
            float s = Math.max(0.05f, grow * (0.8f - t * 0.6f));
            GlStateManager.pushMatrix();
            GlStateManager.translate(boomX + dx, 0.5f + grow * 0.25f, boomZ + dz);
            GlStateManager.scale(s, s, s);
            GlStateManager.translate(-0.5f, -0.5f, -0.5f);
            Render3D.block(i % 2 == 0 ? lava : tnt, 0, 0, 0, 1f);
            GlStateManager.popMatrix();
        }
        // debris: small TNT and sand-coloured blocks flying out and falling
        for (float[] d : debris) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(d[0], d[1] + 0.12f, d[2]);
            GlStateManager.rotate(d[6] + boomT * 300, 1, 1, 0);
            GlStateManager.scale(0.22f, 0.22f, 0.22f);
            GlStateManager.translate(-0.5f, -0.5f, -0.5f);
            Render3D.block(d[7] == 0 ? tnt : Blocks.sand.getDefaultState(), 0, 0, 0, 1f);
            GlStateManager.popMatrix();
        }
        GlStateManager.popMatrix();
    }

    private int score() { return (int) distance + coins * 10; }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.05f, (now - last) / 1000f);
        last = now;
        step(dt);
        Sky.draw(width, height, distance * 0.02f);

        float shake = boom && boomT < 0.8f ? (float) Math.sin(boomT * 90) * 0.35f * (1 - boomT / 0.8f) : 0;
        Render3D.begin(60, laneX * 0.55f + shake, 3.1f, 5.6f, 0, 17);
        float off = distance % 1;
        IBlockState grass = Blocks.grass.getDefaultState(), planks = Blocks.planks.getDefaultState();
        // the track: a gravel bed with oak plank edges, grass fields either side
        Render3D.plane("minecraft:blocks/gravel", -2.6f, -64 + off, 2.6f, 8 + off, 0, 1, 235);
        for (int z = -64; z <= 8; z++) {
            float zz = z + off;
            Render3D.block(planks, -3.6f, -0.75f, zz, 0.95f);
            Render3D.block(planks, 2.6f, -0.75f, zz, 0.95f);
            for (int x = 4; x <= 13; x++) { Render3D.block(grass, x - 0.4f, -1, zz, 0.95f); Render3D.block(grass, -x - 0.6f, -1, zz, 0.95f); }
        }
        // rails on each lane
        for (int l = 0; l < 3; l++) {
            float cx = (l - 1) * LANE;
            Render3D.plane("minecraft:blocks/rail_normal", cx - 0.5f, -64 + off, cx + 0.5f, 8 + off, 0.01f, 1, 255);
        }
        // trees along the sides (oak log trunk, leaves on top)
        for (float[] t : trees) {
            if (t[1] < -64) continue;
            for (int h = 0; h < 4; h++) Render3D.block(Blocks.log.getDefaultState(), t[0], h, t[1], 0.9f);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int h = 3; h <= 4; h++)
                if (!(dx == 0 && dz == 0 && h == 3)) Render3D.block(Blocks.leaves.getDefaultState(), t[0] + dx, h, t[1] + dz, 0.9f);
        }
        // obstacles and coins
        float spin = now / 300f;
        for (float[] t : things) {
            if (t[1] < -62 || t[3] != 0) continue;   // taken coins and blown-up TNT are gone
            float cx = (t[0] - 1) * LANE - 0.5f;
            switch ((int) t[2]) {
                case FENCE:
                    Render3D.block(Blocks.oak_fence.getDefaultState(), cx - 0.3f, 0, t[1] - 0.5f, 1f);
                    Render3D.block(Blocks.oak_fence.getDefaultState(), cx + 0.3f, 0, t[1] - 0.5f, 1f);
                    Render3D.block(Blocks.oak_fence_gate.getDefaultState(), cx, 0, t[1] - 0.5f, 1f);
                    break;
                case BEAM:
                    Render3D.block(Blocks.oak_fence.getDefaultState(), cx - 0.55f, 0, t[1] - 0.5f, 1f);
                    Render3D.block(Blocks.oak_fence.getDefaultState(), cx + 0.55f, 0, t[1] - 0.5f, 1f);
                    Render3D.block(Blocks.oak_fence.getDefaultState(), cx - 0.55f, 1, t[1] - 0.5f, 1f);
                    Render3D.block(Blocks.oak_fence.getDefaultState(), cx + 0.55f, 1, t[1] - 0.5f, 1f);
                    Render3D.block(Blocks.log.getDefaultState().withProperty(BlockLog.LOG_AXIS, BlockLog.EnumAxis.X), cx, 1.15f, t[1] - 0.5f, 1f);
                    break;
                case TNT:
                    Render3D.block(Blocks.tnt.getDefaultState(), cx, 0, t[1] - 0.5f, 1f);
                    Render3D.block(Blocks.tnt.getDefaultState(), cx, 1, t[1] - 0.5f, 1f);
                    break;
                default:
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(cx + 0.5f, 0.55f, t[1]);
                    GlStateManager.rotate(spin * 57 % 360, 0, 1, 0);
                    GlStateManager.scale(0.32f, 0.32f, 0.32f);
                    Render3D.block(Blocks.gold_block.getDefaultState(), -0.5f, -0.5f, -0.5f, 1.1f);
                    GlStateManager.popMatrix();
                    break;
            }
        }
        // the blast: a growing fireball, flying TNT debris and a flash
        if (boom) drawBlast();
        // you, running away from the camera (until the blast throws you out of sight)
        if (!boom || boomT < 0.12f) {
            float trip = state == 2 ? Math.min(1, crashT * 3) * 70 : 0;
            Render3D.player(laneX, y, 0, 180, trip, state == 0 ? -1 : run, Math.min(1, slide * 4), -1, 0);
        }
        Render3D.end();
        if (boom && boomT < 0.35f) {
            int a = (int) (Math.max(0, 1 - boomT / 0.35f) * 200);
            drawRect(0, 0, width, height, (a << 24) | 0xFFF2B0);
        }

        FontRenderer fr = fontRendererObj;
        GlStateManager.pushMatrix();
        GlStateManager.scale(2, 2, 1);
        fr.drawStringWithShadow(score() + "", 6, 4, 0xFFFFFF);
        GlStateManager.popMatrix();
        fr.drawStringWithShadow("§6☀ " + coins + "  §7" + (int) distance + " m  §8" + String.format("%.0f", speed * 3.6f) + " km/h", 12, 26, 0xFFFFFF);
        Integer best = ClientSettings.get().best.get("sprint");
        fr.drawStringWithShadow("§7Best §f" + (best == null ? 0 : best), 12, 38, 0xFFFFFF);
        if (state == 0) Panel.center(this, "Solar Sprint", "A / D switch lanes, Space jumps fences, S slides under beams, dodge TNT. Space to run!");
        if (state == 2 && (!boom || boomT >= BOOM_TIME)) Panel.center(this, "Wiped out!", "Score " + score() + "  (" + coins + " sun coins)   §7Space to run again, Esc to leave");
    }
}
