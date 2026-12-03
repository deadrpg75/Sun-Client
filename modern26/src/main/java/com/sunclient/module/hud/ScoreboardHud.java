package com.sunclient.module.hud;

import com.sunclient.module.HudModule;
import com.sunclient.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The server's sidebar scoreboard, movable and restyled: hide the red numbers, background, title bar, shadow. */
public final class ScoreboardHud extends HudModule {
    final Setting.Bool numbers = add(new Setting.Bool("Show numbers", false).help("The red score numbers on the right"));
    final Setting.Color background = add(new Setting.Color("Background", 0x4C000000));
    final Setting.Color titleBackground = add(new Setting.Color("Title background", 0x66000000));
    final Setting.Bool shadow = add(new Setting.Bool("Text shadow", false));

    private static final Comparator<PlayerScoreEntry> ORDER =
            Comparator.comparing(PlayerScoreEntry::value).reversed().thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER);

    private Component title;
    private final List<Component> names = new ArrayList<>(), scores = new ArrayList<>();
    private int w = 90, h = 60;

    public ScoreboardHud() {
        super("scoreboard", "Scoreboard", "The server's sidebar: move it, hide the numbers, change the background.", false, 0.994, 0.5, 1, 0.5);
    }

    private Objective objective() {
        Minecraft mc = mc();
        if (mc.level == null || mc.player == null) return null;
        Scoreboard sb = mc.level.getScoreboard();
        PlayerTeam team = sb.getPlayersTeam(mc.player.getScoreboardName());
        if (team != null) {
            DisplaySlot slot = team.getColor().map(net.minecraft.world.scores.TeamColor::displaySlot).orElse(null);
            if (slot != null && sb.getDisplayObjective(slot) != null) return sb.getDisplayObjective(slot);
        }
        return sb.getDisplayObjective(DisplaySlot.SIDEBAR);
    }

    /** True when the vanilla sidebar should stay hidden (this one draws it). */
    public boolean replacesVanilla() { return on(); }

    @Override public boolean empty() { return objective() == null; }

    private void collect(boolean preview) {
        names.clear(); scores.clear();
        Objective o = objective();
        if (o == null) {
            title = Component.literal("§e§lSUN CLIENT");
            String[] lines = {"", "Kills: §a12", "Deaths: §c3", "", "Map: §bCherry Grove", "", "§esunclient.net"};
            for (int i = 0; i < lines.length; i++) { names.add(Component.literal(lines[i])); scores.add(Component.literal("§c" + (lines.length - i))); }
        } else {
            Scoreboard sb = o.getScoreboard();
            NumberFormat fmt = o.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
            title = com.sunclient.module.Modules.NICK_HIDER.board(o.getDisplayName());
            List<PlayerScoreEntry> list = new ArrayList<>();
            for (PlayerScoreEntry e : sb.listPlayerScores(o)) if (!e.isHidden()) list.add(e);
            list.sort(ORDER);
            for (int i = 0; i < list.size() && i < 15; i++) {
                PlayerScoreEntry e = list.get(i);
                names.add(com.sunclient.module.Modules.NICK_HIDER.board(PlayerTeam.formatNameForTeam(sb.getPlayersTeam(e.owner()), e.ownerName())));
                scores.add(e.formatValue(e.numberFormatOverride() != null ? e.numberFormatOverride() : fmt));
            }
        }
        Font f = mc().font;
        int tw = f.width(title);
        for (int i = 0; i < names.size(); i++) {
            int lw = f.width(names.get(i)) + (numbers.on() ? 6 + f.width(scores.get(i)) : 0);
            tw = Math.max(tw, lw);
        }
        w = tw + 4;
        h = (names.size() + 1) * 9 + 1;
    }

    @Override public int width() { collect(false); return w; }
    @Override public int height() { return h; }

    @Override
    public void render(GuiGraphicsExtractor g, boolean preview) {
        collect(preview);
        Font f = mc().font;
        g.fill(0, 0, w, 10, titleBackground.argb());
        g.fill(0, 10, w, h, background.argb());
        g.text(f, title, (w - f.width(title)) / 2, 1, 0xFFFFFFFF, shadow.on());
        for (int i = 0; i < names.size(); i++) {
            int y = 10 + i * 9 + 1;
            g.text(f, names.get(i), 2, y, 0xFFFFFFFF, shadow.on());
            if (numbers.on()) g.text(f, scores.get(i), w - 2 - f.width(scores.get(i)), y, 0xFFFFFFFF, shadow.on());
        }
    }
}
