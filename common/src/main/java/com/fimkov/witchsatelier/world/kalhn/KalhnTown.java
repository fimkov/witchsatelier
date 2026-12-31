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
    /** From floor to floor of an ordinary house: four blocks to stand in, and the boards. */
    static final int STOREY = 5;
    static final byte FREE = 0, STREET = 1, HOUSE = 2, WALL = 3, TOWER = 4, MARKET = 5, SEA = 6, YARD = 7;
    /** How far from the middle the sea wall stands. */
    static final double RIM = 91;

    final BlockState[] blocks = new BlockState[N * N * (HIGH - LOW)];
    final byte[] use = new byte[N * N];
    final double[] rr = new double[N * N];
    final float[] ground = new float[N * N];
    final List<H> houses = new ArrayList<>();
    final Random rnd;

    static final BlockState AIR = Blocks.AIR.defaultBlockState();

    static final class H {
        int x0, z0, x1, z1, floor, base, top, side, style, roof;
        boolean alongX;
        int doorX, doorZ;
        /** Where along its wall the door is. */
        int door;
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

    /** The inside of every house. */
    final List<KalhnRooms> rooms = new ArrayList<>();

    List<H> houses() { return houses; }

    KalhnTown(long seed) {
        rnd = new Random(seed);
        lay();
        new KalhnLots(this).build();
        KalhnCourts courts = new KalhnCourts(this);
        courts.lay();
        earth();
        KalhnHouse house = new KalhnHouse(this);
        KalhnTower tower = new KalhnTower(this);
        tower.seaWall();
        for (H h : houses) house.walls(h);
        for (H h : houses) house.roof(h);
        H shop = new H();
        shop.x0 = C + KalhnShop.X0; shop.z0 = C + KalhnShop.Z0; shop.x1 = shop.x0 + KalhnShop.WIDE - 1; shop.z1 = shop.z0 + KalhnShop.DEEP - 1;
        shop.floor = shop.base = KalhnShop.ONE; shop.top = KalhnShop.EAVES; shop.style = 2;
        new KalhnShop(this, shop).build();
        // before the windows, which then keep clear of them
        courts.passages();
        for (H h : houses) house.openings(h);
        for (H h : houses) house.relief(h);
        // a neighbour's roof may have cut through a window: a pane that holds on to nothing gives way to the wall
        for (int x = 1; x < N - 1; x++) for (int z = 1; z < N - 1; z++) for (int y = 1; y < 140; y++) if (get(x, y, z) != null && get(x, y, z).getBlock() instanceof IronBarsBlock && !(house.holds(x - 1, y, z) && house.holds(x + 1, y, z)) && !(house.holds(x, y, z - 1) && house.holds(x, y, z + 1))) set(x, y, z, Blocks.STONE_BRICKS);
        // and one that looks at a wall right before it is walled up
        List<H> all = new ArrayList<>(houses);
        all.add(shop);
        for (H h : all) house.blind(h, true);
        this.shop = shop;
        // the manors of the teachers, well apart from each other, and rooms for all the others
        List<H> manors = new ArrayList<>();
        for (int apart = 60; apart > 0 && manors.size() < 5; apart -= 5) for (H h : houses) {
            if (manors.size() == 5 || !KalhnAtelier.will(h)) continue;
            boolean far = true;
            for (H o : manors) far &= Math.hypot(o.x0 - h.x0, o.z0 - h.z0) >= apart;
            if (far) manors.add(h);
        }
        for (H h : manors) rooms.add(KalhnAtelier.settle(this, h));
        for (H h : houses) if (!manors.contains(h)) {
            KalhnRooms q = new KalhnRooms(this, h, false);
            q.lodge();
            rooms.add(q);
        }
        for (H h : houses) house.lumber(h);
        courts.yards();
        courts.market();
        tower.tower();
        tower.gate();
        courts.lamps();
        courts.square();
        for (H h : all) house.blind(h, true);
        // the crown of a tree by the wall may have grown in where a stair goes up
        for (H h : houses) for (int x = h.x0 + 1; x < h.x1; x++) for (int z = h.z0 + 1; z < h.z1; z++) for (int y = h.floor + 1; y < h.top; y++) if (get(x, y, z).getBlock() instanceof LeavesBlock) set(x, y, z, AIR);
    }

    // ------------------------------------------------------------------------------------------------ the grid

    static int at(int x, int z) { return z * N + x; }

    BlockState get(int x, int y, int z) {
        return x < 0 || z < 0 || x >= N || z >= N || y < LOW || y >= HIGH ? null : blocks[(y - LOW) * N * N + at(x, z)];
    }

    void set(int x, int y, int z, BlockState s) {
        if (x >= 0 && z >= 0 && x < N && z < N && y >= LOW && y < HIGH) blocks[(y - LOW) * N * N + at(x, z)] = s;
    }

    private void set(int x, int y, int z, Block b) { set(x, y, z, b.defaultBlockState()); }

    boolean open(int x, int y, int z) {
        BlockState s = get(x, y, z);
        return s == null || s.isAir();
    }

    private boolean chance(double p) { return rnd.nextDouble() < p; }

    private Block one(Block... of) { return of[rnd.nextInt(of.length)]; }

    /** Smooth noise between 0 and 1, the same for the same place. */
    static double noise(double x, double z, int salt) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = x - ix, fz = z - iz;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        return (hash(ix, iz, salt) * (1 - fx) + hash(ix + 1, iz, salt) * fx) * (1 - fz) + (hash(ix, iz + 1, salt) * (1 - fx) + hash(ix + 1, iz + 1, salt) * fx) * fz;
    }

    static double hash(int x, int z, int salt) {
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

    boolean paved(int x, int z) {
        byte u = use[at(x, z)];
        return u == STREET || u == MARKET;
    }

    /** The topmost whole block of the ground here. */
    int top(int x, int z) { return (int) Math.floor(ground[at(x, z)] + 0.25); }

    static BlockState masonry(int x, int y, int z) {
        double t = hash(x + y * 57, z - y * 13, 21);
        return (t < 0.62 ? Blocks.STONE_BRICKS : t < 0.8 ? Blocks.ANDESITE : t < 0.86 ? Blocks.COBBLESTONE : t < 0.92 ? Blocks.STONE : t < 0.96 ? Blocks.MOSSY_STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS).defaultBlockState();
    }

    static final Direction[] WAYS = {Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};

    private H shop;

    /** How many windows of the town have nothing but a wall before them. */
    /** What is wrong with the houses as rooms to live in: too small, without a door, or with a ceiling too low (beams may take the topmost block). */
    public List<String> cramped() {
        List<String> out = new ArrayList<>();
        for (H h : houses) {
            int wide = h.x1 - h.x0 - 1, deep = h.z1 - h.z0 - 1;
            String at = " house " + houses.indexOf(h) + " at " + (h.x0 - C) + " " + (h.z0 - C);
            if (Math.min(wide, deep) < 6) out.add("small:" + at + ", " + wide + " by " + deep);
            if (h.side < 0 || !(get(h.doorX, h.floor + 1, h.doorZ).getBlock() instanceof DoorBlock)) out.add("shut:" + at);
            for (int f = h.floor; f + STOREY <= h.top; f += STOREY) {
                int low = 0;
                for (int x = h.x0 + 1; x < h.x1; x++) for (int z = h.z0 + 1; z < h.z1; z++) {
                    int y = f + 1;
                    while (get(x, y, z).isAir()) y++;
                    // under a beam or a lamp there are three blocks of air; what stands on the floor is no ceiling
                    if (y > f + 1 && y < f + STOREY - 1) low++;
                }
                if (low > (h.x1 - h.x0 - 1) * (h.z1 - h.z0 - 1) / 5) out.add("low:" + at + ", " + low + " places over " + f);
            }
        }
        return out;
    }

    public int blind() {
        KalhnHouse house = new KalhnHouse(this);
        int n = house.blind(shop, false);
        for (H h : houses) n += house.blind(h, false);
        return n;
    }

    // ------------------------------------------------------------------------------------------------ rooms

    // ------------------------------------------------------------------------------------------------ ground, wall, sea

    static BlockState paving(int x, int z) {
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

    // ------------------------------------------------------------------------------------------------ the tower

    // ------------------------------------------------------------------------------------------------ gate and quay

    // ------------------------------------------------------------------------------------------------ market and yards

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
        for (KalhnRooms r : rooms) {
            H h = r.h;
            out.add(houses.indexOf(h) + " " + r.kind + (r.shop > 0 ? " " + r.shop : "") + ", " + (h.x1 - h.x0 - 1) + " by " + (h.z1 - h.z0 - 1) + " inside, " + (h.top - h.floor) / STOREY + " floors, " + (h.side < 0 ? "shut" : "door") + ", beds " + h.beds.size() + " at " + (h.x0 - C) + " " + h.floor + " " + (h.z0 - C));
        }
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
