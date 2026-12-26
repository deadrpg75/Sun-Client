package com.sunclient.lyrics;

/** Where the lyrics hang around you: a direction (compass degrees, elevation) that eases to where it should be. */
public final class LyricsPlace {
    public float azimuth, elevation;
    /** Where the line before this one stands while it fades out. */
    public float oldAzimuth, oldElevation;
    /** Your eyes when the line (and the one before it) took its place, for lines that stay behind when you walk. */
    public double x, y, z, oldX, oldY, oldZ;
    private long jumpedAt;
    private boolean right;
    private final java.util.Random random = new java.util.Random();
    private boolean placed, turning;
    private long last;

    /**
     * @param mode "Each line" = stays where {@link #jump} put it; "Follow me" = stays put until you turn away from it, then comes round; "View" = always in front of you;
     *             "Fixed" = one direction in the world. {@code yaw} / {@code pitch} are the camera's.
     */
    public void frame(String mode, float yaw, float pitch, float fixed, float height) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f), to = mode.equals("Fixed") ? fixed : yaw + 180, up = mode.equals("View") ? Math.max(-80, Math.min(80, -pitch + height)) : height;
        last = now;
        if (placed && mode.equals("Each line")) return;
        if (!placed) { placed = true; azimuth = to; elevation = up; return; }
        float off = ((to - azimuth) % 360 + 540) % 360 - 180;
        if (mode.equals("Follow me")) {
            if (Math.abs(off) > 48) turning = true;
            if (Math.abs(off) < 2) turning = false;
            if (!turning) off = 0;
        }
        azimuth += off * (1 - (float) Math.exp(-dt / (mode.equals("View") ? 0.12f : 0.35f)));
        elevation += (up - elevation) * (1 - (float) Math.exp(-dt / 0.2f));
    }

    /**
     * A new line: it takes its place where you are looking now, {@code angle} degrees to one side.
     *
     * @param side "Random", "Left", "Right", "Taking turns" or "Centre"
     */
    public void jump(float yaw, float pitch, float height, String side, float angle, double x, double y, double z) {
        if (placed) { oldAzimuth = azimuth; oldElevation = elevation; oldX = this.x; oldY = this.y; oldZ = this.z; jumpedAt = System.nanoTime(); }
        right = side.equals("Right") || (side.equals("Random") ? random.nextBoolean() : side.equals("Taking turns") && !right);
        azimuth = yaw + 180 + (side.equals("Centre") ? 0 : right ? angle : -angle);
        elevation = Math.max(-80, Math.min(80, -pitch + height));
        this.x = x; this.y = y; this.z = z;
        placed = true;
    }

    /** How much of the line before this one is still to be seen, 1..0. */
    public float leaving() { return jumpedAt == 0 ? 0 : Math.max(0, 1 - (System.nanoTime() - jumpedAt) / 3.5e8f); }
}
