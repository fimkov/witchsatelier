package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.registry.ModStructures;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

/** One chunk of the world: that of the town, or that of its pier on the shore. It passes for a random spread so that it can be located. */
public final class KalhnPlacement extends RandomSpreadStructurePlacement {
    public static final MapCodec<KalhnPlacement> CODEC = Codec.BOOL.fieldOf("shore").xmap(KalhnPlacement::new, p -> p.shore);

    private final boolean shore;

    public KalhnPlacement(boolean shore) {
        super(512, 0, RandomSpreadType.LINEAR, shore ? 58117211 : 58117210);
        this.shore = shore;
    }

    private ChunkPos chunk(long seed) {
        KalhnPlace.Site s = KalhnPlace.of(seed);
        return s == null ? null : shore ? s.shore() : s.town();
    }

    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int x, int z) {
        ChunkPos c = chunk(seed);
        return c != null ? c : super.getPotentialStructureChunk(seed, x, z);
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int x, int z) {
        ChunkPos c = chunk(state.getLevelSeed());
        return c != null && c.x == x && c.z == z;
    }

    @Override
    public StructurePlacementType<?> type() { return ModStructures.KALHN_PLACE.get(); }
}
