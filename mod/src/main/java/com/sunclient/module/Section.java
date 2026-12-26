package com.sunclient.module;

import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.Setting;

import java.util.Arrays;
import java.util.List;

/** A group of options that folds open and shut on a mod's options page (mods with many options). */
public final class Section {
    /** Null = the mod's main options: no box, open unless you shut them. */
    public final String title;
    /** Switch shown on the section's own line (null = none). */
    public final BoolSetting master;
    public final List<Setting<?>> rows;
    public java.util.function.BooleanSupplier visible = () -> true;

    Section(String title, BoolSetting master, Setting<?>... rows) {
        this.title = title;
        this.master = master;
        this.rows = Arrays.asList(rows);
    }

    public Section when(java.util.function.BooleanSupplier b) { visible = b; return this; }

    /** A short word on the section's line instead of the number of options. */
    public java.util.function.Supplier<String> note;

    public Section note(java.util.function.Supplier<String> n) { note = n; return this; }

    /** Options a reset touches: not buttons, and not saved work (drawings, layouts) that has no row of its own. */
    private static boolean resets(Setting<?> s) {
        return !(s instanceof com.sunclient.module.setting.ActionSetting)
                && (!(s instanceof com.sunclient.module.setting.TextSetting) || s instanceof com.sunclient.module.setting.TemplateSetting);
    }

    public boolean canReset() { for (Setting<?> s : rows) if (resets(s)) return true; return false; }

    public boolean isDefault() {
        for (Setting<?> s : rows) if (resets(s) && !s.isDefault()) return false;
        return true;
    }

    public void reset() { for (Setting<?> s : rows) if (resets(s)) s.reset(); }

    /** Name in ClientSettings.openSections; the main options are open by default, so for them it means "shut". */
    public String key(Module m) { return m.getId() + ":" + (title == null ? "general shut" : title.toLowerCase(java.util.Locale.ROOT)); }

    public boolean open(Module m) { return com.sunclient.config.ClientSettings.get().sectionOpen(key(m)) != (title == null); }
}
