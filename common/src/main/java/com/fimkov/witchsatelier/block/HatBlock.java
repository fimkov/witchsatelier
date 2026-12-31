package com.fimkov.witchsatelier.block;

import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A hatter's block: a wooden head on a foot with a pointed hat on it that is being made. */
public class HatBlock extends Block {
    public static final IntegerProperty KIND = IntegerProperty.create("kind", 0, 2);
    private static final VoxelShape SHAPE = Shapes.or(box(4, 0, 4, 12, 9, 12), box(3.6, 8.6, 3.6, 12.4, 16, 12.4));

    public HatBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(KIND, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(KIND); }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    /** One of this kind, as an item. */
    public static ItemStack of(int kind) {
        ItemStack st = new ItemStack(ModItems.HAT_BLOCK.get());
        if (kind > 0) st.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(KIND, kind));
        return st;
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader l, BlockPos p, BlockState s) { return of(s.getValue(KIND)); }
}
