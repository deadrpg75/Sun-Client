package com.sunclient.live;

import com.google.common.collect.MapMaker;

import java.lang.invoke.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What woven classes call at run time. A running class can't get new fields, public methods or interfaces, so a live mod's
 * fields live in a companion object, and calls to its methods and interfaces are linked here.
 */
public final class Side {
    private Side() {}

    // ------------------------------------------------------------------ companion objects for new fields

    private static final class Last { final Object self, data; Last(Object s, Object d) { self = s; data = d; } }

    /** One companion class: finds the companion of an object, made on first use. */
    public static final class Store {
        private final Map<Object, Object> all = new MapMaker().weakKeys().makeMap();
        private volatile Last last;
        private final Constructor<?> make;
        private final Method init;

        Store(Class<?> companion, Class<?> owner, String init) throws Exception {
            make = companion.getDeclaredConstructor();
            make.setAccessible(true);
            Method m = null;
            if (!init.isEmpty()) { m = owner.getDeclaredMethod(init); m.setAccessible(true); }
            this.init = m;
        }

        public Object of(Object self) {
            Last l = last;
            if (l != null && l.self == self) return l.data;
            Object d = all.get(self);
            if (d == null) {
                boolean mine = false;
                synchronized (this) {
                    d = all.get(self);
                    if (d == null) {
                        try { d = make.newInstance(); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                        all.put(self, d);
                        mine = true;
                    }
                }
                if (mine && init != null) call(init, self);
            }
            last = new Last(self, d);
            return d;
        }
    }

    /** Called by a companion class while it initialises: runs the static initialiser of the woven fields. */
    public static Store store(Class<?> companion, String owner, String init, String staticInit) throws Exception {
        Class<?> c = Class.forName(owner, false, companion.getClassLoader());
        Store s = new Store(companion, c, init);
        if (!staticInit.isEmpty()) { Method m = c.getDeclaredMethod(staticInit); m.setAccessible(true); STATICS.put(companion, m); }
        return s;
    }
    private static final Map<Class<?>, Method> STATICS = new ConcurrentHashMap<>();
    public static void statics(Class<?> companion) { Method m = STATICS.remove(companion); if (m != null) call(m, null); }

