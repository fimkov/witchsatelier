package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.block.HatBlock;
import com.fimkov.witchsatelier.block.HerbBundleBlock;
import com.fimkov.witchsatelier.block.InkVialBlock;
import com.fimkov.witchsatelier.entity.TownTrades;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The inside of one house of Kalhn. First come the beds, and a stair where the house is large enough to sleep upstairs; once it
 * is known who lives there ({@link KalhnFolk}) the rooms are furnished for them. Nothing is put where it would cut off a bed,
 * the stair or any corner of the room from the door.
 * Places are counted from the wall with the door: i along it, j away from it.
 */
final class KalhnRooms {
    enum Kind { FAMILY, ELDER, SCHOLAR, TRADER }

    /** What the floors over the bedrooms are for. */
    private enum Room { PLAY, GARDEN, STUDY, STARS, SHOP, STORE }

    private static final Direction[] WAYS = {Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};
    private static final Block[] BEDS = {Blocks.WHITE_BED, Blocks.LIGHT_BLUE_BED, Blocks.CYAN_BED, Blocks.GREEN_BED, Blocks.BROWN_BED, Blocks.PURPLE_BED, Blocks.YELLOW_BED, Blocks.RED_BED};
    private static final Block[] RUGS = {Blocks.BROWN_CARPET, Blocks.GREEN_CARPET, Blocks.LIGHT_GRAY_CARPET, Blocks.RED_CARPET, Blocks.GRAY_CARPET};
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final KalhnTown town;
    final KalhnTown.H h;
    private final Random r;
    private final Direction in, along;
    /** How wide and how deep the room is, where the door is, the column of the stair (or -1) and its lowest step. */
    final int wide, deep, door, stair, first;
    /** How many stairs lead up, one over the other. */
    final int flights;
    /** What the storey worked on is for, if it is one of the upper ones. */
    private Room loft;
    /** Which storey is worked on, in blocks over the ground floor. */
    private int up;
    private final List<int[]> keep = new ArrayList<>();
    Kind kind;
    int shop;

    KalhnRooms(KalhnTown town, KalhnTown.H h) {
        this.town = town;
        this.h = h;
        r = new Random(h.x0 * 31L + h.z0 * 1009L + 5);
        in = WAYS[h.side].getOpposite();
        along = in.getClockWise();
        boolean x = in.getAxis() == Direction.Axis.X;
        int w = h.x1 - h.x0 - 1, d = h.z1 - h.z0 - 1;
        wide = x ? d : w;
        deep = x ? w : d;
        door = x ? along.getStepZ() > 0 ? h.doorZ - h.z0 - 1 : h.z1 - 1 - h.doorZ : along.getStepX() > 0 ? h.doorX - h.x0 - 1 : h.x1 - 1 - h.doorX;
        boolean large = wide >= 5 && deep >= 5 && h.top - h.floor >= 8;
        stair = !large ? -1 : door < wide / 2 ? wide - 1 : 0;
        first = deep > 5 ? 1 : 0;
        flights = stair < 0 ? 0 : (h.top - h.floor) / 4 - 1;
    }

    /** The upper floors of a manor, whose stair goes along the wall across from the slate. */
    KalhnRooms(KalhnTown town, KalhnTown.H h, Direction in, Direction along, int wide, int deep) {
        this.town = town;
        this.h = h;
        this.in = in;
        this.along = along;
        this.wide = wide;
        this.deep = deep;
        r = new Random(h.x0 * 31L + h.z0 * 1009L + 5);
        door = 0;
        stair = wide - 1;
        first = 1;
        flights = (h.top - h.floor) / 4 - 1;
        for (int k = 1; k < flights; k++) flight(k);
        loft(Kind.SCHOLAR, 0);
    }

    // ------------------------------------------------------------------------------------------------ the grid

    int x(int i, int j) { Direction a = in.getAxis() == Direction.Axis.X ? in : along; return a.getStepX() > 0 ? h.x0 + 1 + (a == in ? j : i) : h.x1 - 1 - (a == in ? j : i); }

    int z(int i, int j) { Direction a = in.getAxis() == Direction.Axis.Z ? in : along; return a.getStepZ() > 0 ? h.z0 + 1 + (a == in ? j : i) : h.z1 - 1 - (a == in ? j : i); }

    private void put(int i, int y, int j, BlockState s) { town.set(x(i, j), h.floor + 1 + up + y, z(i, j), s); }

    private void put(int i, int y, int j, Block b) { put(i, y, j, b.defaultBlockState()); }

    private BlockState get(int i, int y, int j) { return town.get(x(i, j), h.floor + 1 + up + y, z(i, j)); }

