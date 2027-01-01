package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The ferry of Kalhn: a broad boat with two bows that goes to and fro between the landing before the gate and a pier on the
 * other shore, for the witches who do not fly. A witch of the town sees to it: at the gangway they look whether everybody
 * who goes over to the town wears a pointed hat, then they walk aft and row. Whoever has none is shown a picture of one and
 * the boat stays where it is; back to the shore anyone may come. The bell of a pier calls the boat from the other side.
 *
 * <p>Where the boat is follows from the time since it cast off alone, on both sides, so that it glides. It has its places
 * and its way in its own terms: +z to the far shore, -x to the piers.
 */
public class FerryEntity extends Entity {
    /** How high the deck is over the keel, half the length and half the width of the hull. */
    public static final double DECK = 1.5, LONG = 7.5, WIDE = 3.5;
    /** From casting off until the boat moves, until it is at its pace, and until it lies still again at the end. */
    static final int LOOSE = 34, QUICKEN = 60, SLOW = 90, WALK = 44;
    static final double PACE = 0.26;
    /** The seats: x, z and the way one faces, in the terms of the boat. */
    public static final double[][] SEATS = {{2, -3, 90}, {2, -2, 90}, {2, 2, 90}, {2, 3, 90}, {-2, -3, -90}, {-2, 3, -90}};

