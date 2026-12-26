package com.sunclient.module.setting;

import com.google.gson.JsonObject;

/** A module option shown in the mod menu and saved to config/sun.json. */
public abstract class Setting<T> {
    private final String name;
    private final T defaultValue;
    protected T value;

    protected Setting(String name, T defaultValue) {
        this.name = name;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    /** False hides the option's row (it would do nothing right now). */
    public java.util.function.BooleanSupplier visible = () -> true;

    public void when(java.util.function.BooleanSupplier b) { visible = b; }

    public String getName() { return name; }

    public String getId() { return name.toLowerCase().replaceAll("[^a-z0-9]+", "_"); }

    public T get() { return value; }

    public void set(T value) {
        boolean diff = this.value == null ? value != null : !this.value.equals(value);
        this.value = value;
        if (diff) com.sunclient.module.ProfileTracker.changed();
    }

    public void reset() { set(defaultValue); }

    public boolean isDefault() {
        if (defaultValue instanceof Number && get() instanceof Number) return Math.abs(((Number) (Object) defaultValue).doubleValue() - ((Number) (Object) get()).doubleValue()) < 1e-6;
        return defaultValue == null ? get() == null : defaultValue.equals(get());
    }

    public abstract void save(JsonObject o);

    public abstract void load(JsonObject o);
}
