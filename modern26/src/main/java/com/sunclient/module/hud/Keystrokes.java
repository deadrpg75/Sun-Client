package com.sunclient.module.hud;

import com.sunclient.gui.Draw;
import com.sunclient.module.HudModule;
import com.sunclient.module.Setting;
import com.sunclient.util.Stats;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** W A S D, mouse buttons (with CPS) and space bar; keys light up and fade when pressed. */
public final class Keystrokes extends HudModule {
    final Setting.Bool mouse = add(new Setting.Bool("Mouse buttons", true));
    final Setting.Bool showCps = add(new Setting.Bool("Show CPS", true));
    final Setting.Bool space = add(new Setting.Bool("Space bar", true));
    final Setting.Color idle = add(new Setting.Color("Key colour", 0x70000000));
    final Setting.Color pressed = add(new Setting.Color("Pressed colour", 0xD0FFFFFF));
    final Setting.Color text = add(new Setting.Color("Text colour", 0xFFFFFFFF));
    final Setting.Color pressedText = add(new Setting.Color("Pressed text colour", 0xFF111111));
    final Setting.Num fade = add(new Setting.Num("Fade", 80, 0, 300, 10).suffix(" ms"));

    private static final int K = 22, G = 2;
    private final float[] glow = new float[7];
    private long last;

    public Keystrokes() {
        super("keystrokes", "Keystrokes", "W A S D, mouse buttons and space, lit while held.", true, 0.006, 0.12, 0, 0);
    }

    @Override public int width() { return K * 3 + G * 2; }

    @Override public int height() {
        int h = K * 2 + G;
        if (mouse.on()) h += G + (showCps.on() ? 22 : 18);
        if (space.on()) h += G + 10;
        return h;
    }

    @Override public void render(GuiGraphicsExtractor g, boolean preview) {
        Minecraft mc = mc();
        long now = System.currentTimeMillis();
        float dt = last == 0 ? 0 : (now - last);
        last = now;
        KeyMapping[] keys = {mc.options.keyUp, mc.options.keyLeft, mc.options.keyDown, mc.options.keyRight,
                mc.options.keyAttack, mc.options.keyUse, mc.options.keyJump};
        float step = fade.f() <= 0 ? 1 : dt / fade.f();
        for (int i = 0; i < keys.length; i++) {
            boolean down = keys[i].isDown();
            glow[i] = down ? Math.min(1, glow[i] + step) : Math.max(0, glow[i] - step);
            if (fade.f() <= 0) glow[i] = down ? 1 : 0;
        }
        key(g, K + G, 0, K, K, label(keys[0], "W"), glow[0]);
        key(g, 0, K + G, K, K, label(keys[1], "A"), glow[1]);
        key(g, K + G, K + G, K, K, label(keys[2], "S"), glow[2]);
        key(g, (K + G) * 2, K + G, K, K, label(keys[3], "D"), glow[3]);
        int y = K * 2 + G * 2;
        int half = (width() - G) / 2;
        if (mouse.on()) {
            int mh = showCps.on() ? 22 : 18;
            mouseKey(g, 0, y, half, mh, "LMB", Stats.cps(0), glow[4]);
            mouseKey(g, half + G, y, width() - half - G, mh, "RMB", Stats.cps(1), glow[5]);
            y += mh + G;
        }
        if (space.on()) {
            box(g, 0, y, width(), 10, glow[6]);
            int c = Draw.mix(text.argb(), pressedText.argb(), glow[6]);
            g.fill(width() / 2 - 9, y + 4, width() / 2 + 9, y + 5, c);
        }
    }

    private void box(GuiGraphicsExtractor g, int x, int y, int w, int h, float t) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        HudModule.box(g, w, h, Draw.mix(idle.argb(), pressed.argb(), t));
        g.pose().popMatrix();
    }

    private void key(GuiGraphicsExtractor g, int x, int y, int w, int h, String s, float t) {
        box(g, x, y, w, h, t);
        drawText(g, s, x + (w - textWidth(s)) / 2 + 1, y + (h - 8) / 2, Draw.mix(text.argb(), pressedText.argb(), t), false);
    }

    private void mouseKey(GuiGraphicsExtractor g, int x, int y, int w, int h, String s, int cps, float t) {
        box(g, x, y, w, h, t);
        int c = Draw.mix(text.argb(), pressedText.argb(), t);
        if (showCps.on()) {
            drawText(g, s, x + (w - textWidth(s)) / 2 + 1, y + 3, c, false);
            g.pose().pushMatrix();
            g.pose().translate(x + w / 2f, y + 13);
            g.pose().scale(0.75f, 0.75f);
            String v = cps + " CPS";
            drawText(g, v, -textWidth(v) / 2, 0, Draw.alpha(c, 0.85f), false);
            g.pose().popMatrix();
        } else {
            drawText(g, s, x + (w - textWidth(s)) / 2 + 1, y + (h - 8) / 2, c, false);
        }
    }

    /** The key's actual binding (so ZQSD layouts show Z Q S D), falling back to the default letter. */
    private static String label(KeyMapping k, String fallback) {
        String s = k.getTranslatedKeyMessage().getString();
        return s.length() <= 3 ? s.toUpperCase(java.util.Locale.ROOT) : fallback;
    }
}
