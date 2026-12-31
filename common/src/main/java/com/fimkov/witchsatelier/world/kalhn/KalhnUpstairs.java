package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Kind;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Piece;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

import static com.fimkov.witchsatelier.world.kalhn.KalhnRooms.*;

/** The upper floors of ordinary people: the bedroom, over it a room to play in or a winter garden, and the attic. */
final class KalhnUpstairs {
    private KalhnUpstairs() {}

    static void furnish(KalhnRooms r) {
        if (r.storey() == 1) bedroom(r); else if (r.storey() > 2 || r.kind == Kind.TRADER) attic(r); else if (r.kind == Kind.FAMILY) play(r); else garden(r);
    }

    /** A stand with a light by every bed, a chest, books, and the toys where there are children. */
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
        BlockState books = Blocks.BOOKSHELF.defaultBlockState();
        r.walls(0.4, r.wide, (n, to) -> n == 0 && r.kind == Kind.FAMILY ? new Piece(facing(ModBlocks.TOY_BOX.get(), to)) : switch (n % 4) {
            case 0 -> new Piece(books, books);
            case 1 -> new Piece(facing(Blocks.CHEST, to));
            // a press for the clothes
            case 2 -> new Piece(barrel(to), barrel(to));
            default -> new Piece(chair(to.getOpposite()));
        });
        r.rug();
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
