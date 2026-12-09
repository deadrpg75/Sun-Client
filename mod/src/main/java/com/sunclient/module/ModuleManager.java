package com.sunclient.module;

import com.sunclient.module.hud.*;
import com.sunclient.module.mods.Fullbright;
import com.sunclient.module.mods.Performance;
import com.sunclient.module.mods.ToggleSprint;
import com.sunclient.module.mods.Zoom;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ModuleManager {
    private final List<Module> modules = new ArrayList<Module>();
    private final List<HudModule> hud = new ArrayList<HudModule>();

    public final Zoom zoom;
    public com.sunclient.module.mods.Crosshair crosshair;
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
        add(new com.sunclient.module.hud.ScoreboardHud());
        add(new com.sunclient.module.hud.BiomeHud());
        add(new com.sunclient.module.hud.HeightLimitHud());
        add(new com.sunclient.module.hud.PotionCounterHud());
        add(new com.sunclient.module.hud.ItemCounterHud());
        add(new ToggleSprint());
        add(zoom = new Zoom());
        add(new Fullbright());
        add(crosshair = new com.sunclient.module.mods.Crosshair());
        add(new com.sunclient.module.mods.FocalPoint());
        add(new com.sunclient.module.mods.HitColor());
        add(new com.sunclient.module.mods.Hitboxes());
        add(new com.sunclient.module.mods.ItemPhysics());
        add(new com.sunclient.module.mods.SkinLayers3D());
        add(new com.sunclient.module.mods.HotbarSorter());
        add(new com.sunclient.module.mods.AfterglowMod());
        add(new com.sunclient.module.mods.SolarFont());
        add(new com.sunclient.module.mods.BlockOutline());
        add(new com.sunclient.module.mods.NoHurtCam());
        add(new com.sunclient.module.mods.LowFire());
        add(new com.sunclient.module.mods.TimeChanger());
        add(new com.sunclient.module.mods.ClearWeather());
        add(new com.sunclient.module.mods.Skybeat());
        add(new com.sunclient.module.mods.ChatTimestamps());
        add(new com.sunclient.module.mods.SunCoach());
        add(new com.sunclient.module.mods.ChatTweaks());
        add(new com.sunclient.module.mods.AutoGG());
        add(new com.sunclient.module.mods.TntCountdown());
        add(new com.sunclient.module.mods.Waypoints());
        add(new com.sunclient.module.mods.MotionBlur());
        add(new com.sunclient.module.mods.ParticleChanger());
        add(new com.sunclient.module.mods.NickHider());
        add(performance = new Performance());
    }

    private void add(Module m) {
        modules.add(m);
        if (m instanceof HudModule) hud.add((HudModule) m);
    }

    public List<Module> all() { return Collections.unmodifiableList(modules); }

    public List<HudModule> hud() { return Collections.unmodifiableList(hud); }
}
