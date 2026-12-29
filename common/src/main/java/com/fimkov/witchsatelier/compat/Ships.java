package com.fimkov.witchsatelier.compat;

import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.spell.SpellProgram;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.util.function.Predicate;
import java.util.function.UnaryOperator;

public final class Ships {
    private Ships() {}

    private static final boolean SABLE = ModList.get().isLoaded("sable");

    public static final Predicate<SpellProgram> FLIGHT = p ->
            (p.form() == SpellProgram.Form.LIFT
                    && (p.element() == Sigil.WIND || p.element() == Sigil.WIND_UNDERFOOT)
                    || p.element() == Sigil.WIND_UNDERFOOT)
                    && p.normal().y < -0.5;

    public static UnaryOperator<Vec3> toWorld(Level level, BlockPos pos, float partialTick) {
        return SABLE ? SableShips.toWorld(level, pos, partialTick) : null;
    }

    /** Turns a direction kept on the ship (plot space) at {@code pos} into the world; null when not on a ship. */
    public static UnaryOperator<Vec3> toWorldDirection(Level level, BlockPos pos, float partialTick) {
        return SABLE ? SableShips.toWorldDirection(level, pos, partialTick) : null;
    }

    public static UnaryOperator<Vec3> toPlot(Level level, BlockPos pos, float partialTick, boolean direction) {
        return SABLE ? SableShips.toPlot(level, pos, partialTick, direction) : null;
    }

    public static boolean onShip(Level level, BlockPos pos) {
        return SABLE && SableShips.toWorld(level, pos, 1f) != null;
    }

    /**
     * Where a ray from {@code from} to {@code to} met a block, in the world. With Sable a ray that hits a ship reports
     * the point where the ship's blocks are kept (plot space), millions of blocks away; that point is mapped back to
     * where the ship is seen. A point that still lies off the ray (or is not a number) gives {@code to}.
     */
    public static Vec3 hitPoint(Level level, net.minecraft.world.phys.HitResult hit, Vec3 from, Vec3 to) {
        if (hit == null || hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) return to;
        Vec3 at = hit.getLocation();
        if (SABLE) at = seen(level, at);
        if (!Double.isFinite(at.x) || !Double.isFinite(at.y) || !Double.isFinite(at.z)) return to;
        double reach = from.distanceTo(to);
        return at.distanceTo(from) > reach + 1 || at.distanceTo(to) > reach + 1 ? to : at;
    }

    public static Vec3 seen(Level level, Vec3 kept) {
        UnaryOperator<Vec3> f = toWorld(level, BlockPos.containing(kept), 1f);
        return f == null ? kept : f.apply(kept);
    }
}
