package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.world.kalhn.KalhnTown.H;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

/** The outside of a house of Kalhn: its walls, the roof, the openings, what stands out from the wall, the door. */
final class KalhnHouse extends KalhnPart {
    KalhnHouse(KalhnTown town) { super(town); }

    /** The plaster of a house: one tone for each, crumbled down to the stone here and there. */
    static BlockState plaster(H h, int x, int y, int z) {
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

    static boolean timbered(H h) { return h.style == 3 || h.style == 5; }

    void walls(H h) {
        for (int x = h.x0; x <= h.x1; x++) for (int z = h.z0; z <= h.z1; z++) {
            boolean ex = x == h.x0 || x == h.x1, ez = z == h.z0 || z == h.z1;
            for (int y = Math.max(LOW, h.base - 3); y <= h.base; y++) set(x, y, z, masonry(x, y, z));
            for (int y = h.base + 1; y <= h.top; y++) {
                boolean deck = (y - h.floor) % STOREY == 0;
                if (!ex && !ez) { set(x, y, z, deck ? Blocks.SPRUCE_PLANKS.defaultBlockState() : AIR); continue; }
                if (y <= h.floor || (y == h.floor + 1 && hash(x, z, 4) < 0.8)) { set(x, y, z, masonry(x, y, z)); continue; }
                if (timbered(h) && y > h.floor + STOREY) {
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

    void roof(H h) {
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
        if (b1 - b0 >= 9 && span >= 8) for (int s = -1; s <= 1; s += 2) if (hash(h.x0 + s, h.z0, 190) < 0.7) for (int b = b0 + 3 + (b1 - b0 - 6) % 4 / 2; b <= b1 - 3; b += 4) dormer(h, s < 0 ? a0 : a1, -s, b);
        // a chimney beside the ridge
        if (chance(0.75)) {
            int b = chance(0.5) ? b0 + 1 : b1 - 1, a = a0 + 1 + rnd.nextInt(Math.max(1, span - 2)), peak = y0 + (span + 1) / 2 + 1 + rnd.nextInt(2);
            int x = h.alongX ? b : a, z = h.alongX ? a : b;
            for (int y = y0; y <= peak; y++) set(x, y, z, y > peak - 1 ? masonry(x, y, z) : (h.style < 5 ? Blocks.SMOOTH_SANDSTONE : Blocks.CALCITE).defaultBlockState());
            if (chance(0.3)) set(x, peak + 1, z, Blocks.CAMPFIRE);
            else set(x, peak + 1, z, Blocks.STONE_BRICK_WALL);
        }
    }

    /** A window in the slope of the roof, under a small gable of its own; {@code a} is the eaves, {@code in} the way up the slope from there. */
    private void dormer(H h, int a, int in, int b) {
        Direction to = h.alongX ? Direction.EAST : Direction.SOUTH;
        Block[] s = SLATE[h.roof];
        int y = h.top;
        // not into a neighbour's wall
        for (int c = b - 2; c <= b + 2; c++) for (int n = -1; n < 2; n++) if (n < 1 && !open(h.alongX ? c : a + n * in, y + 3, h.alongX ? a + n * in : c)) return;
        for (int k = -1; k <= 1; k++) put(h, a, y + 2, b + k, k == 0 ? Blocks.GLASS_PANE.defaultBlockState() : Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), false);
        put(h, a, y + 3, b, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), false);
        for (int n = -1; n < 3; n++) {
            put(h, a + n * in, y + 4, b, s[2].defaultBlockState(), true);
            if (n < 2) for (int k = -1; k <= 1; k += 2) put(h, a + n * in, y + 3, b + k, s[0].defaultBlockState().setValue(StairBlock.FACING, k < 0 ? to : to.getOpposite()), true);
        }
        // light behind the pane, not the slope
        put(h, a + in, y + 2, b, AIR, false);
    }

    private void put(H h, int a, int y, int b, BlockState s, boolean gently) {
        int x = h.alongX ? b : a, z = h.alongX ? a : b;
        if (gently && !open(x, y, z)) return;
        set(x, y, z, s);
    }

    void openings(H h) {
        boolean shutters = h.style % 2 == 0;
        Block shut = one(Blocks.SPRUCE_TRAPDOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.OAK_TRAPDOOR);
        for (int side = 0; side < 4; side++) {
            Direction out = WAYS[side];
            boolean onX = side < 2;
            int fix = side == 0 ? h.x1 : side == 1 ? h.x0 : side == 2 ? h.z1 : h.z0, from = onX ? h.z0 : h.x0, to = onX ? h.z1 : h.x1, len = to - from + 1;
            int door = side == h.side ? h.door : -99;
            if (door > 0) {
                int x = onX ? fix : door, z = onX ? door : fix;
                door(h, x, z, out);
            }
            int gap = len >= 8 ? 3 : 2, first = from + (len <= 5 ? len / 2 : len % gap == 0 ? 1 : 2);
            for (int f = h.base; f + STOREY <= h.top; f += STOREY) for (int t = first; t < to; t += gap + 1) {
                if (f == h.floor && Math.abs(t - door) < 2 || hash(t, f + side * 7, h.x0 + h.z0) < 0.16) continue;
                int x = onX ? fix : t, z = onX ? t : fix, ox = x + out.getStepX(), oz = z + out.getStepZ();
                if (!open(ox, f + 2, oz) || !open(ox, f + 3, oz) || ground[at(ox, oz)] > f + 1.6) continue;
                boolean tall = hash(h.x0, h.z0, 31) < 0.6;
                BlockState pane = Blocks.GLASS_PANE.defaultBlockState();
                set(x, f + 2, z, pane);
                if (tall) set(x, f + 3, z, pane);
                int top = tall ? 3 : 2;
                Direction right = out.getClockWise();
                if (!timbered(h) || f < h.floor + STOREY) for (int s = -1; s <= 1; s += 2) for (int y = 2; y <= top; y++) if (t + 1 <= to && t - 1 >= from)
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
        for (int f = h.base; f + STOREY <= h.top; f += STOREY) set((h.x0 + h.x1) / 2, f + STOREY - 1, (h.z0 + h.z1) / 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    /** What stands out from a wall: a course of stone or the ends of the beams where a floor is, sills, and timber in a wide gable. */
    void relief(H h) {
        int long0 = Math.max(h.x1 - h.x0, h.z1 - h.z0) + 1;
        if (long0 < 5) return;
        boolean stone = h.style % 3 != 1;
        for (int side = 0; side < 4; side++) {
            Direction out = WAYS[side], right = out.getClockWise();
            boolean onX = side < 2, gable = h.alongX == onX;
            int fix = side == 0 ? h.x1 : side == 1 ? h.x0 : side == 2 ? h.z1 : h.z0, from = onX ? h.z0 : h.x0, to = onX ? h.z1 : h.x1;
            for (int f = h.floor + STOREY; f <= h.top; f += STOREY) {
                if (f == h.top && !gable) continue;
                boolean course = stone == (f == h.floor + STOREY || f == h.top && h.top == h.floor + 2 * STOREY);
                for (int t = from; t <= to; t++) {
                    int x = (onX ? fix : t) + out.getStepX(), z = (onX ? t : fix) + out.getStepZ();
                    // not into the lamps, the trees or a neighbour, and high enough over the street for any hat
                    if (!open(x, f, z) || !open(x, f - 1, z) || use[at(x, z)] == KalhnTown.HOUSE || ground[at(x, z)] > f - 3.2) continue;
                    if (course) set(x, f, z, (h.style == 9 || h.style < 2 ? Blocks.ANDESITE_STAIRS : Blocks.STONE_BRICK_STAIRS).defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, out.getOpposite()));
                    else if ((t - from) % 2 == 0) set(x, f, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, out.getAxis()));
                    else set(x, f, z, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
                }
            }
            // sills under the windows of the upper floors, here and there with flowers on them
            for (int f = h.floor + STOREY; f + STOREY <= h.top; f += STOREY) for (int t = from; t <= to; t++) {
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

    void door(H h, int x, int z, Direction out) {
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
        for (int y = f + 1; y <= f + 3; y++) if (paved(ox, oz)) set(ox, y, oz, AIR);
        if (ground[at(ox, oz)] < f - 0.4) for (int y = (int) ground[at(ox, oz)]; y <= f; y++) set(ox, y, oz, y == f ? Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, out.getOpposite()) : masonry(ox, y, oz));
        int lx = ox + r.getStepX(), lz = oz + r.getStepZ();
        if (chance(0.6) && open(lx, f + 3, lz) && open(lx, f + 4, lz) && top(lx, lz) <= f) { set(lx, f + 4, lz, Blocks.SPRUCE_FENCE); set(lx, f + 3, lz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true)); }
    }

    /** Cellars, garrets without a stair and houses that are locked up can still be looked into through their windows: old things are kept there. */
    void lumber(H h) {
        int flights = 0;
        for (KalhnRooms q : town.rooms) if (q.h == h) flights = q.flights;
        for (int f = h.base; f + STOREY <= h.top; f += STOREY) {
            if (f >= h.floor && f <= h.floor + STOREY * flights) continue;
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

    private boolean wall(int x, int y, int z) {
        BlockState s = get(x, y, z);
        return s != null && !(s.getBlock() instanceof LeavesBlock) && s.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO);
    }

    /** The windows of a house, each a column of panes, with a wall within two blocks before all of it; {@code close} makes them wall. */
    int blind(H h, boolean close) {
        int n = 0;
        for (Direction out : WAYS) {
            boolean onX = out.getStepX() != 0;
            int fix = onX ? out.getStepX() > 0 ? h.x1 : h.x0 : out.getStepZ() > 0 ? h.z1 : h.z0;
            for (int t = onX ? h.z0 : h.x0; t <= (onX ? h.z1 : h.x1); t++) for (int y = h.base; y < HIGH - 1; y++) {
                int x = onX ? fix : t, z = onX ? t : fix, foot = y;
                boolean open = false;
                for (; y < HIGH - 1 && get(x, y, z) != null && get(x, y, z).getBlock() instanceof IronBarsBlock; y++)
                    // nor may the stair or the cupboard under it stand right behind it
                    open |= !wall(x + out.getStepX(), y, z + out.getStepZ()) && !wall(x + 2 * out.getStepX(), y, z + 2 * out.getStepZ()) && !wall(x - out.getStepX(), y, z - out.getStepZ()) && !(get(x - out.getStepX(), y, z - out.getStepZ()).getBlock() instanceof StairBlock);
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

    boolean holds(int x, int y, int z) {
        BlockState s = get(x, y, z);
        return s != null && (s.getBlock() instanceof IronBarsBlock || s.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO));
    }
}
