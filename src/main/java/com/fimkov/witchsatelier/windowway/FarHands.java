package com.fimkov.witchsatelier.windowway;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.mixin.ServerGamePacketListenerAccess;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.EventHooks;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Breaking and using things on a window's far side that a witch's client does not have as blocks of its own level:
 * a far side in another dimension, or one in hers that her client is sent as a snapshot (see {@link FarView}). Her
 * client picks the far block out of the snapshot and asks for it with payloads of its own, naming the window it looked
 * through; the game's own packets could only name a block of her own level. A far side her client has as its own
 * blocks is reached with the game's packets instead ({@link ReachThrough}).
 *
 * <p>The server takes a request when she reaches the block through that very window, near side and far side together
 * ({@link ReachThrough#through}), the window would take her in, and the far side is loaded (or is loaded for a short
 * while to take it). Then it does what the game does for her own level, there: a block breaks with her tool at her
 * tool's speed, the game's own breaking time checked as the game checks it, and drops where it stood; an item is used
 * on the far block as she holds it, turned her way through the pair ({@link ReachThrough#turned}). Nothing stands in
 * for her there: the far level is handed her, as herself, wherever the game asks for a level. The changed place is
 * sent to her snapshot again at once, not after the usual wait, so the picture shows what she did.</p>
 *
 * <p>The game's click events name her own level; they are fired only for a far side in her own dimension. The
 * break and place events name the far level, and are fired always.</p>
 */
public final class FarHands {
    private FarHands() {}

    /** What her client asks of a far block. */
    public enum Action {START, FINISH, ABORT}

    /** How long a far side loaded to take a request stays loaded, in ticks. */
    static final int HOLD_TICKS = 60;
    static final TicketType<ChunkPos> TICKET = TicketType.create(WitchsAtelier.MODID + "_far_hands", Comparator.comparingLong(ChunkPos::toLong), HOLD_TICKS);

    /** The far side a request reaches: its level, and the pair of windows the look goes through. */
    public record Far(ServerLevel level, ReachThrough.Turn turn) {}

    /** A far block she is breaking: since when, how far it was told to others, and whether her client said it broke. */
    private static final class Breaking {
        final ResourceKey<Level> dim;
        final BlockPos pos;
        final long window, farFrame;
        final int started;
        int lastSent;
        boolean early;

        Breaking(ResourceKey<Level> dim, BlockPos pos, long window, long farFrame, int started, int lastSent) {
            this.dim = dim;
            this.pos = pos;
            this.window = window;
            this.farFrame = farFrame;
            this.started = started;
            this.lastSent = lastSent;
        }
    }

    /** A far block whose menu she has open: its menu stays open while she reaches it through that window. */
    private record Held(ResourceKey<Level> dim, BlockPos pos, long window, long farFrame) {}

    private static final Map<UUID, Breaking> BREAKING = new HashMap<>();
    private static final Map<UUID, Held> HELD = new HashMap<>();

    /**
     * The far side a request from {@code p} through window {@code window}, which her client saw lead to
     * {@code farFrame}, reaches, when {@code box} on it lies within {@code range} of her eye by a straight look through
     * the pair and the window would take her in; null otherwise.
     */
    public static Far reach(ServerPlayer p, long window, long farFrame, AABB box, double range) {
        if (p.isSpectator() || !p.isAlive()) return null;
        Vec3 eye = p.getEyePosition();
        for (WindowwayService.Seeing s : WindowwayService.seenBy(p, range + ReachThrough.WINDOW_SLACK)) {
            if (s.frame().id() != window || s.dest().frame().id() != farFrame) continue;
            if (!WindowwayService.valid(s.dest(), p, p.serverLevel())) return null;
            if (!ReachThrough.through(s.frame(), s.dest().frame(), eye, box, range)) return null;
            return new Far(s.dest().level(), new ReachThrough.Turn(s.frame(), s.dest().frame()));
        }
        return null;
    }

    /** Keeps the chunks round {@code pos} loaded a little while, loading them now if they are not. */
    static boolean load(ServerLevel level, BlockPos pos) {
        ChunkPos at = new ChunkPos(pos);
        level.getChunkSource().addRegionTicket(TICKET, at, 1, at);
        if (!level.isLoaded(pos)) level.getChunk(at.x, at.z);
        return level.isLoaded(pos);
    }

    /** The far side a block request reaches, loaded; null when she does not reach it or may not act there. */
    private static Far block(ServerPlayer p, long window, long farFrame, BlockPos pos) {
        if (((ServerGamePacketListenerAccess) p.connection).witchsatelier$awaitingPositionFromClient() != null) return null;
        Far far = reach(p, window, farFrame, new AABB(pos), p.blockInteractionRange() + 1.0);
        if (far == null || !load(far.level(), pos)) return null;
        return far;
    }

    /** Whether a request is about her own level, where the game's click events can name the right level. */
    private static boolean ownLevel(ServerPlayer p, Level level) {
        return level == p.level();
    }

    // ---- breaking ----

    public static void handleBreak(ServerPlayer p, long window, long farFrame, Action action, BlockPos pos, Direction face) {
        if (action == Action.ABORT) {
            abort(p, pos);
            return;
        }
        Far far = block(p, window, farFrame, pos);
        if (far == null) {
            if (action == Action.FINISH) abort(p, pos);
            return;
        }
        ServerLevel level = far.level();
        if (pos.getY() >= level.getMaxBuildHeight() || pos.getY() < level.getMinBuildHeight()) return;
        if (ownLevel(p, level) && CommonHooks.onLeftClickBlock(p, pos, face, action == Action.START
                ? ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK : ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK).isCanceled()) return;
        if (action == Action.START) start(p, level, far, window, farFrame, pos);
        else finish(p, level, pos);
    }

    private static void start(ServerPlayer p, ServerLevel level, Far far, long window, long farFrame, BlockPos pos) {
        if (!level.mayInteract(p, pos)) return;
        GameType mode = p.gameMode.getGameModeForPlayer();
        if (mode.isCreative()) {
            stopBreaking(p);
            destroy(p, level, pos);
            return;
        }
        if (p.blockActionRestricted(level, pos, mode)) return;
        BlockState state = level.getBlockState(pos);
        float f = 1.0F;
        if (!state.isAir()) {
            EnchantmentHelper.onHitBlock(level, p.getMainHandItem(), p, p, EquipmentSlot.MAINHAND, Vec3.atCenterOf(pos), state,
                    item -> p.onEquippedItemBroken(item, EquipmentSlot.MAINHAND));
            state.attack(level, pos, p);
            f = state.getDestroyProgress(p, level, pos);
        }
        stopBreaking(p);
        if (!state.isAir() && f >= 1.0F) {
            destroy(p, level, pos);
            return;
        }
        int stage = (int) (f * 10.0F);
        BREAKING.put(p.getUUID(), new Breaking(level.dimension(), pos.immutable(), window, farFrame, now(p), stage));
        level.destroyBlockProgress(p.getId(), pos, stage);
    }

    private static void finish(ServerPlayer p, ServerLevel level, BlockPos pos) {
        Breaking b = BREAKING.get(p.getUUID());
        if (b == null || !b.pos.equals(pos) || b.dim != level.dimension()) return;
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            stopBreaking(p);
            return;
        }
        // as the game does: her client may be a little ahead of the server's count
        if (progress(p, level, b, state) >= 0.7F) {
            stopBreaking(p);
            destroy(p, level, pos);
        } else {
            b.early = true;
        }
    }

    private static void abort(ServerPlayer p, BlockPos pos) {
        Breaking b = BREAKING.get(p.getUUID());
        if (b != null && b.pos.equals(pos)) stopBreaking(p);
    }

    private static void stopBreaking(ServerPlayer p) {
        Breaking b = BREAKING.remove(p.getUUID());
        if (b == null) return;
        ServerLevel level = p.server.getLevel(b.dim);
        if (level != null) level.destroyBlockProgress(p.getId(), b.pos, -1);
    }

    private static float progress(ServerPlayer p, ServerLevel level, Breaking b, BlockState state) {
        return state.getDestroyProgress(p, level, b.pos) * (now(p) - b.started + 1);
    }

    private static int now(ServerPlayer p) {
        return p.server.getTickCount();
    }

    /**
     * Breaks a far block as the game breaks one of her own level ({@code ServerPlayerGameMode.destroyBlock}), there:
     * with the tool in her hand, its wear and its enchantments, its drops falling where the block stood.
     */
    static boolean destroy(ServerPlayer p, ServerLevel level, BlockPos pos) {
        GameType mode = p.gameMode.getGameModeForPlayer();
        BlockState before = level.getBlockState(pos);
        if (before.isAir()) return false;
        var event = CommonHooks.fireBlockBreak(level, mode, p, pos, before);
        if (event.isCanceled()) return false;
        BlockEntity be = level.getBlockEntity(pos);
        Block block = before.getBlock();
        if (block instanceof GameMasterBlock && !p.canUseGameMasterBlocks()) {
            level.sendBlockUpdated(pos, before, before, 3);
            return false;
        }
        if (p.blockActionRestricted(level, pos, mode)) return false;
        BlockState state = block.playerWillDestroy(level, pos, before, p);
        if (mode.isCreative()) {
            remove(p, level, pos, state, false);
        } else {
            ItemStack tool = p.getMainHandItem();
            ItemStack used = tool.copy();
            boolean harvest = state.canHarvestBlock(level, pos, p);
            tool.mineBlock(level, state, pos, p);
            boolean removed = remove(p, level, pos, state, harvest);
            if (harvest && removed) block.playerDestroy(level, p, pos, state, be, used);
            if (tool.isEmpty() && !used.isEmpty()) EventHooks.onPlayerDestroyItem(p, used, InteractionHand.MAIN_HAND);
            WitchsAtelier.LOGGER.debug("[windowway] {} broke {} at {} in {} through a window (harvested {}, removed {})",
                    p.getGameProfile().getName(), state, pos.toShortString(), level.dimension().location(), harvest, removed);
        }
        FarView.changedByHand(level, pos);
        return true;
    }

    private static boolean remove(ServerPlayer p, ServerLevel level, BlockPos pos, BlockState state, boolean harvest) {
        boolean removed = state.onDestroyedByPlayer(level, pos, p, harvest, level.getFluidState(pos));
        if (removed) state.getBlock().destroy(level, pos, state);
        return removed;
    }

    // ---- using ----

    /**
     * Uses what she holds on a far block, as the game does on one of her own level ({@code handleUseItemOn}): the main
     * hand first, then the other, until one does something.
     */
    public static void handleUse(ServerPlayer p, long window, long farFrame, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        Vec3 off = hit.getLocation().subtract(Vec3.atCenterOf(pos));
        if (Math.abs(off.x) >= 1.0000001 || Math.abs(off.y) >= 1.0000001 || Math.abs(off.z) >= 1.0000001) return;
        Far far = block(p, window, farFrame, pos);
        if (far == null) return;
        ServerLevel level = far.level();
        p.resetLastActionTime();
        int top = level.getMaxBuildHeight();
        if (pos.getY() >= top || pos.getY() < level.getMinBuildHeight()) {
            p.sendSystemMessage(Component.translatable("build.tooHigh", top - 1).withStyle(ChatFormatting.RED), true);
            return;
        }
        if (!level.mayInteract(p, pos) || p.isSpectator()) return;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = p.getItemInHand(hand);
            if (!stack.isItemEnabled(level.enabledFeatures())) return;
            InteractionResult r = ReachThrough.turned(p, far.turn(), () -> useItemOn(p, level, stack, hand, hit));
            if (r.consumesAction()) {
                if (ownLevel(p, level)) CriteriaTriggers.ANY_BLOCK_USE.trigger(p, pos, stack.copy());
                if (r.shouldSwing()) p.swing(hand, true);
                if (p.containerMenu != p.inventoryMenu) HELD.put(p.getUUID(), new Held(level.dimension(), pos.immutable(), window, farFrame));
                FarView.changedByHand(level, pos);
                FarView.changedByHand(level, pos.relative(hit.getDirection()));
                return;
            }
            if (r == InteractionResult.FAIL) return;
        }
    }

    /**
     * {@code ServerPlayerGameMode.useItemOn}, with the far level in its place wherever the game takes her own: the
     * game's own builds its item context from her level.
     */
    static InteractionResult useItemOn(ServerPlayer p, ServerLevel level, ItemStack stack, InteractionHand hand, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!state.getBlock().isEnabled(level.enabledFeatures())) return InteractionResult.FAIL;
        boolean own = ownLevel(p, level);
        TriState useBlock = TriState.DEFAULT, useItem = TriState.DEFAULT;
        if (own) {
            var event = CommonHooks.onRightClickBlock(p, hand, pos, hit);
            if (event.isCanceled()) return event.getCancellationResult();
            useBlock = event.getUseBlock();
            useItem = event.getUseItem();
        }
        UseOnContext context = new UseOnContext(level, p, hand, stack, hit);
        if (useItem != TriState.FALSE) {
            InteractionResult first = stack.onItemUseFirst(context);
            if (first != InteractionResult.PASS) return first;
        }
        boolean holding = !p.getMainHandItem().isEmpty() || !p.getOffhandItem().isEmpty();
        boolean sneaking = p.isSecondaryUseActive() && holding
                && !(p.getMainHandItem().doesSneakBypassUse(level, pos, p) && p.getOffhandItem().doesSneakBypassUse(level, pos, p));
        ItemStack copy = stack.copy();
        if (useBlock.isTrue() || (useBlock.isDefault() && !sneaking)) {
            ItemInteractionResult r = state.useItemOn(p.getItemInHand(hand), level, p, hand, hit);
            if (r.consumesAction()) {
                if (own) CriteriaTriggers.ITEM_USED_ON_BLOCK.trigger(p, pos, copy);
                return r.result();
            }
            if (r == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && hand == InteractionHand.MAIN_HAND) {
                InteractionResult r2 = state.useWithoutItem(level, p, hit);
                if (r2.consumesAction()) {
                    if (own) CriteriaTriggers.DEFAULT_BLOCK_USE.trigger(p, pos);
                    return r2;
                }
            }
        }
        if (useItem.isTrue() || (!stack.isEmpty() && !p.getCooldowns().isOnCooldown(stack.getItem()))) {
            if (useItem.isFalse()) return InteractionResult.PASS;
            InteractionResult r;
            if (p.gameMode.isCreative()) {
                int count = stack.getCount();
                r = stack.useOn(context);
                stack.setCount(count);
            } else {
                r = stack.useOn(context);
            }
            if (r.consumesAction() && own) CriteriaTriggers.ITEM_USED_ON_BLOCK.trigger(p, pos, copy);
            return r;
        }
        return InteractionResult.PASS;
    }

    // ---- keeping up ----

    /**
     * Whether a far block whose menu she opened through a window is still in her reach that way: the game asks after
     * her reach to a menu's block by its place alone, which for a far block names no level of hers.
     */
    public static boolean holds(ServerPlayer p, BlockPos pos, double range) {
        Held h = HELD.get(p.getUUID());
        if (h == null || !h.pos.equals(pos)) return false;
        Far far = reach(p, h.window, h.farFrame, new AABB(pos), range);
        return far != null && far.level().dimension() == h.dim;
    }

    /** Counts far breaking on, as the game counts breaking in her own level, and lets go of closed menus. */
    public static void tick(MinecraftServer server) {
        if (!HELD.isEmpty()) HELD.entrySet().removeIf(e -> {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            return p == null || p.containerMenu == p.inventoryMenu;
        });
        if (BREAKING.isEmpty()) return;
        for (Iterator<Map.Entry<UUID, Breaking>> it = BREAKING.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Breaking> e = it.next();
            Breaking b = e.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            ServerLevel level = server.getLevel(b.dim);
            if (p == null || level == null || !level.isLoaded(b.pos)) {
                if (level != null && p != null) level.destroyBlockProgress(p.getId(), b.pos, -1);
                it.remove();
                continue;
            }
            BlockState state = level.getBlockState(b.pos);
            if (state.isAir()) {
                level.destroyBlockProgress(p.getId(), b.pos, -1);
                it.remove();
                continue;
            }
            float f = progress(p, level, b, state);
            if (b.early && f >= 1.0F) {
                it.remove();
                level.destroyBlockProgress(p.getId(), b.pos, -1);
                // she may have stepped off since her client finished: it breaks only while she still reaches it
                Far far = reach(p, b.window, b.farFrame, new AABB(b.pos), p.blockInteractionRange() + 1.0);
                if (far != null && far.level() == level) destroy(p, level, b.pos);
                continue;
            }
            int stage = (int) (f * 10.0F);
            if (stage != b.lastSent) {
                level.destroyBlockProgress(p.getId(), b.pos, stage);
                b.lastSent = stage;
            }
        }
    }

    public static void forget(UUID player) {
        BREAKING.remove(player);
        HELD.remove(player);
    }

    /** For tests: whether she is breaking a far block now. */
    public static boolean breaking(UUID player) {
        return BREAKING.containsKey(player);
    }
}
