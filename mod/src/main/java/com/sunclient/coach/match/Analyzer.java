package com.sunclient.coach.match;

import com.sunclient.coach.Coach;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Finds the moments that mattered in a recorded match and turns them into advice: what to work on (with the Sun
 * Coach technique for it) and what went well. Rules only, no AI: every line can be traced back to the log.
 */
public final class Analyzer {
    /** Hits closer together than this (ticks) count as one combo. */
    static final int COMBO_GAP = 30;
    /** A pause this long (ticks) between two players' hits starts a new fight. */
    static final int FIGHT_GAP = 60;

    /** Something worth telling you. */
    public static final class Moment {
        public final int t;
        public final double weight;
        public final String title, advice, technique, techniqueName;
        Moment(int t, double weight, String title, String advice, String technique, String techniqueName) {
            this.t = t; this.weight = weight; this.title = title; this.advice = advice; this.technique = technique; this.techniqueName = techniqueName;
        }
    }

    /** A run of hits by one side without the other hitting back. */
    static final class Streak {
        boolean yours;
        String who;
        int start, end, hits, sprintFollowUps, followUps;
        boolean edge;
    }

    /** One fight with one player: a run of hits between you two, ended by a pause, a death or someone else. */
    public static final class Fight {
        public String who = "", outcome = "";
        public int start, end, dealt, taken, combo, comboTaken, followUps, sprintFollowUps, score;
        /** won (you killed them), lost (you died), even (it broke off). */
        public String result = "even";
        public final List<String> notes = new ArrayList<String>();
    }

    public static final class Report {
        public String opponent = "", mode = "", server = "", result = "";
        /** 0-100: how you did, from the fights, the hits and what went wrong. */
        public int score;
        public int kills, finalKills;
        public final List<Fight> fights2 = new ArrayList<Fight>();
        public int seconds, hitsLanded, swings, attacks, hitsTaken, longestCombo, longestComboTaken, deaths;
        public int sprintFollowUps, followUps, fights, firstHitsWon, flicks, blockHits;
        public final List<Moment> problems = new ArrayList<Moment>(), good = new ArrayList<Moment>();

        /** The report as chat lines: the top four problems, or all of them. */
        public List<Coach.Line> lines() { return lines(false); }

        public List<Coach.Line> lines(boolean all) {
            List<Coach.Line> out = new ArrayList<Coach.Line>();
            out.add(new Coach.Line("title", "Match report" + (opponent.isEmpty() ? "" : " · vs " + opponent) + " · " + time(seconds * 20), null));
            StringBuilder s = new StringBuilder();
            s.append("Hits ").append(hitsLanded);
            if (swings >= 10) s.append(" · Accuracy ").append(pct(hitsLanded, swings));
            s.append(" · Best combo ").append(longestCombo);
            s.append(" · Comboed up to ").append(longestComboTaken);
            if (followUps >= 3) s.append(" · Sprint hits ").append(pct(sprintFollowUps, followUps));
            out.add(new Coach.Line("text", s.toString(), null));
            if (problems.isEmpty() && hitsLanded + hitsTaken < 10) out.add(new Coach.Line("text", "Short match: not enough fighting to say much.", null));
            else if (problems.isEmpty()) out.add(new Coach.Line("text", "Clean match: nothing big to work on.", null));
            else {
                out.add(new Coach.Line("label", "What to work on", null));
                int shown = all ? problems.size() : Math.min(4, problems.size());
                for (int i = 0; i < shown; i++) {
                    Moment m = problems.get(i);
                    out.add(new Coach.Line("step", (i + 1) + ". " + (m.t >= 0 ? "[" + time(m.t) + "] " : "") + m.title, null));
                    out.add(new Coach.Line("muted", m.advice, null));
                    if (m.technique != null) out.add(Coach.Line.command("→ Learn: " + m.techniqueName, m.techniqueName));
                }
                if (shown < problems.size()) out.add(Coach.Line.command("+ " + (problems.size() - shown) + " more: show everything", "match all"));
            }
            if (!good.isEmpty()) {
                out.add(new Coach.Line("label", "What went well", null));
                for (Moment m : good) out.add(new Coach.Line("step", "• " + m.title, null));
            }
            return out;
        }
    }

