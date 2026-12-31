package com.fimkov.witchsatelier.block;

import com.fimkov.witchsatelier.entity.TownTrades;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A market counter, three long: a sloping board under a cloth, two of the stall's six goods on each part of it. */
public class StallBlock extends BaseEntityBlock {
    public static final MapCodec<StallBlock> CODEC = simpleCodec(StallBlock::new);
    /** Toward the customer. */
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final IntegerProperty KIND = IntegerProperty.create("kind", 0, TownTrades.KINDS - 1), PART = IntegerProperty.create("part", 0, 2);
    private static final VoxelShape SHAPE = Shapes.or(box(0, 0, 0, 16, 12, 16), box(1, 12, 1, 15, 15, 15));

    public StallBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(KIND, 0).setValue(PART, 1));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, KIND, PART); }

    @Override
    protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    /** One bought or made is an empty counter; three beside each other share one board. */
    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext c) {
        Direction to = c.getHorizontalDirection().getOpposite();
        BlockState left = c.getLevel().getBlockState(c.getClickedPos().relative(to.getClockWise())), right = c.getLevel().getBlockState(c.getClickedPos().relative(to.getCounterClockWise()));
        int part = left.is(this) && left.getValue(FACING) == to ? (left.getValue(PART) + 1) % 3 : right.is(this) && right.getValue(FACING) == to ? (right.getValue(PART) + 2) % 3 : 0;
        return defaultBlockState().setValue(FACING, to).setValue(PART, part);
    }

    /** Using the counter is asking whoever stands behind it. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player who, BlockHitResult hit) {
        for (TownWitchEntity e : l.getEntitiesOfClass(TownWitchEntity.class, new AABB(p).inflate(2.5, 1, 2.5)))
            if (e.shop() == s.getValue(KIND) && e.trades()) {
                if (who instanceof ServerPlayer sp) { if (com.fimkov.witchsatelier.entity.TownAlarm.shuns(sp)) e.refuse(sp); else TownTrades.open(sp, e); }
                return InteractionResult.sidedSuccess(l.isClientSide);
            }
        return InteractionResult.PASS;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new Entity(p, s); }

    /** What is left of the six goods today. */
    public static class Entity extends BlockEntity {
        private byte[] left = {99, 99, 99, 99, 99, 99};

        public Entity(BlockPos p, BlockState s) { super(ModBlocks.STALL_BE.get(), p, s); }

        public int left(int ware) { return left[ware]; }

        public void left(byte[] now) {
            if (java.util.Arrays.equals(left, now)) return;
            left = now.clone();
            setChanged();
            if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider r) { super.saveAdditional(tag, r); tag.putByteArray("left", left); }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider r) {
            super.loadAdditional(tag, r);
            byte[] b = tag.getByteArray("left");
            if (b.length == TownTrades.GOODS) left = b;
        }

        @Override
        public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }

        @Override
        public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    }
}
