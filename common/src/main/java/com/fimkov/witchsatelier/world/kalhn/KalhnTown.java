package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.block.StallBlock;
import com.fimkov.witchsatelier.entity.TownTrades;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Kalhn, the witches' island town: a hill of pale houses behind a sea wall, a market inside the gate and the great
 * watchtower on top. Built whole in memory from a seed; height 0 is the topmost layer of the sea.
 */
public final class KalhnTown {
    public static final int N = 240, C = N / 2, LOW = -14, HIGH = 158;
    private static final byte FREE = 0, STREET = 1, HOUSE = 2, WALL = 3, TOWER = 4, MARKET = 5, SEA = 6, YARD = 7;
    /** How far from the middle the sea wall stands. */
    private static final double RIM = 91;

    final BlockState[] blocks = new BlockState[N * N * (HIGH - LOW)];
    private final byte[] use = new byte[N * N];
    private final double[] rr = new double[N * N];
    private final float[] ground = new float[N * N];
    private final List<H> houses = new ArrayList<>();
    private final Random rnd;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    static final class H {
        int x0, z0, x1, z1, floor, base, top, side, style, roof;
        boolean alongX;
        int doorX, doorZ;
        /** Where along its wall the door is, and the side it had when the houses were laid out. */
        int door, first;
        /** The heads of its beds. */
        final List<int[]> beds = new ArrayList<>();
    }

    /** A stall: where the seller stands and which way it looks, from which side the customers come. */
    record Stall(int x, int g, int z, int s, int kind) {}

    final List<Stall> stalls = new ArrayList<>();

    int[] pavilion;

    /** The room where a teacher lives and teaches: where the teacher stands, the way to the class (in degrees), and each seat with the way it faces. */
    record Atelier(H h, int[] stand, float yaw, List<int[]> seats) {}

    final List<Atelier> ateliers = new ArrayList<>();

    /** The houses that are furnished for who lives there. */
    final List<KalhnRooms> rooms = new ArrayList<>();
    /** The upper floors of the teachers' manors. */
    final List<KalhnRooms> manors = new ArrayList<>();

    List<H> houses() { return houses; }

    KalhnTown(long seed) {
        rnd = new Random(seed);
        lay();
        pack();
        earth();
        seaWall();
        for (H h : houses) walls(h);
        for (H h : houses) roof(h);
        H shop = new H();
        shop.x0 = C + KalhnShop.X0; shop.z0 = C + KalhnShop.Z0; shop.x1 = shop.x0 + KalhnShop.WIDE - 1; shop.z1 = shop.z0 + KalhnShop.DEEP - 1;
        shop.floor = shop.base = KalhnShop.ONE; shop.top = KalhnShop.EAVES; shop.style = 2;
        new KalhnShop(this, shop).build();
        for (H h : houses) openings(h);
        for (H h : houses) relief(h);
        // a neighbour's roof may have cut through a window: a pane that holds on to nothing gives way to the wall
        for (int x = 1; x < N - 1; x++) for (int z = 1; z < N - 1; z++) for (int y = 1; y < 140; y++) if (get(x, y, z) != null && get(x, y, z).getBlock() instanceof IronBarsBlock && !(holds(x - 1, y, z) && holds(x + 1, y, z)) && !(holds(x, y, z - 1) && holds(x, y, z + 1))) set(x, y, z, Blocks.STONE_BRICKS);
        // and one that looks at a wall right before it is walled up
        List<H> all = new ArrayList<>(houses);
        all.add(shop);
        for (H h : all) blind(h, true);
        this.shop = shop;
        for (H h : houses) if (h.side >= 0 && !(ateliers.size() < 5 && atelier(h))) {
            KalhnRooms q = new KalhnRooms(this, h);
            q.lodge();
            rooms.add(q);
        }
        for (H h : houses) lumber(h);
        yards();
        market();
        tower();
        gate();
        lamps();
        square();
        for (H h : all) blind(h, true);
        // the crown of a tree by the wall may have grown in where a stair goes up
        for (H h : houses) for (int x = h.x0 + 1; x < h.x1; x++) for (int z = h.z0 + 1; z < h.z1; z++) for (int y = h.floor + 1; y < h.top; y++) if (get(x, y, z).getBlock() instanceof LeavesBlock) set(x, y, z, AIR);
    }

    // ------------------------------------------------------------------------------------------------ the grid

    private static int at(int x, int z) { return z * N + x; }

    BlockState get(int x, int y, int z) {
        return x < 0 || z < 0 || x >= N || z >= N || y < LOW || y >= HIGH ? null : blocks[(y - LOW) * N * N + at(x, z)];
    }

    void set(int x, int y, int z, BlockState s) {
        if (x >= 0 && z >= 0 && x < N && z < N && y >= LOW && y < HIGH) blocks[(y - LOW) * N * N + at(x, z)] = s;
    }

    private void set(int x, int y, int z, Block b) { set(x, y, z, b.defaultBlockState()); }

    private boolean open(int x, int y, int z) {
        BlockState s = get(x, y, z);
        return s == null || s.isAir();
    }

    private boolean chance(double p) { return rnd.nextDouble() < p; }

    private Block one(Block... of) { return of[rnd.nextInt(of.length)]; }

