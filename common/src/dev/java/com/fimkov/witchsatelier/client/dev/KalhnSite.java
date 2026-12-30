package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Sets the mock of Kalhn down in a world, the sea at 62. */
public final class KalhnSite {
    private KalhnSite() {}

    static KalhnTown build(ServerLevel l, int cx, int cz) {
        long t0 = System.nanoTime();
        KalhnTown town = new KalhnTown(7);
        WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} at {} {}", town.count(), cx, cz);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int n = 0, ox = cx - KalhnTown.C, oz = cz - KalhnTown.C;
        for (int x = 0; x < KalhnTown.N; x++) for (int z = 0; z < KalhnTown.N; z++) {
            BlockState low = town.get(x, KalhnTown.LOW, z);
            if (low != null) for (int y = 62 + KalhnTown.LOW - 1; y > 0; y--) {
                p.set(ox + x, y, oz + z);
                if (l.getFluidState(p).isEmpty() && !l.getBlockState(p).isAir()) break;
                l.setBlock(p, Blocks.STONE.defaultBlockState(), 18);
            }
            for (int y = KalhnTown.LOW; y < KalhnTown.HIGH; y++) {
                BlockState s = town.get(x, y, z);
                if (s == null) continue;
                p.set(ox + x, 62 + y, oz + z);
                if (l.getBlockState(p) != s) { l.setBlock(p, s, 18); n++; }
            }
        }
        for (int x = 0; x < KalhnTown.N; x++) for (int z = 0; z < KalhnTown.N; z++) for (int y = 0; y < KalhnTown.HIGH; y++) {
            BlockState s = town.get(x, y, z);
            if (s == null || !KalhnTown.joins(s)) continue;
            p.set(ox + x, 62 + y, oz + z);
            BlockState t = Block.updateFromNeighbourShapes(s, l, p);
            if (t != s) l.setBlock(p, t, 18);
        }
        if (l.getBlockEntity(new BlockPos(cx + KalhnShop.X0 - 1, 62 + KalhnShop.ONE + 4, cz + KalhnShop.Z0 + 13)) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign)
            for (boolean side : new boolean[]{true, false}) sign.setText(sign.getText(side).setMessage(1, net.minecraft.network.chat.Component.literal("The Starry")).setMessage(2, net.minecraft.network.chat.Component.literal("Sword")), side);
        WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} blocks in {} s", n, (System.nanoTime() - t0) / 1_000_000_000L);
        return town;
    }

    /** The town with its people in it, for a server without a screen. */
    public static KalhnFolk settled(ServerLevel l, int cx, int cz) { return KalhnFolk.settle(l, build(l, cx, cz), cx, cz); }
}
