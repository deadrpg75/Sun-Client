package com.sunclient.module;

import com.google.gson.JsonObject;
import com.sunclient.module.setting.Setting;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public abstract class Module {
    protected final Minecraft mc = Minecraft.getMinecraft();
    private final String name;
    private final String description;
    private final Category category;
    private final List<Setting<?>> settings = new ArrayList<Setting<?>>();
    private boolean enabled;
    private String fixedId;

    protected Module(String name, String description, Category category, boolean enabledByDefault) {
        this.name = name;
        this.description = description;
        this.category = category;
        this.enabled = enabledByDefault;
    }

    protected <S extends Setting<?>> S add(S setting) {
        settings.add(setting);
        return setting;
    }

    /** Foldable groups of the options page; empty = one plain list. */
    public final List<Section> sections = new ArrayList<>();

    /** The options page: the main options first, then the folding groups (module/Sections). */
    private List<Section> page;

    public List<Section> page() { return page != null ? page : (page = Sections.of(this)); }

    protected Section section(String title, com.sunclient.module.setting.BoolSetting master, Setting<?>... rows) {
        Section s = new Section(title, master, rows);
        sections.add(s);
        return s;
    }

    /** Moves these settings to the end of the options page (shared style rows go after the mod's own options). */
    protected void moveLast(Setting<?>... list) {
        for (Setting<?> s : list) if (settings.remove(s)) settings.add(s);
    }

    public List<Setting<?>> getSettings() { return Collections.unmodifiableList(settings); }

    public String getName() { return name; }

    public String getDescription() { return description; }

    /** Why this mod can't do anything right now, shown in place of its description; null when nothing is wrong. */
    public String problem() { return null; }

    /** For mods that repaint the finished picture: Fast Render and "FBOs off" take that away. */
    protected static String needsFramebuffer() {
        return net.minecraft.client.renderer.OpenGlHelper.isFramebufferEnabled() ? null : "Needs Fast Render off (Video Settings)";
    }

    public Category getCategory() { return category; }

    /** Key used in config/sun.json. */
    public String getId() { return fixedId != null ? fixedId : name.toLowerCase().replaceAll("[^a-z0-9]+", "_"); }

    /** Keeps the config key stable when the display name changes (rebrands). */
    protected Module withId(String id) { fixedId = id; return this; }

    public boolean isEnabled() { return enabled; }

    /** The icon file name: the display name in snake_case (textures/gui/icons/<key>.png). */
    public String iconKey() { return name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", ""); }

    public void setEnabled(boolean value) {
        if (value == enabled) return;
        enabled = value;
        if (value) onEnable(); else onDisable();
        ProfileTracker.changed();
    }

    public void toggle() { setEnabled(!enabled); }

    /** Sets the flag without onEnable / onDisable (presets put it back, then switch it properly). */
    void setEnabledRaw(boolean value) { enabled = value; }

    /** Called once after the config is loaded, for modules that start enabled. */
    public void initialize() { if (enabled) onEnable(); }

    protected void onEnable() {}

    protected void onDisable() {}

    /** Client tick (20/s), only while enabled. */
    public void onTick() {}

    public void save(JsonObject o) {
        o.addProperty("enabled", enabled);
        for (Setting<?> s : settings) s.save(o);
    }

    public void load(JsonObject o) {
        ProfileTracker.begin();                         // loading isn't an edit
        try {
            if (o.has("enabled")) enabled = o.get("enabled").getAsBoolean();
            for (Setting<?> s : settings) s.load(o);
        } finally { ProfileTracker.end(); }
    }
}
