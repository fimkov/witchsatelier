package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.advancement.MagicTrigger;
import com.fimkov.witchsatelier.block.PetrifiedBlock;
import com.fimkov.witchsatelier.block.StatueBlock;
import com.fimkov.witchsatelier.entity.BrimhatEntity;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.SpellProgram.Form;
import com.fimkov.witchsatelier.util.TimedBlocks;
import com.fimkov.witchsatelier.windowway.WindowwayService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import com.fimkov.witchsatelier.registry.ModParticles;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.platform.Platform;
import com.fimkov.witchsatelier.registry.CommonTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.windcharge.WindCharge;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public final class ActiveSpell {
    public final long id;

    /** The face the glyph is drawn on; it changes only when its blocks are carried off (see {@link #carried}). */
    public SurfacePlane plane;

    public GlyphFrame frame;

    public final boolean handheld;

    public boolean worn;
    /** A Pyreball: its fx carries GlyphService.PYRE_FX, so a Drawn client draws the ball itself. */
    public boolean pyre;

    public double toughness = 1;

    public boolean mending;
    private Vec3 wornLocal;

    /** How neat the glyph on the soles was when the heels were clicked, 0..1 (see {@link SoaringSpeed#neatness}). */
    public double soleNeatness;
    /**
     * How hard the heel seal drives the flight, 0.6..1, or below 0 with no heel seal: then the forefoot seal only holds
     * its witch up on the air and she drifts. Shoes lit before the soles carried two seals fly at 1.
     */
    public double soleThrust = 1;
    /** Where the wearer was a tick ago while soaring, to measure the habit of the wind; null when not aloft. */
    private Vec3 soaredFrom;
    private net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> soaredIn;

    public static GlyphFrame wornFrame(Vec3 right, Vec3 fwd) {
        return new GlyphFrame() {
            @Override public Vec3 normal() { return new Vec3(0, 1, 0); }
            @Override public Vec3 planeVector(double du, double dv) { return right.scale(du).add(fwd.scale(dv)); }
        };
    }
    private final List<Bird> birds = new ArrayList<>();
    private int birdSerial;

    public static final class Bird {
        public final int index;
        public Vec3 pos, vel, home;
        public int age;
        public final int life;
        Bird(int index, Vec3 pos, Vec3 vel, int life) { this.index = index; this.pos = pos; this.vel = vel; this.life = life; }
    }

    public List<Bird> birds() { return birds; }

    public float[] layerFx = new float[0];
    /**
     * What clients spawn on their own for this spell and each layer this tick, from its fx message
     * ({@link GlyphService#STREAM_BEAM} and the like): the particles of lasting effects, which would otherwise go out
     * as a stream of particle packets every tick.
     */
    public int stream;
    /** What this spell's fx messages last went out as (see GlyphService#fxTo). */
    public final java.util.Map<Long, GlyphService.SentFx> sentFx = new java.util.HashMap<>();
    public int[] layerStream = new int[0];

    private void cushion(ServerLevel level) {
        Vec3 o = program.origin();
        double r = Math.max(3, program.radius() * 3);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o).inflate(r, r * 2, r))) {
            e.resetFallDistance();
            if (e.getDeltaMovement().y < -0.25 && !SpellHits.fliesFree(e)) {
                e.setDeltaMovement(e.getDeltaMovement().multiply(1, 0.6, 1));
                e.hurtMarked = true;
                if (age % 3 == 0) level.sendParticles(Drawn.cloud(1f), e.getX(), e.getY(), e.getZ(), 2, 0.3, 0.1, 0.3, 0.01);
            }
        }
        if (age % 6 == 0) level.sendParticles(Drawn.cloud(1f), o.x, o.y + 0.3, o.z, 3, r * 0.4, 0.2, r * 0.4, 0.005);
    }
    public final Set<Long> strokes;
    public final UUID caster;
    public SpellProgram program;
    public int ticksLeft;
    private int age;
    private final List<TempBlock> temps = new ArrayList<>();
    private final Set<BlockPos> tempAt = new HashSet<>();

    private static final int MAX_TEMPS = 256;

    public float fxLength, fxWidth;

    public int age() { return age; }

    private record TempBlock(BlockPos pos, BlockState placed) {}

    public ActiveSpell(long id, SurfacePlane plane, Set<Long> strokes, UUID caster, SpellProgram program) {
        this(id, plane, plane, false, strokes, caster, program);
    }

    public static ActiveSpell handheld(long id, UUID caster, SpellProgram program) {
        return new ActiveSpell(id, null, GlyphFrame.facing(program.normal()), true, Set.of(), caster, program);
    }

    private ActiveSpell(long id, SurfacePlane plane, GlyphFrame frame, boolean handheld, Set<Long> strokes, UUID caster, SpellProgram program) {
        this.id = id;
        this.plane = plane;
        this.frame = frame;
        this.handheld = handheld;
        this.strokes = new HashSet<>(strokes);
        this.caster = caster;
        this.program = program;
        this.ticksLeft = program.duration();
    }

    public long chain;
    public int hop;
    public boolean held;
    public long releaseAt;

    public long expiresAt;
    public boolean quiet;
    public double ringRadius;

    /** The name drawn around a Window in signs (see {@link com.fimkov.witchsatelier.windowway.WindowMark}); empty for a plain Window. */
    public String windowMark = "";
    /** The ids of the strokes in its glyph that could not be read. */
    public java.util.Set<Long> unread = java.util.Set.of();

    /** Set for glyphs cast from a page laid on a surface rather than drawn there: such a window only ever visits. */
    public boolean fromPage;

    /**
     * The drawing of the loose page a handheld spell was cast from and lives on: the spell runs while its caster holds
     * a page with exactly this drawing, and ends once the page leaves their hands or its glyph is rubbed out or changed.
     * Null for any other spell.
     */
    public com.fimkov.witchsatelier.glyph.page.GlyphPages.Page heldPage;

    /**
     * For a spell from a glyph on armour or a weapon ({@link com.fimkov.witchsatelier.item.attire.GearGlyphs}): it runs
     * while this holds of its caster, and points at {@link #aimAt} while that lives (what the weapon struck, or who struck
     * the wearer). Null for any other spell.
     */
    public java.util.function.Predicate<LivingEntity> keepWhile;
    public Entity aimAt;

    /**
     * Set for spells a Glyph Plate or a dropped page keeps going: they run unwatched for as long as the glyph is whole, so they burn
     * creatures that come close but never set the blocks around them alight.
     */
    public boolean onPlate;

    /** Set for glyphs cast from a page drawn mostly in blood ink; glyphs on a surface are judged by their own strokes. */
    public boolean bloodInk;

    /**
     * Set for glyphs on blocks, plates and gear: if such a glyph is a lasting combat spell ({@link SpellKind}), it works
     * for {@link SpellKind#activeTicks}, rests (dimmed) for {@link SpellKind#cooldownTicks} and then works again.
     */
    public boolean cycles;
    /** Ticks this combat glyph has worked since it last rested, and ticks of rest it has left. */
    private int burst, coolLeft;
    /** For tests: a burst and a rest of this many ticks in place of the server's settings (0 keeps them). */
    public int burstTicks, restTicks;

    /** Whether this combat glyph is resting between bursts. */
    public boolean cooling() {
        return coolLeft > 0;
    }

    /** Ticks of rest this combat glyph has left; 0 while it works. */
    public int restLeft() {
        return coolLeft;
    }

    /** Whether this spell is held to bursts and rests now: a lasting combat glyph on a block, plate or gear. */
    public boolean limited() {
        return cycles && SpellKind.limited() && (program.duration() >= SpellCompiler.WHILE_WHOLE || program.has(SpellProgram.TREAD))
                && SpellKind.combat(program);
    }

    /** The burst is over: the glyph lets go of what it holds and rests, dimmed, until it can work again. */
    private void rest(ServerLevel level) {
        burst = 0;
        if (program.has(SpellProgram.TREAD) && !handheld) {
            sprung = false;
            unpressed = 0;
            lastPressed = false;
        }
        pause(level);
        birds.clear();
        int cool = restTicks > 0 ? restTicks : SpellKind.cooldownTicks();
        if (cool <= 0) return;
        coolLeft = cool;
        onShipBlocks(() -> GlyphService.cooling(level, this, cool));
    }

    /** The water a Tidal Ring has poured (see {@link Flood}); null for any other spell. */
    private Flood flood;

    /** Set while a Glyph Plate riding a moving Create contraption keeps this spell going (see {@link #follow}). */
    private boolean moving;
    /** The middle of that plate's face when the spell last followed it. */
    private Vec3 movedAnchor;
    /** The cell a moving plate's Lantern lights, through {@link TimedBlocks} so none is left behind. */
    private BlockPos movingLight;
    /** How long a moving plate's Lantern light lasts without being renewed. */
    private static final int MOVING_LIGHT_TICKS = 10;

    /**
     * Carries a plate spell along with the Create contraption its plate rides: its origin, facing and aim (and its
     * layers') keep their places against the plate's face as that face goes from the old {@link #frame} and anchor to
     * {@code to} and {@code anchor} (the middle of the face, in the world). While moving, the spell places no blocks
     * (fire, water, earth and lights would be stranded behind it, and a light block where the contraption is set down
     * again would break a block off it); a Lantern's light goes along instead. Only the Create compat's plate
     * behaviour calls this, every tick it ticks the plate.
     */
    public void follow(GlyphFrame to, Vec3 anchor) {
        GlyphFrame from = frame;
        Vec3 was = movedAnchor;
        moving = true;
        frame = to;
        movedAnchor = anchor;
        if (was == null || (was.equals(anchor) && to.equals(from))) return;
        Vec3 fr = from.planeVector(1, 0), fu = from.planeVector(0, 1), fn = from.normal();
        Vec3 tr = to.planeVector(1, 0), tu = to.planeVector(0, 1), tn = to.normal();
        java.util.function.UnaryOperator<Vec3> turn = v -> {
            double a = v.dot(fr), b = v.dot(fu), c = v.dot(fn);
            return new Vec3(tr.x * a + tu.x * b + tn.x * c, tr.y * a + tu.y * b + tn.y * c, tr.z * a + tu.z * b + tn.z * c);
        };
        program = program.moved(v -> anchor.add(turn.apply(v.subtract(was))), turn);
    }

    /** Whether this glyph was drawn mostly in blood ink, the only ink that can undo forbidden magic. */
    public boolean drawnInBlood(ServerLevel level) {
        if (bloodInk) return true;
        var data = com.fimkov.witchsatelier.glyph.storage.GlyphLevelData.get(level);
        double all = 0, blood = 0;
        for (long id : strokes) {
            var s = data.get(id);
            if (s == null) continue;
            double l = Math.max(0.05, s.length());
            all += l;
            if (s.ink() == com.fimkov.witchsatelier.glyph.ink.InkType.BLOOD) blood += l;
        }
        return all > 0 && blood * 2 > all;
    }

    private boolean hidden;
    private int hiddenTick = -1;

    /** Whether every line of this glyph is in invisible ink: then its circle and motes show only to its author at work. */
    public boolean hiddenInk(ServerLevel level) {
        if (plane == null || handheld || strokes.isEmpty()) return false;
        if (hiddenTick >= 0 && age - hiddenTick < 20) return hidden;
        hiddenTick = age;
        var data = com.fimkov.witchsatelier.glyph.storage.GlyphLevelData.get(level);
        boolean any = false, all = true;
        for (long id : strokes) {
            var s = data.get(id);
            if (s == null) continue;
            any = true;
            all &= s.ink().invisible;
        }
        return hidden = any && all;
    }

    /** Particles that are only the glyph's look, not what the spell does: of a hidden glyph, for its author at work alone. */
    private <T extends net.minecraft.core.particles.ParticleOptions> void look(ServerLevel level, T what, double x, double y, double z,
                                                                             int count, double dx, double dy, double dz, double speed) {
        if (!hiddenInk(level)) {
            level.sendParticles(what, x, y, z, count, dx, dy, dz, speed);
            return;
        }
        if (caster != null && level.getPlayerByUUID(caster) instanceof net.minecraft.server.level.ServerPlayer author
                && com.fimkov.witchsatelier.item.InkPenItem.showsHiddenInk(author))
            level.sendParticles(author, what, false, x, y, z, count, dx, dy, dz, speed);
    }

    private boolean stopped;

    public boolean stopped() {
        return stopped;
    }

    public boolean fxOff;
    private int unpressed, pressTick;
    private boolean lastPressed;

    public boolean waiting() {
        return held || (program.has(SpellProgram.TREAD) && !handheld && !sprung);
    }

    public boolean tick(ServerLevel level) {
        return SpellHits.runFor(caster, () -> tickOnShip(level));
    }

    /** Set while a glyph on a Sable ship ticks in world space: maps a world point back onto the ship (plot space). */
    private java.util.function.UnaryOperator<Vec3> shipToPlot;
    /** Its way back: a point kept on the ship to where it is now in the world. */
    private java.util.function.UnaryOperator<Vec3> shipToWorld;
    /** The spell as kept (plot space) while it ticks in world space on a ship. */
    private SpellProgram shipPlot;
    private GlyphFrame shipFrame;

    /** Where {@code at}, a point among the blocks this spell works on, is seen: on a ship, where the ship is now. */
    private Vec3 seenAt(Vec3 at) {
        return shipToWorld != null && shipToPlot == null ? shipToWorld.apply(at) : at;
    }

    /**
     * A glyph drawn on a Sable ship is kept where the ship's blocks are stored (plot space), far from where the ship is
     * seen. Creatures and particles are in the world, so the spell ticks with its origin, facing and frame mapped to
     * where the ship is now; blocks it places are mapped back onto the ship ({@link #plotPos}), and other block changes
     * are refused there ({@link #mayChange}). Off a ship (and without Sable) this is the plain tick.
     */
    private boolean tickOnShip(ServerLevel level) {
        if (handheld || worn || plane == null) return tickAs(level);
        if (!toShine.isEmpty()) {
            for (TempBlock t : toShine) placeTempAt(level, t.pos(), t.placed());
            toShine.clear();
        }
        BlockPos anchor = BlockPos.containing(program.origin().subtract(program.normal().scale(0.2)));
        var place = com.fimkov.witchsatelier.compat.Ships.toWorld(level, anchor, 1f);
        if (place == null) return tickAs(level);
        var turn = com.fimkov.witchsatelier.compat.Ships.toWorldDirection(level, anchor, 1f);
        var back = com.fimkov.witchsatelier.compat.Ships.toPlot(level, anchor, 1f, false);
        var backTurn = com.fimkov.witchsatelier.compat.Ships.toPlot(level, anchor, 1f, true);
        if (turn == null || back == null || backTurn == null) return tickAs(level);
        SpellProgram plot = program;
        GlyphFrame plotFrame = frame;
        SpellProgram world = plot.moved(place, turn);
        program = world;
        frame = new GlyphFrame() {
            @Override public Vec3 normal() { return turn.apply(plotFrame.normal()); }
            @Override public Vec3 planeVector(double du, double dv) { return turn.apply(plotFrame.planeVector(du, dv)); }
        };
        shipToPlot = back;
        shipToWorld = place;
        shipPlot = plot;
        shipFrame = plotFrame;
        try {
            return tickAs(level);
        } finally {
            // keep what the tick changed (an aim), back in plot space
            program = program == world ? plot : program.moved(back, backTurn);
            frame = plotFrame;
            shipToPlot = null;
            shipToWorld = null;
            shipPlot = null;
            shipFrame = null;
        }
    }

    /** Runs {@code r} with the spell as kept on its ship (plot space), for code that works on the ship's blocks. */
    private void onShipBlocks(Runnable r) {
        if (shipPlot == null || shipToPlot == null) { r.run(); return; }
        SpellProgram world = program;
        GlyphFrame worldFrame = frame;
        var back = shipToPlot;
        program = shipPlot;
        frame = shipFrame;
        shipToPlot = null;
        try {
            r.run();
        } finally {
            program = world;
            frame = worldFrame;
            shipToPlot = back;
        }
    }

    /** A block position of this spell on its ship: a world position mapped back onto the ship's blocks. */
    private BlockPos plotPos(BlockPos pos) {
        return pos == null || shipToPlot == null ? pos : BlockPos.containing(shipToPlot.apply(Vec3.atCenterOf(pos)));
    }

    /** Whether the spell may change the block at {@code pos}; never while it ticks in world space on a ship. */
    private boolean mayChange(ServerLevel level, BlockPos pos, boolean breaking) {
        if (shipToPlot != null || !Earthworks.mayChange(level, pos, caster, breaking)) return false;
        // a ship's own block: whoever holds the land it is over now has a say too
        return shipToWorld == null || !(caster != null && level.getPlayerByUUID(caster) instanceof net.minecraft.server.level.ServerPlayer sp)
                || com.fimkov.witchsatelier.util.Claims.mayMark(sp, level, BlockPos.containing(seenAt(Vec3.atCenterOf(pos))));
    }

    /** Whether the spell is ticking in world space on a Sable ship. */
    boolean onShipNow() {
        return shipToPlot != null;
    }

    private boolean tickAs(ServerLevel level) {
        if (stopped || (expiresAt > 0 && level.getGameTime() >= expiresAt)) return false;
        if (handheld && !followCaster(level)) return false;
        if (held) {
            if (releaseAt <= 0 || level.getGameTime() < releaseAt) return true;
            held = false;
            releaseAt = 0;
            onShipBlocks(() -> GlyphService.released(level, this));
        }
        if (coolLeft > 0) {
            if (--coolLeft > 0) return true;
            onShipBlocks(() -> GlyphService.ready(level, this));
            return true;
        }
        if (program.has(SpellProgram.TREAD) && !handheld) {
            boolean pressed = pressed(level);
            if (!sprung) {
                if (!pressed) { armed++; return true; }
                sprung = true;
                unpressed = 0;
                onShipBlocks(() -> GlyphService.sprung(level, this));
            } else if (pressed) {
                unpressed = 0;
            } else if (++unpressed > 40) {
                rearm(level);
                return true;
            }
        }
        if (age == 0 && program.form() == Form.WATER_DRAGON && !handheld) {
            // the clouds have to gather first: the glyph waits, dimmed, and then sends it
            int left = WaterDragon.restLeft(level, caster);
            if (left > 0) {
                coolLeft = left;
                onShipBlocks(() -> GlyphService.cooling(level, this, left));
                return true;
            }
        }
        if (age == 0) start(level);
        age++;
        if (program.has(SpellProgram.AIM) && !handheld) aim(level);
        stream = 0;
        run(level);
        if (program.mods() != 0) mods(level);

        SpellProgram main = program;
        float mainLength = fxLength, mainWidth = fxWidth;
        int mainStream = stream;
        List<SpellProgram> layers = main.layers();
        if (layerFx.length != layers.size() * 2) layerFx = new float[layers.size() * 2];
        if (layerStream.length != layers.size()) layerStream = new int[layers.size()];
        for (int k = 0; k < layers.size(); k++) {
            layerStream[k] = 0;
            if (age > layers.get(k).duration() && layers.get(k).form() == Form.BOLTS) continue;
            program = layers.get(k);
            stream = 0;
            try {
                run(level);
            } finally {
                program = main;
            }
            layerFx[k * 2] = fxLength;
            layerFx[k * 2 + 1] = fxWidth;
            layerStream[k] = stream;
        }
        fxLength = mainLength;
        fxWidth = mainWidth;
        stream = mainStream;
        if (main.cushion()) cushion(level);
        boolean fire = main.element() == Sigil.FIRE, water = main.element() == Sigil.WATER;
        for (SpellProgram l : layers) { fire |= l.element() == Sigil.FIRE; water |= l.element() == Sigil.WATER; }
        if (fire && water) steam(level);
        if (program.birds() > 0) birds(level);
        if (limited() && ++burst >= (burstTicks > 0 ? burstTicks : SpellKind.activeTicks())) {
            rest(level);
            return true;
        }
        if (--ticksLeft > 0) return true;

        if (program.has(SpellProgram.TREAD) && !handheld) {
            rearm(level);
            return true;
        }
        return false;
    }

    public UUID key;

    /** What a forbidden curse keeps between its ticks (see {@link Curses}): a bound twin, who stood inside. */
    Object curseState;
    Vec3 curseAnchor;

    private boolean pressed(ServerLevel level) {
        if ((pressTick++ & 3) != 0) return lastPressed;
        boolean on = steppedOn(level) || powered(level);
        lastPressed = program.has(SpellProgram.TREAD_INVERTED) != on;
        return lastPressed;
    }

    public UUID standingInside(ServerLevel level) {
        Vec3 o = program.origin(), n = program.normal();
        double r = Math.max(0.8, program.radius());
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o.add(n.scale(1.5))).inflate(r), LivingEntity::isAlive)) {
            if (e.isSpectator()) continue;
            Vec3 rel = e.position().subtract(o);
            double along = rel.dot(n);
            if (along < -0.6 || along > 1.8) continue;
            if (rel.subtract(n.scale(along)).length() <= r) return e.getUUID();
        }
        return null;
    }

    private boolean powered(ServerLevel level) {
        if (plane == null) return false;
        BlockPos on = BlockPos.containing(program.origin().subtract(program.normal().scale(0.5)));
        return level.hasNeighborSignal(on) || level.hasNeighborSignal(on.relative(plane.face()));
    }

    public void rearm(ServerLevel level) {
        sprung = false;
        unpressed = 0;
        lastPressed = false;
        pause(level);
        onShipBlocks(() -> GlyphService.rearmed(level, this));
    }

    public void pause(ServerLevel level) {
        WindowwayService.close(level, id, WindowwayService.Reason.PAUSED);
        dropCloud();
        for (TempBlock t : temps) {
            if (level.getBlockState(t.pos()) == t.placed()) level.setBlock(t.pos(), Blocks.AIR.defaultBlockState(), 3);
            TimedBlocks.release(level, t.pos());
        }
        temps.clear();
        tempAt.clear();
        dropMovingLight(level);
        age = 0;
        ticksLeft = program.duration();
    }

    private boolean sprung;
    private int armed;

    private boolean steppedOn(ServerLevel level) {
        Vec3 o = program.origin(), n = program.normal();
        double r = Math.max(0.8, program.radius());
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o.add(n.scale(1.5))).inflate(r), LivingEntity::isAlive)) {
            if (e.isSpectator()) continue;
            if (key != null ? !e.getUUID().equals(key) : e.getUUID().equals(caster)) continue;
            Vec3 rel = e.position().subtract(o);
            double along = rel.dot(n);
            if (along < -0.6 || along > 1.8) continue;
            if (rel.subtract(n.scale(along)).length() <= r) return true;
        }
        return false;
    }

    private void start(ServerLevel level) {
        Vec3 o = program.origin();
        level.playSound(null, o.x, o.y, o.z, ModSounds.RING_IGNITE.get(), SoundSource.PLAYERS, 1.0f, 0.9f + level.random.nextFloat() * 0.2f);
        if (!handheld) level.playSound(null, o.x, o.y, o.z, ModSounds.GLYPH_HUM.get(), SoundSource.PLAYERS, 0.6f, 0.9f + level.random.nextFloat() * 0.2f);
        var voice = ModSounds.element(program.element());
        if (voice != null) level.playSound(null, o.x, o.y, o.z, voice, SoundSource.PLAYERS, 0.8f, 0.9f + level.random.nextFloat() * 0.2f);
        if (!hiddenInk(level)) burstParticles(level, o, ElementLook.particle(program.element()), 30, program.radius() * 0.6);

        for (int k = 0; k < 18; k++) {
            double a = k * Math.PI * 2 / 18;
            Vec3 at = o.add(frame.planeVector(Math.cos(a), Math.sin(a)).scale(program.radius()));
            Vec3 v = program.normal().scale(0.04);
            look(level, ElementLook.rune(program.element(), program.centerSign()), at.x, at.y, at.z, 0, v.x, v.y, v.z, 1);
        }

        BlockPos front = BlockPos.containing(o.add(program.normal().scale(0.3)));
        if (program.element() == Sigil.FIRE && level.getFluidState(front).is(FluidTags.WATER)) {
            level.playSound(null, o.x, o.y, o.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1f, 1.2f);
            level.sendParticles(Drawn.cloud(1.2f), o.x, o.y, o.z, 25, 0.4, 0.4, 0.4, 0.05);
            ticksLeft = 1;
            return;
        }
        if (!quiet && level.random.nextDouble() < program.misfire() * ServerConfig.get(ServerConfig.MISFIRE_CHANCE)) {
            misfire(level);
            ticksLeft = 1;
            return;
        }
        if (program.form() == Form.BURST) {
            float strength = (float) Math.min(1 + program.radius() * 1.5, 5);
            level.explode(null, o.x, o.y, o.z, strength, Level.ExplosionInteraction.NONE);
            ticksLeft = 1;
        } else if (program.form() == Form.CRUSH) {
            onShipBlocks(() -> Earthworks.crush(level, this));
            ticksLeft = 1;
        } else if (Mining.handles(program.form())) {
            onShipBlocks(() -> Mining.cast(level, this));
            ticksLeft = 1;
        } else if (program.form() == Form.WATER_DRAGON) {
            WaterDragon.cast(level, this);
            ticksLeft = 1;
        } else if (program.form() == Form.RESTORE) {
            onShipBlocks(() -> Earthworks.restore(level, program.origin(), program.radius() * 2 + 4 + program.power() * 0.1));

            PetrifiedBlock.restore(level, program.origin(), program.radius() * 3 + 10 + PetrificationSettings.restorePadding());
            if (!drawnInBlood(level)) StatueBlock.stir(level, program.origin(), program.radius() * 3 + 10);
            else if (StatueBlock.revive(level, program.origin(), program.radius() * 3 + 10) > 0 && caster != null) {
                Player who = level.getPlayerByUUID(caster);
                if (who != null) MagicTrigger.fire(who, "revive");
            }
            ticksLeft = 1;
        } else if (program.form() == Form.FIZZLE) {
            burstParticles(level, o, Drawn.smoke(1f), 20, program.radius() * 0.5);
            ticksLeft = 1;
        }
    }

    private void misfire(ServerLevel level) {
        Vec3 o = program.origin();
        level.playSound(null, o.x, o.y, o.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1f, 0.6f);
        burstParticles(level, o, ElementLook.trail(program.element()), 60, program.radius());
        double r = 1 + program.radius();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o).inflate(r))) {
            e.hurt(level.damageSources().magic(), (float) Math.min(1 + program.power() * 0.1, 6));
            if (program.element() == Sigil.FIRE) e.igniteForSeconds(3);
        }
    }

    LivingEntity casterEntity(ServerLevel level) {
        if (caster == null) return null;
        Player pl = level.getPlayerByUUID(caster);
        if (pl != null) return pl;
        return level.getEntity(caster) instanceof LivingEntity le ? le : null;
    }

    private boolean followCaster(ServerLevel level) {
        LivingEntity p = casterEntity(level);
        if (p == null || !p.isAlive()) return false;
        if (heldPage != null && !com.fimkov.witchsatelier.glyph.page.HeldPages.holds(p, heldPage)) return false;
        if (keepWhile != null && !keepWhile.test(p)) return false;
        Vec3 look = p.getLookAngle();
        if (aimAt != null && aimAt.isAlive() && aimAt.level() == p.level()) {
            Vec3 to = aimAt.getBoundingBox().getCenter().subtract(p.getEyePosition());
            if (to.lengthSqr() > 1e-4) look = to.normalize();
        } else if (p instanceof Mob m && m.getTarget() != null) {
            look = m.getTarget().getBoundingBox().getCenter().subtract(p.getEyePosition()).normalize();
        }
        if (worn) {
            if (!(p instanceof Player pl) || !com.fimkov.witchsatelier.glyph.page.PageService.hasBootsGlyph(pl)) return false;
            Vec3 flat = new Vec3(look.x, 0, look.z);
            Vec3 fwd = flat.lengthSqr() > 1e-4 ? flat.normalize() : new Vec3(0, 0, 1);
            Vec3 right = fwd.cross(new Vec3(0, 1, 0)).normalize();
            if (wornLocal == null) {
                Vec3 d = program.direction();
                wornLocal = new Vec3(d.dot(right), d.dot(fwd), d.y);
            }
            Vec3 dir = right.scale(wornLocal.x).add(fwd.scale(wornLocal.y)).add(0, wornLocal.z, 0).normalize();
            frame = wornFrame(right, fwd);
            program = program.withPose(p.position().add(0, 0.03, 0), new Vec3(0, 1, 0), dir);
            return true;
        }
        frame = GlyphFrame.facing(look);
        Vec3 origin = p.getEyePosition().add(look.scale(0.9)).subtract(0, 0.25, 0);
        program = program.withPose(origin, look, aimsAtAll() ? aim(level, p, origin, look) : look);
        return true;
    }

    private static final double AIM_RANGE = 40, AIM_CONE = Math.cos(Math.toRadians(8));
    /** The creature a spell in the hand aims at, found every {@link #AIM_EVERY} ticks and followed in between. */
    private LivingEntity aimTarget;
    private int aimTick;
    private static final int AIM_EVERY = 4;

    /**
     * Whether anything of this spell uses its aim (the direction): not a lantern or another sign that only stands
     * where it is cast, with no layer, birds or reactions that throw something.
     */
    private boolean aimsAtAll() {
        SpellProgram p = program;
        if (p.form() != Form.MANIFEST || p.birds() > 0 || (p.mods() & (SpellProgram.RIME | SpellProgram.MUD | SpellProgram.SANDSTORM)) != 0) return true;
        for (SpellProgram l : p.layers()) if (l.form() != Form.MANIFEST) return true;
        return false;
    }

    /**
     * Where a spell in the hand points: at the creature nearest the middle of an 8-degree cone round the look, within
     * 40 blocks and in sight, else along the look. The search through every creature in that box runs every
     * {@link #AIM_EVERY} ticks; in between the spell keeps pointing at the one it found while it stays in the cone
     * and in sight.
     */
    private Vec3 aim(ServerLevel level, LivingEntity p, Vec3 origin, Vec3 look) {
        if (aimTick++ % AIM_EVERY == 0) aimTarget = findAim(level, p, origin, look, AIM_RANGE);
        else if (aimTarget != null && !aimable(aimTarget, p, origin, look)) aimTarget = null;
        return aimTarget == null ? look : aimTarget.getBoundingBox().getCenter().subtract(origin).normalize();
    }

    private static boolean aimable(LivingEntity e, LivingEntity p, Vec3 origin, Vec3 look) {
        if (e.isRemoved() || !e.isAlive() || e.isSpectator() || e.level() != p.level()) return false;
        Vec3 to = e.getBoundingBox().getCenter().subtract(origin);
        double d = to.length();
        return d <= AIM_RANGE && d >= 0.5 && to.dot(look) / d > AIM_CONE && p.hasLineOfSight(e);
    }

    static LivingEntity findAim(ServerLevel level, LivingEntity p, Vec3 origin, Vec3 look, double range) {
        LivingEntity best = null;
        double bestDot = AIM_CONE;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().expandTowards(look.scale(range)).inflate(4),
                e -> e != p && e.isAlive() && !e.isSpectator())) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(origin);
            double d = to.length();
            if (d > range || d < 0.5) continue;
            double dot = to.dot(look) / d;
            if (dot > bestDot && p.hasLineOfSight(e)) { bestDot = dot; best = e; }
        }
        return best;
    }

    /**
     * Ends the spell. A Windowway forgets its place in the network only when {@code reason} says its ink is gone: a
     * world that stops with the ink still lit, or a window read again, keeps every window where it was.
     */
    public void stop(ServerLevel level, WindowwayService.Reason reason) {
        stopped = true;
        if (steed != null && level.getEntity(steed) instanceof com.fimkov.witchsatelier.entity.ElementHorse h) h.dissolve();
        WindowwayService.close(level, id, reason);
        // (when the server stops, TimedBlocks takes the cloud's blocks away with every other conjured block)
        if (reason != WindowwayService.Reason.SHUTDOWN) dropCloud();

        for (TempBlock t : temps) {
            for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, new AABB(t.pos().above()).inflate(0.2, 1, 0.2))) {
                le.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0));
            }
        }
        for (TempBlock t : temps) {
            if (level.getBlockState(t.pos()) == t.placed()) level.setBlock(t.pos(), Blocks.AIR.defaultBlockState(), 3);
            TimedBlocks.release(level, t.pos());
        }
        temps.clear();
        tempAt.clear();
        dropMovingLight(level);
    }

    private void run(ServerLevel level) {
        if (worn && wornRun(level)) return;
        switch (program.form()) {
            case BEAM -> {
                if (program.has(SpellProgram.PRISM) && program.element() == Sigil.LIGHT && !program.inverted()) prism(level);
                else if (program.element() == Sigil.FIRE && program.inverted() && !program.has(SpellProgram.WALL)) firewall(level);
                else if (program.inverted() && !program.has(SpellProgram.WALL) && !handheld) spill(level);
                else beam(level);
            }
            case SPILL -> spill(level);
            case BOLTS -> bolts(level);
            case LIFT -> lift(level);
            case PULL -> pull(level);
            case RAIN -> rain(level);
            case PETRIFY -> petrify(level);
            case BIRD -> {}
            case MANIFEST -> manifest(level);
            case CENTER_SIGN -> centerSign(level);
            case OBLIVION -> Obliviation.run(level, this);
            case CURSE -> Curses.run(level, this);
            default -> {}
        }
    }

    private void beam(ServerLevel level) {
        SpellProgram p = program;
        if (p.has(SpellProgram.WALL)) { windWall(level); return; }
        if (p.has(SpellProgram.LASH)) { lash(level); return; }
        if (p.element() == Sigil.WATER) { waterJet(level); return; }

        double len = Math.min(3 + p.power() * 0.35 + p.radius() * 3, 48) * (p.focused() ? 1.5 : 1);
        double width = Math.min(0.2 + p.radius() * 0.45, 5) * (p.focused() ? 0.6 : 1) * (p.spread() ? 1.8 : 1);
        Vec3 from = p.origin();
        Vec3 dir = p.direction();
        Vec3 to = from.add(dir.scale(len));

        ClipContext.Fluid fluids = p.element() == Sigil.FIRE || p.element() == Sigil.WATER ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE;
        BlockHitResult hit = level.clip(new ClipContext(from.add(dir.scale(0.1)), to, ClipContext.Block.COLLIDER, fluids, CollisionContext.empty()));
        if (hit.getType() == HitResult.Type.BLOCK) {
            to = com.fimkov.witchsatelier.compat.Ships.hitPoint(level, hit, from, to);
            len = Math.min(len, to.distanceTo(from));
        }

        fxLength = (float) len;
        fxWidth = (float) width;
        // the beam's particles (its body and its element's flourish) are spawned by each client near it from the
        // spell's fx message (SpellFxClient.beamParticles), not sent as particle packets every tick
        stream |= GlyphService.STREAM_BEAM | (hit.getType() == HitResult.Type.BLOCK ? GlyphService.STREAM_HIT : 0)
                | (p.gentle() ? GlyphService.STREAM_GENTLE : 0);
        flourish(level, from);

        double strength = Math.min(0.08 + p.power() * 0.006, 0.6);
        for (Entity e : entitiesAlong(level, from, dir, len, width)) {
            switch (p.element()) {
                case FIRE -> {
                    if (!p.gentle()) {
                        SpellHits.ignite(e, casterEntity(level), 4);
                        if (age % 10 == 0) SpellHits.burn(level, e, casterEntity(level), (float) (3 * SpellHits.grow(p.power())));
                    }
                }
                case WATER -> {
                    push(e, dir.scale(strength));
                    if (age % 10 == 0) SpellHits.soak(level, e, casterEntity(level), 80);
                    else e.clearFire();
                }
                case WIND, WIND_UNDERFOOT -> {
                    push(e, dir.scale(strength * 2));
                    SpellHits.catchFall(e, casterEntity(level), caster);
                }
                // a crystal beam is a lance of crystal: it cuts everything on its line
                case CRYSTAL -> { if (e instanceof LivingEntity le && age % 10 == 0) SpellHits.magic(level, le, casterEntity(level), (float) (4 * SpellHits.grow(p.power()))); }
                case LIGHT -> {
                    if (e instanceof LivingEntity le) {
                        le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0));
                        // Light Beam: it sears whatever stands in it and dazzles witches; the dead take it twice over
                        LivingEntity by = casterEntity(level);
                        if (!p.gentle() && !SpellHits.spared(le, by)) {
                            if (age % 10 == 0) SpellHits.magic(level, le, by, (float) (3.8 * SpellHits.grow(p.power())));
                            if (le instanceof Player) le.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 25, 0));
                        }
                        if (le.isInvertedHealAndHarm()) {
                            SpellHits.ignite(le, casterEntity(level), 3);
                            if (age % 10 == 0) SpellHits.magic(level, le, casterEntity(level), (float) (3.8 * SpellHits.grow(p.power())));
                        }
                    }
                }
                case AERIFORMS -> {
                    if (e instanceof LivingEntity le) le.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 100, 0));
                }
                case EARTH -> {
                    if (age <= 6) push(e, dir.scale(0.35));
                }
            }
        }

        if (hit.getType() == HitResult.Type.BLOCK && age % 20 == 1) {
            BlockPos hp = hit.getBlockPos();
            BlockPos front = hp.relative(hit.getDirection());
            if (p.element() == Sigil.FIRE && level.getFluidState(hp).is(FluidTags.WATER) && !p.gentle()) {
                if (level.getBlockState(hp).is(Blocks.WATER)) level.setBlock(hp, Blocks.AIR.defaultBlockState(), 3);
                level.sendParticles(Drawn.cloud(1.2f), hp.getX() + 0.5, hp.getY() + 1, hp.getZ() + 0.5, 12, 0.3, 0.2, 0.3, 0.03);
                level.playSound(null, hp, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8f, 1.4f);
            }
            switch (p.element()) {
                case FIRE -> {
                    if (p.gentle()) melt(level, hp);
                    else if (!onPlate && level.isEmptyBlock(front) && BaseFireBlock.canBePlacedAt(level, front, hit.getDirection()) && mayChange(level, front, false)) {
                        level.setBlock(front, BaseFireBlock.getState(level, front), 11);
                    }
                }
                case WATER -> douse(level, hp, front);
                default -> {}
            }
        }

        if (age == 1) {
            if (p.element() == Sigil.LIGHT || p.element() == Sigil.CRYSTAL) {
                for (double d = 1; d < len; d += 2.5) placeTemp(level, BlockPos.containing(from.add(dir.scale(d))), light(15));
            } else if (p.element() == Sigil.EARTH) {
                raisePillar(level, from, dir, Math.min(len, 1 + p.power() / 2));
            }
        }
    }

    private void spill(ServerLevel level) {
        SpellProgram p = program;
        if (p.has(SpellProgram.SANDSTORM)) { sandstorm(level); return; }
        if (p.has(SpellProgram.SCORCH)) { scorchingGale(level); return; }
        if (p.has(SpellProgram.MAGMA)) { moltenGround(level); return; }
        if (p.element() == Sigil.WATER) {
            if (floods()) flood(level);
            else waterWave(level);
            return;
        }
        double r = 1.5 + p.radius() * 1.2 + p.power() * 0.05;
        fxLength = (float) r;
        Vec3 o = p.origin();
        if (p.element() == Sigil.FIRE || p.element() == Sigil.WIND || p.element() == Sigil.EARTH) {
            double front = ((age - 1) % 30) * r / 26;
            if (front <= r) {
                int steps = (int) Math.max(8, front * Math.PI * 2 / 0.7);
                for (int k = 0; k < steps; k++) {
                    double a = k * Math.PI * 2 / steps + age * 0.05;
                    Vec3 at = o.add(p.normal().scale(0.15)).add(ring(p, a).scale(front));
                    if (!allowed(at)) continue;
                    Vec3 v = ring(p, a).scale(0.05).add(p.normal().scale(0.04));
                    ParticleOptions part = switch (p.element()) {
                        case FIRE -> Drawn.flame(p.gentle() ? 0.8f : 1.2f);
                        case WIND -> Drawn.sickle(0.9f);
                        default -> new BlockParticleOption(ParticleTypes.BLOCK,
                                level.getBlockState(BlockPos.containing(o.subtract(p.normal().scale(0.5)))).isAir() ? Blocks.DIRT.defaultBlockState()
                                        : level.getBlockState(BlockPos.containing(o.subtract(p.normal().scale(0.5)))));
                    };
                    level.sendParticles(part, at.x, at.y, at.z, 0, v.x, v.y, v.z, 1);
                }
                if ((age - 1) % 30 == 0) level.playSound(null, o.x, o.y, o.z, p.element() == Sigil.FIRE ? SoundEvents.BLAZE_SHOOT
                        : p.element() == Sigil.WIND ? SoundEvents.BREEZE_WIND_CHARGE_BURST.value() : SoundEvents.ROOTED_DIRT_BREAK, SoundSource.PLAYERS, 0.7f, 0.8f);
            }
        }
        for (int i = 0; i < 6; i++) {
            double a = level.random.nextDouble() * Math.PI * 2;
            double d = level.random.nextDouble() * r;
            Vec3 at = o.add(p.normal().scale(0.3)).add(ring(p, a).scale(d));
            if (allowed(at)) level.sendParticles(ElementLook.particle(p.element()), at.x, at.y, at.z, 1, 0.1, 0.1, 0.1, 0.02);
        }
        if (p.element() == Sigil.EARTH && age <= 24 && age % 6 == 0) earthWall(level, o, r, age / 6);
        if (age % 10 != 0) return;
        AABB box = new AABB(o, o).inflate(r);
        for (Entity e : level.getEntities((Entity) null, box, Entity::isAlive)) {
            if (e.position().distanceTo(o) > r || !allowed(e.position())) continue;
            switch (p.element()) {
                case FIRE -> { if (!p.gentle()) SpellHits.ignite(e, casterEntity(level), 3); }
                case WATER -> SpellHits.soak(level, e, casterEntity(level), 80);
                case WIND, WIND_UNDERFOOT -> push(e, e.position().subtract(o).normalize().scale(0.6));
                case EARTH -> {
                    if (e instanceof LivingEntity le && e.onGround()) {
                        le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
                        push(e, new Vec3(0, 0.25, 0));
                    }
                }
                case LIGHT -> {
                    if (e instanceof LivingEntity le) {
                        le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0));
                        // Flash: a burst of light on casting and every three seconds after
                        if (age % 60 == 10) flash(level, le);
                    }
                }
                // Crystal Shard: shards break out of the ground under everything in the ring, on casting and every three seconds
                case CRYSTAL -> { if (e instanceof LivingEntity le && age % 60 == 10) shard(level, le, o); }
                // Stifling Air: friends in the ring breathe as under water, foes find no air at all
                case AERIFORMS -> { if (e instanceof LivingEntity le) stifle(level, le); }
            }
        }
        if (p.element() == Sigil.LIGHT && age % 60 == 10) {
            level.sendParticles(ElementLook.particle(Sigil.LIGHT), o.x, o.y + 0.3, o.z, 24, r * 0.5, 0.4, r * 0.5, 0.15);
            level.playSound(null, o.x, o.y, o.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 1.6f);
        }
        if (p.element() == Sigil.LIGHT && age % 20 == 0) {
            for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o).inflate(r))) {
                if (le.isInvertedHealAndHarm() && le.position().distanceTo(o) <= r) {
                    SpellHits.magic(level, le, casterEntity(level), (float) (2 + p.power() * 0.08));
                    SpellHits.ignite(le, casterEntity(level), 2);
                }
            }
        }
        if (age == 10) {
            BlockPos front = BlockPos.containing(o.add(p.normal().scale(0.5)));
            switch (p.element()) {
                case WATER -> placeTemp(level, front, Blocks.WATER.defaultBlockState());
                case LIGHT, CRYSTAL -> {
                    for (int i = 0; i < 4; i++) {
                        double a = i * Math.PI / 2;
                        Vec3 spot = o.add(p.normal().scale(1)).add(ring(p, a).scale(r * 0.6));
                        if (allowed(spot)) placeTemp(level, BlockPos.containing(spot), light(14));
                    }
                    if (allowed(Vec3.atCenterOf(front))) placeTemp(level, front, light(15));
                }
                default -> {}
            }
        }
        if (p.element() == Sigil.FIRE && age % 20 == 0) {
            BlockPos center = BlockPos.containing(o);
            for (BlockPos bp : BlockPos.betweenClosed(center.offset(-(int) r, -1, -(int) r), center.offset((int) r, 1, (int) r))) {
                if (bp.distToCenterSqr(o) > r * r || !allowed(Vec3.atCenterOf(bp))) continue;
                if (regional() && Math.sqrt(bp.distToCenterSqr(o)) > p.radius() + 1.0) continue;
                if (p.gentle()) melt(level, bp);
                else if (!onPlate && (level.random.nextInt(12) == 0 || (regional() && level.random.nextInt(4) == 0)) && level.isEmptyBlock(bp) && BaseFireBlock.canBePlacedAt(level, bp, Direction.UP) && mayChange(level, bp, false)) {
                    level.setBlock(bp.immutable(), BaseFireBlock.getState(level, bp), 11);
                }
            }
        }
        if (p.element() == Sigil.WATER && age % 20 == 0) {
            GlyphService.washArea(level, o, r, strokes);
            BlockPos center = BlockPos.containing(o);
            for (BlockPos bp : BlockPos.betweenClosed(center.offset(-(int) r, -1, -(int) r), center.offset((int) r, 1, (int) r))) {
                if (bp.distToCenterSqr(o) <= r * r) douse(level, bp.immutable(), bp.immutable());
            }
        }
    }

    private void bolts(ServerLevel level) {
        // Stoop: Wind Underfoot with Bolts from the hand drives the witch herself along her aim
        if (handheld && program.element() == Sigil.WIND_UNDERFOOT && !program.focused()) { stoop(level); return; }
        if ((age - 1) % 4 != 0) return;
        SpellProgram p = program;
        Vec3 dir = p.direction();
        if (p.spread()) dir = dir.add(ring(p, level.random.nextDouble() * Math.PI * 2).scale(0.35)).normalize();
        Vec3 from = p.origin().add(dir.scale(0.6));
        double speed = 0.8 + Math.min(p.power() * 0.03, 1.2);
        // a Convergence sign draws the volley together: fewer, heavier shots that reach farther
        double heavy = p.focused() ? 1.5 : 1;
        // Flare Shot and Hurling Gale: a drawn-together volley of fire or wind is a single heavy shot that strikes at once
        if (p.focused() && p.element() == Sigil.FIRE) {
            hitscan(level, from, dir, 30, (float) (5.3 * SpellHits.grow(p.power())) * 1.5f, 1);
            level.playSound(null, from.x, from.y, from.z, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.8f, 0.9f);
            return;
        }
        if (p.focused() && (p.element() == Sigil.WIND || p.element() == Sigil.WIND_UNDERFOOT || p.element() == Sigil.AERIFORMS)) {
            hitscan(level, from, dir, 20, 1.5f, 1);
            level.playSound(null, from.x, from.y, from.z, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.9f, 0.8f);
            return;
        }
        switch (p.element()) {
            case FIRE -> {
                SmallFireball fb = new SmallFireball(level, from.x, from.y, from.z, dir.scale(speed));
                fb.setOwner(casterEntity(level));
                fb.setItem(Drawn.boltItem());
                level.sendParticles(Drawn.only(com.fimkov.witchsatelier.registry.ModParticles.CEL_BURST, -1, 0.7f), from.x, from.y, from.z, 1, 0, 0, 0, 0);
                level.addFreshEntity(fb);
            }
            case WIND, WIND_UNDERFOOT, AERIFORMS -> {
                WindCharge wc = new WindCharge(level, from.x, from.y, from.z, dir.scale(speed * (p.focused() ? 1.3 : 1)));
                wc.setOwner(casterEntity(level));
                level.addFreshEntity(wc);
            }
            case EARTH -> {
                hitscan(level, from, dir, 18 * heavy, (float) (5 * SpellHits.grow(p.power()) * heavy), 1);
                level.playSound(null, from.x, from.y, from.z, SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 0.8f, 0.7f);
                return;
            }
            // crystal needles go through: up to three creatures on the line
            case CRYSTAL -> hitscan(level, from, dir, 24 * heavy, (float) (3.7 * SpellHits.grow(p.power()) * heavy), 3);
            default -> hitscan(level, from, dir, 24 * heavy, (float) (3.75 * SpellHits.grow(p.power()) * heavy), 1);
        }
        level.playSound(null, from.x, from.y, from.z, SoundEvents.BREEZE_SHOOT, SoundSource.PLAYERS, 0.6f, 1.4f);
    }

    /** Stifling Air on one creature: a friend breathes as under water; a foe's breath runs out, then it drowns where it stands. */
    private void stifle(ServerLevel level, LivingEntity le) {
        LivingEntity by = casterEntity(level);
        if (SpellHits.spared(le, by)) {
            le.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 100, 0));
            return;
        }
        if (le.canBreatheUnderwater() || le.isInvertedHealAndHarm()) return;
        // the ring is passed every 10 ticks, and a creature on land gets 40 air back in that time
        int air = le.getAirSupply() - 80;
        le.setAirSupply(Math.max(-20, air));
        if (air <= 0 && age % 20 == 0) SpellHits.hurt(level, le, by, net.minecraft.world.damagesource.DamageTypes.DROWN, 2f);
        level.sendParticles(ParticleTypes.BUBBLE_POP, le.getX(), le.getEyeY(), le.getZ(), 3, 0.2, 0.1, 0.2, 0.01);
    }

    /** A flash on one creature: mobs lose their target for five seconds, players are blinded for four (time to draw a glyph), all take a little. */
    private void flash(ServerLevel level, LivingEntity le) {
        LivingEntity by = casterEntity(level);
        if (SpellHits.spared(le, by)) return;
        if (le instanceof net.minecraft.world.entity.Mob mob) SpellHits.daze(level, mob, by, 100);
        if (le instanceof Player) le.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0));
        SpellHits.magic(level, le, by, (float) (1 + program.power() * 0.05));
    }

    /** A crystal shard breaking out under one creature: it is cut and thrown up a little. */
    private void shard(ServerLevel level, LivingEntity le, Vec3 o) {
        LivingEntity by = casterEntity(level);
        if (SpellHits.spared(le, by)) return;
        SpellHits.magic(level, le, by, (float) (2 + program.power() * 0.15));
        push(le, new Vec3(0, 0.4, 0));
        level.sendParticles(ElementLook.particle(Sigil.CRYSTAL), le.getX(), le.getY() + 0.1, le.getZ(), 6, 0.2, 0.1, 0.2, 0.08);
        level.playSound(null, le.getX(), le.getY(), le.getZ(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.8f, 1.1f);
    }

    /** A shot along {@code dir}: hits the first creature in its way, or the first {@code pierce} when it goes through. */
    /**
     * What a shot leaves along its line, one look to each: water bolts are a run of drops that bursts into spray; crystal
     * needles a fine glinting thread; a stone spear a run of grit with a dusty crack where it lands; a flare a streak of
     * fire that leaves smoke; a hurled gale a corkscrew of wind; anything else the element's own trail.
     */
    private void shotTrail(ServerLevel level, Vec3 from, Vec3 dir, double reach, Vec3 wall) {
        Sigil el = program.element();
        boolean heavy = program.focused();
        Vec3 up = Math.abs(dir.y) < 0.95 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 a = dir.cross(up).normalize(), b = dir.cross(a).normalize();
        Vec3 end = from.add(dir.scale(reach));
        switch (el) {
            case WATER -> {
                for (double d = 0; d < reach; d += 0.5) {
                    Vec3 p = from.add(dir.scale(d));
                    level.sendParticles(Drawn.drop(), p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0);
                    if (((int) (d * 2)) % 3 == 0) level.sendParticles(ElementLook.spray(), p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.01);
                }
                level.sendParticles(Drawn.splash(), end.x, end.y, end.z, 10, 0.25, 0.25, 0.25, 0.12);
                level.sendParticles(ParticleTypes.SPLASH, end.x, end.y, end.z, 12, 0.3, 0.3, 0.3, 0.1);
            }
            case CRYSTAL -> {
                for (double d = 0; d < reach; d += 0.25) {
                    Vec3 p = from.add(dir.scale(d));
                    level.sendParticles(ElementLook.trail(el), p.x, p.y, p.z, 1, 0, 0, 0, 0);
                    if (((int) (d * 4)) % 7 == 0) level.sendParticles(Drawn.star(Sigil.CRYSTAL, 0.6f), p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0);
                }
                level.sendParticles(Drawn.star(Sigil.CRYSTAL, 1.2f), end.x, end.y, end.z, 4, 0.15, 0.15, 0.15, 0.04);
                level.playSound(null, end.x, end.y, end.z, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 0.8f, 1.6f);
            }
            case EARTH -> {
                var stone = new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState());
                for (double d = 0; d < reach; d += 0.35) {
                    Vec3 p = from.add(dir.scale(d));
                    level.sendParticles(stone, p.x, p.y, p.z, 2, 0.06, 0.06, 0.06, 0);
                    if (((int) (d * 3)) % 4 == 0) level.sendParticles(Drawn.sandStreak(0.8f), p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0);
                }
                level.sendParticles(stone, end.x, end.y, end.z, 18, 0.25, 0.25, 0.25, 0.2);
                level.sendParticles(Drawn.sandCurl(1.2f), end.x, end.y, end.z, 3, 0.2, 0.2, 0.2, 0.02);
            }
            case FIRE -> {
                for (double d = 0; d < reach; d += 0.25) {
                    Vec3 p = from.add(dir.scale(d));
                    level.sendParticles(Drawn.flame(heavy ? 2f : 1.5f), p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0.005);
                    if (((int) (d * 2.5)) % 3 == 0) level.sendParticles(Drawn.ember(0.8f), p.x, p.y, p.z, 1, 0.1, 0.1, 0.1, 0.02);
                    if (((int) (d * 2.5)) % 5 == 0) level.sendParticles(Drawn.smoke(0.8f), p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.005);
                }
                level.sendParticles(Drawn.burst(1.4f), end.x, end.y, end.z, 1, 0, 0, 0, 0);
                level.sendParticles(Drawn.flame(1.4f), end.x, end.y, end.z, 10, 0.3, 0.3, 0.3, 0.06);
            }
            case WIND, WIND_UNDERFOOT, AERIFORMS -> {
                for (double d = 0; d < reach; d += 0.3) {
                    double t = d * 2.2;
                    Vec3 p = from.add(dir.scale(d)).add(a.scale(Math.cos(t) * 0.35)).add(b.scale(Math.sin(t) * 0.35));
                    level.sendParticles(Drawn.streak(1f), p.x, p.y, p.z, 0, dir.x, dir.y, dir.z, 0.25);
                    if (((int) (d * 3.3)) % 6 == 0) level.sendParticles(Drawn.sickle(1.2f), p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0);
                }
                level.sendParticles(ParticleTypes.GUST, end.x, end.y, end.z, 1, 0, 0, 0, 0);
            }
            default -> {
                for (double d = 0; d < reach; d += 0.4) {
                    Vec3 p = from.add(dir.scale(d));
                    level.sendParticles(ElementLook.trail(el), p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0);
                }
            }
        }
    }

    void hitscan(ServerLevel level, Vec3 from, Vec3 dir, double range, float damage, int pierce) {
        Vec3 to = from.add(dir.scale(range));
        BlockHitResult bh = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (bh.getType() == HitResult.Type.BLOCK) to = com.fimkov.witchsatelier.compat.Ships.hitPoint(level, bh, from, to);
        double len = Math.min(range, to.distanceTo(from));
        List<Entity> hit = new ArrayList<>();
        List<Double> at = new ArrayList<>();
        LivingEntity by = casterEntity(level);
        for (Entity e : level.getEntities((Entity) null, new AABB(from, to).inflate(1), en -> en instanceof LivingEntity && en.isAlive())) {
            if (SpellHits.spared(e, by)) continue;
            var clip = e.getBoundingBox().inflate(0.3).clip(from, to);
            if (clip.isEmpty()) continue;
            double d = clip.get().distanceTo(from);
            int k = 0;
            while (k < at.size() && at.get(k) < d) k++;
            at.add(k, d);
            hit.add(k, e);
        }
        while (hit.size() > pierce) { hit.remove(hit.size() - 1); at.remove(at.size() - 1); }
        double reach = pierce > 1 || hit.isEmpty() ? len : at.get(0);
        shotTrail(level, from, dir, reach, hit.isEmpty() && bh.getType() == HitResult.Type.BLOCK ? to : null);
        for (Entity target : hit) {
            SpellHits.magic(level, target, by, damage);
            push(target, dir.scale(0.5));
            switch (program.element()) {
                // water bolts soak: fire goes out and stays out, and the creature slows a little
                case WATER -> SpellHits.soak(level, target, by, 120);
                // a flare sets alight what it hits and scorches whatever stands close by
                case FIRE -> {
                    SpellHits.ignite(target, by, 5);
                    for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(1.5), x -> x != target)) {
                        SpellHits.burn(level, near, by, damage * 0.4f);
                        SpellHits.ignite(near, by, 3);
                    }
                    level.sendParticles(Drawn.smoke(1f), target.getX(), target.getY() + 1, target.getZ(), 8, 0.4, 0.4, 0.4, 0.02);
                }
                // a gust throws what it hits; flung into a wall it is hurt by the wall
                case WIND, WIND_UNDERFOOT, AERIFORMS -> SpellHits.hurl(level, target, by, dir.scale(1.0 + program.power() * 0.02).add(0, 0.45, 0));
                case LIGHT -> {
                    if (target instanceof LivingEntity le) {
                        le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0));
                        if (le.isInvertedHealAndHarm()) { SpellHits.magic(level, le, by, damage); SpellHits.ignite(le, by, 3); }
                    }
                }
                case EARTH -> {
                    if (target instanceof LivingEntity le) {
                        le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
                        // a heavy stone shard pins a creature that has a wall at its back
                        if (program.focused() && pinned(level, target, dir)) {
                            SpellHits.hurt(level, le, by, net.minecraft.world.damagesource.DamageTypes.FLY_INTO_WALL, 3f);
                            le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 3));
                            level.playSound(null, le.getX(), le.getY(), le.getZ(), SoundEvents.STONE_HIT, SoundSource.PLAYERS, 1f, 0.6f);
                        }
                    }
                }
                default -> {}
            }
        }
    }

    /** Whether a solid block stands right behind {@code e} along {@code dir} (within about a block and a half). */
    private static boolean pinned(ServerLevel level, Entity e, Vec3 dir) {
        Vec3 c = e.getBoundingBox().getCenter();
        Vec3 flat = new Vec3(dir.x, 0, dir.z);
        if (flat.lengthSqr() < 1e-4) return false;
        flat = flat.normalize();
        double half = e.getBbWidth() / 2;
        for (double d = half + 0.2; d <= half + 1.5; d += 0.4) {
            BlockPos at = BlockPos.containing(c.add(flat.scale(d)));
            if (level.getBlockState(at).isCollisionShapeFullBlock(level, at)) return true;
        }
        return false;
    }

    private void lift(ServerLevel level) {
        SpellProgram p = program;
        // Updraft and Downdraft: from the hand, wind lifts (or drives down) the creature under the aim, not the air before it
        if (handheld && !worn && p.element() == Sigil.WIND && !p.has(SpellProgram.SOFT)) { updraft(level); return; }
        if (p.element() == Sigil.EARTH && !p.inverted() && p.normal().y > 0.5) { earthRise(level); return; }
        if (!p.inverted() && !worn) {
            switch (p.element()) {
                case FIRE -> { pyreball(level); return; }
                case LIGHT -> { floatglow(level); return; }
                case WATER -> { if (handheld || p.normal().y > 0.5) { waterRise(level); return; } }
                default -> {}
            }
        }
        double r = Math.max(0.6, p.radius());

        boolean soft = p.has(SpellProgram.SOFT) && !p.inverted();
        double h = soft ? 6 + p.power() * 0.3 + r * 2 : 2 + p.power() * 0.15 + r * 1.2;
        fxLength = (float) h;
        fxWidth = (float) r;
        Vec3 o = p.origin();
        Vec3 n = p.normal();
        AABB box = new AABB(o, o.add(n.scale(h))).inflate(r);
        if (age % 3 == 0) {
            Vec3 at = o.add(ring(p, level.random.nextDouble() * Math.PI * 2).scale(level.random.nextDouble() * r));
            level.sendParticles(ElementLook.particle(p.element()), at.x, at.y, at.z, 1, 0, 0, 0, 0.02);
        }
        for (Entity e : level.getEntities((Entity) null, box, Entity::isAlive)) {
            Vec3 rel = e.position().subtract(o);
            double along = rel.dot(n);
            double side = rel.subtract(n.scale(along)).length();
            if (side > r || along < -0.5 || along > h || !allowed(e.position()) || SpellHits.fliesFree(e)) continue;
            Vec3 v = e.getDeltaMovement();
            double target = p.inverted() ? -0.6 : soft ? -0.08 : 0.25 + Math.min(p.power() * 0.01, 0.4);
            double cur = v.dot(n);
            if ((p.inverted() ? cur > target : cur < target) && !SpellHits.immovable(e)) {
                e.setDeltaMovement(v.add(SpellHits.shove(e, n.scale((target - cur) * (soft ? 0.5 : 0.35)))));
                e.hurtMarked = true;
            }
            if (!p.inverted()) SpellHits.catchFall(e, casterEntity(level), caster);
            if (e instanceof ServerPlayer sp) Airborne.hold(sp);
            if (p.vortex() != 0) swirl(e, o, n, p.vortex() * 0.15);
        }
    }

    private void pull(ServerLevel level) {
        SpellProgram p = program;
        if (p.has(SpellProgram.BEND)) { wallBend(level); return; }
        // Grasping Wind: from the hand, the wind takes the one creature under the aim (reversed: takes the witch to it)
        if (handheld && p.element() == Sigil.WIND && grasp(level)) return;
        double r = 3 + p.radius() * 1.5 + p.power() * 0.1;
        fxLength = (float) r;
        // from the hand the pull draws to just before the caster, within reach of their hands
        Vec3 o = handheld ? p.origin() : p.origin().add(p.normal().scale(0.5));
        LivingEntity self = handheld ? casterEntity(level) : null;
        double accel = 0.04 + Math.min(p.power() * 0.004, 0.12);
        for (int i = 0; i < 4; i++) {
            double a = level.random.nextDouble() * Math.PI * 2;
            Vec3 at = o.add(ring(p, a).scale(r * (0.4 + level.random.nextDouble() * 0.6)));
            Vec3 v = o.subtract(at).normalize().scale(p.inverted() ? -0.2 : 0.2);
            level.sendParticles(ElementLook.particle(p.element()), at.x, at.y, at.z, 0, v.x, v.y, v.z, 1);
        }
        for (Entity e : level.getEntities((Entity) null, new AABB(o, o).inflate(r), Entity::isAlive)) {
            if (self != null && carries(e, self)) continue;
            Vec3 to = o.subtract(handheld ? e.getBoundingBox().getCenter() : e.position());
            double d = to.length();
            if (d > r || d < 0.4 || !allowed(e.position())) continue;
            Vec3 f = to.normalize().scale(p.inverted() ? -accel * 1.5 : accel);
            push(e, f);
            if (p.vortex() != 0) swirl(e, o, p.normal(), p.vortex() * accel * 2);
            if (p.element() == Sigil.FIRE && !p.gentle() && d < 1.5 && age % 10 == 0) SpellHits.ignite(e, casterEntity(level), 2);
            if (p.element() == Sigil.WATER) {
                e.clearFire();
                // Whirlpool: in water the pull drags swimmers down and round, and air-breathers drown
                if (e.isInWater() && e instanceof LivingEntity le && !p.gentle()) whirl(level, le, o);
            }
            if (p.element() == Sigil.EARTH && e instanceof LivingEntity le && e.onGround()) {
                le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, p.inverted() ? 0 : 2));
                if (!p.inverted()) e.setDeltaMovement(e.getDeltaMovement().multiply(0.6, 1, 0.6));
            }
        }
        if (p.element() == Sigil.WATER && age % 3 == 0) {
            for (int i = 0; i < 3; i++) {
                double a = age * 0.4 + i * Math.PI * 2 / 3, d = 0.4 + (age % 20) * 0.08;
                Vec3 at = o.add(ring(p, a).scale(d));
                if (level.getFluidState(BlockPos.containing(at)).is(FluidTags.WATER))
                    level.sendParticles(ParticleTypes.BUBBLE, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0);
            }
        }
        if (p.has(SpellProgram.FIRESTORM) && p.element() == Sigil.FIRE) firestorm(level, o);
    }

    /** Whether {@code e} is the caster, or carries them or is carried by them: a spell in hand never drags its own witch. */
    static boolean carries(Entity e, Entity caster) {
        return e == caster || e.hasIndirectPassenger(caster) || caster.hasIndirectPassenger(e);
    }

    private void rain(ServerLevel level) {
        SpellProgram p = program;
        double r = 3 + p.radius() * 2 + p.power() * 0.1;
        fxLength = (float) r;
        Vec3 o = p.origin();
        Vec3 top = o.add(p.normal().scale(4 + p.radius()));
        ParticleOptions drop = switch (p.element()) {
            case WATER -> ElementLook.droplet();
            case FIRE -> Drawn.ember(1.6f);
            case LIGHT, CRYSTAL -> Drawn.star(p.element(), 0.9f);
            case EARTH -> ParticleTypes.ASH;
            default -> Drawn.drop();
        };
        if (p.element() == Sigil.WATER) {
            for (int i = 0; i < 5; i++) {
                double a = level.random.nextDouble() * Math.PI * 2, d = Math.sqrt(level.random.nextDouble()) * r;
                Vec3 at = top.add(ring(p, a).scale(d));
                level.sendParticles(drop, at.x, at.y, at.z, 0, 0, -0.6, 0, 1);
            }
            if (age % 40 == 1) level.playSound(null, o.x, o.y + 2, o.z, SoundEvents.WEATHER_RAIN, SoundSource.WEATHER, 0.5f, 1f);
        } else {
            Vec3 down = p.normal().scale(-1);
            double speed = p.element() == Sigil.LIGHT || p.element() == Sigil.CRYSTAL ? 0.45 : 0.2;
            for (int i = 0; i < 12; i++) {
                double a = level.random.nextDouble() * Math.PI * 2, d = Math.sqrt(level.random.nextDouble()) * r;
                Vec3 at = top.add(ring(p, a).scale(d));
                level.sendParticles(drop, at.x, at.y, at.z, 0, down.x, down.y, down.z, speed * (0.8 + level.random.nextDouble() * 0.4));
            }
        }
        if (age % 20 != 0) return;
        if (p.element() == Sigil.WATER) GlyphService.washArea(level, top.add(p.normal().scale(-4 - p.radius())), r, strokes);
        BlockPos c = BlockPos.containing(o);
        int ri = (int) Math.ceil(r);
        for (BlockPos bp : BlockPos.betweenClosed(c.offset(-ri, -2, -ri), c.offset(ri, 2, ri))) {
            if (bp.distToCenterSqr(o) > r * r || !allowed(Vec3.atCenterOf(bp))) continue;
            BlockPos at = bp.immutable();
            BlockState st = level.getBlockState(at);
            if (p.element() == Sigil.WATER) {
                douse(level, at, at);
                if (st.is(BlockTags.CROPS) && level.random.nextInt(6) == 0) st.randomTick(level, at, level.random);
                if (st.is(Blocks.CAULDRON) && level.random.nextInt(4) == 0) level.setBlock(at, Blocks.WATER_CAULDRON.defaultBlockState(), 3);
                else if (st.is(Blocks.WATER_CAULDRON) && st.getValue(LayeredCauldronBlock.LEVEL) < 3 && level.random.nextInt(4) == 0)
                    level.setBlock(at, st.cycle(LayeredCauldronBlock.LEVEL), 3);
                if (level.random.nextInt(30) == 0 && st.isAir() && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP))
                    level.sendParticles(Drawn.splash(), at.getX() + 0.5, at.getY() + 0.05, at.getZ() + 0.5, 3, 0.3, 0, 0.3, 0.05);
            }
        }
        for (Entity e : level.getEntities((Entity) null, new AABB(o, top).inflate(r, 1, r), Entity::isAlive)) {
            if (!allowed(e.position())) continue;
            switch (p.element()) {
                case WATER -> e.clearFire();
                case FIRE -> {
                    if (!p.gentle()) {
                        SpellHits.ignite(e, casterEntity(level), 2);
                        // Ember Rain: the embers burn as they land
                        if (age % 20 == 0 && e instanceof LivingEntity le) SpellHits.burn(level, le, casterEntity(level), (float) (1 + p.power() * 0.03));
                    }
                }
                case LIGHT, CRYSTAL -> {
                    if (e instanceof LivingEntity le) {
                        le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0));
                        if (le.isInvertedHealAndHarm()) SpellHits.magic(level, le, casterEntity(level), 1.5f);
                    }
                }
                case EARTH -> {
                    if (e instanceof LivingEntity le) SpellHits.hurt(level, le, casterEntity(level), net.minecraft.world.damagesource.DamageTypes.FALLING_BLOCK, 1f);
                }
                default -> {}
            }
        }
        if ((p.element() == Sigil.LIGHT || p.element() == Sigil.CRYSTAL) && age % 40 == 0) {
            for (int i = 0; i < 3; i++) {
                double a = level.random.nextDouble() * Math.PI * 2, d = Math.sqrt(level.random.nextDouble()) * r;
                BlockPos at = BlockPos.containing(o.add(ring(p, a).scale(d)).add(0, 0.5, 0));
                for (int k = 0; k < 4 && level.getBlockState(at.below()).isAir(); k++) at = at.below();
                placeTemp(level, at, light(12));
            }
        }
    }

    /** How bright a Lantern-like spell (Light or Crystal with nothing but a ring) shines; 0 for any other spell. */
    public static int lanternLight(SpellProgram p) {
        if (p.form() != Form.MANIFEST || (p.element() != Sigil.LIGHT && p.element() != Sigil.CRYSTAL)
                || p.has(SpellProgram.CAGE) || p.has(SpellProgram.STEED)) return 0;
        return Math.max(1, Math.min(15, 8 + (int) p.power()));
    }

    private void manifest(ServerLevel level) {
        SpellProgram p = program;
        if (p.has(SpellProgram.CAGE)) { waterCage(level); return; }
        if (p.has(SpellProgram.STEED)) { steed(level); return; }
        // a Radial sign sends Water out as a Rising Wave and Earth as a ring of spikes running along the ground
        if (p.gentle() && (p.element() == Sigil.WATER || p.element() == Sigil.EARTH)) { runningRing(level, p.element() == Sigil.WATER); return; }
        Vec3 o = p.origin().add(p.normal().scale(0.4));
        // a Light lantern's look (its light and rare sparkles) is drawn by each client: no motes over the network
        boolean lightLantern = p.element() == Sigil.LIGHT && lanternLight(p) > 0;
        if (!lightLantern && !aura(level)) {
            if (age % 2 == 0) look(level, ElementLook.particle(p.element()), o.x, o.y, o.z, 2, p.radius() * 0.2, 0.1, p.radius() * 0.2, 0.01);
        }
        if (moving) {
            if (lanternLight(p) > 0) lightAlong(level, BlockPos.containing(o));
        } else if (handheld && lanternLight(p) > 0 && (age == 1 || age % 4 == 0)) carryLight(level, BlockPos.containing(o));
        else if (age == 1) onShipBlocks(() -> {
            // on a ship, the ship's own cell in front of the glyph
            BlockPos front = BlockPos.containing(program.origin().add(program.normal().scale(0.4)));
            switch (p.element()) {
                case LIGHT, CRYSTAL -> placeTemp(level, front, light(lanternLight(p)));
                case WATER -> { if (p.normal().y > 0.5) placeTemp(level, front, Blocks.WATER.defaultBlockState()); }
                case FIRE -> { if (!p.gentle() && p.normal().y > 0.5 && BaseFireBlock.canBePlacedAt(level, front, Direction.UP)) placeTemp(level, front, BaseFireBlock.getState(level, front)); }
                default -> {}
            }
        });
        if (shipToPlot != null && lanternLight(p) > 0 && age % 5 == 1) lightRoundShip(level, BlockPos.containing(o), lanternLight(p));
        onShipBlocks(() -> tendBlocks(level));
        if (p.element() == Sigil.WIND_UNDERFOOT || p.element() == Sigil.AERIFORMS) {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o).inflate(Math.max(1, p.radius()) + 1))) {
                e.addEffect(new MobEffectInstance(p.element() == Sigil.AERIFORMS ? MobEffects.WATER_BREATHING : MobEffects.JUMP, 40, 1));
                if (p.element() == Sigil.WIND_UNDERFOOT) e.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0));
            }
        }
    }

    /** What Quickening Soil and a Warming Hearth do to the blocks round them; on a ship, to the ship's own. */
    private void tendBlocks(ServerLevel level) {
        SpellProgram p = program;
        if (p.element() == Sigil.EARTH && age % 20 == 0) {
            double r = 2 + p.radius() * 2;
            BlockPos c = BlockPos.containing(p.origin());
            int ri = (int) Math.ceil(r);

            List<BlockPos> growing = new ArrayList<>();
            for (BlockPos bp : BlockPos.betweenClosed(c.offset(-ri, -1, -ri), c.offset(ri, 2, ri))) {
                if (bp.distToCenterSqr(p.origin()) > r * r) continue;
                BlockState st = level.getBlockState(bp);
                if (st.getBlock() instanceof BonemealableBlock b && b.isValidBonemealTarget(level, bp, st)
                        && !(st.getBlock() instanceof GrassBlock)) growing.add(bp.immutable());
            }
            // sugar cane and cactus take no bone meal: the soil hurries their own growth instead
            for (BlockPos bp : BlockPos.betweenClosed(c.offset(-ri, -1, -ri), c.offset(ri, 2, ri))) {
                if (bp.distToCenterSqr(p.origin()) > r * r) continue;
                BlockState st = level.getBlockState(bp);
                if (st.is(net.minecraft.world.level.block.Blocks.SUGAR_CANE) || st.is(net.minecraft.world.level.block.Blocks.CACTUS)) {
                    for (int i = 0; i < 4; i++) {
                        BlockState now = level.getBlockState(bp);
                        if (!now.is(st.getBlock())) break;
                        now.randomTick(level, bp, level.random);
                    }
                }
            }
            Collections.shuffle(growing, new Random(level.random.nextLong()));
            for (BlockPos at : growing.subList(0, Math.min(3, growing.size()))) {
                BlockState st = level.getBlockState(at);
                ((BonemealableBlock) st.getBlock()).performBonemeal(level, level.random, at, st);
                Vec3 seen = com.fimkov.witchsatelier.compat.Ships.seen(level, Vec3.atCenterOf(at));
                look(level, ParticleTypes.HAPPY_VILLAGER, seen.x, seen.y + 0.1, seen.z, 4, 0.3, 0.3, 0.3, 0);
            }
        }
        if (p.element() == Sigil.FIRE && p.gentle() && age % 10 == 0) {
            double r = 1.5 + p.radius() * 1.5;
            BlockPos c = BlockPos.containing(p.origin());
            int ri = (int) Math.ceil(r);
            List<BlockPos> cold = new ArrayList<>();
            for (BlockPos bp : BlockPos.betweenClosed(c.offset(-ri, -1, -ri), c.offset(ri, 2, ri))) {
                if (bp.distToCenterSqr(p.origin()) > r * r) continue;

                Vec3 rel = Vec3.atCenterOf(bp).subtract(p.origin());
                double along = rel.dot(p.normal());
                if (along < 0 && rel.subtract(p.normal().scale(along)).length() < p.radius() + 1) continue;
                BlockState st = level.getBlockState(bp);
                if (st.is(Blocks.SNOW) || st.is(Blocks.SNOW_BLOCK) || st.is(Blocks.POWDER_SNOW) || st.is(Blocks.ICE)) cold.add(bp.immutable());
            }
            cold.sort(Comparator.comparingDouble(bp -> bp.distToCenterSqr(p.origin())));
            for (BlockPos bp : cold.subList(0, Math.min(3, cold.size()))) {
                melt(level, bp);
                Vec3 seen = com.fimkov.witchsatelier.compat.Ships.seen(level, Vec3.atCenterOf(bp));
                look(level, Drawn.cloud(1f), seen.x, seen.y + 0.3, seen.z, 2, 0.2, 0.1, 0.2, 0.01);
            }
        }
    }

    /**
     * The look of a glyph that works where it lies, one to each kind, in place of a few motes of its colour:
     * Quickening Soil breathes, the soil round it heaving in slow rings with green sparks rising off it; a Warming
     * Hearth keeps a ring of small flames dancing round it and lazy embers; Sylph Step lifts a little whirl of wind;
     * Breath of the Deep breathes out slow mist and air bubbles; a Sand Cage keeps sand curling round its edge.
     * False when this glyph has no look of its own.
     */
    private boolean aura(ServerLevel level) {
        SpellProgram p = program;
        if (handheld) return false;
        Vec3 c = p.origin().add(p.normal().scale(0.05));
        double r = Math.max(0.6, p.radius());
        var rnd = level.random;
        switch (p.element()) {
            case EARTH -> {
                if (p.has(SpellProgram.BIND)) {
                    // a Sand Cage: sand running round its edge, rising and falling as it goes
                    if (age % 2 == 0) for (int k = 0; k < 3; k++) {
                        double a = age * 0.09 + k * Math.PI * 2 / 3;
                        Vec3 at = c.add(frame.planeVector(Math.cos(a), Math.sin(a)).scale(r * 1.05)).add(p.normal().scale(0.3 + 0.25 * Math.sin(age * 0.12 + k)));
                        look(level, Drawn.sandCurl(0.9f), at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0);
                    }
                    return true;
                }
                // Quickening Soil: a slow ring of heaving soil every two seconds, green sparks lifting off the ground
                if (age % 40 < 16 && age % 2 == 0) {
                    double ring = (1 + (age % 40) / 16.0 * 2.5) * r;
                    int n = (int) (ring * 5);
                    BlockState under = level.getBlockState(plotPos(BlockPos.containing(c.subtract(p.normal().scale(0.5)))));
                    if (under.isAir()) under = Blocks.DIRT.defaultBlockState();
                    var grit = new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, under);
                    for (int k = 0; k < n; k++) {
                        if (rnd.nextInt(3) != 0) continue;
                        double a = k * Math.PI * 2 / n;
                        Vec3 at = c.add(frame.planeVector(Math.cos(a), Math.sin(a)).scale(ring));
                        look(level, grit, at.x, at.y + 0.05, at.z, 1, 0.05, 0.02, 0.05, 0.05);
                    }
                }
                if (age % 3 == 0) {
                    double a = rnd.nextDouble() * Math.PI * 2, rr = Math.sqrt(rnd.nextDouble()) * r * 3;
                    Vec3 at = c.add(frame.planeVector(Math.cos(a), Math.sin(a)).scale(rr));
                    look(level, ParticleTypes.COMPOSTER, at.x, at.y + 0.1, at.z, 0, 0, 1, 0, 0.04);
                }
                if (age % 9 == 0) look(level, ParticleTypes.SPORE_BLOSSOM_AIR, c.x, c.y + 0.6, c.z, 1, r, 0.3, r, 0);
                return true;
            }
            case FIRE -> {
                if (!p.gentle()) return false;
                // a Warming Hearth: six little flames dancing round the ring, embers drifting up slowly between them
                if (age % 2 == 0) for (int k = 0; k < 6; k++) {
                    double a = age * 0.03 + k * Math.PI / 3;
                    Vec3 at = c.add(frame.planeVector(Math.cos(a), Math.sin(a)).scale(r * 0.85)).add(p.normal().scale(0.1));
                    look(level, Drawn.flame(0.7f + 0.2f * (float) Math.sin(age * 0.3 + k)), at.x, at.y, at.z, 0, 0, 1, 0, 0.03);
                }
                if (age % 5 == 0) look(level, Drawn.ember(0.7f), c.x, c.y + 0.3, c.z, 1, r * 0.5, 0.1, r * 0.5, 0.02);
                if (age % 12 == 0) look(level, Drawn.smoke(0.7f), c.x, c.y + 0.6, c.z, 1, r * 0.3, 0.1, r * 0.3, 0.01);
                return true;
            }
            case WIND_UNDERFOOT -> {
                // Sylph Step: a little whirl of wind climbing off the glyph, streaks winding up round it
                if (age % 2 == 0) for (int k = 0; k < 2; k++) {
                    double h = ((age * 0.04 + k * 0.5) % 1.0);
                    double a = age * 0.25 + k * Math.PI;
                    double rr = r * (0.9 - 0.4 * h);
                    Vec3 at = c.add(frame.planeVector(Math.cos(a), Math.sin(a)).scale(rr)).add(p.normal().scale(h * 2.2));
                    Vec3 t = frame.planeVector(-Math.sin(a), Math.cos(a));
                    look(level, Drawn.streak(1f), at.x, at.y, at.z, 0, t.x, t.y + 0.3, t.z, 0.2);
                }
                if (age % 10 == 0) look(level, Drawn.sickle(1f), c.x, c.y + 0.4, c.z, 1, r * 0.4, 0.2, r * 0.4, 0);
                return true;
            }
            case AERIFORMS -> {
                // Breath of the Deep: slow breaths of mist from the glyph, and bubbles of air rising and bursting
                double breath = Math.sin(age * 0.07);
                if (breath > 0.3 && age % 3 == 0) look(level, Drawn.cloud(0.9f), c.x, c.y + 0.2, c.z, 1, r * 0.5, 0.05, r * 0.5, 0.01);
                if (age % 4 == 0) {
                    double a = rnd.nextDouble() * Math.PI * 2, rr = Math.sqrt(rnd.nextDouble()) * r;
                    Vec3 at = c.add(frame.planeVector(Math.cos(a), Math.sin(a)).scale(rr));
                    look(level, ElementLook.droplet(), at.x, at.y + 0.2, at.z, 0, 0, 1, 0, 0.05);
                }
                if (age % 7 == 0) look(level, ParticleTypes.BUBBLE_POP, c.x, c.y + 1.2, c.z, 2, r * 0.5, 0.4, r * 0.5, 0);
                return true;
            }
            default -> { return false; }
        }
    }

    /** Tetia's Cloud over this glyph, while it is there. */
    private CloudBed cloud;

    /**
     * Keeps Tetia's Cloud over the glyph; false where there can be none and the glyph is only a Billowing one, which still
     * breaks falls: on armour and shoes, on a plate a contraption carries, and on a Sable ship, whose blocks lie far from
     * where it is seen.
     */
    private boolean cloud(ServerLevel level) {
        if (worn || keepWhile != null || moving || shipToWorld != null) {
            dropCloud();
            return false;
        }
        if (cloud != null && age % 10 == 0 && !handheld && Math.abs(cloud.radius() - CloudBed.reach(program.radius())) > 0.3) dropCloud();
        if (cloud != null) return true;
        Vec3 at = program.origin(), out = program.normal();
        if (handheld) {
            LivingEntity by = casterEntity(level);
            if (by == null) return false;
            // from a page in the hand it swells up under the one who holds it
            at = by.position().subtract(0, by.onGround() ? 0.3 : 1.3, 0).add(0, 0.05, 0);
            out = new Vec3(0, 1, 0);
        }
        cloud = CloudBed.grow(level, at, out, program.radius(), caster, quiet);
        return true;
    }

    /** Whether Tetia's Cloud over this glyph has swelled up. */
    public boolean cloudStands() {
        return cloud != null && cloud.risen();
    }

    private void dropCloud() {
        if (cloud != null) cloud.thin();
        cloud = null;
    }

    private void centerSign(ServerLevel level) {
        SpellProgram p = program;
        if (CloudBed.asked(p) && cloud(level)) return;
        if (p.centerSign() == SignType.WINDOW) {
            if (age == 1) onShipBlocks(() -> WindowwayService.open(level, this));
            return;
        }
        Vec3 o = p.origin().add(p.normal().scale(0.5));
        double r = Math.max(1.5, p.radius() * 2);
        if (age % 4 == 0) level.sendParticles(ElementLook.rune(null, p.centerSign()), o.x, o.y, o.z, 1, r * 0.4, 0.2, r * 0.4, 0);
        if (age % 20 != 0) return;
        AABB box = new AABB(o, o).inflate(r);
        if (p.centerSign() == SignType.REPETITION) {
            for (Player pl : level.getEntitiesOfClass(Player.class, box)) {
                for (ItemStack st : new ItemStack[]{pl.getMainHandItem(), pl.getOffhandItem()}) {
                    if (st.isDamaged() && !(st.getItem() instanceof InkPenItem)) {
                        st.setDamageValue(Math.max(0, st.getDamageValue() - (1 + (int) (p.power() / 10))));
                    }
                }
            }
            for (ItemEntity it : level.getEntitiesOfClass(ItemEntity.class, box)) it.setExtendedLifetime();
        } else if (p.centerSign() == SignType.VISION) {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
                e.addEffect(p.hidden() ? new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0) : new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0));
            }
        } else if (p.centerSign() == SignType.BILLOWING) {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
                e.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0));
                e.resetFallDistance();
            }
            level.sendParticles(Drawn.cloud(1f), o.x, o.y, o.z, 10, r * 0.4, 0.2, r * 0.4, 0);
        }
    }

    private final Map<Integer, Integer> stoneGaze = new HashMap<>();

    private static final int STONE_WINDUP = 13;
    private static final int STONE_WAVE_INTERVAL = 5;

    private double stoneFront, stoneReach;
    private StoneBranches stoneBranches;

    private void petrify(ServerLevel level) {
        SpellProgram p = program;
        Vec3 o = p.origin();
        if (stoneReach == 0) {
            if (ticksLeft <= 1) return;
            boolean blood = drawnInBlood(level);
            stoneReach = PetrificationSettings.radius(p, blood);
            onShipBlocks(() -> stoneBranches = new StoneBranches(program.origin(), program.normal(), frame, stoneReach,
                    PetrificationSettings.branches(blood), PetrificationSettings.branchLength(blood), id));
            ticksLeft = Math.max(ticksLeft, STONE_WINDUP + (int) Math.ceil(stoneReach) * STONE_WAVE_INTERVAL + stoneBranches.duration() + 22);
        }
        double reach = stoneReach;
        fxLength = (float) Math.max(1, stoneFront);
        var dust = new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.PETRIFIED.get().defaultBlockState());
        for (int i = 0; i < 4; i++) {
            double a = age * 0.25 + i * Math.PI / 2, d = Math.max(0.5, stoneFront) * ((age % 20) / 20.0);
            Vec3 at = o.add(ring(p, a).scale(d)).add(p.normal().scale(0.2 + (age % 20) * 0.05));
            level.sendParticles(dust, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0);
        }
        if (age == 1) level.playSound(null, o.x, o.y, o.z, SoundEvents.GRINDSTONE_USE, SoundSource.HOSTILE, 0.45f, 0.55f);
        if (age < STONE_WINDUP) return;

        if (stoneFront < reach && (age - STONE_WINDUP) % STONE_WAVE_INTERVAL == 0) {
            double from = stoneFront;
            stoneFront = Math.min(reach, stoneFront + 1);
            // on a ship it is the ship that turns to crystal
            onShipBlocks(() -> {
                spreadStone(level, program.origin(), from, stoneFront);
                if (stoneFront >= reach) spikes(level, program.origin(), reach);
            });
            level.playSound(null, o.x, o.y, o.z, SoundEvents.AMETHYST_CLUSTER_PLACE, SoundSource.HOSTILE,
                    from == 0 ? 1.15f : 0.6f, 0.55f + (float) (stoneFront / reach) * 0.38f);
        }
        // Some spears break out while the crystal front is still spreading.
        if (stoneFront >= reach - 1 && age % StoneBranches.PULSE == 0) {
            onShipBlocks(() -> stoneBranches.grow(
                    pos -> level.hasChunkAt(pos) && level.getBlockState(pos).is(ModBlocks.PETRIFIED.get()),
                    cell -> growStoneBranch(level, cell)));
        }
        double r = stoneFront + 0.5;
        boolean brimhatCast = caster != null && level.getEntity(caster) instanceof BrimhatEntity;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o).inflate(r), e -> e.isAlive() && !e.isSpectator())) {
            if (caster != null && e.getUUID().equals(caster)) continue;
            if (brimhatCast && e instanceof BrimhatEntity) continue;
            if (e.getBoundingBox().getCenter().distanceTo(o) > r) continue;
            int t = stoneGaze.merge(e.getId(), 1, Integer::sum);
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, Math.min(6, t / 3), false, false));
            e.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 20, 2, false, false));
            if (t % 4 == 0) level.sendParticles(dust, e.getX(), e.getY() + e.getBbHeight() * level.random.nextDouble(), e.getZ(), 3, 0.25, 0.1, 0.25, 0.02);
            if (t >= 20 && e instanceof com.fimkov.witchsatelier.entity.LabyrinthDragonEntity dragon) {
                // too large to stay stone: the crust holds it for a while and bursts
                dragon.stiffen();
                stoneGaze.remove(e.getId());
                continue;
            }
            if (t >= 20 && e instanceof Mob mob && !(e instanceof WitherBoss)
                    && !(e instanceof EnderDragon)) {
                if (StatueBlock.petrify(level, mob) && caster != null) {
                    Player who = level.getPlayerByUUID(caster);
                    if (who != null) MagicTrigger.fire(who, "petrify");
                }
                stoneGaze.remove(e.getId());
            }
        }
    }

    /** The space of the block at {@code pos} where it is seen (see {@link #seenAt}). */
    private AABB cellSeen(BlockPos pos) {
        return AABB.ofSize(seenAt(Vec3.atCenterOf(pos)), 1, 1, 1);
    }

    private boolean growStoneBranch(ServerLevel level, StoneBranches.Cell cell) {
        BlockPos pos = cell.pos();
        if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (state.is(ModBlocks.PETRIFIED.get()) || state.is(ModBlocks.PETRIFIED_CLUSTER.get())) return true;
        if (!PetrifiedBlock.takes(level, pos) || !mayChange(level, pos, false)) return false;
        if (state.isAir() && !level.getEntitiesOfClass(LivingEntity.class, cellSeen(pos).inflate(0.15), LivingEntity::isAlive).isEmpty()) return false;
        if (cell.tip() && state.isAir()) PetrifiedBlock.spike(level, pos, cell.facing());
        else if (!PetrifiedBlock.petrify(level, pos)) return false;
        Vec3 center = seenAt(Vec3.atCenterOf(pos));
        level.sendParticles(Drawn.star(), center.x, center.y, center.z, cell.tip() ? 6 : 2, 0.25, 0.25, 0.25, 0.025);
        if (cell.tip()) level.playSound(null, BlockPos.containing(center), SoundEvents.AMETHYST_CLUSTER_PLACE, SoundSource.HOSTILE, 0.65f, 1.28f);
        return true;
    }

    private void spreadStone(ServerLevel level, Vec3 o, double from, double to) {
        BlockPos c = BlockPos.containing(o);
        int r = (int) Math.ceil(to) + 1;
        BlockPos ground = plane != null ? BlockPos.containing(o.subtract(plane.normal().scale(0.3))) : null;
        Vec3 n = plane != null ? plane.normal() : null;
        double keep = program.radius() + 0.8;
        List<AABB> living = level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(seenAt(o), 0, 0, 0).inflate(to + 2), e -> e.isAlive() && !e.isSpectator())
                .stream().map(e -> e.getBoundingBox().inflate(0.3)).toList();
        int taken = 0;
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
            double d = Math.sqrt(pos.distToCenterSqr(o));
            if (d <= from || d > to || !level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) continue;
            if (ground != null) {
                Vec3 rel = Vec3.atCenterOf(pos).subtract(Vec3.atCenterOf(ground));
                double along = rel.dot(n);
                if (along > -0.5 && along < 2.5 && rel.subtract(n.scale(along)).length() <= keep) continue;
            }
            AABB cell = cellSeen(pos);
            if (level.getBlockState(pos).isAir() && living.stream().anyMatch(cell::intersects)) continue;
            if (!level.getBlockState(pos).isAir() && !mayChange(level, pos, false)) continue;
            if (PetrifiedBlock.petrify(level, pos) && taken++ % 7 == 0) {
                Vec3 at = seenAt(Vec3.atCenterOf(pos));
                level.sendParticles(Drawn.star(), at.x, at.y, at.z, 1, 0.4, 0.4, 0.4, 0.02);
            }
        }
    }

    private void spikes(ServerLevel level, Vec3 o, double reach) {
        BlockPos c = BlockPos.containing(o);
        int r = (int) Math.ceil(reach) + 1;
        var crystal = ModBlocks.PETRIFIED.get();
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
            double d = Math.sqrt(pos.distToCenterSqr(o));
            if (d < reach - 1.2 || d > reach || !level.hasChunkAt(pos) || !level.getBlockState(pos).is(crystal)
                    || level.random.nextFloat() > 0.075f) continue;
            Vec3 out = Vec3.atCenterOf(pos).subtract(o);
            Direction dir = Direction.getNearest(out.x, out.y, out.z);
            BlockPos tip = pos.relative(dir);
            if (level.hasChunkAt(tip) && !level.isOutsideBuildHeight(tip) && level.getBlockState(tip).isAir()
                    && mayChange(level, tip, false)) PetrifiedBlock.spike(level, tip, dir);
        }
    }

    private void aim(ServerLevel level) {
        if (age % 5 != 1) return;
        SpellProgram p = program;
        Vec3 o = p.origin();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o).inflate(24), e -> e.isAlive() && !e.isSpectator())) {
            if (caster != null && e.getUUID().equals(caster)) continue;
            Vec3 to = e.getBoundingBox().getCenter().subtract(o);
            if (to.normalize().dot(p.normal()) < 0.25) continue;
            double score = to.length() * (e instanceof Enemy ? 0.5 : 1);
            if (score < bestScore) { bestScore = score; best = e; }
        }
        if (best != null) program = p.withPose(p.origin(), p.normal(), best.getBoundingBox().getCenter().subtract(o).normalize());
    }

    /** The top of the ground straight under {@code o}, up to eight blocks down; {@code o} itself if there is none. */
    private static Vec3 groundUnder(ServerLevel level, Vec3 o) {
        BlockPos.MutableBlockPos q = BlockPos.containing(o).mutable();
        for (int i = 0; i < 8; i++, q.move(0, -1, 0)) {
            if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty()) return new Vec3(o.x, q.getY() + 1, o.z);
        }
        return o;
    }

    /** The point nearest {@code to} on the line from {@code a} to {@code b}. */
    private static Vec3 nearestOn(Vec3 a, Vec3 b, Vec3 to) {
        Vec3 line = b.subtract(a);
        double l = line.lengthSqr();
        return l < 1e-6 ? a : a.add(line.scale(Mth.clamp(to.subtract(a).dot(line) / l, 0, 1)));
    }

    private void mods(ServerLevel level) {
        SpellProgram p = program;
        if ((p.mods() & (SpellProgram.RIME | SpellProgram.MUD | SpellProgram.SANDSTORM)) != 0 && age % 10 == 0) reactions(level);
        Vec3 o = p.origin();
        double r = Math.max(2.5, p.radius() * 2.2);
        AABB area = new AABB(o, o).inflate(r);
        if (p.has(SpellProgram.WARD)) {
            for (Projectile pr : level.getEntitiesOfClass(Projectile.class, area.inflate(1))) {
                Vec3 rel = pr.position().subtract(o);
                if (rel.length() > r + 0.5 || pr.getDeltaMovement().dot(rel) >= 0) continue;
                if (caster != null && pr.getOwner() != null && pr.getOwner().getUUID().equals(caster)) continue;
                // Mirror Ward: what is shot at the ward flies back the way it came, faster, and now as the caster's own
                LivingEntity mirror = casterEntity(level);
                pr.setDeltaMovement(pr.getDeltaMovement().scale(-1.2));
                if (mirror != null) pr.setOwner(mirror);
                pr.hurtMarked = true;
                level.sendParticles(Drawn.star(), pr.getX(), pr.getY(), pr.getZ(), 4, 0.1, 0.1, 0.1, 0.05);
            }
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area, e -> e instanceof Enemy)) {
                Vec3 rel = e.position().subtract(o);
                if (rel.length() < r) push(e, new Vec3(rel.x, 0, rel.z).normalize().scale(0.3).add(0, 0.1, 0));
            }
            if (age % 4 == 0) {
                double a = level.random.nextDouble() * Math.PI * 2, b = Math.acos(level.random.nextDouble() * 2 - 1);
                Vec3 at = o.add(Math.sin(b) * Math.cos(a) * r, Math.abs(Math.cos(b)) * r, Math.sin(b) * Math.sin(a) * r);
                level.sendParticles(ElementLook.rune(p.element(), SignType.DIAMOND), at.x, at.y, at.z, 1, 0, 0, 0, 0);
            }
        }
        if (p.has(SpellProgram.MIST) && age % 5 == 0) {
            for (int i = 0; i < 6; i++) {
                double a = level.random.nextDouble() * Math.PI * 2, d = r * (0.6 + 0.4 * level.random.nextDouble());
                Vec3 at = o.add(ring(p, a).scale(d)).add(p.normal().scale(0.4 + level.random.nextDouble() * 1.4));
                level.sendParticles(Drawn.drop(), at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0);
                level.sendParticles(ParticleTypes.BUBBLE_POP, at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0);
            }
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area)) {
                if (e.isOnFire()) e.clearFire();
                e.setTicksFrozen(Math.max(0, e.getTicksFrozen() - 4));
            }
            if (age % 20 == 0) {
                BlockPos c = BlockPos.containing(o);
                int ri = (int) Math.ceil(r);
                for (BlockPos q : BlockPos.betweenClosed(c.offset(-ri, -2, -ri), c.offset(ri, 3, ri))) {
                    var st = level.getBlockState(q);
                    if (st.is(BlockTags.FIRE)) level.removeBlock(q, false);
                    else if (st.getBlock() instanceof FarmBlock && st.getValue(FarmBlock.MOISTURE) < 7)
                        level.setBlock(q, st.setValue(FarmBlock.MOISTURE, 7), 2);
                }
            }
        }
        if (p.has(SpellProgram.DRY) && age % 5 == 0) {
            BlockPos c = BlockPos.containing(o);
            int ri = (int) Math.ceil(r);
            for (BlockPos q : BlockPos.betweenClosed(c.offset(-ri, -ri, -ri), c.offset(ri, ri, ri))) {
                if (q.distToCenterSqr(o) > r * r) continue;
                if (TimedBlocks.extend(level, q, 20)) continue;
                if (!(level.getBlockState(q).getBlock() instanceof LiquidBlock) || !level.getFluidState(q).is(FluidTags.WATER)) continue;
                TimedBlocks.set(level, q, Blocks.AIR.defaultBlockState(), 20);
            }
            if (level.isRaining() && age % 10 == 0) {
                for (int i = 0; i < 8; i++) {
                    double a = level.random.nextDouble() * Math.PI * 2;
                    Vec3 at = o.add(Math.cos(a) * r, r * 0.8, Math.sin(a) * r);
                    level.sendParticles(Drawn.splash(), at.x, at.y, at.z, 2, 0.1, 0.05, 0.1, 0.02);
                }
            }
        }
        if (p.has(SpellProgram.REPEL)) {
            // Beast Repellent: a ball of light round the glyph that beasts and monsters will not enter, from above and
            // below as from the sides. It reaches down to the ground as well, so a small plate high on a wall still
            // keeps a camp clear below it. On a ship the ground is the ship's own deck.
            double reach = Math.max(6, r * 2);
            Vec3 under = o.add(p.normal().scale(0.5));
            Vec3 ground = shipToPlot == null ? groundUnder(level, under) : shipToWorld.apply(groundUnder(level, shipToPlot.apply(under)));
            AABB keep = new AABB(ground, o).inflate(reach);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, keep, e -> (e instanceof Animal
                    || e instanceof Enemy) && !(e instanceof TamableAnimal t && t.isTame()))) {
                Vec3 from = nearestOn(ground, o, e.getBoundingBox().getCenter());
                if (e.getBoundingBox().distanceToSqr(from) > reach * reach) continue;
                Vec3 flat = new Vec3(e.getX() - from.x, 0, e.getZ() - from.z);
                double d = flat.length();
                Vec3 out = d < 0.01 ? new Vec3(1, 0, 0) : flat.scale(1 / d);
                push(e, out.scale(0.3).add(0, 0.05, 0));
                if (e instanceof Mob m && m.getTarget() != null) m.setTarget(null);
                if (age % 8 == 0) level.sendParticles(Drawn.star(Sigil.LIGHT, 0.8f), e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ(), 3, 0.2, 0.2, 0.2, 0.02);
            }
            if (age % 3 == 0) {
                // the edge: motes of light drifting up from the ground all round, and over the ball above and below it,
                // so the safe place can be seen
                int n = (int) Math.ceil(reach * 2.5);
                for (int i = 0; i < n; i++) {
                    double a = level.random.nextDouble() * Math.PI * 2;
                    Vec3 at;
                    if (i % 2 == 0) {
                        at = ground.add(Math.cos(a) * reach, 0.1 + level.random.nextDouble() * 0.4, Math.sin(a) * reach);
                    } else {
                        double up = level.random.nextDouble() * 2 - 1, side = Math.sqrt(1 - up * up);
                        Vec3 out = new Vec3(Math.cos(a) * side * reach, up * reach, Math.sin(a) * side * reach);
                        at = (up > 0 ? o : ground).add(out);
                        // no use lighting the inside of the ground: what would be in it goes to the other half
                        if (!level.getBlockState(BlockPos.containing(at)).isAir()) at = (up > 0 ? ground : o).add(out.x, -out.y, out.z);
                    }
                    look(level, Drawn.star(Sigil.LIGHT, 1.1f), at.x, at.y, at.z, 0, 0, 1, 0, 0.04);
                }
            }
        }
        if (p.has(SpellProgram.BIND) && age % 10 == 0) {
            LivingEntity by = casterEntity(level);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area)) {
                if (caster != null && e.getUUID().equals(caster)) continue;
                if (SpellHits.spared(e, by)) continue;
                // Sand Cage: the ground takes it to the waist; it can hardly move, and the sand presses
                if (p.element() == Sigil.EARTH) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 6, false, false));
                    if (e.getDeltaMovement().y > 0) e.setDeltaMovement(e.getDeltaMovement().multiply(1, 0, 1));
                    if (age % 20 == 0) SpellHits.hurt(level, e, by, net.minecraft.world.damagesource.DamageTypes.IN_WALL, 1f);
                    level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
                            e.getX(), e.getY() + 0.1, e.getZ(), 6, 0.3, 0.05, 0.3, 0.02);
                }
                if (by instanceof Mob && e.getType() == by.getType()) continue;
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 4, false, false));
                e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 1, false, false));
                if (by instanceof com.fimkov.witchsatelier.entity.KnightMoralisEntity && e instanceof Player held)
                    com.fimkov.witchsatelier.entity.KnightBinding.hold(held, 30);
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3 + age * 0.1;
                    level.sendParticles(ElementLook.trail(p.element()), e.getX() + Math.cos(a) * 0.5, e.getY() + 0.2 + i * 0.25, e.getZ() + Math.sin(a) * 0.5, 1, 0, 0, 0, 0);
                }
            }
        }
        if (p.has(SpellProgram.PUPPET)) {
            for (Mob m : level.getEntitiesOfClass(Mob.class, area)) {
                m.setTarget(null);
                m.getNavigation().stop();
                m.setYRot(m.getYRot() + 18);
                m.setYBodyRot(m.getYRot());
                m.setYHeadRot(m.getYRot());
                if (m.onGround() && age % 12 == 0) m.setDeltaMovement(m.getDeltaMovement().add(0, 0.35, 0));
                if (age % 6 == 0) level.sendParticles(ParticleTypes.NOTE, m.getX(), m.getY() + m.getBbHeight() + 0.4, m.getZ(), 1, 0.2, 0, 0.2, 1);
            }
        }
        if (p.has(SpellProgram.GATHER) && cloud == null) {
            double reach = r * 2;
            LivingEntity self = handheld ? casterEntity(level) : null;
            // gathered from the hand, loose things come to the caster's feet, where they can be picked up
            Vec3 into = self != null ? self.position().add(0, 0.2, 0) : o.add(p.normal().scale(0.6));
            for (Entity e : level.getEntities((Entity) null, new AABB(o, o).inflate(reach),
                    e -> e instanceof ItemEntity || e instanceof ExperienceOrb)) {
                Vec3 to = into.subtract(e.position());
                if (to.length() < 0.4) { e.setDeltaMovement(e.getDeltaMovement().scale(0.5)); continue; }
                e.setDeltaMovement(e.getDeltaMovement().scale(0.8).add(to.normalize().scale(0.12)));
                e.hurtMarked = true;
            }
            if (p.element() == Sigil.WATER && age % 40 == 0) {
                BlockPos at = BlockPos.containing(into);
                if (level.getBlockState(at).isAir() && p.normal().y > 0.5) TimedBlocksBridge.water(level, at);
            }
        }
    }

    /** A lasting beam's sounds. Its particles are the clients' (see {@link #beam}). */
    private void flourish(ServerLevel level, Vec3 from) {
        SpellProgram p = program;
        var rnd = level.random;
        switch (p.element()) {
            case FIRE -> {
                if (age % 25 == 1) level.playSound(null, from.x, from.y, from.z, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.5f, 0.6f);
                if (age % 12 == 0) level.playSound(null, from.x, from.y, from.z, SoundEvents.FIRE_AMBIENT, SoundSource.PLAYERS, 0.9f, 0.8f + rnd.nextFloat() * 0.3f);
            }
            case WIND, WIND_UNDERFOOT, AERIFORMS -> {
                if (age % 20 == 1) level.playSound(null, from.x, from.y, from.z, SoundEvents.BREEZE_IDLE_AIR, SoundSource.PLAYERS, 0.8f, 1.2f);
            }
            case EARTH -> {
                if (age % 15 == 1) level.playSound(null, from.x, from.y, from.z, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 0.7f, 0.6f);
            }
            case LIGHT, CRYSTAL -> {
                if (age % 30 == 1) level.playSound(null, from.x, from.y, from.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.6f, 1.5f);
            }
            default -> {}
        }
    }

    private void steam(ServerLevel level) {
        SpellProgram p = program;
        double len = Math.max(2, fxLength);
        Vec3 dir = p.form() == Form.BEAM ? p.direction() : p.normal();
        for (int i = 0; i < 6; i++) {
            Vec3 at = p.origin().add(dir.scale(level.random.nextDouble() * len));
            level.sendParticles(ElementLook.steam(), at.x, at.y, at.z, 1, 0.4, 0.4, 0.4, 0.03);
        }
        if (age % 15 == 0) level.playSound(null, p.origin().x, p.origin().y, p.origin().z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6f, 0.7f);
        if (age % 10 == 0) {
            for (Entity e : entitiesAlong(level, p.origin(), dir, len, Math.max(1.2, p.radius()))) {
                if (e instanceof LivingEntity le && !le.fireImmune()) SpellHits.hurt(level, le, casterEntity(level), net.minecraft.world.damagesource.DamageTypes.HOT_FLOOR, (float) (1 + p.power() * 0.04));
                e.clearFire();
            }
        }
    }

    private void waterJet(ServerLevel level) {
        SpellProgram p = program;
        double len = Math.min(4 + p.power() * 0.4 + p.radius() * 3, 44) * (p.focused() ? 1.4 : 1);
        double width = Math.min(0.2 + p.radius() * 0.4, 4.5) * (p.focused() ? 0.6 : 1) * (p.spread() ? 1.8 : 1);
        Vec3 from = p.origin().add(p.normal().scale(0.1));
        Vec3 dir = p.direction();
        BlockHitResult hit = level.clip(new ClipContext(from, from.add(dir.scale(len)), ClipContext.Block.COLLIDER, ClipContext.Fluid.SOURCE_ONLY, CollisionContext.empty()));
        boolean hitBlock = hit.getType() == HitResult.Type.BLOCK;
        if (hitBlock) len = Math.min(len, com.fimkov.witchsatelier.compat.Ships.hitPoint(level, hit, from, from.add(dir.scale(len))).distanceTo(from));
        fxLength = (float) len;
        fxWidth = (float) width;

        double speed = Math.min(0.75 + len * 0.045, 1.8);
        int drops = (int) Math.min(30, 6 + width * 8);
        for (int i = 0; i < drops; i++) {
            Vec3 v = dir.scale(speed * (0.85 + level.random.nextDouble() * 0.3))
                    .add(level.random.nextGaussian() * 0.04 * width, level.random.nextGaussian() * 0.04 * width + 0.02 * len / 10, level.random.nextGaussian() * 0.04 * width);
            Vec3 at = from.add(ring(p, level.random.nextDouble() * Math.PI * 2).scale(level.random.nextDouble() * width * 0.3));
            level.sendParticles(ElementLook.droplet(), at.x, at.y, at.z, 0, v.x, v.y, v.z, 1);
        }
        if (age % 2 == 0) {
            Vec3 at = from.add(dir.scale(len * level.random.nextDouble()));
            level.sendParticles(ElementLook.spray(), at.x, at.y, at.z, 1, width * 0.2, width * 0.2, width * 0.2, 0.01);
        }
        if (age == 1 || age % 30 == 0) level.playSound(null, from.x, from.y, from.z, ModSounds.WATER_RUSH.get(), SoundSource.PLAYERS, 0.8f, 0.9f + level.random.nextFloat() * 0.2f);

        if (hitBlock) {
            Vec3 h = com.fimkov.witchsatelier.compat.Ships.hitPoint(level, hit, from, from.add(dir.scale(len + 1)));
            Vec3 n = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
            for (int i = 0; i < 5; i++) {
                Vec3 v = n.scale(0.15 + level.random.nextDouble() * 0.15).add(level.random.nextGaussian() * 0.15, 0.12 + level.random.nextDouble() * 0.15, level.random.nextGaussian() * 0.15);
                level.sendParticles(ElementLook.droplet(), h.x, h.y, h.z, 0, v.x, v.y, v.z, 1);
            }
            level.sendParticles(ElementLook.spray(), h.x, h.y, h.z, 2, 0.2, 0.2, 0.2, 0.02);
            level.sendParticles(Drawn.splash(), h.x, h.y, h.z, 4, 0.25, 0.1, 0.25, 0.1);
            if (age % 8 == 0) level.playSound(null, h.x, h.y, h.z, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.35f, 1.2f + level.random.nextFloat() * 0.3f);
            if (age % 10 == 1) soak(level, hit.getBlockPos(), hit.getBlockPos().relative(hit.getDirection()), h);
        }

        double strength = Math.min(0.12 + p.power() * 0.012, 0.9) * (p.has(SpellProgram.RIME) ? 0.5 : 1);
        LivingEntity by = casterEntity(level);
        for (Entity e : entitiesAlong(level, from, dir, len, width + 0.3)) {
            if (handheld && by != null && carries(e, by)) continue;
            push(e, dir.scale(strength).add(0, strength * 0.15, 0));
            e.clearFire();
            // Watershot: the jet soaks what it strikes and beats on it
            if (!p.gentle() && age % 10 == 0) SpellHits.soak(level, e, by, 80);
            if (!p.gentle() && age % 20 == 0 && e instanceof LivingEntity le) SpellHits.magic(level, le, by, (float) (1 + p.power() * 0.02));
            if (e instanceof LivingEntity le && le.isSensitiveToWater() && age % 10 == 0) SpellHits.hurt(level, le, casterEntity(level), net.minecraft.world.damagesource.DamageTypes.DROWN, (float) (1 + p.power() * 0.06));
            if (age % 4 == 0) level.sendParticles(Drawn.splash(), e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ(), 6, 0.3, 0.3, 0.3, 0.1);
        }
    }

    private void soak(ServerLevel level, BlockPos hit, BlockPos front, Vec3 at) {
        douse(level, hit, front);
        BlockState st = level.getBlockState(hit);
        if (st.is(Blocks.CAULDRON)) {
            level.setBlock(hit, Blocks.WATER_CAULDRON.defaultBlockState(), 3);
        } else if (st.is(Blocks.WATER_CAULDRON) && st.getValue(LayeredCauldronBlock.LEVEL) < 3 && age % 20 == 1) {
            level.setBlock(hit, st.cycle(LayeredCauldronBlock.LEVEL), 3);
        } else if (st.getFluidState().is(FluidTags.LAVA)) {
            level.setBlock(hit, st.getFluidState().isSource() ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState(), 3);
            level.playSound(null, hit, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1f, 1f);
        }
        BlockState f = level.getBlockState(front);
        if (f.getBlock() instanceof TorchBlock || f.is(Blocks.REDSTONE_WIRE) || f.is(BlockTags.SMALL_FLOWERS)) {
            level.destroyBlock(front, true);
        }
        GlyphService.washArea(level, at, 0.8, strokes);
    }

    /**
     * Whether this is a Tidal Ring that floods: Spilling Water mended by a band of Repetition, drawn on a block that stays
     * put, while the server lets the flood reach anywhere ({@link Flood#radius}).
     */
    private boolean floods() {
        return mending && plane != null && !handheld && !worn && !moving && Flood.radius() > 0;
    }

    /**
     * Tidal Ring: water wells up out of the ring without a break and pours out as real water, filling the ground round it
     * lowest first, out to {@link Flood#radius} and at most {@link Flood#cap} sources. It keeps pouring for as long as the
     * glyph is whole, filling again what is taken away; rubbed out, it stops, and the water it poured stays.
     */
    private void flood(ServerLevel level) {
        SpellProgram p = program;
        Vec3 o = p.origin(), n = p.normal();
        if (flood == null) flood = new Flood(BlockPos.containing(o.add(n.scale(0.5))), Flood.radius(), Flood.cap());
        fxLength = (float) Math.max(p.radius(), flood.reach());
        // the welling: a steady spring of drops out of the ring, never a pulse
        for (int i = 0; i < 5; i++) {
            Vec3 at = o.add(ring(p, level.random.nextDouble() * Math.PI * 2).scale(level.random.nextDouble() * p.radius() * 0.6));
            Vec3 v = n.scale(0.22 + level.random.nextDouble() * 0.18).add(level.random.nextGaussian() * 0.06, 0, level.random.nextGaussian() * 0.06);
            level.sendParticles(ElementLook.droplet(), at.x, at.y + 0.1, at.z, 0, v.x, v.y, v.z, 1);
        }
        if (age % 2 == 0) level.sendParticles(ElementLook.spray(), o.x, o.y + 0.4, o.z, 2, p.radius() * 0.3, 0.15, p.radius() * 0.3, 0.01);
        if (age == 1 || age % 40 == 0) level.playSound(null, o.x, o.y, o.z, ModSounds.WATER_RUSH.get(), SoundSource.BLOCKS, 0.7f, 0.8f + level.random.nextFloat() * 0.1f);
        if (age % 40 == 0) flood.refill(level);
        List<BlockPos> poured = flood.pour(level, at -> mayChange(level, at, false), Flood.PER_TICK);
        for (BlockPos at : poured) {
            level.sendParticles(Drawn.splash(), at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5, 2, 0.3, 0.05, 0.3, 0.05);
        }
        if (!poured.isEmpty() && age % 6 == 0) {
            BlockPos at = poured.get(poured.size() - 1);
            level.playSound(null, at, SoundEvents.WATER_AMBIENT, SoundSource.BLOCKS, 0.5f, 1f);
        }
    }

    /** How many water sources this spell's flood holds (for tests); 0 when it is no flood. */
    public int flooded() {
        return flood == null ? 0 : flood.size();
    }

    private void waterWave(ServerLevel level) {
        SpellProgram p = program;
        double r = 1.5 + p.radius() * 1.4 + p.power() * 0.06;
        fxLength = (float) r;
        Vec3 o = p.origin();
        Vec3 n = p.normal();
        boolean floor = n.y > 0.7;
        int period = (int) Math.max(30, r / 0.3 + 12);
        int phase = (age - 1) % period;

        for (int i = 0; i < 4; i++) {
            Vec3 v = n.scale(0.2 + level.random.nextDouble() * 0.2).add(level.random.nextGaussian() * 0.08, 0, level.random.nextGaussian() * 0.08);
            level.sendParticles(ElementLook.droplet(), o.x, o.y + 0.1, o.z, 0, v.x, v.y, v.z, 1);
        }
        if (!floor) {
            BlockPos front = BlockPos.containing(o.add(n.scale(1.5)));
            if (age % 10 == 1 && level.getBlockState(front).isAir()) {
                level.setBlock(front, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1), 3);
            }
            for (int i = 0; i < 6; i++) {
                Vec3 v = n.scale(0.25).add(level.random.nextGaussian() * 0.05, -0.05, level.random.nextGaussian() * 0.05);
                Vec3 at = o.add(ring(p, level.random.nextDouble() * Math.PI * 2).scale(level.random.nextDouble() * p.radius() * 0.5));
                level.sendParticles(ElementLook.droplet(), at.x, at.y, at.z, 0, v.x, v.y, v.z, 1);
            }
            if (age % 20 == 0) level.playSound(null, o.x, o.y, o.z, SoundEvents.WATER_AMBIENT, SoundSource.BLOCKS, 0.8f, 1f);
        } else {
            double front = phase * 0.3;
            if (phase == 0) {
                level.playSound(null, o.x, o.y, o.z, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.9f, 0.8f);
                level.playSound(null, o.x, o.y, o.z, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.8f, 0.6f);
            }
            if (front <= r) {
                int steps = (int) Math.max(8, Math.ceil(front * Math.PI * 2 / 0.9));
                for (int k = 0; k < steps; k++) {
                    double a = (k + level.random.nextDouble() * 0.5) * Math.PI * 2 / steps;
                    Vec3 at = o.add(ring(p, a).scale(front));
                    level.sendParticles(ElementLook.spray(), at.x, at.y + 0.2, at.z, 1, 0.15, 0.1, 0.15, 0.01);
                    Vec3 v = ring(p, a).scale(0.12).add(0, 0.18 + level.random.nextDouble() * 0.1, 0);
                    level.sendParticles(ElementLook.droplet(), at.x, at.y + 0.1, at.z, 0, v.x, v.y, v.z, 1);

                    if (phase % 2 == 0 && front > p.radius() + 0.6 && allowed(at)) {
                        BlockPos bp = BlockPos.containing(at.x, o.y + 0.2, at.z);
                        if (level.getBlockState(bp).isAir() && level.getBlockState(bp.below()).isFaceSturdy(level, bp.below(), Direction.UP)) {
                            int lvl = Math.min(6, 2 + (int) (front / r * 4));
                            level.setBlock(bp, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, lvl), 3);
                        }
                    }
                }
                for (Entity e : level.getEntities((Entity) null, new AABB(o, o).inflate(front + 1, 2, front + 1), Entity::isAlive)) {
                    Vec3 rel = e.position().subtract(o);
                    double d = Math.hypot(rel.x, rel.z);
                    if (d < front - 1 || d > front + 0.6 || d < 0.3) continue;
                    double force = 0.3 + Math.min(p.power() * 0.01, 0.4);
                    push(e, new Vec3(rel.x / d * force, 0.18, rel.z / d * force));
                    e.clearFire();
                    if (e instanceof LivingEntity le && le.isSensitiveToWater()) SpellHits.hurt(level, le, casterEntity(level), net.minecraft.world.damagesource.DamageTypes.DROWN, (float) (1 + p.power() * 0.05));
                }
            }
        }
        if (age % 20 == 0) {
            GlyphService.washArea(level, o, r, strokes);
            BlockPos center = BlockPos.containing(o);
            for (BlockPos bp : BlockPos.betweenClosed(center.offset(-(int) r, -1, -(int) r), center.offset((int) r, 1, (int) r))) {
                if (bp.distToCenterSqr(o) <= r * r) douse(level, bp.immutable(), bp.immutable());
            }
        }
    }

    /**
     * Counts this tick's flight towards the wearer's habit of the wind: only while aloft and flying by the shoes
     * themselves (not riding, swimming or flying as in creative), and never a jump no flight makes.
     */
    private double trackHabit(ServerPlayer sp) {
        Vec3 now = sp.position();
        boolean aloft = !sp.onGround() && !sp.isPassenger() && !sp.isInWater() && !sp.getAbilities().flying && !sp.isSpectator();
        double habit;
        if (aloft && soaredFrom != null && sp.level().dimension() == soaredIn) habit = WindHabit.soared(sp, now.distanceTo(soaredFrom));
        else habit = WindHabit.of(sp);
        soaredFrom = aloft ? now : null;
        soaredIn = sp.level().dimension();
        return habit;
    }

    private boolean wornRun(ServerLevel level) {
        Player w = caster == null ? null : level.getPlayerByUUID(caster);
        if (w == null) return false;
        SpellProgram p = program;
        Vec3 feet = w.position();
        Vec3 look = w.getLookAngle();
        Vec3 v = w.getDeltaMovement();
        ParticleOptions part = ElementLook.particle(p.element());
        switch (p.form()) {
            case LIFT -> {
                if (w.isInWater()) return true;
                if (w instanceof ServerPlayer sp) Airborne.hold(sp);
                if (p.inverted()) {
                    if (v.y < -0.12) w.setDeltaMovement(v.x, v.y * 0.6 - 0.02, v.z);
                    w.addEffect(new MobEffectInstance(MobEffects.JUMP, 10, 0, false, false));
                    w.hurtMarked = true;
                } else {
                    // Flight wears the glyph on the soles, never the shoes.
                    int wearInterval = ServerConfig.get(ServerConfig.SOLE_WEAR_SECONDS) * 20;
                    if (wearInterval > 0 && age > 0 && age % wearInterval == 0)
                        com.fimkov.witchsatelier.item.attire.SoleWear.wear(w.getItemBySlot(EquipmentSlot.FEET));
                }
                w.resetFallDistance();
                if (age % 2 == 0) level.sendParticles(part, feet.x, feet.y, feet.z, 2, 0.15, 0.02, 0.15, 0.01);

                double habit = 0;
                if (w instanceof ServerPlayer sp) habit = p.inverted() ? WindHabit.of(sp) : trackHabit(sp);
                fxLength = (float) (SoaringSpeed.blocksPerTick(soleNeatness, habit) * ServerConfig.get(ServerConfig.LIFT_SPEED));
                // The worn lift effect uses its width field for heel thrust. Its cloud has a fixed size.
                fxWidth = (float) (Math.max(0, soleThrust) * ServerConfig.get(ServerConfig.HEEL_THRUST));
                return true;
            }
            case BEAM -> {
                double thrust = 0.05 + Math.min(p.power() * 0.004, 0.12);
                w.setDeltaMovement(v.add(look.scale(thrust)).add(0, 0.04, 0));
                w.resetFallDistance();
                w.hurtMarked = true;
                Vec3 back = look.scale(-1);
                for (int i = 0; i < 3; i++) {
                    level.sendParticles(part, feet.x, feet.y + 0.1, feet.z, 0, back.x + level.random.nextGaussian() * 0.1,
                            back.y - 0.3, back.z + level.random.nextGaussian() * 0.1, 0.4);
                }
                if (p.element() == Sigil.FIRE && !p.gentle()) {
                    for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(feet, feet.add(back.scale(3))).inflate(0.6), e -> e != w)) SpellHits.ignite(e, w, 3);
                }
                if (age % 6 == 0) level.playSound(null, feet.x, feet.y, feet.z, p.element() == Sigil.FIRE ? SoundEvents.FIRECHARGE_USE : SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),
                        SoundSource.PLAYERS, 0.25f, 1.4f);
                fxLength = 0;
                fxWidth = 0.4f;
                return true;
            }
            case BOLTS -> {
                if ((age - 1) % 4 == 0) {
                    double force = 0.8 + Math.min(p.power() * 0.03, 1.2);
                    w.setDeltaMovement(look.scale(force).add(0, 0.15, 0));
                    w.resetFallDistance();
                    w.hurtMarked = true;
                    level.sendParticles(part, feet.x, feet.y + 0.3, feet.z, 14, 0.25, 0.25, 0.25, 0.05);
                    level.playSound(null, feet.x, feet.y, feet.z, SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.6f, 1.3f);
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private void birds(ServerLevel level) {
        SpellProgram p = program;
        int alive = birds.size();

        boolean launch = age == 1 || (age % 50 == 0 && alive < 3 * p.birds());
        if (launch) {
            for (int i = 0; i < (age == 1 ? p.birds() : 1); i++) {
                Vec3 dir = p.direction().add(level.random.nextGaussian() * 0.12, level.random.nextGaussian() * 0.12, level.random.nextGaussian() * 0.12).normalize();
                birds.add(new Bird(birdSerial++, p.origin().add(p.normal().scale(0.3)), dir.scale(0.55), 120 + (int) (p.power() * 2)));
            }
            level.playSound(null, p.origin().x, p.origin().y, p.origin().z, ModSounds.BIRD_CALL.get(), SoundSource.PLAYERS, 1f, 0.9f + level.random.nextFloat() * 0.2f);
        }
        for (var it = birds.iterator(); it.hasNext(); ) {
            Bird b = it.next();
            b.age++;
            if (b.age < 34) {
                b.vel = b.vel.scale(0.985);
            } else {
                if (b.home == null) b.home = b.pos;
                double t = (b.age - 34) * 0.07 + b.index;
                Vec3 target = b.home.add(Math.cos(t) * 3.2, Math.sin(t * 0.5) * 0.6, Math.sin(t) * 3.2);
                b.vel = b.vel.scale(0.8).add(target.subtract(b.pos).scale(0.06));
            }
            b.pos = b.pos.add(b.vel);
            // Bird of Light: hostile creatures forget their quarry and chase the first bird while it flies
            if (p.element() == Sigil.LIGHT && !p.gentle() && b.age % 10 == 0 && b == birds.get(0)) decoy(level, b.pos);
            level.sendParticles(ElementLook.trail(p.element()), b.pos.x, b.pos.y, b.pos.z, 1, 0.08, 0.08, 0.08, 0.01);
            if (b.age % 3 == 0) level.sendParticles(ElementLook.particle(p.element()), b.pos.x, b.pos.y, b.pos.z, 1, 0.15, 0.15, 0.15, 0.0);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(b.pos, b.pos).inflate(0.8))) {
                if (p.element() == Sigil.FIRE) SpellHits.ignite(e, casterEntity(level), 3);
                else if (p.element() == Sigil.LIGHT || p.element() == Sigil.CRYSTAL) e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0));
                else if (p.element() == Sigil.WATER) e.clearFire();
            }
            if (b.age >= b.life) {
                level.sendParticles(ElementLook.rune(p.element(), p.centerSign()), b.pos.x, b.pos.y, b.pos.z, 12, 0.3, 0.3, 0.3, 0.02);
                it.remove();
            }
        }
        if (p.form() == Form.BIRD && birds.isEmpty() && age > 1) ticksLeft = Math.min(ticksLeft, 2);
    }

    /** The longest line a spell looks along for creatures; anything longer is a bad aim, not a reach. */
    static final double MAX_REACH = 128;

    List<Entity> entitiesAlong(ServerLevel level, Vec3 from, Vec3 dir, double len, double width) {
        // a broken aim or reach must not ask the level for every creature in millions of blocks (issue #9)
        if (!Double.isFinite(len) || !Double.isFinite(width) || !Double.isFinite(dir.lengthSqr()) || dir.lengthSqr() < 1e-8) return List.of();
        dir = dir.normalize();
        len = Math.min(Math.max(0, len), MAX_REACH);
        width = Math.min(Math.max(0, width), 16);
        Vec3 to = from.add(dir.scale(len));
        List<Entity> out = new ArrayList<>();
        for (Entity e : level.getEntities((Entity) null, new AABB(from, to).inflate(width + 1), Entity::isAlive)) {
            Vec3 c = e.getBoundingBox().getCenter();
            double t = c.subtract(from).dot(dir);
            if (t < -0.5 || t > len + 0.5) continue;
            double dist = c.subtract(from.add(dir.scale(t))).length();
            if (dist <= width + e.getBbWidth() / 2) out.add(e);
        }
        return out;
    }

    static void push(Entity e, Vec3 v) {
        v = SpellHits.shove(e, v);
        if (v == Vec3.ZERO) return;
        e.setDeltaMovement(e.getDeltaMovement().add(v));
        e.hurtMarked = true;
    }

    private static void swirl(Entity e, Vec3 center, Vec3 axis, double amount) {
        Vec3 rel = e.position().subtract(center);
        Vec3 tangent = axis.cross(rel);
        if (tangent.lengthSqr() < 1e-6) return;
        push(e, tangent.normalize().scale(amount));
    }

    private Vec3 ring(SpellProgram p, double a) {
        return frame.planeVector(Math.cos(a), Math.sin(a));
    }

    private void placeTemp(ServerLevel level, BlockPos at, BlockState state) {
        placeTempAt(level, plotPos(at), state);
    }

    /** As {@link #placeTemp}, at a position where the block is kept (on a ship, the ship's own). */
    private void placeTempAt(ServerLevel level, BlockPos pos, BlockState state) {
        if (stopped || moving) return;
        BlockState current = level.getBlockState(pos);

        if (!current.isAir() && !(current.canBeReplaced() && current.getFluidState().isEmpty())) return;
        if (current == state || temps.size() >= MAX_TEMPS) return;
        if (!tempAt.add(pos.immutable())) {
            level.setBlock(pos, state, 3);
            temps.removeIf(t -> t.pos().equals(pos));
            temps.add(new TempBlock(pos.immutable(), state));
            TimedBlocks.release(level, pos);
            TimedBlocks.hold(level, pos, state, Blocks.AIR.defaultBlockState());
            return;
        }
        level.setBlock(pos, state, 3);
        temps.add(new TempBlock(pos.immutable(), state));
        // saved with the level, so a crash does not leave it standing (stop() takes it away as air too)
        TimedBlocks.hold(level, pos, state, Blocks.AIR.defaultBlockState());
    }

    /**
     * Earthen Wall: a round wall rises out of the ground layer by layer, two or three blocks high with an uneven top,
     * of the ground it stands on (a built stone floor gives cobblestone, a few stones of it mossy; other ground, dirt).
     */
    private void earthWall(ServerLevel level, Vec3 o, double r, int step) {
        if (plane == null || program.normal().y < 0.5 || step < 1) return;
        BlockPos below = BlockPos.containing(o.subtract(0, 0.5, 0));
        BlockState ground = level.getBlockState(plotPos(below));
        boolean stone = ground.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE);
        BlockState mat = Earthworks.conjured(ground, (stone ? Blocks.COBBLESTONE : Blocks.COARSE_DIRT).defaultBlockState());
        int full = Math.min(3, 2 + (int) (program.power() / 12));
        if (step > full) return;
        double wr = Math.max(2, r * 0.8);
        int span = (int) Math.ceil(wr) + 1;
        BlockPos c = BlockPos.containing(o.x, o.y + 0.5, o.z);
        boolean placed = false;
        for (int dx = -span; dx <= span; dx++) for (int dz = -span; dz <= span; dz++) {
            double dist = Math.sqrt((dx + 0.5 + c.getX() - o.x) * (dx + 0.5 + c.getX() - o.x) + (dz + 0.5 + c.getZ() - o.z) * (dz + 0.5 + c.getZ() - o.z));
            if (Math.abs(dist - wr) > 0.62) continue;
            BlockPos col = c.offset(dx, 0, dz);
            if (!allowed(Vec3.atCenterOf(col))) continue;
            // an uneven top: about a third of the columns stop a block short
            long seed = col.asLong() * 0x9E3779B97F4A7C15L + id;
            int height = full - (Math.floorMod(seed >> 17, 3) == 0 ? 1 : 0);
            if (step > height) continue;
            BlockPos at = col.above(step - 1);
            if (step > 1 && temps.stream().noneMatch(t -> t.pos().equals(plotPos(at.below())))) continue;
            BlockState block = mat;
            if (mat.is(Blocks.COBBLESTONE) && Math.floorMod(seed >> 7 ^ step, 5) == 0) block = Blocks.MOSSY_COBBLESTONE.defaultBlockState();
            else if (mat.is(Blocks.COARSE_DIRT) && Math.floorMod(seed >> 7 ^ step, 4) == 0) block = Blocks.ROOTED_DIRT.defaultBlockState();
            placeTemp(level, at, block);
            placed = true;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, block), at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5, 6, 0.35, 0.15, 0.35, 0.12);
            if (step == 1) level.sendParticles(ParticleTypes.POOF, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 1, 0.3, 0.05, 0.3, 0.01);
        }
        if (placed) {
            level.playSound(null, o.x, o.y, o.z, stone ? SoundEvents.STONE_PLACE : SoundEvents.ROOTED_DIRT_PLACE, SoundSource.BLOCKS, 1.0f, 0.55f + 0.12f * step);
            if (step == 1) level.playSound(null, o.x, o.y, o.z, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.BLOCKS, 0.9f, 0.6f);
        }
    }

    private void earthRise(ServerLevel level) {
        SpellProgram p = program;
        int h = (int) Math.min(16, 2 + p.power() * 0.15 + p.radius());
        int step = age / 8;
        fxLength = step;
        fxWidth = (float) p.radius();
        if (age % 8 != 0 || step > h) return;
        BlockPos below = BlockPos.containing(p.origin().subtract(0, 0.5, 0));
        BlockState mat = Earthworks.conjured(level.getBlockState(plotPos(below)), Blocks.PACKED_MUD.defaultBlockState());
        int rr = (int) Math.max(0, Math.min(2, Math.round(p.radius() * 0.6)));
        BlockPos c = BlockPos.containing(p.origin().add(0, 0.5, 0)).above(step - 1);
        for (int dx = -rr; dx <= rr; dx++) for (int dz = -rr; dz <= rr; dz++) {
            if (dx * dx + dz * dz > rr * rr + rr) continue;
            BlockPos at = c.offset(dx, 0, dz);

            for (Entity e : level.getEntities((Entity) null, new AABB(at), Entity::isAlive)) {
                e.teleportTo(e.getX(), at.getY() + 1.01, e.getZ());
                e.resetFallDistance();
            }
            placeTemp(level, at, mat);
        }
        level.playSound(null, c, SoundEvents.ROOTED_DIRT_PLACE, SoundSource.BLOCKS, 0.8f, 0.7f);
    }

    private void raisePillar(ServerLevel level, Vec3 from, Vec3 dir, double height) {
        if (plane == null) return;
        BlockPos base = plane.blockAt(plane.toUV(from).x(), plane.toUV(from).y());
        BlockState mat = Earthworks.conjured(level.getBlockState(plotPos(base)), Blocks.DIRT.defaultBlockState());
        for (int i = 1; i <= (int) height; i++) {
            BlockPos at = BlockPos.containing(from.add(dir.scale(i - 0.5)));
            if (!level.getBlockState(at).canBeReplaced()) break;
            placeTemp(level, at, mat);
        }
    }

    private final java.util.Map<UUID, Integer> cooking = new java.util.HashMap<>();
    private Vec3 lamp;
    private Vec3 lampKept;
    /** The cell a hanging lamp lights, where it is kept (on a ship, the ship's own). */
    private BlockPos lampLight;

    /** Moves the light of a hanging lamp to {@code where} (in the world), leaving none behind. */
    private void lampLight(ServerLevel level, Vec3 where, int bright) {
        BlockPos at = BlockPos.containing(where);
        // the point itself is mapped, not its cell: a turning ship would have it hop between two of its own
        BlockPos cell = shipToPlot == null ? at : BlockPos.containing(shipToPlot.apply(where));
        if (!cell.equals(lampLight)) {
            clearTemp(level, lampLight);
            lampLight = cell;
        }
        placeTempAt(level, cell, light(bright));
        lightRoundShip(level, at, bright);
    }

    /**
     * A light on a ship is a block of the ship's and lights only the ship. The world it passes through is lit by
     * another, in the cell the lamp is in now: timed, so a ship that sails off or is unloaded leaves none for long.
     */
    private void lightRoundShip(ServerLevel level, BlockPos at, int bright) {
        if (shipToPlot == null) return;
        if (at.equals(movingLight) && TimedBlocks.extend(level, at, MOVING_LIGHT_TICKS)) return;
        dropMovingLight(level);
        if (!level.getBlockState(at).isAir()) return;
        TimedBlocks.set(level, at, light(bright), MOVING_LIGHT_TICKS);
        movingLight = at.immutable();
    }

    private UUID caged;

    private boolean regional() {
        return (program.mods() & (SpellProgram.REGION_IN | SpellProgram.REGION_OUT | SpellProgram.REGION_SIDE)) != 0;
    }

    boolean allowed(Vec3 at) {
        int m = program.mods();
        if ((m & (SpellProgram.REGION_IN | SpellProgram.REGION_OUT | SpellProgram.REGION_SIDE)) == 0) return true;
        Vec3 n = program.normal();
        Vec3 rel = at.subtract(program.origin());
        rel = rel.subtract(n.scale(rel.dot(n)));
        if ((m & SpellProgram.REGION_SIDE) != 0) {
            double a = ((m >> SpellProgram.REGION_OCTANT) & 7) * Math.PI / 4;
            return rel.dot(frame.planeVector(Math.cos(a), Math.sin(a))) >= -0.3;
        }
        double d = rel.length(), ring = program.radius();
        boolean in = (m & SpellProgram.REGION_IN) != 0, out = (m & SpellProgram.REGION_OUT) != 0;
        if (in && out) return Math.abs(d - ring) <= 0.8;
        return in ? d <= ring + 0.3 : d >= ring - 0.3;
    }

    private BlockPos carriedLight;

    /** A lantern held in the hand: its light goes along with the caster instead of staying where it was cast. */
    private void carryLight(ServerLevel level, BlockPos front) {
        if (front.equals(carriedLight)) return;
        clearTemp(level, carriedLight);
        carriedLight = null;
        if (!level.getBlockState(front).isAir()) return;
        placeTemp(level, front, light(lanternLight(program)));
        carriedLight = front.immutable();
    }

    /**
     * A Lantern on a plate riding a Create contraption: its light keeps to the cell the plate is in, and is timed, so a
     * contraption that stops ticking it (unloaded, broken, disabled) leaves no light behind for long.
     */
    private void lightAlong(ServerLevel level, BlockPos at) {
        if (at.equals(movingLight)) {
            if (age % 4 != 0 || TimedBlocks.extend(level, at, MOVING_LIGHT_TICKS)) return;
        }
        dropMovingLight(level);
        if (!level.getBlockState(at).isAir()) return;
        TimedBlocks.set(level, at, light(lanternLight(program)), MOVING_LIGHT_TICKS);
        movingLight = at.immutable();
    }

    private void dropMovingLight(ServerLevel level) {
        if (movingLight != null) TimedBlocks.clear(level, movingLight);
        movingLight = null;
    }

    /** A block this spell keeps up was pushed by a piston from {@code from} to {@code to}: it is kept there now. */
    public void tempMoved(BlockPos from, BlockPos to) {
        tempMoved(from, to, null);
    }

    /** As {@link #tempMoved(BlockPos, BlockPos)}, the block turned to {@code as} on the way (null: as it was). */
    public void tempMoved(BlockPos from, BlockPos to, BlockState as) {
        if (!tempAt.remove(from)) return;
        for (var it = temps.listIterator(); it.hasNext(); ) {
            TempBlock t = it.next();
            if (t.pos().equals(from)) it.set(new TempBlock(to.immutable(), as == null ? t.placed() : as));
        }
        tempAt.add(to.immutable());
    }

    /** Light this spell keeps in air round blocks that are being carried off, to shine again where they went. */
    private final List<TempBlock> toShine = new ArrayList<>();

    /**
     * Whether the spell can go along running when {@code blocks}, which hold all its ink, are carried off: the blocks
     * it keeps up must be among them. Light may be anywhere, it is put out and lit again. (Earth it raised on the land
     * beside a ship is no part of the ship: such a spell ends and raises it anew.)
     */
    public boolean ridesWith(Set<BlockPos> blocks) {
        for (TempBlock t : temps) if (!t.placed().is(Blocks.LIGHT) && !blocks.contains(t.pos())) return false;
        return true;
    }

    /** The blocks this spell's ink is on are about to be carried off: takes away the light it leaves in the air there. */
    public void lift(ServerLevel level, Set<BlockPos> blocks) {
        dropMovingLight(level);
        for (TempBlock t : List.copyOf(temps)) {
            if (blocks.contains(t.pos())) continue;
            clearTemp(level, t.pos());
            toShine.add(t);
        }
    }

    /** The blocks were set down (see {@link com.fimkov.witchsatelier.glyph.GlyphCarry}): the spell runs on from there. */
    public void carried(ServerLevel level, com.fimkov.witchsatelier.glyph.Turn turn, SurfacePlane to, Set<Long> ids) {
        // worked out once: a frame that asked the one before it would grow with every voyage
        Vec3 fu = turn.turn(frame.planeVector(1, 0)), fv = turn.turn(frame.planeVector(0, 1)), fn = turn.turn(frame.normal());
        plane = to;
        frame = new GlyphFrame() {
            @Override public Vec3 normal() { return fn; }
            @Override public Vec3 planeVector(double du, double dv) { return fu.scale(du).add(fv.scale(dv)); }
        };
        strokes.clear();
        strokes.addAll(ids);
        program = program.moved(turn::place, turn::turn);
        toShine.replaceAll(t -> new TempBlock(turn.place(t.pos()), t.placed()));
        if (lampLight != null) lampLight = turn.place(lampLight);
        Vec3 hung = lampKept != null ? lampKept : lamp;
        lamp = lampKept = hung == null ? null : turn.place(hung);
        // these begin again from the new place: water poured stays where it is, crystal grown is grown through
        flood = null;
        curseAnchor = null;
        if (stoneBranches != null) {
            boolean blood = drawnInBlood(level);
            stoneBranches = new StoneBranches(program.origin(), program.normal(), frame, stoneReach,
                    PetrificationSettings.branches(blood), PetrificationSettings.branchLength(blood), id);
        }
    }

    /** What is left of the spell, for the same glyph read again elsewhere to {@link #takeUp}; null for one that waits to be set off. */
    public int[] left() {
        return waiting() || program.has(SpellProgram.TREAD) ? null : new int[]{ticksLeft, coolLeft, burst};
    }

    /** Goes on with what another casting of the same glyph had left. */
    public void takeUp(int[] left) {
        ticksLeft = Math.max(1, Math.min(ticksLeft, left[0]));
        coolLeft = left[1];
        burst = left[2];
    }

    /** Lets go of the blocks this spell keeps up where {@code gone} says, leaving them as they are: their ship is no more. */
    public void abandon(ServerLevel level, java.util.function.Predicate<BlockPos> gone) {
        temps.removeIf(t -> {
            if (!gone.test(t.pos())) return false;
            tempAt.remove(t.pos());
            TimedBlocks.release(level, t.pos());
            return true;
        });
        toShine.removeIf(t -> gone.test(t.pos()));
        if (lampLight != null && gone.test(lampLight)) lampLight = null;
    }

    /** Takes away a block this spell keeps at {@code pos} (where it is kept: on a ship, the ship's own position). */
    private void clearTemp(ServerLevel level, BlockPos pos) {
        if (pos == null) return;
        for (var it = temps.iterator(); it.hasNext(); ) {
            TempBlock t = it.next();
            if (!t.pos().equals(pos)) continue;
            if (level.getBlockState(pos) == t.placed()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            it.remove();
        }
        TimedBlocks.release(level, pos);
        tempAt.remove(pos);
    }

    private Vec3 aboveGlyph(ServerLevel level, double height) {
        SpellProgram p = program;
        Vec3 from = p.origin().add(p.normal().scale(0.3));
        Vec3 to = p.origin().add(p.normal().scale(height));
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (hit.getType() == HitResult.Type.BLOCK) to = com.fimkov.witchsatelier.compat.Ships.hitPoint(level, hit, from, to).subtract(p.normal().scale(0.8));
        return to.distanceTo(p.origin()) < 0.6 ? p.origin().add(p.normal().scale(0.6)) : to;
    }

    private Vec3 heldBeside(ServerLevel level) {
        LivingEntity c = casterEntity(level);
        if (c == null) return program.origin();
        Vec3 look = c.getLookAngle();
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        return c.getEyePosition().add(right.scale(0.7)).add(0, 0.35, 0);
    }

    private void pyreball(ServerLevel level) {
        SpellProgram p = program;
        Vec3 lean = p.direction().subtract(p.normal().scale(p.direction().dot(p.normal())));
        Vec3 ball = handheld ? heldBeside(level) : aboveGlyph(level, 1.2 + p.radius() * 0.3).add(lean.scale(0.8));
        double size = Math.min(0.8, 0.3 + p.radius() * 0.15);
        fxLength = 0;
        fxWidth = (float) size;
        pyre = true;
        // no loose flames: the client draws one inked ball of flame round the food (SpellFxClient#pyreball), as Coco's
        // yams sit in the fire (ch. 8)
        if (age % 30 == 1) level.playSound(null, ball.x, ball.y, ball.z, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.6f, 0.9f + level.random.nextFloat() * 0.2f);
        if (!handheld && (age == 1 || age % (shipToPlot == null ? 40 : 5) == 0)) {
            lampLight(level, ball, 13);
        }
        AABB around = new AABB(ball, ball).inflate(size + 0.5);
        for (var it : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around.inflate(0.4))) {
            var input = new net.minecraft.world.item.crafting.SingleRecipeInput(it.getItem());
            // what a campfire cooks, and what a furnace smelts (ores and stone too: like Create's fans, a fire that holds still)
            java.util.Optional<? extends net.minecraft.world.item.crafting.RecipeHolder<? extends net.minecraft.world.item.crafting.AbstractCookingRecipe>> recipe =
                    level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CAMPFIRE_COOKING, input, level);
            if (recipe.isEmpty()) recipe = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMELTING, input, level);
            if (recipe.isEmpty()) continue;
            it.setDeltaMovement(ball.subtract(it.position()).scale(0.2).add(0, 0.04, 0));
            it.hurtMarked = true;
            int done = cooking.merge(it.getUUID(), 1, Integer::sum);
            if (done % 10 == 0) level.sendParticles(Drawn.smoke(0.8f), it.getX(), it.getY() + 0.2, it.getZ(), 2, 0.05, 0.05, 0.05, 0.01);
            if (done >= Math.max(40, recipe.get().value().getCookingTime() / 4)) {
                ItemStack cooked = recipe.get().value().assemble(input, level.registryAccess());
                cooked.setCount(it.getItem().getCount());
                it.setItem(cooked);
                cooking.remove(it.getUUID());
                Vec3 out = it.position().subtract(ball);
                out = new Vec3(out.x, 0, out.z);
                out = out.lengthSqr() < 1e-4 ? new Vec3(0.2, 0, 0) : out.normalize().scale(0.25);
                it.setDeltaMovement(out.add(0, 0.2, 0));
                level.playSound(null, it.getX(), it.getY(), it.getZ(), SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.8f, 1.2f);
            }
        }
        if (age % 100 == 0) cooking.keySet().removeIf(id -> !(level.getEntity(id) instanceof net.minecraft.world.entity.item.ItemEntity));
        if (!p.gentle()) {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(ball, ball).inflate(size), LivingEntity::isAlive)) {
                if (caster != null && e.getUUID().equals(caster)) continue;
                SpellHits.ignite(e, casterEntity(level), 3);
            }
        }
    }

    private void floatglow(ServerLevel level) {
        SpellProgram p = program;
        Vec3 home = handheld ? heldBeside(level) : aboveGlyph(level, Math.min(12, 2 + p.power() * 0.15 + p.radius() * 1.2));
        Vec3 target = home;
        if (!handheld && !p.focused()) {
            Player near = level.getNearestPlayer(home.x, home.y, home.z, 6, false);
            if (near != null) {
                Vec3 head = near.getEyePosition().add(0, 0.9, 0);
                Vec3 off = head.subtract(home);
                target = off.length() > 5 ? home.add(off.normalize().scale(5)) : head;
            }
            target = target.add(0, Math.sin(age * 0.05) * 0.15, 0);
        }
        // on a ship the lamp rides along: it is kept where it hangs over the ship, not where that was in the world
        if (lampKept != null && shipToWorld != null) lamp = shipToWorld.apply(lampKept);
        lamp = lamp == null ? home : lamp.add(target.subtract(lamp).scale(handheld ? 0.5 : 0.08));
        lampKept = shipToPlot == null ? null : shipToPlot.apply(lamp);
        fxLength = 0;
        fxWidth = (float) Math.min(0.6, 0.25 + p.radius() * 0.1);
        if (age % 2 == 0) look(level, Drawn.star(Sigil.LIGHT, 0.8f), lamp.x, lamp.y, lamp.z, 1, 0.12, 0.12, 0.12, 0.003);
        if (age % 6 == 0) look(level, ParticleTypes.GLOW, lamp.x, lamp.y, lamp.z, 1, 0.2, 0.2, 0.2, 0.0);
        if (age % 5 == 0) {
            lampLight(level, lamp, Math.min(15, 10 + (int) (p.power() * 0.2)));
        }
    }

    /** How fast a Rising Platform of Water climbs, in blocks a tick; its riders and its drawn column keep this pace. */
    public static final double WATER_RISE_PER_TICK = 0.25;
    /** A little lift over a still hover, so a late motion packet does not let a rider sag. */
    private static final double HOLD_UP = 0.02;

    private void waterRise(ServerLevel level) {
        SpellProgram p = program;
        if (handheld) { waterRideFromHand(level); return; }
        double r = Math.max(0.7, p.radius() * 0.8);
        double h = Math.min(16, 2 + p.power() * 0.15 + p.radius() * 1.2);
        double top = Math.min(h, age * WATER_RISE_PER_TICK);
        boolean growing = top < h;
        Vec3 o = p.origin();
        Vec3 n = p.normal();
        fxLength = (float) top;
        fxWidth = (float) r;
        waterRiseLook(level, o, n, r, top, false);
        AABB column = new AABB(o, o.add(n.scale(top + 0.5))).inflate(r);
        for (Entity e : level.getEntities((Entity) null, column, Entity::isAlive)) {
            Vec3 rel = e.position().subtract(o);
            double along = rel.dot(n);
            if (along < -0.5 || along > top + 0.5 || rel.subtract(n.scale(along)).length() > r || SpellHits.fliesFree(e)) continue;
            Vec3 v = e.getDeltaMovement();
            double gap = top - along;
            double vy;
            // a rider crouching sinks through the water, slowly, to get down again
            if (e.isShiftKeyDown()) vy = Math.max(v.y, -0.18);
            // the feet are carried to the crest and kept on it, climbing with it while it grows
            else vy = Math.max(-0.1, Math.min(0.6, (growing ? WATER_RISE_PER_TICK : 0) + gap * 0.4));
            double slow = gap > 0.6 ? 0.8 : 1;
            e.setDeltaMovement(v.x * slow, vy, v.z * slow);
            e.hurtMarked = true;
            e.resetFallDistance();
            SpellHits.catchFall(e, casterEntity(level), caster);
            if (e instanceof ServerPlayer sp) Airborne.hold(sp);
            e.clearFire();
        }
        if (age % 10 == 0) {
            BlockPos c = BlockPos.containing(o);
            int rr = (int) Math.ceil(r), hh = (int) Math.ceil(top);
            for (BlockPos bp : BlockPos.betweenClosed(c.offset(-rr, 0, -rr), c.offset(rr, hh, rr))) {
                if (level.getBlockState(bp).is(net.minecraft.tags.BlockTags.FIRE)) level.removeBlock(bp, false);
            }
        }
    }


    /**
     * Rising Water from the hand: a spout of water wells up from the ground under the witch and carries them where they
     * look: looking up they climb, looking down they sink, looking ahead they stay where they are.
     */
    private void waterRideFromHand(ServerLevel level) {
        LivingEntity rider = casterEntity(level);
        if (rider == null) return;
        double max = ServerConfig.get(ServerConfig.HAND_SPOUT_HEIGHT);
        double r = 0.7;
        Vec3 feet = rider.position();
        double ground = groundUnder(level, feet, max + 4);
        double above = feet.y - ground;
        double top = Math.max(0.3, Math.min(above, max));
        Vec3 o = new Vec3(feet.x, feet.y - top, feet.z);
        fxLength = (float) top;
        fxWidth = (float) r;
        waterRiseLook(level, o, new Vec3(0, 1, 0), r, top, true);
        // pitch is negative looking up; a dead zone round the horizon holds her still
        float pitch = rider.getXRot();
        double want = Math.abs(pitch) < 15 ? 0 : -Math.signum(pitch) * Math.min(1, (Math.abs(pitch) - 15) / 45.0) * 0.35;
        if (want > 0 && above >= max) want = 0;
        if (rider.isShiftKeyDown()) want = Math.min(want, -0.2);
        Vec3 v = rider.getDeltaMovement();
        rider.setDeltaMovement(v.x, want + HOLD_UP, v.z);
        rider.hurtMarked = true;
        rider.resetFallDistance();
        SpellHits.catchFall(rider, rider, caster);
        if (rider instanceof ServerPlayer sp) Airborne.hold(sp);
        rider.clearFire();
    }

    /** The height of the first solid ground at most {@code depth} blocks under {@code at}, or {@code depth} below it. */
    private static double groundUnder(ServerLevel level, Vec3 at, double depth) {
        BlockPos.MutableBlockPos bp = BlockPos.containing(at.x, at.y - 0.01, at.z).mutable();
        for (int i = 0; i < depth; i++, bp.move(net.minecraft.core.Direction.DOWN)) {
            var state = level.getBlockState(bp);
            var shape = state.getCollisionShape(level, bp);
            if (!shape.isEmpty()) return Math.min(at.y, bp.getY() + shape.max(net.minecraft.core.Direction.Axis.Y));
            if (!state.getFluidState().isEmpty()) return Math.min(at.y, bp.getY() + state.getFluidState().getHeight(level, bp));
        }
        return at.y - depth;
    }

    /** Bubbles up a rising water column, drops spilling off its crest and its sound; {@code flat} lays it out level. */
    private void waterRiseLook(ServerLevel level, Vec3 o, Vec3 n, double r, double top, boolean flat) {
        for (int k = 0; k < 4; k++) {
            double a = level.random.nextDouble() * Math.PI * 2, rr = Math.sqrt(level.random.nextDouble()) * r, along = level.random.nextDouble() * top;
            Vec3 side = flat ? new Vec3(Math.cos(a), 0, Math.sin(a)) : frame.planeVector(Math.cos(a), Math.sin(a));
            Vec3 at = o.add(n.scale(along)).add(side.scale(rr));
            level.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, at.x, at.y, at.z, 1, 0, 0.1, 0, 0.1);
            if (k == 0) level.sendParticles(Drawn.splash(), at.x, at.y, at.z, 2, 0.1, 0.1, 0.1, 0.05);
        }
        if (age % 3 == 0) {
            Vec3 crest = o.add(n.scale(top));
            level.sendParticles(Drawn.drop(), crest.x, crest.y, crest.z, 6, r * 0.6, 0.05, r * 0.6, 0);
        }
        if (age % 20 == 1) level.playSound(null, o.x, o.y, o.z, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.BLOCKS, 0.8f, 1f);
    }

    private void windWall(ServerLevel level) {
        SpellProgram p = program;
        double ring = Math.min(10, 1.5 + p.radius() * 1.2), height = Math.min(8, 3 + p.radius());
        Vec3 o = p.origin(), n = p.normal();
        fxLength = 0;
        fxWidth = 0;
        int around = (int) Math.max(10, ring * 6);
        for (int k = 0; k < around; k++) {
            double a = (k + level.random.nextDouble()) * Math.PI * 2 / around + age * 0.08, up = level.random.nextDouble() * height;
            Vec3 at = o.add(frame.planeVector(Math.cos(a), Math.sin(a)).scale(ring)).add(n.scale(up));
            Vec3 swirl = frame.planeVector(-Math.sin(a), Math.cos(a)).scale(0.06);
            // a sickle for every sixth puff and a streamline for every third speck, or the wall is a clutter
            if (k % 6 != 0 && (k % 3 == 0 || k % 2 != 0)) continue;
            ParticleOptions part = k % 6 == 0 ? Drawn.sickle(0.9f) : Drawn.streak(1.3f);
            level.sendParticles(part, at.x, at.y, at.z, 0, swirl.x, swirl.y + 0.02, swirl.z, 1);
        }
        if (age % 6 == 0) {
            double a = level.random.nextDouble() * Math.PI * 2;
            Vec3 at = o.add(frame.planeVector(Math.cos(a), Math.sin(a)).scale(ring)).add(n.scale(level.random.nextDouble() * height));
            level.sendParticles(Drawn.sickle(1.8f), at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
        if (age % 30 == 1) level.playSound(null, o.x, o.y, o.z, SoundEvents.BREEZE_IDLE_AIR, SoundSource.BLOCKS, 1f, 0.6f);
        AABB box = new AABB(o, o.add(n.scale(height))).inflate(ring + 2);
        for (Entity e : level.getEntities((Entity) null, box, Entity::isAlive)) {
            if (caster != null && e.getUUID().equals(caster)) continue;
            if (e instanceof net.minecraft.world.entity.TamableAnimal t && caster != null && caster.equals(t.getOwnerUUID())) continue;
            Vec3 now = e.position().subtract(o), was = new Vec3(e.xo, e.yo, e.zo).subtract(o);
            double along = now.dot(n);
            if (along < -1 || along > height) continue;
            double dNow = now.subtract(n.scale(along)).length(), dWas = was.subtract(n.scale(was.dot(n))).length();
            boolean inside = dWas < ring;
            boolean near = inside ? dNow > ring - 0.7 : dNow < ring + 0.7;
            if (!near) continue;
            Vec3 radial = now.subtract(n.scale(along));
            radial = radial.lengthSqr() < 1e-4 ? frame.planeVector(1, 0) : radial.normalize();
            Vec3 back = radial.scale(inside ? -0.45 : 0.45);
            if (inside ? dNow > ring - 0.2 : dNow < ring + 0.2) {
                Vec3 keep = o.add(n.scale(along)).add(radial.scale(inside ? ring - 0.6 : ring + 0.6));
                e.teleportTo(keep.x, keep.y, keep.z);
            }
            if (e instanceof net.minecraft.world.entity.projectile.Projectile) {
                e.setDeltaMovement(back.scale(0.2).add(0, -0.1, 0));
            } else {
                e.setDeltaMovement(e.getDeltaMovement().multiply(0.2, 1, 0.2).add(back));
                // what tries to break in from outside is beaten back by the wind; what is penned in is never hurt
                if (!inside && age % 10 == 0 && e instanceof LivingEntity le && !p.gentle())
                    SpellHits.magic(level, le, casterEntity(level), (float) (1 + p.power() * 0.05));
            }
            e.hurtMarked = true;
        }
    }

    private void wallBend(ServerLevel level) {
        SpellProgram p = program;
        if (plane == null) return;
        Vec3 n = p.normal();
        Vec3 along = p.direction().subtract(n.scale(p.direction().dot(n)));
        if (along.lengthSqr() < 1e-4) return;
        along = along.normalize();
        int length = (int) Math.min(16, 3 + 2 * p.radius() + 0.1 * p.power());
        int height = (int) Math.min(6, 2 + p.radius());
        int step = age / 4;
        fxLength = step;
        fxWidth = height;
        if (age % 4 != 0 || step < 1 || step > length) return;
        BlockPos under = BlockPos.containing(p.origin().subtract(n.scale(0.5)));
        BlockState mat = Earthworks.conjured(level.getBlockState(plotPos(under)), Blocks.PACKED_MUD.defaultBlockState());
        Vec3 base = p.origin().add(along.scale(step));
        boolean any = false;
        for (int j = 0; j < height; j++) {
            BlockPos at = BlockPos.containing(base.add(n.scale(j + 0.5)));
            if (!level.getBlockState(at).canBeReplaced() || !mayChange(level, at, false)) continue;
            if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(at)).isEmpty()) continue;
            placeTemp(level, at, mat);
            any = true;
        }
        if (any) {
            Vec3 s = base.add(n.scale(0.5));
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, mat), s.x, s.y, s.z, 10, 0.3, 0.3, 0.3, 0.05);
            level.playSound(null, s.x, s.y, s.z, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.8f, 0.7f);
        }
    }

    private UUID steed;

    /** The Horse sign: a horse of the glyph's element, one for as long as the glyph is whole. When it is gone the spell is over. */
    private void steed(ServerLevel level) {
        SpellProgram p = program;
        fxLength = 0;
        fxWidth = (float) p.radius();
        if (steed != null) {
            if (!(level.getEntity(steed) instanceof com.fimkov.witchsatelier.entity.ElementHorse h) || !h.isAlive() || h.dissolving()) ticksLeft = 1;
            return;
        }
        // a glyph that misfired goes out with this tick: no horse steps out of it only to fall apart
        if (ticksLeft <= 1) return;
        var kind = com.fimkov.witchsatelier.entity.HorseKind.of(p.element());
        var horse = kind == null ? null : kind.type().create(level);
        if (horse == null) return;
        Vec3 at = handheld ? casterEntity(level) == null ? p.origin() : casterEntity(level).position() : p.origin().add(p.normal().scale(0.2));
        horse.moveTo(at.x, at.y, at.z, level.random.nextFloat() * 360, 0);
        horse.setYBodyRot(horse.getYRot());
        horse.setYHeadRot(horse.getYRot());
        horse.conjure(caster == null ? null : level.getPlayerByUUID(caster));
        level.addFreshEntity(horse);
        steed = horse.getUUID();
    }

    private void waterCage(ServerLevel level) {
        SpellProgram p = program;
        Vec3 c = p.origin().add(p.normal().scale(1.4));
        double reach = 2 + p.radius() * 1.5;
        fxLength = 0;
        fxWidth = (float) Math.min(1.4, 0.8 + p.radius() * 0.2);
        LivingEntity target = caged == null ? null : level.getEntity(caged) instanceof LivingEntity le && le.isAlive() ? le : null;
        if (target == null || target.distanceToSqr(c) > (reach + 3) * (reach + 3)) {
            target = null;
            caged = null;
            double best = reach * reach;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(reach), LivingEntity::isAlive)) {
                // no ball of water closes round a body as large as a dragon's
                if (caster != null && e.getUUID().equals(caster) || e.isSpectator() || e.getBbWidth() > 4) continue;
                double d = e.distanceToSqr(c);
                if (d < best) { best = d; target = e; }
            }
            if (target != null) {
                caged = target.getUUID();
                level.playSound(null, c.x, c.y, c.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.PLAYERS, 1f, 0.8f);
            }
        }
        Vec3 hold = target == null ? c : c.subtract(0, target.getBbHeight() / 2, 0);
        Vec3 mid = target == null ? c : target.getBoundingBox().getCenter();
        double size = target == null ? 0.7 : Math.max(0.8, target.getBbWidth() * 0.8 + 0.5);
        for (int k = 0; k < 6; k++) {
            double a = level.random.nextDouble() * Math.PI * 2, b = Math.acos(2 * level.random.nextDouble() - 1);
            Vec3 at = mid.add(Math.sin(b) * Math.cos(a) * size, Math.cos(b) * size, Math.sin(b) * Math.sin(a) * size);
            level.sendParticles(k % 2 == 0 ? Drawn.drop() : ParticleTypes.BUBBLE, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
        if (target == null) return;
        if (target.position().distanceTo(hold) > size + 0.4) target.teleportTo(hold.x, hold.y, hold.z);
        target.setDeltaMovement(hold.subtract(target.position()).scale(0.3));
        target.hurtMarked = true;
        target.resetFallDistance();
        target.clearFire();
        if (target instanceof net.minecraft.world.entity.Mob m) m.getNavigation().stop();
        if (!target.canBreatheUnderwater()) {
            // out of real water the body regains 4 a tick on its own, so take 9 for a steady loss of 5
            target.setAirSupply(Math.max(-20, target.getAirSupply() - (target.isEyeInFluid(net.minecraft.tags.FluidTags.WATER) ? 5 : 9)));
            if (target.getAirSupply() <= -20 && age % 20 == 0) SpellHits.hurt(level, target, casterEntity(level), net.minecraft.world.damagesource.DamageTypes.DROWN, 2f);
        }
        if (target.isSensitiveToWater() && age % 10 == 0) SpellHits.hurt(level, target, casterEntity(level), net.minecraft.world.damagesource.DamageTypes.DROWN, 1f);
        if (age % 20 == 0) com.fimkov.witchsatelier.glyph.GlyphService.washArea(level, mid, size + 0.5, strokes);
    }


    // ---- attacks of the second Notes on Self-Defence ----

    /** An orthonormal pair across {@code n}, for rings that must lie flat whichever way the hand faces. */
    private static Vec3[] basis(Vec3 n) {
        Vec3 u = Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : n.cross(new Vec3(0, 1, 0)).normalize();
        return new Vec3[]{u, n.cross(u).normalize()};
    }

    /** The side of a line along {@code dir}, across the glyph's facing {@code n} (or the world's up). */
    private static Vec3 sideOf(Vec3 dir, Vec3 n) {
        Vec3 s = dir.cross(n);
        if (s.lengthSqr() < 1e-4) s = dir.cross(new Vec3(0, 1, 0));
        if (s.lengthSqr() < 1e-4) s = new Vec3(1, 0, 0);
        return s.normalize();
    }

    /** The creature first in line along {@code dir} within {@code range}, leaving out friends of the caster and the caster's own mount. */
    LivingEntity firstAlong(ServerLevel level, Vec3 from, Vec3 dir, double range, double width) {
        LivingEntity by = casterEntity(level);
        LivingEntity best = null;
        double bestT = Double.MAX_VALUE;
        for (Entity e : entitiesAlong(level, from, dir, range, width)) {
            if (!(e instanceof LivingEntity le) || !le.isAlive() || le.isSpectator() || SpellHits.spared(le, by)) continue;
            if (by != null && carries(e, by)) continue;
            if (handheld && by != null && !by.hasLineOfSight(le)) continue;
            double t = le.getBoundingBox().getCenter().subtract(from).dot(dir);
            if (t < bestT) { bestT = t; best = le; }
        }
        return best;
    }

    /** Firewall (Fire with reversed Columns): a ring of flame round the glyph, or round the witch from the hand, that burns whatever crosses it. */
    private void firewall(ServerLevel level) {
        SpellProgram p = program;
        LivingEntity by = casterEntity(level);
        Vec3 c = handheld && by != null ? by.position() : p.origin();
        Vec3 n = handheld ? new Vec3(0, 1, 0) : p.normal();
        double ring = Math.min(10, 2 + p.radius() * 1.2 + p.power() * 0.02);
        double height = Math.min(4, 1.5 + p.radius() * 0.4);
        fxLength = 0;
        fxWidth = 0;
        Vec3[] b = basis(n);
        int around = (int) Math.max(12, ring * 5);
        for (int k = 0; k < around; k++) {
            if (level.random.nextInt(3) != 0) continue;
            double a = (k + level.random.nextDouble()) * Math.PI * 2 / around;
            Vec3 at = c.add(b[0].scale(Math.cos(a) * ring)).add(b[1].scale(Math.sin(a) * ring)).add(n.scale(0.1 + level.random.nextDouble() * height * 0.4));
            level.sendParticles(Drawn.flame(k % 4 == 0 ? 0.9f : 1.3f),
                    at.x, at.y, at.z, 0, n.x * 0.05, n.y * 0.05, n.z * 0.05, 1);
        }
        if (age % 40 == 1) level.playSound(null, c.x, c.y, c.z, SoundEvents.FIRE_AMBIENT, SoundSource.PLAYERS, 1f, 0.8f);
        if (age == 1) level.playSound(null, c.x, c.y, c.z, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.8f, 0.7f);
        if (p.gentle()) return;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(ring + 1.5), LivingEntity::isAlive)) {
            if (SpellHits.spared(e, by)) continue;
            Vec3 rel = e.position().subtract(c);
            double along = rel.dot(n);
            if (along < -1 || along > height + 1) continue;
            if (Math.abs(rel.subtract(n.scale(along)).length() - ring) > 0.8) continue;
            SpellHits.ignite(e, by, 4);
            if (age % 10 == 0) SpellHits.burn(level, e, by, 3f);
        }
    }

    /** Firestorm (Fire with a Wind lune and Pulls): the pull's middle turns into a burning whirlwind that spins, lifts and burns. */
    private void firestorm(ServerLevel level, Vec3 o) {
        SpellProgram p = program;
        Vec3 n = handheld ? new Vec3(0, 1, 0) : p.normal();
        Vec3[] b = basis(n);
        for (int k = 0; k < 6; k++) {
            double t = (age * 0.03 + k / 6.0) % 1.0, h = t * 4.5, a = age * 0.32 + k * Math.PI / 3, rad = 0.5 + h * 0.4;
            Vec3 at = o.add(n.scale(h)).add(b[0].scale(Math.cos(a) * rad)).add(b[1].scale(Math.sin(a) * rad));
            Vec3 v = b[0].scale(-Math.sin(a) * 0.15).add(b[1].scale(Math.cos(a) * 0.15)).add(n.scale(0.05));
            ParticleOptions part = h < 1.6 ? Drawn.flame(1.2f) : Drawn.sickle(0.8f);
            level.sendParticles(part, at.x, at.y, at.z, 0, v.x, v.y, v.z, 1);
        }
        if (age % 30 == 1) level.playSound(null, o.x, o.y, o.z, SoundEvents.BREEZE_IDLE_AIR, SoundSource.PLAYERS, 0.9f, 0.6f);
        if (p.gentle()) return;
        LivingEntity by = casterEntity(level);
        double core = 2.5;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o.add(n.scale(5))).inflate(core), LivingEntity::isAlive)) {
            if (SpellHits.spared(e, by) || (by != null && carries(e, by))) continue;
            Vec3 rel = e.position().subtract(o);
            double along = rel.dot(n);
            if (along < -0.5 || along > 5 || rel.subtract(n.scale(along)).length() > core) continue;
            swirl(e, o, n, 0.12);
            if (e.getDeltaMovement().dot(n) < 0.3) push(e, n.scale(0.08));
            SpellHits.ignite(e, by, 3);
            if (age % 10 == 0) SpellHits.burn(level, e, by, (float) (2.5 * SpellHits.grow(p.power())));
        }
    }

    private final Set<Integer> struck = new HashSet<>();

    /** Rising Wave (Water with Radial signs) or Spike Ring (Earth with Radial signs): a ring that runs out along the ground, again and again. */
    private void runningRing(ServerLevel level, boolean water) {
        SpellProgram p = program;
        LivingEntity by = casterEntity(level);
        Vec3 o = handheld && by != null ? by.position().add(0, 0.1, 0) : p.origin();
        Vec3 n = handheld ? new Vec3(0, 1, 0) : p.normal();
        double reach = Math.min(12, 4 + p.radius() * 1.6 + p.power() * 0.05);
        int period = (int) (reach / 0.35) + 30;
        int phase = (age - 1) % period;
        if (phase == 0) {
            struck.clear();
            level.playSound(null, o.x, o.y, o.z, water ? SoundEvents.GENERIC_SPLASH : SoundEvents.POINTED_DRIPSTONE_LAND, SoundSource.PLAYERS, 1f, water ? 0.7f : 0.6f);
        }
        double front = 0.6 + phase * 0.35;
        fxLength = (float) Math.min(front, reach);
        if (front > reach) return;
        Vec3[] b = basis(n);
        BlockState ground = level.getBlockState(plotPos(BlockPos.containing(o.subtract(n.scale(0.5)))));
        if (ground.isAir()) ground = Blocks.STONE.defaultBlockState();
        int steps = (int) Math.max(10, front * Math.PI * 2 / 0.8);
        for (int k = 0; k < steps; k++) {
            double a = (k + level.random.nextDouble() * 0.5) * Math.PI * 2 / steps;
            Vec3 out = b[0].scale(Math.cos(a)).add(b[1].scale(Math.sin(a)));
            Vec3 at = o.add(out.scale(front));
            if (!allowed(at)) continue;
            if (water) {
                level.sendParticles(ElementLook.spray(), at.x, at.y + 0.2, at.z, 1, 0.12, 0.1, 0.12, 0.01);
                Vec3 v = out.scale(0.1).add(n.scale(0.25 + level.random.nextDouble() * 0.1));
                level.sendParticles(ElementLook.droplet(), at.x, at.y + 0.1, at.z, 0, v.x, v.y, v.z, 1);
            } else {
                if (k % 2 == 0) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y + 0.1, at.z, 2, 0.1, 0.05, 0.1, 0.05);
                if (phase % 3 == 0 && k % 3 == 0 && !handheld) {
                    BlockPos cell = BlockPos.containing(at.add(n.scale(0.3)));
                    if (level.getBlockState(cell).isAir() && level.getBlockState(cell.below()).isFaceSturdy(level, cell.below(), Direction.UP)
                            && level.getEntitiesOfClass(LivingEntity.class, new AABB(cell)).isEmpty() && mayChange(level, cell, false))
                        TimedBlocks.set(level, cell, Blocks.POINTED_DRIPSTONE.defaultBlockState(), 10);
                }
            }
        }
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o).inflate(front + 1, 2.5, front + 1), LivingEntity::isAlive)) {
            if (SpellHits.spared(e, by) || (by != null && carries(e, by)) || struck.contains(e.getId())) continue;
            Vec3 rel = e.position().subtract(o);
            double along = rel.dot(n);
            double d = rel.subtract(n.scale(along)).length();
            if (along < -1 || along > 2.5 || d < front - 0.9 || d > front + 0.6 || !allowed(e.position())) continue;
            struck.add(e.getId());
            Vec3 away = d < 0.1 ? b[0] : rel.subtract(n.scale(along)).normalize();
            if (water) {
                SpellHits.magic(level, e, by, (float) (3 + p.power() * 0.05));
                SpellHits.soak(level, e, by, 120);
                push(e, away.scale(0.8).add(n.scale(0.3)));
            } else {
                SpellHits.hurt(level, e, by, net.minecraft.world.damagesource.DamageTypes.STALAGMITE, (float) (5 + p.power() * 0.1));
                push(e, n.scale(0.5));
            }
        }
    }

    /** Water Whip (Water, Bend and Direction): lashes the creature in its line twice and drags it in. Gale Slash (Wind): a crescent that cuts all before it. */
    private void lash(ServerLevel level) {
        SpellProgram p = program;
        boolean water = p.element() == Sigil.WATER;
        int beat = (age - 1) % 20;
        Vec3 from = p.origin(), dir = p.direction(), side = sideOf(dir, p.normal());
        LivingEntity by = casterEntity(level);
        fxLength = 0;
        fxWidth = 0;
        if (water) {
            if (beat != 0 && beat != 5) return;
            double reach = 9;
            LivingEntity t = firstAlong(level, from, dir, reach, 1.0);
            Vec3 end = t == null ? from.add(dir.scale(reach)) : t.getBoundingBox().getCenter();
            double len = end.distanceTo(from), bow = beat == 0 ? 0.8 : -0.8;
            for (double d = 0; d < len; d += 0.3) {
                double f = d / len;
                Vec3 at = from.add(end.subtract(from).scale(f)).add(side.scale(Math.sin(f * Math.PI) * bow));
                level.sendParticles(ElementLook.droplet(), at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0);
            }
            level.playSound(null, from.x, from.y, from.z, ModSounds.WATER_RUSH.get(), SoundSource.PLAYERS, 0.7f, 1.4f);
            if (t == null || p.gentle()) return;
            level.sendParticles(Drawn.splash(), end.x, end.y, end.z, 8, 0.3, 0.3, 0.3, 0.1);
            SpellHits.magic(level, t, by, (float) (4 + p.power() * 0.1));
            SpellHits.soak(level, t, by, 80);
            if (beat == 5 && len > 2) {
                Vec3 in = from.subtract(t.position());
                in = new Vec3(in.x, 0, in.z);
                if (in.lengthSqr() > 1e-4) push(t, in.normalize().scale(0.75).add(0, 0.25, 0));
            }
            return;
        }
        double reach = Math.min(8, 4 + p.radius() * 1.2);
        // one crescent of wind leaves the hand and flies out across the cone in five ticks, a dense pale arc that
        // reads as a single cut; it hits when it has flown half its way
        if (beat <= 4) {
            double d = reach * (0.18 + 0.2 * beat);
            int n = 9 + beat * 3;
            for (int k = 0; k <= n; k++) {
                double a = (k / (double) n - 0.5) * Math.toRadians(100);
                Vec3 v = dir.scale(Math.cos(a)).add(side.scale(Math.sin(a)));
                double bulge = Math.cos(a * 1.6) * 0.35 * reach / 8;
                Vec3 at = from.add(v.scale(d + bulge));
                // drawn along the arc, so the strokes join into one crescent; the arc itself moves out tick by tick
                Vec3 along = side.scale(Math.cos(a)).subtract(dir.scale(Math.sin(a)));
                Vec3 fly = along.scale(0.12).add(v.scale(0.04));
                level.sendParticles(Drawn.streak(1.3f), at.x, at.y, at.z, 0, fly.x, fly.y, fly.z, 1);
                if (k % 4 == 0) level.sendParticles(Drawn.sickle(1.1f), at.x, at.y, at.z, 0, fly.x, fly.y, fly.z, 1);
            }
        }
        if (beat != 2) return;
        level.playSound(null, from.x, from.y, from.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, 0.8f);
        if (p.gentle()) return;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from).inflate(reach), LivingEntity::isAlive)) {
            if (SpellHits.spared(e, by) || (by != null && carries(e, by))) continue;
            Vec3 rel = e.getBoundingBox().getCenter().subtract(from);
            if (rel.length() > reach || rel.lengthSqr() < 1e-4 || rel.normalize().dot(dir) < 0.5) continue;
            SpellHits.magic(level, e, by, (float) (6 + p.power() * 0.1));
            push(e, rel.normalize().scale(0.4));
            // a raised shield is knocked aside for two seconds
            if (e instanceof Player pl && pl.isBlocking()) {
                pl.getCooldowns().addCooldown(pl.getUseItem().getItem(), 40);
                pl.stopUsingItem();
            }
        }
    }

    /** One swimmer caught in a Whirlpool: dragged down and round; an air-breather loses its breath. */
    private void whirl(ServerLevel level, LivingEntity le, Vec3 o) {
        LivingEntity by = casterEntity(level);
        if (SpellHits.spared(le, by)) return;
        push(le, new Vec3(0, -0.05, 0));
        swirl(le, o, new Vec3(0, 1, 0), 0.08);
        if (le.canBreatheUnderwater()) return;
        // flung above the surface the body regains 4 a tick, so take 8 there to keep the breath going
        le.setAirSupply(Math.max(-20, le.getAirSupply() - (le.isEyeInFluid(net.minecraft.tags.FluidTags.WATER) ? 4 : 8)));
        if (le.getAirSupply() <= -20 && age % 20 == 0) SpellHits.hurt(level, le, by, net.minecraft.world.damagesource.DamageTypes.DROWN, 2f);
    }

    /** Rime, Mud and Sandstorm, the reactions of a lune: on whatever the glyph's beam or area touches, every half second. */
    private void reactions(ServerLevel level) {
        SpellProgram p = program;
        LivingEntity by = casterEntity(level);
        Vec3 o = p.origin();
        List<LivingEntity> hit = new ArrayList<>();
        if (p.form() == Form.BEAM) {
            for (Entity e : entitiesAlong(level, o, p.direction(), Math.max(2, fxLength), Math.max(0.8, fxWidth + 0.3)))
                if (e instanceof LivingEntity le && le.isAlive()) hit.add(le);
        } else {
            double r = Math.max(2.5, fxLength);
            for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o).inflate(r), LivingEntity::isAlive))
                if (le.position().distanceTo(o) <= r + 0.5 && allowed(le.position())) hit.add(le);
        }
        double r = p.form() == Form.BEAM ? Math.max(1, fxWidth) : Math.max(2.5, fxLength);
        if (p.has(SpellProgram.RIME)) level.sendParticles(ParticleTypes.SNOWFLAKE, o.x, o.y + 0.5, o.z, 8, r * 0.4, 0.4, r * 0.4, 0.02);
        if (p.gentle()) return;
        for (LivingEntity le : hit) {
            if (SpellHits.spared(le, by) || (by != null && carries(le, by))) continue;
            if (p.has(SpellProgram.RIME) && le.canFreeze()) {
                int need = le.getTicksRequiredToFreeze();
                int add = SpellHits.soaked(le) ? need + 40 : 45;
                le.setTicksFrozen(Math.min(need + 60, le.getTicksFrozen() + add));
                level.sendParticles(ParticleTypes.SNOWFLAKE, le.getX(), le.getY() + le.getBbHeight() * 0.6, le.getZ(), 4, 0.3, 0.3, 0.3, 0.01);
            }
            if (p.has(SpellProgram.MUD)) {
                le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 3));
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()), le.getX(), le.getY() + 0.2, le.getZ(), 5, 0.3, 0.1, 0.3, 0.02);
            }
            if (p.has(SpellProgram.SANDSTORM)) {
                if (le instanceof Player) le.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0));
                else if (le instanceof Mob mob) SpellHits.daze(level, mob, by, 30);
                if (age % 20 == 0) SpellHits.magic(level, le, by, 1f);
            }
        }
        // Rime lays a path of ice on the water it touches
        if (p.has(SpellProgram.RIME) && age % 20 == 0) {
            int laid = 0;
            List<Vec3> spots = new ArrayList<>();
            if (p.form() == Form.BEAM) for (double d = 0; d < fxLength; d += 1) spots.add(o.add(p.direction().scale(d)));
            else for (int i = 0; i < 12; i++) {
                double a = level.random.nextDouble() * Math.PI * 2, d = Math.sqrt(level.random.nextDouble()) * r;
                spots.add(o.add(ring(p, a).scale(d)));
            }
            for (Vec3 at : spots) {
                BlockPos bp = BlockPos.containing(at);
                for (int k = 0; k < 4 && laid < 12; k++, bp = bp.below()) {
                    var fl = level.getFluidState(bp);
                    if (!fl.isEmpty() && !fl.is(FluidTags.WATER)) break;
                    if (fl.is(FluidTags.WATER) && fl.isSource() && level.getBlockState(bp).is(Blocks.WATER) && level.getBlockState(bp.above()).isAir()
                            && mayChange(level, bp, false)) {
                        level.setBlock(bp, Blocks.FROSTED_ICE.defaultBlockState(), 3);
                        level.scheduleTick(bp, Blocks.FROSTED_ICE, 60 + level.random.nextInt(60));
                        laid++;
                        break;
                    }
                    if (!level.getBlockState(bp).isAir() && fl.isEmpty()) break;
                }
            }
        }
    }

    /**
     * Scorching Gale (Wind with Fire lunes): a hot wind that rolls out from the glyph in waves, curls of warm air with
     * sparks in them. Snow, ice and powder snow it passes melt away, wet sponges dry, and creatures in it are pushed
     * off and, unless the glyph is gentle, singed.
     */
    private void scorchingGale(ServerLevel level) {
        SpellProgram p = program;
        LivingEntity by = casterEntity(level);
        Vec3 o = p.origin();
        double r = Math.min(9, 2.5 + p.radius() * 1.2 + p.power() * 0.05);
        fxLength = (float) r;
        fxWidth = 0;
        double front = ((age - 1) % 24) * r / 20;
        if (front <= r) {
            int steps = (int) Math.max(10, front * Math.PI * 2 / 0.8);
            for (int k = 0; k < steps; k++) {
                double a = k * Math.PI * 2 / steps + age * 0.07;
                Vec3 at = o.add(p.normal().scale(0.3 + level.random.nextDouble() * 0.6)).add(ring(p, a).scale(front));
                if (!allowed(at)) continue;
                Vec3 v = ring(p, a).scale(0.06).add(p.normal().scale(0.03));
                level.sendParticles(k % 3 == 0 ? Drawn.ember(0.9f) : Drawn.sickle(0.8f), at.x, at.y, at.z, 0, v.x, v.y, v.z, 1);
            }
            if ((age - 1) % 24 == 0) level.playSound(null, o.x, o.y, o.z, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.6f, 0.6f);
            if ((age - 1) % 24 == 0) level.playSound(null, o.x, o.y, o.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.35f, 0.7f);
        }
        // warm shimmer over the whole reach
        for (int i = 0; i < 4; i++) {
            double a = level.random.nextDouble() * Math.PI * 2, d = Math.sqrt(level.random.nextDouble()) * r;
            Vec3 at = o.add(p.normal().scale(0.2)).add(ring(p, a).scale(d));
            if (allowed(at)) level.sendParticles(Drawn.ember(0.6f), at.x, at.y, at.z, 0, 0, 1, 0, 0.03);
        }
        if (age % 10 != 0) return;
        BlockPos c = BlockPos.containing(o);
        int ri = (int) Math.ceil(r);
        int thawed = 0;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-ri, -2, -ri), c.offset(ri, 3, ri))) {
            if (thawed >= 24 || q.distToCenterSqr(o) > r * r) continue;
            BlockState st = level.getBlockState(q);
            BlockState to = null;
            if (st.is(Blocks.SNOW) || st.is(Blocks.POWDER_SNOW)) to = Blocks.AIR.defaultBlockState();
            else if (st.is(Blocks.ICE) || st.is(Blocks.FROSTED_ICE)) to = Blocks.WATER.defaultBlockState();
            else if (st.is(Blocks.SNOW_BLOCK)) to = Blocks.AIR.defaultBlockState();
            else if (st.is(Blocks.WET_SPONGE)) to = Blocks.SPONGE.defaultBlockState();
            if (to == null || !mayChange(level, q, true)) continue;
            BlockPos at = q.immutable();
            level.setBlock(at, to, 3);
            level.sendParticles(ParticleTypes.CLOUD, at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5, 2, 0.2, 0.1, 0.2, 0.01);
            thawed++;
        }
        if (thawed > 0) level.playSound(null, o.x, o.y, o.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.4f, 1.6f);
        for (Entity e : level.getEntities((Entity) null, new AABB(o, o).inflate(r), Entity::isAlive)) {
            if (e.position().distanceTo(o) > r || !allowed(e.position())) continue;
            if (by != null && e == by) continue;
            push(e, e.position().subtract(o).normalize().scale(0.45));
            if (e instanceof LivingEntity le) {
                le.setTicksFrozen(0);
                if (!p.gentle()) SpellHits.ignite(le, by, 2);
            }
        }
    }

    /**
     * Molten Ground (Earth with Fire lunes): the ground under the glyph glows red hot, spreading out from the middle as
     * magma that burns whoever stands on it (as magma does: sneaking keeps the feet safe). When the spell ends the
     * ground cools back to what it was.
     */
    private void moltenGround(ServerLevel level) {
        SpellProgram p = program;
        Vec3 o = p.origin();
        double r = Math.min(6, 1.5 + p.radius() * 1.0 + p.power() * 0.03);
        fxLength = (float) r;
        fxWidth = 0;
        // the glow spreads out over the first two seconds, then holds
        double reach = Math.min(r, 0.8 + age * r / 40.0);
        BlockPos c = BlockPos.containing(o.subtract(p.normal().scale(0.5)));
        Vec3 n = p.normal();
        int ri = (int) Math.ceil(reach);
        if (age % 4 == 0) {
            for (BlockPos q : BlockPos.betweenClosed(c.offset(-ri, -ri, -ri), c.offset(ri, ri, ri))) {
                Vec3 rel = Vec3.atCenterOf(q).subtract(Vec3.atCenterOf(c));
                if (Math.abs(rel.dot(n)) > 0.5) continue; // only the layer the glyph is drawn on
                if (rel.length() > reach) continue;
                BlockPos at = q.immutable();
                if (TimedBlocks.extend(level, at, 30)) continue;
                BlockState st = level.getBlockState(at);
                if (st.hasBlockEntity() || !st.isCollisionShapeFullBlock(level, at) || st.getDestroySpeed(level, at) < 0) continue;
                // stone and earth, laid or natural, but never ores or what a witch stores (it all cools back anyway)
                if (!(st.is(BlockTags.MINEABLE_WITH_SHOVEL) || st.is(BlockTags.MINEABLE_WITH_PICKAXE)) || st.is(CommonTags.ORES)
                        || st.is(CommonTags.STORAGE_BLOCKS) || st.is(Blocks.MAGMA_BLOCK)) continue;
                if (!level.getBlockState(at.relative(net.minecraft.core.Direction.getNearest(n.x, n.y, n.z))).getCollisionShape(level, at).isEmpty()) continue;
                if (!mayChange(level, at, false)) continue;
                TimedBlocks.set(level, at, Blocks.MAGMA_BLOCK.defaultBlockState(), 30);
            }
        }
        for (int i = 0; i < 5; i++) {
            double a = level.random.nextDouble() * Math.PI * 2, d = Math.sqrt(level.random.nextDouble()) * reach;
            Vec3 at = o.add(n.scale(0.15)).add(ring(p, a).scale(d));
            if (!allowed(at)) continue;
            level.sendParticles(i == 0 ? ParticleTypes.LAVA : Drawn.ember(0.8f), at.x, at.y, at.z, 0, 0, 1, 0, 0.04);
            if (i == 1) level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + 0.2, at.z, 0, 0, 1, 0, 0.03);
        }
        if (age == 1 || age % 40 == 0) level.playSound(null, o.x, o.y, o.z, SoundEvents.LAVA_AMBIENT, SoundSource.BLOCKS, 0.8f, 0.8f);
        // the heat itself burns: sneaking keeps no one's feet safe here, and creatures in it are slowed and set alight
        if (p.gentle() || age % 10 != 0) return;
        LivingEntity by = casterEntity(level);
        Vec3 face = o.add(n.scale(0.05));
        for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, new AABB(face, face).inflate(reach + 0.5, reach + 2, reach + 0.5), LivingEntity::isAlive)) {
            Vec3 rel = le.position().subtract(face);
            double off = rel.dot(n);
            if (off < -0.5 || off > 1.6 || rel.subtract(n.scale(off)).length() > reach + 0.3 || !allowed(le.position())) continue;
            if (SpellHits.spared(le, by)) continue;
            SpellHits.hurt(level, le, by, net.minecraft.world.damagesource.DamageTypes.HOT_FLOOR, 3f);
            SpellHits.ignite(le, by, 4);
            le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 2, false, false));
            level.sendParticles(ParticleTypes.LAVA, le.getX(), le.getY() + 0.1, le.getZ(), 2, 0.2, 0.05, 0.2, 0);
        }
    }

    /**
     * Sandstorm (Earth with Wind lunes): no wall but a whirlwind of sand drawn in pen strokes, a funnel narrow at the
     * ground and wide above that sways as it turns, with curls of dust round its foot out to the edge of its reach. It
     * drags whoever stands in it round; blinding and grinding are in {@link #reactions}.
     */
    private void sandstorm(ServerLevel level) {
        SpellProgram p = program;
        LivingEntity by = casterEntity(level);
        Vec3 o = handheld && by != null ? by.position() : p.origin();
        Vec3 n = handheld ? new Vec3(0, 1, 0) : p.normal();
        double r = Math.min(9, 2.5 + p.radius() * 1.2 + p.power() * 0.05), height = Math.min(10, 6 + p.radius() * 0.8);
        double top = Math.min(r, 3.5 + p.radius() * 0.5), foot = 0.9;
        fxLength = (float) r;
        fxWidth = 0;
        Vec3[] b = basis(n);
        BlockParticleOption sand = new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SAND.defaultBlockState());
        double spin = age * 0.45;
        // the funnel's body: big curls of dust turning on its wall, thick enough to hide what is behind them
        for (int k = 0; k < 10; k++) {
            double t = level.random.nextDouble();
            Vec3[] at = funnelPoint(level, o, n, b, t, height, foot, top, spin + level.random.nextDouble() * Math.PI * 2);
            if (!allowed(at[0])) continue;
            Vec3 v = at[1].scale(0.05 + 0.04 * t).add(n.scale(0.03));
            level.sendParticles(Drawn.sandCurl((float) (1.8 + 1.6 * t)), at[0].x, at[0].y, at[0].z, 0, v.x, v.y, v.z, 1);
        }
        // the haze: a wash of dust over the whole storm, thickest round the funnel, that hides what stands in it
        for (int k = 0; k < 4; k++) {
            double t = level.random.nextDouble();
            Vec3 at;
            if (k < 3) at = funnelPoint(level, o, n, b, t, height, foot, top * (0.5 + 0.6 * level.random.nextDouble()), level.random.nextDouble() * Math.PI * 2)[0];
            else {
                double a = level.random.nextDouble() * Math.PI * 2, d = r * Math.sqrt(level.random.nextDouble());
                at = o.add(b[0].scale(Math.cos(a) * d)).add(b[1].scale(Math.sin(a) * d)).add(n.scale(0.4 + level.random.nextDouble() * 1.2));
            }
            if (!allowed(at)) continue;
            Vec3 rel = at.subtract(o);
            Vec3 v = n.cross(rel).normalize().scale(0.06);
            level.sendParticles(ColorParticleOption.create(ModParticles.HAZE.get(), k < 3 ? 0x48C9A66B : 0x30C9A66B), at.x, at.y, at.z, 0, v.x, 0.01, v.z, 1);
        }
        // the wind in it: long strokes laid along the wall, flying round
        for (int k = 0; k < 30; k++) {
            double t = level.random.nextDouble();
            Vec3[] at = funnelPoint(level, o, n, b, t, height, foot, top * 1.08, spin + level.random.nextDouble() * Math.PI * 2);
            if (!allowed(at[0])) continue;
            Vec3 v = at[1].scale(0.1 + 0.08 * t).add(n.scale(0.03));
            level.sendParticles(Drawn.sandStreak((float) (1.3 + 1.2 * t)), at[0].x, at[0].y, at[0].z, 0, v.x, v.y, v.z, 1);
        }
        // its foot: a skirt of dust rolling out along the ground to the edge of its reach
        for (int k = 0; k < 4; k++) {
            double a = level.random.nextDouble() * Math.PI * 2, d = foot + (r - foot) * Math.sqrt(level.random.nextDouble());
            Vec3 out = b[0].scale(Math.cos(a)).add(b[1].scale(Math.sin(a)));
            Vec3 tangent = b[0].scale(-Math.sin(a)).add(b[1].scale(Math.cos(a)));
            Vec3 at = o.add(out.scale(d)).add(n.scale(0.3 + level.random.nextDouble() * 0.8));
            if (!allowed(at)) continue;
            Vec3 v = tangent.scale(0.1).add(out.scale(0.02));
            level.sendParticles(k % 2 == 0 ? Drawn.sandCurl(2.4f) : Drawn.sandStreak(1.4f), at.x, at.y, at.z, 0, v.x, v.y, v.z, 1);
        }
        if (age % 30 == 1) level.playSound(null, o.x, o.y, o.z, SoundEvents.BREEZE_IDLE_AIR, SoundSource.PLAYERS, 0.8f, 0.5f);
        if (age % 20 == 1) level.playSound(null, o.x, o.y, o.z, SoundEvents.SAND_BREAK, SoundSource.PLAYERS, 0.6f, 0.6f);
        if (p.gentle()) return;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o).inflate(r, height, r), LivingEntity::isAlive)) {
            if (SpellHits.spared(e, by) || (by != null && carries(e, by)) || SpellHits.immovable(e)) continue;
            if (e.position().distanceTo(o) > r || !allowed(e.position())) continue;
            swirl(e, o, n, 0.06);
        }
    }

    /** A point on a Sandstorm's funnel at height share t and angle a, swaying with time, and the way round there. */
    private Vec3[] funnelPoint(ServerLevel level, Vec3 o, Vec3 n, Vec3[] b, double t, double height, double foot, double top, double a) {
        double h = t * height, rad = foot + (top - foot) * Math.pow(t, 1.2);
        Vec3 centre = o.add(n.scale(h)).add(b[0].scale(Math.sin(age * 0.06 + t * 2.2) * 0.5 * t))
                .add(b[1].scale(Math.cos(age * 0.05 + t * 1.7) * 0.4 * t));
        Vec3 out = b[0].scale(Math.cos(a)).add(b[1].scale(Math.sin(a)));
        Vec3 tangent = b[0].scale(-Math.sin(a)).add(b[1].scale(Math.cos(a)));
        double jitter = (level.random.nextDouble() - 0.5) * 0.5;
        return new Vec3[]{centre.add(out.scale(rad + jitter)), tangent};
    }

    private final Set<Integer> stoopHit = new HashSet<>();
    private double stoopFall = -1;

    /** Stoop: the witch dives along her aim; what she strikes takes more the farther she had fallen, and she lands softly. */
    private void stoop(ServerLevel level) {
        LivingEntity w = casterEntity(level);
        if (w == null) { ticksLeft = 1; return; }
        SpellProgram p = program;
        Vec3 dir = p.direction();
        if (stoopFall < 0) {
            stoopFall = w.fallDistance;
            ticksLeft = Math.max(ticksLeft, 14);
            level.playSound(null, w.getX(), w.getY(), w.getZ(), SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.9f, 0.7f);
        }
        boolean contact = false;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, w.getBoundingBox().inflate(1.0).expandTowards(dir.scale(1.5)), LivingEntity::isAlive)) {
            if (SpellHits.spared(e, w) || carries(e, w) || !stoopHit.add(e.getId())) continue;
            contact = true;
            SpellHits.magic(level, e, w, (float) (3 + p.power() * 0.1 + Math.min(10, stoopFall * 0.5)));
            push(e, dir.scale(0.8).add(0, 0.2, 0));
        }
        Vec3 heel = w.position();
        level.sendParticles(Drawn.streak(1.3f), heel.x, heel.y + 0.4, heel.z, 0, -dir.x * 0.4, -dir.y * 0.4, -dir.z * 0.4, 1);
        if (contact || age > 10 || (age > 2 && (w.horizontalCollision || w.onGround()))) {
            w.setDeltaMovement(w.getDeltaMovement().scale(0.2));
            w.resetFallDistance();
            w.hurtMarked = true;
            w.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 20, 0));
            ticksLeft = 1;
            return;
        }
        w.setDeltaMovement(dir.scale(1.5));
        w.resetFallDistance();
        w.hurtMarked = true;
    }

    private UUID lifted;
    private double liftFrom;

    /** Updraft holds the creature under the aim high in the air while the page is held, then lets it fall; Downdraft drives it down. */
    private void updraft(ServerLevel level) {
        SpellProgram p = program;
        LivingEntity by = casterEntity(level);
        fxLength = 0;
        fxWidth = 0;
        LivingEntity t = lifted != null && level.getEntity(lifted) instanceof LivingEntity le && le.isAlive() ? le : null;
        if (t == null || (by != null && t.distanceTo(by) > 28)) {
            t = firstAlong(level, p.origin(), p.direction(), 24, 0.9);
            lifted = t == null ? null : t.getUUID();
            if (t != null) liftFrom = t.getY();
        }
        if (t == null) return;
        if (age % 2 == 0) {
            double a = level.random.nextDouble() * Math.PI * 2, rr = t.getBbWidth() * 0.6 + 0.4;
            double vy = p.inverted() ? -0.5 : 0.5;
            level.sendParticles(Drawn.streak(1.1f), t.getX() + Math.cos(a) * rr, t.getY() + t.getBbHeight() * 0.5, t.getZ() + Math.sin(a) * rr, 0, 0, vy, 0, 1);
        }
        if (SpellHits.immovable(t)) return;
        double k = Math.min(1, 1 - t.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE));
        if (k <= 0) return;
        Vec3 v = t.getDeltaMovement();
        if (p.inverted()) {
            if (t.onGround()) {
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1));
                return;
            }
            t.setDeltaMovement(v.x * 0.5, Math.min(v.y, -2.0 * k), v.z * 0.5);
        } else {
            double h = Math.min(16, 4 + 0.3 * p.power() + 2 * p.radius());
            double want = liftFrom + h - t.getY();
            t.setDeltaMovement(v.x * 0.6, Mth.clamp(want * 0.3, -0.2, 0.35) * k + 0.08, v.z * 0.6);
            if (t instanceof ServerPlayer sp) Airborne.hold(sp);
        }
        t.hurtMarked = true;
    }

    private UUID grasped;

    /** Grasping Wind from the hand: pulls the creature under the aim to the witch (reversed: the witch to it). False when nothing is aimed at. */
    private boolean grasp(ServerLevel level) {
        SpellProgram p = program;
        LivingEntity self = casterEntity(level);
        if (self == null) return false;
        LivingEntity t = grasped != null && level.getEntity(grasped) instanceof LivingEntity le && le.isAlive() && le.distanceTo(self) < 20 ? le : null;
        if (t == null) {
            t = firstAlong(level, p.origin(), p.direction(), 14, 0.9);
            grasped = t == null ? null : t.getUUID();
        }
        if (t == null) return false;
        Vec3 line = self.position().subtract(t.position());
        fxLength = (float) line.length();
        if (age % 2 == 0) {
            Vec3 at = t.position().add(line.scale(level.random.nextDouble())).add(0, 1, 0);
            Vec3 v = line.normalize().scale(p.inverted() ? -0.5 : 0.5);
            level.sendParticles(Drawn.streak(1.1f), at.x, at.y, at.z, 0, v.x, v.y, v.z, 1);
        }
        if (p.inverted()) {
            if (line.length() > 2) {
                self.setDeltaMovement(line.normalize().scale(-0.6).add(0, 0.08, 0));
                self.resetFallDistance();
                self.hurtMarked = true;
            }
        } else if (line.length() > 2.2) {
            Vec3 v = SpellHits.shove(t, line.normalize().scale(0.5).add(0, 0.12, 0));
            t.setDeltaMovement(t.getDeltaMovement().scale(0.3).add(v));
            t.hurtMarked = true;
        } else {
            t.setDeltaMovement(t.getDeltaMovement().scale(0.5));
            t.hurtMarked = true;
        }
        return true;
    }

    /** Prism (Light with a Crystal lune): the beam splits into three. */
    private void prism(ServerLevel level) {
        SpellProgram p = program;
        Vec3 side = sideOf(p.direction(), p.normal());
        float len = 0, width = 0;
        for (int k = -1; k <= 1; k++) {
            double a = k * Math.toRadians(14);
            Vec3 d = p.direction().scale(Math.cos(a)).add(side.scale(Math.sin(a))).normalize();
            program = p.withPose(p.origin(), p.normal(), d);
            try {
                beam(level);
            } finally {
                program = p;
            }
            len = Math.max(len, fxLength);
            width = Math.max(width, fxWidth);
        }
        fxLength = len;
        fxWidth = width;
    }

    /** The decoy of a Bird of Light: hostile creatures near it forget their quarry and run after it. */
    private void decoy(ServerLevel level, Vec3 bird) {
        LivingEntity by = casterEntity(level);
        for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(bird, bird).inflate(16), m -> m instanceof Enemy && m.isAlive())) {
            if (SpellHits.spared(m, by) || SpellHits.immovable(m)) continue;
            SpellHits.daze(level, m, by, 20);
            m.getNavigation().moveTo(bird.x, Math.min(bird.y, m.getY() + 2), bird.z, 1.2);
        }
    }

    private static BlockState light(int lvl) {
        return Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, Math.max(0, Math.min(15, lvl)));
    }

    private static void melt(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (s.is(Blocks.SNOW) || s.is(Blocks.POWDER_SNOW)) level.removeBlock(pos, false);
        else if (s.is(Blocks.ICE)) level.setBlock(pos, Blocks.WATER.defaultBlockState(), 3);
        else if (s.is(Blocks.SNOW_BLOCK)) level.removeBlock(pos, false);
    }

    /** Whether water does anything to this block: fire, lava and dry farmland. */
    static boolean wets(BlockState s) {
        return s.is(BlockTags.FIRE) || s.getFluidState().is(Fluids.LAVA) || s.getBlock() instanceof FarmBlock && s.getValue(FarmBlock.MOISTURE) < 7;
    }

    static void douse(ServerLevel level, BlockPos hit, BlockPos front) {
        for (BlockPos bp : new BlockPos[]{hit, front, hit.above()}) {
            BlockState s = level.getBlockState(bp);
            if (s.is(BlockTags.FIRE)) level.removeBlock(bp, false);
            else if (s.getFluidState().is(Fluids.LAVA)) level.setBlock(bp, Blocks.OBSIDIAN.defaultBlockState(), 3);
            else if (s.getBlock() instanceof FarmBlock && s.getValue(FarmBlock.MOISTURE) < 7) level.setBlock(bp, s.setValue(FarmBlock.MOISTURE, 7), 3);
        }
    }

    static void burstParticles(ServerLevel level, Vec3 o, ParticleOptions part, int count, double spread) {
        level.sendParticles(part, o.x, o.y, o.z, count, spread, spread * 0.5, spread, 0.05);
    }
}
