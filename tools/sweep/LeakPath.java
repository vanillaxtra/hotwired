// Why is an unloaded plugin still in memory? Prints a shortest strong path from a GC root to its classloader.
// Usage: java LeakPath.java <heap.hprof> <PluginName>
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class LeakPath {
    static int id;
    static final Map<Long, String> strings = new HashMap<>();
    static final Map<Long, Long> classNameId = new HashMap<>();
    static final Map<Long, long[]> supers = new HashMap<>();          // class -> {super, loader}
    static final Map<Long, List<Object[]>> fields = new HashMap<>();  // class -> {nameId, type}
    static final Map<Long, List<long[]>> statics = new HashMap<>();   // class -> {nameId, value}
    static final Map<Long, Object> objects = new HashMap<>();         // object -> Inst or long[] (object array)
    static final List<Long> roots = new ArrayList<>();
    static final Map<Long, String> rootKind = new HashMap<>();
    record Inst(long type, byte[] data) {}
    record Edge(long from, String label) {}

    public static void main(String[] args) throws IOException {
        parse(args[0]);
        // Loaders of classes whose instances belong to the named plugin: PluginClassLoader -> description.name
        List<Long> targets = new ArrayList<>();
        for (var e : objects.entrySet()) {
            if (e.getValue() instanceof Inst i && name(i.type).endsWith("PluginClassLoader")) {
                // Spigot's loader, or Paper's for paper-plugin.yml jars.
                Long description = ref(i, name(i.type).startsWith("org/bukkit") ? "description" : "configuration");
                if (description != null && objects.get(description) instanceof Inst d && args[1].equals(string(ref(d, "name")))) {
                    targets.add(e.getKey());
                }
            }
        }
        System.out.println(targets.size() + " loader(s) named " + args[1]);
        Map<Long, Edge> parent = new HashMap<>();
        ArrayDeque<Long> queue = new ArrayDeque<>();
        for (long r : roots) if (parent.putIfAbsent(r, new Edge(0, rootKind.get(r))) == null) queue.add(r);
        while (!queue.isEmpty()) {
            long at = queue.poll();
            Object o = objects.get(at);
            if (o instanceof long[] array) {
                for (int n = 0; n < array.length; n++) visit(at, array[n], "[" + n + "]", parent, queue);
            } else if (o instanceof Inst i) {
                visit(at, i.type, "class", parent, queue);
                int offset = 0;
                for (long c = i.type; c != 0 && supers.containsKey(c); c = supers.get(c)[0]) {
                    // Weak, soft and phantom referents don't keep anything alive.
                    boolean reference = name(c).equals("java/lang/ref/Reference");
                    for (Object[] f : fields.get(c)) {
                        int type = (int) f[1];
                        String field = strings.get((long) f[0]);
                        if (type == 2 && !(reference && field.equals("referent"))) visit(at, read(i.data, offset), field, parent, queue);
                        offset += size(type);
                    }
                }
            } else if (supers.containsKey(at)) {
                visit(at, supers.get(at)[0], "superclass", parent, queue);
                visit(at, supers.get(at)[1], "classloader", parent, queue);
                for (long[] s : statics.get(at)) visit(at, s[1], "static " + strings.get(s[0]), parent, queue);
            }
        }
        for (long target : targets) {
            if (!parent.containsKey(target)) {
                System.out.println("  one loader is only weakly or softly reachable");
                continue;
            }
            List<String> path = new ArrayList<>();
            for (long at = target; at != 0; at = parent.get(at).from()) {
                Edge e = parent.get(at);
                path.add("  ." + e.label() + " -> " + describe(at));
            }
            Collections.reverse(path);
            System.out.println("PATH");
            path.stream().limit(40).forEach(System.out::println);
        }
    }

    static void visit(long from, long to, String label, Map<Long, Edge> parent, ArrayDeque<Long> queue) {
        if (to != 0 && parent.putIfAbsent(to, new Edge(from, label)) == null) queue.add(to);
    }

    static String describe(long o) {
        if (supers.containsKey(o)) return "class " + name(o);
        Object v = objects.get(o);
        if (v instanceof long[]) return "array";
        return v instanceof Inst i ? name(i.type) : "?";
    }

    static String name(long type) {
        Long n = classNameId.get(type);
        return n == null ? "?" : strings.get(n);
    }

    static Long ref(Inst i, String field) {
        int offset = 0;
        for (long c = i.type; c != 0 && supers.containsKey(c); c = supers.get(c)[0]) {
            for (Object[] f : fields.get(c)) {
                if (strings.get((long) f[0]).equals(field) && (int) f[1] == 2) return read(i.data, offset);
                offset += size((int) f[1]);
            }
        }
        return null;
    }

    static String string(Long o) {
        if (o == null || !(objects.get(o) instanceof Inst s)) return null;
        Long value = ref(s, "value");
        return value != null && objects.get(value) instanceof Inst bytes ? new String(bytes.data, StandardCharsets.ISO_8859_1) : null;
    }

    static long read(byte[] d, int at) {
        long v = 0;
        for (int n = 0; n < id; n++) v = v << 8 | (d[at + n] & 255);
        return v;
    }

    static int size(int type) {
        return switch (type) { case 2 -> id; case 4, 8 -> 1; case 5, 9 -> 2; case 6, 10 -> 4; case 7, 11 -> 8; default -> throw new IllegalStateException("type " + type); };
    }

    static long readId(DataInputStream in) throws IOException {
        return id == 8 ? in.readLong() : in.readInt() & 0xffffffffL;
    }

    static void parse(String file) throws IOException {
        try (var in = new DataInputStream(new BufferedInputStream(new FileInputStream(file), 1 << 20))) {
            while (in.read() != 0) { }
            id = in.readInt();
            in.readLong();
            for (int tag; (tag = in.read()) >= 0; ) {
                in.readInt();
                long length = in.readInt() & 0xffffffffL;
                if (tag == 1) {
                    long key = readId(in);
                    strings.put(key, new String(in.readNBytes((int) length - id), StandardCharsets.UTF_8));
                } else if (tag == 2) {
                    in.readInt();
                    long type = readId(in);
                    in.readInt();
                    classNameId.put(type, readId(in));
                } else if (tag == 0x0c || tag == 0x1c) {
                    heap(in, length);
                } else {
                    in.skipNBytes(length);
                }
            }
        }
    }

    static void heap(DataInputStream in, long length) throws IOException {
        long left = length;
        while (left > 0) {
            int tag = in.read();
            left--;
            switch (tag) {
                case 0xff, 0x05, 0x07 -> { root(readId(in), tag == 0x05 ? "system class" : "other root"); left -= id; }
                case 0x01 -> { root(readId(in), "JNI global"); readId(in); left -= 2L * id; }
                case 0x02 -> { root(readId(in), "JNI local"); in.skipNBytes(8); left -= id + 8; }
                case 0x03 -> { root(readId(in), "Java frame (a running thread)"); in.skipNBytes(8); left -= id + 8; }
                case 0x04, 0x06 -> { root(readId(in), "thread stack"); in.skipNBytes(4); left -= id + 4; }
                case 0x08 -> { root(readId(in), "thread"); in.skipNBytes(8); left -= id + 8; }
                case 0x20 -> left -= classDump(in);
                case 0x21 -> {
                    long o = readId(in);
                    in.readInt();
                    long type = readId(in);
                    int n = in.readInt();
                    objects.put(o, new Inst(type, in.readNBytes(n)));
                    left -= 2L * id + 8 + n;
                }
                case 0x22 -> {
                    long o = readId(in);
                    in.readInt();
                    int n = in.readInt();
                    readId(in);
                    long[] a = new long[n];
                    for (int k = 0; k < n; k++) a[k] = readId(in);
                    objects.put(o, a);
                    left -= id + 8 + (long) id + (long) n * id;
                }
                case 0x23 -> {
                    long o = readId(in);
                    in.readInt();
                    int n = in.readInt();
                    int type = in.read();
                    long bytes = (long) n * size(type);
                    if (type == 8) objects.put(o, new Inst(0, in.readNBytes((int) bytes)));
                    else in.skipNBytes(bytes);
                    left -= id + 9 + bytes;
                }
                default -> throw new IOException("unknown heap tag " + tag);
            }
        }
    }

    static void root(long o, String kind) {
        roots.add(o);
        rootKind.put(o, kind);
    }

    static long classDump(DataInputStream in) throws IOException {
        long used = 0;
        long type = readId(in);
        in.readInt();
        long sup = readId(in), loader = readId(in);
        for (int n = 0; n < 4; n++) readId(in);
        in.readInt();
        used += 7L * id + 8;
        int pool = in.readUnsignedShort();
        used += 2;
        for (int n = 0; n < pool; n++) {
            in.readUnsignedShort();
            int t = in.read();
            in.skipNBytes(size(t));
            used += 3 + size(t);
        }
        int count = in.readUnsignedShort();
        used += 2;
        List<long[]> s = new ArrayList<>();
        for (int n = 0; n < count; n++) {
            long name = readId(in);
            int t = in.read();
            if (t == 2) s.add(new long[]{name, readId(in)});
            else in.skipNBytes(size(t));
            used += id + 1 + size(t);
        }
        count = in.readUnsignedShort();
        used += 2;
        List<Object[]> f = new ArrayList<>();
        for (int n = 0; n < count; n++) {
            f.add(new Object[]{readId(in), in.read()});
            used += id + 1;
        }
        supers.put(type, new long[]{sup, loader});
        statics.put(type, s);
        fields.put(type, f);
        return used;
    }
}
