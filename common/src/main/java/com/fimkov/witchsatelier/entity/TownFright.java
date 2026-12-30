package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.SpellHits;
import com.fimkov.witchsatelier.spell.SpellProgram;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/** What one of the people of Kalhn does while somebody attacks the town (see {@link TownAlarm}). */
final class TownFright extends Goal {
    private static final int NONE = 0, GUARD = 1, HIDE = 2, FLEE = 3, DUCK = 4;
    /** What they cast: all of it magic the Pact allows. OUT is the wind that carries an attacker out of the town. */
    private static final int GUST = 1, WARD = 2, OUT = 3, BOLTS = 4, WHIP = 5, SLASH = 6, SPEAR = 7, NEEDLES = 8;
    /** The spells each of them is at home with: two of these, by who they are. */
    private static final int[] KNOWN = {BOLTS, SLASH, SPEAR, NEEDLES, WHIP};
    /** An attacker with no more health than this is seen off, and so is one who holds out this long. */
    static final float WORN = 6;
    static final int PATIENCE = 900;
    /** From the first stroke of the pen to the spell, and to the end of the gesture. */
    static final int STROKE = 10, CAST = 26;

    private final TownWitchEntity me;
    private LivingEntity foe;
    private int part, left, delay, cool, casting = -1, spell, calling = -1, at, rethink, tries, warded, fought, side = 1, last;
    private boolean there, called, closed;
    private Vec3 mark;
    private TownWitchEntity behind;
    private List<BlockPos> way = List.of();
    /** How many spells they have cast, for the tests. */
    int casts;

