package com.vortexclient.module.mods;

import com.vortexclient.VortexClient;
import com.vortexclient.coach.Coach;
import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.KeySetting;
import com.vortexclient.module.setting.ModeSetting;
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
 * Sol AI: your PvP coach, in its own window (key K by default, or /sol in chat). Ask how to do a technique and it
 * explains it with steps, common mistakes and videos. Everything is answered on your computer.
 *
 * It also records your PvP matches (see coach.match.Recorder). When a match ends, the report goes into the Sol AI
 * window: what to work on, with the technique for each, and what went well. Nothing is shown during a fight.
 */
public class SunCoach extends Module {
    public static SunCoach INSTANCE;
    private Coach coach;
    public final KeySetting key = add(new KeySetting("Open key", VortexClient.SOL_AI));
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
        super("Sol AI", "Your PvP coach: ask how to do a technique, and get a report after each match", Category.MODS, true);
        withId("sun_coach");
        INSTANCE = this;
    }

    public float textScale() { return textSize.is("Small") ? 0.9f : textSize.is("Large") ? 1.15f : 1f; }

    private Coach coach() {
        if (coach == null) {
            try {
                InputStream in = SunCoach.class.getResourceAsStream("/assets/vortex/coach/techniques-1.8.json");
                coach = Coach.load(in);
            } catch (Exception e) {
                VortexClient.LOG.warn("Sol AI: couldn't read the technique library", e);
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
        Coach c = coach();
        if (c == null) { out.add(new Coach.Line("text", "I couldn't load my technique library.", null)); return out; }
        return c.ask(q);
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
        mc.addScheduledTask(new Runnable() { public void run() { mc.displayGuiScreen(new com.vortexclient.gui.SolAIScreen(null).ask(q)); } });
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
        com.vortexclient.gui.SolAIScreen.addReport(r.lines());
        if (!notify.on()) return;
        ChatComponentText t = text("☀ Sol AI: your match report is ready. ", EnumChatFormatting.GOLD, false);
        ChatComponentText open = text("[Open]", EnumChatFormatting.AQUA, true);
        open.getChatStyle().setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/sol"))
                .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText("Opens Sol AI (or press " + key.display() + ")")));
        t.appendSibling(open);
        say(t);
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
                } catch (Exception e) { VortexClient.LOG.warn("Sol AI: couldn't save the match", e); }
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
