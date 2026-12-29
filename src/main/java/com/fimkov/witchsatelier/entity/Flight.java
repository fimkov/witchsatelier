package com.fimkov.witchsatelier.entity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Whether someone is up in the air by more than their own legs, told by how they move and not by what carries them: whoever
 * has had nothing under them for a while and does not fall as a stone falls is held up by something, be it shoes, a spell, a
 * potion, a broom or another mod's wings. Asked every tick, or what it remembers is no longer true.
 */
final class Flight {
    /** Ticks without anything under them before it counts, unless they are plainly flying; and the least air there has to be beneath. */
    private static final int WHILE = 14;
    private static final double AIR = 3;
    /** A place no higher than this from floor to ceiling is a room, and nobody flies in a room. */
    private static final double ROOM = 12;
    /** How far to the ground they are taken to have come down. */
    private static final double DOWN = 1.2;

    private final double[] heights = new double[13];
    private long last = -10;
    private int loose, roofed;
    /** Aloft, from when it was noticed until they have something under their feet again. */
    boolean aloft;

    void tick(Player p, long now) {
        if (now == last) return;
        if (now != last + 1) { loose = roofed = 0; aloft = false; }
        last = now;
        // whoever rides is held by what they ride
        Entity body = p.getRootVehicle();
        if (body.onGround() || body.isInWater() || body.isInLava() || p.onClimbable()) {
            loose = roofed = 0;
            aloft = false;
            return;
        }
        heights[loose++ % heights.length] = body.getY();
        if (aloft) {
            if (loose % 4 == 0) roofed = room(p) ? roofed + 4 : 0;
            if (roofed > 20 || !open(body, DOWN)) { aloft = false; loose = roofed = 0; }
            return;
        }
        // an elytra or wings of another mod's are plain to see
        boolean wings = p.isFallFlying() || p.getAbilities().flying;
        if (wings ? loose < 2 : loose < WHILE || !held() && !blown(p)) return;
        aloft = open(body, AIR) && !room(p);
    }

    /** Not falling: a body with nothing to hold it loses more than half a block a tick of its speed in the time looked at. */
    private boolean held() {
        double before = (height(8) - height(12)) / 4, now = (height(0) - height(4)) / 4;
        return now - before > -0.25 && now > -1;
    }

    /** Where they were so many ticks ago. */
    private double height(int ago) {
        return heights[(loose - 1 - ago) % heights.length];
    }

    /** Thrown up by a burst of wind of their own making: that is a fall upside down, and yet a way of flying. */
    private static boolean blown(Player p) {
        return p.currentExplosionCause != null && p.currentExplosionCause.getType() == EntityType.WIND_CHARGE
                && p.currentImpulseImpactPos != null && p.getY() > p.currentImpulseImpactPos.y + AIR;
    }

    /** Whether there is only air for so far beneath. */
    static boolean open(Entity body, double far) {
        AABB b = body.getBoundingBox(), under = new AABB(b.minX, b.minY - far, b.minZ, b.maxX, b.minY, b.maxZ);
        return body.level().noCollision(body, under) && !body.level().containsAnyLiquid(under);
    }

    private static boolean room(Player p) {
        Vec3 at = p.getEyePosition();
        double up = clear(p, at, ROOM);
        return up < ROOM && up + clear(p, at, -ROOM) < ROOM;
    }

    private static double clear(Player p, Vec3 from, double far) {
        HitResult hit = p.level().clip(new ClipContext(from, from.add(0, far, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS ? Math.abs(far) : Math.abs(hit.getLocation().y - from.y);
    }
}