    TownFright(TownWitchEntity me) {
        this.me = me;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    boolean on() { return foe != null && left > 0; }

    boolean guards() { return on() && part == GUARD; }

    boolean hides() { return on() && part != GUARD; }

    /** The danger is past; they stay on their guard a moment longer. */
    void over() { left = Math.min(left, 70); }

    LivingEntity foe() { return on() ? foe : null; }

    /** The noise reaches them, {@code delay} ticks before they have taken it in. */
    void hear(LivingEntity by, boolean guard, int delay) {
        boolean fresh = !on();
        if (fresh || foe != by) foe = by;
        left = 420 + me.getRandom().nextInt(160);
        if (guard && part != GUARD || fresh) {
            part = guard ? GUARD : me.trades() && me.distanceToSqr(by) > 9 ? DUCK : FLEE;
            there = false;
            behind = null;
            way = List.of();
        }
        if (fresh) { this.delay = delay; cool = 0; casting = calling = -1; fought = 0; called = closed = false; }
    }

    @Override
    public boolean canUse() { return on(); }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void start() {
        me.unsettle();
        me.getNavigation().stop();
    }

    @Override
    public void stop() {
        foe = null;
        part = NONE;
        me.getNavigation().stop();
        me.unsettle();
        me.act(TownWitchEntity.RELIEF, 54);
        me.rest(50);
    }

    private void act(int act) { if (me.act() != act) me.act(act, 9999); }

    private void face(Vec3 to, float turn) {
        float yaw = (float) Math.toDegrees(Math.atan2(me.getX() - to.x, to.z - me.getZ()));
        me.setYRot(Mth.approachDegrees(me.getYRot(), yaw, turn));
        me.yBodyRot = me.getYRot();
        me.getLookControl().setLookAt(to.x, to.y, to.z, 40, 40);
    }

    @Override
    public void tick() {
        left--;
        double d = foe.level() == me.level() ? me.distanceTo(foe) : 99;
        if (!TownAlarm.foe(foe) || d > 70) left = Math.min(left, 60);
        if (delay > 0) {
            // the head comes round first; only then do they start
            if (me.isSleeping()) return;
            me.getLookControl().setLookAt(foe, 30, 30);
            if (--delay == 6) me.act(TownWitchEntity.STARTLE, 12);
            return;
        }
        if (me.isSleeping()) { me.rise(); me.act(TownWitchEntity.STARTLE, 14); delay = 14; return; }
        // the great lantern of the watch, as long as the one who called it is on their feet
        if (called && me.tower() != null && me.tickCount % 5 == 0) {
            Vec3 t = Vec3.atCenterOf(me.tower());
            far((ServerLevel) me.level(), Drawn.star(Sigil.LIGHT, 70f + 14 * Mth.sin(me.tickCount * 0.12f)), t.x, t.y, t.z, 1, 0, 0, 0);
            double a = me.tickCount * 0.09;
            // wide enough round it to be seen from the very foot of the tower
            for (int k = 0; k < 4; k++) far((ServerLevel) me.level(), Drawn.star(Sigil.LIGHT, 34f), t.x + Math.cos(a + k * Math.PI / 2) * 24, t.y - 8, t.z + Math.sin(a + k * Math.PI / 2) * 24, 1, 0.2, 0.2, 0.01);
        }
        switch (part) {
            case GUARD -> guard(d);
            case HIDE -> hide();
            case DUCK -> duck(d);
            default -> flee(d);
        }
    }

    // ------------------------------------------------------------------------------------------------ in between

    private void guard(double d) {
        me.posture(TownWitchEntity.STAND);
        if (!TownAlarm.foe(foe)) { me.getNavigation().stop(); act(TownWitchEntity.HALT); return; }
        if (warded > 0) warded--;
        fought++;
        // once they have met, an attacker who is thrown back is not run after
        if (d < 13) closed = true;
        if (casting >= 0) {
            me.getNavigation().stop();
            // the aim is taken a moment before the spell flies: whoever keeps moving is missed
            if (casting < STROKE - 3 || spell == OUT || spell == GUST || spell == WHIP) mark = foe.getBoundingBox().getCenter();
            face(mark, 30);
            if (++casting == STROKE) cast();
            if (casting >= CAST) { casting = -1; act(TownWitchEntity.HALT); }
            return;
        }
        if (calling >= 0) { call(); return; }
        boolean sees = me.hasLineOfSight(foe);
        if (me.getHealth() < 6) { part = FLEE; there = false; way = List.of(); return; }
        // the light over the roofs: one of them sends it up for the watch, or for the knights, while the others hold the attacker off
        if (d > 5 && me.tickCount % 10 == 0 && (TownAlarm.due(foe) || fought > 50 && me.tower() != null && !called && near(40, e -> e.fright().called) == null) && near(24, e -> e.fright().calling >= 0) == null) {
            calling = 0;
            me.getNavigation().stop();
            me.act(TownWitchEntity.SIGNAL, 9999);
            return;
        }
        if (cool > 0) cool--;
        if (cool <= 0 && sees && d < 16 && !(foe instanceof ServerPlayer p && TownWind.has(p))) {
            // one after the other, never all at once
            if (near(20, e -> e.fright().casting >= 0 && e.fright().casting < 14) != null) cool = 5 + me.getRandom().nextInt(6);
            else {
                spell = choose(d);
                if (spell == 0) { cool = 20; return; }
                last = spell;
                casting = 0;
                mark = foe.getBoundingBox().getCenter();
                me.act(spell == WHIP || spell == SLASH ? TownWitchEntity.LASH : TownWitchEntity.CAST, 9999);
                me.playSound(ModSounds.QUILL_SCRATCH.get(), 0.7f, 1.3f);
                cool = spell == GUST ? 34 + me.getRandom().nextInt(16) : 56 + me.getRandom().nextInt(44);
                side = me.getRandom().nextBoolean() ? 1 : -1;
                return;
            }
        }
        TownWitchEntity weak = near(16, e -> e.fright().hides());
        if (d < 3.2) {
            Vec3 off = me.position().subtract(foe.position()).multiply(1, 0, 1).normalize().scale(1.6).add(me.position());
            if (me.footing(off)) me.getMoveControl().setWantedPosition(off.x, me.getY(), off.z, 0.9);
        } else if (d > 7 && d < (closed ? 19 : 70) && (!sees || weak != null && weak.distanceTo(foe) < d + 1 || d > 11)) {
            // whoever is still in the way of the blows comes first
            if (me.tickCount % 8 == 0) me.getNavigation().moveTo(foe, 1.25);
            act(TownWitchEntity.RUN);
            return;
        } else {
            me.getNavigation().stop();
            // side by side, not one in the other
            TownWitchEntity by = near(1.7, e -> e.fright().guards());
            if (by != null) {
                Vec3 off = me.position().subtract(by.position()).multiply(1, 0, 1), line = foe.position().subtract(me.position()).multiply(1, 0, 1).normalize().yRot(Mth.HALF_PI);
                Vec3 to = me.position().add(line.scale(off.dot(line) > 0.02 || Math.abs(off.dot(line)) <= 0.02 && me.getId() > by.getId() ? 0.8 : -0.8));
                if (me.footing(to)) me.getMoveControl().setWantedPosition(to.x, me.getY(), to.z, 0.8);
            } else if (cool > 26 && weak == null) {
                // a few steps aside after a spell, not to be where the answer lands
                Vec3 to = me.position().add(foe.position().subtract(me.position()).multiply(1, 0, 1).normalize().yRot(Mth.HALF_PI).scale(side));
                if (me.footing(to)) me.getMoveControl().setWantedPosition(to.x, me.getY(), to.z, 0.75); else side = -side;
            }
        }
        face(foe.getEyePosition(), 20);
        act(TownWitchEntity.HALT);
    }

    private int choose(double d) {
        // whom the knights are to have, the town only keeps off
        boolean theirs = foe instanceof ServerPlayer p && (TownAlarm.due(p) || Taboo.huntOf(p) != 0 && !me.level().getEntitiesOfClass(KnightMoralisEntity.class, p.getBoundingBox().inflate(28), k -> k.isHunting(p)).isEmpty());
        if (!theirs && foe instanceof ServerPlayer p && !p.gameMode.isCreative() && (p.getHealth() <= WORN || fought > PATIENCE)) return OUT;
        if (d < 3.6) return GUST;
        if (TownAlarm.shoots(foe) && warded == 0 && near(6, e -> e.fright().warded > 60) == null) return WARD;
        if (theirs) return 0;
        int a = KNOWN[Math.floorMod(me.seed(), 5)], b = KNOWN[Math.floorMod(me.seed() / 5 + 1 + me.seed(), 5)];
        int s = last == a ? b : a;
        // the lash and the cut do not reach so far
        if (s == WHIP && d > 8.5) s = BOLTS;
        if (s == SLASH && d > 7) s = NEEDLES;
        return s;
    }

    /** From the hand, along the look. */
    private void shoot(ServerLevel l, Sigil element, SpellProgram.Form form, double radius, int ticks, boolean one, int bolts, int mods) {
        Vec3 look = mark.subtract(me.getEyePosition()).normalize(), hand = me.getEyePosition().add(look.scale(0.9)).subtract(0, 0.25, 0);
        me.setXRot((float) -Math.toDegrees(Math.asin(look.y)));
        me.setYHeadRot((float) Math.toDegrees(Math.atan2(-look.x, look.z)));
        GlyphService.startSpell(l, null, new SpellProgram(element, null, form, false, hand, look, look, radius, 1, ticks, one, false, false, 0, bolts, 0, false, 0).withMods(mods), me.getUUID(), true);
    }

    /** The wind that takes them out, to the landing before the gate; without one, as far off as they can be seen. */
    private void out(ServerLevel l) {
        if (!(foe instanceof ServerPlayer p)) return;
        BlockPos to = me.landing();
        if (to == null) {
            Vec3 off = foe.position().subtract(me.position()).multiply(1, 0, 1).normalize().scale(34).add(foe.position());
            to = l.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, BlockPos.containing(off));
        }
        TownWind.carry(p, to);
        TownAlarm.calm(l, p);
    }

