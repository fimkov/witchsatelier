package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.entity.WaterDragonEntity;
import com.fimkov.witchsatelier.entity.WaterDragonPath;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary.Band;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary.Recipe;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary.Signs;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellKind;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.spell.SpellProgram.Form;
import com.fimkov.witchsatelier.spell.WaterDragon;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Qifrey's Water Dragon: how its seal reads, where it comes, what it strikes and what it leaves alone. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class WaterDragonGameTests {
    private WaterDragonGameTests() {}

    private static final String FIELD = DragonGameTests.TOWN, BATCH = "water_dragon", ALONE = "water_dragon_alone", RAIN = "water_dragon_rain", RAIN_KEPT = "water_dragon_rain_kept", BLUE = "water_dragon_blue", NAME = "water_dragon";
    /** Where the ring lies, and where its Columns send the dragon. */
    private static final BlockPos RING = new BlockPos(24, 0, 40);

    private static Page page(Recipe r, int seed) {
        return GlyphLibrary.draw(r, RandomSource.create(seed), false, InkType.CONJURING);
    }

    private static SpellProgram read(Page page) {
        return SpellCompiler.compile(GlyphAnalyzer.analyze(PageService.pointsOf(page), PageService.PAGE_INK), SurfacePlane.of(BlockPos.ZERO, Direction.UP), new Vec3(0.5, 1, 0.5), 1, 1, 1, 0);
    }

    /** What was made out of each ring of it, to tell which mark was taken for another. */
    private static String signs(Page page) {
        StringBuilder out = new StringBuilder();
        for (var g = GlyphAnalyzer.analyze(PageService.pointsOf(page), PageService.PAGE_INK); g != null; g = g.core()) {
            out.append("[").append(g.sigil()).append(" unknown ").append(g.unknown());
            for (var s : g.signs()) out.append(", ").append(s.type()).append(" ").append(Math.round(Math.toDegrees(s.angle())));
            out.append("] ");
        }
        return out.toString();
    }

    private static void call(GameTestHelper h, UUID caster) {
        PageService.castOnSurface(h.getLevel(), page(GlyphLibrary.byName(NAME), 5), SurfacePlane.of(h.absolutePos(RING), Direction.UP), h.absoluteVec(new Vec3(24.5, 1, 40.5)), caster);
        sure(h);
    }

    /** What these tests look at is the dragon, and not the chance every fresh glyph has to misfire. */
    private static void sure(GameTestHelper h) {
        AABB field = new AABB(h.absolutePos(new BlockPos(24, 1, 24))).inflate(30);
        GlyphService.activeSpells(h.getLevel()).stream().filter(s -> field.contains(s.program.origin())).forEach(s -> s.quiet = true);
    }

    private static List<WaterDragonEntity> dragons(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(WaterDragonEntity.class, new AABB(h.absolutePos(new BlockPos(24, 1, 24))).inflate(23, 60, 23));
    }

    private static WaterDragonEntity dragon(GameTestHelper h) {
        var all = dragons(h);
        if (all.size() != 1) h.fail(all.size() + " dragons came");
        return all.getFirst();
    }

    private static void struck(GameTestHelper h) {
        WaterDragonEntity d = dragon(h);
        if (d.age(1) < d.path().strike + WaterDragon.WAVE_TICKS + 2) h.fail("the wave has not run out yet");
    }

    private static void end(GameTestHelper h, ServerPlayer... players) {
        dragons(h).forEach(WaterDragonEntity::discard);
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    // ------------------------------------------------------------------------------------------------ the seal

    @GameTest(template = "empty")
    public static void theSealReadsAsTheDragonAlone(GameTestHelper h) {
        Recipe r = GlyphLibrary.byName(NAME);
        List<String> wrong = new ArrayList<>();
        for (int seed = 0; seed < 40; seed++) if (read(page(r, seed)).form() != Form.WATER_DRAGON) wrong.add(seed + signs(page(r, seed)) + read(page(r, seed)).summary());
        if (!wrong.isEmpty()) h.fail(wrong.size() + " of 40 drawings are not read as the dragon: " + wrong);
        for (int seed = 0; seed < 40; seed++) {
            SpellProgram p = read(page(r, seed));
            if (p.form() != Form.WATER_DRAGON) h.fail("drawn with seed " + seed + " it reads as " + p.summary() + ": " + signs(page(r, seed)));
            if (!p.layers().isEmpty() || p.bolts() < 40 || p.bolts() > 60) h.fail("a dragon of " + p.bolts() + " blocks with " + p.layers().size() + " layers");
            if (Math.abs(p.direction().y) > 0.1) h.fail("the Columns do not send it along the ground: " + p.direction());
            if (!SpellKind.combat(p)) h.fail("it is a combat spell");
        }
        // no other page of the library means it, nor does it take the meaning of another
        List<Recipe> all = new ArrayList<>(GlyphLibrary.ALL);
        all.addAll(GlyphLibrary.FORBIDDEN);
        for (Recipe other : all) if (other != r && read(page(other, 3)).form() == Form.WATER_DRAGON) h.fail(other.name() + " calls a dragon");
        // what stands near it stays what it was
        List<Signs> gather = List.of(new Signs(SignType.CONVERGENCE, 4, 45, 0.28));
        for (Recipe near : List.of(
                new Recipe("columns_only", Sigil.WATER, null, 0.55, gather, new Band(null, List.of(new Signs(SignType.COLUMN, 4, 0, 0.14)))),
                new Recipe("enlarges_only", Sigil.WATER, null, 0.55, gather, new Band(null, List.of(new Signs(SignType.ENLARGE, 4, 0, 0.14)))),
                new Recipe("a_jet_within", Sigil.WATER, null, 0.55, List.of(new Signs(SignType.COLUMN, 4, 45, 0.28)), new Band(null, r.bands().getFirst().signs())),
                new Recipe("of_fire", Sigil.FIRE, null, 0.55, gather, new Band(null, r.bands().getFirst().signs())))) {
            SpellProgram p = read(page(near, 4));
            if (p.form() == Form.WATER_DRAGON || p.form() == Form.FIZZLE) h.fail(near.name() + " reads as " + p.summary());
        }
        // Columns all round send it nowhere but down on the ring
        // (so full a band is misread now and then)
        Recipe round = new Recipe("round", Sigil.WATER, null, 0.55, gather, new Band(null, List.of(new Signs(SignType.COLUMN, 4, 0, 0.17), new Signs(SignType.ENLARGE, 4, 45, 0.17))));
        List<String> astray = new ArrayList<>();
        for (int seed = 0; seed < 20; seed++) {
            SpellProgram p = read(page(round, seed));
            if (p.form() != Form.WATER_DRAGON) astray.add(seed + signs(page(round, seed)));
            else if (p.direction().y < 0.9) h.fail("with Columns all round it goes towards " + p.direction());
        }
        if (astray.size() > 4) h.fail("with Columns all round " + astray.size() + " of 20 drawings are not read as the dragon: " + astray);
        if (GlyphLibrary.VOLUMES.stream().noneMatch(v -> v.entries().contains(NAME))) h.fail("no volume teaches it");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void itsWayIsSmoothAndComesDownOnThePlace(GameTestHelper h) {
        for (int seed = 0; seed < 12; seed++) for (double top : new double[]{70, 125, 250}) {
            WaterDragonPath p = new WaterDragonPath(top, 20, 40 + seed * 2, seed * 173);
            if (p.at(p.atStrike).length() > 0.6) h.fail("it strikes " + p.at(p.atStrike) + " off");
            double was = 0, speed = 0;
            for (int t = 0; t <= p.strike; t++) {
                double s = p.head(t), v = s - was;
                if (v < -1e-6 || v > 4.2) h.fail("at tick " + t + " of " + p.strike + " its head goes " + v);
                if (t > WaterDragonPath.OPEN && Math.abs(v - speed) > 0.4) h.fail("it jerks at tick " + t + ": " + speed + " to " + v);
                was = s;
                speed = v;
            }
            for (double s = 1; s < p.atStrike; s++) if (p.along(s).dot(p.along(s - 1)) < 0.9 || p.up(s).dot(p.up(s - 1)) < 0.85) h.fail("its way breaks at " + s + " of " + p.atStrike + ", rears at " + p.atRear + ": " + p.along(s).dot(p.along(s - 1)) + " " + p.up(s).dot(p.up(s - 1)) + ", goes " + p.along(s) + ", seed " + seed + " from " + top);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------------------------------------ the strike

    private static LivingEntity stands(GameTestHelper h, EntityType<? extends net.minecraft.world.entity.Mob> type, double x, double z) {
        var e = h.spawnWithNoFreeWill(type, new Vec3(x, 1, z));
        e.setPersistenceRequired();
        return e;
    }

    @GameTest(template = FIELD, skyAccess = true, batch = BATCH, timeoutTicks = 500)
    public static void itStrikesFoesAndSparesTheRest(GameTestHelper h) {
        DragonGameTests.ground(h);
        ServerPlayer witch = DragonGameTests.witch(h, 24.5, 1, 45.5);
        call(h, witch.getUUID());
        Map<BlockPos, BlockState> was = new HashMap<>();
        LivingEntity[] who = new LivingEntity[7];
        BlockPos[] marks = new BlockPos[4];
        h.startSequence().thenExecuteAfter(3, () -> {
            Vec3 at = h.relativeVec(dragon(h).position());
            if (at.z > 30 || at.z < 20 || Math.abs(at.x - 24.5) > 3) h.fail("it was sent to " + at);
            who[0] = stands(h, EntityType.IRON_GOLEM, at.x, at.z);
            who[1] = stands(h, EntityType.HUSK, at.x + 8, at.z);
            who[2] = stands(h, EntityType.VILLAGER, at.x - 2, at.z + 1);
            var wolf = (net.minecraft.world.entity.animal.Wolf) stands(h, EntityType.WOLF, at.x + 2, at.z - 2);
            wolf.setOwnerUUID(witch.getUUID());
            wolf.setTame(true, true);
            who[3] = wolf;
            // behind a wall the wave does not come
            for (int x = -2; x <= 2; x++) for (int y = 1; y <= 4; y++) h.setBlock(BlockPos.containing(at.x + x, y, at.z - 8), Blocks.STONE_BRICKS);
            who[4] = stands(h, EntityType.HUSK, at.x, at.z - 9.5);
            who[5] = stands(h, EntityType.HUSK, at.x + 18, at.z + 18);
            // a hillock is no wall: the wave goes over it
            for (int z = -2; z <= 2; z++) for (int y = 1; y <= 2; y++) h.setBlock(BlockPos.containing(at.x - 9, y, at.z + z), Blocks.DIRT);
            who[6] = stands(h, EntityType.HUSK, at.x - 11, at.z);
            marks[0] = BlockPos.containing(at.x - 5, 0, at.z + 3);
            marks[1] = BlockPos.containing(at.x - 6, 1, at.z - 3);
            marks[2] = BlockPos.containing(at.x + 5, 0, at.z + 5);
            marks[3] = BlockPos.containing(at.x - 3, 1, at.z + 6);
            h.setBlock(marks[0], Blocks.FARMLAND);
            h.setBlock(marks[1].below(), Blocks.NETHERRACK);
            h.setBlock(marks[1], Blocks.FIRE);
            h.setBlock(marks[2], Blocks.LAVA);
            h.setBlock(marks[3], Blocks.TORCH);
            h.setBlock(marks[3].offset(2, 0, 0), Blocks.GLASS);
            BlockPos.betweenClosed(h.absolutePos(new BlockPos(2, -2, 2)), h.absolutePos(new BlockPos(45, 9, 45))).forEach(p -> was.put(p.immutable(), h.getLevel().getBlockState(p)));
        }).thenWaitUntil(() -> struck(h)).thenExecute(() -> {
            float hard = who[0].getMaxHealth() - who[0].getHealth(), wave = who[1].getMaxHealth() - who[1].getHealth();
            if (hard < 32 || hard > 64) h.fail("whoever it came down on lost " + hard);
            if (who[6].isAlive()) h.fail("a husk behind a hillock did not feel the wave: " + who[6].getHealth());
            if (who[1].isAlive()) h.fail("a husk in the wave lost only " + wave);
            for (double d = 0; d <= 22; d += 2) for (double power : new double[]{0, 5, 60}) {
                if (WaterDragon.force(false, d, Math.max(power, 5), false) < 20) h.fail("a zombie " + d + " off outlives the wave");
                if (WaterDragon.force(true, d, power, true) >= 20 || WaterDragon.force(false, d, power, true) >= 20) h.fail("it kills a witch at one blow");
            }
            for (int i = 2; i < 6; i++) if (who[i].getHealth() < who[i].getMaxHealth()) h.fail(who[i].getType() + " at place " + i + " was hurt");
            if (witch.getHealth() < witch.getMaxHealth()) h.fail("it hurt who called it");
            for (var e : was.entrySet()) {
                BlockState now = h.getLevel().getBlockState(e.getKey()), before = e.getValue();
                // (the helper's own relativePos turns a place half round)
                BlockPos at = e.getKey().subtract(h.absolutePos(BlockPos.ZERO));
                Block want = at.equals(marks[1]) ? Blocks.AIR : at.equals(marks[2]) ? Blocks.OBSIDIAN : before.getBlock();
                // (the lava spread a little before the wave came)
                if (before.getBlock() == Blocks.LAVA || now.getBlock() == Blocks.LAVA) { if (at.equals(marks[2]) && !now.is(want)) h.fail("the lava has no crust"); continue; }
                if (!now.is(want)) h.fail("at " + at + " there is " + now + " where " + before + " was");
                if (!now.getFluidState().isEmpty()) h.fail("water was left at " + at);
            }
            if (h.getBlockState(marks[0]).getValue(FarmBlock.MOISTURE) < 7) h.fail("the field is dry");
            end(h, witch);
        });
    }

    @GameTest(template = FIELD, skyAccess = true, batch = BATCH, timeoutTicks = 200)
    public static void aRoofKeepsItOut(GameTestHelper h) {
        DragonGameTests.ground(h);
        DragonGameTests.box(h, 10, 9, 10, 38, 9, 38, Blocks.STONE);
        call(h, null);
        h.startSequence().thenIdle(12).thenExecute(() -> {
            if (!dragons(h).isEmpty()) h.fail("it came through the roof");
            // nor is there any sky in the Nether
            ServerLevel nether = h.getLevel().getServer().getLevel(Level.NETHER);
            BlockPos at = new BlockPos(8, 60, 8);
            nether.getChunk(at);
            PageService.castOnSurface(nether, page(GlyphLibrary.byName(NAME), 5), SurfacePlane.of(at, Direction.UP), Vec3.atBottomCenterOf(at.above()), null);
        }).thenIdle(12).thenExecute(() -> {
            for (var e : h.getLevel().getServer().getLevel(Level.NETHER).getAllEntities()) if (e instanceof WaterDragonEntity) h.fail("it came in the Nether");
            end(h);
        });
    }

    @GameTest(template = FIELD, skyAccess = true, batch = ALONE, timeoutTicks = 300)
    public static void theCloudsRestBetweenTwo(GameTestHelper h) {
        DragonGameTests.ground(h);
        ServerPlayer witch = DragonGameTests.witch(h, 24.5, 1, 44.5);
        witch.setYRot(180);
        witch.setYHeadRot(180);
        witch.setXRot(8);
        ItemStack paper = new ItemStack(Items.PAPER);
        paper.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(page(GlyphLibrary.byName(NAME), 5)), 0));
        witch.setItemInHand(InteractionHand.OFF_HAND, paper);
        PageService.handleQuickClose(witch);
        sure(h);
        h.startSequence().thenIdle(5).thenExecute(() -> {
            dragon(h);
            int left = WaterDragon.restLeft(h.getLevel(), witch.getUUID());
            if (left < SpellKind.cooldownTicks() - 10) h.fail("only " + left + " ticks of rest");
        }).thenIdle(30).thenExecute(() -> {
            PageService.handleQuickClose(witch);
            call(h, witch.getUUID());
        }).thenIdle(8).thenExecute(() -> {
            dragon(h);
            if (witch.getOffhandItem().isEmpty()) h.fail("the page was used up");
            if (GlyphService.activeSpells(h.getLevel()).stream().noneMatch(s -> witch.getUUID().equals(s.caster) && s.cooling())) h.fail("the ring does not wait for the clouds");
            GlyphService.activeSpells(h.getLevel()).stream().filter(s -> witch.getUUID().equals(s.caster)).forEach(s -> GlyphService.stop(h.getLevel(), s));
            end(h, witch);
        });
    }

    // ------------------------------------------------------------------------------------------------ the weather

    private static void rains(ServerLevel l, boolean on) {
        l.setWeatherParameters(on ? 0 : 1_000_000, on ? 1_000_000 : 0, on, on);
        l.setRainLevel(on ? 1 : 0);
    }

    private static boolean cycle;

    @BeforeBatch(batch = RAIN)
    public static void rainBegins(ServerLevel l) {
        cycle = l.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE);
        rains(l, true);
        l.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(true, l.getServer());
    }

    @AfterBatch(batch = RAIN)
    public static void rainEnds(ServerLevel l) {
        l.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(cycle, l.getServer());
        rains(l, false);
    }

    @GameTest(template = FIELD, skyAccess = true, batch = RAIN, timeoutTicks = 300)
    public static void itEndsTheRain(GameTestHelper h) {
        DragonGameTests.ground(h);
        call(h, null);
        h.startSequence().thenWaitUntil(() -> dragon(h)).thenExecute(() -> {
            dragon(h);
            if (h.getLevel().getLevelData().isRaining() || h.getLevel().getLevelData().isThundering()) h.fail("it rains on");
            end(h);
        });
    }

    @BeforeBatch(batch = RAIN_KEPT)
    public static void keptRainBegins(ServerLevel l) {
        rainBegins(l);
    }

    @AfterBatch(batch = RAIN_KEPT)
    public static void keptRainEnds(ServerLevel l) {
        ServerConfig.DRAGON_CLEARS_WEATHER.set(true);
        rainEnds(l);
    }

    @GameTest(template = FIELD, skyAccess = true, batch = RAIN_KEPT, timeoutTicks = 300)
    public static void aServerMayKeepItsWeather(GameTestHelper h) {
        DragonGameTests.ground(h);
        ServerLevel l = h.getLevel();
        ServerConfig.DRAGON_CLEARS_WEATHER.set(false);
        call(h, null);
        h.startSequence().thenWaitUntil(() -> dragon(h)).thenExecute(() -> {
            dragon(h).discard();
            if (!l.getLevelData().isRaining()) h.fail("the switch is off, and still the rain ended");
            ServerConfig.DRAGON_CLEARS_WEATHER.set(true);
            l.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, l.getServer());
            call(h, null);
        }).thenWaitUntil(() -> dragon(h)).thenExecute(() -> {
            dragon(h);
            if (!l.getLevelData().isRaining()) h.fail("the weather is fixed by its rule, and still the rain ended");
            end(h);
        });
    }

    // ------------------------------------------------------------------------------------------------ the labyrinth

    @GameTest(template = FIELD, skyAccess = true, batch = BLUE, timeoutTicks = 2400)
    public static void itKnocksTheBlueDragonOut(GameTestHelper h) {
        DragonGameTests.ground(h);
        LabyrinthDragonEntity blue = DragonGameTests.dragon(h, 24.5, 1, 24.5, 0);
        ServerPlayer witch = DragonGameTests.witch(h, 24.5, 1, 45.5);
        blue.puppet = true;
        call(h, witch.getUUID());
        long[] out = {0};
        h.startSequence().thenExecuteAfter(4, () -> {
            Vec3 at = dragon(h).position();
            blue.moveTo(at.x, at.y, at.z, 0, 0);
            blue.puppet = false;
            DragonGameTests.put(h, witch, 24.5, 60, 45.5);
            witch.getAbilities().flying = true;
        }).thenWaitUntil(() -> {
            // (held under it: it is not for this test whether it would get away)
            var over = dragons(h);
            if (!over.isEmpty() && over.getFirst().age(1) < over.getFirst().path().strike) blue.moveTo(over.getFirst().position());
            if (!blue.asleep()) h.fail("the blue dragon is not down: " + DragonGameTests.tell(h, blue));
        }).thenExecute(() -> {
            out[0] = h.getLevel().getGameTime();
            if (blue.getHealth() >= blue.getMaxHealth()) h.fail("the strike did not hurt it");
        }).thenExecuteFor(300, () -> {
            // whoever runs about, shouts and strikes it does not wake it now
            if (h.getTick() % 20 == 0) h.getLevel().gameEvent(witch, GameEvent.EXPLODE, blue.position().add(4, 0, 4));
            if (h.getTick() % 50 == 0) DragonGameTests.hit(blue, witch, 2);
            if (!blue.asleep()) h.fail("it woke after " + (h.getLevel().getGameTime() - out[0]) + " ticks: " + DragonGameTests.tell(h, blue));
        }).thenIdle(600).thenExecute(() -> {
            if (!blue.asleep()) h.fail("it did not lie for long: " + DragonGameTests.tell(h, blue));
        }).thenWaitUntil(() -> {
            if (blue.act() != Act.WAKE && blue.asleep()) h.fail("it does not wake any more");
        }).thenExecute(() -> {
            long lay = h.getLevel().getGameTime() - out[0];
            if (lay > WaterDragon.OUT_TICKS + 20) h.fail("it lay for " + lay);
            dragons(h).forEach(WaterDragonEntity::discard);
            DragonGameTests.end(h, blue, witch);
        });
    }

    @GameTest(template = FIELD, skyAccess = true, batch = BLUE, timeoutTicks = 1200)
    public static void itComesOutOfTheMistUnderTheVault(GameTestHelper h) {
        ServerLevel lab = h.getLevel().getServer().getLevel(LabyrinthDragonEntity.LABYRINTH);
        var cell = new Labyrinths.Cell(1, 0);
        BlockPos at = cell.pos(Labyrinths.plan(lab, cell).bed);
        lab.setChunkForced(at.getX() >> 4, at.getZ() >> 4, true);
        ActiveSpell[] cast = {null};
        h.startSequence().thenWaitUntil(() -> {
            // (it comes down in the next chunk, which loads on its own)
            if (!lab.isPositionEntityTicking(at) || !lab.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(at.north(16)))) h.fail("the court is not there yet");
        }).thenExecute(() -> {
            cast[0] = PageService.castOnSurface(lab, page(GlyphLibrary.byName(NAME), 5), SurfacePlane.of(at.below(), Direction.UP), Vec3.atBottomCenterOf(at), null);
            // (every fresh glyph has a small chance to misfire, which is not what is looked at here)
            if (cast[0] != null) cast[0].quiet = true;
        }).thenIdle(5).thenExecute(() -> {
            var came = lab.getEntitiesOfClass(WaterDragonEntity.class, new AABB(at).inflate(40));
            lab.setChunkForced(at.getX() >> 4, at.getZ() >> 4, false);
            if (came.size() != 1) h.fail(came.size() + " dragons came in the labyrinth; the spell " + (cast[0] == null ? "never was" : cast[0].program.summary() + ", age " + cast[0].age()
                    + ", still there " + com.fimkov.witchsatelier.glyph.GlyphService.activeSpells(lab).contains(cast[0])) + ", chunk ticks " + lab.isPositionEntityTicking(at) + ", next one loaded " + lab.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(at.north(16))));
            double top = came.getFirst().path().top + came.getFirst().home().y;
            came.forEach(WaterDragonEntity::discard);
            if (top < 90 || top > 140) h.fail("the mist opens at " + top);
            h.succeed();
        });
    }
}
