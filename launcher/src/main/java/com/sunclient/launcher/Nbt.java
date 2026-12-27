package com.sunclient.launcher;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/**
 * Minecraft's NBT format, enough to read level.dat and to read and write servers.dat. Compounds are LinkedHashMaps,
 * lists are {@link Tags}, numbers and strings their Java types, arrays byte[] / int[] / long[].
 */
final class Nbt {
    private Nbt() {}

    /** A list tag: remembers its element type so an empty list writes back the same. */
    static final class Tags extends ArrayList<Object> {
        byte type;
        Tags(byte type) { this.type = type; }
    }

    /** The root compound of a file, gzipped or not. */
    static Map<String, Object> read(File f) throws IOException {
        InputStream in = new BufferedInputStream(new FileInputStream(f));
        try {
            in.mark(2);
            int a = in.read(), b = in.read();
            in.reset();
            if (a == 0x1f && b == 0x8b) in = new BufferedInputStream(new GZIPInputStream(in));
            DataInputStream d = new DataInputStream(in);
            byte type = d.readByte();
            if (type != 10) throw new IOException("not an NBT compound");
            d.readUTF();
            @SuppressWarnings("unchecked") Map<String, Object> root = (Map<String, Object>) payload(d, type, 0);
            return root;
        } finally { in.close(); }
    }

    /** Writes an uncompressed file (servers.dat is never gzipped), through a temporary file. */
    static void write(File f, Map<String, Object> root) throws IOException {
        File tmp = new File(f.getPath() + ".tmp");
        DataOutputStream d = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)));
        try {
            d.writeByte(10);
            d.writeUTF("");
            write(d, root);
        } finally { d.close(); }
        if (f.exists() && !f.delete()) { tmp.delete(); throw new IOException("can't replace " + f); }
        if (!tmp.renameTo(f)) throw new IOException("can't write " + f);
    }

    private static Object payload(DataInputStream d, byte type, int depth) throws IOException {
        if (depth > 512) throw new IOException("NBT nested too deep");
        switch (type) {
            case 1: return d.readByte();
            case 2: return d.readShort();
            case 3: return d.readInt();
            case 4: return d.readLong();
            case 5: return d.readFloat();
            case 6: return d.readDouble();
            case 7: { byte[] b = new byte[len(d)]; d.readFully(b); return b; }
            case 8: return d.readUTF();
            case 9: {
                Tags l = new Tags(d.readByte());
                int n = len(d);
                for (int i = 0; i < n; i++) l.add(payload(d, l.type, depth + 1));
                return l;
            }
            case 10: {
                Map<String, Object> m = new LinkedHashMap<String, Object>();
                for (byte t; (t = d.readByte()) != 0; ) {
                    String name = d.readUTF();
                    m.put(name, payload(d, t, depth + 1));
                }
                return m;
            }
            case 11: { int[] a = new int[len(d)]; for (int i = 0; i < a.length; i++) a[i] = d.readInt(); return a; }
            case 12: { long[] a = new long[len(d)]; for (int i = 0; i < a.length; i++) a[i] = d.readLong(); return a; }
            default: throw new IOException("unknown NBT tag " + type);
        }
    }

    private static int len(DataInputStream d) throws IOException {
        int n = d.readInt();
        if (n < 0 || n > 64 << 20) throw new IOException("bad NBT length");
        return n;
    }

    static byte typeOf(Object v) {
        if (v instanceof Byte) return 1;
        if (v instanceof Short) return 2;
        if (v instanceof Integer) return 3;
        if (v instanceof Long) return 4;
        if (v instanceof Float) return 5;
        if (v instanceof Double) return 6;
        if (v instanceof byte[]) return 7;
        if (v instanceof String) return 8;
        if (v instanceof Tags) return 9;
        if (v instanceof Map) return 10;
        if (v instanceof int[]) return 11;
        if (v instanceof long[]) return 12;
        throw new IllegalArgumentException("not an NBT value: " + v);
    }

    @SuppressWarnings("unchecked")
    private static void write(DataOutputStream d, Object v) throws IOException {
        switch (typeOf(v)) {
            case 1: d.writeByte((Byte) v); break;
            case 2: d.writeShort((Short) v); break;
            case 3: d.writeInt((Integer) v); break;
            case 4: d.writeLong((Long) v); break;
            case 5: d.writeFloat((Float) v); break;
            case 6: d.writeDouble((Double) v); break;
            case 7: { byte[] b = (byte[]) v; d.writeInt(b.length); d.write(b); break; }
            case 8: d.writeUTF((String) v); break;
            case 9: {
                Tags l = (Tags) v;
                d.writeByte(l.isEmpty() ? l.type : typeOf(l.get(0)));
                d.writeInt(l.size());
                for (Object o : l) write(d, o);
                break;
            }
            case 10:
                for (Map.Entry<String, Object> e : ((Map<String, Object>) v).entrySet()) {
                    d.writeByte(typeOf(e.getValue()));
                    d.writeUTF(e.getKey());
                    write(d, e.getValue());
                }
                d.writeByte(0);
                break;
            case 11: { int[] a = (int[]) v; d.writeInt(a.length); for (int x : a) d.writeInt(x); break; }
            case 12: { long[] a = (long[]) v; d.writeInt(a.length); for (long x : a) d.writeLong(x); break; }
        }
    }

    /** A child compound, or null. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> compound(Map<String, Object> m, String key) {
        Object o = m == null ? null : m.get(key);
        return o instanceof Map ? (Map<String, Object>) o : null;
    }
}