    private boolean free(int i, int y, int j) { BlockState s = get(i, y, j); return s == null || s.isAir(); }

    private boolean room(int i, int j) { return i >= 0 && j >= 0 && i < wide && j < deep; }

    private Direction way(int di, int dj) { return di > 0 ? along : di < 0 ? along.getOpposite() : dj > 0 ? in : in.getOpposite(); }

    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** From the wall this place stands at into the room, or null. */
    private int[] wall(int i, int j) { return j == deep - 1 ? new int[]{0, -1} : i == 0 ? new int[]{1, 0} : i == wide - 1 ? new int[]{-1, 0} : j == 0 ? new int[]{0, 1} : null; }

    private boolean glass(int i, int j, int[] out) { return get(i - out[0], 1, j - out[1]).getBlock() instanceof IronBarsBlock; }

    private int side() { return stair == 0 ? 1 : wide - 2; }

    private boolean chance(double p) { return r.nextDouble() < p; }

    @SafeVarargs
    private final <T> T one(T... of) { return of[r.nextInt(of.length)]; }

    private boolean kept(int i, int j) {
        if (up == 0 && i == door && j < 2) return true;
        for (int[] k : keep) if (k[0] == i && k[1] == j && k[2] == up) return true;
        return false;
    }

    /** One can stand here: nothing in the way up to the head, and not over the stairwell. */
    private boolean clear(int i, int j) { return free(i, 0, j) && free(i, 1, j) && !(up > 0 && i == stair && j >= first && j < first + 3); }

    /** How many free places of this storey cannot be reached; many, if a bed or the stair cannot. */
    private int lost() {
        boolean[][] seen = new boolean[wide][deep];
        List<int[]> q = new ArrayList<>();
        int[] from = up == 0 ? new int[]{door, 0} : new int[]{stair, first + 4};
        q.add(from);
        seen[from[0]][from[1]] = true;
        for (int n = 0; n < q.size(); n++) for (int[] s : STEPS) {
            int i = q.get(n)[0] + s[0], j = q.get(n)[1] + s[1];
            if (room(i, j) && clear(i, j) && !seen[i][j]) { seen[i][j] = true; q.add(new int[]{i, j}); }
        }
        int out = 0;
        for (int i = 0; i < wide; i++) for (int j = 0; j < deep; j++) if (clear(i, j) && !seen[i][j]) out++;
        if (up < flights * 4 && !seen[side()][first]) out += 100;
        for (int i = 0; i < wide; i++) for (int j = 0; j < deep; j++) {
            if (!(get(i, 0, j).getBlock() instanceof BedBlock) || get(i, 0, j).getValue(BedBlock.PART) != BedPart.HEAD) continue;
            Direction foot = get(i, 0, j).getValue(BedBlock.FACING).getOpposite();
            boolean ok = false;
            for (int[] f : STEPS) if (way(f[0], f[1]) == foot) for (int[] s : STEPS) for (int k = 0; k < 2; k++) {
                int a = i + f[0] * k + s[0], b = j + f[1] * k + s[1];
                // near enough to the pillow to lie down
                ok |= room(a, b) && seen[a][b] && Math.hypot(a - i, b - j) < 1.5;
            }
            if (!ok) out += 100;
        }
        return out;
    }

    /** Puts these on the floor, if every one of the places is free and all can still get everywhere. */
    private boolean fits(int[]... at) {
        for (int[] c : at) if (!room(c[0], c[1]) || !free(c[0], 0, c[1]) || kept(c[0], c[1])) return false;
        int before = lost();
        for (int[] c : at) put(c[0], 0, c[1], Blocks.BARREL);
        boolean ok = lost() <= before;
        for (int[] c : at) put(c[0], 0, c[1], AIR);
        return ok;
    }

