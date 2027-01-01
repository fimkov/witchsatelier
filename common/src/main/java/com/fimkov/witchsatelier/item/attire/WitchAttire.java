package com.fimkov.witchsatelier.item.attire;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.platform.Reg;
import com.fimkov.witchsatelier.platform.Registrar;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.EnumMap;
import java.util.List;

public final class WitchAttire {
    public static final Registrar<ArmorMaterial> MATERIALS = Registrar.of(Registries.ARMOR_MATERIAL);

    public static final Reg<ArmorMaterial, ArmorMaterial> WITCH_CLOTH = MATERIALS.register("witch_cloth", () -> new ArmorMaterial(
            Util.make(new EnumMap<>(ArmorItem.Type.class), m -> {
                m.put(ArmorItem.Type.HELMET, 1);
                m.put(ArmorItem.Type.CHESTPLATE, 3);
                m.put(ArmorItem.Type.LEGGINGS, 2);
                m.put(ArmorItem.Type.BOOTS, 1);
                m.put(ArmorItem.Type.BODY, 3);
            }),
            18, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.of(ItemTags.WOOL),
            List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "witch"))), 0f, 0f));

    /** The pointed hats a witch is known by. */
    public static final TagKey<Item> POINTED_HATS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "pointed_hats"));

    public static Holder<ArmorMaterial> material() {
        return WITCH_CLOTH.holder();
    }

    private WitchAttire() {}
}
