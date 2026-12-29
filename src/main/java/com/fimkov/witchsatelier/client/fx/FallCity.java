package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthSeal;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL32;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The city taken to pieces: what the client has of it is cut into houses, segments of towers and pillars, slabs of ground, wall and
 * vault, each with the faces the game itself would draw, light and all, and laid on the card once; from then on a piece is only
 * moved. It is read on other threads in the silence before the fall. How much is taken is bounded, the nearest first, and by the
 * particle setting: what is left out lies in the haze.
 */
final class FallCity {
    static final int N = LabyrinthPlan.SIZE, LOW = 12, TOP = 160, H = TOP - LOW, WALL = LabyrinthPlan.WALL;

    enum Kind { GROUND, LOOSE, HOUSE, ROOF, TOWER, POST, VAULT, RIM }

    /** One piece: what it is, the box it fills, the house or pillar it belongs to and which segment of it, counted from below. */
    static final class Piece {
        final Kind kind;
        final int key, group, part;
        float x0 = 1e9f, y0 = 1e9f, z0 = 1e9f, x1 = -1e9f, y1 = -1e9f, z1 = -1e9f;
        int from, quads;
        /** Its middle, which its corners on the card are counted from, how far they reach, and how far it is from the spell's pillar. */
        float x, y, z, reach, away;
        /** For the motion: its own luck. */
        float a, b, c, d;
        FallMotion.State state;

        Piece(Kind kind, int key, int group, int part) {
            this.kind = kind;
            this.key = key;
            this.group = group;
            this.part = part;
            RandomSource r = RandomSource.create(key * 0x9E3779B97F4A7C15L + kind.ordinal());
            r.nextFloat();
            a = r.nextFloat();
            b = r.nextFloat();
            c = r.nextFloat();
            d = r.nextFloat();
        }
    }

    /** A house with all that stands on it, falling as one: its foot, its whole height, whether it is slender. */
    static final class Group {
        int x0, z0, x1, z1, floor, top;
        boolean tower;
        int[] cuts;
        FallMotion.Lean lean;
    }

    final BlockPos corner;
    final LabyrinthPlan.Face face;
    final List<LabyrinthPlan.Post> posts;
    final List<Group> groups = new ArrayList<>();
    private final short[] house = new short[N * N];
    /** Per column the first height with nothing above the deep rock, and the underside of the vault. */
    private final short[] ground = new short[N * N], vault = new short[N * N];
    /** The vault's height by the spell's pillar. */
    private int under;
    private final short[] cell = new short[N * N], slab = new short[N * N];
    private final int cells, slabs;
    private final float[] cellX, cellZ;
    private short[] ids;
    private final List<BlockState> states = new ArrayList<>();
    private byte[] open;
    private final boolean[] have = new boolean[LabyrinthPlan.CHUNKS * LabyrinthPlan.CHUNKS];
    private boolean[] full;

    List<Piece> pieces = List.of();
    private ByteBuffer bytes;
    private int quads, sent, biggest;
    private int vao, vbo;
    private boolean closed;
    /** Everything is on the card. */
    volatile boolean ready;
    private CompletableFuture<Void> work;

