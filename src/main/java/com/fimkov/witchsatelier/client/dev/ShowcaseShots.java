package com.fimkov.witchsatelier.client.dev;
import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.StrangerEntity;

import com.fimkov.witchsatelier.client.VaporBubble;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.item.artifact.VaporBubbleItem;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.item.attire.WitchAttireItem;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The store gallery (Modrinth, CurseForge): five scenes built from blocks on a golden-hour meadow, each filmed, from
 * which the stills are taken: drawing on boots, drawing in the Palm Quire, a cottage turned to stone by Petrification,
 * the Vapor Bubble pouring into a cauldron, and the seated Stranger showing a visitor the magic under her steps.
 * Films are shot at 1080p with {@code WITCHSATELIER_FILMW=1920} and the window set to 1920x1080.
 */
final class ShowcaseShots {
    private ShowcaseShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final int R = 46, BOX = 20;
    private static final int GOLDEN = 11300;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("showcase_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!System.getProperty("witchsatelier.visualcheck", "all").contains("showcase_")) return out;
        out.add(DrawFilms.showcase("showcase_draw_boots", "boots", true, l -> scene(l, 1), 140, 8));
        out.add(DrawFilms.showcase("showcase_draw_quire", "palm_quire", false, l -> scene(l, 2), 105, 6));
        out.add(new VisualCheck.Shot("showcase_vapor", 40, l -> scene(l, 4), new Vec3(-2.6, B.getY() + 2.7, 3.9), -138, 9, false, 250,
                (l, t) -> vapor(t)));
        out.add(new VisualCheck.Shot("showcase_stranger", 40, l -> scene(l, 5), new Vec3(3.8, B.getY() + 1.9, 6.6), 148, 1, false, StrangerEntity.FETCH_END + 82,
                (l, t) -> StrangerShots.drive(t, StrangerShots::sceneSide)));
        out.add(new VisualCheck.Shot("showcase_stranger_yes", 40, ShowcaseShots::strangerOfferStage,
                new Vec3(0.5, B.getY() + 2.62, 3.75), 180, 11, false, 466, (l, t) -> strangerOffer(l, t, true)));
        out.add(new VisualCheck.Shot("showcase_stranger_no", 40, ShowcaseShots::strangerOfferStage,
                new Vec3(0.5, B.getY() + 2.62, 3.75), 180, 11, false, 415, (l, t) -> strangerOffer(l, t, false)));
        out.add(new VisualCheck.Shot("showcase_iguin_attire", 40, l -> scene(l, 7), new Vec3(0.5, B.getY() + 2.45, 5.2),
                180, 0, false, 240, (l, t) -> iguinAttire(t)));
        out.add(new VisualCheck.Shot("showcase_stone_outside", 60, l -> scene(l, 6), new Vec3(-13.0, B.getY() + 8.5, 16.0), -140, 16, false, 260,
                ShowcaseShots::stoneOut));
        out.add(new VisualCheck.Shot("showcase_stone_house", 60, l -> scene(l, 3), new Vec3(3.4, B.getY() + 2.62, 3.4), 135, 15, false, 240,
                ShowcaseShots::stone));
        return out;
    }

    // ------------------------------------------------------------------------------------------------ the world

    private static boolean built;

    private static double hill(int x, int z) {
        double d = Math.hypot(x, z);
        double k = Mth.clamp((d - 22) / 12, 0, 1);
        k = k * k * (3 - 2 * k);
        double n = 0.5 + 0.25 * Math.sin(x * 0.17 + 1.3) * Math.cos(z * 0.13) + 0.25 * Math.sin((x + z) * 0.09 + 2);
        return k * (2 + 6 * n);
    }

    private static void set(ServerLevel l, int x, int y, int z, BlockState s) {
        l.setBlock(B.offset(x, y, z), s, 2);
    }

    private static void set(ServerLevel l, int x, int y, int z, Block b) {
        set(l, x, y, z, b.defaultBlockState());
    }

    private static boolean air(ServerLevel l, int x, int y, int z) {
        return l.getBlockState(B.offset(x, y, z)).isAir();
    }

