package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.block.HatBlock;
import com.fimkov.witchsatelier.block.HerbBundleBlock;
import com.fimkov.witchsatelier.block.InkVialBlock;
import com.fimkov.witchsatelier.block.StallBlock;
import com.fimkov.witchsatelier.entity.TownTrades;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.List;

import static com.fimkov.witchsatelier.world.kalhn.KalhnRooms.*;

/**
 * The six shops of the traders, on the ground floor, and their workrooms over the bedroom. A shop has a side for the customers and a
 * counter with the goods on it, and behind that the trader's side with shelves up to the ceiling; where the house is large enough the
 * trade is worked at beside or behind it. How the room is laid out hangs on its shape, and on how many of this trade there are already.
 * <p>
 * Places are counted here from the wall across from the stair: a from there to the stair, j from the door inward as in {@link KalhnRooms}.
 */
final class KalhnTraders {
    private final KalhnRooms r;
    /** How many columns there are beside the stair, how deep the room is, and the column of the door. */
    private final int across, deep, door;
    /** Which of the traders of this kind it is, and which of those with a workroom upstairs. */
    private final int nth, above;

    private KalhnTraders(KalhnRooms r) {
        this.r = r;
        across = r.wide - 1;
        deep = r.deep;
        door = r.stair == 0 ? r.wide - 1 - r.door : r.door;
        int n = 0, up = 0;
        for (KalhnRooms q : r.town.rooms) if (q != r && q.kind == Kind.TRADER && q.shop == r.shop) { n++; if (q.flights > 1) up++; }
        nth = n;
        above = up;
    }

    static void furnish(KalhnRooms r) {
        KalhnTraders t = new KalhnTraders(r);
        if (r.storey() == 0) t.shop(); else { KalhnUpstairs.rail(r); t.workroom(); t.open(); }
        r.light(11);
        r.beams();
    }

    // ------------------------------------------------------------------------------------------------ the grid

    private int i(int a) { return r.stair == 0 ? r.wide - 1 - a : a; }

    private Direction way(int a, int j) { return r.way(r.stair == 0 ? -a : a, j); }

    private boolean fits(int a, int j) { return r.fits(new int[]{i(a), j}); }

    /** Puts it on the floor if there is room and nobody's way is shut by it. */
    private boolean low(int a, int j, BlockState s) {
        if (!fits(a, j)) return false;
        r.put(i(a), 0, j, s);
        return true;
    }

    /** Puts it over something; before a window only what is small. */
    private void up(int a, int y, int j, BlockState s) {
        if (s == null || !r.room(i(a), j) || !r.free(i(a), y, j) || r.glass(i(a), j) && (y > 1 || s.isSolid())) return;
        r.put(i(a), y, j, s);
    }

    /** A lantern on a chain, where nobody walks under it. */
    private void lantern(int a, int j) {
        if (!r.room(i(a), j) || r.free(i(a), 0, j) || !r.free(i(a), 2, j) || !r.free(i(a), 3, j) || r.get(i(a), HEAD, j).isAir()) return;
        // a tall hat needs the room under it
        boolean hat = r.get(i(a), 1, j).getBlock() instanceof HatBlock;
        if (!hat) r.put(i(a), 3, j, Blocks.CHAIN);
        r.put(i(a), hat ? 3 : 2, j, lamp());
    }

    private void floor(int a0, int j0, int a1, int j1, Block b) {
        for (int a = a0; a <= a1; a++) for (int j = j0; j <= j1; j++) if (r.room(i(a), j) && !r.get(i(a), -1, j).is(Blocks.SPRUCE_STAIRS)) r.put(i(a), -1, j, b);
    }

    /** A rug, for each trade of another colour; it goes round what stands there already. */
    private void rug(int a0, int j0, int a1, int j1) {
        Block of = switch (r.shop) {
            case TownTrades.STATIONER -> Blocks.LIGHT_GRAY_CARPET;
            case TownTrades.INKS -> Blocks.GRAY_CARPET;
            case TownTrades.HATTER -> Blocks.RED_CARPET;
            case TownTrades.BAKER -> Blocks.BROWN_CARPET;
            case TownTrades.HERBS -> nth % 4 > 1 ? Blocks.BROWN_CARPET : Blocks.MOSS_CARPET;
            default -> Blocks.CYAN_CARPET;
        };
        for (int a = a0; a <= Math.min(a1, across - 1); a++) for (int j = j0; j <= j1; j++) if (r.room(i(a), j) && r.free(i(a), 0, j) && r.free(i(a), 1, j) && !r.get(i(a), -1, j).isAir()) r.put(i(a), 0, j, of);
    }

    /** A line along a wall or a counter: k along it from its first place, b away from it into the room. */
    private final class Line {
        final int a, j, da, dj, oa, oj;

