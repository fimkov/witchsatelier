package com.fimkov.witchsatelier.dev;

import com.fimkov.witchsatelier.entity.FerryEntity;
import com.fimkov.witchsatelier.entity.TownTrades;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlace;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlan;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static com.fimkov.witchsatelier.dev.DuoServer.*;



/** Two real clients go to Kalhn together: over with the ferry, one without a hat first; to the same counter; to the same people. */
final class KalhnDuo {
    private KalhnDuo() {}

    private static KalhnPlace.Site at;
    private static FerryEntity boat;
    private static TownWitchEntity seller, passer;
    private static double worst;

    private static ServerLevel world() { return server.overworld(); }

    private static List<TownWitchEntity> folk() { return world().getEntitiesOfClass(TownWitchEntity.class, AABB.of(KalhnPlan.bounds(at.cx(), at.cz())).inflate(8, 0, 300)); }

    private static void go(ServerPlayer p, Vec3 to, Item hat) {
        p.setGameMode(GameType.SURVIVAL);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, -1, 9, false, false));
        p.setItemSlot(EquipmentSlot.HEAD, hat == null ? ItemStack.EMPTY : new ItemStack(hat));
        p.teleportTo(world(), to.x, to.y, to.z, 180, 5);
    }

    private static Vec3 deck(double x, double z) { return boat.world(boat.position(), x, FerryEntity.DECK, z); }

    private static boolean on(ServerPlayer p) { return p != null && boat.aboard(p); }

    private static int count(ServerPlayer p, Item what) { return p.getInventory().countItem(what); }

    private static void purse(ServerPlayer p, int n) {
        p.getInventory().clearContent();
        p.getInventory().add(new ItemStack(Items.EMERALD, n));
    }

    static void steps() {
        joined();
        step("the town has a place", 400, () -> world().setDayTime(3000), () -> (at = KalhnPlace.of(world().getSeed())) != null);
        step("both are at the pier, and the ferry", 1200, () -> {
            Vec3 pier = Vec3.atBottomCenterOf(at.pier().offset(-1, 0, 2));
            go(coco(), pier, ModItems.APPRENTICE_HAT.get());
            go(agott(), pier.add(-1, 0, 0), null);
        }, () -> {
            var all = world().getEntitiesOfClass(FerryEntity.class, new AABB(at.pier()).inflate(30, 12, at.run() + 40));
            // a world in which a check has sent everybody away gets its ferry anew
            if (age == 300 && (all.isEmpty() || all.get(0).ferryman() == null)) {
                all.forEach(net.minecraft.world.entity.Entity::discard);
                if (folk().isEmpty()) KalhnPlan.get().folk.settle(world(), at.cx(), at.cz());
                KalhnPlan.get().folk.launch(world(), at.cx(), at.cz(), at.run(), com.fimkov.witchsatelier.world.kalhn.KalhnPier.bell(at.pier()));
                return false;
            }
            if (all.isEmpty() || all.get(0).ferryman() == null) return false;
            boat = all.get(0);
            return true;
        });
        if (!java.nio.file.Files.exists(DuoServer.DIR.resolve("ferry"))) {
        step("it comes when Coco rings", 1600, () -> { }, () -> {
            if (boat.away() && !boat.underway()) return true;
            if (!boat.underway() && age % 60 == 1) for (var q : net.minecraft.core.BlockPos.betweenClosed(at.pier().offset(-12, -4, -12), at.pier().offset(12, 6, 12)))
                if (world().getBlockEntity(q) instanceof BellBlockEntity b) b.onHit(Direction.NORTH);
            return false;
        });
        step("shot", 40, () -> both("k0_pier"), () -> age > 20);
        step("with Agott on board without a hat it stays", 200, () -> { go(coco(), deck(-1, 1), ModItems.APPRENTICE_HAT.get()); go(agott(), deck(-1, -1), null); }, () -> age > 190);
        check("it has not gone", () -> !boat.underway() && boat.away() && on(coco()) && on(agott()));
        step("with hats on both it casts off", 200, () -> agott().setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.WITCH_HAT.get())), boat()::underwayNow);
        step("Agott sits down", 60, () -> boat.sit(agott(), 1), () -> agott().getVehicle() == boat && age > 30);
        step("shot", 40, () -> both("k1_over"), () -> age > 20);
        step("they are over, both still on board", 1600, () -> worst = 0, () -> {
            if (!on(coco()) || !on(agott())) { say("Coco on board %s, Agott %s", on(coco()), on(agott())); return true; }
            return !boat.underway() && !boat.away();
        });
        check("both are on board at the town", () -> !boat.away() && on(coco()) && on(agott()));
        step("people are up", 900, () -> agott().stopRiding(), () -> folk().size() > 60);
        step("a seller stands ready", 1200, () -> {
            go(coco(), new Vec3(at.cx() + 2, 69, at.cz() + 84), ModItems.APPRENTICE_HAT.get());
            go(agott(), new Vec3(at.cx() + 3, 69, at.cz() + 84), ModItems.APPRENTICE_HAT.get());
        }, () -> (seller = folk().stream().filter(e -> e.trades() && e.shop() != TownTrades.NOLNOA).findFirst().orElse(null)) != null && age > 60);
        step("both stand before the same counter", 60, () -> {
            Vec3 f = seller.position().add(Vec3.directionFromRotation(0, seller.yBodyRot).scale(2.4));
            say("the seller %s at %s", seller.shop(), seller.position());
            purse(coco(), 64); purse(agott(), 64);
            coco().teleportTo(f.x + 0.5, f.y + 0.1, f.z); agott().teleportTo(f.x - 0.5, f.y + 0.1, f.z);
        }, () -> age > 40);
        step("both open it", 60, () -> orderBoth("tap:" + seller.getId()), () -> age > 40);
        step("shot", 40, () -> both("k2_counter"), () -> age > 20);
        int[] had = new int[1];
        for (int i = 0; i < 16; i++) {
            int n = i;
            step("buy " + i, 30, () -> { if (n == 0) had[0] = left(); order(n % 2 == 0 ? "Coco" : "Agott", "buy:0"); }, () -> age > 12);
        }
        check("all of it was sold and no more than there was", () -> {
            var o = seller.offers().get(0);
            int c = count(coco(), o.getResult().getItem()), a = count(agott(), o.getResult().getItem()), each = o.getResult().getCount();
            int spent = 128 - count(coco(), Items.EMERALD) - count(agott(), Items.EMERALD);
            say("%s: %d there, Coco has %d, Agott %d, %d emeralds paid at %d, %d left", o.getResult(), had[0], c, a, spent, o.getCostA().getCount(), left());
            return left() == 0 && (c + a) == had[0] * each && spent == had[0] * o.getCostA().getCount() && c > 0 && a > 0;
        });
        step("shot", 40, () -> both("k3_sold"), () -> age > 20);
        step("they go", 40, () -> orderBoth("close"), () -> age > 20);
        step("both speak to the same passer-by", 300, () -> {
            passer = folk().stream().filter(e -> !e.trades() && !e.child() && !e.rows() && !e.isSleeping() && e.shop() == 0 && !e.isPassenger()).findFirst().orElseThrow();
            Vec3 f = passer.position();
            coco().teleportTo(f.x + 1.2, f.y + 0.2, f.z); agott().teleportTo(f.x - 1.2, f.y + 0.2, f.z);
        }, () -> {
            if (age == 30) order("Coco", "tap:" + passer.getId());
            if (age == 40) order("Agott", "tap:" + passer.getId());
            if (age == 60) orderBoth("look");
            return age > 80;
        });
        step("shot", 40, () -> both("k4_talk"), () -> age > 20);
        com.fimkov.witchsatelier.world.kalhn.KalhnAlley[] alley = new com.fimkov.witchsatelier.world.kalhn.KalhnAlley[1];
        step("the Stranger stands at an alley", 400, () -> { }, () -> {
            var all = com.fimkov.witchsatelier.world.kalhn.KalhnAlley.of(world());
            if (all == null) return false;
            if (alley[0] == null) for (var q : all) for (int k = 0; k < 24 && alley[0] == null; k++) {
                double w = k * Math.PI / 12;
                Vec3 p = q.mouth().add(Math.cos(w) * 13, 0, Math.sin(w) * 13);
                var c = com.fimkov.witchsatelier.entity.TownWays.settle(world(), net.minecraft.core.BlockPos.containing(p));
                if (c == null || !KalhnPlan.get().town.walk(p.x - at.cx(), p.z - at.cz()) || q.at(0.6).distanceTo(p) < 19) continue;
                Vec3 feet = Vec3.atBottomCenterOf(c).add(0, 0.6, 0);
                if (world().clip(new net.minecraft.world.level.ClipContext(feet.add(0, 1, 0), q.mouth().add(0, 1.5, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, coco())).getType()
                        != net.minecraft.world.phys.HitResult.Type.MISS) continue;
                alley[0] = q;
                coco().teleportTo(feet.x, feet.y, feet.z);
                agott().teleportTo(feet.x, feet.y, feet.z);
                age = 0;
            }
            if (alley[0] == null || age < 60) return false;
            com.fimkov.witchsatelier.entity.StrangerRun.at(coco(), alley[0]);
            say("he stands at %s", alley[0].mouth());
            return true;
        });
        step("both run after him into the mist and are in one city", 20 * 60, () -> { }, () -> {
            Vec3 m = alley[0].mouth(), e = alley[0].at(1);
            // she who sees him looks at him first, and he runs
            if (age == 1) orderBoth("chase");
            if (age == 25) orderBoth(String.format(java.util.Locale.ROOT, "along:%.2f,%.2f,%.2f,%.2f", m.x, m.z, e.x, e.z));
            if (age % 60 == 0) for (var p : java.util.List.of(coco(), agott())) say("%s %.2f in the alley, mist %.2f", p.getGameProfile().getName(), alley[0].in(p.position()), com.fimkov.witchsatelier.world.labyrinth.Mists.thick(p));
            return lab(coco()) && lab(agott());
        });
        check("they are near each other", () -> { say("%.1f apart", coco().distanceTo(agott())); return coco().distanceTo(agott()) < 60; });
        DuoServer.wait(80);
        step("shot", 40, () -> both("k5_city"), () -> age > 20);
        step("both are home in Kalhn", 1200, () -> {
            orderBoth("stop");
            var lives = com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives.of(server);
            lives.all().forEach(one -> lives.end(one, com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives.Cause.COMMAND));
        }, () -> age > 100 && !lab(coco()) && !lab(agott()));
        check("where they went in", () -> {
            say("Coco %.1f, Agott %.1f from the alley", coco().position().distanceTo(alley[0].at(0.5)), agott().position().distanceTo(alley[0].at(0.5)));
            return coco().position().distanceTo(alley[0].at(0.5)) < 25 && agott().position().distanceTo(alley[0].at(0.5)) < 25;
        });
        }
        // while both were away the town was put down, and the ferry is another object now
        step("the ferry is found again", 600, () -> { agott().setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.WITCH_HAT.get())); Vec3 q = at.pier().getCenter(); coco().teleportTo(q.x - 1, q.y - 0.4, q.z + 2); agott().teleportTo(q.x - 2, q.y - 0.4, q.z + 2); }, () -> {
            var all = world().getEntitiesOfClass(FerryEntity.class, new AABB(at.pier()).inflate(30, 12, at.run() + 40), f -> !f.isRemoved() && f.ferryman() != null);
            if (age < 60 || all.isEmpty()) return false;
            boat = all.get(0);
            return !boat.underway();
        });
        for (int k = 0; k < 2; k++) {
            boolean far = k == 1;
            String how = far ? "far out" : "just off the town";
            // it lies at the town, or comes back there first
            if (far) step("the ferry is at the town again", 1400, () -> agott().teleportTo(at.pier().getX() - 1.5, at.pier().getY() + 0.1, at.pier().getZ() + 2.5), () -> {
                if (age % 100 == 50 && !boat.underway() && boat.away()) { Vec3 b = deck(-1, -1); agott().teleportTo(b.x, b.y, b.z); }
                return !boat.underway() && !boat.away();
            });
            step("Coco is on the ferry, " + how, 1600, () -> {
                Vec3 a = deck(-1, 1), b = deck(-1, -1);
                coco().teleportTo(a.x, a.y, a.z); agott().teleportTo(b.x, b.y, b.z);
            }, () -> boat.underway() && (!far || boat.getZ() > at.pier().getZ() - at.run() / 2.0));
            step("she leaves the game", 200, () -> order("Coco", "leave:" + (far ? 3001 : 3000)), () -> coco() == null);
            step("and is back", 1200, () -> {}, () -> coco() != null && coco().tickCount > 40);
            check("she stands on a pier, " + how, () -> { say("Coco at %s, on ground %s", coco().position(), coco().onGround()); return coco().isAlive() && coco().onGround() && !coco().isInWater(); });
            step("the ferry got there with Agott", 1600, () -> {}, () -> !boat.isRemoved() && !boat.underway() && boat.away() && on(agott()));
        }
        step("end", 60, () -> { say("DONE, %d failed", failed); orderBoth("quit"); }, () -> age > 40);
        step("stop", 5, () -> server.halt(false), () -> true);
    }

    private static boolean lab(net.minecraft.server.level.ServerPlayer p) { return p != null && p.level().dimension() == com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.LABYRINTH; }

    private static int left() { var o = seller.offers().get(0); return o.getMaxUses() - o.getUses(); }

    private interface Under { boolean underwayNow(); }

    private static Under boat() { return () -> boat.underway(); }
}
