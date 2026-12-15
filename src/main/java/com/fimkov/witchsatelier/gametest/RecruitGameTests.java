package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.BrimhatEntity;
import com.fimkov.witchsatelier.entity.Recruitment;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModEntities;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** A Brimhat's asking: it never kills, it catches at half health, a no twice frees her, a yes binds its hat on her. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class RecruitGameTests {
    private RecruitGameTests() {}

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    @SuppressWarnings("removal")
    private static ServerPlayer witchAt(GameTestHelper h, double x, double z) {
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "test-witch"), false);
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
        Vec3 at = h.absoluteVec(new Vec3(x, 1, z));
        p.moveTo(at.x, at.y, at.z, 0, 0);
        try {
            java.lang.reflect.Field f = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            f.setAccessible(true);
            f.setInt(p, 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return p;
    }

    private static BrimhatEntity brimhat(GameTestHelper h, int x, int z) {
        return h.spawnWithNoFreeWill(ModEntities.BRIMHAT.get(), new BlockPos(x, 1, z));
    }

    private static void leave(GameTestHelper h, ServerPlayer p) {
        h.getLevel().getServer().getPlayerList().remove(p);
    }

    /**
     * A Brimhat's blow never takes her below a heart; at half health, once the fight has gone on a while, it catches her:
     * held, unharmed, the Brimhat held with her. A fight only just begun does not catch her yet.
     */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "recruit")
    public static void aBrimhatCatchesAtHalfHealthAndNeverKills(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 2.5, 5.5);
        ServerPlayer fresh = witchAt(h, 8.5, 5.5);
        BrimhatEntity b = brimhat(h, 2, 9);
        BrimhatEntity b2 = brimhat(h, 8, 9);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    Recruitment.noteFight(witch, b, Recruitment.CATCH_DELAY + 20);
                    witch.hurt(h.getLevel().damageSources().mobAttack(b), 40);
                    if (!witch.isAlive() || witch.getHealth() < Recruitment.KEEP_HEALTH - 0.01f)
                        h.fail("a Brimhat's blow should leave a heart, health " + witch.getHealth());
                    fresh.hurt(h.getLevel().damageSources().mobAttack(b2), 12);
                    if (Math.abs(fresh.getHealth() - 8) > 0.01f) h.fail("a blow above the heart should do its harm, health " + fresh.getHealth());
                })
                .thenExecuteAfter(3, () -> {
                    if (!Recruitment.held(witch)) h.fail("at half health, well into the fight, the Brimhat should catch her");
                    if (!Recruitment.asking(b) || !b.isNoAi()) h.fail("the Brimhat should be held asking");
                    if (Recruitment.stageOf(witch) != Recruitment.ASK) h.fail("it should ask first");
                    float before = witch.getHealth();
                    witch.hurt(h.getLevel().damageSources().generic(), 100);
                    if (Math.abs(witch.getHealth() - before) > 0.01f || !witch.isAlive()) h.fail("nothing should harm her while held");
                    if (Recruitment.held(fresh)) h.fail("a fight only just begun should not catch her yet");
                    leave(h, witch);
                    leave(h, fresh);
                })
                .thenSucceed();
    }

    /** No, and it asks again; no again, and it says she is not ready and goes: she is free and not asked again for a day. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "recruit")
    public static void refusingTwiceFreesHerAndCoolsDown(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 2.5);
        BrimhatEntity b = brimhat(h, 5, 8);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    if (!Recruitment.begin(witch, b)) h.fail("the scene should begin");
                    Recruitment.answer(witch, false);
                    if (Recruitment.stageOf(witch) != Recruitment.ASK_AGAIN) h.fail("a first no should be asked again");
                    Recruitment.answer(witch, false);
                    if (Recruitment.stageOf(witch) != Recruitment.REFUSED) h.fail("a second no should be the end of it");
                    Recruitment.answer(witch, true);
                    if (Recruitment.stageOf(witch) != Recruitment.REFUSED) h.fail("a yes after the second no should not count");
                })
                .thenExecuteAfter(Recruitment.REFUSE_TICKS + 3, () -> {
                    if (Recruitment.held(witch)) h.fail("she should be free after the refusal");
                    if (b.isAlive() && !b.isRemoved()) h.fail("the Brimhat should go back into the dark");
                    if (!Recruitment.coolingDown(witch) || Recruitment.catchable(witch)) h.fail("no Brimhat should ask her again for a day");
                    if (BrimhatEntity.wearsBrimhatHat(witch)) h.fail("a refusal should give no hat");
                    leave(h, witch);
                })
                .thenSucceed();
    }

    /** A yes: her own hat to her bag, the Brimhat's Hat bound on her head, a forbidden curse page and blood ink. */
    @GameTest(template = "empty", timeoutTicks = 360, batch = "recruit")
    public static void aYesBindsTheHatAndGivesTheMeansToDraw(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 2.5);
        BrimhatEntity b = brimhat(h, 5, 8);
        b.setLook(1);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    witch.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.WITCH_HAT.get()));
                    if (!Recruitment.begin(witch, b)) h.fail("the scene should begin");
                    Recruitment.answer(witch, true);
                    if (Recruitment.stageOf(witch) != Recruitment.BINDING) h.fail("a yes should start the binding");
                })
                .thenExecuteAfter(Recruitment.BIND_END + 3, () -> {
                    if (Recruitment.held(witch)) h.fail("she should be free after the binding");
                    ItemStack head = witch.getItemBySlot(EquipmentSlot.HEAD);
                    if (!head.is(ModItems.BRIMHAT_HAT.get())) h.fail("she should wear the Brimhat's Hat, not " + head);
                    if (!EnchantmentHelper.has(head, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)) h.fail("the hat should be bound");
                    if (!BrimhatEntity.wearsBrimhatHat(witch)) h.fail("she should pass as one of them");
                    if (com.fimkov.witchsatelier.item.attire.WitchAttireItem.brimTrim(head) != 1)
                        h.fail("her hat should have the trim of the Brimhat who caught her, not " + com.fimkov.witchsatelier.item.attire.WitchAttireItem.brimTrim(head));
                    var inv = witch.getInventory();
                    boolean oldHat = false, page = false, ink = false;
                    for (int i = 0; i < inv.getContainerSize(); i++) {
                        ItemStack s = inv.getItem(i);
                        if (s.is(ModItems.WITCH_HAT.get())) oldHat = true;
                        if (s.is(ModItems.BLOOD_INK.get())) ink = true;
                        List<String> names = s.get(ModComponents.GRIMOIRE_ENTRIES.get());
                        if (s.is(ModItems.TORN_PAGE.get()) && names != null && !names.isEmpty()
                                && GlyphLibrary.FORBIDDEN.contains(GlyphLibrary.byName(names.get(0)))) page = true;
                    }
                    if (!oldHat) h.fail("her own hat should be in her bag");
                    if (!page) h.fail("she should have a forbidden page");
                    if (!ink) h.fail("she should have blood ink");
                    leave(h, witch);
                })
                .thenSucceed();
    }

    /** Each Brimhat is one of three looks, picked at spawn: different from one Brimhat to the next, kept in the save. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "recruit")
    public static void aBrimhatsLookDiffersAndIsKept(GameTestHelper h) {
        var l = h.getLevel();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int i = 0; i < 40; i++) {
            BrimhatEntity b = ModEntities.BRIMHAT.get().create(l);
            if (b == null) throw new IllegalStateException("no brimhat");
            BlockPos at = h.absolutePos(new BlockPos(1, 1, 1));
            b.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            b.finalizeSpawn(l, l.getCurrentDifficultyAt(at), net.minecraft.world.entity.MobSpawnType.NATURAL, null);
            seen.add(b.look());
            b.discard();
        }
        if (seen.size() != BrimhatEntity.LOOKS) h.fail("forty spawns should show every look, saw " + seen);
        for (int look = 0; look < BrimhatEntity.LOOKS; look++) {
            BrimhatEntity b = ModEntities.BRIMHAT.get().create(l);
            if (b == null) throw new IllegalStateException("no brimhat");
            b.setLook(look);
            net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
            b.saveWithoutId(tag);
            BrimhatEntity back = ModEntities.BRIMHAT.get().create(l);
            if (back == null) throw new IllegalStateException("no brimhat");
            back.load(tag);
            if (back.look() != look) h.fail("look " + look + " should come back from the save, came " + back.look());
            b.discard();
            back.discard();
        }
        h.succeed();
    }

    /** The given hat cannot be taken off: not from the armour slot, not by putting on another hat from the hand. */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "recruit")
    public static void theBoundHatStaysOn(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 5.5);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    witch.setItemSlot(EquipmentSlot.HEAD, Recruitment.boundHat(h.getLevel()));
                    // the head slot of the inventory screen
                    var slot = witch.inventoryMenu.getSlot(5);
                    if (!slot.getItem().is(ModItems.BRIMHAT_HAT.get())) h.fail("slot 5 should be the head");
                    if (slot.mayPickup(witch)) h.fail("the bound hat should not come out of its slot");
                    witch.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WITCH_HAT.get()));
                    witch.getMainHandItem().use(h.getLevel(), witch, InteractionHand.MAIN_HAND);
                    if (!witch.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.BRIMHAT_HAT.get())) h.fail("another hat should not swap it off");
                    leave(h, witch);
                })
                .thenSucceed();
    }

    /** She leaves the game during the scene: it is over, the Brimhat let go. */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "recruit")
    public static void leavingTheGameEndsTheScene(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 2.5);
        BrimhatEntity b = brimhat(h, 5, 8);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    if (!Recruitment.begin(witch, b)) h.fail("the scene should begin");
                    leave(h, witch);
                    if (Recruitment.held(witch)) h.fail("a witch who leaves should be free");
                    if (Recruitment.asking(b)) h.fail("the Brimhat should be let go");
                })
                .thenSucceed();
    }

    /** One who wears the hat is one of them: no Brimhat catches her, and its harm is not held back for her. */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "recruit")
    public static void aWearerOfTheHatIsNotCaught(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 2.5);
        BrimhatEntity b = brimhat(h, 5, 8);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    witch.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.BRIMHAT_HAT.get()));
                    if (Recruitment.catchable(witch)) h.fail("a wearer of the hat should not be caught");
                    Recruitment.noteFight(witch, b, Recruitment.CATCH_DELAY + 20);
                    witch.hurt(h.getLevel().damageSources().mobAttack(b), 12);
                })
                .thenExecuteAfter(3, () -> {
                    if (Recruitment.held(witch)) h.fail("a wearer of the hat should not be caught");
                    leave(h, witch);
                })
                .thenSucceed();
    }
}
