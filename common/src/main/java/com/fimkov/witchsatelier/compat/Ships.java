package com.fimkov.witchsatelier.compat;

import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;
import java.util.function.UnaryOperator;

public final class Ships {
    private Ships() {}

    /** Where a ship's blocks are seen: they are kept in a plot far off. Each gives null for a place on no ship. */
    public interface Frames {
        UnaryOperator<Vec3> toWorld(Level level, BlockPos pos, float partialTick);

        UnaryOperator<Vec3> toWorldDirection(Level level, BlockPos pos, float partialTick);

        UnaryOperator<Vec3> toPlot(Level level, BlockPos pos, float partialTick, boolean direction);

        /** Carries a point riding the ship that keeps {@code pos} from where it was a tick ago to where it is now. */
        UnaryOperator<Vec3> step(Level level, BlockPos pos);

        /** What of its speed through the world {@code e}'s own movement leaves out: that of the ship it rides, or left. */
        Vec3 drift(Entity e);

        /** From now on {@code e} goes along with the ship that keeps {@code pos}, or with none (null). */
        void ride(Entity e, BlockPos pos);

        /** Whether {@code p}'s client has the ship that keeps {@code pos}. */
        boolean sentTo(ServerPlayer p, BlockPos pos);

        /** {@code p} was just told where in the world she is: tells her client where on her ship that is, if she rides one. */
        void tellPlace(ServerPlayer p);
    }

    /** Set where a mod with ships is installed; null without one. */
    public static Frames frames;

    public static final Predicate<SpellProgram> FLIGHT = p ->
            (p.form() == SpellProgram.Form.LIFT
                    && (p.element() == Sigil.WIND || p.element() == Sigil.WIND_UNDERFOOT)
                    || p.element() == Sigil.WIND_UNDERFOOT)
                    && p.normal().y < -0.5;

    public static UnaryOperator<Vec3> toWorld(Level level, BlockPos pos, float partialTick) {
        return frames != null ? frames.toWorld(level, pos, partialTick) : null;
    }

    /** Turns a direction kept on the ship (plot space) at {@code pos} into the world; null when not on a ship. */
    public static UnaryOperator<Vec3> toWorldDirection(Level level, BlockPos pos, float partialTick) {
        return frames != null ? frames.toWorldDirection(level, pos, partialTick) : null;
    }

    public static UnaryOperator<Vec3> toPlot(Level level, BlockPos pos, float partialTick, boolean direction) {
        return frames != null ? frames.toPlot(level, pos, partialTick, direction) : null;
    }

    public static boolean onShip(Level level, BlockPos pos) {
        return frames != null && frames.toWorld(level, pos, 1f) != null;
    }

    /**
     * Where a ray from {@code from} to {@code to} met a block, in the world. With Sable a ray that hits a ship reports
     * the point where the ship's blocks are kept (plot space), millions of blocks away; that point is mapped back to
     * where the ship is seen. A point that still lies off the ray (or is not a number) gives {@code to}.
     */
    public static Vec3 hitPoint(Level level, net.minecraft.world.phys.HitResult hit, Vec3 from, Vec3 to) {
        if (hit == null || hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) return to;
        Vec3 at = hit.getLocation();
        if (frames != null) at = seen(level, at);
        if (!Double.isFinite(at.x) || !Double.isFinite(at.y) || !Double.isFinite(at.z)) return to;
        double reach = from.distanceTo(to);
        return at.distanceTo(from) > reach + 1 || at.distanceTo(to) > reach + 1 ? to : at;
    }

    public static Vec3 seen(Level level, Vec3 kept) {
        UnaryOperator<Vec3> f = toWorld(level, BlockPos.containing(kept), 1f);
        return f == null ? kept : f.apply(kept);
    }

    /** A window where it is seen just now: {@code f} itself off ships, and where no ship is known that keeps it. */
    public static PortalFrame seen(Level level, PortalFrame f, float partialTick) {
        if (frames == null) return f;
        PortalFrame kept = f.kept();
        BlockPos at = blockOf(kept);
        UnaryOperator<Vec3> place = frames.toWorld(level, at, partialTick);
        if (place == null) return f;
        UnaryOperator<Vec3> turn = frames.toWorldDirection(level, at, partialTick);
        return kept.seenAt(new PortalFrame.Place(place.apply(kept.center()), turn.apply(kept.v()), turn.apply(kept.n())));
    }

    /** The block of wall behind a window's middle, where it is kept. */
    public static BlockPos blockOf(PortalFrame f) {
        PortalFrame kept = f.kept();
        return BlockPos.containing(kept.center().subtract(kept.n().scale(0.3)));
    }

    /** Where a point of a tick ago would be now, had it gone along with the window: what is left of a step is its own. */
    public static Vec3 along(Level level, PortalFrame f, Vec3 p) {
        UnaryOperator<Vec3> step = f.aboard() && frames != null && p != null ? frames.step(level, blockOf(f)) : null;
        return step == null ? p : step.apply(p);
    }

    /** How far the window moved in the last tick, at the point {@code p} by it. */
    public static Vec3 pace(Level level, PortalFrame f, Vec3 p) {
        return f.aboard() ? along(level, f, p).subtract(p) : Vec3.ZERO;
    }

    /** How fast {@code e}, moving by itself at {@code own}, goes for someone at window {@code f}. */
    public static Vec3 speedAt(Level level, PortalFrame f, Entity e, Vec3 own) {
        return frames == null ? own : own.add(frames.drift(e)).subtract(pace(level, f, e.getBoundingBox().getCenter()));
    }

    /**
     * {@code e} came out of window {@code to}, set down there, going at {@code speed} for someone at it: from now on it
     * goes along with the ship the window is on. What flies on through the air is carried by none: it takes the ship's
     * speed along. Gives the speed it then moves at by itself.
     */
    public static Vec3 out(Level level, PortalFrame to, Entity e, Vec3 speed) {
        if (frames == null) return speed;
        boolean thrown = e instanceof Projectile;
        frames.ride(e, to.aboard() && !thrown ? blockOf(to) : null);
        return thrown ? speed.add(pace(level, to, e.getBoundingBox().getCenter())) : speed;
    }

    public static void tellPlace(ServerPlayer p) {
        if (frames != null) frames.tellPlace(p);
    }
}
