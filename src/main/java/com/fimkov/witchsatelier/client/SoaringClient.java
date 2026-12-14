package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.fx.SpellFxClient;
import com.fimkov.witchsatelier.client.fx.TakeoffFx;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.spell.TakeoffCurve;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class SoaringClient {
    private SoaringClient() {}

    /** Blocks this player has soared on enchanted shoes, as the server last told it; shown on the shoes' tooltip. */
    public static double windHabit;

    private static int airborne;

    private static double rise;

    private static boolean wasSoaring;
    /** Tick of a takeoff from a fall ({@link TakeoffCurve}), or -1. */
    private static int takeoff = -1;
    private static double takeoffFrom;
    /** The flight on the last tick, for a landing's burst. */
    private static Vec3 lastFlight = Vec3.ZERO;
    /** Jump held last tick: pressing it near the ground is a lift-off. */
    private static boolean rising;
    /** The takeoff under way is a lift-off from the ground: a gust straight away, stronger than the cruise climb. */
    private static boolean liftOff;

    private static void reset() {
        airborne = 0;
        rise = 0;
        wasSoaring = false;
        takeoff = -1;
        liftOff = false;
        lastFlight = Vec3.ZERO;
        rising = false;
    }

    public static void onClientTick(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || p.isPassenger() || p.isInWater() || p.getAbilities().flying) { reset(); return; }
        double speed = SpellFxClient.soarSpeed(p);
        if (speed <= 0) { reset(); return; }
        float forward = p.input.forwardImpulse, left = p.input.leftImpulse;
        double vertical = (p.input.jumping ? 1 : 0) - (p.input.shiftKeyDown ? 1 : 0);
        Vec3 v = p.getDeltaMovement();
        if (!wasSoaring) {
            wasSoaring = true;
            SoleSeals.clicked(p);
            if (TakeoffCurve.starts(p.onGround(), v.y)) {
                takeoff = 0;
                liftOff = false;
                takeoffFrom = v.y;
                TakeoffFx.started(p.fallDistance);
            }
        }

        if (takeoff < 0 && p.onGround() && airborne > 10 && vertical <= 0) {
            airborne = 0;
            TakeoffFx.landed(p, lastFlight);
            PacketDistributor.sendToServer(new Payloads.BootsJoin());
            return;
        }
        if (!p.onGround()) airborne++;
        // on the shoes she hovers rather than stands (onGround stays false): rising from just above the ground is a lift-off
        if (vertical > 0 && !rising && takeoff < 0 && !p.level().noCollision(p, p.getBoundingBox().move(0, -0.6, 0))) {
            // a tap of jump throws her a few blocks up rather than one: the gust of a takeoff, without its catch
            TakeoffFx.lifted(p);
            takeoff = TakeoffCurve.GUST_AT;
            takeoffFrom = 0;
            liftOff = true;
        }
        rising = vertical > 0;
        double yaw = Math.toRadians(p.getYRot());
        Vec3 ahead = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), leftward = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        Vec3 flat = ahead.scale(forward).add(leftward.scale(left));
        if (flat.lengthSqr() > 1) flat = flat.normalize();
        // without a heel seal nothing drives her across the air: she drifts, though she rises and sinks as ever
        double across = SpellFxClient.soarHover(p) ? Math.min(speed, com.fimkov.witchsatelier.spell.SoaringSpeed.BASE) * HOVER_DRIFT : speed;
        Vec3 want = new Vec3(flat.x * across, vertical * speed * 0.75, flat.z * across);

        if (p.verticalCollision) {
            rise = 0;
            if (takeoff >= 0 && takeoff < TakeoffCurve.CATCH && p.onGround()) TakeoffFx.cutShort(p);
            if (takeoff >= 0 && takeoff != TakeoffCurve.GUST_AT) takeoff = -1;
        }

        double nx = v.x + (want.x - v.x) * 0.3, nz = v.z + (want.z - v.z) * 0.3;
        if (takeoff >= 0) {
            double peak = liftOff ? Math.max(LIFT_PEAK, TakeoffCurve.peak(speed * 0.75)) : TakeoffCurve.peak(speed * 0.75);
            rise = TakeoffCurve.rise(takeoff, takeoffFrom, peak, want.y);
            if (!liftOff) TakeoffFx.tick(p, takeoff);
            if (++takeoff >= TakeoffCurve.LENGTH) takeoff = -1;
        } else {
            rise += (want.y - rise) * 0.3;
        }
        boolean takingOff = takeoff >= 0;
        p.setDeltaMovement(nx / 0.91, rise, nz / 0.91);
        p.resetFallDistance();
        lastFlight = new Vec3(nx, rise, nz);
        TakeoffFx.flying(p, lastFlight, takingOff);
    }

    /** Share of the easy pace she drifts at across the air with no heel seal to drive her. */
    private static final double HOVER_DRIFT = 0.3;

    /** The climb (blocks a tick) a lift-off from the ground starts with: a tap of jump carries her about three and a half blocks up. */
    private static final double LIFT_PEAK = com.fimkov.witchsatelier.spell.SoaringSpeed.CAP;

    /** How far the local witch is crouched for a takeoff's wind-up, 0 to 1 (third-person pose). */
    public static float crouch(net.minecraft.world.entity.Entity e) {
        if (takeoff < 0 || e != Minecraft.getInstance().player) return 0;
        if (takeoff < TakeoffCurve.CATCH) return (takeoff + 1f) / (TakeoffCurve.CATCH + 1f);
        if (takeoff <= TakeoffCurve.GUST_AT) return 1;
        return Math.max(0, 1 - (takeoff - TakeoffCurve.GUST_AT) / 3f);
    }
}
