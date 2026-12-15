package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.SpellProgram.Form;
import com.fimkov.witchsatelier.util.TimedBlocks;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Earthworks: the mining glyphs. Every one is the Earth sigil in a ring, and its signs say what the earth does, the same
 * way in each of them, so a witch who has read one page can work out the others:
 * <ul>
 * <li>Crush breaks stone, and how many Crush signs there are says how hard a rock it breaks ({@link #maxHardness});</li>
 * <li>each Column reaches four blocks further in;</li>
 * <li>a Direction steers the bore (a stair), a Bend makes the crushing follow one kind of block round its turns (a
 * vein), Convergence packs loose grains rigid (shoring), a Weave stretches the stone out (the Boulder Stretch Rope);</li>
 * <li>a Collection sends what is broken to the glyph's witch;</li>
 * <li>a bigger ring makes everything wider or longer.</li>
 * </ul>
 * What a mining glyph breaks drops as a plain iron tool would take it, without Fortune or Silk Touch, through the same
 * BlockDropsEvent a hand posts, after the BreakEvent has let the caster break it (claim mods answer there). It never
 * breaks a block with a block entity, an unbreakable block, or one harder than its Crush signs allow. The work is done
 * a few blocks a tick, so a cast never makes a spike, and every cast has a cap.
 */
public final class Mining {
    private Mining() {}

    private static final Set<Form> FORMS = EnumSet.of(Form.BORE, Form.STAIR, Form.VEIN, Form.SHORE, Form.ROPE);

    /** Blocks broken (or changed) at most each tick by one job. */
    static final int PER_TICK = 3;
    public static final int MAX_BORE = 64, MAX_VEIN = 24, MAX_SHORE = 64, MAX_ROPE = 16;
    /** Ring radii (blocks) where a bore widens from a walkway to three across, and to five. */
    public static final double NARROW = 1.1, WIDE = 1.7;
    /** How long a Stretch Rope's ribbon stays before the ground goes back as it was: five minutes. */
    public static final int ROPE_TICKS = 20 * 60 * 5;

    public static boolean handles(Form f) {
        return f != null && FORMS.contains(f);
    }

    /** Whether a glyph of this form works on a surface it is aimed at (all the earthworks, and the plain Crush). */
    public static boolean onSurface(Form f) {
        return handles(f) || f == Form.CRUSH;
    }

    /** The form of an unreversed Earth glyph with Crush signs: a vein with Bends, a stair when steered, a bore with Columns. */
    static Form formOf(GlyphReading r, boolean steered) {
        if (r.has(SignType.BEND)) return Form.VEIN;
        if (steered) return Form.STAIR;
        if (r.has(SignType.COLUMN)) return Form.BORE;
        return Form.CRUSH;
    }

    /** The Crush and Column counts of an earthwork, carried in the program's volley count (see SpellCompiler). */
    static int pack(long crush, long columns) {
        return (int) (Math.min(crush, 15) << 4 | Math.min(columns, 15));
    }

    public static int crushOf(SpellProgram p) {
        return p.bolts() >> 4 & 15;
    }

    public static int columnsOf(SpellProgram p) {
        return p.bolts() & 15;
    }

    /**
     * The hardest block (its destroy time) a glyph with so many Crush signs breaks: one breaks soil, sand and gravel;
     * two stone, its ores and plain deepslate; three the deepslate ores; four obsidian. None breaks without a Crush.
     */
    public static float maxHardness(int crush) {
        return switch (crush) {
            case 0 -> -1;
            case 1 -> 1.0f;
            case 2 -> 3.0f;
            case 3 -> 6.0f;
            default -> 50f;
        };
    }

    /** The tool whose drops a block broken by the spell gives: a plain one of the right kind, iron, or diamond from four Crush signs. */
    public static ItemStack toolFor(BlockState s, int crush) {
        boolean diamond = crush >= 4;
        if (s.is(BlockTags.MINEABLE_WITH_SHOVEL)) return new ItemStack(diamond ? Items.DIAMOND_SHOVEL : Items.IRON_SHOVEL);
        if (s.is(BlockTags.MINEABLE_WITH_AXE)) return new ItemStack(diamond ? Items.DIAMOND_AXE : Items.IRON_AXE);
        if (s.is(BlockTags.MINEABLE_WITH_HOE)) return new ItemStack(diamond ? Items.DIAMOND_HOE : Items.IRON_HOE);
        return new ItemStack(diamond ? Items.DIAMOND_PICKAXE : Items.IRON_PICKAXE);
    }

    // ---- jobs: what a cast is to do, done a few blocks a tick -------------------------------------------------------

    /** One thing to do: break the block at {@code pos} ({@code place} null), or put {@code place} there. */
    private record Step(BlockPos pos, int line, BlockState place, BlockState expect) {}

    private static final class Job {
        final UUID caster;
        final int crush;
        final boolean gather;
        final int cap;
        final Deque<Step> steps = new ArrayDeque<>();
        final Set<Integer> stopped = new HashSet<>();
        final Vec3 along;
        final Form form;
        /** Blocks done each tick: a ribbon unrolls one at a time, a bore crumbles a few. */
        int rate = PER_TICK;
        int done;

        Job(Form form, UUID caster, int crush, boolean gather, int cap, Vec3 along) {
            this.form = form;
            this.caster = caster;
            this.crush = crush;
            this.gather = gather;
            this.cap = cap;
            this.along = along;
        }
    }

    private static final Map<ResourceKey<Level>, List<Job>> JOBS = new HashMap<>();

    public static void register(IEventBus bus) {
        bus.addListener((LevelTickEvent.Post e) -> { if (e.getLevel() instanceof ServerLevel level) tick(level); });
        bus.addListener((LevelEvent.Unload e) -> { if (e.getLevel() instanceof ServerLevel level) JOBS.remove(level.dimension()); });
        com.fimkov.witchsatelier.glyph.page.ToolGlyphs.register(bus);
    }

    /** Whether any earthwork is still at work in this level (for tests). */
    public static boolean busy(ServerLevel level) {
        List<Job> l = JOBS.get(level.dimension());
        return l != null && !l.isEmpty();
    }

    static void tick(ServerLevel level) {
        List<Job> jobs = JOBS.get(level.dimension());
        if (jobs == null || jobs.isEmpty()) return;
        for (var it = jobs.iterator(); it.hasNext(); ) {
            Job job = it.next();
            int n = 0;
            List<BlockPos> removed = new ArrayList<>();
            while (n < job.rate && !job.steps.isEmpty() && job.done < job.cap) {
                Step s = job.steps.poll();
                if (job.stopped.contains(s.line())) continue;
                Outcome o = s.place() == null ? mine(level, s.pos(), job) : place(level, s, job);
                if (o == Outcome.STOP) job.stopped.add(s.line());
                if (o == Outcome.DONE) {
                    n++;
                    job.done++;
                    if (s.place() == null) removed.add(s.pos());
                }
            }
            if (!removed.isEmpty()) GlyphService.onBlocksRemoved(level, removed);
            if (job.steps.isEmpty() || job.done >= job.cap) it.remove();
        }
    }

    private enum Outcome { DONE, PASS, STOP }

    /**
     * Whether a mining spell of that many Crush signs could break this block at all: something there, not fluid, not
     * a block entity, breakable and not too hard. Claims are asked only when it is broken.
     */
    public static boolean breakable(ServerLevel level, BlockPos pos, int crush) {
        BlockState s = level.getBlockState(pos);
        if (s.isAir() || s.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) return false;
        float h = s.getDestroySpeed(level, pos);
        return h >= 0 && h <= maxHardness(crush) && !s.hasBlockEntity();
    }

    private static Outcome mine(ServerLevel level, BlockPos pos, Job job) {
        BlockState s = level.getBlockState(pos);
        // the bore runs on through a cave or a pool: only the rock is broken
        if (s.isAir() || s.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) return Outcome.PASS;
        if (!breakable(level, pos, job.crush)) return Outcome.STOP;
        if (!Earthworks.mayChange(level, pos, job.caster, true)) return Outcome.STOP;
        Entity by = casterOf(level, job.caster);
        ItemStack tool = toolFor(s, job.crush);
        level.levelEvent(2001, pos, Block.getId(s));
        level.setBlock(pos, level.getFluidState(pos).createLegacyBlock(), 3);
        if (!s.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(s)) drop(level, pos, s, by, tool, job.gather);
        Vec3 c = Vec3.atCenterOf(pos);
        level.sendParticles(Drawn.sandCurl(1.4f), c.x, c.y, c.z, 1, 0.2, 0.2, 0.2, 0.01);
        if (level.random.nextInt(3) == 0 && job.along != null) {
            Vec3 v = job.along.scale(0.12);
            level.sendParticles(Drawn.sandStreak(1.2f), c.x, c.y, c.z, 0, v.x, v.y, v.z, 1);
        }
        return Outcome.DONE;
    }

    /**
     * The block's drops as a plain tool takes them, through NeoForge's BlockDropsEvent so loot changes of other mods
     * apply; with a Collection sign they come out at the witch's feet, else where the block was.
     */
    private static void drop(ServerLevel level, BlockPos pos, BlockState s, Entity by, ItemStack tool, boolean gather) {
        if (!level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) return;
        Vec3 at = gather && by != null ? by.position().add(0, 0.3, 0) : Vec3.atCenterOf(pos);
        List<ItemEntity> items = new ArrayList<>();
        for (ItemStack st : Block.getDrops(s, level, pos, null, by, tool)) {
            if (st.isEmpty()) continue;
            ItemEntity ie = new ItemEntity(level, at.x + (gather ? 0 : level.random.nextGaussian() * 0.1), at.y - 0.125,
                    at.z + (gather ? 0 : level.random.nextGaussian() * 0.1), st);
            ie.setDefaultPickUpDelay();
            if (gather) ie.setNoPickUpDelay();
            items.add(ie);
        }
        BlockDropsEvent e = new BlockDropsEvent(level, pos, s, null, items, by, tool);
        NeoForge.EVENT_BUS.post(e);
        if (e.isCanceled()) return;
        for (ItemEntity ie : e.getDrops()) level.addFreshEntity(ie);
        s.spawnAfterBreak(level, pos, tool, false);
        if (e.getDroppedExperience() > 0) ExperienceOrb.award(level, at, e.getDroppedExperience());
    }

    private static Outcome place(ServerLevel level, Step s, Job job) {
        BlockState now = level.getBlockState(s.pos());
        if (job.form == Form.SHORE) {
            if (now != s.expect() || now.hasBlockEntity()) return Outcome.PASS;
            if (!Earthworks.mayChange(level, s.pos(), job.caster, false)) return Outcome.PASS;
            level.setBlock(s.pos(), s.place(), 3);
            level.levelEvent(2001, s.pos(), Block.getId(now));
            Vec3 c = Vec3.atCenterOf(s.pos());
            level.sendParticles(Drawn.sandCurl(1.1f), c.x, c.y, c.z, 1, 0.25, 0.25, 0.25, 0.005);
            return Outcome.DONE;
        }
        // the Stretch Rope: the ribbon only goes out over air and water and lava; stone in the way ends it
        if (!now.canBeReplaced()) return job.done > 0 ? Outcome.STOP : Outcome.PASS;
        if (!Earthworks.mayChange(level, s.pos(), job.caster, false)) return Outcome.STOP;
        TimedBlocks.set(level, s.pos(), s.place(), ROPE_TICKS);
        Vec3 c = Vec3.atCenterOf(s.pos());
        level.playSound(null, c.x, c.y, c.z, SoundEvents.DRIPSTONE_BLOCK_PLACE, SoundSource.BLOCKS, 0.8f, 0.7f + 0.05f * job.done);
        if (job.along != null) {
            Vec3 v = job.along.scale(0.15);
            level.sendParticles(Drawn.sandStreak(1.4f), c.x, c.y + 0.5, c.z, 0, v.x, v.y, v.z, 1);
        }
        return Outcome.DONE;
    }

    private static Entity casterOf(ServerLevel level, UUID caster) {
        if (caster == null) return null;
        Entity p = level.getPlayerByUUID(caster);
        return p != null ? p : level.getEntity(caster);
    }

    private static void queue(ServerLevel level, Job job) {
        if (job.steps.isEmpty()) return;
        JOBS.computeIfAbsent(level.dimension(), k -> new ArrayList<>()).add(job);
    }

    // ---- casting -----------------------------------------------------------------------------------------------------

    /** Starts the earthwork of a spell whose ring has just closed on a surface. */
    static void cast(ServerLevel level, ActiveSpell spell) {
        SpellProgram p = spell.program;
        SurfacePlane plane = spell.plane;
        Vec3 o = p.origin();
        if (plane == null) {
            GlyphService.fizzle(level, o, spell.frame, 0.35);
            return;
        }
        level.playSound(null, o.x, o.y, o.z, ModSounds.ELEMENT_EARTH.get(), SoundSource.BLOCKS, 0.9f, 0.8f);
        Job job = switch (p.form()) {
            case BORE -> bore(level, spell);
            case STAIR -> stair(level, spell);
            case VEIN -> vein(level, spell);
            case SHORE -> shore(level, spell);
            case ROPE -> rope(level, spell);
            default -> null;
        };
        if (job == null || job.steps.isEmpty()) {
            GlyphService.fizzle(level, o, plane, 0.35);
            return;
        }
        if (job.form != Form.SHORE && job.form != Form.ROPE)
            level.playSound(null, o.x, o.y, o.z, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 1.2f, 0.6f);
        LogUtils.getLogger().debug("[earth] {} at {}: {} steps, crush {}", job.form, o, job.steps.size(), job.crush);
        queue(level, job);
    }

    /** The block the glyph lies on: the one behind the surface at its middle. */
    private static BlockPos under(SurfacePlane plane, Vec3 origin) {
        Pt c = plane.toUV(origin);
        return plane.blockAt(c.x(), c.y());
    }

    /**
     * The cross-section a bore opens in a wall, as offsets (across, up) from the block under the glyph: under
     * {@link #NARROW} blocks of radius a walkway one wide and two high (the block under the glyph and the one below it,
     * or above it when the glyph is at its witch's feet), to {@link #WIDE} three by three, larger five by five with the
     * corners left.
     */
    private static List<int[]> section(double r, boolean feet) {
        List<int[]> out = new ArrayList<>();
        if (r < NARROW) {
            out.add(new int[]{0, 0});
            out.add(new int[]{0, feet ? 1 : -1});
            return out;
        }
        int h = r < WIDE ? 1 : 2;
        for (int a = -h; a <= h; a++) for (int b = -h; b <= h; b++) {
            if (h == 2 && Math.abs(a) == 2 && Math.abs(b) == 2) continue;
            out.add(new int[]{a, b});
        }
        return out;
    }

    /** Two unit directions lying in the plane of a face: across it and up it (up the wall; for a floor or ceiling, north). */
    private static Direction[] axes(Direction face) {
        if (face.getAxis().isHorizontal()) return new Direction[]{face.getClockWise(), Direction.UP};
        return new Direction[]{Direction.EAST, Direction.NORTH};
    }

    private static boolean atFeet(ServerLevel level, UUID caster, BlockPos b) {
        Entity e = casterOf(level, caster);
        return e != null && e.blockPosition().getY() == b.getY();
    }

    private static Job bore(ServerLevel level, ActiveSpell spell) {
        SpellProgram p = spell.program;
        Direction face = spell.plane.face(), in = face.getOpposite();
        BlockPos base = under(spell.plane, p.origin());
        Direction[] ax = axes(face);
        int depth = Math.min(16, 4 * Math.max(1, columnsOf(p)));
        boolean wall = face.getAxis().isHorizontal();
        List<int[]> cells = section(p.radius(), wall && atFeet(level, spell.caster, base));
        if (!wall && p.radius() < NARROW) cells = List.<int[]>of(new int[]{0, 0});
        Job job = new Job(Form.BORE, spell.caster, crushOf(p), p.has(SpellProgram.GATHER), MAX_BORE, Vec3.atLowerCornerOf(in.getNormal()));
        for (int k = 0; k < depth; k++) {
            for (int i = 0; i < cells.size(); i++) {
                int[] c = cells.get(i);
                job.steps.add(new Step(base.relative(ax[0], c[0]).relative(ax[1], c[1]).relative(in, k).immutable(), i, null, null));
            }
        }
        return job;
    }

    private static Job stair(ServerLevel level, ActiveSpell spell) {
        SpellProgram p = spell.program;
        Direction face = spell.plane.face();
        BlockPos base = under(spell.plane, p.origin());
        Vec3 steer = p.direction();
        Direction fwd, vert;
        BlockPos feet;
        if (face.getAxis().isHorizontal()) {
            fwd = face.getOpposite();
            vert = steer != null && steer.y > 0.3 ? Direction.UP : Direction.DOWN;
            // the stair starts at its witch's feet when the glyph is beside them, else at the lower of the two blocks
            feet = atFeet(level, spell.caster, base) ? base : base.below();
        } else {
            Vec3 flat = steer == null ? Vec3.ZERO : new Vec3(steer.x, 0, steer.z);
            fwd = flat.lengthSqr() < 1e-4 ? Direction.NORTH : Direction.getNearest(flat.x, 0, flat.z);
            vert = face == Direction.DOWN ? Direction.UP : Direction.DOWN;
            feet = base;
        }
        int steps = Math.min(16, 4 + 4 * columnsOf(p));
        boolean wide = p.radius() >= NARROW;
        Direction side = fwd.getClockWise();
        Vec3 along = Vec3.atLowerCornerOf(fwd.getNormal()).add(Vec3.atLowerCornerOf(vert.getNormal())).normalize();
        Job job = new Job(Form.STAIR, spell.caster, crushOf(p), p.has(SpellProgram.GATHER), MAX_BORE, along);
        int line = 0;
        for (int k = 0; k < steps; k++) {
            BlockPos at = feet.relative(fwd, k).relative(vert, k);
            for (int w = wide ? -1 : 0; w <= (wide ? 1 : 0); w++) {
                // three high, so a witch walking it does not knock her head as she steps down
                for (int y = 0; y < 3; y++) job.steps.add(new Step(at.relative(side, w).above(y).immutable(), line++, null, null));
            }
        }
        return job;
    }

    private static Job vein(ServerLevel level, ActiveSpell spell) {
        SpellProgram p = spell.program;
        BlockPos seed = under(spell.plane, p.origin());
        BlockState kind = level.getBlockState(seed);
        int crush = crushOf(p);
        if (!breakable(level, seed, crush)) return null;
        int cap = (int) Math.max(8, Math.min(MAX_VEIN, Math.round(10 + 10 * p.radius())));
        Block block = kind.getBlock();
        // outward from the glyph through every block of its kind touching the last, by faces, edges and corners
        List<BlockPos> found = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> open = new ArrayDeque<>();
        open.add(seed);
        seen.add(seed);
        while (!open.isEmpty() && found.size() < cap) {
            BlockPos at = open.poll();
            found.add(at);
            List<BlockPos> next = new ArrayList<>();
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dy == 0 && dz == 0) continue;
                BlockPos q = at.offset(dx, dy, dz);
                if (seed.distManhattan(q) > 24 || !seen.add(q)) continue;
                if (level.getBlockState(q).is(block)) next.add(q);
            }
            next.sort(Comparator.comparingDouble(q -> q.distSqr(seed)));
            open.addAll(next);
        }
        Job job = new Job(Form.VEIN, spell.caster, crush, p.has(SpellProgram.GATHER), cap, null);
        for (int i = 0; i < found.size(); i++) job.steps.add(new Step(found.get(i), i, null, null));
        Vec3 c = Vec3.atCenterOf(seed);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 0.8f, 0.7f);
        return job;
    }

    /** The rigid kind a loose falling block is packed into, or null for none. */
    public static BlockState compacted(BlockState s) {
        if (s.hasBlockEntity() || !(s.getBlock() instanceof FallingBlock)) return null;
        if (s.is(Blocks.SAND)) return Blocks.SANDSTONE.defaultBlockState();
        if (s.is(Blocks.RED_SAND)) return Blocks.RED_SANDSTONE.defaultBlockState();
        if (s.is(Blocks.GRAVEL)) return Blocks.COBBLESTONE.defaultBlockState();
        if (s.getBlock() instanceof ConcretePowderBlock) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
            ResourceLocation to = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath().replace("_powder", ""));
            Block b = BuiltInRegistries.BLOCK.get(to);
            return b == Blocks.AIR ? null : b.defaultBlockState();
        }
        return null;
    }

    private static Job shore(ServerLevel level, ActiveSpell spell) {
        SpellProgram p = spell.program;
        Vec3 o = p.origin();
        double reach = Math.max(2, Math.min(6, 2 + 2 * p.radius()));
        BlockPos c = BlockPos.containing(o);
        int R = (int) Math.ceil(reach);
        List<BlockPos> loose = new ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-R, -R, -R), c.offset(R, R, R))) {
            if (Vec3.atCenterOf(q).distanceTo(o) > reach + 0.5) continue;
            if (compacted(level.getBlockState(q)) != null) loose.add(q.immutable());
        }
        loose.sort(Comparator.comparingDouble(q -> Vec3.atCenterOf(q).distanceToSqr(o)));
        Job job = new Job(Form.SHORE, spell.caster, 0, false, MAX_SHORE, null);
        for (int i = 0; i < loose.size(); i++) {
            BlockState s = level.getBlockState(loose.get(i));
            job.steps.add(new Step(loose.get(i), i, compacted(s), s));
        }
        level.playSound(null, o.x, o.y, o.z, ModSounds.SEAL_RESTORE.get(), SoundSource.BLOCKS, 0.7f, 0.8f);
        return job;
    }

    private static Job rope(ServerLevel level, ActiveSpell spell) {
        SpellProgram p = spell.program;
        Direction face = spell.plane.face();
        BlockPos from = under(spell.plane, p.origin());
        BlockState stone = Earthworks.conjured(level.getBlockState(from), Blocks.STONE.defaultBlockState());
        Direction d;
        if (face.getAxis().isHorizontal()) d = face;
        else {
            Entity e = casterOf(level, spell.caster);
            Vec3 look = e instanceof LivingEntity le ? le.getLookAngle() : Vec3.ZERO;
            d = Math.abs(look.x) + Math.abs(look.z) < 1e-3 ? Direction.NORTH : Direction.getNearest(look.x, 0, look.z);
        }
        int length = (int) Math.max(6, Math.min(MAX_ROPE, Math.round(6 + 6 * p.radius())));
        Job job = new Job(Form.ROPE, spell.caster, 0, false, length, Vec3.atLowerCornerOf(d.getNormal()));
        for (int k = 1; k <= length + 8; k++) job.steps.add(new Step(from.relative(d, k).immutable(), 0, stone, null));
        job.rate = 1;
        return job;
    }
}
