package com.fimkov.witchsatelier.compat.create;

import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.ink.LoadedInk;
import com.fimkov.witchsatelier.glyph.page.GlyphStamp;
import com.fimkov.witchsatelier.item.InkBottleItem;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.press.PressingBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Holds the template plate and the ink, and lets Create's {@link PressingBehaviour} do the pressing: items on a belt
 * or depot two blocks below, or lying on the ground just under it, are stamped one at a time when the head comes down.
 */
public class GlyphPressBlockEntity extends KineticBlockEntity implements PressingBehaviour.PressingBehaviourSpecifics {
    /** Four bottles, like an inkwell. */
    public static final int CAPACITY = 4096;

    public PressingBehaviour pressing;
    private ItemStack template = ItemStack.EMPTY;
    private InkType ink = InkType.CONJURING;
    private int inkAmount;

    public GlyphPressBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
        pressing = new PressingBehaviour(this);
        behaviours.add(pressing);
    }

    @Override
    protected AABB createRenderBoundingBox() {
        return new AABB(worldPosition).expandTowards(0, -1.5, 0).expandTowards(0, 1, 0);
    }

    public ItemStack template() { return template; }
    public InkType ink() { return ink; }
    public int inkAmount() { return inkAmount; }

    /** Ink one stamp costs with the current template, or -1 without one. */
    public int stampCost() {
        return GlyphStamp.costOf(template);
    }

    public boolean canStamp(ItemStack stack) {
        int cost = stampCost();
        return cost > 0 && inkAmount >= cost && GlyphStamp.isBlank(stack);
    }

    /** Stamps one plate off {@code blank} (which is left untouched) and spends the ink. */
    private ItemStack stampOne(ItemStack blank) {
        inkAmount -= stampCost();
        ItemStack out = GlyphStamp.stamp(template, blank, ink);
        notifyUpdate();
        return out;
    }

    // -- filling and emptying by hand ------------------------------------------------------------------------------

    /** Pours a bottle of {@code type} in; false when it is full or holds another ink. Used by hand and in tests. */
    public boolean pour(InkType type, int units) {
        if (!GlyphStamp.pressable(type)) return false;
        if (inkAmount > 0 && type != ink) return false;
        if (inkAmount + units > CAPACITY) return false;
        ink = type;
        inkAmount += units;
        notifyUpdate();
        return true;
    }

    /** Sets the template; false when one is already in or this is not a drawn plate. */
    public boolean insertTemplate(ItemStack plate) {
        if (!template.isEmpty() || !GlyphStamp.isTemplate(plate)) return false;
        template = plate.copyWithCount(1);
        notifyUpdate();
        return true;
    }

    ItemInteractionResult useItem(Player player, InteractionHand hand, ItemStack stack) {
        if (stack.getItem() instanceof InkBottleItem bottle) {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            String refusal = !GlyphStamp.pressable(bottle.ink) ? "message.witchsatelier.glyph_press.no_blood"
                    : inkAmount > 0 && bottle.ink != ink ? "message.witchsatelier.glyph_press.other_ink"
                    : inkAmount + InkBottleItem.UNITS > CAPACITY ? "message.witchsatelier.glyph_press.full" : null;
            if (refusal != null || !pour(bottle.ink, InkBottleItem.UNITS)) {
                if (refusal != null) player.displayClientMessage(Component.translatable(refusal), true);
                return ItemInteractionResult.CONSUME;
            }
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
                ItemStack glass = new ItemStack(Items.GLASS_BOTTLE);
                if (!player.getInventory().add(glass)) player.drop(glass, false);
            }
            level.playSound(null, worldPosition, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 1f, 0.8f);
            return ItemInteractionResult.SUCCESS;
        }
        if (GlyphStamp.isPlate(stack) && template.isEmpty()) {
            if (!GlyphStamp.isTemplate(stack)) {
                if (!level.isClientSide)
                    player.displayClientMessage(Component.translatable("message.witchsatelier.glyph_press.blank_template"), true);
                return ItemInteractionResult.CONSUME;
            }
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            insertTemplate(stack);
            if (!player.getAbilities().instabuild) stack.shrink(1);
            level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1f, 0.9f);
            return ItemInteractionResult.SUCCESS;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    InteractionResult takeTemplate(Player player) {
        if (template.isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        ItemStack out = template;
        template = ItemStack.EMPTY;
        if (!player.getInventory().add(out)) player.drop(out, false);
        level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1f, 0.9f);
        notifyUpdate();
        return InteractionResult.SUCCESS;
    }

    @Override
    public void destroy() {
        super.destroy();
        if (level != null && !level.isClientSide && !template.isEmpty())
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, template);
        template = ItemStack.EMPTY;
    }

    // -- PressingBehaviourSpecifics --------------------------------------------------------------------------------

    @Override
    public boolean tryProcessInBasin(boolean simulate) {
        return false;
    }

    @Override
    public boolean tryProcessOnBelt(TransportedItemStack input, List<ItemStack> outputList, boolean simulate) {
        if (!canStamp(input.stack)) return false;
        if (simulate) return true;
        pressing.particleItems.add(input.stack);
        outputList.add(stampOne(input.stack));
        return true;
    }

    @Override
    public boolean tryProcessInWorld(ItemEntity itemEntity, boolean simulate) {
        ItemStack item = itemEntity.getItem();
        if (!canStamp(item)) return false;
        if (simulate) return true;
        pressing.particleItems.add(item);
        ItemStack stamped = stampOne(item);
        if (item.getCount() == 1) {
            itemEntity.setItem(stamped);
        } else {
            item.shrink(1);
            itemEntity.setItem(item.copy());
            ItemEntity created = new ItemEntity(level, itemEntity.getX(), itemEntity.getY(), itemEntity.getZ(), stamped);
            created.setDefaultPickUpDelay();
            level.addFreshEntity(created);
        }
        return true;
    }

    @Override
    public boolean canProcessInBulk() {
        return false;
    }

    @Override
    public void onPressingCompleted() {}

    @Override
    public int getParticleAmount() {
        return 6;
    }

    @Override
    public float getKineticSpeed() {
        return getSpeed();
    }

    // -- goggles ---------------------------------------------------------------------------------------------------

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        tooltip.add(Component.literal("    ").append(Component.translatable("block.witchsatelier.glyph_press")));
        tooltip.add(Component.literal("    ").append(template.isEmpty()
                ? Component.translatable("tooltip.witchsatelier.glyph_press.no_template").withStyle(ChatFormatting.GOLD)
                : Component.translatable("tooltip.witchsatelier.glyph_press.template").withStyle(ChatFormatting.GRAY)));
        Component inkName = Component.translatable("item.witchsatelier." + ink.id + "_ink");
        tooltip.add(Component.literal("    ").append(inkAmount <= 0
                ? Component.translatable("tooltip.witchsatelier.glyph_press.no_ink").withStyle(ChatFormatting.GOLD)
                : Component.translatable("tooltip.witchsatelier.glyph_press.ink", inkName, inkAmount, CAPACITY)
                        .withStyle(ChatFormatting.GRAY)));
        int cost = stampCost();
        if (cost > 0)
            tooltip.add(Component.literal("    ").append(Component.translatable("tooltip.witchsatelier.glyph_press.stamps",
                    inkAmount / cost, cost).withStyle(ChatFormatting.DARK_GRAY)));
        return true;
    }

    // -- saving ----------------------------------------------------------------------------------------------------

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (!template.isEmpty()) tag.put("Template", template.save(registries));
        tag.putString("Ink", ink.id);
        tag.putInt("InkAmount", inkAmount);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        template = tag.contains("Template") ? ItemStack.parseOptional(registries, tag.getCompound("Template")) : ItemStack.EMPTY;
        ink = InkType.byName(tag.getString("Ink"));
        inkAmount = tag.getInt("InkAmount");
    }

    /** The ink stays in the press when it is broken and picked up, as in an inkwell; the template drops. */
    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        LoadedInk l = input.get(ModComponents.INKWELL_INK.get());
        if (l != null && GlyphStamp.pressable(l.type())) {
            ink = l.type();
            inkAmount = Math.min(CAPACITY, l.amount());
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (inkAmount > 0) components.set(ModComponents.INKWELL_INK.get(), new LoadedInk(ink, inkAmount));
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("Ink");
        tag.remove("InkAmount");
    }
}
