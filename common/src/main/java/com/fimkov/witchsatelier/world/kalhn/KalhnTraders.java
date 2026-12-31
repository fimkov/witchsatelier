package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.entity.TownTrades;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Piece;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;

import static com.fimkov.witchsatelier.world.kalhn.KalhnRooms.*;

/** The six shops of the traders, on the ground floor, and their workrooms over the bedroom. */
final class KalhnTraders {
    private KalhnTraders() {}

    static void furnish(KalhnRooms r) {
        boolean shop = r.storey() == 0;
        if (shop) r.floor(Blocks.SPRUCE_PLANKS);
        r.beams();
        if (shop) r.hearth(false);
        r.table(3, 3, false, n -> goods(r, n));
        r.walls(0.55, r.wide + r.deep - 3, (n, to) -> piece(r, n, to));
        if (r.shop == TownTrades.HERBS || r.shop == TownTrades.INKS) r.dry(0.5);
        r.rug();
    }

    private static BlockState goods(KalhnRooms r, int n) {
        return switch (r.shop) {
            case TownTrades.HATTER -> n % 2 == 0 ? r.hat() : Blocks.WHITE_CARPET.defaultBlockState();
            case TownTrades.BAKER -> n % 2 == 0 ? Blocks.CAKE.defaultBlockState() : Blocks.WHITE_CARPET.defaultBlockState();
            case TownTrades.HERBS -> n % 2 == 0 ? r.plant() : Blocks.FLOWER_POT.defaultBlockState();
            case TownTrades.INKS, TownTrades.STATIONER -> n % 2 == 0 ? r.vial() : inkwell();
            default -> n % 2 == 0 ? Blocks.MEDIUM_AMETHYST_BUD.defaultBlockState() : candles(2);
        };
    }

    private static Piece piece(KalhnRooms r, int n, Direction to) {
        BlockState books = Blocks.BOOKSHELF.defaultBlockState(), wood = lying(ModBlocks.SILVERWOOD_LOG.get(), to), hay = lying(Blocks.HAY_BLOCK, to);
        return switch (r.shop) {
            case TownTrades.STATIONER -> switch (n % 5) {
                case 0, 3 -> new Piece(books, books);
                case 1 -> new Piece(Blocks.CARTOGRAPHY_TABLE.defaultBlockState(), inkwell());
                case 2 -> new Piece(wood, wood);
                default -> new Piece(barrel(to), r.vial(), board());
            };
            case TownTrades.INKS -> switch (n % 5) {
                case 0 -> new Piece(water(3), null, board());
                case 1, 4 -> new Piece(barrel(to), r.vial(), board());
                case 2 -> new Piece(barrel(to), Blocks.POTTED_BLUE_ORCHID.defaultBlockState(), board());
                default -> new Piece(lit(Blocks.SMOKER, to), Blocks.BREWING_STAND.defaultBlockState());
            };
            case TownTrades.HATTER -> switch (n % 5) {
                case 0, 2 -> new Piece(barrel(to), r.hat());
                case 1 -> new Piece(barrel(to), r.wool(), r.wool());
                case 3 -> new Piece(facing(Blocks.LOOM, to));
                default -> new Piece(barrel(to), r.wool());
            };
            case TownTrades.BAKER -> switch (n % 5) {
                case 0, 3 -> new Piece(lit(Blocks.SMOKER, to), Blocks.BRICKS.defaultBlockState(), Blocks.BRICK_WALL.defaultBlockState());
                case 1 -> new Piece(hay, hay);
                case 2 -> new Piece(barrel(to), Blocks.CAKE.defaultBlockState(), board());
                default -> new Piece(barrel(to), barrel(to));
            };
            case TownTrades.HERBS -> switch (n % 5) {
                case 0 -> new Piece(Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 5));
                case 1, 3 -> new Piece(barrel(to), r.plant(), board());
                case 2 -> new Piece(Blocks.MOSS_BLOCK.defaultBlockState(), r.one(Blocks.RED_MUSHROOM, Blocks.BROWN_MUSHROOM, Blocks.FERN).defaultBlockState());
                default -> new Piece(barrel(to), Blocks.BREWING_STAND.defaultBlockState());
            };
            default -> switch (n % 6) {
                case 0 -> new Piece(Blocks.SMITHING_TABLE.defaultBlockState(), Blocks.SMALL_AMETHYST_BUD.defaultBlockState(), board());
                case 1 -> new Piece(lit(Blocks.BLAST_FURNACE, to), Blocks.LANTERN.defaultBlockState());
                case 2 -> new Piece(Blocks.CUT_COPPER.defaultBlockState(), Blocks.LIGHTNING_ROD.defaultBlockState());
                case 3 -> new Piece(ModBlocks.WASHING_BARREL.get().defaultBlockState());
                case 4 -> new Piece(barrel(to), r.vial(), board());
                default -> new Piece(Blocks.ANVIL.defaultBlockState().setValue(AnvilBlock.FACING, to.getClockWise()));
            };
        };
    }
}
