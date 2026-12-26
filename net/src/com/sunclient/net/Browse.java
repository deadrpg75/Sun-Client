package com.sunclient.net;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Modrinth and CurseForge inside the game. The work is done by the launcher's own code (its GameBrowser class, loaded
 * from the launcher jar in a separate class loader): same search, checksums and dependencies as the launcher's Browse page.
 * Screens read the fields every frame; everything slow runs on worker threads.
 */
public final class Browse {
    private Browse() {}

    public static final String[] KINDS = {"mod", "modpack", "resourcepack", "shader", "world", "datapack"};
    public static final String[] LABELS = {"Mods", "Modpacks", "Resource Packs", "Shaders", "Maps", "Data Packs"};
    public static final String[] SORTS = {"Relevance", "Downloads", "Popular", "Newest", "Updated"};
    private static final int PAGE = 20, ICON = 64;

    // what the page shows
    public static volatile int kind, sort;
    public static volatile boolean curseforge;
    /** Shows what this instance has instead of what the sites offer. */
    public static volatile boolean mine;
    /** The card whose Remove was pressed once. */
    public static volatile String sure;
    public static volatile String query = "";
    public static volatile List<Map<String, Object>> results = Collections.emptyList();
    public static volatile boolean hasMore;
    public static volatile boolean loading;
    /** Why there are no results, or null. */
    public static volatile String error;
    /** The last install's progress or outcome, for the status line. */
    public static volatile String status = "";
    public static volatile String target = "";
    /** Project id → "waiting", "installing", "done" or "failed" for installs of this session. */
    public static final Map<String, String> STATE = new ConcurrentHashMap<String, String>();

    /** What the running game can do with something that was just installed. */
    public interface Game {
        /** Switches it on now. Returns what to tell the player, or {@link #RESTART} when only a new start can load it. */
        String use(String kind, File file, String title) throws Exception;
        /** Stops using it before its file goes: takes the pack or shader off. */
        void stop(String kind, File file) throws Exception;
        /** Where you are: {server address or null, world folder or null}. */
        String[] place();
        /** Adds freshly installed mods to the running game. Null when they run now, else why that needs a new start. */
        default String join(List<File> mods) { return "this version loads mods when it starts"; }
        /** Takes mods out of the running game. Null when they're gone, else why that needs a new start. */
        default String leave(List<File> mods) { return "this version loads mods when it starts"; }
        /** Whether these mods could join the running game: null when they can, else why it needs a new start. Nothing changes. */
        default String check(List<File> mods) { return "this version loads mods when it starts"; }
        /** Closes the game like Quit Game does. */
        void quit();
    }
    public static final String RESTART = "restart";
    public static volatile Game game;
    /** Set when something waits for a new start: the instance to start, "" for the one you're playing. */
    public static volatile String restart;

    private static final ExecutorService SEARCH = pool("search", 1), INSTALL = pool("install", 1), ICONS = pool("icons", 3);
    private static final Map<String, int[]> PIXELS = new ConcurrentHashMap<String, int[]>();
    private static final int[] NONE = new int[0];
    private static volatile int ticket;
    private static Class<?> api;

    private static ExecutorService pool(final String name, int n) {
        return Executors.newFixedThreadPool(n, r -> { Thread t = new Thread(r, "Sun Client browse " + name); t.setDaemon(true); return t; });
    }

    /** False when the game wasn't started by a launcher that has the browser. */
    public static boolean available() {
        String jar = System.getProperty("sun.launcherJar");
        return jar != null && System.getProperty("sun.instance") != null && new File(jar).isFile();
    }

    private static synchronized Method call(String name) throws Exception {
        if (api == null) {
            URL jar = new File(System.getProperty("sun.launcherJar")).toURI().toURL();
            Class<?> c = new URLClassLoader(new URL[]{jar}, ClassLoader.getSystemClassLoader().getParent()).loadClass("com.sunclient.launcher.GameBrowser");
            method(c, "open").invoke(null, System.getProperty("sun.data"), System.getProperty("sun.instance"));
            api = c;
            target = (String) method(c, "target").invoke(null);
        }
        return method(api, name);
    }

    private static Object run(String name, Object... args) throws Exception {
        Method m = call(name);
        try { return m.invoke(null, args); }
        catch (InvocationTargetException e) {
            if (e.getCause() instanceof Exception) throw (Exception) e.getCause();
            throw e;
        }
    }

    private static Method method(Class<?> c, String name) throws NoSuchMethodException {
        for (Method m : c.getMethods()) if (m.getName().equals(name)) return m;
        throw new NoSuchMethodException(name);
    }

    /** Goes to the page with what this instance has, or to the sites. */
    public static void show(boolean installed) {
        if (mine == installed && !installed) return;
        mine = installed;
        query = "";
        if (installed) kind = 0;
        if (available()) search();
    }

