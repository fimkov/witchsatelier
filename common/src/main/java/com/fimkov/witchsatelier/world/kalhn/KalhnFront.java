package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.block.HatBlock;
import com.fimkov.witchsatelier.block.HerbBundleBlock;
import com.fimkov.witchsatelier.entity.TownTrades;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.world.kalhn.KalhnTown.H;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

/**
 * What hangs and stands before the walls of a house, once all windows, trees and lamps of the town are in their places: hoods over the
 * doors, shutters, sills, bays and little roofs at the windows, balconies, chimneys and buttresses up the bare walls, green, a bench by
 * the door, and the signs of the traders. Nothing of it hangs lower over a street than a tall hat needs.
 */
final class KalhnFront extends KalhnPart {
    private final KalhnHouse house;

    KalhnFront(KalhnTown town, KalhnHouse house) { super(town); this.house = house; }

    /** One side of a house: t counts along it as x or z do, b away from it, 0 the wall itself. */
    private final class Face {
        final H h;
        final int side, from, to;
        final Direction out, in, plus;

        Face(H h, int side) {
            this.h = h;
            this.side = side;
            out = WAYS[side];
            in = out.getOpposite();
            plus = side < 2 ? Direction.SOUTH : Direction.EAST;
            from = side < 2 ? h.z0 : h.x0;
            to = side < 2 ? h.z1 : h.x1;
        }

        int x(int t, int b) { return KalhnHouse.wallX(h, side, t) + b * out.getStepX(); }

        int z(int t, int b) { return KalhnHouse.wallZ(h, side, t) + b * out.getStepZ(); }

        BlockState get(int t, int y, int b) { BlockState s = KalhnFront.this.get(x(t, b), y, z(t, b)); return s == null ? AIR : s; }

        /** Only air is built into, and no whole block comes right before a window. */
        void put(int t, int y, int b, BlockState s) {
            int x = x(t, b), z = z(t, b);
            if (!open(x, y, z)) return;
            if (house.solid(s) && glass(x, y, z)) return;
            set(x, y, z, s);
        }

        void put(int t, int y, int b, Block s) { put(t, y, b, s.defaultBlockState()); }

        /** Air over the ground here, no part of another house. */
        boolean free(int t, int y, int b) { return open(x(t, b), y, z(t, b)) && !(b > 0 && use[at(x(t, b), z(t, b))] == KalhnTown.HOUSE); }

        /** Free, and high enough over the ground to walk under. */
        boolean over(int t, int y, int b) { return free(t, y, b) && ground(t, b) <= y - 3.2; }

        float ground(int t, int b) { return ground[at(x(t, b), z(t, b))]; }

        boolean pane(int t, int y) { return house.pane(x(t, 0), y, z(t, 0)); }

        /** The course that runs along a floor. */
        boolean course(int t, int y) {
            BlockState s = get(t, y, 1);
            return s.getBlock() instanceof StairBlock && s.getValue(StairBlock.HALF) == Half.TOP || s.is(Blocks.DARK_OAK_SLAB) || s.is(Blocks.STRIPPED_DARK_OAK_LOG);
        }

        /** How wide the street is before this place, up to eight. */
        int street(int t) {
            int n = 0;
            while (n < 8 && paved(x(t, n + 1), z(t, n + 1)) && Math.abs(ground(t, n + 1) - ground(t, 1)) < 1.6) n++;
            return n;
        }

        /** Room for things along the wall that leave the way before it open: a wide street, or no street at all. */
        boolean roomy(int t) { return !paved(x(t, 1), z(t, 1)) || street(t) > 3; }

        boolean front() { return side == h.side; }

        double hash(int t, int y, int salt) { return KalhnPart.hash(x(t, 0) + y * 57, z(t, 0), salt); }
    }

    /** Whether a window looks at this place from close by. */
    private boolean glass(int x, int y, int z) {
        for (Direction d : WAYS) for (int k = 1; k < 3; k++) if (house.pane(x + k * d.getStepX(), y, z + k * d.getStepZ())) return true;
        return false;
    }

    private static BlockState stair(Block b, Direction to, Half half) { return b.defaultBlockState().setValue(StairBlock.FACING, to).setValue(StairBlock.HALF, half); }

    private static final Block[] POTS = {Blocks.POTTED_RED_TULIP, Blocks.POTTED_AZURE_BLUET, Blocks.POTTED_CORNFLOWER, Blocks.POTTED_ALLIUM, Blocks.POTTED_OXEYE_DAISY, Blocks.POTTED_FERN, Blocks.POTTED_PINK_TULIP, Blocks.POTTED_FLOWERING_AZALEA};

