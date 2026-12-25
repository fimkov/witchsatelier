package com.fimkov.witchsatelier.compat;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphStamp;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Glyphs on Sable ships. Registered by {@link SableCompat} only when Sable is loaded, in a namespace of its own that
 * runGameTestSable runs.
 */
@PrefixGameTestTemplate(false)
public final class ShipGameTests {
    static final String NAMESPACE = "witchsatelier_sable";

    /** A 7 by 7 stone deck lying on the floor, a ship or (to compare) plain blocks, with a glyph's place in its middle. */
    record Deck(ServerSubLevel ship, BlockPos middle) {
        Vec3 world(Vec3 kept) { return ship == null ? kept : ship.logicalPose().transformPosition(kept); }
        Vec3 glyph() { return Vec3.atCenterOf(middle).add(0, 0.5, 0); }
    }

    static Deck deck(GameTestHelper h, boolean ship) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        List<BlockPos> blocks = new ArrayList<>();
        for (int x = 2; x <= 8; x++) for (int z = 2; z <= 8; z++) {
            h.setBlock(x, 1, z, Blocks.STONE);
            blocks.add(h.absolutePos(new BlockPos(x, 1, z)));
        }
        BlockPos middle = h.absolutePos(new BlockPos(5, 1, 5));
        if (!ship) return new Deck(null, middle);
        BlockPos a = h.absolutePos(new BlockPos(2, 1, 2)), b = h.absolutePos(new BlockPos(8, 1, 8));
        ServerSubLevel sub = SubLevelAssemblyHelper.assembleBlocks(h.getLevel(), middle, blocks,
                new BoundingBox3i(BlockPos.min(a, b), BlockPos.max(a, b)));
        Vec3 kept = sub.logicalPose().transformPositionInverse(Vec3.atCenterOf(middle));
        return new Deck(sub, BlockPos.containing(kept));
    }

    /** Not a mock player in the level: Sable greets everyone who joins with payloads those cannot take. */
    static ServerPlayer witch(GameTestHelper h, InkType ink) {
        ServerPlayer player = new net.neoforged.neoforge.common.util.FakePlayer(h.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "ShipWitch"));
        player.setGameMode(GameType.CREATIVE);
        Vec3 at = h.absoluteVec(new Vec3(3, 2.1, 5.5));
        player.moveTo(at.x, at.y, at.z, -90, 30);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, ink, InkPenItem.NIB_CAPACITY);
        player.setItemInHand(InteractionHand.MAIN_HAND, pen);
        return player;
    }

    static ActiveSpell stamp(GameTestHelper h, Deck deck, ServerPlayer player, String glyph) {
        SurfacePlane plane = SurfacePlane.of(deck.middle(), Direction.UP);
        Pt c = plane.toUV(deck.glyph());
        if (!GlyphStamp.stampBlock(player, plane, c.x(), c.y(), (float) (Math.PI / 2), 1.5f, glyph, 100)) return null;
        return GlyphService.activeSpells(h.getLevel()).stream().filter(s -> player.getUUID().equals(s.caster)).findFirst().orElse(null);
    }

    private static int lights(ServerLevel level, BlockPos c, int r) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -1, -r), c.offset(r, 9, r))) if (level.getBlockState(p).is(Blocks.LIGHT)) n++;
        return n;
    }

    /** What became of the spell and its ship, for a failure's message. */
    private static String told(GameTestHelper h, Deck deck, ActiveSpell spell) {
        return " (spell " + (spell == null ? "not cast" : spell.program.form() + " " + spell.program.element() + ", running "
                + GlyphService.activeSpells(h.getLevel()).contains(spell)) + ", ship " + (deck.ship().isRemoved() ? "gone" : "there") + ")";
    }

    /** Keeps the ship sailing at a steady pace, for {@code ticks} from the {@code from}th. */
    private static void sail(GameTestHelper h, Deck deck, int from, int ticks) {
        var physics = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(h.getLevel()).physicsSystem();
        for (int t = 0; t < ticks; t++) h.runAfterDelay(from + t, () -> {
            var body = physics.getPhysicsHandle(deck.ship());
            var v = body.getLinearVelocity(new org.joml.Vector3d());
            body.addLinearAndAngularVelocity(new org.joml.Vector3d(0.3, 2.5, 0).sub(v), new org.joml.Vector3d());
        });
    }

    private static void sink(GameTestHelper h, Deck deck, ActiveSpell spell) {
        GlyphService.stop(h.getLevel(), spell);
        dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(h.getLevel())
                .removeSubLevel(deck.ship(), dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.REMOVED);
    }

    private static void lampSails(GameTestHelper h, String glyph) {
        Deck deck = deck(h, true);
        ServerLevel level = h.getLevel();
        ActiveSpell[] spell = new ActiveSpell[1];
        Vec3[] was = new Vec3[1];
        h.runAfterDelay(5, () -> {
            spell[0] = stamp(h, deck, witch(h, InkType.CONJURING), glyph);
            if (spell[0] == null) h.fail("the stamp on the ship should be read and cast");
            was[0] = deck.world(deck.glyph());
        });
        sail(h, deck, 10, 70);
        h.runAfterDelay(80, () -> {
            Vec3 now = deck.world(deck.glyph());
            if (now.distanceTo(was[0]) < 3) h.fail("the ship should have sailed, went " + now.distanceTo(was[0]));
            int kept = lights(level, deck.middle(), 6), round = lights(level, BlockPos.containing(now), 4), all = 0;
            for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(was[0]).offset(-4, -1, -4), BlockPos.containing(now).offset(5, 6, 5)))
                if (level.getBlockState(p).is(Blocks.LIGHT)) all++;
            if (kept != 1) h.fail(glyph + " should keep one light on its ship, keeps " + kept);
            if (round != 1) h.fail(glyph + " should light the world round its ship with one light, has " + round);
            if (all != 1) h.fail(glyph + " left " + (all - 1) + " lights along the way");
            sink(h, deck, spell[0]);
            if (lights(level, BlockPos.containing(now), 4) != 0) h.fail("a stopped lamp should take its light along");
            h.succeed();
        });
    }

    /** A Floatglow Lamp on a moving ship goes with it: one light on the ship and one in the world round it. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 120, skyAccess = true, batch = "sail1")
    public static void aFloatglowLampSailsWithItsShip(GameTestHelper h) {
        lampSails(h, "floatglow_lamp");
    }

    /** So does a Lantern. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 120, skyAccess = true, batch = "sail2")
    public static void aLanternSailsWithItsShip(GameTestHelper h) {
        lampSails(h, "lantern");
    }

    /** Earth drawn on a ship is raised out of the ship's own ground, as on land. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 120, batch = "earth")
    public static void earthOnAShipIsTheShipsOwn(GameTestHelper h) {
        Deck deck = deck(h, true);
        ActiveSpell[] spell = new ActiveSpell[1];
        h.runAfterDelay(5, () -> spell[0] = stamp(h, deck, witch(h, InkType.CONJURING), "rising_earth"));
        h.runAfterDelay(40, () -> {
            BlockState up = h.getLevel().getBlockState(deck.middle().above());
            if (!up.is(Blocks.STONE)) h.fail("a stone deck should raise stone, raised " + up + told(h, deck, spell[0]));
            sink(h, deck, spell[0]);
            h.succeed();
        });
    }

    /** Petrification on a ship takes the ship, not the land it stands over. An unowned glyph, as mob griefing lets it. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 200, batch = "stone")
    public static void petrificationTakesTheShip(GameTestHelper h) {
        Deck deck = deck(h, true);
        ServerLevel level = h.getLevel();
        BlockPos land = BlockPos.containing(deck.world(deck.glyph()));
        h.runAfterDelay(5, () -> {
            SurfacePlane plane = SurfacePlane.of(deck.middle(), Direction.UP);
            Pt c = plane.toUV(deck.glyph());
            List<double[]> lines = new ArrayList<>();
            for (float[] f : GlyphStamp.placed(com.fimkov.witchsatelier.glyph.page.GlyphLibrary.byName("petrification"), 0, 0, 1.5, Math.PI / 2, false)) {
                double[] d = new double[f.length];
                for (int i = 0; i + 1 < f.length; i += 2) {
                    d[i] = c.x() + f[i];
                    d[i + 1] = c.y() + f[i + 1];
                }
                lines.add(d);
            }
            GlyphService.inscribe(level, plane, lines, null);
            if (GlyphService.activeSpells(level).isEmpty()) h.fail("petrification should be cast");
        });
        h.runAfterDelay(110, () -> {
            int ship = 0, deckLeft = 0, world = 0;
            for (BlockPos p : BlockPos.betweenClosed(deck.middle().offset(-6, -6, -6), deck.middle().offset(6, 6, 6))) {
                if (level.getBlockState(p).is(com.fimkov.witchsatelier.registry.ModBlocks.PETRIFIED.get())) ship++;
                if (level.getBlockState(p).is(Blocks.STONE)) deckLeft++;
            }
            for (BlockPos p : BlockPos.betweenClosed(land.offset(-6, -4, -6), land.offset(6, 6, 6)))
                if (level.getBlockState(p).is(com.fimkov.witchsatelier.registry.ModBlocks.PETRIFIED.get())) world++;
            if (ship < 50 || world > 0) h.fail("crystal on the ship " + ship + " (stone left " + deckLeft + "), in the world " + world);
            dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level)
                    .removeSubLevel(deck.ship(), dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.REMOVED);
        });
        h.runAfterDelay(116, () -> {
            var left = com.fimkov.witchsatelier.glyph.storage.GlyphLevelData.get(level).near(SurfacePlane.of(deck.middle(), Direction.UP),
                    SurfacePlane.of(deck.middle(), Direction.UP).toUV(deck.glyph()).x(), SurfacePlane.of(deck.middle(), Direction.UP).toUV(deck.glyph()).y(), 1);
            if (!left.isEmpty()) h.fail("a lost ship should take its ink along, left " + left.size());
            if (!GlyphService.activeSpells(level).isEmpty()) h.fail("a lost ship should take its spells along");
            h.succeed();
        });
    }

    /** Ink left where a new ship's blocks come to be kept (by a ship lost before 2.2.4) is gone when it is built. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 60, batch = "stale")
    public static void aNewShipStartsWithoutOldInk(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Deck first = deck(h, true);
        Deck[] next = new Deck[1];
        SurfacePlane plane = SurfacePlane.of(first.middle(), Direction.UP);
        Pt c = plane.toUV(first.glyph());
        h.runAfterDelay(2, () -> dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level)
                .removeSubLevel(first.ship(), dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.REMOVED));
        h.runAfterDelay(10, () -> {
            GlyphService.inscribe(level, plane, List.of(new double[]{c.x() - 1, c.y(), c.x() + 1, c.y()}), null);
            var data = com.fimkov.witchsatelier.glyph.storage.GlyphLevelData.get(level);
            if (data.near(plane, c.x(), c.y(), 1).isEmpty()) h.fail("the old ink should be there first");
            next[0] = deck(h, true);
            if (!next[0].middle().equals(first.middle())) h.fail("the new ship should be kept where the first was");
        });
        h.runAfterDelay(12, () -> {
            if (!com.fimkov.witchsatelier.glyph.storage.GlyphLevelData.get(level).near(plane, c.x(), c.y(), 1).isEmpty()) h.fail("the new ship has old ink on it");
            dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level)
                    .removeSubLevel(next[0].ship(), dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.REMOVED);
            h.succeed();
        });
    }

    /** A ship lost with a lamp still burning on it: the lamp goes out, and nothing touches the blocks of a ship that is gone. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 80, batch = "lost")
    public static void aShipLostWithItsLampBurning(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Deck deck = deck(h, true);
        ActiveSpell[] spell = new ActiveSpell[1];
        Vec3[] at = new Vec3[1];
        h.runAfterDelay(5, () -> spell[0] = stamp(h, deck, witch(h, InkType.CONJURING), "lantern"));
        h.runAfterDelay(30, () -> {
            at[0] = deck.world(deck.glyph());
            dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level)
                    .removeSubLevel(deck.ship(), dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.REMOVED);
        });
        h.runAfterDelay(50, () -> {
            if (GlyphService.activeSpells(level).contains(spell[0])) h.fail("the lamp should be out");
            int left = lights(level, BlockPos.containing(at[0]), 4);
            if (left != 0) h.fail("the lamp left " + left + " lights in the world");
            h.succeed();
        });
    }

    /** Quickening Soil on a ship grows the ship's crops. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 200, batch = "soil")
    public static void quickeningSoilGrowsTheShipsCrops(GameTestHelper h) {
        Deck deck = deck(h, true);
        ServerLevel level = h.getLevel();
        ActiveSpell[] spell = new ActiveSpell[1];
        List<BlockPos> crops = new ArrayList<>();
        h.runAfterDelay(5, () -> {
            for (int z = -2; z <= 2; z++) {
                BlockPos at = deck.middle().offset(2, 0, z);
                level.setBlock(at, Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7), 2);
                level.setBlock(at.above(), Blocks.WHEAT.defaultBlockState(), 2);
                crops.add(at.above());
            }
            spell[0] = stamp(h, deck, witch(h, InkType.CONJURING), "quickening_soil");
        });
        h.runAfterDelay(110, () -> {
            boolean grown = crops.stream().map(level::getBlockState).anyMatch(s -> s.is(Blocks.WHEAT)
                    && s.getValue(net.minecraft.world.level.block.CropBlock.AGE) > 1);
            if (!grown) h.fail("wheat on the ship should have grown: " + crops.stream().map(level::getBlockState).toList() + told(h, deck, spell[0]));
            sink(h, deck, spell[0]);
            h.succeed();
        });
    }

    /** A Floatglow Lamp on the land only hangs there: a ship that comes down over it is not held up. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 160, skyAccess = true, batch = "lamplift")
    public static void aLampDoesNotHoldUpAShip(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        ActiveSpell lamp = stamp(h, new Deck(null, h.absolutePos(new BlockPos(5, 0, 5))), witch(h, InkType.CONJURING), "floatglow_lamp");
        if (lamp == null) h.fail("the lamp should be cast");
        List<BlockPos> blocks = new ArrayList<>();
        for (int x = 3; x <= 7; x++) for (int z = 3; z <= 7; z++) {
            h.setBlock(x, 4, z, Blocks.STONE);
            blocks.add(h.absolutePos(new BlockPos(x, 4, z)));
        }
        BlockPos a = h.absolutePos(new BlockPos(3, 4, 3)), b = h.absolutePos(new BlockPos(7, 4, 7));
        ServerSubLevel ship = SubLevelAssemblyHelper.assembleBlocks(level, h.absolutePos(new BlockPos(5, 4, 5)), blocks,
                new BoundingBox3i(BlockPos.min(a, b), BlockPos.max(a, b)));
        double from = ship.logicalPose().position().y();
        h.runAfterDelay(80, () -> {
            double fell = from - ship.logicalPose().position().y();
            boolean lit = GlyphService.activeSpells(level).contains(lamp);
            GlyphService.stop(level, lamp);
            dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level)
                    .removeSubLevel(ship, dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.REMOVED);
            if (!lit) h.fail("the lamp should still burn");
            if (fell < 2.5) h.fail("the ship should have come down three blocks, came down " + fell);
            h.succeed();
        });
    }

    /** A Brushbuddy on a deck comes to ink being drawn on that deck, keeps its feet and does not slip through. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 260, batch = "brushbuddy")
    public static void aBrushbuddyWatchesInkOnItsShip(GameTestHelper h) {
        Deck deck = deck(h, true);
        ServerLevel level = h.getLevel();
        ServerPlayer witch = witch(h, InkType.CONJURING);
        var buddy = new com.fimkov.witchsatelier.entity.BrushbuddyEntity[1];
        h.runAfterDelay(5, () -> {
            Vec3 g = deck.world(deck.glyph());
            buddy[0] = com.fimkov.witchsatelier.registry.ModEntities.BRUSHBUDDY.get().create(level);
            buddy[0].moveTo(g.x + 2.6, g.y + 0.05, g.z, 0, 0);
            level.addFreshEntity(buddy[0]);
        });
        int[] watching = {0};
        var physics = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level).physicsSystem();
        h.onEachTick(() -> {
            if (watching[0] < 0) return;
            // held still: left to itself the deck now and then drops through the test's floor
            var body = physics.getPhysicsHandle(deck.ship());
            body.addLinearAndAngularVelocity(body.getLinearVelocity(new org.joml.Vector3d()).negate(), new org.joml.Vector3d());
            if (buddy[0] == null) return;
            com.fimkov.witchsatelier.entity.InkScent.drawn(witch, deck.glyph(), 0x3A2A78);
            Vec3 g = deck.world(deck.glyph()), at = buddy[0].position();
            boolean there = buddy[0].act() == com.fimkov.witchsatelier.entity.BrushbuddyEntity.Act.WATCH && Math.abs(at.y - g.y) < 0.3;
            watching[0] = there ? watching[0] + 1 : 0;
            if (watching[0] < 15 && h.getTick() < 240) return;
            boolean seen = watching[0] >= 15;
            watching[0] = -1;
            com.fimkov.witchsatelier.entity.InkScent.forget(witch.getUUID());
            buddy[0].discard();
            dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level)
                    .removeSubLevel(deck.ship(), dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.REMOVED);
            if (seen) h.succeed();
            else h.fail("it should come and watch on the deck, is at " + h.relativeVec(at) + " and the deck at " + h.relativeVec(g));
        });
    }

    /** Beast Repellent on a ship clears the ship's deck. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 120, batch = "repel")
    public static void aRepellentClearsTheShipsDeck(GameTestHelper h) {
        Deck deck = deck(h, true);
        ServerLevel level = h.getLevel();
        LivingEntity[] pig = new LivingEntity[1];
        ActiveSpell[] spell = new ActiveSpell[1];
        h.runAfterDelay(5, () -> {
            Vec3 g = deck.world(deck.glyph());
            pig[0] = EntityType.PIG.create(level);
            pig[0].moveTo(g.x + 1.5, g.y + 0.05, g.z, 0, 0);
            level.addFreshEntity(pig[0]);
            spell[0] = stamp(h, deck, witch(h, InkType.CONJURING), "beast_repellent");
        });
        h.runAfterDelay(60, () -> {
            double off = pig[0].position().distanceTo(deck.world(deck.glyph()));
            String told = told(h, deck, spell[0]);
            pig[0].discard();
            sink(h, deck, spell[0]);
            if (off < 4) h.fail("the pig should be driven off the deck, is " + off + " away" + told);
            h.succeed();
        });
    }

    private static Map<BlockPos, BlockState> look(ServerLevel level, BlockPos c) {
        Map<BlockPos, BlockState> m = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-5, -1, -5), c.offset(5, 8, 5))) m.put(p.immutable(), level.getBlockState(p));
        return m;
    }

    private static String changed(ServerLevel level, Map<BlockPos, BlockState> was) {
        Map<String, Integer> n = new java.util.TreeMap<>();
        was.forEach((p, s) -> {
            BlockState now = level.getBlockState(p);
            if (now != s) n.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(now.getBlock()).getPath(), 1, Integer::sum);
        });
        return n.toString();
    }

    /** With -Pshipsurvey=1: every library glyph on a deck of blocks and on a ship, side by side in the log. */
    @GameTestGenerator
    public static List<TestFunction> survey() {
        List<TestFunction> out = new ArrayList<>();
        if (System.getProperty("witchsatelier.shipsurvey", "").isEmpty()) return out;
        List<GlyphLibrary.Recipe> all = GlyphStamp.stampable();
        int i = 0;
        for (GlyphLibrary.Recipe r : all) for (boolean ship : new boolean[]{false, true}) {
            out.add(new TestFunction("survey" + i++ / 30, "survey_" + r.name() + (ship ? "_ship" : "_land"), NAMESPACE + ":empty", Rotation.NONE, 200, 0, true,
                    h -> surveyOne(h, r.name(), ship)));
        }
        return out;
    }

    private static void surveyOne(GameTestHelper h, String glyph, boolean ship) {
        Deck deck = deck(h, ship);
        ServerLevel level = h.getLevel();
        ServerPlayer player = witch(h, InkType.CONJURING);
        LivingEntity[] pig = new LivingEntity[1];
        Vec3[] at = new Vec3[1];
        ActiveSpell[] spell = new ActiveSpell[1];
        List<Map<BlockPos, BlockState>> was = new ArrayList<>();
        h.runAfterDelay(10, () -> {
            Vec3 g = deck.world(deck.glyph());
            pig[0] = EntityType.ZOMBIE.create(level);
            pig[0].moveTo(g.x + 0.6, g.y + 0.05, g.z + 0.3, 0, 0);
            ((net.minecraft.world.entity.Mob) pig[0]).setNoAi(false);
            level.addFreshEntity(pig[0]);
            at[0] = pig[0].position();
            was.add(look(level, deck.middle()));
            if (ship) was.add(look(level, BlockPos.containing(deck.world(Vec3.atCenterOf(deck.middle())))));
            spell[0] = stamp(h, deck, player, glyph);
        });
        double[] far = new double[2];
        for (int t = 11; t < 70; t++) h.runAfterDelay(t, () -> {
            far[0] = Math.max(far[0], pig[0].position().distanceTo(at[0]));
            far[1] = Math.max(far[1], pig[0].getY() - at[0].y);
        });
        h.runAfterDelay(70, () -> {
            boolean on = spell[0] != null && GlyphService.activeSpells(level).contains(spell[0]);
            StringBuilder fx = new StringBuilder();
            pig[0].getActiveEffects().forEach(e -> fx.append(e.getEffect().getRegisteredName().replace("minecraft:", "")).append(' '));
            LogUtils.getLogger().info("SURVEY {} {} read={} alive={} blocks={} world={} moved={} up={} hp={} fire={} fx=[{}] len={} wid={}", glyph, ship ? "SHIP" : "LAND",
                    spell[0] != null, on, changed(level, was.get(0)), ship ? changed(level, was.get(1)) : "-", String.format("%.1f", far[0]), String.format("%.1f", far[1]),
                    String.format("%.1f", pig[0].getHealth()), pig[0].isOnFire(), fx.toString().trim(),
                    spell[0] == null ? 0 : spell[0].fxLength, spell[0] == null ? 0 : spell[0].fxWidth);
            if (spell[0] != null) GlyphService.activeSpells(level).stream().filter(s -> s == spell[0]).findFirst().ifPresent(s -> s.stop(level, com.fimkov.witchsatelier.windowway.WindowwayService.Reason.ERASED));
            pig[0].discard();
            player.discard();
            if (deck.ship() != null) dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level)
                    .removeSubLevel(deck.ship(), dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.REMOVED);
            h.succeed();
        });
    }
}
