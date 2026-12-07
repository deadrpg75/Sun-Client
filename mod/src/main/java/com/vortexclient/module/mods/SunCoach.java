package com.vortexclient.module.mods;

import com.vortexclient.VortexClient;
import com.vortexclient.coach.Coach;
import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.coach.match.Analyzer;
import com.vortexclient.coach.match.Match;
import com.vortexclient.coach.match.Recorder;
import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

import java.io.InputStream;

/**
 * Sun Coach: type /coach and a question in chat ("/coach how do i w tap") and it explains the technique, with steps,
 * common mistakes and YouTube videos. Answered on your computer: the message never goes to the server.
 *
 * It also records your PvP matches (see coach.match.Recorder) and, when a match ends, posts a report in chat:
 * what to work on, with the technique for each, and what went well. Nothing is shown during a fight.
 */
public class SunCoach extends Module {
    public static SunCoach INSTANCE;
    private Coach coach;
    public final BoolSetting reports = add(new BoolSetting("Match reports", true));
    public final BoolSetting saveFiles = add(new BoolSetting("Save match files", true));
    private final Recorder recorder = new Recorder(new Recorder.Listener() {
        public void finished(Match m) { report(m); }
    });
    private Analyzer.Report last;

    public SunCoach() {
        super("Sun Coach", "Ask /coach how to do a technique, and get a report after each PvP match", Category.MODS, true);
        INSTANCE = this;
    }

    private Coach coach() {
        if (coach == null) {
            try {
                InputStream in = SunCoach.class.getResourceAsStream("/assets/vortex/coach/techniques-1.8.json");
                coach = Coach.load(in);
            } catch (Exception e) {
                VortexClient.LOG.warn("Sun Coach: couldn't read the technique library", e);
            }
        }
        return coach;
    }

    /** Called for every chat message you send. True if it was a /coach message (then it isn't sent). */
    public static boolean onSend(String message) {
        String m = message.trim();
        String low = m.toLowerCase();
        if (!low.equals("/coach") && !low.startsWith("/coach ")) return false;
        SunCoach s = INSTANCE;
        if (s == null || !s.isEnabled()) {
            say(new ChatComponentText(EnumChatFormatting.GOLD + "☀ Sun Coach is off. " + EnumChatFormatting.GRAY + "Turn it on in Solar Mods (Right Shift)."));
            return true;
        }
        String rest = m.substring(6).trim().toLowerCase();
        if (rest.equals("match") || rest.equals("report") || rest.equals("last match") || rest.equals("match all")) {
            if (s.last == null) say(text("☀ Sun Coach: no match yet. Play a PvP match and the report shows up here when it ends.", EnumChatFormatting.GOLD, false));
            else for (Coach.Line l : s.last.lines(rest.endsWith("all"))) say(line(l));
            return true;
        }
        if (rest.equals("stop") || rest.equals("end")) {
            if (!s.recorder.stop()) say(text("☀ Sun Coach isn't recording a match right now.", EnumChatFormatting.GOLD, false));
            else if (s.last == null) say(text("☀ Match stopped: too few hits to analyse.", EnumChatFormatting.GOLD, false));
            return true;
        }
        Coach c = s.coach();
        if (c == null) return true;
        for (Coach.Line l : c.ask(m.substring(6))) say(line(l));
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
        for (Coach.Line l : r.lines()) say(line(l));
        say(text("/coach match shows this again", EnumChatFormatting.DARK_GRAY, false));
    }

    /** config/vortex/matches/match-….json, keeping the newest 30. */
    private static void save(final Match m) {
        final java.io.File dir = new java.io.File(com.vortexclient.config.ClientSettings.dir(), "matches");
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
                } catch (Exception e) { VortexClient.LOG.warn("Sun Coach: couldn't save the match", e); }
            }
        }, "Sun Coach save");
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
