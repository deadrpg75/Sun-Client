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
    final Setting.Bool showTitle = add(new Setting.Bool("Title", true));
    final Setting.Bool hideAddress = add(new Setting.Bool("Hide server address", false));
    final Setting.Num textOpacity = add(new Setting.Num("Text opacity", 100, 10, 100, 5).suffix("%"));
    final Setting.Bool shadow = add(new Setting.Bool("Text shadow", false));
    final Setting.Color background = add(new Setting.Color("Background", 0x4C000000));
    final Setting.Num backgroundOpacity = add(new Setting.Num("Background opacity", 30, 0, 100, 5).suffix("%"));
    final Setting.Color titleBackground = add(new Setting.Color("Title background", 0x66000000));
    final Setting.Num titleOpacity = add(new Setting.Num("Title bar opacity", 40, 0, 100, 5).suffix("%"));
    final Setting.Bool border = add(new Setting.Bool("Border", false));
    final Setting.Color borderColor = add(new Setting.Color("Border color", 0xFFFFFFFF));
    final Setting.Num radius = add(new Setting.Num("Rounded corners", 0, 0, 8, 1).suffix("px"));
    final Setting.Num padding = add(new Setting.Num("Padding", 2, 0, 8, 1).suffix("px"));
    final Setting.Num spacing = add(new Setting.Num("Line spacing", 0, 0, 4, 1).suffix("px"));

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
        int last = names.size() - 1;
        if (hideAddress.on() && last >= 0 && net.minecraft.ChatFormatting.stripFormatting(names.get(last).getString()).replaceAll("[^A-Za-z0-9.-]", "")
                .matches("(?i)[a-z0-9-]+(\\.[a-z0-9-]+)+")) { names.remove(last); scores.remove(last); }
        Font f = mc().font;
        int tw = showTitle.on() ? f.width(title) : 0;
        for (int i = 0; i < names.size(); i++) {
            int lw = f.width(names.get(i)) + (numbers.on() ? 6 + f.width(scores.get(i)) : 0);
            tw = Math.max(tw, lw);
        }
        w = tw + padding.i() * 2;
        h = titleHeight() + names.size() * (9 + spacing.i()) + 1 + padding.i() / 2;
    }

    private int titleHeight() { return showTitle.on() ? 10 + padding.i() / 2 : padding.i() / 2; }

    @Override public int width() { collect(false); return w; }
    @Override public int height() { return h; }

    private static int alpha(int rgb, Setting.Num percent) { return (Math.round(percent.f() * 2.55f) << 24) | (rgb & 0xFFFFFF); }

    @Override
    public void render(GuiGraphicsExtractor g, boolean preview) {
        collect(preview);
        Font f = mc().font;
        int top = titleHeight(), pad = padding.i(), r = radius.i();
        int body = alpha(background.argb(), backgroundOpacity), bar = alpha(titleBackground.argb(), titleOpacity);
        if (r <= 0) {
            if (showTitle.on()) g.fill(0, 0, w, top, bar);
            g.fill(0, showTitle.on() ? top : 0, w, h, body);
        } else {
            com.sunclient.gui.Draw.round(g, 0, 0, w, h, r, body);
            int extra = Math.max(0, (bar >>> 24) - (body >>> 24));
            if (showTitle.on() && extra > 2) com.sunclient.gui.Draw.round(g, 0, 0, w, top, Math.min(r, top / 2), (extra << 24) | (bar & 0xFFFFFF));
        }
        if (border.on()) {
            com.sunclient.ui.RenderUtil.G = g;
            com.sunclient.ui.RenderUtil.roundedOutline(0, 0, w, h, Math.max(0.5f, r), 1, borderColor.argb());
        }
        int white = alpha(0xFFFFFF, textOpacity);
        if (showTitle.on()) g.text(f, title, (w - f.width(title)) / 2, 1 + pad / 4, white, shadow.on());
        for (int i = 0; i < names.size(); i++) {
            int y = top + i * (9 + spacing.i()) + 1;
            g.text(f, names.get(i), pad, y, white, shadow.on());
            if (numbers.on()) g.text(f, scores.get(i), w - pad - f.width(scores.get(i)), y, white, shadow.on());
        }
    }
}
