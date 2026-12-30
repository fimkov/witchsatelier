package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.platform.event.LevelTickEvent;
import com.fimkov.witchsatelier.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * How Kalhn is rid of an attacker: a great wind takes them up over the roofs, carries them out through the air and sets
 * them down on the landing before the gate. Nobody is killed, and nobody is wounded by it.
 */
public final class TownWind {
    private static final int LONGEST = 700;
    private static final double SPEED = 0.85;

    private static final class Flight {
        final ServerLevel level;
        final BlockPos to;
        final double high;
        int age;
        boolean down;

        Flight(ServerLevel level, BlockPos to, double high) { this.level = level; this.to = to; this.high = high; }
    }

    private static final Map<UUID, Flight> FLIGHTS = new HashMap<>();

    private TownWind() {}

    /** Whether the wind has this player just now. */
    public static boolean has(ServerPlayer p) { return FLIGHTS.containsKey(p.getUUID()); }

    static void carry(ServerPlayer p, BlockPos to) {
        p.stopRiding();
        p.stopUsingItem();
        FLIGHTS.put(p.getUUID(), new Flight(p.serverLevel(), to, p.getY() + 11));
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.ELEMENT_WIND.get(), SoundSource.NEUTRAL, 1.6f, 0.7f);
    }

    private static int roof(ServerLevel l, double x, double z) { return l.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z)); }

    /** The highest thing within the next blocks that way. */
    private static int ahead(ServerLevel l, Vec3 from, Vec3 dir) {
        int top = l.getMinBuildHeight();
        for (int k = 0; k <= 12; k += 2) top = Math.max(top, roof(l, from.x + dir.x * k, from.z + dir.z * k));
        return top;
    }

    public static void onLevelTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel l) || FLIGHTS.isEmpty()) return;
        for (Iterator<Map.Entry<UUID, Flight>> it = FLIGHTS.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Flight f = en.getValue();
            if (f.level != l) continue;
            ServerPlayer p = l.getServer().getPlayerList().getPlayer(en.getKey());
            if (p == null || !p.isAlive() || p.level() != l || p.gameMode.isCreative() || p.isSpectator() || ++f.age > LONGEST || !blow(l, p, f)) {
                it.remove();
                if (p != null) { p.removeEffect(MobEffects.LEVITATION); p.resetFallDistance(); }
            }
        }
    }

    /** One tick of the way; false once they stand on the ground again. */
    private static boolean blow(ServerLevel l, ServerPlayer p, Flight f) {
        Vec3 at = p.position(), off = new Vec3(f.to.getX() + 0.5 - at.x, 0, f.to.getZ() + 0.5 - at.z);
        double far = off.length();
        if (far < 1.2) f.down = true;
        Vec3 v;
        if (f.down) {
            if (p.onGround() || p.isInWater() || at.y < f.to.getY() + 0.1) return false;
            v = off.scale(0.15).add(0, -Math.min(0.5, 0.12 + (at.y - f.to.getY()) * 0.05), 0);
        } else {
            Vec3 dir = off.scale(1 / far);
            // round whatever stands too high to pass over, such as the watchtower
            int top = ahead(l, at, dir);
            for (int k = 1; k <= 4 && top > at.y + 24; k++) for (int s = -1; s <= 1 && top > at.y + 24; s += 2) {
                Vec3 d = off.scale(1 / far).yRot((float) (s * k * Math.PI / 7));
                int t = ahead(l, at, d);
                if (t < top) { top = t; dir = d; }
            }
            // a long bow: high over the town, lower and lower towards the landing
            double lift = Math.max(top + 4, Math.min(f.high, f.to.getY() + 2 + far * 0.9)) - at.y, go = f.age < 14 ? 0 : lift > 1.5 ? 0.12 : 1;
            // it lets go bit by bit over the landing
            go *= SPEED * Math.min(1, 0.4 + far / 14);
            v = dir.scale(go).add(0, Math.max(-0.6, Math.min(0.75, lift * 0.16)), 0);
        }
        Vec3 now = p.getDeltaMovement();
        // it takes hold with a swing, not with a jerk
        p.setDeltaMovement(now.add(v.subtract(now).scale(f.age < 12 ? 0.25 : 0.4)));
        p.hurtMarked = true;
        p.resetFallDistance();
        // borne up as far as the server is concerned, and soft on the ground should they leave on the way
        if (f.age % 10 == 1) {
            p.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 14, 0, true, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200, 0, true, false, false));
        }
        double r = 1.5, a = f.age * 0.55;
        for (int k = 0; k < 3; k++) {
            double b = a + k * Math.PI * 2 / 3, h = (f.age * 0.09 + k * 0.7) % 2.1;
            l.sendParticles(Drawn.streak(1.1f), at.x + Math.cos(b) * r, at.y - 0.4 + h, at.z + Math.sin(b) * r, 0, -Math.sin(b) + v.x, 0.35 + v.y, Math.cos(b) + v.z, 0.3);
        }
        if (f.age % 6 == 0) l.sendParticles(Drawn.sickle(1.4f), at.x, at.y - 0.5, at.z, 2, 0.8, 0.2, 0.8, 0.02);
        if (f.age % 32 == 0) l.playSound(null, at.x, at.y, at.z, ModSounds.ELEMENT_WIND.get(), SoundSource.NEUTRAL, 1f, 0.8f);
        return true;
    }
}
