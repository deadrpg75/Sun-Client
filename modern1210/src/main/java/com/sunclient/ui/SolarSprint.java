package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import com.sunclient.util.Skins;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Solar Sprint: run down three rail lanes through a blocky countryside. A / D (or arrows) switch lanes, Space / W
 * jumps oak fences, S slides under hanging beams, and TNT walls blow up when you run into them. Gold ingots add to
 * the score and are counted on screen. It gets faster the longer you last. The same rules and look as the 1.8.9
 * minigame; SprintArt draws the scene.
 */
public class SolarSprint extends SunScreen {
    private static final float LANE = 1.6f, START_SPEED = 9f, MAX_SPEED = 23f, JUMP = 8.5f, GRAVITY = 26f;
    private static final float BOOM_TIME = 1.3f;
    private static final int FENCE = 0, BEAM = 1, TNT = 2, INGOT = 3;

    private final Random rnd = new Random();
    private final List<float[]> things = new ArrayList<>();   // lane, z, kind, taken (0 = live, 1 = collected, 2 = blown up)
    private final List<float[]> trees = new ArrayList<>();    // x, z
    private Blast blast = new Blast();
    private int lane = 1, state, ingots, streak;              // state: 0 ready, 1 running, 2 crashed
    private float laneX, y, vy, slide, speed = START_SPEED, run, distance, nextSpawn = 30, crashT, got = 9;     // got: seconds since the last ingot
    private boolean boom;                                     // a TNT blast is playing
    private float boomT, boomZ;
    private final SprintArt art = new SprintArt();
    private long last = System.currentTimeMillis();

    public SolarSprint(Screen parent) {
        super(parent);
        reset();
    }

    private void reset() {
        things.clear(); trees.clear(); blast = new Blast();
        for (int i = 0; i < 26; i++) trees.add(new float[]{(rnd.nextBoolean() ? -1 : 1) * (5 + rnd.nextFloat() * 6), -i * 4.5f - rnd.nextFloat() * 3});
        lane = 1; laneX = 0; y = 0; vy = 0; slide = 0; speed = START_SPEED; distance = 0; ingots = 0; streak = 0; got = 9; state = 0;
        crashT = 0; boom = false; boomT = 0;
        // the track is already full when you start: the first row is a second and a half away
        float z = -14;
        for (; z > -60; z -= gap()) spawnRow(z);
        nextSpawn = -60 - z;
    }

    @Override protected void drawBackdrop() {}   // the sky is part of the scene

    @Override
    public void removed() { GameSound.close(); super.removed(); }

    @Override
    protected void keyTyped(char c, int key) {
        if (GameSound.key(key)) return;
        if (key == Keyboard.KEY_ESCAPE) { back(); return; }
        if (state == 2) {
            if (boom && boomT < BOOM_TIME) return;     // let the blast play out first
            if (key == Keyboard.KEY_SPACE || key == Keyboard.KEY_R) reset();
            return;
        }
        if (state == 0 && (key == Keyboard.KEY_SPACE || key == Keyboard.KEY_W || key == Keyboard.KEY_UP)) { state = 1; GameSound.play("start", 0.5f, 1.2f); return; }
        int from = lane;
        if (key == Keyboard.KEY_A || key == Keyboard.KEY_LEFT) lane = Math.max(0, lane - 1);
        if (key == Keyboard.KEY_D || key == Keyboard.KEY_RIGHT) lane = Math.min(2, lane + 1);
        if ((key == Keyboard.KEY_SPACE || key == Keyboard.KEY_W || key == Keyboard.KEY_UP) && y <= 0.001f) { vy = JUMP; slide = 0; if (state == 1) GameSound.play("jump", 0.35f, 0.8f); }
        if (key == Keyboard.KEY_S || key == Keyboard.KEY_DOWN) { slide = 0.75f; if (y > 0) vy = -14; if (state == 1) GameSound.play("slide", 0.6f, 0.8f); }
        if (lane != from && state == 1) GameSound.play("lane", 0.5f, 1.5f);
    }

    /** Metres to the next row: closer together the faster you are. */
    private float gap() { return Math.max(9, 17 - speed * 0.35f) + rnd.nextFloat() * 6; }

