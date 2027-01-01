package com.fimkov.witchsatelier.network;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.Tracing;
import com.fimkov.witchsatelier.glyph.page.DrawingPoses;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.page.SheetService;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.glyph.surface.LiveRelay;
import com.fimkov.witchsatelier.windowway.WindowwayService;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.platform.Channel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.Objects;

public final class ModNetwork {
    private ModNetwork() {}

    public static ClientHandlers client;

    /** Clients of another number are turned away. */
    public static final String VERSION = "13";

    public interface ClientHandlers {
        void strokesAdded(Payloads.StrokesAdded p);
        void strokesRemoved(Payloads.StrokesRemoved p);
        void strokeStates(Payloads.StrokeStates p);
        void unreadInk(Payloads.UnreadInk p);
        void strokeWear(Payloads.StrokeWear p);
        void inkLive(Payloads.InkLive p);
        void inkLiveEnd(Payloads.InkLiveEnd p);
        void reset();
        void spellFx(Payloads.SpellFx p);
        void birdFx(Payloads.BirdFx p);

        void pennantFx(Payloads.PennantFx p);
        void knightBound(Payloads.KnightBound p);
        void riteFade(Payloads.RiteFade p);
        void riteScene(Payloads.RiteScene p);
        void windowways(Payloads.WindowwaySync p);
        void windowwayLink(Payloads.WindowwayLink p);
        void windowwayRefuse(Payloads.WindowwayRefuse p);
        void windowwayCarried(Payloads.WindowwayCarried p);
        void farView(Payloads.FarViewData p);
        void farViewDrop(Payloads.FarViewDrop p);
        void windowwayDrift(Payloads.WindowwayDrift p);
        void techniques(Payloads.Techniques p);
        void badApple(Payloads.BadApple p);

        void badAppleStop(Payloads.BadAppleStop p);
        void strokeAck(Payloads.StrokeAck p);
        void drawingPose(Payloads.DrawingPose p);
        void flightPuff(Payloads.FlightPuffFx p);
    }

