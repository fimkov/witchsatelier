package com.fimkov.witchsatelier.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.StrangerRun;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.world.labyrinth.Faint;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives.Life;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Two real clients on a dedicated server go through the labyrinth ({@code -Dwitchsatelier.smoke=duo}, tools/duo.sh). This side sets the
 * scenes, tells the clients what to do by files and says what held and what did not.
 */
public final class DuoServer {
    private DuoServer() {}

    private record Step(String name, int limit, Runnable first, BooleanSupplier until) {}

    static final Path DIR = Path.of(System.getProperty("witchsatelier.duo", "."));
    private static final ArrayDeque<Step> STEPS = new ArrayDeque<>();
    private static MinecraftServer server;
    private static Step now;
    private static int age, orders, failed;
    private static Life life;
    private static UUID chosen;
    private static LabyrinthLives.Ready ready;
    private static int shot;

    static void init() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> { server = e.getServer(); tick(); });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> say("%s joined in %s", e.getEntity().getGameProfile().getName(), e.getEntity().level().dimension().location()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> say("%s left", e.getEntity().getGameProfile().getName()));
        if (Files.exists(DIR.resolve("wake"))) wake();
        else if (Files.exists(DIR.resolve("second"))) second();
        else first();
    }

    private static void say(String s, Object... a) {
        WitchsAtelier.LOGGER.info("[duo] " + String.format(s, a));
    }

    private static void step(String name, int limit, Runnable first, BooleanSupplier until) {
        STEPS.add(new Step(name, limit, first, until));
    }

    private static void check(String name, BooleanSupplier ok) {
        step(name, 1, () -> {}, ok);
    }

    private static void wait(int ticks) {
        step("wait", ticks + 5, () -> {}, () -> age >= ticks);
    }

    private static void tick() {
        if (now == null) {
            if ((now = STEPS.poll()) == null) return;
            age = 0;
            now.first.run();
        }
        age++;
        if (life != null && life.show() != null && age % 40 == 0) say("show %d: %s", life.show().time(), both());
        boolean ok = now.until.getAsBoolean();
        if (!ok && age < now.limit) return;
        if (!now.name.equals("wait")) say("%s %s after %d ticks; %s", ok ? "PASS" : "FAIL", now.name, age, both());
        if (!ok) failed++;
        now = null;
    }

    private static String both() {
        StringBuilder out = new StringBuilder();
        for (String n : List.of("Coco", "Agott")) {
            ServerPlayer p = who(n);
            out.append(n).append(p == null ? " away" : String.format(" %s %.0f %.0f %.0f hp %.0f weight %.3f%s%s", p.level().dimension().location().getPath(), p.getX(), p.getY(), p.getZ(), p.getHealth(), p.getGravity(),
                    p.isAlive() ? "" : " dead", Faint.held(p) ? " lies" : "")).append("; ");
        }
        return out.append(String.format("%.1f ms a tick", server.getAverageTickTimeNanos() / 1e6)).toString();
    }

    // ------------------------------------------------------------------------------------------------ what is asked and told

    private static ServerPlayer who(String name) {
        return server.getPlayerList().getPlayerByName(name);
    }

    private static ServerPlayer coco() { return who("Coco"); }

    private static ServerPlayer agott() { return who("Agott"); }

    private static ServerPlayer one() { return chosen == null ? null : server.getPlayerList().getPlayer(chosen); }

    private static ServerPlayer other() {
        ServerPlayer c = coco();
        return c != null && c.getUUID().equals(chosen) ? agott() : c;
    }

    private static boolean in(ServerPlayer p) {
        return p != null && p.isAlive() && p.level().dimension() == LabyrinthDragonEntity.LABYRINTH && p.tickCount > 5;
    }

    /** At home, on her feet, with her own weight, and in no labyrinth any more. */
    private static boolean home(ServerPlayer p) {
        return p != null && p.isAlive() && p.level().dimension() == Level.OVERWORLD && p.tickCount > 5 && Math.abs(p.getGravity() - 0.08) < 1e-4 && LabyrinthLives.of(server).lifeOf(p.getUUID()) == null;
    }

    private static boolean has(ServerPlayer p, Item what) {
        return p != null && p.getInventory().contains(new ItemStack(what));
    }

    private static boolean blood(ServerPlayer p) { return has(p, ModItems.BLOOD_INK.get()) && !has(p, ModItems.CONJURING_INK.get()); }

    private static boolean clean(ServerPlayer p) { return !has(p, ModItems.BLOOD_INK.get()) && has(p, ModItems.CONJURING_INK.get()); }

    private static void order(String name, String what) {
        try {
            Path to = DIR.resolve("orders-" + name), tmp = DIR.resolve("orders-" + name + ".tmp");
            Files.writeString(tmp, ++orders + " " + what);
            Files.move(tmp, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void orderBoth(String what) {
        order("Coco", what);
        order("Agott", what);
    }

    private static void order(ServerPlayer p, String what) {
        if (p != null) order(p.getGameProfile().getName(), what);
    }

    private static void ready(ServerPlayer p, double x) {
        ServerLevel l = server.overworld();
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        p.getInventory().add(new ItemStack(ModItems.CONJURING_INK.get(), 3));
        p.getInventory().add(new ItemStack(ModItems.INK_PEN.get()));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, -1, 9, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.SATURATION, -1, 0, false, false));
        BlockPos g = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, BlockPos.containing(x, 0, 0));
        p.teleportTo(l, x + 0.5, g.getY(), 0.5, 0, 0);
    }

    // ------------------------------------------------------------------------------------------------ the scenes

    private static void joined() {
        step("both are in the game", 20 * 240, () -> {}, () -> coco() != null && agott() != null && coco().tickCount > 60 && agott().tickCount > 60);
    }

    private static void quick(String what) {
        step(what + ": both go in", 20 * 90, () -> {
            orderBoth("idle");
            life = null;
            chosen = null;
            ready(coco(), 0);
            ready(agott(), 4);
            ready = LabyrinthLives.of(server).ready(server);
        }, () -> {
            if (age < 40) return false;
            Vec3 on = new Vec3(0, 0, 1);
            for (ServerPlayer p : List.of(coco(), agott())) if (p.level().dimension() == Level.OVERWORLD) LabyrinthLives.debugEnter(p, ready, on);
            return in(coco()) && in(agott());
        });
        broken(what);
    }

    /** One line of his spell is wiped off, as a rag or a broken block would. */
    private static void broken(String what) {
        step(what + ": his spell is on its wall", 600, () -> life = LabyrinthLives.of(server).lifeOf(coco().getUUID()), () -> life != null && life.drawn());
        wait(60);
        step(what + ": a line is wiped off, the end begins", 100, () -> {
            var ink = life.ink();
            GlyphService.eraseStrokes(LabyrinthLives.labyrinth(server), List.of(ink.get(0)));
        }, () -> life.show() != null && life.show().time() > 0);
    }

    private static void at(String name, int time, Runnable then) {
        step(name, 1400, () -> {}, () -> {
            if (life.show() == null || life.show().time() < time) return false;
            chosen = life.chosen();
            then.run();
            return true;
        });
    }

    private static void both(String tag) {
        orderBoth("shot:" + tag);
    }

    private static void first() {
        joined();
        step("set", 60, () -> {
            server.overworld().setDayTime(13000);
            ready(coco(), 0);
            ready(agott(), 3);
        }, () -> age > 50);
        step("the Stranger turns up", 1200, () -> {}, () -> age % 40 == 1 && StrangerRun.appear(coco()) != null);
        step("both run after him and are in one city", 20 * 150, () -> orderBoth("chase"), () -> {
            LabyrinthLives l = LabyrinthLives.of(server);
            return in(coco()) && in(agott()) && l.lifeOf(coco().getUUID()) != null && l.lifeOf(coco().getUUID()) == l.lifeOf(agott().getUUID());
        });
        wait(60);
        step("city", 60, () -> { orderBoth("look"); life = LabyrinthLives.of(server).lifeOf(coco().getUUID()); }, () -> age > 40);
        step("shot", 60, () -> both("1_city"), () -> age > 30);
        step("the dragon is there", 1200, () -> {}, () -> life.dragon() != null);
        step("Agott falls and comes to in the same city", 600, () -> agott().kill(), () -> age > 10 && in(agott()) && LabyrinthLives.of(server).lifeOf(agott().getUUID()) == life);
        step("Coco leaves the game", 200, () -> order("Coco", "leave:4000"), () -> coco() == null);
        step("Coco is back in the same city", 1200, () -> {}, () -> in(coco()) && LabyrinthLives.of(server).lifeOf(coco().getUUID()) == life);
        wait(60);
        step("ink", 20, () -> { agott().getInventory().clearContent(); agott().getInventory().add(new ItemStack(ModItems.CONJURING_INK.get(), 3)); }, () -> true);
        broken("first");
        for (int t : new int[]{90, 200, 300}) at("shot at " + t, t, () -> both("2_end_" + t));
        at("both hang in the sky", 300, () -> {});
        check("neither has any weight", () -> LabyrinthEnd.aloft(coco()) && LabyrinthEnd.aloft(agott()));
        for (int t : new int[]{440, 560, 640}) at("shot at " + t, t, () -> both("2_end_" + t));
        step("first: both are home", 1200, () -> {}, () -> home(one()) && home(other()));
        check("first: she lies senseless and the other does not", () -> Faint.asleep(one()) && !Faint.held(other()));
        step("shot home", 40, () -> both("3_home"), () -> age > 20);
        check("first: her ink is blood, the other's is not", () -> blood(one()) && clean(other()));
        step("the other finds her and she wakes", 380, () -> order(other(), "find"), () -> !Faint.asleep(one()));
        step("shot rise", 40, () -> both("4_wakes"), () -> age > 20);
        step("she is on her feet", 200, () -> {}, () -> !Faint.held(one()));
        check("no labyrinth is left", () -> LabyrinthLives.of(server).all().isEmpty());

        quick("second");
        at("second: she whom he was to come to leaves the game", 300, () -> order(one(), "leave:6000"));
        step("second: he comes to the other", 400, () -> {}, () -> life.chosen() != null && !life.chosen().equals(chosen) && server.getPlayerList().getPlayer(life.chosen()) != null);
        step("second: she who left is home when she is back", 1400, () -> {}, () -> home(one()));
        step("second: the other is home", 1400, () -> {}, () -> home(other()));
        check("second: only the other's ink is blood", () -> clean(one()) && blood(other()));

        quick("third");
        at("third: she leaves while he bends over her", LabyrinthEnd.DROP + 60, () -> order(one(), "leave:4000"));
        step("third: she is home when she is back", 1400, () -> {}, () -> age > 60 && home(one()));
        step("third: the other is home", 1400, () -> {}, () -> home(other()));
        step("third: her ink is blood all the same, the other's is not", 100, () -> {}, () -> blood(one()) && clean(other()));

        quick("fourth");
        at("fourth: the server stops in the middle of it", 250, () -> {
            try {
                Files.writeString(DIR.resolve("second"), failed + "");
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            server.halt(false);
        });
    }

    /** Only how she lies there and is found. */
    private static void wake() {
        joined();
        quick("wake");
        step("day", 5, () -> server.overworld().setDayTime(4000), () -> true);
        step("both are home", 1200, () -> {}, () -> { if (life.chosen() != null) chosen = life.chosen(); return home(one()) && home(other()); });
        step("she comes near", 100, () -> order(other(), "watch"), () -> age > 60);
        step("shot", 40, () -> both("5_lies"), () -> age > 20);
        step("she finds her", 200, () -> order(other(), "find"), () -> !Faint.asleep(one()));
        for (int k = 0; k < 3; k++) {
            int n = k;
            step("shot", 40, () -> both("5_rise_" + n), () -> age > 24);
        }
        step("end", 60, () -> orderBoth("quit"), () -> age > 40);
        step("stop", 5, () -> server.halt(false), () -> true);
    }

    private static void second() {
        joined();
        step("fourth: both are home after the stop", 1200, () -> {}, () -> home(coco()) && home(agott()));
        step("fourth: one of them has his blood in her ink", 100, () -> {}, () -> blood(coco()) ^ blood(agott()));
        check("fourth: no labyrinth is left", () -> LabyrinthLives.of(server).all().isEmpty());

        quick("fifth");
        at("fifth: the other dies in the fall", 100, () -> other().kill());
        step("fifth: she comes to at home", 400, () -> {}, () -> home(other()));
        at("fifth: she cuts it short", LabyrinthEnd.HURRY + 10, () -> order(one(), "use"));
        step("fifth: she is home at once", 100, () -> {}, () -> home(one()));
        check("fifth: her ink is blood", () -> blood(one()));
        step("fifth: nothing is left", 400, () -> {}, () -> LabyrinthLives.of(server).all().isEmpty());
        step("end", 60, () -> {
            say("DONE, %d failed in this half", failed);
            orderBoth("quit");
        }, () -> age > 40);
        step("stop", 5, () -> server.halt(false), () -> true);
    }
}
