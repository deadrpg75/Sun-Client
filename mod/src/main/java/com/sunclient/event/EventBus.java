package com.sunclient.event;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * Sun Client's own event bus, so the same client code runs on Forge and Legacy Fabric. Listeners are objects with
 * {@link SubscribeEvent} methods; each method receives the exact event class it declares. Registering an object
 * twice is ignored.
 */
public final class EventBus {
    private static final class Listener {
        final Object owner; final Method method;
        Listener(Object owner, Method method) { this.owner = owner; this.method = method; }
    }

    private static final Map<Class<?>, Listener[]> byEvent = new HashMap<Class<?>, Listener[]>();
    private static final Set<Object> registered = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());

    private EventBus() {}

    public static synchronized void register(Object owner) {
        if (!registered.add(owner)) return;
        for (Class<?> c = owner.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (!m.isAnnotationPresent(SubscribeEvent.class) || Modifier.isStatic(m.getModifiers())) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length != 1 || !Event.class.isAssignableFrom(p[0])) continue;
                m.setAccessible(true);
                Listener[] old = byEvent.get(p[0]);
                Listener[] now = old == null ? new Listener[1] : Arrays.copyOf(old, old.length + 1);
                now[now.length - 1] = new Listener(owner, m);
                byEvent.put(p[0], now);
            }
        }
    }

    /** Test only (ModSweep): when set, a listener's exception goes here instead of crashing the game. */
    public static volatile java.util.function.Consumer<Throwable> testErrors;

    /** Calls every listener of this event's class. Returns true if a listener cancelled it. */
    public static boolean post(Event e) {
        Listener[] ls;
        synchronized (EventBus.class) { ls = byEvent.get(e.getClass()); }
        if (ls != null) for (Listener l : ls) {
            try {
                l.method.invoke(l.owner, e);
            } catch (java.lang.reflect.InvocationTargetException x) {
                Throwable t = x.getCause();
                if (testErrors != null) { testErrors.accept(t); continue; }   // ModSweep: record and go on
                if (t instanceof RuntimeException) throw (RuntimeException) t;
                if (t instanceof Error) throw (Error) t;
                throw new RuntimeException(t);
            } catch (IllegalAccessException x) {
                throw new RuntimeException(x);
            }
        }
        return e.isCanceled();
    }

    /** True if anything listens for this event class (lets hooks skip building events nobody wants). */
    public static boolean has(Class<? extends Event> c) {
        synchronized (EventBus.class) { return byEvent.containsKey(c); }
    }
}
