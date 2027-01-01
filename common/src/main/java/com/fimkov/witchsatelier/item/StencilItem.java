package com.fimkov.witchsatelier.item;

import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.recognize.Templates;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.Locale;

/**
 * A copper plate with a sigil or a sign cut out of it. Held with a pen in the other hand it lies down where its holder looks,
 * and the ink runs along the slot (see {@link com.fimkov.witchsatelier.glyph.SlotTrace}); it is never used up.
 */
public final class StencilItem extends Item {
    /** What is cut into it: one of the two is null. */
    public final Sigil sigil;
    public final SignType sign;

    public StencilItem(Sigil sigil, SignType sign, Properties p) {
        super(p.stacksTo(16));
        this.sigil = sigil;
        this.sign = sign;
    }

    public String shape() {
        return (sigil != null ? sigil.name() : sign.name()).toLowerCase(Locale.ROOT);
    }

    /** The lines of the slot, about one unit to each side of the middle, as the grimoire draws them. */
    public List<List<Pt>> slots() {
        return (sigil != null ? Templates.SIGILS.stream().filter(t -> t.sigil() == sigil) : Templates.SIGNS.stream().filter(t -> t.sign() == sign && !t.reversed()))
                .findFirst().orElseThrow().strokes();
    }

    /** The stencil in either hand, or none. */
    public static ItemStack held(Player p) {
        if (p == null) return ItemStack.EMPTY;
        if (p.getMainHandItem().getItem() instanceof StencilItem) return p.getMainHandItem();
        return p.getOffhandItem().getItem() instanceof StencilItem ? p.getOffhandItem() : ItemStack.EMPTY;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(sigil != null ? "item.witchsatelier.stencil.sigil" : "item.witchsatelier.stencil.sign").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.witchsatelier.stencil.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
