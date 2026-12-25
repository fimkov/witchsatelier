package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.spell.CloudBed;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The dragon of the endless labyrinth (episodes 5 and 6): blue scaled, pale bellied, a cream frill between its horns. The
 * labyrinth is its ground and it minds who walks there. The server picks what it does (an {@link Act}), how it feels (a
 * {@link Mood}) and what it looks at; the client alone turns those into motion.
 */
public class LabyrinthDragonEntity extends PathfinderMob implements Enemy, CloudBed.Guest {
    /** What it is doing. Acts with a length end by themselves; the others last until something else begins. */
    public enum Act {
        NONE(0, 0),
        /** Nose low, breath drawn in, head swung from side to side. */
        SNIFF(64, 0),
        /** Head lowered to {@link #gaze()} and held there, one eye to a window or a gap. */
        PEER(0, 0),
        ROAR(70, 22),
        /** Neck drawn back, then shot out at {@link #gaze()}, jaws shut on the hit. */
        SNAP(34, 16),
        /** A forefoot raised and brought down and across; which one is {@link #left()}. */
        CLAW(38, 18),
        /** The hips turn and the tail comes round low, from the side {@link #left()} tells. */
        TAIL(46, 22),
        /** Reared up, both forefeet brought down on what is before it. */
        SMASH(48, 26),
        /** Gathered low before a leap. */
        CROUCH(18, 0),
        /** In the air with wings half shut, and gliding with them spread. */
        LEAP(0, 0), GLIDE(0, 0),
        LAND(26, 2),
        STAGGER(44, 0),
        /** Drowsy: blinks, sways, folds its legs, lays the head down; then asleep. */
        SETTLE(110, 0), SLEEP(0, 0), WAKE(80, 0),
        DIE(130, 0);

        /** Length in ticks, 0 for one that lasts; and the tick its blow falls. */
        public final int ticks, hit;

        Act(int ticks, int hit) {
            this.ticks = ticks;
            this.hit = hit;
        }

        static final Act[] ALL = values();
    }

    /** CALM walks its rounds; WARY has heard or smelled something; HUNTING has seen someone; HURT is badly wounded. */
    public enum Mood {
        CALM, WARY, HUNTING, HURT;

        static final Mood[] ALL = values();
    }

    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(LabyrinthDragonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> MOOD = SynchedEntityData.defineId(LabyrinthDragonEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Vector3f> GAZE = SynchedEntityData.defineId(LabyrinthDragonEntity.class, EntityDataSerializers.VECTOR3);
    /** No gaze: it looks where the head is turned. */
    private static final Vector3f NOWHERE = new Vector3f(0, -4096, 0);

    private int actLeft;
    /** Client only: how it stands from frame to frame, and the client tick its act began. */
    public Object motion;
    public int actSince;

    public LabyrinthDragonEntity(EntityType<? extends LabyrinthDragonEntity> type, Level level) {
        super(type, level);
        noCulling = true;
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 300).add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.ARMOR, 8).add(Attributes.ATTACK_DAMAGE, 14).add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.FOLLOW_RANGE, 72).add(Attributes.STEP_HEIGHT, DragonBody.STEP).add(Attributes.SAFE_FALL_DISTANCE, 48);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ACT, 0);
        b.define(MOOD, (byte) 0);
        b.define(GAZE, NOWHERE);
    }

    // ------------------------------------------------------------------------------------------------ what it does

    public Act act() {
        return Act.ALL[(entityData.get(ACT) & 31) % Act.ALL.length];
    }

    /** Whether the act is done with the left foot, or from the left. */
    public boolean left() {
        return (entityData.get(ACT) & 32) != 0;
    }

    public void act(Act a) {
        act(a, false);
    }

    /** Begins an act; the same one again starts it over, unless it is one that lasts. */
    public void act(Act a, boolean left) {
        if (a == act() && a.ticks == 0) return;
        actLeft = a.ticks;
        entityData.set(ACT, a.ordinal() | (left ? 32 : 0) | ((entityData.get(ACT) >> 6) + 1 & 0xFFFF) << 6);
    }

    /** Ticks into an act that runs its length, on the server. */
    public int actTick() {
        return act().ticks - actLeft;
    }

    public boolean busy() {
        return act().ticks > 0;
    }

    public Mood mood() {
        return Mood.ALL[Mth.clamp(entityData.get(MOOD), 0, Mood.ALL.length - 1)];
    }

    public void mood(Mood m) {
        entityData.set(MOOD, (byte) m.ordinal());
    }

    /** The place in the world it looks at, or null. */
    public Vec3 gaze() {
        Vector3f g = entityData.get(GAZE);
        return g.y() <= -4000 ? null : new Vec3(g);
    }

    public void gaze(Vec3 at) {
        entityData.set(GAZE, at == null ? NOWHERE : at.toVector3f());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACT.equals(key)) actSince = tickCount;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (actLeft > 0 && --actLeft == 0) act(act() == Act.SETTLE ? Act.SLEEP : Act.NONE);
    }

    @Override
    public void cloudGone(CloudBed bed) {
        if (act() == Act.SLEEP || act() == Act.SETTLE) act(Act.WAKE);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}
