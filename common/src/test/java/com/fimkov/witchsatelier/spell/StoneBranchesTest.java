package com.fimkov.witchsatelier.spell;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StoneBranchesTest {
    private static final Vec3 ORIGIN = new Vec3(0.5, 64.5, 0.5);
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final double RADIUS = 6;

    @Test
    void tendrilsGrowFromTheCoreThenForkWithoutLeavingGaps() {
        StoneBranches branches = new StoneBranches(ORIGIN, UP, GlyphFrame.facing(UP), RADIUS, 6, 6, 19);
        Set<BlockPos> grown = new HashSet<>();
        Set<BlockPos> tips = new HashSet<>();
        for (int tick = 0; tick <= branches.duration(); tick += StoneBranches.PULSE) {
            branches.grow(pos -> inCore(pos) || grown.contains(pos), cell -> {
                assertTrue(inCore(cell.pos()) || grown.contains(cell.pos()) || hasNeighbor(cell.pos(), grown),
                        () -> "unattached crystal at " + cell.pos());
                grown.add(cell.pos());
                if (cell.tip()) tips.add(cell.pos());
                return true;
            });
            if (tick == 0) assertEquals(2, grown.size());
        }
        assertTrue(grown.size() > 25);
        assertTrue(tips.size() > 6, "side branches should reach their tips too");
        assertTrue(tips.stream().anyMatch(pos -> !inCore(pos)));
    }

    @Test
    void aBlockedTipAlsoStopsAnyForkThatWouldHaveGrownFromIt() {
        StoneBranches branches = new StoneBranches(ORIGIN, UP, GlyphFrame.facing(UP), RADIUS, 1, 6, 19);
        Set<BlockPos> attempts = new HashSet<>();
        for (int tick = 0; tick <= branches.duration(); tick += StoneBranches.PULSE) {
            branches.grow(StoneBranchesTest::inCore, cell -> {
                assertFalse(cell.tip());
                attempts.add(cell.pos());
                return false;
            });
        }
        assertEquals(1, attempts.size());
    }

    private static boolean hasNeighbor(BlockPos pos, Set<BlockPos> grown) {
        for (Direction side : Direction.values()) {
            BlockPos neighbor = pos.relative(side);
            if (inCore(neighbor) || grown.contains(neighbor)) return true;
        }
        return false;
    }

    private static boolean inCore(BlockPos pos) {
        return Vec3.atCenterOf(pos).distanceTo(ORIGIN) <= RADIUS;
    }
}
