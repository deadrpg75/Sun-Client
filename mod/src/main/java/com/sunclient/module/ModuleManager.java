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
    public final com.sunclient.module.mods.FovChanger fovChanger;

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
        add(new com.sunclient.module.mods.MenuPause());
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
        add(new com.sunclient.module.mods.Rewind());
        add(new com.sunclient.module.mods.SolarFont());
        add(new com.sunclient.module.mods.BlockOutline());
        add(new com.sunclient.module.mods.WavyCapes());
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
        add(new com.sunclient.module.hud.PvpInfoHud());
        add(new com.sunclient.module.hud.StopwatchHud());
        add(new com.sunclient.module.hud.SessionPlaytimeHud());
        add(new com.sunclient.module.hud.ItemTrackerHud());
        add(new com.sunclient.module.hud.StickyNotesHud());
        add(new com.sunclient.module.hud.WailaHud());
        add(fovChanger = new com.sunclient.module.mods.FovChanger());
        add(new com.sunclient.module.mods.ViewBobbing());
        add(new com.sunclient.module.mods.ChunkBorders());
        add(new com.sunclient.module.mods.BossBar());
        add(new com.sunclient.module.mods.FogCustomizer());
        add(new com.sunclient.module.mods.TabEditor());
        add(new com.sunclient.module.mods.MenuBlur());
        add(new com.sunclient.module.mods.GlintColorizer());
        add(new com.sunclient.module.mods.ItemCustomizer());
        add(new com.sunclient.module.mods.Items2D());
        add(new com.sunclient.module.mods.ScrollableTooltips());
        add(new com.sunclient.module.mods.BetterSounds());
        add(new com.sunclient.module.mods.EmojiPicker());
        add(new com.sunclient.module.mods.ChatChannels());
        add(new com.sunclient.module.mods.PackOrganizer());
        add(new com.sunclient.module.mods.TeamView());
        add(new com.sunclient.module.mods.ShinyPots());
        add(new com.sunclient.module.mods.OldVisuals());
        add(new com.sunclient.module.mods.Momentum());
        add(new com.sunclient.module.mods.DamageTint());
        add(new com.sunclient.module.mods.TierTagger());
        add(new com.sunclient.module.mods.Titles());
        add(new com.sunclient.module.mods.ScreenshotUploader());
        add(performance = new Performance());
        // engine work savers; their hooks exist only in the Legacy Fabric build
        if (com.sunclient.platform.Platform.get() != null && "Legacy Fabric".equals(com.sunclient.platform.Platform.get().name()))
            add(new com.sunclient.module.mods.SolarCore());
    }

    private void add(Module m) {
        modules.add(m);
        if (m instanceof TextHud) ((TextHud) m).styleLast();
        if (m instanceof HudModule) hud.add((HudModule) m);
    }

    public List<Module> all() { return Collections.unmodifiableList(modules); }

    public List<HudModule> hud() { return Collections.unmodifiableList(hud); }
}
