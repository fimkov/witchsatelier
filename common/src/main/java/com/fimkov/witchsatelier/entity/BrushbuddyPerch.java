package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.registry.ModAttachments;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.platform.EventPriority;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.PlayerEvent;
import com.fimkov.witchsatelier.platform.event.PlayerInteractEvent;
import com.fimkov.witchsatelier.platform.event.PlayerTickEvent;
import com.fimkov.witchsatelier.platform.event.ServerStoppedEvent;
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

/**
 * A Brushbuddy riding on its witch, on the shoulder or the brim of a wide hat. While it rides it is no entity but saved
 * with her, so it goes wherever she goes: through windows and portals, onto ships, through a relog. The clients near her
 * are told its looks and draw it, alive, on her.
 */
public final class BrushbuddyPerch {
    /** What clients draw on a player: the coat (-1 for nobody there) and the ink on the tail. */
    public record Look(int player, byte coat, int ink) implements CustomPacketPayload {
        public static final Type<Look> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "brushbuddy_perch"));
        public static final StreamCodec<ByteBuf, Look> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Look::player,
                ByteBufCodecs.BYTE, Look::coat, ByteBufCodecs.INT, Look::ink, Look::new);

        @Override
        public Type<Look> type() {
            return TYPE;
        }
    }

    /** Set by the client. */
    public static java.util.function.Consumer<Look> client = l -> {};

    private BrushbuddyPerch() {}

    public static void register() {
        Events.on(PlayerEvent.StartTracking.class, e -> {
            if (e.getTarget() instanceof ServerPlayer on && e.getEntity() instanceof ServerPlayer to && rides(on)) Net.toPlayer(to, look(on));
        });
        Events.on(PlayerEvent.PlayerLoggedInEvent.class, e -> own(e.getEntity()));
        Events.on(PlayerEvent.PlayerRespawnEvent.class, e -> own(e.getEntity()));
        Events.on(PlayerEvent.PlayerChangedDimensionEvent.class, e -> own(e.getEntity()));
        Events.on(PlayerEvent.PlayerLoggedOutEvent.class, e -> InkScent.forget(e.getEntity().getUUID()));
        Events.on(ServerStoppedEvent.class, e -> InkScent.clear());
        Events.on(PlayerTickEvent.Post.class, BrushbuddyPerch::tick);
        Events.on(EventPriority.LOW, PlayerInteractEvent.RightClickBlock.class, BrushbuddyPerch::onUseBlock);
    }

    private static void own(Entity e) {
        if (e instanceof ServerPlayer p && rides(p)) Net.toPlayer(p, look(p));
    }

    public static boolean rides(ServerPlayer p) {
        return !ModAttachments.BRUSHBUDDY.get(p).isEmpty();
    }

    private static Look look(ServerPlayer p) {
        CompoundTag t = ModAttachments.BRUSHBUDDY.get(p);
        if (t.isEmpty()) return new Look(p.getId(), (byte) -1, 0);
        byte coat = 0;
        for (BrushbuddyEntity.Coat c : BrushbuddyEntity.Coat.ALL) if (c.id.equals(t.getString("Coat"))) coat = (byte) c.ordinal();
        int left = t.getInt("InkLeft");
        return new Look(p.getId(), coat, left <= 0 ? 0 : Math.max(20, left * 255 / BrushbuddyEntity.INK_TICKS) << 24 | t.getInt("InkColor") & 0xFFFFFF);
    }

    private static void tell(ServerPlayer p) {
        Look l = look(p);
        // to all who see her, however far that is: whoever begins to see her later is told then
        for (ServerPlayer to : p.serverLevel().players()) if (to == p || p.serverLevel().getChunkSource().chunkMap.getPlayers(p.chunkPosition(), false).contains(to)) Net.toPlayer(to, l);
    }

    /** It climbs up; false when someone rides there already. */
    public static boolean climb(ServerPlayer p, BrushbuddyEntity q) {
        if (rides(p) || !q.isAlive() || p.isSpectator() || q.isPassenger() || q.isLeashed()) return false;
        q.act(BrushbuddyEntity.Act.NONE);
        q.setOrderedToSit(false);
        CompoundTag t = new CompoundTag();
        if (!q.saveAsPassenger(t)) return false;
        ModAttachments.BRUSHBUDDY.set(p, t);
        q.discard();
        p.serverLevel().playSound(null, p.getX(), p.getEyeY(), p.getZ(), ModSounds.BRUSHBUDDY_PERCH.get(), SoundSource.NEUTRAL, 0.5f, 1.2f);
        tell(p);
        return true;
    }

    /** It hops down to {@code at}; null when nobody rides there or the world will not have it now (it then stays up). */
    public static BrushbuddyEntity hopDown(ServerPlayer p, Vec3 at) {
        if (!rides(p)) return null;
        ServerLevel level = p.serverLevel();
        Entity e = EntityType.create(ModAttachments.BRUSHBUDDY.get(p), level).orElse(null);
        if (!(e instanceof BrushbuddyEntity q)) {
            ModAttachments.BRUSHBUDDY.set(p, new CompoundTag());
            tell(p);
            return null;
        }
        q.moveTo(at.x, at.y, at.z, p.getYRot(), 0);
        q.setDeltaMovement(Vec3.ZERO);
        q.fallDistance = 0;
        if (!level.addWithUUID(q)) return null;
        ModAttachments.BRUSHBUDDY.set(p, new CompoundTag());
        q.act(BrushbuddyEntity.Act.HOP);
        level.playSound(null, at.x, at.y, at.z, ModSounds.BRUSHBUDDY_PERCH.get(), SoundSource.NEUTRAL, 0.5f, 1.4f);
        tell(p);
        return q;
    }

    /** Sneaking, an empty hand on the ground sets it down there. */
    private static void onUseBlock(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getHand() != InteractionHand.MAIN_HAND || !p.isShiftKeyDown()
                || !p.getMainHandItem().isEmpty() || !rides(p)) return;
        // only plain ground: a sneaking hand on a chest, a door or an inkwell means the block
        BlockPos on = e.getPos(), at = on.above();
        var state = p.serverLevel().getBlockState(on);
        if (e.getFace() != net.minecraft.core.Direction.UP || state.hasBlockEntity() || state.getMenuProvider(p.serverLevel(), on) != null
                || !state.isFaceSturdy(p.serverLevel(), on, net.minecraft.core.Direction.UP)
                || !p.serverLevel().getBlockState(at).getCollisionShape(p.serverLevel(), at).isEmpty()) return;
        if (hopDown(p, onTheWorld(p, e.getHitVec().getLocation())) == null) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
    }

    /** A spot on a ship as the world has it, where the creature must stand. */
    private static Vec3 onTheWorld(ServerPlayer p, Vec3 at) {
        var toWorld = com.fimkov.witchsatelier.compat.Ships.toWorld(p.serverLevel(), BlockPos.containing(at.x, at.y - 0.1, at.z), 1f);
        return toWorld == null ? at : toWorld.apply(at);
    }

    /** The ink on a riding one's tail dries too; under water it lets go and swims. */
    private static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !rides(p)) return;
        if (p.isUnderWater() || p.isSpectator()) {
            hopDown(p, p.getEyePosition());
            return;
        }
        CompoundTag t = ModAttachments.BRUSHBUDDY.get(p);
        int left = t.getInt("InkLeft");
        if (left <= 0) return;
        int now = Math.max(0, left - 20);
        t.putInt("InkLeft", now);
        if (now == 0 || left / 200 != now / 200) tell(p);
    }
}