    private List<int[]> cells() {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < wide; i++) for (int j = 0; j < deep; j++) out.add(new int[]{i, j});
        return out;
    }

    // ------------------------------------------------------------------------------------------------ beds and stairs

    /** The stair and the beds; what else is to stand there depends on who moves in. */
    void lodge() {
        if (wide < 2 || deep < 2) return;
        for (int k = 0; k < flights; k++) flight(k);
        if (first > 0 && stair >= 0) { put(stair, 0, 0, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP)); put(stair, 1, 0, Blocks.POTTED_FERN); }
        up = stair < 0 ? 0 : 4;
        int area = wide * deep, want = area <= 6 ? 1 : area <= 12 ? 2 : area <= 20 ? 3 : 4;
        List<int[]> all = cells();
        Collections.shuffle(all, r);
        Block bed = one(BEDS);
        // the head to a wall, the length along one too, if there is room for that
        for (int pass = 0; pass < 2; pass++) for (int[] c : all) for (int[] f : STEPS) {
            if (h.beds.size() >= want) break;
            int i = c[0], j = c[1], a = i + f[0], b = j + f[1];
            boolean head = !room(i - f[0], j - f[1]), by = !room(i + f[1], j + f[0]) || !room(i - f[1], j - f[0]);
            if (!head || pass == 0 && !by || !fits(new int[]{i, j}, new int[]{a, b})) continue;
            BlockState s = bed.defaultBlockState().setValue(BedBlock.FACING, way(-f[0], -f[1]));
            put(i, 0, j, s.setValue(BedBlock.PART, BedPart.HEAD));
            put(a, 0, b, s.setValue(BedBlock.PART, BedPart.FOOT));
            if (lost() >= 100) { put(i, 0, j, AIR); put(a, 0, b, AIR); continue; }
            Direction q = way(f[0], f[1]);
            h.beds.add(new int[]{x(i, j), z(i, j), q.getStepX(), q.getStepZ(), up});
            if (chance(0.3)) bed = one(BEDS);
        }
        up = 0;
    }

    /** The stair from this storey to the next. Each stands over the one below, so that one walks round by the rail to go on. */
    private void flight(int k) {
        int s = stair, g = side();
        up = 4 * k;
        for (int n = 0; n < 4; n++) {
            put(s, n, first + n, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, in));
            if (k == 0) for (int y = 0; y < n; y++) put(s, y, first + n, y == n - 1 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : n == 3 ? barrel(way(g - s, 0)) : Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
            if (n == 3) continue;
            put(s, 3, first + n, AIR);
            // the rail leaves the foot of the next stair open
            if (n > 0 || k == flights - 1) put(g, 4, first + n, Blocks.SPRUCE_FENCE);
        }
        up += 4;
        for (int n = 0; n < 5; n++) keep.add(new int[]{s, first + n, up});
        keep.add(new int[]{g, first + 3, up});
        keep.add(new int[]{g, first, up});
        up = 0;
    }

    // ------------------------------------------------------------------------------------------------ furniture

    /** A piece at a wall: what stands on the floor, what is on it, and what is on the wall above; the last two may be null. */
    private record Piece(BlockState low, BlockState on, BlockState high) {}

    private static BlockState facing(Block b, Direction to) { return b.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, to); }

    private static BlockState barrel(Direction to) { return Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, to); }

    private static BlockState board() { return Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP); }

    private static BlockState candles(int n) { return Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, n).setValue(CandleBlock.LIT, true); }

    /** A chair whose back is toward {@code back}. */
    private static BlockState chair(Direction back) { return Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, back); }

    private BlockState vial() { return ModBlocks.INK_VIAL.get().defaultBlockState().setValue(InkVialBlock.FILL, 1 + r.nextInt(3)).setValue(InkVialBlock.INK, one(InkVialBlock.INK.getPossibleValues().toArray(new InkType[0]))); }

    private BlockState hat() { return ModBlocks.HAT_BLOCK.get().defaultBlockState().setValue(HatBlock.KIND, r.nextInt(3)); }

    private BlockState herbs() { return ModBlocks.HERB_BUNDLE.get().defaultBlockState().setValue(HerbBundleBlock.KIND, r.nextInt(4)); }

    private BlockState plant() { return one(Blocks.POTTED_FERN, Blocks.POTTED_BLUE_ORCHID, Blocks.POTTED_RED_TULIP, Blocks.POTTED_AZALEA, Blocks.POTTED_CORNFLOWER, Blocks.POTTED_ALLIUM, Blocks.POTTED_OXEYE_DAISY).defaultBlockState(); }

    private BlockState wool() { return one(Blocks.CYAN_WOOL, Blocks.BROWN_WOOL, Blocks.PURPLE_WOOL, Blocks.WHITE_WOOL, Blocks.GREEN_WOOL, Blocks.LIGHT_GRAY_WOOL).defaultBlockState(); }

    private BlockState pot() { return one(Blocks.FLOWER_POT.defaultBlockState(), plant(), candles(1 + r.nextInt(3)), plant()); }

    /** What stands along the walls of the ground floor, one after the other. */
    private Piece piece(int n, Direction to) {
        BlockState barrel = barrel(to), books = Blocks.BOOKSHELF.defaultBlockState();
        if (loft != null && loft != Room.SHOP) return switch (loft) {
            case PLAY -> switch (n % 6) {
                case 0, 3 -> new Piece(facing(ModBlocks.TOY_BOX.get(), to), null, null);
                case 1 -> new Piece(facing(Blocks.LOOM, to), null, null);
                case 2 -> new Piece(wool(), chance(0.5) ? wool() : null, null);
                case 4 -> new Piece(books, plant(), null);
                default -> new Piece(facing(Blocks.CHEST, to), null, null);
            };
            case GARDEN -> switch (n % 5) {
                case 0, 3 -> new Piece(Blocks.MOSS_BLOCK.defaultBlockState(), one(Blocks.AZALEA, Blocks.FLOWERING_AZALEA, Blocks.FERN).defaultBlockState(), null);
                case 1 -> new Piece(barrel, plant(), null);
                case 2 -> new Piece(Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 1 + r.nextInt(6)), null, null);
                default -> new Piece(Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), null, null);
            };
            case STUDY -> switch (n % 6) {
                case 0, 1, 3 -> new Piece(books, books, books);
                case 2 -> new Piece(facing(Blocks.LECTERN, to), null, null);
                case 4 -> new Piece(Blocks.CARTOGRAPHY_TABLE.defaultBlockState(), candles(2), null);
                default -> new Piece(barrel, vial(), board());
            };
            case STARS -> switch (n % 5) {
                case 0 -> new Piece(Blocks.AMETHYST_BLOCK.defaultBlockState(), Blocks.AMETHYST_CLUSTER.defaultBlockState(), null);
                case 1, 3 -> new Piece(barrel, candles(1 + r.nextInt(4)), null);
                case 2 -> new Piece(Blocks.CARTOGRAPHY_TABLE.defaultBlockState(), null, null);
                default -> new Piece(books, vial(), null);
            };
            default -> switch (n % 6) {
                case 0, 3 -> new Piece(barrel, barrel(chance(0.5) ? to : Direction.UP), chance(0.4) ? barrel : null);
                case 1 -> new Piece(lying(Blocks.HAY_BLOCK, to), chance(0.5) ? lying(Blocks.HAY_BLOCK, to) : null, null);
                case 2 -> new Piece(facing(Blocks.CHEST, to), null, null);
                case 4 -> new Piece(lying(Blocks.STRIPPED_SPRUCE_LOG, to), lying(Blocks.STRIPPED_SPRUCE_LOG, to), null);
                default -> new Piece(barrel, pot(), null);
            };
        };
        if (kind == Kind.FAMILY) return switch (n % 7) {
            case 0 -> new Piece(facing(Blocks.SMOKER, to).setValue(AbstractFurnaceBlock.LIT, true), pot(), null);
            case 1 -> new Piece(Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), null, board());
            case 2 -> new Piece(barrel, plant(), board());
            case 3 -> new Piece(facing(ModBlocks.TOY_BOX.get(), to), null, null);
            case 4 -> new Piece(barrel, barrel, null);
            case 5 -> new Piece(facing(Blocks.CHEST, to), null, null);
            default -> new Piece(Blocks.CRAFTING_TABLE.defaultBlockState(), pot(), board());
        };
        if (kind == Kind.ELDER) return switch (n % 6) {
            case 0, 3 -> new Piece(books, books, null);
            case 1 -> new Piece(barrel, plant(), board());
            case 2 -> new Piece(facing(Blocks.SMOKER, to), pot(), null);
            case 4 -> new Piece(Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 2), null, null);
            default -> new Piece(facing(Blocks.LOOM, to), null, null);
        };
        if (kind == Kind.SCHOLAR) return switch (n % 6) {
            case 0, 2 -> new Piece(books, books, books);
            case 1 -> new Piece(barrel, vial(), board());
            case 3 -> new Piece(facing(Blocks.LECTERN, to), null, null);
            case 4 -> new Piece(Blocks.CARTOGRAPHY_TABLE.defaultBlockState(), candles(3), null);
            default -> new Piece(barrel, ModBlocks.INKWELL.get().defaultBlockState(), board());
        };
        return switch (shop) {
            case TownTrades.STATIONER -> switch (n % 5) {
                case 0, 3 -> new Piece(books, books, null);
                case 1 -> new Piece(Blocks.CARTOGRAPHY_TABLE.defaultBlockState(), ModBlocks.INKWELL.get().defaultBlockState(), null);
                case 2 -> new Piece(lying(ModBlocks.SILVERWOOD_LOG.get(), to), lying(ModBlocks.SILVERWOOD_LOG.get(), to), null);
                default -> new Piece(barrel, vial(), board());
            };
            case TownTrades.INKS -> switch (n % 5) {
                case 0 -> new Piece(Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), null, board());
                case 1, 4 -> new Piece(barrel, vial(), board());
                case 2 -> new Piece(barrel, Blocks.POTTED_BLUE_ORCHID.defaultBlockState(), board());
                default -> new Piece(facing(Blocks.SMOKER, to).setValue(AbstractFurnaceBlock.LIT, true), Blocks.BREWING_STAND.defaultBlockState(), null);
            };
            case TownTrades.HATTER -> switch (n % 5) {
                case 0, 2 -> new Piece(barrel, hat(), null);
                case 1 -> new Piece(wool(), wool(), null);
                case 3 -> new Piece(facing(Blocks.LOOM, to), null, null);
                default -> new Piece(barrel, wool(), null);
            };
            case TownTrades.BAKER -> switch (n % 5) {
                case 0, 3 -> new Piece(facing(Blocks.SMOKER, to).setValue(AbstractFurnaceBlock.LIT, true), Blocks.BRICKS.defaultBlockState(), Blocks.BRICK_WALL.defaultBlockState());
                case 1 -> new Piece(lying(Blocks.HAY_BLOCK, to), lying(Blocks.HAY_BLOCK, to), null);
                case 2 -> new Piece(barrel, Blocks.CAKE.defaultBlockState(), board());
                default -> new Piece(barrel, barrel, null);
            };
            case TownTrades.HERBS -> switch (n % 5) {
                case 0 -> new Piece(Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 5), null, null);
                case 1, 3 -> new Piece(barrel, plant(), board());
                case 2 -> new Piece(Blocks.MOSS_BLOCK.defaultBlockState(), one(Blocks.RED_MUSHROOM, Blocks.BROWN_MUSHROOM, Blocks.FERN).defaultBlockState(), null);
                default -> new Piece(barrel, Blocks.BREWING_STAND.defaultBlockState(), null);
            };
            default -> switch (n % 6) {
                case 0 -> new Piece(Blocks.SMITHING_TABLE.defaultBlockState(), Blocks.SMALL_AMETHYST_BUD.defaultBlockState(), board());
                case 1 -> new Piece(facing(Blocks.BLAST_FURNACE, to).setValue(AbstractFurnaceBlock.LIT, true), Blocks.LANTERN.defaultBlockState(), null);
                case 2 -> new Piece(Blocks.CUT_COPPER.defaultBlockState(), Blocks.LIGHTNING_ROD.defaultBlockState(), null);
                case 3 -> new Piece(ModBlocks.WASHING_BARREL.get().defaultBlockState(), null, null);
                case 4 -> new Piece(barrel, vial(), board());
                default -> new Piece(Blocks.ANVIL.defaultBlockState().setValue(AnvilBlock.FACING, to.getClockWise()), null, null);
            };
        };
    }

    /** A log or a bale whose end looks into the room. */
    private static BlockState lying(Block b, Direction to) { return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, to.getAxis()); }

    /** What is on a table. */
    private BlockState served(int n) {
        if (loft == Room.PLAY) return n % 2 == 0 ? wool() : candles(2);
        if (loft == Room.GARDEN) return n % 2 == 0 ? plant() : Blocks.FLOWER_POT.defaultBlockState();
        if (loft == Room.STARS) return n % 2 == 0 ? Blocks.LARGE_AMETHYST_BUD.defaultBlockState() : candles(3);
        if (kind == Kind.TRADER) return switch (shop) {
            case TownTrades.HATTER -> n % 2 == 0 ? hat() : wool().is(Blocks.WHITE_WOOL) ? hat() : Blocks.WHITE_CARPET.defaultBlockState();
            case TownTrades.BAKER -> n % 2 == 0 ? Blocks.CAKE.defaultBlockState() : Blocks.WHITE_CARPET.defaultBlockState();
            case TownTrades.HERBS -> n % 2 == 0 ? plant() : Blocks.FLOWER_POT.defaultBlockState();
            case TownTrades.INKS, TownTrades.STATIONER -> n % 2 == 0 ? vial() : ModBlocks.INKWELL.get().defaultBlockState();
            default -> n % 2 == 0 ? Blocks.MEDIUM_AMETHYST_BUD.defaultBlockState() : candles(2);
        };
        if (kind == Kind.SCHOLAR) return n % 2 == 0 ? ModBlocks.INKWELL.get().defaultBlockState() : candles(3);
        return n % 3 == 0 ? candles(3) : n % 3 == 1 ? kind == Kind.FAMILY ? Blocks.CAKE.defaultBlockState() : plant() : Blocks.FLOWER_POT.defaultBlockState();
    }

    void furnish(Kind kind, int shop) {
        this.kind = kind;
        this.shop = shop;
        if (wide < 2 || deep < 2) { shed(); chest(); return; }
        Block floor = kind == Kind.TRADER ? Blocks.SPRUCE_PLANKS : one(Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS);
        if (wide * deep >= 12) for (int[] c : cells()) if (!get(c[0], -1, c[1]).is(Blocks.SPRUCE_STAIRS)) put(c[0], -1, c[1], floor);
        boolean large = wide >= 4 && deep >= 4;
        if (large) { beams(); hearth(); table(); }
        walls(large ? 0.88 : 0.75, large ? 99 : Math.max(2, wide * deep / 4), large);
        rug();
        if (stair >= 0) {
            up = 4;
            bedroom();
            up = 0;
            loft(kind, shop);
        }
        chest();
    }

    /** Everybody has a chest somewhere for what they own: where none stands yet one is put in, for a barrel if need be. */
    private void chest() {
        for (int storey = 0; storey <= 4 * Math.max(0, flights); storey += 4) {
            up = storey;
            for (int[] c : cells()) if (get(c[0], 0, c[1]).is(Blocks.CHEST)) { up = 0; return; }
        }
        for (int pass = 0; pass < 2; pass++) for (int storey = 4 * Math.max(0, flights); storey >= 0; storey -= 4) {
            up = storey;
            for (int[] c : cells()) {
                int[] o = wall(c[0], c[1]);
                boolean cask = get(c[0], 0, c[1]).is(Blocks.BARREL);
                if (o == null || !room(c[0] + o[0], c[1] + o[1]) || !clear(c[0] + o[0], c[1] + o[1]) && pass == 0 || pass == 0 && !fits(c) || pass == 1 && (!cask || c[0] == stair)) continue;
                put(c[0], 0, c[1], facing(Blocks.CHEST, way(o[0], o[1])));
                if (get(c[0], 1, c[1]).is(Blocks.BARREL)) put(c[0], 1, c[1], AIR);
                up = 0;
                return;
            }
        }
        up = 0;
    }

    /** The floors over the bedrooms: a room for what they like or work at, and under the roof whatever there is no other place for. */
    private void loft(Kind kind, int shop) {
        this.kind = kind;
        this.shop = shop;
        for (int k = 2; k <= flights; k++) {
            up = 4 * k;
            loft = k > 2 ? kind == Kind.SCHOLAR ? Room.STARS : Room.STORE : switch (kind) {
                case FAMILY -> Room.PLAY;
                case ELDER -> Room.GARDEN;
                case SCHOLAR -> Room.STUDY;
                case TRADER -> Room.SHOP;
            };
            beams();
            if (loft != Room.STORE) table();
            walls(loft == Room.STORE ? 0.7 : 0.8, 99, true);
            if (loft != Room.STORE && loft != Room.GARDEN) rug();
        }
        up = 0;
        loft = null;
    }

    /** Too narrow to live in: crates and barrels as far as there is room for them. */
    private void shed() {
        for (int[] c : cells()) {
            if (Math.abs(c[0] - door) + c[1] < 1 || !free(c[0], 0, c[1])) continue;
            Direction to = way(Integer.compare(door, c[0]), door == c[0] ? -1 : 0);
            put(c[0], 0, c[1], barrel(chance(0.4) ? Direction.UP : to));
            if (chance(0.6)) put(c[0], 1, c[1], chance(0.5) ? barrel(to) : pot());
        }
    }

    /** Timbers under the ceiling, and herbs hung on them over the places at the wall. */
    private void beams() {
        for (int j = 1; j < deep; j += 3) for (int i = 0; i < wide; i++) if (i != stair && (stair < 0 || i != side() || j > first + 3) && free(i, 2, j)) put(i, 2, j, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
    }

    /** An open fire between two pillars at a wall without a window there, stone before it, and a seat to warm oneself. */
    private void hearth() {
        double best = 99;
        int[] at = null, to = null;
        for (int[] c : cells()) {
            int[] o = wall(c[0], c[1]);
            if (o == null) continue;
            int si = o[1], sj = o[0];
            int[][] three = {c, {c[0] + si, c[1] + sj}, {c[0] - si, c[1] - sj}};
            boolean ok = true;
            for (int[] t : three) ok &= room(t[0], t[1]) && !glass(t[0], t[1], o) && room(t[0] - o[0], t[1] - o[1]) == false;
            if (!ok || !room(c[0] + o[0], c[1] + o[1]) || !free(c[0] + o[0], 0, c[1] + o[1]) || !fits(three)) continue;
            double d = (o[1] < 0 ? 0 : o[0] != 0 ? 2 : 5) + (o[0] == 0 ? Math.abs(c[0] - (wide - 1) / 2.0) : Math.abs(c[1] - (deep - 1) / 2.0));
            if (d < best) { best = d; at = c; to = o; }
        }
        if (at == null) return;
        Block stone = one(Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.MUD_BRICKS);
        Direction out = way(to[0], to[1]);
        for (int k = -1; k <= 1; k++) {
            int i = at[0] + k * to[1], j = at[1] + k * to[0];
            put(i, 0, j, k == 0 ? Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, out) : stone.defaultBlockState());
            put(i, 1, j, stone);
            put(i, 2, j, k == 0 ? stone.defaultBlockState() : k < 0 ? candles(2) : plant());
            put(i, -1, j, Blocks.STONE_BRICKS);
            put(i + to[0], -1, j + to[1], Blocks.STONE_BRICKS);
        }
        keep.add(new int[]{at[0] + to[0], at[1] + to[1], 0});
        // a chair on either side at an angle to the fire would stand in the way; it stands opposite
        if (kind == Kind.FAMILY || kind == Kind.TRADER) return;
        for (int far = 2; far <= 3; far++) for (int k : new int[]{0, 1, -1}) {
            int[] c = {at[0] + far * to[0] + k * to[1], at[1] + far * to[1] + k * to[0]};
            if (!fits(c)) continue;
            put(c[0], 0, c[1], chair(out));
            return;
        }
    }

    /** A table with seats round it, as near to the middle as there is room. */
    private void table() {
        for (int len = wide * deep >= 40 ? 3 : 2; len > 0; len--) {
            double best = 99;
            int[][] top = null;
            int[] seat = null;
            for (int[] c : cells()) for (int turn = 0; turn < 2; turn++) {
                int di = turn == 0 ? 1 : 0, dj = 1 - di;
                List<int[]> all = new ArrayList<>();
                for (int n = 0; n < len; n++) all.add(new int[]{c[0] + n * di, c[1] + n * dj});
                all.add(new int[]{c[0] + dj, c[1] + di});
                all.add(new int[]{c[0] - dj, c[1] - di});
                if (!fits(all.toArray(new int[0][]))) continue;
                double d = Math.hypot(c[0] + (len - 1) * di / 2.0 - (wide - 1) / 2.0, c[1] + (len - 1) * dj / 2.0 - (deep - 1) / 2.0);
                if (d < best) { best = d; top = all.subList(0, len).toArray(new int[0][]); seat = new int[]{dj, di}; }
            }
            if (top == null) continue;
            for (int[] c : top) put(c[0], 0, c[1], ModBlocks.HOUSE_TABLE.get());
            for (int n = 0; n < top.length; n++) {
                BlockState t = ModBlocks.HOUSE_TABLE.get().defaultBlockState();
                for (int[] s : STEPS) t = t.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(way(s[0], s[1])), room(top[n][0] + s[0], top[n][1] + s[1]) && get(top[n][0] + s[0], 0, top[n][1] + s[1]).is(ModBlocks.HOUSE_TABLE.get()));
                put(top[n][0], 0, top[n][1], t);
                put(top[n][0], 1, top[n][1], served(n));
            }
            for (int n = 0; n < top.length; n++) for (int s = -1; s <= 1; s += 2) {
                if (kind == Kind.TRADER && s > 0 || n > 0 && kind != Kind.FAMILY) continue;
                int[] c = {top[n][0] + s * seat[0], top[n][1] + s * seat[1]};
                if (fits(c)) put(c[0], 0, c[1], (n + s & 2) == 0 ? ModBlocks.STOOL.get().defaultBlockState() : chair(way(s * seat[0], s * seat[1])));
            }
            return;
        }
    }

    private void walls(double full, int most, boolean large) {
        // round the room from the door on, so that what belongs together stands together
        List<int[]> round = new ArrayList<>();
        for (int i = 0; i < wide; i++) round.add(new int[]{i, 0});
        for (int j = 1; j < deep; j++) round.add(new int[]{wide - 1, j});
        for (int i = wide - 2; i >= 0; i--) round.add(new int[]{i, deep - 1});
        for (int j = deep - 2; j > 0; j--) round.add(new int[]{0, j});
        Collections.rotate(round, r.nextInt(round.size()));
        int n = 0;
        for (int[] c : round) {
            if (n >= most) return;
            int[] o = wall(c[0], c[1]);
            if (!chance(full) || !fits(c)) continue;
            Piece p = piece(n++, way(o[0], o[1]));
            boolean glass = glass(c[0], c[1], o), low = p.on == null || !p.on.isSolid() && !(p.on.getBlock() instanceof SlabBlock);
            put(c[0], 0, c[1], p.low);
            // here and there a shelf on the wall, and the jar on that
            if (p.high != null && p.high.getBlock() instanceof SlabBlock) p = !glass && large && p.on != null && chance(0.55) ? new Piece(p.low, p.high, p.on) : new Piece(p.low, p.on, null);
            if (p.on != null && (!glass || low) && free(c[0], 1, c[1])) put(c[0], 1, c[1], p.on);
            if (glass || !free(c[0], 2, c[1])) continue;
            boolean dries = loft == Room.STORE || loft == Room.GARDEN ? chance(0.5) : loft != null && loft != Room.SHOP ? false : kind == Kind.ELDER || kind == Kind.FAMILY && chance(0.3) || kind == Kind.TRADER && (shop == TownTrades.HERBS || shop == TownTrades.INKS && chance(0.4));
            if (dries && low) put(c[0], 2, c[1], herbs());
            else if (p.high != null && large) put(c[0], 2, c[1], p.high);
        }
    }

    /** A rug in the middle, not from wall to wall. */
    private void rug() {
        Block rug = one(RUGS);
        double mi = (wide - 1) / 2.0, mj = (deep - 1) / 2.0, a = Math.min(2, wide / 2.0 - 1.4), b = Math.min(2, deep / 2.0 - 1.4);
        for (int[] c : cells()) if (Math.abs(c[0] - mi) <= Math.max(a, 0.5) && Math.abs(c[1] - mj) <= Math.max(b, 0.5) && free(c[0], 0, c[1]) && !kept(c[0], c[1])) put(c[0], 0, c[1], rug);
    }

    /** The plan of a storey, for the log. */
    String drawn(int storey) {
        StringBuilder s = new StringBuilder(wide + " by " + deep + ", door " + door + ", stair " + stair + " from " + first);
        up = storey;
        for (int j = 0; j < deep; j++) {
            s.append("\n");
            for (int i = 0; i < wide; i++) s.append(String.format("%-22s", get(i, 0, j).getBlock().getDescriptionId().replaceAll(".*\\.", "") + (free(i, 1, j) ? "" : "+")));
        }
        up = 0;
        return s.toString();
    }

    /** Upstairs: a stand with a light by every bed, a chest, books, and the toys where there are children. */
    private void bedroom() {
        for (int[] c : cells()) {
            BlockState s = get(c[0], 0, c[1]);
            if (!(s.getBlock() instanceof BedBlock) || s.getValue(BedBlock.PART) != BedPart.HEAD) continue;
            for (int[] d : STEPS) {
                int[] q = {c[0] + d[0], c[1] + d[1]};
                if (!room(q[0], q[1]) || wall(q[0], q[1]) == null || !fits(q)) continue;
                put(q[0], 0, q[1], barrel(s.getValue(BedBlock.FACING).getOpposite()));
                put(q[0], 1, q[1], chance(0.6) ? candles(1 + r.nextInt(2)) : plant());
                break;
            }
        }
        List<int[]> all = cells();
        Collections.shuffle(all, r);
        int n = 0;
        for (int[] c : all) {
            int[] o = wall(c[0], c[1]);
            if (o == null || n > 5 || !fits(c)) continue;
            Direction to = way(o[0], o[1]);
            boolean glass = glass(c[0], c[1], o);
            int what = n++;
            if (what == 0 && kind == Kind.FAMILY) { put(c[0], 0, c[1], facing(ModBlocks.TOY_BOX.get(), to)); continue; }
            switch (what % 4) {
                case 0 -> { put(c[0], 0, c[1], Blocks.BOOKSHELF); put(c[0], 1, c[1], glass ? plant() : Blocks.BOOKSHELF.defaultBlockState()); }
                case 1 -> put(c[0], 0, c[1], facing(Blocks.CHEST, to));
                // a press for the clothes
                case 2 -> { put(c[0], 0, c[1], barrel(to)); put(c[0], 1, c[1], glass ? plant() : barrel(to)); }
                default -> put(c[0], 0, c[1], chair(to.getOpposite()));
            }
        }
        rug();
    }

    /** Takes everything out again but the beds, the stair and the lamp. */
    void strip() {
        for (int storey = 0; storey <= 4 * flights; storey += 4) {
            up = storey;
            for (int[] c : cells()) for (int y = 0; y < 3; y++) {
                Block b = get(c[0], y, c[1]).getBlock();
                if (c[0] != stair && !(b instanceof BedBlock || b instanceof FenceBlock || b instanceof LanternBlock && y == 2)) put(c[0], y, c[1], AIR);
            }
        }
        up = 0;
        keep.removeIf(k -> k[2] == 0);
    }
}
