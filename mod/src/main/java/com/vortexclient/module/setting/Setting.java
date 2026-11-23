package com.vortexclient.module.setting;

import com.google.gson.JsonObject;

/** A module option shown in the mod menu and saved to config/vortex.json. */
public abstract class Setting<T> {
    private final String name;
    private final T defaultValue;
    protected T value;

    protected Setting(String name, T defaultValue) {
        this.name = name;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public String getName() { return name; }

    public String getId() { return name.toLowerCase().replaceAll("[^a-z0-9]+", "_"); }

    public T get() { return value; }

    public void set(T value) { this.value = value; }

    public void reset() { set(defaultValue); }

    public abstract void save(JsonObject o);

    public abstract void load(JsonObject o);
}
