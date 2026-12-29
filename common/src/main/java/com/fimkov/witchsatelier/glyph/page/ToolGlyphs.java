package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.advancement.MagicTrigger;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.spell.Mining;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.PlayerInteractEvent;
import com.fimkov.witchsatelier.platform.event.PlayerTickEvent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * An earthwork glyph drawn on the head of a pickaxe or shovel (Wall Breaker and its kin): a contraption a miner fires by
 * using the tool on a block, as if the glyph were drawn on the face looked at, the head's own ring size giving the
 * spell's size. Only the earthworks work from a tool; any other glyph fizzles there.
 * <p>
 * Each cast wears the glyph one step, the ink fading as it goes, until after {@link #MAX} casts it is worn off the head;
 * rain on the held tool wears it too, and water washes it off at once, as it spoils sylph shoes (waterproof ink holds).
 * The rag rubs it off on the drawing screen. A cast is followed by a short cooldown.
 */
public final class ToolGlyphs {
    private ToolGlyphs() {}

    /** Casts a tool glyph lasts. */
    public static final int MAX = 120;
    /** Ticks between two casts from one tool. */
    public static final int COOLDOWN = 60;

    public static void register() {
        Events.on(PlayerInteractEvent.RightClickBlock.class, ToolGlyphs::onUse);
        Events.on(PlayerTickEvent.Post.class, ToolGlyphs::onTick);
    }

    public static int wearOf(ItemStack tool) {
        Integer w = tool.get(ModComponents.TOOL_WEAR.get());
        return w == null ? 0 : Math.max(0, w);
    }

    /** How far the glyph has faded, 0 (fresh) to 1 (about to wear off). */
    public static double fade(ItemStack tool) {
        return Math.min(1, wearOf(tool) / (double) MAX);
    }

    /** A head wiped clean starts fresh. */
    public static void reset(ItemStack tool) {
        tool.remove(ModComponents.TOOL_WEAR.get());
    }

    /** Whether this pickaxe or shovel carries a glyph on its head. */
    public static boolean carries(ItemStack tool) {
        if (PageKind.of(tool) != PageKind.TOOL) return false;
        GlyphPages gp = tool.get(ModComponents.GLYPH_PAGES.get());
        return gp != null && !gp.pages().isEmpty() && !gp.page(0).isEmpty();
    }

    /** Wears the glyph {@code steps} more; at the last it is worn off the head. Server side. */
    public static void wear(ItemStack tool, int steps) {
        if (!carries(tool)) return;
        int w = wearOf(tool) + steps;
        if (w >= MAX) wipe(tool);
        else tool.set(ModComponents.TOOL_WEAR.get(), w);
    }

    static void wipe(ItemStack tool) {
        tool.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(Page.EMPTY), 0));
        reset(tool);
    }

    /**
     * Using a tool with a glyph on a block fires it, on both sides so the client does not first play the tool's own use
     * (a shovel's path). Sneaking lets the tool do what it does.
     */
    private static void onUse(PlayerInteractEvent.RightClickBlock e) {
        Player p = e.getEntity();
        ItemStack tool = e.getItemStack();
        if (p.isShiftKeyDown() || !carries(tool)) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
        if (p instanceof ServerPlayer sp) fire(sp, e.getHand(), e.getHitVec());
    }

    /**
     * Fires the glyph on the tool in that hand at the face hit. Whether a spell went off (a glyph that is not an
     * earthwork, an open ring or a tool still cooling down does nothing, and does not wear).
     */
    public static boolean fire(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        ItemStack tool = player.getItemInHand(hand);
        if (!carries(tool) || player.getCooldowns().isOnCooldown(tool.getItem())) return false;
        ServerLevel level = player.serverLevel();
        Page pg = tool.get(ModComponents.GLYPH_PAGES.get()).page(0);
        GlyphReading r = GlyphAnalyzer.analyze(PageService.points(pg), PageService.PAGE_INK, pg.version());
        SurfacePlane plane = SurfacePlane.of(hit.getBlockPos(), hit.getDirection());
        // the glyph lies on the middle of the face looked at, as a hand would centre it
        Vec3 at = Vec3.atCenterOf(hit.getBlockPos()).add(plane.normal().scale(0.5));
        if (r.ring() == null || !r.closed()) {
            GlyphService.fizzle(level, at, plane, 0.3);
            return false;
        }
        double[] ink = PageService.inkOf(pg, r);
        SpellProgram program = SpellCompiler.compile(r, plane, at.add(plane.normal().scale(0.05)), PageKind.TOOL.scale, ink[0], ink[1], ink[2]);
        if (!Mining.onSurface(program.form())) {
            // a tool carries earthworks only
            GlyphService.fizzle(level, at, plane, 0.3);
            player.displayClientMessage(Component.translatable("message.witchsatelier.tool_glyph_earth_only"), true);
            return false;
        }
        var spell = GlyphService.startSpell(level, plane, program, player, false);
        spell.quiet = wearOf(tool) > 0;
        player.getCooldowns().addCooldown(tool.getItem(), COOLDOWN);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 0.7f, 0.6f);
        wear(tool, 1);
        MagicTrigger.cast(player, program, "tool");
        return true;
    }

    /** Rain on a held tool wears its glyph a step every two seconds; water washes it off. Waterproof ink holds. */
    private static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 40 != 0) return;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack tool = p.getItemInHand(hand);
            if (!carries(tool)) continue;
            Page pg = tool.get(ModComponents.GLYPH_PAGES.get()).page(0);
            if (pg.strokes().stream().allMatch(s -> s.ink().waterproof)) continue;
            if (p.isInWater()) {
                wipe(tool);
                p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4f, 1.8f);
                p.serverLevel().sendParticles(ParticleTypes.BUBBLE, p.getX(), p.getY() + 1, p.getZ(), 8, 0.2, 0.1, 0.2, 0.02);
            } else if (p.isInWaterOrRain()) {
                wear(tool, 1);
            }
        }
    }
}
