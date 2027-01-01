package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.ElementHorse;
import com.fimkov.witchsatelier.entity.HorseKind;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.GlyphFrame;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.spell.SpellProgram.Form;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The horses of the elements: what their glyphs compile to, how they come, run and go, and what is each one's own. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class HorseGameTests {
    private HorseGameTests() {}

    private static void floor(GameTestHelper h, Block block) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, block);
    }

    private static String recipe(HorseKind kind) {
        return kind.name().toLowerCase(Locale.ROOT) + "_horse";
    }

    private static ElementHorse spawn(GameTestHelper h, HorseKind kind, double x, double y, double z) {
        ElementHorse e = kind.type().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(x, y, z));
        e.moveTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(e);
        return e;
    }

    private static <T extends Entity> List<T> here(GameTestHelper h, Class<T> type) {
        return h.getLevel().getEntitiesOfClass(type, new AABB(h.absolutePos(BlockPos.ZERO)).expandTowards(10, 8, 10));
    }

    private static void go(ElementHorse e, Vec3 to) {
        e.getNavigation().stop();
        e.getMoveControl().setWantedPosition(to.x, to.y, to.z, 1);
    }

    /** Keeps the sun from setting a zombie alight. */
    private static void shade(Zombie z) {
        z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
    }

    private static SpellProgram compiled(String recipe) {
        var page = GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(11), false, InkType.CONJURING);
        return SpellCompiler.compile(GlyphAnalyzer.analyze(PageService.pointsOf(page), PageService.PAGE_INK), GlyphFrame.facing(new Vec3(1, 0, 0)), Vec3.ZERO, 1, 1, 1, 0);
    }

    @GameTest(template = "empty")
    public static void theHorseSignMakesAHorseOfItsElement(GameTestHelper h) {
        for (HorseKind k : HorseKind.values()) {
            SpellProgram p = compiled(recipe(k));
            if (p.element() != k.sigil || p.form() != Form.MANIFEST || !p.has(SpellProgram.STEED)) h.fail(recipe(k) + " compiled to " + p.summary());
        }
        SpellProgram curse = compiled("scalewolf_curse");
        if (curse.form() != Form.CURSE || curse.has(SpellProgram.STEED)) h.fail("two Eyes and two Horse signs are still the Scalewolf Curse, got " + curse.summary());
        h.succeed();
    }

    // ------------------------------------------------------------------ out of the ring and back

    /** Drawn, it steps out saddled and comes whole; its glyph broken, it falls apart over its time and leaves nothing. */
    private static void comesAndGoes(GameTestHelper h, HorseKind kind) {
        floor(h, Blocks.STONE);
        SurfacePlane plane = SurfacePlane.of(h.absolutePos(new BlockPos(5, 0, 5)), Direction.UP);
        Vec3 middle = h.absoluteVec(new Vec3(5.5, 1, 5.5));
        draw(h, plane, middle, recipe(kind));
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (spell(h, plane, middle) != null) return;
                    // (the misfired drawing out of the way: one drawn over it cuts the other off)
                    GlyphService.eraseArea(h.getLevel(), middle, 3);
                    draw(h, plane, middle, recipe(kind));
                    h.fail("waiting for " + recipe(kind) + " to light without a misfire");
                })
                .thenWaitUntil(() -> {
                    var horses = here(h, ElementHorse.class);
                    if (horses.isEmpty() && spell(h, plane, middle) == null) {
                        GlyphService.eraseArea(h.getLevel(), middle, 3);
                        draw(h, plane, middle, recipe(kind));
                    }
                    if (horses.size() != 1 || horses.get(0).kind != kind) h.fail("one " + recipe(kind) + " should step out, got " + horses);
                    if (!horses.get(0).isSaddled()) h.fail("it should come saddled");
                    if (horses.get(0).came(0) < 1) h.fail("it should come whole");
                })
                .thenExecute(() -> {
                    ActiveSpell s = spell(h, plane, middle);
                    ElementHorse e = here(h, ElementHorse.class).get(0);
                    if (s == null) throw new net.minecraft.gametest.framework.GameTestAssertException("its glyph should be lit as long as it is there: " + e + " health " + e.getHealth() + " dissolving " + e.dissolving() + " age " + e.tickCount
                            + ", lit here " + GlyphService.activeSpells(h.getLevel()).stream().filter(a -> a.program.origin().distanceTo(middle) < 12).map(a -> a.program.summary() + " " + a.program.origin().distanceTo(middle)).toList());
                    GlyphService.eraseStrokes(h.getLevel(), List.copyOf(s.strokes));
                })
                .thenWaitUntil(() -> {
                    if (here(h, ElementHorse.class).stream().noneMatch(ElementHorse::dissolving)) h.fail("with its glyph gone it should begin to fall apart");
                })
                .thenExecuteAfter(ElementHorse.GOING / 2, () -> {
                    if (here(h, ElementHorse.class).isEmpty()) h.fail("it should fall apart in its own time, not at once");
                })
                .thenWaitUntil(() -> { if (!here(h, ElementHorse.class).isEmpty()) h.fail("it should be gone"); })
                .thenExecute(() -> {
                    if (!here(h, ItemEntity.class).isEmpty() || !here(h, ExperienceOrb.class).isEmpty()) h.fail("it should leave nothing behind");
                })
                .thenWaitUntil(() -> dark(h))
                .thenSucceed();
    }

    private static void draw(GameTestHelper h, SurfacePlane plane, Vec3 middle, String recipe) {
        Pt c = plane.toUV(middle);
        double k = 1.4 / GlyphLibrary.OUTER_RADIUS;
        List<double[]> strokes = new ArrayList<>();
        for (var s : GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(11), false, InkType.CONJURING).strokes()) {
            double[] d = new double[s.pts().length];
            for (int i = 0; i + 1 < d.length; i += 2) {
                d[i] = c.x() + s.pts()[i] * k;
                d[i + 1] = c.y() + s.pts()[i + 1] * k;
            }
            strokes.add(d);
        }
        GlyphService.inscribe(h.getLevel(), plane, strokes, InkType.LASTING, null);
    }

    private static ActiveSpell spell(GameTestHelper h, SurfacePlane plane, Vec3 middle) {
        return GlyphService.activeSpells(h.getLevel()).stream().filter(s -> plane.equals(s.plane) && s.program.origin().distanceTo(middle) < 3).findFirst().orElse(null);
    }

    private static int lights(GameTestHelper h) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(0, 1, 0, 10, 6, 10)) if (h.getBlockState(p).is(Blocks.LIGHT)) n++;
        return n;
    }

    private static void dark(GameTestHelper h) {
        if (lights(h) > 0) h.fail("no light should be left where it stood");
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aWaterHorseLastsWhileItsGlyphIsWhole(GameTestHelper h) {
        comesAndGoes(h, HorseKind.WATER);
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aFireHorseLastsWhileItsGlyphIsWhole(GameTestHelper h) {
        comesAndGoes(h, HorseKind.FIRE);
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aWindHorseLastsWhileItsGlyphIsWhole(GameTestHelper h) {
        comesAndGoes(h, HorseKind.WIND);
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void anEarthHorseLastsWhileItsGlyphIsWhole(GameTestHelper h) {
        comesAndGoes(h, HorseKind.EARTH);
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aLightHorseLastsWhileItsGlyphIsWhole(GameTestHelper h) {
        comesAndGoes(h, HorseKind.LIGHT);
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void aFallenHorseFallsApartAndLeavesNothing(GameTestHelper h) {
        floor(h, Blocks.STONE);
        for (HorseKind k : HorseKind.values()) {
            ElementHorse e = spawn(h, k, 1 + k.ordinal() * 2, 1, 5);
            e.conjure(null);
            e.hurt(h.getLevel().damageSources().genericKill(), 1000);
            if (!e.dissolving()) h.fail("a " + recipe(k) + " whose life is over should fall apart");
        }
        h.startSequence()
                .thenWaitUntil(() -> { if (!here(h, ElementHorse.class).isEmpty()) h.fail("they should be gone"); })
                .thenExecute(() -> {
                    if (!here(h, ItemEntity.class).isEmpty() || !here(h, ExperienceOrb.class).isEmpty()) h.fail("they should leave nothing behind");
                })
                .thenSucceed();
    }

    // ------------------------------------------------------------------ how they run

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void theWindRunsAheadAndTheEarthComesLast(GameTestHelper h) {
        floor(h, Blocks.STONE);
        Map<HorseKind, ElementHorse> field = new EnumMap<>(HorseKind.class);
        Map<HorseKind, Double> from = new EnumMap<>(HorseKind.class);
        for (HorseKind k : HorseKind.values()) field.put(k, spawn(h, k, 1 + k.ordinal() * 2, 1, 1));
        h.startSequence()
                .thenIdle(5)
                .thenExecute(() -> field.forEach((k, e) -> from.put(k, e.getZ())))
                .thenExecuteFor(25, () -> field.forEach((k, e) -> go(e, h.absoluteVec(new Vec3(1 + k.ordinal() * 2, 1, 14)))))
                .thenExecute(() -> {
                    Map<HorseKind, Double> ran = new EnumMap<>(HorseKind.class);
                    field.forEach((k, e) -> {
                        ran.put(k, e.getZ() - from.get(k));
                        if (Math.abs(e.getAttributeValue(Attributes.MOVEMENT_SPEED) - k.speed) > 1e-6) h.fail(recipe(k) + " should run at " + k.speed);
                    });
                    double water = ran.get(HorseKind.WATER);
                    if (water < 1.5) h.fail("the horses should run, went " + ran);
                    if (ran.get(HorseKind.WIND) < water * 1.15) h.fail("the wind should be the quickest: " + ran);
                    if (ran.get(HorseKind.EARTH) > water * 0.8) h.fail("the earth should be the slowest: " + ran);
                    for (HorseKind k : List.of(HorseKind.FIRE, HorseKind.LIGHT))
                        if (Math.abs(ran.get(k) / water - 1) > 0.2) h.fail(recipe(k) + " should keep up with the water horse: " + ran);
                })
                .thenSucceed();
    }

    // ------------------------------------------------------------------ what is each one's own

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void theFireHorseWalksOnLavaWithItsRider(GameTestHelper h) {
        floor(h, Blocks.STONE);
        for (int x = 2; x <= 8; x++) for (int z = 2; z <= 8; z++) h.setBlock(x, 1, z, x == 2 || x == 8 || z == 2 || z == 8 ? Blocks.STONE : Blocks.LAVA);
        ElementHorse horse = spawn(h, HorseKind.FIRE, 5.5, 2, 5.5);
        horse.removeAllGoals(g -> true);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(5, 3, 5));
        pig.startRiding(horse, true);
        int[] tick = {0};
        h.startSequence()
                .thenIdle(5)
                .thenExecuteFor(80, () -> {
                    // up and down the lake
                    go(horse, h.absoluteVec(new Vec3(tick[0]++ / 20 % 2 == 0 ? 4.2 : 6.8, 1.5, 5.5)));
                    Vec3 at = h.relativeVec(horse.position());
                    if (at.y < 1.35) h.fail("it should stay on the lava, its hooves are at " + at);
                    if (horse.getHealth() < horse.getMaxHealth()) h.fail("lava should not hurt it");
                    if (pig.getHealth() < pig.getMaxHealth() || pig.isOnFire())
                        h.fail("its rider should not burn: health " + pig.getHealth() + ", on fire for " + pig.getRemainingFireTicks() + ", at " + h.relativeVec(pig.position()) + ", the horse at " + at);
                })
                .thenExecute(() -> h.assertBlockPresent(Blocks.LAVA, new BlockPos(5, 1, 5)))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void theFireHorseSetsFoesAlightAndNoBlocks(GameTestHelper h) {
        floor(h, Blocks.OAK_PLANKS);
        for (int x = 3; x <= 7; x++) for (int z = 3; z <= 8; z++) h.setBlock(x, 1, z, Blocks.WHITE_CARPET);
        ElementHorse horse = spawn(h, HorseKind.FIRE, 5.5, 1, 1.5);
        Zombie foe = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(5, 1, 6));
        shade(foe);
        Pig friend = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(4, 1, 5));
        boolean[] lit = {false};
        h.startSequence()
                .thenExecuteFor(40, () -> {
                    go(horse, h.absoluteVec(new Vec3(5.5, 1, 9.5)));
                    lit[0] |= foe.isOnFire();
                })
                .thenExecute(() -> {
                    if (!lit[0]) h.fail("a foe it runs into should catch fire");
                    if (friend.isOnFire()) h.fail("a pig is no foe");
                    for (BlockPos p : BlockPos.betweenClosed(0, 0, 0, 10, 3, 10)) if (h.getBlockState(p).is(Blocks.FIRE)) h.fail("no block should burn", p.immutable());
                    h.assertBlockPresent(Blocks.WHITE_CARPET, new BlockPos(5, 1, 4));
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void waterPutsTheFireHorseOut(GameTestHelper h) {
        floor(h, Blocks.STONE);
        for (int x = 2; x <= 8; x++) for (int z = 2; z <= 8; z++) h.setBlock(x, 1, z, x == 2 || x == 8 || z == 2 || z == 8 ? Blocks.STONE : Blocks.WATER);
        ElementHorse horse = spawn(h, HorseKind.FIRE, 5.5, 1, 5.5);
        h.startSequence()
                .thenExecuteAfter(15, () -> { if (horse.dissolving()) h.fail("it should have a moment to get out of the water"); })
                .thenWaitUntil(() -> { if (horse.isAlive()) h.fail("it should go out"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void theWindHorseComesDownSoftlyWithItsRider(GameTestHelper h) {
        floor(h, Blocks.STONE);
        ElementHorse horse = spawn(h, HorseKind.WIND, 5.5, 22, 5.5);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(5, 23, 5));
        pig.startRiding(horse, true);
        double[] fastest = {0};
        h.startSequence()
                .thenWaitUntil(() -> {
                    fastest[0] = Math.max(fastest[0], -horse.getDeltaMovement().y);
                    if (!horse.onGround()) h.fail("it should come down");
                })
                .thenExecuteAfter(2, () -> {
                    if (fastest[0] > 0.45) h.fail("it should come down softly, fell at " + fastest[0]);
                    if (horse.getHealth() < horse.getMaxHealth() || pig.getHealth() < pig.getMaxHealth()) h.fail("the fall should hurt neither of them");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void aWindHorseGoneInTheAirLetsItsRiderDownSoftly(GameTestHelper h) {
        floor(h, Blocks.STONE);
        ElementHorse horse = spawn(h, HorseKind.WIND, 5.5, 8, 5.5);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(5, 9, 5));
        pig.startRiding(horse, true);
        h.startSequence()
                .thenExecuteAfter(3, horse::dissolve)
                .thenExecuteAfter(1, () -> {
                    if (pig.isPassenger()) h.fail("the rider should be set down");
                    if (!pig.hasEffect(MobEffects.SLOW_FALLING)) h.fail("the rider should fall slowly");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void nothingPushesTheEarthHorse(GameTestHelper h) {
        floor(h, Blocks.STONE);
        ElementHorse horse = spawn(h, HorseKind.EARTH, 5.5, 1, 5.5);
        horse.setNoAi(false);
        horse.removeAllGoals(g -> true);
        if (horse.getMaxHealth() != HorseKind.WATER.health * 2) h.fail("it should have twice the health, has " + horse.getMaxHealth());
        Vec3[] at = new Vec3[1];
        h.startSequence()
                .thenExecuteAfter(5, () -> at[0] = horse.position())
                .thenExecuteFor(10, () -> {
                    horse.knockback(2, 1, 0);
                    horse.push(1, 0, 0);
                })
                .thenExecute(() -> { if (horse.position().distanceTo(at[0]) > 0.05) h.fail("it was moved by " + horse.position().distanceTo(at[0])); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void theEarthHorsesLandingShovesThoseNear(GameTestHelper h) {
        floor(h, Blocks.STONE);
        ElementHorse horse = spawn(h, HorseKind.EARTH, 5.5, 4, 5.5);
        Zombie foe = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(7, 1, 5));
        Pig rider = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(5, 5, 5));
        horse.setTamed(true);
        rider.startRiding(horse, true);
        // without its will it would not move for a shove either
        foe.setNoAi(false);
        shade(foe);
        foe.removeAllGoals(g -> true);
        double was = foe.getX();
        h.startSequence()
                .thenWaitUntil(() -> { if (foe.getX() < was + 0.8) h.fail("the landing should shove the zombie away, moved " + (foe.getX() - was)); })
                .thenExecute(() -> {
                    if (rider.getVehicle() != horse) h.fail("the rider should keep its seat");
                    if (foe.getHealth() < foe.getMaxHealth()) h.fail("the shove should not hurt");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void theUndeadTurnFromTheLightHorse(GameTestHelper h) {
        floor(h, Blocks.STONE);
        for (int i = 0; i <= 10; i++) for (int y = 1; y <= 2; y++) for (int[] p : new int[][]{{i, 0}, {i, 10}, {0, i}, {10, i}}) h.setBlock(p[0], y, p[1], Blocks.GLASS);
        ElementHorse horse = spawn(h, HorseKind.LIGHT, 2.5, 1, 5.5);
        horse.removeAllGoals(g -> true);
        Zombie dead = h.spawn(EntityType.ZOMBIE, new BlockPos(4, 1, 5));
        shade(dead);
        h.startSequence()
                .thenExecuteAfter(5, () -> { if (lights(h) != 1) h.fail("it should light its surroundings, lights: " + lights(h)); })
                .thenWaitUntil(() -> { if (dead.distanceTo(horse) < 5) h.fail("the zombie should shy away, is " + dead.distanceTo(horse) + " off"); })
                .thenExecute(horse::dissolve)
                .thenWaitUntil(() -> dark(h))
                .thenSucceed();
    }
}
