package com.fimkov.witchsatelier.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.fimkov.witchsatelier.WitchsAtelier;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

public class SpellLootModifier extends LootModifier {
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> SERIALIZERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, WitchsAtelier.MODID);

    public static final MapCodec<SpellLootModifier> CODEC = RecordCodecBuilder.mapCodec(inst -> codecStart(inst).and(inst.group(
            Codec.FLOAT.fieldOf("grimoire_chance").forGetter(m -> m.chances.grimoireChance()),
            Codec.FLOAT.fieldOf("ring_chance").forGetter(m -> m.chances.ringChance()),
            Codec.FLOAT.fieldOf("page_chance").forGetter(m -> m.chances.pageChance()),
            Codec.FLOAT.optionalFieldOf("forbidden_chance", 0f).forGetter(m -> m.chances.forbiddenChance()))).apply(inst, SpellLootModifier::new));

    public static final Supplier<MapCodec<SpellLootModifier>> SPELL_LOOT = SERIALIZERS.register("spell_loot", () -> CODEC);

    private final SpellLoot chances;

    public SpellLootModifier(LootItemCondition[] conditions, float grimoireChance, float ringChance, float pageChance, float forbiddenChance) {
        super(conditions);
        chances = new SpellLoot(grimoireChance, ringChance, pageChance, forbiddenChance);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext ctx) {
        chances.add(loot, ctx.getRandom());
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