    private static final EntityDataAccessor<Integer> FACING = SynchedEntityData.defineId(FerryEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> RUN = SynchedEntityData.defineId(FerryEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> HOME = SynchedEntityData.defineId(FerryEntity.class, EntityDataSerializers.BLOCK_POS);
    /** Whether it lies at the far shore, or came from there. */
    private static final EntityDataAccessor<Boolean> AWAY = SynchedEntityData.defineId(FerryEntity.class, EntityDataSerializers.BOOLEAN);
    /** The time of the world at which it cast off, or -1. */
    private static final EntityDataAccessor<Long> START = SynchedEntityData.defineId(FerryEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> CREW = SynchedEntityData.defineId(FerryEntity.class, EntityDataSerializers.INT);
    @SuppressWarnings("unchecked")
    private static final EntityDataAccessor<Integer>[] TAKEN = new EntityDataAccessor[SEATS.length];
    /** Since when one of the town walks from the gangway to that seat, or below 0 from there to the gangway; 0 while they sit. */
    @SuppressWarnings("unchecked")
    private static final EntityDataAccessor<Long>[] WALKS = new EntityDataAccessor[SEATS.length];

    static {
        for (int i = 0; i < TAKEN.length; i++) TAKEN[i] = SynchedEntityData.defineId(FerryEntity.class, EntityDataSerializers.INT);
        for (int i = 0; i < WALKS.length; i++) WALKS[i] = SynchedEntityData.defineId(FerryEntity.class, EntityDataSerializers.LONG);
    }

    private BlockPos homeBell, farBell, tower, landing;
    private int called, turned, again, waited, asked, missing, held, seed = 1;
    /** Who came over and has not left the boat yet: they are neither asked for a hat nor taken straight back. */
    private final java.util.Set<java.util.UUID> arrived = new java.util.HashSet<>();
    /** On the client the time since casting off, which runs evenly though the clock of the world may leap. */
    private double clock = -1;

    public FerryEntity(EntityType<? extends FerryEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        blocksBuilding = true;
    }

    /** Puts a boat on its line: {@code home} is the water under its middle at the town. */
    public static FerryEntity launch(ServerLevel l, BlockPos home, Direction toShore, int run, BlockPos homeBell, BlockPos farBell, BlockPos tower, BlockPos landing) {
        FerryEntity f = ModEntities.FERRY.get().create(l);
        f.entityData.set(FACING, toShore.get2DDataValue());
        f.entityData.set(RUN, run);
        f.entityData.set(HOME, home);
        f.homeBell = homeBell;
        f.farBell = farBell;
        f.tower = tower;
        f.landing = landing;
        f.setYRot(toShore.toYRot());
        f.place(f.course(-1));
        l.addFreshEntity(f);
        f.hire();
        return f;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(FACING, 0);
        b.define(RUN, 0);
        b.define(HOME, BlockPos.ZERO);
        b.define(AWAY, false);
        b.define(START, -1L);
        b.define(CREW, -1);
        for (var t : TAKEN) b.define(t, -1);
        for (var t : WALKS) b.define(t, 0L);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (FACING.equals(key)) { setYRot(facing().toYRot()); setBoundingBox(makeBoundingBox()); }
        if (START.equals(key)) clock = -1;
    }

    // ------------------------------------------------------------------------------------------------ to be found

    /**
     * The boats there are, on both sides. The game looks for what stands about by the sixteen blocks its middle is in, and no
     * further than two blocks round about: of so long a boat it would miss either end whenever a border runs through it, and
     * whoever walked there would fall through the deck.
     */
    private static final java.util.concurrent.CopyOnWriteArrayList<FerryEntity> AFLOAT = new java.util.concurrent.CopyOnWriteArrayList<>();
    private boolean listed;

    /** The boats that reach into that box. */
    public static List<FerryEntity> at(Level level, AABB box) {
        if (AFLOAT.isEmpty()) return List.of();
        List<FerryEntity> out = List.of();
        for (FerryEntity f : AFLOAT) if (f.level() == level && !f.isRemoved() && f.getBoundingBox().intersects(box)) {
            if (out.isEmpty()) out = new java.util.ArrayList<>(2);
            out.add(f);
        }
        return out;
    }

    private void list() {
        if (listed) return;
        listed = true;
        // those of a world that has been left are gone as well
        AFLOAT.removeIf(f -> f.isRemoved() || f.level().isClientSide == level().isClientSide && (level().isClientSide ? f.level() != level() : f.getServer() != getServer()));
        AFLOAT.add(this);
    }

    // ------------------------------------------------------------------------------------------------ its way

    public Direction facing() { return Direction.from2DDataValue(entityData.get(FACING)); }

    public boolean away() { return entityData.get(AWAY); }

    public boolean underway() { return entityData.get(START) >= 0; }

    /** 1 toward the shore, -1 toward the town: where it goes, or went last. */
    public int heading() { return underway() == away() ? -1 : 1; }

    /** Ticks since it cast off, -1 at a pier. */
    public double clock(float partial) {
        if (!underway()) return -1;
        return level().isClientSide && clock >= 0 ? clock - 1 + partial : level().getGameTime() - entityData.get(START);
    }

    /** How long a passage takes. */
    public double passage() { return LOOSE + entityData.get(RUN) / PACE + (QUICKEN + SLOW) / 2.0; }

    /** How far along it is after so many ticks. */
    private double along(double t) {
        double run = entityData.get(RUN), cruise = run / PACE - (QUICKEN + SLOW) / 2.0;
        t -= LOOSE;
        if (t <= 0) return 0;
        if (t < QUICKEN) return PACE * t * t / (2 * QUICKEN);
        double d = PACE * QUICKEN / 2.0;
        t -= QUICKEN;
        if (t < cruise) return d + PACE * t;
        d += PACE * cruise;
        t = Math.min(t - cruise, SLOW);
        return Math.min(run, d + PACE * (t - t * t / (2 * SLOW)));
    }

    private static double soft(double t) { t = Mth.clamp(t, 0, 1); return t * t * (3 - 2 * t); }

    /** Where the keel is at that time; at a pier for -1. */
    private Vec3 course(double t) {
        double run = entityData.get(RUN), s = t < 0 ? 0 : along(t), z = away() ? run - s : s;
        // it sheers off from the pier, and comes alongside again
        double off = 0.06 + 1.7 * soft(s / 11) * soft((run - s) / 14);
        return world(Vec3.atBottomCenterOf(entityData.get(HOME)), off, 0, z);
    }

    /** Whether it goes to that pier. */
    boolean serves(BlockPos pier) { return farBell != null && farBell.closerThan(pier, 6); }

    /** From the terms of the boat into the world. */
    public Vec3 world(Vec3 at, double x, double y, double z) {
        double a = facing().toYRot() * Mth.DEG_TO_RAD, c = Math.round(Math.cos(a)), s = Math.round(Math.sin(a));
        return new Vec3(at.x + x * c - z * s, at.y + y, at.z + x * s + z * c);
    }

    public Vec3 local(Vec3 w) {
        double a = facing().toYRot() * Mth.DEG_TO_RAD, c = Math.round(Math.cos(a)), s = Math.round(Math.sin(a)), x = w.x - getX(), z = w.z - getZ();
        return new Vec3(x * c + z * s, w.y - getY(), z * c - x * s);
    }

    private void place(Vec3 p) { setPos(p.x, p.y, p.z); }

    @Override
    protected AABB makeBoundingBox() {
        boolean turned = facing().getAxis() == Direction.Axis.X;
        double x = turned ? LONG : WIDE, z = turned ? WIDE : LONG;
        return new AABB(getX() - x, getY(), getZ() - z, getX() + x, getY() + DECK, getZ() + z);
    }

    // ------------------------------------------------------------------------------------------------ the one who rows

    public TownWitchEntity ferryman() {
        // others of the town may be on it to go over: they have a home there
        for (Entity e : getPassengers()) if (e instanceof TownWitchEntity w && w.isAlive() && (level().isClientSide ? w.getId() == entityData.get(CREW) : w.home() == null)) return w;
        return null;
    }

    /** A witch of the town who can row. */
    private void hire() {
        TownWitchEntity w = ModEntities.TOWN_WITCH.get().create(level());
        do seed++; while (TownLook.of(seed, TownLook.GROWN, 0).old());
        w.setLook(seed, TownLook.GROWN, 0);
        w.town(tower, landing);
        w.moveTo(getX(), getY() + DECK, getZ(), 0, 0);
        level().addFreshEntity(w);
        w.startRiding(this, true);
    }

    /** Where they stand after so many ticks: at the gangway, or aft on the side of the oar. */
    private Vec3 post(double t) {
        double end = passage(), k = t < 0 ? 0 : Math.min(soft(t / WALK), soft((end - t) / WALK));
        int d = heading();
        // round the bench, through the middle
        double z = Mth.lerp(k, 2.05, -5.0 * d), x = Mth.lerp(k, -1.45, -1.13 * d) + 1.1 * Math.sin(k * Math.PI);
        return new Vec3(x, DECK, z);
    }

    /** Whether they stand aft with the oar in their hands, and how long. */
    public float rowing(float partial) {
        double t = clock(partial);
        return t < WALK - 2 || t > passage() - WALK - 6 ? -1 : (float) (t - WALK + 2);
    }

    /** One stroke of the oar, in ticks. */
    public static final float STROKE = 44;

    private void man(TownWitchEntity w) {
        double t = clock(1);
        Vec3 a = post(Math.max(0, t - 1)), b = post(t);
        double dx = b.x - a.x, dz = b.z - a.z, go = underway() ? Math.hypot(dx, dz) : 0;
        float yaw = underway() ? go > 0.01 ? (float) Math.toDegrees(Math.atan2(-dx, dz)) : heading() > 0 ? 0 : 180 : 90;
        yaw += facing().toYRot();
        if (!underway()) {
            // toward whoever is by, the pier otherwise
            Player p = level().getNearestPlayer(w.getX(), w.getY(), w.getZ(), 6, false);
            if (p != null) yaw = (float) Math.toDegrees(Math.atan2(w.getX() - p.getX(), p.getZ() - w.getZ()));
        }
        float off = Mth.degreesDifference(w.yBodyRot, yaw);
        // it starts and ends softly
        yaw = w.yBodyRot + Mth.clamp(off * 0.22f, -12, 12);
        w.setYRot(yaw);
        w.yBodyRot = yaw;
        if (level().isClientSide) w.walkAnimation.update((float) Math.min(1, go * 7), 0.4f);
        else if (underway() && !w.getLookControl().isLookingAtTarget()) w.setYHeadRot(yaw);
    }

    // ------------------------------------------------------------------------------------------------ who may come

    /** Whether somebody may go over to the town: a witch is known by the pointed hat, and one who has killed there is not wanted. */
    public static boolean welcome(Player p) { return hatted(p) && !TownAlarm.shuns(p); }

    public static boolean hatted(LivingEntity p) {
        return p.getItemBySlot(EquipmentSlot.HEAD).is(com.fimkov.witchsatelier.item.attire.WitchAttire.POINTED_HATS);
    }

    /** Whether somebody stands on the deck or sits on a bench. */
    public boolean aboard(Entity e) {
        if (e.getVehicle() == this) return true;
        if (e.isSpectator() || e.isPassenger()) return false;
        Vec3 p = local(e.position());
        return Math.abs(p.x) < 3.1 && Math.abs(p.z) < 6.6 && p.y > DECK - 0.4 && p.y < DECK + 1.6;
    }

    private List<Player> guests() { return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(0.5, 2, 0.5), this::aboard); }

    /** The one at the gangway turns down whoever has no hat, and whoever the town shuns. */
    private void refuse(TownWitchEntity w, Player p) {
        w.getLookControl().setLookAt(p, 30, 30);
        if (w.act() == TownWitchEntity.ASK || w.act() == TownWitchEntity.REFUSE || p.getId() == turned && w.tickCount < again) return;
        turned = p.getId();
        again = w.tickCount + 190;
        if (TownAlarm.shuns(p)) { w.refuse(p); return; }
        w.act(TownWitchEntity.ASK, 96);
        ItemStack s = p.getItemBySlot(EquipmentSlot.HEAD);
        TownSpeech.say(w, s.is(ModItems.BRIMHAT_HAT.get()) || s.is(ModItems.IGUIN_HAT.get()) ? "ferry_brim" : "ferry_hat");
    }

    /** Somebody speaks to the one who rows. */
    void spoken(TownWitchEntity w, Player p) {
        if (underway() || w != ferryman()) return;
        if (away() && !welcome(p)) refuse(w, p);
        else if (aboard(p)) { arrived.remove(p.getUUID()); waited = Math.max(waited, 40); }
        else { w.getLookControl().setLookAt(p, 30, 30); if (w.act() != TownWitchEntity.BECKON) TownSpeech.say(w, away() ? "ferry_welcome" : "ferry_board"); w.act(TownWitchEntity.BECKON, 44); }
    }

    /** Casts off for the other side. */
    public void castOff() {
        if (underway()) return;
        waited = 0;
        entityData.set(START, level().getGameTime());
        playSound(SoundEvents.BELL_BLOCK, 0.9f, 1.25f);
        TownWitchEntity w = ferryman();
        if (w != null) { w.act(TownWitchEntity.IDLE, 0); TownSpeech.say(w, "ferry_off"); }
    }

    /** Puts it at the other pier at once. */
    public void jump() {
        entityData.set(AWAY, !away());
        entityData.set(START, -1L);
        place(course(-1));
    }

    private static final int[] AT_REST = {TownWitchEntity.SKY, TownWitchEntity.OWN, TownWitchEntity.YAWN, TownWitchEntity.DRINK, TownWitchEntity.PONDER, TownWitchEntity.STRETCH, TownWitchEntity.RUB, TownWitchEntity.DUST, TownWitchEntity.ROCK};

    private void moored() {
        TownWitchEntity w = ferryman();
        if (w == null) {
            // another one takes over the next morning
            if (++missing > 200 && TownWitchEntity.clock(level()) < 1500 && level().getNearestPlayer(this, 24) == null) { missing = 0; hire(); }
            return;
        }
        if (tickCount % 5 != 0) return;
        List<Player> on = new java.util.ArrayList<>(guests());
        if (!arrived.isEmpty()) {
            arrived.removeIf(id -> on.stream().noneMatch(p -> p.getUUID().equals(id)));
            on.removeIf(p -> arrived.contains(p.getUUID()));
        }
        if (on.isEmpty()) waited = 0;
        int came = 0, come = 0;
        for (TownWitchEntity e : level().getEntitiesOfClass(TownWitchEntity.class, getBoundingBox().inflate(10, 5, 10), e -> e.isAlive() && e.pier() != null))
            if (e.getVehicle() == this && !(away() && walks(e))) came++; else come++;
        // those who come to live here get on and off in peace
        held = came + come > 0 ? held + 5 : 0;
        boolean hold = away() ? come > 0 : came > 0;
        Player bad = null;
        if (away()) for (Player p : on) if (!welcome(p)) bad = p;
        if (bad != null) { waited = 0; refuse(w, bad); return; }
        if (hold && held < 900) { waited = 0; if (w.act() == TownWitchEntity.IDLE && held % 120 == 5) w.act(away() ? TownWitchEntity.BECKON : TownWitchEntity.GIVE, 44); return; }
        if (away() && came > 0) { held = 0; castOff(); return; }
        if (!on.isEmpty()) {
            if (waited == 0) { w.getLookControl().setLookAt(on.get(0), 30, 30); w.act(TownWitchEntity.TIP, 40); if (w.tickCount > called) TownSpeech.say(w, away() ? "ferry_welcome" : "ferry_board"); }
            waited += 5;
            if (waited >= 65) castOff();
            return;
        }
        waited = 0;
        if (arrived.isEmpty() && rung(away() ? homeBell : farBell)) { castOff(); return; }
        // whoever comes to the gangway is asked aboard, or told what is wanting
        Player p = level().getNearestPlayer(getX(), getY() + DECK, getZ(), 7, false);
        if (asked > 0) asked -= 5;
        if (p != null && !p.isSpectator()) {
            Vec3 at = local(p.position());
            if (at.x < -2.5 && Math.abs(at.z) < 4) {
                w.getLookControl().setLookAt(p, 30, 30);
                if (asked <= 0 && w.act() == TownWitchEntity.IDLE) {
                    asked = 260;
                    if (away() && !welcome(p)) refuse(w, p);
                    else { w.act(TownWitchEntity.BECKON, 44); TownSpeech.say(w, away() ? "ferry_welcome" : "ferry_board"); called = w.tickCount + 120; }
                }
                return;
            }
        }
        if (w.act() == TownWitchEntity.IDLE && random.nextInt(40) == 0) w.act(AT_REST[random.nextInt(AT_REST.length)], 60);
    }

    private boolean rung(BlockPos bell) {
        return bell != null && level().isLoaded(bell) && level().getBlockEntity(bell) instanceof BellBlockEntity b && b.shaking;
    }

    // ------------------------------------------------------------------------------------------------ under way

    @Override
    public void tick() {
        super.tick();
        list();
        if (level().isClientSide && underway()) {
            double real = level().getGameTime() - entityData.get(START);
            clock = clock < 0 || Math.abs(real - clock) > 30 ? real : Math.max(clock, clock + 1 + Mth.clamp((real - clock - 1) * 0.06, -0.4, 0.4));
            clock = Math.min(clock, passage());
        }
        Vec3 from = position();
        place(course(clock(1)));
        Vec3 by = position().subtract(from);
        TownWitchEntity w = ferryman();
        if (w != null) man(w);
        for (Entity e : getPassengers()) if (e != w && e instanceof TownWitchEntity t) usher(t);
        if (level().isClientSide) { if (underway()) wake(by); return; }
        entityData.set(CREW, w == null ? -1 : w.getId());
        if (tickCount % 20 == 0) for (var t : TAKEN) {
            int id = entityData.get(t);
            if (id >= 0 && (level().getEntity(id) == null || level().getEntity(id).getVehicle() != this)) entityData.set(t, -1);
        }
        // the seats are not saved
        if (tickCount % 20 == 1) for (Entity e : getPassengers()) if (e != w && seatOf(e) < 0)
            for (int i = TAKEN.length - 1; i >= 0; i--) if (entityData.get(TAKEN[i]) < 0) { entityData.set(TAKEN[i], e.getId()); break; }
        if (!underway()) { moored(); return; }
        // players carry themselves along, on their own side
        if (by.lengthSqr() > 0) for (Entity e : level().getEntities(this, getBoundingBox().inflate(0, 1.5, 0), q -> !(q instanceof Player) && !q.isPassenger() && !q.noPhysics && !(q instanceof FerryEntity))) e.move(MoverType.SHULKER_BOX, by);
        float t = rowing(1);
        if (t >= 0 && (int) t % (int) STROKE == 6) playSound(SoundEvents.BOAT_PADDLE_WATER, 0.7f, 0.8f + random.nextFloat() * 0.2f);
        if (w != null && (int) clock(1) == (int) (passage() * 0.45) && !guests().isEmpty()) TownSpeech.say(w, "ferry_row");
        if (clock(1) >= passage()) {
            entityData.set(AWAY, !away());
            entityData.set(START, -1L);
            place(course(-1));
            asked = 300;
            called = 0;
            arrived.clear();
            for (Player p : guests()) arrived.add(p.getUUID());
            level().playSound(null, getX(), getY() + 1, getZ(), SoundEvents.WOOD_HIT, SoundSource.NEUTRAL, 0.8f, 0.7f);
            if (w != null) { w.act(TownWitchEntity.GIVE, 44); TownSpeech.say(w, away() ? "ferry_shore" : "ferry_kalhn"); }
        }
    }

    /** Foam along the bows and behind the stern. */
    private void wake(Vec3 by) {
        double v = by.horizontalDistance();
        if (v < 0.03) return;
        int d = heading();
        for (int i = 0; i < 6; i++) if (random.nextDouble() < v * 3.6) {
            double z = 7.1 - random.nextDouble() * 4.6, half = z > 5.5 ? 1.7 : z > 4.5 ? 2.6 : 3.55, s = random.nextBoolean() ? 1 : -1;
            Vec3 p = world(position(), s * half, 0.93, z * d), out = world(Vec3.ZERO, s * 0.07, 0.05, -0.02 * d);
            level().addParticle(ParticleTypes.SPLASH, p.x, p.y, p.z, out.x, out.y, out.z);
            // and the wave the bow throws aside
            if (z > 4.5) level().addParticle(ParticleTypes.FISHING, p.x, p.y, p.z, out.x * 0.7, 0, out.z * 0.7);
        }
        for (int i = 0; i < 3; i++) if (random.nextDouble() < v * 3.6) {
            Vec3 p = world(position(), random.nextGaussian() * 1.1, 0.9, -7.6 * d);
            level().addParticle(ParticleTypes.FISHING, p.x, p.y, p.z, random.nextGaussian() * 0.02, 0, random.nextGaussian() * 0.02);
        }
    }

    // ------------------------------------------------------------------------------------------------ on board

    /** The nearest seat along this look, or -1. */
    private int seat(Vec3 eye, Vec3 look) {
        int best = -1;
        double least = 0.62;
        for (int i = 0; i < SEATS.length; i++) {
            if (entityData.get(TAKEN[i]) >= 0) continue;
            Vec3 at = world(position(), SEATS[i][0], DECK + 0.45, SEATS[i][1]), to = at.subtract(eye);
            double k = to.dot(look);
            if (k < 0 || k > 4.5) continue;
            double off = to.subtract(look.scale(k)).length();
            if (off < least) { least = off; best = i; }
        }
        return best;
    }

    @Override
    public InteractionResult interact(Player p, InteractionHand hand) {
        if (p.isSecondaryUseActive() || p.isPassenger()) return InteractionResult.PASS;
        int s = seat(p.getEyePosition(), p.getViewVector(1));
        if (s < 0) return InteractionResult.PASS;
        if (!level().isClientSide) sit(p, s);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    public void sit(Entity e, int seat) {
        entityData.set(TAKEN[seat], e.getId());
        e.setYRot((float) SEATS[seat][2] + facing().toYRot());
        if (!e.startRiding(this)) entityData.set(TAKEN[seat], -1);
    }

    /** Lets one of the town come aboard to the next free seat, on foot from the gangway or sitting at once. */
    void seat(Entity e, boolean walk) {
        // the bench on the side of the water first: by the gangway stands the one who rows
        for (int i : new int[]{3, 0, 2, 1, 5, 4}) if (entityData.get(TAKEN[i]) < 0) {
            sit(e, i);
            entityData.set(WALKS[i], walk && e.getVehicle() == this ? level().getGameTime() : 0L);
            return;
        }
    }

    /** They get up and go to the gangway; true once they are there. */
    boolean leave(Entity e) {
        int s = seatOf(e);
        if (s < 0) return true;
        long t = entityData.get(WALKS[s]);
        if (t >= 0) entityData.set(WALKS[s], -level().getGameTime());
        return t < 0 && walked(s, 1) <= 0.05;
    }

    /** Whether they are on their feet between the gangway and the seat. */
    public boolean walks(Entity e) {
        int s = seatOf(e);
        return s >= 0 && (entityData.get(WALKS[s]) < 0 || entityData.get(WALKS[s]) > 0 && walked(s, 1) < length(s));
    }

    private static final double[][] GANGWAY = {{-4.4, DECK + 0.5, 0}, {-3.3, DECK, 0}, {-0.1, DECK, 0}};
    private static final double STEP = 0.11;

    private static double length(int s) { return 1.21 + 3.2 + Math.abs(SEATS[s][1]) + 1.2; }

    /** How far from the gangway they are on their way. */
    private double walked(int s, float partial) {
        long t = entityData.get(WALKS[s]);
        double d = (level().getGameTime() - Math.abs(t) + partial - 1) * STEP;
        return Mth.clamp(t < 0 ? length(s) - d : d, 0, length(s));
    }

    private Vec3 aisle(int s, double d) {
        double z = SEATS[s][1], x = Math.signum(SEATS[s][0]) * 1.2;
        double[][] way = {GANGWAY[0], GANGWAY[1], GANGWAY[2], {-0.1, DECK, z}, {x, DECK, z}};
        for (int i = 1; i < way.length; i++) {
            double[] a = way[i - 1], b = way[i];
            double n = Math.sqrt((b[0] - a[0]) * (b[0] - a[0]) + (b[1] - a[1]) * (b[1] - a[1]) + (b[2] - a[2]) * (b[2] - a[2]));
            if (d <= n || i == way.length - 1) { double k = Math.min(1, d / n); return new Vec3(Mth.lerp(k, a[0], b[0]), Mth.lerp(k, a[1], b[1]), Mth.lerp(k, a[2], b[2])); }
            d -= n;
        }
        return Vec3.ZERO;
    }

    /** Turns those on the way to their seat, or off it, where they go, and the others where they sit. */
    private void usher(TownWitchEntity e) {
        int s = seatOf(e);
        if (s < 0) return;
        float yaw = (float) SEATS[s][2];
        boolean walk = walks(e);
        if (walk) {
            double d = walked(s, 1), by = entityData.get(WALKS[s]) < 0 ? -0.3 : 0.3;
            Vec3 a = aisle(s, Mth.clamp(d, 0.3, length(s) - 0.3)), b = aisle(s, Mth.clamp(d, 0.3, length(s) - 0.3) + by);
            yaw = (float) Math.toDegrees(Math.atan2(a.x - b.x, b.z - a.z));
        }
        yaw += facing().toYRot();
        yaw = e.yBodyRot + Mth.clamp(Mth.wrapDegrees(yaw - e.yBodyRot) * 0.3f, -18, 18);
        e.setYRot(yaw);
        e.yBodyRot = yaw;
        if (level().isClientSide) e.walkAnimation.update(walk ? 0.55f : 0, 0.4f);
        else if (walk) e.setYHeadRot(yaw);
    }

    int seatOf(Entity e) {
        for (int i = 0; i < TAKEN.length; i++) if (entityData.get(TAKEN[i]) == e.getId()) return i;
        return -1;
    }

    @Override
    protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (!level().isClientSide && e instanceof TownWitchEntity w && w.home() == null) entityData.set(CREW, e.getId());
    }

    @Override
    protected boolean canAddPassenger(Entity e) { return getPassengers().size() <= SEATS.length; }

    @Override
    protected void positionRider(Entity e, MoveFunction to) {
        Vec3 p;
        int s = seatOf(e);
        if (e.getId() == entityData.get(CREW)) p = post(clock(1));
        else if (s >= 0 && e instanceof TownWitchEntity && walks(e)) p = aisle(s, walked(s, 1));
        else if (s >= 0) p = new Vec3(SEATS[s][0] * 0.97, DECK + 0.5 - e.getVehicleAttachmentPoint(this).y, SEATS[s][1]);
        else p = new Vec3(0, DECK, 0);
        p = world(position(), p.x, p.y, p.z);
        to.accept(e, p.x, p.y, p.z);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity e) {
        // whoever has walked to the gangway steps off there
        if (e instanceof TownWitchEntity && !underway() && local(e.position()).x < -3.6) return world(position(), -4.4, DECK + 0.52, 0);
        Vec3 p = local(e.position());
        return world(position(), Mth.clamp(p.x, -1, 1), DECK + 0.02, Mth.clamp(p.z, -5, 5));
    }

    /** Keeps a place between the rails, or lets it out through the gangway while that is open. */
    public Vec3 railed(Vec3 p) {
        boolean open = !underway();
        double z = Mth.clamp(p.z, -5.6, 5.6), wide = Math.abs(z) > 4.5 ? 1.2 : 1.65;
        boolean gate = Math.abs(z) < 1.2;
        return new Vec3(Mth.clamp(p.x, gate ? open ? -99 : -2.4 : -wide, wide), p.y, z);
    }

    // ------------------------------------------------------------------------------------------------ what it is

    @Override
    public boolean canBeCollidedWith() { return true; }

    @Override
    public boolean isPickable() { return true; }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public boolean skipAttackInteraction(Entity by) { return true; }

    @Override
    public boolean hurt(DamageSource s, float amount) { return false; }

    @Override
    public boolean isPushedByFluid() { return false; }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {}

    @Override
    public Vec3 getLightProbePosition(float partial) { return getPosition(partial).add(0, DECK + 1, 0); }

    @Override
    public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(1, 3, 1); }

    private static void put(CompoundTag t, String key, BlockPos p) { if (p != null) t.putLong(key, p.asLong()); }

    private static BlockPos get(CompoundTag t, String key) { return t.contains(key) ? BlockPos.of(t.getLong(key)) : null; }

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {
        t.putInt("Facing", entityData.get(FACING));
        t.putInt("Run", entityData.get(RUN));
        put(t, "Home", entityData.get(HOME));
        t.putBoolean("Away", away());
        t.putLong("Start", entityData.get(START));
        t.putInt("Seed", seed);
        put(t, "HomeBell", homeBell);
        put(t, "FarBell", farBell);
        put(t, "Tower", tower);
        put(t, "Landing", landing);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        entityData.set(FACING, t.getInt("Facing"));
        entityData.set(RUN, t.getInt("Run"));
        if (t.contains("Home")) entityData.set(HOME, get(t, "Home"));
        entityData.set(AWAY, t.getBoolean("Away"));
        entityData.set(START, t.contains("Start") ? t.getLong("Start") : -1L);
        seed = t.getInt("Seed");
        homeBell = get(t, "HomeBell");
        farBell = get(t, "FarBell");
        tower = get(t, "Tower");
        landing = get(t, "Landing");
        setBoundingBox(makeBoundingBox());
    }
}
