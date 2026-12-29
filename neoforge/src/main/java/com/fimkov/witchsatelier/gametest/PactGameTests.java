package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.PetrifiedBlock;
import com.fimkov.witchsatelier.block.StatueBlock;
import com.fimkov.witchsatelier.entity.Forgetting;
import com.fimkov.witchsatelier.entity.KnightBinding;
import com.fimkov.witchsatelier.entity.KnightMoralisEntity;
import com.fimkov.witchsatelier.entity.RiteSession;
import com.fimkov.witchsatelier.entity.MemoryFog;
import com.fimkov.witchsatelier.entity.Taboo;
import com.fimkov.witchsatelier.entity.Witnesses;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.storage.GlyphLevelData;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.GlyphFrame;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import com.fimkov.witchsatelier.platform.event.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Pact: talebearers and the Seal of Obliviation, Sinsinger's Talons, the knights' rite of forgetting and its fog,
 * and statues that only blood ink can wake.
 */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class PactGameTests {
    private PactGameTests() {}

    private static SurfacePlane floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        return SurfacePlane.of(h.absolutePos(new BlockPos(5, 0, 5)), Direction.UP);
    }

    private static Pt centre(GameTestHelper h, SurfacePlane plane) {
        return plane.toUV(h.absoluteVec(new Vec3(5.5, 1, 5.5)));
    }

    @SuppressWarnings("removal")
    private static ServerPlayer survivor(GameTestHelper h) {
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
        return p;
    }

    private static ServerPlayer witchAt(GameTestHelper h, double x, double z) {
        ServerPlayer p = survivor(h);
        Vec3 at = h.absoluteVec(new Vec3(x, 1, z));
        p.moveTo(at.x, at.y, at.z, 0, 0);
        return p;
    }

    private static void facing(Villager v, ServerPlayer p) {
        v.lookAt(EntityAnchorArgument.Anchor.EYES, p.getEyePosition());
        v.setYBodyRot(v.getYHeadRot());
    }

    private static List<InkStroke> draw(GameTestHelper h, SurfacePlane plane, String recipe, double radius, InkType ink) {
        Pt c = centre(h, plane);
        var page = GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(11), false, InkType.CONJURING);
        double k = radius / GlyphLibrary.OUTER_RADIUS;
        List<double[]> strokes = new ArrayList<>();
        for (var s : page.strokes()) {
            float[] f = s.pts();
            double[] d = new double[f.length];
            for (int i = 0; i + 1 < f.length; i += 2) {
                d[i] = c.x() + f[i] * k;
                d[i + 1] = c.y() + f[i + 1] * k;
            }
            strokes.add(d);
        }
        return GlyphService.inscribe(h.getLevel(), plane, strokes, ink, null);
    }

    private static ActiveSpell spellOn(GameTestHelper h, SurfacePlane plane) {
        Vec3 mid = h.absoluteVec(new Vec3(5.5, 1, 5.5));
        return GlyphService.activeSpells(h.getLevel()).stream()
                .filter(s -> plane.equals(s.plane) && s.program.origin().distanceTo(mid) < 3).findFirst().orElse(null);
    }

    @GameTest(template = "empty")
    public static void theSealOfObliviationHasAGlyphOfItsOwn(GameTestHelper h) {
        var seal = GlyphLibrary.byName("seal_of_obliviation");
        if (seal == null) h.fail("the seal should be in the library");
        if (!GlyphLibrary.FORBIDDEN_BOOK.entries().contains("seal_of_obliviation")) h.fail("the black-bound book should show the seal");
        List<GlyphLibrary.Recipe> all = new ArrayList<>(GlyphLibrary.ALL);
        all.addAll(GlyphLibrary.FORBIDDEN);
        for (int seed = 1; seed <= 6; seed++) {
            var page = GlyphLibrary.draw(seal, RandomSource.create(seed), false, InkType.CONJURING);
            var r = GlyphAnalyzer.analyze(PageService.pointsOf(page), PageService.PAGE_INK);
            if (!GlyphLibrary.readsAs(seal, r)) h.fail("the seal should read as itself (seed " + seed + "): " + r.describe());
            for (var other : all) {
                if (other != seal && GlyphLibrary.readsAs(other, r)) h.fail("the seal also reads as " + other.name());
            }
            var program = SpellCompiler.compile(r, GlyphFrame.facing(new Vec3(0, 1, 0)), Vec3.ZERO, 1, 1, 1, 0);
            if (program.form() != SpellProgram.Form.OBLIVION) h.fail("the seal should work as obliviation: " + program.summary());
        }
        for (String name : List.of("night_eye", "veil_of_unseeing")) {
            var page = GlyphLibrary.draw(GlyphLibrary.byName(name), RandomSource.create(5), false, InkType.CONJURING);
            var r = GlyphAnalyzer.analyze(PageService.pointsOf(page), PageService.PAGE_INK);
            var program = SpellCompiler.compile(r, GlyphFrame.facing(new Vec3(0, 1, 0)), Vec3.ZERO, 1, 1, 1, 0);
            if (program.form() == SpellProgram.Form.OBLIVION) h.fail(name + " must not erase minds");
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = "pact_bell")
    public static void aWitnessRunsForTheBellAndTheVillageHears(GameTestHelper h) {
        floor(h);
        BlockPos bell = new BlockPos(5, 1, 9);
        h.setBlock(bell, Blocks.BELL);
        ServerPlayer witch = witchAt(h, 5.5, 0.5);
        Villager witness = h.spawn(EntityType.VILLAGER, new BlockPos(5, 1, 3));
        Villager neighbour = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(2, 1, 9));
        int[] before = new int[1];
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    facing(witness, witch);
                    neighbour.setYRot(0);
                    neighbour.setYHeadRot(0);
                    neighbour.setYBodyRot(0);
                    before[0] = Taboo.of(witch);
                    if (Witnesses.saw(witch) != 1) h.fail("only the witness should see the drawing");
                    if (!witch.getUUID().equals(Witnesses.talebearerAbout(witness))) h.fail("the witness should carry the tale");
                    if (Witnesses.talebearerAbout(neighbour) != null) h.fail("the neighbour saw nothing");
                    if (Taboo.of(witch) != before[0] + Witnesses.TABOO) h.fail("the sighting itself should count");
                })
                .thenWaitUntil(() -> {
                    if (Taboo.of(witch) != before[0] + Witnesses.TABOO + Witnesses.BELL)
                        h.fail("the witness should ring the bell, debt " + Taboo.of(witch) + " vs " + before[0]);
                })
                .thenExecute(() -> {
                    if (!(h.getLevel().getBlockEntity(h.absolutePos(bell)) instanceof BellBlockEntity b) || !b.shaking) h.fail("the bell should ring");
                    if (Witnesses.talebearerAbout(witness) != null) h.fail("the tale is told");
                    if (neighbour.getGossips().getReputation(witch.getUUID(), t -> true) >= 0) h.fail("the whole village should hear");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "pact_seal")
    public static void aSealOnTheGroundErasesTheWitness(GameTestHelper h) {
        SurfacePlane plane = floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 0.5);
        Villager witness = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(5, 1, 5));
        int[] before = new int[1];
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    facing(witness, witch);
                    before[0] = Taboo.of(witch);
                    if (Witnesses.saw(witch) != 1) h.fail("the villager should see it");
                    if (Witnesses.talebearerAbout(witness) == null) h.fail("the witness should carry the tale");
                    if (witness.getGossips().getReputation(witch.getUUID(), t -> true) >= 0) h.fail("the witness should think worse of the witch");
                    draw(h, plane, "seal_of_obliviation", 1.4, InkType.LASTING);
                })
                .thenWaitUntil(() -> { if (Witnesses.talebearerAbout(witness) != null) h.fail("the seal should take the tale"); })
                .thenExecute(() -> {
                    ActiveSpell s = spellOn(h, plane);
                    if (s == null || s.program.form() != SpellProgram.Form.OBLIVION) h.fail("the seal should be working");
                    if (Taboo.of(witch) != before[0]) h.fail("a sighting no one remembers is not counted, debt " + Taboo.of(witch));
                    if (witness.getGossips().getReputation(witch.getUUID(), t -> true) < 0) h.fail("the bad word should be taken back");
                    if (witness.getBrain().hasMemoryValue(MemoryModuleType.HURT_BY_ENTITY)) h.fail("the fright should be gone");
                    if (!witness.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) h.fail("the witness should doze off");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "pact_palm")
    public static void aSealInThePalmErasesTheCreatureInSight(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 1.5);
        Villager witness = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(5, 1, 5));
        Villager bystander = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(9, 1, 5));
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    facing(witness, witch);
                    facing(bystander, witch);
                    if (Witnesses.saw(witch) != 2) h.fail("both villagers should see it");
                    var page = GlyphLibrary.draw(GlyphLibrary.byName("seal_of_obliviation"), RandomSource.create(3), false, InkType.CONJURING);
                    var r = GlyphAnalyzer.analyze(PageService.pointsOf(page), PageService.PAGE_INK);
                    Vec3 look = witch.getLookAngle();
                    var program = SpellCompiler.compile(r, GlyphFrame.facing(look), witch.getEyePosition().add(look.scale(0.9)),
                            PageKind.PAPER.scale, 1, 1, 0);
                    GlyphService.startSpell(h.getLevel(), null, program, witch, true);
                })
                .thenWaitUntil(() -> { if (Witnesses.talebearerAbout(witness) != null) h.fail("the witness in sight should forget"); })
                .thenExecute(() -> {
                    if (Witnesses.talebearerAbout(bystander) == null) h.fail("the villager off to the side should still remember");
                    if (Taboo.of(witch) != Witnesses.TABOO) h.fail("one witness still remembers, so the sighting still counts");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "pact_silenced")
    public static void killingAWitnessIsCountedHeavily(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 0.5);
        Villager witness = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(5, 1, 5));
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    facing(witness, witch);
                    Witnesses.saw(witch);
                    int before = Taboo.of(witch);
                    witness.hurt(h.getLevel().damageSources().playerAttack(witch), 1000);
                    if (witness.isAlive()) h.fail("the witness should be dead");
                    if (Taboo.of(witch) != before + Witnesses.SILENCED) h.fail("the order always learns of a silenced witness");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 800, batch = "pact_talons")
    public static void sinsingersTalonsTakeTheWitchAlive(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 5.5);
        witch.getInventory().add(new ItemStack(Items.DIAMOND, 3));
        KnightMoralisEntity knight = h.spawn(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(5, 1, 3));
        knight.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.CAPTURE_PENNANT.get()));
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    Taboo.add(witch, 60);
                    witch.getPersistentData().putLong(Taboo.HUNT, 7);
                    knight.hunt(witch, 7);
                    witch.setHealth(9);
                    witch.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 400, 4));
                })
                .thenWaitUntil(() -> {
                    if (!knight.getOffhandItem().has(DataComponents.DYED_COLOR)) h.fail("the pennant should turn black before the lunge");
                })
                .thenWaitUntil(() -> { if (!RiteSession.inRite(witch)) h.fail("the talons should take her into the rite"); })
                .thenWaitUntil(() -> { if (Taboo.huntOf(witch) != 0) h.fail("the talons should end the hunt"); })
                .thenExecute(() -> {
                    if (!witch.isAlive()) h.fail("the witch should be taken alive");
                    if (Taboo.of(witch) != 0) h.fail("the talons end in the rite of forgetting, which clears the debt, got " + Taboo.of(witch));
                    if (!witch.hasEffect(MobEffects.WEAKNESS) || !witch.hasEffect(MobEffects.CONFUSION)) h.fail("the erasure should leave the witch dazed");
                    if (!MemoryFog.active(witch)) h.fail("the erasure should leave the fog");
                    if (witch.getInventory().countItem(Items.DIAMOND) != 3) h.fail("nothing carried should be lost");
                    if (knight.getTarget() != null) h.fail("the knight should be done");
                })
                .thenWaitUntil(() -> {
                    if (knight.isAlive() && knight.getOffhandItem().has(DataComponents.DYED_COLOR)) h.fail("the pennant should go back to silver");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 40, batch = "pact_talons_rule")
    public static void theTalonsWaitForABoundAndWornDownWitch(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 5.5);
        KnightMoralisEntity knight = h.spawnWithNoFreeWill(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(5, 1, 3));
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    Taboo.add(witch, 60);
                    witch.getPersistentData().putLong(Taboo.HUNT, 7);
                    knight.hunt(witch, 7);
                    witch.setHealth(9);
                    if (knight.mayTakeAlive(witch)) h.fail("a witch who is not bound should not be taken");
                    witch.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 400, 4));
                    if (!knight.mayTakeAlive(witch)) h.fail("a bound, worn-down witch should be taken alive");
                    witch.setHealth(witch.getMaxHealth());
                    if (knight.mayTakeAlive(witch)) h.fail("a witch still on her feet should not be taken");
                    witch.setHealth(9);
                    witch.getPersistentData().putLong(Taboo.HUNT, 8);
                    if (knight.mayTakeAlive(witch)) h.fail("only the knights of this hunt take her");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void knightsComeTwoToFourAtATime(GameTestHelper h) {
        if (Taboo.knightsFor(Taboo.HUNTED) != 2) h.fail("a fresh hunt should send two knights");
        if (Taboo.knightsFor(Taboo.HUNTED * 2) != 3) h.fail("twice the debt should send three knights");
        if (Taboo.knightsFor(Taboo.HUNTED * 3) != 4) h.fail("three times the debt should send four knights");
        if (Taboo.knightsFor(Taboo.MAX) != 4) h.fail("never more than four knights");
        h.succeed();
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    @GameTest(template = "empty", batch = "pact_knight_gear")
    public static void knightsMatchTheQuarrysGear(GameTestHelper h) {
        floor(h);
        if (KnightMoralisEntity.gearScore(0, 0, 1) != 0) h.fail("nothing at all should score 0");
        if (!near(KnightMoralisEntity.gearScore(20, 12, 10), 1)) h.fail("full netherite and a strong weapon should score 1");
        double iron = KnightMoralisEntity.gearScore(15, 0, 6), netherite = KnightMoralisEntity.gearScore(20, 12, 8);
        if (!(0 < iron && iron < netherite && netherite < 1)) h.fail("better gear should score higher: iron " + iron + ", netherite " + netherite);

        KnightMoralisEntity knight = h.spawnWithNoFreeWill(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(5, 1, 3));
        if (!near(knight.getMaxHealth(), KnightMoralisEntity.BASE_HEALTH)) h.fail("an unfitted knight should have the base health");

        knight.fitTo(0);
        if (!near(knight.getMaxHealth(), KnightMoralisEntity.FLOOR_HEALTH) || !near(knight.getHealth(), knight.getMaxHealth()))
            h.fail("against a beginner the knight should be weaker, at full health: " + knight.getHealth() + "/" + knight.getMaxHealth());
        if (!near(knight.getAttributeBaseValue(Attributes.ARMOR) + knight.getAttribute(Attributes.ARMOR).getModifier(KnightMoralisEntity.GEAR_FIT).amount(),
                KnightMoralisEntity.FLOOR_ARMOR)) h.fail("against a beginner the knight should wear less armour");
        if (!near(knight.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(KnightMoralisEntity.GEAR_FIT).amount(),
                KnightMoralisEntity.FLOOR_DAMAGE - KnightMoralisEntity.BASE_DAMAGE)) h.fail("against a beginner the knight should hit softer");

        knight.fitTo(KnightMoralisEntity.GEAR_PIVOT);
        if (!near(knight.getMaxHealth(), KnightMoralisEntity.BASE_HEALTH)) h.fail("middling gear should meet the base knight");

        knight.fitTo(1);
        if (!near(knight.getMaxHealth(), KnightMoralisEntity.BASE_HEALTH + KnightMoralisEntity.BONUS_HEALTH) || !near(knight.getHealth(), knight.getMaxHealth()))
            h.fail("against full gear the knight should be at its strongest: " + knight.getMaxHealth());
        if (knight.getAttribute(Attributes.MAX_HEALTH).getModifiers().size() != 1) h.fail("fitting again should replace, not stack");
        if (!near(knight.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(KnightMoralisEntity.GEAR_FIT).amount(), KnightMoralisEntity.BONUS_DAMAGE))
            h.fail("against full gear the knight should hit harder");

        ServerPlayer bare = witchAt(h, 5.5, 5.5);
        knight.fitTo(bare);
        if (!(knight.getMaxHealth() < KnightMoralisEntity.BASE_HEALTH)) h.fail("a witch with nothing should face a weaker knight");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "pact_knight_bind")
    public static void aWitchHeldByTheKnightsCannotEatOrDrink(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 5.5);
        witch.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
        KnightBinding.hold(witch, 40);
        if (!KnightBinding.isBound(witch)) h.fail("the witch should be held");
        witch.startUsingItem(InteractionHand.MAIN_HAND);
        if (witch.isUsingItem()) h.fail("a held witch should not eat");
        witch.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.POTION));
        witch.startUsingItem(InteractionHand.MAIN_HAND);
        if (witch.isUsingItem()) h.fail("a held witch should not drink");
        witch.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        witch.startUsingItem(InteractionHand.MAIN_HAND);
        if (!witch.isUsingItem()) h.fail("a held witch may still raise a shield");
        witch.stopUsingItem();

        KnightBinding.release(witch);
        if (KnightBinding.isBound(witch)) h.fail("the hold should lift");
        witch.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
        witch.startUsingItem(InteractionHand.MAIN_HAND);
        if (!witch.isUsingItem()) h.fail("once let go the witch should eat again");
        witch.stopUsingItem();

        KnightBinding.hold(witch, 1);
        h.runAfterDelay(3, () -> {
            if (KnightBinding.isBound(witch)) h.fail("the hold should lift by itself once the binding stops refreshing it");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "pact_knight_xp")
    public static void knightsGiveAFairButCappedReward(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 5.5);
        KnightMoralisEntity knight = h.spawnWithNoFreeWill(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(5, 1, 3));
        knight.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.PALM_QUIRE.get()));
        knight.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.CAPTURE_PENNANT.get()));
        for (int i = 0; i < 32; i++) {
            int xp = knight.getExperienceReward(h.getLevel(), witch);
            if (xp > KnightMoralisEntity.MAX_XP || xp < KnightMoralisEntity.MIN_XP) h.fail("a knight should leave a fair reward, got " + xp);
        }
        var drop = NeoForge.EVENT_BUS.post(new LivingExperienceDropEvent(knight, witch, 50));
        if (drop.getDroppedExperience() > KnightMoralisEntity.MAX_XP) h.fail("no other source should add experience to a knight, got " + drop.getDroppedExperience());
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void aKnightDigsOutABurrowAndPutsTheStoneBack(GameTestHelper h) {
        floor(h);
        // a one-high burrow: stone all round the witch, lying in a crawl space
        for (int x = 3; x <= 9; x++) for (int y = 1; y <= 3; y++) for (int z = 3; z <= 7; z++) h.setBlock(x, y, z, Blocks.STONE);
        h.setBlock(8, 1, 5, Blocks.AIR);
        ServerPlayer witch = witchAt(h, 8.5, 5.5);
        KnightMoralisEntity knight = h.spawnWithNoFreeWill(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(1, 1, 5));
        BlockPos wall = new BlockPos(4, 1, 5);
        knight.digTowards(witch);
        if (!h.getBlockState(wall).isAir()) h.fail("the knight should break its way towards the burrow");
        if (knight.brokenCount() == 0) h.fail("the knight should remember what it broke");
        knight.discard();
        if (!h.getBlockState(wall).is(Blocks.STONE)) h.fail("the stone should be put back when the knight is gone");
        h.succeed();
    }

    private static List<double[]> integration(Pt c) {
        return new GlyphSketch(c, 1.2).ring(0, 362).sigil(Sigil.EARTH, 0.8)
                .signs(SignType.CRUSH, 4, Orientation.INWARD, 0.45, 45).strokes;
    }

    private static final BlockPos STATUE = new BlockPos(7, 1, 5), PLANK = new BlockPos(2, 1, 5);

    private static void statueAndStone(GameTestHelper h) {
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, STATUE);
        if (!StatueBlock.petrify(h.getLevel(), pig)) h.fail("the pig should turn to stone");
        h.setBlock(PLANK, Blocks.OAK_PLANKS);
        if (!PetrifiedBlock.petrify(h.getLevel(), h.absolutePos(PLANK))) h.fail("the plank should turn to stone");
    }

    /** Draws Integration once, and again if the last one came to nothing (blood ink misfires). */
    private static void integrate(GameTestHelper h, SurfacePlane plane, InkType ink, List<InkStroke> drawn, long[] at) {
        if (!drawn.isEmpty() && h.getTick() - at[0] < 10) return;
        if (!drawn.isEmpty()) GlyphService.eraseStrokes(h.getLevel(), drawn.stream().map(InkStroke::id).toList());
        drawn.clear();
        drawn.addAll(GlyphService.inscribe(h.getLevel(), plane, integration(centre(h, plane)), ink, null));
        at[0] = h.getTick();
    }

    @GameTest(template = "empty", timeoutTicks = 300, batch = "pact_stir")
    public static void integrationInOrdinaryInkOnlyHalfWakesAStatue(GameTestHelper h) {
        SurfacePlane plane = floor(h);
        statueAndStone(h);
        List<InkStroke> drawn = new ArrayList<>();
        long[] at = new long[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (h.getBlockState(PLANK).is(Blocks.OAK_PLANKS)) return;
                    integrate(h, plane, InkType.CONJURING, drawn, at);
                    h.fail("waiting for Integration to give the stone back");
                })
                .thenExecute(() -> {
                    h.assertBlockPresent(ModBlocks.STATUE.get(), STATUE);
                    if (!(h.getLevel().getBlockEntity(h.absolutePos(STATUE)) instanceof StatueBlock.Entity be) || !be.stirred()) h.fail("the statue should half wake");
                    if (!h.getLevel().getEntitiesOfClass(Pig.class, new AABB(h.absolutePos(STATUE)).inflate(4)).isEmpty())
                        h.fail("ordinary ink must not give the body back");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 300, batch = "pact_blood")
    public static void integrationInBloodInkGivesTheBodyBack(GameTestHelper h) {
        SurfacePlane plane = floor(h);
        statueAndStone(h);
        List<InkStroke> drawn = new ArrayList<>();
        long[] at = new long[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!h.getBlockState(STATUE).is(ModBlocks.STATUE.get())) return;
                    integrate(h, plane, InkType.BLOOD, drawn, at);
                    h.fail("waiting for Integration in blood ink");
                })
                .thenExecute(() -> {
                    if (h.getLevel().getEntitiesOfClass(Pig.class, new AABB(h.absolutePos(STATUE)).inflate(4)).isEmpty())
                        h.fail("blood ink should give the body back");
                    h.assertBlockPresent(Blocks.OAK_PLANKS, PLANK);
                })
                .thenSucceed();
    }

    // ---- the rite of forgetting ----

    /** A test player lies under spawn protection until it has ticked for three seconds, and test players never tick. */
    private static void vulnerable(ServerPlayer p) {
        try {
            java.lang.reflect.Field f = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            f.setAccessible(true);
            f.setInt(p, 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void hunted(ServerPlayer p) {
        Taboo.add(p, 60);
        p.getPersistentData().putLong(Taboo.HUNT, 7);
    }

    private static ItemStack pageWith(ItemStack stack, String... recipes) {
        List<GlyphPages.Page> pages = new ArrayList<>();
        for (String r : recipes) pages.add(r == null ? GlyphPages.Page.EMPTY
                : GlyphLibrary.draw(GlyphLibrary.byName(r), RandomSource.create(11), false, InkType.LASTING));
        stack.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.copyOf(pages), 0));
        return stack;
    }

    private static GlyphPages.Page pageOf(ItemStack stack, int i) {
        GlyphPages gp = stack.get(ModComponents.GLYPH_PAGES.get());
        return gp == null ? GlyphPages.Page.EMPTY : gp.page(i);
    }

    private static int flowers(GameTestHelper h) {
        AABB area = new AABB(h.absoluteVec(new Vec3(-1, -1, -1)), h.absoluteVec(new Vec3(12, 6, 12)));
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, area, e -> MemoryFog.isFlower(e.getItem()))
                .stream().mapToInt(e -> e.getItem().getCount()).sum();
    }

    private static List<InkStroke> drawBy(GameTestHelper h, SurfacePlane plane, String recipe, double radius, ServerPlayer by) {
        Pt c = centre(h, plane);
        var page = GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(11), false, InkType.CONJURING);
        double k = radius / GlyphLibrary.OUTER_RADIUS;
        List<double[]> strokes = new ArrayList<>();
        for (var st : page.strokes()) {
            float[] f = st.pts();
            double[] d = new double[f.length];
            for (int i = 0; i + 1 < f.length; i += 2) {
                d[i] = c.x() + f[i] * k;
                d[i + 1] = c.y() + f[i + 1] * k;
            }
            strokes.add(d);
        }
        return GlyphService.inscribe(h.getLevel(), plane, strokes, InkType.LASTING, by);
    }

    /**
     * The rite as a scene: a bound witch's capturing blow from a knight hunting her takes her into it. While it plays she
     * and the knight are held and unharmed; at the scene's moment the rite runs and the knight is let go to leave; she
     * is let go once she is down again.
     */
    @GameTest(template = "empty", timeoutTicks = 700, batch = "pact_rite_scene")
    public static void theRiteIsASceneThatHoldsThenErases(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 5.5);
        KnightMoralisEntity knight = h.spawn(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(5, 1, 3));
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    vulnerable(witch);
                    hunted(witch);
                    knight.hunt(witch, Taboo.huntOf(witch));
                    witch.setHealth(9);
                    KnightBinding.hold(witch, 600);
                    witch.hurt(h.getLevel().damageSources().mobAttack(knight), 5);
                    if (!RiteSession.inRite(witch)) h.fail("a capturing blow from her hunter should begin the scene");
                    if (!RiteSession.inRite(knight) || !knight.isNoAi()) h.fail("the knight of the rite should be held in it");
                    if (Math.abs(witch.getHealth() - 9) > 0.01f) h.fail("the capturing blow should do no harm, health " + witch.getHealth());
                    witch.hurt(h.getLevel().damageSources().generic(), 100);
                    if (Math.abs(witch.getHealth() - 9) > 0.01f) h.fail("nothing should harm her in the scene, health " + witch.getHealth());
                    if (Taboo.huntOf(witch) == 0) h.fail("the hunt should go on until the rite itself");
                })
                .thenExecuteAfter(RiteSession.ERASE_TICKS + 3, () -> {
                    if (Taboo.huntOf(witch) != 0 || Taboo.of(witch) != 0) h.fail("the rite should end the hunt and the debt");
                    if (!MemoryFog.active(witch)) h.fail("the rite should leave the fog");
                    if (RiteSession.inRite(knight) || (knight.isAlive() && knight.isNoAi()))
                        h.fail("the knight should be let go to leave once the rite is done");
                    if (!RiteSession.inRite(witch)) h.fail("she should be held until she is down again");
                })
                .thenExecuteAfter(RiteSession.FREE_TICKS - RiteSession.ERASE_TICKS + 3, () -> {
                    if (RiteSession.inRite(witch)) h.fail("she should be let go after the scene");
                    if (!witch.isAlive()) h.fail("she should be alive");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "pact_capture")
    public static void aBoundWornDownWitchIsTakenNotKilled(GameTestHelper h) {
        floor(h);
        ServerPlayer bound = witchAt(h, 2.5, 5.5);
        ServerPlayer struck = witchAt(h, 8.5, 5.5);
        ServerPlayer free = witchAt(h, 5.5, 9.5);
        KnightMoralisEntity knight = h.spawnWithNoFreeWill(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(5, 1, 2));
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    for (ServerPlayer w : List.of(bound, struck, free)) {
                        vulnerable(w);
                        hunted(w);
                    }
                    float max = bound.getMaxHealth();

                    bound.setHealth(max * 0.4f);
                    KnightBinding.hold(bound, 100);
                    bound.hurt(h.getLevel().damageSources().generic(), max * 0.2f);
                    if (!bound.isAlive() || bound.getHealth() < max * 0.4f - 0.01f)
                        h.fail("a blow that leaves a bound witch below a third should do no harm, health " + bound.getHealth());
                    if (Taboo.huntOf(bound) != 0 || Taboo.of(bound) != 0) h.fail("taking the witch should end the hunt and the debt");
                    if (!MemoryFog.active(bound)) h.fail("the rite should leave the fog");
                    if (!bound.hasEffect(MobEffects.CONFUSION) || !bound.hasEffect(MobEffects.WEAKNESS)) h.fail("the rite should leave the witch dazed");
                    if (KnightBinding.isBound(bound)) h.fail("the binding should be let go");

                    struck.setHealth(4);
                    struck.hurt(h.getLevel().damageSources().mobAttack(knight), 100);
                    if (!struck.isAlive() || Math.abs(struck.getHealth() - Forgetting.KEEP_HEALTH) > 0.01f)
                        h.fail("a knight's killing blow should leave an unbound witch half a heart, health " + struck.getHealth());
                    if (Taboo.huntOf(struck) == 0 || MemoryFog.active(struck)) h.fail("an unbound witch is not taken: only a bound one is");

                    free.setHealth(max * 0.4f);
                    free.hurt(h.getLevel().damageSources().generic(), max * 0.2f);
                    if (free.getHealth() > max * 0.25f) h.fail("an unbound witch should just be hurt, health " + free.getHealth());
                    if (Taboo.huntOf(free) == 0 || MemoryFog.active(free)) h.fail("an unbound witch hurt by something else is not taken");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "pact_never_kill")
    public static void theKnightsNeverKillAWitch(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 2.5, 5.5);
        ServerPlayer bystander = witchAt(h, 8.5, 5.5);
        KnightMoralisEntity knight = h.spawnWithNoFreeWill(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(5, 1, 2));
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    vulnerable(witch);
                    vulnerable(bystander);
                    hunted(witch);
                    var src = h.getLevel().damageSources();
                    // a blow, a thrown pennant, an attack glyph or the binding light (spells of theirs), each at full strength
                    var pennant = new net.minecraft.world.entity.projectile.Snowball(h.getLevel(), knight);
                    for (var source : List.of(src.mobAttack(knight), src.thrown(pennant, knight), src.indirectMagic(knight, knight))) {
                        witch.setHealth(3);
                        vulnerable(witch);
                        witch.invulnerableTime = 0;
                        witch.hurt(source, 100);
                        if (witch.getHealth() > 2.99f) h.fail("the " + source.getMsgId() + " should still hurt, health " + witch.getHealth());
                        if (!witch.isAlive() || witch.getHealth() < Forgetting.KEEP_HEALTH - 0.01f)
                            h.fail("a knight's " + source.getMsgId() + " should leave half a heart, health " + witch.getHealth());
                    }
                    // a fall right after a knight's blow throws her
                    witch.setHealth(3);
                    witch.setLastHurtByMob(knight);
                    vulnerable(witch);
                    witch.invulnerableTime = 0;
                    witch.hurt(src.fall(), 100);
                    if (!witch.isAlive() || witch.getHealth() < Forgetting.KEEP_HEALTH - 0.01f) h.fail("a fall after a knight's blow should not kill, health " + witch.getHealth());
                    if (Taboo.huntOf(witch) == 0 || MemoryFog.active(witch)) h.fail("an unbound witch is never taken, only hurt");
                    // someone the knights are not hunting is not killed by them either
                    bystander.setHealth(2);
                    bystander.hurt(src.mobAttack(knight), 100);
                    if (!bystander.isAlive()) h.fail("a knight should not kill anyone");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "pact_never_kill_world")
    public static void whatAKnightThrowsAWitchIntoNeverKillsHer(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 2.5, 5.5);
        KnightMoralisEntity knight = h.spawnWithNoFreeWill(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(5, 1, 2));
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    vulnerable(witch);
                    hunted(witch);
                    var src = h.getLevel().damageSources();
                    witch.setOnGround(true);
                    Vec3 stood = witch.position();
                    witch.setHealth(20);
                    witch.hurt(src.mobAttack(knight), 2);
                    if (!witch.getPersistentData().contains(Forgetting.KNOCKED_FROM)) h.fail("a knight's blow should mark where it found her");
                    var zombie = new net.minecraft.world.entity.monster.Zombie(h.getLevel());
                    record Harm(String what, net.minecraft.world.damagesource.DamageSource source, double y) {}
                    double below = h.getLevel().getMinBuildHeight() - 70;
                    for (Harm harm : List.of(new Harm("water", src.drown(), stood.y), new Harm("lava", src.lava(), stood.y),
                            new Harm("fire", src.onFire(), stood.y), new Harm("a wall", src.inWall(), stood.y),
                            new Harm("the void", src.fellOutOfWorld(), below))) {
                        witch.teleportTo(stood.x + 6, harm.y(), stood.z + 3);
                        witch.setHealth(1.5f);
                        witch.setAirSupply(-20);
                        witch.invulnerableTime = 0;
                        witch.hurt(harm.source(), 100);
                        if (!witch.isAlive() || witch.getHealth() < Forgetting.KEEP_HEALTH - 0.01f)
                            h.fail(harm.what() + " after a knight's blow should not kill, health " + witch.getHealth());
                        if (witch.position().distanceTo(stood) > 0.01)
                            h.fail(harm.what() + " after a knight's blow should put her back where it found her, she is at " + witch.position());
                        if (witch.getAirSupply() < witch.getMaxAirSupply()) h.fail("put back after " + harm.what() + ", she should have her breath");
                    }
                    // someone else's harm is theirs, knight or no knight
                    witch.setHealth(1.5f);
                    witch.invulnerableTime = 0;
                    witch.hurt(src.mobAttack(zombie), 100);
                    if (witch.isAlive()) h.fail("a zombie's blow is not the knights' to soften");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "pact_knight_no_sword")
    public static void knightsCarryNoSwordAndNeverFightInMelee(GameTestHelper h) {
        floor(h);
        KnightMoralisEntity knight = ModEntities.KNIGHT_MORALIS.get().spawn(h.getLevel(), h.absolutePos(new BlockPos(5, 1, 3)),
                net.minecraft.world.entity.MobSpawnType.EVENT);
        if (knight == null) { h.fail("the knight should spawn"); return; }
        ItemStack hand = knight.getMainHandItem();
        if (hand.is(net.minecraft.tags.ItemTags.SWORDS) || hand.getItem() instanceof net.minecraft.world.item.TieredItem)
            h.fail("a knight should carry no blade, got " + hand);
        if (!hand.is(ModItems.PALM_QUIRE.get())) h.fail("a knight should carry its spells in a palm quire, got " + hand);
        if (!knight.getOffhandItem().is(ModItems.CAPTURE_PENNANT.get())) h.fail("the capture pennant should stay in the other hand");
        if (knight.fightsInMelee()) h.fail("a knight should have no melee attack");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "pact_knight_look")
    public static void aKnightsUniformIsPickedAtSpawnAndKeptOverASave(GameTestHelper h) {
        floor(h);
        KnightMoralisEntity knight = ModEntities.KNIGHT_MORALIS.get().spawn(h.getLevel(), h.absolutePos(new BlockPos(5, 1, 3)),
                net.minecraft.world.entity.MobSpawnType.EVENT);
        if (knight == null) { h.fail("the knight should spawn"); return; }
        if (knight.look() < 0 || knight.look() > 2) h.fail("a spawned knight should wear one of the three uniforms, got " + knight.look());
        for (int look = 0; look <= 2; look++) {
            knight.setLook(look);
            net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
            knight.saveWithoutId(tag);
            KnightMoralisEntity loaded = ModEntities.KNIGHT_MORALIS.get().create(h.getLevel());
            if (loaded == null) { h.fail("a knight should be made to load into"); return; }
            loaded.load(tag);
            if (loaded.look() != look) h.fail("uniform " + look + " should survive a save and load, got " + loaded.look());
        }
        int[] seen = new int[3];
        var r = net.minecraft.util.RandomSource.create(7);
        for (int i = 0; i < 8000; i++) seen[KnightMoralisEntity.pickLook(r)]++;
        if (!(seen[KnightMoralisEntity.LOOK_SQUAD] > seen[KnightMoralisEntity.LOOK_EASTHIES]
                && seen[KnightMoralisEntity.LOOK_EASTHIES] > seen[KnightMoralisEntity.LOOK_CAPTAIN]
                && Math.abs(seen[KnightMoralisEntity.LOOK_CAPTAIN] - 1000) < 150))
            h.fail("squad knights should be the most, captains about one in eight, got " + java.util.Arrays.toString(seen));
        h.succeed();
    }

    @GameTest(template = "empty", batch = "pact_knight_might")
    public static void aKnightsSpellsGrowWithItsMight(GameTestHelper h) {
        var weak = KnightMoralisEntity.repertoire(0);
        if (!weak.equals(List.of(KnightMoralisEntity.KnightSpell.WATER_BOLTS))) h.fail("against a beginner only water bolts, got " + weak);
        var middling = KnightMoralisEntity.repertoire(KnightMoralisEntity.GEAR_PIVOT);
        if (!middling.contains(KnightMoralisEntity.KnightSpell.STONE_SPEAR) || middling.contains(KnightMoralisEntity.KnightSpell.CRYSTAL_NEEDLES))
            h.fail("middling might adds the stone spear only, got " + middling);
        var strong = KnightMoralisEntity.repertoire(1);
        if (!strong.containsAll(List.of(KnightMoralisEntity.KnightSpell.WATER_BOLTS, KnightMoralisEntity.KnightSpell.STONE_SPEAR,
                KnightMoralisEntity.KnightSpell.CRYSTAL_NEEDLES))) h.fail("the strongest knight knows every attack, got " + strong);
        if (KnightMoralisEntity.volley(0) != 2 || KnightMoralisEntity.volley(1) != 4) h.fail("volleys should run from 2 to 4 bolts");
        if (!(KnightMoralisEntity.castEvery(1) < KnightMoralisEntity.castEvery(0))) h.fail("a mightier knight should cast more often");
        if (!(KnightMoralisEntity.spellPower(1) > KnightMoralisEntity.spellPower(0))) h.fail("a mightier knight should cast stronger");
        for (var spell : KnightMoralisEntity.KnightSpell.values()) {
            SpellProgram p = KnightMoralisEntity.program(spell, 0.5, Vec3.ZERO, new Vec3(1, 0, 0));
            if (p.form() != SpellProgram.Form.BOLTS) h.fail(spell + " should be an attack glyph's bolts, got " + p.form());
            if (p.has(SpellProgram.BIND)) h.fail(spell + " is no binding");
        }
        floor(h);
        KnightMoralisEntity knight = h.spawnWithNoFreeWill(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(5, 1, 3));
        knight.fitTo(0.9);
        if (Math.abs(knight.might() - 0.9) > 1e-6) h.fail("the knight's might should be the score it was fitted to");
        CompoundTag tag = new CompoundTag();
        knight.addAdditionalSaveData(tag);
        KnightMoralisEntity copy = h.spawnWithNoFreeWill(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(7, 1, 3));
        copy.readAdditionalSaveData(tag);
        if (Math.abs(copy.might() - 0.9) > 1e-6) h.fail("the might should be saved");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "pact_knight_armour")
    public static void armourTakesAKnightsSpells(GameTestHelper h) {
        floor(h);
        ServerPlayer bare = witchAt(h, 2.5, 5.5);
        ServerPlayer armoured = witchAt(h, 8.5, 5.5);
        KnightMoralisEntity knight = h.spawnWithNoFreeWill(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(5, 1, 2));
        armoured.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        armoured.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        armoured.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        armoured.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        // a test player is not ticked, so worn armour never reaches its attribute: full iron's 15 armour is set directly
        armoured.getAttribute(Attributes.ARMOR).addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "test_iron"), 15,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    vulnerable(bare);
                    vulnerable(armoured);
                    com.fimkov.witchsatelier.spell.SpellHits.magic(h.getLevel(), bare, knight, 6);
                    com.fimkov.witchsatelier.spell.SpellHits.magic(h.getLevel(), armoured, knight, 6);
                    float lostBare = 20 - bare.getHealth(), lostArmoured = 20 - armoured.getHealth();
                    if (!(lostBare > 5.9f)) h.fail("a bare witch should take the whole spell, lost " + lostBare);
                    if (!(lostArmoured > 0 && lostArmoured < lostBare * 0.7f))
                        h.fail("armour should take much of a knight's spell, lost " + lostArmoured + " against " + lostBare);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = "pact_knight_spells")
    public static void aKnightFightsWithSpellsAndNeverKills(GameTestHelper h) {
        floor(h);
        // walled in: the knight dashes and flies at its quarry, and off this small floor it would stand below the
        // edge out of sight of the witch for the rest of the test
        for (int y = 1; y <= 4; y++) for (int i = 0; i <= 10; i++) {
            h.setBlock(i, y, 0, net.minecraft.world.level.block.Blocks.BARRIER);
            h.setBlock(i, y, 10, net.minecraft.world.level.block.Blocks.BARRIER);
            h.setBlock(0, y, i, net.minecraft.world.level.block.Blocks.BARRIER);
            h.setBlock(10, y, i, net.minecraft.world.level.block.Blocks.BARRIER);
        }
        ServerPlayer witch = witchAt(h, 2.5, 5.5);
        KnightMoralisEntity knight = h.spawn(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(8, 1, 5));
        knight.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.PALM_QUIRE.get()));
        float[] lowest = {20};
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    vulnerable(witch);
                    hunted(witch);
                    knight.hunt(witch, 7);
                    knight.fitTo(1);
                    witch.setHealth(6);
                })
                .thenWaitUntil(() -> {
                    if (!witch.isAlive()) h.fail("the knights' spells should never kill");
                    lowest[0] = Math.min(lowest[0], witch.getHealth());
                    // kept unbound, so the knight goes on casting instead of closing in for the Talons
                    witch.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    witch.getPersistentData().remove(KnightBinding.UNTIL);
                    witch.invulnerableTime = 0;
                    // a binding light can still land and the Talons take her between two of these checks; the rite
                    // scene would hold the knight still, so it is let go here and the fight goes on
                    if (RiteSession.inRite(witch)) RiteSession.clear();
                    if (knight.casts() < 3) h.fail("the knight should keep casting, cast " + knight.casts());
                })
                .thenExecute(() -> {
                    if (!(lowest[0] < 6)) h.fail("the knight's spells should hurt, lowest health " + lowest[0]);
                    if (lowest[0] < Forgetting.KEEP_HEALTH - 0.01f) h.fail("the spells should leave half a heart, got " + lowest[0]);
                    if (knight.lastSpell() == null) h.fail("the knight should remember its last spell");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "pact_rite_wipe")
    public static void theRiteRubsOutForbiddenGlyphsAndKeepsTheRest(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 5.5);
        RandomSource rnd = RandomSource.create(4);
        ItemStack torn = GlyphLibrary.forbiddenPageItem(rnd);
        ItemStack paper = pageWith(new ItemStack(Items.PAPER), "petrification");
        ItemStack lantern = pageWith(new ItemStack(Items.PAPER), "lantern");
        String[] quirePages = new String[PageKind.PALM_QUIRE.pages];
        quirePages[0] = "petrification";
        quirePages[1] = "lantern";
        ItemStack quire = pageWith(new ItemStack(ModItems.PALM_QUIRE.get()), quirePages);
        ItemStack plate = pageWith(new ItemStack(ModItems.GLYPH_PLATE.get()), "petrification");
        ItemStack primer = GlyphLibrary.volumeBook(GlyphLibrary.PRIMER, rnd);
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(paper.copy(), lantern.copy())));
        List<ItemStack> carried = List.of(torn, paper, lantern, quire, plate, primer, box);
        for (int i = 0; i < carried.size(); i++) witch.getInventory().setItem(i, carried.get(i));
        witch.getEnderChestInventory().setItem(0, paper.copy());

        int wiped = Forgetting.rubOutForbidden(witch);

        if (!pageOf(torn, 0).isEmpty()) h.fail("a crumpled forbidden page should be rubbed out");
        if (!pageOf(paper, 0).isEmpty()) h.fail("a forbidden page should be rubbed out");
        if (pageOf(lantern, 0).isEmpty()) h.fail("an ordinary page should be kept");
        if (!pageOf(quire, 0).isEmpty()) h.fail("the quire's forbidden page should be rubbed out");
        if (pageOf(quire, 1).isEmpty()) h.fail("the quire's ordinary page should be kept");
        if (!pageOf(plate, 0).isEmpty()) h.fail("a forbidden Glyph Plate should be rubbed out");
        List<String> names = primer.get(ModComponents.GRIMOIRE_ENTRIES.get());
        int petrification = names.indexOf("petrification"), lamp = names.indexOf("lantern");
        if (petrification >= 0) h.fail("the grimoire should forget which glyph stood on its forbidden page");
        for (int i = 0; i < names.size(); i++) {
            if (names.get(i).isEmpty() && !pageOf(primer, i).isEmpty()) h.fail("the grimoire's forbidden page should be rubbed out");
        }
        if (lamp < 0 || pageOf(primer, lamp).isEmpty()) h.fail("the grimoire's ordinary pages should be kept");
        List<ItemStack> inBox = box.get(DataComponents.CONTAINER).stream().toList();
        if (!pageOf(inBox.get(0), 0).isEmpty() || pageOf(inBox.get(1), 0).isEmpty())
            h.fail("a carried box should lose its forbidden page and keep the other");
        if (pageOf(witch.getEnderChestInventory().getItem(0), 0).isEmpty()) h.fail("the ender chest is not touched");
        if (wiped != 6) h.fail("six forbidden glyphs were carried, rubbed out " + wiped);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "pact_fog_ground")
    public static void inTheFogAForbiddenGlyphLeavesOneFlowerAndRubsItselfOut(GameTestHelper h) {
        SurfacePlane plane = floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 1.5);
        List<InkStroke> drawn = new ArrayList<>();
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    MemoryFog.start(witch);
                    drawn.addAll(drawBy(h, plane, "petrification", 1.4, witch));
                })
                .thenWaitUntil(() -> {
                    GlyphLevelData data = GlyphLevelData.get(h.getLevel());
                    if (drawn.stream().anyMatch(st -> data.get(st.id()) != null)) h.fail("the forgotten glyph should rub itself out");
                })
                .thenExecuteAfter(5, () -> {
                    if (flowers(h) != 1) h.fail("exactly one flower should drop, got " + flowers(h));
                    ActiveSpell s = spellOn(h, plane);
                    if (s != null && Taboo.forbidden(s.program)) h.fail("the forbidden glyph must not cast in the fog");
                    if (Taboo.of(witch) != 0) h.fail("a glyph that never cast is not counted, debt " + Taboo.of(witch));
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "pact_fog_page")
    public static void inTheFogAForbiddenPageRubsItselfOutAndOrdinaryMagicWorks(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 5.5);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    MemoryFog.start(witch);
                    witch.setItemInHand(InteractionHand.MAIN_HAND, pageWith(new ItemStack(Items.PAPER), "petrification"));
                    PageService.handleQuickClose(witch);
                    if (!pageOf(witch.getMainHandItem(), 0).isEmpty()) h.fail("the forbidden page should rub itself out");
                    if (flowers(h) != 1) h.fail("exactly one flower should drop, got " + flowers(h));
                    if (GlyphService.activeSpells(h.getLevel()).stream().anyMatch(s -> witch.getUUID().equals(s.caster) && Taboo.forbidden(s.program)))
                        h.fail("the forbidden page must not cast in the fog");

                    witch.setItemInHand(InteractionHand.MAIN_HAND, pageWith(new ItemStack(Items.PAPER), "lantern"));
                    PageService.handleQuickClose(witch);
                    if (GlyphService.activeSpells(h.getLevel()).stream().noneMatch(s -> witch.getUUID().equals(s.caster) && !s.stopped()))
                        h.fail("ordinary magic should work in the fog");
                    if (pageOf(witch.getMainHandItem(), 0).isEmpty()) h.fail("an ordinary page keeps its glyph");
                    if (flowers(h) != 1) h.fail("ordinary magic leaves no flower");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "pact_fog_time")
    public static void theFogKeepsThroughRelogAndDeathAndCountsOnlyTimeOnline(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 5.5);
        MemoryFog.start(witch);
        for (int i = 0; i < 5; i++) MemoryFog.onPlayerTick(new PlayerTickEvent.Post(witch));
        int left = MemoryFog.left(witch);
        if (left != MemoryFog.TICKS - 5) h.fail("each tick online should take one off, left " + left);
        CompoundTag saved = witch.saveWithoutId(new CompoundTag());
        saved.remove("UUID");
        h.runAfterDelay(40, () -> {
            ServerPlayer back = survivor(h);
            back.load(saved);
            if (MemoryFog.left(back) != left) h.fail("time away from the server must not count, left " + MemoryFog.left(back) + " vs " + left);
            ServerPlayer reborn = survivor(h);
            Taboo.onClone(new com.fimkov.witchsatelier.platform.event.PlayerEvent.Clone(reborn, back, true));
            if (MemoryFog.left(reborn) != left) h.fail("the fog should outlast death");
            reborn.getPersistentData().putInt(MemoryFog.KEY, 1);
            MemoryFog.onPlayerTick(new PlayerTickEvent.Post(reborn));
            if (MemoryFog.active(reborn)) h.fail("the fog should lift when its time is up");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "pact_rite_hunt")
    public static void theRiteEndsTheHuntAndTheWitnessesForget(GameTestHelper h) {
        floor(h);
        ServerPlayer witch = witchAt(h, 5.5, 0.5);
        Villager witness = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(5, 1, 5));
        KnightMoralisEntity knight = h.spawn(ModEntities.KNIGHT_MORALIS.get(), new BlockPos(9, 1, 9));
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    facing(witness, witch);
                    if (Witnesses.saw(witch) != 1) h.fail("the villager should see it");
                    hunted(witch);
                    knight.hunt(witch, 7);
                    Forgetting.rite(witch, null);
                    if (Taboo.of(witch) != 0 || Taboo.huntOf(witch) != 0) h.fail("the hunt and the whole debt should be over");
                    if (Witnesses.talebearerAbout(witness) != null) h.fail("the witness should forget the tale");
                    if (witness.getBrain().hasMemoryValue(MemoryModuleType.HURT_BY_ENTITY)) h.fail("the witness should forget the fright");
                    if (witness.getGossips().getReputation(witch.getUUID(), t -> true) < 0) h.fail("the bad word should be taken back");
                    if (knight.huntId() != 0 || knight.getTarget() != null) h.fail("the knight should stop hunting");
                })
                .thenWaitUntil(() -> { if (!knight.isRemoved()) h.fail("the knights should leave"); })
                .thenSucceed();
    }
}
