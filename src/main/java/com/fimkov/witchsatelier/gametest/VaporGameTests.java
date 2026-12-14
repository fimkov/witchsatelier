package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.item.artifact.VaporBubbleItem;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** The Vapor Bubble's pour: a stream that runs on for as long as the saucers stay tipped. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class VaporGameTests {
    private VaporGameTests() {}

    @SuppressWarnings("removal")
    private static ServerPlayer holder(GameTestHelper h, Vec3 rel) {
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "vapor" + h.getLevel().random.nextInt(1000)), false);
        ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
            @Override
            public boolean isSpectator() { return false; }

            @Override
            public boolean isCreative() { return false; }
        };
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        h.getLevel().getServer().getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(rel);
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, 0, 90);
        p.setXRot(90);
        return p;
    }

    /** Holds the bubble in use, looking straight down, for {@code ticks}, the way the game ticks a use. */
    private static void hold(GameTestHelper h, ServerPlayer p, ItemStack stack, int ticks) {
        VaporBubbleItem item = (VaporBubbleItem) stack.getItem();
        int duration = item.getUseDuration(stack, p);
        for (int used = 1; used <= ticks; used++) item.onUseTick(h.getLevel(), p, stack, duration - used);
    }

    @GameTest(template = "empty")
    public static void vaporPoursOnAndOnWhileTipped(GameTestHelper h) {
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) h.setBlock(x, 0, z, Blocks.STONE);
        ServerPlayer p = holder(h, new Vec3(3.5, 1, 3.5));
        ItemStack stack = new ItemStack(ModItems.VAPOR_BUBBLE.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        int measures = 6;
        hold(h, p, stack, VaporBubbleItem.FILL_TICKS + VaporBubbleItem.POUR_TICKS + VaporBubbleItem.POUR_EVERY * (measures - 1));
        BlockPos at = h.absolutePos(new BlockPos(3, 1, 3));
        if (!h.getLevel().getFluidState(at).isSourceOfType(Fluids.WATER)) h.fail("the stream should leave a water source where it lands");
        // one source where it lands, not a flood: the next one along is at most flowing water
        if (h.getLevel().getFluidState(at.east()).isSource()) h.fail("pouring on should not make more sources around it");
        if (stack.getDamageValue() != measures) h.fail("each measure poured should wear it by one, got " + stack.getDamageValue());
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void vaporFillsBottleAfterBottle(GameTestHelper h) {
        // high above an open drop, out of reach: the stream goes into the bottles she carries
        for (int y = 1; y <= 14; y++) h.setBlock(3, y, 3, Blocks.AIR);
        ServerPlayer p = holder(h, new Vec3(3.5, 9, 3.5));
        ItemStack stack = new ItemStack(ModItems.VAPOR_BUBBLE.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        p.getInventory().setItem(5, new ItemStack(Items.GLASS_BOTTLE, 3));
        hold(h, p, stack, VaporBubbleItem.FILL_TICKS + VaporBubbleItem.POUR_TICKS + VaporBubbleItem.POUR_EVERY);
        int bottles = p.getInventory().countItem(Items.GLASS_BOTTLE), potions = p.getInventory().countItem(Items.POTION);
        if (bottles != 1 || potions != 2) h.fail("two measures should fill two bottles, got " + bottles + " empty and " + potions + " full; worn "
                + stack.getDamageValue() + ", looking at " + p.pick(p.blockInteractionRange(), 0, false).getLocation() + " from " + p.getEyePosition());
        // nothing comes before it is full
        ItemStack fresh = new ItemStack(ModItems.VAPOR_BUBBLE.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, fresh);
        hold(h, p, fresh, VaporBubbleItem.FILL_TICKS - 1);
        if (p.getInventory().countItem(Items.POTION) != 2) h.fail("nothing should pour before the water has gathered");
        h.succeed();
    }
}
