package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * One of the people of Kalhn, the witches' town: Nolnoa of the Starry Sword, his grandson Tartah, or anyone else. Each has a
 * bed of their own and a day of their own ({@link Stop}): a trader stands at the stall, a teacher holds a lesson and walks
 * the town with the pupils behind, a parent goes about with a child by the hand, children draw glyphs in their round notebooks and play
 * on the greens ({@link TownGame}), and at dusk all of them go home, open the door and sleep. When someone strikes one of
 * them, the whole neighbourhood answers ({@link TownAlarm}).
 */
public class TownWitchEntity extends PathfinderMob {
    /** What they are doing with their hands and face. */
    public static final int IDLE = 0, WAVE = 1, OWN = 2, TALK = 3, DRAW = 4, WRITE = 5, RAISE = 6, TEACH = 7, READ = 8, SWEEP = 9, SHOW = 10, PONDER = 11, DRINK = 12, STRETCH = 13, YAWN = 14, TIP = 15, LIGHT = 16,
            CHEER = 17, LAUGH = 18, POINT = 19, SKY = 20, TUG = 21, GIVE = 22, CLAP = 23, BECKON = 24, BOARD = 25, COVER = 26, PEER = 27, HUSH = 28, TOUCH = 29, STOOP = 30, SHRUG = 31;
    /** And while somebody attacks the town, or looks as if they might ({@link TownFright}). */
    public static final int HALT = 32, CAST = 33, COWER = 34, STARTLE = 35, RUN = 36, WARY = 37, REFUSE = 38, SIGNAL = 39, RELIEF = 40, PEEP = 41, LASH = 42;
    /** Tells whoever would come over to the town what they lack: a hand at the own hat, a shake of the head. */
    public static final int ASK = 43;
    /** The small things of a day: {@link #SHAKE} and {@link #PATTY} are done by two together. */
    public static final int LISTEN = 44, BOW = 45, KICK = 46, ROCK = 47, DUST = 48, RUB = 49, TWIRL = 50, WHISPER = 51, CALL = 52, TAP = 53, SHOE = 54, SHAKE = 55, PATTY = 56;

    /** Whether what they do is done in fright or in defence of the town. */
    public static boolean alarmed(int act) { return act >= HALT && act <= ASK; }

    /** How they hold themselves. */
    public static final int STAND = 0, SIT = 1, KNEEL = 2, GROUND = 3, DESK = 4;
    /** What they carry on the way. */
    public static final int NOTHING = 0, BASKET = 1, BOOK = 2, CRATE = 3, LOAF = 4, POLE = 5, DOLL = 6, BROOM = 7, JAR = 8;
    /** What there is to do at a place. */
    public static final int BED = 0, SELL = 1, BROWSE = 2, LESSON = 3, STUDY = 4, SKETCH = 5, DOORSTEP = 6, BENCH = 7, ABOUT = 8, PLAY = 9, LAMPS = 10, FOLLOW = 11, COUNTER = 12, WORKBENCH = 13, LOOKOUT = 14;

    /** From when (on their clock, see {@link #clock}), what, where, and which way they face there. */
    public record Stop(int from, int what, BlockPos at, float yaw) {
        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("From", from);
            t.putInt("What", what);
            t.putLong("At", at.asLong());
            t.putFloat("Yaw", yaw);
            return t;
        }