    private static void world(ServerLevel l, long seed) {
        if (!built) {
            built = true;
            for (var s : GlyphService.activeSpells(l)) GlyphService.stop(l, s);
            GlyphService.eraseArea(l, Vec3.atCenterOf(B), R * 1.5);
            for (int x = -R - 4; x <= R + 4; x++) for (int z = -R - 4; z <= R + 4; z++) for (int y = 1; y <= 40; y++)
                if (!air(l, x, y, z)) set(l, x, y, z, Blocks.AIR);
            for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
                if (Math.hypot(x, z) > R) continue;
                int h = (int) Math.round(hill(x, z));
                for (int y = -3; y < h; y++) set(l, x, y, z, y < -1 ? Blocks.STONE : Blocks.DIRT);
                set(l, x, h, z, Blocks.GRASS_BLOCK);
                for (int y = h + 1; y <= h + 3 && y <= 0; y++) set(l, x, y, z, Blocks.AIR);
            }
            // the biome: a meadow's colours and none of the snow
            var src = l.getServer().createCommandSourceStack().withLevel(l).withSuppressedOutput();
            for (int bx = -56; bx < 56; bx += 28) for (int bz = -56; bz < 56; bz += 28)
                l.getServer().getCommands().performPrefixedCommand(src, "fillbiome " + (bx) + " 214 " + (bz) + " " + (bx + 27) + " 253 " + (bz + 27)
                        + " minecraft:meadow");
            trees(l, seed);
        }
        center(l, seed);
        l.setDayTime(GOLDEN);
        l.setWeatherParameters(12000, 0, false, false);
        l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, l.getServer());
        l.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, l.getServer());
        l.getGameRules().getRule(GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false, l.getServer());
    }

    private static void trees(ServerLevel l, long seed) {
        var reg = l.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        var gen = l.getChunkSource().getGenerator();
        RandomSource r = RandomSource.create(seed);
        String[] kinds = {"minecraft:oak", "minecraft:oak", "minecraft:fancy_oak", "minecraft:birch", "minecraft:birch", "minecraft:spruce", "minecraft:spruce", "minecraft:super_birch_bees_0002"};
        for (int x = -R + 2; x <= R - 2; x += 3) for (int z = -R + 2; z <= R - 2; z += 3) {
            int px = x + r.nextInt(3) - 1, pz = z + r.nextInt(3) - 1;
            double d = Math.hypot(px, pz);
            if (d < 24 || d > R - 2 || r.nextFloat() > 0.7f) continue;
            int h = (int) Math.round(hill(px, pz));
            var f = reg.get(ResourceLocation.parse(kinds[r.nextInt(kinds.length)]));
            if (f != null) f.place(l, gen, RandomSource.create(r.nextLong()), B.offset(px, h + 1, pz));
        }
    }

    private static final Block[] FLOWERS = {Blocks.DANDELION, Blocks.POPPY, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET,
            Blocks.ALLIUM, Blocks.PINK_TULIP, Blocks.RED_TULIP, Blocks.LILY_OF_THE_VALLEY, Blocks.DANDELION, Blocks.CORNFLOWER};

    /** The middle of the meadow laid afresh: flat grass, grass and flowers, and nothing standing, no creatures. */
    private static void center(ServerLevel l, long seed) {
        for (var s : GlyphService.activeSpells(l)) GlyphService.stop(l, s);
        GlyphService.eraseArea(l, Vec3.atCenterOf(B), 40);
        for (var e : l.getEntities((Entity) null, new AABB(B).inflate(BOX + 8, 40, BOX + 8), en -> !(en instanceof Player))) e.discard();
        RandomSource r = RandomSource.create(seed);
        for (int x = -BOX; x <= BOX; x++) for (int z = -BOX; z <= BOX; z++) {
            if (Math.hypot(x, z) > BOX + 0.5) continue;
            for (int y = 1; y <= 16; y++) if (!air(l, x, y, z)) set(l, x, y, z, Blocks.AIR);
            int h = (int) Math.round(hill(x, z));
            if (h > 0) continue;
            for (int y = -3; y < 0; y++) set(l, x, y, z, y < -1 ? Blocks.STONE : Blocks.DIRT);
            set(l, x, 0, z, Blocks.GRASS_BLOCK);
            float p = r.nextFloat();
            if (p < 0.045f) set(l, x, 1, z, FLOWERS[r.nextInt(FLOWERS.length)]);
            else if (p < 0.075f) tall(l, x, 1, z, r.nextBoolean() ? Blocks.TALL_GRASS : Blocks.ROSE_BUSH);
            else if (p < 0.40f) set(l, x, 1, z, Blocks.SHORT_GRASS);
        }
    }

    /** Short grass only where the camera and the action are: no tall grass or bushes to look through. */
    private static void mow(ServerLevel l) {
        for (int x = -12; x <= 12; x++) for (int z = -10; z <= 12; z++) for (int y = 1; y <= 2; y++) {
            if (y == 1 && Math.hypot(x - 0.5, z - 0.5) > 7) continue;
            var st = l.getBlockState(B.offset(x, y, z));
            if (st.is(Blocks.TALL_GRASS) || st.is(Blocks.ROSE_BUSH) || st.is(Blocks.SHORT_GRASS)) set(l, x, y, z, Blocks.AIR);
        }
    }

    private static void tall(ServerLevel l, int x, int y, int z, Block b) {
        set(l, x, y, z, b.defaultBlockState());
        set(l, x, y + 1, z, b.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
    }

    // ---------------------------------------------------------------------------------------------- building

    private static void box(ServerLevel l, int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set(l, x, y, z, b);
    }

    private static BlockState stair(Block b, Direction f, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, f).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    /**
     * A cottage: a cobblestone footing, oak walls in a spruce frame, panes, a gable roof of spruce stairs along {@code ridgeX}
     * or the other way, a door on {@code door}'s side, the floor oak and the inside left hollow under a plank ceiling.
     */
    private static void house(ServerLevel l, int x0, int z0, int x1, int z1, int wallH, boolean ridgeX, Direction door, Block wall) {
        box(l, x0 - 1, 1, z0 - 1, x1 + 1, wallH + 12, z1 + 1, Blocks.AIR);
        box(l, x0, 0, z0, x1, 0, z1, Blocks.OAK_PLANKS);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
            boolean corner = (x == x0 || x == x1) && (z == z0 || z == z1);
            if (!edge) {
                box(l, x, 1, z, x, wallH - 1, z, Blocks.AIR);
                set(l, x, wallH, z, Blocks.SPRUCE_PLANKS);
                continue;
            }
            set(l, x, 0, z, Blocks.COBBLESTONE);
            for (int y = 1; y <= wallH; y++) {
                Block b = corner ? Blocks.STRIPPED_SPRUCE_LOG : y == 1 ? Blocks.COBBLESTONE : y == wallH ? Blocks.SPRUCE_PLANKS : wall;
                set(l, x, y, z, b);
            }
        }
        // panes, three apart along each wall, and the door
        int midX = (x0 + x1) / 2, midZ = (z0 + z1) / 2;
        for (int x = x0 + 2; x <= x1 - 2; x += 3) for (int z : new int[]{z0, z1}) windows(l, x, z, door, midX, midZ, x0, x1, z0, z1);
        for (int z = z0 + 2; z <= z1 - 2; z += 3) for (int x : new int[]{x0, x1}) windows(l, x, z, door, midX, midZ, x0, x1, z0, z1);
        int dx = door == Direction.EAST ? x1 : door == Direction.WEST ? x0 : midX, dz = door == Direction.SOUTH ? z1 : door == Direction.NORTH ? z0 : midZ;
        set(l, dx, 1, dz, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, door).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(l, dx, 2, dz, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, door).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        // the roof
        int lo = ridgeX ? z0 : x0, hi = ridgeX ? z1 : x1, ua = ridgeX ? x0 : z0, ub = ridgeX ? x1 : z1;
        Direction up = ridgeX ? Direction.SOUTH : Direction.EAST;
        for (int k = 0; lo - 1 + k <= hi + 1 - k; k++) {
            int a = lo - 1 + k, b = hi + 1 - k, y = wallH + k;
            for (int u = ua - 1; u <= ub + 1; u++) {
                if (a == b) {
                    put(l, ridgeX, u, a, y, Blocks.SPRUCE_PLANKS.defaultBlockState());
                } else {
                    put(l, ridgeX, u, a, y, stair(Blocks.SPRUCE_STAIRS, up, false));
                    put(l, ridgeX, u, b, y, stair(Blocks.SPRUCE_STAIRS, up.getOpposite(), false));
                }
            }
            for (int v = a + 1; v <= b - 1; v++) for (int u : new int[]{ua, ub}) put(l, ridgeX, u, v, y, Blocks.SPRUCE_PLANKS.defaultBlockState());
        }
    }

    private static void windows(ServerLevel l, int x, int z, Direction door, int midX, int midZ, int x0, int x1, int z0, int z1) {
        if (door.getAxis() == Direction.Axis.X ? (z == midZ && (x == x0 || x == x1)) : (x == midX && (z == z0 || z == z1))) return;
        BlockState pane = Blocks.GLASS_PANE.defaultBlockState();
        set(l, x, 2, z, pane);
        set(l, x, 3, z, pane);
    }

    private static void put(ServerLevel l, boolean ridgeX, int u, int v, int y, BlockState s) {
        if (ridgeX) set(l, u, y, v, s);
        else set(l, v, y, u, s);
    }

    private static void post(ServerLevel l, int x, int z) {
        set(l, x, 1, z, Blocks.SPRUCE_FENCE);
        set(l, x, 2, z, Blocks.SPRUCE_FENCE);
        set(l, x, 3, z, Blocks.LANTERN);
    }

    private static void path(ServerLevel l, int x0, int z0, int x1, int z1) {
        RandomSource r = RandomSource.create(5);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            set(l, x, 0, z, r.nextFloat() < 0.18f ? Blocks.COARSE_DIRT : Blocks.DIRT_PATH);
            if (!air(l, x, 1, z)) set(l, x, 1, z, Blocks.AIR);
        }
    }

    private static void bed(ServerLevel l, int x, int z, int y) {
        // the foot to the north, the head to the south
        set(l, x, y, z, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.FOOT));
        set(l, x, y, z + 1, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.HEAD));
    }

    // ------------------------------------------------------------------------------------------------- scenes

    /** The meadow, and what each scene stands in it. */
    private static void scene(ServerLevel l, int n) {
        world(l, 11);
        var p = VisualCheck.player(l.getServer());
        if (p != null) {
            if (n >= 3) p.getInventory().clearContent();
            p.getPersistentData().putBoolean(com.fimkov.witchsatelier.entity.StrangerEntity.GIFT_TAG, true);
        }
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            FilmSkin.apply(mc);
            mc.options.hideGui = true;
            mc.options.fov().set(n == 3 ? 72 : n == 6 ? 66 : n == 4 ? 52 : n == 5 ? 44 : n == 7 ? 46 : 70);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            StrangerShots.dress = n == 5;
            gone(mc);
            if (n != 5) StrangerShots.gone(mc);
        });
        if (n >= 4) mow(l);
        switch (n) {
            case 1, 2 -> outdoors(l, n);
            case 3, 6 -> {
                stoneHouse(l, n == 6 ? 2.85 : 1.6);
                l.setDayTime(14400);
            }
            case 4 -> garden(l);
            case 5 -> alley(l);
            case 7 -> outdoors(l, n);
            default -> {
            }
        }
    }

    /** The drawing scenes' surroundings: a cottage with a lantern post on a rise, a fence, a path and a lone old stump to sit by. */
    private static void outdoors(ServerLevel l, int n) {
        house(l, -6, -17, 5, -9, 4, true, Direction.SOUTH, Blocks.OAK_PLANKS);
        path(l, 0, -8, 1, -3);
        post(l, -2, -7);
        post(l, 3, -7);
        for (int x = -9; x <= 8; x++) if (x < -1 || x > 2) set(l, x, 1, -6, x % 4 == 0 ? Blocks.SPRUCE_FENCE : Blocks.SPRUCE_FENCE);
        // a pair of barrels and a flower bed by the wall
        set(l, -5, 1, -8, Blocks.BARREL);
        set(l, 4, 1, -8, Blocks.BARREL);
        for (int x = -5; x <= 4; x += 2) set(l, x, 1, -8 + (x == -5 || x == 4 ? 1 : 0), FLOWERS[(x + 9) % FLOWERS.length]);
    }

    private static void garden(ServerLevel l) {
        // the cottage behind her, a path, fence and posts, a pond to the east and flowers in beds
        house(l, -7, -14, 6, -6, 4, true, Direction.SOUTH, Blocks.OAK_PLANKS);
        path(l, 0, -5, 1, -2);
        for (int x = -8; x <= 8; x++) if (x < -1 || x > 2) set(l, x, 1, -3, Blocks.SPRUCE_FENCE);
        post(l, -2, -3);
        post(l, 3, -3);
        for (int x = 5; x <= 8; x++) for (int z = 1; z <= 4; z++) {
            if ((x == 5 && z == 1) || (x == 8 && z == 4)) continue;
            set(l, x, 0, z, Blocks.WATER);
        }
        set(l, 7, 1, 2, Blocks.LILY_PAD);
        set(l, 6, 1, 3, Blocks.LILY_PAD);
        for (int x = 4; x <= 9; x++) for (int z = 0; z <= 5; z++)
            if (air(l, x, 1, z) && l.getBlockState(B.offset(x, 0, z)).is(Blocks.GRASS_BLOCK) && (x == 4 || x == 9 || z == 0 || z == 5)) set(l, x, 0, z, Blocks.COARSE_DIRT);
        // the cauldron on a low cobblestone footing where the stream lands
        set(l, 0, 0, 1, Blocks.COBBLESTONE);
        set(l, 0, 1, 1, Blocks.CAULDRON);
        // flower beds
        RandomSource r = RandomSource.create(8);
        for (int x = -6; x <= -2; x++) for (int z = 0; z <= 3; z++) if (r.nextFloat() < 0.8f) set(l, x, 1, z, FLOWERS[r.nextInt(FLOWERS.length)]);
        for (int x = -6; x <= -2; x += 4) tall(l, x, 1, -1, Blocks.PEONY);
        set(l, -3, 1, 4, Blocks.CAULDRON);
    }

    private static void alley(ServerLevel l) {
        // a lane along z between village houses, with lanterns on posts, lit windows and a bench
        for (int z = -14; z <= 14; z++) for (int x = -2; x <= 3; x++) {
            set(l, x, 0, z, ((x * 7 + z * 3) % 23 == 0) ? Blocks.GRAVEL : ((x * 5 + z) % 9 == 0) ? Blocks.COARSE_DIRT : Blocks.DIRT_PATH);
            if (!air(l, x, 1, z)) set(l, x, 1, z, Blocks.AIR);
        }
        house(l, -12, -11, -4, -3, 4, false, Direction.EAST, Blocks.OAK_PLANKS);
        house(l, -12, 3, -4, 11, 5, false, Direction.EAST, Blocks.SPRUCE_PLANKS);
        house(l, 5, -13, 13, -2, 5, false, Direction.WEST, Blocks.SPRUCE_PLANKS);
        house(l, 5, 4, 13, 12, 4, false, Direction.WEST, Blocks.OAK_PLANKS);
        // lit rooms behind the panes: an unseen light inside each house
        for (int[] c : new int[][]{{-8, -7}, {-8, 7}, {9, -7}, {9, 8}}) {
            set(l, c[0], 2, c[1], Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));
            set(l, c[0] + (c[0] < 0 ? 3 : -3), 3, c[1], Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            set(l, c[0] + (c[0] < 0 ? 3 : -3), 4, c[1], Blocks.CHAIN);
        }
        for (int z : new int[]{-6, 1, 8}) {
            post(l, -3, z);
            if (z != 8) post(l, 4, z - 3);
        }
        // barrels, a bench and pots in the nooks
        set(l, -3, 1, -2, Blocks.BARREL);
        set(l, 4, 1, 2, Blocks.BARREL);
        set(l, 4, 1, 3, Blocks.POTTED_RED_TULIP);
        set(l, -3, 1, 3, stair(Blocks.OAK_STAIRS, Direction.EAST, false));
        set(l, -3, 1, 4, stair(Blocks.OAK_STAIRS, Direction.EAST, false));
        l.setDayTime(11800);
    }

    private static void strangerOfferStage(ServerLevel level) {
        scene(level, 5);
        level.setDayTime(13300);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.options.fov().set(56));
        for (int x = -2; x <= 2; x++) for (int z = -1; z <= 9; z++)
            set(level, x, 0, z, (x * 11 + z * 7) % 4 == 0 ? Blocks.ANDESITE : Blocks.COBBLESTONE);
        for (var old : level.getEntitiesOfClass(com.fimkov.witchsatelier.entity.StrangerEntity.class, new AABB(B).inflate(20)))
            old.discard();
        StrangerShots.place(level, 0.5, 0.5, 0, true);
        var player = VisualCheck.player(level.getServer());
        if (player != null) player.removeEffect(com.fimkov.witchsatelier.registry.ModEffects.FESTIVAL_LIGHT);
    }

    private static void strangerOffer(ServerLevel level, int t, boolean accept) {
        var player = VisualCheck.player(level.getServer());
        if (player == null) return;
        if (t == 1) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
        if (t == 14) {
            player.getPersistentData().remove(StrangerEntity.GIFT_TAG);
            player.getPersistentData().remove(StrangerEntity.REFUSED_TAG);
        }
        Minecraft mc = Minecraft.getInstance();
        // Follow the butterfly, the carriage overhead, then the light on the pavement.
        if (t >= 27 && t <= 245) mc.execute(() -> {
            if (mc.player == null) return;
            float track = ease(t, 27, 47, 0, -20) + ease(t, 50, 106, 0, 39) + ease(t, 107, 129, 0, -17);
            mc.player.setYRot(180 + track);
            mc.player.setXRot(11 - ease(t, 35, 72, 0, 20) + ease(t, 108, 146, 0, 9)
                    + ease(t, 171, 196, 0, 21) - ease(t, 228, 245, 0, 21));
        });
        int answerAt = 14 + StrangerEntity.FETCH_END + 70;
        if (t == answerAt - 9 || t == answerAt) mc.execute(() -> {
            if (!(mc.screen instanceof com.fimkov.witchsatelier.client.StrangerOfferScreen screen)) {
                WitchsAtelier.LOGGER.error("[visualcheck] Stranger choice failed: the offer screen did not open");
                return;
            }
            if (t < answerAt) {
                screen.keyPressed(accept ? org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT : org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT, 0, 0);
            } else {
                boolean handled = screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0);
                WitchsAtelier.LOGGER.info("[visualcheck] Stranger choice submitted: answer={}, handled={}", accept, handled);
            }
        });
        if (t == answerAt + 14) {
            boolean gift = player.getPersistentData().getBoolean(StrangerEntity.GIFT_TAG);
            boolean refused = player.getPersistentData().getBoolean(StrangerEntity.REFUSED_TAG);
            boolean pen = player.getInventory().hasAnyMatching(stack -> stack.is(ModItems.INK_PEN.get()));
            var effect = player.getEffect(com.fimkov.witchsatelier.registry.ModEffects.FESTIVAL_LIGHT);
            int seconds = effect == null ? 0 : (effect.getDuration() + 19) / 20;
            boolean ok = gift == accept && pen == accept && refused != accept
                    && (accept ? seconds >= 298 && seconds <= 300 : seconds == 0);
            WitchsAtelier.LOGGER.info("[visualcheck] Stranger choice {}: answer={}, gift={}, pen={}, refused={}, light={}s",
                    ok ? "confirmed" : "failed", accept, gift, pen, refused, seconds);
        }
        if (!accept && t == answerAt + 51) {
            boolean gone = level.getEntitiesOfClass(StrangerEntity.class, new AABB(B).inflate(8)).isEmpty();
            var another = StrangerShots.place(level, 0.5, 8.5, 180, true);
            boolean locked = another != null
                    && another.mobInteract(player, net.minecraft.world.InteractionHand.MAIN_HAND) == net.minecraft.world.InteractionResult.CONSUME
                    && another.showTarget() == null;
            if (another != null) another.discard();
            WitchsAtelier.LOGGER.info("[visualcheck] Stranger refusal aftermath: disappeared={}, laterOfferBlocked={}", gone, locked);
        }
        if (accept && t >= answerAt + 26 && t <= answerAt + 96) mc.execute(() -> {
            if (mc.player == null) return;
            mc.player.setXRot(ease(t, answerAt + 26, answerAt + 47, 11, 58));
            mc.options.keyDown.setDown(t >= answerAt + 43 && t < answerAt + 76);
        });
    }

    // ------------------------------------------------------------------------------------- the stone cottage

    private static SpellFilms.Glyph glyph;

    private static void stoneHouse(ServerLevel l, double radius) {
        house(l, -4, -4, 4, 4, 5, true, Direction.SOUTH, Blocks.OAK_PLANKS);
        // a larger window to the west, where the sun comes in, and a skylight's worth of panes
        for (int z = -2; z <= 2; z++) for (int y = 2; y <= 4; y++) set(l, -4, y, z, Blocks.GLASS_PANE);
        for (int x : new int[]{-2, 2}) for (int y = 2; y <= 3; y++) set(l, x, y, 4, Blocks.GLASS_PANE);
        // floor of two woods, round the glyph's place
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++)
            set(l, x, 0, z, (Math.abs(x) == 3 || Math.abs(z) == 3) ? Blocks.SPRUCE_PLANKS : Blocks.OAK_PLANKS);
        // north wall: shelves, a bench with a smoker, a barrel
        box(l, -3, 1, -3, -2, 3, -3, Blocks.BOOKSHELF);
        set(l, -1, 1, -3, Blocks.BARREL);
        set(l, -1, 2, -3, Blocks.POTTED_BLUE_ORCHID);
        set(l, 0, 1, -3, Blocks.CRAFTING_TABLE);
        set(l, 1, 1, -3, Blocks.SMOKER.defaultBlockState().setValue(net.minecraft.world.level.block.SmokerBlock.FACING, Direction.SOUTH));
        set(l, 2, 1, -3, Blocks.CAULDRON);
        set(l, 3, 1, -3, Blocks.BOOKSHELF);
        set(l, 3, 2, -3, Blocks.BOOKSHELF);
        set(l, 3, 3, -3, Blocks.BOOKSHELF);
        // west wall: a window seat with pots
        for (int z = -2; z <= 2; z += 2) set(l, -3, 1, z, stair(Blocks.SPRUCE_STAIRS, Direction.EAST, false));
        set(l, -3, 1, -1, Blocks.POTTED_POPPY);
        set(l, -3, 1, 1, Blocks.POTTED_CORNFLOWER);
        // a bed in the south-west corner, a rug beside it
        bed(l, -3, 2, 1);
        set(l, -2, 1, 2, Blocks.RED_CARPET);
        set(l, -2, 1, 3, Blocks.RED_CARPET);
        // a table and two chairs to the east
        set(l, 3, 1, -2, Blocks.SPRUCE_FENCE);
        set(l, 3, 2, -2, Blocks.SPRUCE_PRESSURE_PLATE);
        set(l, 3, 1, -1, Blocks.SPRUCE_FENCE);
        set(l, 3, 2, -1, Blocks.SPRUCE_PRESSURE_PLATE);
        set(l, 3, 3, -2, Blocks.LANTERN);
        // lanterns hung from the ceiling, a lit corner
        for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}}) {
            set(l, c[0], 4, c[1], Blocks.CHAIN);
            set(l, c[0], 3, c[1], Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
        set(l, 0, 4, 0, Blocks.AIR);
        // a path to the door and a lantern post, flowers about the wall
        path(l, 0, 5, 1, 9);
        post(l, -2, 6);
        post(l, 3, 6);
        VisualCheck.spawn(l, EntityType.VILLAGER, B.offset(-1, 1, 0));
        for (var villager : l.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, new AABB(B).inflate(8))) {
            villager.setNoAi(true);
            villager.setPos(-0.65, B.getY() + 1, 0.12);
            villager.setYRot(325);
            villager.setYBodyRot(325);
            villager.setYHeadRot(325);
        }
        VisualCheck.spawn(l, EntityType.CAT, B.offset(1, 1, 2));
        var cat = l.getEntitiesOfClass(net.minecraft.world.entity.animal.Cat.class, new AABB(B).inflate(8));
        for (var c : cat) {
            c.setPos(2.0, B.getY() + 1, 2.4);
            c.setYRot(220);
            c.setYHeadRot(220);
            c.setYBodyRot(220);
        }
        var plane = SurfacePlane.of(B, Direction.UP);
        glyph = SpellFilms.page(GlyphLibrary.byName("petrification"), plane, plane.toUV(Vec3.atCenterOf(B).add(0, 0.5, 0)), radius, new Vec3(0, 0, -1));
        GlyphService.inscribe(l, glyph.plane(), glyph.open(), null);
    }

    private static void stoneOut(ServerLevel l, int t) {
        if (t == 40 && glyph != null) GlyphService.inscribe(l, glyph.plane(), glyph.closer(), null);
    }

    private static void stone(ServerLevel l, int t) {
        if (t == 60 && glyph != null) GlyphService.inscribe(l, glyph.plane(), glyph.closer(), null);
        Minecraft mc = Minecraft.getInstance();
        if (t == 1) mc.execute(() -> mc.options.hideGui = true);
    }

    // ------------------------------------------------------------------------------------------------ the witch

    private static RemotePlayer holder;

    /** A stand-in player in a witch hat, in the player's skin when the harness has one, else one of the bright defaults. */
    static RemotePlayer witch(ClientLevel level, String name) {
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(name.getBytes()), name);
        RemotePlayer w = new RemotePlayer(level, profile) {
            @Override
            public PlayerSkin getSkin() {
                return FilmSkin.skin != null ? FilmSkin.skin : super.getSkin();
            }
        };
        w.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.WITCH_HAT.get()));
        return w;
    }

    private static void gone(Minecraft mc) {
        if (holder != null && mc.level != null) mc.level.removeEntity(holder.getId(), Entity.RemovalReason.DISCARDED);
        holder = null;
    }

    private static void iguinAttire(int t) {
        if (t < 0) return;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level == null) return;
            if (holder == null || holder.isRemoved()) {
                holder = witch(mc.level, "iguin-attire");
                holder.setId(Integer.MAX_VALUE - 95);
                holder.setPos(0.5, B.getY() + 1, 0.5);
                holder.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.IGUIN_HAT.get()));
                holder.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.IGUIN_CLOAK.get()));
                mc.level.addEntity(holder);
            }
            float yaw = 360 * Mth.clamp((t - 17) / 105f, 0, 1)
                    + 28 * Mth.sin((t - 122) * 0.063f) * Mth.clamp((t - 122) / 10f, 0, 1);
            holder.yBodyRotO = holder.yBodyRot;
            holder.yHeadRotO = holder.yHeadRot;
            holder.setYRot(yaw);
            holder.setYBodyRot(yaw);
            holder.setYHeadRot(yaw);
            if (t >= 122) {
                WitchAttireItem.Palette[] palettes = WitchAttireItem.Palette.values();
                int variant = Math.min(3, (t - 122) / 38 + 1);
                WitchAttireItem.setPalette(holder.getItemBySlot(EquipmentSlot.CHEST), palettes[variant]);
                WitchAttireItem.setPalette(holder.getItemBySlot(EquipmentSlot.HEAD), palettes[(variant + 3) % 4]);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static void using(LivingEntity e, boolean on) {
        if (e.isUsingItem() == on) return;
        try {
            var f = LivingEntity.class.getDeclaredField("DATA_LIVING_ENTITY_FLAGS");
            f.setAccessible(true);
            e.getEntityData().set((EntityDataAccessor<Byte>) f.get(null), (byte) (on ? 1 : 0));
        } catch (ReflectiveOperationException x) {
            throw new IllegalStateException(x);
        }
    }

    private static float ease(int t, int a, int b, float from, float to) {
        float k = Mth.clamp((t - a) / (float) (b - a), 0, 1);
        k = k * k * (3 - 2 * k);
        return Mth.lerp(k, from, to);
    }

    private static volatile int fill;

    /** The witch lifts the saucers apart, the water gathers, she tips them over the cauldron, which fills, and looks up. */
    private static void vapor(int t) {
        ServerLevel l = Minecraft.getInstance().getSingleplayerServer().overworld();
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level == null) return;
            mc.options.hideGui = true;
            if (holder == null || holder.isRemoved()) {
                holder = witch(mc.level, "showcase-holder");
                holder.setId(Integer.MAX_VALUE - 95);
                holder.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.VAPOR_BUBBLE.get()));
                mc.level.addEntity(holder);
            }
            RemotePlayer s = holder;
            s.moveTo(0.5, B.getY() + 1, 0.5, 0, s.getXRot());
            s.xo = 0.5; s.yo = B.getY() + 1; s.zo = 0.5;
            s.setYHeadRot(0); s.yHeadRotO = 0; s.yBodyRot = 0; s.yBodyRotO = 0;
            s.xRotO = s.getXRot();
            s.setXRot(ease(t, 80, 92, 8, 52) - ease(t, 250, 266, 0, 40));
            using(s, t >= 12 && t < 280);
            if (t <= 2) fill = 0;
            double tipped = VaporBubble.debugTipped(s);
            // the cauldron fills a level at a time once the stream lands in it
            int want = tipped > VaporBubbleItem.POUR_TICKS + 24 ? 3 : tipped > VaporBubbleItem.POUR_TICKS + 12 ? 2 : tipped > VaporBubbleItem.POUR_TICKS ? 1 : 0;
            if (want > fill) {
                fill = want;
                final int lvl = want;
                l.getServer().execute(() -> l.setBlock(B.offset(0, 1, 1), Blocks.WATER_CAULDRON.defaultBlockState()
                        .setValue(LayeredCauldronBlock.LEVEL, lvl), 3));
            }
        });
    }

}
