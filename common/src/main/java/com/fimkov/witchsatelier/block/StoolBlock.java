package com.fimkov.witchsatelier.block;

import com.fimkov.witchsatelier.entity.SeatEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A stool with a cushion, as high as a pupil needs it at the {@link AtelierTableBlock}. */
public class StoolBlock extends Block {
    private static final VoxelShape SHAPE = Shapes.or(box(2, 6, 2, 14, 9, 14), box(3, 0, 3, 13, 6, 13));

    public StoolBlock(Properties props) { super(props); }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player who, BlockHitResult hit) {
        if (who.isShiftKeyDown() || who.isPassenger()) return InteractionResult.PASS;
        if (l.isClientSide) return InteractionResult.SUCCESS;
        return SeatEntity.sit(l, p, who) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }
}
