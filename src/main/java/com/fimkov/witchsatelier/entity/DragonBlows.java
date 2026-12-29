package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The dragon's blows. Each is seen coming for as long as its act says; until shortly before it falls the dragon still leads
 * its mark, then the aim is fixed and can be stepped out of. A swing strikes each creature once and never through a wall.
 */
final class DragonBlows {
    /** Ticks before the blow when the aim is fixed. */
    static final int FIXED = 6;
    private static final double SWAY = 1;

    private final LabyrinthDragonEntity dragon;
    private Act blow;
    /** {@code aims}: it falls where it is meant to, and not on whatever its swing passes. */
    private boolean left, judged, hitMark, aims;
    private DragonSenses.Quarry mark;
    private Vec3 aim = Vec3.ZERO;
    /** Where someone in the air was to be when it left the ground: the neck makes up for a little, not for another course. */
    private Vec3 meant = Vec3.ZERO;
    /** Outside a window it claws into: the blow is felt from there. */
    private Vec3 through;
    /** A blow at a place and not at someone: the aim does not follow them. */
    private boolean roof, fixed;
    private double lead;
    private final Set<Integer> struck = new HashSet<>();
    /** Ticks until it may strike again. */
    int rest;
    /** The blow under way has struck somebody out of the air. */
    private boolean downed;
    /** What the last SMASH or TAIL broke. */
    int broke;

    DragonBlows(LabyrinthDragonEntity dragon) {
        this.dragon = dragon;
    }

    /** Begins a blow at someone (or, with no {@code mark}, at a place). */
    void begin(Act act, boolean left, DragonSenses.Quarry mark, Vec3 aim) {
        blow = act;
        this.left = left;
        this.mark = mark;
        this.aim = aim;
        through = null;
        roof = fixed = false;
        judged = hitMark = false;
        broke = 0;
        aims = act == Act.SNAP || act == Act.SMASH || act == Act.SNATCH;
        meant = aim;
        struck.clear();
        // it does not always lead by the same: someone who keeps turning back is caught by the blow that does not lead
        lead = mark != null && mark.dodged(act) > 0 && dragon.getRandom().nextBoolean() ? 0.15 : 0.75 + dragon.getRandom().nextDouble() * 0.35;
        dragon.gaze(held());
        dragon.act(act, left);
    }

    /** Where the blow would fall as it stands now: neither neck nor feet reach round behind it, whatever they are meant for. */
    private Vec3 held() {
        if (blow == Act.SNAP || blow == Act.SNATCH) {
            Vec3 from = from();
            return from.add(DragonBody.turned(DragonBody.before(DragonBody.own(aim.subtract(from), dragon.getYRot()), DragonBody.SNAP_SIDE), dragon.getYRot()));
        }
        if (blow != Act.SMASH) return aim;
        Vec3 feet = dragon.position(), own = DragonBody.own(aim.subtract(feet), dragon.getYRot());
        // what is under its own feet it can always stamp through
        if (roof && Math.hypot(own.x, own.z) < 2.5) return aim;
        return feet.add(DragonBody.turned(DragonBody.before(own, DragonBody.SMASH_SIDE), dragon.getYRot()));
    }

    /** A claw put in at an opening, felt from {@code outside} of it. */
    void clawInto(DragonSenses.Quarry mark, Vec3 hole, Vec3 outside) {
        begin(Act.CLAW, dragon.getRandom().nextBoolean(), null, hole);
        this.mark = mark;
        through = outside;
    }

    /** Both feet brought down on a roof or a perch; what is under its own feet may go too. */
    void smashAt(DragonSenses.Quarry mark, Vec3 at, boolean roof) {
        begin(Act.SMASH, false, null, at);
        this.mark = mark;
        this.roof = roof;
        fixed = true;
    }

    boolean striking() {
        return blow != null;
    }

    private Vec3 from() {
        return dragon.position().add(DragonBody.neckBase(dragon.getYRot()));
    }

