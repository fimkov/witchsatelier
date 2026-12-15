package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.InkwellBlock;
import com.fimkov.witchsatelier.block.InkwellBlockEntity;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.ink.LoadedInk;
import com.fimkov.witchsatelier.item.InkwellItem;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The inkwell's fill levels: the item's icon level and the block's state both follow the ink it holds. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class InkwellGameTests {
    private InkwellGameTests() {}

    @GameTest(template = "empty")
    public static void itemFillLevels(GameTestHelper h) {
        int cap = InkwellBlockEntity.CAPACITY;
        ItemStack well = new ItemStack(ModItems.INKWELL.get());
        if (InkwellItem.fillLevel(well) != 0) h.fail("an empty well must read as level 0");
        int[][] cases = {{1, 1}, {cap / 3 - 1, 1}, {cap / 3, 2}, {cap * 2 / 3 - 1, 2}, {cap * 2 / 3, 3}, {cap, 3}};
        for (int[] c : cases) {
            InkwellItem.setContents(well, new LoadedInk(InkType.CONJURING, c[0]));
            if (InkwellItem.fillLevel(well) != c[1]) h.fail("amount " + c[0] + " must read as level " + c[1] + ", got " + InkwellItem.fillLevel(well));
        }
        InkwellItem.setContents(well, null);
        if (InkwellItem.fillLevel(well) != 0 || InkwellItem.contents(well) != null) h.fail("emptied well must read as empty again");
        InkwellItem.setContents(well, new LoadedInk(InkType.BLOOD, 0));
        if (InkwellItem.fillLevel(well) != 0 || InkwellItem.contents(well) != null) h.fail("zero ink must be no contents");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void blockFillLevels(GameTestHelper h) {
        BlockPos p = new BlockPos(1, 1, 1);
        h.setBlock(p, ModBlocks.INKWELL.get());
        if (!(h.getBlockEntity(p) instanceof InkwellBlockEntity well)) { h.fail("no inkwell block entity"); return; }
        if (h.getBlockState(p).getValue(InkwellBlock.FILL) != 0) h.fail("a new well must be empty");
        int[] want = {1, 2, 3};
        int[] amounts = {500, 2000, 4096};
        for (int i = 0; i < 3; i++) {
            well.take(InkwellBlockEntity.CAPACITY);
            well.pour(InkType.LASTING, amounts[i]);
            if (h.getBlockState(p).getValue(InkwellBlock.FILL) != want[i]) h.fail("amount " + amounts[i] + " must be fill " + want[i]);
            if (h.getBlockState(p).getValue(InkwellBlock.INK) != InkType.LASTING) h.fail("ink kind must follow");
        }
        well.take(InkwellBlockEntity.CAPACITY);
        if (h.getBlockState(p).getValue(InkwellBlock.FILL) != 0) h.fail("drained well must read empty again");
        h.succeed();
    }
}