        static Stop load(CompoundTag t) { return new Stop(t.getInt("From"), t.getInt("What"), BlockPos.of(t.getLong("At")), t.getFloat("Yaw")); }
    }

    private static final EntityDataAccessor<Integer> SEED = SynchedEntityData.defineId(TownWitchEntity.class, EntityDataSerializers.INT);
    /** Who they are, their atelier, posture, what they do and what they carry, four bits or more each. */
    private static final EntityDataAccessor<Integer> SELF = SynchedEntityData.defineId(TownWitchEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(TownWitchEntity.class, EntityDataSerializers.INT);
    /** The one whose hand they hold, by id. */
    private static final EntityDataAccessor<Integer> HAND = SynchedEntityData.defineId(TownWitchEntity.class, EntityDataSerializers.INT);

    /** What they play, their number in it and how many there are; where, and since when (-1 while they take their places). */
    private static final EntityDataAccessor<Integer> GAME = SynchedEntityData.defineId(TownWitchEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> GAME_AT = SynchedEntityData.defineId(TownWitchEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Integer> GAME_START = SynchedEntityData.defineId(TownWitchEntity.class, EntityDataSerializers.INT);

    private final List<Stop> day = new ArrayList<>(), haunts = new ArrayList<>();
    private UUID leader;
    private boolean byHand;

    public boolean byHand() { return byHand; }
    /** Whom they are talking with: two at a time, so that no crowd gathers. */
    private TownWitchEntity partner;
    private int actLeft, greetAgain, talkAgain, lagAt = -1000;
    private double lag;
    private TownLook look;
    private int lookKey = Integer.MIN_VALUE;
    private Stop aim;
    private BlockPos toward;
    private LifeGoal life;
    private TownFright fright;
    /** Where the light of their town's watchtower burns, and the landing before its gate; null where there is none. */
    private BlockPos tower, landing;
    /** One long way is looked for at a time in a tick. */
    private static long lastPlan;
    /** How often somebody had to be set down where they were going, for want of a way. */
    public static int lifted;

    public TownWitchEntity(EntityType<? extends TownWitchEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        talkAgain = 40 + random.nextInt(200);
        if (getNavigation() instanceof GroundPathNavigation g) {
            g.setCanOpenDoors(true);
            g.setCanPassDoors(true);
        }
        setPathfindingMalus(PathType.DANGER_FIRE, 16);
        // no way leads through a hearth
        setPathfindingMalus(PathType.DAMAGE_FIRE, -1);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.FOLLOW_RANGE, 32).add(Attributes.STEP_HEIGHT, 1.05);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SEED, 0);
        b.define(SELF, 0);
        b.define(ACT, 0);
        b.define(HAND, -1);
        b.define(GAME, 0);
        b.define(GAME_AT, BlockPos.ZERO);
        b.define(GAME_START, -1);
    }

    // ------------------------------------------------------------------------------------------------ who they are

    public int seed() { return entityData.get(SEED); }

    public int kin() { return entityData.get(SELF) & 15; }

    public int atelier() { return entityData.get(SELF) >> 4 & 15; }

    public int posture() { return entityData.get(SELF) >> 8 & 15; }

    public int carried() { return entityData.get(SELF) >> 12 & 15; }

    /** What they trade in ({@link TownTrades}), 0 for those who do not. */
    public int shop() { return entityData.get(SELF) >> 16 & 15; }

    public void shop(int kind) { self(16, kind); offers = null; }

    private net.minecraft.world.item.trading.MerchantOffers offers;
    private long offersDay = -1;
    private net.minecraft.world.entity.player.Player customer;

    /** Today's offers: every morning the counter is full again. */
    public net.minecraft.world.item.trading.MerchantOffers offers() {
        long day = level().getDayTime() / 24000;
        if (offers == null || day != offersDay) { offers = TownTrades.offers(shop(), shop() == TownTrades.HATTER ? day : day + Math.floorMod(getUUID().hashCode(), 11)); offersDay = day; }
        return offers;
    }

    /** Whether they stand behind their counter, ready to sell. */
    public boolean trades() { return shop() > 0 && isAlive() && !isSleeping() && (level().isClientSide ? !alarmed(act()) || act() == REFUSE : !fright.on() && aim != null && (aim.what == SELL || aim.what == COUNTER) && life.there); }

    void serve(net.minecraft.world.entity.player.Player who) { customer = who; }

    /** The customer goes. */
    public void leave(net.minecraft.world.entity.player.Player who) { if (customer == who) customer = null; }

    @Override
    protected net.minecraft.world.InteractionResult mobInteract(net.minecraft.world.entity.player.Player who, net.minecraft.world.InteractionHand hand) {
        if (hand != net.minecraft.world.InteractionHand.MAIN_HAND || isSleeping()) return super.mobInteract(who, hand);
        if (who instanceof net.minecraft.server.level.ServerPlayer sp) {
            if (rows()) { ferry().spoken(this, who); return net.minecraft.world.InteractionResult.CONSUME; }
            if (fright.on()) return net.minecraft.world.InteractionResult.CONSUME;
            if (TownAlarm.shuns(who)) refuse(who);
            else if (trades()) TownTrades.open(sp, this);
            else {
                if (tickCount > answered) { answered = tickCount + 50; TownSpeech.say(this, TownSpeech.greeting(this, who)); }
                heed(who, 80, true);
                // whoever is not busy greets back
                if (act() == IDLE && posture() == STAND && game() == 0) { int a = child() ? WAVE : pickOf(TIP, WAVE, BOW); act(a, a == BOW ? 42 : 38); }
            }
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
    }

    private int pickOf(int... of) { return of[random.nextInt(of.length)]; }

    private void self(int shift, int v) {
        int s = entityData.get(SELF);
        entityData.set(SELF, s & ~(15 << shift) | v << shift);
    }

    public void posture(int p) { if (posture() != p) self(8, p); }

    public void carry(int what) { if (carried() != what) self(12, what); }

    public void setLook(int seed, int kin, int atelier) {
        entityData.set(SEED, seed);
        self(0, kin);
        self(4, atelier);
        getAttribute(Attributes.SCALE).setBaseValue(look().scale());
    }

    public TownLook look() {
        int key = seed() * 256 + (entityData.get(SELF) & 255);
        if (look == null || key != lookKey) {
            look = TownLook.of(seed(), kin(), atelier());
            lookKey = key;
        }
        return look;
    }

    public boolean child() { return look().child(); }

    public int act() { return entityData.get(ACT) & 255; }

    /** Goes up by one with every new act, so that the same one twice over starts afresh. */
    public int actCount() { return entityData.get(ACT) >> 8; }

    public void act(int act, int ticks) {
        entityData.set(ACT, act | (actCount() + 1 & 0xFFFF) << 8);
        actLeft = ticks;
    }

    public int game() { return entityData.get(GAME) & 15; }

    public int gameIndex() { return entityData.get(GAME) >> 4 & 15; }

    public int gameCount() { return Math.max(1, entityData.get(GAME) >> 8 & 15); }

    public Vec3 gameAt() { return Vec3.atBottomCenterOf(entityData.get(GAME_AT)); }

    public int gameStart() { return entityData.get(GAME_START); }

    void play(int game, int index, int count, Vec3 at, int start) {
        entityData.set(GAME, game | index << 4 | count << 8);
        entityData.set(GAME_AT, BlockPos.containing(at));
        entityData.set(GAME_START, start);
    }

    /** Whether they are on this green to play. */
    boolean playsAt(BlockPos green) { return isAlive() && !isRemoved() && aim != null && aim.what == PLAY && aim.at.equals(green) && life.there && now() != null && now().what == PLAY; }

    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() { return game() == 0 ? super.getBoundingBoxForCulling() : super.getBoundingBoxForCulling().inflate(4, 2, 4); }

    public Entity hand() {
        int id = entityData.get(HAND);
        return id < 0 ? null : level().getEntity(id);
    }

    /** Their life: a bed, the stops of the day and the places they like. */
    public void town(BlockPos tower, BlockPos landing) { this.tower = tower; this.landing = landing; }

    BlockPos tower() { return tower; }

    BlockPos landing() { return landing; }

    public void live(List<Stop> stops, List<Stop> places) {
        day.clear();
        day.addAll(stops);
        day.sort((a, b) -> Integer.compare(a.from, b.from));
        haunts.clear();
        haunts.addAll(places);
    }

    public void follow(TownWitchEntity who, boolean hand) {
        leader = who.getUUID();
        byHand = hand;
    }

    @Override
    protected Component getTypeName() {
        return switch (kin()) {
            case TownLook.NOLNOA -> Component.translatable("entity.witchsatelier.town_witch.nolnoa");
            case TownLook.TARTAH -> Component.translatable("entity.witchsatelier.town_witch.tartah");
            default -> super.getTypeName();
        };
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, fright = new TownFright(this));
        goalSelector.addGoal(1, new TownFright.Wary(this));
        goalSelector.addGoal(2, new TownArrival(this));
        goalSelector.addGoal(2, new HeedGoal());
        goalSelector.addGoal(3, new TalkGoal());
        goalSelector.addGoal(4, life = new LifeGoal());
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type, SpawnGroupData data) {
        SpawnGroupData d = super.finalizeSpawn(level, difficulty, type, data);
        setLook(level.getRandom().nextInt(100000), level.getRandom().nextInt(3) == 0 ? TownLook.CHILD : TownLook.GROWN, 0);
        live(List.of(new Stop(0, ABOUT, blockPosition(), getYRot())), List.of());
        return d;
    }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    /** The hour as the town counts it: 0 a little before sunrise, 24000 to the day. */
    public static int clock(Level l) { return (int) Math.floorMod(l.getDayTime() + 1000, 24000L); }

    private Stop now() {
        int t = clock(level());
        Stop s = null;
        for (Stop x : day) if (x.from <= t || s == null) s = x;
        return s;
    }

    /** The line they said last, and when they may speak to a passer-by again. */
    private int answered;
    /** Whom they speak to, until when, and whether they turn to them with the whole body for it. */
    private Player heeded;
    private int heedUntil;
    private boolean faces;

    /** Looks at somebody for as long as the words last, and turns to them if they are on their feet. */
    void heed(Player who, int ticks, boolean face) {
        heeded = who;
        heedUntil = tickCount + ticks;
        faces = face;
        getLookControl().setLookAt(who, 30, 30);
    }

    private boolean heeds() {
        if (heeded != null && (tickCount > heedUntil || !heeded.isAlive() || heeded.isRemoved() || isSleeping() || fright.on() || distanceToSqr(heeded) > 196)) heeded = null;
        return heeded != null;
    }

    /** Stops, turns round to the one they speak to and stays so until all is said. */
    private final class HeedGoal extends Goal {
        HeedGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override
        public boolean canUse() { return heeds() && faces && posture() == STAND && game() == 0 && !isPassenger(); }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void start() { getNavigation().stop(); }

        @Override
        public void tick() {
            float yaw = (float) Math.toDegrees(Math.atan2(getX() - heeded.getX(), heeded.getZ() - getZ()));
            // the head goes first and the body comes after it, slower as it gets there
            float left = Mth.wrapDegrees(yaw - getYRot());
            setYRot(getYRot() + Mth.clamp(left * 0.22f, -14, 14));
            yBodyRot = getYRot();
        }
    }

    /** The boat they are on, or null. */
    public FerryEntity ferry() { return getVehicle() instanceof FerryEntity f ? f : null; }

    /** Whether they see to the ferry, and are not on it to go over. */
    public boolean rows() { return ferry() != null && ferry().ferryman() == this; }

    /** The far pier while they are on their way to live here, or null; and for how long they have been. */
    private BlockPos pier;
    int arriving;

    public BlockPos pier() { return pier; }

    /** They come from the shore by the ferry. */
    public void arriveBy(BlockPos pier) { this.pier = pier; arriving = 0; carry(BASKET); }

    void arrived() { pier = null; }

    /** Whether the town is new to them. */
    boolean stranger() { return kin() != TownLook.NOLNOA && kin() != TownLook.TARTAH; }

    int actLeft() { return actLeft; }

    private boolean calm() { return act() == IDLE && !isSleeping(); }

    TownWitchEntity led() {
        return leader != null && level() instanceof ServerLevel l && l.getEntity(leader) instanceof TownWitchEntity t && t.isAlive() ? t : null;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (actLeft > 0 && --actLeft == 0) act(IDLE, 0);
        if (greetAgain > 0) greetAgain--;
        if (talkAgain > 0) talkAgain--;
        if (ferry() != null) return;
        if (heeds()) getLookControl().setLookAt(heeded, 30, 30);
        doors();
        if (child()) chatter();
        if (!calm() || greetAgain > 0 || tickCount % 10 != 0) return;
        Player p = level().getNearestPlayer(this, 3.5);
        if (p == null || p.isSpectator() || TownAlarm.shuns(p) || TownAlarm.armed(p) && TownAlarm.aims(p, this) || !hasLineOfSight(p)) return;
        // they have a life of their own: most let a passer-by pass, and nobody is greeted by one after the other
        greetAgain = 2400 + random.nextInt(2400);
        if (partner != null || game() != 0 || posture() != STAND || now() != null && (now().what == LESSON || now().what == PLAY || now().what == FOLLOW)) return;
        if (random.nextInt(4) != 0 || !TownSpeech.free(p)) return;
        heed(p, 30, false);
        if (random.nextInt(2) == 0) act(child() ? WAVE : pickOf(TIP, WAVE), 38);
        if (random.nextInt(4) == 0) TownSpeech.say(this, TownSpeech.greeting(this, p));
    }

    /** With whom a child talks on the way or at play, what about, and how far they have got. */
    private TownWitchEntity mate;
    private String about = "";
    private int said, breath, chatterAgain;

    private boolean romps() { return child() && pier == null && isAlive() && !isSleeping() && !fright.on() && partner == null && now() != null && (now().what == FOLLOW || now().what == PLAY); }

    /** Children do not stand still for a talk: they have it on the way behind the teacher, and between two throws. */
    private void chatter() {
        if (chatterAgain > 0) chatterAgain--;
        if (mate == null) {
            if (chatterAgain > 0 || tickCount % 20 != getId() % 20 || !romps()) return;
            Player near = level().getNearestPlayer(this, 6.5);
            for (TownWitchEntity e : level().getEntitiesOfClass(TownWitchEntity.class, getBoundingBox().inflate(4, 1, 4)))
                if (e != this && e.romps() && e.mate == null && e.chatterAgain == 0) { mate = e; break; }
            if (mate == null) return;
            about = TownSpeech.chat(this, near);
            said = 0;
            breath = 10;
            mate.chatterAgain = 500 + random.nextInt(500);
            return;
        }
        if (!romps() || !mate.romps() || distanceToSqr(mate) > 64) { mate = null; chatterAgain = 200; return; }
        if (--breath > 0) return;
        TownWitchEntity who = said % 2 == 0 ? this : mate, to = who == this ? mate : this;
        if (!TownSpeech.aside(who, about + "." + said, getId())) { breath = 40; return; }
        if (who.game() == 0 && who.act() == IDLE) { boolean hush = random.nextInt(3) == 0 && distanceToSqr(mate) < 2.6; who.act(hush ? WHISPER : TALK, 48); who.getLookControl().setLookAt(to, 30, 30); }
        breath = 62;
        if (++said == TownSpeech.TURNS) { mate = null; chatterAgain = 500 + random.nextInt(700); }
    }

    private final java.util.Map<BlockPos, Integer> opened = new java.util.HashMap<>();

    /** Opens the door they stand in or walk into and shuts it once they and everybody else are through. */
    private void doors() {
        if (tickCount % 3 == 0 && !isSleeping() && getMoveControl().hasWanted()) {
            Vec3 on = new Vec3(getMoveControl().getWantedX() - getX(), 0, getMoveControl().getWantedZ() - getZ()).normalize().scale(0.9);
            for (BlockPos p : new BlockPos[]{BlockPos.containing(getX(), getY() + 0.2, getZ()), BlockPos.containing(getX() + on.x, getY() + 0.2, getZ() + on.z), BlockPos.containing(getX() + on.x, getY() + 1.2, getZ() + on.z)}) {
                var s = level().getBlockState(p);
                if (!(s.getBlock() instanceof DoorBlock d) || !d.type().canOpenByHand()) continue;
                if (s.getValue(DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER) {
                    // a door is opened by its lower half
                    p = p.below();
                    s = level().getBlockState(p);
                    if (!s.is(d)) continue;
                }
                if (!d.isOpen(s)) d.setOpen(this, level(), s, p, true);
                else if (!opened.containsKey(p)) continue;
                opened.put(p, tickCount);
            }
        }
        if (opened.isEmpty()) return;
        opened.entrySet().removeIf(o -> {
            BlockPos p = o.getKey();
            if (tickCount - o.getValue() < 14) return false;
            if (!level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(p).inflate(0.5, 0, 0.5)).isEmpty() && tickCount - o.getValue() < 200) return false;
            var s = level().getBlockState(p);
            if (s.getBlock() instanceof DoorBlock d && d.isOpen(s)) d.setOpen(this, level(), s, p, false);
            return true;
        });
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Seed", seed());
        if (pier != null) { tag.putLong("Pier", pier.asLong()); tag.putInt("Arriving", arriving); }
        writeLife(tag);
    }

    /** Their place in the town: all but who they are themselves. */
    private void writeLife(CompoundTag tag) {
        tag.putInt("Shop", shop());
        tag.putInt("Kin", kin());
        tag.putInt("Atelier", atelier());
        tag.put("Day", save(day));
        tag.put("Haunts", save(haunts));
        if (tower != null) tag.putLong("Tower", tower.asLong());
        if (landing != null) tag.putLong("Landing", landing.asLong());
        if (leader != null) {
            tag.putUUID("Leader", leader);
            tag.putBoolean("ByHand", byHand);
        }
    }

    private static ListTag save(List<Stop> of) {
        ListTag l = new ListTag();
        for (Stop s : of) l.add(s.save());
        return l;
    }

    private static List<Stop> load(CompoundTag tag, String key) {
        List<Stop> out = new ArrayList<>();
        for (Tag t : tag.getList(key, Tag.TAG_COMPOUND)) out.add(Stop.load((CompoundTag) t));
        return out;
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Pier")) { pier = BlockPos.of(tag.getLong("Pier")); arriving = tag.getInt("Arriving"); }
        readLife(tag);
    }

    /** What somebody has to know who takes their place, under their id, so that a child or a pupil goes with the new one. */
    public CompoundTag place() {
        CompoundTag tag = new CompoundTag();
        writeLife(tag);
        tag.putUUID("Id", getUUID());
        return tag;
    }

    /** Somebody else for the bed, the work and the ways of one who is gone. */
    public static TownWitchEntity inPlace(ServerLevel l, CompoundTag place) {
        TownWitchEntity e = com.fimkov.witchsatelier.registry.ModEntities.TOWN_WITCH.get().create(l);
        CompoundTag tag = place.copy();
        tag.putInt("Seed", l.random.nextInt(100000));
        e.readLife(tag);
        e.setUUID(place.getUUID("Id"));
        return e;
    }

    private void readLife(CompoundTag tag) {
        self(16, tag.getInt("Shop"));
        setLook(tag.getInt("Seed"), tag.getInt("Kin"), tag.getInt("Atelier"));
        live(load(tag, "Day"), load(tag, "Haunts"));
        town(tag.contains("Tower") ? BlockPos.of(tag.getLong("Tower")) : null, tag.contains("Landing") ? BlockPos.of(tag.getLong("Landing")) : null);
        if (tag.hasUUID("Leader")) {
            leader = tag.getUUID("Leader");
            byHand = tag.getBoolean("ByHand");
        }
    }

    // ------------------------------------------------------------------------------------------------ the day

    /** Goes from stop to stop and does there what is to be done. */
    private final class LifeGoal extends Goal {
        private Stop stop;
        private List<BlockPos> way = List.of();
        private int at, wait, stay, stuck, fails, planned;
        private boolean there, behind;
        private Vec3 last = Vec3.ZERO;

        LifeGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override
        public boolean canUse() { return !day.isEmpty() && partner == null && !isPassenger(); }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void start() { way = List.of(); planned = 0; }

        @Override
        public void stop() { getNavigation().stop(); }

        @Override
        public void tick() {
            Stop s = now();
            if (s != stop) {
                stop = s;
                aim = null;
                there = false;
                fails = stuck = 0;
                way = List.of();
                planned = 0;
                stand();
                if (s.what == LAMPS) carry(POLE);
                if (isSleeping() && s.what != BED) {
                    rise();
                    setYBodyRot(getYRot());
                    act(STRETCH, 60);
                    wait = 80 + random.nextInt(60);
                    return;
                }
            }
            if (isSleeping()) return;
            if (wait > 0) { wait--; return; }
            if (s.what == FOLLOW) { follow(); return; }
            if (entityData.get(HAND) >= 0) entityData.set(HAND, -1);
            boolean roams = s.what == ABOUT || s.what == LAMPS;
            if (aim == null) aim = roams ? pick() : s;
            if (!there) { travel(); return; }
            if (s.what == BED) { lie(s.at); return; }
            if (aim.what == PLAY) { TownGame.join(TownWitchEntity.this, aim.at); return; }
            if (visit != null) { visit(); return; }
            hold(aim);
            if (roams && --stay <= 0 && act() == IDLE) {
                aim = pick();
                there = false;
                way = List.of();
                stand();
                return;
            }
            perform(aim.what);
        }

        /** They have been called away from it. */
        void leave() {
            there = false;
            way = List.of();
            planned = stuck = fails = wait = 0;
            visit = null;
            if (aim != null && aim.what == ABOUT) aim = null;
        }

        private void stand() {
            posture(STAND);
            if (act() != IDLE) act(IDLE, 0);
            if (game() != 0) play(0, 0, 0, Vec3.ZERO, -1);
            visit = null;
            if (carried() == BROOM) carry(NOTHING);
        }

        private TownWitchEntity visit;
        private int visitLeft, lesson;

        /** The teacher goes round to one of the pupils and bends over the page. */
        private void visit() {
            if (--visitLeft <= 0 || !visit.isAlive()) { visit = null; there = false; way = List.of(); planned = 0; stand(); return; }
            Vec3 on = Vec3.directionFromRotation(0, visit.yBodyRot), side = on.yRot(Mth.HALF_PI);
            Vec3 to = null;
            for (Vec3 o : new Vec3[]{on.scale(-0.95), side.scale(0.95), side.scale(-0.95)}) {
                Vec3 q = visit.position().add(o);
                BlockPos c = BlockPos.containing(q.x, aim.at.getY() + 0.1, q.z);
                if (to == null && TownWays.floor(level(), c) == c.getY()) to = Vec3.atBottomCenterOf(c);
            }
            if (to == null) { visitLeft = 0; return; }
            if (Math.hypot(to.x - getX(), to.z - getZ()) > 0.45) {
                if (act() != IDLE) act(IDLE, 0);
                BlockPos end = BlockPos.containing(to.x, to.y + 0.1, to.z);
                if (way.isEmpty() || !way.get(way.size() - 1).equals(end)) { way = TownWays.route(level(), TownWays.under(level(), getX(), getY(), getZ()), end, 0.3); at = 0; }
                if (way.isEmpty()) { visitLeft = 0; return; }
                BlockPos p = way.get(at);
                if (Math.hypot(p.getX() + 0.5 - getX(), p.getZ() + 0.5 - getZ()) < 0.35 && at < way.size() - 1) p = way.get(++at);
                getMoveControl().setWantedPosition(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0.8);
                return;
            }
            getNavigation().stop();
            float yaw = (float) Math.toDegrees(Math.atan2(getX() - visit.getX(), visit.getZ() - getZ()));
            setYRot(Mth.approachDegrees(getYRot(), yaw, 10));
            yBodyRot = getYRot();
            getLookControl().setLookAt(visit.position().add(on.scale(0.4)).add(0, 0.6, 0));
            if (act() == IDLE) act(visitLeft > 60 ? STOOP : random.nextBoolean() ? CLAP : POINT, visitLeft > 60 ? 90 : visitLeft);
        }

        /** Another place they like, which no one has taken. */
        private Stop pick() {
            boolean lamps = stop.what == LAMPS;
            List<Stop> of = haunts.stream().filter(h -> h.what == LAMPS == lamps).toList();
            for (int i = 0; i < 12 && !of.isEmpty(); i++) {
                Stop s = of.get(random.nextInt(of.size()));
                if ((s != aim || of.size() == 1) && free(s)) return s;
            }
            // nothing free: a while where they are
            return new Stop(0, ABOUT, blockPosition(), getYRot());
        }

        private boolean free(Stop s) {
            for (TownWitchEntity e : level().getEntitiesOfClass(TownWitchEntity.class, new net.minecraft.world.phys.AABB(s.at).inflate(24, 6, 24)))
                if (e != TownWitchEntity.this && (e.aim != null && e.aim.at.equals(s.at) || e.distanceToSqr(s.at.getX() + 0.5, s.at.getY(), s.at.getZ() + 0.5) < 0.6)) return false;
            return true;
        }

        private double pace() { return child() ? 1.02 : look().old() ? 0.84 : 0.96; }

        private void travel() {
            posture(STAND);
            double near = aim.what == BED ? 1.6 : 0.3;
            BlockPos to = aim.at;
            if (way.isEmpty()) {
                if (tickCount < planned || lastPlan == level().getGameTime()) return;
                lastPlan = level().getGameTime();
                BlockPos from = TownWays.under(level(), getX(), getY(), getZ());
                way = TownWays.route(level(), from, to, near, seed() + 1);
                // pushed or chased up on something, they let themselves down from it
                if (way.isEmpty()) way = TownWays.route(level(), from, to, near, seed() + 1, 3);
                at = 0;
                planned = tickCount + 100;
                if (way.isEmpty() && ++fails > 2) { fails = 0; if (unseen()) arrive(); else planned = tickCount + 400; }
                return;
            }
            // a parent does not outrun the child
            if (tickCount - lagAt < 20 && lag > 4 && lag < 20) return;
            BlockPos p = way.get(at);
            double d = Math.hypot(getX() - p.getX() - 0.5, getZ() - p.getZ() - 0.5);
            boolean end = at == way.size() - 1;
            // on the level a corner is cut a little; through a door and up a stair they go straight
            boolean level = !end && way.get(at + 1).getY() == p.getY() && blockPosition().getY() == p.getY() && !doorBy(p) && !doorBy(way.get(at + 1));
            if (d < (end ? 0.2 : level && (d < 0.3 || flat(p, way.get(at + 1))) ? 0.72 : 0.3) && Math.abs(getY() - p.getY()) < 1.1) {
                if (end) {
                    // someone sat down there first
                    if (stop.what == ABOUT && near(0.7, e -> e.life.there) != null) { aim = pick(); way = List.of(); planned = 0; return; }
                    there = true;
                    begin();
                    return;
                }
                p = way.get(++at);
            }
            toward = p;
            // they do not tread on the heels of the one before them
            if (tickCount % 5 == 0) {
                Vec3 on = new Vec3(p.getX() + 0.5 - getX(), 0, p.getZ() + 0.5 - getZ());
                behind = near(1.1, e -> e.getId() < getId() && !e.isSleeping() && e.position().subtract(position()).multiply(1, 0, 1).dot(on) > 0 && e.getDeltaMovement().horizontalDistanceSqr() > 0.0006) != null;
            }
            // from slab to slab it is a whole block up, which takes a jump
            getMoveControl().setWantedPosition(p.getX() + 0.5, high(p), p.getZ() + 0.5, (end && d < 0.8 ? 0.6 : pace()) * (behind ? 0.45 : 1));
            // over an edge and down: back to where the way went
            if (getY() < p.getY() - 6 && unseen()) { lift(); moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5); }
            if (tickCount % 60 == 0) {
                // one who hops on the spot has not got on either
                stuck = Math.hypot(getX() - last.x, getZ() - last.z) < 0.8 ? stuck + 1 : 0;
                last = position();
                if (stuck == 2 || stuck == 5) { way = List.of(); planned = 0; return; }
                if (stuck > 6) {
                    if (aim.what == BED && unseen()) { arrive(); return; }
                    // before one's eyes it is no more than a hop
                    lift();
                    p = way.get(Math.min(way.size() - 1, at + 1));
                    moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
                    stuck = 0;
                }
            }
            if (calm() && random.nextInt(260) == 0) act(child() ? one(SKY, POINT, CHEER, TWIRL) : one(SKY, OWN, YAWN, DUST, RUB), 50);
        }

        private void lift() {
            lifted++;
            WitchsAtelier.LOGGER.debug("Kalhn: no way on for one of its people: {}", state());
        }

        /** Whether nothing low stands in the corner that is cut on the way over this cell to the next: one would step on it. */
        private boolean flat(BlockPos p, BlockPos next) {
            BlockPos a = new BlockPos(next.getX(), p.getY(), getBlockZ()), b = new BlockPos(getBlockX(), p.getY(), next.getZ());
            return !(TownWays.floor(level(), a) > p.getY() + 0.12) && !(TownWays.floor(level(), b) > p.getY() + 0.12);
        }

        private boolean doorBy(BlockPos p) { return level().getBlockState(p).getBlock() instanceof DoorBlock; }

        private boolean unseen() { return level().getNearestPlayer(getX(), getY(), getZ(), 40, false) == null; }

        private void arrive() {
            lift();
            BlockPos p = aim.at;
            if (aim.what == BED) { carry(NOTHING); there = true; stay = 0; lie(p); return; }
            p = TownWays.settle(level(), p);
            if (p != null) moveTo(p.getX() + 0.5, high(p), p.getZ() + 0.5, aim.yaw, 0);
            there = true;
            begin();
        }

        private void begin() {
            getNavigation().stop();
            wait = 6;
            stay = switch (aim.what) { case BENCH -> 900; case SKETCH, PLAY -> 1200; case LAMPS -> 70; case BROWSE -> 320; case LOOKOUT -> 500; default -> 200; } + random.nextInt(240);
        }

        /** Stands on the spot and faces the way of the place. */
        private void hold(Stop s) {
            if (s.what == ABOUT) return;
            double x = s.at.getX() + 0.5 - getX(), z = s.at.getZ() + 0.5 - getZ();
            if (x * x + z * z > 0.02) {
                if (x * x + z * z > 4) { there = false; way = List.of(); return; }
                getMoveControl().setWantedPosition(s.at.getX() + 0.5, getY(), s.at.getZ() + 0.5, 0.35);
            }
            // at the board the class sees the teacher's back
            float yaw = act() == BOARD ? s.yaw + 180 : s.yaw;
            setYRot(Mth.approachDegrees(getYRot(), yaw, 14));
            yBodyRot = getYRot();
            if (act() == IDLE || act() != POINT && act() != SKY) glance(yaw);
        }

        private void glance(float yaw) {
            // now at this, now at that, never far from what is before them
            int k = (tickCount / 50 * 73 + getId() * 31) % 7;
            float a = (yaw + (k - 3) * 11) * Mth.DEG_TO_RAD;
            if (watch == null || !watch.isAlive() || distanceToSqr(watch) > 25) getLookControl().setLookAt(getX() - Mth.sin(a) * 3, getEyeY() - (posture() == STAND ? 0.2 : 0.7), getZ() + Mth.cos(a) * 3, 12, 20);
            else getLookControl().setLookAt(watch, 20, 20);
        }

        private Entity watch;

        private int one(int... of) { return of[random.nextInt(of.length)]; }

        private boolean may(int chance) { return act() == IDLE && random.nextInt(chance) == 0; }

        private TownWitchEntity near(double r, java.util.function.Predicate<TownWitchEntity> who) {
            TownWitchEntity best = null;
            for (TownWitchEntity e : level().getEntitiesOfClass(TownWitchEntity.class, getBoundingBox().inflate(r, 1.5, r)))
                if (e != TownWitchEntity.this && who.test(e) && (best == null || distanceToSqr(e) < distanceToSqr(best))) best = e;
            return best;
        }

        private void perform(int what) {
            if (tickCount % 20 == 0) watch = null;
            switch (what) {
                case SELL, COUNTER -> {
                    if (tickCount % 100 == 0 && shop() > 0) TownTrades.show(TownWitchEntity.this);
                    if (customer != null) {
                        if (!customer.isAlive() || customer.isRemoved() || distanceToSqr(customer) > 64) customer = null;
                        else { watch = customer; if (may(110)) act(one(SHOW, RUB, DUST), 56); return; }
                    }
                    TownWitchEntity c = tickCount % 10 == 0 || watch != null ? near(3.4, e -> e.aim != null && e.aim.what == BROWSE && e.getNavigation().isDone()) : null;
                    if (c != null) watch = c;
                    if (watch != null ? may(26) : may(90)) {
                        if (watch != null) act(one(SHOW, SHOW, GIVE, LAUGH, TALK, TALK, RUB), 50);
                        else if (kin() == TownLook.NOLNOA) act(one(OWN, SHOW, SHOW, DRINK, RUB, PONDER), 80);
                        else { int a = one(DRINK, BECKON, CALL, OWN, RUB, ROCK, TAP, YAWN); act(a, a == DRINK ? 84 : a == BECKON ? 42 : 64); if (a == BECKON || a == CALL) { TownSpeech.murmur(TownWitchEntity.this, "seller"); Player near = level().getNearestPlayer(TownWitchEntity.this, 3); if (near != null && random.nextInt(3) == 0) heed(near, 40, false); } }
                    }
                }
                case BROWSE -> {
                    TownWitchEntity c = near(3.6, e -> e.aim != null && e.aim.what == SELL);
                    watch = c != null && act() == POINT ? c : null;
                    if (stay == 60 && !child() && c != null) { act(GIVE, 40); carry(one(BASKET, BASKET, LOAF, JAR, BOOK)); }
                    else if (may(24)) act(child() ? one(POINT, PONDER, ROCK, CHEER) : one(PONDER, PONDER, POINT, TALK, LISTEN), 56);
                }
                case LESSON -> {
                    if (act() != IDLE) return;
                    // at the board, a word to the class, then round to the one who asks or to any of them
                    switch (lesson++ % 5) {
                        case 0 -> act(BOARD, 250);
                        case 1, 3 -> { act(TEACH, 100); TownSpeech.murmur(TownWitchEntity.this, "teach"); }
                        default -> {
                            visit = near(9, e -> e.aim != null && e.aim.what == STUDY && e.act() == RAISE);
                            if (visit == null) {
                                List<TownWitchEntity> all = level().getEntitiesOfClass(TownWitchEntity.class, getBoundingBox().inflate(9, 1.5, 9), e -> e.aim != null && e.aim.what == STUDY && e.posture() == DESK);
                                if (!all.isEmpty()) visit = all.get(random.nextInt(all.size()));
                            }
                            visitLeft = 230;
                            way = List.of();
                        }
                    }
                }
                case STUDY -> {
                    posture(DESK);
                    TownWitchEntity t = near(9, e -> e.aim != null && e.aim.what == LESSON);
                    watch = act() == DRAW ? null : t;
                    if (may(16)) { int a = one(DRAW, DRAW, DRAW, RAISE, YAWN, PONDER, OWN); act(a, a == DRAW ? 260 : 56); }
                }
                case SKETCH -> {
                    posture(GROUND);
                    TownWitchEntity by = near(3, e -> e.aim != null && e.aim.what == SKETCH);
                    watch = act() == DRAW ? null : by;
                    if (act() == IDLE && random.nextInt(18) == 0) { int a = by != null && by.act() == DRAW && random.nextInt(3) == 0 ? POINT : one(DRAW, DRAW, DRAW, CLAP, SKY); act(a, a == DRAW ? 270 : 50); }
                }
                case DOORSTEP -> { carry(BROOM); if (act() == IDLE && random.nextInt(14) == 0) { if (random.nextInt(4) == 0) act(one(YAWN, SKY, RUB), 58); else act(SWEEP, 38 * (3 + random.nextInt(3))); } }
                case BENCH -> { posture(SIT); if (may(30)) { int a = one(DRINK, READ, READ, SKY, OWN, YAWN, LAUGH, RUB); act(a, a == READ ? 168 : a == DRINK ? 84 : 58); } }
                case LAMPS -> { carry(POLE); if (act() == IDLE && stay > 45) act(LIGHT, 60); }
                case WORKBENCH -> { if (may(20)) act(one(DRAW, DRAW, DRAW, YAWN, PONDER), 260); }
                case LOOKOUT -> { if (may(40)) act(one(SKY, POINT, OWN, SKY, ROCK, RUB), 72); }
                default -> { if (may(60)) act(child() ? one(CHEER, SKY, POINT, TWIRL, KICK, ROCK, SHOE) : one(SKY, OWN, YAWN, PONDER, DUST, RUB, TAP, ROCK, KICK, STRETCH, SHOE), 62); }
            }
        }

        /** For how long they have stood without getting to the one they follow. */
        private int apart;

        /** By the hand of a parent, or in line behind the teacher. */
        private void follow() {
            TownWitchEntity l = led();
            if (l == null || l.isSleeping()) { if (entityData.get(HAND) >= 0) entityData.set(HAND, -1); if (may(60)) act(one(YAWN, SKY), 40); return; }
            double d = distanceTo(l);
            l.lag = d;
            l.lagAt = l.tickCount;
            // near, but the short way to them does not go: over the edge of a terrace, round a post
            apart = d > 2.4 && getDeltaMovement().horizontalDistanceSqr() < 0.0006 ? apart + 1 : d > 2.4 && apart > 40 ? apart : 0;
            if (d > 6 || apart > 40) {
                // a long way off: they go to where the other is
                if (entityData.get(HAND) >= 0) entityData.set(HAND, -1);
                if (aim == null || aim.at.distSqr(l.blockPosition()) > 16) { aim = new Stop(0, FOLLOW, l.blockPosition(), 0); way = List.of(); planned = Math.min(planned, tickCount + 10); there = false; }
                travel();
                there = false;
                if (!way.isEmpty() && at >= way.size() - 1) aim = null;
                return;
            }
            aim = null;
            way = List.of();
            Vec3 side = Vec3.directionFromRotation(0, l.yBodyRot).yRot(byHand ? -Mth.HALF_PI : Mth.PI).scale(byHand ? 0.72 : 1.15);
            Vec3 to = l.position().add(side);
            double off = Math.hypot(to.x - getX(), to.z - getZ());
            boolean walking = l.getDeltaMovement().horizontalDistanceSqr() > 0.0006;
            if (byHand) {
                int id = d < 1.7 ? l.getId() : -1;
                if (entityData.get(HAND) != id) entityData.set(HAND, id);
            }
            if (off > (walking ? 0.35 : 0.8)) {
                double pace = Mth.clamp(0.95 + (off - 0.4) * 0.35, 0.8, 1.6);
                if (d < 2.4 && clear(to)) getMoveControl().setWantedPosition(to.x, l.getY(), to.z, pace);
                else if (tickCount % 6 == 0) getNavigation().moveTo(l, pace);
            } else {
                getNavigation().stop();
                if (!walking) {
                    setYRot(Mth.approachDegrees(getYRot(), l.yBodyRot, 10));
                    yBodyRot = getYRot();
                    if (may(70)) act(byHand ? one(TUG, TUG, POINT, YAWN, SKY, ROCK) : one(LAUGH, POINT, SKY, YAWN, OWN, KICK, TWIRL, ROCK, SHOE), 60);
                }
            }
            if (tickCount % 90 < 40) getLookControl().setLookAt(l, 20, 20);
            else getLookControl().setLookAt(position().add(Vec3.directionFromRotation(0, l.yBodyRot).scale(4)).add(0, getEyeHeight() * 0.9, 0));
        }

        private boolean clear(Vec3 to) {
            BlockPos p = BlockPos.containing(to.x, getY() + 0.1, to.z);
            for (int dy = 1; dy >= -1; dy--) {
                double f = TownWays.floor(level(), p.above(dy));
                if (!Double.isNaN(f)) return Math.abs(f - getY()) < 0.7;
            }
            return false;
        }

        private void lie(BlockPos bed) {
            carry(NOTHING);
            if (act() == IDLE && stay > 0) { act(YAWN, 50); stay = 0; return; }
            if (act() == YAWN) return;
            if (!(level().getBlockState(bed).getBlock() instanceof BedBlock)) return;
            // a bed may be marked as taken by one who left it in a hurry
            if (level().getBlockState(bed).getValue(BedBlock.OCCUPIED) && !level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(bed).inflate(0.5), e -> e.isSleeping() && e != TownWitchEntity.this).isEmpty()) return;
            getNavigation().stop();
            startSleeping(bed);
        }
    }

    /** Out of bed on the side where there is floor. */
    void rise() {
        BlockPos bed = getSleepingPos().orElse(blockPosition());
        stopSleeping();
        var s = level().getBlockState(bed);
        BlockPos foot = s.getBlock() instanceof BedBlock ? bed.relative(s.getValue(BedBlock.FACING).getOpposite()) : bed;
        for (BlockPos p : new BlockPos[]{bed, foot}) for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos q = p.relative(d);
            double f = TownWays.floor(level(), q);
            if (level().getBlockState(q).getBlock() instanceof BedBlock || Double.isNaN(f) || Math.abs(f - bed.getY()) > 0.2) continue;
            moveTo(q.getX() + 0.5, f, q.getZ() + 0.5, d.toYRot(), 0);
            return;
        }
    }

    /** On top of the stool or the step, not in it. */
    private double high(BlockPos p) { double f = TownWays.floor(level(), p); return Double.isNaN(f) ? p.getY() : f; }

    /** Puts them at once where the hour wants them: in bed at night, at their work by day. */
    public void settle() {
        Stop s = now();
        if (s == null) return;
        pier = null;
        carry(NOTHING);
        if (s.what == BED && level().getBlockState(s.at).getBlock() instanceof BedBlock) { startSleeping(s.at); return; }
        if (isSleeping()) stopSleeping();
        TownWitchEntity l = s.what == FOLLOW ? led() : null;
        Stop to = l != null ? l.now() : s;
        // on a stroll they may be anywhere of theirs
        if (s.what == ABOUT || s.what == LAMPS) {
            List<Stop> of = haunts.stream().filter(h -> h.what == LAMPS == (s.what == LAMPS)).toList();
            if (!of.isEmpty()) to = of.get(random.nextInt(of.size()));
        }
        BlockPos p = TownWays.settle(level(), l != null ? l.blockPosition() : to == null ? s.at : to.at);
        if (p == null) p = s.at;
        moveTo(p.getX() + 0.5, high(p), p.getZ() + 0.5, s.yaw, 0);
        setYHeadRot(s.yaw);
        setYBodyRot(s.yaw);
    }

    /** What they do at this moment, on the way there or at it; null before they made up their mind. */
    public Stop aim() { return aim; }

    /** Where they are to be now; null for one without a day. */
    public Stop stop() { return now(); }

    /** Whether something has frightened them, or they stand up to it. */
    public boolean alarmed() { return fright.on(); }

    /** In a word, for the checks. */
    public String state() {
        Stop s = now();
        return "what=" + (s == null ? -1 : s.what) + " asleep=" + isSleeping() + " act=" + act() + " at=" + blockPosition().toShortString()
                + " aim=" + (aim == null ? "-" : aim.what + "@" + aim.at.toShortString()) + " toward=" + (toward == null ? "-" : toward.toShortString())
                + " way=" + life.at + "/" + life.way.size() + " stuck=" + life.stuck + " fails=" + life.fails + " wait=" + life.wait + " there=" + life.there;
    }

    /** They let one another by in a doorway or behind a counter. */
    @Override
    protected void doPush(Entity e) { if (!(e instanceof TownWitchEntity)) super.doPush(e); }

    @Override
    public boolean isPushable() { return !isSleeping() && super.isPushable(); }

    // ------------------------------------------------------------------------------------------------ in danger

    TownFright fright() { return fright; }

    /** Whether they stand up to an attacker, or keep out of the way of one; how many spells they cast. For the tests. */
    public boolean guarding() { return fright.guards(); }

    public boolean hiding() { return fright.hides(); }

    public int casts() { return fright.casts; }

    /** Whatever they were at is broken off; afterwards they find their way back to it. */
    void unsettle() {
        posture(STAND);
        if (game() != 0) play(0, 0, 0, Vec3.ZERO, -1);
        if (carried() == BROOM || carried() == POLE) carry(NOTHING);
        if (entityData.get(HAND) >= 0) entityData.set(HAND, -1);
        customer = null;
        life.leave();
    }

    /** They stand and breathe before they go on. */
    void rest(int ticks) { life.wait = ticks; }

    /** Their own bed, or null. */
    public BlockPos home() {
        for (Stop s : day) if (s.what == BED) return s.at;
        return null;
    }

    /** One long way at a time, whoever asks. */
    static boolean mayPlan(Level l) {
        if (lastPlan == l.getGameTime()) return false;
        lastPlan = l.getGameTime();
        return true;
    }

    /** Whether there is floor to step on, no higher or lower than a step. */
    boolean footing(Vec3 to) {
        double f = Double.NaN;
        for (int dy = 1; dy >= -1 && Double.isNaN(f); dy--) f = TownWays.floor(level(), BlockPos.containing(to.x, getY() + 0.1 + dy, to.z));
        return Math.abs(f - getY()) < 0.7;
    }

    /** Struck, and more surprised than angry. */
    void start(Player who) {
        if (isSleeping() || fright.on()) return;
        heed(who, 70, true);
        act(STARTLE, 14);
        TownSpeech.say(this, "struck");
    }

    /** Arms crossed: not with you. */
    public void refuse(Player who) {
        heed(who, 70, true);
        if (act() != REFUSE) { act(REFUSE, 54); TownSpeech.say(this, rows() ? "ferry_shun" : "shun"); playSound(SoundEvents.VILLAGER_NO, 0.6f, child() ? 1.4f : 1.05f); }
    }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource s, float amount) {
        if (level().isClientSide || !(s.getEntity() instanceof net.minecraft.world.entity.LivingEntity by) || !TownAlarm.foe(by)) return super.hurt(s, amount);
        // no player takes a child's life in this town
        boolean spared = child() && by instanceof Player;
        boolean hit = super.hurt(s, spared ? 0 : amount);
        if (hit && isAlive()) TownAlarm.struck(this, by, TownAlarm.BLOW);
        return hit;
    }

    @Override
    public void die(net.minecraft.world.damagesource.DamageSource s) {
        super.die(s);
        if (level() instanceof ServerLevel l && isDeadOrDying()) com.fimkov.witchsatelier.world.kalhn.KalhnKeeper.died(l, this);
        if (!level().isClientSide && s.getEntity() instanceof net.minecraft.world.entity.LivingEntity by) TownAlarm.struck(this, by, TownAlarm.DEATH);
    }

    /** They step up close to the one they talk with, who stays put. */
    private boolean nearing;
    /** They never talk without a hand to shake or a clapping game first. */
    public boolean cordial;

    /** Stops by another of them and talks a while, each in turn. */
    private final class TalkGoal extends Goal {
        private TownWitchEntity other;
        private int left, turn, pause;
        private String chat = "";
        private boolean leads;
        /** What they are about to do with each other, for which they step up close, and for how long they have tried to. */
        private int meet, tried;

        TalkGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        /** On a stroll, with no one in tow, and not among those who are busy. */
        private boolean idle(TownWitchEntity e) {
            Stop s = e.now();
            return s != null && s.what == ABOUT && e.pier == null && !e.isSleeping() && e.posture() == STAND && e.tickCount - e.lagAt > 40;
        }

        @Override
        public boolean canUse() {
            if (partner != null) {
                other = partner;
                return other.isAlive() && other.partner == TownWitchEntity.this;
            }
            if (talkAgain > 0 || tickCount % 20 != getId() % 20 || !idle(TownWitchEntity.this)) return false;
            other = null;
            for (TownWitchEntity e : level().getEntitiesOfClass(TownWitchEntity.class, getBoundingBox().inflate(5, 2, 5)))
                if (e != TownWitchEntity.this && e.partner == null && e.child() == child() && idle(e) && hasLineOfSight(e) && (other == null || distanceToSqr(e) < distanceToSqr(other))) other = e;
            return other != null;
        }

        @Override
        public void start() {
            left = 240 + random.nextInt(260);
            // the other one stops and answers
            leads = partner == null;
            turn = 0;
            pause = 45;
            tried = meet = 0;
            if (leads) {
                act(child() ? WAVE : pickOf(TIP, WAVE, BOW), 40);
                if (cordial || random.nextInt(2) == 0) meet = child() ? PATTY : SHAKE;
            }
            partner = other;
            other.partner = TownWitchEntity.this;
        }

        @Override
        public boolean canContinueToUse() { return (left > 0 || !leads) && other.isAlive() && partner == other && other.partner == TownWitchEntity.this && distanceToSqr(other) < 64; }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            left--;
            getLookControl().setLookAt(other, 30, 30);
            double d = distanceToSqr(other);
            boolean close = leads && meet != 0 || act() == SHAKE || act() == PATTY || other.act() == SHAKE || other.act() == PATTY;
            // whoever is greeted greets back
            if (leads && turn == 0 && pause == 30 && other.act() == IDLE) other.act(child() ? WAVE : pickOf(TIP, WAVE, BOW), 40);
            if (d > 3.2) {
                if (left % 10 == 0) getNavigation().moveTo(other, 0.7);
            } else {
                getNavigation().stop();
                // not nose to nose
                if (d < 1.7 && !close && !(other.nearing)) {
                    Vec3 off = position().subtract(other.position()).multiply(1, 0, 1);
                    off = position().add((off.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, getId() * 90) : off.normalize()).scale(0.8));
                    if (TownWays.floor(level(), BlockPos.containing(off)) == getY()) getMoveControl().setWantedPosition(off.x, getY(), off.z, 0.6);
                }
                float yaw = (float) Math.toDegrees(Math.atan2(getX() - other.getX(), other.getZ() - getZ()));
                setYRot(Mth.approachDegrees(getYRot(), yaw, 10));
                yBodyRot = getYRot();
                nearing = leads && meet != 0;
                if (nearing) {
                    // a hand to shake or a clapping game takes two arms' length
                    double want = child() ? 0.86 : 1.14, far = Math.sqrt(d);
                    if (act() == IDLE && other.act() == IDLE && far < want + 0.12) { int len = meet == PATTY ? 130 : 42; act(meet, len); other.act(meet, len); pause = len + 12; left = Math.max(left, len + 90); meet = 0; }
                    else if (++tried > 90) meet = 0;
                    else if (far > want) {
                        Vec3 by = position().lerp(other.position(), 1 - (want - 0.04) / far);
                        if (TownWays.floor(level(), BlockPos.containing(by.x, getY() + 0.1, by.z)) == getY()) getMoveControl().setWantedPosition(by.x, getY(), by.z, 0.5); else meet = 0;
                    }
                    if (meet != 0) return;
                }
                // turn by turn, whether or not somebody is there to hear: who comes by hears what is just being said
                if (leads && --pause <= 0) {
                    TownWitchEntity who = turn % 2 == 0 ? TownWitchEntity.this : other;
                    if (turn == 0) chat = TownSpeech.chat(TownWitchEntity.this, level().getNearestPlayer(TownWitchEntity.this, 8));
                    if (!TownSpeech.aside(who, chat + "." + turn, getId())) { pause = 40; return; }
                    who.act(child() && random.nextInt(3) == 0 && d < 2.6 ? WHISPER : TALK, 50);
                    TownWitchEntity to = who == other ? TownWitchEntity.this : other;
                    if (to.act() == IDLE) to.act(LISTEN, 54);
                    pause = 62;
                    if (++turn == TownSpeech.TURNS) {
                        turn = 0;
                        pause = 150;
                    }
                    left = Math.max(left, 90);
                } else if ((other.act() == TALK || other.act() == WHISPER) && act() == IDLE && random.nextInt(50) == 0) act(random.nextInt(3) > 0 ? LAUGH : SHRUG, 42);
            }
        }

        @Override
        public void stop() {
            if (other != null && other.partner == TownWitchEntity.this) other.partner = null;
            other = partner = null;
            nearing = false;
            if (act() == SHAKE || act() == PATTY || act() == LISTEN) act(IDLE, 0);
            talkAgain = 600 + random.nextInt(1200);
        }
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource s) { return SoundEvents.PLAYER_HURT; }

    @Override
    protected net.minecraft.sounds.SoundEvent getDeathSound() { return SoundEvents.PLAYER_DEATH; }
}
