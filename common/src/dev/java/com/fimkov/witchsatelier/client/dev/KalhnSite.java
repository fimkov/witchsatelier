package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.world.kalhn.KalhnFolk;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlan;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Sets Kalhn down in a world at once, wherever one likes. */
public final class KalhnSite {
    private KalhnSite() {}

    static KalhnPlan build(ServerLevel l, int cx, int cz) {
        long t0 = System.nanoTime();
        KalhnPlan plan = KalhnPlan.get();
        // a town of an earlier plan may still stand here in a world that is used again
        var b = KalhnPlan.bounds(cx, cz);
        if (Boolean.getBoolean("witchsatelier.testserver") || System.getProperty("witchsatelier.tests") != null)
            for (BlockPos p : BlockPos.betweenClosed(b.minX(), 63, b.minZ(), b.maxX(), b.maxY(), b.maxZ())) if (!l.getBlockState(p).isAir()) { l.removeBlockEntity(p); l.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 18); }
        if (System.getProperty("witchsatelier.tests") != null) for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, net.minecraft.world.phys.AABB.of(b), e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
        long t1 = System.nanoTime();
        plan.build(l, cx, cz, KalhnPlan.bounds(cx, cz));
        WitchsAtelier.LOGGER.info("[visualcheck] kalhn: at {} {}, planned in {} ms, built in {} ms", cx, cz, (t1 - t0) / 1_000_000, (System.nanoTime() - t1) / 1_000_000);
        return plan;
    }

    /** The town with its people in it, for a server without a screen. */
    public static KalhnFolk.Settled settled(ServerLevel l, int cx, int cz) { return build(l, cx, cz).folk.settle(l, cx, cz); }

    /** The ferry, and the other shore it goes to. */
    static com.fimkov.witchsatelier.entity.FerryEntity ferry(ServerLevel l, KalhnPlan plan, int cx, int cz) {
        BlockPos pier = plan.pier(cx, cz, KalhnShore.RUN);
        return plan.folk.launch(l, cx, cz, KalhnShore.RUN, KalhnShore.build(l, pier));
    }
}
