package com.sunclient.lyrics;

/** Where the lyrics hang around you: a direction (compass degrees, elevation) that eases to where it should be. */
public final class LyricsPlace {
    public float azimuth, elevation;
    private boolean placed, turning;
    private long last;

    /**
     * @param mode "Ahead" = stays put until you turn away from it, then comes round; "View" = always in front of you;
     *             "Fixed" = one direction in the world. {@code yaw} / {@code pitch} are the camera's.
     */
    public void frame(String mode, float yaw, float pitch, float fixed, float height) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f), to = mode.equals("Fixed") ? fixed : yaw + 180, up = mode.equals("View") ? Math.max(-80, Math.min(80, -pitch + height)) : height;
        last = now;
        if (!placed) { placed = true; azimuth = to; elevation = up; return; }
        float off = ((to - azimuth) % 360 + 540) % 360 - 180;
        if (mode.equals("Ahead")) {
            if (Math.abs(off) > 48) turning = true;
            if (Math.abs(off) < 2) turning = false;
            if (!turning) off = 0;
        }
        azimuth += off * (1 - (float) Math.exp(-dt / (mode.equals("View") ? 0.12f : 0.35f)));
        elevation += (up - elevation) * (1 - (float) Math.exp(-dt / 0.2f));
    }
}
