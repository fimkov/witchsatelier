package com.fimkov.witchsatelier.loot;

import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Grimoires, prepared pages and forbidden ones among what lies in old chests; the notes on the imagined ring, which teach for good, have a chance of their own. */
public record SpellLoot(float grimoireChance, float ringChance, float pageChance, float forbiddenChance) {
    public void add(List<ItemStack> loot, RandomSource rnd) {
        if (rnd.nextFloat() < grimoireChance) loot.add(GlyphLibrary.randomVolume(rnd));
        if (rnd.nextFloat() < ringChance) loot.add(GlyphLibrary.volumeBook(GlyphLibrary.RING_NOTES, rnd));
        if (rnd.nextFloat() < pageChance) {
            int n = 1 + rnd.nextInt(3);
            for (int i = 0; i < n; i++) loot.add(GlyphLibrary.preparedPageItem(rnd));
        }
        if (rnd.nextFloat() < forbiddenChance) loot.add(GlyphLibrary.forbiddenPageItem(rnd));
        if (rnd.nextFloat() < forbiddenChance * 0.25f) loot.add(GlyphLibrary.volumeBook(GlyphLibrary.FORBIDDEN_BOOK, rnd));
    }
}
