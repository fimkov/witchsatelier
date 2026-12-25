package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.block.CloudBlock;
import com.fimkov.witchsatelier.block.CloudBlockEntity;
import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.util.TimedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tetia's Cloud: a warm cloud that swells up over its ring, to stand, fall and sleep on. The glyph is the canon Billowing
 * Collection, a Billowing sign in the middle of Collection signs, which makes a cloud of whatever it gathers (here, air).
 * <p>
 * The cloud is a round of invisible {@link CloudBlock}s, laid only where there was air, each kept in {@link TimedBlocks}
 * while the glyph is whole: a server that stops or crashes leaves none behind, and the glyph swells the cloud again when
 * it is lit on the next load. It grows and thins a few sixteenths at a time, so whoever is on it is carried up and let
 * down, never dropped.
 * <p>
 * <b>For a large sleeper</b> (a dragon put to bed): find a cloud with {@link #nearest}, ask it for a {@link #restingPlace},
 * and once there call {@link #welcome}. The client dents the cloud under any body by its size by itself. A guest that is a
 * {@link Guest} is told when the cloud thins away under it.
 */
public final class CloudBed {
    /** A creature that has lain down on a cloud and wants to know when it is gone. */
    public interface Guest {
        void cloudGone(CloudBed bed);
    }

    private static final Map<ResourceKey<Level>, List<CloudBed>> ALL = new HashMap<>();

    /** Ticks between two steps of swelling or thinning, between two looks for gaps to fill, and before a refused place is asked for again. */
    private static final int STEP = 2, UPKEEP = 40, ASK_AGAIN = 6000;
    /** How long the drawn cloud takes to thin away; its heart stays that long. */
    public static final int THIN_TICKS = 34;
    /** Sixteenths a layer holds: as high as a bed, so it can be stepped onto and slept on. */
    private static final int LAYER = 9;
    private static final double TWO_LAYERS = 3;

    private static final class Column {
        final int x, z, full;
        final double reach;
        int now, want;

        Column(int x, int z, int full, double reach) {
            this.x = x;
            this.z = z;
            this.full = full;
            this.reach = reach;
        }
    }

    private final ServerLevel level;
    private final Vec3 centre;
    private final double radius;
    private final int floor, cornerX, cornerZ, half;
    private final Map<Long, Column> columns = new HashMap<>();
    /** The blocks of this cloud. */
    private final Set<BlockPos> laid = new HashSet<>();
    private final Set<Long> granted = new HashSet<>();
    private final Map<Long, Long> refused = new HashMap<>();
    private final Set<UUID> guests = new HashSet<>();
    private final UUID caster;
    /** A glyph lit again by itself (after a load): whoever drew it had leave then, and need not be here now. */
    private final boolean relit;
    private final long seed;
    private BlockPos heart;
    private boolean thinning, gone;
    private long since;
    private int age;

    /** Whether that spell is Tetia's Cloud. */
    public static boolean asked(SpellProgram p) {
        return p.element() == null && p.centerSign() == SignType.BILLOWING && p.has(SpellProgram.GATHER);
    }

    /** How far a cloud reaches from its middle, by the radius of its ring. */
    public static double reach(double ring) {
        return Mth.clamp(1.1 + ring * 1.1, 1.5, ServerConfig.get(ServerConfig.CLOUD_MAX_RADIUS));
    }

    private CloudBed(ServerLevel level, Vec3 centre, int floor, double radius, UUID caster, boolean relit) {
        this.level = level;
        this.centre = centre;
        this.floor = floor;
        this.radius = radius;
        this.caster = caster;
        this.relit = relit;
        this.half = (int) Math.ceil(radius);
        this.cornerX = Mth.floor(centre.x) - half;
        this.cornerZ = Mth.floor(centre.z) - half;
        this.seed = BlockPos.containing(centre).asLong() * 0x9E3779B97F4A7C15L;
        for (int x = cornerX; x <= cornerX + 2 * half; x++) for (int z = cornerZ; z <= cornerZ + 2 * half; z++) {
            double d = Math.hypot(x + 0.5 - centre.x, z + 0.5 - centre.z), edge = radius - d;
            if (edge < 0.05) continue;
            int full = radius < TWO_LAYERS || edge < 1.05 ? LAYER : edge < 1.95 ? 2 * LAYER : 16 + LAYER;
            columns.put(key(x, z), new Column(x, z, full, d));
        }
    }

    /**
     * A cloud over a glyph at {@code origin} facing {@code normal}: on a floor over the ring, on a wall standing out from it,
     * under a ceiling a little below it, with room to lie there. {@code relit}: at once and whole, as it was.
     */
    public static CloudBed grow(ServerLevel level, Vec3 origin, Vec3 normal, double ring, UUID caster, boolean relit) {
        double r = reach(ring);
        Vec3 at = origin.add(normal.scale(0.3));
        int floor = Mth.floor(at.y);
        if (normal.y < -0.5) {
            for (int k = 0; k < 2 && level.getBlockState(BlockPos.containing(at.x, floor - 1, at.z)).isAir(); k++) floor--;
        } else if (normal.y < 0.5) {
            at = origin.add(normal.scale(r + 0.05));
        }
        Vec3 centre = new Vec3(at.x, floor, at.z);
        List<CloudBed> all = ALL.computeIfAbsent(level.dimension(), k -> new ArrayList<>());
        // the same glyph read again while its cloud still thins: that cloud swells back
        for (CloudBed b : all) {
            if (b.gone || !b.thinning || b.centre.distanceToSqr(centre) > 0.01 || Math.abs(b.radius - r) > 0.3) continue;
            b.thinning = false;
            // it swells on from what is left of it, and one read again at once does not stir
            b.since = level.getGameTime() - (b.age <= 6 ? 200 : Math.round(10f * (THIN_TICKS - b.age) / THIN_TICKS));
            b.survey();
            b.tell();
            return b;
        }
        CloudBed bed = new CloudBed(level, centre, floor, r, caster, relit);
        bed.since = relit ? level.getGameTime() - 200 : level.getGameTime();
        all.add(bed);
        bed.survey();
        if (relit) while (bed.step()) { /* whole at once */ }
        else bed.step();
        if (!relit && !bed.laid.isEmpty()) {
            level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1f, 0.5f);
            level.playSound(null, centre.x, centre.y, centre.z, ModSounds.CLOTH_RUSTLE.get(), SoundSource.BLOCKS, 0.7f, 0.6f);
        }
        return bed;
    }

    private static long key(int x, int z) {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    // ---- laying ---------------------------------------------------------------------------------------------------------

    /** Sets one block of a cloud and keeps it in the saved list of conjured blocks. */
    public static void put(ServerLevel level, BlockPos pos, BlockState s) {
        level.setBlock(pos, s, Block.UPDATE_CLIENTS);
        TimedBlocks.release(level, pos);
        TimedBlocks.hold(level, pos, s, Blocks.AIR.defaultBlockState());
    }

    private boolean mine(BlockPos pos) {
        return laid.contains(pos) && level.isLoaded(pos) && level.getBlockState(pos).is(ModBlocks.CLOUD.get());
    }

    /** Whether the cloud may fill that block: it is its own already, or it is air and the claims there allow it. */
    private boolean open(BlockPos pos) {
        if (!level.isLoaded(pos) || level.isOutsideBuildHeight(pos)) return false;
        if (mine(pos)) return true;
        if (!level.getBlockState(pos).isAir()) return false;
        long key = pos.asLong(), now = level.getGameTime();
        if (granted.contains(key)) return true;
        Long no = refused.get(key);
        if (no != null && now - no < ASK_AGAIN) return false;
        boolean away = caster != null && level.getPlayerByUUID(caster) == null && level.getEntity(caster) == null;
        if (away ? relit : Earthworks.mayChange(level, pos, caster, false)) {
            granted.add(key);
            refused.remove(key);
            return true;
        }
        refused.put(key, now);
        return false;
    }

    /** Something low and dry the cloud can lie over without touching it: a plate, a carpet, grass. */
    private boolean low(BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        BlockState s = level.getBlockState(pos);
        if (s.isAir() || !s.getFluidState().isEmpty() || s.is(ModBlocks.CLOUD.get())) return false;
        VoxelShape c = s.getCollisionShape(level, pos);
        return c.isEmpty() || c.max(Direction.Axis.Y) <= 0.5;
    }

    private boolean stands(Column c) {
        BlockPos at = new BlockPos(c.x, floor, c.z);
        if (!level.isLoaded(at)) return false;
        return open(at) || (low(at) && open(at.above()));
    }

    /**
     * Which columns the cloud fills now: those it can, joined side by side to its middle, so it never comes out on the
     * other side of a wall. Tells the client when that changed.
     */
    private void survey() {
        Set<Column> stand = new HashSet<>();
        Column from = null;
        for (Column c : columns.values()) {
            if (!stands(c)) continue;
            stand.add(c);
            if (from == null || c.reach < from.reach) from = c;
        }
        // a column that does not reach the middle has something in the way there
        if (from != null && from.reach > 1.3) from = null;
        Set<Column> joined = new HashSet<>();
        ArrayDeque<Column> q = new ArrayDeque<>();
        if (from != null) { joined.add(from); q.add(from); }
        while (!q.isEmpty()) {
            Column c = q.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                Column n = columns.get(key(c.x + d.getStepX(), c.z + d.getStepZ()));
                if (n != null && stand.contains(n) && joined.add(n)) q.add(n);
            }
        }
        boolean changed = false;
        for (Column c : columns.values()) {
            int want = !joined.contains(c) ? 0 : c.full <= 16 || open(new BlockPos(c.x, floor + 1, c.z)) ? c.full : LAYER;
            changed |= want != c.want;
            c.want = want;
            if (want == 0) c.now = 0;
            // something took its block away (a piston, a blast): it swells there again
            if (c.now > 0 && !mine(new BlockPos(c.x, floor, c.z)) && !mine(new BlockPos(c.x, floor + 1, c.z))) c.now = 0;
        }
        for (BlockPos p : List.copyOf(laid)) {
            Column c = columns.get(key(p.getX(), p.getZ()));
            if (level.isLoaded(p) && !level.getBlockState(p).is(ModBlocks.CLOUD.get())) forget(p);
            else if (c == null || c.want == 0) clear(p);
        }
        if (heart != null && !laid.contains(heart)) { heart = null; changed = true; }
        if (changed) tell();
    }

    /** One step nearer to the height each column wants; whether anything moved. */
    private boolean step() {
        boolean moved = false;
        for (Column c : columns.values()) {
            int want = thinning ? 0 : c.want;
            if (c.now == want) continue;
            // it swells from its middle outwards
            if (!thinning && !settled() && age < c.reach * 2.2) { moved = true; continue; }
            int by = thinning && c.full <= 16 ? 1 : 2;
            c.now = c.now < want ? Math.min(want, c.now + by) : Math.max(want, c.now - by);
            lay(c);
            moved = true;
        }
        if (moved && !thinning) lift();
        return moved;
    }

    /** Whether it has done swelling. */
    public boolean risen() {
        return level.getGameTime() - since >= 40;
    }

    private boolean settled() {
        return level.getGameTime() - since >= 100;
    }

    private void lay(Column c) {
        BlockPos at = new BlockPos(c.x, floor, c.z), up = at.above();
        int high = c.now - 16;
        if (open(at)) {
            set(at, Math.min(16, c.now), false);
            if (high > 0 && open(up)) set(up, high, false);
            else clear(up);
        } else if (low(at) && open(up)) {
            set(up, high > 0 ? high : c.now, high <= 0);
        }
    }

    private void set(BlockPos pos, int top, boolean hanging) {
        if (top <= 0) {
            if (pos.equals(heart) && thinning) top = 1;
            else { clear(pos); return; }
        }
        // a cloud that thins never takes a place anew
        if (thinning && !mine(pos)) { clear(pos); return; }
        BlockState was = level.getBlockState(pos);
        BlockState s = (was.is(ModBlocks.CLOUD.get()) ? was : ModBlocks.CLOUD.get().defaultBlockState())
                .setValue(CloudBlock.TOP, top).setValue(CloudBlock.HANGING, hanging);
        boolean first = heart == null;
        if (first) {
            heart = pos.immutable();
            s = s.setValue(CloudBlock.HEART, true);
        }
        laid.add(pos.immutable());
        if (was != s) put(level, pos, s);
        if (first) tell();
    }

    private void clear(BlockPos pos) {
        if (!laid.contains(pos)) return;
        if (!level.isLoaded(pos)) TimedBlocks.clear(level, pos);
        else if (level.getBlockState(pos).is(ModBlocks.CLOUD.get())) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        forget(pos);
    }

    private void forget(BlockPos pos) {
        laid.remove(pos);
        if (level.isLoaded(pos)) TimedBlocks.release(level, pos);
        if (pos.equals(heart)) heart = null;
    }

    /** Tells the client what the cloud is like now. */
    private void tell() {
        if (heart == null || !level.isLoaded(heart) || !(level.getBlockEntity(heart) instanceof CloudBlockEntity be)) return;
        int w = 2 * half + 1;
        byte[] tops = new byte[w * w];
        for (Column c : columns.values()) tops[(c.z - cornerZ) * w + c.x - cornerX] = (byte) c.want;
        be.shape(centre, (float) radius, floor, cornerX, cornerZ, half, tops, seed, thinning ? CloudBlockEntity.THINNING : CloudBlockEntity.SWELLING, since);
    }

    /** The space the cloud and those on it take. */
    private AABB space() {
        return new AABB(centre.x - radius - 1, floor - 0.5, centre.z - radius - 1, centre.x + radius + 1, floor + 3, centre.z + radius + 1);
    }

    /** Bodies in the swelling cloud are carried up with it. */
    private void lift() {
        for (Entity e : level.getEntities((Entity) null, space(), e -> !e.isSpectator() && !e.noPhysics && !e.isPassenger())) {
            double top = topUnder(e.getBoundingBox());
            double by = top - e.getY();
            if (by <= 1e-4 || by > 0.8) continue;
            if (!level.noCollision(e, e.getBoundingBox().move(0, by, 0).deflate(1e-3))) continue;
            e.resetFallDistance();
            if (e instanceof ServerPlayer p) {
                if (p.connection != null) p.connection.teleport(p.getX(), p.getY() + by, p.getZ(), p.getYRot(), p.getXRot(), RelativeMovement.ALL);
                else p.setPos(p.getX(), p.getY() + by, p.getZ());
            } else e.setPos(e.getX(), e.getY() + by, e.getZ());
        }
    }

    /** The highest the cloud holds now under that box, in the world. */
    private double topUnder(AABB box) {
        double top = Double.NEGATIVE_INFINITY;
        for (int x = Mth.floor(box.minX + 1e-4); x <= Mth.floor(box.maxX - 1e-4); x++)
            for (int z = Mth.floor(box.minZ + 1e-4); z <= Mth.floor(box.maxZ - 1e-4); z++) {
                Column c = columns.get(key(x, z));
                if (c != null && c.now > 0) top = Math.max(top, floor + c.now / 16.0);
            }
        return top;
    }

    // ---- its life ------------------------------------------------------------------------------------------------------

    public static void tick(ServerLevel level) {
        List<CloudBed> all = ALL.get(level.dimension());
        if (all == null || all.isEmpty()) return;
        for (CloudBed b : List.copyOf(all)) b.tick();
        all.removeIf(b -> b.gone);
    }

    private void tick() {
        if (gone) return;
        if (!thinning && !level.shouldTickBlocksAt(BlockPos.containing(centre))) return;
        // everyone has gone and its chunk with them: nobody is left to let down, and no chunk is loaded for it
        if (thinning && !level.isLoaded(BlockPos.containing(centre))) { end(); return; }
        age++;
        if (age % STEP == 0) step();
        if (thinning) {
            if (age >= THIN_TICKS) end();
            return;
        }
        // at first often: another cloud may still be thinning where this one goes
        if ((age + (seed >>> 40 & 1023)) % (settled() ? UPKEEP : 10) == 0) {
            survey();
            if (heart == null) reheart();
            guests.removeIf(id -> level.getEntity(id) == null);
        }
    }

    /** The block that was the heart is gone: another takes its place. */
    private void reheart() {
        for (BlockPos p : laid) {
            if (!mine(p)) continue;
            heart = p;
            put(level, p, level.getBlockState(p).setValue(CloudBlock.HEART, true));
            tell();
            return;
        }
    }

    /** The glyph is broken: the cloud wakes its sleepers, lets everyone down and thins away. */
    public void thin() {
        if (thinning || gone) return;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, space(), LivingEntity::isSleeping)) {
            if (!laid.contains(e.getSleepingPos().orElse(null))) continue;
            if (e instanceof Player p) p.stopSleepInBed(true, true);
            else e.stopSleeping();
        }
        for (UUID id : List.copyOf(guests)) if (level.getEntity(id) instanceof Guest g) g.cloudGone(this);
        guests.clear();
        thinning = true;
        age = 0;
        since = level.getGameTime();
        if (laid.isEmpty()) { end(); return; }
        tell();
        level.playSound(null, centre.x, centre.y, centre.z, ModSounds.CLOTH_RUSTLE.get(), SoundSource.BLOCKS, 0.6f, 1.3f);
    }

    private void end() {
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, space())) e.resetFallDistance();
        for (BlockPos p : List.copyOf(laid)) clear(p);
        gone = true;
    }

    /** The level stops or unloads: its conjured blocks are put back by {@link TimedBlocks}, here they are only forgotten. */
    public static void clearLevel(ServerLevel level) {
        ALL.remove(level.dimension());
    }

    // ---- lying on it ---------------------------------------------------------------------------------------------------

    public Vec3 centre() { return centre; }
    public double radius() { return radius; }
    /** Whether the cloud still holds, and will go on holding. */
    public boolean whole() { return !thinning && !gone; }
    /** How many blocks it has laid. */
    public int size() { return laid.size(); }

    public static CloudBed at(ServerLevel level, BlockPos pos) {
        for (CloudBed b : ALL.getOrDefault(level.dimension(), List.of())) if (!b.gone && b.laid.contains(pos)) return b;
        return null;
    }

    /** The nearest whole cloud within {@code range} of {@code from} that reaches at least {@code radius} from its middle, or null. */
    public static CloudBed nearest(ServerLevel level, Vec3 from, double range, double radius) {
        CloudBed best = null;
        double near = range * range;
        for (CloudBed b : ALL.getOrDefault(level.dimension(), List.of())) {
            double d = b.centre.distanceToSqr(from);
            if (!b.whole() || b.radius < radius || b.laid.isEmpty() || d > near) continue;
            near = d;
            best = b;
        }
        return best;
    }

    /** Where a body of that size lies in the middle of the cloud, on top of it; null when it is too broad for it or there is no room. */
    public Vec3 restingPlace(EntityDimensions size) {
        if (!whole() || size.width() > radius * 2) return null;
        AABB box = size.makeBoundingBox(centre);
        double top = topUnder(box);
        if (!Double.isFinite(top)) return null;
        Vec3 at = new Vec3(centre.x, top, centre.z);
        return level.noCollision(size.makeBoundingBox(at).deflate(1e-3)) ? at : null;
    }

    /** Notes a creature that has lain down here, so it is told when the cloud goes. */
    public void welcome(Entity guest) {
        guests.add(guest.getUUID());
    }

    public void farewell(Entity guest) {
        guests.remove(guest.getUUID());
    }

    private record Place(BlockPos head, Direction facing) {}

    /**
     * Puts a player to sleep here, by the rules of any bed: at night or in a storm, with no monsters by, and not where beds
     * do not work (there nothing happens; a cloud does not blow up). The head goes where the player looks. A cloud lasts
     * no longer than its ink, so it never becomes the place its sleeper wakes up in after death.
     */
    public void lieDown(Player player, Vec3 at) {
        if (!whole()) return;
        Place p = place(player, at);
        if (p == null) {
            player.displayClientMessage(Player.BedSleepingProblem.OBSTRUCTED.getMessage(), true);
            return;
        }
        put(level, p.head, level.getBlockState(p.head).setValue(CloudBlock.FACING, p.facing));
        player.startSleepInBed(p.head).ifLeft(no -> {
            if (no.getMessage() != null) player.displayClientMessage(no.getMessage(), true);
        });
    }

    private Place place(Player player, Vec3 at) {
        int high = 0;
        for (Column c : columns.values()) high = Math.max(high, c.now);
        Set<BlockPos> taken = new HashSet<>();
        for (BlockPos b : laid) {
            BlockState s = level.getBlockState(b);
            if (!s.is(ModBlocks.CLOUD.get()) || !s.getValue(CloudBlock.OCCUPIED)) continue;
            taken.add(b);
            taken.add(b.relative(s.getValue(CloudBlock.FACING).getOpposite()));
        }
        Direction first = player.getDirection();
        for (Direction d : new Direction[]{first, first.getOpposite(), first.getClockWise(), first.getCounterClockWise()}) {
            Place best = null;
            double near = Double.MAX_VALUE;
            for (Column c : columns.values()) {
                BlockPos head = bedTop(c, high), foot = head == null ? null : bedTop(columns.get(key(c.x - d.getStepX(), c.z - d.getStepZ())), high);
                if (foot == null || taken.contains(head) || taken.contains(foot)) continue;
                if (!level.getBlockState(head.above()).isAir() || !level.getBlockState(foot.above()).isAir()) continue;
                Vec3 hc = Vec3.atBottomCenterOf(head), mid = hc.subtract(d.getStepX() * 0.5, 0, d.getStepZ() * 0.5);
                if (Math.abs(player.getX() - hc.x) > 3 || Math.abs(player.getZ() - hc.z) > 3 || Math.abs(player.getY() - hc.y) > 2) continue;
                double dist = Math.hypot(mid.x - at.x, mid.z - at.z) + 0.8 * Math.hypot(mid.x - centre.x, mid.z - centre.z);
                if (dist < near) { near = dist; best = new Place(head, d); }
            }
            if (best != null) return best;
        }
        return null;
    }

    /** The top block of a column, if a sleeper can lie on it: as high as the cloud gets, and not hung over something. */
    private BlockPos bedTop(Column c, int high) {
        if (c == null || c.now != high || c.now % 16 != LAYER) return null;
        BlockPos at = new BlockPos(c.x, floor + (c.now > 16 ? 1 : 0), c.z);
        return mine(at) && !level.getBlockState(at).getValue(CloudBlock.HANGING) ? at : null;
    }
}
