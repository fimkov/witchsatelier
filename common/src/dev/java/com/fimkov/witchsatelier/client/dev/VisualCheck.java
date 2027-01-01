package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.ArcaneLensBlock;
import com.fimkov.witchsatelier.block.GlowstonePathBlock;
import com.fimkov.witchsatelier.block.StatueBlock;
import com.fimkov.witchsatelier.block.sealed.SealedBlock;
import com.fimkov.witchsatelier.client.ClientDrawing;
import com.fimkov.witchsatelier.client.PageScreen;
import com.fimkov.witchsatelier.client.PennantRibbons;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModFeatures;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.RenderFrameEvent;
import com.fimkov.witchsatelier.platform.Events;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class VisualCheck {
    public record Shot(String name, int delay, Consumer<ServerLevel> setup, Vec3 eye, float yaw, float pitch, boolean firstPerson,
                int film, BiConsumer<ServerLevel, Integer> during) {
        public Shot(String name, int delay, Consumer<ServerLevel> setup, Vec3 eye, float yaw, float pitch, boolean firstPerson) {
            this(name, delay, setup, eye, yaw, pitch, firstPerson, 0, null);
        }
    }

    /** Scene steps the server takes some ticks after a shot is set up. */
    private record Later(int at, Runnable run) {}

    private static final List<Later> LATER = new java.util.concurrent.CopyOnWriteArrayList<>();

    static void later(ServerLevel l, int ticks, Runnable run) {
        LATER.add(new Later(l.getServer().getTickCount() + ticks, run));
    }

    private static FilmRecorder recorder;
    private static int filmTick;

    private static final List<Shot> SHOTS = new ArrayList<>();
    private static int index = -1, timer, ready;
    private static volatile boolean sceneReady;
    static final BlockPos BASE = new BlockPos(0, 220, 0);
    private static final String TEST_WORLD = "WitchcraftVisualTest";

    private static String worldFolder(MinecraftServer server) {
        var p = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
        return p == null ? "" : p.toString();
    }

    private static void cleanup(Minecraft mc, MinecraftServer server) {
        index = Integer.MAX_VALUE / 2;
        timer = -1;
        server.execute(() -> {
            ServerLevel l = server.overworld();
            int blocks = 0;
            for (int x = -20; x <= 20; x++) for (int z = -20; z <= 20; z++) for (int y = 0; y <= 16; y++) {
                BlockPos p = BASE.offset(x, y, z);
                if (!l.getBlockState(p).isAir()) { l.setBlock(p, Blocks.AIR.defaultBlockState(), 2); blocks++; }
            }
            Set<EntityType<?>> ours = Set.of(ModEntities.KNIGHT_MORALIS.get(), ModEntities.BRIMHAT.get(),
                    ModEntities.STRANGER.get());
            var box = new AABB(-48, l.getMinBuildHeight(), -48, 48, l.getMaxBuildHeight(), 48);
            for (var e : l.getEntities((Entity) null, box, en -> !(en instanceof Player)
                    && (ours.contains(en.getType()) || en.getY() > BASE.getY() - 2))) {
                WitchsAtelier.LOGGER.info("[visualcheck] cleanup: removing {} at {}", EntityType.getKey(e.getType()), e.blockPosition());
                e.discard();
            }
            WitchsAtelier.LOGGER.info("[visualcheck] cleanup: {} blocks back to air", blocks);
            mc.execute(mc::stop);
        });
    }

    private VisualCheck() {}

    public static void init() {
        if (System.getProperty("witchsatelier.visualcheck") == null) return;
        Events.on(ClientTickEvent.Post.class, VisualCheck::tick);
        Events.on(RenderFrameEvent.Post.class, e -> {
            if (recorder != null) recorder.frame();
            WaymarkShots.plainFrame(Minecraft.getInstance());
            CrossFrameShots.frame(Minecraft.getInstance());
            frameTimes();
        });
        Events.on(ClientTickEvent.Pre.class, e -> WaymarkShots.plainSegment(Minecraft.getInstance()));
        Events.on(com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent.class, WaymarkShots::onRenderLevel);
        Events.on(com.fimkov.witchsatelier.platform.event.ServerTickEvent.Post.class, e -> {
            int now = e.getServer().getTickCount();
            List<Later> due = LATER.stream().filter(t -> t.at() <= now).toList();
            LATER.removeAll(due);
            due.forEach(t -> t.run().run());
        });

        SHOTS.add(new Shot("glyph_fire", 30, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 14);
            floorGlyph(l, BASE, new GlyphSketch(new Pt(0, 0), 1.4).ring(0, 362).sigil(Sigil.FIRE, 0.8).signs(SignType.COLUMN, 4, Orientation.OUTWARD, 0.4, 45));
        }, new Vec3(0.5, 224.5, 7.5), 180, 25, false));
        SHOTS.add(new Shot("glyph_ward", 30, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 14);
            floorGlyph(l, BASE, new GlyphSketch(new Pt(0, 0), 1.3).ring(0, 362).centerSign(SignType.DIAMOND, 0.8));
        }, new Vec3(0.5, 224.5, 7.5), 180, 25, false));
        SHOTS.add(new Shot("glyph_light", 30, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 14);
            floorGlyph(l, BASE, new GlyphSketch(new Pt(0, 0), 1.2).ring(0, 362).sigil(Sigil.LIGHT, 0.7));
        }, new Vec3(0.5, 224.5, 7.5), 180, 25, false));
        SHOTS.add(new Shot("glyph_ignite", 4, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 14);
            floorGlyph(l, BASE, new GlyphSketch(new Pt(0, 0), 1.6).ring(0, 362).sigil(Sigil.WIND, 0.8).signs(SignType.LEVITATION, 4, Orientation.OUTWARD, 0.4, 45));
        }, new Vec3(0.5, 224.5, 5.5), 180, 40, false));

        SHOTS.add(new Shot("water", 25, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 14);
            for (int y = 1; y <= 4; y++) for (int z = -3; z <= 3; z++) l.setBlock(BASE.offset(-6, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            BlockPos wall = BASE.offset(-6, 2, 0);
            SurfacePlane pw = SurfacePlane.of(wall, Direction.EAST);
            Pt cw = pw.toUV(Vec3.atCenterOf(wall).add(0.5, 0, 0));
            GlyphService.inscribe(l, pw, new GlyphSketch(cw, 1.0).ring(0, 362).sigil(Sigil.WATER, 0.6).signs(SignType.COLUMN, 4, Orientation.OUTWARD, 0.3, 45).strokes, null);
            floorGlyph(l, BASE.offset(3, 0, 0), new GlyphSketch(new Pt(0, 0), 1.2).ring(0, 362).sigil(Sigil.WATER, 0.7).signs(SignType.DISPERSION, 4, Orientation.OUTWARD, 0.35, 45));
        }, new Vec3(0.5, 226, 10), 180, 30, false));

        SHOTS.add(new Shot("creatures", 30, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 14);
            spawn(l, ModEntities.BRIMHAT.get(), BASE.offset(-3, 1, 0));
            spawn(l, ModEntities.KNIGHT_MORALIS.get(), BASE.offset(0, 1, 0));
            spawn(l, ModEntities.STRANGER.get(), BASE.offset(3, 1, 0));
            var pig = EntityType.SHEEP.create(l);
            if (pig != null) {
                pig.moveTo(BASE.getX() + 6.5, BASE.getY() + 1, BASE.getZ() + 0.5, 180, 0);
                l.addFreshEntity(pig);
                StatueBlock.petrify(l, pig);
            }
        }, new Vec3(0.5, 223.2, 8.5), 180, 12, false));

        SHOTS.add(new Shot("contraptions", 20, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 14);
            l.setBlock(BASE.offset(-2, 1, 0), ModBlocks.WASHING_BARREL.get().defaultBlockState().setValue(SealedBlock.LIT, true), 3);
            l.setBlock(BASE.offset(0, 1, 0), ModBlocks.ARCANE_LENS.get().defaultBlockState().setValue(ArcaneLensBlock.FACING, Direction.SOUTH), 3);
            l.setBlock(BASE.offset(2, 1, 0), ModBlocks.VOID_BASIN.get().defaultBlockState(), 3);
            l.setBlock(BASE.offset(4, 1, 0), ModBlocks.INKWELL.get().defaultBlockState(), 3);
            l.setBlock(BASE.offset(-1, 1, 2), ModBlocks.GLOWSTONE_PATH.get().defaultBlockState().setValue(GlowstonePathBlock.LIT, true), 3);
            l.setBlock(BASE.offset(1, 1, 2), ModBlocks.GLOWSTONE_PATH.get().defaultBlockState(), 3);
        }, new Vec3(0.5, 224, 6.5), 180, 28, false));

        SHOTS.add(new Shot("glyph_press", 66, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 10);
            LoaderShots.INSTANCE.stage(l, BASE);
        }, new Vec3(0.5, 222.6, 5.2), 180, 10, false));

        SHOTS.add(new Shot("trees", 60, VisualCheck::grove, new Vec3(0.5, 224.5, 16.5), 180, 8, false));
        SHOTS.add(new Shot("trees_near", 10, l -> {}, new Vec3(-3.5, 223.2, 4.5), 200, -18, false));

        SHOTS.add(new Shot("library", 120, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 16);
            place(l, ModFeatures.LIBRARY.get(), BASE.offset(0, 1, 0));
        }, new Vec3(0.5, 229, 16), 180, 25, false));

        SHOTS.add(new Shot("windowway", 40, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 16);
            for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) {
                l.setBlock(BASE.offset(-6, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                l.setBlock(BASE.offset(6, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
            }
            l.setBlock(BASE.offset(9, 1, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
            l.setBlock(BASE.offset(9, 2, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
            BlockPos a = BASE.offset(-6, 2, 0), b = BASE.offset(6, 2, 0);
            SurfacePlane pa = SurfacePlane.of(a, Direction.EAST), pb = SurfacePlane.of(b, Direction.EAST);
            Pt ca = pa.toUV(Vec3.atCenterOf(a).add(0.5, 0.5, 0)), cb = pb.toUV(Vec3.atCenterOf(b).add(0.5, 0.5, 0));
            GlyphService.inscribe(l, pa, new GlyphSketch(ca, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
            GlyphService.inscribe(l, pb, new GlyphSketch(cb, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
        }, new Vec3(-1.5, 223.2, 0.5), 90, 5, false));

        // two windows of one pair on facing walls, looked into from a few blocks: inside the first, the second's far side
        // shows the first again, and inside that the corridor goes on (windows inside far sides, FarTunnel)
        SHOTS.add(new Shot("windowway_mirror", 80, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 16);
            for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) {
                l.setBlock(BASE.offset(-6, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                l.setBlock(BASE.offset(6, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
            }
            l.setBlock(BASE.offset(0, 1, 2), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
            l.setBlock(BASE.offset(0, 1, -2), Blocks.RED_WOOL.defaultBlockState(), 3);
            BlockPos a = BASE.offset(-6, 2, 0), b = BASE.offset(6, 2, 0);
            SurfacePlane pa = SurfacePlane.of(a, Direction.EAST), pb = SurfacePlane.of(b, Direction.WEST);
            Pt ca = pa.toUV(Vec3.atCenterOf(a).add(0.5, 0.5, 0)), cb = pb.toUV(Vec3.atCenterOf(b).add(-0.5, 0.5, 0));
            GlyphService.inscribe(l, pa, new GlyphSketch(ca, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
            GlyphService.inscribe(l, pb, new GlyphSketch(cb, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
        }, new Vec3(-2.5, 223.2, 0.5), 90, 5, false));
        // the same, walked toward and looked round at, so the corridor is seen from a new eye every frame
        SHOTS.add(new Shot("windowway_mirror_move", 160, l -> {}, new Vec3(-1.5, 223.2, 0.5), 90, 5, false));
        // the same filmed, for a look at the corridor in motion
        SHOTS.add(new Shot("windowway_mirror_film", 40, l -> {}, new Vec3(-1.5, 223.2, 0.5), 90, 5, false, 200, null));

        // two windows of other pairs standing in a far side: each should show where it leads (gold, red), not what
        // stands round it there
        SHOTS.add(new Shot("windowway_nested", 120, VisualCheck::nestedPairs, new Vec3(-1.5, 223.2, 0.5), 90, 5, false));
        SHOTS.add(new Shot("windowway_nested_near", 60, l -> {}, new Vec3(-4.0, 223.2, 0.5), 90, 0, false));
        // a zombie on B's side sees the witch through the window and walks through to her (MobsSeeThrough)
        SHOTS.add(new Shot("windowway_mob", 20, l -> {
            nestedPairs(l);
            var z = EntityType.ZOMBIE.create(l);
            if (z != null) {
                BlockPos at = BASE.offset(77, 1, 1);
                z.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 90, 0);
                z.setPersistenceRequired();
                z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_HELMET));
                l.addFreshEntity(z);
            }
        }, new Vec3(-1.5, 223.2, 0.5), 90, 5, false, 200, (l, t) -> {
            // the harness makes the witch creative for the camera; a creative witch is no prey
            for (var p : l.players()) {
                if (p.isCreative()) p.setGameMode(GameType.SURVIVAL);
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 40, 4));
            }
            if (t % 40 == 0) for (var z : l.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, new net.minecraft.world.phys.AABB(BASE).inflate(100)))
                WitchsAtelier.LOGGER.info("[visualcheck] mob t={} at {} lured={} target={}", t, z.blockPosition().subtract(BASE),
                        com.fimkov.witchsatelier.windowway.MobsSeeThrough.lured(z), z.getTarget());
        }));

        // the wall a window opened, from behind: it should stand whole, drawn like the bricks round it
        SHOTS.add(new Shot("wwsides_behind", 40, VisualCheck::namedPair, new Vec3(-9.5, 223.2, 0.5), -90, 5, false));
        // a name tag over a creature seen through the window, as over the one beside it on this side (name tags need the gui)
        SHOTS.add(new Shot("wwsides_names", 40, VisualCheck::namedPair, new Vec3(-1.5, 223.2, 0.5), 90, 5, true));

        SHOTS.add(new Shot("windowway_far", 80, l -> {
            clear(l, BASE, 18);
            wipeFar(l, BASE.offset(72, 0, 0));
            clear(l, BASE.offset(72, 0, 0), 8);
            platform(l, BASE, 16);
            platform(l, BASE.offset(72, 0, 0), 6);
            for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) {
                l.setBlock(BASE.offset(-6, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                l.setBlock(BASE.offset(72, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
            }
            BlockPos far = BASE.offset(72, 0, 0);
            for (int k = -2; k <= 2; k++) l.setBlock(far.offset(5, 1, k), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
            l.setBlock(far.offset(5, 2, 0), Blocks.GLASS.defaultBlockState(), 3);
            l.setBlock(far.offset(4, 1, 2), Blocks.CHEST.defaultBlockState(), 3);
            l.setBlock(far.offset(3, 1, -2), Blocks.WATER.defaultBlockState(), 3);
            l.setBlock(far.offset(4, 2, -1), Blocks.TORCH.defaultBlockState(), 3);
            l.setBlock(far.offset(6, 1, 0), Blocks.OAK_LOG.defaultBlockState(), 3);
            l.setBlock(far.offset(6, 2, 0), Blocks.OAK_LEAVES.defaultBlockState(), 3);
            var pig = net.minecraft.world.entity.EntityType.PIG.create(l);
            if (pig != null) {
                pig.moveTo(far.getX() + 3.5, far.getY() + 1, far.getZ() + 1.5, 120, 0);
                pig.setNoAi(true);
                l.addFreshEntity(pig);
            }
            BlockPos a = BASE.offset(-6, 2, 0), b = BASE.offset(72, 2, 0);
            SurfacePlane pa = SurfacePlane.of(a, Direction.EAST), pb = SurfacePlane.of(b, Direction.EAST);
            Pt ca = pa.toUV(Vec3.atCenterOf(a).add(0.5, 0.5, 0)), cb = pb.toUV(Vec3.atCenterOf(b).add(0.5, 0.5, 0));
            GlyphService.inscribe(l, pa, new GlyphSketch(ca, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
            GlyphService.inscribe(l, pb, new GlyphSketch(cb, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
        }, new Vec3(4.5, 226, 0.5), 90, 25, false));

        SHOTS.add(new Shot("windowway_dense", 200, l -> {
            clear(l, BASE, 18);
            wipeFar(l, BASE.offset(72, 0, 0));
            clear(l, BASE.offset(72, 0, 0), 8);
            platform(l, BASE, 16);
            for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) l.setBlock(BASE.offset(-6, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            BlockPos far = BASE.offset(72, 0, 0);
            var rnd = net.minecraft.util.RandomSource.create(7);
            var kinds = List.of(Blocks.STONE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.COBBLESTONE, Blocks.OAK_LEAVES, Blocks.GLASS, Blocks.IRON_ORE, Blocks.SAND);
            for (int x = -14; x <= 30; x++) for (int z = -30; z <= 30; z++) {
                int top = 1 + (int) (6 + 5 * Math.sin(x * 0.31) * Math.cos(z * 0.23));
                for (int y = -12; y <= top; y++) {
                    if (x < 4 && y > 0) continue;
                    var kind = y == top ? Blocks.GRASS_BLOCK : y > top - 3 ? Blocks.DIRT : kinds.get(rnd.nextInt(kinds.size()));
                    l.setBlock(far.offset(x, y, z), kind.defaultBlockState(), 2);
                }
            }
            for (int t = 0; t < 14; t++) {
                int x = 6 + rnd.nextInt(23), z = -26 + rnd.nextInt(53);
                int top = 1 + (int) (6 + 5 * Math.sin(x * 0.31) * Math.cos(z * 0.23));
                for (int y = 1; y <= 4; y++) l.setBlock(far.offset(x, top + y, z), Blocks.OAK_LOG.defaultBlockState(), 2);
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 3; dy <= 5; dy++)
                    if (Math.abs(dx) + Math.abs(dz) < 4 && !(dx == 0 && dz == 0 && dy < 5))
                        l.setBlock(far.offset(x + dx, top + dy, z + dz), Blocks.OAK_LEAVES.defaultBlockState(), 2);
            }
            for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) l.setBlock(far.offset(0, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
            BlockPos a = BASE.offset(-6, 2, 0), b = BASE.offset(72, 2, 0);
            SurfacePlane pa = SurfacePlane.of(a, Direction.EAST), pb = SurfacePlane.of(b, Direction.EAST);
            Pt ca = pa.toUV(Vec3.atCenterOf(a).add(0.5, 0.5, 0)), cb = pb.toUV(Vec3.atCenterOf(b).add(0.5, 0.5, 0));
            GlyphService.inscribe(l, pa, new GlyphSketch(ca, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
            GlyphService.inscribe(l, pb, new GlyphSketch(cb, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
        }, new Vec3(-2.5, 223.2, 0.5), 90, 5, false));

        // a hub: three windows side by side, each onto a crowded far place; the log holds what each frame cost
        SHOTS.add(new Shot("windowway_hub", 240, l -> {
            clear(l, BASE, 18);
            // windows left at the far wall by earlier runs would pair with these
            GlyphService.eraseArea(l, Vec3.atCenterOf(BASE.offset(72, 2, 0)), 24);
            wipeFar(l, BASE.offset(72, 0, 0));
            platform(l, BASE, 16);
            for (int y = 1; y <= 5; y++) for (int z = -10; z <= 10; z++) l.setBlock(BASE.offset(-6, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            BlockPos far = BASE.offset(72, 0, 0);
            var rnd = net.minecraft.util.RandomSource.create(11);
            // leaves that keep: falling away they would change the far place every tick and measure meshing instead
            var leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
            var kinds = List.of(Blocks.STONE.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(), leaves,
                    Blocks.GLASS.defaultBlockState(), Blocks.IRON_ORE.defaultBlockState(), Blocks.SAND.defaultBlockState());
            for (int x = -14; x <= 30; x++) for (int z = -30; z <= 30; z++) {
                int top = 1 + (int) (6 + 5 * Math.sin(x * 0.31) * Math.cos(z * 0.23));
                for (int y = -12; y <= top; y++) {
                    if (x < 4 && y > 0) continue;
                    var kind = y == top ? Blocks.GRASS_BLOCK.defaultBlockState() : y > top - 3 ? Blocks.DIRT.defaultBlockState() : kinds.get(rnd.nextInt(kinds.size()));
                    l.setBlock(far.offset(x, y, z), kind, 2);
                }
            }
            for (int y = 1; y <= 5; y++) for (int z = -10; z <= 10; z++) l.setBlock(far.offset(0, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
            // one window every five server ticks, each open before the next is written, so each pairs with the one before
            for (int i = 0; i < 6; i++) {
                int k = i / 2;
                boolean side = i % 2 == 1;
                LATER.add(new Later(l.getServer().getTickCount() + 5 * i, () -> hubWindow(l, k, side)));
            }
        }, new Vec3(5.5, 223.2, 0.5), 90, 3, false));
        // the same hub walked past and looked round at, so the far sides are seen from a new eye every frame
        SHOTS.add(new Shot("windowway_hub_move", 200, l -> {}, new Vec3(5.5, 223.2, 0.5), 90, 3, false));

        // the magic round a far window, seen through its pair: a lit glyph, its lamp and the motes round it
        SHOTS.add(new Shot("windowway_fx", 80, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 16);
            for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) {
                l.setBlock(BASE.offset(-6, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                l.setBlock(BASE.offset(6, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
            }
            floorGlyph(l, BASE.offset(9, 0, 0), new GlyphSketch(new Pt(0, 0), 1.2).ring(0, 362).sigil(Sigil.LIGHT, 0.7));
            BlockPos a = BASE.offset(-6, 2, 0), b = BASE.offset(6, 2, 0);
            SurfacePlane pa = SurfacePlane.of(a, Direction.EAST), pb = SurfacePlane.of(b, Direction.EAST);
            Pt ca = pa.toUV(Vec3.atCenterOf(a).add(0.5, 0.5, 0)), cb = pb.toUV(Vec3.atCenterOf(b).add(0.5, 0.5, 0));
            GlyphService.inscribe(l, pa, new GlyphSketch(ca, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
            GlyphService.inscribe(l, pb, new GlyphSketch(cb, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
        }, new Vec3(-2.5, 223.2, 0.5), 90, 8, false));

        SHOTS.add(new Shot("windowway_small", 40, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 16);
            for (int y = 1; y <= 3; y++) for (int k = -1; k <= 1; k++) {
                l.setBlock(BASE.offset(-6, y, k), Blocks.DIRT.defaultBlockState(), 3);
                l.setBlock(BASE.offset(k, y, 10), Blocks.DIRT.defaultBlockState(), 3);
            }
            l.setBlock(BASE.offset(0, 1, 5), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
            l.setBlock(BASE.offset(0, 2, 5), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
            l.setBlock(BASE.offset(3, 1, 3), Blocks.RED_WOOL.defaultBlockState(), 3);
            BlockPos a = BASE.offset(-6, 2, 0), b = BASE.offset(0, 2, 10);
            SurfacePlane pa = SurfacePlane.of(a, Direction.EAST), pb = SurfacePlane.of(b, Direction.NORTH);
            Pt ca = pa.toUV(Vec3.atCenterOf(a).add(0.5, 0, 0)), cb = pb.toUV(Vec3.atCenterOf(b).add(0, 0, -0.5));
            GlyphService.inscribe(l, pa, new GlyphSketch(ca, 1.4).ring(0, 362).centerSign(SignType.WINDOW, 0.8).strokes, null);
            GlyphService.inscribe(l, pb, new GlyphSketch(cb, 1.4).ring(0, 362).centerSign(SignType.WINDOW, 0.8).strokes, null);
        }, new Vec3(-1.5, 222.6, 0.5), 90, 8, false));

        SHOTS.add(new Shot("gear", 20, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 12);
            Item[][] sets = {
                    {ModItems.WITCH_HAT.get(), null, null, net.minecraft.world.item.Items.LEATHER_BOOTS},
                    {ModItems.APPRENTICE_HAT.get(), ModItems.MIRROR_MANTLE.get(), null, null},
                    {ModItems.BRIMHAT_HAT.get(), null, null, null},
                    {null, ModItems.MIRROR_MANTLE.get(), null, null},
                    {ModItems.WITCH_HAT.get(), ModItems.MIRROR_MANTLE.get(), null, null}};
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            for (int i = 0; i < sets.length; i++) {
                var stand = EntityType.ARMOR_STAND.create(l);
                if (stand == null) continue;
                stand.moveTo(BASE.getX() - 4 + i * 2 + 0.5, BASE.getY() + 1, BASE.getZ() + 0.5, (i - 2) * -14, 0);
                for (int s = 0; s < 4; s++) if (sets[i][s] != null) stand.setItemSlot(slots[s], new ItemStack(sets[i][s]));
                l.addFreshEntity(stand);
            }
            Item[] shown = {ModItems.CAPTURE_PENNANT.get(), ModItems.TENT_STAFF.get(), ModItems.RAINCLEAVER.get(),
                    ModItems.SNUGSTONE.get(), ModItems.VAPOR_BUBBLE.get(), ModItems.LIGHT_TRACER_BANGLE.get(), ModItems.GRIMOIRE.get()};
            for (int i = 0; i < shown.length; i++) {
                BlockPos wall = BASE.offset(-4 + i, 2 + (i % 2), -2);
                l.setBlock(wall, Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
                l.setBlock(wall.below(), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
                var frame = new ItemFrame(l, wall.south(), Direction.SOUTH);
                frame.setItem(new ItemStack(shown[i]), false);
                l.addFreshEntity(frame);
            }
        }, new Vec3(0.5, 222.9, 4.6), 180, 8, false));

        SHOTS.add(new Shot("hands", 20, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 10);
        }, new Vec3(0.5, 222.62, 0.5), 180, 30, true));
        grimoireShots();
        longPageShots();
        pennantShots();
        bookHandShots();
        locateShot();
        visitShots();
        imaginedShot();
        appleShots();

        for (String[] v : new String[][]{{"forbidden", "0"}, {"forbidden", "1"}, {"forbidden", "2"}, {"forbidden", "3"}, {"forbidden", "4"}, {"forbidden", "5"}, {"wind", "5"}, {"waters", "4"}, {"earth", "6"}, {"flame", "1"}, {"imagined_ring", "0"}, {"primer", "0"}, {"primer", "1"}, {"primer", "2"}, {"primer", "3"}, {"self_defence", "0"}, {"self_defence", "1"}, {"self_defence", "2"}, {"self_defence", "3"}, {"self_defence", "4"}, {"self_defence", "5"}, {"self_defence", "7"}}) {
            SHOTS.add(new Shot("volume_" + v[0] + "_" + v[1], 30, l -> {
                ServerPlayer p = player(l.getServer());
                if (p == null) return;
                var vol = v[0].equals("forbidden") ? GlyphLibrary.FORBIDDEN_BOOK
                        : v[0].equals("imagined_ring") ? GlyphLibrary.RING_NOTES
                        : v[0].equals("primer") ? GlyphLibrary.PRIMER
                        : GlyphLibrary.VOLUMES.stream().filter(x -> x.id().equals(v[0])).findFirst().orElseThrow();
                p.setItemSlot(EquipmentSlot.MAINHAND, GlyphLibrary.volumeBook(vol, RandomSource.create(3)));
            }, new Vec3(0.5, 222.6, 0.5), 180, 10, true));
        }

        particleShots();
        pfxShots();

        // a Glyph Plate on and off: off, its ring's gate is slid out and the ring stands open
        SHOTS.add(new Shot("plate_gate", 40, l -> {
            for (int i = 0; i < 2; i++) {
                net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(i * 2, 221, -2);
                l.setBlock(at.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                l.setBlock(at, com.fimkov.witchsatelier.registry.ModBlocks.GLYPH_PLATE.get().defaultBlockState()
                        .setValue(com.fimkov.witchsatelier.block.GlyphPlateBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)
                        .setValue(com.fimkov.witchsatelier.block.GlyphPlateBlock.FACING, net.minecraft.core.Direction.SOUTH), 3);
                if (l.getBlockEntity(at) instanceof com.fimkov.witchsatelier.block.GlyphPlateBlockEntity be) {
                    be.setPage(GlyphLibrary.draw(GlyphLibrary.byName("lantern"), RandomSource.create(5), false, com.fimkov.witchsatelier.glyph.ink.InkType.CONJURING));
                    if (i == 1) be.toggle();
                }
            }
        }, new Vec3(1.5, 222.9, -0.2), 180, 62, true));

        for (int pg = 0; pg < 2; pg++) {
            int open = pg;
            SHOTS.add(new Shot("witch_grimoire_" + pg, 30, l -> {
                ServerPlayer p = player(l.getServer());
                if (p == null) return;
                var book = new ItemStack(ModItems.WITCH_GRIMOIRE.get());
                var rnd = RandomSource.create(4);
                var gp = GlyphPages.blank(16)
                        .withPage(0, GlyphLibrary.draw(GlyphLibrary.byName("fire_bolts"), rnd, false, InkType.CONJURING))
                        .withPage(1, GlyphLibrary.draw(GlyphLibrary.byName("lantern"), rnd, false, InkType.LASTING))
                        .withCurrent(open);
                book.set(ModComponents.GLYPH_PAGES.get(), gp);
                List<String> titles = new ArrayList<>(Collections.nCopies(16, ""));
                List<String> notes = new ArrayList<>(Collections.nCopies(16, ""));
                titles.set(0, "Hailstorm of embers");
                notes.set(0, "Bolts, four of them. Draw the ring wide for more shots.\nCopied off the barn wall at Kalhn.");
                titles.set(1, "#glyph.witchsatelier.lantern");
                book.set(ModComponents.PAGE_TITLES.get(), titles);
                book.set(ModComponents.PAGE_NOTES.get(), notes);
                book.set(ModComponents.KEEPER.get(), p.getGameProfile().getName());
                p.setItemSlot(EquipmentSlot.MAINHAND, book);
                ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
                InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
                p.setItemSlot(EquipmentSlot.OFFHAND, pen);
            }, new Vec3(0.5, 222.6, 0.5), 180, 10, true));
        }

        SHOTS.add(new Shot("wiki_icons_black", 40, l -> {}, new Vec3(0.5, 222.62, 3.5), 180, 10, false));
        SHOTS.add(new Shot("wiki_icons_white", 40, l -> {}, new Vec3(0.5, 222.62, 3.5), 180, 10, false));
        SHOTS.add(new Shot("jei_awakening", 60, l -> {}, new Vec3(0.5, 222.62, 3.5), 180, 10, false));
        SHOTS.add(new Shot("emi_awakening", 40, l -> {}, new Vec3(0.5, 222.62, 3.5), 180, 10, false));

        for (String what : new String[]{"raincleaver", "boots"}) {
            SHOTS.add(new Shot("canvas_" + what, 40, l -> {
                ServerPlayer p = player(l.getServer());
                if (p == null) return;
                ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
                InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
                p.setItemSlot(EquipmentSlot.MAINHAND, pen);
                ItemStack held = what.endsWith("boots") ? new ItemStack(net.minecraft.world.item.Items.LEATHER_BOOTS) : new ItemStack(ModItems.RAINCLEAVER.get());
                if (!what.endsWith("boots")) held.set(ModComponents.DORMANT.get(), true);
                p.setItemSlot(EquipmentSlot.OFFHAND, held);
            }, new Vec3(0.5, 222.62, 0.5), 180, 0, true));
        }
        // a plate drawn on, rubbed, then drawn on again across where the rub ended: the second line must show whole
        SHOTS.add(new Shot("canvas_plate_rub", 130, l -> {
            ServerPlayer p = player(l.getServer());
            if (p == null) return;
            ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
            InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
            p.setItemSlot(EquipmentSlot.MAINHAND, pen);
            p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.GLYPH_PLATE.get()));
        }, new Vec3(0.5, 222.62, 0.5), 180, 0, true));
        for (String what : new String[]{"open", "stroking"}) {
            // a quire in the off hand, the pen only carried: the pen shows in the drawing hand, the arms write
            SHOTS.add(new Shot("penpose_" + what, 40, l -> {
                ServerPlayer p = player(l.getServer());
                if (p == null) return;
                ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
                InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
                p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.PALM_QUIRE.get()));
                p.getInventory().setItem(20, pen);
            }, new Vec3(0.5, 222.62, 0.5), 180, 10, false));
        }
        // the palm quire's quick spell menu, and a page's name on its slip
        for (String what : new String[]{"menu", "name"}) {
            SHOTS.add(new Shot("quire_" + what, 40, l -> {
                clear(l, BASE, 18);
                platform(l, BASE, 10);
                ServerPlayer p = player(l.getServer());
                if (p == null) return;
                String[][] book = {{"fire_bolts", "Firewall"}, {"water_jet", "Watershot"}, {"gathering_wind", ""}, {"lantern", "Light Beam"},
                        {"earthen_wall", "Spike Ring"}, {"crystal_ward", "Mirror Ward"}, {"hurling_gale", "Gale Slash"}, {"water_bolts", ""},
                        {"lantern", "Lantern"}, {"pillar_of_flame", "Firestorm"}, {"rising_earth", "Updraft"}, {"tidal_ring", "Rime"}};
                List<GlyphPages.Page> pages = new java.util.ArrayList<>();
                for (int i = 0; i < 40; i++) pages.add(GlyphLibrary.draw(GlyphLibrary.byName(book[i % book.length][0]), RandomSource.create(i + 3), false, InkType.CONJURING));
                ItemStack quire = new ItemStack(ModItems.PALM_QUIRE.get());
                quire.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.copyOf(pages), what.equals("name") ? 0 : 3));
                for (int i = 0; i < book.length; i++) com.fimkov.witchsatelier.glyph.page.PageService.nameQuirePage(quire, i, book[i][1]);
                p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                p.setItemSlot(EquipmentSlot.OFFHAND, quire);
            }, new Vec3(0.5, 222.62, 0.5), 180, 0, true));
        }
        SHOTS.addAll(SpellFilms.shots());
        SHOTS.addAll(SpellFilms.styleShots());
        SHOTS.addAll(WaymarkShots.shots());
        SHOTS.addAll(CheckShots.shots());
        SHOTS.addAll(RemoteShots.shots());
        SHOTS.addAll(CrossSpeedShots.shots());
        SHOTS.addAll(CrossFrameShots.shots());
        SHOTS.addAll(SheetShots.shots());
        walkingShot();
        traceShot();
    }

    private static void traceShot() {
        SHOTS.add(new Shot("trace", 20, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 10);
            ServerPlayer p = player(l.getServer());
            if (p != null) {
                ItemStack book = GlyphLibrary.grimoireBook(RandomSource.create(5), 4, "pillar_of_flame");
                var gp = book.get(ModComponents.GLYPH_PAGES.get());
                book.set(ModComponents.GLYPH_PAGES.get(), gp.withCurrent(2));
                p.setItemSlot(EquipmentSlot.OFFHAND, book);
                ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
                InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
                p.setItemSlot(EquipmentSlot.MAINHAND, pen);
            }

            SurfacePlane floor = SurfacePlane.of(BASE, Direction.UP);
            Pt at = floor.toUV(new Vec3(0.5, BASE.getY() + 1, 1.5));
            GlyphService.inscribe(l, floor, new GlyphSketch(at, 1.7).ring(200, 420).strokes, null);
        }, new Vec3(0.5, 223.4, 3.5), 180, 50, true));
    }

    private static void walkingShot() {
        SHOTS.add(new Shot("walking", 18, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 14);
            EntityType<?>[] types = {ModEntities.BRIMHAT.get(), ModEntities.STRANGER.get(), ModEntities.KNIGHT_MORALIS.get()};
            for (int i = 0; i < types.length; i++) {
                var m = (Mob) types[i].spawn(l, BASE.offset(-5 + i * 3, 1, -9), MobSpawnType.COMMAND);
                if (m == null) continue;
                m.setTarget(null);
                m.getNavigation().moveTo(BASE.getX() - 5 + i * 3 + 0.5, BASE.getY() + 1, BASE.getZ() + 14, 0.8);
            }
        }, new Vec3(0.5, 222.8, 6.5), 180, 8, false));
    }

    private static void appleShots() {
        for (int[] at : new int[][]{{25}, {100}, {700}}) {
            SHOTS.add(new Shot("apple_" + at[0], at[0], l -> {
                clear(l, BASE, 18);
                platform(l, BASE, 10);
                SurfacePlane floor = SurfacePlane.of(BASE, Direction.UP);
                Pt c = floor.toUV(new Vec3(0.5, BASE.getY() + 1, 0.5));
                var g = new GlyphSketch(c, 1.4).ring(0, 362).sigil(Sigil.APPLE, 1.0);
                GlyphService.inscribe(l, floor, g.strokes, player(l.getServer()));
            }, new Vec3(0.5, 224.2, 3.0), 180, 52, false));
        }
    }

    private static void imaginedShot() {
        SHOTS.add(new Shot("imagined", 20, l -> {
            clear(l, BASE, 18);
            platform(l, BASE, 10);
        }, new Vec3(0.5, 223.2, 4.5), 180, 45, true));
    }

    static Vec3 visitEye;
    /** The yaw and pitch that go with {@link #visitEye}, or null for the shot's own. */
    static float[] visitLook;

    private static void visitShots() {
        for (String k : new String[]{"library_ruin"}) {
            SHOTS.add(new Shot("visit_" + k, 160, l -> {
                var reg = l.registryAccess().registryOrThrow(Registries.STRUCTURE);
                var holder = reg.getHolder(ResourceKey.create(Registries.STRUCTURE,
                        ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, k)));
                var found = holder.isEmpty() ? null : l.getChunkSource().getGenerator().findNearestMapStructure(l, HolderSet.direct(holder.get()), BASE, 100, false);
                if (found == null) { WitchsAtelier.LOGGER.info("[visualcheck] visit {}: none found", k); return; }
                BlockPos at = found.getFirst();
                l.getChunk(at.getX() >> 4, at.getZ() >> 4);
                int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ());
                visitEye = new Vec3(at.getX() + 0.5, y + 14, at.getZ() + 14.5);
                WitchsAtelier.LOGGER.info("[visualcheck] visit {}: {} (ground {})", k, at, y);
            }, new Vec3(0.5, 222.62, 0.5), 180, 40, false));
        }
    }

    private static void locateShot() {
        SHOTS.add(new Shot("locate", 5, l -> {
            var reg = l.registryAccess().registryOrThrow(Registries.STRUCTURE);
            for (String k : new String[]{"library_ruin"}) {
                var holder = reg.getHolder(ResourceKey.create(Registries.STRUCTURE,
                        ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, k)));
                if (holder.isEmpty()) { WitchsAtelier.LOGGER.info("[visualcheck] locate {}: not registered", k); continue; }
                var found = l.getChunkSource().getGenerator().findNearestMapStructure(l, HolderSet.direct(holder.get()), BASE, 100, false);
                WitchsAtelier.LOGGER.info("[visualcheck] locate {}: {}", k, found == null ? "none within range" : found.getFirst());
            }
        }, new Vec3(0.5, 222.62, 0.5), 180, 20, false));
    }

    private static void bookHandShots() {
        for (String hand : new String[]{"book_main", "book_off"}) {
            SHOTS.add(new Shot(hand, 20, l -> {
                clear(l, BASE, 18);
                platform(l, BASE, 10);
                ServerPlayer p = player(l.getServer());
                if (p == null) return;
                ItemStack book = GlyphLibrary.grimoireBook(RandomSource.create(5), 4, "pillar_of_flame");
                p.setItemSlot(EquipmentSlot.MAINHAND, hand.equals("book_main") ? book : new ItemStack(ModItems.INK_PEN.get()));
                p.setItemSlot(EquipmentSlot.OFFHAND, hand.equals("book_off") ? book : ItemStack.EMPTY);
            }, new Vec3(0.5, 222.62, 0.5), 180, 20, true));
        }
    }

    private static void pennantShots() {
        for (String flip : new String[]{"flip_fwd", "flip_back"}) {
            SHOTS.add(new Shot(flip, 30, l -> {
                ServerPlayer p = player(l.getServer());
                if (p != null) p.setItemSlot(EquipmentSlot.MAINHAND, GlyphLibrary.grimoireBook(
                        RandomSource.create(5), 4, "birds_of_light"));
            }, new Vec3(0.5, 222.6, 0.5), 180, 10, true));
        }
        SHOTS.add(new Shot("birdpage", 30, l -> {
            ServerPlayer p = player(l.getServer());
            if (p != null) p.setItemSlot(EquipmentSlot.MAINHAND, GlyphLibrary.grimoireBook(
                    RandomSource.create(5), 4, "birds_of_light"));
        }, new Vec3(0.5, 222.6, 0.5), 180, 10, true));
        for (String name : new String[]{"pennant_hand", "pennant_bind", "pennant_wrap"}) {
            SHOTS.add(new Shot(name, 44, l -> {
                clear(l, BASE, 18);
                platform(l, BASE, 12);
                ServerPlayer p = player(l.getServer());
                if (p != null) {
                    p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CAPTURE_PENNANT.get()));
                    p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                }
                if (!name.equals("pennant_hand")) {
                    var z = EntityType.ZOMBIE.create(l);
                    if (z != null) {
                        z.moveTo(BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() - 5.5, 0, 0);
                        z.setNoAi(true);
                        z.setYBodyRot(0);
                        z.setYHeadRot(0);
                        l.addFreshEntity(z);
                    }
                }
                var k = (Mob) ModEntities.KNIGHT_MORALIS.get().spawn(l, BASE.offset(3, 1, -4), MobSpawnType.COMMAND);
                if (k != null) {
                    k.setNoAi(true);
                    k.setYRot(150);
                    k.setYBodyRot(150);
                    k.setYHeadRot(150);
                }
            }, new Vec3(0.5, 222.62, 1.5), 180, 6, true));
        }
    }

    private static void grimoireShots() {
        for (int pg = 0; pg < 3; pg++) {
            SHOTS.add(new Shot("grimoire_" + pg, 30, l -> {
                ServerPlayer p = player(l.getServer());
                if (p != null) p.setItemSlot(EquipmentSlot.MAINHAND, GlyphLibrary.grimoireBook(
                        RandomSource.create(5), 4, "pillar_of_flame"));
            }, new Vec3(0.5, 222.6, 0.5), 180, 10, true));
        }
    }

    /**
     * Grimoire entries whose text runs past one page at GUI scale 4, and rising_water, whose title is too
     * long for one line on a small page: each is opened and read through every spread.
     */
    static final String[] LONG_PAGES = {"basics", "waymark_window", "page_held_up", "seal_of_obliviation", "petrification",
            "snare_of_flame", "imagined_ring", "forbidden_magic", "wind_underfoot", "swift_soles", "rising_water", "pen_bench", "snugstone", "guidance_orb", "glyph_arrow", "void_basin", "kalhn"};

    static GlyphLibrary.Volume volumeWith(String entry) {
        List<GlyphLibrary.Volume> all = new ArrayList<>(List.of(GlyphLibrary.PRIMER, GlyphLibrary.RING_NOTES, GlyphLibrary.FORBIDDEN_BOOK));
        all.addAll(GlyphLibrary.VOLUMES);
        all.add(new GlyphLibrary.Volume("contraptions", GlyphLibrary.CONTRAPTIONS));
        return all.stream().filter(v -> v.entries().contains(entry)).findFirst().orElseThrow();
    }

    private static void longPageShots() {
        for (String entry : LONG_PAGES) {
            SHOTS.add(new Shot("longpage_" + entry, 30, l -> {
                ServerPlayer p = player(l.getServer());
                if (p != null) p.setItemSlot(EquipmentSlot.MAINHAND, GlyphLibrary.CONTRAPTIONS.contains(entry) && !entry.equals("forbidden_magic") ? GlyphLibrary.contraptionsBook() : GlyphLibrary.volumeBook(volumeWith(entry), RandomSource.create(3)));
            }, new Vec3(0.5, 222.6, 0.5), 180, 10, true));
        }
        for (int at : new int[]{0, GlyphLibrary.CONTRAPTIONS.size() - 1}) {
            SHOTS.add(new Shot("longpage_contents_" + at, 30, l -> {
                ServerPlayer p = player(l.getServer());
                if (p != null) p.setItemSlot(EquipmentSlot.MAINHAND, GlyphLibrary.contraptionsBook());
            }, new Vec3(0.5, 222.6, 0.5), 180, 10, true));
        }
        SHOTS.add(new Shot("longpage_nav", 60, l -> {
            ServerPlayer p = player(l.getServer());
            if (p != null) p.setItemSlot(EquipmentSlot.MAINHAND, GlyphLibrary.volumeBook(volumeWith("waymark_window"), RandomSource.create(3)));
        }, new Vec3(0.5, 222.6, 0.5), 180, 10, true));
    }

    private static final int[] NAV_MOVES = {-1, 1, 1, 1, 1, 1, 1, 1, 1, 1, -1, -1, -1, -1, -1, -1, -1, -1, -1};

    /** Steps the long-page shots: one screenshot per spread, and for the navigation shot a log line per page turn. True when it took over this tick. */
    private static boolean longPageTick(Minecraft mc, MinecraftServer server, Shot now) {
        String name = now.name();
        if (!name.startsWith("longpage_")) return false;
        boolean nav = name.equals("longpage_nav");
        if (name.startsWith("longpage_contents_")) {
            if (timer == 30 && !(mc.screen instanceof PageScreen)) {
                var ps = new PageScreen(InteractionHand.MAIN_HAND, Integer.parseInt(name.substring("longpage_contents_".length())));
                mc.setScreen(ps);
                ps.debugContents();
            }
            return false;
        }
        if (timer == (nav ? 60 : 30) && !(mc.screen instanceof PageScreen)) {
            String entry = nav ? "windowway" : name.substring("longpage_".length());
            mc.setScreen(new PageScreen(InteractionHand.MAIN_HAND, volumeWith(entry).entries().indexOf(entry)));
            return false;
        }
        if (!(mc.screen instanceof PageScreen ps)) return false;
        if (nav) {
            int step = (60 - timer) / 2 - 1;
            if (timer < 60 && timer % 2 == 0 && step >= 0 && step < NAV_MOVES.length) {
                ps.debugTurn(NAV_MOVES[step]);
                WitchsAtelier.LOGGER.info("[visualcheck] nav {} -> entry {} spread {}/{}", NAV_MOVES[step] > 0 ? "forward" : "back",
                        ps.debugPage(), ps.debugPart() + 1, ps.debugParts());
            }
            return false;
        }
        if (timer != 1) return false;
        var held = mc.player.getMainHandItem().get(com.fimkov.witchsatelier.registry.ModComponents.GLYPH_PAGES.get());
        WitchsAtelier.LOGGER.info("[visualcheck] {} page {} strokes {}", name, ps.debugPage(), held == null ? -1 : held.pages().stream().map(q -> q.strokes().size()).toList() + " " + mc.player.getMainHandItem().get(com.fimkov.witchsatelier.registry.ModComponents.GRIMOIRE_ENTRIES.get()));
        var win = mc.getWindow();
        String file = name + "_" + (ps.debugPart() + 1) + "of" + ps.debugParts() + "_s" + (int) win.getGuiScale() + "_"
                + mc.options.languageCode + "_" + win.getWidth() + "x" + win.getHeight();
        Screenshot.grab(mc.gameDirectory, "witchsatelier_" + file + ".png", mc.getMainRenderTarget(), msg -> WitchsAtelier.LOGGER.info("[visualcheck] {}", msg.getString()));
        if (ps.debugPart(ps.debugPart() + 1)) {
            timer = 14;
        } else {
            next(mc, server);
        }
        return true;
    }

    /** WITCHSATELIER_WINDOW=1280x720 shrinks the window before the shots, to see the pages at a small size. */
    private static void windowFromEnv(Minecraft mc) {
        String want = System.getenv("WITCHSATELIER_WINDOW");
        if (want == null || !want.matches("\\d+x\\d+")) return;
        String[] wh = want.split("x");
        mc.getWindow().setWindowed(Integer.parseInt(wh[0]), Integer.parseInt(wh[1]));
        WitchsAtelier.LOGGER.info("[visualcheck] window set to {}", want);
    }

    private static void filter() {
        // items exist only once registration is over, after init() ran in the mod's constructor
        SHOTS.addAll(ItemShots.shots());
        SHOTS.addAll(KnightShots.shots());
        SHOTS.addAll(PennantShots.shots());
        SHOTS.addAll(MiningShots.shots());
        SHOTS.addAll(BookShots.shots());
        SHOTS.addAll(BookAnimShots.shots());
        SHOTS.addAll(DrawScreenShots.shots());
        SHOTS.addAll(DrawFilms.shots());
        SHOTS.addAll(GearShots.shots());
        SHOTS.addAll(GadgetShots.shots());
        SHOTS.addAll(VaporShots.shots());
        SHOTS.addAll(PenAnimShots.shots());
        String want = System.getProperty("witchsatelier.visualcheck", "all");
        if (want.equals("all")) {
            SHOTS.removeIf(s -> s.film() > 0 || ItemShots.owns(s));
            return;
        }
        SHOTS.addAll(InkwellShots.shots());
        SHOTS.addAll(StartShots.shots());
        SHOTS.addAll(MantleShots.shots());
        SHOTS.addAll(ObsidianShots.shots());
        SHOTS.addAll(MirrorShots.shots());
        SHOTS.addAll(RecruitShots.shots());
        SHOTS.addAll(BrimhatShots.shots());
        SHOTS.addAll(StrangerShots.shots());
        SHOTS.addAll(ShowcaseShots.shots());
        SHOTS.addAll(Wa201Shots.shots());
        SHOTS.addAll(ModelShots.shots());
        SHOTS.addAll(HorseShots.shots());
        SHOTS.addAll(StampShots.shots());
        SHOTS.addAll(PenBenchShots.shots());
        TailorShots.add(SHOTS);
        StencilShots.add(SHOTS);
        SHOTS.addAll(GalleryShots.shots());
        SHOTS.addAll(LoaderShots.INSTANCE.shots());
        SHOTS.addAll(CloudShots.shots());
        SHOTS.addAll(BrushbuddyShots.shots());
        SHOTS.addAll(DragonShots.shots());
        SHOTS.addAll(DragonMindShots.shots());
        SHOTS.addAll(LabyrinthShots.shots());
        SHOTS.addAll(SealShots.shots());
        SHOTS.addAll(WayShots.shots());
        SHOTS.addAll(EndShots.shots());
        SHOTS.addAll(FlyShots.shots());
        SHOTS.addAll(WingShots.shots());
        SHOTS.addAll(BreakShots.shots());
        SHOTS.addAll(KalhnShots.shots());
        SHOTS.addAll(WaterDragonShots.shots());
        List<String> keep = Arrays.asList(want.split(","));
        SHOTS.removeIf(s -> keep.stream().noneMatch(k -> s.name().startsWith(k)));
        WitchsAtelier.LOGGER.info("[visualcheck] {} shots kept for {}", SHOTS.size(), keep);
    }

    /**
     * One shot per particle the mod has, each spawned steadily in front of the camera on a clear sky, for judging them one
     * by one: the colour particles in every element's colour, the storybook (cel) ones, and the client's drawn strokes.
     */
    private static void particleShots() {
        Vec3 eye = new Vec3(0.5, 222.6, 0.5);
        double ex = 0.5, ey = 222.4, ez = -3.0;
        int[] elements = {0xFFFF7A1F, 0xFF39B6FF, 0xFFD8A24E, 0xFF9CF5BC, 0xFFCFF3FF, 0xFFFFF0A0, 0xFFD48CFF};
        java.util.LinkedHashMap<String, java.util.function.IntFunction<net.minecraft.core.particles.ParticleOptions>> server = new java.util.LinkedHashMap<>();
        server.put("mote", i -> com.fimkov.witchsatelier.registry.ModParticles.mote(elements[i % elements.length]));
        server.put("spark", i -> com.fimkov.witchsatelier.registry.ModParticles.spark(elements[i % elements.length]));
        server.put("rune", i -> com.fimkov.witchsatelier.registry.ModParticles.rune(elements[i % elements.length]));
        server.put("droplet", i -> com.fimkov.witchsatelier.spell.ElementLook.droplet());
        server.put("spray", i -> com.fimkov.witchsatelier.spell.ElementLook.spray());
        server.put("steam", i -> com.fimkov.witchsatelier.spell.ElementLook.steam());
        server.put("cel_flame", i -> com.fimkov.witchsatelier.fx.Drawn.flame());
        server.put("cel_burst", i -> com.fimkov.witchsatelier.fx.Drawn.burst(1f));
        server.put("cel_smoke", i -> com.fimkov.witchsatelier.fx.Drawn.smoke(1f));
        server.put("cel_cloud", i -> com.fimkov.witchsatelier.fx.Drawn.cloud(1f));
        server.put("cel_splash", i -> com.fimkov.witchsatelier.fx.Drawn.splash());
        server.put("cel_drop", i -> com.fimkov.witchsatelier.fx.Drawn.drop());
        server.put("cel_sickle", i -> com.fimkov.witchsatelier.fx.Drawn.sickle(1f));
        server.put("cel_streak", i -> com.fimkov.witchsatelier.fx.Drawn.streak(1f));
        server.put("cel_star", i -> com.fimkov.witchsatelier.fx.Drawn.star());
        server.put("cel_bolt", i -> com.fimkov.witchsatelier.fx.Drawn.only(com.fimkov.witchsatelier.registry.ModParticles.CEL_BOLT, -1, 1f));
        for (var en : server.entrySet()) {
            var make = en.getValue();
            SHOTS.add(new Shot("particle_" + en.getKey(), 40, VisualCheck::clearPlates, eye, 180, 8, true, 120, (l, t) -> {
                if (t % 2 != 0) return;
                for (int i = 0; i < 7; i++)
                    l.sendParticles(make.apply(i), ex - 1.8 + i * 0.6, ey, ez, 1, 0.08, 0.25, 0.08, 0.01);
            }));
        }
        for (var look : com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.values()) {
            SHOTS.add(new Shot("particle_drawn_" + look.name().toLowerCase(java.util.Locale.ROOT), 40, VisualCheck::clearPlates, eye, 180, 8, true, 120, (l, t) -> {
                if (t % 3 != 0) return;
                Minecraft.getInstance().execute(() -> {
                    for (int i = 0; i < 3; i++)
                        com.fimkov.witchsatelier.client.fx.DrawnFx.spawn(look, ex - 1.2 + i * 1.2, ey, ez, 0, 0.02, 0, -1, 1f);
                });
            }));
        }
    }

    /**
     * The drawn looks as the game spawns them, one film each ("pfx_" shots): single bursts repeated at a calm pace, a glyph
     * ring at a real radius, flames and smoke at a spell's rate. For judging a look as players see it, not as a solid spray.
     */
    private static void pfxShots() {
        Vec3 eye = new Vec3(0.5, 222.6, 0.5);
        double ex = 0.5, ey = 222.4, ez = -3.0;
        record Pfx(String name, java.util.function.IntConsumer tick) {}
        java.util.Random rnd = new java.util.Random(7);
        List<Pfx> all = List.of(
                new Pfx("flame", t -> {
                    if (t % 2 == 0) for (int i = 0; i < 3; i++)
                        com.fimkov.witchsatelier.client.fx.DrawnFx.spawn(com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.FLAME,
                                ex - 1.2 + i * 1.2 + rnd.nextGaussian() * 0.08, ey - 0.3, ez + rnd.nextGaussian() * 0.08,
                                rnd.nextGaussian() * 0.01, 0.03, rnd.nextGaussian() * 0.01, -1, 1f);
                }),
                new Pfx("burst", t -> {
                    if (t % 30 == 5) com.fimkov.witchsatelier.client.fx.DrawnFx.boltImpact(ex - 1.2, ey, ez);
                    if (t % 30 == 15) com.fimkov.witchsatelier.client.fx.DrawnFx.boltImpact(ex, ey, ez);
                    if (t % 30 == 25) com.fimkov.witchsatelier.client.fx.DrawnFx.boltImpact(ex + 1.2, ey, ez);
                }),
                new Pfx("splash", t -> {
                    for (int i = 0; i < 3; i++) if (t % 24 == i * 8)
                        com.fimkov.witchsatelier.client.fx.DrawnFx.spawn(com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.SPLASH,
                                ex - 1.2 + i * 1.2, ey - 0.4, ez, 0, 0, 0, -1, 1f);
                }),
                new Pfx("drop", t -> {
                    if (t % 3 == 0) com.fimkov.witchsatelier.client.fx.DrawnFx.spawn(com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.DROP,
                            ex + (rnd.nextFloat() - 0.5) * 3, ey + 1.6, ez + (rnd.nextFloat() - 0.5) * 1.5, 0, -0.1, 0, -1, 1f);
                }),
                new Pfx("wisp", t -> {
                    for (int i = 0; i < 3; i++) if (t % 9 == i * 3)
                        com.fimkov.witchsatelier.client.fx.DrawnFx.spawn(com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.WISP,
                                ex - 1.2 + i * 1.2, ey - 0.4, ez, rnd.nextGaussian() * 0.01, 0.03, rnd.nextGaussian() * 0.01,
                                i == 1 ? com.fimkov.witchsatelier.fx.Drawn.CLOUD : com.fimkov.witchsatelier.fx.Drawn.SMOKE, 1f);
                }),
                new Pfx("star", t -> {
                    if (t % 4 == 0) com.fimkov.witchsatelier.client.fx.DrawnFx.spawn(com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.STAR,
                            ex + (rnd.nextFloat() - 0.5) * 3, ey + (rnd.nextFloat() - 0.3) * 0.9, ez, 0, 0.01, 0, -1, 0.85f);
                }),
                new Pfx("twinkle", t -> {
                    for (int i = 0; i < 3; i++) if (t % 15 == i * 5)
                        com.fimkov.witchsatelier.client.fx.DrawnFx.spawn(com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.TWINKLE,
                                ex - 1.2 + i * 1.2, ey, ez, 0, 0.012, 0, com.fimkov.witchsatelier.fx.Drawn.SPARK, 0.5f);
                }),
                new Pfx("ring_trace", t -> {
                    if (t % 60 == 2) com.fimkov.witchsatelier.client.fx.DrawnFx.glyphRing(ex, ey - 0.9, ez - 1.0, 0, 1, 0, 1.4, 0xFFFFC870);
                }),
                new Pfx("leaf", t -> {
                    if (t % 3 == 0) com.fimkov.witchsatelier.client.fx.DrawnFx.spawn(com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.LEAF,
                            ex - 1.8 + rnd.nextFloat() * 0.4, ey + (rnd.nextFloat() - 0.2) * 0.8, ez + (rnd.nextFloat() - 0.5),
                            0.07, 0.01, 0, -1, 1.2f);
                }));
        for (Pfx p : all)
            SHOTS.add(new Shot("pfx_" + p.name(), 40, VisualCheck::clearPlates, eye, 180, 8, true, 120,
                    (l, t) -> Minecraft.getInstance().execute(() -> p.tick().accept(t))));
    }

    /** Takes away the plates (and their lantern's light) the plate shot leaves standing, so they don't light later shots. */
    private static void clearPlates(ServerLevel l) {
        for (int i = 0; i < 2; i++) {
            net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(i * 2, 221, -2);
            for (int dy = 0; dy <= 3; dy++) l.setBlock(at.above(dy), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        }
    }

    private static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();

        mc.options.pauseOnLostFocus = false;
        if (mc.screen instanceof PauseScreen) mc.setScreen(null);

        if (mc.screen != null && mc.level == null && !(mc.screen instanceof TitleScreen)) proceed(mc.screen);
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.player == null || server == null || mc.level == null) return;
        if (ready < 60) { ready++; return; }
        if (index < 0 && server.getPlayerList().getPlayer(mc.player.getUUID()) == null) return;
        if (index < 0 && !TEST_WORLD.equals(worldFolder(server))) {
            if (System.getProperty("witchsatelier.visualcheck").equals("cleanup")) {
                cleanup(mc, server);
            } else {
                WitchsAtelier.LOGGER.error("[visualcheck] refusing to run in world '{}': only '{}' may be used", worldFolder(server), TEST_WORLD);
                index = Integer.MAX_VALUE / 2;
                timer = -1;
                mc.execute(mc::stop);
            }
            return;
        }
        if (index >= Integer.MAX_VALUE / 2) return;
        if (index < 0) {
            filter();
            windowFromEnv(mc);
            mc.options.hideGui = true;
            server.execute(() -> {
                ServerLevel l = server.overworld();
                l.setDayTime(6000);
                l.setWeatherParameters(12000, 0, false, false);
                ServerPlayer p = player(server);
                if (p == null) return;
                p.setGameMode(GameType.CREATIVE);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
                InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
                p.setItemSlot(EquipmentSlot.MAINHAND, pen);
                p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.PALM_QUIRE.get()));
            });
            next(mc, server);
            return;
        }
        if (!sceneReady) return;
        Shot now = SHOTS.get(index);
        if (longPageTick(mc, server, now)) return;
        if (timer == 30 && now.name().startsWith("grimoire_") && !(mc.screen instanceof PageScreen)) {
            mc.setScreen(new PageScreen(InteractionHand.MAIN_HAND,
                    Integer.parseInt(now.name().substring("grimoire_".length()))));
        }
        if (timer == 20 && now.name().startsWith("penpose_")) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            com.fimkov.witchsatelier.client.PenPoses.debugLocal(InteractionHand.OFF_HAND, now.name().endsWith("stroking"));
        }
        if (now.name().equals("canvas_plate_rub")) plateRub(mc);
        if (timer == 20 && now.name().startsWith("canvas_") && !(mc.screen instanceof PageScreen)) {
            mc.setScreen(new PageScreen(InteractionHand.OFF_HAND));
        }
        if (mc.screen instanceof com.fimkov.witchsatelier.client.QuireMenuScreen && !now.name().equals("quire_menu")) mc.setScreen(null);
        if (timer == 20 && now.name().equals("quire_menu") && !(mc.screen instanceof com.fimkov.witchsatelier.client.QuireMenuScreen)) {
            com.fimkov.witchsatelier.client.QuireMenuScreen.debugHover = 3;
            mc.setScreen(new com.fimkov.witchsatelier.client.QuireMenuScreen(InteractionHand.OFF_HAND));
        }
        if (timer == 20 && now.name().equals("quire_name") && !(mc.screen instanceof PageScreen)) {
            com.fimkov.witchsatelier.client.QuireMenuScreen.debugHover = -1;
            mc.setScreen(new PageScreen(InteractionHand.OFF_HAND));
        }
        if (timer == 20 && now.name().startsWith("wiki_icons_")) mc.setScreen(new IconSheetScreen(now.name().endsWith("black") ? 0xFF000000 : 0xFFFFFFFF));
        if (timer == 30 && now.name().equals("jei_awakening") && com.fimkov.witchsatelier.platform.Platform.INSTANCE.loaded("jei")) JeiShot.open();
        if (timer == 30 && now.name().startsWith("witch_grimoire_") && !(mc.screen instanceof PageScreen))
            mc.setScreen(new PageScreen(InteractionHand.MAIN_HAND,
                    Integer.parseInt(now.name().substring("witch_grimoire_".length()))));
        if (timer == 30 && now.name().startsWith("volume_") && !(mc.screen instanceof PageScreen)) {
            String[] parts = now.name().split("_");
            mc.setScreen(new PageScreen(InteractionHand.MAIN_HAND, Integer.parseInt(parts[parts.length - 1])));
        }
        if (timer == 30 && (now.name().equals("birdpage") || now.name().startsWith("flip_")) && !(mc.screen instanceof PageScreen)) {
            mc.setScreen(new PageScreen(InteractionHand.MAIN_HAND, 2));
        }

        if (timer == 4 && now.name().startsWith("flip_") && mc.screen instanceof PageScreen ps)
            ps.debugTurn(now.name().equals("flip_fwd") ? 1 : -1);
        if ((timer == 15 && now.name().equals("pennant_bind")) || (timer == 40 && now.name().equals("pennant_wrap"))) {
            var z = mc.level.getEntitiesOfClass(Zombie.class, mc.player.getBoundingBox().inflate(12)).stream().findFirst().orElse(null);
            if (z != null) PennantRibbons.add(new Payloads.PennantFx(mc.player.getId(), z.getId(),
                    (float) z.getX(), (float) z.getY(), (float) z.getZ(), 100));
        }
        if (timer == 20 && now.name().equals("imagined")) {
            SurfacePlane floor = SurfacePlane.of(BASE, Direction.UP);
            Pt c = floor.toUV(Vec3.atCenterOf(BASE).add(0.5, 0.5, 0.5));
            int n = 160;
            double[] uv = new double[n * 2];
            for (int i = 0; i < n; i++) {
                double a = Math.toRadians(540.0 * i / (n - 1));
                double rr = 2.2 * (1 + 0.06 * Math.sin(a * 3) + 0.03 * Math.sin(a * 7));
                uv[i * 2] = c.x() + Math.cos(a) * rr;
                uv[i * 2 + 1] = c.y() + Math.sin(a) * rr;
            }
            ClientDrawing.debugImagine(floor, uv);
        }
        if (WaymarkShots.owns(now)) WaymarkShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if ((now.name().equals("windowway_mirror_move") || now.name().equals("windowway_mirror_film")) && mc.player != null && mc.level != null) {
            double a = mc.level.getGameTime() * 0.09;
            mc.player.setDeltaMovement(Math.cos(a * 0.5) * 0.08, 0, Math.cos(a) * 0.15);
            mc.player.setYRot(90 + (float) Math.sin(a * 0.7) * 20);
            mc.player.setXRot(5 + (float) Math.sin(a * 1.3) * 5);
        }
        if (now.name().equals("windowway_hub_move") && mc.player != null) {
            double a = timer * 0.09;
            mc.player.setDeltaMovement(0, 0, Math.cos(a) * 0.25);
            mc.player.setYRot(90 + (float) Math.sin(a * 0.7) * 25);
            mc.player.setXRot(3 + (float) Math.sin(a * 1.3) * 6);
        }
        if (CheckShots.owns(now)) CheckShots.clientTick(mc, now, recorder != null ? filmTick : -1, timer);
        if (RemoteShots.owns(now)) RemoteShots.clientTick(mc, now, timer);
        if (CrossSpeedShots.owns(now)) CrossSpeedShots.clientTick(mc, now, timer);
        if (CrossFrameShots.owns(now)) CrossFrameShots.clientTick(mc, now, timer);
        if (SheetShots.owns(now)) SheetShots.clientTick(mc, now, timer);
        if (StampShots.owns(now)) StampShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (StencilShots.owns(now)) StencilShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (TailorShots.owns(now)) TailorShots.clientTick(mc, now, recorder != null ? filmTick : -1, timer);
        if (PenBenchShots.owns(now)) PenBenchShots.clientTick(mc, now, recorder != null ? filmTick : -1, timer);
        if (DrawScreenShots.owns(now)) DrawScreenShots.clientTick(mc, now, timer);
        if (DrawFilms.owns(now)) DrawFilms.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (PenAnimShots.owns(now)) PenAnimShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (GearShots.owns(now)) GearShots.clientTick(mc, now, timer, recorder != null ? filmTick : -1);
        if (ItemShots.owns(now)) ItemShots.clientTick(mc, now, timer);
        if (StartShots.owns(now)) StartShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (InkwellShots.owns(now)) InkwellShots.clientTick(mc, now, timer);
        if (BookShots.owns(now)) BookShots.clientTick(mc, now, timer);
        LoaderShots.INSTANCE.clientTick(mc, now, timer);
        if (BookAnimShots.owns(now)) BookAnimShots.clientTick(mc, now, timer);
        if (now.name().contains("kalhn_f")) KalhnShots.clientTick(mc);
        if (MantleShots.owns(now)) MantleShots.clientTick(mc, now, timer);
        if (VaporShots.owns(now)) VaporShots.clientTick(mc, now, timer);
        if (DragonMindShots.owns(now)) DragonMindShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        else if (now.name().contains("dragon")) DragonMindShots.filmed(recorder != null ? filmTick : -1);
        if (LabyrinthShots.owns(now)) LabyrinthShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (WingShots.owns(now)) WingShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (BreakShots.owns(now)) BreakShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (FlyShots.owns(now)) FlyShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (KalhnAlleyShots.owns(now)) KalhnAlleyShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (WayShots.owns(now)) WayShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (WaterDragonShots.owns(now)) WaterDragonShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (EndShots.owns(now)) EndShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (CloudShots.owns(now)) CloudShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (RecruitShots.owns(now)) RecruitShots.clientTick(mc, now, timer);
        if (now.name().contains("brushbuddy")) BrushbuddyShots.clientTick(mc, now);
        if (now.name().startsWith("dragon_")) DragonShots.clientTick(mc, timer);
        if (now.name().equals("film_dragon_turn")) DragonShots.turnTick(mc);
        if (HorseShots.owns(now)) HorseShots.clientTick(mc, now, recorder != null ? filmTick : -1);
        if (ModelShots.owns(now)) ModelShots.clientTick(mc, now, timer, recorder != null ? filmTick : -1);
        // particle shots keep their particles coming every tick, not only while a film records
        if (recorder == null && now.name().startsWith("particle_") && now.during() != null) {
            int t = timer;
            server.execute(() -> now.during().accept(server.overworld(), t));
        }
        if (recorder != null) {
            int t = ++filmTick;
            if (now.during() != null) server.execute(() -> now.during().accept(server.overworld(), t));
            if (t >= now.film() || recorder.done()) {
                recorder.close();
                recorder = null;
                next(mc, server);
            }
            return;
        }
        if (--timer == 0) {
            Shot s = SHOTS.get(index);
            if (s.film() > 0) {
                String film = s.name().startsWith("film_") ? s.name().substring("film_".length()) : s.name();
                recorder = FilmRecorder.start(new File(mc.gameDirectory, "films/" + film + ".mp4"));
                filmTick = 0;
                return;
            }
            if (WaymarkShots.owns(s)) WaymarkShots.beforeGrab(mc, s);
            Screenshot.grab(mc.gameDirectory, "witchsatelier_" + s.name() + ".png", mc.getMainRenderTarget(), msg -> WitchsAtelier.LOGGER.info("[visualcheck] {}", msg.getString()));
            next(mc, server);
        }
    }

    static Shot now() {
        return index >= 0 && index < SHOTS.size() ? SHOTS.get(index) : null;
    }

    private static long lastFrame;

    /**
     * Through a crossing film, one log line a frame: how long the frame took and what the far sides in it cost, to
     * find the stutter in the last frames before stepping through.
     */
    private static void frameTimes() {
        long now = System.nanoTime();
        long dt = lastFrame == 0 ? 0 : now - lastFrame;
        lastFrame = now;
        if (recorder != null && index >= 0 && index < SHOTS.size() && SHOTS.get(index).name().startsWith("wha_stress"))
            SpellFilms.stressFrame(SHOTS.get(index).name(), filmTick, SHOTS.get(index).film(), dt);
        if (recorder != null && index >= 0 && index < SHOTS.size() && EndShots.owns(SHOTS.get(index))) EndShots.frame(dt);
        if (recorder != null && index >= 0 && index < SHOTS.size() && WayShots.owns(SHOTS.get(index))) WayShots.frame(filmTick, dt);
        String far = com.fimkov.witchsatelier.client.portal.WindowwayClient.farSideStats();
        if (recorder == null && index >= 0 && index < SHOTS.size() && (SHOTS.get(index).name().startsWith("windowway_hub") || SHOTS.get(index).name().startsWith("windowway_mirror")) && timer > 0
                && timer <= (SHOTS.get(index).name().endsWith("_move") ? 150 : 60))
            WitchsAtelier.LOGGER.info("[visualcheck] {} frame {} ms, far side: {}", SHOTS.get(index).name().replace("windowway_", ""),
                    String.format("%.2f", dt / 1e6), far);
        if (recorder == null || index < 0 || index >= SHOTS.size() || !SHOTS.get(index).name().startsWith("waymark_cross")) return;
        var p = Minecraft.getInstance().player;
        WitchsAtelier.LOGGER.info("[visualcheck] frame t={} {} ms, eye {}, far side: {}", filmTick, String.format("%.2f", dt / 1e6),
                p == null ? "-" : String.format("%.2f %.2f %.2f", p.getX(), p.getEyeY(), p.getZ()), far);
    }

    private static String lastScreen = "";

    private static void proceed(Screen screen) {
        String name = screen.getClass().getName();
        if (!name.equals(lastScreen)) {
            lastScreen = name;
            WitchsAtelier.LOGGER.info("[visualcheck] screen before the world: {} '{}'", name, screen.getTitle().getString());
        }
        for (var c : screen.children()) {
            if (!(c instanceof Button b)) continue;
            String t = b.getMessage().getString().toLowerCase(Locale.ROOT);
            if (t.contains("without backup") || t.contains("proceed") || t.contains("continue") || t.equals("yes") || t.contains("load anyway") || t.contains("know what")) {
                WitchsAtelier.LOGGER.info("[visualcheck] pressing '{}'", b.getMessage().getString());
                b.onPress();
                return;
            }
        }
    }

    private static void next(Minecraft mc, MinecraftServer server) {
        index++;
        if (index >= SHOTS.size()) {
            FilmRecorder.finishAll();
            WitchsAtelier.LOGGER.info("[visualcheck] done");
            mc.execute(mc::stop);
            index = Integer.MAX_VALUE / 2;
            timer = -1;
            return;
        }
        Shot s = SHOTS.get(index);
        sceneReady = false;
        if (mc.screen instanceof PageScreen) mc.setScreen(null);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        com.fimkov.witchsatelier.client.PenPoses.debugLocal(InteractionHand.OFF_HAND, null);
        WaymarkShots.finish(mc);
        RemoteShots.finish(mc);
        VaporShots.finish(mc);
        CloudShots.finish();
        PenAnimShots.finish(mc);
        mc.options.hideGui = !s.firstPerson();
        server.execute(() -> {
            ServerLevel l = server.overworld();
            try {
                s.setup().accept(l);
            } catch (Throwable t) {
                WitchsAtelier.LOGGER.warn("[visualcheck] scene {} failed", s.name(), t);
            }
            ServerPlayer p = player(server);
            if (p == null) return;
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            Vec3 eye = (s.name().startsWith("visit_") || s.name().contains("kalhn_")) && visitEye != null ? visitEye : s.eye();
            visitEye = null;
            p.teleportTo(l, eye.x, eye.y - p.getEyeHeight(), eye.z, visitLook != null ? visitLook[0] : s.yaw(), visitLook != null ? visitLook[1] : s.pitch());
            visitLook = null;
            p.setDeltaMovement(Vec3.ZERO);
            sceneReady = true;
        });
        timer = s.delay() + 50;
    }

    /** canvas_plate_rub: draws a line, rubs its middle, then draws across the rub's end, through the screen as a hand would. */
    private static void plateRub(Minecraft mc) {
        if (timer == 160 && !(mc.screen instanceof PageScreen)) mc.setScreen(new PageScreen(InteractionHand.OFF_HAND));
        if (!(mc.screen instanceof PageScreen ps)) return;
        double cx = ps.width / 2.0, cy = ps.height / 2.0, u = Math.min(ps.width, ps.height) * 0.18;
        if (timer == 140) stroke(ps, 0, cx - u, cy, cx + u, cy);
        if (timer == 120) stroke(ps, 1, cx - u * 0.3, cy, cx + u * 0.05, cy);
        if (timer == 100) stroke(ps, 0, cx + u * 0.05, cy - u, cx + u * 0.05, cy + u);
    }

    private static void stroke(PageScreen ps, int button, double x0, double y0, double x1, double y1) {
        ps.mouseClicked(x0, y0, button);
        for (int i = 1; i <= 24; i++) {
            double t = i / 24.0;
            ps.mouseDragged(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, button, (x1 - x0) / 24, (y1 - y0) / 24);
        }
        ps.mouseReleased(x1, y1, button);
    }

    static ServerPlayer player(MinecraftServer server) {
        var me = Minecraft.getInstance().player;
        ServerPlayer p = me == null ? null : server.getPlayerList().getPlayer(me.getUUID());
        if (p == null && !server.getPlayerList().getPlayers().isEmpty()) p = server.getPlayerList().getPlayers().get(0);
        if (p == null) WitchsAtelier.LOGGER.warn("[visualcheck] no server player (players: {})", server.getPlayerList().getPlayerCount());
        return p;
    }

    /** A joined pair of wall windows on two brick walls, with a named pig out beyond the second. */
    private static void namedPair(ServerLevel l) {
        clear(l, BASE, 18);
        platform(l, BASE, 16);
        for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) {
            l.setBlock(BASE.offset(-6, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            l.setBlock(BASE.offset(6, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
        }
        l.setBlock(BASE.offset(9, 1, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        namedPig(l, new Vec3(8.5, 1, 1.5), "Through the window");
        namedPig(l, new Vec3(-4.5, 1, -3.5), "This side");
        BlockPos a = BASE.offset(-6, 2, 0), b = BASE.offset(6, 2, 0);
        SurfacePlane pa = SurfacePlane.of(a, Direction.EAST), pb = SurfacePlane.of(b, Direction.EAST);
        Pt ca = pa.toUV(Vec3.atCenterOf(a).add(0.5, 0.5, 0)), cb = pb.toUV(Vec3.atCenterOf(b).add(0.5, 0.5, 0));
        GlyphService.inscribe(l, pa, new GlyphSketch(ca, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
        GlyphService.inscribe(l, pb, new GlyphSketch(cb, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
    }

    /** A pair A-B, and before B a wall with two windows of two more pairs, leading to a gold room and a red one. */
    private static void nestedPairs(ServerLevel l) {
        BlockPos far = BASE.offset(72, 0, 0), gold = BASE.offset(0, 0, 70), red = BASE.offset(0, 0, -70);
        clear(l, BASE, 18);
        for (BlockPos p : List.of(far, gold, red)) {
            wipeFar(l, p);
            clear(l, p, 10);
            platform(l, p, 8);
        }
        platform(l, BASE, 16);
        for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) {
            l.setBlock(BASE.offset(-6, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            l.setBlock(far.offset(0, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
        }
        // the wall of the two inner windows, facing back toward B, with something of B's side round it
        for (int y = 1; y <= 5; y++) for (int z = -6; z <= 6; z++) l.setBlock(far.offset(7, y, z), Blocks.DEEPSLATE_TILES.defaultBlockState(), 3);
        for (int z = -6; z <= 6; z += 3) l.setBlock(far.offset(4, 1, z), Blocks.OBSIDIAN.defaultBlockState(), 3);
        // the rooms they lead to: walls of a single bright colour all round, so any of them seen is plain
        for (var room : List.of(java.util.Map.entry(gold, Blocks.GOLD_BLOCK), java.util.Map.entry(red, Blocks.RED_WOOL))) {
            BlockPos c = room.getKey();
            for (int y = 1; y <= 6; y++) for (int k = -7; k <= 7; k++) {
                l.setBlock(c.offset(-7, y, k), Blocks.QUARTZ_BLOCK.defaultBlockState(), 3);
                l.setBlock(c.offset(7, y, k), room.getValue().defaultBlockState(), 3);
                l.setBlock(c.offset(k, y, -7), room.getValue().defaultBlockState(), 3);
                l.setBlock(c.offset(k, y, 7), room.getValue().defaultBlockState(), 3);
            }
            l.setBlock(c.offset(3, 1, 0), Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
            for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) l.setBlock(c.offset(-6, y, z), Blocks.QUARTZ_BLOCK.defaultBlockState(), 3);
        }
        record W(BlockPos at, Direction face, double dx) {}
        List<W> ws = List.of(new W(BASE.offset(-6, 2, 0), Direction.EAST, 0.5), new W(far.offset(0, 2, 0), Direction.EAST, 0.5),
                new W(far.offset(7, 2, -3), Direction.WEST, -0.5), new W(gold.offset(-6, 2, 0), Direction.EAST, 0.5),
                new W(far.offset(7, 2, 3), Direction.WEST, -0.5), new W(red.offset(-6, 2, 0), Direction.EAST, 0.5));
        for (W w : ws) {
            SurfacePlane p = SurfacePlane.of(w.at(), w.face());
            Pt c = p.toUV(Vec3.atCenterOf(w.at()).add(w.dx(), 0.5, 0));
            GlyphService.inscribe(l, p, new GlyphSketch(c, 1.6).ring(0, 362).centerSign(SignType.WINDOW, 0.9).strokes, null);
        }
        // a glyph just behind A's wall, on this side of the world: drawn through A's opening it would hang where the
        // window's far side is (the December 2026 bug); it must stay hidden behind the wall
        for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) l.setBlock(BASE.offset(-10, y, z), Blocks.QUARTZ_BLOCK.defaultBlockState(), 3);
        SurfacePlane behind = SurfacePlane.of(BASE.offset(-10, 2, 0), Direction.EAST);
        Pt bc = behind.toUV(Vec3.atCenterOf(BASE.offset(-10, 2, 0)).add(0.5, 0.5, 0));
        GlyphService.inscribe(l, behind, new GlyphSketch(bc, 1.4).ring(0, 330).sigil(com.fimkov.witchsatelier.glyph.model.Sigil.FIRE, 0.6).strokes, null);
    }

    private static void namedPig(ServerLevel l, Vec3 at, String name) {
        var pig = EntityType.PIG.create(l);
        if (pig == null) return;
        pig.moveTo(BASE.getX() + at.x, BASE.getY() + at.y, BASE.getZ() + at.z, 90, 0);
        pig.setNoAi(true);
        pig.setCustomName(net.minecraft.network.chat.Component.literal(name));
        pig.setCustomNameVisible(true);
        l.addFreshEntity(pig);
    }

    /**
     * The {@code k}th window of the hub shot, in the hub's wall or in the far wall. Windows pair in the order they open,
     * so they are written a few ticks apart.
     */
    private static void hubWindow(ServerLevel l, int k, boolean far) {
        BlockPos a = BASE.offset(far ? 72 : -6, 2, (k - 1) * 6);
        SurfacePlane pa = SurfacePlane.of(a, Direction.EAST);
        Pt ca = pa.toUV(Vec3.atCenterOf(a).add(0.5, 0.5, 0));
        GlyphService.inscribe(l, pa, new GlyphSketch(ca, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
    }

    /** Empties the ground the far Windowway shots build on, so each starts from the same sky. */
    static void wipeFar(ServerLevel l, BlockPos far) {
        for (int x = -16; x <= 32; x++) for (int z = -32; z <= 32; z++) for (int y = -13; y <= 16; y++) {
            BlockPos p = far.offset(x, y, z);
            if (!l.getBlockState(p).isAir()) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    static void platform(ServerLevel l, BlockPos c, int r) {
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            l.setBlock(c.offset(x, 0, z), (x + z) % 2 == 0 ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.POLISHED_ANDESITE.defaultBlockState(), 3);
        }
    }

    /** A field of the game's that is closed to us; this is only ever run with the game's own names. */
    @SuppressWarnings("unchecked")
    static <T> T field(Class<?> in, String name, Object of) {
        try {
            var f = in.getDeclaredField(name);
            f.setAccessible(true);
            return (T) f.get(of);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static void clear(ServerLevel l, BlockPos c, int r) {
        for (var s : GlyphService.activeSpells(l)) GlyphService.stop(l, s);
        GlyphService.eraseArea(l, Vec3.atCenterOf(c), r * 1.5 + 4);
        for (var e : l.getEntities((Entity) null, new AABB(c).inflate(r + 6, 16, r + 6),
                en -> !(en instanceof Player))) e.discard();
        for (int x = -r - 2; x <= r + 2; x++) for (int z = -r - 2; z <= r + 2; z++) for (int y = 1; y <= 14; y++) {
            if (!l.getBlockState(c.offset(x, y, z)).isAir()) l.setBlock(c.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private static void floorGlyph(ServerLevel l, BlockPos block, GlyphSketch g) {
        SurfacePlane plane = SurfacePlane.of(block, Direction.UP);
        Pt c = plane.toUV(Vec3.atCenterOf(block).add(0, 0.5, 0));
        List<double[]> strokes = new ArrayList<>();
        for (double[] d : g.strokes) {
            double[] q = new double[d.length];
            for (int i = 0; i + 1 < d.length; i += 2) { q[i] = d[i] + c.x(); q[i + 1] = d[i + 1] + c.y(); }
            strokes.add(q);
        }
        GlyphService.inscribe(l, plane, strokes, null);
    }

    static void spawn(ServerLevel l, EntityType<? extends Mob> type, BlockPos at) {
        var m = type.spawn(l, at, MobSpawnType.COMMAND);
        if (m != null) {
            m.setNoAi(true);

            m.setYRot(0);
            m.setYHeadRot(0);
            m.setYBodyRot(0);
        }
    }

    /** Three silverwoods between an oak and a birch on grass, for judging leaf textures beside vanilla. */
    private static void grove(ServerLevel l) {
        clear(l, BASE, 18);
        for (int x = -16; x <= 16; x++) for (int z = -16; z <= 16; z++) for (int y = 1; y <= 20; y++)
            if (!l.getBlockState(BASE.offset(x, y, z)).isAir()) l.setBlock(BASE.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        for (int x = -16; x <= 16; x++) for (int z = -16; z <= 16; z++) {
            l.setBlock(BASE.offset(x, -1, z), Blocks.DIRT.defaultBlockState(), 2);
            l.setBlock(BASE.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        }
        var reg = l.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        var gen = l.getChunkSource().getGenerator();
        Object[][] trees = {
                {"minecraft:oak", -9}, {"witchsatelier:silverwood", -4}, {"witchsatelier:silverwood", 1},
                {"witchsatelier:silverwood", 6}, {"minecraft:birch", 10}};
        long seed = 7;
        for (Object[] t : trees) {
            var f = reg.get(ResourceLocation.parse((String) t[0]));
            if (f != null) f.place(l, gen, RandomSource.create(seed++), BASE.offset((Integer) t[1], 1, -2));
        }
    }

    private static void place(ServerLevel l, Feature<NoneFeatureConfiguration> f, BlockPos at) {
        f.place(new FeaturePlaceContext<>(Optional.empty(), l, l.getChunkSource().getGenerator(), l.random, at,
                NoneFeatureConfiguration.INSTANCE));
    }
}
