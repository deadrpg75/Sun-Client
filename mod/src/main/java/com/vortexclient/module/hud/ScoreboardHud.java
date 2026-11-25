package com.vortexclient.module.hud;

import com.vortexclient.module.HudModule;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ColorSetting;
import com.vortexclient.module.setting.NumberSetting;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.EnumChatFormatting;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * The server's sidebar scoreboard, drawn by Vortex instead of vanilla (see MixinGuiIngameScoreboard).
 *
 * Vanilla draws the lines with colour 0x20FFFFFF, i.e. about 12% alpha. That only looks solid while blending
 * is off; with HUD mods blending is on, so on servers the scoreboard came out faded. Here the text is drawn
 * at full opacity by default, and it can be moved and scaled in the HUD editor like any other element.
 */
public class ScoreboardHud extends HudModule {
    public static ScoreboardHud INSTANCE;
    private static final int PAD = 2;

    public final NumberSetting textOpacity = add(new NumberSetting("Text opacity", 100, 10, 100, 5, "%"));
    public final ColorSetting titleColor = add(new ColorSetting("Title color", 0xFFFFFFFF));
    public final BoolSetting background = add(new BoolSetting("Background", true));
    public final NumberSetting backgroundOpacity = add(new NumberSetting("Background opacity", 40, 0, 100, 5, "%"));
    public final BoolSetting numbers = add(new BoolSetting("Red numbers", true));
    public final BoolSetting shadow = add(new BoolSetting("Text shadow", false));

    public ScoreboardHud() {
        super("Scoreboard", "Server sidebar at full opacity; move, scale and restyle it", true, 1.0f, 0.36f);
        INSTANCE = this;
    }

    private FontRenderer font() { return mc.fontRendererObj; }

    /** The objective vanilla would show: the player's team-colour slot first, then the normal sidebar. */
    private ScoreObjective objective() {
        if (mc.theWorld == null || mc.thePlayer == null) return null;
        Scoreboard sb = mc.theWorld.getScoreboard();
        ScoreObjective obj = null;
        ScorePlayerTeam team = sb.getPlayersTeam(mc.thePlayer.getName());
        if (team != null) {
            int c = team.getChatFormat().getColorIndex();
            if (c >= 0) obj = sb.getObjectiveInDisplaySlot(3 + c);
        }
        return obj != null ? obj : sb.getObjectiveInDisplaySlot(1);
    }

    /** {title, then {name, points} rows top to bottom}, or null when there is nothing to show. */
    private List<String[]> rows(boolean editing) {
        ScoreObjective obj = objective();
        List<String[]> out = new ArrayList<String[]>();
        if (obj == null) {
            if (!editing) return null;
            out.add(new String[]{EnumChatFormatting.YELLOW + "" + EnumChatFormatting.BOLD + "SUN CLIENT", ""});
            for (String[] r : Arrays.asList(new String[]{"Kills: " + EnumChatFormatting.GREEN + "12", "3"},
                    new String[]{"Deaths: " + EnumChatFormatting.RED + "4", "2"}, new String[]{"", "1"},
                    new String[]{EnumChatFormatting.YELLOW + "play.server.net", "0"})) out.add(r);
            return out;
        }
        Scoreboard sb = obj.getScoreboard();
        Collection<Score> sorted = sb.getSortedScores(obj);
        List<Score> list = new ArrayList<Score>();
        for (Score s : sorted) if (s.getPlayerName() != null && !s.getPlayerName().startsWith("#")) list.add(s);
        if (list.size() > 15) list = list.subList(list.size() - 15, list.size());
        out.add(new String[]{obj.getDisplayName(), ""});
        for (int i = list.size() - 1; i >= 0; i--) {
            Score s = list.get(i);
            ScorePlayerTeam t = sb.getPlayersTeam(s.getPlayerName());
            out.add(new String[]{ScorePlayerTeam.formatPlayerName(t, s.getPlayerName()), String.valueOf(s.getScorePoints())});
        }
        return out;
    }

    @Override
    public int getWidth(boolean editing) {
        List<String[]> rows = rows(editing);
        if (rows == null) return 0;
        int w = font().getStringWidth(rows.get(0)[0]);
        for (int i = 1; i < rows.size(); i++) {
            int line = font().getStringWidth(rows.get(i)[0]);
            if (numbers.on()) line += font().getStringWidth(": " + rows.get(i)[1]);
            w = Math.max(w, line);
        }
        return w + PAD * 2;
    }

    @Override
    public int getHeight(boolean editing) {
        List<String[]> rows = rows(editing);
        return rows == null ? 0 : rows.size() * font().FONT_HEIGHT + PAD;
    }

    @Override
    public void render(boolean editing) {
        List<String[]> rows = rows(editing);
        if (rows == null) return;
        int w = getWidth(editing), lh = font().FONT_HEIGHT;
        int bgA = (int) Math.round(backgroundOpacity.get() * 2.55);
        if (background.on() && bgA > 0) {
            int titleA = Math.min(255, bgA + 16);
            Gui.drawRect(0, 0, w, lh + 1, titleA << 24);
            Gui.drawRect(0, lh + 1, w, rows.size() * lh + PAD, bgA << 24);
        }
        int alpha = Math.max(26, (int) Math.round(textOpacity.get() * 2.55)) << 24;
        String title = rows.get(0)[0];
        int titleRgb = titleColor.argb() & 0xFFFFFF;
        font().drawString(title, (w - font().getStringWidth(title)) / 2f, 1, alpha | titleRgb, shadow.on());
        int y = lh + 1;
        for (int i = 1; i < rows.size(); i++) {
            font().drawString(rows.get(i)[0], PAD, y, alpha | 0xFFFFFF, shadow.on());
            if (numbers.on()) {
                String pts = EnumChatFormatting.RED + rows.get(i)[1];
                font().drawString(pts, w - PAD - font().getStringWidth(pts), y, alpha | 0xFFFFFF, shadow.on());
            }
            y += lh;
        }
    }
}