    public static void register(Channel r) {
        // 2: a crossing tells what the client did, and far sides come as snapshots
        // 3 (1.9): spell fx carry a stream byte, lasting beams' particles are the client's own, spell particles carry
        // no vanilla fallback; a 1.8 client is turned away cleanly instead of failing on a particle
        // 4: page and sheet strokes carry their drawing width.
        // 5: block strokes, previews and saved ink sent to clients carry their width.
        // 6: book offers and answers for the Stranger.
        // 7: an unanswered Stranger offer can close without being counted as a permanent refusal.
        // 9: no Stranger offers any more (the book is handed over in the scene); creative glyph stamps; the pen-maker's table.
        // 11: a crossing can be asked for ahead of time, and a refusal says whom it is for.
        // 12: the labyrinth's shafts of light.
        r.playToServer(Payloads.DrawStroke.TYPE, Payloads.DrawStroke.CODEC, (p, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            boolean drawn = GlyphService.handleDraw(sp, p.plane(), p.absolute(), p.width());
            LiveRelay.end(sp);
            Net.toPlayer(sp, new Payloads.StrokeAck(Payloads.StrokeAck.keyOf(p.au(), p.av(), p.rel()),
                    drawn ? Payloads.StrokeAck.KEPT : Payloads.StrokeAck.REFUSED));
        });
        r.playToServer(Payloads.StrokeLive.TYPE, Payloads.StrokeLive.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) LiveRelay.handle(sp, p);
        });
        r.playToServer(Payloads.StrokeLiveEnd.TYPE, Payloads.StrokeLiveEnd.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) LiveRelay.end(sp);
        });
        r.playToServer(Payloads.TracePin.TYPE, Payloads.TracePin.CODEC, (p, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            boolean sane = p.pinned() && Double.isFinite(p.u()) && Double.isFinite(p.v()) && Double.isFinite(p.turn())
                    && p.scale() > 0.3 && p.scale() < 8 && p.plane().toWorld(p.u(), p.v(), 0).distanceTo(GlyphService.eyeFor(sp.serverLevel(), p.plane(), p.u(), p.v(), sp)) < 48;
            Tracing.pin(sp, sane ? new Tracing.Pin(p.plane(), p.u(), p.v(), p.turn(), p.scale()) : null);
        });
        r.playToServer(Payloads.EraseAt.TYPE, Payloads.EraseAt.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) GlyphService.handleErase(sp, p.plane(), p.u(), p.v(), p.radius());
        });
        r.playToServer(Payloads.PageStroke.TYPE, Payloads.PageStroke.CODEC, (p, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            ItemStack held = sp.getItemInHand(p.hand());
            GlyphPages before = held.get(ModComponents.GLYPH_PAGES.get());
            int count = held.getCount();
            PageService.handleStroke(sp, p.hand(), p.page(), p.pts(), p.width());
            Net.toPlayer(sp, new Payloads.StrokeAck(Payloads.StrokeAck.keyOf(p.pts()), pageStrokeResult(sp, p, held, before, count)));
        });
        r.playToServer(Payloads.PageDrawing.TYPE, Payloads.PageDrawing.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) DrawingPoses.handle(sp, p.hand(), p.state());
        });
        r.playToServer(Payloads.PageRub.TYPE, Payloads.PageRub.CODEC, (p, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            boolean took = PageService.handleRub(sp, p.hand(), p.page(), p.path(), p.radius());
            Net.toPlayer(sp, new Payloads.StrokeAck(Payloads.StrokeAck.keyOf(p.path()), took ? Payloads.StrokeAck.KEPT : Payloads.StrokeAck.REFUSED));
        });
        r.playToServer(Payloads.PageNote.TYPE, Payloads.PageNote.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) PageService.handleNote(sp, p.hand(), p.page(), p.title(), p.notes());
        });
        r.playToServer(Payloads.PageTurn.TYPE, Payloads.PageTurn.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) PageService.handleTurn(sp, p.hand(), p.page());
        });
        r.playToServer(Payloads.PageTear.TYPE, Payloads.PageTear.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) PageService.handleTear(sp, p.hand(), p.page());
        });
        r.playToServer(Payloads.SheetStroke.TYPE, Payloads.SheetStroke.CODEC, (p, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            boolean kept = SheetService.handleStroke(sp, p.pos(), p.pts(), p.width());
            Net.toPlayer(sp, new Payloads.StrokeAck(Payloads.StrokeAck.keyOf(p.pts()), kept ? Payloads.StrokeAck.KEPT : Payloads.StrokeAck.REFUSED));
        });
        r.playToServer(Payloads.SheetRub.TYPE, Payloads.SheetRub.CODEC, (p, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            boolean took = SheetService.handleRub(sp, p.pos(), p.path(), p.radius());
            Net.toPlayer(sp, new Payloads.StrokeAck(Payloads.StrokeAck.keyOf(p.path()), took ? Payloads.StrokeAck.KEPT : Payloads.StrokeAck.REFUSED));
        });
        r.playToServer(Payloads.StampPage.TYPE, Payloads.StampPage.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) com.fimkov.witchsatelier.glyph.page.GlyphStamp.stampPage(sp, p.hand(), p.page(),
                    p.sheet().orElse(null), p.glyph(), p.x(), p.y(), p.scale(), p.turn(), p.width(), p.open());
        });
        r.playToServer(Payloads.StampBlock.TYPE, Payloads.StampBlock.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) com.fimkov.witchsatelier.glyph.page.GlyphStamp.stampBlock(sp, p.plane(), p.u(), p.v(),
                    p.turn(), p.scale(), p.glyph(), p.width(), p.open());
        });
        r.playToServer(Payloads.PenBlank.TYPE, Payloads.PenBlank.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) com.fimkov.witchsatelier.block.PenMaking.blank(sp, p.pos(), p.wood());
        });
        r.playToServer(Payloads.PenWhittle.TYPE, Payloads.PenWhittle.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) com.fimkov.witchsatelier.block.PenMaking.whittle(sp, p.pos(), p.profile());
        });
        r.playToServer(Payloads.PenPart.TYPE, Payloads.PenPart.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) com.fimkov.witchsatelier.block.PenMaking.part(sp, p.pos(), p.slot(), p.id(), p.at());
        });
        r.playToServer(Payloads.PenAssemble.TYPE, Payloads.PenAssemble.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) com.fimkov.witchsatelier.block.PenMaking.assemble(sp, p.pos());
        });
        r.playToServer(Payloads.TailorSew.TYPE, Payloads.TailorSew.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) com.fimkov.witchsatelier.block.Tailoring.sew(sp, p.pos(), p.look(), p.alter());
        });
        r.playToServer(Payloads.QuireCast.TYPE, Payloads.QuireCast.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) PageService.handleQuireCast(sp, p.page());
        });
        r.playToServer(Payloads.QuickClose.TYPE, Payloads.QuickClose.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) PageService.handleQuickClose(sp);
        });
        r.playToClient(Payloads.StrokesAdded.TYPE, Payloads.StrokesAdded.CODEC, (p, ctx) -> { if (client != null) client.strokesAdded(p); });
        r.playToClient(Payloads.InkLive.TYPE, Payloads.InkLive.CODEC, (p, ctx) -> { if (client != null) client.inkLive(p); });
        r.playToClient(Payloads.InkLiveEnd.TYPE, Payloads.InkLiveEnd.CODEC, (p, ctx) -> { if (client != null) client.inkLiveEnd(p); });
        r.playToClient(Payloads.StrokesRemoved.TYPE, Payloads.StrokesRemoved.CODEC, (p, ctx) -> { if (client != null) client.strokesRemoved(p); });
        r.playToClient(Payloads.StrokeWear.TYPE, Payloads.StrokeWear.CODEC, (p, ctx) -> { if (client != null) client.strokeWear(p); });
        r.playToClient(Payloads.UnreadInk.TYPE, Payloads.UnreadInk.CODEC, (p, ctx) -> { if (client != null) client.unreadInk(p); });
        r.playToClient(Payloads.StrokeStates.TYPE, Payloads.StrokeStates.CODEC, (p, ctx) -> { if (client != null) client.strokeStates(p); });
        r.playToClient(Payloads.SpellFx.TYPE, Payloads.SpellFx.CODEC, (p, ctx) -> { if (client != null) client.spellFx(p); });
        r.playToClient(Payloads.BirdFx.TYPE, Payloads.BirdFx.CODEC, (p, ctx) -> { if (client != null) client.birdFx(p); });
        r.playToClient(Payloads.PennantFx.TYPE, Payloads.PennantFx.CODEC, (p, ctx) -> { if (client != null) client.pennantFx(p); });
        r.playToClient(Payloads.KnightBound.TYPE, Payloads.KnightBound.CODEC, (p, ctx) -> { if (client != null) client.knightBound(p); });
        r.playToClient(Payloads.RiteScene.TYPE, Payloads.RiteScene.CODEC, (p, ctx) -> { if (client != null) client.riteScene(p); });
        RecruitPayloads.register(r);
        TradePayloads.register(r);
        LabyrinthPayloads.register(r);
        r.playToClient(Payloads.RiteFade.TYPE, Payloads.RiteFade.CODEC, (p, ctx) -> { if (client != null) client.riteFade(p); });
        r.playToClient(Payloads.BadApple.TYPE, Payloads.BadApple.CODEC, (p, ctx) -> { if (client != null) client.badApple(p); });
        r.playToClient(Payloads.BadAppleStop.TYPE, Payloads.BadAppleStop.CODEC, (p, ctx) -> { if (client != null) client.badAppleStop(p); });
        r.playToClient(Payloads.StrokeAck.TYPE, Payloads.StrokeAck.CODEC, (p, ctx) -> { if (client != null) client.strokeAck(p); });
        r.playToClient(Payloads.DrawingPose.TYPE, Payloads.DrawingPose.CODEC, (p, ctx) -> { if (client != null) client.drawingPose(p); });
        r.playToClient(Payloads.Techniques.TYPE, Payloads.Techniques.CODEC, (p, ctx) -> { if (client != null) client.techniques(p); });
        r.playToClient(Payloads.StarShower.TYPE, Payloads.StarShower.CODEC, (p, ctx) -> com.fimkov.witchsatelier.world.PassageStars.toClient(p));
        r.playToClient(Payloads.LabyrinthLight.TYPE, Payloads.LabyrinthLight.CODEC, (p, ctx) -> com.fimkov.witchsatelier.world.labyrinth.Labyrinths.toClient(p));
        r.playToClient(Payloads.WindowwaySync.TYPE, Payloads.WindowwaySync.CODEC, (p, ctx) -> { if (client != null) client.windowways(p); });
        r.playToClient(Payloads.WindowwayLink.TYPE, Payloads.WindowwayLink.CODEC, (p, ctx) -> { if (client != null) client.windowwayLink(p); });
        r.playToClient(Payloads.WindowwayRefuse.TYPE, Payloads.WindowwayRefuse.CODEC, (p, ctx) -> { if (client != null) client.windowwayRefuse(p); });
        r.playToClient(Payloads.WindowwayCarried.TYPE, Payloads.WindowwayCarried.CODEC, (p, ctx) -> { if (client != null) client.windowwayCarried(p); });
        r.playToServer(Payloads.PortalCross.TYPE, Payloads.PortalCross.CODEC, (p, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            var report = new WindowwayService.Report(p.from().orElse(null), p.vel().orElse(null), p.feet().orElse(null));
            if (p.ahead()) WindowwayService.askedAhead(sp, p.id(), p.expectedLink(), report);
            else WindowwayService.handleCross(sp, p.id(), p.expectedLink(), p.carried(), report);
        });
        r.playToServer(Payloads.FarBreak.TYPE, Payloads.FarBreak.CODEC, (p, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            var actions = com.fimkov.witchsatelier.windowway.FarHands.Action.values();
            if (p.action() < 0 || p.action() >= actions.length) return;
            com.fimkov.witchsatelier.windowway.FarHands.handleBreak(sp, p.window(), p.farFrame(), actions[p.action()], p.pos(), p.face());
        });
        r.playToServer(Payloads.FarUse.TYPE, Payloads.FarUse.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) com.fimkov.witchsatelier.windowway.FarHands.handleUse(sp, p.window(), p.farFrame(), p.hit());
        });
        r.playToClient(Payloads.FarViewData.TYPE, Payloads.FarViewData.CODEC, (p, ctx) -> { if (client != null) client.farView(p); });
        r.playToClient(Payloads.FarViewDrop.TYPE, Payloads.FarViewDrop.CODEC, (p, ctx) -> { if (client != null) client.farViewDrop(p); });
        r.playToClient(Payloads.WindowwayDrift.TYPE, Payloads.WindowwayDrift.CODEC, (p, ctx) -> { if (client != null) client.windowwayDrift(p); });
        r.playToServer(Payloads.BootsJoin.TYPE, Payloads.BootsJoin.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) PageService.handleBootsJoin(sp);
        });
        r.playToServer(Payloads.FlightPuff.TYPE, Payloads.FlightPuff.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) com.fimkov.witchsatelier.spell.FlightPuffs.relay(sp, p.kind());
        });
        r.playToClient(Payloads.FlightPuffFx.TYPE, Payloads.FlightPuffFx.CODEC, (p, ctx) -> { if (client != null) client.flightPuff(p); });
        r.playToClient(com.fimkov.witchsatelier.item.attire.Borrowshade.Look.TYPE, com.fimkov.witchsatelier.item.attire.Borrowshade.Look.CODEC, (p, ctx) -> com.fimkov.witchsatelier.item.attire.Borrowshade.toClient(p));
        r.playToClient(com.fimkov.witchsatelier.entity.BrushbuddyPerch.Look.TYPE, com.fimkov.witchsatelier.entity.BrushbuddyPerch.Look.CODEC, (p, ctx) -> com.fimkov.witchsatelier.entity.BrushbuddyPerch.client.accept(p));
        r.playToClient(Payloads.ResetGlyphs.TYPE, Payloads.ResetGlyphs.CODEC, (p, ctx) -> { if (client != null) client.reset(); });
    }

    /** Whether a page stroke stayed on the page held in that hand, went in and was spent with the page, or was refused. */
    private static byte pageStrokeResult(ServerPlayer sp, Payloads.PageStroke p, ItemStack held, GlyphPages before, int count) {
        ItemStack now = sp.getItemInHand(p.hand());
        PageKind kind = PageKind.of(now);
        GlyphPages gp = kind == null ? null : now.get(ModComponents.GLYPH_PAGES.get());
        if (gp != null && !gp.pages().isEmpty()) {
            for (GlyphPages.PageStroke s : gp.page(Math.floorMod(p.page(), gp.pages().size())).strokes()) {
                int width = Math.clamp(p.width(), GlyphPages.PageStroke.MIN_WIDTH, GlyphPages.PageStroke.MAX_WIDTH);
                if (s.width() == width && Arrays.equals(s.pts(), p.pts())) return Payloads.StrokeAck.KEPT;
            }
        }
        boolean changed = now != held || now.getCount() != count || !Objects.equals(gp, before);
        return changed ? Payloads.StrokeAck.TAKEN : Payloads.StrokeAck.REFUSED;
    }
}
