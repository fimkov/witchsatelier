package com.fimkov.witchsatelier.block;

import com.fimkov.witchsatelier.item.PenLook;
import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What lies on a pen-maker's table: the blank in the vise (its wood, empty for none, and the shape it is whittled to)
 * and how many shavings have piled up on the boards.
 */
public class PenBenchBlockEntity extends BlockEntity {
    public static final int MAX_SHAVINGS = 48;

    private String wood = "";
    private byte[] profile = PenLook.blank();
    private int shavings;

    public PenBenchBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.PEN_BENCH_BE.get(), pos, state);
    }

    public String wood() {
        return wood;
    }

    public boolean hasBlank() {
        return !wood.isEmpty();
    }

    public byte[] profile() {
        return profile.clone();
    }

    public int shavings() {
        return shavings;
    }

    /** Whether the blank is still whole, as it came off the log. */
    public boolean untouched() {
        for (byte b : profile) if (Byte.toUnsignedInt(b) < 255) return false;
        return true;
    }

    /** A fresh blank of that wood in the vise; empty wood takes the blank out. */
    public void setBlank(String wood) {
        this.wood = wood == null ? "" : wood;
        this.profile = PenLook.blank();
        sync();
    }

    /**
     * The blank whittled to {@code next}: a knife only takes wood off, so each place keeps the thinner of the two, and
     * no place goes thinner than a pen can be. What came off falls to the pile. Whether anything was taken.
     */
    public boolean whittle(byte[] next) {
        if (!hasBlank() || next == null || next.length != PenLook.SAMPLES) return false;
        int removed = 0;
        for (int i = 0; i < PenLook.SAMPLES; i++) {
            int was = Byte.toUnsignedInt(profile[i]), now = Math.max(PenLook.MIN_RADIUS, Math.min(was, Byte.toUnsignedInt(next[i])));
            removed += was - now;
            profile[i] = (byte) now;
        }
        if (removed == 0) return false;
        // a handful of shavings for every good stroke's worth of wood
        shavings = Math.min(MAX_SHAVINGS, shavings + Math.max(1, removed / 90));
        sync();
        return true;
    }

    /** The pile is swept off the table (when a pen is put together). */
    public void sweep() {
        shavings = Math.max(0, shavings - MAX_SHAVINGS / 2);
        sync();
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("wood", wood);
        tag.putByteArray("profile", profile);
        tag.putInt("shavings", shavings);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        wood = tag.getString("wood");
        byte[] p = tag.getByteArray("profile");
        profile = p.length == PenLook.SAMPLES ? p : PenLook.blank();
        shavings = tag.getInt("shavings");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
