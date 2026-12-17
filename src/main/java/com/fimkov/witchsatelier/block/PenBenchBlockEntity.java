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
    /** How far under a branch's surface a cut must go to take the bark off there (of 255). */
    public static final int BARK_GIVE = 6;

    private String wood = "";
    private byte[] profile = PenLook.blank();
    private int shavings;
    /** The parts fitted to the blank so far: a nib ("" for none yet), a band and an end. */
    private String nib = "", band = "none", end = "plain", dye = "";
    private float bandAt = PenLook.BAND_AT;
    /** A natural branch rather than a turned blank: which of its twigs are still on, and where its bark is left. */
    private boolean branch;
    private int twigs;
    private byte[] bark = new byte[0];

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

    public boolean branch() {
        return branch;
    }

    public int twigs() {
        return twigs;
    }

    public byte[] bark() {
        return bark.clone();
    }

    public PenLook look() {
        PenLook l = new PenLook(wood, profile(), nib.isEmpty() ? "iron" : nib, band, end, bandAt, dye);
        return branch ? l.asBranch(twigs, bark) : l;
    }

    /** Snaps twig {@code i} off a branch; whether it was on. */
    public boolean snapTwig(int i) {
        if (!branch || i < 0 || i >= 8 || (twigs >> i & 1) == 0) return false;
        twigs &= ~(1 << i);
        sync();
        return true;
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
        if (branch) return java.util.Arrays.equals(profile, PenLook.branchBlank(wood)) && twigs == PenLook.allTwigs(wood);
        return java.util.Arrays.equals(profile, PenLook.blank());
    }

    /** A fresh blank of that wood in the vise; empty wood takes the blank out. */
    public void setBlank(String wood) {
        setBlank(wood, false);
    }

    /** A fresh blank of that wood, turned or a natural branch with all its twigs and bark. */
    public void setBlank(String wood, boolean branch) {
        this.wood = wood == null ? "" : wood;
        this.branch = branch && !this.wood.isEmpty();
        this.profile = this.branch ? PenLook.branchBlank(this.wood) : PenLook.blank();
        this.twigs = this.branch ? PenLook.allTwigs(this.wood) : 0;
        this.bark = this.branch ? PenLook.allBark() : new byte[0];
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
        byte[] cap = branch ? PenLook.branchBlank(wood) : null;
        for (int i = 0; i < PenLook.VALUES; i++) {
            int was = Byte.toUnsignedInt(profile[i]), now = Math.max(PenLook.MIN_RADIUS, Byte.toUnsignedInt(next[i]));
            if (cap != null) {
                // a branch is only ever carved: nothing grows back past its bark, and where it is cut the bark is gone
                now = Math.min(now, Byte.toUnsignedInt(cap[i]));
                if (now < Byte.toUnsignedInt(cap[i]) - BARK_GIVE) bark[i >> 3] &= (byte) ~(1 << (i & 7));
            }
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
        tag.putBoolean("branch", branch);
        tag.putInt("twigs", twigs);
        tag.putByteArray("bark", bark);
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
        branch = tag.getBoolean("branch");
        twigs = tag.getInt("twigs");
        byte[] b = tag.getByteArray("bark");
        bark = branch ? (b.length == PenLook.BARK_BYTES ? b : PenLook.allBark()) : new byte[0];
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
