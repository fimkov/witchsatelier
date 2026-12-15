package com.fimkov.witchsatelier.glyph.ink;

import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.InkwellItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class InkSupply {
    /** The hand holding the pen, or null when the pen is carried elsewhere in the inventory (drawing on a page). */
    public final InteractionHand penHand;

    public final InkType ink;

    private final InkType source;
    private final boolean self;
    private final ServerPlayer player;
    private final ItemStack pen;

    private final ItemStack well;
    private final int onNib;
    private final int inBottle;
    private final boolean creative;

    private InkSupply(ServerPlayer player, int slot) {
        this.player = player;
        Inventory inv = player.getInventory();
        this.penHand = slot == Inventory.SLOT_OFFHAND ? InteractionHand.OFF_HAND
                : slot == inv.selected ? InteractionHand.MAIN_HAND : null;
        this.pen = inv.getItem(slot);
        this.creative = player.getAbilities().instabuild;
        InkPenItem tool = (InkPenItem) pen.getItem();
        this.self = tool.selfInked();
        if (self) {
            this.source = InkType.CHALK;
            this.ink = InkType.CHALK;
            this.onNib = (pen.getMaxDamage() - pen.getDamageValue()) * 4;
            this.well = ItemStack.EMPTY;
            this.inBottle = 0;
            return;
        }
        this.source = InkPenItem.inkFor(player, pen);
        this.ink = tool.lineInk(source);
        LoadedInk nib = InkPenItem.loaded(pen);
        this.onNib = nib != null && nib.type() == source ? nib.amount() : 0;
        this.well = InkPenItem.findInkwell(player, pen, source);
        LoadedInk c = well.isEmpty() ? null : InkwellItem.contents(well);
        this.inBottle = c != null && c.type() == source ? c.amount() : 0;
    }

    /** The pen held in a hand, the main hand first: drawing on the world, inking a seal. Null without one. */
    public static InkSupply of(ServerPlayer player) {
        // a pen still capped with its vial draws nothing
        if (player.getMainHandItem().getItem() instanceof InkPenItem)
            return InkPenItem.inkAttached(player.getMainHandItem()) ? null : new InkSupply(player, player.getInventory().selected);
        if (player.getOffhandItem().getItem() instanceof InkPenItem)
            return InkPenItem.inkAttached(player.getOffhandItem()) ? null : new InkSupply(player, Inventory.SLOT_OFFHAND);
        return null;
    }

    /** The pen that draws on a page, plate or soles: anywhere in the inventory, as {@link InkPenItem#pagePenSlot} finds it. */
    public static InkSupply forPage(ServerPlayer player) {
        int slot = InkPenItem.pagePenSlot(player);
        return slot < 0 ? null : new InkSupply(player, slot);
    }

    public int available() {
        return creative ? Integer.MAX_VALUE : onNib + inBottle;
    }

    public void consume(int cost) {
        if (creative) return;
        if (self) {
            wear(Math.max(1, (cost + 3) / 4));
            return;
        }
        if (ink != source && pen.isDamageableItem()) wear(Math.max(1, cost / 64));
        int fromNib = Math.min(cost, onNib);
        int need = cost - fromNib;
        int nibAfter = onNib - fromNib;
        if ((need > 0 || nibAfter == 0) && inBottle > 0) {
            int take = Math.min(inBottle, need + InkPenItem.NIB_CAPACITY);
            nibAfter = Math.min(InkPenItem.NIB_CAPACITY, Math.max(0, take - need));
            InkwellItem.setContents(well, new LoadedInk(source, inBottle - take));
        }
        InkPenItem.setLoaded(pen, source, nibAfter);
    }

    private void wear(int amount) {
        if (penHand != null) {
            pen.hurtAndBreak(amount, player, penHand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
            return;
        }
        pen.hurtAndBreak(amount, player.serverLevel(), player, item -> player.level().playSound(null, player.getX(), player.getY(),
                player.getZ(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.8f, 0.8f + player.getRandom().nextFloat() * 0.4f));
    }
}
