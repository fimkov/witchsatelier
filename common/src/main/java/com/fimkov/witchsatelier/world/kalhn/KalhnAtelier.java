package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.world.kalhn.KalhnTown.Atelier;
import com.fimkov.witchsatelier.world.kalhn.KalhnTown.H;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

import java.util.ArrayList;
import java.util.List;

/** The manors of the teachers of Kalhn. */
final class KalhnAtelier extends KalhnPart {
    KalhnAtelier(KalhnTown town) { super(town); }

    private static final Block[] BEDS = {Blocks.WHITE_BED, Blocks.LIGHT_BLUE_BED, Blocks.CYAN_BED, Blocks.GREEN_BED, Blocks.BROWN_BED, Blocks.PURPLE_BED, Blocks.YELLOW_BED, Blocks.RED_BED};

    /**
     * A manor of a teacher, if this house will do for one: below a long table with stools on both sides, the slate on the end
     * wall, a hearth and books; a stair along the other end, and the beds upstairs.
     */
    boolean atelier(H h) {
        int w = h.x1 - h.x0 - 1, d = h.z1 - h.z0 - 1, y = h.floor + 1;
        boolean x = w > d;
        int L = Math.max(w, d), S = Math.min(w, d), at = x ? h.doorX - h.x0 - 1 : h.doorZ - h.z0 - 1;
        // the door is in a long wall, clear of the stair
        if (L < 9 || S < 6 || h.top - h.floor < 8 || (h.side < 2) == x) return false;
        for (Atelier o : town.ateliers) if (Math.hypot(o.h().x0 - h.x0, o.h().z0 - h.z0) < 14) return false;
        boolean turn = at < L / 2;
        class In {
            int px(int i, int j) { return x ? h.x0 + 1 + (turn ? L - 1 - i : i) : h.x0 + 1 + j; }
            int pz(int i, int j) { return x ? h.z0 + 1 + j : h.z0 + 1 + (turn ? L - 1 - i : i); }
            void put(int i, int up, int j, BlockState s) { set(px(i, j), y + up, pz(i, j), s); }
            boolean free(int i, int up, int j) { return open(px(i, j), y + up, pz(i, j)); }
        }
        In in = new In();
        int door = turn ? L - 1 - at : at;
        // door is now in the half away from the slate, 1 or more off the stair
        if (door >= L - 1) return false;
        Direction on = x ? (turn ? Direction.WEST : Direction.EAST) : turn ? Direction.NORTH : Direction.SOUTH, over = x ? Direction.SOUTH : Direction.EAST;
        boolean near = h.side == (x ? 3 : 1);
        for (int i = 0; i < L; i++) for (int j = 0; j < S; j++) for (int up = 0; up < 7; up++) if (up != 3) in.put(i, up, j, AIR);
        for (int i = 0; i < L; i++) for (int j = 0; j < S; j++) in.put(i, -1, j, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        // the slate, three wide and two high
        var slate = com.fimkov.witchsatelier.registry.ModBlocks.SLATE_BOARD.get();
        for (int k = 0; k < 3; k++) for (int up = 1; up < 3; up++) {
            var s = slate.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, on);
            // left as one looks at it from the class
            boolean low = k == 0, high = k == 2, flip = on.getClockWise() == over;
            s = s.setValue(com.fimkov.witchsatelier.block.SlateBoardBlock.LEFT, flip ? !high : !low).setValue(com.fimkov.witchsatelier.block.SlateBoardBlock.RIGHT, flip ? !low : !high)
                    .setValue(com.fimkov.witchsatelier.block.SlateBoardBlock.UP, up == 1).setValue(com.fimkov.witchsatelier.block.SlateBoardBlock.DOWN, up == 2);
            in.put(0, up, 1 + k + (S > 6 ? 1 : 0), s);
        }
        int mid = 2 + (S > 6 ? 1 : 0);
        List<int[]> seats = new ArrayList<>();
        var table = com.fimkov.witchsatelier.registry.ModBlocks.ATELIER_TABLE.get().defaultBlockState();
        for (int i = 3; i < 6; i++) for (int j = 0; j < 2; j++) {
            BlockState t = table;
            for (Direction q : WAYS) {
                int a = i + (q == on ? 1 : q == on.getOpposite() ? -1 : 0), c = j + (q == over ? 1 : q == over.getOpposite() ? -1 : 0);
                t = t.setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(q), a >= 3 && a < 6 && c >= 0 && c < 2);
            }
            in.put(i, 0, mid + j, t);
            int s = j == 0 ? mid - 1 : mid + 2;
            in.put(i, 0, s, com.fimkov.witchsatelier.registry.ModBlocks.STOOL.get().defaultBlockState());
            seats.add(new int[]{in.px(i, s), in.pz(i, s), (int) (j == 0 ? over : over.getOpposite()).toYRot()});
        }
        // the lamp over the table, its light kept clear of the heads
        for (int k = 0; k < 2; k++) in.put(3 + 2 * k, 2, mid, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        // books, hearth and wares along both walls, where neither the door nor a window is
        for (int side = 0; side < 2; side++) for (int i = 0; i < L - 1; i++) {
            int j = side == 0 ? 0 : S - 1;
            Direction out = side == 0 ? over : over.getOpposite();
            if ((side == 0) == near && Math.abs(i - door) < 2 || j == mid - 1 || j == mid + 2 || (side == 0 ? mid - 1 : S - mid - 3) < 1) continue;
            // behind the stools there must be a way
            if (i > 1 && i < 7) continue;
            in.put(i, 0, j, i % 2 == 0 ? Blocks.BOOKSHELF.defaultBlockState() : Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
            in.put(i, 1, j, i % 2 == 0 ? Blocks.BOOKSHELF.defaultBlockState() : new KalhnCourts(town).ware());
        }
        // the stair up along the far end, and a rail round the opening
        for (int n = 0; n < 4; n++) {
            in.put(L - 1, n, 1 + n, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, over));
            for (int up = 0; up < n; up++) in.put(L - 1, up, 1 + n, up == n - 1 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : Blocks.BOOKSHELF.defaultBlockState());
            if (n < 3) in.put(L - 1, 3, 1 + n, AIR);
            in.put(L - 2, 4, 1 + n, n == 3 ? AIR : Blocks.SPRUCE_FENCE.defaultBlockState());
        }
        for (int n = 0; n < 3; n++) {
            boolean more = n < 2;
            in.put(L - 2, 4, 1 + n, Blocks.SPRUCE_FENCE.defaultBlockState().setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(over), more).setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(over.getOpposite()), n > 0));
        }
        // upstairs a bed for the teacher and one for each pupil who lives here
        int[][] beds = {{0, 0}, {0, 2}, {0, 4}, {4, 0}};
        for (int[] b : beds) {
            BlockState s = one(BEDS).defaultBlockState().setValue(BedBlock.FACING, on.getOpposite());
            in.put(b[0], 4, b[1], s.setValue(BedBlock.PART, BedPart.HEAD));
            in.put(b[0] + 1, 4, b[1], s.setValue(BedBlock.PART, BedPart.FOOT));
            h.beds.add(new int[]{in.px(b[0], b[1]), in.pz(b[0], b[1]), on.getStepX(), on.getStepZ(), 4});
        }
        for (int j : new int[]{1, 3}) { in.put(0, 4, j, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP)); in.put(0, 5, j, j == 1 ? Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true) : new KalhnCourts(town).ware()); }
        in.put(4, 4, S - 1, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, over.getOpposite()));
        in.put(3, 6, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        for (int i = 2; i < 5; i++) for (int j = 1; j < 4; j++) in.put(i, 4, j, Blocks.RED_CARPET.defaultBlockState());
        // and a corner to sit in of an evening: a fire, a chair before it, books and a desk
        int fire = -1, least = 9;
        boolean[] glazed = new boolean[L];
        for (int i = 0; i < L; i++) glazed[i] = get(in.px(i, S), y + 5, in.pz(i, S)).getBlock() instanceof IronBarsBlock;
        for (int i = 4; i <= L - 4; i++) {
            int n = (glazed[i - 1] ? 1 : 0) + (glazed[i + 1] ? 1 : 0);
            if (!glazed[i] && n < least) { least = n; fire = i; }
        }
        var desk = com.fimkov.witchsatelier.registry.ModBlocks.HOUSE_TABLE.get().defaultBlockState();
        if (fire > 0) {
            for (int q = -1; q < 2; q++) {
                in.put(fire + q, 4, S - 1, q == 0 ? Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, over.getOpposite()) : Blocks.BRICKS.defaultBlockState());
                in.put(fire + q, 3, S - 1, Blocks.STONE_BRICKS.defaultBlockState());
                // low under a window
                if (glazed[fire + q]) { in.put(fire + q, 5, S - 1, Blocks.POTTED_FERN.defaultBlockState()); continue; }
                in.put(fire + q, 5, S - 1, Blocks.BRICKS.defaultBlockState());
                in.put(fire + q, 6, S - 1, q == 0 ? Blocks.BRICKS.defaultBlockState() : q < 0 ? Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true) : Blocks.POTTED_BLUE_ORCHID.defaultBlockState());
            }
            in.put(fire, 4, S - 3, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, over.getOpposite()));
            in.put(fire + 1, 4, S - 3, desk);
            in.put(fire + 1, 5, S - 3, com.fimkov.witchsatelier.registry.ModBlocks.INKWELL.get().defaultBlockState());
        }
        for (int i = 6; i < L - 2; i++) {
            if (get(in.px(i, 0), y + 4, in.pz(i, 0)).getBlock() instanceof BedBlock) continue;
            boolean glass = get(in.px(i, -1), y + 5, in.pz(i, -1)).getBlock() instanceof IronBarsBlock;
            in.put(i, 4, 0, i % 2 == 0 ? Blocks.BOOKSHELF.defaultBlockState() : Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, over));
            in.put(i, 5, 0, glass || i % 2 == 1 ? Blocks.POTTED_FERN.defaultBlockState() : Blocks.BOOKSHELF.defaultBlockState());
        }
        if (h.top - h.floor >= 12) { in.put(L - 2, 4, 1, AIR); town.manors.add(new KalhnRooms(town, h, over, on, L, S)); }
        town.ateliers.add(new Atelier(h, new int[]{in.px(1, mid), in.pz(1, mid)}, on.toYRot(), seats));
        return true;
    }
}
