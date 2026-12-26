package com.sunclient.module;

import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.Setting;

import java.util.Arrays;
import java.util.List;

/** A group of options that folds open and shut on a mod's options page (mods with many options). */
public final class Section {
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

    /** Name in ClientSettings.openSections. */
    public String key(Module m) { return m.getId() + ":" + title.toLowerCase(java.util.Locale.ROOT); }
}