    private void spawnRow(float z) {
        int kinds = rnd.nextInt(10);
        int free = rnd.nextInt(3);                     // always leave one lane passable
        for (int l = 0; l < 3; l++) {
            if (l == free && kinds < 8) {
                if (rnd.nextFloat() < 0.6f) for (int k = 0; k < 4; k++) things.add(new float[]{l, z - k * 1.4f, INGOT, 0});
                continue;
            }
            float r = rnd.nextFloat();
            int kind = r < 0.4f ? FENCE : r < 0.7f ? BEAM : r < 0.92f ? TNT : INGOT;
            if (l == free && kind == TNT) kind = FENCE;     // TNT in all three lanes would be a dead end
            things.add(new float[]{l, z, kind, 0});
        }
    }

    private void step(float dt) {
        if (state == 2) {
            crashT += dt;
            if (y > 0) { vy -= GRAVITY * dt; y = Math.max(0, y + Math.min(0, vy) * dt); }     // hit in mid-air: drop to the ground
            if (boom) { boomT += dt; blast.step(dt); }
            return;
        }
        laneX += ((lane - 1) * LANE - laneX) * Math.min(1, dt * 14);
        if (state != 1) { run += dt * 6; return; }
        speed = Math.min(MAX_SPEED, speed + dt * 0.18f);
        float dz = speed * dt;
        distance += dz;
        float stride = run;
        run += dt * speed * 1.3f;
        got += dt;
        if (y <= 0 && slide <= 0 && (int) (run / Math.PI) != (int) (stride / Math.PI)) GameSound.play("step", 0.18f, 0.95f + rnd.nextFloat() * 0.15f);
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
        if (nextSpawn <= 0) { spawnRow(-60); nextSpawn = gap(); }
        for (int i = things.size() - 1; i >= 0; i--) {
            float[] t = things.get(i);
            if (t[1] > 6) { things.remove(i); continue; }
            if ((int) t[0] != lane || Math.abs(t[1]) > 0.45f || t[3] != 0) continue;
            int kind = (int) t[2];
            if (kind == INGOT) {                   // a row of ingots rings upwards
                streak = got < 0.6f ? streak + 1 : 0;
                t[3] = 1; ingots++; got = 0;
                GameSound.play("ingot", 0.4f, 1f + Math.min(8, streak) * 0.1f);
                continue;
            }
            if (kind == TNT) { t[3] = 2; explode(t[0], t[1]); return; }
            boolean hit = kind == FENCE && y < 0.95f || kind == BEAM && slide <= 0 && y < 1.6f;
            if (hit) crash();
        }
    }

    private void explode(float lane0, float z) {
        boom = true;
        boomT = 0;
        boomZ = z;
        blast = new Blast();
        blast.add((lane0 - 1) * LANE, z, 0);
        for (float[] t : things) {                         // the TNT beside it goes off too
            if ((int) t[2] != TNT || t[3] != 0 || Math.abs(t[1] - z) > 1.5f) continue;
            t[3] = 2;
            blast.add((t[0] - 1) * LANE, t[1], 0.12f + 0.1f * Math.abs(t[0] - lane0));
        }
        crash();
    }

    private void crash() {
        state = 2;
        GameSound.play(boom ? "boom" : "hit", 0.9f, 1f);
        if (!boom) GameSound.play("fall", 0.6f, 1f);
        ClientSettings s = ClientSettings.get();
        if (score() > s.bestSprint) {
            if (s.bestSprint > 0) GameSound.play("win", 0.6f, 1f);
            s.bestSprint = score(); s.persist(); }
    }

    /** Test hooks (AutoTest): start running, and blow up a TNT block in the middle lane. */
    public void testStart() { state = 1; }
    public void testBlast() { things.clear(); things.add(new float[]{2, -0.4f, TNT, 0}); explode(1, -0.4f); }

    private int score() { return (int) distance + ingots * 10; }

    // ------------------------------------------------------------------ drawing

    private static final int[] PLANTS = {SprintArt.TALL_GRASS, SprintArt.TALL_GRASS, SprintArt.TALL_GRASS, SprintArt.POPPY, SprintArt.DANDELION, SprintArt.DAISY};

    private static int mix(int a, int b, float k) {
        int r = 0;
        for (int s = 0; s < 24; s += 8) r |= (int) ((a >> s & 255) * (1 - k) + (b >> s & 255) * k) << s;
        return 0xFF000000 | r;
    }

