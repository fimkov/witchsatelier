package com.fimkov.witchsatelier.block;

import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.SheetService;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Holds the one page of a Drawing Sheet and how its glyph reads, which the sheet shows as a faint tint. */
public class DrawingSheetBlockEntity extends BlockEntity {
    private Page page = Page.EMPTY;
    private SheetService.Reading reading = SheetService.Reading.NONE;

    public DrawingSheetBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.DRAWING_SHEET_BE.get(), pos, state);
    }

    public Page page() {
        return page;
    }

    /** The colour of the glyph drawn on the sheet when it would cast, 0 when it would not. */
    public int glow() {
        return reading.color();
    }

    public SheetService.Reading reading() {
        return reading;
    }

    /** Sets the page quietly (placing, tests). */
    public void setPage(Page p) {
        page = p == null ? Page.EMPTY : p;
        reading = SheetService.read(page);
        sync();
    }

    /** Sets the page after a stroke or a rub, chiming when a glyph now reads. */
    public void draw(Page p) {
        SheetService.Reading was = reading;
        setPage(p);
        SheetService.feedback(this, was, reading);
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        Page.CODEC.encodeStart(NbtOps.INSTANCE, page).ifSuccess(t -> tag.put("page", t));
        tag.putBoolean("closed", reading.closed());
        tag.putInt("glow", reading.color());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        page = tag.contains("page") ? Page.CODEC.parse(NbtOps.INSTANCE, tag.get("page")).result().orElse(Page.EMPTY) : Page.EMPTY;
        reading = page.isEmpty() ? SheetService.Reading.NONE : new SheetService.Reading(tag.getBoolean("closed"), tag.getInt("glow"));
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (!page.isEmpty()) components.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(page), 0));
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        GlyphPages gp = input.get(ModComponents.GLYPH_PAGES.get());
        page = gp == null ? Page.EMPTY : gp.page(0);
        reading = SheetService.read(page);
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("page");
        tag.remove("closed");
        tag.remove("glow");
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