    void tick() {
        if (rest > 0) rest--;
        if (!felled.isEmpty()) thrown(dragon.level().getGameTime());
        if (blow == null) return;
        if (dragon.act() != blow) {
            // thrown off, or done
            end();
            return;
        }
        int t = dragon.actTick();
        boolean follows = mark != null && mark.seen && through == null && !fixed && blow != Act.TAIL;
        if (follows && t < blow.hit - FIXED) {
            aim = mark.ahead(dragon.position(), (blow.hit - t) * lead).add(0, mark.tall * 0.5, 0);
            if (blow == Act.CLAW) dragon.gaze(aim);
            if (blow == Act.SNATCH) {
                Vec3 off = aim.subtract(meant);
                aim = off.length() > SWAY ? meant.add(off.normalize().scale(SWAY)) : aim;
            }
        }
        if (blow != Act.TAIL && blow != Act.SNATCH && t < blow.hit - FIXED) dragon.way.turn(aim, blow == Act.SNAP ? 5 : 4);
        if (aims && t <= blow.hit) dragon.gaze(held());
        ServerLevel level = (ServerLevel) dragon.level();
        switch (blow) {
            case SNAP -> { if (t == blow.hit) snap(level); }
            case SNATCH -> { if (t == blow.hit) snatch(level); }
            case CLAW -> { if (t >= blow.hit && t < blow.hit + 4) claw(level, t - blow.hit); }
            case TAIL -> { if (t >= blow.hit && t < blow.hit + DragonBody.SWEEP_TICKS) tail(level, t); }
            case SMASH -> { if (t == blow.hit) smash(level); }
            default -> {}
        }
        if (t == blow.hit) dragon.sound(blow == Act.SNAP || blow == Act.SNATCH ? ModSounds.DRAGON_SNAP : blow == Act.SMASH ? ModSounds.DRAGON_STEP : ModSounds.DRAGON_SWING, 2.5f, blow == Act.SMASH ? 0.55f : 1);
        if (t == blow.hit + DragonBody.SWEEP_TICKS + 1) judge();
    }

    /** What came of it is remembered for whoever it was meant for. */
    private void judge() {
        if (judged) return;
        judged = true;
        if (mark == null) return;
        mark.felt(blow, hitMark);
        LivingEntity e = dragon.mind.senses.body(mark);
        if (hitMark || broke > 0) mark.vain = 0;
        else if (e != null && !clear((ServerLevel) dragon.level(), from(), e)) mark.vain++;
    }

    private void end() {
        blow = null;
        // no beat to count on; after a miss it takes a moment longer
        rest = 8 + dragon.getRandom().nextInt(22) + (hitMark ? 10 : 6) + (dragon.mind.careful() ? 14 : 0);
        // someone lies there who has just come down hard: it savours that, and they have the time to get up and run
        if (downed) rest += 45;
        downed = false;
        through = null;
        roof = false;
        mark = null;
    }

    /** Whether the last SNAP has gone out and the head is not yet back: then a blow to it tells. */
    boolean open() {
        return dragon.act() == Act.SNAP && dragon.actTick() > Act.SNAP.hit;
    }

    // ------------------------------------------------------------------------------------------------ the four

    private void snap(ServerLevel level) {
        Vec3 from = from(), way = held().subtract(from);
        if (way.length() > DragonBody.REACH) way = way.normalize().scale(DragonBody.REACH);
        Vec3 to = from.add(way);
        HitResult wall = clip(level, from, to);
        if (wall.getType() != HitResult.Type.MISS) to = wall.getLocation().subtract(way.normalize().scale(0.6));
        Vec3 jaws = to, back = to.subtract(way.normalize().scale(Math.min(2.5, way.length())));
        for (LivingEntity e : near(level, new AABB(back, jaws).inflate(2.4)))
            if (distance(e, back, jaws) < 1.5 && clear(level, jaws, e)) strike(e, 1, way.normalize().scale(0.9), 0.35);
    }

    /** Jaws and forefeet together, on whoever is up there before it. */
    private void snatch(ServerLevel level) {
        Vec3 from = from(), way = held().subtract(from);
        if (way.length() > DragonBody.REACH) way = way.normalize().scale(DragonBody.REACH);
        Vec3 jaws = from.add(way), back = jaws.subtract(way.normalize().scale(Math.min(3, way.length())));
        for (LivingEntity e : near(level, new AABB(back, jaws).inflate(3)))
            if (distance(e, back, jaws) < 1.7 && clear(level, from, e)) strike(e, 0.9f, way.multiply(1, 0, 1).normalize().scale(0.5), 0);
    }

