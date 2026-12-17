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

    // ---- the charge (only while the server's vaporBubbleNeedsCharge is on) ------------------------------------------

    /**
     * The water a bubble holds and how much it can hold, in millibuckets. Without the server's vaporBubbleNeedsCharge a
     * bubble carries none and its water never runs out (as in canon: the seal draws it out of the air). With it, the air
     * gives only what the saucers hold, and they are filled again by holding them open over a lit Water glyph drawn on a
     * block: the water the glyph wells up rises between them ({@link #litWaterGlyph}).
     */
    public record Charge(int water, int capacity) {
        public static final com.mojang.serialization.Codec<Charge> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                com.mojang.serialization.Codec.INT.fieldOf("water").forGetter(Charge::water),
                com.mojang.serialization.Codec.INT.fieldOf("capacity").forGetter(Charge::capacity)).apply(i, Charge::new));
        public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, Charge> STREAM_CODEC =
                net.minecraft.network.codec.StreamCodec.composite(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, Charge::water,
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT, Charge::capacity, Charge::new);
    }

    /** One bucket, and what each way of pouring costs: a cauldron level or a bottle is a third of a bucket. */
    public static final int BUCKET = 1000, THIRD = 334;
    /** How much water a lit Water glyph puts between the open saucers, every {@link #REFILL_EVERY} ticks. */
    public static final int REFILL = 1000, REFILL_EVERY = 10;

    /** Whether the server has bubbles hold a limited charge. */
    public static boolean needsCharge() {
        return com.fimkov.witchsatelier.config.ServerConfig.get(com.fimkov.witchsatelier.config.ServerConfig.VAPOR_BUBBLE_NEEDS_CHARGE);
    }

    public static int capacity() {
        return com.fimkov.witchsatelier.config.ServerConfig.get(com.fimkov.witchsatelier.config.ServerConfig.VAPOR_BUBBLE_BUCKETS) * BUCKET;
    }

    /** The bubble's charge, or null when its water never runs out. */
    public static Charge charge(ItemStack stack) {
        return stack.get(com.fimkov.witchsatelier.registry.ModComponents.VAPOR_CHARGE.get());
    }

    /**
     * Keeps a bubble's charge in step with the server's setting: a bubble comes full when charges are turned on, and
     * loses its charge (its water never running out again) when they are turned off.
     */
    public static void settle(ItemStack stack) {
        Charge c = charge(stack);
        if (!needsCharge()) {
            if (c != null) stack.remove(com.fimkov.witchsatelier.registry.ModComponents.VAPOR_CHARGE.get());
            return;
        }
        int cap = capacity();
        if (c == null) stack.set(com.fimkov.witchsatelier.registry.ModComponents.VAPOR_CHARGE.get(), new Charge(cap, cap));
        else if (c.capacity() != cap) stack.set(com.fimkov.witchsatelier.registry.ModComponents.VAPOR_CHARGE.get(), new Charge(Math.min(c.water(), cap), cap));
    }

    /** Whether the bubble has {@code mb} of water to give (always, without a charge). */
    public static boolean has(ItemStack stack, int mb) {
        Charge c = charge(stack);
        return c == null || c.water() >= mb;
    }

    /** How much water the bubble can give, up to {@code mb}. */
    public static int available(ItemStack stack, int mb) {
        Charge c = charge(stack);
        return c == null ? mb : Math.max(0, Math.min(mb, c.water()));
    }

    /** Takes {@code mb} of water out of the bubble (nothing, without a charge). */
    public static void spend(ItemStack stack, int mb) {
        Charge c = charge(stack);
        if (c != null) stack.set(com.fimkov.witchsatelier.registry.ModComponents.VAPOR_CHARGE.get(), new Charge(Math.max(0, c.water() - mb), c.capacity()));
    }

    /** Puts up to {@code mb} of water into the bubble; returns how much went in. */
    public static int refill(ItemStack stack, int mb) {
        Charge c = charge(stack);
        if (c == null) return 0;
        int in = Math.max(0, Math.min(mb, c.capacity() - c.water()));
        if (in > 0) stack.set(com.fimkov.witchsatelier.registry.ModComponents.VAPOR_CHARGE.get(), new Charge(c.water() + in, c.capacity()));
        return in;
    }

    /** How much water shows between the saucers, 0..1: all of it without a charge, else up to a bucket's worth. */
    public static double shown(ItemStack stack) {
        Charge c = charge(stack);
        return c == null ? 1 : Math.max(0, Math.min(1, c.water() / (double) BUCKET));
    }

    /**
     * A lit Water glyph drawn on a block that open saucers at {@code hands} are held over: within its ring (and a little
     * beyond) and no more than a few blocks in front of it. Null when there is none.
     */
    public static com.fimkov.witchsatelier.spell.ActiveSpell litWaterGlyph(ServerLevel level, Vec3 hands) {
        for (var s : com.fimkov.witchsatelier.glyph.GlyphService.activeSpells(level)) {
            if (s.handheld || s.worn || s.plane == null || s.stopped() || s.waiting() || s.cooling()) continue;
            var p = s.program;
            if (p.element() != com.fimkov.witchsatelier.glyph.model.Sigil.WATER) continue;
            Vec3 rel = hands.subtract(p.origin());
            double along = rel.dot(p.normal());
            if (along < -0.2 || along > 3.5) continue;
            if (rel.subtract(p.normal().scale(along)).length() <= Math.max(1.2, p.radius()) + 1.0) return s;
        }
        return null;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity holder, int slot, boolean selected) {
        if (!level.isClientSide && holder.tickCount % 20 == 0) settle(stack);
    }

    /**
     * Held open over a lit Water glyph, the saucers fill: the water the glyph wells up rises between them. True while
     * they take water in (then they pour nothing).
     */
    private static boolean refillFromGlyph(ServerLevel sl, LivingEntity user, ItemStack stack, int used) {
        Charge c = charge(stack);
        if (c == null || used < 8 || c.water() >= c.capacity()) return false;
        Vec3 h = hands(user);
        var glyph = litWaterGlyph(sl, h);
        if (glyph == null) return false;
        Vec3 o = glyph.program.origin();
        // a thread of drops rising from the ring into the saucers
        for (int i = 0; i < 3; i++) {
            double t = sl.random.nextDouble();
            Vec3 at = o.add(h.subtract(o).scale(t)).add(sl.random.nextGaussian() * 0.08, 0, sl.random.nextGaussian() * 0.08);
            Vec3 v = h.subtract(o).normalize().scale(0.18);
            sl.sendParticles(com.fimkov.witchsatelier.spell.ElementLook.droplet(), at.x, at.y, at.z, 0, v.x, v.y, v.z, 1);
        }
        if (used % REFILL_EVERY == 0) {
            refill(stack, REFILL);
            Charge now = charge(stack);
            float pitch = 0.9f + 0.8f * now.water() / (float) Math.max(1, now.capacity());
            sl.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 0.5f, pitch);
            sl.sendParticles(ParticleTypes.SPLASH, h.x, h.y, h.z, 4, 0.12, 0.05, 0.12, 0.03);
        }
        return true;
    }

    /** The saucers are dry: a few last drops and nothing pours. */
    private static void dry(ServerLevel sl, Player p) {
        Vec3 h = hands(p);
        sl.sendParticles(ParticleTypes.DRIPPING_WATER, h.x, h.y - 0.2, h.z, 2, 0.08, 0.02, 0.08, 0);
        sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.COPPER_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 0.25f, 2f);
    }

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
        if (refillFromGlyph(sl, user, stack, used)) {
            TIPPED.put(user, 0);
            return;
        }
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
    public void pour(ItemStack stack, ServerLevel sl, Player p) {
        if (!has(stack, 1)) {
            dry(sl, p);
            return;
        }
        BlockHitResult hit = getPlayerPOVHitResult(sl, p, ClipContext.Fluid.NONE);
        EquipmentSlot slot = p.getUsedItemHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
        boolean onBlock = hit.getType() == HitResult.Type.BLOCK;
        BlockPos into = onBlock ? hit.getBlockPos() : null;
        boolean container = false;
        if (onBlock) {
            BlockState state = sl.getBlockState(into);
            if (state.getBlock() instanceof AbstractCauldronBlock) {
                container = true;
                if (has(stack, THIRD) && fillCauldron(sl, into, state, p)) {
                    spend(stack, THIRD);
                    stack.hurtAndBreak(1, p, slot);
                    return;
                }
            } else {
                IFluidHandler tank = sl.getCapability(Capabilities.FluidHandler.BLOCK, into, hit.getDirection());
                if (tank != null) {
                    container = true;
                    int filled = fillTank(sl, into, tank, p, available(stack, MEASURE_MB));
                    if (filled > 0) {
                        spend(stack, filled);
                        stack.hurtAndBreak(1, p, slot);
                        return;
                    }
                }
            }
        }
        Vec3 h = hands(p);
        int bottle = p.getInventory().findSlotMatchingItem(new ItemStack(Items.GLASS_BOTTLE));
        if (bottle >= 0 && has(stack, THIRD)) {
            spend(stack, THIRD);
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
            // a new source takes a bucket; pouring on one it made already takes a measure
            int cost = fresh ? BUCKET : MEASURE_MB;
            if (!has(stack, cost)) {
                dry(sl, p);
                return;
            }
            spend(stack, cost);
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
    private static int fillTank(ServerLevel sl, BlockPos pos, IFluidHandler tank, Player p, int most) {
        if (most <= 0) return 0;
        int filled = tank.fill(new FluidStack(Fluids.WATER, most), IFluidHandler.FluidAction.EXECUTE);
        if (filled <= 0) return 0;
        sl.gameEvent(p, GameEvent.FLUID_PLACE, pos);
        sl.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.5f, 1.3f);
        Vec3 c = Vec3.atCenterOf(pos);
        sl.sendParticles(ParticleTypes.SPLASH, c.x, c.y + 0.5, c.z, 6, 0.2, 0.05, 0.2, 0.05);
        return filled;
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
        Charge c = charge(stack);
        lines.add(Component.translatable(c == null ? "item.witchsatelier.vapor_bubble.desc" : "item.witchsatelier.vapor_bubble.desc_charged")
                .withStyle(ChatFormatting.GRAY));
        if (c == null) return;
        lines.add(Component.translatable("item.witchsatelier.vapor_bubble.water", buckets(c.water()), buckets(c.capacity()))
                .withStyle(c.water() > 0 ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        if (stack.isDamaged())
            lines.add(Component.translatable("item.witchsatelier.vapor_bubble.wear", stack.getMaxDamage() - stack.getDamageValue(), stack.getMaxDamage())
                    .withStyle(ChatFormatting.DARK_GRAY));
    }

    /** Millibuckets as buckets, to a tenth. */
    private static String buckets(int mb) {
        double b = Math.floor(mb / 100.0) / 10.0;
        return b == Math.rint(b) ? String.valueOf((int) b) : String.valueOf(b);
    }

    // while it holds a charge, the bar under the item shows its water (its wear is in the tooltip)
    @Override
    public boolean isBarVisible(ItemStack stack) {
        return charge(stack) != null || super.isBarVisible(stack);
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        Charge c = charge(stack);
        if (c == null) return super.getBarWidth(stack);
        return Math.round(13f * c.water() / Math.max(1, c.capacity()));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return charge(stack) == null ? super.getBarColor(stack) : 0x4FA8FF;
    }
}
