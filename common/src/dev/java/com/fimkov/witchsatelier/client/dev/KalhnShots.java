package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.world.kalhn.*;
import com.fimkov.witchsatelier.entity.TownLook;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Pictures of the mock of Kalhn, set down in the open sea of the test world. */
final class KalhnShots {
    private KalhnShots() {}

    private static KalhnTown town;
    private static int cx, cz;
    private static boolean built;
    private static KalhnFolk.Settled folk;
    private static com.fimkov.witchsatelier.entity.FerryEntity ferry;
    private static KalhnPlan plan;

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!System.getProperty("witchsatelier.visualcheck", "all").contains("kalhn_")) return out;
        KalhnWorldShots.add(out);
        // where the eye is and what it looks at, from the tower's foot at the level of the sea
        double g = 92;
        view(out, "kalhn_00_air", 6000, -115, 105, 135, 0, 34, 0);
        view(out, "kalhn_01_ferry", 6000, 34, 8, 165, 0, 48, 0);
        view(out, "kalhn_02_side", 6000, 165, 40, -60, 0, 38, 0);
        view(out, "kalhn_03_roofs", 6000, -8, 34, 104, 2, 34, 0);
        view(out, "kalhn_04_market", 5000, 2, 8.7, 88, 0, 15, 50);
        view(out, "kalhn_05_stairs", 5000, -2, 8.6, 72, 0, 35.7, 45);
        view(out, "kalhn_06_down", 5000, KalhnTown.main(44), 17.2, 45, 1, 9, 88);
        view(out, "kalhn_07_back", 6000, 100, 70, -130, 0, 30, 0);
        view(out, "kalhn_08_tower", 6000, 24, 60, 40, 0, 88, 0);
        view(out, "kalhn_y00_shop", 5000, -6, 21, 80, 18, 15, 70);
        view(out, "kalhn_y01_square", 5000, 30, 50, 34, 0, 37, 8);
        view(out, "kalhn_y02_square", 5000, 2.5, 37.8, 27, -6, 38, 12);
        view(out, "kalhn_y03_square", 5000, -26, 38, -8, -10, 38, 14);
        view(out, "kalhn_y04_top", 5000, 34, 142, 30, 0, 131, 0);
        view(out, "kalhn_y1_shop", 5000, 9, 9, 71.5, 17, 11, 71);
        view(out, "kalhn_y2_houses", 5000, -20, 30, 66, -36, 16, 34);
        view(out, "kalhn_y3_houses", 5000, 20, 36, 66, 34, 18, 38);
        view(out, "kalhn_y4_houses", 5000, -60.5, 17.6, 14, -60.5, 21.6, -10);
        view(out, "kalhn_y5_houses", 5000, 59.5, 17.6, -22, 60, 19.6, 0);
        view(out, "kalhn_y6_tower", 5000, 4, 38, 4, -3, 36.5, -3);
        view(out, "kalhn_y7_tower", 5000, -4, 54, 4, 3, 52, -3);
        view(out, "kalhn_y8_tower", 5000, 4, 78, -4, -3, 76, 3);
        view(out, "kalhn_w0_gate", 5000, 2, 9, 86, 2, 8.4, 100);
        view(out, "kalhn_w1_wall", 5000, -91, 14, -8, -88, 12.5, -30);
        view(out, "kalhn_w2_guards", 5000, 47, 14.2, -89.5, 51, 12.6, -92);
        view(out, "kalhn_w3_circle", 5000, -64, 19, 0, -60, 17.5, 6);
        view(out, "kalhn_w4_garden", 5000, -56, 23.6, 5, -56, 20.6, -6);
        view(out, "kalhn_t2_kitchen", 5000, 6, 46, 1, -2, 44.3, -6);
        view(out, "kalhn_t5_library", 5000, 6, 70, 1, -2, 68.3, -6);
        view(out, "kalhn_t7_inks", 5000, 5.5, 86, 1, -2, 84.3, -6);
        view(out, "kalhn_t8_garden", 5000, -3.9, 94.1, 3.9, 2.2, 92.6, -4.5);
        // the other floors of the tower
        for (int[] f : new int[][]{{3, 60}, {8, 100}, {9, 108}}) {
            view(out, "kalhn_t" + f[0] + "a_floor", 5000, -3.6, f[1] + 2.4, 3.6, 2.2, f[1] + 0.6, -4.5);
            view(out, "kalhn_t" + f[0] + "b_floor", 5000, 3.6, f[1] + 2.4, -3.6, -2.2, f[1] + 0.6, 4.5);
        }
        // up there it is narrower
        for (int[] f : new int[][]{{10, 116}, {11, 124}}) {
            view(out, "kalhn_t" + f[0] + "a_floor", 5000, -4.2, f[1] + 2.6, 2.7, -0.5, f[1] + 0.8, -5);
            view(out, "kalhn_t" + f[0] + "b_floor", 5000, 4.2, f[1] + 2.6, -3, 0.5, f[1] + 0.8, 4);
        }
        view(out, "kalhn_w5_deck", 5000, 0.5, 18, 93.5, 8, 16.6, 95);
        view(out, "kalhn_w6_turret", 5000, 9.6, 13.9, 92.6, 9.2, 12.3, 97);
        view(out, "kalhn_y9_lantern", 5000, 9, 133, 13, 0, 131, 0);
        view(out, "kalhn_ya_door", 5000, -56.5, 18.6, 7.5, -61, 17.4, 7.5);
        view(out, "kalhn_09_night", 13100, -90, 60, 130, 0, 36, 0);
        // its people on a plain floor: many looks before and behind, then every act
        for (int k = 0; k < 4; k++) grid(out, "kalhn_p" + k + (k < 3 ? "_looks" : "_back"), k % 3, k == 3);
        for (int k = 0; k < 4; k++) acts(out, "kalhn_a" + k + "_acts", k);
        // close up, on a plain floor: what the hands touch
        close(out, "kalhn_c0_sweep", 3.0, 1.5, (l, b) -> {
            var e = person(l, 1, TownLook.GROWN, 0, b.getX() + 0.5, b.getY() + 1, b.getZ() + 0.5, 0);
            e.carry(TownWitchEntity.BROOM);
            VisualCheck.later(l, 60, () -> e.act(TownWitchEntity.SWEEP, 9999));
            VisualCheck.later(l, 300, () -> e.act(TownWitchEntity.IDLE, 9999));
        });
        close(out, "kalhn_c1_sketch", 2.6, 1.5, (l, b) -> {
            for (int i = 0; i < 2; i++) {
                var e = person(l, 41 + i, TownLook.CHILD, i, b.getX() + (i == 0 ? -0.2 : 1.2), b.getY() + 1, b.getZ() + 0.5, i == 0 ? -25 : 25);
                e.posture(TownWitchEntity.GROUND);
                VisualCheck.later(l, 50 + i * 30, () -> e.act(TownWitchEntity.DRAW, 9999));
            }
        });
        // under a lintel and a lamp, there and back again
        close(out, "kalhn_c2_door", 5.2, 2.0, (l, b) -> {
            for (int x = -4; x <= 5; x++) for (int y = 1; y <= 4; y++) if (x == 0 || x == 3) for (int z = -2; z <= 0; z++) l.setBlock(b.offset(x, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            for (int x : new int[]{0, 3}) for (int y = 1; y <= (x == 0 ? 2 : 3); y++) for (int z = -1; z <= 0; z++) l.setBlock(b.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
            for (int i = 0; i < 3; i++) {
                var e = person(l, new int[]{3, 60, 12}[i], i == 1 ? TownLook.CHILD : TownLook.GROWN, 0, b.getX() - 3.5 - i * 1.6, b.getY() + 1, b.getZ() + (i == 1 ? -0.5 : 0.5), -90);
                e.setNoAi(false);
                int[] at = {0};
                for (int t = 60 + i * 30; t < 520; t++) VisualCheck.later(l, t, () -> {
                    if (Math.abs(e.getX() - (b.getX() + (at[0] == 0 ? 6.5 : -3.5))) < 0.7) at[0] ^= 1;
                    e.getMoveControl().setWantedPosition(b.getX() + (at[0] == 0 ? 6.5 : -3.5), b.getY() + 1, e.getZ(), 0.96);
                });
            }
        });
        // what hangs from a hand: standing, seated, and there and back again
        close(out, "kalhn_c4_basket", 4.6, 1.7, (l, b) -> {
            for (int i = 0; i < 4; i++) {
                boolean walks = i > 1;
                var e = person(l, new int[]{3, 25, 12, 60}[i], i == 3 ? TownLook.CHILD : TownLook.GROWN, i % 2, b.getX() + new double[]{-1.2, 2.2, -3, -4.4}[i], b.getY() + 1, b.getZ() + (walks ? -1.2 : 0.5), walks ? -90 : i == 0 ? 35 : 0);
                e.carry(TownWitchEntity.BASKET);
                if (i == 1) { l.setBlock(b.offset(2, 1, 0), Blocks.SPRUCE_SLAB.defaultBlockState(), 3); e.posture(TownWitchEntity.SIT); }
                if (!walks) continue;
                e.setNoAi(false);
                int[] at = {0};
                for (int t = 60; t < 520; t++) VisualCheck.later(l, t, () -> {
                    if (Math.abs(e.getX() - (b.getX() + (at[0] == 0 ? 4.5 : -3.5))) < 0.7) at[0] ^= 1;
                    e.getMoveControl().setWantedPosition(b.getX() + (at[0] == 0 ? 4.5 : -3.5), b.getY() + 1, e.getZ(), 0.96);
                });
            }
        });
        close(out, "kalhn_c3_arms", 4.4, 1.9, (l, b) -> {
            int[] acts = {TownWitchEntity.WAVE, TownWitchEntity.CHEER, TownWitchEntity.RAISE, TownWitchEntity.STRETCH, TownWitchEntity.TIP};
            for (int i = 0; i < 5; i++) {
                int act = acts[i];
                var e = person(l, 60 + i * 7, i % 2 == 1 || act == TownWitchEntity.RAISE ? TownLook.CHILD : TownLook.GROWN, 0, b.getX() + 0.5 + (i - 2) * 1.1, b.getY() + 1, b.getZ() + 0.5, 0);
                for (int t = 60; t < 500; t += 70) VisualCheck.later(l, t, () -> e.act(act, 9999));
            }
        });
        // every gesture close up, four at a time, each over and over
        int c = 1000;
        moves(out, "kalhn_m1_greet", TownWitchEntity.WAVE, TownWitchEntity.BOW, TownWitchEntity.TIP, c + TownWitchEntity.WAVE);
        moves(out, "kalhn_m2_self", TownWitchEntity.OWN, TownWitchEntity.DUST, TownWitchEntity.RUB, TownWitchEntity.YAWN);
        moves(out, "kalhn_m3_look", TownWitchEntity.STRETCH, TownWitchEntity.SKY, TownWitchEntity.POINT, TownWitchEntity.PONDER);
        moves(out, "kalhn_m4_glad", TownWitchEntity.LAUGH, c + TownWitchEntity.CHEER, c + TownWitchEntity.CLAP, TownWitchEntity.BECKON);
        moves(out, "kalhn_m5_bored", TownWitchEntity.KICK, TownWitchEntity.ROCK, c + TownWitchEntity.TWIRL, c + TownWitchEntity.SHOE);
        moves(out, "kalhn_m6_trade", TownWitchEntity.CALL, TownWitchEntity.TAP, TownWitchEntity.SHRUG, TownWitchEntity.DRINK);
        for (boolean sits : new boolean[]{false, true}) close(out, sits ? "kalhn_mc_teasit" : "kalhn_mc_tea", 2.9, sits ? 1.35 : 1.75, (l, b) -> {
            for (int i = 0; i < 3; i++) {
                var e = person(l, 24 + i * 7, i == 2 ? TownLook.CHILD : TownLook.GROWN, i % 3, b.getX() + 0.5 + (i - 1) * 1.25, b.getY() + 1, b.getZ() + 0.5, new float[]{-80, -12, 35}[i]);
                if (sits) e.posture(TownWitchEntity.SIT);
                for (int t = 50 + i * 9; t < 560; t += 98) {
                    VisualCheck.later(l, t, () -> e.act(TownWitchEntity.DRINK, 84));
                    VisualCheck.later(l, t + 84, () -> e.act(TownWitchEntity.IDLE, 0));
                }
            }
        });
        moves(out, "kalhn_md_more", TownWitchEntity.READ, TownWitchEntity.TEACH, TownWitchEntity.SHOW, TownWitchEntity.RUB);
        moves(out, "kalhn_md_child", c + TownWitchEntity.RAISE, c + TownWitchEntity.HUSH, c + TownWitchEntity.PEER, c + TownWitchEntity.YAWN);
        moves(out, "kalhn_md_fear", TownWitchEntity.STARTLE, TownWitchEntity.COWER, TownWitchEntity.REFUSE, TownWitchEntity.RELIEF);
        close(out, "kalhn_m7_talk", 4.4, 1.7, (l, b) -> {
            for (int k = 0; k < 2; k++) {
                int kin = k == 0 ? TownLook.GROWN : TownLook.CHILD;
                double x = b.getX() + (k == 0 ? -0.9 : 1.9), w = k == 0 ? 0.68 : 0.55;
                var one = person(l, 21 + k * 30, kin, k, x - w, b.getY() + 1, b.getZ() + 0.5, -62);
                var two = person(l, 34 + k * 30, kin, k + 1, x + w, b.getY() + 1, b.getZ() + 0.5, 62);
                for (int t = 50, n = 0; t < 560; t += 62, n++) {
                    var who = n % 2 == 0 ? one : two;
                    var to = n % 2 == 0 ? two : one;
                    int act = k == 1 && n % 3 == 2 ? TownWitchEntity.WHISPER : TownWitchEntity.TALK;
                    VisualCheck.later(l, t + k * 20, () -> { who.act(act, 50); to.act(TownWitchEntity.LISTEN, 54); });
                    VisualCheck.later(l, t + k * 20 + 52, () -> { who.act(TownWitchEntity.IDLE, 0); to.act(TownWitchEntity.IDLE, 0); });
                }
            }
        });
        for (int k = 0; k < 2; k++) {
            boolean grown = k == 0;
            close(out, grown ? "kalhn_m8_shake" : "kalhn_m8_patty", grown ? 3.0 : 2.4, grown ? 1.7 : 1.3, (l, b) -> {
                // square to the lens
                int kin = grown ? TownLook.GROWN : TownLook.CHILD, act = grown ? TownWitchEntity.SHAKE : TownWitchEntity.PATTY, lasts = grown ? 42 : 130;
                double w = grown ? 0.52 : 0.43, x = b.getX() + 0.5, z = b.getZ() + 0.5;
                var one = person(l, grown ? 21 : 51, kin, 1, x - 0.94 * w, b.getY() + 1, z + 0.35 * w, -110);
                var two = person(l, grown ? 34 : 64, kin, 2, x + 0.94 * w, b.getY() + 1, z - 0.35 * w, 70);
                for (int t = 60; t < 560; t += lasts + 24) {
                    VisualCheck.later(l, t, () -> { one.act(act, lasts); two.act(act, lasts); });
                    VisualCheck.later(l, t + lasts, () -> { one.act(TownWitchEntity.IDLE, 0); two.act(TownWitchEntity.IDLE, 0); });
                }
            });
        }
        // left to themselves
        close(out, "kalhn_mb_alive", 6.4, 2.4, (l, b) -> {
            for (int i = 0; i < 8; i++) {
                double x = b.getX() + 0.5 + new double[]{-3.2, -1.4, 1.2, 2.9, -2.2, -0.9, 0.9, 2.2}[i], z = b.getZ() + (i < 4 ? -1.2 : 1.1);
                var e = person(l, 7 + i * 13, i < 4 ? TownLook.GROWN : TownLook.CHILD, i % 3, x, b.getY() + 1, z, i * 50);
                e.setNoAi(false);
                e.cordial = true;
                e.live(List.of(new TownWitchEntity.Stop(0, TownWitchEntity.ABOUT, BlockPos.containing(x, b.getY() + 1, z), i * 50)), List.of());
            }
        });
        close(out, "kalhn_m9_stand", 5.0, 1.8, (l, b) -> { for (int i = 0; i < 6; i++) person(l, 11 + i * 9, i % 3 == 2 ? TownLook.CHILD : TownLook.GROWN, i % 3, b.getX() + 0.5 + (i - 2.5) * 1.05, b.getY() + 1, b.getZ() + 0.5 - (i % 2) * 0.9, (i - 2.5f) * 8); });
        close(out, "kalhn_ma_walk", 5.4, 1.8, (l, b) -> {
            for (int i = 0; i < 6; i++) {
                var e = person(l, 11 + i * 9, i % 3 == 2 ? TownLook.CHILD : TownLook.GROWN, i % 3, b.getX() - 4 + i * 1.6, b.getY() + 1, b.getZ() + 1 - i * 0.75, -90);
                e.setNoAi(false);
                int[] at = {i % 2};
                for (int t = 40; t < 560; t++) VisualCheck.later(l, t, () -> {
                    if (Math.abs(e.getX() - (b.getX() + (at[0] == 0 ? 5 : -4))) < 0.7) at[0] ^= 1;
                    e.getMoveControl().setWantedPosition(b.getX() + (at[0] == 0 ? 5 : -4), b.getY() + 1, e.getZ(), 0.96);
                });
            }
        });
        for (int q = 1; q <= 5; q++) { int game = q; close(out, "kalhn_g" + game + "_" + new String[]{"ball", "rope", "ring", "hide", "tag"}[q - 1], q < 4 ? 5.4 : 9, q < 4 ? 2.6 : 4.4, (l, b) -> {
            BlockPos at = b.above();
            if (game == 4) for (int i = 0; i < 5; i++) for (int y = 0; y < 2; y++) l.setBlock(at.offset(new int[]{-4, 3, 5, -3, 0}[i], y, new int[]{-3, -4, 2, 3, -6}[i]), Blocks.HAY_BLOCK.defaultBlockState(), 3);
            for (int i = 0; i < 4; i++) {
                var e = person(l, 60 + i * 7, TownLook.CHILD, i % 3, at.getX() + 0.5 + (i - 1.5), at.getY(), at.getZ() + 1.5, 180);
                e.setNoAi(false);
                e.live(List.of(new TownWitchEntity.Stop(0, TownWitchEntity.PLAY, at, 0)), List.of());
            }
            com.fimkov.witchsatelier.entity.TownGame.next(l, at, game);
            // the rope starts within the film, to see the hat come off first
            VisualCheck.later(l, game == 2 ? 190 : 40, () -> com.fimkov.witchsatelier.entity.TownGame.next(l, at, game));
        }); }
        // an attack, from the side with a stand-in, and through the eyes of the one who does it
        close(out, "kalhn_e1_attack", 8.5, 3.4, (l, b) -> {
            var foe = net.minecraft.world.entity.EntityType.VINDICATOR.create(l);
            foe.moveTo(b.getX() - 3.5, b.getY() + 1, b.getZ() + 0.5, -90, 0);
            foe.setYHeadRot(-90);
            foe.setNoAi(false);
            foe.removeAllGoals(any -> true);
            foe.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
            foe.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(400);
            foe.setHealth(400);
            l.addFreshEntity(foe);
            var all = band(l, b.getX() - 1.7, b.getY() + 1, b.getZ() + 0.5);
            for (int t = 150; t < 520; t++) { int at = t; VisualCheck.later(l, t, () -> {
                var near = all.stream().filter(TownWitchEntity::isAlive).min(java.util.Comparator.comparingDouble(foe::distanceToSqr)).orElse(null);
                if (near == null) return;
                foe.getLookControl().setLookAt(near);
                if (at > 185 && foe.distanceToSqr(near) > 4) foe.getMoveControl().setWantedPosition(near.getX(), near.getY(), near.getZ(), 0.9);
                if (at % 45 == 15 && foe.distanceToSqr(near) < 7) { foe.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true); near.hurt(l.damageSources().mobAttack(foe), 2); }
            }); }
        });
        close(out, "kalhn_e2_eyes", 4.4, 1.62, (l, b) -> eyes(l, b, 0, 130, 215));
        // forbidden magic before their eyes: the light goes up and the Knights Moralis come
        close(out, "kalhn_e3_call", 4.4, 1.62, (l, b) -> eyes(l, b, 1, 130));
        // in the town itself: a blow in the market, the fight, the light on the watchtower, and out over the roofs
        brawl(out);
        ferry(out);
        // its life, close by: the time of the day, what they are at, how far off, how high above their feet
        // a lesson in a manor: from the stair over the class to the slate, from the slate on the class, and one page close by
        for (int i = 0; i < 6; i++) stall(out, "kalhn_s" + i + "_stall", i, i == 5 ? 1.5 : 1.25, 1.72, i % 2 == 0 ? 0.3 : -0.3, 0.95, false);
        stall(out, "kalhn_t0_trade", 0, 1.6, 1.62, 0, 1.2, true);
        stall(out, "kalhn_t1_books", 1, 1.6, 1.62, 0, 1.2, true);
        room(out, "kalhn_r0_class", 2000, 0, 6.2, 2.45, 1.5, 1.2, 1.0, 0);
        room(out, "kalhn_r1_faces", 2400, 0, 0.6, 2.3, 1.4, 4.2, 0.7, 0);
        room(out, "kalhn_r2_page", 2400, 1, 3.1, 1.95, -0.15, 3.2, 0.95, -1.6);
        room(out, "kalhn_r3_board", 1800, 0, 2.9, 1.9, -1.3, -0.6, 1.4, 0.2);
        life(out, "kalhn_f1_draw", 10700, 3.4, 2.0, false, e -> e.stop().what() == TownWitchEntity.SKETCH && e.child());
        life(out, "kalhn_f2_hand", 3000, 4.6, 2.2, true, e -> e.stop().what() == TownWitchEntity.FOLLOW && e.byHand());
        life(out, "kalhn_f3_stall", 3000, 3.4, 2.1, false, e -> e.stop().what() == TownWitchEntity.SELL);
        life(out, "kalhn_f4_tag", 6500, 8, 3.8, false, e -> e.stop().what() == TownWitchEntity.PLAY);
        life(out, "kalhn_f5_lamps", 12300, 4.4, 2.0, true, e -> e.stop().what() == TownWitchEntity.LAMPS);
        life(out, "kalhn_f6_sleep", 17000, 2.2, 2.2, false, e -> e.isSleeping());
        life(out, "kalhn_f6_back", 17000, 2.2, 2.2, false, e -> e.isSleeping() && Math.floorMod(e.seed(), 3) == 1);
        life(out, "kalhn_f7_sweep", 1500, 4.2, 2.0, false, e -> e.stop().what() == TownWitchEntity.DOORSTEP);
        life(out, "kalhn_f8_pupils", 5000, 6.4, 3.2, true, e -> e.stop().what() == TownWitchEntity.FOLLOW && !e.byHand());
        life(out, "kalhn_v2_pupils", 5000, 5.2, 3.0, true, e -> e.stop().what() == TownWitchEntity.FOLLOW && !e.byHand());
        life(out, "kalhn_f9_desk", 3000, 3.4, 2.1, false, e -> e.kin() == TownLook.TARTAH);
        // at home: each kind of household from two corners below, and once upstairs
        for (int k = 0; k < 10; k++) for (int v = 0; v < (k == 0 ? 4 : k == 9 ? 2 : 3); v++) home(out, k, v);
        for (int k = 0; k < 10; k++) for (int v = 4; v < 6; v++) home(out, k, v);
        audit(out);
        // inside the Starry Sword, from its own corner
        shop(out, "kalhn_s0_front", -14, 9.2, 16, 4, 14.5, 9.5);
        shop(out, "kalhn_s1_tree", 1.6, 9, 14.2, 11, 13.6, 9.5);
        shop(out, "kalhn_s2_hall", 19.5, 8.7, 5.5, 5, 11, 13);
        shop(out, "kalhn_s3_work", 20.3, 15.7, 14.5, 12, 15, 5);
        shop(out, "kalhn_s4_loft", 19.5, 21.7, 13.5, 10, 24, 8);
        shop(out, "kalhn_s5_well", 1.8, 18.6, 17.8, 13, 13.5, 8);
        shop(out, "kalhn_s6_dyes", 17, 21.6, 10.5, 21.5, 21, 14);
        shop(out, "kalhn_s7_stairs", 2, 12.4, 3.4, 13, 13.2, 12);
        shop(out, "kalhn_s8_herbs", 14.5, 8.65, 12.6, 14, 9, 19);
        shop(out, "kalhn_s8_inks", 6.5, 8.65, 12.8, 7, 9, 19);
        shop(out, "kalhn_s8_books", 8, 8.65, 7, 7, 9, 1);
        shop(out, "kalhn_s8_table", 15, 8.65, 7, 15, 9, 1);
        shop(out, "kalhn_s8_far", 15, 8.65, 10.5, 21, 9, 10.5);
        shop(out, "kalhn_s9_worksouth", 13.5, 15.65, 13.5, 13.5, 16, 19);
        shop(out, "kalhn_s9_worknorth", 13.5, 15.65, 6.5, 13.5, 16, 1);
        shop(out, "kalhn_s9_workeast", 17.5, 15.65, 10.5, 21, 16, 10.5);
        shop(out, "kalhn_s9_loftnorth", 15.5, 21.65, 7.5, 15.5, 21, 2);
        shop(out, "kalhn_s9_lofteast", 17, 21.65, 10.5, 21, 21, 10.5);
        return out;
    }

    private static volatile int followed = -1;
    private static volatile double back, up;
    private static Vec3 lens;
    private static float heading;
    private static double dist;

    private static void life(List<VisualCheck.Shot> out, String name, int time, double off, double high, boolean follow, java.util.function.Predicate<TownWitchEntity> who) {
        out.add(new VisualCheck.Shot(name, 200, l -> {
            build(l);
            followed = -1;
            lens = null;
            l.setDayTime(time);
            l.setWeatherParameters(100000, 0, false, false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { if (mc.player != null && mc.screen != null) mc.player.closeContainer(); mc.setScreen(null); mc.options.hideGui = true; mc.options.renderDistance().set(12); mc.options.fov().set(58); });
            for (TownWitchEntity e : folk.all()) e.settle();
            aimed(l, name, off, high, follow, who);
            // they do not stand still for the painter: a second look right before the film
            VisualCheck.later(l, 238, () -> {
                aimed(l, name, off, high, follow, who);
                var p = VisualCheck.player(l.getServer());
                if (p == null || VisualCheck.visitEye == null) return;
                // they only talk where there is somebody to hear it
                boolean heard = name.contains("_v");
                p.setGameMode(heard ? net.minecraft.world.level.GameType.CREATIVE : net.minecraft.world.level.GameType.SPECTATOR);
                if (heard) { p.getAbilities().flying = true; p.onUpdateAbilities(); mc.execute(() -> mc.options.hideGui = false); }
                p.teleportTo(l, VisualCheck.visitEye.x, VisualCheck.visitEye.y - p.getEyeHeight(), VisualCheck.visitEye.z, VisualCheck.visitLook[0], VisualCheck.visitLook[1]);
                p.getInventory().clearContent();
                for (var n : l.getEntities(p, p.getBoundingBox().inflate(2.5))) WitchsAtelier.LOGGER.info("[visualcheck] kalhn: by the lens {} {}", n.getType(), n.position());
                VisualCheck.visitEye = null;
                VisualCheck.visitLook = null;
            });
        }, new Vec3(cx, 80, cz), 0, 0, false, name.contains("_v") ? 620 : 260, null));
    }

    /** Before the counter of stall {@code which}: how far, how high and how much aside the eye is; with {@code trade} a customer buys there. */
    private static void stall(List<VisualCheck.Shot> out, String name, int which, double off, double up, double aside, double low, boolean trade) {
        out.add(new VisualCheck.Shot(name, 200, l -> {
            build(l);
            followed = -1;
            lens = null;
            l.setDayTime(3000);
            l.setWeatherParameters(100000, 0, false, false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = true; mc.options.renderDistance().set(8); mc.options.fov().set(68); });
            for (TownWitchEntity e : folk.all()) { e.settle(); e.setInvisible(false); }
            var s = folk.sellers().get(Math.min(which, folk.sellers().size() - 1));
            Vec3 on = Vec3.directionFromRotation(0, s.yaw()), at = Vec3.atBottomCenterOf(s.at());
            Vec3 eye = at.add(on.scale(1 + off)).add(on.yRot((float) -Math.PI / 2).scale(aside)).add(0, up, 0), d = at.add(on).add(0, low, 0).subtract(eye);
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
            VisualCheck.visitEye = eye;
            VisualCheck.visitLook = new float[]{yaw, pitch};
            VisualCheck.later(l, 238, () -> {
                var p = VisualCheck.player(l.getServer());
                if (p == null) return;
                // nobody between the lens and the goods
                for (TownWitchEntity e : folk.all()) if (e.shop() == 0 && e.distanceToSqr(eye.x, s.at().getY(), eye.z) < 7) e.teleportTo(e.getX(), e.getY() - 40, e.getZ());
                p.getInventory().clearContent();
                p.setGameMode(trade ? net.minecraft.world.level.GameType.SURVIVAL : net.minecraft.world.level.GameType.SPECTATOR);
                if (trade) p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 17));
                p.teleportTo(l, eye.x, trade ? s.at().getY() : eye.y - p.getEyeHeight(), eye.z, yaw, pitch);
                VisualCheck.visitEye = null;
                VisualCheck.visitLook = null;
            });
        }, new Vec3(cx, 80, cz), 0, 0, false, trade ? 420 : 200, !trade ? null : (l, t) -> {
            var s = folk.sellers().get(which);
            if (t == 20) {
                var p = VisualCheck.player(l.getServer());
                for (TownWitchEntity e : folk.all()) if (e.shop() > 0 && e.distanceToSqr(Vec3.atBottomCenterOf(s.at())) < 2 && p != null) com.fimkov.witchsatelier.entity.TownTrades.open(p, e);
            }
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (!(mc.screen instanceof com.fimkov.witchsatelier.client.StallScreen q)) return;
                // where the hand goes, when, and whether it buys there
                int[][] way = {{50, 0, 0}, {80, 1, 1}, {130, 2, 1}, {155, 2, 1}, {200, 4, 0}, {240, 5, 1}, {290, 3, 1}, {325, 3, 1}, {370, 6, 0}};
                float[] from = {mc.getWindow().getGuiScaledWidth() / 2f, mc.getWindow().getGuiScaledHeight() - 10}, to = from;
                float k = 0;
                for (int i = 0; i < way.length; i++) {
                    if (t < way[i][0] - 16) break;
                    if (i > 0) from = q.spot(way[i - 1][1]);
                    to = q.spot(way[i][1]);
                    k = Math.min(1, (t - way[i][0] + 16) / 16f);
                    if (way[i][2] == 1 && t == way[i][0] + 12) q.press(way[i][1]);
                }
                k = k * k * (3 - 2 * k);
                q.handX = from[0] + (to[0] - from[0]) * k + 3;
                q.handY = from[1] + (to[1] - from[1]) * k + 4;
            });
        }));
    }

    /** In the room of a teacher: ahead of the slate, up, and to the side, for the eye and for what it looks at. */
    private static void room(List<VisualCheck.Shot> out, String name, int time, int which, double ea, double eu, double es, double ta, double tu, double ts) {
        out.add(new VisualCheck.Shot(name, 200, l -> {
            build(l);
            followed = -1;
            lens = null;
            l.setDayTime(time);
            l.setWeatherParameters(100000, 0, false, false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = true; mc.options.renderDistance().set(8); mc.options.fov().set(70); });
            for (TownWitchEntity e : folk.all()) e.settle();
            var s = folk.lessons().get(Math.min(which, folk.lessons().size() - 1));
            Vec3 on = Vec3.directionFromRotation(0, s.yaw()), side = on.yRot((float) -Math.PI / 2), at = Vec3.atBottomCenterOf(s.at());
            Vec3 eye = at.add(on.scale(ea)).add(side.scale(es)).add(0, eu, 0), d = at.add(on.scale(ta)).add(side.scale(ts)).add(0, tu, 0).subtract(eye);
            Runnable go = () -> {
                var p = VisualCheck.player(l.getServer());
                if (p == null) return;
                p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                p.getInventory().clearContent();
                p.teleportTo(l, eye.x, eye.y - p.getEyeHeight(), eye.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
            };
            VisualCheck.visitEye = eye;
            VisualCheck.visitLook = new float[]{(float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)))};
            VisualCheck.later(l, 238, go);
        }, new Vec3(cx, 80, cz), 0, 0, false, 260, null));
    }

    private static void home(List<VisualCheck.Shot> out, int kind, int view) {
        inside(out, "kalhn_h" + kind + view + "_home", kind == 0 && view == 0 ? 260 : 110, 88, () -> KalhnHomeLook.at(plan, kind, view));
    }

    /** The whole town, house by house: kalhn_audit_012_0 is the front of house 12 from the street, _1 its ground floor, _2 the floor over that; _9 is the front again along the street, where little of it is seen from before it. */
    private static void audit(List<VisualCheck.Shot> out) {
        // the plan is worked out only when somebody asks for these
        if (!System.getProperty("witchsatelier.visualcheck", "all").contains("kalhn_audit")) return;
        KalhnPlan p = KalhnPlan.get();
        // short waits: some longer picture has to come first, for which the town is built
        for (int n = 0; n < KalhnHomeLook.houses(p); n++) for (int k = 0; k <= KalhnHomeLook.ALONG; k++) {
            if (k == KalhnHomeLook.ALONG ? !KalhnHomeLook.hidden(p, n) : k >= KalhnHomeLook.views(p, n)) continue;
            int house = n, view = k;
            boolean front = k == 0 || k == KalhnHomeLook.ALONG;
            inside(out, String.format("kalhn_audit_%03d_%d", n, k), front ? 0 : -25, front ? 72 : 80, () -> KalhnHomeLook.audit(plan, house, view));
        }
    }

    private static void inside(List<VisualCheck.Shot> out, String name, int delay, int fov, java.util.function.Supplier<double[]> from) {
        out.add(new VisualCheck.Shot(name, delay, l -> {
            build(l);
            followed = -1;
            lens = null;
            l.setDayTime(name.contains("audit") ? 6000 : 5000);
            l.setWeatherParameters(100000, 0, false, false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = true; mc.options.renderDistance().set(6); mc.options.fov().set(fov); });
            double[] q = from.get();
            if (q == null) return;
            Vec3 eye = new Vec3(cx + q[0], q[1], cz + q[2]), d = new Vec3(cx + q[3], q[4], cz + q[5]).subtract(eye);
            VisualCheck.visitEye = eye;
            VisualCheck.visitLook = new float[]{(float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)))};
        }, new Vec3(cx, 80, cz), 0, 0, false));
    }

    /** Finds one who is at it in plain sight and a place to see them from. */
    private static void aimed(ServerLevel l, String name, double off, double high, boolean follow, java.util.function.Predicate<TownWitchEntity> who) {
            double most = -100;
            TownWitchEntity best = null;
            for (TownWitchEntity e : folk.all()) {
                if (e.isRemoved() || !who.test(e)) continue;
                boolean on = e.isSleeping() || (follow ? e.getDeltaMovement().horizontalDistanceSqr() > 0.0006 && (!name.contains("hand") || e.hand() != null) : e.aim() == null || e.stop().what() == TownWitchEntity.PLAY || e.distanceToSqr(e.aim().at().getBottomCenter()) < 1);
                Vec3 t = e.position().add(0, name.contains("stall") ? 1.35 : e.isSleeping() ? 0.35 : 0.9, 0);
                // the whole bed, down to the hat at its foot
                if (e.isSleeping()) t = t.add(Vec3.atLowerCornerOf(e.getBedOrientation().getOpposite().getNormal()).scale(0.8));
                for (double nigh : e.isSleeping() ? new double[]{1, 0.85, 0.7, 0.55} : new double[]{1}) for (int a = -150; a <= 150; a += 15) {
                    double w = Math.toRadians((e.isSleeping() ? e.getBedOrientation().getOpposite().toYRot() : e.getYRot()) + a);
                    Vec3 eye = new Vec3(t.x - Math.sin(w) * off * nigh, e.getY() + high * (e.isSleeping() ? 0.8 : 1), t.z + Math.cos(w) * off * nigh);
                    double free = on ? 4 : 0;
                    for (int i = -2; i <= 2; i++) {
                        Vec3 to = t.add(Math.cos(w) * i * 0.8, 0, Math.sin(w) * i * 0.8);
                        var hit = l.clip(new net.minecraft.world.level.ClipContext(eye, to, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
                        free += (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? 1 : hit.getLocation().distanceTo(eye) / to.distanceTo(eye) * 0.5) * (i == 0 ? 3 : 1);
                    }
                    if (!l.getBlockState(BlockPos.containing(eye)).isAir() || !l.noCollision(new net.minecraft.world.phys.AABB(eye, eye).inflate(0.3))) free = -50;
                    free -= Math.abs(Math.abs(a) - 30) / 200.0 + (Math.abs(a) > 80 && !e.isSleeping() ? 1.2 : 0);
                    if (e.isSleeping()) free += l.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, e.blockPosition().above()) / 4.0;
                    // from inside the room, not through its window
                    if (e.isSleeping()) free -= l.getBrightness(net.minecraft.world.level.LightLayer.SKY, BlockPos.containing(eye)) / 2.0;
                    // a flower on the counter hides a face as well as a wall does
                    for (double k = 0.1; k < 0.85; k += 0.05) if (!l.getBlockState(BlockPos.containing(eye.lerp(t, k))).isAir()) { free -= e.isSleeping() ? 40 : 3; break; }
                    int near = 0;
                    for (TownWitchEntity o : folk.all()) if (o != e) {
                        double q = o.position().add(0, 1, 0).distanceTo(eye);
                        if (q < off * 0.7) free -= 2;
                        if (o.stop().what() == e.stop().what() && o.distanceToSqr(e) < 36) near++;
                    }
                    if (name.contains("stall")) for (TownWitchEntity o : folk.all()) if (o != e && o.distanceToSqr(e) < 9) { free += 1.5; break; }
                    if (name.contains("tag")) free += 3 * Math.min(near, 3);
                    if (free > most) {
                        most = free;
                        best = e;
                        VisualCheck.visitEye = eye;
                        Vec3 d = t.subtract(eye);
                        VisualCheck.visitLook = new float[]{(float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)))};
                    }
                }
            }
            WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} shows {} seen {}", name, best == null ? "nobody" : best.state(), most);
            lens = null;
            if (best != null && follow) { back = off; up = high; followed = best.getId(); }
    }

    private static float side;

    private static Vec3 out(float yaw) {
        double w = Math.toRadians(yaw);
        return new Vec3(-Math.sin(w) * back, up - 1, Math.cos(w) * back);
    }

    /** How far off a lens can be on this side with air round it. */
    private static double open(Minecraft mc, Vec3 t, float yaw) {
        Vec3 dir = out(yaw);
        for (double d = 0.6; d <= back; d += 0.2) {
            Vec3 q = t.add(dir.scale(d / back));
            if (!mc.level.noCollision(new net.minecraft.world.phys.AABB(q, q).inflate(0.2))) return d - 0.3;
        }
        return back;
    }

    /** Goes along with the one who is filmed, a little ahead of them and to the side, and never through a wall. */
    static void clientTick(Minecraft mc) {
        if (followed < 0 || mc.level == null || mc.player == null || !(mc.level.getEntity(followed) instanceof TownWitchEntity e)) return;
        Vec3 t = e.position().add(0, 1, 0);
        // round them slowly, however sharply they turn, and to another side where a wall is in the way
        if (lens == null) { side = 30; heading = e.yBodyRot + 30; dist = back; }
        if (open(mc, t, e.yBodyRot + side) < 2.6) {
            float most = side;
            for (float o : new float[]{30, -30, 0, 150, -150, 180}) if (open(mc, t, e.yBodyRot + o) > open(mc, t, e.yBodyRot + most) + 0.5) most = o;
            side = most;
        }
        heading = net.minecraft.util.Mth.rotLerp(0.05f, heading, e.yBodyRot + side);
        double free = Math.max(1.4, open(mc, t, heading));
        dist += (free - dist) * (free < dist ? 0.3 : 0.05);
        Vec3 want = t.add(out(heading).scale(dist / back));
        lens = lens == null ? want : new Vec3(want.x, lens.y + (want.y - lens.y) * 0.2, want.z);
        Vec3 d = t.subtract(lens);
        mc.player.setDeltaMovement(Vec3.ZERO);
        mc.player.setPos(lens.x, lens.y - mc.player.getEyeHeight(), lens.z);
        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
    }

    /** The one who films is the one who attacks: sword in hand, blows at the times given, eyes on the one struck. */
    private static void eyes(ServerLevel l, BlockPos b, int taboo, int... blows) {
        var all = band(l, b.getX() + 0.2, b.getY() + 1, b.getZ() + 2.4);
        VisualCheck.later(l, 90, () -> {
            var p = VisualCheck.player(l.getServer());
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.setHealth(p.getMaxHealth());
            p.removeAllEffects();
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
            p.getPersistentData().remove(com.fimkov.witchsatelier.entity.TownAlarm.GRUDGE);
            p.getPersistentData().putInt(com.fimkov.witchsatelier.entity.Taboo.KEY, 0);
            p.teleportTo(l, b.getX() + 0.5, b.getY() + 1, b.getZ() + 5.4, 180, 4);
        });
        // near enough for the blow, wherever they have strolled
        if (taboo == 0) VisualCheck.later(l, 112, () -> {
            for (int i = 0; i < 3; i++) all.get(i).moveTo(b.getX() + 0.5 + new double[]{0, 2.4, -2.2}[i], b.getY() + 1, b.getZ() + new double[]{2.6, 1.2, 0.6}[i], 0, 0);
            all.forEach(e -> e.getNavigation().stop());
        });
        for (int t : blows) VisualCheck.later(l, t, () -> {
            var p = VisualCheck.player(l.getServer());
            if (taboo == 0 && all.get(0).isAlive()) all.get(0).moveTo(b.getX() + 0.5, b.getY() + 1, b.getZ() + 2.6, 0, 0);
            p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            if (taboo > 0) com.fimkov.witchsatelier.entity.Taboo.cast(p, new com.fimkov.witchsatelier.spell.SpellProgram(com.fimkov.witchsatelier.glyph.model.Sigil.EARTH, null, com.fimkov.witchsatelier.spell.SpellProgram.Form.PETRIFY, false, p.position(), new Vec3(0, 1, 0), new Vec3(0, 1, 0), 1, 1, 20, false, false, false, 0, 0, 0, false, 0));
            else if (p.distanceToSqr(all.get(0)) < 20) all.get(0).hurt(l.damageSources().playerAttack(p), t == blows[0] ? 3 : 100);
        });
        for (int t = blows[0] + 12; t < 520; t += 2) VisualCheck.later(l, t, () -> {
            // up after the light when one goes up
            var up = all.stream().filter(e -> e.act() == TownWitchEntity.SIGNAL).findFirst();
            VisualCheck.player(l.getServer()).lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, up.map(e -> e.position().add(0, 9, 0)).orElseGet(() -> all.stream().filter(e -> e.isAlive() && !e.child()).findFirst().orElse(all.get(0)).position().add(0, 1.6, 0)));
        });
    }

    // ------------------------------------------------------------------------------------------------ the ferry

    private static int landed;
    private static final List<TownWitchEntity> speakers = new ArrayList<>();

    private static net.minecraft.world.item.ItemStack hat() { return new net.minecraft.world.item.ItemStack(com.fimkov.witchsatelier.registry.ModItems.APPRENTICE_HAT.get()); }

    private static void ready(ServerLevel l, int fov) {
        build(l);
        followed = -1;
        lens = null;
        l.setDayTime(3000);
        l.setWeatherParameters(100000, 0, false, false);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { mc.options.hideGui = true; mc.options.renderDistance().set(16); mc.options.fov().set(fov); });
        for (TownWitchEntity e : folk.all()) { e.settle(); e.setInvisible(false); }
    }

    /** Turns the head of the one who films, softly, toward a place in the world. */
    private static void gaze(net.minecraft.server.level.ServerPlayer sp, Vec3 to) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            var p = mc.player;
            Vec3 d = to.subtract(p.getEyePosition()).normalize();
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
            p.setYRot(p.getYRot() + net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(yaw - p.getYRot()) * 0.13f, -6, 6));
            p.setXRot(p.getXRot() + (pitch - p.getXRot()) * 0.13f);
        });
    }

    private static void walk(boolean on) { Minecraft mc = Minecraft.getInstance(); mc.execute(() -> mc.options.keyUp.setDown(on)); }

    private static void ferry(List<VisualCheck.Shot> out) {
        // through the eyes of somebody without a hat, on the other shore: down the pier, aboard, turned down; then with the hat on over to the town
        out.add(new VisualCheck.Shot("kalhn_o1_eyes", 260, l -> {
            ready(l, 70);
            gaze = null;
            var f = ferry;
            VisualCheck.later(l, 2, () -> { if (!f.away()) f.jump(); });
            VisualCheck.later(l, 250, () -> {
                var p = VisualCheck.player(l.getServer());
                p.getInventory().clearContent();
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.getPersistentData().remove(com.fimkov.witchsatelier.entity.TownAlarm.GRUDGE);
                Vec3 at = f.world(f.position(), -6, 2, 10);
                p.teleportTo(l, at.x, at.y, at.z, 180, 6);
                Minecraft.getInstance().execute(() -> Minecraft.getInstance().options.hideGui = false);
            });
        }, Vec3.atBottomCenterOf(new BlockPos(cx, 80, cz)), 0, 0, false, 1040, (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            var f = ferry;
            var man = f.ferryman();
            if (p == null || man == null) return;
            Vec3 face = man.position().add(0, 1.55, 0), at = f.local(p.position());
            Vec3 to;
            // along the pier, then across the gangway
            if (t < 190) {
                boolean turn = at.z < 1.2 || at.x > -5;
                to = turn ? f.world(f.position(), 6, 2.4, 0) : f.world(f.position(), -6, 3.2, -8);
                if (t < 20) to = f.world(f.position(), -2, 3, 0);
                walk(t > 24 && at.x < 0.1);
                if (at.x > -1.2) to = face;
            } else { walk(false); to = face; }
            if (t == 330) p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, hat());
            double c = f.clock(1);
            if (c > 60 && c < 190) to = face.add(0, -0.3, 0);
            else if (c >= 190 && c < 330) to = new Vec3(cx, 105, cz);
            else if (c >= 330 && c < 420) to = f.world(f.position(), 9, 1, -9);
            else if (c >= 420) to = new Vec3(cx, 92, cz);
            else if (t > 400 && !f.underway() && !f.away()) {
                if (landed == 0) landed = t;
                boolean off = t - landed > 44;
                to = !off ? face : at.x > -4 ? f.world(f.position(), -9, 2.5, 0.4) : new Vec3(cx, 78, cz + 60);
                walk(off && at.x > -4.6);
            }
            if (t < 5) landed = 0;
            gaze(p, to);
        }));
        // in the town: two who chat, a third one and a child who are spoken to
        for (boolean late : new boolean[]{false, true}) out.add(new VisualCheck.Shot(late ? "kalhn_v3_evening" : "kalhn_v1_talk", 260, l -> {
            ready(l, 66);
            if (late) l.setDayTime(12100);
            speakers.forEach(net.minecraft.world.entity.Entity::discard);
            gaze = null;
            speakers.clear();
            BlockPos at = folk.greens().get(0).at();
            for (int i = 0; i < 4; i++) {
                int seed = new int[]{3, 60, 25, 9}[i];
                while (i < 3 && TownLook.of(seed, TownLook.GROWN, 0).old()) seed++;
                BlockPos q = com.fimkov.witchsatelier.entity.TownWays.settle(l, at.offset(new int[]{-2, 0, 3, 5}[i], 0, new int[]{-2, -2, -1, 0}[i]));
                var e = person(l, seed, i < 3 ? TownLook.GROWN : TownLook.CHILD, 0, q.getX() + 0.5, q.getY(), q.getZ() + 0.5, 0);
                VisualCheck.later(l, 245, () -> e.setNoAi(false));
                if (i < 2) e.live(List.of(new TownWitchEntity.Stop(0, TownWitchEntity.ABOUT, q, 0)), List.of());
                speakers.add(e);
            }
            VisualCheck.later(l, 245, () -> {
                var p = VisualCheck.player(l.getServer());
                p.getInventory().clearContent();
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, hat());
                p.getPersistentData().remove(com.fimkov.witchsatelier.entity.TownAlarm.GRUDGE);
                p.teleportTo(l, at.getX() + 0.5, at.getY(), at.getZ() + 1.8, 160, 4);
                Minecraft.getInstance().execute(() -> Minecraft.getInstance().options.hideGui = false);
            });
        }, Vec3.atBottomCenterOf(new BlockPos(cx, 80, cz)), 0, 0, false, 680, (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p == null || speakers.size() < 4) return;
            var a = speakers.get(0);
            var b = speakers.get(1);
            Vec3 to = a.position().add(b.position()).scale(0.5).add(0, 1.4, 0);
            if (t > 390) to = speakers.get(t < 530 ? 2 : 3).getEyePosition();
            if (t == 420 || t == 560) { var e = speakers.get(t == 420 ? 2 : 3); e.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND); }
            gaze(p, to);
        }));
        // every cut of cloak in a row, through the gestures, for the arms and the cloth
        for (int half = 0; half < 2; half++) { int side = half; out.add(new VisualCheck.Shot("kalhn_w" + (half + 1) + "_sleeves", 200, l -> {
            ready(l, 50);
            speakers.forEach(net.minecraft.world.entity.Entity::discard);
            speakers.clear();
            BlockPos at = folk.greens().get(0).at();
            String[] cuts = {"craft", "mantle", "robe", "ragged", "cape", "vest", "capelet"};
            for (int i = 0; i < cuts.length; i++) {
                int kin = i < 6 ? TownLook.GROWN : TownLook.CHILD, seed = 1;
                while (!TownLook.of(seed, kin, 0).cloak().equals(cuts[i])) seed++;
                speakers.add(person(l, seed, kin, 0, at.getX() - 5.5 + i * 1.7, at.getY() + 6, at.getZ() + 0.5, side == 0 ? 20 : -60));
            }
            VisualCheck.visitEye = new Vec3(at.getX() - 0.4, at.getY() + 7.3, at.getZ() + 9);
        }, Vec3.atBottomCenterOf(new BlockPos(cx, 80, cz)), 180, 2, false, 26 * 30, (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p != null) p.teleportTo(l, folk.greens().get(0).at().getX() - 0.4, folk.greens().get(0).at().getY() + 5.9, folk.greens().get(0).at().getZ() + 9, 180, 2);
            int[] acts = {TownWitchEntity.TALK, TownWitchEntity.WAVE, TownWitchEntity.TIP, TownWitchEntity.SHRUG, TownWitchEntity.POINT, TownWitchEntity.CHEER, TownWitchEntity.REFUSE, TownWitchEntity.HALT, TownWitchEntity.PONDER, TownWitchEntity.STRETCH, TownWitchEntity.GIVE, TownWitchEntity.CAST, TownWitchEntity.SKY};
            if (t % 60 == 0 && t / 60 < acts.length) for (var e : speakers) e.act(acts[t / 60], 60);
        })); }
        // from the side: the one who rows, close by, and the boat before the town
        out.add(new VisualCheck.Shot("kalhn_o2_row", 200, l -> {
            ready(l, 50);
            VisualCheck.later(l, 60, () -> { Vec3 v = ferry.position(); VisualCheck.player(l.getServer()).teleportTo(l, v.x + 12, v.y + 8, v.z, 90, 20); });
            VisualCheck.later(l, 150, () -> { if (!ferry.underway()) ferry.castOff(); });
        }, Vec3.atBottomCenterOf(new BlockPos(cx, 80, cz)), 0, 0, false, 560, (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            var f = ferry;
            if (p == null) return;
            if (!f.underway() && t < 5) f.castOff();
            int d = f.heading();
            Vec3 at, to;
            if (t >= 130 && t < 260) { double k = (t - 130) / 130.0; at = new Vec3(-5.2 + 0.8 * k, 3.5, (-0.6 - 0.8 * k) * d); to = new Vec3(-1.4, 2.3, -4.8 * d); }
            else if (t < 260) { double k = t / 260.0; at = new Vec3(-7.5 + 1.5 * k, 3.4, (-9.5 + 3 * k) * d); to = new Vec3(-0.6, 2.3, -4.4 * d); }
            else { double k = Math.min(1, (t - 260) / 200.0); at = new Vec3(17 + 4 * k, 5 + 3 * k, (-2 - 10 * k) * d); to = new Vec3(0, 2, 1 * d); }
            
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> film(mc, f, at, to));
        }));
    }

    private static void film(Minecraft mc, com.fimkov.witchsatelier.entity.FerryEntity on, Vec3 at, Vec3 to) {
        if (!(mc.level.getEntity(on.getId()) instanceof com.fimkov.witchsatelier.entity.FerryEntity f)) return;
        Vec3 w = f.world(f.position(), at.x, at.y, at.z), d = f.world(f.position(), to.x, to.y, to.z).subtract(w);
        mc.player.setDeltaMovement(Vec3.ZERO);
        mc.player.setPos(w.x, w.y - mc.player.getEyeHeight(), w.z);
        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
    }

    private static TownWitchEntity victim;

    private static void brawl(List<VisualCheck.Shot> out) {
        out.add(new VisualCheck.Shot("kalhn_e4_town", 200, l -> {
            build(l);
            followed = -1;
            lens = null;
            l.setDayTime(3000);
            l.setWeatherParameters(100000, 0, false, false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = true; mc.options.renderDistance().set(14); mc.options.fov().set(72); });
            for (TownWitchEntity e : folk.all()) { e.settle(); e.setInvisible(false); }
            // the most open place of the town
            BlockPos at = folk.greens().get(0).at();
            VisualCheck.later(l, 236, () -> {
                var p = VisualCheck.player(l.getServer());
                if (p == null) return;
                p.getInventory().clearContent();
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.setHealth(p.getMaxHealth());
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
                p.getPersistentData().remove(com.fimkov.witchsatelier.entity.TownAlarm.GRUDGE);
                com.fimkov.witchsatelier.entity.Taboo.settle(p, 0);
                p.getPersistentData().remove(com.fimkov.witchsatelier.entity.TownAlarm.SEEN);
                p.teleportTo(l, at.getX() + 0.5, at.getY(), at.getZ() + 2.5, 180, 4);
                int k = 0;
                victim = null;
                posts.clear();
                for (TownWitchEntity e : folk.all()) if (k < 4 && !e.child() && !e.look().old() && e.shop() == 0 && e.kin() == TownLook.GROWN) {
                    BlockPos q = com.fimkov.witchsatelier.entity.TownWays.settle(l, at.offset(new int[]{0, 2, -2, 1}[k], 0, new int[]{0, -2, -2, -3}[k]));
                    if (victim == null) victim = e;
                    if (q != null) { e.moveTo(q.getX() + 0.5, q.getY(), q.getZ() + 0.5, 0, 0); posts.put(e, e.position()); }
                    k++;
                }
            });
        }, Vec3.atBottomCenterOf(new BlockPos(cx, 80, cz)), 0, 0, false, 700, (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p == null || victim == null) return;
            // they stay for the blow
            if (t < 34) posts.forEach((e, v) -> { e.getNavigation().stop(); if (e.position().distanceToSqr(v) > 0.04) e.setPos(v); });
            if (t == 34) { p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true); if (victim.distanceToSqr(p) < 25) victim.hurt(l.damageSources().playerAttack(p), 100); }
            Vec3 to;
            var up = folk.all().stream().filter(e -> e.act() == TownWitchEntity.SIGNAL).findFirst();
            if (com.fimkov.witchsatelier.entity.TownWind.has(p)) {
                Vec3 v = p.getDeltaMovement();
                to = p.getEyePosition().add(new Vec3(v.x, 0, v.z).normalize().scale(10)).add(0, -5, 0);
                if (Math.hypot(v.x, v.z) < 0.15) to = p.getY() > victim.getY() + 3 ? victim.position() : null;
            } else if (up.isPresent()) { signal = t; to = up.get().position().add(0, 9, 0); }
            else if (signal > 0 && t - signal < 60) to = new Vec3(cx, 212, cz);
            else to = folk.all().stream().filter(TownWitchEntity::guarding).min(java.util.Comparator.comparingDouble(p::distanceToSqr)).orElse(victim).position().add(0, 1.4, 0);
            if (t == 1) { signal = 0; gaze = null; }
            if (to == null || t > 60 && p.distanceToSqr(victim) > 50 * 50 && !com.fimkov.witchsatelier.entity.TownWind.has(p)) return;
            Vec3 d = to.subtract(p.getEyePosition()).normalize();
            gaze = gaze == null ? d : gaze.add(d.subtract(gaze).scale(0.14)).normalize();
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, p.getEyePosition().add(gaze.scale(10)));
        }));
    }

    private static int signal;
    private static final java.util.Map<TownWitchEntity, Vec3> posts = new java.util.HashMap<>();
    private static Vec3 gaze;

    /** Three grown ones and three children about a place, the first of them on it. */
    private static List<TownWitchEntity> band(ServerLevel l, double x, double y, double z) {
        List<TownWitchEntity> all = new java.util.ArrayList<>();
        double[][] at = {{0, 0}, {2.6, -2.4}, {3.6, 1.4}, {1.8, 1}, {1.6, -1.2}, {3, -0.4}};
        for (int i = 0; i < 6; i++) {
            int seed = new int[]{3, 60, 12, 74, 67, 41}[i];
            while (i < 3 && TownLook.of(seed, TownLook.GROWN, 0).old()) seed++;
            var e = person(l, seed, i < 3 ? TownLook.GROWN : TownLook.CHILD, 0, x + at[i][0], y, z + at[i][1], 90);
            e.setNoAi(false);
            e.live(List.of(new TownWitchEntity.Stop(0, TownWitchEntity.ABOUT, e.blockPosition(), 90)), List.of());
            all.add(e);
        }
        return all;
    }

    private static VisualCheck.Shot stage(String name, int fov, double up, double back, float pitch, java.util.function.BiConsumer<ServerLevel, BlockPos> put) {
        BlockPos b = VisualCheck.BASE;
        return new VisualCheck.Shot(name, 90, l -> {
            VisualCheck.clear(l, b, 12);
            VisualCheck.platform(l, b, 12);
            l.setDayTime(5000);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = true; mc.options.fov().set(fov); });
            put.accept(l, b);
        }, new Vec3(b.getX() + 0.5, b.getY() + 1 + up, b.getZ() + back), 180, pitch, false);
    }

    private static void close(List<VisualCheck.Shot> out, String name, double back, double up, java.util.function.BiConsumer<ServerLevel, BlockPos> put) {
        BlockPos b = VisualCheck.BASE;
        float pitch = (float) Math.toDegrees(Math.atan2(up - 0.7, back));
        out.add(new VisualCheck.Shot(name, 100, l -> {
            VisualCheck.clear(l, b, 12);
            VisualCheck.platform(l, b, 12);
            l.setDayTime(4000);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = true; mc.options.fov().set(50); });
            put.accept(l, b);
        }, name.contains("rope") ? new Vec3(b.getX() + 0.5, b.getY() + 1 + up, b.getZ() + 0.5 - back) : new Vec3(b.getX() + 0.5 + back * 0.35, b.getY() + 1 + up, b.getZ() + 0.5 + back * 0.94), name.contains("rope") ? 0 : 160, pitch, false, name.contains("hide") ? 480 : 260, null));
    }

    private static void moves(List<VisualCheck.Shot> out, String name, int... acts) {
        close(out, name, 4.5, 1.9, (l, b) -> {
            for (int i = 0; i < acts.length; i++) {
                int act = acts[i] % 1000, lasts = act == TownWitchEntity.ROCK || act == TownWitchEntity.DRINK ? 84 : act == TownWitchEntity.LAUGH || act == TownWitchEntity.CHEER ? 46 : 62;
                var e = person(l, 24 + act * 5, acts[i] > 1000 ? TownLook.CHILD : TownLook.GROWN, i % 3, b.getX() + 0.5 + (i - 1.5) * 1.25, b.getY() + 1, b.getZ() + 0.5, (i - 1.5f) * 8 - 18);
                for (int t = 60; t < 560; t += lasts + 14) {
                    VisualCheck.later(l, t, () -> e.act(act, lasts));
                    VisualCheck.later(l, t + lasts, () -> e.act(TownWitchEntity.IDLE, 0));
                }
            }
        });
    }

    /** Sixteen at a time: two rows of grown ones, a row of children before them. */
    private static void grid(List<VisualCheck.Shot> out, String name, int set, boolean behind) {
        out.add(stage(name, 46, 2.5, 7.6, 14, (l, b) -> {
            for (int i = 0; i < 17; i++) {
                int row = i < 6 ? 0 : i < 11 ? 1 : 2, n = row == 1 ? 5 : 6, k = i - (row == 0 ? 0 : row == 1 ? 6 : 11);
                person(l, 100 * set + i + 1, row == 2 ? TownLook.CHILD : TownLook.GROWN, row == 2 && k >= 4 ? set + 1 : 0, b.getX() + 0.5 + (k - (n - 1) / 2.0) * (1.4 - row * 0.12), b.getY() + 1, b.getZ() - 2.2 + row * 1.7, behind ? 180 : 0);
            }
        }));
    }

    private static void acts(List<VisualCheck.Shot> out, String name, int set) {
        out.add(stage(name, 46, 2.3, 6.4, 14, (l, b) -> {
            for (int i = 0; i < 8; i++) {
                int act = set * 8 + i + 1;
                boolean child = act == TownWitchEntity.DRAW || act == TownWitchEntity.WRITE || act == TownWitchEntity.RAISE || act == TownWitchEntity.CHEER || act == TownWitchEntity.CLAP || act == TownWitchEntity.POINT;
                var e = person(l, 40 + act, child ? TownLook.CHILD : TownLook.GROWN, 0, b.getX() + 0.5 + (i % 4 - 1.5) * 1.9, b.getY() + 1, b.getZ() - 1.4 + i / 4 * 2.2, (i % 4 - 1.5f) * 14);
                if (act == TownWitchEntity.WRITE || act == TownWitchEntity.RAISE || act == TownWitchEntity.DRINK || act == TownWitchEntity.READ) e.posture(TownWitchEntity.SIT);
                if (act == TownWitchEntity.DRAW) e.posture(TownWitchEntity.KNEEL);
                if (act > 24) e.carry(act - 24); else e.act(act, 9999);
            }
        }));
    }

    static TownWitchEntity person(ServerLevel l, int seed, int kin, int atelier, double x, double y, double z, float yaw) {
        TownWitchEntity e = com.fimkov.witchsatelier.registry.ModEntities.TOWN_WITCH.get().create(l);
        e.moveTo(x, y, z, yaw, 0);
        e.setLook(seed, kin, atelier);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
        e.setNoAi(true);
        l.addFreshEntity(e);
        return e;
    }

    private static void view(List<VisualCheck.Shot> out, String name, int time, double ex, double ey, double ez, double tx, double ty, double tz) {
        double dx = tx - ex, dy = ty - ey, dz = tz - ez;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        out.add(new VisualCheck.Shot(name, name.contains("00") ? 700 : 260, l -> {
            build(l);
            l.setDayTime(time);
            l.setWeatherParameters(100000, 0, false, false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = true; mc.options.renderDistance().set(name.contains("kalhn_y") ? 9 : 24); mc.options.fov().set(name.matches("kalhn_(s\\d|q[34]).*") ? 85 : name.contains("kalhn_r") ? 55 : 70); });
            double x = ex, y = ey, z = ez;
            if (!name.matches("kalhn_(s\\d|q[34]).*") && ey < 20 && Math.hypot(ex, ez) < 86) {
                // on foot: the nearest place in a street, at a grown witch's height
                search:
                for (int r = 0; r < 12; r++) for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) if (roomy(ex + i, ez + j)) { x = ex + i; z = ez + j; break search; }
                y = town.street(x, z) + 2.65;
            }
            VisualCheck.visitEye = new Vec3(cx + x, 62 + y, cz + z);
        }, new Vec3(ex, 62 + ey, ez), yaw, pitch, false, name.startsWith("film_") ? 260 : 0, name.startsWith("film_") ? null : null));
    }

    private static void shop(List<VisualCheck.Shot> out, String name, double ex, double ey, double ez, double tx, double ty, double tz) {
        view(out, name, 6000, KalhnShop.X0 + ex, ey + 0.001, KalhnShop.Z0 + ez, KalhnShop.X0 + tx, ty, KalhnShop.Z0 + tz);
    }

    private static boolean roomy(double x, double z) {
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) if (!town.walk(x + i, z + j)) return false;
        return true;
    }

    private static boolean sea(ServerLevel l, int x, int z) {
        return l.getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(60), QuartPos.fromBlock(z)).is(BiomeTags.IS_OCEAN) && l.getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(60), QuartPos.fromBlock(z)).value().getBaseTemperature() > 0.3f
                && !l.getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(60), QuartPos.fromBlock(z)).unwrapKey().map(k -> k.location().getPath()).orElse("").matches(".*(cold|frozen).*");
    }

    private static void build(ServerLevel l) {
        if (built) return;
        built = true;
        search:
        for (int r = 6; r < 160; r++) for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) {
            if (Math.max(Math.abs(i), Math.abs(j)) != r) continue;
            boolean all = true;
            for (int a = -280; a <= 280 && all; a += 70) for (int b = -280; b <= 280; b += 70) if (!sea(l, i * 128 + a, j * 128 + b)) { all = false; break; }
            if (all) { cx = i * 128; cz = j * 128; break search; }
        }
        // what an earlier town had up there and this one has not
        for (var p : net.minecraft.core.BlockPos.betweenClosed(cx - 18, 150, cz - 18, cx + 18, 230, cz + 18)) if (!l.getBlockState(p).isAir()) l.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        plan = KalhnSite.build(l, cx, cz);
        town = plan.town;
        // the whole town stays awake: people put into a chunk that goes to sleep come back as others than the ones held here
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 18; z++) l.setChunkForced((cx >> 4) + x, (cz >> 4) + z, true);
        folk = plan.folk.settle(l, cx, cz);
        ferry = KalhnSite.ferry(l, plan, cx, cz);
    }
}
