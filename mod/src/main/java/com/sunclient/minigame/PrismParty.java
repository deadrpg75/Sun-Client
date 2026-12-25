package com.sunclient.minigame;

import com.sunclient.net.GameRoom;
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
 * other tile drops away. Each call is quicker, has more colours and a smaller floor (12 x 12 down to 5 x 5); fall and
 * you're out. Played with your party on the same floor: you can push each other, and Space shoves. Last one standing wins.
 */
public class PrismParty extends PartyGame {
    private static final int N = 12;
    private static final float SPEED = 4.6f, VANISH = 1.7f, BREAK = 1.1f, GRAVITY = 26f;
    /** Half your width: a tile holds you as long as you still touch it, as in Minecraft. */
    private static final float FOOT = 0.3f, BODY = 0.72f;
    private static final int SMALLEST = 5;
    private static final EnumDyeColor[] COLOURS = {EnumDyeColor.RED, EnumDyeColor.YELLOW, EnumDyeColor.LIME, EnumDyeColor.LIGHT_BLUE,
            EnumDyeColor.ORANGE, EnumDyeColor.PURPLE, EnumDyeColor.PINK, EnumDyeColor.BLUE};
    private static final String[] NAMES = {"§cRED", "§eYELLOW", "§aLIME", "§bLIGHT BLUE", "§6ORANGE", "§5PURPLE", "§dPINK", "§9BLUE"};
    private static final IBlockState[] WOOL = new IBlockState[COLOURS.length];

    private long seed;
    private final int[][] floor = new int[N][N];
    private int stage, target;
    private float stageT, x = N / 2f, z = N / 2f, y, vy, yaw, run;
    private boolean falling, moving;
    // pushing: speed you were knocked to, your shoves so far, and the last shove seen from each player
    private float kx, kz, shoveWait, view = N, mid = N / 2f;
    private int shoves;
    private final java.util.HashMap<String, Long> seen = new java.util.HashMap<String, Long>();

    public PrismParty(GuiScreen parent) { super(parent); }

    @Override String gameId() { return "prism"; }

    @Override String title() { return "Prism Party"; }

    @Override String rules() { return "WASD to move, Space to shove. Stand on the called colour before the floor drops."; }

    @Override String track() { return "prism"; }

    @Override
    void newRound(long seed) {
        this.seed = seed;
        Random r = new Random(seed ^ myName.hashCode() * 2654435761L);   // everyone starts somewhere else
        x = 2 + r.nextFloat() * (N - 4);
        z = 2 + r.nextFloat() * (N - 4);
        y = 0; vy = 0; kx = 0; kz = 0; shoveWait = 0; falling = false; stage = 0; stageT = 0;
        build(0);
    }

    /** Tiles along each side at call {@code s}: one fewer every round, never below 5. */
    private static int size(int s) { return Math.max(SMALLEST, N - s); }

    /** The first row / column of the floor at call {@code s} (it shrinks from alternating sides). */
    private static int low(int s) { return (N - size(s)) / 2; }

