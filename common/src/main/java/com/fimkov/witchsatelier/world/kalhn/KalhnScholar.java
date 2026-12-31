package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Piece;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import static com.fimkov.witchsatelier.world.kalhn.KalhnRooms.*;

/** Where scholars live: the ground floor full of books, the study over the bedroom, and the room under the roof from which the stars are watched. */
final class KalhnScholar {
    private KalhnScholar() {}

    static void furnish(KalhnRooms r) {
        if (r.storey() == 0) ground(r); else if (r.storey() == 2) study(r); else stars(r);
    }

    private static void ground(KalhnRooms r) {
        r.floor(r.one(Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS));
        r.beams();
        r.hearth(true);
        r.table(2, 1, true, n -> n % 2 == 0 ? inkwell() : candles(3));
        r.walls(0.5, r.wide + r.deep - 4, (n, to) -> piece(r, n, to));
        r.rug();
    }

    private static void study(KalhnRooms r) {
        r.beams();
        r.table(3, 1, true, n -> n % 2 == 0 ? inkwell() : candles(3));
        r.walls(0.5, r.wide + r.deep - 4, (n, to) -> piece(r, n, to));
        r.rug();
    }

    private static void stars(KalhnRooms r) {
        r.beams();
        r.table(2, 1, true, n -> n % 2 == 0 ? Blocks.LARGE_AMETHYST_BUD.defaultBlockState() : candles(3));
        r.walls(0.45, r.wide + r.deep - 4, (n, to) -> switch (n % 5) {
            case 0 -> new Piece(Blocks.AMETHYST_BLOCK.defaultBlockState(), Blocks.AMETHYST_CLUSTER.defaultBlockState());
            case 1, 3 -> new Piece(barrel(to), candles(1 + r.r.nextInt(4)));
            case 2 -> new Piece(Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
            default -> new Piece(Blocks.BOOKSHELF.defaultBlockState(), r.vial());
        });
        r.rug();
    }

    private static Piece piece(KalhnRooms r, int n, Direction to) {
        BlockState books = Blocks.BOOKSHELF.defaultBlockState();
        return switch (n % 6) {
            case 0, 2 -> new Piece(books, books, books);
            case 1 -> new Piece(barrel(to), r.vial(), board());
            case 3 -> new Piece(facing(Blocks.LECTERN, to));
            case 4 -> new Piece(Blocks.CARTOGRAPHY_TABLE.defaultBlockState(), candles(3));
            default -> new Piece(barrel(to), inkwell(), board());
        };
    }
}
