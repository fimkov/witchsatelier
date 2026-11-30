package com.fimkov.witchsatelier.windowway;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * The bytes of a far-view snapshot: the blocks, light and biomes round the far end of a Windowway whose far side a
 * client does not have, section by section, palette-compressed and deflated. Pure data, with no game classes, so it
 * can be tested and measured on its own: block states and biomes are plain ints here (the global block-state id and an
 * index into the snapshot's own list of biome names).
 *
 * <p>Per section: a palette of block-state ids, then one byte (or, past 256 states, two) per block; the light as one
 * byte per block, sky light in the high nibble and block light in the low one, or a single byte when the whole section
 * is lit alike; and the 64 biome cells (4x4x4), or one when they are all the same. Sections cut out of the world's
 * height, and positions outside the region the far side is drawn from, are simply air.</p>
 */
public final class FarSnapshotCodec {
    private FarSnapshotCodec() {}

    public static final int VERSION = 1;
    public static final int BLOCKS = 4096, CELLS = 64;
    /** Most a snapshot may inflate to: well above the largest real one, small enough that a bad packet cannot hurt. */
    public static final int MAX_INFLATED = 8 << 20;
    public static final int MAX_SECTIONS = 512, MAX_PALETTE = BLOCKS, MAX_BIOMES = 256;

    /**
     * One 16x16x16 section. {@code index} is null when the palette has a single entry; {@code light} is null when the
     * whole section has the light {@code uniformLight}; {@code biomes} has 64 entries or 1.
     */
    public record Section(int sx, int sy, int sz, int[] palette, short[] index, byte[] light, byte uniformLight, int[] biomes) {
        /** The block-state id at a position within the section (0..15 each), in x, z, y order as vanilla stores them. */
        public int state(int x, int y, int z) {
            return index == null ? palette[0] : palette[index[at(x, y, z)] & 0xFFFF];
        }

        public int light(int x, int y, int z) {
            return (light == null ? uniformLight : light[at(x, y, z)]) & 0xFF;
        }

        public int biome(int qx, int qy, int qz) {
            return biomes.length == 1 ? biomes[0] : biomes[(qy << 4) | (qz << 2) | qx];
        }

        public long key() {
            return asLong(sx, sy, sz);
        }

        public static int at(int x, int y, int z) {
            return (y << 8) | (z << 4) | x;
        }
    }

    /**
     * A snapshot or a part of one. {@code dimType} names the far dimension's type (its shading); {@code biomes} are the
     * names the sections' biome cells index into.
     */
    public record Snapshot(int minY, int height, boolean sky, String dimType, List<String> biomes, List<Section> sections) {}

    /** Builds a section from plain arrays (4096 state ids, 4096 light bytes, 64 biome cells), choosing the compact forms. */
    public static Section section(int sx, int sy, int sz, int[] states, byte[] light, int[] biomes) {
        int[] palette = new int[16];
        int n = 0;
        short[] index = new short[BLOCKS];
        // states mostly repeat their neighbour: a one-entry memo saves most palette searches
        int lastState = Integer.MIN_VALUE, lastIndex = -1;
        for (int i = 0; i < BLOCKS; i++) {
            int s = states[i];
            int k;
            if (s == lastState) k = lastIndex;
            else {
                k = -1;
                for (int j = 0; j < n; j++) if (palette[j] == s) { k = j; break; }
                if (k < 0) {
                    if (n == palette.length) palette = Arrays.copyOf(palette, n * 2);
                    palette[n] = s;
                    k = n++;
                }
                lastState = s;
                lastIndex = k;
            }
            index[i] = (short) k;
        }
        byte first = light[0];
        boolean uniform = true;
        for (int i = 1; i < BLOCKS && uniform; i++) uniform = light[i] == first;
        boolean oneBiome = true;
        for (int i = 1; i < biomes.length && oneBiome; i++) oneBiome = biomes[i] == biomes[0];
        return new Section(sx, sy, sz, Arrays.copyOf(palette, n), n == 1 ? null : index, uniform ? null : light.clone(), first,
                oneBiome ? new int[]{biomes[0]} : biomes.clone());
    }

    public static byte[] encode(Snapshot s) {
        return encode(s, Deflater.DEFAULT_COMPRESSION);
    }

    public static byte[] encode(Snapshot s, int level) {
        // written whole first and deflated in one go: a deflater fed a byte at a time is ten times slower
        ByteArrayOutputStream raw = new ByteArrayOutputStream(64 * 1024);
        try (DataOutputStream out = new DataOutputStream(raw)) {
            out.writeByte(VERSION);
            out.writeInt(s.minY());
            out.writeInt(s.height());
            out.writeBoolean(s.sky());
            out.writeUTF(s.dimType());
            varint(out, s.biomes().size());
            for (String b : s.biomes()) out.writeUTF(b);
            varint(out, s.sections().size());
            for (Section sec : s.sections()) writeSection(out, sec);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        byte[] in = raw.toByteArray();
        Deflater deflater = new Deflater(level);
        try {
            deflater.setInput(in);
            deflater.finish();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(Math.max(1024, in.length / 8));
            byte[] buf = new byte[16 * 1024];
            while (!deflater.finished()) bytes.write(buf, 0, deflater.deflate(buf));
            return bytes.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static void writeSection(DataOutputStream out, Section s) throws IOException {
        out.writeInt(s.sx());
        out.writeInt(s.sy());
        out.writeInt(s.sz());
        varint(out, s.palette().length);
        for (int id : s.palette()) varint(out, id);
        if (s.palette().length > 1) {
            boolean wide = s.palette().length > 256;
            byte[] packed = new byte[wide ? BLOCKS * 2 : BLOCKS];
            short[] index = s.index();
            if (wide) for (int i = 0; i < BLOCKS; i++) { packed[i * 2] = (byte) (index[i] >> 8); packed[i * 2 + 1] = (byte) index[i]; }
            else for (int i = 0; i < BLOCKS; i++) packed[i] = (byte) index[i];
            out.write(packed);
        }
        if (s.light() == null) {
            out.writeByte(0);
            out.writeByte(s.uniformLight());
        } else {
            out.writeByte(1);
            out.write(s.light());
        }
        varint(out, s.biomes().length);
        for (int b : s.biomes()) varint(out, b);
    }

    public static Snapshot decode(byte[] data) {
        byte[] raw = inflate(data);
        try (DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(raw))) {
            int version = in.readUnsignedByte();
            if (version != VERSION) throw new IllegalArgumentException("far view snapshot version " + version);
            int minY = in.readInt(), height = in.readInt();
            if (height <= 0 || height > 4096 || (height & 15) != 0 || (minY & 15) != 0) throw new IllegalArgumentException("bad height");
            boolean sky = in.readBoolean();
            String dimType = in.readUTF();
            int nb = varint(in);
            if (nb < 0 || nb > MAX_BIOMES) throw new IllegalArgumentException("too many biomes");
            List<String> biomes = new ArrayList<>(nb);
            for (int i = 0; i < nb; i++) biomes.add(in.readUTF());
            int ns = varint(in);
            if (ns < 0 || ns > MAX_SECTIONS) throw new IllegalArgumentException("too many sections");
            List<Section> sections = new ArrayList<>(ns);
            for (int i = 0; i < ns; i++) sections.add(readSection(in, nb));
            return new Snapshot(minY, height, sky, dimType, List.copyOf(biomes), List.copyOf(sections));
        } catch (IOException e) {
            throw new IllegalArgumentException("broken far view snapshot", e);
        }
    }

    /** Inflates a whole snapshot, refusing one that is broken or would grow past {@link #MAX_INFLATED}. */
    private static byte[] inflate(byte[] data) {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(data);
            ByteArrayOutputStream out = new ByteArrayOutputStream(data.length * 8);
            byte[] buf = new byte[32 * 1024];
            while (!inflater.finished()) {
                int n = inflater.inflate(buf);
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) throw new IllegalArgumentException("far view snapshot cut short");
                out.write(buf, 0, n);
                if (out.size() > MAX_INFLATED) throw new IllegalArgumentException("far view snapshot too large");
            }
            return out.toByteArray();
        } catch (java.util.zip.DataFormatException e) {
            throw new IllegalArgumentException("broken far view snapshot", e);
        } finally {
            inflater.end();
        }
    }

    private static Section readSection(DataInputStream in, int biomeCount) throws IOException {
        int sx = in.readInt(), sy = in.readInt(), sz = in.readInt();
        int np = varint(in);
        if (np < 1 || np > MAX_PALETTE) throw new IllegalArgumentException("bad palette");
        int[] palette = new int[np];
        for (int i = 0; i < np; i++) palette[i] = varint(in);
        short[] index = null;
        if (np > 1) {
            boolean wide = np > 256;
            byte[] packed = new byte[wide ? BLOCKS * 2 : BLOCKS];
            in.readFully(packed);
            index = new short[BLOCKS];
            for (int i = 0; i < BLOCKS; i++) {
                int k = wide ? ((packed[i * 2] & 0xFF) << 8) | (packed[i * 2 + 1] & 0xFF) : packed[i] & 0xFF;
                if (k >= np) throw new IllegalArgumentException("palette index out of range");
                index[i] = (short) k;
            }
        }
        byte[] light = null;
        byte uniform = 0;
        int mode = in.readUnsignedByte();
        if (mode == 0) uniform = in.readByte();
        else if (mode == 1) {
            light = new byte[BLOCKS];
            in.readFully(light);
        } else throw new IllegalArgumentException("bad light mode");
        int nc = varint(in);
        if (nc != 1 && nc != CELLS) throw new IllegalArgumentException("bad biome cells");
        int[] biomes = new int[nc];
        for (int i = 0; i < nc; i++) {
            biomes[i] = varint(in);
            if (biomes[i] < 0 || biomes[i] >= Math.max(1, biomeCount)) throw new IllegalArgumentException("biome out of range");
        }
        return new Section(sx, sy, sz, palette, index, light, uniform, biomes);
    }

    static void varint(DataOutputStream out, int v) throws IOException {
        while ((v & ~0x7F) != 0) {
            out.writeByte((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.writeByte(v);
    }

    static int varint(DataInputStream in) throws IOException {
        int v = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            int b = in.readUnsignedByte();
            v |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return v;
        }
        throw new IllegalArgumentException("varint too long");
    }

    /** The same packing as {@code SectionPos.asLong}, kept here so this class needs no game code. */
    public static long asLong(int x, int y, int z) {
        return ((long) x & 0x3FFFFFL) << 42 | ((long) y & 0xFFFFFL) | ((long) z & 0x3FFFFFL) << 20;
    }
}
