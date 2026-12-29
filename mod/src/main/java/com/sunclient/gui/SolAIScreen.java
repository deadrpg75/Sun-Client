package com.sunclient.gui;

import com.sunclient.coach.Coach;
import com.sunclient.module.mods.SunCoach;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Sol AI: your PvP coach. Left half = the review of your last game (score, every fight in order, each one folds
 * open); right half = the chat, which starts with what went wrong and what to improve. Ask how to do a technique
 * or anything about the game. Drawn in the current theme.
 */
public class SolAIScreen extends SunScreen {
    /** One message in the conversation. Sol's are coach lines (title, text, steps, links…), yours plain text. */
    public static final class Msg {
        final boolean you;
        final String text;
        final List<Coach.Line> lines;
        Msg(boolean you, String text, List<Coach.Line> lines) { this.you = you; this.text = text; this.lines = lines; }
    }

    /** The conversation, kept while the game runs. */
    public static final List<Msg> HISTORY = new ArrayList<Msg>();
    private static final List<String> sent = new ArrayList<String>();

    private String input = "";
    private int recall = -1;
    private boolean toBottom = true;
    private float viewTop, viewH;
    /** The last game's review (left half), which fights are open, and the left half's own scrolling. */
    public static com.sunclient.coach.match.Analyzer.Report REVIEW;
    private static final java.util.Set<Integer> OPEN = new java.util.HashSet<Integer>();
    private float leftScroll, leftTarget, leftMax, splitX;

    public SolAIScreen(GuiScreen parent) {
        super(parent);
        if (HISTORY.isEmpty()) {
            List<Coach.Line> hi = new ArrayList<Coach.Line>();
            hi.add(new Coach.Line("title", "Hi, I'm Sol.", null));
            hi.add(new Coach.Line("text", "Ask me how to do any 1.8 PvP technique, like \"how do I w tap\" or \"speed bridging\". "
                    + "When a game is over for you, its review shows up on the left and I'll tell you what went wrong.", null));
            HISTORY.add(new Msg(false, null, hi));
        }
    }

    /** Opens the window and asks a question straight away (e.g. "/sol how do i w tap"). */
    public SolAIScreen ask(String question) {
        if (question != null && !question.trim().isEmpty()) send(question.trim());
        return this;
    }

    public static void addReport(List<Coach.Line> lines) { HISTORY.add(new Msg(false, null, lines)); }

    /** A new game's review: shown on the left, its summary starts the chat. */
    public static void review(com.sunclient.coach.match.Analyzer.Report r) {
        REVIEW = r;
        OPEN.clear();
        HISTORY.add(new Msg(false, null, com.sunclient.coach.match.Analyzer.coachLines(r)));
    }

    /** Test only: the review of a saved match file, with these fights open. */
    public static void testReview(String file, int[] open) {
        if (file == null || REVIEW != null) { if (REVIEW != null) for (int i : open) OPEN.add(i); return; }
        try {
            java.io.Reader r = new java.io.InputStreamReader(new java.io.FileInputStream(file), "UTF-8");
            com.sunclient.coach.match.Match m = new com.google.gson.Gson().fromJson(r, com.sunclient.coach.match.Match.class);
            r.close();
            com.sunclient.coach.match.Analyzer.Report rep = com.sunclient.coach.match.Analyzer.analyze(m);
            if (SunCoach.INSTANCE != null) SunCoach.INSTANCE.testLast(rep);
            review(rep);
            for (int i : open) OPEN.add(i);
        } catch (Exception e) { com.sunclient.SunClient.LOG.warn("Sol AI test review failed", e); }
    }

    @Override
    protected void onScroll(int dir) {
        if (mx < splitX) leftTarget += dir * 28;
        else super.onScroll(dir);
    }

    private float k() { return SunCoach.INSTANCE == null ? 1f : SunCoach.INSTANCE.textScale(); }

