package com.sunclient.module.mods;

import com.sunclient.SunClient;
import com.sunclient.coach.Coach;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.KeySetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.coach.match.Analyzer;
import com.sunclient.coach.match.Match;
import com.sunclient.coach.match.Recorder;
import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

import java.io.InputStream;

/**
 * Sol AI: your PvP coach, in its own window (key K by default, or /sol in chat). Ask how to do a technique and it
 * explains it with steps, common mistakes and videos. Everything is answered on your computer.
 *
 * It also records your PvP matches (see coach.match.Recorder). When a match ends, the report goes into the Sol AI
 * window: what to work on, with the technique for each, and what went well. Nothing is shown during a fight.
 */
public class SunCoach extends Module {
    public static SunCoach INSTANCE;
    private Coach coach;
    public final KeySetting key = add(new KeySetting("Open key", SunClient.SOL_AI));
    public final ModeSetting textSize = add(new ModeSetting("Text size", "Normal", "Small", "Large"));
    public final BoolSetting suggestions = add(new BoolSetting("Suggestions", true));
    public final BoolSetting reports = add(new BoolSetting("Match reports", true));
    public final BoolSetting notify = add(new BoolSetting("Tell me in chat when a report is ready", true));
    public final BoolSetting saveFiles = add(new BoolSetting("Save match files", true));
    private final Recorder recorder = new Recorder(new Recorder.Listener() {
        public void finished(Match m) { report(m); }
    });
    private Analyzer.Report last;

    public SunCoach() {
        super("Sol AI", "PvP coach and match reports", Category.MODS, true);
        withId("sun_coach");
        INSTANCE = this;
    }

    /** Test only: the review to answer questions about. */
    public void testLast(Analyzer.Report r) { last = r; }

    public float textScale() { return textSize.is("Small") ? 0.9f : textSize.is("Large") ? 1.15f : 1f; }

    private Coach coach() {
        if (coach == null) {
            try {
                InputStream in = SunCoach.class.getResourceAsStream("/assets/sun/coach/techniques-1.8.json");
                coach = Coach.load(in);
            } catch (Exception e) {
                SunClient.LOG.warn("Sol AI: couldn't read the technique library", e);
            }
        }
        return coach;
    }

    /** Sol's reply to something you typed in the window. */
    public java.util.List<Coach.Line> answer(String q) {
        java.util.List<Coach.Line> out = new java.util.ArrayList<Coach.Line>();
        String rest = q.trim().toLowerCase().replaceAll("[?!.]+$", "");
        if (rest.equals("match") || rest.equals("report") || rest.equals("last match") || rest.equals("my last match") || rest.equals("match all")) {
            if (last == null) out.add(new Coach.Line("text", "No match yet. Play a PvP match and your report shows up here when it ends.", null));
            else out.addAll(last.lines(rest.endsWith("all")));
            return out;
        }
        if (rest.equals("stop") || rest.equals("end match")) {
            boolean was = recorder.stop();
            if (!was) out.add(new Coach.Line("text", "I'm not recording a match right now.", null));
            else if (last == null) out.add(new Coach.Line("text", "Match stopped: too few hits to analyse.", null));
            else out.add(new Coach.Line("text", "Match stopped. Your report is above.", null));
            return out;
        }
        if (last != null) {
            java.util.List<Coach.Line> about = aboutGame(rest);
            if (about != null) return about;
        }
        Coach c = coach();
        if (c == null) { out.add(new Coach.Line("text", "I couldn't load my technique library.", null)); return out; }
        return c.ask(q);
    }

