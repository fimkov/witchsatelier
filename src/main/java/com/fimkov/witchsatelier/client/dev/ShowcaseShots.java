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
        // the first episode's scene in a back alley, from the click on him: as played (the player's own eyes, already
        // standing before him), and from the side with a stand-in, for the comparison with the anime
        out.add(new VisualCheck.Shot("showcase_stranger_alley_eye", 40, ShowcaseShots::strangerAlleySet,
                new Vec3(0.5, B.getY() + 2.62, 4.0), 180, 14, false, StrangerShots.CLICK + StrangerEntity.GIVE_AT + 50,
                (l, t) -> { if (t == 1) noFlight(l); StrangerShots.drive(t, StrangerShots::sceneAlleyEye); }));
        // the same with the real Stranger on the server: checks the book and the pen arrive (the film's client runs
        // slower than its server, so its picture runs behind; the eye film above is the one to watch)
        out.add(new VisualCheck.Shot("showcase_stranger_alley_live", 40, ShowcaseShots::strangerAlleyStage,
                new Vec3(0.5, B.getY() + 2.62, 4.1), 180, 14, false, 12 + StrangerEntity.GIVE_AT + 60, ShowcaseShots::strangerAlley));
        out.add(new VisualCheck.Shot("showcase_stranger_alley_side", 40, ShowcaseShots::strangerAlleySet,
                new Vec3(0.95, B.getY() + 2.25, 6.3), 178.5f, 6.5f, false, StrangerShots.CLICK + StrangerEntity.GIVE_AT + 50,
                (l, t) -> StrangerShots.drive(t, StrangerShots::sceneAlley)));
        // the chosen village piece, the covered passage, as built in each village type at dusk with him seated in it;
        // and a film of finding him there and clicking him, the scene playing in the real passage
        for (String type : com.fimkov.witchsatelier.worldgen.StrangerPassage.TYPES)
            out.add(new VisualCheck.Shot("showcase_passage_" + type, 50, l -> passageVillage(l, type, true),
                    new Vec3(2.4, B.getY() + 2.62, 11.5), 175, 7, false));
        out.add(new VisualCheck.Shot("showcase_passage_film", 50, l -> passageVillage(l, "plains", true),
                new Vec3(1.0, B.getY() + 2.62, 9.5), 180, 6, false, 64 + StrangerEntity.GIVE_AT + 60, ShowcaseShots::passageFilm));
        // where the Stranger could sit in a Minecraft village: three ideas, one still each (not built into the game)
        out.add(new VisualCheck.Shot("showcase_village_a_passage", 50, ShowcaseShots::villagePassage,
                new Vec3(0.5, B.getY() + 2.62, 10.5), 180, 9, false));
        out.add(new VisualCheck.Shot("showcase_village_b_festival", 50, ShowcaseShots::villageFestival,
                new Vec3(0.5, B.getY() + 3.3, 6.8), 180, 13, false));
        out.add(new VisualCheck.Shot("showcase_village_c_canopy", 50, ShowcaseShots::villageCanopy,
                new Vec3(4.5, B.getY() + 2.62, 9.5), 160, 8, false));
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
            mc.options.fov().set(n == 3 ? 72 : n == 6 ? 66 : n == 4 ? 52 : n == 5 ? 44 : n == 7 ? 46 : n == 8 ? 50 : 70);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            StrangerShots.dress = n == 5;
            gone(mc);
            if (n != 5 && n != 8) StrangerShots.gone(mc);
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
            case 8 -> { }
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

    /**
     * A back alley at dusk, after the anime's: tall walls of old stone, cobbles, stone stairs up to an arched way at
     * the back, a round barred drain, a lantern. The Stranger sits at the back facing the mouth.
     */
    private static void strangerAlleySet(ServerLevel l) {
        scene(l, 8);
        RandomSource r = RandomSource.create(31);
        // clear a block of the meadow and lay the alley's cobbles
        box(l, -14, 1, -8, 15, 16, 26, Blocks.AIR);
        for (var old : l.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, new AABB(B).inflate(40))) old.discard();
        for (int x = -14; x <= 15; x++) for (int z = -8; z <= 26; z++) {
            float p = r.nextFloat();
            set(l, x, 0, z, p < 0.55f ? Blocks.COBBLESTONE : p < 0.75f ? Blocks.ANDESITE : p < 0.9f ? Blocks.STONE : Blocks.MOSSY_COBBLESTONE);
        }
        // the houses whose backs make the alley, their fronts on the festival street, and the row across the street
        house(l, -13, 3, -3, 11, 5, true, Direction.SOUTH, Blocks.SPRUCE_PLANKS);
        house(l, 4, 3, 14, 11, 5, true, Direction.SOUTH, Blocks.OAK_PLANKS);
        house(l, -13, 19, -5, 25, 4, true, Direction.NORTH, Blocks.OAK_PLANKS);
        house(l, -3, 19, 5, 25, 5, true, Direction.NORTH, Blocks.SPRUCE_PLANKS);
        house(l, 7, 19, 14, 25, 4, true, Direction.NORTH, Blocks.OAK_PLANKS);
        for (int[] c : new int[][]{{-8, 7}, {9, 7}, {-9, 22}, {1, 22}, {10, 22}})
            set(l, c[0], 2, c[1], Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));
        // the walls: stone bricks, cracked and mossy here and there, cobble footings
        Block[] stone = {Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.COBBLESTONE};
        for (int z = -4; z <= 11; z++) for (int y = 1; y <= 9; y++) {
            int top = 7 + (z * 5 % 3);
            if (y > top) continue;
            set(l, -2, y, z, y == 1 ? Blocks.COBBLESTONE : stone[r.nextInt(stone.length)]);
            set(l, 3, y, z, y == 1 ? Blocks.COBBLESTONE : stone[r.nextInt(stone.length)]);
        }
        for (int x = -2; x <= 3; x++) for (int y = 1; y <= 9; y++) set(l, x, y, -3, stone[r.nextInt(stone.length)]);
        // the stairs up along the left wall (as seen from the mouth) to an arched way through the back
        for (int k = 0; k < 4; k++) {
            set(l, 2, 1 + k, 1 - k, stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, false).setValue(StairBlock.FACING, Direction.NORTH));
            for (int y = 1; y < 1 + k; y++) set(l, 2, y, 1 - k, Blocks.STONE_BRICKS);
        }
        set(l, 2, 4, -3, Blocks.AIR);
        set(l, 2, 5, -3, Blocks.AIR);
        set(l, 2, 6, -3, Blocks.AIR);
        set(l, 2, 7, -3, stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, true));
        // the round drain in the wall by the ground, barred
        set(l, 3, 1, 3, Blocks.IRON_BARS);
        set(l, 3, 2, 3, stair(Blocks.STONE_BRICK_STAIRS, Direction.WEST, true));
        // small barred windows high up, a lantern on a chain, vines
        for (int z : new int[]{0, 6}) set(l, -2, 5, z, Blocks.IRON_BARS);
        set(l, 3, 6, 7, Blocks.IRON_BARS);
        set(l, 0, 6, -2, Blocks.CHAIN);
        set(l, 0, 5, -2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        set(l, 0, 7, -2, Blocks.STONE_BRICK_WALL);
        for (int y = 3; y <= 6; y++) set(l, -1, y, 9, Blocks.VINE.defaultBlockState().setValue(VineBlock.WEST, true));
        set(l, 1, 1, 9, Blocks.BARREL);
        set(l, -1, 1, 4, Blocks.FLOWER_POT);
        for (var old : l.getEntitiesOfClass(StrangerEntity.class, new AABB(B).inflate(24))) old.discard();
        l.setDayTime(12500);
    }

    /** Lantern strings across a street between z0 and z1, banners on the fronts, stalls and flowers along it. */
    private static void festivalStreet(ServerLevel l, int z0, int z1, int x0, int x1) {
        Block[] banners = {Blocks.RED_WALL_BANNER, Blocks.YELLOW_WALL_BANNER, Blocks.LIGHT_BLUE_WALL_BANNER, Blocks.WHITE_WALL_BANNER, Blocks.LIME_WALL_BANNER};
        for (int z = z0 + 1, k = 0; z <= z1 - 1; z += 2, k++) {
            int y = 6 - (k & 1);
            for (int x = x0; x <= x1; x++) {
                set(l, x, y, z, Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.X));
                if ((x + k * 2 + 30) % 3 == 0) set(l, x, y - 1, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            }
        }
        for (int x = x0 + 1; x <= x1 - 1; x += 3) {
            if (air(l, x, 3, z0)) set(l, x, 3, z0, banners[(x + 40) % banners.length].defaultBlockState().setValue(WallBannerBlock.FACING, Direction.SOUTH));
            if (air(l, x + 1, 3, z1)) set(l, x + 1, 3, z1, banners[(x + 42) % banners.length].defaultBlockState().setValue(WallBannerBlock.FACING, Direction.NORTH));
        }
        Block[] awning = {Blocks.RED_WOOL, Blocks.YELLOW_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.WHITE_WOOL};
        for (int sx = x0 + 2; sx <= x1 - 2; sx += 5) {
            if (sx >= -3 && sx <= 4) continue;
            int z = z1 - 1;
            for (int dx = -1; dx <= 1; dx++) {
                set(l, sx + dx, 3, z, awning[(dx + 1 + sx + 40) & 3]);
                set(l, sx + dx, 1, z, dx == 0 ? Blocks.BARREL : Blocks.OAK_PLANKS);
                if (dx != 0) set(l, sx + dx, 2, z, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
            }
            set(l, sx, 2, z, Blocks.LANTERN);
        }
        for (int x = x0 + 2; x <= x1 - 2; x += 4) if (air(l, x, 1, z0)) set(l, x, 1, z0, x % 8 == 0 ? Blocks.POTTED_RED_TULIP : Blocks.POTTED_OXEYE_DAISY);
    }

    /** Villagers standing about in their professions, adults and children, still. */
    private static void crowd(ServerLevel l, double[][] adults, double[][] kids) {
        net.minecraft.world.entity.npc.VillagerProfession[] jobs = {net.minecraft.world.entity.npc.VillagerProfession.FARMER,
                net.minecraft.world.entity.npc.VillagerProfession.LIBRARIAN, net.minecraft.world.entity.npc.VillagerProfession.CLERIC,
                net.minecraft.world.entity.npc.VillagerProfession.SHEPHERD, net.minecraft.world.entity.npc.VillagerProfession.FLETCHER,
                net.minecraft.world.entity.npc.VillagerProfession.CARTOGRAPHER, net.minecraft.world.entity.npc.VillagerProfession.BUTCHER};
        int i = 0;
        for (double[] a : adults) villager(l, a, jobs[i++ % jobs.length], false);
        for (double[] a : kids) villager(l, a, net.minecraft.world.entity.npc.VillagerProfession.NONE, true);
    }

    private static void villager(ServerLevel l, double[] at, net.minecraft.world.entity.npc.VillagerProfession job, boolean kid) {
        var v = EntityType.VILLAGER.create(l);
        if (v == null) return;
        float yaw = (float) at[2];
        v.moveTo(B.getX() + at[0], B.getY() + 1, B.getZ() + at[1], yaw, 0);
        v.setNoAi(true);
        v.setYHeadRot(yaw);
        v.setYBodyRot(yaw);
        v.setVillagerData(v.getVillagerData().setType(net.minecraft.world.entity.npc.VillagerType.PLAINS).setProfession(job).setLevel(2));
        if (kid) v.setAge(-24000);
        v.setPersistenceRequired();
        l.addFreshEntity(v);
    }

    // ------------------------------------------------------------------- where the Stranger could sit in a village

    /** A plain village patch: grass, a dirt road along z, and nobody else's things. */
    private static void villageGround(ServerLevel l, long time) {
        scene(l, 8);
        box(l, -16, 1, -14, 17, 18, 20, Blocks.AIR);
        for (var old : l.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, new AABB(B).inflate(40))) old.discard();
        for (var old : l.getEntitiesOfClass(StrangerEntity.class, new AABB(B).inflate(40))) old.discard();
        RandomSource r = RandomSource.create(5);
        for (int x = -16; x <= 17; x++) for (int z = -14; z <= 20; z++) {
            set(l, x, 0, z, Blocks.GRASS_BLOCK);
            set(l, x, -1, z, Blocks.DIRT);
            if (r.nextFloat() < 0.12f) set(l, x, 1, z, Blocks.SHORT_GRASS);
        }
        for (int x = -16; x <= 17; x++) for (int z = 3; z <= 5; z++) { set(l, x, 0, z, Blocks.DIRT_PATH); set(l, x, 1, z, Blocks.AIR); }
        l.setDayTime(time);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            mc.options.fov().set(60);
            // the films' client-only Stranger and stand-in are not part of these sets
            StrangerShots.gone(mc);
        });
    }

    /**
     * The covered passage as worldgen builds it, between two of that village type's own small houses on a street at
     * dusk, with the Stranger sat in it by the same code the spawner uses. The passage opens south onto the street
     * (z 3 to 5), turned half round from its template, its mouth at z 2.
     */
    private static void passageVillage(ServerLevel l, String type, boolean stranger) {
        villageGround(l, 12900);
        Block ground = switch (type) {
            case "desert" -> Blocks.SAND;
            case "snowy" -> Blocks.SNOW_BLOCK;
            default -> Blocks.GRASS_BLOCK;
        };
        Block street = type.equals("desert") ? Blocks.SMOOTH_SANDSTONE : Blocks.DIRT_PATH;
        for (int x = -16; x <= 17; x++) for (int z = -14; z <= 20; z++) {
            boolean onStreet = z >= 3 && z <= 5;
            set(l, x, 0, z, onStreet ? street : ground);
            set(l, x, 1, z, type.equals("snowy") && !onStreet ? Blocks.SNOW : Blocks.AIR);
        }
        var templates = l.getStructureManager();
        var turn = net.minecraft.world.level.block.Rotation.CLOCKWISE_180;
        BlockPos origin = B.offset(3, 0, 2);
        var jigsaw = net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor.INSTANCE;
        templates.get(com.fimkov.witchsatelier.worldgen.StrangerPassage.template(type)).ifPresent(t -> t.placeInWorld(l, origin, origin,
                new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings().setRotation(turn).addProcessor(jigsaw),
                l.random, 2));
        // a small house of the type either side, its door turned to the street
        String[] houses = {type + "_small_house_1", type + "_small_house_2"};
        for (int k = 0; k < 2; k++) {
            var id = ResourceLocation.withDefaultNamespace("village/" + type + "/houses/" + houses[k]);
            var t = templates.get(id).orElse(null);
            if (t == null) continue;
            var base = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings();
            Direction door = Direction.SOUTH;
            for (var info : t.filterBlocks(BlockPos.ZERO, base, Blocks.JIGSAW))
                if (info.nbt() != null && info.nbt().getString("name").equals("minecraft:building_entrance"))
                    door = JigsawBlock.getFrontFacing(info.state());
            net.minecraft.world.level.block.Rotation rot = net.minecraft.world.level.block.Rotation.NONE;
            for (var r : net.minecraft.world.level.block.Rotation.values()) if (r.rotate(door) == Direction.SOUTH) rot = r;
            var settings = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings().setRotation(rot).addProcessor(jigsaw);
            var box = t.getBoundingBox(settings, BlockPos.ZERO);
            int x = k == 0 ? B.getX() - 3 - box.maxX() : B.getX() + 4 - box.minX();
            BlockPos at = new BlockPos(x, B.getY(), B.getZ() + 2 - box.maxZ());
            t.placeInWorld(l, at, at, settings, l.random, 2);
        }
        // the flowers the clearing knocked loose
        for (var item : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(B).inflate(40))) item.discard();
        if (stranger) {
            var seat = com.fimkov.witchsatelier.worldgen.StrangerPassage.seat(origin, turn);
            var s = com.fimkov.witchsatelier.registry.ModEntities.STRANGER.get().spawn(l, BlockPos.containing(seat.at()),
                    net.minecraft.world.entity.MobSpawnType.EVENT);
            if (s != null) s.sitAt(seat.at(), seat.yaw());
        }
        l.setDayTime(12900);
    }

    /**
     * Finding him there: in from the street, along the passage to a few blocks before him, a click on him, and the
     * scene from that click, played by the real Stranger in the real passage. Logs whether the book and pen came.
     */
    private static void passageFilm(ServerLevel level, int t) {
        var player = VisualCheck.player(level.getServer());
        if (player == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (t == 1) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
            player.getInventory().clearContent();
            player.getPersistentData().remove(StrangerEntity.GIFT_TAG);
        }
        if (t >= 8 && t < 50) mc.execute(() -> mc.options.keyUp.setDown(t < 46));
        if (t == 64) {
            player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            for (var s : level.getEntitiesOfClass(StrangerEntity.class, player.getBoundingBox().inflate(8)))
                s.mobInteract(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        if (t == 64 + StrangerEntity.GIVE_AT + 40) {
            boolean gift = player.getPersistentData().getBoolean(StrangerEntity.GIFT_TAG);
            boolean pen = player.getInventory().hasAnyMatching(stack -> stack.is(ModItems.INK_PEN.get()));
            boolean book = player.getInventory().hasAnyMatching(stack -> stack.is(ModItems.GRIMOIRE.get()));
            WitchsAtelier.LOGGER.info("[visualcheck] Passage scene {}: gift={}, book={}, pen={}",
                    gift && pen && book ? "confirmed" : "failed", gift, book, pen);
        }
    }

    /**
     * Option A, a village piece: two houses built with a covered passage between them, a real narrow alley in the
     * village. The Stranger sits at its back by his trunk, under the one lantern.
     */
    private static void villagePassage(ServerLevel l) {
        villageGround(l, 12700);
        house(l, -10, -8, -3, 0, 4, false, Direction.SOUTH, Blocks.OAK_PLANKS);
        house(l, 4, -8, 11, 0, 4, false, Direction.SOUTH, Blocks.SPRUCE_PLANKS);
        // the passage: a cobbled floor, stone side walls, a plank ceiling and a stair-edged eave at the mouth
        for (int x = -2; x <= 3; x++) for (int z = -8; z <= 1; z++) {
            set(l, x, 0, z, (x + z) % 3 == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE);
            if (x == -2 || x == 3) for (int y = 1; y <= 4; y++) set(l, x, y, z, y == 1 ? Blocks.COBBLESTONE : Blocks.STONE_BRICKS);
            else set(l, x, 5, z, Blocks.SPRUCE_PLANKS);
        }
        for (int x = -2; x <= 3; x++) {
            set(l, x, 5, 2, stair(Blocks.SPRUCE_STAIRS, Direction.NORTH, false));
            set(l, x, 4, 1, x == -2 || x == 3 ? Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState() : Blocks.SPRUCE_TRAPDOOR.defaultBlockState()
                    .setValue(TrapDoorBlock.HALF, Half.TOP).setValue(TrapDoorBlock.FACING, Direction.SOUTH).setValue(TrapDoorBlock.OPEN, true));
        }
        for (int x = -1; x <= 2; x++) set(l, x, 1, -8, Blocks.STONE_BRICKS);
        box(l, -1, 2, -8, 2, 4, -8, Blocks.STONE_BRICKS);
        set(l, 1, 4, -4, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        set(l, -1, 1, -7, Blocks.BARREL);
        set(l, 2, 1, -1, Blocks.FLOWER_POT);
        StrangerShots.place(l, 0.5, -4.5, 0, true);
        crowd(l, new double[][]{{-5.5, 4.2, 200}, {8.5, 3.6, 150}}, new double[][]{{6.5, 5.6, -30}});
    }

    /**
     * Option B, a festival night: the village decks its street with lanterns, banners and stalls for a night, and the
     * Stranger sits in the dark gap between two houses off it.
     */
    private static void villageFestival(ServerLevel l) {
        villageGround(l, 13600);
        house(l, -11, -9, -2, -1, 4, true, Direction.SOUTH, Blocks.OAK_PLANKS);
        house(l, 3, -9, 12, -1, 5, true, Direction.SOUTH, Blocks.SPRUCE_PLANKS);
        house(l, -12, 8, -3, 15, 4, true, Direction.NORTH, Blocks.SPRUCE_PLANKS);
        house(l, 4, 8, 13, 15, 4, true, Direction.NORTH, Blocks.OAK_PLANKS);
        for (int[] c : new int[][]{{-6, -5}, {7, -5}, {-7, 11}, {8, 11}}) set(l, c[0], 2, c[1], Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));
        for (int x = -16; x <= 17; x++) for (int z = 0; z <= 7; z++) { set(l, x, 0, z, Blocks.DIRT_PATH); set(l, x, 1, z, Blocks.AIR); }
        festivalStreet(l, 0, 7, -12, 13);
        // the gap between the two houses: dark, just the light off the street
        for (int z = -9; z <= -1; z++) for (int x = -1; x <= 2; x++) set(l, x, 0, z, Blocks.COARSE_DIRT);
        set(l, -1, 1, -9, Blocks.BARREL);
        StrangerShots.place(l, 0.5, -4.5, 0, true);
        crowd(l, new double[][]{{-6.5, 3.5, 90}, {-4.6, 4.1, -90}, {5.5, 2.8, 200}, {8.6, 4.6, 120}, {10.5, 3, -60}, {-9.5, 5.2, 30}},
                new double[][]{{6.6, 4.1, 0}, {-2.4, 5.6, 170}});
    }

    /**
     * Option C, his own stall: at the edge of a village, a pitched cloth canopy on poles over his trunk and a lantern
     * (here built of blocks for the mock; in the game it would be drawn with him and gone with him).
     */
    private static void villageCanopy(ServerLevel l) {
        villageGround(l, 12700);
        house(l, -12, -12, -5, -5, 4, true, Direction.SOUTH, Blocks.OAK_PLANKS);
        house(l, 8, -13, 15, -6, 4, false, Direction.WEST, Blocks.SPRUCE_PLANKS);
        house(l, -14, 9, -7, 15, 4, true, Direction.NORTH, Blocks.OAK_PLANKS);
        set(l, -8, 2, -8, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));
        // the canopy: four poles, a ridge, and the cloth falling to both sides in purple and black
        for (int[] c : new int[][]{{-1, -2}, {2, -2}, {-1, 1}, {2, 1}}) for (int y = 1; y <= 3; y++) set(l, c[0], y, c[1], Blocks.DARK_OAK_FENCE);
        for (int x = -2; x <= 3; x++) {
            set(l, x, 5, -1, Blocks.PURPLE_WOOL);
            set(l, x, 5, 0, Blocks.PURPLE_WOOL);
            set(l, x, 4, -2, stair(Blocks.DARK_OAK_STAIRS, Direction.SOUTH, false));
            set(l, x, 4, 1, stair(Blocks.DARK_OAK_STAIRS, Direction.NORTH, false));
            set(l, x, 4, -3, Blocks.BLACK_WOOL);
            set(l, x, 4, 2, Blocks.BLACK_WOOL);
        }
        set(l, 0, 4, -1, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        for (int x = -1; x <= 2; x++) for (int z = -2; z <= 1; z++) set(l, x, 0, z, Blocks.COARSE_DIRT);
        StrangerShots.place(l, 0.5, -0.5, 20, true);
        crowd(l, new double[][]{{-6.5, 4.0, 60}, {9.5, 4.4, 120}}, new double[][]{{3.6, 3.5, 190}});
    }

    private static void noFlight(ServerLevel level) {
        var player = VisualCheck.player(level.getServer());
        if (player == null) return;
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.getPersistentData().putBoolean(StrangerEntity.GIFT_TAG, true);
    }

    private static void strangerAlleyStage(ServerLevel level) {
        strangerAlleySet(level);
        StrangerShots.place(level, 0.5, 0.5, 0, true);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.options.fov().set(62));
    }

    /**
     * The scene as a player meets it: the real Stranger on the server and the player's own eyes. The player stands
     * before him and clicks him; from there the scene has the camera and the keys.
     */
    private static void strangerAlley(ServerLevel level, int t) {
        var player = VisualCheck.player(level.getServer());
        if (player == null) return;
        if (t == 1) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
            player.getInventory().clearContent();
        }
        if (t == 12) {
            player.getPersistentData().remove(StrangerEntity.GIFT_TAG);
            player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            for (var s : level.getEntitiesOfClass(StrangerEntity.class, player.getBoundingBox().inflate(8)))
                s.mobInteract(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        if (t == 12 + StrangerEntity.GIVE_AT + 40) {
            boolean gift = player.getPersistentData().getBoolean(StrangerEntity.GIFT_TAG);
            boolean pen = player.getInventory().hasAnyMatching(stack -> stack.is(ModItems.INK_PEN.get()));
            boolean book = player.getInventory().hasAnyMatching(stack -> stack.is(ModItems.GRIMOIRE.get()));
            WitchsAtelier.LOGGER.info("[visualcheck] Stranger scene {}: gift={}, book={}, pen={}",
                    gift && pen && book ? "confirmed" : "failed", gift, book, pen);
        }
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
