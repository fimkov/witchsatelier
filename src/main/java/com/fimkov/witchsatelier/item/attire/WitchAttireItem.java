package com.fimkov.witchsatelier.item.attire;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.item.artifact.Awakening;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;

import java.util.List;

public class WitchAttireItem extends ArmorItem {
    public enum Style {
        APPRENTICE_HAT(Type.HELMET, "apprentice_hat"),
        WITCH_HAT(Type.HELMET, "witch_hat"),
        BRIMHAT_HAT(Type.HELMET, "brimhat_hat"),
        ROBE(Type.CHESTPLATE, "witch_capelet"),
        MANTLE(Type.CHESTPLATE, "witch_mantle"),

        MIRROR_MANTLE(Type.CHESTPLATE, "mirror_mantle"),

        BOOTS(Type.BOOTS, null);

        public final Type type;

        public final String texture;

        Style(Type type, String texture) {
            this.type = type;
            this.texture = texture;
        }
    }

    public final Style style;

    public WitchAttireItem(Style style, Properties props) {
        super(WitchAttire.material(), style.type, props.durability(style.type.getDurability(37)).fireResistant());
        this.style = style;
    }

    @Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, ArmorMaterial.Layer layer, boolean inner) {
        if (style.texture == null) return null;
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/models/armor/" + style.texture + trimSuffix(stack) + ".png");
    }

    /** The Brimhat's Hat in the trim of one of the Brimhats' looks (0 bone, 1 ash; 2, the gold, is the plain hat). */
    public static void setBrimTrim(ItemStack hat, int look) {
        if (look < 0 || look >= 2) return;
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        t.putInt("BrimTrim", look);
        hat.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(t));
    }

    public static int brimTrim(ItemStack hat) {
        var d = hat.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (d == null) return 2;
        var t = d.copyTag();
        return t.contains("BrimTrim") ? Math.floorMod(t.getInt("BrimTrim"), 3) : 2;
    }

    /** The texture of the Brimhat's Hat for a look: brimhat_hat_1 (bone), brimhat_hat_2 (ash), brimhat_hat (gold). */
    public static String brimHatTexture(int look) {
        return look == 0 || look == 1 ? "textures/models/armor/brimhat_hat_" + (look + 1) + ".png" : "textures/models/armor/brimhat_hat.png";
    }

    private String trimSuffix(ItemStack stack) {
        if (style != Style.BRIMHAT_HAT) return "";
        int t = brimTrim(stack);
        return t < 2 ? "_" + (t + 1) : "";
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (style != Style.MIRROR_MANTLE || level.isClientSide || Awakening.dormant(stack) || !(entity instanceof net.minecraft.server.level.ServerPlayer p)) return;
        if (p.getItemBySlot(EquipmentSlot.CHEST) == stack) Borrowshade.tick(p, stack);
    }

    public static boolean hidden(LivingEntity le) {
        return Borrowshade.veiled(le);
    }

    public static void onChangeTarget(LivingChangeTargetEvent e) {
        if (e.getNewAboutToBeSetTarget() != null && hidden(e.getNewAboutToBeSetTarget())) e.setCanceled(true);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        if (style.type == Type.HELMET) {
            lines.add(Component.translatable("item.witchsatelier.attire.flavor").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        }
        if (style == Style.MIRROR_MANTLE) lines.add(Component.translatable(Borrowshade.struck(stack)
                ? "item.witchsatelier.mirror_mantle.struck_desc" : "item.witchsatelier.mirror_mantle.desc").withStyle(ChatFormatting.GRAY));
        if (style == Style.MIRROR_MANTLE && Borrowshade.struck(stack))
            lines.add(Component.translatable("item.witchsatelier.mirror_mantle.struck").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        if (style == Style.BRIMHAT_HAT) lines.add(Component.translatable("item.witchsatelier.brimhat_hat.desc").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
    }
}
