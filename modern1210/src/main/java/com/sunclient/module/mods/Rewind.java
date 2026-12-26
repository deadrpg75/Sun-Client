package com.sunclient.module.mods;

import com.sunclient.module.Module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.Setting;
import com.sunclient.rewind.ReplayScreen;
import com.sunclient.rewind.Tape;
import net.minecraft.client.Minecraft;

/** Rewind: keeps the last seconds of everyone around you and replays them in 3D. */
public class Rewind extends Module {
    public final Setting.Key key = add(new Setting.Key("Open replay key", () -> com.sunclient.SunClient.REWIND));
    public final Setting.Num length = add(new Setting.Num("Rewind length", 30, 10, 60, 5).suffix(" s"));
    public final Setting.Num range = add(new Setting.Num("Record range", 64, 16, 128, 8).suffix(" blocks"));
    public final Tape tape = new Tape();

    public Rewind() { super("rewind", "Rewind", "Replay the last moments", Category.UTILITY, false); }

    @Override protected void onDisable() { tape.clear(); }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.screen instanceof ReplayScreen || mc.isPaused()) return;
        tape.record(length.get().intValue() * 20, range.get());
    }

    public void open() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!on()) { mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("Turn on Rewind in Solar Mods first"), true); return; }
        if (tape.size() < 10) { mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("Nothing recorded yet"), true); return; }
        mc.setScreen(new ReplayScreen(tape.freeze()));
    }
}
