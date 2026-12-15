package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.compat.create.CreateCompat;
import com.fimkov.witchsatelier.compat.create.GlyphPressBlockEntity;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.item.GlyphPlateItem;
import com.fimkov.witchsatelier.item.InkBottleItem;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;

/** The Glyph Press shot (Create compat): a running press over a depot, an idle one, and the item in a frame. */
final class PressShots {
    private PressShots() {}

    private static Block create(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", id));
    }

    private static GlyphPressBlockEntity press(ServerLevel l, BlockPos at, boolean template) {
        l.setBlock(at, CreateCompat.GLYPH_PRESS.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), 3);
        GlyphPressBlockEntity be = (GlyphPressBlockEntity) l.getBlockEntity(at);
        be.pour(InkType.CONJURING, InkBottleItem.UNITS);
        if (template) be.insertTemplate(GlyphPlateItem.drawn(new ItemStack(ModItems.GLYPH_PLATE.get()), GlyphLibrary.byName("lantern"), RandomSource.create(5)));
        return be;
    }

    static void stage(ServerLevel l, BlockPos base) {
        BlockPos depot = base.offset(0, 1, 0);
        l.setBlock(depot, create("depot").defaultBlockState(), 3);
        press(l, depot.above(2), true);
        l.setBlock(depot.above(2).west(), create("creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST), 3);
        var items = l.getCapability(Capabilities.ItemHandler.BLOCK, depot, Direction.UP);
        if (items != null) items.insertItem(0, new ItemStack(ModItems.GLYPH_PLATE.get(), 4), false);

        press(l, base.offset(3, 1, 0), false);

        BlockPos wall = base.offset(-3, 2, -1);
        l.setBlock(wall, Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
        var frame = new ItemFrame(l, wall.south(), Direction.SOUTH);
        frame.setItem(new ItemStack(CreateCompat.GLYPH_PRESS_ITEM.get()), false);
        l.addFreshEntity(frame);
    }
}
