package com.fimkov.witchsatelier.item;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;

public class RagItem extends Item {
    public RagItem(Properties props) {
        super(props.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        if (player != null) player.startUsingItem(ctx.getHand());
        return InteractionResult.CONSUME;
    }

    /** Held up in the air with a woken Mirror Mantle in the other hand, the rag rubs out the mantle's Mirror sign. */
    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(net.minecraft.world.level.Level level, Player player, net.minecraft.world.InteractionHand hand) {
        if (!com.fimkov.witchsatelier.item.attire.Borrowshade.rub(player, hand, -1)) return super.use(level, player, hand);
        player.startUsingItem(hand);
        return net.minecraft.world.InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public void onUseTick(net.minecraft.world.level.Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (entity instanceof Player p && !level.isClientSide)
            com.fimkov.witchsatelier.item.attire.Borrowshade.rub(p, p.getUsedItemHand(), getUseDuration(stack, entity) - remaining);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BRUSH;
    }
}
