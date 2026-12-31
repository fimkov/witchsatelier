package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.entity.DragonBody;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Mood;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;

import static com.fimkov.witchsatelier.client.model.DragonShape.*;

/**
 * How the dragon stands from frame to frame. {@link DragonActs} says what the body should do; here damped springs carry it
 * there, feet hold the ground they stand on until they step, and the tail, neck and wings are drawn after the body with their
 * own weight. The state goes on by the time that passed between two frames in small steps, so it moves alike at any frame
 * rate, and works in the world's own space, so nothing slides when the body turns.
 */
public final class DragonMotion {
    /** The ground: the top of the highest thing to stand on at x, z that is not above the given height; very low if none. */
    public interface Ground {
        float top(double x, double z, double from);

        /** The box, from this block's own corner, that keeps a body out of it: its lower then its upper corner; false if nothing does. */
        boolean block(int x, int y, int z, float[] box);
    }

    /** A blow on the ground this step made: where, and how hard (1 a walking foot). */
    public record Thud(double x, double y, double z, float power) {}

    // channels of the body's springs ---------------------------------------------------------------------------------
    static final int HX = 0, HY = 1, HZ = 2, PITCH = 3, ROLL = 4, TWIST = 5, ARCH = 6, BYAW = 7, NX = 8, NY = 9, NZ = 10, HYAW = 11, HPITCH = 12, HROLL = 13,
            JAW = 14, TONGUE = 15, FRILL = 16, LID = 17, NOSE = 19, SPREAD = 20, FLARE = 22, TIGHT = 24, HANG = 26, FLAP = 28, TLIFT = 30, TWAG = 31, TSTIFF = 32, TIP = 33, SWEEP = 34,
            CHANNELS = 35;
    static final float[] RATES = new float[CHANNELS], DAMP = new float[CHANNELS];

    static {
        Arrays.fill(RATES, 5);
        Arrays.fill(DAMP, 0.85f);
        for (int c : new int[]{NX, NY, NZ}) { RATES[c] = 4.6f; DAMP[c] = 0.8f; }
        for (int c : new int[]{HYAW, HPITCH, HROLL}) { RATES[c] = 6; DAMP[c] = 0.8f; }
        RATES[JAW] = 10;
        RATES[LID] = RATES[LID + 1] = 24;
        DAMP[LID] = DAMP[LID + 1] = 1;
        RATES[FRILL] = 7;
        DAMP[FRILL] = 0.55f;
        for (int c = SPREAD; c <= HANG + 1; c++) RATES[c] = 3.6f;
        RATES[TSTIFF] = 5;
        RATES[SWEEP] = 13;
        RATES[NOSE] = 16;
    }

    /** How far ahead of the middle the neck begins. */
    static final float NECK_ROOT = 4.1f;
    private static final float HIP_REST = 4.1f, SPINE_LEN = DragonBody.SHOULDER_Z - DragonBody.HIP_Z, REACH = 6.25f, NEAR = 3.9f;
    private static final float BALL = 0.2f;
    private static final float[] HOME_X = {DragonBody.FORE_X, -DragonBody.FORE_X, DragonBody.HIND_X, -DragonBody.HIND_X},
            HOME_Z = {DragonBody.SHOULDER_Z + 0.35f, DragonBody.SHOULDER_Z + 0.35f, DragonBody.HIP_Z + 0.25f, DragonBody.HIP_Z + 0.25f};
    /** When in the cycle each foot leaves the ground, walking and running. */
    private static final float[] WALK = {0.25f, 0.75f, 0f, 0.5f}, RUN = {0.46f, 0.60f, 0f, 0.13f};

    // what the entity says -------------------------------------------------------------------------------------------
    float seconds, actTime, gazeYaw, gazePitch, gx, gy, gz, aimX;
    boolean left, gazing;
    Act act = Act.NONE;
    Mood mood = Mood.CALM;

    // springs --------------------------------------------------------------------------------------------------------
    final float[] goal = new float[CHANNELS], rate = new float[CHANNELS];
    final float[] val = new float[CHANNELS], vel = new float[CHANNELS];

    // goals that are not springs' ------------------------------------------------------------------------------------
    final boolean[] freed = new boolean[4];
    final float[] stance = new float[8], toes = new float[4];
    float sweeping, lying, curling, limp;

    // the way it goes ------------------------------------------------------------------------------------------------
    float run, going, turning, vy, breath, beat, beating, landing;
    final float curl, peerSide;

    // everything below is in blocks from this corner of the world
    private double ox, oy, oz;
    private double last = Double.NaN;
    private float px, py, pz, heading, headingVel, vx, vz, breathPhase;
    private float backGround, foreGround, backVel, foreVel, sag, airborne;
    private boolean grounded;
    private float phase, lain, gone;
    /** Laid out at once in the shape it would rest in. */
    private boolean settling;

    private final float[] footX = new float[4], footY = new float[4], footZ = new float[4], footYaw = new float[4], footSwing = new float[4],
            fromX = new float[4], fromY = new float[4], fromZ = new float[4], fromYaw = new float[4], toX = new float[4], toY = new float[4], toZ = new float[4],
            lift = new float[4], footCurl = new float[4], stepTime = new float[4];
    private final boolean[] stepping = new boolean[4], wasFree = new boolean[4];
    private final float[] freeAt = new float[12], freeVel = new float[12], freeGoal = new float[12], freeRate = new float[4], freeCurl = new float[4];

    private final float[] tail = new float[(TAILS + 1) * 3];
    private final float[] wing = new float[2 * WING_BONES * 3], wingVel = new float[2 * WING_BONES * 3];
    private final float[] neckLag = new float[3];
    /** How far walls keep the head from where it would be, in the world's directions. */
    private final float[] shoved = new float[3];
    /** How hard they press it, and the way into the wall as the body sees it; how much shorter than its curve needs the neck then is. */
    float shove, wallYaw;
    private float cramped;
    /** How far walls keep the body from where the entity stands, along the ground, and how far they turn it. */
    private float asideX, asideZ, askew;
    /** What walls take each joint of the neck aside. */
    private final float[] bent = new float[(NECKS + 1) * 3];
    /** How hard walls press each wing: it is drawn in for it. */
    private final float[] crowded = new float[2];

    /** Thuds since the renderer last looked. */
    public final Thud[] thuds = new Thud[8];
    public int thudCount;
    /** Wing beats down since the renderer last looked. */
    public int washes;

    // the outcome: for each bone x, y and z axis and place, from the entity's own place --------------------------------
    public final float[] bones = new float[BONES * 12];
    public final float[] eyeGlow = new float[2];
    /** Block and sky light on each bone, 0 to 15, kept by the renderer; below 0 until it has looked. */
    public final float[] lit = new float[BONES * 2];

    // the torso as it stands this step: axes and place of hips and chest, from the corner
    private final float[] hips = new float[12], chest = new float[12];
    private final Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f(), d = new Vector3f(), e = new Vector3f(), f = new Vector3f();
    private final float[] neckAt = new float[(NECKS + 1) * 3];
    private final Quaternionf turn = new Quaternionf();
    private final Matrix4f m1 = new Matrix4f(), m2 = new Matrix4f();
    private Ground ground;

    public DragonMotion(int seed) {
        curl = (seed & 1) == 0 ? 1 : -1;
        peerSide = (seed & 2) == 0 ? 1 : -1;
        lit[0] = -1;
        breathPhase = (seed & 15) * 0.4f;
    }

    /** A blow goes through it: the head is thrown away from it, the frill opens, the eyes shut. {@code side} is 1 for one from its left. */
    public void struck(float side, float power) {
        float k = Math.clamp(power, 0.3f, 1);
        vel[NX] -= side * 7 * k;
        vel[NY] += 4.5f * k;
        vel[NZ] -= 5 * k;
        vel[HROLL] += side * 2.6f * k;
        vel[HPITCH] += 2.2f * k;
        vel[ROLL] += side * 0.7f * k;
        vel[HY] -= 2.2f * k;
        vel[TWAG] += side * 1.6f * k;
        vel[FRILL] += 9 * k;
        vel[JAW] += 5 * k;
        vel[LID] += 26 * k;
        vel[LID + 1] += 26 * k;
    }

    // ------------------------------------------------------------------------------------------------ small helpers

    static float hash(int i, int salt) {
        int h = i * 374761393 + salt * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 32767.5f - 1;
    }

    /** Slow wandering between -1 and 1. */
    static float noise(float t, int salt) {
        int i = (int) Math.floor(t);
        float k = t - i;
        k = k * k * (3 - 2 * k);
        return hash(i, salt) * (1 - k) + hash(i + 1, salt) * k;
    }

    /** 1 while the lids are shut for a blink, about every so many seconds, now and then twice. */
    float blink(float every) {
        float t = seconds / every;
        int i = (int) Math.floor(t);
        float at = (t - i) * every - 0.4f - (hash(i, 50) + 1) * 0.3f * every;
        return at > 0 && at < 0.13f || hash(i, 51) > 0.4f && at > 0.34f && at < 0.46f ? 1 : 0;
    }

    void calmTail() {
        sweeping = lying = curling = limp = 0;
        Arrays.fill(toes, 0);
    }

    /** How far a foot in the air streams out behind its leg, sole up, instead of hanging as if it stood there; what it is to be, and is. */
    private final float[] trailGoal = new float[4], trail = new float[4];

    void trail(int i, float k) {
        trailGoal[i] = k;
    }

    /** Takes foot i off the ground's hands to a place in the body's frame. */
    void free(int i, float x, float y, float z, float rate, float curl) {
        freed[i] = true;
        freeGoal[i * 3] = x;
        freeGoal[i * 3 + 1] = y;
        freeGoal[i * 3 + 2] = z;
        freeRate[i] = rate;
        freeCurl[i] = curl;
        trailGoal[i] = 0;
    }

    /** Sends the head so that what it looks at comes to a place in its own frame: this far along the snout and this far under it. */
    void reach(float k, float along, float under) {
        if (!gazing) {
            DragonActs.place(this, k, 0, 4.2f, 9.6f);
            DragonActs.aim(this, k, 0, -0.35f, 0);
            return;
        }
        float bz = NECK_ROOT + 0.8f + val[HZ], dx = gx, dy = gy - 4.4f, dz = gz - bz, flat = Math.max(0.5f, (float) Math.sqrt(dx * dx + dz * dz));
        // straight at what is far; at what is close the head comes from higher up, so the neck keeps room to stretch, but never stabs straight down
        float dip = Math.min((float) Math.atan2(-dy, flat), 0.8f), yaw = (float) Math.atan2(dx, dz), px = 0, py = 0, pz = 0;
        while (true) {
            float sin = (float) Math.sin(dip), cos = (float) Math.cos(dip), level = cos * along - sin * under;
            px = gx - (float) Math.sin(yaw) * level;
            pz = gz - (float) Math.cos(yaw) * level;
            py = gy + sin * along + cos * under;
            if (dip >= 0.8f || px * px + (py - 4.4f) * (py - 4.4f) + (pz - bz) * (pz - bz) > 4.3f * 4.3f) break;
            dip = Math.min(dip + 0.12f, 0.8f);
        }
        float rx = px, ry = py - 4.4f, rz = pz - bz, r = (float) Math.sqrt(rx * rx + ry * ry + rz * rz), most = Math.min(1, (REACH - 0.15f) / Math.max(r, 0.1f));
        DragonActs.place(this, k, rx * most, 4.4f + ry * most, bz + rz * most);
        DragonActs.aim(this, k, yaw, Math.clamp(-dip, -1.35f, 0.8f), 0);
    }

