package com.vortexclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;

/**
 * The in-game look, taken from the owner's "main menu" reference: misty blue-grey backdrop,
 * deep slate lettering, cream cards and a terracotta accent.
 */
public final class Theme {
    // light surfaces (title screen)
    public static final int MIST_TOP = 0xFFE3E8EC, MIST_BOTTOM = 0xFFC9D2DA;
    public static final int CREAM = 0xFFEEEBE3, CREAM_HI = 0xFFF7F5F0, CREAM_LO = 0xFFE2DED3;
    public static final int LINE = 0xFFC9C4B8;
    // ink
    public static final int SLATE = 0xFF2F4253, SLATE_DEEP = 0xFF1E2C38, SLATE_SOFT = 0xFF6B7885, SLATE_FAINT = 0xFF9AA4AD;
    // accents
    public static final int TERRACOTTA = 0xFFC8714B, SAGE = 0xFF6E9A5A;

    // backgrounds behind vanilla screens (their labels are white, so these stay dark)
    public static final int SCREEN_TOP = 0xFF34495A, SCREEN_BOTTOM = 0xFF1C2833;
    public static final int WORLD_TOP = 0x702F4253, WORLD_BOTTOM = 0x901C2833;
    public static final int LIST_HEADER = 0xFF1C2833, LIST_BODY = 0x50101A22;

    private Theme() {}

    /** Background for any vanilla screen opened from the title screen. */
    public static void screenBackground(int w, int h) {
        RenderUtil.gradient(0, 0, w, h, SCREEN_TOP, SCREEN_BOTTOM);
        // faint horizon line, echoing the reference's frame
        RenderUtil.rect(0, h * 0.62f, w, 1, 0x14FFFFFF);
    }

    /** Tint over the world behind the pause menu, options, chat-less screens. */
    public static void worldBackground(int w, int h) {
        RenderUtil.gradient(0, 0, w, h, WORLD_TOP, WORLD_BOTTOM);
    }

    /**
     * A vanilla button in the cream style. {@code slider} is the knob position 0..1 for sliders, or -1.
     * Returns the text colour to use.
     */
    public static int button(float x, float y, float w, float h, boolean hover, boolean enabled, float slider) {
        if (!enabled) {
            RenderUtil.roundedRect(x, y, w, h, 3, 0x80EEEBE3);
            return SLATE_FAINT;
        }
        RenderUtil.roundedRect(x, y + 1, w, h, 3, 0x40000000);               // soft drop shadow
        RenderUtil.roundedRect(x, y, w, h, 3, hover ? CREAM_HI : CREAM);
        if (slider >= 0) {
            // thin track along the bottom edge, so the label in the middle stays readable
            float tx = x + 6, tw = w - 12, ty = y + h - 4;
            float kx = tx + Math.max(0f, Math.min(1f, slider)) * tw;
            RenderUtil.roundedRect(tx, ty, tw, 1.5f, 0.75f, LINE);
            RenderUtil.roundedRect(tx, ty, kx - tx, 1.5f, 0.75f, TERRACOTTA);
            RenderUtil.circle(kx, ty + 0.75f, 2.2f, hover ? TERRACOTTA : SLATE);
        } else if (hover) {
            RenderUtil.rect(x + w / 2f - Math.min(24, w / 3f), y + h - 3, Math.min(48, w * 2 / 3f), 1, TERRACOTTA);
        }
        return hover ? TERRACOTTA : SLATE;
    }

    /** Text with extra letter spacing, for the wide-tracked headings in the reference. */
    public static void tracked(String s, float x, float y, float scale, float tracking, int color) {
        FontRenderer f = Minecraft.getMinecraft().fontRendererObj;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(scale, scale, 1f);
        float cx = 0;
        boolean bold = s.startsWith("§l");
        String body = bold ? s.substring(2) : s;
        for (int i = 0; i < body.length(); i++) {
            String ch = (bold ? "§l" : "") + body.charAt(i);
            f.drawString(ch, cx, 0, color, false);
            cx += f.getStringWidth(ch) + tracking;
        }
        GlStateManager.popMatrix();
    }

    public static float trackedWidth(String s, float scale, float tracking) {
        FontRenderer f = Minecraft.getMinecraft().fontRendererObj;
        boolean bold = s.startsWith("§l");
        String body = bold ? s.substring(2) : s;
        float w = 0;
        for (int i = 0; i < body.length(); i++) w += f.getStringWidth((bold ? "§l" : "") + body.charAt(i)) + tracking;
        return (w - tracking) * scale;
    }
}
