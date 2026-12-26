package com.sunclient.module.hud;

import com.sunclient.module.HudModule;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.util.CpsCounter;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

/** WASD + LMB/RMB (with CPS) + space bar, with a short fade when keys are pressed. */
public class KeystrokesHud extends HudModule {
    private static final int K = 22;            // key size
    private static final int G = 2;             // gap
    private static final int W = K * 3 + G * 2; // 70
    private static final int SPACE_H = 12;

    private final BoolSetting showMouse = add(new BoolSetting("Mouse buttons", true));
    private final BoolSetting showCps = add(new BoolSetting("CPS on mouse buttons", true));
    private final BoolSetting showSpace = add(new BoolSetting("Space bar", true));
    private final ColorSetting pressedColor = add(new ColorSetting("Pressed color", 0xFFFFFFFF));
    private final float[] fade = new float[7];

    public KeystrokesHud() { super("Keystrokes", "Shows WASD, mouse and space", true, 0.88f, 0.01f); }

    @Override
    public int getWidth(boolean editing) { return W; }

    @Override
    public int getHeight(boolean editing) {
        int h = K * 2 + G;
        if (showMouse.on()) h += G + K;
        if (showSpace.on()) h += G + SPACE_H;
        return h;
    }

    @Override
    public void render(boolean editing) {
        GameSettings gs = mc.gameSettings;
        key(0, gs.keyBindForward, K + G, 0, K, K, null, -1);
        key(1, gs.keyBindLeft, 0, K + G, K, K, null, -1);
        key(2, gs.keyBindBack, K + G, K + G, K, K, null, -1);
        key(3, gs.keyBindRight, 2 * (K + G), K + G, K, K, null, -1);
        int y = 2 * (K + G);
        if (showMouse.on()) {
            int mw = (W - G) / 2;
            key(4, gs.keyBindAttack, 0, y, mw, K, "LMB", showCps.on() ? CpsCounter.left() : -1);
            key(5, gs.keyBindUseItem, mw + G, y, W - mw - G, K, "RMB", showCps.on() ? CpsCounter.right() : -1);
            y += K + G;
        }
        if (showSpace.on()) key(6, gs.keyBindJump, 0, y, W, SPACE_H, "", -1);
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    private void key(int i, KeyBinding kb, int x, int y, int w, int h, String label, int cps) {
        float target = kb.isKeyDown() ? 1f : 0f;
        fade[i] += (target - fade[i]) * 0.3f;
        int pressed = pressedColor.argb();
        int pressedBg = (pressed & 0xFFFFFF) | 0xD0000000;
        int bg = lerpColor(0x80000000, pressedBg, fade[i]);
        int fg = lerpColor(0xFFFFFFFF, isLight(pressed) ? 0xFF000000 : 0xFFFFFFFF, fade[i]);
        Gui.drawRect(x, y, x + w, y + h, bg);

        FontRenderer font = mc.fontRendererObj;
        if (label != null && label.isEmpty()) { // space bar
            int cx = x + w / 2;
            Gui.drawRect(cx - 14, y + h / 2 - 1, cx + 14, y + h / 2, fg);
            return;
        }
        String text = label != null ? label : com.sunclient.util.Chords.of(kb) != null ? com.sunclient.util.Chords.name(kb) : GameSettings.getKeyDisplayString(kb.getKeyCode());
        if (cps < 0) {
            font.drawString(text, x + (w - font.getStringWidth(text)) / 2, y + (h - 8) / 2, fg);
        } else {
            font.drawString(text, x + (w - font.getStringWidth(text)) / 2, y + 3, fg);
            String c = cps + " CPS";
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + w / 2f, y + 13, 0);
            GlStateManager.scale(0.6f, 0.6f, 1f);
            font.drawString(c, -font.getStringWidth(c) / 2, 0, fg);
            GlStateManager.popMatrix();
        }
    }

    private static boolean isLight(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return r * 0.299 + g * 0.587 + b * 0.114 > 150;
    }

    static int lerpColor(int a, int b, float t) {
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int oa = (int) (aa + (ba - aa) * t), or = (int) (ar + (br - ar) * t);
        int og = (int) (ag + (bg - ag) * t), ob = (int) (ab + (bb - ab) * t);
        return (oa << 24) | (or << 16) | (og << 8) | ob;
    }
}