    private void thud(float x, float y, float z, float power) {
        if (thudCount < thuds.length) thuds[thudCount++] = new Thud(ox + x, oy + y, oz + z, power);
    }

    private float top(float x, float z, float from) {
        float t = ground.top(ox + x, oz + z, oy + from);
        return t < -5000 ? -10000 : (float) (t - oy);
    }

    /** Axes from yaw (toward the left), pitch (up) and roll (the left side up), into o. */
    private static void axes(float[] o, float yaw, float pitch, float roll) {
        float sy = (float) Math.sin(yaw), cy = (float) Math.cos(yaw), sp = (float) Math.sin(pitch), cp = (float) Math.cos(pitch), sr = (float) Math.sin(roll), cr = (float) Math.cos(roll);
        float zx = sy * cp, zy = sp, zz = cy * cp, xx = cy, xz = -sy;
        // y = z cross x
        float yx = zy * xz, yy = zz * xx - zx * xz, yz = -zy * xx;
        o[0] = xx * cr + yx * sr;
        o[1] = yy * sr;
        o[2] = xz * cr + yz * sr;
        o[3] = yx * cr - xx * sr;
        o[4] = yy * cr;
        o[5] = yz * cr - xz * sr;
        o[6] = zx;
        o[7] = zy;
        o[8] = zz;
    }

    private static Vector3f at(float[] f, float x, float y, float z, Vector3f out) {
        return out.set(f[0] * x + f[3] * y + f[6] * z + f[9], f[1] * x + f[4] * y + f[7] * z + f[10], f[2] * x + f[5] * y + f[8] * z + f[11]);
    }

    private static Vector3f along(float[] f, float x, float y, float z, Vector3f out) {
        return out.set(f[0] * x + f[3] * y + f[6] * z, f[1] * x + f[4] * y + f[7] * z, f[2] * x + f[5] * y + f[8] * z);
    }

    // ------------------------------------------------------------------------------------------------ time

    /** Goes on to this moment, in ticks. Asked twice for one moment (a shadow pass) it stands still. */
    public void update(double ticks, double x, double y, double z, float yawDegrees, boolean onGround, Act act, float actTicks, boolean left, Mood mood, Vec3 gaze, Ground ground) {
        this.ground = ground;
        float yaw = -yawDegrees * (float) (Math.PI / 180);
        double passed = ticks - last;
        if (passed == 0) return;
        double far = Double.isNaN(last) ? 1e9 : Math.abs(x - ox - px) + Math.abs(y - oy - py) + Math.abs(z - oz - pz);
        boolean fresh = Double.isNaN(last) || passed < -1 || passed > 60 || far > 16;
        last = ticks;
        gone = Double.isNaN(passed) ? 0 : (float) Math.clamp(passed, 0, 20) / 20;
        this.act = act;
        this.left = left;
        this.mood = mood;
        seconds = (float) (ticks % 24000) / 20;
        if (fresh) {
            begin(x, y, z, yaw, onGround, actTicks, gaze);
            return;
        }
        if (passed < 0) return;
        if (Math.abs(x - ox) + Math.abs(z - oz) + Math.abs(y - oy) > 256) shift(x, y, z);
        float dt = (float) Math.min(passed, 10) / 20;
        int n = Math.max(1, (int) Math.ceil(dt * 100 - 0.05f));
        float x0 = px, y0 = py, z0 = pz, h0 = heading, x1 = (float) (x - ox), y1 = (float) (y - oy), z1 = (float) (z - oz);
        float yawNow = h0 + wrap(yaw - h0);
        for (int i = 1; i <= n; i++) {
            float k = i / (float) n;
            actTime = Math.max(0, actTicks - (1 - k) * dt * 20);
            step(dt / n, x0 + (x1 - x0) * k, y0 + (y1 - y0) * k, z0 + (z1 - z0) * k, yawNow, onGround, gaze);
        }
        pose();
    }

    private static float wrap(float a) {
        a %= (float) (Math.PI * 2);
        return a > Math.PI ? a - (float) (Math.PI * 2) : a < -Math.PI ? a + (float) (Math.PI * 2) : a;
    }

    /** First seen, or come from far away: it stands as if it had been here all along. */
    private void begin(double x, double y, double z, float yaw, boolean onGround, float actTicks, Vec3 gaze) {
        ox = Math.floor(x);
        oy = Math.floor(y);
        oz = Math.floor(z);
        px = (float) (x - ox);
        py = (float) (y - oy);
        pz = (float) (z - oz);
        heading = yaw;
        headingVel = vx = vz = vy = turning = 0;
        backGround = foreGround = py;
        actTime = actTicks;
        airborne = onGround ? 0 : 1;
        Arrays.fill(vel, 0);
        Arrays.fill(wingVel, 0);
        Arrays.fill(shoved, 0);
        Arrays.fill(bent, 0);
        Arrays.fill(crowded, 0);
        asideX = asideZ = askew = 0;
        shove = cramped = sag = 0;
        look(gaze);
        DragonActs.goals(this);
        System.arraycopy(goal, 0, val, 0, CHANNELS);
        for (int i = 0; i < 4; i++) {
            home(i, 0, a);
            footX[i] = a.x;
            footZ[i] = a.z;
            float t = top(a.x, a.z, py + DragonBody.STEP);
            footY[i] = t < py - 4 ? py : t;
            footYaw[i] = heading;
            stepping[i] = wasFree[i] = false;
        }
        torso();
        for (int i = 0; i <= TAILS; i++) {
            at(hips, 0, 0.1f, -1.3f - i * TAIL_L * 0.8f, a);
            tail[i * 3] = a.x;
            tail[i * 3 + 1] = Math.max(py + 0.3f, a.y - i * 0.45f);
            tail[i * 3 + 2] = a.z;
        }
        for (int w = 0; w < 2; w++) for (int i = 0; i < WING_BONES; i++) wingGoal(w, i, wing, (w * WING_BONES + i) * 3);
        // it stands by its goals already: a second is enough for what hangs on it to come to rest
        lain = lying;
        settling = true;
        tail(0.04f);
        settling = false;
        for (int i = 0; i < 24; i++) step(0.04f, px, py, pz, yaw, onGround, gaze);
        thudCount = washes = 0;
        pose();
    }

    private void shift(double x, double y, double z) {
        double nx = Math.floor(x), ny = Math.floor(y), nz = Math.floor(z);
        float dx = (float) (ox - nx), dy = (float) (oy - ny), dz = (float) (oz - nz);
        px += dx;
        py += dy;
        pz += dz;
        backGround += dy;
        chestWas += dy;
        foreGround += dy;
        for (float[] v : new float[][]{footX, fromX, toX}) for (int i = 0; i < 4; i++) v[i] += dx;
        for (float[] v : new float[][]{footY, fromY, toY}) for (int i = 0; i < 4; i++) v[i] += dy;
        for (float[] v : new float[][]{footZ, fromZ, toZ}) for (int i = 0; i < 4; i++) v[i] += dz;
        for (int i = 0; i < tail.length; i += 3) {
            tail[i] += dx;
            tail[i + 1] += dy;
            tail[i + 2] += dz;
        }
        ox = nx;
        oy = ny;
        oz = nz;
    }

    private float base() {
        return (backGround + foreGround) / 2;
    }

    private float bodyYaw() {
        return heading + val[BYAW] + askew;
    }

    /** What it looks at, as its own body sees it. */
    private void look(Vec3 gaze) {
        gazing = gaze != null;
        aimX = 0;
        if (!gazing) return;
        float yaw = bodyYaw(), s = (float) Math.sin(yaw), co = (float) Math.cos(yaw);
        float x = (float) (gaze.x - ox) - px, z = (float) (gaze.z - oz) - pz;
        gx = x * co - z * s;
        gz = x * s + z * co;
        gy = (float) (gaze.y - oy) - base();
        // from about where the head hangs, so the angle does not chase the head's own way there
        float hz = gz - NECK_ROOT - 1.5f, r = (float) Math.sqrt(gx * gx + hz * hz);
        float yawTo = (float) Math.atan2(gx, hz);
        // what is behind its back it cannot see without turning; it does not flip over from one side to the other
        gazeYaw = Math.clamp(yawTo, -1.75f, 1.75f);
        if (Math.abs(yawTo) > 2.4f && val[HYAW] * yawTo < 0) gazeYaw = -gazeYaw;
        gazePitch = Math.clamp((float) Math.atan2(gy - (val[NY] + 0.2f), Math.max(1.5f, r)), -1.1f, 0.7f);
        aimX = Math.clamp((float) Math.sin(gazeYaw), -1, 1);
    }

