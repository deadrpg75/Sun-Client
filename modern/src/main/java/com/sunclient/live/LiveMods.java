package com.sunclient.live;

import com.sunclient.hooks.LiveGame;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.ModContainerImpl;
import net.fabricmc.loader.impl.discovery.ModCandidateImpl;
import net.fabricmc.loader.impl.discovery.ModDiscoverer;
import net.fabricmc.loader.impl.entrypoint.EntrypointStorage;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.metadata.EntrypointMetadata;
import net.fabricmc.loader.impl.metadata.LoaderModMetadata;
import net.fabricmc.loader.impl.metadata.VersionOverrides;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.FabricUtil;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.Config;

import java.io.File;
import java.lang.instrument.*;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Adds mods to the running game and takes them out again. The new mod joins Fabric Loader's list, its mixins are woven into the
 * classes that are already running (see {@link Fit} for what Java allows there), and its entrypoints run. Taking one out weaves
 * the same classes again without it. Whatever can't be done safely is refused before anything changes: {@link NeedsRestart}.
 */
public final class LiveMods {
    private LiveMods() {}
    private static final Logger LOG = LoggerFactory.getLogger("Sun Client live mods");

    /** One mod that this session added or took out. */
    private static final class Mod {
        final ModContainerImpl box;
        final List<IMixinConfig> configs = new ArrayList<>();
        Mod(ModContainerImpl box) { this.box = box; }
    }

    private static Instrumentation jvm;
    private static Object loaderClasses, transformer, processor;
    private static Method weave, isLoaded;
    private static String broken;
    /** Running classes as we last saw or made them, by internal name. */
    private static final Map<String, byte[]> RUNNING = new HashMap<>();
    /** Mods taken out in this session: their classes are still there, so the same file can come back. */
    private static final Map<String, Mod> AWAY = new HashMap<>();
    private static final Map<String, String> AWAY_FILE = new HashMap<>();
    /** Where live mods' classes come from. */
    private static final Set<Path> JARS = ConcurrentHashMap.newKeySet();

    // ------------------------------------------------------------------ getting ready

    /** Null when mods can be added while playing, else why not. */
    public static synchronized String unavailable() {
        if (jvm != null) return null;
        if (broken != null) return broken;
        try {
            Class<?> agent = ClassLoader.getSystemClassLoader().loadClass("com.sunclient.agent.Agent");
            Instrumentation i = (Instrumentation) agent.getField("handle").get(null);
            if (i == null || !i.isRedefineClassesSupported() || !i.isRetransformClassesSupported()) return broken = "this Java can't change a running game";
            ClassLoader game = FabricLauncherBase.getLauncher().getTargetClassLoader();
            loaderClasses = method(game.getClass(), "getDelegate").invoke(game);
            weave = method(loaderClasses.getClass(), "getPostMixinClassByteArray", String.class, boolean.class);
            isLoaded = method(loaderClasses.getClass(), "isClassLoaded", String.class);
            transformer = MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
            processor = field(transformer, "processor");
            field(processor, "configs"); field(processor, "pendingConfigs"); field(FabricLoaderImpl.INSTANCE, "mods");
            honest(i);
            newerFiles(i);
            i.addTransformer(new Joining(), false);
            jvm = i;
            return null;
        } catch (ClassNotFoundException e) { return broken = "the game was started without Sun Client's launcher"; }
        catch (Throwable t) { LOG.warn("Live mods are unavailable", t); return broken = "this Fabric Loader works differently"; }
    }

