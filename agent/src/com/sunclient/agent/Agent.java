package com.sunclient.agent;

import java.lang.instrument.Instrumentation;

/** Started with the game: keeps the handle that lets Sun Client add and remove mods without a restart. */
public final class Agent {
    private Agent() {}
    public static volatile Instrumentation handle;
    /** While true, Mixin is told that no class is loaded yet, so it accepts a mod's changes to running classes. */
    public static volatile boolean pretend;

    public static void premain(String args, Instrumentation handle) { Agent.handle = handle; }
}
