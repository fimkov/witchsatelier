package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.WaterDragonEntity;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Qifrey's Water Dragon: the clouds are torn open, the rain in them ends, and all their water comes down as one dragon (see
 * {@link WaterDragonEntity}) on the place it is sent to, where it bursts into a wave. It needs the open sky over that place,
 * or the mist under the vault of the labyrinth. It breaks nothing and leaves no water behind.
 */
public final class WaterDragon {
    private WaterDragon() {}

    private static final double REACH = 64;
    /** The height of the clouds, which the server does not know. */
    private static final double CLOUDS = 192;
    private static final int CLEAR_TICKS = 12000;
    /** How long the labyrinth's dragon lies senseless. */
    public static final int OUT_TICKS = 1200;
    /** How long the wave runs, and how far it comes. */
    public static final int WAVE_TICKS = 36;
    private static final double SPLASH = 4.5, WAVE = 22;

    private static final Map<UUID, Long> RESTS = new HashMap<>();

    /** Ticks until the clouds give that witch another dragon. */
    public static int restLeft(ServerLevel level, UUID caster) {
        Long until = caster == null || !SpellKind.limited() ? null : RESTS.get(caster);
        long left = until == null ? 0 : until - level.getGameTime();
        // (a time far ahead is another world's)
        return left > 0 && left <= SpellKind.cooldownTicks() ? (int) left : 0;
    }

