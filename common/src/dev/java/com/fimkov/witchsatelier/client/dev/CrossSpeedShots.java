package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.network.Payloads;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Speed through a window, measured: a player thrown at one again and again, her speed on her own client logged before
 * and after, with the connection as it is, slowed, or stalled just as her client tells of the crossing.
 */
final class CrossSpeedShots {
    private CrossSpeedShots() {}

    private static final int EVERY = 60, TIMES = 6;
    private static final Vec3 START = new Vec3(0.5, 222.9, 0.5);

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("crossspeed_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        for (String net : List.of("lan", "lag", "stall")) {
            out.add(new VisualCheck.Shot("crossspeed_near_" + net, 60 + EVERY * TIMES, CrossSpeedShots::near, START, 90, 0, false));
            out.add(new VisualCheck.Shot("crossspeed_nether_" + net, 60 + EVERY * TIMES, CrossSpeedShots::nether, START, 90, 0, false));
        }
        return out;
    }

    private static void near(ServerLevel l) {
        RemoteShots.stage(l);
        lane(l, -4, 15);
    }

    private static void nether(ServerLevel l) {
        WaymarkShots.crossNetherStage(l);
        lane(l, -4, 15);
        ServerLevel n = l.getServer().getLevel(Level.NETHER);
        if (n != null) lane(n, -3, 15);
    }

    /** Nothing in the way of a flight along x. */
    private static void lane(ServerLevel l, int from, int to) {
        for (int x = from; x <= to; x++) for (int y = 1; y <= 3; y++) for (int z = -1; z <= 1; z++) {
            if (x == 6) continue;
            l.setBlock(VisualCheck.BASE.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
        }
    }

    /** Each way, in milliseconds; and how long everything from the word of a crossing on is held up. */
    private static volatile int lag, stall;

    private static final class Slow extends ChannelDuplexHandler {
        private long in, out;
        /** What waits on the line, in order: two messages due at the same moment may not overtake each other. */
        private final java.util.ArrayDeque<Runnable> coming = new java.util.ArrayDeque<>(), going = new java.util.ArrayDeque<>();

        private static void next(java.util.ArrayDeque<Runnable> line) {
            Runnable first;
            synchronized (line) { first = line.poll(); }
            if (first != null) first.run();
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            in = Math.max(in, System.nanoTime() + lag * 1_000_000L);
            synchronized (coming) { coming.add(() -> ctx.fireChannelRead(msg)); }
            ctx.executor().schedule(() -> next(coming), in - System.nanoTime(), TimeUnit.NANOSECONDS);
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
            boolean word = msg instanceof ServerboundCustomPayloadPacket p && p.payload() instanceof Payloads.PortalCross;
            out = Math.max(out, System.nanoTime() + (lag + (word ? stall : 0)) * 1_000_000L);
            synchronized (going) { going.add(() -> ctx.writeAndFlush(msg, promise)); }
            ctx.executor().schedule(() -> next(going), out - System.nanoTime(), TimeUnit.NANOSECONDS);
        }
    }

    /** Slows this client's connection from here on: {@code each} milliseconds each way, and {@code held} more after a crossing. */
    static void slow(Minecraft mc, int each, int held) {
        var pipe = VisualCheck.<io.netty.channel.Channel>field(net.minecraft.network.Connection.class, "channel", mc.getConnection().getConnection()).pipeline();
        if (pipe.get("witchsatelier_slow") == null) pipe.addBefore("packet_handler", "witchsatelier_slow", new Slow());
        lag = each;
        stall = held;
    }

    private static Vec3 lastPos, lastVel = Vec3.ZERO;
    private static Object lastLevel;
    private static int since = -1;
    private static boolean flung;
    private static final StringBuilder LINE = new StringBuilder();

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (mc.player == null || mc.getConnection() == null) return;
        slow(mc, now.name().endsWith("lan") ? 0 : 100, now.name().endsWith("stall") ? 250 : 0);
        if (mc.getSingleplayerServer() != null) WaymarkShots.runDue(mc.getSingleplayerServer());
        int t = now.delay() + 50 - timer - 100;
        if (t < 0) return;
        Vec3 pos = mc.player.position(), vel = mc.player.getDeltaMovement();
        if (t % EVERY == 0) {
            MinecraftServer server = mc.getSingleplayerServer();
            server.execute(() -> {
                ServerPlayer p = VisualCheck.player(server);
                if (p == null) return;
                p.teleportTo(server.getLevel(Level.OVERWORLD), START.x, START.y - p.getEyeHeight(), START.z, 90, 0);
            });
            flung = false;
            since = -1;
        } else if (t % EVERY == 30) {
            mc.player.setDeltaMovement(-1.5, 0, 0);
            flung = true;
        } else if (flung && since < 0 && lastPos != null && (lastLevel != mc.level || pos.distanceTo(lastPos) > 6)) {
            since = 0;
            LINE.setLength(0);
            LINE.append(String.format(Locale.ROOT, "before %s", text(lastVel)));
        }
        if (since >= 0 && since < 9) LINE.append(String.format(Locale.ROOT, " | %d: %s", since++, text(vel)));
        if (since == 9) {
            WitchsAtelier.LOGGER.info("[crossspeed] {} {}", now.name(), LINE);
            since = 10;
        }
        if (t % EVERY == EVERY - 1 && since < 0) WitchsAtelier.LOGGER.info("[crossspeed] {} never crossed, at {} moving {}", now.name(), pos, vel);
        // held at the disc she is stopped on purpose; the speed she came with is the last one above a standstill
        if (vel.length() > 0.01) lastVel = vel;
        lastPos = pos;
        lastLevel = mc.level;
    }

    private static String text(Vec3 v) {
        return String.format(Locale.ROOT, "%.2f (%.2f %.2f %.2f)", v.length(), v.x, v.y, v.z);
    }
}
