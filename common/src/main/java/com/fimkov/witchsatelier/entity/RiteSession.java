package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.Payloads;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The rite of forgetting as a scene. The knights take the bound witch up into the air with them; the knight of the
 * rite holds the seal of memory erasure before her face, its eye draws out and threads of light run from it into her
 * eye; then her sight goes out like an old television's, and when it comes back the knights are gone.
 * <p>
 * On the server the scene is a pause: she and the knights in it are held where they are and nothing harms them, and at
 * {@link #ERASE_TICKS} the rite itself ({@link Forgetting#rite}) runs, as the picture goes out. Each client nearby plays
 * the scene from {@link Payloads.RiteScene}; she sees it as a cutscene, the others from where they stand. A witch who
 * leaves the game during it is put through the rite at once.
 */
public final class RiteSession {
    private RiteSession() {}

    /** The rite runs, and her picture goes out, this far into the scene (as the client's scene times it). */
    public static final int ERASE_TICKS = 472;
    /** She is let go once she is down again (and her screen dark). */
    public static final int FREE_TICKS = 530;
    /** For the film harness: the scene's age in ticks by the film's clock, instead of counting server ticks. */
    public static java.util.function.IntSupplier filmTicks;
    /** The most the knights rise with her, and the room they keep under a ceiling. */
    public static final int RISE = 12, HEADROOM = 4;
    /** How far the pennant knights may be to take part. */
    static final double PENNANT_REACH = 24;

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private static final class Session {
        final ServerPlayer victim;
        final KnightMoralisEntity knight;
        final List<KnightMoralisEntity> held = new ArrayList<>();
        final List<Boolean> hadNoAi = new ArrayList<>();
        final List<Vec3> anchors = new ArrayList<>();
        final Vec3 anchor;
        int age;
        boolean erased;

        Session(ServerPlayer victim, KnightMoralisEntity knight) {
            this.victim = victim;
            this.knight = knight;
            this.anchor = victim.position();
        }
    }

    /** Whether this player or knight is held in a rite scene now. */
    public static boolean inRite(LivingEntity e) {
        for (Session s : SESSIONS.values()) {
            if (s.victim == e) return true;
            if (e instanceof KnightMoralisEntity k && s.held.contains(k)) return true;
        }
        return false;
    }

    /**
     * Takes a bound witch into the rite: as a scene with {@code by} (or the nearest knight hunting her), or at once when
     * no knight is to hand. Does nothing if she is in a rite already.
     */
    public static void begin(ServerPlayer p, @Nullable KnightMoralisEntity by) {
        if (SESSIONS.containsKey(p.getUUID())) return;
        ServerLevel sl = p.serverLevel();
        KnightMoralisEntity knight = by;
        if (knight == null || !knight.isAlive()) {
            knight = null;
            double best = Double.MAX_VALUE;
            for (KnightMoralisEntity k : sl.getEntitiesOfClass(KnightMoralisEntity.class, p.getBoundingBox().inflate(32))) {
                if (!k.isAlive() || !(k.isHunting(p) || k.getTarget() == p)) continue;
                double d = k.distanceToSqr(p);
                if (d < best) { best = d; knight = k; }
            }
        }
        if (knight == null) {
            Forgetting.rite(p, null);
            return;
        }
        Session s = new Session(p, knight);
        hold(s, knight);
        // the pennant knights: the two nearest others of hers that carry a pennant
        List<KnightMoralisEntity> others = new ArrayList<>();
        for (KnightMoralisEntity k : sl.getEntitiesOfClass(KnightMoralisEntity.class, p.getBoundingBox().inflate(PENNANT_REACH))) {
            if (k == knight || !k.isAlive() || inRite(k)) continue;
            if (!(k.isHunting(p) || k.getTarget() == p)) continue;
            others.add(k);
        }
        others.sort((a, b) -> Double.compare(a.distanceToSqr(p), b.distanceToSqr(p)));
        int l = 0, r = 0;
        if (others.size() > 0) { hold(s, others.get(0)); l = others.get(0).getId(); }
        if (others.size() > 1) { hold(s, others.get(1)); r = others.get(1).getId(); }

        // the knight stands on its own side of her; the scene is turned to face it
        Vec3 d = knight.position().subtract(p.position());
        float yaw = d.horizontalDistanceSqr() < 1e-4 ? p.getYRot() : (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        // from the block her feet are in (a hair over the floor, so a floor block's top is not it)
        float rise = headroom(sl, BlockPos.containing(p.getX(), p.getY() + 0.2, p.getZ()));
        com.fimkov.witchsatelier.WitchsAtelier.LOGGER.debug("[rite] {} taken by knight {} with {} pennant knights, rising {}", p.getName().getString(), knight.getId(), s.held.size() - 1, rise);
        SESSIONS.put(p.getUUID(), s);
        p.stopUsingItem();
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
        Net.toNear(sl, p.position(), 96, new Payloads.RiteScene(p.getId(), knight.getId(), l, r,
                (float) p.getX(), (float) p.getY(), (float) p.getZ(), yaw, rise));
    }

    private static void hold(Session s, KnightMoralisEntity k) {
        s.held.add(k);
        s.hadNoAi.add(k.isNoAi());
        s.anchors.add(k.position());
        k.setNoAi(true);
        k.getNavigation().stop();
        k.setDeltaMovement(Vec3.ZERO);
    }

    /** How high the scene may rise over this spot: up to {@link #RISE}, keeping {@link #HEADROOM} under any ceiling. */
    static float headroom(ServerLevel sl, BlockPos at) {
        int free = 0;
        for (int dy = 0; dy < RISE + HEADROOM; dy++) {
            boolean clear = true;
            for (int dx = -1; dx <= 1 && clear; dx++)
                for (int dz = -1; dz <= 1 && clear; dz++)
                    if (!sl.getBlockState(at.offset(dx, dy, dz)).getCollisionShape(sl, at.offset(dx, dy, dz)).isEmpty()) clear = false;
            if (!clear) break;
            free = dy + 1;
        }
        return Mth.clamp(free - HEADROOM, 0, RISE);
    }

    public static void onTick(ServerTickEvent.Post e) {
        for (Iterator<Session> it = SESSIONS.values().iterator(); it.hasNext(); ) {
            Session s = it.next();
            s.age = filmTicks != null ? filmTicks.getAsInt() : s.age + 1;
            if (s.victim.isRemoved()) {
                release(s);
                it.remove();
                continue;
            }
            if (s.age < FREE_TICKS) {
                pin(s.victim, s.anchor);
                if (!s.erased) for (int i = 0; i < s.held.size(); i++) pin(s.held.get(i), s.anchors.get(i));
            }
            if (!s.erased && s.age >= ERASE_TICKS) {
                s.erased = true;
                // the knights are let go to leave while her sight is out; she is held until she is down again
                release(s);
                s.held.clear();
                Forgetting.rite(s.victim, s.knight.isAlive() ? s.knight : null, true);
            }
            if (s.age >= FREE_TICKS) {
                release(s);
                it.remove();
            }
        }
    }

    private static void pin(LivingEntity e, Vec3 at) {
        if (e.isRemoved()) return;
        if (e.position().distanceToSqr(at) > 1e-4) e.teleportTo(at.x, at.y, at.z);
        e.setDeltaMovement(Vec3.ZERO);
        e.fallDistance = 0;
        if (e instanceof ServerPlayer p) p.hurtMarked = true;
    }

    private static void release(Session s) {
        for (int i = 0; i < s.held.size(); i++) {
            KnightMoralisEntity k = s.held.get(i);
            if (!k.isRemoved()) k.setNoAi(s.hadNoAi.get(i));
        }
    }

    /** Nothing harms the witch or the knights while the scene plays. */
    public static void onIncomingDamage(LivingIncomingDamageEvent e) {
        if (!SESSIONS.isEmpty() && inRite(e.getEntity())) e.setCanceled(true);
    }

    /** A witch who leaves during the scene goes through the rite at once. */
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        Session s = SESSIONS.remove(e.getEntity().getUUID());
        if (s == null) return;
        if (!s.erased) Forgetting.rite(s.victim, s.knight.isAlive() ? s.knight : null, false);
        release(s);
    }

    /** Ends every scene at once (the server stopping). */
    public static void clear() {
        for (Session s : SESSIONS.values()) release(s);
        SESSIONS.clear();
    }

    /** How many rite scenes are playing (for the gametests). */
    public static int active() {
        return SESSIONS.size();
    }

}
