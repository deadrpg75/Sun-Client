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

    public final BoolSetting numbers = add(new BoolSetting("Score numbers", false));
    public final BoolSetting showTitle = add(new BoolSetting("Title", true));
    public final ColorSetting titleColor = add(new ColorSetting("Title color", 0xFFFFFFFF));
    public final BoolSetting hideAddress = add(new BoolSetting("Hide server address", false));
    public final NumberSetting textOpacity = add(new NumberSetting("Text opacity", 100, 10, 100, 5, "%"));
    public final BoolSetting shadow = add(new BoolSetting("Text shadow", false));
    public final BoolSetting background = add(new BoolSetting("Background", true));
    public final ColorSetting backgroundColor = add(new ColorSetting("Background color", 0xFF000000));
    public final NumberSetting backgroundOpacity = add(new NumberSetting("Background opacity", 40, 0, 100, 5, "%"));
    public final NumberSetting titleOpacity = add(new NumberSetting("Title bar opacity", 46, 0, 100, 1, "%"));
    public final BoolSetting border = add(new BoolSetting("Border", false));
    public final ColorSetting borderColor = add(new ColorSetting("Border color", 0xFFFFFFFF));
    public final NumberSetting radius = add(new NumberSetting("Rounded corners", 0, 0, 8, 1, "px"));
    public final NumberSetting padding = add(new NumberSetting("Padding", 2, 0, 8, 1, "px"));
    public final NumberSetting spacing = add(new NumberSetting("Line spacing", 0, 0, 4, 1, "px"));

    public ScoreboardHud() {
        super("Scoreboard", "Resize and move the scoreboard, hide the score numbers, and restyle it", true, 1.0f, 0.36f);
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
        if (hideAddress.on() && out.size() > 1 && address(out.get(out.size() - 1)[0])) out.remove(out.size() - 1);
        return out;
    }

    private static boolean address(String line) {
        return EnumChatFormatting.getTextWithoutFormattingCodes(line).replaceAll("[^A-Za-z0-9.-]", "").matches("(?i)[a-z0-9-]+(\\.[a-z0-9-]+)+");
    }

    private int first() { return showTitle.on() ? 0 : 1; }

    private int lineHeight() { return font().FONT_HEIGHT + spacing.getInt(); }

    @Override
    public int getWidth(boolean editing) {
        List<String[]> rows = rows(editing);
        if (rows == null || rows.size() <= first()) return 0;
        int w = showTitle.on() ? font().getStringWidth(rows.get(0)[0]) : 0;
        for (int i = 1; i < rows.size(); i++) {
            int line = font().getStringWidth(rows.get(i)[0]);
            if (numbers.on()) line += font().getStringWidth(": " + rows.get(i)[1]);
            w = Math.max(w, line);
        }
        return w + padding.getInt() * 2;
    }

    @Override
    public int getHeight(boolean editing) {
        List<String[]> rows = rows(editing);
        return rows == null ? 0 : (rows.size() - first()) * lineHeight() + padding.getInt();
    }

    @Override
    public void render(boolean editing) {
        List<String[]> rows = rows(editing);
        if (rows == null) return;
        int w = getWidth(editing), h = getHeight(editing), lh = lineHeight(), pad = padding.getInt();
        float r = radius.getFloat();
        if (background.on()) {
            int rgb = backgroundColor.argb() & 0xFFFFFF;
            int body = ((int) Math.round(backgroundOpacity.get() * 2.55) << 24) | rgb, top = ((int) Math.round(titleOpacity.get() * 2.55) << 24) | rgb;
            int bar = showTitle.on() ? lh + pad / 2 : 0;
            if (r <= 0) {
                if (bar > 0) Gui.drawRect(0, 0, w, bar, top);
                Gui.drawRect(0, bar, w, h, body);
            } else {
                com.vortexclient.gui.RenderUtil.roundedRect(0, 0, w, h, r, body);
                int extra = (top >>> 24) - (body >>> 24);
                if (bar > 0 && extra > 2) com.vortexclient.gui.RenderUtil.roundedRect(0, 0, w, bar, Math.min(r, bar / 2f), (extra << 24) | rgb);
            }
        }
        if (border.on()) com.vortexclient.gui.RenderUtil.roundedOutline(0, 0, w, h, r, 1, borderColor.argb());
        com.vortexclient.util.HudState.clean();
        int alpha = Math.max(26, (int) Math.round(textOpacity.get() * 2.55)) << 24;
        int y = showTitle.on() ? 1 + pad / 4 : pad / 2;
        if (showTitle.on()) {
            String title = rows.get(0)[0];
            font().drawString(title, (w - font().getStringWidth(title)) / 2f, y, alpha | (titleColor.argb() & 0xFFFFFF), shadow.on());
            y = lh + pad / 2;
        }
        for (int i = 1; i < rows.size(); i++) {
            font().drawString(rows.get(i)[0], pad, y, alpha | 0xFFFFFF, shadow.on());
            if (numbers.on()) {
                String pts = EnumChatFormatting.RED + rows.get(i)[1];
                font().drawString(pts, w - pad - font().getStringWidth(pts), y, alpha | 0xFFFFFF, shadow.on());
            }
            y += lh;
        }
    }
}