    /** "What went wrong" and "What to improve" for the chat: the review in a few lines. */
    public static List<Coach.Line> coachLines(Report r) {
        List<Coach.Line> out = new ArrayList<Coach.Line>();
        out.add(new Coach.Line("title", "Your review" + (r.mode.isEmpty() ? "" : " · " + r.mode) + " · " + r.score + "/100", null));
        out.add(new Coach.Line("label", "What went wrong", null));
        if (r.problems.isEmpty()) out.add(new Coach.Line("text", "Nothing big. " + (r.fights2.isEmpty() ? "" : "You won " + won(r) + " of " + r.fights2.size() + " fights."), null));
        for (int i = 0; i < Math.min(3, r.problems.size()); i++) {
            Moment p = r.problems.get(i);
            out.add(new Coach.Line("step", (i + 1) + ". " + (p.t >= 0 ? "[" + time(p.t) + "] " : "") + p.title, null));
        }
        out.add(new Coach.Line("label", "What to improve", null));
        if (r.problems.isEmpty()) out.add(new Coach.Line("text", "Keep doing what you did. Ask me about any technique to sharpen it.", null));
        for (int i = 0; i < Math.min(3, r.problems.size()); i++) {
            Moment p = r.problems.get(i);
            out.add(new Coach.Line("muted", p.advice, null));
            if (p.technique != null) out.add(Coach.Line.command("→ Learn: " + p.techniqueName, p.techniqueName));
        }
        if (!r.good.isEmpty()) {
            out.add(new Coach.Line("label", "What went well", null));
            for (Moment g : r.good) out.add(new Coach.Line("step", "• " + g.title, null));
        }
        out.add(new Coach.Line("muted", "Ask me anything about this game, like \"why did I lose to " + (r.opponent.isEmpty() ? "them" : r.opponent) + "\".", null));
        return out;
    }

    static int won(Report r) { int n = 0; for (Fight f : r.fights2) if (f.result.equals("won")) n++; return n; }

