package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Kind;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Piece;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Spot;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Wall;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

import java.util.ArrayList;
import java.util.List;

import static com.fimkov.witchsatelier.world.kalhn.KalhnRooms.*;

/** The upper floors of ordinary people: the bedroom, over it a room to play in or a winter garden, and the attic. */
final class KalhnUpstairs {
    private KalhnUpstairs() {}

    static void furnish(KalhnRooms r) {
        if (r.storey() == 1) bedroom(r); else if (r.storey() > 2 || r.kind == Kind.TRADER) attic(r); else if (r.kind == Kind.FAMILY) play(r); else garden(r);
    }

    /** A stand with a light by every bed, a corner to dress in, a place under a window to sit at, and the toys where there are children. */
    private static void bedroom(KalhnRooms r) {
        r.beams();
        for (int[] c : r.cells()) {
            BlockState s = r.get(c[0], 0, c[1]);
            if (!(s.getBlock() instanceof BedBlock) || s.getValue(BedBlock.PART) != BedPart.HEAD) continue;
            for (int[] d : STEPS) {
                int[] q = {c[0] + d[0], c[1] + d[1]};
                if (!r.room(q[0], q[1]) || r.wall(q[0], q[1]) == null || !r.fits(q)) continue;
                r.put(q[0], 0, q[1], barrel(s.getValue(BedBlock.FACING).getOpposite()));
                r.put(q[0], 1, q[1], r.chance(0.6) ? candles(1 + r.r.nextInt(2)) : r.plant());
                break;
            }
        }
        // in a large room a screen of shelves between the beds makes two nooks of it
        if (r.wide * r.deep >= 50) screen(r);
        dressing(r);
        if (r.kind == Kind.FAMILY) toys(r);
        window(r);
        r.rug();
    }

    private static void screen(KalhnRooms r) {
        List<int[]> beds = new ArrayList<>();
        for (int[] c : r.cells()) if (r.get(c[0], 0, c[1]).getBlock() instanceof BedBlock && r.get(c[0], 0, c[1]).getValue(BedBlock.PART) == BedPart.HEAD) beds.add(c);
        if (beds.size() < 2) return;
        // where a bed is near on either hand
        Spot s = r.spot(1, 2, 0, Wall.BLANK, q -> {
            double left = 9, right = 9;
            for (int[] b : beds) {
                int along = (b[0] - q.i(0, 0)) * (q.i(1, 0) - q.i(0, 0)) + (b[1] - q.j(0, 0)) * (q.j(1, 0) - q.j(0, 0));
                double d = Math.hypot(b[0] - q.i(0, 0), b[1] - q.j(0, 0));
                if (along < 0) left = Math.min(left, d); else if (along > 0) right = Math.min(right, d);
            }
            return left + right + Math.abs(left - right) / 2;
        });
        if (s == null) return;
        for (int y = 0; y < 2; y++) for (int b = 0; b < 2; b++) if (y == 0 || b == 0) s.put(0, y, b, Blocks.BOOKSHELF);
        s.put(0, 1, 1, r.plant());
        s.put(0, 2, 0, candles(2));
    }

    /** A press for the clothes, a chest, and a hat on its stand, all at one wall. */
    private static void dressing(KalhnRooms r) {
        Spot s = r.spot(3, 1, 1, Wall.BLANK, q -> q.off());
        if (s == null) s = r.spot(2, 1, 1, Wall.BLANK, q -> q.off());
        if (s == null) return;
        boolean turn = r.chance(0.5);
        int press = turn ? 0 : s.wide - 1, chest = turn ? 1 : s.wide - 2;
        for (int y = 0; y < 2; y++) s.put(press, y, 0, barrel(s.into()));
        s.put(press, 2, 0, r.pot());
        s.put(chest, 0, 0, facing(Blocks.CHEST, s.into()));
        if (s.wide > 2) { s.put(turn ? 2 : 0, 0, 0, barrel(Direction.UP)); s.put(turn ? 2 : 0, 1, 0, r.hat()); }
        s.ahead(1);
    }

    /** Where the children play: their box, a stool by it and the chest for the rest. */
    private static void toys(KalhnRooms r) {
        Spot s = r.spot(2, 1, 1, Wall.ANY, q -> q.off() + (q.glass(0) || q.glass(1) ? 0 : 2));
        if (s == null) return;
        s.put(0, 0, 0, facing(ModBlocks.TOY_BOX.get(), s.into()));
        s.put(1, 0, 0, stool());
        s.ahead(1);
    }

    /** Two chairs at a little table under a window, or a desk there for those who live alone. */
    private static void window(KalhnRooms r) {
        Spot s = r.spot(3, 1, 1, Wall.ANY, q -> (q.glass(1) ? 0 : 20) + q.off());
        if (s == null || !s.glass(1)) return;
        s.put(1, 0, 0, ModBlocks.HOUSE_TABLE.get());
        if (r.kind == Kind.FAMILY || r.chance(0.5)) {
            s.put(1, 1, 0, r.pot());
            s.put(0, 0, 0, chair(s.right(-1)));
            s.put(2, 0, 0, chair(s.right(1)));
            return;
        }
        s.put(1, 1, 0, inkwell());
        s.put(0, 0, 0, Blocks.BOOKSHELF);
        s.put(0, 1, 0, candles(2));
        s.put(2, 0, 0, chair(s.right(1)));
    }

    private static void play(KalhnRooms r) {
        r.beams();
        r.table(2, 2, true, n -> n % 2 == 0 ? r.plant() : candles(2));
        r.walls(0.4, r.wide + 2, (n, to) -> switch (n % 6) {
            case 0, 2, 3 -> new Piece(facing(ModBlocks.TOY_BOX.get(), to));
            case 1 -> new Piece(facing(Blocks.LOOM, to));
            case 4 -> new Piece(Blocks.BOOKSHELF.defaultBlockState(), r.plant());
            default -> new Piece(facing(Blocks.CHEST, to));
        });
        r.rug();
    }

    private static void garden(KalhnRooms r) {
        r.beams();
        r.table(2, 1, true, n -> n % 2 == 0 ? r.plant() : Blocks.FLOWER_POT.defaultBlockState());
        r.walls(0.6, 99, (n, to) -> switch (n % 5) {
            case 0, 3 -> new Piece(Blocks.MOSS_BLOCK.defaultBlockState(), r.one(Blocks.AZALEA, Blocks.FLOWERING_AZALEA, Blocks.FERN).defaultBlockState());
            case 1 -> new Piece(barrel(to), r.plant());
            case 2 -> new Piece(Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 1 + r.r.nextInt(6)));
            default -> new Piece(water(3));
        });
        r.dry(0.4);
    }

    /** Whatever there is no other place for. */
    private static void attic(KalhnRooms r) {
        r.beams();
        r.walls(0.6, 99, (n, to) -> store(r, n, to));
        r.dry(0.3);
    }

    private static Piece store(KalhnRooms r, int n, Direction to) {
        BlockState hay = lying(Blocks.HAY_BLOCK, to), log = lying(Blocks.STRIPPED_SPRUCE_LOG, to);
        return switch (n % 6) {
            case 0, 3 -> new Piece(barrel(to), barrel(r.chance(0.5) ? to : Direction.UP), r.chance(0.4) ? barrel(to) : null);
            case 1 -> new Piece(hay, r.chance(0.5) ? hay : null);
            case 2 -> new Piece(facing(Blocks.CHEST, to));
            case 4 -> new Piece(log, log);
            default -> new Piece(barrel(to), r.pot());
        };
    }
}
