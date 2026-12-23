package com.sunclient.net;

import java.io.File;
import java.util.Map;

/**
 * Test only (-Dsun.browseflow="kind:query,kind:query"): from inside a world, installs the first fitting hit of each search,
 * presses Restart, and after the restart reports what is on. One step per tick; the version's BrowseTest supplies the game.
 */
public final class BrowseFlow {
    public interface Host { boolean inWorld(); void open(); void shot(String name); String report(); void quit(); void log(String line); }

    public static final String STEPS = System.getProperty("sun.browseflow", "");
    public static boolean on() { return !STEPS.isEmpty(); }

    private static final File MARK = new File("browseflow.restarted");
    private static final boolean SECOND = MARK.isFile();
    private static int t, step, at;
    private static Map<String, Object> pick;

    public static void tick(Host h) {
        if (!h.inWorld() && t == 0) return;
        t++;
        if (SECOND) {
            if (t == 100) { h.log("after restart: " + h.report()); h.shot("flow_after"); }
            if (t == 130) { MARK.delete(); h.quit(); }
            return;
        }
        if (t < 60) return;
        if (t == 60) h.open();
        String[] steps = STEPS.split(",");
        if (step == steps.length) {
            if (at++ == 20) h.shot("flow_done");
            if (at == 40) {
                h.log("before restart: " + h.report() + ", restart " + Browse.restart);
                if (Browse.restart == null) { h.quit(); return; }
                try { MARK.createNewFile(); } catch (Exception e) { h.log(e.toString()); }
                Browse.restartNow();
            }
            return;
        }
        String[] s = steps[step].split(":");
        final boolean out = s[0].startsWith("-");              // "-mod:name" removes what this instance has
        if (out) s[0] = s[0].substring(1);
        if (at == 0) {
            Browse.mine = out;
            for (int i = 0; i < Browse.KINDS.length; i++) if (Browse.KINDS[i].equals(s[0])) Browse.kind = i;
            Browse.query = s.length > 1 ? s[1].replace('+', ' ') : "";
            Browse.sort = 0;
            Browse.search();
            pick = null;
        }
        at++;
        if (at < 10 || Browse.loading && at < 600) return;
        if (pick == null) {
            StringBuilder b = new StringBuilder();
            for (Map<String, Object> p : Browse.results) {
                if (pick == null && !Boolean.FALSE.equals(p.get("fits"))) pick = p;
                b.append(Boolean.FALSE.equals(p.get("fits")) ? " -" : " +").append(p.get("title"));
            }
            h.log(steps[step] + ":" + b + (Browse.error == null ? "" : " ERROR " + Browse.error));
            h.shot("flow_" + step);
            if (pick == null) { step++; at = 0; return; }
            if (out) { Browse.remove(pick); at = 700; return; }
            if (Browse.state(pick).equals("done")) { if (Browse.usable(pick)) Browse.use(pick); } else Browse.install(pick);
            at = 700;
            return;
        }
        if (out && at == 740) { h.log("asked: " + Browse.status); h.shot("flow_ask" + step); Browse.remove(pick); }
        String st = Browse.state(pick);
        if (at < (out ? 800 : 760) || (st.equals("waiting") || st.equals("installing")) && at < 3000) return;
        h.log(pick.get("title") + ": " + st + ", " + Browse.status);
        step++;
        at = 0;
    }

    private BrowseFlow() {}
}
