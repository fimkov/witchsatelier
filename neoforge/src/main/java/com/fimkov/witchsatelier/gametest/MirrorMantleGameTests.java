package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.item.attire.Borrowshade;
import com.fimkov.witchsatelier.item.attire.WitchAttireItem;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Mirror Mantle of Borrowshade: mirroring the nearest animal, and the mantle whose Mirror sign was rubbed out. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class MirrorMantleGameTests {
    private MirrorMantleGameTests() {}

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    /** A witch wearing a woken mantle, crouching in the middle of the floor. */
    @SuppressWarnings("removal")
    private static ServerPlayer wearer(GameTestHelper h, boolean struck) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Vec3 at = h.absoluteVec(new Vec3(5.5, 1, 5.5));
        p.moveTo(at.x, at.y, at.z, 0, 0);
        ItemStack cloak = new ItemStack(ModItems.MIRROR_MANTLE.get());
        if (struck) Borrowshade.strike(cloak);
        p.setItemSlot(EquipmentSlot.CHEST, cloak);
        crouch(p, true);
        return p;
    }

    private static void crouch(ServerPlayer p, boolean down) {
        p.setShiftKeyDown(down);
        p.setPose(down ? Pose.CROUCHING : Pose.STANDING);
    }

    private static void still(ServerPlayer p, int ticks) {
        for (int i = 0; i < ticks; i++) Borrowshade.tick(p, p.getItemBySlot(EquipmentSlot.CHEST));
    }

    private static Mob animal(GameTestHelper h, EntityType<? extends Mob> type, double x, double z) {
        Mob m = h.spawn(type, new Vec3(x, 1, z));
        m.setNoAi(true);
        return m;
    }

    @GameTest(template = "empty")
    public static void theMantleMirrorsTheNearestAnimal(GameTestHelper h) {
        floor(h);
        animal(h, EntityType.COW, 9.5, 9.5);
        animal(h, EntityType.SHEEP, 7.5, 5.5);
        animal(h, EntityType.PIG, 1.5, 1.5);
        ServerPlayer p = wearer(h, false);
        still(p, Borrowshade.SETTLE - 2);
        if (Borrowshade.veiled(p)) h.fail("the veil should wait until she has kept still a moment");
        still(p, 4);
        if (Borrowshade.kind(p) != Borrowshade.MIMIC) h.fail("crouching still near animals, she should take on one's look");
        if (Borrowshade.mirrored(p) != EntityType.SHEEP) h.fail("the nearest animal is the sheep, she looks like " + Borrowshade.mirrored(p));
        if (p.hasEffect(MobEffects.INVISIBILITY)) h.fail("a mirrored look is seen, not hidden");
        if (!WitchAttireItem.hidden(p)) h.fail("creatures should lose interest in her");
        still(p, 40);
        if (Borrowshade.mirrored(p) != EntityType.SHEEP) h.fail("keeping still, she should stay the same animal");
        Borrowshade.clear(p);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void withNoAnimalNearNothingHappens(GameTestHelper h) {
        floor(h);
        ServerPlayer p = wearer(h, false);
        // a cow too far off counts for nothing
        Mob far = h.spawn(EntityType.COW, new Vec3(5.5, 1, 5.5));
        far.setNoAi(true);
        far.teleportTo(p.getX() + Borrowshade.REACH + 4, p.getY(), p.getZ());
        still(p, 60);
        if (Borrowshade.veiled(p)) h.fail("with no animal near, the mantle should do nothing, it made " + Borrowshade.kind(p));
        if (p.hasEffect(MobEffects.INVISIBILITY)) h.fail("the mantle with its Mirror should not hide her in shade");
        if (WitchAttireItem.hidden(p)) h.fail("unveiled, creatures should still see her");
        Borrowshade.clear(p);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void movingOrStandingBreaksTheIllusion(GameTestHelper h) {
        floor(h);
        animal(h, EntityType.COW, 7.5, 5.5);
        ServerPlayer p = wearer(h, false);
        still(p, Borrowshade.SETTLE + 2);
        if (Borrowshade.mirrored(p) != EntityType.COW) h.fail("she should look like the cow");
        p.teleportTo(p.getX() + 0.6, p.getY(), p.getZ());
        still(p, 1);
        if (Borrowshade.veiled(p)) h.fail("moving should break the illusion");
        still(p, Borrowshade.SETTLE + 2);
        if (Borrowshade.mirrored(p) != EntityType.COW) h.fail("keeping still again, she should look like the cow again");
        crouch(p, false);
        still(p, 1);
        if (Borrowshade.veiled(p)) h.fail("standing up should break the illusion");
        crouch(p, true);
        still(p, Borrowshade.SETTLE + 2);
        Borrowshade.disturb(p);
        if (Borrowshade.veiled(p)) h.fail("a blow or a hurt should break the illusion");
        still(p, Borrowshade.SETTLE + 2);
        if (Borrowshade.veiled(p)) h.fail("after a hurt, she should have to keep still longer before it settles");
        Borrowshade.clear(p);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void aMantleRubbedOfItsMirrorTurnsHerToShadow(GameTestHelper h) {
        floor(h);
        animal(h, EntityType.SHEEP, 6.5, 5.5);
        @SuppressWarnings("removal")
        ServerPlayer rubber = h.makeMockServerPlayerInLevel();
        rubber.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.RAG.get()));
        rubber.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.MIRROR_MANTLE.get()));
        if (!Borrowshade.rub(rubber, InteractionHand.MAIN_HAND, Borrowshade.RUB_TICKS - 1)) h.fail("a rag should rub at a mantle in the other hand");
        if (Borrowshade.struck(rubber.getOffhandItem())) h.fail("the Mirror sign should take some rubbing");
        Borrowshade.rub(rubber, InteractionHand.MAIN_HAND, Borrowshade.RUB_TICKS);
        if (!Borrowshade.struck(rubber.getOffhandItem())) h.fail("rubbed long enough, the Mirror sign should be gone");
        if (Borrowshade.rub(rubber, InteractionHand.MAIN_HAND, 1)) h.fail("a mantle without its Mirror has nothing left to rub");

        ServerPlayer p = wearer(h, false);
        p.setItemSlot(EquipmentSlot.CHEST, rubber.getOffhandItem().copy());
        still(p, Borrowshade.SETTLE + 1);
        if (Borrowshade.kind(p) != Borrowshade.SHADE) h.fail("without its Mirror the mantle should gather the shade, not a look: " + Borrowshade.kind(p));
        if (Borrowshade.mirrored(p) != null) h.fail("without its Mirror, nothing should be mirrored");
        if (!WitchAttireItem.hidden(p)) h.fail("in the shade, creatures should lose her");
        still(p, Borrowshade.FADE + 1);
        if (p.hasEffect(MobEffects.INVISIBILITY)) h.fail("a shadow is a dark shape, not unseen: she should not be made invisible");
        if (Borrowshade.kind(p) != Borrowshade.SHADE) h.fail("keeping still, she should stay a shadow");
        crouch(p, false);
        still(p, 1);
        if (Borrowshade.veiled(p)) h.fail("standing up, she should step out of the shade at once");
        Borrowshade.clear(p);
        h.succeed();
    }
}
