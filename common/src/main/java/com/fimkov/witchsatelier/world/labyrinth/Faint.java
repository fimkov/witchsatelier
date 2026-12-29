package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.AttackEntityEvent;
import com.fimkov.witchsatelier.platform.event.LivingChangeTargetEvent;
import com.fimkov.witchsatelier.platform.event.PlayerEvent;
import com.fimkov.witchsatelier.platform.event.PlayerInteractEvent;
import com.fimkov.witchsatelier.platform.event.ServerStoppedEvent;
import com.fimkov.witchsatelier.platform.event.ServerTickEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Lying senseless at home after the labyrinth, until somebody finds her: comes close or touches her, or a minute has gone by. Who
 * was alone in there, or has nobody about who could, only comes to. Nothing of it is kept: whoever leaves the game lying there is simply awake when she is back.
 */
public final class Faint {
    private Faint() {}

    /** How long she lies at the least, at the most, and with nobody to find her; how long getting up takes, and how long nothing hurts her after that. */
    public static final int LEAST = 50, MOST = 1200, ALONE = 60, RISE = 96, SAFE = 80;
    /** How near somebody has to come, and how far off they may be to count as about. */
    public static final double NEAR = 2.6, ABOUT = 64;

    private static final class Lying {
        final Vec3 at;
        final boolean several;
        int age, woke = -1;

        Lying(Vec3 at, boolean several) {
            this.at = at;
            this.several = several;
        }
    }

    private static final Map<UUID, Lying> LYING = new HashMap<>();

    public static void register() {
        Events.on(ServerTickEvent.Post.class, Faint::tick);
        Events.on(PlayerEvent.PlayerLoggedOutEvent.class, e -> LYING.remove(e.getEntity().getUUID()));
        Events.on(PlayerEvent.PlayerChangedDimensionEvent.class, e -> { if (!e.getEntity().level().isClientSide) awake(e.getEntity()); });
        Events.on(ServerStoppedEvent.class, e -> LYING.clear());
        Events.on(PlayerInteractEvent.EntityInteract.class, e -> { if (!e.getLevel().isClientSide && e.getTarget() instanceof Player p) touched(p, e.getEntity()); });
        Events.on(AttackEntityEvent.class, e -> {
            if (e.getEntity().level().isClientSide) return;
            if (held(e.getEntity())) e.setCanceled(true);
            else if (e.getTarget() instanceof Player p && held(p)) { touched(p, e.getEntity()); e.setCanceled(true); }
        });
        Events.on(PlayerInteractEvent.RightClickBlock.class, e -> { if (held(e.getEntity())) e.setCanceled(true); });
        Events.on(PlayerInteractEvent.RightClickItem.class, e -> { if (held(e.getEntity())) e.setCanceled(true); });
        Events.on(PlayerInteractEvent.LeftClickBlock.class, e -> { if (held(e.getEntity())) e.setCanceled(true); });
        Events.on(LivingChangeTargetEvent.class, e -> { if (e.getNewAboutToBeSetTarget() instanceof Player p && safe(p)) e.setCanceled(true); });
    }

    /** She lies there from now on. {@code several} when others were with her, who will come and look for her. */
    static void lie(ServerPlayer who, boolean several) {
        Lying l = new Lying(who.position(), several);
        LYING.put(who.getUUID(), l);
        who.setDeltaMovement(Vec3.ZERO);
        tell(who, l);
    }

    /** Whether she lies there, or is still getting up. */
    public static boolean held(LivingEntity who) {
        Lying l = who.level().isClientSide ? null : LYING.get(who.getUUID());
        return l != null && l.woke < RISE;
    }

    public static boolean asleep(LivingEntity who) {
        Lying l = LYING.get(who.getUUID());
        return l != null && l.woke < 0;
    }

    /** Whether nothing can hurt her: until she is on her feet, and some seconds more. */
    public static boolean safe(Player who) {
        return LYING.containsKey(who.getUUID());
    }

    private static void touched(Player who, Player by) {
        Lying l = LYING.get(who.getUUID());
        if (l != null && l.woke < 0 && l.age >= LEAST && by != who && !by.isSpectator()) wake((ServerPlayer) who, l);
    }

    private static void wake(ServerPlayer who, Lying l) {
        l.woke = 0;
        tell(who, l);
    }

    private static void awake(Player who) {
        if (LYING.remove(who.getUUID()) != null && who instanceof ServerPlayer p) Net.toNear(p.serverLevel(), p.position(), 256, new LabyrinthPayloads.Lies(p.getUUID(), -1, -1));
    }

    private static void tick(ServerTickEvent.Post e) {
        for (Iterator<Map.Entry<UUID, Lying>> it = LYING.entrySet().iterator(); it.hasNext(); ) {
            var one = it.next();
            ServerPlayer p = e.getServer().getPlayerList().getPlayer(one.getKey());
            Lying l = one.getValue();
            if (p == null || !p.isAlive() || p.position().distanceToSqr(l.at) > 64) {
                it.remove();
                if (p != null) Net.toNear(p.serverLevel(), p.position(), 256, new LabyrinthPayloads.Lies(p.getUUID(), -1, -1));
                continue;
            }
            l.age++;
            if (l.woke >= 0) l.woke++;
            if (l.woke > RISE + SAFE) {
                it.remove();
                continue;
            }
            if (l.woke < RISE && p.position().distanceToSqr(l.at) > 0.04) p.connection.teleport(l.at.x, l.at.y, l.at.z, p.getYRot(), p.getXRot());
            if (l.woke < 0 && found(p, l)) wake(p, l);
            else if (l.age % 10 == 0 && l.woke < RISE) tell(p, l);
        }
    }

    private static boolean found(ServerPlayer p, Lying l) {
        if (l.age >= MOST) return true;
        if (l.age < LEAST) return false;
        boolean about = l.several && l.age < 400;
        for (ServerPlayer o : p.serverLevel().players()) {
            if (o == p || o.isSpectator() || !o.isAlive() || held(o)) continue;
            double d = o.distanceTo(p);
            if (d <= NEAR) return true;
            about |= l.several && d < ABOUT;
        }
        // those who were with her may only come home after her, or somewhere else altogether
        return !about && l.age >= ALONE;
    }

    /** Everybody near is told again and again, so that whoever comes later sees her lie there too. */
    private static void tell(ServerPlayer p, Lying l) {
        LabyrinthPayloads.Lies news = new LabyrinthPayloads.Lies(p.getUUID(), l.age, l.woke);
        Net.toNear(p.serverLevel(), p.position(), 160, news);
    }
}
