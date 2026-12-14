package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.fx.FlightTrail;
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
        dash = -1;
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
            } else if (!p.level().noCollision(p, p.getBoundingBox().move(0, -HOP_FROM, 0))) {
                // the heels clicked on or just over the ground: always the same spring up, however high the jump
                // before it had carried her by the time the shoes came on
                TakeoffFx.lifted(p);
                takeoff = TakeoffCurve.GUST_AT;
                takeoffFrom = 0;
                liftOff = true;
            }
        }

        if (takeoff < 0 && p.onGround() && airborne > 10 && vertical <= 0) {
            airborne = 0;
            TakeoffFx.landed(p, lastFlight);
            PacketDistributor.sendToServer(new Payloads.BootsJoin());
            return;
        }
        if (!p.onGround()) airborne++;
        // in flight, jump and sneak rise and sink smoothly, as in creative: the spring up is the takeoff's alone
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
        // the heel seal's push, on the sprint key: a beat drawing the heels in, then she is shot the way she looks
        boolean sprint = mc.screen == null && mc.options.keySprint.isDown();
        if (sprint && !sprintWas && dash < 0 && sinceDash > DASH_COOLDOWN && !SpellFxClient.soarHover(p) && (takeoff < 0 || takeoff > TakeoffCurve.GUST_AT)) {
            // a push cuts short the takeoff's ease-out
            takeoff = -1;
            dash = 0;
            dashDir = p.getLookAngle();
            SoleSeals.clicked(p);
        }
        sprintWas = sprint;
        sinceDash++;
        if (dash >= 0) {
            double force = Math.max(DASH_SPEED, speed * 2.6);
            if (dash < DASH_WINDUP) {
                // the wind-up: she checks, heels drawn in
                nx = v.x * 0.55;
                nz = v.z * 0.55;
                rise = rise * 0.5;
            } else {
                int t = dash - DASH_WINDUP;
                if (t == 0) {
                    FlightTrail.dash(p);
                    p.playSound(net.minecraft.sounds.SoundEvents.WIND_CHARGE_BURST.value(), 0.7f, 1.25f);
                    p.playSound(net.minecraft.sounds.SoundEvents.BREEZE_JUMP, 0.5f, 0.9f);
                    sinceDash = 0;
                }
                // out of the shot onto her pace: fast at first, then easing, so she feels thrown and then carried
                double keep = Math.pow(DASH_KEEP, t);
                Vec3 shot = dashDir.scale(force);
                // a little steering while thrown
                Vec3 look = p.getLookAngle();
                dashDir = dashDir.add(look.subtract(dashDir).scale(0.12)).normalize();
                nx = want.x + (shot.x - want.x) * keep;
                nz = want.z + (shot.z - want.z) * keep;
                rise = want.y + (shot.y - want.y) * keep;
            }
            if (++dash >= DASH_WINDUP + DASH_LENGTH || p.horizontalCollision) dash = -1;
        }
        boolean dashing = dash >= DASH_WINDUP;
        if (dashing) {
            // the push carries her up or down as well, the way she looked
        } else if (takeoff >= 0) {
            double peak = liftOff ? LIFT_PEAK : TakeoffCurve.peak(speed * 0.75);
            rise = TakeoffCurve.rise(takeoff, takeoffFrom, peak, want.y);
            if (!liftOff) TakeoffFx.tick(p, takeoff);
            if (++takeoff >= TakeoffCurve.LENGTH) takeoff = -1;
        } else if (dash < 0) {
            rise += (want.y - rise) * 0.3;
        }
        boolean takingOff = takeoff >= 0;
        p.setDeltaMovement(nx / 0.91, rise, nz / 0.91);
        p.resetFallDistance();
        lastFlight = new Vec3(nx, rise, nz);
        TakeoffFx.flying(p, lastFlight, takingOff);
    }

    /** The push under way: ticks into it, or -1; the way it throws her. */
    private static int dash = -1, sinceDash = 100;
    private static Vec3 dashDir = Vec3.ZERO;
    private static boolean sprintWas;
    /** Ticks of the wind-up, ticks of the push, share of the shot kept each tick, ticks between pushes,
     *  and the least speed (blocks a tick) a push throws her at. */
    private static final int DASH_WINDUP = 3, DASH_LENGTH = 22, DASH_COOLDOWN = 20;
    private static final double DASH_KEEP = 0.88, DASH_SPEED = 1.7;

    /** How far into a push's widening of the view the local witch is, 0 to 1, for the field of view. */
    public static float dashFov(float pt) {
        if (dash >= 0 && dash < DASH_WINDUP) return -0.3f * (dash + pt) / DASH_WINDUP;
        if (sinceDash > 30) return 0;
        float t = sinceDash + pt;
        return t < 2 ? t / 2 : (float) Math.pow(0.88, t - 2);
    }

    /** Share of the easy pace she drifts at across the air with no heel seal to drive her. */
    private static final double HOVER_DRIFT = 0.3;

    /** The climb (blocks a tick) the takeoff from the ground starts with: it carries her about two and a half blocks up. */
    private static final double LIFT_PEAK = 0.7;
    /** How far over the ground the heels may click for the takeoff's spring up. */
    private static final double HOP_FROM = 2.0;

    /** How far the local witch is crouched for a takeoff's wind-up, 0 to 1 (third-person pose). */
    public static float crouch(net.minecraft.world.entity.Entity e) {
        if (takeoff < 0 || e != Minecraft.getInstance().player) return 0;
        if (takeoff < TakeoffCurve.CATCH) return (takeoff + 1f) / (TakeoffCurve.CATCH + 1f);
        if (takeoff <= TakeoffCurve.GUST_AT) return 1;
        return Math.max(0, 1 - (takeoff - TakeoffCurve.GUST_AT) / 3f);
    }
}
