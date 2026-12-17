package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.block.DrawingSheetBlockEntity;
import com.fimkov.witchsatelier.block.GlyphPlateBlock;
import com.fimkov.witchsatelier.entity.Taboo;
import com.fimkov.witchsatelier.entity.Witnesses;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkSupply;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.ElementLook;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellProgram;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A Drawing Sheet laid on a block: drawn on in place with a pen carried anywhere, rubbed out and drawn again, and
 * never cast. A glyph that reads chimes and tints the sheet faintly in its element's colour; a closed ring that
 * would fizzle gives a soft hiss. A blank paper, torn page or Glyph Plate used on the sheet takes a copy of it for a
 * drop of ink, and a Witch Grimoire copies it onto a blank page as it copies any glyph.
 */
public final class SheetService {
    /** The ink a copy off the sheet takes. */
    public static final int COPY_INK = 1;

    private SheetService() {}

    /** How the sheet's drawing reads: whether its ring is closed, and the glyph's colour when it would cast (0 when not). */
    public record Reading(boolean closed, int color) {
        public static final Reading NONE = new Reading(false, 0);
    }

    /** Reads a sheet's page the way a page in hand would be read, without casting anything. */
    public static Reading read(Page page) {
        if (page == null || page.isEmpty()) return Reading.NONE;
        GlyphReading r = GlyphAnalyzer.analyze(PageService.points(page), PageService.PAGE_INK, page.version());
        if (r.ring() == null || !r.closed()) return Reading.NONE;
        double[] ink = PageService.inkOf(page, r);
        var frame = new GlyphPlateBlock.Frame(new Vec3(0, 1, 0), new Vec3(1, 0, 0), new Vec3(0, 0, -1));
        SpellProgram program = SpellCompiler.compile(r, frame, Vec3.ZERO, PageKind.SHEET.scale, ink[0], ink[1], ink[2]);
        if (program.form() == SpellProgram.Form.FIZZLE) return new Reading(true, 0);
        return new Reading(true, 0xFF000000 | ElementLook.color(program.element(), program.centerSign()));
    }

    /** The sheet at that place when the player can reach it, else null. */
    public static DrawingSheetBlockEntity reachable(ServerPlayer player, BlockPos pos) {
        if (pos == null || !player.serverLevel().isLoaded(pos) || !player.canInteractWithBlock(pos, 1.0)) return null;
        return player.serverLevel().getBlockEntity(pos) instanceof DrawingSheetBlockEntity be ? be : null;
    }

    /** The sheet at that place when the player can reach it and write on it, else null. */
    private static DrawingSheetBlockEntity writable(ServerPlayer player, BlockPos pos) {
        DrawingSheetBlockEntity be = reachable(player, pos);
        // a sheet inside someone else's claim is theirs to write on (claim mods answer through a place event)
        return be != null && com.fimkov.witchsatelier.util.Claims.mayMark(player, player.serverLevel(), pos) ? be : null;
    }

    /** A stroke drawn on the sheet at that place from its page screen; whether the sheet kept it. */
    public static boolean handleStroke(ServerPlayer player, BlockPos pos, float[] pts) {
        return handleStroke(player, pos, pts, PageStroke.LEGACY_WIDTH);
    }

    public static boolean handleStroke(ServerPlayer player, BlockPos pos, float[] pts, int width) {
        return lay(player, pos, List.of(pts), width);
    }

    /** A creative player's stamp of a whole glyph on the sheet, laid as drawn strokes are (see {@link GlyphStamp}). */
    public static boolean handleStamp(ServerPlayer player, BlockPos pos, List<float[]> strokes, int width) {
        return lay(player, pos, strokes, width);
    }

