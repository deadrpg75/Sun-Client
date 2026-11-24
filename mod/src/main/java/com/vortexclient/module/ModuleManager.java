package com.vortexclient.module;

import com.vortexclient.module.hud.*;
import com.vortexclient.module.mods.Fullbright;
import com.vortexclient.module.mods.Performance;
import com.vortexclient.module.mods.ToggleSprint;
import com.vortexclient.module.mods.Zoom;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ModuleManager {
    private final List<Module> modules = new ArrayList<Module>();
    private final List<HudModule> hud = new ArrayList<HudModule>();

    public final Zoom zoom;
    public com.vortexclient.module.mods.Crosshair crosshair;
    public final Performance performance;

    public ModuleManager() {
        add(new FpsHud());
        add(new CpsHud());
        add(new KeystrokesHud());
        add(new ArmorHud());
        add(new PotionHud());
        add(new PingHud());
        add(new CoordinatesHud());
        add(new ClockHud());
        add(new MusicHud());
        add(new ToggleSprint());
        add(zoom = new Zoom());
        add(new Fullbright());
        add(crosshair = new com.vortexclient.module.mods.Crosshair());
        add(performance = new Performance());
    }

    private void add(Module m) {
        modules.add(m);
        if (m instanceof HudModule) hud.add((HudModule) m);
    }

    public List<Module> all() { return Collections.unmodifiableList(modules); }

    public List<HudModule> hud() { return Collections.unmodifiableList(hud); }
}
