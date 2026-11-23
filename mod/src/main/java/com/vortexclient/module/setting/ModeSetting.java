package com.vortexclient.module.setting;

import com.google.gson.JsonObject;

public class ModeSetting extends Setting<String> {
    private final String[] modes;

    public ModeSetting(String name, String... modes) {
        super(name, modes[0]);
        this.modes = modes;
    }

    public boolean is(String mode) { return value.equals(mode); }

    public void cycle(int dir) {
        int idx = 0;
        for (int i = 0; i < modes.length; i++) if (modes[i].equals(value)) idx = i;
        set(modes[(idx + dir + modes.length) % modes.length]);
    }

    @Override
    public void save(JsonObject o) { o.addProperty(getId(), value); }

    @Override
    public void load(JsonObject o) {
        if (!o.has(getId())) return;
        String v = o.get(getId()).getAsString();
        for (String m : modes) if (m.equals(v)) set(v);
    }
}
