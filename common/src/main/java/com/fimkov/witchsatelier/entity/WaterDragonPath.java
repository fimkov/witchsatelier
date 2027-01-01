package com.fimkov.witchsatelier.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The way a {@link WaterDragonEntity} comes: out of the hole in the clouds, winding down in a widening turn, once round over
 * the place, up a little, and down on it. The body follows its head along the same line, so all of it is told by how far the
 * head has come. Worked out from a few numbers alike on the server, which strikes by it, and on the clients, which draw it;
 * everything is measured from the place it was called down on.
 */
public final class WaterDragonPath {
    /** Ticks the clouds take to open before its head shows. */
    public static final int OPEN = 28;
    /** Ticks from the strike until the last of it is gone and the clouds have closed. */
    public static final int AFTER = 280;
    private static final double STEP = 0.5;

    public final double top, low, length;
    /** When its head has come down, when it rears up to strike, and when it strikes, in ticks. */
    public final int down, rear, strike;
    /** How far it has come along its way by then. */
    public final double atDown, atRear, atStrike;
    private final double[] x, y, z, ux, uy, uz;
    private final double[] when, far, pace;

    /** {@code top}: the height of the clouds; {@code low}: that of its round; {@code seed}: from where and which way round. */
    public WaterDragonPath(double top, double low, double length, int seed) {
        this.top = top;
        this.low = low;
        this.length = length;
        double wide = Mth.clamp(length * 0.33, 13, 21), from = (seed & 1023) / 1024.0 * Math.PI * 2, way = (seed & 1024) == 0 ? 1 : -1;
        double wound = 0.95, round = 0.85;
        int fine = 2400, a = 1000, b = 900;
        double[] px = new double[fine + 1], py = new double[fine + 1], pz = new double[fine + 1];
        for (int i = 0; i <= a + b; i++) {
            double f = Math.min(1, i / (double) a), g = Math.max(0, (i - a) / (double) b);
            double turn = from + way * Math.PI * 2 * (wound * f + round * g), r = Mth.lerp(f * f * (3 - 2 * f), 7, wide);
            px[i] = Math.cos(turn) * r;
            pz[i] = Math.sin(turn) * r;
            // steep at first, level where the round begins, and with a slow swell in it
            py[i] = low + (top - low) * (1 - f) * (1 - f) + (1 - Math.cos(g * Math.PI * 2)) * 1.1;
        }
        // from the round up and over, and down on the place
        int e = a + b;
        Vec3 p0 = new Vec3(px[e], py[e], pz[e]), on = p0.subtract(px[e - 1], py[e - 1], pz[e - 1]).normalize();
        // (it leaves the round the way it was going, and only then climbs: no bend in its neck)
        Vec3 p1 = p0.add(on.scale(wide * 0.7)), p2 = p0.add(on.scale(wide * 1.1)).add(0, 6, 0), p3 = new Vec3(0, low + 22, 0);
        for (int i = e; i <= fine; i++) {
            double t = (i - e) / (double) (fine - e), s = 1 - t;
            Vec3 p = p0.scale(s * s * s * s).add(p1.scale(4 * s * s * s * t)).add(p2.scale(6 * s * s * t * t)).add(p3.scale(4 * s * t * t * t));
            px[i] = p.x;
            py[i] = p.y;
            pz[i] = p.z;
        }
        double[] at = new double[fine + 1];
        for (int i = 1; i <= fine; i++) at[i] = at[i - 1] + Math.sqrt(Mth.square(px[i] - px[i - 1]) + Mth.square(py[i] - py[i - 1]) + Mth.square(pz[i] - pz[i - 1]));
        int n = (int) Math.ceil(at[fine] / STEP) + 1;
        x = new double[n];
        y = new double[n];
        z = new double[n];
        for (int i = 0, k = 1; i < n; i++) {
            double s = Math.min(at[fine], i * STEP);
            while (k < fine && at[k] < s) k++;
            double f = Mth.clamp((s - at[k - 1]) / Math.max(1e-6, at[k] - at[k - 1]), 0, 1);
            x[i] = Mth.lerp(f, px[k - 1], px[k]);
            y[i] = Mth.lerp(f, py[k - 1], py[k]);
            z[i] = Mth.lerp(f, pz[k - 1], pz[k]);
        }
        ux = new double[n];
        uy = new double[n];
        uz = new double[n];
        Vec3 up = new Vec3(-x[0], 4, -z[0]);
        for (int i = 0; i < n; i++) {
            Vec3 t = along(i * STEP);
            // its back turns to the inside of the bend, as a swimmer leans, and never in a jerk
            Vec3 want = new Vec3(-x[i] * 0.05, 1, -z[i] * 0.05);
            want = want.subtract(t.scale(want.dot(t)));
            up = up.subtract(t.scale(up.dot(t))).normalize();
            up = up.add(want.scale(0.05)).normalize();
            ux[i] = up.x;
            uy[i] = up.y;
            uz[i] = up.z;
        }
        atDown = at[a];
        atRear = at[e];
        atStrike = at[fine];
        down = OPEN + (int) Math.round(atDown / 2.6);
        rear = down + (int) Math.round((atRear - atDown) / 2.05);
        strike = rear + (int) Math.max(18, Math.round((atStrike - atRear) / 1.95));
        when = new double[]{OPEN - 4, down, rear, strike};
        far = new double[]{0, atDown, atRear, atStrike};
        pace = new double[]{1.1, 2.35, 1.35, 3.1};
    }

    public int end() {
        return strike + AFTER;
    }

    /** How far its head has come along the way at that tick; past the end it pours on into the ground. */
    public double head(double t) {
        if (t <= when[0]) return 0;
        for (int i = 1; i < when.length; i++) {
            if (t > when[i]) continue;
            double h = when[i] - when[i - 1], f = (t - when[i - 1]) / h, g = f * f, c = g * f;
            return (2 * c - 3 * g + 1) * far[i - 1] + (c - 2 * g + f) * h * pace[i - 1] + (3 * g - 2 * c) * far[i] + (c - g) * h * pace[i];
        }
        return atStrike + (t - strike) * pace[3];
    }

    /** How much of a place along the way goes with whoever it is after: nothing at the clouds, all of it from the round on. */
    public double follows(double s) {
        double f = Mth.clamp(s / atDown, 0, 1);
        return f * f * (3 - 2 * f);
    }

    /** How wide the hole in the clouds stands open, 0 to 1 and a little over as it springs open. */
    public double hole(double t) {
        if (t <= 0) return 0;
        double w = 0.13, open = 1 - Math.exp(-0.11 * t) * (Math.cos(w * t) + 0.11 / w * Math.sin(w * t));
        double shut = Mth.clamp((t - strike - 50) / (AFTER - 60), 0, 1);
        return open * (1 - shut * shut * (3 - 2 * shut));
    }

    public Vec3 at(double s) {
        return new Vec3(read(x, s), read(y, s), read(z, s));
    }

    public Vec3 along(double s) {
        double a = Mth.clamp(s, 0, (x.length - 1) * STEP - 0.51);
        return new Vec3(read(x, a + 0.5) - read(x, a), read(y, a + 0.5) - read(y, a), read(z, a + 0.5) - read(z, a)).normalize();
    }

    /** Which way its back points there. */
    public Vec3 up(double s) {
        return new Vec3(read(ux, s), read(uy, s), read(uz, s)).normalize();
    }

    private static double read(double[] v, double s) {
        double f = Mth.clamp(s / STEP, 0, v.length - 1);
        int i = Math.min(v.length - 2, (int) f);
        return Mth.lerp(f - i, v[i], v[i + 1]);
    }
}
