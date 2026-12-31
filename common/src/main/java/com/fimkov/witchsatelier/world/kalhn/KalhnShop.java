package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.block.InkVialBlock;
import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

import java.util.Random;

/**
 * The Starry Sword, the stationer's shop on Kalhn's market: a plain house of three floors from outside; within, a great
 * silverwood grows from a patch of grass up through an open well to the skylights, with the stairs winding about it.
 * All coordinates count from the house's own corner, heights from the sea.
 */
public final class KalhnShop {
    /** Its corner beside the market, from the middle of the town, and how broad and deep it is with its walls. */
    public static final int X0 = 17, Z0 = 61, WIDE = 23, DEEP = 21;
    /** The three floors, and where the roof begins. */
    static final int ONE = 6, TWO = 13, THREE = 19, EAVES = 19;
    /** Where the tree stands. */
    private static final double TX = 11.5, TZ = 10.5;
    /** The open well round the tree, and where the stairs begin; both flights end at the back of the house, where the floors are. */
    private static final double WELL = 6.3, START = Math.toRadians(115), FIRST = 2 * Math.PI - START;
    /** The front of the house is open up to the roof; the upper floors begin here. */
    private static final int HALL = 9;

    private final KalhnTown town;
    private final KalhnTown.H house;
    private final Random rnd = new Random(11);

    KalhnShop(KalhnTown town, KalhnTown.H house) {
        this.town = town;
        this.house = house;
    }

    private void set(int x, int y, int z, BlockState s) { town.set(KalhnTown.C + X0 + x, y, KalhnTown.C + Z0 + z, s); }

    private void set(int x, int y, int z, Block b) { set(x, y, z, b.defaultBlockState()); }

    private BlockState get(int x, int y, int z) { return town.get(KalhnTown.C + X0 + x, y, KalhnTown.C + Z0 + z); }

    private boolean open(int x, int y, int z) { BlockState s = get(x, y, z); return s == null || s.isAir(); }

    private static double far(int x, int z) { return Math.hypot(x + 0.5 - TX, z + 0.5 - TZ); }

    private static boolean inside(int x, int z) { return x > 0 && z > 0 && x < WIDE - 1 && z < DEEP - 1; }

    private static boolean deck(int x, int z) { return inside(x, z) && x >= HALL && far(x, z) > WELL; }

    void build() {
        shell();
        roof();
        ground();
        tree();
        stairs();
        rails();
        bark();
        front();
        dress();
        shop();
        workshop();
        store();
    }

    // ------------------------------------------------------------------------------------------------ the house

