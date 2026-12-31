package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.HatBlock;
import com.fimkov.witchsatelier.block.HerbBundleBlock;
import com.fimkov.witchsatelier.entity.SeatEntity;
import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** The furniture of Kalhn: it can be taken home, made, copied and sat on. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class FurnitureGameTests {
    private FurnitureGameTests() {}

    @GameTest(template = "empty")
    public static void furnitureCanBeTakenAndMade(GameTestHelper h) {
        var l = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(1, 2, 1));
        List<BlockState> all = new ArrayList<>();
        for (var b : List.of(ModBlocks.HOUSE_TABLE, ModBlocks.ATELIER_TABLE, ModBlocks.STOOL, ModBlocks.SLATE_BOARD, ModBlocks.TOY_BOX, ModBlocks.STALL)) all.add(b.get().defaultBlockState());
        for (int k = 0; k < 3; k++) all.add(ModBlocks.HAT_BLOCK.get().defaultBlockState().setValue(HatBlock.KIND, k));
        for (int k = 0; k < 4; k++) all.add(ModBlocks.HERB_BUNDLE.get().defaultBlockState().setValue(HerbBundleBlock.KIND, k));
        for (BlockState s : all) {
            List<ItemStack> drops = Block.getDrops(s, l, p, null);
            h.assertTrue(drops.size() == 1 && drops.get(0).is(s.getBlock().asItem()), s + " drops " + drops);
            ItemStack copy = s.getBlock().getCloneItemStack(l, p, s);
            h.assertTrue(copy.is(s.getBlock().asItem()), s + " is copied as " + copy);
            boolean made = false;
            for (var r : l.getRecipeManager().getRecipes()) made |= ItemStack.isSameItemSameComponents(r.value().getResultItem(l.registryAccess()), copy);
            h.assertTrue(made, "nothing makes " + s);
            var on = drops.get(0).getOrDefault(net.minecraft.core.component.DataComponents.BLOCK_STATE, net.minecraft.world.item.component.BlockItemStateProperties.EMPTY);
            h.assertTrue(on.apply(s.getBlock().defaultBlockState()).equals(s), s + " comes back as " + on.apply(s.getBlock().defaultBlockState()));
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void oneSitsOnAStool(GameTestHelper h) {
        BlockPos at = new BlockPos(1, 2, 1), p = h.absolutePos(at);
        h.setBlock(at, ModBlocks.STOOL.get());
        var who = h.makeMockPlayer(GameType.SURVIVAL);
        who.moveTo(p.getX() + 1.5, p.getY(), p.getZ() + 0.5);
        h.assertTrue(SeatEntity.sit(h.getLevel(), p, who) && who.getVehicle() instanceof SeatEntity, "one does not sit");
        var other = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertFalse(SeatEntity.sit(h.getLevel(), p, other), "two on one stool");
        var seat = who.getVehicle();
        h.runAfterDelay(5, () -> { h.assertTrue(who.getVehicle() == seat, "one slips off"); who.stopRiding(); });
        h.runAfterDelay(10, () -> { h.assertTrue(seat.isRemoved(), "the seat stays behind"); h.succeed(); });
    }
}
