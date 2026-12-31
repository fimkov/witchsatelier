package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.block.HatBlock;
import com.fimkov.witchsatelier.block.HerbBundleBlock;
import com.fimkov.witchsatelier.block.InkVialBlock;
import com.fimkov.witchsatelier.block.SlateBoardBlock;
import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

import java.util.ArrayList;
import java.util.List;

/** The great watchtower on top of the town, the sea wall with its bastions round it, and the gate to the quay. */
final class KalhnTower extends KalhnPart {
    KalhnTower(KalhnTown town) {
        super(town);
        // the wall is the first that is built after the streets, and goes on from their chance
        rnd = town.rnd;
    }

    private BlockState rampart(int x, int y, int z) {
        double t = hash(x + y * 19, z + y * 7, 60);
        if (y < 3 && t < 0.35) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        double a = Math.atan2(z - C, x - C) * 14, patch = noise(a, y / 5.0, 61);
        if (patch > 0.74) return (t < 0.7 ? Blocks.STONE_BRICKS : Blocks.ANDESITE).defaultBlockState();
        return (patch < 0.16 ? t < 0.8 ? Blocks.SMOOTH_SANDSTONE : Blocks.CALCITE : t < 0.84 ? Blocks.CALCITE : Blocks.POLISHED_DIORITE).defaultBlockState();
    }