    private void shell() {
        for (int x = 0; x < WIDE; x++) for (int z = 0; z < DEEP; z++) {
            boolean ex = x == 0 || x == WIDE - 1, ez = z == 0 || z == DEEP - 1;
            for (int y = ONE + 1; y <= EAVES + 13; y++) {
                if (!ex && !ez) {
                    boolean deck = (y == TWO || y == THREE) && deck(x, z);
                    if (y <= EAVES || y < roofAt(z)) set(x, y, z, deck ? Blocks.SPRUCE_PLANKS : Blocks.AIR);
                    // the beams the decks lie on
                    if ((y == TWO - 1 || y == THREE - 1) && x % 6 == 3 && deck(x, z)) set(x, y, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
                } else if (y <= EAVES || ex && y < roofAt(z)) {
                    int wx = KalhnTown.C + X0 + x, wz = KalhnTown.C + Z0 + z;
                    boolean corner = ex && ez || (y & 1) == 0 && (ex && (z == 1 || z == DEEP - 2) || ez && (x == 1 || x == WIDE - 2));
                    set(x, y, z, corner || y == ONE + 1 ? KalhnTown.masonry(wx, y, wz) : KalhnHouse.plaster(house, wx, y, wz));
                }
            }
        }
    }

    /** The height of the roof over this row: it slopes to the front and to the back of the house, the ridge along x. */
    private static int roofAt(int z) { return EAVES + 1 + Math.min(z, DEEP - 1 - z); }

    private static boolean skylight(int x, int z) {
        int k = Math.min(z, DEEP - 1 - z);
        return k >= 2 && k <= 8 && (x >= 2 && x <= 9 || x >= 13 && x <= 20);
    }

    private void roof() {
        for (int x = -1; x <= WIDE; x++) for (int z = -1; z <= DEEP; z++) {
            int y = roofAt(z), k = Math.min(z, DEEP - 1 - z);
            boolean ridge = z == DEEP / 2;
            Direction up = z < DEEP / 2 ? Direction.SOUTH : Direction.NORTH;
            if (skylight(x, z)) {
                boolean bar = x == 2 || x == 9 || x == 13 || x == 20 || k == 2 || k == 8;
                set(x, y, z, bar ? Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, up) : Blocks.GLASS.defaultBlockState());
                continue;
            }
            set(x, y, z, ridge ? Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState() : (Math.floorMod(x * 7 + z * 5, 11) == 0 ? Blocks.COBBLED_DEEPSLATE_STAIRS : Blocks.DEEPSLATE_TILE_STAIRS).defaultBlockState().setValue(StairBlock.FACING, up));
            // boards beneath the slates, on dark rafters
            if (inside(x, z)) set(x, y - 1, z, ridge ? Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X)
                    : (x == 1 || x == 11 || x == WIDE - 2 ? Blocks.DARK_OAK_STAIRS : Blocks.SPRUCE_STAIRS).defaultBlockState().setValue(StairBlock.FACING, up));
        }
        for (int y = EAVES; y <= EAVES + 13; y++) set(WIDE - 3, y, 6, y > EAVES + 11 ? Blocks.STONE_BRICKS : Blocks.CALCITE);
        set(WIDE - 3, EAVES + 14, 6, Blocks.CAMPFIRE);
    }

    private void front() {
        // the door on the market, under an arch, with the shop's sign beside it
        for (int z = 8; z <= 12; z++) for (int y = ONE + 1; y <= ONE + 5; y++) if (z == 8 || z == 12 || y >= ONE + 4) if (y < ONE + 5 || z > 8 && z < 12) set(0, y, z, Blocks.STONE_BRICKS);
        for (int z = 9; z <= 11; z++) set(0, ONE + 4, z, z == 10 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
        for (int z = 9; z <= 10; z++) for (int h = 0; h < 2; h++) set(0, ONE + 1 + h, z, Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST)
                .setValue(DoorBlock.HINGE, z == 9 ? DoorHingeSide.LEFT : DoorHingeSide.RIGHT).setValue(DoorBlock.HALF, h == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER));
        for (int h = 1; h <= 3; h++) set(0, ONE + h, 11, Blocks.STONE_BRICKS);
        for (int z = 9; z <= 10; z++) set(0, ONE + 3, z, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, z == 9 ? Direction.NORTH : Direction.SOUTH));
        set(-1, ONE + 4, 13, Blocks.SPRUCE_HANGING_SIGN.defaultBlockState().setValue(CeilingHangingSignBlock.ROTATION, 0).setValue(CeilingHangingSignBlock.ATTACHED, false));
        set(-1, ONE + 5, 13, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        set(-1, ONE + 4, 7, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        set(-1, ONE + 5, 7, Blocks.SPRUCE_FENCE);
        // windows: tall and narrow, with shutters outside on the upper floors
        for (int f : new int[]{ONE, TWO}) {
            for (int z : new int[]{4, 16}) window(0, f, z, Direction.WEST, f > ONE);
            if (f > ONE) window(0, f, 10, Direction.WEST, true);
            for (int x : new int[]{4, 11, 18}) { window(x, f, 0, Direction.NORTH, f > ONE); window(x, f, DEEP - 1, Direction.SOUTH, f > ONE); }
            for (int z : new int[]{5, 15}) if (f > ONE) window(WIDE - 1, f, z, Direction.EAST, true);
        }
        for (int x : new int[]{0, WIDE - 1}) for (int y = THREE + 3; y <= THREE + 6; y++) for (int z = 9; z <= 11; z++) if (y < THREE + 6 || z == 10) set(x, y, z, Blocks.GLASS_PANE);
    }

    /** Timber, a course of stone and sills on the walls, so that the house does not stand there like a box. */
    private void dress() {
        BlockState post = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), along = post.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z), across = post.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        for (int side = 0; side < 4; side++) {
            Direction out = new Direction[]{Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH}[side];
            boolean gable = side < 2;
            int len = gable ? DEEP : WIDE;
            for (int t = 0; t < len; t++) {
                int x = side == 0 ? 0 : side == 1 ? WIDE - 1 : t, z = side == 2 ? 0 : side == 3 ? DEEP - 1 : t, ox = x + out.getStepX(), oz = z + out.getStepZ();
                BlockState ledge = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, out.getOpposite());
                if (open(ox, TWO, oz)) set(ox, TWO, oz, ledge);
                boolean stud = gable ? t == 2 || t == 7 || t == 13 || t == 18 : t == 2 || t == 7 || t == 8 || t == 14 || t == 15 || t == 20;
                int top = gable ? roofAt(z) - 1 : EAVES - 1;
                for (int y = TWO + 1; y <= top; y++) {
                    if (t == 0 || t == len - 1 || get(x, y, z).getBlock() instanceof IronBarsBlock) continue;
                    boolean beam = y == THREE - 1 || gable && (y == THREE + 2 || y == THREE + 7);
                    if (beam) set(x, y, z, gable ? along : across);
                    else if (stud) set(x, y, z, post);
                }
                // below as well, between the windows and the door, but only in the plaster
                if (t > 0 && t < len - 1) for (int y = ONE + 2; y < TWO; y++)
                    if ((stud || y == TWO - 1) && get(x, y, z).is(KalhnHouse.plaster(house, 0, 0, 0).getBlock())) set(x, y, z, y == TWO - 1 ? gable ? along : across : post);
                // the ends of the beams that carry the upper floor and the loft
                if (gable && t % 2 == 0 && t > 0 && t < len - 1 && open(ox, THREE, oz)) set(ox, THREE, oz, across);
                for (int f : new int[]{ONE, TWO}) if (get(x, f + 2, z).getBlock() instanceof IronBarsBlock && open(ox, f + 1, oz)) {
                    if (f == ONE) { set(ox, f + 1, oz, ledge); continue; }
                    set(ox, f + 1, oz, (t % 2 == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
                }
            }
        }
    }

    private void window(int x, int f, int z, Direction out, boolean shutters) {
        Direction r = out.getClockWise();
        for (int y = f + 2; y <= f + 4; y++) {
            set(x, y, z, Blocks.GLASS_PANE);
            for (int s = -1; s <= 1; s += 2) {
                if (!shutters) set(x + r.getStepX() * s, y, z + r.getStepZ() * s, Blocks.STONE_BRICKS);
                else if (y < f + 4 && open(x + out.getStepX() + r.getStepX() * s, y, z + out.getStepZ() + r.getStepZ() * s))
                    set(x + out.getStepX() + r.getStepX() * s, y, z + out.getStepZ() + r.getStepZ() * s, Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, out));
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the tree and its stairs

    private void ground() {
        for (int x = 1; x < WIDE - 1; x++) for (int z = 1; z < DEEP - 1; z++) {
            double edge = far(x, z) + rnd.nextDouble() * 1.4;
            if (edge < 7.4) {
                set(x, ONE, z, rnd.nextInt(6) == 0 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK);
                int t = rnd.nextInt(12);
                if (edge < 6.8 && t < 5) set(x, ONE + 1, z, t < 4 ? Blocks.SHORT_GRASS : Blocks.AZURE_BLUET);
            } else set(x, ONE, z, rnd.nextInt(4) == 0 ? Blocks.ANDESITE : rnd.nextInt(4) == 0 ? Blocks.STONE_BRICKS : Blocks.POLISHED_ANDESITE);
        }
    }

    private void log(double x, double y, double z, double r, Direction.Axis axis) {
        for (int i = (int) Math.floor(x - r); i <= x + r; i++) for (int j = (int) Math.floor(y - r); j <= y + r; j++) for (int k = (int) Math.floor(z - r); k <= z + r; k++) {
            double dx = i + 0.5 - x, dy = j + 0.5 - y, dz = k + 0.5 - z;
            if (dx * dx + dy * dy + dz * dz > r * r || j < ONE || !inside(i, k) || j >= roofAt(k) - 1 || onStairs(i, j, k)) continue;
            set(i, j, k, trunk(axis));
        }
    }

    private static BlockState trunk(Direction.Axis axis) { return ModBlocks.SILVERWOOD_LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis); }

    /** The step of the lower or the upper flight at this place, or -1: the tree grows round the stairs, they do not cut it. */
    private static int stepAt(int x, int z, boolean upper) {
        double r = far(x, z), a = Math.atan2(z + 0.5 - TZ, x + 0.5 - TX);
        if (a < 0) a += 2 * Math.PI;
        if (r < 3.0 || r > WELL || !upper && a < START) return -1;
        int from = upper ? TWO : ONE, steps = (upper ? THREE - TWO : TWO - ONE) * 2;
        return from + 1 + Math.min(steps - 1, (int) Math.floor((upper ? a / (2 * Math.PI) : (a - START) / FIRST) * steps)) / 2;
    }

    /** On the stairs, or where the head of someone on them goes. */
    private static boolean onStairs(int x, int y, int z) {
        int one = stepAt(x, z, false), two = stepAt(x, z, true);
        return one >= 0 && y >= one && y <= one + 3 || two >= 0 && y >= two && y <= two + 3;
    }

    /** Whether the tree may be here: in no one's way on the stairs or the floors. */
    private boolean roomy(int x, int y, int z) {
        if (!inside(x, z) || y >= roofAt(z) - 1 || onStairs(x, y, z)) return false;
        if (deck(x, z) && (y >= TWO && y < TWO + 4 || y >= THREE && y < THREE + 4)) return false;
        return open(x, y, z) || wood(get(x, y, z));
    }

    private void leaf(int x, int y, int z) {
        if (y > ONE + 4 && roomy(x, y, z) && open(x, y, z)) set(x, y, z, ModBlocks.SILVERWOOD_LEAVES.get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
    }

    /** A cushion of leaves, whole within and ragged only at its rim. */
    private void cushion(double x, double y, double z, double wide, double high) {
        for (int i = (int) Math.floor(x - wide); i <= x + wide; i++) for (int j = (int) Math.floor(y - high); j <= y + high; j++) for (int k = (int) Math.floor(z - wide); k <= z + wide; k++) {
            double dx = (i + 0.5 - x) / wide, dy = (j + 0.5 - y) / high, dz = (k + 0.5 - z) / wide, d = dx * dx + dy * dy + dz * dz;
            if (d < 0.7 || d < 1 && grow.nextInt(3) > 0) leaf(i, j, k);
        }
    }

    private final Random grow = new Random(5);

    /** A bough from the trunk outward, block joined to block, as far as there is room; leaves on its outer half and round its end. */
    private void bough(double a, double y, double rise, double len) {
        java.util.List<double[]> way = new java.util.ArrayList<>();
        for (double s = 1.2; s <= len; s += 0.2) {
            double turn = a + Math.sin(s * 0.55) * 0.2 - 0.1;
            double[] p = {TX + Math.cos(turn) * s, y + rise * s, TZ + Math.sin(turn) * s, turn};
            if (!roomy((int) Math.floor(p[0]), (int) Math.floor(p[1]), (int) Math.floor(p[2]))) break;
            way.add(p);
        }
        double reach = 1.2 + way.size() * 0.2;
        if (reach < 5) return;
        branch(way);
        for (double[] p : way) if (Math.hypot(p[0] - TX, p[2] - TZ) < Math.min(4.6, reach - 2)) log(p[0], p[1], p[2], 0.95, Math.abs(Math.cos(p[3])) > 0.7 ? Direction.Axis.X : Direction.Axis.Z);
        double[] end = way.get(way.size() - 1);
        // it forks before its end
        double[] fork = way.get(Math.max(0, way.size() - 13));
        for (int side = -1; side <= 1; side += 2) {
            java.util.List<double[]> twig = new java.util.ArrayList<>();
            for (double s = 0; s <= 2.6; s += 0.2) {
                double turn = fork[3] + side * 0.95;
                double[] p = {fork[0] + Math.cos(turn) * s, fork[1] + 0.3 * s, fork[2] + Math.sin(turn) * s, turn};
                if (!roomy((int) Math.floor(p[0]), (int) Math.floor(p[1]), (int) Math.floor(p[2]))) break;
                twig.add(p);
            }
            if (twig.size() < 6) continue;
            branch(twig);
            double[] tip = twig.get(twig.size() - 1);
            cushion(tip[0], tip[1] + 0.4, tip[2], 2.3, 1.6);
        }
        cushion(end[0], end[1] + 0.4, end[2], 2.7, 1.8);
    }

    /** One log after the other along this way, never only corner to corner. */
    private void branch(java.util.List<double[]> way) {
        int[] at = null;
        for (double[] p : way) {
            int[] to = {(int) Math.floor(p[0]), (int) Math.floor(p[1]), (int) Math.floor(p[2])};
            if (at == null) at = to.clone();
            for (int c = 0; c < 3; c++) {
                int i = c == 0 ? 0 : c == 1 ? 2 : 1;
                while (at[i] != to[i]) {
                    at[i] += Integer.signum(to[i] - at[i]);
                    if (roomy(at[0], at[1], at[2])) set(at[0], at[1], at[2], trunk(i == 0 ? Direction.Axis.X : i == 1 ? Direction.Axis.Y : Direction.Axis.Z));
                }
            }
            if (roomy(at[0], at[1], at[2]) && !wood(get(at[0], at[1], at[2]))) set(at[0], at[1], at[2], trunk(Direction.Axis.X));
        }
    }

    private void tree() {
        // roots over the grass, none of them under the foot of the stairs
        for (int n = 0; n < 8; n++) {
            double a = n * Math.PI / 4 + grow.nextDouble() * 0.5, len = a > START - 0.35 && a < START + 2.1 ? 2.9 : 4.2 + grow.nextDouble() * 1.8;
            for (double s = 1; s < len; s += 0.3) {
                double way = a + Math.sin(s * 0.9) * 0.25;
                log(TX + Math.cos(way) * s, ONE + 0.7 + 3.6 * Math.pow(Math.max(0, 1 - s / (len * 0.95)), 1.4), TZ + Math.sin(way) * s, 1.25 - 0.6 * s / len, Math.abs(Math.cos(way)) > 0.7 ? Direction.Axis.X : Direction.Axis.Z);
            }
        }
        // three stems wound about each other, which part once they are over the stairs
        for (int n = 0; n < 3; n++) for (double y = ONE; y < EAVES + 8; y += 0.2) {
            double t = (y - ONE) / 22, a = n * 2 * Math.PI / 3 + (y - ONE) * 0.2, off = 1.35 + Math.max(0, y - THREE - 4) * 0.45;
            double px = TX + Math.cos(a) * off, pz = TZ + Math.sin(a) * off;
            log(px, y, pz, Math.max(0.8, 1.6 - 0.7 * t), Direction.Axis.Y);
            if (y > EAVES + 7.7) cushion(px, y + 0.6, pz, 3.2, 2);
        }
        // the boughs: over the hall, over the counter, and the crown beneath the skylights
        double[][] boughs = {{2.5, 11.6, 0.12, 9}, {3.25, 12.6, 0.14, 9.5}, {3.95, 14.2, 0.1, 9}, {0.6, 11.2, 0, 8}, {2.75, 20.2, 0.16, 8.5}, {3.7, 21.2, 0.14, 8.5},
                {0.1, 24.2, 0.12, 8.5}, {0.75, 24.4, 0.1, 7.5}, {1.5, 24.4, 0.02, 7}, {2.2, 24, 0.1, 8}, {3.2, 24.8, 0.14, 8.5}, {4.2, 24.2, 0.08, 8}, {5.0, 24.4, 0.02, 7}, {5.7, 24.4, 0.1, 8}};
        for (double[] b : boughs) bough(b[0], b[1], b[2], b[3]);
        // a notch between three logs would look like a hole in the trunk
        for (int n = 0; n < 4; n++) for (int x = 2; x < WIDE - 2; x++) for (int z = 2; z < DEEP - 2; z++) for (int y = ONE + 1; y < EAVES + 12; y++) {
            if (wood(get(x, y, z)) || !inside(x, z) || y >= roofAt(z) - 1 || !open(x, y, z)) continue;
            int by = 0;
            for (Direction d : Direction.Plane.HORIZONTAL) if (wood(get(x + d.getStepX(), y, z + d.getStepZ()))) by++;
            if (by > 2 || by > 1 && roomy(x, y, z) && wood(get(x, y + 1, z)) && (far(x, z) < 3 || wood(get(x, y - 1, z)))) set(x, y, z, trunk(Direction.Axis.Y));
        }
        joined();
    }

    /** Nothing hangs in the air: what has no wood between it and the trunk goes, and leaves that are far from any. */
    private void joined() {
        java.util.Set<Integer> held = new java.util.HashSet<>();
        java.util.ArrayDeque<int[]> next = new java.util.ArrayDeque<>();
        next.add(new int[]{(int) TX, ONE + 2, (int) TZ, 0});
        held.add(key((int) TX, ONE + 2, (int) TZ));
        while (!next.isEmpty()) {
            int[] c = next.poll();
            for (Direction d : Direction.values()) {
                int x = c[0] + d.getStepX(), y = c[1] + d.getStepY(), z = c[2] + d.getStepZ();
                if (!inside(x, z) || y < ONE || y > EAVES + 13) continue;
                BlockState s = get(x, y, z);
                boolean log = wood(s), leaf = s != null && s.getBlock() instanceof LeavesBlock;
                if (!(log && c[3] == 0 || leaf && c[3] < 5) || !held.add(key(x, y, z))) continue;
                if (log) next.addFirst(new int[]{x, y, z, 0}); else next.addLast(new int[]{x, y, z, c[3] + 1});
            }
        }
        for (int x = 1; x < WIDE - 1; x++) for (int z = 1; z < DEEP - 1; z++) for (int y = ONE + 1; y < EAVES + 13; y++) {
            BlockState s = get(x, y, z);
            if ((wood(s) || s != null && s.getBlock() instanceof LeavesBlock) && !held.contains(key(x, y, z))) set(x, y, z, Blocks.AIR);
        }
    }

    private static int key(int x, int y, int z) { return (y * 64 + x) * 64 + z; }

    /** Turns every log so that its bark is seen and its rings are not, wherever that can be done. */
    private void bark() {
        for (int x = 1; x < WIDE - 1; x++) for (int z = 1; z < DEEP - 1; z++) for (int y = ONE; y < EAVES + 13; y++) {
            BlockState s = get(x, y, z);
            if (!wood(s)) continue;
            Direction.Axis best = s.getValue(RotatedPillarBlock.AXIS);
            int least = ends(x, y, z, best);
            for (Direction.Axis a : new Direction.Axis[]{Direction.Axis.Y, Direction.Axis.X, Direction.Axis.Z}) if (ends(x, y, z, a) < least) { least = ends(x, y, z, a); best = a; }
            set(x, y, z, s.setValue(RotatedPillarBlock.AXIS, best));
        }
    }

    private static boolean wood(BlockState s) { return s != null && s.is(ModBlocks.SILVERWOOD_LOG.get()); }

    private int ends(int x, int y, int z, Direction.Axis a) {
        int i = a == Direction.Axis.X ? 1 : 0, j = a == Direction.Axis.Y ? 1 : 0, k = a == Direction.Axis.Z ? 1 : 0;
        return (wood(get(x + i, y + j, z + k)) ? 0 : 1) + (wood(get(x - i, y - j, z - k)) || y - j < ONE ? 0 : 1);
    }

    private void stairs() {
        for (int x = 1; x < WIDE - 1; x++) for (int z = 1; z < DEEP - 1; z++) {
            double r = far(x, z);
            if (r > WELL) continue;
            double a = Math.atan2(z + 0.5 - TZ, x + 0.5 - TX);
            if (a < 0) a += 2 * Math.PI;
            // the steps go up to the bark, into every hollow between the stems
            if (r < 3.0) {
                if (a >= START) hollow(x, z, (a - START) / FIRST, ONE, (TWO - ONE) * 2);
                hollow(x, z, a / (2 * Math.PI), TWO, (THREE - TWO) * 2);
                continue;
            }
            if (a >= START) step(x, z, r, (a - START) / FIRST, ONE, (TWO - ONE) * 2);
            step(x, z, r, a / (2 * Math.PI), TWO, (THREE - TWO) * 2);
        }
    }

    private void hollow(int x, int z, double along, int from, int steps) {
        int k = Math.min(steps, (int) Math.floor(along * steps) + 1), y = from + 1 + (k - 1) / 2;
        if (open(x, y, z)) set(x, y, z, slab(k % 2 == 0));
    }

    /** One place on a flight, this far along it. */
    private void step(int x, int z, double r, double along, int from, int steps) {
        int k = Math.min(steps, (int) Math.floor(along * steps) + 1), y = from + 1 + (k - 1) / 2;
        boolean rail = r > 5.05, high = k % 2 == 0;
        for (int u = 1; u <= 3; u++) if ((!rail || u < 2) && !open(x, y + u, z) && !(get(x, y + u, z).getBlock() instanceof SlabBlock)) set(x, y + u, z, Blocks.AIR);
        // no rail where one steps off onto a floor
        boolean landing = k >= steps - 1 || k <= 2;
        if (rail && !landing) {
            set(x, y, z, Blocks.DARK_OAK_FENCE);
            set(x, y + 1, z, Blocks.DARK_OAK_FENCE);
        } else {
            set(x, y, z, slab(high));
            if (rail) set(x, y + 1, z, Blocks.AIR);
        }
    }

    private static BlockState slab(boolean high) { return Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, high ? SlabType.TOP : SlabType.BOTTOM); }

    private void rails() {
        for (int f = TWO; f <= THREE; f += THREE - TWO) for (int x = 1; x < WIDE - 1; x++) for (int z = 1; z < DEEP - 1; z++) {
            if (!deck(x, z)) continue;
            boolean edge = false;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) if (inside(x + d[0], z + d[1]) && !deck(x + d[0], z + d[1])) edge = true;
            if (edge && !(x > TX && Math.abs(z + 0.5 - TZ) < 2.2)) set(x, f + 1, z, Blocks.DARK_OAK_FENCE);
        }
        // the daylight that comes down the well
        for (int y = ONE + 3; y < THREE + 6; y += 3) for (int x = 2; x < WIDE - 2; x += 4) for (int z = 3; z < DEEP - 2; z += 4) if (open(x, y, z) && !deck(x, z)) set(x, y, z, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 12));
    }

    // ------------------------------------------------------------------------------------------------ what stands in it

    /**
     * What stands along a wall, as it is seen from the room: a line for every height, the lowest last, a letter for every place from
     * {@code from} on. Things lie in twos and threes with bare wood between them, and there is bare wall between the cases.
     */
    private void along(Direction into, int wall, int from, int f, String... lines) {
        for (int n = 0; n < lines.length; n++) for (int i = 0; i < lines[n].length(); i++) {
            char c = lines[n].charAt(i);
            int y = f + lines.length - n, x = into.getAxis() == Direction.Axis.X ? wall : from + i, z = into.getAxis() == Direction.Axis.X ? from + i : wall;
            if (c == ' ' || y >= roofAt(z) - 1) continue;
            set(x, y, z, piece(c, into));
        }
    }

    private BlockState piece(char c, Direction into) {
        Direction back = into.getOpposite();
        return switch (c) {
            case 'B' -> Blocks.BOOKSHELF.defaultBlockState();
            case 'C' -> KalhnRooms.books(into, () -> rnd.nextInt(3) > 0);
            case 'D' -> KalhnRooms.barrel(into);
            case 'U' -> KalhnRooms.barrel(Direction.UP);
            case 'K' -> KalhnRooms.facing(Blocks.CHEST, into);
            case 'P' -> Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
            // a table one sees under, a seat, a board
            case 'T' -> KalhnRooms.under(Blocks.SPRUCE_STAIRS, back);
            case 'S' -> KalhnRooms.chair(back);
            case '=' -> KalhnRooms.board();
            case '_' -> slab(false);
            case 'M' -> Blocks.CARTOGRAPHY_TABLE.defaultBlockState();
            case 'L' -> KalhnRooms.facing(Blocks.LECTERN, into);
            case 'O' -> KalhnRooms.jug(into);
            case 'b' -> Blocks.BREWING_STAND.defaultBlockState();
            case 'i' -> KalhnRooms.inkwell();
            case 'c' -> KalhnRooms.candles(3);
            case 'f' -> Blocks.POTTED_FERN.defaultBlockState();
            case 'o' -> Blocks.POTTED_BLUE_ORCHID.defaultBlockState();
            case 'a' -> Blocks.AMETHYST_CLUSTER.defaultBlockState();
            case 'v' -> vial();
            default -> throw new IllegalArgumentException("no piece " + c);
        };
    }

    private BlockState vial() {
        var inks = InkVialBlock.INK.getPossibleValues().toArray();
        BlockState s = ModBlocks.INK_VIAL.get().defaultBlockState().setValue(InkVialBlock.FILL, 1 + rnd.nextInt(3));
        return s.setValue(InkVialBlock.INK, (com.fimkov.witchsatelier.glyph.ink.InkType) inks[rnd.nextInt(inks.length)]);
    }

    private void lamp(int x, int y, int z, int chain) {
        for (int k = 0; k < chain; k++) set(x, y - k, z, Blocks.CHAIN);
        set(x, y - chain, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private void shop() {
        int f = ONE;
        // the far wall: two arched niches with books, and shelves between
        for (int z0 : new int[]{5, 15}) {
            for (int z = z0 - 1; z <= z0 + 1; z++) for (int y = 1; y <= 4; y++) set(WIDE - 2, f + y, z, Blocks.STONE_BRICKS);
            set(WIDE - 2, f + 1, z0, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.WEST));
            set(WIDE - 2, f + 2, z0, Blocks.AIR);
            set(WIDE - 2, f + 3, z0, Blocks.CHISELED_STONE_BRICKS);
        }
        along(Direction.WEST, WIDE - 2, 8, f,
                " v f ",
                "B===B",
                "C   B",
                "B i C",
                "DTTTB");
        // the long walls, with seats under the windows: the books on one, on the other the bench of inks and the case of herbs
        along(Direction.SOUTH, 1, 1, f,
                "       f    v        ",
                "BB   BCBB   ===      ",
                "BC   BBCB          __",
                "CB   CBBB   v b    BC",
                "BBOS BBDBL STTTT SODB");
        along(Direction.NORTH, DEEP - 2, 1, f,
                "      vv      f      ",
                "__    ===   ====   ==",
                "BC          BDDB     ",
                "CB   b  i   CDDB   v ",
                "DBOS TTTT USBDDC SOTT");
        // Nolnoa's counter to the right of the door, and a rocking chair before the tree
        along(Direction.NORTH, 17, 3, f,
                "v  i ",
                "PDDDP");
        along(Direction.EAST, 1, 2, f,
                "BC  B",
                "CB  C",
                "BBo B",
                "BBT B");
        chair(6, 6);
        // lamps on long chains in the open hall, short ones under the floor above
        lamp(4, roofAt(4) - 2, 4, 8);
        lamp(4, roofAt(16) - 2, 16, 8);
        lamp(20, TWO - 1, 10, 1);
        lamp(15, TWO - 1, 2, 1);
        lamp(15, TWO - 1, 18, 1);
        // timbers up the bare walls of the hall, and a beam along them with bundles hung to dry
        for (int z : new int[]{1, DEEP - 2}) {
            for (int x : new int[]{2, 7}) for (int y = f + 6; y < roofAt(z) - 1; y++) set(x, y, z, Blocks.STRIPPED_DARK_OAK_LOG);
            for (int x = 1; x < HALL; x++) set(x, TWO - 1, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        }
        for (int z = 1; z < DEEP - 1; z++) set(1, TWO - 1, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
        for (int z = 1; z < DEEP - 1; z++) if (z % 3 == 1 && (z < 7 || z > 13)) set(2, TWO - 1, z, z % 2 == 0 ? Blocks.HANGING_ROOTS : Blocks.SPORE_BLOSSOM);
        for (int z = 14; z <= 15; z++) set(1, f + 4, z, Blocks.RED_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, Direction.EAST));
    }

    private void chair(int x, int z) {
        set(x, ONE + 1, z, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        for (int s = -1; s <= 1; s += 2) set(x, ONE + 1, z + s, Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, s < 0 ? Direction.NORTH : Direction.SOUTH));
        set(x - 1, ONE + 1, z + 1, ModBlocks.STOOL.get());
    }

    /** The second floor: where the pens are carved and the ink is boiled. */
    private void workshop() {
        int f = TWO, s = DEEP - 2, e = WIDE - 2;
        set(19, f + 1, 1, ModBlocks.PEN_BENCH.get());
        set(17, f + 1, 1, Blocks.CRAFTING_TABLE);
        set(21, f + 1, 2, Blocks.GRINDSTONE.defaultBlockState().setValue(GrindstoneBlock.FACE, AttachFace.FLOOR));
        along(Direction.SOUTH, 1, 9, f,
                "CB  BBC",
                "BB  CBB",
                "BDS BBDO");
        along(Direction.NORTH, s, 9, f,
                "    v   ",
                "__  === ",
                "BC     f",
                "CB  b  D",
                "BDS TTTD");
        set(18, f + 1, s, Blocks.SMOKER.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, Direction.NORTH));
        set(19, f + 1, s, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        set(20, f + 1, s, ModBlocks.WASHING_BARREL.get());
        // silverwood waiting to be carved
        for (int z = 16; z <= 18; z++) for (int y = 1; y <= (z == 16 ? 1 : 2); y++) set(e, f + y, z, ModBlocks.SILVERWOOD_LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        along(Direction.WEST, e, 7, f,
                "  v f  ",
                "_ === _",
                "B     C",
                "C v   B",
                "BOTMT B");
        lamp(20, THREE - 1, 4, 1);
        lamp(20, THREE - 1, 16, 1);
        lamp(12, THREE - 1, 2, 1);
        lamp(12, THREE - 1, s - 1, 1);
    }

    /** The third floor, under the roof: the store of dyes and inks. */
    private void store() {
        int f = THREE, e = WIDE - 2;
        along(Direction.SOUTH, 2, 10, f,
                " D         v",
                "DD KU ODDK U");
        along(Direction.NORTH, DEEP - 3, 10, f,
                "  v    D   ",
                "KDD OU DDK O");
        along(Direction.WEST, e, 4, f,
                "   _     _   ",
                " v B a a C   ",
                "TT DOPLPOB TT");
        // two open presses of jars standing out into the room
        for (int z : new int[]{4, 16}) for (int x = 18; x <= 19; x++) for (int y = 1; y <= 1; y++) { set(x, f + y, z, slab(true)); set(x, f + y + 1, z, vial()); }
        lamp(20, roofAt(8) - 2, 8, 3);
        lamp(20, roofAt(12) - 2, 12, 3);
    }
}
