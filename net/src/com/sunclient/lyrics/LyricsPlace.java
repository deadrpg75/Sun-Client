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

    /** Lyrics never sit lower than this above the horizon (in the ground) ... */
    static final float LOWEST = 8;
    /** ... and never closer to the middle of your view than this, unless you have stood still looking one way for {@link #STILL_NS}. */
    static final float ASIDE = 35;
    static final long STILL_NS = 5_000_000_000L;
    private float meYaw, mePitch;
    private double meX, meY, meZ;
    private long stillSince;

    /** Where you are and look, every frame: moving or turning starts the 5 seconds again. */
    public void me(float yaw, float pitch, double x, double y, double z) {
        long now = System.nanoTime();
        float turn = Math.abs(((yaw - meYaw) % 360 + 540) % 360 - 180) + Math.abs(pitch - mePitch);
        double moved = (x - meX) * (x - meX) + (y - meY) * (y - meY) + (z - meZ) * (z - meZ);
        if (stillSince == 0 || turn > 10 || moved > 0.04) { stillSince = now; meYaw = yaw; mePitch = pitch; meX = x; meY = y; meZ = z; }
    }

    /** True once you have stood still looking the same way for 5 seconds: only then may lyrics come right in front of you. */
    public boolean settled() { return stillSince != 0 && System.nanoTime() - stillSince >= STILL_NS; }

    /** A direction kept at least {@link #ASIDE} from where you look, on the side it already leans to. */
    private float aside(float az, float yaw) {
        if (settled()) return az;
        float off = ((az - (yaw + 180)) % 360 + 540) % 360 - 180;
        if (Math.abs(off) >= ASIDE) return az;
        return yaw + 180 + (off < 0 || off == 0 && !right ? -ASIDE : ASIDE);
    }

    /**
     * @param mode "Each line" = stays where {@link #jump} put it; "Follow me" = stays put until you turn away from it, then comes round; "View" = always in front of you;
     *             "Fixed" = one direction in the world. {@code yaw} / {@code pitch} are the camera's.
     */
    public void frame(String mode, float yaw, float pitch, float fixed, float height) {
        long now = System.nanoTime();
        float side = settled() ? 0 : right ? ASIDE : -ASIDE;              // beside where you look, until you stand still
        float dt = Math.min(0.1f, (now - last) / 1e9f), to = mode.equals("Fixed") ? fixed : yaw + 180 + side,
                up = Math.max(LOWEST, mode.equals("View") ? Math.min(80, -pitch + height) : height);
        last = now;
        if (placed && mode.equals("Each line")) {                     // stays, but never in front of you or in the ground
            float want = aside(azimuth, yaw);
            float off = ((want - azimuth) % 360 + 540) % 360 - 180;
            azimuth += off * (1 - (float) Math.exp(-dt / 0.35f));
            elevation += (Math.max(LOWEST, elevation) - elevation) * (1 - (float) Math.exp(-dt / 0.2f));
            return;
        }
        if (!placed) { placed = true; azimuth = to; elevation = up; return; }
        float off = ((to - azimuth) % 360 + 540) % 360 - 180;
        if (mode.equals("Follow me")) {
            float view = ((azimuth - (yaw + 180)) % 360 + 540) % 360 - 180;
            if (!settled() && Math.abs(view) < ASIDE - 1) { turning = true; right = view > 0; }      // you turned to face them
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
        float a = side.equals("Centre") ? 0 : right ? angle : -angle;
        if (!settled() && Math.abs(a) < ASIDE) a = a > 0 || a == 0 && right ? ASIDE : -ASIDE;
        azimuth = yaw + 180 + a;
        elevation = Math.max(LOWEST, Math.min(80, -pitch + height));
        this.x = x; this.y = y; this.z = z;
        placed = true;
    }

    /** How much of the line before this one is still to be seen, 1..0. */
    public float leaving() { return jumpedAt == 0 ? 0 : Math.max(0, 1 - (System.nanoTime() - jumpedAt) / 3.5e8f); }
}
