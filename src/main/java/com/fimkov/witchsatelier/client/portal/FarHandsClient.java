package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.mixin.client.MultiPlayerGameModeAccess;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.windowway.FarHands;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Her hands on a far side this client has only as a snapshot (another dimension, or a place it is not sent): the block
 * the crosshair finds there ({@link FarPick#pickSnapshot}) is no block of this client's level, so the game's own
 * breaking and using cannot reach it. Here they are done as the game does them, by the snapshot's blocks, and asked of
 * the server with payloads of our own ({@link FarHands}): a block takes as long to break as it would at her feet, with
 * her tool, the cracks and outline showing behind the disc; a click with the use key uses what she holds on it. Nothing
 * is set or taken away here ahead of the server: the snapshot is sent again once the place has changed.
 */
public final class FarHandsClient {
    private FarHandsClient() {}

    /** A block picked among a snapshot's, through the pair {@code near} to {@code far}. */
    record Target(PortalFrame near, PortalFrame far, SnapshotLevel snap, BlockHitResult hit) {
        boolean same(PortalFrame n, PortalFrame f, BlockPos pos) {
            return near.id() == n.id() && far.id() == f.id() && hit.getBlockPos().equals(pos);
        }
    }

    /** The crosshair's target this frame among a snapshot's blocks; null when it has none. */
    static Target target;

    /** How long a far block just broken is let be while the snapshot still shows it, in ticks. */
    private static final int GONE_TICKS = 20;

    /** The far block being broken, while it is; null otherwise. */
    private static Target breaking;
    private static float progress, ticks;
    private static int delay;
    /**
     * The far block last broken, and when: the snapshot still shows it until the server sends the place again, and it
     * is not struck again meanwhile.
     */
    private static BlockPos brokenPos;
    private static long brokenAt;

    /** For the visual check: the far block the crosshair is on among a snapshot's, or "none". */
    public static String debugTarget() {
        Target t = target;
        return t == null ? "none" : t.snap().getBlockState(t.hit().getBlockPos()) + " at " + t.hit().getBlockPos().toShortString()
                + " face " + t.hit().getDirection() + " through " + t.near().id() + " to " + t.far().id();
    }

    /** Whether the crosshair is on a far block of a snapshot. */
    public static boolean aiming() {
        return target != null;
    }

    /** Whether a far block of a snapshot is being broken. */
    public static boolean breaking() {
        return breaking != null;
    }

    /** The crack stage of the far block {@code t}, or -1 while it is not being broken. */
    static int stage(Target t) {
        if (breaking == null || !breaking.same(t.near(), t.far(), t.hit().getBlockPos())) return -1;
        return progress > 0 ? (int) (progress * 10.0F) : -1;
    }

    /** The first blow of the attack key at a far block of a snapshot, in place of the game's; false when there is none. */
    public static boolean attack(Minecraft mc) {
        Target t = target;
        LocalPlayer p = mc.player;
        if (t == null || p == null || mc.level == null) return false;
        if (p.isHandsBusy() || !p.getMainHandItem().isItemEnabled(mc.level.enabledFeatures())) return true;
        var input = ClientHooks.onClickInput(0, mc.options.keyAttack, InteractionHand.MAIN_HAND);
        if (!input.isCanceled()) start(mc, t);
        if (input.shouldSwingHand()) p.swing(InteractionHand.MAIN_HAND);
        return true;
    }

    /**
     * The attack key held, each tick, in place of the game's: breaking goes on while the crosshair stays on the same
     * far block; false when there is nothing of ours to do and the game goes on with its own.
     */
    public static boolean keepAttacking(Minecraft mc, boolean held) {
        Target t = target;
        LocalPlayer p = mc.player;
        if (!held || t == null || p == null || mc.gameMode == null) {
            abort();
            return false;
        }
        if (p.isUsingItem()) return true;
        var input = ClientHooks.onClickInput(0, mc.options.keyAttack, InteractionHand.MAIN_HAND);
        if (input.isCanceled()) {
            if (input.shouldSwingHand()) p.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        carried(mc);
        if (delay > 0) {
            delay--;
        } else if (mc.gameMode.getPlayerMode().isCreative()) {
            delay = 5;
            start(mc, t);
        } else if (breaking != null && breaking.same(t.near(), t.far(), t.hit().getBlockPos())) {
            BlockPos pos = t.hit().getBlockPos();
            BlockState state = t.snap().getBlockState(pos);
            if (state.isAir()) {
                breaking = null;
                return true;
            }
            progress += state.getDestroyProgress(p, t.snap(), pos);
            if (ticks % 4.0F == 0.0F) {
                SoundType sound = state.getSoundType();
                play(mc, t, sound.getHitSound(), (sound.getVolume() + 1.0F) / 8.0F, sound.getPitch() * 0.5F);
            }
            ticks++;
            if (progress >= 1.0F) {
                send(t, FarHands.Action.FINISH);
                broke(mc, t, state);
                breaking = null;
                progress = ticks = 0;
                delay = 5;
            }
        } else {
            start(mc, t);
        }
        if (input.shouldSwingHand()) p.swing(InteractionHand.MAIN_HAND);
        return true;
    }

    /** A click of the use key at a far block of a snapshot, in place of the game's; false when there is none. */
    public static boolean use(Minecraft mc) {
        Target t = target;
        LocalPlayer p = mc.player;
        if (t == null || p == null || mc.level == null || mc.gameMode == null) return false;
        if (breaking != null || mc.gameMode.isDestroying() || p.isHandsBusy()) return true;
        var input = ClientHooks.onClickInput(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
        if (input.isCanceled()) {
            if (input.shouldSwingHand()) p.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        carried(mc);
        // the server tries her main hand, then the other, as the game does, and swings the one that did something
        PacketDistributor.sendToServer(new Payloads.FarUse(t.near().id(), t.far().id(), t.hit()));
        return true;
    }

    private static void start(Minecraft mc, Target t) {
        LocalPlayer p = mc.player;
        BlockPos pos = t.hit().getBlockPos();
        BlockState state = t.snap().getBlockState(pos);
        if (state.isAir() || mc.gameMode == null || mc.level == null) return;
        if (pos.equals(brokenPos) && mc.level.getGameTime() - brokenAt < GONE_TICKS) return;
        carried(mc);
        abort();
        send(t, FarHands.Action.START);
        if (mc.gameMode.getPlayerMode().isCreative()) {
            broke(mc, t, state);
            delay = 5;
            return;
        }
        if (state.getDestroyProgress(p, t.snap(), pos) >= 1.0F) {
            broke(mc, t, state);
            return;
        }
        breaking = t;
        progress = ticks = 0;
    }

    /** Lets go of the far block being broken, if any. */
    static void abort() {
        Target b = breaking;
        if (b == null) return;
        breaking = null;
        progress = ticks = 0;
        send(b, FarHands.Action.ABORT);
    }

    private static void send(Target t, FarHands.Action a) {
        BlockHitResult hit = t.hit();
        Direction face = hit.getDirection();
        PacketDistributor.sendToServer(new Payloads.FarBreak(t.near().id(), t.far().id(), (byte) a.ordinal(), hit.getBlockPos(), face));
    }

    /** The server must know what she holds before it is asked to break or use with it. */
    private static void carried(Minecraft mc) {
        if (mc.gameMode != null) ((MultiPlayerGameModeAccess) mc.gameMode).witchsatelier$ensureHasSentCarriedItem();
    }

    /**
     * The sound of a far block breaking, from where it shows behind the disc: the server breaks it in a level she is not
     * in, and its own sound is heard there only.
     */
    private static void broke(Minecraft mc, Target t, BlockState state) {
        if (state.isAir()) return;
        brokenPos = t.hit().getBlockPos();
        brokenAt = mc.level == null ? 0 : mc.level.getGameTime();
        SoundType sound = state.getSoundType();
        play(mc, t, sound.getBreakSound(), (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
    }

    private static void play(Minecraft mc, Target t, SoundEvent sound, float volume, float pitch) {
        Vec3 at = PortalFrame.mapPoint(t.far(), t.near(), t.hit().getBlockPos().getCenter());
        mc.getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.BLOCKS, volume, pitch, SoundInstance.createUnseededRandom(), at.x, at.y, at.z));
    }
}
