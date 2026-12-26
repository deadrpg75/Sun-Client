package com.sunclient.util;

import com.sunclient.mixin.mods.AccessorScoreboardDraw;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.scoreboard.ScoreObjective;

/** The original scoreboard drawing, handed to HudReplay (kept out of the mixin: anonymous classes inside mixins broke). */
public final class ScoreboardDraw implements Runnable {
    private final GuiIngame gui;
    private final ScoreObjective objective;
    private final ScaledResolution sr;

    public ScoreboardDraw(GuiIngame gui, ScoreObjective objective, ScaledResolution sr) {
        this.gui = gui; this.objective = objective; this.sr = sr;
    }

    @Override public void run() { ((AccessorScoreboardDraw) gui).sun$renderScoreboard(objective, sr); }

    /** The original chat drawing, handed to HudReplay. */
    public static final class Chat implements Runnable {
        private final net.minecraft.client.gui.GuiNewChat chat;
        private final int counter;
        public Chat(net.minecraft.client.gui.GuiNewChat chat, int counter) { this.chat = chat; this.counter = counter; }
        @Override public void run() { chat.drawChat(counter); }
    }
}
