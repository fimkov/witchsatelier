package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Mood;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.platform.event.VanillaGameEvent;
import com.google.common.collect.MapMaker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the dragon sees, hears and smells, and what it makes of it. Whatever thinks for the dragon asks here and never the
 * world, so it knows of someone only what its senses told it: a {@link Quarry} is where it last perceived them, not where
 * they are, and a {@link Guess} is a place something was heard or smelled, fading.
 */
final class DragonSenses {
    /** Someone it has noticed. The place, heading and height are those last perceived. */
    static final class Quarry {
        final UUID id;
        /** How sure it is by now that there is someone; seen from 1 on. */
        double notice;
        boolean seen;
        /** Up in the air, and it knows. */
        boolean aloft;
        Vec3 at = Vec3.ZERO, speed = Vec3.ZERO;
        double tall = 1.8, anger;
        long seenAt = -10000, feltAt = -10000;
        /**
         * Ticks it has gone without a way to them, how often in all it had to break off, and how many blows in a row it dealt at
         * what stands between them without so much as a crack.
         */
        int beyond, balked, vain;
        /** Where a perch of theirs would not give, or null. */
        Vec3 firm;
        /** Where they were last heard, out of its sight. */
        Vec3 heard;
        long heardAt = -10000;
        /** Found dead. */
        boolean dead;
        private Vec3 before;
        private final EnumMap<Act, Double> dodges = new EnumMap<>(Act.class);

        Quarry(UUID id) {
            this.id = id;
        }

        double dodged(Act a) {
            return dodges.getOrDefault(a, 0.0);
        }

        void felt(Act a, boolean hit) {
            dodges.merge(a, hit ? -1.0 : 1.0, (x, y) -> Mth.clamp(x + y, 0, 5));
            if (!hit) return;
            dodges.replaceAll((k, v) -> v * 0.7);
            balked = 0;
        }

        /** Where they will be in so many ticks if they go on as they do: straight on, or round it when they circle close by. */
        Vec3 ahead(Vec3 round, double ticks) {
            double x = at.x - round.x, z = at.z - round.z, flat = Math.hypot(x, z);
            double out = (x * speed.x + z * speed.z) / Math.max(flat, 0.01), over = (x * speed.z - z * speed.x) / Math.max(flat, 0.01);
            if (flat > 5 || flat < 0.5 || Math.abs(out) > Math.abs(over)) return at.add(speed.scale(ticks));
            double a = Math.atan2(z, x) + Mth.clamp(over / flat * ticks, -3, 3), far = Mth.clamp(flat + out * ticks, 0.8, 8);
            return new Vec3(round.x + Math.cos(a) * far, at.y, round.z + Math.sin(a) * far);
        }
    }

    enum Kind { NOISE, SMELL, BLOW }

    /** A place it believes something to be at; {@code sure} from 0 to 1 when it came. */
    record Guess(Vec3 at, double sure, long since, Kind kind) {
        double now(long time) {
            return sure * Math.max(0, 1 - (time - since) / 700.0);
        }
    }

    private static final class Fooled {
        final Vec3 at;
        double times;
        long last;

        Fooled(Vec3 at) {
            this.at = at;
        }
    }

    /** How far a sound of each kind carries, in blocks; the others not at all. */
    private static final Map<Holder<GameEvent>, Integer> CARRY = new HashMap<>();
    static {
        CARRY.put(GameEvent.STEP, 11);
        CARRY.put(GameEvent.HIT_GROUND, 15);
        CARRY.put(GameEvent.SWIM, 9);
        CARRY.put(GameEvent.SPLASH, 18);
        CARRY.put(GameEvent.BLOCK_PLACE, 17);
        CARRY.put(GameEvent.BLOCK_DESTROY, 24);
        CARRY.put(GameEvent.BLOCK_OPEN, 20);
        CARRY.put(GameEvent.BLOCK_CLOSE, 20);
        CARRY.put(GameEvent.BLOCK_ACTIVATE, 14);
        CARRY.put(GameEvent.BLOCK_DEACTIVATE, 14);
        CARRY.put(GameEvent.CONTAINER_OPEN, 13);
        CARRY.put(GameEvent.CONTAINER_CLOSE, 13);
        CARRY.put(GameEvent.PROJECTILE_LAND, 30);
        CARRY.put(GameEvent.PROJECTILE_SHOOT, 15);
        CARRY.put(GameEvent.EXPLODE, 72);
        CARRY.put(GameEvent.LIGHTNING_STRIKE, 72);
        CARRY.put(GameEvent.PRIME_FUSE, 16);
        CARRY.put(GameEvent.NOTE_BLOCK_PLAY, 34);
        CARRY.put(GameEvent.JUKEBOX_PLAY, 30);
        CARRY.put(GameEvent.INSTRUMENT_PLAY, 72);
        CARRY.put(GameEvent.ENTITY_DAMAGE, 18);
        CARRY.put(GameEvent.ENTITY_DIE, 20);
        CARRY.put(GameEvent.ENTITY_PLACE, 14);
        CARRY.put(GameEvent.EAT, 8);
        CARRY.put(GameEvent.DRINK, 6);
        CARRY.put(GameEvent.EQUIP, 6);
        CARRY.put(GameEvent.TELEPORT, 22);
        CARRY.put(GameEvent.ELYTRA_GLIDE, 10);
    }
    private static final int SPELL_CARRIES = 24;
    private static final double SIGHT = 56;

