package com.fimkov.witchsatelier.item.artifact;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.FluttergramEntity;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A sheet of magic paper folded to fly. Used, it opens as a letter: write whom it is for, enclose sheets from your
 * satchel and press the seal, and it folds them in and flies them to that player, wherever they are; it takes longer
 * than a windowway, up to a minute. Named on an anvil and used with a letter in the other hand, it flies that letter
 * straight off, as it always has.
 */
public class FluttergramItem extends Item {
    /** What a fluttergram will carry: letters and other sheets of paper, never a parcel of goods. */
    public static final TagKey<Item> LETTERS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "letters"));
    /** The most sheets one fluttergram folds in. */
    public static final int MAX_ENCLOSED = 3;
    /** Longest name a player can have. */
    public static final int MAX_NAME = 16;

    /** Opens the letter screen for the fluttergram in that hand; set by the client. */
    public static Consumer<InteractionHand> clientOpener = h -> {};

    public FluttergramItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack bird = player.getItemInHand(hand);
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack letter = player.getItemInHand(otherHand);
        Component name = bird.get(DataComponents.CUSTOM_NAME);
        boolean straight = name != null && !name.getString().isBlank() && letter.is(LETTERS);
        if (!straight) {
            // not named with a letter at hand: it opens to be written
            if (level.isClientSide) clientOpener.accept(hand);
            return InteractionResultHolder.sidedSuccess(bird, level.isClientSide);
        }
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.success(bird);
        Mailroom.Recipient to = Mailroom.resolve(sp.server, name.getString());
        if (to == null) {
            sp.displayClientMessage(Component.translatable("message.witchsatelier.fluttergram.unknown", name.getString().trim()), true);
            return InteractionResultHolder.fail(bird);
        }
        fly(sp, bird, to, List.of(letter.split(1)));
        return InteractionResultHolder.success(bird);
    }

    /** What came of pressing the seal: whether it flew, and the line to show either way. */
    public record Outcome(boolean sent, String key, String arg) {}

    /**
     * The letter screen's seal pressed: checks everything the client sent, as a client may send anything. The fluttergram
     * must still be in that hand; the name must be a player who has been here; each enclosed slot must be a different
     * slot of the satchel or the other hand, hold a letter or sheet, and not be the fluttergram itself.
     */
    public static Outcome sendFromScreen(ServerPlayer sp, InteractionHand hand, String rawName, List<Integer> slots) {
        ItemStack bird = sp.getItemInHand(hand);
        if (!bird.is(ModItems.FLUTTERGRAM.get()) || Awakening.dormant(bird)) return new Outcome(false, "message.witchsatelier.fluttergram.cannot", "");
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) return new Outcome(false, "screen.witchsatelier.fluttergram.need_name", "");
        if (name.length() > MAX_NAME || !name.chars().allMatch(c -> c == '_' || Character.isLetterOrDigit(c) && c < 128))
            return new Outcome(false, "message.witchsatelier.fluttergram.unknown", name.length() > MAX_NAME ? name.substring(0, MAX_NAME) : name);
        if (slots.isEmpty()) return new Outcome(false, "screen.witchsatelier.fluttergram.need_sheet", "");
        Inventory inv = sp.getInventory();
        int own = hand == InteractionHand.MAIN_HAND ? inv.selected : Inventory.SLOT_OFFHAND;
        Set<Integer> seen = new HashSet<>();
        if (slots.size() > MAX_ENCLOSED) return new Outcome(false, "message.witchsatelier.fluttergram.cannot", "");
        for (int s : slots) {
            boolean satchel = s >= 0 && s < inv.items.size();
            if (!(satchel || s == Inventory.SLOT_OFFHAND) || s == own || !seen.add(s)) return new Outcome(false, "message.witchsatelier.fluttergram.cannot", "");
            if (!inv.getItem(s).is(LETTERS)) return new Outcome(false, "message.witchsatelier.fluttergram.cannot", "");
        }
        Mailroom.Recipient to = Mailroom.resolve(sp.server, name);
        if (to == null) return new Outcome(false, "message.witchsatelier.fluttergram.unknown", name);
        List<ItemStack> parcels = new ArrayList<>();
        for (int s : slots) parcels.add(inv.getItem(s).split(1));
        inv.setChanged();
        fly(sp, bird, to, parcels);
        return new Outcome(true, "message.witchsatelier.fluttergram.sent", to.name());
    }

    private static void fly(ServerPlayer sp, ItemStack bird, Mailroom.Recipient to, List<ItemStack> parcels) {
        Mailroom.send(sp, to, parcels);
        if (!sp.hasInfiniteMaterials()) bird.shrink(1);
        ServerPlayer target = sp.server.getPlayerList().getPlayer(to.id());
        FluttergramEntity.depart(sp.serverLevel(), sp, target != null && target.level() == sp.level() && target != sp ? target.position() : null);
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1.6f);
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.PARROT_FLY, SoundSource.PLAYERS, 0.8f, 1.4f);
        sp.displayClientMessage(Component.translatable("message.witchsatelier.fluttergram.sent", to.name()), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        if (Awakening.dormant(stack)) return;
        lines.add(Component.translatable("item.witchsatelier.fluttergram.desc").withStyle(ChatFormatting.GRAY));
    }
}
