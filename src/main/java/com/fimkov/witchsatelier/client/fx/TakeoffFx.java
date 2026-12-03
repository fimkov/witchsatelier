package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.client.fx.StrokeParticle.Look;
import com.fimkov.witchsatelier.spell.TakeoffCurve;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * What the witch sees of her own flight on enchanted shoes in the Drawn style, all in ink lines and on her own client
 * only (others see the worn lift as before):
 * <ul>
 *     <li>a takeoff from a fall: lines streaming up past her while the shoes catch the fall, wind lines drawn in
 *     toward her and the impact frames on the wind-up, then the gust: jagged air lines bursting out from under her
 *     feet along the ground plane, a broken shock ring and streamlines shot down;</li>
 *     <li>fast flight: thin speed lines streaming past (two to five a tick) and trailing behind;</li>
 *     <li>a hard landing or a sharp turn: a smaller burst.</li>
 * </ul>
 * Strokes are counted: a few a tick while flying, one burst (two particles) per event, at most one burst every
 * {@link #BURST_COOLDOWN} ticks.
 */
public final class TakeoffFx {
    private TakeoffFx() {}

    /** Accent for the impact frame: the wind's shade tone. */
    private static final int WIND_SHADE = 0x3FB98A;
    /** Flight faster than this (blocks a tick) draws speed lines; at {@link #FAST} three a tick. */
    private static final double LINES_FROM = 0.3, FAST = 0.6;
    /** A hard landing: falling at least this fast, or flying at least {@link #HARD_FLAT} flat. */
    private static final double HARD_FALL = 0.28, HARD_FLAT = 0.35;
    /** A sharp turn: the heading swings this far (radians) within {@link #TURN_WINDOW} ticks while flying fast. */
    private static final double TURN_ANGLE = Math.toRadians(55);
    private static final int TURN_WINDOW = 4, BURST_COOLDOWN = 12;

    private static final double[] HEADING_X = new double[TURN_WINDOW], HEADING_Z = new double[TURN_WINDOW];
    private static int headingAt, headings, lastBurst = -100, clock;

    public static void tick(LocalPlayer p, int t) {
        if (!DrawnFx.drawn()) return;
        var r = p.level().random;
        double x = p.getX(), y = p.getY(), z = p.getZ();
        if (t < TakeoffCurve.CATCH) {
            for (int i = 0; i < 2; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 0.6 + r.nextDouble() * 0.8;
                DrawnFx.spawn(Look.SPEED, x + Math.cos(a) * d, y + r.nextDouble() * 1.8, z + Math.sin(a) * d,
                        0, 0.5 + r.nextDouble() * 0.4, 0, -1, 0.9f);
            }
        } else if (t == TakeoffCurve.CATCH) {
            ImpactFrame.trigger(WIND_SHADE);
            for (int i = 0; i < 9; i++) {
                double a = (i + r.nextDouble() * 0.6) * Math.PI * 2 / 9;
                double ox = Math.cos(a) * 2.4, oz = Math.sin(a) * 2.4;
                DrawnFx.spawn(Look.STREAK, x + ox, y + 0.2 + r.nextDouble() * 1.2, z + oz, -ox * 0.16, 0.02, -oz * 0.16, -1, 1.5f);
            }
        } else if (t == TakeoffCurve.GUST_AT) {
            DrawnFx.spawn(Look.AIR_BURST, x, y + 0.05, z, 0, 0, 0, -1, 1.6f);
            DrawnFx.spawn(Look.AIR_BURST, x, y - 0.1, z, 0, 0, 0, -1, 1.0f);
            DrawnFx.spawn(Look.SHOCK_RING, x, y + 0.05, z, 0, 0, 0, -1, 1.2f);
            for (int i = 0; i < 4; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 0.15 + r.nextDouble() * 0.4;
                DrawnFx.spawn(Look.STREAK, x + Math.cos(a) * d, y - 0.3, z + Math.sin(a) * d,
                        Math.cos(a) * 0.15, -0.6 - r.nextDouble() * 0.4, Math.sin(a) * 0.15, -1, 1.0f);
            }
            lastBurst = clock;
        } else if (t == TakeoffCurve.GUST_AT + 2) {
            DrawnFx.spawn(Look.SHOCK_RING, x, y - 0.6, z, 0, 0, 0, -1, 0.7f);
        }
    }

    /**
     * Each tick of soaring: speed lines and the sharp-turn burst. {@code takingOff}: in a takeoff from a fall, whose
     * own lines and burst then have the screen to themselves.
     */
    public static void flying(LocalPlayer p, Vec3 v, boolean takingOff) {
        clock++;
        double flat = Math.sqrt(v.x * v.x + v.z * v.z);
        if (flat > 0.05) {
            HEADING_X[headingAt] = v.x / flat;
            HEADING_Z[headingAt] = v.z / flat;
            headingAt = (headingAt + 1) % TURN_WINDOW;
            headings = Math.min(TURN_WINDOW, headings + 1);
        } else headings = 0;
        if (!DrawnFx.drawn() || takingOff) return;
        var r = p.level().random;
        double speed = v.length();
        if (speed > LINES_FROM) {
            int count = speed >= FAST ? 5 : speed >= (LINES_FROM + FAST) / 2 ? 3 : 2;
            double dx = v.x / speed, dy = v.y / speed, dz = v.z / speed;
            // two axes across the flight
            double ax = -dz, az = dx, al = Math.sqrt(ax * ax + az * az);
            if (al < 1e-3) { ax = 1; az = 0; al = 1; }
            ax /= al;
            az /= al;
            double bx = dy * az, by = dz * ax - dx * az, bz = -dy * ax;
            float scale = (float) Math.min(1.3, 0.7 + speed * 0.8);
            double cy = p.getY() + p.getBbHeight() * 0.5;
            for (int i = 0; i < count; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 0.6 + r.nextDouble() * 1.8, ahead = 2 + r.nextDouble() * 5;
                double ox = (ax * Math.cos(a) + bx * Math.sin(a)) * d, oy = by * Math.sin(a) * d, oz = (az * Math.cos(a) + bz * Math.sin(a)) * d;
                DrawnFx.spawn(Look.SPEED, p.getX() + ox + v.x * ahead, cy + oy + v.y * ahead, p.getZ() + oz + v.z * ahead,
                        v.x * 0.02, v.y * 0.02, v.z * 0.02, -1, scale);
            }
            // trailing just behind the feet
            if (clock % 2 == 0)
                DrawnFx.spawn(Look.SPEED, p.getX() - v.x * 2, p.getY() + 0.1 - v.y * 2, p.getZ() - v.z * 2, v.x * 0.02, v.y * 0.02, v.z * 0.02, -1, scale * 0.8f);
        }
        if (headings == TURN_WINDOW && flat > HARD_FLAT && clock - lastBurst > BURST_COOLDOWN) {
            int newest = Math.floorMod(headingAt - 1, TURN_WINDOW), oldest = headingAt;
            double dot = HEADING_X[newest] * HEADING_X[oldest] + HEADING_Z[newest] * HEADING_Z[oldest];
            if (Math.acos(Mth.clamp(dot, -1, 1)) > TURN_ANGLE) {
                lastBurst = clock;
                DrawnFx.spawn(Look.AIR_BURST, p.getX(), p.getY() + 0.4, p.getZ(), 0, 0, 0, -1, 0.6f);
                for (int i = 0; i < 2; i++)
                    DrawnFx.spawn(Look.SICKLE, p.getX() - v.x * 1.5, p.getY() + 0.6 + i * 0.5, p.getZ() - v.z * 1.5, -v.x * 0.1, 0, -v.z * 0.1, -1, 1.2f);
            }
        }
    }

    /** Landing on the shoes, from flight at {@code v} (the last tick in the air). */
    public static void landed(LocalPlayer p, Vec3 v) {
        headings = 0;
        if (!DrawnFx.drawn() || clock - lastBurst <= BURST_COOLDOWN) return;
        if (-v.y < HARD_FALL && Math.sqrt(v.x * v.x + v.z * v.z) < HARD_FLAT) return;
        lastBurst = clock;
        DrawnFx.spawn(Look.AIR_BURST, p.getX(), p.getY() + 0.05, p.getZ(), 0, 0, 0, -1, 0.75f);
        DrawnFx.spawn(Look.SHOCK_RING, p.getX(), p.getY() + 0.05, p.getZ(), 0, 0, 0, -1, 0.7f);
    }
}