    /** The dragons in loaded chunks, for the sounds to be told to; each for itself, since entities count as equal by their number alone. */
    static final Set<LabyrinthDragonEntity> LISTENING = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

    private final LabyrinthDragonEntity dragon;
    final Map<UUID, Quarry> quarries = new LinkedHashMap<>();
    private final Map<UUID, Flight> flights = new HashMap<>();
    private Guess guess;
    private final List<Fooled> fooled = new ArrayList<>();
    private long blindUntil, clearUntil;
    private int blinded;
    /** Where its eye is put to an opening, or null. */
    Vec3 eyeAt;
    /** How near sleep's end it is; it wakes at 1. */
    double stirred;
    private Vec3 stirredBy;

    DragonSenses(LabyrinthDragonEntity dragon) {
        this.dragon = dragon;
    }

    private long now() {
        return dragon.level().getGameTime();
    }

    // ------------------------------------------------------------------------------------------------ sight

    void tick() {
        long now = now();
        if (stirred > 0) stirred = Math.max(0, stirred - 0.004);
        if (flights(now) || (dragon.tickCount + dragon.getId()) % 4 == 0) look(now);
        if (dragon.tickCount % 20 == 7) {
            smell(now);
            spells();
            if (guess != null && guess.now(now) < 0.08) guess = null;
            fooled.removeIf(f -> now - f.last > f.times * 1800);
        }
    }

    /** Follows who is in the air on its ground. Whether anybody has taken off or come down just now. */
    private boolean flights(long now) {
        boolean news = false;
        for (Player p : dragon.level().players()) {
            if (!living(p) || !dragon.within(p.position())) {
                Flight gone = flights.remove(p.getUUID());
                news |= gone != null && gone.aloft;
                continue;
            }
            Flight f = flights.computeIfAbsent(p.getUUID(), id -> new Flight());
            boolean was = f.aloft;
            f.tick(p, now);
            news |= was != f.aloft;
        }
        if (dragon.tickCount % 200 == 0) flights.keySet().removeIf(id -> dragon.level().getPlayerByUUID(id) == null);
        return news;
    }

    /** Where someone is in the air now, whether it is awake to see it or not; null when nobody is. */
    Vec3 flier() {
        for (var f : flights.entrySet()) if (f.getValue().aloft && dragon.level().getPlayerByUUID(f.getKey()) instanceof Player p) return p.position();
        return null;
    }

    boolean aloft(Entity e) {
        Flight f = flights.get(e.getUUID());
        return f != null && f.aloft;
    }

    /** Whether it could take that creature for prey at all. */
    private boolean living(LivingEntity e) {
        return e.isAlive() && !e.isSpectator() && e != dragon && e.level() == dragon.level() && !(e instanceof Player p && p.getAbilities().invulnerable);
    }

    /** Whether it cares who that is: anyone on its ground, and past its border whoever stands close to it or has hurt it. */
    private boolean minds(LivingEntity e, Quarry q) {
        return living(e) && (dragon.within(e.position()) || e.distanceTo(dragon) < (q != null && q.seen ? 22 : 16) || q != null && q.anger > 0.5);
    }

    Vec3 eye() {
        if (eyeAt != null) return eyeAt;
        // the head may hang into a wall it stands close to: it sees from this side of it
        Vec3 head = dragon.part(DragonBody.Part.HEAD).middle(), over = dragon.position().add(0, 5.8, 0);
        HitResult wall = dragon.level().clip(new ClipContext(over, head, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, dragon));
        return wall.getType() == HitResult.Type.MISS ? head : wall.getLocation().lerp(over, 0.08);
    }

