package com.fimkov.witchsatelier.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.PlayerEvent;
import com.fimkov.witchsatelier.platform.event.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

public final class SmokeServer {
    private static ServerPlayer guest;
    private static int t;

    private SmokeServer() {}

    public static void init() {
        if (System.getProperty("witchsatelier.smoke").equals("duo")) {
            DuoServer.init();
            return;
        }
        if (System.getProperty("witchsatelier.smoke").equals("places")) {
            Events.on(ServerTickEvent.Post.class, e -> { if (e.getServer().getTickCount() == 20) places(e.getServer().overworld()); });
            return;
        }
        Events.on(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                guest = p;
                t = 0;
                WitchsAtelier.LOGGER.info("[smoke] server: {} joined", p.getGameProfile().getName());
            }
        });
        Events.on(PlayerEvent.PlayerLoggedOutEvent.class, e ->
                WitchsAtelier.LOGGER.info("[smoke] server: {} left after {} ticks", e.getEntity().getGameProfile().getName(), t));
        Events.on(ServerTickEvent.Post.class, e -> tick());
    }

    /** Whether Kalhn finds a place in a dozen worlds as the mods that are there make them ({@code -Dwitchsatelier.smoke=places}). */
    private static void places(ServerLevel l) {
        // what the seas are like: which biomes, and how high their bottom lies
        var gen = l.getChunkSource().getGenerator();
        var random = l.getChunkSource().randomState();
        var seen = new java.util.TreeMap<String, java.util.TreeMap<Integer, Integer>>();
        for (int x = -16000; x < 16000; x += 256) for (int z = -16000; z < 16000; z += 256) {
            var b = gen.getBiomeSource().getNoiseBiome(x >> 2, 15, z >> 2, random.sampler());
            if (!b.is(net.minecraft.tags.BiomeTags.IS_OCEAN)) continue;
            int y = gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, l, random);
            seen.computeIfAbsent(b.unwrapKey().get().location().toString(), k -> new java.util.TreeMap<>()).merge(y / 5 * 5, 1, Integer::sum);
        }
        WitchsAtelier.LOGGER.info("[places] sea level {}, of 15625 spots: {}", gen.getSeaLevel(), seen);
        long none = java.util.stream.LongStream.range(0, 12).parallel().filter(i -> {
            long from = System.nanoTime();
            var s = com.fimkov.witchsatelier.world.kalhn.KalhnPlace.tried(l, i * 7919 + 1, java.nio.file.Path.of("nowhere"));
            WitchsAtelier.LOGGER.info("[places] {}: {} m off, {} ({} ms)", i, s == null ? -1 : (int) Math.hypot(s.cx(), s.cz()), s, (System.nanoTime() - from) / 1_000_000);
            return s == null;
        }).count();
        WitchsAtelier.LOGGER.info("[places] {} of 12 have none", none);
        l.getServer().halt(false);
    }

    private static void tick() {
        if (guest == null) return;
        t++;
        ServerLevel level = guest.serverLevel();
        if (t == 20) {
            guest.setGameMode(GameType.SURVIVAL);
            BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, BlockPos.ZERO);
            guest.teleportTo(0.5, ground.getY(), 0.5);
            guest.setItemSlot(EquipmentSlot.FEET, flightBoots());
            guest.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.INK_PEN.get()));

            inscribe(level, ground.offset(3, -1, 0), new GlyphSketch(new Pt(0, 0), 1.0).ring(0, 362).sigil(Sigil.LIGHT, 0.6));
            inscribe(level, ground.offset(14, -1, 0), new GlyphSketch(new Pt(0, 0), 0.8).ring(0, 362).sigil(Sigil.EARTH, 0.5)
                    .signs(SignType.EYE, 4, Orientation.OUTWARD, 0.25, 45));
            WitchsAtelier.LOGGER.info("[smoke] server: scene set, {} spells running", GlyphService.activeSpells(level).size());
        }
        if (t % 100 == 0) {
            var worn = GlyphService.wornSpell(level, guest.getUUID());
            WitchsAtelier.LOGGER.info("[smoke] server t={}: guest at y={} connected={} boots flight={}", t,
                    String.format("%.2f", guest.getY()), guest.connection != null && guest.connection.isAcceptingMessages(), worn != null);
        }
        if (t == 900) {
            WitchsAtelier.LOGGER.info("[smoke] server: done");
            level.getServer().halt(false);
        }
    }

    private static void inscribe(ServerLevel level, BlockPos under, GlyphSketch g) {
        SurfacePlane plane = SurfacePlane.of(under, Direction.UP);
        Pt c = plane.toUV(Vec3.atCenterOf(under).add(0, 0.5, 0));
        List<double[]> placed = new ArrayList<>();
        for (double[] s : g.strokes) {
            double[] q = new double[s.length];
            for (int i = 0; i + 1 < s.length; i += 2) {
                q[i] = s[i] + c.x();
                q[i + 1] = s[i + 1] + c.y();
            }
            placed.add(q);
        }
        GlyphService.inscribe(level, plane, placed, null);
    }

    private static ItemStack flightBoots() {
        var boots = new ItemStack(Items.LEATHER_BOOTS);
        GlyphSketch g = new GlyphSketch(new Pt(0, 0), 0.85).ring(0, 360).sigil(Sigil.WIND, 0.55)
                .signs(SignType.LEVITATION, 4, Orientation.OUTWARD, 0.28, 45);
        var halves = new ArrayList<GlyphPages.PageStroke>();
        for (double[] d : g.strokes) {
            float[] f = new float[d.length];
            for (int i = 0; i < d.length; i++) f[i] = (float) d[i];
            for (float[] part : PageKind.splitForSoles(f, 0.82f))
                halves.add(new GlyphPages.PageStroke(part, InkType.CONJURING));
        }
        boots.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(1).withPage(0, new GlyphPages.Page(List.copyOf(halves))));
        return boots;
    }
}