    void seaWall() {
        int top = 11;
        for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) if (use[at(x, z)] == KalhnTown.WALL) {
            double q = rr[at(x, z)] - KalhnTown.RIM;
            for (int y = LOW; y <= top; y++) set(x, y, z, rampart(x, y, z));
            if (q > 2.1) {
                double a = Math.atan2(z - C, x - C) * KalhnTown.RIM;
                boolean merlon = Math.floorMod((int) Math.floor(a), 4) < 2;
                set(x, top + 1, z, rampart(x, top + 1, z));
                if (merlon) set(x, top + 2, z, rampart(x, top + 2, z));
            }
        }
        // round bastions with slate caps
        for (int k = 0; k < 11; k++) {
            double a = Math.PI / 2 + (k + 0.5) * 2 * Math.PI / 11 + (rnd.nextDouble() - 0.5) * 0.2;
            double r = 60;
            while (r < 110 && rr[at((int) (C + Math.cos(a) * r), (int) (C + Math.sin(a) * r))] < KalhnTown.RIM + 1.6) r += 0.5;
            bastion(C + Math.cos(a) * r, C + Math.sin(a) * r, 4.6 + rnd.nextDouble() * 1.2, 15 + rnd.nextInt(5), chance(0.6));
        }
    }

    void bastion(double cx, double cz, double rad, int top, boolean capped) {
        bastions.add(new double[]{cx, cz, rad});
        for (int x = (int) (cx - rad - 2); x <= cx + rad + 2; x++) for (int z = (int) (cz - rad - 2); z <= cz + rad + 2; z++) {
            double d = Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
            for (int y = LOW; y <= top; y++) if (d < rad + Math.max(0, 1.5 - y * 0.25) * 0.8) set(x, y, z, rampart(x, y, z));
            if (d < rad + 0.9 && d >= rad - 1) { set(x, top + 1, z, rampart(x, top, z)); if (Math.floorMod((int) (Math.atan2(z + 0.5 - cz, x + 0.5 - cx) * rad), 3) != 0 || capped) set(x, top + 2, z, rampart(x, top, z)); }
            if (capped) cone(x, z, d, rad + 1.4, top + 3, 1.25);
        }
    }

    /** One column of a pointed slate roof. */
    void cone(int x, int z, double d, double rad, int y0, double steep) {
        if (d >= rad) return;
        int h = (int) ((rad - d) * steep);
        for (int y = Math.max(0, h - 2); y <= h; y++) set(x, y0 + y, z, hash(x + y, z, 70) < 0.7 ? Blocks.DEEPSLATE_TILES : Blocks.TUFF_BRICKS);
    }

    /** How far its walls stand from the middle at this height over its foot: it narrows evenly all the way up. */
    private static double girth(double up) { return 11 - 4 * Math.min(1, Math.max(0, up / 92)); }

    /** The great watchtower: a smooth pale shaft with few small windows and a domed lantern on top, as a lighthouse has. */
    void tower() {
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
        for (int x = C - 3; x <= C + 2; x++) for (int y = y0 + 1; y <= y0 + 6; y++) for (int z = C + 9; z < C + 13; z++) if (z == C + 12 || open(x, y, z)) if (x == C - 3 || x == C + 2 || y == y0 + 6 || y == y0 + 5 && (x == C - 2 || x == C + 1)) set(x, y, z, Blocks.STONE_BRICKS);
        for (int f = y0, k = 0; f < y0 + high; f += 8, k++) climb(f, f + 8 > y0 + high ? 5 : 8);
        for (int f = y0, k = 0; f < y0 + high; f += 8, k++) storey(f, k);
        // a lamp and a cloth to either side of the door
        for (int s = -1; s < 2; s += 2) {
            int x = s < 0 ? C - 4 : C + 3, z = C + 8, o = x + s;
            while (!open(x, y0 + 5, z) || !open(x, y0 + 4, z)) z++;
            set(x, y0 + 5, z, Blocks.SPRUCE_FENCE);
            set(x, y0 + 4, z, KalhnRooms.lamp());
            z = C + 8;
            while (!open(o, y0 + 5, z)) z++;
            if (!open(o, y0 + 5, z - 1)) set(o, y0 + 5, z, Blocks.CYAN_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, Direction.SOUTH));
        }
    }

    /** The twelve places round the post in the middle of the tower, going up: a corner, then two steps, and so on. */
    private static final int[][] ROUND = {{-2, -2}, {-1, -2}, {0, -2}, {1, -2}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-2, 1}, {-2, 0}, {-2, -1}};

    /** A winding stair from this floor, once round the post to the next. */
    void climb(int f, int rise) {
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

    // ------------------------------------------------------------------------------------------------ the rooms of the watch

    /** One side of a floor of the tower: {@code a} goes along the wall from its middle (-3 to 2), {@code b} from the wall inward. */
    private final class Bay {
        final int f;
        final Direction to, right;

        Bay(int f, Direction to) { this.f = f; this.to = to; right = to.getClockWise(); }

        private static int step(int s, int n) { return s > 0 ? n : -1 - n; }

        int[] cell(int a, int b) {
            for (int n = 11; n > 2; n--) {
                int i = step(to.getStepX() + to.getStepZ(), n), j = step(right.getStepX() + right.getStepZ(), a), x = C + (to.getStepX() != 0 ? i : j), z = C + (to.getStepX() != 0 ? j : i);
                if (inTower(x, f, z)) return new int[]{x - b * to.getStepX(), z - b * to.getStepZ()};
            }
            return null;
        }

        /** Puts it there if nothing is, and if one can still walk all round. */
        boolean put(int a, int y, int b, BlockState s) {
            int[] c = cell(a, b);
            if (c == null || s == null || !inTower(c[0], f, c[1]) || Math.max(Math.abs(c[0] + 0.5 - C), Math.abs(c[1] + 0.5 - C)) < 3 || !open(c[0], f + y, c[1])) return false;
            // the way in stays free
            if (f == 35 && to == Direction.SOUTH && Math.abs(c[0] + 0.5 - C) < 3) return false;
            int before = y < 3 ? cut(f) : 0;
            set(c[0], f + y, c[1], s);
            if (y > 2 || cut(f) <= before) return true;
            set(c[0], f + y, c[1], AIR);
            return false;
        }

        /** Things side by side, the first at {@code a}; null leaves a gap. */
        void row(int a, int y, int b, BlockState... of) { for (int n = 0; n < of.length; n++) put(a + n, y, b, of[n]); }

        /** What stands on something that is there, or not at all. */
        void on(int a, int y, int b, BlockState... of) {
            for (int n = 0; n < of.length; n++) { int[] c = cell(a + n, b); if (c != null && !open(c[0], f + y - 1, c[1])) put(a + n, y, b, of[n]); }
        }

        /** A board on the wall with things on it. */
        void shelf(int a, BlockState... of) { for (int n = 0; n < of.length; n++) if (put(a + n, 3, 0, KalhnRooms.board())) put(a + n, 4, 0, of[n]); }

        /** A table so long, its parts joined. */
        void table(int a, int b, int len) {
            for (int n = 0; n < len; n++) {
                BlockState t = ModBlocks.HOUSE_TABLE.get().defaultBlockState();
                if (n > 0) t = t.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(right.getOpposite()), true);
                if (n < len - 1) t = t.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(right), true);
                put(a + n, 1, b, t);
            }
        }

        void bed(int a, Block of) {
            int[] h = cell(a, 0), t = cell(a, 1);
            BlockState s = of.defaultBlockState().setValue(BedBlock.FACING, to);
            if (!put(a, 1, 0, s.setValue(BedBlock.PART, BedPart.HEAD))) return;
            if (!put(a, 1, 1, s)) set(h[0], f + 1, h[1], AIR);
        }

        BlockState in(Block b) { return KalhnRooms.facing(b, to.getOpposite()); }

        BlockState cask() { return KalhnRooms.barrel(to.getOpposite()); }

        /** A chair at the wall, looking into the room. */
        BlockState seat() { return KalhnRooms.chair(to); }

        /** Cloth on the wall. */
        BlockState hung(Block banner) { return banner.defaultBlockState().setValue(WallBannerBlock.FACING, to.getOpposite()); }

        BlockState books() {
            BlockState s = in(Blocks.CHISELED_BOOKSHELF);
            for (BooleanProperty p : ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES) s = s.setValue(p, chance(0.8));
            return s;
        }
    }

    private static final BlockState UP = KalhnRooms.barrel(Direction.UP);

    private static BlockState of(Block b) { return b.defaultBlockState(); }

    private BlockState vial() { return ModBlocks.INK_VIAL.get().defaultBlockState().setValue(InkVialBlock.FILL, 1 + rnd.nextInt(3)); }

    private BlockState hat() { return ModBlocks.HAT_BLOCK.get().defaultBlockState().setValue(HatBlock.KIND, rnd.nextInt(3)); }

    /** How high the boards over this floor of the tower are. */
    private static int over(int f) { return f + 8 > 35 + 92 ? 35 + 93 : f + 8; }

    /** One floor of the tower: its walls panelled, beams under the boards, and in it a room for one thing the watch does. */
    void storey(int f, int k) {
        from(k, f, 199);
        line(f, k);
        Bay n = new Bay(f, Direction.NORTH), e = new Bay(f, Direction.EAST), s = new Bay(f, Direction.SOUTH), w = new Bay(f, Direction.WEST);
        BlockState lit = KalhnRooms.candles(3), stool = KalhnRooms.stool(), fern = of(Blocks.POTTED_FERN), pot = of(Blocks.DECORATED_POT), ink = KalhnRooms.inkwell();
        Block rug = null;
        switch (k) {
            // the hall: a fire, a desk where one asks, seats for those who wait
            case 0 -> {
                hearth(n);
                n.row(-3, 1, 3, KalhnRooms.chair(Direction.WEST), null, null, null, null, KalhnRooms.chair(Direction.EAST));
                for (Bay q : new Bay[]{e, w}) q.row(-3, 4, 0, q.hung(Blocks.CYAN_WALL_BANNER), null, null, null, null, q.hung(Blocks.CYAN_WALL_BANNER));
                e.row(-3, 1, 0, pot, e.seat(), e.seat(), e.seat(), e.seat(), pot);
                w.table(-2, 2, 4);
                w.on(-2, 2, 2, lit, ink, of(Blocks.POTTED_AZALEA), vial());
                w.row(-1, 1, 1, stool, stool);
                w.row(-2, 1, 0, w.books(), w.in(Blocks.CHEST), w.books(), w.books());
                w.on(-2, 2, 0, w.books(), null, w.books(), fern);
                w.shelf(-2, vial(), fern, pot, lit);
                for (int z = 3; z < 9; z++) for (int x = -1; x <= 0; x++) if (open(C + x, f + 1, C + z)) set(C + x, f + 1, C + z, Blocks.RED_CARPET);
            }
            // the kitchen, and the long table where they eat
            case 1 -> {
                hearth(n);
                n.row(-4, 1, 0, KalhnRooms.water(3), n.cask());
                n.row(2, 1, 0, KalhnRooms.lit(Blocks.SMOKER, n.to.getOpposite()), UP);
                n.on(-3, 2, 0, fern);
                n.on(3, 2, 0, of(Blocks.CAKE));
                e.table(-3, 1, 6);
                e.on(-3, 2, 1, lit, of(Blocks.CAKE), null, fern, null, lit);
                e.row(-3, 1, 0, e.seat(), e.seat(), e.seat(), e.seat(), e.seat(), e.seat());
                e.row(-2, 1, 2, stool, stool, stool, stool);
                w.row(-3, 1, 0, UP, w.cask(), of(Blocks.CRAFTING_TABLE), UP, w.cask(), w.in(Blocks.CHEST));
                w.on(-3, 2, 0, pot, null, lit, of(Blocks.MELON));
                w.shelf(-3, fern, pot, of(Blocks.FLOWER_POT), lit, pot, fern);
                s.row(-3, 1, 0, ModBlocks.WASHING_BARREL.get().defaultBlockState(), KalhnRooms.water(3), of(Blocks.COMPOSTER), KalhnRooms.lying(Blocks.HAY_BLOCK, s.to), s.cask(), s.cask());
                s.on(0, 2, 0, null, s.cask(), s.cask());
                dry(f);
            }
            // the store: casks in their rack, sacks, wood for the winter
            case 2 -> {
                for (int y = 1; y < 4; y++) n.row(-3, y, 0, n.cask(), n.cask(), of(Blocks.STRIPPED_SPRUCE_LOG), n.cask(), n.cask(), of(Blocks.STRIPPED_SPRUCE_LOG));
                BlockState bale = of(Blocks.HAY_BLOCK), wood = KalhnRooms.lying(Blocks.SPRUCE_LOG, Direction.WEST);
                e.row(-3, 1, 0, bale, bale, bale, UP, UP, pot);
                e.on(-3, 2, 0, bale, bale, null, UP, fern);
                e.row(-2, 1, 1, bale, null, null, UP);
                e.shelf(-3, pot, fern, of(Blocks.LANTERN), pot, UP, pot);
                w.row(-2, 1, 1, of(Blocks.COMPOSTER), null, null, UP);
                w.row(-1, 4, 0, w.hung(Blocks.BROWN_WALL_BANNER), null, null, w.hung(Blocks.BROWN_WALL_BANNER));
                n.on(-3, 4, 0, pot, null, UP, UP, null, pot);
                w.row(-3, 1, 0, wood, wood, wood, wood, w.in(Blocks.CHEST), w.cask());
                w.on(-3, 2, 0, wood, wood, wood);
                w.on(-3, 3, 0, wood, wood);
                s.row(-3, 1, 0, s.cask(), s.cask(), of(Blocks.CRAFTING_TABLE), of(Blocks.SMITHING_TABLE), UP, s.in(Blocks.CHEST));
                s.on(-3, 2, 0, s.cask(), null, lit, null, of(Blocks.COMPOSTER));
                s.shelf(-1, of(Blocks.LANTERN), of(Blocks.LANTERN), pot);
                // where all that comes in is written down
                s.table(-2, 3, 4);
                s.on(-2, 2, 3, lit, ink, of(Blocks.POTTED_FERN), UP);
                s.row(-1, 1, 2, stool, stool);
            }
            // where those sleep who watch by night
            case 3 -> {
                Block[] beds = {Blocks.CYAN_BED, Blocks.LIGHT_BLUE_BED, Blocks.WHITE_BED, Blocks.BROWN_BED, Blocks.CYAN_BED, Blocks.GREEN_BED};
                for (Bay q : new Bay[]{n, s}) {
                    for (int a = -3; a < 3; a += 2) q.bed(a, beds[(a + 3) / 2 + (q == s ? 3 : 0)]);
                    q.row(-2, 1, 0, UP, null, q.in(Blocks.CHEST), null, UP);
                    q.on(-2, 2, 0, lit, null, null, null, fern);
                    q.shelf(-3, fern, pot, of(Blocks.LANTERN), pot, null, lit);
                }
                w.table(-1, 1, 2);
                w.on(-1, 2, 1, lit, of(Blocks.CAKE));
                w.row(-1, 1, 0, w.seat(), w.seat());
                w.row(-1, 1, 2, stool, stool);
                w.row(-3, 4, 0, w.hung(Blocks.BROWN_WALL_BANNER), w.hung(Blocks.LIGHT_GRAY_WALL_BANNER), null, null, w.hung(Blocks.CYAN_WALL_BANNER), w.hung(Blocks.BROWN_WALL_BANNER));
                e.row(-3, 1, 0, UP, KalhnRooms.water(3), ModBlocks.WASHING_BARREL.get().defaultBlockState(), e.seat(), e.seat(), UP);
                e.row(-2, 4, 0, null, e.hung(Blocks.WHITE_WALL_BANNER), null, e.hung(Blocks.WHITE_WALL_BANNER));
                e.on(2, 2, 0, hat());
                e.on(-3, 2, 0, hat());
                rug = Blocks.BROWN_CARPET;
            }
            // the library; its books are in the walls
            case 4 -> {
                for (Bay q : new Bay[]{e, w}) {
                    q.table(-2, 1, 4);
                    q.on(-2, 2, 1, lit, ink, null, vial());
                    q.row(-2, 1, 0, q.seat(), null, q.seat(), stool);
                }
                n.row(-1, 1, 1, n.in(Blocks.LECTERN), n.in(Blocks.LECTERN));
                n.row(-3, 1, 0, UP, null, null, null, null, n.in(Blocks.CHEST));
                n.on(-3, 2, 0, lit);
                s.row(-2, 1, 0, s.seat(), pot, pot, s.seat());
                rug = Blocks.GREEN_CARPET;
            }
            // hats and cloaks for every weather
            case 5 -> {
                Block[] cloaks = {Blocks.BLUE_WALL_BANNER, Blocks.BROWN_WALL_BANNER, Blocks.CYAN_WALL_BANNER, Blocks.GRAY_WALL_BANNER, Blocks.GREEN_WALL_BANNER, Blocks.WHITE_WALL_BANNER};
                for (int a = -3; a < 3; a++) { n.put(a, 4, 0, n.hung(cloaks[a + 3])); s.put(a, 4, 0, s.hung(cloaks[(a + 5) % 6])); }
                n.row(-3, 1, 0, pot, n.seat(), n.seat(), n.seat(), n.seat(), pot);
                s.row(-3, 1, 0, UP, null, null, null, null, s.in(Blocks.CHEST));
                e.row(-3, 1, 0, UP, UP, UP, UP, UP, UP);
                e.on(-3, 2, 0, hat(), hat(), hat(), hat(), hat(), hat());
                w.row(-3, 1, 0, w.in(Blocks.LOOM), of(Blocks.CYAN_WOOL), of(Blocks.CRAFTING_TABLE), UP, of(Blocks.WHITE_WOOL), w.in(Blocks.LOOM));
                w.on(-2, 2, 0, of(Blocks.BROWN_WOOL), hat(), lit);
                w.shelf(-1, hat(), hat());
                rug = Blocks.LIGHT_GRAY_CARPET;
            }
            // ink and signs
            case 6 -> {
                for (int y = 3; y < 5; y++) for (int a = -2; a < 2; a++) n.put(a, y, 0, n.in(ModBlocks.SLATE_BOARD.get()).setValue(SlateBoardBlock.LEFT, a > -2).setValue(SlateBoardBlock.RIGHT, a < 1).setValue(SlateBoardBlock.UP, y == 3).setValue(SlateBoardBlock.DOWN, y == 4));
                for (Bay q : new Bay[]{n, e}) {
                    q.table(-2, 0, 4);
                    q.on(-2, 2, 0, vial(), ink, lit, vial());
                    q.row(-2, 1, 1, stool, null, null, stool);
                }
                e.shelf(-2, vial(), vial(), vial(), ink);
                w.row(-3, 1, 0, UP, w.cask(), w.cask(), UP, w.cask(), UP);
                w.on(-3, 2, 0, ink, null, vial(), ink, null, vial());
                w.shelf(-2, vial(), ink, vial(), vial());
                s.row(-2, 1, 0, s.books(), s.in(Blocks.CHEST), s.in(Blocks.LECTERN), s.books());
                s.on(-2, 2, 0, s.books(), null, null, lit);
                rug = Blocks.CYAN_CARPET;
            }
            // herbs for the sick and the kitchen grow here all winter
            case 7 -> {
                BlockState[] plants = {of(Blocks.AZALEA), of(Blocks.FERN), of(Blocks.FLOWERING_AZALEA), of(Blocks.ALLIUM), of(Blocks.AZALEA), of(Blocks.LILY_OF_THE_VALLEY)};
                BlockState moss = of(Blocks.MOSS_BLOCK);
                for (Bay q : new Bay[]{e, w}) { q.row(-3, 1, 0, moss, moss, moss, moss, moss, moss); q.on(-3, 2, 0, plants); q.shelf(-2, fern, of(Blocks.POTTED_ALLIUM), of(Blocks.POTTED_BLUE_ORCHID), fern); }
                n.row(-3, 1, 0, KalhnRooms.water(3), of(Blocks.COMPOSTER), UP, UP, n.in(Blocks.CHEST), pot);
                n.on(-1, 2, 0, of(Blocks.BREWING_STAND), lit);
                n.shelf(-2, of(Blocks.POTTED_CORNFLOWER), vial(), vial(), of(Blocks.POTTED_FERN));
                s.row(-2, 1, 0, pot, s.seat(), s.seat(), pot);
                dry(f);
            }
            // charts of the sea and of the sky's ways over it
            case 8 -> {
                n.table(-2, 0, 4);
                n.on(-2, 2, 0, lit, null, ink, of(Blocks.LANTERN));
                for (Bay q : new Bay[]{n, s}) q.row(-2, 5, 0, q.hung(Blocks.LIGHT_GRAY_WALL_BANNER), q.hung(Blocks.WHITE_WALL_BANNER), q.hung(Blocks.WHITE_WALL_BANNER), q.hung(Blocks.LIGHT_GRAY_WALL_BANNER));
                n.row(-1, 1, 1, stool);
                e.row(-2, 1, 0, of(Blocks.CARTOGRAPHY_TABLE), e.books(), e.books(), of(Blocks.CARTOGRAPHY_TABLE));
                e.on(-2, 2, 0, null, e.books(), e.books(), lit);
                w.row(-2, 1, 0, w.cask(), w.in(Blocks.CHEST), w.cask(), w.cask());
                w.on(-2, 2, 0, w.cask(), null, w.cask(), of(Blocks.LANTERN));
                s.row(-2, 1, 0, s.seat(), null, null, s.seat());
                rug = Blocks.BROWN_CARPET;
            }
            // what was seen from up here in all the years, written down
            case 9 -> {
                n.row(-2, 1, 0, n.in(Blocks.LECTERN), stool, null, n.in(Blocks.LECTERN));
                e.row(-1, 1, 0, UP, e.in(Blocks.CHEST));
                e.on(-1, 2, 0, lit);
                w.table(-1, 0, 2);
                w.on(-1, 2, 0, ink, lit);
                w.row(-1, 1, 1, stool);
                s.row(-1, 1, 0, s.seat(), pot);
                rug = Blocks.RED_CARPET;
            }
            // the room of the stars
            case 10 -> {
                e.row(-1, 1, 0, of(Blocks.WAXED_CUT_COPPER), of(Blocks.CARTOGRAPHY_TABLE));
                e.on(-1, 2, 0, of(Blocks.LIGHTNING_ROD), lit);
                w.row(-1, 1, 0, w.in(Blocks.LECTERN), w.in(Blocks.CHEST));
                n.row(-1, 1, 0, n.seat(), n.seat());
                s.row(-1, 1, 0, UP, UP);
                s.on(-1, 2, 0, KalhnRooms.candles(4), of(Blocks.AMETHYST_CLUSTER));
                for (Bay q : new Bay[]{n, e, s, w}) q.row(-1, 5, 0, q.hung(Blocks.BLUE_WALL_BANNER), q.hung(Blocks.BLUE_WALL_BANNER));
                rug = Blocks.BLUE_CARPET;
            }
            // whoever minds the light sits right under it
            default -> {
                n.row(-1, 1, 0, UP, UP);
                n.on(-1, 2, 0, of(Blocks.LANTERN), of(Blocks.LANTERN));
                e.row(-1, 1, 0, e.cask(), e.cask());
                w.row(-1, 1, 0, w.seat(), UP);
                w.on(0, 2, 0, lit);
                s.row(-1, 1, 0, s.in(Blocks.CHEST), UP);
            }
        }
        // a rug where there is room for one between the stair and the walls
        for (int x = C - 11; x < C + 11; x++) for (int z = C - 11; z < C + 11; z++)
            if (rug != null && Math.hypot(x + 0.5 - C, z + 0.5 - C) < 5.4 && Math.max(Math.abs(x + 0.5 - C), Math.abs(z + 0.5 - C)) > 3 && inTower(x, f, z) && open(x, f + 1, z) && !open(x, f, z)) set(x, f + 1, z, rug);
        lamps(f);
    }

    /** An open fire between pillars of stone, its flue in the wall. */
    private void hearth(Bay q) {
        BlockState brick = of(Blocks.STONE_BRICKS);
        for (int a = -2; a < 2; a++) {
            boolean side = a == -2 || a == 1;
            int[] c = q.cell(a, 0), d = q.cell(a, 1);
            set(c[0], q.f, c[1], brick);
            set(d[0], q.f, d[1], brick);
            for (int y = 1; y < 7; y++) q.put(a, y, 0, y < 3 ? side ? brick : y == 1 ? Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, q.to.getOpposite()) : null : y > 3 && side ? null : brick);
            if (side) q.put(a, 4, 0, a < 0 ? KalhnRooms.candles(3) : of(Blocks.POTTED_FERN));
        }
    }

    /** Bundles of herbs under the beams. */
    private void dry(int f) {
        for (int x = C - 8; x < C + 8; x++) for (int z = C - 8; z < C + 8; z++)
            if (inTower(x, f, z) && beam(x, z) && hash(x, z, f) < 0.45 && open(x, over(f) - 2, z) && !open(x, over(f) - 1, z)) set(x, over(f) - 2, z, ModBlocks.HERB_BUNDLE.get().defaultBlockState().setValue(HerbBundleBlock.KIND, rnd.nextInt(4)));
    }

    /** Whether a beam goes here: two and two of them, round the stair. */
    private static boolean beam(int x, int z) { return x == C - 4 || x == C + 3 || z == C - 4 || z == C + 3; }

    private static final Block[] PANELS = {Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.STONE_BRICKS, Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_SPRUCE_WOOD, Blocks.OAK_PLANKS, Blocks.CALCITE, Blocks.STRIPPED_SPRUCE_WOOD, Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS, Blocks.STONE_BRICKS};

    /** Panels as high as one stands, plaster over them, posts between; books in the wall where they are kept; a floor with a border, and beams. */
    private void line(int f, int k) {
        int up = over(f);
        boolean books = k == 4 || k == 9;
        for (int x = C - 12; x < C + 12; x++) for (int z = C - 12; z < C + 12; z++) {
            boolean in = inTower(x, f, z), edge = false;
            for (Direction d : WAYS) edge |= inTower(x + d.getStepX(), f, z + d.getStepZ()) != in;
            if (in) {
                for (int y = f + 1; y < up; y++) if (get(x, y, z).is(Blocks.BROWN_STAINED_GLASS)) set(x, y, z, AIR);
                if (get(x, f, z).is(Blocks.SPRUCE_PLANKS) && Math.max(Math.abs(x + 0.5 - C), Math.abs(z + 0.5 - C)) > 2) set(x, f, z, k == 0 ? edge ? Blocks.STONE_BRICKS : (x + z & 1) == 0 ? Blocks.POLISHED_ANDESITE : Blocks.ANDESITE : edge ? Blocks.DARK_OAK_PLANKS : Blocks.SPRUCE_PLANKS);
                if (beam(x, z) && up - f > 6 && open(x, up - 1, z)) set(x, up - 1, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, x == C - 4 || x == C + 3 ? Direction.Axis.Z : Direction.Axis.X));
                continue;
            }
            // not over the way in
            if (!edge || k == 0 && z > C && Math.abs(x + 0.5 - C) < 3) continue;
            double a = Math.atan2(z + 0.5 - C, x + 0.5 - C) / (Math.PI / 6);
            boolean post = Math.abs(a - 0.5 - Math.round(a - 0.5)) * Math.PI / 6 * Math.hypot(x + 0.5 - C, z + 0.5 - C) < 0.55;
            for (int y = f + 1; y < up; y++) {
                int h = y - f;
                if (h > 3 && open(x, y, z) || get(x, y, z).is(Blocks.BROWN_STAINED_GLASS)) continue;
                set(x, y, z, post ? Blocks.STRIPPED_DARK_OAK_LOG : books && h < 5 ? h == 4 ? Blocks.DARK_OAK_PLANKS : Blocks.BOOKSHELF : h < 3 ? PANELS[k] : h == 3 || y == up - 1 ? Blocks.DARK_OAK_PLANKS : Blocks.CALCITE);
            }
        }
    }

    /** Lamps on chains round the stair: from the beams where these cross and, on the wide floors, from their middle too; or from the boards. */
    private void lamps(int f) {
        int up = over(f);
        for (int a = 0; a < 4; a++) {
            int x = (a & 1) == 0 ? C - 4 : C + 3, z = (a & 2) == 0 ? C - 4 : C + 3;
            if (!inTower(x, f, z)) { if (a % 3 == 0) z = a == 0 ? C - 1 : C; else x = a == 1 ? C : C - 1; }
            int y = up - 1;
            while (y > up - 3 && !open(x, y, z)) y--;
            if (!inTower(x, f, z) || !open(x, y, z)) continue;
            if (up - f > 6) set(x, y--, z, Blocks.CHAIN);
            set(x, y, z, KalhnRooms.lamp());
        }
        if (up - f > 6) for (int[] q : new int[][]{{C - 4, C}, {C + 3, C - 1}, {C, C - 4}, {C - 1, C + 3}}) {
            boolean wide = inTower(q[0] + (q[0] < C - 1 ? -2 : q[0] > C ? 2 : 0), f, q[1] + (q[1] < C - 1 ? -2 : q[1] > C ? 2 : 0));
            if (!wide || !open(q[0], up - 2, q[1]) || open(q[0], up - 1, q[1])) continue;
            set(q[0], up - 2, q[1], Blocks.CHAIN);
            set(q[0], up - 3, q[1], KalhnRooms.lamp());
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

    void gate() {
        int z0 = C;
        while (use[at(C, z0)] != KalhnTown.WALL) z0++;
        int z1 = z0;
        while (use[at(C, z1)] == KalhnTown.WALL) z1++;
        int mid = C + (int) Math.round(KalhnTown.main(z0 - C));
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
        gateway = z0;
        // a grating drawn up under the arch, lamps along the way through, and cloth at the inner side
        for (int x = mid - 2; x <= mid + 2; x++) for (int y = 11; y < 13; y++) if (y == 11 || Math.abs(x - mid) < 2) set(x, y, z1 - 1, Blocks.IRON_BARS);
        for (int z = z0; z < z1 - 1; z += 3) set(mid, 12, z, KalhnRooms.lamp());
        for (int s = -1; s <= 1; s += 2) {
            set(mid + s * 4, 11, z0 - 3, Blocks.CYAN_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, Direction.NORTH));
            set(mid + s * 3, 10, z0 - 3, Blocks.SPRUCE_FENCE);
            set(mid + s * 3, 9, z0 - 3, KalhnRooms.lamp());
        }
        wallWalk();
    }

    // ------------------------------------------------------------------------------------------------ up on the wall

    /** The way along the top of the sea wall: through the bastions, a rail toward the town, lights, and stairs up to it from the street. */
    private void wallWalk() {
        int top = 11;
        for (double[] b : bastions) guardroom(b[0], b[1], b[2]);
        for (int x = 1; x < N - 1; x++) for (int z = 1; z < N - 1; z++) if (use[at(x, z)] == KalhnTown.WALL) {
            double q = rr[at(x, z)] - KalhnTown.RIM;
            boolean brink = false;
            for (Direction d : WAYS) brink |= paved(x + d.getStepX(), z + d.getStepZ()) || use[at(x + d.getStepX(), z + d.getStepZ())] == KalhnTown.YARD;
            if (q > 2.1) {
                // a light between two merlons
                if (Math.floorMod((int) Math.floor(Math.atan2(z - C, x - C) * KalhnTown.RIM), 24) == 2 && open(x, top + 2, z) && !open(x, top + 1, z)) set(x, top + 2, z, Blocks.LANTERN);
                continue;
            }
            if (gated(x, z)) continue;
            if (!brink) {
                for (int y = top + 1; y <= top + 3; y++) set(x, y, z, AIR);
                set(x, top, z, KalhnTown.paving(x, z).is(Blocks.SMOOTH_STONE) ? Blocks.ANDESITE : Blocks.STONE_BRICKS);
            } else if (open(x, top + 1, z)) set(x, top + 1, z, Blocks.STONE_BRICK_WALL);
        }
        List<int[]> done = new ArrayList<>();
        for (int n = 0; n < N * N && done.size() < 6; n++) {
            int c = (int) (n * 4001L % (N * N)), x = c % N, z = c / N;
            if (x < 9 || z < 9 || x > N - 10 || z > N - 10 || !paved(x, z)) continue;
            boolean far = true;
            for (int[] o : done) far &= Math.hypot(o[0] - x, o[1] - z) > 48;
            if (!far) continue;
            for (Direction d : WAYS) for (int s = -1; s <= 1; s += 2) if (far && stair(x, z, d, s)) { done.add(new int[]{x, z}); far = false; }
        }
    }

    /** Whether this place is in the gatehouse, which is as wide as its two turrets. */
    private boolean gated(int x, int z) { return z > C && Math.abs(x - C - Math.round(KalhnTown.main(gateway - C))) <= 9; }

    private int gateway;

    /** Seven steps along the wall from here, going {@code d}; {@code s} is the hand on which the wall is. */
    private boolean stair(int x, int z, Direction d, int s) {
        Direction r = s > 0 ? d.getClockWise() : d.getCounterClockWise();
        int g = top(x, z), rise = 11 - g;
        if (g != 6) return false;
        for (int n = -1; n <= rise + 1; n++) for (int b = 0; b < 3; b++) {
            int px = x + n * d.getStepX() - b * r.getStepX(), pz = z + n * d.getStepZ() - b * r.getStepZ();
            if (!paved(px, pz) || top(px, pz) != g) return false;
            for (int y = g + 1; y < g + (b == 0 && n >= 0 ? 9 : 4); y++) if (!open(px, y, pz)) return false;
            if (b == 0 && n >= 0 && use[at(px + r.getStepX(), pz + r.getStepZ())] != KalhnTown.WALL) return false;
        }
        int lx = x + rise * d.getStepX() + r.getStepX(), lz = z + rise * d.getStepZ() + r.getStepZ();
        if (!open(lx, 13, lz) || gated(lx, lz) || !get(lx, 12, lz).is(Blocks.STONE_BRICK_WALL) || !open(lx + r.getStepX(), 12, lz + r.getStepZ())) return false;
        for (int n = 0; n <= rise; n++) {
            int px = x + n * d.getStepX(), pz = z + n * d.getStepZ(), y = Math.min(11, g + 1 + n);
            for (int u = g + 1; u < y; u++) set(px, u, pz, masonry(px, u, pz));
            set(px, y, pz, n < rise ? Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, d) : Blocks.STONE_BRICKS.defaultBlockState());
        }
        // at its head the rail goes round the landing instead
        set(lx, 12, lz, AIR);
        set(x + rise * d.getStepX(), 12, z + rise * d.getStepZ(), AIR);
        return true;
    }

    private boolean is(int x, int y, int z, Block of) { BlockState s = get(x, y, z); return s != null && s.is(of); }

    private final List<double[]> bastions = new ArrayList<>();

    /** Inside a bastion, on the way along the wall: a round room with slits to the sea, a table, casks and a lamp. */
    private void guardroom(double cx, double cz, double rad) {
        double way = Math.atan2(cz - C, cx - C);
        int f = 11;
        for (int x = (int) (cx - rad); x <= cx + rad; x++) for (int z = (int) (cz - rad); z <= cz + rad; z++) {
            double d = Math.hypot(x + 0.5 - cx, z + 0.5 - cz), a = Math.atan2(z + 0.5 - cz, x + 0.5 - cx) - way;
            a = Math.abs(Math.atan2(Math.sin(a), Math.cos(a)));
            boolean slit = d < rad && (a * d < 0.55 || Math.abs(a - 1) * d < 0.55);
            if (gated(x, z)) continue;
            if (d < rad - 1.2) {
                set(x, f, z, Blocks.SPRUCE_PLANKS);
                for (int y = f + 1; y < f + 4; y++) set(x, y, z, AIR);
                if (d < rad - 2.4 || a > 1.3) continue;
                // along its outer half
                int n = (int) (hash(x, z, 131) * 6);
                if (a > 0.75 && a < 1.25) { set(x, f + 1, z, KalhnRooms.stool()); continue; }
                set(x, f + 1, z, a < 0.75 ? ModBlocks.HOUSE_TABLE.get().defaultBlockState() : KalhnRooms.barrel(Direction.UP));
                if (a < 0.75) set(x, f + 2, z, n < 2 ? KalhnRooms.candles(2) : n < 3 ? KalhnRooms.inkwell() : AIR);
            } else if (slit) set(x, f + 2, z, AIR);
        }
        // the parts of the table joined
        Block table = ModBlocks.HOUSE_TABLE.get();
        for (int x = (int) (cx - rad); x <= cx + rad; x++) for (int z = (int) (cz - rad); z <= cz + rad; z++) if (is(x, f + 1, z, table)) {
            BlockState t = get(x, f + 1, z);
            for (Direction d : WAYS) t = t.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d), is(x + d.getStepX(), f + 1, z + d.getStepZ(), table));
            set(x, f + 1, z, t);
        }
        int x = (int) Math.floor(cx), z = (int) Math.floor(cz);
        if (!gated(x, z)) set(x, f + 3, z, KalhnRooms.lamp());
    }
}
