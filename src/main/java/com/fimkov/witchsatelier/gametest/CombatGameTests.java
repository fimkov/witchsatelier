package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.GlyphPlateBlockEntity;
import com.fimkov.witchsatelier.entity.Taboo;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.spell.Curses;
import com.fimkov.witchsatelier.spell.GlyphFrame;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellHits;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.spell.SpellProgram.Curse;
import com.fimkov.witchsatelier.spell.SpellProgram.Form;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** The second volume of Notes on Self-Defence, the lune reactions and the forbidden curses of the Brimmed Cap's notebook. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class CombatGameTests {
    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 12; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    private static Page drawn(String recipe) {
        var r = GlyphLibrary.byName(recipe);
        if (r == null) throw new IllegalStateException("no recipe " + recipe);
        return GlyphLibrary.draw(r, RandomSource.create(5), false, InkType.CONJURING);
    }

    private static ItemStack paper(Page page) {
        ItemStack paper = new ItemStack(Items.PAPER);
        paper.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(page), 0));
        return paper;
    }

    @SuppressWarnings("removal")
    private static ServerPlayer witch(GameTestHelper h) {
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        Vec3 at = h.absoluteVec(new Vec3(2.5, 1, 5.5));
        player.moveTo(at.x, at.y, at.z, -90, 0);
        player.setDeltaMovement(Vec3.ZERO);
        return player;
    }

    private static Zombie target(GameTestHelper h, int x) {
        var z = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(x, 1, 5));
        z.setHealth(20);
        return z;
    }

    private static void onFloor(GameTestHelper h, String recipe, ServerPlayer caster) {
        var plane = SurfacePlane.of(h.absolutePos(new BlockPos(5, 0, 5)), Direction.UP);
        PageService.castOnSurface(h.getLevel(), drawn(recipe), plane, h.absoluteVec(new Vec3(5.5, 1.01, 5.5)), caster.getUUID());
    }

    private static void fromHand(ServerPlayer player, String recipe) {
        player.setItemInHand(InteractionHand.OFF_HAND, paper(drawn(recipe)));
        PageService.handleQuickClose(player);
    }

    private static SpellProgram compiled(String recipe) {
        var r = GlyphAnalyzer.analyze(PageService.pointsOf(drawn(recipe)), PageService.PAGE_INK);
        return SpellCompiler.compile(r, GlyphFrame.facing(new Vec3(1, 0, 0)), Vec3.ZERO, 1, 1, 1, 0);
    }

    // ---- what each page compiles to ----

    @GameTest(template = "empty")
    public static void theSecondVolumeCompilesToItsSpells(GameTestHelper h) {
        Map<String, Predicate<SpellProgram>> want = Map.ofEntries(
                Map.entry("firewall", p -> p.element() == Sigil.FIRE && p.form() == Form.BEAM && p.inverted()),
                Map.entry("firestorm", p -> p.form() == Form.PULL && p.has(SpellProgram.FIRESTORM)),
                Map.entry("rising_wave", p -> p.element() == Sigil.WATER && p.gentle()),
                Map.entry("water_whip", p -> p.element() == Sigil.WATER && p.form() == Form.BEAM && p.has(SpellProgram.LASH)),
                Map.entry("whirlpool", p -> p.element() == Sigil.WATER && p.form() == Form.PULL),
                Map.entry("rime", p -> p.has(SpellProgram.RIME)),
                Map.entry("mud", p -> p.has(SpellProgram.MUD)),
                Map.entry("spike_ring", p -> p.element() == Sigil.EARTH && p.gentle()),
                Map.entry("sandstorm", p -> p.has(SpellProgram.SANDSTORM)),
                Map.entry("scorching_gale", p -> p.element() == Sigil.WIND && p.has(SpellProgram.SCORCH) && p.layers().isEmpty()),
                Map.entry("molten_ground", p -> p.element() == Sigil.EARTH && p.has(SpellProgram.MAGMA) && p.layers().isEmpty()),
                Map.entry("updraft", p -> p.element() == Sigil.WIND && p.form() == Form.LIFT),
                Map.entry("gale_slash", p -> p.form() == Form.BEAM && p.has(SpellProgram.LASH)),
                Map.entry("stoop", p -> p.element() == Sigil.WIND_UNDERFOOT && p.form() == Form.BOLTS),
                Map.entry("light_beam", p -> p.element() == Sigil.LIGHT && p.form() == Form.BEAM),
                Map.entry("prism", p -> p.element() == Sigil.LIGHT && p.form() == Form.BEAM && p.has(SpellProgram.PRISM)));
        StringBuilder bad = new StringBuilder();
        for (var e : want.entrySet()) {
            SpellProgram p = compiled(e.getKey());
            if (!e.getValue().test(p)) bad.append(e.getKey()).append(": ").append(p.summary()).append("; ");
            if (Taboo.forbidden(p)) bad.append(e.getKey()).append(" should not be forbidden; ");
        }
        if (!bad.isEmpty()) h.fail(bad.toString());
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void theNotebookCompilesToItsCurses(GameTestHelper h) {
        Map<String, Curse> want = Map.ofEntries(
                Map.entry("spike", Curse.SPIKE), Map.entry("scalewolf_curse", Curse.SCALEWOLF),
                Map.entry("creeping_blight", Curse.BLIGHT), Map.entry("stolen_breath", Curse.STOLEN_BREATH),
                Map.entry("marionette", Curse.MARIONETTE), Map.entry("dread", Curse.DREAD),
                Map.entry("illusory_labyrinth", Curse.LABYRINTH), Map.entry("time_reversal", Curse.TIME_REVERSAL),
                Map.entry("skin_glyph", Curse.SKIN_GLYPH), Map.entry("twin_bottle", Curse.TWIN_BOTTLE),
                Map.entry("brittle_flesh", Curse.BRITTLE), Map.entry("leech", Curse.LEECH));
        StringBuilder bad = new StringBuilder();
        for (var e : want.entrySet()) {
            SpellProgram p = compiled(e.getKey());
            if (p.form() != Form.CURSE || p.curse() != e.getValue()) bad.append(e.getKey()).append(": ").append(p.summary()).append("; ");
            if (!Taboo.forbidden(p) || Taboo.weight(p) < 40) bad.append(e.getKey()).append(" should be forbidden; ");
            if (GlyphPlateBlockEntity.fits(p)) bad.append(e.getKey()).append(" should not fit on a plate; ");
            if (!GlyphLibrary.BRIMHAT_NOTEBOOK.entries().contains(e.getKey())) bad.append(e.getKey()).append(" missing from the notebook; ");
        }
        if (!bad.isEmpty()) h.fail(bad.toString());
        if (Taboo.weight(compiled("spike")) <= Taboo.weight(compiled("dread"))) h.fail("a killing curse should weigh more than a fright");
        if (Taboo.weight(compiled("firewall")) != 0) h.fail("an ordinary spell should weigh nothing");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void knightsGrowStrongerWithTaboo(GameTestHelper h) {
        if (Taboo.edge(0) != 0 || Taboo.edge(30) != 0) h.fail("no edge below the hunt");
        if (!(Taboo.edge(120) > 0 && Taboo.edge(120) < Taboo.edge(200))) h.fail("the edge should grow with Taboo");
        if (Taboo.edge(10_000) > 0.2 + 1e-9) h.fail("the edge is capped");
        h.succeed();
    }

    // ---- the second volume in use ----

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void aFirewallBurnsWhatStandsInItsRing(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        List<Zombie> zs = new ArrayList<>();
        for (int x = 6; x <= 11; x++) zs.add(target(h, x));
        h.startSequence()
                .thenExecute(() -> onFloor(h, "firewall", player))
                .thenWaitUntil(() -> { if (zs.stream().noneMatch(z -> z.isOnFire() && z.getHealth() < 20)) h.fail("the ring of fire should burn someone"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void aFirestormBurnsItsMiddle(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 5);
        h.startSequence()
                .thenExecute(() -> onFloor(h, "firestorm", player))
                .thenWaitUntil(() -> { if (!z.isOnFire() || z.getHealth() >= 20) h.fail("the storm should set the zombie alight"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void aRisingWaveSoaksAsItRollsOut(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 8);
        h.startSequence()
                .thenExecute(() -> onFloor(h, "rising_wave", player))
                .thenWaitUntil(() -> { if (z.getHealth() >= 20 || !SpellHits.soaked(z)) h.fail("the wave should hit and soak"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void aSpikeRingStabsAsItRunsOut(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 8);
        h.startSequence()
                .thenExecute(() -> onFloor(h, "spike_ring", player))
                .thenWaitUntil(() -> { if (z.getHealth() > 20 - 4) h.fail("the spikes should stab, health " + z.getHealth()); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aWaterWhipLashesAndSoaks(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 7);
        h.startSequence()
                .thenExecute(() -> fromHand(player, "water_whip"))
                .thenWaitUntil(() -> { if (z.getHealth() >= 20 || !SpellHits.soaked(z)) h.fail("the whip should lash and soak"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aGaleSlashCutsWhatIsBeforeIt(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 5);
        var behind = target(h, 0);
        h.startSequence()
                .thenExecute(() -> fromHand(player, "gale_slash"))
                .thenWaitUntil(() -> { if (z.getHealth() > 20 - 5) h.fail("the crescent should cut, health " + z.getHealth()); })
                .thenExecute(() -> {
                    // (a zombie may burn in the sun meanwhile: only the witch's own cut counts)
                    if (behind.getLastHurtByMob() == player) h.fail("the crescent cuts only before the witch, " + behind.getLastDamageSource());
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void rimeFreezesWhatStandsInIt(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 5);
        h.startSequence()
                .thenExecute(() -> onFloor(h, "rime", player))
                .thenWaitUntil(() -> { if (z.getTicksFrozen() <= 0) h.fail("rime should freeze the zombie"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void mudBogsDown(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 5);
        h.startSequence()
                .thenExecute(() -> onFloor(h, "mud", player))
                .thenWaitUntil(() -> {
                    var slow = z.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    if (slow == null || slow.getAmplifier() < 3) h.fail("the mud should bog the zombie down");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void aSandstormDazesAndScours(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 5);
        z.setTarget(player);
        h.startSequence()
                .thenExecute(() -> onFloor(h, "sandstorm", player))
                .thenWaitUntil(() -> { if (z.getHealth() >= 20 || z.getTarget() != null) h.fail("the sand should scour and blind the zombie"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void aScorchingGaleThawsAndSinges(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 7);
        h.setBlock(new BlockPos(7, 1, 5), Blocks.ICE);
        h.setBlock(new BlockPos(3, 1, 5), Blocks.SNOW);
        h.startSequence()
                .thenExecute(() -> onFloor(h, "scorching_gale", player))
                .thenWaitUntil(() -> {
                    if (!z.isOnFire() && z.getHealth() >= 20) h.fail("the hot wind should singe the zombie");
                    if (h.getBlockState(new BlockPos(7, 1, 5)).is(Blocks.ICE)) h.fail("the ice should melt");
                    if (h.getBlockState(new BlockPos(3, 1, 5)).is(Blocks.SNOW)) h.fail("the snow should melt");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void moltenGroundGlowsAndCoolsBack(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 6);
        ServerPlayer sneaker = h.makeMockServerPlayerInLevel();
        sneaker.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        sneaker.moveTo(h.absoluteVec(new Vec3(4.5, 1, 5.5)));
        sneaker.setShiftKeyDown(true);
        BlockPos under = new BlockPos(6, 0, 5);
        BlockState was = h.getBlockState(under);
        h.startSequence()
                // cast by no player, so the pvp rule (off on the test server) does not spare the sneaking witch
                .thenExecute(() -> PageService.castOnSurface(h.getLevel(), drawn("molten_ground"),
                        SurfacePlane.of(h.absolutePos(new BlockPos(5, 0, 5)), Direction.UP), h.absoluteVec(new Vec3(5.5, 1.01, 5.5)), null))
                .thenWaitUntil(() -> {
                    if (!h.getBlockState(under).is(Blocks.MAGMA_BLOCK)) h.fail("the ground should glow red hot: " + h.getBlockState(under));
                    if (z.getHealth() >= 20) h.fail("the hot ground should burn the zombie standing on it");
                    if (sneaker.getHealth() >= sneaker.getMaxHealth() - 2) h.fail("sneaking must not keep a witch safe on the hot ground: " + sneaker.getHealth());
                })
                .thenExecute(() -> com.fimkov.witchsatelier.glyph.GlyphService.activeSpells(h.getLevel())
                        .stream().filter(s -> s.caster == null && s.program.has(SpellProgram.MAGMA)).toList().forEach(s -> com.fimkov.witchsatelier.glyph.GlyphService.stop(h.getLevel(), s)))
                .thenWaitUntil(() -> { if (!h.getBlockState(under).equals(was)) h.fail("the ground should cool back: " + h.getBlockState(under)); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void anUpdraftLiftsTheCreatureUnderTheAim(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 6);
        double y0 = z.getY();
        h.startSequence()
                .thenExecute(() -> fromHand(player, "updraft"))
                .thenWaitUntil(() -> { if (z.getY() < y0 + 2) h.fail("the zombie should rise, at " + (z.getY() - y0)); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aLightBeamBurns(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 7);
        h.startSequence()
                .thenExecute(() -> fromHand(player, "light_beam"))
                .thenWaitUntil(() -> { if (z.getHealth() >= 20) h.fail("the beam should hurt"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aPrismSplitsTheBeam(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 7);
        h.startSequence()
                .thenExecute(() -> fromHand(player, "prism"))
                .thenWaitUntil(() -> { if (z.getHealth() >= 20) h.fail("the middle beam should hurt"); })
                .thenSucceed();
    }

    // ---- the forbidden library ----

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void aSpikeRunsThroughAndWeighsOnTheWitch(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 7);
        int before = Taboo.of(player);
        h.startSequence()
                .thenExecute(() -> fromHand(player, "spike"))
                .thenWaitUntil(() -> { if (z.getHealth() > 20 - 12) h.fail("the spike should run the zombie through, health " + z.getHealth()); })
                .thenExecute(() -> { if (Taboo.of(player) < before + 70) h.fail("a spike should weigh 70 Taboo, got " + (Taboo.of(player) - before)); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void theScalewolfCurseShrinksAMob(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 6);
        double max = z.getMaxHealth(), scale = z.getAttributeValue(Attributes.SCALE);
        h.startSequence()
                .thenExecute(() -> fromHand(player, "scalewolf_curse"))
                .thenWaitUntil(() -> { if (!Curses.has(z, Curse.SCALEWOLF)) h.fail("the zombie should be cursed"); })
                .thenExecute(() -> {
                    if (z.getMaxHealth() > max * 0.6) h.fail("half its health should go: " + z.getMaxHealth());
                    if (z.getAttributeValue(Attributes.SCALE) >= scale) h.fail("it should shrink");
                    if (z.getAttributeValue(Attributes.ATTACK_DAMAGE) > 0) h.fail("it should bite for nothing");
                    z.setTarget(player);
                    if (z.getTarget() != null) h.fail("a scalewolf hunts no one");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aBlightRotsAndStopsHealing(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 6);
        h.startSequence()
                .thenExecute(() -> fromHand(player, "creeping_blight"))
                .thenWaitUntil(() -> { if (!Curses.has(z, Curse.BLIGHT) || z.getHealth() >= 20) h.fail("the blight should rot the zombie"); })
                .thenExecute(() -> {
                    float hp = z.getHealth();
                    z.heal(5);
                    if (z.getHealth() > hp) h.fail("a blighted creature should not heal");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void stolenBreathDrowns(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        // the dead do not breathe (a zombie is spared by design, and only the sun would ever hurt it): a pig is the air-breather
        var pig = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(6, 1, 5));
        pig.setHealth(pig.getMaxHealth());
        h.startSequence()
                .thenExecute(() -> fromHand(player, "stolen_breath"))
                .thenWaitUntil(() -> { if (!Curses.has(pig, Curse.STOLEN_BREATH)) h.fail("the pig should lose its breath"); })
                .thenWaitUntil(() -> { if (pig.getHealth() >= pig.getMaxHealth()) h.fail("the pig should drown on dry land, air " + pig.getAirSupply()); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void theDeadKeepTheirBreath(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 6);
        h.startSequence()
                .thenExecute(() -> fromHand(player, "stolen_breath"))
                .thenIdle(20)
                .thenExecute(() -> { if (Curses.has(z, Curse.STOLEN_BREATH)) h.fail("a zombie has no breath to steal"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void aMarionetteTurnsOnItsOwn(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var puppet = target(h, 6);
        var other = target(h, 10);
        h.startSequence()
                .thenExecute(() -> fromHand(player, "marionette"))
                .thenWaitUntil(() -> { if (!Curses.has(puppet, Curse.MARIONETTE)) h.fail("the zombie should be on strings"); })
                .thenExecute(() -> {
                    puppet.setTarget(player);
                    if (puppet.getTarget() == player) h.fail("a puppet never turns on its witch");
                })
                .thenWaitUntil(() -> { if (puppet.getTarget() != other) h.fail("the puppet should go for the other zombie"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void dreadSendsMobsAway(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 5);
        h.startSequence()
                .thenExecute(() -> onFloor(h, "dread", player))
                .thenWaitUntil(() -> { if (!Curses.has(z, Curse.DREAD)) h.fail("the zombie should be filled with dread"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void brittleFleshLosesItsArmour(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 6);
        z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        h.startSequence()
                .thenExecute(() -> fromHand(player, "brittle_flesh"))
                .thenWaitUntil(() -> { if (z.getArmorValue() > 0) h.fail("the armour should count for nothing, " + z.getArmorValue()); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void aLeechFeedsTheWitch(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        player.setHealth(10);
        var z = target(h, 6);
        h.startSequence()
                .thenExecute(() -> fromHand(player, "leech"))
                .thenWaitUntil(() -> { if (z.getHealth() >= 20 || player.getHealth() <= 10) h.fail("the leech should drink and feed the witch"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void timeReversalTakesTheWitchBack(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        Vec3 then = player.position();
        h.startSequence()
                .thenIdle(110)
                .thenExecute(() -> {
                    Vec3 now = h.absoluteVec(new Vec3(9.5, 1, 5.5));
                    player.teleportTo(now.x, now.y, now.z);
                    fromHand(player, "time_reversal");
                })
                .thenWaitUntil(() -> { if (player.position().distanceTo(then) > 1.5) h.fail("the witch should be back where she was, " + player.position().distanceTo(then)); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void aSkinGlyphCastsWithoutAPage(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        Curses.clearSkin(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, paper(drawn("lantern")));
        h.startSequence()
                .thenExecute(() -> fromHand(player, "skin_glyph"))
                .thenWaitUntil(() -> { if (!Curses.hasSkin(player)) h.fail("the lantern should be inked into the skin"); })
                .thenExecute(() -> {
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    if (!Curses.castSkin(player)) h.fail("the skin should cast with no page in hand");
                    if (Curses.castSkin(player)) h.fail("the skin should rest before it casts again");
                    Curses.clearSkin(player);
                    if (Curses.hasSkin(player)) h.fail("the rite should take it off");
                })
                .thenSucceed();
    }
}
