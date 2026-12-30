package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.entity.DragonBreak;
import com.fimkov.witchsatelier.entity.DragonProbe;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Mood;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static com.fimkov.witchsatelier.gametest.DragonGameTests.*;

/** The labyrinth dragon going through walls and roofs: when, how much at a time, and what it leaves standing. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class DragonBreakGameTests {
    private DragonBreakGameTests() {}

    private static final String BATCH = "labyrinth_dragon_breaks", ALONE = "labyrinth_dragon_forbidden";

    /** How many blocks of that kind stand in a box. */
    private static int count(GameTestHelper h, Block of, int x0, int y0, int z0, int x1, int y1, int z1) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) if (h.getBlockState(p).is(of)) n++;
        return n;
    }

    /** A house across the whole court between it and someone, too high to leap: the way round leads past one end of it. */
    private static LabyrinthDragonEntity between(GameTestHelper h) {
        ground(h);
        box(h, 0, 1, 20, 40, 9, 26, Blocks.STONE_BRICKS);
        box(h, 1, 1, 21, 39, 8, 25, Blocks.AIR);
        box(h, 0, 10, 20, 40, 30, 20, Blocks.OBSIDIAN);
        // nor round it: it may well choose to, and then there is nothing to see here; and with no way at all it is not to stand there
        box(h, 41, 1, 20, 47, 30, 20, Blocks.OBSIDIAN);
        return dragon(h, 10.5, 1, 10.5, 0);
    }

    @GameTest(template = TOWN, batch = "dragon_walled", timeoutTicks = 1400, skyAccess = true)
    public static void inAChaseItGoesThroughAHouse(GameTestHelper h) {
        LabyrinthDragonEntity d = between(h);
        ServerPlayer p = witch(h, 12.5, 1, 31.5);
        int all = count(h, Blocks.STONE_BRICKS, 0, 1, 20, 40, 9, 26);
        int[] braced = {0}, t = {0}, barged = {0}, before = {all}, most = {0};
        h.onEachTick(() -> {
            t[0]++;
            p.setHealth(20);
            if (t[0] % 10 == 0 && t[0] < 1200) DragonProbe.show(d, p);
            if (d.act() == Act.BRACE && braced[0] == 0) braced[0] = t[0];
            if (d.act() == Act.BARGE && barged[0] == 0) barged[0] = t[0];
            int now = count(h, Blocks.STONE_BRICKS, 0, 1, 20, 40, 9, 26);
            most[0] = Math.max(most[0], before[0] - now);
            before[0] = now;
        });
        h.startSequence().thenWaitUntil(() -> { if (barged[0] == 0 || DragonProbe.barging(d)) h.fail("it should go through the house: " + tell(h, d)); }).thenExecute(() -> {
            if (barged[0] - braced[0] < 18) h.fail("without a warning: " + (barged[0] - braced[0]));
            if (h.relativeVec(d.position()).z < 26) h.fail("it did not get through: " + tell(h, d));
            if (most[0] > DragonBreak.MOST) h.fail("so many blocks in one tick: " + most[0]);
            if (all - before[0] < 30 || all - before[0] > 260) h.fail("it broke " + (all - before[0]));
            if (count(h, Blocks.STONE, 0, 0, 0, 47, 0, 47) < 48 * 48) h.fail("it dug into the ground");
            if (!h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(d.blockPosition()).inflate(30)).isEmpty()) h.fail("something dropped");
            WitchsAtelier.LOGGER.info("[dragon] through a house after {} ticks, {} of them under way: {} blocks, {} in one tick at the most", t[0], t[0] - barged[0], all - before[0], most[0]);
            end(h, d, p);
        });
    }

    /** Neither where the server's option forbids it nor where the game's rule does. */
    @GameTest(template = TOWN, batch = ALONE, timeoutTicks = 1000, skyAccess = true)
    public static void whereItMayNotItGoesRound(GameTestHelper h) {
        LabyrinthDragonEntity d = between(h);
        ServerPlayer p = witch(h, 12.5, 1, 31.5);
        GameRules.BooleanValue rule = h.getLevel().getGameRules().getRule(GameRules.RULE_MOBGRIEFING);
        boolean was = rule.get(), option = ServerConfig.get(ServerConfig.DRAGON_BREAKS);
        int all = count(h, Blocks.STONE_BRICKS, 0, 1, 20, 40, 9, 26);
        rule.set(false, h.getLevel().getServer());
        Runnable back = () -> { rule.set(was, h.getLevel().getServer()); ServerConfig.DRAGON_BREAKS.set(option); };
        int[] t = {0};
        h.onEachTick(() -> {
            p.setHealth(20);
            if (++t[0] % 10 == 0) DragonProbe.show(d, p);
            if (t[0] == 400) { rule.set(true, h.getLevel().getServer()); ServerConfig.DRAGON_BREAKS.set(false); }
            if (d.act() != Act.BRACE && d.act() != Act.BARGE) return;
            back.run();
            h.fail("it sets itself to break what it may not");
        });
        h.runAfterDelay(800, () -> {
            back.run();
            int now = count(h, Blocks.STONE_BRICKS, 0, 1, 20, 40, 9, 26);
            if (now != all) h.fail("it broke " + (all - now));
            end(h, d, p);
        });
    }

    /** What it must spare stops it, and then it does not begin. */
    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 200)
    public static void whatItSparesHoldsIt(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 12.5, 0);
        box(h, 14, 1, 20, 34, 8, 20, Blocks.STONE_BRICKS);
        Vec3 to = h.absoluteVec(new Vec3(24.5, 1, 28.5));
        h.runAfterDelay(5, () -> {
            for (Block b : new Block[]{Blocks.CHEST, Blocks.OBSIDIAN, Blocks.REINFORCED_DEEPSLATE}) {
                h.setBlock(new BlockPos(25, 3, 20), b);
                if (DragonProbe.barge(d, to)) h.fail("it goes for " + b);
            }
            h.setBlock(new BlockPos(25, 3, 20), Blocks.STONE_BRICKS);
            d.spare(List.of(new AABB(h.absolutePos(new BlockPos(25, 1, 20))).inflate(1)), new AABB(0, 0, 0, 0, 0, 0));
            if (DragonProbe.barge(d, to)) h.fail("it goes for a place it was told to spare");
            d.spare(List.of(), new AABB(0, 0, 0, 0, 0, 0));
            h.setBlock(new BlockPos(28, 3, 19), Blocks.WALL_TORCH);
            h.setBlock(new BlockPos(24, 9, 20), Blocks.LANTERN);
            if (!DragonProbe.barge(d, to)) h.fail("a plain wall it should go for");
        });
        h.startSequence().thenIdle(20).thenWaitUntil(() -> { if (DragonProbe.barging(d)) h.fail("still at it: " + tell(h, d)); }).thenExecute(() -> {
            if (h.relativeVec(d.position()).z < 22) h.fail("it is not through: " + tell(h, d));
            int[] broke = DragonProbe.barged(d);
            if (broke[1] > 12) h.fail("in one tick it broke " + broke[1]);
            if (!h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(d.blockPosition()).inflate(20)).isEmpty()) h.fail("something dropped");
            end(h, d);
        });
    }

    /** It comes down from high on a roof while it hunts, and goes through it; at peace it stands on it. */
    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 300, skyAccess = true)
    public static void aRoofComesInUnderItsLanding(GameTestHelper h) {
        ground(h);
        for (int x : new int[]{4, 28}) {
            box(h, x, 1, 18, x + 12, 9, 30, Blocks.STONE_BRICKS);
            box(h, x + 1, 1, 19, x + 11, 8, 29, Blocks.AIR);
            h.setBlock(new BlockPos(x + 1, 8, 24), Blocks.CHEST);
        }
        box(h, 34, 1, 40, 38, 24, 44, Blocks.OBSIDIAN);
        box(h, 8, 1, 40, 12, 24, 44, Blocks.OBSIDIAN);
        LabyrinthDragonEntity d = dragon(h, 36.5, 25, 42.5, 180), calm = dragon(h, 10.5, 25, 42.5, 180);
        int all = count(h, Blocks.STONE_BRICKS, 4, 9, 18, 16, 9, 30);
        h.runAfterDelay(5, () -> {
            d.mood(Mood.HUNTING);
            if (!DragonProbe.leap(d, h.absoluteVec(new Vec3(34.5, 10, 24.5))) || !DragonProbe.leap(calm, h.absoluteVec(new Vec3(10.5, 10, 24.5)))) h.fail("it should leap");
        });
        h.onEachTick(() -> { if (d.act() == Act.LEAP) d.mood(Mood.HUNTING); });
        h.startSequence().thenIdle(30).thenWaitUntil(() -> { if (h.relativeVec(d.position()).y > 2 || !d.onGround()) h.fail("it should come through: " + tell(h, d)); }).thenExecute(() -> {
            int left = count(h, Blocks.STONE_BRICKS, 28, 9, 18, 40, 9, 30);
            if (all - left > DragonBreak.MOST || all - left < 20) h.fail("of the roof it broke " + (all - left));
            if (!h.getBlockState(new BlockPos(29, 8, 24)).is(Blocks.CHEST)) h.fail("the chest is gone");
            if (count(h, Blocks.STONE_BRICKS, 4, 9, 18, 16, 9, 30) != all) h.fail("at peace it breaks no roof");
            WitchsAtelier.LOGGER.info("[dragon] a roof came in: {} blocks", all - left);
            end(h, d);
            calm.discard();
        });
    }

    /** She is known to be in a house whose roof is out of its reach: she has some seconds, then the wall comes in. */
    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 1600)
    public static void theWallComesInOnWhoeverHides(GameTestHelper h) {
        ground(h);
        box(h, 18, 1, 24, 28, 14, 34, Blocks.STONE_BRICKS);
        box(h, 19, 1, 25, 27, 13, 33, Blocks.AIR);
        box(h, 23, 2, 24, 23, 3, 24, Blocks.GLASS);
        LabyrinthDragonEntity d = dragon(h, 23.5, 1, 8.5, 0);
        ServerPlayer p = witch(h, 23.5, 1, 31.5);
        p.setShiftKeyDown(true);
        int[] t = {0}, in = {0};
        h.runAfterDelay(65, () -> DragonProbe.show(d, p));
        h.onEachTick(() -> { t[0]++; p.setHealth(20); if (d.act() == Act.BARGE && in[0] == 0) in[0] = t[0]; });
        h.startSequence().thenWaitUntil(() -> { if (in[0] == 0) h.fail("it should come in: " + tell(h, d)); }).thenExecute(() -> {
            if (in[0] - 65 < 80) h.fail("she had only " + (in[0] - 65) + " ticks");
            WitchsAtelier.LOGGER.info("[dragon] through the wall of her house after {} ticks", in[0] - 65);
            end(h, d, p);
        });
    }

    /** It has come through a roof at someone who still stands on the rest of it: it is not held by the house it is in. */
    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 900)
    public static void aHouseItFellIntoDoesNotHoldIt(GameTestHelper h) {
        ground(h);
        box(h, 26, 1, 18, 40, 9, 32, Blocks.STONE_BRICKS);
        box(h, 27, 1, 19, 39, 8, 31, Blocks.AIR);
        box(h, 34, 1, 40, 38, 24, 44, Blocks.OBSIDIAN);
        LabyrinthDragonEntity d = dragon(h, 36.5, 25, 42.5, 180);
        ServerPlayer[] p = {null};
        int[] in = {0}, t = {0};
        h.runAfterDelay(5, () -> {
            d.mood(Mood.HUNTING);
            if (!DragonProbe.leap(d, h.absoluteVec(new Vec3(35.5, 10, 26.5)))) h.fail("it should leap");
        });
        h.onEachTick(() -> {
            t[0]++;
            if (p[0] != null) p[0].setHealth(20);
            if (d.act() == Act.LEAP) d.mood(Mood.HUNTING);
            Vec3 at = h.relativeVec(d.position());
            if (in[0] == 0 && at.y < 2 && at.x > 27 && at.z < 31 && d.onGround()) {
                in[0] = t[0];
                p[0] = witch(h, 27.5, 10, 19.5);
                DragonProbe.show(d, p[0]);
            }
        });
        h.startSequence().thenWaitUntil(() -> {
            Vec3 at = h.relativeVec(d.position());
            if (in[0] == 0) h.fail("it should come through: " + tell(h, d));
            if (at.y < 7 && at.x > 26 && at.x < 41 && at.z > 18 && at.z < 33) h.fail("still in the house after " + (t[0] - in[0]) + ": " + tell(h, d));
        }).thenExecute(() -> {
            if (t[0] - in[0] > 300) h.fail("it was held for " + (t[0] - in[0]));
            WitchsAtelier.LOGGER.info("[dragon] out of the house it fell into after {} ticks", t[0] - in[0]);
            end(h, d, p[0]);
        });
    }
}
