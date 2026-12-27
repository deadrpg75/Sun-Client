package com.sunclient.server;

/** A rate limit: {@code burst} at once, refilled evenly over {@code perMs}. */
final class Bucket {
    private final double burst, perMs;
    private double left;
    private long at = System.nanoTime();

    Bucket(int burst, long perMs) { this.burst = left = burst; this.perMs = burst / (double) perMs; }

    synchronized boolean take() {
        long now = System.nanoTime();
        left = Math.min(burst, left + (now - at) / 1e6 * perMs);
        at = now;
        if (left < 1) return false;
        left--;
        return true;
    }
}
