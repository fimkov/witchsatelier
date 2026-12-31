package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.block.SlateBoardBlock;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Kind;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Spot;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Wall;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.ToDoubleFunction;

import static com.fimkov.witchsatelier.world.kalhn.KalhnRooms.*;

/**
 * The upper floors of ordinary people: the bedroom, over it a room to play in or a winter garden, and the attic. Each has a few plans,
 * and a house keeps to one wood and one cloth on all its floors. A plan is a row of groups, what matters most first; those there is no
 * room for are left out.
 */
final class KalhnUpstairs {
    /** What the furniture of a house is made of. */
    private record Wood(Block planks, Block log, Block stairs, Block slab, Block trap, Block fence) {}

    /** The colour of its beds, its hangings and its rugs, and the edge of these. */
    private record Cloth(Block bed, Block hanging, Block rug, Block edge) {}

    /** The stone of its stove. */
    private record Stone(Block whole, Block stairs, Block wall) {}

    private static final Wood[] WOODS = {
            new Wood(Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_TRAPDOOR, Blocks.SPRUCE_FENCE),
            new Wood(Blocks.DARK_OAK_PLANKS, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_TRAPDOOR, Blocks.DARK_OAK_FENCE),
            new Wood(Blocks.OAK_PLANKS, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.OAK_TRAPDOOR, Blocks.OAK_FENCE)};
    private static final Cloth[] CLOTHS = {
            new Cloth(Blocks.RED_BED, Blocks.RED_WALL_BANNER, Blocks.RED_CARPET, Blocks.BROWN_CARPET),
            new Cloth(Blocks.BLUE_BED, Blocks.BLUE_WALL_BANNER, Blocks.BLUE_CARPET, Blocks.LIGHT_GRAY_CARPET),
            new Cloth(Blocks.GREEN_BED, Blocks.GREEN_WALL_BANNER, Blocks.GREEN_CARPET, Blocks.BROWN_CARPET),
            new Cloth(Blocks.YELLOW_BED, Blocks.YELLOW_WALL_BANNER, Blocks.YELLOW_CARPET, Blocks.BROWN_CARPET),
            new Cloth(Blocks.PURPLE_BED, Blocks.PURPLE_WALL_BANNER, Blocks.PURPLE_CARPET, Blocks.LIGHT_GRAY_CARPET),
            new Cloth(Blocks.CYAN_BED, Blocks.CYAN_WALL_BANNER, Blocks.CYAN_CARPET, Blocks.GRAY_CARPET),
            new Cloth(Blocks.WHITE_BED, Blocks.WHITE_WALL_BANNER, Blocks.LIGHT_GRAY_CARPET, Blocks.BROWN_CARPET)};
    private static final Stone[] STONES = {
            new Stone(Blocks.BRICKS, Blocks.BRICK_STAIRS, Blocks.BRICK_WALL), new Stone(Blocks.MUD_BRICKS, Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_WALL),
            new Stone(Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_WALL)};

    private final KalhnRooms r;
    private final Wood wood;
    private final Cloth cloth;
    /** Which house of the town it is: neighbours have other plans. */
    private final int house;
    private final int area;

    private KalhnUpstairs(KalhnRooms r) {
        this.r = r;
        house = r.town.houses().indexOf(r.h);
        area = r.wide * r.deep;
        wood = WOODS[(int) (WOODS.length * KalhnTown.hash(r.h.x0, r.h.z0, 211))];
        cloth = CLOTHS[(int) (CLOTHS.length * KalhnTown.hash(r.h.x0, r.h.z0, 212))];
    }

    static void furnish(KalhnRooms r) {
        KalhnUpstairs u = new KalhnUpstairs(r);
        u.sweep();
        r.beams();
        u.corbels();
        if (r.storey() == 1) u.bedroom(); else if (r.storey() > 2 || r.kind == Kind.TRADER) u.attic(); else if (r.kind == Kind.FAMILY) u.play(); else u.garden();
        u.light();
    }

    /** Posts of an earlier try, which look like the rail of the stair to one who clears the room. */
    private void sweep() {
        for (int[] c : r.cells()) for (int y = 0; y < HEAD; y++) {
            boolean rail = y == 0 && (c[0] == r.side() && c[1] > r.first && c[1] < r.first + HEAD || c[0] == r.stair);
            if (!rail && r.get(c[0], y, c[1]).getBlock() instanceof FenceBlock) r.put(c[0], y, c[1], AIR);
        }
    }

    // ------------------------------------------------------------------------------------------------ the plans

    /** As many of the groups, in this order, as there is room for: about one to every so many places of the floor. */
    private void groups(int most, BooleanSupplier... of) { for (BooleanSupplier g : of) if (most > 0 && g.getAsBoolean()) most--; }

    private void bedroom() {
        int plan = house % 3, most = area < 45 ? 3 : area < 60 ? 4 : area < 75 ? 5 : 6;
        if (area >= 60) partition(plan == 1);
        beds(switch (r.kind) { case FAMILY -> plan == 0 ? 0 : plan == 1 ? 1 : 2; case ELDER -> plan == 0 ? 2 : plan == 1 ? 0 : 1; default -> plan == 0 ? 3 : plan == 1 ? 1 : 0; });
        switch (r.kind) {
            case FAMILY -> {
                if (plan == 0) groups(most, () -> stove(false), this::toys, this::wardrobe, this::windowSeat, this::washstand, this::sewing, this::cloaks);
                else if (plan == 1) groups(most, this::windowSeat, this::wardrobe, this::toys, this::washstand, () -> stove(true), this::cloaks, this::books);
                else groups(most, this::sewing, this::toys, this::cloaks, this::windowSeat, this::washstand, this::wardrobe, this::tea);
            }
            case ELDER -> {
                if (plan == 0) groups(most, () -> stove(true), this::wardrobe, this::flowers, this::books, this::washstand, this::sewing);
                else if (plan == 1) groups(most, this::tea, this::books, this::washstand, this::cloaks, () -> stove(true), this::windowSeat);
                else groups(most, this::sewing, this::windowSeat, this::wardrobe, this::flowers, () -> stove(true), this::books);
            }
            case SCHOLAR -> {
                if (plan == 0) groups(most, this::desk, this::books, this::cloaks, () -> stove(true), this::washstand, this::wardrobe);
                else if (plan == 1) groups(most, this::books, this::windowSeat, this::washstand, this::desk, this::wardrobe, this::cloaks);
                else groups(most, () -> stove(true), this::desk, this::wardrobe, this::books, this::windowSeat, this::washstand);
            }
            default -> {
                if (plan == 0) groups(most, this::wares, this::desk, this::cloaks, this::washstand, () -> stove(true), this::windowSeat);
                else if (plan == 1) groups(most, this::wares, this::windowSeat, this::wardrobe, this::desk, this::washstand, this::books);
                else groups(most, () -> stove(true), this::wares, this::wardrobe, this::tea, this::cloaks, this::desk);
            }
        }
        if (area >= 70) r.table(2, 1, true, n -> n == 0 ? candles(3) : r.kind == Kind.SCHOLAR ? inkwell() : r.plant());
        fill(area / 18);
        rug(cloth.rug, cloth.edge);
        adorn(area / 9);
    }

