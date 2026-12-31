package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Kind;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Piece;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import static com.fimkov.witchsatelier.world.kalhn.KalhnRooms.*;

/** The ground floor of families and of old people: where they cook, eat and sit by the fire. */
final class KalhnFamily {
    private KalhnFamily() {}

    static void furnish(KalhnRooms r) {
        boolean old = r.kind == Kind.ELDER;
        r.floor(r.one(Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS));
        r.beams();
        r.hearth(old);
        r.table(r.wide * r.deep >= 63 ? 3 : 2, old ? 1 : 3, true, n -> n % 3 == 0 ? candles(3) : n % 3 == 1 ? old ? r.plant() : Blocks.CAKE.defaultBlockState() : Blocks.FLOWER_POT.defaultBlockState());
        r.walls(0.5, r.wide + r.deep - 4, (n, to) -> old ? elder(r, n, to) : family(r, n, to));
        r.dry(old ? 0.5 : 0.25);
        r.rug();
    }

    private static Piece family(KalhnRooms r, int n, Direction to) {
        return switch (n % 7) {
            case 0 -> new Piece(lit(Blocks.SMOKER, to), r.pot());
            case 1 -> new Piece(water(3), null, board());
            case 2 -> new Piece(barrel(to), r.plant(), board());
            case 3 -> new Piece(facing(ModBlocks.TOY_BOX.get(), to));
            case 4 -> new Piece(barrel(to), barrel(to));
            case 5 -> new Piece(facing(Blocks.CHEST, to));
            default -> new Piece(Blocks.CRAFTING_TABLE.defaultBlockState(), r.pot(), board());
        };
    }

    private static Piece elder(KalhnRooms r, int n, Direction to) {
        BlockState books = Blocks.BOOKSHELF.defaultBlockState();
        return switch (n % 6) {
            case 0, 3 -> new Piece(books, books);
            case 1 -> new Piece(barrel(to), r.plant(), board());
            case 2 -> new Piece(facing(Blocks.SMOKER, to), r.pot());
            case 4 -> new Piece(water(2));
            default -> new Piece(facing(Blocks.LOOM, to));
        };
    }
}
