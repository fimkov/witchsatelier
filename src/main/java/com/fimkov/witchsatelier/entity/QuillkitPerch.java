package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.registry.ModAttachments;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModSounds;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * A Quillkit riding on its witch, on the shoulder or the brim of a wide hat. While it rides it is no entity but saved
 * with her, so it goes wherever she goes: through windows and portals, onto ships, through a relog. The clients near her
 * are told its looks and draw it, alive, on her.
 */
public final class QuillkitPerch {
    /** What clients draw on a player: the coat (-1 for nobody there) and the ink on the tail. */
    public record Look(int player, byte coat, int ink) implements CustomPacketPayload {
        public static final Type<Look> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "quillkit_perch"));
        public static final StreamCodec<ByteBuf, Look> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Look::player,
                ByteBufCodecs.BYTE, Look::coat, ByteBufCodecs.INT, Look::ink, Look::new);

        @Override
        public Type<Look> type() {
            return TYPE;
        }
    }

    /** Set by the client. */
    public static java.util.function.Consumer<Look> client = l -> {};

    private QuillkitPerch() {}

    public static void register(IEventBus bus) {
        bus.addListener((PlayerEvent.StartTracking e) -> {
            if (e.getTarget() instanceof ServerPlayer on && e.getEntity() instanceof ServerPlayer to && rides(on)) Net.toPlayer(to, look(on));
        });
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> own(e.getEntity()));
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> own(e.getEntity()));
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> own(e.getEntity()));
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> InkScent.forget(e.getEntity().getUUID()));
        bus.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> InkScent.clear());
        // before she is gone it is back on its own feet
        bus.addListener(EventPriority.LOWEST, (LivingDeathEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) hopDown(p, p.position()); });
        bus.addListener(QuillkitPerch::tick);
        bus.addListener(QuillkitPerch::onUseBlock);
    }

    private static void own(Entity e) {
        if (e instanceof ServerPlayer p && rides(p)) Net.toPlayer(p, look(p));
    }

    public static boolean rides(ServerPlayer p) {
        return p.hasData(ModAttachments.QUILLKIT.get()) && !p.getData(ModAttachments.QUILLKIT.get()).isEmpty();
    }

    private static Look look(ServerPlayer p) {
        CompoundTag t = p.getData(ModAttachments.QUILLKIT.get());
        if (t.isEmpty()) return new Look(p.getId(), (byte) -1, 0);
        byte coat = 0;
        for (QuillkitEntity.Coat c : QuillkitEntity.Coat.ALL) if (c.id.equals(t.getString("Coat"))) coat = (byte) c.ordinal();
        int left = t.getInt("InkLeft");
        return new Look(p.getId(), coat, left <= 0 ? 0 : Math.max(20, left * 255 / QuillkitEntity.INK_TICKS) << 24 | t.getInt("InkColor") & 0xFFFFFF);
    }

    private static void tell(ServerPlayer p) {
        Look l = look(p);
        for (ServerPlayer to : p.serverLevel().players()) if (to == p || to.distanceToSqr(p) < 128 * 128) Net.toPlayer(to, l);
    }

    /** It climbs up; false when someone rides there already. */
    public static boolean climb(ServerPlayer p, QuillkitEntity q) {
        if (rides(p) || !q.isAlive() || p.isSpectator() || q.isPassenger() || q.isLeashed()) return false;
        q.act(QuillkitEntity.Act.NONE);
        q.setOrderedToSit(false);
        CompoundTag t = new CompoundTag();
        if (!q.saveAsPassenger(t)) return false;
        p.setData(ModAttachments.QUILLKIT.get(), t);
        q.discard();
        p.serverLevel().playSound(null, p.getX(), p.getEyeY(), p.getZ(), ModSounds.QUILLKIT_PERCH.get(), SoundSource.NEUTRAL, 0.5f, 1.2f);
        tell(p);
        return true;
    }

    /** It hops down to {@code at}; null when nobody rides there or the world will not have it now (it then stays up). */
    public static QuillkitEntity hopDown(ServerPlayer p, Vec3 at) {
        if (!rides(p)) return null;
        ServerLevel level = p.serverLevel();
        Entity e = EntityType.create(p.getData(ModAttachments.QUILLKIT.get()), level).orElse(null);
        if (!(e instanceof QuillkitEntity q)) {
            p.setData(ModAttachments.QUILLKIT.get(), new CompoundTag());
            tell(p);
            return null;
        }
        q.moveTo(at.x, at.y, at.z, p.getYRot(), 0);
        q.setDeltaMovement(Vec3.ZERO);
        q.fallDistance = 0;
        if (!level.addWithUUID(q)) return null;
        p.setData(ModAttachments.QUILLKIT.get(), new CompoundTag());
        q.act(QuillkitEntity.Act.HOP);
        level.playSound(null, at.x, at.y, at.z, ModSounds.QUILLKIT_PERCH.get(), SoundSource.NEUTRAL, 0.5f, 1.4f);
        tell(p);
        return q;
    }

    /** Sneaking, an empty hand on the ground sets it down there. */
    private static void onUseBlock(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getHand() != InteractionHand.MAIN_HAND || !p.isShiftKeyDown()
                || !p.getMainHandItem().isEmpty() || !rides(p)) return;
        BlockPos at = e.getPos().relative(e.getFace() == null ? net.minecraft.core.Direction.UP : e.getFace());
        if (!p.serverLevel().getBlockState(at).getCollisionShape(p.serverLevel(), at).isEmpty()) return;
        Vec3 spot = e.getFace() == net.minecraft.core.Direction.UP ? e.getHitVec().getLocation() : Vec3.atBottomCenterOf(at);
        if (hopDown(p, spot) == null) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
    }

    /** The ink on a riding one's tail dries too; under water it lets go and swims. */
    private static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !rides(p)) return;
        if (p.isUnderWater() || p.isSpectator()) {
            hopDown(p, p.getEyePosition());
            return;
        }
        CompoundTag t = p.getData(ModAttachments.QUILLKIT.get());
        int left = t.getInt("InkLeft");
        if (left <= 0) return;
        int now = Math.max(0, left - 20);
        t.putInt("InkLeft", now);
        if (now == 0 || left / 200 != now / 200) tell(p);
    }
}