    private static boolean lay(ServerPlayer player, BlockPos pos, List<float[]> strokes, int width) {
        DrawingSheetBlockEntity sheet = writable(player, pos);
        InkSupply supply = InkSupply.forPage(player);
        if (sheet == null || supply == null || strokes.isEmpty()) return false;
        int points = 0, cost = 0;
        for (float[] pts : strokes) {
            if (pts.length < 2 || pts.length % 2 != 0) return false;
            double len = PageService.strokeLength(pts);
            if (len < 0) return false;
            points += pts.length / 2;
            cost += Math.max(1, (int) Math.ceil(len * PageKind.SHEET.scale * GlyphService.INK_PER_BLOCK));
        }
        Page before = sheet.page();
        if (PageService.pageFull(before, points)) {
            player.displayClientMessage(Component.translatable("message.witchsatelier.page_full"), true);
            return false;
        }
        if (cost > supply.available()) {
            player.displayClientMessage(Component.translatable("message.witchsatelier.pen_dry"), true);
            return false;
        }
        Witnesses.saw(player);
        supply.consume(cost);
        if (supply.ink == InkType.BLOOD) Taboo.add(player, strokes.size());
        Page after = before;
        for (float[] pts : strokes) after = after.with(new PageStroke(pts, supply.ink, width));
        sheet.draw(after);
        return true;
    }

    /** A rub along the path on the sheet at that place, as on a page in hand; whether it took any ink off. */
    public static boolean handleRub(ServerPlayer player, BlockPos pos, float[] path, float radius) {
        DrawingSheetBlockEntity sheet = writable(player, pos);
        if (sheet == null || InkSupply.forPage(player) == null) return false;
        Page left = PageService.rubbed(sheet.page(), path, radius);
        if (left == null) return false;
        sheet.draw(left);
        return true;
    }

    /** Whether using this on a sheet copies the sheet onto it: a page, a torn page, a Glyph Plate or a Witch Grimoire. */
    public static boolean copyTarget(ItemStack stack) {
        PageKind k = PageKind.of(stack);
        return k == PageKind.PAPER || k == PageKind.TORN_PAGE || k == PageKind.PLATE || k == PageKind.WITCH_GRIMOIRE;
    }

    /**
     * Copies the sheet at that place onto what the player holds in that hand: one blank page, torn page or plate off
     * the stack takes the drawing for {@link #COPY_INK} ink from a pen carried anywhere; a Witch Grimoire takes it onto
     * a blank page as it copies any other glyph. Whether a copy was made.
     */
    public static boolean copyOut(ServerPlayer player, BlockPos pos, InteractionHand hand) {
        DrawingSheetBlockEntity sheet = reachable(player, pos);
        ItemStack held = player.getItemInHand(hand);
        PageKind kind = PageKind.of(held);
        if (sheet == null || !copyTarget(held)) return false;
        Page page = sheet.page();
        if (kind == PageKind.WITCH_GRIMOIRE) return PageService.copyIntoGrimoire(player, hand, page, "");
        if (page.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.witchsatelier.grimoire.nothing"), true);
            return false;
        }
        GlyphPages on = held.get(ModComponents.GLYPH_PAGES.get());
        if (on != null && on.pages().stream().anyMatch(p -> !p.isEmpty())) {
            player.displayClientMessage(Component.translatable("message.witchsatelier.sheet.not_blank"), true);
            return false;
        }
        InkSupply supply = InkSupply.forPage(player);
        if (supply == null) {
            player.displayClientMessage(Component.translatable("screen.witchsatelier.page.no_pen"), true);
            return false;
        }
        if (supply.available() < COPY_INK) {
            player.displayClientMessage(Component.translatable("message.witchsatelier.pen_dry"), true);
            return false;
        }
        supply.consume(COPY_INK);
        ItemStack copy = held.copyWithCount(1);
        if (!player.getAbilities().instabuild) held.shrink(1);
        PageService.save(copy, kind, new GlyphPages(List.of(page), 0));
        if (player.getItemInHand(hand).isEmpty()) player.setItemInHand(hand, copy);
        else if (!player.getInventory().add(copy)) player.drop(copy, false);
        Witnesses.saw(player);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.QUILL_SCRATCH.get(), SoundSource.PLAYERS, 1f, 1.1f);
        return true;
    }

    /** The sound of a sheet whose reading changed: a chime when a glyph now reads, a hiss when a closed ring would fizzle. */
    public static void feedback(DrawingSheetBlockEntity sheet, Reading was, Reading now) {
        var level = sheet.getLevel();
        if (level == null || level.isClientSide) return;
        BlockPos pos = sheet.getBlockPos();
        if (now.color() != 0 && now.color() != was.color()) {
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8f, 1.8f);
        } else if (now.closed() && now.color() == 0 && (!was.closed() || was.color() != 0)) {
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.3f, 1.8f);
        }
    }
}
