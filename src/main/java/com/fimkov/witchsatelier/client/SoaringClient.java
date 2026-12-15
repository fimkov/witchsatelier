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
        brakeAmount = 0;
        brakeWas = false;
        stopHeld = false;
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
        // the forefoot seal only holds her up: across the air she drifts, slower still with no heel seal; speed comes
        // from the heel seal's push alone, and after it she coasts
        boolean hover = SpellFxClient.soarHover(p);
        double drift = Math.min(speed, com.fimkov.witchsatelier.spell.SoaringSpeed.BASE) * (hover ? HOVER_DRIFT : DRIFT);
        Vec3 want = new Vec3(flat.x * drift, vertical * speed * 0.75, flat.z * drift);

        if (p.verticalCollision) {
            rise = 0;
            if (takeoff >= 0 && takeoff < TakeoffCurve.CATCH && p.onGround()) TakeoffFx.cutShort(p);
            if (takeoff >= 0 && takeoff != TakeoffCurve.GUST_AT) takeoff = -1;
        }

        // her own pace from last tick, not the game's: its air control would nudge her on for as long as forward is held
        double hx = p.horizontalCollision || lastFlight == Vec3.ZERO ? v.x : lastFlight.x;
        double hz = p.horizontalCollision || lastFlight == Vec3.ZERO ? v.z : lastFlight.z;
        double hs = Math.sqrt(hx * hx + hz * hz);
        double nx, nz;
        if (!hover && hs > drift + 0.02) {
            // coasting on a push: the air takes the speed off slowly; back or sneak brakes hard; the keys turn her
            // a little, as a gliding bird turns, but add nothing to her speed
            boolean braking = p.input.shiftKeyDown || flat.lengthSqr() > 0 && flat.x * hx + flat.z * hz < -0.3 * hs;
            stopHeld = false;
            if (braking) brakeDir = new Vec3(hx / hs, 0, hz / hs);
            double drag = braking ? BRAKE : GLIDE;
            // the first beat of a hard brake: the air she checks against puffs out ahead of her
            if (braking && !brakeWas && hs > 0.6) {
                Vec3 at = p.position().add(hx / hs * 0.9, 0.9, hz / hs * 0.9);
                for (int i = 0; i < 10; i++) {
                    double a = i / 10.0 * Math.PI * 2;
                    double sx = -hz / hs * Math.cos(a) * 0.12, sz = hx / hs * Math.cos(a) * 0.12, sy = Math.sin(a) * 0.12;
                    p.level().addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD, at.x, at.y, at.z,
                            hx * 0.25 + sx, sy, hz * 0.25 + sz);
                }
                p.playSound(net.minecraft.sounds.SoundEvents.BREEZE_LAND, 0.5f, 1.3f);
            }
            // she is thrown back at once, the harder the faster she was going, and held there while she brakes
            if (braking) brakeAmount = Math.max(brakeAmount, (float) Math.min(1, 0.45 + hs * 0.6));
            brakeWas = braking;
            if (!braking && flat.lengthSqr() > 0) {
                double turn = Math.atan2(flat.x * hz - flat.z * hx, flat.x * hx + flat.z * hz);
                double by = -Math.max(-STEER, Math.min(STEER, turn));
                double c = Math.cos(by), sn = Math.sin(by);
                double rx = hx * c - hz * sn, rz = hx * sn + hz * c;
                hx = rx; hz = rz;
            }
            nx = hx * drag;
            nz = hz * drag;
        } else {
            // a brake brings her to a stop and holds her there while the key against her way is still down: she
            // does not drift back the moment she has stopped
            if (brakeWas) { stopHeld = true; brakeDir = hs > 1e-4 ? new Vec3(hx / hs, 0, hz / hs) : brakeDir; }
            if (stopHeld && !(p.input.shiftKeyDown || flat.lengthSqr() > 0 && flat.x * brakeDir.x + flat.z * brakeDir.z < -0.3))
                stopHeld = false;
            if (stopHeld) want = new Vec3(0, want.y, 0);
            brakeWas = false;
            nx = hx + (want.x - hx) * 0.3;
            nz = hz + (want.z - hz) * 0.3;
        }
        // the heel seal's push, on the sprint key: a beat drawing the heels in, then she is shot the way she looks.
        // The seal holds three pushes and fills again one at a time; three struck fast one on another make a rush
        boolean sprint = mc.screen == null && mc.options.keySprint.isDown();
        if (sprint && !sprintWas && charges >= 1 && (dash < 0 || dash >= DASH_WINDUP)
                && !SpellFxClient.soarHover(p) && (takeoff < 0 || takeoff > TakeoffCurve.GUST_AT)) {
            // a push cuts short the takeoff's ease-out
            takeoff = -1;
            boolean chained = dash >= 0 || hs > Math.max(speed, drift) * 1.2;
            chain = chained && sinceChain < RUSH_WINDOW ? chain + 1 : 1;
            if (chain == 1) sinceChain = 0;
            rush = chain >= 3;
            if (rush) chain = 0;
            // a push on from one under way needs no wind-up: she is already moving
            dash = chained ? DASH_WINDUP : 0;
            charges -= 1;
            sinceSpent = 0;
            dashDir = p.getLookAngle();
            dashFrom = Math.max(hs, 0);
            SoleSeals.clicked(p);
        }
        sprintWas = sprint;
        sinceDash++;
        sinceChain++;
        if (++sinceSpent > RECHARGE_AFTER && charges < CHARGES) charges = Math.min(CHARGES, charges + 1f / RECHARGE);
        if (dash >= 0) {
            // a push on top of a push throws her on from the speed she has; a rush, harder and longer
            double force = Math.max(Math.max(DASH_SPEED, speed * 2.6), dashFrom * 0.75 + DASH_SPEED * 0.55) * (rush ? RUSH_FORCE : 1);
            if (dash < DASH_WINDUP) {
                // the wind-up: she checks, heels drawn in
                nx = v.x * 0.55;
                nz = v.z * 0.55;
                rise = rise * 0.5;
            } else {
                int t = dash - DASH_WINDUP;
                if (t == 0) {
                    FlightTrail.dash(p);
                    if (rush) {
                        FlightTrail.dash(p);
                        p.playSound(net.minecraft.sounds.SoundEvents.WIND_CHARGE_BURST.value(), 1.0f, 0.8f);
                    }
                    p.playSound(net.minecraft.sounds.SoundEvents.WIND_CHARGE_BURST.value(), 0.7f, 1.25f);
                    p.playSound(net.minecraft.sounds.SoundEvents.BREEZE_JUMP, 0.5f, 0.9f);
                    sinceDash = 0;
                }
                // out of the shot onto her pace: fast at first, then easing, so she feels thrown and then carried
                double keep = Math.pow(rush ? RUSH_KEEP : DASH_KEEP, t);
                Vec3 shot = dashDir.scale(force);
                // a little steering while thrown
                Vec3 look = p.getLookAngle();
                dashDir = dashDir.add(look.subtract(dashDir).scale(0.12)).normalize();
                // it settles onto her flying pace along the push, which she then coasts off
                double cx = dashDir.x, cz = dashDir.z, cl = Math.sqrt(cx * cx + cz * cz);
                double cruise = Math.max(speed, drift);
                double ux = cl > 1e-4 ? cx / cl * cruise : 0, uz = cl > 1e-4 ? cz / cl * cruise : 0;
                nx = ux + (shot.x - ux) * keep;
                nz = uz + (shot.z - uz) * keep;
                rise = want.y + (shot.y - want.y) * keep;
            }
            if (++dash >= DASH_WINDUP + DASH_LENGTH || p.horizontalCollision) { dash = -1; rush = false; }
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
        if (!brakeWas) brakeAmount *= 0.84f;
        boolean takingOff = takeoff >= 0;
        p.setDeltaMovement(nx / 0.91, rise, nz / 0.91);
        p.resetFallDistance();
        lastFlight = new Vec3(nx, rise, nz);
        TakeoffFx.flying(p, lastFlight, takingOff);
    }

    /** The push under way: ticks into it, or -1; the way it throws her. */
    private static int dash = -1, sinceDash = 100;
    private static Vec3 dashDir = Vec3.ZERO;
    private static boolean sprintWas, brakeWas, stopHeld;
    private static Vec3 brakeDir = Vec3.ZERO;
    /** Ticks of the wind-up, ticks of the push, share of the shot kept each tick, ticks between pushes,
     *  and the least speed (blocks a tick) a push throws her at. */
    private static final int DASH_WINDUP = 3, DASH_LENGTH = 22, DASH_COOLDOWN = 0;
    /** Pushes the heel seal holds, ticks to fill one again, ticks after a push before it starts filling, and the
     *  ticks three pushes must fall in to make a rush. */
    private static final int CHARGES = 3, RECHARGE = 30, RECHARGE_AFTER = 12, RUSH_WINDOW = 16;
    /** A rush's throw against a push's, and the share of it kept each tick. */
    private static final double RUSH_FORCE = 1.7, RUSH_KEEP = 0.91;
    private static float charges = CHARGES;
    private static int chain, sinceChain = 100, sinceSpent = 100;
    private static boolean rush;
    private static double dashFrom;

    /** The pushes the local witch's heel seal holds now, 0 to 3 (fractions filling), and ticks since she spent one. */
    public static float charges() { return charges; }
    public static int sinceSpent() { return sinceSpent; }
    public static boolean rushing() { return rush && dash >= DASH_WINDUP; }
    private static final double DASH_KEEP = 0.88, DASH_SPEED = 1.7;

    /** How hard the local witch is braking, 0 to 1: thrown back while she brakes, swinging upright after. */
    public static float braking() {
        return brakeAmount;
    }

    /** How hard the local witch is braking, rising while she brakes and fading after, 0 to 1. */
    private static float brakeAmount;

    /** How far into a push's widening of the view the local witch is, 0 to 1, for the field of view. */
    public static float dashFov(float pt) {
        if (dash >= 0 && dash < DASH_WINDUP) return -0.3f * (dash + pt) / DASH_WINDUP;
        if (sinceDash > 30) return 0;
        float t = sinceDash + pt;
        return t < 2 ? t / 2 : (float) Math.pow(0.88, t - 2);
    }

    /** Share of the easy pace she drifts at across the air with no heel seal to drive her. */
    private static final double HOVER_DRIFT = 0.3;
    /** Share of the easy pace she drifts at between pushes with both seals lit. */
    private static final double DRIFT = 0.42;
    /** Speed kept each tick coasting after a push (about four seconds from full pace to a drift), braking, and the
     *  most the keys turn her a tick while coasting (radians). */
    private static final double GLIDE = 0.985, BRAKE = 0.82, STEER = 0.05;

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