    /** Smooth noise between 0 and 1, the same for the same place. */
    private static double noise(double x, double z, int salt) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = x - ix, fz = z - iz;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        return (hash(ix, iz, salt) * (1 - fx) + hash(ix + 1, iz, salt) * fx) * (1 - fz) + (hash(ix, iz + 1, salt) * (1 - fx) + hash(ix + 1, iz + 1, salt) * fx) * fz;
    }

    private static double hash(int x, int z, int salt) {
        long h = x * 341873128712L + z * 132897987541L + salt * 42317861L;
        h = (h ^ (h >>> 29)) * 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }

    // ------------------------------------------------------------------------------------------------ the lie of the land

    /** The hill: level where the streets go round, rising between them. */
    private static double hill(double r) {
        double[] at = {0, 28, 44, 48, 62, 66, 84, 200}, h = {35, 35, 25, 25, 15, 15, 6, 6};
        for (int i = 1; i < at.length; i++) if (r <= at[i]) return h[i - 1] + (h[i] - h[i - 1]) * (r - at[i - 1]) / (at[i] - at[i - 1]);
        return 6;
    }

    /** The middle of the main street at this distance south of the tower. */
    public static double main(double z) { return 2.5 * Math.sin(z / 12); }

    /** The narrow stairs between the ring streets: from which to which, the direction from the middle, and how it leans. */
    private final List<double[]> stairs = new ArrayList<>();

    /** Those stairs as lines from street to street, half a block a step, from the middle of the town. */
    List<List<double[]>> alleys() {
        List<List<double[]>> out = new ArrayList<>();
        for (double[] s : stairs) {
            List<double[]> line = new ArrayList<>();
            double q = s[0];
            for (double r = 20; r < RIM + 4; r += 0.5) {
                double way = s[2] + s[3] * Math.min(1, Math.max(0, (q - s[0]) / (s[1] - s[0]))), x = r * Math.cos(way), z = r * Math.sin(way);
                q = rr[at((int) Math.floor(C + x), (int) Math.floor(C + z))];
                if (q >= s[0] - 1 && q <= s[1] + 1) line.add(new double[]{x, z});
            }
            if (line.size() > 16) out.add(line);
        }
        return out;
    }

    private void lay() {
        // narrow stairs between the ring streets, never one right above the other
        double[][] bands = {{66, 84, 8}, {48, 62, 6}, {28, 44, 5}};
        for (double[] b : bands) for (int i = 0; i < b[2]; i++) {
            double a = Math.PI / 2 + (i + 0.5 + (rnd.nextDouble() - 0.5) * 0.45) * 2 * Math.PI / b[2];
            stairs.add(new double[]{b[0] - 1, b[1] + 1, a, (rnd.nextDouble() - 0.5) * 0.25});
        }
        for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) {
            double dx = x - C + 0.5, dz = z - C + 0.5, r = Math.sqrt(dx * dx + dz * dz), a = Math.atan2(dz, dx);
            double w = Math.min(1, r / 40);
            double q = r * (1 + w * (0.045 * Math.sin(2 * a + 1) + 0.035 * Math.sin(3 * a + 2.1) + 0.015 * Math.sin(7 * a)));
            int i = at(x, z);
            rr[i] = q;
            ground[i] = (float) hill(q);
            byte u = FREE;
            if (q > RIM + 3.2) u = SEA;
            else if (q > RIM - 0.8) u = WALL;
            else if (q > 84 && q < RIM || q > 62 && q < 66 || q > 44 && q < 48 || q < 28) u = STREET;
            else for (double[] s : stairs) if (q >= s[0] && q <= s[1]) {
                double way = s[2] + s[3] * (q - s[0]) / (s[1] - s[0]);
                double off = -dx * Math.sin(way) + dz * Math.cos(way);
                if (Math.abs(off) < 1.6 && dx * Math.cos(way) + dz * Math.sin(way) > 0) { u = STREET; break; }
            }
            if (dz > 0 && u != SEA && u != WALL) {
                // the main street goes straight up from the market, and the streets it crosses dip to meet it
                double off = Math.abs(dx - main(dz));
                double way = q >= 68 ? 6 : q > 46 ? 6 + 19 * (68 - q) / 22 : hill(q), side = Math.min(1, Math.max(0, (off - (q > 66 ? 17 : 4)) / 20));
                side = side * side * (3 - 2 * side);
                ground[i] = (float) (way + (hill(q) - way) * side);
                if (q > 67.5 && off < 17) u = MARKET;
                else if (off < 3.6) u = STREET;
            }
            if (r < 13) u = TOWER;
            int sx = x - C - KalhnShop.X0, sz = z - C - KalhnShop.Z0;
            if (sx >= 0 && sz >= 0 && sx < KalhnShop.WIDE && sz < KalhnShop.DEEP) { u = HOUSE; ground[i] = KalhnShop.ONE; }
            use[i] = u;
        }
    }

    // ------------------------------------------------------------------------------------------------ houses

    private boolean street(int x, int z) {
        byte u = use[at(x, z)];
        return u == STREET || u == MARKET;
    }

    private void pack() {
        int[][] sizes = {{11, 8, 22}, {9, 9, 22}, {9, 7, 60}, {7, 8, 80}, {7, 6, 999}, {6, 6, 999}, {5, 6, 999}, {5, 5, 999}, {4, 6, 999}, {4, 5, 999}, {3, 6, 999}, {4, 4, 999}, {3, 4, 999}};
        List<Integer> free = new ArrayList<>();
        for (int[] s : sizes) for (int n = 0; n < s[2]; n++) {
            H best = null;
            double most = -1;
            if (n % 8 == 0) { free.clear(); for (int i = 0; i < N * N; i++) if (use[i] == FREE) free.add(i); }
            for (int t = 0; t < 900 && !free.isEmpty(); t++) {
                boolean turn = rnd.nextBoolean();
                int w = turn ? s[1] : s[0], d = turn ? s[0] : s[1];
                int i = free.get(rnd.nextInt(free.size())), x0 = i % N, z0 = i / N;
                if (use[at(x0, z0)] != FREE || use[at(x0 + w - 1, z0 + d - 1)] != FREE || use[at(x0 + w - 1, z0)] != FREE || use[at(x0, z0 + d - 1)] != FREE) continue;
                boolean ok = true;
                for (int x = x0; x < x0 + w && ok; x++) for (int z = z0; z < z0 + d; z++) if (use[at(x, z)] != FREE) { ok = false; break; }
                if (!ok) continue;
                double touch = 0;
                int[] sides = new int[4];
                for (int x = x0; x < x0 + w; x++) { if (street(x, z0 - 1)) sides[3]++; if (street(x, z0 + d)) sides[2]++; if (use[at(x, z0 - 1)] == HOUSE) touch++; if (use[at(x, z0 + d)] == HOUSE) touch++; }
                for (int z = z0; z < z0 + d; z++) { if (street(x0 - 1, z)) sides[1]++; if (street(x0 + w, z)) sides[0]++; if (use[at(x0 - 1, z)] == HOUSE) touch++; if (use[at(x0 + w, z)] == HOUSE) touch++; }
                int side = 0;
                for (int k = 1; k < 4; k++) if (sides[k] > sides[side]) side = k;
                double score = touch + sides[side] * 2.0 + rnd.nextDouble();
                if (score > most) {
                    most = score;
                    best = new H();
                    best.x0 = x0; best.z0 = z0; best.x1 = x0 + w - 1; best.z1 = z0 + d - 1;
                    best.side = sides[side] >= 2 ? side : -1;
                }
            }
            if (best == null) break;
            settle(best);
        }
    }

    private void settle(H h) {
        float low = 99, high = -99, sum = 0;
        int n = 0;
        for (int x = h.x0 - 1; x <= h.x1 + 1; x++) for (int z = h.z0 - 1; z <= h.z1 + 1; z++) {
            boolean in = x >= h.x0 && x <= h.x1 && z >= h.z0 && z <= h.z1;
            float g = ground[at(x, z)];
            low = Math.min(low, g);
            high = Math.max(high, g);
            if (!in && h.side >= 0 && street(x, z) && (h.side == 0 && x > h.x1 || h.side == 1 && x < h.x0 || h.side == 2 && z > h.z1 || h.side == 3 && z < h.z0)) { sum += g; n++; }
        }
        h.floor = n > 0 ? Math.round(sum / n) : Math.round((low + high) / 2) + 1;
        h.first = h.side;
        entrance(h);
        h.base = h.floor;
        while (h.base - low >= 3.5) h.base -= 4;
        int small = Math.min(h.x1 - h.x0, h.z1 - h.z0) + 1, big = Math.max(h.x1 - h.x0, h.z1 - h.z0) + 1;
        int storeys = small == 3 ? 1 : small <= 5 && chance(0.14) ? 4 : chance(0.3) ? 3 : 2;
        while (h.floor + storeys * 4 < high + 4) storeys++;
        h.top = h.floor + storeys * 4;
        h.alongX = h.x1 - h.x0 > h.z1 - h.z0 || h.x1 - h.x0 == h.z1 - h.z0 && rnd.nextBoolean();
        if (big - small <= 1 && chance(0.4)) h.alongX = !h.alongX;
        h.style = chance(0.07) ? 9 : rnd.nextInt(9);
        h.roof = rnd.nextInt(5);
        for (int x = h.x0; x <= h.x1; x++) for (int z = h.z0; z <= h.z1; z++) use[at(x, z)] = HOUSE;
        houses.add(h);
    }

    /** Finds the place for the door: a street before it to walk up on, and a room behind it. The floor lies as high as the street there; a house without such a place has no door. */
    private void entrance(H h) {
        int best = 999, side = -1;
        for (int k = 0; k < 4; k++) {
            Direction out = WAYS[k], r = out.getClockWise();
            boolean onX = k < 2;
            if ((onX ? h.x1 - h.x0 : h.z1 - h.z0) < 3 || (onX ? h.z1 - h.z0 : h.x1 - h.x0) < 3) continue;
            int fix = k == 0 ? h.x1 : k == 1 ? h.x0 : k == 2 ? h.z1 : h.z0, from = onX ? h.z0 : h.x0, to = onX ? h.z1 : h.x1;
            for (int t = from + 1; t < to; t++) {
                int x = (onX ? fix : t) + out.getStepX(), z = (onX ? t : fix) + out.getStepZ();
                if (!street(x, z) || !street(x + out.getStepX(), z + out.getStepZ())) continue;
                int here = top(x, z), beside = 0;
                if (Math.abs(top(x + out.getStepX(), z + out.getStepZ()) - here) > 1) continue;
                for (int s = -1; s <= 1; s += 2) if (street(x + s * r.getStepX(), z + s * r.getStepZ()) && Math.abs(top(x + s * r.getStepX(), z + s * r.getStepZ()) - here) <= 1) beside++;
                // on the side it was laid out for if that can be, on level ground, and near the middle of the wall
                int bad = (k == h.side ? 0 : 40) + (2 - beside) * 12 + Math.abs(here - h.floor) * 6 + (int) (4 * hash(x, z, 150)) + (Math.min(t - from, to - t) == 1 ? 3 : 0);
                if (bad < best) { best = bad; side = k; h.door = t; }
            }
        }
        h.side = side;
        if (side < 0) return;
        Direction out = WAYS[side];
        h.floor = top((side == 0 ? h.x1 : side == 1 ? h.x0 : h.door) + out.getStepX(), (side == 2 ? h.z1 : side == 3 ? h.z0 : h.door) + out.getStepZ());
    }

    /** The topmost whole block of the ground here. */
    private int top(int x, int z) { return (int) Math.floor(ground[at(x, z)] + 0.25); }

    /** The plaster of a house: one tone for each, crumbled down to the stone here and there. */
    BlockState plaster(H h, int x, int y, int z) {
        double worn = noise((x + z) / 3.0, y / 3.0, 5 + h.x0);
        if (worn > 0.96 - Math.max(0, 0.12 - 0.05 * (y - h.floor))) return (hash(x * 7 + y, z, 3) < 0.5 ? Blocks.ANDESITE : Blocks.STONE_BRICKS).defaultBlockState();
        double tone = noise((x + z) / 4.0, y / 4.0, 9 + h.z0);
        Block b = switch (h.style) {
            case 0, 1 -> tone < 0.78 ? Blocks.SMOOTH_SANDSTONE : Blocks.CALCITE;
            case 2, 3, 4 -> Blocks.SMOOTH_QUARTZ;
            case 5, 6 -> tone < 0.75 ? Blocks.CALCITE : Blocks.SMOOTH_QUARTZ;
            case 7, 8 -> Blocks.MUSHROOM_STEM;
            default -> tone < 0.6 ? Blocks.STONE_BRICKS : Blocks.ANDESITE;
        };
        return b.defaultBlockState();
    }

    static BlockState masonry(int x, int y, int z) {
        double t = hash(x + y * 57, z - y * 13, 21);
        return (t < 0.62 ? Blocks.STONE_BRICKS : t < 0.8 ? Blocks.ANDESITE : t < 0.86 ? Blocks.COBBLESTONE : t < 0.92 ? Blocks.STONE : t < 0.96 ? Blocks.MOSSY_STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS).defaultBlockState();
    }

    private boolean timbered(H h) { return h.style == 3 || h.style == 5; }

    private void walls(H h) {
        for (int x = h.x0; x <= h.x1; x++) for (int z = h.z0; z <= h.z1; z++) {
            boolean ex = x == h.x0 || x == h.x1, ez = z == h.z0 || z == h.z1;
            for (int y = Math.max(LOW, h.base - 3); y <= h.base; y++) set(x, y, z, masonry(x, y, z));
            for (int y = h.base + 1; y <= h.top; y++) {
                boolean deck = (y - h.floor) % 4 == 0;
                if (!ex && !ez) { set(x, y, z, deck ? Blocks.SPRUCE_PLANKS.defaultBlockState() : AIR); continue; }
                if (y <= h.floor || (y == h.floor + 1 && hash(x, z, 4) < 0.8)) { set(x, y, z, masonry(x, y, z)); continue; }
                if (timbered(h) && y > h.floor + 4) {
                    boolean post = ex && ez || (ex ? (z - h.z0) % 3 == 0 : (x - h.x0) % 3 == 0);
                    if (ex && ez) { set(x, y, z, Blocks.STRIPPED_DARK_OAK_LOG); continue; }
                    if (deck || y == h.top) { set(x, y, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, ex ? Direction.Axis.Z : Direction.Axis.X)); continue; }
                    if (post) { set(x, y, z, Blocks.STRIPPED_DARK_OAK_LOG); continue; }
                    set(x, y, z, h.style == 3 ? Blocks.SMOOTH_QUARTZ : Blocks.SMOOTH_SANDSTONE);
                    continue;
                }
                // dressed stones up the corners, long and short in turn
                boolean corner = ex && ez && ((y & 1) == 0 || h.style != 7) || h.style < 7 && Math.min(h.x1 - h.x0, h.z1 - h.z0) >= 6 && (y & 1) == 0 && ((ex && (z == h.z0 + 1 || z == h.z1 - 1)) || (ez && (x == h.x0 + 1 || x == h.x1 - 1)));
                set(x, y, z, corner && hash(x + z, y, 8) < 0.9 ? masonry(x, y, z) : plaster(h, x, y, z));
            }
        }
    }

    private static final Block[][] SLATE = {
            {Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_SLAB},
            {Blocks.TUFF_BRICK_STAIRS, Blocks.TUFF_BRICKS, Blocks.TUFF_BRICK_SLAB},
            {Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_SLAB},
            {Blocks.COBBLED_DEEPSLATE_STAIRS, Blocks.COBBLED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE_SLAB},
            {Blocks.POLISHED_TUFF_STAIRS, Blocks.POLISHED_TUFF, Blocks.POLISHED_TUFF_SLAB}};

    private void roof(H h) {
        int a0 = h.alongX ? h.z0 : h.x0, a1 = h.alongX ? h.z1 : h.x1, b0 = h.alongX ? h.x0 : h.z0, b1 = h.alongX ? h.x1 : h.z1;
        int span = a1 - a0 + 1, y0 = h.top;
        Direction up = h.alongX ? Direction.SOUTH : Direction.EAST;
        for (int k = 0; k <= (span + 1) / 2; k++) {
            int lo = a0 - 1 + k, hi = a1 + 1 - k, y = y0 + k;
            for (int b = b0 - 1; b <= b1 + 1; b++) {
                boolean edge = b < b0 || b > b1;
                Block[] s = SLATE[hash(b * 3 + k, lo, 17) < 0.86 ? h.roof : (h.roof + 1) % SLATE.length];
                if (lo > hi) continue;
                if (lo == hi) { put(h, lo, y, b, s[2].defaultBlockState(), edge); continue; }
                put(h, lo, y, b, s[0].defaultBlockState().setValue(StairBlock.FACING, up), edge || k == 0);
                put(h, hi, y, b, s[0].defaultBlockState().setValue(StairBlock.FACING, up.getOpposite()), edge || k == 0);
                if (!edge) for (int a = lo + 1; a < hi; a++) {
                    int x = h.alongX ? b : a, z = h.alongX ? a : b;
                    if (b == b0 || b == b1) set(x, y, z, timbered(h) && (a - a0) % 3 == 0 ? Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState() : plaster(h, x, y, z));
                    else if (k == 0) set(x, y, z, Blocks.SPRUCE_PLANKS);
                    else set(x, y, z, AIR);
                }
            }
        }
        // a chimney beside the ridge
        if (chance(0.75)) {
            int b = chance(0.5) ? b0 + 1 : b1 - 1, a = a0 + 1 + rnd.nextInt(Math.max(1, span - 2)), peak = y0 + (span + 1) / 2 + 1 + rnd.nextInt(2);
            int x = h.alongX ? b : a, z = h.alongX ? a : b;
            for (int y = y0; y <= peak; y++) set(x, y, z, y > peak - 1 ? masonry(x, y, z) : (h.style < 5 ? Blocks.SMOOTH_SANDSTONE : Blocks.CALCITE).defaultBlockState());
            if (chance(0.3)) set(x, peak + 1, z, Blocks.CAMPFIRE);
            else set(x, peak + 1, z, Blocks.STONE_BRICK_WALL);
        }
    }

    private void put(H h, int a, int y, int b, BlockState s, boolean gently) {
        int x = h.alongX ? b : a, z = h.alongX ? a : b;
        if (gently && !open(x, y, z)) return;
        set(x, y, z, s);
    }

    private static final Direction[] WAYS = {Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};

    private void openings(H h) {
        boolean shutters = h.style % 2 == 0;
        Block shut = one(Blocks.SPRUCE_TRAPDOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.OAK_TRAPDOOR);
        for (int side = 0; side < 4; side++) {
            Direction out = WAYS[side];
            boolean onX = side < 2;
            int fix = side == 0 ? h.x1 : side == 1 ? h.x0 : side == 2 ? h.z1 : h.z0, from = onX ? h.z0 : h.x0, to = onX ? h.z1 : h.x1, len = to - from + 1;
            if (side == h.first) rnd.nextInt(Math.max(1, len - 2));
            int door = side == h.side ? h.door : -99;
            if (door > 0) {
                int x = onX ? fix : door, z = onX ? door : fix;
                door(h, x, z, out);
            }
            int gap = len >= 8 ? 3 : 2, first = from + (len <= 5 ? len / 2 : len % gap == 0 ? 1 : 2);
            for (int f = h.base; f + 4 <= h.top; f += 4) for (int t = first; t < to; t += gap + 1) {
                if (f == h.floor && Math.abs(t - door) < 2 || hash(t, f + side * 7, h.x0 + h.z0) < 0.16) continue;
                int x = onX ? fix : t, z = onX ? t : fix, ox = x + out.getStepX(), oz = z + out.getStepZ();
                if (!open(ox, f + 2, oz) || !open(ox, f + 3, oz) || ground[at(ox, oz)] > f + 1.6) continue;
                boolean tall = hash(h.x0, h.z0, 31) < 0.6;
                BlockState pane = Blocks.GLASS_PANE.defaultBlockState();
                set(x, f + 2, z, pane);
                if (tall) set(x, f + 3, z, pane);
                int top = tall ? 3 : 2;
                Direction right = out.getClockWise();
                if (!timbered(h) || f < h.floor + 4) for (int s = -1; s <= 1; s += 2) for (int y = 2; y <= top; y++) if (t + 1 <= to && t - 1 >= from)
                    if (hash(h.x1, h.z1, 12) < 0.3) set(x + right.getStepX() * s, f + y, z + right.getStepZ() * s, masonry(x + s, f + y, z));
                if (shutters && f > h.floor) for (int s = -1; s <= 1; s += 2) for (int y = 2; y <= top; y++) {
                    int sx = ox + right.getStepX() * s, sz = oz + right.getStepZ() * s;
                    if (open(sx, f + y, sz)) set(sx, f + y, sz, shut.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, out));
                }
                else if (chance(0.22) && f > h.floor && open(ox, f + 1, oz)) {
                    set(ox, f + 1, oz, Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP).setValue(TrapDoorBlock.FACING, out));
                }
            }
        }
        // a lamp on every floor, for the windows at night
        for (int f = h.base; f + 4 <= h.top; f += 4) set((h.x0 + h.x1) / 2, f + 3, (h.z0 + h.z1) / 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    /** Cellars, garrets without a stair and houses that are locked up can still be looked into through their windows: old things are kept there. */
    private void lumber(H h) {
        boolean open = h.side >= 0;
        int flights = 0;
        for (KalhnRooms q : rooms) if (q.h == h) flights = q.flights;
        for (Atelier a : ateliers) if (a.h == h) flights = (h.top - h.floor) / 4 - 1;
        for (int f = h.base; f + 4 <= h.top; f += 4) {
            if (open && f >= h.floor && f <= h.floor + 4 * flights) continue;
            int kind = (int) (4 * hash(h.x0 + f, h.z0, 160));
            for (int x = h.x0 + 1; x < h.x1; x++) for (int z = h.z0 + 1; z < h.z1; z++) {
                Direction to = x == h.x0 + 1 ? Direction.EAST : x == h.x1 - 1 ? Direction.WEST : z == h.z0 + 1 ? Direction.SOUTH : z == h.z1 - 1 ? Direction.NORTH : null;
                // little rooms are full of it
                double p = hash(x, z + f, 161) * ((h.x1 - h.x0 - 1) * (h.z1 - h.z0 - 1) <= 8 ? 0.7 : 1);
                if (!open(x, f + 1, z) || to == null || p > 0.72) continue;
                BlockState barrel = hash(x + f, z, 162) < 0.25 ? Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, to) : Blocks.SPRUCE_PLANKS.defaultBlockState(), log = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, to.getAxis());
                boolean glass = get(x - to.getStepX(), f + 2, z - to.getStepZ()).getBlock() instanceof IronBarsBlock;
                BlockState low = switch (kind) {
                    case 0 -> p < 0.45 ? barrel : Blocks.HAY_BLOCK.defaultBlockState();
                    case 1 -> p < 0.5 ? Blocks.BOOKSHELF.defaultBlockState() : barrel;
                    case 2 -> p < 0.4 ? log : barrel;
                    default -> p < 0.3 ? Blocks.CRAFTING_TABLE.defaultBlockState() : p < 0.45 ? Blocks.COMPOSTER.defaultBlockState() : barrel;
                };
                set(x, f + 1, z, low);
                if (!glass && open(x, f + 2, z)) set(x, f + 2, z, p < 0.2 ? barrel : p < 0.4 ? kind == 1 ? Blocks.BOOKSHELF.defaultBlockState() : low : p < 0.5 ? Blocks.POTTED_FERN.defaultBlockState() : AIR);
            }
        }
    }

    private H shop;

    /** How many windows of the town have nothing but a wall before them. */
    public int blind() {
        int n = blind(shop, false);
        for (H h : houses) n += blind(h, false);
        return n;
    }

    private boolean wall(int x, int y, int z) {
        BlockState s = get(x, y, z);
        return s != null && !(s.getBlock() instanceof LeavesBlock) && s.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO);
    }

    /** The windows of a house, each a column of panes, with a wall within two blocks before all of it; {@code close} makes them wall. */
    private int blind(H h, boolean close) {
        int n = 0;
        for (Direction out : WAYS) {
            boolean onX = out.getStepX() != 0;
            int fix = onX ? out.getStepX() > 0 ? h.x1 : h.x0 : out.getStepZ() > 0 ? h.z1 : h.z0;
            for (int t = onX ? h.z0 : h.x0; t <= (onX ? h.z1 : h.x1); t++) for (int y = h.base; y < HIGH - 1; y++) {
                int x = onX ? fix : t, z = onX ? t : fix, foot = y;
                boolean open = false;
                for (; y < HIGH - 1 && get(x, y, z) != null && get(x, y, z).getBlock() instanceof IronBarsBlock; y++)
                    open |= !wall(x + out.getStepX(), y, z + out.getStepZ()) && !wall(x + 2 * out.getStepX(), y, z + 2 * out.getStepZ());
                if (y == foot || open) continue;
                n++;
                if (!close) continue;
                Direction r = out.getClockWise();
                for (int q = foot; q < y; q++) {
                    set(x, q, z, plaster(h, x, q, z));
                    // its shutters go too
                    for (int s = -1; s <= 1; s += 2) {
                        int sx = x + out.getStepX() + s * r.getStepX(), sz = z + out.getStepZ() + s * r.getStepZ();
                        BlockState b = get(sx, q, sz);
                        if (b != null && b.getBlock() instanceof TrapDoorBlock) set(sx, q, sz, AIR);
                    }
                }
                BlockState sill = get(x + out.getStepX(), foot - 1, z + out.getStepZ());
                if (sill != null && (sill.getBlock() instanceof TrapDoorBlock || sill.getBlock() instanceof LeavesBlock)) set(x + out.getStepX(), foot - 1, z + out.getStepZ(), AIR);
            }
        }
        return n;
    }

    private boolean holds(int x, int y, int z) {
        BlockState s = get(x, y, z);
        return s != null && (s.getBlock() instanceof IronBarsBlock || s.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO));
    }

    /** What stands out from a wall: a course of stone or the ends of the beams where a floor is, sills, and timber in a wide gable. */
    private void relief(H h) {
        int long0 = Math.max(h.x1 - h.x0, h.z1 - h.z0) + 1;
        if (long0 < 5) return;
        boolean stone = h.style % 3 != 1;
        for (int side = 0; side < 4; side++) {
            Direction out = WAYS[side], right = out.getClockWise();
            boolean onX = side < 2, gable = h.alongX == onX;
            int fix = side == 0 ? h.x1 : side == 1 ? h.x0 : side == 2 ? h.z1 : h.z0, from = onX ? h.z0 : h.x0, to = onX ? h.z1 : h.x1;
            for (int f = h.floor + 4; f <= h.top; f += 4) {
                if (f == h.top && !gable) continue;
                boolean course = stone == (f == h.floor + 4 || f == h.top && h.top == h.floor + 8);
                for (int t = from; t <= to; t++) {
                    int x = (onX ? fix : t) + out.getStepX(), z = (onX ? t : fix) + out.getStepZ();
                    // not into the lamps, the trees or a neighbour, and high enough over the street for any hat
                    if (!open(x, f, z) || !open(x, f - 1, z) || use[at(x, z)] == HOUSE || ground[at(x, z)] > f - 3.2) continue;
                    if (course) set(x, f, z, (h.style == 9 || h.style < 2 ? Blocks.ANDESITE_STAIRS : Blocks.STONE_BRICK_STAIRS).defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, out.getOpposite()));
                    else if ((t - from) % 2 == 0) set(x, f, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, out.getAxis()));
                    else set(x, f, z, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
                }
            }
            // sills under the windows of the upper floors, here and there with flowers on them
            for (int f = h.floor + 4; f + 4 <= h.top; f += 4) for (int t = from; t <= to; t++) {
                int x = onX ? fix : t, z = onX ? t : fix, a = x + out.getStepX(), b = z + out.getStepZ();
                if (!(get(x, f + 2, z).getBlock() instanceof IronBarsBlock) || !open(a, f + 1, b)) continue;
                if (hash(x + f, z, 141) < 0.3 && open(a, f + 2, b)) {
                    set(a, f + 1, b, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
                    if (hash(x, z + f, 142) < 0.5) set(a, f + 1, b, Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
                    if (open(a, f, b)) set(a, f, b, Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP).setValue(TrapDoorBlock.FACING, out));
                } else set(a, f + 1, b, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, out.getOpposite()));
            }
            // a post up a wide gable, a tie beam across it, and a small round window over that
            int span = to - from + 1;
            if (!gable || span < 6 || timbered(h)) continue;
            int rise = (span + 1) / 2, tie = h.top + Math.max(2, rise / 2 - 1);
            for (int t = from; t <= to; t++) for (int y = h.top + 1; y < h.top + rise; y++) {
                if (Math.min(t - from, to - t) < y - h.top) continue;
                boolean post = t == (from + to) / 2 || span % 2 == 0 && t == (from + to) / 2 + 1;
                int x = onX ? fix : t, z = onX ? t : fix;
                if (y == tie) set(x, y, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, right.getAxis()));
                else if (post && y < tie) set(x, y, z, Blocks.STRIPPED_DARK_OAK_LOG);
                else if (post && y == tie + 1 && rise > 4) set(x, y, z, Blocks.GLASS_PANE);
            }
        }
    }

    private void door(H h, int x, int z, Direction out) {
        Block d = one(Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_DOOR, Blocks.OAK_DOOR);
        BlockState s = d.defaultBlockState().setValue(DoorBlock.FACING, out.getOpposite());
        int f = h.floor;
        h.doorX = x;
        h.doorZ = z;
        set(x, f + 1, z, s);
        set(x, f + 2, z, s.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        Direction r = out.getClockWise();
        for (int k = -1; k <= 1; k++) for (int y = 1; y <= 3; y++) if (k != 0 || y == 3) {
            int wx = x + r.getStepX() * k, wz = z + r.getStepZ() * k;
            if (wx >= h.x0 && wx <= h.x1 && wz >= h.z0 && wz <= h.z1) set(wx, f + y, wz, y == 3 && k == 0 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
        }
        int ox = x + out.getStepX(), oz = z + out.getStepZ();
        for (int y = f + 1; y <= f + 3; y++) if (street(ox, oz)) set(ox, y, oz, AIR);
        if (ground[at(ox, oz)] < f - 0.4) for (int y = (int) ground[at(ox, oz)]; y <= f; y++) set(ox, y, oz, y == f ? Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, out.getOpposite()) : masonry(ox, y, oz));
        int lx = ox + r.getStepX(), lz = oz + r.getStepZ();
        if (chance(0.6) && open(lx, f + 3, lz) && open(lx, f + 4, lz) && top(lx, lz) <= f) { set(lx, f + 4, lz, Blocks.SPRUCE_FENCE); set(lx, f + 3, lz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true)); }
    }

    // ------------------------------------------------------------------------------------------------ rooms

    private static final Block[] BEDS = {Blocks.WHITE_BED, Blocks.LIGHT_BLUE_BED, Blocks.CYAN_BED, Blocks.GREEN_BED, Blocks.BROWN_BED, Blocks.PURPLE_BED, Blocks.YELLOW_BED, Blocks.RED_BED};

    /**
     * A manor of a teacher, if this house will do for one: below a long table with stools on both sides, the slate on the end
     * wall, a hearth and books; a stair along the other end, and the beds upstairs.
     */
    private boolean atelier(H h) {
        int w = h.x1 - h.x0 - 1, d = h.z1 - h.z0 - 1, y = h.floor + 1;
        boolean x = w > d;
        int L = Math.max(w, d), S = Math.min(w, d), at = x ? h.doorX - h.x0 - 1 : h.doorZ - h.z0 - 1;
        // the door is in a long wall, clear of the stair
        if (L < 9 || S < 6 || h.top - h.floor < 8 || (h.side < 2) == x) return false;
        for (Atelier o : ateliers) if (Math.hypot(o.h.x0 - h.x0, o.h.z0 - h.z0) < 14) return false;
        boolean turn = at < L / 2;
        class In {
            int px(int i, int j) { return x ? h.x0 + 1 + (turn ? L - 1 - i : i) : h.x0 + 1 + j; }
            int pz(int i, int j) { return x ? h.z0 + 1 + j : h.z0 + 1 + (turn ? L - 1 - i : i); }
            void put(int i, int up, int j, BlockState s) { set(px(i, j), y + up, pz(i, j), s); }
            boolean free(int i, int up, int j) { return open(px(i, j), y + up, pz(i, j)); }
        }
        In in = new In();
        int door = turn ? L - 1 - at : at;
        // door is now in the half away from the slate, 1 or more off the stair
        if (door >= L - 1) return false;
        Direction on = x ? (turn ? Direction.WEST : Direction.EAST) : turn ? Direction.NORTH : Direction.SOUTH, over = x ? Direction.SOUTH : Direction.EAST;
        boolean near = h.side == (x ? 3 : 1);
        for (int i = 0; i < L; i++) for (int j = 0; j < S; j++) for (int up = 0; up < 7; up++) if (up != 3) in.put(i, up, j, AIR);
        for (int i = 0; i < L; i++) for (int j = 0; j < S; j++) in.put(i, -1, j, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        // the slate, three wide and two high
        var slate = com.fimkov.witchsatelier.registry.ModBlocks.SLATE_BOARD.get();
        for (int k = 0; k < 3; k++) for (int up = 1; up < 3; up++) {
            var s = slate.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, on);
            // left as one looks at it from the class
            boolean low = k == 0, high = k == 2, flip = on.getClockWise() == over;
            s = s.setValue(com.fimkov.witchsatelier.block.SlateBoardBlock.LEFT, flip ? !high : !low).setValue(com.fimkov.witchsatelier.block.SlateBoardBlock.RIGHT, flip ? !low : !high)
                    .setValue(com.fimkov.witchsatelier.block.SlateBoardBlock.UP, up == 1).setValue(com.fimkov.witchsatelier.block.SlateBoardBlock.DOWN, up == 2);
            in.put(0, up, 1 + k + (S > 6 ? 1 : 0), s);
        }
        int mid = 2 + (S > 6 ? 1 : 0);
        List<int[]> seats = new ArrayList<>();
        var table = com.fimkov.witchsatelier.registry.ModBlocks.ATELIER_TABLE.get().defaultBlockState();
        for (int i = 3; i < 6; i++) for (int j = 0; j < 2; j++) {
            BlockState t = table;
            for (Direction q : WAYS) {
                int a = i + (q == on ? 1 : q == on.getOpposite() ? -1 : 0), c = j + (q == over ? 1 : q == over.getOpposite() ? -1 : 0);
                t = t.setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(q), a >= 3 && a < 6 && c >= 0 && c < 2);
            }
            in.put(i, 0, mid + j, t);
            int s = j == 0 ? mid - 1 : mid + 2;
            in.put(i, 0, s, com.fimkov.witchsatelier.registry.ModBlocks.STOOL.get().defaultBlockState());
            seats.add(new int[]{in.px(i, s), in.pz(i, s), (int) (j == 0 ? over : over.getOpposite()).toYRot()});
        }
        // the lamp over the table, its light kept clear of the heads
        for (int k = 0; k < 2; k++) in.put(3 + 2 * k, 2, mid, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        // books, hearth and wares along both walls, where neither the door nor a window is
        for (int side = 0; side < 2; side++) for (int i = 0; i < L - 1; i++) {
            int j = side == 0 ? 0 : S - 1;
            Direction out = side == 0 ? over : over.getOpposite();
            if ((side == 0) == near && Math.abs(i - door) < 2 || j == mid - 1 || j == mid + 2 || (side == 0 ? mid - 1 : S - mid - 3) < 1) continue;
            // behind the stools there must be a way
            if (i > 1 && i < 7) continue;
            in.put(i, 0, j, i % 2 == 0 ? Blocks.BOOKSHELF.defaultBlockState() : Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
            in.put(i, 1, j, i % 2 == 0 ? Blocks.BOOKSHELF.defaultBlockState() : ware());
        }
        // the stair up along the far end, and a rail round the opening
        for (int n = 0; n < 4; n++) {
            in.put(L - 1, n, 1 + n, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, over));
            for (int up = 0; up < n; up++) in.put(L - 1, up, 1 + n, up == n - 1 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : Blocks.BOOKSHELF.defaultBlockState());
            if (n < 3) in.put(L - 1, 3, 1 + n, AIR);
            in.put(L - 2, 4, 1 + n, n == 3 ? AIR : Blocks.SPRUCE_FENCE.defaultBlockState());
        }
        for (int n = 0; n < 3; n++) {
            boolean more = n < 2;
            in.put(L - 2, 4, 1 + n, Blocks.SPRUCE_FENCE.defaultBlockState().setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(over), more).setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(over.getOpposite()), n > 0));
        }
        // upstairs a bed for the teacher and one for each pupil who lives here
        int[][] beds = {{0, 0}, {0, 2}, {0, 4}, {4, 0}};
        for (int[] b : beds) {
            BlockState s = one(BEDS).defaultBlockState().setValue(BedBlock.FACING, on.getOpposite());
            in.put(b[0], 4, b[1], s.setValue(BedBlock.PART, BedPart.HEAD));
            in.put(b[0] + 1, 4, b[1], s.setValue(BedBlock.PART, BedPart.FOOT));
            h.beds.add(new int[]{in.px(b[0], b[1]), in.pz(b[0], b[1]), on.getStepX(), on.getStepZ(), 4});
        }
        for (int j : new int[]{1, 3}) { in.put(0, 4, j, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP)); in.put(0, 5, j, j == 1 ? Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true) : ware()); }
        in.put(4, 4, S - 1, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, over.getOpposite()));
        in.put(3, 6, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        for (int i = 2; i < 5; i++) for (int j = 1; j < 4; j++) in.put(i, 4, j, Blocks.RED_CARPET.defaultBlockState());
        // and a corner to sit in of an evening: a fire, a chair before it, books and a desk
        int fire = -1, least = 9;
        boolean[] glazed = new boolean[L];
        for (int i = 0; i < L; i++) glazed[i] = get(in.px(i, S), y + 5, in.pz(i, S)).getBlock() instanceof IronBarsBlock;
        for (int i = 4; i <= L - 4; i++) {
            int n = (glazed[i - 1] ? 1 : 0) + (glazed[i + 1] ? 1 : 0);
            if (!glazed[i] && n < least) { least = n; fire = i; }
        }
        var desk = com.fimkov.witchsatelier.registry.ModBlocks.HOUSE_TABLE.get().defaultBlockState();
        if (fire > 0) {
            for (int q = -1; q < 2; q++) {
                in.put(fire + q, 4, S - 1, q == 0 ? Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, over.getOpposite()) : Blocks.BRICKS.defaultBlockState());
                in.put(fire + q, 3, S - 1, Blocks.STONE_BRICKS.defaultBlockState());
                // low under a window
                if (glazed[fire + q]) { in.put(fire + q, 5, S - 1, Blocks.POTTED_FERN.defaultBlockState()); continue; }
                in.put(fire + q, 5, S - 1, Blocks.BRICKS.defaultBlockState());
                in.put(fire + q, 6, S - 1, q == 0 ? Blocks.BRICKS.defaultBlockState() : q < 0 ? Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true) : Blocks.POTTED_BLUE_ORCHID.defaultBlockState());
            }
            in.put(fire, 4, S - 3, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, over.getOpposite()));
            in.put(fire + 1, 4, S - 3, desk);
            in.put(fire + 1, 5, S - 3, com.fimkov.witchsatelier.registry.ModBlocks.INKWELL.get().defaultBlockState());
        }
        for (int i = 6; i < L - 2; i++) {
            if (get(in.px(i, 0), y + 4, in.pz(i, 0)).getBlock() instanceof BedBlock) continue;
            boolean glass = get(in.px(i, -1), y + 5, in.pz(i, -1)).getBlock() instanceof IronBarsBlock;
            in.put(i, 4, 0, i % 2 == 0 ? Blocks.BOOKSHELF.defaultBlockState() : Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, over));
            in.put(i, 5, 0, glass || i % 2 == 1 ? Blocks.POTTED_FERN.defaultBlockState() : Blocks.BOOKSHELF.defaultBlockState());
        }
        if (h.top - h.floor >= 12) { in.put(L - 2, 4, 1, AIR); manors.add(new KalhnRooms(this, h, over, on, L, S)); }
        ateliers.add(new Atelier(h, new int[]{in.px(1, mid), in.pz(1, mid)}, on.toYRot(), seats));
        return true;
    }

    // ------------------------------------------------------------------------------------------------ ground, wall, sea

    private BlockState paving(int x, int z) {
        double t = hash(x, z, 40), patch = noise(x / 5.0, z / 5.0, 41);
        if (patch > 0.8 && t < 0.35) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        return (t < 0.3 ? Blocks.ANDESITE : t < 0.55 ? Blocks.STONE : t < 0.62 ? Blocks.COBBLESTONE : t < 0.78 ? Blocks.POLISHED_ANDESITE : t < 0.9 ? Blocks.SMOOTH_STONE : Blocks.STONE_BRICKS).defaultBlockState();
    }

    private void earth() {
        for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) {
            int i = at(x, z);
            byte u = use[i];
            if (u == SEA) {
                // rocks about the foot of the wall
                double out = rr[i] - RIM - 3, high = 2.6 - out * 0.75 + (noise(x / 4.0, z / 4.0, 50) - 0.5) * 7;
                if (out < 11) for (int y = LOW; y <= Math.min(high, 3); y++) set(x, y, z, hash(x + y, z, 51) < 0.45 ? Blocks.STONE : hash(x, z + y, 52) < 0.6 ? Blocks.ANDESITE : y <= 1 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE);
                continue;
            }
            float g = ground[i];
            int top = (int) Math.floor(g + 0.25);
            for (int y = LOW; y < top; y++) set(x, y, z, y > top - 9 ? masonry(x, y, z) : Blocks.STONE.defaultBlockState());
            if (u == STREET || u == MARKET || u == TOWER) {
                set(x, top, z, paving(x, z));
                Direction down = null;
                for (Direction d : WAYS) {
                    int j = at(x + d.getStepX(), z + d.getStepZ());
                    if ((use[j] == STREET || use[j] == MARKET) && Math.floor(ground[j] + 0.25) < top) down = d;
                }
                if (down != null && g - top < 0.25) set(x, top, z, (hash(x, z, 45) < 0.7 ? Blocks.STONE_BRICK_STAIRS : Blocks.ANDESITE_STAIRS).defaultBlockState().setValue(StairBlock.FACING, down.getOpposite()));
                if (g - top >= 0.25) set(x, top + 1, z, (hash(x, z, 44) < 0.5 ? Blocks.STONE_BRICK_SLAB : Blocks.ANDESITE_SLAB).defaultBlockState());
            } else set(x, top, z, masonry(x, top, z));
        }
    }

    private BlockState rampart(int x, int y, int z) {
        double t = hash(x + y * 19, z + y * 7, 60);
        if (y < 3 && t < 0.35) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        double a = Math.atan2(z - C, x - C) * 14, patch = noise(a, y / 5.0, 61);
        if (patch > 0.74) return (t < 0.7 ? Blocks.STONE_BRICKS : Blocks.ANDESITE).defaultBlockState();
        return (patch < 0.16 ? t < 0.8 ? Blocks.SMOOTH_SANDSTONE : Blocks.CALCITE : t < 0.84 ? Blocks.CALCITE : Blocks.POLISHED_DIORITE).defaultBlockState();
    }

    private void seaWall() {
        int top = 11;
        for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) if (use[at(x, z)] == WALL) {
            double q = rr[at(x, z)] - RIM;
            for (int y = LOW; y <= top; y++) set(x, y, z, rampart(x, y, z));
            if (q > 2.1) {
                double a = Math.atan2(z - C, x - C) * RIM;
                boolean merlon = Math.floorMod((int) Math.floor(a), 4) < 2;
                set(x, top + 1, z, rampart(x, top + 1, z));
                if (merlon) set(x, top + 2, z, rampart(x, top + 2, z));
            }
        }
        // round bastions with slate caps
        for (int k = 0; k < 11; k++) {
            double a = Math.PI / 2 + (k + 0.5) * 2 * Math.PI / 11 + (rnd.nextDouble() - 0.5) * 0.2;
            double r = 60;
            while (r < 110 && rr[at((int) (C + Math.cos(a) * r), (int) (C + Math.sin(a) * r))] < RIM + 1.6) r += 0.5;
            bastion(C + Math.cos(a) * r, C + Math.sin(a) * r, 4.6 + rnd.nextDouble() * 1.2, 15 + rnd.nextInt(5), chance(0.6));
        }
    }

    private void bastion(double cx, double cz, double rad, int top, boolean capped) {
        for (int x = (int) (cx - rad - 2); x <= cx + rad + 2; x++) for (int z = (int) (cz - rad - 2); z <= cz + rad + 2; z++) {
            double d = Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
            for (int y = LOW; y <= top; y++) if (d < rad + Math.max(0, 1.5 - y * 0.25) * 0.8) set(x, y, z, rampart(x, y, z));
            if (d < rad + 0.9 && d >= rad - 1) { set(x, top + 1, z, rampart(x, top, z)); if (Math.floorMod((int) (Math.atan2(z + 0.5 - cz, x + 0.5 - cx) * rad), 3) != 0 || capped) set(x, top + 2, z, rampart(x, top, z)); }
            if (capped) cone(x, z, d, rad + 1.4, top + 3, 1.25);
        }
    }

    /** One column of a pointed slate roof. */
    private void cone(int x, int z, double d, double rad, int y0, double steep) {
        if (d >= rad) return;
        int h = (int) ((rad - d) * steep);
        for (int y = Math.max(0, h - 2); y <= h; y++) set(x, y0 + y, z, hash(x + y, z, 70) < 0.7 ? Blocks.DEEPSLATE_TILES : Blocks.TUFF_BRICKS);
    }

    // ------------------------------------------------------------------------------------------------ the tower

    /** How far its walls stand from the middle at this height over its foot: it narrows evenly all the way up. */
    private static double girth(double up) { return 11 - 4 * Math.min(1, Math.max(0, up / 92)); }

    /** The great watchtower: a smooth pale shaft with few small windows and a domed lantern on top, as a lighthouse has. */
    private void tower() {
        int y0 = 35, high = 92;
        for (int y = y0 - 3; y <= y0 + high; y++) {
            double r = girth(y - y0) + Math.max(0, 5 - (y - y0)) * 0.3;
            for (int x = C - 15; x < C + 15; x++) for (int z = C - 15; z < C + 15; z++) {
                double dx = x + 0.5 - C, dz = z + 0.5 - C, d = Math.hypot(dx, dz);
                if (d > r) continue;
                if (d < r - 2.2) { set(x, y, z, (y - y0) % 8 == 0 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : AIR); continue; }
                double g = hash(x + y * 11, z - y * 5, 80), stain = noise(Math.atan2(dz, dx) * 4, y / 14.0, 81);
                set(x, y, z, stain > 0.86 && g < 0.4 ? Blocks.POLISHED_DIORITE : stain < 0.2 && g < 0.4 ? Blocks.SMOOTH_SANDSTONE : g < 0.95 ? Blocks.CALCITE : Blocks.POLISHED_DIORITE);
            }
            // small windows, few of them, which climb round the shaft with the stair within
            int row = Math.floorDiv(y - y0 - 5, 8), in = Math.floorMod(y - y0 - 5, 8);
            if (y > y0 + 4 && y < y0 + high - 4 && in < 2) for (int k = 0; k < 3; k++) {
                double a = row * 0.55 + k * Math.PI * 2 / 3 + 0.4;
                for (double s = r - 2.8; s <= r + 0.6; s += 0.25) {
                    int x = (int) Math.floor(C + Math.cos(a) * s), z = (int) Math.floor(C + Math.sin(a) * s);
                    if (Math.hypot(x + 0.5 - C, z + 0.5 - C) <= r) set(x, y, z, s < r - 1.4 ? Blocks.BROWN_STAINED_GLASS.defaultBlockState() : AIR);
                }
            }
        }
        // a narrow walk round the lantern, with a rail
        int g = y0 + high;
        BlockState copper = Blocks.WAXED_EXPOSED_CUT_COPPER.defaultBlockState(), rib = Blocks.WAXED_EXPOSED_COPPER.defaultBlockState();
        for (int x = C - 16; x < C + 16; x++) for (int z = C - 16; z < C + 16; z++) {
            double d = Math.hypot(x + 0.5 - C, z + 0.5 - C), a = Math.atan2(z + 0.5 - C, x + 0.5 - C);
            double off = Math.abs(a / (Math.PI / 4) - Math.round(a / (Math.PI / 4))) * Math.PI / 4 * d;
            boolean bar = off < 0.75;
            if (d < 7.9 && d > 5) set(x, g, z, Blocks.CALCITE);
            if (d < 8.7) set(x, g + 1, z, Blocks.SMOOTH_STONE);
            // the rail runs from side to side, without a gap at the corners
            if (d < 8.7 && Math.hypot(Math.abs(x + 0.5 - C) + 1, Math.abs(z + 0.5 - C) + 1) >= 8.7) set(x, g + 2, z, Blocks.IRON_BARS);
            // the lantern: glass between ribs, and a ribbed dome over it
            if (d < 5.6 && d > 4.5) for (int y = g + 2; y <= g + 7; y++) set(x, y, z, y == g + 2 ? copper : bar ? rib : Blocks.GLASS.defaultBlockState());
            if (d < 6.4 && d > 4.5) set(x, g + 8, z, rib);
            for (int y = g + 9; y <= g + 15; y++) {
                double e = Math.hypot(d, y - g - 8.5);
                if (e < 6.1 && e > 4.7) set(x, y, z, bar && d > 1.2 ? rib : copper);
            }
            // the light is over the heads of those who come up to it
            if (d < 1.8) for (int y = g + 5; y <= g + 7; y++) set(x, y, z, Blocks.SHROOMLIGHT);
            if (d < 1) for (int y = g + 2; y <= g + 4; y++) set(x, y, z, Blocks.CHISELED_STONE_BRICKS);
        }
        for (int y = g + 14; y < g + 19; y++) if (open(C, y, C) && !open(C, y - 1, C)) set(C, y, C, y < g + 16 ? rib : Blocks.LIGHTNING_ROD.defaultBlockState());
        // out onto the walk
        for (int x = C - 1; x <= C; x++) for (int z = C + 3; z < C + 6; z++) for (int y = g + 2; y <= g + 4; y++) set(x, y, z, AIR);
        // its door, down the main street
        for (int x = C - 2; x <= C + 1; x++) for (int z = C + 6; z < C + 15; z++) for (int y = y0 + 1; y <= y0 + 5; y++) if (y < y0 + 5 || x == C - 1 || x == C) if (!open(x, y, z)) set(x, y, z, AIR);
        for (int x = C - 3; x <= C + 2; x++) for (int y = y0 + 1; y <= y0 + 6; y++) for (int z = C + 12; z < C + 13; z++) if (x == C - 3 || x == C + 2 || y == y0 + 6 || y == y0 + 5 && (x == C - 2 || x == C + 1)) set(x, y, z, Blocks.STONE_BRICKS);
        for (int f = y0, k = 0; f < y0 + high; f += 8, k++) climb(f, f + 8 > y0 + high ? 5 : 8);
        for (int f = y0, k = 0; f < y0 + high; f += 8, k++) storey(f, k);
    }

    /** The twelve places round the post in the middle of the tower, going up: a corner, then two steps, and so on. */
    private static final int[][] ROUND = {{-2, -2}, {-1, -2}, {0, -2}, {1, -2}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-2, 1}, {-2, 0}, {-2, -1}};

    /** A winding stair from this floor, once round the post to the next. */
    private void climb(int f, int rise) {
        for (int y = f + 1; y <= f + rise; y++) for (int x = -1; x <= 0; x++) for (int z = -1; z <= 0; z++) set(C + x, y, C + z, Blocks.STRIPPED_DARK_OAK_LOG);
        for (int n = 1, k = 1; n <= rise; k++) {
            int[] at = ROUND[k % 12], on = ROUND[(k + 1) % 12];
            int x = C + at[0], z = C + at[1];
            // room for the head, up through the next floor
            boolean corner = k % 3 == 0;
            int y = corner ? f + n - 1 : f + n;
            for (int u = y + 1; u <= Math.min(y + 4, f + rise + 1); u++) set(x, u, z, AIR);
            if (corner) { set(x, y, z, Blocks.SPRUCE_PLANKS); continue; }
            int[] from = ROUND[k - 1];
            set(x, y, z, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.getNearest(at[0] - from[0], 0, at[1] - from[1])));
            if (open(x, y - 1, z)) set(x, y - 1, z, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, Direction.getNearest(from[0] - at[0], 0, from[1] - at[1])));
            n++;
        }
        // a rail round the well in the floor above
        int top = f + rise;
        for (int x = -3; x <= 2; x++) for (int z = -3; z <= 2; z++) {
            if (Math.max(Math.abs(x + 0.5), Math.abs(z + 0.5)) != 2.5 || !open(C + x, top + 1, C + z) || open(C + x, top, C + z)) continue;
            boolean by = false;
            for (Direction d : WAYS) {
                int a = x + d.getStepX(), b = z + d.getStepZ();
                by |= Math.max(Math.abs(a + 0.5), Math.abs(b + 0.5)) == 1.5 && open(C + a, top, C + b);
            }
            if (by) set(C + x, top + 1, C + z, Blocks.SPRUCE_FENCE);
        }
    }

    /** What the watch has on this floor of the tower, along its wall. */
    private void storey(int f, int k) {
        List<int[]> wall = new ArrayList<>();
        for (int x = C - 11; x < C + 11; x++) for (int z = C - 11; z < C + 11; z++) {
            if (!inTower(x, f, z)) continue;
            Direction in = null;
            for (Direction d : WAYS) if (!inTower(x - d.getStepX(), f, z - d.getStepZ()) && (in == null || Math.abs(d.getAxis() == Direction.Axis.X ? x + 0.5 - C : z + 0.5 - C) > Math.abs(in.getAxis() == Direction.Axis.X ? x + 0.5 - C : z + 0.5 - C))) in = d;
            // the way in stays free
            if (in == null || k == 0 && z > C && Math.abs(x + 0.5 - C) < 3) continue;
            wall.add(new int[]{x, z, in.get2DDataValue()});
        }
        wall.sort(java.util.Comparator.comparingDouble(q -> Math.atan2(q[1] + 0.5 - C, q[0] + 0.5 - C)));
        int n = 0, chests = 0;
        for (int[] q : wall) {
            int x = q[0], z = q[1];
            Direction in = Direction.from2DDataValue(q[2]);
            double t = hash(x, z + f * 7, 130);
            n++;
            if (t > 0.86) continue;
            boolean chest = chests == 0 && n > 3 || chests == 1 && n > wall.size() * 0.6;
            BlockState barrel = Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, hash(x, z, f) < 0.4 ? Direction.UP : in), books = Blocks.BOOKSHELF.defaultBlockState(), low, on = null, high = null;
            BlockState lit = Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2 + (n & 1)).setValue(CandleBlock.LIT, true), bench = Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, in.getOpposite());
            switch (k % 6) {
                // the hall: benches, casks
                case 0 -> { low = n % 5 < 3 ? bench : barrel; if (low == barrel) on = n % 2 == 0 ? lit : Blocks.POTTED_FERN.defaultBlockState(); }
                case 1 -> { low = n % 4 == 3 ? Blocks.HAY_BLOCK.defaultBlockState() : barrel; if (n % 3 != 0) on = n % 4 == 3 ? null : barrel; }
                case 2 -> { low = n % 7 == 3 ? Blocks.LECTERN.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, in) : books; if (low == books) { on = books; high = n % 3 == 0 ? lit : books; } }
                case 3 -> { low = n % 6 == 0 ? Blocks.CARTOGRAPHY_TABLE.defaultBlockState() : n % 6 == 3 ? Blocks.CRAFTING_TABLE.defaultBlockState() : n % 2 == 0 ? barrel : bench; if (low == barrel) on = com.fimkov.witchsatelier.registry.ModBlocks.INKWELL.get().defaultBlockState(); }
                case 4 -> { low = n % 3 == 0 ? barrel : n % 3 == 1 ? bench : books; if (low == barrel) on = lit; if (low == books) on = Blocks.POTTED_AZALEA.defaultBlockState(); }
                default -> { low = n % 4 == 0 ? Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, in.getAxis()) : barrel; if (n % 4 < 2) on = low; }
            }
            if (chest) { low = Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, in); on = high = null; }
            int before = cut(f);
            set(x, f + 1, z, low);
            if (cut(f) > before) { set(x, f + 1, z, AIR); continue; }
            if (chest) chests++;
            if (on != null) set(x, f + 2, z, on);
            if (high != null) set(x, f + 3, z, high);
        }
        // a rug where there is room for one between the stair and the wall
        Block rug = new Block[]{Blocks.RED_CARPET, null, Blocks.GREEN_CARPET, Blocks.BROWN_CARPET, Blocks.CYAN_CARPET, null}[k % 6];
        for (int x = C - 11; x < C + 11; x++) for (int z = C - 11; z < C + 11; z++) {
            double d = Math.hypot(x + 0.5 - C, z + 0.5 - C), far = Math.max(Math.abs(x + 0.5 - C), Math.abs(z + 0.5 - C));
            if (rug != null && far > 3 && d < 5.4 && inTower(x, f, z) && open(x, f + 1, z) && !(k == 0 && z > C && Math.abs(x + 0.5 - C) < 2)) set(x, f + 1, z, rug);
        }
        // lamps on chains from the floor above
        int up = Math.min(f + 7, 35 + 92 - 1);
        for (int a = 0; a < 4; a++) {
            int x = (a & 1) == 0 ? C - 4 : C + 3, z = (a & 2) == 0 ? C - 4 : C + 3;
            if (!inTower(x, f, z) || open(x, up + 1, z) || !open(x, up, z) || !open(x, up - 2, z)) { x = (a & 1) == 0 ? C - 4 : C + 3; z = (a & 2) == 0 ? C - 1 : C; }
            if (!inTower(x, f, z) || open(x, up + 1, z)) continue;
            set(x, up, z, Blocks.CHAIN);
            set(x, up - 1, z, Blocks.CHAIN);
            set(x, up - 2, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
    }

    /** Whether this place is within the walls of the tower, on the floor at that height. */
    private static boolean inTower(int x, int f, int z) {
        double r = girth(f - 35 + 3) - 2.2;
        return Math.hypot(x + 0.5 - C, z + 0.5 - C) < r;
    }

    /** How many places on this floor of the tower one cannot get to from the foot of its stair. */
    private int cut(int f) {
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        List<int[]> q = new ArrayList<>();
        q.add(new int[]{C - 2, C - 2});
        seen.add(at(C - 2, C - 2));
        for (int i = 0; i < q.size(); i++) for (Direction d : WAYS) {
            int x = q.get(i)[0] + d.getStepX(), z = q.get(i)[1] + d.getStepZ();
            if (inTower(x, f, z) && bare(x, f, z) && seen.add(at(x, z))) q.add(new int[]{x, z});
        }
        int out = 0;
        for (int x = C - 11; x < C + 11; x++) for (int z = C - 11; z < C + 11; z++) if (inTower(x, f, z) && bare(x, f, z) && !seen.contains(at(x, z))) out++;
        return out;
    }

    private boolean bare(int x, int f, int z) { return !open(x, f, z) && open(x, f + 1, z) && open(x, f + 2, z); }

    // ------------------------------------------------------------------------------------------------ gate and quay

    private void gate() {
        int z0 = C;
        while (use[at(C, z0)] != WALL) z0++;
        int z1 = z0;
        while (use[at(C, z1)] == WALL) z1++;
        int mid = C + (int) Math.round(main(z0 - C));
        for (int x = mid - 9; x <= mid + 9; x++) for (int z = z0 - 2; z <= z1 + 1; z++) {
            int dx = Math.abs(x - mid);
            boolean turret = dx >= 5;
            int top = turret ? 19 : 15;
            for (int y = z < z0 ? 7 : LOW; y <= top; y++) {
                boolean arch = dx <= 2 && y >= 7 && y <= 11 || dx <= 1 && y == 12;
                set(x, y, z, arch ? AIR : y == 6 && dx <= 2 ? paving(x, z) : rampart(x, y, z));
            }
            boolean rim = z == z0 - 2 || z == z1 + 1 || dx == 9 || dx == 5 && turret;
            if (rim) { set(x, top + 1, z, rampart(x, top, z)); if (((x + z) & 1) == 0) set(x, top + 2, z, rampart(x, top, z)); }
        }
        for (int s = -1; s <= 1; s += 2) for (int x = mid - 12; x <= mid + 12; x++) for (int z = z0 - 5; z <= z1 + 4; z++)
            cone(x, z, Math.max(Math.abs(x - mid - s * 7), Math.abs(z + 0.0 - (z0 + z1 - 1) / 2.0) * 0.8), 3.6, 20, 1.7);
        for (int s = -1; s <= 1; s += 2) { set(mid + s * 4, 10, z1 + 2, Blocks.SPRUCE_FENCE); set(mid + s * 4, 9, z1 + 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true)); }
        // the quay: a broad stair down to the water, then a wooden landing
        for (int x = mid - 6; x <= mid + 6; x++) for (int z = z1; z < z1 + 12; z++) {
            double h = Math.max(2, 6 - Math.max(0, z - z1 - 2) * 0.5);
            boolean side = Math.abs(x - mid) == 6;
            for (int y = LOW; y <= (int) h; y++) if (z > z1 + 1 || get(x, y, z) == null || y <= 6 && Math.abs(x - mid) > 2) set(x, y, z, y == (int) h ? paving(x, z) : rampart(x, y, z));
            for (int y = (int) h + 1; y < 9; y++) if (z > z1 + 1) set(x, y, z, AIR);
            if (h != (int) h) set(x, (int) h + 1, z, Blocks.STONE_BRICK_SLAB);
            if (side && z > z1 + 1) set(x, (int) h + 1, z, rampart(x, 5, z));
        }
        for (int z = z1 + 12; z < Math.min(N, z1 + 25); z++) for (int x = mid - 2; x <= mid + 2; x++) {
            set(x, 1, z, hash(x, z, 90) < 0.7 ? Blocks.SPRUCE_PLANKS : Blocks.OAK_PLANKS);
            if (Math.abs(x - mid) == 2 && (z - z1) % 4 == 0) { for (int y = -10; y <= 2; y++) set(x, y, z, Blocks.SPRUCE_LOG); set(x, 3, z, (z - z1) % 8 == 0 ? Blocks.LANTERN : Blocks.SPRUCE_FENCE); }
        }
        // whoever wants the ferry from the other shore rings for it
        set(mid - 2, 2, z1 + 18, Blocks.BELL);
    }

    // ------------------------------------------------------------------------------------------------ market and yards

    private void market() {
        int z0 = C;
        while (use[at(C, z0)] != WALL) z0++;
        int mid = C + (int) Math.round(main(z0 - C));
        Block[] cloth = {Blocks.LIGHT_GRAY_WOOL, Blocks.WHITE_WOOL, Blocks.BROWN_WOOL, Blocks.BROWN_TERRACOTTA, Blocks.GREEN_WOOL};
        int[] kind = {TownTrades.INKS, TownTrades.STATIONER, TownTrades.HATTER, TownTrades.BAKER, TownTrades.HERBS};
        int n = 0;
        for (int z = z0 - 18; z <= z0 - 6; z += 6) for (int s = -1; s <= 0; s += 2) stall(mid + s * 13, z, s, cloth[n % cloth.length], kind[n++ % kind.length]);
        for (int s = -1; s <= 1; s += 2) stall(mid + s * 5, z0 - 7, s, cloth[n % cloth.length], kind[n++ % kind.length]);
        pavilion(mid - 7, z0 - 15);
    }

    /** The little pavilion by the foot of the stairs: four posts, a pointed cloth roof and counters all round. */
    private void pavilion(int cx, int cz) {
        pavilion = new int[]{cx, cz};
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            int d = Math.max(Math.abs(x), Math.abs(z));
            if (use[at(cx + x, cz + z)] != MARKET) continue;
            if (d == 3) set(cx + x, 10, cz + z, Blocks.BROWN_CARPET);
            else set(cx + x, 10 + (2 - d), cz + z, d == 0 ? Blocks.BROWN_TERRACOTTA : Blocks.BROWN_WOOL);
            if (d == 2 && Math.abs(x) == Math.abs(z)) for (int y = 7; y <= 9; y++) set(cx + x, y, cz + z, Blocks.SPRUCE_FENCE);
            else if (d == 2 && z == 2) set(cx + x, 7, cz + z, counter(Direction.SOUTH, TownTrades.CONTRAPTIONS, x + 1));
            else if (d == 2 && z != -2) { set(cx + x, 7, cz + z, Blocks.SPRUCE_PLANKS); set(cx + x, 8, cz + z, ware()); }
            if (d == 0) set(cx, 11, cz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
    }

    /** A stall five long: posts, a sloping cloth, a counter toward the passage and wares behind. {@code s}: the side it backs onto. */
    private static BlockState counter(Direction to, int kind, int part) {
        return com.fimkov.witchsatelier.registry.ModBlocks.STALL.get().defaultBlockState().setValue(StallBlock.FACING, to).setValue(StallBlock.KIND, kind).setValue(StallBlock.PART, part);
    }

    private void stall(int x, int z, int s, Block cloth, int kind) { stall(x, 6, z, s, cloth, kind); }

    private void stall(int x, int g, int z, int s, Block cloth, int kind) {
        stalls.add(new Stall(x + s, g, z + 2, s, kind));
        for (int dz = 0; dz < 5; dz++) for (int k = -1; k < 4; k++) {
            int px = x + s * k, pz = z + dz;
            byte u = use[at(px, pz)];
            if (u != MARKET && (g == 6 || u != STREET) || !open(px, g + 3, pz) || Math.abs(ground[at(px, pz)] - g) > 0.2) continue;
            if (k >= 0) set(px, g + 1, pz, AIR);
            BlockState roof = cloth.defaultBlockState();
            set(px, k < 1 ? g + 3 : g + 4, pz, k == -1 ? carpet(cloth) : roof);
            if ((dz == 0 || dz == 4) && (k == 0 || k == 3)) for (int y = 1; y <= (k == 0 ? 2 : 3); y++) set(px, g + y, pz, Blocks.SPRUCE_FENCE);
            else if (k == 0) {
                // from the customer's left to the right
                set(px, g + 1, pz, counter(s > 0 ? Direction.WEST : Direction.EAST, kind, s > 0 ? dz - 1 : 3 - dz));
                set(px, g + 2, pz, AIR);
            } else if (k == 2 && (g == 6 ? chance(0.6) : hash(px, pz, 150) < 0.6)) set(px, g + 1, pz, g > 6 ? Blocks.BARREL : one(Blocks.BARREL, Blocks.HAY_BLOCK, Blocks.COMPOSTER, Blocks.BARREL, Blocks.BOOKSHELF, Blocks.CHEST));
            if (k == 1 && dz == 2) set(px, g + 3, pz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
    }

    /** A cloth's fringe hangs one lower as a slab of like colour. */
    private static BlockState carpet(Block cloth) {
        Block b = cloth == Blocks.BROWN_WOOL ? Blocks.BROWN_CARPET : cloth == Blocks.LIGHT_GRAY_WOOL ? Blocks.LIGHT_GRAY_CARPET : cloth == Blocks.WHITE_WOOL ? Blocks.WHITE_CARPET : cloth == Blocks.GREEN_WOOL ? Blocks.GREEN_CARPET : Blocks.BROWN_CARPET;
        return b.defaultBlockState();
    }

    private BlockState ware() {
        return switch (rnd.nextInt(9)) {
            case 0 -> Blocks.POTTED_FERN.defaultBlockState();
            case 1 -> Blocks.POTTED_BLUE_ORCHID.defaultBlockState();
            case 2 -> Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3);
            case 3 -> Blocks.BREWING_STAND.defaultBlockState();
            case 4 -> Blocks.POTTED_RED_TULIP.defaultBlockState();
            case 5 -> Blocks.PURPLE_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2);
            case 6 -> Blocks.FLOWER_POT.defaultBlockState();
            case 7 -> Blocks.SMALL_AMETHYST_BUD.defaultBlockState();
            default -> Blocks.POTTED_AZALEA.defaultBlockState();
        };
    }

    /** What no house took: little gardens, a tree, crates against a wall. */
    private void yards() {
        for (int x = 1; x < N - 1; x++) for (int z = 1; z < N - 1; z++) if (use[at(x, z)] == FREE) {
            use[at(x, z)] = YARD;
            int g = (int) Math.floor(ground[at(x, z)] + 0.25);
            if (!open(x, g + 1, z)) continue;
            double t = hash(x, z, 100), green = noise(x / 6.0, z / 6.0, 101);
            if (green < 0.42) { set(x, g, z, paving(x, z)); if (t < 0.06) set(x, g + 1, z, one(Blocks.BARREL, Blocks.COMPOSTER, Blocks.SPRUCE_LOG)); continue; }
            set(x, g, z, Blocks.GRASS_BLOCK);
            if (t < 0.12) set(x, g + 1, z, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
            else if (t < 0.4) set(x, g + 1, z, one(Blocks.SHORT_GRASS, Blocks.FERN, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.FLOWERING_AZALEA));
            else if (t < 0.425) tree(x, g + 1, z);
        }
    }

    private void tree(int x, int y, int z) {
        int h = 4 + rnd.nextInt(3);
        for (int k = 0; k < h; k++) set(x, y + k, z, Blocks.OAK_LOG);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = -1; dy <= 2; dy++)
            if (dx * dx + dz * dz + dy * dy * 1.4 < 5.2 + rnd.nextDouble() && open(x + dx, y + h + dy, z + dz)) set(x + dx, y + h + dy, z + dz, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
    }

    /** The trees of the square, from the middle of the town. */
    static final int[][] TREES = {{17, 9}, {-12, -17}};

    /** The round square at the foot of the tower: stalls on the way to its door, a well, a tree with a bench round it, tubs of flowers and lamps. */
    private void square() {
        int g = 35;
        stall(C + 8, g, C + 17, 1, Blocks.WHITE_WOOL, TownTrades.BAKER);
        stall(C - 9, g, C + 17, -1, Blocks.GREEN_WOOL, TownTrades.HERBS);
        stall(C + 19, g, C - 9, 1, Blocks.LIGHT_GRAY_WOOL, TownTrades.STATIONER);
        // the well
        int wx = C - 20, wz = C + 2;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            int d = Math.max(Math.abs(x), Math.abs(z));
            if (d == 2) { if (Math.abs(x) + Math.abs(z) < 4) set(wx + x, g, wz + z, Blocks.STONE_BRICKS); continue; }
            set(wx + x, g, wz + z, d == 0 ? Blocks.WATER : Blocks.STONE_BRICKS);
            set(wx + x, g - 1, wz + z, Blocks.STONE_BRICKS);
            if (d == 1) set(wx + x, g + 1, wz + z, x != 0 && z != 0 ? Blocks.STONE_BRICKS : Blocks.STONE_BRICK_SLAB);
            if (d == 1 && x != 0 && z != 0) { set(wx + x, g + 2, wz + z, Blocks.SPRUCE_FENCE); set(wx + x, g + 3, wz + z, Blocks.SPRUCE_FENCE); }
            set(wx + x, g + 4, wz + z, d == 0 ? Blocks.SPRUCE_PLANKS : Blocks.SPRUCE_SLAB);
        }
        set(wx, g + 3, wz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        // two trees in the paving, a bench round each
        for (int[] q : TREES) {
            int[] t = {C + q[0], C + q[1]};
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                int d = Math.max(Math.abs(x), Math.abs(z));
                if (d == 0) { set(t[0], g, t[1], Blocks.GRASS_BLOCK); continue; }
                if (d == 1) { set(t[0] + x, g, t[1] + z, Blocks.GRASS_BLOCK); set(t[0] + x, g + 1, t[1] + z, (x + z & 1) == 0 ? Blocks.FLOWERING_AZALEA : Blocks.FERN); }
                else if (x == 0 || z == 0) set(t[0] + x, g + 1, t[1] + z, Blocks.SPRUCE_SLAB);
                else if (Math.abs(x) == 2 && Math.abs(z) == 2) set(t[0] + x, g + 1, t[1] + z, Blocks.STONE_BRICKS);
                else set(t[0] + x, g + 1, t[1] + z, Blocks.SPRUCE_SLAB);
            }
            tree(t[0], g + 1, t[1]);
        }
        // tubs of flowers by the wall of the tower, and lamps on posts round the square
        for (int k = 0; k < 16; k++) {
            double a = (k + 0.5) * Math.PI / 8;
            boolean lamp = k % 4 == 1;
            double r = lamp ? 25 : 14.2;
            int x = (int) Math.floor(C + Math.cos(a) * r), z = (int) Math.floor(C + Math.sin(a) * r);
            if (use[at(x, z)] != STREET || !open(x, g + 1, z) || Math.abs(ground[at(x, z)] - g) > 0.2 || z > C && Math.abs(x - C) < 4) continue;
            if (lamp) { set(x, g + 1, z, Blocks.STONE_BRICKS); set(x, g + 2, z, Blocks.SPRUCE_FENCE); set(x, g + 3, z, Blocks.SPRUCE_FENCE); set(x, g + 4, z, Blocks.LANTERN); }
            else if (k % 2 == 0) set(x, g + 1, z, Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        }
    }

    private void lamps() {
        for (int x = 2; x < N - 2; x++) for (int z = 2; z < N - 2; z++) if (use[at(x, z)] == STREET && hash(x, z, 110) < 0.03) {
            int g = (int) Math.floor(ground[at(x, z)] + 0.25);
            for (Direction d : WAYS) {
                int wx = x + d.getStepX(), wz = z + d.getStepZ();
                if (use[at(wx, wz)] != HOUSE || open(wx, g + 5, wz) || !open(x, g + 5, z) || !open(x, g + 4, z)) continue;
                set(x, g + 5, z, Blocks.SPRUCE_FENCE);
                set(x, g + 4, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
                break;
            }
        }
    }

    /** What lies in the chest or the barrel at this place: a table of loot, by who lives there. */
    String loot(int x, int y, int z) {
        if (!get(x, y, z).is(Blocks.CHEST)) return "kalhn_barrel";
        if (Math.hypot(x + 0.5 - C, z + 0.5 - C) < 10 && y > 34) return "kalhn_tower";
        for (Atelier a : ateliers) if (in(a.h, x, z)) return "kalhn_study";
        for (KalhnRooms r : rooms) if (in(r.h, x, z)) return r.kind == KalhnRooms.Kind.SCHOLAR ? "kalhn_study" : r.kind == KalhnRooms.Kind.TRADER ? "kalhn_trader" : "kalhn_home";
        return "kalhn_trader";
    }

    private static boolean in(H h, int x, int z) { return x >= h.x0 && x <= h.x1 && z >= h.z0 && z <= h.z1; }

    /** How high one stands in the street here. */
    public boolean walk(double dx, double dz) { byte u = use[at((int) Math.floor(C + dx), (int) Math.floor(C + dz))]; return u == STREET || u == MARKET; }

    public double street(double dx, double dz) { return ground[at((int) Math.floor(C + dx), (int) Math.floor(C + dz))]; }

    /** The end of the wooden landing before the gate, and the air over the tip of the watchtower, where its light burns, in the plan. */
    int[] landing() {
        int z0 = C + gateZ(), z1 = z0;
        while (use[at(C, z1)] == WALL) z1++;
        return new int[]{C + (int) Math.round(main(z0 - C)), 2, z1 + 15};
    }

    /** The water under the middle of the ferry at its landing, and the bell there. */
    int[] ferry() { int[] q = landing(); return new int[]{q[0] + 6, 0, q[2] + 3}; }

    int[] bell() { int[] q = landing(); return new int[]{q[0] - 2, 2, q[2] + 3}; }

    int[] lantern() { return new int[]{C, 156, C}; }

    int gateZ() { int z = C; while (use[at(C, z)] != WALL) z++; return z - C; }

    /** Every house for the log: how large it is inside, its floors, and whether one can go in. */
    public List<String> sizes() {
        List<String> out = new ArrayList<>();
        for (H h : houses) out.add((h.x1 - h.x0 - 1) + " by " + (h.z1 - h.z0 - 1) + " inside, " + (h.top - h.floor) / 4 + " floors, " + (h.side < 0 ? "shut" : "door") + ", beds " + h.beds.size() + " at " + (h.x0 - C) + " " + h.floor + " " + (h.z0 - C));
        return out;
    }

    String count() {
        int h = 0, y = 0;
        for (byte u : use) { if (u == HOUSE) h++; if (u == YARD) y++; }
        return houses.size() + " houses on " + h + " cells, " + y + " cells of yards";
    }

    static boolean joins(BlockState s) {
        Block b = s.getBlock();
        return b instanceof CrossCollisionBlock || b instanceof WallBlock || b instanceof StairBlock;
    }
}
