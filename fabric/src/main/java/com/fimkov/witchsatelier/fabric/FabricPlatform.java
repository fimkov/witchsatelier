package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.platform.ItemBox;
import com.fimkov.witchsatelier.platform.Platform;
import com.fimkov.witchsatelier.platform.event.BlockDropsEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.loader.api.FabricLoader;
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
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

public final class FabricPlatform implements Platform {
    /** The server that runs in this game now; {@link CommonHooks} keeps it. */
    static MinecraftServer server;

    @Override
    public boolean client() { return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT; }

    @Override
    public boolean loaded(String mod) { return FabricLoader.getInstance().isModLoaded(mod); }

    @Override
    public boolean production() { return !FabricLoader.getInstance().isDevelopmentEnvironment(); }

    @Override
    public Path gameDir() { return FabricLoader.getInstance().getGameDir(); }

    @Override
    public @Nullable MinecraftServer server() { return server; }

    @Override
    public boolean mayBreak(ServerLevel level, BlockPos pos, BlockState state, Player player) {
        return PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, level.getBlockEntity(pos));
    }

    /** Fabric has no event for a block placed: protection mods are asked as the game itself asks, whether she may build there. */
    @Override
    public boolean mayPlace(ServerLevel level, BlockPos pos, BlockState against, Entity by) {
        return !(by instanceof Player p) || level.mayInteract(p, pos);
    }

    @Override
    public boolean mayGrief(ServerLevel level, Entity mob) { return level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING); }

    @Override
    public boolean mayDestroy(LivingEntity mob, BlockPos pos, BlockState state) { return true; }

    /** Fabric's items that hold others keep them in the game's own components, which are looked through already. */
    @Override
    public @Nullable ItemBox box(ItemStack holder) { return null; }

    @Override
    public int pourWater(ServerLevel level, BlockPos pos, Direction side, int most) {
        var tank = FluidStorage.SIDED.find(level, pos, side);
        if (tank == null || !tank.supportsInsertion()) return -1;
        long unit = FluidConstants.BUCKET / 1000;
        try (Transaction t = Transaction.openOuter()) {
            long in = tank.insert(FluidVariant.of(Fluids.WATER), most * unit, t);
            t.commit();
            return (int) (in / unit);
        }
    }

    @Override
    public BlockDropsEvent drops(ServerLevel level, BlockPos pos, BlockState state, List<ItemEntity> items, @Nullable Entity by, ItemStack tool) {
        return FabricEvents.tell(new BlockDropsEvent(level, pos, state, items, 0));
    }

    @Override
    public void glyphRead(ServerPlayer who, boolean onBlock, List<List<Pt>> strokes, double inkWidth, double upAngle, GlyphReading reading, int version) {
        GlyphReadCallback.EVENT.invoker().read(who, onBlock, strokes, inkWidth, upAngle, reading, version);
    }

    @Override
    public CreativeModeTab.Builder creativeTab() { return FabricItemGroup.builder(); }

    /** On Fabric creatures are registered before items. */
    @Override
    public SpawnEggItem spawnEgg(Supplier<? extends EntityType<? extends Mob>> creature, int ground, int spots, Item.Properties properties) {
        return new SpawnEggItem(creature.get(), ground, spots, properties);
    }
}
