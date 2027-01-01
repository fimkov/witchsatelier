package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.ElementLook;
import com.fimkov.witchsatelier.spell.WaterDragon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The dragon of a {@link WaterDragon} spell, from the clouds opening to their closing. It stands at the place it will strike
 * and moves with whoever it was aimed at until it rears; where its body is comes from {@link WaterDragonPath}, alike on the
 * server and on every client.
 */
public class WaterDragonEntity extends Entity {
    private static final EntityDataAccessor<Long> BORN = SynchedEntityData.defineId(WaterDragonEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<BlockPos> HOME = SynchedEntityData.defineId(WaterDragonEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Float> TOP = SynchedEntityData.defineId(WaterDragonEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LOW = SynchedEntityData.defineId(WaterDragonEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LENGTH = SynchedEntityData.defineId(WaterDragonEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> SEED = SynchedEntityData.defineId(WaterDragonEntity.class, EntityDataSerializers.INT);

    private WaterDragonPath path;
    /** Ticks since it was called; on a client its own clock, drawn gently after the server's. */
    private double age, ageWas;
    private boolean told;

    /** What the client keeps of it to draw it by. */
    public Object look;

    private UUID caster;
    private double power;
    private LivingEntity prey;
    private final Set<Integer> struck = new HashSet<>();

    public WaterDragonEntity(EntityType<? extends WaterDragonEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
    }

    /** {@code top}, {@code low}: heights of the clouds and of its round over the place; {@code prey}: whom it follows, or null. */
    public void call(Vec3 at, double top, double low, double length, UUID caster, double power, LivingEntity prey) {
        setPos(at);
        setOldPosAndRot();
        this.caster = caster;
        this.power = power;
        this.prey = prey;
        entityData.set(BORN, level().getGameTime());
        entityData.set(HOME, BlockPos.containing(at));
        entityData.set(TOP, (float) top);
        entityData.set(LOW, (float) low);
        entityData.set(LENGTH, (float) length);
        entityData.set(SEED, random.nextInt(2048));
    }

    /** Its way, or null on a client that has not been told of it yet. */
    public WaterDragonPath path() {
        if (path == null && entityData.get(LENGTH) > 0) path = new WaterDragonPath(entityData.get(TOP), entityData.get(LOW), entityData.get(LENGTH), entityData.get(SEED));
        return path;
    }

    /** The middle of the block it was called down on: its way is measured from there. */
    public Vec3 home() {
        return Vec3.atBottomCenterOf(entityData.get(HOME));
    }

    public double age(float partial) {
        return Mth.lerp(partial, ageWas, age);
    }

    /** A place along its way in the world. */
    public Vec3 place(double s, Vec3 now) {
        WaterDragonPath p = path();
        Vec3 home = home();
        return home.add(p.at(s)).add(now.subtract(home).scale(p.follows(s)));
    }

    public Vec3 head() {
        return place(path().head(age), position());
    }

    @Override
    public void tick() {
        super.tick();
        WaterDragonPath p = path();
        if (p == null) return;
        ageWas = age;
        double by = level().getGameTime() - entityData.get(BORN);
        if (!level().isClientSide) age = by;
        else if (!told || Math.abs(by - age) > 20) {
            told = true;
            ageWas = age = by;
        } else age += 1 + Mth.clamp((by - age - 1) * 0.1, -0.5, 0.5);
        if (level() instanceof ServerLevel level) {
            if (age >= p.end()) { discard(); return; }
            if (age < p.rear) follow();
            voice(level, p, (int) age);
            int since = (int) age - p.strike;
            if (since >= 0 && since <= WaterDragon.WAVE_TICKS) WaterDragon.wave(level, position(), caster, power, since, struck);
        } else sheds(p);
    }

    /** Keeps over whoever it was aimed at, as far as it can turn. */
    private void follow() {
        if (prey == null || !prey.isAlive() || prey.level() != level()) return;
        Vec3 to = WaterDragon.ground(level(), prey.position().add(0, 0.5, 0), 24);
        if (to == null || to.distanceTo(home()) > 24) return;
        Vec3 by = to.subtract(position()).scale(0.12);
        setPos(position().add(by.length() > 0.45 ? by.normalize().scale(0.45) : by));
    }

    private void voice(ServerLevel level, WaterDragonPath p, int t) {
        if (t == 1) {
            sound(level, home().add(0, p.top * 0.4, 0), SoundEvents.LIGHTNING_BOLT_THUNDER, 5, 0.5f);
            sound(level, home().add(0, p.top * 0.3, 0), SoundEvents.TRIDENT_RIPTIDE_3.value(), 5, 0.5f);
        }
        if (t >= WaterDragonPath.OPEN && t < p.strike && (t - WaterDragonPath.OPEN) % 22 == 0) sound(level, head(), ModSounds.WATER_RUSH.get(), 6, 0.55f);
        if (t >= WaterDragonPath.OPEN && t < p.strike && (t - WaterDragonPath.OPEN) % 15 == 6) sound(level, head(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 3.5f, 0.5f + random.nextFloat() * 0.15f);
        if (t == WaterDragonPath.OPEN + 14) sound(level, head(), ModSounds.DRAGON_ROAR_DEEP.get(), 9, 0.6f);
        if (t == p.rear - 6) {
            sound(level, head(), ModSounds.DRAGON_ROAR_DEEP.get(), 7, 0.75f);
            sound(level, head(), SoundEvents.TRIDENT_RIPTIDE_2.value(), 5, 0.55f);
        }
        if (t == p.strike) {
            sound(level, position(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 7, 0.5f);
            sound(level, position(), SoundEvents.GENERIC_SPLASH, 6, 0.5f);
            sound(level, position(), SoundEvents.LIGHTNING_BOLT_IMPACT, 3, 0.5f);
            sound(level, position(), ModSounds.WATER_RUSH.get(), 6, 0.7f);
        }
        if (t > p.strike + 8 && t < p.strike + 90 && t % 20 == 0) sound(level, position(), SoundEvents.WEATHER_RAIN, 1.2f * (1 - (t - p.strike) / 110f), 0.8f);
    }

    private void sound(ServerLevel level, Vec3 at, SoundEvent what, float loud, float pitch) {
        level.playSound(null, at.x, at.y, at.z, Holder.direct(what), SoundSource.PLAYERS, loud, pitch);
    }

    /** Drops and spray it throws off, where a client sees it. */
    private void sheds(WaterDragonPath p) {
        double head = p.head(age), since = age - p.strike;
        if (since < 0 && head > 4) {
            for (int i = 0; i < 5; i++) {
                double s = head - random.nextDouble() * Math.min(head, p.length * 0.8);
                Vec3 at = place(s, position()), v = p.along(s).scale(0.35);
                level().addAlwaysVisibleParticle(ElementLook.droplet(), true, at.x + random.nextGaussian() * 1.6, at.y - 1 + random.nextGaussian(), at.z + random.nextGaussian() * 1.6,
                        v.x + random.nextGaussian() * 0.06, v.y * 0.5 - 0.05, v.z + random.nextGaussian() * 0.06);
            }
        }
        if (since >= 0 && since < 30) {
            double r = WaterDragon.front(since);
            for (int i = 0; i < 26; i++) {
                double a = random.nextDouble() * Math.PI * 2, out = 0.1 + random.nextDouble() * 0.3;
                Vec3 at = position().add(Math.cos(a) * r, 0.3, Math.sin(a) * r);
                level().addAlwaysVisibleParticle(ElementLook.droplet(), true, at.x, at.y, at.z, Math.cos(a) * out, 0.25 + random.nextDouble() * 0.35, Math.sin(a) * out);
                if (i % 3 == 0) level().addAlwaysVisibleParticle(Drawn.splash(), true, at.x, at.y, at.z, 0, 0.1, 0);
            }
            // the rest of it comes down where the head went in
            for (int i = 0; i < 10; i++) {
                double a = random.nextDouble() * Math.PI * 2, out = 0.25 + random.nextDouble() * 0.45;
                level().addAlwaysVisibleParticle(ElementLook.droplet(), true, getX(), getY() + 0.6, getZ(), Math.cos(a) * out, 0.45 + random.nextDouble() * 0.7, Math.sin(a) * out);
            }
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(BORN, 0L).define(HOME, BlockPos.ZERO).define(TOP, 0f).define(LOW, 0f).define(LENGTH, 0f).define(SEED, 0);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 320 * 320;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }
}
