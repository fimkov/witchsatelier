package com.fimkov.witchsatelier.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * How somebody new comes to live in Kalhn: down the shore to the pier, a pull at the bell, over with the ferry like everybody
 * else, and up from the landing into the life they have there. What to do next follows from where they and the boat are, so
 * that it goes on after the world was closed.
 */
final class TownArrival extends Goal {
    /** After so long they give up on the boat, and are at home when nobody looks. */
    static final int PATIENCE = 4800;
    private final TownWitchEntity w;
    private FerryEntity boat;
    private List<BlockPos> way = List.of();
    private int at, planned, rang, sat, seat, landed;
    private boolean spoke;

    TownArrival(TownWitchEntity w) {
        this.w = w;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() { return w.pier() != null && !w.fright().on(); }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void start() { way = List.of(); planned = 0; }

    @Override
    public void stop() { w.getNavigation().stop(); }

    private void look(Vec3 to) {
        float yaw = (float) Math.toDegrees(Math.atan2(w.getX() - to.x, to.z - w.getZ()));
        w.setYRot(Mth.approachDegrees(w.getYRot(), yaw, 9));
        w.yBodyRot = w.getYRot();
        w.getLookControl().setLookAt(to.x, w.getEyeY(), to.z);
    }

    private void go(Vec3 to, double pace) { w.getMoveControl().setWantedPosition(to.x, to.y, to.z, pace); }

    @Override
    public void tick() {
        // it is asked only every other tick whether it is over
        if (w.pier() == null) return;
        if (++w.arriving > PATIENCE && w.level().getNearestPlayer(w, 24) == null) { w.stopRiding(); w.arrived(); w.settle(); return; }
        if (boat == null || boat.isRemoved()) {
            boat = null;
            if (w.tickCount % 20 != 0) return;
            for (FerryEntity f : w.level().getEntitiesOfClass(FerryEntity.class, w.getBoundingBox().inflate(170, 12, 170)))
                if (f.serves(w.pier())) boat = f;
            if (boat == null) return;
        }
        if (w.getVehicle() == boat) { ride(); return; }
        if (boat.aboard(w)) { way = List.of(); boat.seat(w, false); return; }
        // over there: from here on it is their town
        if (w.landing() != null && w.distanceToSqr(Vec3.atCenterOf(w.landing())) < w.distanceToSqr(Vec3.atCenterOf(w.pier()))) { home(); return; }
        ashore();
    }

    /** Along the pier to the bell, and aboard as soon as the boat is there. */
    private void ashore() {
        boolean here = boat.away() && !boat.underway();
        Vec3 gang = boat.world(boat.position(), -4.4, FerryEntity.DECK + 0.5, 0);
        Vec3 spot = Vec3.atBottomCenterOf(w.pier()).add(-0.6 + 0.9 * (w.getId() % 2), 0, 1.3 + 1.2 * (w.getId() % 3));
        double d = Math.hypot(w.getX() - spot.x, w.getZ() - spot.z);
        if (d > 6 || !way.isEmpty() && at < way.size()) { walk(BlockPos.containing(spot.x, spot.y + 0.1, spot.z)); return; }
        if (here) {
            // one after the other, and first to the gangway
            if (!first()) look(boat.position());
            else if (gang.distanceToSqr(w.position()) > 0.12) go(gang, 0.7);
            else { w.getNavigation().stop(); boat.seat(w, true); }
            return;
        }
        if (d > 0.5) { go(spot, 0.6); return; }
        w.getNavigation().stop();
        BlockPos bell = w.pier().offset(-2, 0, 0);
        if (!boat.underway() && !boat.away() && first() && w.tickCount > rang) {
            look(Vec3.atCenterOf(bell));
            if (w.act() != TownWitchEntity.LIGHT) { w.act(TownWitchEntity.LIGHT, 30); return; }
            if (w.actLeft() > 14) return;
            rang = w.tickCount + 400;
            if (w.level().getBlockState(bell).getBlock() instanceof BellBlock b) b.attemptToRing(w, w.level(), bell, Direction.NORTH);
            return;
        }
        look(boat.position());
        if (!spoke && w.level().getNearestPlayer(w, 8) instanceof Player) { spoke = true; if (w.stranger()) TownSpeech.say(w, "new_pier"); }
        if (w.act() == TownWitchEntity.IDLE && w.getRandom().nextInt(120) == 0) w.act(w.getRandom().nextBoolean() ? TownWitchEntity.SKY : TownWitchEntity.OWN, 50);
    }

    /** Whether nobody else who waits here is nearer to the gangway. */
    private boolean first() {
        for (TownWitchEntity e : w.level().getEntitiesOfClass(TownWitchEntity.class, w.getBoundingBox().inflate(9, 3, 9)))
            if (e != w && e.pier() != null && !e.isPassenger() && e.getId() < w.getId()) return false;
        return true;
    }

    private void walk(BlockPos to) {
        if (way.isEmpty()) {
            if (w.tickCount < planned || !TownWitchEntity.mayPlan(w.level())) return;
            planned = w.tickCount + 100;
            way = TownWays.route(w.level(), TownWays.under(w.level(), w.getX(), w.getY(), w.getZ()), to, 1.2, w.seed() + 1);
            at = 0;
            if (way.isEmpty()) return;
        }
        BlockPos p = way.get(at);
        if (Math.hypot(w.getX() - p.getX() - 0.5, w.getZ() - p.getZ() - 0.5) < 0.6) {
            if (++at >= way.size()) return;
            p = way.get(at);
        }
        double f = TownWays.floor(w.level(), p);
        go(new Vec3(p.getX() + 0.5, Double.isNaN(f) ? p.getY() : f, p.getZ() + 0.5), w.child() ? 1 : 0.92);
    }

    private void ride() {
        way = List.of();
        if (boat.underway() || boat.away()) {
            sat = 0;
            seat = boat.seatOf(w);
            // now at the water, now at the town ahead
            Vec3 ahead = boat.world(boat.position(), w.tickCount / 90 % 3 == 0 ? 8 : 0, 3, -20);
            w.getLookControl().setLookAt(ahead.x, ahead.y, ahead.z, 6, 20);
            if (w.act() == TownWitchEntity.IDLE && w.getRandom().nextInt(200) == 0) w.act(w.getRandom().nextBoolean() ? TownWitchEntity.POINT : TownWitchEntity.SKY, 50);
            return;
        }
        // they do not all get up at once
        if (++sat > 30 + 26 * (FerryEntity.SEATS.length - 1 - boat.seatOf(w)) && boat.leave(w)) w.stopRiding();
    }

    private void home() {
        if (landed == 0) {
            w.getNavigation().stop();
            if (w.stranger()) TownSpeech.say(w, "new_home");
            w.act(w.child() ? TownWitchEntity.CHEER : TownWitchEntity.SKY, 60);
        }
        // out of the way of the next one, each to a place of their own
        Vec3 aside = boat.world(Vec3.atBottomCenterOf(w.landing()), 0.9 * (seat % 2) - 0.7, 0, 1.5 * (seat % 3) - 1.5);
        if (landed < 45 && Math.hypot(aside.x - w.getX(), aside.z - w.getZ()) > 0.3) go(new Vec3(aside.x, w.getY(), aside.z), 0.7);
        else look(new Vec3(w.landing().getX(), 0, w.landing().getZ() - 40));
        if (++landed > 60) w.arrived();
    }
}
