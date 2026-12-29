package com.sunclient.module.mods;

import com.sunclient.SunClient;
import com.sunclient.coach.Coach;
import com.sunclient.coach.match.Analyzer;
import com.sunclient.coach.match.Match;
import com.sunclient.coach.match.Recorder;
import com.sunclient.module.Module;
import com.sunclient.module.Setting;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sol AI: your PvP coach, in its own window (K by default, /sol in chat, or the orbit). Ask how to do a technique
 * and it explains it with steps, common mistakes and videos. Everything is answered on your computer.
 *
 * It also records your PvP matches (coach.match.Recorder). When a match ends, the report goes into the Sol AI
 * window: what to work on, with the technique for each, and what went well. Nothing is shown during a fight.
 */
public final class SunCoach extends Module {
    public static SunCoach INSTANCE;

    public final Setting.Key key = add(new Setting.Key("Open key", () -> SunClient.SOL_AI));
    public final Setting.Choice textSize = add(new Setting.Choice("Text size", "Normal", "Small", "Normal", "Large"));
    public final Setting.Bool suggestions = add(new Setting.Bool("Suggestions", true));
    public final Setting.Bool reports = add(new Setting.Bool("Match reports", true).help("A report in the Sol AI window after each PvP match"));
    public final Setting.Bool notify = add(new Setting.Bool("Tell me in chat when a report is ready", true));
    public final Setting.Bool saveFiles = add(new Setting.Bool("Save match files", true).help("config/sunclient/matches, the newest 30"));

    private Coach coach;
    private final Recorder recorder = new Recorder(this::report);
    private Analyzer.Report last;

    public SunCoach() {
        super("sun_coach", "Sol AI", "Your personal PvP coach", Category.PVP, true);
        INSTANCE = this;
    }

    /** Test only: the review to answer questions about. */
    public void testLast(Analyzer.Report r) { last = r; }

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

    public float textScale() { return textSize.is("Small") ? 0.9f : textSize.is("Large") ? 1.15f : 1f; }

    private Coach coach() {
        if (coach == null) {
            try (InputStream in = SunCoach.class.getResourceAsStream("/assets/sunclient/coach/techniques-modern.json")) {
                coach = Coach.load(in);
            } catch (Exception e) {
                SunClient.LOG.warn("Sol AI: couldn't read the technique library", e);
            }
        }
        return coach;
    }

    /** Sol's reply to something you typed in the window. */
    public List<Coach.Line> answer(String q) {
        List<Coach.Line> out = new ArrayList<>();
        String rest = q.trim().toLowerCase(Locale.ROOT).replaceAll("[?!.]+$", "");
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
            List<Coach.Line> about = aboutGame(rest);
            if (about != null) return about;
        }
        Coach c = coach();
        if (c == null) { out.add(new Coach.Line("text", "I couldn't load my technique library.", null)); return out; }
        return c.ask(q);
    }

    /** A command you typed (without the slash): /sol and /coach open the window instead of going to the server. */
    public static boolean onCommand(String command) {
        String low = command.trim().toLowerCase(Locale.ROOT);
        String cmd = low.startsWith("sol") ? "sol" : low.startsWith("coach") ? "coach" : null;
        if (cmd == null || (low.length() > cmd.length() && low.charAt(cmd.length()) != ' ')) return false;
        SunCoach s = INSTANCE;
        Minecraft mc = Minecraft.getInstance();
        if (s == null || !s.on()) {
            say(Component.literal("☀ Sol AI is off. ").withStyle(ChatFormatting.GOLD).append(Component.literal("Turn it on in Solar Mods (Right Shift).").withStyle(ChatFormatting.GRAY)));
            return true;
        }
        String q = command.trim().substring(cmd.length()).trim();
        mc.execute(() -> mc.gui.setScreen(new com.sunclient.ui.SolAIScreen(null).ask(q)));
        return true;
    }

    // ------------------------------------------------------------------ match recording

    @Override public void tick() { recorder.tick(); }

    public static void onAttack(Entity target) { if (INSTANCE != null && INSTANCE.on()) INSTANCE.recorder.onAttack(target); }

    public static void onClick() { if (INSTANCE != null && INSTANCE.on()) INSTANCE.recorder.onClick(); }

    public static void onDamage(int target, int cause, int direct) { if (INSTANCE != null && INSTANCE.on()) INSTANCE.recorder.onDamage(target, cause, direct); }

    public static void onTotem(Entity e) { if (INSTANCE != null && INSTANCE.on()) INSTANCE.recorder.onTotem(e); }

    public static void onChat(String plain) { if (INSTANCE != null && INSTANCE.on()) INSTANCE.recorder.onChat(plain); }

    private void report(Match m) {
        Analyzer.Report r = Analyzer.analyze(m);
        last = r;
        if (saveFiles.on()) save(m);
        if (!reports.on()) return;
        com.sunclient.ui.SolAIScreen.review(r);
        if (!notify.on()) return;
        MutableComponent open = Component.literal("[Open]").withStyle(s -> s.withColor(ChatFormatting.AQUA).withBold(true)
                .withClickEvent(new ClickEvent.RunCommand("/sol"))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Opens Sol AI"))));
        say(Component.literal("☀ Sol AI: your game review is ready (" + r.score + "/100). ").withStyle(ChatFormatting.GOLD).append(open));
    }

    /** config/sunclient/matches/match-….json, keeping the newest 30. */
    private static void save(Match m) {
        Path dir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("sunclient").resolve("matches");
        Thread t = new Thread(() -> {
            try {
                Files.createDirectories(dir);
                String name = "match-" + new java.text.SimpleDateFormat("yyyy-MM-dd-HHmmss").format(new java.util.Date(m.startedAt)) + ".json";
                Files.writeString(dir.resolve(name), new com.google.gson.Gson().toJson(m), StandardCharsets.UTF_8);
                java.io.File[] all = dir.toFile().listFiles();
                if (all != null && all.length > 30) {
                    java.util.Arrays.sort(all);
                    for (int i = 0; i < all.length - 30; i++) if (all[i].getName().startsWith("match-")) all[i].delete();
                }
            } catch (Exception e) { SunClient.LOG.warn("Sol AI: couldn't save the match", e); }
        }, "Sol AI save");
        t.setDaemon(true);
        t.start();
    }

    private static void say(Component c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.gui.hud.getChat().addClientSystemMessage(c);
    }
}
