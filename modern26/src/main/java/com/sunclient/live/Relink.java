package com.sunclient.live;

import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static org.objectweb.asm.Opcodes.*;

/** Rewrites a live mod's bytecode so that it reaches what running classes couldn't be given openly (see {@link Side}). */
final class Relink {
    private Relink() {}

    /** Interfaces (internal names) that at least one running class got only on paper. */
    static final Set<String> FACES = ConcurrentHashMap.newKeySet();
    /** "owner.name desc" of members that stay private: woven ones, and those an access widener asked for. */
    static final Set<String> HIDDEN = ConcurrentHashMap.newKeySet();
    /** The same for fields that stay final: only writing them needs help. */
    static final Set<String> FINAL = ConcurrentHashMap.newKeySet();

    private static final String SIDE = "com/sunclient/live/Side", HEAD = "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/Class;";
    private static final Handle FACE = boot("face", ""), IS_A = boot("isA", ""), MEMBER = boot("member", "Ljava/lang/String;Ljava/lang/String;");
    private static Handle boot(String name, String more) { return new Handle(H_INVOKESTATIC, SIDE, name, HEAD + more + ")Ljava/lang/invoke/CallSite;", false); }

    static String key(String owner, String name, String desc) { return owner + "." + name + " " + desc; }

    /** Returns true when something changed. */
    static boolean apply(ClassNode c) throws NeedsRestart {
        boolean changed = false;
        List<MethodNode> refs = new ArrayList<>();
        for (MethodNode m : c.methods) changed |= apply(c, m, refs);
        for (int i = 0; i < refs.size(); i++) apply(c, refs.get(i), refs);
        c.methods.addAll(refs);
        return changed;
    }

    private static boolean apply(ClassNode c, MethodNode m, List<MethodNode> refs) throws NeedsRestart {
        boolean changed = false;
        Deque<TypeInsnNode> made = new ArrayDeque<>();
        for (AbstractInsnNode i = m.instructions.getFirst(), next; i != null; i = next) {
            next = i.getNext();
            if (i instanceof TypeInsnNode t) {
                if (t.getOpcode() == NEW) made.push(t);
                else if (FACES.contains(t.desc)) {
                    if (t.getOpcode() == CHECKCAST) { m.instructions.remove(t); changed = true; }
                    else if (t.getOpcode() == INSTANCEOF) {
                        m.instructions.set(t, new InvokeDynamicInsnNode("is", "(Ljava/lang/Object;)Z", IS_A, Type.getObjectType(t.desc)));
                        changed = true;
                    }
                }
            } else if (i instanceof MethodInsnNode k) {
                TypeInsnNode mine = null;
                if (k.name.equals("<init>")) {
                    if (made.isEmpty() || !made.peek().desc.equals(k.owner)) {
                        if (!k.owner.equals(c.name) && HIDDEN.contains(key(k.owner, k.name, k.desc))) throw new NeedsRestart("it extends a class that is closed while the game runs");
                        continue;
                    }
                    mine = made.pop();
                }
                AbstractInsnNode link = link(c, k.getOpcode(), k.owner, k.name, k.desc);
                if (link == null) continue;
                if (mine != null) {
                    AbstractInsnNode dup = mine.getNext();
                    while (dup != null && dup.getOpcode() < 0) dup = dup.getNext();
                    if (dup == null || dup.getOpcode() != DUP) throw new NeedsRestart("it creates a closed class in an unusual way");
                    m.instructions.remove(dup);
                    m.instructions.remove(mine);
                }
                m.instructions.set(k, link);
                changed = true;
            } else if (i instanceof FieldInsnNode f) {
                AbstractInsnNode link = link(c, f.getOpcode(), f.owner, f.name, f.desc);
                if (link != null) { m.instructions.set(f, link); changed = true; }
            } else if (i instanceof InvokeDynamicInsnNode d) {
                for (int a = 0; a < d.bsmArgs.length; a++)
                    if (d.bsmArgs[a] instanceof Handle h && touches(c, h)) { d.bsmArgs[a] = wrap(c, h, refs); changed = true; }
            }
        }
        return changed;
    }

    private static boolean touches(ClassNode c, Handle h) {
        return FACES.contains(h.getOwner()) && h.getTag() == H_INVOKEINTERFACE
                || !h.getOwner().equals(c.name) && HIDDEN.contains(key(h.getOwner(), h.getName(), h.getDesc()));
    }

    /** A method reference to such a member becomes a reference to a small method of the class itself. */
    private static Handle wrap(ClassNode c, Handle h, List<MethodNode> refs) {
        boolean stat = h.getTag() == H_INVOKESTATIC, make = h.getTag() == H_NEWINVOKESPECIAL, face = (c.access & ACC_INTERFACE) != 0;
        Type self = Type.getObjectType(h.getOwner());
        List<Type> args = new ArrayList<>(List.of(Type.getArgumentTypes(h.getDesc())));
        if (!stat && !make) args.add(0, self);
        Type ret = make ? self : Type.getReturnType(h.getDesc());
        MethodNode r = new MethodNode(ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC, "sun$ref$" + refs.size(), Type.getMethodDescriptor(ret, args.toArray(new Type[0])), null, null);
        if (make) { r.visitTypeInsn(NEW, h.getOwner()); r.visitInsn(DUP); }
        int at = 0;
        for (Type t : args) { r.visitVarInsn(t.getOpcode(ILOAD), at); at += t.getSize(); }
        int op = stat ? INVOKESTATIC : make ? INVOKESPECIAL : h.getTag() == H_INVOKEINTERFACE ? INVOKEINTERFACE : INVOKEVIRTUAL;
        r.visitMethodInsn(op, h.getOwner(), h.getName(), h.getDesc(), h.isInterface());
        r.visitInsn(ret.getOpcode(IRETURN));
        r.visitMaxs(at + 3, at);
        refs.add(r);
        return new Handle(H_INVOKESTATIC, c.name, r.name, r.desc, face);
    }

    private static AbstractInsnNode link(ClassNode c, int op, String owner, String name, String desc) {
        Type self = Type.getObjectType(owner);
        if (op == INVOKEINTERFACE && FACES.contains(owner))
            return new InvokeDynamicInsnNode(name, "(Ljava/lang/Object;" + desc.substring(1), FACE, self);
        boolean write = op == PUTFIELD || op == PUTSTATIC;
        boolean hidden = !owner.equals(c.name) && HIDDEN.contains(key(owner, name, desc)) || write && FINAL.contains(key(owner, name, desc)) && !name.startsWith("<");
        if (!hidden) return null;
        String me = "L" + owner + ";";
        return switch (op) {
            case INVOKEVIRTUAL, INVOKEINTERFACE -> member("v", "(" + me + desc.substring(1), self, name);
            case INVOKESTATIC -> member("s", desc, self, name);
            case INVOKESPECIAL -> name.equals("<init>") ? member("n", desc.substring(0, desc.length() - 1) + me, self, name) : null;
            case GETFIELD -> member("g", "(" + me + ")" + desc, self, name);
            case PUTFIELD -> member("p", "(" + me + desc + ")V", self, name);
            case GETSTATIC -> member("G", "()" + desc, self, name);
            case PUTSTATIC -> member("P", "(" + desc + ")V", self, name);
            default -> null;
        };
    }

    private static InvokeDynamicInsnNode member(String kind, String type, Type owner, String name) {
        return new InvokeDynamicInsnNode("member", type, MEMBER, owner, kind, name);
    }
}
