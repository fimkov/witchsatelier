package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Mood;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.CloudBed;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The dragon when its labyrinth comes down. It raises its head to where the spell was, roars at what falls about it, throws itself up
 * and climbs in a great turn out into the light, past those who float there, and away. Asleep on a cloud it does not wake: the cloud
 * carries it off. A wounded one flies heavily and sags between the beats of its wings. A dead one stays where it lies.
 */
public final class DragonLeaves {
    /** From when on it is up in the air, and when it turns away for good. */
    public static final int OFF = 196, AWAY = 520;
    private static final int ROARS = 104;

    private final LabyrinthDragonEntity dragon;
    private final Vec3 spell, middle;
    private final boolean carried, slept, dead, wounded;
    private Vec3 at, going = Vec3.ZERO;
    private float yaw;

    public DragonLeaves(LabyrinthDragonEntity dragon, Vec3 spell, Vec3 middle) {
        this.dragon = dragon;
        this.spell = spell;
        this.middle = middle;
        dead = dragon.isDeadOrDying();
        slept = dragon.asleep();
        CloudBed bed = slept ? CloudBed.nearest((ServerLevel) dragon.level(), dragon.position(), 6, DragonMind.BED) : null;
        carried = bed != null;
        wounded = dragon.mood() == Mood.HURT;
        at = dragon.position();
        yaw = dragon.getYRot();
        if (dead) return;
        dragon.forget();
        dragon.puppet = true;
        dragon.setInvulnerable(true);
        dragon.setDeltaMovement(Vec3.ZERO);
        if (!slept) dragon.act(Act.NONE);
    }

    /** Whether its cloud takes it along. */
    public boolean carried() {
        return carried;
    }

    public void tick(int t) {
        if (dead || dragon.isRemoved()) return;
        // it is fast, and what flies out of what is loaded is put away: held are the ground of its turn and what lies before it
        if (t % 40 == 0 && t < AWAY) LabyrinthLives.hold((ServerLevel) dragon.level(), BlockPos.containing(middle), 7);
        if (t % 10 == 0) LabyrinthLives.hold((ServerLevel) dragon.level(), BlockPos.containing(at.add(going.scale(14))), 4);
        if (t > AWAY && at.subtract(middle).horizontalDistance() > 215) {
            dragon.discard();
            return;
        }
        if (carried) {
            carried(t);
            return;
        }
        if (slept && t == 16) {
            dragon.act(Act.WAKE);
            dragon.voice.say(DragonVoice.Call.GROWL, 1);
        }
        // the light goes out of the spell, and it knows it before anybody else
        if (t == (slept ? 70 : 12)) dragon.gaze(spell);
        if (t == ROARS) {
            dragon.gaze(spell.add(0, 26, 0));
            dragon.act(Act.ROAR);
        }
        if (t == ROARS + 17) dragon.voice.say(DragonVoice.Call.ROAR, 1);
        if (t == OFF - 19) {
            dragon.gaze(null);
            dragon.act(Act.CROUCH);
        }
        if (t >= OFF) fly(t);
        else turn(spell, t > 40 ? 1.1f : 0);
    }

    private void turn(Vec3 to, float by) {
        float want = (float) Math.toDegrees(Math.atan2(-(to.x - at.x), to.z - at.z)), off = Mth.wrapDegrees(want - yaw);
        yaw += Mth.clamp(off * 0.06f, -by, by);
        dragon.setYRot(yaw);
        dragon.setYBodyRot(yaw);
        dragon.setYHeadRot(yaw);
    }

    /** Up steeply at first, then round over the city in a wide turn, close by those in the sky, and off over the clouds. */
    private void fly(int t) {
        if (t == OFF) {
            dragon.act(Act.LEAP);
            dragon.setNoGravity(true);
            dragon.noPhysics = true;
            dragon.sound(ModSounds.DRAGON_WINGS, 3, 0.8f);
            going = Vec3.directionFromRotation(0, yaw).scale(0.25).add(0, wounded ? 0.45 : 0.85, 0);
        }
        int k = t - OFF;
        double out = Math.hypot(at.x - middle.x, at.z - middle.z);
        Vec3 want;
        if (t < AWAY) {
            // the turn: along the circle, drawn in or out to its breadth
            double a = Math.atan2(at.z - middle.z, at.x - middle.x), wide = Mth.lerp(Mth.clamp(k / 150.0, 0, 1), 60, 34);
            Vec3 along = new Vec3(-Math.sin(a), 0, Math.cos(a)), in = new Vec3(-Math.cos(a), 0, -Math.sin(a));
            double high = LabyrinthEnd.SKY + (wounded ? -8 : 6), speed = Mth.lerp(Mth.clamp(k / 60.0, 0, 1), 0.35, wounded ? 0.75 : 0.95);
            want = along.scale(speed).add(in.scale(Mth.clamp((out - wide) * 0.03, -0.6, 0.6))).add(0, Mth.clamp((high - at.y) * 0.03, -0.25, wounded ? 0.55 : 0.9), 0);
        } else {
            Vec3 ahead = Vec3.directionFromRotation(0, yaw);
            want = ahead.scale(wounded ? 0.95 : 1.35).add(0, wounded ? 0.12 : 0.32, 0);
        }
        // it is heavy, and only slowly goes another way
        going = going.add(want.subtract(going).scale(k < 30 ? 0.03 : 0.055));
        double sag = wounded ? Mth.sin(k * 0.09f) * 0.16 : Mth.sin(k * 0.12f) * 0.05;
        at = at.add(going).add(0, sag, 0);
        if (going.horizontalDistance() > 0.08) {
            float to = (float) Math.toDegrees(Math.atan2(-going.x, going.z));
            yaw += Mth.clamp(Mth.wrapDegrees(to - yaw) * 0.12f, -4, 4);
        }
        if (k == 46) dragon.act(Act.GLIDE);
        if (k % 26 == 0 && k < 200) dragon.sound(ModSounds.DRAGON_WINGS, 2.4f, 0.85f);
        if (t == AWAY - 40) dragon.voice.say(wounded ? DragonVoice.Call.GROWL : DragonVoice.Call.ROAR, 0.9f);
        place();
    }

    /** Fast asleep, turning a little, up and away with the cloud under it. */
    private void carried(int t) {
        if (t < LabyrinthEnd.FALL + 60) return;
        int k = t - LabyrinthEnd.FALL - 60;
        if (k == 0) {
            dragon.setNoGravity(true);
            dragon.noPhysics = true;
            dragon.act(Act.SLEEP);
        }
        Vec3 off = at.subtract(middle).multiply(1, 0, 1);
        // sideways it goes in to the middle, where the vault opens first
        Vec3 want = off.scale(-0.004).add(0, Mth.clamp((LabyrinthEnd.SKY - 4 - at.y) * 0.02, 0.02, 0.62), 0);
        going = going.add(want.subtract(going).scale(0.02));
        at = at.add(going).add(0, Mth.sin(k * 0.05f) * 0.02, 0);
        yaw += 0.12f;
        if (t % 100 == 0) dragon.sound(ModSounds.DRAGON_BREATH, 2, 0.85f);
        place();
    }

    private void place() {
        dragon.setDeltaMovement(Vec3.ZERO);
        dragon.setPos(at);
        dragon.setYRot(yaw);
        dragon.setYBodyRot(yaw);
        dragon.setYHeadRot(yaw);
        dragon.setOnGround(false);
        dragon.hasImpulse = true;
    }
}
