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
import net.minecraft.world.phys.shapes.VoxelShape;

/** Herbs tied together and hung up to dry. */
public class HerbBundleBlock extends Block {
    public static final IntegerProperty KIND = IntegerProperty.create("kind", 0, 3);
    private static final VoxelShape SHAPE = box(3, 1, 3, 13, 16, 13);

    public HerbBundleBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(KIND, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(KIND); }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    /** One of this kind, as an item. */
    public static ItemStack of(int kind) {
        ItemStack st = new ItemStack(ModItems.HERB_BUNDLE.get());
        if (kind > 0) st.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(KIND, kind));
        return st;
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader l, BlockPos p, BlockState s) { return of(s.getValue(KIND)); }
}