    FallCity(LabyrinthPayloads.Fall f) {
        corner = f.corner();
        face = f.face();
        posts = f.posts();
        Map<LabyrinthPlan.Box, Group> of = new HashMap<>();
        List<LabyrinthPlan.Box> boxes = new ArrayList<>(f.boxes());
        boxes.sort(Comparator.comparingInt(LabyrinthPlan.Box::floor));
        List<LabyrinthPlan.Box> laid = new ArrayList<>();
        for (LabyrinthPlan.Box b : boxes) {
            Group g = null;
            // what stands on another's roof falls with it
            for (LabyrinthPlan.Box o : laid) if (Math.abs(o.roof() - b.floor()) <= 1 && b.x0() >= o.x0() && b.x1() <= o.x1() && b.z0() >= o.z0() && b.z1() <= o.z1()) g = of.get(o);
            if (g == null) {
                g = new Group();
                g.x0 = b.x0();
                g.z0 = b.z0();
                g.x1 = b.x1();
                g.z1 = b.z1();
                g.floor = b.floor();
                groups.add(g);
            }
            g.top = Math.max(g.top, b.roof() + 2);
            of.put(b, g);
            laid.add(b);
            short id = (short) (groups.indexOf(g) + 1);
            for (int x = Math.max(0, b.x0()); x <= Math.min(N - 1, b.x1()); x++) for (int z = Math.max(0, b.z0()); z <= Math.min(N - 1, b.z1()); z++) house[x * N + z] = id;
        }
        for (Group g : groups) {
            int high = g.top - g.floor, wide = Math.min(g.x1 - g.x0, g.z1 - g.z0) + 1;
            g.tower = high >= 15 && high > wide * 1.1;
            int n = g.tower ? Math.max(2, Math.round(high / 11f)) : high > 9 ? 2 : 1;
            g.cuts = new int[n + 1];
            for (int i = 0; i <= n; i++) g.cuts[i] = g.floor + high * i / n;
        }
        // jagged cells: the nearest of points strewn over a grid
        float[][] c = strewn(19, 5), s = strewn(23, 11);
        cells = c[0].length;
        slabs = s[0].length;
        cellX = c[0];
        cellZ = c[1];
        nearest(c, 19, cell);
        nearest(s, 23, slab);
        for (int i = 0; i < N * N; i++) slab[i] = (short) Math.max(0, slab[i]);
    }

    private static float hash(int a, int b, int c) {
        int h = a * 374761393 + b * 668265263 + c * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }

    private static float[][] strewn(int step, int salt) {
        int n = N / step + 2;
        float[] x = new float[n * n], z = new float[n * n];
        for (int i = 0; i < n; i++) for (int k = 0; k < n; k++) {
            x[i * n + k] = (i + 0.12f + 0.76f * hash(i, k, salt)) * step - step / 2f;
            z[i * n + k] = (k + 0.12f + 0.76f * hash(i, k, salt + 1)) * step - step / 2f;
        }
        return new float[][]{x, z};
    }

