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
                    set(x, y, z, corner || y == ONE + 1 ? KalhnTown.masonry(wx, y, wz) : town.plaster(house, wx, y, wz));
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
            if (dx * dx + dy * dy + dz * dz > r * r || j < ONE || !inside(i, k) || j >= roofAt(k) - 1) continue;
            set(i, j, k, ModBlocks.SILVERWOOD_LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis));
        }
    }

    private void leaf(double x, double y, double z) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z);
        if (inside(i, k) && j < roofAt(k) - 1 && j > ONE + 3 && !(deck(i, k) && (j > TWO && j < TWO + 4 || j > THREE && j < THREE + 4)) && open(i, j, k)) set(i, j, k, ModBlocks.SILVERWOOD_LEAVES.get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
    }

    private void tree() {
        // roots over the grass
        for (int n = 0; n < 8; n++) {
            double a = n * Math.PI / 4 + rnd.nextDouble() * 0.5, len = 4.2 + rnd.nextDouble() * 1.8;
            for (double s = 1; s < len; s += 0.3) {
                double way = a + Math.sin(s * 0.9) * 0.25;
                log(TX + Math.cos(way) * s, ONE + 0.7 + 3.6 * Math.pow(Math.max(0, 1 - s / (len * 0.95)), 1.4), TZ + Math.sin(way) * s, 1.25 - 0.6 * s / len, Math.abs(Math.cos(way)) > 0.7 ? Direction.Axis.X : Direction.Axis.Z);
            }
        }
        // three stems wound about each other, which part high up
        for (int n = 0; n < 3; n++) {
            double px = 0, pz = 0;
            for (double y = ONE; y < EAVES + 7; y += 0.3) {
                double t = (y - ONE) / 22, a = n * 2 * Math.PI / 3 + (y - ONE) * 0.2;
                double off = 1.35 + Math.max(0, y - THREE) * 0.4, thick = 1.6 - 0.7 * t;
                px = TX + Math.cos(a) * off;
                pz = TZ + Math.sin(a) * off;
                log(px, y, pz, Math.max(0.75, thick), Direction.Axis.Y);
            }
            crown(px, EAVES + 7, pz);
        }
        // boughs reaching out over the floors
        double[][] boughs = {{12, 2.5, 8.5}, {14, 3.7, 8.5}, {16.5, 3.1, 7.5}, {17, 2.0, 7}, {18, 4.3, 7}, {23, 0.4, 7}, {24, 1.5, 6.5}, {24, 5.2, 7}, {21, 2.9, 9}, {24, 2.3, 8.5}, {23, 3.8, 8.5}};
        for (double[] b : boughs) {
            double y = b[0];
            for (double s = 1.5; s < b[2]; s += 0.35) {
                double a = b[1] + Math.sin(s * 0.8) * 0.22;
                y += 0.13;
                double x = TX + Math.cos(a) * s, z = TZ + Math.sin(a) * s;
                log(x, y, z, 0.62, Math.abs(Math.cos(a)) > 0.7 ? Direction.Axis.X : Direction.Axis.Z);
                if (s > 3.5) for (int n = 0; n < 2; n++) if (rnd.nextDouble() < 0.4) leaf(x + rnd.nextGaussian(), y + rnd.nextGaussian() * 0.8 + 0.3, z + rnd.nextGaussian());
            }
            crown(TX + Math.cos(b[1]) * b[2], y, TZ + Math.sin(b[1]) * b[2]);
        }
    }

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

    private void crown(double x, double y, double z) {
        for (int n = 0; n < 11; n++) leaf(x + rnd.nextGaussian() * 1.3, y + rnd.nextGaussian() * 0.9, z + rnd.nextGaussian() * 1.3);
    }

    private void stairs() {
        for (int x = 1; x < WIDE - 1; x++) for (int z = 1; z < DEEP - 1; z++) {
            double r = far(x, z);
            if (r < 3.0 || r > WELL) continue;
            double a = Math.atan2(z + 0.5 - TZ, x + 0.5 - TX);
            if (a < 0) a += 2 * Math.PI;
            if (a >= START) step(x, z, r, (a - START) / FIRST, ONE, (TWO - ONE) * 2);
            step(x, z, r, a / (2 * Math.PI), TWO, (THREE - TWO) * 2);
        }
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

    /** Drawers one over the other, their knobs toward the room. */
    private void drawers(int x, int z, int f, int high, Direction to) {
        for (int y = 1; y <= high; y++) set(x, f + y, z, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, to));
    }

    private BlockState vial() {
        var inks = InkVialBlock.INK.getPossibleValues().toArray();
        BlockState s = ModBlocks.INK_VIAL.get().defaultBlockState().setValue(InkVialBlock.FILL, 1 + rnd.nextInt(3));
        return s.setValue(InkVialBlock.INK, (com.fimkov.witchsatelier.glyph.ink.InkType) inks[rnd.nextInt(inks.length)]);
    }

    private BlockState jar() {
        return switch (rnd.nextInt(8)) {
            case 0 -> Blocks.BREWING_STAND.defaultBlockState();
            case 1 -> Blocks.POTTED_FERN.defaultBlockState();
            case 2 -> ModBlocks.INKWELL.get().defaultBlockState();
            case 3 -> Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3);
            case 4 -> Blocks.FLOWER_POT.defaultBlockState();
            default -> vial();
        };
    }

    /** A shelf on the wall behind: a board with jars on it. */
    private void shelf(int x, int y, int z) {
        set(x, y, z, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        set(x, y + 1, z, jar());
    }

    private void books(int x, int z, int f, int high) { for (int y = 1; y <= high; y++) set(x, f + y, z, Blocks.BOOKSHELF); }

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
        for (int z = 8; z <= 12; z++) { drawers(WIDE - 2, z, f, 2, Direction.WEST); set(WIDE - 2, f + 3, z, jar()); if (z != 10) shelf(WIDE - 2, f + 4, z); }
        // the long walls: books and drawers on one, wares and spices on the other
        for (int x = 1; x < WIDE - 2; x++) {
            boolean window = Math.abs(x - 4) == 0 || Math.abs(x - 11) == 0 || Math.abs(x - 18) == 0;
            if (x >= 6 && x <= 9) books(x, 1, f, 4);
            else { drawers(x, 1, f, 1, Direction.SOUTH); set(x, f + 2, 1, jar()); if (!window) shelf(x, f + 4, 1); }
            if (x >= 13 && x <= 16) { drawers(x, DEEP - 2, f, 3, Direction.NORTH); set(x, f + 4, DEEP - 2, jar()); }
            else { drawers(x, DEEP - 2, f, 1, Direction.NORTH); set(x, f + 2, DEEP - 2, jar()); if (!window) shelf(x, f + 4, DEEP - 2); }
        }
        // Nolnoa's counter to the right of the door, and a rocking chair before the tree
        for (int x = 3; x <= 7; x++) { set(x, f + 1, 17, x % 2 == 1 ? Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.NORTH) : Blocks.SPRUCE_PLANKS.defaultBlockState()); if (x != 5) set(x, f + 2, 17, x == 4 ? ModBlocks.INKWELL.get().defaultBlockState() : vial()); }
        for (int z = 2; z <= 6; z++) if (z != 4) books(1, z, f, 4); else { drawers(1, z, f, 1, Direction.EAST); set(1, f + 2, z, Blocks.POTTED_BLUE_ORCHID); }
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
        set(x - 1, ONE + 1, z + 1, Blocks.RED_WOOL);
    }

    /** The second floor: where the pens are carved and the ink is boiled. */
    private void workshop() {
        int f = TWO, s = DEEP - 2, e = WIDE - 2;
        set(19, f + 1, 1, ModBlocks.PEN_BENCH.get());
        set(17, f + 1, 1, Blocks.CRAFTING_TABLE);
        set(21, f + 1, 2, Blocks.GRINDSTONE.defaultBlockState().setValue(GrindstoneBlock.FACE, AttachFace.FLOOR));
        for (int x = 9; x <= 16; x++) if (x != 11) books(x, 1, f, 3); else { drawers(x, 1, f, 1, Direction.SOUTH); set(x, f + 2, 1, jar()); }
        for (int x = 9; x <= 16; x++) { drawers(x, s, f, 1, Direction.NORTH); set(x, f + 2, s, jar()); if (x != 11) shelf(x, f + 4, s); }
        set(18, f + 1, s, Blocks.SMOKER.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, Direction.NORTH));
        set(19, f + 1, s, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        set(20, f + 1, s, ModBlocks.WASHING_BARREL.get());
        // silverwood waiting to be carved
        for (int z = 16; z <= 18; z++) for (int y = 1; y <= (z == 16 ? 1 : 2); y++) set(e, f + y, z, ModBlocks.SILVERWOOD_LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        for (int z = 7; z <= 13; z++) { set(e, f + 1, z, z == 10 ? Blocks.CARTOGRAPHY_TABLE.defaultBlockState() : Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.WEST)); set(e, f + 2, z, jar()); shelf(e, f + 4, z); }
        lamp(20, THREE - 1, 4, 1);
        lamp(20, THREE - 1, 16, 1);
        lamp(12, THREE - 1, 2, 1);
        lamp(12, THREE - 1, s - 1, 1);
    }

    /** The third floor, under the roof: the store of dyes and inks. */
    private void store() {
        int f = THREE, e = WIDE - 2;
        for (int z : new int[]{2, DEEP - 3}) for (int x = 10; x <= 21; x++) set(x, f + 1, z, x % 3 == 0 ? Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, z == 2 ? Direction.SOUTH : Direction.NORTH) : Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, z == 2 ? Direction.SOUTH : Direction.NORTH));
        for (int z = 4; z <= 16; z++) {
            if (z >= 9 && z <= 11) { set(e, f + 1, z, z == 10 ? Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.WEST) : Blocks.SPRUCE_PLANKS.defaultBlockState()); if (z != 10) set(e, f + 2, z, Blocks.AMETHYST_CLUSTER); continue; }
            set(e, f + 1, z, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.WEST));
            for (int y = 2; y <= 4; y += 2) if (roofAt(z) - 2 > f + y) { if (y > 2) set(e, f + y - 1, z, slab(true)); set(e, f + y, z, vial()); }
        }
        // two open presses of jars standing out into the room
        for (int z : new int[]{4, 16}) for (int x = 18; x <= 19; x++) for (int y = 1; y <= 1; y++) { set(x, f + y, z, slab(true)); set(x, f + y + 1, z, vial()); }
        lamp(20, roofAt(8) - 2, 8, 3);
        lamp(20, roofAt(12) - 2, 12, 3);
    }
}