    private void step(float dt, float x, float y, float z, float yaw, boolean onGround, Vec3 gaze) {
        float ix = (x - px) / dt, iy = (y - py) / dt, iz = (z - pz) / dt, soft = 1 - (float) Math.exp(-9 * dt);
        vx += (ix - vx) * soft;
        vz += (iz - vz) * soft;
        vy += (iy - vy) * soft;
        px = x;
        py = y;
        pz = z;
        // the heading keeps to the entity's with a little weight
        float acc = 11 * 11 * (yaw - heading) - 2 * 11 * headingVel;
        headingVel += acc * dt;
        heading += headingVel * dt;
        turning += (headingVel - turning) * (1 - (float) Math.exp(-6 * dt));
        boolean aloft = act == Act.LEAP || act == Act.GLIDE || act == Act.SNATCH || act == Act.FLY || act == Act.DIVE;
        grounded = !aloft && (onGround || act == Act.LAND || airborne < 0.5f && py - Math.max(backGround, foreGround) < 0.6f);
        airborne += ((grounded ? 0 : 1) - airborne) * (1 - (float) Math.exp(-14 * dt));
        float sx = (float) Math.sin(heading), cz = (float) Math.cos(heading), speed = (float) Math.sqrt(vx * vx + vz * vz), ahead = vx * sx + vz * cz;
        float ease = 1 - (float) Math.exp(-4 * dt);
        run += (DragonActs.up(speed, 4.6f, 7.2f) * (1 - airborne) - run) * ease;
        going += (DragonActs.up(speed, 0.15f, 1.2f) * (1 - airborne) - going) * ease;
        landing = 0;
        if (aloft) {
            float below = top(px, pz, py + 0.5f);
            if (below > -5000 && vy < -0.5f) landing = 1 - Math.clamp((py - below - 0.5f) / 4.5f, 0, 1);
            // it beats its wings to rise, and twice every so often to stay up
            boolean fly = act == Act.FLY;
            boolean must = fly ? vy > 0.8f || speed < 6 || landing > 0.2f || vy > -3.5f && (seconds % 7) < 4.4f : act == Act.LEAP && actTime > 3 || vy > 1.2f || (seconds % 5.5f) < 1.7f || landing > 0.3f;
            beating += ((must ? 1 : 0) - beating) * (1 - (float) Math.exp(-5 * dt));
            float was = beat;
            // so broad a wing goes slowly; it hurries a little only where it must lift the whole of its weight
            beat += dt * (act == Act.LEAP ? 7.2f : fly && (vy > 3 || speed < 6) ? 7.0f : fly ? 5.4f : 6.0f) * (0.15f + 0.85f * beating);
            if (beating > 0.4f && Math.floor((was - 2.8f) / (Math.PI * 2)) != Math.floor((beat - 2.8f) / (Math.PI * 2))) washes++;
        } else {
            // the second beat of its rising has its wings down: the next stroke goes up from there
            beat = act == Act.RISE ? 4.4f : 1.2f;
            beating = 1;
            if (act == Act.RISE && (actTime - dt * 20 < 14 && actTime >= 14 || actTime - dt * 20 < 28 && actTime >= 28)) washes++;
        }
        boolean asleep = act == Act.SLEEP || act == Act.SETTLE;
        float pace = act == Act.DIE ? Math.max(0, 1 - actTime / 90) * 2 : asleep ? 1.15f : (mood == Mood.CALM ? 1.6f : mood == Mood.WARY ? 1.9f : 2.7f) * (1 + run);
        breathPhase += dt * pace;
        breath = (float) Math.sin(breathPhase);
        if (act == Act.DIE) breath *= Math.max(0, 1 - actTime / 90);

        look(gaze);
        DragonActs.goals(this);
        // its gait plays through the whole body
        if (going > 0.01f || anyStep()) sway(speed, ahead);
        // folded wings are carried, not nailed on: they give as the body rises and falls
        for (int i = 0; i < 2; i++) goal[FLAP + i] -= Math.clamp(vel[HY] * 0.16f + backVel * 0.05f, -0.25f, 0.25f) * (1 - airborne);
        goal[HY] += 0.05f * breath;
        goal[NY] += 0.07f * (float) Math.sin(breathPhase - 0.7f);
        // where there is no room for them it folds its wings
        for (int w = 0; w < 2; w++) {
            float in = Math.min(1, crowded[w]);
            goal[SPREAD + w] *= 1 - 0.75f * in;
            goal[FLARE + w] *= 1 - 0.75f * in;
            goal[TIGHT + w] = Math.max(goal[TIGHT + w], in);
        }
        // pressed back by a wall it gives ground, so the neck keeps its curve
        goal[HZ] -= Math.min(1.4f, 1.5f * cramped);
        for (int i = 0; i < CHANNELS; i++) {
            // a spring too stiff for the step would ring
            float w = Math.min(rate[i], 1.1f / dt);
            vel[i] += (w * w * (goal[i] - val[i]) - 2 * DAMP[i] * w * vel[i]) * dt;
            val[i] += vel[i] * dt;
        }
        if (val[JAW] < 0) { val[JAW] = 0; vel[JAW] = 0; }
        for (int i = LID; i < LID + 2; i++) val[i] = Math.clamp(val[i], 0, 1);

        lain += (lying - lain) * (1 - (float) Math.exp(-5 * dt));
        feet(dt, speed);
        stand(dt);
        torso();
        flanks(dt);
        fend(dt);
        for (int i = 0; i < 3; i++) neckLag[i] += (vel[NX + i] - neckLag[i]) * (1 - (float) Math.exp(-9 * dt));
        tail(dt);
        wings(dt);
    }

    private boolean anyStep() {
        return stepping[0] || stepping[1] || stepping[2] || stepping[3];
    }

    /** Bob, roll and pitch that follow the feet: the side whose foot is off the ground sinks a little, a run throws the body. */
    private void sway(float speed, float ahead) {
        float side = 0, foreOff = 0, hindOff = 0;
        for (int i = 0; i < 4; i++) {
            if (!stepping[i]) continue;
            float k = (float) Math.sin(Math.PI * footSwing[i]);
            side += (i % 2 == 0 ? -1 : 1) * k;
            if (i < 2) foreOff += k;
            else hindOff += k;
        }
        float walk = 1 - run;
        goal[ROLL] += side * 0.040f * walk + side * 0.018f * run;
        goal[HX] -= side * 0.13f * walk;
        goal[HY] -= 0.13f * walk * hindOff + 0.10f * run * (float) Math.sin(phase * Math.PI * 2 + 1.2f) * 2.4f;
        goal[PITCH] += walk * (0.022f * hindOff - 0.030f * foreOff) + run * 0.085f * (float) Math.sin(phase * Math.PI * 2 + 0.2f);
        goal[ARCH] += run * 0.16f * (float) Math.sin(phase * Math.PI * 2 - 0.9f);
        goal[TWIST] += Math.clamp(turning * 0.22f, -0.45f, 0.45f) + walk * going * 0.045f * (float) Math.sin(phase * Math.PI * 2);
        goal[NX] += 0.16f * side * walk + Math.clamp(turning, -1.2f, 1.2f) * 0.9f * going;
        goal[NZ] += going * 0.14f * (float) Math.sin(phase * Math.PI * 4 + 0.6f);
        goal[NY] += going * 0.12f * (float) Math.sin(phase * Math.PI * 4) - run * 0.25f * (float) Math.sin(phase * Math.PI * 2 + 0.6f);
        if (mood == Mood.HURT && going > 0.01f) {
            // it spares the left forefoot: the body drops over it as it bears weight, and the head is thrown up
            float bears = stepping[0] ? 0 : Math.max(0, (float) Math.sin((phase - WALK[0] - 0.3f) * Math.PI * 2)) * going;
            goal[PITCH] -= 0.075f * bears;
            goal[ROLL] -= 0.05f * bears;
            goal[NY] += 0.55f * bears;
        }
    }

    // ------------------------------------------------------------------------------------------------ feet

    /** Where foot i belongs under the body when it will have gone on for t seconds. */
    private void home(int i, float t, Vector3f out) {
        float yaw = bodyYaw() + headingVel * t, s = (float) Math.sin(yaw), co = (float) Math.cos(yaw);
        float x = HOME_X[i] * (1 - 0.25f * run) + stance[i * 2], z = HOME_Z[i] + stance[i * 2 + 1] + val[HZ] * 0.25f;
        out.set(px + asideX + vx * t + x * co + z * s, 0, pz + asideZ + vz * t + z * co - x * s);
    }

    private void feet(float dt, float speed) {
        float drive = speed + Math.abs(headingVel) * 2.6f;
        boolean moving = drive > 0.3f && grounded;
        float swing = 0.30f + 0.24f * run, stride = Math.clamp(2.0f + speed * 0.62f, 2.2f, 7.4f);
        float pace = moving ? Math.max(drive / stride, 0.55f) : 0;
        boolean want = false;
        for (int i = 0; i < 4; i++) {
            if (freed[i]) continue;
            home(i, 0, a);
            float off = (float) Math.hypot(a.x - footX[i], a.z - footZ[i]);
            if (off > 0.55f || Math.abs(wrap(bodyYaw() - footYaw[i])) > 0.5f) want = true;
        }
        if (want || anyStep()) pace = Math.max(pace, act.ticks > 0 ? 1.25f : 0.85f);
        phase += pace * dt;
        phase -= (float) Math.floor(phase);
        float sin = (float) Math.sin(bodyYaw()), cos = (float) Math.cos(bodyYaw());
        for (int i = 0; i < 4; i++) {
            if (freed[i]) {
                if (!wasFree[i]) {
                    float x = footX[i] - px, z = footZ[i] - pz;
                    freeAt[i * 3] = x * cos - z * sin;
                    freeAt[i * 3 + 1] = footY[i] + lift[i] - base();
                    freeAt[i * 3 + 2] = x * sin + z * cos;
                    freeVel[i * 3] = freeVel[i * 3 + 1] = freeVel[i * 3 + 2] = 0;
                    wasFree[i] = true;
                    stepping[i] = false;
                }
                float w = Math.min(freeRate[i], 1.1f / dt);
                for (int k = i * 3; k < i * 3 + 3; k++) {
                    freeVel[k] += (w * w * (freeGoal[k] - freeAt[k]) - 1.7f * w * freeVel[k]) * dt;
                    freeAt[k] += freeVel[k] * dt;
                }
                float x = freeAt[i * 3], z = freeAt[i * 3 + 2];
                footX[i] = px + x * cos + z * sin;
                footZ[i] = pz + z * cos - x * sin;
                footY[i] = base() + freeAt[i * 3 + 1];
                float g = top(footX[i], footZ[i], footY[i] + 1.2f);
                if (footY[i] < g) {
                    if (freeVel[i * 3 + 1] < -5) thud(footX[i], g, footZ[i], act == Act.SMASH ? 4 : 2);
                    footY[i] = g;
                    freeAt[i * 3 + 1] = g - base();
                    freeVel[i * 3 + 1] = 0;
                }
                lift[i] = 0;
                footYaw[i] += wrap(bodyYaw() - footYaw[i]) * (1 - (float) Math.exp(-10 * dt));
                footCurl[i] += (freeCurl[i] - footCurl[i]) * (1 - (float) Math.exp(-14 * dt));
                trail[i] += (trailGoal[i] - trail[i]) * (1 - (float) Math.exp(-7 * dt));
                continue;
            }
            trail[i] *= (float) Math.exp(-12 * dt);
            home(i, 0, a);
            float off = (float) Math.hypot(a.x - footX[i], a.z - footZ[i]), turned = Math.abs(wrap(bodyYaw() - footYaw[i]));
            if (wasFree[i]) {
                wasFree[i] = false;
                begin(i, act == Act.LAND || airborne > 0.3f ? 0.16f : act == Act.SMASH ? 0.1f : 0.34f);
            }
            float mark = phase - (WALK[i] * (1 - run) + RUN[i] * run);
            mark -= (float) Math.floor(mark);
            if (!stepping[i] && grounded) {
                boolean turn = mark < swing * 0.35f && (moving && (off > 0.12f || turned > 0.1f) || off > 0.22f || turned > 0.2f);
                // left behind too far to wait for its turn
                if (turn || off > 2.35f) begin(i, Math.clamp(swing / Math.max(pace, 0.4f), 0.2f, 0.62f));
            }
            if (stepping[i]) {
                footSwing[i] += dt / stepTime[i];
                float s = footSwing[i];
                if (s < 0.75f) aim(i, (1 - s) * stepTime[i], moving ? (1 - swing) / Math.max(pace, 0.1f) : 0);
                if (s >= 1) {
                    stepping[i] = false;
                    footX[i] = toX[i];
                    footY[i] = toY[i];
                    footZ[i] = toZ[i];
                    lift[i] = 0;
                    // a foot only set to rights is hardly heard, and the hind feet come down softer than the fore
                    thud(toX[i], toY[i], toZ[i], (1 + run) * Math.clamp((float) Math.hypot(toX[i] - fromX[i], toZ[i] - fromZ[i]) / 1.5f, 0.2f, 1) * (i < 2 ? 1 : 0.65f) + (act == Act.LAND ? 1.5f : 0));
                } else {
                    float k = s * s * (3 - 2 * s), rise = toY[i] - fromY[i];
                    // up a step the foot goes up first, off one it comes down last
                    float ky = rise > 0 ? DragonActs.up(s, 0, 0.6f) : DragonActs.up(s, 0.4f, 1);
                    footX[i] = fromX[i] + (toX[i] - fromX[i]) * k;
                    footZ[i] = fromZ[i] + (toZ[i] - fromZ[i]) * k;
                    footY[i] = fromY[i] + rise * ky;
                    float far = (float) Math.hypot(toX[i] - fromX[i], toZ[i] - fromZ[i]);
                    lift[i] = (float) Math.sin(Math.PI * Math.pow(s, 0.85)) * (0.24f + 0.11f * Math.min(far, 4) + 0.15f * Math.min(1.5f, Math.abs(rise)) + (mood == Mood.HURT && i == 0 ? -0.12f : 0));
                    footYaw[i] = fromYaw[i] + wrap(bodyYaw() - fromYaw[i]) * k;
                }
                footCurl[i] += ((s < 0.7f ? 0.75f : 0) - footCurl[i]) * (1 - (float) Math.exp(-16 * dt));
            } else footCurl[i] += (0 - footCurl[i]) * (1 - (float) Math.exp(-16 * dt));
        }
    }

