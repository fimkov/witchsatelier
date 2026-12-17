package com.fimkov.witchsatelier.worldgen;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The Stranger's covered passage: a narrow roofed stone alley that villages build among their houses, with steps up
 * to a raised back where he sits at dusk with his trunk, under a hanging lantern (the first episode's back alley,
 * in a Minecraft village). One template per vanilla village type, in its own materials, added to that type's house
 * pool at server start, so newly generated villages may have one. Worldgen only: it never touches a placed block.
 */
public final class StrangerPassage {
    /** The vanilla village types, each with its own passage. */
    public static final List<String> TYPES = List.of("plains", "desert", "savanna", "taiga", "snowy");
    /** The weight in each house pool (vanilla house pools weigh some 70 to 90 in all): about every other village. */
    public static final int WEIGHT = 3;
    /** Where he sits in the template, the feet on the raised back, facing the mouth (north, toward z 0). */
    private static final Vec3 SEAT = new Vec3(2.4, 2, 7.1);

    private StrangerPassage() {}

    public static ResourceLocation template(String type) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "village/" + type + "/stranger_passage");
    }

    public static ResourceLocation pool(String type) {
        return ResourceLocation.withDefaultNamespace("village/" + type + "/houses");
    }

    // --------------------------------------------------------------------------------------------- the pools

    public static void addToPools(ServerAboutToStartEvent event) {
        inject(event.getServer());
    }

    /** Adds each type's passage to that type's house pool, once (a pool already holding it is left alone). */
    public static void inject(MinecraftServer server) {
        Registry<StructureTemplatePool> pools = server.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
        Registry<StructureProcessorList> processors = server.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST);
        for (String type : TYPES) {
            StructureTemplatePool pool = pools.get(pool(type));
            if (pool == null || holds(pool, type)) continue;
            boolean mossy = type.equals("plains") || type.equals("taiga");
            Holder<StructureProcessorList> list = processors.getHolder(ResourceKey.create(Registries.PROCESSOR_LIST,
                    ResourceLocation.withDefaultNamespace(mossy ? "mossify_10_percent" : "empty"))).orElse(null);
            if (list == null) continue;
            StructurePoolElement element = StructurePoolElement.single(template(type).toString(), list).apply(StructureTemplatePool.Projection.RIGID);
            try {
                List<StructurePoolElement> templates = field(pool, "templates");
                for (int i = 0; i < WEIGHT; i++) templates.add(element);
                List<Pair<StructurePoolElement, Integer>> raw = field(pool, "rawTemplates");
                List<Pair<StructurePoolElement, Integer>> grown = new ArrayList<>(raw);
                grown.add(Pair.of(element, WEIGHT));
                setField(pool, "rawTemplates", grown);
            } catch (ReflectiveOperationException e) {
                WitchsAtelier.LOGGER.warn("Could not add the Stranger's passage to {}", pool(type), e);
            }
        }
    }

    /** Whether the pool can hand out this type's passage. */
    public static boolean holds(StructureTemplatePool pool, String type) {
        try {
            List<StructurePoolElement> templates = field(pool, "templates");
            for (StructurePoolElement e : templates) if (isPassage(e, type)) return true;
        } catch (ReflectiveOperationException ignored) {
        }
        return false;
    }

    private static boolean isPassage(StructurePoolElement e, String type) {
        return e instanceof SinglePoolElement && e.toString().contains(template(type).toString());
    }

    private static boolean isPassage(StructurePoolElement e) {
        return e instanceof SinglePoolElement && e.toString().contains(WitchsAtelier.MODID + ":village/")
                && e.toString().contains("/stranger_passage");
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(StructureTemplatePool pool, String name) throws ReflectiveOperationException {
        Field f = StructureTemplatePool.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(pool);
    }

    private static void setField(StructureTemplatePool pool, String name, Object value) throws ReflectiveOperationException {
        Field f = StructureTemplatePool.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(pool, value);
    }

    // --------------------------------------------------------------------------------------------- the seat

    /** His seat in a passage placed at origin with this rotation: where the feet go and the way he faces. */
    public record Seat(Vec3 at, float yaw) {}

    public static Seat seat(BlockPos origin, Rotation rotation) {
        BlockPos cell = BlockPos.containing(SEAT);
        BlockPos turned = StructureTemplate.transform(cell, Mirror.NONE, rotation, BlockPos.ZERO);
        // the fraction within the cell turns with it
        Vec3 in = SEAT.subtract(cell.getX(), cell.getY(), cell.getZ());
        Vec3 fr = switch (rotation) {
            case CLOCKWISE_90 -> new Vec3(1 - in.z, in.y, in.x);
            case CLOCKWISE_180 -> new Vec3(1 - in.x, in.y, 1 - in.z);
            case COUNTERCLOCKWISE_90 -> new Vec3(in.z, in.y, 1 - in.x);
            default -> in;
        };
        Vec3 at = Vec3.atLowerCornerOf(origin.offset(turned)).add(fr);
        return new Seat(at, rotation.rotate(Direction.NORTH).toYRot());
    }

    /**
     * The passages of villages near a spot, in chunks already loaded (none is loaded or generated for this), nearest
     * first.
     */
    public static List<Seat> near(ServerLevel level, BlockPos around, int chunks) {
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        Set<StructureStart> seen = new HashSet<>();
        List<Seat> out = new ArrayList<>();
        ChunkPos c = new ChunkPos(around);
        for (int dx = -chunks; dx <= chunks; dx++) for (int dz = -chunks; dz <= chunks; dz++) {
            int x = c.x + dx, z = c.z + dz;
            if (!level.hasChunk(x, z)) continue;
            for (StructureStart start : level.structureManager().startsForStructure(new ChunkPos(x, z),
                    s -> structures.wrapAsHolder(s).is(StructureTags.VILLAGE))) {
                if (!seen.add(start)) continue;
                for (StructurePiece piece : start.getPieces()) {
                    if (piece instanceof PoolElementStructurePiece p && isPassage(p.getElement()))
                        out.add(seat(p.getPosition(), p.getRotation()));
                }
            }
        }
        out.sort((a, b) -> Double.compare(a.at.distanceToSqr(Vec3.atCenterOf(around)), b.at.distanceToSqr(Vec3.atCenterOf(around))));
        return out;
    }
}
