package com.fimkov.witchsatelier.glyph.ink;

import com.fimkov.witchsatelier.item.InkBottleItem;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.InkwellItem;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

import java.util.ArrayList;
import java.util.List;

/**
 * A drop of the Stranger's blood in all the ink somebody carries: whatever holds ink holds as much blood ink afterwards, and is
 * otherwise the same. Done twice it does nothing more. What is drawn already stays as it is, and so does the ink in a Glyph Press,
 * which takes no blood ink and would lose it.
 */
public final class BloodInk {
    private BloodInk() {}

    /** Things in things in things: deeper than this nobody packs, and something that holds itself must not hang the game. */
    private static final int DEEP = 8;

    /** Turns all the ink she carries; without a drop of ink on her he leaves her a vial of his own. Returns whether she had any. */
    public static boolean drop(Player who) {
        Inventory inv = who.getInventory();
        boolean any = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack was = inv.getItem(i), now = turned(was);
            any |= holds(now);
            if (now != was) inv.setItem(i, now);
        }
        if (!any) {
            ItemStack vial = ModItems.INK_VIAL.get().full(InkType.BLOOD);
            if (!inv.add(vial)) who.drop(vial, false);
        }
        inv.setChanged();
        who.inventoryMenu.broadcastChanges();
        return any;
    }

    /** The same thing with its ink turned, and the ink in everything inside it; the very same stack if there is nothing to turn. */
    public static ItemStack turned(ItemStack stack) {
        return turned(stack, 0);
    }

    private static ItemStack turned(ItemStack was, int deep) {
        if (was.isEmpty() || deep > DEEP) return was;
        if (was.getItem() instanceof InkBottleItem b) return b.ink == InkType.BLOOD ? was : was.transmuteCopy(ModItems.BLOOD_INK.get(), was.getCount());
        ItemStack out = was.copy();
        boolean changed = false;
        if (was.getItem() instanceof InkwellItem) {
            LoadedInk c = InkwellItem.contents(was);
            if (other(c)) { InkwellItem.setContents(out, blood(c)); changed = true; }
        } else if (was.getItem() instanceof InkPenItem) {
            LoadedInk nib = InkPenItem.loaded(was);
            if (other(nib)) { out.set(ModComponents.LOADED_INK.get(), blood(nib)); changed = true; }
            // the vial that still caps it
            if (InkPenItem.inkAttached(was) && InkPenItem.attached(was) != InkType.BLOOD) { InkPenItem.attach(out, InkType.BLOOD); changed = true; }
        }
        // whatever it keeps things in, its own or another mod's
        boolean kept = false;
        for (TypedDataComponent<?> c : was.getComponents()) {
            Object now = switch (c.value()) {
                case ItemContainerContents box -> {
                    kept = true;
                    List<ItemStack> all = new ArrayList<>();
                    boolean any = false;
                    for (int i = 0; i < box.getSlots(); i++) {
                        ItemStack in = box.getStackInSlot(i), to = turned(in, deep + 1);
                        any |= in != to && !ItemStack.matches(in, to);
                        all.add(to);
                    }
                    yield any ? ItemContainerContents.fromItems(all) : null;
                }
                case BundleContents bundle -> {
                    kept = true;
                    List<ItemStack> all = each(bundle.itemsCopy(), deep);
                    yield all == null ? null : new BundleContents(all);
                }
                case ItemStack one -> {
                    ItemStack to = turned(one, deep + 1);
                    yield to == one ? null : to;
                }
                case List<?> list when !list.isEmpty() && list.stream().allMatch(ItemStack.class::isInstance) -> {
                    List<ItemStack> stacks = new ArrayList<>();
                    for (Object o : list) stacks.add((ItemStack) o);
                    yield each(stacks, deep);
                }
                default -> null;
            };
            if (now == null) continue;
            put(out, c.type(), now);
            changed = true;
        }
        if (!kept && was.getCount() == 1) {
            IItemHandler inside = out.getCapability(Capabilities.ItemHandler.ITEM);
            if (inside != null) changed |= inside(inside, deep);
        }
        return changed ? out : was;
    }

    /** Those in the list turned, or null when there is nothing to turn. */
    private static List<ItemStack> each(Iterable<ItemStack> all, int deep) {
        List<ItemStack> out = new ArrayList<>();
        boolean any = false;
        for (ItemStack s : all) {
            ItemStack to = turned(s, deep + 1);
            any |= to != s;
            out.add(to);
        }
        return any ? List.copyOf(out) : null;
    }

    @SuppressWarnings("unchecked")
    private static <T> void put(ItemStack on, DataComponentType<T> type, Object value) {
        on.set(type, (T) value);
    }

    /** A box only its own mod can open: things are changed in their places, and one that will not take them back keeps what it had. */
    public static boolean inside(IItemHandler box, int deep) {
        boolean any = false;
        for (int i = 0; i < box.getSlots(); i++) {
            ItemStack in = box.getStackInSlot(i), to = turned(in.copy(), deep + 1);
            if (in.isEmpty() || ItemStack.matches(in, to)) continue;
            if (box instanceof IItemHandlerModifiable m) {
                m.setStackInSlot(i, to);
                any = true;
                continue;
            }
            int n = in.getCount();
            if (box.extractItem(i, n, true).getCount() != n) continue;
            ItemStack out = box.extractItem(i, n, false);
            if (box.insertItem(i, to, true).isEmpty()) any |= box.insertItem(i, to, false).isEmpty();
            else box.insertItem(i, out, false);
        }
        return any;
    }

    /** Whether there is blood ink in it anywhere. */
    private static boolean holds(ItemStack s) {
        return holds(s, 0);
    }

    private static boolean holds(ItemStack s, int deep) {
        if (s.isEmpty() || deep > DEEP) return false;
        if (s.getItem() instanceof InkBottleItem b) return b.ink == InkType.BLOOD;
        if (s.getItem() instanceof InkwellItem && InkwellItem.contents(s) instanceof LoadedInk c && c.amount() > 0 && c.type() == InkType.BLOOD) return true;
        if (s.getItem() instanceof InkPenItem && (InkPenItem.loaded(s) instanceof LoadedInk l && l.amount() > 0 && l.type() == InkType.BLOOD
                || InkPenItem.inkAttached(s) && InkPenItem.attached(s) == InkType.BLOOD)) return true;
        for (TypedDataComponent<?> c : s.getComponents()) {
            Iterable<?> in = switch (c.value()) {
                case ItemContainerContents box -> box.nonEmptyItems();
                case BundleContents bundle -> bundle.items();
                case ItemStack one -> List.of(one);
                case List<?> list -> list;
                default -> List.of();
            };
            for (Object o : in) if (o instanceof ItemStack one && holds(one, deep + 1)) return true;
        }
        if (s.getCount() == 1 && s.getCapability(Capabilities.ItemHandler.ITEM) instanceof IItemHandler box)
            for (int i = 0; i < box.getSlots(); i++) if (holds(box.getStackInSlot(i), deep + 1)) return true;
        return false;
    }

    private static boolean other(LoadedInk ink) {
        return ink != null && ink.amount() > 0 && ink.type() != InkType.BLOOD;
    }

    private static LoadedInk blood(LoadedInk ink) {
        return new LoadedInk(InkType.BLOOD, ink.amount());
    }
}
