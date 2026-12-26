package com.fimkov.witchsatelier.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** A look into the labyrinth dragon's head, for the GameTests and the debug films. */
public final class DragonProbe {
    private DragonProbe() {}

    public static String plan(LabyrinthDragonEntity d) {
        return d.mind.plan().name();
    }

    /** Whether it has that creature in sight now. */
    public static boolean sees(LabyrinthDragonEntity d, LivingEntity e) {
        DragonSenses.Quarry q = d.mind.senses.quarries.get(e.getUUID());
        return q != null && q.seen;
    }

    public static boolean after(LabyrinthDragonEntity d, LivingEntity e) {
        return d.mind.prey() != null && d.mind.prey().id.equals(e.getUUID());
    }

    /** Whether it knows that one to be in the air. */
    public static boolean aloft(LabyrinthDragonEntity d, LivingEntity e) {
        return d.mind.senses.aloft(e);
    }

    public static boolean suspects(LabyrinthDragonEntity d) {
        return d.mind.senses.guess() != null;
    }

    public static double fooledAt(LabyrinthDragonEntity d, Vec3 at) {
        return d.mind.senses.fooledAt(at);
    }

    /** As if it had come there and found nobody. */
    public static void fool(LabyrinthDragonEntity d, Vec3 at) {
        d.mind.senses.nothingAt(at);
    }

    public static void strike(LabyrinthDragonEntity d, LabyrinthDragonEntity.Act blow, Vec3 at) {
        d.mind.blows.begin(blow, false, null, at);
    }

    public static int breakAt(LabyrinthDragonEntity d, Vec3 at, double reach, boolean lured) {
        return DragonBreak.blow((ServerLevel) d.level(), d, at, reach, DragonBreak.MOST, -4096, lured);
    }

    /** Whether its wings bear it, for how many ticks now, how long it was at the most, how often it dived; and whether it must rest from it. */
    public static boolean flying(LabyrinthDragonEntity d) {
        return d.mind.way.wings.flying();
    }

    public static int aloft(LabyrinthDragonEntity d) {
        return d.mind.way.wings.aloft();
    }

    public static int longest(LabyrinthDragonEntity d) {
        return d.mind.way.wings.longest;
    }

    public static int dives(LabyrinthDragonEntity d) {
        return d.mind.way.wings.dives;
    }

    public static boolean winded(LabyrinthDragonEntity d) {
        return d.mind.way.wings.winded();
    }

    /** Whether it sets out to fly that way now. */
    public static boolean launch(LabyrinthDragonEntity d, Vec3 to) {
        return d.mind.way.wings.launch(to);
    }

    /** It does not try leaps first. */
    public static void eager(LabyrinthDragonEntity d) {
        d.mind.eager = true;
    }

    /** As if it had flown just now, and must rest for so long. */
    public static void tire(LabyrinthDragonEntity d, int ticks) {
        d.mind.way.wings.tire(ticks);
    }

    public static boolean leap(LabyrinthDragonEntity d, Vec3 to) {
        return d.mind.way.pounce(to, null);
    }

    /** Whether it sets itself to go through to there now; whether it is at that; what the last one broke, and the most in one tick. */
    public static boolean barge(LabyrinthDragonEntity d, Vec3 to) {
        return d.mind.way.barge.begin(to);
    }

    public static boolean barging(LabyrinthDragonEntity d) {
        return d.mind.way.barge.active();
    }

    public static int[] barged(LabyrinthDragonEntity d) {
        return new int[]{d.mind.way.barge.broke, d.mind.way.barge.most};
    }

    public static boolean stiff(LabyrinthDragonEntity d) {
        return d.stiff();
    }

    /** How much less it thinks of that blow against them, by how often they stepped out of it. */
    public static double dodged(LabyrinthDragonEntity d, LivingEntity e, LabyrinthDragonEntity.Act blow) {
        DragonSenses.Quarry q = d.mind.senses.quarries.get(e.getUUID());
        return q == null ? 0 : q.dodged(blow);
    }

    /** Whether it means to be going somewhere now, and nothing it does keeps it from that. */
    public static boolean walking(LabyrinthDragonEntity d) {
        return d.mind.way.going() && !d.mind.way.leaping() && !d.busy() && !d.asleep();
    }

    /** As if it had just had them in sight there. */
    public static void show(LabyrinthDragonEntity d, LivingEntity e) {
        d.mind.show(e);
    }

    /** What it was at in the longest tick since {@link #cost} was last asked. */
    public static String dearest(LabyrinthDragonEntity d) {
        return d.mind.dearest;
    }

    /** Milliseconds a tick of thinking took on the average, and the longest; then counts anew. */
    public static double[] cost(LabyrinthDragonEntity d) {
        DragonMind m = d.mind;
        double[] out = {m.ticks == 0 ? 0 : m.nanos / 1e6 / m.ticks, m.nanosMost / 1e6};
        m.nanos = m.nanosMost = 0;
        m.ticks = 0;
        return out;
    }

    /** Whether it makes out a house at that place, by the thought it gives to where somebody may hide. */
    public static boolean house(LabyrinthDragonEntity d, Vec3 at) {
        DragonHouse house = new DragonHouse(d, d.mind.way);
        Boolean found;
        do found = house.find(at, true); while (found == null);
        return found;
    }

    /** Whether it would find a way on its own feet or by leaps between two places over loaded ground; the way's length, or -1. */
    public static double way(ServerLevel level, Vec3 from, Vec3 to) {
        DragonSearch s = new DragonSearch(level, new DragonGround(), from, to, 3, 3, 3, false, v -> 0);
        while (!s.done) s.run(50_000_000);
        return s.reached ? s.length() : -1;
    }
}
