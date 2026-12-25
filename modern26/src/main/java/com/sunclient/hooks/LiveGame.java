package com.sunclient.hooks;

import com.mojang.blaze3d.platform.InputConstants;
import com.sunclient.mixin.KeyMappingAccess;
import com.sunclient.mixin.OptionsAccess;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** The Minecraft and Fabric API side of adding and removing mods while playing: entrypoints, events, keys, HUD and assets. */
public final class LiveGame {
    private LiveGame() {}

    /** Set while a mod joins: Fabric's key list accepts new keys then. */
    public static volatile boolean joining;
    /** Which class asked for a key. */
    public static final Map<KeyMapping, Class<?>> KEYS = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Runs a change on the game's thread while the world's own server stands still, so neither ever sees half of it (a hook
     * that is woven in before its mod has started, for one).
     */
    public static void between(Callable<Void> change) throws Exception {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        CountDownLatch still = new CountDownLatch(1), go = new CountDownLatch(1);
        if (server != null) server.execute(() -> { still.countDown(); try { go.await(20, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } });
        try {
            if (server != null) still.await(5, TimeUnit.SECONDS);
            onGame(change);
        } finally { go.countDown(); }
    }

    private static void onGame(Callable<Void> r) throws Exception {
        try { Minecraft.getInstance().submit(() -> { try { return r.call(); } catch (Exception e) { throw new CompletionException(e); } }).get(1, TimeUnit.MINUTES); }
        catch (ExecutionException e) { throw e.getCause() instanceof CompletionException c && c.getCause() instanceof Exception x ? x : e; }
    }

    /** Starts the new mods. On the game's thread. */
    public static void join(Predicate<Object> mine, Set<String> ids) throws Exception {
        forgetPackets(ids);
        joining = true;
        Object lines = debugLines();
        try {
            if (lines != null) { dropLines(lines, ids); field(lines.getClass(), "frozen").set(lines, false); }
            run("preLaunch", PreLaunchEntrypoint.class, ids, PreLaunchEntrypoint::onPreLaunch);
            run("main", ModInitializer.class, ids, ModInitializer::onInitialize);
            run("client", ClientModInitializer.class, ids, ClientModInitializer::onInitializeClient);
        } finally { joining = false; if (lines != null) field(lines.getClass(), "frozen").set(lines, true); }
        addKeys();
        catchUp(mine);
    }

    private static <T> void run(String key, Class<T> type, Set<String> ids, Consumer<T> go) {
        for (EntrypointContainer<T> c : FabricLoader.getInstance().getEntrypointContainers(key, type))
            if (ids.contains(c.getProvider().getMetadata().getId())) go.accept(c.getEntrypoint());
    }

    /** The list of F3 lines (a registry on 26.x, null before). */
    private static Object debugLines() throws Exception {
        try { return Class.forName("net.minecraft.client.core.registries.BuiltInClientRegistries").getField("DEBUG_SCREEN_ENTRY").get(null); } catch (ClassNotFoundException older) { return null; }
    }

    /** Takes a mod's F3 lines out again and numbers the rest anew. */
    private static void dropLines(Object lines, Set<String> ids) throws Exception {
        Class<?> c = lines.getClass();
        Map<Identifier, Object> at = value(lines, c, "byLocation");
        List<Object> gone = new ArrayList<>();
        at.entrySet().removeIf(e -> ids.contains(e.getKey().getNamespace()) && gone.add(e.getValue()));
        if (gone.isEmpty()) return;
        LiveGame.<List<Object>>value(lines, c, "byId").removeAll(gone);
        for (String map : new String[]{"byKey", "byValue"}) LiveGame.<Map<?, Object>>value(lines, c, map).values().removeAll(gone);
        LiveGame.<Map<net.minecraft.resources.ResourceKey<?>, ?>>value(lines, c, "registrationInfos").keySet().removeIf(k -> ids.contains(k.identifier().getNamespace()));
        Map<Object, Integer> number = value(lines, c, "toId");
        number.clear();
        int n = 0;
        for (Object h : LiveGame.<List<Object>>value(lines, c, "byId")) number.put(((net.minecraft.core.Holder<?>) h).value(), n++);
    }

    /** A mod that was here before finds its packet types taken by itself: it may register them again. */
    private static void forgetPackets(Set<String> ids) throws Exception {
        Class<?> c = Class.forName("net.fabricmc.fabric.impl.networking.PayloadTypeRegistryImpl");
        for (Field f : c.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || !c.isAssignableFrom(f.getType())) continue;
            f.setAccessible(true);
            LiveGame.<Map<Identifier, ?>>value(f.get(null), c, "packetTypes").keySet().removeIf(i -> ids.contains(i.getNamespace()));
        }
    }