    /** Questions about the last game: a player you fought, why you lost, your worst / best fight, the score. */
    private java.util.List<Coach.Line> aboutGame(String q) {
        java.util.List<Coach.Line> out = new java.util.ArrayList<Coach.Line>();
        java.util.List<Analyzer.Fight> fights = last.fights2;
        for (Analyzer.Fight f : fights) {
            if (f.who.isEmpty() || !q.contains(f.who.toLowerCase(java.util.Locale.ROOT))) continue;
            int n = 0, won = 0, dealt = 0, taken = 0;
            for (Analyzer.Fight g : fights) if (g.who.equals(f.who)) { n++; dealt += g.dealt; taken += g.taken; if (g.result.equals("won")) won++; }
            out.add(new Coach.Line("title", "You vs " + f.who, null));
            out.add(new Coach.Line("text", n + (n == 1 ? " fight" : " fights") + ", you won " + won + ". Hits " + dealt + " – " + taken + ".", null));
            for (Analyzer.Fight g : fights) if (g.who.equals(f.who))
                for (String note : g.notes) out.add(new Coach.Line("step", "[" + Analyzer.clock(g.start) + "] " + note, null));
            return out;
        }
        if (q.contains("why") && (q.contains("lose") || q.contains("lost") || q.contains("die") || q.contains("died"))) {
            Analyzer.Fight worst = worst(fights);
            out.add(new Coach.Line("title", last.result.equals("lost") ? "Why you lost" : "What cost you the most", null));
            if (worst != null) out.add(new Coach.Line("text", "Your hardest fight was against " + worst.who + " at " + Analyzer.clock(worst.start)
                    + " (hits " + worst.dealt + " – " + worst.taken + "). " + worst.notes.get(0), null));
            for (int i = 0; i < Math.min(2, last.problems.size()); i++) {
                Analyzer.Moment p = last.problems.get(i);
                out.add(new Coach.Line("step", "• " + p.title, null));
                out.add(new Coach.Line("muted", p.advice, null));
                if (p.technique != null) out.add(Coach.Line.command("→ Learn: " + p.techniqueName, p.techniqueName));
            }
            if (worst == null && last.problems.isEmpty()) out.add(new Coach.Line("text", "Nothing stands out in the fights I saw.", null));
            return out;
        }
        if (q.contains("worst fight") || q.contains("best fight")) {
            Analyzer.Fight f = q.contains("worst") ? worst(fights) : best(fights);
            if (f == null) { out.add(new Coach.Line("text", "No fights with other players in that game.", null)); return out; }
            out.add(new Coach.Line("title", (q.contains("worst") ? "Worst" : "Best") + " fight: vs " + f.who + " at " + Analyzer.clock(f.start), null));
            out.add(new Coach.Line("text", "Score " + f.score + "/100 · hits " + f.dealt + " – " + f.taken + " · best combo " + f.combo + " · comboed " + f.comboTaken, null));
            for (String note : f.notes) out.add(new Coach.Line("step", "• " + note, null));
            return out;
        }
        if (q.contains("score")) {
            out.add(new Coach.Line("text", "You scored " + last.score + "/100. It comes from how each fight went (hits, combos, who died), "
                    + "minus the biggest mistakes, plus what went well" + (last.result.isEmpty() ? "." : ", and whether you won."), null));
            return out;
        }
        return null;
    }

    private static Analyzer.Fight worst(java.util.List<Analyzer.Fight> fs) {
        Analyzer.Fight w = null;
        for (Analyzer.Fight f : fs) if (w == null || f.score < w.score) w = f;
        return w;
    }

    private static Analyzer.Fight best(java.util.List<Analyzer.Fight> fs) {
        Analyzer.Fight w = null;
        for (Analyzer.Fight f : fs) if (w == null || f.score > w.score) w = f;
        return w;
    }

    /** Called for every chat message you send: /sol (or /coach) opens the Sol AI window instead of being sent. */
    public static boolean onSend(String message) {
        String m = message.trim();
        String low = m.toLowerCase();
        String cmd = low.startsWith("/sol") ? "/sol" : low.startsWith("/coach") ? "/coach" : null;
        if (cmd == null || (low.length() > cmd.length() && low.charAt(cmd.length()) != ' ')) return false;
        SunCoach s = INSTANCE;
        if (s == null || !s.isEnabled()) {
            say(new ChatComponentText(EnumChatFormatting.GOLD + "☀ Sol AI is off. " + EnumChatFormatting.GRAY + "Turn it on in Solar Mods (Right Shift)."));
            return true;
        }
        final String q = m.substring(cmd.length()).trim();
        final net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        // opened after the chat screen closes
        mc.addScheduledTask(new Runnable() { public void run() { mc.displayGuiScreen(new com.sunclient.gui.SolAIScreen(null).ask(q)); } });
        return true;
    }