    private void begin(int i, float time) {
        stepping[i] = true;
        footSwing[i] = 0;
        stepTime[i] = time;
        footY[i] += lift[i];
        lift[i] = 0;
        fromX[i] = footX[i];
        fromY[i] = footY[i];
        fromZ[i] = footZ[i];
        fromYaw[i] = footYaw[i];
        aim(i, time, 0);
    }

    /** Picks where a foot in the air will come down: ahead of its place by half of what the body goes while it stands, on even ground. */
    private void aim(int i, float remaining, float stands) {
        home(i, remaining, a);
        float lead = Math.min(stands / 2, 0.45f), lx = vx * lead, lz = vz * lead, l = (float) Math.hypot(lx, lz);
        if (l > 1.75f) {
            lx *= 1.75f / l;
            lz *= 1.75f / l;
        }
        float x = a.x + lx, z = a.z + lz, s = (float) Math.sin(heading), co = (float) Math.cos(heading), best = 1e9f, from = py + DragonBody.STEP + 0.05f;
        toY[i] = Float.NaN;
        for (int k = 0; k < 5; k++) {
            float o = k == 0 ? 0 : k == 1 ? -0.55f : k == 2 ? 0.5f : k == 3 ? -1.1f : 0, in = k == 4 ? -Math.signum(HOME_X[i]) * 0.55f : 0;
            float cx = x + s * o + co * in, cz = z + co * o - s * in, h = top(cx, cz, from), toe = top(cx + s * 0.75f, cz + co * 0.75f, from + 1);
            if (h < py - 5) continue;
            float cost = Math.abs(o) + Math.abs(in) + Math.min(2, Math.abs(toe - h)) * 1.5f + 0.35f * Math.abs(h - py) + (walled(cx, h, cz) ? 4 : 0);
            if (cost < best - 0.01f) {
                best = cost;
                toX[i] = cx;
                toY[i] = h;
                toZ[i] = cz;
            }
        }
        if (Float.isNaN(toY[i])) {
            toX[i] = x;
            toZ[i] = z;
            toY[i] = py;
        } else {
            // beside a wall, not in it
            away[0] = toX[i];
            away[1] = toY[i] + 0.62f;
            away[2] = toZ[i];
            press(away, 0.55f);
            float moved = top(away[0], away[2], from);
            if (Math.abs(moved - toY[i]) < 0.6f) {
                toX[i] = away[0];
                toY[i] = moved;
                toZ[i] = away[2];
            }
        }
    }

    /** Whether a wall stands on that ground. */
    private boolean walled(float x, float y, float z) {
        return ground.block((int) (ox + Math.floor(x)), (int) (oy + Math.floor(y + 0.6f)), (int) (oz + Math.floor(z)), other);
    }

    /** The ground under the forefeet and under the hind feet carries the body; in the air it hangs from its own place. */
    private void stand(float dt) {
        float back = 0, fore = 0;
        for (int i = 0; i < 4; i++) {
            float h = freed[i] ? py : stepping[i] ? toY[i] : footY[i];
            if (i < 2) fore += h / 2;
            else back += h / 2;
        }
        back = Math.max(back, py - 2.2f) * (1 - airborne) + py * airborne;
        fore = Math.max(fore, py - 2.2f) * (1 - airborne) + py * airborne;
        // first seen it goes on in long steps, and in those so stiff a spring would run away
        float w = Math.min(6.5f + 40 * airborne, 0.9f / dt);
        backVel += (w * w * (back - backGround) - 1.8f * w * backVel) * dt;
        backGround += backVel * dt;
        foreVel += (w * w * (fore - foreGround) - 1.8f * w * foreVel) * dt;
        foreGround += foreVel * dt;
        // no leg is asked for more than its length: the body gives way
        torso();
        float over = 0;
        for (int i = 0; i < 4; i++) {
            if (freed[i] && act != Act.SMASH) continue;
            joint(i, a);
            ankle(i, a, b);
            float reach = (i < 2 ? ARM + FOREARM : THIGH + SHANK) - 0.10f, l = a.distance(b);
            if (l > reach) over = Math.max(over, Math.min(1.6f, (l - reach) * 1.25f));
        }
        if (act == Act.SMASH && freed[0]) over = 0;
        sag += (over - sag) * (1 - (float) Math.exp((over > sag ? -14 : -4) * dt));
    }

    private void joint(int i, Vector3f out) {
        float s = i % 2 == 0 ? 1 : -1;
        if (i < 2) at(chest, s * 1.12f, -0.34f, 0.1f, out);
        else at(hips, s * 0.92f, -0.05f, 0.05f, out);
    }

    /** The joint over the ball of the foot, leaning toward the hip as the leg is stretched. */
    private void ankle(int i, Vector3f hip, Vector3f out) {
        float s = (float) Math.sin(footYaw[i]), co = (float) Math.cos(footYaw[i]), y = footY[i] + lift[i] + BALL;
        float hx = hip.x - footX[i], hy = hip.y - y, hz = hip.z - footZ[i], hl = Math.max(0.01f, (float) Math.sqrt(hx * hx + hy * hy + hz * hz));
        float back = i < 2 ? -0.16f : -0.46f, own = (i < 2 ? 0.55f : 0.62f) * (1 - 0.85f * limp), lean = 1 - own + 0.1f * footCurl[i];
        out.set(s * back * own + hx / hl * lean, 0.89f * own + hy / hl * lean, co * back * own + hz / hl * lean);
        if (trail[i] > 0.001f) {
            float[] body = i < 2 ? chest : hips;
            out.normalize().lerp(d.set(body[6] + 0.3f * body[3], body[7] + 0.3f * body[4], body[8] + 0.3f * body[5]), trail[i]);
        }
        out.normalize(i < 2 ? PALM : META);
        out.add(footX[i], y, footZ[i]);
    }

    // ------------------------------------------------------------------------------------------------ body

    private void torso() {
        float yaw = bodyYaw(), s = (float) Math.sin(yaw), co = (float) Math.cos(yaw), slope = (float) Math.atan((foreGround - backGround) / SPINE_LEN) * 0.85f;
        float pitch = val[PITCH] + slope, z = DragonBody.HIP_Z + val[HZ], x = val[HX];
        axes(hips, yaw - val[TWIST] / 2, pitch - val[ARCH] / 2, val[ROLL]);
        axes(chest, yaw + val[TWIST] / 2, pitch + val[ARCH] / 2, val[ROLL] * 0.85f);
        hips[9] = px + asideX + x * co + z * s;
        hips[10] = backGround + HIP_REST + val[HY] - sag;
        hips[11] = pz + asideZ + z * co - x * s;
        float cp = (float) Math.cos(pitch);
        chest[9] = hips[9] + SPINE_LEN * cp * s;
        chest[10] = hips[10] + SPINE_LEN * (float) Math.sin(pitch) + 0.08f;
        chest[11] = hips[11] + SPINE_LEN * cp * co;
    }

    /** Round the body, chest first: how far ahead of its own bone, and how thick. The box it walks with is shorter than it is. */
    private static final float[][] GIRTH = {{0.9f, 1.45f}, {-0.2f, 1.5f}}, RUMP = {{-0.7f, 1.35f}, {0.4f, 1.4f}};

    /** Turns and shoves the body off the walls its ends would stand in. */
    private void flanks(float dt) {
        float back = (float) Math.exp(-4 * dt);
        asideX *= back;
        asideZ *= back;
        askew *= back;
        for (int pass = 0; pass < 2; pass++) {
            torso();
            float fx = 0, fz = 0, rx = 0, rz = 0;
            for (float[] g : GIRTH) {
                at(chest, 0, 0.1f, g[0], c);
                pushed(c, g[1]);
                fx += pushX / 2;
                fz += pushZ / 2;
            }
            for (float[] g : RUMP) {
                at(hips, 0, 0.1f, g[0], c);
                pushed(c, g[1]);
                rx += pushX / 2;
                rz += pushZ / 2;
            }
            if (fx == 0 && fz == 0 && rx == 0 && rz == 0) break;
            float yaw = bodyYaw(), left = (fx - rx) * (float) Math.cos(yaw) - (fz - rz) * (float) Math.sin(yaw);
            asideX = Math.clamp(asideX + (fx + rx) / 2, -2.2f, 2.2f);
            asideZ = Math.clamp(asideZ + (fz + rz) / 2, -2.2f, 2.2f);
            askew = Math.clamp(askew + (float) Math.atan(left / (SPINE_LEN + 1.6f)), -0.7f, 0.7f);
        }
        torso();
    }

    private float pushX, pushZ;

    /** How far along the ground a ball must go to be out of the walls. What it could step over does not count. */
    private void pushed(Vector3f p, float r) {
        away[0] = p.x;
        away[1] = p.y;
        away[2] = p.z;
        press(away, r);
        pushX = Math.clamp(away[0] - p.x, -r, r);
        pushZ = Math.clamp(away[2] - p.z, -r, r);
    }

    // ------------------------------------------------------------------------------------------------ tail

    /** How steeply each piece of the tail hangs when it stands: from the hips in an arc down to the ground, then along it. */
    private static final float[] DRAPE = {-0.22f, -0.42f, -0.66f, -0.84f, -0.86f, -0.66f, -0.36f, -0.12f, 0, 0, 0, 0};
    private static final float[] TAIL_R = {0.7f, 0.65f, 0.6f, 0.55f, 0.5f, 0.45f, 0.4f, 0.35f, 0.31f, 0.25f, 0.2f, 0.16f, 0.12f};