    static void cast(ServerLevel level, ActiveSpell spell) {
        SpellProgram p = spell.program;
        if (restLeft(level, spell.caster) > 0) return;
        LivingEntity by = spell.casterEntity(level), prey = null;
        Vec3 o = p.origin(), at;
        if (spell.handheld) {
            Vec3 look = p.normal(), eye = by == null ? o : by.getEyePosition();
            prey = by == null ? null : ActiveSpell.findAim(level, by, o, look, REACH);
            if (prey != null && SpellHits.spared(prey, by)) prey = null;
            BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
            at = ground(level, prey != null ? prey.position().add(0, 0.5, 0) : hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().subtract(look.scale(0.3)) : eye.add(look.scale(REACH * 0.7)), 128);
        } else at = sent(level, p);
        Double top = at == null ? null : sky(level, at);
        if (top == null) {
            fails(level, spell);
            return;
        }
        boolean wet = level.isRaining();
        if (ServerConfig.get(ServerConfig.DRAGON_CLEARS_WEATHER) && wet && level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE))
            level.setWeatherParameters(CLEAR_TICKS, 0, false, false);
        double length = Math.min(64, p.bolts() + (wet ? 6 : 0)), high = top - at.y;
        WaterDragonEntity dragon = ModEntities.WATER_DRAGON.get().create(level);
        if (dragon == null) return;
        dragon.call(at, top - BlockPos.containing(at).getY(), low(level, at, high, length * 0.33), length, spell.caster, p.power(), prey);
        level.addFreshEntity(dragon);
        if (spell.caster != null) RESTS.put(spell.caster, level.getGameTime() + SpellKind.cooldownTicks());
    }

    /** Where a ring on the ground sends it: off the side its Columns stand on, or down on the ring itself. */
    private static Vec3 sent(ServerLevel level, SpellProgram p) {
        Vec3 o = p.origin(), flat = new Vec3(p.direction().x, 0, p.direction().z);
        if (p.direction().dot(p.normal()) > 0.7 && Math.abs(p.normal().y) > 0.7 || flat.lengthSqr() < 0.01) return ground(level, o.add(0, 0.3, 0), 128);
        Vec3 to = o.add(flat.normalize().scale(Mth.clamp(14 + 4 * p.radius(), 14, 40)));
        if (level.dimension() == LabyrinthDragonEntity.LABYRINTH) return ground(level, to.add(0, 16, 0), 96);
        // open room at the ring's own height with something over it is a roof, and not a hill: the place is under it
        BlockPos level0 = BlockPos.containing(to.x, o.y + 1, to.z);
        if (level.getBlockState(level0).getCollisionShape(level, level0).isEmpty()) {
            Vec3 floor = ground(level, Vec3.atCenterOf(level0), 128);
            if (floor != null) return new Vec3(to.x, floor.y, to.z);
        }
        return new Vec3(to.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(to.x), Mth.floor(to.z)), to.z);
    }

    /** The ground or water under a place, or null when there is none that near. */
    public static Vec3 ground(Level level, Vec3 at, double deep) {
        BlockHitResult hit = level.clip(new ClipContext(at, at.add(0, -deep, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : null;
    }

    /** How high the clouds stand over a place it can come down on, or null where it cannot. */
    private static Double sky(ServerLevel level, Vec3 at) {
        if (level.dimension() == LabyrinthDragonEntity.LABYRINTH) {
            Vec3 from = at.add(0, 0.5, 0);
            BlockHitResult vault = level.clip(new ClipContext(from, from.add(0, 160, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            double top = vault.getType() == HitResult.Type.BLOCK ? vault.getLocation().y - 4 : at.y + 70;
            return top - at.y < 26 ? null : top;
        }
        if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasCeiling()) return null;
        // a trunk or a post beside the place does not keep it out, a roof does
        int open = 0;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
            if (level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x) + x * 2, Mth.floor(at.z) + z * 2) <= at.y + 3) open++;
        return open < 5 ? null : Math.max(CLOUDS, at.y + 64);
    }

    /** How high over the place it goes round, clear of what stands there. */
    private static double low(ServerLevel level, Vec3 at, double high, double wide) {
        double most = 0;
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            Vec3 under = ground(level, at.add(Math.cos(a) * wide, high - 2, Math.sin(a) * wide), high + 8);
            if (under != null) most = Math.max(most, under.y - at.y);
        }
        return Mth.clamp(most + 9, 19, Math.max(19, Math.min(46, high * 0.55)));
    }

    /** No sky to draw it from: a few drops, and the seal goes out. */
    private static void fails(ServerLevel level, ActiveSpell spell) {
        Vec3 o = spell.program.origin();
        GlyphService.fizzle(level, o, spell.frame, spell.handheld ? 0.35 : spell.program.radius());
        level.sendParticles(ElementLook.droplet(), o.x, o.y + 0.2, o.z, 14, 0.25, 0.15, 0.25, 0.08);
        level.playSound(null, o.x, o.y, o.z, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.PLAYERS, 1.5f, 0.7f);
    }

    /** How far the wave has run so many ticks after the strike. */
    public static double front(double since) {
        return WAVE * (1 - Math.pow(1 - Mth.clamp(since / WAVE_TICKS, 0, 1), 1.7));
    }

    /** One tick of the strike and of the wave that runs out from it; {@code struck} keeps whom it has hit. */
    public static void wave(ServerLevel level, Vec3 at, UUID caster, double power, int since, Set<Integer> struck) {
        SpellHits.runFor(caster, () -> {
            Entity by = caster == null ? null : level.getPlayerByUUID(caster) != null ? level.getPlayerByUUID(caster) : level.getEntity(caster);
            hit(level, at, by, power, since, struck);
            return null;
        });
        double from = since == 0 ? -1 : front(since - 1), to = front(since);
        int r = Mth.ceil(to);
        BlockPos middle = BlockPos.containing(at);
        for (BlockPos bp : BlockPos.betweenClosed(middle.offset(-r, -3, -r), middle.offset(r, 3, r))) {
            double d = Math.hypot(bp.getX() + 0.5 - at.x, bp.getZ() + 0.5 - at.z);
            if (d <= from || d > to) continue;
            BlockState s = level.getBlockState(bp);
            if (ActiveSpell.wets(s) && Earthworks.mayChange(level, bp.immutable(), caster, false)) ActiveSpell.douse(level, bp.immutable(), bp.immutable());
        }
    }

    /**
     * What it takes from a creature it comes down on, or whose legs the wave has reached {@code d} blocks off. It is the one
     * great spell, and the common dead do not get up again even at the rim of its wave. A witch is not killed by a single blow.
     */
    public static float force(boolean under, double d, double power, boolean player) {
        double f = (under ? 34 : 27 * (1 - 0.35 * Math.min(1, d / WAVE))) * SpellHits.grow(power);
        return (float) ((player ? Math.min(f * 0.4, 18) : f) * ServerConfig.get(ServerConfig.WATER_DRAGON_DAMAGE));
    }

    /** Whether a wall stands between: the wave goes over steps and hillocks, and comes down behind them. */
    private static boolean sheltered(ServerLevel level, Vec3 at, Vec3 heart) {
        Vec3 back = new Vec3(at.x - heart.x, 0, at.z - heart.z);
        double d = back.length();
        Vec3 crest = heart.add(back.normalize().scale(Math.min(4, d))).add(0, 3.5, 0);
        return !open(level, at.add(0, 1.5, 0), heart) && !open(level, at.add(0, 6, 0), heart) && !open(level, crest, heart);
    }

    private static boolean open(ServerLevel level, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() != HitResult.Type.BLOCK;
    }

    private static void hit(ServerLevel level, Vec3 at, Entity by, double power, int since, Set<Integer> struck) {
        double run = front(since);
        for (Entity e : level.getEntities((Entity) null, new AABB(at, at).inflate(Math.max(SPLASH, run) + 1, 8, Math.max(SPLASH, run) + 1), Entity::isAlive)) {
            if (e instanceof WaterDragonEntity || struck.contains(e.getId()) || by != null && ActiveSpell.carries(e, by)) continue;
            AABB box = e.getBoundingBox();
            double d = Math.hypot(Math.max(0, Math.max(box.minX - at.x, at.x - box.maxX)), Math.max(0, Math.max(box.minZ - at.z, at.z - box.maxZ)));
            boolean under = since == 0 && d < SPLASH;
            if (!under && (d > run || since == 0)) continue;
            // a wall keeps the wave off
            Vec3 heart = box.getCenter();
            if (!under && sheltered(level, at, heart)) continue;
            struck.add(e.getId());
            if (SpellHits.spared(e, by)) continue;
            Vec3 away = new Vec3(heart.x - at.x, 0, heart.z - at.z);
            away = away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize();
            double left = 1 - 0.6 * Math.min(1, d / WAVE);
            if (e instanceof LivingEntity le) {
                SpellHits.magic(level, le, by, force(under, d, power, le instanceof Player));
                SpellHits.soak(level, le, by, 160);
                if (le instanceof LabyrinthDragonEntity blue) blue.knockOut(OUT_TICKS);
            } else e.clearFire();
            ActiveSpell.push(e, away.scale((under ? 1.1 : 0.9) * left).add(0, 0.4 * left, 0));
        }
    }
}
