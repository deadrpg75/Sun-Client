package com.sunclient.lyrics;

/** How the lyrics look right now: Skybeat's options in plain values, set again every frame. */
public final class LyricsStyle {
    public String font = "Minecraft", highlight = "Letter by letter", align = "Centre", entrance = "Rise", gradient = "Off", colours = "Custom", behind = "Inverted";
    public int sung = 0xFFFFF0D8, unsung = 0xFFFFF0D8, second = 0xFFFF9A5C, glowColour = 0xFFFFE2B0, shadowColour = 0xFF000000, outlineColour = 0xFF000000, panelColour = 0xFF000000;
    public boolean ownGlow, uppercase, dots = true, clean = true;
    /** Every line gets a place of its own: the line before it is not painted into the same picture. */
    public boolean apart;
    /** 0..1 unless noted. */
    public float opacity = 1, waiting = 0.35f, glow = 0.6f, glowSize = 0.4f, shadow = 0.4f, shadowDistance = 0.3f, shadowBlur = 0.4f, outline = 0, panel = 0,
            emphasis = 1, lift = 0.5f, wave = 0, spacing = 0, lineSpacing = 0.25f, width = 0.7f;
    public int before = 0, after = 0;
    /** The album's colour (RGB), for "Album cover". */
    public int album = 0xFFFFFF, album2 = 0xFFFFFF;
}