    /**
     * Drawn after the hips like a heavy rope: each piece keeps where it was, is pulled along by the one before, and gives way
     * toward the shape it would rest in, quickly by the hips and slowly at its tip. It has no speed of its own, so it never whips
     * about; what swings it is the body and {@link #SWEEP}.
     */
    private void tail(float dt) {
        at(hips, 0, 0.12f, -1.25f, a);
        tail[0] = a.x;
        tail[1] = a.y;
        tail[2] = a.z;
        along(hips, 0, 0, -1, b);
        float yaw = (float) Math.atan2(b.x, b.z), slope = (float) Math.asin(Math.clamp(b.y, -1, 1)), free = Math.clamp(val[TLIFT], 0, 1), swept = Math.clamp(sweeping, 0, 1);
        float stiff = Math.max(0.1f, val[TSTIFF]), low = Math.clamp((a.y - base()) / HIP_REST, 0.1f, 1);
        float dirX = b.x, dirY = b.y, dirZ = b.z, before = yaw;
        for (int i = 1; i <= TAILS; i++) {
            int k = i * 3;
            float u = (i - 1) / (TAILS - 1f);
            // the shape it would lie in, piece after piece from its root
            float bend = val[TWAG] * (1 + 0.6f * u) + 0.055f * (float) Math.sin(i * 0.75f + 0.8f) * (1 - free) + (i > 8 ? val[TIP] * 0.35f : 0);
            float want = before + (bend - curling * curl * 0.27f * (0.6f + 0.6f * u)) * (1 - swept);
            want += wrap(yaw + val[SWEEP] * (0.3f + 0.7f * Math.min(1, u * 2.2f)) - want) * swept;
            float down = DRAPE[i - 1] * low * (1 - free) + slope * 0.6f * (1 - u) - 0.09f * free * (float) Math.sin(u * 3);
            down += ((i < 5 ? -0.50f * low : i < 7 ? -0.12f : 0.02f) - down) * swept;
            float cd = (float) Math.cos(down), wx = (float) Math.sin(want) * cd, wy = (float) Math.sin(down), wz = (float) Math.cos(want) * cd;
            float hold = stiff * (12 * (1 - u) * (1 - u) + 1.5f + 6 * free + 5 * swept);
            float sink = 1 - (float) Math.exp(-dt * Math.max(hold, 5));
            hold = 1 - (float) Math.exp(-dt * hold);
            if (settling) hold = sink = 1;
            float x = tail[k], y = tail[k + 1], z = tail[k + 2];
            float rx = x + (tail[k - 3] + wx * TAIL_L - x) * hold - tail[k - 3], ry = y + (tail[k - 2] + wy * TAIL_L - y) * sink - tail[k - 2], rz = z + (tail[k - 1] + wz * TAIL_L - z) * hold - tail[k - 1];
            float l = Math.max(1e-4f, (float) Math.sqrt(rx * rx + ry * ry + rz * rz));
            rx /= l;
            ry /= l;
            rz /= l;
            // no joint is bent further than its boxes hide
            float dot = rx * dirX + ry * dirY + rz * dirZ, least = 0.80f;
            if (dot < least) {
                float qx = rx - dirX * dot, qy = ry - dirY * dot, qz = rz - dirZ * dot, ql = Math.max(1e-4f, (float) Math.sqrt(qx * qx + qy * qy + qz * qz)), side = 0.6f / ql;
                rx = dirX * least + qx * side;
                ry = dirY * least + qy * side;
                rz = dirZ * least + qz * side;
            }
            y = tail[k - 2] + ry * TAIL_L;
            float floor = airborne > 0.5f ? -9999 : top(tail[k - 3] + rx * TAIL_L, tail[k - 1] + rz * TAIL_L, Math.max(y, tail[k - 2] - 0.3f) + 1.1f) + TAIL_R[i];
            if (y < floor) {
                // laid on the ground, keeping its length
                ry = Math.min((floor - tail[k - 2]) / TAIL_L, 0.85f);
                float h = Math.max(1e-4f, (float) Math.hypot(rx, rz)), flat = (float) Math.sqrt(1 - ry * ry);
                rx *= flat / h;
                rz *= flat / h;
            }
            // round the corners of houses, not through them
            for (int pass = 0; pass < 2; pass++) {
                away[0] = tail[k - 3] + rx * TAIL_L;
                away[1] = tail[k - 2] + ry * TAIL_L;
                away[2] = tail[k - 1] + rz * TAIL_L;
                float x0 = away[0], y0 = away[1], z0 = away[2];
                press(away, TAIL_R[i] * 0.9f);
                if (away[0] == x0 && away[1] == y0 && away[2] == z0) break;
                float ax = away[0] - tail[k - 3], ay = away[1] - tail[k - 2], az = away[2] - tail[k - 1], al = (float) Math.sqrt(ax * ax + ay * ay + az * az);
                if (al < 0.05f) break;
                rx = ax / al;
                ry = ay / al;
                rz = az / al;
            }
            tail[k] = tail[k - 3] + rx * TAIL_L;
            tail[k + 1] = tail[k - 2] + ry * TAIL_L;
            tail[k + 2] = tail[k - 1] + rz * TAIL_L;
            dirX = rx;
            dirY = ry;
            dirZ = rz;
            // a piece hanging straight down points nowhere
            if (rx * rx + rz * rz > 0.05f) before = (float) Math.atan2(rx, rz);
        }
    }

    // ------------------------------------------------------------------------------------------------ wings

    // the left wing's bones in the chest's frame (out, up, forward): upper arm, forearm, thumb, then each finger's two
    private static final float[][] HALF = {{.42f, .80f, -.42f}, {.30f, .34f, .89f}, {.2f, .3f, .9f}, {.16f, .42f, -.90f}, {.05f, .02f, -1f}, {.14f, .16f, -.98f}, {.04f, -.20f, -.98f}, {.12f, -.14f, -.98f}, {.02f, -.42f, -.90f}, {.10f, -.46f, -.88f}, {.0f, -.66f, -.75f}},
            SHUT = {{.42f, .26f, -.86f}, {.14f, .02f, .99f}, {.1f, -.1f, 1f}, {.10f, .10f, -.99f}, {-.04f, -.06f, -1f}, {.10f, -.01f, -.99f}, {-.03f, -.12f, -.99f}, {.10f, -.12f, -.99f}, {-.02f, -.20f, -.98f}, {.10f, -.24f, -.97f}, {-.02f, -.32f, -.95f}},
            WIDE = {{.90f, .24f, -.34f}, {.94f, .06f, .34f}, {.6f, -.1f, .8f}, {.93f, .02f, -.34f}, {.80f, -.10f, -.60f}, {.68f, .0f, -.73f}, {.56f, -.12f, -.83f}, {.30f, -.03f, -.95f}, {.24f, -.14f, -.97f}, {-.10f, -.05f, -.99f}, {-.14f, -.16f, -.98f}},
            FLARED = {{.78f, .60f, -.18f}, {.86f, .42f, .30f}, {.6f, .3f, .7f}, {.72f, .62f, -.32f}, {.80f, .10f, -.60f}, {.66f, .20f, -.72f}, {.60f, -.36f, -.72f}, {.40f, -.20f, -.90f}, {.30f, -.60f, -.74f}, {.06f, -.42f, -.90f}, {-.02f, -.74f, -.67f}},
            LIMP = {{.62f, .10f, -.78f}, {.62f, -.42f, .66f}, {.4f, -.5f, .7f}, {.34f, -.34f, -.88f}, {.10f, -.20f, -.97f}, {.32f, -.42f, -.85f}, {.10f, -.26f, -.96f}, {.28f, -.50f, -.82f}, {.06f, -.34f, -.94f}, {.20f, -.56f, -.80f}, {.0f, -.4f, -.92f}};
    private static final float[] WING_RATE = {13, 11, 11, 9.5f, 7.5f, 9, 7.2f, 8.6f, 7, 8.2f, 6.8f};

    /** The direction in the world a wing bone strives for, into out at o. */
    private void wingGoal(int w, int i, float[] out, int o) {
        float spread = Math.clamp(val[SPREAD + w], 0, 1.1f), flare = Math.clamp(val[FLARE + w], 0, 1.1f), shut = Math.clamp(val[TIGHT + w], 0, 1), hang = Math.clamp(val[HANG + w], 0, 1);
        float half = Math.max(0, 1 - spread - flare);
        shut *= half;
        half -= shut;
        float x = 0, y = 0, z = 0;
        x += HALF[i][0] * half + SHUT[i][0] * shut + WIDE[i][0] * spread + FLARED[i][0] * flare;
        y += HALF[i][1] * half + SHUT[i][1] * shut + WIDE[i][1] * spread + FLARED[i][1] * flare;
        z += HALF[i][2] * half + SHUT[i][2] * shut + WIDE[i][2] * spread + FLARED[i][2] * flare;
        x += (LIMP[i][0] - x) * hang;
        y += (LIMP[i][1] - y) * hang;
        z += (LIMP[i][2] - z) * hang;
        // a stroke turns the whole wing about the length of the body, its outer part more
        float flap = val[FLAP + w] * (i == 0 ? 0.85f : 1.05f), s = (float) Math.sin(flap), co = (float) Math.cos(flap), nx = x * co - y * s, ny = x * s + y * co;
        along(chest, w == 0 ? nx : -nx, ny, z, d).normalize();
        out[o] = d.x;
        out[o + 1] = d.y;
        out[o + 2] = d.z;
    }

    private final float[] want = new float[3];

    private float chestWas = Float.NaN, heave;

    private void wings(float dt) {
        // half folded they are loose: the body's rise presses them down and its sinking leaves them behind
        float rise = Float.isNaN(chestWas) || airborne > 0.5f ? 0 : Math.clamp((chest[10] - chestWas) / dt, -3, 3);
        chestWas = chest[10];
        heave += (rise - heave) * Math.min(1, 14 * dt);
        for (int w = 0; w < 2; w++) for (int i = 0; i < WING_BONES; i++) {
            int o = (w * WING_BONES + i) * 3;
            wingGoal(w, i, want, 0);
            want[1] -= heave * (i == 0 ? 0.05f : 0.10f);
            float r = WING_RATE[i], l = 0;
            for (int k = 0; k < 3; k++) {
                wingVel[o + k] += (r * r * (want[k] - wing[o + k]) - 1.35f * r * wingVel[o + k]) * dt;
                wing[o + k] += wingVel[o + k] * dt;
                l += wing[o + k] * wing[o + k];
            }
            l = (float) Math.sqrt(l);
            if (l < 0.05f) System.arraycopy(want, 0, wing, o, 3);
            else for (int k = 0; k < 3; k++) wing[o + k] /= l;
        }
        for (int w = 0; w < 2; w++) {
            hits = 0;
            at(chest, (w == 0 ? 1 : -1) * 0.92f, 0.80f, -0.15f, a);
            slide(w, 0, a, WING_ARM, b);
            slide(w, 1, b, WING_FORE, c);
            for (int i = 0; i < 4; i++) {
                slide(w, 3 + i * 2, c, FINGER_A[i], d);
                slide(w, 4 + i * 2, d, FINGER_B[i], e);
            }
            crowded[w] += (Math.min(1, hits * 0.6f) - crowded[w]) * (1 - (float) Math.exp((hits > 0 ? -5 : -1.2f) * dt));
        }
    }

    /** How far the walls turned the bones of the wing looked at. */
    private float hits;

