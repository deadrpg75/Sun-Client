package com.vortexclient.module.setting;

import com.google.gson.JsonObject;

/** Saved text that isn't shown as a row in the settings (e.g. a crosshair drawing). */
public class TextSetting extends Setting<String> {
    public TextSetting(String name, String def) { super(name, def); }

    @Override
    public void save(JsonObject o) { o.addProperty(getId(), value); }

    @Override
    public void load(JsonObject o) {
        if (o.has(getId())) set(o.get(getId()).getAsString());
    }
}