    /** Tells the new mod what it missed: the game has started, and you may be in a world already. */
    private static void catchUp(Predicate<Object> mine) throws Exception {
        Minecraft mc = Minecraft.getInstance();
        for (Object l : listeners(ClientLifecycleEvents.CLIENT_STARTED, mine)) ((ClientLifecycleEvents.ClientStarted) l).onClientStarted(mc);
        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null) {
            List<Object> starting = listeners(ServerLifecycleEvents.SERVER_STARTING, mine), started = listeners(ServerLifecycleEvents.SERVER_STARTED, mine);
            if (starting.size() + started.size() > 0) server.execute(() -> {
                for (Object l : starting) ((ServerLifecycleEvents.ServerStarting) l).onServerStarting(server);
                for (Object l : started) ((ServerLifecycleEvents.ServerStarted) l).onServerStarted(server);
            });
        }
        ClientPacketListener net = mc.getConnection();
        if (net == null || mc.level == null) return;
        for (Object l : listeners(ClientPlayConnectionEvents.INIT, mine)) ((ClientPlayConnectionEvents.Init) l).onPlayInit(net, mc);
        for (Object l : listeners(ClientPlayConnectionEvents.JOIN, mine)) ((ClientPlayConnectionEvents.Join) l).onPlayReady(net, ClientPlayNetworking.getSender(), mc);
    }

    public static void resources() throws Exception {
        Minecraft mc = Minecraft.getInstance();
        CompletableFuture<?>[] done = {null};
        onGame(() -> { mc.getResourcePackRepository().reload(); done[0] = mc.reloadResourcePacks(); return null; });
        done[0].get(2, TimeUnit.MINUTES);
    }

    /** Builds the visible chunks again. */
    public static void redraw() throws Exception { onGame(() -> { if (Minecraft.getInstance().level != null) Minecraft.getInstance().levelExtractor.allChanged(); return null; }); }

    /** Takes the mods' listeners, HUD parts and keys away. On the game's thread. */
    public static void leave(Predicate<Object> mine, Set<String> ids) throws Exception {
        if (debugLines() != null) dropLines(debugLines(), ids);
        Minecraft mc = Minecraft.getInstance();
        if (mine.test(Screens.current())) Screens.close();
        Set<Object> events = value(null, Class.forName("net.fabricmc.fabric.impl.base.event.EventFactoryImpl"), "ARRAY_BACKED_EVENTS");
        for (Object e : new ArrayList<>(events)) drop(e, mine);
        Map<?, ?> roots = value(null, Class.forName("net.fabricmc.fabric.impl.client.rendering.hud.HudElementRegistryImpl"), "ROOT_ELEMENTS");
        for (Object root : roots.values()) LiveGame.<List<?>>value(root, root.getClass(), "layers").removeIf(l -> holds(l, mine, 0));
        removeKeys(mine);
    }

    /** True when a small wrapper (a lambda, a layer) carries something of the mod's. */
    private static boolean holds(Object o, Predicate<Object> mine, int depth) {
        if (o == null || o.getClass().getName().startsWith("java.")) return false;
        if (mine.test(o)) return true;
        if (depth > 3 || o instanceof Minecraft) return false;
        for (Field f : o.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
            try { f.setAccessible(true); if (holds(f.get(o), mine, depth + 1)) return true; } catch (Exception closed) { /* not one of ours */ }
        }
        return false;
    }

    // ------------------------------------------------------------------ events

    private static List<Object> listeners(Object event, Predicate<Object> mine) throws Exception {
        List<Object> out = new ArrayList<>();
        for (Object l : LiveGame.<Object[]>value(event, event.getClass(), "handlers")) if (mine.test(l)) out.add(l);
        return out;
    }

    private static void drop(Object event, Predicate<Object> mine) throws Exception {
        if (event == null) return;
        synchronized (value(event, event.getClass(), "lock")) {
            int left = 0;
            boolean any = false;
            Object[] all = value(event, event.getClass(), "handlers");
            List<?> phases = value(event, event.getClass(), "sortedPhases");
            if (has(event.getClass(), "stable")) {          // newer Fabric: one array, each phase a slice of it
                List<Object> keep = new ArrayList<>();
                for (Object phase : phases) {
                    int start = (int) value(phase, phase.getClass(), "start"), size = (int) value(phase, phase.getClass(), "size"), from = keep.size();
                    for (int i = start; i < start + size; i++) if (!mine.test(all[i])) keep.add(all[i]);
                    field(phase.getClass(), "start").setInt(phase, from);
                    field(phase.getClass(), "size").setInt(phase, keep.size() - from);
                }
                if (keep.size() == all.length) return;
                field(event.getClass(), "handlers").set(event, keep.toArray((Object[]) Array.newInstance(all.getClass().getComponentType(), 0)));
                Method m = field(event.getClass(), "handlers").getDeclaringClass().getDeclaredMethod("update");
                m.setAccessible(true);
                m.invoke(event);
                return;
            }
            for (Object phase : phases) {
                Object[] had = value(phase, phase.getClass(), "listeners");
                Object[] keep = Arrays.stream(had).filter(l -> !mine.test(l)).toArray(n -> (Object[]) Array.newInstance(had.getClass().getComponentType(), n));
                left += keep.length;
                if (keep.length == had.length) continue;
                any = true;
                field(phase.getClass(), "listeners").set(phase, keep);
            }
            if (!any) return;
            Method m = event.getClass().getDeclaredMethod("rebuildInvoker", int.class);
            m.setAccessible(true);
            m.invoke(event, left);
        }
    }

    // ------------------------------------------------------------------ keys

    private static List<KeyMapping> modKeys() throws Exception {
        Class<?> c;
        try { c = Class.forName("net.fabricmc.fabric.impl.client.keybinding.KeyBindingRegistryImpl"); }
        catch (ClassNotFoundException newer) { c = Class.forName("net.fabricmc.fabric.impl.client.keymapping.KeyMappingRegistryImpl"); }
        return value(null, c, "MODDED_KEY_BINDINGS");
    }

    /** Called while a mod registers a key. */
    public static void asked(KeyMapping key) {
        StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(s -> s.map(StackWalker.StackFrame::getDeclaringClass)
                .filter(c -> !c.getName().startsWith("net.fabricmc.fabric.") && c != LiveGame.class).findFirst()).ifPresent(c -> KEYS.put(key, c));
    }

    private static void addKeys() throws Exception {
        Minecraft mc = Minecraft.getInstance();
        List<KeyMapping> all = new ArrayList<>(List.of(mc.options.keyMappings)), fresh = new ArrayList<>();
        for (KeyMapping k : modKeys()) if (!all.contains(k)) fresh.add(k);
        if (fresh.isEmpty()) return;
        Map<String, String> saved = new HashMap<>();
        Path file = mc.gameDirectory.toPath().resolve("options.txt");
        if (Files.isRegularFile(file)) for (String l : Files.readAllLines(file, StandardCharsets.UTF_8)) if (l.startsWith("key_") && l.indexOf(':') > 0) saved.put(l.substring(4, l.indexOf(':')), l.substring(l.indexOf(':') + 1));
        for (KeyMapping k : fresh) {
            KeyMappingAccess.sun$all().put(k.getName(), k);
            String key = saved.get(k.getName());
            if (key != null) try { k.setKey(InputConstants.getKey(key)); } catch (IllegalArgumentException gone) { /* keeps its own key */ }
        }
        all.addAll(fresh);
        ((OptionsAccess) mc.options).sun$keys(all.toArray(new KeyMapping[0]));
        KeyMapping.resetMapping();
    }

    private static void removeKeys(Predicate<Object> mine) throws Exception {
        Minecraft mc = Minecraft.getInstance();
        Set<KeyMapping> gone = new HashSet<>();
        for (KeyMapping k : modKeys()) { Class<?> by = KEYS.get(k); if (mine.test(k) || by != null && mine.test(by)) gone.add(k); }
        if (gone.isEmpty()) return;
        modKeys().removeAll(gone);
        KeyMappingAccess.sun$all().values().removeAll(gone);
        ((OptionsAccess) mc.options).sun$keys(Arrays.stream(mc.options.keyMappings).filter(k -> !gone.contains(k)).toArray(KeyMapping[]::new));
        KeyMapping.resetMapping();
    }

    private static final Set<Class<?>> ENGINE = Set.of(net.minecraft.client.renderer.LevelRenderer.class, net.minecraft.client.renderer.ViewArea.class,
            net.minecraft.client.renderer.chunk.SectionRenderDispatcher.class, net.minecraft.client.renderer.chunk.SectionCompiler.class,
            net.minecraft.server.level.ChunkMap.class, net.minecraft.world.level.lighting.LevelLightEngine.class, net.minecraft.world.level.lighting.LightEngine.class,
            net.minecraft.world.level.chunk.LevelChunkSection.class, net.minecraft.world.level.chunk.PalettedContainer.class);
    /** The parts whose state can't be swapped under a running world: drawing, chunks and light. */
    public static boolean engine(Class<?> c) {
        for (Class<?> k = c; k != null; k = k.getDeclaringClass()) if (ENGINE.contains(k)) return true;
        return c.getName().startsWith("com.mojang.blaze3d.");
    }

    // ------------------------------------------------------------------ what stays until a new start

    /** What these mods put in the game's fixed lists ("block", "item"...), or null. */
    public static String registered(Set<String> ids) {
        for (Registry<?> r : BuiltInRegistries.REGISTRY) for (Identifier i : r.keySet()) if (ids.contains(i.getNamespace())) return r.key().identifier().getPath().replace('_', ' ') + "s";
        return null;
    }

    @SuppressWarnings("unchecked") private static <T> T value(Object o, Class<?> c, String name) throws Exception { return (T) field(c, name).get(o); }
    private static Field field(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) try { Field f = k.getDeclaredField(name); f.setAccessible(true); return f; } catch (NoSuchFieldException parent) { /* look there */ }
        throw new NoSuchFieldException(name);
    }
    private static boolean has(Class<?> c, String name) { try { field(c, name); return true; } catch (NoSuchFieldException no) { return false; } }

    /** The open screen; the 26.x copy differs. */
    static final class Screens {
        static Object current() { return Minecraft.getInstance().gui.screen(); }
        static void close() { Minecraft.getInstance().gui.setScreen(null); }
    }
}
