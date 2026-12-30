package com.fimkov.witchsatelier.gametest;

import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.Direction;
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

    /** The Stranger's vial is a tiny inkwell: placed it keeps its ink, a pen dips into it, a bottle refills it, and broken it keeps what is left. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void theVialIsATinyInkwell(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos p = new BlockPos(2, 2, 2);
        h.setBlock(p.below(), net.minecraft.world.level.block.Blocks.STONE);
        BlockPos at = h.absolutePos(p);
        ItemStack vial = ModItems.INK_VIAL.get().full(InkType.CONJURING);
        player.setItemInHand(InteractionHand.MAIN_HAND, vial);
        var onto = new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false);
        vial.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, onto));
        if (!(h.getBlockEntity(p) instanceof InkwellBlockEntity well)) { h.fail("the vial should stand on the block"); return; }
        int cap = com.fimkov.witchsatelier.block.InkVialBlock.CAPACITY;
        if (well.capacity() != cap || well.amount() != cap || h.getBlockState(p).getValue(InkwellBlock.FILL) != 3) h.fail("the placed vial should be full, holds " + well.amount());
        var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, pen);
        level.getBlockState(at).useItemOn(pen, level, player, InteractionHand.MAIN_HAND, hit);
        int nib = com.fimkov.witchsatelier.item.InkPenItem.NIB_CAPACITY;
        var on = com.fimkov.witchsatelier.item.InkPenItem.loaded(pen);
        if (on == null || on.amount() != nib || well.amount() != cap - nib) h.fail("a dip should fill the nib from the vial");
        // broken, it keeps what is left
        var drops = net.minecraft.world.level.block.Block.getDrops(level.getBlockState(at), level, at, well);
        if (drops.size() != 1 || !drops.get(0).is(ModItems.INK_VIAL.get()) || InkwellItem.contents(drops.get(0)) == null
                || InkwellItem.contents(drops.get(0)).amount() != cap - nib) h.fail("the broken vial should keep its ink, dropped " + drops);
        // a bottle of the same ink fills it to the brim and no further; another ink does not go in
        ItemStack other = new ItemStack(ModItems.WATERPROOF_INK.get());
        level.getBlockState(at).useItemOn(other, level, player, InteractionHand.MAIN_HAND, hit);
        if (well.ink() != InkType.CONJURING || other.getCount() != 1) h.fail("another ink should not mix into the vial");
        ItemStack bottle = new ItemStack(ModItems.CONJURING_INK.get());
        level.getBlockState(at).useItemOn(bottle, level, player, InteractionHand.MAIN_HAND, hit);
        if (well.amount() != cap || !bottle.isEmpty()) h.fail("a bottle should fill the vial to the brim, holds " + well.amount());
        h.succeed();
    }

    /** Having the vial counts as having conjuring ink: the Stranger's visitor used to get the bottle itself. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void theVialEarnsTheConjuringInkAdvancement(GameTestHelper h) {
        var adv = h.getLevel().getServer().getAdvancements().get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("witchsatelier", "witch/conjuring_ink"));
        if (adv == null) { h.fail("no conjuring ink advancement"); return; }
        if (!adv.value().requirements().test(java.util.Set.of("vial")::contains) || !adv.value().requirements().test(java.util.Set.of("got")::contains))
            h.fail("either the bottle or the vial should earn it");
        h.succeed();
    }
}
