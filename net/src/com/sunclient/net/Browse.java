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
    public static volatile String query = "";
    public static volatile List<Map<String, Object>> results = Collections.emptyList();
    public static volatile int total;
    public static volatile boolean loading;
    /** Why there are no results, or null. */
    public static volatile String error;
    /** The last install's progress or outcome, for the status line. */
    public static volatile String status = "";
    public static volatile String target = "";
    /** Project id → "waiting", "installing", "done" or "failed" for installs of this session. */
    public static final Map<String, String> STATE = new ConcurrentHashMap<String, String>();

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

    /** Starts a new search with the current kind, source, sort and query. */
    public static void search() { load(true); }

    /** The next page, when the list is scrolled to its end. */
    public static void more() { if (!loading && error == null && !results.isEmpty() && results.size() < total) load(false); }

    private static void load(final boolean fresh) {
        final int mine = ++ticket;
        loading = true;
        error = null;
        if (fresh) { results = Collections.emptyList(); total = 0; }
        final String k = KINDS[kind], q = query;
        final boolean cf = curseforge;
        final int s = sort;
        SEARCH.submit(() -> {
            if (mine != ticket) return;                                    // typed on: a newer search is waiting
            try {
                String why = (String) run("unavailable", k, cf);
                if (why != null) { if (mine == ticket) { error = why; loading = false; } return; }
                List<Map<String, Object>> had = results;
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> page = (List<Map<String, Object>>) run("search", k, cf, q, s, fresh ? 0 : had.size(), PAGE);
                if (mine != ticket) return;
                List<Map<String, Object>> all = new ArrayList<Map<String, Object>>(fresh ? Collections.<Map<String, Object>>emptyList() : had);
                all.addAll(page.subList(1, page.size()));
                total = page.size() == 1 ? all.size() : (Integer) page.get(0).get("total");
                results = all;
            } catch (Throwable t) {
                if (mine == ticket) error = explain(t, cf);
            }
            if (mine == ticket) loading = false;
        });
    }

    private static String explain(Throwable t, boolean cf) {
        String site = cf ? "CurseForge" : "Modrinth", m = String.valueOf(t.getMessage());
        if (t instanceof javax.net.ssl.SSLException) return "This network blocks " + site + ". Try another network.";
        if (t instanceof java.net.UnknownHostException || t instanceof java.net.SocketException || t instanceof java.net.SocketTimeoutException)
            return "Couldn't reach " + site + ". Check your internet connection.";
        return t.getMessage() == null ? "Something went wrong (" + t.getClass().getSimpleName() + ")" : m;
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
                status = (String) run("install", p, progress);
                STATE.put(id, "done");
            } catch (Throwable t) {
                status = "Couldn't install " + p.get("title") + ": " + explain(t, "curseforge".equals(p.get("source")));
                STATE.put(id, "failed");
            }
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
