package com.vortexclient.minigame;

import com.vortexclient.net.GameRoom;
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
 * Prism Party: a dance floor of coloured wool. A colour is called, you have a few seconds to stand on it, then every
 * other tile drops away. Each call is quicker and the floor gets more colours; fall and you're out. Played with your
 * party (everyone sees the same floor and the others as ghosts); the last one standing wins.
 */
public class PrismParty extends PartyGame {
    private static final int N = 12;
    private static final float SPEED = 4.6f, VANISH = 1.7f, BREAK = 0.6f, GRAVITY = 26f;
    private static final EnumDyeColor[] COLOURS = {EnumDyeColor.RED, EnumDyeColor.YELLOW, EnumDyeColor.LIME, EnumDyeColor.LIGHT_BLUE,
            EnumDyeColor.ORANGE, EnumDyeColor.PURPLE, EnumDyeColor.PINK, EnumDyeColor.BLUE};
    private static final String[] NAMES = {"§cRED", "§eYELLOW", "§aLIME", "§bLIGHT BLUE", "§6ORANGE", "§5PURPLE", "§dPINK", "§9BLUE"};
    private static final IBlockState[] WOOL = new IBlockState[COLOURS.length];

    private long seed;
    private final int[][] floor = new int[N][N];
    private int stage, target;
    private float stageT, x = N / 2f, z = N / 2f, y, vy, yaw, run;
    private boolean falling, moving;

    public PrismParty(GuiScreen parent) { super(parent); }

    @Override String gameId() { return "prism"; }

    @Override String title() { return "Prism Party"; }

    @Override String rules() { return "WASD to move. Stand on the called colour before the floor drops."; }

    @Override
    void newRound(long seed) {
        this.seed = seed;
        Random r = new Random(seed);
        x = 2 + r.nextFloat() * (N - 4) + (myName.hashCode() & 7) * 0.1f;  // spread out a little
        z = 2 + r.nextFloat() * (N - 4);
        y = 0; vy = 0; falling = false; stage = 0; stageT = 0;
        build(0);
    }

    private float showTime(int s) { return Math.max(1.2f, 4.2f - s * 0.22f); }

    /** The floor for call {@code s}: the same for everyone in the room. */
    private void build(int s) {
        Random r = new Random(seed * 131 + s * 7919L);
        int kinds = Math.min(COLOURS.length, 4 + s / 2);
        target = r.nextInt(kinds);
        for (int i = 0; i < N; i++) for (int k = 0; k < N; k++) floor[i][k] = r.nextInt(kinds);
        // blobs of colour read better than noise: smooth once
        int[][] copy = new int[N][N];
        for (int i = 0; i < N; i++) for (int k = 0; k < N; k++) copy[i][k] = (i > 0 && r.nextFloat() < 0.4f) ? floor[i - 1][k] : (k > 0 && r.nextFloat() < 0.4f) ? floor[i][k - 1] : floor[i][k];
        for (int i = 0; i < N; i++) System.arraycopy(copy[i], 0, floor[i], 0, N);
        int need = Math.max(3, 10 - s / 2);                 // always a few safe tiles
        for (int j = 0; j < need; j++) floor[r.nextInt(N)][r.nextInt(N)] = target;
    }

    /** 0 = call (all tiles), 1 = dropped (only the colour), 2 = short break before the next call. */
    private int part() {
        float show = showTime(stage);
        return stageT < show ? 0 : stageT < show + VANISH ? 1 : 2;
    }

    private boolean solid(int i, int k) {
        if (i < 0 || k < 0 || i >= N || k >= N) return false;
        return part() == 0 || part() == 2 || floor[i][k] == target;
    }

    @Override
    void step(float dt) {
        if (phase == PLAYING) {
            stageT += dt;
            if (stageT > showTime(stage) + VANISH + BREAK) { stageT = 0; stage++; build(stage); }
        } else stageT += dt;                              // keep the floor moving while you watch
        if (phase == OUT && stageT > showTime(stage) + VANISH + BREAK) { stageT = 0; stage++; build(stage); }
        float dx = 0, dz = 0;
        if (!falling && phase == PLAYING) {
            if (Keyboard.isKeyDown(Keyboard.KEY_W) || Keyboard.isKeyDown(Keyboard.KEY_UP)) dz -= 1;
            if (Keyboard.isKeyDown(Keyboard.KEY_S) || Keyboard.isKeyDown(Keyboard.KEY_DOWN)) dz += 1;
            if (Keyboard.isKeyDown(Keyboard.KEY_A) || Keyboard.isKeyDown(Keyboard.KEY_LEFT)) dx -= 1;
            if (Keyboard.isKeyDown(Keyboard.KEY_D) || Keyboard.isKeyDown(Keyboard.KEY_RIGHT)) dx += 1;
        }
        moving = dx != 0 || dz != 0;
        if (moving) {
            float len = (float) Math.sqrt(dx * dx + dz * dz);
            x = Math.max(0.3f, Math.min(N - 0.3f, x + dx / len * SPEED * dt));
            z = Math.max(0.3f, Math.min(N - 0.3f, z + dz / len * SPEED * dt));
            yaw = (float) Math.toDegrees(Math.atan2(dx, dz));
            run += dt * 10;
        }
        if (!falling && phase == PLAYING && !solid((int) Math.floor(x), (int) Math.floor(z))) falling = true;
        if (falling) {
            vy -= GRAVITY * dt;
            y += vy * dt;
            if (y < -3) out();
        }
    }

