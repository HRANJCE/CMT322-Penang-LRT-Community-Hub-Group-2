import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Reuse exact raw JAR bytes, including unchanged nested dependency JARs. */
class JarDelta {
    static final int BLOCK = 4 * 1024 * 1024;
    record Chunk(long offset, int size) {}

    static int u16(byte[] b, int i) {
        return (b[i] & 255) | ((b[i+1] & 255) << 8);
    }
    static long u32(byte[] b, int i) {
        return Integer.toUnsignedLong(u16(b, i) | (u16(b, i+2) << 16));
    }

    // Locate boundaries between local ZIP headers and their compressed payloads.
    // An unfamiliar format falls back to ordinary fixed-size blocks.
    static SortedSet<Integer> boundaries(byte[] b) {
        TreeSet<Integer> points = new TreeSet<>(List.of(0, b.length));
        try {
            int e = b.length - 22;
            for (; e >= Math.max(0, b.length - 65557); e--) {
                if (u32(b, e) == 0x06054b50L && e + 22 + u16(b, e + 20) == b.length) break;
            }
            if (e < Math.max(0, b.length - 65557) || u16(b,e+4)!=0 || u16(b,e+6)!=0)
                throw new IllegalArgumentException();
            int count = u16(b,e+10);
            int central = Math.toIntExact(u32(b,e+16));
            int length = Math.toIntExact(u32(b,e+12));
            if (count == 65535 || central < 0 || length < 0 || (long)central+length != e)
                throw new IllegalArgumentException();
            int p = central;
            points.add(central);
            for (int i=0; i<count; i++) {
                if (p < 0 || (long)p+46 > e || u32(b,p)!=0x02014b50L)
                    throw new IllegalArgumentException();
                int offset = Math.toIntExact(u32(b,p+42));
                if (offset < 0 || (long)offset+30 > central || u32(b,offset)!=0x04034b50L)
                    throw new IllegalArgumentException();
                int data = offset + 30 + u16(b,offset+26) + u16(b,offset+28);
                if (data < offset || data > central) throw new IllegalArgumentException();
                points.add(offset);
                points.add(data);
                p += 46 + u16(b,p+28) + u16(b,p+30) + u16(b,p+32);
            }
            if (p != e) throw new IllegalArgumentException();
            return points;
        } catch (RuntimeException ex) {
            return new TreeSet<>(List.of(0, b.length));
        }
    }

    public static void main(String[] args) throws Exception {
        byte[] jar = Files.readAllBytes(Path.of(args[0]));
        Map<String, Chunk> known = new HashMap<>();
        for (String line : Files.readAllLines(Path.of(args[1]))) {
            if (line.isBlank()) continue;
            String[] c = line.split("\t");
            known.put(c[0], new Chunk(Long.parseLong(c[1]), Integer.parseInt(c[2])));
        }
        Path dest = Path.of(args[2]);
        Path chunks = Files.createDirectories(dest.resolve("chunks"));
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        List<Integer> points = new ArrayList<>(boundaries(jar));
        long reused = 0, sent = 0;
        try (BufferedWriter plan = Files.newBufferedWriter(dest.resolve("jar.plan.tsv"))) {
            for (int i=1; i<points.size(); i++) {
                for (int pos=points.get(i-1); pos<points.get(i);) {
                    int len = Math.min(BLOCK, points.get(i)-pos);
                    md.update(jar,pos,len);
                    String h = HexFormat.of().formatHex(md.digest());
                    Chunk old = known.get(h);
                    long offset = -1;
                    if (old != null && old.size() == len && old.offset() >= 0) {
                        offset = old.offset(); reused += len;
                    } else if (!Files.exists(chunks.resolve(h))) {
                        Files.write(chunks.resolve(h), Arrays.copyOfRange(jar,pos,pos+len));
                        sent += len;
                    }
                    plan.write(h+"\t"+len+"\t"+offset+"\n");
                    pos += len;
                }
            }
        }
        System.out.printf("JAR: %,d bytes reused, %,d new bytes.%n", reused, sent);
        // Whole-file fallback is cheaper when almost nothing can be reused.
        if (sent >= jar.length * 0.95) System.exit(3);
    }
}