    private void claw(ServerLevel level, int k) {
        if (through != null) {
            if (k != 1) return;
            for (LivingEntity e : near(level, new AABB(aim, aim).inflate(2.6)))
                if (e.getBoundingBox().distanceToSqr(aim) < 2.2 * 2.2 && clear(level, through, e)) strike(e, 0.8f, Vec3.ZERO, 0.1);
            return;
        }
        Vec3 feet = dragon.position();
        float side = left ? 1 : -1;
        // from its own side across to the other
        double a = side * (75 - 37 * k), b = side * (75 - 37 * (k + 1));
        for (LivingEntity e : near(level, dragon.getBoundingBox().inflate(6, 4, 6))) {
            Vec3 own = DragonBody.own(e.position().subtract(feet), dragon.getYRot());
            double at = Math.atan2(own.x, own.z) * Mth.RAD_TO_DEG, far = Math.hypot(own.x, own.z) - e.getBbWidth() / 2;
            if (far > 7.6 || own.y > 4.5 || own.y + e.getBbHeight() < -3 || at > Math.max(a, b) + 6 || at < Math.min(a, b) - 6) continue;
            if (!clear(level, feet.add(0, Mth.clamp(own.y + 1, 1.2, 5), 0), e)) continue;
            strike(e, 0.85f, DragonBody.turned(new Vec3(-side * 0.8, 0, 0.6), dragon.getYRot()), 0.25);
        }
    }

    private void tail(ServerLevel level, int t) {
        Vec3 feet = dragon.position(), root = feet.add(DragonBody.turned(new Vec3(0, 1.2, DragonBody.HIP_Z - 1), dragon.getYRot()));
        double a = DragonBody.sweep(t, left), b = DragonBody.sweep(t + 1, left);
        for (LivingEntity e : near(level, new AABB(root, root).inflate(DragonBody.TAIL, 2.5, DragonBody.TAIL))) {
            Vec3 own = DragonBody.own(e.position().subtract(root), dragon.getYRot());
            double at = Math.atan2(own.x, -own.z) * Mth.RAD_TO_DEG, far = Math.hypot(own.x, own.z) - e.getBbWidth() / 2, feetUp = e.getY() - feet.y;
            // it comes round low: whoever is over it is not struck
            if (far > DragonBody.TAIL - 1 || feetUp > 1.9 || feetUp + e.getBbHeight() < 0 || at > Math.max(a, b) + 7 || at < Math.min(a, b) - 7) continue;
            if (!clear(level, root, e)) continue;
            Vec3 along = e.position().subtract(root).multiply(1, 0, 1).normalize();
            strike(e, 0.8f, along.scale(0.6).add(new Vec3(along.z, 0, -along.x).scale(left ? 0.9 : -0.9)), 0.4);
        }
        if (t % 2 == 0) {
            double r = (a + b) / 2 * Mth.DEG_TO_RAD;
            Vec3 at = root.add(DragonBody.turned(new Vec3(Math.sin(r) * 7.5, 0, -Math.cos(r) * 7.5), dragon.getYRot()));
            if (broke < 24) broke += DragonBreak.blow(level, dragon, at, 1.7, 8, feet.y - 0.01, mark != null);
        }
    }

    private void smash(ServerLevel level) {
        Vec3 feet = dragon.position(), from = feet.add(0, 4.5, 0);
        Vec3 to = held(), flat = to.subtract(feet).multiply(1, 0, 1);
        // reared up it reaches so high and no higher, and a blow down a shaft ends at its rim
        double deep = Mth.clamp(to.y, feet.y - (roof ? 8 : 2.5), feet.y + 10);
        Vec3 at = flat.length() > 8.5 ? feet.add(flat.normalize().scale(8.5)).add(0, deep - feet.y, 0) : new Vec3(to.x, deep, to.z);
        double lowest = roof ? at.y - 3.4 : feet.y - 0.01;
        // where the feet come down only counts if they get there: not behind a wall
        Vec3 down = new Vec3(at.x, Math.max(at.y, feet.y) + 1.2, at.z);
        boolean lands = clip(level, from, down).getType() == HitResult.Type.MISS;
        for (LivingEntity e : near(level, new AABB(at, at).inflate(5, 3, 5))) {
            if (!roof && e.getY() + e.getBbHeight() < feet.y - 3) continue;
            double d = e.position().distanceTo(new Vec3(at.x, Mth.clamp(e.getY(), at.y - 2, at.y + 2), at.z));
            if (d > 4.8 || d > 3 && !e.onGround() || !(lands && clear(level, down, e)) && !clear(level, from, e)) continue;
            Vec3 out = e.position().subtract(at).multiply(1, 0, 1);
            strike(e, d < 3 ? 1.05f : 0.5f, out.lengthSqr() < 0.01 ? Vec3.ZERO : out.normalize().scale(0.5), 0.45);
        }
        broke = DragonBreak.blow(level, dragon, at, 2.9, DragonBreak.MOST, lowest, mark != null);
        dust(level, at);
    }

