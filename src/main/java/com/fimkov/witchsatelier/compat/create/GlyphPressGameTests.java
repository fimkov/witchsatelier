package com.fimkov.witchsatelier.compat.create;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphStamp;
import com.fimkov.witchsatelier.item.GlyphPlateItem;
import com.fimkov.witchsatelier.item.InkBottleItem;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * The Glyph Press driven by a creative motor, stamping plates on a depot. Registered by {@link CreateCompat} only when
 * Create is loaded (so it carries no {@code @GameTestHolder}, which would load it without Create). Their templates sit
 * in a namespace of their own so that runGameTestCreate runs them alone: the other GameTests' mock players cannot take
 * the payloads Create sends.
 */
@PrefixGameTestTemplate(false)
public final class GlyphPressGameTests {
    public static final String NAMESPACE = WitchsAtelier.MODID + "_create";
    private static final BlockPos DEPOT = new BlockPos(2, 1, 2), PRESS = new BlockPos(2, 3, 2), MOTOR = new BlockPos(2, 3, 1);

    private static Block create(String id) {
        Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(CreateCompat.MODID, id));
        if (b == Blocks.AIR) throw new IllegalStateException("no create:" + id);
        return b;
    }

    /** A depot, the press two blocks above it with its shaft along z, and a creative motor turning that shaft. */
    private static GlyphPressBlockEntity rig(GameTestHelper h, boolean powered) {
        for (int x = 0; x <= 4; x++) for (int z = 0; z <= 4; z++) h.setBlock(x, 0, z, Blocks.STONE);
        h.setBlock(DEPOT, create("depot"));
        h.setBlock(PRESS, CreateCompat.GLYPH_PRESS.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        if (powered) h.setBlock(MOTOR, create("creative_motor").defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.SOUTH));
        if (!(h.getBlockEntity(PRESS) instanceof GlyphPressBlockEntity press)) throw new IllegalStateException("no press entity");
        return press;
    }

    private static ItemStack template() {
        return GlyphPlateItem.drawn(new ItemStack(ModItems.GLYPH_PLATE.get()), GlyphLibrary.byName("lantern"), RandomSource.create(5));
    }

    private static IItemHandler depot(GameTestHelper h) {
        IItemHandler items = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(DEPOT), Direction.UP);
        if (items == null) throw new IllegalStateException("depot has no item handler");
        return items;
    }

    /** Plates on the depot: {blank, stamped with exactly the template's pages, anything else}. */
    private static int[] count(GameTestHelper h, GlyphPages want) {
        int[] n = new int[3];
        IItemHandler items = depot(h);
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack s = items.getStackInSlot(i);
            if (s.isEmpty()) continue;
            if (GlyphStamp.isBlank(s)) n[0] += s.getCount();
            else if (want.equals(s.get(ModComponents.GLYPH_PAGES.get()))) n[1] += s.getCount();
            else n[2] += s.getCount();
        }
        return n;
    }

    @GameTest(template = "empty", templateNamespace = GlyphPressGameTests.NAMESPACE, timeoutTicks = 900)
    public static void pressStampsBlankPlatesOnADepot(GameTestHelper h) {
        GlyphPressBlockEntity press = rig(h, true);
        ItemStack template = template();
        GlyphPages want = template.get(ModComponents.GLYPH_PAGES.get());
        int cost = GlyphStamp.costOf(template);
        h.assertTrue(cost > 0, "the template costs no ink: " + cost);
        h.assertTrue(press.pour(InkType.CONJURING, InkBottleItem.UNITS), "the press took no ink");
        h.assertTrue(press.insertTemplate(template), "the press took no template");
        depot(h).insertItem(0, new ItemStack(ModItems.GLYPH_PLATE.get(), 2), false);
        h.succeedWhen(() -> {
            int[] n = count(h, want);
            h.assertTrue(n[2] == 0, "a plate came out with another glyph");
            h.assertTrue(n[1] == 2 && n[0] == 0, "stamped " + n[1] + ", blank " + n[0]);
            h.assertTrue(press.inkAmount() == InkBottleItem.UNITS - 2 * cost,
                    "ink left " + press.inkAmount() + ", expected " + (InkBottleItem.UNITS - 2 * cost));
            h.assertTrue(GlyphStamp.isTemplate(press.template()), "the template left the press");
        });
    }

    @GameTest(template = "empty", templateNamespace = GlyphPressGameTests.NAMESPACE, timeoutTicks = 400)
    public static void pressWithoutInkLeavesPlatesBlank(GameTestHelper h) {
        GlyphPressBlockEntity press = rig(h, true);
        ItemStack template = template();
        GlyphPages want = template.get(ModComponents.GLYPH_PAGES.get());
        press.insertTemplate(template);
        depot(h).insertItem(0, new ItemStack(ModItems.GLYPH_PLATE.get(), 1), false);
        h.runAfterDelay(300, () -> {
            int[] n = count(h, want);
            h.assertTrue(n[0] == 1 && n[1] == 0 && n[2] == 0, "blank " + n[0] + ", stamped " + n[1]);
            h.assertFalse(press.pressing.running, "the press is pressing with no ink");
            h.succeed();
        });
    }

    @GameTest(template = "empty", templateNamespace = GlyphPressGameTests.NAMESPACE, timeoutTicks = 400)
    public static void pressNeedsRotation(GameTestHelper h) {
        GlyphPressBlockEntity press = rig(h, false);
        ItemStack template = template();
        GlyphPages want = template.get(ModComponents.GLYPH_PAGES.get());
        press.pour(InkType.CONJURING, InkBottleItem.UNITS);
        press.insertTemplate(template);
        depot(h).insertItem(0, new ItemStack(ModItems.GLYPH_PLATE.get(), 1), false);
        h.runAfterDelay(300, () -> {
            int[] n = count(h, want);
            h.assertTrue(n[0] == 1 && n[1] == 0, "blank " + n[0] + ", stamped " + n[1]);
            h.assertTrue(press.inkAmount() == InkBottleItem.UNITS, "ink was spent without rotation");
            h.succeed();
        });
    }

    @GameTest(template = "empty", templateNamespace = GlyphPressGameTests.NAMESPACE, timeoutTicks = 20)
    public static void pressTakesOneInkAndOneTemplate(GameTestHelper h) {
        GlyphPressBlockEntity press = rig(h, false);
        h.assertFalse(press.pour(InkType.BLOOD, InkBottleItem.UNITS), "the press took blood ink");
        h.assertTrue(press.pour(InkType.WATERPROOF, InkBottleItem.UNITS), "the press refused waterproof ink");
        h.assertFalse(press.pour(InkType.CONJURING, InkBottleItem.UNITS), "the press mixed two inks");
        for (int i = 1; i < GlyphPressBlockEntity.CAPACITY / InkBottleItem.UNITS; i++)
            h.assertTrue(press.pour(InkType.WATERPROOF, InkBottleItem.UNITS), "the press filled up early");
        h.assertFalse(press.pour(InkType.WATERPROOF, InkBottleItem.UNITS), "the press overflowed");
        h.assertFalse(press.insertTemplate(new ItemStack(ModItems.GLYPH_PLATE.get())), "a blank plate became the template");
        h.assertTrue(press.insertTemplate(template()), "the press refused a drawn plate");
        h.assertFalse(press.insertTemplate(template()), "the press took a second template");
        // the stamp is laid in the press's ink, stroke for stroke
        ItemStack copy = GlyphStamp.stamp(press.template(), new ItemStack(ModItems.GLYPH_PLATE.get()), press.ink());
        GlyphPages gp = copy.get(ModComponents.GLYPH_PAGES.get());
        h.assertTrue(gp != null && gp.page(0).strokes().size() == press.template().get(ModComponents.GLYPH_PAGES.get()).page(0).strokes().size(),
                "the copy lost strokes");
        h.assertTrue(gp.page(0).strokes().stream().allMatch(s -> s.ink() == InkType.WATERPROOF), "the copy is not in the press's ink");
        h.succeed();
    }
}
