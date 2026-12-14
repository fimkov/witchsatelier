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
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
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
        hold(h, p, stack, 1, ticks);
    }

    /** Goes on with a use already held: ticks {@code from} to {@code to} of it. */
    private static void hold(GameTestHelper h, ServerPlayer p, ItemStack stack, int from, int to) {
        VaporBubbleItem item = (VaporBubbleItem) stack.getItem();
        int duration = item.getUseDuration(stack, p);
        for (int used = from; used <= to; used++) item.onUseTick(h.getLevel(), p, stack, duration - used);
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

    @GameTest(template = "empty")
    public static void vaporFillsCauldronLevelByLevel(GameTestHelper h) {
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) h.setBlock(x, 0, z, Blocks.STONE);
        h.setBlock(3, 1, 3, Blocks.CAULDRON);
        ServerPlayer p = holder(h, new Vec3(3.5, 2, 3.5));
        p.getInventory().setItem(5, new ItemStack(Items.GLASS_BOTTLE, 2));
        ItemStack stack = new ItemStack(ModItems.VAPOR_BUBBLE.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos at = h.absolutePos(new BlockPos(3, 1, 3));
        int base = VaporBubbleItem.FILL_TICKS + VaporBubbleItem.POUR_TICKS;
        hold(h, p, stack, base);
        var s = h.getLevel().getBlockState(at);
        if (!s.is(Blocks.WATER_CAULDRON) || s.getValue(LayeredCauldronBlock.LEVEL) != 1) h.fail("the first measure should make a water cauldron of one level, got " + s);
        for (int level = 2; level <= 3; level++) {
            hold(h, p, stack, base + VaporBubbleItem.POUR_EVERY * (level - 2) + 1, base + VaporBubbleItem.POUR_EVERY * (level - 1));
            s = h.getLevel().getBlockState(at);
            if (!s.is(Blocks.WATER_CAULDRON) || s.getValue(LayeredCauldronBlock.LEVEL) != level) h.fail("measure " + level + " should raise it to " + level + ", got " + s);
        }
        if (p.getInventory().countItem(Items.POTION) != 0) h.fail("the cauldron comes before the bottles");
        // full: the next measure goes into a bottle, and no water is put on top of it
        hold(h, p, stack, base + VaporBubbleItem.POUR_EVERY * 2 + 1, base + VaporBubbleItem.POUR_EVERY * 3);
        if (p.getInventory().countItem(Items.POTION) != 1) h.fail("once the cauldron is full the stream should fill a bottle");
        if (!h.getLevel().getBlockState(at.above()).isAir()) h.fail("no water should be put on a full cauldron");
        if (stack.getDamageValue() != 4) h.fail("four measures filled something, so four wear, got " + stack.getDamageValue());
        // a lava cauldron is left be
        h.setBlock(3, 1, 3, Blocks.LAVA_CAULDRON);
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        hold(h, p, stack, base);
        if (!h.getLevel().getBlockState(at).is(Blocks.LAVA_CAULDRON) || !h.getLevel().getBlockState(at.above()).isAir())
            h.fail("a lava cauldron should be left as it is");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void vaporFillsFluidContainers(GameTestHelper h) {
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) h.setBlock(x, 0, z, Blocks.STONE);
        h.setBlock(3, 1, 3, Blocks.BARREL);
        BlockPos at = h.absolutePos(new BlockPos(3, 1, 3));
        FluidTank tank = new FluidTank(1000);
        TestTanks.TANKS.put(at, tank);
        try {
            ServerPlayer p = holder(h, new Vec3(3.5, 2, 3.5));
            p.getInventory().setItem(5, new ItemStack(Items.GLASS_BOTTLE, 1));
            ItemStack stack = new ItemStack(ModItems.VAPOR_BUBBLE.get());
            p.setItemInHand(InteractionHand.MAIN_HAND, stack);
            hold(h, p, stack, VaporBubbleItem.FILL_TICKS + VaporBubbleItem.POUR_TICKS + VaporBubbleItem.POUR_EVERY * 4);
            if (tank.getFluidAmount() != 4 * VaporBubbleItem.MEASURE_MB || !tank.getFluid().is(Fluids.WATER))
                h.fail("five measures into a 1000 mB tank: four go in, got " + tank.getFluidAmount() + " mB");
            if (p.getInventory().countItem(Items.POTION) != 1) h.fail("once the tank is full the stream should fill the bottle");
            if (!h.getLevel().getBlockState(at.above()).isAir()) h.fail("no water should be put on a container");
            if (stack.getDamageValue() != 5) h.fail("five measures filled something, got " + stack.getDamageValue() + " wear");
        } finally {
            TestTanks.TANKS.remove(at);
        }
        h.succeed();
    }
}