    /** Whoever is before it as it goes through a wall is thrown aside, each once. */
    void trample(Vec3 dir) {
        if (dragon.act() != Act.BARGE) return;
        if (dragon.actTick() < 2) struck.clear();
        ServerLevel level = (ServerLevel) dragon.level();
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        for (LivingEntity e : near(level, dragon.getBoundingBox().contract(0, 2, 0).inflate(0.3, 0, 0.3).expandTowards(dir.scale(1.6)))) {
            Vec3 to = e.position().subtract(dragon.position());
            if (to.dot(dir) < 0 || !clear(level, dragon.position().add(0, 2, 0), e)) continue;
            strike(e, 0.55f, dir.scale(0.6).add(side.scale(to.dot(side) < 0 ? -0.6 : 0.6)), 0.4);
        }
    }

    /** Whether what it has come down on is a roof: over hollow room, and nowhere thicker than two blocks. */
    private boolean roofed(ServerLevel level, Vec3 feet) {
        int held = 0, hollow = 0;
        net.minecraft.core.BlockPos.MutableBlockPos p = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            int bx = Mth.floor(feet.x) + x, by = Mth.floor(feet.y - 0.6), bz = Mth.floor(feet.z) + z;
            if (level.getBlockState(p.set(bx, by, bz)).getCollisionShape(level, p).isEmpty()) continue;
            held++;
            for (int k = 1; k <= 2; k++) if (level.getBlockState(p.set(bx, by - k, bz)).isAir() && level.getBlockState(p.set(bx, by - k - 1, bz)).isAir()) { hollow++; break; }
        }
        return hollow > 8 && hollow * 2 > held;
    }

    /** It has come down from a leap or a fall; when {@code heavy}, whoever is under it or close by feels it, and what holds only an edge of it gives way. */
    void landing(boolean heavy, double fell) {
        ServerLevel level = (ServerLevel) dragon.level();
        Vec3 feet = dragon.position();
        struck.clear();
        if (heavy && dragon.mood() != LabyrinthDragonEntity.Mood.CALM) {
            DragonSenses.Quarry was = mark;
            for (LivingEntity e : near(level, dragon.getBoundingBox().inflate(1.8, 0.5, 1.8))) {
                Vec3 out = e.position().subtract(feet).multiply(1, 0, 1);
                if (e.getY() > feet.y + 3 || !clear(level, feet.add(0, 1.5, 0), e)) continue;
                strike(e, 0.7f, out.lengthSqr() < 0.01 ? Vec3.ZERO : out.normalize().scale(0.8), 0.4);
            }
            mark = was;
        }
        int held = 0;
        boolean weak = false;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            net.minecraft.core.BlockPos p = net.minecraft.core.BlockPos.containing(feet.x + x, feet.y - 0.6, feet.z + z);
            BlockState s = level.getBlockState(p);
            if (s.getCollisionShape(level, p).isEmpty()) continue;
            held++;
            float hard = s.getDestroySpeed(level, p);
            weak |= hard >= 0 && hard < 0.6f && !s.hasBlockEntity() && level.getBlockState(p.below()).isAir();
        }
        // a roof holds a hop, mostly; it does not hold that weight coming down from above the houses
        if (heavy && dragon.mood() != LabyrinthDragonEntity.Mood.CALM && fell > 2 && (fell > 8 || dragon.getRandom().nextInt(3) == 0) && roofed(level, feet)
                && DragonBreak.blow(level, dragon, feet.add(0, -0.9, 0), 3.3, DragonBreak.MOST, feet.y - 3.1, false) > 0) dragon.mind.fellIn();
        else if (held > 0 && held < 5 || weak) DragonBreak.blow(level, dragon, feet.add(0, -1, 0), held < 5 ? 3 : 1.9, held < 5 ? 24 : 12, feet.y - 4, false);
        dust(level, feet);
    }

    private void dust(ServerLevel level, Vec3 at) {
        net.minecraft.core.BlockPos p = net.minecraft.core.BlockPos.containing(at.x, at.y - 0.5, at.z);
        BlockState s = level.getBlockState(p);
        if (!s.isAir() && s.getFluidState().isEmpty()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), at.x, at.y + 0.2, at.z, 60, 1.8, 0.2, 1.8, 0.2);
    }

    // ------------------------------------------------------------------------------------------------ what a blow does

    private Iterable<LivingEntity> near(ServerLevel level, AABB in) {
        return level.getEntitiesOfClass(LivingEntity.class, in, e -> e != dragon && e.isAlive() && !e.isSpectator()
                && !(e instanceof Player p && p.getAbilities().invulnerable) && !(e instanceof LabyrinthDragonEntity));
    }

    private static double distance(LivingEntity e, Vec3 a, Vec3 b) {
        AABB box = e.getBoundingBox();
        double least = Double.MAX_VALUE;
        for (int i = 0; i <= 4; i++) least = Math.min(least, box.distanceToSqr(a.lerp(b, i / 4.0)));
        return Math.sqrt(least);
    }

    private HitResult clip(ServerLevel level, Vec3 a, Vec3 b) {
        return level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, dragon));
    }

    /** Whether nothing solid stands between: to its head, its middle or its feet. */
    boolean clear(ServerLevel level, Vec3 from, LivingEntity e) {
        for (double h : new double[]{0.85, 0.5, 0.1})
            if (clip(level, from, e.position().add(0, e.getBbHeight() * h, 0)).getType() == HitResult.Type.MISS) return true;
        return false;
    }

    private void strike(LivingEntity e, float part, Vec3 push, double up) {
        if (!struck.add(e.getId())) return;
        if (mark != null && e.getUUID().equals(mark.id)) hitMark = true;
        DamageSource by = dragon.damageSources().mobAttack(dragon);
        boolean shield = e.isDamageSourceBlocked(by), aloft = e instanceof ServerPlayer && dragon.mind.senses.aloft(e);
        // the ground deals out the rest
        if (aloft) part *= 0.65f;
        float hurt = (float) (dragon.getAttributeValue(Attributes.ATTACK_DAMAGE) * part * ServerConfig.get(ServerConfig.DRAGON_DAMAGE));
        boolean hit = hurt > 0 && e.hurt(by, hurt);
        if (!hit && !shield) return;
        // a shield takes the blow, but not the whole weight of it; both feet on it beat it down
        if (shield && blow == Act.SMASH && e instanceof Player p) p.disableShield();
        if (aloft) { fell((ServerPlayer) e, push); return; }
        double k = (shield ? 0.5 : 1) * (1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        if (k <= 0) return;
        Vec3 v = e.getDeltaMovement();
        e.setDeltaMovement(v.x * 0.3 + push.x * k, Math.max(v.y, up * k), v.z * 0.3 + push.z * k);
        e.hurtMarked = true;
    }

    /** Someone it has struck out of the air, and how long yet they are thrown down. */
    private record Felled(ServerPlayer who, Vec3 speed, long until) {}
    private final List<Felled> felled = new ArrayList<>();
    /** Who was struck down when: that fall hurts, but it does not finish what the blow has left. */
    private static final Map<UUID, Long> STRUCK_DOWN = new HashMap<>();
    /** Blocks such a fall counts for at most. */
    private static final float FALL = 8;

    /** Whatever held them up is broken off, and down they go. */
    private void fell(ServerPlayer p, Vec3 push) {
        ServerLevel level = p.serverLevel();
        for (ActiveSpell s : GlyphService.activeSpells(level)) if (p.getUUID().equals(s.caster) && (s.worn || s.handheld)) GlyphService.stop(level, s);
        p.stopUsingItem();
        p.stopFallFlying();
        p.stopRiding();
        p.removeEffect(MobEffects.LEVITATION);
        p.removeEffect(MobEffects.SLOW_FALLING);
        long now = level.getGameTime();
        STRUCK_DOWN.values().removeIf(t -> now - t > 400 || now < t);
        STRUCK_DOWN.put(p.getUUID(), now);
        p.resetFallDistance();
        downed = true;
        // the flier's own game moves them, and hears of the broken flight a moment later than of the throw
        felled.add(new Felled(p, new Vec3(push.x, -0.8, push.z), now + 3));
        thrown(now);
    }

    void thrown(long now) {
        felled.removeIf(f -> {
            if (now > f.until || f.who.isRemoved() || f.who.onGround()) return true;
            f.who.setDeltaMovement(f.speed);
            f.who.hurtMarked = true;
            return false;
        });
    }

    static void onFall(LivingFallEvent e) {
        Long at = e.getEntity() instanceof ServerPlayer p ? STRUCK_DOWN.remove(p.getUUID()) : null;
        if (at != null && e.getEntity().level().getGameTime() - at < 200) e.setDistance(Math.min(e.getDistance(), FALL));
    }
}