    /** Starts a new search with the current kind, source, sort and query. */
    public static void search() { load(true); }

    /** The next page, when the list is scrolled to its end. */
    public static void more() { if (!loading && error == null && !results.isEmpty() && hasMore) load(false); }

    private static void load(final boolean fresh) {
        final int turn = ++ticket;
        loading = true;
        error = null;
        if (fresh) { results = Collections.emptyList(); hasMore = false; }
        final String k = KINDS[kind], q = query;
        final boolean cf = curseforge;
        final int s = sort;
        final boolean have = mine;
        sure = null;
        SEARCH.submit(() -> {
            if (turn != ticket) return;                                    // typed on: a newer search is waiting
            try {
                if (have) {
                    List<Map<String, Object>> got = own(k, q);
                    if (turn != ticket) return;
                    results = got;
                    if (got.isEmpty()) error = k.equals("modpack") ? "A modpack is an instance of its own. You can delete it in the launcher."
                            : q.isEmpty() ? "This instance has none yet." : null;
                    loading = false;
                    return;
                }
                String why = (String) run("unavailable", k, cf);
                if (why != null) { if (turn == ticket) { error = why; loading = false; } return; }
                List<Map<String, Object>> had = results;
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> page = (List<Map<String, Object>>) run("search", k, cf, q, s, fresh, PAGE);
                if (turn != ticket) return;
                List<Map<String, Object>> all = new ArrayList<Map<String, Object>>(fresh ? Collections.<Map<String, Object>>emptyList() : had);
                all.addAll(page.subList(1, page.size()));
                hasMore = Boolean.TRUE.equals(page.get(0).get("more"));
                results = all;
            } catch (Throwable t) {
                if (turn == ticket) error = explain(t, cf);
            }
            if (turn == ticket) loading = false;
        });
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> own(String kind, String q) throws Exception {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> p : (List<Map<String, Object>>) run("installed", kind, world()))
            if ((p.get("title") + " " + p.get("file")).toLowerCase().contains(q.trim().toLowerCase())) out.add(p);
        return out;
    }

    private static String world() { return game == null ? null : game.place()[1]; }

    /** Remove, pressed once: asks in the status line. Pressed again on the same card: does it. */
    public static void remove(final Map<String, Object> p) {
        final String id = (String) p.get("id");
        final boolean really = id.equals(sure);
        sure = null;
        INSTALL.submit(() -> {
            try {
                if (!really) { status = run("removal", p, world()) + " Press it again to confirm."; sure = id; return; }
                String kind = (String) p.get("kind");
                if (game != null && !kind.equals("mod") && !kind.equals("world")) game.stop(kind, new File((String) p.get("file")));
                status = (String) run("remove", p, world());
                if (Boolean.TRUE.equals(p.get("restart"))) {
                    status = "Taking " + p.get("title") + " out of your game…";
                    String why = game == null ? "" : game.leave(files(p));
                    if (why == null) {
                        run("gone", p.get("files"));
                        p.remove("removing");
                        status = p.get("title") + " is removed. No restart needed.";
                    } else {
                        if (restart == null) restart = "";
                        status = p.get("title") + " goes when the game restarts" + (why.isEmpty() ? "." : ": " + why + ".");
                    }
                }
                STATE.remove(id);
                p.put("installed", false);
                if (mine) search();
            } catch (Throwable t) { status = "Couldn't remove " + p.get("title") + ": " + t.getMessage(); }
        });
    }

    @SuppressWarnings("unchecked")
    private static List<File> files(Map<String, Object> p) {
        List<File> out = new ArrayList<File>();
        for (String f : (List<String>) p.get("files")) out.add(new File(f));
        return out;
    }

    /** Takes a mod's removal back. */
    public static void keep(final Map<String, Object> p) {
        INSTALL.submit(() -> {
            try { status = (String) run("keep", p); if (mine) search(); }
            catch (Throwable t) { status = "Couldn't keep " + p.get("title") + ": " + t.getMessage(); }
        });
    }

    private static String explain(Throwable t, boolean cf) {
        String site = cf ? "CurseForge" : "Modrinth", m = String.valueOf(t.getMessage());
        if (t instanceof javax.net.ssl.SSLException) return "This network blocks " + site + ". Try another network.";
        if (t instanceof java.net.UnknownHostException || t instanceof java.net.SocketException || t instanceof java.net.SocketTimeoutException)
            return "Couldn't reach " + site + ". Check your internet connection.";
        return t.getMessage() == null ? "Something went wrong (" + t.getClass().getSimpleName() + ")" : m;
    }

