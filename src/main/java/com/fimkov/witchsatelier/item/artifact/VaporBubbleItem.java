package com.fimkov.witchsatelier.item.artifact;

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
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Two loose shallow saucers with the vapor seal inked inside each. Held in use, the upper one is lifted off the lower
 * and the air's moisture spirals in between them, gathering into water that fills the whole space between. It stays
 * until the holder leans them to pour by looking down ({@link #POUR_PITCH}); then it pours off the lower saucer's lip
 * where she points, or into an empty bottle she carries. Let go before that and the saucers close on it: the water
 * runs out between the fingers and is lost.
 *
 * <p>The client draws all of this from the use itself (who uses it, for how long, and where they look), so it is the
 * same for the holder and anyone watching; see the client's {@code VaporBubble}.
 */
public class VaporBubbleItem extends Item {
    /** How long the saucers are held apart before the water has all gathered. */
    public static final int FILL_TICKS = 30;
    /** How far down (degrees) the holder looks to tip the saucers, and how long the pour runs before the water lands. */
    public static final float POUR_PITCH = 35;
    public static final int POUR_TICKS = 12;
    /** Looking back up by this much stops a pour that has not landed yet. */
    public static final float POUR_SLACK = 5;

    /** How long each holder has had the saucers tipped (server side). */
    private static final Map<LivingEntity, Integer> TIPPED = new WeakHashMap<>();

    public VaporBubbleItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack self = p.getItemInHand(hand);
        if (p.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.pass(self);
        p.startUsingItem(hand);
        if (!level.isClientSide) {
            TIPPED.remove(p);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.COPPER_TRAPDOOR_OPEN, SoundSource.PLAYERS, 0.5f, 1.6f);
        }
        return InteractionResultHolder.consume(self);
    }

    /** Whether saucers held this long, by someone looking this far down, are tipped (with {@code tipped} ticks of pour so far). */
    public static boolean tipped(int used, float pitch, int tipped) {
        return used >= FILL_TICKS && pitch >= (tipped > 0 ? POUR_PITCH - POUR_SLACK : POUR_PITCH);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!(level instanceof ServerLevel sl)) return;
        int used = getUseDuration(stack, user) - remaining;
        if (used == FILL_TICKS) sl.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 0.35f, 1.7f);
        int tipped = TIPPED.getOrDefault(user, 0);
        tipped = tipped(used, user.getXRot(), tipped) ? tipped + 1 : 0;
        TIPPED.put(user, tipped);
        if (tipped >= POUR_TICKS && user instanceof Player p) {
            TIPPED.remove(user);
            pour(stack, sl, p);
            user.stopUsingItem();
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!(level instanceof ServerLevel sl)) return;
        TIPPED.remove(user);
        int used = getUseDuration(stack, user) - remaining;
        if (used < 8) return;
        // the saucers close on what has gathered and it runs out between the fingers
        Vec3 h = hands(user);
        sl.sendParticles(ParticleTypes.SPLASH, h.x, h.y, h.z, 6 + Math.min(10, used / 3), 0.12, 0.05, 0.12, 0.05);
        level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.COPPER_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 0.5f, 1.7f);
        if (user instanceof Player p) p.getCooldowns().addCooldown(this, 10);
    }

    /** About where the holder's hands are. */
    private static Vec3 hands(LivingEntity user) {
        return user.getEyePosition().add(user.getLookAngle().scale(0.55)).subtract(0, 0.45, 0);
    }

    /** The water leaves the lids: onto the block she points at, else into an empty bottle she carries, else away. */
    private void pour(ItemStack stack, ServerLevel sl, Player p) {
        Level level = sl;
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
            return;
        }
        int slot = p.getInventory().findSlotMatchingItem(new ItemStack(Items.GLASS_BOTTLE));
        Vec3 h = hands(p);
        if (slot >= 0) {
            p.getInventory().getItem(slot).shrink(1);
            ItemStack water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
            if (!p.getInventory().add(water)) p.drop(water, false);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1f, 1f);
            sl.sendParticles(ParticleTypes.BUBBLE_POP, h.x, h.y - 0.3, h.z, 10, 0.12, 0.12, 0.12, 0.02);
            p.getCooldowns().addCooldown(this, 40);
        } else {
            // nowhere to put it: the water runs away
            sl.sendParticles(ParticleTypes.SPLASH, h.x, h.y - 0.3, h.z, 16, 0.15, 0.05, 0.15, 0.05);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 0.4f, 1.6f);
            p.getCooldowns().addCooldown(this, 20);
        }
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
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
