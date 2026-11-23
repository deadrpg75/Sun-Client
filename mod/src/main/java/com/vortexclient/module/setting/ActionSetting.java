package com.vortexclient.module.setting;

import com.google.gson.JsonObject;

/** A button in the settings list. Not saved. */
public class ActionSetting extends Setting<Runnable> {
    private final String buttonLabel;

    public ActionSetting(String name, String buttonLabel, Runnable action) {
        super(name, action);
        this.buttonLabel = buttonLabel;
    }

    public String getButtonLabel() { return buttonLabel; }

    public void run() { value.run(); }

    @Override
    public void save(JsonObject o) {}

    @Override
    public void load(JsonObject o) {}
}