    /** Project id → "" (joins the running game) or why it needs a new start. */
    private static final Map<String, String> LIVE = new ConcurrentHashMap<String, String>();
    private static final ExecutorService CHECK = pool("check", 1);
    private static final String CHECKING = "\u0000";

    /**
     * For a mod card: "" when it would join the running game, the reason when it needs a new start, null while that is
     * being found out (the first call starts it) or for anything that isn't a mod for this version.
     */
    public static String live(final Map<String, Object> p) {
        if (!"mod".equals(p.get("kind")) || Boolean.FALSE.equals(p.get("fits")) || game == null) return null;
        final String id = (String) p.get("id");
        if (id == null || id.startsWith("file:")) return null;
        String s = LIVE.get(id);
        if (s != null) return s == CHECKING ? null : s;
        LIVE.put(id, CHECKING);
        CHECK.submit(() -> {
            try {
                @SuppressWarnings("unchecked") List<String> paths = (List<String>) run("peek", p);
                List<File> files = new ArrayList<File>();
                for (String f : paths) files.add(new File(f));
                String why = game.check(files);
                LIVE.put(id, why == null ? "" : why);
            } catch (Throwable t) { LIVE.put(id, CHECKING); }          // couldn't look: the card stays without a line
        });
        return null;
    }

    public static String state(Map<String, Object> p) {
        String s = STATE.get((String) p.get("id"));
        return s != null ? s : Boolean.TRUE.equals(p.get("installed")) ? "done" : "";
    }

    public static void install(final Map<String, Object> p) {
        final String id = (String) p.get("id"), now = state(p);
        if (now.equals("waiting") || now.equals("installing") || now.equals("done")) return;
        STATE.put(id, "waiting");
        INSTALL.submit(() -> {
            STATE.put(id, "installing");
            status = "Installing " + p.get("title") + "…";
            Consumer<String> progress = line -> status = line;
            try {
                String said = (String) run("install", p, progress);
                if (p.get("instance") != null) restart = (String) p.get("instance");
                else if (Boolean.TRUE.equals(p.get("restart"))) {
                    status = "Adding " + p.get("title") + " to your game…";
                    String why = p.get("files") == null || game == null ? null : game.join(files(p));
                    if (p.get("files") != null && game != null && why == null) said = p.get("title") + " is running. No restart needed.";
                    else { restart = ""; if (why != null) said += " It starts with the game's next start: " + why + "."; }
                } else if (usable(p)) said = use(p, said);
                status = said;
                STATE.put(id, "done");
            } catch (Throwable t) {
                status = "Couldn't install " + p.get("title") + ": " + explain(t, "curseforge".equals(p.get("source")));
                STATE.put(id, "failed");
            }
        });
    }

    /** True for what can be switched on (again) from its card. */
    public static boolean usable(Map<String, Object> p) {
        Object k = p.get("kind");
        return p.get("file") != null && ("shader".equals(k) || "resourcepack".equals(k) || "datapack".equals(k));
    }

    private static String use(Map<String, Object> p, String installed) throws Exception {
        String said = game == null ? RESTART : game.use((String) p.get("kind"), new File((String) p.get("file")), (String) p.get("title"));
        if (!RESTART.equals(said)) return said;
        if (installed.contains("need OptiFine")) return installed;
        restart = "";
        return installed + " It turns on when the game restarts.";
    }

    /** "Use" on an installed card. */
    public static void use(final Map<String, Object> p) {
        INSTALL.submit(() -> {
            try { status = use(p, p.get("title") + " is ready."); }
            catch (Throwable t) { status = "Couldn't turn on " + p.get("title") + ": " + t.getMessage(); }
        });
    }

    /** Closes the game; the launcher starts it again with everything installed and brings you back to your world or server. */
    public static void restartNow() {
        final String into = restart;
        final Game g = game;
        if (into == null || g == null) return;
        final String[] at = into.isEmpty() ? g.place() : new String[2];             // another instance has other worlds
        status = "Restarting…";
        INSTALL.submit(() -> {
            try { run("restart", into.isEmpty() ? null : into, at[0], at[1]); g.quit(); }
            catch (Throwable t) { status = "Couldn't restart: " + t.getMessage(); }
        });
    }

    /** The icon as {width, height, ARGB...}, or null while it loads or when there is none. */
    public static int[] icon(final String url) {
        if (url == null || url.isEmpty()) return null;
        int[] px = PIXELS.get(url);
        if (px == null) {
            PIXELS.put(url, NONE);
            ICONS.submit(() -> {
                try {
                    int[] got = (int[]) run("icon", url, ICON);
                    if (got != null) PIXELS.put(url, got);
                } catch (Throwable ignored) {}                              // the letter stays
            });
            return null;
        }
        return px.length == 0 ? null : px;
    }
}