    private void send(String q) {
        HISTORY.add(new Msg(true, q, null));
        sent.add(q);
        recall = -1;
        if (SunCoach.INSTANCE != null) {
            List<Coach.Line> reply = new ArrayList<Coach.Line>();
            for (Coach.Line l : SunCoach.INSTANCE.answer(q)) if (!(l.kind.equals("title") && clean(l.text).equals("Sol"))) reply.add(l);
            HISTORY.add(new Msg(false, null, reply));
        }
        while (HISTORY.size() > 80) HISTORY.remove(0);
        toBottom = true;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void render(float pt) {
        float w = Math.min(720, width - 24), h = Math.min(380, height - 20);
        float x = (width - w) / 2f, y = (height - h) / 2f;
        hit(x, y, w, h, null);
        Theme.card(x, y, w, h, 12, Theme.alpha(Theme.SURFACE, 0xF4));

        // header: Sol AI + BETA, the score top right
        float hy = y + 20;
        MenuStyle.mark(x + 22, hy, 7);
        Text.draw("Sol AI", x + 36, y + 11, 11, Text.DISPLAY, Theme.INK_STRONG);
        float bx = x + 36 + Text.width("Sol AI", 11, Text.DISPLAY) + 6, bwid = Text.width("BETA", 6, Text.BOLD) + 9;
        RenderUtil.roundedRect(bx, y + 13, bwid, 11, 5.5f, Theme.alpha(Theme.ACCENT, 0x38));
        RenderUtil.roundedOutline(bx, y + 13, bwid, 11, 5.5f, 0.6f, Theme.alpha(Theme.ACCENT, 0xB0));
        Text.centered("BETA", bx + bwid / 2f, y + 13 + (11 - Text.height(6)) / 2f, 6, Text.BOLD, Theme.ACCENT);
        Text.draw("Your PvP coach", bx + bwid + 6, y + 14, 7, Text.MEDIUM, Theme.INK_SOFT);
        boolean co = hit(x + w - 28, y + 10, 18, 18, new Runnable() { public void run() { back(); } });
        RenderUtil.roundedRect(x + w - 28, y + 10, 18, 18, 9, co ? Theme.SURFACE_HI : Theme.alpha(Theme.SURFACE_LO, 0xC0));
        Icons.close(x + w - 19, y + 19, co ? Theme.ACCENT : Theme.INK_SOFT);
        if (REVIEW != null) {
            String n = Integer.toString(REVIEW.score), of = "/100";
            float nw = Text.width(n, 13, Text.DISPLAY), ow = Text.width(of, 7, Text.SEMIBOLD);
            float sx = x + w - 36 - nw - ow;
            Text.draw("Score", sx - Text.width("Score", 7, Text.MEDIUM) - 6, y + 14, 7, Text.MEDIUM, Theme.INK_SOFT);
            Text.draw(n, sx, y + 9, 13, Text.DISPLAY, scoreColor(REVIEW.score));
            Text.draw(of, sx + nw + 1, y + 15, 7, Text.SEMIBOLD, Theme.INK_SOFT);
        }
        RenderUtil.rect(x + 12, y + 36, w - 24, 0.6f, Theme.alpha(Theme.LINE, 0xA0));
        splitX = x + w / 2f;
        RenderUtil.rect(splitX, y + 44, 0.6f, h - 56, Theme.alpha(Theme.LINE, 0xA0));
        review(x + 12, y + 42, w / 2f - 20, h - 52);
        chat(splitX + 8, y, w / 2f - 8, h);
    }

    static int scoreColor(int s) { return s >= 70 ? 0xFF3FBF6F : s >= 45 ? 0xFFE3A33A : 0xFFE0574F; }

    // ------------------------------------------------------------------ left: the review

    private void review(float x, float y, float w, float h) {
        com.sunclient.coach.match.Analyzer.Report r = REVIEW;
        if (r == null) {
            Text.draw("No game yet", x + 4, y + 6, 9.5f, Text.BOLD, Theme.INK_STRONG);
            float ty = y + 22;
            for (String l : Text.wrap("Play a game. When it's over for you (like dying after your bed is gone in Bed Wars), "
                    + "every fight shows up here in order, with a score.", w - 8, 8, Text.REGULAR)) { Text.draw(l, x + 4, ty, 8, Text.REGULAR, Theme.INK_SOFT); ty += Text.height(8) + 1; }
            return;
        }
        leftTarget = Math.max(0, Math.min(leftMax, leftTarget));
        leftScroll += (leftTarget - leftScroll) * 0.35f;
        clip(x - 2, y, w + 4, h);
        float cy = y + 4 - leftScroll, top = cy;
        String head = (r.mode.isEmpty() ? "Your game" : r.mode) + (r.server.isEmpty() || r.server.equals("singleplayer") ? "" : " · " + r.server);
        Text.draw(head, x + 4, cy, 9.5f, Text.BOLD, Theme.INK_STRONG);
        cy += Text.height(9.5f) + 3;
        String res = r.result.equals("lost") ? "Lost" : r.result.equals("won") ? "Won" : "Game over";
        StringBuilder sub = new StringBuilder(res).append(" · ").append(com.sunclient.coach.match.Analyzer.clock(r.seconds * 20))
                .append(" · ").append(r.kills).append(r.kills == 1 ? " kill" : " kills").append(" · ").append(r.deaths).append(r.deaths == 1 ? " death" : " deaths");
        Text.draw(sub.toString(), x + 4, cy, 7.5f, Text.MEDIUM, Theme.INK_SOFT);
        cy += Text.height(7.5f) + 2;
        String stats = "Hits " + r.hitsLanded + " – " + r.hitsTaken + " · Best combo " + r.longestCombo + (r.swings >= 10 ? " · Accuracy " + Math.round(100.0 * r.hitsLanded / r.swings) + "%" : "");
        Text.draw(stats, x + 4, cy, 7.5f, Text.MEDIUM, Theme.INK_SOFT);
        cy += Text.height(7.5f) + 8;
        Text.draw("FIGHTS · " + r.fights2.size(), x + 4, cy, 6.5f, Text.BOLD, Theme.ACCENT);
        cy += Text.height(6.5f) + 5;
        if (r.fights2.isEmpty()) { Text.draw("No fights with other players.", x + 4, cy, 8, Text.REGULAR, Theme.INK_SOFT); cy += 14; }
        for (int i = 0; i < r.fights2.size(); i++) {
            final com.sunclient.coach.match.Analyzer.Fight f = r.fights2.get(i);
            final int idx = i;
            boolean open = OPEN.contains(i);
            float rowH = 20;
            boolean o = hit(x, cy, w, rowH, new Runnable() { public void run() { if (!OPEN.remove(idx)) OPEN.add(idx); } });
            float fo = fade("fight" + i, o);
            RenderUtil.roundedRect(x, cy, w, rowH, 7, RenderUtil.lerpColor(Theme.alpha(Theme.SURFACE_LO, 0xE8), Theme.alpha(Theme.ACCENT, 0x30), fo * 0.6f));
            float ty = cy + (rowH - Text.height(8)) / 2f;
            Text.draw(Integer.toString(i + 1), x + 8, ty, 7.5f, Text.BOLD, Theme.INK_FAINT);
            String who = "vs " + f.who;
            Text.draw(who, x + 22, ty, 8, Text.SEMIBOLD, Theme.INK_STRONG);
            float after = x + 22 + Text.width(who, 8, Text.SEMIBOLD) + 6;
            Text.draw(com.sunclient.coach.match.Analyzer.clock(f.start), after, ty + 0.5f, 7, Text.MEDIUM, Theme.INK_FAINT);
            // right side: result chip, hits, score, chevron
            float rx = x + w - 14;
            RenderUtil.push();
            RenderUtil.translate(rx, cy + rowH / 2f);
            if (open) RenderUtil.rotate(90);
            Icons.chevronRight(0, 0, Theme.INK_SOFT);
            RenderUtil.pop();
            String sc = Integer.toString(f.score);
            rx -= 10 + Text.width(sc, 8, Text.BOLD);
            Text.draw(sc, rx, ty, 8, Text.BOLD, scoreColor(f.score));
            String hits = f.dealt + "–" + f.taken;
            rx -= 8 + Text.width(hits, 7.5f, Text.MEDIUM);
            Text.draw(hits, rx, ty + 0.5f, 7.5f, Text.MEDIUM, Theme.INK_SOFT);
            String label = f.result.equals("won") ? (f.outcome.equals("final") ? "Final kill" : "Won") : f.result.equals("lost") ? "Died" : "Even";
            int col = f.result.equals("won") ? 0xFF3FBF6F : f.result.equals("lost") ? 0xFFE0574F : Theme.INK_SOFT;
            float lw = Text.width(label, 6.5f, Text.BOLD) + 10;
            rx -= 8 + lw;
            RenderUtil.roundedRect(rx, cy + 4.5f, lw, 11, 5.5f, Theme.alpha(col, 0x30));
            Text.centered(label, rx + lw / 2f, cy + 4.5f + (11 - Text.height(6.5f)) / 2f, 6.5f, Text.BOLD, col);
            cy += rowH + 3;
            if (open) {
                float iy = cy + 2;
                String line = "Hits " + f.dealt + " – " + f.taken + " · Best combo " + f.combo + " · Comboed " + f.comboTaken
                        + (f.followUps >= 2 ? " · Sprint hits " + Math.round(100.0 * f.sprintFollowUps / f.followUps) + "%" : "")
                        + " · " + com.sunclient.coach.match.Analyzer.clock(f.start) + "–" + com.sunclient.coach.match.Analyzer.clock(f.end);
                for (String l : Text.wrap(line, w - 24, 7.5f, Text.MEDIUM)) { Text.draw(l, x + 14, iy, 7.5f, Text.MEDIUM, Theme.INK); iy += Text.height(7.5f) + 1; }
                iy += 2;
                for (String n : f.notes)
                    for (String l : Text.wrap("• " + n, w - 24, 7.5f, Text.REGULAR)) { Text.draw(l, x + 14, iy, 7.5f, Text.REGULAR, Theme.INK_SOFT); iy += Text.height(7.5f) + 1; }
                RenderUtil.roundedRect(x + 6, cy, 2, iy - cy, 1, Theme.alpha(Theme.ACCENT, 0xA0));
                cy = iy + 6;
            }
        }
        unclip();
        leftMax = Math.max(0, cy - top - h + 8);
        if (leftMax > 0) {
            float content = cy - top, th = Math.max(16, h * h / content);
            RenderUtil.roundedRect(x + w + 3, y + (h - th) * (leftScroll / leftMax), 2.5f, th, 1.25f, Theme.alpha(Theme.INK_SOFT, 0x60));
        }
    }

    // ------------------------------------------------------------------ right: the chat

    private void chat(float x, float y, float w, float h) {
        float iy = y + h - 34, ih = 22;
        boolean chips = SunCoach.INSTANCE == null || SunCoach.INSTANCE.suggestions.on();
        float listBottom = iy - 6;
        if (chips) {
            String[] sug = REVIEW != null ? new String[]{"Why did I lose?", "My worst fight", "How do I W-tap?", "Bridging"}
                    : new String[]{"How do I W-tap?", "Bridging", "Escaping combos", "Everything you know"};
            String[] ask = REVIEW != null ? new String[]{"why did i lose", "worst fight", "how do i w tap", "bridging"}
                    : new String[]{"how do i w tap", "bridging", "escaping combos", "list"};
            float cx = x + 6, cy = iy - 20;
            for (int i = 0; i < sug.length; i++) {
                float cw = Text.width(sug[i], 7, Text.SEMIBOLD) + 16;
                if (cx + cw > x + w - 12) break;
                final String q = ask[i];
                boolean o = hit(cx, cy, cw, 15, new Runnable() { public void run() { send(q); } });
                float f = fade("sug" + i, o);
                RenderUtil.roundedRect(cx, cy, cw, 15, 7.5f, RenderUtil.lerpColor(Theme.alpha(Theme.SURFACE_LO, 0xE0), Theme.alpha(Theme.ACCENT, 0x40), f));
                Text.centered(sug[i], cx + cw / 2f, cy + (15 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, RenderUtil.lerpColor(Theme.INK, Theme.ACCENT, f));
                cx += cw + 5;
            }
            listBottom = cy - 6;
        }
        float fx = x + 4, fw = w - 16;
        RenderUtil.roundedRect(fx, iy, fw, ih, 11, Theme.alpha(Theme.SURFACE_LO, 0xF0));
        RenderUtil.roundedOutline(fx, iy, fw, ih, 11, 0.6f, Theme.alpha(Theme.ACCENT, 0x90));
        float ts = 8 * k(), tx = fx + 10, ty = iy + (ih - Text.height(ts)) / 2f;
        if (input.isEmpty()) Text.draw(REVIEW != null ? "Ask about your game…" : "Ask Sol anything…", tx, ty, ts, Text.REGULAR, Theme.INK_FAINT);
        String shown = input;
        while (shown.length() > 0 && Text.width(shown, ts, Text.MEDIUM) > fw - 46) shown = shown.substring(1);
        float qw = Text.draw(shown, tx, ty, ts, Text.MEDIUM, Theme.INK_STRONG);
        if ((System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(tx + qw + 0.5f, iy + 5, 0.8f, ih - 10, Theme.ACCENT);
        float sx = fx + fw - 12;
        boolean so = hit(sx - 10, iy + 2, 20, 18, new Runnable() { public void run() { if (!input.trim().isEmpty()) { send(input.trim()); input = ""; } } });
        RenderUtil.circle(sx, iy + ih / 2f, 8, input.trim().isEmpty() ? Theme.alpha(Theme.ACCENT, 0x60) : so ? RenderUtil.lerpColor(Theme.ACCENT, 0xFFFFFFFF, 0.15f) : Theme.ACCENT);
        RenderUtil.push();
        RenderUtil.translate(sx, iy + ih / 2f);
        RenderUtil.scale(-1, 1);
        Icons.arrowLeft(0, 0, 0xFFFFFFFF);
        RenderUtil.pop();

        // the conversation
        viewTop = y + 42;
        viewH = listBottom - viewTop;
        float bw = w - 18;
        float content = 0;
        for (Msg m : HISTORY) content += height(m, bw) + 8;
        scrollMax = Math.max(0, content - viewH);
        if (toBottom) {
            float last = HISTORY.isEmpty() ? 0 : height(HISTORY.get(HISTORY.size() - 1), bw) + 8;
            float prev = HISTORY.size() < 2 ? 0 : height(HISTORY.get(HISTORY.size() - 2), bw) + 8;
            float start = content - last - (last + prev <= viewH ? prev : 0);
            scroll = scrollTarget = Math.max(0, Math.min(scrollMax, start));
            toBottom = false;
        }
        clip(x, viewTop, w - 6, viewH);
        float my = viewTop - scroll + Math.max(0, viewH - content);
        for (Msg m : HISTORY) {
            float mh = height(m, bw);
            if (my + mh >= viewTop - 4 && my <= viewTop + viewH + 4) draw(m, x + 4, my, bw);
            my += mh + 8;
        }
        unclip();
        if (scrollMax > 0) {
            float th = Math.max(16, viewH * viewH / content);
            RenderUtil.roundedRect(x + w - 7, viewTop + (viewH - th) * (scroll / scrollMax), 2.5f, th, 1.25f, Theme.alpha(Theme.INK_SOFT, 0x60));
        }
    }

    private float size(String kind) {
        float k = k();
        if (kind.equals("title")) return 9.5f * k;
        if (kind.equals("label")) return 7.5f * k;
        return 8 * k;
    }

    private static String weight(String kind) {
        if (kind.equals("title")) return Text.BOLD;
        if (kind.equals("label")) return Text.BOLD;
        if (kind.equals("link") || kind.equals("cmd")) return Text.SEMIBOLD;
        return Text.REGULAR;
    }

    private static String clean(String s) {
        s = s.trim();
        return s.startsWith("☀ ") ? s.substring(2) : s;
    }

    private float height(Msg m, float bw) {
        if (m.you) {
            float inner = Math.min(bw * 0.75f, Text.width(m.text, 8 * k(), Text.MEDIUM) + 1);
            return Text.wrap(m.text, Math.max(20, inner), 8 * k(), Text.MEDIUM).size() * (Text.height(8 * k()) + 1) + 12;
        }
        float h = 12, inner = bw - 22;
        for (Coach.Line l : m.lines) {
            float s = size(l.kind);
            h += Text.wrap(clean(l.text), inner, s, weight(l.kind)).size() * (Text.height(s) + 1) + (l.kind.equals("label") ? 5 : 2);
        }
        return h;
    }

    private void draw(Msg m, float x, float y, float bw) {
        float k = k();
        if (m.you) {
            float inner = Math.min(bw * 0.75f, Text.width(m.text, 8 * k, Text.MEDIUM) + 1);
            List<String> ls = Text.wrap(m.text, Math.max(20, inner), 8 * k, Text.MEDIUM);
            float tw = 0;
            for (String l : ls) tw = Math.max(tw, Text.width(l, 8 * k, Text.MEDIUM));
            float bwid = tw + 18, bx = x + bw - bwid, bh = height(m, bw);
            RenderUtil.roundedRect(bx, y, bwid, bh, 9, Theme.ACCENT);
            float ty = y + 6;
            for (String l : ls) { Text.draw(l, bx + 9, ty, 8 * k, Text.MEDIUM, 0xFFFFFFFF); ty += Text.height(8 * k) + 1; }
            return;
        }
        float bh = height(m, bw), inner = bw - 22;
        RenderUtil.roundedRect(x, y, bw, bh, 9, Theme.alpha(Theme.SURFACE_LO, 0xF0));
        RenderUtil.roundedRect(x, y + 6, 2, bh - 12, 1, Theme.ACCENT);
        float ty = y + 6;
        int n = 0;
        for (final Coach.Line l : m.lines) {
            float s = size(l.kind);
            String wgt = weight(l.kind);
            if (l.kind.equals("label")) ty += 3;
            int col = l.kind.equals("title") ? Theme.INK_STRONG : l.kind.equals("label") ? Theme.ACCENT
                    : l.kind.equals("muted") ? Theme.INK_SOFT : l.kind.equals("link") || l.kind.equals("cmd") ? Theme.ACCENT : Theme.INK;
            List<String> wrapped = Text.wrap(clean(l.text), inner, s, wgt);
            float lh = wrapped.size() * (Text.height(s) + 1);
            if (l.kind.equals("link") || l.kind.equals("cmd")) {
                float lw = 0;
                for (String w : wrapped) lw = Math.max(lw, Text.width(w, s, wgt));
                boolean o = hit(x + 11, ty - 1, lw + 2, lh + 1, new Runnable() { public void run() {
                    if (l.url != null) { try { org.lwjgl.Sys.openURL(l.url); } catch (Throwable ignored) {} }
                    else if (l.command != null) send(l.command);
                } });
                if (o) col = RenderUtil.lerpColor(Theme.ACCENT, Theme.INK_STRONG, 0.35f);
                float yy = ty;
                for (String w : wrapped) {
                    Text.draw(w, x + 11, yy, s, wgt, col);
                    RenderUtil.rect(x + 11, yy + Text.height(s) - 0.5f, Text.width(w, s, wgt), 0.6f, Theme.alpha(col, o ? 0xFF : 0x80));
                    yy += Text.height(s) + 1;
                }
            } else {
                float yy = ty;
                for (String w : wrapped) { Text.draw(w, x + 11, yy, s, wgt, col); yy += Text.height(s) + 1; }
            }
            ty += lh + 2;
            n++;
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) { back(); return; }
        if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            if (!input.trim().isEmpty()) { send(input.trim()); input = ""; }
            return;
        }
        if (key == Keyboard.KEY_BACK) { if (!input.isEmpty()) input = input.substring(0, input.length() - 1); return; }
        if (key == Keyboard.KEY_UP && !sent.isEmpty()) {
            recall = recall < 0 ? sent.size() - 1 : Math.max(0, recall - 1);
            input = sent.get(recall);
            return;
        }
        if (key == Keyboard.KEY_DOWN && recall >= 0) {
            recall++;
            input = recall < sent.size() ? sent.get(recall) : "";
            if (recall >= sent.size()) recall = -1;
            return;
        }
        if (GuiScreen.isKeyComboCtrlV(key)) { input = (input + GuiScreen.getClipboardString()).replace('\n', ' '); if (input.length() > 120) input = input.substring(0, 120); return; }
        if (c >= 32 && c != 127 && input.length() < 120) input += c;
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
