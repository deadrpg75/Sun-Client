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

    /** The height the lyrics hang from: where you last stood. A jump doesn't lift them, so they never pop out of a block and back. */
    private double floor;
    private boolean stood;
    private long meAt;

    /** How far above (or below) you the lyrics hang from right now. */
    public double lift(double y) { return locked ? 0 : floor - y; }

    /**
     * Where you are and look, every frame: moving or turning starts the 5 seconds again.
     *
     * @param stands on the ground, flying, swimming or riding: anything but a jump or a fall
     */
    public void me(float yaw, float pitch, double x, double y, double z, boolean stands) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - meAt) / 1e9f);
        meAt = now;
        if (!stood || Math.abs(y - floor) > 8) { floor = y; stood = true; }          // joined, teleported
        else if (stands) floor += (y - floor) * (1 - Math.exp(-dt / 0.12));          // stairs and slopes: smoothly
        else floor = Math.max(y - 1.6, Math.min(y + 1.6, floor));                    // a long fall takes them along
        y = floor;
        float turn = Math.abs(((yaw - meYaw) % 360 + 540) % 360 - 180) + Math.abs(pitch - mePitch);
        double moved = (x - meX) * (x - meX) + (y - meY) * (y - meY) + (z - meZ) * (z - meZ);
        if (stillSince == 0 || turn > 10 || moved > 0.04) { stillSince = now; meYaw = yaw; mePitch = pitch; meX = x; meY = y; meZ = z; }
    }

    /** True once you have stood still looking the same way for 5 seconds: only then may lyrics come right in front of you. */
    public boolean settled() { return stillSince != 0 && System.nanoTime() - stillSince >= STILL_NS; }

    /** True if you have stood still, looking about the same way, for this long. */
    public boolean still(float seconds) { return stillSince != 0 && System.nanoTime() - stillSince >= seconds * 1e9; }

    // ------------------------------------------------------------------ in your hand, or with the player / sun

    /** The lyrics are {@link #azimuth} / {@link #elevation} away from this direction (0, 0 = the world itself). */
    public float baseAzimuth, baseElevation;
    private boolean locked, dragging;
    private float grabX, grabY;
    private float lowest = LOWEST;

    /**
     * The lowest a line may hang so that its bottom edge clears the horizon, however tall the text is.
     *
     * @param below the text's bottom edge below its middle, as a share of its distance
     */
    public void size(float below) {
        halfTall = (float) Math.toDegrees(Math.atan(Math.max(0, below)));
        lowest = Math.min(60, Math.max(LOWEST, halfTall + 2));
    }

    /** Half the text's height, degrees. */
    private float halfTall;

    /** Every frame while the lyrics hang on the player (or the sun): they keep their place beside it, {@code clear} degrees away from its middle. */
    public void lock(float az, float el, float across, float up, float clear) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        baseAzimuth = az; baseElevation = el;
        if (dragging) return;
        float away = clear + halfTall;                        // tall lines and a big sun must not touch
        if (clear > 0 && Math.abs(across) < clear && Math.abs(up) < away) up = up > 0 ? away : -away;
        if (el + up < lowest && up < 0) up = -up;             // no room under it: above it
        if (!locked || !placed) { locked = placed = true; azimuth = across; elevation = up; return; }
        float k = 1 - (float) Math.exp(-dt / 0.2f);
        azimuth += (across - azimuth) * k;
        elevation += (up - elevation) * k;
    }

    /** A direction seen from a frame that is turned to az / el (x right, y up, -z away). */
    private static double[] into(double[] v, float az, float el) {
        double phi = Math.toRadians(-az), e = Math.toRadians(el), sp = Math.sin(phi), cp = Math.cos(phi), se = Math.sin(e), ce = Math.cos(e);
        return new double[]{v[0] * cp - v[2] * sp, v[0] * sp * se + v[1] * ce + v[2] * cp * se, v[0] * sp * ce - v[1] * se + v[2] * cp * ce};
    }

    private double[] look(float yaw, float pitch) {
        double a = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return into(new double[]{-Math.sin(a) * Math.cos(p), -Math.sin(p), Math.cos(a) * Math.cos(p)}, baseAzimuth, baseElevation);
    }

    /** True if you look at the text. {@code half} = half the picture's width as a share of its distance, {@code box} from the painter. */
    public boolean aimed(float yaw, float pitch, float half, float[] box, float tall) {
        double[] v = into(look(yaw, pitch), azimuth, elevation);
        if (v[2] > -0.05) return false;
        double x = v[0] / -v[2] / half, y = -v[1] / -v[2] / (half * tall);
        return x > box[0] - 0.05 && x < box[2] + 0.05 && y > box[1] - 0.08 && y < box[3] + 0.08;
    }

    public boolean dragging() { return dragging; }

    public void grab(float yaw, float pitch) {
        double[] v = look(yaw, pitch);
        dragging = true;
        grabX = azimuth - (float) Math.toDegrees(Math.atan2(v[0], -v[2]));
        grabY = elevation - (float) Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, v[1]))));
    }

    /** Every frame while you hold it: it goes where you look. */
    public void drag(float yaw, float pitch) {
        double[] v = look(yaw, pitch);
        azimuth = (float) Math.toDegrees(Math.atan2(v[0], -v[2])) + grabX;
        azimuth = ((azimuth % 360) + 540) % 360 - 180;
        elevation = (float) Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, v[1])))) + grabY;
        elevation = Math.max(locked ? -90 : lowest, Math.min(locked ? 90 : 80, elevation));
    }

    public void drop() { dragging = false; }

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
        if (locked) { locked = placed = false; baseAzimuth = baseElevation = 0; }
        if (dragging) { last = now; return; }
        float side = settled() ? 0 : right ? ASIDE : -ASIDE;              // beside where you look, until you stand still
        float dt = Math.min(0.1f, (now - last) / 1e9f), to = mode.equals("Fixed") ? fixed : yaw + 180 + side,
                up = Math.max(lowest, mode.equals("View") ? Math.min(80, -pitch + height) : height);
        last = now;
        if (placed && mode.equals("Each line")) {                     // stays, but never in front of you or in the ground
            float want = aside(azimuth, yaw);
            float off = ((want - azimuth) % 360 + 540) % 360 - 180;
            azimuth += off * (1 - (float) Math.exp(-dt / 0.35f));
            elevation += (Math.max(lowest, elevation) - elevation) * (1 - (float) Math.exp(-dt / 0.2f));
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
    public void jump(float yaw, float pitch, float height, String side, float angle, double x, double z) {
        if (placed) { oldAzimuth = azimuth; oldElevation = elevation; oldX = this.x; oldY = this.y; oldZ = this.z; jumpedAt = System.nanoTime(); }
        right = side.equals("Right") || (side.equals("Random") ? random.nextBoolean() : side.equals("Taking turns") && !right);
        float a = side.equals("Centre") ? 0 : right ? angle : -angle;
        if (!settled() && Math.abs(a) < ASIDE) a = a > 0 || a == 0 && right ? ASIDE : -ASIDE;
        azimuth = yaw + 180 + a;
        elevation = Math.max(lowest, Math.min(80, -pitch + height));
        this.x = x; this.y = floor; this.z = z;
        placed = true;
    }

    /** How much of the line before this one is still to be seen, 1..0. */
    public float leaving() { return jumpedAt == 0 ? 0 : Math.max(0, 1 - (System.nanoTime() - jumpedAt) / (near() ? 1.2e8f : 3.5e8f)); }

    /** The new line stands where the old one did: that one has to go at once, or you would read both on top of each other. */
    private boolean near() { return Math.abs(((azimuth - oldAzimuth) % 360 + 540) % 360 - 180) < 60 && Math.abs(elevation - oldElevation) < 30; }
}
