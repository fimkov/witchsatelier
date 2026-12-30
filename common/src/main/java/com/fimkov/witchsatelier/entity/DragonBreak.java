package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.platform.Platform;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What the dragon breaks, and the one place that says what it may. */
public final class DragonBreak {
    private DragonBreak() {}

    /** Never broken by it: the labyrinth's outer walls. */
    public static final TagKey<Block> SPARED = tag("dragon_spares");
    /** What the labyrinth's spell is drawn on: broken only by a blow meant for someone who stood before it. */
    public static final TagKey<Block> SPELL = tag("labyrinth_spell_surface");
    /** The hardest it breaks; deepslate bricks are 3.5, iron 5, obsidian 50. */
    public static final float HARDEST = 4;
    /** The most one blow breaks. */
    public static final int MOST = 44;

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, name));
    }

    /** Whether it breaks anything here at all: the server's options and the mobGriefing rule. */
    public static boolean allowed(ServerLevel level, LabyrinthDragonEntity dragon) {
        return ServerConfig.get(ServerConfig.DRAGON_BREAKS) && Platform.INSTANCE.mayGrief(level, dragon);
    }

    /** Whether it may break that block. {@code lured}: the blow is meant for someone, not for the wall. What holds something (chests, plates) is spared. */
    public static boolean may(ServerLevel level, BlockPos pos, LabyrinthDragonEntity dragon, boolean lured) {
        return level.isLoaded(pos) && allowed(level, dragon) && yields(level, pos, dragon, lured)
                && Platform.INSTANCE.mayDestroy(dragon, pos, level.getBlockState(pos));
    }

    /** Whether that block could be broken at all, were it allowed to. */
    static boolean yields(ServerLevel level, BlockPos pos, LabyrinthDragonEntity dragon, boolean lured) {
        BlockState s = level.getBlockState(pos);
        if (s.isAir() || !s.getFluidState().isEmpty() && s.getCollisionShape(level, pos).isEmpty()) return false;
        float hard = s.getDestroySpeed(level, pos);
        return hard >= 0 && hard <= HARDEST && !s.hasBlockEntity() && !s.is(SPARED) && (lured || !s.is(SPELL)) && !dragon.spares(pos, lured);
    }

    /**
     * One blow at {@code at}: breaks what yields within {@code reach}, nearest first and at most {@code most}, none of it lower
     * than {@code floor}. Nothing is dropped. Returns how many blocks went.
     */
    public static int blow(ServerLevel level, LabyrinthDragonEntity dragon, Vec3 at, double reach, int most, double floor, boolean lured) {
        if (!allowed(level, dragon)) return 0;
        List<BlockPos> found = new ArrayList<>();
        int r = Mth.ceil(reach);
        BlockPos mid = BlockPos.containing(at);
        for (BlockPos p : BlockPos.betweenClosed(mid.offset(-r, -r, -r), mid.offset(r, r, r)))
            if (p.getY() >= floor && p.distToCenterSqr(at) <= reach * reach && may(level, p, dragon, lured)) found.add(p.immutable());
        found.sort(Comparator.comparingDouble(p -> p.distToCenterSqr(at)));
        if (found.size() > Math.min(most, MOST)) found = found.subList(0, Math.min(most, MOST));
        if (found.isEmpty()) return 0;
        Vec3 push = at.subtract(dragon.position()).multiply(1, 0, 1);
        gone(level, dragon, List.copyOf(found), at, push.length() < 2.5 ? Vec3.ZERO : push.normalize().scale(0.14));
        return found.size();
    }

    /** Those blocks give way, all at once, and what hung on them goes with them. {@code push}: which way they fly. */
    static void gone(ServerLevel level, LabyrinthDragonEntity dragon, List<BlockPos> found, Vec3 at, Vec3 push) {
        Map<BlockPos, BlockState> was = new LinkedHashMap<>();
        for (BlockPos p : found) take(level, p, was);
        // torches and lanterns would drop as things: they are rubble like the rest
        for (BlockPos p : found) for (Direction d : Direction.values()) {
            BlockPos by = p.relative(d);
            BlockState s = level.getBlockState(by);
            if (!s.isAir() && !s.hasBlockEntity() && s.getFluidState().isEmpty() && !s.canSurvive(level, by)) take(level, by, was);
        }
        was.forEach((p, s) -> {
            level.updateNeighborsAt(p, s.getBlock());
            level.getBlockState(p).updateNeighbourShapes(level, p, Block.UPDATE_CLIENTS);
        });
        // ink that was on them goes with them
        GlyphService.onBlocksRemoved(level, List.copyOf(was.keySet()));
        if (!dragon.isSilent()) level.playSound(null, at.x, at.y, at.z, ModSounds.DRAGON_BREAKS.get(), dragon.getSoundSource(), Math.min(2.5f, 1 + found.size() * 0.05f), 1);
        if (found.size() > 7) dragon.voice.rumble(Math.min(1, 0.45f + found.size() * 0.02f));
        Net.toNear(level, at, SEEN, new LabyrinthPayloads.Rubble(at, push, List.copyOf(was.keySet()), was.values().stream().map(Block::getId).toList()));
    }

    /** How far off the rubble is still seen to fly. */
    private static final double SEEN = 176;

    private static void take(ServerLevel level, BlockPos p, Map<BlockPos, BlockState> was) {
        BlockState s = level.getBlockState(p);
        was.put(p, s);
        level.setBlock(p, s.getFluidState().createLegacyBlock(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
}