    /** Lays a wing's bone along the wall it would go into: followed from its root, it is turned aside where it first meets one. */
    private void slide(int w, int i, Vector3f from, float length, Vector3f end) {
        int o = (w * WING_BONES + i) * 3;
        float r = i < 2 ? 0.28f : 0.16f;
        for (int pass = 0; pass < 3; pass++) {
            boolean met = false;
            for (float t = Math.min(0.55f, length); ; t = Math.min(t + 0.55f, length)) {
                float x0 = from.x + wing[o] * t, y0 = from.y + wing[o + 1] * t, z0 = from.z + wing[o + 2] * t;
                away[0] = x0;
                away[1] = y0;
                away[2] = z0;
                press(away, r);
                if (away[0] != x0 || away[1] != y0 || away[2] != z0) {
                    float x = away[0] - from.x, y = away[1] - from.y, z = away[2] - from.z, l = (float) Math.sqrt(x * x + y * y + z * z);
                    if (l < 0.1f) break;
                    x /= l;
                    y /= l;
                    z /= l;
                    hits += Math.abs(x - wing[o]) + Math.abs(y - wing[o + 1]) + Math.abs(z - wing[o + 2]);
                    // it loses the speed that drove it in
                    float nx = x - wing[o], ny = y - wing[o + 1], nz = z - wing[o + 2], n = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    if (n > 1e-5f) {
                        float in = Math.min(0, (wingVel[o] * nx + wingVel[o + 1] * ny + wingVel[o + 2] * nz) / n) / n;
                        wingVel[o] -= nx * in;
                        wingVel[o + 1] -= ny * in;
                        wingVel[o + 2] -= nz * in;
                    }
                    wing[o] = x;
                    wing[o + 1] = y;
                    wing[o + 2] = z;
                    met = true;
                    break;
                }
                if (t >= length) break;
            }
            if (!met) break;
        }
        end.set(from.x + wing[o] * length, from.y + wing[o + 1] * length, from.z + wing[o + 2] * length);
    }

    // ------------------------------------------------------------------------------------------------ bones

    /** Sets a bone at p, z along dir, y as near to up as it goes; all from the corner. */
    private void bone(int i, float x, float y, float z, float zx, float zy, float zz, float ux, float uy, float uz) {
        int o = i * 12;
        float l = 1 / (float) Math.sqrt(zx * zx + zy * zy + zz * zz);
        zx *= l;
        zy *= l;
        zz *= l;
        float xx = uy * zz - uz * zy, xy = uz * zx - ux * zz, xz = ux * zy - uy * zx, n = (float) Math.sqrt(xx * xx + xy * xy + xz * xz);
        if (n < 1e-4f) {
            xx = zz;
            xy = 0;
            xz = -zx;
            n = Math.max(1e-4f, (float) Math.sqrt(xx * xx + xz * xz));
        }
        xx /= n;
        xy /= n;
        xz /= n;
        bones[o] = xx;
        bones[o + 1] = xy;
        bones[o + 2] = xz;
        bones[o + 3] = zy * xz - zz * xy;
        bones[o + 4] = zz * xx - zx * xz;
        bones[o + 5] = zx * xy - zy * xx;
        bones[o + 6] = zx;
        bones[o + 7] = zy;
        bones[o + 8] = zz;
        bones[o + 9] = x - px;
        bones[o + 10] = y - py;
        bones[o + 11] = z - pz;
    }

    private void bone(int i, float[] f) {
        System.arraycopy(f, 0, bones, i * 12, 12);
        bones[i * 12 + 9] -= px;
        bones[i * 12 + 10] -= py;
        bones[i * 12 + 11] -= pz;
    }

    /** A bone fixed to another by a turn and a place in its frame. */
    private void on(int i, int parent, Matrix4f m) {
        int p = parent * 12, o = i * 12;
        float[] r = bones;
        for (int col = 0; col < 4; col++) {
            float x = m.get(col, 0), y = m.get(col, 1), z = m.get(col, 2);
            for (int k = 0; k < 3; k++) r[o + col * 3 + k] = r[p + k] * x + r[p + 3 + k] * y + r[p + 6 + k] * z + (col == 3 ? r[p + 9 + k] : 0);
        }
    }

    private void widen(int i, float x, float y) {
        for (int k = 0; k < 3; k++) {
            bones[i * 12 + k] *= x;
            bones[i * 12 + 3 + k] *= y;
        }
    }

    private void pose() {
        torso();
        bone(HIPS, hips);
        bone(CHEST, chest);
        // the waist bends along a curve from the hips to the chest
        for (int i = 0; i < 3; i++) {
            float u = 0.31f + i * 0.155f;
            hermite(hips[9], hips[10], hips[11], hips[6] * SPINE_LEN, hips[7] * SPINE_LEN, hips[8] * SPINE_LEN, chest[9], chest[10], chest[11], chest[6] * SPINE_LEN, chest[7] * SPINE_LEN, chest[8] * SPINE_LEN, u, a, b);
            float k = u;
            bone(WAIST + i, a.x, a.y, a.z, b.x, b.y, b.z, hips[3] * (1 - k) + chest[3] * k, hips[4] * (1 - k) + chest[4] * k, hips[5] * (1 - k) + chest[5] * k);
        }
        widen(CHEST, 1 + 0.022f * breath, 1 + 0.018f * breath);
        for (int i = 0; i < 3; i++) widen(WAIST + i, 1 + 0.02f * (float) Math.sin(breathPhase - 0.5f), 1 + 0.02f * (float) Math.sin(breathPhase - 0.5f));
        neckAndHead();
        poseTail();
        for (int i = 0; i < 4; i++) leg(i);
        for (int w = 0; w < 2; w++) poseWing(w);
    }

    private static void hermite(float ax, float ay, float az, float tx, float ty, float tz, float bx, float by, float bz, float sx, float sy, float sz, float u, Vector3f p, Vector3f dir) {
        float u2 = u * u, u3 = u2 * u, h0 = 2 * u3 - 3 * u2 + 1, h1 = u3 - 2 * u2 + u, h2 = -2 * u3 + 3 * u2, h3 = u3 - u2;
        p.set(ax * h0 + tx * h1 + bx * h2 + sx * h3, ay * h0 + ty * h1 + by * h2 + sy * h3, az * h0 + tz * h1 + bz * h2 + sz * h3);
        if (dir == null) return;
        float d0 = 6 * u2 - 6 * u, d1 = 3 * u2 - 4 * u + 1, d3 = 3 * u2 - 2 * u;
        dir.set(ax * d0 + tx * d1 - bx * d0 + sx * d3, ay * d0 + ty * d1 - by * d0 + sy * d3, az * d0 + tz * d1 - bz * d0 + sz * d3);
    }

    private static final int CURVE = 28;
    private final float[] curve = new float[(CURVE + 1) * 3], headAxes = new float[12];

    private float neckCurve(float s, float t0x, float t0y, float t0z, float t1x, float t1y, float t1z, float floor) {
        float l = 0;
        for (int i = 0; i <= CURVE; i++) {
            float u = i / (float) CURVE;
            hermite(a.x, a.y, a.z, t0x * s, t0y * s, t0z * s, b.x, b.y, b.z, t1x * s, t1y * s, t1z * s, u, c, null);
            // it trails a little behind a moving head
            float lag = 0.045f * (float) Math.sin(u * Math.PI);
            curve[i * 3] = c.x - neckLagX * lag;
            curve[i * 3 + 1] = Math.max(c.y - neckLagY * lag, floor);
            curve[i * 3 + 2] = c.z - neckLagZ * lag;
            if (i > 0) l += (float) Math.sqrt(sq(curve[i * 3] - curve[i * 3 - 3]) + sq(curve[i * 3 + 1] - curve[i * 3 - 2]) + sq(curve[i * 3 + 2] - curve[i * 3 - 1]));
        }
        return l;
    }

    private float neckLagX, neckLagY, neckLagZ;

    private static float sq(float v) {
        return v * v;
    }

    /** Balls about the head that must stay out of walls and floor: aside, up, ahead, radius. Then the side horns', then the great horns'. */
    private static final float[][] BALLS = {{0, 0, 0.3f, 0.60f}, {0, 0, 1.1f, 0.55f}, {0, -0.02f, 1.8f, 0.48f}, {0, -0.05f, 2.5f, 0.44f}, {0, -0.10f, 3.0f, 0.40f}, {1.72f, 0, -0.30f, 0.14f}, {-1.72f, 0, -0.30f, 0.14f},
            {0.75f, 1.15f, -0.65f, 0.14f}, {-0.75f, 1.15f, -0.65f, 0.14f}, {1.05f, 1.75f, -1.55f, 0.10f}, {-1.05f, 1.75f, -1.55f, 0.10f}};

