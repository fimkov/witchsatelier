package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.Payloads;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Who is drawing on a page held in a hand right now, with a pen that may only be carried, so the players
 * nearby see it: the pen in the drawing hand and a writing arm. The client says when its page screen opens,
 * when a stroke starts and ends, and when the screen closes; the state is dropped on death, logout and
 * changing dimension, and whenever the page leaves the hand or the pen the inventory.
 */
public final class DrawingPoses {
    public static final byte NONE = 0, OPEN = 1, STROKING = 2;

    /** How far off players are told. */
    static final double RANGE = 96;
    /** Ticks between checks that the page is still held and the pen still carried. */
    private static final int CHECK_EVERY = 10;

    record Pose(InteractionHand pageHand, byte state, ItemStack pen) {}

    private static final Map<UUID, Pose> POSES = new HashMap<>();

    private DrawingPoses() {}

    public static void register(IEventBus bus) {
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> POSES.remove(e.getEntity().getUUID()));
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) clear(p); });
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) clear(p); });
        bus.addListener((LivingDeathEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) clear(p); });
        bus.addListener((PlayerEvent.StartTracking e) -> {
            if (!(e.getTarget() instanceof ServerPlayer drawer) || !(e.getEntity() instanceof ServerPlayer watcher)) return;
            Pose pose = POSES.get(drawer.getUUID());
            if (pose != null) Net.toPlayer(watcher, payload(drawer, pose));
        });
        bus.addListener(DrawingPoses::tick);
    }

    public static void handle(ServerPlayer player, InteractionHand hand, byte state) {
        if (state != OPEN && state != STROKING) {
            clear(player);
            return;
        }
        ItemStack pen = InkPenItem.pagePen(player);
        if (!drawable(player, hand) || pen.isEmpty()) {
            clear(player);
            return;
        }
        Pose old = POSES.get(player.getUUID());
        if (old != null && old.pageHand() == hand && old.state() == state && ItemStack.isSameItem(old.pen(), pen)) return;
        Pose pose = new Pose(hand, state, pen.copyWithCount(1));
        POSES.put(player.getUUID(), pose);
        Net.toNear(player.serverLevel(), player.position(), RANGE, player, payload(player, pose));
    }

    /** The player's drawing pose, or null; for tests. */
    public static Byte state(ServerPlayer player) {
        Pose p = POSES.get(player.getUUID());
        return p == null ? null : p.state();
    }

    public static void clear(ServerPlayer player) {
        if (POSES.remove(player.getUUID()) == null) return;
        Net.toNear(player.serverLevel(), player.position(), RANGE, player,
                new Payloads.DrawingPose(player.getId(), NONE, InteractionHand.MAIN_HAND, ItemStack.EMPTY));
    }

    private static void tick(PlayerTickEvent.Post e) {
        if (POSES.isEmpty() || !(e.getEntity() instanceof ServerPlayer p) || p.tickCount % CHECK_EVERY != 0) return;
        check(p);
    }

    /** Ends the pose when the page left the hand or the pen the inventory; follows a different pen. */
    public static void check(ServerPlayer p) {
        Pose pose = POSES.get(p.getUUID());
        if (pose == null) return;
        ItemStack pen = InkPenItem.pagePen(p);
        if (!p.isAlive() || !drawable(p, pose.pageHand()) || pen.isEmpty()) {
            clear(p);
            return;
        }
        if (!ItemStack.isSameItem(pose.pen(), pen)) handle(p, pose.pageHand(), pose.state());
    }

    private static boolean drawable(ServerPlayer player, InteractionHand hand) {
        PageKind kind = PageKind.of(player.getItemInHand(hand));
        return kind != null && !kind.readOnly() && player.isAlive() && !player.isSpectator();
    }

    private static Payloads.DrawingPose payload(ServerPlayer player, Pose pose) {
        return new Payloads.DrawingPose(player.getId(), pose.state(), pose.pageHand(), pose.pen());
    }
}
