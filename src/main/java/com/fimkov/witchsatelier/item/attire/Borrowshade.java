package com.fimkov.witchsatelier.item.attire;

import com.fimkov.witchsatelier.item.artifact.Awakening;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The Mirror Mantle of Borrowshade, after the manga: its Mirror and Gathering Shadows signs cast an illusion that
 * mirrors the look of the animals nearby, so that a witch who crouches and keeps still among them is taken for one of
 * them, by people and creatures alike (Alaira and the others hid so among the brushbuddies). A mantle whose Mirror sign
 * was rubbed out (as Euini did with his) mirrors nothing: it only gathers the shadows round its wearer, and she fades
 * into the shade.
 * <p>
 * The server keeps who is veiled and as what, and tells the players about (the wearer too) with a {@link Look}; each
 * client then draws the borrowed animal, or the fading into shade, in place of the player. Moving, standing up,
 * striking, using something or being hurt breaks the veil; after a blow or a hurt it takes a little longer to settle
 * again. Creatures do not take a veiled witch for a target, and those that had her as one let her go.
 */
public final class Borrowshade {
    private Borrowshade() {}

    public static final byte NONE = 0, MIMIC = 1, SHADE = 2;

    /** How far the mantle looks for an animal to mirror. */
    public static final double REACH = 12;
    /** Ticks of crouching still before the veil takes. */
    public static final int SETTLE = 10;
    /** Ticks the illusion takes to come and to go, on the clients; the shade's true invisibility starts after it. */
    public static final int FADE = 10;
    /** How much a crouching witch may drift in a tick and still count as keeping still. */
    private static final double STILL = 0.04;
    /** How far players are told. */
    private static final double RANGE = 96;
    /** Ticks a rag must rub a mantle's Mirror sign before it is gone. */
    public static final int RUB_TICKS = 40;

    /** A veil on one witch: what kind, the mirrored animal's look (for a mimic), and how long she had kept still when it took. */
    record Veil(byte kind, CompoundTag look, int since) {}

    private static final class Still {
        Vec3 last;
        int ticks;
    }

    private static final Map<UUID, Veil> VEILS = new HashMap<>();
    private static final Map<UUID, Still> STILLS = new HashMap<>();

    /** Who is veiled as what, sent to the players about: a kind, and for a mimic the borrowed animal's saved look. */
    public record Look(int entity, byte kind, CompoundTag look) implements CustomPacketPayload {
        public static final Type<Look> TYPE = new Type<>(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                com.fimkov.witchsatelier.WitchsAtelier.MODID, "borrowshade"));
        public static final StreamCodec<ByteBuf, Look> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Look::entity, ByteBufCodecs.BYTE, Look::kind, ByteBufCodecs.COMPOUND_TAG, Look::look, Look::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Where a {@link Look} goes on a client; set by the client's setup. */
    public static Consumer<Look> clientSink = p -> {};

    public static void toClient(Look p) {
        clientSink.accept(p);
    }