    private void look(long now) {
        boolean shut = now < blindUntil || dragon.asleep() || dragon.act() == Act.WAKE && dragon.actTick() < 40;
        Vec3 eye = eye(), gaze = dragon.gaze();
        Vec3 ahead = eyeAt != null && gaze != null ? gaze.subtract(eyeAt) : gaze != null ? gaze.subtract(dragon.position().add(0, 6, 0)) : DragonBody.turned(new Vec3(0, 0, 1), dragon.getYRot());
        ahead = ahead.normalize();
        for (Player p : dragon.level().players()) if (minds(p, null) && (p.distanceToSqr(dragon) < SIGHT * SIGHT || aloft(p))) quarries.computeIfAbsent(p.getUUID(), Quarry::new);
        var it = quarries.values().iterator();
        while (it.hasNext()) {
            Quarry q = it.next();
            LivingEntity e = body(q);
            if (e == null || !minds(e, q)) {
                // gone from the world: it still believes in them for a while
                q.seen = q.aloft = false;
                q.dead = e != null && !e.isAlive();
                if (now - Math.max(q.seenAt, q.feltAt) > 1200 || e != null) it.remove();
                continue;
            }
            // nobody flies over its city unnoticed, however far off, behind whatever wall and whichever way it looks
            boolean up = !shut && aloft(e), down = !shut && q.aloft && !up;
            q.aloft = up;
            if (down) {
                // the last it knows for sure is where they came down; from there on it has only its eyes and ears
                q.at = e.position();
                q.speed = Vec3.ZERO;
                q.before = null;
                q.seenAt = now;
            }
            double clear = shut ? 0 : up ? 2 : seen(e, eye, ahead, q);
            if (clear > 0) q.notice = Math.min(2, q.notice + clear);
            else q.notice = Math.max(0, q.notice - (q.notice >= 1 ? 0.25 : 0.06));
            q.seen = clear > 0 && q.notice >= 1;
            if (q.seen) {
                Vec3 at = e.position();
                if (q.before != null) q.speed = q.speed.lerp(at.subtract(q.before).scale(1.0 / Math.max(1, now - q.seenAt)), 0.6);
                if (q.speed.length() > (up ? 3 : 1.2)) q.speed = Vec3.ZERO;
                q.before = at;
                q.at = at;
                q.tall = e.getBbHeight();
                q.seenAt = now;
            } else q.before = null;
            q.anger *= 0.9985;
            if (q.notice <= 0 && q.anger < 0.5 && now - Math.max(q.seenAt, q.feltAt) > 1200) it.remove();
        }
    }

    LivingEntity body(Quarry q) {
        return ((ServerLevel) dragon.level()).getEntity(q.id) instanceof LivingEntity e ? e : null;
    }

    /** How much of someone it makes out in one look, 0 when nothing. */
    private double seen(LivingEntity e, Vec3 eye, Vec3 ahead, Quarry q) {
        Vec3 mid = e.position().add(0, e.getBbHeight() * 0.5, 0), to = mid.subtract(eye);
        double d = to.length();
        boolean known = q.seen;
        // whoever runs about between its legs is felt, whichever way it looks
        if (!e.isShiftKeyDown() && dragon.getBoundingBox().inflate(0.4, 0, 0.4).intersects(e.getBoundingBox())) return 1;
        double range = SIGHT * e.getVisibilityPercent(dragon);
        if (e.isCurrentlyGlowing()) range = SIGHT;
        else {
            if (e.isShiftKeyDown() && !known) range *= 0.6;
            range *= Mth.lerp(light(mid), 0.45, 1);
            if (known) range *= 1.35;
        }
        if (d > range) return 0;
        // the corners of its eyes: narrower while it is at peace, and whoever stands under its nose is felt
        double cos = d < 0.1 ? 1 : to.scale(1 / d).dot(ahead), cone = eyeAt != null ? 0.1 : known ? -0.2 : dragon.mood() == Mood.CALM ? 0.42 : 0.2;
        boolean close = d < 5 && !e.isShiftKeyDown();
        if (cos < cone && !close) return 0;
        int open = 0;
        Vec3 side = new Vec3(-to.z, 0, to.x).normalize().scale(e.getBbWidth() * 0.45);
        double h = e.getBbHeight();
        Vec3[] points = {e.position().add(0, h * 0.9, 0), mid, e.position().add(0, h * 0.12, 0), mid.add(side), mid.subtract(side)};
        for (Vec3 p : points) if (sees(eye, p)) open++;
        if (open == 0) return 0;
        double keen = dragon.mood() == Mood.CALM ? 0.35 : 0.7;
        return known ? 1 : open / 5.0 * keen * (1.7 - d / range) * (cos < cone ? 0.5 : 1);
    }

