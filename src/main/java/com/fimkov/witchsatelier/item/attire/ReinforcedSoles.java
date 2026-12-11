package com.fimkov.witchsatelier.item.attire;

import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.world.item.ItemStack;

/**
  * Shoes with their soles lined in phantom membrane and feathers: a wider sole to draw the flight glyph on,
 * room for a ring wider than plain soles hold, which flies faster (see {@link com.fimkov.witchsatelier.spell.SoaringSpeed#ringShare}).
 * The shoes themselves add nothing to flight: witch attire gives no bonuses.
 */
public final class ReinforcedSoles {
    private ReinforcedSoles() {}

    public static boolean on(ItemStack stack) {
        return stack != null && com.fimkov.witchsatelier.glyph.page.PageKind.of(stack) == com.fimkov.witchsatelier.glyph.page.PageKind.BOOTS && Boolean.TRUE.equals(stack.get(ModComponents.REINFORCED_SOLES.get()));
    }

    /** A copy of {@code boots}, everything on them kept (glyph, enchantments, trim, dye, name, wear), with reinforced soles. */
    public static ItemStack reinforce(ItemStack boots) {
        ItemStack out = boots.copyWithCount(1);
        out.set(ModComponents.REINFORCED_SOLES.get(), true);
        return out;
    }
}