        Line(int a, int j, int da, int dj, int oa, int oj) { this.a = a; this.j = j; this.da = da; this.dj = dj; this.oa = oa; this.oj = oj; }

        int a(int k, int b) { return a + k * da + b * oa; }

        int j(int k, int b) { return j + k * dj + b * oj; }

        Direction into() { return way(oa, oj); }

        Direction along() { return way(da, dj); }

        boolean low(int k, int b, BlockState s) { return KalhnTraders.this.low(a(k, b), j(k, b), s); }

        void up(int k, int y, int b, BlockState s) { KalhnTraders.this.up(a(k, b), y, j(k, b), s); }

        boolean glass(int k) { return r.glass(i(a(k, 0)), j(k, 0)); }

        /** Whether a group so long and so deep fits here, away from the windows, with a free place before its middle. */
        boolean takes(int len, int depth) {
            int[][] all = new int[len * depth][];
            for (int k = 0; k < len; k++) {
                if (!r.room(i(a(k, 0)), j(k, 0)) || glass(k)) return false;
                for (int b = 0; b < depth; b++) all[k * depth + b] = new int[]{i(a(k, b)), j(k, b)};
            }
            int[] ahead = {i(a(len / 2, depth)), j(len / 2, depth)};
            return r.room(ahead[0], ahead[1]) && r.clear(ahead[0], ahead[1]) && r.fits(all);
        }

        Line from(int k) { return new Line(a(k, 0), j(k, 0), da, dj, oa, oj); }
    }

    /** The wall across from the door, the one across from the stair and the one with the door. */
    private Line back(int a) { return new Line(a, deep - 1, 1, 0, 0, -1); }

    private Line side(int j) { return new Line(0, j, 0, 1, 1, 0); }

    private Line front(int a) { return new Line(a, 0, 1, 0, 0, 1); }

    // ------------------------------------------------------------------------------------------------ things

    /** A piece of a counter; its board stands out toward the customer. */
    private static BlockState desk(Direction to) { return under(Blocks.DARK_OAK_STAIRS, to.getOpposite()); }

    private static BlockState step(Block stairs, Direction back) { return facing(stairs, back); }

    private static BlockState cornice() { return slab(Blocks.DARK_OAK_SLAB, SlabType.TOP); }

    private static BlockState post() { return Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(); }

    private BlockState hat(int n) { return ModBlocks.HAT_BLOCK.get().defaultBlockState().setValue(HatBlock.KIND, Math.floorMod(n + nth, 3)); }

    /** Cloth is sold by the length, in two tones that go together in each house; and the same folded. */
    private static final Block[][] LENGTHS = {{Blocks.CYAN_WALL_BANNER, Blocks.LIGHT_BLUE_WALL_BANNER}, {Blocks.PURPLE_WALL_BANNER, Blocks.MAGENTA_WALL_BANNER}, {Blocks.BLUE_WALL_BANNER, Blocks.LIGHT_GRAY_WALL_BANNER}, {Blocks.GREEN_WALL_BANNER, Blocks.WHITE_WALL_BANNER}};
    private static final Block[][] FOLDED = {{Blocks.CYAN_CARPET, Blocks.LIGHT_BLUE_CARPET}, {Blocks.PURPLE_CARPET, Blocks.MAGENTA_CARPET}, {Blocks.BLUE_CARPET, Blocks.LIGHT_GRAY_CARPET}, {Blocks.GREEN_CARPET, Blocks.WHITE_CARPET}};

    private Block length(int n) { return LENGTHS[nth % LENGTHS.length][n & 1]; }

    private BlockState folded(int n) { return FOLDED[nth % FOLDED.length][n & 1].defaultBlockState(); }

    /** Cloth as it is kept: a length hung from a rail over a cask with folded pieces on it. */
    private BlockState[] cloth(int n, Direction to) { return new BlockState[]{barrel(Direction.UP), folded(n + 1), hanging(length(n), to), cornice()}; }

    /** One part of a stall with two of its six goods. */
    private BlockState stall(int part, Direction to) { return ModBlocks.STALL.get().defaultBlockState().setValue(StallBlock.FACING, to).setValue(StallBlock.KIND, r.shop).setValue(StallBlock.PART, part); }

    /** Of the baker: the baskets with loaves, the tub of flour, a crock, a jar of jam, and corn in the sheaf under the ceiling. */
    private BlockState bread(int n, Direction to) { return stall(n & 1, to); }