    /** Flowers in a pot, of one or two kinds to a house. */
    private static Block pot(H h, int t) { return POTS[(int) (POTS.length * hash(h.x0 + (t & 1), h.z0, 310))]; }

    /** The stairs, blocks and slabs its little roofs are laid with: those of the great one. */
    private static Block[] slate(H h) { return KalhnHouse.SLATE[h.roof]; }

    void dress() {
        for (H h : town.houses) for (int side = 0; side < 4; side++) prune(new Face(h, side));
        for (H h : town.houses) house.frame(h);
        for (H h : town.houses) {
            Face front = new Face(h, h.side);
            door(front);
            balconies(h);
            for (int side = 0; side < 4; side++) stack(new Face(h, side));
            for (int side = 0; side < 4; side++) windows(new Face(h, side));
            for (int side = 0; side < 4; side++) foot(new Face(h, side));
            hoist(h);
            bench(front);
        }
    }

    /** The crowns of the trees are cut back from the walls. */
    private void prune(Face f) {
        for (int t = f.from; t <= f.to; t++) for (int y = (int) f.ground(t, 1) + 4; y <= f.h.top; y++) if (f.get(t, y, 1).getBlock() instanceof LeavesBlock) set(f.x(t, 1), y, f.z(t, 1), AIR);
    }

    // ------------------------------------------------------------------------------------------------ the door

