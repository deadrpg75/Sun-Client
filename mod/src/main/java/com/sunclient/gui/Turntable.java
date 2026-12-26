package com.sunclient.gui;

/**
 * Turns a player preview: press the left button on it and drag, all the way round, until you let go (the mouse may
 * leave the card). It turns slowly by itself until you take hold, and again a few seconds after you let go.
 */
final class Turntable {
    private static final float PER_UNIT = 1.6f, IDLE = 30, WAIT = 4;
    private float target, shown, rest = WAIT;
    private int lastX;
    private boolean held, wasDown;

    /** Once per frame; returns the angle in degrees. */
    float frame(boolean over, boolean down, int mouseX, float dt) {
        if (down && !wasDown && over) { held = true; lastX = mouseX; }
        if (!down) held = false;
        wasDown = down;
        if (held) {
            target += (mouseX - lastX) * PER_UNIT;
            lastX = mouseX;
            rest = 0;
        } else {
            rest += dt;
            if (rest > WAIT) target += dt * IDLE;
        }
        shown += (target - shown) * (1 - (float) Math.exp(-dt * 28));
        if (Math.abs(target) > 3600) { float whole = 360 * (int) (target / 360); target -= whole; shown -= whole; }
        return shown;
    }

    String hint() { return held ? "Let go to stop" : "Hold and drag to turn"; }
}
