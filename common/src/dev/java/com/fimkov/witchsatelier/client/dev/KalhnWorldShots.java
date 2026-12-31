package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.FerryEntity;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlace;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlan;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Function;

/** Kalhn where the world itself has made it, with the shore its ferry goes to. */
final class KalhnWorldShots {
    private KalhnWorldShots() {}

    private static boolean made;

    static void add(List<VisualCheck.Shot> out) {
        // where the eye is and what it looks at
        shot(out, "kalhn_x0_shore", 1500, 26, 100, s -> new Vec3[]{new Vec3(s.pier().getX() + 11, s.floor() + 9, s.land() + 13), new Vec3(s.cx(), 92, s.cz())});
        shot(out, "kalhn_x1_pier", 3000, 26, 60, s -> new Vec3[]{new Vec3(s.pier().getX() + 13, 70, s.land() - 9), new Vec3(s.pier().getX() - 4, 65, s.land() + 3)});
        shot(out, "kalhn_x2_air", 6000, 26, 60, s -> new Vec3[]{new Vec3(s.cx() - 135, 172, s.cz() + 160), new Vec3(s.cx(), 92, s.cz() + 10)});
        shot(out, "kalhn_x3_market", 3000, 12, 200, s -> new Vec3[]{new Vec3(s.cx() + 2, 76, s.cz() + 64), new Vec3(s.cx() + 2, 69, s.cz() + 84)});
        map(out);
        KalhnBench.add(out);
        TailorShots.add(out);
        ClothProbe.add(out);
        KalhnAlleyShots.add(out);
        KalhnPictures.add(out);
        shot(out, "kalhn_x4_landing", 3000, 26, 60, s -> new Vec3[]{new Vec3(s.cx() + 26, 69, s.cz() + 134), new Vec3(s.cx() + 2, 68, s.cz() + 100)});
        shot(out, "kalhn_x5_high", 6000, 32, 60, s -> new Vec3[]{new Vec3(s.cx() + 190, 230, s.cz() + s.run() + 250), new Vec3(s.cx(), 70, s.cz() + 60)});
        // from far beyond what is loaded: with Distant Horizons the town stands on the horizon
        shot(out, "kalhn_x7_far", 6000, 24, 60, s -> new Vec3[]{new Vec3(s.cx() + 420, 190, s.cz() + 760), new Vec3(s.cx(), 80, s.cz())});
        // three are killed, among them a trader and Nolnoa; those who come after them ring, cross and get off
        coming(out, "kalhn_z0_pier", 760, s -> new Vec3[]{new Vec3(s.pier().getX() - 8, 69, s.pier().getZ() + 9), new Vec3(s.pier().getX() + 1.5, 64.5, s.pier().getZ() - 2)});
        coming(out, "kalhn_z1_landing", 900, s -> new Vec3[]{new Vec3(s.cx() - 3.5, 68.5, s.cz() + 122.5), new Vec3(s.cx() + 7, 63.5, s.cz() + 115)});
        shot(out, "kalhn_x6_ferry", 3000, 26, 1000, s -> new Vec3[]{new Vec3(s.pier().getX() - 7, 69.5, s.pier().getZ() + 5), new Vec3(s.pier().getX() + 6, 64, s.pier().getZ() - 14)});
    }

