package com.vortexclient.module.setting;

import com.google.gson.JsonObject;

public class BoolSetting extends Setting<Boolean> {
    public BoolSetting(String name, boolean def) { super(name, def); }

    public boolean on() { return value; }

    public void toggle() { set(!value); }

    @Override
    public void save(JsonObject o) { o.addProperty(getId(), value); }

    @Override
    public void load(JsonObject o) {
        if (o.has(getId())) set(o.get(getId()).getAsBoolean());
    }
}
