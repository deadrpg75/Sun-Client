package com.sunclient.live;

import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;

import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import static org.objectweb.asm.Opcodes.*;

/**
 * Fits a freshly woven class to the shape of the one that is running. Java lets a running class change its code and gain or
 * lose private final / private static methods, nothing else: fields, interfaces and modifiers stay as they are.
 */
final class Fit {
    private Fit() {}

    /** A companion class for new fields, defined next to the class it belongs to. */
    record Companion(String name, byte[] bytes) {}
    record Result(byte[] bytes, Companion companion, Set<String> faces, boolean changed) {}

    /** Where a class's added fields went: "owner.field desc" → companion class. */
    private static final Map<String, String> MOVED = new HashMap<>();
    private static int made;
    /** handler$abc012$mod$name: the digits count up every time Mixin runs. */
    private static final Pattern COUNTER = Pattern.compile("^([A-Za-z]+\\$[a-z]{3})[0-9a-f]{3,}(\\$)");
    private static final int VISIBLE = ACC_PUBLIC | ACC_PROTECTED | ACC_PRIVATE;

    static ClassNode read(byte[] b) { ClassNode n = new ClassNode(); new ClassReader(b).accept(n, 0); return n; }

    interface Parents { boolean declares(String name, String desc); }

    static Result fit(byte[] running, byte[] woven, Predicate<String> live, Parents parents) throws NeedsRestart {
        ClassNode old = read(running), now = read(woven);
        String me = now.name, nice = me.substring(me.lastIndexOf('/') + 1);
        boolean face = (old.access & ACC_INTERFACE) != 0;
        if (!Objects.equals(old.superName, now.superName)) throw new NeedsRestart("it changes what " + nice + " extends");
        sameNames(old, now);

        Map<String, MethodNode> had = methods(old), has = methods(now);
        Map<String, FieldNode> hadF = new HashMap<>();
        for (FieldNode f : old.fields) hadF.put(f.name + " " + f.desc, f);

        // interfaces
        Set<String> faces = new LinkedHashSet<>(now.interfaces);
        faces.removeAll(old.interfaces);
        for (String f : faces) if (!live.test(f)) throw new NeedsRestart("it turns " + nice + " into something new");
        // a running record that gains an interface breaks field reads in the classes around it
        if (!faces.isEmpty() && "java/lang/Record".equals(old.superName)) throw new NeedsRestart("it changes a part of the game that can't change while it runs");
        now.interfaces = old.interfaces;
        now.access = old.access;
        now.nestHostClass = old.nestHostClass; now.nestMembers = old.nestMembers;
        now.permittedSubclasses = old.permittedSubclasses; now.recordComponents = old.recordComponents;

        // fields
        List<FieldNode> fresh = new ArrayList<>();
        for (FieldNode f : now.fields) {
            FieldNode o = hadF.get(f.name + " " + f.desc);
            if (o == null) { if (!MOVED.containsKey(Relink.key(me, f.name, f.desc))) fresh.add(f); }
            else if ((o.access & ACC_FINAL) != 0 && (f.access & ACC_FINAL) == 0) {
                if ((o.access & ACC_STATIC) != 0) throw new NeedsRestart("it changes a constant of " + nice);
                Relink.FINAL.add(Relink.key(me, f.name, f.desc));
            }
        }
        now.fields = old.fields;

        // methods
        List<MethodNode> out = new ArrayList<>();
        for (MethodNode m : now.methods) {
            MethodNode o = had.get(m.name + m.desc);
            if (o != null) { m.access = o.access; out.add(m); continue; }
            if (m.name.equals("<clinit>")) continue;                                  // its new fields are set up by the companion
            if (m.name.equals("<init>")) throw new NeedsRestart("it adds a constructor to " + nice);
            boolean stat = (m.access & ACC_STATIC) != 0;
            if (!stat && face) throw new NeedsRestart("it adds to the interface " + nice);
            if ((m.access & ACC_PRIVATE) == 0) {
                if (!stat && parents.declares(m.name, m.desc)) throw new NeedsRestart("it overrides " + nice + "." + m.name);
                Relink.HIDDEN.add(Relink.key(me, m.name, m.desc));
            }
            m.access = m.access & ~VISIBLE | ACC_PRIVATE | (stat ? 0 : ACC_FINAL);
            out.add(m);
        }
        for (MethodNode o : old.methods) {
            if (has.containsKey(o.name + o.desc)) continue;
            boolean droppable = (o.access & ACC_PRIVATE) != 0 && (o.access & (ACC_STATIC | ACC_FINAL)) != 0;
            if (droppable && !o.name.startsWith("<")) nothing(o);          // stays, empty: the mod's own links lead here and work again when it comes back
            if ((o.access & (VISIBLE & ~ACC_PRIVATE)) != 0 && (o.access & (ACC_STATIC | ACC_ABSTRACT)) == 0 && !face && parents.declares(o.name, o.desc)) toParent(o, old.superName);
            out.add(o);                                                               // nobody calls it any more, but it can't go
        }
        now.methods = out;

        Companion companion = fresh.isEmpty() ? null : companion(old, now, fresh, has.get("<clinit>"), nice);
        for (MethodNode m : now.methods) redirect(me, m);
        for (MethodNode m : List.copyOf(now.methods)) if (m.name.equals("<clinit>")) { now.methods.remove(m); now.methods.add(had.get("<clinit>()V")); }
        Relink.apply(now);
        byte[] bytes = write(now);
        return new Result(bytes, companion, faces, true);
    }

