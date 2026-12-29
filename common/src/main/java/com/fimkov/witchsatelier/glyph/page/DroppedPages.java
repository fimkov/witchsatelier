package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.block.GlyphPlateBlockEntity;
import com.fimkov.witchsatelier.entity.Witnesses;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.platform.event.EntityLeaveLevelEvent;
import com.fimkov.witchsatelier.platform.event.EntityTickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A loose page with a closed glyph, dropped and come to rest on the ground, holds its spell where it lies like a Glyph
 * Plate: until it is picked up, swept away or lost. While it holds, the page stays put, so its own spell cannot carry it
 * off. Only spells that fit on a plate wake on the ground; a page whose spell does not, or that fizzled or misfired,
 * stays dark until it is picked up and dropped again.
 */
public final class DroppedPages {
    private static final int WAKE_EVERY = 10;
    /** Item data marking a page that has shone once, so wakings after a reload are quiet and cannot misfire. */
    private static final String WOKE = "witchsatelier_page_woke";

    private record Held(ActiveSpell spell, Vec3 at) {}

    private static final Map<UUID, Held> HELD = new HashMap<>();
    private static final Set<UUID> DARK = new HashSet<>();

    private DroppedPages() {}

    public static void onTick(EntityTickEvent.Post e) {
        if (!(e.getEntity() instanceof ItemEntity item) || !(item.level() instanceof ServerLevel level)) return;
        UUID id = item.getUUID();
        Held held = HELD.get(id);
        if (held != null) {
            if (held.spell.stopped()) {
                HELD.remove(id);
                DARK.add(id);
                return;
            }
            item.setDeltaMovement(Vec3.ZERO);
            if (item.position().distanceToSqr(held.at) > 1e-4) item.setPos(held.at);
            return;
        }
        if (item.tickCount % WAKE_EVERY != 0 || !item.onGround() || DARK.contains(id)) return;
        Page page = HeldPages.pageOf(item.getItem());
        if (page == null) return;
        ActiveSpell spell = wake(level, item, page);
        if (spell == null) DARK.add(id);
        else HELD.put(id, new Held(spell, item.position()));
    }

    public static void onLeave(EntityLeaveLevelEvent e) {
        if (!(e.getEntity() instanceof ItemEntity item) || !(e.getLevel() instanceof ServerLevel level)) return;
        DARK.remove(item.getUUID());
        Held held = HELD.remove(item.getUUID());
        if (held != null && !held.spell.stopped()) GlyphService.stop(level, held.spell);
    }

    /** Forgets every page; the spells themselves end with their level. */
    public static void clear() {
        HELD.clear();
        DARK.clear();
    }

    private static ActiveSpell wake(ServerLevel level, ItemEntity item, Page page) {
        GlyphReading r = PageService.readPlate(page);
        if (r == null) return null;
        Vec3 at = item.position();
        SurfacePlane plane = SurfacePlane.of(BlockPos.containing(at.x, at.y - 0.1, at.z), Direction.UP);
        double[] ink = PageService.inkOf(page, r);
        SpellProgram program = SpellCompiler.compile(r, plane, at.add(plane.normal().scale(0.05)), PageKind.PAPER.scale,
                ink[0], ink[1], ink[2]);
        if (!GlyphPlateBlockEntity.fits(program)) return null;
        Entity owner = item.getOwner();
        ActiveSpell spell = GlyphService.startSpell(level, plane, program, owner == null ? null : owner.getUUID(), false);
        spell.fromPage = true;
        spell.onPlate = true; // it runs unwatched like a plate's: it burns creatures, never the blocks around
        spell.cycles = true;
        spell.bloodInk = PageService.inBlood(page, r);
        spell.quiet = item.getPersistentData().getBoolean(WOKE);
        if (!spell.quiet) {
            item.getPersistentData().putBoolean(WOKE, true);
            if (owner instanceof ServerPlayer sp && sp.distanceToSqr(at) < 64 * 64) Witnesses.saw(sp);
        }
        return spell;
    }
}
