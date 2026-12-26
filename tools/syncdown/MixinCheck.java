import org.objectweb.asm.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * Checks a built Fabric mod's mixins against a Minecraft jar with Mojang names: target classes, injected methods,
 * shadows, accessors and the methods / fields named in @At targets. Mixin only finds these at run time.
 * java -cp asm.jar MixinCheck.java <classes dir> <named minecraft jar> [more jars...]
 */
public class MixinCheck {
    static Map<String, byte[]> mc = new HashMap<>();
    static int problems;

    public static void main(String[] a) throws Exception {
        for (int i = 1; i < a.length; i++) load(a[i]);
        Files.walk(Paths.get(a[0])).filter(p -> p.toString().endsWith(".class") && p.toString().contains("/mixin/")).sorted().forEach(p -> {
            try { check(Files.readAllBytes(p)); } catch (IOException e) { throw new UncheckedIOException(e); }
        });
        System.out.println(problems + " problem(s)");
    }

    static void load(String jar) throws IOException {
        try (ZipFile z = new ZipFile(jar)) {
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                ZipEntry en = e.nextElement();
                if (en.getName().endsWith(".class")) mc.put(en.getName().substring(0, en.getName().length() - 6), z.getInputStream(en).readAllBytes());
            }
        }
    }

    /** Methods and fields of a class and its supers: "name" and "name desc". */
    static Set<String> members(String cls) {
        Set<String> out = new HashSet<>();
        Deque<String> todo = new ArrayDeque<>(List.of(cls));
        while (!todo.isEmpty()) {
            byte[] b = mc.get(todo.pop());
            if (b == null) continue;
            new ClassReader(b).accept(new ClassVisitor(Opcodes.ASM9) {
                public void visit(int v, int acc, String n, String sig, String sup, String[] itf) {
                    if (sup != null) todo.add(sup);
                    if (itf != null) todo.addAll(Arrays.asList(itf));
                }
                public MethodVisitor visitMethod(int acc, String n, String d, String s, String[] e) { out.add(n); out.add(n + d); return null; }
                public FieldVisitor visitField(int acc, String n, String d, String s, Object v) { out.add(n); out.add(n + ":" + d); return null; }
            }, ClassReader.SKIP_CODE);
        }
        return out;
    }

    static void check(byte[] bytes) {
        ClassReader r = new ClassReader(bytes);
        String self = r.getClassName();
        List<String> targets = new ArrayList<>();
        List<String[]> wants = new ArrayList<>();   // {kind, name, where, optional}
        r.accept(new ClassVisitor(Opcodes.ASM9) {
            public AnnotationVisitor visitAnnotation(String desc, boolean vis) {
                if (!desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")) return null;
                return new AnnotationVisitor(Opcodes.ASM9) {
                    public AnnotationVisitor visitArray(String name) {
                        return new AnnotationVisitor(Opcodes.ASM9) {
                            public void visit(String n, Object v) {
                                if (v instanceof Type t) targets.add(t.getInternalName());
                                else if (v instanceof String s) targets.add(s.replace('.', '/'));
                            }
                        };
                    }
                };
            }
            public FieldVisitor visitField(int acc, String n, String d, String s, Object v) {
                return new FieldVisitor(Opcodes.ASM9) {
                    public AnnotationVisitor visitAnnotation(String ad, boolean vis) {
                        if (ad.endsWith("/Shadow;")) wants.add(new String[]{"field", n.replaceFirst("^shadow\\$", ""), n, "no"});
                        return null;
                    }
                };
            }
            public MethodVisitor visitMethod(int acc, String mn, String md, String s, String[] e) {
                return new MethodVisitor(Opcodes.ASM9) {
                    public AnnotationVisitor visitAnnotation(String ad, boolean vis) {
                        String kind = ad.substring(ad.lastIndexOf('/') + 1, ad.length() - 1);
                        if (kind.equals("Shadow") || kind.equals("Overwrite")) { wants.add(new String[]{"method", mn, mn, "no"}); return null; }
                        if (kind.equals("Accessor") || kind.equals("Invoker")) {
                            String[] w = {kind.equals("Accessor") ? "field" : "method", guess(mn), mn, "no"};
                            wants.add(w);
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                public void visit(String n, Object v) { if (n.equals("value") && !"".equals(v)) w[1] = (String) v; }
                            };
                        }
                        if (!ad.startsWith("Lorg/spongepowered/asm/mixin/injection/") && !ad.startsWith("Lcom/llamalad7/mixinextras/injector/")) return null;
                        List<String[]> mine = new ArrayList<>();
                        boolean[] optional = {false};
                        return new AnnotationVisitor(Opcodes.ASM9) {
                            public void visit(String n, Object v) { if (n.equals("require") && ((Integer) v) == 0) optional[0] = true; }
                            public AnnotationVisitor visitArray(String n) {
                                return new AnnotationVisitor(Opcodes.ASM9) {
                                    public void visit(String x, Object v) { if (n.equals("method")) mine.add(new String[]{kind.equals("Inject") ? "inject" : "method", (String) v, mn, "?", md}); }
                                    public AnnotationVisitor visitAnnotation(String x, String d2) { return at(mine, mn); }
                                };
                            }
                            public AnnotationVisitor visitAnnotation(String n, String d2) { return n.equals("at") ? at(mine, mn) : null; }
                            public void visitEnd() {
                                for (String[] w : mine) { w[3] = optional[0] ? "optional" : "no"; wants.add(w); }
                            }
                        };
                    }
                };
            }
        }, ClassReader.SKIP_CODE);
        for (String t : targets) {
            if (!mc.containsKey(t)) {
                if (t.startsWith("net/minecraft/") || t.startsWith("com/mojang/")) report(self, "target class missing: " + t, false);
                continue;
            }
            Set<String> have = members(t);
            for (String[] w : wants) {
                String name = w[1];
                if (w[0].equals("at")) {
                    // "Lowner;name(desc)" or "Lowner;name:desc"
                    int semi = name.indexOf(';');
                    if (!name.startsWith("L") || semi < 0) continue;
                    String owner = name.substring(1, semi), rest = name.substring(semi + 1);
                    String n = rest.replaceAll("[(:].*", "");
                    if (!(owner.startsWith("net/minecraft/") || owner.startsWith("com/mojang/"))) continue;
                    if (!mc.containsKey(owner)) { report(self, "@At owner missing: " + owner + " (" + w[2] + ")", w[3].equals("optional")); continue; }
                    Set<String> o = members(owner);
                    if (!o.contains(n)) report(self, "@At target missing: " + name + " (" + w[2] + ")", w[3].equals("optional"));
                    else if (rest.contains("(") && !o.contains(rest)) report(self, "@At descriptor differs: " + name + " (" + w[2] + ")", w[3].equals("optional"));
                    continue;
                }
                String bare = name.replaceAll("[(:].*", "");
                if (w[0].equals("inject") && !name.contains("(") && have.contains(bare)) {
                    // the handler's parameters before CallbackInfo must be the target's (all of them, or none)
                    Type[] h = Type.getArgumentTypes(w[4]);
                    int cut = 0;
                    while (cut < h.length && !h[cut].getDescriptor().contains("callback/CallbackInfo")) cut++;
                    String want = "(" + Arrays.stream(h, 0, cut).map(Type::getDescriptor).reduce("", String::concat) + ")";
                    boolean ok = false;
                    for (String m : have) if (m.startsWith(bare + "(") && (cut == 0 || fits(Type.getArgumentTypes(m.substring(bare.length())), h, cut))) ok = true;
                    if (!ok) report(self, "handler parameters don't fit " + t + "." + bare + " (" + w[2] + ")", w[3].equals("optional"));
                    continue;
                }
                if (bare.equals("<init>") || bare.equals("<clinit>") || bare.contains("*")) continue;
                if (!have.contains(bare)) report(self, w[0] + " missing in " + t + ": " + name + " (" + w[2] + ")", w[3].equals("optional"));
                else if (name.contains("(") && !have.contains(name)) report(self, "descriptor differs in " + t + ": " + name + " (" + w[2] + ")", w[3].equals("optional"));
            }
        }
    }

    /** Same parameters; an object parameter may stand for another object (generics, @Coerce). */
    static boolean fits(Type[] target, Type[] handler, int n) {
        if (target.length != n) return false;
        for (int i = 0; i < n; i++) {
            if (target[i].equals(handler[i])) continue;
            boolean obj = target[i].getSort() == Type.OBJECT && handler[i].getSort() == Type.OBJECT;
            if (!obj || !related(target[i].getInternalName(), handler[i].getInternalName())) return false;
        }
        return true;
    }

    /** One class extends / implements the other (erased generics, @Coerce). */
    static boolean related(String a, String b) { return supers(a).contains(b) || supers(b).contains(a) || a.equals("java/lang/Object") || b.equals("java/lang/Object"); }

    static Set<String> supers(String cls) {
        Set<String> out = new HashSet<>();
        Deque<String> todo = new ArrayDeque<>(List.of(cls));
        while (!todo.isEmpty()) {
            String c = todo.pop();
            if (!out.add(c)) continue;
            byte[] b = mc.get(c);
            if (b == null) continue;
            ClassReader r = new ClassReader(b);
            if (r.getSuperName() != null) todo.add(r.getSuperName());
            todo.addAll(Arrays.asList(r.getInterfaces()));
        }
        return out;
    }

    static AnnotationVisitor at(List<String[]> into, String mn) {
        return new AnnotationVisitor(Opcodes.ASM9) {
            public void visit(String n, Object v) { if (n.equals("target")) into.add(new String[]{"at", (String) v, mn, "?"}); }
        };
    }

    static String guess(String mn) {
        String n = mn.replaceFirst("^(get|set|is|call|invoke)", "");
        return n.isEmpty() ? mn : Character.toLowerCase(n.charAt(0)) + n.substring(1);
    }

    static void report(String self, String what, boolean optional) {
        problems++;
        System.out.println((optional ? "[require=0] " : "[CRASH]     ") + self.substring(self.lastIndexOf('/') + 1) + ": " + what);
    }
}