    public static void register(IEventBus bus) {
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { VEILS.remove(e.getEntity().getUUID()); STILLS.remove(e.getEntity().getUUID()); });
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) drop(p, 0); });
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) drop(p, 0); });
        bus.addListener((LivingDeathEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) drop(p, 0); });
        bus.addListener((LivingDamageEvent.Post e) -> { if (e.getEntity() instanceof ServerPlayer p) disturb(p); });
        bus.addListener((AttackEntityEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) disturb(p); });
        bus.addListener((PlayerInteractEvent.RightClickItem e) -> { if (e.getEntity() instanceof ServerPlayer p) disturb(p); });
        bus.addListener((PlayerInteractEvent.RightClickBlock e) -> { if (e.getEntity() instanceof ServerPlayer p) disturb(p); });
        bus.addListener((PlayerInteractEvent.EntityInteract e) -> { if (e.getEntity() instanceof ServerPlayer p) disturb(p); });
        bus.addListener((PlayerEvent.StartTracking e) -> {
            if (!(e.getTarget() instanceof ServerPlayer worn) || !(e.getEntity() instanceof ServerPlayer watcher)) return;
            Veil v = VEILS.get(worn.getUUID());
            if (v != null) Net.toPlayer(watcher, new Look(worn.getId(), v.kind(), v.look()));
        });
        bus.addListener((PlayerTickEvent.Post e) -> {
            if (!VEILS.isEmpty() && e.getEntity() instanceof ServerPlayer p && VEILS.containsKey(p.getUUID()) && cloak(p) == null) drop(p, 0);
        });
    }

    /** Whether this mantle's Mirror sign was rubbed out. */
    public static boolean struck(ItemStack stack) {
        return Boolean.TRUE.equals(stack.get(ModComponents.MIRROR_STRUCK.get()));
    }

    /** The awake Mirror Mantle she wears, or null. */
    static ItemStack cloak(LivingEntity le) {
        ItemStack s = le.getItemBySlot(EquipmentSlot.CHEST);
        return s.is(ModItems.MIRROR_MANTLE.get()) && !Awakening.dormant(s) ? s : null;
    }

    /** Whether she is veiled now, as an animal or in shade. */
    public static boolean veiled(LivingEntity le) {
        return VEILS.containsKey(le.getUUID());
    }

    /** What she is veiled as: {@link #NONE}, {@link #MIMIC} or {@link #SHADE}. */
    public static byte kind(LivingEntity le) {
        Veil v = VEILS.get(le.getUUID());
        return v == null ? NONE : v.kind();
    }

    /** The mirrored animal's type, or null; for tests. */
    public static EntityType<?> mirrored(LivingEntity le) {
        Veil v = VEILS.get(le.getUUID());
        return v == null || v.kind() != MIMIC ? null : EntityType.byString(v.look().getString("id")).orElse(null);
    }

    private static boolean crouching(Player p) {
        return p.isCrouching() || p.isShiftKeyDown();
    }

    /** Each tick of a worn, awake mantle on the server (from the item's inventory tick). */
    public static void tick(ServerPlayer p, ItemStack worn) {
        Still s = STILLS.computeIfAbsent(p.getUUID(), u -> new Still());
        Vec3 at = p.position();
        boolean drifted = s.last != null && s.last.distanceToSqr(at) > STILL * STILL;
        s.last = at;
        boolean calm = crouching(p) && !drifted && !p.isUsingItem() && !p.swinging && !p.isSpectator() && p.getVehicle() == null;
        Veil v = VEILS.get(p.getUUID());
        if (!calm) {
            s.ticks = Math.min(s.ticks, 0);
            if (v != null) drop(p, 0);
            return;
        }
        s.ticks++;
        boolean shade = struck(worn);
        if (v != null) {
            if ((v.kind() == SHADE) != shade) {
                drop(p, 0);
                return;
            }
            if (v.kind() == SHADE && s.ticks - v.since() >= FADE)
                p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, true, false, false));
            return;
        }
        // keeping still with no animal near, the mantle looks again now and then, should one wander up
        if (s.ticks < SETTLE || (s.ticks - SETTLE) % 10 != 0) return;
        if (shade) start(p, SHADE, new CompoundTag(), s.ticks);
        else {
            Animal near = nearestAnimal(p);
            if (near != null) start(p, MIMIC, lookOf(near), s.ticks);
        }
    }

    /** The nearest grown animal within {@link #REACH} of her, or null. */
    public static Animal nearestAnimal(LivingEntity le) {
        Animal best = null;
        double bd = REACH * REACH;
        for (Animal a : le.level().getEntitiesOfClass(Animal.class, le.getBoundingBox().inflate(REACH), a -> a.isAlive() && !a.isBaby())) {
            double d = a.distanceToSqr(le);
            if (d <= bd) {
                bd = d;
                best = a;
            }
        }
        return best;
    }

    /** What a client needs to draw a copy of this animal: its saved data without its place, brain and riders. */
    static CompoundTag lookOf(Animal a) {
        CompoundTag t = new CompoundTag();
        a.saveWithoutId(t);
        for (String k : new String[]{"Brain", "Attributes", "Passengers", "leash", "UUID", "CustomName", "Motion", "Pos", "Fire", "Air"}) t.remove(k);
        t.putString("id", EntityType.getKey(a.getType()).toString());
        return t;
    }

    private static void start(ServerPlayer p, byte kind, CompoundTag look, int since) {
        ServerLevel level = p.serverLevel();
        VEILS.put(p.getUUID(), new Veil(kind, look, since));
        Net.toNear(level, p.position(), RANGE, new Look(p.getId(), kind, look));
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.25f, kind == SHADE ? 0.7f : 1.5f);
        // those that were after her lose her
        for (Mob m : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(32), m -> m.getTarget() == p)) m.setTarget(null);
    }

    /** Breaks the veil, and makes her keep still a while before it settles again. */
    public static void disturb(ServerPlayer p) {
        drop(p, -30);
    }

    private static void drop(ServerPlayer p, int settle) {
        Still s = STILLS.get(p.getUUID());
        if (s != null) s.ticks = Math.min(s.ticks, settle);
        Veil v = VEILS.remove(p.getUUID());
        if (v == null) return;
        if (v.kind() == SHADE) {
            MobEffectInstance e = p.getEffect(MobEffects.INVISIBILITY);
            if (e != null && e.isAmbient() && e.getDuration() <= 30) p.removeEffect(MobEffects.INVISIBILITY);
        }
        Net.toNear(p.serverLevel(), p.position(), RANGE, new Look(p.getId(), NONE, new CompoundTag()));
    }

    /**
     * One tick of rubbing with a rag held in {@code hand}: a woken Mirror Mantle in the other hand, its Mirror sign
     * not yet gone, loses it after {@link #RUB_TICKS} ticks. Whether there is such a mantle to rub.
     */
    public static boolean rub(Player p, InteractionHand hand, int ticks) {
        InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack m = p.getItemInHand(other);
        if (!m.is(ModItems.MIRROR_MANTLE.get()) || Awakening.dormant(m) || struck(m)) return false;
        if (!(p.level() instanceof ServerLevel level)) return true;
        Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(0.6)).subtract(0, 0.35, 0);
        if (ticks % 5 == 0) {
            level.sendParticles(ParticleTypes.WHITE_ASH, at.x, at.y, at.z, 3, 0.12, 0.08, 0.12, 0.0);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BRUSH_GENERIC, SoundSource.PLAYERS, 0.5f, 1.2f);
        }
        if (ticks >= RUB_TICKS) {
            strike(m);
            level.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 8, 0.12, 0.1, 0.12, 0.01);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.6f, 0.8f);
            p.stopUsingItem();
        }
        return true;
    }

    /** Rubs out a mantle's Mirror sign. */
    public static void strike(ItemStack mantle) {
        mantle.set(ModComponents.MIRROR_STRUCK.get(), true);
    }

    /** Forgets everyone; for tests. */
    public static void clear(ServerPlayer p) {
        VEILS.remove(p.getUUID());
        STILLS.remove(p.getUUID());
    }
}