    private static void call(Method m, Object self) {
        try { m.invoke(self); }
        catch (InvocationTargetException e) { throw sneaky(e.getCause()); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }
    @SuppressWarnings("unchecked") private static <T extends Throwable> RuntimeException sneaky(Throwable t) throws T { throw (T) t; }

    // ------------------------------------------------------------------ interfaces a running class couldn't take

    /** Interface → the running classes that a live mod wanted to give it to. */
    static final Map<Class<?>, Set<Class<?>>> GIVEN = new ConcurrentHashMap<>();
    static void give(Class<?> face, Class<?> to) { GIVEN.computeIfAbsent(face, f -> ConcurrentHashMap.newKeySet()).add(to); }

    static boolean has(Class<?> c, Class<?> face) {
        if (face.isAssignableFrom(c)) return true;
        for (Map.Entry<Class<?>, Set<Class<?>>> e : GIVEN.entrySet())
            if (face.isAssignableFrom(e.getKey())) for (Class<?> k = c; k != null; k = k.getSuperclass()) if (e.getValue().contains(k)) return true;
        return false;
    }

    public static CallSite isA(MethodHandles.Lookup in, String name, MethodType type, Class<?> face) throws Exception {
        MethodHandle test = MethodHandles.lookup().findStatic(Side.class, "test", MethodType.methodType(boolean.class, ClassValue.class, Object.class));
        ClassValue<Boolean> known = new ClassValue<>() { @Override protected Boolean computeValue(Class<?> c) { return has(c, face); } };
        return new ConstantCallSite(test.bindTo(known).asType(type));
    }
    @SuppressWarnings("unused") private static boolean test(ClassValue<Boolean> known, Object o) { return o != null && known.get(o.getClass()); }

    /** A call through such an interface: the real interface method, or the private method woven into the class. */
    public static CallSite face(MethodHandles.Lookup in, String name, MethodType type, Class<?> face) throws Exception {
        Site s = new Site(in, name, type, face);
        s.setTarget(s.slow());
        return s;
    }

    private static final class Site extends MutableCallSite {
        final MethodHandles.Lookup in; final String name; final Class<?> face; int depth;
        Site(MethodHandles.Lookup in, String name, MethodType type, Class<?> face) { super(type); this.in = in; this.name = name; this.face = face; }

        MethodHandle slow() throws ReflectiveOperationException {
            MethodHandle pick = MethodHandles.lookup().findVirtual(Site.class, "pick", MethodType.methodType(MethodHandle.class, Object.class)).bindTo(this);
            return MethodHandles.foldArguments(MethodHandles.exactInvoker(type()), pick.asType(MethodType.methodType(MethodHandle.class, type().parameterType(0))));
        }

        final ClassValue<MethodHandle> found = new ClassValue<>() {
            @Override protected MethodHandle computeValue(Class<?> c) {
                try { return find(c).asType(type()); }
                catch (ReflectiveOperationException e) { throw new IncompatibleClassChangeError(c.getName() + " has no " + name + ": " + e); }
            }
        };

        @SuppressWarnings("unused") MethodHandle pick(Object self) throws ReflectiveOperationException {
            Class<?> c = Objects.requireNonNull(self).getClass();
            MethodHandle h = found.get(c);
            if (depth++ < 4) {
                MethodHandle same = MethodHandles.lookup().findStatic(Side.class, "same", MethodType.methodType(boolean.class, Class.class, Object.class))
                        .bindTo(c).asType(MethodType.methodType(boolean.class, type().parameterType(0)));
                setTarget(MethodHandles.guardWithTest(same, h, getTarget()));
            }
            return h;
        }

        MethodHandle find(Class<?> c) throws ReflectiveOperationException {
            MethodType plain = type().dropParameterTypes(0, 1);
            if (face.isAssignableFrom(c)) return MethodHandles.privateLookupIn(face, MethodHandles.lookup()).findVirtual(face, name, plain);
            for (Class<?> k = c; k != null; k = k.getSuperclass()) {
                MethodHandles.Lookup l = MethodHandles.privateLookupIn(k, MethodHandles.lookup());
                try { k.getDeclaredMethod(name, plain.parameterArray()); } catch (NoSuchMethodException next) { continue; }
                return l.findSpecial(k, name, plain, k);
            }
            throw new NoSuchMethodException(name + plain);
        }
    }
    @SuppressWarnings("unused") private static boolean same(Class<?> c, Object o) { return o != null && o.getClass() == c; }

    // ------------------------------------------------------------------ members a running class keeps private

    /** kind: v virtual, s static, n constructor, g / p field get / put, G / P static field get / put. */
    public static CallSite member(MethodHandles.Lookup in, String name, MethodType type, Class<?> owner, String kind, String member) throws Exception {
        MethodHandles.Lookup l = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
        MethodHandle h = switch (kind) {
            case "v" -> virtual(l, owner, member, type.dropParameterTypes(0, 1));
            case "s" -> l.findStatic(owner, member, type);
            case "n" -> l.findConstructor(owner, type.changeReturnType(void.class));
            default -> {
                Field f = field(owner, member);
                f.setAccessible(true);
                yield kind.equalsIgnoreCase("g") ? l.unreflectGetter(f) : l.unreflectSetter(f);
            }
        };
        return new ConstantCallSite(h.asType(type));
    }

    private static MethodHandle virtual(MethodHandles.Lookup l, Class<?> owner, String name, MethodType t) throws ReflectiveOperationException {
        for (Class<?> k = owner; k != null; k = k.getSuperclass()) {
            Method m;
            try { m = k.getDeclaredMethod(name, t.parameterArray()); } catch (NoSuchMethodException up) { continue; }
            MethodHandles.Lookup in = MethodHandles.privateLookupIn(k, MethodHandles.lookup());
            return Modifier.isPrivate(m.getModifiers()) ? in.findSpecial(k, name, t, k) : in.findVirtual(k, name, t);
        }
        return l.findVirtual(owner, name, t);
    }

    private static Field field(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) try { return k.getDeclaredField(name); } catch (NoSuchFieldException up) { /* the parent has it */ }
        throw new NoSuchFieldException(c.getName() + "." + name);
    }
}
