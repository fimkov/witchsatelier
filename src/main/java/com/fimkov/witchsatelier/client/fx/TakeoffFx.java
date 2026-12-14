package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.client.fx.StrokeParticle.Look;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.spell.TakeoffCurve;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The witch's flight on enchanted shoes in the Drawn (storybook) style, drawn in flowing pen lines:
 * <ul>
 *     <li>a takeoff from a fall: streamlines running up past her while the shoes catch the fall, an ink flash on the
 *     wind-up, then the gust: a puff of air bursting out from under her feet as curling lines along the ground, dust
 *     curls and leaves where the ground is near, streamlines shot down and wind curves round her;</li>
 *     <li>lifting off the ground and landing: a smaller puff;</li>
 *     <li>flight: a few thin streamlines going by and wind curls trailing off her feet and hands;</li>
 *     <li>a sharp turn: a sweeping wind curve.</li>
 * </ul>
 * The puffs are also sent to the server, which passes them to the witches watching ({@link Payloads.FlightPuff}).
 * Strokes are counted: a streamline every few ticks while flying, one puff per event, at most one every {@link #BURST_COOLDOWN} ticks.
 */
public final class TakeoffFx {
    private TakeoffFx() {}

    /** Accent for the ink flash: the wind's shade tone. */
    private static final int WIND_SHADE = 0x3FB98A;
    /** Flight faster than this (blocks a tick) draws a streamline every fourth tick; at {@link #FAST} every other tick. */
    private static final double LINES_FROM = 0.3, FAST = 0.6;
    /** A hard landing: falling at least this fast, or flying at least {@link #HARD_FLAT} flat. */
    private static final double HARD_FALL = 0.28, HARD_FLAT = 0.35;
    /** The ink flash comes only when the shoes catch a long, hard fall: at least this many blocks. */
    private static final float FLASH_FALLEN = 16;
    /** A sharp turn: the heading swings this far (radians) within {@link #TURN_WINDOW} ticks while flying fast. */
    private static final double TURN_ANGLE = Math.toRadians(55);
    private static final int TURN_WINDOW = 4, BURST_COOLDOWN = 12;

    public static final byte TAKEOFF = 0, LIFT = 1, LAND = 2;

    private static final double[] HEADING_X = new double[TURN_WINDOW], HEADING_Z = new double[TURN_WINDOW];
    private static int headingAt, headings, lastBurst = -100, clock;

    public static void tick(LocalPlayer p, int t) {
        if (t == TakeoffCurve.GUST_AT) puff(TAKEOFF);
        if (!DrawnFx.drawn()) return;
        var r = p.level().random;
        double x = p.getX(), y = p.getY(), z = p.getZ();
        if (t < TakeoffCurve.CATCH) {
            for (int i = 0; i < (t % 2 == 0 ? 1 : 0); i++) { // sparse: the air is a hint, not a crowd
                double a = r.nextDouble() * Math.PI * 2, d = 0.6 + r.nextDouble() * 0.8;
                DrawnFx.spawn(Look.SPEED, x + Math.cos(a) * d, y + r.nextDouble() * 1.8, z + Math.sin(a) * d,
                        0, 0.5 + r.nextDouble() * 0.4, 0, -1, 0.9f);
            }
        } else if (t == TakeoffCurve.CATCH) {
            // air drawn in toward her feet on the wind-up
            for (int i = 0; i < 4; i++) {
                double a = (i + r.nextDouble() * 0.6) * Math.PI * 2 / 4;
                double ox = Math.cos(a) * 2.2, oz = Math.sin(a) * 2.2;
                DrawnFx.spawn(Look.STREAK, x + ox, y + 0.1 + r.nextDouble() * 1.0, z + oz, -ox * 0.12, 0.01, -oz * 0.12, -1, 1.2f);
            }
        } else if (t == TakeoffCurve.GUST_AT) {
            DrawnFx.gust(x, y, z, 1f, false);
            lastBurst = clock;
        }
    }

    /**
     * The shoes came on in a fall of {@code fallen} blocks and a takeoff begins: the ink flash shows at once when the fall
     * was a real one, so it never waits on the catch (which the ground may cut short) and never shows for a hop.
     */
    public static void started(float fallen) {
        var me = net.minecraft.client.Minecraft.getInstance().player;
        if (me != null) com.fimkov.witchsatelier.client.SoleSeals.clicked(me);
        if (DrawnFx.drawn() && fallen >= FLASH_FALLEN) ImpactFrame.trigger(WIND_SHADE);
    }

    /** Lifting off the ground on the shoes (not out of a fall). */
    public static void lifted(LocalPlayer p) {
        com.fimkov.witchsatelier.client.SoleSeals.clicked(p);
        if (clock - lastBurst <= BURST_COOLDOWN) return;
        lastBurst = clock;
        DrawnFx.gust(p.getX(), p.getY(), p.getZ(), 0.7f, false);
        puff(LIFT);
    }

    /**
     * Each tick of soaring: streamlines, trailing wind curls and the sharp-turn curve. {@code takingOff}: in a takeoff
     * from a fall, whose own lines and puff then have the screen to themselves.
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
            // a line every other tick when fast, every fourth tick otherwise: a few strokes, never a cloud around her
            int count = clock % (speed >= FAST ? 2 : 4) == 0 ? 1 : 0;
            double dx = v.x / speed, dy = v.y / speed, dz = v.z / speed;
            // two axes across the flight
            double ax = -dz, az = dx, al = Math.sqrt(ax * ax + az * az);
            if (al < 1e-3) { ax = 1; az = 0; al = 1; }
            ax /= al;
            az /= al;
            double bx = dy * az, by = dz * ax - dx * az, bz = -dy * ax;
            float scale = (float) Math.min(1.2, 0.7 + speed * 0.6);
            double cy = p.getY() + p.getBbHeight() * 0.5;
            for (int i = 0; i < count; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 0.8 + r.nextDouble() * 1.8, ahead = 2 + r.nextDouble() * 5;
                double ox = (ax * Math.cos(a) + bx * Math.sin(a)) * d, oy = by * Math.sin(a) * d, oz = (az * Math.cos(a) + bz * Math.sin(a)) * d;
                DrawnFx.spawn(Look.SPEED, p.getX() + ox + v.x * ahead, cy + oy + v.y * ahead, p.getZ() + oz + v.z * ahead,
                        v.x * 0.02, v.y * 0.02, v.z * 0.02, -1, scale);
            }
            // wind curls trailing off the feet, now one, now the other, and now and then off a hand
            double yaw = Math.toRadians(p.yBodyRot);
            double sx = Math.cos(yaw) * 0.2, sz = Math.sin(yaw) * 0.2;
            if (clock % 6 == 0) {
                double side = (clock / 6) % 2 == 0 ? 1 : -1;
                DrawnFx.spawn(Look.TRAIL, p.getX() + sx * side, p.getY() + 0.1, p.getZ() + sz * side, v.x, v.y, v.z, -1, scale);
            }
            if (clock % 14 == 0) {
                double side = (clock / 14) % 2 == 0 ? 1.8 : -1.8;
                DrawnFx.spawn(Look.TRAIL, p.getX() + sx * side, p.getY() + 1.0, p.getZ() + sz * side, v.x, v.y, v.z, -1, scale * 0.8f);
            }
        }
        if (headings == TURN_WINDOW && flat > HARD_FLAT && clock - lastBurst > BURST_COOLDOWN) {
            int newest = Math.floorMod(headingAt - 1, TURN_WINDOW), oldest = headingAt;
            double dot = HEADING_X[newest] * HEADING_X[oldest] + HEADING_Z[newest] * HEADING_Z[oldest];
            if (Math.acos(Mth.clamp(dot, -1, 1)) > TURN_ANGLE) {
                lastBurst = clock;
                for (int i = 0; i < 2; i++)
                    DrawnFx.spawn(Look.SICKLE, p.getX() - v.x * 1.5, p.getY() + 0.5 + i * 0.6, p.getZ() - v.z * 1.5, -v.x * 0.1, 0, -v.z * 0.1, -1, 1.3f);
            }
        }
    }

    /** Landing on the shoes, from flight at {@code v} (the last tick in the air). */
    public static void landed(LocalPlayer p, Vec3 v) {
        headings = 0;
        double flat = Math.sqrt(v.x * v.x + v.z * v.z);
        if (clock - lastBurst <= BURST_COOLDOWN) return;
        if (-v.y < HARD_FALL && flat < HARD_FLAT) return;
        lastBurst = clock;
        DrawnFx.gust(p.getX(), p.getY(), p.getZ(), 0.8f, true);
        puff(LAND);
    }

    /**
     * A takeoff out of a fall that the ground cut short before the shoes caught her (switched on just above it): it
     * lands as a hard landing (its ink flash already showed when the shoes came on).
     */
    public static void cutShort(LocalPlayer p) {
        if (clock - lastBurst <= BURST_COOLDOWN) return;
        lastBurst = clock;
        DrawnFx.gust(p.getX(), p.getY(), p.getZ(), 0.8f, true);
        puff(LAND);
    }

    /** Tells the server, which passes it on to the witches watching (they draw it in their own style). */
    private static void puff(byte kind) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        var puff = new Payloads.FlightPuff(kind);
        if (mc.getConnection() != null && mc.getConnection().hasChannel(puff)) PacketDistributor.sendToServer(puff);
    }
}
