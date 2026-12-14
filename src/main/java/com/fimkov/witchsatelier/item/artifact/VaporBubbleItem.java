package com.fimkov.witchsatelier.item.artifact;

import com.fimkov.witchsatelier.registry.ModParticles;
import com.fimkov.witchsatelier.util.TimedBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Two trays with a water glyph inside. Held open (hold use), the air's moisture gathers between them; once they are
 * full the water is poured where the holder points, or into an empty bottle they carry.
 */
public class VaporBubbleItem extends Item {
    /** How long the trays are held open before they are full. */
    public static final int FILL_TICKS = 28;

    public VaporBubbleItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack self = p.getItemInHand(hand);
        if (p.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.pass(self);
        p.startUsingItem(hand);
        if (!level.isClientSide)
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.COPPER_TRAPDOOR_OPEN, SoundSource.PLAYERS, 0.5f, 1.6f);
        return InteractionResultHolder.consume(self);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!(level instanceof ServerLevel sl) || remaining % 3 != 0) return;
        // the air's moisture drifts in towards the open trays
        Vec3 at = hands(user);
        double a = sl.random.nextDouble() * Math.PI * 2, r = 0.7 + sl.random.nextDouble() * 0.4;
        Vec3 from = at.add(Math.cos(a) * r, (sl.random.nextDouble() - 0.3) * 0.5, Math.sin(a) * r);
        Vec3 v = at.subtract(from).scale(0.07);
        sl.sendParticles(ModParticles.mist(0x99E6F4FF), from.x, from.y, from.z, 0, v.x, v.y, v.z, 1);
    }

    /** About where the holder's hands are. */
    private static Vec3 hands(LivingEntity user) {
        return user.getEyePosition().add(user.getLookAngle().scale(0.55)).subtract(0, 0.45, 0);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (!(user instanceof Player p) || !(level instanceof ServerLevel sl)) return stack;
        BlockHitResult hit = getPlayerPOVHitResult(level, p, ClipContext.Fluid.NONE);
        BlockPos at = hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos().relative(hit.getDirection()) : null;
        if (at != null && level.getBlockState(at).canBeReplaced()) {
            if (sl.dimensionType().ultraWarm()) {
                sl.sendParticles(ParticleTypes.CLOUD, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.02);
                sl.playSound(null, at, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 1.4f);
            } else {
                TimedBlocks.set(sl, at, Blocks.WATER.defaultBlockState(), 20 * 30);
                sl.sendParticles(ParticleTypes.SPLASH, at.getX() + 0.5, at.getY() + 0.9, at.getZ() + 0.5, 20, 0.3, 0.1, 0.3, 0.1);
                sl.playSound(null, at, SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 1f, 1.1f);
            }
            stack.hurtAndBreak(1, p, p.getUsedItemHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
            p.getCooldowns().addCooldown(this, 100);
            return stack;
        }
        int slot = p.getInventory().findSlotMatchingItem(new ItemStack(Items.GLASS_BOTTLE));
        Vec3 h = hands(p);
        if (slot >= 0) {
            p.getInventory().getItem(slot).shrink(1);
            ItemStack water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
            if (!p.getInventory().add(water)) p.drop(water, false);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1f, 1f);
            sl.sendParticles(ParticleTypes.BUBBLE_POP, h.x, h.y, h.z, 10, 0.15, 0.15, 0.15, 0.02);
            p.getCooldowns().addCooldown(this, 40);
        } else {
            // nowhere to put it: the water runs out between the fingers
            sl.sendParticles(ParticleTypes.SPLASH, h.x, h.y, h.z, 16, 0.15, 0.05, 0.15, 0.05);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 0.4f, 1.6f);
            p.getCooldowns().addCooldown(this, 20);
        }
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return FILL_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.witchsatelier.vapor_bubble.desc").withStyle(ChatFormatting.GRAY));
    }
}