    /** The theme's sky, a square sun, blocky clouds drifting past and hills on the horizon. */
    private void sky(float w, float h, int haze) {
        boolean day = Theme.LIGHT;
        float hy = art.horizon();
        RenderUtil.gradient(0, 0, w, hy + 1, day ? 0xFF6E9BFF : 0xFF27306B, haze);
        float s = h * 0.1f, x = w * 0.72f - laneX * 3, y = hy * 0.45f;
        art.flat(x - s * 0.8f, y - s * 0.8f, s * 1.6f, s * 1.6f, day ? 0x30FFF3B0 : 0x38FFD0A0);
        art.flat(x - s / 2, y - s / 2, s, s, day ? 0xFFFFF6C8 : 0xFFFFE9C4);
        float cell = Math.max(5, h / 44);
        for (int i = 0; i < 9; i++) {
            float cx = (i * 211 + System.currentTimeMillis() % 1000000 * 0.004f * (1 + i % 3)) % (w + 200) - 120, cy = hy * (0.12f + (i % 4) * 0.17f);
            for (int k = 0, len = 4 + i * 7 % 6; k < len; k++) {
                int up = (k * 3 + i) % 3 == 0 ? 1 : 0;
                art.flat(cx + k * cell, cy - up * cell, cell, cell * (1 + up), day ? 0xD8FFFFFF : 0x70E8C8D8);
            }
        }
        for (int layer = 0; layer < 2; layer++) {
            float step = h / (layer == 0 ? 26f : 34f), slide = laneX * (layer == 0 ? 2 : 4);
            int c = mix(haze, day ? 0x4F8F46 : 0x3B4A4A, layer == 0 ? 0.22f : 0.42f);
            for (int i = -1; i * step < w + step * 2; i++) {
                double n = Math.sin(i * 0.31 + layer * 2.1) + Math.sin(i * 0.13 + 1.7 + layer) * 1.3;
                float up = Math.round(Math.max(0.4, (n + 1.7) * (layer == 0 ? 1.15 : 0.7))) * step * 0.62f;
                art.flat(i * step - slide, hy - up, step + 0.5f, up + 1, c);
            }
        }
    }

