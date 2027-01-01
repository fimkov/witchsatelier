package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.world.kalhn.KalhnTown.H;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

import java.util.ArrayList;
import java.util.List;

/** The outside of a house of Kalhn: its walls, the roof, the openings, the courses along the floors, the door. What hangs and stands before the walls is {@link KalhnFront}. */
final class KalhnHouse extends KalhnPart {
    KalhnHouse(KalhnTown town) { super(town); }

    /** The plaster of a house: one tone for each. Walls are one block thick, so what is seen of it outside is seen inside too. */
    static BlockState plaster(H h, int x, int y, int z) {
        return (switch (h.style) {
            case 0, 1 -> Blocks.SMOOTH_SANDSTONE;
            case 2, 3, 4 -> Blocks.SMOOTH_QUARTZ;
            case 5, 6 -> Blocks.CALCITE;
            case 7, 8 -> Blocks.MUSHROOM_STEM;
            default -> Blocks.STONE_BRICKS;
        }).defaultBlockState();
    }

    static boolean timbered(H h) { return h.style == 3 || h.style == 5 || (h.style == 0 || h.style == 7) && hash(h.x0, h.z1, 201) < 0.7; }

    /** The dressed stone of a house: its corners and the course at the foot of its walls. */
    static Block dressed(H h) { return h.style != 9 && hash(h.x1, h.z0, 202) < 0.7 ? Blocks.STONE_BRICKS : Blocks.TUFF_BRICKS; }

    /** The rough wall under the ground floor: one stone, in it large patches of a second, moss at the foot. */
    private BlockState rough(H h, int x, int y, int z) {
        double t = noise((x + z) / 4.0, y / 2.5, 203 + h.x0);
        return (t > 0.78 ? Blocks.ANDESITE : t < 0.2 ? Blocks.COBBLESTONE : y < h.base + 3 && t > 0.62 ? Blocks.MOSSY_STONE_BRICKS : dressed(h) == Blocks.TUFF_BRICKS ? Blocks.TUFF_BRICKS : Blocks.STONE_BRICKS).defaultBlockState();
    }

