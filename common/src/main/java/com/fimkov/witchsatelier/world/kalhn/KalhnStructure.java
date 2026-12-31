package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.registry.ModStructures;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.Optional;

/** Kalhn itself, or the pier of its ferry on the other shore, at the place that {@link KalhnPlace} found. */
public final class KalhnStructure extends Structure {
    public static final MapCodec<KalhnStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(settingsCodec(i), Codec.BOOL.fieldOf("shore").forGetter(s -> s.shore)).apply(i, KalhnStructure::new));

    private final boolean shore;

    public KalhnStructure(StructureSettings settings, boolean shore) {
        super(settings);
        this.shore = shore;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        KalhnPlace.Site s = KalhnPlace.of(ctx.seed());
        if (s == null || !ctx.chunkPos().equals(shore ? s.shore() : s.town())) return Optional.empty();
        BlockPos at = shore ? s.pier() : new BlockPos(s.cx(), KalhnPlan.SEA, s.cz());
        return Optional.of(new GenerationStub(at, b -> b.addPiece(new Piece(shore, s))));
    }

    @Override
    public StructureType<?> type() { return ModStructures.KALHN.get(); }

    public static final class Piece extends StructurePiece {
        private final boolean shore;
        private final BlockPos at;
        private final int land, floor;

        Piece(boolean shore, KalhnPlace.Site s) {
            super(ModStructures.KALHN_PIECE.get(), 0, shore ? new BoundingBox(s.pier().getX() - KalhnPier.WIDE, KalhnPlan.SEA - 14, s.pier().getZ() - 7, s.pier().getX() + KalhnPier.WIDE, KalhnPlan.SEA + 24, s.land() + KalhnPier.IN)
                    : KalhnPlan.bounds(s.cx(), s.cz()));
            this.shore = shore;
            at = shore ? s.pier() : new BlockPos(s.cx(), KalhnPlan.SEA, s.cz());
            land = s.land();
            floor = s.floor();
        }

        public Piece(StructurePieceSerializationContext ctx, CompoundTag t) {
            super(ModStructures.KALHN_PIECE.get(), t);
            shore = t.getBoolean("Shore");
            at = BlockPos.of(t.getLong("At"));
            land = t.getInt("Land");
            floor = t.getInt("Floor");
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag t) {
            t.putBoolean("Shore", shore);
            t.putLong("At", at.asLong());
            t.putInt("Land", land);
            t.putInt("Floor", floor);
        }

        @Override
        public void postProcess(WorldGenLevel l, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
            if (shore) KalhnPier.build(l, box, at, land, floor, (x, z) -> l.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z));
            else KalhnPlan.get().build(l, at.getX(), at.getZ(), box);
        }
    }
}