    private static BlockState flour() { return Blocks.POWDER_SNOW_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3); }

    private static BlockState crock() { return Blocks.FLOWER_POT.defaultBlockState(); }

    private static BlockState jam() { return ModBlocks.INK_VIAL.get().defaultBlockState().setValue(InkVialBlock.FILL, 3).setValue(InkVialBlock.INK, InkType.BLOOD); }

    private static BlockState sheaf() { return ModBlocks.HERB_BUNDLE.get().defaultBlockState().setValue(HerbBundleBlock.KIND, 1); }

    private static BlockState corn() { return Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 6); }

    /** A length of cloth, or a sheet of paper, hung on the wall; it is two blocks long. */
    private void hang(Line w, int k, Block banner) {
        if (!w.glass(k) && r.free(i(w.a(k, 0)), 1, w.j(k, 0))) w.up(k, 2, 0, hanging(banner, w.into()));
    }

    /** Something small of the trade, to stand on a shelf or a counter. */
    private BlockState ware(int n, Direction to) {
        int k = Math.floorMod(n, 4);
        return switch (r.shop) {
            case TownTrades.STATIONER -> k == 0 ? inkwell() : k == 2 ? candles(3) : r.vial();
            case TownTrades.INKS -> k == 3 ? inkwell() : k == 2 ? candles(3) : r.vial();
            case TownTrades.HATTER -> hat(n);
            case TownTrades.BAKER -> k == 0 ? jug(to) : k == 2 ? candles(3) : k == 1 ? jam() : crock();
            case TownTrades.HERBS -> k == 3 ? Blocks.POTTED_RED_MUSHROOM.defaultBlockState() : r.plant();
            default -> k == 0 ? facing(ModBlocks.ARCANE_LENS.get(), to) : k == 1 ? Blocks.LIGHTNING_ROD.defaultBlockState() : k == 2 ? Blocks.AMETHYST_CLUSTER.defaultBlockState() : Blocks.LANTERN.defaultBlockState();
        };
    }

    /** One part of the shelves behind a counter, from the floor to the ceiling. */
    private BlockState[] rack(int n, Direction to) {
        BlockState w = ware(n, to), v = ware(n + 1, to), s = ledge(to), top = cornice(), books = Blocks.BOOKSHELF.defaultBlockState();
        int k = Math.floorMod(n, 3);
        return switch (r.shop) {
            case TownTrades.STATIONER -> k == 0 ? new BlockState[]{barrel(to), w, r.books(to, 0.5), top} : k == 1 ? new BlockState[]{books, r.books(to, 0.8), books, top} : new BlockState[]{r.books(to, 0.4), w, s, v};
            case TownTrades.INKS -> k == 1 ? new BlockState[]{barrel(to), barrel(to), s, w} : new BlockState[]{barrel(to), w, s, v};
            case TownTrades.HATTER -> k == 1 ? cloth(n / 3, to) : new BlockState[]{barrel(to), w, s, v};
            case TownTrades.BAKER -> k == 0 ? new BlockState[]{bread(0, to), null, s, jug(to)} : k == 1 ? new BlockState[]{barrel(to), jam(), s, crock()} : new BlockState[]{barrel(Direction.UP), crock(), null, sheaf()};
            case TownTrades.HERBS -> k == 1 ? new BlockState[]{barrel(to), w, null, r.herbs()} : new BlockState[]{barrel(to), w, s, v};
            default -> new BlockState[]{barrel(to), w, s, v};
        };
    }

    /** Shelves along a wall, the same to the left and to the right of their middle; before a window they are low. */
    private void racks(Line w, int len) {
        for (int k = 0; k < len; k++) {
            BlockState[] s = rack(Math.abs(2 * k - len + 1) / 2 + nth, w.into());
            // nothing can be hung on a rack that stands free: there the cloth lies folded
            if (s[2] != null && s[2].getBlock() instanceof WallBannerBlock && r.room(i(w.a(k, -1)), w.j(k, -1))) s = new BlockState[]{s[0], s[1], ledge(w.into()), folded(k)};
            if (!w.low(k, 0, !w.glass(k) ? s[0] : baker() ? bread(k, w.into()) : barrel(w.into()))) continue;
            if (w.glass(k)) { if (baker()) continue; w.up(k, 1, 0, r.pot()); continue; }
            for (int y = 1; y < 4; y++) w.up(k, y, 0, s[y]);
        }
    }

    /** A counter: in its middle the goods, three or six long, and beside them a board with what the trader needs at hand. */
    private void counter(Line w, int len, boolean lamps) {
        int goods = len >= 7 ? 6 : len >= 3 ? 3 : 0, from = (len - goods) / 2;
        boolean turn = w.along() == w.into().getClockWise();
        for (int k = 0; k < len; k++) {
            int part = k - from;
            boolean stall = part >= 0 && part < goods;
            BlockState s = stall ? stall(turn ? 2 - part % 3 : part % 3, w.into()) : desk(w.into());
            if (!w.low(k, 0, s) || stall) continue;
            w.up(k, 1, 0, k == 0 ? ware(nth, w.into()) : candles(3));
        }
        if (lamps && goods > 0) { lantern(w.a(from, 0), w.j(from, 0)); lantern(w.a(from + goods - 1, 0), w.j(from + goods - 1, 0)); }
    }

    /** A table of these parts, a thing on each, joined to one board. */
    private void table(int a0, int j0, int a1, int j1) {
        List<int[]> all = new ArrayList<>();
        Block t = ModBlocks.HOUSE_TABLE.get();
        for (int a = a0; a <= a1; a++) for (int j = j0; j <= j1; j++) if (low(a, j, t.defaultBlockState())) all.add(new int[]{a, j});
        int n = 0;
        for (int[] c : all) up(c[0], 1, c[1], task(n++));
    }

    /** What lies on a table somebody works at; null is a free place for the hands. */
    private BlockState task(int n) {
        int k = Math.floorMod(n, 3);
        return switch (r.shop) {
            case TownTrades.STATIONER -> k == 0 ? inkwell() : k == 1 ? null : candles(2);
            case TownTrades.INKS -> k == 0 ? Blocks.BREWING_STAND.defaultBlockState() : k == 1 ? r.vial() : Blocks.POTTED_BLUE_ORCHID.defaultBlockState();
            case TownTrades.HATTER -> k == 0 ? hat(n) : k == 1 ? folded(n) : candles(2);
            case TownTrades.BAKER -> k == 0 ? Blocks.WHITE_CARPET.defaultBlockState() : k == 1 ? crock() : candles(2);
            case TownTrades.HERBS -> k == 0 ? Blocks.BREWING_STAND.defaultBlockState() : k == 1 ? Blocks.MOSS_CARPET.defaultBlockState() : r.plant();
            default -> k == 0 ? Blocks.AMETHYST_CLUSTER.defaultBlockState() : k == 1 ? facing(ModBlocks.ARCANE_LENS.get(), way(1, 0)) : candles(2);
        };
    }

    // ------------------------------------------------------------------------------------------------ where the trade is worked at

    /** The piece by which one knows the trade, three wide at a wall; an oven and a bed of herbs are two deep where there is room. */
    private boolean works(Line w, boolean large) {
        large &= w.takes(3, 2);
        if (!large && !w.takes(3, 1)) return false;
        Direction to = w.into(), al = w.along();
        switch (r.shop) {
            case TownTrades.STATIONER -> {
                // the bench in a niche between the cases
                BlockState b = Blocks.BOOKSHELF.defaultBlockState();
                column(w, 0, b, r.books(to, 0.8), b, cornice());
                column(w, 1, facing(ModBlocks.PEN_BENCH.get(), to), null, r.books(to, 0.6), cornice());
                column(w, 2, r.books(to, 0.6), b, r.books(to, 0.8), cornice());
                w.low(1, 1, stool());
            }
            case TownTrades.INKS -> {
                Block b = Blocks.DEEPSLATE_BRICKS;
                for (int k = 0; k < 3; k += 2) column(w, k, b.defaultBlockState(), b.defaultBlockState(), under(Blocks.DEEPSLATE_BRICK_STAIRS, k == 0 ? al.getOpposite() : al), b.defaultBlockState());
                // the kettle hangs over the fire
                column(w, 1, lit(Blocks.FURNACE, to), water(3), Blocks.CHAIN.defaultBlockState(), b.defaultBlockState());
            }
            case TownTrades.HATTER -> {
                for (int k = 0; k < 3; k += 2) { w.low(k, 0, facing(k == 0 ? ModBlocks.TAILOR_TABLE.get() : Blocks.LOOM, to)); hang(w, k, length(k / 2)); }
                column(w, 1, barrel(to), hat(1), ledge(to), hat(2));
            }
            case TownTrades.BAKER -> {
                if (r.storey() == 0) { oven(w, large); break; }
                // over the shop only what does not need the great oven
                column(w, 0, flour(), null, null, sheaf());
                column(w, 1, lit(Blocks.SMOKER, to), Blocks.BRICKS.defaultBlockState(), Blocks.BRICK_WALL.defaultBlockState(), Blocks.BRICK_WALL.defaultBlockState());
                column(w, 2, bread(0, to), null, ledge(to), crock());
            }
            case TownTrades.HERBS -> {
                // in every other pair of shops they are not grown but dried, over the table where they are bound
                if (nth % 4 > 1) {
                    column(w, 0, barrel(to), r.plant(), ledge(to), r.plant());
                    column(w, 1, ModBlocks.HOUSE_TABLE.get().defaultBlockState(), Blocks.MOSS_CARPET.defaultBlockState(), null, r.herbs());
                    column(w, 2, ModBlocks.HOUSE_TABLE.get().defaultBlockState(), candles(2), null, r.herbs());
                    w.low(1, 1, stool());
                    break;
                }
                Block[] grows = {Blocks.FLOWERING_AZALEA, Blocks.FERN, Blocks.AZALEA, Blocks.ALLIUM, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY};
                for (int k = 0; k < 3; k++) {
                    if (!w.low(k, 0, Blocks.MOSS_BLOCK.defaultBlockState())) continue;
                    w.up(k, 1, 0, grows[(k + (nth & 1) * 3) % 6].defaultBlockState());
                    w.up(k, 3, 0, k == 1 ? r.herbs() : berries());
                    if (large) w.low(k, 1, panel(Blocks.SPRUCE_TRAPDOOR, to));
                }
            }
            default -> {
                column(w, 0, Blocks.SMITHING_TABLE.defaultBlockState(), facing(ModBlocks.ARCANE_LENS.get(), to), ledge(to), Blocks.AMETHYST_CLUSTER.defaultBlockState());
                column(w, 1, lit(Blocks.BLAST_FURNACE, to), step(Blocks.STONE_BRICK_STAIRS, to.getOpposite()), Blocks.STONE_BRICKS.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState());
                column(w, 2, water(3), null, ledge(to), Blocks.LIGHTNING_ROD.defaultBlockState());
            }
        }
        return true;
    }

    private void column(Line w, int k, BlockState... of) {
        if (!w.low(k, 0, of[0])) return;
        for (int y = 1; y < of.length; y++) w.up(k, y, 0, of[y]);
    }

    /** Berries that give light, on a vine that grows no longer. */
    private static BlockState berries() { return Blocks.CAVE_VINES.defaultBlockState().setValue(CaveVines.BERRIES, true).setValue(GrowingPlantHeadBlock.AGE, 25); }

    /** The baker's oven: wood under it, the fire in its mouth at the height of the hands, and a hood up to the ceiling. */
    private void oven(Line w, boolean large) {
        Direction to = w.into(), al = w.along();
        BlockState b = Blocks.BRICKS.defaultBlockState(), fire = large ? Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, to) : lit(Blocks.SMOKER, to);
        for (int k = 0; k < 3; k++) column(w, k, k == 1 && !large ? lying(Blocks.SPRUCE_LOG, to) : b, k == 1 ? fire : b, b, b);
        if (!large) return;
        for (int k = 0; k < 3; k++) {
            if (!w.low(k, 1, k == 1 ? lying(Blocks.SPRUCE_LOG, to) : b)) continue;
            w.up(k, 1, 1, k == 1 ? null : b);
            w.up(k, 2, 1, k == 1 ? step(Blocks.BRICK_STAIRS, to.getOpposite()) : step(Blocks.BRICK_STAIRS, k == 0 ? al : al.getOpposite()));
        }
    }

    /** What stands beside the works: what is used up at them, two wide. */
    private void stores(Line w) {
        Direction to = w.into();
        for (int k = 0; k < 2; k++) {
            if (w.glass(k)) { if (w.low(k, 0, barrel(to))) w.up(k, 1, 0, r.pot()); continue; }
            switch (r.shop) {
                case TownTrades.STATIONER -> { if (k == 0) column(w, k, Blocks.CARTOGRAPHY_TABLE.defaultBlockState(), null, ledge(to), ware(2, to)); else column(w, k, r.books(to, 0.5), candles(2), ledge(to), ware(1, to)); }
                case TownTrades.INKS -> column(w, k, water(3), null, ledge(to), r.vial());
                case TownTrades.HATTER -> column(w, k, cloth(k, to));
                case TownTrades.BAKER -> { if (k == 0) column(w, k, flour(), null, ledge(to), jug(to)); else column(w, k, corn(), null, null, sheaf()); }
                case TownTrades.HERBS -> { if (k == 0) column(w, k, Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 6), null, null, r.herbs()); else column(w, k, barrel(to), Blocks.BREWING_STAND.defaultBlockState(), null, r.herbs()); }
                default -> { if (k == 0) column(w, k, Blocks.ANVIL.defaultBlockState().setValue(AnvilBlock.FACING, w.along())); else column(w, k, facing(Blocks.GRINDSTONE, to).setValue(GrindstoneBlock.FACE, AttachFace.FLOOR), null, ledge(to), ware(3, to)); }
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the shop

    private void shop() {
        Block here = switch (r.shop) { case TownTrades.BAKER, TownTrades.HERBS -> Blocks.MUD_BRICKS; case TownTrades.INKS, TownTrades.CONTRAPTIONS -> Blocks.POLISHED_ANDESITE; default -> Blocks.SPRUCE_PLANKS; };
        Block there = switch (r.shop) { case TownTrades.BAKER -> Blocks.BRICKS; case TownTrades.HERBS -> Blocks.PACKED_MUD; case TownTrades.INKS, TownTrades.CONTRAPTIONS -> Blocks.STONE_BRICKS; default -> Blocks.DARK_OAK_PLANKS; };
        floor(0, 0, across, deep - 1, here);
        // the corner behind the stair is for barrels
        for (int j = deep - 1; j > r.first + STOREY - 1 && deep < 8; j--) low(across, j, barrel(way(-1, 0)));
        if (deep >= 9) deep(there);
        else if (across >= 8) wide(there);
        else if (deep >= 8) half(there);
        else if (across >= 6 && door > 0 && nth % 2 == 0) island(there);
        else if (door > 1 && nth % 2 == 1) along(there);
        else across(across, there);
        window();
        corner();
        if (r.shop == TownTrades.HATTER) tailor();
    }

    /** Where a hatter's works found no place, one cask of the shelves makes room for the table. */
    private void tailor() {
        int[] best = null;
        for (int a = across; a >= 0; a--) for (int j = 0; j < deep; j++) {
            if (!r.room(i(a), j)) continue;
            BlockState s = r.get(i(a), 0, j);
            if (s.is(ModBlocks.TAILOR_TABLE.get())) return;
            if (!s.is(Blocks.BARREL) || s.getValue(BarrelBlock.FACING).getAxis().isVertical()) continue;
            for (int[] d : KalhnRooms.STEPS) if (r.way(d[0], d[1]) == s.getValue(BarrelBlock.FACING) && r.room(i(a) + d[0], j + d[1]) && r.clear(i(a) + d[0], j + d[1]) && (best == null || j > best[1])) best = new int[]{a, j};
        }
        if (best == null) return;
        r.put(i(best[0]), 0, best[1], facing(ModBlocks.TAILOR_TABLE.get(), r.get(i(best[0]), 0, best[1]).getValue(BarrelBlock.FACING)));
        r.put(i(best[0]), 1, best[1], Blocks.AIR);
    }

    private boolean baker() { return r.shop == TownTrades.BAKER; }

    /** The counter across the room before a wall of shelves; one goes behind it at its end, beside the stair. */
    private boolean across(int wide, Block there) {
        floor(0, deep - 2, wide - 1, deep - 1, there);
        int from = 0;
        if ((r.shop == TownTrades.BAKER || nth % 3 == 0) && works(back(0), false)) from = 3;
        racks(back(from), wide - from);
        counter(new Line(0, deep - 3, 1, 0, 0, -1), wide - 1, true);
        guests(deep - 4);
        rug(Math.max(1, door - 1), 1, Math.max(1, door - 1) + 2, deep - 4);
        return from > 0;
    }

    /** The counter along the room, the shelves on the side wall behind it; the trade itself is at the back. */
    private void along(Block there) {
        floor(0, 0, 1, deep - 1, there);
        racks(side(0), deep);
        counter(new Line(2, 2, 0, 1, 1, 0), deep - 3, true);
        if (!works(back(across - 3), false)) racks(back(2), across - 2);
        rug(3, 1, across - 1, deep - 2);
    }

    /** Two counters back to back in the middle, to go round and look; the trader has the walls. */
    private void island(Block there) {
        int a = 2, j = 2;
        counter(new Line(a, j, 1, 0, 0, -1), 3, true);
        counter(new Line(a, j + 1, 1, 0, 0, 1), 3, false);
        floor(0, deep - 1, across - 1, deep - 1, there);
        boolean at = works(back(across - 4), false);
        racks(back(0), across);
        if (!at) stores(side(2));
        racks(side(2), deep - 3);
        // a seat by the door
        int seat = door > 2 ? 1 : across - 2;
        if (low(seat, 0, chair(way(0, -1)))) hang(front(0), seat, colour());
        rug(1, 1, across - 1, deep - 2);
    }

    /** Behind the counter a rack parts off the workroom. */
    private void deep(Block there) {
        int c = deep >= 11 ? 4 : 3, p = c + 2;
        floor(0, c + 1, across, deep - 1, there);
        counter(new Line(0, c, 1, 0, 0, -1), across - 1, true);
        racks(new Line(0, p, 1, 0, 0, -1), across - 2);
        if (low(across - 2, p, post())) for (int y = 1; y < 4; y++) up(across - 2, y, p, post());
        guests(c - 1);
        show(across - 2, 1);
        rug(Math.max(1, door - 1), 1, Math.max(1, door - 1) + 2, c - 1);
        bench(p + 1, deep - 1);
    }

    /** No room for a wall between them: the counter in front and the works at the back, in plain sight. */
    private void half(Block there) {
        floor(0, 4, across, deep - 1, there);
        counter(new Line(0, 3, 1, 0, 0, -1), across - 1, true);
        guests(2);
        rug(Math.max(1, door - 1), 1, Math.max(1, door - 1) + 2, 2);
        bench(4, deep - 1);
    }

    /** The shop on the side of the door, and beside it, toward the stair, the workroom behind a rack with a post at its end. */
    private void wide(Block there) {
        int p = across >= 10 ? 6 : 5;
        boolean baked = across(p, there) && baker();
        // boards of another wood would lie there like a dark patch: only stone changes
        if (there != Blocks.DARK_OAK_PLANKS) floor(p, 2, across - 1, deep - 1, there);
        if (across >= 10) for (int j = deep - 1; j > 1; j--) {
            BlockState s = j == 2 ? post() : rack(j, way(1, 0))[0];
            if (!low(p, j, s)) continue;
            for (int y = 1; y < 4; y++) up(p, y, j, j == 2 ? post() : y == 1 ? rack(j, way(1, 0))[1] : null);
        }
        int a = across >= 10 ? p + 1 : p;
        // one oven is enough for a baker, and that is behind the counter: here is the flour, and the table to knead at
        if (baked) { stores(back(a)); table(a + 1, 3, a + 1, 3); low(a + 1, 2, stool()); lantern(a + 1, 3); }
        else works(back(a), true);
        stores(front(across - 3));
        if (across >= 10) { table(a + 1, 2, a + 1, 2); low(a + 2, 2, stool()); lantern(a + 1, 2); }
        else if (!baked) { show(across - 2, 3); low(across - 3, 3, stool()); }
    }

    /** A workroom between these rows: the works at the back wall, a table before them, and what is used up at the side. */
    private void bench(int j0, int j1) {
        int a = across - 3;
        if (!works(back(a), j1 - j0 > 2)) works(back(a - 1), false);
        stores(side(j1 - 1));
        if (a > 2) stores(back(0));
        if (j1 - j0 > 2) { table(1, j0 + 1, 1, j0 + 1); low(2, j0 + 1, stool()); lantern(1, j0 + 1); rug(1, j0 + 1, across - 1, j1 - 1); }
    }

    /** Where the customers wait: a seat at the side wall under a cloth in the colour of the trade, and something to look at beside it. */
    private void guests(int to) {
        Line w = side(0);
        for (int j = 0; j <= to; j++) {
            if (j == 1 && !w.glass(j)) {
                if (w.low(j, 0, chair(w.into().getOpposite()))) hang(w, j, colour());
                continue;
            }
            if (!w.low(j, 0, baker() ? bread(j, w.into()) : desk(w.into()))) continue;
            // the hatter has a glass beside the seat, to try on at
            if (!baker()) w.up(j, 1, 0, j == 0 ? r.plant() : w.glass(j) ? small(j, w.into()) : j == 2 && r.shop == TownTrades.HATTER ? glass(w.into()) : ware(j, w.into()));
            w.up(j, 2, 0, ledge(w.into()));
            w.up(j, 3, 0, ware(j + 1, w.into()));
        }
    }

    private Block colour() {
        return switch (r.shop) {
            case TownTrades.STATIONER -> Blocks.BLUE_WALL_BANNER;
            case TownTrades.INKS -> Blocks.PURPLE_WALL_BANNER;
            case TownTrades.HATTER -> Blocks.RED_WALL_BANNER;
            case TownTrades.BAKER -> Blocks.YELLOW_WALL_BANNER;
            case TownTrades.HERBS -> Blocks.GREEN_WALL_BANNER;
            default -> Blocks.CYAN_WALL_BANNER;
        };
    }

    /** A ware that takes no light from a window. */
    private BlockState small(int n, Direction to) {
        BlockState s = ware(n, to);
        return s.isSolid() ? r.shop == TownTrades.HATTER ? candles(3) : r.plant() : s;
    }

    /** One sees oneself in it. */
    private static BlockState glass(Direction to) { return facing(ModBlocks.ARCANE_LENS.get(), to); }

    /** By the wall with the door, where it is still bare: a seat under a cloth, and beside it what one may look at meanwhile. */
    private void corner() {
        Line w = front(0);
        for (int a = 0, k = 0; a < across - 1; a++) {
            if (Math.abs(a - door) < 2 || w.glass(a) || !fits(a, 0)) { k = 0; continue; }
            BlockState[] s = rack(nth + 2 * k, w.into());
            if (k++ % 3 == 1) { if (w.low(a, 0, chair(w.into().getOpposite()))) over(w, a); }
            else if (r.shop == TownTrades.HATTER && k == 1) column(w, a, barrel(w.into()), glass(w.into()), ledge(w.into()), hat(a));
            else column(w, a, s);
        }
    }

    /** On the wall over a chair: a cloth, or right beside a window, where it would look like half a curtain, a shelf. */
    private void over(Line w, int k) {
        if (!w.glass(k - 1) && !w.glass(k + 1)) { hang(w, k, colour()); return; }
        w.up(k, 2, 0, ledge(w.into()));
        w.up(k, 3, 0, ware(k, w.into()));
    }

    /** What stands in the windows to the street. */
    private void window() {
        Line w = front(0);
        for (int a = 0; a < across; a++) if (w.glass(a) && a != door && w.low(a, 0, baker() ? bread(a, w.into()) : desk(w.into())) && !baker()) w.up(a, 1, 0, small(a, w.into()));
    }

    // ------------------------------------------------------------------------------------------------ the workroom upstairs

    private void workroom() {
        switch (above % 3) {
            case 0 -> great();
            case 1 -> longBench();
            default -> bays();
        }
        // where the stair has come up, its wall is one like any other
        racks(new Line(across, r.first + STOREY + 1, 0, 1, -1, 0), deep - r.first - STOREY - 1);
    }

    /** A rug where the floor is still free. */
    private void open() {
        int[] best = null;
        double most = 2;
        for (int a = 0; a < across - 1; a++) for (int j = 0; j < deep; j++) for (int w = 1; w < 5; w++) for (int d = 2; d < 6; d++) {
            boolean ok = a + w <= across - 1;
            for (int n = 0; n < w * d && ok; n++) ok = r.room(i(a + n % w), j + n / w) && r.clear(i(a + n % w), j + n / w);
            double v = w * d - 0.6 * Math.hypot(a + (w - across) / 2.0, j + (d - deep) / 2.0);
            if (ok && v > most) { most = v; best = new int[]{a, j, a + w - 1, j + d - 1}; }
        }
        if (best == null) return;
        int w = best[2] - best[0], d = best[3] - best[1];
        // where it is wide a table to work at with a stool and a lamp; a rug alone only if it is a small one
        if (w > 1 && d > 1) {
            int a = best[0] + w / 2, j = best[1] + d / 2;
            boolean along = w > d;
            table(a, j, along ? a + 1 : a, along ? j : j + 1);
            if (r.get(i(a), 0, j).is(ModBlocks.HOUSE_TABLE.get())) { low(a - (along ? 0 : 1), j + (along ? 1 : 0), stool()); lantern(a, j); return; }
        }
        rug(best[0], best[1], Math.min(best[2], best[0] + 2), Math.min(best[3], best[1] + 2));
    }

    /** Something to look at in the middle of a large floor: a small table with the best of the wares, a lamp over it. */
    private void show(int a, int j) {
        if (across < 6 || a == door || !fits(a, j)) return;
        table(a, j, a, j);
        r.put(i(a), 1, j, baker() ? candles(3) : ware(nth, way(0, -1)));
        lantern(a, j);
    }

    /** Finds the works a place: at the back, at the side or in front; where there are too many windows for them, only what is used up at them. */
    private void workplace() {
        for (int k = 0; k <= across - 3; k++) if (works(back(k), true)) { if (k > 1) stores(back(k - 2)); else stores(back(k + 3)); return; }
        for (int k = deep - 3; k >= 0; k--) if (works(side(k), false)) return;
        for (int k = 0; k <= across - 3; k++) if (works(front(k), false)) return;
        stores(back(0));
        stores(back(2));
    }

    /** Where one rests by the window, and what is packed to be carried down. */
    private void rest(Line w, int len) {
        for (int k = 0; k < len; k++) {
            if (w.glass(k)) { if (w.low(k, 0, desk(w.into()))) w.up(k, 1, 0, r.plant()); continue; }
            switch (Math.floorMod(k + nth, 3)) {
                case 0 -> { if (w.low(k, 0, chair(w.into().getOpposite()))) over(w, k); }
                case 1 -> column(w, k, barrel(w.into()), candles(3), ledge(w.into()), ware(k, w.into()));
                default -> column(w, k, barrel(w.into()), barrel(w.into()), ware(k + 1, w.into()));
            }
        }
    }

    /** One large table in the middle under the lamps. */
    private void great() {
        int j0 = 2, j1 = Math.max(3, deep - 4), a1 = across >= 7 ? 3 : 2;
        table(2, j0, a1, j1);
        for (int j = j0; j <= j1; j++) if (j != j0 + 1) low(1, j, stool());
        lantern(2, j0);
        if (j1 - j0 > 2) lantern(2, j1);
        workplace();
        stores(side(0));
        racks(side(0), deep);
        rest(front(1), across - 2);
    }

    /** A bench as long as the side wall, with shelves over it. */
    private void longBench() {
        table(0, 1, 0, deep - 2);
        for (int j = 1; j < deep - 1; j++) { up(0, 2, j, ledge(way(1, 0))); up(0, 3, j, ware(j, way(1, 0))); if (j % 2 == 0) low(1, j, stool()); }
        workplace();
        rest(front(0), across - 1);
        if (across > 6) { table(4, 2, 4, 3); lantern(4, 2); low(3, 3, stool()); }
    }

    /** A rack parts the room into a store and a place to work. */
    private void bays() {
        int m = deep / 2;
        racks(new Line(0, m, 1, 0, 0, -1), across - 3);
        if (low(across - 3, m, post())) for (int y = 1; y < 4; y++) up(across - 3, y, m, post());
        workplace();
        table(1, 1, 2, 1);
        low(1, 2, stool());
        lantern(1, 1);
        stores(side(m + 1));
        racks(side(0), deep);
        rest(front(0), across - 1);
    }
}
