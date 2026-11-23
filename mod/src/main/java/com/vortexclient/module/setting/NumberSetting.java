package com.vortexclient.module.setting;

import com.google.gson.JsonObject;

/** Slider. {@code suffix} is shown after the value; {@code zeroLabel} replaces 0 (e.g. "Off"). */
public class NumberSetting extends Setting<Double> {
    public final double min, max, step;
    private final String suffix;
    private String zeroLabel;

    public NumberSetting(String name, double def, double min, double max, double step, String suffix) {
        super(name, def);
        this.min = min;
        this.max = max;
        this.step = step;
        this.suffix = suffix;
    }

    public NumberSetting zeroLabel(String label) { this.zeroLabel = label; return this; }

    @Override
    public void set(Double v) {
        double clamped = Math.max(min, Math.min(max, v));
        double stepped = Math.round((clamped - min) / step) * step + min;
        super.set(Math.round(stepped * 1000.0) / 1000.0);
    }

    public int getInt() { return (int) Math.round(value); }

    public float getFloat() { return value.floatValue(); }

    /** Position on the slider, 0..1. */
    public double fraction() { return (value - min) / (max - min); }

    public void setFraction(double f) { set(min + f * (max - min)); }

    public String display() {
        if (zeroLabel != null && value == 0) return zeroLabel;
        String n = step >= 1 ? String.valueOf(getInt()) : String.format("%.1f", value);
        return n + suffix;
    }

    @Override
    public void save(JsonObject o) { o.addProperty(getId(), value); }

    @Override
    public void load(JsonObject o) {
        if (o.has(getId())) set(o.get(getId()).getAsDouble());
    }
}
