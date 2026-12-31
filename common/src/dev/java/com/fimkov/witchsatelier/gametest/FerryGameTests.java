package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.FerryEntity;
import com.fimkov.witchsatelier.entity.TownAlarm;
import com.fimkov.witchsatelier.entity.TownSpeech;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The ferry of Kalhn: who may come over to the town, and that it gets there with everybody on it. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class FerryGameTests {
    private FerryGameTests() {}

    private static final int RUN = 20;

    /** A stretch of water of its own, with a bell at either end. */
    private static final class Water {
        final ServerLevel l;
        final BlockPos home, homeBell, farBell;
        final ServerPlayer p;
        final FerryEntity boat;

        Water(GameTestHelper h, int n) {
            l = h.getLevel();
            home = new BlockPos(7008 + n * 96, 120, 9000);
            chunks(true);
            for (BlockPos q : BlockPos.betweenClosed(home.offset(-8, -1, -10), home.offset(8, 5, RUN + 10))) l.setBlock(q, (q.getY() < home.getY() ? Blocks.STONE : q.getY() == home.getY() ? Blocks.WATER : Blocks.AIR).defaultBlockState(), 2);
            for (Entity e : l.getEntities((Entity) null, new AABB(home).inflate(40), e -> !(e instanceof ServerPlayer))) e.discard();
            homeBell = home.offset(-7, 2, 0);
            farBell = homeBell.offset(0, 0, RUN);
            for (BlockPos b : new BlockPos[]{homeBell, farBell}) { l.setBlock(b.below(), Blocks.STONE.defaultBlockState(), 2); l.setBlock(b, Blocks.BELL.defaultBlockState(), 2); }
            p = h.makeMockServerPlayerInLevel();
            p.setGameMode(GameType.SURVIVAL);
            p.moveTo(home.getX() - 40, home.getY() + 2, home.getZ());
            boat = FerryEntity.launch(l, home, Direction.SOUTH, RUN, homeBell, farBell, home.above(60), homeBell);
        }

        private void chunks(boolean on) { for (int x = -3; x <= 2; x++) for (int z = -2; z <= 3; z++) l.setChunkForced((home.getX() >> 4) + x, (home.getZ() >> 4) + z, on); }

        int passage() { return (int) Math.ceil(boat.passage()) + 3; }

        void wear(Item hat) { p.setItemSlot(EquipmentSlot.HEAD, hat == null ? ItemStack.EMPTY : new ItemStack(hat)); }

        void board() {
            Vec3 v = boat.world(boat.position(), 0, FerryEntity.DECK, 0);
            p.moveTo(v.x, v.y, v.z);
        }

        void ashore() { p.moveTo(home.getX() - 40, home.getY() + 2, home.getZ()); }

        void ring(BlockPos bell) { ((BellBlockEntity) l.getBlockEntity(bell)).onHit(Direction.NORTH); }

        void done(GameTestHelper h) {
            for (Entity e : l.getEntities((Entity) null, new AABB(home).inflate(48), e -> !(e instanceof ServerPlayer))) e.discard();
            p.getServer().getPlayerList().remove(p);
            chunks(false);
            h.succeed();
        }
    }

    @GameTest(template = "empty", batch = "kalhn_ferry_1", timeoutTicks = 900)
    public static void aPointedHatIsTakenOverAndNoHatIsNot(GameTestHelper h) {
        Water w = new Water(h, 0);
        boolean[] shown = {false};
        h.onEachTick(() -> { TownWitchEntity f = w.boat.ferryman(); shown[0] |= f != null && f.act() == TownWitchEntity.ASK; });
        // to the shore anyone may come
        h.runAfterDelay(10, w::board);
        int over = 10 + 80 + w.passage();
        h.runAfterDelay(100, () -> { h.assertTrue(w.boat.underway(), "the boat should take anyone away from the town"); w.boat.sit(w.p, 0); });
        h.runAfterDelay(over, () -> {
            h.assertTrue(w.boat.away() && !w.boat.underway(), "the boat should lie at the far shore");
            h.assertTrue(Math.abs(w.p.getZ() - w.home.getZ() - RUN) < 6, "the passenger did not come along: " + w.p.position());
            h.assertTrue(!shown[0], "nobody asks for a hat on the way out");
            w.p.stopRiding();
        });
        h.runAfterDelay(over + 90, () -> { h.assertTrue(!shown[0] && !w.boat.underway(), "whoever has come over is left in peace until they step off"); w.ashore(); });
        h.runAfterDelay(over + 105, w::board);
        h.runAfterDelay(over + 235, () -> {
            h.assertTrue(!w.boat.underway(), "without a hat the boat should stay where it is");
            h.assertTrue(shown[0], "they should be shown what they lack");
            w.wear(ModItems.APPRENTICE_HAT.get());
        });
        h.runAfterDelay(over + 320, () -> { h.assertTrue(w.boat.underway(), "with the hat on it should cast off"); w.boat.sit(w.p, 1); });
        h.runAfterDelay(over + 320 + w.passage(), () -> {
            h.assertTrue(!w.boat.away() && !w.boat.underway(), "the boat should be back at the town");
            h.assertTrue(Math.abs(w.p.getZ() - w.home.getZ()) < 6, "the witch did not arrive: " + w.p.position());
            w.done(h);
        });
    }

    /** Neither a brimmed hat nor a pumpkin is a pointed one, and one who has killed there is not taken with any. */
    /** The deck bears at every place of it, wherever the borders of the chunks run through the boat, and lying still or under way. */
    @GameTest(template = "empty", batch = "kalhn_ferry_6", timeoutTicks = 900)
    public static void theDeckBearsEverywhere(GameTestHelper h) {
        Water w = new Water(h, 6);
        Runnable walk = () -> {
            Vec3 at = w.boat.position();
            var pig = net.minecraft.world.entity.EntityType.PIG.create(w.l);
            for (double x = -3.2; x <= 3.2; x += 0.8) for (double z = -7.2; z <= 7.2; z += 0.8) {
                Vec3 v = w.boat.world(at, x, FerryEntity.DECK + 0.4, z);
                pig.moveTo(v.x, v.y, v.z);
                pig.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0, -0.9, 0));
                h.assertTrue(Math.abs(pig.getY() - at.y - FerryEntity.DECK) < 0.01, "one falls through the deck at " + x + ", " + z + " with the boat at " + at);
            }
        };
        h.runAfterDelay(5, walk);
        h.runAfterDelay(6, w.boat::castOff);
        for (int t = 50; t < 6 + w.passage(); t += 11) h.runAfterDelay(t, walk);
        h.runAfterDelay(10 + w.passage(), () -> { walk.run(); w.done(h); });
    }

    @GameTest(template = "empty", batch = "kalhn_ferry_2", timeoutTicks = 900)
    public static void aBrimmedHatAndAKillerStayOnTheShore(GameTestHelper h) {
        Water w = new Water(h, 1);
        h.runAfterDelay(10, w.boat::castOff);
        int over = 12 + w.passage();
        boolean[] crossed = {false};
        h.onEachTick(() -> { TownWitchEntity f = w.boat.ferryman(); crossed[0] |= f != null && f.act() == TownWitchEntity.REFUSE; });
        h.runAfterDelay(over, () -> { w.board(); w.wear(ModItems.BRIMHAT_HAT.get()); });
        h.runAfterDelay(over + 100, () -> {
            h.assertTrue(w.boat.away() && !w.boat.underway(), "a brimmed hat is none of theirs");
            h.assertTrue(!FerryEntity.welcome(w.p), "a brimmed hat should not do");
            w.wear(ModItems.WITCH_HAT.get());
            h.assertTrue(FerryEntity.welcome(w.p), "a witch's hat should do");
            shun(w.p, w.l);
            h.assertTrue(TownAlarm.shuns(w.p), "the test did not make the town shun them");
        });
        h.runAfterDelay(over + 200, () -> {
            h.assertTrue(!w.boat.underway(), "who has killed in the town should not be taken over");
            h.assertTrue(crossed[0], "they should be turned down");
            w.done(h);
        });
    }

    @GameTest(template = "empty", batch = "kalhn_ferry_3", timeoutTicks = 900)
    public static void theBellCallsItAndABeastOnDeckComesAlong(GameTestHelper h) {
        Water w = new Water(h, 2);
        var pig = EntityType.PIG.create(w.l);
        pig.setNoAi(false);
        pig.removeAllGoals(any -> true);
        Vec3 v = w.boat.world(w.boat.position(), 0, FerryEntity.DECK + 0.1, 1);
        pig.moveTo(v.x, v.y, v.z);
        w.l.addFreshEntity(pig);
        h.runAfterDelay(20, () -> { h.assertTrue(!w.boat.underway(), "nobody has called"); w.ring(w.homeBell); });
        h.runAfterDelay(30, () -> { h.assertTrue(!w.boat.underway(), "it lies there already"); w.ring(w.farBell); });
        h.runAfterDelay(42, () -> h.assertTrue(w.boat.underway(), "the bell of the other pier should call it"));
        h.runAfterDelay(42 + w.passage(), () -> {
            h.assertTrue(w.boat.away() && !w.boat.underway(), "it should have come over");
            Vec3 at = w.boat.local(pig.position());
            h.assertTrue(Math.abs(at.z - 1) < 1 && Math.abs(at.y - FerryEntity.DECK) < 0.2, "the pig did not come along: " + at);
            TownWitchEntity f = w.boat.ferryman();
            h.assertTrue(f != null && w.boat.local(f.position()).x < -1, "the one who rows should be back at the gangway");
            w.done(h);
        });
    }

    /** A boat that is saved on its way goes on from there, with the same one at the oar. */
    @GameTest(template = "empty", batch = "kalhn_ferry_4", timeoutTicks = 900)
    public static void itIsSavedOnItsWay(GameTestHelper h) {
        Water w = new Water(h, 3);
        h.runAfterDelay(5, w.boat::castOff);
        h.runAfterDelay(90, () -> {
            var t = new net.minecraft.nbt.CompoundTag();
            h.assertTrue(w.boat.save(t), "the boat is not saved");
            Vec3 at = w.boat.position();
            w.boat.getPassengers().forEach(Entity::discard);
            w.boat.discard();
            Entity again = EntityType.loadEntityRecursive(t, w.l, e -> e);
            h.assertTrue(again instanceof FerryEntity, "the boat is not loaded");
            w.l.tryAddFreshEntityWithPassengers(again);
            h.runAfterDelay(3, () -> {
                FerryEntity f = (FerryEntity) again;
                h.assertTrue(f.underway() && f.position().distanceTo(at) < 2, "it should go on from where it was: " + f.position() + " and " + at);
                h.assertTrue(f.ferryman() != null, "nobody rows");
                h.assertTrue(w.l.getEntitiesOfClass(TownWitchEntity.class, f.getBoundingBox().inflate(6)).size() == 1, "there should be one at the oar");
            });
            h.runAfterDelay(w.passage(), () -> { h.assertTrue(((FerryEntity) again).away(), "it should arrive"); w.done(h); });
        });
    }

    /** Every line there is to say can be said. */
    @GameTest(template = "empty")
    public static void theyHaveWordsForEverything(GameTestHelper h) {
        List<String> keys = new java.util.ArrayList<>();
        TownSpeech.TOPICS.forEach((t, n) -> { for (int i = 0; i < n; i++) keys.add(t + "." + i); });
        TownSpeech.CHATS.forEach((c, n) -> { for (int i = 0; i < n; i++) for (int k = 0; k < TownSpeech.TURNS; k++) keys.add(c + "." + i + "." + k); });
        // and nobody hears the same talk again before all the others
        TownWitchEntity w = com.fimkov.witchsatelier.registry.ModEntities.TOWN_WITCH.get().create(h.getLevel());
        w.setLook(3, com.fimkov.witchsatelier.entity.TownLook.GROWN, 0);
        w.setPos(7008, 200, 9400);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        java.util.Set<String> heard = new java.util.HashSet<>();
        for (int i = 0; i < TownSpeech.CHATS.get("chat"); i++) { String c = TownSpeech.chat(w, p); if (!heard.add(c)) h.fail("again: " + c); }
        p.discard();
        for (String s : new String[]{"ferry", "witch", "child", "teacher", "nolnoa", "tartah", "trader1", "trader2", "trader3", "trader4", "trader5", "trader6"}) keys.add("name." + s);
        try (var in = FerryGameTests.class.getResourceAsStream("/assets/witchsatelier/lang/en_us.json")) {
            var all = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (String k : keys) h.assertTrue(all.has("talk.witchsatelier." + k), "no words for " + k);
        } catch (java.io.IOException e) { h.fail(e.toString()); }
        h.succeed();
    }

    /** Whoever is spoken to turns round to the one who speaks, and stays so while the words last. */
    @GameTest(template = "empty")
    public static void whoAnswersTurnsRound(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        BlockPos at = new BlockPos(7008, 120, 9400);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) l.setChunkForced((at.getX() >> 4) + x, (at.getZ() >> 4) + z, true);
        for (BlockPos q : BlockPos.betweenClosed(at.offset(-5, -1, -5), at.offset(5, 4, 5))) l.setBlock(q, (q.getY() < at.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
        for (TownWitchEntity e : l.getEntitiesOfClass(TownWitchEntity.class, new AABB(at).inflate(8))) e.discard();
        TownWitchEntity w = com.fimkov.witchsatelier.registry.ModEntities.TOWN_WITCH.get().create(l);
        w.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        w.setLook(3, com.fimkov.witchsatelier.entity.TownLook.GROWN, 0);
        w.live(List.of(new TownWitchEntity.Stop(0, TownWitchEntity.ABOUT, at, 0)), List.of());
        l.addFreshEntity(w);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        h.runAfterDelay(5, () -> {
            // right behind their back
            Vec3 back = w.position().subtract(Vec3.directionFromRotation(0, w.yBodyRot).scale(2.5));
            p.moveTo(back.x, back.y, back.z);
            w.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND);
        });
        for (int t : new int[]{40, 75}) h.runAfterDelay(t, () -> {
            float yaw = (float) Math.toDegrees(Math.atan2(w.getX() - p.getX(), p.getZ() - w.getZ()));
            for (float y : new float[]{w.yBodyRot, w.getYHeadRot()}) if (Math.abs(net.minecraft.util.Mth.wrapDegrees(y - yaw)) > 25) h.fail("looks elsewhere after " + t + ": " + y + " and not " + yaw);
        });
        h.runAfterDelay(80, () -> { w.discard(); p.discard(); h.succeed(); });
    }

    private static void shun(ServerPlayer p, ServerLevel l) { p.getPersistentData().putLong(TownAlarm.GRUDGE, l.getGameTime() + 24000); }

    /** The place for the town is looked for without its plan, so where its landing is has to be known there. */
    @GameTest(template = "empty")
    public static void theLandingIsWhereItIsLookedFor(GameTestHelper h) {
        net.minecraft.core.BlockPos p = com.fimkov.witchsatelier.world.kalhn.KalhnPlan.get().pier(0, 0, 0), q = com.fimkov.witchsatelier.world.kalhn.KalhnPlace.landing(0, 0);
        h.assertTrue(p.equals(q), "it is at " + p.toShortString() + ", not at " + q.toShortString());
        h.succeed();
    }

    /** From the door of every house of Kalhn one can walk up to each of its floors and down again. */
    @GameTest(template = "empty")
    public static void everyFloorOfAHouseCanBeReached(GameTestHelper h) {
        var shut = com.fimkov.witchsatelier.world.kalhn.KalhnHomeLook.shut(com.fimkov.witchsatelier.world.kalhn.KalhnPlan.get());
        h.assertTrue(shut.isEmpty(), shut.size() + " cannot: " + shut);
        h.succeed();
    }

    /** The cartographer has a map among what they may offer, and it bears the mark of the ferry. */
    @GameTest(template = "empty")
    public static void theCartographerMapsTheFerry(GameTestHelper h) {
        net.minecraft.core.BlockPos pier = h.absolutePos(new net.minecraft.core.BlockPos(1, 1, 1));
        var map = com.fimkov.witchsatelier.trade.FerryMap.to(h.getLevel(), pier);
        var marks = map.get(net.minecraft.core.component.DataComponents.MAP_DECORATIONS).decorations().values();
        h.assertTrue(marks.size() == 1, "marks: " + marks.size());
        var m = marks.iterator().next();
        h.assertTrue(m.type().value() == com.fimkov.witchsatelier.trade.FerryMap.HAT.get() && m.x() == pier.getX() && m.z() == pier.getZ(), "the mark is " + m);
        h.assertTrue(net.minecraft.world.item.MapItem.getSavedData(map, h.getLevel()) != null, "nothing is drawn on it");
        var all = net.minecraft.world.entity.npc.VillagerTrades.TRADES.get(net.minecraft.world.entity.npc.VillagerProfession.CARTOGRAPHER).get(2);
        h.assertTrue(java.util.Arrays.stream(all).anyMatch(t -> t.getClass().getName().contains("FerryMap")), "no cartographer offers it");
        h.succeed();
    }

    /** Who comes to live in the town rings for the boat, sits down in it, and gets off at the landing, the place of the dead one theirs. */
    @GameTest(template = "empty", batch = "kalhn_ferry_5", timeoutTicks = 2000)
    public static void whoTakesAPlaceComesByTheFerry(GameTestHelper h) {
        Water w = new Water(h, 4);
        for (BlockPos b : new BlockPos[]{w.homeBell, w.farBell}) for (BlockPos q : BlockPos.betweenClosed(b.offset(-1, -1, -9), b.offset(3, -1, 9))) w.l.setBlock(q, Blocks.STONE.defaultBlockState(), 2);
        BlockPos bed = w.homeBell.offset(1, 0, -6), pier = w.farBell.offset(2, 0, 0);
        TownWitchEntity dead = com.fimkov.witchsatelier.registry.ModEntities.TOWN_WITCH.get().create(w.l);
        dead.setLook(5, com.fimkov.witchsatelier.entity.TownLook.GROWN, 0);
        dead.shop(2);
        dead.live(List.of(new TownWitchEntity.Stop(0, TownWitchEntity.BED, bed, 0)), List.of());
        dead.town(w.home.above(60), w.homeBell.offset(2, 0, 0));
        java.util.List<TownWitchEntity> two = new java.util.ArrayList<>();
        for (int i = 0; i < 2; i++) {
            TownWitchEntity n = TownWitchEntity.inPlace(w.l, dead.place());
            h.assertTrue(n.getUUID().equals(dead.getUUID()) && n.shop() == 2 && bed.equals(n.home()), "they do not take the place");
            if (i == 1) n.setUUID(java.util.UUID.randomUUID());
            n.moveTo(pier.getX() + 0.5, pier.getY(), pier.getZ() + 8 - i, 180, 0);
            n.arriveBy(pier);
            w.l.addFreshEntity(n);
            two.add(n);
        }
        boolean[] rode = {false, false};
        int[] over = {0};
        TownWitchEntity crew = w.boat.ferryman();
        h.onEachTick(() -> {
            for (int i = 0; i < 2; i++) rode[i] |= two.get(i).getVehicle() == w.boat && w.boat.underway();
            // what an earlier run that failed has left there is loaded a little later
            for (Entity e : w.l.getEntities((Entity) null, new AABB(w.home).inflate(48), e -> (e instanceof FerryEntity || e instanceof TownWitchEntity) && e != w.boat && e != crew && !two.contains(e))) e.discard();
            if (w.boat.ferryman() != crew) h.fail("a passenger is taken for the one who rows");
        });
        h.succeedWhen(() -> {
            for (int i = 0; i < 2; i++) h.assertTrue(rode[i] && two.get(i).pier() == null, "not over yet: " + two.get(i).position() + " " + two.get(i).getVehicle() + " the boat away " + w.boat.away() + " underway " + w.boat.underway());
            if (over[0]++ < 45) h.fail("they live on for a while");
            for (TownWitchEntity e : two) h.assertTrue(e.getZ() < w.home.getZ() + 9 && e.getY() > w.home.getY() + 1, "they are not ashore: " + e.position());
            for (Entity e : w.l.getEntities((Entity) null, new AABB(w.home).inflate(48), e -> !(e instanceof ServerPlayer))) e.discard();
            w.p.getServer().getPlayerList().remove(w.p);
            w.chunks(false);
        });
    }

    /** Whose place is free is still known after the world was closed, and somebody new does not come before the time. */
    @GameTest(template = "empty")
    public static void thePlacesOfTheDeadAreKept(GameTestHelper h) {
        String wrong = com.fimkov.witchsatelier.world.kalhn.KalhnGoneCheck.run(h.getLevel());
        h.assertTrue(wrong == null, wrong);
        h.succeed();
    }
}