    /** Where the children play: a stage for puppets, a little atelier of their own, a house in the house, or a ship on a blue sea. */
    private void play() {
        int most = area < 45 ? 2 : area < 60 ? 3 : 4;
        switch (house % 4) {
            case 0 -> { stage(); groups(most, this::toys, this::windowSeat, this::cloaks, this::books, this::sewing); }
            case 1 -> { lesson(); groups(most, this::toys, this::books, this::windowSeat, this::cloaks); }
            case 2 -> { den(); groups(most, this::toys, this::sewing, this::windowSeat, this::books); }
            default -> { ship(); groups(most, this::toys, this::books, this::windowSeat, this::sewing); }
        }
        fill(area / 18);
        int[] at = rug(cloth.rug, cloth.edge);
        // a game is left lying at its edge
        if (at != null && area >= 45) for (int k = 0, j = at[3] + 1 < r.deep ? at[3] + 1 : at[1] - 1; k < 2; k++) {
            int[] c = {(at[0] + at[2]) / 2 + k, j};
            if (r.fits(c)) r.put(c[0], 0, c[1], k == 0 ? facing(ModBlocks.TOY_BOX.get(), r.way(0, j > at[3] ? -1 : 1)) : stool());
        }
        adorn(area / 9);
    }

    private void garden() {
        int most = area < 45 ? 3 : area < 60 ? 4 : 6;
        switch (house % 4) {
            case 0 -> { tree(); groups(most, this::tea, this::potting, this::flowers, this::rain, this::tree); }
            case 1 -> { plot(); groups(most, this::potting, this::rain, this::tree, this::flowers, this::tea); }
            case 2 -> { tree(); groups(most, this::plot, this::potting, this::tea, this::flowers, this::rain); }
            default -> { racks(); groups(most, this::flowers, this::potting, this::tea, this::tree, this::rain); }
        }
        if (area >= 60) r.table(2, 1, true, n -> n == 0 ? candles(3) : r.plant());
        fill(area / 14);
        rug(Blocks.MOSS_CARPET, Blocks.MOSS_CARPET);
        adorn(area / 14);
        vines(area / 9);
    }

    /** Whatever there is no other place for; under a trader's roof it is of the trade. */
    private void attic() {
        int plan = r.kind != Kind.TRADER ? house % 3 : r.shop == 4 ? 0 : r.shop == 6 ? 3 : 1;
        switch (plan) {
            case 0 -> groups(3, this::hayloft, this::pile, this::racks, this::wares);
            case 1 -> { groups(3, this::sewing, this::pile, this::books, this::wares); line(); }
            case 2 -> groups(3, this::hideaway, this::pile, this::cloaks, this::wares);
            default -> groups(4, this::workbench, this::pile, this::wares, this::hayloft);
        }
        fill(3);
        if (plan != 0) rug(Blocks.BROWN_CARPET, Blocks.GRAY_CARPET);
        if (plan < 2) r.dry(0.2);
        adorn(area / 12);
    }

    // ------------------------------------------------------------------------------------------------ pieces

    private static Block pick(double p, Block... of) { return of[Math.min(of.length - 1, (int) (p * of.length))]; }

    /** A trapdoor that is open lies flat at the wall it looks away from. */
    private BlockState panel(Direction from) { return facing(wood.trap, from).setValue(TrapDoorBlock.OPEN, true); }

    /** A closed one is a thin board at the wall, its top as high as the top of the block. */
    private BlockState ledge(Direction from) { return facing(wood.trap, from).setValue(TrapDoorBlock.HALF, Half.TOP); }

    private BlockState seat(Direction back) { return facing(wood.stairs, back); }

    /** A stair upside down whose back is at {@code back}. */
    private static BlockState under(Block stairs, Direction back) { return facing(stairs, back).setValue(StairBlock.HALF, Half.TOP); }

    private static BlockState slab(Block of, SlabType type) { return of.defaultBlockState().setValue(SlabBlock.TYPE, type); }

    private static BlockState hanging(Block banner, Direction from) { return banner.defaultBlockState().setValue(WallBannerBlock.FACING, from); }

