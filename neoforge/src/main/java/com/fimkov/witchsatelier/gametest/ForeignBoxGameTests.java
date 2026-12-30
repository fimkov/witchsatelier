package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.ink.BloodInk;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.neoforge.NeoPlatform;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import static com.fimkov.witchsatelier.gametest.LabyrinthEndGameTests.bottle;
import static com.fimkov.witchsatelier.gametest.LabyrinthEndGameTests.box;
import static com.fimkov.witchsatelier.gametest.LabyrinthWayGameTests.TOWN;

/** His blood gets into other mods' boxes, as NeoForge has them. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class ForeignBoxGameTests {
    private ForeignBoxGameTests() {}

    /** Boxes only their own mod can open, through what they offer to everybody: one that lets things be set, one that only takes and gives. */
    @GameTest(template = TOWN, batch = "labyrinth_end_ink", timeoutTicks = 200)
    public static void hisBloodGetsIntoForeignBoxes(GameTestHelper h) {
        ItemStackHandler open = new ItemStackHandler(3), shut = new ItemStackHandler(3);
        for (ItemStackHandler b : new ItemStackHandler[]{open, shut}) {
            b.setStackInSlot(0, bottle(InkType.CONJURING, 5));
            b.setStackInSlot(2, box(bottle(InkType.LASTING, 1)));
        }
        var only = new IItemHandler() {
            @Override public int getSlots() { return shut.getSlots(); }
            @Override public ItemStack getStackInSlot(int i) { return shut.getStackInSlot(i); }
            @Override public ItemStack insertItem(int i, ItemStack s, boolean only) { return shut.insertItem(i, s, only); }
            @Override public ItemStack extractItem(int i, int n, boolean only) { return shut.extractItem(i, n, only); }
            @Override public int getSlotLimit(int i) { return shut.getSlotLimit(i); }
            @Override public boolean isItemValid(int i, ItemStack s) { return true; }
        };
        BloodInk.inside(new NeoPlatform.Box(open), 0);
        BloodInk.inside(new NeoPlatform.Box(only), 0);
        for (ItemStackHandler b : new ItemStackHandler[]{open, shut}) {
            if (!b.getStackInSlot(0).is(ModItems.BLOOD_INK.get()) || b.getStackInSlot(0).getCount() != 5) h.fail("not turned: " + b.getStackInSlot(0));
            if (!b.getStackInSlot(2).get(DataComponents.CONTAINER).copyOne().is(ModItems.BLOOD_INK.get())) h.fail("not turned inside the box in it");
        }
        h.succeed();
    }
}
