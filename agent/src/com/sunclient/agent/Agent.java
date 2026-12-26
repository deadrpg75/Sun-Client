package com.sunclient.agent;

import java.io.InputStream;
import java.lang.instrument.Instrumentation;
import java.net.URL;
import java.util.function.Function;

/** Started with the game: keeps the handle that lets Sun Client add and remove mods without a restart. */
public final class Agent {
    private Agent() {}
    public static volatile Instrumentation handle;
    /** While true, Mixin is told that no class is loaded yet, so it accepts a mod's changes to running classes. */
    public static volatile boolean pretend;
    /** Files of a mod that came back as another version: they win over the old version's jar. */
    public static volatile Function<String, URL> resources;

    public static void premain(String args, Instrumentation handle) { Agent.handle = handle; }

    /** Called first by the game's class loader. Null = look as usual. */
    public static URL resource(String name) {
        Function<String, URL> f = resources;
        return f == null || name == null ? null : f.apply(name);
    }

    public static InputStream stream(String name) {
        URL u = resource(name);
        try { return u == null ? null : u.openStream(); } catch (Exception e) { return null; }
    }
}