    /** Mixin refuses targets that are loaded already; while we prepare a mod it gets to hear that none is. */
    private static void honest(Instrumentation i) throws Exception {
        Class<?> service = Class.forName("net.fabricmc.loader.impl.launch.knot.MixinServiceKnot", false, FabricLoaderImpl.class.getClassLoader());
        boolean[] done = {false};
        ClassFileTransformer t = new ClassFileTransformer() {
            @Override public byte[] transform(ClassLoader l, String name, Class<?> c, ProtectionDomain d, byte[] b) {
                if (c != service) return null;
                ClassReader r = new ClassReader(b);
                org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(r, org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
                r.accept(new ClassVisitor(Opcodes.ASM9, w) {
                    @Override public MethodVisitor visitMethod(int access, String n, String desc, String sig, String[] ex) {
                        MethodVisitor m = super.visitMethod(access, n, desc, sig, ex);
                        if (!n.equals("isClassLoaded")) return m;
                        done[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, m) {
                            @Override public void visitCode() {
                                super.visitCode();
                                org.objectweb.asm.Label on = new org.objectweb.asm.Label();
                                visitFieldInsn(Opcodes.GETSTATIC, "com/sunclient/agent/Agent", "pretend", "Z");
                                visitJumpInsn(Opcodes.IFEQ, on);
                                visitInsn(Opcodes.ICONST_0);
                                visitInsn(Opcodes.IRETURN);
                                visitLabel(on);
                                visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                            }
                        };
                    }
                }, 0);
                return w.toByteArray();
            }
        };
        i.addTransformer(t, true);
        try { i.retransformClasses(service); } finally { i.removeTransformer(t); }
        if (!done[0]) throw new IllegalStateException("no isClassLoaded");
    }

    /** Resource name → the jar of a mod's newer version that holds it. */
    /** Mod id → why it couldn't join: asking again gives the same answer without touching the game. */
    private static final Map<String, String> REFUSED = new ConcurrentHashMap<>();
    private static final Map<String, Path> NEWER = new ConcurrentHashMap<>();
    private static boolean newerReady;

    /** The game's class loader asks {@code Agent.resource} first, so a mod that comes back as another version is read from its new jar. */
    private static void newerFiles(Instrumentation i) throws Exception {
        Class<?> agent = ClassLoader.getSystemClassLoader().loadClass("com.sunclient.agent.Agent");
        try { agent.getMethod("resource", String.class); agent.getMethod("stream", String.class); }
        catch (NoSuchMethodException old) { return; }                                 // an older launcher's agent
        Class<?> knot = FabricLauncherBase.getLauncher().getTargetClassLoader().getClass();
        boolean[] done = {false};
        ClassFileTransformer t = new ClassFileTransformer() {
            @Override public byte[] transform(ClassLoader l, String name, Class<?> c, ProtectionDomain d, byte[] b) {
                if (c != knot) return null;
                ClassReader r = new ClassReader(b);
                org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(r, org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
                r.accept(new ClassVisitor(Opcodes.ASM9, w) {
                    @Override public MethodVisitor visitMethod(int access, String n, String desc, String sig, String[] ex) {
                        MethodVisitor m = super.visitMethod(access, n, desc, sig, ex);
                        boolean url = (n.equals("getResource") || n.equals("findResource")) && desc.equals("(Ljava/lang/String;)Ljava/net/URL;");
                        boolean stream = n.equals("getResourceAsStream") && desc.equals("(Ljava/lang/String;)Ljava/io/InputStream;");
                        if (!url && !stream) return m;
                        done[0] = true;
                        String type = url ? "java/net/URL" : "java/io/InputStream";
                        return new MethodVisitor(Opcodes.ASM9, m) {
                            @Override public void visitCode() {
                                super.visitCode();
                                org.objectweb.asm.Label usual = new org.objectweb.asm.Label();
                                visitVarInsn(Opcodes.ALOAD, 1);
                                visitMethodInsn(Opcodes.INVOKESTATIC, "com/sunclient/agent/Agent", url ? "resource" : "stream", "(Ljava/lang/String;)L" + type + ";", false);
                                visitInsn(Opcodes.DUP);
                                visitJumpInsn(Opcodes.IFNULL, usual);
                                visitInsn(Opcodes.ARETURN);
                                visitLabel(usual);
                                visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[]{type});
                                visitInsn(Opcodes.POP);
                            }
                        };
                    }
                }, 0);
                return w.toByteArray();
            }
        };
        i.addTransformer(t, true);
        try { i.retransformClasses(knot); } finally { i.removeTransformer(t); }
        if (!done[0]) return;
        agent.getField("resources").set(null, (java.util.function.Function<String, java.net.URL>) name -> {
            Path jar = NEWER.get(name);
            if (jar == null) return null;
            try { return new java.net.URL("jar:" + jar.toUri() + "!/" + name); } catch (Exception e) { return null; }
        });
        newerReady = true;
    }

    private static void pretend(boolean on) throws ReflectiveOperationException {
        ClassLoader.getSystemClassLoader().loadClass("com.sunclient.agent.Agent").getField("pretend").setBoolean(null, on);
    }

    /** Links a live mod's own classes to what running classes keep to themselves, as they load. */
    private static final class Joining implements ClassFileTransformer {
        @Override public byte[] transform(ClassLoader l, String name, Class<?> c, ProtectionDomain d, byte[] b) {
            if (c != null || name == null || JARS.isEmpty() || Relink.FACES.isEmpty() && Relink.HIDDEN.isEmpty() && Relink.FINAL.isEmpty()) return null;
            Path from = source(d);
            boolean inner = name.indexOf('$') > 0 && RUNNING.containsKey(name.substring(0, name.indexOf('$')));
            if (!inner && (from == null || !JARS.contains(from)) && !RUNNING.containsKey(name) && !name.startsWith("org/spongepowered/asm/synthetic/")) return null;
            try {
                org.objectweb.asm.tree.ClassNode n = Fit.read(b);
                if (inner) n.nestHostClass = null;
                boolean changed = Relink.apply(n);
                return changed || inner ? Fit.write(n) : null;
            } catch (Throwable t) { LOG.error("Couldn't link {}", name, t); return null; }
        }
    }

    private static Path source(ProtectionDomain d) {
        try {
            CodeSource s = d == null ? null : d.getCodeSource();
            return s == null || s.getLocation() == null ? null : Path.of(s.getLocation().toURI()).toRealPath();
        } catch (Exception e) { return null; }
    }

    /** True for objects whose class (or the class its lambda was written in) comes from these jars. */
    static Predicate<Object> from(Set<Path> jars) { return o -> o != null && jars.contains(source((o instanceof Class<?> c ? c : o.getClass()).getProtectionDomain())); }

    // ------------------------------------------------------------------ adding

    /** Adds these jars to the running game. Call from a worker thread; returns the names of the mods that joined. */
    public static synchronized List<String> add(List<File> files) throws NeedsRestart {
        String no = unavailable();
        if (no != null) throw new NeedsRestart(no);
        List<Mod> joined = new ArrayList<>();
        FabricLoaderImpl loader = FabricLoaderImpl.INSTANCE;
        Set<Path> jars = new HashSet<>();
        List<Fit.Companion> companions = new ArrayList<>();
        Map<String, byte[]> next = new HashMap<>();
        boolean[] woven = {false};
        Map<Mod, Mod> swapped = new HashMap<>();
        try {
            List<ModCandidateImpl> fresh = discover(files);
            check(fresh);
            for (ModCandidateImpl c : fresh) {
                String refused = REFUSED.get(c.getId());
                if (refused != null) throw new NeedsRestart(refused);
                Mod back = AWAY.get(c.getId());
                if (back != null && !stamp(c).equals(AWAY_FILE.get(c.getId()))) {
                    if (!newerReady) throw new NeedsRestart("another version of it was used in this session");
                    Mod m = new Mod(new ModContainerImpl(c));
                    swapped.put(m, back);
                    joined.add(m);
                } else joined.add(back != null ? back : new Mod(new ModContainerImpl(c)));
            }
            for (Mod m : joined) for (Path p : m.box.getCodeSourcePaths()) jars.add(p.toRealPath());
            for (Mod m : swapped.keySet()) prefer(m);
            DECLARED.clear();
            for (Path p : jars) inspect(p);
            JARS.addAll(jars);

            List<ModContainerImpl> all = field(loader, "mods");
            Map<String, ModContainerImpl> byId = field(loader, "modMap");
            for (Mod m : joined) {
                all.add(m.box);
                byId.put(m.box.getMetadata().getId(), m.box);
                for (String p : m.box.getMetadata().getProvides()) byId.putIfAbsent(p, m.box);
                if (!AWAY.containsKey(m.box.getMetadata().getId()) || swapped.containsKey(m)) for (Path p : m.box.getCodeSourcePaths()) FabricLauncherBase.getLauncher().addToClassPath(p);
            }
            for (Mod m : joined) widen(m.box);
            adapters(joined);
            for (Mod m : joined) entrypoints(m.box);

            mixins(joined);
            boolean redraw = engine(joined);
            weave(joined, next, companions);
            for (Map.Entry<Mod, Mod> e : swapped.entrySet()) upgrade(e.getValue(), next, companions);
            LiveGame.between(() -> { commit(next, companions); woven[0] = true; LiveGame.join(from(jars), ids(joined)); return null; });
            if (jars.stream().anyMatch(LiveMods::hasAssets)) LiveGame.resources();
            if (redraw) LiveGame.redraw();
            for (Mod m : joined) { AWAY.remove(m.box.getMetadata().getId()); AWAY_FILE.remove(m.box.getMetadata().getId()); }
            List<String> names = new ArrayList<>();
            for (Mod m : joined) { names.add(m.box.getMetadata().getName()); LOG.info("{} {} joined the running game", m.box.getMetadata().getId(), m.box.getMetadata().getVersion()); }
            return names;
        } catch (Throwable t) {
            LOG.info("Not joining while the game runs", t);
            undo(joined, jars, companions, woven[0]);
            if (!woven[0] && t instanceof NeedsRestart r) for (Mod m : joined) REFUSED.put(m.box.getMetadata().getId(), r.getMessage());
            if (t instanceof NeedsRestart r) throw r;
            throw new NeedsRestart("it can't join a running game", t);
        } finally { try { pretend(false); } catch (ReflectiveOperationException ignored) { /* agent is there */ } }
    }

    /**
     * Whether these jars could join the running game, without changing anything: null when they can (as far as can be told
     * before trying), else why they need a new start. What they need is installed with them, so missing mods don't count.
     */
    public static synchronized String preview(List<File> files) {
        String no = unavailable();
        if (no != null) return no;
        try {
            List<ModCandidateImpl> fresh = discover(files);
            for (ModCandidateImpl c : fresh) {
                String refused = REFUSED.get(c.getId());
                if (refused != null) return refused;
                if (AWAY.containsKey(c.getId()) && !stamp(c).equals(AWAY_FILE.get(c.getId())) && !newerReady) return "another version of it was used in this session";
                for (ModDependency d : c.getMetadata().getDependencies()) {
                    if (d.getKind() != ModDependency.Kind.BREAKS) continue;
                    ModContainer m = FabricLoaderImpl.INSTANCE.getModContainer(d.getModId()).orElse(null);
                    if (m != null && d.matches(m.getMetadata().getVersion())) return "it doesn't work together with " + m.getMetadata().getName();
                }
            }
            for (ModContainer m : FabricLoaderImpl.INSTANCE.getAllMods()) for (ModDependency d : m.getMetadata().getDependencies())
                if (d.getKind() == ModDependency.Kind.BREAKS) for (ModCandidateImpl c : fresh)
                    if (c.getId().equals(d.getModId()) && d.matches(c.getVersion())) return m.getMetadata().getName() + " doesn't work together with it";
            try {
                for (ModCandidateImpl c : fresh) for (Path p : c.getPaths()) inspect(p);
                for (ModCandidateImpl c : fresh) for (Path p : c.getPaths()) { String why = scanMixins(p, c.getMetadata().getMixinConfigs(EnvType.CLIENT)); if (why != null) return why; }
            } finally { DECLARED.clear(); }
            return null;
        } catch (NeedsRestart e) { return e.getMessage(); }
        catch (Throwable t) { LOG.warn("Couldn't look at {}", files, t); return null; }
    }

    /** What its mixins would do to classes that are running: the cases that can't be woven into a running game. */
    private static String scanMixins(Path jar, Collection<String> configs) throws Exception {
        try (FileSystem z = FileSystems.newFileSystem(jar)) {
            for (String name : configs) {
                Path cfg = z.getPath(name);
                if (!Files.isRegularFile(cfg)) continue;
                com.google.gson.JsonObject o = com.google.gson.JsonParser.parseString(Files.readString(cfg)).getAsJsonObject();
                String pkg = o.has("package") ? o.get("package").getAsString().replace('.', '/') + "/" : "";
                for (String list : new String[]{"mixins", "client"}) {
                    if (!o.has(list) || !o.get(list).isJsonArray()) continue;
                    for (com.google.gson.JsonElement e : o.getAsJsonArray(list)) {
                        Path cls = z.getPath(pkg + e.getAsString().replace('.', '/') + ".class");
                        if (!Files.isRegularFile(cls)) continue;
                        org.objectweb.asm.tree.ClassNode n = Fit.read(Files.readAllBytes(cls));
                        boolean overwrite = false;
                        for (org.objectweb.asm.tree.MethodNode m : n.methods) if (m.visibleAnnotations != null)
                            for (org.objectweb.asm.tree.AnnotationNode a : m.visibleAnnotations) overwrite |= a.desc.endsWith("/Overwrite;");
                        for (String t : targetsOf(n)) {
                            Class<?> on = running(t);
                            if (on == null) continue;
                            String nice = t.substring(t.lastIndexOf('/') + 1);
                            if (!n.interfaces.isEmpty() && on.getSuperclass() == Record.class) return "it changes a part of the game that can't change while it runs";
                            if (overwrite && LiveGame.engine(on)) return "it changes how the game draws or loads the world";
                        }
                    }
                }
            }
        }
        return null;
    }

    private static List<String> targetsOf(org.objectweb.asm.tree.ClassNode n) {
        List<String> out = new ArrayList<>();
        List<org.objectweb.asm.tree.AnnotationNode> all = new ArrayList<>();
        if (n.invisibleAnnotations != null) all.addAll(n.invisibleAnnotations);
        if (n.visibleAnnotations != null) all.addAll(n.visibleAnnotations);
        for (org.objectweb.asm.tree.AnnotationNode a : all) {
            if (!a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                Object v = a.values.get(i + 1);
                if (!(v instanceof List<?> l)) continue;
                for (Object x : l) out.add(x instanceof org.objectweb.asm.Type t ? t.getInternalName() : x.toString().replace('.', '/'));
            }
        }
        return out;
    }

    /** The newer version's files win from now on; what Mixin and its class cache remember of the old one is forgotten. */
    private static void prefer(Mod m) throws Exception {
        Set<String> names = new HashSet<>();
        for (Path p : m.box.getCodeSourcePaths()) {
            Path jar = p.toRealPath();
            try (FileSystem z = FileSystems.newFileSystem(jar); Stream<Path> s = Files.walk(z.getPath("/"))) {
                s.filter(Files::isRegularFile).forEach(f -> { String n = f.toString().substring(1); NEWER.put(n, jar); if (n.endsWith(".class")) names.add(n.substring(0, n.length() - 6)); });
            }
        }
        Map<String, Object> configs = LiveMods.<Map<String, Object>>field(null, Config.class, "allConfigs");
        for (String c : m.box.getMetadata().getMixinConfigs(EnvType.CLIENT)) configs.remove(c);
        Class<?> info = Class.forName("org.spongepowered.asm.mixin.transformer.ClassInfo", true, IMixinInfo.class.getClassLoader());
        Map<String, Object> cache = LiveMods.<Map<String, Object>>field(null, info, "cache");
        for (String n : names) if (running(n) == null) cache.remove(n);
    }

    /** Classes the old version loaded take the new version's code. */
    private static void upgrade(Mod old, Map<String, byte[]> next, List<Fit.Companion> companions) throws Exception {
        Set<Path> oldJars = new HashSet<>();
        for (Path p : old.box.getCodeSourcePaths()) try { oldJars.add(p.toRealPath()); } catch (Exception gone) { oldJars.add(p.toAbsolutePath()); }
        Map<String, Class<?>> todo = new LinkedHashMap<>();
        ClassLoader game = FabricLauncherBase.getLauncher().getTargetClassLoader();
        for (Class<?> c : jvm.getAllLoadedClasses()) {
            if (c.getClassLoader() != game || c.isArray() || c.isHidden()) continue;
            String n = c.getName().replace('.', '/');
            if (next.containsKey(n) || !NEWER.containsKey(n + ".class")) continue;
            Path from = source(c.getProtectionDomain());
            if (from != null && oldJars.contains(from)) todo.put(n, c);
        }
        capture(todo);
        for (Map.Entry<String, Class<?>> e : todo.entrySet()) {
            Class<?> c = e.getValue();
            byte[] now;
            try { FabricLiveMixins.freshNames(c.getName()); now = (byte[]) weave.invoke(loaderClasses, c.getName(), true); }
            catch (InvocationTargetException x) { setField(processor, "errorState", false); throw new NeedsRestart("its new version of " + c.getSimpleName() + " doesn't fit a running game", x.getCause()); }
            if (now == null || Arrays.equals(now, RUNNING.get(e.getKey()))) continue;
            Fit.Result r = Fit.fit(RUNNING.get(e.getKey()), now, LiveMods::live, (name, desc) -> declares(c, name, desc));
            next.put(e.getKey(), r.bytes());
            if (r.companion() != null) companions.add(r.companion());
        }
        LOG.info("{}: {} classes of the old version take the new code", old.box.getMetadata().getId(), todo.size());
    }

    private static void undo(List<Mod> joined, Set<Path> jars, List<Fit.Companion> companions, boolean started) {
        try {
            if (started) take(joined, jars);
            else { forget(joined); for (Fit.Companion c : companions) Fit.forget(c.name()); }
        } catch (Throwable t) { LOG.warn("Couldn't take everything back", t); }
        // half of its classes may be loaded: this session leaves it alone
        // a mod that never started has nothing of its own running: the next try starts clean
        if (started) for (Mod m : joined) { AWAY.put(m.box.getMetadata().getId(), m); AWAY_FILE.put(m.box.getMetadata().getId(), ""); }
    }

    private static Set<String> ids(List<Mod> mods) { Set<String> s = new HashSet<>(); for (Mod m : mods) s.add(m.box.getMetadata().getId()); return s; }
    private static boolean hasAssets(Path jar) {
        try (FileSystem z = FileSystems.newFileSystem(jar)) { return Files.isDirectory(z.getPath("assets")); } catch (Exception e) { return true; }
    }
    private static String stamp(ModCandidateImpl c) {
        try { Path p = c.getPaths().get(0); return p.getFileName() + ":" + Files.size(p) + ":" + c.getVersion(); } catch (Exception e) { return "?"; }
    }

    /** Reads the jars like Fabric Loader does at the start, nested ones included, without those that are there already. */
    private static List<ModCandidateImpl> discover(List<File> files) throws Exception {
        FabricLoaderImpl loader = FabricLoaderImpl.INSTANCE;
        ModDiscoverer d = new ModDiscoverer(new VersionOverrides(), loader.getDependencyOverrides());
        Class<?> finder = Class.forName("net.fabricmc.loader.impl.discovery.ModCandidateFinder", false, FabricLoaderImpl.class.getClassLoader());
        Object mine = Proxy.newProxyInstance(finder.getClassLoader(), new Class<?>[]{finder}, (p, m, a) -> {
            if (!m.getName().equals("findCandidates")) return m.getName().equals("hashCode") ? 1 : m.getName().equals("equals") ? (Object) (p == a[0]) : "live";
            Method accept = method(a[0].getClass().getInterfaces()[0], "accept", List.class, boolean.class);
            for (File f : files) accept.invoke(a[0], new ArrayList<>(List.of(f.toPath().toRealPath())), false);
            return null;
        });
        method(ModDiscoverer.class, "addCandidateFinder", finder).invoke(d, mine);
        List<ModCandidateImpl> found = d.discoverMods(loader, new HashMap<>());
        Map<String, ModCandidateImpl> best = new LinkedHashMap<>();
        for (ModCandidateImpl c : found) {
            if (c.isBuiltin() || loader.isModLoaded(c.getId())) {
                if (!c.isBuiltin() && c.getParentMods().isEmpty()) throw new NeedsRestart("another version of it is running");
                continue;
            }
            ModCandidateImpl had = best.get(c.getId());
            if (had == null || newer(c.getVersion(), had.getVersion())) best.put(c.getId(), c);
        }
        Path out = loader.getGameDir().resolve(".fabric/processedMods");
        List<ModCandidateImpl> list = new ArrayList<>(best.values());
        for (ModCandidateImpl c : list) if (!c.hasPath()) { Files.createDirectories(out); c.setPaths(Collections.singletonList(c.copyToDir(out, false))); }
        if (list.isEmpty()) throw new NeedsRestart("it isn't a Fabric mod");
        return list;
    }
    @SuppressWarnings({"unchecked", "rawtypes"}) private static boolean newer(Version a, Version b) { return ((Comparable) a).compareTo(b) > 0; }

    private static void check(List<ModCandidateImpl> fresh) throws NeedsRestart {
        Map<String, Version> have = new HashMap<>();
        for (ModContainer m : FabricLoaderImpl.INSTANCE.getAllMods()) {
            have.put(m.getMetadata().getId(), m.getMetadata().getVersion());
            for (String p : m.getMetadata().getProvides()) have.putIfAbsent(p, m.getMetadata().getVersion());
        }
        for (ModCandidateImpl c : fresh) { have.put(c.getId(), c.getVersion()); for (String p : c.getProvides()) have.putIfAbsent(p, c.getVersion()); }
        for (ModCandidateImpl c : fresh) for (ModDependency d : c.getMetadata().getDependencies()) {
            Version v = have.get(d.getModId());
            if (d.getKind() == ModDependency.Kind.DEPENDS && (v == null || !d.matches(v))) throw new NeedsRestart("it needs " + (v == null ? d.getModId() : "another version of " + d.getModId()));
            if (d.getKind() == ModDependency.Kind.BREAKS && v != null && d.matches(v)) throw new NeedsRestart("it doesn't work together with " + d.getModId());
        }
        for (ModContainer m : FabricLoaderImpl.INSTANCE.getAllMods()) for (ModDependency d : m.getMetadata().getDependencies()) {
            if (d.getKind() != ModDependency.Kind.BREAKS) continue;
            for (ModCandidateImpl c : fresh) if (c.getId().equals(d.getModId()) && d.matches(c.getVersion())) throw new NeedsRestart(m.getMetadata().getName() + " doesn't work together with it");
        }
    }

    /** Every method that the joining mods' own classes declare. */
    private static final Set<String> DECLARED = new HashSet<>();

    /** New blocks, items, mobs and world generation are fixed when the game starts. */
    private static void inspect(Path jar) throws Exception {
        try (FileSystem z = FileSystems.newFileSystem(jar)) {
            Path data = z.getPath("data");
            if (Files.isDirectory(data)) try (Stream<Path> s = Files.walk(data, 3)) {
                if (s.anyMatch(p -> p.getFileName() != null && (p.getFileName().toString().startsWith("worldgen") || p.getFileName().toString().startsWith("dimension")))) throw new NeedsRestart("it changes how worlds are made");
            }
            List<Path> classes;
            try (Stream<Path> s = Files.walk(z.getPath("/"))) { classes = s.filter(p -> p.toString().endsWith(".class") && !p.toString().startsWith("/META-INF")).toList(); }
            boolean[] registers = {false}, mixin = {false};
            for (Path p : classes) new ClassReader(Files.readAllBytes(p)).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override public void visit(int v, int a, String n, String s, String parent, String[] f) { mixin[0] = false; }
                @Override public org.objectweb.asm.AnnotationVisitor visitAnnotation(String d, boolean seen) { mixin[0] |= d.equals("Lorg/spongepowered/asm/mixin/Mixin;"); return null; }
                @Override public MethodVisitor visitMethod(int a, String n, String d, String s, String[] e) {
                    if (!mixin[0]) DECLARED.add(n + d);
                    return new MethodVisitor(Opcodes.ASM9) {
                        boolean debugScreen = mixin[0];          // F3 lines are the one list that may grow while playing
                        @Override public void visitFieldInsn(int op, String owner, String name, String desc) { debugScreen |= name.equals("DEBUG_SCREEN_ENTRY"); }
                        @Override public void visitMethodInsn(int op, String owner, String name, String desc, boolean itf) {
                            if (op == Opcodes.INVOKESTATIC && !debugScreen && (owner.equals("net/minecraft/class_2378") || owner.equals("net/minecraft/core/Registry"))) registers[0] = true;
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            // lists it may not join stay closed: adding to them fails while it starts, and it is taken out again
        }
    }

    /** What the mod's access widener opens: classes that aren't loaded get it for real, the others are reached through {@link Side}. */
    private static void widen(ModContainerImpl mod) throws Exception {
        LoaderModMetadata meta = mod.getMetadata();
        if (meta.getClassTweaker() == null) return;
        Path file = mod.findPath(meta.getClassTweaker()).orElse(null);
        if (file == null) return;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            int cut = line.indexOf('#');
            String[] w = (cut < 0 ? line : line.substring(0, cut)).trim().split("\\s+");
            if (w.length < 3 || w[0].equals("accessWidener") || w[0].equals("classTweaker")) continue;
            String how = w[0].replace("transitive-", ""), what = w[1];
            Class<?> c = running(w[2]);
            if (c == null) continue;
            String nice = c.getSimpleName();
            if (what.equals("class")) {
                if (how.equals("extendable") ? Modifier.isFinal(c.getModifiers()) || !open(c.getModifiers()) : !open(c.getModifiers())) throw new NeedsRestart("it opens up " + nice);
            } else if (what.equals("method") && w.length >= 5) {
                Executable m = executable(c, w[3], w[4]);
                if (m == null) continue;
                if (how.equals("extendable") && (Modifier.isFinal(m.getModifiers()) || !open(m.getModifiers())) && DECLARED.contains(w[3] + w[4])) throw new NeedsRestart("it replaces " + nice + "." + w[3]);
                if (!Modifier.isPublic(m.getModifiers())) Relink.HIDDEN.add(Relink.key(w[2], w[3], w[4]));
            } else if (what.equals("field") && w.length >= 5) {
                Field f;
                try { f = c.getDeclaredField(w[3]); } catch (NoSuchFieldException none) { continue; }
                if (!Modifier.isPublic(f.getModifiers())) Relink.HIDDEN.add(Relink.key(w[2], w[3], w[4]));
                if (how.equals("mutable") && Modifier.isFinal(f.getModifiers())) {
                    if (Modifier.isStatic(f.getModifiers())) throw new NeedsRestart("it changes a constant of " + nice);
                    Relink.FINAL.add(Relink.key(w[2], w[3], w[4]));
                }
            } else throw new NeedsRestart("it changes " + nice);
        }
        Object tweaker = FabricLoaderImpl.INSTANCE.getClassTweaker();
        Method create = null;
        Class<?> reader = Class.forName(FabricLoaderImpl.class.getMethod("getClassTweaker").getReturnType().getPackageName() + ".ClassTweakerReader", true, FabricLoaderImpl.class.getClassLoader());
        for (Method m : reader.getMethods()) if (m.getName().equals("create")) create = m;
        try (java.io.BufferedReader r = Files.newBufferedReader(file)) {
            reader.getMethod("read", java.io.BufferedReader.class, String.class).invoke(create.invoke(null, tweaker), r, FabricLauncherBase.getLauncher().getMappingConfiguration().getRuntimeNamespace());
        }
    }
    private static boolean open(int access) { return Modifier.isPublic(access) || Modifier.isProtected(access); }

    private static Executable executable(Class<?> c, String name, String desc) {
        if (name.equals("<init>")) { for (Constructor<?> k : c.getDeclaredConstructors()) if (org.objectweb.asm.Type.getConstructorDescriptor(k).equals(desc)) return k; }
        else for (Method m : c.getDeclaredMethods()) if (m.getName().equals(name) && org.objectweb.asm.Type.getMethodDescriptor(m).equals(desc)) return m;
        return null;
    }

    private static Class<?> running(String internal) throws ReflectiveOperationException {
        String n = internal.replace('/', '.');
        return (boolean) isLoaded.invoke(loaderClasses, n) ? Class.forName(n, false, FabricLauncherBase.getLauncher().getTargetClassLoader()) : null;
    }

    private static void adapters(List<Mod> joined) throws Exception {
        Map<String, Object> map = field(FabricLoaderImpl.INSTANCE, "adapterMap");
        for (Mod m : joined) for (Map.Entry<String, String> e : m.box.getMetadata().getLanguageAdapterDefinitions().entrySet())
            if (!map.containsKey(e.getKey())) map.put(e.getKey(), Class.forName(e.getValue(), true, FabricLauncherBase.getLauncher().getTargetClassLoader()).getDeclaredConstructor().newInstance());
    }

    private static void entrypoints(ModContainerImpl mod) throws Exception {
        EntrypointStorage s = field(FabricLoaderImpl.INSTANCE, "entrypointStorage");
        for (String key : mod.getMetadata().getEntrypointKeys()) for (EntrypointMetadata e : mod.getMetadata().getEntrypoints(key)) s.add(mod, key, e, field(FabricLoaderImpl.INSTANCE, "adapterMap"));
        if (!mod.getMetadata().getOldInitializers().isEmpty()) throw new NeedsRestart("it is made for a very old Fabric");
    }

    // ------------------------------------------------------------------ mixins

    /** Other threads load classes all the time: Mixin's lists change only under its own two locks, taken in its own order. */
    private static void mixins(List<Mod> joined) throws Exception { synchronized (transformer) { synchronized (processor) { mixinsLocked(joined); } } }

    private static void mixinsLocked(List<Mod> joined) throws Exception {
        List<Object> configs = field(processor, "configs");
        boolean any = false;
        Map<String, Mod> owner = new HashMap<>();
        for (Mod m : joined) {
            if (!m.configs.isEmpty()) { for (IMixinConfig c : m.configs) if (!configs.contains(c)) configs.add(c); continue; }     // back again
            for (String name : m.box.getMetadata().getMixinConfigs(EnvType.CLIENT)) { Mixins.addConfiguration(name); owner.put(name, m); any = true; }
        }
        if (any) {
            for (Config c : Mixins.getConfigs()) {
                Mod m = owner.get(c.getName());
                if (m == null) continue;
                c.getConfig().decorate(FabricUtil.KEY_MOD_ID, m.box.getMetadata().getId());
                c.getConfig().decorate(FabricUtil.KEY_COMPATIBILITY, FabricUtil.COMPATIBILITY_LATEST);
                m.configs.add(c.getConfig());
            }
            pretend(true);
            try {
                MixinEnvironment env = MixinEnvironment.getCurrentEnvironment();
                method(processor.getClass(), "selectConfigs", MixinEnvironment.class).invoke(processor, env);
                for (Method p : processor.getClass().getDeclaredMethods()) if (p.getName().equals("prepareConfigs")) { p.setAccessible(true); p.invoke(processor, env, field(processor, "extensions")); }
            } finally { pretend(false); }
        }
        sort(configs);
        for (Mod m : joined) for (IMixinConfig c : m.configs) if (!configs.contains(c)) throw new NeedsRestart("its changes to the game couldn't be read");
    }
    @SuppressWarnings({"unchecked", "rawtypes"}) private static void sort(List<Object> l) { Collections.sort((List) l); }

    private static Set<String> targets(List<Mod> mods) throws Exception {
        Set<String> all = new LinkedHashSet<>();
        for (Mod m : mods) for (IMixinConfig c : m.configs) for (IMixinInfo i : FabricLiveMixins.of(c)) for (String t : i.getTargetClasses()) all.add(t.replace('.', '/'));
        return all;
    }

    /**
     * True when these mods touch drawing, chunks or light. Small hooks there can come and go; a mod that replaces methods or
     * changes how those parts are set up would find them half its own, so it needs a new start.
     */
    private static boolean engine(List<Mod> mods) throws Exception {
        boolean any = false;
        for (Mod m : mods) for (IMixinConfig c : m.configs) for (IMixinInfo i : FabricLiveMixins.of(c)) for (String t : i.getTargetClasses()) {
            Class<?> on = running(t.replace('.', '/'));
            if (on == null || !LiveGame.engine(on)) continue;
            any = true;
            for (org.objectweb.asm.tree.MethodNode n : i.getClassNode(0).methods) if (n.visibleAnnotations != null) for (org.objectweb.asm.tree.AnnotationNode a : n.visibleAnnotations)
                if (a.desc.endsWith("/Overwrite;") || a.values != null && a.values.toString().contains("<init>")) throw new NeedsRestart("it changes how the game draws or loads the world");
        }
        return any;
    }

    /** Weaves every running class these mods touch, with the mods that are in Mixin's list right now. */
    private static void weave(List<Mod> mods, Map<String, byte[]> next, List<Fit.Companion> companions) throws Exception {
        Map<String, Class<?>> todo = new LinkedHashMap<>();
        for (String t : targets(mods)) { Class<?> c = running(t); if (c != null) todo.put(t, c); }
        capture(todo);
        Map<String, Set<String>> given = new HashMap<>();
        for (Map.Entry<String, Class<?>> e : todo.entrySet()) {
            Class<?> c = e.getValue();
            byte[] woven;
            FabricLiveMixins.freshNames(c.getName());
            try { woven = (byte[]) weave.invoke(loaderClasses, c.getName(), true); }
            catch (InvocationTargetException x) {
                setField(processor, "errorState", false);
                Throwable why = x.getCause();
                while (why.getCause() != null) why = why.getCause();
                throw new NeedsRestart("its changes to " + c.getSimpleName() + " don't fit a running game", why);
            }
            Fit.Result r = Fit.fit(RUNNING.get(e.getKey()), woven, LiveMods::live, (name, desc) -> declares(c, name, desc));
            next.put(e.getKey(), r.bytes());
            if (r.companion() != null) companions.add(r.companion());
            for (String f : r.faces()) given.computeIfAbsent(f, k -> new LinkedHashSet<>()).add(e.getKey());
        }
        Relink.FACES.addAll(given.keySet());
        for (Map.Entry<String, Set<String>> e : given.entrySet()) {
            Class<?> face = Class.forName(e.getKey().replace('/', '.'), false, FabricLauncherBase.getLauncher().getTargetClassLoader());
            for (String to : e.getValue()) Side.give(face, todo.get(to));
        }
        // classes woven before the last name was known are linked again
        for (Map.Entry<String, byte[]> e : next.entrySet()) {
            org.objectweb.asm.tree.ClassNode n = Fit.read(e.getValue());
            if (Relink.apply(n)) e.setValue(Fit.write(n));
        }
    }

    private static boolean live(String internal) {
        try {
            java.net.URL u = FabricLauncherBase.getLauncher().getTargetClassLoader().getResource(internal + ".class");
            if (u == null) return false;
            String s = u.getPath();                                        // file:/folder/mod.jar!/a/b.class
            if (!u.getProtocol().equals("jar") || s.indexOf("!/") < 0) return false;
            return JARS.contains(Path.of(java.net.URI.create(s.substring(0, s.indexOf("!/")))).toRealPath());
        } catch (Exception e) { return false; }
    }

    private static boolean declares(Class<?> c, String name, String desc) {
        for (Class<?> k = c.getSuperclass(); k != null; k = k.getSuperclass()) if (executable(k, name, desc) instanceof Method m && !Modifier.isPrivate(m.getModifiers())) return true;
        Deque<Class<?>> faces = new ArrayDeque<>();
        for (Class<?> k = c; k != null; k = k.getSuperclass()) faces.addAll(List.of(k.getInterfaces()));
        while (!faces.isEmpty()) { Class<?> f = faces.pop(); if (executable(f, name, desc) != null) return true; faces.addAll(List.of(f.getInterfaces())); }
        return false;
    }

    /** What these classes look like right now, straight from the running Java. */
    private static void capture(Map<String, Class<?>> classes) throws Exception {
        List<Class<?>> ask = new ArrayList<>();
        for (Map.Entry<String, Class<?>> e : classes.entrySet()) if (!RUNNING.containsKey(e.getKey())) ask.add(e.getValue());
        if (ask.isEmpty()) return;
        Set<Class<?>> set = new HashSet<>(ask);
        ClassFileTransformer t = new ClassFileTransformer() {
            @Override public byte[] transform(ClassLoader l, String name, Class<?> c, ProtectionDomain d, byte[] b) { if (c != null && set.contains(c)) RUNNING.put(name, b); return null; }
        };
        jvm.addTransformer(t, true);
        try { jvm.retransformClasses(ask.toArray(new Class<?>[0])); } finally { jvm.removeTransformer(t); }
        for (Map.Entry<String, Class<?>> e : classes.entrySet()) if (!RUNNING.containsKey(e.getKey())) throw new NeedsRestart("Java keeps " + e.getValue().getSimpleName() + " closed");
    }

    /** All classes change at once or none does. */
    private static void commit(Map<String, byte[]> next, List<Fit.Companion> companions) throws Exception {
        for (Fit.Companion c : companions) {
            String owner = c.name().substring(0, c.name().lastIndexOf("$$Sun"));
            MethodHandles.privateLookupIn(Class.forName(owner, false, FabricLauncherBase.getLauncher().getTargetClassLoader()), MethodHandles.lookup()).defineClass(c.bytes());
        }
        if (next.isEmpty()) return;
        ClassDefinition[] all = new ClassDefinition[next.size()];
        int i = 0;
        for (Map.Entry<String, byte[]> e : next.entrySet()) all[i++] = new ClassDefinition(running(e.getKey()), e.getValue());
        String dump = System.getProperty("sun.live.dump");
        if (dump != null) for (Map.Entry<String, byte[]> e : next.entrySet()) {
            Path p = Path.of(dump, e.getKey() + ".class");
            Files.createDirectories(p.getParent());
            Files.write(p, e.getValue());
            Files.write(Path.of(dump, e.getKey() + ".old.class"), RUNNING.get(e.getKey()));
        }
        long from = System.nanoTime();
        jvm.redefineClasses(all);
        RUNNING.putAll(next);
        LOG.info("Wove {} running classes in {} ms", all.length, (System.nanoTime() - from) / 1000000);
    }

    // ------------------------------------------------------------------ removing

    /** Takes the mods of these jars out of the running game. Call from a worker thread. */
    public static synchronized void remove(List<File> files) throws NeedsRestart {
        String no = unavailable();
        if (no != null) throw new NeedsRestart(no);
        try {
            Set<Path> gone = new HashSet<>();
            for (File f : files) gone.add(f.toPath().toRealPath());
            List<Mod> leaving = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            for (ModContainerImpl m : new ArrayList<>(FabricLoaderImpl.INSTANCE.getModsInternal())) if (inside(m, gone)) { leaving.add(new Mod(m)); ids.add(m.getMetadata().getId()); }
            if (leaving.isEmpty()) return;                                              // it never joined
            // a library inside its jar that others use stays
            for (boolean more = true; more; ) {
                more = false;
                for (ModContainer m : FabricLoaderImpl.INSTANCE.getAllMods()) if (!ids.contains(m.getMetadata().getId()))
                    for (ModDependency d : m.getMetadata().getDependencies()) if (d.getKind() == ModDependency.Kind.DEPENDS && ids.contains(d.getModId())) {
                        Mod lib = leaving.stream().filter(x -> x.box.getMetadata().getId().equals(d.getModId())).findFirst().orElseThrow();
                        if (lib.box.getOrigin().getKind() != net.fabricmc.loader.api.metadata.ModOrigin.Kind.NESTED) throw new NeedsRestart(m.getMetadata().getName() + " needs it");
                        leaving.remove(lib); ids.remove(d.getModId()); more = true;
                    }
            }
            Set<Path> jars = new HashSet<>();
            for (Mod m : leaving) configs(m);
            boolean redraw = engine(leaving);
            for (Mod m : leaving) for (Path p : m.box.getCodeSourcePaths()) jars.add(p.toRealPath());
            String kept = LiveGame.registered(ids);
            if (kept != null) throw new NeedsRestart("the game still has its " + kept);
            for (Mod m : leaving) for (Path p : m.box.getCodeSourcePaths()) stamp(m, p);
            take(leaving, jars);
            if (jars.stream().anyMatch(LiveMods::hasAssets)) LiveGame.resources();
            if (redraw) LiveGame.redraw();
            for (Mod m : leaving) LOG.info("{} left the running game", m.box.getMetadata().getId());
        } catch (NeedsRestart e) { LOG.info("Not leaving while the game runs: {}", e.getMessage()); throw e; }
        catch (Throwable t) { LOG.warn("Couldn't take it out while the game runs", t); throw new NeedsRestart("it can't leave a running game", t); }
    }

    private static void configs(Mod m) throws Exception {
        Set<String> names = new HashSet<>(m.box.getMetadata().getMixinConfigs(EnvType.CLIENT));
        for (Object c : LiveMods.<List<Object>>field(processor, "configs")) if (names.contains(((IMixinConfig) c).getName())) m.configs.add((IMixinConfig) c);
    }

    private static void stamp(Mod m, Path p) throws Exception {
        String id = m.box.getMetadata().getId();
        AWAY.put(id, m);
        AWAY_FILE.put(id, p.getFileName() + ":" + Files.size(p) + ":" + m.box.getMetadata().getVersion());
    }

    private static boolean inside(ModContainerImpl m, Set<Path> gone) throws Exception {
        for (ModContainer k = m; k != null; ) {
            if (k.getOrigin().getKind() == net.fabricmc.loader.api.metadata.ModOrigin.Kind.PATH) {
                for (Path p : k.getOrigin().getPaths()) if (Files.exists(p) && gone.contains(p.toRealPath())) return true;
                return false;
            }
            if (k.getOrigin().getKind() != net.fabricmc.loader.api.metadata.ModOrigin.Kind.NESTED) return false;
            k = FabricLoaderImpl.INSTANCE.getModContainer(k.getOrigin().getParentModId()).orElse(null);
        }
        return false;
    }

    private static void take(List<Mod> mods, Set<Path> jars) throws Exception {
        forget(mods);
        Map<String, byte[]> next = new HashMap<>();
        List<Fit.Companion> companions = new ArrayList<>();
        weave(mods, next, companions);
        LiveGame.between(() -> { LiveGame.leave(from(jars), ids(mods)); forgetInLibraries(jars); commit(next, companions); return null; });
    }

    /**
     * Libraries of other mods keep lists by class (a settings library its settings classes, for one) and refuse a class they
     * have already: a mod that comes back couldn't start. Its classes leave those lists with it.
     */
    private static void forgetInLibraries(Set<Path> jars) {
        try {
            jvm.redefineModule(Object.class.getModule(), Set.of(), Map.of("jdk.internal.misc", Set.of(LiveMods.class.getModule())), Map.of(), Set.of(), Map.of());
            Class<?> u = Class.forName("jdk.internal.misc.Unsafe");
            Object unsafe = u.getMethod("getUnsafe").invoke(null);
            Method sleeping = u.getMethod("shouldBeInitialized", Class.class);          // reading a list must not start its class
            Set<Path> libraries = new HashSet<>();
            for (ModContainer m : FabricLoaderImpl.INSTANCE.getAllMods()) {
                String id = m.getMetadata().getId();
                if (id.equals("minecraft") || id.equals("java") || id.equals("fabricloader") || id.equals("sunclient") || id.startsWith("fabric-")) continue;
                if (m instanceof ModContainerImpl box) for (Path p : box.getCodeSourcePaths()) try { libraries.add(p.toRealPath()); } catch (Exception gone) { /* its file is away */ }
            }
            libraries.removeAll(jars);
            ClassLoader game = FabricLauncherBase.getLauncher().getTargetClassLoader();
            Map<ProtectionDomain, Boolean> known = new IdentityHashMap<>();
            Predicate<Object> mine = o -> o instanceof Class<?> c && jars.contains(source(c.getProtectionDomain()));
            for (Class<?> c : jvm.getAllLoadedClasses()) {
                if (c.getClassLoader() != game || c.isArray() || c.isHidden() || !known.computeIfAbsent(c.getProtectionDomain(), d -> libraries.contains(source(d)))) continue;
                try {
                    if ((boolean) sleeping.invoke(unsafe, c)) continue;
                    for (Field f : c.getDeclaredFields()) {
                        if (!Modifier.isStatic(f.getModifiers()) || !Map.class.isAssignableFrom(f.getType()) && !Collection.class.isAssignableFrom(f.getType())) continue;
                        f.setAccessible(true);
                        Object list = f.get(null);
                        Collection<?> all = list instanceof Map<?, ?> m ? m.keySet() : (Collection<?>) list;
                        if (all != null && all.stream().anyMatch(mine) && all.removeIf(mine)) LOG.info("{}.{} let go of the mod's classes", c.getName(), f.getName());
                    }
                } catch (Throwable closed) { LOG.debug("Couldn't look into {}", c.getName(), closed); }
            }
        } catch (Throwable t) { LOG.warn("Couldn't look through the libraries", t); }
    }

    private static void forget(List<Mod> mods) throws Exception { synchronized (transformer) { synchronized (processor) { forgetLocked(mods); } } }

    private static void forgetLocked(List<Mod> mods) throws Exception {
        List<ModContainerImpl> all = field(FabricLoaderImpl.INSTANCE, "mods");
        Map<String, ModContainerImpl> byId = field(FabricLoaderImpl.INSTANCE, "modMap");
        Map<String, List<Object>> entries = field(LiveMods.<Object>field(FabricLoaderImpl.INSTANCE, "entrypointStorage"), "entryMap");
        List<Object> configs = field(processor, "configs"), pending = field(processor, "pendingConfigs");
        for (Mod m : mods) {
            all.remove(m.box);
            byId.values().removeIf(b -> b == m.box);
            for (List<Object> l : entries.values()) l.removeIf(e -> { try { return field(e, "mod") == m.box; } catch (Exception x) { return false; } });
            configs.removeAll(m.configs);
            pending.removeAll(m.configs);
            Mixins.getConfigs().removeIf(c -> m.configs.contains(c.getConfig()));
            for (IMixinConfig c : m.configs) FabricLiveMixins.detach(c);
        }
        entries.values().removeIf(List::isEmpty);
    }

    // ------------------------------------------------------------------ reflection

    static Method method(Class<?> c, String name, Class<?>... args) throws NoSuchMethodException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) try { Method m = k.getDeclaredMethod(name, args); m.setAccessible(true); return m; } catch (NoSuchMethodException up) { /* a parent may have it */ }
        throw new NoSuchMethodException(c.getName() + "." + name);
    }
    @SuppressWarnings("unchecked") static <T> T field(Object o, String name) throws ReflectiveOperationException { return (T) find(o.getClass(), name).get(o); }
    @SuppressWarnings("unchecked") static <T> T field(Object o, Class<?> c, String name) throws ReflectiveOperationException { return (T) find(c, name).get(o); }
    static void setField(Object o, String name, Object v) throws ReflectiveOperationException { find(o.getClass(), name).set(o, v); }
    static Field find(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) try { Field f = k.getDeclaredField(name); f.setAccessible(true); return f; } catch (NoSuchFieldException up) { /* a parent may have it */ }
        throw new NoSuchFieldException(c.getName() + "." + name);
    }
}