    private static void nearest(float[][] at, int step, short[] out) {
        int n = N / step + 2;
        for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) {
            int cx = (x + step / 2) / step, cz = (z + step / 2) / step, best = 0;
            float least = 1e9f, px = x + 2.5f * (hash(x / 2, z / 2, 3) - 0.5f), pz = z + 2.5f * (hash(x / 2, z / 2, 4) - 0.5f);
            for (int i = Math.max(0, cx - 1); i <= Math.min(n - 1, cx + 1); i++) for (int k = Math.max(0, cz - 1); k <= Math.min(n - 1, cz + 1); k++) {
                float dx = at[0][i * n + k] - px, dz = at[1][i * n + k] - pz, d = dx * dx + dz * dz;
                if (d < least) { least = d; best = i * n + k; }
            }
            out[x * N + z] = (short) best;
        }
    }

    // ------------------------------------------------------------------------------------------------ taking it to pieces

    /** Reads what is loaded about her and cuts it up, on other threads. */
    void take(ClientLevel level, double eyeX, double eyeZ) {
        int c0x = corner.getX() >> 4, c0z = corner.getZ() >> 4, C = LabyrinthPlan.CHUNKS;
        record Column(int x, int z, LevelChunk chunk, double far) {}
        List<Column> all = new ArrayList<>();
        for (int x = 0; x < C; x++) for (int z = 0; z < C; z++) {
            LevelChunk k = level.getChunkSource().getChunk(c0x + x, c0z + z, false);
            if (k != null && !k.isEmpty()) all.add(new Column(x, z, k, Math.hypot(corner.getX() + x * 16 + 8 - eyeX, corner.getZ() + z * 16 + 8 - eyeZ)));
        }
        all.sort(Comparator.comparingDouble(Column::far));
        int most = switch (Minecraft.getInstance().options.particles().get()) { case ALL -> 760000; case DECREASED -> 340000; default -> 170000; };
        long began = System.nanoTime();
        var pool = net.minecraft.Util.backgroundExecutor();
        work = CompletableFuture.supplyAsync(() -> {
            ids = new short[N * N * H];
            Map<BlockState, Short> known = new HashMap<>();
            known.put(net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), (short) 0);
            states.add(net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            for (Column k : all) {
                have[k.x * C + k.z] = true;
                for (int s = 0; s < k.chunk.getSectionsCount(); s++) {
                    LevelChunkSection sec = k.chunk.getSection(s);
                    if (sec.hasOnlyAir()) continue;
                    int y0 = k.chunk.getSectionYFromSectionIndex(s) << 4;
                    BlockState last = null;
                    short lastId = 0;
                    for (int y = 0; y < 16; y++) {
                        int yy = y0 + y - LOW;
                        if (yy < 0 || yy >= H) continue;
                        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                            BlockState b = sec.getBlockState(x, y, z);
                            if (b != last) {
                                last = b;
                                lastId = known.computeIfAbsent(b, q -> { states.add(q); return (short) (states.size() - 1); });
                            }
                            if (lastId != 0) ids[at(k.x * 16 + x, yy, k.z * 16 + z)] = lastId;
                        }
                    }
                }
            }
            full = new boolean[states.size()];
            for (int i = 0; i < full.length; i++) full[i] = states.get(i).canOcclude() && states.get(i).isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) {
                int y = 28 - LOW;
                while (y < H - 1 && full[ids[at(x, y, z)]]) y++;
                ground[x * N + z] = (short) (y + LOW);
                int v = H - 1;
                while (v > 0 && (full[ids[at(x, v, z)]] || v >= H - 2)) v--;
                vault[x * N + z] = (short) (v + 1 + LOW);
            }
            int[] m = LabyrinthSeal.middle(face);
            under = vaultOver(m[0], m[2], (int) (LabyrinthSeal.PILLAR + LabyrinthSeal.STAIR) + 2);
            light();
            return null;
        }, pool).thenComposeAsync(q -> {
            // columns of chunks side by side, the nearest first, until there are enough
            AtomicInteger next = new AtomicInteger(), count = new AtomicInteger();
            List<Map<Integer, Store>> parts = java.util.Collections.synchronizedList(new ArrayList<>());
            int threads = Mth.clamp(Runtime.getRuntime().availableProcessors() - 2, 1, 6);
            CompletableFuture<?>[] at = new CompletableFuture[threads];
            for (int t = 0; t < threads; t++) at[t] = CompletableFuture.runAsync(() -> {
                Map<Integer, Store> mine = new HashMap<>();
                Taker taker = new Taker(level);
                for (int i; !closed && (i = next.getAndIncrement()) < all.size() && count.get() < most; ) {
                    int before = taker.quads;
                    taker.chunk(all.get(i).x, all.get(i).z, mine);
                    count.addAndGet(taker.quads - before);
                }
                parts.add(mine);
            }, pool);
            return CompletableFuture.allOf(at).thenApply(r -> parts);
        }, pool).thenAcceptAsync(parts -> {
            join(parts);
            ids = null;
            open = null;
            WitchsAtelier.LOGGER.debug("The city in {} pieces of {} faces, taken in {} ms", pieces.size(), quads, (System.nanoTime() - began) / 1000000);
        }, pool);
        work.exceptionally(x -> { WitchsAtelier.LOGGER.warn("The city could not be taken to pieces", x); return null; });
    }

    private static int at(int x, int y, int z) {
        return (y * N + x) * N + z;
    }

    private short id(int x, int y, int z) {
        return x < 0 || z < 0 || x >= N || z >= N || y < LOW || y >= TOP ? 0 : ids[at(x, y - LOW, z)];
    }

    /** How the light of an open sky would fall into it: 15 where nothing is above but the vault, and less with every block further in. */
    private void light() {
        open = new byte[ids.length];
        int[] queue = new int[N * N * 40];
        int head = 0, tail = 0;
        for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) {
            for (int y = Math.min(TOP - 1, vault[x * N + z] - 1); y >= LOW; y--) {
                int i = at(x, y - LOW, z);
                if (full[ids[i]]) break;
                open[i] = 15;
            }
        }
        for (int x = 1; x < N - 1; x++) for (int z = 1; z < N - 1; z++) for (int y = 1; y < H - 1; y++) {
            int i = at(x, y, z);
            if (open[i] != 15) continue;
            if (open[i + 1] == 0 && !full[ids[i + 1]] || open[i - 1] == 0 && !full[ids[i - 1]] || open[i + N] == 0 && !full[ids[i + N]] || open[i - N] == 0 && !full[ids[i - N]]) {
                if (tail < queue.length) queue[tail++] = i;
            }
        }
        int[] way = {1, -1, N, -N, N * N, -N * N};
        while (head < tail) {
            int i = queue[head++], l = open[i] - 1;
            if (l <= 1) continue;
            for (int w : way) {
                int k = i + w;
                if (k < 0 || k >= open.length || open[k] >= l || full[ids[k]]) continue;
                open[k] = (byte) l;
                if (tail < queue.length) queue[tail++] = k;
            }
        }
    }

    private int openAt(int x, int y, int z) {
        if (x < 0 || z < 0 || x >= N || z >= N || y < LOW) return 0;
        return y >= TOP ? 15 : open[at(x, y - LOW, z)];
    }

    /** Which piece that block is in; 0 for the deep rock nobody sees. */
    private int piece(int x, int y, int z) {
        int col = x * N + z, v = vault[col];
        if (x < WALL || z < WALL || x >= N - WALL || z >= N - WALL) {
            if (y < 26) return 0;
            float round = (float) Math.atan2(z - N / 2f, x - N / 2f) / Mth.TWO_PI + 0.5f;
            int seg = (int) (round * 44 + 0.6f * hash(y / 7, (int) (round * 44), 9)) % 44, band = y < 62 + 6 * hash(seg, 1, 7) ? 0 : y < 100 + 8 * hash(seg, 2, 7) ? 1 : 2;
            return key(Kind.RIM, seg, band);
        }
        for (int i = 0; i < posts.size(); i++) {
            LabyrinthPlan.Post p = posts.get(i);
            // the spell's pillar is upright: in its columns there is stone from the ground to the vault, and the vault is only known beside it
            if (y < p.from() || y > (seals(p) ? under : v) + 5) continue;
            float px = p.x() + p.leanX() * (y - p.from()) - x, pz = p.z() + p.leanZ() * (y - p.from()) - z, r = p.thick() + (seals(p) ? (float) LabyrinthSeal.STAIR + 0.6f : 1.1f);
            if (p.square() == 1 ? Math.abs(px) <= r && Math.abs(pz) <= r : px * px + pz * pz <= r * r) {
                float at = (y - p.from() + 5 * (hash(x / 3, z / 3, i) - 0.5f)) / 17f;
                return key(Kind.POST, i, Mth.clamp((int) at, 0, 7));
            }
        }
        if (y >= v && y > 96) return key(Kind.VAULT, slab[col], 0);
        int h = house[col];
        if (h > 0) {
            Group g = groups.get(h - 1);
            if (y >= g.floor && y <= g.top + 1) {
                int n = g.cuts.length - 1, part = 0;
                float jag = y + 2.2f * (hash(x / 2, z / 2, h) - 0.5f);
                while (part < n - 1 && jag >= g.cuts[part + 1]) part++;
                if (g.tower) return key(Kind.TOWER, h - 1, part);
                if (y >= g.top - 3) return key(Kind.ROOF, h - 1, 0);
                // a broad house breaks in the middle too
                boolean alongX = g.x1 - g.x0 >= g.z1 - g.z0;
                int wide = alongX ? g.x1 - g.x0 : g.z1 - g.z0;
                float mid = (alongX ? x - g.x0 : z - g.z0) + 2.4f * (hash(alongX ? z / 2 : x / 2, y / 2, h) - 0.5f);
                return key(Kind.HOUSE, h - 1, part * 2 + (wide > 8 && mid > wide / 2f ? 1 : 0));
            }
        }
        int top = ground[col];
        if (y < top + 1) return key(Kind.GROUND, cell[col], 0);
        return key(Kind.LOOSE, cell[col], Math.min(7, (y - 28) / 14));
    }

    /** The lowest the vault comes down within so far of that column. */
    private int vaultOver(int x, int z, int within) {
        int low = TOP;
        for (int i = Math.max(0, x - within); i <= Math.min(N - 1, x + within); i++) for (int k = Math.max(0, z - within); k <= Math.min(N - 1, z + within); k++)
            if (vault[i * N + k] > 96) low = Math.min(low, vault[i * N + k]);
        return low;
    }

    /** Whether that is the pillar the spell was on, with a stair round it. */
    boolean seals(LabyrinthPlan.Post p) {
        int[] m = LabyrinthSeal.middle(face);
        return p.x() == m[0] && p.z() == m[2];
    }

    private static int key(Kind k, int group, int part) {
        return (k.ordinal() + 1) << 24 | group << 8 | part;
    }

    /** How deep the slabs of ground, wall and vault are: jagged, so that broken off they look torn. */
    private boolean within(int x, int y, int z, int piece) {
        Kind k = Kind.values()[(piece >> 24) - 1];
        int col = x * N + z;
        return switch (k) {
            case GROUND -> ground[col] - y <= 3 + (int) (5 * hash(x / 3, z / 3, 21));
            case VAULT -> y - vault[col] <= 3 + (int) (5 * hash(x / 3, z / 3, 22));
            case RIM -> {
                int in = Math.max(Math.max(WALL - x, x - (N - WALL) + 1), Math.max(WALL - z, z - (N - WALL) + 1));
                yield in <= 3 + (int) (4 * hash((x + z) / 4, y / 4, 23)) && y < vault[col] + 6;
            }
            default -> true;
        };
    }

    /** What of one piece one thread has found. */
    private static final class Store {
        int[] data = new int[8 * 4 * 48];
        int n;

        void put(int[] vertices) {
            if (n + 32 > data.length) data = Arrays.copyOf(data, data.length * 2);
            System.arraycopy(vertices, 0, data, n, 32);
            n += 32;
        }
    }

    /** Asks the game for the faces of one block after the other, and sorts them to their pieces. */
    private final class Taker implements VertexConsumer {
        final ClientLevel level;
        final ModelBlockRenderer models = Minecraft.getInstance().getBlockRenderer().getModelRenderer();
        final RandomSource random = RandomSource.create();
        final PoseStack pose = new PoseStack();
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        final int[] quad = new int[32];
        final float[] px = new float[4], py = new float[4], pz = new float[4];
        Store store;
        int v, quads, bx, by, bz;
        float nx, ny, nz;

        Taker(ClientLevel level) {
            this.level = level;
        }

        void chunk(int cx, int cz, Map<Integer, Store> into) {
            int[] dx = {0, 0, 0, 0, -1, 1}, dy = {-1, 1, 0, 0, 0, 0}, dz = {0, 0, -1, 1, 0, 0};
            for (int x = cx * 16; x < cx * 16 + 16; x++) for (int z = cz * 16; z < cz * 16 + 16; z++) for (int y = LOW + 2; y < TOP - 1; y++) {
                short id = ids[at(x, y - LOW, z)];
                if (id == 0) continue;
                boolean solid = full[id], seen = !solid;
                for (int d = 0; d < 6 && !seen; d++) {
                    int ox = x + dx[d], oz = z + dz[d];
                    // the edge of what is loaded is not a face of anything
                    seen = ox >= 0 && oz >= 0 && ox < N && oz < N && have[(ox >> 4) * LabyrinthPlan.CHUNKS + (oz >> 4)] && !full[id(ox, y + dy[d], oz)];
                }
                int piece = 0;
                if (!seen) {
                    // inside the stone only the faces between two pieces are ever seen
                    if (y >= TOP - 3) continue;
                    piece = piece(x, y, z);
                    if (piece == 0 || !within(x, y, z, piece)) continue;
                }
                if (piece == 0) piece = piece(x, y, z);
                if (piece == 0) continue;
                BlockState s = states.get(id);
                bx = x;
                by = y;
                bz = z;
                int key = piece;
                if (seen && s.getRenderShape() == RenderShape.MODEL) {
                    store = into.computeIfAbsent(key, k -> new Store());
                    pos.set(corner.getX() + x, y, corner.getZ() + z);
                    pose.pushPose();
                    pose.translate(x, y, z);
                    var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(s);
                    random.setSeed(s.getSeed(pos));
                    models.tesselateBlock(level, model, s, pos, pose, this, true, random, s.getSeed(pos), OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
                    pose.popPose();
                }
                if (!solid || !within(x, y, z, piece)) continue;
                for (int d = 0; d < 6; d++) {
                    int ox = x + dx[d], oy = y + dy[d], oz = z + dz[d];
                    if (ox < 0 || oz < 0 || ox >= N || oz >= N || !full[id(ox, oy, oz)]) continue;
                    int other = piece(ox, oy, oz);
                    if (other == piece && within(ox, oy, oz, other)) continue;
                    // nobody gets to see these from below
                    if (d == 0 && (key >> 24) - 1 <= Kind.LOOSE.ordinal()) continue;
                    cut(s, x, y, z, Direction.from3DDataValue(d), into.computeIfAbsent(key, k -> new Store()));
                }
            }
        }

        /** The torn side of a piece: dark until it comes apart and the light gets in. */
        private void cut(BlockState s, int x, int y, int z, Direction side, Store to) {
            var sprite = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(s.getMapColor(level, BlockPos.ZERO) == net.minecraft.world.level.material.MapColor.DEEPSLATE ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState() : s);
            int rgb = (int) (255 * (0.74f + 0.10f * side.getStepY() + 0.14f * hash(x * 7 + y, z, 31))), colour = 0xFF000000 | rgb << 16 | rgb << 8 | rgb;
            int normal = (side.getStepX() * 127 & 255) | (side.getStepY() * 127 & 255) << 8 | (side.getStepZ() * 127 & 255) << 16;
            for (int i = 0; i < 4; i++) {
                float u = i == 0 || i == 3 ? 0 : 1, w = i < 2 ? 0 : 1, cx, cy, cz;
                switch (side) {
                    case UP -> { cx = w; cy = 1; cz = u; }
                    case DOWN -> { cx = u; cy = 0; cz = w; }
                    case SOUTH -> { cx = u; cy = w; cz = 1; }
                    case NORTH -> { cx = w; cy = u; cz = 0; }
                    case EAST -> { cx = 1; cy = u; cz = w; }
                    default -> { cx = 0; cy = w; cz = u; }
                }
                int o = i * 8;
                quad[o] = Float.floatToRawIntBits(x + cx);
                quad[o + 1] = Float.floatToRawIntBits(y + cy);
                quad[o + 2] = Float.floatToRawIntBits(z + cz);
                quad[o + 3] = colour;
                quad[o + 4] = Float.floatToRawIntBits(sprite.getU(side.getAxis() == Direction.Axis.Y || side == Direction.SOUTH || side == Direction.WEST ? u : w));
                quad[o + 5] = Float.floatToRawIntBits(sprite.getV(side.getAxis() == Direction.Axis.Y || side == Direction.SOUTH || side == Direction.WEST ? 1 - w : 1 - u));
                quad[o + 6] = light(0, 0, side == Direction.UP ? 13 : 9);
                quad[o + 7] = normal;
            }
            to.put(quad);
            quads++;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (v == 4) v = 0;
            px[v] = x;
            py[v] = y;
            pz[v] = z;
            int o = v * 8;
            quad[o] = Float.floatToRawIntBits(x);
            quad[o + 1] = Float.floatToRawIntBits(y);
            quad[o + 2] = Float.floatToRawIntBits(z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            quad[v * 8 + 3] = 0xFF000000 | b << 16 | g << 8 | r;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float w) {
            quad[v * 8 + 4] = Float.floatToRawIntBits(u);
            quad[v * 8 + 5] = Float.floatToRawIntBits(w);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int w) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int w) {
            quad[v * 8 + 6] = u & 0xFFFF | w << 16;
            return this;
        }

        /** The last thing told of a corner. */
        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            quad[v * 8 + 7] = ((int) (x * 127) & 255) | ((int) (y * 127) & 255) << 8 | ((int) (z * 127) & 255) << 16;
            nx = x;
            ny = y;
            nz = z;
            if (++v < 4) return this;
            for (int i = 0; i < 4; i++) {
                // the light before the face, evened out over what meets in that corner
                float fx = px[i] + nx * 0.5f, fy = py[i] + ny * 0.5f, fz = pz[i] + nz * 0.5f, sum = 0;
                int n = 0;
                for (int k = 0; k < 4; k++) {
                    float s = k < 2 ? -0.45f : 0.45f, t = (k & 1) == 0 ? -0.45f : 0.45f;
                    int gx = Mth.floor(fx + (Math.abs(nx) > 0.5f ? 0 : s)), gy = Mth.floor(fy + (Math.abs(ny) > 0.5f ? 0 : Math.abs(nx) > 0.5f ? s : t)), gz = Mth.floor(fz + (Math.abs(nz) > 0.5f ? 0 : t));
                    if (full[id(gx, gy, gz)]) continue;
                    sum += openAt(gx, gy, gz);
                    n++;
                }
                float o = n == 0 ? 0 : sum / n * (0.55f + 0.45f * n / 4f) * (ny > 0.5f ? 1 : ny < -0.5f ? 0.45f : 0.72f);
                int was = quad[i * 8 + 6];
                quad[i * 8 + 6] = light(Math.round((was & 0xFFFF) / 16f), Math.round((was >>> 16) / 16f), Math.round(o));
            }
            store.put(quad);
            quads++;
            return this;
        }

        private int light(int block, int sky, int open) {
            // into the table of FallLight: side by side the two lights that were, from top to bottom the one that comes
            return 8 + Mth.clamp(block, 0, 14) * 16 + Mth.clamp(sky, 0, 15) | (8 + Mth.clamp(open, 0, 15) * 16) << 16;
        }
    }

    /** All that was found of each piece one after the other, counted from its middle, as the card wants it. */
    private void join(List<Map<Integer, Store>> parts) {
        Map<Integer, List<Store>> by = new java.util.TreeMap<>();
        for (var m : parts) m.forEach((k, s) -> by.computeIfAbsent(k, q -> new ArrayList<>()).add(s));
        int total = 0;
        for (var l : by.values()) for (Store s : l) total += s.n / 32;
        if (closed || total == 0) return;
        ByteBuffer out = MemoryUtil.memAlloc(total * 128);
        var ints = out.asIntBuffer();
        List<Piece> made = new ArrayList<>();
        int from = 0;
        for (var e : by.entrySet()) {
            int key = e.getKey();
            Piece p = new Piece(Kind.values()[(key >> 24) - 1], key, key >> 8 & 0xFFFF, key & 255);
            for (Store s : e.getValue()) for (int i = 0; i < s.n; i += 8) {
                float x = Float.intBitsToFloat(s.data[i]), y = Float.intBitsToFloat(s.data[i + 1]), z = Float.intBitsToFloat(s.data[i + 2]);
                p.x0 = Math.min(p.x0, x); p.x1 = Math.max(p.x1, x);
                p.y0 = Math.min(p.y0, y); p.y1 = Math.max(p.y1, y);
                p.z0 = Math.min(p.z0, z); p.z1 = Math.max(p.z1, z);
            }
            p.x = (p.x0 + p.x1) / 2;
            p.y = (p.y0 + p.y1) / 2;
            p.z = (p.z0 + p.z1) / 2;
            p.reach = (float) Math.sqrt((p.x1 - p.x0) * (p.x1 - p.x0) + (p.y1 - p.y0) * (p.y1 - p.y0) + (p.z1 - p.z0) * (p.z1 - p.z0)) / 2;
            p.away = (float) Math.hypot(p.x - face.x(), p.z - face.z());
            p.from = from;
            for (Store s : e.getValue()) {
                for (int i = 0; i < s.n; i += 8) {
                    s.data[i] = Float.floatToRawIntBits(Float.intBitsToFloat(s.data[i]) - p.x);
                    s.data[i + 1] = Float.floatToRawIntBits(Float.intBitsToFloat(s.data[i + 1]) - p.y);
                    s.data[i + 2] = Float.floatToRawIntBits(Float.intBitsToFloat(s.data[i + 2]) - p.z);
                }
                ints.put(s.data, 0, s.n);
                p.quads += s.n / 32;
            }
            from += p.quads;
            biggest = Math.max(biggest, p.quads);
            made.add(p);
        }
        FallMotion.prepare(this, made);
        quads = total;
        synchronized (this) {
            if (closed) {
                MemoryUtil.memFree(out);
                return;
            }
            bytes = out;
        }
        pieces = made;
    }

    // ------------------------------------------------------------------------------------------------ on the card

    /** A few megabytes a frame, so that no frame waits for it. */
    void send() {
        if (ready || bytes == null || pieces.isEmpty()) return;
        if (vao == 0) {
            vao = GlStateManager._glGenVertexArrays();
            vbo = GlStateManager._glGenBuffers();
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, bytes.capacity(), GL15.GL_STATIC_DRAW);
            // the game's block format told by hand: with a shader pack on, the game's own way tells of a longer one
            for (int i = 0; i < 5; i++) GlStateManager._enableVertexAttribArray(i);
            GlStateManager._vertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 32, 0);
            GlStateManager._vertexAttribPointer(1, 4, GL11.GL_UNSIGNED_BYTE, true, 32, 12);
            GlStateManager._vertexAttribPointer(2, 2, GL11.GL_FLOAT, false, 32, 16);
            GlStateManager._vertexAttribIPointer(3, 2, GL11.GL_SHORT, 32, 24);
            GlStateManager._vertexAttribPointer(4, 3, GL11.GL_BYTE, true, 32, 28);
        }
        GlStateManager._glBindVertexArray(vao);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        int n = Math.min(bytes.capacity() - sent, 6 << 20);
        GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, sent, bytes.slice(sent, n));
        sent += n;
        if (sent >= bytes.capacity()) {
            MemoryUtil.memFree(bytes);
            bytes = null;
            ready = true;
        }
        BufferUploader.invalidate();
        GlStateManager._glBindVertexArray(0);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
    }

    void bind() {
        BufferUploader.invalidate();
        GlStateManager._glBindVertexArray(vao);
        RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).bind(biggest * 6);
    }

    void draw(Piece p) {
        var index = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        // the game's own table of corners, which is short: each piece counts from its first
        GL32.glDrawElementsBaseVertex(GL11.GL_TRIANGLES, p.quads * 6, index.type().asGLType, 0, p.from * 4);
    }

    static void unbind() {
        GlStateManager._glBindVertexArray(0);
    }

    int faces() {
        return quads;
    }

    void close() {
        synchronized (this) {
            closed = true;
            if (bytes != null) MemoryUtil.memFree(bytes);
            bytes = null;
        }
        if (vao != 0) {
            GlStateManager._glDeleteVertexArrays(vao);
            GlStateManager._glDeleteBuffers(vbo);
            vao = vbo = 0;
        }
        ready = false;
        pieces = List.of();
    }
}
