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
    /** The parts fitted to the blank so far: a nib ("" for none yet), a band and an end. */
    private String nib = "", band = "none", end = "plain", dye = "";
    private float bandAt = PenLook.BAND_AT;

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

    public String nib() {
        return nib;
    }

    public String band() {
        return band;
    }

    public String end() {
        return end;
    }

    public float bandAt() {
        return bandAt;
    }

    /** The pen as it stands on the table now. */
    public String dye() {
        return dye;
    }

    public PenLook look() {
        return new PenLook(wood, profile(), nib.isEmpty() ? "iron" : nib, band, end, bandAt, dye);
    }

    /** Fits a part to the blank, 0 the nib, 1 the band, 2 the end; an empty id takes it off. */
    public void setPart(int slot, String id, float at) {
        if (slot == 1 && Float.isFinite(at)) bandAt = Math.clamp(at, 0f, 0.85f);
        switch (slot) {
            case 0 -> nib = id == null ? "" : id;
            case 1 -> band = id == null || id.isEmpty() ? "none" : id;
            case 3 -> dye = id == null ? "" : id;
            default -> end = id == null || id.isEmpty() ? "plain" : id;
        }
        sync();
    }

    /** Whether the blank is still whole, as it came off the log. */
    public boolean untouched() {
        return java.util.Arrays.equals(profile, PenLook.blank());
    }

    /** A fresh blank of that wood in the vise; empty wood takes the blank out. */
    public void setBlank(String wood) {
        this.wood = wood == null ? "" : wood;
        this.profile = PenLook.blank();
        if (this.wood.isEmpty()) {
            nib = "";
            band = "none";
            end = "plain";
            dye = "";
        }
        sync();
    }

    /**
     * The blank shaped to {@code next}: whittled down or built back up, never thinner than a pen can be nor fuller than
     * the blank was. What the knife took off falls to the pile. Whether anything changed.
     */
    public boolean whittle(byte[] next) {
        if (!hasBlank() || next == null || next.length != PenLook.VALUES) return false;
        int removed = 0;
        boolean changed = false;
        for (int i = 0; i < PenLook.VALUES; i++) {
            int was = Byte.toUnsignedInt(profile[i]), now = Math.max(PenLook.MIN_RADIUS, Byte.toUnsignedInt(next[i]));
            if (now != was) changed = true;
            removed += Math.max(0, was - now);
            profile[i] = (byte) now;
        }
        if (!changed) return false;
        // a handful of shavings for every good stroke's worth of wood
        if (removed > 0) shavings = Math.min(MAX_SHAVINGS, shavings + Math.max(1, removed / 240));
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
        tag.putString("nib", nib);
        tag.putString("band", band);
        tag.putString("end", end);
        tag.putString("dye", dye);
        tag.putFloat("band_at", bandAt);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        wood = tag.getString("wood");
        byte[] p = tag.getByteArray("profile");
        profile = p.length == PenLook.VALUES ? p : PenLook.blank();
        shavings = tag.getInt("shavings");
        nib = tag.getString("nib");
        band = tag.contains("band") ? tag.getString("band") : "none";
        end = tag.contains("end") ? tag.getString("end") : "plain";
        dye = tag.getString("dye");
        bandAt = tag.contains("band_at") ? tag.getFloat("band_at") : PenLook.BAND_AT;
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
