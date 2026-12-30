package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.KnightMoralisEntity;
import com.fimkov.witchsatelier.entity.Taboo;
import com.fimkov.witchsatelier.entity.TownAlarm;
import com.fimkov.witchsatelier.entity.TownLook;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** The people of Kalhn when somebody attacks one of them. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class TownAlarmGameTests {
    private TownAlarmGameTests() {}

    /** A square of their own, far from the other tests and out of earshot of each other. */
    private static final class Square {
        final ServerLevel l;
        final BlockPos at;
        final ServerPlayer p;
        final List<TownWitchEntity> all = new ArrayList<>();

        Square(GameTestHelper h, int n) {
            l = h.getLevel();
            at = new BlockPos(7000 + n * 96, 120, 7000);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) l.setChunkForced((at.getX() >> 4) + x, (at.getZ() >> 4) + z, true);
            for (BlockPos q : BlockPos.betweenClosed(at.offset(-20, -1, -20), at.offset(20, 6, 20))) l.setBlock(q, (q.getY() < at.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
            for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new AABB(at).inflate(40))) e.discard();
            // whoever a run that failed left in the saved world only comes in with the chunks, some ticks later
            h.onEachTick(() -> { for (TownWitchEntity e : l.getEntitiesOfClass(TownWitchEntity.class, new AABB(at).inflate(48))) if (!all.contains(e)) e.discard(); });
            p = h.makeMockServerPlayerInLevel();
            p.setGameMode(GameType.SURVIVAL);
            stand(0, 0, 0);
        }

        void stand(double x, double z, float yaw) {
            p.moveTo(at.getX() + 0.5 + x, at.getY(), at.getZ() + 0.5 + z, yaw, 10);
            p.setYHeadRot(yaw);
        }

        TownWitchEntity person(int seed, int kin, double x, double z) {
            TownWitchEntity e = ModEntities.TOWN_WITCH.get().create(l);
            e.setLook(seed, kin, 0);
            BlockPos q = at.offset((int) Math.round(x), 0, (int) Math.round(z));
            e.moveTo(q.getX() + 0.5, q.getY(), q.getZ() + 0.5, 180, 0);
            e.live(List.of(new TownWitchEntity.Stop(0, TownWitchEntity.ABOUT, q, 180)), List.of());
            l.addFreshEntity(e);
            all.add(e);
            return e;
        }

        /** Grown and hale: the seed is looked for, as the old do not fight. */
        TownWitchEntity grown(double x, double z) {
            int seed = 3 + all.size() * 40;
            while (TownLook.of(seed, TownLook.GROWN, 0).old()) seed++;
            return person(seed, TownLook.GROWN, x, z);
        }

        void hit(TownWitchEntity e, float amount) { e.invulnerableTime = 0; e.hurt(l.damageSources().playerAttack(p), amount); }

        String told() {
            StringBuilder b = new StringBuilder();
            for (TownWitchEntity e : all) b.append(" | ").append(e.child() ? "child" : "grown").append(e.guarding() ? " guards" : e.hiding() ? " hides" : " calm").append(String.format(" %.1f off, health %.0f, ", e.distanceTo(p), e.getHealth())).append(e.state());
            return b.toString();
        }

        void done(GameTestHelper h) {
            for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new AABB(at).inflate(48))) e.discard();
            p.getServer().getPlayerList().remove(p);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) l.setChunkForced((at.getX() >> 4) + x, (at.getZ() >> 4) + z, false);
            h.succeed();
        }
    }

    @GameTest(template = "empty", batch = "kalhn_alarm_1", timeoutTicks = 400)
    public static void aBlowBringsGuardsAndTheChildrenGetBehindThem(GameTestHelper h) {
        Square s = new Square(h, 0);
        TownWitchEntity struck = s.grown(0, 2);
        s.grown(5, 6);
        s.grown(-5, 6);
        TownWitchEntity a = s.person(9, TownLook.CHILD, 2, 5), b = s.person(17, TownLook.CHILD, -2, 5);
        h.runAfterDelay(20, () -> s.hit(struck, 3));
        h.runAfterDelay(170, () -> {
            long guards = s.all.stream().filter(TownWitchEntity::guarding).count();
            h.assertTrue(guards >= 2 && guards <= TownAlarm.GUARDS, "two or three should step in, not " + guards + s.told());
            h.assertTrue(struck.guarding(), "the one struck should stand their ground");
            h.assertTrue(s.all.stream().mapToInt(TownWitchEntity::casts).sum() > 0, "no guard cast anything");
            for (TownWitchEntity c : List.of(a, b)) {
                h.assertTrue(c.hiding(), "a child should keep out of the way");
                double nearest = s.all.stream().filter(TownWitchEntity::guarding).mapToDouble(g -> g.distanceTo(s.p)).min().orElse(0);
                h.assertTrue(c.distanceTo(s.p) > nearest, "a child stands nearer to the attacker than the guards: " + c.distanceTo(s.p) + " and " + nearest);
            }
            h.assertTrue(s.p.getHealth() == s.p.getMaxHealth(), "their magic must not wound a body");
            h.assertTrue(TownAlarm.shuns(s.p) && TownAlarm.blows(s.p) == TownAlarm.BLOW, "the town should remember it");
            s.done(h);
        });
    }

    @GameTest(template = "empty", batch = "kalhn_alarm_2", timeoutTicks = 200)
    public static void noPlayerWoundsAChildOfKalhn(GameTestHelper h) {
        Square s = new Square(h, 1);
        TownWitchEntity c = s.person(9, TownLook.CHILD, 0, 2);
        h.runAfterDelay(10, () -> {
            s.hit(c, 50);
            h.assertTrue(c.isAlive() && c.getHealth() == c.getMaxHealth(), "the child was wounded");
            h.assertTrue(Taboo.of(s.p) == TownAlarm.AT_CHILD * TownAlarm.DEBT, "the Pact should count it: " + Taboo.of(s.p));
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(c.hiding() && c.distanceTo(s.p) > 4, "the child should run: " + c.distanceTo(s.p) + s.told());
            s.done(h);
        });
    }

    @GameTest(template = "empty", batch = "kalhn_alarm_3", timeoutTicks = 200)
    public static void theyKeepAnEyeOnADrawnSword(GameTestHelper h) {
        Square s = new Square(h, 2);
        TownWitchEntity e = s.grown(0, 3);
        s.p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        boolean[] wary = {false};
        h.onEachTick(() -> wary[0] |= e.act() == TownWitchEntity.WARY);
        h.runAfterDelay(60, () -> {
            h.assertTrue(wary[0], "a sword pointed at them should put them on their guard");
            h.assertTrue(e.distanceTo(s.p) > 3.3, "they should step back: " + e.distanceTo(s.p));
            h.assertTrue(!e.guarding() && !TownAlarm.shuns(s.p), "a look is not an attack");
            s.p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
            s.p.getInventory().add(new ItemStack(Items.ARROW, 4));
            s.p.startUsingItem(InteractionHand.MAIN_HAND);
        });
        h.runAfterDelay(150, () -> {
            h.assertTrue(e.guarding(), "an arrow on the string is a threat");
            s.done(h);
        });
    }

    /** Whoever was already wary of the sword must not stay standing there once it comes down. */
    @GameTest(template = "empty", batch = "kalhn_alarm_7", timeoutTicks = 300)
    public static void theWaryRunTooWhenTheBlowFalls(GameTestHelper h) {
        Square s = new Square(h, 6);
        TownWitchEntity struck = s.grown(0, 2), c = s.person(9, TownLook.CHILD, 0.0, 4);
        s.p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        boolean[] wary = {false};
        h.onEachTick(() -> {
            if (!TownAlarm.shuns(s.p)) wary[0] |= c.act() == TownWitchEntity.WARY;
            double x = c.getX() - s.p.getX(), z = c.getZ() - s.p.getZ();
            s.p.setXRot(0);
            s.p.setYRot((float) Math.toDegrees(Math.atan2(-x, z)));
            s.p.setYHeadRot(s.p.getYRot());
        });
        h.runAfterDelay(5, () -> struck.moveTo(s.at.getX() + 2.5, s.at.getY(), s.at.getZ() + 2.5));
        h.runAfterDelay(60, () -> { h.assertTrue(wary[0], "the child should have been wary first" + s.told()); s.hit(struck, 3); });
        h.runAfterDelay(120, () -> {
            h.assertTrue(c.hiding() && c.act() != TownWitchEntity.WARY, "the child still stands there" + s.told());
            s.done(h);
        });
    }

    @GameTest(template = "empty", batch = "kalhn_alarm_4", timeoutTicks = 200)
    public static void whoStruckOneOfThemIsNotServed(GameTestHelper h) {
        Square s = new Square(h, 3);
        TownWitchEntity far = s.person(23, TownLook.GROWN, 0, 3);
        s.p.getPersistentData().putLong(TownAlarm.GRUDGE, s.l.getGameTime() + 1000);
        far.interact(s.p, InteractionHand.MAIN_HAND);
        h.assertTrue(far.act() == TownWitchEntity.REFUSE, "they should turn away, not " + far.act());
        s.p.getPersistentData().putLong(TownAlarm.GRUDGE, s.l.getGameTime());
        h.assertTrue(!TownAlarm.shuns(s.p), "it is forgotten in time");
        s.done(h);
    }

    @GameTest(template = "empty", batch = "kalhn_alarm_5", timeoutTicks = 700)
    public static void whoGoesOnMeetsTheKnights(GameTestHelper h) {
        Square s = new Square(h, 4);
        TownWitchEntity dead = s.grown(0, 2), sees = s.grown(0, 9);
        boolean[] signal = {false}, sent = {false};
        h.runAfterDelay(20, () -> s.hit(dead, 100));
        h.onEachTick(() -> {
            signal[0] |= sees.act() == TownWitchEntity.SIGNAL;
            if (sent[0] || !signal[0]) return;
            var knights = s.l.getEntitiesOfClass(KnightMoralisEntity.class, new AABB(s.at).inflate(40));
            if (knights.isEmpty()) return;
            sent[0] = true;
            h.assertTrue(knights.stream().allMatch(k -> k.isHunting(s.p)), "the knights should come for the killer");
            h.assertTrue(Taboo.huntOf(s.p) != 0, "the hunt should be on");
            s.done(h);
        });
    }

    @GameTest(template = "empty", batch = "kalhn_alarm_6", timeoutTicks = 1100)
    public static void afterwardsTheyGoBackToTheirDay(GameTestHelper h) {
        Square s = new Square(h, 5);
        TownWitchEntity a = s.grown(0, 2), b = s.person(9, TownLook.CHILD, 4, 5);
        h.runAfterDelay(20, () -> s.hit(a, 2));
        h.runAfterDelay(120, () -> s.stand(-80, 0, 0));
        h.runAfterDelay(1000, () -> {
            for (TownWitchEntity e : s.all) h.assertTrue(!e.guarding() && !e.hiding() && e.act() < TownWitchEntity.HALT && e.posture() == TownWitchEntity.STAND, "still afraid: " + e.state());
            h.assertTrue(a.isAlive() && b.isAlive(), "someone was lost");
            s.done(h);
        });
    }
}
