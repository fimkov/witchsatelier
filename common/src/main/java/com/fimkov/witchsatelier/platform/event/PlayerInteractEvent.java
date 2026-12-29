package com.fimkov.witchsatelier.platform.event;

import com.fimkov.witchsatelier.platform.TriState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/** A player reaches out with a hand. */
public abstract class PlayerInteractEvent extends CancellableEvent {
    private final Player player;
    private final InteractionHand hand;
    private final BlockPos pos;
    private final Direction face;
    private InteractionResult result = InteractionResult.PASS;

    protected PlayerInteractEvent(Player player, InteractionHand hand, BlockPos pos, Direction face) {
        this.player = player;
        this.hand = hand;
        this.pos = pos;
        this.face = face;
    }

    public Player getEntity() { return player; }

    public InteractionHand getHand() { return hand; }

    public ItemStack getItemStack() { return player.getItemInHand(hand); }

    public BlockPos getPos() { return pos; }

    public Direction getFace() { return face; }

    public Level getLevel() { return player.level(); }

    /** What the game takes it for once it is called off. */
    public InteractionResult getCancellationResult() { return result; }

    public void setCancellationResult(InteractionResult result) { this.result = result; }

    public static final class RightClickItem extends PlayerInteractEvent {
        public RightClickItem(Player player, InteractionHand hand) {
            super(player, hand, player.blockPosition(), null);
        }
    }

    public static final class RightClickBlock extends PlayerInteractEvent {
        private final BlockHitResult hit;
        private TriState useBlock = TriState.DEFAULT, useItem = TriState.DEFAULT;

        public RightClickBlock(Player player, InteractionHand hand, BlockHitResult hit) {
            super(player, hand, hit.getBlockPos(), hit.getDirection());
            this.hit = hit;
        }

        public BlockHitResult getHitVec() { return hit; }

        /** Whether the block hears of the click. */
        public TriState getUseBlock() { return useBlock; }

        public void setUseBlock(TriState useBlock) { this.useBlock = useBlock; }

        /** Whether the item hears of the click. */
        public TriState getUseItem() { return useItem; }

        public void setUseItem(TriState useItem) { this.useItem = useItem; }
    }

    public static final class LeftClickBlock extends PlayerInteractEvent {
        public LeftClickBlock(Player player, BlockPos pos, Direction face) {
            super(player, InteractionHand.MAIN_HAND, pos, face);
        }
    }

    public static final class EntityInteract extends PlayerInteractEvent {
        private final Entity target;

        public EntityInteract(Player player, InteractionHand hand, Entity target) {
            super(player, hand, target.blockPosition(), null);
            this.target = target;
        }

        public Entity getTarget() { return target; }
    }

    /** The same click as {@link EntityInteract}, before it, when the client says where on the entity it hit. */
    public static final class EntityInteractSpecific extends PlayerInteractEvent {
        private final Entity target;

        public EntityInteractSpecific(Player player, InteractionHand hand, Entity target) {
            super(player, hand, target.blockPosition(), null);
            this.target = target;
        }

        public Entity getTarget() { return target; }
    }
}