    @Override
    float score() { return stage; }

    @Override
    void writeState(Map<String, Object> st) {
        st.put("x", x);
        st.put("z", z);
        st.put("y", y);
        st.put("yaw", yaw);
        st.put("mv", moving);
    }

    private final java.util.HashMap<String, float[]> shown = new java.util.HashMap<String, float[]>();

    @Override
    void drawScene(float dt) {
        if (WOOL[0] == null) for (int i = 0; i < COLOURS.length; i++) WOOL[i] = Blocks.wool.getDefaultState().withProperty(BlockColored.COLOR, COLOURS[i]);
        Sky.draw(width, height, 0.2f);
        Render3D.begin(50, N / 2f, 13.5f, N + 7.5f, 0, 52);
        // the stage under the floor: a ring of stone you can't stand on, and the void below
        for (int i = -1; i <= N; i++) for (int k = -1; k <= N; k++) {
            if (i >= 0 && k >= 0 && i < N && k < N) continue;
            Render3D.block(Blocks.quartz_block.getDefaultState(), i, -1, k, 0.9f);
        }
        boolean live = round > 0 && phase != LOBBY;
        for (int i = 0; i < N; i++) for (int k = 0; k < N; k++) {
            if (live && !solid(i, k)) continue;
            int c = live ? floor[i][k] : (i + k) % 4;
            boolean blink = live && part() == 0 && floor[i][k] == target && stageT > showTime(stage) - 1 && ((int) (stageT * 8) & 1) == 0;
            Render3D.block(WOOL[c], i, -1, k, blink ? 1.15f : 0.95f);
        }
        float t = System.currentTimeMillis() / 1000f;
        if (y > -20 && phase != LOBBY || phase == LOBBY) {
            float bob = phase == LOBBY ? (float) Math.sin(t * 3) * 0.05f : 0;
            Render3D.player(x, y + bob, z, yaw, 0, moving ? run : -1, 0, -1, 0);
        }
        for (Ghost g : ghosts.values()) {
            boolean playing = g.round == round && round > 0;
            float gx = GameRoom.f(g.st, "x"), gz = GameRoom.f(g.st, "z"), gy = GameRoom.f(g.st, "y");
            if (!playing) { gx = -0.6f; gz = 1 + Math.abs(g.uid.hashCode() % N); gy = 0; }
            float[] s = shown.get(g.uid);
            if (s == null) { s = new float[]{gx, gy, gz, 0}; shown.put(g.uid, s); }
            s[0] = ease(s[0], gx, dt, 12); s[1] = ease(s[1], gy, dt, 12); s[2] = ease(s[2], gz, dt, 12);
            if (s[1] < -20) continue;
            boolean mv = GameRoom.b(g.st, "mv");
            s[3] += mv ? dt * 10 : 0;
            Render3D.player(s[0], s[1], s[2], GameRoom.f(g.st, "yaw"), 0, mv ? s[3] : -1, 0, -1, 0, skin(g.name).texture, skin(g.name).slim, 0.45f);
        }
        Render3D.end();

        if (live) {                                     // the call: colour name, swatch and a shrinking bar
            FontRenderer fr = fontRendererObj;
            int p = part();
            String call = p == 0 ? NAMES[target] : p == 1 ? "§l" + NAMES[target] : "§7Next colour...";
            GlStateManager.pushMatrix();
            GlStateManager.scale(2, 2, 1);
            fr.drawStringWithShadow(call, width / 4f - fr.getStringWidth(call) / 2f, 10, 0xFFFFFF);
            GlStateManager.popMatrix();
            if (p == 0) {
                int bw = 160, bx = width / 2 - bw / 2, by = 42;
                float left = 1 - stageT / showTime(stage);
                rect(bx, by, bx + bw, by + 4, 0x80000000);
                rect(bx, by, bx + (int) (bw * left), by + 4, 0xFF000000 | COLOURS[target].getMapColor().colorValue);
            }
            String sc = "Round " + (stage + 1);
            fr.drawStringWithShadow(sc, width - 8 - fr.getStringWidth(sc), 8, 0xFFFFFF);
        }
    }
}
