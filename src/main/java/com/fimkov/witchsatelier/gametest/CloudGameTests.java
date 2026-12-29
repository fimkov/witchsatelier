package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.CloudBlock;
import com.fimkov.witchsatelier.block.CloudBlockEntity;
import com.fimkov.witchsatelier.block.GlyphPlateBlock;
import com.fimkov.witchsatelier.block.GlyphPlateBlockEntity;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.CloudBed;
import com.fimkov.witchsatelier.spell.SpellProgram;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Tetia's Cloud: read, swelled, stood on, fallen on, slept on, and gone without a trace. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class CloudGameTests {
    private CloudGameTests() {}

    private static final BlockPos MID = new BlockPos(5, 0, 5);

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    private static SurfacePlane plane(GameTestHelper h) {
        return SurfacePlane.of(h.absolutePos(MID), Direction.UP);
    }

    private static List<double[]> glyph(GameTestHelper h, double radius) {
        Pt c = plane(h).toUV(Vec3.atCenterOf(h.absolutePos(MID)).add(0, 0.5, 0));
        return new GlyphSketch(c, radius).ring(0, 362).centerSign(SignType.BILLOWING, 0.5)
                .signs(SignType.COLLECTION, 4, Orientation.OUTWARD, 0.28, 0).strokes;
    }

    private static void draw(GameTestHelper h, double radius) {
        GlyphService.inscribe(h.getLevel(), plane(h), glyph(h, radius), null);
    }

    private static Vec3 middle(GameTestHelper h) {
        return h.absoluteVec(new Vec3(5.5, 1, 5.5));
    }

    private static List<ActiveSpell> spells(GameTestHelper h) {
        return GlyphService.activeSpells(h.getLevel()).stream().filter(s -> s.program.origin().distanceTo(middle(h)) < 5).toList();
    }

    private static void stop(GameTestHelper h) {
        for (ActiveSpell s : spells(h)) GlyphService.stop(h.getLevel(), s);
    }

    private static CloudBed bed(GameTestHelper h) {
        return CloudBed.nearest(h.getLevel(), middle(h), 4, 0);
    }

    private static int cloud(GameTestHelper h) {
        int n = 0;
        for (int x = -2; x <= 12; x++) for (int y = 0; y <= 5; y++) for (int z = -2; z <= 12; z++)
            if (h.getBlockState(new BlockPos(x, y, z)).is(ModBlocks.CLOUD.get())) n++;
        return n;
    }

    private static int hearts(GameTestHelper h) {
        int n = 0;
        for (int x = -2; x <= 12; x++) for (int y = 0; y <= 5; y++) for (int z = -2; z <= 12; z++) {
            BlockPos p = h.absolutePos(new BlockPos(x, y, z));
            if (h.getLevel().getBlockEntity(p) instanceof CloudBlockEntity be && be.radius() > 0 && be.phase() == CloudBlockEntity.SWELLING) n++;
        }
        return n;
    }

    private static SpellProgram program(GameTestHelper h, String recipe) {
        var page = GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(5), false, InkType.CONJURING);
        h.setBlock(MID.above(), ModBlocks.GLYPH_PLATE.get().defaultBlockState().setValue(GlyphPlateBlock.FACE, AttachFace.FLOOR));
        GlyphPlateBlockEntity be = h.getBlockEntity(MID.above());
        be.setPage(page);
        return be.spell() == null ? null : be.spell().program;
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void theCloudIsItsOwnGlyph(GameTestHelper h) {
        floor(h);
        draw(h, 1.4);
        h.runAfterDelay(20, () -> {
            var s = spells(h);
            if (s.size() != 1 || !CloudBed.asked(s.get(0).program)) h.fail("Billowing among Collections should be the cloud, read " + s.stream().map(x -> x.program).toList());
            stop(h);
        });
        h.runAfterDelay(80, () -> {
            Pt c = plane(h).toUV(middle(h));
            GlyphService.eraseArea(h.getLevel(), middle(h), 4);
            GlyphService.inscribe(h.getLevel(), plane(h), new GlyphSketch(c, 1.4).ring(0, 362).centerSign(SignType.BILLOWING, 0.6).strokes, null);
        });
        h.runAfterDelay(120, () -> {
            var s = spells(h);
            if (s.size() != 1 || CloudBed.asked(s.get(0).program)) h.fail("Billowing alone should stay as it was");
            if (cloud(h) != 0) h.fail("Billowing alone should swell no cloud");
            stop(h);
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void noOtherPageReadsAsTheCloud(GameTestHelper h) {
        for (GlyphLibrary.Recipe r : GlyphLibrary.ALL) {
            boolean own = r.name().equals("tetias_cloud");
            boolean could = r.sigil() == null && r.centerSign() == SignType.BILLOWING && r.signs().stream().anyMatch(s -> s.type() == SignType.COLLECTION);
            if (own != could) h.fail(r.name() + " collides with the cloud");
        }
        if (GlyphLibrary.VOLUMES.stream().noneMatch(v -> v.entries().contains("tetias_cloud"))) h.fail("no volume teaches the cloud");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void itSwellsByItsRingAndLeavesNothing(GameTestHelper h) {
        floor(h);
        h.setBlock(7, 1, 5, Blocks.GOLD_BLOCK);
        h.setBlock(5, 0, 6, Blocks.GRASS_BLOCK);
        h.setBlock(5, 1, 6, Blocks.SHORT_GRASS);
        draw(h, 1.4);
        h.runAfterDelay(70, () -> {
            CloudBed b = bed(h);
            if (b == null) h.fail("a cloud should be there");
            if (Math.abs(b.radius() - CloudBed.reach(1.4)) > 0.15) h.fail("the cloud should be sized by its ring: " + b.radius());
            if (cloud(h) < 12) h.fail("the cloud is too small: " + cloud(h));
            if (hearts(h) != 1) h.fail("one block should keep its shape, not " + hearts(h));
            if (!h.getBlockState(new BlockPos(7, 1, 5)).is(Blocks.GOLD_BLOCK) || !h.getBlockState(new BlockPos(5, 1, 6)).is(Blocks.SHORT_GRASS))
                h.fail("the cloud took a block's place");
            for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) {
                boolean in = h.getBlockState(new BlockPos(x, 1, z)).is(ModBlocks.CLOUD.get());
                if (in && Math.hypot(x - 5, z - 5) > b.radius()) h.fail("the cloud reaches too far, to " + x + " " + z);
            }
            stop(h);
        });
        h.runAfterDelay(76, () -> { if (cloud(h) == 0) h.fail("it should thin away gently, not at once"); });
        h.runAfterDelay(130, () -> {
            if (cloud(h) != 0) h.fail("blocks left behind: " + cloud(h));
            if (!h.getBlockState(new BlockPos(5, 1, 6)).is(Blocks.SHORT_GRASS)) h.fail("the grass under it should still be there");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void drawnAgainWhileItThinsItSwellsBack(GameTestHelper h) {
        floor(h);
        draw(h, 1.4);
        h.runAfterDelay(60, () -> {
            stop(h);
            GlyphService.eraseArea(h.getLevel(), middle(h), 4);
        });
        h.runAfterDelay(66, () -> draw(h, 1.4));
        h.runAfterDelay(180, () -> {
            if (hearts(h) != 1 || cloud(h) < 12) h.fail("the cloud should be whole again: " + cloud(h) + " blocks, " + hearts(h) + " hearts");
            stop(h);
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aWallKeepsItOut(GameTestHelper h) {
        floor(h);
        for (int z = 0; z <= 10; z++) for (int y = 1; y <= 3; y++) h.setBlock(6, y, z, Blocks.STONE);
        draw(h, 0.45);
        GlyphService.eraseArea(h.getLevel(), middle(h), 4);
        Pt c = plane(h).toUV(middle(h));
        GlyphService.inscribe(h.getLevel(), plane(h), new GlyphSketch(new Pt(c.x(), c.y()), 1.4).ring(0, 362).centerSign(SignType.BILLOWING, 0.5)
                .signs(SignType.COLLECTION, 4, Orientation.OUTWARD, 0.28, 0).strokes, null);
        h.runAfterDelay(70, () -> {
            for (int x = 7; x <= 10; x++) for (int z = 0; z <= 10; z++)
                if (h.getBlockState(new BlockPos(x, 1, z)).is(ModBlocks.CLOUD.get())) h.fail("the cloud came out behind the wall");
            stop(h);
            h.succeed();
        });
    }

    private static volatile AABB claimed;
    private static final AtomicBoolean CLAIMS = new AtomicBoolean();

    @SuppressWarnings("removal")
    @GameTest(template = "empty", timeoutTicks = 160)
    public static void itAsksClaimMods(GameTestHelper h) {
        if (CLAIMS.compareAndSet(false, true)) NeoForge.EVENT_BUS.addListener((BlockEvent.EntityPlaceEvent e) -> {
            AABB box = claimed;
            if (box != null && box.contains(Vec3.atCenterOf(e.getPos()))) e.setCanceled(true);
        });
        floor(h);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Vec3 at = h.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z);
        BlockPos o = h.absolutePos(new BlockPos(6, 0, 0));
        claimed = new AABB(o.getX(), o.getY(), o.getZ(), o.getX() + 5, o.getY() + 6, o.getZ() + 11);
        GlyphService.inscribe(h.getLevel(), plane(h), glyph(h, 1.4), p);
        h.runAfterDelay(70, () -> {
            claimed = null;
            int west = 0, east = 0;
            for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++)
                if (h.getBlockState(new BlockPos(x, 1, z)).is(ModBlocks.CLOUD.get())) { if (x >= 6) east++; else west++; }
            stop(h);
            p.discard();
            if (east != 0) h.fail("the cloud went into the claim: " + east);
            if (west < 6) h.fail("the rest should still swell: " + west);
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void aFallOntoItHurtsNoOne(GameTestHelper h) {
        floor(h);
        draw(h, 1.4);
        Pig[] pig = new Pig[1];
        double[] top = {0};
        h.runAfterDelay(60, () -> {
            pig[0] = h.spawn(EntityType.PIG, new Vec3(5.5, 7.6, 5.5));
            pig[0].goalSelector.removeAllGoals(g -> true);
        });
        h.onEachTick(() -> {
            // the highest it is thrown back after it first came down
            if (pig[0] == null) return;
            double y = pig[0].getY() - h.absoluteVec(Vec3.ZERO).y;
            if (top[0] == 0 && y < 1.7) top[0] = 0.01;
            else if (top[0] > 0) top[0] = Math.max(top[0], y);
        });
        h.runAfterDelay(150, () -> {
            if (pig[0].getHealth() < pig[0].getMaxHealth()) h.fail("the fall hurt: " + pig[0].getHealth() + " by " + pig[0].getLastDamageSource() + ", thrown to " + top[0]);
            if (top[0] < 1.8 || top[0] > 5) h.fail("it should be bounced gently, was thrown to " + top[0]);
            double y = pig[0].getY() - h.absoluteVec(Vec3.ZERO).y;
            if (Math.abs(y - 1 - 9 / 16.0) > 0.05) h.fail("it should come to rest on the cloud, rests at " + y);
            stop(h);
        });
        h.runAfterDelay(210, () -> {
            if (pig[0].getHealth() < pig[0].getMaxHealth()) h.fail("it was dropped as the cloud thinned");
            if (cloud(h) != 0) h.fail("blocks left behind");
            pig[0].discard();
            h.succeed();
        });
    }

    /** Over grass the cloud hangs from the block above: a fall there is as soft as anywhere on it. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aFallOntoItOverGrassHurtsNoOne(GameTestHelper h) {
        floor(h);
        for (int x = 3; x <= 7; x++) for (int z = 3; z <= 7; z++) {
            h.setBlock(x, 0, z, Blocks.GRASS_BLOCK);
            h.setBlock(x, 1, z, Blocks.SHORT_GRASS);
        }
        draw(h, 1.4);
        Pig[] pig = new Pig[1];
        h.runAfterDelay(60, () -> {
            if (!h.getBlockState(new BlockPos(5, 2, 5)).is(ModBlocks.CLOUD.get())) h.fail("the cloud should lie over the grass");
            pig[0] = h.spawn(EntityType.PIG, new Vec3(5.5, 7.6, 5.5));
            pig[0].goalSelector.removeAllGoals(g -> true);
        });
        h.runAfterDelay(140, () -> {
            float hurt = pig[0].getMaxHealth() - pig[0].getHealth();
            double y = pig[0].getY() - h.absoluteVec(Vec3.ZERO).y;
            stop(h);
            pig[0].discard();
            if (hurt > 0) h.fail("the fall hurt by " + hurt);
            if (Math.abs(y - 1 - 9 / 16.0) > 0.05) h.fail("it should rest on the cloud, rests at " + y);
            h.succeed();
        });
    }

    /** A cloud whose chunk is gone before it has thinned away loads nothing, and is not there when the chunk comes back. */
    @GameTest(template = "empty", timeoutTicks = 600, batch = "cloud_unload")
    public static void thinningWhereNoOneIsLoadsNoChunk(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var chunk = new net.minecraft.world.level.ChunkPos(h.absolutePos(MID).offset(3200, 0, 3200));
        BlockPos at = chunk.getMiddleBlockPosition(h.absolutePos(MID).getY() + 40);
        level.setChunkForced(chunk.x, chunk.z, true);
        CloudBed[] b = new CloudBed[1];
        h.runAfterDelay(20, () -> {
            b[0] = CloudBed.grow(level, Vec3.atBottomCenterOf(at), new Vec3(0, 1, 0), 1.0, null, true);
            if (b[0].size() < 5) h.fail("a cloud should be there: " + b[0].size());
            level.setChunkForced(chunk.x, chunk.z, false);
        });
        int[] phase = {0};
        h.onEachTick(() -> {
            if (b[0] == null) return;
            if (phase[0] == 0 && !level.hasChunk(chunk.x, chunk.z)) {
                b[0].thin();
                phase[0] = 1;
            } else if (phase[0] > 0 && phase[0] < 50) {
                if (level.hasChunk(chunk.x, chunk.z)) h.fail("thinning loaded the chunk again");
                if (++phase[0] == 50) level.setChunkForced(chunk.x, chunk.z, true);
            } else if (phase[0] >= 50 && ++phase[0] == 180) {
                int left = 0;
                for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, -2, -4), at.offset(4, 3, 4))) if (level.getBlockState(p).is(ModBlocks.CLOUD.get())) left++;
                level.setChunkForced(chunk.x, chunk.z, false);
                if (left != 0) h.fail("blocks left behind: " + left);
                h.succeed();
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void itCarriesUpWhoStandsThere(GameTestHelper h) {
        floor(h);
        Pig pig = h.spawn(EntityType.PIG, new Vec3(5.5, 1, 5.5));
        pig.goalSelector.removeAllGoals(g -> true);
        draw(h, 2.4);
        h.runAfterDelay(80, () -> {
            double y = pig.getY() - h.absoluteVec(Vec3.ZERO).y;
            if (y < 2.4) h.fail("the cloud should lift the pig, it stands at " + y);
            if (pig.getHealth() < pig.getMaxHealth()) h.fail("the cloud hurt it");
            stop(h);
            pig.discard();
            h.succeed();
        });
    }

    @SuppressWarnings("removal")
    @GameTest(template = "empty", timeoutTicks = 200, batch = "cloud_night", skyAccess = true)
    public static void sleptOnAtNightWithoutBecomingHome(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        long was = level.getDayTime();
        draw(h, 1.4);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.CREATIVE);
        Vec3 at = h.absoluteVec(new Vec3(5.5, 1.6, 5.5));
        p.moveTo(at.x, at.y, at.z);
        h.runAfterDelay(50, () -> {
            level.setDayTime(18000);
        });
        h.runAfterDelay(55, () -> {
            p.moveTo(at.x, at.y, at.z);
            CloudBed b = bed(h);
            b.lieDown(p, p.position());
            boolean slept = p.isSleeping();
            BlockPos home = p.getRespawnPosition(), in = p.getSleepingPos().orElse(null);
            if (!slept) { level.setDayTime(was); h.fail("one should sleep on a cloud at night"); }
            if (home != null) { level.setDayTime(was); h.fail("a cloud should not become its sleeper's home"); }
            if (!level.getBlockState(in).getValue(CloudBlock.OCCUPIED)) { level.setDayTime(was); h.fail("the place should be taken"); }
            stop(h);
            level.setDayTime(was);
            if (p.isSleeping()) h.fail("a cloud that goes should wake its sleeper");
        });
        h.runAfterDelay(110, () -> {
            if (cloud(h) != 0) h.fail("blocks left behind");
            if (p.getHealth() < p.getMaxHealth()) h.fail("the sleeper was hurt");
            level.getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 300, batch = "cloud_restart")
    public static void aStoppedServerLeavesNoneAndSwellsItAgain(GameTestHelper h) {
        floor(h);
        draw(h, 1.4);
        int[] blocks = new int[1];
        h.runAfterDelay(60, () -> {
            blocks[0] = cloud(h);
            GlyphService.shutdown(h.getLevel());
            CloudBed.clearLevel(h.getLevel());
            com.fimkov.witchsatelier.util.TimedBlocks.restoreAll(h.getLevel());
            if (cloud(h) != 0) h.fail("a stopped server should save no cloud, left " + cloud(h));
            GlyphService.rescanLitGlyphs(h.getLevel());
        });
        // the ink is read again on a thread of its own, which the ticks of a test server run away from
        h.startSequence().thenIdle(61).thenWaitUntil(() -> {
            if (cloud(h) == blocks[0] && hearts(h) == 1) return;
            LabyrinthWayGameTests.slowly(20);
            h.fail("the cloud should be back whole: " + cloud(h) + " of " + blocks[0]);
        }).thenExecute(() -> stop(h)).thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aPlateSwellsOneToo(GameTestHelper h) {
        floor(h);
        SpellProgram[] p = {program(h, "tetias_cloud")};
        h.runAfterDelay(70, () -> {
            GlyphPlateBlockEntity be = h.getBlockEntity(MID.above());
            if (be.spell() == null || !CloudBed.asked(be.spell().program)) h.fail("the library's page should read as the cloud, read " + (be.spell() == null ? p[0] : be.spell().program));
            if (cloud(h) < 5) h.fail("a plate's cloud should swell: " + cloud(h));
            h.setBlock(MID.above(), Blocks.AIR);
        });
        h.runAfterDelay(130, () -> {
            if (cloud(h) != 0) h.fail("blocks left behind: " + cloud(h));
            h.succeed();
        });
    }

    /** For a dragon put to bed later: a wide cloud offers it a place in the middle and tells it when it goes. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aLargeCreatureHasAPlaceOnIt(GameTestHelper h) {
        floor(h);
        draw(h, 3.0);
        h.runAfterDelay(80, () -> {
            CloudBed b = CloudBed.nearest(h.getLevel(), middle(h), 8, 3);
            if (b == null) h.fail("a wide cloud should be found");
            Vec3 at = b.restingPlace(EntityDimensions.scalable(4, 2));
            if (at == null) h.fail("there should be room for a large body");
            double y = at.y - h.absoluteVec(Vec3.ZERO).y;
            if (y < 2 || y > 2.7) h.fail("it should lie on top, not at " + y);
            if (b.restingPlace(EntityDimensions.scalable(14, 2)) != null) h.fail("too broad a body should be refused");
            if (CloudBed.nearest(h.getLevel(), middle(h), 8, 20) != null) h.fail("no cloud is that wide");
            stop(h);
            if (b.whole()) h.fail("a broken glyph's cloud is not whole");
            h.succeed();
        });
    }
}