    /** A short board out of a wall, to hang a lantern from. */
    static BlockState bracket(Direction out) { return Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, out); }

    /** Whether another lantern hangs so close by that one more would only double it. */
    private boolean lit(Face f, int t, int y) {
        for (int a = -4; a <= 4; a++) for (int b = 1; b < 4; b++) for (int q = -2; q <= 3; q++) if (f.get(t + a, y + q, b).is(Blocks.LANTERN)) return true;
        return false;
    }

    /** Over the door a little gable, a roof of slate that leans on the wall or one on posts, or a board; a lantern under it. */
    private void door(Face f) {
        H h = f.h;
        int d = h.door, y = h.floor + 4;
        boolean free = true, high = true;
        for (int s = -1; s <= 1; s++) { free &= f.over(d + s, y, 1); high &= f.over(d + s, y, 2) && f.free(d + s, y, 3); }
        Block[] s = slate(h);
        int hand = hash(h.x0, h.z0, 301) < 0.5 ? -1 : 1;
        if (!free) {
            for (int k : new int[]{hand, -hand, 2 * hand, -2 * hand}) if (d + k > f.from && d + k < f.to && f.over(d + k, y, 1) && f.free(d + k, y - 1, 1)) { if (!lit(f, d + k, y - 1)) { f.put(d + k, y, 1, bracket(f.out)); f.put(d + k, y - 1, 1, KalhnRooms.lamp()); } return; }
            return;
        }
        double kind = hash(h.x0, h.z0, 300);
        boolean lamp = !lit(f, d, y - 1);
        boolean level = high && f.street(d) > 4 && f.roomy(d - 1) && f.roomy(d + 1);
        for (int a = -1; a <= 1 && level; a++) for (int b = 1; b < 4; b++) level = f.ground(d + a, b) == h.floor;
        if (level && kind < 0.55) {
            // a porch of two posts
            for (int a = -1; a <= 1; a++) {
                f.put(d + a, y, 1, KalhnRooms.slab(s[2], SlabType.TOP));
                f.put(d + a, y, 2, stair(s[0], f.in, Half.BOTTOM));
                if (a != 0) { f.put(d + a, y - 3, 2, Blocks.STONE_BRICK_WALL); for (int q = 1; q < 3; q++) f.put(d + a, y - q, 2, Blocks.DARK_OAK_FENCE); }
            }
            if (lamp) f.put(d + hand, y - 1, 1, KalhnRooms.lamp());
        } else if (kind < 0.62 && house.solid(f.get(d, y + 1, 0)) && (f.free(d, y + 1, 1) || f.course(d, y + 1))) {
            // a gable
            for (int a = -1; a <= 1; a += 2) f.put(d + a, y, 1, stair(s[0], a < 0 ? f.plus : f.plus.getOpposite(), Half.BOTTOM));
            f.put(d, y, 1, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, f.out.getAxis()));
            set(f.x(d, 1), y + 1, f.z(d, 1), s[2].defaultBlockState());
            if (lamp) f.put(d + hand, y - 1, 1, KalhnRooms.lamp());
        } else if (kind < 0.85) {
            for (int a = -1; a <= 1; a++) f.put(d + a, y, 1, stair(s[0], f.in, Half.BOTTOM));
            if (lamp) f.put(d + hand, y - 1, 1, KalhnRooms.lamp());
        } else {
            for (int a = -1; a <= 1; a++) f.put(d + a, y, 1, KalhnRooms.slab(Blocks.DARK_OAK_SLAB, SlabType.TOP));
            if (lamp) f.put(d + hand, y - 1, 1, KalhnRooms.lamp());
        }
    }

    /** By the wall beside the door, where the street is wide: a bench, a barrel with flowers, a jar. */
    private void bench(Face f) {
        H h = f.h;
        int put = 0;
        for (int far = 2; far < 9; far++) for (int s = -1; s <= 1; s += 2) {
            int t = h.door + s * far;
            if (put > 2 || t <= f.from || t >= f.to || f.street(t) < 4 || f.ground(t, 1) != h.floor || !f.free(t, h.floor + 1, 1) || !f.free(t, h.floor + 2, 1) && !f.pane(t, h.floor + 2)) continue;
            double p = f.hash(t, 0, 302);
            boolean next = t + s > f.from && t + s < f.to && f.street(t + s) > 3 && f.ground(t + s, 1) == h.floor && f.free(t + s, h.floor + 1, 1);
            if (p < 0.2 && next && f.street(t) > 5) { for (int k = 0; k < 2; k++) f.put(t + k * s, h.floor + 1, 1, stair(Blocks.SPRUCE_STAIRS, f.in, Half.BOTTOM)); put += 2; }
            else if (p < 0.38) { f.put(t, h.floor + 1, 1, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP)); if (!f.pane(t, h.floor + 2)) f.put(t, h.floor + 2, 1, pot(h, t)); put++; }
            else if (p < 0.5) { f.put(t, h.floor + 1, 1, Blocks.DECORATED_POT); put++; }
            else if (p < 0.62) { f.put(t, h.floor + 1, 1, KalhnRooms.leaves(Blocks.FLOWERING_AZALEA_LEAVES)); put++; }
        }
    }

    // ------------------------------------------------------------------------------------------------ windows

    private void windows(Face f) {
        H h = f.h;
        for (int y = h.base; y + STOREY <= h.top; y += STOREY) {
            int bay = -1;
            // one bay to a house at most on each side, on the first floor
            if (y == h.floor + STOREY && hash(h.x0 + f.side, h.z1, 303) < (f.front() ? 0.45 : 0.25)) for (int t = f.from + 2; t < f.to - 1; t++)
                if (f.pane(t, y + 2) && bay(f, t, y, false) && (bay < 0 || Math.abs(2 * t - f.from - f.to) < Math.abs(2 * bay - f.from - f.to))) bay = t;
            if (bay >= 0) bay(f, bay, y, true);
            boolean pairs = pairs(f, y, bay);
            for (int t = f.from; t <= f.to; t++) if (f.pane(t, y + 2) && t != bay) window(f, t, y, pairs);
            if (y >= h.floor) blank(f, y);
        }
    }

    /** In a long piece of wall without a window a pair of shutters that are closed. */
    private void blank(Face f, int y) {
        for (int t = f.from + 1, n = 0; t <= f.to; t++) {
            boolean bare = t < f.to && !f.pane(t, y + 2) && !house.timber(f.x(t, 0), y + 2, f.z(t, 0)) && !(y == f.h.floor && f.front() && Math.abs(t - f.h.door) < 2);
            for (int q = 0; q < 5 && bare; q++) bare = f.free(t, y + q + (q == 0 ? 1 : 0), 1) && f.ground(t, 1) < y + 0.6;
            if (bare) n++;
            if (bare && t < f.to - 1) continue;
            int at = (bare ? t : t - 1) - n / 2;
            if ((n > 5 || n > 3 && (f.front() || f.hash(at, y, 322) < 0.6)) && (y > f.h.floor || f.roomy(at))) for (int k = 0; k < 2; k++) {
                f.put(at + k, y + 1, 1, KalhnRooms.under(f.h.style < 2 || f.h.style == 9 ? Blocks.ANDESITE_STAIRS : Blocks.STONE_BRICK_STAIRS, f.in));
                for (int q = 2; q < 4; q++) f.put(at + k, y + q, 1, KalhnHouse.shutter(f.h, f.out));
            }
            n = 0;
        }
    }

    /** Whether every window of this storey has room for a shutter on either hand. If not none gets any, for one alone looks like half a window. */
    private boolean pairs(Face f, int y, int bay) {
        int n = 0, close = 0;
        for (int t = f.from; t <= f.to; t++) {
            if (!f.pane(t, y + 2) || t == bay) continue;
            n++;
            for (int s = -1; s <= 1; s += 2) {
                int c = t + s;
                if (c <= f.from && !KalhnHouse.timbered(f.h) || c >= f.to && !KalhnHouse.timbered(f.h) || c < f.from || c > f.to || f.pane(t + 2 * s, y + 2) || Math.abs(c - bay) < 2) return false;
                if (y == f.h.floor && f.front() && Math.abs(c - f.h.door) < 2 || !f.free(c, y + 2, 1) || !f.free(c, y + 3, 1)) return false;
                if (f.pane(t + 3 * s, y + 2)) close++;
            }
        }
        // three pairs in a row run together to a fence
        return n > 0 && close < 3;
    }

    /** The first place for its flowers and its sill, the two beside it for shutters, over it a little roof. */
    private void window(Face f, int t, int y, boolean pairs) {
        H h = f.h;
        boolean up = y > h.floor, way = up ? f.ground(t, 1) < y - 2 : f.roomy(t) && f.free(t, y + 1, 1);
        if (y < h.floor && f.ground(t, 1) > y - 2.2) way = false;
        double p = f.hash(t, y, 304), kind = KalhnHouse.trim(h);
        // no sill before glass that goes down to the boards of a balcony
        if (way && f.free(t, y + 1, 1) && f.free(t, y + 2, 1) && !f.pane(t, y + 1)) {
            f.put(t, y + 1, 1, KalhnRooms.under(h.style < 2 || h.style == 9 ? Blocks.ANDESITE_STAIRS : Blocks.STONE_BRICK_STAIRS, f.in));
            if (p < (f.front() ? 0.6 : 0.35)) f.put(t, y + 2, 1, pot(h, t));
        }
        boolean shut = KalhnHouse.shuttered(h);
        if (shut && pairs && y >= h.floor) {
            for (int s = -1; s <= 1; s += 2) for (int q = 2; q < 4; q++) f.put(t + s, y + q, 1, KalhnHouse.shutter(h, f.out));
        } else if (y >= h.floor && (shut || kind > 0.72) && t > f.from && t < f.to) {
            boolean ok = true;
            for (int s = -1; s <= 1; s++) ok &= f.over(t + s, y + 4, 1) && !f.pane(t + s, y + 4);
            if (ok) for (int s = -1; s <= 1; s++) f.put(t + s, y + 4, 1, stair(slate(h)[0], f.in, Half.BOTTOM));
        }
    }

    /** A bay round a window: brackets, a cheek on either hand, a little roof, and flowers on the sill between. */
    private boolean bay(Face f, int t, int y, boolean build) {
        for (int s = -1; s <= 1; s++) {
            if (f.pane(t + s, y + 2) != (s == 0) || s != 0 && f.pane(t + 2 * s, y + 2)) return false;
            for (int q = 1; q < 5; q++) if (!f.over(t + s, y + q, 1) || q < 4 && !f.free(t + s, y + q, 2)) return false;
        }
        if (!build) return true;
        for (int s = -1; s <= 1; s++) {
            f.put(t + s, y + 1, 1, KalhnRooms.under(Blocks.DARK_OAK_STAIRS, f.in));
            f.put(t + s, y + 4, 1, stair(slate(f.h)[0], f.in, Half.BOTTOM));
            if (s == 0) f.put(t, y + 2, 1, pot(f.h, t));
            // thin cheeks on the outer side of it
            else for (int q = 2; q < 4; q++) f.put(t + s, y + q, 1, Blocks.DARK_OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, s < 0 ? f.plus : f.plus.getOpposite()));
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------------ balconies

    /** One or two to a house: over the street, or where the wall goes down the hill. */
    private void balconies(H h) {
        int most = hash(h.x0, h.z0, 306) < 0.5 ? 1 : 0;
        if (h.base < h.floor && hash(h.x1, h.z0, 321) < 0.65) most++;
        for (int n = 0; n < most; n++) {
            Face best = null;
            int at = 0, deep = 0, wide = 0, high = 0;
            double most2 = 0;
            for (int side = 0; side < 4; side++) {
                Face f = new Face(h, side);
                for (int y = h.floor; y + STOREY <= Math.min(h.top, h.floor + 2 * STOREY + 1); y += STOREY) for (int t = f.from + 2; t < f.to - 1; t++) {
                    if (!f.pane(t, y + 2)) continue;
                    for (int w = 3; w <= 7; w += 2) for (int d = 1; d < 3; d++) {
                        if (!balcony(f, t - w / 2, w, d, y)) continue;
                        double v = w + 3 * d + (f.front() ? 3 : 0) + (f.ground(t, 1) < y - 6 ? 2 : 0) + 3 * f.hash(t, y, 307);
                        if (v > most2) { most2 = v; best = f; at = t - w / 2; deep = d; wide = w; high = y; }
                    }
                }
            }
            if (best == null) return;
            balcony(best, at, wide, deep, high, at + wide / 2);
        }
    }

    private boolean balcony(Face f, int t0, int wide, int deep, int y) {
        if (t0 <= f.from - 1 || t0 + wide > f.to + 1) return false;
        for (int t = t0; t < t0 + wide; t++) for (int b = 1; b <= deep + 1; b++) {
            if (b <= deep && (f.ground(t, b) > y - 4.2 || !f.free(t, y, b) && !(b == 1 && f.course(t, y)) || !f.free(t, y - 1, b))) return false;
            for (int q = 1; q < 4; q++) if (!f.free(t, y + q, b)) return false;
        }
        return true;
    }

    private void balcony(Face f, int t0, int wide, int deep, int y, int door) {
        H h = f.h;
        int t1 = t0 + wide - 1;
        for (int t = t0; t <= t1; t++) for (int b = 1; b <= deep; b++) {
            set(f.x(t, b), y, f.z(t, b), KalhnRooms.slab(Blocks.SPRUCE_SLAB, SlabType.TOP));
            boolean post = (t == t0 || t == t1) && b == deep;
            if (b == deep || t == t0 || t == t1) f.put(t, y + 1, b, post && deep > 1 ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.DARK_OAK_FENCE);
            if (post && deep > 1) f.put(t, y + 2, b, Blocks.DARK_OAK_FENCE);
        }
        // it rests on beams out of the wall
        for (int t = t0; t <= t1; t += (wide - 1) / 2) f.put(t, y - 1, 1, KalhnRooms.under(Blocks.DARK_OAK_STAIRS, f.in));
        // down to the boards, like a door, where one could step out
        if (deep > 1 && house.solid(f.get(door, y + 1, 0))) set(f.x(door, 0), y + 1, f.z(door, 0), Blocks.GLASS_PANE.defaultBlockState());
        if (deep < 2) return;
        boolean roof = hash(h.z1, h.x0, 308) < 0.6;
        for (int t = t0; t <= t1 && roof; t++) for (int b = 1; b <= deep; b++) roof = f.free(t, y + 4, b);
        for (int t = t0; t <= t1; t += wide - 1) if (!roof) set(f.x(t, deep), y + 2, f.z(t, deep), pot(h, t).defaultBlockState());
        if (roof) {
            for (int t = t0; t <= t1; t++) { f.put(t, y + 4, 1, KalhnRooms.slab(slate(h)[2], SlabType.TOP)); f.put(t, y + 4, 2, stair(slate(h)[0], f.in, Half.BOTTOM)); }
            for (int t = t0; t <= t1; t += wide - 1) f.put(t, y + 3, deep, Blocks.DARK_OAK_FENCE);
        }
        for (int t = t0 + 1; t < t1; t++) if (t != door && f.hash(t, y, 309) < 0.6) f.put(t, y + 1, 1, f.hash(t, y, 311) < 0.4 ? Blocks.DECORATED_POT : pot(h, t));
    }

    // ------------------------------------------------------------------------------------------------ bare walls

    /** A chimney outside the wall, from the ground to over the roof, broad at the foot; where a wall has a wide piece without a window. */
    private void stack(Face f) {
        H h = f.h;
        boolean gable = h.alongX == f.side < 2;
        if (hash(h.x0 + 3 * f.side, h.z0, 312) > 0.5 || f.front() && !gable) return;
        int best = -1, span = f.to - f.from + 1, rise = (span + 1) / 2;
        for (int t = f.from + 1; t < f.to; t++) {
            int low = (int) Math.floor(f.ground(t, 1) + 0.25);
            boolean ok = low < h.floor + 2 && !f.front();
            for (int s = -1; s <= 1 && ok; s++) {
                ok = f.roomy(t + s) && Math.abs(f.ground(t + s, 1) - f.ground(t, 1)) < 0.3 && t + s >= f.from && t + s <= f.to;
                for (int y = low + 1; y < h.top && ok; y++) ok = (f.free(t + s, y, 1) || f.course(t + s, y)) && !f.pane(t + s, y);
                if (s == 0) for (int y = h.top; y < h.top + rise + 3 && ok; y++) ok = use[at(f.x(t, 1), f.z(t, 1))] != KalhnTown.HOUSE;
            }
            for (int y = low; y < h.top + rise && ok; y++) for (int s = -1; s <= 1 && ok; s++) ok = y > h.floor + 3 && s != 0 || !glass(f.x(t + s, 1), y, f.z(t + s, 1));
            if (ok && (best < 0 || Math.abs(2 * t - f.from - f.to) < Math.abs(2 * best - f.from - f.to))) best = t;
        }
        if (best < 0) return;
        Block[] of = new Block[][]{{Blocks.TUFF_BRICKS, Blocks.TUFF_BRICK_STAIRS, Blocks.TUFF_BRICK_WALL}, {Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_WALL}, {Blocks.MUD_BRICKS, Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_WALL}}[(int) (3 * hash(h.x1, h.z1, 313))];
        int low = (int) Math.floor(f.ground(best, 1) + 0.25), broad = Math.min(h.top - 3, h.floor + 3), peak = h.top + (gable ? rise : 2) + 2;
        for (int y = low + 1; y <= peak; y++) for (int s = -1; s <= 1; s++) {
            if (s != 0 && y > broad) continue;
            BlockState b = s != 0 && y == broad ? stair(of[1], s < 0 ? f.plus : f.plus.getOpposite(), Half.BOTTOM) : of[0].defaultBlockState();
            if (y == peak) b = of[2].defaultBlockState();
            set(f.x(best + s, 1), y, f.z(best + s, 1), b);
        }
    }

    /** Down the hill: buttresses between the windows where there is room for them, else arches in the stone; green climbs up here and there. */
    private void foot(Face f) {
        H h = f.h;
        double kind = hash(h.x0 + f.side, h.z0, 314);
        arches(f);
        for (int t = f.from; t <= f.to; t++) {
            int low = (int) Math.floor(f.ground(t, 1) + 0.25), n = t - f.from;
            if (low > h.floor - 4 || use[at(f.x(t, 1), f.z(t, 1))] == KalhnTown.HOUSE) continue;
            if (n % 4 != 0 && t != f.to || t != f.to && f.to - t < 2 || !f.roomy(t) && (n > 0 && t < f.to || f.street(t) < 3)) continue;
            boolean ok = true;
            int high = h.floor - 1;
            for (int y = low + 1; y <= high && ok; y++) ok = f.free(t, y, 1) && !f.pane(t, y);
            if (!ok) continue;
            for (int y = low + 1; y <= high; y++) f.put(t, y, 1, y < high ? KalhnHouse.dressed(h).defaultBlockState() : stair(Blocks.STONE_BRICK_STAIRS, f.in, Half.BOTTOM));
        }
        if (kind < 0.4) green(f);
    }

    /** The wall down the hill, of dressed stone: blind arches in it with a sill and a keystone where a whole one has room, and a head to the windows of the cellars. */
    private void arches(Face f) {
        H h = f.h;
        int span = f.to - f.from - 1, n = Math.max(1, (span + 1) / 4), first = f.from + 1 + (span - 4 * n + 1) / 2;
        BlockState rough = (hash(h.x0, h.z1, 320) < 0.5 ? Blocks.COBBLESTONE : Blocks.ANDESITE).defaultBlockState();
        for (int t = f.from + 1; t < f.to; t++) for (int y = h.base - 3; y < h.floor; y++)
            if (y >= f.ground(t, 1) + 0.6 && house.solid(f.get(t, y, 0))) set(f.x(t, 0), y, f.z(t, 0), KalhnHouse.dressed(h));
        for (int bay = 0; bay < n; bay++) {
            int t0 = first + 4 * bay, low = h.base - 2;
            for (int t = t0; t < t0 + 3; t++) low = Math.max(low, (int) Math.ceil(f.ground(t, 1)) + 2);
            // no window in it or right beside it, and high enough to look like one
            boolean whole = low < h.floor - 3;
            for (int t = t0 - 1; t < t0 + 4; t++) for (int y = low - 1; y < h.floor && whole; y++) whole = t > f.from && t < f.to && house.solid(f.get(t, y, 0)) && !f.pane(t, y) || t <= f.from || t >= f.to;
            if (!whole) continue;
            for (int t = t0; t < t0 + 3; t++) for (int y = low; y < h.floor - (t == t0 + 1 ? 1 : 2); y++) set(f.x(t, 0), y, f.z(t, 0), rough);
            set(f.x(t0 + 1, 0), h.floor - 1, f.z(t0 + 1, 0), Blocks.CHISELED_STONE_BRICKS);
        }
        for (int t = f.from + 1; t < f.to; t++) for (int y = h.base; y < h.floor; y += STOREY) if (f.pane(t, y + 2)) for (int q = 1; q < 5; q += 3)
            if (house.solid(f.get(t, y + q, 0))) set(f.x(t, 0), y + q, f.z(t, 0), q == 4 ? Blocks.CHISELED_STONE_BRICKS : KalhnHouse.dressed(h));
    }

    /** Ivy up a wall from the ground, broad at the foot and thin above, round the windows. */
    private void green(Face f) {
        int mid = f.from + 1 + (int) ((f.to - f.from - 1) * hash(f.x(f.from, 0), f.z(f.from, 0), 315)), high = 5 + (int) (6 * hash(mid, f.h.x0, 316));
        if (use[at(f.x(mid, 1), f.z(mid, 1))] != KalhnTown.YARD) return;
        int low = (int) Math.floor(f.ground(mid, 1) + 0.25);
        Block of = hash(mid, f.h.z0, 317) < 0.5 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.OAK_LEAVES;
        for (int y = 1; y <= high; y++) for (int t = Math.max(f.from, mid - 3); t <= Math.min(f.to, mid + 3); t++) {
            double wide = 2.6 * (1 - y / (high + 1.0)) + 1.6 * noise(y / 2.0, mid, 318) - 0.4;
            if (Math.abs(t - mid) > wide || low + y >= f.h.top || !house.solid(f.get(t, low + y, 0)) || f.pane(t - 1, low + y) || f.pane(t + 1, low + y) || !f.free(t, low + y, 1)) continue;
            // it hangs on to what is below it
            if (y == 1 ? (int) Math.floor(f.ground(t, 1) + 0.25) != low : !(f.get(t, low + y - 1, 1).getBlock() instanceof LeavesBlock)) continue;
            f.put(t, low + y, 1, KalhnRooms.leaves(of));
        }
    }

    /** A beam under the ridge toward the street, with a chain to draw up what is kept in the attic. */
    private void hoist(H h) {
        for (int side = 0; side < 4; side++) if (h.alongX == side < 2 && hash(h.x0 + side, h.z1, 319) < 0.4) {
            Face f = new Face(h, side);
            int mid = (f.from + f.to) / 2, y = h.top + (f.to - f.from + 2) / 2 - 1;
            if (!paved(f.x(mid, 2), f.z(mid, 2)) || !f.free(mid, y, 1) || !f.free(mid, y, 2) || !f.free(mid, y - 1, 2) || !f.free(mid, y - 2, 2)) continue;
            BlockState beam = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, f.out.getAxis());
            f.put(mid, y, 1, beam);
            f.put(mid, y, 2, beam);
            f.put(mid, y - 1, 2, Blocks.CHAIN);
            f.put(mid, y - 2, 2, Blocks.CHAIN);
        }
    }

    // ------------------------------------------------------------------------------------------------ the traders

    /** When it is known who lives where: over the window of a trader a striped cloth, beside the door their colour, and on a beam the thing they deal in. */
    static void signs(KalhnTown town, KalhnFolk folk) {
        KalhnFront k = new KalhnFront(town, new KalhnHouse(town));
        for (KalhnRooms r : town.rooms) if (r.kind == KalhnRooms.Kind.TRADER && r.shop > 0) k.sign(k.new Face(r.h, r.h.side), r.shop, folk);
    }

    private void sign(Face f, int trade, KalhnFolk folk) {
        H h = f.h;
        int y = h.floor + 4;
        Block[] cloth = switch (trade) {
            case TownTrades.STATIONER -> new Block[]{Blocks.CYAN_WOOL, Blocks.CYAN_CARPET, Blocks.CYAN_WALL_BANNER};
            case TownTrades.INKS -> new Block[]{Blocks.PURPLE_WOOL, Blocks.PURPLE_CARPET, Blocks.PURPLE_WALL_BANNER};
            case TownTrades.HATTER -> new Block[]{Blocks.BLUE_WOOL, Blocks.BLUE_CARPET, Blocks.BLUE_WALL_BANNER};
            case TownTrades.BAKER -> new Block[]{Blocks.BROWN_WOOL, Blocks.BROWN_CARPET, Blocks.BROWN_WALL_BANNER};
            case TownTrades.HERBS -> new Block[]{Blocks.GREEN_WOOL, Blocks.GREEN_CARPET, Blocks.GREEN_WALL_BANNER};
            default -> new Block[]{Blocks.ORANGE_WOOL, Blocks.ORANGE_CARPET, Blocks.ORANGE_WALL_BANNER};
        };
        Block carpet = cloth[1], wool = cloth[0];
        boolean sign = trade == TownTrades.STATIONER || trade == TownTrades.BAKER || trade == TownTrades.INKS;
        BlockState ware = switch (trade) {
            // a bare board on two chains; what they deal in stands on a shelf by the door
            case TownTrades.STATIONER, TownTrades.BAKER, TownTrades.INKS -> Blocks.DARK_OAK_HANGING_SIGN.defaultBlockState().setValue(CeilingHangingSignBlock.ROTATION, f.side < 2 ? 0 : 4);
            case TownTrades.HATTER -> ModBlocks.HAT_BLOCK.get().defaultBlockState().setValue(HatBlock.KIND, 1);
            case TownTrades.HERBS -> ModBlocks.HERB_BUNDLE.get().defaultBlockState().setValue(HerbBundleBlock.KIND, 1);
            default -> Blocks.LIGHTNING_ROD.defaultBlockState();
        };
        // a cloth over every window; where it would meet the roof over the door it goes on over that
        int d = h.door, a = f.to, b = f.from;
        for (int t = f.from + 1; t < f.to; t++) if (f.pane(t, h.floor + 2)) for (int s = -1; s <= 1; s++)
            // instead of the little roof of slate
            if (Math.abs(t + s - d) > 1 && f.get(t + s, y, 1).is(slate(h)[0])) set(f.x(t + s, 1), y, f.z(t + s, 1), AIR);
        boolean roof = !f.free(d, y, 1) && !f.free(d - 1, y, 1) && !f.free(d + 1, y, 1) && !house.solid(f.get(d, y, 1));
        for (int t = f.from + 1; t < f.to; t++) if (f.pane(t, h.floor + 2) && Math.abs(t - d) < 4) { a = Math.min(a, t - 1); b = Math.max(b, t + 1); }
        boolean over = roof && b > a;
        if (over) {
            boolean deep = !f.free(d, y, 2);
            // the ridge of a little gable goes, and the course runs on in its place
            if (f.get(d, y + 1, 1).getBlock() instanceof SlabBlock) set(f.x(d, 1), y + 1, f.z(d, 1), f.course(d + 1, y + 1) ? f.get(d + 1, y + 1, 1) : AIR);
            for (int k = -1; k <= 1; k++) for (int q = 1; q < (deep ? 3 : 2); q++) set(f.x(d + k, q), y, f.z(d + k, q), AIR);
            for (int t = Math.max(f.from + 1, Math.min(a, d - 1)); t <= Math.min(f.to - 1, Math.max(b, d + 1)); t++) stripe(f, t, y, (t - d & 1) == 0 ? Blocks.WHITE_WOOL : wool, (t - d & 1) == 0 ? Blocks.WHITE_CARPET : carpet);
        }
        for (int t = f.from + 1; t < f.to; t++) if (f.pane(t, h.floor + 2) && f.over(t - 1, y, 1) && f.over(t, y, 1) && f.over(t + 1, y, 1))
            for (int s = -1; s <= 1; s++) stripe(f, t + s, y, s == 0 ? Blocks.WHITE_WOOL : wool, s == 0 ? Blocks.WHITE_CARPET : carpet);
        // the beam and what hangs from it, as near to the door as may be
        for (int far : new int[]{2, -2, 3, -3, 1, -1, 4, -4}) {
            int t = d + far;
            if (t < f.from || t > f.to || !(f.free(t, y + 1, 1) || f.course(t, y + 1)) || !f.free(t, y + 1, 2) || !f.over(t, y, 2) || !f.free(t, y, 3)) continue;
            BlockState beam = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, f.out.getAxis());
            if (glass(f.x(t, 2), y + 1, f.z(t, 2))) continue;
            for (int k = 1; k < 3; k++) set(f.x(t, k), y + 1, f.z(t, k), beam);
            f.put(t, y, 2, ware);
            break;
        }
        if (sign) for (int far : new int[]{2, -2, 3, -3, 4, -4}) {
            int t = d + far;
            if (t <= f.from || t >= f.to || f.ground(t, 1) != h.floor || !f.roomy(t) || !f.free(t, h.floor + 1, 1) || !f.free(t, h.floor + 2, 1) || f.pane(t, h.floor + 2) || folk.goes(f.x(t, 1), h.floor + 1, f.z(t, 1))) continue;
            f.put(t, h.floor + 1, 1, KalhnRooms.ledge(f.out));
            f.put(t, h.floor + 2, 1, trade == TownTrades.BAKER ? Blocks.CAKE.defaultBlockState() : trade == TownTrades.INKS ? ModBlocks.INK_VIAL.get().defaultBlockState() : KalhnRooms.inkwell());
            break;
        }
        for (int s = -2; s <= 2; s += 4) if (h.door + s > f.from && h.door + s < f.to && !f.pane(h.door + s, h.floor + 3) && f.free(h.door + s, h.floor + 3, 1) && f.free(h.door + s, h.floor + 2, 1))
            f.put(h.door + s, h.floor + 3, 1, KalhnRooms.hanging(cloth[2], f.out));
    }

    private void stripe(Face f, int t, int y, Block wool, Block carpet) {
        if (!f.over(t, y, 1)) return;
        f.put(t, y, 1, wool);
        if (f.over(t, y, 2) && f.free(t, y, 3)) f.put(t, y, 2, carpet);
    }
}
