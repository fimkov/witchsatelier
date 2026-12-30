package com.fimkov.witchsatelier.neoforge;

import com.fimkov.witchsatelier.api.GlyphReadEvent;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.platform.ItemBox;
import com.fimkov.witchsatelier.platform.Platform;
import com.fimkov.witchsatelier.platform.event.BlockDropsEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

public final class NeoPlatform implements Platform {
    @Override
    public boolean client() { return FMLEnvironment.dist.isClient(); }

    @Override
    public boolean loaded(String mod) {
        ModList mods = ModList.get();
        return mods != null && mods.isLoaded(mod);
    }

    @Override
    public boolean production() { return FMLEnvironment.production; }

    @Override
    public Path gameDir() { return FMLPaths.GAMEDIR.get(); }

    @Override
    public @Nullable MinecraftServer server() { return ServerLifecycleHooks.getCurrentServer(); }

    @Override
    public boolean mayBreak(ServerLevel level, BlockPos pos, BlockState state, Player player) {
        return !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled();
    }

    @Override
    public boolean mayPlace(ServerLevel level, BlockPos pos, BlockState against, Entity by) {
        BlockSnapshot there = BlockSnapshot.create(level.dimension(), level, pos);
        return !NeoForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(there, against, by)).isCanceled();
    }

    @Override
    public boolean mayGrief(ServerLevel level, Entity mob) { return EventHooks.canEntityGrief(level, mob); }

    @Override
    public boolean mayDestroy(LivingEntity mob, BlockPos pos, BlockState state) { return EventHooks.onEntityDestroyBlock(mob, pos, state); }

    @Override
    public @Nullable ItemBox box(ItemStack holder) {
        IItemHandler inside = holder.getCapability(Capabilities.ItemHandler.ITEM);
        return inside == null ? null : new Box(inside);
    }

    public record Box(IItemHandler inside) implements ItemBox {
        @Override
        public int size() { return inside.getSlots(); }

        @Override
        public ItemStack get(int slot) { return inside.getStackInSlot(slot); }

        @Override
        public boolean swap(int slot, ItemStack stack) {
            if (inside instanceof IItemHandlerModifiable m) {
                m.setStackInSlot(slot, stack);
                return true;
            }
            int n = get(slot).getCount();
            if (inside.extractItem(slot, n, true).getCount() != n) return false;
            ItemStack was = inside.extractItem(slot, n, false);
            if (inside.insertItem(slot, stack, true).isEmpty()) return inside.insertItem(slot, stack, false).isEmpty();
            inside.insertItem(slot, was, false);
            return false;
        }
    }

    @Override
    public int pourWater(ServerLevel level, BlockPos pos, Direction side, int most) {
        IFluidHandler tank = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
        if (tank == null) return -1;
        return most <= 0 ? 0 : tank.fill(new FluidStack(Fluids.WATER, most), IFluidHandler.FluidAction.EXECUTE);
    }

    @Override
    public BlockDropsEvent drops(ServerLevel level, BlockPos pos, BlockState state, List<ItemEntity> items, @Nullable Entity by, ItemStack tool) {
        var e = NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockDropsEvent(level, pos, state, null, items, by, tool));
        BlockDropsEvent ours = new BlockDropsEvent(level, pos, state, e.getDrops(), e.getDroppedExperience());
        ours.setCanceled(e.isCanceled());
        return ours;
    }

    @Override
    public void glyphRead(ServerPlayer who, boolean onBlock, List<List<Pt>> strokes, double inkWidth, double upAngle, GlyphReading reading, int version) {
        NeoForge.EVENT_BUS.post(new GlyphReadEvent(who, onBlock, strokes, inkWidth, upAngle, reading, version));
    }

    @Override
    public CreativeModeTab.Builder creativeTab() { return CreativeModeTab.builder(); }

    @Override
    public SpawnEggItem spawnEgg(Supplier<? extends EntityType<? extends Mob>> creature, int ground, int spots, Item.Properties properties) {
        return new DeferredSpawnEggItem(creature, ground, spots, properties);
    }
}
