package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.advancement.MagicTrigger;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public class StrangerEntity extends WanderingTrader {
    public static final String GIFT_TAG = "witchsatelier_stranger_gift";
    /** Entity events: the gift is being handed over (the renderer plays the giving), and the Stranger is leaving. */
    public static final byte GIFT_EVENT = 90, VANISH_EVENT = 91;
    public static final int GIFT_TICKS = 56, VANISH_TICKS = 40;

    /** Client side: the tick the giving and the leaving began on, or far in the past. */
    private int giftAt = -10000, vanishAt = -10000;

    public StrangerEntity(EntityType<? extends WanderingTrader> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.5).add(Attributes.FOLLOW_RANGE, 48);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!level().isClientSide && hand == InteractionHand.MAIN_HAND && !player.getPersistentData().getBoolean(GIFT_TAG)) {
            player.getPersistentData().putBoolean(GIFT_TAG, true);

            give(player, GlyphLibrary.volumeBook(GlyphLibrary.PRIMER, random));
            give(player, new ItemStack(ModItems.INK_PEN.get()));
            give(player, new ItemStack(ModItems.CONJURING_INK.get()));
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.NEUTRAL, 1f, 0.6f);
            if (level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.ENCHANT, getX(), getY() + 1.5, getZ(), 40, 0.5, 0.6, 0.5, 0.6);
            getLookControl().setLookAt(player);
            level().broadcastEntityEvent(this, GIFT_EVENT);
            MagicTrigger.fire(player, "stranger_gift");
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == GIFT_EVENT) giftAt = tickCount;
        else if (id == VANISH_EVENT) vanishAt = tickCount;
        else super.handleEntityEvent(id);
    }

    /** Ticks into the giving (with the frame's fraction), or -1 when not giving. Client side. */
    public float giftTime(float partialTick) {
        float t = tickCount - giftAt + partialTick;
        return t >= 0 && t < GIFT_TICKS ? t : -1;
    }

    /** Ticks into the leaving, or -1. It runs a little past VANISH_TICKS so one kept by a trade comes back. Client side. */
    public float vanishTime(float partialTick) {
        float t = tickCount - vanishAt + partialTick;
        return t >= 0 && t < VANISH_TICKS + 14 ? t : -1;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        // the moment before its time is up the Stranger turns in its cloak and is gone; the server takes it away
        // VANISH_TICKS later, unless a trade holds it
        if (!level().isClientSide && getDespawnDelay() == VANISH_TICKS && !isTrading()) level().broadcastEntityEvent(this, VANISH_EVENT);
        if (level().isClientSide) {
            float v = vanishTime(0);
            if (v > 8 && v < VANISH_TICKS && random.nextFloat() < 0.8f) {
                double a = random.nextDouble() * Math.PI * 2, r = 0.3 + 0.4 * (v / VANISH_TICKS);
                level().addParticle(ParticleTypes.ENCHANT, getX() + Math.cos(a) * r, getY() + 0.3 + random.nextDouble() * 1.6,
                        getZ() + Math.sin(a) * r, -Math.cos(a) * 0.4, 0.2, -Math.sin(a) * 0.4);
            }
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    private static void give(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    @Override
    protected void updateTrades() {
        MerchantOffers offers = getOffers();
        ItemStack book = GlyphLibrary.randomVolume(random);
        ItemStack page = GlyphLibrary.preparedPageItem(random);
        ItemStack page2 = GlyphLibrary.preparedPageItem(random);
        for (MerchantOffer o : List.of(
                new MerchantOffer(new ItemCost(Items.EMERALD, 12), book, 1, 10, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 8), GlyphLibrary.contraptionsBook(), 1, 8, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 16), GlyphLibrary.volumeBook(GlyphLibrary.RING_NOTES, random), 1, 12, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 2), page, 3, 2, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 2), page2, 3, 2, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 4), new ItemStack(ModItems.INK_PEN.get()), 2, 4, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 3), new ItemStack(ModItems.CONJURING_INK.get()), 6, 2, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 5), new ItemStack(ModItems.WATERPROOF_INK.get()), 3, 3, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 6), new ItemStack(ModItems.PALM_QUIRE.get()), 1, 5, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 8), new ItemStack(ModItems.SILVERWOOD_SAPLING.get()), 2, 5, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 2), new ItemStack(ModItems.BLACKENED_TWIG.get(), 4), 4, 2, 0.05f))) {
            offers.add(o);
        }
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        super.playStepSound(pos, state);
        if (random.nextInt(2) == 0) playSound(ModSounds.CLOTH_RUSTLE.get(), 0.35f, 0.85f + random.nextFloat() * 0.3f);
    }
}
