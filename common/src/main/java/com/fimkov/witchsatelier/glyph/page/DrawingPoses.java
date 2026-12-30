package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.LivingDeathEvent;
import com.fimkov.witchsatelier.platform.event.PlayerEvent;
import com.fimkov.witchsatelier.platform.event.PlayerTickEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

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
    /** A book held open and read (or drawn in without the pen pose); and a leaf of it turned on or back, told on, not kept. */
    public static final byte READING = 3, TURN_ON = 4, TURN_BACK = 5;

    /** How far off players are told. */
    static final double RANGE = 96;
    /** Ticks between checks that the page is still held and the pen still carried. */
    private static final int CHECK_EVERY = 10;

    record Pose(InteractionHand pageHand, byte state, ItemStack pen) {}

    private static final Map<UUID, Pose> POSES = new HashMap<>();

    private DrawingPoses() {}

    public static void register() {
        Events.on(PlayerEvent.PlayerLoggedOutEvent.class, e -> POSES.remove(e.getEntity().getUUID()));
        Events.on(PlayerEvent.PlayerChangedDimensionEvent.class, e -> { if (e.getEntity() instanceof ServerPlayer p) clear(p); });
        Events.on(PlayerEvent.PlayerRespawnEvent.class, e -> { if (e.getEntity() instanceof ServerPlayer p) clear(p); });
        Events.on(LivingDeathEvent.class, e -> { if (e.getEntity() instanceof ServerPlayer p) clear(p); });
        Events.on(PlayerEvent.StartTracking.class, e -> {
            if (!(e.getTarget() instanceof ServerPlayer drawer) || !(e.getEntity() instanceof ServerPlayer watcher)) return;
            Pose pose = POSES.get(drawer.getUUID());
            if (pose != null) Net.toPlayer(watcher, payload(drawer, pose));
        });
        Events.on(PlayerTickEvent.Post.class, DrawingPoses::tick);
    }

    public static void handle(ServerPlayer player, InteractionHand hand, byte state) {
        if (state == TURN_ON || state == TURN_BACK) {
            Pose now = POSES.get(player.getUUID());
            if (now != null) Net.toNear(player.serverLevel(), player.position(), RANGE, player, payload(player, new Pose(now.pageHand(), state, now.pen())));
            return;
        }
        if (state == READING) {
            if (!readable(player.getItemInHand(hand)) || !player.isAlive() || player.isSpectator()) {
                clear(player);
                return;
            }
            Pose old = POSES.get(player.getUUID());
            if (old != null && old.pageHand() == hand && old.state() == READING) return;
            Pose pose = new Pose(hand, READING, ItemStack.EMPTY);
            POSES.put(player.getUUID(), pose);
            Net.toNear(player.serverLevel(), player.position(), RANGE, player, payload(player, pose));
            return;
        }
        if (state != OPEN && state != STROKING) {
            clear(player);
            return;
        }
        ItemStack pen = InkPenItem.pagePen(player);
        if (!drawable(player, hand) || pen.isEmpty()) {
            clear(player);
            return;
        }
        // a page in the hand: the Brushbuddies come and sit at her feet
        if (state == STROKING) com.fimkov.witchsatelier.entity.InkScent.drawn(player, player.position().add(player.getLookAngle().multiply(0.6, 0, 0.6)),
                com.fimkov.witchsatelier.entity.BrushbuddyEntity.tailColor(com.fimkov.witchsatelier.glyph.ink.InkType.CONJURING));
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
        if (pose.state() == READING) {
            if (!p.isAlive() || !readable(p.getItemInHand(pose.pageHand()))) clear(p);
            return;
        }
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

    /**
     * A book one holds open to read: the quire and the grimoires, a written book or book and quill, or another mod's item
     * named as a book (a guide, a journal); not paper, plates or boots.
     */
    public static boolean readable(ItemStack st) {
        PageKind k = PageKind.of(st);
        if (k == PageKind.PALM_QUIRE || k == PageKind.GRIMOIRE || k == PageKind.WITCH_GRIMOIRE) return true;
        if (k != null || st.isEmpty()) return false;
        if (st.getItem() instanceof net.minecraft.world.item.WrittenBookItem || st.getItem() instanceof net.minecraft.world.item.WritableBookItem) return true;
        String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
        if (path.contains("shelf") || path.contains("lectern") || path.equals("book") || path.contains("enchanted_book")) return false;
        for (String w : new String[]{"book", "guide", "journal", "manual", "codex", "tome", "grimoire", "lexicon", "notebook", "almanac", "diary", "quire"})
            if (path.contains(w)) return true;
        return false;
    }

    private static Payloads.DrawingPose payload(ServerPlayer player, Pose pose) {
        return new Payloads.DrawingPose(player.getId(), pose.state(), pose.pageHand(), pose.pen());
    }
}
