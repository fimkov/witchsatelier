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
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Two loose shallow saucers with the vapor seal inked inside each. Held in use, the upper one is lifted off the lower
 * and the air's moisture spirals in between them, gathering into water that fills the whole space between. It stays
 * until the holder leans them to pour by looking down ({@link #POUR_PITCH}); then it pours off the lower saucer's lip in
 * a steady stream that never runs out, one measure every {@link #POUR_EVERY} ticks: into a container under it (a
 * cauldron, or any block that takes fluid, such as Create's tanks and basins), else into the empty bottles she carries,
 * else onto where she points. Looking back up stops the stream and the water stays; letting go closes the saucers and
 * it is gone.
 *
 * <p>The client draws all of this from the use itself (who uses it, for how long, and where they look), so it is the
 * same for the holder and anyone watching; see the client's {@code VaporBubble}.
 */
public class VaporBubbleItem extends Item {
    /** How long the saucers are held apart before the water has all gathered. */
    public static final int FILL_TICKS = 56;
    /** How far down (degrees) the holder looks to tip the saucers, and how long the pour runs before the water lands. */
    public static final float POUR_PITCH = 35;
    public static final int POUR_TICKS = 12;
    /** While it stays tipped the stream runs on: one more measure of water lands every this many ticks. */
    public static final int POUR_EVERY = 12;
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
        // the water never runs out: as long as she keeps it tipped, a measure lands every so often
        if (tipped >= POUR_TICKS && (tipped - POUR_TICKS) % POUR_EVERY == 0 && user instanceof Player p) pour(stack, sl, p);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!(level instanceof ServerLevel sl)) return;
        TIPPED.remove(user);
        int used = getUseDuration(stack, user) - remaining;
        if (used < 8) return;
        // the saucers close on the water and it is gone, running out between the fingers
        Vec3 h = hands(user);
        sl.sendParticles(ParticleTypes.SPLASH, h.x, h.y, h.z, 6 + Math.min(10, used / 3), 0.12, 0.05, 0.12, 0.05);
        level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.COPPER_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 0.5f, 1.7f);
        if (user instanceof Player p) p.getCooldowns().addCooldown(this, 10);
    }

    /** About where the holder's hands are. */
    private static Vec3 hands(LivingEntity user) {
        return user.getEyePosition().add(user.getLookAngle().scale(0.55)).subtract(0, 0.45, 0);
    }

    /** How much water one measure of the stream puts into a fluid container (a Create tank or basin, and the like). */
    public static final int MEASURE_MB = 250;

    /**
     * One measure of the stream, wherever it lands: first into a container under it (a cauldron rises one level; any
     * block that takes fluid on that side gets {@link #MEASURE_MB}), then into an empty bottle she carries, then onto
     * the block she points at (a source where it lands, only if that is free, as a bucket would; pouring on keeps the
     * same one there); else it runs away. A container that is full or holds something else (lava, powder snow) takes
     * nothing and gets no water put on top of it. Each measure that fills something wears the bubble by one.
     */
    private void pour(ItemStack stack, ServerLevel sl, Player p) {
        BlockHitResult hit = getPlayerPOVHitResult(sl, p, ClipContext.Fluid.NONE);
        EquipmentSlot slot = p.getUsedItemHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
        boolean onBlock = hit.getType() == HitResult.Type.BLOCK;
        BlockPos into = onBlock ? hit.getBlockPos() : null;
        boolean container = false;
        if (onBlock) {
            BlockState state = sl.getBlockState(into);
            if (state.getBlock() instanceof AbstractCauldronBlock) {
                container = true;
                if (fillCauldron(sl, into, state, p)) {
                    stack.hurtAndBreak(1, p, slot);
                    return;
                }
            } else {
                IFluidHandler tank = sl.getCapability(Capabilities.FluidHandler.BLOCK, into, hit.getDirection());
                if (tank != null) {
                    container = true;
                    if (fillTank(sl, into, tank, p)) {
                        stack.hurtAndBreak(1, p, slot);
                        return;
                    }
                }
            }
        }
        Vec3 h = hands(p);
        int bottle = p.getInventory().findSlotMatchingItem(new ItemStack(Items.GLASS_BOTTLE));
        if (bottle >= 0) {
            p.getInventory().getItem(bottle).shrink(1);
            ItemStack water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
            if (!p.getInventory().add(water)) p.drop(water, false);
            sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1f, 1f);
            sl.sendParticles(ParticleTypes.BUBBLE_POP, h.x, h.y - 0.3, h.z, 6, 0.12, 0.12, 0.12, 0.02);
            stack.hurtAndBreak(1, p, slot);
            return;
        }
        BlockPos at = onBlock && !container ? into.relative(hit.getDirection()) : null;
        if (at != null && sl.getBlockState(at).canBeReplaced()) {
            if (sl.dimensionType().ultraWarm()) {
                sl.sendParticles(ParticleTypes.CLOUD, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.02);
                sl.playSound(null, at, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5f, 1.4f);
                return;
            }
            boolean fresh = !sl.getFluidState(at).isSourceOfType(Fluids.WATER);
            // a fresh source where it lands; poured on, the one it made there lasts longer (a world's own water is left be)
            if (fresh) TimedBlocks.set(sl, at, Blocks.WATER.defaultBlockState(), 20 * 30);
            else TimedBlocks.extend(sl, at, 20 * 30);
            sl.sendParticles(ParticleTypes.SPLASH, at.getX() + 0.5, at.getY() + 0.9, at.getZ() + 0.5, 10, 0.25, 0.1, 0.25, 0.1);
            if (fresh) sl.playSound(null, at, SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 0.8f, 1.1f);
            stack.hurtAndBreak(1, p, slot);
            return;
        }
        // nowhere to put it: the water runs away (off a full container, or off the edge of her reach)
        Vec3 off = onBlock ? hit.getLocation() : h.add(0, -0.3, 0);
        sl.sendParticles(ParticleTypes.SPLASH, off.x, off.y, off.z, 8, 0.15, 0.05, 0.15, 0.05);
    }

    /** An empty cauldron becomes a water cauldron of one level; a water cauldron rises by one, up to full. */
    private static boolean fillCauldron(ServerLevel sl, BlockPos pos, BlockState state, Player p) {
        BlockState next;
        if (state.is(Blocks.CAULDRON)) next = Blocks.WATER_CAULDRON.defaultBlockState();
        else if (state.is(Blocks.WATER_CAULDRON) && state.getValue(LayeredCauldronBlock.LEVEL) < LayeredCauldronBlock.MAX_FILL_LEVEL)
            next = state.setValue(LayeredCauldronBlock.LEVEL, state.getValue(LayeredCauldronBlock.LEVEL) + 1);
        else return false;
        sl.setBlockAndUpdate(pos, next);
        sl.gameEvent(p, GameEvent.FLUID_PLACE, pos);
        sl.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6f, 1.2f);
        sl.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5, 8, 0.2, 0.05, 0.2, 0.05);
        return true;
    }

    /** Any block that takes fluid on the side the stream meets: one measure of water, or as much as still fits. */
    private static boolean fillTank(ServerLevel sl, BlockPos pos, IFluidHandler tank, Player p) {
        int filled = tank.fill(new FluidStack(Fluids.WATER, MEASURE_MB), IFluidHandler.FluidAction.EXECUTE);
        if (filled <= 0) return false;
        sl.gameEvent(p, GameEvent.FLUID_PLACE, pos);
        sl.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.5f, 1.3f);
        Vec3 c = Vec3.atCenterOf(pos);
        sl.sendParticles(ParticleTypes.SPLASH, c.x, c.y + 0.5, c.z, 6, 0.2, 0.05, 0.2, 0.05);
        return true;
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