    private void drawScene(float w, float h) {
        boolean day = Theme.LIGHT;
        int haze = day ? 0xFFCFE2FF : 0xFFEFA184;
        float shake = boom && boomT < 0.5f ? ((float) Math.sin(boomT * 70) + (float) Math.sin(boomT * 113)) * 0.12f * (1 - boomT / 0.5f) : 0;
        art.begin(w, h, laneX * 0.55f + shake, haze);
        sky(w, h, haze);

        art.flat(0, art.horizon(), w, art.sy(0, SprintArt.FAR) - art.horizon() + 1, haze);     // the last stretch is all haze

        // the ground, row by row: grass, a gravel bed with rails, and raised plank edges
        float off = distance % 1;
        for (int i = -63; i <= 5; i++) {
            float z = i + off;
            int reach = (int) Math.ceil(art.reach(z)) + 4;
            art.row(SprintArt.GRASS, -3.6f - reach, -3.6f, 0, z, 0.96f);
            art.row(SprintArt.GRASS, 3.6f, 3.6f + reach, 0, z, 0.96f);
            art.row(SprintArt.GRAVEL, -2.6f, 2.6f, 0, z, 0.94f);
            for (int l = 0; l < 3; l++) art.row(SprintArt.RAIL, (l - 1) * LANE - 0.5f, (l - 1) * LANE + 0.5f, 0.01f, z, 1f);
            art.hazeRow(z);
            art.box(-3.6f, -2.6f, 0, 0.25f, z, Math.min(z + 1, SprintArt.NEAR - 0.31f), SprintArt.PLANKS, SprintArt.PLANKS, false);
            art.box(2.6f, 3.6f, 0, 0.25f, z, Math.min(z + 1, SprintArt.NEAR - 0.31f), SprintArt.PLANKS, SprintArt.PLANKS, false);
        }

        // everything standing up, from far to near
        List<float[]> order = new ArrayList<>();
        List<Runnable> draws = new ArrayList<>();
        for (int i = -60; i <= 4; i++) {                            // plants grow at fixed places along the way
            long k = (long) Math.floor(distance) - i;
            Random r = new Random(k * 341873128712L);
            for (int j = 0; j < 3; j++) {
                float px = (r.nextBoolean() ? -1 : 1) * (4.1f + r.nextFloat() * 9), pz = i + off + r.nextFloat(), size = 0.7f + r.nextFloat() * 0.25f;
                int kind = PLANTS[r.nextInt(PLANTS.length)];
                if (r.nextFloat() < 0.75f) add(order, draws, pz, () -> art.plant(kind, px, pz, size));
            }
        }
        for (float[] t : trees) {
            if (t[1] < SprintArt.FAR + 2) continue;
            final float x = t[0], z = t[1];
            add(order, draws, z, () -> {
                art.shadow(x, z, 3.4f, 0.9f);
                art.box(x - 0.5f, x + 0.5f, 0, 3, z - 0.5f, z + 0.5f, SprintArt.LOG, SprintArt.LOG_TOP, false);
                art.box(x - 1.5f, x + 1.5f, 3, 5, z - 1.5f, z + 1.5f, SprintArt.LEAVES, SprintArt.LEAVES, false);
                art.box(x - 0.5f, x + 0.5f, 5, 6, z - 0.5f, z + 0.5f, SprintArt.LEAVES, SprintArt.LEAVES, false);
            });
        }
        for (float[] t : things) {
            if (t[1] < SprintArt.FAR + 2 || t[3] != 0) continue;
            final float cx = (t[0] - 1) * LANE, z = t[1];
            final int kind = (int) t[2];
            add(order, draws, z, () -> drawThing(kind, cx, z));
        }
        add(order, draws, 0.1f, this::drawPlayer);
        if (boom) add(order, draws, boomZ + 2, this::drawBlast);
        order.sort(Comparator.comparingDouble(a -> a[0]));
        for (float[] o : order) draws.get((int) o[1]).run();
        art.flush();
        if (boom && boomT < 0.14f) RenderUtil.rect(0, 0, w, h, ((int) (Math.max(0, 1 - boomT / 0.14f) * 170) << 24) | 0xFFFFFF);
    }

    private static void add(List<float[]> order, List<Runnable> draws, float z, Runnable r) { order.add(new float[]{z, draws.size()}); draws.add(r); }

    private void drawThing(int kind, float cx, float z) {
        int wood = SprintArt.PLANKS;
        switch (kind) {
            case FENCE:
                art.shadow(cx, z, 1.3f, 0.7f);
                for (float y : new float[]{0.38f, 0.74f}) art.box(cx - 0.66f, cx + 0.66f, y, y + 0.19f, z - 0.07f, z + 0.07f, wood, wood, false);
                for (int i = -1; i <= 1; i++) art.box(cx + i * 0.6f - 0.125f, cx + i * 0.6f + 0.125f, 0, 1, z - 0.125f, z + 0.125f, wood, wood, false);
                break;
            case BEAM:
                art.shadow(cx, z, 1.5f, 0.7f);
                for (int i = -1; i <= 1; i += 2) art.box(cx + i * 0.6f - 0.125f, cx + i * 0.6f + 0.125f, 0, 1.2f, z - 0.125f, z + 0.125f, wood, wood, false);
                art.box(cx - 0.78f, cx + 0.78f, 1.15f, 2.05f, z - 0.45f, z + 0.45f, SprintArt.LOG, SprintArt.LOG_TOP, true);
                break;
            case TNT:
                art.shadow(cx, z, 1.8f, 1);
                art.box(cx - 0.5f, cx + 0.5f, 0, 2, z - 0.5f, z + 0.5f, SprintArt.TNT, SprintArt.TNT_TOP, false);
                break;
            default: {
                float t = (System.currentTimeMillis() % 1000000) / 1000f;
                art.ingot(cx, 0.62f + (float) Math.sin(t * 3 + z) * 0.06f, z, t * 3.2f + z * 0.35f, 0.62f);
                break;
            }
        }
    }

