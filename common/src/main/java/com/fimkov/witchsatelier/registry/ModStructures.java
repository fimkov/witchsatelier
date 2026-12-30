package com.fimkov.witchsatelier.registry;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.worldgen.WitchStructure;
import com.fimkov.witchsatelier.worldgen.WitchStructurePiece;
import com.fimkov.witchsatelier.platform.Reg;
import com.fimkov.witchsatelier.platform.Registrar;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlacement;
import com.fimkov.witchsatelier.world.kalhn.KalhnStructure;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

public final class ModStructures {
    public static final Registrar<StructureType<?>> TYPES = Registrar.of(Registries.STRUCTURE_TYPE);
    public static final Registrar<StructurePieceType> PIECES = Registrar.of(Registries.STRUCTURE_PIECE);

    public static final Reg<StructureType<?>, StructureType<WitchStructure>> WITCH_PLACE = TYPES.register("witch_place", () -> () -> WitchStructure.CODEC);
    public static final Reg<StructurePieceType, StructurePieceType> WITCH_PIECE = PIECES.register("witch_place",
            () -> (StructurePieceType) WitchStructurePiece::new);

    public static final Registrar<StructurePlacementType<?>> PLACEMENTS = Registrar.of(Registries.STRUCTURE_PLACEMENT);

    public static final Reg<StructureType<?>, StructureType<KalhnStructure>> KALHN = TYPES.register("kalhn", () -> () -> KalhnStructure.CODEC);
    public static final Reg<StructurePieceType, StructurePieceType> KALHN_PIECE = PIECES.register("kalhn", () -> (StructurePieceType) KalhnStructure.Piece::new);
    public static final Reg<StructurePlacementType<?>, StructurePlacementType<KalhnPlacement>> KALHN_PLACE = PLACEMENTS.register("kalhn", () -> () -> KalhnPlacement.CODEC);

    private ModStructures() {}
}