    private void cast() {
        ServerLevel l = (ServerLevel) me.level();
        casts++;
        Vec3 hand = me.getEyePosition().subtract(0, 0.3, 0);
        switch (spell) {
            case GUST -> {
                Vec3 to = foe.getBoundingBox().getCenter().subtract(hand), dir = to.normalize();
                for (double k = 0.5; k < 6.5; k += 0.3) {
                    double t = k * 2.2;
                    Vec3 a = dir.cross(new Vec3(0, 1, 0)).normalize(), b = a.cross(dir), p = hand.add(dir.scale(k)).add(a.scale(Math.cos(t) * 0.12 * (2 + k))).add(b.scale(Math.sin(t) * 0.12 * (2 + k)));
                    l.sendParticles(Drawn.streak(1f), p.x, p.y, p.z, 0, dir.x, dir.y, dir.z, 0.3);
                    if ((int) (k / 0.3) % 5 == 0) l.sendParticles(Drawn.sickle(1.3f), p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0);
                }
                l.sendParticles(ParticleTypes.GUST, hand.x + dir.x * 2, hand.y + dir.y * 2, hand.z + dir.z * 2, 1, 0, 0, 0, 0);
                l.playSound(null, me.getX(), me.getY(), me.getZ(), ModSounds.ELEMENT_WIND.get(), SoundSource.NEUTRAL, 1f, 1.1f);
                if (to.length() > 7) return;
                Vec3 push = SpellHits.shove(foe, new Vec3(dir.x, 0, dir.z).normalize().scale(1.25).add(0, 0.38, 0));
                foe.setDeltaMovement(foe.getDeltaMovement().scale(0.2).add(push));
                foe.hurtMarked = true;
            }
            case OUT -> {
                for (int k = 0; k < 28; k++) {
                    double t = k * 0.45, r = 0.6 + k * 0.05;
                    l.sendParticles(Drawn.streak(1.4f), foe.getX() + Math.cos(t) * r, foe.getY() + k * 0.09, foe.getZ() + Math.sin(t) * r, 0, -Math.sin(t), 0.7, Math.cos(t), 0.35);
                }
                l.sendParticles(ParticleTypes.GUST, foe.getX(), foe.getY() + 0.4, foe.getZ(), 1, 0, 0, 0, 0);
                out(l);
            }
            case BOLTS -> shoot(l, Sigil.WATER, SpellProgram.Form.BOLTS, 0.5, 8, false, 2, 0);
            case NEEDLES -> shoot(l, Sigil.CRYSTAL, SpellProgram.Form.BOLTS, 0.5, 8, false, 2, 0);
            case SPEAR -> shoot(l, Sigil.EARTH, SpellProgram.Form.BOLTS, 0.5, 4, true, 1, 0);
            case WHIP -> shoot(l, Sigil.WATER, SpellProgram.Form.BEAM, 1, 7, false, 0, SpellProgram.LASH);
            case SLASH -> shoot(l, Sigil.WIND, SpellProgram.Form.BEAM, 3, 7, false, 0, SpellProgram.LASH);
            default -> {
                warded = 200;
                BlockPos under = me.blockPosition().below();
                program(l, under, new Vec3(me.getX(), under.getY() + 1.02, me.getZ()), 200, SpellProgram.WARD);
                l.playSound(null, me.getX(), me.getY(), me.getZ(), ModSounds.RING_IGNITE.get(), SoundSource.NEUTRAL, 0.9f, 1.1f);
            }
        }
    }

