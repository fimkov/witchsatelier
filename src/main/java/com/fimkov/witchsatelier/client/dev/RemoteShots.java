package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.portal.WatchedCarry;
import com.fimkov.witchsatelier.client.portal.WindowwayClient;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Someone else at a pair of windows, as another client sees her: a player made on this client only, standing and
 * walking where the server knows nothing of her. A west window at x -5 and an east one at x 7 both look east, so
 * walking west into the first she comes out of the second walking east. Also the eye stood half way out of a window.
 */
final class RemoteShots {
    private RemoteShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;
    private static final Vec3 NEAR = new Vec3(-5, 223, 0.5), FAR = new Vec3(7, 223, 0.5);
    /** An entity id of her own, far above any the server hands out in a test world. */
    private static final int ID = Integer.MAX_VALUE - 77;

    private static RemotePlayer remote;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("wwremote_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        // the eye half way out of the far window, in its hole, looking out of it: the world in front, not the window's back
        out.add(new VisualCheck.Shot("wwremote_half", 40, RemoteShots::stage, new Vec3(6.93, 223.2, 0.5), -90, 5, false));
        // she walks about in front of the far window, seen only through the near one
        out.add(new VisualCheck.Shot("wwremote_through", 60, RemoteShots::stage, new Vec3(-1.5, 223.2, 0.5), 90, 8, false));
        // she is half way through, carried across as a watching client carries her: half of her out of the near window
        out.add(new VisualCheck.Shot("wwremote_cross", 40, RemoteShots::stage, new Vec3(-2.6, 223.0, 3.1), 137, 12, false));
        return out;
    }

    private static void stage(ServerLevel l) {
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.platform(l, BASE, 16);
        for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) {
            l.setBlock(BASE.offset(-6, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            l.setBlock(BASE.offset(6, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
        }
        l.setBlock(BASE.offset(10, 1, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        l.setBlock(BASE.offset(10, 2, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        BlockPos a = BASE.offset(-6, 2, 0), b = BASE.offset(6, 2, 0);
        SurfacePlane pa = SurfacePlane.of(a, Direction.EAST), pb = SurfacePlane.of(b, Direction.EAST);
        Pt ca = pa.toUV(Vec3.atCenterOf(a).add(0.5, 0.5, 0)), cb = pb.toUV(Vec3.atCenterOf(b).add(0.5, 0.5, 0));
        GlyphService.inscribe(l, pa, new GlyphSketch(ca, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
        GlyphService.inscribe(l, pb, new GlyphSketch(cb, 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
    }

    /** Takes her away again, before the next shot. */
    static void finish(Minecraft mc) {
        if (remote != null && mc.level != null) mc.level.removeEntity(remote.getId(), Entity.RemovalReason.DISCARDED);
        remote = null;
    }

    private static PortalFrame frameAt(Minecraft mc, Vec3 c) {
        for (PortalFrame f : WindowwayClient.frames(mc.level)) if (f.center().distanceTo(c) < 0.6) return f;
        return null;
    }

    private static RemotePlayer make(Minecraft mc, Vec3 feet, float yaw) {
        finish(mc);
        RemotePlayer rp = new RemotePlayer(mc.level, new GameProfile(UUID.nameUUIDFromBytes("wwremote".getBytes()), "Remote"));
        rp.setId(ID);
        rp.moveTo(feet.x, feet.y, feet.z, yaw, 0);
        rp.setYHeadRot(yaw);
        rp.yHeadRotO = yaw;
        rp.yBodyRot = yaw;
        rp.yBodyRotO = yaw;
        mc.level.addEntity(rp);
        remote = rp;
        return rp;
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (mc.level == null) return;
        int start = now.delay() + 50;
        switch (now.name()) {
            case "wwremote_through" -> {
                // to and fro in front of the far window, a step at a time, the way the server's word of her comes in
                int t = start - timer;
                if (t == 6) make(mc, new Vec3(8.5, 221, -2.0), 0);
                if (remote != null && t > 6) {
                    double z = -2.0 + 0.12 * ((t - 6) % 40 < 20 ? (t - 6) % 40 : 40 - (t - 6) % 40);
                    float yaw = (t - 6) % 40 < 20 ? 0 : 180;
                    remote.lerpTo(8.5, 221, z, yaw, 0, 3);
                    remote.lerpHeadTo(yaw, 3);
                }
                if (timer == 2 && remote != null) {
                    WitchsAtelier.LOGGER.info("[visualcheck] remote seen through: walk speed {} at {}, body {} head {}, ticked {}",
                            String.format("%.3f", remote.walkAnimation.speed()), String.format("%.2f", remote.walkAnimation.position()),
                            String.format("%.1f", remote.yBodyRot), String.format("%.1f", remote.yHeadRot), remote.tickCount);
                }
            }
            case "wwremote_cross" -> {
                if (start - timer != 6) return;
                // her middle just in front of the near window, walking into it; then the word of her crossing comes in
                RemotePlayer rp = make(mc, new Vec3(NEAR.x + 0.05, 221, 0.6), 90);
                PortalFrame a = frameAt(mc, NEAR), b = frameAt(mc, FAR);
                if (a == null || b == null) {
                    WitchsAtelier.LOGGER.warn("[visualcheck] remote cross: windows not found ({}, {})", a, b);
                    return;
                }
                Vec3 was = rp.position();
                WatchedCarry.carried(new Payloads.WindowwayCarried(rp.getId(), a.id(), b.id()));
                WitchsAtelier.LOGGER.info("[visualcheck] remote cross: {} -> {}, yaw {}", was, rp.position(), String.format("%.1f", rp.getYRot()));
            }
            default -> {}
        }
    }
}
