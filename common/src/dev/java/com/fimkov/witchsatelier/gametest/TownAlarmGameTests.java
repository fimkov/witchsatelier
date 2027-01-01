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

    /** Friends step up to each other and shake hands, children clap; then the one talks and the other listens, and nobody is left with a gesture. */
    @GameTest(template = "empty", batch = "kalhn_hands", timeoutTicks = 900)
    public static void theyShakeHandsAndThenTalk(GameTestHelper h) {
        Square s = new Square(h, 20);
        s.stand(14, 14, 0);
        TownWitchEntity[] of = {s.grown(-6, 0), s.grown(-3, 0), s.person(9, TownLook.CHILD, 4, 0), s.person(17, TownLook.CHILD, 6, 2)};
        for (TownWitchEntity e : of) e.cordial = true;
        boolean[] met = new boolean[2], talked = new boolean[2];
        double[] far = new double[2];
        h.onEachTick(() -> { for (int i = 0; i < 2; i++) {
            TownWitchEntity a = of[2 * i], b = of[2 * i + 1];
            int both = i == 0 ? TownWitchEntity.SHAKE : TownWitchEntity.PATTY;
            if (a.act() == both && b.act() == both) { met[i] = true; far[i] = Math.max(far[i], a.distanceTo(b)); }
            if (met[i] && (a.act() == TownWitchEntity.LISTEN && (b.act() == TownWitchEntity.TALK || b.act() == TownWitchEntity.WHISPER) || b.act() == TownWitchEntity.LISTEN && (a.act() == TownWitchEntity.TALK || a.act() == TownWitchEntity.WHISPER))) talked[i] = true;
        } });
        h.succeedWhen(() -> {
            h.assertTrue(met[0] && met[1], "hands met: grown " + met[0] + ", children " + met[1] + s.told());
            h.assertTrue(talked[0] && talked[1], "then one talked and one listened: " + talked[0] + ", " + talked[1] + s.told());
            h.assertTrue(far[0] < 1.4 && far[1] < 1.15, "too far apart for their arms: " + far[0] + ", " + far[1]);
            s.done(h);
        });
    }

    @GameTest(template = "empty", batch = "kalhn_alarm_1", timeoutTicks = 400)
    public static void aDeathBringsGuardsAndTheChildrenGetBehindThem(GameTestHelper h) {
        Square s = new Square(h, 0);
        TownWitchEntity struck = s.grown(0, 2);
        s.grown(5, 6);
        s.grown(-5, 6);
        s.grown(0, 8);
        TownWitchEntity a = s.person(9, TownLook.CHILD, 2, 5), b = s.person(17, TownLook.CHILD, -2, 5);
        h.runAfterDelay(20, () -> s.hit(struck, 100));
        h.runAfterDelay(170, () -> {
            long guards = s.all.stream().filter(TownWitchEntity::guarding).count();
            h.assertTrue(guards >= 2 && guards <= TownAlarm.GUARDS + TownAlarm.HELPERS, "two or three should step in, not " + guards + s.told());
            h.assertTrue(s.all.stream().mapToInt(TownWitchEntity::casts).sum() > 0, "no guard cast anything");
            for (TownWitchEntity c : List.of(a, b)) {
                h.assertTrue(c.hiding(), "a child should keep out of the way");
                double nearest = s.all.stream().filter(TownWitchEntity::guarding).mapToDouble(g -> g.distanceTo(s.p)).min().orElse(0);
                h.assertTrue(c.distanceTo(s.p) > nearest, "a child stands nearer to the attacker than the guards: " + c.distanceTo(s.p) + " and " + nearest);
            }
            h.assertTrue(Taboo.of(s.p) == 0, "a blow is no matter for the Pact: " + Taboo.of(s.p));
            h.assertTrue(TownAlarm.shuns(s.p) && TownAlarm.blows(s.p) == TownAlarm.DEATH, "the town should remember it");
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
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(!TownAlarm.shuns(s.p) && !c.hiding(), "it may have been an accident" + s.told());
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
            h.assertTrue(e.act() == TownWitchEntity.WARY && !e.guarding(), "an arrow on the string makes them wary, no more" + s.told());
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
        h.runAfterDelay(60, () -> { h.assertTrue(wary[0], "the child should have been wary first" + s.told()); s.hit(struck, 100); });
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

    /** They fight back with spells the Pact allows, do not kill, and in the end the wind carries the attacker to the landing. */
    @GameTest(template = "empty", batch = "kalhn_alarm_5", timeoutTicks = 1600)
    public static void theyFightBackAndCarryTheAttackerOut(GameTestHelper h) {
        Square s = new Square(h, 4);
        TownWitchEntity struck = s.grown(0, 4);
        s.grown(0, 8);
        s.grown(4, 7);
        s.grown(-4, 7);
        BlockPos landing = s.at.offset(-17, 0, -17);
        for (TownWitchEntity e : s.all) e.town(s.at.above(30), landing);
        for (BlockPos q : BlockPos.betweenClosed(s.at.offset(-12, 0, -16), s.at.offset(-10, 14, -6))) s.l.setBlock(q, Blocks.STONE.defaultBlockState(), 2);
        boolean[] hurt = {false}, carried = {false}, high = {false};
        int[] forbidden = {0};
        h.runAfterDelay(20, () -> s.hit(struck, 100));
        h.onEachTick(() -> {
            s.p.invulnerableTime = Math.min(s.p.invulnerableTime, 10);
            hurt[0] |= s.p.getHealth() < s.p.getMaxHealth();
            for (var spell : com.fimkov.witchsatelier.glyph.GlyphService.activeSpells(s.l)) if (s.all.stream().anyMatch(e -> e.getUUID().equals(spell.caster)) && Taboo.forbidden(spell.program)) forbidden[0]++;
            h.assertTrue(s.p.isAlive(), "they killed the attacker");
            if (com.fimkov.witchsatelier.entity.TownWind.has(s.p)) {
                carried[0] = true;
                // the mock player has no client to move it
                s.p.move(net.minecraft.world.entity.MoverType.SELF, s.p.getDeltaMovement());
                high[0] |= s.p.getY() > s.at.getY() + 6;
            } else if (carried[0]) {
                h.assertTrue(hurt[0], "their spells did nothing");
                h.assertTrue(forbidden[0] == 0, "they cast forbidden magic");
                h.assertTrue(high[0], "the wind should lift them over the roofs");
                h.assertTrue(s.p.position().distanceTo(Vec3.atBottomCenterOf(landing)) < 3, "set down in the wrong place: " + s.p.position() + " for " + landing);
                h.assertTrue(s.l.getEntitiesOfClass(KnightMoralisEntity.class, new AABB(s.at).inflate(48)).isEmpty() && Taboo.huntOf(s.p) == 0, "the knights have no part in a brawl");
                s.done(h);
            }
        });
    }

    /** A blow may be an accident: nobody fights, nobody bears a grudge. */
    @GameTest(template = "empty", batch = "kalhn_alarm_9", timeoutTicks = 300)
    public static void aBlowIsLetPass(GameTestHelper h) {
        Square s = new Square(h, 8);
        TownWitchEntity struck = s.grown(0, 2);
        s.grown(4, 5);
        boolean[] started = {false};
        h.onEachTick(() -> {
            started[0] |= struck.act() == TownWitchEntity.STARTLE;
            for (TownWitchEntity e : s.all) h.assertTrue(!e.guarding() && !e.hiding() && e.casts() == 0, "a blow should not make them fight" + s.told());
        });
        for (int t = 20; t <= 100; t += 40) h.runAfterDelay(t, () -> s.hit(struck, 3));
        h.runAfterDelay(200, () -> {
            h.assertTrue(started[0], "the one struck should start");
            h.assertTrue(!TownAlarm.shuns(s.p) && s.p.getHealth() == s.p.getMaxHealth(), "the town should not mind a blow");
            s.done(h);
        });
    }

    /** The knights come for forbidden magic that one of the town has seen. */
    @GameTest(template = "empty", batch = "kalhn_alarm_8", timeoutTicks = 700)
    public static void forbiddenMagicBringsTheKnights(GameTestHelper h) {
        Square s = new Square(h, 7);
        s.grown(0, 9);
        boolean[] sent = {false};
        h.runAfterDelay(20, () -> Taboo.cast(s.p, new com.fimkov.witchsatelier.spell.SpellProgram(com.fimkov.witchsatelier.glyph.model.Sigil.EARTH, null, com.fimkov.witchsatelier.spell.SpellProgram.Form.PETRIFY, false,
                s.p.position(), new Vec3(0, 1, 0), new Vec3(0, 1, 0), 1, 1, 20, false, false, false, 0, 0, 0, false, 0)));
        h.onEachTick(() -> {
            s.p.setHealth(s.p.getMaxHealth());
            if (sent[0]) return;
            var knights = s.l.getEntitiesOfClass(KnightMoralisEntity.class, new AABB(s.at).inflate(40));
            if (knights.isEmpty()) return;
            sent[0] = true;
            h.assertTrue(knights.stream().allMatch(k -> k.isHunting(s.p)), "the knights should come for the caster");
            s.done(h);
        });
    }

    @GameTest(template = "empty", batch = "kalhn_alarm_6", timeoutTicks = 1100)
    public static void afterwardsTheyGoBackToTheirDay(GameTestHelper h) {
        Square s = new Square(h, 5);
        TownWitchEntity dead = s.grown(0, 2), a = s.grown(0, 6), b = s.person(9, TownLook.CHILD, 4, 5);
        h.runAfterDelay(20, () -> s.hit(dead, 100));
        h.runAfterDelay(120, () -> s.stand(-80, 0, 0));
        h.runAfterDelay(1000, () -> {
            for (TownWitchEntity e : s.all) if (e != dead) h.assertTrue(!e.guarding() && !e.hiding() && !TownWitchEntity.alarmed(e.act()) && e.posture() == TownWitchEntity.STAND, "still afraid: " + e.state());
            h.assertTrue(a.isAlive() && b.isAlive(), "someone was lost");
            s.done(h);
        });
    }
}
