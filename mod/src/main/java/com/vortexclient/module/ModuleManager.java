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
        add(new InventoryHud());
        add(new PingHud());
        add(new CoordinatesHud());
        add(new ClockHud());
        add(new MusicHud());
        add(new ComboHud());
        add(new ReachHud());
        add(new DirectionHud());
        add(new SpeedHud());
        add(new MemoryHud());
        add(new ServerHud());
        add(new DayHud());
        add(new PackHud());
        add(new com.vortexclient.module.hud.ScoreboardHud());
        add(new com.vortexclient.module.hud.BiomeHud());
        add(new com.vortexclient.module.hud.HeightLimitHud());
        add(new com.vortexclient.module.hud.PotionCounterHud());
        add(new com.vortexclient.module.hud.ItemCounterHud());
        add(new ToggleSprint());
        add(zoom = new Zoom());
        add(new Fullbright());
        add(crosshair = new com.vortexclient.module.mods.Crosshair());
        add(new com.vortexclient.module.mods.FocalPoint());
        add(new com.vortexclient.module.mods.HitColor());
        add(new com.vortexclient.module.mods.Hitboxes());
        add(new com.vortexclient.module.mods.ItemPhysics());
        add(new com.vortexclient.module.mods.SkinLayers3D());
        add(new com.vortexclient.module.mods.HotbarSorter());
        add(new com.vortexclient.module.mods.AfterglowMod());
        add(new com.vortexclient.module.mods.VortexFont());
        add(new com.vortexclient.module.mods.BlockOutline());
        add(new com.vortexclient.module.mods.NoHurtCam());
        add(new com.vortexclient.module.mods.LowFire());
        add(new com.vortexclient.module.mods.TimeChanger());
        add(new com.vortexclient.module.mods.ClearWeather());
        add(new com.vortexclient.module.mods.Skybeat());
        add(new com.vortexclient.module.mods.ChatTimestamps());
        add(new com.vortexclient.module.mods.SunCoach());
        add(new com.vortexclient.module.mods.ChatTweaks());
        add(new com.vortexclient.module.mods.AutoGG());
        add(new com.vortexclient.module.mods.TntCountdown());
        add(new com.vortexclient.module.mods.Waypoints());
        add(new com.vortexclient.module.mods.MotionBlur());
        add(new com.vortexclient.module.mods.ParticleChanger());
        add(new com.vortexclient.module.mods.NickHider());
        add(performance = new Performance());
    }

    private void add(Module m) {
        modules.add(m);
        if (m instanceof HudModule) hud.add((HudModule) m);
    }

    public List<Module> all() { return Collections.unmodifiableList(modules); }

    public List<HudModule> hud() { return Collections.unmodifiableList(hud); }
}
