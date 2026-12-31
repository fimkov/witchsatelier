package com.fimkov.witchsatelier.world.kalhn;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Random;

/** Those who build a part of Kalhn, and what they all need of the town: its grid, whose each place is, how high the ground is, chance. */
abstract class KalhnPart {
    static final int N = KalhnTown.N, C = KalhnTown.C, LOW = KalhnTown.LOW, HIGH = KalhnTown.HIGH, STOREY = KalhnTown.STOREY;
    static final Direction[] WAYS = KalhnTown.WAYS;
    static final BlockState AIR = KalhnTown.AIR;

    final KalhnTown town;
    final byte[] use;
    final float[] ground;
    final double[] rr;
    /** Its own, so that what is changed in one part of the town changes nothing in another. */
    Random rnd;

    KalhnPart(KalhnTown town) {
        this.town = town;
        use = town.use;
        ground = town.ground;
        rr = town.rr;
        rnd = new Random(getClass().getSimpleName().hashCode());
    }

    static int at(int x, int z) { return KalhnTown.at(x, z); }

    static double hash(int x, int z, int salt) { return KalhnTown.hash(x, z, salt); }

    static double noise(double x, double z, int salt) { return KalhnTown.noise(x, z, salt); }

    static BlockState masonry(int x, int y, int z) { return KalhnTown.masonry(x, y, z); }

    static BlockState paving(int x, int z) { return KalhnTown.paving(x, z); }

    final BlockState get(int x, int y, int z) { return town.get(x, y, z); }

    final void set(int x, int y, int z, BlockState s) { town.set(x, y, z, s); }

    final void set(int x, int y, int z, Block b) { town.set(x, y, z, b.defaultBlockState()); }

    final boolean open(int x, int y, int z) { return town.open(x, y, z); }

    final boolean paved(int x, int z) { return town.paved(x, z); }

    /** The topmost whole block of the ground here. */
    final int top(int x, int z) { return town.top(x, z); }

    /** Starts chance anew for one house, tree or stall: what is made there hangs on its place alone, not on what was made before it. */
    final void from(int x, int z, int salt) { rnd = new Random((long) (hash(x, z, salt) * 0x1000000) + salt * 0x1000003L); }

    final boolean chance(double p) { return rnd.nextDouble() < p; }

    final Block one(Block... of) { return of[rnd.nextInt(of.length)]; }
}