    /** Glass, clouds and bars do not hide anyone. */
    boolean sees(Vec3 from, Vec3 to) {
        return dragon.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, dragon)).getType() == HitResult.Type.MISS;
    }

    private double light(Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        int lit = Math.max(dragon.level().getBrightness(LightLayer.BLOCK, p), dragon.level().getBrightness(LightLayer.SKY, p) - dragon.level().getSkyDarken());
        return Mth.clamp(lit / 10.0, 0, 1);
    }

    /** Dazzled or turned aside by a spell: for a while it sees nothing. The same light again and again does ever less. */
    void dazzle() {
        long now = now();
        if (now < clearUntil) return;
        blinded = now - clearUntil > 1200 ? 1 : blinded + 1;
        blindUntil = now + 70 / blinded;
        clearUntil = blindUntil + 40L * blinded * blinded;
        for (Quarry q : quarries.values()) { q.notice = 0; q.seen = q.aloft = false; }
    }

    boolean blind() {
        return now() < blindUntil;
    }

    // ------------------------------------------------------------------------------------------------ hearing

    static void onGameEvent(VanillaGameEvent e) {
        if (LISTENING.isEmpty() || !(e.getLevel() instanceof ServerLevel level)) return;
        Integer carries = CARRY.get(e.getVanillaEvent());
        if (carries == null) return;
        for (LabyrinthDragonEntity d : LISTENING.toArray(LabyrinthDragonEntity[]::new))
            if (d.level() == level && d.isAlive()) d.mind.senses.hear(e.getVanillaEvent(), e.getEventPosition(), carries, e.getContext());
    }

    private void hear(Holder<GameEvent> what, Vec3 at, double carries, GameEvent.Context by) {
        Entity e = by.sourceEntity();
        if (e == dragon || e instanceof DragonPart part && part.getParent() == dragon) return;
        if (by.affectedState() != null && by.affectedState().is(BlockTags.DAMPENS_VIBRATIONS)) return;
        if (e != null) {
            if (e.isSpectator() || e instanceof Player p && p.getAbilities().invulnerable || e.dampensVibrations()) return;
            if (what == GameEvent.STEP || what == GameEvent.HIT_GROUND || what == GameEvent.SWIM) {
                if (e.isSteppingCarefully()) return;
                if (e.isSprinting()) carries *= 1.8;
            }
            // beasts and birds are about all the time
            if (!(e instanceof Player) && !(e instanceof Projectile) && !quarries.containsKey(e.getUUID()) && carries < 60) carries *= 0.35;
        }
        Entity maker = e instanceof TraceableEntity t && !(e instanceof LivingEntity) ? null : e;
        noise(at, carries, maker);
    }

    /** A sound at a place, that carries so far. {@code maker} only tells it from those it has in sight. */
    void noise(Vec3 at, double carries, Entity maker) {
        if (!dragon.within(at)) return;
        Vec3 ear = eye();
        double d = at.distanceTo(ear);
        if (d >= carries) return;
        if (!sees(ear, at.add(0, 0.3, 0))) carries *= 0.8;
        double strong = 1 - d / carries;
        if (strong <= 0) return;
        if (dragon.asleep()) {
            // quiet things only make it stir
            double stir = carries >= 20 ? strong * carries / 22 : strong * 0.22;
            stirred += stir;
            stirredBy = at;
            return;
        }
        if (maker != null) {
            Quarry q = quarries.get(maker.getUUID());
            if (q != null && q.seen) return;
            if (q != null) {
                q.heard = at;
                q.heardAt = now();
            }
        }
        RandomSource r = dragon.getRandom();
        double off = d * 0.1 * (1.2 - strong);
        Vec3 heard = at.add(r.nextGaussian() * off, 0, r.nextGaussian() * off);
        double sure = Math.min(0.95, 0.3 + strong * 0.6) * Math.pow(0.55, fooledAt(at));
        believe(new Guess(heard, sure, now(), Kind.NOISE));
    }

    private void spells() {
        ServerLevel level = (ServerLevel) dragon.level();
        for (ActiveSpell s : GlyphService.activeSpells(level))
            if (s.age() <= 20 && s.program.origin().distanceToSqr(dragon.position()) < SPELL_CARRIES * SPELL_CARRIES) noise(s.program.origin(), SPELL_CARRIES, null);
    }

    Vec3 woken() {
        Vec3 by = stirredBy;
        stirredBy = null;
        return by;
    }

    // ------------------------------------------------------------------------------------------------ smell and blows

    private void smell(long now) {
        if (dragon.asleep()) return;
        Vec3 nose = eye();
        for (ItemEntity i : dragon.level().getEntitiesOfClass(ItemEntity.class, new AABB(nose, nose).inflate(13, 9, 13), i -> i.getItem().has(DataComponents.FOOD))) {
            believe(new Guess(i.position(), 0.3 * Math.pow(0.4, fooledAt(i.position())), now, Kind.SMELL));
            break;
        }
        InkScent.Spot spot = InkScent.near(dragon.level(), nose, 22, InkScent.FRESH);
        if (spot != null && spot.color() == BrushbuddyEntity.tailColor(InkType.BLOOD) && dragon.within(spot.at()))
            believe(new Guess(spot.at(), 0.35 * Math.pow(0.5, fooledAt(spot.at())), now, Kind.SMELL));
    }

    /**
     * Struck by someone. By touch it knows who stands by it, and whence an arrow came roughly; but not who is behind a spell or
     * a blast, nor where they are. Returns whom it blames, or null when it knows only the place it was struck at.
     */
    Quarry struck(LivingEntity by, Entity with, Vec3 from, float amount) {
        if (by == null || !living(by)) {
            if (from != null) believe(new Guess(from, 0.5, now(), Kind.BLOW));
            return null;
        }
        Quarry q = quarries.computeIfAbsent(by.getUUID(), Quarry::new);
        // the grudge is kept for when it does see them
        q.anger = Math.min(60, q.anger + amount);
        if (q.seen) { q.feltAt = now(); return q; }
        double d = by.distanceTo(dragon);
        boolean touch = d < 7;
        if (!touch && !(with instanceof Projectile)) {
            believe(new Guess(with == null || with == by ? dragon.position() : with.position(), 0.5, now(), Kind.BLOW));
            return null;
        }
        RandomSource r = dragon.getRandom();
        double off = touch ? 0 : Mth.clamp(r.nextGaussian(), -1.5, 1.5) * 0.15, far = touch ? 1 : 1 + Mth.clamp(r.nextGaussian(), -1.5, 1.5) * 0.18;
        Vec3 felt = dragon.position().add(by.position().subtract(dragon.position()).multiply(far, 1, far).yRot((float) off));
        // a second arrow from there makes it surer
        q.at = !touch && now() - q.feltAt < 60 ? q.at.lerp(felt, 0.4) : felt;
        q.feltAt = now();
        q.speed = Vec3.ZERO;
        if (touch) q.notice = 1;
        believe(new Guess(q.at, 0.9, now(), Kind.BLOW));
        return q;
    }

    /** Roused by someone up there: once it is on its feet it goes to see. */
    void roused(Vec3 at) {
        believe(new Guess(at, 0.95, now(), Kind.NOISE));
    }

    private void believe(Guess g) {
        if (g.sure < 0.1) return;
        if (guess == null || g.sure >= guess.now(now()) * 0.85) guess = g;
    }

    Guess guess() {
        return guess;
    }

    void drop() {
        guess = null;
    }

    // ------------------------------------------------------------------------------------------------ being fooled

    /** How often it came to about there and found nobody. */
    double fooledAt(Vec3 at) {
        double all = 0;
        for (Fooled f : fooled) if (f.at.distanceToSqr(at) < 81) all += f.times;
        return all;
    }

    void nothingAt(Vec3 at) {
        Fooled f = fooled.stream().filter(o -> o.at.distanceToSqr(at) < 25).findFirst().orElse(null);
        if (f == null) fooled.add(f = new Fooled(at));
        f.times = Math.min(6, f.times + 1);
        f.last = now();
        if (fooled.size() > 24) fooled.removeFirst();
    }

    /** Someone was there after all: it believes that place again. */
    void someoneAt(Vec3 at) {
        fooled.removeIf(f -> f.at.distanceToSqr(at) < 81);
    }
}
