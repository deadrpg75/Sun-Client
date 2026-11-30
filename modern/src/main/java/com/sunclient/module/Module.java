package com.sunclient.module;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.List;

/** A Solar mod: something you switch on and tune. Saved as modules.&lt;id&gt; in config/sunclient.json. */
public abstract class Module {
    public enum Category {
        HUD("HUD"), PVP("PvP"), VISUAL("Visual"), UTILITY("Utility");
        public final String label;
        Category(String l) { label = l; }
    }

    public final String id, name, description;
    public final Category category;
    protected boolean enabled;
    public final boolean defaultOn;
    public final List<Setting<?>> settings = new ArrayList<>();
    /** Short tags shown on the mod's card (e.g. "Mace", "FPS friendly"). */
    public String tag = "";

    protected Module(String id, String name, String description, Category category, boolean defaultOn) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.category = category;
        this.defaultOn = defaultOn;
        this.enabled = defaultOn;
    }

    protected <S extends Setting<?>> S add(S s) { settings.add(s); return s; }

    public boolean on() { return enabled; }

    public void setEnabled(boolean on) {
        if (on == enabled) return;
        enabled = on;
        if (on) onEnable(); else onDisable();
        com.sunclient.config.Config.dirty();
    }

    public void toggle() { setEnabled(!enabled); }

    protected void onEnable() {}
    protected void onDisable() {}
    /** Every client tick while enabled. */
    public void tick() {}

    public Setting<?> setting(String key) {
        for (Setting<?> s : settings) if (s.key.equals(key)) return s;
        return null;
    }

    public JsonObject save() {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        for (Setting<?> s : settings) o.add(s.key, s.save());
        return o;
    }

    /** Loads saved values; keys that aren't there keep their current value (so presets can set only a few). */
    public void load(JsonObject o) {
        if (o == null) return;
        JsonElement en = o.get("enabled");
        if (en instanceof JsonPrimitive) {
            boolean want = en.getAsBoolean();
            if (want != enabled) { enabled = want; if (want) onEnable(); else onDisable(); }
        }
        for (Setting<?> s : settings) if (o.has(s.key)) s.load(o.get(s.key));
    }

    public void resetSettings() {
        for (Setting<?> s : settings) s.reset();
    }
}
