package com.fimkov.witchsatelier.compat.create;

import com.fimkov.witchsatelier.block.GlyphPlateBlock;
import com.fimkov.witchsatelier.block.GlyphPlateBlockEntity;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.simibubi.create.api.behaviour.movement.MovementBehaviour;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Keeps a Glyph Plate's spell going while the plate rides a Create contraption (a bearing, a piston, a gantry, a cart,
 * a train, an elevator). On a contraption the plate is only its saved data, so this wakes one spell from that data the
 * way the placed plate would, and every tick carries it along to where the plate's face is now (see
 * {@link ActiveSpell#follow}). The spell stops when the contraption is set down (the placed plate takes over), breaks,
 * unloads or switches the plate off with its controls; should the contraption stop ticking the plate without saying
 * so, the spell runs out on its own a few ticks later.
 */
final class PlateMovement implements MovementBehaviour {
    /** How long a moving plate's spell outlives the last contraption tick that carried it. */
    static final int LEASE_TICKS = 5;
    private static final int RETRY_TICKS = 20;

    /** What one moving plate keeps between ticks, in {@link MovementContext#temporaryData}. */
    static final class Run {
        GlyphPlateBlockEntity.Saved saved;
        boolean spent, woke;
        /** The plate's axes on the contraption, before it turns. */
        GlyphPlateBlock.Frame local;
        ActiveSpell spell;
        int retry;
    }

    @Override
    public void tick(MovementContext ctx) {
        if (!(ctx.world instanceof ServerLevel sl) || ctx.position == null) return;
        Run run = run(ctx);
        if (run.spell != null && run.spell.stopped()) {
            // run out because the lease lapsed (the controls or the contraption let it be): wake it again; else spent
            boolean lapsed = run.spell.expiresAt > 0 && sl.getGameTime() >= run.spell.expiresAt;
            run.spell = null;
            if (!lapsed) spend(ctx, run);
        }
        if (!run.saved.on() || run.spent || run.saved.page().isEmpty()) {
            douse(ctx);
            return;
        }
        GlyphPlateBlock.Frame frame = new GlyphPlateBlock.Frame(ctx.rotation.apply(run.local.normal()),
                ctx.rotation.apply(run.local.right()), ctx.rotation.apply(run.local.up()));
        Vec3 face = ctx.position.subtract(frame.normal().scale(0.5 - GlyphPlateBlock.THICKNESS));
        if (run.spell == null) {
            if (run.retry-- > 0) return;
            run.retry = RETRY_TICKS;
            Vec3 n = frame.normal();
            Direction out = Direction.getNearest(n.x, n.y, n.z);
            SurfacePlane plane = SurfacePlane.of(BlockPos.containing(ctx.position).relative(out.getOpposite()), out);
            ActiveSpell s = GlyphPlateBlockEntity.wakeSpell(sl, run.saved.page(), run.saved.owner(), run.woke, frame, face, plane);
            if (s == null) {
                spend(ctx, run);
                return;
            }
            run.spell = s;
            if (!run.woke) {
                run.woke = true;
                mark(ctx, false, true);
            }
        }
        run.spell.follow(frame, face);
        run.spell.expiresAt = sl.getGameTime() + LEASE_TICKS;
    }

    @Override
    public void stopMoving(MovementContext ctx) {
        douse(ctx);
    }

    @Override
    public void onDisabledByControls(MovementContext ctx) {
        douse(ctx);
        MovementBehaviour.super.onDisabledByControls(ctx);
    }

    /** The plate's running spell on this contraption, if it has one (for the GameTests). */
    static ActiveSpell spellOf(MovementContext ctx) {
        return ctx.temporaryData instanceof Run run ? run.spell : null;
    }

    private static Run run(MovementContext ctx) {
        if (ctx.temporaryData instanceof Run run) return run;
        Run run = new Run();
        run.saved = GlyphPlateBlockEntity.Saved.read(ctx.blockEntityData == null ? new CompoundTag() : ctx.blockEntityData);
        run.spent = run.saved.spent() || ctx.data.getBoolean("spent");
        run.woke = run.saved.woke();
        run.local = GlyphPlateBlock.frame(ctx.state);
        ctx.temporaryData = run;
        return run;
    }

    private static void douse(MovementContext ctx) {
        if (!(ctx.temporaryData instanceof Run run) || run.spell == null) return;
        if (ctx.world instanceof ServerLevel sl) GlyphService.stop(sl, run.spell);
        run.spell = null;
    }

    /** The glyph fizzled or ran out: the plate stays dark, here and once it is set down, until it is switched again. */
    private static void spend(MovementContext ctx, Run run) {
        run.spent = true;
        ctx.data.putBoolean("spent", true);
        mark(ctx, true, false);
    }

    /** Writes into the plate data the contraption keeps, which the plate set down again is loaded from. */
    private static void mark(MovementContext ctx, boolean spent, boolean woke) {
        if (ctx.blockEntityData != null) GlyphPlateBlockEntity.Saved.mark(ctx.blockEntityData, spent, woke);
    }
}