    static byte[] write(ClassNode n) {
        ClassWriter w = new org.spongepowered.asm.transformers.MixinClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        n.accept(w);
        return w.toByteArray();
    }

    private static Map<String, MethodNode> methods(ClassNode c) {
        Map<String, MethodNode> m = new LinkedHashMap<>();
        for (MethodNode x : c.methods) m.put(x.name + x.desc, x);
        return m;
    }

    private static String plain(MethodNode m) { return COUNTER.matcher(m.name).replaceFirst("$1$2") + m.desc; }

    /** The same handler woven again gets its old name back. */
    private static void sameNames(ClassNode old, ClassNode now) {
        Set<String> had = methods(old).keySet(), has = methods(now).keySet();
        Map<String, Deque<String>> free = new HashMap<>();
        for (MethodNode m : old.methods) if (!has.contains(m.name + m.desc)) free.computeIfAbsent(plain(m), k -> new ArrayDeque<>()).add(m.name);
        Map<String, String> names = new HashMap<>();
        for (MethodNode m : now.methods) {
            if (had.contains(m.name + m.desc)) continue;
            Deque<String> q = free.get(plain(m));
            if (q != null && !q.isEmpty()) names.put(m.name + m.desc, q.poll());
        }
        if (names.isEmpty()) return;
        for (MethodNode m : now.methods) {
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof MethodInsnNode k && k.owner.equals(now.name)) k.name = names.getOrDefault(k.name + k.desc, k.name);
                else if (i instanceof InvokeDynamicInsnNode d) for (int a = 0; a < d.bsmArgs.length; a++)
                    if (d.bsmArgs[a] instanceof Handle h && h.getOwner().equals(now.name) && names.containsKey(h.getName() + h.getDesc()))
                        d.bsmArgs[a] = new Handle(h.getTag(), h.getOwner(), names.get(h.getName() + h.getDesc()), h.getDesc(), h.isInterface());
            }
        }
        for (MethodNode m : now.methods) m.name = names.getOrDefault(m.name + m.desc, m.name);
    }

    private static void nothing(MethodNode m) {
        m.instructions.clear(); m.tryCatchBlocks.clear(); if (m.localVariables != null) m.localVariables.clear();
        m.visibleLocalVariableAnnotations = null; m.invisibleLocalVariableAnnotations = null;
        Type t = Type.getReturnType(m.desc);
        switch (t.getSort()) {
            case Type.VOID -> { }
            case Type.LONG -> m.visitInsn(LCONST_0);
            case Type.DOUBLE -> m.visitInsn(DCONST_0);
            case Type.FLOAT -> m.visitInsn(FCONST_0);
            case Type.OBJECT, Type.ARRAY -> m.visitInsn(ACONST_NULL);
            default -> m.visitInsn(ICONST_0);
        }
        m.visitInsn(t.getOpcode(IRETURN));
    }

    /** An override that a removed mod left behind does what its parent does. */
    private static void toParent(MethodNode m, String parent) {
        m.instructions.clear(); m.tryCatchBlocks.clear(); if (m.localVariables != null) m.localVariables.clear();
        m.visibleLocalVariableAnnotations = null; m.invisibleLocalVariableAnnotations = null;
        int at = 0;
        m.visitVarInsn(ALOAD, at++);
        for (Type t : Type.getArgumentTypes(m.desc)) { m.visitVarInsn(t.getOpcode(ILOAD), at); at += t.getSize(); }
        m.visitMethodInsn(INVOKESPECIAL, parent, m.name, m.desc, false);
        m.visitInsn(Type.getReturnType(m.desc).getOpcode(IRETURN));
    }

    // ------------------------------------------------------------------ new fields

    private static void redirect(String me, MethodNode m) {
        for (AbstractInsnNode i = m.instructions.getFirst(), next; i != null; i = next) {
            next = i.getNext();
            if (!(i instanceof FieldInsnNode f) || !f.owner.equals(me)) continue;
            String to = MOVED.get(Relink.key(me, f.name, f.desc));
            if (to == null) continue;
            String self = "Ljava/lang/Object;";
            m.instructions.set(f, switch (f.getOpcode()) {
                case GETFIELD -> new MethodInsnNode(INVOKESTATIC, to, "get$" + f.name, "(" + self + ")" + f.desc, false);
                case PUTFIELD -> new MethodInsnNode(INVOKESTATIC, to, "set$" + f.name, "(" + self + f.desc + ")V", false);
                default -> new FieldInsnNode(f.getOpcode(), to, f.name, f.desc);
            });
        }
    }

    private static Companion companion(ClassNode old, ClassNode now, List<FieldNode> fresh, MethodNode clinit, String nice) throws NeedsRestart {
        String me = now.name, name = me + "$$Sun" + ++made, store = "Lcom/sunclient/live/Side$Store;";
        Set<String> objects = new HashSet<>(), statics = new HashSet<>();
        ClassNode c = new ClassNode();
        c.version = V21; c.access = ACC_PUBLIC | ACC_FINAL | ACC_SUPER; c.name = name; c.superName = "java/lang/Object";
        c.fields.add(new FieldNode(ACC_STATIC | ACC_FINAL, "store", store, null, null));
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(ALOAD, 0); init.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false); init.visitInsn(RETURN); init.visitMaxs(1, 1);
        c.methods.add(init);
        for (FieldNode f : fresh) {
            boolean stat = (f.access & ACC_STATIC) != 0;
            (stat ? statics : objects).add(f.name + " " + f.desc);
            Type t = Type.getType(f.desc);
            c.fields.add(new FieldNode(ACC_PUBLIC | (stat ? ACC_STATIC : 0), f.name, f.desc, null, stat ? f.value : null));
            if (stat) continue;
            for (boolean get : new boolean[]{true, false}) {
                MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, (get ? "get$" : "set$") + f.name, get ? "(Ljava/lang/Object;)" + f.desc : "(Ljava/lang/Object;" + f.desc + ")V", null, null);
                m.visitFieldInsn(GETSTATIC, name, "store", store);
                m.visitVarInsn(ALOAD, 0);
                m.visitMethodInsn(INVOKEVIRTUAL, "com/sunclient/live/Side$Store", "of", "(Ljava/lang/Object;)Ljava/lang/Object;", false);
                m.visitTypeInsn(CHECKCAST, name);
                if (get) { m.visitFieldInsn(GETFIELD, name, f.name, f.desc); m.visitInsn(t.getOpcode(IRETURN)); }
                else { m.visitVarInsn(t.getOpcode(ILOAD), 1); m.visitFieldInsn(PUTFIELD, name, f.name, f.desc); m.visitInsn(RETURN); }
                c.methods.add(m);
            }
        }
        String start = "", first = "";
        for (MethodNode m : now.methods) {
            if (!m.name.equals("<init>")) continue;
            MethodNode s = slice(now, m, objects, false, "sun$init$" + made, nice);
            if (s != null) { start = s.name; now.methods.add(s); break; }
        }
        if (clinit != null) {
            MethodNode s = slice(now, clinit, statics, true, "sun$first$" + made, nice);
            if (s != null) { first = s.name; now.methods.add(s); }
        }
        MethodNode k = new MethodNode(ACC_STATIC, "<clinit>", "()V", null, null);
        k.visitLdcInsn(Type.getObjectType(name)); k.visitLdcInsn(me.replace('/', '.')); k.visitLdcInsn(start); k.visitLdcInsn(first);
        k.visitMethodInsn(INVOKESTATIC, "com/sunclient/live/Side", "store", "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)" + store, false);
        k.visitFieldInsn(PUTSTATIC, name, "store", store);
        k.visitLdcInsn(Type.getObjectType(name));
        k.visitMethodInsn(INVOKESTATIC, "com/sunclient/live/Side", "statics", "(Ljava/lang/Class;)V", false);
        k.visitInsn(RETURN);
        c.methods.add(k);
        for (FieldNode f : fresh) MOVED.put(Relink.key(me, f.name, f.desc), name);
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(w);
        return new Companion(name.replace('/', '.'), w.toByteArray());
    }

    static void forget(String companion) { MOVED.values().removeIf(v -> v.equals(companion.replace('.', '/'))); }

    /** The statements of a (static) initialiser that set the given fields, as a method of their own; null when there are none. */
    private static MethodNode slice(ClassNode c, MethodNode from, Set<String> fields, boolean stat, String name, String nice) throws NeedsRestart {
        if (fields.isEmpty()) return null;
        Frame<BasicValue>[] frames;
        try { from.maxStack = Math.max(from.maxStack, 64); frames = new Analyzer<>(new BasicInterpreter()).analyze(c.name, from); }
        catch (AnalyzerException e) { throw new NeedsRestart("its new fields in " + nice + " are too complex"); }
        AbstractInsnNode[] all = from.instructions.toArray();
        MethodNode out = new MethodNode(ACC_PRIVATE | (stat ? ACC_STATIC : ACC_FINAL), name, "()V", null, null);
        int begin = 0;
        boolean any = false;
        Map<LabelNode, LabelNode> labels = new HashMap<>();
        for (AbstractInsnNode i : all) if (i instanceof LabelNode l) labels.put(l, new LabelNode());
        for (int i = 0; i < all.length; i++) {
            if (frames[i] != null && frames[i].getStackSize() == 0 && all[i].getOpcode() >= 0) begin = i;
            if (!(all[i] instanceof FieldInsnNode f) || !f.owner.equals(c.name) || f.getOpcode() != (stat ? PUTSTATIC : PUTFIELD) || !fields.contains(f.name + " " + f.desc)) continue;
            int next = i + 1;
            while (next < all.length && all[next].getOpcode() < 0) next++;
            if (next < all.length && frames[next] != null && frames[next].getStackSize() != 0) throw new NeedsRestart("its new fields in " + nice + " are too complex");
            for (int k = begin; k <= i; k++) {
                if (all[k] instanceof VarInsnNode v && !(v.var == 0 && !stat && v.getOpcode() == ALOAD)) throw new NeedsRestart("its new fields in " + nice + " are too complex");
                if (all[k] instanceof FrameNode) continue;
                out.instructions.add(all[k].clone(labels));
            }
            any = true;
        }
        if (!any) return null;
        out.instructions.add(new InsnNode(RETURN));
        out.maxLocals = 1; out.maxStack = 16;
        return out;
    }
}
