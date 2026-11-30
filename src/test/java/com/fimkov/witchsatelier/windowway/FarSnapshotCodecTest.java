package com.fimkov.witchsatelier.windowway;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class FarSnapshotCodecTest {
    private static FarSnapshotCodec.Section randomSection(Random r, int sx, int sy, int sz, int kinds, boolean flatLight, boolean oneBiome) {
        int[] states = new int[FarSnapshotCodec.BLOCKS];
        byte[] light = new byte[FarSnapshotCodec.BLOCKS];
        int[] biomes = new int[FarSnapshotCodec.CELLS];
        for (int i = 0; i < states.length; i++) {
            states[i] = 1000 + r.nextInt(kinds) * 7;
            light[i] = flatLight ? (byte) 0xF0 : (byte) r.nextInt(256);
        }
        for (int i = 0; i < biomes.length; i++) biomes[i] = oneBiome ? 2 : r.nextInt(3);
        return FarSnapshotCodec.section(sx, sy, sz, states, light, biomes);
    }

    private static void assertSame(FarSnapshotCodec.Section a, FarSnapshotCodec.Section b) {
        assertEquals(a.key(), b.key());
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            assertEquals(a.state(x, y, z), b.state(x, y, z), "state at " + x + "," + y + "," + z);
            assertEquals(a.light(x, y, z), b.light(x, y, z), "light at " + x + "," + y + "," + z);
        }
        for (int q = 0; q < 4; q++) assertEquals(a.biome(q, 3 - q, q), b.biome(q, 3 - q, q));
    }

    @Test
    void roundTripKeepsEveryBlockLightAndBiome() {
        Random r = new Random(5);
        List<FarSnapshotCodec.Section> sections = List.of(
                randomSection(r, -3, 4, 7, 1, true, true),      // one state, uniform light, one biome
                randomSection(r, 0, -4, -1, 12, false, false),   // byte palette
                randomSection(r, 1_000_000 >> 4, 19, -77, 700, false, false)); // more than 256 states: two-byte palette
        var snap = new FarSnapshotCodec.Snapshot(-64, 384, true, "minecraft:overworld", List.of("minecraft:plains", "minecraft:forest", "minecraft:river"), sections);
        var back = FarSnapshotCodec.decode(FarSnapshotCodec.encode(snap));
        assertEquals(-64, back.minY());
        assertEquals(384, back.height());
        assertTrue(back.sky());
        assertEquals("minecraft:overworld", back.dimType());
        assertEquals(snap.biomes(), back.biomes());
        assertEquals(3, back.sections().size());
        for (int i = 0; i < 3; i++) assertSame(sections.get(i), back.sections().get(i));
        assertNull(back.sections().get(0).index(), "a section of one state needs no index");
        assertNull(back.sections().get(0).light(), "a section lit alike needs no light array");
        assertEquals(1, back.sections().get(0).biomes().length);
    }

    @Test
    void sectionKeysPackLikeSectionPos() {
        assertEquals(net.minecraft.core.SectionPos.asLong(-3, 4, 7), FarSnapshotCodec.asLong(-3, 4, 7));
        assertEquals(net.minecraft.core.SectionPos.asLong(62500, -4, -1), FarSnapshotCodec.asLong(62500, -4, -1));
    }

    @Test
    void brokenDataIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> FarSnapshotCodec.decode(new byte[]{1, 2, 3, 4}));
        // a header that claims more sections than any far side has
        java.io.ByteArrayOutputStream many = new java.io.ByteArrayOutputStream();
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new DeflaterOutputStream(many, new Deflater(9)))) {
            out.writeByte(FarSnapshotCodec.VERSION);
            out.writeInt(0);
            out.writeInt(256);
            out.writeBoolean(true);
            out.writeUTF("");
            FarSnapshotCodec.varint(out, 0);
            FarSnapshotCodec.varint(out, 100_000);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        assertThrows(IllegalArgumentException.class, () -> FarSnapshotCodec.decode(many.toByteArray()));
        // a section cut short
        Random r = new Random(1);
        byte[] ok = FarSnapshotCodec.encode(new FarSnapshotCodec.Snapshot(0, 256, false, "", List.of("a", "b", "c"), List.of(randomSection(r, 0, 0, 0, 3, false, true))));
        assertDoesNotThrow(() -> FarSnapshotCodec.decode(ok));
        byte[] cut = FarSnapshotCodec.encode(new FarSnapshotCodec.Snapshot(0, 256, false, "", List.of("a", "b", "c"), List.of(randomSection(r, 0, 0, 0, 3, false, true))));
        assertThrows(IllegalArgumentException.class, () -> FarSnapshotCodec.decode(java.util.Arrays.copyOf(cut, cut.length / 2)));
    }

    /**
     * A far side as the server sends it: rolling ground with stone, ores, dirt, grass and a few trees, sky light above
     * it and a little torchlight, cut to the region round a wall window. Prints its size and how long it takes.
     */
    @Test
    void wholeFarSideIsSmallAndQuick() {
        PortalFrame far = PortalFrame.of(1, new Vec3(1200.0 - 0.05, 66.5, 5.5), new Vec3(0, 1, 0), new Vec3(-1, 0, 0), 2, -1);
        List<FarRegion.Sec> region = FarRegion.sections(far, -64, 320);
        Random r = new Random(42);
        int AIR = 0, STONE = 1, DIRT = 10, GRASS = 9, LOG = 120, LEAVES = 250, ORE = 130, TORCH = 2400, WATER = 80;
        List<FarSnapshotCodec.Section> sections = new ArrayList<>();
        long captured = 0;
        for (FarRegion.Sec sec : region) {
            long t0 = System.nanoTime();
            int[] states = new int[FarSnapshotCodec.BLOCKS];
            byte[] light = new byte[FarSnapshotCodec.BLOCKS];
            int[] biomes = new int[FarSnapshotCodec.CELLS];
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int wx = sec.sx() * 16 + x, wy = sec.sy() * 16 + y, wz = sec.sz() * 16 + z;
                int ground = 64 + (int) Math.round(3 * Math.sin(wx * 0.21) * Math.cos(wz * 0.17));
                int s;
                if (wy < ground - 3) s = r.nextInt(40) == 0 ? ORE + r.nextInt(4) : STONE;
                else if (wy < ground) s = DIRT;
                else if (wy == ground) s = (wx + wz) % 23 == 0 ? WATER : GRASS;
                else if ((wx * 31 + wz * 17) % 97 == 0 && wy <= ground + 4) s = LOG;
                else if (Math.floorMod(wx * 31 + wz * 17, 97) < 6 && wy >= ground + 3 && wy <= ground + 6) s = LEAVES;
                else if ((wx * 13 + wz * 7) % 211 == 0 && wy == ground + 1) s = TORCH;
                else s = AIR;
                int i = FarSnapshotCodec.Section.at(x, y, z);
                states[i] = FarRegion.kept(far, wx, wy, wz) ? s : AIR;
                int sky = wy > ground ? 15 : Math.max(0, 15 - (ground - wy) * 4);
                int block = Math.max(0, 14 - Math.abs(Math.floorMod(wx * 13 + wz * 7, 211) - 0) - Math.abs(wy - ground - 1));
                light[i] = (byte) ((sky << 4) | Math.min(15, block));
            }
            for (int q = 0; q < 64; q++) biomes[q] = sec.sz() > 0 ? 1 : 0;
            sections.add(FarSnapshotCodec.section(sec.sx(), sec.sy(), sec.sz(), states, light, biomes));
            captured += System.nanoTime() - t0;
        }
        var snap = new FarSnapshotCodec.Snapshot(-64, 384, true, "minecraft:overworld", List.of("minecraft:plains", "minecraft:forest"), sections);
        byte[] bytes = null;
        long enc = Long.MAX_VALUE, dec = Long.MAX_VALUE;
        for (int k = 0; k < 8; k++) {
            long t0 = System.nanoTime();
            bytes = FarSnapshotCodec.encode(snap);
            long t1 = System.nanoTime();
            var back = FarSnapshotCodec.decode(bytes);
            long t2 = System.nanoTime();
            enc = Math.min(enc, t1 - t0);
            dec = Math.min(dec, t2 - t1);
            assertEquals(sections.size(), back.sections().size());
        }
        int raw = sections.size() * FarSnapshotCodec.BLOCKS * 2;
        System.out.printf("[far view] %d sections, %d bytes deflated (%d raw: %.1f%%), %.1f bytes a section; terrain made up in %.2f ms, encode %.2f ms, decode %.2f ms%n",
                sections.size(), bytes.length, raw, 100.0 * bytes.length / raw, (double) bytes.length / sections.size(), captured / 1e6, enc / 1e6, dec / 1e6);
        int fast = FarSnapshotCodec.encode(snap, Deflater.BEST_SPEED).length;
        System.out.printf("[far view] at the fastest deflate level: %d bytes%n", fast);
        assertTrue(bytes.length < 96 * 1024, "a far side should be well under a chunk packet or two, not " + bytes.length);
        assertTrue(dec < 200_000_000L, "decoding took " + dec / 1e6 + " ms");
    }
}
