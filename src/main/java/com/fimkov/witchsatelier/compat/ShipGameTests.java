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
        // held still at first: Sable now and then lets a ship built this early fall through the test's floor
        for (int t = 1; t < 10; t++) h.runAfterDelay(t, () -> {
            if (sub.isRemoved()) return;
            var body = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(h.getLevel()).physicsSystem().getPhysicsHandle(sub);
            body.addLinearAndAngularVelocity(body.getLinearVelocity(new org.joml.Vector3d()).negate(), body.getAngularVelocity(new org.joml.Vector3d()).negate());
        });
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

    /** Tetia's Cloud lies in the world, so on a ship there is none: no block of it on the ship or beside it. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 120, batch = "cloud")
    public static void noCloudSwellsOnAShip(GameTestHelper h) {
        Deck deck = deck(h, true);
        ActiveSpell[] spell = new ActiveSpell[1];
        h.runAfterDelay(5, () -> spell[0] = stamp(h, deck, witch(h, InkType.CONJURING), "tetias_cloud"));
        h.runAfterDelay(60, () -> {
            if (spell[0] == null || !com.fimkov.witchsatelier.spell.CloudBed.asked(spell[0].program)) h.fail("the glyph should be read on a ship");
            int n = 0;
            for (BlockPos c : new BlockPos[]{deck.middle(), BlockPos.containing(deck.world(deck.glyph()))})
                for (BlockPos p : BlockPos.betweenClosed(c.offset(-6, -3, -6), c.offset(6, 5, 6)))
                    if (h.getLevel().getBlockState(p).is(com.fimkov.witchsatelier.registry.ModBlocks.CLOUD.get())) n++;
            sink(h, deck, spell[0]);
            if (n != 0) h.fail("cloud blocks on or by the ship: " + n);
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

    // ---- ink on blocks that become a ship, and on a ship taken apart ----

    /** The deck of {@link #deck} still lying in the world, to be drawn on before {@link #launch}. */
    private static Deck slip(GameTestHelper h) {
        return deck(h, false);
    }

    /** Builds a ship of the deck's blocks from x0 to x1 (the whole deck: 2 to 8) and whatever stands on them, as Sable's own commands do. */
    private static Deck launch(GameTestHelper h, int x0, int x1) {
        List<BlockPos> blocks = new ArrayList<>();
        BlockPos a = h.absolutePos(new BlockPos(x0, 1, 2)), b = h.absolutePos(new BlockPos(x1, 6, 8));
        BlockPos min = BlockPos.min(a, b), max = BlockPos.max(a, b);
        for (BlockPos p : BlockPos.betweenClosed(min, max)) if (!h.getLevel().getBlockState(p).isAir()) blocks.add(p.immutable());
        BlockPos middle = h.absolutePos(new BlockPos(5, 1, 5));
        ServerSubLevel sub = SubLevelAssemblyHelper.assembleBlocks(h.getLevel(), blocks.get(0), blocks, new BoundingBox3i(min, max));
        return new Deck(sub, BlockPos.containing(sub.logicalPose().transformPositionInverse(Vec3.atCenterOf(middle))));
    }

    /** Takes a ship apart onto the land as Create Aeronautics does: its middle to {@code goal}, turned. */
    private static com.fimkov.witchsatelier.glyph.Turn land(GameTestHelper h, Deck deck, BlockPos goal, Rotation turned) {
        ServerLevel level = h.getLevel();
        List<BlockPos> blocks = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(deck.middle().offset(-8, -3, -8), deck.middle().offset(8, 10, 8)))
            if (!level.getBlockState(p).isAir()) blocks.add(p.immutable());
        var way = new SubLevelAssemblyHelper.AssemblyTransform(deck.middle(), goal, turned == Rotation.NONE ? 0 : 4 - turned.ordinal(), turned, level);
        SubLevelAssemblyHelper.moveBlocks(level, way, blocks);
        return com.fimkov.witchsatelier.glyph.Turn.of(way::apply, deck.middle());
    }

    private static com.fimkov.witchsatelier.glyph.storage.GlyphLevelData ink(GameTestHelper h) {
        return com.fimkov.witchsatelier.glyph.storage.GlyphLevelData.get(h.getLevel());
    }

    /** Every line on the blocks round {@code middle}: its points in the world of blocks, with what it is, in the order drawn. */
    private static List<String> lines(GameTestHelper h, BlockPos middle, java.util.function.UnaryOperator<Vec3> way) {
        List<String> out = new ArrayList<>();
        for (long id : new java.util.TreeSet<>(ink(h).ids())) {
            var s = ink(h).get(id);
            SurfacePlane plane = ink(h).planeOf(id);
            if (plane.toWorld(s.u(0), s.v(0), 0).distanceTo(Vec3.atCenterOf(middle)) > 12) continue;
            StringBuilder sb = new StringBuilder(s.ink() + " " + s.author() + " " + s.state() + " " + s.width() + " wear" + java.util.Arrays.hashCode(ink(h).wear(id)));
            for (int i = 0; i < s.size(); i++) {
                Vec3 at = way.apply(plane.toWorld(s.u(i), s.v(i), 0));
                // hundredths of a block, from the middle
                sb.append(String.format(" %d,%d,%d", Math.round(at.x * 100), Math.round(at.y * 100), Math.round(at.z * 100)));
            }
            out.add(sb.toString());
        }
        return out;
    }

    private static void same(GameTestHelper h, String when, List<String> was, List<String> now) {
        if (was.size() != now.size()) h.fail(when + ": " + was.size() + " lines were drawn, " + now.size() + " are there");
        for (int i = 0; i < was.size(); i++) if (!near(was.get(i), now.get(i))) h.fail(when + ": line " + i + " was " + was.get(i) + " is " + now.get(i));
    }

    /** The same line, but for a hundredth of a block of rounding. */
    private static boolean near(String a, String b) {
        String[] x = a.split("[ ,]"), y = b.split("[ ,]");
        if (x.length != y.length) return false;
        for (int i = 0; i < x.length; i++) {
            if (x[i].equals(y[i])) continue;
            if (i < 5 || Math.abs(Long.parseLong(x[i]) - Long.parseLong(y[i])) > 1) return false;
        }
        return true;
    }

    private static void rideAndLand(GameTestHelper h, Rotation turned) {
        ServerLevel level = h.getLevel();
        Deck[] deck = {slip(h)};
        BlockPos stood = deck[0].middle();
        // held where it was built: Sable now and then lets a ship built this early fall through the test's floor
        h.onEachTick(() -> {
            if (deck[0].ship() == null || deck[0].ship().isRemoved()) return;
            var body = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level).physicsSystem().getPhysicsHandle(deck[0].ship());
            body.addLinearAndAngularVelocity(body.getLinearVelocity(new org.joml.Vector3d()).negate(), body.getAngularVelocity(new org.joml.Vector3d()).negate());
        });
        ActiveSpell[] spell = {stamp(h, deck[0], witch(h, InkType.CONJURING), "floatglow_lamp")};
        if (spell[0] == null) h.fail("the lamp should be cast");
        // on the deck's side, unread ink of another kind; on its top a spent line
        SurfacePlane side = SurfacePlane.of(h.absolutePos(new BlockPos(8, 1, 5)), Direction.EAST);
        Pt c = side.toUV(Vec3.atCenterOf(h.absolutePos(new BlockPos(8, 1, 5))));
        java.util.UUID other = new java.util.UUID(7, 7);
        GlyphService.inkWithoutReading(level, side, List.of(new double[]{c.x() - 1.2, c.y() - 0.2, c.x() + 0.3, c.y() + 0.1, c.x() + 1.4, c.y() + 0.3}), InkType.INVISIBLE, other);
        SurfacePlane top = SurfacePlane.of(stood, Direction.UP);
        Pt t = top.toUV(deck[0].glyph());
        var spent = GlyphService.inkWithoutReading(level, top, List.of(new double[]{t.x() + 2.2, t.y() + 2, t.x() + 2.9, t.y() + 2.4}), InkType.LASTING, other).get(0);
        ink(h).setState(spent.id(), com.fimkov.witchsatelier.glyph.surface.StrokeState.SPENT, 0);
        long worn = spell[0].strokes.iterator().next();
        byte[] wear = new byte[ink(h).get(worn).size()];
        for (int i = 0; i < wear.length; i++) wear[i] = (byte) (i % 5);
        ink(h).setWear(worn, wear);

        List<String>[] was = new List[1];
        int[] left = new int[1];
        com.fimkov.witchsatelier.glyph.Turn[] way = new com.fimkov.witchsatelier.glyph.Turn[1];
        h.runAfterDelay(12, () -> {
            was[0] = lines(h, stood, p -> p.subtract(Vec3.atCenterOf(stood)));
            left[0] = spell[0].ticksLeft;
            deck[0] = launch(h, 2, 8);
            if (!lines(h, stood, p -> p).isEmpty()) h.fail("no ink should be left where the ship was built");
            same(h, "built", was[0], lines(h, deck[0].middle(), p -> p.subtract(Vec3.atCenterOf(deck[0].middle()))));
        });
        // long enough for the wash sweep (once a second) and the clean-up of the ship's new plot
        h.runAfterDelay(60, () -> {
            same(h, "sailing", was[0], lines(h, deck[0].middle(), p -> p.subtract(Vec3.atCenterOf(deck[0].middle()))));
            if (!GlyphService.activeSpells(level).contains(spell[0])) h.fail("the lamp should burn on" + told(h, deck[0], spell[0]));
            if (Math.abs(left[0] - spell[0].ticksLeft - 48) > 2) h.fail("the lamp should keep its time: had " + left[0] + ", has " + spell[0].ticksLeft);
            if (!Ships.onShip(level, BlockPos.containing(spell[0].program.origin().subtract(0, 0.2, 0)))) h.fail("the lamp should be on the ship");
            int kept = lights(level, deck[0].middle(), 6), world = lights(level, BlockPos.containing(deck[0].world(deck[0].glyph())), 5);
            if (kept != 1 || world != 1) h.fail("one light on the ship and one round it, not " + kept + " and " + world + ": the lamp is seen at "
                    + deck[0].world(deck[0].glyph()) + " in " + level.getBlockState(BlockPos.containing(deck[0].world(deck[0].glyph()))) + ", was drawn at " + Vec3.atCenterOf(stood) + told(h, deck[0], spell[0]));
            way[0] = land(h, deck[0], stood.above(2), turned);
            if (!lines(h, deck[0].middle(), p -> p).isEmpty()) h.fail("no ink should be left on the ship taken apart");
        });
        h.runAfterDelay(110, () -> {
            if (!deck[0].ship().isRemoved()) h.fail("a ship with no blocks should be gone");
            BlockPos at = stood.above(2);
            same(h, "landed", was[0].stream().toList(), lines(h, at, p -> unturn(way[0], p.subtract(Vec3.atCenterOf(at)))));
            if (!GlyphService.activeSpells(level).contains(spell[0])) h.fail("the lamp should burn on, on land");
            if (Ships.onShip(level, BlockPos.containing(spell[0].program.origin().subtract(0, 0.2, 0)))) h.fail("the lamp should be back on land");
            int n = lights(level, at, 6);
            if (n != 1) h.fail("one light over the deck set down, not " + n);
            // still a glyph to whoever reads it
            String read = GlyphService.describeAround(level, spell[0].plane, spell[0].strokes.stream().max(java.util.Comparator.comparingDouble(id -> ink(h).get(id).length())).orElseThrow());
            if (!read.toLowerCase().contains("light")) h.fail("the lamp's ink should still read as one: " + read);
            GlyphService.stop(level, spell[0]);
            if (lights(level, at, 6) != 0) h.fail("stopped, the lamp should take its light along");
            GlyphService.eraseArea(level, Vec3.atCenterOf(at), 12);
            h.succeed();
        });
    }

    /** The way back of {@code way}'s turning. */
    private static Vec3 unturn(com.fimkov.witchsatelier.glyph.Turn way, Vec3 v) {
        return new Vec3(v.dot(Vec3.atLowerCornerOf(way.x())), v.dot(Vec3.atLowerCornerOf(way.y())), v.dot(Vec3.atLowerCornerOf(way.z())));
    }

    /**
     * Ink drawn before the ship is built goes onto it, on every face, with its state, wear, author and kind, and a lit
     * lamp burns on; taken apart, all of it is back on the land.
     */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 160, skyAccess = true, batch = "ride0")
    public static void inkRidesOntoAShipAndBack(GameTestHelper h) {
        rideAndLand(h, Rotation.NONE);
    }

    /** The same, set down turned a quarter: the ink is turned with its blocks. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 160, skyAccess = true, batch = "ride1")
    public static void inkComesBackTurned(GameTestHelper h) {
        rideAndLand(h, Rotation.CLOCKWISE_90);
    }

    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 160, skyAccess = true, batch = "ride2")
    public static void inkComesBackTurnedTheOtherWay(GameTestHelper h) {
        rideAndLand(h, Rotation.COUNTERCLOCKWISE_90);
    }

    /** A glyph half on the ship and half on the quay is cut at the edge: its spell ends, each half stays with its blocks. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 80, skyAccess = true, batch = "parted")
    public static void aGlyphAcrossTheEdgeIsCut(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Deck quay = slip(h);
        ActiveSpell spell = stamp(h, quay, witch(h, InkType.CONJURING), "floatglow_lamp");
        if (spell == null) h.fail("the lamp should be cast");
        Deck[] ship = new Deck[1];
        h.runAfterDelay(10, () -> {
            ship[0] = launch(h, 2, 4);
            if (GlyphService.activeSpells(level).contains(spell)) h.fail("a glyph torn in two should go out");
        });
        h.runAfterDelay(45, () -> {
            int here = 0, there = 0;
            for (long id : ink(h).ids()) {
                var s = ink(h).get(id);
                SurfacePlane plane = ink(h).planeOf(id);
                for (int i = 0; i < s.size(); i++) {
                    if (level.getBlockState(plane.blockAt(s.u(i), s.v(i))).isAir()) h.fail("ink over nothing");
                    if (plane.toWorld(s.u(i), s.v(i), 0).distanceTo(quay.glyph()) < 5) here++;
                    else there++;
                }
                if (s.state() != com.fimkov.witchsatelier.glyph.surface.StrokeState.IDLE) h.fail("half a glyph should be dark, is " + s.state());
            }
            if (here < 20 || there < 20) h.fail("ink on both halves, not " + here + " and " + there + " points");
            if (!GlyphService.activeSpells(level).isEmpty()) h.fail("half a glyph should do nothing");
            if (lights(level, quay.middle(), 6) != 0) h.fail("the lamp should have taken its light along");
            sinkShip(h, ship[0]);
            GlyphService.eraseArea(level, quay.glyph(), 8);
            h.succeed();
        });
    }

    private static void sinkShip(GameTestHelper h, Deck deck) {
        dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(h.getLevel())
                .removeSubLevel(deck.ship(), dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.REMOVED);
    }

    /** A ship that breaks in two takes each glyph along with the part it is on, and the other part keeps nothing of it. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 100, skyAccess = true, batch = "split")
    public static void inkGoesWithItsHalfOfAShip(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ActiveSpell spell = stamp(h, slip(h), witch(h, InkType.CONJURING), "floatglow_lamp");
        if (spell == null) h.fail("the lamp should be cast");
        Deck[] ship = new Deck[2];
        List<String>[] was = new List[1];
        h.runAfterDelay(5, () -> ship[0] = launch(h, 2, 8));
        h.runAfterDelay(10, () -> {
            BlockPos m = ship[0].middle();
            was[0] = lines(h, m, p -> p.subtract(Vec3.atCenterOf(m)));
            // all of the deck but its last row
            BlockPos lo = m.offset(-3, 0, -3), hi = m.offset(2, 5, 3);
            List<BlockPos> part = new ArrayList<>();
            for (BlockPos p : BlockPos.betweenClosed(lo, hi)) if (!level.getBlockState(p).isAir()) part.add(p.immutable());
            ServerSubLevel off = SubLevelAssemblyHelper.assembleBlocks(level, m, part, new BoundingBox3i(lo, hi));
            ship[1] = new Deck(off, off.getPlot().getCenterBlock());
            if (!lines(h, m, p -> p).isEmpty()) h.fail("no ink should be left on the half without the glyph");
        });
        h.runAfterDelay(50, () -> {
            BlockPos m = ship[1].middle();
            same(h, "split", was[0], lines(h, m, p -> p.subtract(Vec3.atCenterOf(m))));
            if (!GlyphService.activeSpells(level).contains(spell)) h.fail("the lamp should burn on");
            if (lights(level, m, 6) != 1) h.fail("one light on the half with the lamp, not " + lights(level, m, 6));
            if (lights(level, ship[0].middle(), 6) != 0) h.fail("no light should be left on the other half");
            GlyphService.stop(level, spell);
            GlyphService.eraseStrokes(level, List.copyOf(spell.strokes));
            sinkShip(h, ship[1]);
            sinkShip(h, ship[0]);
            h.succeed();
        });
    }

    /** Old ink waiting where a new ship is kept is rubbed out, the ink the ship brings along is not. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 80, skyAccess = true, batch = "stale2")
    public static void theShipsOwnInkOutlivesTheOld(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Deck first = deck(h, true);
        SurfacePlane plane = SurfacePlane.of(first.middle(), Direction.UP);
        Pt c = plane.toUV(first.glyph());
        h.runAfterDelay(2, () -> sinkShip(h, first));
        Deck[] next = new Deck[1];
        ActiveSpell[] spell = new ActiveSpell[1];
        h.runAfterDelay(10, () -> {
            GlyphService.inkWithoutReading(level, plane, List.of(new double[]{c.x() - 1, c.y(), c.x() + 1, c.y()}), InkType.CONJURING, new java.util.UUID(9, 9));
            spell[0] = stamp(h, slip(h), witch(h, InkType.CONJURING), "lantern");
            next[0] = launch(h, 2, 8);
        });
        h.runAfterDelay(50, () -> {
            for (long id : ink(h).ids()) if (ink(h).get(id).author().equals(new java.util.UUID(9, 9))) h.fail("the new ship has old ink on it");
            if (!GlyphService.activeSpells(level).contains(spell[0])) h.fail("the lantern should shine on");
            for (long id : spell[0].strokes) if (ink(h).get(id) == null) h.fail("the lantern lost ink");
            if (lights(level, next[0].middle(), 6) != 1) h.fail("the lantern should light the ship");
            sink(h, next[0], spell[0]);
            h.succeed();
        });
    }

    /**
     * An open Windowway in a wall that becomes a ship's shuts: the wall is whole on the ship, the network keeps no
     * station for it and the window that looked at it looks at nothing. Back on land its ink opens it again.
     */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 160, skyAccess = true, batch = "window")
    public static void aWindowShutsWhenItsWallSails(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        for (int y = 1; y <= 5; y++) for (int z = 2; z <= 8; z++) {
            h.setBlock(1, y, z, Blocks.OAK_PLANKS);
            h.setBlock(9, y, z, Blocks.OAK_PLANKS);
        }
        java.util.UUID who = java.util.UUID.randomUUID();
        SurfacePlane sails = SurfacePlane.of(h.absolutePos(new BlockPos(1, 3, 5)), Direction.EAST), stays = SurfacePlane.of(h.absolutePos(new BlockPos(9, 3, 5)), Direction.WEST);
        marked(h, sails, h.absoluteVec(new Vec3(2, 3, 5.5)), who);
        marked(h, stays, h.absoluteVec(new Vec3(9, 3, 5.5)), who);
        var net = com.fimkov.witchsatelier.windowway.WindowwayNetwork.get(level.getServer());
        String[] mark = new String[1];
        Deck[] ship = new Deck[1];
        BlockPos goal = h.absolutePos(new BlockPos(1, 3, 5));
        h.runAfterDelay(20, () -> {
            ActiveSpell a = windowOn(h, sails), b = windowOn(h, stays);
            if (a == null || b == null) h.fail("both windows should be lit");
            mark[0] = a.windowMark;
            var fa = com.fimkov.witchsatelier.windowway.WindowwayService.frameOf(a);
            if (mark[0].isEmpty() || fa == null || fa.link() < 0) h.fail("the windows should be open: mark '" + mark[0] + "' " + fa);
            if (net.withMark(mark[0]).size() != 2) h.fail("two stations first, not " + net.withMark(mark[0]).size());
            if (gaps(h) == 0) h.fail("the walls should be hollowed");
            List<BlockPos> blocks = new ArrayList<>();
            for (int y = 1; y <= 5; y++) for (int z = 2; z <= 8; z++) blocks.add(h.absolutePos(new BlockPos(1, y, z)));
            BlockPos lo = h.absolutePos(new BlockPos(1, 1, 2)), hi = h.absolutePos(new BlockPos(1, 5, 8));
            ServerSubLevel sub = SubLevelAssemblyHelper.assembleBlocks(level, goal, blocks, new BoundingBox3i(BlockPos.min(lo, hi), BlockPos.max(lo, hi)));
            ship[0] = new Deck(sub, sub.getPlot().getCenterBlock());
        });
        h.runAfterDelay(50, () -> {
            int planks = 0;
            for (BlockPos p : BlockPos.betweenClosed(ship[0].middle().offset(-6, -6, -6), ship[0].middle().offset(6, 6, 6))) {
                if (level.getBlockState(p).is(Blocks.OAK_PLANKS)) planks++;
                else if (!level.getBlockState(p).isAir()) h.fail("the ship should be planks alone, has " + level.getBlockState(p));
            }
            if (planks != 35) h.fail("the whole wall should sail, " + planks + " of 35 planks do");
            if (gaps(h) != 0) h.fail("no wall should be hollow with one window gone");
            if (net.withMark(mark[0]).size() != 1) h.fail("one station should be left, not " + net.withMark(mark[0]).size());
            ActiveSpell b = windowOn(h, stays);
            if (b == null || com.fimkov.witchsatelier.windowway.WindowwayService.frameOf(b).link() >= 0) h.fail("the window left should look at nothing");
            for (ActiveSpell s : GlyphService.activeSpells(level))
                if (s != b && com.fimkov.witchsatelier.windowway.WindowwayService.frameOf(s) != null) h.fail("no window should be open on the ship");
            land(h, ship[0], goal, Rotation.NONE);
        });
        h.runAfterDelay(90, () -> {
            ActiveSpell a = windowOn(h, sails);
            var f = a == null ? null : com.fimkov.witchsatelier.windowway.WindowwayService.frameOf(a);
            if (f == null || f.link() < 0) h.fail("set down, the window should open again: " + (a == null ? "no spell" : a.program.summary()));
            if (net.withMark(mark[0]).size() != 2) h.fail("two stations again, not " + net.withMark(mark[0]).size());
            GlyphService.eraseArea(level, h.absoluteVec(new Vec3(5, 3, 5)), 12);
            h.runAfterDelay(5, () -> {
                if (!net.withMark(mark[0]).isEmpty()) h.fail("rubbed out, no station should be left");
                h.succeed();
            });
        });
    }

    /**
     * The same through Create Aeronautics' own assembler, which must take the hollowed wall along instead of finding
     * it unmovable, and its own way of taking a ship apart, turned. Put its jar and Create's into
     * run-gametest-sable/mods to have it run; without them there is nothing to test.
     */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 160, skyAccess = true, batch = "aeronautics")
    public static void createAeronauticsTakesAWindowedWallWhole(GameTestHelper h) {
        if (!net.neoforged.fml.ModList.get().isLoaded("simulated")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        for (int y = 2; y <= 6; y++) for (int z = 3; z <= 7; z++) h.setBlock(5, y, z, Blocks.OAK_PLANKS);
        BlockPos middle = h.absolutePos(new BlockPos(5, 4, 5));
        java.util.UUID who = java.util.UUID.randomUUID();
        SurfacePlane wall = SurfacePlane.of(middle, Direction.EAST);
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        marked(h, wall, h.absoluteVec(new Vec3(6, 4.5, 5.5)), who);
        SurfacePlane floor = SurfacePlane.of(h.absolutePos(new BlockPos(8, 0, 5)), Direction.UP);
        marked(h, floor, h.absoluteVec(new Vec3(8.5, 1, 5.5)), who);
        net.minecraft.world.phys.AABB all = net.minecraft.world.phys.AABB.encapsulatingFullBlocks(h.absolutePos(new BlockPos(5, 2, 3)), h.absolutePos(new BlockPos(5, 6, 7)));
        dev.ryanhcode.sable.sublevel.SubLevel[] ship = new dev.ryanhcode.sable.sublevel.SubLevel[1];
        BlockPos[] at = new BlockPos[1];
        h.runAfterDelay(20, () -> {
            if (gaps(h) == 0) h.fail("the window should be open first");
            try {
                var glue = Class.forName("com.simibubi.create.content.contraptions.glue.SuperGlueEntity")
                        .getConstructor(net.minecraft.world.level.Level.class, net.minecraft.world.phys.AABB.class).newInstance(level, all);
                level.addFreshEntity((net.minecraft.world.entity.Entity) glue);
                Object made = Class.forName("dev.simulated_team.simulated.util.SimAssemblyHelper")
                        .getMethod("assembleFromSingleBlock", net.minecraft.world.level.Level.class, BlockPos.class, BlockPos.class, boolean.class, boolean.class)
                        .invoke(null, level, middle, h.absolutePos(new BlockPos(5, 2, 3)), true, true);
                if (made == null) h.fail("no ship was built");
                ship[0] = (dev.ryanhcode.sable.sublevel.SubLevel) made.getClass().getMethod("subLevel").invoke(made);
                at[0] = middle.offset((BlockPos) made.getClass().getMethod("offset").invoke(made));
            } catch (java.lang.reflect.InvocationTargetException e) {
                h.fail("Create Aeronautics refused: " + e.getCause());
            } catch (ReflectiveOperationException e) {
                h.fail("Create Aeronautics changed: " + e);
            }
        });
        h.runAfterDelay(50, () -> {
            if (planks(level, at[0]) != 25) h.fail("the whole wall should sail, " + planks(level, at[0]) + " of 25 planks do");
            if (planks(level, middle) != 0 || gaps(h) != 0) h.fail("nothing of the wall should be left behind");
            try {
                Class.forName("dev.simulated_team.simulated.util.SimAssemblyHelper")
                        .getMethod("disassembleSubLevel", net.minecraft.world.level.Level.class, dev.ryanhcode.sable.sublevel.SubLevel.class, BlockPos.class, BlockPos.class, Rotation.class, boolean.class)
                        .invoke(null, level, ship[0], at[0], middle, Rotation.CLOCKWISE_90, false);
            } catch (ReflectiveOperationException e) {
                h.fail("taking the ship apart failed: " + (e.getCause() == null ? e : e.getCause()));
            }
        });
        h.runAfterDelay(90, () -> {
            ActiveSpell a = GlyphService.activeSpells(level).stream().filter(s -> s.plane != null && s.plane.face() != Direction.UP
                    && s.program.origin().distanceTo(Vec3.atCenterOf(middle)) < 3).findFirst().orElse(null);
            var f = a == null ? null : com.fimkov.witchsatelier.windowway.WindowwayService.frameOf(a);
            if (f == null || f.link() < 0) h.fail("set down, the window should open again" + (a == null ? ", no spell" : ": " + a.program.summary()));
            if (a.plane.face().getAxis() != Direction.Axis.Z) h.fail("the wall was turned a quarter, its window faces " + a.plane.face());
            GlyphService.eraseArea(level, Vec3.atCenterOf(middle), 12);
            h.runAfterDelay(5, () -> {
                if (planks(level, middle) != 25) h.fail("the wall should be whole again");
                h.succeed();
            });
        });
    }

    private static int planks(ServerLevel level, BlockPos middle) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(middle.offset(-4, -4, -4), middle.offset(4, 4, 4))) if (level.getBlockState(p).is(Blocks.OAK_PLANKS)) n++;
        return n;
    }

    private static void marked(GameTestHelper h, SurfacePlane plane, Vec3 at, java.util.UUID who) {
        var g = new com.fimkov.witchsatelier.gametest.GlyphSketch(plane.toUV(at), 2.0).ring(0, 362)
                .centerSign(com.fimkov.witchsatelier.glyph.model.SignType.WINDOW, 1.1)
                .signs(com.fimkov.witchsatelier.glyph.model.SignType.COLUMN, 2, com.fimkov.witchsatelier.glyph.model.Orientation.OUTWARD, 0.4, 90);
        var drawn = GlyphService.inkWithoutReading(h.getLevel(), plane, g.strokes, InkType.CONJURING, who);
        for (var s : drawn) ink(h).setState(s.id(), com.fimkov.witchsatelier.glyph.surface.StrokeState.ACTIVE, 0xFFFFFF);
        GlyphService.rescanLitGlyphs(h.getLevel());
    }

    private static ActiveSpell windowOn(GameTestHelper h, SurfacePlane plane) {
        return GlyphService.activeSpells(h.getLevel()).stream().filter(s -> plane.equals(s.plane)).findFirst().orElse(null);
    }

    private static int gaps(GameTestHelper h) {
        int n = 0;
        for (int x = 0; x <= 10; x++) for (int y = 0; y <= 8; y++) for (int z = 0; z <= 10; z++)
            if (h.getBlockState(new BlockPos(x, y, z)).is(com.fimkov.witchsatelier.registry.ModBlocks.WINDOWWAY_GAP.get())) n++;
        return n;
    }

    /** Blocks a spell or an artifact conjured for a while do not become real by being built into a ship. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 100, skyAccess = true, batch = "conjured")
    public static void conjuredBlocksStayConjuredOnAShip(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        slip(h);
        // one stands in the air on the deck, one in place of a block of the deck
        com.fimkov.witchsatelier.util.TimedBlocks.set(level, h.absolutePos(new BlockPos(5, 2, 5)), Blocks.GOLD_BLOCK.defaultBlockState(), 40);
        com.fimkov.witchsatelier.util.TimedBlocks.set(level, h.absolutePos(new BlockPos(3, 1, 3)), Blocks.MAGMA_BLOCK.defaultBlockState(), 40);
        Deck[] ship = new Deck[1];
        h.runAfterDelay(5, () -> {
            ship[0] = launch(h, 2, 8);
            if (!level.getBlockState(ship[0].middle().above()).is(Blocks.GOLD_BLOCK)) h.fail("the block raised should sail");
        });
        h.runAfterDelay(60, () -> {
            if (!level.getBlockState(ship[0].middle().above()).isAir()) h.fail("the block raised should be gone when its time is up");
            BlockState under = level.getBlockState(ship[0].middle().offset(-2, 0, -2));
            if (!under.is(Blocks.STONE)) h.fail("the deck should be stone again, is " + under);
            sinkShip(h, ship[0]);
            h.succeed();
        });
    }

    /** Rising Earth on a deck, its pillar built into the ship with it: the pillar still belongs to the spell. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 120, skyAccess = true, batch = "pillar")
    public static void aRaisedPillarSailsWithItsGlyph(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ActiveSpell spell = stamp(h, slip(h), witch(h, InkType.CONJURING), "rising_earth");
        if (spell == null) h.fail("rising earth should be cast");
        Deck[] ship = new Deck[1];
        h.runAfterDelay(30, () -> {
            if (!h.getBlockState(new BlockPos(5, 2, 5)).is(Blocks.STONE)) h.fail("the pillar should be up first");
            ship[0] = launch(h, 2, 8);
        });
        h.runAfterDelay(50, () -> {
            if (!GlyphService.activeSpells(level).contains(spell)) h.fail("the spell should run on" + told(h, ship[0], spell));
            if (!level.getBlockState(ship[0].middle().above()).is(Blocks.STONE)) h.fail("the pillar should stand on the ship");
            GlyphService.stop(level, spell);
            if (!level.getBlockState(ship[0].middle().above()).isAir()) h.fail("the pillar should go with its spell");
            sinkShip(h, ship[0]);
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
