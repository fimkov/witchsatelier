package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.DragonBody;
import com.fimkov.witchsatelier.entity.DragonBreak;
import com.fimkov.witchsatelier.entity.DragonProbe;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Mood;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.spell.CloudBed;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.Set;

/** The labyrinth dragon, each time in a walled court of 48 blocks with a piece of the city built in it. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class DragonGameTests {
    private DragonGameTests() {}

    private static final String TOWN = "dragon_town", BATCH = "labyrinth_dragon";

    private static void box(GameTestHelper h, int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++)
            h.getLevel().setBlock(h.absolutePos(new BlockPos(x, y, z)), b.defaultBlockState(), 2);
    }

    private static void ground(GameTestHelper h) {
        box(h, 0, 0, 0, 47, 0, 47, Blocks.STONE);
    }

    /** Nine flat-roofed houses of uneven height with streets of seven between them. */
    private static void town(GameTestHelper h) {
        ground(h);
        int[] high = {4, 9, 6, 11, 3, 8, 5, 12, 7};
        for (int i = 0; i < 9; i++) {
            int x = 7 + i % 3 * 14, z = 7 + i / 3 * 14;
            box(h, x, 1, z, x + 6, high[i], z + 6, Blocks.STONE_BRICKS);
        }
    }

    private static LabyrinthDragonEntity dragon(GameTestHelper h, double x, double y, double z, float yaw) {
        LabyrinthDragonEntity d = ModEntities.LABYRINTH_DRAGON.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(x, y, z));
        d.moveTo(at.x, at.y, at.z, yaw, 0);
        d.setYBodyRot(yaw);
        d.setYHeadRot(yaw);
        d.guard(h.absolutePos(new BlockPos(24, 1, 24)), 25);
        h.getLevel().addFreshEntity(d);
        return d;
    }

    private static ServerPlayer witch(GameTestHelper h, double x, double y, double z) {
        @SuppressWarnings("removal") ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        put(h, p, x, y, z);
        return p;
    }

    private static void put(GameTestHelper h, ServerPlayer p, double x, double y, double z) {
        Vec3 at = h.absoluteVec(new Vec3(x, y, z));
        p.moveTo(at.x, at.y, at.z, 0, 0);
        p.setDeltaMovement(Vec3.ZERO);
    }

    private static void sound(GameTestHelper h, Holder<GameEvent> what, LivingEntity by, Vec3 at) {
        h.getLevel().gameEvent(by, what, h.absoluteVec(at));
    }

    private static void shoot(LabyrinthDragonEntity d, ServerPlayer p, float amount) {
        d.invulnerableTime = 0;
        d.hurt(d.damageSources().arrow(new Arrow(d.level(), p, new ItemStack(Items.ARROW), null), p), amount);
    }

    private static void hit(LabyrinthDragonEntity d, ServerPlayer p, float amount) {
        d.invulnerableTime = 0;
        d.hurt(d.damageSources().playerAttack(p), amount);
    }

    private static void end(GameTestHelper h, LabyrinthDragonEntity d, ServerPlayer... players) {
        d.discard();
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    private static boolean open(GameTestHelper h, Vec3 a, Vec3 b, LivingEntity e) {
        return h.getLevel().clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e)).getType() == HitResult.Type.MISS;
    }

    private static String tell(GameTestHelper h, LabyrinthDragonEntity d) {
        return DragonProbe.plan(d) + " " + d.mood() + " " + d.act() + " at " + h.relativeVec(d.position());
    }

    // ------------------------------------------------------------------------------------------------ its senses

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 120)
    public static void theDragonSeesInTheOpen(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 8.5, 0);
        ServerPlayer p = witch(h, 24.5, 1, 32.5);
        h.startSequence().thenWaitUntil(() -> {
            if (!DragonProbe.sees(d, p) || d.mood() != Mood.HUNTING) h.fail("it should see a witch before it: " + tell(h, d));
        }).thenExecute(() -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 160)
    public static void theDragonDoesNotSeeThroughAWall(GameTestHelper h) {
        ground(h);
        box(h, 0, 1, 20, 47, 24, 21, Blocks.STONE);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 8.5, 0);
        ServerPlayer p = witch(h, 24.5, 1, 26.5);
        h.onEachTick(() -> { if (DragonProbe.sees(d, p) || DragonProbe.after(d, p)) h.fail("it sees through a wall"); });
        h.runAfterDelay(130, () -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 160)
    public static void aSneakingWitchBehindAHouseIsNotFound(GameTestHelper h) {
        ground(h);
        box(h, 14, 1, 20, 34, 12, 26, Blocks.STONE_BRICKS);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 8.5, 0);
        ServerPlayer p = witch(h, 22.5, 1, 29.5);
        p.setShiftKeyDown(true);
        int[] t = {0};
        h.onEachTick(() -> {
            put(h, p, 22.5 + 2 * Math.sin(++t[0] * 0.03), 1, 29.5);
            if (t[0] % 8 == 0) h.getLevel().gameEvent(p, GameEvent.STEP, p.position());
            if (t[0] < 90 && (DragonProbe.after(d, p) || DragonProbe.suspects(d))) h.fail("it knows of a hidden witch: " + tell(h, d));
        });
        h.runAfterDelay(95, () -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 100)
    public static void aCreativeWitchIsNoPrey(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 8.5, 0);
        ServerPlayer p = witch(h, 24.5, 1, 20.5);
        p.setGameMode(GameType.CREATIVE);
        h.runAfterDelay(80, () -> {
            if (DragonProbe.after(d, p) || d.mood() != Mood.CALM) h.fail("it minds a witch in creative mode");
            end(h, d, p);
        });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 500)
    public static void theDragonComesToANoise(GameTestHelper h) {
        town(h);
        // under a roof of rock, as in the labyrinth: no sky to tell a house by
        box(h, 0, 27, 0, 47, 27, 47, Blocks.STONE);
        LabyrinthDragonEntity d = dragon(h, 3.5, 1, 3.5, 0);
        Vec3 at = new Vec3(24.5, 1, 17.5);
        boolean[] wary = {false};
        h.runAfterDelay(20, () -> sound(h, GameEvent.INSTRUMENT_PLAY, null, at));
        h.onEachTick(() -> wary[0] |= d.mood() == Mood.WARY);
        h.startSequence().thenIdle(25).thenWaitUntil(() -> {
            if (!wary[0] || d.position().distanceTo(h.absoluteVec(at)) > 9) h.fail("it should come to the noise: " + tell(h, d));
        }).thenIdle(60).thenExecute(() -> {
            double[] cost = DragonProbe.cost(d);
            WitchsAtelier.LOGGER.info("[dragon] going to a noise costs {} ms on the average, {} ms at most in {}", String.format("%.3f", cost[0]), String.format("%.3f", cost[1]), DragonProbe.dearest(d));
            end(h, d);
        });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 900)
    public static void theDragonStopsBelievingADecoy(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 6.5, 0);
        Vec3 at = new Vec3(24.5, 1, 26.5), real = h.absoluteVec(at);
        double[] near = {99};
        h.startSequence().thenIdle(10)
                .thenExecute(() -> sound(h, GameEvent.PROJECTILE_LAND, null, at))
                .thenWaitUntil(() -> { if (DragonProbe.fooledAt(d, real) < 1) h.fail("it should have looked there for nothing: " + tell(h, d)); })
                .thenExecute(() -> {
                    DragonProbe.fool(d, real);
                    Vec3 back = h.absoluteVec(new Vec3(24.5, 1, 5.5));
                    d.setPos(back);
                })
                .thenIdle(5)
                .thenExecute(() -> sound(h, GameEvent.PROJECTILE_LAND, null, at))
                .thenExecuteFor(110, () -> {
                    near[0] = Math.min(near[0], d.position().distanceTo(real));
                    if (near[0] < 12) h.fail("it ran after the same decoy again: " + tell(h, d));
                })
                .thenExecute(() -> end(h, d));
    }

    // ------------------------------------------------------------------------------------------------ its ways

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 500)
    public static void theDragonLeapsOverARowOfHouses(GameTestHelper h) {
        ground(h);
        box(h, 0, 1, 20, 47, 9, 27, Blocks.OBSIDIAN);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 9.5, 0);
        ServerPlayer p = witch(h, 24.5, 1, 40.5);
        boolean[] leapt = {false};
        h.runAfterDelay(5, () -> shoot(d, p, 2));
        h.onEachTick(() -> leapt[0] |= d.act() == Act.LEAP);
        h.startSequence().thenWaitUntil(() -> {
            if (!leapt[0] || h.relativeVec(d.position()).z < 28) h.fail("it should be over the houses: " + tell(h, d));
        }).thenExecute(() -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 700)
    public static void theDragonGetsOutOfADeadEnd(GameTestHelper h) {
        ground(h);
        // too high to leap, open only behind it
        box(h, 14, 1, 28, 34, 26, 29, Blocks.OBSIDIAN);
        box(h, 14, 1, 14, 15, 26, 27, Blocks.OBSIDIAN);
        box(h, 33, 1, 14, 34, 26, 27, Blocks.OBSIDIAN);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 23.5, 0);
        ServerPlayer p = witch(h, 24.5, 1, 42.5);
        h.runAfterDelay(5, () -> shoot(d, p, 2));
        h.startSequence().thenWaitUntil(() -> {
            if (d.position().distanceTo(p.position()) > 10) h.fail("it should have come round: " + tell(h, d));
        }).thenExecute(() -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 700)
    public static void anArchersPerchIsBroughtDown(GameTestHelper h) {
        ground(h);
        box(h, 30, 1, 30, 32, 17, 32, Blocks.STONE_BRICKS);
        LabyrinthDragonEntity d = dragon(h, 14.5, 1, 14.5, 0);
        ServerPlayer p = witch(h, 31.5, 18, 31.5);
        int[] t = {0};
        h.onEachTick(() -> { if (++t[0] % 30 == 5) shoot(d, p, 1); });
        h.startSequence().thenWaitUntil(() -> {
            int gone = 0;
            for (int x = 30; x <= 32; x++) for (int y = 1; y <= 17; y++) for (int z = 30; z <= 32; z++) if (h.getBlockState(new BlockPos(x, y, z)).isAir()) gone++;
            if (gone < 6 && d.getY() < p.getY() - 7) h.fail("it should reach the perch or break it: " + gone + " broken, " + tell(h, d));
        }).thenExecute(() -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 800)
    public static void shotAtFromOutOfReachItTakesCover(GameTestHelper h) {
        ground(h);
        box(h, 36, 1, 36, 38, 24, 38, Blocks.OBSIDIAN);
        box(h, 8, 1, 20, 24, 9, 26, Blocks.OBSIDIAN);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 32.5, 0);
        ServerPlayer p = witch(h, 35.85, 25, 35.85);
        int[] t = {0};
        h.onEachTick(() -> { if (++t[0] % 30 == 5 && open(h, p.getEyePosition(), d.position().add(0, 5, 0), d)) shoot(d, p, 1); });
        h.startSequence().thenIdle(60).thenWaitUntil(() -> {
            if (open(h, p.getEyePosition(), d.position().add(0, 5, 0), d) || !DragonProbe.plan(d).equals("COVER") && !DragonProbe.plan(d).equals("LEAVE")) h.fail("it should be out of their sight: " + tell(h, d));
        }).thenExecute(() -> end(h, d, p));
    }

    // ------------------------------------------------------------------------------------------------ hiding from it

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 900)
    public static void itPeersInAtAWindowAndDoesNotStrikeThroughTheWall(GameTestHelper h) {
        ground(h);
        box(h, 18, 1, 24, 28, 6, 34, Blocks.OBSIDIAN);
        box(h, 19, 1, 25, 27, 5, 33, Blocks.AIR);
        box(h, 23, 2, 24, 23, 3, 24, Blocks.GLASS);
        LabyrinthDragonEntity d = dragon(h, 23.5, 1, 8.5, 0);
        ServerPlayer p = witch(h, 26.5, 1, 32.5);
        p.setShiftKeyDown(true);
        int[] peered = {0}, longest = {0};
        h.runAfterDelay(65, () -> DragonProbe.show(d, p));
        h.onEachTick(() -> {
            peered[0] = d.act() == Act.PEER ? peered[0] + 1 : 0;
            longest[0] = Math.max(longest[0], peered[0]);
            if (p.getHealth() < p.getMaxHealth()) h.fail("it struck through the wall: " + tell(h, d));
        });
        h.startSequence().thenIdle(70).thenWaitUntil(() -> { // one long look: having seen who is in there it goes on to the roof
            if (longest[0] < 30) h.fail("it should put its eye to the window: " + tell(h, d)); })
                .thenIdle(160).thenExecute(() -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 1000)
    public static void aWeakRoofDoesNotKeepItOut(GameTestHelper h) {
        ground(h);
        box(h, 20, 1, 24, 26, 5, 30, Blocks.STONE_BRICKS);
        box(h, 21, 1, 25, 25, 4, 29, Blocks.AIR);
        box(h, 23, 2, 24, 23, 2, 24, Blocks.GLASS);
        LabyrinthDragonEntity d = dragon(h, 23.5, 1, 8.5, 0);
        ServerPlayer p = witch(h, 25.4, 1, 29.4);
        p.setShiftKeyDown(true);
        h.runAfterDelay(65, () -> DragonProbe.show(d, p));
        h.onEachTick(() -> p.setHealth(20));
        h.startSequence().thenIdle(70).thenWaitUntil(() -> {
            int gone = 0;
            for (int x = 20; x <= 26; x++) for (int z = 24; z <= 30; z++) if (h.getBlockState(new BlockPos(x, 5, z)).isAir()) gone++;
            if (gone < 5) h.fail("it should open the roof: " + gone + " blocks gone, " + tell(h, d));
        }).thenExecute(() -> end(h, d, p));
    }

    /** Last seen in the open beside a house that has no way in: it does not stand there between looking in and hunting. */
    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 900)
    public static void aHouseBesideThemDoesNotHoldIt(GameTestHelper h) {
        ground(h);
        box(h, 20, 1, 22, 26, 6, 28, Blocks.OBSIDIAN);
        box(h, 21, 1, 23, 25, 5, 27, Blocks.AIR);
        LabyrinthDragonEntity d = dragon(h, 38.5, 1, 30.5, 90);
        ServerPlayer p = witch(h, 23.5, 1, 30.5);
        int[] turns = {0}, looked = {0};
        String[] last = {""};
        h.runAfterDelay(65, () -> {
            DragonProbe.show(d, p);
            // and gone
            h.getLevel().getServer().getPlayerList().remove(p);
            p.setPos(p.getX() + 4000, p.getY(), p.getZ());
        });
        h.onEachTick(() -> {
            String now = DragonProbe.plan(d);
            if (!now.equals(last[0]) && now.equals("PEEK")) looked[0]++;
            if (!now.equals(last[0])) turns[0]++;
            last[0] = now;
            if (looked[0] > 4) h.fail("it goes back and forth: " + turns[0] + " times in " + h.getTick() + " ticks, " + tell(h, d));
        });
        h.startSequence().thenIdle(600).thenExecute(() -> {
            WitchsAtelier.LOGGER.info("[dragon] beside a shut house it looked in {} times and changed its mind {} times", looked[0], turns[0]);
            end(h, d);
        });
    }

    // ------------------------------------------------------------------------------------------------ its blows

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 100)
    public static void theTailSweepsWhoeverIsBehind(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 24.5, 0);
        box(h, 16, 1, 18, 16, 3, 20, Blocks.OBSIDIAN);
        Husk behind = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(24.5, 1, 15.5)), before = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(24.5, 1, 32.5)),
                above = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(27.5, 4, 14.5)), shut = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(14.5, 1, 18.5));
        above.setNoGravity(true);
        h.runAfterDelay(5, () -> DragonProbe.strike(d, Act.TAIL, h.absoluteVec(new Vec3(24.5, 1, 15.5))));
        h.runAfterDelay(5 + Act.TAIL.hit - 3, () -> { if (behind.getHealth() < behind.getMaxHealth()) h.fail("struck before the blow"); });
        h.runAfterDelay(50, () -> {
            if (behind.getHealth() >= behind.getMaxHealth()) h.fail("the one behind it should be struck");
            for (Husk one : new Husk[]{before, above, shut}) if (one.getHealth() < one.getMaxHealth()) h.fail("struck, though out of its way: " + h.relativeVec(one.position()));
            for (Husk one : new Husk[]{behind, before, above, shut}) one.discard();
            end(h, d);
        });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 800)
    public static void aBlowIsSeenComingAndLandsOnce(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 10.5, 0);
        ServerPlayer p = witch(h, 24.5, 1, 26.5);
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        // what armour is worth is worked out in a tick the test's players do not have
        p.getAttribute(Attributes.ARMOR).setBaseValue(15);
        float[] had = {p.getHealth()};
        int[] hits = {0}, last = {-100}, t = {0};
        Act[] act = {Act.NONE};
        int[] began = {0};
        h.onEachTick(() -> {
            t[0]++;
            if (d.act() != act[0]) { act[0] = d.act(); began[0] = t[0]; }
            if (p.getHealth() < had[0]) {
                float took = had[0] - p.getHealth();
                if (act[0].hit == 0 || t[0] - began[0] < act[0].hit - 2) h.fail("struck without warning, " + (t[0] - began[0]) + " ticks into " + act[0]);
                if (t[0] - last[0] < 20) h.fail("struck twice within " + (t[0] - last[0]) + " ticks");
                if (took < 3 || took > 13) h.fail("a blow should be serious and survivable in iron: " + took);
                last[0] = t[0];
                hits[0]++;
                p.setHealth(20);
            }
            had[0] = p.getHealth();
        });
        // it may look the other way for a while: this is not about being noticed
        h.runAfterDelay(65, () -> DragonProbe.show(d, p));
        h.startSequence().thenWaitUntil(() -> { if (hits[0] < 3) h.fail("it should have struck three times, not " + hits[0] + ": " + tell(h, d)); })
                .thenExecute(() -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 60)
    public static void eachPartTakesItsShare(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 24.5, 30);
        d.getAttribute(Attributes.ARMOR).setBaseValue(0);
        h.runAfterDelay(5, () -> {
            for (DragonBody.Part part : DragonBody.Part.ALL) {
                d.setHealth(300);
                d.invulnerableTime = 0;
                boolean hit = d.part(part).hurt(d.damageSources().generic(), 10);
                boolean wing = part.name().startsWith("WING");
                float took = 300 - d.getHealth();
                if (wing ? hit : Math.abs(took - 10 * part.hurt) > 0.05) h.fail(part + " took " + took);
                double off = d.part(part).position().distanceTo(d.position());
                if (off > 20) h.fail(part + " is " + off + " away from the body");
            }
            if (d.getParts().length != DragonBody.Part.ALL.length || h.getLevel().getEntityOrPart(d.getId() + 1) != d.getParts()[0]) h.fail("its parts should be numbered on from it: " + d.getId() + " " + d.getParts()[0].getId() + " " + h.getLevel().getEntityOrPart(d.getId() + 1));
            end(h, d);
        });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 200)
    public static void struckOnTheHeadAfterItSnapsItReels(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 24.5, 0);
        Vec3 ahead = h.absoluteVec(new Vec3(24.5, 2, 34.5));
        h.startSequence().thenIdle(5).thenExecute(() -> DragonProbe.strike(d, Act.SNAP, ahead))
                .thenIdle(8).thenExecute(() -> {
                    d.part(DragonBody.Part.HEAD).hurt(d.damageSources().generic(), 8);
                    if (d.act() != Act.SNAP) h.fail("a blow before it snaps should not stop it");
                }).thenIdle(12).thenExecute(() -> {
                    d.invulnerableTime = 0;
                    d.part(DragonBody.Part.HEAD).hurt(d.damageSources().generic(), 8);
                    if (d.act() != Act.STAGGER) h.fail("it should reel, not " + d.act() + " " + d.actTick());
                }).thenIdle(50).thenExecute(() -> DragonProbe.strike(d, Act.SNAP, ahead)).thenIdle(20).thenExecute(() -> {
                    d.invulnerableTime = 0;
                    d.part(DragonBody.Part.HEAD).hurt(d.damageSources().generic(), 8);
                    if (d.act() == Act.STAGGER) h.fail("it should not reel again so soon");
                    end(h, d);
                });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 100)
    public static void aShieldTakesTheBite(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 12.5, 0);
        Husk bare = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(24.5, 1, 20.5));
        Husk z = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(25.5, 1, 20.5));
        for (Husk one : new Husk[]{bare, z}) { one.setYRot(180); one.setYHeadRot(180); one.setYBodyRot(180); }
        z.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        z.startUsingItem(InteractionHand.OFF_HAND);
        h.runAfterDelay(8, () -> DragonProbe.strike(d, Act.SNAP, h.absoluteVec(new Vec3(25, 2, 20.5))));
        h.runAfterDelay(40, () -> {
            if (bare.getHealth() >= bare.getMaxHealth()) h.fail("the one without a shield should be bitten");
            if (z.getHealth() < z.getMaxHealth()) h.fail("the shield should take the bite: " + z.getHealth());
            bare.discard();
            z.discard();
            end(h, d);
        });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 700)
    public static void itLearnsWhatIsSteppedOutOf(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 12.5, 0);
        ServerPlayer p = witch(h, 24.5, 1, 24.5);
        Set<Act> tried = new HashSet<>();
        Vec3[] home = {p.position()};
        // it is not about being noticed: she makes sure of that
        h.runAfterDelay(65, () -> shoot(d, p, 1));
        h.onEachTick(() -> {
            Act a = d.act();
            p.setHealth(20);
            if (a.hit == 0 || a == Act.ROAR || a == Act.LAND) return;
            tried.add(a);
            // out of the way once the aim is fixed, back when it is over
            if (d.actTick() == a.hit - 4) p.setPos(home[0].add(0, 14, 0));
            if (d.actTick() == a.hit + 12) p.setPos(home[0]);
        });
        h.startSequence().thenWaitUntil(() -> { if (tried.size() < 3) h.fail("it should try something else than " + tried + ": " + tell(h, d)); })
                .thenExecute(() -> {
                    double all = 0;
                    for (Act a : tried) all += DragonProbe.dodged(d, p, a);
                    if (all < 1) h.fail("it should remember what missed");
                    end(h, d, p);
                });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 400)
    public static void itTurnsToWhoeverHurtsItMost(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 14.5, 0);
        ServerPlayer near = witch(h, 20.5, 1, 32.5), far = witch(h, 30.5, 1, 34.5);
        int[] t = {0};
        h.onEachTick(() -> { near.setHealth(20); far.setHealth(20); if (++t[0] > 60 && t[0] % 12 == 0) shoot(d, far, 8); d.setHealth(300); });
        h.startSequence().thenIdle(120).thenWaitUntil(() -> { if (!DragonProbe.after(d, far)) h.fail("it should turn to the one who hurts it: " + tell(h, d)); })
                .thenExecute(() -> end(h, d, near, far));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 500)
    public static void badlyHurtItGoesUpToBreathe(GameTestHelper h) {
        ground(h);
        box(h, 30, 1, 28, 42, 11, 42, Blocks.OBSIDIAN);
        LabyrinthDragonEntity d = dragon(h, 14.5, 1, 14.5, 0);
        ServerPlayer p = witch(h, 14.5, 1, 24.5);
        h.runAfterDelay(30, () -> { d.setHealth(100); shoot(d, p, 10); });
        h.startSequence().thenIdle(35).thenWaitUntil(() -> { if (h.relativeVec(d.position()).y < 11) h.fail("it should be on the roof: " + tell(h, d)); })
                .thenIdle(60).thenExecute(() -> {
                    if (d.getHealth() > 136) h.fail("it should not heal so much: " + d.getHealth());
                    end(h, d, p);
                });
    }

    // ------------------------------------------------------------------------------------------------ sleep, stone, blocks

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 1400)
    public static void itSleepsOnACloudUntilSomethingIsLoud(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 10.5, 0);
        CloudBed bed = CloudBed.grow(h.getLevel(), h.absoluteVec(new Vec3(24.5, 1, 27.5)), new Vec3(0, 1, 0), 3.2, null, true);
        ServerPlayer p = witch(h, 2.5, 1, 45.5);
        p.setGameMode(GameType.CREATIVE);
        int[] t = {0};
        h.startSequence().thenWaitUntil(() -> { if (d.act() != Act.SLEEP) h.fail("it should sleep on the cloud: " + tell(h, d)); })
                .thenExecute(() -> {
                    if (Math.hypot(d.getX() - bed.centre().x, d.getZ() - bed.centre().z) > bed.radius()) h.fail("it should lie on the cloud: " + tell(h, d));
                    p.setGameMode(GameType.SURVIVAL);
                    p.setShiftKeyDown(true);
                })
                .thenExecuteFor(200, () -> {
                    double a = ++t[0] * 0.02;
                    put(h, p, 24.5 + Math.cos(a) * 9, 1, 27.5 + Math.sin(a) * 9);
                    if (t[0] % 8 == 0) h.getLevel().gameEvent(p, GameEvent.STEP, p.position());
                    if (d.act() != Act.SLEEP) h.fail("a sneaking witch should not wake it: " + tell(h, d));
                })
                .thenExecute(() -> h.getLevel().explode(null, h.absoluteVec(new Vec3(24.5, 3, 42.5)).x, h.absoluteVec(new Vec3(24.5, 3, 42.5)).y, h.absoluteVec(new Vec3(24.5, 3, 42.5)).z, 1, Level.ExplosionInteraction.NONE))
                .thenIdle(3)
                .thenExecute(() -> {
                    if (d.act() != Act.WAKE) h.fail("an explosion should wake it: " + tell(h, d));
                    bed.thin();
                    end(h, d, p);
                });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 300)
    public static void itWakesWhenItsCloudIsGone(GameTestHelper h) {
        ground(h);
        CloudBed bed = CloudBed.grow(h.getLevel(), h.absoluteVec(new Vec3(24.5, 1, 24.5)), new Vec3(0, 1, 0), 3.2, null, true);
        LabyrinthDragonEntity d = dragon(h, 24.5, 3, 24.5, 0);
        h.startSequence().thenWaitUntil(() -> { if (!d.asleep()) h.fail("dropped on a cloud it should lie down: " + tell(h, d)); })
                .thenIdle(5).thenExecute(bed::thin)
                .thenWaitUntil(() -> { if (d.act() != Act.WAKE) h.fail("it should wake: " + tell(h, d)); })
                .thenExecute(() -> end(h, d));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 260)
    public static void stoneHoldsItForAWhileOnly(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 24.5, 0);
        h.runAfterDelay(5, () -> {
            if (!d.stiffen() || !DragonProbe.stiff(d)) h.fail("it should stand stiff");
            if (d.stiffen()) h.fail("not twice at once");
        });
        h.runAfterDelay(100, () -> { if (!DragonProbe.stiff(d)) h.fail("the crust should still hold"); });
        h.runAfterDelay(180, () -> {
            if (!d.isAlive() || DragonProbe.stiff(d)) h.fail("the crust should have burst");
            end(h, d);
        });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 60)
    public static void itBreaksOnlyWhatItMay(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 8.5, 1, 8.5, 0);
        box(h, 28, 5, 28, 32, 9, 32, Blocks.STONE_BRICKS);
        BlockPos hard = new BlockPos(30, 7, 30), chest = new BlockPos(31, 7, 30), spared = new BlockPos(30, 8, 30);
        h.setBlock(hard, Blocks.OBSIDIAN);
        h.setBlock(chest, Blocks.CHEST);
        h.setBlock(spared, Blocks.REINFORCED_DEEPSLATE);
        Vec3 at = h.absoluteVec(new Vec3(30.5, 7.5, 30.5));
        ServerLevel level = h.getLevel();
        GameRules.BooleanValue rule = level.getGameRules().getRule(GameRules.RULE_MOBGRIEFING);
        boolean was = rule.get();
        rule.set(false, level.getServer());
        int none = DragonProbe.breakAt(d, at, 3, true);
        rule.set(was, level.getServer());
        if (none != 0) h.fail("mobGriefing forbids it, yet it broke " + none);
        int some = DragonProbe.breakAt(d, at, 3, true);
        if (some < 10 || some > DragonBreak.MOST) h.fail("one blow broke " + some);
        if (!h.getBlockState(hard).is(Blocks.OBSIDIAN) || !h.getBlockState(chest).is(Blocks.CHEST) || !h.getBlockState(spared).is(Blocks.REINFORCED_DEEPSLATE)) h.fail("it broke what it must spare");
        h.runAfterDelay(2, () -> {
            h.assertItemEntityNotPresent(Items.STONE_BRICKS, new BlockPos(30, 7, 30), 12);
            end(h, d);
        });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 60)
    public static void itIsKeptWithTheWorld(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 24.5, 0);
        d.guard(h.absolutePos(new BlockPos(12, 1, 13)), 17);
        d.mood(Mood.WARY);
        d.setHealth(123);
        d.act(Act.SLEEP);
        CompoundTag tag = new CompoundTag();
        d.saveWithoutId(tag);
        LabyrinthDragonEntity back = ModEntities.LABYRINTH_DRAGON.get().create(h.getLevel());
        back.load(tag);
        if (back.mood() != Mood.WARY || back.getHealth() != 123 || !back.asleep()) h.fail("it came back " + back.mood() + " " + back.getHealth() + " " + back.act());
        if (!back.guard().equals(d.guard())) h.fail("it forgot what it guards");
        end(h, d);
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 260)
    public static void itFallsAndIsGone(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 24.5, 0);
        h.runAfterDelay(5, () -> { d.hurt(d.damageSources().generic(), 5000); if (d.act() != Act.DIE) h.fail("it should fall: " + d.act()); });
        h.runAfterDelay(100, () -> { if (d.isRemoved()) h.fail("it should still lie there"); });
        h.startSequence().thenWaitUntil(() -> { if (!d.isRemoved()) h.fail("it should be gone"); }).thenSucceed();
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 500)
    public static void huntingThroughTheCityCostsLittle(GameTestHelper h) {
        town(h);
        LabyrinthDragonEntity d = dragon(h, 3.5, 1, 3.5, 0);
        ServerPlayer p = witch(h, 17.5, 1, 17.5);
        int[] t = {0};
        double[] walked = {0};
        Vec3[] was = {d.position()};
        h.runAfterDelay(5, () -> { shoot(d, p, 1); DragonProbe.cost(d); });
        h.onEachTick(() -> {
            // round and round through the streets, as fast as a witch runs
            double way = ++t[0] * 0.24 % 56;
            double x = way < 14 ? 17.5 + way : way < 28 ? 31.5 : way < 42 ? 31.5 - (way - 28) : 17.5;
            double z = way < 14 ? 17.5 : way < 28 ? 17.5 + way - 14 : way < 42 ? 31.5 : 31.5 - (way - 42);
            put(h, p, x, 1, z);
            p.setHealth(20);
            walked[0] += d.position().distanceTo(was[0]);
            was[0] = d.position();
        });
        h.runAfterDelay(400, () -> {
            double[] cost = DragonProbe.cost(d);
            WitchsAtelier.LOGGER.info("[dragon] a hunting tick costs {} ms on the average, {} ms at most; it went {} blocks in 400 ticks",
                    String.format("%.3f", cost[0]), String.format("%.3f", cost[1]), Math.round(walked[0]));
            if (walked[0] < 30) h.fail("it should be after her: " + walked[0] + " blocks, " + tell(h, d));
            WitchsAtelier.LOGGER.info("[dragon] the longest was {}", DragonProbe.dearest(d));
            if (cost[0] > 4) h.fail("it thinks too long: " + cost[0] + " ms");
            end(h, d, p);
        });
    }

    // ------------------------------------------------------------------------------------------------ not to be made a fool of

    /** Counts the ticks it means to walk and does not, and fails when they are too many. */
    private static void neverFrozen(GameTestHelper h, LabyrinthDragonEntity d) {
        int[] stood = {0};
        Vec3[] was = {d.position()};
        h.onEachTick(() -> {
            stood[0] = DragonProbe.walking(d) && d.position().distanceTo(was[0]) < 0.02 ? stood[0] + 1 : 0;
            was[0] = d.position();
            if (stood[0] > 80) h.fail("it stands frozen: " + tell(h, d));
        });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 900)
    public static void itNeverStandsFrozen(GameTestHelper h) {
        town(h);
        LabyrinthDragonEntity d = dragon(h, 3.5, 1, 3.5, 0);
        ServerPlayer p = witch(h, 17.5, 1, 17.5);
        neverFrozen(h, d);
        h.runAfterDelay(5, () -> shoot(d, p, 1));
        h.onEachTick(() -> p.setHealth(20));
        // she gets away over the roofs, out of its sight
        h.runAfterDelay(120, () -> { p.setShiftKeyDown(true); put(h, p, 45.5, 1, 45.5); p.setGameMode(GameType.SPECTATOR); });
        h.runAfterDelay(850, () -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 500)
    public static void itStrikesWhoeverHitsItFromPastItsBorder(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 24.5, 0);
        d.guard(h.absolutePos(new BlockPos(24, 1, 24)), 12);
        ServerPlayer p = witch(h, 24.5, 1, 38);
        int[] t = {0};
        h.onEachTick(() -> { if (++t[0] % 12 == 0 && d.distanceTo(p) < 9) hit(d, p, 1); });
        h.startSequence().thenExecuteAfter(5, () -> shoot(d, p, 1))
                .thenWaitUntil(() -> { if (p.getHealth() >= p.getMaxHealth()) h.fail("it should strike back: " + tell(h, d)); })
                .thenExecute(() -> {
                    if (h.relativeVec(d.position()).z > 38) h.fail("it left its ground: " + tell(h, d));
                    end(h, d, p);
                });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 900)
    public static void shotFromPastItsBorderItGoesOutOfSight(GameTestHelper h) {
        ground(h);
        box(h, 12, 1, 10, 22, 9, 14, Blocks.OBSIDIAN);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 22.5, 0);
        d.guard(h.absolutePos(new BlockPos(20, 1, 14)), 13);
        ServerPlayer p = witch(h, 24.5, 1, 45.5);
        int[] t = {0}, hidden = {0};
        h.onEachTick(() -> {
            boolean seen = open(h, p.getEyePosition(), d.position().add(0, 5, 0), d);
            if (++t[0] % 20 == 5 && seen) shoot(d, p, 1);
            hidden[0] = seen ? 0 : hidden[0] + 1;
            if (h.relativeVec(d.position()).z > 31) h.fail("it left its ground: " + tell(h, d));
        });
        h.startSequence().thenWaitUntil(() -> { if (hidden[0] < 60) h.fail("it should keep out of their sight: " + tell(h, d)); }).thenExecute(() -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 1300)
    public static void deepWaterDoesNotHoldIt(GameTestHelper h) {
        box(h, 0, 0, 0, 47, 13, 47, Blocks.STONE);
        box(h, 12, 1, 12, 36, 13, 36, Blocks.WATER);
        LabyrinthDragonEntity d = dragon(h, 24.5, 14, 5.5, 0);
        ServerPlayer p = witch(h, 24.5, 12.6, 24.5);
        neverFrozen(h, d);
        boolean[] bitten = {false};
        h.onEachTick(() -> {
            bitten[0] |= p.getHealth() < p.getMaxHealth();
            p.setHealth(20);
            put(h, p, 24.5, 12.6, 24.5);
        });
        h.startSequence().thenWaitUntil(() -> { if (!bitten[0]) h.fail("it should bite a swimmer: " + tell(h, d)); })
                .thenExecute(() -> { d.setPos(h.absoluteVec(new Vec3(24.5, 11, 22.5))); p.setGameMode(GameType.SPECTATOR); })
                .thenIdle(20)
                .thenWaitUntil(() -> {
                    Vec3 at = h.relativeVec(d.position());
                    if (at.y < 13.9 || d.isInWater()) h.fail("it should be out of the water: " + tell(h, d));
                }).thenExecute(() -> end(h, d, p));
    }

    private static void circled(GameTestHelper h, double far) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 24.5, 0);
        ServerPlayer p = witch(h, 24.5, 1, 24.5 + far);
        int[] hits = {0};
        double[] turn = {0};
        Vec3[] at = {p.position()};
        h.onEachTick(() -> {
            if (p.getHealth() < 20) hits[0]++;
            p.setHealth(20);
            // round and round it, and after it when it springs away
            turn[0] += 0.26 / far;
            Vec3 want = d.position().add(Math.sin(turn[0]) * far, 0, Math.cos(turn[0]) * far).multiply(1, 0, 1).add(0, h.absoluteVec(new Vec3(0, 1, 0)).y, 0), by = want.subtract(at[0]);
            at[0] = by.length() > 0.29 ? at[0].add(by.normalize().scale(0.29)) : want;
            p.setPos(at[0]);
            p.setDeltaMovement(Vec3.ZERO);
        });
        h.startSequence().thenWaitUntil(() -> { if (hits[0] < 3) h.fail("whoever circles under it should be struck, " + hits[0] + " times: " + tell(h, d)); })
                .thenExecute(() -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 800)
    public static void circlingUnderItsBellyIsNoSafePlace(GameTestHelper h) {
        circled(h, 1.5);
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 800)
    public static void circlingAtItsFlankIsNoSafePlace(GameTestHelper h) {
        circled(h, 2.5);
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 200)
    public static void anotherOfItsNumberLeavingDoesNotDeafenIt(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 6.5, 0), twin = ModEntities.LABYRINTH_DRAGON.get().create(h.getLevel());
        twin.setId(d.getId());
        twin.onRemovedFromLevel();
        h.startSequence().thenIdle(10).thenExecute(() -> sound(h, GameEvent.INSTRUMENT_PLAY, null, new Vec3(24.5, 1, 30.5)))
                .thenWaitUntil(() -> { if (!DragonProbe.plan(d).equals("LOOK")) h.fail("it should have heard that: " + tell(h, d)); })
                .thenExecute(() -> end(h, d));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 300)
    public static void aSpellDoesNotTellItWhoCastIt(GameTestHelper h) {
        ground(h);
        box(h, 0, 1, 30, 47, 26, 31, Blocks.STONE);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 8.5, 0);
        ServerPlayer p = witch(h, 24.5, 1, 42.5);
        p.setShiftKeyDown(true);
        boolean[] went = {false};
        h.runAfterDelay(10, () -> d.hurt(d.damageSources().indirectMagic(p, p), 3));
        h.onEachTick(() -> {
            went[0] |= DragonProbe.plan(d).equals("SEARCH");
            if (DragonProbe.after(d, p)) h.fail("it knows whose spell that was: " + tell(h, d));
        });
        h.runAfterDelay(200, () -> {
            if (!went[0]) h.fail("it should look about for whoever did that: " + tell(h, d));
            end(h, d, p);
        });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 1700)
    public static void itDoesNotBeatAtBarsForEver(GameTestHelper h) {
        ground(h);
        box(h, 18, 1, 26, 30, 7, 36, Blocks.OBSIDIAN);
        box(h, 19, 1, 26, 29, 6, 35, Blocks.AIR);
        for (int x = 19; x <= 29; x++) for (int y = 1; y <= 6; y++)
            h.setBlock(new BlockPos(x, y, 26), Blocks.IRON_BARS.defaultBlockState().setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true));
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 14.5, 0);
        ServerPlayer p = witch(h, 24.5, 1, 29.5);
        int[] blows = {0}, hunting = {0};
        Act[] was = {Act.NONE};
        h.onEachTick(() -> {
            p.setHealth(20);
            if (d.act() == Act.SMASH && was[0] != Act.SMASH) blows[0]++;
            was[0] = d.act();
            hunting[0] = DragonProbe.plan(d).equals("HUNT") ? hunting[0] + 1 : 0;
            if (hunting[0] > 500 || blows[0] > 9) h.fail("it should try something else by now, or give up: " + blows[0] + " blows, " + tell(h, d));
        });
        h.runAfterDelay(1600, () -> {
            if (blows[0] == 0) h.fail("it should have tried the bars");
            end(h, d, p);
        });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 1700)
    public static void itLeavesAnArcherItCannotGetAt(GameTestHelper h) {
        ground(h);
        box(h, 30, 1, 30, 32, 24, 32, Blocks.OBSIDIAN);
        LabyrinthDragonEntity d = dragon(h, 18.5, 1, 18.5, 0);
        ServerPlayer p = witch(h, 31.5, 25, 31.5);
        int[] t = {0}, away = {0};
        // no place out of their sight in this court: off it goes all the same, and stays off
        h.onEachTick(() -> {
            if (++t[0] % 20 == 5) shoot(d, p, 1);
            away[0] = Math.hypot(d.getX() - p.getX(), d.getZ() - p.getZ()) > 16 && !DragonProbe.after(d, p) ? away[0] + 1 : 0;
        });
        h.startSequence().thenWaitUntil(() -> { if (away[0] < 100) h.fail("it should keep away from there: " + tell(h, d)); }).thenExecute(() -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 200)
    public static void itsFeetDoNotReachDownAShaftNorBehindIt(GameTestHelper h) {
        box(h, 14, 0, 14, 34, 20, 34, Blocks.OBSIDIAN);
        box(h, 24, 1, 30, 24, 20, 30, Blocks.AIR);
        LabyrinthDragonEntity d = dragon(h, 24.5, 21, 24.5, 0);
        Husk deep = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(24.5, 1, 30.5)), behind = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(24.5, 21, 18.5));
        h.startSequence().thenIdle(5).thenExecute(() -> DragonProbe.strike(d, Act.SMASH, deep.position()))
                .thenIdle(Act.SMASH.ticks + 4).thenExecute(() -> {
                    if (deep.getHealth() < deep.getMaxHealth()) h.fail("struck at the bottom of a shaft");
                    d.setYRot(0);
                    DragonProbe.strike(d, Act.SMASH, behind.position());
                }).thenIdle(Act.SMASH.ticks + 4).thenExecute(() -> {
                    if (behind.getHealth() < behind.getMaxHealth()) h.fail("struck behind its back");
                    d.setYRot(0);
                    DragonProbe.strike(d, Act.SNAP, behind.position());
                }).thenIdle(Act.SNAP.ticks + 4).thenExecute(() -> {
                    if (behind.getHealth() < behind.getMaxHealth()) h.fail("bitten behind its back");
                    deep.discard();
                    behind.discard();
                    end(h, d);
                });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 700)
    public static void onItsWayToCoverItTurnsOnWhoeverIsAtItsSide(GameTestHelper h) {
        ground(h);
        box(h, 36, 1, 36, 38, 24, 38, Blocks.OBSIDIAN);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 32.5, 0);
        ServerPlayer archer = witch(h, 37.5, 25, 37.5), other = witch(h, 2.5, 1, 2.5);
        other.setGameMode(GameType.SPECTATOR);
        int[] t = {0};
        h.onEachTick(() -> { other.setHealth(20); if (++t[0] % 30 == 5) shoot(d, archer, 1); });
        h.startSequence().thenWaitUntil(() -> { if (!DragonProbe.plan(d).equals("COVER")) h.fail("it should take cover: " + tell(h, d)); })
                .thenExecute(() -> {
                    other.setGameMode(GameType.SURVIVAL);
                    other.setPos(d.position().add(4, 0, 0));
                    hit(d, other, 4);
                })
                .thenIdle(6).thenExecute(() -> {
                    if (!DragonProbe.after(d, other) || !DragonProbe.plan(d).equals("HUNT")) h.fail("it should turn on the one beside it: " + tell(h, d));
                    end(h, d, archer, other);
                });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 400)
    public static void itDoesNotHuntTheDead(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 8.5, 0);
        ServerPlayer p = witch(h, 24.5, 1, 30.5);
        h.startSequence().thenWaitUntil(() -> { if (!DragonProbe.after(d, p)) h.fail("it should be after her: " + tell(h, d)); })
                .thenIdle(30).thenExecute(() -> p.setHealth(0))
                .thenIdle(12).thenExecuteFor(100, () -> {
                    if (DragonProbe.after(d, p) || DragonProbe.plan(d).equals("SEARCH") || DragonProbe.plan(d).equals("HUNT")) h.fail("she is dead, and it hunts her still: " + tell(h, d));
                }).thenExecute(() -> end(h, d, p));
    }
}