    /** Where the springs would have the back of the head, into b, and the way it is turned. */
    private void headGoal() {
        float yaw = bodyYaw(), s = (float) Math.sin(yaw), co = (float) Math.cos(yaw);
        at(chest, 0, 0.12f, 1.5f, a);
        b.set(px + asideX + val[NX] * co + val[NZ] * s, base() + val[NY], pz + asideZ + val[NZ] * co - val[NX] * s);
        axes(headAxes, yaw + val[HYAW], val[HPITCH], val[HROLL]);
        // no further than the neck is long, nor ever drawn in so far that it would have to knot
        float dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z, chord = Math.max(0.1f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz)), k = Math.clamp(chord, NEAR, REACH) / chord;
        b.set(a.x + dx * k, a.y + dy * k, a.z + dz * k);
    }

    /** Holds the head out of walls and floor. It is pressed out as it moves and slides along them; let go, it comes back softly. */
    private void fend(float dt) {
        headGoal();
        float back = (float) Math.exp(-5 * dt), x = b.x + shoved[0] * back, y = b.y + shoved[1] * back, z = b.z + shoved[2] * back;
        float[] h = headAxes, at = away;
        for (int pass = 0; pass < 2; pass++) for (int i = 0; i < BALLS.length; i++) {
            float[] o = BALLS[i];
            float side = i < 5 || i > 6 ? 0 : 0.35f * Math.min(0, val[FRILL]);
            float ox = o[0] * (1 + 0.4f * side), oz = o[2] + 1.2f * side;
            at[0] = x + h[0] * ox + h[3] * o[1] + h[6] * oz;
            at[1] = y + h[1] * ox + h[4] * o[1] + h[7] * oz;
            at[2] = z + h[2] * ox + h[5] * o[1] + h[8] * oz;
            float x0 = at[0], y0 = at[1], z0 = at[2];
            press(at, o[3]);
            x += at[0] - x0;
            y += at[1] - y0;
            z += at[2] - z0;
        }
        shoved[0] = Math.clamp(x - b.x, -6, 6);
        shoved[1] = Math.clamp(y - b.y, -6, 6);
        shoved[2] = Math.clamp(z - b.z, -6, 6);
        float level = (float) Math.hypot(shoved[0], shoved[2]);
        if (level > 0.05f) wallYaw = wrap((float) Math.atan2(-shoved[0], -shoved[2]) - bodyYaw());
        shove += (level - shove) * (1 - (float) Math.exp(-4 * dt));
        cramped = Math.max(0, NEAR - 0.2f - (float) Math.sqrt(sq(x - a.x) + sq(y - a.y) + sq(z - a.z)));
    }

    private final float[] away = new float[3], box = new float[6];

    /** Moves a ball out of every block it touches, the shortest way that leads into the open. */
    private void press(float[] c, float r) {
        int bx = (int) ox, by = (int) oy, bz = (int) oz;
        float cx = c[0], cy = c[1], cz = c[2], most = r + 3;
        // it goes on while it is moved, but never without end
        int i1 = (int) Math.floor(c[0] + r) + 4, j1 = (int) Math.floor(c[1] + r) + 4, k1 = (int) Math.floor(c[2] + r) + 4;
        if (!(Math.abs(c[0]) + Math.abs(c[1]) + Math.abs(c[2]) < 1e5f)) return;
        for (int i = (int) Math.floor(c[0] - r); i <= Math.min(i1, (int) Math.floor(c[0] + r)); i++)
            for (int j = (int) Math.floor(c[1] - r); j <= Math.min(j1, (int) Math.floor(c[1] + r)); j++)
                for (int k = (int) Math.floor(c[2] - r); k <= Math.min(k1, (int) Math.floor(c[2] + r)); k++) {
                    if (!ground.block(bx + i, by + j, bz + k, box)) continue;
                    float dx = c[0] - i, dy = c[1] - j, dz = c[2] - k;
                    float qx = dx - Math.clamp(dx, box[0], box[3]), qy = dy - Math.clamp(dy, box[1], box[4]), qz = dz - Math.clamp(dz, box[2], box[5]), d = qx * qx + qy * qy + qz * qz;
                    if (d >= r * r) continue;
                    if (d > 1e-6f) {
                        d = (float) Math.sqrt(d);
                        float out = (r - d) / d;
                        c[0] += qx * out;
                        c[1] += qy * out;
                        c[2] += qz * out;
                        continue;
                    }
                    // its middle is inside
                    float x0 = dx - box[0], x1 = box[3] - dx, y0 = dy - box[1], y1 = box[4] - dy, z0 = dz - box[2], z1 = box[5] - dz, best = 9;
                    int way = 3;
                    for (int w = 0; w < 6; w++) {
                        float out = switch (w) { case 0 -> x0; case 1 -> x1; case 2 -> y0; case 3 -> y1; case 4 -> z0; default -> z1; };
                        int step = (w & 1) * 2 - 1, n = w >> 1;
                        if (out < best && !ground.block(bx + i + (n == 0 ? step : 0), by + j + (n == 1 ? step : 0), bz + k + (n == 2 ? step : 0), other)) {
                            best = out;
                            way = w;
                        }
                    }
                    c[way >> 1] += ((way & 1) * 2 - 1) * ((best < 9 ? best : 1) + r);
                }
        c[0] = Math.clamp(c[0], cx - most, cx + most);
        c[1] = Math.clamp(c[1], cy - most, cy + most);
        c[2] = Math.clamp(c[2], cz - most, cz + most);
    }

    private final float[] other = new float[6];

    private void neckAndHead() {
        float yaw = bodyYaw(), s = (float) Math.sin(yaw), co = (float) Math.cos(yaw), ground = base();
        headGoal();
        b.add(shoved[0], shoved[1], shoved[2]);
        float dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z, chord = Math.max(0.5f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
        neckLagX = neckLag[0] * co + neckLag[2] * s;
        neckLagY = neckLag[1];
        neckLagZ = neckLag[2] * co - neckLag[0] * s;
        // the neck leaves the chest forward and comes to the skull from behind; how far it bows is what its length leaves over
        c.set(chest[6] + chest[3] * 0.22f, chest[7] + chest[4] * 0.22f, chest[8] + chest[5] * 0.22f).normalize(1.25f);
        float t0x = c.x, t0y = c.y, t0z = c.z;
        c.set(headAxes[6] * 0.8f + dx / chord * 0.35f, headAxes[7] * 0.8f + dy / chord * 0.35f, headAxes[8] * 0.8f + dz / chord * 0.35f).normalize();
        float t1x = c.x, t1y = c.y, t1z = c.z, lo = 0, hi = 26, floor = airborne > 0.5f ? -9999 : ground + 0.5f, length = 0,
                // drawn in, the neck also shortens a little: its pieces slide into one another rather than fold over
                bow = Math.min(DragonBody.NECK, chord * 1.27f);
        for (int i = 0; i < 11; i++) {
            float mid = (lo + hi) / 2;
            length = neckCurve(mid, t0x, t0y, t0z, t1x, t1y, t1z, floor);
            if (length > bow) hi = mid;
            else lo = mid;
        }
        // joints at even lengths along it
        float each = length / NECKS, gone = 0;
        int j = 1;
        System.arraycopy(curve, 0, neckAt, 0, 3);
        for (int i = 1; i <= CURVE && j <= NECKS; i++) {
            int o = i * 3;
            float l = (float) Math.sqrt(sq(curve[o] - curve[o - 3]) + sq(curve[o + 1] - curve[o - 2]) + sq(curve[o + 2] - curve[o - 1]));
            while (j <= NECKS && gone + l >= j * each - 1e-4f) {
                float k = l < 1e-5f ? 0 : (j * each - gone) / l;
                for (int q = 0; q < 3; q++) neckAt[j * 3 + q] = curve[o - 3 + q] + (curve[o + q] - curve[o - 3 + q]) * k;
                j++;
            }
            gone += l;
        }
        for (; j <= NECKS; j++) System.arraycopy(curve, CURVE * 3, neckAt, j * 3, 3);
        // walls bend it aside, joint by joint, evenly with its neighbours
        float back = (float) Math.exp(-6 * this.gone);
        for (int i = 0; i < bent.length; i++) bent[i] *= back;
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 1; i < NECKS; i++) {
                int o = i * 3;
                float x = neckAt[o] + bent[o], y = neckAt[o + 1] + bent[o + 1], z = neckAt[o + 2] + bent[o + 2];
                away[0] = x;
                away[1] = y;
                away[2] = z;
                press(away, 0.62f);
                bent[o] += away[0] - x;
                bent[o + 1] += away[1] - y;
                bent[o + 2] += away[2] - z;
            }
            if (pass < 2) for (int q = 0; q < 3; q++) {
                float was = 0;
                for (int i = 1; i < NECKS; i++) {
                    float own = bent[i * 3 + q], next = i + 1 < NECKS ? bent[i * 3 + 3 + q] : 0;
                    bent[i * 3 + q] = own * 0.6f + (was + next) * 0.2f;
                    was = own;
                }
            }
        }
        for (int i = 3; i < NECKS * 3; i++) neckAt[i] += bent[i];
        // its back side carried along the curve without twist; what twist is left at the skull is shared out
        d.set(chest[3], chest[4], chest[5]);
        float ux = d.x, uy = d.y, uz = d.z;
        for (int pass = 0; pass < 2; pass++) {
            float twist = 0;
            if (pass == 1) {
                // the angle from the carried back to the skull's own, about the skull's length
                turn.rotationTo(e.x, e.y, e.z, headAxes[6], headAxes[7], headAxes[8]).transform(f.set(ux, uy, uz));
                float cs = f.x * headAxes[3] + f.y * headAxes[4] + f.z * headAxes[5], sn = f.x * headAxes[0] + f.y * headAxes[1] + f.z * headAxes[2];
                twist = (float) Math.atan2(sn, cs);
                ux = d.x;
                uy = d.y;
                uz = d.z;
            }
            for (int i = 0; i < NECKS; i++) {
                int o = i * 3;
                c.set(neckAt[o + 3] - neckAt[o], neckAt[o + 4] - neckAt[o + 1], neckAt[o + 5] - neckAt[o + 2]).normalize();
                // turned as the neck turns from the piece before, so it holds even where the neck climbs straight up
                turn.rotationTo(i == 0 ? chest[6] : e.x, i == 0 ? chest[7] : e.y, i == 0 ? chest[8] : e.z, c.x, c.y, c.z);
                e.set(c);
                turn.transform(f.set(ux, uy, uz));
                ux = f.x;
                uy = f.y;
                uz = f.z;
                if (pass == 1) {
                    float w = twist * (i + 0.5f) / NECKS, cw = (float) Math.cos(w), sw = (float) Math.sin(w);
                    // left = back x along
                    float lx = uy * c.z - uz * c.y, ly = uz * c.x - ux * c.z, lz = ux * c.y - uy * c.x;
                    bone(NECK + i, neckAt[o], neckAt[o + 1], neckAt[o + 2], c.x, c.y, c.z, ux * cw - lx * sw, uy * cw - ly * sw, uz * cw - lz * sw);
                    float swell = 1 + 0.02f * (float) Math.sin(breathPhase - 0.8f - i * 0.25f) + 0.05f * Math.max(0, val[JAW] - 0.5f);
                    widen(NECK + i, swell, swell);
                }
            }
        }
        headAxes[9] = neckAt[NECKS * 3];
        headAxes[10] = neckAt[NECKS * 3 + 1];
        headAxes[11] = neckAt[NECKS * 3 + 2];
        bone(HEAD, headAxes);

        float q = 1 / 16f, jaw = val[JAW];
        on(DragonShape.JAW, HEAD, m1.translation(0, -4.0f * q, 3.5f * q).rotateX(0.05f + jaw));
        on(GULLET, HEAD, m1.translation(0, -4.5f * q, 4 * q).rotateX(jaw * 0.5f));
        float curlUp = val[TONGUE], out = Math.max(0, curlUp), lick = 0.06f * (float) Math.sin(breathPhase * 1.3f) * Math.min(1, jaw * 3);
        on(DragonShape.TONGUE, DragonShape.JAW, m1.translation(0, 0.4f * q, (4 + 4 * out) * q).rotateX(-0.05f + 0.16f * Math.min(0, curlUp) + lick));
        on(DragonShape.TONGUE + 1, DragonShape.TONGUE, m1.translation(0, 0, 11.5f * q).rotateX(0.05f + 0.10f * curlUp + lick));
        on(DragonShape.TONGUE + 2, DragonShape.TONGUE + 1, m1.translation(0, 0, 10.5f * q).rotateX(0.22f * curlUp + 0.05f + lick));
        for (int i = 0; i < 2; i++) {
            float m = i == 0 ? 1 : -1;
            m1.translation(m * 5.6f * q, 3.1f * q, 11 * q).rotateY(m * 0.62f);
            float lid = Math.clamp(val[LID + i], 0, 1);
            on(DragonShape.LID + i, HEAD, m2.set(m1).translate(0, 3.5f * q, 7.35f * q).scale(1.02f, Math.max(0.02f, lid * 0.98f), 1));
            // the slit goes where it looks, as far as the eye allows
            float ex = 0, ey = 0;
            if (gazing) {
                ex = Math.clamp(wrap(gazeYaw - val[HYAW]) * m - 0.25f, -1, 1);
                ey = Math.clamp((gazePitch - val[HPITCH]) * 1.5f, -0.4f, 0.4f);
            } else ex = 0.5f * noise(seconds * 0.6f, 33) - 0.1f;
            on(PUPIL + i, HEAD, m2.set(m1).translate(m * ex * 1.5f * q, (0.0f + ey) * q, 8 * q));
            eyeGlow[i] = lid;
            // laid back, the great horns stay clear of the spikes on the neck
            float up = val[FRILL];
            on(HORN + i, HEAD, m1.translation(m * 5.2f * q, 7.5f * q, 4.5f * q).rotateY((float) Math.PI - m * (0.50f + 0.10f * up)).rotateX(-0.58f - 0.20f * Math.max(up, -0.2f)));
            on(SIDE + i, HEAD, m1.translation(m * 7.5f * q, -0.5f * q, 5 * q).rotateY(m * (2.02f - 0.30f * up)).rotateX(0.04f - 0.08f * up));
        }
    }

    private void poseTail() {
        float ux = hips[3], uy = hips[4], uz = hips[5];
        float dx = 0, dy = 0, dz = 0;
        for (int i = 0; i < TAILS; i++) {
            int k = i * 3;
            dx = tail[k + 3] - tail[k];
            dy = tail[k + 4] - tail[k + 1];
            dz = tail[k + 5] - tail[k + 2];
            // on the ground it lies back up
            uy += 0.12f;
            float dot = (ux * dx + uy * dy + uz * dz) / (dx * dx + dy * dy + dz * dz);
            ux -= dx * dot;
            uy -= dy * dot;
            uz -= dz * dot;
            float l = Math.max(1e-4f, (float) Math.sqrt(ux * ux + uy * uy + uz * uz));
            ux /= l;
            uy /= l;
            uz /= l;
            bone(TAIL + i, tail[k], tail[k + 1], tail[k + 2], dx, dy, dz, ux, uy, uz);
        }
        // the fork: spines fanned out, the outer ones raised
        float open = 0.9f + 0.18f * val[TIP] + 0.25f * Math.min(1, sweeping);
        for (int i = 0; i < SPINES; i++) {
            float side = (i - 2) / 2f;
            on(SPINE + i, TAIL + TAILS - 1, m1.translation(side * 0.10f, 0.02f, TAIL_L - 0.05f).rotateY(side * 0.62f * open).rotateX(-0.10f - 0.34f * side * side * open));
        }
    }

    private void leg(int i) {
        int o = LEG + i * LEG_BONES;
        boolean fore = i < 2;
        float s = i % 2 == 0 ? 1 : -1;
        float[] body = fore ? chest : hips;
        joint(i, a);
        ankle(i, a, b);
        float l1 = fore ? ARM : THIGH, l2 = fore ? FOREARM : SHANK, reach = l1 + l2 - 0.02f;
        float dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z, l = Math.max(0.3f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
        dx /= l;
        dy /= l;
        dz /= l;
        float bx = footX[i], by = footY[i] + lift[i] + BALL, bz = footZ[i];
        if (l > reach) {
            // still too far: the foot comes along rather than the leg coming apart
            float back = l - reach;
            bx -= dx * back;
            by -= dy * back;
            bz -= dz * back;
            l = reach;
        }
        l = Math.max(l, Math.abs(l1 - l2) + 0.35f);
        // lying down they fall aside; elbows point back and knees forward, both a little out, more so folded
        float fold = 1 - Math.clamp((l - 1.2f) / 2.4f, 0, 1);
        along(body, s * (0.08f + 0.5f * fold + 1.5f * lain), (fore ? 0.35f : 0.25f) * fold * (1 - lain) - 0.35f * lain - (fore ? 1.1f * Math.max(0, dy) : 0), fore ? -1 : 1, c);
        float dot = c.x * dx + c.y * dy + c.z * dz;
        c.sub(dx * dot, dy * dot, dz * dot);
        if (c.lengthSquared() < 1e-4f) c.set(0, 1, 0);
        c.normalize();
        float cos = Math.clamp((l1 * l1 + l * l - l2 * l2) / (2 * l1 * l), -1, 1), sin = (float) Math.sqrt(1 - cos * cos);
        float kx = a.x + (dx * cos + c.x * sin) * l1, ky = a.y + (dy * cos + c.y * sin) * l1, kz = a.z + (dz * cos + c.z * sin) * l1;
        float ex = a.x + dx * l, ey = a.y + dy * l, ez = a.z + dz * l;
        // folded or lying, a knee rests on the ground rather than in it: the leg turns about the line from hip to foot until it does
        float least = base() + 0.42f;
        if (ky < least && sin > 0.05f && airborne < 0.5f) {
            float ux = -dx * dy, uy = 1 - dy * dy, uz = -dz * dy, ul = (float) Math.sqrt(uy);
            if (ul > 0.1f) {
                float need = Math.clamp((least - a.y - dy * cos * l1) / (sin * l1) / ul, -1, 1), hx = dy * uz - dz * uy, hy = dz * ux - dx * uz, hz = dx * uy - dy * ux;
                // the steepest way up across that line, and the level one on the side the knee already is
                float flat = (float) Math.sqrt(1 - need * need) * (c.x * hx + c.y * hy + c.z * hz < 0 ? -1 : 1) / ul;
                c.set(ux / ul * need + hx * flat, uy / ul * need + hy * flat, uz / ul * need + hz * flat);
                kx = a.x + (dx * cos + c.x * sin) * l1;
                ky = a.y + (dy * cos + c.y * sin) * l1;
                kz = a.z + (dz * cos + c.z * sin) * l1;
            }
        }
        along(body, 0, 0.25f, 1, d);
        bone(o, a.x, a.y, a.z, kx - a.x, ky - a.y, kz - a.z, d.x, d.y, d.z);
        bone(o + 1, kx, ky, kz, ex - kx, ey - ky, ez - kz, d.x, d.y, d.z);
        // the knee's own piece stands halfway between the two it joins
        float n1 = 1 / l1, n2 = 1 / l2;
        bone(o + KNEE, kx, ky, kz, (kx - a.x) * n1 + (ex - kx) * n2, (ky - a.y) * n1 + (ey - ky) * n2, (kz - a.z) * n1 + (ez - kz) * n2, d.x, d.y, d.z);
        float sy = (float) Math.sin(footYaw[i]), cy = (float) Math.cos(footYaw[i]);
        bone(o + 2, ex, ey, ez, bx - ex, by - ey, bz - ez, sy, 0.35f, cy);
        // the blade slides over the ribs with the upper arm
        along(body, s * (fore ? 0.93f : 0.80f), fore ? 0.12f : 0.22f, fore ? -0.02f : 0.05f, e);
        float swing = ((kx - a.x) * body[6] + (ky - a.y) * body[7] + (kz - a.z) * body[8]) / l1;
        along(body, 0, 1, -swing * 0.5f, f);
        bone(o + 3, body[9] + e.x, body[10] + e.y, body[11] + e.z, body[6] + body[3] * swing * 0.5f, body[7] + body[4] * swing * 0.5f, body[8] + body[5] * swing * 0.5f, f.x, f.y, f.z);
        // toes: three ahead and one behind on the inner side, flat on the ground, hanging and closing off it
        float curlNow = footCurl[i], wide = 1 + 0.35f * toes[i];
        for (int t = 0; t < 4; t++) {
            float yaw = footYaw[i] + s * 0.10f + (t == 3 ? -s * 2.35f : (t - 1) * 0.46f * wide), cs = (float) Math.cos(yaw), sn = (float) Math.sin(yaw);
            float down = 0.06f + curlNow * (t == 3 ? 0.5f : 0.75f), then = 0.20f + curlNow * 1.35f - (toes[i] > 0 ? 0.2f * toes[i] : 0), k = t == 3 ? 0.8f : 1;
            down += trail[i] * ((t == 3 ? 0.7f : 2.75f) - down);
            then += trail[i] * ((t == 3 ? 1.1f : 2.45f) - then);
            float cd = (float) Math.cos(down), sd = (float) Math.sin(down), x = bx + sn * 0.12f, z = bz + cs * 0.12f, y = by + 0.02f;
            bone(o + 4 + t * 2, x, y, z, sn * cd, -sd, cs * cd, sn * sd, cd, cs * sd);
            float ct = (float) Math.cos(then), st = (float) Math.sin(then);
            bone(o + 5 + t * 2, x + sn * cd * TOE_A * k, y - sd * TOE_A * k, z + cs * cd * TOE_A * k, sn * ct, -st, cs * ct, sn * st, ct, cs * st);
        }
    }

    private void poseWing(int w) {
        int o = WING + w * WING_BONES;
        float s = w == 0 ? 1 : -1;
        at(chest, s * 0.92f, 0.80f, -0.15f, a);
        wingBone(w, 0, a, WING_ARM, a, c);
        b.set(c);
        wingBone(w, 1, b, WING_FORE, b, d);
        wingBone(w, 2, d, 0, d, e);
        for (int i = 0; i < 4; i++) {
            wingBone(w, 3 + i * 2, d, FINGER_A[i], d, e);
            wingBone(w, 4 + i * 2, e, FINGER_B[i], e, f);
        }
    }

    /** One wing bone from p, laid along its own direction but never into the ground; its end goes to out. */
    private void wingBone(int w, int i, Vector3f from, float length, Vector3f p, Vector3f out) {
        int k = (w * WING_BONES + i) * 3;
        float x = p.x, y = p.y, z = p.z, dx = wing[k], dy = wing[k + 1], dz = wing[k + 2];
        float floor = airborne > 0.5f && act != Act.LAND ? -9999 : base() + 0.12f;
        if (length > 0 && y + dy * length < floor) {
            dy = Math.clamp((floor - y) / length, -0.95f, 0.95f);
            float h = Math.max(1e-3f, (float) Math.hypot(dx, dz)), flat = (float) Math.sqrt(1 - dy * dy);
            dx *= flat / h;
            dz *= flat / h;
        }
        bone(WING + w * WING_BONES + i, x, y, z, dx, dy, dz, chest[3] + 0.01f, chest[4], chest[5] + 0.3f);
        out.set(x + dx * length, y + dy * length, z + dz * length);
    }

    // ------------------------------------------------------------------------------------------------ for looking on

    /** A point in a bone's frame, from the entity's own place. */
    public Vector3f point(int bone, float x, float y, float z, Vector3f out) {
        int o = bone * 12;
        float[] r = bones;
        return out.set(r[o] * x + r[o + 3] * y + r[o + 6] * z + r[o + 9], r[o + 1] * x + r[o + 4] * y + r[o + 7] * z + r[o + 10], r[o + 2] * x + r[o + 5] * y + r[o + 8] * z + r[o + 11]);
    }

    /** The share of its way something that follows at this rate has gone since the moment before. */
    public float softly(float rate) {
        float k = 1 - (float) Math.exp(-rate * gone);
        gone = 0;
        return k;
    }

    /** How the wings billow: up when they press the air down, hanging when folded. */
    float billow(int w) {
        return Math.clamp(-0.04f * vel[FLAP + w], -0.12f, 0.12f) + 0.14f * Math.clamp(val[SPREAD + w], 0, 1) * airborne;
    }

    /** Ground foot i has under it, and whether it stands on it: for checking that a standing foot does not slide. */
    public boolean stands(int i, Vector3f out) {
        out.set((float) (ox + footX[i]), (float) (oy + footY[i]), (float) (oz + footZ[i]));
        return !stepping[i] && !freed[i];
    }
}
