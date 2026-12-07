package com.vortexclient.gui;

import com.vortexclient.coach.Coach;
import com.vortexclient.module.mods.SunCoach;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Sol AI: a chat window with your PvP coach. Ask how to do a technique, pick from its suggestions, or read your
 * last match report. Drawn in the current theme and sub-theme (Sunrise / Sunset and their styles).
 */
public class SolAIScreen extends VortexScreen {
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

    public SolAIScreen(GuiScreen parent) {
        super(parent);
        if (HISTORY.isEmpty()) {
            List<Coach.Line> hi = new ArrayList<Coach.Line>();
            hi.add(new Coach.Line("title", "Hi, I'm Sol.", null));
            hi.add(new Coach.Line("text", "Ask me how to do any 1.8 PvP technique, like \"how do I w tap\" or \"speed bridging\". "
                    + "After each match I'll also tell you what to work on.", null));
            HISTORY.add(new Msg(false, null, hi));
        }
    }

    /** Opens the window and asks a question straight away (e.g. "/sol how do i w tap"). */
    public SolAIScreen ask(String question) {
        if (question != null && !question.trim().isEmpty()) send(question.trim());
        return this;
    }

    public static void addReport(List<Coach.Line> lines) { HISTORY.add(new Msg(false, null, lines)); }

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
        float w = Math.min(460, width - 24), h = Math.min(330, height - 20);
        float x = (width - w) / 2f, y = (height - h) / 2f;
        hit(x, y, w, h, null);
        Theme.card(x, y, w, h, 12, Theme.alpha(Theme.SURFACE, 0xF4));

        // header
        float hy = y + 20;
        MenuStyle.mark(x + 22, hy, 7);
        Text.draw("Sol AI", x + 36, y + 11, 11, Text.DISPLAY, Theme.INK_STRONG);
        Text.draw("Your 1.8 PvP coach", x + 37 + Text.width("Sol AI", 11, Text.DISPLAY) + 6, y + 14, 7, Text.MEDIUM, Theme.INK_SOFT);
        boolean co = hit(x + w - 28, y + 10, 18, 18, new Runnable() { public void run() { back(); } });
        RenderUtil.roundedRect(x + w - 28, y + 10, 18, 18, 9, co ? Theme.SURFACE_HI : Theme.alpha(Theme.SURFACE_LO, 0xC0));
        Icons.close(x + w - 19, y + 19, co ? Theme.ACCENT : Theme.INK_SOFT);
        RenderUtil.rect(x + 12, y + 36, w - 24, 0.6f, Theme.alpha(Theme.LINE, 0xA0));

        // suggestions and the input box
        float iy = y + h - 34, ih = 22;
        boolean chips = SunCoach.INSTANCE == null || SunCoach.INSTANCE.suggestions.on();
        float listBottom = iy - 6;
        if (chips) {
            String[] sug = {"How do I W-tap?", "My last match", "Bridging", "Escaping combos", "Everything you know"};
            String[] ask = {"how do i w tap", "match", "bridging", "escaping combos", "list"};
            float cx = x + 14, cy = iy - 20;
            for (int i = 0; i < sug.length; i++) {
                float cw = Text.width(sug[i], 7, Text.SEMIBOLD) + 16;
                if (cx + cw > x + w - 14) break;
                final String q = ask[i];
                boolean o = hit(cx, cy, cw, 15, new Runnable() { public void run() { send(q); } });
                float f = fade("sug" + i, o);
                RenderUtil.roundedRect(cx, cy, cw, 15, 7.5f, RenderUtil.lerpColor(Theme.alpha(Theme.SURFACE_LO, 0xE0), Theme.alpha(Theme.ACCENT, 0x40), f));
                Text.centered(sug[i], cx + cw / 2f, cy + (15 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, RenderUtil.lerpColor(Theme.INK, Theme.ACCENT, f));
                cx += cw + 5;
            }
            listBottom = cy - 6;
        }
        RenderUtil.roundedRect(x + 12, iy, w - 24, ih, 11, Theme.alpha(Theme.SURFACE_LO, 0xF0));
        RenderUtil.roundedOutline(x + 12, iy, w - 24, ih, 11, 0.6f, Theme.alpha(Theme.ACCENT, 0x90));
        float ts = 8 * k(), tx = x + 22, ty = iy + (ih - Text.height(ts)) / 2f;
        if (input.isEmpty()) Text.draw("Ask Sol anything…", tx, ty, ts, Text.REGULAR, Theme.INK_FAINT);
        String shown = input;
        while (shown.length() > 0 && Text.width(shown, ts, Text.MEDIUM) > w - 70) shown = shown.substring(1);
        float qw = Text.draw(shown, tx, ty, ts, Text.MEDIUM, Theme.INK_STRONG);
        if ((System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(tx + qw + 0.5f, iy + 5, 0.8f, ih - 10, Theme.ACCENT);
        boolean so = hit(x + w - 34, iy + 2, 20, 18, new Runnable() { public void run() { if (!input.trim().isEmpty()) { send(input.trim()); input = ""; } } });
        RenderUtil.circle(x + w - 24, iy + ih / 2f, 8, input.trim().isEmpty() ? Theme.alpha(Theme.ACCENT, 0x60) : so ? RenderUtil.lerpColor(Theme.ACCENT, 0xFFFFFFFF, 0.15f) : Theme.ACCENT);
        RenderUtil.push();
        RenderUtil.translate(x + w - 24, iy + ih / 2f);
        RenderUtil.scale(-1, 1);
        Icons.arrowLeft(0, 0, 0xFFFFFFFF);
        RenderUtil.pop();

        // the conversation
        viewTop = y + 40;
        viewH = listBottom - viewTop;
        float bw = w - 28;
        float content = 0;
        for (Msg m : HISTORY) content += height(m, bw) + 8;
        scrollMax = Math.max(0, content - viewH);
        if (toBottom) {
            // show the newest answer from its first line (your question just above it, if it fits)
            float last = HISTORY.isEmpty() ? 0 : height(HISTORY.get(HISTORY.size() - 1), bw) + 8;
            float prev = HISTORY.size() < 2 ? 0 : height(HISTORY.get(HISTORY.size() - 2), bw) + 8;
            float start = content - last - (last + prev <= viewH ? prev : 0);
            scroll = scrollTarget = Math.max(0, Math.min(scrollMax, start));
            toBottom = false;
        }
        clip(x + 2, viewTop, w - 4, viewH);
        float my = viewTop - scroll + Math.max(0, viewH - content);
        for (Msg m : HISTORY) {
            float mh = height(m, bw);
            if (my + mh >= viewTop - 4 && my <= viewTop + viewH + 4) draw(m, x + 14, my, bw);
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
