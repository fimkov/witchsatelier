package com.fimkov.witchsatelier.windowway;

import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/** Keeps the block of wall a window opened, to put back when it closes and to show from behind meanwhile. */
public class WindowwayGapBlockEntity extends BlockEntity {
    /** The block it stands in for, handed to its model, which draws that block's faces from behind. */
    public static final ModelProperty<BlockState> ORIGINAL = new ModelProperty<>();

    private BlockState original = Blocks.STONE.defaultBlockState();

    public WindowwayGapBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.WINDOWWAY_GAP_BE.get(), pos, state);
    }

    public void setOriginal(BlockState state) {
        original = state;
        setChanged();
    }

    public BlockState original() {
        return original;
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, WindowwayGapBlockEntity be) {
        if (level.getGameTime() % 20 != 0) return;
        if (level instanceof ServerLevel sl && !WindowwayService.ownsGap(sl, pos)) {
            level.setBlock(pos, be.original, 2 | 16);
        }
    }

    @Override
    public ModelData getModelData() {
        return ModelData.of(ORIGINAL, original);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("original", NbtUtils.writeBlockState(original));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("original")) original = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("original"));
        // the wall it stands in for came in: its section is built again, now with that wall's faces
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8);
        }
    }
}
