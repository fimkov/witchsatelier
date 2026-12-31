package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.RenderFrameEvent;
import com.fimkov.witchsatelier.platform.event.ServerTickEvent;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlace;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlan;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** What Kalhn costs: somebody flies over untouched land and sea to it, and then stays; how long do ticks and frames take. */
final class KalhnBench {
    private KalhnBench() {}

    private static final List<Double> TICKS = new ArrayList<>(), GAPS = new ArrayList<>(), FRAMES = new ArrayList<>();
    private static long begun, frame;
    private static int waited;
    private static boolean on;

    static void add(List<VisualCheck.Shot> out) {
        out.add(new VisualCheck.Shot("kalhn_m0_bench", 4300, KalhnBench::run, new Vec3(0, 200, 0), 0, 0, false));
        out.add(new VisualCheck.Shot("kalhn_m1_where", 1150, KalhnBench::where, new Vec3(0, 200, 0), 0, 0, false));
    }

    private static final java.util.Map<String, Integer> SEEN = new java.util.concurrent.ConcurrentHashMap<>();

    /** Where the time in the market goes, in the frames and in the ticks: what the threads are at, looked at again and again. */
    private static void where(ServerLevel l) {
        KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
        if (s == null) { if (++waited < 60) VisualCheck.later(l, 20, () -> where(l)); return; }
        listen();
        l.setDayTime(3000);
        l.setWeatherParameters(100000, 0, false, false);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { mc.options.hideGui = true; mc.options.renderDistance().set(12); mc.options.framerateLimit().set(260); mc.options.enableVsync().set(false); });
        var p = VisualCheck.player(l.getServer());
        p.setGameMode(GameType.SPECTATOR);
        p.teleportTo(l, s.cx() + 2, 69, s.cz() + 84, 180, -8);
        for (int t = 60; t < 800; t += 60) VisualCheck.later(l, t, () -> p.teleportTo(l, s.cx() + 2, 69, s.cz() + 84, 180, -8));
        VisualCheck.later(l, 400, () -> { if (folk(l, s).isEmpty()) KalhnPlan.get().folk.settle(l, s.cx(), s.cz()); });
        report(l, 800, "loading");
        Thread server = Thread.currentThread();
        VisualCheck.later(l, 800, () -> {
            Thread t = new Thread(() -> {
                Thread render = Thread.getAllStackTraces().keySet().stream().filter(q -> q.getName().equals("Render thread")).findFirst().orElseThrow();
                for (int n = 0; n < 4000; n++) {
                    look("R", render);
                    look("S", server);
                    try { Thread.sleep(2); } catch (InterruptedException e) { return; }
                }
                for (String w : List.of("R", "S")) {
                    SEEN.entrySet().stream().filter(e -> e.getKey().startsWith(w)).sorted((a, b) -> b.getValue() - a.getValue()).limit(25).forEach(e -> WitchsAtelier.LOGGER.info("[where] {} {}", e.getValue(), e.getKey()));
                }
            }, "where");
            t.setDaemon(true);
            t.start();
        });
        report(l, 1000, "in the market");
    }

    private static void look(String w, Thread t) {
        var all = new java.util.HashSet<String>();
        for (StackTraceElement e : t.getStackTrace()) {
            String c = e.getClassName();
            if (c.startsWith("com.fimkov") || c.contains("ModelPart") || c.contains("HumanoidModel") || c.contains("EntityRenderDispatcher") || c.contains("LevelRenderer") || c.contains("BlockEntityRenderDispatcher") || c.contains("ItemInHandRenderer") || c.contains("LivingEntityRenderer") || c.contains("RenderLayer") || c.contains("GoalSelector") || c.contains("LivingEntity") || c.contains("ServerLevel") || c.contains("BufferSource")) all.add(w + " " + c.substring(c.lastIndexOf('.') + 1) + "." + e.getMethodName());
        }
        SEEN.merge(w + " all", 1, Integer::sum);
        for (String q : all) SEEN.merge(q, 1, Integer::sum);
    }

    private static void run(ServerLevel l) {
        KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
        if (s == null) { if (++waited < 60) VisualCheck.later(l, 20, () -> run(l)); else WitchsAtelier.LOGGER.info("[bench] no place in this world"); return; }
        WitchsAtelier.LOGGER.info("[bench] the place was there after {} s: {}", waited, s);
        listen();
        l.setDayTime(3000);
        l.setWeatherParameters(100000, 0, false, false);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { mc.options.hideGui = true; mc.options.renderDistance().set(12); mc.options.framerateLimit().set(260); mc.options.enableVsync().set(false); });
        VisualCheck.player(l.getServer()).setGameMode(GameType.SPECTATOR);
        // first the same way over land and sea without a town, a good way off, then to it
        for (int t = 0; t <= 600; t++) { int at = t; VisualCheck.later(l, 100 + t, () -> fly(l, s.cx() - 2600, s.cz() + 900 - at)); }
        for (int t = 0; t <= 1000; t++) { int at = t; VisualCheck.later(l, 900 + t, () -> fly(l, s.cx(), s.cz() + 1000 - at)); }
        report(l, 100, "loading");
        report(l, 700, "flying elsewhere");
        report(l, 900, "loading");
        report(l, 1900, "flying to the town");
        report(l, 2300, "over the town");
        VisualCheck.later(l, 2301, () -> VisualCheck.player(l.getServer()).teleportTo(l, s.cx() + 2, 69, s.cz() + 84, 180, -8));
        report(l, 2320, "going down");
        report(l, 2720, "in the market");
        VisualCheck.later(l, 2721, () -> {
            var all = folk(l, s);
            WitchsAtelier.LOGGER.info("[bench] {} people taken away", all.size());
            all.forEach(net.minecraft.world.entity.Entity::discard);
        });
        report(l, 2760, "taking them away");
        report(l, 3160, "in the market, nobody there");
        VisualCheck.later(l, 3165, () -> VisualCheck.player(l.getServer()).teleportTo(l, s.cx() - 2600, 120, s.cz() + 300, 180, 20));
        report(l, 3300, "going away");
        report(l, 3480, "far off");
    }

    private static void listen() {
        if (!on) {
            on = true;
            Events.on(ServerTickEvent.Post.class, e -> {
                long t = System.nanoTime();
                synchronized (GAPS) {
                    if (begun != 0 && t - begun > 200_000_000L) WitchsAtelier.LOGGER.info("[bench] a tick after {} ms", (t - begun) / 1_000_000);
                    if (begun != 0) GAPS.add((t - begun) / 1e6);
                    TICKS.add(e.getServer().getTickTimesNanos()[Math.floorMod(e.getServer().getTickCount() - 1, 100)] / 1e6);
                }
                begun = t;
            });
            Events.on(RenderFrameEvent.Pre.class, e -> { long t = System.nanoTime(); synchronized (GAPS) { if (frame != 0) FRAMES.add((t - frame) / 1e6); } frame = t; });
        }
    }

    private static List<TownWitchEntity> folk(ServerLevel l, KalhnPlace.Site s) { return l.getEntitiesOfClass(TownWitchEntity.class, AABB.of(KalhnPlan.bounds(s.cx(), s.cz())).inflate(8, 0, 300)); }

    private static void fly(ServerLevel l, double x, double z) { VisualCheck.player(l.getServer()).teleportTo(l, x, 125, z, 180, 20); }

    private static void report(ServerLevel l, int at, String what) {
        VisualCheck.later(l, at, () -> {
            synchronized (GAPS) {
                WitchsAtelier.LOGGER.info("[bench] {}: tick {}; gap {}; frame {}; chunks {}; heap {} MB", what, of(TICKS), of(GAPS), of(FRAMES), l.getChunkSource().getLoadedChunksCount(), (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20);
                TICKS.clear(); GAPS.clear(); FRAMES.clear();
            }
        });
    }

    private static String of(List<Double> all) {
        if (all.isEmpty()) return "-";
        var s = all.stream().sorted().toList();
        return String.format(java.util.Locale.ROOT, "n %d avg %.1f median %.1f 99%% %.1f most %.0f", s.size(), s.stream().mapToDouble(d -> d).average().orElse(0), s.get(s.size() / 2), s.get((int) (s.size() * 0.99)), s.get(s.size() - 1));
    }
}
