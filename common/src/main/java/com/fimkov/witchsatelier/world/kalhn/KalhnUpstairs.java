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

    /** The colour of its beds and its hangings, and two quiet tones near each other for its rugs, or one where there is no such second one. */
    private record Cloth(Block bed, Block hanging, Block rug, Block edge) {}

    private static final Wood[] WOODS = {
            new Wood(Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_TRAPDOOR, Blocks.SPRUCE_FENCE),
            new Wood(Blocks.DARK_OAK_PLANKS, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_TRAPDOOR, Blocks.DARK_OAK_FENCE),
            // a trapdoor of oak has holes in it and makes no panel
            new Wood(Blocks.OAK_PLANKS, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.SPRUCE_TRAPDOOR, Blocks.OAK_FENCE)};
    private static final Cloth[] CLOTHS = {
            new Cloth(Blocks.RED_BED, Blocks.RED_WALL_BANNER, Blocks.BROWN_CARPET, Blocks.BROWN_CARPET),
            new Cloth(Blocks.BLUE_BED, Blocks.BLUE_WALL_BANNER, Blocks.LIGHT_GRAY_CARPET, Blocks.GRAY_CARPET),
            new Cloth(Blocks.GREEN_BED, Blocks.GREEN_WALL_BANNER, Blocks.BROWN_CARPET, Blocks.BROWN_CARPET),
            new Cloth(Blocks.LIGHT_BLUE_BED, Blocks.LIGHT_BLUE_WALL_BANNER, Blocks.GRAY_CARPET, Blocks.LIGHT_GRAY_CARPET),
            new Cloth(Blocks.PURPLE_BED, Blocks.PURPLE_WALL_BANNER, Blocks.GRAY_CARPET, Blocks.LIGHT_GRAY_CARPET),
            new Cloth(Blocks.CYAN_BED, Blocks.CYAN_WALL_BANNER, Blocks.GRAY_CARPET, Blocks.GRAY_CARPET),
            new Cloth(Blocks.WHITE_BED, Blocks.BROWN_WALL_BANNER, Blocks.LIGHT_GRAY_CARPET, Blocks.GRAY_CARPET),
            new Cloth(Blocks.BROWN_BED, Blocks.BROWN_WALL_BANNER, Blocks.BROWN_CARPET, Blocks.BROWN_CARPET)};
    /** For a rug that is the one warm thing of a room: near the colour of the beds. */
    private static final Block[] WARM = {Blocks.RED_CARPET, Blocks.BLUE_CARPET, Blocks.GREEN_CARPET, Blocks.CYAN_CARPET, Blocks.PURPLE_CARPET, Blocks.CYAN_CARPET, Blocks.BROWN_CARPET, Blocks.RED_CARPET};
    private static final Stone[] STONES = {
            new Stone(Blocks.BRICKS, Blocks.BRICK_STAIRS, Blocks.BRICK_WALL), new Stone(Blocks.MUD_BRICKS, Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_WALL),
            new Stone(Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_WALL)};

    private final KalhnRooms r;
    private final Wood wood;
    private final Cloth cloth;
    /** How many ways there are to furnish a house, and which of them this one has: plan, beds, walls, rugs and rail hang on it. */
    private static final int LOOKS = 8;
    private final int look;
    private final int area;
    /** What a rug may lie before, the best first: two opposite corners of the floor there. */
    private final List<int[]> fronts = new ArrayList<>();

    private KalhnUpstairs(KalhnRooms r) {
        this.r = r;
        look = look(r.town, r.town.houses().indexOf(r.h));
        area = r.wide * r.deep;
        wood = WOODS[(int) (WOODS.length * KalhnTown.hash(r.h.x0, r.h.z0, 211))];
        cloth = CLOTHS[(int) (CLOTHS.length * KalhnTown.hash(r.h.x0, r.h.z0, 212))];
    }

    /** House by house, each the one that is furthest from all others who have it: so no two neighbours are alike. */
    private static int look(KalhnTown t, int house) {
        int[] of = new int[house + 1];
        for (int n = 0; n <= house; n++) {
            KalhnTown.H h = t.houses().get(n);
            double[] near = new double[LOOKS];
            for (int k = 0; k < LOOKS; k++) near[k] = KalhnTown.hash(h.x0, h.z0, 213 + k) * 1e-4;
            for (int m = 0; m < n; m++) {
                KalhnTown.H o = t.houses().get(m);
                near[of[m]] += 1 / Math.max(1, Math.pow(h.x0 + h.x1 - o.x0 - o.x1, 2) + Math.pow(h.z0 + h.z1 - o.z0 - o.z1, 2));
            }
            for (int k = 1; k < LOOKS; k++) if (near[k] < near[of[n]]) of[n] = k;
        }
        return of[house];
    }

    /** One of so many ways to do a thing; another one on the next floor of the same house. */
    private int way(int of) { return (look + 3 * (r.storey() - 1)) % of; }

    /** The stairwell alone, for the storeys that others furnish. */
    static void rail(KalhnRooms r) { new KalhnUpstairs(r).well(); }

    static void furnish(KalhnRooms r) {
        KalhnUpstairs u = new KalhnUpstairs(r);
        r.beams();
        u.corbels();
        u.well();
        if (r.storey() == 1) u.bedroom(); else if (r.storey() > 2 || r.kind == Kind.TRADER) u.attic(); else if (r.kind == Kind.FAMILY) u.play(); else u.garden();
        r.light(10);
    }

    // ------------------------------------------------------------------------------------------------ the plans

    /** As many of the groups, in this order, as there is room for: about one to every so many places of the floor. */
    private void groups(int most, BooleanSupplier... of) { for (BooleanSupplier g : of) if (most > 0 && g.getAsBoolean()) most--; }

    /** The same, but every look begins with another one; there must be an odd number of them. */
    private void turned(int most, BooleanSupplier... of) {
        BooleanSupplier[] by = new BooleanSupplier[of.length];
        for (int n = 0; n < of.length; n++) by[n] = of[(look + 2 * n) % of.length];
        groups(most, by);
    }

    private void bedroom() {
        int most = area < 45 ? 3 : area < 60 ? 4 : 5;
        if (area >= 60 && look % 3 == 1) partition(look % 2 == 0);
        beds(new int[]{0, 2, 4, 1, 3, 0, 2, 1}[look]);
        switch (r.kind) {
            case FAMILY -> turned(most, this::stove, this::windowSeat, this::sewing, this::toys, this::wardrobe, this::tea, this::cloaks, this::washstand, this::books);
            case ELDER -> turned(most, this::tea, this::stove, this::books, this::sewing, this::windowSeat, this::wardrobe, this::flowers, this::washstand, this::cloaks);
            case SCHOLAR -> { desk(); turned(most - 1, this::books, this::stove, this::windowSeat, this::wardrobe, this::cloaks, this::washstand, this::tea); }
            default -> { wares(); turned(most - 1, this::desk, this::wardrobe, this::stove, this::windowSeat, this::washstand, this::cloaks, this::tea); }
        }
        finish(area / 20);
    }

    /** What every room ends with: something in its empty middle, in the corners, on the floor and on the walls. */
    private void finish(int corners) {
        for (int n = 0; n < 2; n++) if (!island(n)) break;
        for (int n = 0; n < (area < 45 ? 1 : 2); n++) if (!beside(n)) break;
        fill(corners);
        int rugs = rug(way(7));
        // a small room that would be left with bare boards has its heart by the stair, and a rug goes with that
        if (area < 57 && (rugs == 0 || spare() > 7)) {
            if (heart()) { if (rugs == 0) warm(); } else if (rugs == 0) nook();
        }
        dress(way(5));
    }

    /** Where the children play: a stage for puppets, a little atelier of their own, a house in the house, or a ship on a blue sea. */
    private void play() {
        BooleanSupplier[] of = {this::ship, this::lesson, this::stage, this::den};
        for (int n = 0; n < 4 && !of[(look + n) % 4].getAsBoolean(); n++) { }
        turned(area < 45 ? 2 : area < 60 ? 3 : 4, this::toys, this::windowSeat, this::books, this::sewing, this::cloaks);
        finish(area / 20);
    }

    private void garden() {
        BooleanSupplier[] of = {this::tree, this::plot, this::racks, this::flowers};
        int first = 0;
        while (first < 3 && !of[(look + first) % 4].getAsBoolean()) first++;
        turned(area < 45 ? 3 : area < 60 ? 4 : 5, this::potting, this::flowers, this::tree, this::plot, this::rain, this::tea, this::racks);
        finish(area / 16);
        vines(area / 9);
    }

    /** Whatever there is no other place for, and each has one purpose; under a trader's roof it is of the trade. */
    private void attic() {
        int plan = r.kind != Kind.TRADER ? look % 3 : r.shop == 6 ? 3 : r.shop == 4 ? 2 : 1;
        switch (plan) {
            case 0 -> { racks(); groups(2, this::store, this::sewing, this::wares); }
            case 1 -> { line(); groups(3, this::sewing, this::store, this::books, this::wares); }
            case 2 -> groups(3, this::hideaway, this::store, this::cloaks, this::wares);
            default -> groups(3, this::workbench, this::store, this::wares);
        }
        if (plan == 0) r.dry(0.2);
        finish(2);
    }

    // ------------------------------------------------------------------------------------------------ pieces

    private BlockState panel(Direction from) { return KalhnRooms.panel(wood.trap, from); }

    private BlockState ledge(Direction from) { return KalhnRooms.ledge(wood.trap, from); }

    private BlockState seat(Direction back) { return facing(wood.stairs, back); }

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
            // cakes stay in the shop
            case 4 -> r.one(Blocks.FLOWER_POT.defaultBlockState(), candles(3), r.plant());
            case 5 -> r.one(Blocks.POTTED_FERN, Blocks.POTTED_ALLIUM, Blocks.POTTED_AZALEA, Blocks.POTTED_RED_MUSHROOM).defaultBlockState();
            case 6 -> Blocks.LIGHTNING_ROD.defaultBlockState();
            default -> r.plant();
        };
    }

    /** Puts it there if nothing is in the way. */
    private void add(Spot s, int a, int y, int b, BlockState what) { add(s.i(a, b), y, s.j(a, b), what); }

    private void add(int i, int y, int j, BlockState what) { if (r.room(i, j) && (r.free(i, y, j) || y == HEAD - 1 && r.get(i, y, j).is(Blocks.DARK_OAK_SLAB)) && (y > 2 || !r.steps(i, j))) r.put(i, y, j, what); }

    /** A ledge over what stands at a wall, and something on it. */
    private void shelf(Spot s, int a, BlockState on) {
        if (s.glass(a) || !s.free(a, 1, 0) || !s.free(a, 2, 0)) return;
        s.put(a, 1, 0, ledge(s.into()));
        s.put(a, 2, 0, on);
    }

    /** A curtain on either hand of a window, or none at all. */
    private void curtains(Spot s, int a, int b) {
        for (int k : new int[]{a, b}) if (r.pane(s.i(k, -1), 2, s.j(k, -1)) || r.pane(s.i(k, -1), 1, s.j(k, -1)) || !s.free(k, 1, 0) || !s.free(k, 2, 0) || r.steps(s.i(k, 0), s.j(k, 0))) return;
        for (int k : new int[]{a, b}) s.put(k, 2, 0, hanging(cloth.hanging, s.into()));
    }

    /** One shelf over all of a group, high enough for candles below it, with things on it. */
    private void top(Spot s, int from, int to) {
        for (int a = from; a <= to; a++) if (s.glass(a) || !s.free(a, 2, 0) || r.steps(s.i(a, 0), s.j(a, 0))) return;
        for (int a = from; a <= to; a++) {
            s.put(a, 2, 0, ledge(s.into()));
            if (a == from || r.chance(0.5)) add(s, a, HEAD - 1, 0, keepsake());
        }
    }

    /** A chest, unless this room has one: two of them are the brightest things in it. */
    private BlockState chest(Direction to) {
        for (int[] c : r.cells()) if (r.get(c[0], 0, c[1]).is(Blocks.CHEST)) return barrel(to);
        return facing(Blocks.CHEST, to);
    }

    /** A rug may lie before this group, so many places deep. */
    private void front(Spot s, int deep) { fronts.add(new int[]{s.i(0, s.deep), s.j(0, s.deep), s.i(s.wide - 1, s.deep + deep - 1), s.j(s.wide - 1, s.deep + deep - 1)}); }

    /** A lantern over a table, on a chain where there is no beam. */
    private void lamp(int i, int j) {
        if (!r.free(i, 2, j) || r.steps(i, j) || !r.get(i, HEAD, j).isSolid()) return;
        if (!r.free(i, HEAD - 1, j)) { r.put(i, HEAD - 1, j, KalhnRooms.lamp()); return; }
        r.put(i, HEAD - 1, j, Blocks.CHAIN);
        r.put(i, 2, j, KalhnRooms.lamp());
    }

    /** Tables at these places, each {a, b}. */
    private void tables(Spot s, Block of, int[]... at) { for (int[] c : at) s.put(c[0], 0, c[1], of); }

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

    /** The stairwell: steps closed from below, a rail that is joined at both ends, and on the last floor a shelf on the wall over it. */
    private void well() {
        int s = r.stair, g = r.side(), in = g - s, f = r.first;
        if (!r.top()) for (int n = 1; n < STOREY; n++) r.put(s, n - 1, f + n, under(wood.stairs, r.in.getOpposite()));
        int how = look % 4;
        for (int n = 1; n < HEAD; n++) switch (how) {
            // thin boards at the edge of the opening; or a low case for books; or a rail between posts, low ones or up to the beams
            case 0 -> r.put(g, 0, f + n, panel(r.way(in, 0)));
            case 1 -> { if (n < HEAD - 1) r.put(g, 0, f + n, r.books(r.way(in, 0), 0.8)); if (n == 1) r.put(g, 1, f + n, r.plant()); }
            default -> r.put(g, 0, f + n, wood.fence);
        }
        if (r.top()) {
            r.put(s, 0, f, how == 0 ? panel(r.way(0, -1)) : wood.fence.defaultBlockState());
            if (how > 0) r.put(g, 0, f, wood.fence);
        }
        // a slender newel with a light on it at the end of the low ones
        if (how == 1 || how == 2) for (int j : new int[]{how == 1 ? f + HEAD - 1 : r.top() ? f : f + 1, f + HEAD - 1}) { r.put(g, 0, j, wood.fence); r.put(g, 1, j, wood.fence); r.put(g, 2, j, Blocks.LANTERN); }
        if (how == 3) for (int j : new int[]{r.top() ? f : f + 1, f + HEAD - 1}) for (int y = 1; y < HEAD; y++) r.put(g, y, j, y < HEAD - 1 ? wood.fence.defaultBlockState() : slab(Blocks.DARK_OAK_SLAB, SlabType.TOP));
        if (!r.top()) return;
        // over each step only what a hat does not reach
        for (int n = 1; n < HEAD; n++) for (int y = n - 1; y < HEAD - 1; y++) {
            if (r.pane(s - in, y, f + n) || r.pane(s - in, 1, f + n)) continue;
            if (look % 2 == 1) { if (y == 2) { r.put(s, y, f + n, ledge(r.way(in, 0))); if (n != 2) r.put(s, HEAD - 1, f + n, keepsake()); } }
            else if (n < 3 && y > 0) r.put(s, y, f + n, y == 1 ? ledge(r.way(in, 0)) : n == 1 ? candles(4) : r.plant());
        }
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
        for (int y = 0; y < HEAD - 1; y++) s.put(0, y, 2, wood.fence);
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
     * The beds, all of one cloth, and those side by side as one piece: 0 an alcove with posts, a lowered ceiling and boards all round;
     * 1 a wall of boards behind them; 2 a low head of boards; 3 one shelf over all of them; 4 a hanging behind each.
     */
    private void beds(int how) {
        List<int[]> all = heads();
        for (int[] c : all) {
            int[] o = out(c);
            r.bed(cloth.bed, c[0], c[1], o);
            if (how != 3) stand(c, o);
        }
        while (!all.isEmpty()) {
            // a row: heads at one wall, each no further from the next than a stand is wide
            List<int[]> row = new ArrayList<>(List.of(all.remove(0)));
            int[] o = out(row.get(0)), u = {Math.abs(o[1]), Math.abs(o[0])};
            for (int n = 0; n < all.size(); n++) {
                int[] c = all.get(n), q = out(c);
                if (q[0] != o[0] || q[1] != o[1] || row.stream().noneMatch(b -> Math.abs(b[0] - c[0]) + Math.abs(b[1] - c[1]) < 3)) continue;
                row.add(all.remove(n));
                n = -1;
            }
            int from = 99, to = -1;
            for (int[] c : row) { int t = c[0] * u[0] + c[1] * u[1]; from = Math.min(from, t); to = Math.max(to, t); }
            row(how, from, to, row.get(0), o, u);
        }
    }

    private int[] out(int[] head) {
        Direction out = r.get(head[0], 0, head[1]).getValue(BedBlock.FACING).getOpposite();
        for (int[] d : STEPS) if (r.way(d[0], d[1]) == out) return d;
        return STEPS[0];
    }

    /** What is over the beds of one wall, from the first of them to the last; o leads from the wall, u along it. */
    private void row(int how, int from, int to, int[] at, int[] o, int[] u) {
        int wi = at[0] * o[0] * o[0], wj = at[1] * o[1] * o[1];
        Direction out = r.way(o[0], o[1]);
        if (how == 0) {
            // a bed that is alone takes its stand in
            if (from == to) for (int d = -1; d < 2; d += 2) if (from == to && r.room(wi + (from + d) * u[0], wj + (from + d) * u[1]) && !r.steps(wi + (from + d) * u[0], wj + (from + d) * u[1])) { if (d < 0) from--; else to++; }
            List<int[]> posts = new ArrayList<>();
            for (int t : new int[]{from, to}) {
                int n = t == from ? -1 : 1;
                if (r.room(wi + (t + n) * u[0], wj + (t + n) * u[1])) posts.add(new int[]{wi + t * u[0] + 2 * o[0], wj + t * u[1] + 2 * o[1]});
            }
            boolean ok = from < to && !posts.isEmpty() && r.fits(posts.toArray(new int[0][]));
            for (int[] p : posts) ok = ok && r.free(p[0], 1, p[1]) && r.free(p[0], 2, p[1]) && !r.glass(p[0], p[1]) && !r.steps(p[0], p[1]);
            if (ok) {
                for (int t = from; t <= to; t++) for (int b = 0; b < 3; b++) add(wi + t * u[0] + b * o[0], HEAD - 1, wj + t * u[1] + b * o[1], slab(wood.slab, SlabType.TOP));
                for (int[] p : posts) for (int y = 0; y < HEAD; y++) r.put(p[0], y, p[1], wood.fence);
            }
            how = 1;
        }
        for (int t = from; t <= to; t++) {
            int i = wi + t * u[0], j = wj + t * u[1];
            if (r.pane(i - o[0], 1, j - o[1]) || r.pane(i - o[0], 2, j - o[1]) || r.steps(i, j)) continue;
            boolean bed = r.get(i, 0, j).getBlock() instanceof BedBlock;
            if ((how == 1 || how == 2) && r.free(i, 1, j)) r.put(i, 1, j, panel(out));
            if (how == 1) add(i, 2, j, panel(out));
            if (how == 3 && r.free(i, 1, j)) { r.put(i, 1, j, ledge(out)); if (t == from || t == to || r.chance(0.4)) add(i, 2, j, t == from ? candles(3) : keepsake()); }
            if (how == 4 && bed) add(i, 2, j, hanging(cloth.hanging, out));
        }
        // boards along the side of one that lies at a wall too
        if (how == 1 || how == 2) for (int t : new int[]{from, to}) {
            int n = t == from ? -1 : 1;
            if (!r.room(wi + (t + n) * u[0], wj + (t + n) * u[1])) for (int b = how == 1 ? 0 : 1; b < 2; b++) {
                int i = wi + t * u[0] + b * o[0], j = wj + t * u[1] + b * o[1];
                if (b > 0 && !r.glass(i, j) && r.free(i, 1, j)) r.put(i, 1, j, panel(r.way(-n * u[0], -n * u[1])));
            }
        }
        // a rug may lie at their feet
        fronts.add(new int[]{wi + from * u[0] + 2 * o[0], wj + from * u[1] + 2 * o[1], wi + to * u[0] + 2 * o[0], wj + to * u[1] + 2 * o[1]});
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

    /** Lays a rug before a group, or none: 0 and 4 nothing, 1 plain, 2 with ends of another tone, 3 a square, 5 a large round one, 6 one before each of two groups. */
    private int rug(int how) {
        boolean moss = r.storey() == 2 && r.kind == Kind.ELDER;
        int laid = 0, most = how == 6 ? 2 : how % 4 > 0 || moss ? 1 : 0;
        // the last group stands freest
        for (int n = fronts.size() - 1; n >= 0 && laid < most; n--) {
            int[] q = fronts.get(n);
            // a large one only under what stands on it
            if (how == 5 && q.length < 5) how = 1;
            int i0 = Math.min(q[0], q[2]), i1 = Math.max(q[0], q[2]), j0 = Math.min(q[1], q[3]), j1 = Math.max(q[1], q[3]);
            // no wider than four, and no narrower than two where there is room
            while (i1 - i0 > 3) i1--;
            while (j1 - j0 > 3) j1--;
            if (how != 5 && i1 - i0 > 2 && j1 - j0 > 2) j1--;
            if (how == 3 || how == 5) { if (i1 - i0 < 2 && lies(i1 + 1, j0)) i1++; if (j1 - j0 < 2 && lies(i0, j1 + 1)) j1++; if (i1 - i0 < 2 && lies(i0 - 1, j0)) i0--; if (j1 - j0 < 2 && lies(i0, j0 - 1)) j0--; }
            int all = 0, free = 0;
            for (int i = i0; i <= i1; i++) for (int j = j0; j <= j1; j++) { all++; if (lies(i, j)) free++; }
            // clear of the other rugs, or the two run into one
            boolean apart = true;
            for (int i = i0 - 1; i <= i1 + 1; i++) for (int j = j0 - 1; j <= j1 + 1; j++) apart &= !(r.room(i, j) && r.get(i, 0, j).getBlock() instanceof CarpetBlock);
            // whole, but for the table and the chairs that stand on it
            if (!apart || free < 2 || free < all * (q.length > 4 ? 0.5 : 1)) continue;
            boolean along = i1 - i0 >= j1 - j0;
            for (int i = i0; i <= i1; i++) for (int j = j0; j <= j1; j++) {
                boolean ei = i == i0 || i == i1, ej = j == j0 || j == j1;
                if (!lies(i, j) || how == 5 && i1 - i0 > 2 && j1 - j0 > 2 && ei && ej) continue;
                boolean second = how == 2 && !(along ? ei : ej);
                r.put(i, 0, j, moss ? Blocks.MOSS_CARPET : second ? cloth.edge : cloth.rug);
            }
            laid++;
        }
        return laid;
    }

    private boolean boards(int i, int j) { return lies(i, j) && r.free(i, 0, j); }

    private boolean lies(int i, int j) { return r.room(i, j) && i != r.stair && r.clear(i, j); }

    /** The largest piece of the floor with nothing on it: its corners, or null where none is worth a group. */
    private int[] empty() {
        int[] best = null;
        int most = 8;
        for (int[] c : r.cells()) for (int w = 3; c[0] + w <= r.wide; w++) for (int d = 3; c[1] + d <= r.deep; d++) {
            if (w * d <= most) continue;
            boolean ok = true;
            for (int i = c[0]; i < c[0] + w && ok; i++) for (int j = c[1]; j < c[1] + d && ok; j++) ok = lies(i, j);
            if (ok) { most = w * d; best = new int[]{c[0], c[1], c[0] + w - 1, c[1] + d - 1}; }
        }
        return best;
    }

    /** A group that stands free where the floor is emptiest, so that no half of a room is left over. */
    private boolean island(int n) {
        int[] q = empty();
        if (q == null) return false;
        int how = r.kind == Kind.FAMILY && r.storey() == 2 && n == 0 ? 3 : r.storey() == 2 && r.kind == Kind.ELDER ? n == 0 ? 4 : 0 : (look + n) % 3;
        // on a smaller piece only a chair at a little table
        if ((q[2] - q[0] + 1) * (q[3] - q[1] + 1) < (area < 60 ? 20 : 16)) how = 5;
        int w = how == 0 ? 3 : 2, d = how == 0 || how == 5 ? 1 : how == 1 ? 3 : 2;
        int[] best = null;
        double least = 99;
        for (int turn = 0; turn < 2; turn++) for (int i = q[0]; i <= q[2]; i++) for (int j = q[1]; j <= q[3]; j++) {
            int di = turn == 0 ? w : d, dj = turn == 0 ? d : w;
            double off = Math.hypot(i + (di - 1) / 2.0 - (q[0] + q[2]) / 2.0, j + (dj - 1) / 2.0 - (q[1] + q[3]) / 2.0) + (turn + look & 1) * 0.1;
            if (off >= least) continue;
            List<int[]> at = new ArrayList<>();
            for (int a = 0; a < di; a++) for (int b = 0; b < dj; b++) at.add(new int[]{i + a, j + b});
            boolean round = how == 5;
            // on both long sides one goes by
            for (int a = turn == 0 ? 0 : -1; a < di + turn && round; a++) for (int b = turn == 0 ? -1 : 0; b < dj + 1 - turn && round; b++) round = lies(i + a, j + b);
            if (!(round ? r.stands(at.toArray(new int[0][])) : r.fits(at.toArray(new int[0][])))) continue;
            if (how == 5 && !round) off += 5;
            if (off >= least) continue;
            least = off;
            best = new int[]{i, j, turn};
        }
        if (best == null) return false;
        int i = best[0], j = best[1], ai = 1 - best[2], aj = best[2], bi = aj, bj = ai;
        Block table = ModBlocks.HOUSE_TABLE.get();
        switch (how) {
            // two chairs at a little table
            case 0 -> {
                r.put(i, 0, j, seat(r.way(-ai, -aj)));
                r.put(i + ai, 0, j + aj, table);
                r.put(i + ai, 1, j + aj, r.storey() == 2 ? r.plant() : candles(3));
                r.put(i + 2 * ai, 0, j + 2 * aj, seat(r.way(ai, aj)));
                lamp(i + ai, j + aj);
            }
            // a table for two with seats on both sides
            case 1 -> {
                for (int a = 0; a < 2; a++) {
                    r.put(i + a * ai, 0, j + a * aj, a == 0 ? seat(r.way(-bi, -bj)) : stool());
                    r.put(i + a * ai + bi, 0, j + a * aj + bj, table);
                    r.put(i + a * ai + bi, 1, j + a * aj + bj, a == 0 ? r.plant() : r.kind == Kind.SCHOLAR ? inkwell() : candles(2));
                    r.put(i + a * ai + 2 * bi, 0, j + a * aj + 2 * bj, a == 1 ? seat(r.way(bi, bj)) : stool());
                }
                lamp(i + bi, j + bj);
            }
            // a low case of books, and with its back to that a chair by a light
            case 2 -> {
                for (int a = 0; a < 2; a++) { r.put(i + a * ai, 0, j + a * aj, r.books(r.way(-bi, -bj), 0.8)); r.put(i + a * ai, 1, j + a * aj, a == 0 ? candles(3) : r.plant()); }
                r.put(i + bi, 0, j + bj, seat(r.way(-bi, -bj)));
                r.put(i + ai + bi, 0, j + aj + bj, stool());
            }
            // where children sat a moment ago
            case 3 -> {
                r.put(i, 0, j, table);
                r.put(i, 1, j, r.hat());
                r.put(i + ai, 0, j + aj, stool());
                r.put(i + bi, 0, j + bj, stool());
                r.put(i + ai + bi, 0, j + aj + bj, facing(ModBlocks.TOY_BOX.get(), r.way(bi, bj)));
                lamp(i, j);
            }
            case 5 -> {
                r.put(i, 0, j, seat(r.way(-ai, -aj)));
                r.put(i + ai, 0, j + aj, table);
                r.put(i + ai, 1, j + aj, r.storey() == 2 && r.kind == Kind.ELDER ? r.plant() : candles(3));
                lamp(i + ai, j + aj);
            }
            // a bed of moss with a bush, ferns and flowers
            default -> {
                for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
                    r.put(i + a * ai + b * bi, 0, j + a * aj + b * bj, Blocks.MOSS_BLOCK);
                    r.put(i + a * ai + b * bi, 1, j + a * aj + b * bj, a + b == 0 ? Blocks.FLOWERING_AZALEA.defaultBlockState() : flower());
                }
            }
        }
        if (how != 4) fronts.add(new int[]{i - bi, j - bj, i + (w - 1) * ai + d * bi, j + (w - 1) * aj + d * bj, 1});
        return true;
    }

    /** At the wall of the side that is still the barest one thing more to do there: a table to sit at by a lamp, a loom, a chest and a bench, a low table with stools; among plants a stand for them. */
    private boolean beside(int n) {
        Spot s = null;
        for (int w = 3; w > 1 && s == null; w--) s = r.spot(w, 1, 1, Wall.ANY, q -> -bare(q));
        // or into a corner, where nothing can be before it
        if (s == null || bare(s) < 11) s = r.spot(2, 1, 0, Wall.ANY, q -> -bare(q));
        if (s == null || bare(s) < 6) return false;
        s.ahead(1);
        int end = s.wide - 1, kind = r.storey() == 2 && r.kind == Kind.ELDER ? 4 : (look / 2 + n + r.storey()) % 4;
        Direction back = s.into().getOpposite();
        if (kind == 1) for (int[] c : r.cells()) if (r.get(c[0], 0, c[1]).is(Blocks.LOOM) || r.get(c[0], 0, c[1]).is(ModBlocks.TAILOR_TABLE.get())) kind = 0;
        for (int a = 0; a <= end; a++) switch (kind) {
            case 0 -> { s.put(a, 0, 0, a == 1 ? ModBlocks.HOUSE_TABLE.get().defaultBlockState() : a == 0 ? seat(s.right(-1)) : barrel(s.into())); if (a > 0) s.put(a, 1, 0, a == 1 ? candles(3) : r.plant()); }
            case 1 -> { s.put(a, 0, 0, a == 0 ? facing(Blocks.LOOM, s.into()) : a == 1 ? barrel(Direction.UP) : barrel(s.into())); if (a > 0) s.put(a, 1, 0, a == 1 ? cloth.rug.defaultBlockState() : r.plant()); }
            case 2 -> { s.put(a, 0, 0, a == end ? chest(s.into()) : seat(back)); }
            case 3 -> { s.put(a, 0, 0, a == 1 ? ModBlocks.HOUSE_TABLE.get().defaultBlockState() : stool()); if (a == 1) s.put(a, 1, 0, r.plant()); }
            default -> { s.put(a, 0, 0, a == 1 ? slab(wood.slab, SlabType.TOP) : barrel(s.into())); s.put(a, 1, 0, a == 1 ? Blocks.FLOWER_POT.defaultBlockState() : r.plant()); if (a != 1 && !s.glass(a) && s.free(a, 2, 0)) { s.put(a, 2, 0, ledge(s.into())); add(s, a, HEAD - 1, 0, r.plant()); } }
        }
        if (kind == 1 || kind == 4) sit(s, 1, 1, stool());
        if (kind < 4) top(s, 0, end);
        front(s, 2);
        return true;
    }

    /** How large the largest whole piece of the floor is where one sees nothing but boards. */
    private int spare() {
        int most = 0;
        for (int[] c : r.cells()) for (int w = 2; c[0] + w <= r.wide; w++) for (int d = 2; c[1] + d <= r.deep; d++) {
            boolean ok = w * d > most;
            for (int i = c[0]; i < c[0] + w && ok; i++) for (int j = c[1]; j < c[1] + d && ok; j++) ok = boards(i, j);
            if (ok) most = w * d;
        }
        return most;
    }

    /**
     * What a small room is for when its walls are full and its floor is not: a row with its back to the rail of the stair. Old people have
     * two chairs at a little table there, children a bench and their toys, those who study a table for their maps, traders the piece they
     * are at work on; in a winter garden it is a stand for pots.
     */
    private boolean heart() {
        int in = r.side() - r.stair, i = r.side() + in, from = -1, len = 0;
        for (int pass = 0; pass < 2 && from < 0; pass++) for (int n = 3; n > 1 && from < 0; n--) for (int j = r.first + 1; j + n <= r.first + HEAD && from < 0; j++) {
            int[][] at = new int[n][];
            int ahead = 0;
            boolean whole = true;
            for (int k = 0; k < n; k++) { at[k] = new int[]{i, j + k}; whole &= boards(i, j + k); if (lies(i + in, j + k)) ahead++; }
            // room to come up to all of it, or to all but one end
            if (!whole || ahead < n - pass || !(pass == 0 ? r.fits(at) : r.stands(at))) continue;
            from = j;
            len = n;
        }
        if (from < 0) return false;
        Direction into = r.way(in, 0), back = into.getOpposite();
        Block table = ModBlocks.HOUSE_TABLE.get();
        boolean green = r.storey() == 2 && r.kind == Kind.ELDER;
        for (int k = 0; k < len; k++) {
            int j = from + k;
            boolean last = k == len - 1;
            BlockState low, on = null;
            if (green) {
                low = k == 1 ? slab(wood.slab, SlabType.TOP) : barrel(into);
                on = k == 1 ? Blocks.FLOWER_POT.defaultBlockState() : r.plant();
            } else switch (r.kind) {
                case ELDER -> { low = k == 1 ? table.defaultBlockState() : seat(r.way(0, k - 1)); if (k == 1) on = candles(3); }
                case FAMILY -> { low = k == 0 ? facing(ModBlocks.TOY_BOX.get(), into) : last && len > 2 ? r.books(into, 0.8) : seat(back); if (last && len > 2) on = candles(3); }
                case SCHOLAR -> { low = last && len > 2 ? r.books(into, 0.8) : ModBlocks.ATELIER_TABLE.get().defaultBlockState(); on = k == 0 ? inkwell() : k == 1 ? candles(3) : r.plant(); }
                default -> { low = last && len > 2 ? barrel(Direction.UP) : table.defaultBlockState(); on = k == 0 ? ware() : k == 1 ? candles(3) : r.shop == 3 ? cloth.rug.defaultBlockState() : ware(); }
            }
            r.put(i, 0, j, low);
            if (on != null) r.put(i, 1, j, on);
        }
        // whoever works there sits before it
        if (!green && r.kind != Kind.ELDER && r.kind != Kind.FAMILY) { int[] c = {i + in, from}; if (r.stands(c)) r.put(c[0], 0, c[1], stool()); }
        hearth = new int[]{i + in, from, i + 2 * in, from + len - 1};
        return true;
    }

    /** Where there is no room for as much as that: a whole rug on the free floor, one thing beside it, and the shelves over the stair filled. */
    private void nook() {
        int[] best = null;
        int most = 3;
        for (int[] c : r.cells()) for (int w = 2; w < 5 && c[0] + w <= r.wide; w++) for (int d = 2; d < 5 && c[1] + d <= r.deep; d++) {
            boolean ok = w * d > most && w * d < 13;
            for (int i = c[0]; i < c[0] + w && ok; i++) for (int j = c[1]; j < c[1] + d && ok; j++) ok = boards(i, j);
            if (ok) { most = w * d; best = new int[]{c[0], c[1], c[0] + w - 1, c[1] + d - 1}; }
        }
        if (best == null) return;
        for (int i = best[0]; i <= best[2]; i++) for (int j = best[1]; j <= best[3]; j++) r.put(i, 0, j, carpet());
        int beside = r.side() + r.side() - r.stair;
        Direction into = r.way(r.side() - r.stair, 0);
        for (int j = r.first + HEAD - 1; j > r.first; j--) {
            if (!r.bare(beside, j) || !r.fits(new int[]{beside, j})) continue;
            r.put(beside, 0, j, switch (r.kind) {
                case FAMILY -> facing(ModBlocks.TOY_BOX.get(), into);
                case SCHOLAR -> r.books(into, 0.8);
                case ELDER -> barrel(into);
                default -> ModBlocks.HOUSE_TABLE.get().defaultBlockState();
            });
            if (r.kind != Kind.FAMILY) r.put(beside, 1, j, keepsake());
            break;
        }
        for (int n = 1; n < HEAD && r.top(); n++) {
            int j = r.first + n;
            if (n == HEAD - 1 && r.free(r.stair, 1, j) && r.free(r.stair, 2, j) && !r.glass(r.stair, j)) r.put(r.stair, 2, j, ledge(into));
            for (int y = 1; y < HEAD - 1; y++) if (r.get(r.stair, y, j).getBlock() instanceof TrapDoorBlock) add(r.stair, y + 1, j, keepsake());
        }
    }

    /** What lies on the floor of a small room: moss among plants, else a cloth near the colour of the beds. */
    private Block carpet() { return r.storey() == 2 && r.kind == Kind.ELDER ? Blocks.MOSS_CARPET : WARM[List.of(CLOTHS).indexOf(cloth)]; }

    /** The floor before the heart of the room. */
    private int[] hearth;

    /** A rug before it, as wide as there is floor for, in the colour of the beds. */
    private void warm() {
        int in = r.side() - r.stair, j0 = hearth[1], j1 = hearth[3], far = hearth[0];
        while (Math.abs(far - hearth[0]) < 2) {
            boolean ok = true;
            for (int j = j0; j <= j1; j++) ok &= lies(far + in, j);
            if (!ok) break;
            far += in;
        }
        for (int i = hearth[0]; i != far + in; i += in) for (int j = j0; j <= j1; j++) if (lies(i, j)) r.put(i, 0, j, carpet());
    }

    /** How much free floor there is round the middle of this place. */
    private int bare(Spot s) {
        int n = 0, i = (s.i(0, 0) + s.i(s.wide - 1, 0)) / 2, j = (s.j(0, 0) + s.j(s.wide - 1, 0)) / 2;
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (lies(i + s.out[0] + a, j + s.out[1] + b)) n++;
        return n;
    }

    /** Single things for the corners that are still empty, and for wide gaps between the groups. */
    private void fill(int most) {
        for (int corner = 1; corner >= 0; corner--) for (int[] c : r.cells()) {
            int[] o = r.wall(c[0], c[1]);
            boolean in = (c[0] == 0 || c[0] == r.wide - 1) && (c[1] == 0 || c[1] == r.deep - 1);
            if (most <= 0 || o == null || in != (corner == 1) || r.steps(c[0], c[1]) || corner == 0 && !r.chance(0.25) || !r.free(c[0], 1, c[1]) || !r.fits(c)) continue;
            Direction from = r.way(o[0], o[1]);
            boolean glass = r.glass(c[0], c[1]);
            int kind = r.r.nextInt(glass ? 2 : 4);
            r.put(c[0], 0, c[1], kind == 0 ? jug(from) : kind == 1 ? ModBlocks.HOUSE_TABLE.get().defaultBlockState() : kind == 2 ? barrel(from) : Blocks.BOOKSHELF.defaultBlockState());
            if (kind > 0) r.put(c[0], 1, c[1], kind == 1 ? r.plant() : kind == 2 ? keepsake() : r.books(from, 0.7));
            if (kind == 3) add(c[0], 2, c[1], keepsake());
            most--;
        }
    }

    /**
     * What covers the walls between the groups, one way in all of the room. Where one need not walk: 0 boards at the foot of the wall and
     * posts at both ends; 1 boards as high as a chair is; 2 fields framed by posts; 3 boards and a long shelf over them; 4 boards under a row of pegs. Over
     * low things a shelf, and where one has to pass a shelf up under the beams. A wall of bare stone is boarded up to those.
     */
    private void dress(int how) {
        for (int[] o : STEPS) {
            int len = o[0] == 0 ? r.wide : r.deep, from = 0;
            for (int t = 0; t <= len; t++) {
                int i = o[0] == 0 ? t : o[0] > 0 ? 0 : r.wide - 1, j = o[0] != 0 ? t : o[1] > 0 ? 0 : r.deep - 1;
                if (t < len && r.free(i, 1, j) && r.free(i, 2, j) && !r.steps(i, j) && !r.pane(i - o[0], 1, j - o[1]) && !r.pane(i - o[0], 2, j - o[1])) continue;
                if (t - from > 1) stretch(how, o, from, t - from);
                from = t + 1;
            }
        }
    }

    private boolean stone(int[] c, int[] o) { BlockState s = r.get(c[0] - o[0], 1, c[1] - o[1]); return s != null && (s.is(Blocks.STONE_BRICKS) || s.is(Blocks.MOSSY_STONE_BRICKS) || s.is(Blocks.CRACKED_STONE_BRICKS) || s.is(Blocks.COBBLESTONE)); }

    private void stretch(int how, int[] o, int from, int n) {
        Direction into = r.way(o[0], o[1]);
        int[][] at = new int[n][];
        boolean[] foot = new boolean[n], low = new boolean[n];
        int feet = 0, lows = 0;
        for (int k = 0; k < n; k++) {
            at[k] = new int[]{o[0] == 0 ? from + k : o[0] > 0 ? 0 : r.wide - 1, o[0] != 0 ? from + k : o[1] > 0 ? 0 : r.deep - 1};
            BlockState on = r.get(at[k][0], 0, at[k][1]);
            low[k] = on.is(Blocks.BARREL) || on.is(Blocks.CHEST) || on.is(Blocks.BOOKSHELF) || on.is(Blocks.LOOM) || on.is(ModBlocks.TOY_BOX.get()) || on.is(ModBlocks.HOUSE_TABLE.get());
            if (low[k]) { lows++; continue; }
            if (!r.fits(at[k])) continue;
            r.put(at[k][0], 0, at[k][1], panel(into));
            foot[k] = true;
            feet++;
        }
        // boards in pieces are worse than none: up there it is one shelf, in the middle
        if (feet + lows < n) {
            int wide = Math.min(area < 45 ? 3 : 4, n - (n > 3 ? 2 : 0)), k0 = (n - wide) / 2;
            // on a long bare wall a cloth on either hand, flat on it and out of everybody's way
            if (n > 3) for (int k : new int[]{k0 - 1, k0 + wide}) add(at[k][0], 2, at[k][1], hanging(cloth.hanging, into));
            for (int k = k0; k < k0 + wide; k++) {
                int i = at[k][0], j = at[k][1];
                r.put(i, 2, j, ledge(into));
                if (k == k0 || k == k0 + wide - 1 || r.chance(0.4)) add(i, HEAD - 1, j, keepsake());
            }
            return;
        }
        boolean stone = stone(at[n / 2], o);
        for (int k = 0; k < n; k++) {
            int i = at[k][0], j = at[k][1];
            if (stone && foot[k]) { r.put(i, 1, j, panel(into)); r.put(i, 2, j, panel(into)); continue; }
            boolean end = n > 3 && (k == 0 || k == n - 1), post = foot[k] && (how == 0 && end || how == 2 && (end || k % 3 == 0));
            if (post) { r.put(i, 1, j, panel(into)); r.put(i, 2, j, panel(into)); }
            else if (low[k] || how == 3 && !end) { r.put(i, 1, j, ledge(into)); if (k % 2 == 0 || r.chance(0.4)) r.put(i, 2, j, keepsake()); }
            else if (how == 1) r.put(i, 1, j, panel(into));
            else if (how == 4) r.put(i, 1, j, facing(Blocks.TRIPWIRE_HOOK, into));
        }
    }

    // ------------------------------------------------------------------------------------------------ groups for any room

    /** A stove of tiles with a pipe up through the ceiling, wood on one side of it and a warm bench on the other, and a chair before it. */
    private boolean stove() {
        Spot s = blank(middle());
        if (s == null) return false;
        Stone of = STONES[r.r.nextInt(STONES.length)];
        int fire = s.wide > 2 ? 1 : r.r.nextInt(2), bench = s.wide > 2 ? 2 * r.r.nextInt(2) : 1 - fire;
        s.put(fire, 0, 0, lit(Blocks.FURNACE, s.into()));
        s.put(fire, 1, 0, of.whole());
        s.put(fire, 2, 0, of.wall());
        s.put(fire, 3, 0, of.wall());
        s.put(bench, 0, 0, facing(of.stairs(), s.into().getOpposite()));
        if (s.wide > 2) {
            s.put(2 - bench, 0, 0, lying(Blocks.SPRUCE_LOG, s.into()));
            s.put(2 - bench, 1, 0, lying(Blocks.STRIPPED_SPRUCE_LOG, s.into()));
        }
        // in a large room the chairs stand together elsewhere
        if (area < 60) {
            sit(s, fire, 2, seat(s.into()));
            int[] c = {s.i(1 - fire, 2), s.j(1 - fire, 2)};
            if (r.get(s.i(fire, 2), 0, s.j(fire, 2)).getBlock() instanceof StairBlock && r.fits(c)) { r.put(c[0], 0, c[1], ModBlocks.HOUSE_TABLE.get()); r.put(c[0], 1, c[1], candles(3)); }
        }
        front(s, 2);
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
            s.put(a, 0, 0, a == 0 ? r.books(s.into(), 0.7) : barrel(s.into()));
            if (s.glass(a)) s.put(a, 1, 0, r.plant());
        }
        if (s.wide > 2) curtains(s, 0, s.wide - 1);
        front(s, 2);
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
            s.put(2, 0, 0, chest(s.into()));
            shelf(s, 2, r.hat());
            return true;
        }
        s = find(2, 1, 1, Wall.BLANK, aside());
        if (s == null) return false;
        for (int y = 0; y < 2; y++) s.put(0, y, 0, barrel(s.into()));
        s.put(0, 2, 0, r.one(r.hat(), r.plant(), candles(2)));
        s.put(1, 0, 0, chest(s.into()));
        shelf(s, 1, keepsake());
        return true;
    }

    /** Water to wash with, a jug beside it and the soaps on a ledge. */
    private boolean washstand() {
        Spot s = find(2, 1, 1, Wall.BLANK, aside());
        if (s == null) return false;
        s.put(0, 0, 0, water(3));
        s.put(1, 0, 0, barrel(s.into()));
        s.put(1, 1, 0, r.vial());
        top(s, 0, 1);
        return true;
    }

    /** A bench with boards behind it and pegs over that, and a hat on its block. */
    private boolean cloaks() {
        Spot s = blank(aside());
        if (s == null) return false;
        int end = s.wide - 1;
        for (int a = 0; a < end; a++) {
            s.put(a, 0, 0, seat(s.into().getOpposite()));
            if (s.free(a, 1, 0)) s.put(a, 1, 0, panel(s.into()));
            add(s, a, 2, 0, facing(Blocks.TRIPWIRE_HOOK, s.into()));
        }
        s.put(end, 0, 0, barrel(Direction.UP));
        s.put(end, 1, 0, r.hat());
        return true;
    }

    /** The loom with a cloth begun, wool for it, a stool, and a shelf over it. */
    private boolean sewing() {
        Spot s = blank(middle());
        if (s == null) return false;
        int end = s.wide - 1;
        s.put(0, 0, 0, facing(Blocks.LOOM, s.into()));
        if (end > 1) { s.put(1, 0, 0, ModBlocks.HOUSE_TABLE.get()); s.put(1, 1, 0, candles(3)); }
        s.put(end, 0, 0, chest(s.into()));
        top(s, 0, end);
        sit(s, 0, 1, stool());
        front(s, 2);
        return true;
    }

    /** Cases of books up the wall, and a chair by a light to read them in. */
    private boolean books() {
        Spot s = blank(aside());
        if (s == null) return false;
        int end = s.wide - 1;
        for (int a = 0; a < end; a++) for (int y = 0; y < 2 + a; y++) s.put(a, y, 0, y == 1 ? r.books(s.into(), 0.7) : Blocks.BOOKSHELF.defaultBlockState());
        s.put(0, 2, 0, keepsake());
        s.put(end, 0, 0, seat(s.right(1)));
        shelf(s, end, candles(3));
        front(s, 2);
        return true;
    }

    /** Two chairs at a little table, by a window if there is one. */
    private boolean tea() {
        int laid = 0;
        for (int[] c : r.cells()) if (r.get(c[0], 0, c[1]).is(ModBlocks.HOUSE_TABLE.get())) laid++;
        Spot s = laid > 2 ? null : find(3, 1, 1, Wall.ANY, q -> (q.glass(1) ? 0 : 5) + q.off());
        if (s == null) return false;
        s.put(1, 0, 0, ModBlocks.HOUSE_TABLE.get());
        s.put(1, 1, 0, r.kind == Kind.FAMILY && r.storey() == 1 && look == 1 ? Blocks.CAKE.defaultBlockState() : candles(3));
        s.put(0, 0, 0, seat(s.right(-1)));
        s.put(2, 0, 0, seat(s.right(1)));
        if (s.glass(1)) curtains(s, 0, 2); else top(s, 0, 2);
        front(s, 2);
        return true;
    }

    /** Where somebody writes: a table with ink and a light, a case of books at one end, and a chair before it. */
    private boolean desk() {
        Spot s = r.spot(3, 2, 1, Wall.ANY, q -> (q.glass(1) ? 0 : 6) + (q.glass(0) ? 5 : 0) + q.off());
        if (s == null) return false;
        tables(s, ModBlocks.HOUSE_TABLE.get(), new int[]{1, 0}, new int[]{2, 0});
        s.put(1, 1, 0, inkwell());
        s.put(2, 1, 0, candles(3));
        for (int y = 0; y < (s.glass(0) ? 1 : 2); y++) s.put(0, y, 0, y == 0 ? Blocks.BOOKSHELF.defaultBlockState() : r.books(s.into(), 0.7));
        if (!s.glass(0)) s.put(0, 2, 0, keepsake());
        s.put(1, 0, 1, seat(s.into()));
        return true;
    }

    /** The stock that has no place in the shop, on a counter with ledges over it. */
    private boolean wares() {
        Spot s = blank(aside());
        if (s == null) return false;
        for (int a = 0; a < s.wide; a++) {
            s.put(a, 0, 0, a == 1 ? chest(s.into()) : barrel(s.into()));
            shelf(s, a, a == 1 ? candles(3) : r.kind == Kind.TRADER ? ware() : keepsake());
        }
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
        front(s, 2);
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
        add(s, 1, 2, 0, hanging(Blocks.LIGHT_BLUE_WALL_BANNER, s.into()));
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

    /** A ship: a planked hull that leans out at both ends, a mast with a yard and the sail right on it, and the sea before it. */
    private boolean ship() {
        Spot s = r.spot(5, 2, 2, Wall.ANY, middle());
        if (s == null) return false;
        for (int a = 0; a < 5; a++) {
            boolean end = a % 4 == 0;
            s.put(a, 0, 0, slab(wood.slab, SlabType.TOP));
            s.put(a, 0, 1, end ? under(wood.stairs, s.right(2 - a)) : wood.planks.defaultBlockState());
            for (int b = 2; b < 4; b++) s.put(a, 0, b, Blocks.BLUE_CARPET);
            if (end) add(s, a, 1, 1, seat(s.right(a - 2)));
            else { add(s, a, 2, 1, wood.fence.defaultBlockState()); add(s, a, 2, 2, hanging(Blocks.WHITE_WALL_BANNER, s.into())); }
        }
        for (int y = 1; y < HEAD; y += 2) add(s, 2, y, 1, wood.fence.defaultBlockState());
        add(s, 4, 2, 1, Blocks.LANTERN.defaultBlockState());
        s.ahead(2);
        return true;
    }

    // ------------------------------------------------------------------------------------------------ green things

    private BlockState flower() { return r.one(Blocks.FERN, Blocks.AZALEA, Blocks.FLOWERING_AZALEA, Blocks.RED_TULIP, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ALLIUM).defaultBlockState(); }

    /** How many windows the crown of a tree would be before. */
    private double shaded(Spot s) { int n = 0; for (int a = -1; a < 3; a++) for (int b = 0; b < 3; b++) if (r.room(s.i(a, b), s.j(a, b)) && r.glass(s.i(a, b), s.j(a, b))) n++; return 5 * n; }

    /** A little tree in a bed of moss, with flowers at its foot. */
    private boolean tree() {
        Spot s = r.spot(2, 2, 1, Wall.ANY, q -> -q.off() + shaded(q));
        if (s == null || shaded(s) > 8) return false;
        // the trunk in the corner, if there is one
        int t = r.room(s.i(-1, 0), s.j(-1, 0)) ? 1 : 0;
        Block log = r.one(Blocks.OAK_LOG, Blocks.BIRCH_LOG, Blocks.CHERRY_LOG), leaf = log == Blocks.OAK_LOG ? Blocks.FLOWERING_AZALEA_LEAVES : log == Blocks.BIRCH_LOG ? Blocks.AZALEA_LEAVES : Blocks.CHERRY_LEAVES;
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
            CropBlock crop = crops[(a / 2 + look) % 3];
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

    /** Pots in two tiers, the higher ones behind; in one where there is no room for that. */
    private boolean flowers() {
        Spot s = r.spot(3, 2, 1, Wall.BLANK, middle());
        if (s != null) {
            for (int a = 0; a < 3; a++) {
                s.put(a, 0, 0, wood.planks);
                s.put(a, 1, 0, wood.planks);
                s.put(a, 2, 0, r.plant());
                s.put(a, 0, 1, slab(wood.slab, SlabType.TOP));
                if (a != 1 || r.chance(0.5)) s.put(a, 1, 1, r.plant());
            }
            s.ahead(1);
            return true;
        }
        s = find(3, 1, 1, Wall.ANY, q -> (q.glass(1) ? 0 : 4) + q.off());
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
            if (r.wall(c[0], c[1]) == null || c[0] == r.stair || !r.chance(0.35) || !r.get(c[0], HEAD - 1, c[1]).is(Blocks.DARK_OAK_SLAB) || !r.free(c[0], 2, c[1]) || r.free(c[0], HEAD, c[1]) || r.pane(c[0] - r.wall(c[0], c[1])[0], 2, c[1] - r.wall(c[0], c[1])[1])) continue;
            boolean two = r.chance(0.5);
            // full grown: it never comes down any further
            BlockState end = Blocks.CAVE_VINES.defaultBlockState().setValue(GrowingPlantHeadBlock.AGE, GrowingPlantHeadBlock.MAX_AGE).setValue(CaveVines.BERRIES, true);
            r.put(c[0], HEAD - 1, c[1], two ? Blocks.CAVE_VINES_PLANT.defaultBlockState() : end);
            if (two) r.put(c[0], HEAD - 2, c[1], end);
            most--;
        }
    }

    // ------------------------------------------------------------------------------------------------ under the roof

    /** Stores in their order: casks lying in a rack two high between posts, or in one row under a window. */
    private boolean store() {
        Spot s = find(4, 1, 1, Wall.BLANK, middle());
        if (s == null) s = find(3, 1, 1, Wall.BLANK, middle());
        if (s == null) return wares();
        int end = s.wide - 1;
        for (int a = 0; a <= end; a++) for (int y = 0; y < 3; y++) {
            if (a == 0 || a == end) s.put(a, y, 0, y < 2 || s.free(a, 2, 0) ? wood.log : wood.planks);
            else if (y < 2) s.put(a, y, 0, barrel(s.into()));
            else s.put(a, y, 0, a == 1 ? jug(s.into()) : candles(3));
        }
        for (int a = 0; a <= end; a++) add(s, a, HEAD - 1, 0, slab(wood.slab, SlabType.TOP));
        return true;
    }

    /** Somebody comes up here to be alone: a bed of straw under a rug, books and a candle. */
    private boolean hideaway() {
        Spot s = r.spot(3, 2, 1, Wall.ANY, q -> (q.glass(1) ? 0 : 4) + q.off());
        if (s == null) return false;
        s.put(0, 0, 0, r.books(s.into(), 0.7));
        s.put(0, 1, 0, candles(3));
        s.put(2, 0, 0, Blocks.BOOKSHELF);
        s.put(2, 1, 0, r.vial());
        s.put(1, 0, 0, seat(s.into().getOpposite()));
        s.put(0, 0, 1, seat(s.right(-1)));
        s.put(2, 0, 1, seat(s.right(1)));
        s.put(1, 0, 1, cloth.rug);
        if (s.glass(1)) curtains(s, 0, 2);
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

    /** Cloth or paper hung up to dry side by side from one rail beside a beam, and the tub under it. */
    private void line() {
        if (Math.min(r.wide, r.deep) < 7) return;
        int j = (r.deep - 1) / 2 / 3 * 3 + 1;
        List<Integer> at = new ArrayList<>();
        for (int i = 1; i < r.wide - 1; i++) if (i != r.stair && i != r.side() && r.room(i, j + 1) && r.free(i, 2, j) && r.free(i, 2, j + 1)) at.add(i);
        if (at.size() < 3) return;
        for (int n = 0; n < at.size(); n++) {
            r.put(at.get(n), 2, j, wood.fence);
            if (n == 0 || n == at.size() - 1) r.put(at.get(n), HEAD - 1, j, wood.fence);
            r.put(at.get(n), 2, j + 1, hanging(r.shop == 1 || n % 3 == 1 ? Blocks.WHITE_WALL_BANNER : cloth.hanging, r.in));
        }
        int[] tub = {at.get(0), j};
        if (r.fits(tub)) r.put(tub[0], 0, tub[1], water(3));
    }
}