    private static BlockState leaves(Block of) { return of.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true); }

    /** A case with a few books in it, and places where some were taken out. */
    private BlockState cases(Direction to) {
        BlockState s = facing(Blocks.CHISELED_BOOKSHELF, to);
        for (var p : ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES) s = s.setValue(p, r.chance(0.7));
        return s;
    }

    private static BlockState jar(Direction to) { return facing(Blocks.DECORATED_POT, to); }

    /** Something small for a shelf, of those who live here. */
    private BlockState keepsake() {
        return switch (r.kind) {
            case FAMILY -> r.one(r.plant(), candles(2), Blocks.FLOWER_POT.defaultBlockState(), r.plant());
            case ELDER -> r.one(r.plant(), r.vial(), candles(3), r.plant());
            case SCHOLAR -> r.one(r.vial(), candles(3), inkwell(), Blocks.AMETHYST_CLUSTER.defaultBlockState());
            default -> r.chance(0.35) ? candles(2) : ware();
        };
    }

    /** Something of what a trader sells. */
    private BlockState ware() {
        return switch (r.shop) {
            case 1 -> inkwell();
            case 2 -> r.vial();
            case 3 -> r.hat();
            case 4 -> Blocks.CAKE.defaultBlockState();
            case 5 -> r.one(Blocks.POTTED_FERN, Blocks.POTTED_ALLIUM, Blocks.POTTED_AZALEA, Blocks.POTTED_RED_MUSHROOM).defaultBlockState();
            case 6 -> Blocks.LIGHTNING_ROD.defaultBlockState();
            default -> r.plant();
        };
    }

    /** Over the foot and the head of the stair a hat needs all the room there is. */
    private boolean way(int i, int j) { return i == r.stair && j <= r.first + STOREY || i == r.side() && (j == r.first || j >= r.first + HEAD - 1 && j <= r.first + STOREY); }

    /** Puts it there if nothing is in the way. */
    private void add(Spot s, int a, int y, int b, BlockState what) { add(s.i(a, b), y, s.j(a, b), what); }

    private void add(int i, int y, int j, BlockState what) { if (r.room(i, j) && (r.free(i, y, j) || y == HEAD - 1 && r.get(i, y, j).is(Blocks.DARK_OAK_SLAB)) && (y > 2 || !way(i, j))) r.put(i, y, j, what); }

    /** A ledge over what stands at a wall, and something on it. */
    private void shelf(Spot s, int a, BlockState on) {
        if (s.glass(a) || !s.free(a, 1, 0) || !s.free(a, 2, 0)) return;
        s.put(a, 1, 0, ledge(s.into()));
        s.put(a, 2, 0, on);
    }

    /** A cloth on the wall from up there down to the height of a table. */
    private void cloth(Spot s, int a, Block banner) { if (!pane(s.i(a, -1), 2, s.j(a, -1)) && !pane(s.i(a, -1), 1, s.j(a, -1)) && s.free(a, 1, 0)) add(s, a, 2, 0, hanging(banner, s.into())); }

    private boolean pane(int i, int y, int j) { return r.get(i, y, j).getBlock() instanceof IronBarsBlock; }

    /** One table of these places, each {a, b}. */
    private void tables(Spot s, Block of, int[]... at) {
        for (int[] c : at) {
            BlockState t = of.defaultBlockState();
            for (int[] o : at) {
                int da = o[0] - c[0], db = o[1] - c[1];
                if (Math.abs(da) + Math.abs(db) == 1) t = t.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(da != 0 ? s.right(da) : db > 0 ? s.into() : s.into().getOpposite()), true);
            }
            s.put(c[0], 0, c[1], t);
        }
    }

    /** A seat there, unless it would be in the way. */
    private void sit(Spot s, int a, int b, BlockState seat) { int[] c = {s.i(a, b), s.j(a, b)}; if (r.fits(c)) r.put(c[0], 0, c[1], seat); }

    /** Where it is best: near a corner, so that the middle stays free, and not the same corner in every house. */
    private ToDoubleFunction<Spot> aside() { double p = r.r.nextDouble(); return q -> -q.off() + 2 * KalhnTown.hash(q.i, q.j, (int) (p * 1000)); }

    private ToDoubleFunction<Spot> middle() { return q -> q.off() + (q.across() ? 0 : 1); }

    private Spot find(int wide, int deep, int before, Wall behind, ToDoubleFunction<Spot> worse) {
        Spot s = r.spot(wide, deep, before, behind, worse);
        if (s != null) s.ahead(1);
        return s;
    }

    /** For a group that has a smaller shape too: three wide if there is room, or else two. */
    private Spot blank(ToDoubleFunction<Spot> worse) {
        Spot s = find(3, 1, 1, Wall.BLANK, worse);
        return s != null ? s : find(2, 1, 1, Wall.BLANK, worse);
    }

    // ------------------------------------------------------------------------------------------------ the room itself

    /** A timber runs round under the ceiling, and where a beam meets the wall it rests on a corbel. */
    private void corbels() {
        for (int[] c : r.cells()) if (r.wall(c[0], c[1]) != null && (c[0] != r.stair || r.top() || c[1] > r.first + STOREY) && !r.free(c[0], HEAD, c[1])) add(c[0], HEAD - 1, c[1], slab(Blocks.DARK_OAK_SLAB, SlabType.TOP));
        for (int j = 1; j < r.deep; j += 3) for (int i : new int[]{0, r.wide - 1})
            if (i != r.stair && r.get(i, HEAD - 1, j).is(Blocks.DARK_OAK_SLAB)) r.put(i, HEAD - 1, j, under(Blocks.DARK_OAK_STAIRS, r.way(i == 0 ? -1 : 1, 0)));
    }

    /** Half a wall with a post at its end, which makes two rooms of a large one: of books, or a lattice with a cloth over it. */
    private void partition(boolean lattice) {
        List<int[]> beds = heads();
        Spot s = r.spot(1, 3, 0, Wall.BLANK, q -> {
            double left = 9, right = 9;
            for (int[] b : beds) {
                int along = (b[0] - q.i(0, 0)) * (q.i(1, 0) - q.i(0, 0)) + (b[1] - q.j(0, 0)) * (q.j(1, 0) - q.j(0, 0));
                double d = Math.hypot(b[0] - q.i(0, 0), b[1] - q.j(0, 0));
                if (along < 0) left = Math.min(left, d); else if (along > 0) right = Math.min(right, d);
            }
            // a wall right beside a bed leaves no place for its stand
            return Math.min(left, right) < 2 ? 40 : Math.abs(Math.min(left, right) - 2) * 2 + q.off();
        });
        if (s == null) return;
        for (int y = 0; y < HEAD - 1; y++) s.put(0, y, 2, wood.log);
        for (int b = 0; b < 2; b++) {
            s.put(0, 0, b, lattice ? wood.planks.defaultBlockState() : Blocks.BOOKSHELF.defaultBlockState());
            s.put(0, 1, b, lattice ? wood.fence.defaultBlockState() : b == 0 ? Blocks.BOOKSHELF.defaultBlockState() : r.plant());
            if (lattice) s.put(0, 2, b, slab(wood.slab, SlabType.TOP)); else if (b == 0) s.put(0, 2, b, candles(3));
        }
        for (int b = 0; b < 3; b++) add(s, 0, HEAD - 1, b, slab(Blocks.DARK_OAK_SLAB, SlabType.TOP));
    }

    private List<int[]> heads() {
        List<int[]> out = new ArrayList<>();
        for (int[] c : r.cells()) if (r.get(c[0], 0, c[1]).getBlock() instanceof BedBlock && r.get(c[0], 0, c[1]).getValue(BedBlock.PART) == BedPart.HEAD) out.add(c);
        return out;
    }

    /**
     * The beds, all of one cloth: 0 with a roof over them and a curtain at the foot, where they stand in a corner; 1 with a canopy over
     * the pillow; 2 with a hanging behind it; 3 with a shelf there. Beside each a stand with a light, and before it a chest.
     */
    private void beds(int how) {
        for (int[] c : heads()) {
            BlockState s = r.get(c[0], 0, c[1]);
            Direction wall = s.getValue(BedBlock.FACING), out = wall.getOpposite();
            int[] o = {0, 0}, side = null;
            for (int[] d : STEPS) if (r.way(d[0], d[1]) == out) o = d;
            int fi = c[0] + o[0], fj = c[1] + o[1];
            r.bed(cloth.bed, c[0], c[1], o);
            for (int[] d : STEPS) if (d[0] * o[0] + d[1] * o[1] == 0 && !r.room(c[0] + d[0], c[1] + d[1])) side = d;
            boolean dark = !pane(c[0] - o[0], 1, c[1] - o[1]) && !pane(c[0] - o[0], 2, c[1] - o[1]);
            boolean nook = dark && side != null && !pane(c[0] + side[0], 1, c[1] + side[1]) && !pane(fi + side[0], 1, fj + side[1]);
            if (how == 0 && nook) {
                r.put(c[0], 1, c[1], panel(out));
                r.put(fi, 1, fj, panel(r.way(-side[0], -side[1])));
                add(c[0], 2, c[1], slab(wood.slab, SlabType.TOP));
                add(fi, 2, fj, slab(wood.slab, SlabType.TOP));
                int a = fi + o[0], b = fj + o[1];
                if (r.room(a, b) && r.free(a, 1, b)) add(a, 2, b, hanging(cloth.hanging, out));
            } else if (dark) {
                if (how == 2) add(c[0], 2, c[1], hanging(cloth.hanging, out));
                else if (how == 3) { r.put(c[0], 1, c[1], ledge(out)); add(c[0], 2, c[1], keepsake()); }
                else { r.put(c[0], 1, c[1], panel(out)); add(c[0], 2, c[1], under(wood.stairs, wall)); }
            }
            stand(c, o);
            int[] foot = {fi + o[0], fj + o[1]};
            if (area >= 48 && r.chance(0.35) && r.fits(foot)) r.put(foot[0], 0, foot[1], facing(Blocks.CHEST, out));
        }
    }

    /** One stand is enough for two beds side by side. */
    private void stand(int[] head, int[] out) {
        for (int k = 0; k < 2; k++) for (int[] d : STEPS) {
            int i = head[0] + d[0], j = head[1] + d[1];
            if (d[0] * out[0] + d[1] * out[1] != 0 || !r.room(i, j)) continue;
            if (k == 0) { if (r.get(i, 1, j).getBlock() instanceof CandleBlock) return; continue; }
            if (!r.fits(new int[]{i, j})) continue;
            r.put(i, 0, j, r.chance(0.5) ? barrel(r.way(out[0], out[1])) : ModBlocks.HOUSE_TABLE.get().defaultBlockState());
            r.put(i, 1, j, candles(2 + r.r.nextInt(2)));
            return;
        }
    }

    /** The largest rug there is room for near the middle, whole and with an edge of another colour, a small one in that colour alone; its corners, or null. */
    private int[] rug(Block in, Block edge) {
        int[] best = null;
        double most = 0;
        for (int[] c : r.cells()) for (int w = 2; w < 6; w++) for (int d = 2; d < 5; d++) {
            double v = w * d * (1 - Math.hypot(c[0] + (w - r.wide) / 2.0, c[1] + (d - r.deep) / 2.0) / 6);
            if (v <= most || Math.abs(w - d) > 2) continue;
            boolean ok = true;
            for (int i = c[0]; i < c[0] + w && ok; i++) for (int j = c[1]; j < c[1] + d && ok; j++) ok = r.room(i, j) && (i != r.stair || j > r.first + STOREY) && r.free(i, 0, j);
            if (ok) { most = v; best = new int[]{c[0], c[1], c[0] + w - 1, c[1] + d - 1}; }
        }
        if (best == null) return null;
        boolean wide = Math.min(best[2] - best[0], best[3] - best[1]) > 1;
        for (int i = best[0]; i <= best[2]; i++) for (int j = best[1]; j <= best[3]; j++) r.put(i, 0, j, wide && (i == best[0] || i == best[2] || j == best[1] || j == best[3]) || !wide ? edge : in);
        return best;
    }

    /** Single things for the corners that are still empty, and for wide gaps between the groups. */
    private void fill(int most) {
        for (int corner = 1; corner >= 0; corner--) for (int[] c : r.cells()) {
            int[] o = r.wall(c[0], c[1]);
            boolean in = (c[0] == 0 || c[0] == r.wide - 1) && (c[1] == 0 || c[1] == r.deep - 1);
            if (most <= 0 || o == null || in != (corner == 1) || way(c[0], c[1]) || corner == 0 && !r.chance(0.25) || !r.free(c[0], 1, c[1]) || !r.fits(c)) continue;
            Direction from = r.way(o[0], o[1]);
            boolean glass = r.glass(c[0], c[1]);
            int kind = r.r.nextInt(glass ? 2 : 4);
            r.put(c[0], 0, c[1], kind == 0 ? jar(from) : kind == 1 ? ModBlocks.HOUSE_TABLE.get().defaultBlockState() : kind == 2 ? barrel(from) : Blocks.BOOKSHELF.defaultBlockState());
            if (kind > 0) r.put(c[0], 1, c[1], kind == 1 ? r.plant() : kind == 2 ? keepsake() : cases(from));
            if (kind == 3) add(c[0], 2, c[1], keepsake());
            most--;
        }
    }

    /** The long bare pieces of the walls get a cloth or a high ledge or, over something low, a shelf. */
    private void adorn(int most) {
        List<int[]> done = new ArrayList<>();
        int n = 0;
        // on the last floor nobody climbs by the wall over the stairwell
        if (r.top()) for (int j = r.first + 1; j < r.first + HEAD; j += house % 2 + 1) if (j != r.first + 2 == (house % 2 == 1) && r.free(r.stair, 2, j) && !pane(r.stair + (r.stair == 0 ? -1 : 1), 2, j) && !pane(r.stair + (r.stair == 0 ? -1 : 1), 1, j)) r.put(r.stair, 2, j, hanging(cloth.hanging, r.way(r.stair == 0 ? 1 : -1, 0)));
        for (int[] c : r.cells()) {
            int[] o = r.wall(c[0], c[1]);
            if (done.size() >= most || o == null || way(c[0], c[1])) continue;
            boolean ok = r.free(c[0], 1, c[1]) && r.free(c[0], 2, c[1]);
            for (int[] d : done) ok &= Math.abs(d[0] - c[0]) + Math.abs(d[1] - c[1]) > 2;
            for (int k = -1; k <= 1 && ok; k++) for (int y = 1; y < 3; y++) ok &= !pane(c[0] - o[0] + k * o[1], y, c[1] - o[1] + k * o[0]) && (k == 0 || !r.room(c[0] + k * o[1], c[1] + k * o[0]) || r.free(c[0] + k * o[1], 2, c[1] + k * o[0]));
            if (!ok) continue;
            Direction from = r.way(o[0], o[1]);
            if (r.get(c[0], 0, c[1]).isSolid()) { r.put(c[0], 1, c[1], ledge(from)); r.put(c[0], 2, c[1], keepsake()); }
            else if (n++ % 2 == 1) r.put(c[0], 2, c[1], hanging(cloth.hanging, from));
            else if (r.get(c[0], HEAD - 1, c[1]).is(Blocks.DARK_OAK_SLAB)) { r.put(c[0], 2, c[1], ledge(from)); r.put(c[0], HEAD - 1, c[1], r.chance(0.5) ? candles(3) : r.plant()); }
            done.add(c);
        }
    }

    /** One more lamp under the ceiling wherever it is dark. */
    private void light() {
        List<int[]> on = new ArrayList<>();
        for (int[] c : r.cells()) for (int y = 0; y < HEAD; y++) if (r.get(c[0], y, c[1]).getLightEmission() > 11) on.add(new int[]{c[0], y, c[1]});
        while (on.size() < 9) {
            int[] far = null;
            double most = 5;
            for (int[] c : r.cells()) {
                if (!r.clear(c[0], c[1])) continue;
                double d = 99;
                for (int[] q : on) d = Math.min(d, Math.abs(q[0] - c[0]) + Math.abs(q[1] - 1) + Math.abs(q[2] - c[1]));
                if (d > most && !r.free(c[0], HEAD, c[1]) && c[0] != r.stair && r.free(c[0], 2, c[1])) { most = d; far = c; }
            }
            if (far == null) return;
            r.put(far[0], HEAD - 1, far[1], lamp());
            on.add(new int[]{far[0], HEAD - 1, far[1]});
        }
    }

    // ------------------------------------------------------------------------------------------------ groups for any room

    /** A stove of tiles with a pipe up through the ceiling, wood on one side of it and a warm bench on the other, and a chair before it. */
    private boolean stove(boolean chair) {
        Spot s = blank(middle());
        if (s == null) return false;
        Stone of = STONES[r.r.nextInt(STONES.length)];
        int fire = s.wide > 2 ? 1 : r.r.nextInt(2), bench = s.wide > 2 ? 2 * r.r.nextInt(2) : 1 - fire;
        s.put(fire, 0, 0, lit(Blocks.FURNACE, s.into()));
        s.put(fire, 1, 0, of.whole);
        s.put(fire, 2, 0, of.wall);
        s.put(fire, 3, 0, of.wall);
        s.put(bench, 0, 0, facing(of.stairs, s.into().getOpposite()));
        if (s.wide > 2) {
            s.put(2 - bench, 0, 0, lying(Blocks.SPRUCE_LOG, s.into()));
            s.put(2 - bench, 1, 0, lying(Blocks.STRIPPED_SPRUCE_LOG, s.into()));
        }
        cloth(s, bench, cloth.hanging);
        if (!chair) return true;
        sit(s, fire, 2, seat(s.into()));
        return true;
    }

    /** A bench under a window between two low cases, with a curtain on either hand. */
    private boolean windowSeat() {
        Spot s = null;
        for (int w = area < 45 ? 3 : 4; w > 1 && s == null; w--) {
            int n = w;
            s = r.spot(w, 1, 1, Wall.ANY, q -> (q.glass(1) || q.glass(n - 2) ? 0 : 50) + (q.glass(0) || q.glass(n - 1) ? 9 : 0) + q.off());
            if (s != null && !s.glass(1) && !s.glass(n - 2)) s = null;
        }
        if (s == null) return false;
        s.ahead(1);
        for (int a = 0; a < s.wide; a++) {
            if (s.wide == 2 ? s.glass(a) && (a == 0 || !s.glass(0)) : a > 0 && a < s.wide - 1) { s.put(a, 0, 0, seat(s.into().getOpposite())); continue; }
            s.put(a, 0, 0, a == 0 ? cases(s.into()) : barrel(s.into()));
            if (s.glass(a)) s.put(a, 1, 0, r.plant()); else cloth(s, a, cloth.hanging);
        }
        return true;
    }

    /** A press for the clothes with panelled doors under a cornice; in a small room two casks one on the other. */
    private boolean wardrobe() {
        Spot s = area < 48 ? null : find(3, 2, 1, Wall.BLANK, aside());
        if (s != null) {
            for (int a = 0; a < 2; a++) {
                for (int y = 0; y < 2; y++) { s.put(a, y, 0, wood.planks); s.put(a, y, 1, panel(s.into())); }
                s.put(a, 2, 0, slab(wood.slab, SlabType.BOTTOM));
            }
            s.put(2, 0, 0, facing(Blocks.CHEST, s.into()));
            cloth(s, 2, Blocks.BROWN_WALL_BANNER);
            return true;
        }
        s = find(2, 1, 1, Wall.BLANK, aside());
        if (s == null) return false;
        for (int y = 0; y < 2; y++) s.put(0, y, 0, barrel(s.into()));
        s.put(0, 2, 0, r.one(r.hat(), r.plant(), candles(2)));
        s.put(1, 0, 0, facing(Blocks.CHEST, s.into()));
        cloth(s, 1, Blocks.BROWN_WALL_BANNER);
        return true;
    }

    /** Water to wash with, a jug beside it and the soaps on a ledge. */
    private boolean washstand() {
        Spot s = find(2, 1, 1, Wall.BLANK, aside());
        if (s == null) return false;
        s.put(0, 0, 0, water(3));
        s.put(1, 0, 0, barrel(s.into()));
        s.put(1, 1, 0, r.vial());
        add(s, 0, 2, 0, hanging(Blocks.WHITE_WALL_BANNER, s.into()));
        return true;
    }

    /** Cloaks on their pegs over a bench, and a hat on its block. */
    private boolean cloaks() {
        Spot s = blank(aside());
        if (s == null) return false;
        int end = s.wide - 1;
        for (int a = 0; a < end; a++) {
            s.put(a, 0, 0, seat(s.into().getOpposite()));
            cloth(s, a, a == 0 ? Blocks.BLACK_WALL_BANNER : Blocks.GRAY_WALL_BANNER);
        }
        s.put(end, 0, 0, barrel(Direction.UP));
        s.put(end, 1, 0, r.hat());
        return true;
    }

    /** The loom with a cloth begun, wool for it, a stool and what is done already on the wall. */
    private boolean sewing() {
        Spot s = blank(middle());
        if (s == null) return false;
        int end = s.wide - 1;
        s.put(0, 0, 0, facing(Blocks.LOOM, s.into()));
        if (end > 1) { s.put(1, 0, 0, ModBlocks.HOUSE_TABLE.get()); s.put(1, 1, 0, candles(3)); }
        s.put(end, 0, 0, facing(Blocks.CHEST, s.into()));
        cloth(s, 0, cloth.hanging);
        cloth(s, end, Blocks.WHITE_WALL_BANNER);
        sit(s, 0, 1, stool());
        return true;
    }

    /** Cases of books up the wall, and a chair by a light to read them in. */
    private boolean books() {
        Spot s = blank(aside());
        if (s == null) return false;
        int end = s.wide - 1;
        for (int a = 0; a < end; a++) for (int y = 0; y < 2 + a; y++) s.put(a, y, 0, y == 1 ? cases(s.into()) : Blocks.BOOKSHELF.defaultBlockState());
        s.put(0, 2, 0, keepsake());
        s.put(end, 0, 0, seat(s.right(1)));
        shelf(s, end, candles(3));
        return true;
    }

    /** Two chairs at a little table, by a window if there is one. */
    private boolean tea() {
        Spot s = find(3, 1, 1, Wall.ANY, q -> (q.glass(1) ? 0 : 5) + q.off());
        if (s == null) return false;
        s.put(1, 0, 0, ModBlocks.HOUSE_TABLE.get());
        s.put(1, 1, 0, r.kind == Kind.FAMILY ? Blocks.CAKE.defaultBlockState() : candles(3));
        s.put(0, 0, 0, seat(s.right(-1)));
        s.put(2, 0, 0, seat(s.right(1)));
        if (s.glass(1)) { cloth(s, 0, cloth.hanging); cloth(s, 2, cloth.hanging); }
        return true;
    }

    /** Where somebody writes: a table with ink and a light, a case of books at one end, and a chair before it. */
    private boolean desk() {
        Spot s = r.spot(3, 2, 1, Wall.ANY, q -> (q.glass(1) ? 0 : 6) + (q.glass(0) ? 5 : 0) + q.off());
        if (s == null) return false;
        tables(s, ModBlocks.HOUSE_TABLE.get(), new int[]{1, 0}, new int[]{2, 0});
        s.put(1, 1, 0, inkwell());
        s.put(2, 1, 0, candles(3));
        for (int y = 0; y < (s.glass(0) ? 1 : 2); y++) s.put(0, y, 0, y == 0 ? Blocks.BOOKSHELF.defaultBlockState() : cases(s.into()));
        if (!s.glass(0)) s.put(0, 2, 0, keepsake());
        s.put(1, 0, 1, seat(s.into()));
        return true;
    }

    /** The stock that has no place in the shop, on a counter with ledges over it. */
    private boolean wares() {
        Spot s = blank(aside());
        if (s == null) return false;
        for (int a = 0; a < s.wide; a++) {
            s.put(a, 0, 0, a == 1 ? facing(Blocks.CHEST, s.into()) : barrel(s.into()));
            if (a != 1) shelf(s, a, r.kind == Kind.TRADER ? ware() : keepsake());
        }
        cloth(s, 1, cloth.hanging);
        return true;
    }

    // ------------------------------------------------------------------------------------------------ for children

    /** The box of toys, a low table to build on and a stool. */
    private boolean toys() {
        Spot s = find(3, 1, 1, Wall.ANY, q -> -q.off() + (q.glass(1) ? 0 : 2));
        if (s == null) return false;
        s.put(0, 0, 0, facing(ModBlocks.TOY_BOX.get(), s.into()));
        s.put(1, 0, 0, stool());
        s.put(2, 0, 0, ModBlocks.HOUSE_TABLE.get());
        s.put(2, 1, 0, r.hat());
        return true;
    }

    /** A stage for puppets between two posts, with curtains and a blue sky behind it, and stools for those who look on. */
    private boolean stage() {
        Spot s = r.spot(3, 2, 2, Wall.BLANK, middle());
        if (s == null) return false;
        for (int a = 0; a < 3; a++) s.put(a, 0, 0, wood.planks);
        s.put(1, 0, 1, slab(wood.slab, SlabType.BOTTOM));
        s.put(0, 1, 0, r.hat());
        s.put(2, 1, 0, r.hat());
        cloth(s, 1, Blocks.LIGHT_BLUE_WALL_BANNER);
        for (int a = 0; a < 3; a += 2) {
            for (int y = 0; y < 3; y++) s.put(a, y, 1, wood.fence);
            add(s, a, 2, 2, hanging(Blocks.RED_WALL_BANNER, s.into()));
        }
        s.put(1, 2, 1, slab(wood.slab, SlabType.TOP));
        for (int a = 0; a < 3; a++) add(s, a, 3, 1, slab(wood.slab, SlabType.BOTTOM));
        s.ahead(1);
        for (int a = 0; a < 3; a++) sit(s, a, 4, stool());
        return true;
    }

    /** An atelier as the children know it from the grown-up ones: a slate to draw on, a low table and stools. */
    private boolean lesson() {
        Spot s = r.spot(3, 1, 2, Wall.BLANK, middle());
        if (s == null) return false;
        s.put(0, 0, 0, Blocks.BOOKSHELF);
        s.put(1, 0, 0, facing(ModBlocks.TOY_BOX.get(), s.into()));
        s.put(2, 0, 0, barrel(s.into()));
        for (int a = 0; a < 3; a++) for (int y = 1; y < 3; y++) s.put(a, y, 0, facing(ModBlocks.SLATE_BOARD.get(), s.into()).setValue(SlateBoardBlock.LEFT, a > 0).setValue(SlateBoardBlock.RIGHT, a < 2)
                .setValue(SlateBoardBlock.UP, y == 1).setValue(SlateBoardBlock.DOWN, y == 2));
        s.ahead(1);
        int[][] at = {{s.i(0, 2), s.j(0, 2)}, {s.i(1, 2), s.j(1, 2)}};
        if (!r.fits(at)) return true;
        tables(s, ModBlocks.ATELIER_TABLE.get(), new int[]{0, 2}, new int[]{1, 2});
        s.put(0, 1, 2, inkwell());
        s.put(1, 1, 2, candles(3));
        for (int a = 0; a < 2; a++) sit(s, a, 3, stool());
        return true;
    }

    /** A house in the house: a floor half way up on a post, a step to get there, and a den with a light and a rug under it. */
    private boolean den() {
        Spot s = r.spot(3, 2, 1, Wall.BLANK, aside());
        if (s == null) return false;
        for (int a = 0; a < 3; a++) for (int b = 0; b < 2; b++) if (b == 0 || a == 1) {
            s.put(a, 0, b, cloth.rug);
            s.put(a, 1, b, slab(wood.slab, SlabType.TOP));
        }
        s.put(0, 0, 0, facing(ModBlocks.TOY_BOX.get(), s.into()));
        s.put(2, 0, 0, candles(4));
        for (int y = 0; y < 3; y++) s.put(0, y, 1, wood.fence);
        s.put(2, 0, 1, wood.planks);
        s.put(2, 1, 1, cloth.rug);
        add(s, 0, 2, 0, r.hat());
        add(s, 1, 2, 0, cloth.rug.defaultBlockState());
        add(s, 2, 2, 0, cloth.rug.defaultBlockState());
        add(s, 1, 2, 1, wood.fence.defaultBlockState());
        s.ahead(1);
        return true;
    }

    /** A ship made of what there was, under a white sail on a sea of blue rugs. */
    private boolean ship() {
        Spot s = r.spot(4, 2, 1, Wall.ANY, q -> q.off() + (q.across() ? 0 : 1));
        if (s == null) return false;
        s.put(0, 0, 0, seat(s.right(-1)));
        s.put(3, 0, 0, seat(s.right(1)));
        s.put(2, 0, 0, slab(wood.slab, SlabType.BOTTOM));
        for (int y = 0; y < 3; y++) s.put(1, y, 0, wood.fence);
        add(s, 1, 2, 1, hanging(Blocks.WHITE_WALL_BANNER, s.into()));
        s.put(3, 1, 0, r.hat());
        for (int a = 0; a < 4; a++) s.put(a, 0, 1, a % 3 == 0 ? Blocks.LIGHT_BLUE_CARPET : Blocks.BLUE_CARPET);
        s.ahead(1);
        return true;
    }

    // ------------------------------------------------------------------------------------------------ green things

    private BlockState flower() { return r.one(Blocks.FERN, Blocks.AZALEA, Blocks.FLOWERING_AZALEA, Blocks.RED_TULIP, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ALLIUM).defaultBlockState(); }

    /** A little tree in a bed of moss, with flowers at its foot. */
    private boolean tree() {
        Spot s = r.spot(2, 2, 1, Wall.ANY, q -> -q.off() + (q.glass(0) ? 3 : 0));
        if (s == null) return false;
        // the trunk in the corner, if there is one
        int t = r.room(s.i(-1, 0), s.j(-1, 0)) ? 1 : 0;
        Block log = pick(r.r.nextDouble(), Blocks.OAK_LOG, Blocks.BIRCH_LOG, Blocks.CHERRY_LOG), leaf = log == Blocks.OAK_LOG ? Blocks.FLOWERING_AZALEA_LEAVES : log == Blocks.BIRCH_LOG ? Blocks.AZALEA_LEAVES : Blocks.CHERRY_LEAVES;
        for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
            s.put(a, 0, b, a == t && b == 0 ? Blocks.ROOTED_DIRT : Blocks.MOSS_BLOCK);
            if (a != t || b > 0) s.put(a, 1, b, flower());
        }
        s.put(t, 1, 0, log);
        s.put(t, 2, 0, log);
        s.put(t, 3, 0, leaves(leaf));
        for (int a = -1; a < 3; a++) for (int b = 0; b < 3; b++) for (int y = 2; y < 4; y++) {
            int far = Math.abs(a - t) + b;
            if (far > 0 && far < 5 - y && r.room(s.i(a, b), s.j(a, b)) && s.i(a, b) != r.stair) add(s, a, y, b, leaves(leaf));
        }
        s.ahead(1);
        return true;
    }

    /** A raised bed behind boards with something for the kitchen in it. */
    private boolean plot() {
        Spot s = r.spot(4, 2, 1, Wall.ANY, middle());
        if (s == null) s = r.spot(3, 2, 1, Wall.ANY, middle());
        if (s == null) return false;
        CropBlock[] crops = {(CropBlock) Blocks.CARROTS, (CropBlock) Blocks.WHEAT, (CropBlock) Blocks.POTATOES};
        for (int a = 0; a < s.wide; a++) {
            CropBlock crop = crops[(a / 2 + house) % 3];
            s.put(a, 0, 0, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
            s.put(a, 1, 0, crop.getStateForAge(4 + r.r.nextInt(4)));
            s.put(a, 0, 1, panel(s.into()));
        }
        s.ahead(1);
        return true;
    }

    /** The table where plants are potted, with a heap of compost at its end and the seedlings on a ledge. */
    private boolean potting() {
        Spot s = find(3, 1, 1, Wall.BLANK, aside());
        if (s == null) return false;
        tables(s, ModBlocks.HOUSE_TABLE.get(), new int[]{0, 0}, new int[]{1, 0});
        shelf(s, 0, r.plant());
        s.put(1, 1, 0, Blocks.FLOWER_POT);
        s.put(2, 0, 0, Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 4 + r.r.nextInt(3)));
        return true;
    }

    /** Pots on steps in the light of a window. */
    private boolean flowers() {
        Spot s = find(3, 1, 1, Wall.ANY, q -> (q.glass(1) ? 0 : 4) + q.off());
        if (s == null) return false;
        for (int a = 0; a < 3; a++) {
            s.put(a, 0, 0, a == 1 ? slab(wood.slab, SlabType.TOP) : barrel(s.into()));
            s.put(a, 1, 0, r.plant());
        }
        return true;
    }

    /** A tub of water for the plants, and bees beside it. */
    private boolean rain() {
        Spot s = find(2, 1, 1, Wall.ANY, aside());
        if (s == null) return false;
        s.put(0, 0, 0, water(3));
        s.put(1, 0, 0, wood.log);
        s.put(1, 1, 0, facing(Blocks.BEEHIVE, s.into()));
        return true;
    }

    /** Herbs in bundles under a rack, and the table they are sorted at. */
    private boolean racks() {
        Spot s = find(4, 1, 1, Wall.BLANK, middle());
        if (s == null) s = find(3, 1, 1, Wall.BLANK, middle());
        if (s == null) return false;
        int end = s.wide - 1;
        int[][] top = new int[end - 1][];
        for (int a = 1; a < end; a++) top[a - 1] = new int[]{a, 0};
        tables(s, ModBlocks.HOUSE_TABLE.get(), top);
        for (int a = 0; a <= end; a += end) for (int y = 0; y < 3; y++) s.put(a, y, 0, wood.log);
        for (int a = 1; a < end; a++) {
            s.put(a, 3, 0, wood.planks);
            s.put(a, 2, 0, r.herbs());
            s.put(a, 1, 0, a == 1 ? candles(2) : Blocks.FLOWER_POT.defaultBlockState());
        }
        return true;
    }

    /** Vines with berries that glow, down from the boards at the walls. */
    private void vines(int most) {
        for (int[] c : r.cells()) {
            if (most <= 0) return;
            if (r.wall(c[0], c[1]) == null || c[0] == r.stair || !r.chance(0.35) || !r.get(c[0], HEAD - 1, c[1]).is(Blocks.DARK_OAK_SLAB) || !r.free(c[0], 2, c[1]) || r.free(c[0], HEAD, c[1]) || pane(c[0] - r.wall(c[0], c[1])[0], 2, c[1] - r.wall(c[0], c[1])[1])) continue;
            boolean two = r.chance(0.5);
            // full grown: it never comes down any further
            BlockState end = Blocks.CAVE_VINES.defaultBlockState().setValue(GrowingPlantHeadBlock.AGE, GrowingPlantHeadBlock.MAX_AGE).setValue(CaveVines.BERRIES, true);
            r.put(c[0], HEAD - 1, c[1], two ? Blocks.CAVE_VINES_PLANT.defaultBlockState() : end);
            if (two) r.put(c[0], HEAD - 2, c[1], end);
            most--;
        }
    }

    // ------------------------------------------------------------------------------------------------ under the roof

    /** Trunks and casks one on the other, as they were carried up. */
    private boolean pile() {
        Spot s = find(3, 2, 1, Wall.ANY, q -> -q.off() + (q.glass(0) || q.glass(1) ? 4 : 0));
        if (s == null) return wares();
        Direction to = s.into();
        s.put(0, 0, 0, barrel(to));
        s.put(1, 0, 0, barrel(Direction.UP));
        s.put(2, 0, 0, lying(wood.log, to));
        if (!s.glass(0)) { s.put(0, 1, 0, barrel(Direction.UP)); add(s, 0, 2, 0, r.hat()); }
        if (!s.glass(1)) s.put(1, 1, 0, lying(Blocks.STRIPPED_SPRUCE_LOG, to)); else s.put(1, 1, 0, r.plant());
        s.put(0, 0, 1, facing(Blocks.CHEST, to));
        s.put(1, 0, 1, slab(wood.slab, SlabType.BOTTOM));
        s.put(2, 0, 1, jar(to));
        return true;
    }

    private boolean hayloft() {
        Spot s = r.spot(3, 2, 1, Wall.ANY, aside());
        if (s == null) return false;
        for (int a = 0; a < 3; a++) {
            s.put(a, 0, 0, lying(Blocks.HAY_BLOCK, a == 1 ? s.right(1) : s.into()));
            if (a < 2 && !s.glass(a)) s.put(a, 1, 0, a == 0 ? Blocks.HAY_BLOCK.defaultBlockState() : lying(Blocks.HAY_BLOCK, s.into()));
        }
        s.put(0, 0, 1, lying(Blocks.HAY_BLOCK, s.into()));
        s.put(1, 0, 1, barrel(Direction.UP));
        s.put(2, 0, 1, barrel(s.into()));
        s.ahead(1);
        return true;
    }

    /** Somebody comes up here to be alone: a bed of straw under a rug, books and a candle. */
    private boolean hideaway() {
        Spot s = r.spot(3, 2, 1, Wall.ANY, q -> (q.glass(1) ? 0 : 4) + q.off());
        if (s == null) return false;
        s.put(0, 0, 0, cases(s.into()));
        s.put(0, 1, 0, candles(3));
        s.put(2, 0, 0, Blocks.BOOKSHELF);
        s.put(2, 1, 0, r.vial());
        s.put(1, 0, 0, seat(s.into().getOpposite()));
        s.put(0, 0, 1, seat(s.right(-1)));
        s.put(2, 0, 1, seat(s.right(1)));
        s.put(1, 0, 1, cloth.rug);
        cloth(s, 0, cloth.hanging);
        cloth(s, 2, cloth.hanging);
        s.ahead(1);
        return true;
    }

    /** For things that turn and tick: a stone to grind them, copper, chains and a table with plans. */
    private boolean workbench() {
        Spot s = find(4, 1, 1, Wall.BLANK, middle());
        if (s == null) s = find(3, 1, 1, Wall.BLANK, middle());
        if (s == null) return false;
        for (int a = 0; a < s.wide; a++) {
            s.put(a, 0, 0, a == 0 ? Blocks.SMITHING_TABLE.defaultBlockState() : a == 1 ? Blocks.CARTOGRAPHY_TABLE.defaultBlockState() : a == 2 ? Blocks.CUT_COPPER.defaultBlockState() : barrel(s.into()));
            if (a != 2) shelf(s, a, a == 1 ? candles(3) : ware());
        }
        s.put(2, 1, 0, Blocks.LIGHTNING_ROD);
        sit(s, 1, 1, stool());
        return true;
    }

    /** Cloth or paper hung up to dry from a timber. */
    private void line() {
        int j = (r.deep - 1) / 2 / 3 * 3 + 1, n = 0;
        for (int i = 1; i < r.wide - 1; i++) {
            if (i == r.stair || i == r.side() || !r.get(i, HEAD - 1, j).is(Blocks.DARK_OAK_SLAB) || !r.free(i, HEAD - 1, j + 1) || !r.room(i, j + 1)) continue;
            r.put(i, HEAD - 1, j + 1, hanging(r.shop == 1 ? Blocks.WHITE_WALL_BANNER : n++ % 2 == 0 ? cloth.hanging : Blocks.WHITE_WALL_BANNER, r.in));
        }
    }
}