    /** Your fights in order: player A, then B, then A again are three fights. */
    static List<Fight> fights(Match m, List<Match.Event> ev) {
        List<Fight> out = new ArrayList<Fight>();
        Fight cur = null;
        Match.Event lastHit = null;
        int run = 0, runTaken = 0;
        boolean lastYours = false;
        for (Match.Event e : ev) {
            boolean dealt = e.type.equals("hit_dealt"), taken = e.type.equals("hit_taken") && !e.who.isEmpty();
            if (e.type.equals("death") && cur != null && e.t - cur.end <= 100) { cur.result = "lost"; cur.end = e.t; cur = null; continue; }
            if (e.type.equals("kill") && !e.who.isEmpty()) {
                Fight f = cur != null && cur.who.equals(e.who) ? cur : null;
                for (int i = out.size() - 1; f == null && i >= 0 && e.t - out.get(i).end <= 200; i--) if (out.get(i).who.equals(e.who)) f = out.get(i);
                if (f != null) { f.result = "won"; if (e.cause.equals("final")) f.outcome = "final"; }
                if (f == cur) cur = null;
                continue;
            }
            if (!dealt && !taken) continue;
            if (cur == null || !cur.who.equals(e.who) || e.t - cur.end > FIGHT_GAP * 2) {
                cur = new Fight();
                cur.who = e.who;
                cur.start = e.t;
                out.add(cur);
                run = runTaken = 0;
            }
            cur.end = e.t;
            if (dealt) {
                cur.dealt++;
                if (lastYours && lastHit != null && e.t - lastHit.t <= COMBO_GAP) { run++; cur.followUps++; if (e.sprint) cur.sprintFollowUps++; } else run = 1;
                runTaken = 0;
                cur.combo = Math.max(cur.combo, run);
            } else {
                cur.taken++;
                if (!lastYours && lastHit != null && e.t - lastHit.t <= COMBO_GAP && (e.cause.equals("melee") || e.cause.equals("rod"))) runTaken++; else runTaken = 1;
                run = 0;
                cur.comboTaken = Math.max(cur.comboTaken, runTaken);
            }
            lastYours = dealt;
            lastHit = e;
        }
        // a hit or two from someone else in the middle of a fight isn't a fight of its own: A, (B once), A = one fight with A;
        // A, B, A with real fighting each time stays three
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < out.size(); i++) {
                Fight f = out.get(i);
                if (f.dealt + f.taken >= 3 || !f.result.equals("even")) continue;
                Fight before = i > 0 ? out.get(i - 1) : null, after = i + 1 < out.size() ? out.get(i + 1) : null;
                if (before != null && after != null && before.who.equals(after.who) && after.start - before.end <= FIGHT_GAP * 3) {
                    merge(before, after);
                    out.remove(i + 1);
                    out.remove(i);
                    i--;
                } else if (before != null && f.start - before.end <= FIGHT_GAP && before.who.equals(f.who)) { merge(before, f); out.remove(i--); }
                else if (after != null && after.start - f.end <= FIGHT_GAP && after.who.equals(f.who)) { merge(f, after); out.remove(i + 1); }
            }
            for (int i = 1; i < out.size(); i++) {
                Fight a = out.get(i - 1), b = out.get(i);
                if (a.who.equals(b.who) && a.result.equals("even") && b.start - a.end <= FIGHT_GAP * 3) { merge(a, b); out.remove(i--); }
            }
        }
        for (java.util.Iterator<Fight> it = out.iterator(); it.hasNext(); ) { Fight f = it.next(); if (f.dealt + f.taken < 3 && f.result.equals("even")) it.remove(); }
        for (Fight f : out) {
            int n = f.dealt + f.taken;
            double share = n == 0 ? 0.5 : f.dealt / (double) n;
            double sc = 25 + 50 * share + (f.result.equals("won") ? 22 : f.result.equals("lost") ? -22 : 0);
            if (f.comboTaken >= 4) sc -= 4 * (f.comboTaken - 3);
            if (f.combo >= 4) sc += 2 * (f.combo - 3);
            f.score = (int) Math.max(0, Math.min(100, Math.round(sc)));
            if (f.comboTaken >= 4) f.notes.add("They comboed you " + f.comboTaken + " hits in a row: strafe and change direction after the first hit.");
            if (f.followUps >= 3 && f.sprintFollowUps / (double) f.followUps < 0.5)
                f.notes.add("Only " + f.sprintFollowUps + " of " + f.followUps + " follow-up hits had sprint knockback: W-tap between hits.");
            if (f.combo >= 4) f.notes.add("Nice " + f.combo + "-hit combo.");
            if (f.dealt == 0 && f.taken > 0) f.notes.add("You didn't land a hit. Back off, reset, and come in at an angle.");
            if (f.result.equals("lost") && f.dealt >= f.taken) f.notes.add("You out-hit them but still died: watch your health and heal earlier.");
            if (f.notes.isEmpty()) f.notes.add(f.result.equals("won") ? "Clean fight." : "An even trade.");
        }
        return out;
    }

    /** b's hits go into a (b came later). */
    private static void merge(Fight a, Fight b) {
        a.end = Math.max(a.end, b.end);
        a.dealt += b.dealt; a.taken += b.taken;
        a.combo = Math.max(a.combo, b.combo); a.comboTaken = Math.max(a.comboTaken, b.comboTaken);
        a.followUps += b.followUps; a.sprintFollowUps += b.sprintFollowUps;
        if (!b.result.equals("even")) { a.result = b.result; a.outcome = b.outcome; }
    }

    public static Report analyze(Match m) {
        Report r = new Report();
        r.mode = m.mode == null ? "" : m.mode;
        r.server = m.server == null ? "" : m.server;
        r.result = m.result == null ? "" : m.result;
        r.seconds = Math.max(1, m.ticks / 20);
        List<Match.Event> ev = new ArrayList<Match.Event>(m.events);
        Collections.sort(ev, new Comparator<Match.Event>() {
            public int compare(Match.Event a, Match.Event b) { return a.t - b.t; }
        });

        // ---- counts and the main opponent
        Map<String, Integer> byWho = new LinkedHashMap<String, Integer>();
        for (Match.Event e : ev) {
            if (e.type.equals("hit_dealt")) r.hitsLanded++;
            else if (e.type.equals("hit_taken")) r.hitsTaken++;
            else if (e.type.equals("swing")) r.swings++;
            else if (e.type.equals("attack")) r.attacks++;
            else if (e.type.equals("death")) r.deaths++;
            else if (e.type.equals("block")) r.blockHits++;
            if (e.type.equals("hit_dealt") && e.flick >= 25) r.flicks++;
            if (!e.who.isEmpty() && (e.type.startsWith("hit_"))) {
                Integer c = byWho.get(e.who);
                byWho.put(e.who, c == null ? 1 : c + 1);
            }
        }
        int best = 0;
        for (Map.Entry<String, Integer> e : byWho.entrySet()) if (e.getValue() > best) { best = e.getValue(); r.opponent = e.getKey(); }
        if (r.swings < r.attacks) r.swings = r.attacks;     // every attack is a swing too

        // ---- combos: runs of hits by one side
        List<Streak> streaks = new ArrayList<Streak>();
        Streak cur = null;
        for (Match.Event e : ev) {
            boolean dealt = e.type.equals("hit_dealt"), taken = e.type.equals("hit_taken");
            if (!dealt && !taken) continue;
            if (taken && !e.cause.equals("melee") && !e.cause.equals("rod")) continue;
            if (cur != null && cur.yours == dealt && cur.who.equals(e.who) && e.t - cur.end <= COMBO_GAP) {
                cur.hits++;
                cur.end = e.t;
                cur.edge |= e.edge;
                if (dealt) { cur.followUps++; if (e.sprint) cur.sprintFollowUps++; }
            } else {
                cur = new Streak();
                cur.yours = dealt;
                cur.who = e.who;
                cur.start = cur.end = e.t;
                cur.hits = 1;
                cur.edge = e.edge;
                streaks.add(cur);
            }
        }
        Streak worst = null;
        for (Streak s : streaks) {
            if (s.yours) {
                r.longestCombo = Math.max(r.longestCombo, s.hits);
                r.followUps += s.followUps;
                r.sprintFollowUps += s.sprintFollowUps;
            } else {
                r.longestComboTaken = Math.max(r.longestComboTaken, s.hits);
                if (worst == null || s.hits > worst.hits) worst = s;
            }
        }

        // ---- 1. sprint resets (the W-tap check)
        if (r.followUps >= 5) {
            double rate = r.sprintFollowUps / (double) r.followUps;
            if (rate < 0.6) {
                Streak ex = null;
                for (Streak s : streaks) if (s.yours && s.followUps >= 2 && (ex == null || s.followUps - s.sprintFollowUps > ex.followUps - ex.sprintFollowUps)) ex = s;
                r.problems.add(new Moment(ex == null ? -1 : ex.start, 3 + (0.6 - rate) * 10,
                        (r.sprintFollowUps == 0 ? "None of your " + r.followUps : "Only " + r.sprintFollowUps + " of " + r.followUps) + " follow-up hits had sprint knockback.",
                        "Without a sprint reset, your next hit barely pushes them, so they can turn and hit back. Reset your sprint between hits.",
                        "w_tap", "W-Tap"));
            } else if (rate >= 0.8) {
                r.good.add(new Moment(-1, 5, pct(r.sprintFollowUps, r.followUps) + " of your follow-up hits had sprint knockback. Great sprint resets.", "", null, null));
            }
        }

        // ---- 2. getting comboed
        if (worst != null && worst.hits >= 4) {
            String edge = worst.edge ? " near an edge" : "";
            double lateral = sideways(m, worst.start, worst.end);
            String how = lateral >= 0 && lateral < 0.25
                    ? "You moved almost straight back while it happened. Strafe sideways and change direction so their hits miss."
                    : "Strafe and change direction as soon as the first hit lands, so the combo can't keep going.";
            r.problems.add(new Moment(worst.start, 2.5 + worst.hits * 0.4,
                    "You got comboed " + worst.hits + " hits in a row" + (worst.who.isEmpty() ? "" : " by " + worst.who) + edge + ".", how,
                    "escape_combo", "Escaping Combos"));
        }

        // ---- 3. first hits in each fight
        int fightsLost = 0, firstFightLost = -1;
        int lastHit = -9999;
        for (Match.Event e : ev) {
            boolean dealt = e.type.equals("hit_dealt"), taken = e.type.equals("hit_taken") && e.cause.equals("melee");
            if (!dealt && !taken) continue;
            if (e.t - lastHit > FIGHT_GAP) {
                r.fights++;
                if (dealt) r.firstHitsWon++;
                else { fightsLost++; if (firstFightLost < 0) firstFightLost = e.t; }
            }
            lastHit = e.t;
        }
        if (r.fights >= 3 && fightsLost / (double) r.fights >= 0.6) {
            r.problems.add(new Moment(firstFightLost, 2 + fightsLost * 0.3,
                    "They got the first hit in " + fightsLost + " of " + r.fights + " exchanges.",
                    "Don't run straight in at full speed. Come in at an angle and slow down just outside their reach, so they swing early.",
                    "spacing", "Spacing & Reach"));
        } else if (r.fights >= 3 && r.firstHitsWon / (double) r.fights >= 0.6) {
            r.good.add(new Moment(-1, 4, "You got the first hit in " + r.firstHitsWon + " of " + r.fights + " exchanges.", "", null, null));
        }

        // ---- 4. rods
        int rodHits = 0, rodFollowed = 0, firstRod = -1;
        for (int i = 0; i < ev.size(); i++) {
            Match.Event e = ev.get(i);
            if (!e.type.equals("hit_taken") || !e.cause.equals("rod")) continue;
            rodHits++;
            if (firstRod < 0) firstRod = e.t;
            for (int j = i + 1; j < ev.size() && ev.get(j).t - e.t <= 25; j++) {
                Match.Event n = ev.get(j);
                if (n.type.equals("hit_taken") && n.cause.equals("melee") && n.who.equals(e.who)) { rodFollowed++; break; }
            }
        }
        if (rodHits >= 3 && rodFollowed / (double) rodHits >= 0.5) {
            r.problems.add(new Moment(firstRod, 2 + rodHits * 0.2,
                    "You got hit by a rod " + rodHits + " times, and " + rodFollowed + " of those led straight into a sword hit.",
                    "When they pull out the rod, strafe sideways and close the distance, so the rod misses or they don't have time to switch.",
                    "rod", "Fishing Rod"));
        }

        // ---- 5. accuracy
        if (r.swings >= 30) {
            double acc = r.hitsLanded / (double) r.swings;
            if (acc < 0.4) {
                r.problems.add(new Moment(-1, 1.5 + (0.4 - acc) * 5,
                        "Only " + pct(r.hitsLanded, r.swings) + " of your clicks near them landed a hit.",
                        "Keep your crosshair on their chest as they move, and don't click while they're out of reach.",
                        "aim", "Aim & Tracking"));
            } else if (acc >= 0.6) {
                r.good.add(new Moment(-1, 3, pct(r.hitsLanded, r.swings) + " of your clicks near them landed. Sharp aim.", "", null, null));
            }
        }

        // ---- 6. strafing up close
        int close = 0, strafe = 0;
        for (Match.Sample s : m.samples) {
            if (s.dist > 3.5 || s.dist < 0.3) continue;
            double moved = Math.abs(s.side) + Math.abs(s.toward);
            if (moved < 0.05) continue;
            close++;
            if (Math.abs(s.side) > 0.08) strafe++;
        }
        if (close >= 100) {
            double f = strafe / (double) close;
            if (f < 0.25) {
                r.problems.add(new Moment(-1, 1.5 + (0.25 - f) * 6,
                        "You moved sideways only " + Math.round(f * 100) + "% of the time in close fights.",
                        "Moving straight at them makes you easy to hit. Hold A or D while you fight so they have to turn to hit you.",
                        "strafing", "Strafing"));
            }
        }

        // ---- 7. jumping in close fights
        int badJumps = 0, firstBadJump = -1;
        for (int i = 0; i < ev.size(); i++) {
            Match.Event e = ev.get(i);
            if (!e.type.equals("jump") || e.dist > 3.5) continue;
            for (int j = i + 1; j < ev.size() && ev.get(j).t - e.t <= 15; j++) {
                if (ev.get(j).type.equals("hit_taken")) { badJumps++; if (firstBadJump < 0) firstBadJump = e.t; break; }
            }
        }
        if (badJumps >= 3) {
            r.problems.add(new Moment(firstBadJump, 1.5 + badJumps * 0.2,
                    "You jumped in close fights " + badJumps + " times and got hit right after.",
                    "Jumping up close loses your sprint and gives them free hits. Save jumps for crits when they can't hit back.",
                    "crits", "Critical Hits"));
        }

        // ---- 8. low health with healing left
        int lowRun = 0, longestLow = 0, lowStart = -1, bestLowStart = -1;
        int gap = 0, pot = 0, soup = 0;
        for (Match.Sample s : m.samples) {
            boolean low = s.health > 0 && s.health <= 6 && (s.gapples + s.pots + s.soups) > 0;
            if (low) {
                if (lowRun == 0) lowStart = s.t;
                lowRun++;
                if (lowRun > longestLow) { longestLow = lowRun; bestLowStart = lowStart; gap = s.gapples; pot = s.pots; soup = s.soups; }
            } else lowRun = 0;
        }
        if (longestLow >= 100) {
            String item = pot >= gap && pot >= soup ? "healing potions" : soup >= gap ? "soup" : "golden apples";
            int count = Math.max(pot, Math.max(gap, soup));
            String id = item.equals("golden apples") ? "gapple" : item.equals("soup") ? "soup" : "potting";
            r.problems.add(new Moment(bestLowStart, 2 + longestLow / 100.0,
                    "You spent " + (longestLow / 20) + " seconds on 3 hearts or less with " + count + " " + item + " left.",
                    "Back off or block yourself in and heal before the next fight. You can't use them after you die.",
                    id, item.equals("golden apples") ? "Golden Apples" : item.equals("soup") ? "Soup PvP" : "Potting"));
        }

        // ---- 9. knocked off / killed near an edge
        int edgeDeaths = 0, firstEdgeDeath = -1;
        for (Match.Event e : ev) {
            if (!e.type.equals("death")) continue;
            if (e.cause.equals("void") || e.edge) { edgeDeaths++; if (firstEdgeDeath < 0) firstEdgeDeath = e.t; }
        }
        if (edgeDeaths >= 1) {
            r.problems.add(new Moment(firstEdgeDeath, 2.5 + edgeDeaths * 0.5,
                    edgeDeaths == 1 ? "You got knocked off an edge." : "You got knocked off an edge " + edgeDeaths + " times.",
                    "Don't fight with your back to the drop. Strafe so you're side-on to the edge, and turn them towards it instead.",
                    "strafing", "Strafing"));
        }

        // ---- 10. fighting from below
        int takenMelee = 0, fromAbove = 0, firstAbove = -1;
        for (Match.Event e : ev) {
            if (!e.type.equals("hit_taken") || !e.cause.equals("melee")) continue;
            takenMelee++;
            if (e.dy >= 1.0) { fromAbove++; if (firstAbove < 0) firstAbove = e.t; }
        }
        if (takenMelee >= 8 && fromAbove / (double) takenMelee >= 0.5) {
            r.problems.add(new Moment(firstAbove, 1.5 + fromAbove * 0.1,
                    fromAbove + " of the " + takenMelee + " hits you took came from someone above you.",
                    "Higher ground wins trades. Avoid fighting uphill, or get onto their level before you engage.",
                    "trading", "Trading Hits"));
        }

        // ---- good things
        if (r.longestCombo >= 5) r.good.add(new Moment(-1, 2, "You landed a " + r.longestCombo + "-hit combo.", "", null, null));
        if (r.flicks >= 3) r.good.add(new Moment(-1, 1, "You used knockback displacement on " + r.flicks + " hits.", "", null, null));

        Collections.sort(r.problems, new Comparator<Moment>() {
            public int compare(Moment a, Moment b) { return Double.compare(b.weight, a.weight); }
        });
        Collections.sort(r.good, new Comparator<Moment>() {
            public int compare(Moment a, Moment b) { return Double.compare(b.weight, a.weight); }
        });
        while (r.good.size() > 2) r.good.remove(r.good.size() - 1);

        // ---- fights in order, and the score
        r.fights2.addAll(fights(m, ev));
        for (Match.Event e : ev) if (e.type.equals("kill")) { r.kills++; if (e.cause.equals("final")) r.finalKills++; }
        double sum = 0, weight = 0;
        for (Fight f : r.fights2) { double w = 1 + f.dealt + f.taken; sum += f.score * w; weight += w; }
        double sc = weight == 0 ? 50 : sum / weight;
        for (int i = 0; i < Math.min(4, r.problems.size()); i++) sc -= Math.min(6, r.problems.get(i).weight);
        sc += 3 * r.good.size();
        if (r.result.equals("won")) sc += 10;
        else if (r.result.equals("lost")) sc -= 5;
        r.score = (int) Math.max(0, Math.min(100, Math.round(sc)));
        return r;
    }

    /** Share of moving ticks between two times when you went sideways to the opponent; -1 when there's no data. */
    static double sideways(Match m, int from, int to) {
        int n = 0, side = 0;
        for (Match.Sample s : m.samples) {
            if (s.t < from || s.t > to) continue;
            if (Math.abs(s.side) + Math.abs(s.toward) < 0.05) continue;
            n++;
            if (Math.abs(s.side) > 0.08) side++;
        }
        return n < 5 ? -1 : side / (double) n;
    }

    public static String clock(int ticks) { return time(ticks); }

    static String time(int ticks) {
        int s = Math.max(0, ticks / 20);
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    static String pct(int a, int b) { return b <= 0 ? "0%" : Math.round(100.0 * a / b) + "%"; }
}
