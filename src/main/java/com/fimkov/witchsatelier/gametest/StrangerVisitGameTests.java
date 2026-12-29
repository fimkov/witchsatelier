package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.entity.StrangerSpawner;
import com.fimkov.witchsatelier.entity.StrangerVisits;
import com.fimkov.witchsatelier.worldgen.StrangerPassage;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The Stranger's certain evening visit: once a night in every village, never before anyone's eyes. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class StrangerVisitGameTests {
    private StrangerVisitGameTests() {}

    private static BoundingBox ground(GameTestHelper h) {
        BlockPos a = h.absolutePos(new BlockPos(0, 0, 0)), b = h.absolutePos(new BlockPos(9, 6, 9));
        return BoundingBox.fromCorners(a, b);
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 9; x++) for (int z = 0; z <= 9; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    /** Someone inside the test's walls, looking along that yaw: 135 is from the far corner towards the near one. */
    private static Player watcher(GameTestHelper h, double x, double z, float yaw) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(new Vec3(x, 1, z));
        p.moveTo(at.x, at.y, at.z, yaw, 0);
        p.setYHeadRot(yaw);
        return p;
    }

    private static void gone(GameTestHelper h) {
        for (StrangerEntity s : h.getLevel().getEntitiesOfClass(StrangerEntity.class, AABB.of(ground(h)).inflate(4))) s.discard();
    }

    @GameTest(template = "empty", timeoutTicks = 60, skyAccess = true, batch = "stranger_evening_passage")
    public static void onceANightHeIsInTheVillagesPassage(GameTestHelper h) {
        floor(h);
        Vec3 seat = h.absoluteVec(new Vec3(0.5, 1, 0.5));
        var village = new StrangerPassage.Village(1, ground(h), List.of(new StrangerPassage.Seat(seat, 180)), List.of(), List.of());
        long night = 1_000_000;
        // from the far corner, the watcher sees the seat with nothing between: he waits
        Player looking = watcher(h, 9.5, 9.5, 135);
        if (StrangerSpawner.evening(h.getLevel(), village, night, List.of(looking)) != null) h.fail("he should not appear before someone's eyes");
        if (StrangerVisits.of(h.getLevel()).came(night, village.centre(), 0)) h.fail("a visit put off is not a visit");
        // turned away but right beside the seat: still too near
        if (StrangerSpawner.evening(h.getLevel(), village, night, List.of(watcher(h, 4.5, 4.5, -45))) != null) h.fail("he should not appear beside someone");
        // one of two still looking
        Player away = watcher(h, 9.5, 9.5, -45);
        if (StrangerSpawner.evening(h.getLevel(), village, night, List.of(away, looking)) != null) h.fail("everyone has to be looking away");
        StrangerEntity s = StrangerSpawner.evening(h.getLevel(), village, night, List.of(away));
        if (s == null) { h.fail("with nobody looking he should be in the passage"); return; }
        if (s.position().distanceTo(seat) > 0.01 || s.seat() != StrangerEntity.SEATED || !s.staysTillDawn()) h.fail("he should sit at the passage's seat till dawn");
        CompoundTag tag = new CompoundTag();
        s.addAdditionalSaveData(tag);
        if (!tag.getBoolean("TillDawn")) h.fail("staying till dawn should be kept when saved");
        if (StrangerSpawner.evening(h.getLevel(), village, night, List.of(away)) != null) h.fail("one Stranger a village");
        gone(h);
        if (StrangerSpawner.evening(h.getLevel(), village, night, List.of(away)) != null) h.fail("sent away, he should not come back the same night");
        StrangerEntity next = StrangerSpawner.evening(h.getLevel(), village, night + 1, List.of(away));
        if (next == null) h.fail("the next evening he should be back");
        gone(h);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, skyAccess = true, batch = "stranger_evening_lane")
    public static void withoutAPassageHeSitsInTheBestLane(GameTestHelper h) {
        floor(h);
        // a path along a house wall; a flat roof beside it that must not tempt him
        for (int z = 1; z <= 8; z++) {
            // a wall two blocks off counts, so the path keeps that far from whatever stands beyond the plot
            if (z >= 3 && z <= 7) h.setBlock(4, 0, z, Blocks.DIRT_PATH);
            for (int x = 6; x <= 8; x++) for (int y = 1; y <= 4; y++) h.setBlock(x, y, z, Blocks.STONE_BRICKS);
        }
        BoundingBox house = BoundingBox.fromCorners(h.absolutePos(new BlockPos(6, 0, 1)), h.absolutePos(new BlockPos(8, 5, 8)));
        BoundingBox street = BoundingBox.fromCorners(h.absolutePos(new BlockPos(3, 0, 1)), h.absolutePos(new BlockPos(6, 1, 8)));
        var village = new StrangerPassage.Village(2, ground(h), List.of(), List.of(street), List.of(house));
        StrangerEntity s = StrangerSpawner.evening(h.getLevel(), village, 2_000_000, List.of(watcher(h, 5.5, 40, 0)));
        if (s == null) { h.fail("a village without a passage should have him in a lane"); return; }
        BlockPos at = s.blockPosition();
        if (!h.getLevel().getBlockState(at).is(Blocks.DIRT_PATH) && !h.getLevel().getBlockState(at.below()).is(Blocks.DIRT_PATH)) h.fail("he should sit on the path, sat at " + h.relativePos(at));
        long time = h.getLevel().getDayTime();
        h.getLevel().setDayTime(18000);
        s.tick();
        if (!s.isAlive() || s.getDespawnDelay() < 2000) h.fail("he should stay while it is dark, leaves in " + s.getDespawnDelay());
        h.getLevel().setDayTime(23500);
        s.tick();
        int left = s.getDespawnDelay();
        h.getLevel().setDayTime(time);
        if (left <= 0 || left > 400) h.fail("at dawn he should get up and go, leaves in " + left);
        if (s.stallYaw() != net.minecraft.core.Direction.WEST.toYRot()) h.fail("his back should be to the wall, faces " + s.stallYaw() + " at " + h.relativePos(at));
        gone(h);
        h.succeed();
    }

    /** One whose chunk slept through the dawn gives way to tonight's visitor; alone, he is tonight's himself. */
    @GameTest(template = "empty", timeoutTicks = 60, skyAccess = true, batch = "stranger_evening_left_over")
    public static void oneLeftOverFromAnotherNightGivesWay(GameTestHelper h) {
        floor(h);
        var level = h.getLevel();
        long time = level.getDayTime();
        level.setDayTime(18000);
        StrangerEntity old = sitting(h, 2);
        level.setDayTime(18000 + 24000);
        old.tick();
        boolean kept = old.getDespawnDelay() > 2000;
        level.setDayTime(18000 + 48000);
        StrangerEntity tonight = sitting(h, 7);
        old.tick();
        tonight.tick();
        int left = old.getDespawnDelay();
        boolean stays = tonight.getDespawnDelay() > 2000;
        level.setDayTime(time);
        var zombie = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(5, 1, 5));
        boolean hunted = net.minecraft.world.entity.ai.targeting.TargetingConditions.forCombat().test(zombie, tonight);
        zombie.discard();
        gone(h);
        if (!kept) h.fail("alone, he should stay the next night too");
        if (left <= 0 || left > 400 || !stays) h.fail("the one left over should go and tonight's stay, leaves in " + left);
        if (hunted) h.fail("monsters should leave him be");
        h.succeed();
    }

    private static StrangerEntity sitting(GameTestHelper h, int x) {
        StrangerEntity s = h.spawn(com.fimkov.witchsatelier.registry.ModEntities.STRANGER.get(), new BlockPos(x, 1, 5));
        s.sitAt(h.absoluteVec(new Vec3(x + 0.5, 1, 5.5)), 0);
        s.stayTillDawn();
        return s;
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void theVisitsAreKeptWithTheWorld(GameTestHelper h) {
        StrangerVisits v = new StrangerVisits();
        BlockPos a = new BlockPos(100, 70, -300);
        v.mark(7, a);
        StrangerVisits back = StrangerVisits.load(v.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        if (!back.came(7, a, 0) || back.came(8, a, 0) || back.came(7, a.offset(200, 0, 0), 160) || !back.came(7, a.offset(100, 0, 0), 160))
            h.fail("tonight's villages should be remembered, and only tonight's");
        back.mark(8, a.offset(500, 0, 0));
        if (back.came(7, a, 0) || back.came(8, a, 0)) h.fail("a new night starts afresh");
        h.succeed();
    }
}
