package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.fx.SpellFxClient;
import com.fimkov.witchsatelier.client.portal.WindowwayClient;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.StrokeState;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.network.ModNetwork;
import com.fimkov.witchsatelier.network.Payloads;
import net.minecraft.client.Minecraft;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ClientGlyphs implements ModNetwork.ClientHandlers {
    public record Entry(SurfacePlane plane, InkStroke stroke, double[] abs, long until, int duration) {}

    public static final ClientGlyphs INSTANCE = new ClientGlyphs();
    private final Map<Long, Entry> strokes = new HashMap<>();
    private final Map<Long, byte[]> wear = new HashMap<>();

    private int revision;

    /** Changes whenever a stroke comes, goes or changes its state. */
    int revision() {
        return revision;
    }

    public Collection<Entry> all() {
        return strokes.values();
    }

    public byte[] wear(long id) {
        return wear.get(id);
    }

    @Override
    public void strokeWear(Payloads.StrokeWear p) {
        for (int i = 0; i < p.ids().length; i++) {
            byte[] w = p.wear().get(i);
            if (w.length == 0) wear.remove(p.ids()[i]);
            else wear.put(p.ids()[i], w);
        }
    }

    public Entry get(long id) {
        return strokes.get(id);
    }

    @Override
    public void badApple(Payloads.BadApple p) {
        BadAppleShow.start(p);
    }

    @Override
    public void badAppleStop(Payloads.BadAppleStop p) {
        BadAppleShow.stop(p.plane(), p.u(), p.v());
    }

    @Override
    public void strokesAdded(Payloads.StrokesAdded p) {
        revision++;
        for (InkStroke s : p.strokes()) {
            strokes.put(s.id(), new Entry(p.plane(), s, s.absolute(), 0, 0));
            ClientDrawing.arrived(p.plane(), s);
        }
    }

    @Override
    public void strokeAck(Payloads.StrokeAck p) {
        ClientDrawing.acked(p.key(), p.result());
        if (Minecraft.getInstance().screen instanceof PageScreen screen) screen.acked(p.key(), p.result());
    }

    @Override
    public void drawingPose(Payloads.DrawingPose p) {
        PenPoses.accept(p);
    }

    @Override
    public void inkLive(Payloads.InkLive p) {
        LiveStrokes.accept(p);
    }

    @Override
    public void inkLiveEnd(Payloads.InkLiveEnd p) {
        LiveStrokes.end(p.drawer());
    }

    @Override
    public void strokesRemoved(Payloads.StrokesRemoved p) {
        revision++;
        for (long id : p.ids()) {
            strokes.remove(id);
            wear.remove(id);
        }
    }

    @Override
    public void strokeStates(Payloads.StrokeStates p) {
        revision++;
        StrokeState st = StrokeState.byId(p.state());
        var level = Minecraft.getInstance().level;
        long now = level == null ? 0 : level.getGameTime();
        for (long id : p.ids()) {
            strokes.computeIfPresent(id, (k, e) -> {
                boolean wasLit = st == StrokeState.ACTIVE && e.stroke().state() == StrokeState.ACTIVE;
                int total = wasLit && e.duration() > 0 ? e.duration() : p.ticksLeft();

                if (wasLit && e.duration() == 0) total = p.ticksLeft() + 20;
                return new Entry(e.plane(), e.stroke().withState(st, p.color()), e.abs(), now + p.ticksLeft(), total);
            });
        }
    }

    @Override
    public void unreadInk(Payloads.UnreadInk p) {
        UnreadSmoke.start(p.ids(), p.delay());
    }

    @Override
    public void reset() {
        UnreadSmoke.clear();
        revision++;
        strokes.clear();
        wear.clear();
        LiveStrokes.clear();
        PenPoses.clear();
        SpellFxClient.clear();
        PennantRibbons.clear();
        com.fimkov.witchsatelier.client.fx.ForgettingFade.clear();
        BadAppleShow.clear();
        WindowwayClient.accept(List.of(), List.of());
        TraceGuide.reset();
        StencilGuide.reset();
    }

    @Override
    public void spellFx(Payloads.SpellFx p) {
        SpellFxClient.accept(p);
    }

    @Override
    public void techniques(Payloads.Techniques p) {
        ClientDrawing.imaginedRing = p.imaginedRing();
        SoaringClient.windHabit = p.windHabit();
    }

    @Override
    public void windowways(Payloads.WindowwaySync p) {
        WindowwayClient.accept(p.frames(), p.far());
    }

    @Override
    public void windowwayLink(Payloads.WindowwayLink p) {
        WindowwayClient.link(p);
    }

    @Override
    public void windowwayRefuse(Payloads.WindowwayRefuse p) {
        WindowwayClient.refused(p.id(), p.who(), p.quiet());
    }

    @Override
    public void windowwayCarried(Payloads.WindowwayCarried p) {
        com.fimkov.witchsatelier.client.portal.WatchedCarry.carried(p);
    }

    @Override
    public void farView(Payloads.FarViewData p) {
        WindowwayClient.farView(p);
    }

    @Override
    public void farViewDrop(Payloads.FarViewDrop p) {
        WindowwayClient.farViewDrop(p.window());
    }

    @Override
    public void windowwayDrift(Payloads.WindowwayDrift p) {
        WindowwayClient.drift(p.frame(), p.at());
    }

    @Override
    public void flightPuff(Payloads.FlightPuffFx p) {
        com.fimkov.witchsatelier.client.fx.DrawnFx.flightPuff(p.kind(), p.x(), p.y(), p.z());
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (p.kind() != com.fimkov.witchsatelier.client.fx.TakeoffFx.LAND && level != null && level.getEntity(p.entity()) instanceof net.minecraft.world.entity.player.Player w)
            SoleSeals.clicked(w);
    }

    @Override
    public void birdFx(Payloads.BirdFx p) {
        SpellFxClient.acceptBird(p);
    }

    @Override
    public void pennantFx(Payloads.PennantFx p) {
        PennantRibbons.add(p);
    }

    @Override
    public void riteScene(Payloads.RiteScene p) {
        com.fimkov.witchsatelier.client.fx.RiteScene.play(p);
    }

    @Override
    public void riteFade(Payloads.RiteFade p) {
        com.fimkov.witchsatelier.client.fx.ForgettingFade.start();
    }

    @Override
    public void knightBound(Payloads.KnightBound p) {
        var player = Minecraft.getInstance().player;
        if (player != null) com.fimkov.witchsatelier.entity.KnightBinding.mark(player, p.ticks());
    }
}