    private void program(ServerLevel l, BlockPos under, Vec3 at, int ticks, int mods) {
        Vec3 up = new Vec3(0, 1, 0);
        GlyphService.startSpell(l, SurfacePlane.of(under, Direction.UP), new SpellProgram(Sigil.CRYSTAL, null, SpellProgram.Form.MANIFEST, false, at, up, up, 1.3, 3, ticks, false, true, false, 0, 0, 0, false, 0).withMods(mods), me.getUUID(), false);
    }

    /** A light goes up over the roofs and opens there; the watch on the tower answers it, and the knights where they are meant. */
    private void call() {
        ServerLevel l = (ServerLevel) me.level();
        double top = me.getY() + 2.4 * me.look().scale();
        if (++calling >= 18 && calling <= 35) {
            // a large star with small ones behind it, to be seen from the far side of the island
            double y = top + (calling - 18) * 0.85;
            far(l, Drawn.star(Sigil.LIGHT, 7f), me.getX(), y, me.getZ(), 1, 0, 0, 0);
            far(l, Drawn.star(Sigil.LIGHT, 3f), me.getX(), y - 0.8, me.getZ(), 2, 0.15, 0.3, 0.01);
            if (calling == 18) l.playSound(null, me.getX(), me.getY(), me.getZ(), ModSounds.ELEMENT_LIGHT.get(), SoundSource.NEUTRAL, 1.4f, 1.2f);
        }
        if (calling >= 36 && calling % 4 == 0) far(l, Drawn.star(Sigil.LIGHT, 20f), me.getX(), top + 15, me.getZ(), 1, 0, 0, 0);
        if (calling == 36) {
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8, r = i % 2 == 0 ? 4.6 : 2.8;
                far(l, Drawn.star(Sigil.LIGHT, 5f), me.getX() + Math.cos(a) * r, top + 15 + (i % 2) * 0.8, me.getZ() + Math.sin(a) * r, 1, 0.1, 0.1, 0.01);
            }
            l.playSound(null, me.getX(), top + 15, me.getZ(), ModSounds.RING_IGNITE.get(), SoundSource.NEUTRAL, 3f, 0.8f);
        }
        if (calling < 80) return;
        calling = -1;
        if (TownAlarm.due(foe) && foe instanceof ServerPlayer p) TownAlarm.call(p);
        if (me.tower() != null) {
            called = true;
            TownAlarm.watch(l, me, foe);
            l.playSound(null, me.getX(), me.getY() + 12, me.getZ(), net.minecraft.sounds.SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 3f, 0.7f);
        }
        act(TownWitchEntity.HALT);
    }

    private static void far(ServerLevel l, ParticleOptions what, double x, double y, double z, int n, double wide, double high, double speed) {
        for (ServerPlayer p : l.players()) l.sendParticles(p, what, true, x, y, z, n, wide, high, wide, speed);
    }

    // ------------------------------------------------------------------------------------------------ out of the way

    private TownWitchEntity near(double r, java.util.function.Predicate<TownWitchEntity> who) {
        TownWitchEntity best = null;
        for (TownWitchEntity e : me.level().getEntitiesOfClass(TownWitchEntity.class, me.getBoundingBox().inflate(r, 4, r)))
            if (e != me && e.isAlive() && who.test(e) && (best == null || me.distanceToSqr(e) < me.distanceToSqr(best))) best = e;
        return best;
    }

    /** Behind the counter, out of sight; whoever comes round it finds them gone. */
    private void duck(double d) {
        me.getNavigation().stop();
        me.posture(TownWitchEntity.KNEEL);
        act(TownWitchEntity.COWER);
        if (d < 3) { part = FLEE; there = false; way = List.of(); }
    }

    private List<TownWitchEntity> behindOf(TownWitchEntity guard) { return me.level().getEntitiesOfClass(TownWitchEntity.class, guard.getBoundingBox().inflate(14), c -> c.fright().behind == guard && c.fright().hides()); }

    /** The children keep behind the one who stands up for them, and look round them now and then. */
    private void hide() {
        if (behind == null || !behind.isAlive() || !behind.fright().guards() || me.distanceToSqr(behind) > 400) { part = FLEE; there = false; behind = null; way = List.of(); return; }
        Vec3 off = behind.position().subtract(foe.position()).multiply(1, 0, 1).normalize();
        // each has a place of their own there: the middle, one side, the other
        int k = 0;
        for (TownWitchEntity e : behindOf(behind)) if (e.getId() < me.getId()) k++;
        k = k == 0 ? 0 : k % 2 == 1 ? 1 : -1;
        Vec3 to = behind.position().add(off.scale(k == 0 ? 1.55 : 1.3)).add(off.yRot(Mth.HALF_PI).scale(k * 1.0));
        double far = Math.hypot(to.x - me.getX(), to.z - me.getZ());
        if (far > (there ? 0.9 : 0.35)) {
            there = false;
            me.posture(TownWitchEntity.STAND);
            act(TownWitchEntity.RUN);
            if (far < 2.5 && me.footing(to)) me.getMoveControl().setWantedPosition(to.x, me.getY(), to.z, 1.15);
            else if (me.tickCount % 6 == 0) me.getNavigation().moveTo(to.x, to.y, to.z, 1.4);
            return;
        }
        if (!there) { there = true; me.getNavigation().stop(); }
        face(foe.getEyePosition(), 16);
        boolean peep = k != 0 && (me.tickCount / 45 + me.getId()) % 2 == 0;
        me.posture(peep || k != 0 && me.tickCount / 45 % 3 == 0 ? TownWitchEntity.STAND : TownWitchEntity.KNEEL);
        act(me.posture() == TownWitchEntity.STAND ? TownWitchEntity.PEEP : TownWitchEntity.COWER);
    }

    /** Home and out of sight; without a way there, off as far as may be. */
    private void flee(double d) {
        if (rethink > 0) rethink--;
        if (me.child() && me.tickCount % 10 == 0 && (!there || d < 14 && me.hasLineOfSight(foe))) {
            TownWitchEntity g = near(14, e -> e.fright().guards() && e.distanceTo(foe) > 2 && behindOf(e).size() < 3);
            if (g != null) { behind = g; part = HIDE; there = false; me.getNavigation().stop(); way = List.of(); return; }
        }
        if (there) {
            me.getNavigation().stop();
            me.posture(TownWitchEntity.KNEEL);
            act(TownWitchEntity.COWER);
            if (me.tickCount % 10 == 0 && d < 6 && me.hasLineOfSight(foe) && rethink == 0) { there = false; way = List.of(); rethink = 50; }
            return;
        }
        me.posture(TownWitchEntity.STAND);
        act(TownWitchEntity.RUN);
        if (way.isEmpty()) {
            if (!me.getNavigation().isDone()) return;
            if (!TownWitchEntity.mayPlan(me.level())) return;
            BlockPos home = me.home();
            if (home != null && home.distSqr(me.blockPosition()) < 90 * 90) {
                List<BlockPos> w = TownWays.route(me.level(), TownWays.under(me.level(), me.getX(), me.getY(), me.getZ()), home, 1.6, me.seed() + 1);
                // not past the very one they run from
                boolean past = false;
                for (int i = 0; i < Math.min(9, w.size()); i++) past |= Vec3.atBottomCenterOf(w.get(i)).distanceTo(foe.position()) < Math.min(4, d - 0.7);
                if (!w.isEmpty() && !past) { way = w; at = 0; return; }
            }
            Vec3 off = d < 22 ? DefaultRandomPos.getPosAway(me, 14, 6, foe.position()) : null;
            if (off != null) me.getNavigation().moveTo(off.x, off.y, off.z, 1.4);
            else if (d > 9 || ++tries > 20) { there = true; tries = 0; rethink = 40; }
            return;
        }
        BlockPos p = way.get(at);
        double k = Math.hypot(p.getX() + 0.5 - me.getX(), p.getZ() + 0.5 - me.getZ());
        if (k < (at == way.size() - 1 ? 0.3 : 0.5) && Math.abs(me.getY() - p.getY()) < 1.1) {
            if (++at >= way.size()) { there = true; way = List.of(); return; }
            p = way.get(at);
        }
        me.getMoveControl().setWantedPosition(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, me.child() ? 1.5 : me.look().old() ? 1.1 : 1.4);
        if (me.tickCount % 40 == 0 && k > 3) way = List.of();
    }

    // ------------------------------------------------------------------------------------------------ before it comes to that

    /** They see a weapon that is turned on them, or one the town will have nothing to do with, and keep out of reach. */
    static final class Wary extends Goal {
        private final TownWitchEntity me;
        private Player who;
        private int seen, left, rest;

        Wary(TownWitchEntity me) {
            this.me = me;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        private boolean threat(Player p) { return TownAlarm.armed(p) && TownAlarm.aims(p, me); }

        @Override
        public boolean canUse() {
            if (rest > 0) rest--;
            if (me.tickCount % 4 != me.getId() % 4 || me.isSleeping() || me.fright().on()) return false;
            Player p = me.level().getNearestPlayer(me, 12);
            if (p == null || p.isSpectator()) { seen = 0; return false; }
            boolean aimed = threat(p);
            // an arrow on the string is no longer a question
            if (aimed && TownAlarm.drawn(p) && ++seen > 3) { TownAlarm.raise((ServerLevel) me.level(), me, p); seen = 0; return false; }
            if (me.posture() != TownWitchEntity.STAND || me.game() != 0) return false;
            boolean near = me.distanceToSqr(p) < 5 * 5;
            if (aimed && near) seen++; else if (!TownAlarm.drawn(p)) seen = 0;
            if (seen < 4 && !(near && rest == 0 && TownAlarm.shuns(p) && me.hasLineOfSight(p))) return false;
            who = p;
            return true;
        }

        @Override
        public void start() { left = 90; me.getNavigation().stop(); me.act(TownWitchEntity.WARY, 9999); }

        @Override
        public boolean canContinueToUse() { return left > 0 && !me.fright().on() && who.isAlive() && !me.isSleeping() && me.distanceToSqr(who) < 49; }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            if (threat(who)) {
                left = Math.max(left, 30);
                if (TownAlarm.drawn(who) && ++seen > 14) { TownAlarm.raise((ServerLevel) me.level(), me, who); return; }
            }
            left--;
            float yaw = (float) Math.toDegrees(Math.atan2(me.getX() - who.getX(), who.getZ() - me.getZ()));
            me.setYRot(Mth.approachDegrees(me.getYRot(), yaw, 16));
            me.yBodyRot = me.getYRot();
            me.getLookControl().setLookAt(who, 30, 30);
            if (me.act() != TownWitchEntity.WARY) me.act(TownWitchEntity.WARY, 9999);
            // step by step backwards, the eyes on the other; a trader keeps to the counter
            if (me.shop() > 0 || me.distanceToSqr(who) > 4.2 * 4.2) return;
            Vec3 off = me.position().subtract(who.position()).multiply(1, 0, 1).normalize(), to = me.position().add(off.scale(0.8));
            if (me.footing(to)) me.setDeltaMovement(off.x * 0.09, me.getDeltaMovement().y, off.z * 0.09);
        }

        @Override
        public void stop() {
            seen = 0;
            rest = 200;
            if (me.act() == TownWitchEntity.WARY) me.act(TownWitchEntity.IDLE, 0);
        }
    }
}