    // ------------------------------------------------------------------ match recording

    @Override
    public void onTick() { recorder.tick(); }

    public static void onPacketSent(net.minecraft.network.Packet<?> p) {
        SunCoach s = INSTANCE;
        if (s != null && s.isEnabled()) s.recorder.onPacket(p);
    }

    public static void onAttack(net.minecraft.entity.Entity target) {
        SunCoach s = INSTANCE;
        if (s != null && s.isEnabled()) s.recorder.onAttack(target);
    }

    public static void onClick() {
        SunCoach s = INSTANCE;
        if (s != null && s.isEnabled()) s.recorder.onClick();
    }

    public static void onChat(String plain) {
        SunCoach s = INSTANCE;
        if (s != null && s.isEnabled()) s.recorder.onChat(plain);
    }

    private void report(Match m) {
        Analyzer.Report r = Analyzer.analyze(m);
        last = r;
        if (saveFiles.on()) save(m);
        if (!reports.on()) return;
        com.sunclient.gui.SolAIScreen.review(r);
        if (!notify.on()) return;
        ChatComponentText t = text("☀ Sol AI: your game review is ready (" + r.score + "/100). ", EnumChatFormatting.GOLD, false);
        ChatComponentText open = text("[Open]", EnumChatFormatting.AQUA, true);
        open.getChatStyle().setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/sol"))
                .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText("Opens Sol AI (or press " + key.display() + ")")));
        t.appendSibling(open);
        say(t);
    }

    /** config/sun/matches/match-….json, keeping the newest 30. */
    private static void save(final Match m) {
        final java.io.File dir = new java.io.File(com.sunclient.config.ClientSettings.dir(), "matches");
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    dir.mkdirs();
                    String name = "match-" + new java.text.SimpleDateFormat("yyyy-MM-dd-HHmmss").format(new java.util.Date(m.startedAt)) + ".json";
                    java.io.Writer w = new java.io.OutputStreamWriter(new java.io.FileOutputStream(new java.io.File(dir, name)), "UTF-8");
                    try { new com.google.gson.Gson().toJson(m, w); } finally { w.close(); }
                    java.io.File[] all = dir.listFiles();
                    if (all != null && all.length > 30) {
                        java.util.Arrays.sort(all);
                        for (int i = 0; i < all.length - 30; i++) if (all[i].getName().startsWith("match-")) all[i].delete();
                    }
                } catch (Exception e) { SunClient.LOG.warn("Sol AI: couldn't save the match", e); }
            }
        }, "Sol AI save");
        t.setDaemon(true);
        t.start();
    }

    private static IChatComponent line(Coach.Line l) {
        ChatComponentText t;
        if ("title".equals(l.kind)) t = text(l.text, EnumChatFormatting.GOLD, true);
        else if ("label".equals(l.kind)) t = text(l.text, EnumChatFormatting.YELLOW, true);
        else if ("step".equals(l.kind)) t = text("  " + l.text, EnumChatFormatting.WHITE, false);
        else if ("muted".equals(l.kind)) t = text(l.text, EnumChatFormatting.GRAY, false);
        else if ("cmd".equals(l.kind)) {
            t = text(l.text, EnumChatFormatting.AQUA, false);
            t.getChatStyle().setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, l.command))
                    .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText("Click to learn it")));
        }
        else if ("link".equals(l.kind)) {
            t = text("  " + l.text, EnumChatFormatting.AQUA, false);
            t.getChatStyle().setUnderlined(true)
                    .setChatClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, l.url))
                    .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText("Opens in your browser")));
        } else t = text(l.text, EnumChatFormatting.GRAY, false);
        return t;
    }

    private static ChatComponentText text(String s, EnumChatFormatting colour, boolean bold) {
        ChatComponentText t = new ChatComponentText(s);
        t.setChatStyle(new ChatStyle().setColor(colour).setBold(bold));
        return t;
    }

    private static void say(IChatComponent c) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        if (mc.thePlayer != null) mc.thePlayer.addChatMessage(c);
    }
}
