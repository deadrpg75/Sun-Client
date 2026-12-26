package com.sunclient.minigame;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Solar Sprint's TNT explosion: puffs of fire turning into grey ones, smoke that rises, and bits of the block flying off. */
final class Blast {
    static final int PUFF = 0, SMOKE = 1, CHIP = 2;

    static final class Bit {
        int kind, colour;
        float x, y, z, vx, vy, vz, born, life, size, turn, spin, u, v;
        /** 0..1 through its life. */
        float age;
        float alpha = 1;
    }

    final List<Bit> bits = new ArrayList<Bit>();
    private final Random rnd = new Random();
    float time;

    /** Another TNT block goes off with its middle at (x, z), {@code wait} seconds from now. */
    void add(float x, float z, float wait) {
        for (int i = 0; i < 15; i++) {
            Bit b = bit(PUFF, x, 0.9f, z, 1.1f, wait + (i < 5 ? 0 : rnd.nextFloat() * 0.38f), 0.32f + rnd.nextFloat() * 0.25f);
            b.size = (i < 5 ? 2.2f : 1.3f) + rnd.nextFloat() * 1.2f;
            b.colour = i < 5 ? 0xFFE9A8 : i < 9 ? 0xFFB45E : grey(0.62f + rnd.nextFloat() * 0.38f);
        }
        for (int i = 0; i < 26; i++) {
            Bit b = bit(SMOKE, x, 0.8f, z, 0.8f, wait + rnd.nextFloat() * 0.3f, 0.7f + rnd.nextFloat() * 1.1f);
            push(b, 2f + rnd.nextFloat() * 4);
            b.size = 0.3f + rnd.nextFloat() * 0.45f;
            b.colour = grey(0.16f + rnd.nextFloat() * 0.4f);
        }
        for (int i = 0; i < 34; i++) {
            Bit b = bit(CHIP, x, 0.9f, z, 0.7f, wait, 0.9f + rnd.nextFloat() * 1.1f);
            push(b, 3f + rnd.nextFloat() * 5);
            b.vy = 2.5f + rnd.nextFloat() * 6;
            b.size = 0.1f + rnd.nextFloat() * 0.12f;
            b.colour = grey(0.7f + rnd.nextFloat() * 0.3f);
            b.spin = (rnd.nextFloat() - 0.5f) * 14;
        }
    }

    private Bit bit(int kind, float x, float y, float z, float spread, float born, float life) {
        Bit b = new Bit();
        b.kind = kind;
        b.x = x + (rnd.nextFloat() * 2 - 1) * spread; b.y = y + (rnd.nextFloat() * 2 - 1) * spread * 0.8f; b.z = z + (rnd.nextFloat() * 2 - 1) * spread;
        b.vx = b.x - x; b.vy = b.y - y; b.vz = b.z - z;
        b.born = time + born; b.life = life;
        b.u = rnd.nextInt(4) / 4f; b.v = rnd.nextInt(4) / 4f;
        bits.add(b);
        return b;
    }

    /** Away from the middle at this speed. */
    private static void push(Bit b, float speed) {
        float d = Math.max(0.1f, (float) Math.sqrt(b.vx * b.vx + b.vy * b.vy + b.vz * b.vz));
        b.vx *= speed / d; b.vy *= speed / d; b.vz *= speed / d;
    }

    private static int grey(float k) { int v = (int) (k * 255); return v << 16 | v << 8 | v; }

    void step(float dt) {
        time += dt;
        float drag = (float) Math.exp(-3.2 * dt);
        for (int i = bits.size() - 1; i >= 0; i--) {
            Bit b = bits.get(i);
            if (time < b.born) continue;
            b.age = (time - b.born) / b.life;
            if (b.age >= 1) { bits.remove(i); continue; }
            b.x += b.vx * dt; b.y += b.vy * dt; b.z += b.vz * dt;
            if (b.kind == CHIP) {
                b.vy -= 17 * dt;
                b.turn += b.spin * dt;
                if (b.y < b.size / 2) { b.y = b.size / 2; b.vy = 0; b.vx *= 0.5f; b.vz *= 0.5f; b.spin = 0; }
                b.alpha = Math.min(1, (1 - b.age) * 5);
            } else {
                b.vx *= drag; b.vz *= drag;
                b.vy = b.kind == SMOKE ? b.vy * drag + 1.6f * dt : b.vy * drag;
                b.y = Math.max(b.size * 0.3f, b.y);
            }
        }
        Collections.sort(bits, new java.util.Comparator<Bit>() { @Override public int compare(Bit a, Bit b) { return Float.compare(a.z, b.z); } });
    }

    boolean on(Bit b) { return time >= b.born; }
}
