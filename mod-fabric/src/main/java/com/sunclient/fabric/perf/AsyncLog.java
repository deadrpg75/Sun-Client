package com.sunclient.fabric.perf;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.AppenderRef;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * Writes log lines on a background thread. Every log line normally costs the game thread a console write (a pipe
 * to the launcher, which can block when the launcher reads slowly) and a file write; on busy servers chat alone is
 * dozens of lines a second. Each appender of each logger is wrapped by one that queues the event; a daemon thread
 * hands events to the real appender. WARN and worse still go out at once (after the queue), so a crash never loses
 * its last lines, and a full queue falls back to writing directly instead of dropping anything.
 * Works with the log4j that 1.8.9 ships (2.0-beta9) and newer 2.x (where events can be reused: they are copied).
 */
public final class AsyncLog {
    private AsyncLog() {}

    private static final BlockingQueue<Object[]> QUEUE = new ArrayBlockingQueue<Object[]>(8192);
    private static final Object WRITE = new Object();
    private static final List<Object[]> swapped = new ArrayList<Object[]>(); // {LoggerConfig, name, original, wrap, level, filter}
    private static Thread worker;
    private static boolean installed;

    public static synchronized void set(boolean on) {
        try {
            if (on && !installed) install();
            else if (!on && installed) uninstall();
        } catch (Throwable t) {
            LogManager.getLogger("Sun Client").warn("Background logging unavailable: " + t);
        }
    }

    private static void install() {
        LoggerContext ctx = (LoggerContext) LogManager.getContext(false);
        Configuration cfg = ctx.getConfiguration();
        List<LoggerConfig> configs = new ArrayList<LoggerConfig>(cfg.getLoggers().values());
        LoggerConfig root = cfg.getLoggerConfig(LogManager.ROOT_LOGGER_NAME);
        if (!configs.contains(root)) configs.add(root);
        for (LoggerConfig lc : configs) {
            Map<String, Appender> apps = lc.getAppenders();
            for (Map.Entry<String, Appender> e : new ArrayList<Map.Entry<String, Appender>>(apps.entrySet())) {
                if (e.getValue() instanceof Wrap) continue;
                Level level = null; org.apache.logging.log4j.core.Filter filter = null;
                List<AppenderRef> refs = lc.getAppenderRefs();
                if (refs != null) for (AppenderRef r : refs) if (e.getKey().equals(r.getRef())) { level = r.getLevel(); filter = r.getFilter(); }
                Wrap w = new Wrap(e.getKey(), e.getValue());
                w.start();
                lc.removeAppender(e.getKey());
                lc.addAppender(w, level, filter);
                swapped.add(new Object[]{lc, e.getKey(), e.getValue(), w, level, filter});
            }
        }
        ctx.updateLoggers();
        if (worker == null) {
            worker = new Thread(new Runnable() { public void run() { loop(); } }, "Sun log writer");
            worker.setDaemon(true);
            worker.setPriority(Thread.MIN_PRIORITY + 1);
            worker.start();
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() { public void run() { drain(); } }, "Sun log flush"));
        }
        installed = true;
    }

    private static void uninstall() {
        drain();
        for (Object[] s : swapped) {
            LoggerConfig lc = (LoggerConfig) s[0];
            lc.removeAppender((String) s[1]);
            lc.addAppender((Appender) s[2], (Level) s[4], (org.apache.logging.log4j.core.Filter) s[5]);
        }
        swapped.clear();
        ((LoggerContext) LogManager.getContext(false)).updateLoggers();
        installed = false;
    }

    private static void loop() {
        while (true) {
            try {
                Object[] item = QUEUE.take();
                synchronized (WRITE) { write(item); }
            } catch (InterruptedException e) {
                return;
            } catch (Throwable ignored) {
                // a broken appender must not stop the others
            }
        }
    }

    /** Writes everything still queued, on the calling thread. */
    static void drain() {
        synchronized (WRITE) {
            Object[] item;
            while ((item = QUEUE.poll()) != null) {
                try { write(item); } catch (Throwable ignored) {}
            }
        }
    }

    private static void write(Object[] item) { ((Appender) item[0]).append((LogEvent) item[1]); }

    /** An immutable copy of an event that may be reused by the logging thread (log4j 2.6+); 2.0 events are kept. */
    private static LogEvent freeze(LogEvent e) {
        e.getThreadName(); // filled in lazily from the current thread: fix it to the game thread now
        try {
            return (LogEvent) e.getClass().getMethod("toImmutable").invoke(e);
        } catch (NoSuchMethodException n) {
            return e;
        } catch (Throwable t) {
            return e;
        }
    }

    static final class Wrap extends AbstractAppender {
        private final Appender target;

        @SuppressWarnings({"deprecation", "unchecked", "rawtypes"})
        Wrap(String name, Appender target) {
            super(name, null, (org.apache.logging.log4j.core.Layout) target.getLayout());
            this.target = target;
        }

        @Override
        public void append(LogEvent event) {
            if (event.getLevel() != null && event.getLevel().intLevel() <= Level.WARN.intLevel()) {
                synchronized (WRITE) {
                    drainLocked();
                    target.append(event);
                }
                return;
            }
            if (!QUEUE.offer(new Object[]{target, freeze(event)})) {
                synchronized (WRITE) {
                    drainLocked();
                    target.append(event);
                }
            }
        }

        private static void drainLocked() {
            Object[] item;
            while ((item = QUEUE.poll()) != null) {
                try { write(item); } catch (Throwable ignored) {}
            }
        }
    }
}
