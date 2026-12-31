package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.block.SlateBoardBlock;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Kind;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Wall;
import com.fimkov.witchsatelier.world.kalhn.KalhnTown.H;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

import static com.fimkov.witchsatelier.world.kalhn.KalhnRooms.*;

/**
 * The manor of a teacher: below a long table with stools on both sides, the slate on the end wall, books; the stair at the other end,
 * where the door is, and over that the beds of the teacher and the pupils with a corner to sit in. Here a counts from the wall with
 * the slate to that with the stair, j from the wall with the door as everywhere.
 */
final class KalhnAtelier {
    private final KalhnRooms r;
    /** How long the room is, and the way from the slate to the class. */
    private final int long0;
    private final Direction on;

    private KalhnAtelier(KalhnRooms r) {
        this.r = r;
        long0 = r.wide;
        on = r.stair == 0 ? r.along.getOpposite() : r.along;
    }

    /** Whether this house will do for one: long enough, and the door in a long wall, clear of the stair. */
    static boolean will(H h) {
        int w = h.x1 - h.x0 - 1, d = h.z1 - h.z0 - 1, wide = h.side < 2 ? d : w, deep = h.side < 2 ? w : d;
        int at = Math.min(h.side < 2 ? h.door - h.z0 : h.door - h.x0, h.side < 2 ? h.z1 - h.door : h.x1 - h.door) - 1;
        return wide >= 10 && deep >= 7 && at > 0;
    }

    /** A house for a teacher from the beginning on: people look for their seats and beds in it before the others furnish theirs. */
    static KalhnRooms settle(KalhnTown town, H h) {
        KalhnRooms r = new KalhnRooms(town, h, true);
        r.stairs();
        r.furnish(Kind.TEACHER, 0);
        return r;
    }

    static void furnish(KalhnRooms r) {
        KalhnAtelier a = new KalhnAtelier(r);
        if (r.storey() == 0) a.hall(); else a.home();
    }

    private int i(int a) { return r.stair == 0 ? long0 - 1 - a : a; }

    private void put(int a, int y, int j, BlockState s) { r.put(i(a), y, j, s); }

    private void put(int a, int y, int j, Block b) { r.put(i(a), y, j, b.defaultBlockState()); }

    private void hall() {
        int mid = (r.deep - 1) / 2, end = Math.min(long0 - 5, 6);
        r.floor(Blocks.DARK_OAK_PLANKS);
        r.beams();
        // the slate, three wide and two high
        for (int k = 0; k < 3; k++) for (int y = 1; y < 3; y++) {
            // left as one looks at it from the class
            boolean low = k == 0, high = k == 2, flip = on.getClockWise() == r.in;
            put(0, y, mid - 1 + k, ModBlocks.SLATE_BOARD.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, on)
                    .setValue(SlateBoardBlock.LEFT, flip ? !high : !low).setValue(SlateBoardBlock.RIGHT, flip ? !low : !high).setValue(SlateBoardBlock.UP, y == 1).setValue(SlateBoardBlock.DOWN, y == 2));
        }
        List<int[]> seats = new ArrayList<>();
        for (int a = 3; a <= end; a++) for (int j = 0; j < 2; j++) {
            BlockState t = ModBlocks.ATELIER_TABLE.get().defaultBlockState();
            for (Direction q : WAYS) {
                int b = a + (q == on ? 1 : q == on.getOpposite() ? -1 : 0), c = j + (q == r.in ? 1 : q == r.in.getOpposite() ? -1 : 0);
                t = t.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(q), b >= 3 && b <= end && c >= 0 && c < 2);
            }
            put(a, 0, mid + j, t);
            int s = j == 0 ? mid - 1 : mid + 2;
            put(a, 0, s, stool());
            seats.add(new int[]{r.x(i(a), s), r.z(i(a), s), (int) (j == 0 ? r.in : r.in.getOpposite()).toYRot()});
        }
        // the lamps over the table, their light kept clear of the heads
        for (int a = 3; a <= end; a += end - 3) put(a, HEAD - 1, mid, lamp());
        // books and wares along both walls by the slate and at the other end; behind the stools there must be a way
        for (int j : new int[]{0, r.deep - 1}) for (int a = 0; a < long0 - 1; a++) {
            if (a > 1 && a <= end + 1 || !r.fits(new int[]{i(a), j}) || j == 0 && Math.abs(i(a) - r.door) < 2) continue;
            int[] out = {0, j == 0 ? 1 : -1};
            BlockState books = Blocks.BOOKSHELF.defaultBlockState();
            r.stand(i(a), j, out, a % 2 == 0 ? new Piece(books, books, books) : new Piece(barrel(Direction.UP), r.pot()));
        }
        r.town.ateliers.add(new KalhnTown.Atelier(r.h, new int[]{r.x(i(1), mid), r.z(i(1), mid)}, on.toYRot(), seats));
    }

    /** Upstairs a bed for the teacher and one for each pupil who lives here. */
    private void home() {
        r.beams();
        int[] f = {i(1) - i(0), 0};
        for (int[] b : new int[][]{{0, 0}, {0, 2}, {0, 4}, {4, 0}}) {
            r.bed(r.one(BEDS), i(b[0]), b[1], f);
            r.h.beds.add(new int[]{r.x(i(b[0]), b[1]), r.z(i(b[0]), b[1]), on.getStepX(), on.getStepZ(), STOREY});
        }
        for (int j : new int[]{1, 3}) { put(0, 0, j, barrel(Direction.UP)); put(0, 1, j, j == 1 ? candles(2) : r.pot()); }
        for (int a = 2; a < 5; a++) for (int j = 1; j < 4; j++) put(a, 0, j, Blocks.RED_CARPET);
        // and a corner to sit in of an evening: a fire, a chair before it, and a desk
        KalhnRooms.Spot s = r.spot(3, 1, 1, Wall.BLANK, q -> q.across() ? q.off() : 9);
        if (s != null) {
            for (int a = 0; a < 3; a++) {
                s.put(a, 0, 0, a == 1 ? Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, s.into()) : Blocks.BRICKS.defaultBlockState());
                s.put(a, -1, 0, Blocks.STONE_BRICKS);
                s.put(a, 1, 0, a == 1 ? AIR : Blocks.BRICKS.defaultBlockState());
                s.put(a, 2, 0, Blocks.BRICKS);
                s.put(a, 3, 0, a == 1 ? Blocks.BRICKS.defaultBlockState() : a == 0 ? candles(3) : Blocks.POTTED_BLUE_ORCHID.defaultBlockState());
            }
            s.ahead(1);
            int[] c = {s.i(1, 2), s.j(1, 2)}, d = {s.i(2, 2), s.j(2, 2)};
            if (r.fits(c, d)) {
                r.put(c[0], 0, c[1], chair(s.into()));
                r.put(d[0], 0, d[1], ModBlocks.HOUSE_TABLE.get());
                r.put(d[0], 1, d[1], inkwell());
            }
        }
        r.walls(0.45, 6, (n, to) -> n % 3 == 0 ? new Piece(facing(Blocks.CHEST, to)) : n % 3 == 1 ? new Piece(Blocks.BOOKSHELF.defaultBlockState(), Blocks.BOOKSHELF.defaultBlockState()) : new Piece(barrel(to), Blocks.POTTED_FERN.defaultBlockState()));
    }
}
