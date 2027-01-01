package com.fimkov.witchsatelier.item.attire;

import com.fimkov.witchsatelier.registry.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.function.Function;

/** A hat or a cloak sewn at the tailor's table, as the people of Kalhn wear them; {@link Sewn} says how it is cut. */
public class SewnItem extends WitchAttireItem {
    /** The dyed cloth of a piece, put together in the game; set by the client. */
    public static Function<Sewn, ResourceLocation> clientTexture = s -> null;

    public SewnItem(Style style, Properties props) { super(style, props); }

    public static Sewn of(ItemStack s) {
        boolean cloak = s.getItem() instanceof SewnItem i && i.style == Style.SEWN_CLOAK;
        Sewn l = s.get(ModComponents.SEWN.get());
        return l != null && l.cloak() == cloak ? l : cloak ? Sewn.A_CLOAK : Sewn.A_HAT;
    }

    @Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, ArmorMaterial.Layer layer, boolean inner) { return clientTexture.apply(of(stack)); }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        Sewn l = of(stack);
        lines.add(Component.translatable("item.witchsatelier.sewn.cut", Component.translatable("sewn.witchsatelier.cut." + l.cut()), Component.translatable("sewn.witchsatelier.pattern." + l.pattern())).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, ctx, lines, flag);
    }
}
