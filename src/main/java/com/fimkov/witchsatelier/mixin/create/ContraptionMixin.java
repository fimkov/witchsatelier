package com.fimkov.witchsatelier.mixin.create;

import com.fimkov.witchsatelier.compat.create.ContraptionInk;
import com.fimkov.witchsatelier.glyph.GlyphCarry;
import com.fimkov.witchsatelier.windowway.WindowwayGapBlockEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.StructureTransform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/** Ink rides along with the blocks of a contraption (see {@link ContraptionInk}). */
@Mixin(value = Contraption.class, remap = false)
public abstract class ContraptionMixin {
    @Unique
    private static final String WITCHSATELIER$KEY = "WitchsAtelierInk";

    @Shadow
    public BlockPos anchor;
    @Shadow
    protected Map<BlockPos, StructureBlockInfo> blocks;
    @Shadow
    public boolean disassembled;

    @Unique
    private GlyphCarry.Lifted witchsatelier$ink;

    @Inject(method = "removeBlocksFromWorld", at = @At("HEAD"))
    private void witchsatelier$liftInk(Level world, BlockPos offset, CallbackInfo ci) {
        if (world instanceof ServerLevel level && anchor != null) witchsatelier$ink = ContraptionInk.lift(level, blocks, anchor.offset(offset));
    }

    @Inject(method = "addBlocksToWorld", at = @At("RETURN"))
    private void witchsatelier$settleInk(Level world, StructureTransform transform, CallbackInfo ci) {
        if (witchsatelier$ink == null || !(world instanceof ServerLevel level)) return;
        GlyphCarry.Lifted ink = witchsatelier$ink;
        witchsatelier$ink = null;
        ContraptionInk.settle(level, ink, blocks, transform);
    }

    @Inject(method = "writeNBT", at = @At("RETURN"))
    private void witchsatelier$saveInk(HolderLookup.Provider registries, boolean spawnPacket, CallbackInfoReturnable<CompoundTag> cir) {
        // (clients are not told: ink is not drawn on a moving contraption)
        if (witchsatelier$ink != null && !spawnPacket) cir.getReturnValue().put(WITCHSATELIER$KEY, witchsatelier$ink.save());
    }

    @Inject(method = "readNBT", at = @At("RETURN"))
    private void witchsatelier$loadInk(Level world, CompoundTag nbt, boolean spawnData, CallbackInfo ci) {
        witchsatelier$ink = nbt.contains(WITCHSATELIER$KEY, Tag.TAG_LIST) ? GlyphCarry.Lifted.load(nbt.getList(WITCHSATELIER$KEY, Tag.TAG_COMPOUND)) : null;
    }

    /** The wall an open Windowway hollows goes as the wall it is: the window shuts before the blocks are taken. */
    @WrapOperation(method = "capture", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState witchsatelier$hollowWall(Level world, BlockPos pos, Operation<BlockState> original) {
        return world.getBlockEntity(pos) instanceof WindowwayGapBlockEntity gap ? gap.original() : original.call(world, pos);
    }
}