    private static void shot(List<VisualCheck.Shot> out, String name, int time, int far, int film, Function<KalhnPlace.Site, Vec3[]> look) {
        out.add(new VisualCheck.Shot(name, far > 20 ? 900 : 460, l -> {
            KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
            if (s == null) { WitchsAtelier.LOGGER.info("[visualcheck] kalhn: no place in this world"); return; }
            var p = VisualCheck.player(l.getServer());
            p.setGameMode(GameType.SPECTATOR);
            if (!made) {
                made = true;
                long t0 = System.nanoTime();
                for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) l.getChunk((s.cx() >> 4) + x, (s.cz() >> 4) + z);
                WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} made in {} ms", s, (System.nanoTime() - t0) / 1_000_000);
            }
            p.teleportTo(l, s.cx(), 90, s.cz() + 90, 0, 0);
            l.setDayTime(time);
            l.setWeatherParameters(100000, 0, false, false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = true; mc.options.renderDistance().set(far); mc.options.fov().set(62); });
            VisualCheck.later(l, 60, () -> aim(l, look.apply(s)));
            VisualCheck.later(l, far > 20 ? 885 : 445, () -> {
                AABB all = AABB.of(KalhnPlan.bounds(s.cx(), s.cz())).inflate(8, 0, 300);
                var folk = l.getEntitiesOfClass(TownWitchEntity.class, all);
                var boats = l.getEntitiesOfClass(FerryEntity.class, all);
                WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} people ({} on their feet), {} ferry at {}", folk.size(), folk.stream().filter(e -> !e.isSleeping()).count(), boats.size(), boats.isEmpty() ? "-" : boats.get(0).position() + " away " + boats.get(0).away() + " rowed by " + boats.get(0).ferryman());
                if (name.contains("x6") && !boats.isEmpty() && !boats.get(0).away() && !boats.get(0).underway()) boats.get(0).castOff();
                aim(l, look.apply(s));
            });
        }, new Vec3(0, 200, 0), 0, 0, false, film, null));
    }

    /** The map in the hands of somebody who has nearly got there, then the cartographer who sells it. */
    private static void map(List<VisualCheck.Shot> out) {
        for (boolean trade : new boolean[]{true, false}) out.add(new VisualCheck.Shot(trade ? "kalhn_y0_trade" : "kalhn_y1_map", 400, l -> {
            KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
            if (s == null) { WitchsAtelier.LOGGER.info("[visualcheck] kalhn: no place in this world"); return; }
            l.setDayTime(3000);
            l.setWeatherParameters(100000, 0, false, false);
            var p = VisualCheck.player(l.getServer());
            p.setGameMode(GameType.CREATIVE);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = false; mc.options.renderDistance().set(12); mc.options.fov().set(70); });
            Vec3 at = new Vec3(s.pier().getX() + 0.5, s.floor() + 3, s.land() + 20.5);
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) l.setChunkForced(((int) at.x >> 4) + x, ((int) at.z >> 4) + z, true);
            p.teleportTo(l, at.x, at.y, at.z, 180, 0);
        }, new Vec3(0, 200, 0), 0, 0, false, 160, (l, t) -> {
            KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
            if (s == null || t != 10) return;
            var p = VisualCheck.player(l.getServer());
            Vec3 at = new Vec3(s.pier().getX() + 0.5, s.floor() + 3, s.land() + 20.5);
            p.getInventory().clearContent();
            double y = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
            p.teleportTo(l, at.x, y, at.z, 180, trade ? 8 : 38);
            if (!trade) {
                p.closeContainer();
                l.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, p.getBoundingBox().inflate(16)).forEach(net.minecraft.world.entity.Entity::discard);
                p.getInventory().setItem(p.getInventory().selected, com.fimkov.witchsatelier.trade.FerryMap.to(l, s.pier()));
                return;
            }
            p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 40));
            p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COMPASS));
            var v = net.minecraft.world.entity.EntityType.VILLAGER.create(l);
            v.moveTo(at.x, y, at.z - 2.5, 0, 0);
            v.setVillagerData(v.getVillagerData().setProfession(net.minecraft.world.entity.npc.VillagerProfession.CARTOGRAPHER).setLevel(2));
            v.setVillagerXp(20);
            var offers = new net.minecraft.world.item.trading.MerchantOffers();
            for (var kind : net.minecraft.world.entity.npc.VillagerTrades.TRADES.get(net.minecraft.world.entity.npc.VillagerProfession.CARTOGRAPHER).get(2)) {
                var o = kind.getOffer(v, l.random);
                if (o != null) offers.add(o);
            }
            v.setOffers(offers);
            WitchsAtelier.LOGGER.info("[visualcheck] kalhn: the cartographer offers {}", offers.stream().map(o -> o.getResult().getHoverName().getString()).toList());
            l.addFreshEntity(v);
            v.setNoAi(true);
            VisualCheck.later(l, 20, () -> v.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND));
        }));
    }

    private static void coming(List<VisualCheck.Shot> out, String name, int film, Function<KalhnPlace.Site, Vec3[]> look) {
        boolean first = name.contains("z0");
        out.add(new VisualCheck.Shot(name, first ? 480 : 130, l -> {
            KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
            if (s == null) return;
            var p = VisualCheck.player(l.getServer());
            p.setGameMode(GameType.SPECTATOR);
            l.setDayTime(3000);
            l.setWeatherParameters(100000, 0, false, false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = false; mc.options.renderDistance().set(12); mc.options.fov().set(62); });
            VisualCheck.later(l, 30, () -> aim(l, look.apply(s)));
            // the cartographer of an earlier shot stands in the way
            if (first) VisualCheck.later(l, 300, () -> l.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, new AABB(s.pier()).inflate(60)).forEach(v -> { WitchsAtelier.LOGGER.info("[visualcheck] kalhn: a villager at {}", v.position()); v.discard(); }));
            if (first) VisualCheck.later(l, 460, () -> {
                int n = 0;
                WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} in the town", l.getEntitiesOfClass(TownWitchEntity.class, AABB.of(KalhnPlan.bounds(s.cx(), s.cz())).inflate(8)).size());
                for (TownWitchEntity e : l.getEntitiesOfClass(TownWitchEntity.class, AABB.of(KalhnPlan.bounds(s.cx(), s.cz())).inflate(8)))
                    if (e.kin() == com.fimkov.witchsatelier.entity.TownLook.NOLNOA || e.child() && n < 9 && (n += 9) > 0 || e.shop() == 2) { e.kill(); }
                WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} places are free", com.fimkov.witchsatelier.world.kalhn.KalhnKeeper.hasten(l));
            });
        }, new Vec3(0, 200, 0), 0, 0, false, film, (l, t) -> {
            KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
            if (s == null) return;
            if (t == 0 || t == 5) { VisualCheck.player(l.getServer()).setGameMode(GameType.SPECTATOR); aim(l, look.apply(s)); }
            if (t % 100 == 0) WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} t {}: {}", name, t, l.getEntitiesOfClass(TownWitchEntity.class, new AABB(s.pier()).inflate(150, 20, 150), e -> e.pier() != null).stream().map(e -> e.kin() + " " + e.position() + " on " + (e.ferry() != null)).toList());
        }));
    }

    static void aim(ServerLevel l, Vec3[] look) {
        var p = VisualCheck.player(l.getServer());
        Vec3 d = look[1].subtract(look[0]);
        p.getInventory().clearContent();
        p.teleportTo(l, look[0].x, look[0].y - p.getEyeHeight(), look[0].z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
    }
}