    private static boolean onFloor(int s, int i, int k) { int a = low(s), b = a + size(s); return i >= a && k >= a && i < b && k < b; }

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
        int a = low(s), n = size(s);
        for (int j = 0; j < need; j++) floor[a + r.nextInt(n)][a + r.nextInt(n)] = target;
        if (phase == PLAYING || phase == COUNTDOWN || phase == OUT) GameSound.play("start", 0.55f, 0.7f + target * 0.13f);
    }

    /** 0 = call (all tiles), 1 = dropped (only the colour), 2 = short break before the next call. */
    private int part() {
        float show = showTime(stage);
        return stageT < show ? 0 : stageT < show + VANISH ? 1 : 2;
    }

    private boolean solid(int i, int k) {
        return onFloor(stage, i, k) && (part() != 1 || floor[i][k] == target);
    }

    /** Is any tile under your feet still there? */
    private boolean held() {
        for (int i = (int) Math.floor(x - FOOT); i <= (int) Math.floor(x + FOOT); i++)
            for (int k = (int) Math.floor(z - FOOT); k <= (int) Math.floor(z + FOOT); k++) if (solid(i, k)) return true;
        return false;
    }

    /** One walking step: you stop at the floor's outer edge yourself (a push still sends you over it). */
    private float walk(float from, float to) {
        float a = low(stage) + 0.1f, b = low(stage) + size(stage) - 0.1f;
        return to < from ? Math.max(to, Math.min(from, a)) : Math.min(to, Math.max(from, b));
    }

    @Override
    void gameKey(char c, int key) {
        if (key != Keyboard.KEY_SPACE || phase != PLAYING || falling || shoveWait > 0) return;
        shoveWait = 0.7f;
        shoves++;
        float a = (float) Math.toRadians(yaw);
        kx += Math.sin(a) * 2; kz += Math.cos(a) * 2;      // a small lunge
        GameSound.play("swing", 0.4f, 1.5f);
        sendNow();
    }

    /** The others are solid: walking into someone pushes them, and a shove knocks them back about a tile and a half. */
    private void push(float dt) {
        for (Ghost g : inRound()) {
            long n = GameRoom.l(g.st, "sh");
            Long old = seen.put(g.uid, n);
            float[] s = shown.get(g.uid);
            if (s == null || !g.alive || Math.abs(s[1] - y) > 1) continue;
            float dx = x - s[0], dz = z - s[2], d = (float) Math.sqrt(dx * dx + dz * dz);
            if (d < 0.01f) { float a = myName.hashCode(); dx = (float) Math.sin(a) * 0.01f; dz = (float) Math.cos(a) * 0.01f; d = 0.01f; }
            if (d < BODY) {
                float share = GameRoom.b(g.st, "mv") && !moving ? 1 : 0.5f, by = (BODY - d) * share * Math.min(1, dt * 18) / d;
                x += dx * by; z += dz * by;
            }
            if (old != null && n > old && d < 1.8f) {
                double a = Math.toRadians(GameRoom.f(g.st, "yaw"));
                float sx = (float) Math.sin(a), sz = (float) Math.cos(a);
                if ((dx * sx + dz * sz) / d < 0.25f) continue;   // you weren't in front of them
                kx += sx * 8; kz += sz * 8;
                GameSound.play("shove", 0.8f, 1f);
            }
        }
        x += kx * dt; z += kz * dt;
        float slow = (float) Math.exp(-dt * 5.5f);
        kx *= slow; kz *= slow;
    }

    @Override
    void step(float dt) {
        int before = part();
        float was = stageT;
        stageT += dt;                                     // the floor keeps moving while you watch
        if (part() == 1 && before == 0) GameSound.play("drop", 0.9f, 0.8f);
        if (part() == 2 && before == 1 && phase == PLAYING && !falling) GameSound.play("ingot", 0.4f, 1.2f);
        float left = showTime(stage) - stageT;
        if (part() == 0 && left < 1 && (int) (left * 4) != (int) ((showTime(stage) - was) * 4)) GameSound.play("tick", 0.5f, 1f);
        if (stageT > showTime(stage) + VANISH + BREAK) { stageT = 0; stage++; build(stage); }
        shoveWait = Math.max(0, shoveWait - dt);
        float dx = 0, dz = 0;
        if (!falling && phase == PLAYING) {
            if (Keyboard.isKeyDown(Keyboard.KEY_W) || Keyboard.isKeyDown(Keyboard.KEY_UP)) dz -= 1;
            if (Keyboard.isKeyDown(Keyboard.KEY_S) || Keyboard.isKeyDown(Keyboard.KEY_DOWN)) dz += 1;
            if (Keyboard.isKeyDown(Keyboard.KEY_A) || Keyboard.isKeyDown(Keyboard.KEY_LEFT)) dx -= 1;
            if (Keyboard.isKeyDown(Keyboard.KEY_D) || Keyboard.isKeyDown(Keyboard.KEY_RIGHT)) dx += 1;
        }
        moving = dx != 0 || dz != 0;
        if (moving) {
            float len = (float) Math.sqrt(dx * dx + dz * dz), stride = run;
            x = walk(x, x + dx / len * SPEED * dt);
            z = walk(z, z + dz / len * SPEED * dt);
            yaw = (float) Math.toDegrees(Math.atan2(dx, dz));
            run += dt * 10;
            if ((int) (run / Math.PI) != (int) (stride / Math.PI)) GameSound.play("soft", 0.2f, 1.1f);
        }
        if (phase == PLAYING && !falling) {
            push(dt);
            if (!held()) falling = true;
        }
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
        st.put("sh", shoves);
    }

    private final java.util.HashMap<String, float[]> shown = new java.util.HashMap<String, float[]>();

    @Override
    void drawScene(float dt) {
        if (WOOL[0] == null) for (int i = 0; i < COLOURS.length; i++) WOOL[i] = Blocks.wool.getDefaultState().withProperty(BlockColored.COLOR, COLOURS[i]);
        Sky.draw(width, height, 0.2f);
        boolean live = round > 0 && phase != LOBBY;
        // the camera comes closer as the floor shrinks
        int cur = live ? stage : 0;
        view = ease(view, Math.max(7, size(cur)), dt, 2.5f);
        mid = ease(mid, low(cur) + size(cur) / 2f, dt, 2.5f);
        float far = 13.5f * view / N;
        Render3D.begin(50, mid, far, mid + far, 0, 47);
        Render3D.plane("minecraft:blocks/lava_still", -40, -50, 52, 30, -13, 2, 95);
        int p0 = part();
        float dropped = stageT - showTime(stage), back = dropped - VANISH;
        for (int i = 0; i < N; i++) for (int k = 0; k < N; k++) {
            if (live && !onFloor(stage, i, k)) continue;
            int c = live ? floor[i][k] : (i + k) % 4;
            float ty = -1, light = 0.95f;
            if (live && p0 == 0 && c == target && stageT > showTime(stage) - 1 && ((int) (stageT * 8) & 1) == 0) light = 1.15f;
            if (live && p0 == 1 && c != target) {               // the wrong colours fall into the lava
                float f = Math.max(0, dropped - ((i * 7 + k * 13) % 5) * 0.03f);
                ty -= 14 * f * f;
                if (ty < -13) continue;
            }
            if (live && p0 == 2) {
                if (c != target) ty -= 2.5f * Math.max(0, 1 - back / 0.2f);          // and come back up
                if (!onFloor(stage + 1, i, k)) light = ((int) (back * 8) & 1) == 0 ? 0.35f : 0.8f;   // this row goes next
            }
            Render3D.block(WOOL[c], i, ty, k, light);
        }
        float t = System.currentTimeMillis() / 1000f;
        if (y > -13 && phase != LOBBY || phase == LOBBY) {
            float bob = phase == LOBBY ? (float) Math.sin(t * 3) * 0.05f : 0;
            Render3D.player(x, y + bob, z, yaw, 0, moving ? run : -1, 0, -1, 0);
        }
        for (Ghost g : ghosts.values()) {
            boolean playing = g.round == round && round > 0;
            float gx = GameRoom.f(g.st, "x"), gz = GameRoom.f(g.st, "z"), gy = GameRoom.f(g.st, "y");
            if (!playing) { gx = -1.6f; gz = 1 + Math.abs(g.uid.hashCode() % N); gy = 0; }
            float[] s = shown.get(g.uid);
            if (s == null) { s = new float[]{gx, gy, gz, 0}; shown.put(g.uid, s); }
            s[0] = ease(s[0], gx, dt, 12); s[1] = ease(s[1], gy, dt, 12); s[2] = ease(s[2], gz, dt, 12);
            if (s[1] < -13) continue;
            boolean mv = GameRoom.b(g.st, "mv");
            s[3] += mv ? dt * 10 : 0;
            Render3D.player(s[0], s[1], s[2], GameRoom.f(g.st, "yaw"), 0, mv ? s[3] : -1, 0, -1, 0, skin(g.name).texture, skin(g.name).slim, 1f);
        }
        Render3D.end();

        if (live) {                                     // the call: colour name, swatch and a shrinking bar
            FontRenderer fr = fontRendererObj;
            int p = part();
            String call = p == 0 ? NAMES[target] : p == 1 ? "§l" + NAMES[target] : size(stage + 1) < size(stage) ? "§cThe floor shrinks!" : "§7Next colour...";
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
            String fl = "§7Floor " + size(stage) + " x " + size(stage);
            fr.drawStringWithShadow(fl, width - 8 - fr.getStringWidth(fl), 20, 0xFFFFFF);
            String sc = "Round " + (stage + 1);
            fr.drawStringWithShadow(sc, width - 8 - fr.getStringWidth(sc), 8, 0xFFFFFF);
        }
    }
}