    /** You, in your own skin, running away from the camera. */
    private void drawPlayer() {
        if (boom) {                                                // thrown up and onto your back
            float fly = Math.min(1, boomT / 0.75f);
            PlayerSkin mine = Skins.mine();
            art.shadow(laneX, 0.5f * fly, 1.1f, 0.5f);
            art.flush();
            art.player(mine.body().texturePath(), mine.model() == PlayerModelType.SLIM, laneX, 2.1f * 4 * fly * (1 - fly) + 0.15f * fly, 0.5f * fly, run, 1, 0, -1.5f * Math.min(1, fly * 1.25f));
            return;
        }
        art.shadow(laneX, 0, 1.1f, Math.max(0.25f, 1 - y * 0.4f));
        art.flush();
        PlayerSkin skin = Skins.mine();
        float fall = state == 2 ? Math.min(1, crashT * 3) * 1.25f : 0, bob = state == 1 && y <= 0 ? (float) Math.abs(Math.sin(run)) * 0.05f : 0;
        art.player(skin.body().texturePath(), skin.model() == PlayerModelType.SLIM, laneX, y + bob + fall * 0.1f, 0, run, state == 1 ? 1 : 0, Math.min(1, slide * 4), fall);
    }

    private void drawBlast() {
        for (Blast.Bit b : blast.bits) {
            if (!blast.on(b)) continue;
            int c = (int) (b.alpha * 255) << 24 | b.colour;
            if (b.kind == Blast.CHIP) art.sprite(SprintArt.TNT, b.x, b.y, b.z, b.size, b.turn, b.u, b.v, 0.25f, c);
            else if (b.kind == Blast.SMOKE) art.sprite(SprintArt.SMOKE + Math.min(3, (int) (b.age * 4)), b.x, b.y, b.z, b.size, 0, 0, 0, 1, c);
            else art.sprite(SprintArt.EXPLOSION + Math.min(7, (int) (b.age * 8)), b.x, b.y, b.z, b.size, 0, 0, 0, 1, c);
        }
    }

    private void drawHud(float w, float h) {
        // the ingots of this run, big, with a little jump at each new one
        String n = String.valueOf(ingots), info = "Score " + score() + "   " + (int) distance + " m   " + String.format("%.0f", speed * 3.6f) + " km/h";
        float cw = Math.max(Text.width(info, 8, Text.SEMIBOLD) + 24, 130), pop = Math.max(0, 1 - got / 0.2f), is = 24 + pop * 5;
        RenderUtil.roundedRect(12, 12, cw, 66, 10, 0x90101418);
        RenderUtil.roundedOutline(12, 12, cw, 66, 10, 1, 0x40FFFFFF);
        art.icon(SprintArt.INGOT, 36 - is / 2, 30 - is / 2, is);
        art.flush();
        Text.draw(n, 54, 30 - Text.height(18) / 2, 18, Text.BOLD, 0xFFFFD54A);
        Text.draw(info, 24, 49, 8, Text.SEMIBOLD, 0xFFFFFFFF);
        Text.draw("Best " + ClientSettings.get().bestSprint, 24, 62, 7, Text.REGULAR, 0xFFC4CCD4);
        if (state == 0) {
            panel(w, h, "Solar Sprint", "A / D switch lanes, Space jumps fences, S slides under beams, dodge the TNT. Space to run!");
        } else if (state == 2 && (!boom || boomT >= BOOM_TIME)) {
            panel(w, h, "Wiped out!", ingots + (ingots == 1 ? " gold ingot" : " gold ingots") + "   Score " + score() + "   Space to run again, Esc to leave");
        }
        GameSound.buttons(this);
    }

    private void panel(float w, float h, String title, String line) {
        float pw = Math.min(w - 40, Math.max(Text.width(title, 18, Text.BOLD), Text.width(line, 9, Text.REGULAR)) + 60), ph = 80;
        float x = w / 2f - pw / 2f, y0 = h * 0.22f;
        RenderUtil.roundedRect(x, y0, pw, ph, 12, 0xB8101418);
        RenderUtil.roundedOutline(x, y0, pw, ph, 12, 1, 0x40FFFFFF);
        Text.centered(title, w / 2f, y0 + 14, 18, Text.BOLD, 0xFFFFFFFF);
        Text.centered(line, w / 2f, y0 + 50, 9, Text.REGULAR, 0xFFE4E8EC);
    }

    @Override
    protected void render(float pt) {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.05f, (now - last) / 1000f);
        last = now;
        GameSound.music("run");
        step(dt);
        drawScene(width, height);
        drawHud(width, height);
    }
}
