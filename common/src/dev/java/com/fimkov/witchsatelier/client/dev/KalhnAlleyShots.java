package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.MistClient;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.entity.StrangerRun;
import com.fimkov.witchsatelier.entity.TownWays;
import com.fimkov.witchsatelier.world.kalhn.KalhnAlley;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlace;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The Stranger at an alley of Kalhn, and she after him into it: a0 as it is in play, a1 from outside while somebody stands before the mist. */
final class KalhnAlleyShots {
    private KalhnAlleyShots() {}

    private static KalhnAlley alley;
    private static Vec3 start;
    private static StrangerEntity he;
    private static int inAt = -1;

    static void add(List<VisualCheck.Shot> out) {
        for (int k = 0; k < 3; k++) {
            int which = k;
            out.add(new VisualCheck.Shot("kalhn_a" + k + "_alley", 420, l -> stage(l, which), new Vec3(0, 200, 0), 0, 0, true, 620, KalhnAlleyShots::tick));
        }
    }

    private static void stage(ServerLevel l, int which) {
        KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
        var lives = LabyrinthLives.of(l.getServer());
        lives.all().forEach(one -> lives.end(one, LabyrinthLives.Cause.COMMAND));
        alley = null;
        he = null;
        inAt = -1;
        l.setDayTime(which == 2 ? 13000 : 4000);
        l.setWeatherParameters(100000, 0, false, false);
        ServerPlayer p = VisualCheck.player(l.getServer());
        p.setGameMode(GameType.SURVIVAL);
        p.setInvulnerable(true);
        p.teleportTo(l, s.cx() + 2, 70, s.cz() + 84, 0, 0);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { mc.options.hideGui = true; mc.options.renderDistance().set(12); mc.options.fov().set(70); mc.options.autoJump().set(true); });
        com.fimkov.witchsatelier.world.kalhn.KalhnPlan.get();
        VisualCheck.later(l, 200, () -> {
            // they are worked out beside the game
            for (int k = 0; k < 100 && KalhnAlley.known() == null; k++) try { Thread.sleep(50); } catch (InterruptedException e) { break; }
            var all = KalhnAlley.of(l);
            if (all == null) { WitchsAtelier.LOGGER.info("[visualcheck] kalhn: the alleys are not known"); return; }
            int[] n = {0, 0};
            // from how much of the streets he has an alley to stand at
            for (int i = 0; i < 400; i++) {
                double a = l.random.nextDouble() * Math.PI * 2, r = 30 + l.random.nextDouble() * 58;
                Vec3 at = street(l, s.cx() + Math.cos(a) * r, s.cz() + Math.sin(a) * r);
                if (at == null) continue;
                n[0]++;
                if (all.stream().anyMatch(q -> sees(l, at, q))) n[1]++;
            }
            WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} alleys; from {} of {} places in the streets one can be seen", all.size(), n[1], n[0]);
            int skip = which;
            for (KalhnAlley q : all) for (int k = 0; k < 24 && alley == null; k++) {
                double a = k * Math.PI / 12;
                Vec3 at = street(l, q.mouth().x + Math.cos(a) * 15, q.mouth().z + Math.sin(a) * 15);
                if (at == null || !sees(l, at, q) || q.at(0.6).distanceTo(at) < q.mouth().distanceTo(at) + 6) continue;
                if (skip-- > 0) break;
                alley = q;
                start = at;
            }
            WitchsAtelier.LOGGER.info("[visualcheck] kalhn: alley {}, she at {}", alley == null ? null : alley.mouth(), start);
        });
    }

    private static Vec3 street(ServerLevel l, double x, double z) {
        KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
        double y = 63 + com.fimkov.witchsatelier.world.kalhn.KalhnPlan.get().town.street(x - s.cx(), z - s.cz());
        if (!com.fimkov.witchsatelier.world.kalhn.KalhnPlan.get().town.walk(x - s.cx(), z - s.cz())) return null;
        BlockPos p = TownWays.settle(l, BlockPos.containing(x, y, z));
        return p == null ? null : new Vec3(p.getX() + 0.5, TownWays.floor(l, p), p.getZ() + 0.5);
    }

    private static boolean sees(ServerLevel l, Vec3 at, KalhnAlley q) {
        double d = at.distanceTo(q.mouth());
        if (d < 10 || d > 34) return false;
        return l.clip(new net.minecraft.world.level.ClipContext(at.add(0, 1.62, 0), q.mouth().add(0, 1.5, 0), net.minecraft.world.level.ClipContext.Block.VISUAL,
                net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty())).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    private static void tick(ServerLevel l, int t) {
        if (alley == null) return;
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (t == 1) {
            p.getInventory().clearContent();
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            // she looks elsewhere as he comes
            p.teleportTo(l, start.x, start.y, start.z, WayShots.yaw(start.subtract(alley.mouth())), 0);
        }
        if (t == 20) {
            he = StrangerRun.inAlley(p);
            WitchsAtelier.LOGGER.info("[visualcheck] kalhn: he stands at {}; ticking {}, others {}", he == null ? null : he.position(), l.isPositionEntityTicking(BlockPos.containing(alley.mouth())),
                    l.getEntitiesOfClass(StrangerEntity.class, p.getBoundingBox().inflate(96)).stream().map(e -> e.position() + " " + e.running()).toList());
            if (he == null) he = StrangerRun.at(p, alley);
        }
    }

    static boolean owns(VisualCheck.Shot s) { return s.name().startsWith("kalhn_a"); }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int t) {
        var p = mc.player;
        if (p == null || alley == null || t < 0) return;
        var o = mc.options;
        boolean lab = p.level().dimension() == com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.LABYRINTH;
        if (lab && inAt < 0) {
            inAt = t;
            WitchsAtelier.LOGGER.info("[visualcheck] kalhn: in the labyrinth at film tick {}", t);
        }
        StrangerEntity s = he;
        boolean runs = false;
        Vec3 look = null;
        if (lab) runs = t - inAt < 150;
        else if (s != null && t > 60) {
            runs = s.runPhase().ordinal() > StrangerRun.Phase.MEET.ordinal() || s.isRemoved();
            double in = KalhnAlley.of(mc.getSingleplayerServer().overworld()) == null ? -1 : target(p.position());
            look = runs ? on(in) : s.getEyePosition();
        }
        // she stops before the mist and looks at it for a while
        if (now.name().startsWith("kalhn_a1") && !lab && runs && target(p.position()) > 0.2 && t < 330) runs = false;
        if (t % 10 == 0) WitchsAtelier.LOGGER.info("[visualcheck] kalhn: t {} she {} in {} he {} {} mist {}", t, p.position(), String.format("%.2f", target(p.position())), s == null ? null : s.position(), s == null ? null : s.runPhase(), String.format("%.2f", MistClient.thickness()));
        if (look != null) {
            Vec3 d = look.subtract(p.getEyePosition());
            p.setYRot(p.getYRot() + Mth.wrapDegrees(WayShots.yaw(d) - p.getYRot()) * 0.16f);
            p.setXRot(p.getXRot() + ((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())) * (runs ? 0.5f : 1) - p.getXRot()) * 0.12f);
        }
        boolean go = runs && t < now.film() - 5;
        o.keyUp.setDown(go);
        o.keySprint.setDown(go);
    }

    private static double target(Vec3 at) { return alley.in(at); }

    /** The place on the way she makes for: the mouth first, then always a little ahead. */
    private static Vec3 on(double in) {
        return (in < 0 ? alley.at(0.12) : alley.at(Math.min(1, in + 3.5 / alley.length()))).add(0, 1.5, 0);
    }
}
