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

    public final String id;
    public String name, description;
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

    /** Foldable groups of the options page; empty = one plain list. */
    public final List<Section> sections = new ArrayList<>();

    /** The options page: the main options first, then the folding groups (module/Sections). */
    private List<Section> page;

    public List<Section> page() { return page != null ? page : (page = Sections.of(this)); }

    protected Section section(String title, Setting.Bool master, Setting<?>... rows) {
        Section s = new Section(title, master, rows);
        sections.add(s);
        return s;
    }

    /** Threw an error this session (Modules.failed): stays off until the next start. */
    public boolean broken;

    public boolean on() { return enabled && !broken; }

    /** Sets the name and description shown in Solar Mods (1.8.9's wording). */
    @SuppressWarnings("unchecked")
    public <M extends Module> M named(String n, String d) { name = n; description = d; return (M) this; }

    // 1.8.9 names, used by the Solar menus (com.sunclient.ui)
    public String getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public boolean isEnabled() { return enabled; }
    public java.util.List<Setting<?>> getSettings() { return settings; }
    /** The Solar Mods tab: HUD, Mods or Performance (the 1.8.9 categories). */
    /** Icon file in textures/gui/icons: the display name in snake case (the same on every version). */
    public String iconKey() { return name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", ""); }
    public String tab() { return category == Category.HUD ? "HUD" : "Mods"; }

    public void setEnabled(boolean on) {
        if (on == enabled) return;
        enabled = on;
        if (on) onEnable(); else onDisable();
        com.sunclient.config.Config.dirty();
        ProfileTracker.changed();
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
        for (Setting<?> s : settings) { JsonElement v = s.save(); if (v != null) o.add(s.key, v); }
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