    /** What the wall of a house is made of at this place. */
    BlockState skin(H h, int x, int y, int z) {
        boolean ex = x == h.x0 || x == h.x1, corner = ex && (z == h.z0 || z == h.z1), deck = (y - h.floor) % STOREY == 0;
        if (y < h.floor) return corner ? dressed(h).defaultBlockState() : rough(h, x, y, z);
        if (y <= h.floor + 1) return dressed(h).defaultBlockState();
        if (timbered(h) && y > h.floor + STOREY) {
            if (corner || !deck && y != h.top && (ex ? z - h.z0 : x - h.x0) % 3 == 0) return Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState();
            if (deck || y == h.top) return Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, ex ? Direction.Axis.Z : Direction.Axis.X);
            return (h.style == 3 ? Blocks.SMOOTH_QUARTZ : h.style == 7 ? Blocks.MUSHROOM_STEM : Blocks.SMOOTH_SANDSTONE).defaultBlockState();
        }
        // dressed stones up the corners; only there, for what is beside them is seen from inside too
        return corner ? dressed(h).defaultBlockState() : plaster(h, x, y, z);
    }

    void walls(H h) {
        for (int x = h.x0; x <= h.x1; x++) for (int z = h.z0; z <= h.z1; z++) {
            boolean in = x > h.x0 && x < h.x1 && z > h.z0 && z < h.z1;
            for (int y = Math.max(LOW, h.base - 3); y <= h.base; y++) set(x, y, z, in ? masonry(x, y, z) : skin(h, x, y, z));
            for (int y = h.base + 1; y <= h.top; y++) set(x, y, z, !in ? skin(h, x, y, z) : (y - h.floor) % STOREY == 0 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : AIR);
        }
    }

    static final Block[][] SLATE = {
            {Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_SLAB},
            {Blocks.TUFF_BRICK_STAIRS, Blocks.TUFF_BRICKS, Blocks.TUFF_BRICK_SLAB},
            {Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_SLAB},
            {Blocks.COBBLED_DEEPSLATE_STAIRS, Blocks.COBBLED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE_SLAB},
            {Blocks.POLISHED_TUFF_STAIRS, Blocks.POLISHED_TUFF, Blocks.POLISHED_TUFF_SLAB}};
    /** What each of them is mended with: a stone near to it in tone, so that it reads as a patch and not as a lost block. */
    private static final Block[][] PATCH = {SLATE[3], SLATE[4], {Blocks.MOSSY_STONE_BRICK_STAIRS, Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_STONE_BRICK_SLAB}, SLATE[0], SLATE[1]};

    void roof(H h) {
        from(h.x0, h.z0, 191);
        int a0 = h.alongX ? h.z0 : h.x0, a1 = h.alongX ? h.z1 : h.x1, b0 = h.alongX ? h.x0 : h.z0, b1 = h.alongX ? h.x1 : h.z1;
        int span = a1 - a0 + 1, y0 = h.top, rise = (span + 1) / 2;
        // the ends of some roofs lean back at the top
        int hip = b1 - b0 > span && hash(h.x1, h.z0, 204) < 0.35 ? rise - 2 : 99;
        boolean boards = hash(h.x0, h.z1, 205) < 0.65;
        Direction up = h.alongX ? Direction.SOUTH : Direction.EAST, on = h.alongX ? Direction.EAST : Direction.SOUTH;
        for (int k = 0; k <= rise; k++) {
            int lo = a0 - 1 + k, hi = a1 + 1 - k, y = y0 + k, back = Math.max(0, k - hip);
            for (int b = b0 - 1 + back; b <= b1 + 1 - back; b++) {
                boolean edge = b < b0 || b > b1, end = b == b0 - 1 + back || b == b1 + 1 - back;
                // patches where it was mended with other slate, and along the gable a board of wood
                Block[] s = edge && boards ? BOARDS : (noise(b / 2.5, k / 2.0 + (lo < (a0 + a1) / 2 ? 0 : 40), 17 + h.x0) < 0.88 ? SLATE : PATCH)[h.roof];
                if (lo > hi) continue;
                if (lo == hi) { put(h, lo, y, b, s[2].defaultBlockState(), edge); continue; }
                put(h, lo, y, b, s[0].defaultBlockState().setValue(StairBlock.FACING, up), edge || k == 0);
                put(h, hi, y, b, s[0].defaultBlockState().setValue(StairBlock.FACING, up.getOpposite()), edge || k == 0);
                if (back > 0 && end) { for (int a = lo + 1; a < hi; a++) put(h, a, y, b, SLATE[h.roof][0].defaultBlockState().setValue(StairBlock.FACING, b < (b0 + b1) / 2 ? on : on.getOpposite()), true); continue; }
                if (!edge) for (int a = lo + 1; a < hi; a++) {
                    int x = h.alongX ? b : a, z = h.alongX ? a : b;
                    if (b == b0 || b == b1) set(x, y, z, gable(h, a, y, a0, a1, h.alongX ? Direction.Axis.Z : Direction.Axis.X));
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
            // on the ceiling, not through it
            for (int y = y0 + 1; y <= peak; y++) set(x, y, z, y > peak - 1 ? masonry(x, y, z) : (h.style < 5 ? Blocks.SMOOTH_SANDSTONE : Blocks.CALCITE).defaultBlockState());
            if (chance(0.3)) set(x, peak + 1, z, Blocks.CAMPFIRE);
            else set(x, peak + 1, z, Blocks.STONE_BRICK_WALL);
        }
    }

    private static final Block[] BOARDS = {Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_SLAB};

    /** The gable at this place: studs with plaster between, boards, or plaster with a king post and a tie beam; a small window high up in each. */
    private static BlockState gable(H h, int a, int y, int a0, int a1, Direction.Axis along) {
        int span = a1 - a0 + 1, rise = (span + 1) / 2, tie = h.top + Math.max(2, rise / 2 - 1), mid = (a0 + a1) / 2;
        boolean post = a == mid || span % 2 == 0 && a == mid + 1;
        BlockState log = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), lying = log.setValue(RotatedPillarBlock.AXIS, along);
        if (post && y == tie + 1 && rise > 4) return Blocks.GLASS_PANE.defaultBlockState();
        if (y == tie || y == h.top) return lying;
        double kind = hash(h.x1, h.z1, 206);
        if (timbered(h) ? (a - a0) % 3 == 0 : post && y < tie && kind >= 0.35) return log;
        if (!timbered(h) && kind < 0.35) return Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
        return timbered(h) && h.style != 5 ? plaster(h, a, y, 0) : (h.style == 5 || h.style == 9 ? Blocks.SMOOTH_SANDSTONE.defaultBlockState() : plaster(h, a, y, 0));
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
        strict = true;
        for (int side = 0; side < 4; side++) {
            Direction out = WAYS[side];
            boolean onX = side < 2;
            int fix = side == 0 ? h.x1 : side == 1 ? h.x0 : side == 2 ? h.z1 : h.z0, from = onX ? h.z0 : h.x0, to = onX ? h.z1 : h.x1, len = to - from + 1;
            int door = side == h.side ? h.door : -99;
            if (door > 0) {
                int x = onX ? fix : door, z = onX ? door : fix;
                door(h, x, z, out);
            }
            // two or three to a wall, evenly, clear of the corners
            int n = 1 + (len - 5) / 4 + (len % 4 == 0 ? 1 : 0), step = n > 1 ? Math.min(4, (len - 5) / (n - 1)) : 1, first = from + (len - 1 - (n - 1) * step) / 2;
            for (int f = h.base; f + STOREY <= h.top; f += STOREY) for (int t = first, k = 0; k < n; t += step, k++) {
                if (f == h.floor && Math.abs(t - door) < 3 || hash(t, f + side * 7, h.x0 + h.z0) < 0.16) continue;
                int x = onX ? fix : t, z = onX ? t : fix;
                if (looks(h, x, f, z, out)) window(h, x, f, z, out);
            }
        }
        strict = false;
        // a lamp on every floor, for the windows at night
        for (int f = h.base; f + STOREY <= h.top; f += STOREY) set((h.x0 + h.x1) / 2, f + STOREY - 1, (h.z0 + h.z1) / 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    /** Whether one would see out here: air before the wall, no other wall close to it, the ground not too high, and nothing right behind it. */
    private boolean looks(H h, int x, int f, int z, Direction out) {
        int dx = out.getStepX(), dz = out.getStepZ();
        for (int y = f + 2; y <= f + 3; y++) if (!open(x + dx, y, z + dz) || wall(x - dx, y, z - dz)) return false;
        // a lantern of the street that hangs there would shine in
        for (int y = f + 2; y <= f + 5; y++) if (get(x + dx, y, z + dz) != null && get(x + dx, y, z + dz).is(Blocks.LANTERN)) return false;
        if (crossed(x, f + 2, f + 3, z, out) || dead(h, x, f + 2, f + 3, z, out) || strict && faced(x, f + 2, z, dx, dz) && faced(x, f + 3, z, dx, dz) || last && grim(x, f, z, out)) return false;
        return ground[at(x + dx, z + dz)] <= f + 1.6;
    }

    /** How far one sees straight out of a window from {@code y0} to {@code y1}, up to six blocks: to where a wall or a roof covers all of its height and a block more to either hand. */
    private int view(int x, int y0, int y1, int z, Direction out) {
        Direction r = out.getClockWise();
        int most = 0;
        for (int y = y0; y <= y1; y++) for (int s = -1; s <= 1; s++) {
            int n = 1;
            while (n < 6 && !stops(get(x + n * out.getStepX() + (n > 1 ? s * r.getStepX() : 0), y, z + n * out.getStepZ() + (n > 1 ? s * r.getStepZ() : 0)))) n++;
            most = Math.max(most, n);
        }
        return most;
    }

    /**
     * Whether there is nothing to see from a window but the bare wall of a neighbour across a gap of five blocks at most: no window of theirs,
     * no shutters, no street to either hand; or that a house hangs over half of the glass, or a covered bridge ends at it. Looked at from the glass, as wide as one sees from a step behind it.
     */
    boolean grim(int x, int f, int z, Direction out) {
        Direction r = out.getClockWise();
        int bare = 0, all = 0, ox = x + out.getStepX(), oz = z + out.getStepZ();
        if (wall(ox, f + 2, oz) || wall(ox, f + 3, oz)) return true;
        boolean shut = true;
        for (int n = 0; n < 2; n++) for (int s = -1; s < 2; s += 2) shut &= wall(ox + n * out.getStepX() + s * r.getStepX(), f + 2, oz + n * out.getStepZ() + s * r.getStepZ());
        if (shut) return true;
        for (int s = -3; s <= 3; s++) for (int v = -2; v <= 2; v++) {
            double a = s * 0.24, up = v * 0.2, dx = out.getStepX() * Math.cos(a) + r.getStepX() * Math.sin(a), dz = out.getStepZ() * Math.cos(a) + r.getStepZ() * Math.sin(a);
            boolean wall = false;
            for (double d = 0.6; d < 5.5; d += 0.2) {
                int cx = (int) Math.floor(x + 0.5 + d * dx), cy = (int) Math.floor(f + 3 + d * up), cz = (int) Math.floor(z + 0.5 + d * dz);
                if (open(cx, cy, cz)) continue;
                wall = wall(cx, cy, cz) && use[at(cx, cz)] == KalhnTown.HOUSE;
                break;
            }
            all++;
            if (wall) bare++; else if (Math.abs(s) < 2 && Math.abs(v) < 2) return false;
        }
        return bare > 0.7 * all;
    }

    /** Whether a wall or a roof stands straight before this place, four blocks off or less. */
    private boolean faced(int x, int y, int z, int dx, int dz) { for (int n = 1; n < 5; n++) if (stops(get(x + n * dx, y, z + n * dz))) return true; return false; }

    private boolean stops(BlockState s) { return solid(s) || s != null && (s.getBlock() instanceof StairBlock || s.getBlock() instanceof SlabBlock); }

    /** A window must see further than this. Only a front may look at the house across a lane, for there is nothing else before it. */
    private int near(H h, Direction out) { return !town.houses.contains(h) ? 2 : out == WAYS[h.side] ? 3 : strict ? 5 : 4; }

    /** While there is a choice still: then a window at a side looks out further yet. */
    private boolean strict;

    /** Once every house stands and is furnished: only then it shows what is to be seen from a window. */
    private boolean last;

    boolean dead(H h, int x, int y0, int y1, int z, Direction out) { return view(x, y0, y1, z, out) <= near(h, out); }

    /** Whether a step of a stair, or its underside, stands right behind a part of the window. */
    boolean crossed(int x, int y0, int y1, int z, Direction out) {
        for (int y = y0; y <= y1; y++) if (get(x - out.getStepX(), y, z - out.getStepZ()) != null && get(x - out.getStepX(), y, z - out.getStepZ()).is(Blocks.SPRUCE_STAIRS)) return true;
        return false;
    }

    /** Some houses have their windows in a frame of timber. */
    static boolean framed(H h) { return !timbered(h) && h.style % 2 == 1 && hash(h.x1, h.z1, 12) < 0.6; }

    /** What its windows have: below 0.6 shutters, over 0.72 little roofs, on plain plaster both. */
    static double trim(H h) { return hash(h.x1, h.z0, 305); }

    static boolean shuttered(H h) { return !framed(h) && (trim(h) < 0.6 || trim(h) > 0.72 && !timbered(h) && h.style != 9); }

    static final Block FRAME = Blocks.STRIPPED_SPRUCE_LOG;

    static BlockState shutter(H h, Direction out) {
        Block b = new Block[]{Blocks.SPRUCE_TRAPDOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.OAK_TRAPDOOR}[(int) (3 * hash(h.x0, h.z0, 193))];
        return b.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, out);
    }

    private void window(H h, int x, int f, int z, Direction out) {
        Direction right = out.getClockWise();
        int rx = right.getStepX(), rz = right.getStepZ(), top = 3;
        for (int y = 2; y <= top; y++) set(x, f + y, z, f < h.floor && hash(h.x0, h.z0, 207) < 0.5 ? Blocks.IRON_BARS : Blocks.GLASS_PANE);
        // whole or not at all, for it shows inside too
        if (framed(h)) {
            BlockState lintel = FRAME.defaultBlockState().setValue(RotatedPillarBlock.AXIS, right.getAxis());
            for (int s = -1; s <= 1; s++) set(x + s * rx, f + top + 1, z + s * rz, lintel);
            for (int s = -1; s <= 1; s += 2) for (int y = 2; y <= top; y++) set(x + s * rx, f + y, z + s * rz, FRAME);
        }
    }

    /** A neighbour's roof may have cut through a window: a pane that holds on to nothing gives way to the wall. */
    void mend(H h) {
        for (int x = h.x0; x <= h.x1; x++) for (int z = h.z0; z <= h.z1; z++) for (int y = h.base; y < HIGH; y++) {
            if (!pane(x, y, z) || holds(x - 1, y, z) && holds(x + 1, y, z) || holds(x, y, z - 1) && holds(x, y, z + 1)) continue;
            set(x, y, z, y > h.top ? plaster(h, x, y, z) : skin(h, x, y, z));
        }
    }

    boolean pane(int x, int y, int z) { return get(x, y, z) != null && get(x, y, z).getBlock() instanceof IronBarsBlock; }

    static int wallX(H h, int side, int t) { return side == 0 ? h.x1 : side == 1 ? h.x0 : t; }

    static int wallZ(H h, int side, int t) { return side == 2 ? h.z1 : side == 3 ? h.z0 : t; }

    /** How far the nearest window or the door of this storey is along the wall. */
    int near(H h, int side, int f, int t) {
        int out = f == h.floor && side == h.side ? Math.abs(t - h.door) : 99, from = side < 2 ? h.z0 : h.x0, to = side < 2 ? h.z1 : h.x1;
        for (int q = from; q <= to; q++) if (pane(wallX(h, side, q), f + 2, wallZ(h, side, q))) out = Math.min(out, Math.abs(q - t));
        return out;
    }

    /** One more window in this wall, as far from the others and the corners as can be, {@code apart} at least. */
    private boolean more(H h, int side, int f, int apart) {
        int from = side < 2 ? h.z0 : h.x0, to = side < 2 ? h.z1 : h.x1, best = -1, most = 0;
        for (int t = from + 2; t < to - 1; t++) {
            int far = Math.min(2 * near(h, side, f, t), 3 * Math.min(t - from, to - t));
            if (near(h, side, f, t) < apart || far <= most || !looks(h, wallX(h, side, t), f, wallZ(h, side, t), WAYS[side])) continue;
            most = far;
            best = t;
        }
        if (best < 0) return false;
        window(h, wallX(h, side, best), f, wallZ(h, side, best), WAYS[side]);
        return true;
    }

    /** The windows of a storey. */
    int panes(H h, int side, int f) {
        int n = 0;
        for (int t = side < 2 ? h.z0 : h.x0; t <= (side < 2 ? h.z1 : h.x1); t++) if (pane(wallX(h, side, t), f + 2, wallZ(h, side, t))) n++;
        return n;
    }

    /** Windows for the storeys that have too few of them, two for a large room, and for the long blank pieces of the front; where there can be none, shutters that are closed. */
    void light(H h) {
        last = true;
        blind(h, true);
        int broad = (h.side < 2 ? h.z1 - h.z0 : h.x1 - h.x0) - 1;
        for (int f = h.floor; f + STOREY <= h.top; f += STOREY) {
            strict = true;
            while (more(h, h.side, f, 4)) ;
            // a broad front has two at least
            while (broad > 6 && panes(h, h.side, f) < 2 && more(h, h.side, f, 3)) ;
            strict = false;
            if (panes(h, h.side, f) == 0 && !more(h, h.side, f, 3) && f > h.floor) more(h, h.side, f, 2);
            int want = (h.x1 - h.x0 - 1) * (h.z1 - h.z0 - 1) < 49 ? 1 : 2;
            for (int apart = 4; apart > 1; apart--) for (int side = 0; side < 4; side++) {
                int all = 0;
                for (int s = 0; s < 4; s++) all += panes(h, s, f);
                // beside the frame of the door stays a piece of wall
                strict = all > 0;
                if (all < want) more(h, side, f, f == h.floor && side == h.side ? Math.max(3, apart) : apart);
                strict = false;
            }
            if (panes(h, h.side, f) == 0) closed(h, f);
        }
        // where there is no wall for one beside the door the light comes in over it
        int all = 0;
        for (int side = 0; side < 4; side++) all += panes(h, side, h.floor);
        if (all == 0) set(h.doorX, h.floor + 3, h.doorZ, Blocks.GLASS_PANE);
    }

    /** The dark timber of most houses. */
    private static final Block TIMBER = Blocks.STRIPPED_DARK_OAK_LOG;

    /** Whether this place of a wall is a post or a beam. */
    boolean timber(int x, int y, int z) { return get(x, y, z).is(TIMBER) || get(x, y, z).is(FRAME); }

    /**
     * No wide piece of a wall stays one blank field: posts part it, under a beam from corner to corner, of dark or of light timber; or
     * they are of the dressed stone of the house. A piece that is wide enough keeps a field in its middle for shutters.
     */
    void frame(H h) {
        double kind = hash(h.x1, h.z1, 208);
        boolean light = framed(h) || !timbered(h) && kind < 0.35, stone = !light && !timbered(h) && kind < 0.6;
        BlockState post = (light ? FRAME : stone ? dressed(h) : TIMBER).defaultBlockState();
        // from the top down: the beam a storey stands on is the upper one of that below
        for (int side = 0; side < 4; side++) for (int f = h.floor + (h.top - h.floor) / STOREY * STOREY - STOREY, on = 0; f >= h.floor; f -= STOREY) {
            if (timbered(h) && f > h.floor) continue;
            int from = side < 2 ? h.z0 : h.x0, to = side < 2 ? h.z1 : h.x1;
            // a very broad wall has the beam in any case
            boolean any = to - from > 9;
            // and a front of plaster one between its storeys, whatever it is built of
            boolean belt = side == h.side && h.style != 9 && !timbered(h);
            boolean after = false;
            for (int t = from + 1, a = t; t <= to; t++) {
                boolean glass = pane(wallX(h, side, t), f + 2, wallZ(h, side, t)), door = f == h.floor && side == h.side && Math.abs(t - h.door) < 2;
                if (t < to && !glass && !door) continue;
                // two pairs of shutters fill a piece of four
                if (t - a > (after && glass ? 4 : shuttered(h) ? 3 : 2) && seen(h, side, f, a, t - 1)) { any = true; posts(h, side, f, a, t - 1, post, stone || on > 0); }
                a = t + 1;
                after = glass;
            }
            // over the ground floor they stand on a beam too
            if (any && !stone || belt) for (int t = from + 1; t < to; t++) for (int y = f > h.floor ? 0 : 4; y < 5 - on; y += 4)
                if (wall(wallX(h, side, t), f + y, wallZ(h, side, t))) set(wallX(h, side, t), f + y, wallZ(h, side, t), (stone ? TIMBER.defaultBlockState() : post).setValue(RotatedPillarBlock.AXIS, side < 2 ? Direction.Axis.Z : Direction.Axis.X));
            on = any && !stone || belt ? 1 : 0;
        }
    }

    private boolean seen(H h, int side, int f, int a, int b) {
        int n = 0;
        for (int t = a; t <= b; t++) if (open(wallX(h, side, t) + WAYS[side].getStepX(), f + 3, wallZ(h, side, t) + WAYS[side].getStepZ())) n++;
        return n > (b - a) / 2 + 1;
    }

    private void posts(H h, int side, int f, int a, int b, BlockState post, boolean high) {
        int w = b - a + 1, n = Math.max(1, w / 4);
        List<Integer> at = new ArrayList<>();
        if (w > 6 && w < 10 && hash(wallX(h, side, a), wallZ(h, side, a) + f, 209) < 0.5) { int m = a + (w - 4) / 2; at.add(m - 1); at.add(m + 4); }
        else for (int k = 1; k <= n; k++) at.add(a + Math.round(k * (w + 1) / (float) (n + 1)) - 1);
        for (int t : at) for (int y = f == h.floor ? 2 : post.getBlock() instanceof RotatedPillarBlock ? 1 : 0; y < (high ? 5 : 4); y++) if (wall(wallX(h, side, t), f + y, wallZ(h, side, t))) set(wallX(h, side, t), f + y, wallZ(h, side, t), post);
    }

    /** A pair of closed shutters on the front, as near to its middle as there is room. */
    private void closed(H h, int f) {
        Direction out = WAYS[h.side];
        int from = h.side < 2 ? h.z0 : h.x0, to = h.side < 2 ? h.z1 : h.x1, best = -1;
        // beside the door a piece of wall stays between, if there is as much
        for (int gap = 1; gap >= 0 && best < 0; gap--) for (int t = from + 1; t < to - 1; t++) {
            boolean ok = f > h.floor || t > h.door + 1 + gap || t < h.door - 2 - gap;
            for (int s = 0; s < 2; s++) for (int y = 2; y < 4; y++) ok &= open(wallX(h, h.side, t + s) + out.getStepX(), f + y, wallZ(h, h.side, t + s) + out.getStepZ());
            if (ok && (best < 0 || Math.abs(2 * t + 1 - from - to) < Math.abs(2 * best + 1 - from - to))) best = t;
        }
        if (best < 0) return;
        for (int s = 0; s < 2; s++) {
            for (int y = 2; y < 4; y++) set(wallX(h, h.side, best + s) + out.getStepX(), f + y, wallZ(h, h.side, best + s) + out.getStepZ(), shutter(h, out));
        }
    }

    private boolean runs(int x, int f, int z) { return open(x, f, z) && open(x, f - 1, z) && use[at(x, z)] != KalhnTown.HOUSE && ground[at(x, z)] <= f - 3.2; }

    /** What stands out from a wall where a floor is: a course of stone, or the ends of the beams. */
    void relief(H h) {
        boolean stone = h.style % 3 != 1;
        for (int side = 0; side < 4; side++) {
            Direction out = WAYS[side];
            boolean onX = side < 2, gable = h.alongX == onX;
            int fix = side == 0 ? h.x1 : side == 1 ? h.x0 : side == 2 ? h.z1 : h.z0, from = onX ? h.z0 : h.x0, to = onX ? h.z1 : h.x1;
            for (int f = h.floor; f <= h.top; f += STOREY) {
                if (f == h.top && !gable) continue;
                boolean course = f == h.floor || stone == (f == h.floor + STOREY || f == h.top && h.top == h.floor + 2 * STOREY);
                // not into a neighbour, and high enough over the street for any hat; a mere stump of one is worse than none
                int length = 0;
                for (int t = from; t <= to; t++) if (runs((onX ? fix : t) + out.getStepX(), f, (onX ? t : fix) + out.getStepZ())) length++;
                if (length < to - from - 1) continue;
                for (int t = from; t <= to; t++) {
                    int x = (onX ? fix : t) + out.getStepX(), z = (onX ? t : fix) + out.getStepZ();
                    if (!runs(x, f, z)) continue;
                    if (course) set(x, f, z, (h.style == 9 || h.style < 2 ? Blocks.ANDESITE_STAIRS : Blocks.STONE_BRICK_STAIRS).defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, out.getOpposite()));
                    else if ((t - from) % 2 == 0) set(x, f, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, out.getAxis()));
                    else set(x, f, z, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
                }
            }
        }
    }

    void door(H h, int x, int z, Direction out) {
        from(h.x0, h.z0, 192);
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
            if (wx >= h.x0 && wx <= h.x1 && wz >= h.z0 && wz <= h.z1) set(wx, f + y, wz, y == 3 && k == 0 && h.style > 1 ? Blocks.CHISELED_STONE_BRICKS : dressed(h));
        }
        int ox = x + out.getStepX(), oz = z + out.getStepZ();
        for (int y = f + 1; y <= f + 3; y++) if (paved(ox, oz)) set(ox, y, oz, AIR);
        if (ground[at(ox, oz)] < f - 0.4) for (int y = (int) ground[at(ox, oz)]; y <= f; y++) set(ox, y, oz, y == f ? Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, out.getOpposite()) : masonry(ox, y, oz));
    }

    /** Cellars down the slope can be looked into through their windows: old things are kept there. */
    void lumber(H h) {
        for (int f = h.base; f < h.floor; f += STOREY) {
            int kind = (int) (4 * hash(h.x0 + f, h.z0, 160));
            for (int x = h.x0 + 1; x < h.x1; x++) for (int z = h.z0 + 1; z < h.z1; z++) {
                Direction to = x == h.x0 + 1 ? Direction.EAST : x == h.x1 - 1 ? Direction.WEST : z == h.z0 + 1 ? Direction.SOUTH : z == h.z1 - 1 ? Direction.NORTH : null;
                double p = hash(x, z + f, 161);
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

    boolean solid(BlockState s) { return s != null && !(s.getBlock() instanceof LeavesBlock) && s.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO); }

    boolean wall(int x, int y, int z) { return solid(get(x, y, z)); }

    /** The windows of a house, each a column of panes, that look at a wall close by, or have one or a stair right behind them; {@code close} makes them wall. */
    int blind(H h, boolean close) {
        int n = 0;
        for (Direction out : WAYS) {
            boolean onX = out.getStepX() != 0;
            int fix = onX ? out.getStepX() > 0 ? h.x1 : h.x0 : out.getStepZ() > 0 ? h.z1 : h.z0;
            for (int t = onX ? h.z0 : h.x0; t <= (onX ? h.z1 : h.x1); t++) for (int y = h.base; y < HIGH - 1; y++) {
                int x = onX ? fix : t, z = onX ? t : fix, foot = y;
                boolean open = false;
                for (; pane(x, y, z); y++) open |= !wall(x - out.getStepX(), y, z - out.getStepZ());
                // before glass down to the boards a chair may stand; for a small one in a gable it is enough that nothing stands right before it
                if (y == foot || open && !crossed(x, Math.max(foot, y - 2), y - 1, z, out) && view(x, foot, y - 1, z, out) > (foot > h.top ? 2 : near(h, out)) && !((last || !close) && town.houses.contains(h) && foot < h.top && foot >= h.floor && grim(x, foot - (foot - h.floor) % STOREY, z, out))) continue;
                n++;
                if (!close) continue;
                Direction r = out.getClockWise();
                for (int q = foot; q < y; q++) set(x, q, z, q > h.top ? plaster(h, x, q, z) : skin(h, x, q, z));
                if (framed(h)) for (int q = foot; q <= y; q++) for (int s = -1; s <= 1; s++) {
                    int fx = x + s * r.getStepX(), fz = z + s * r.getStepZ();
                    if (get(fx, q, fz).is(FRAME)) set(fx, q, fz, skin(h, fx, q, fz));
                }
            }
        }
        return n;
    }

    boolean holds(int x, int y, int z) {
        BlockState s = get(x, y, z);
        return s != null && (s.getBlock() instanceof IronBarsBlock || s.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO));
    }
}
