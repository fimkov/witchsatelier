package com.fimkov.witchsatelier.item;

import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.ink.LoadedInk;
import com.fimkov.witchsatelier.registry.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.registry.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class InkPenItem extends Item {
    public static final int NIB_CAPACITY = 256;
    /** How long pulling the capped vial off takes: a grip, a twist and the pop. */
    public static final int DETACH_TICKS = 18;

    public InkPenItem(Properties props) {
        super(props.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        if (inkAttached(ctx.getItemInHand())) {
            // the vial still caps the pen: it draws nothing until it is pulled off, which is done in the air
            if (player != null && !ctx.getLevel().isClientSide) refuse(player);
            return InteractionResult.FAIL;
        }
        if (player != null) player.startUsingItem(ctx.getHand());
        return InteractionResult.CONSUME;
    }

    /** Used in the air, a pen still capped with its vial has the vial pulled off; any other pen does nothing here. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!inkAttached(stack)) return super.use(level, player, hand);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    /** Ticks the pen rests after the vial comes off. */
    static final int AFTER_POP = 8;

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (inkAttached(stack) && entity instanceof Player p) {
            // a moment's pause before the pen answers the key again, on both sides: a key still held must not start
            // another pull of the pen, still capped on the client until the server's word of the pop arrives
            p.getCooldowns().addCooldown(this, AFTER_POP);
            if (!level.isClientSide) detach(p, stack);
        }
        return stack;
    }

    /** True while the ink vial is still capped on the pen's top end. */
    public static boolean inkAttached(ItemStack pen) {
        return pen.getItem() instanceof InkPenItem && Boolean.TRUE.equals(pen.get(ModComponents.INK_ATTACHED.get()));
    }

    /** An ink pen with a vial of conjuring ink capped on its top end, as the Stranger gives it. */
    public static ItemStack withInkAttached() {
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        pen.set(ModComponents.INK_ATTACHED.get(), true);
        return pen;
    }

    /** The ink in the vial that caps it: conjuring ink, unless something was done to it since. */
    public static InkType attached(ItemStack pen) {
        LoadedInk l = InkwellItem.contents(pen);
        return l == null ? InkType.CONJURING : l.type();
    }

    /** Changes the ink in the vial that caps it. */
    public static void attach(ItemStack pen, InkType ink) {
        InkwellItem.setContents(pen, new LoadedInk(ink, ModItems.INK_VIAL.get().capacity()));
    }

    /**
     * Pulls the vial off: the pen is left plain in the hand, and the vial, a tiny full inkwell, goes to the other hand if
     * it is free (so the pen draws at once), else into the inventory, else to the ground. A soft cork pop.
     */
    public static void detach(Player player, ItemStack pen) {
        if (!inkAttached(pen)) return;
        InkType kind = attached(pen);
        pen.remove(ModComponents.INK_ATTACHED.get());
        InkwellItem.setContents(pen, null);
        // the pen stays the one it was under the ball, not a common feather pen
        if (!pen.has(ModComponents.PEN_LOOK.get())) pen.set(ModComponents.PEN_LOOK.get(), PenLook.STRANGERS);
        ItemStack ink = ModItems.INK_VIAL.get().full(kind);
        InteractionHand other = player.getMainHandItem() == pen ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        if (player.getItemInHand(other).isEmpty()) player.setItemInHand(other, ink);
        else if (!player.getInventory().add(ink)) player.drop(ink, false);
        player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), ModSounds.CORK_POP.get(), SoundSource.PLAYERS, 0.8f,
                0.95f + player.getRandom().nextFloat() * 0.1f);
    }

    /** Tells the player the capped pen cannot draw yet. */
    public static void refuse(Player player) {
        player.displayClientMessage(Component.translatable("item.witchsatelier.ink_pen.ink_attached_hint"), true);
    }

    /** Sneaking at a placed inkwell still dips the pen: that is how another ink on its nib is washed off for this one. */
    @Override
    public boolean doesSneakBypassUse(ItemStack stack, net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos, Player player) {
        return level.getBlockState(pos).getBlock() instanceof com.fimkov.witchsatelier.block.InkwellBlock;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return inkAttached(stack) ? DETACH_TICKS : 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    public InkType lineInk(InkType source) {
        return source;
    }

    public boolean selfInked() {
        return false;
    }

    public static LoadedInk loaded(ItemStack pen) {
        return pen.get(ModComponents.LOADED_INK.get());
    }

    public static void setLoaded(ItemStack pen, InkType type, int amount) {
        if (amount <= 0) pen.remove(ModComponents.LOADED_INK.get());
        else pen.set(ModComponents.LOADED_INK.get(), new LoadedInk(type, Math.min(amount, NIB_CAPACITY)));
    }

    public static InkType inkFor(Player player, ItemStack pen) {
        LoadedInk l = loaded(pen);
        if (l != null && l.amount() > 0) return l.type();
        ItemStack well = findInkwell(player, pen, null);
        LoadedInk c = well.isEmpty() ? null : InkwellItem.contents(well);
        return c != null ? c.type() : InkType.CONJURING;
    }

    public static ItemStack findInkwell(Player player, ItemStack pen, InkType ink) {
        ItemStack other = player.getMainHandItem() == pen ? player.getOffhandItem() : player.getMainHandItem();
        if (usable(other, ink)) return other;
        for (ItemStack st : player.getInventory().items) if (usable(st, ink)) return st;
        if (usable(player.getOffhandItem(), ink)) return player.getOffhandItem();
        return ItemStack.EMPTY;
    }

    /**
     * The inventory slot of the pen that draws on a page, a plate or soles held in a hand: it only has to be
     * carried. The off hand comes first, then the main hand, the hotbar, the rest of the inventory; -1 when the
     * player carries none. {@link Inventory#SLOT_OFFHAND} stands for the off hand.
     */
    public static int pagePenSlot(Player player) {
        Inventory inv = player.getInventory();
        if (drawingPen(inv.offhand.get(0))) return Inventory.SLOT_OFFHAND;
        if (Inventory.isHotbarSlot(inv.selected) && drawingPen(inv.items.get(inv.selected))) return inv.selected;
        for (int i = 0; i < inv.items.size(); i++) {
            if (i != inv.selected && drawingPen(inv.items.get(i))) return i;
        }
        return -1;
    }

    /** A pen that can draw: any pen but one still capped with its vial. */
    public static boolean drawingPen(ItemStack st) {
        return st.getItem() instanceof InkPenItem && !inkAttached(st);
    }

    /** The pen {@link #pagePenSlot} finds, or empty. */
    public static ItemStack pagePen(Player player) {
        int slot = pagePenSlot(player);
        return slot < 0 ? ItemStack.EMPTY : player.getInventory().getItem(slot);
    }

    private static boolean usable(ItemStack st, InkType ink) {
        if (!(st.getItem() instanceof InkwellItem)) return false;
        LoadedInk c = InkwellItem.contents(st);
        return c != null && c.amount() > 0 && (ink == null || c.type() == ink);
    }

    public static int barColor(InkType t) {
        return switch (t) {
            case INVISIBLE -> 0xB7A8E8;
            case BLOOD -> 0xC0202A;
            case WATERPROOF -> 0x2FB8C8;
            case LASTING -> 0xD08A30;
            default -> 0x7A5CFF;
        };
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return loaded(stack) != null;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        LoadedInk l = loaded(stack);
        return l == null ? 0 : Mth.clamp(Math.round(13f * l.amount() / NIB_CAPACITY), 0, 13);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        LoadedInk l = loaded(stack);
        return l == null ? 0 : barColor(l.type());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        if (inkAttached(stack)) {
            lines.add(Component.translatable("item.witchsatelier.ink_pen.ink_attached").withStyle(ChatFormatting.DARK_PURPLE));
            lines.add(Component.translatable("item.witchsatelier.ink_pen.hint_detach").withStyle(ChatFormatting.GRAY));
            return;
        }
        LoadedInk l = loaded(stack);
        if (l == null) {
            lines.add(Component.translatable("item.witchsatelier.ink_pen.dry").withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(Component.translatable("item.witchsatelier.ink_pen.loaded",
                    Component.translatable("item.witchsatelier." + l.type().id + "_ink"), l.amount() / 4).withStyle(ChatFormatting.DARK_PURPLE));
        }
        lines.add(Component.translatable("item.witchsatelier.ink_pen.hint_dip").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.witchsatelier.ink_pen.hint_wash").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.witchsatelier.ink_pen.hint_draw").withStyle(ChatFormatting.GRAY));
    }

    /** Whether {@code p} has a pen or a rag in hand, and so sees their own invisible ink and the glyphs drawn in it. */
    public static boolean showsHiddenInk(net.minecraft.world.entity.player.Player p) {
        for (var hand : net.minecraft.world.InteractionHand.values()) {
            var item = p.getItemInHand(hand).getItem();
            if (item instanceof InkPenItem || item instanceof RagItem) return true;
        }
        return false;
    }
}
